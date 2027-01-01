package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Opening;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The camera goes exactly where {@link Opening} wants it, in every picture. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void matchpoint$fly(float partial, CallbackInfo info) {
		double[] at = Opening.camera(partial);
		if (at == null) return;
		setRotation((float) at[3], (float) at[4]);
		setPosition(at[0], at[1], at[2]);
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true, require = 0)
	private void matchpoint$wide(float partial, CallbackInfoReturnable<Float> info) {
		float wide = Opening.wide(partial);
		if (wide != 1) info.setReturnValue(info.getReturnValueF() * wide);
	}
}
