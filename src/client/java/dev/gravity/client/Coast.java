package dev.gravity.client;

import dev.gravity.Flow;
import dev.gravity.Moves;
import dev.gravity.Singularity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the speed of a move alive through the air, through a landing if you jump out of it, and past whatever is in the
 * way. The game would eat most of it within half a second, and all of it at the first block.
 */
final class Coast {
	private static final double KEEP = 0.985;
	/** Losing this much in one tick was a knock, not drag. */
	private static final double KNOCK = 0.45;
	private static final double SLOWEST = 0.35;
	/** How hard it bends towards where you look while you walk forward. */
	private static final double BEND = 0.1;
	/** Going over the top of a wall gives back this much of the speed that went into it. */
	private static final double OVER_THE_TOP = 0.85;
	private static final int LONGEST_CLIMB = 24;
	private static Vec3 last = Vec3.ZERO;
	/** The speed to go on with once the wall in front ends. */
	private static @Nullable Vec3 waiting;
	private static int waited;
	/** The height to float at inside a black hole. */
	private static double height;
	private static final double HOVER = 0.4;

	private Coast() {
	}

	static void tick(final LocalPlayer player) {
		if (player == null) {
			forget(Vec3.ZERO);
			return;
		}

		hover(player);
		Vec3 moving = player.getDeltaMovement();
		boolean driven = player.hasAttached(Moves.ZIP_TO) || player.getAttachedOrElse(Moves.DIVING, false);
		boolean landed = player.onGround() && !player.input.keyPresses.jump();
		if (driven || landed || !player.getAttachedOrElse(Moves.COASTING, false) || player.isInWater() || player.isPassenger() || player.getAbilities().flying || player.isFallFlying()
			|| player.input.keyPresses.backward()) {
			forget(moving);
			return;
		}

		if (waiting != null) {
			climb(player, moving);
			return;
		}

		double speed = last.horizontalDistance();
		double now = moving.horizontalDistance();
		// The game has already stopped us at the wall. This is about how we came in.
		Vec3 kept = keep(player, moving, speed, now);
		Vec3 wanted = player.horizontalCollision && speed > now ? new Vec3(last.x, moving.y, last.z) : kept;
		Flow.Contact contact = wanted == null || player.isShiftKeyDown() ? null : Flow.meet(player, wanted);
		if (contact == null && wanted != kept && kept != null && !player.isShiftKeyDown()) {
			// Already going along it, and only leaning into it.
			wanted = kept;
			contact = Flow.meet(player, wanted);
		}

		if (contact == null) {
			if (kept == null) {
				forget(moving);
			} else {
				go(player, kept);
			}

			return;
		}

		if (contact.kind() != Flow.Kind.SKIM) {
			waiting = wanted.multiply(1.0, 0.0, 1.0);
			waited = 0;
			CameraFeel.recoil(contact.kind() == Flow.Kind.CLIMB ? 2.2F : -1.2F);
		}

		go(player, contact.velocity());
	}

	/** Weightless in the middle of your own black hole, so the ground can go without you falling after it. Jump to rise, crouch to sink. */
	private static void hover(final LocalPlayer player) {
		if (player.onGround() || !player.getAttachedOrElse(Singularity.ALOFT, false)) {
			height = player.getY() + HOVER;
			return;
		}

		if (player.getAbilities().flying || player.isPassenger() || player.isInWater() || player.isFallFlying() || player.hasAttached(Moves.ZIP_TO)
			|| player.getAttachedOrElse(Moves.DIVING, false) || player.getAttachedOrElse(Moves.COASTING, false)) {
			height = player.getY();
			return;
		}

		height += player.input.keyPresses.jump() ? 0.2 : player.isShiftKeyDown() ? -0.25 : 0.0;
		height = Math.clamp(height, player.getY() - 1.5, player.getY() + 1.5);
		Vec3 moving = player.getDeltaMovement();
		player.setDeltaMovement(moving.x, Math.clamp((height - player.getY()) * 0.18, -0.25, 0.25), moving.z);
	}

	/** Against a wall, or just short of a ledge, until it ends and the run goes on. */
	private static void climb(final LocalPlayer player, final Vec3 moving) {
		Vec3 way = waiting.normalize();
		if (Flow.isFree(player, way.scale(0.45))) {
			// Still in front of the ledge, or past it already. Either way there is room to go.
			Vec3 on = waiting.scale(waited > 4 ? OVER_THE_TOP : 1.0);
			waiting = null;
			go(player, new Vec3(on.x, waited > 4 ? Math.min(moving.y, 0.32) : moving.y, on.z));
		} else if (++waited > LONGEST_CLIMB || moving.y <= 0.0 || player.isShiftKeyDown()) {
			forget(moving);
		} else {
			go(player, new Vec3(way.x * 0.1, moving.y, way.z * 0.1));
		}
	}

	private static @Nullable Vec3 keep(final LocalPlayer player, final Vec3 moving, final double speed, final double now) {
		if (now < speed * KNOCK || now < 1.0E-3) {
			return null;
		}

		double kept = Math.max(now, Math.min(speed * KEEP, Moves.MAX_CARRY));
		if (kept < SLOWEST) {
			return null;
		}

		Vec3 way = new Vec3(moving.x / now, 0.0, moving.z / now);
		if (player.input.keyPresses.forward()) {
			Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
			// Easy turns are free, sharp ones cost speed.
			double turn = way.dot(look);
			if (turn > -0.5) {
				way = way.lerp(look, BEND).normalize();
				kept *= 1.0 - 0.02 * (1.0 - turn);
			}
		}

		return new Vec3(way.x * kept, moving.y, way.z * kept);
	}

	private static void go(final LocalPlayer player, final Vec3 velocity) {
		last = velocity;
		player.setDeltaMovement(velocity);
	}

	private static void forget(final Vec3 moving) {
		last = moving;
		waiting = null;
	}
}
