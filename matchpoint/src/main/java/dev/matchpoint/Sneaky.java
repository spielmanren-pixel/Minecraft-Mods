package dev.matchpoint;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Slow-burn pranks: each stays on until the owner turns it off, and does something small now and then, so it takes a
 * while to notice. None of them hurt anyone, break anything or take anything away, and turning one off puts
 * everything back.
 */
public final class Sneaky {
	public record Troll(String key, String name, String help) {
	}

	public static final List<Troll> ALL = List.of(
		new Troll("swap", "Item swap", "Every minute, two of their items trade places, hotbar included."),
		new Troll("drift", "Hotbar drift", "Now and then the slot they hold moves one over."),
		new Troll("roulette", "Hand roulette", "Every couple of minutes, what they hold trades places with something in their bag."),
		new Troll("shrink", "Slowly shrinking", "A little smaller every minute, down to three quarters of their size."),
		new Troll("grow", "Slowly growing", "A little bigger every minute, up to a quarter bigger."),
		new Troll("sticky", "Sticky shoes", "They walk a bit slower. Hard to put a finger on."),
		new Troll("arms", "Short arms", "They have to stand a bit closer to reach blocks and hit things."),
		new Troll("heavy", "Heavy pockets", "A bit more gravity, so jumps feel low."),
		new Troll("peckish", "Always peckish", "They get hungry faster."),
		new Troll("hiccups", "Hiccups", "Every so often, a little hop and a hic."),
		new Troll("sneeze", "Sneezes", "Every minute or so, a sneeze that pushes them back a step."),
		new Troll("footsteps", "Footsteps", "Footsteps behind them now and then, only they hear them."),
		new Troll("bee", "Bee in the ear", "A buzzing that comes and goes, only for them."),
		new Troll("ouch", "Phantom ouch", "Now and then their screen flinches as if they got hit. No damage."),
		new Troll("cloud", "Own little cloud", "It starts and stops raining, only on their screen."),
		new Troll("phantom", "Phantom blocks", "Now and then a block appears next to them that isn't really there."),
		new Troll("wobble", "Wobbly view", "Their view turns a tiny bit every so often."),
		new Troll("lag", "Lag spikes", "Every minute or so they snap back to where they were a moment ago."),
		new Troll("chilly", "Chilly", "Every so often their screen frosts over for a moment. They never freeze."),
		new Troll("levelup", "Fake level up", "The level-up sound now and then, with nothing to show for it."));

	public static Troll named(String key) {
		for (Troll troll : ALL) if (troll.key().equals(key)) return troll;
		return null;
	}

	private static final Identifier SCALE = Matchpoint.id("sneaky_scale");
	private static final Identifier SPEED = Matchpoint.id("sneaky_speed");
	private static final Identifier REACH = Matchpoint.id("sneaky_reach");
	private static final Identifier GRAVITY = Matchpoint.id("sneaky_gravity");

	private final Game game;
	private final Map<UUID, Set<String>> on = new HashMap<>();
	/** When each one does its thing next, by player and prank. */
	private final Map<String, Integer> next = new HashMap<>();
	/** How far shrinking or growing has come, in steps of 2%. */
	private final Map<UUID, Integer> steps = new HashMap<>();
	/** Where they were a moment ago, for lag spikes. */
	private final Map<UUID, List<Vec3>> trail = new HashMap<>();
	/** A fake block someone sees now, with when it goes. */
	private final Map<UUID, BlockPos> fake = new HashMap<>();
	private final Map<UUID, Boolean> raining = new HashMap<>();
	private int ticks;

	Sneaky(Game game) {
		this.game = game;
	}

	public Set<String> of(UUID id) {
		return on.getOrDefault(id, Set.of());
	}

	boolean has(ServerPlayer player, String key) {
		return of(player.getUUID()).contains(key);
	}

	/** Turns one on or off for this player. */
	void set(ServerPlayer player, String key, boolean active) {
		if (named(key) == null) return;
		Set<String> set = on.computeIfAbsent(player.getUUID(), id -> new LinkedHashSet<>());
		if (active) {
			if (set.add(key)) next.put(player.getUUID() + key, ticks + first(key, player.getRandom()));
		} else if (set.remove(key)) {
			undo(player, key);
		}
		if (set.isEmpty()) on.remove(player.getUUID());
		keep(player);
	}

