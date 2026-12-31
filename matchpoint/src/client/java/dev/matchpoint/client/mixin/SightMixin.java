package dev.matchpoint.client.mixin;

import dev.matchpoint.client.WorldDrawing;
import net.minecraft.TracingExecutor;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** What's in sight is known right away, also while a lot of new land is being made. */
@Mixin(SectionOcclusionGraph.class)
abstract class SightMixin {
	@Redirect(method = "scheduleFullUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;backgroundExecutor()Lnet/minecraft/TracingExecutor;"), require = 0)
	private TracingExecutor matchpoint$own() {
		return WorldDrawing.sight();
	}
}
