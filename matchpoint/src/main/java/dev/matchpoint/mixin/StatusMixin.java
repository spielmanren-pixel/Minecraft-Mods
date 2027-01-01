package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What friends read in their list of servers: what's being played, and how many are in. */
@Mixin(MinecraftServer.class)
abstract class StatusMixin {
	@Inject(method = "getStatus", at = @At("RETURN"), cancellable = true)
	private void matchpoint$status(CallbackInfoReturnable<ServerStatus> found) {
		ServerStatus now = found.getReturnValue();
		if (now == null || Matchpoint.game() == null) return;
		Component line = Matchpoint.game().statusLine();
		Optional<ServerStatus.Favicon> icon = now.favicon().or(Matchpoint::favicon);
		found.setReturnValue(new ServerStatus(Component.empty().append(now.description()).append("\n").append(line), now.players(), now.version(), icon, now.enforcesSecureChat(), now.contact()));
	}
}
