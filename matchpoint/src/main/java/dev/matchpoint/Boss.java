package dev.matchpoint;

import dev.matchpoint.Contestant.Camp;
import dev.matchpoint.Settings.BossKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** One giant against everyone. It says what it's about to do, so every hit can be dodged. */
final class Boss extends Play {
	private enum Attack { SLAM, LEAP, CALL, HAIL, ROAR, CHARGE }

	private record Kind(String name, EntityType<? extends Mob> type, double size, double speed, double damage, int health, ParticleOptions trail, EntityType<? extends Mob> guard, List<Attack> attacks) {
	}

	/** Something that lands a moment after everyone was warned. */
	private record Landing(Vec3 at, double reach, float damage, int when, boolean jumpable) {
	}

	private static Kind kind(BossKind kind) {
		return switch (kind) {
			case COLOSSUS, RANDOM -> new Kind("The Colossus", EntityTypes.HUSK, 3.6, 0.27, 9, 260, ParticleTypes.CLOUD, EntityTypes.HUSK, List.of(Attack.SLAM, Attack.SLAM, Attack.HAIL, Attack.ROAR, Attack.CALL));
			case BROODMOTHER -> new Kind("The Broodmother", EntityTypes.SPIDER, 3.2, 0.36, 6, 200, ParticleTypes.WITCH, EntityTypes.CAVE_SPIDER, List.of(Attack.LEAP, Attack.LEAP, Attack.CALL, Attack.CALL, Attack.SLAM));
			case WARLORD -> new Kind("The Warlord", EntityTypes.WITHER_SKELETON, 2.4, 0.33, 10, 240, ParticleTypes.FLAME, EntityTypes.VINDICATOR, List.of(Attack.CHARGE, Attack.CHARGE, Attack.SLAM, Attack.ROAR, Attack.CALL));
			case FROST_KING -> new Kind("The Frost King", EntityTypes.STRAY, 2.8, 0.29, 7, 210, ParticleTypes.SNOWFLAKE, EntityTypes.STRAY, List.of(Attack.HAIL, Attack.HAIL, Attack.ROAR, Attack.LEAP, Attack.CALL));
		};
	}

	private Kind kind;
	private Mob boss;
	private final List<Mob> guards = new ArrayList<>();
	private final List<Landing> landings = new ArrayList<>();
	private int nextAttack;
	private Attack doing;
	/** When the attack that was announced happens. */
	private int doesAt;
	private Vec3 aim;
	private boolean angry;
	/** Quarters of its health that are gone. */
	private int quarters;
	private float least = 1;
	private boolean flying;
	private boolean over;

	Boss(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		if (s.difficulty == Settings.Difficulty.PEACEFUL) s.difficulty = Settings.Difficulty.EASY;
		BossKind chosen = s.boss;
		if (chosen == BossKind.RANDOM) chosen = BossKind.values()[1 + game.random().nextInt(BossKind.values().length - 1)];
		kind = kind(chosen);
	}

	@Override
	net.minecraft.world.level.GameType mode() {
		return null;
	}

	@Override
	String subtitle() {
		return "Beat " + kind.name + " together";
	}

