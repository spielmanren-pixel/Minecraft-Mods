package dev.matchpoint.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Explosions belong in a replay too. Only a nicety. */
@Mixin(ServerLevel.class)
abstract class BoomMixin {
	@Inject(method = "explode", at = @At("HEAD"), require = 0)
	private void matchpoint$boom(CallbackInfo info, @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true, ordinal = 2) double z, @Local(argsOnly = true) float power) {
		Game game = Matchpoint.game();
		if (game != null) game.replays.onExplosion((ServerLevel) (Object) this, x, y, z, power);
	}
}
