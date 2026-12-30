package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Places a round map floating above the world. {@link Maps} draws it, away from the game so nothing stutters, and
 * it's placed over several ticks. Placement goes through the normal block path, so the journal records it and Reset
 * removes it.
 */
final class MapBuilder {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	private static final long BUDGET_NANOS = 35_000_000L;
	/** Falling this far below the floor counts as leaving the map. */
	static final int DEATH_DEPTH = 14;
	/** What's behind the edge, for the view. */
	private static final int SCENERY = 14;

	private final ServerLevel level;
	private final ArenaMap map;
	final RandomSource random = RandomSource.create();
	final int radius;
	final int players;
	private final double startRadius;
	/** The first block of open air in the middle of the map. */
	final BlockPos center;
	/** Where players start when the map decides that itself. */
	List<BlockPos> ownStarts;
	private final Long2ObjectLinkedOpenHashMap<BlockState> plan = new Long2ObjectLinkedOpenHashMap<>();
	/** The drawing, once it's done. Places that belong to a goal are planned at once instead. */
	private CompletableFuture<Drawing> drawing;
	private Drawing drawn;
	private long[] where;
	private BlockState[] what;
	private int placed;

	/** A finished map, in the order it's placed: one piece of the world after the other from the middle outwards, and each from the bottom up. */
	private record Drawing(Sketch map, long[] keys, BlockState[] blocks) {
	}

	/** How far below the middle someone has left the map. Towers have floors under each other, so there it's further. */
	static int depth(ArenaMap map, int floors) {
		if (map == ArenaMap.BED_ISLANDS) return 24;
		return map == ArenaMap.SNOW_TOWER || map == ArenaMap.SAND_TOWER ? (floors - 1) * Floors.GAP + 10 : DEATH_DEPTH;
	}

	MapBuilder(ServerLevel level, BlockPos near, ArenaMap map, int radius, int players, int floors) {
		this(level, near, map, radius, players, floors, null);
	}

	/** @param beds where everything is in Bed Wars, or null for any other map */
	MapBuilder(ServerLevel level, BlockPos near, ArenaMap map, int radius, int players, int floors, BedPlan beds) {
		if (map == ArenaMap.MY_WORLD || map == ArenaMap.RANDOM || map == ArenaMap.VOTE) throw new IllegalArgumentException(map + " has nothing to build");
		this.level = level;
		this.map = map;
		this.radius = radius;
		this.players = players;
		this.startRadius = startRadius(map, radius);
		this.center = near.atY(chooseHeight(level, near, radius + SCENERY, Math.max(depth(map, floors), 22)));
		if (beds != null) {
			long seed = random.nextLong();
			ownStarts = new ArrayList<>();
			for (int i = 0; i < players; i++) {
				int[] at = beds.bases.get(i % beds.teams).at(BedPlan.SPAWN);
				ownStarts.add(center.offset(at[0], 0, at[1]));
			}
			drawing = CompletableFuture.supplyAsync(() -> {
				Sketch sketch = new Sketch(radius, players, beds.ring, seed);
				BedMaps.draw(sketch, beds);
				return inOrder(sketch);
			}).whenComplete((done, e) -> {
				if (e != null) Matchpoint.LOGGER.error("Drawing the Bed Wars islands didn't work", e);
			});
			return;
		}
		if (map.special()) {
			Arenas.build(this, map, floors);
			where = plan.keySet().toLongArray();
			what = plan.values().toArray(BlockState[]::new);
			return;
		}
		long seed = random.nextLong();
		drawing = CompletableFuture.supplyAsync(() -> draw(map, radius, players, seed)).exceptionally(e -> {
			// A plain floor still makes a round, and the log says what went wrong.
			Matchpoint.LOGGER.error("Drawing {} didn't work", map, e);
			Sketch plain = new Sketch(radius, players, startRadius, seed);
			plain.ground(radius + 2, (x, z, d) -> 0, (x, y, z) -> "smooth_stone", (x, y, z) -> "stone");
			plain.fence(plain.bottom);
			plain.base();
			return inOrder(plain);
		});
	}

	static double startRadius(ArenaMap map, int radius) {
		// Maze starts sit in the middle of a corridor instead of inside a wall.
		return map == ArenaMap.MAZE ? 8.5 + 5 * Math.round((radius * map.startDistance - 8.5) / 5) : radius * map.startDistance;
	}

	private static Drawing draw(ArenaMap map, int radius, int players, long seed) {
		Sketch sketch = new Sketch(radius, players, startRadius(map, radius), seed);
		Maps.draw(map.name(), sketch);
		return inOrder(sketch);
	}

	private static Drawing inOrder(Sketch sketch) {
		Map<Long, String> blocks = sketch.finish();
		long[] keys = blocks.keySet().stream().sorted(java.util.Comparator.<Long>comparingInt(k -> piece(Sketch.x(k) + 512 >> 4, Sketch.z(k) + 512 >> 4)).thenComparingInt(Sketch::y)).mapToLong(Long::longValue).toArray();
		BlockState[] states = new BlockState[keys.length];
		for (int i = 0; i < keys.length; i++) states[i] = state(blocks.get(keys[i]));
		return new Drawing(sketch, keys, states);
	}

	/** The number of a piece of the world. Those in the middle come first. */
	private static int piece(int x, int z) {
		return ((x - 32) * (x - 32) + (z - 32) * (z - 32)) * 4096 + x * 64 + z;
	}

