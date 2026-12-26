package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.gravity.Moves;
import dev.gravity.Stance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * How the glove moves in your own view. Every axis is a spring: moves push it, and it swings back and settles, so
 * actions blend into each other whatever order they come in.
 */
public final class GloveMotion {
	private static final double STIFFNESS = 230.0;
	private static final double DAMPING = 17.0;
	private static final double MAX_STEP = 1.0 / 120.0;
	private static final Spring RIGHT = new Spring();
	private static final Spring UP = new Spring();
	private static final Spring BACK = new Spring();
	private static final Spring PITCH = new Spring();
	private static final Spring YAW = new Spring();
	private static final Spring ROLL = new Spring();
	private static final Spring[] ALL = {RIGHT, UP, BACK, PITCH, YAW, ROLL};
	private static long lastFrame;
	private static long yankUntil;
	private static float lastPitch;
	private static float lastYaw;
	private static int side = 1;

	private GloveMotion() {
	}

	static final class Spring {
		private double value;
		private double speed;
		private double goal;

		private void step(final double seconds) {
			this.speed += ((this.goal - this.value) * STIFFNESS - this.speed * DAMPING) * seconds;
			this.value += this.speed * seconds;
		}

		private void push(final double amount) {
			this.speed = Math.clamp(this.speed + amount, -14.0 * 60.0, 14.0 * 60.0);
		}
	}

	/** Punches forward across the view and recoils. */
	static void punch(final float power) {
		// The other way every time, so rapid fire looks like a flurry and not a stutter.
		side = -side;
		BACK.push(-11.0 * power);
		RIGHT.push(-5.0 * power);
		UP.push(2.6 * power);
		PITCH.push(150.0 * power);
		ROLL.push(side * 420.0 * power);
		YAW.push(120.0 * power);
	}

	/** A hand on the ledge, and over. */
	static void vault() {
		UP.push(-7.0);
		BACK.push(-4.0);
		PITCH.push(-260.0);
		ROLL.push(240.0);
	}

	/** A roll of the wrist, for changing what the hand is about to do. */
	static void flourish() {
		ROLL.push(620.0);
		UP.push(1.6);
		PITCH.push(120.0);
	}

	/** Something came loose, or landed in the hand. */
	static void yank() {
		yankUntil = System.nanoTime() + 130_000_000L;
		BACK.push(4.2);
		UP.push(2.0);
		PITCH.push(230.0);
		ROLL.push(-110.0);
	}

	/** Shaken by an impact close by. */
	static void jolt(final float power) {
		UP.push(-4.5 * power);
		PITCH.push(-130.0 * power);
	}

	static boolean isYanking() {
		return System.nanoTime() < yankUntil;
	}

