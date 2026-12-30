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
import net.minecraft.network.chat.Component;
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
		new Troll("jumpscare", "Jumpscare", "A ghost face and a scream.", "Scares"),
		new Troll("creeper", "Fake creeper", "A creeper blows up behind them. Only they see it.", "Scares"),
		new Troll("tnt", "Fake TNT", "TNT blows up at their feet. Only they see it.", "Scares"),
		new Troll("hiss", "Creeper hiss", "Right behind them.", "Scares"),
		new Troll("cave", "Cave noise", "Only they hear it.", "Scares"),
		new Troll("dark", "Lights out", "It gets dark for 10 seconds.", "Scares"),
		new Troll("stare", "Being watched", "An enderman stares at them. Only they see it.", "Scares"),
		new Troll("warden", "Something's coming", "A heartbeat that gets faster and faster.", "Scares"),
		new Troll("twin", "Evil twin", "A copy of them sneaks up while they look away.", "Scares"),
		new Troll("herobrine", "Herobrine joined", "He says hi, and leaves. Only they see it.", "Scares"),
		new Troll("thunder", "Lightning strike", "Right next to them. Only they see it.", "Scares"),
		new Troll("spin", "Spin", "Spins them around for 3 seconds.", "Mess with them"),
		new Troll("dizzy", "Dizzy", "Their screen wobbles for 10 seconds.", "Mess with them"),
		new Troll("pumpkin", "Pumpkin head", "A pumpkin on their head for 15 seconds.", "Mess with them"),
		new Troll("shuffle", "Shuffle hotbar", "Mixes up the items in their hotbar.", "Mess with them"),
		new Troll("butter", "Butterfingers", "They drop what they hold.", "Mess with them"),
		new Troll("yeet", "Yeet", "They fly off and land softly.", "Mess with them"),
		new Troll("cage", "Glass cage", "Stuck in glass for 10 seconds.", "Mess with them"),
		new Troll("web", "Cobweb", "Stuck in a cobweb for 5 seconds.", "Mess with them"),
		new Troll("turn", "Turn around", "They suddenly face the other way.", "Mess with them"),
		new Troll("hands", "Wrong hand", "Their item jumps to their other hand.", "Mess with them"),
		new Troll("banana", "Banana peel", "They slip and slide forward.", "Mess with them"),
		new Troll("fish", "Fish slap", "A fish slaps them.", "Mess with them"),
		new Troll("balloon", "Balloon", "They float up for 3 seconds.", "Mess with them"),
		new Troll("chickens", "Chicken rain", "Chickens fall from the sky.", "Silly"),
		new Troll("snail", "Snail", "Very slow for 10 seconds.", "Silly"),
		new Troll("moon", "Moon jump", "Huge jumps for 15 seconds.", "Silly"),
		new Troll("hungry", "Hungry", "Their food bar drops low.", "Silly"),
		new Troll("nearby", "Teleport nearby", "Up to 20 blocks away.", "Silly"),
		new Troll("demo", "Demo screen", "The Minecraft demo screen pops up.", "Silly"),
		new Troll("gold", "Fool's diamonds", "The ground looks like diamonds for 10 seconds.", "Silly"),
		new Troll("win", "Fake victory", "They think they won. They didn't.", "Silly"),
		new Troll("shutdown", "Fake shutdown", "They think the server is closing.", "Silly"),
		new Troll("conga", "Conga line", "4 copies of them follow every step for 20 seconds.", "Silly"),
		new Troll("boss", "Boss bar", "Everyone sees them as a boss for a minute.", "Silly"),
		new Troll("paparazzi", "Paparazzi", "Cameras flash all around them for 10 seconds.", "Silly"),
		new Troll("party", "Surprise party", "Confetti, music and a big SURPRISE!", "Silly"),
		new Troll("disco", "Disco", "10 seconds of music and colors.", "Silly"),
		new Troll("villagers", "Hrmm", "Villagers mumble all around them.", "Silly"),
		new Troll("bats", "Bats", "A cloud of bats for 10 seconds.", "Silly"));

	/** The ones that don't cost anyone the fight they're in, for pranks that come at random. */
	static final List<String> GENTLE = List.of("jumpscare", "creeper", "tnt", "hiss", "cave", "stare", "warden", "thunder", "twin", "herobrine", "conga", "boss", "paparazzi", "hands", "fish", "chickens", "moon", "gold", "win", "party", "disco", "villagers", "bats");

	public static Troll named(String key) {
		for (Troll troll : ALL) if (troll.key().equals(key)) return troll;
		return null;
	}

	/** Something that lasts a while: done every tick, then put back. */
	private static final class Timed {
		final UUID who;
		/** Which prank, so the same one isn't started twice at once. */
		String key;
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
		Timed t = new Timed(player.getUUID(), ticks + ticksFromNow, each, after);
		t.key = playing;
		timed.add(t);
	}

	/** The prank that's being started right now. */
	private String playing;

	/** Whether this one is still going on for them. */
	boolean busy(UUID who, String key) {
		return timed.stream().anyMatch(t -> t.who.equals(who) && key.equals(t.key));
	}

	/** Gives them an effect that also goes when the pranks are undone. */
	private void effect(ServerPlayer player, int ticks, int level, List<Holder<net.minecraft.world.effect.MobEffect>> effects) {
		UUID id = player.getUUID();
		// One they already had, from a potion or a twist, isn't touched.
		List<Holder<net.minecraft.world.effect.MobEffect>> given = effects.stream().filter(e -> !player.hasEffect(e)).toList();
		for (Holder<net.minecraft.world.effect.MobEffect> e : given) player.addEffect(new MobEffectInstance(e, ticks, level, false, false));
		later(player, ticks, null, () -> {
			ServerPlayer p = find(id);
			if (p != null) given.forEach(p::removeEffect);
		});
	}

	/** The ground near a height, for something that walks, also over water. Over a hole it just keeps going. */
	private static Vec3 floor(ServerLevel level, Vec3 at, double near) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, near + 1.5, at.z).mutable();
		for (int i = 0; i < 4; i++) {
			BlockPos under = pos.below();
			if (!level.getFluidState(under).isEmpty() || !level.getBlockState(under).getCollisionShape(level, under).isEmpty()) return new Vec3(at.x, pos.getY(), at.z);
			pos.move(0, -1, 0);
		}
		return new Vec3(at.x, near, at.z);
	}

	private ServerPlayer find(UUID id) {
		return game.server.getPlayerList().getPlayer(id);
	}

	/** Plays one prank on this player. False if it isn't one. */
	boolean play(ServerPlayer player, String key) {
		if (named(key) == null || !player.isAlive() || player.isSpectator()) return false;
		ServerLevel level = player.level();
		UUID id = player.getUUID();
		// Twice at once would put the wrong thing back.
		if (busy(id, key)) return false;
		playing = key;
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
			case "dark" -> effect(player, 200, 0, List.of(MobEffects.DARKNESS));
			case "spin" -> later(player, 60, () -> {
				ServerPlayer p = find(id);
				if (p != null) p.teleportTo(p.level(), 0, 0, 0, EnumSet.of(Relative.X, Relative.Y, Relative.Z, Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z), 30, 0, false);
			}, null);
			case "dizzy" -> effect(player, 200, 0, List.of(MobEffects.NAUSEA));
			case "pumpkin" -> {
				// A flag someone carries on their head is part of the game.
				if (Goals.isPartOfGoal(player.getItemBySlot(EquipmentSlot.HEAD))) return false;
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
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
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
				later(player, 260, null, () -> chickens.forEach(c -> {
					if (c.isAlive()) c.discard();
				}));
			}
			case "snail" -> effect(player, 200, 3, List.of(MobEffects.SLOWNESS));
			case "moon" -> {
				effect(player, 300, 5, List.of(MobEffects.JUMP_BOOST));
				effect(player, 320, 0, List.of(MobEffects.SLOW_FALLING));
			}
			case "balloon" -> {
				effect(player, 60, 2, List.of(MobEffects.LEVITATION));
				effect(player, 200, 0, List.of(MobEffects.SLOW_FALLING));
			}
			case "twin" -> {
				Vec3 back = player.getLookAngle().multiply(1, 0, 1);
				back = back.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : back.normalize();
				Vec3 from = floor(level, player.position().subtract(back.scale(13)), player.getY());
				Entity twin = Displays.statue(level, from, player.getYRot(), player, 1);
				if (twin == null) return false;
				boolean[] caught = new boolean[1];
				int[] step = new int[1];
				later(player, 800, () -> {
					ServerPlayer p = find(id);
					if (p == null || twin.isRemoved() || caught[0] || p.level() != twin.level()) return;
					Vec3 to = p.position().subtract(twin.position());
					float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
					twin.setYRot(yaw);
					twin.setYHeadRot(yaw);
					// It only moves while they can't see it.
					if (p.getLookAngle().dot(twin.getEyePosition().subtract(p.getEyePosition()).normalize()) > 0.35) return;
					if (to.length() > 1.7) {
						Vec3 next = twin.position().add(to.multiply(1, 0, 1).normalize().scale(0.19));
						twin.snapTo(floor(level, next, to.horizontalDistance() < 4 ? p.getY() : twin.getY()), yaw, 0);
						if (++step[0] % 6 == 0) hear(p, "block.stone.step", 0.25f, 0.8f, twin.position());
						return;
					}
					caught[0] = true;
					hear(p, "entity.ghast.scream", 0.8f, 0.7f, twin.position());
					p.connection.send(new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(p));
					game.titleFor(p, Component.empty(), Component.literal("Boo!").withStyle(net.minecraft.ChatFormatting.DARK_RED), 20);
					Flair.send(level, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, twin.position().add(0, 1, 0), 30, 0.3, 0.6, 0.03);
					Displays.remove(twin);
				}, () -> Displays.remove(twin));
			}
			case "herobrine" -> {
				String[] says = {"hi", "nice place you have here", "behind you"};
				int[] t = new int[1];
				later(player, 160, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					int now = t[0]++;
					if (now == 0) p.sendSystemMessage(Component.literal("Herobrine joined the game").withStyle(net.minecraft.ChatFormatting.YELLOW));
					if (now == 60 || now == 110) p.sendSystemMessage(Component.literal("<Herobrine> " + says[now == 60 ? player.getRandom().nextInt(2) : 2]));
					if (now == 110) hear(p, SoundEvents.AMBIENT_CAVE, 1, 0.8f, p.position().subtract(p.getLookAngle().scale(3)));
				}, () -> {
					ServerPlayer p = find(id);
					if (p != null) p.sendSystemMessage(Component.literal("Herobrine left the game").withStyle(net.minecraft.ChatFormatting.YELLOW));
				});
			}
			case "conga" -> {
				List<Entity> line = new ArrayList<>();
				List<Vec3> trail = new ArrayList<>();
				Vec3 at = player.position();
				for (int i = 0; i < 4; i++) {
					Entity made = Displays.statue(level, at, player.getYRot(), player, 1 - i * 0.12f);
					if (made != null) line.add(made);
				}
				later(player, 400, () -> {
					ServerPlayer p = find(id);
					if (p == null || p.level() != level) return;
					// Only new places count, so nobody bunches up when they stop.
					if (trail.isEmpty() || trail.getFirst().distanceToSqr(p.position()) > 0.03) trail.addFirst(p.position());
					while (trail.size() > 60) trail.removeLast();
					for (int i = 0; i < line.size(); i++) {
						Entity e = line.get(i);
						if (e.isRemoved()) continue;
						Vec3 to = trail.get(Math.min(trail.size() - 1, (i + 1) * 6)), ahead = trail.get(Math.max(0, Math.min(trail.size() - 1, (i + 1) * 6 - 2)));
						Vec3 way = ahead.subtract(to);
						float yaw = way.horizontalDistance() < 0.05 ? e.getYRot() : (float) Math.toDegrees(Math.atan2(-way.x, way.z));
						e.snapTo(to.add(0, Math.abs(Math.sin((ticks + i * 3) * 0.4)) * 0.25, 0), yaw, 0);
						e.setYHeadRot(yaw);
						if ((ticks + i * 4) % 16 == 0 && e instanceof net.minecraft.world.entity.LivingEntity living) Flair.swing(living);
					}
					if (ticks % 8 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), (ticks % 32 == 0 ? SoundEvents.NOTE_BLOCK_BASEDRUM : SoundEvents.NOTE_BLOCK_HAT).value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1);
				}, () -> line.forEach(e -> {
					if (!e.isRemoved()) Flair.send(level, net.minecraft.core.particles.ParticleTypes.POOF, e.position().add(0, 1, 0), 12, 0.2, 0.5, 0.02);
					Displays.remove(e);
				}));
			}
			case "boss" -> {
				var bar = new net.minecraft.server.level.ServerBossEvent(UUID.randomUUID(), Component.literal(player.getPlainTextName() + ", the final boss").withStyle(net.minecraft.ChatFormatting.DARK_RED), net.minecraft.world.BossEvent.BossBarColor.RED, net.minecraft.world.BossEvent.BossBarOverlay.NOTCHED_10);
				for (ServerPlayer p : game.server.getPlayerList().getPlayers()) bar.addPlayer(p);
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WITHER_SPAWN, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.2f);
				later(player, 1200, () -> {
					ServerPlayer p = find(id);
					if (p != null && ticks % 5 == 0) bar.setProgress(Math.clamp(p.getHealth() / p.getMaxHealth(), 0f, 1f));
				}, bar::removeAllPlayers);
			}
			case "paparazzi" -> later(player, 200, () -> {
				ServerPlayer p = find(id);
				if (p == null || ticks % 7 != 0 || p.getRandom().nextInt(3) == 0) return;
				double a = p.getRandom().nextDouble() * Math.TAU;
				Vec3 at = p.position().add(Math.cos(a) * 3.5, 1.5, Math.sin(a) * 3.5);
				Flair.send(level, net.minecraft.core.particles.ParticleTypes.END_ROD, at, 14, 0.05, 0.05, 0.12);
				Flair.send(level, net.minecraft.core.particles.ParticleTypes.FIREWORK, at, 6, 0.02, 0.02, 0.05);
				net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.withDefaultNamespace("item.spyglass.use")).ifPresent(s -> level.playSound(null, at.x, at.y, at.z, s.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 1.6f));
			}, null);
			case "stare" -> {
				var enderman = EntityTypes.ENDERMAN.create(level, EntitySpawnReason.COMMAND);
				if (enderman == null) return false;
				Vec3 look = player.getLookAngle().multiply(1, 0, 1);
				Vec3 at = player.position().add(look.lengthSqr() < 0.01 ? new Vec3(7, 0, 0) : look.normalize().scale(7));
				double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
				if (Math.abs(y - player.getY()) > 6) y = player.getY();
				float facing = (float) Math.toDegrees(Math.atan2(player.getZ() - at.z, player.getX() - at.x)) - 90;
				enderman.snapTo(at.x, y, at.z, facing, 0);
				enderman.setYHeadRot(facing);
				show(player, enderman);
				Vec3 there = new Vec3(at.x, y, at.z);
				hear(player, "entity.enderman.stare", 1, 1, there);
				later(player, 80, null, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					p.connection.send(new ClientboundRemoveEntitiesPacket(enderman.getId()));
					hear(p, "entity.enderman.teleport", 1, 1, there);
				});
			}
			case "warden" -> {
				int[] beat = {0, 24};
				later(player, 160, () -> {
					ServerPlayer p = find(id);
					if (p == null || --beat[0] > 0) return;
					beat[1] = Math.max(5, beat[1] - 2);
					beat[0] = beat[1];
					hear(p, SoundEvents.WARDEN_HEARTBEAT, 1, 1, p.position());
				}, null);
			}
			case "thunder" -> {
				var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.COMMAND);
				if (bolt == null) return false;
				bolt.setVisualOnly(true);
				bolt.snapTo(player.position().add(2.5, 0, 2.5));
				show(player, bolt);
				later(player, 30, null, () -> {
					ServerPlayer p = find(id);
					if (p != null) p.connection.send(new ClientboundRemoveEntitiesPacket(bolt.getId()));
				});
			}
			case "turn" -> player.teleportTo(level, 0, 0, 0, EnumSet.of(Relative.X, Relative.Y, Relative.Z, Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z), 180, 0, false);
			case "hands" -> {
				ItemStack main = player.getMainHandItem().copy(), off = player.getItemBySlot(EquipmentSlot.OFFHAND).copy();
				if (main.isEmpty() && off.isEmpty()) return false;
				player.setItemSlot(EquipmentSlot.MAINHAND, off);
				player.setItemSlot(EquipmentSlot.OFFHAND, main);
			}
			case "banana" -> {
				Vec3 look = player.getLookAngle().multiply(1, 0, 1);
				if (look.lengthSqr() < 0.01) look = new Vec3(1, 0, 0);
				look = look.normalize();
				push(player, look.x * 1.5, 0.15, look.z * 1.5);
				hear(player, "entity.slime.squish", 1, 1.4f, player.position());
				tell(player, "You slipped on a banana peel", net.minecraft.ChatFormatting.YELLOW);
			}
			case "fish" -> {
				Vec3 back = player.getLookAngle().multiply(-0.4, 0, -0.4);
				push(player, back.x, 0.25, back.z);
				hear(player, "entity.cod.flop", 1.5f, 0.8f, player.position());
				hear(player, "entity.player.attack.knockback", 1, 1.3f, player.position());
				player.connection.send(new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(player));
				tell(player, "Someone slapped you with a fish", net.minecraft.ChatFormatting.AQUA);
			}
			case "gold" -> {
				List<BlockPos> shown = new ArrayList<>();
				BlockPos feet = player.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-4, -3, -4), feet.offset(4, 0, 4))) {
					if (!level.getBlockState(pos).isSolid() || !level.getBlockState(pos.above()).isAir()) continue;
					shown.add(pos.immutable());
					player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos.immutable(), Blocks.DIAMOND_ORE.defaultBlockState()));
				}
				if (shown.isEmpty()) return false;
				hear(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1.8f, player.position());
				later(player, 200, null, () -> {
					ServerPlayer p = find(id);
					if (p != null && p.level() == level) for (BlockPos pos : shown) p.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
				});
			}
			case "win" -> {
				title(player, "You win!", net.minecraft.ChatFormatting.GOLD, "The best there ever was", 45);
				hear(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1, 1, player.position());
				later(player, 60, null, () -> {
					ServerPlayer p = find(id);
					if (p != null) title(p, "Just kidding", net.minecraft.ChatFormatting.GRAY, "", 30);
				});
			}
			case "shutdown" -> {
				int[] left = {5};
				later(player, 121, () -> {
					ServerPlayer p = find(id);
					if (p == null || ticks % 20 != 0 || left[0] < 0) return;
					p.sendSystemMessage(net.minecraft.network.chat.Component.literal(left[0] > 0 ? "[Server] Closing in " + left[0] + "..." : "[Server] ...or not. Carry on!").withStyle(left[0] > 0 ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.GREEN));
					left[0]--;
				}, null);
			}
			case "party" -> {
				title(player, "SURPRISE!", net.minecraft.ChatFormatting.LIGHT_PURPLE, "It's a party, just for you", 50);
				hear(player, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1, 1, player.position());
				later(player, 80, () -> {
					ServerPlayer p = find(id);
					if (p == null) return;
					if (ticks % 5 == 0) p.level().sendParticles(p, ParticleTypes.TOTEM_OF_UNDYING, true, true, p.getX(), p.getY() + 1.5, p.getZ(), 14, 0.8, 0.6, 0.8, 0.25);
					if (ticks % 8 == 0) hear(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.8f, TUNE[ticks / 8 % TUNE.length], p.position());
				}, null);
			}
			case "disco" -> later(player, 200, () -> {
				ServerPlayer p = find(id);
				if (p == null) return;
				if (ticks % 2 == 0) {
					double a = ticks * 0.35;
					p.level().sendParticles(p, ParticleTypes.NOTE, true, true, p.getX() + Math.cos(a) * 1.6, p.getY() + 1 + Math.sin(ticks * 0.1) * 0.6, p.getZ() + Math.sin(a) * 1.6, 1, 0, 0, 0, 1);
					p.level().sendParticles(p, ParticleTypes.END_ROD, true, true, p.getX() - Math.cos(a) * 1.6, p.getY() + 1, p.getZ() - Math.sin(a) * 1.6, 1, 0, 0, 0, 0);
				}
				if (ticks % 5 == 0) hear(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.9f, ticks % 20 == 0 ? 0.8f : ticks % 10 == 0 ? 1.2f : 1);
				if (ticks % 10 == 5) hear(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.6f, TUNE[ticks / 10 % TUNE.length], p.position());
			}, null);
			case "villagers" -> later(player, 160, () -> {
				ServerPlayer p = find(id);
				if (p != null && ticks % 14 == 0) hear(p, "entity.villager.ambient", 1, 0.8f + p.getRandom().nextFloat() * 0.5f, p.position().add(p.getRandom().nextInt(7) - 3, 0, p.getRandom().nextInt(7) - 3));
			}, null);
			case "bats" -> {
				List<Entity> bats = new ArrayList<>();
				for (int i = 0; i < 8; i++) {
					var bat = EntityTypes.BAT.create(level, EntitySpawnReason.COMMAND);
					if (bat == null) continue;
					double a = i * Math.PI / 4;
					bat.snapTo(player.getX() + Math.cos(a) * 1.5, player.getY() + 1.5, player.getZ() + Math.sin(a) * 1.5, player.getRandom().nextFloat() * 360, 0);
					level.addFreshEntity(bat);
					bats.add(bat);
				}
				later(player, 200, null, () -> bats.forEach(b -> {
					if (b.isAlive()) b.discard();
				}));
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

	private static final float[] TUNE = {1, 1.26f, 1.5f, 2, 1.5f, 1.26f, 1.12f, 1.5f};

	private static void push(ServerPlayer player, double x, double y, double z) {
		player.setDeltaMovement(x, y, z);
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
	}

	private void tell(ServerPlayer player, String text, net.minecraft.ChatFormatting color) {
		game.flash(player, net.minecraft.network.chat.Component.literal(text).withStyle(color));
	}

	private static void title(ServerPlayer player, String big, net.minecraft.ChatFormatting color, String small, int stay) {
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(0, stay, 10));
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(net.minecraft.network.chat.Component.literal(small).withStyle(net.minecraft.ChatFormatting.GRAY)));
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(net.minecraft.network.chat.Component.literal(big).withStyle(color, net.minecraft.ChatFormatting.BOLD)));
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

	private static void hear(ServerPlayer player, String sound, float volume, float pitch, Vec3 at) {
		BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.withDefaultNamespace(sound)).ifPresent(s -> hear(player, s, volume, pitch, at));
	}

	private static void hear(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		hear(player, sound, volume, pitch, player.position());
	}

	private static void hear(ServerPlayer player, SoundEvent sound, float volume, float pitch, Vec3 at) {
		hear(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch, at);
	}

	private static void hear(ServerPlayer player, Holder<SoundEvent> sound, float volume, float pitch, Vec3 at) {
		player.connection.send(new ClientboundSoundPacket(sound, SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
	}
}
