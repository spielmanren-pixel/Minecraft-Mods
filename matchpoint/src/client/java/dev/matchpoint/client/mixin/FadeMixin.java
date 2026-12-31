package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Painter;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A map is simply there, instead of fading in piece by piece. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class FadeMixin {
	@Inject(method = "getVisibility", at = @At("HEAD"), cancellable = true, require = 0)
	private void matchpoint$there(long now, long fade, CallbackInfoReturnable<Float> how) {
		if (Painter.atOnce()) how.setReturnValue(1f);
	}
}
