package dev.onebrain.mixin;

import dev.onebrain.BodyHooks;
import dev.onebrain.Game;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void onebrain$notPushed(CallbackInfoReturnable<Boolean> cir) {
		if (Game.isRider(this)) {
			cir.setReturnValue(false);
		}
	}

	/** Their own potions wait until they're out of the body. */
	@Inject(method = "tickEffects", at = @At("HEAD"), cancellable = true)
	private void onebrain$effects(CallbackInfo ci) {
		if (Game.isRider(this)) {
			ci.cancel();
		}
	}

	@Inject(method = "completeUsingItem", at = @At("HEAD"))
	private void onebrain$eaten(CallbackInfo ci) {
		BodyHooks.eating((LivingEntity) (Object) this);
	}
}
