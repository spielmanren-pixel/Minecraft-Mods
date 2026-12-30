package dev.matchpoint;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Where people can stand. On a built map its drawing says so, so nothing lands on a roof, in a tree or inside a
 * mountain. Anywhere else the highest block counts.
 */
final class Ground {
	/** Things further out than this share of the map are too close to the edge to put anything there. */
	private static final double EDGE = 0.88;

	private final BlockPos center;
	private final Sketch map;
	/** Everything is under water here, so water is as good as air. */
	private final boolean sea;

	Ground(BlockPos center, Sketch map, boolean sea) {
		this.sea = sea;
		this.center = center;
		this.map = map;
	}

	Sketch sketch() {
		return map;
	}

	/** How high the first open air is at a spot, seen from the middle of the map. */
	private int floor(int dx, int dz) {
		return map.floor(dx, dz);
	}

	/** The first open air above whatever people walk on here. */
	BlockPos at(BlockPos column) {
		return new BlockPos(column.getX(), center.getY() + floor(column.getX() - center.getX(), column.getZ() - center.getZ()), column.getZ());
	}

	private boolean stands(ServerLevel level, BlockPos at) {
		return level.getBlockState(at.below()).isSolidRender() && (level.getBlockState(at).isAir() || sea && level.getBlockState(at).is(Blocks.WATER)) && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty();
	}

	/** The place everyone fights over. */
	BlockPos heart() {
		return center.above(map.heart());
	}

	/** Somewhere to stand as close to the heart of the map as possible. */
	BlockPos middle(ServerLevel level) {
		for (int size = 0; size <= 12; size++) for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
			if (Math.max(Math.abs(dx), Math.abs(dz)) != size) continue;
			BlockPos at = at(center.offset(dx, 0, dz));
			if (stands(level, at)) return at;
		}
		return heart();
	}

	/** Somewhere random, or null when nothing turned up. */
	BlockPos random(ServerLevel level, RandomSource random, double reach) {
		double far = Math.min(reach, map.radius * EDGE);
		for (int attempt = 0; attempt < 60; attempt++) {
			double angle = random.nextDouble() * Math.TAU, away = Math.sqrt(random.nextDouble()) * far;
			BlockPos at = at(center.offset((int) (Math.cos(angle) * away), 0, (int) (Math.sin(angle) * away)));
			if (Math.abs(at.getY() - center.getY()) < 14 && stands(level, at)) return at;
		}
		return null;
	}

	/** The nearest place to the middle with room for something big. */
	BlockPos clearing(ServerLevel level, int size, int high) {
		for (int out = 0; out < map.radius * EDGE - size; out += 2) {
			int around = Math.max(1, (int) (Math.TAU * out / 3));
			for (int i = 0; i < around; i++) {
				BlockPos at = at(center.offset((int) Math.round(Math.cos(Math.TAU * i / around) * out), 0, (int) Math.round(Math.sin(Math.TAU * i / around) * out)));
				if (stands(level, at) && roomy(level, at, size, high)) return at;
			}
		}
		return middle(level);
	}

	private boolean roomy(ServerLevel level, BlockPos at, int size, int high) {
		for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
			if (Math.abs(at(at.offset(dx, 0, dz)).getY() - at.getY()) > 1) return false;
			for (int y = 1; y < high; y++) {
				BlockPos here = at.offset(dx, y, dz);
				if (!level.getBlockState(here).getCollisionShape(level, here).isEmpty() || !sea && !level.getFluidState(here).isEmpty()) return false;
			}
		}
		return true;
	}

	/** The same, for a world nobody drew. */
	static BlockPos highest(ServerLevel level, BlockPos column) {
		return level.dimensionType().hasCeiling() ? column : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
	}
}
