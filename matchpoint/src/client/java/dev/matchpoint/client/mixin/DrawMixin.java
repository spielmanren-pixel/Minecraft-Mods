package dev.matchpoint.client.mixin;

import dev.matchpoint.client.WorldDrawing;
import net.minecraft.TracingExecutor;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Drawing the world doesn't wait in line behind making it. */
@Mixin(SectionRenderDispatcher.class)
abstract class DrawMixin {
	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, require = 0)
	private static TracingExecutor matchpoint$own(TracingExecutor shared) {
		return WorldDrawing.pieces();
	}
}