	/** Places as much as fits in one tick. Returns true once the map is finished. */
	boolean tick() {
		if (where == null) {
			if (!drawing.isDone()) return false;
			drawn = drawing.join();
			where = new long[drawn.keys.length];
			what = drawn.blocks;
			for (int i = 0; i < where.length; i++) {
				long key = drawn.keys[i];
				where[i] = BlockPos.asLong(center.getX() + Sketch.x(key), center.getY() + Sketch.y(key), center.getZ() + Sketch.z(key));
			}
			return false;
		}
		long deadline = System.nanoTime() + BUDGET_NANOS;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		while (placed < where.length) {
			level.setBlock(pos.set(where[placed]).immutable(), what[placed], FLAGS);
			placed++;
			if (System.nanoTime() > deadline) return false;
		}
		return true;
	}

	/** Everywhere this put something, once it's done. */
	long[] blocks() {
		return where;
	}

	/** How much is built, from 0 to 1. */
	float progress() {
		return where == null ? 0 : where.length == 0 ? 1 : Math.min(1f, (float) placed / where.length);
	}

	/** What it looks like, once it's drawn. Null where a goal looks after that itself. */
	Sketch sketch() {
		return drawn == null ? null : drawn.map;
	}

	/** Where people can stand on this map, or null where a goal looks after that itself. */
	Ground ground() {
		return drawn == null ? null : new Ground(center, drawn.map, map == ArenaMap.SUNKEN_CITY);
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
		return Math.min(highest + 10 + depth, level.getMaxY() - Sketch.CEILING - 6);
	}

	// From words to blocks

	/** Blocks a map asked for that don't exist, for the tests. */
	static final java.util.Set<String> WRONG = ConcurrentHashMap.newKeySet();
	private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();

	/** The block a drawing means, such as "spruce_stairs[facing=east]". */
	static BlockState state(String words) {
		return STATES.computeIfAbsent(words, w -> {
			String wrong = problem(w);
			if (wrong != null) {
				Matchpoint.LOGGER.warn("A map wants {}: {}", w, wrong);
				WRONG.add(w + ": " + wrong);
			}
			Block block = Play.block(Sketch.name(w));
			BlockState state = block.defaultBlockState();
			for (String[] part : parts(w)) {
				Property<?> property = block.getStateDefinition().getProperty(part[0]);
				if (property != null) state = with(state, property, part[1]);
			}
			return state;
		});
	}

	/** What's wrong with a block's description, or null. The tests go through every one there is. */
	static String problem(String words) {
		if (!BuiltInRegistries.BLOCK.containsKey(Identifier.withDefaultNamespace(Sketch.name(words)))) return "no such block";
		Block block = Play.block(Sketch.name(words));
		for (String[] part : parts(words)) {
			Property<?> property = block.getStateDefinition().getProperty(part[0]);
			if (property == null) return "it has no " + part[0];
			if (property.getValue(part[1]).isEmpty()) return part[0] + " can't be " + part[1];
		}
		return null;
	}

	private static List<String[]> parts(String words) {
		int from = words.indexOf('[');
		if (from < 0) return List.of();
		List<String[]> parts = new ArrayList<>();
		for (String part : words.substring(from + 1, words.length() - 1).split(",")) parts.add(part.split("="));
		return parts;
	}

	private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
		return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
	}

	// For the places that belong to a goal

	interface Cell {
		void at(int dx, int dz, double distance);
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

	/** Nobody gets out, and nobody sees why. */
	void fence(int from) {
		ring(radius + 1.5, radius + 3, (dx, dz, d) -> {
			for (int y = from; y < Sketch.CEILING; y++) set(dx, y, dz, Blocks.BARRIER);
		});
	}

	boolean isClear(BlockPos at, int distance) {
		for (int i = 0; i < players; i++) if (start(i).closerThan(at, distance)) return false;
		return true;
	}

	BlockPos around(double angle, double distance) {
		return center.offset((int) Math.round(Math.cos(angle) * distance), 0, (int) Math.round(Math.sin(angle) * distance));
	}

	void tree(BlockPos ground, Block log, Block leaves, int height, int spread) {
		BlockState leaf = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (BlockPos pos : BlockPos.betweenClosed(-spread, height - 2, -spread, spread, height + 1, spread)) {
			int reach = pos.getY() >= height ? spread - 1 : spread;
			boolean inside = Math.abs(pos.getX()) <= reach && Math.abs(pos.getZ()) <= reach && Math.abs(pos.getX()) + Math.abs(pos.getZ()) < reach * 2;
			BlockPos at = ground.offset(pos);
			if (inside && !planned(at)) plan.put(at.asLong(), leaf);
		}
		for (int y = 0; y < height; y++) set(ground.above(y), log);
	}

	boolean planned(BlockPos pos) {
		return plan.containsKey(pos.asLong());
	}

	void set(int dx, int dy, int dz, Block block) {
		set(center.offset(dx, dy, dz), block);
	}

	void set(BlockPos pos, Block block) {
		plan.put(pos.asLong(), block.defaultBlockState());
	}

	/** The same with words, such as "spruce_stairs[facing=east]". */
	void put(int dx, int dy, int dz, String block) {
		plan.put(center.offset(dx, dy, dz).asLong(), state(block));
	}

	boolean free(int dx, int dy, int dz) {
		return !plan.containsKey(center.offset(dx, dy, dz).asLong());
	}
}
