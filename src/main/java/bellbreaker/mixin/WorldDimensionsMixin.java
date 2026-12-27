package bellbreaker.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import bellbreaker.Bellbreaker;

/** Our canyon is not an experiment, so skip the "experimental settings" warning for it. */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
	@Inject(method = "isVanillaLike", at = @At("HEAD"), cancellable = true)
	private static void bellbreaker$stable(ResourceKey<LevelStem> key, LevelStem dimension, CallbackInfoReturnable<Boolean> cir) {
		if (Bellbreaker.isCanyon(dimension.type())) cir.setReturnValue(true);
	}
}
