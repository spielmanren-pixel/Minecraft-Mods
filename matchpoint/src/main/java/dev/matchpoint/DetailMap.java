package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Small things that could make the maps richer, each on a plot of its own with a number, so the owner can say about
 * every one whether it should go in. Nothing here is played on.
 */
final class DetailMap extends Site {
	/** From the middle to the furthest plot, so there is room for it. */
	static final int RADIUS = 78;
	private static final int WIDEST = 132, GAP = 3, AISLE = 7;

	/** Which map they're for, and what the ground is there. */
	enum For {
		COLOSSEUM("Colosseum", "sand", "sandstone"), NATURE("Any map", "grass_block", "dirt"), JUNGLE("Jungle", "moss_block", "dirt"), CANYON("Canyon", "red_sand", "red_sandstone"), TOWN("Town", "cobblestone", "stone");

		final String label, ground, under;

		For(String label, String ground, String under) {
			this.label = label;
			this.ground = ground;
			this.under = under;
		}
	}

	private record Thing(For where, String name, int wide, int deep, BiConsumer<DetailMap, Mason.Plot> build) {
	}

	/** One of them: where the middle of its front is, and how big it is. */
	record Spot(int number, String name, For where, int x, int z, int wide, int deep) {
	}

	private static final List<Thing> THINGS = List.of(
		new Thing(For.COLOSSEUM, "Fire bowls", 9, 5, DetailMap::bowls), new Thing(For.COLOSSEUM, "Banners", 11, 5, DetailMap::banners), new Thing(For.COLOSSEUM, "Statue", 9, 9, DetailMap::statue),
		new Thing(For.COLOSSEUM, "Broken column", 11, 9, DetailMap::column), new Thing(For.COLOSSEUM, "Training corner", 11, 7, DetailMap::training), new Thing(For.COLOSSEUM, "Beast gate", 13, 7, DetailMap::beasts),
		new Thing(For.COLOSSEUM, "Lion fountain", 11, 7, DetailMap::lion), new Thing(For.COLOSSEUM, "Sun floor", 13, 13, DetailMap::mosaic), new Thing(For.COLOSSEUM, "Fight circle", 13, 13, DetailMap::circle),
		new Thing(For.COLOSSEUM, "Sun sails", 17, 13, DetailMap::sails), new Thing(For.COLOSSEUM, "Chariot", 9, 11, DetailMap::chariot), new Thing(For.COLOSSEUM, "Pots", 7, 5, DetailMap::pots),
		new Thing(For.COLOSSEUM, "Bridge", 29, 9, DetailMap::bridge),
		new Thing(For.NATURE, "Bushes", 9, 7, DetailMap::bushes), new Thing(For.NATURE, "Mossy rock", 11, 9, DetailMap::boulder), new Thing(For.NATURE, "Fallen log", 11, 7, DetailMap::log),
		new Thing(For.NATURE, "Birches", 11, 11, DetailMap::birches), new Thing(For.NATURE, "Dead tree", 9, 9, DetailMap::dead), new Thing(For.NATURE, "Palms", 11, 11, DetailMap::palms),
		new Thing(For.NATURE, "Big mushrooms", 13, 11, DetailMap::mushrooms), new Thing(For.NATURE, "Pond", 13, 13, DetailMap::pond), new Thing(For.NATURE, "Flowers", 11, 11, DetailMap::meadow),
		new Thing(For.NATURE, "Stream", 17, 13, DetailMap::stream), new Thing(For.NATURE, "Waterfall", 17, 13, DetailMap::waterfall), new Thing(For.NATURE, "Campfire", 9, 9, DetailMap::campfire),
		new Thing(For.NATURE, "Old wall", 13, 7, DetailMap::ivy), new Thing(For.JUNGLE, "Tree arch", 15, 9, DetailMap::arch), new Thing(For.JUNGLE, "Rope bridge", 23, 9, DetailMap::ropes),
		new Thing(For.JUNGLE, "Stone head", 11, 11, DetailMap::head), new Thing(For.JUNGLE, "Camp", 11, 11, DetailMap::camp), new Thing(For.JUNGLE, "Old stairs", 11, 13, DetailMap::steps),
		new Thing(For.JUNGLE, "Bamboo", 9, 11, DetailMap::bamboo), new Thing(For.CANYON, "Cactus", 11, 9, DetailMap::cacti), new Thing(For.CANYON, "Mine", 17, 13, DetailMap::mine),
		new Thing(For.CANYON, "Covered wagon", 9, 13, DetailMap::wagon), new Thing(For.CANYON, "Old bones", 11, 15, DetailMap::bones), new Thing(For.CANYON, "Lift", 7, 11, DetailMap::lift),
		new Thing(For.CANYON, "Wind pump", 13, 13, DetailMap::windpump), new Thing(For.TOWN, "Well", 9, 9, DetailMap::well), new Thing(For.TOWN, "Market stall", 11, 7, DetailMap::stall),
		new Thing(For.TOWN, "Street lamps", 9, 5, DetailMap::lamps), new Thing(For.TOWN, "House front", 13, 7, DetailMap::window), new Thing(For.TOWN, "Cart", 11, 9, DetailMap::cart),
		new Thing(For.TOWN, "Washing line", 15, 7, DetailMap::laundry), new Thing(For.TOWN, "Bench", 11, 11, DetailMap::bench));

	/** All of them in rows, from the left to the right and away from where you arrive. */
	static List<Spot> spots() {
		List<List<Thing>> rows = new ArrayList<>();
		int used = WIDEST + 1;
		For last = null;
		for (Thing t : THINGS) {
			if (used + GAP + t.wide > WIDEST || t.where != last) {
				rows.add(new ArrayList<>());
				used = -GAP;
			}
			rows.getLast().add(t);
			used += GAP + t.wide;
			last = t.where;
		}
		int deep = rows.stream().mapToInt(row -> AISLE + row.stream().mapToInt(Thing::deep).max().orElse(0)).sum(), z = deep / 2, number = 0;
		List<Spot> all = new ArrayList<>();
		for (List<Thing> row : rows) {
			int x = -(row.stream().mapToInt(t -> t.wide + GAP).sum() - GAP) / 2;
			for (Thing t : row) {
				all.add(new Spot(++number, t.name, t.where, x + t.wide / 2, z, t.wide, t.deep));
				x += t.wide + GAP;
			}
			z -= AISLE + row.stream().mapToInt(Thing::deep).max().orElse(0);
		}
		return all;
	}

