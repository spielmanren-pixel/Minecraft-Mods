package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Two things about hits in 1.8.9 that nothing else can change: swords don't sweep, and a hit while falling is critical, also while running. */
@Mixin(Player.class)
abstract class OldCombatMixin {
	@Inject(method = "isSweepAttack", at = @At("HEAD"), cancellable = true)
	private void matchpoint$sweep(boolean strong, boolean critical, boolean knocks, CallbackInfoReturnable<Boolean> info) {
		if ((Object) this instanceof ServerPlayer p && matchpoint$old(p, null)) info.setReturnValue(false);
	}

	@Inject(method = "canCriticalAttack", at = @At("HEAD"), cancellable = true)
	private void matchpoint$critical(Entity target, CallbackInfoReturnable<Boolean> info) {
		if ((Object) this instanceof ServerPlayer p && matchpoint$old(p, target)) info.setReturnValue(Matchpoint.game().criticalNow(p, target));
	}

	private static boolean matchpoint$old(ServerPlayer p, Entity target) {
		Game game = Matchpoint.game();
		return game != null && game.fightsOldWay(p, target);
	}
}
