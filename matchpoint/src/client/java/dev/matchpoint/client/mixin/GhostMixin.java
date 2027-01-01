package dev.matchpoint.client.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever watches is a head that floats around. The game draws that head see-through, also your own. Here it's solid. */
@Mixin(LivingEntityRenderer.class)
abstract class GhostMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void matchpoint$solid(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo info) {
		if (!(entity instanceof Player player) || !player.isSpectator()) return;
		state.isInvisible = false;
		state.isInvisibleToPlayer = false;
	}
}
