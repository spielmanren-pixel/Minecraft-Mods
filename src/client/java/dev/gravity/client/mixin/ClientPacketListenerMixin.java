package dev.gravity.client.mixin;

import dev.gravity.GravityBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No "press shift to dismount" across the screen every time someone hops on a block. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "handleSetEntityPassengersPacket", at = @At("TAIL"))
	private void gravitygauntlet$quietly(final ClientboundSetPassengersPacket packet, final CallbackInfo info) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.player.getVehicle() instanceof GravityBlock board && board.getId() == packet.getVehicle()) {
			client.gui.hud.setOverlayMessage(Component.empty(), false);
		}
	}
}
