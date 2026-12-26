package dev.gravity.client.mixin;

import dev.gravity.client.CameraFeel;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private float xRot;
	@Shadow
	private float yRot;
	@Shadow
	private float fov;
	@Shadow
	private Vec3 position;
	@Unique
	private float gravitygauntlet$fov;
	@Unique
	private float gravitygauntlet$roll;
	@Unique
	private float gravitygauntlet$pitch;
	@Unique
	private float gravitygauntlet$yaw;
	@Unique
	private Vec3 gravitygauntlet$seenFrom = Vec3.ZERO;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void gravitygauntlet$rush(final float partialTicks, final CallbackInfoReturnable<Float> info) {
		// Any wider and the corners of the view would reach inside a wall right next to it.
		float wide = info.getReturnValueF();
		info.setReturnValue(Math.min(Math.max(wide, 125.0F), wide * CameraFeel.fov()));
	}

	/**
	 * The game picks the chunks it draws again only when somebody turns. Leaning, shaking, zooming out and zipping turn
	 * nobody, so without this the chunks that come into view at the edges stay missing, and you look straight through into caves.
	 */
	@Inject(method = "update", at = @At("TAIL"))
	private void gravitygauntlet$showEverything(final DeltaTracker delta, final CallbackInfo info) {
		float roll = CameraFeel.isActive() ? CameraFeel.roll() * Mth.RAD_TO_DEG : 0.0F;
		float pitch = CameraFeel.isActive() ? CameraFeel.pitch() : 0.0F;
		float yaw = CameraFeel.isActive() ? CameraFeel.yaw() : 0.0F;
		if (Math.abs(this.fov - this.gravitygauntlet$fov) + Math.abs(roll - this.gravitygauntlet$roll) + Math.abs(pitch - this.gravitygauntlet$pitch) + Math.abs(yaw - this.gravitygauntlet$yaw) > 0.1F
			|| this.position.distanceToSqr(this.gravitygauntlet$seenFrom) > 1.0) {
			this.gravitygauntlet$seenFrom = this.position;
			this.gravitygauntlet$fov = this.fov;
			this.gravitygauntlet$roll = roll;
			this.gravitygauntlet$pitch = pitch;
			this.gravitygauntlet$yaw = yaw;
			((OcclusionAccessor)Minecraft.getInstance().levelRenderer.sectionOcclusionGraph()).gravitygauntlet$needsFrustumUpdate().set(true);
		}
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void gravitygauntlet$feel(final float partialTicks, final CallbackInfo info) {
		CameraFeel.update(partialTicks);
		if (CameraFeel.isActive()) {
			float yRot = this.yRot;
			float xRot = this.xRot;
			this.setRotation(yRot + CameraFeel.yaw(), xRot + CameraFeel.pitch());
			((Camera)(Object)this).rotation().rotateZ(CameraFeel.roll());
			// Keep the angles honest for anything that reads them.
			this.yRot = yRot;
			this.xRot = xRot;
		}
	}
}
