package dev.matchpoint.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every sound goes through here, so a replay can sound the way the match did. Only a nicety. */
@Mixin(PlayerList.class)
abstract class HearMixin {
	@Inject(method = "broadcast", at = @At("HEAD"), require = 0)
	private void matchpoint$hear(CallbackInfo info, @Local(argsOnly = true) ResourceKey<Level> where, @Local(argsOnly = true) Packet<?> packet) {
		Game game = Matchpoint.game();
		if (game != null) game.replays.onHeard(where, packet);
	}
}
