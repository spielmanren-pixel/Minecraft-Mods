package dev.gravity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Tracks thrown mobs and friends, which fly under their own physics but hurt whatever they run into. */
final class Flight {
	private static final int MAX_TICKS = 80;
	private static final int TAKEOFF_TICKS = 4;
	private static final List<Flight> ALL = new ArrayList<>();
	private final Entity entity;
	private final ServerPlayer thrower;
	private final Set<Entity> alreadyHit = new HashSet<>();
	private Vec3 lastPosition;
	private int ticks;

	private Flight(final Entity entity, final ServerPlayer thrower) {
		this.entity = entity;
		this.thrower = thrower;
		this.lastPosition = entity.position();
	}

	static void start(final Entity entity, final ServerPlayer thrower, final Vec3 velocity) {
		Combat.fling(entity, velocity);
		if (entity instanceof Player friend) {
			FallGuard.protect(friend, 160);
		}

		ALL.add(new Flight(entity, thrower));
	}

	static void cancel(final Entity entity) {
		ALL.removeIf(flight -> flight.entity == entity);
	}

	static void tickAll() {
		for (Flight flight : List.copyOf(ALL)) {
			if (!flight.tick()) {
				ALL.remove(flight);
			}
		}
	}

	static void clear() {
		ALL.clear();
	}

	private boolean tick() {
		if (++this.ticks > MAX_TICKS || !this.entity.isAlive() || this.thrower.isRemoved() || !(this.entity.level() instanceof ServerLevel level) || this.thrower.level() != level) {
			return false;
		}

		Vec3 step = this.entity.position().subtract(this.lastPosition);
		this.lastPosition = this.entity.position();
		float mass = Math.min(8.0F, this.entity.getBbWidth() * this.entity.getBbHeight() * 2.0F);
		float damage = (5.0F + mass) * Mastery.power(Mastery.level(this.thrower));
		// Sweep back along the last step so fast throws cannot skip over a target.
		List<LivingEntity> victims = level.getEntitiesOfClass(
			LivingEntity.class,
			this.entity.getBoundingBox().expandTowards(step.reverse()).inflate(0.35),
			e -> e != this.entity && !this.alreadyHit.contains(e) && Combat.canHurt(this.thrower, e)
		);
		for (LivingEntity victim : victims) {
			this.alreadyHit.add(victim);
			Combat.strike(this.thrower, victim, damage, step.scale(0.45).add(0.0, 0.35, 0.0));
			Net.effect(level, Net.Effect.SPARK, victim.getBoundingBox().getCenter(), 1.4F, 0xB58CFF);
			Gravity.sound(level, victim.position(), Sounds.HIT, 1.0F, 1.0F);
			Gravity.grant(this.thrower, "throw");
			if (this.entity instanceof ServerPlayer friend) {
				Combat.trick(this.thrower, "fastball", 15);
				Combat.trick(friend, "fastball", 15);
				Gravity.grant(this.thrower, "fastball");
				Gravity.grant(friend, "fastball");
			}
		}

		// The first few ticks still report the ground they were standing on.
		boolean landed = this.ticks > TAKEOFF_TICKS && this.entity.onGround();
		boolean crashed = !victims.isEmpty() || this.ticks > 1 && this.entity.horizontalCollision || landed;
		if (!crashed) {
			return true;
		}

		if (this.entity instanceof Player) {
			if (landed) {
				Combat.blast(this.thrower, level, this.entity.position().add(0.0, 0.1, 0.0), 3.5, 6.0F, 0.6, 0xB58CFF);
				Gravity.sound(level, this.entity.position(), Sounds.SLAM, 1.0F, 1.0F);
			}

			return !landed;
		}

		if (this.entity instanceof Creeper || this.entity instanceof PrimedTnt) {
			this.entity.discard();
			level.explode(this.entity, level.damageSources().explosion(this.entity, this.thrower), null, this.entity.position(), 3.0F, false, Level.ExplosionInteraction.MOB);
			Combat.trick(this.thrower, "special_delivery", 10);
			return false;
		}

		if (this.entity instanceof AbstractCubeMob && !landed) {
			Combat.fling(this.entity, new Vec3(-step.x * 0.6, 0.6, -step.z * 0.6));
			return true;
		}

		if (this.entity instanceof LivingEntity living && Combat.canHurt(this.thrower, living)) {
			Combat.strike(this.thrower, living, damage * 0.7F, Vec3.ZERO);
		}

		return false;
	}
}
