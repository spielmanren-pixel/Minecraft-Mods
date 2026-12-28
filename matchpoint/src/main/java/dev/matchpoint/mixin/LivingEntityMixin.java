package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A replay shows when someone swung their arm. Only a nicety, so it may miss without breaking anything. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), require = 0)
	private void matchpoint$swing(InteractionHand hand, boolean updateSelf, CallbackInfo ci) {
		Game game = Matchpoint.game();
		if (game != null && (Object) this instanceof ServerPlayer player) game.replays.onSwing(player);
	}
}
