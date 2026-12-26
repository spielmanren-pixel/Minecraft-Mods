package dev.gravity.client;

import dev.gravity.GravityBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** Impact shake, and leaning into turns while surfing. Follows the vanilla Damage Tilt accessibility slider. */
public final class CameraFeel {
	private static final float MAX_SHAKE = 1.6F;
	private static final float MAX_LEAN = 0.22F;
	private static float shake;
	private static float lean;
	private static float lastYaw;
	private static long lastFrame;

	private CameraFeel() {
	}

	static void shake(final float amount) {
		shake = Math.min(MAX_SHAKE, Math.max(shake, amount));
	}

	public static void update(final float partialTicks) {
		long now = System.nanoTime();
		float seconds = Math.clamp((now - lastFrame) / 1.0E9F, 0.0001F, 0.1F);
		lastFrame = now;
		shake *= (float)Math.exp(-7.5F * seconds);
		LocalPlayer player = Minecraft.getInstance().player;
		float wanted = 0.0F;
		if (player != null) {
			float yaw = player.getViewYRot(partialTicks);
			if (player.getVehicle() instanceof GravityBlock) {
				float turnRate = Mth.wrapDegrees(yaw - lastYaw) / seconds;
				wanted = Math.clamp(turnRate * 0.0011F, -MAX_LEAN, MAX_LEAN);
				if (player.input.keyPresses.right() != player.input.keyPresses.left()) {
					wanted += player.input.keyPresses.right() ? 0.09F : -0.09F;
				}
			}

			lastYaw = yaw;
		}

		lean += (wanted - lean) * (1.0F - (float)Math.exp(-5.0F * seconds));
	}

	private static float strength() {
		return Minecraft.getInstance().options.damageTiltStrength().get().floatValue();
	}

	public static boolean isActive() {
		return shake > 0.01F || Math.abs(lean) > 0.001F;
	}

	public static float yaw() {
		return wobble(47.0) * shake * strength();
	}

	public static float pitch() {
		return wobble(61.0) * shake * strength();
	}

	public static float roll() {
		return (-lean + wobble(39.0) * shake * 0.012F) * strength();
	}

	private static float wobble(final double speed) {
		return (float)Math.sin(System.nanoTime() / 1.0E9 * speed);
	}
}
