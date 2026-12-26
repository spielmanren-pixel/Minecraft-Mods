package singularity.client.mixin;

import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import singularity.client.game.Game;

/** Nothing of the block world is drawn, so do not spend time preparing it. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "extract", at = @At("HEAD"), cancellable = true)
	private void singularity$skip(CallbackInfo ci) {
		if (Game.get() != null) ci.cancel();
	}
}
