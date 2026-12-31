package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game shows watchers to each other as see-through heads. Here everyone sees a solid one instead, so that goes. */
@Mixin(ServerPlayer.class)
abstract class WatcherMixin {
	@Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
	private void matchpoint$unseen(ServerPlayer viewer, CallbackInfoReturnable<Boolean> result) {
		if (Matchpoint.unseen((ServerPlayer) (Object) this) || Matchpoint.hidden((ServerPlayer) (Object) this, viewer)) result.setReturnValue(false);
	}
}
