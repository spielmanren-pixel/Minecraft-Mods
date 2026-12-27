package bellbreaker.client.mixin;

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
import bellbreaker.client.game.Game;

@Mixin(Hud.class)
abstract class HudMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private boolean isHidden;

	@Shadow
	private void extractTitle(GuiGraphicsExtractor graphics) {}

	@Shadow
	private void extractChat(GuiGraphicsExtractor graphics) {}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void bellbreaker$replace(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		Game game = Game.get();
		if (game == null) {
			if (isHidden) return;
			bellbreaker.client.home.Mood.overlay(graphics);
			if (!bellbreaker.client.home.Farewell.overlay(graphics, graphics.deltaTracker().getGameTimeDeltaPartialTick(false))) return;
			ci.cancel();
			minecraft.gameRenderer.gameRenderState().guiRenderState.isHudHidden = false;
			graphics.pose().pushMatrix();
			graphics.pose().translate(0, bellbreaker.client.home.Farewell.below(graphics.guiHeight()));
			extractTitle(graphics);
			graphics.pose().popMatrix();
			return;
		}
		ci.cancel();
		minecraft.gameRenderer.gameRenderState().guiRenderState.isHudHidden = isHidden;
		if (isHidden || minecraft.gui.screen() instanceof LevelLoadingScreen) return;
		bellbreaker.client.game.Hud.draw(graphics, game);
		if (!game.inOpening()) extractChat(graphics);
	}
}
