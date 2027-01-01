package dev.matchpoint.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.matchpoint.client.Swaps;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Recordings aren't files of the game, so this is where it gets them from. */
@Mixin(SoundBufferLibrary.class)
abstract class BufferMixin {
	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true, require = 0)
	private void matchpoint$own(Identifier file, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> result) {
		CompletableFuture<SoundBuffer> own = Swaps.buffer(file);
		if (own != null) result.setReturnValue(own);
	}

	@Inject(method = "clear", at = @At("HEAD"), require = 0)
	private void matchpoint$restart(CallbackInfo info) {
		Swaps.restart();
	}
}
