package io.github.somethingsoff.mixin;

import io.github.somethingsoff.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives the host, and only the host, permission to use the prank commands. Works with cheats off too. */
@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {
	@Inject(method = "permissions", at = @At("RETURN"), cancellable = true)
	private void somethingsoff$host(CallbackInfoReturnable<PermissionSet> result) {
		if (Commands.isHost((ServerPlayer) (Object) this)) {
			result.setReturnValue(result.getReturnValue().union(Commands.HOST_ONLY));
		}
	}
}
