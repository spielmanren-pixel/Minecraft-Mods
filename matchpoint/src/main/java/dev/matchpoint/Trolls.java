package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Harmless pranks the owner can play on someone. Nothing here hurts anyone or breaks anything, and everything that
 * changes the world or their gear puts it back by itself.
 */
public final class Trolls {
	public record Troll(String key, String name, String help, String group) {
	}

	public static final List<String> GROUPS = List.of("Scares", "Mess with them", "Silly");

	public static final List<Troll> ALL = List.of(
		new Troll("jumpscare", "Jumpscare", "A ghostly face and a scream, only on their screen.", "Scares"),
		new Troll("creeper", "Fake creeper", "A creeper sneaks up behind them and goes off, only on their screen. Nothing happens.", "Scares"),
		new Troll("tnt", "Fake TNT", "Lit TNT at their feet that blows up, only on their screen. Nothing breaks.", "Scares"),
		new Troll("hiss", "Creeper hiss", "Just the sound, right behind them.", "Scares"),
		new Troll("cave", "Cave noise", "A spooky cave sound only they hear.", "Scares"),
		new Troll("dark", "Lights out", "Darkness for 10 seconds.", "Scares"),
		new Troll("spin", "Spin", "Spins them around for 3 seconds.", "Mess with them"),
		new Troll("dizzy", "Dizzy", "Their screen wobbles for 10 seconds.", "Mess with them"),
		new Troll("pumpkin", "Pumpkin head", "A pumpkin on their head for 15 seconds, then their helmet comes back.", "Mess with them"),
		new Troll("shuffle", "Shuffle hotbar", "Mixes up the items in their hotbar.", "Mess with them"),
		new Troll("butter", "Butterfingers", "They drop what they hold.", "Mess with them"),
		new Troll("yeet", "Yeet", "Flings them in a random direction. They don't get hurt landing.", "Mess with them"),
		new Troll("cage", "Glass cage", "Traps them in glass for 10 seconds. It goes away by itself.", "Mess with them"),
		new Troll("web", "Cobweb", "Sticks them in a cobweb for 5 seconds.", "Mess with them"),
		new Troll("chickens", "Chicken rain", "Chickens fall around them and vanish after 20 seconds.", "Silly"),
		new Troll("snail", "Snail", "Very slow for 10 seconds.", "Silly"),
		new Troll("moon", "Moon jump", "Huge jumps and soft landings for 15 seconds.", "Silly"),
		new Troll("hungry", "Hungry", "Their food bar drops low. Eating fixes it.", "Silly"),
		new Troll("nearby", "Teleport nearby", "Somewhere random up to 20 blocks away, on solid ground.", "Silly"),
		new Troll("demo", "Demo screen", "Shows the Minecraft demo welcome screen. They just close it.", "Silly"));

	public static Troll named(String key) {
		for (Troll troll : ALL) if (troll.key().equals(key)) return troll;
		return null;
	}

	/** Something that lasts a while: done every tick, then put back. */
	private static final class Timed {
		final UUID who;
		final int until;
		final Runnable each;
		final Runnable after;

		Timed(UUID who, int until, Runnable each, Runnable after) {
			this.who = who;
			this.until = until;
			this.each = each;
			this.after = after;
		}
	}

	private final Game game;
	private final List<Timed> timed = new ArrayList<>();
	private int ticks;

	Trolls(Game game) {
		this.game = game;
	}

	void tick() {
		ticks++;
		for (Iterator<Timed> it = timed.iterator(); it.hasNext();) {
			Timed t = it.next();
			if (ticks >= t.until) {
				it.remove();
				if (t.after != null) t.after.run();
			} else if (t.each != null) {
				t.each.run();
			}
		}
	}

	/** Puts everything back now, for this player or (null) for everyone. */
	void undo(UUID who) {
		List<Timed> done = new ArrayList<>();
		for (Iterator<Timed> it = timed.iterator(); it.hasNext();) {
			Timed t = it.next();
			if (who != null && !who.equals(t.who)) continue;
			it.remove();
			done.add(t);
		}
		for (Timed t : done) if (t.after != null) t.after.run();
	}

