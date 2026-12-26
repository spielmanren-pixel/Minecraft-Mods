package dev.onebrain;

import dev.onebrain.mixin.InventoryAccess;
import dev.onebrain.mixin.LivingEntityAccess;
import dev.onebrain.mixin.PlayerAccess;
import dev.onebrain.mixin.PlayerListAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** A friend inside the body: sat at its eyes, sharing its inventory, with their own things kept safe until the end. */
public final class Rider {
	/** How far below a seat a seated player's feet are. */
	private static final double SEAT_HEIGHT = 0.6;

	final ServerPlayer player;
	final Inputs inputs = new Inputs();
	final LookFeed look;
	/** From here on, the game treats them as part of the body instead of a player of their own. */
	boolean attached;
	private Seat seat;
	private final Before before;
	private final Map<Holder<MobEffect>, Shown> effects = new HashMap<>();
	private final Deque<Ack> acks = new ArrayDeque<>();
	private int level;
	private int ticks;
	private Vec3 last = Vec3.ZERO;

	/** Their own things. The real items never move; the friend's inventory just points at the body's for a while. */
	private record Before(ServerLevel level, Vec3 pos, float yaw, float pitch, GameType mode, boolean flying, float health, float absorption, int air, FoodData food,
						  int xpLevel, int xpTotal, float xpProgress, int slot, NonNullList<ItemStack> items, EntityEquipment equipment, boolean blocksBuilding) {
	}

	private record Shown(int amplifier, int until) {
	}

	/** Their game guesses what a click does. It keeps the guess until this is sent, by when the body has really done it. */
	private record Ack(int sequence, int due, boolean items) {
	}

	Rider(ServerPlayer player, ServerPlayer body) {
		this.player = player;
		this.look = new LookFeed(player.connection);
		player.closeContainer();
		player.stopUsingItem();
		if (player.isSleeping()) {
			player.stopSleepInBed(true, true);
		}
		player.stopRiding();
		player.setCamera(player);
		// If anything goes wrong from here, the file still has everything they own. It isn't written again until the end.
		((PlayerListAccess) player.level().getServer().getPlayerList()).onebrain$save(player);
		InventoryAccess mine = (InventoryAccess) player.getInventory();
		before = new Before(player.level(), player.position(), player.getYRot(), player.getXRot(), player.gameMode(), player.getAbilities().flying,
				player.getHealth(), player.getAbsorptionAmount(), player.getAirSupply(), player.getFoodData(), player.experienceLevel, player.totalExperience,
				player.experienceProgress, player.getInventory().getSelectedSlot(), mine.onebrain$items(), mine.onebrain$equipment(), player.blocksBuilding);
		attached = true;
		player.blocksBuilding = false;
		player.fallDistance = 0;
		for (MobEffectInstance effect : player.getActiveEffects()) {
			player.connection.send(new ClientboundRemoveMobEffectPacket(player.getId(), effect.getEffect()));
		}
		level = body.experienceLevel;
		mode(body);
		share(body);
		follow(body);
		mirror(body);
		slot(body.getInventory().getSelectedSlot());
		resync();
	}

	private void share(ServerPlayer body) {
		point(((InventoryAccess) body.getInventory()).onebrain$items(), ((InventoryAccess) body.getInventory()).onebrain$equipment());
		((PlayerAccess) player).onebrain$food(body.getFoodData());
	}

	private void point(NonNullList<ItemStack> items, EntityEquipment equipment) {
		InventoryAccess mine = (InventoryAccess) player.getInventory();
		mine.onebrain$items(items);
		mine.onebrain$equipment(equipment);
		((LivingEntityAccess) player).onebrain$equipment(equipment);
	}

	private void mode(ServerPlayer body) {
		GameType mode = body.gameMode() == GameType.SPECTATOR ? GameType.SURVIVAL : body.gameMode();
		player.setGameMode(mode);
		player.getAbilities().flying = false;
		player.getAbilities().mayfly = false;
		player.getAbilities().invulnerable = true;
		player.onUpdateAbilities();
	}

	void tick(ServerPlayer body) {
		ticks++;
		// Dying and coming back makes the body a new player, with a new inventory.
		if (((InventoryAccess) player.getInventory()).onebrain$items() != ((InventoryAccess) body.getInventory()).onebrain$items()
				|| player.getFoodData() != body.getFoodData()) {
			share(body);
			resync();
		}
		if (body.gameMode() != player.gameMode() && body.gameMode() != GameType.SPECTATOR) {
			mode(body);
		}
		follow(body);
		mirror(body);
		if (player.getInventory().getSelectedSlot() != body.getInventory().getSelectedSlot()) {
			slot(body.getInventory().getSelectedSlot());
		}
		boolean items = false;
		while (!acks.isEmpty() && acks.peek().due <= ticks) {
			Ack ack = acks.poll();
			player.connection.ackBlockChangesUpTo(ack.sequence);
			items |= ack.items;
		}
		if (items) {
			resync();
		}
	}

