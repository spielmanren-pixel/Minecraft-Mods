package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The key that swaps hands is a hero's power. Everyone has that key, also without the mod. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class HandsMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
	private void matchpoint$hands(ServerboundPlayerActionPacket packet, CallbackInfo info) {
		if (packet.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) return;
		Game game = Matchpoint.game();
		// It comes in on the network's thread first, and again on the game's own.
		if (game == null || !player.level().getServer().isSameThread()) return;
		if (game.onSwapHands(player)) info.cancel();
	}
}
