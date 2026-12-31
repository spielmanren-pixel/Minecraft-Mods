package dev.matchpoint;

import java.util.Arrays;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Looks at the whole island again and again, a little each tick. Whatever is missing from it is put back, no matter how
 * it went away, so nobody ever comes back to half a lobby.
 */
final class Mend {
	private static final int EACH = 3000, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	private long[] where = {};
	private BlockState[] what = {};
	private int at;
	/** How many blocks it put back so far, for the tests. */
	int mended;

	/** @param fixed whether nobody may take that one away */
	void knows(long[] where, BlockState[] what, Predicate<BlockPos> fixed) {
		int[] stay = IntStream.range(0, where.length).filter(i -> !what[i].isAir() && fixed.test(BlockPos.of(where[i]))).toArray();
		this.where = Arrays.stream(stay).mapToLong(i -> where[i]).toArray();
		this.what = Arrays.stream(stay).mapToObj(i -> what[i]).toArray(BlockState[]::new);
		at = 0;
	}

	/** Whether nothing is missing right now, for the tests. */
	boolean whole(ServerLevel level) {
		return where.length > 0 && IntStream.range(0, where.length).noneMatch(i -> level.getBlockState(BlockPos.of(where[i])).isAir());
	}

	void tick(ServerLevel level) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < EACH && at < where.length; i++, at++) {
			BlockState wants = what[at];
			// Doors, lamps and the like change all the time. Only what's gone counts.
			if (!level.isLoaded(pos.set(where[at])) || !level.getBlockState(pos).isAir()) continue;
			level.setBlock(pos.immutable(), wants, FLAGS);
			mended++;
			if (mended < 40 || mended % 40 == 0) Matchpoint.LOGGER.info("MENDED {} {} {} tick {} phase {}", mended, wants, pos.toShortString(), level.getServer().getTickCount(), Matchpoint.game().phase());
		}
		if (at >= where.length) at = 0;
	}
}
