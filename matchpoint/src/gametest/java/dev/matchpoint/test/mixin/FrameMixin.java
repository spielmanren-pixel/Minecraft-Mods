package dev.matchpoint.test.mixin;

import dev.matchpoint.test.Frames;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class FrameMixin {
	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void matchpoint$begins(CallbackInfo info) {
		Frames.begins();
	}

	@Inject(method = "renderFrame", at = @At("RETURN"))
	private void matchpoint$ends(CallbackInfo info) {
		Frames.ends();
	}
}
