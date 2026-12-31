package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Probe;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ProbeNetMixin {
	@Inject(method = "handleLightUpdatePacket", at = @At("TAIL"))
	private void matchpoint$light(CallbackInfo info) {
		Probe.lights.incrementAndGet();
	}

	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
	private void matchpoint$chunk(CallbackInfo info) {
		Probe.chunks.incrementAndGet();
	}

	@Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"))
	private void matchpoint$blocks(CallbackInfo info) {
		Probe.blocks.incrementAndGet();
	}

	@Inject(method = "handleChunksBiomes", at = @At("TAIL"))
	private void matchpoint$biomes(CallbackInfo info) {
		Probe.biomes.incrementAndGet();
	}
}
