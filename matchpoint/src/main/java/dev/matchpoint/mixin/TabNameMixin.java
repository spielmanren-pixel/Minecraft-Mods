package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** How many games in a row someone has won, next to their name in the list of players. */
@Mixin(ServerPlayer.class)
abstract class TabNameMixin {
	@Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
	private void matchpoint$streak(CallbackInfoReturnable<Component> found) {
		if (found.getReturnValue() != null || Matchpoint.game() == null) return;
		Component name = Matchpoint.game().tabNames.of((ServerPlayer) (Object) this);
		if (name != null) found.setReturnValue(name);
	}
}
