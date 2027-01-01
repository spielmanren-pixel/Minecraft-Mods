package dev.matchpoint.mixin;

import dev.matchpoint.Bot;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody wants to read which advancements the computer makes. */
@Mixin(PlayerAdvancements.class)
abstract class BotAwardMixin {
	@Shadow
	private ServerPlayer player;

	@Inject(method = "award", at = @At("HEAD"), cancellable = true)
	private void matchpoint$award(CallbackInfoReturnable<Boolean> done) {
		if (player instanceof Bot) done.setReturnValue(false);
	}
}