	/** {@code side} is 1 for the right hand and -1 for the left. */
	public static void apply(final PoseStack pose, final int side, final float partialTicks) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}

		long now = System.nanoTime();
		double seconds = Math.clamp((now - lastFrame) / 1.0E9, 0.0, 0.1);
		lastFrame = now;
		double time = now / 1.0E9 % 3600.0;
		int held = Hud.state().held();
		boolean surfing = player.getVehicle() instanceof dev.gravity.GravityBlock;
		double right = 0.0;
		double up = Math.sin(time * 1.7) * 0.008;
		double back = 0.0;
		double pitch = Math.sin(time * 1.7 + 0.8) * 1.2;
		double yaw = 0.0;
		double roll = Math.sin(time * 1.1) * 1.4;
		double tremble = 0.0;
		Flair.State flair = Flair.of(player.getId());
		if (GravityClient.zipHeldFor() >= 4) {
			// Drawn back like a bowstring.
			float wound = Hud.wound();
			right = 0.02;
			up += 0.05 + wound * 0.04;
			back = 0.05 + wound * 0.16;
			pitch = 14.0 + wound * 10.0;
			roll = -10.0 - wound * 14.0;
			tremble = 0.002 + wound * 0.012;
		} else if (player.hasAttached(Moves.ZIP_TO) || player.getAttachedOrElse(Moves.LAUNCHED, false)) {
			right = -0.2;
			up += 0.1;
			back = -0.24;
			pitch = 18.0;
			roll = 14.0;
			tremble = 0.004;
		} else if (player.getAttachedOrElse(Moves.DIVING, false)) {
			// Fist first.
			right = -0.2;
			up += 0.14;
			back = -0.2;
			pitch = 24.0;
			roll = -14.0;
			tremble = 0.012;
		} else if (flair != null && flair.climbing) {
			// Hand over hand.
			double reach = Math.sin(time * 19.0);
			right = -0.06;
			up += 0.12 + reach * 0.13;
			back = -0.12 - reach * 0.05;
			pitch = 30.0 + reach * 16.0;
			roll = reach * 10.0;
		} else if (flair != null && flair.wall != 0) {
			// Trailing along the wall on its own side, held up for balance on the other.
			boolean touching = flair.wall == side;
			right = touching ? 0.17 : -0.1;
			up += touching ? 0.07 : 0.03;
			back = touching ? -0.12 : 0.03;
			pitch = touching ? 16.0 : 6.0;
			yaw = touching ? -20.0 : 6.0;
			roll = touching ? 38.0 : -16.0;
			tremble = touching ? 0.009 : 0.0;
		} else if (surfing) {
			right = 0.05;
			up -= 0.05 - Math.sin(time * 2.6) * 0.02;
			roll = 24.0;
			pitch = 10.0;
		} else if (held > 0) {
			Stance stance = Stance.byId(Hud.state().stance());
			double load = held / 8.0;
			tremble = 0.0015 + load * 0.003;
			switch (stance) {
				case ORBIT -> {
					// Conducting: the hand circles along with the blocks.
					right = -0.05 + Math.cos(time * 3.8) * 0.018;
					up += 0.05 + Math.sin(time * 3.8) * 0.018;
					pitch += 13.0;
					roll += 5.0;
				}
				case HAMMER -> {
					right = -0.1;
					up += 0.02 - load * 0.03;
					back = -0.06;
					roll = -18.0;
					pitch = 4.0;
				}
				case WALL -> {
					right = -0.14;
					up += 0.12;
					back = -0.12;
					pitch = 34.0;
				}
			}
		} else if (flair != null && flair.gliding) {
			// Swept back by the wind.
			right = 0.06 + Math.sin(time * 5.0) * 0.012;
			up += -0.03 + Math.sin(time * 6.3) * 0.012;
			back = 0.07;
			pitch = -7.0;
			roll = 20.0 + Math.sin(time * 5.0) * 3.0;
		} else if (client.options.keyUse.isDown()) {
			right = -0.08;
			up += 0.05;
			back = -0.16;
			pitch = 10.0;
			tremble = 0.002;
		}

		// The hand has weight: it trails behind when you look around, jump or fall.
		float viewPitch = player.getViewXRot(partialTicks);
		float viewYaw = player.getViewYRot(partialTicks);
		double turn = seconds <= 0.0 ? 0.0 : Mth.wrapDegrees(viewYaw - lastYaw) / seconds;
		double nod = seconds <= 0.0 ? 0.0 : (viewPitch - lastPitch) / seconds;
		lastYaw = viewYaw;
		lastPitch = viewPitch;
		double weight = 1.0 + held * 0.12;
		RIGHT.goal = right - Math.clamp(turn * 0.00022 * weight, -0.09, 0.09) * side;
		UP.goal = up + Math.clamp(nod * 0.00022 * weight, -0.09, 0.09) - Math.clamp(player.getDeltaMovement().y * 0.07, -0.1, 0.1);
		BACK.goal = back;
		PITCH.goal = pitch;
		YAW.goal = yaw + Math.clamp(turn * 0.014 * weight, -8.0, 8.0) * side;
		ROLL.goal = roll + Math.clamp(turn * 0.02 * weight, -12.0, 12.0) * side;
		for (double left = seconds; left > 0.0; left -= MAX_STEP) {
			for (Spring spring : ALL) {
				spring.step(Math.min(MAX_STEP, left));
			}
		}

		tremble += CameraFeel.rush() * 0.008;
		double shakeX = Math.sin(time * 71.0) * tremble;
		double shakeY = Math.sin(time * 83.0 + 1.0) * tremble;
		pose.translate(
			side * Math.clamp(RIGHT.value, -0.55, 0.4) + shakeX, Math.clamp(UP.value, -0.4, 0.4) + shakeY, Math.clamp(BACK.value, -0.6, 0.3)
		);
		pose.rotateDegrees(Axis.XP, (float)Math.clamp(PITCH.value, -50.0, 60.0));
		pose.rotateDegrees(Axis.YP, side * (float)Math.clamp(YAW.value, -35.0, 35.0));
		pose.rotateDegrees(Axis.ZP, side * (float)Math.clamp(ROLL.value, -60.0, 60.0));
	}
}
