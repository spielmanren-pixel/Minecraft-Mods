package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Glitches;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ProbePacketMixin {
	@Inject(method = "genericsFtw", at = @At("HEAD"), require = 0)
	private static void matchpoint$came(Packet<?> packet, PacketListener listener, CallbackInfo info) {
		Glitches.came(packet);
	}
}
