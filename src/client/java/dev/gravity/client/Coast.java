package dev.gravity.client;

import dev.gravity.Moves;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Keeps the speed of a move alive through the air, and through a landing if you jump out of it. The game would eat most of it within half a second. */
final class Coast {
	private static final double KEEP = 0.985;
	/** Losing this much in one tick was a knock or a wall, not drag. */
	private static final double KNOCK = 0.45;
	private static final double SLOWEST = 0.35;
	/** How hard it bends towards where you look while you walk forward. */
	private static final double BEND = 0.07;
	private static double speed;

	private Coast() {
	}

	static void tick(final LocalPlayer player) {
		if (player == null) {
			speed = 0.0;
			return;
		}

		Vec3 moving = player.getDeltaMovement();
		Vec3 flat = moving.multiply(1.0, 0.0, 1.0);
		double now = flat.length();
		boolean driven = player.hasAttached(Moves.ZIP_TO) || player.getAttachedOrElse(Moves.LAUNCHED, false) || player.getAttachedOrElse(Moves.DIVING, false);
		boolean landed = player.onGround() && !player.input.keyPresses.jump();
		if (driven || landed || !player.getAttachedOrElse(Moves.COASTING, false) || player.isInWater() || player.isPassenger() || player.getAbilities().flying || player.isFallFlying()
			|| player.horizontalCollision || player.input.keyPresses.backward() || now < speed * KNOCK || now < 1.0E-3) {
			speed = now;
			return;
		}

		double kept = Math.max(now, Math.min(speed * KEEP, Moves.MAX_CARRY));
		if (kept < SLOWEST) {
			speed = now;
			return;
		}

		Vec3 way = flat.normalize();
		if (player.input.keyPresses.forward()) {
			Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
			// Easy turns are free, sharp ones cost speed.
			double turn = way.dot(look);
			if (turn > -0.5) {
				way = way.lerp(look, BEND).normalize();
				kept *= 1.0 - 0.02 * (1.0 - turn);
			}
		}

		speed = kept;
		player.setDeltaMovement(way.x * kept, moving.y, way.z * kept);
	}
}
