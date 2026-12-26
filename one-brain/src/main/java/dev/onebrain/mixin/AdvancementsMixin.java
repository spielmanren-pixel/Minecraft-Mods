package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Holding the body's diamonds doesn't count as finding your own. */
@Mixin(PlayerAdvancements.class)
public abstract class AdvancementsMixin {
	@Shadow
	private ServerPlayer player;

	@Inject(method = "award", at = @At("HEAD"), cancellable = true)
	private void onebrain$notYours(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
		if (Game.isRider(player)) {
			cir.setReturnValue(false);
		}
	}
}