	/** In front of the first of every row, and then wherever there's room. */
	static int[][] starts(int players) {
		List<Spot> all = spots();
		List<int[]> at = new ArrayList<>();
		int row = Integer.MIN_VALUE;
		for (Spot spot : all) if (spot.z != row) {
			row = spot.z;
			at.add(new int[] {0, row + 3});
		}
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) starts[i] = at.get(i % at.size());
		return starts;
	}

	DetailMap(Sketch s) {
		super(s);
	}

	@Override
	void draw() {
		s.bottom = -4;
		List<Spot> all = spots();
		int x0 = 0, x1 = 0, z0 = 0, z1 = 0;
		for (Spot spot : all) {
			x0 = Math.min(x0, spot.x - spot.wide / 2 - AISLE);
			x1 = Math.max(x1, spot.x + spot.wide / 2 + AISLE);
			z0 = Math.min(z0, spot.z - spot.deep - AISLE);
			z1 = Math.max(z1, spot.z + AISLE);
		}
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			s.set(x, -1, z, "smooth_stone");
			s.set(x, -2, z, "stone");
			s.floor(x, z, 0);
		}
		for (int i = 0; i < all.size(); i++) {
			Spot spot = all.get(i);
			Mason.Plot p = new Mason.Plot(s, spot.x, 0, spot.z, 0);
			int half = spot.wide / 2;
			for (int u = -half; u <= half; u++) for (int v = 0; v < spot.deep; v++) {
				p.set(u, -1, v, spot.where.ground);
				for (int h = -4; h < -1; h++) p.set(u, h, v, spot.where.under);
			}
			THINGS.get(i).build.accept(this, p);
		}
	}

	// For the Colosseum: white quartz, mud bricks, red cloth and gold

	private static final String WHITE = "smooth_quartz", PILLAR = "quartz_pillar", BRICK = "mud_bricks", RED = "red_wool", GOLD = "gold_block", RIM = "smooth_quartz_slab", STEP = "smooth_quartz_stairs";

	private static String step(String kind, String facing, boolean top) {
		return kind + "[facing=" + facing + (top ? ",half=top]" : "]");
	}

	/** The four sides of a block: how far, and where a stair has to look so that it leans against it. */
	private static final String[] BACK = {"west", "east", "south", "north"};
	private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private void bowls(Mason.Plot p) {
		for (int u : new int[] {-2, 2}) {
			p.set(u, 0, 2, WHITE);
			for (int i = 0; i < 4; i++) p.set(u + AROUND[i][0], 0, 2 + AROUND[i][1], step(STEP, BACK[i], false));
			p.set(u, 1, 2, PILLAR);
			p.set(u, 2, 2, GOLD);
			for (int i = 0; i < 4; i++) p.set(u + AROUND[i][0], 2, 2 + AROUND[i][1], step(STEP, BACK[i], true));
			p.set(u, 3, 2, "campfire[lit=true]");
			for (int i = 0; i < 4; i++) p.set(u + AROUND[i][0], 3, 2 + AROUND[i][1], RIM);
		}
	}

	private void banners(Mason.Plot p) {
		for (int u : new int[] {-3, 3}) {
			p.set(u, 0, 3, WHITE);
			for (int h = 1; h < 9; h++) p.set(u, h, 3, "spruce_fence");
			p.set(u, 9, 3, GOLD);
			for (int k = -2; k <= 2; k++) p.set(u + k, 8, 2, "stripped_spruce_log[axis=x]");
			for (int k = -1; k <= 1; k++) for (int h = k == 0 ? 2 : 3; h < 8; h++) p.set(u + k, h, 2, h == 7 || k == 0 && h == 5 ? "yellow_wool" : RED);
		}
	}

	/** A fighter of marble with a golden shield, on a foot with steps. */
	private void statue(Mason.Plot p) {
		int v = 4;
		for (int u = -3; u <= 3; u++) for (int w = -3; w <= 3; w++) if (Math.abs(u) + Math.abs(w) < 6) p.set(u, 0, v + w, WHITE);
		p.box(-2, 1, v - 2, 2, 2, v + 2, BRICK);
		for (int u : new int[] {-2, 2}) for (int w : new int[] {-2, 2}) p.box(u, 1, v + w, u, 2, v + w, PILLAR);
		for (int k = -3; k <= 3; k++) {
			p.set(k, 3, v - 3, step(STEP, "north", true));
			p.set(k, 3, v + 3, step(STEP, "south", true));
			p.set(-3, 3, v + k, step(STEP, "east", true));
			p.set(3, 3, v + k, step(STEP, "west", true));
		}
		p.box(-2, 3, v - 2, 2, 3, v + 2, WHITE);
		// One foot in front of the other.
		p.box(-1, 4, v - 1, -1, 4, v - 1, GOLD);
		p.box(1, 4, v, 1, 4, v, GOLD);
		p.box(-1, 5, v - 1, -1, 6, v - 1, WHITE);
		p.box(1, 5, v, 1, 6, v, WHITE);
		p.box(-1, 7, v - 1, 1, 7, v, RED);
		p.box(-1, 8, v, 1, 10, v, WHITE);
		p.set(0, 10, v - 1, "quartz_slab[type=top]");
		p.box(-1, 11, v, 1, 11, v, WHITE);
		p.set(0, 12, v, WHITE);
		p.set(0, 13, v, GOLD);
		p.set(0, 14, v, "red_carpet");
		p.set(0, 13, v + 1, RED);
		p.set(0, 12, v + 1, RED);
		// The shield on one arm, and a sword held up in the other.
		p.box(-2, 9, v, -2, 11, v, WHITE);
		for (int u = -3; u <= -1; u++) for (int h = 8; h <= 10; h++) p.set(u, h, v - 1, u == -2 && h == 9 ? GOLD : Math.abs(u + 2) + Math.abs(h - 9) == 2 ? "cut_red_sandstone" : "red_terracotta");
		p.box(2, 10, v, 2, 12, v, WHITE);
		p.set(2, 13, v, GOLD);
		p.box(2, 14, v, 2, 16, v, "iron_bars");
	}

	/** One still stands, and the other lies where it fell. */
	private void column(Mason.Plot p) {
		for (int u = -4; u <= -2; u++) for (int v = 5; v <= 7; v++) {
			p.set(u, 0, v, WHITE);
			if (u == -3 || v == 6) for (int h = 1; h < 5 + (u + v) % 3; h++) p.set(u, h, v, PILLAR);
		}
		for (int u = 0; u <= 4; u++) {
			if (u == 2) continue;
			int v = u < 2 ? 3 : 4;
			for (int w = -1; w <= 1; w++) for (int h = 0; h < 3; h++) if (w == 0 || h == 1) p.set(u, h, v + w, PILLAR + "[axis=x]");
		}
		p.set(2, 0, 3, "quartz_slab");
		p.set(2, 0, 5, "quartz_stairs[facing=west]");
		p.set(-1, 0, 2, "quartz_slab");
		p.set(-3, 0, 2, "quartz_stairs[facing=north]");
		p.box(3, 0, 1, 4, 0, 1, WHITE);
		p.set(4, 1, 1, "quartz_slab");
	}

	private void training(Mason.Plot p) {
		// A rack with shields and what's needed for a fight.
		p.box(-4, 0, 5, -4, 2, 5, "stripped_spruce_log");
		p.box(0, 0, 5, 0, 2, 5, "stripped_spruce_log");
		p.box(-3, 2, 5, -1, 2, 5, "stripped_spruce_log[axis=x]");
		p.box(-3, 0, 5, -1, 0, 5, "spruce_slab[type=top]");
		p.set(-3, 1, 4, "red_wall_banner[facing=south]");
		p.set(-1, 1, 4, "red_wall_banner[facing=south]");
		p.set(-2, 1, 5, "grindstone[face=floor,facing=south]");
		p.set(-4, 0, 3, "barrel[facing=up]");
		p.set(-5, 0, 4, "barrel[facing=south]");
		p.set(-5, 1, 4, "barrel[facing=up]");
		for (int u : new int[] {2, 4}) {
			int v = u == 2 ? 2 : 4;
			p.set(u, 0, v, "spruce_fence");
			p.set(u, 1, v, "hay_block");
			p.set(u, 2, v, "carved_pumpkin[facing=south]");
			p.set(u - 1, 1, v, "spruce_fence_gate[facing=south]");
			p.set(u + 1, 1, v, "spruce_fence_gate[facing=south]");
		}
		p.set(4, 0, 1, "hay_block[axis=x]");
	}

	/** Where the animals come from: a wall, a gate of iron that hangs on chains, and darkness behind it. */
	private void beasts(Mason.Plot p) {
		for (int u = -6; u <= 6; u++) for (int v = 2; v <= 5; v++) for (int h = 0; h < 7; h++) {
			boolean hole = Math.abs(u) <= 2 && h < (Math.abs(u) == 2 ? 4 : 5), frame = Math.abs(u) == 3 && h < 6 || h == 5 && Math.abs(u) <= 3;
			if (hole) {
				if (v == 5) p.set(u, h, v, "black_concrete");
				continue;
			}
			p.set(u, h, v, h == 0 || h == 6 ? WHITE : frame && v == 2 ? WHITE : Math.abs(u) == 6 ? PILLAR : BRICK);
		}
		for (int u = -2; u <= 2; u++) for (int h = 2; h < 5; h++) if (Math.abs(u) < 2 || h < 4) p.set(u, h, 3, "iron_bars");
		for (int u : new int[] {-2, 2}) p.set(u, 4, 2, step(STEP, u < 0 ? "west" : "east", true));
		for (int u : new int[] {-1, 1}) p.set(u, 1, 3, "iron_chain[axis=y]");
		p.set(0, 5, 2, GOLD);
		for (int u : new int[] {-4, 4}) {
			p.set(u, 3, 1, "red_wall_banner[facing=south]");
			p.set(u, 1, 1, "wall_torch[facing=south]");
		}
		for (int u = -6; u <= 6; u++) p.set(u, 7, 2, u % 2 == 0 ? WHITE : RIM);
		// Straw and bones on the floor in front of it.
		p.set(-1, 0, 1, "yellow_carpet");
		p.set(0, 0, 2, "yellow_carpet");
		p.set(1, 0, 2, "yellow_carpet");
		p.set(2, 0, 0, "bone_block[axis=x]");
	}

	/** Water runs out of a golden mouth into a basin. */
	private void lion(Mason.Plot p) {
		for (int u = -4; u <= 4; u++) for (int h = 0; h < 7; h++) {
			if (h > 5) continue;
			p.set(u, h, 5, h == 0 || h == 5 ? WHITE : Math.abs(u) == 4 ? PILLAR : BRICK);
		}
		for (int u = -4; u <= 4; u++) p.set(u, 5, 4, step(STEP, "north", true));
		// A mane, two dark eyes over a nose, and the mouth with the water.
		for (int u = -2; u <= 2; u++) for (int h = 1; h < 5; h++) p.set(u, h, 4, Math.abs(u) == 2 || h == 4 ? "cut_copper" : "raw_gold_block");
		p.set(-1, 3, 4, "black_concrete");
		p.set(1, 3, 4, "black_concrete");
		p.set(0, 3, 3, "raw_gold_block");
		p.set(0, 2, 3, "cut_copper_slab[type=top]");
		p.set(0, 1, 4, "water");
		p.set(0, 1, 3, "water[level=1]");
		for (int u = -3; u <= 3; u++) for (int v = 1; v <= 4; v++) {
			if (p.get(u, 0, v) != null && v == 4) continue;
			boolean wall = Math.abs(u) == 3 || v == 1;
			p.set(u, 0, v, wall ? Math.abs(u) == 3 && v == 1 ? WHITE : RIM + "[type=double]" : "water");
			p.set(u, -1, v, WHITE);
		}
	}

	/** A sun of stone in the floor. */
	private void mosaic(Mason.Plot p) {
		for (int u = -6; u <= 6; u++) for (int w = -6; w <= 6; w++) {
			double d = far(u, w), a = Math.atan2(w, u), ray = Math.abs(Math.IEEEremainder(a, Math.TAU / 8)) * 8 / Math.PI;
			if (d > 6.4) continue;
			p.set(u, -1, 6 + w, d > 5.5 ? BRICK : d > 4.7 ? WHITE : d < 1.3 ? GOLD : d < 4.7 - 2.7 * ray ? "red_terracotta" : d < 4.9 - 1.2 * ray ? "orange_terracotta" : "smooth_sandstone");
		}
	}

	/** A round place to fight in, one step lower than the rest. */
	private void circle(Mason.Plot p) {
		for (int u = -6; u <= 6; u++) for (int w = -6; w <= 6; w++) {
			double d = far(u, w);
			if (d > 6.4) continue;
			boolean way = Math.abs(u) <= 1 || Math.abs(w) <= 1;
			if (d > 5.4) p.set(u, -1, 6 + w, way ? "mud_brick_slab" : WHITE);
			else {
				p.clear(u, -1, 6 + w);
				p.set(u, -2, 6 + w, d > 4.4 ? BRICK : d < 1.2 ? "red_terracotta" : "sand");
				p.floor(u, 6 + w, -1);
			}
		}
		for (int u : new int[] {-4, 4}) for (int w : new int[] {-4, 4}) {
			p.set(u, 0, 6 + w, PILLAR);
			p.set(u, 1, 6 + w, RIM);
		}
	}

	/** Cloth on ropes over the seats, for some shade. */
	private void sails(Mason.Plot p) {
		for (int row = 0; row < 4; row++) for (int u = -8; u <= 8; u++) {
			for (int h = 0; h < row; h++) p.set(u, h, 6 + row * 2, WHITE);
			p.set(u, row, 6 + row * 2, step(STEP, "north", false));
			for (int h = 0; h <= row; h++) p.set(u, h, 7 + row * 2 > 12 ? 12 : 7 + row * 2, h == row ? WHITE : BRICK);
		}
		for (int u : new int[] {-8, 0, 8}) {
			p.box(u, 0, 12, u, 10, 12, "stripped_spruce_log");
			p.set(u, 11, 12, GOLD);
			p.box(u, 0, 2, u, 7, 2, "stripped_spruce_log");
			p.set(u, 8, 2, GOLD);
		}
		for (int u = -7; u <= 7; u++) {
			if (u == 0) continue;
			int in = Math.min(Math.abs(u), 8 - Math.abs(u));
			for (int v = 2; v <= 12; v++) {
				double t = (v - 2) / 10.0, sag = Math.sin(t * Math.PI) * 0.8 + Math.min(in, 3) * 0.28;
				int half = (int) Math.round((7 + t * 3 - sag) * 2);
				p.set(u, half / 2, v, half % 2 == 0 ? Math.floorMod(u + 8, 4) < 2 ? "smooth_red_sandstone_slab" : "smooth_quartz_slab" : Math.floorMod(u + 8, 4) < 2 ? "smooth_red_sandstone_slab[type=top]" : "smooth_quartz_slab[type=top]");
			}
		}
	}

	private void chariot(Mason.Plot p) {
		// Two wheels, a floor, and a shield in front.
		for (int u : new int[] {-2, 2}) for (int v = 4; v <= 8; v++) for (int h = 0; h < 5; h++) {
			double d = far(v - 6, h - 2);
			if (d < 2.5 && d > 1.6) p.set(u, h, v, "stripped_dark_oak_wood");
			else if (d < 0.6) p.set(u, h, v, GOLD);
			else if (d <= 1.6 && (v == 6 || h == 2)) p.set(u, h, v, "dark_oak_fence");
		}
		p.box(-1, 2, 4, 1, 2, 8, "stripped_dark_oak_wood");
		for (int u = -1; u <= 1; u++) {
			p.box(u, 3, 4, u, 4, 4, u == 0 ? GOLD : "red_terracotta");
			p.set(u, 5, 4, "red_nether_brick_slab");
		}
		for (int u : new int[] {-1, 1}) {
			p.set(u, 3, 5, "red_terracotta");
			p.set(u, 3, 6, "red_terracotta");
			p.set(u, 4, 5, "red_nether_brick_slab");
		}
		p.set(0, 1, 3, "dark_oak_fence");
		p.set(0, 2, 3, "dark_oak_fence");
		p.box(0, 1, 0, 0, 1, 2, "stripped_dark_oak_log[axis=z]");
		p.box(-1, 1, 0, 1, 1, 0, "stripped_dark_oak_log[axis=x]");
		p.set(0, 0, 0, "dark_oak_fence");
	}

	private void pots(Mason.Plot p) {
		p.set(-2, 0, 3, "decorated_pot");
		p.set(-1, 0, 2, "decorated_pot");
		p.set(-2, 0, 1, "flower_pot");
		p.set(1, 0, 3, "terracotta");
		p.set(1, 1, 3, "decorated_pot");
		p.set(2, 0, 2, "decorated_pot");
		p.set(0, 0, 3, "brown_carpet");
	}

	/** All the way across: a flat arch on two towers with stairs, and cloth over its rail. */
	private void bridge(Mason.Plot p) {
		int v0 = 2, v1 = 6;
		for (int side : new int[] {-1, 1}) {
			for (int k = 0; k < 5; k++) for (int v = v0 + 1; v < v1; v++) {
				int u = side * (14 - k);
				for (int h = 0; h < k; h++) p.set(u, h, v, BRICK);
				p.set(u, k, v, step("mud_brick_stairs", side < 0 ? "east" : "west", false));
			}
			for (int u = 7; u <= 9; u++) for (int v = v0; v <= v1; v++) for (int h = 0; h < 5; h++) {
				boolean corner = (u == 7 || u == 9) && (v == v0 || v == v1);
				p.set(side * u, h, v, h == 0 ? WHITE : corner ? PILLAR : BRICK);
			}
			for (int k = 0; k < 5; k++) for (int v : new int[] {v0, v1}) {
				for (int h = 0; h <= k; h++) p.set(side * (14 - k), h, v, h == k ? WHITE : BRICK);
				p.set(side * (14 - k), k + 1, v, RIM);
			}
		}
		for (int u = -9; u <= 9; u++) for (int v = v0; v <= v1; v++) {
			double rise = 1 - Math.pow(u / 6.8, 2);
			int under = Math.abs(u) > 6 ? 5 : (int) Math.round(1.2 + Math.sqrt(Math.max(0, rise)) * 3.3);
			for (int h = under; h < 6; h++) p.set(u, h, v, h == 5 ? v == v0 || v == v1 ? WHITE : BRICK : v == v0 || v == v1 ? h == under ? WHITE : BRICK : BRICK);
			if (v != v0 && v != v1) continue;
			p.set(u, 6, v, u % 3 == 0 ? WHITE : RIM);
			if (u % 3 == 0) p.set(u, 7, v, RIM);
		}
		// Cloth in the middle of both sides.
		for (int u = -2; u <= 2; u++) for (int v : new int[] {v0 - 1, v1 + 1}) for (int h = Math.abs(u) == 2 ? 4 : Math.abs(u) == 1 ? 3 : 2; h < 6; h++) p.set(u, h, v, h == 5 || u == 0 && h == 3 ? "yellow_wool" : RED);
		for (int u : new int[] {-8, 8}) for (int v : new int[] {v0, v1}) {
			p.set(u, 7, v, WHITE);
			p.set(u, 8, v, "campfire[lit=true]");
		}
	}

	// Nature, which fits on most maps

	private void bushes(Mason.Plot p) {
		bush(p.x - 2, 0, p.z - 4, 1.9, 1.7, "oak", "azalea", "flowering_azalea");
		bush(p.x + 2, 0, p.z - 3, 1.4, 1.2, "azalea", "flowering_azalea");
		drift(p.x + 1, p.z - 3, 3.4, 0.5, "short_grass", "fern", "pink_tulip");
	}

	private void boulder(Mason.Plot p) {
		boulder(p.x, 0, p.z - 4, 2, 2.6, Rocks.GRAY, "moss_block");
		drift(p.x, p.z - 4, 4, 0.5, "short_grass", "fern", "azure_bluet");
	}

	/** It has been here for a while: hollow, with moss on it and mushrooms on its side. */
	private void log(Mason.Plot p) {
		for (int u = -4; u <= 3; u++) for (int v = 2; v <= 4; v++) for (int h = 0; h < 3; h++) if (v != 3 || h != 1) p.set(u, h, v, "spruce_log[axis=x]");
		p.clear(-4, 2, 2);
		p.clear(-4, 2, 3);
		p.clear(3, 2, 4);
		for (int u : new int[] {-3, -2, 1, 2}) p.set(u, 3, u < 0 ? 3 : 2, "moss_carpet");
		p.set(-2, 3, 2, "moss_carpet");
		p.set(0, 3, 3, "red_mushroom");
		p.set(-1, 3, 4, "brown_mushroom");
		p.set(4, 0, 1, "spruce_wood");
		p.set(-1, 0, 1, "brown_mushroom");
		p.set(1, 0, 1, "fern");
		p.set(-3, 0, 5, "fern");
		p.set(2, 0, 5, "red_mushroom");
		drift(p.x, p.z - 3, 4.5, 0.4, "fern", "short_grass");
	}

	private void birches(Mason.Plot p) {
		trees.birch(p.x - 3, 0, p.z - 6, 9, 2.1, "birch");
		trees.birch(p.x + 2, 0, p.z - 7, 7.5, 1.9, "birch");
		trees.birch(p.x + 1, 0, p.z - 3, 6, 1.6, "birch");
		drift(p.x, p.z - 5, 5, 0.6, "short_grass", "lily_of_the_valley", "short_grass");
	}

	private void dead(Mason.Plot p) {
		trees.dead(p.x, 0, p.z - 4, 0.72, "pale_oak");
		p.set(-2, 0, 2, "pale_oak_slab");
		drift(p.x, p.z - 4, 4, 0.4, "short_dry_grass", "dead_bush");
	}

	private void palms(Mason.Plot p) {
		for (int u = -5; u <= 5; u++) for (int v = 0; v < 11; v++) p.set(u, -1, v, "sand");
		trees.palm(p.x - 2, 0, p.z - 5, 8.5, Math.PI, 1.6);
		trees.palm(p.x + 2, 0, p.z - 6, 6, 0.3, 1.4);
		p.set(0, 0, 3, "short_dry_grass");
		p.set(3, 0, 3, "short_dry_grass");
		p.set(-3, 0, 2, "sandstone_slab");
	}

	private void mushrooms(Mason.Plot p) {
		for (int u = -6; u <= 6; u++) for (int v = 0; v < 11; v++) if (far(u, (v - 5) * 1.2) < 5.6 + s.noise(u, v, 3, 304)) p.set(u, -1, v, "mycelium");
		mushroom(p, -2, 6, 6, 3, "red_mushroom_block");
		mushroom(p, 3, 4, 4, 2, "brown_mushroom_block");
		p.set(-4, 0, 2, "red_mushroom");
		p.set(0, 0, 3, "brown_mushroom");
		p.set(1, 0, 8, "red_mushroom");
	}

	private void mushroom(Mason.Plot p, int u, int v, int high, int wide, String cap) {
		p.box(u, 0, v, u, high, v, "mushroom_stem");
		for (int a = -wide; a <= wide; a++) for (int b = -wide; b <= wide; b++) {
			double d = far(a, b);
			if (d < wide + 0.4 && d > wide - 0.9) p.set(u + a, high, v + b, cap);
			if (d < wide - 0.2) p.set(u + a, high + 1, v + b, cap.startsWith("red") && (a + b * 3 & 3) == 2 && d > 0.5 && d < wide - 0.9 ? "mushroom_stem" : cap);
			if (d <= wide - 0.6 && d > wide - 1.5) p.set(u + a, high, v + b, "mushroom_stem");
		}
	}

	/** Still water with a soft edge, reeds on one side and leaves on top. */
	private void pond(Mason.Plot p) {
		for (int u = -6; u <= 6; u++) for (int v = 0; v < 13; v++) {
			double d = far(u / 1.15, v - 6) + s.noise(u, v, 3.5, 305) * 1.1;
			if (d < 4) {
				p.set(u, -1, v, "water");
				p.set(u, -2, v, d < 2.6 ? "water" : "gravel");
				p.set(u, -3, v, "gravel");
				p.floor(u, v, -1);
			} else if (d < 4.9) p.set(u, -1, v, s.noise(u, v, 2, 306) > 0 ? "gravel" : "coarse_dirt");
		}
		for (int[] l : new int[][] {{-1, 5}, {0, 4}, {-2, 7}, {2, 8}}) if ("water".equals(p.get(l[0], -1, l[1]))) p.set(l[0], 0, l[1], "lily_pad");
		rocks.stone(Forms.all(rocks.shard(p.x + 4.5, 0, p.z - 9, 1.6, 1.5, 1.3, 0.7), rocks.shard(p.x + 5.5, 0, p.z - 6.5, 1, 0.9, 1, 0.7)), p.x + 1, -2, p.z - 12, p.x + 8, 3, p.z - 4, -1, 2, Rocks.GRAY);
		for (int[] r : new int[][] {{-5, 8, 3}, {-5, 9, 2}, {-4, 10, 3}, {-3, 10, 2}}) for (int h = 0; h < r[2]; h++) p.set(r[0], h, r[1], "sugar_cane");
		drift(p.x, p.z - 6, 7, 0.45, "short_grass", "fern", "blue_orchid");
	}

	private void meadow(Mason.Plot p) {
		drift(p.x - 2, p.z - 6, 4, 1, "poppy", "poppy", "short_grass");
		drift(p.x + 3, p.z - 7, 3, 1, "oxeye_daisy", "short_grass", "oxeye_daisy");
		drift(p.x + 2, p.z - 3, 3.2, 1, "cornflower", "short_grass", "cornflower");
		drift(p.x, p.z - 5, 6, 0.5, "short_grass", "tall_grass[half=lower]", "short_grass");
	}

	/** A stream with stones to step over it. */
	private void stream(Mason.Plot p) {
		for (int v = 0; v < 13; v++) {
			double mid = Math.sin(v * 0.42) * 2.4;
			for (int u = -8; u <= 8; u++) {
				double d = Math.abs(u - mid) + s.noise(u, v, 3, 307) * 0.5;
				if (d < 2.1) {
					p.set(u, -1, v, "water");
					p.set(u, -2, v, "gravel");
					p.floor(u, v, -1);
				} else if (d < 3) p.set(u, -1, v, s.noise(u, v, 2, 308) > 0.1 ? "gravel" : "coarse_dirt");
			}
		}
		for (int u = -1; u <= 3; u += 2) {
			p.set(u, -1, 6 + (u & 2) / 2, "mossy_cobblestone");
			p.set(u, 0, 6 + (u & 2) / 2, "mossy_cobblestone_slab");
			p.floor(u, 6 + (u & 2) / 2, 0);
		}
		for (int[] r : new int[][] {{5, 3, 2}, {5, 4, 3}, {-5, 9, 2}, {-4, 10, 3}}) if (p.get(r[0], 0, r[1]) == null) for (int h = 0; h < r[2]; h++) p.set(r[0], h, r[1], "sugar_cane");
		drift(p.x, p.z - 6, 8, 0.5, "short_grass", "fern", "blue_orchid");
	}

	/** Water that falls over a rock into a pool. */
	private void waterfall(Mason.Plot p) {
		rocks.stone(Forms.all(rocks.shard(p.x - 3.5, 0, p.z - 10, 3.4, 6.5, 2.6, 0.75), rocks.shard(p.x + 3.5, 0, p.z - 10, 3.2, 5.5, 2.6, 0.75), rocks.shard(p.x, 0, p.z - 11, 3.4, 5.2, 2, 0.85)), p.x - 9, -3, p.z - 15, p.x + 9, 9, p.z - 5, -1, 7, Rocks.GRAY);
		rocks.overgrow(p.x, p.z - 10, 8, 2, 9, 0.6, "moss_block");
		for (int u = -4; u <= 4; u++) for (int v = 1; v < 9; v++) if (far(u, (v - 5.5) * 0.95) < 3.9) {
			for (int h = 0; h < 8; h++) p.clear(u, h, v);
			p.set(u, -1, v, "water");
			p.set(u, -2, v, far(u, v - 5) < 2.4 ? "water" : "gravel");
			p.set(u, -3, v, "gravel");
			p.floor(u, v, -1);
		}
		for (int u = -1; u <= 1; u++) {
			int top = 5;
			for (int h = top + 1; h < 9; h++) for (int v = 8; v < 13; v++) p.clear(u, h, v);
			for (int v = 9; v < 12; v++) {
				for (int h = 0; h < top; h++) p.set(u, h, v, "stone");
				p.set(u, top, v, "water");
			}
			p.set(u, top, 12, "stone");
			p.set(u, top, 8, "water[level=1]");
			for (int h = 0; h < top; h++) p.set(u, h, 8, "water[level=8]");
		}
		for (int[] r : new int[][] {{-5, 3}, {5, 4}, {4, 2}}) p.set(r[0], 0, r[1], "fern");
		drift(p.x, p.z - 3, 8, 0.4, "short_grass", "fern");
	}

	/** Logs to sit on around a fire. */
	private void campfire(Mason.Plot p) {
		for (int u = -2; u <= 2; u++) for (int w = -2; w <= 2; w++) if (far(u, w) < 2.4) p.set(u, -1, 4 + w, s.noise(u, w, 2, 309) > 0 ? "coarse_dirt" : "dirt_path");
		p.set(0, 0, 4, "campfire[lit=true]");
		p.box(-1, 0, 7, 1, 0, 7, "stripped_spruce_log[axis=x]");
		p.box(-3, 0, 3, -3, 0, 5, "stripped_spruce_log[axis=z]");
		p.set(3, 0, 5, "stripped_spruce_log");
		p.set(3, 0, 2, "stripped_spruce_log");
		drift(p.x, p.z - 4, 5, 0.3, "short_grass", "fern");
	}

	/** What a wall looks like after a hundred years. */
	private void ivy(Mason.Plot p) {
		for (int u = -5; u <= 5; u++) for (int h = 0; h < 6; h++) {
			double top = 5.4 - Math.max(0, u) * 0.55 + s.noise(u, 3, 2, 310);
			if (h > top) continue;
			double n = s.noise(u, h, 2.2, 311);
			p.set(u, h, 4, h == 0 || Math.abs(u) == 5 ? "stone_bricks" : n > 0.35 ? "mossy_stone_bricks" : n < -0.4 ? "cracked_stone_bricks" : "stone_bricks");
			if (h + 1 > top && u % 2 == 0) p.set(u, h + 1, 4, "stone_brick_slab");
		}
		p.set(4, 0, 3, "stone_bricks");
		p.set(3, 0, 2, "stone_brick_slab");
		p.set(5, 0, 2, "stone_brick_stairs[facing=west]");
		for (int[] l : new int[][] {{-4, 5, 4}, {-3, 5, 3}, {-2, 5, 4}, {-1, 4, 2}, {1, 4, 3}, {2, 3, 2}}) for (int k = 0; k < l[2]; k++) if (p.get(l[0], l[1] - k, 4) != null) p.set(l[0], l[1] - k, 3, Trees.leaves(k == l[2] - 1 ? "azalea" : "oak"));
		bush(p.x - 4, 0, p.z - 2, 1.2, 1.1, "azalea", "flowering_azalea");
	}

	// For the Jungle: mossy stone, jungle wood and gold

	private static final String OLD = "mossy_stone_bricks", STONE = "stone_bricks";

	private String old(int u, int h, int v) {
		return s.noise(u * 3 + v, h * 2 + v, 2.2, 312) > 0 ? OLD : STONE;
	}

	/** Two living trunks that grew together over the way. */
	private void arch(Mason.Plot p) {
		double x = p.x, z = p.z - 4;
		trees.wood(new double[][] {{x - 5, -1, z, 1.3}, {x - 4.6, 3, z, 1}, {x - 2.6, 6, z, 0.8}, {x, 7, z, 0.6}}, "jungle_wood");
		trees.wood(new double[][] {{x + 5, -1, z, 1.2}, {x + 4.7, 3, z, 0.95}, {x + 2.8, 5.8, z, 0.75}, {x, 7, z, 0.6}}, "jungle_wood");
		trees.roots(x - 5, 0, z, 1.2, 2.2, 4, "jungle_wood");
		trees.roots(x + 5, 0, z, 1.1, 2.2, 4, "jungle_wood");
		sculpt.make(Forms.rough(Forms.egg(x, 7.6, z, 4.6, 1.3, 1.9), s, 0.5, 2, 313), x - 6, 5.6, z - 3, x + 6, 10, z + 3, (px, py, pz, up, in) -> Trees.leaves(py > 7.6 ? "azalea" : "jungle"), false, false);
		for (int[] l : new int[][] {{-3, 3}, {-1, 2}, {1, 3}, {3, 2}}) for (int k = 0; k < l[1]; k++) if (p.get(l[0], 6 - k, 5) == null) p.set(l[0], 6 - k, 5, "jungle_leaves[persistent=true]");
	}

	/** Planks on ropes between two posts, and it hangs a little in the middle. */
	private void ropes(Mason.Plot p) {
		for (int side : new int[] {-1, 1}) for (int u = 8; u <= 10; u++) for (int v = 2; v <= 6; v++) for (int h = 0; h < 5; h++) p.set(side * u, h, v, old(side * u, h, v));
		for (int side : new int[] {-1, 1}) {
			for (int v : new int[] {2, 6}) {
				p.box(side * 8, 5, v, side * 8, 6, v, "jungle_log");
				p.set(side * 8, 7, v, "jungle_slab");
			}
			for (int h = 0; h < 5; h++) p.set(side * 11, h, 4, "ladder[facing=" + (side < 0 ? "west" : "east") + "]");
		}
		for (int u = -7; u <= 7; u++) {
			int half = (int) Math.round((4.9 - 1.5 * (1 - u * u / 49.0)) * 2), h = half / 2;
			for (int v = 3; v <= 5; v++) p.set(u, h, v, half % 2 == 0 ? "jungle_slab" : "jungle_slab[type=top]");
			for (int v : new int[] {2, 6}) p.set(u, half % 2 == 0 ? h : h + 1, v, "jungle_fence");
		}
	}

	/** An old face that sank into the ground. */
	private void head(Mason.Plot p) {
		for (int u = -3; u <= 3; u++) for (int v = 3; v <= 8; v++) for (int h = 0; h < 9; h++) {
			if (Math.abs(u) == 3 && (v == 3 || v == 8 || h == 8) || h == 8 && (v == 3 || v == 8)) continue;
			p.set(u, h, v, old(u, h, v));
		}
		// Brow, eyes, nose, mouth and ears.
		for (int u = -3; u <= 3; u++) p.set(u, 6, 2, u == 0 ? OLD : "stone_brick_stairs[facing=north,half=top]");
		for (int u : new int[] {-1, 1}) {
			p.set(u * 2, 5, 3, "gold_block");
			p.clear(u, 5, 3);
			p.set(u, 5, 4, "black_concrete");
		}
		p.set(-2, 5, 3, "black_concrete");
		p.set(2, 5, 3, "black_concrete");
		p.set(-1, 5, 3, "gold_block");
		p.set(1, 5, 3, "gold_block");
		for (int h = 3; h < 6; h++) p.set(0, h, 2, h == 3 ? "stone_brick_stairs[facing=north,half=bottom]" : OLD);
		p.set(0, 3, 1, "stone_brick_slab[type=top]");
		for (int u = -2; u <= 2; u++) {
			p.set(u, 1, 3, "black_concrete");
			p.set(u, 2, 2, "stone_brick_slab");
			p.set(u, 0, 2, "stone_brick_slab[type=top]");
		}
		for (int side : new int[] {-1, 1}) for (int h = 2; h < 6; h++) p.set(side * 4, h, 5, h == 2 ? "gold_block" : OLD);
		rocks.overgrow(p.x, p.z - 5, 5, 6, 10, 0.5, "moss_block");
		for (int[] l : new int[][] {{-3, 4}, {3, 7}, {3, 5}}) for (int k = 0; k < 3; k++) p.add(l[0] < 0 ? -4 : 4, 7 - k, l[1], "jungle_leaves[persistent=true]");
		p.set(-4, 0, 2, "fern");
		p.set(4, 0, 3, "large_fern[half=lower]");
		p.set(4, 1, 3, "large_fern[half=upper]");
	}

	private void camp(Mason.Plot p) {
		// A tent that's open to the front.
		for (int v = 4; v <= 8; v++) for (int k = 0; k < 4; k++) for (int side : new int[] {-1, 1}) p.set(-2 + side * (3 - k), k, v, "white_wool");
		for (int v : new int[] {4, 8}) p.set(-2, 4, v, "jungle_slab");
		for (int v = 5; v < 8; v++) p.set(-2, 4, v, "jungle_slab");
		for (int k = 0; k < 3; k++) p.set(-2, k, 4, "jungle_fence");
		p.set(-3, 0, 6, "green_carpet");
		p.set(-3, 0, 7, "green_carpet");
		p.set(-2, 0, 7, "green_carpet");
		p.set(-1, 0, 7, "barrel[facing=up]");
		p.set(3, 0, 6, "cartography_table");
		p.set(4, 0, 6, "barrel[facing=south]");
		p.set(4, 1, 6, "lantern");
		p.set(3, 0, 2, "campfire[lit=true]");
		p.set(1, 0, 2, "stripped_jungle_log[axis=z]");
		p.set(3, 0, 4, "stripped_jungle_log[axis=x]");
		p.set(4, 0, 4, "stripped_jungle_log[axis=x]");
	}

	private void steps(Mason.Plot p) {
		for (int k = 0; k < 7; k++) for (int u = -3; u <= 3; u++) {
			int v = 2 + k;
			for (int h = 0; h < k; h++) p.set(u, h, v, old(u, h, v));
			if (Math.abs(u) == 3) {
				p.set(u, k, v, old(u, k, v));
				if (k % 3 == 0) p.set(u, k + 1, v, "mossy_stone_brick_slab");
			} else p.set(u, k, v, s.noise(u, k, 1.6, 314) > 0.45 ? "moss_block" : (s.noise(u * 2, k, 2, 315) > 0 ? "mossy_stone_brick_stairs" : "stone_brick_stairs") + "[facing=north]");
		}
		for (int u = -3; u <= 3; u++) for (int v = 9; v <= 11; v++) for (int h = 0; h < 7; h++) p.set(u, h, v, h == 6 && Math.abs(u) < 3 ? OLD : old(u, h, v));
		for (int u : new int[] {-3, 3}) {
			p.set(u, 7, 9, "gold_block");
			p.set(u, 7, 11, STONE);
			p.set(u, 8, 11, "mossy_stone_brick_slab");
		}
		for (int[] l : new int[][] {{-4, 6, 4}, {-4, 8, 6}, {4, 5, 3}, {4, 9, 6}, {4, 7, 5}}) for (int k = 0; k < 3; k++) if (l[2] - k >= 0 && p.get(l[0], l[2] - k, l[1]) == null) p.set(l[0], l[2] - k, l[1], "jungle_leaves[persistent=true]");
		p.set(-2, 0, 1, "fern");
		p.set(3, 0, 1, "fern");
	}

	private void bamboo(Mason.Plot p) {
		for (int[] b : new int[][] {{-3, 5, 7}, {-2, 7, 9}, {-1, 5, 8}, {0, 6, 10}, {1, 4, 6}, {2, 6, 9}, {3, 7, 7}, {-2, 3, 5}, {1, 7, 8}}) for (int h = 0; h < b[2]; h++) p.set(b[0], h, b[1], "bamboo[age=1,leaves=" + (h >= b[2] - 2 ? "large" : h == b[2] - 3 ? "small" : "none") + "]");
		for (int u = -3; u <= 3; u++) for (int v = 3; v < 8; v++) if (s.noise(u, v, 2, 316) > 0) p.set(u, -1, v, "podzol");
		p.set(-1, 0, 2, "mossy_cobblestone_wall");
		p.set(-1, 1, 2, "lantern");
		drift(p.x, p.z - 5, 5, 0.3, "fern", "short_grass");
	}

	// For the Canyon: red sand, dark oak and turquoise wood

	private void cacti(Mason.Plot p) {
		cactus(p, -2, 5, 6, 3, 2);
		cactus(p, 3, 3, 4, -1, 1);
		p.set(0, 0, 2, "short_dry_grass");
		p.set(-3, 0, 2, "dead_bush");
		p.set(2, 0, 7, "short_dry_grass");
		p.set(4, 0, 6, "red_sandstone_slab");
	}

	/** One with arms, out of blocks that don't hurt. */
	private void cactus(Mason.Plot p, int u, int v, int high, int left, int right) {
		p.box(u, 0, v, u, high, v, "green_terracotta");
		p.set(u, high + 1, v, "pink_carpet");
		for (int side : new int[] {-1, 1}) {
			int from = side < 0 ? left : right;
			if (from < 0) continue;
			p.box(u + side, from, v, u + side * 2, from, v, "green_terracotta");
			p.box(u + side * 2, from + 1, v, u + side * 2, from + 2, v, "green_terracotta");
		}
	}

	private void mine(Mason.Plot p) {
		rocks.stone(Forms.all(rocks.shard(p.x - 5, 0, p.z - 8, 3, 7, 3.4, 0.8), rocks.shard(p.x + 5, 0, p.z - 8, 3, 6, 3.4, 0.8), rocks.shard(p.x, 0, p.z - 9, 5, 7.5, 2.6, 0.85)), p.x - 10, -2, p.z - 14, p.x + 10, 10, p.z - 2, -1, 8, Tones.of("red_terracotta", "terracotta", "orange_terracotta"));
		for (int u = -2; u <= 2; u++) for (int h = 0; h < 4; h++) for (int v = 2; v < 11; v++) {
			if (Math.abs(u) == 2 && h == 3) continue;
			p.clear(u, h, v);
			if (v == 10) p.set(u, h, v, "black_concrete");
		}
		for (int v : new int[] {4, 8}) {
			for (int u : new int[] {-2, 2}) p.box(u, 0, v, u, 3, v, "dark_oak_log");
			for (int u = -3; u <= 3; u++) p.set(u, 4, v, "dark_oak_log[axis=x]");
		}
		for (int v = 0; v < 10; v++) {
			p.set(0, -1, v, v % 2 == 0 ? "dark_oak_planks" : "coarse_dirt");
			p.set(0, 0, v, "rail[shape=north_south]");
		}
		p.set(1, 3, 4, "lantern[hanging=true]");
		p.set(-3, 0, 1, "barrel[facing=up]");
		p.set(-4, 0, 2, "barrel[facing=south]");
		p.set(4, 0, 2, "raw_copper_block");
		p.set(5, 0, 2, "raw_copper_block");
		p.set(4, 0, 1, "raw_copper_block");
		p.set(4, 1, 2, "raw_copper_block");
	}

	private void wagon(Mason.Plot p) {
		for (int u : new int[] {-2, 2}) for (int mid : new int[] {4, 9}) for (int v = -1; v <= 1; v++) for (int h = 0; h < 3; h++) p.set(u, h, mid + v, v == 0 && h == 1 ? "stripped_dark_oak_log[axis=x]" : Math.abs(v) + Math.abs(h - 1) == 1 ? "dark_oak_planks" : "dark_oak_trapdoor[facing=" + (u < 0 ? "east" : "west") + ",open=true,half=" + (h == 2 ? "bottom" : "top") + "]");
		p.box(-1, 1, 3, 1, 1, 10, "dark_oak_planks");
		for (int v = 3; v <= 10; v++) for (int u : new int[] {-1, 1}) p.set(u, 2, v, v == 3 || v == 10 ? "dark_oak_planks" : "warped_planks");
		for (int v = 4; v <= 10; v++) {
			for (int u : new int[] {-2, 2}) for (int h = 3; h < 5; h++) p.set(u, h, v, "white_wool");
			p.box(-1, 5, v, 1, 5, v, "white_wool");
			p.set(-1, 3, v, v % 3 == 1 ? "dark_oak_fence" : null);
			p.set(1, 3, v, v % 3 == 1 ? "dark_oak_fence" : null);
		}
		p.set(0, 2, 9, "barrel[facing=up]");
		p.set(0, 2, 3, "dark_oak_stairs[facing=north]");
		p.box(0, 1, 0, 0, 1, 2, "stripped_dark_oak_log[axis=z]");
		p.set(0, 0, 0, "dark_oak_fence");
	}

	/** Something big lies here under the sand. */
	private void bones(Mason.Plot p) {
		for (int i = 0; i < 5; i++) {
			int v = 4 + i * 2, high = new int[] {3, 4, 5, 4, 3}[i], wide = new int[] {2, 3, 3, 3, 2}[i];
			for (int side : new int[] {-1, 1}) {
				p.box(side * wide, 0, v, side * wide, high - 1, v, "bone_block");
				for (int u = 1; u < wide; u++) p.set(side * u, high, v, "bone_block[axis=x]");
			}
			p.set(0, high, v, "bone_block[axis=z]");
			p.set(0, high + 1, v, "smooth_quartz_slab");
			if (i < 4) p.set(0, Math.min(high, new int[] {4, 5, 4, 3}[i]), v + 1, "bone_block[axis=z]");
		}
		// The skull in front of it, with its horns.
		p.box(-1, 0, 0, 1, 0, 1, "bone_block[axis=z]");
		p.box(-2, 1, 1, 2, 2, 1, "bone_block[axis=z]");
		p.set(0, 1, 0, "smooth_quartz_slab");
		for (int side : new int[] {-1, 1}) {
			p.set(side, 2, 1, "black_concrete");
			p.set(side, 3, 1, "smooth_quartz_slab");
			p.set(side * 3, 2, 1, "bone_block[axis=x]");
			p.set(side * 4, 2, 1, "bone_block[axis=x]");
			p.set(side * 4, 3, 1, "bone_block");
		}
	}

	/** A crane with a platform on chains. */
	private void lift(Mason.Plot p) {
		p.box(0, 0, 7, 0, 8, 7, "dark_oak_log");
		for (int i = 0; i < 4; i++) p.set(AROUND[i][0], 0, 7 + AROUND[i][1], step("dark_oak_stairs", BACK[i], false));
		p.box(0, 9, 2, 0, 9, 8, "stripped_dark_oak_log[axis=z]");
		p.set(0, 8, 6, "dark_oak_stairs[facing=north,half=top]");
		p.set(0, 7, 6, "dark_oak_fence");
		p.set(0, 9, 9, "orange_terracotta");
		p.set(0, 8, 9, "orange_terracotta");
		for (int h = 5; h < 9; h++) p.set(0, h, 3, "iron_chain[axis=y]");
		for (int u = -1; u <= 1; u++) for (int v = 2; v <= 4; v++) p.set(u, 2, v, "warped_slab");
		for (int u : new int[] {-1, 1}) for (int v : new int[] {2, 4}) p.set(u, 3, v, "dark_oak_fence");
		for (int u : new int[] {-1, 1}) for (int v : new int[] {2, 4}) p.set(u, 4, v, "dark_oak_slab");
		p.set(0, 4, 3, "iron_chain[axis=y]");
		p.set(-1, 4, 3, "dark_oak_slab");
		p.set(1, 4, 3, "dark_oak_slab");
		p.set(0, 3, 3, "barrel[facing=up]");
	}

	private void windpump(Mason.Plot p) {
		int v = 6;
		for (int h = 0; h < 11; h++) {
			int out = h < 4 ? 2 : h < 9 ? 1 : 0;
			for (int a : new int[] {-out, out}) for (int b : new int[] {-out, out}) p.set(a, h, v + b, out == 0 ? "dark_oak_log" : "dark_oak_fence");
			if (h == 3 || h == 8) for (int a = -out; a <= out; a++) for (int b = -out; b <= out; b++) if (Math.max(Math.abs(a), Math.abs(b)) == out) p.set(a, h, v + b, "dark_oak_slab[type=top]");
			if (out > 0 && h != 3 && h != 8) p.set(0, h, v, "iron_chain[axis=y]");
		}
		p.set(0, 11, v, "dark_oak_log[axis=z]");
		p.set(0, 11, v - 1, "stripped_dark_oak_log[axis=z]");
		p.set(0, 11, v - 2, "gold_block");
		for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
			double d = far(a, b);
			if (d < 1 || d > 4.3) continue;
			if (a == 0 || b == 0 || Math.abs(a) == Math.abs(b)) p.set(a, 11 + b, v - 2, d > 2 ? "warped_planks" : "dark_oak_fence");
		}
		for (int k = 1; k < 4; k++) p.set(0, 11, v + k, k < 3 ? "dark_oak_fence" : "warped_planks");
		p.set(0, 12, v + 3, "warped_planks");
		p.set(0, 12, v + 4, "warped_planks");
		p.set(0, 11, v + 4, "warped_planks");
		for (int a = 3; a <= 5; a++) for (int b = 1; b <= 3; b++) p.set(a, 0, b, a == 4 && b == 2 ? "water" : "dark_oak_planks");
	}

	// For the Town: calcite, spruce beams, bricks and blue

	private void well(Mason.Plot p) {
		for (int u = -2; u <= 2; u++) for (int w = -2; w <= 2; w++) {
			int m = Math.max(Math.abs(u), Math.abs(w));
			if (m == 2 && Math.abs(u) == Math.abs(w)) continue;
			if (m == 2) p.set(u, 0, 4 + w, "stone_bricks");
			else {
				p.set(u, -1, 4 + w, "water");
				p.set(u, -2, 4 + w, "water");
			}
		}
		for (int u : new int[] {-2, 2}) {
			p.box(u, 1, 4, u, 3, 4, "stripped_spruce_log");
			for (int w : new int[] {-1, 1}) p.set(u, 1, 4 + w, "stone_brick_slab");
		}
		for (int u = -1; u <= 1; u++) for (int w : new int[] {-2, 2}) p.set(u, 1, 4 + w, "stone_brick_slab");
		p.box(-1, 3, 4, 1, 3, 4, "stripped_spruce_log[axis=x]");
		p.set(0, 2, 4, "iron_chain[axis=y]");
		p.set(0, 1, 4, "cauldron");
		for (int u = -3; u <= 3; u++) {
			for (int w : new int[] {-2, 2}) p.set(u, 4, 4 + w, "brick_stairs[facing=" + (w < 0 ? "north" : "south") + "]");
			for (int w : new int[] {-1, 1}) p.set(u, 5, 4 + w, "brick_stairs[facing=" + (w < 0 ? "north" : "south") + "]");
			p.set(u, 6, 4, "brick_slab");
			if (Math.abs(u) == 2) for (int w = -1; w <= 1; w++) p.set(u, w == 0 ? 5 : 4, 4 + w, "calcite");
			if (Math.abs(u) == 2) p.set(u, 4, 4, "calcite");
		}
	}

	private void stall(Mason.Plot p) {
		for (int u : new int[] {-3, 3}) for (int v : new int[] {1, 4}) p.box(u, 0, v, u, v == 1 ? 2 : 3, v, "spruce_fence");
		for (int u = -2; u <= 2; u++) {
			p.set(u, 0, 1, "barrel[facing=south]");
			p.set(u, 1, 1, "spruce_slab");
		}
		p.set(-2, 2, 1, "potted_poppy");
		p.set(-3, 0, 2, "spruce_planks");
		p.set(3, 0, 2, "spruce_planks");
		p.set(-3, 1, 2, "melon");
		p.set(3, 1, 2, "pumpkin");
		p.set(1, 2, 1, "cake");
		for (int u = -4; u <= 4; u++) {
			String cloth = Math.floorMod(u, 2) == 0 ? "blue_wool" : "white_wool";
			p.set(u, 3, 1, cloth);
			p.set(u, 3, 2, cloth);
			p.set(u, 4, 3, cloth);
			p.set(u, 4, 4, cloth);
			p.set(u, 2, 0, Math.floorMod(u, 2) == 0 ? "blue_wool" : "white_wool");
		}
		p.set(-1, 0, 4, "hay_block");
		p.set(0, 0, 4, "barrel[facing=up]");
	}

	private void lamps(Mason.Plot p) {
		p.set(-2, 0, 2, "stone_bricks");
		p.box(-2, 1, 2, -2, 4, 2, "spruce_fence");
		p.set(-2, 5, 2, "stripped_spruce_log");
		p.set(-1, 5, 2, "spruce_fence");
		p.set(-3, 5, 2, "spruce_fence");
		p.set(-1, 4, 2, "lantern[hanging=true]");
		p.set(-3, 4, 2, "lantern[hanging=true]");
		p.set(-2, 6, 2, "spruce_slab");
		p.set(2, 0, 2, "stone_bricks");
		p.box(2, 1, 2, 2, 3, 2, "spruce_fence");
		p.set(2, 4, 2, "glowstone");
		for (int i = 0; i < 4; i++) p.set(2 + AROUND[i][0], 5, 2 + AROUND[i][1], "spruce_trapdoor[open=false,half=bottom]");
		p.set(2, 5, 2, "spruce_slab");
	}

	/** A piece of a house: a window with shutters and flowers, and a sign over the door. */
	private void window(Mason.Plot p) {
		for (int u = -5; u <= 5; u++) for (int h = 0; h < 7; h++) p.set(u, h, 4, h == 0 ? "cobblestone" : Math.abs(u) == 5 || u == 0 ? "stripped_spruce_log" : h == 6 ? "stripped_spruce_log[axis=x]" : "calcite");
		for (int u : new int[] {-3, -2}) for (int h = 2; h < 4; h++) p.set(u, h, 4, "glass");
		for (int h = 2; h < 4; h++) {
			p.set(-4, h, 3, "warped_trapdoor[facing=south,open=true]");
			p.set(-1, h, 3, "warped_trapdoor[facing=south,open=true]");
		}
		for (int u : new int[] {-3, -2}) {
			p.set(u, 1, 3, "grass_block");
			p.set(u, 2, 3, u == -3 ? "red_tulip" : "white_tulip");
			p.set(u, 1, 2, "spruce_trapdoor[facing=south,open=true]");
			p.set(u, 4, 3, "brick_stairs[facing=north]");
		}
		p.set(-4, 1, 3, "spruce_trapdoor[facing=west,open=true]");
		p.set(-1, 1, 3, "spruce_trapdoor[facing=east,open=true]");
		for (int u : new int[] {2, 3}) for (int h = 0; h < 3; h++) p.set(u, h, 4, null);
		for (int u : new int[] {2, 3}) for (int h = 0; h < 3; h++) p.set(u, h, 5, "spruce_planks");
		p.set(2, 0, 3, "cobblestone_slab");
		p.set(3, 0, 3, "cobblestone_slab");
		for (int u = 1; u <= 4; u++) p.set(u, 3, 3, "spruce_slab[type=top]");
		p.set(4, 5, 3, "spruce_fence");
		p.set(4, 5, 2, "spruce_fence");
		p.set(4, 4, 2, "warped_trapdoor[facing=east,open=true]");
		p.set(4, 4, 1, "warped_trapdoor[facing=east,open=true]");
		p.set(4, 5, 1, "spruce_fence");
	}

	private void cart(Mason.Plot p) {
		for (int u : new int[] {-2, 2}) for (int v = -1; v <= 1; v++) for (int h = 0; h < 3; h++) if (v == 0 || h == 1) p.set(u, h, 4 + v, v == 0 && h == 1 ? "stripped_spruce_log[axis=x]" : "spruce_planks");
		p.box(-1, 1, 2, 1, 1, 6, "spruce_planks");
		for (int v = 2; v <= 6; v++) for (int u : new int[] {-1, 1}) p.set(u, 2, v, "spruce_trapdoor[open=true,half=bottom,facing=" + (u < 0 ? "east" : "west") + "]");
		p.set(0, 2, 6, "barrel[facing=up]");
		p.set(0, 2, 5, "hay_block[axis=x]");
		p.set(0, 2, 4, "hay_block[axis=x]");
		p.set(0, 3, 5, "hay_block[axis=x]");
		for (int u : new int[] {-1, 1}) p.box(u, 1, 0, u, 1, 1, "spruce_fence");
		p.set(4, 0, 6, "barrel[facing=up]");
		p.set(4, 0, 5, "barrel[facing=up]");
		p.set(4, 1, 6, "barrel[facing=up]");
		p.set(3, 0, 7, "barrel[facing=south]");
	}

	/** Two walls, a rope, and clothes that dry in the wind. */
	private void laundry(Mason.Plot p) {
		for (int side : new int[] {-1, 1}) for (int h = 0; h < 8; h++) for (int v = 1; v <= 5; v++) p.set(side * 6, h, v, h == 0 ? "cobblestone" : v == 1 || v == 5 ? "stripped_spruce_log" : h == 4 ? "stripped_spruce_log[axis=z]" : "calcite");
		for (int u = -5; u <= 5; u++) p.set(u, 6, 3, "iron_chain[axis=x]");
		String[] cloth = {null, "white", "white", null, "blue", null, "red", "red", null, "white", null};
		int[] long_ = {0, 2, 2, 0, 1, 0, 2, 2, 0, 2, 0};
		for (int i = 0; i < 11; i++) if (cloth[i] != null) for (int k = 0; k < long_[i]; k++) p.set(i - 5, 5 - k, 3, cloth[i] + "_wool");
	}

	private void bench(Mason.Plot p) {
		for (int u = -2; u <= 2; u++) for (int w = -2; w <= 2; w++) p.set(u, 0, 5 + w, Math.max(Math.abs(u), Math.abs(w)) == 2 ? "stone_brick_slab" : "grass_block");
		for (int u = -1; u <= 1; u++) for (int w = -1; w <= 1; w++) p.floor(u, 5 + w, 1);
		trees.oak(p.x, 1, p.z - 5, 0.52, "oak_wood", "oak", "oak", "azalea");
		p.set(-1, 1, 4, "red_tulip");
		p.set(1, 1, 5, "white_tulip");
		for (int u = -1; u <= 1; u++) p.set(u, 0, 1, "spruce_stairs[facing=north]");
		p.set(-2, 0, 1, "spruce_trapdoor[facing=west,open=true]");
		p.set(2, 0, 1, "spruce_trapdoor[facing=east,open=true]");
		p.set(4, 0, 2, "spruce_fence");
		p.set(4, 1, 2, "lantern");
	}
}
