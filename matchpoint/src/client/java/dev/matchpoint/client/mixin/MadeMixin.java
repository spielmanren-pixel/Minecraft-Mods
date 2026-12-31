package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Made;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pictures that the mod draws itself are there like any other. */
@Mixin(ReloadableResourceManager.class)
abstract class MadeMixin {
	@Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
	private void matchpoint$made(Identifier id, CallbackInfoReturnable<Optional<Resource>> result) {
		Resource made = Made.resource((ResourceProvider) (Object) this, id);
		if (made != null) result.setReturnValue(Optional.of(made));
	}
}
