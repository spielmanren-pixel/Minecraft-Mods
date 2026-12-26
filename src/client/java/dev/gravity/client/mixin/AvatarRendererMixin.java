package dev.gravity.client.mixin;

import dev.gravity.GravityBlock;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Surfers stand on their block instead of sitting on it. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void gravitygauntlet$stand(final Avatar entity, final AvatarRenderState state, final float partialTicks, final CallbackInfo info) {
		if (entity.getVehicle() instanceof GravityBlock) {
			state.isPassenger = false;
		}
	}
}
