package dev.gravity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The wave that rolls through the ground after something heavy lands. It hits what stands on it, when it gets there, so a well-timed jump clears it. */
public final class Slam {
	public static final double MAX_RADIUS = 12.0;
	public static final double WIDTH = 1.15;
	/** Anything this close is hit by the landing itself, in the air or not. */
	private static final double CORE = 2.5;
	private static final double RIM_DAMAGE = 0.4;
	private static final double SIZE_TO_RADIUS = 1.05;
	private static final List<Slam> ALL = new ArrayList<>();
	private final ServerPlayer owner;
	private final ServerLevel level;
	private final Vec3 at;
	private final double radius;
	private final float damage;
	private final double launch;
	private final Set<LivingEntity> hit = new HashSet<>();
	private int ticks;

	private Slam(final ServerPlayer owner, final Vec3 at, final double radius, final float damage, final double launch) {
		this.owner = owner;
		this.level = owner.level();
		this.at = at;
		this.radius = radius;
		this.damage = damage;
		this.launch = launch;
	}

	/** The radius of the wave that belongs to a shockwave effect of this size. */
	public static double radius(final float size) {
		return Math.min(MAX_RADIUS, size * SIZE_TO_RADIUS);
	}

	public static double seconds(final double radius) {
		return 0.3 + radius * 0.05;
	}

	/** Where the top of the wave is, from 0 to 1 of its time. Clients draw it with the same formula. */
	public static double crest(final double radius, final double progress) {
		return (1.0 - (1.0 - progress) * (1.0 - progress)) * (radius + WIDTH) - WIDTH * 0.4;
	}

	static void start(final ServerPlayer owner, final Vec3 at, final double radius, final float damage, final double launch, final int color, final LivingEntity... spared) {
		Slam slam = new Slam(owner, at, Math.min(MAX_RADIUS, radius), damage, launch);
		slam.hit.addAll(List.of(spared));
		for (LivingEntity victim : Combat.victims(owner, owner.level(), at, CORE)) {
			slam.strike(victim, 1.0);
		}

		ALL.add(slam);
		Net.effect(owner.level(), Net.Effect.SHOCKWAVE, at, (float)(slam.radius / SIZE_TO_RADIUS), color);
	}

	static void tickAll() {
		ALL.removeIf(slam -> !slam.tick());
	}

	static void clear() {
		ALL.clear();
	}

	private boolean tick() {
		if (this.owner.isRemoved() || this.owner.level() != this.level) {
			return false;
		}

		double progress = ++this.ticks / 20.0 / seconds(this.radius);
		double reach = Math.min(this.radius, crest(this.radius, Math.min(1.0, progress)) + WIDTH * 0.5);
		double tail = crest(this.radius, Math.min(1.0, Math.max(0.0, progress - 0.05 / seconds(this.radius)))) - WIDTH;
		for (LivingEntity victim : Combat.victims(this.owner, this.level, this.at, this.radius + 1.0)) {
			Vec3 to = victim.position().subtract(this.at);
			double distance = to.horizontalDistance() - victim.getBbWidth() * 0.5;
			if (distance <= reach && distance >= tail && victim.onGround() && !victim.isPassenger() && Math.abs(to.y) < 2.0) {
				this.strike(victim, 1.0 - (1.0 - RIM_DAMAGE) * Math.max(0.0, distance) / this.radius);
			}
		}

		return progress < 1.0;
	}

	private void strike(final LivingEntity victim, final double part) {
		if (!this.hit.add(victim)) {
			return;
		}

		Vec3 away = victim.position().subtract(this.at).multiply(1.0, 0.0, 1.0);
		Vec3 push = (away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize().scale(this.launch * 0.7)).add(0.0, this.launch, 0.0);
		Combat.strike(this.owner, victim, (float)(this.damage * part), Telekinesis.isImmovable(victim) ? Vec3.ZERO : push.scale(part));
		Net.effect(this.level, Net.Effect.SPARK, victim.getBoundingBox().getCenter(), 1.2F, 0xFFD27A);
	}
}
