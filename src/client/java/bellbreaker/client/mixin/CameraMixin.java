package bellbreaker.client.mixin;

import bellbreaker.client.home.Farewell;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands the camera to the film of the Bellwether's end, and gives it back. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Vec3 position;
	@Shadow
	private float xRot;
	@Shadow
	private float yRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void bellbreaker$film(float partial, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		Vec3[] shot = Farewell.shot(mc, partial);
		if (shot == null) return;
		float k = Farewell.weight(partial);
		Vec3 eye = mc.player.getEyePosition(partial).lerp(shot[0], k), way = shot[1].subtract(shot[0]);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance()));
		setPosition(eye);
		setRotation(Mth.rotLerp(k, mc.player.getViewYRot(partial), yaw), Mth.lerp(k, mc.player.getViewXRot(partial), pitch));
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void bellbreaker$fov(float partial, CallbackInfoReturnable<Float> ci) {
		if (Farewell.age() >= 0) ci.setReturnValue(Farewell.fov(ci.getReturnValueF(), partial));
	}
}
