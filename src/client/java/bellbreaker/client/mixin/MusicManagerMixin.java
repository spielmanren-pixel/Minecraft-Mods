package bellbreaker.client.mixin;

import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import bellbreaker.client.game.Game;

@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void bellbreaker$silence(CallbackInfo ci) {
		if (Game.get() != null || bellbreaker.client.home.Mood.loud()) ci.cancel();
	}
}