	/** Keeps the seat at the body's eyes, in whatever world the body is in. */
	private void follow(ServerPlayer body) {
		// The body's own game reports where it is, and those reports bunch up: nothing one tick, two steps the next.
		// Halfway between the last two is even again, and only half a tick behind.
		Vec3 now = new Vec3(body.getX(), body.getEyeY(), body.getZ());
		Vec3 at = now.distanceToSqr(last) < 16 ? now.lerp(last, 0.5) : now;
		last = now;
		double x = at.x;
		double y = at.y - player.getEyeHeight() + SEAT_HEIGHT * player.getScale();
		double z = at.z;
		if (player.level() != body.level()) {
			unseat();
			player.teleportTo(body.level(), x, y, z, Set.of(), body.getYRot(), body.getXRot(), true);
		}
		if (seat != null && (seat.isRemoved() || seat.level() != body.level() || player.getVehicle() != seat)) {
			unseat();
		}
		if (seat == null) {
			if (player.position().distanceToSqr(x, y, z) > 32 * 32) {
				player.teleportTo(body.level(), x, y, z, Set.of(), body.getYRot(), body.getXRot(), true);
			}
			seat = new Seat(body.level());
			seat.setPos(x, y, z);
			body.level().addFreshEntity(seat);
			player.startRiding(seat, true, false);
		} else {
			seat.setPos(x, y, z);
			seat.positionRider(player);
		}
	}

	private void unseat() {
		player.stopRiding();
		if (seat != null) {
			seat.discard();
			seat = null;
		}
	}

	/** Shows the body's health, air, levels and effects as their own. */
	private void mirror(ServerPlayer body) {
		player.setHealth(Math.clamp(body.getHealth(), 1, player.getMaxHealth()));
		((LivingEntityAccess) player).onebrain$absorption(body.getAbsorptionAmount());
		player.setAirSupply(body.getAirSupply());
		player.setTicksFrozen(body.getTicksFrozen());
		player.setRemainingFireTicks(body.getRemainingFireTicks());
		// They spend the body's levels when they enchant.
		if (player.experienceLevel != level && ticks > 1) {
			body.giveExperienceLevels(player.experienceLevel - level);
		}
		player.experienceLevel = body.experienceLevel;
		player.experienceProgress = body.experienceProgress;
		player.totalExperience = body.totalExperience;
		level = body.experienceLevel;
		if (ticks % 5 == 0) {
			effects(body);
		}
	}

	private void effects(ServerPlayer body) {
		effects.keySet().removeIf(effect -> {
			if (body.hasEffect(effect)) {
				return false;
			}
			player.connection.send(new ClientboundRemoveMobEffectPacket(player.getId(), effect));
			return true;
		});
		for (MobEffectInstance effect : body.getActiveEffects()) {
			int until = effect.isInfiniteDuration() ? Integer.MAX_VALUE : ticks + effect.getDuration();
			Shown shown = effects.get(effect.getEffect());
			if (shown == null || shown.amplifier != effect.getAmplifier() || Math.abs((long) shown.until - until) > 20) {
				effects.put(effect.getEffect(), new Shown(effect.getAmplifier(), until));
				player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect, shown == null));
			}
		}
	}

	void slot(int slot) {
		player.getInventory().setSelectedSlot(slot);
		player.connection.send(new ClientboundSetHeldSlotPacket(slot));
	}

	void ackLater(int sequence, int wait, boolean items) {
		acks.add(new Ack(sequence, ticks + wait, items));
	}

	/** Undoes anything their game guessed wrong about the inventory. */
	void resync() {
		player.containerMenu.sendAllDataToRemote();
	}

	/** Whatever is on their cursor or crafting grid goes back in the shared inventory. */
	void closeMenus() {
		player.closeContainer();
		player.inventoryMenu.removed(player);
		resync();
	}

	/** They're leaving the game altogether. Their file already has their own things, so only the shared things need care. */
	void drop() {
		closeMenus();
		look.rest();
		unseat();
	}

	/** Gives everything back, as if nothing had happened. */
	void restore() {
		closeMenus();
		look.rest();
		unseat();
		for (Holder<MobEffect> effect : effects.keySet()) {
			player.connection.send(new ClientboundRemoveMobEffectPacket(player.getId(), effect));
		}
		while (!acks.isEmpty()) {
			player.connection.ackBlockChangesUpTo(acks.poll().sequence);
		}
		point(before.items, before.equipment);
		((PlayerAccess) player).onebrain$food(before.food);
		player.blocksBuilding = before.blocksBuilding;
		player.setHealth(before.health);
		((LivingEntityAccess) player).onebrain$absorption(before.absorption);
		player.setAirSupply(before.air);
		player.setTicksFrozen(0);
		player.clearFire();
		player.experienceLevel = before.xpLevel;
		player.totalExperience = before.xpTotal;
		player.experienceProgress = before.xpProgress;
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(before.xpProgress, before.xpTotal, before.xpLevel));
		player.setGameMode(before.mode);
		before.mode.updatePlayerAbilities(player.getAbilities());
		player.getAbilities().flying = before.flying && player.getAbilities().mayfly;
		player.onUpdateAbilities();
		attached = false;
		player.teleportTo(before.level, before.pos.x, before.pos.y, before.pos.z, Set.of(), before.yaw, before.pitch, true);
		player.fallDistance = 0;
		for (MobEffectInstance effect : player.getActiveEffects()) {
			player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect, false));
		}
		slot(before.slot);
		resync();
	}
}