	@Override
	void start() {
		nextAttack = Math.max(100, settings().graceSeconds * 20);
		ServerLevel level = game.arenaLevel();
		BlockPos at = game.clearing(level, 2, 7);
		boss = make(kind.type, Vec3.atBottomCenterOf(at));
		if (boss == null) return;
		int players = Math.max(1, game.contestants.size());
		double health = Math.clamp(kind.health * (0.45 + 0.55 * players) * settings().bossHealth / 100.0, 40, 1024);
		base(boss, Attributes.SCALE, kind.size);
		base(boss, Attributes.MAX_HEALTH, health);
		base(boss, Attributes.MOVEMENT_SPEED, kind.speed);
		base(boss, Attributes.ATTACK_DAMAGE, kind.damage);
		base(boss, Attributes.FOLLOW_RANGE, 80);
		base(boss, Attributes.KNOCKBACK_RESISTANCE, 0.9);
		base(boss, Attributes.STEP_HEIGHT, 2);
		base(boss, Attributes.SAFE_FALL_DISTANCE, 100);
		boss.setHealth(boss.getMaxHealth());
		boss.setPersistenceRequired();
		boss.setCustomName(Component.literal(kind.name).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
		boss.setCustomNameVisible(true);
		boss.setGlowingTag(true);
		dress();
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY() + 2, boss.getZ(), 1, 0, 0, 0, 0);
		noise(boss.position(), "entity.wither.spawn", 3, 0.8f);
		game.title(Component.literal(kind.name).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), Component.literal("The ground shows where it will hit").withStyle(ChatFormatting.GRAY), 70);
	}

	private void dress() {
		if (kind.type == EntityTypes.WITHER_SKELETON) wear(EquipmentSlot.MAINHAND, Items.NETHERITE_AXE);
		if (kind.type == EntityTypes.HUSK) {
			wear(EquipmentSlot.HEAD, Items.IRON_HELMET);
			wear(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
			wear(EquipmentSlot.LEGS, Items.IRON_LEGGINGS);
			wear(EquipmentSlot.FEET, Items.IRON_BOOTS);
		}
		if (kind.type == EntityTypes.WITHER_SKELETON) wear(EquipmentSlot.HEAD, Items.GOLDEN_HELMET);
		if (kind.type == EntityTypes.STRAY) wear(EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
	}

	private void wear(EquipmentSlot slot, Item item) {
		boss.setItemSlot(slot, new ItemStack(item));
		boss.setDropChance(slot, 0);
	}

	private Mob make(EntityType<? extends Mob> type, Vec3 at) {
		game.goals.summoning = true;
		try {
			Mob mob = type.spawn(game.arenaLevel(), BlockPos.containing(at), EntitySpawnReason.EVENT);
			if (mob != null) mob.setBaby(false);
			return mob;
		} finally {
			game.goals.summoning = false;
		}
	}

	private static void base(Mob mob, Holder<Attribute> what, double value) {
		AttributeInstance attribute = mob.getAttribute(what);
		if (attribute != null) attribute.setBaseValue(value);
	}

	/** The boss or one of its guards, so the mob settings leave them alone. */
	boolean isPart(Mob mob) {
		return mob == boss || guards.contains(mob);
	}

	private List<ServerPlayer> targets() {
		return game.fighters().stream().map(game::player).filter(p -> p.level() == boss.level()).toList();
	}

	@Override
	void tick() {
		if (boss == null || over) return;
		ServerLevel level = game.arenaLevel();
		if (!boss.isAlive()) {
			over = true;
			for (Mob guard : guards) if (guard.isAlive()) guard.discard();
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY() + 2, boss.getZ(), 4, 1.5, 1.5, 1.5, 0);
			game.fireworks(level, boss.position().add(0, 3, 0), 4);
			noise(boss.position(), "entity.ender_dragon.death", 2, 1.3f);
			game.finish(Optional.of(Camp.DEFENDERS));
			return;
		}
		guards.removeIf(m -> !m.isAlive());
		if (game.starts != null) {
			for (Mob guard : guards) if (guard.getY() < game.center.getY() - game.deathDepth) guard.hurtServer(level, guard.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
			// It never ends in a pit: it climbs right back to the middle.
			if (boss.getY() < game.center.getY() - 6) back();
		}
		if (boss.position().distanceTo(Vec3.atCenterOf(game.center)) > game.reach() + 6) back();
		List<ServerPlayer> targets = targets();
		if (targets.isEmpty()) return;
		if (every(20) && (boss.getTarget() == null || !boss.getTarget().isAlive() || boss.getTarget().distanceToSqr(boss) > 900 || game.random().nextInt(8) == 0)) boss.setTarget(targets.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(boss))).orElseThrow());
		if (every(40)) for (Mob guard : guards) if (guard.getTarget() == null) guard.setTarget(targets.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(guard))).orElseThrow());
		if (every(3)) level.sendParticles(kind.trail, boss.getX(), boss.getY() + kind.size * 0.9, boss.getZ(), angry ? 6 : 2, 0.7, kind.size / 2, 0.7, 0.01);
		mood(targets);
		land(level);
		if (doing != null) {
			warn(level);
			if (game.clock >= doesAt) {
				strike(level, targets);
				doing = null;
				nextAttack = game.clock + (angry ? 50 : 90) + game.random().nextInt(40);
			}
			return;
		}
		if (flying && boss.onGround()) {
			flying = false;
			hit(boss.position(), 5.5, 7, true);
		}
		if (game.clock < nextAttack) return;
		doing = kind.attacks.get(game.random().nextInt(kind.attacks.size()));
		if (doing == Attack.CALL && guards.size() >= 3 + targets.size()) doing = Attack.SLAM;
		ServerPlayer at = targets.get(game.random().nextInt(targets.size()));
		if (doing == Attack.SLAM && boss.distanceTo(at) > 14) doing = kind.attacks.contains(Attack.LEAP) ? Attack.LEAP : kind.attacks.contains(Attack.CHARGE) ? Attack.CHARGE : Attack.HAIL;
		aim = doing == Attack.SLAM || doing == Attack.ROAR || doing == Attack.CALL ? boss.position() : at.position();
		doesAt = game.clock + (angry ? 22 : 30);
		String says = switch (doing) {
			case SLAM -> "Fists up! Jump or run!";
			case LEAP -> "It's going to jump on " + at.getPlainTextName() + "!";
			case CALL -> "It calls for help!";
			case HAIL -> "Look up!";
			case ROAR -> "It's taking a deep breath...";
			case CHARGE -> "It's going to charge at " + at.getPlainTextName() + "!";
		};
		for (ServerPlayer p : targets) game.flash(p, Component.literal(says).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		noise(boss.position(), "entity.ravager.roar", 2, angry ? 1.1f : 0.8f);
	}

	private void back() {
		ServerLevel level = game.arenaLevel();
		BlockPos at = game.clearing(level, 2, 7);
		boss.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		boss.setDeltaMovement(Vec3.ZERO);
		flying = false;
	}

	/** It gets angrier the less health it has, and drops something for everyone on the way. */
	private void mood(List<ServerPlayer> targets) {
		least = Math.min(least, boss.getHealth() / boss.getMaxHealth());
		int gone = Math.min(3, (int) ((1 - least) * 4));
		while (quarters < gone) {
			quarters++;
			for (ServerPlayer p : targets) {
				Game.hand(p, new ItemStack(Items.GOLDEN_APPLE));
				p.heal(6);
			}
			game.arenaLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, boss.getX(), boss.getY() + kind.size, boss.getZ(), 60, 1, 1, 1, 0.3);
			game.broadcast(Component.literal("It's hurt! Everyone gets a golden apple and some health.").withStyle(ChatFormatting.GOLD));
			game.sound(SoundEvents.PLAYER_LEVELUP, 1);
		}
		if (angry || least > 0.34f) return;
		angry = true;
		base(boss, Attributes.MOVEMENT_SPEED, kind.speed * 1.25);
		base(boss, Attributes.ATTACK_DAMAGE, kind.damage * 1.25);
		game.title(Component.empty(), Component.literal(kind.name + " is furious!").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), 50);
		noise(boss.position(), "entity.ender_dragon.growl", 3, 0.9f);
	}

	/** A ring on the ground where something is about to hit. */
	private void circle(ServerLevel level, Vec3 at, double reach, ParticleOptions what) {
		int dots = (int) (reach * 7);
		for (int i = 0; i < dots; i++) level.sendParticles(what, at.x + Math.cos(Math.TAU * i / dots) * reach, at.y + 0.15, at.z + Math.sin(Math.TAU * i / dots) * reach, 1, 0, 0, 0, 0);
	}

	private void warn(ServerLevel level) {
		if (!every(4)) return;
		switch (doing) {
			case SLAM -> circle(level, boss.position(), 7, ParticleTypes.FLAME);
			case LEAP -> circle(level, aim, 5.5, ParticleTypes.FLAME);
			case ROAR -> circle(level, boss.position(), 11, ParticleTypes.CLOUD);
			case CHARGE -> {
				Vec3 way = away(boss.position(), aim);
				for (int i = 1; i < 14; i++) level.sendParticles(ParticleTypes.FLAME, boss.getX() + way.x * i, boss.getY() + 0.2, boss.getZ() + way.z * i, 2, 0.3, 0, 0.3, 0);
			}
			default -> level.sendParticles(kind.trail, boss.getX(), boss.getY() + kind.size * 2, boss.getZ(), 12, 0.8, 0.4, 0.8, 0.05);
		}
		if (doing == Attack.SLAM || doing == Attack.CALL || doing == Attack.ROAR) boss.getNavigation().stop();
	}

	private void strike(ServerLevel level, List<ServerPlayer> targets) {
		Flair.swing(boss);
		switch (doing) {
			case SLAM -> hit(boss.position(), 7, 9, true);
			case LEAP -> {
				Vec3 way = aim.subtract(boss.position());
				double far = Math.sqrt(way.x * way.x + way.z * way.z);
				boss.setDeltaMovement(way.x * 0.07, 0.75 + Math.min(0.35, far * 0.012), way.z * 0.07);
				boss.setOnGround(false);
				flying = true;
			}
			case CHARGE -> {
				Vec3 way = away(boss.position(), aim);
				boss.setDeltaMovement(way.x * 2.1, 0.25, way.z * 2.1);
				for (int i = 1; i <= 4; i++) landings.add(new Landing(boss.position().add(way.x * i * 3, 0, way.z * i * 3), 2.4, 8, game.clock + i * 3, false));
			}
			case CALL -> {
				int many = 1 + targets.size() + (angry ? 1 : 0);
				for (int i = 0; i < many; i++) {
					double angle = Math.TAU * i / many;
					BlockPos near = BlockPos.containing(boss.getX() + Math.cos(angle) * 4, boss.getY(), boss.getZ() + Math.sin(angle) * 4);
					if (!level.getBlockState(near).getCollisionShape(level, near).isEmpty()) near = near.above(2);
					Mob guard = make(kind.guard, Vec3.atBottomCenterOf(near));
					if (guard == null) continue;
					level.sendParticles(ParticleTypes.POOF, guard.getX(), guard.getY() + 0.5, guard.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
					guards.add(guard);
				}
			}
			case HAIL -> {
				int each = angry ? 4 : 3;
				for (ServerPlayer p : targets) for (int i = 0; i < each; i++) {
					// The first one goes right for them, the others where they might run to.
					double out = i == 0 ? 0 : 2 + game.random().nextDouble() * 4, angle = game.random().nextDouble() * Math.TAU;
					landings.add(new Landing(ground(level, p.position().add(Math.cos(angle) * out, 0, Math.sin(angle) * out)), 2.6, 7, game.clock + 30 + i * 6, false));
				}
			}
			case ROAR -> {
				noise(boss.position(), "entity.ender_dragon.growl", 3, 1.2f);
				for (ServerPlayer p : targets) {
					double far = p.distanceTo(boss);
					if (far > 11) continue;
					Vec3 way = away(boss.position(), p.position());
					push(p, way.x * (1.5 - far * 0.06), 0.55, way.z * (1.5 - far * 0.06));
					p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, false));
					if (kind.trail == ParticleTypes.SNOWFLAKE) p.setTicksFrozen(200);
				}
			}
		}
	}

	/** Jumps over what can be jumped, runs from the rest, and fights in between. */
	@Override
	boolean bot(Brain b) {
		if (boss == null || !boss.isAlive()) return true;
		Vec3 me = b.me.position();
		boolean awake = b.level > 0 || b.name.length() % 2 == 0;
		for (Landing landing : landings) {
			if (!awake || Math.hypot(me.x - landing.at.x, me.z - landing.at.z) > landing.reach + 1) continue;
			b.move(me.subtract(landing.at).add(0.01, 0, 0), true);
			return true;
		}
		if (doing != null && awake) {
			int in = doesAt - game.clock;
			double near = Math.hypot(me.x - boss.getX(), me.z - boss.getZ());
			if (doing == Attack.SLAM && near < 7.5) {
				if (in == 4) b.jump();
				if (near > 4.5) b.move(me.subtract(boss.position()), true);
				b.look(Brain.middle(boss));
				b.hit(boss);
				return true;
			}
			if (doing == Attack.LEAP && Math.hypot(me.x - aim.x, me.z - aim.z) < 6.5) {
				b.move(me.subtract(aim).add(0.01, 0, 0), true);
				return true;
			}
			if (doing == Attack.CHARGE && in < 16) {
				Vec3 way = away(boss.position(), aim), to = me.subtract(boss.position());
				double off = to.x * -way.z + to.z * way.x;
				if (Math.abs(off) < 3.5 && to.x * way.x + to.z * way.z > 0) {
					b.move(new Vec3(-way.z, 0, way.x).scale(off < 0 ? -1 : 1), true);
					return true;
				}
			}
		}
		if (flying && Math.hypot(me.x - boss.getX(), me.z - boss.getZ()) < 6 && awake && boss.getDeltaMovement().y < -0.3) b.jump();
		if (b.health() < 0.35f && b.far(boss) < 12 && b.mend()) {
			b.move(me.subtract(boss.position()), false);
			return true;
		}
		Mob guard = guards.stream().filter(m -> m.isAlive() && b.far(m) < 7).min(Comparator.comparingDouble(b::far)).orElse(null);
		b.fight(guard != null ? guard : boss);
		return true;
	}

	private Vec3 ground(ServerLevel level, Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at).above(3).mutable();
		for (int i = 0; i < 12 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); i++) pos.move(0, -1, 0);
		return Vec3.atBottomCenterOf(pos);
	}

	/** Whatever was announced lands now, or still shows where it will. */
	private void land(ServerLevel level) {
		for (Iterator<Landing> it = landings.iterator(); it.hasNext();) {
			Landing landing = it.next();
			if (game.clock < landing.when) {
				if (every(5)) circle(level, landing.at, landing.reach, kind.trail == ParticleTypes.SNOWFLAKE ? ParticleTypes.SNOWFLAKE : ParticleTypes.FLAME);
				level.sendParticles(ParticleTypes.LAVA, landing.at.x, landing.at.y + (landing.when - game.clock) * 0.5, landing.at.z, 1, 0, 0, 0, 0);
				continue;
			}
			it.remove();
			hit(landing.at, landing.reach, landing.damage, landing.jumpable);
		}
	}

	/** Hurts and throws everyone in a circle. Whoever is in the air at the right moment gets away with it. */
	private void hit(Vec3 at, double reach, float damage, boolean jumpable) {
		ServerLevel level = game.arenaLevel();
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, (int) (reach * 2), reach / 2.5, 0.1, reach / 2.5, 0);
		noise(at, "entity.generic.explode", 1.2f, 1.1f);
		for (ServerPlayer p : targets()) {
			double dx = p.getX() - at.x, dz = p.getZ() - at.z;
			if (dx * dx + dz * dz > reach * reach || Math.abs(p.getY() - at.y) > 4) continue;
			if (jumpable && !p.onGround() && p.getY() > at.y + 0.2) {
				game.flash(p, Component.literal("Dodged!").withStyle(ChatFormatting.GREEN));
				continue;
			}
			p.hurtServer(level, boss.damageSources().mobAttack(boss), angry ? damage * 1.2f : damage);
			Vec3 way = away(at, p.position());
			push(p, way.x * 0.7, 0.55, way.z * 0.7);
		}
	}

	@Override
	String barText() {
		if (boss == null) return "Get ready";
		return kind.name + "  -  " + Math.round(100 * Math.max(0, boss.getHealth()) / boss.getMaxHealth()) + "%" + (guards.isEmpty() ? "" : "  -  " + guards.size() + (guards.size() == 1 ? " guard" : " guards"));
	}

	@Override
	float progress() {
		return boss == null ? 1 : Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0f, 1f);
	}

	@Override
	String verdict(boolean won) {
		return won ? "You beat " + kind.name + "!" : kind.name + " wins";
	}

	@Override
	String together(boolean won) {
		return won ? "in " + Game.clockText(game.clock) : "It had " + Math.round(100 * least) + "% health left";
	}

	/** For the tests. */
	Mob mob() {
		return boss;
	}

	@Override
	void end() {
		if (boss != null && boss.isAlive()) boss.discard();
		guards.stream().filter(Mob::isAlive).forEach(Mob::discard);
	}
}
