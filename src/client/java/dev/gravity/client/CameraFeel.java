package dev.gravity.client;

import dev.gravity.GauntletItem;
import dev.gravity.GravityBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Impact shake, and leaning into turns while surfing. Follows the vanilla Damage Tilt accessibility slider. */
public final class CameraFeel {
	private static final float MAX_SHAKE = 1.2F;
	private static final float MAX_LEAN = 0.3F;
	private static final float MAX_KICK = 3.0F;
	/** How much the view widens at full speed. */
	private static final float SPEED_FOV = 0.2F;
	private static float shake;
	private static float kick;
	/** What is shown of the kick. It follows along quickly instead of jumping there. */
	private static float eased;
	private static float punch;
	private static float rush;
	private static float lean;
	private static float windUp;
	private static float lastYaw;
	private static long lastFrame;

	private CameraFeel() {
	}

	static void shake(final float amount) {
		shake = Math.min(MAX_SHAKE, Math.max(shake, amount));
	}

	/** The view jolts up a little and settles again. */
	static void recoil(final float degrees) {
		kick = Math.clamp(kick + degrees, -MAX_KICK, MAX_KICK);
		punch = Math.min(0.09F, punch + Math.abs(degrees) * 0.018F);
	}

	/** From 0 to 1, how much of a blur the world should be. */
	static float rush() {
		return rush;
	}

	public static float fov() {
		return 1.0F + (rush * SPEED_FOV + punch - windUp * 0.14F) * Minecraft.getInstance().options.fovEffectScale().get().floatValue();
	}

	public static void update(final float partialTicks) {
		long now = System.nanoTime();
		float seconds = Math.clamp((now - lastFrame) / 1.0E9F, 0.0001F, 0.1F);
		lastFrame = now;
		shake *= (float)Math.exp(-7.5F * seconds);
		kick *= (float)Math.exp(-13.0F * seconds);
		eased += (kick - eased) * (1.0F - (float)Math.exp(-38.0F * seconds));
		punch *= (float)Math.exp(-9.0F * seconds);
		windUp += (Hud.wound() - windUp) * (1.0F - (float)Math.exp(-(Hud.wound() > 0.0F ? 6.0F : 22.0F) * seconds));
		LocalPlayer player = Minecraft.getInstance().player;
		float speed = player == null || player.isFallFlying() || !GauntletItem.isHolding(player)
			? 0.0F
			: (float)(player.getVehicle() instanceof GravityBlock board ? board.position().distanceTo(new Vec3(board.xo, board.yo, board.zo)) : player.getDeltaMovement().length());
		float wantedRush = Math.clamp((speed - 0.75F) / 1.1F, 0.0F, 1.0F);
		rush += (wantedRush - rush) * (1.0F - (float)Math.exp(-(wantedRush > rush ? 6.0F : 3.5F) * seconds));
		float wanted = 0.0F;
		Flair.State flair = player == null ? null : Flair.of(player.getId());
		if (flair != null) {
			// Away from the wall.
			wanted = flair.wall * -0.17F;
		}

		if (player != null) {
			float yaw = player.getViewYRot(partialTicks);
			if (player.getVehicle() instanceof GravityBlock board) {
				wanted = Math.clamp(BlockVisual.of(board).bank * 0.0075F, -MAX_LEAN, MAX_LEAN);
				if (player.input.keyPresses.right() != player.input.keyPresses.left()) {
					wanted += player.input.keyPresses.right() ? 0.09F : -0.09F;
				}
			}

			lastYaw = yaw;
		}

		lean += (wanted - lean) * (1.0F - (float)Math.exp(-(flair != null && flair.wall != 0 ? 9.0F : 4.0F) * seconds));
	}

	private static float strength() {
		return Minecraft.getInstance().options.damageTiltStrength().get().floatValue();
	}

	public static boolean isActive() {
		return shake > 0.01F || Math.abs(eased) > 0.01F || Math.abs(lean) > 0.001F;
	}

	public static float yaw() {
		return wobble(33.0) * shake * strength();
	}

	public static float pitch() {
		return (wobble(41.0) * shake - eased) * strength();
	}

	public static float roll() {
		return (-lean + wobble(27.0) * shake * 0.012F) * strength();
	}

	private static float wobble(final double speed) {
		return (float)Math.sin(System.nanoTime() / 1.0E9 * speed);
	}
}
