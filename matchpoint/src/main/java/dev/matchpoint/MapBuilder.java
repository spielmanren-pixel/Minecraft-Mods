package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
	private static final long BUDGET_NANOS = 35_000_000L, QUIET_NANOS = 9_000_000L, BEHIND_NANOS = 4_000_000L;
	/** Falling this far below the floor counts as leaving the map. */
	static final int DEATH_DEPTH = 14;
	/** How far the things to look at reach behind the edge. The arenas of the party games are small, so there it's further. */
	private static final int SCENERY = 14, ARENA_SCENERY = 26;

	/** Whatever happens, nobody waits longer than this for light. */
	private static final int LONGEST_DARK = 60;

	private final ServerLevel level;
	final ArenaMap map;
	/** Nothing of it is further down than this, and the land below begins even further down. */
	final int lowest;
	final RandomSource random = RandomSource.create();
	final int radius;
	final int players;
	private final double startRadius;
	/** The first block of open air in the middle of the map. */
	final BlockPos center;
	/** Where players start when the map decides that itself. */
	List<BlockPos> ownStarts;
	/** The drawing, once it's done. */
	private CompletableFuture<Drawing> drawing;
	private Drawing drawn;
	private long[] where;
	private BlockState[] what;
	private int placed;

	/** A finished map, in the order it's placed: one piece of the world after the other from the middle outwards, and each from the bottom up. */
	record Drawing(Sketch map, long[] keys, BlockState[] blocks, Map<Long, CompoundTag> more) {
		Drawing(Sketch map, long[] keys, BlockState[] blocks) {
			this(map, keys, blocks, Map.of());
		}
	}

	/** How far below the middle someone has left the map. Towers have floors under each other, so there it's further. */
	static int depth(ArenaMap map, int floors) {
		if (map == ArenaMap.BED_ISLANDS || map == ArenaMap.SKY_RING) return 24;
		if (map == ArenaMap.LOBBY) return Well.END + 5;
		return map == ArenaMap.SNOW_TOWER ? (floors - 1) * Floors.GAP + 10 : DEATH_DEPTH;
	}

	MapBuilder(ServerLevel level, BlockPos near, ArenaMap map, int radius, int players, int floors) {
		this(level, near, map, radius, players, floors, null, null);
	}

	/** @param beds where everything is in Bed Wars, or null for any other map, @param ahead what's drawn already, or null */
	MapBuilder(ServerLevel level, BlockPos near, ArenaMap map, int radius, int players, int floors, BedPlan beds, Blueprints ahead) {
		this(level, near, new Blueprints.Key(map, radius, players, floors), beds, ahead);
	}

	MapBuilder(ServerLevel level, BlockPos near, Blueprints.Key key, BedPlan beds, Blueprints ahead) {
		ArenaMap map = key.map();
		int radius = key.radius(), players = key.players(), floors = key.floors();
		if (map == ArenaMap.MY_WORLD || map == ArenaMap.RANDOM || map == ArenaMap.VOTE) throw new IllegalArgumentException(map + " has nothing to build");
		this.level = level;
		this.map = map;
		this.radius = radius;
		this.players = players;
		this.startRadius = startRadius(map, radius);
		int deep = Math.max(key.own() != null ? key.own().depth() : depth(map, floors), 22);
		this.center = near.atY(chooseHeight(level, near, radius + (map.special() ? ARENA_SCENERY : SCENERY), deep, key.own() != null ? key.own().high + 2 : Sketch.CEILING + 6));
		this.lowest = center.getY() - deep - 6;
		if (beds != null) {
			long seed = random.nextLong();
			ownStarts = new ArrayList<>();
			for (int i = 0; i < players; i++) {
				int[] at = beds.at(i % beds.teams, BedPlan.Spot.SPAWN);
				ownStarts.add(center.offset(at[0], at[1], at[2]));
			}
			drawing = CompletableFuture.supplyAsync(() -> {
				if (beds.own != null) return OwnMaps.drawing(beds.own.ready(), players);
				Sketch sketch = new Sketch(radius, players, beds.ring, seed);
				BedMaps.draw(sketch, beds);
				return inOrder(sketch);
			}).whenComplete((done, e) -> {
				if (e != null) Matchpoint.LOGGER.error("Drawing the Bed Wars islands didn't work", e);
			});
			return;
		}
		int[][] at = map.special() ? PartyMaps.starts(map.name(), players) : null;
		if (at != null) {
			ownStarts = new ArrayList<>();
			for (int[] spot : at) ownStarts.add(center.offset(spot[0], 0, spot[1]));
		}
		CompletableFuture<Drawing> before = ahead == null ? null : ahead.take(key);
		drawing = before != null ? before : drawing(key);
	}

	/** Draws a map away from the game. */
	static CompletableFuture<Drawing> drawing(Blueprints.Key key) {
		ArenaMap map = key.map();
		int radius = key.radius(), players = key.players();
		long seed = RandomSource.create().nextLong();
		if (key.own() != null) return CompletableFuture.supplyAsync(() -> OwnMaps.drawing(key.own(), players)).whenComplete((done, e) -> {
			if (e != null) Matchpoint.LOGGER.error("Drawing {} didn't work", key.own().name, e);
		});
		if (map.special()) return CompletableFuture.supplyAsync(() -> {
			Sketch sketch = new Sketch(radius, players, startRadius(map, radius), seed);
			sketch.ownStarts = PartyMaps.starts(map.name(), players);
			PartyMaps.draw(map.name(), sketch, key.floors());
			return inOrder(sketch);
		}).whenComplete((done, e) -> {
			if (e != null) Matchpoint.LOGGER.error("Drawing {} didn't work", map, e);
		});
		return CompletableFuture.supplyAsync(() -> draw(map, radius, players, seed)).exceptionally(e -> {
			// A plain floor still makes a round, and the log says what went wrong.
			Matchpoint.LOGGER.error("Drawing {} didn't work", map, e);
			Sketch plain = new Sketch(radius, players, startRadius(map, radius), seed);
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
		long[] keys = inOrder(blocks.keySet());
		BlockState[] states = new BlockState[keys.length];
		for (int i = 0; i < keys.length; i++) states[i] = state(blocks.get(keys[i]));
		return new Drawing(sketch, keys, states);
	}

	/** One piece of the world after the other from the middle outwards, and each from the bottom up. */
	static long[] inOrder(java.util.Collection<Long> keys) {
		return keys.stream().sorted(java.util.Comparator.<Long>comparingInt(k -> piece(Sketch.x(k) + 512 >> 4, Sketch.z(k) + 512 >> 4)).thenComparingInt(Sketch::y)).mapToLong(Long::longValue).toArray();
	}

	/** The number of a piece of the world. Those in the middle come first. */
	private static int piece(int x, int z) {
		return ((x - 32) * (x - 32) + (z - 32) * (z - 32)) * 4096 + x * 64 + z;
	}

	/** The light on the new map, until it's all worked out. */
	private CompletableFuture<?> light;
	private int dark;

	/** Nobody goes there before its light is done, or the shadows would come later than the map. */
	private boolean lit() {
		if (light == null) {
			int reach = (radius + ARENA_SCENERY >> 4) + 1;
			List<CompletableFuture<?>> all = new ArrayList<>();
			for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) all.add(level.getChunkSource().getLightEngine().waitForPendingTasks((center.getX() >> 4) + x, (center.getZ() >> 4) + z));
			light = CompletableFuture.allOf(all.toArray(CompletableFuture[]::new));
		}
		return light.isDone() || ++dark > LONGEST_DARK;
	}

	/** Places as much as fits in one tick. Returns true once the map is finished. */
	boolean tick() {
		return tick(BUDGET_NANOS);
	}

	/** The same, but only as much as nobody notices. For a map that nobody waits for yet. */
	boolean quietly() {
		return tick(QUIET_NANOS);
	}

	/** Even less, while a game is on. */
	boolean behind() {
		return tick(BEHIND_NANOS);
	}

	private boolean tick(long budget) {
		if (light != null) return lit();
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
		long deadline = System.nanoTime() + budget;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		while (placed < where.length) {
			level.setBlock(pos.set(where[placed]).immutable(), what[placed], FLAGS);
			placed++;
			if (System.nanoTime() > deadline) return false;
		}
		// What's in the chests, on the signs and on the banners of a map that somebody built.
		drawn.more.forEach((key, tag) -> {
			BlockPos at = center.offset(Sketch.x(key), Sketch.y(key), Sketch.z(key));
			WorldJournal.restoreContainer(level, at, tag);
		});
		return lit();
	}

	/** Everywhere this put something, once it's done. */
	long[] blocks() {
		return where;
	}

	/** And what. */
	BlockState[] states() {
		return what;
	}

	/** How much is built, from 0 to 1. */
	float progress() {
		return where == null ? 0 : where.length == 0 ? 1 : Math.min(1f, (float) placed / where.length);
	}

	/** What it looks like, once it's drawn. */
	Sketch sketch() {
		return drawn == null ? null : drawn.map;
	}

	/** Where people can stand on this map, or null where a goal looks after that itself. */
	Ground ground() {
		return drawn == null || map.special() && map != ArenaMap.BED_ISLANDS ? null : new Ground(center, drawn.map);
	}

	/** Where each player starts: evenly around the map, on ground that was cleared for them. */
	List<Vec3> starts() {
		List<Vec3> starts = new ArrayList<>();
		for (int i = 0; i < players; i++) starts.add(Vec3.atBottomCenterOf(start(i)));
		return starts;
	}

	private BlockPos start(int i) {
		if (ownStarts != null) return ownStarts.get(i);
		if (map == ArenaMap.OWN) {
			int[] at = drawn.map.ownStarts[i % drawn.map.ownStarts.length];
			return center.offset(at[0], at[1], at[2]);
		}
		double angle = Math.TAU * i / players;
		return center.offset((int) Math.round(Math.cos(angle) * startRadius), 0, (int) Math.round(Math.sin(angle) * startRadius));
	}

	private static int chooseHeight(ServerLevel level, BlockPos near, int radius, int depth, int above) {
		int highest = level.getMinY();
		for (int dx = -radius; dx <= radius; dx += 8) {
			for (int dz = -radius; dz <= radius; dz += 8) {
				BlockPos column = near.offset(dx, 0, dz);
				level.getChunk(column);
				highest = Math.max(highest, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).getY());
			}
		}
		return Math.min(highest + 10 + depth, level.getMaxY() - above);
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
}
