package bellbreaker.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import bellbreaker.home.Homecoming;

/** Hears every bell in the world. */
@Mixin(BellBlock.class)
abstract class BellBlockMixin {
	@Inject(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", at = @At("RETURN"))
	private void bellbreaker$heard(Entity by, Level level, BlockPos pos, Direction from, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValue()) Homecoming.rung(level, pos, by);
	}
}
