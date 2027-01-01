package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A map on paper: which block goes where, by name, such as "spruce_stairs[facing=east]". Nothing in here knows the
 * game, so a map can be drawn and looked at without it. {@link MapBuilder} turns it into blocks.
 *
 * <p>0, 0, 0 is the first open air in the middle, so ground that's level with it has its top at -1. North is -z.
 */
final class Sketch {
	interface Cell {
		void at(int x, int z, double distance);
	}

	interface Height {
		double at(int x, int z, double distance);
	}

	interface Paint {
		String at(int x, int y, int z);
	}

	/** The lowest ground there is. Everything has at least this much under it. Some maps go deeper. */
	int bottom = -4;
	/** Nobody gets higher than this, and nobody sees why. */
	static final int CEILING = 40;

	final int radius;
	final int players;
	final double startRadius;
	final Random random;
	private final long seed;
	private final Map<Long, String> plan = new LinkedHashMap<>(1 << 16);
	/** The first open air above the ground, for every column. */
	private final int[][] floor;
	private final int reach;
	/** Circles something already stands in: x, z and how wide. */
	private final List<double[]> taken = new ArrayList<>();
	/** Where players start, when that isn't simply a circle. */
	int[][] ownStarts;
	/** How high the place is that everyone fights over, when that isn't simply the ground in the middle. */
	Integer heart;
	/** How high the bare ground is, before anything is built on it. */
	java.util.function.IntBinaryOperator lay = (x, z) -> 0;
	/** What a planned map is made of, piece by piece. */
	List<Plan.Piece> pieces = List.of();

	Sketch(int radius, int players, double startRadius, long seed) {
		this.radius = radius;
		this.players = players;
		this.startRadius = startRadius;
		this.seed = seed;
		this.random = new Random(seed);
		this.reach = radius + 14;
		this.floor = new int[reach * 2 + 1][reach * 2 + 1];
	}

	// Directions

	/** The side of a block that points this way. */
	static String facing(double dx, double dz) {
		return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? "east" : "west" : dz > 0 ? "south" : "north";
	}

	/** The turn that makes a thing's south side look at the middle of the map. */
	static int lookIn(int x, int z) {
		return switch (facing(-x, -z)) {
			case "south" -> 0;
			case "west" -> 1;
			case "north" -> 2;
			default -> 3;
		};
	}

	/** How far this is from a line between two spots. */
	static double fromLine(double x, double z, double x0, double z0, double x1, double z1) {
		double dx = x1 - x0, dz = z1 - z0, length = dx * dx + dz * dz;
		double t = length == 0 ? 0 : clamp(((x - x0) * dx + (z - z0) * dz) / length, 0, 1);
		return Math.hypot(x - x0 - dx * t, z - z0 - dz * t);
	}

	/** How far this is along a circle from the nearest of so many evenly spaced spots, in blocks. */
	static double beside(int x, int z, int spots, double turn) {
		double a = (Math.atan2(z, x) + Math.TAU - turn) / Math.TAU * spots;
		double off = Math.abs(a - Math.round(a));
		return off / spots * Math.TAU * Math.hypot(x, z);
	}

	// Blocks

	static long key(int x, int y, int z) {
		return (long) (x + 512) << 40 | (long) (z + 512) << 20 | y + 512;
	}

	void set(int x, int y, int z, String block) {
		plan.put(key(x, y, z), block);
	}

	/** Only where nothing is yet. */
	void add(int x, int y, int z, String block) {
		plan.putIfAbsent(key(x, y, z), block);
	}

	void clear(int x, int y, int z) {
		plan.remove(key(x, y, z));
	}

	String get(int x, int y, int z) {
		return plan.get(key(x, y, z));
	}

	boolean empty(int x, int y, int z) {
		return !plan.containsKey(key(x, y, z));
	}

	interface Each {
		void at(int x, int y, int z, String block);
	}

	void each(Each what) {
		plan.forEach((k, block) -> what.at(x(k), y(k), z(k), block));
	}

	/** Takes away everything above the ground in a column. */
	void open(int x, int z, int from) {
		for (int y = from; y < CEILING; y++) clear(x, y, z);
	}

	static String name(String block) {
		int bracket = block.indexOf('[');
		return bracket < 0 ? block : block.substring(0, bracket);
	}

