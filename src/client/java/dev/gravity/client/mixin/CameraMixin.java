package dev.gravity.client.mixin;

import dev.gravity.client.CameraFeel;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void gravitygauntlet$rush(final float partialTicks, final CallbackInfoReturnable<Float> info) {
		// Any wider and the corners of the view would reach inside a wall right next to it.
		float wide = info.getReturnValueF();
		info.setReturnValue(Math.min(Math.max(wide, 125.0F), wide * CameraFeel.fov()));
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
