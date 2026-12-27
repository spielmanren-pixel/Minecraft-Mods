package bellbreaker.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import bellbreaker.Bellbreaker;

/** Black instead of the vanilla loading picture, so the opening starts from nothing. */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
	private static boolean bellbreaker$here() {
		return Bellbreaker.isCanyon(Minecraft.getInstance().level);
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void bellbreaker$black(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!bellbreaker$here()) return;
		graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
		ci.cancel();
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void bellbreaker$empty(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (bellbreaker$here()) ci.cancel();
	}
}
