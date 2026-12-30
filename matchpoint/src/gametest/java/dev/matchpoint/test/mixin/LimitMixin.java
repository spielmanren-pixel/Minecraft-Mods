package dev.matchpoint.test.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game slows down when nobody touches it for a while. A test never waits for that. */
@Mixin(FramerateLimitTracker.class)
abstract class LimitMixin {
	/** From this many on it doesn't wait between two pictures. */
	private static final int UNLIMITED = 260;

	@Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
	private void matchpoint$never(CallbackInfoReturnable<Integer> info) {
		if (dev.matchpoint.test.Frames.each > 1) info.setReturnValue(UNLIMITED);
	}
}
