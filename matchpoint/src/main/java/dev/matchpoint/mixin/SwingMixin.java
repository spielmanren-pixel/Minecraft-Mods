package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A replay shows when someone swung their arm. Only a nicety, so it may miss without breaking anything. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SwingMixin {
	@Shadow
	public ServerPlayer player;

	/** At the end, which is only reached on the game's own thread. */
	@Inject(method = "handleAnimate", at = @At("TAIL"), require = 0)
	private void matchpoint$swing(CallbackInfo info) {
		Game game = Matchpoint.game();
		if (game != null) game.replays.onSwing(player);
	}
}
