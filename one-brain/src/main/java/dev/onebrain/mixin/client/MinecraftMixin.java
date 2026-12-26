package dev.onebrain.mixin.client;

import dev.onebrain.client.Controls;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void onebrain$keepMining(boolean down, CallbackInfo ci) {
		if (Controls.keepMining()) {
			ci.cancel();
		}
	}
}