	private void later(ServerPlayer player, int ticksFromNow, Runnable each, Runnable after) {
		timed.add(new Timed(player.getUUID(), ticks + ticksFromNow, each, after));
	}

	private ServerPlayer find(UUID id) {
		return game.server.getPlayerList().getPlayer(id);
	}

	/** Plays one prank on this player. False if it isn't one. */
	boolean play(ServerPlayer player, String key) {
		if (named(key) == null || !player.isAlive() || player.isSpectator()) return false;
		ServerLevel level = player.level();
		UUID id = player.getUUID();
		switch (key) {
			case "jumpscare" -> player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT, 1));
			case "creeper" -> {
				var creeper = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
				if (creeper == null) return false;
				Vec3 behind = player.position().subtract(player.getLookAngle().multiply(1.5, 0, 1.5));
				creeper.snapTo(behind.x, player.getY(), behind.z, player.getYRot(), 0);
				creeper.setSwellDir(1);
				show(player, creeper);
				hear(player, SoundEvents.CREEPER_PRIMED, 1, 0.5f, behind);
				later(player, 30, null, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					p.connection.send(new ClientboundRemoveEntitiesPacket(creeper.getId()));
					boom(p, behind);
				});
			}
			case "tnt" -> {
				var tnt = EntityTypes.TNT.create(level, EntitySpawnReason.COMMAND);
				if (tnt == null) return false;
				Vec3 at = player.position();
				tnt.snapTo(at.x, at.y, at.z, 0, 0);
				tnt.setFuse(60);
				show(player, tnt);
				hear(player, SoundEvents.TNT_PRIMED, 1, 1, at);
				later(player, 60, null, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					p.connection.send(new ClientboundRemoveEntitiesPacket(tnt.getId()));
					boom(p, at);
				});
			}
			case "hiss" -> hear(player, SoundEvents.CREEPER_PRIMED, 1, 0.5f, player.position().subtract(player.getLookAngle()));
			case "cave" -> hear(player, SoundEvents.AMBIENT_CAVE, 1, 1, player.position().add(2, 1, 2));
			case "dark" -> player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
			case "spin" -> later(player, 60, () -> {
				ServerPlayer p = find(id);
				if (p != null) p.teleportTo(p.level(), 0, 0, 0, EnumSet.of(Relative.X, Relative.Y, Relative.Z, Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z), 30, 0, false);
			}, null);
			case "dizzy" -> player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0, false, false));
			case "pumpkin" -> {
				ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD).copy();
				player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
				later(player, 300, null, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					if (p.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN)) {
						p.setItemSlot(EquipmentSlot.HEAD, helmet);
					} else if (!helmet.isEmpty()) {
						// They took it off themselves, so the pumpkin is theirs and the helmet goes in their bag.
						Game.hand(p, helmet);
					}
				});
			}
			case "shuffle" -> {
				Inventory inventory = player.getInventory();
				List<ItemStack> hotbar = new ArrayList<>();
				for (int i = 0; i < 9; i++) hotbar.add(inventory.getItem(i));
				Collections.shuffle(hotbar);
				for (int i = 0; i < 9; i++) inventory.setItem(i, hotbar.get(i));
			}
			case "butter" -> {
				if (player.getMainHandItem().isEmpty()) return false;
				player.drop(true);
			}
			case "yeet" -> {
				double angle = player.getRandom().nextDouble() * Math.PI * 2;
				player.setDeltaMovement(Math.cos(angle) * 2.2, 0.9, Math.sin(angle) * 2.2);
				player.hurtMarked = true;
				later(player, 80, () -> {
					ServerPlayer p = find(id);
					if (p != null) p.resetFallDistance();
				}, null);
			}
			case "cage" -> {
				BlockPos feet = player.blockPosition();
				List<BlockPos> placed = new ArrayList<>();
				for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 2; dy++) for (int dz = -1; dz <= 1; dz++) {
					boolean wall = Math.abs(dx) == 1 || Math.abs(dz) == 1 || dy == -1 || dy == 2;
					BlockPos pos = feet.offset(dx, dy, dz);
					if (!wall || !level.getBlockState(pos).isAir()) continue;
					level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
					placed.add(pos);
				}
				player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
				later(player, 200, null, () -> putBack(level, placed, Blocks.GLASS.defaultBlockState()));
			}
			case "web" -> {
				List<BlockPos> placed = new ArrayList<>();
				for (BlockPos pos : List.of(player.blockPosition(), player.blockPosition().above())) {
					if (!level.getBlockState(pos).isAir()) continue;
					level.setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState());
					placed.add(pos);
				}
				if (placed.isEmpty()) return false;
				later(player, 100, null, () -> putBack(level, placed, Blocks.COBWEB.defaultBlockState()));
			}
			case "chickens" -> {
				List<Entity> chickens = new ArrayList<>();
				for (int i = 0; i < 8; i++) {
					var chicken = EntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
					if (chicken == null) continue;
					double a = i * Math.PI / 4;
					chicken.snapTo(player.getX() + Math.cos(a) * 2, player.getY() + 6 + i % 3, player.getZ() + Math.sin(a) * 2, player.getRandom().nextFloat() * 360, 0);
					level.addFreshEntity(chicken);
					chickens.add(chicken);
				}
				hear(player, SoundEvents.CHICKEN_AMBIENT, 1, 1, player.position().add(0, 3, 0));
				later(player, 400, null, () -> chickens.forEach(c -> {
					if (c.isAlive()) c.discard();
				}));
			}
			case "snail" -> player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 3, false, false));
			case "moon" -> {
				player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 5, false, false));
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, false, false));
			}
			case "hungry" -> player.getFoodData().setFoodLevel(Math.min(player.getFoodData().getFoodLevel(), 4));
			case "nearby" -> {
				for (int tries = 0; tries < 16; tries++) {
					int x = player.getBlockX() + player.getRandom().nextInt(41) - 20;
					int z = player.getBlockZ() + player.getRandom().nextInt(41) - 20;
					int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					if (y <= level.getMinY() || Math.abs(y - player.getBlockY()) > 24) continue;
					BlockState ground = level.getBlockState(new BlockPos(x, y - 1, z));
					if (!ground.getFluidState().isEmpty()) continue;
					player.teleportTo(level, x + 0.5, y, z + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
					player.resetFallDistance();
					return true;
				}
				return false;
			}
			case "demo" -> player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.DEMO_EVENT, 0));
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Only blocks that are still what the prank put there go away, so nothing someone built is lost. */
	private static void putBack(ServerLevel level, List<BlockPos> placed, BlockState was) {
		for (BlockPos pos : placed) if (level.getBlockState(pos) == was) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
	}

	/** An entity that only this player sees. It's never part of the world. */
	private static void show(ServerPlayer player, Entity entity) {
		player.connection.send(new ClientboundAddEntityPacket(entity.getId(), entity.getUUID(), entity.getX(), entity.getY(), entity.getZ(), entity.getXRot(), entity.getYRot(), entity.getType(), 0, Vec3.ZERO, entity.getYRot()));
		var data = entity.getEntityData().getNonDefaultValues();
		if (data != null) player.connection.send(new ClientboundSetEntityDataPacket(entity.getId(), data));
	}

	/** A bang and a puff of smoke, only for them. */
	private static void boom(ServerPlayer player, Vec3 at) {
		hear(player, SoundEvents.GENERIC_EXPLODE.value(), 1, 1, at);
		player.level().sendParticles(player, ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
	}

	private static void hear(ServerPlayer player, SoundEvent sound, float volume, float pitch, Vec3 at) {
		hear(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch, at);
	}

	private static void hear(ServerPlayer player, Holder<SoundEvent> sound, float volume, float pitch, Vec3 at) {
		player.connection.send(new ClientboundSoundPacket(sound, SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
	}
}
