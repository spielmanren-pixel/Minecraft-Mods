package dev.gravity.client;

import dev.gravity.GravityBlock;
import dev.gravity.Stance;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Where a gravity block is drawn. Held blocks are placed from their holder's view every frame and eased with
 * frame-rate independent springs, so they glide at any FPS and changing stance flows instead of snapping.
 */
final class BlockVisual {
	private static final double TRAIL_SECONDS = 0.22;
	private static final int MAX_TRAIL = 24;
	/** How long a block strains against the ground before it comes loose. Only for show: it can be thrown at once. */
	private static final double RIP_SECONDS = 0.2;
	private static final double MAX_STEP = 1.0 / 120.0;
	Vec3 position;
	final Quaternionf rotation = new Quaternionf();
	float scale = 1.0F;
	/** Stretched along this direction, by this factor. */
	Vec3 direction = new Vec3(0.0, 1.0, 0.0);
	float stretch = 1.0F;
	private float scaleSpeed;
	/** Degrees of lean, positive while turning right. */
	float bank;
	private float yaw;
	private Vec3 boardBefore;
	private Vec3 drift = Vec3.ZERO;
	private Vec3 previous;
	private final long born = System.nanoTime();
	final Deque<Dot> trail = new ArrayDeque<>();
	/** Looking up a biome is slow, so it is kept until the block is somewhere else. */
	Holder<Biome> biome;
	BlockPos biomeAt = BlockPos.ZERO;
	private Vec3 fromEye = Vec3.ZERO;
	private Vec3 slack = Vec3.ZERO;
	Vec3 jitter = Vec3.ZERO;
	private float spin;
	private GravityBlock.Mode mode;
	private int holder = -1;
	private long lastFrame;

	record Dot(Vec3 position, Vec3 side, long time) {
	}

	private BlockVisual(final Vec3 position) {
		this.position = position;
		this.lastFrame = System.nanoTime();
	}

	static BlockVisual of(final GravityBlock block) {
		if (block.visual instanceof BlockVisual visual) {
			return visual;
		}

		BlockVisual visual = new BlockVisual(block.center());
		block.visual = visual;
		return visual;
	}

