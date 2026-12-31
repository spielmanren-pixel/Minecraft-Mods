package dev.matchpoint.client.mixin;

import dev.matchpoint.client.WorldDrawing;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A map is simply there, instead of fading in piece by piece. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class FadeMixin {
	@Shadow
	public abstract BlockPos getRenderOrigin();

	@Inject(method = "getVisibility", at = @At("HEAD"), cancellable = true, require = 0)
	private void matchpoint$there(long now, long fade, CallbackInfoReturnable<Float> how) {
		if (WorldDrawing.atOnce(getRenderOrigin())) how.setReturnValue(1f);
	}
}
