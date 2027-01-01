package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Opening;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nobody has a hand in the picture while a camera flies around the map or they look through someone else's eyes. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandMixin {
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
	private void matchpoint$onlyTheirOwn(CallbackInfo info) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null && client.getCameraEntity() != client.player || !Opening.hands()) info.cancel();
	}
}
