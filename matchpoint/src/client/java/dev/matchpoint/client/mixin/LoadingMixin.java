package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Curtain;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Not even for a single picture, see {@link BackMixin}. */
@Mixin(LevelLoadingScreen.class)
abstract class LoadingMixin {
	@Inject(method = {"extractBackground", "extractRenderState"}, at = @At("HEAD"), cancellable = true, require = 0)
	private void matchpoint$nothing(CallbackInfo info) {
		if (Curtain.stays()) info.cancel();
	}
}
