package dev.matchpoint;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Bursts of particles that everyone nearby sees: someone's own kill and win effects, and everything else that sparkles. */
final class Flair {
	private Flair() {
	}

	/** An arm swing that everyone near sees. */
	static void swing(net.minecraft.world.entity.LivingEntity who) {
		who.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
	}

	/** One that everyone sees except whoever does it. */
	static void swingUnseen(net.minecraft.world.entity.LivingEntity who) {
		who.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
	}

	/** By the names in {@link Prefs}. */
	static void burst(ServerLevel level, Vec3 at, String name, int count) {
		switch (name) {
			case "Souls" -> send(level, ParticleTypes.SOUL_FIRE_FLAME, at, count, 0.3, 0.5, 0.04);
			case "Sparks" -> send(level, ParticleTypes.FIREWORK, at, count, 0.2, 0.3, 0.15);
			case "Hearts" -> send(level, ParticleTypes.HEART, at, count / 2, 0.6, 0.6, 0);
			case "Confetti" -> send(level, ParticleTypes.TOTEM_OF_UNDYING, at, count * 2, 0.3, 0.4, 0.35);
			case "Notes" -> send(level, ParticleTypes.NOTE, at, count, 0.8, 0.7, 1);
			case "Petals" -> send(level, ParticleTypes.CHERRY_LEAVES, at.add(0, 1, 0), count * 2, 0.8, 0.4, 0);
			case "Embers" -> {
				send(level, ParticleTypes.FLAME, at, count, 0.3, 0.5, 0.06);
				send(level, ParticleTypes.LAVA, at, count / 4, 0.2, 0.3, 0);
			}
			case "Magic" -> send(level, ParticleTypes.WITCH, at, count * 2, 0.4, 0.7, 0.2);
			case "Snow" -> send(level, ParticleTypes.SNOWFLAKE, at, count * 2, 0.5, 0.6, 0.08);
			default -> {
			}
		}
	}

	static void send(ServerLevel level, ParticleOptions what, Vec3 at, int count, double wide, double high, double speed) {
		level.sendParticles(what, at.x, at.y, at.z, count, wide, high, wide, speed);
	}

	/** A flat circle on the ground, for showing where something is about to happen. */
	static void ring(ServerLevel level, ParticleOptions what, Vec3 at, double radius, int points) {
		for (int i = 0; i < points; i++) {
			double a = Math.PI * 2 * i / points;
			level.sendParticles(what, at.x + Math.cos(a) * radius, at.y, at.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	/** A straight line, for beams and hooks. */
	static void line(ServerLevel level, ParticleOptions what, Vec3 from, Vec3 to, double gap) {
		Vec3 way = to.subtract(from);
		double far = way.length();
		for (double d = 0; d < far; d += gap) {
			Vec3 at = from.add(way.scale(d / far));
			level.sendParticles(what, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		}
	}
}
