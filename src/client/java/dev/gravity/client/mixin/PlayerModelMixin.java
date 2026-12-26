package dev.gravity.client.mixin;

import dev.gravity.client.BodyPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void gravitygauntlet$pose(final AvatarRenderState state, final CallbackInfo info) {
		BodyPose pose = state.getData(BodyPose.KEY);
		if (pose != null) {
			pose.apply((HumanoidModel<?>)(Object)this, state.swingAnimation);
		}
	}
}
