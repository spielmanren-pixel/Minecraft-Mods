package dev.matchpoint.mixin;

import dev.matchpoint.Game;
import dev.matchpoint.Matchpoint;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever watches a replay gets the world as it was back then, right from the start. A map keeps its own colors. */
@Mixin(PlayerChunkSender.class)
abstract class ChunkSendMixin {
	@Inject(method = "sendChunk", at = @At("HEAD"), cancellable = true)
	private static void matchpoint$replay(ServerGamePacketListenerImpl to, ServerLevel level, LevelChunk chunk, CallbackInfo info) {
		Game game = Matchpoint.game();
		if (game != null && game.replays.instead(to.player, chunk)) info.cancel();
	}

	@Inject(method = "sendChunk", at = @At("TAIL"))
	private static void matchpoint$air(ServerGamePacketListenerImpl to, ServerLevel level, LevelChunk chunk, CallbackInfo info) {
		Game game = Matchpoint.game();
		if (game != null) game.air.sent(to.player, level, chunk.getPos().x(), chunk.getPos().z());
	}
}
