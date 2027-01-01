package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Curtain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever dies in a game comes back to a map that's still there, so there's nothing to load and no screen that says so. */
@Mixin(ClientPacketListener.class)
abstract class BackMixin {
	@Inject(method = "handleRespawn", at = @At("HEAD"), require = 0)
	private void matchpoint$back(ClientboundRespawnPacket packet, CallbackInfo info) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread()) Curtain.back(client.level != null && packet.commonPlayerSpawnInfo().dimension().equals(client.level.dimension()));
	}

	@Inject(method = "handleRespawn", at = @At("RETURN"), require = 0)
	private void matchpoint$straight(ClientboundRespawnPacket packet, CallbackInfo info) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread() && Curtain.stays() && client.gui.screen() instanceof LevelLoadingScreen) client.gui.setScreen(null);
	}
}
