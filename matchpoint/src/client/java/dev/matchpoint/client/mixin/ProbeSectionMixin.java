package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Probe;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class ProbeSectionMixin {
	@Shadow
	@Final
	private AtomicReference<?> currentCompileTask;

	@Inject(method = "createCompileTask", at = @At("HEAD"))
	private void matchpoint$count(CallbackInfoReturnable<?> info) {
		Probe.made.incrementAndGet();
		if (currentCompileTask.get() != null) Probe.cancelled.incrementAndGet();
	}
}
