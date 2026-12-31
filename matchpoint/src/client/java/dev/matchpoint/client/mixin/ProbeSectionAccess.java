package dev.matchpoint.client.mixin;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public interface ProbeSectionAccess {
	@Accessor("uploadedTime")
	long matchpoint$uploaded();
}