	/** All of them off for this player, or everyone when null. */
	void clear(ServerPlayer only) {
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			if (only != null && player != only) continue;
			for (String key : List.copyOf(of(player.getUUID()))) set(player, key, false);
		}
		if (only != null) on.remove(only.getUUID());
	}

	/** They left: everything goes back first, so nothing sticks to them. */
	void forget(ServerPlayer player) {
		clear(player);
		steps.remove(player.getUUID());
		trail.remove(player.getUUID());
		fake.remove(player.getUUID());
		raining.remove(player.getUUID());
	}

	private static int first(String key, RandomSource random) {
		return switch (key) {
			case "sticky", "arms", "heavy" -> 1;
			default -> 200 + random.nextInt(400);
		};
	}

	/** How long until it happens again, a bit different each time so there's no rhythm to notice. */
	private static int again(String key, RandomSource random) {
		int base = switch (key) {
			case "swap", "shrink", "grow" -> 1200;
			case "roulette" -> 2400;
			case "drift" -> 900;
			case "peckish" -> 200;
			case "hiccups" -> 700;
			case "sneeze" -> 1300;
			case "footsteps" -> 600;
			case "bee" -> 500;
			case "ouch" -> 1000;
			case "cloud" -> 2400;
			case "phantom" -> 900;
			case "wobble" -> 500;
			case "lag" -> 1300;
			case "chilly" -> 1600;
			case "levelup" -> 2400;
			default -> 1200;
		};
		return base / 2 + random.nextInt(base);
	}

	void tick() {
		ticks++;
		if (on.isEmpty() && fake.isEmpty()) return;
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			Set<String> mine = of(id);
			if (mine.contains("lag") && ticks % 10 == 0) {
				List<Vec3> t = trail.computeIfAbsent(id, k -> new ArrayList<>());
				t.add(player.position());
				if (t.size() > 4) t.removeFirst();
			}
			BlockPos shown = fake.get(id);
			if (shown != null && ticks % 20 == 0 && player.getRandom().nextInt(10) == 0) {
				fake.remove(id);
				player.connection.send(new ClientboundBlockUpdatePacket(shown, player.level().getBlockState(shown)));
			}
			if (ticks % 20 == 0) keep(player);
			if (!player.isAlive() || player.isSpectator()) continue;
			for (String key : mine) {
				Integer at = next.get(id + key);
				if (at == null || ticks < at) continue;
				next.put(id + key, ticks + again(key, player.getRandom()));
				act(player, key);
			}
		}
	}

	/** The ones that are always there, kept up through respawns. */
	private void keep(ServerPlayer player) {
		Set<String> mine = of(player.getUUID());
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, SPEED, mine.contains("sticky") ? -0.08 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.BLOCK_INTERACTION_RANGE, REACH, mine.contains("arms") ? -1.2 : 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.ENTITY_INTERACTION_RANGE, REACH, mine.contains("arms") ? -0.8 : 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.GRAVITY, GRAVITY, mine.contains("heavy") ? 0.15 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		int step = steps.getOrDefault(player.getUUID(), 0);
		Game.setModifier(player, Attributes.SCALE, SCALE, step * 0.02, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private void act(ServerPlayer player, String key) {
		RandomSource random = player.getRandom();
		Inventory inventory = player.getInventory();
		switch (key) {
			case "swap" -> {
				List<Integer> filled = new ArrayList<>();
				for (int i = 0; i < 36; i++) if (!inventory.getItem(i).isEmpty()) filled.add(i);
				if (filled.size() < 2) return;
				int a = filled.remove(random.nextInt(filled.size())), b = filled.get(random.nextInt(filled.size()));
				ItemStack first = inventory.getItem(a);
				inventory.setItem(a, inventory.getItem(b));
				inventory.setItem(b, first);
			}
			case "drift" -> {
				int slot = Math.floorMod(inventory.getSelectedSlot() + (random.nextBoolean() ? 1 : -1), 9);
				inventory.setSelectedSlot(slot);
				player.connection.send(new ClientboundSetHeldSlotPacket(slot));
			}
			case "roulette" -> {
				int hand = inventory.getSelectedSlot();
				List<Integer> bag = new ArrayList<>();
				for (int i = 9; i < 36; i++) if (!inventory.getItem(i).isEmpty()) bag.add(i);
				if (bag.isEmpty()) return;
				int other = bag.get(random.nextInt(bag.size()));
				ItemStack held = inventory.getItem(hand);
				inventory.setItem(hand, inventory.getItem(other));
				inventory.setItem(other, held);
			}
			case "shrink", "grow" -> {
				int step = steps.getOrDefault(player.getUUID(), 0) + (key.equals("grow") ? 1 : -1);
				steps.put(player.getUUID(), Math.clamp(step, -12, 12));
				keep(player);
			}
			case "peckish" -> player.causeFoodExhaustion(1.5f);
			case "hiccups" -> {
				if (!player.onGround()) return;
				player.setDeltaMovement(player.getDeltaMovement().add(0, 0.32, 0));
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
				hear(player, SoundEvents.ITEM_PICKUP, 0.7f, 0.6f, player.position());
			}
			case "sneeze" -> {
				hear(player, SoundEvents.PANDA_SNEEZE, 1, 1.2f, player.position());
				Vec3 back = player.getLookAngle().multiply(-0.5, 0, -0.5);
				player.setDeltaMovement(player.getDeltaMovement().add(back.x, 0.1, back.z));
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
			}
			case "footsteps" -> {
				Vec3 behind = player.position().subtract(player.getLookAngle().multiply(3, 0, 3));
				BuiltInRegistries.SOUND_EVENT.get(Identifier.withDefaultNamespace("block.stone.step")).ifPresent(step -> {
					for (int i = 0; i < 3; i++) hear(player, step, 0.5f, 0.9f + i * 0.05f, behind);
				});
			}
			case "bee" -> hear(player, SoundEvents.BEE_LOOP, 0.5f, 1, player.getEyePosition().add(0.4, 0, 0.4));
			case "ouch" -> {
				player.connection.send(new ClientboundHurtAnimationPacket(player));
				hear(player, SoundEvents.PLAYER_HURT, 0.7f, 1, player.position());
			}
			case "cloud" -> {
				boolean now = !raining.getOrDefault(player.getUUID(), false);
				raining.put(player.getUUID(), now);
				sendRain(player, now);
			}
			case "phantom" -> {
				if (fake.containsKey(player.getUUID())) return;
				for (int tries = 0; tries < 8; tries++) {
					BlockPos pos = player.blockPosition().offset(random.nextInt(5) - 2, random.nextInt(2), random.nextInt(5) - 2);
					if (pos.equals(player.blockPosition()) || pos.equals(player.blockPosition().above()) || !player.level().getBlockState(pos).isAir()) continue;
					fake.put(player.getUUID(), pos);
					player.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.COBBLESTONE.defaultBlockState()));
					return;
				}
			}
			case "wobble" -> player.teleportTo(player.level(), 0, 0, 0, EnumSet.of(Relative.X, Relative.Y, Relative.Z, Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z),
				(random.nextBoolean() ? 1 : -1) * (4 + random.nextInt(5)), 0, false);
			case "lag" -> {
				List<Vec3> t = trail.get(player.getUUID());
				if (t == null || t.isEmpty() || !player.onGround()) return;
				Vec3 back = t.getFirst();
				if (back.distanceTo(player.position()) > 6 || back.distanceTo(player.position()) < 0.5) return;
				player.teleportTo(player.level(), back.x, back.y, back.z, Set.of(), player.getYRot(), player.getXRot(), false);
			}
			case "chilly" -> {
				// The frost shows from 1 tick on, and only hurts once it's full, which this never gets near.
				player.setTicksFrozen(Math.max(player.getTicksFrozen(), 100));
			}
			case "levelup" -> hear(player, SoundEvents.PLAYER_LEVELUP, 0.6f, 1, player.position());
			default -> {
			}
		}
	}

	/** Puts back what this one changed. */
	private void undo(ServerPlayer player, String key) {
		UUID id = player.getUUID();
		next.remove(id + key);
		switch (key) {
			case "shrink", "grow" -> {
				if (!of(id).contains("shrink") && !of(id).contains("grow")) steps.remove(id);
			}
			case "lag" -> trail.remove(id);
			case "phantom" -> {
				BlockPos shown = fake.remove(id);
				if (shown != null) player.connection.send(new ClientboundBlockUpdatePacket(shown, player.level().getBlockState(shown)));
			}
			case "cloud" -> {
				if (Boolean.TRUE.equals(raining.remove(id))) sendRain(player, false);
			}
			case "chilly" -> player.setTicksFrozen(0);
			default -> {
			}
		}
		keep(player);
	}

	/** Rain only on their screen. When it stops, they see the real weather again. */
	private static void sendRain(ServerPlayer player, boolean rain) {
		boolean real = player.level().isRaining();
		boolean show = rain || real;
		player.connection.send(new ClientboundGameEventPacket(show ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0));
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, show ? 1 : 0));
	}

	private static void hear(ServerPlayer player, SoundEvent sound, float volume, float pitch, Vec3 at) {
		hear(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch, at);
	}

	private static void hear(ServerPlayer player, Holder<SoundEvent> sound, float volume, float pitch, Vec3 at) {
		player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
	}
}
