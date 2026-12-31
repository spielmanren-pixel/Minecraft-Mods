package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Curtain;
import dev.matchpoint.client.WorldDrawing;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game takes in only a few pieces of light with each picture, and first those of the land that's gone. Nothing is
 * drawn before its light is there, so after a jump to another place this takes as much as fits without a stutter.
 */
@Mixin(ClientLevel.class)
abstract class LightMixin {
	private static final long ROOM = 5_000_000, UNSEEN = 40_000_000;

	@Shadow
	@Final
	private Deque<Runnable> lightUpdateQueue;

	@Inject(method = "pollLightUpdates", at = @At("TAIL"), require = 0)
	private void matchpoint$more(CallbackInfo info) {
		long until = System.nanoTime() + (Curtain.down() ? UNSEEN : ROOM);
		for (Runnable next; System.nanoTime() < until && (next = lightUpdateQueue.poll()) != null; ) next.run();
		WorldDrawing.dark = !lightUpdateQueue.isEmpty();
	}
}
