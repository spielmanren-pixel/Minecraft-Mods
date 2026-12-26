package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
	/** Sneaking would normally get them off the seat. */
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void onebrain$stay(CallbackInfoReturnable<Boolean> cir) {
		if (Game.isRider(this)) {
			cir.setReturnValue(false);
		}
	}

	/** Only the body can be hurt, and not while it's waiting for someone to come back. */
	@Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
	private void onebrain$safe(ServerLevel level, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
		if (Game.isRider(this) || (Object) this instanceof ServerPlayer player && Game.isBody(player) && Game.current().frozen()) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void onebrain$notThere(CallbackInfoReturnable<Boolean> cir) {
		if (Game.isRider(this)) {
			cir.setReturnValue(false);
		}
	}

	/** Items and experience go to the body itself. */
	@Inject(method = "touch", at = @At("HEAD"), cancellable = true)
	private void onebrain$touch(Entity entity, CallbackInfo ci) {
		if (Game.isRider(this)) {
			ci.cancel();
		}
	}
}
