package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Works out where players stand: evenly around a circle, on solid ground. */
final class Arena {
	private static final int ROTATIONS = 8;

	private Arena() {
	}

	/** Circle size that puts neighbours exactly {@code spacing} blocks apart. */
	static double radius(int players, int spacing) {
		return players < 2 ? 0 : spacing / (2 * Math.sin(Math.PI / players));
	}

	static List<Vec3> spots(ServerLevel level, BlockPos center, int players, int spacing) {
		double radius = radius(players, spacing);
		BlockPos[] best = null;
		int bestMissing = Integer.MAX_VALUE;
		double bestTurn = 0;
		// Turn the whole circle until everyone has ground to stand on, which keeps the spacing even.
		for (int turn = 0; turn < ROTATIONS && bestMissing > 0; turn++) {
			double offset = Math.TAU / players * turn / ROTATIONS;
			BlockPos[] found = new BlockPos[players];
			int missing = 0;
			for (int i = 0; i < players; i++) {
				found[i] = ground(level, center, columnAt(center, radius, players, i, offset));
				if (found[i] == null) missing++;
			}
			if (missing < bestMissing) {
				best = found;
				bestMissing = missing;
				bestTurn = offset;
			}
		}
		List<Vec3> spots = new ArrayList<>();
		for (int i = 0; i < players; i++) {
			BlockPos spot = best[i] != null ? best[i] : buildPlatform(level, center, columnAt(center, radius, players, i, bestTurn));
			spots.add(Vec3.atBottomCenterOf(spot));
		}
		return spots;
	}

	private static BlockPos columnAt(BlockPos center, double radius, int players, int i, double offset) {
		double angle = Math.TAU * i / players + offset;
		return new BlockPos(Mth.floor(center.getX() + 0.5 + Math.cos(angle) * radius), center.getY(), Mth.floor(center.getZ() + 0.5 + Math.sin(angle) * radius));
	}

	private static BlockPos ground(ServerLevel level, BlockPos center, BlockPos column) {
		level.getChunk(column);
		if (!level.dimensionType().hasCeiling()) {
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
			return top.getY() > level.getMinY() && isSafe(level, top) ? top : null;
		}
		// Under a ceiling the surface is the bedrock roof, so look for the closest floor to the host instead.
		for (int d = 0; d < 48; d++) {
			for (int y : new int[] {center.getY() + d, center.getY() - d}) {
				BlockPos pos = column.atY(y);
				if (y > level.getMinY() && y < level.getMinY() + level.getLogicalHeight() - 3 && isSafe(level, pos)) return pos;
			}
		}
		return null;
	}

	private static boolean isSafe(ServerLevel level, BlockPos feet) {
		BlockState floor = level.getBlockState(feet.below());
		return floor.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS)
			&& isOpen(level, feet) && isOpen(level, feet.above());
	}

	private static boolean isOpen(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()
			&& !state.is(Blocks.FIRE) && !state.is(Blocks.SOUL_FIRE) && !state.is(Blocks.SWEET_BERRY_BUSH) && !state.is(Blocks.POWDER_SNOW);
	}

	/** Over water, lava or the void, players get a small platform. Reset removes it like any other block. */
	private static BlockPos buildPlatform(ServerLevel level, BlockPos center, BlockPos column) {
		int surface = level.dimensionType().hasCeiling() ? center.getY() : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).getY();
		BlockPos feet = column.atY(surface > level.getMinY() + 1 ? surface : center.getY());
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 2, 1))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, -1, 1))) {
			level.setBlock(pos, Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
		}
		return feet;
	}
}
