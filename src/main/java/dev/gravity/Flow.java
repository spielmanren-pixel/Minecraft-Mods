package dev.gravity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What a wall does to someone moving fast: it bends the way they are going instead of ending it. */
public final class Flow {
	/** Slower than this, a wall is just a wall. */
	public static final double SLOWEST = 0.5;
	/** The highest ledge to hop over without breaking stride. */
	private static final double MAX_LEDGE = 2.25;
	/** Ledges are seen coming this many ticks ahead, so the hop is over by the time they arrive. */
	private static final double FORESIGHT = 3.0;
	private static final double STEP = 0.25;
	/** Anything straighter than this into a wall goes up it, the rest along it. */
	private static final double HEAD_ON = 0.8;
	private static final double SCRAPE = 0.1;
	private static final double MAX_CLIMB = 1.3;
	private static final double GRAVITY = 0.08;

	private Flow() {
	}

	public enum Kind {
		/** Along the wall. */
		SKIM,
		/** Over a ledge. */
		VAULT,
		/** Straight up. */
		CLIMB
	}

	/** {@code normal} points out of the wall. */
	public record Contact(Kind kind, Vec3 velocity, Vec3 normal) {
	}

	/** Everything that has to fit through: whoever is riding along counts too. */
	public static AABB body(final Entity entity) {
		AABB box = entity.getBoundingBox();
		double top = box.maxY;
		for (Entity rider : entity.getPassengers()) {
			// They stand on top. Where they are right now is a tick behind.
			top = Math.max(top, box.maxY + rider.getBbHeight());
		}

		return box.setMaxY(top);
	}

	public static boolean isFree(final Entity entity, final Vec3 offset) {
		return entity.level().noCollision(entity, body(entity).deflate(1.0E-3).move(offset));
	}

	/** Where to go instead of {@code wanted}, or null if nothing is in the way. */
	public static @Nullable Contact meet(final Entity entity, final Vec3 wanted) {
		double speed = wanted.horizontalDistance();
		if (speed < SLOWEST) {
			return null;
		}

		Vec3 way = new Vec3(wanted.x / speed, 0.0, wanted.z / speed);
		double ahead = Math.max(0.3, speed * FORESIGHT);
		double clear = 0.0;
		while (clear < ahead && isFree(entity, way.scale(clear + STEP))) {
			clear += STEP;
		}

		if (clear >= ahead) {
			return null;
		}

		Vec3 at = way.scale(clear);
		Vec3 normal = normal(entity, at, way);
		Vec3 past = way.scale(clear + 0.6);
		for (double height = STEP; height <= MAX_LEDGE; height += STEP) {
			if (!isFree(entity, at.add(0.0, height, 0.0))) {
				break;
			}

			if (isFree(entity, past.add(0.0, height, 0.0))) {
				double ticks = Math.max(1.0, clear / speed);
				if (wanted.y * ticks - GRAVITY * 0.5 * ticks * ticks > height || entity.onGround() && height <= entity.maxUpStep()) {
					// Clears it anyway.
					return null;
				}

				double hop = Math.max((height + 0.15) / ticks + GRAVITY * 0.5 * ticks, Math.sqrt(2.0 * GRAVITY * (height + 0.3)) * 1.06);
				return new Contact(Kind.VAULT, new Vec3(wanted.x, Math.max(wanted.y, Math.min(hop, 0.95)), wanted.z), normal);
			}
		}

		if (clear > speed) {
			// Not there yet.
			return null;
		}

		double into = -way.dot(normal);
		if (into >= HEAD_ON) {
			return new Contact(Kind.CLIMB, way.scale(0.1).add(0.0, Math.max(wanted.y, Math.clamp(0.45 + speed * 0.4, 0.6, MAX_CLIMB)), 0.0), normal);
		}

		Vec3 along = way.add(normal.scale(into)).normalize().scale(speed * (1.0 - SCRAPE * into));
		// Holding on to the wall a little: it falls slower than it would in the open.
		return new Contact(Kind.SKIM, along.add(0.0, wanted.y < 0.0 ? wanted.y * 0.6 : wanted.y, 0.0), normal);
	}

	private static Vec3 normal(final Entity entity, final Vec3 at, final Vec3 way) {
		Vec3 x = new Vec3(-Math.signum(way.x), 0.0, 0.0);
		Vec3 z = new Vec3(0.0, 0.0, -Math.signum(way.z));
		boolean blockedX = Math.abs(way.x) > 1.0E-4 && !isFree(entity, at.subtract(x.scale(STEP + 0.05)));
		boolean blockedZ = Math.abs(way.z) > 1.0E-4 && !isFree(entity, at.subtract(z.scale(STEP + 0.05)));
		if (blockedX && blockedZ) {
			// Into a corner: there is no along, only up.
			return way.scale(-1.0);
		}

		if (blockedX != blockedZ) {
			return blockedX ? x : z;
		}

		// The very edge of a corner. Slip past on the side that is already the way.
		return Math.abs(way.x) < Math.abs(way.z) ? x : z;
	}

	/** Which wall is within reach, seen from someone facing {@code way}: 1 to the right, -1 to the left, 0 for none. */
	public static int wallBeside(final Entity entity, final Vec3 way) {
		Vec3 right = new Vec3(-way.z, 0.0, way.x).normalize().scale(0.35);
		if (!isFree(entity, right)) {
			return 1;
		}

		return isFree(entity, right.scale(-1.0)) ? 0 : -1;
	}
}
