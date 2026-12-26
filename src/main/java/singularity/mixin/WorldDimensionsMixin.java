package singularity.mixin;

import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import singularity.Singularity;

/** Our canyon is not an experiment, so skip the "experimental settings" warning for it. */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
	@Inject(method = "isStableOverworld", at = @At("HEAD"), cancellable = true)
	private static void singularity$stable(LevelStem dimension, CallbackInfoReturnable<Boolean> cir) {
		if (dimension.type().is(Singularity.CANYON)) cir.setReturnValue(true);
	}
}
