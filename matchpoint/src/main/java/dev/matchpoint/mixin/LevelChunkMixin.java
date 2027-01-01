package dev.matchpoint.mixin;

import dev.matchpoint.Matchpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every block change on a server world goes through here, whatever caused it. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	@Shadow
	@Final
	private Level level;

	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void matchpoint$remember(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
		if (!(this.level instanceof ServerLevel server)) return;
		boolean journal = Matchpoint.JOURNAL.isRecording();
		dev.matchpoint.Game game = Matchpoint.game();
		boolean replay = game != null && game.replays.recording();
		if (!journal && !replay) return;
		BlockState old = ((LevelChunk) (Object) this).getBlockState(pos);
		if (old == state) return;
		if (journal) Matchpoint.JOURNAL.recordBlock(server, pos, old);
		if (replay) game.replays.onBlock(server, pos, old, state);
	}
}
