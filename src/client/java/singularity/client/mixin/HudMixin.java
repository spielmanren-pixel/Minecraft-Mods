package singularity.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import singularity.client.game.Game;

@Mixin(Hud.class)
abstract class HudMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private boolean isHidden;

	@Shadow
	private void extractChat(GuiGraphicsExtractor graphics) {}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void singularity$replace(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		Game game = Game.get();
		if (game == null) return;
		ci.cancel();
		minecraft.gameRenderer.gameRenderState().guiRenderState.isHudHidden = isHidden;
		if (isHidden || minecraft.gui.screen() instanceof LevelLoadingScreen) return;
		singularity.client.game.Hud.draw(graphics, game);
		if (!game.inOpening()) extractChat(graphics);
	}
}
