package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Plans and places a round, walled map floating above the world. The plan is made at once and placed over
 * several ticks. Placement goes through the normal block path, so the journal records it and Reset removes it.
 */
final class MapBuilder {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	private static final long BUDGET_NANOS = 35_000_000L;
	private static final int BARRIER_HEIGHT = 28;
	/** Falling this far below the floor counts as leaving the map. */
	static final int DEATH_DEPTH = 14;

	private final ServerLevel level;
	final RandomSource random = RandomSource.create();
	final int radius;
	final int players;
	private final double startRadius;
	/** The first block of open air in the middle of the map. */
	final BlockPos center;
	/** Where players start when the map decides that itself. */
	List<BlockPos> ownStarts;
	private final Long2ObjectLinkedOpenHashMap<BlockState> plan = new Long2ObjectLinkedOpenHashMap<>();
	private final ObjectIterator<Long2ObjectMap.Entry<BlockState>> placing;

	/** How far below the middle someone has left the map. Towers have floors under each other, so there it's further. */
	static int depth(ArenaMap map, int floors) {
		return map == ArenaMap.SNOW_TOWER || map == ArenaMap.SAND_TOWER ? (floors - 1) * Floors.GAP + 10 : DEATH_DEPTH;
	}

	MapBuilder(ServerLevel level, BlockPos near, ArenaMap map, int radius, int players, int floors) {
		this.level = level;
		this.radius = radius;
		this.players = players;
		// Maze starts sit in the middle of a corridor instead of inside a wall.
		this.startRadius = map == ArenaMap.MAZE ? 8.5 + 5 * Math.round((radius * map.startDistance - 8.5) / 5) : radius * map.startDistance;
		this.center = near.atY(chooseHeight(level, near, radius, depth(map, floors)));
		switch (map) {
			case COLOSSEUM -> colosseum();
			case FROZEN_LAKE -> frozenLake();
			case SKY_ISLANDS -> skyIslands();
			case LAVA_BRIDGES -> lavaBridges();
			case JUNGLE -> jungle();
			case MAZE -> maze();
			case CANYON -> canyon();
			case TOWN -> town();
			case MUSHROOMS -> mushrooms();
			case VOLCANO -> volcano();
			case CHERRY_GROVE -> cherryGrove();
			case MY_WORLD, RANDOM, VOTE -> throw new IllegalArgumentException(map + " has nothing to build");
			default -> Arenas.build(this, map, floors);
		}
		this.placing = plan.long2ObjectEntrySet().fastIterator();
	}

	/** Places as much as fits in one tick. Returns true once the map is finished. */
	boolean tick() {
		long deadline = System.nanoTime() + BUDGET_NANOS;
		while (placing.hasNext()) {
			Long2ObjectMap.Entry<BlockState> entry = placing.next();
			level.setBlock(BlockPos.of(entry.getLongKey()), entry.getValue(), FLAGS);
			placed++;
			if (System.nanoTime() > deadline) return false;
		}
		return true;
	}

	private int placed;

	/** How much is built, from 0 to 1. */
	float progress() {
		return plan.isEmpty() ? 1 : Math.min(1f, (float) placed / plan.size());
	}

	/** Where each player starts: evenly around the map, on ground that was cleared for them. */
	List<Vec3> starts() {
		List<Vec3> starts = new ArrayList<>();
		for (int i = 0; i < players; i++) starts.add(Vec3.atBottomCenterOf(start(i)));
		return starts;
	}

	private BlockPos start(int i) {
		if (ownStarts != null) return ownStarts.get(i);
		double angle = Math.TAU * i / players;
		return center.offset((int) Math.round(Math.cos(angle) * startRadius), 0, (int) Math.round(Math.sin(angle) * startRadius));
	}