	void update(final GravityBlock block, final float partialTicks) {
		long now = System.nanoTime();
		double seconds = Math.clamp((now - this.lastFrame) / 1.0E9, 0.0, 0.1);
		this.lastFrame = now;
		GravityBlock.Mode mode = block.mode();
		boolean changed = mode != this.mode || block.holderId() != this.holder;
		this.mode = mode;
		this.holder = block.holderId();

		Entity holder = block.level().getEntity(this.holder);
		boolean aligned = mode == GravityBlock.Mode.BOARD || mode == GravityBlock.Mode.HELD && block.stance() == Stance.WALL;
		if (mode == GravityBlock.Mode.HELD && holder instanceof Player player) {
			Vec3 eye = player.getEyePosition(partialTicks);
			if (changed) {
				this.fromEye = this.position.subtract(eye);
				this.drift = Vec3.ZERO;
				this.scaleSpeed += 3.5F;
			}

			Vec3 wanted = block.stance().offset(
				player, eye, player.getViewYRot(partialTicks), player.getViewXRot(partialTicks), block.slotIndex(), block.slotCount(), block.level().getGameTime() + (double)partialTicks
			);
			double ripping = Math.clamp(1.0 - (now - this.born) / 1.0E9 / RIP_SECONDS, 0.0, 1.0);
			if (ripping > 0.0) {
				// Shudders and creeps upwards, then lets go all at once.
				this.fromEye = this.position.add(0.0, seconds * 1.6, 0.0).subtract(eye);
				double time = now / 1.0E9 % 3600.0;
				double shake = 0.05 * (1.0 - ripping * 0.5);
				this.position = eye.add(this.fromEye);
				this.jitter = new Vec3(Math.sin(time * 97.0) * shake, 0.0, Math.sin(time * 113.0 + 2.0) * shake);
				this.stretch = 1.0F + 0.25F * (float)(1.0 - ripping);
				this.direction = new Vec3(0.0, 1.0, 0.0);
			} else {
				this.jitter = Vec3.ZERO;
				// A spring, so blocks swing past their place a little and settle.
				for (double left = seconds; left > 0.0; left -= MAX_STEP) {
					double step = Math.min(MAX_STEP, left);
					this.drift = this.drift.add(wanted.subtract(this.fromEye).scale(170.0 * step)).scale(1.0 - 18.0 * step);
					this.fromEye = this.fromEye.add(this.drift.scale(step));
				}

				this.position = eye.add(this.fromEye);
			}
		} else {
			Vec3 actual = block.getPosition(partialTicks).add(0.0, block.getBbHeight() / 2.0, 0.0);
			if (changed) {
				this.slack = this.position.subtract(actual);
				this.jitter = Vec3.ZERO;
				this.scaleSpeed += 4.0F;
			}

			this.slack = this.slack.scale(1.0 - ease(mode == GravityBlock.Mode.BOARD ? 9.0 : 14.0, seconds));
			this.position = actual.add(this.slack);
		}

		if (aligned && holder != null) {
			this.yaw = -holder.getViewYRot(partialTicks) * Mth.DEG_TO_RAD;
			float yaw = -holder.getViewYRot(partialTicks) * Mth.DEG_TO_RAD;
			float pitch = holder.getViewXRot(partialTicks) * Mth.DEG_TO_RAD;
			Quaternionf wanted = new Quaternionf().rotationYXZ(yaw, mode == GravityBlock.Mode.BOARD ? pitch * 0.7F : pitch, 0.0F);
			if (mode == GravityBlock.Mode.BOARD) {
				// Banks into turns: the further the nose points away from where the weight is going, the steeper.
				Vec3 going = block.getPosition(partialTicks).subtract(this.boardBefore == null ? block.getPosition(partialTicks) : this.boardBefore);
				this.boardBefore = block.getPosition(partialTicks);
				double speed = seconds <= 0.0 ? 0.0 : going.horizontalDistance() / seconds / 20.0;
				float off = speed < 0.05 ? 0.0F : Mth.wrapDegrees(holder.getViewYRot(partialTicks) - (float)Math.toDegrees(Math.atan2(-going.x, going.z)));
				float steep = Math.clamp(off, -60.0F, 60.0F) * (float)Math.min(1.0, speed * 1.3);
				this.bank += (Math.clamp(steep, -42.0F, 42.0F) - this.bank) * (float)ease(5.0, seconds);
				double sway = now / 1.0E9 % 3600.0;
				wanted.rotateZ((this.bank + (float)Math.sin(sway * 1.9) * 2.5F) * Mth.DEG_TO_RAD).rotateX((float)Math.sin(sway * 1.3) * 0.035F);
			}

			this.rotation.slerp(wanted, (float)ease(mode == GravityBlock.Mode.BOARD ? 7.0 : 12.0, seconds));
			this.spin = 0.0F;
		} else {
			float wantedSpin = mode == GravityBlock.Mode.THROWN ? 9.0F : mode == GravityBlock.Mode.DEBRIS ? 3.5F : 1.3F;
			this.spin += (wantedSpin - this.spin) * (float)ease(6.0, seconds);
			float tilt = (block.getId() * 37 % 100) / 100.0F;
			Vec3 axis = new Vec3(0.35 + tilt, 1.0 - tilt * 0.5, 0.6 - tilt).normalize();
			this.rotation.rotateAxis(this.spin * (float)seconds, (float)axis.x, (float)axis.y, (float)axis.z);
		}

		float wantedScale = switch (mode) {
			case HELD -> switch (block.stance()) {
				case ORBIT -> 0.62F;
				case HAMMER -> 0.62F;
				case WALL -> 0.78F;
			};
			case DEBRIS -> 0.5F;
			default -> 1.0F;
		};
		// Pops a little when it changes hands.
		for (double left = seconds; left > 0.0; left -= MAX_STEP) {
			float step = (float)Math.min(MAX_STEP, left);
			this.scaleSpeed += ((wantedScale - this.scale) * 220.0F - this.scaleSpeed * 17.0F) * step;
			this.scale += this.scaleSpeed * step;
		}

		if (seconds > 0.0) {
			Vec3 moved = this.previous == null ? Vec3.ZERO : this.position.subtract(this.previous).scale(1.0 / seconds);
			boolean flying = mode == GravityBlock.Mode.THROWN || mode == GravityBlock.Mode.DEBRIS;
			float wantedStretch = flying ? 1.0F + (float)Math.min(0.45, moved.length() * 0.011) : 1.0F;
			if (flying && moved.lengthSqr() > 1.0) {
				this.direction = moved.normalize();
			}

			this.stretch += (wantedStretch - this.stretch) * (float)ease(16.0, seconds);
		}

		this.previous = this.position;
		this.leaveTrail(mode, now);
	}

	private void leaveTrail(final GravityBlock.Mode mode, final long now) {
		while (!this.trail.isEmpty() && (now - this.trail.peekLast().time) / 1.0E9 > TRAIL_SECONDS) {
			this.trail.removeLast();
		}

		boolean streaking = mode == GravityBlock.Mode.THROWN || mode == GravityBlock.Mode.BOARD || mode == GravityBlock.Mode.DEBRIS;
		if (streaking && (this.trail.isEmpty() || this.trail.peekFirst().position.distanceToSqr(this.position) > 0.05)) {
			this.trail.addFirst(new Dot(this.position, new Vec3(1.0, 0.0, 0.0).yRot(this.holder >= 0 && mode == GravityBlock.Mode.BOARD ? this.yaw : 0.0F), now));
			if (this.trail.size() > MAX_TRAIL) {
				this.trail.removeLast();
			}
		}
	}

	/** How far to move towards a goal this frame, for the same motion at any frame rate. */
	static double ease(final double speed, final double seconds) {
		return 1.0 - Math.exp(-speed * seconds);
	}
}