	private static final List<String> THIN = List.of("_stairs", "_slab", "_fence", "_wall", "_pane", "_bars", "lantern", "_carpet", "_petals", "ladder", "vine", "grass", "fern", "_bush", "bush", "flower", "_sapling", "torch", "chain", "candle", "_button", "_trapdoor", "_door", "light", "water",
		"lava", "_leaves", "_banner", "bamboo", "_mushroom", "tulip", "poppy", "dandelion", "cornflower", "daisy", "allium", "bluet", "orchid", "_fungus", "_roots", "lily", "snow", "cobweb", "_rod", "amethyst_cluster", "_bud", "pointed_dripstone", "_gate", "bell", "campfire", "azalea", "dripleaf", "_sign", "_head", "litter", "flowerbed", "wildflowers", "sugar_cane", "seagrass", "kelp", "barrier", "scaffolding", "rail", "_pot", "coral_fan", "anvil", "cauldron", "lectern", "grindstone", "stonecutter", "brewing_stand", "hopper", "chest", "conduit", "end_rod", "lightning_rod", "decorated_pot", "_shelf", "_coral", "_egg", "_skull", "_statue", "lever", "_vein", "cake", "daylight_detector", "sea_pickle", "cactus", "farmland_", "_plant", "heavy_core", "fire", "spore_blossom", "sprouts", "wheat", "carrots", "potatoes", "beetroots", "cocoa", "composter", "_bed", "rose", "peony", "lilac", "eyeblossom");
	/** These sound thin, but aren't. */
	private static final java.util.Set<String> THICK = java.util.Set.of("sea_lantern", "jack_o_lantern", "shroomlight", "ochre_froglight", "verdant_froglight", "pearlescent_froglight");

	/** Whether this fills its whole block, so things can stand on it and lean against it. */
	/** What people walk right through. */
	private static final java.util.regex.Pattern AIRY = java.util.regex.Pattern.compile("light|(hanging|crimson|warped)_roots|(short_|tall_|sea|tall_sea)grass|.*(fern|bush|vines?|vines_plant|kelp|kelp_plant|torch|tulip|flower|petals|litter|flowers|sapling|orchid|daisy|bluet|allium|poppy|dandelion|lilac|peony|sugar_cane|_fungus|sprouts)");

	static boolean full(String block) {
		if (block == null) return false;
		String name = name(block);
		if (name.endsWith("_block") || name.equals("muddy_mangrove_roots") || name.equals("grass_block") || THICK.contains(name)) return true;
		if (name.startsWith("potted_")) return false;
		for (String thin : THIN) if (name.equals(thin) || name.endsWith(thin) && !name.equals("packed_ice")) return false;
		return true;
	}

	boolean solid(int x, int y, int z) {
		return full(get(x, y, z));
	}

	// Chance and noise

	@SafeVarargs
	final <T> T pick(T... from) {
		return from[random.nextInt(from.length)];
	}

	private double lattice(int x, int z, int layer) {
		long h = seed * 31 + x * 374761393L + z * 668265263L + layer * 2147483647L;
		h = (h ^ h >>> 13) * 1274126177L;
		h ^= h >>> 16;
		return (h & 0xFFFFFF) / (double) 0xFFFFFF * 2 - 1;
	}

	private static double ease(double t) {
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	/** Soft hills between -1 and 1. The scale is about how many blocks one is wide. */
	double noise(double x, double z, double scale, int layer) {
		x /= scale;
		z /= scale;
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		double fx = ease(x - ix), fz = ease(z - iz);
		double a = lattice(ix, iz, layer), b = lattice(ix + 1, iz, layer), c = lattice(ix, iz + 1, layer), d = lattice(ix + 1, iz + 1, layer);
		return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
	}

	/** The same with smaller hills on top of the big ones. */
	double rough(double x, double z, double scale, int layer) {
		return (noise(x, z, scale, layer) + noise(x, z, scale / 2, layer + 1) * 0.5 + noise(x, z, scale / 4, layer + 2) * 0.25) / 1.75;
	}

	private double lattice(int x, int y, int z, int layer) {
		long h = seed * 31 + x * 374761393L + z * 668265263L + y * 1103515245L + layer * 2147483647L;
		h = (h ^ h >>> 13) * 1274126177L;
		h ^= h >>> 16;
		return (h & 0xFFFFFF) / (double) 0xFFFFFF * 2 - 1;
	}

	/** Soft lumps between -1 and 1 in all three directions, for rocks and for patches on a wall. */
	double cloud(double x, double y, double z, double scale, int layer) {
		x /= scale;
		y /= scale;
		z /= scale;
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
		double fx = ease(x - ix), fy = ease(y - iy), fz = ease(z - iz), result = 0;
		for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int c = 0; c < 2; c++) {
			result += (a == 0 ? 1 - fx : fx) * (b == 0 ? 1 - fy : fy) * (c == 0 ? 1 - fz : fz) * lattice(ix + a, iy + b, iz + c, layer);
		}
		return result;
	}