	private static int chooseHeight(ServerLevel level, BlockPos near, int radius, int depth) {
		int highest = level.getMinY();
		for (int dx = -radius; dx <= radius; dx += 8) {
			for (int dz = -radius; dz <= radius; dz += 8) {
				BlockPos column = near.offset(dx, 0, dz);
				level.getChunk(column);
				highest = Math.max(highest, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).getY());
			}
		}
		return Math.min(highest + 16 + depth, level.getMaxY() - BARRIER_HEIGHT - 4);
	}

	// Maps

	/** Flat and open, with stands around the edge. */
	private void colosseum() {
		floor(0, (dx, dz, d) -> Math.abs(d - radius * 0.3) < 1 || d < 2 ? Blocks.RED_SAND : Blocks.SAND, Blocks.SANDSTONE);
		int stands = radius - 5;
		disc(radius, (dx, dz, d) -> {
			if (d < stands) return;
			int height = 3 + (int) (d - stands);
			for (int y = 0; y < height; y++) set(dx, y, dz, y == height - 1 ? Blocks.SMOOTH_SANDSTONE : Blocks.CUT_SANDSTONE);
		});
		int pillars = Math.max(6, radius / 5);
		for (int i = 0; i < pillars; i++) {
			BlockPos foot = around(Math.TAU * (i + 0.5) / pillars, radius * 0.42);
			for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 1, 5, 1)) set(foot.offset(pos), pos.getY() == 5 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE);
		}
		startPads(2, Blocks.SMOOTH_SANDSTONE);
		wall(-4, 11, r -> r.nextInt(5) == 0 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE);
	}

	/** Mostly ice, so everyone slides. */
	private void frozenLake() {
		double lake = radius * 0.6;
		floor(3, (dx, dz, d) -> d < lake ? (Math.sin(dx / 4.0) + Math.cos(dz / 5.0) > 0.9 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE) : Blocks.SNOW_BLOCK, Blocks.PACKED_ICE);
		disc((int) lake, (dx, dz, d) -> clearAbove(dx, dz));
		scatter(170, 3, 0, lake, p -> spike(p, 4 + random.nextInt(7)));
		scatter(28, 3, lake + 2, radius, p -> tree(p, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, 5 + random.nextInt(3), 2));
		startPads(2, Blocks.SNOW_BLOCK);
		wall(-4, 6, r -> r.nextInt(3) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
	}

	/** Nothing below the islands. Leaving them is fatal. */
	private void skyIslands() {
		int middle = Math.max(5, radius / 5);
		island(center, middle);
		int inner = Math.max(players, 4);
		for (int i = 0; i < inner; i++) {
			BlockPos stop = around(Math.TAU * (i + 0.5) / inner, startRadius * 0.62).above(random.nextInt(3) - 1);
			island(stop, 2 + radius / 20);
			bridge(stop, center, 1, Blocks.SPRUCE_PLANKS);
		}
		for (int i = 0; i < players; i++) {
			BlockPos start = start(i);
			island(start, 3 + radius / 24);
			// Two ways off every starting island.
			int nearest = (int) Math.floor((double) i / players * inner);
			bridge(start, around(Math.TAU * (nearest + 0.5) / inner, startRadius * 0.62), 1, Blocks.OAK_PLANKS);
			bridge(start, around(Math.TAU * (nearest - 0.5) / inner, startRadius * 0.62), 1, Blocks.OAK_PLANKS);
		}
		tree(center.offset(-2, 0, 1), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5, 2);
		startPads(1, Blocks.GRASS_BLOCK);
		wall(-3, 5, r -> Blocks.STAINED_GLASS.lightBlue());
		disc(radius + 3, (dx, dz, d) -> set(dx, -DEATH_DEPTH - 6, dz, Blocks.BARRIER));
		ring(radius + 1.5, radius + 3, (dx, dz, d) -> {
			for (int y = -DEATH_DEPTH - 6; y < -4; y++) set(dx, y, dz, Blocks.BARRIER);
		});
	}

	/** A lava lake crossed by paths that all meet in the middle. */
	private void lavaBridges() {
		disc(radius, (dx, dz, d) -> {
			set(dx, -4, dz, Blocks.NETHERRACK);
			set(dx, -3, dz, Blocks.LAVA);
			set(dx, -2, dz, Blocks.LAVA);
		});
		int middle = Math.max(5, radius / 5);
		platform(center, middle, Blocks.POLISHED_BLACKSTONE_BRICKS);
		for (int i = 0; i < 4; i++) {
			BlockPos foot = around(Math.TAU * (i + 0.5) / 4, middle - 1);
			pillar(foot, Blocks.CHISELED_POLISHED_BLACKSTONE, 3);
			set(foot.above(3), Blocks.SHROOMLIGHT);
		}
		int stops = Math.max(players, 4);
		for (int i = 0; i < stops; i++) {
			BlockPos stop = around(Math.TAU * (i + 0.5) / stops, startRadius * 0.6);
			platform(stop, 2, Blocks.BASALT);
			bridge(stop, center, 1, Blocks.NETHER_BRICKS);
			bridge(stop, around(Math.TAU * (i + 1.5) / stops, startRadius * 0.6), 1, Blocks.NETHER_BRICKS);
		}
		for (int i = 0; i < players; i++) {
			platform(start(i), 3, Blocks.POLISHED_BLACKSTONE_BRICKS);
			bridge(start(i), center, 2, Blocks.NETHER_BRICKS);
		}
		// Stepping stones for the brave.
		int stones = radius * radius / 40;
		for (int i = 0; i < stones; i++) {
			BlockPos stone = around(random.nextDouble() * Math.TAU, Math.sqrt(random.nextDouble()) * (radius - 2));
			for (int y = -3; y <= -1; y++) set(stone.above(y), Blocks.BASALT);
		}
		startPads(2, Blocks.POLISHED_BLACKSTONE_BRICKS);
		wall(-4, 6, r -> r.nextInt(4) == 0 ? Blocks.CRACKED_NETHER_BRICKS : Blocks.NETHER_BRICKS);
	}

	/** You rarely see further than a few blocks. */
	private void jungle() {
		floor(4, (dx, dz, d) -> pick(Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.PODZOL), Blocks.DIRT);
		int pools = Math.max(1, radius / 16);
		for (int i = 0; i < pools; i++) pool(random.nextDouble() * Math.TAU, random.nextDouble() * radius * 0.45, 3 + random.nextInt(3));
		scatter(130, 3, 0, radius, this::brokenWall);
		scatter(45, 3, 0, radius, p -> tree(p, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, 7 + random.nextInt(6), 3));
		scatter(16, 2, 0, radius, this::bush);
		scatter(30, 2, 0, radius, p -> pillar(p, Blocks.BAMBOO, 4 + random.nextInt(5)));
		scatter(3, 1, 0, radius, p -> set(p, pick(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.FERN)));
		startPads(1, Blocks.MOSS_BLOCK);
		wall(-4, 9, r -> r.nextInt(3) == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE);
	}

	/** Circular corridors with random openings and dead ends. */
	private void maze() {
		floor(0, (dx, dz, d) -> pick(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE), Blocks.DEEPSLATE);
		for (int r = 6; r < radius - 2; r += 5) {
			int openings = Math.max(3, r / 5);
			double turn = random.nextDouble() * Math.TAU;
			double halfWidth = 1.6 / r;
			int wallRadius = r;
			ring(r - 0.5, r + 0.7, (dx, dz, d) -> {
				double angle = Math.atan2(dz, dx) + Math.TAU - turn;
				double toOpening = Math.abs(((angle * openings / Math.TAU) % 1 + 1) % 1 - 0.5) / openings * Math.TAU;
				if (toOpening > halfWidth) pillar(center.offset(dx, 0, dz), pick(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS), 5);
			});
			// Cross walls between rings. Openings outnumber them, so no corridor is ever sealed.
			if (r + 5 >= radius - 2) continue;
			for (int i = 0; i < openings - 1; i++) {
				double angle = turn + Math.TAU * i / openings;
				for (double d = wallRadius + 0.5; d < wallRadius + 5; d += 0.5) pillar(around(angle, d), Blocks.DEEPSLATE_BRICKS, 5);
			}
		}
		scatter(45, 2, 0, radius, p -> {
			if (p.getY() == center.getY()) set(p, random.nextBoolean() ? Blocks.LANTERN : Blocks.SOUL_LANTERN);
		});
		startPads(1, Blocks.POLISHED_DEEPSLATE);
		wall(-4, 7, r -> Blocks.DEEPSLATE_BRICKS);
	}

	/** Flat-topped hills, each with one ramp up. */
	private void canyon() {
		floor(1, (dx, dz, d) -> random.nextInt(6) == 0 ? Blocks.TERRACOTTA : Blocks.RED_SAND, Blocks.RED_SANDSTONE);
		mesa(center, Math.max(4, radius / 7), 10, random.nextDouble() * Math.TAU);
		int count = radius / 6;
		for (int i = 0; i < count; i++) {
			int size = 3 + random.nextInt(3);
			for (int attempt = 0; attempt < 20; attempt++) {
				BlockPos at = around(random.nextDouble() * Math.TAU, radius * (0.3 + 0.6 * random.nextDouble()));
				if (isClear(at, size + 4)) {
					mesa(at, size, 5 + random.nextInt(4), Math.atan2(center.getZ() - at.getZ(), center.getX() - at.getX()) + (random.nextBoolean() ? 1.6 : -1.6));
					break;
				}
			}
		}
		scatter(90, 2, 0, radius, p -> {
			if (p.getY() <= center.getY() + 1) boulder(p, Blocks.RED_SANDSTONE);
		});
		scatter(40, 1, 0, radius, p -> set(p, Blocks.DEAD_BUSH));
		startPads(2, Blocks.SMOOTH_RED_SANDSTONE);
		wall(-4, 9, r -> pick(Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.orange(), Blocks.DYED_TERRACOTTA.red()));
	}

	/** Houses on a loose grid, with streets between them. */
	private void town() {
		floor(0, (dx, dz, d) -> d < 6 ? Blocks.POLISHED_ANDESITE : pick(Blocks.COBBLESTONE, Blocks.STONE, Blocks.GRAVEL, Blocks.ANDESITE), Blocks.STONE);
		for (int x = -radius; x <= radius; x += 12) {
			for (int z = -radius; z <= radius; z += 12) {
				BlockPos at = center.offset(x + 6 + random.nextInt(3) - 1, 0, z + 6 + random.nextInt(3) - 1);
				double d = Math.hypot(at.getX() - center.getX(), at.getZ() - center.getZ());
				if (d > 9 && d < radius - 5 && isClear(at, 7)) house(at, random.nextInt(4) > 0);
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, 1, 0, 1)) set(center.offset(pos), pos.getX() == 0 && pos.getZ() == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICK_SLAB);
		scatter(60, 3, 7, radius, p -> {
			if (p.getY() == center.getY()) set(p, pick(Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.OAK_LEAVES, Blocks.LANTERN));
		});
		startPads(1, Blocks.POLISHED_ANDESITE);
		wall(-4, 8, r -> r.nextInt(4) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
	}

	/** Seven by seven, open on three sides, with steps up to the second floor. */
	private void house(BlockPos at, boolean tall) {
		Block walls = pick(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BRICKS, Blocks.DYED_TERRACOTTA.white());
		int top = tall ? 9 : 4;
		for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -3, 3, top, 3)) {
			int x = pos.getX(), y = pos.getY(), z = pos.getZ();
			boolean edgeX = Math.abs(x) == 3, edgeZ = Math.abs(z) == 3;
			boolean ceiling = y == 4 || y == 9;
			if (edgeX && edgeZ) {
				set(at.offset(pos), Blocks.SPRUCE_LOG);
			} else if (ceiling) {
				// The gap above the steps.
				if (tall && y == 4 && z == -2 && x >= -1 && x <= 1) continue;
				set(at.offset(pos), Blocks.SPRUCE_PLANKS);
			} else if (edgeX || edgeZ) {
				int along = edgeX ? z : x;
				boolean door = y < 2 && along == 0 && z != -3;
				boolean window = y > 4 && (y == 6 || y == 7) && Math.abs(along) <= 1;
				if (!door && !window) set(at.offset(pos), y == 1 && Math.abs(along) == 2 && z != -3 ? Blocks.GLASS : walls);
			} else if (tall && y < 4 && z == -2 && x >= -2 && x <= 1 && y <= x + 2) {
				set(at.offset(pos), Blocks.STONE_BRICKS);
			}
		}
		set(at.offset(2, 0, -1), Blocks.LANTERN);
	}

	/** Ladders up the stems, slime to land on. */
	private void mushrooms() {
		floor(2, (dx, dz, d) -> pick(Blocks.MYCELIUM, Blocks.MYCELIUM, Blocks.MYCELIUM, Blocks.PODZOL), Blocks.DIRT);
		mushroom(center, 6, 5, Blocks.RED_MUSHROOM_BLOCK);
		int count = radius * radius / 90;
		List<BlockPos> placed = new ArrayList<>(List.of(center));
		for (int attempt = 0; attempt < count * 8 && placed.size() <= count; attempt++) {
			BlockPos at = around(random.nextDouble() * Math.TAU, 8 + random.nextDouble() * (radius - 14));
			if (!isClear(at, 7) || placed.stream().anyMatch(p -> p.closerThan(at, 8))) continue;
			placed.add(at);
			mushroom(at, 5 + random.nextInt(7), 2 + random.nextInt(3), random.nextBoolean() ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK);
		}
		scatter(60, 3, 3, radius, ground -> {
			if (ground.getY() > center.getY() + 3 || !at(ground.above()).isAir()) return;
			for (BlockPos pos : BlockPos.betweenClosed(0, -1, 0, 1, -1, 1)) if (planned(ground.offset(pos)) && !planned(ground.offset(pos).above())) set(ground.offset(pos), Blocks.SLIME_BLOCK);
		});
		scatter(14, 2, 0, radius, p -> set(p, pick(Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM)));
		startPads(1, Blocks.MYCELIUM);
		wall(-4, 9, r -> r.nextInt(4) == 0 ? Blocks.RED_MUSHROOM_BLOCK : Blocks.MUSHROOM_STEM);
	}

	private void mushroom(BlockPos foot, int height, int cap, Block block) {
		BlockPos ladder = foot.north();
		pillar(foot, Blocks.MUSHROOM_STEM, height);
		for (BlockPos pos : BlockPos.betweenClosed(-cap, height, -cap, cap, height, cap)) {
			if (pos.getX() * pos.getX() + pos.getZ() * pos.getZ() <= cap * cap + 1) set(foot.offset(pos), block);
		}
		for (int y = 0; y <= height; y++) plan.put(ladder.above(y).asLong(), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
	}

	/** A cone you can walk up, with a lava ring around a small island on top. */
	private void volcano() {
		int top = Math.min(9, radius / 5 + 3);
		disc(radius, (dx, dz, d) -> {
			int height = d < 6 ? top : Math.max(0, (int) Math.round(top - (d - 6) * 0.75));
			for (int y = -4; y < height - 1; y++) set(dx, y, dz, Blocks.BASALT);
			double streak = Math.sin(Math.atan2(dz, dx) * 5 + d / 6);
			set(dx, height - 1, dz, height > 0 && streak > 0.92 ? Blocks.MAGMA_BLOCK : pick(Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.TUFF));
			if (d > 2.5 && d < 4.5) set(dx, height - 1, dz, Blocks.LAVA);
			if (d <= 2.5) set(dx, height - 1, dz, Blocks.OBSIDIAN);
		});
		scatter(70, 3, 6 + top, radius, p -> boulder(p, Blocks.BLACKSTONE));
		scatter(150, 3, 6 + top, radius, p -> pillar(p, Blocks.POLISHED_BASALT, 3 + random.nextInt(4)));
		startPads(2, Blocks.POLISHED_BLACKSTONE);
		wall(-4, 9, r -> r.nextInt(5) == 0 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE);
	}

	/** Soft hills, cherry trees to hide under, a pond, and a raised stone shrine in the middle worth holding. */
	private void cherryGrove() {
		floor(3, (dx, dz, d) -> pick(Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK), Blocks.DIRT);
		pool(random.nextDouble() * Math.TAU, radius * 0.5, Math.max(2, radius / 12));
		// The shrine: two steps up, lanterns on its corners.
		disc(5, (dx, dz, d) -> {
			clearAbove(dx, dz);
			int height = d <= 3.5 ? 2 : 1;
			for (int y = -4; y < height; y++) set(dx, y, dz, Blocks.STONE_BRICKS);
			set(dx, height - 1, dz, d < 1 ? Blocks.CHISELED_STONE_BRICKS : d <= 3.5 ? Blocks.POLISHED_ANDESITE : Blocks.MOSSY_STONE_BRICKS);
		});
		for (int x : new int[] {-3, 3}) for (int z : new int[] {-3, 3}) {
			BlockPos post = center.offset(x, 2, z);
			pillar(post, Blocks.STONE_BRICK_WALL, 2);
			set(post.above(2), Blocks.LANTERN);
		}
		scatter(55, 3, 9, radius, p -> tree(p, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5 + random.nextInt(3), 3));
		scatter(140, 3, 9, radius, p -> boulder(p, Blocks.MOSSY_COBBLESTONE));
		scatter(5, 1, 6, radius, p -> set(p, Blocks.PINK_PETALS));
		startPads(1, Blocks.MOSS_BLOCK);
		wall(-4, 8, r -> pick(Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS));
	}

	// Ground and walls

	interface Cell {
		void at(int dx, int dz, double distance);
	}

	private interface Paint {
		Block at(int dx, int dz, double distance);
	}

	void disc(int size, Cell cell) {
		ring(-1, size, cell);
	}

	/** Every column with a distance from the middle in (from, to]. */
	void ring(double from, double to, Cell cell) {
		int reach = Mth.ceil(to);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double distance = Math.sqrt(dx * dx + dz * dz);
				if (distance > from && distance <= to) cell.at(dx, dz, distance);
			}
		}
	}

	private void floor(int hills, Paint top, Block fill) {
		disc(radius, (dx, dz, d) -> {
			double wave = Math.sin((dx + center.getX()) / 7.0) * Math.cos((dz + center.getZ()) / 8.5) + Math.sin((dx - dz) / 13.0) * 0.5;
			int height = (int) Math.round(Math.max(0, wave) * hills * Math.min(1, (radius - d) / 6));
			for (int y = -4; y < height - 1; y++) set(dx, y, dz, fill);
			set(dx, height - 1, dz, top.at(dx, dz, d));
		});
	}

	/** The wall people see, then an unbreakable invisible one behind it and a floor under it. */
	private void wall(int bottom, int top, Function<RandomSource, Block> block) {
		ring(radius, radius + 1.5, (dx, dz, d) -> {
			int height = top - random.nextInt(2);
			for (int y = bottom; y < height; y++) set(dx, y, dz, block.apply(random));
		});
		fence(-4);
		if (bottom == -4) disc(radius + 3, (dx, dz, d) -> set(dx, -5, dz, Blocks.BARRIER));
	}

	/** Nobody gets out, and nobody sees why. */
	void fence(int from) {
		ring(radius + 1.5, radius + 3, (dx, dz, d) -> {
			for (int y = from; y < BARRIER_HEIGHT; y++) set(dx, y, dz, Blocks.BARRIER);
		});
	}

	/** Clears a flat, safe patch at every start. */
	private void startPads(int size, Block block) {
		for (int i = 0; i < players; i++) {
			BlockPos start = start(i);
			for (BlockPos pos : BlockPos.betweenClosed(-size, 0, -size, size, 0, size)) {
				BlockPos at = start.offset(pos);
				clearAbove(at.getX() - center.getX(), at.getZ() - center.getZ());
				set(at.below(), block);
			}
		}
	}

	private void clearAbove(int dx, int dz) {
		for (int y = 0; y < BARRIER_HEIGHT; y++) plan.remove(center.offset(dx, y, dz).asLong());
	}

	boolean isClear(BlockPos at, int distance) {
		for (int i = 0; i < players; i++) if (start(i).closerThan(at, distance)) return false;
		return true;
	}

	BlockPos around(double angle, double distance) {
		return center.offset((int) Math.round(Math.cos(angle) * distance), 0, (int) Math.round(Math.sin(angle) * distance));
	}

	private void platform(BlockPos middle, int size, Block block) {
		for (BlockPos pos : BlockPos.betweenClosed(-size, 0, -size, size, 0, size)) {
			if (pos.getX() * pos.getX() + pos.getZ() * pos.getZ() > size * size + 1) continue;
			for (int y = -4; y <= -1; y++) set(middle.offset(pos).above(y), block);
		}
	}

	/** A grassy top that narrows to a point underneath. */
	private void island(BlockPos top, int size) {
		for (int depth = 1; depth <= size + 1; depth++) {
			double reach = size * Math.sqrt(1 - (depth - 1.0) / (size + 1)) + 0.3;
			for (BlockPos pos : BlockPos.betweenClosed(-size, 0, -size, size, 0, size)) {
				if (Math.sqrt(pos.getX() * pos.getX() + pos.getZ() * pos.getZ()) > reach) continue;
				set(top.offset(pos).below(depth), depth == 1 ? Blocks.GRASS_BLOCK : depth == 2 ? Blocks.DIRT : Blocks.STONE);
			}
		}
	}

	/** A straight path that climbs at most one block at a time. Never replaces ground that is already there. */
	private void bridge(BlockPos from, BlockPos to, int width, Block block) {
		int steps = 2 * Math.max(Math.abs(to.getX() - from.getX()), Math.abs(to.getZ() - from.getZ()));
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / Math.max(1, steps);
			BlockPos at = BlockPos.containing(Mth.lerp(t, from.getX(), to.getX()) + 0.5, Mth.lerp(t, from.getY(), to.getY()) + 0.5 - 1, Mth.lerp(t, from.getZ(), to.getZ()) + 0.5);
			for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, width, 0, width)) {
				BlockPos plank = at.offset(pos);
				if (!planned(plank) && !planned(plank.above()) || plan.containsKey(plank.asLong()) && plan.get(plank.asLong()).is(Blocks.LAVA)) set(plank, block);
			}
		}
	}

	private void mesa(BlockPos middle, int size, int height, double rampAngle) {
		Block[] bands = {Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.orange(), Blocks.DYED_TERRACOTTA.red(), Blocks.DYED_TERRACOTTA.yellow(), Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.white(), Blocks.DYED_TERRACOTTA.brown()};
		for (BlockPos pos : BlockPos.betweenClosed(-size, 0, -size, size, height - 1, size)) {
			if (pos.getX() * pos.getX() + pos.getZ() * pos.getZ() <= size * size + 1) set(middle.offset(pos), bands[pos.getY() % bands.length]);
		}
		// One block down for every block out, three wide.
		for (int step = 1; step < height; step++) {
			double out = size + step;
			for (double side = -1; side <= 1; side += 0.5) {
				double x = Math.cos(rampAngle) * out - Math.sin(rampAngle) * side;
				double z = Math.sin(rampAngle) * out + Math.cos(rampAngle) * side;
				BlockPos foot = middle.offset((int) Math.round(x), 0, (int) Math.round(z));
				int dx = foot.getX() - center.getX();
				int dz = foot.getZ() - center.getZ();
				if (dx * dx + dz * dz > radius * radius) continue;
				for (int y = 0; y < height - step; y++) if (!planned(foot.above(y))) set(foot.above(y), Blocks.SMOOTH_RED_SANDSTONE);
			}
		}
	}

	/** Flattens the ground so the water is level with it and cannot run off. */
	private void pool(double angle, double distance, int size) {
		BlockPos middle = around(angle, distance);
		for (BlockPos pos : BlockPos.betweenClosed(-size - 2, 0, -size - 2, size + 2, 0, size + 2)) {
			double d = Math.sqrt(pos.getX() * pos.getX() + pos.getZ() * pos.getZ());
			BlockPos at = middle.offset(pos);
			if (d > size + 2 || at(at.below()).is(Blocks.WATER)) continue;
			clearAbove(at.getX() - center.getX(), at.getZ() - center.getZ());
			set(at.below(), d <= size ? Blocks.WATER : Blocks.MOSS_BLOCK);
			set(at.below(2), Blocks.CLAY);
		}
	}

	// Details

	interface Piece {
		void place(BlockPos ground);
	}

	/** Places roughly one piece per {@code area} blocks of floor between two distances from the middle. */
	private void scatter(int area, int margin, double from, double to, Piece piece) {
		double outer = Math.min(to, radius - margin);
		int count = (int) (Math.PI * (outer * outer - from * from) / area);
		for (int i = 0; i < count; i++) {
			double away = Math.sqrt(from * from + random.nextDouble() * (outer * outer - from * from));
			BlockPos spot = around(random.nextDouble() * Math.TAU, away);
			for (int y = 16; y >= -1; y--) {
				BlockPos ground = spot.above(y);
				if (!planned(ground.below())) continue;
				if (at(ground.below()).isSolidRender()) piece.place(ground);
				break;
			}
		}
	}

	private void tree(BlockPos ground, Block log, Block leaves, int height, int spread) {
		BlockState leaf = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (BlockPos pos : BlockPos.betweenClosed(-spread, height - 2, -spread, spread, height + 1, spread)) {
			int reach = pos.getY() >= height ? spread - 1 : spread;
			boolean inside = Math.abs(pos.getX()) <= reach && Math.abs(pos.getZ()) <= reach && Math.abs(pos.getX()) + Math.abs(pos.getZ()) < reach * 2;
			BlockPos at = ground.offset(pos);
			if (inside && !planned(at)) plan.put(at.asLong(), leaf);
		}
		pillar(ground, log, height);
	}

	private void bush(BlockPos ground) {
		BlockState leaf = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, 1, 1, 1)) {
			BlockPos at = ground.offset(pos);
			if (Math.abs(pos.getX()) + pos.getY() + Math.abs(pos.getZ()) <= 2 && !planned(at)) plan.put(at.asLong(), leaf);
		}
	}

	private void spike(BlockPos ground, int height) {
		pillar(ground, Blocks.PACKED_ICE, height);
		for (BlockPos side : List.of(ground.north(), ground.south(), ground.east(), ground.west())) pillar(side, Blocks.PACKED_ICE, random.nextInt(height));
	}

	private void pillar(BlockPos ground, Block block, int height) {
		for (int y = 0; y < height; y++) set(ground.above(y), block);
	}

	private void boulder(BlockPos ground, Block block) {
		for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, 1, 1, 1)) {
			if (Math.abs(pos.getX()) + pos.getY() + Math.abs(pos.getZ()) <= 1 || random.nextInt(4) == 0) set(ground.offset(pos), block);
		}
	}

	private void brokenWall(BlockPos ground) {
		boolean alongX = random.nextBoolean();
		int length = 3 + random.nextInt(4);
		for (int i = 0; i < length; i++) {
			BlockPos foot = alongX ? ground.east(i) : ground.south(i);
			if (!foot.closerThan(center.atY(foot.getY()), radius - 2)) return;
			pillar(foot, pick(Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE), 1 + random.nextInt(3));
		}
	}

	private Block pick(Block... blocks) {
		return blocks[random.nextInt(blocks.length)];
	}

	boolean planned(BlockPos pos) {
		return plan.containsKey(pos.asLong());
	}

	private BlockState at(BlockPos pos) {
		return plan.getOrDefault(pos.asLong(), Blocks.AIR.defaultBlockState());
	}

	void set(int dx, int dy, int dz, Block block) {
		set(center.offset(dx, dy, dz), block);
	}

	void set(BlockPos pos, Block block) {
		plan.put(pos.asLong(), block.defaultBlockState());
	}
}
