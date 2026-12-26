package dev.gravity.client.mixin;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SectionOcclusionGraph.class)
public interface OcclusionAccessor {
	@Accessor("needsFrustumUpdate")
	AtomicBoolean gravitygauntlet$needsFrustumUpdate();
}
