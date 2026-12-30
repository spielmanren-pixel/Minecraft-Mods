package dev.matchpoint;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public class Bench {
	static MapBuilder.Drawing d;

	public static void run(MinecraftServer s, int how, int round) {
		if (d == null) d = MapBuilder.drawing(new Blueprints.Key(ArenaMap.JUNGLE, 40, 8, 3)).join();
		ServerLevel level = s.overworld();
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
		long[] at = new long[d.keys().length];
		for (int i = 0; i < at.length; i++) at[i] = BlockPos.asLong(Sketch.x(d.keys()[i]), 40 + Sketch.y(d.keys()[i]), Sketch.z(d.keys()[i]));
		boolean journal = how >= 2;
		if (journal) Matchpoint.JOURNAL.begin(s);
		long from = System.nanoTime();
		put(level, at, d.blocks(), flags, how % 2 == 1);
		long placed = System.nanoTime();
		if (journal) Matchpoint.JOURNAL.forget();
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState[] none = new BlockState[at.length];
		java.util.Arrays.fill(none, air);
		long again = System.nanoTime();
		put(level, at, none, Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS, how % 2 == 1);
		long gone = System.nanoTime();
		Matchpoint.LOGGER.info("BENCH round {} {}{}: {} blocks placed in {} ms, taken away in {} ms", round, how % 2 == 1 ? "straight" : "ordinary", journal ? " with the journal" : "", at.length, (placed - from) / 1000000, (gone - again) / 1000000);
	}

	private static void put(ServerLevel level, long[] at, BlockState[] what, int flags, boolean straight) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		LevelChunk chunk = null;
		for (int i = 0; i < at.length; i++) {
			pos.set(at[i]);
			if (!straight) {
				level.setBlock(pos.immutable(), what[i], flags);
				continue;
			}
			int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
			if (chunk == null || chunk.getPos().x() != cx || chunk.getPos().z() != cz) chunk = level.getChunk(cx, cz);
			if (chunk.setBlockState(pos, what[i], flags) != null) level.getChunkSource().blockChanged(pos);
		}
	}
}
