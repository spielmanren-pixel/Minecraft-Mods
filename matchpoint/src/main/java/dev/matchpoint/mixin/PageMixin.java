package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Watchers can't click in chests. The pages of the menu look like chests, but they are for everyone. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class PageMixin {
	@Redirect(method = "handleContainerClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"))
	private boolean matchpoint$pages(ServerPlayer player) {
		return player.isSpectator() && !Matchpoint.onPage(player);
	}
}
