package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever is shown how they went down doesn't see what's there now. */
@Mixin(Entity.class)
abstract class HiddenMixin {
	@Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
	private void matchpoint$hidden(ServerPlayer viewer, CallbackInfoReturnable<Boolean> result) {
		if (Matchpoint.hidden((Entity) (Object) this, viewer)) result.setReturnValue(false);
	}
}