	static double clamp(double v, double low, double high) {
		return Math.max(low, Math.min(high, v));
	}

	/** From 0 to 1 while v goes from a to b, without corners. */
	static double smooth(double v, double a, double b) {
		double t = clamp((v - a) / (b - a), 0, 1);
		return t * t * (3 - 2 * t);
	}

	// Where things are

	void disc(double size, Cell cell) {
		ring(-1, size, cell);
	}

	/** Every column with a distance from the middle in (from, to]. */
	void ring(double from, double to, Cell cell) {
		around(0, 0, from, to, cell);
	}

	void around(int cx, int cz, double from, double to, Cell cell) {
		int size = (int) Math.ceil(to);
		for (int x = -size; x <= size; x++) for (int z = -size; z <= size; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d > from && d <= to) cell.at(cx + x, cz + z, d);
		}
	}

	int[] polar(double angle, double distance) {
		return new int[] {(int) Math.round(Math.cos(angle) * distance), (int) Math.round(Math.sin(angle) * distance)};
	}

	int[] start(int i) {
		return ownStarts != null ? ownStarts[i] : polar(Math.TAU * i / players, startRadius);
	}

	double toStart(int x, int z) {
		double nearest = Double.MAX_VALUE;
		for (int i = 0; i < players; i++) {
			int[] s = start(i);
			nearest = Math.min(nearest, Math.hypot(x - s[0], z - s[1]));
		}
		return nearest;
	}

	int floor(int x, int z) {
		return Math.abs(x) > reach || Math.abs(z) > reach ? 0 : floor[x + reach][z + reach];
	}

	void floor(int x, int z, int y) {
		if (Math.abs(x) <= reach && Math.abs(z) <= reach) floor[x + reach][z + reach] = y;
	}

	int heart() {
		return heart != null ? heart : floor(0, 0);
	}

	boolean inside(int x, int z, double margin) {
		return Math.sqrt(x * x + z * z) <= radius - margin;
	}

	void take(double x, double z, double size) {
		taken.add(new double[] {x, z, size});
	}

	/** Strips of ground that have to stay open: x and z of both ends, and how wide. */
	private final List<double[]> lanes = new ArrayList<>();

	/** Nothing that's spread out ends up here: a path, or the view from where someone starts. */
	void lane(double x0, double z0, double x1, double z1, double half) {
		lanes.add(new double[] {x0, z0, x1, z1, half});
	}

	double toLane(double x, double z) {
		double nearest = Double.MAX_VALUE;
		for (double[] l : lanes) nearest = Math.min(nearest, fromLine(x, z, l[0], l[1], l[2], l[3]) - l[4]);
		return nearest;
	}

	/** Nothing stands here, and nobody starts here. */
	boolean free(double x, double z, double size) {
		if (!lanes.isEmpty() && toLane(x, z) < size) return false;
		for (double[] t : taken) if (Math.hypot(x - t[0], z - t[1]) < t[2] + size) return false;
		return toStart((int) x, (int) z) > size + 2.5;
	}

	// Ground

	/** Rolling ground: how high it is everywhere, what's on top, and what's under it. */
	void ground(double size, Height height, Paint top, Paint under) {
		disc(size, (x, z, d) -> {
			int h = (int) Math.round(height.at(x, z, d));
			for (int y = Math.min(bottom, h - 2); y < h - 1; y++) set(x, y, z, under.at(x, y, z));
			set(x, h - 1, z, top.at(x, h - 1, z));
			floor(x, z, h);
		});
	}

	// Shapes

	void box(int x0, int y0, int z0, int x1, int y1, int z1, Paint paint) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
			String block = paint.at(x, y, z);
			if (block != null) set(x, y, z, block);
		}
	}

	void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		box(x0, y0, z0, x1, y1, z1, (x, y, z) -> block);
	}

	void column(int x, int from, int to, int z, String block) {
		for (int y = from; y <= to; y++) set(x, y, z, block);
	}

	/** An egg of blocks with a rough skin. */
	void blob(double cx, double cy, double cz, double rx, double ry, double rz, double rough, Paint paint, boolean over) {
		for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++) for (int z = (int) Math.floor(cz - rz - 1); z <= cz + rz + 1; z++) {
			double d = Math.pow((x - cx) / rx, 2) + Math.pow((y - cy) / ry, 2) + Math.pow((z - cz) / rz, 2);
			if (d > 1 + (random.nextDouble() - 0.6) * rough) continue;
			String block = paint.at(x, y, z);
			if (block == null) continue;
			if (over) set(x, y, z, block);
			else add(x, y, z, block);
		}
	}

	/** A line of blocks through the air, as thick as this. */
	void line(double x0, double y0, double z0, double x1, double y1, double z1, double thick, String block) {
		int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))) * 2) + 1;
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps, x = x0 + (x1 - x0) * t, y = y0 + (y1 - y0) * t, z = z0 + (z1 - z0) * t;
			if (thick < 0.8) set((int) Math.round(x), (int) Math.round(y), (int) Math.round(z), block);
			else blob(x, y, z, thick, thick, thick, 0, (a, b, c) -> block, true);
		}
	}

	// Things that turn up on more than one map

	/** A light nobody can see or bump into. */
	void light(int x, int y, int z, int level) {
		add(x, y, z, "light[level=" + level + "]");
	}

	/** Invisible light everywhere it would be dark, high enough not to notice. */
	void glow(int every, int up, int level) {
		for (int x = -radius; x <= radius; x += every) for (int z = -radius; z <= radius; z += every) if (inside(x, z, 2)) light(x, floor(x, z) + up, z, level);
	}

	/** Two halves of a plant that's taller than one block. */
	void tall(int x, int y, int z, String plant) {
		if (!empty(x, y, z) || !empty(x, y + 1, z)) return;
		set(x, y, z, plant + "[half=lower]");
		set(x, y + 1, z, plant + "[half=upper]");
	}

	// The edge

	/** Nobody gets out, and nobody sees why. */
	void fence(int from) {
		ring(radius + 1.5, radius + 3, (x, z, d) -> {
			for (int y = from; y < CEILING; y++) shut(x, y, z);
		});
	}

	/** Nobody gets through here: not along a river, and not through a bush. */
	void shut(int x, int y, int z) {
		String has = get(x, y, z);
		if (has == null || AIRY.matcher(name(has)).matches()) set(x, y, z, "barrier");
		else if (name(has).equals("water")) set(x, y, z, "barrier[waterlogged=true]");
	}

	/** Under the ground, in case someone digs. */
	void base() {
		disc(radius + 3, (x, z, d) -> set(x, bottom - 1, z, "barrier"));
	}

	// Finishing

	private static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
	private static final String[] SIDE_NAMES = {"north", "east", "south", "west"};

	/** Everything, with fences, walls and stairs joined up the way the game does it by itself when a person builds. */
	Map<Long, String> finish() {
		Map<Long, String> joined = new HashMap<>();
		for (Map.Entry<Long, String> entry : plan.entrySet()) {
			String block = entry.getValue(), name = name(block);
			boolean fence = name.endsWith("_fence"), pane = name.endsWith("_pane") || name.endsWith("_bars"), wall = name.endsWith("_wall"), stairs = name.endsWith("_stairs");
			if (!fence && !pane && !wall && !stairs) continue;
			int x = x(entry.getKey()), y = y(entry.getKey()), z = z(entry.getKey());
			if (stairs) {
				String shape = corner(x, y, z, block);
				if (!shape.equals("straight")) joined.put(entry.getKey(), with(block, "shape", shape));
				continue;
			}
			boolean[] sides = new boolean[4];
			for (int i = 0; i < 4; i++) {
				String next = get(x + SIDES[i][0], y, z + SIDES[i][1]);
				if (next == null) continue;
				String other = name(next);
				sides[i] = full(next) || (fence ? other.endsWith("_fence") && other.contains("nether") == name.contains("nether") : other.endsWith("_wall") || other.endsWith("_pane") || other.endsWith("_bars")) || other.endsWith("_gate");
			}
			String result = block;
			if (wall) {
				String above = get(x, y + 1, z);
				boolean covered = above != null && (full(above) || name(above).endsWith("_wall") || name(above).endsWith("_slab"));
				for (int i = 0; i < 4; i++) result = with(result, SIDE_NAMES[i], sides[i] ? covered && above != null && full(above) ? "tall" : "low" : "none");
				boolean straight = sides[0] && sides[2] && !sides[1] && !sides[3] || sides[1] && sides[3] && !sides[0] && !sides[2];
				result = with(result, "up", straight && above == null ? "false" : "true");
			} else for (int i = 0; i < 4; i++) if (sides[i]) result = with(result, SIDE_NAMES[i], "true");
			joined.put(entry.getKey(), result);
		}
		plan.putAll(joined);
		fillLeaves();
		return plan;
	}

	/**
	 * Leaves that nobody can see, deep inside a treetop, become something that isn't see-through. The game draws all six sides of every leaf block,
	 * also between two of them, and thick forests were by far the slowest thing on any map.
	 */
	private void fillLeaves() {
		Map<Long, String> wood = new HashMap<>();
		for (Map.Entry<Long, String> entry : plan.entrySet()) {
			String name = name(entry.getValue());
			if (!name.endsWith("_leaves")) continue;
			int x = x(entry.getKey()), y = y(entry.getKey()), z = z(entry.getKey());
			boolean hidden = hides(x, y + 1, z) && hides(x, y - 1, z);
			for (int i = 0; hidden && i < 4; i++) hidden = hides(x + SIDES[i][0], y, z + SIDES[i][1]);
			if (!hidden) continue;
			String kind = name.substring(0, name.length() - "_leaves".length());
			wood.put(entry.getKey(), kind.equals("cherry") ? "pink_terracotta" : kind.startsWith("pale") ? "light_gray_terracotta" : kind.equals("spruce") || kind.equals("dark_oak") ? "green_terracotta" : "green_concrete");
		}
		plan.putAll(wood);
	}

	private boolean hides(int x, int y, int z) {
		String block = get(x, y, z);
		return block != null && (name(block).endsWith("_leaves") || full(block)) && !name(block).equals("barrier") && !name(block).equals("light");
	}

	static String with(String block, String property, String value) {
		if (block.contains(property + "=")) return block;
		return block.endsWith("]") ? block.substring(0, block.length() - 1) + "," + property + "=" + value + "]" : block + "[" + property + "=" + value + "]";
	}

	static String value(String block, String property, String otherwise) {
		int at = block.indexOf(property + "=");
		if (at < 0) return otherwise;
		int end = at + property.length() + 1, stop = end;
		while (stop < block.length() && block.charAt(stop) != ',' && block.charAt(stop) != ']') stop++;
		return block.substring(end, stop);
	}

	private static int side(String facing) {
		for (int i = 0; i < 4; i++) if (SIDE_NAMES[i].equals(facing)) return i;
		return 0;
	}

	/** Which way stairs bend when they meet others. */
	private String corner(int x, int y, int z, String block) {
		int facing = side(value(block, "facing", "north"));
		String half = value(block, "half", "bottom");
		String front = stairsAt(x + SIDES[facing][0], y, z + SIDES[facing][1], half), back = stairsAt(x - SIDES[facing][0], y, z - SIDES[facing][1], half);
		if (front != null) {
			int other = side(value(front, "facing", "north"));
			if (other % 2 != facing % 2 && differs(x, y, z, block, (other + 2) % 4)) return other == (facing + 3) % 4 ? "outer_left" : "outer_right";
		}
		if (back != null) {
			int other = side(value(back, "facing", "north"));
			if (other % 2 != facing % 2 && differs(x, y, z, block, other)) return other == (facing + 3) % 4 ? "inner_left" : "inner_right";
		}
		return "straight";
	}

	private String stairsAt(int x, int y, int z, String half) {
		String block = get(x, y, z);
		return block != null && name(block).endsWith("_stairs") && value(block, "half", "bottom").equals(half) ? block : null;
	}

	private boolean differs(int x, int y, int z, String block, int towards) {
		String next = stairsAt(x + SIDES[towards][0], y, z + SIDES[towards][1], value(block, "half", "bottom"));
		return next == null || !value(next, "facing", "north").equals(value(block, "facing", "north"));
	}

	/** Everything on it so far. */
	Map<Long, String> all() {
		return plan;
	}

	static int x(long key) {
		return (int) (key >>> 40) - 512;
	}

	static int y(long key) {
		return (int) (key & 0xFFFFF) - 512;
	}

	static int z(long key) {
		return (int) (key >>> 20 & 0xFFFFF) - 512;
	}
}
