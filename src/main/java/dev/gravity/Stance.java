package dev.gravity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How held things are arranged. The server uses these positions for hits and the client evaluates the same
 * formulas every frame, which is why held blocks move at the frame rate rather than the tick rate.
 */
public enum Stance {
	ORBIT(1),
	HAMMER(2),
	WALL(3);

	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));
	private static final double HALF_BLOCK = 0.35;
	public final int unlockLevel;

	Stance(final int unlockLevel) {
		this.unlockLevel = unlockLevel;
	}

	public static Stance byId(final int id) {
		return values()[Math.clamp(id, 0, values().length - 1)];
	}

	public Stance next(final int level) {
		Stance next = values()[(this.ordinal() + 1) % values().length];
		return next.unlockLevel <= level ? next : ORBIT;
	}

	/** Where the middle of thing number {@code index} out of {@code count} belongs, relative to the holder's eyes. */
	public Vec3 offset(final Player holder, final Vec3 eye, final float yaw, final float pitch, final int index, final int count, final double time) {
		return switch (this) {
			case ORBIT -> {
				double angle = time * 0.19 + Math.PI * 2.0 * index / count;
				double radius = 2.3 + count * 0.1;
				yield squeeze(holder, eye, new Vec3(Math.cos(angle) * radius, -0.75 + Math.sin(angle * 2.0 + time * 0.06) * 0.22, Math.sin(angle) * radius));
			}
			case HAMMER -> this.hammerHead(holder, eye, yaw, pitch).add(packed(index, count, time));
			case WALL -> {
				int rows = count > 3 ? 2 : 1;
				int row = index % rows;
				int columns = (count + rows - 1 - row) / rows;
				double across = (index / rows - (columns - 1) / 2.0) * 0.8;
				double up = (row - (rows - 1) / 2.0) * 0.8;
				// Just below the line of sight, so the holder can see over it.
				Vec3 right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
				Vec3 above = Vec3.directionFromRotation(pitch - 90.0F, yaw);
				yield squeeze(holder, eye, Vec3.directionFromRotation(pitch, yaw).scale(2.6).add(right.scale(across)).add(above.scale(up - 0.95)));
			}
		};
	}

	/** Keeps held blocks out of the walls: they come in closer, and lower so that they stay out of the way. */
	private static Vec3 squeeze(final Player holder, final Vec3 eye, final Vec3 offset) {
		HitResult hit = holder.level().clip(new ClipContext(eye, eye.add(offset.scale(1.0 + HALF_BLOCK / offset.length())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, (Entity)holder));
		if (hit.getType() == HitResult.Type.MISS) {
			return offset;
		}

		double part = Math.clamp((hit.getLocation().distanceTo(eye) - HALF_BLOCK) / offset.length(), 0.25, 1.0);
		return new Vec3(offset.x * part, offset.y * part - (1.0 - part) * 0.7, offset.z * part);
	}

	/** The middle of the hammer: at arm's length, further while crouching, and never inside the ground. */
	public Vec3 hammerHead(final Player holder, final Vec3 eye, final float yaw, final float pitch) {
		Vec3 reach = Vec3.directionFromRotation(pitch, yaw).scale(hammerReach(holder));
		HitResult hit = holder.level().clip(new ClipContext(eye, eye.add(reach), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, (Entity)holder));
		return hit.getType() == HitResult.Type.MISS ? reach : hit.getLocation().subtract(eye).scale(0.94);
	}

	public static double hammerReach(final Player holder) {
		return holder.isShiftKeyDown() ? 7.0 : 4.6;
	}

	private static Vec3 packed(final int index, final int count, final double time) {
		if (count == 1) {
			return Vec3.ZERO;
		}

		double y = 1.0 - 2.0 * (index + 0.5) / count;
		double ring = Math.sqrt(1.0 - y * y);
		double angle = GOLDEN_ANGLE * index + time * 0.05;
		double radius = 0.32 + count * 0.04;
		return new Vec3(Math.cos(angle) * ring * radius, y * radius, Math.sin(angle) * ring * radius);
	}
}
