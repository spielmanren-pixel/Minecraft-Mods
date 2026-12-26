package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** One body needs one bed. */
@Mixin(SleepStatus.class)
public abstract class SleepStatusMixin {
	@Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"))
	private boolean onebrain$skip(ServerPlayer player) {
		return player.isSpectator() || Game.isRider(player);
	}
}
