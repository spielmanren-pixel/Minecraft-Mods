package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hears clicks in the menu for friends. The game passes these on without saying who clicked. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class CustomClickMixin {
	@Inject(method = "handleCustomClickAction", at = @At("TAIL"))
	private void matchpoint$onClick(ServerboundCustomClickActionPacket packet, CallbackInfo info) {
		if ((Object) this instanceof ServerGamePacketListenerImpl game) Matchpoint.onMenuClick(game.player, packet.id(), packet.payload().orElse(null));
	}
}
