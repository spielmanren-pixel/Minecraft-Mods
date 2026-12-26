package dev.onebrain.mixin.client;

import dev.onebrain.client.Controls;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keys that belong to someone else do nothing. */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
	@Shadow
	private int clickCount;

	@Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
	private void onebrain$down(CallbackInfoReturnable<Boolean> cir) {
		Boolean down = Controls.down((KeyMapping) (Object) this);
		if (down != null) {
			cir.setReturnValue(down);
		}
	}

	@Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
	private void onebrain$click(CallbackInfoReturnable<Boolean> cir) {
		if (Controls.blocked((KeyMapping) (Object) this)) {
			clickCount = 0;
			cir.setReturnValue(false);
		}
	}
}
