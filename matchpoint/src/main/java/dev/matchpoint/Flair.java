package dev.matchpoint;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Particles that everyone nearby sees. */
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
