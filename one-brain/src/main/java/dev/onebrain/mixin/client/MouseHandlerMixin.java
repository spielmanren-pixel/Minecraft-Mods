package dev.onebrain.mixin.client;

import dev.onebrain.Part;
import dev.onebrain.client.Controls;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ScrollWheelHandler;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void onebrain$turn(double time, CallbackInfo ci) {
		if (!Controls.mine(Part.LOOK)) {
			ci.cancel();
		}
	}

	@Redirect(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ScrollWheelHandler;getNextScrollWheelSelection(DII)I"))
	private int onebrain$scroll(double wheel, int slot, int size) {
		return Controls.mine(Part.HOTBAR) ? ScrollWheelHandler.getNextScrollWheelSelection(wheel, slot, size) : slot;
	}
}
