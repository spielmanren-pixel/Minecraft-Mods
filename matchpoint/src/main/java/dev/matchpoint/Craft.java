package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What makes a map look like somebody built it: ground with real slopes, rocks, trees with branches, houses with
 * frames and roofs, and walls that aren't all one block.
 */
abstract class Craft extends Drawn {
	Craft(Sketch s) {
		super(s);
	}

	// Mixtures

	/** One of these, in patches instead of dots. Name one more often to get more of it. */
	String mix(int x, int y, int z, String... kinds) {
		double patch = Sketch.smooth(s.cloud(x, y, z, 4.5, 71), -0.75, 0.75);
		int i = (int) ((patch * 0.6 + s.random.nextDouble() * 0.4) * kinds.length);
		return kinds[Math.min(kinds.length - 1, i)];
	}

	/** From the first to the last while t goes from 0 to 1, with a ragged edge between two of them. */
	String fade(double t, String... kinds) {
		int i = (int) Math.round(Sketch.clamp(t, 0, 1) * (kinds.length - 1) + (s.random.nextDouble() - 0.5) * 0.85);
		return kinds[(int) Sketch.clamp(i, 0, kinds.length - 1)];
	}

	boolean chance(double c) {
		return s.random.nextDouble() < c;
	}

	double between(double low, double high) {
		return low + s.random.nextDouble() * (high - low);
	}

	private static final Set<String> CUT = Set.of("stone", "cobblestone", "mossy_cobblestone", "andesite", "diorite", "granite", "polished_andesite", "polished_diorite", "polished_granite", "sandstone", "smooth_sandstone", "red_sandstone", "smooth_red_sandstone", "smooth_quartz", "tuff", "polished_tuff", "cobbled_deepslate", "polished_deepslate", "blackstone", "polished_blackstone", "prismarine", "dark_prismarine", "cut_copper", "exposed_cut_copper", "weathered_cut_copper", "oxidized_cut_copper", "waxed_cut_copper", "waxed_exposed_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "bamboo_mosaic");

	/** What stairs and slabs of this block are called, without the last word. Null when there are none. */
	static String cut(String block) {
		String name = Sketch.name(block);
		if (CUT.contains(name)) return name;
		if (name.startsWith("cracked_")) name = name.substring(8);
		if (name.endsWith("_planks")) return name.substring(0, name.length() - 7);
		return switch (name) {
			case "stone_bricks", "mossy_stone_bricks", "bricks", "nether_bricks", "red_nether_bricks", "deepslate_bricks", "deepslate_tiles", "polished_blackstone_bricks", "end_stone_bricks", "prismarine_bricks", "mud_bricks", "tuff_bricks", "resin_bricks" -> name.substring(0, name.length() - 1);
			case "chiseled_stone_bricks" -> "stone_brick";
			case "deepslate" -> "cobbled_deepslate";
			case "quartz_block", "quartz_pillar", "quartz_bricks" -> "quartz";
			case "cut_sandstone", "chiseled_sandstone" -> "sandstone";
			case "cut_red_sandstone", "chiseled_red_sandstone" -> "red_sandstone";
			case "calcite" -> "diorite";
			case "purpur_block" -> "purpur";
			default -> null;
		};
	}

	static String slab(String block, boolean top) {
		String cut = cut(block);
		return cut == null ? null : cut + "_slab[type=" + (top ? "top" : "bottom") + "]";
	}

	static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
	static final String[] NAMES = {"north", "east", "south", "west"};

	// Ground

	/** What the ground is made of here. Steep is how far down it goes to the lowest neighbor. */
	interface Skin {
		String at(int x, int y, int z, double steep);
	}

	/** How high the ground really is, before it became blocks. */
	private double[][] high;
	private int span;
	/** How far down the island reaches in the middle. */
	double deep = 17;

	double high(int x, int z) {
		return high[(int) Sketch.clamp(x + span, 0, span * 2)][(int) Sketch.clamp(z + span, 0, span * 2)];
	}

	/** Where the land ends, a little further out in some directions than in others. */
	double edge(int x, int z) {
		double a = angle(x, z);
		return r + 11.6 + s.noise(Math.cos(a) * 9, Math.sin(a) * 9, 3.4, 40) * 1.9;
	}

	private double under(int x, int z, double d, double top) {
		double t = Sketch.clamp(d / edge(x, z), 0, 1);
		double body = s.bottom - 2 - deep * Math.pow(1 - t * t, 0.75) * (0.72 + 0.4 * s.rough(x, z, 13, 41)) - Math.pow(Math.max(0, s.noise(x, z, 4.5, 43)), 2) * 7 * (1 - t * 0.6);
		return body + (top - 2.5 - body) * Sketch.smooth(t, 0.78, 1);
	}

	/**
	 * An island in the sky: rolling ground on top, rock below. Slabs and layers of snow take the edges off slopes.
	 *
	 * @param top what's on top
	 * @param rock what's under it, all the way down
	 */
	void land(Sketch.Height height, Skin top, Block rock) {
		span = r + 14;
		high = new double[span * 2 + 1][span * 2 + 1];
		for (int x = -span; x <= span; x++) for (int z = -span; z <= span; z++) high[x + span][z + span] = height.at(x, z, Math.hypot(x, z));
		s.disc(r + 13.9, (x, z, d) -> {
			if (d > edge(x, z)) return;
			double h = high(x, z), low = h;
			for (int[] side : SIDES) low = Math.min(low, high(x + side[0], z + side[1]));
			String skin = top.at(x, (int) Math.floor(h) - 1, z, h - low);
			int up = (int) Math.round(h);
			String half = null;
			if (skin.equals("snow_block") || slab(skin, false) != null) {
				up = (int) Math.floor(h);
				double part = h - up;
				if (skin.equals("snow_block")) {
					int layers = (int) (part * 8);
					if (layers > 0) half = "snow[layers=" + layers + "]";
				} else if (part > 0.75) up++;
				else if (part > 0.3) half = slab(skin, false);
			}
			// Sand has no slabs. Sandstone's look the same from above, and make a dune out of a staircase.
			String cover = skin.equals("sand") ? "smooth_sandstone_slab" : skin.equals("red_sand") ? "smooth_red_sandstone_slab" : null;
			if (cover != null) {
				up = (int) Math.floor(h);
				if (h - up > 0.75) up++;
				else if (h - up > 0.3 && s.toStart(x, z) > 2) half = cover;
			}
			double below = under(x, z, d, h);
			double hidden = below;
			for (int[] side : SIDES) hidden = Math.max(hidden, Math.min(low - 1, under(x + side[0], z + side[1], Math.hypot(x + side[0], z + side[1]), high(x + side[0], z + side[1]))));
			boolean soft = skin.equals("grass_block") || skin.equals("podzol") || skin.equals("mycelium") || skin.equals("dirt_path") || skin.equals("coarse_dirt") || skin.equals("moss_block");
			for (int y = (int) Math.floor(below); y < up - 1; y++) {
				if (y > hidden + 1 && y < (d <= r + 3 ? s.bottom : low - 3)) continue;
				s.set(x, y, z, soft && y > up - 4 ? "dirt" : rock.at(x, y, z));
			}
			s.set(x, up - 1, z, skin);
			if (half != null) s.set(x, up, z, half);
			s.floor(x, z, up);
		});
	}

	/** Hills behind the edge that fall away again before the land ends. */
	double ridge(int x, int z, double d, double tall) {
		if (d < r - 3) return 0;
		double peak = 0.35 + 0.65 * Sketch.smooth(s.rough(x, z, 15, 50), -0.6, 0.7);
		return tall * peak * Sketch.smooth(d, r - 1, r + 6) * (1 - Sketch.smooth(d, r + 7, r + 14) * 0.85);
	}

	/** Everyone sees the middle of the map from where they start: flat ground, and nothing in the way. */
	double calm(int x, int z, double flat, double far) {
		double nearest = Double.MAX_VALUE;
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			nearest = Math.min(nearest, fromLine(x, z, p[0], p[1], p[0] * 0.45, p[1] * 0.45));
		}
		return Sketch.smooth(nearest, flat, far);
	}

	/** Keeps the view from every start open. */
	void views(double half) {
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			s.lane(p[0], p[1], p[0] * 0.4, p[1] * 0.4, half);
		}
	}

	/** A winding path. Whatever it's made of comes in patches, and nothing else gets put on it. */
	void trail(double[][] through, double half, String... kinds) {
		double[] last = null;
		for (double[] at : curve(through, 1.2)) {
			if (last != null) {
				s.lane(last[0], last[1], at[0], at[1], half * 0.8);
				double x0 = last[0], z0 = last[1];
				for (int x = (int) Math.floor(Math.min(x0, at[0]) - half - 1); x <= Math.max(x0, at[0]) + half + 1; x++) for (int z = (int) Math.floor(Math.min(z0, at[1]) - half - 1); z <= Math.max(z0, at[1]) + half + 1; z++) {
					double off = fromLine(x, z, x0, z0, at[0], at[1]) + s.noise(x, z, 2.5, 70) * 0.6;
					int y = s.floor(x, z);
					if (off > half || !s.solid(x, y - 1, z)) continue;
					if (off > half - 0.7 && chance(0.35)) continue;
					if (off < half - 0.3 && !s.empty(x, y, z) && s.get(x, y, z).endsWith("_wall")) s.clear(x, y, z);
					s.set(x, y - 1, z, mix(x, 0, z, kinds));
				}
			}
			last = at;
		}
	}

	/**
	 * A stream that cuts into the land, with steep banks. Where it leaves the land it falls off the edge.
	 *
	 * @param level the first open air above the water
	 */
	void river(double[][] through, double half, int level, String fluid, String[] bed, String[] bank) {
		List<double[]> line = curve(through, 1);
		List<int[]> last = new ArrayList<>();
		s.disc(r + 13.9, (x, z, d) -> {
			double off = Double.MAX_VALUE;
			for (int i = 1; i < line.size(); i++) off = Math.min(off, fromLine(x, z, line.get(i - 1)[0], line.get(i - 1)[1], line.get(i)[0], line.get(i)[1]));
			off += s.noise(x, z, 4, 44) * 0.7;
			int y = s.floor(x, z);
			if (off > half + 2.3 || !s.solid(x, y - 1, z) && s.empty(x, y - 1, z)) return;
			if (off > half + 1.2) {
				for (int up = level - 3; up < y - 1; up++) if (!s.empty(x, up, z)) s.set(x, up, z, mix(x, up, z, bank));
				return;
			}
			if (off > half) {
				// A ledge that's level with the water, or nobody would ever get out again.
				s.open(x, z, level);
				s.set(x, level - 1, z, mix(x, 0, z, bank));
				for (int up = level - 3; up < level - 1; up++) s.set(x, up, z, mix(x, up, z, bank));
				s.floor(x, z, level);
				return;
			}
			s.open(x, z, level - 3);
			s.set(x, level - 1, z, fluid);
			if (off < half - 0.8) s.set(x, level - 2, z, fluid);
			else s.set(x, level - 2, z, mix(x, 1, z, bed));
			s.set(x, level - 3, z, mix(x, 0, z, bed));
			s.floor(x, z, level);
			if (d > edge(x, z) - 1.6) last.add(new int[] {x, z});
		});
		s.lane(line.get(0)[0], line.get(0)[1], line.get(0)[0], line.get(0)[1], half + 1);
		for (int i = 1; i < line.size(); i++) s.lane(line.get(i - 1)[0], line.get(i - 1)[1], line.get(i)[0], line.get(i)[1], half + 0.8);
		for (int[] at : last) spill(at[0], at[1], level - 1, fluid);
	}

	/** Water or lava everywhere the ground is lower than this. At the end of the land it falls into the sky. */
	void sea(int level, String fluid, double falls) {
		List<int[]> rim = new ArrayList<>();
		s.disc(r + 13.9, (x, z, d) -> {
			int y = s.floor(x, z);
			if (d > edge(x, z) || y >= level || !s.solid(x, y - 1, z)) return;
			for (int up = y; up < level; up++) if (s.empty(x, up, z)) s.set(x, up, z, fluid);
			s.floor(x, z, level);
			if (d > edge(x, z) - 1.5) rim.add(new int[] {x, z});
		});
		for (int[] at : rim) if (s.noise(at[0], at[1], 5, 46) < falls * 2 - 1) spill(at[0], at[1], level - 1, fluid);
	}

	/** Everything thin that stands in water gets water around it, the way the game does it. */
	void soak(int level) {
		s.disc(r + 13.9, (x, z, d) -> {
			for (int y = -14; y < level; y++) {
				String here = s.get(x, y, z);
				if (here == null || Sketch.full(here) || here.contains("waterlogged")) continue;
				String name = Sketch.name(here);
				if (!name.matches(".*(_slab|_stairs|_fence|_wall|ladder|chain|lantern|_trapdoor|_bars|_pane|_coral|_coral_fan|sea_pickle|_rod|chest|_sign|_leaves|_roots|light)")) continue;
				boolean wet = "water".equals(s.get(x, y + 1, z));
				for (int[] side : SIDES) wet |= "water".equals(s.get(x + side[0], y, z + side[1]));
				if (wet) s.set(x, y, z, Sketch.with(here, "waterlogged", "true"));
			}
		});
	}

	/** Water or lava that runs over the edge of the land and into the sky. */
	void spill(int x, int z, int from, String fluid) {
		double away = Math.hypot(x, z);
		for (int out = 0; out < 3; out++) {
			int px = (int) Math.round(x + x / away * out), pz = (int) Math.round(z + z / away * out);
			if (!s.empty(px, from, pz) && !fluid.equals(Sketch.name(s.get(px, from, pz)))) continue;
			s.set(px, from, pz, fluid);
			if (!s.empty(px, from - 1, pz)) continue;
			int far = 9 + s.random.nextInt(12);
			for (int y = from - 1; y > from - far && s.empty(px, y, pz); y--) s.set(px, y, pz, fluid + "[level=8]");
			return;
		}
	}

	/** Where a path meets water it gets a bridge with a low wall. */
	void crossing(double[][] through, double half, String[] deck, String rail) {
		List<double[]> line = curve(through, 0.7);
		List<int[]> sides = new ArrayList<>();
		s.disc(r + 1, (x, z, d) -> {
			double off = Double.MAX_VALUE;
			for (int i = 1; i < line.size(); i++) off = Math.min(off, fromLine(x, z, line.get(i - 1)[0], line.get(i - 1)[1], line.get(i)[0], line.get(i)[1]));
			if (off > half + 1.2) return;
			int y = s.floor(x, z);
			if (y >= 0 && s.solid(x, y - 1, z)) return;
			s.set(x, -1, z, mix(x, 0, z, deck));
			s.floor(x, z, 0);
			if (off > half + 0.2) sides.add(new int[] {x, z});
		});
		for (int[] at : sides) if (s.empty(at[0], 0, at[1])) s.set(at[0], 0, at[1], rail);
	}

	/**
	 * The way of a stream from one end of the land to the other, past the middle and as far from every start as it can.
	 *
	 * @param side how far from the middle it passes
	 */
	double[][] streamline(double side, double wave) {
		double[][] best = null;
		double most = -1;
		for (int k = 0; k < 48; k++) {
			double turn = Math.TAU * k / 48;
			double[][] line = new double[9][];
			for (int i = 0; i < 9; i++) {
				double t = i / 4.0 - 1, along = t * (r + 13.6), off = side * (1 - t * t * 0.75) + (i % 2 == 0 ? wave : -wave);
				line[i] = new double[] {Math.cos(turn) * along - Math.sin(turn) * off, Math.sin(turn) * along + Math.cos(turn) * off};
			}
			double near = 99;
			List<double[]> points = curve(line, 1.5);
			for (int i = 0; i < s.players; i++) for (double[] p : points) near = Math.min(near, Math.hypot(p[0] - s.start(i)[0], p[1] - s.start(i)[1]));
			// Far enough is far enough. After that the first one wins, so it isn't always in the same place.
			near = Math.min(near, 9) + s.random.nextDouble() * 0.6;
			if (near > most) {
				most = near;
				best = line;
			}
		}
		return best;
	}

	/** Steps cut into a cliff, up to whatever is on top of it. False when there's no cliff here. */
	boolean stairway(int x, int z, int dx, int dz, int half, String cut, String solid) {
		int from = s.floor(x, z);
		int far = 0;
		while (far < 6 && s.floor(x + dx * far, z + dz * far) <= from + 1) far++;
		if (far == 6 || far == 0) return false;
		x += dx * far;
		z += dz * far;
		int tall = 0;
		for (int i = 0; i < 16; i++) {
			int over = s.floor(x + dx * i, z + dz * i) - from;
			if (over <= i + 1) {
				tall = i;
				break;
			}
		}
		if (tall < 2) return false;
		for (int i = 0; i <= tall; i++) for (int w = -half; w <= half; w++) {
			int px = x + dx * i - dz * w, pz = z + dz * i + dx * w, y = from + i;
			if (s.floor(px, pz) < y) continue;
			for (int up = y; up < y + 5 && up < s.floor(px, pz) + 3; up++) s.clear(px, up, pz);
			s.set(px, y, pz, stairs(cut, facing(dx, dz)));
			for (int b = y - 1; b > y - 3; b--) if (!s.empty(px, b, pz)) s.set(px, b, pz, solid);
			s.floor(px, pz, y + 1);
		}
		s.lane(x - dx * 2, z - dz * 2, x + dx * (tall + 1), z + dz * (tall + 1), half + 0.5);
		return true;
	}

	/**
	 * A bridge of stone that rises towards its middle, half a block at a time, with a round underside.
	 *
	 * @param rise how much higher the middle is than a straight line
	 * @param low how thick it is where it leaves the ground
	 */
	void arch(double x0, double y0, double z0, double x1, double y1, double z1, double half, double rise, double low, Block paint, String wall) {
		double length = Math.hypot(x1 - x0, z1 - z0);
		if (length < 1) return;
		double dx = (x1 - x0) / length, dz = (z1 - z0) / length;
		int reach = (int) Math.ceil(half + 1);
		for (int x = (int) Math.floor(Math.min(x0, x1)) - reach; x <= Math.max(x0, x1) + reach; x++) for (int z = (int) Math.floor(Math.min(z0, z1)) - reach; z <= Math.max(z0, z1) + reach; z++) {
			double along = (x - x0) * dx + (z - z0) * dz, side = Math.abs((z - z0) * dx - (x - x0) * dz);
			if (along < -0.4 || along > length + 0.4 || side > half + 0.2) continue;
			double t = Sketch.clamp(along / length, 0, 1), h = y0 + (y1 - y0) * t + rise * 4 * t * (1 - t);
			int halves = (int) Math.round(h * 2), y = Math.floorDiv(halves, 2);
			double thick = 1.2 + low * Math.pow(Math.abs(2 * t - 1), 2.4);
			if (s.solid(x, y - 1, z) && s.floor(x, z) >= y) continue;
			for (int b = y - 1; b >= y - thick; b--) if (s.empty(x, b, z) || !Sketch.full(s.get(x, b, z))) s.set(x, b, z, paint.at(x, b, z));
			for (int up = y; up < y + 3; up++) if (!s.empty(x, up, z)) s.clear(x, up, z);
			String slab = slab(paint.at(x, y, z), false);
			boolean rim = side > half - 0.8;
			if (rim && wall != null) s.set(x, y, z, wall);
			else if (halves % 2 != 0 && slab != null) s.set(x, y, z, slab);
			s.floor(x, z, y);
		}
		s.lane(x0, z0, x1, z1, half);
	}

	/** Where a path goes through water: x and z of both ends, a little onto the shore. */
	List<double[]> wet(double[][] through, double shore) {
		List<double[]> found = new ArrayList<>();
		List<double[]> line = curve(through, 0.6);
		int from = -1;
		int more = (int) Math.round(shore / 0.6);
		for (int i = 0; i < line.size(); i++) {
			int x = (int) Math.round(line.get(i)[0]), z = (int) Math.round(line.get(i)[1]);
			boolean water = s.floor(x, z) < 0 || "water".equals(Sketch.name(String.valueOf(s.get(x, s.floor(x, z) - 1, z)))) || "lava".equals(Sketch.name(String.valueOf(s.get(x, s.floor(x, z) - 1, z))));
			if (water && from < 0) from = i;
			if (!water && from >= 0 || water && i == line.size() - 1) {
				double[] a = line.get(Math.max(0, from - more)), b = line.get(Math.min(line.size() - 1, i + more));
				found.add(new double[] {a[0], a[1], b[0], b[1]});
				from = -1;
			}
		}
		return found;
	}

	/** Points along a smooth line through these, this far from each other. */
	static List<double[]> curve(double[][] through, double step) {
		List<double[]> points = new ArrayList<>();
		int size = through[0].length;
		for (int i = 0; i < through.length - 1; i++) {
			double[] a = through[Math.max(0, i - 1)], b = through[i], c = through[i + 1], d = through[Math.min(through.length - 1, i + 2)];
			double length = 0;
			for (int k = 0; k < size; k++) length += (c[k] - b[k]) * (c[k] - b[k]);
			int steps = Math.max(1, (int) Math.ceil(Math.sqrt(length) / step));
			for (int j = 0; j < steps; j++) {
				double t = (double) j / steps;
				double[] at = new double[size];
				for (int k = 0; k < size; k++) at[k] = 0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t);
				points.add(at);
			}
		}
		points.add(through[through.length - 1].clone());
		return points;
	}

	/** Grass and flowers in patches, the way they grow: every patch has one kind of flower. */
	void bloom(double grass, double flowers, double from, double to, String... kinds) {
		s.sprinkle(1, from, to, (x, y, z) -> {
			String ground = Sketch.name(s.get(x, y - 1, z));
			if (!(ground.equals("grass_block") || ground.equals("moss_block") || ground.equals("podzol") || ground.equals("mycelium"))) return;
			if (s.toStart(x, z) < 2) return;
			double patch = s.noise(x, z, 6, 33);
			if (kinds.length > 0 && s.noise(x, z, 5, 34) > 0.32 && chance(flowers)) {
				String kind = kinds[Math.floorMod((int) Math.floor((s.noise(x, z, 11, 35) + 1) * kinds.length * 1.4), kinds.length)];
				if (Set.of("lilac", "peony", "rose_bush", "sunflower").contains(kind)) s.tall(x, y, z, kind);
				else s.set(x, y, z, kind);
			} else if (chance(grass * (1 + patch * 1.5))) {
				if (patch > 0.42 && chance(0.16)) s.tall(x, y, z, chance(0.3) ? "large_fern" : "tall_grass");
				else s.set(x, y, z, chance(0.14) ? "fern" : "short_grass");
			}
		});
	}

	// Shapes

	interface Inside {
		/** More than 0 is inside. */
		double at(double x, double y, double z);
	}

	/** Whatever is inside of this shape, by formula. */
	void shape(double x0, double y0, double z0, double x1, double y1, double z1, Inside inside, Block paint) {
		for (int x = (int) Math.floor(x0); x <= x1; x++) for (int z = (int) Math.floor(z0); z <= z1; z++) for (int y = (int) Math.floor(y0); y <= y1; y++) {
			if (inside.at(x, y, z) <= 0) continue;
			String block = paint.at(x, y, z);
			if (block != null) s.set(x, y, z, block);
		}
	}

	/** A lumpy rock, with half steps on top so that it doesn't end in cubes. */
	void boulder(double x, double y, double z, double wide, double tall, Block paint) {
		double stretch = between(0.8, 1.25), turn = between(0, Math.PI), cos = Math.cos(turn), sin = Math.sin(turn);
		List<int[]> tops = new ArrayList<>();
		int reach = (int) Math.ceil(wide * 1.5) + 1;
		for (int px = (int) Math.floor(x) - reach; px <= x + reach; px++) for (int pz = (int) Math.floor(z) - reach; pz <= z + reach; pz++) {
			double dx = px - x, dz = pz - z, a = (dx * cos + dz * sin) / (wide * stretch), b = (dz * cos - dx * sin) / (wide / stretch);
			for (int py = (int) Math.floor(y - tall * 0.6); py <= y + tall * 1.2; py++) {
				double c = (py - y) / tall;
				if (a * a + b * b + c * c * (c > 0 ? 1 : 0.6) + s.cloud(px, py * 1.3, pz, 3.2, 72) * 0.42 > 1) continue;
				s.set(px, py, pz, paint.at(px, py, pz));
				tops.add(new int[] {px, py + 1, pz});
			}
		}
		for (int[] t : tops) {
			if (!s.empty(t[0], t[1], t[2])) continue;
			int walls = 0;
			for (int[] side : SIDES) if (s.solid(t[0] + side[0], t[1], t[2] + side[1])) walls++;
			String half = slab(s.get(t[0], t[1] - 1, t[2]), false);
			if (half != null && (walls > 0 && chance(0.7) || chance(0.22))) s.set(t[0], t[1], t[2], half);
		}
	}

	/** A pillar, straight or getting thinner on the way up. */
	void tower(double cx, double cz, double wide, double top, int from, int to, Block paint) {
		for (int y = from; y <= to; y++) {
			double w = wide + (top - wide) * (y - from) / Math.max(1, to - from);
			int fy = y;
			for (int x = (int) Math.floor(cx - w - 1); x <= cx + w + 1; x++) for (int z = (int) Math.floor(cz - w - 1); z <= cz + w + 1; z++) {
				if (Math.hypot(x - cx, z - cz) > w) continue;
				String block = paint.at(x, fy, z);
				if (block != null) s.set(x, fy, z, block);
			}
		}
	}

	/** A round wall with nothing inside. */
	void tube(double cx, double cz, double wide, double thick, int from, int to, Block paint) {
		for (int x = (int) Math.floor(cx - wide - 1); x <= cx + wide + 1; x++) for (int z = (int) Math.floor(cz - wide - 1); z <= cz + wide + 1; z++) {
			double d = Math.hypot(x - cx, z - cz);
			if (d > wide || d <= wide - thick) continue;
			for (int y = from; y <= to; y++) {
				String block = paint.at(x, y, z);
				if (block != null) s.set(x, y, z, block);
			}
		}
	}

	/** A pointed roof on something round, a little wider than what's under it, bent outwards at the bottom. */
	void spire(double cx, int y, double cz, double wide, int tall, Block tiles, String tip) {
		for (int up = 0; up < tall; up++) {
			double t = (double) up / tall, w = wide * Math.pow(1 - t, 1.12) + (up == 0 ? 0.5 : 0), next = up + 1 == tall ? 0 : wide * Math.pow(1 - (up + 1.0) / tall, 1.12);
			int fy = y + up;
			for (int x = (int) Math.floor(cx - w - 1); x <= cx + w + 1; x++) for (int z = (int) Math.floor(cz - w - 1); z <= cz + w + 1; z++) {
				double d = Math.hypot(x - cx, z - cz);
				if (d > w + 0.2 || d < next - 1.5) continue;
				String tile = tiles.at(x, fy, z);
				boolean outer = d > next + 0.2;
				String cut = cut(tile);
				s.set(x, fy, z, outer && cut != null && w > 1 ? stairs(cut, facing(cx - x, cz - z)) : tile);
			}
		}
		if (tip != null) {
			s.set((int) Math.round(cx), y + tall, (int) Math.round(cz), tip);
			s.set((int) Math.round(cx), y + tall + 1, (int) Math.round(cz), "lightning_rod[facing=up]");
		}
	}

	/** A round roof. */
	void dome(double cx, double cy, double cz, double wide, double tall, double thick, Block paint) {
		shape(cx - wide - 1, cy, cz - wide - 1, cx + wide + 1, cy + tall + 1, cz + wide + 1, (x, y, z) -> {
			double d = Math.sqrt(Math.pow((x - cx) / wide, 2) + Math.pow((y - cy) / tall, 2) + Math.pow((z - cz) / wide, 2));
			return d <= 1 && d > 1 - thick / wide ? 1 : 0;
		}, paint);
	}

	/** A cord through the air that hangs down in the middle, for flags and lamps. */
	void cord(double x0, double y0, double z0, double x1, double y1, double z1, double sag, Sketch.Spot each) {
		double length = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
		int steps = (int) Math.ceil(length);
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / Math.max(1, steps);
			each.at((int) Math.round(x0 + (x1 - x0) * t), (int) Math.round(y0 + (y1 - y0) * t - sag * 4 * t * (1 - t)), (int) Math.round(z0 + (z1 - z0) * t));
		}
	}

	// Trees

	/** A cushion of leaves: flat below, round above, with a ragged skin. */
	void clump(double cx, double cy, double cz, double wide, double tall, String... leaves) {
		for (int x = (int) Math.floor(cx - wide - 1); x <= cx + wide + 1; x++) for (int z = (int) Math.floor(cz - wide - 1); z <= cz + wide + 1; z++) for (int y = (int) Math.floor(cy - tall); y <= cy + tall + 1; y++) {
			double up = y - cy, d = (Math.pow(x - cx, 2) + Math.pow(z - cz, 2)) / (wide * wide) + Math.pow(up / (up < 0 ? tall * 0.62 : tall), 2) + s.cloud(x, y, z, 2.6, 73) * 0.4;
			if (d > 1 || d > 0.75 && chance(0.12)) continue;
			s.add(x, y, z, mix(x, y, z, leaves) + "_leaves[persistent=true]");
		}
	}

	/** Wood along a bent line, getting thinner. */
	void limb(double[][] through, double thick, double thin, String wood) {
		List<double[]> points = curve(through, 0.45);
		for (int i = 0; i < points.size(); i++) {
			double[] p = points.get(i);
			double w = thick + (thin - thick) * i / points.size();
			if (w < 0.75) s.set((int) Math.round(p[0]), (int) Math.round(p[1]), (int) Math.round(p[2]), wood);
			else {
				for (int x = (int) Math.floor(p[0] - w); x <= Math.ceil(p[0] + w); x++) for (int y = (int) Math.floor(p[1] - w); y <= Math.ceil(p[1] + w); y++) for (int z = (int) Math.floor(p[2] - w); z <= Math.ceil(p[2] + w); z++) {
					if (Math.pow(x - p[0], 2) + Math.pow(y - p[1], 2) + Math.pow(z - p[2], 2) <= w * w) s.set(x, y, z, wood);
				}
			}
		}
	}

	/**
	 * A tree with roots, a bent trunk and arms that carry the leaves.
	 *
	 * @param height where the top of the trunk is
	 * @param crown how far the leaves reach from the trunk
	 * @param flat how tall a cushion of leaves is, for its width
	 * @param droop the longest strand that hangs down from the leaves, 0 for none
	 */
	void tree(double x, int y, double z, String kind, double height, double crown, double flat, int arms, int droop, String... leaves) {
		String wood = kind + "_wood";
		if (leaves.length == 0) leaves = new String[] {kind};
		double lean = between(0, Math.TAU), far = height * 0.12, thick = height > 13.5 ? 1.5 : height > 10 ? 1.05 : 0.5;
		double tx = x + Math.cos(lean) * far, tz = z + Math.sin(lean) * far;
		double[][] trunk = {{x, y - 1, z}, {x - Math.cos(lean) * far * 0.35, y + height * 0.4, z - Math.sin(lean) * far * 0.35}, {tx, y + height * 0.88, tz}};
		limb(trunk, thick, Math.max(0.5, thick * 0.6), wood);
		clump(tx, y + height - crown * flat * 0.1, tz, crown * 0.72, crown * flat, leaves);
		double turn = between(0, Math.TAU);
		for (int i = 0; i < arms; i++) {
			double a = turn + Math.TAU * i / arms + between(-0.25, 0.25), reach = crown * between(0.58, 0.8), from = height * between(0.45, 0.68), to = height * between(0.62, 0.86);
			double sx = x + (tx - x) * from / height * 0.7, sz = z + (tz - z) * from / height * 0.7, ex = tx + Math.cos(a) * reach, ez = tz + Math.sin(a) * reach;
			limb(new double[][] {{sx, y + from, sz}, {sx + (ex - sx) * 0.55, y + from + (to - from) * 0.7, sz + (ez - sz) * 0.55}, {ex, y + to, ez}}, thick * 0.55, 0.4, wood);
			clump(ex, y + to + 0.7, ez, crown * between(0.46, 0.62), crown * flat * between(0.62, 0.8), leaves);
		}
		// Roots.
		int roots = thick > 1 ? 6 : 4;
		for (int i = 0; i < roots; i++) {
			double a = turn + Math.TAU * i / roots + between(-0.3, 0.3), out = thick + between(0.5, 1.3);
			int rx = (int) Math.round(x + Math.cos(a) * out), rz = (int) Math.round(z + Math.sin(a) * out), ry = s.floor(rx, rz);
			if (Math.abs(ry - y) > 1 || !s.empty(rx, ry, rz) || thick < 0.75 && i % 2 == 1) continue;
			s.set(rx, ry, rz, wood);
			if (thick > 1.2 && chance(0.5)) s.set((int) Math.round(x + Math.cos(a) * (out - 1)), ry + 1, (int) Math.round(z + Math.sin(a) * (out - 1)), wood);
		}
		if (droop > 0) strands(tx, y + height, tz, crown + 1, droop, 0.13, leaves[0] + "_leaves[persistent=true]");
	}

	/** Whatever hangs from the lowest leaves around here. */
	void strands(double cx, double top, double cz, double wide, int longest, double often, String kind) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide, (x, z, d) -> {
			if (!chance(often)) return;
			int floor = s.floor(x, z);
			for (int y = floor + 3; y < top + 3; y++) {
				if (!s.empty(x, y, z) || s.empty(x, y + 1, z) || !s.get(x, y + 1, z).contains("_leaves")) continue;
				int far = 1 + s.random.nextInt(longest);
				for (int down = 0; down < far && y - down > floor + 2 && s.empty(x, y - down, z); down++) s.set(x, y - down, z, kind);
				return;
			}
		});
	}

	/** A fir with boughs like stars, one layer on the other. */
	void fir(int x, int y, int z, int height, double wide, String kind, boolean snowy) {
		String leaves = kind + "_leaves[persistent=true]";
		double turn = between(0, Math.TAU);
		int first = height > 9 ? 3 : 2;
		for (int up = first; up <= height; up++) {
			double t = (double) (up - first) / (height - first + 1), skirt = Math.floorMod(height - up, 3);
			double w = wide * Math.pow(1 - t, 0.9) * (skirt == 0 ? 0.55 : skirt == 1 ? 0.8 : 1.08) + 0.35;
			int fy = y + up, points = 5 + up % 2;
			double spin = turn + up * 0.7;
			s.around(x, z, -1, w + 1, (a, c, d) -> {
				double way = d == 0 ? 0 : Math.cos((Math.atan2(c - z, a - x) + spin) * points) * 0.22;
				if (d <= w * (0.86 + way) + 0.12) s.add(a, fy, c, leaves);
			});
		}
		s.column(x, y - 1, y + height - 1, z, kind + "_log");
		s.add(x, y + height + 1, z, leaves);
		if (height > 12) for (int[] side : SIDES) if (s.empty(x + side[0], y, z + side[1])) s.set(x + side[0], y, z + side[1], kind + "_wood");
		if (snowy) s.around(x, z, -1, wide + 1.2, (a, c, d) -> {
			for (int up = first + 1; up <= height + 2; up++) {
				String under = s.get(a, y + up - 1, c);
				if (under != null && under.contains("_leaves") && s.empty(a, y + up, c) && chance(0.85)) s.set(a, y + up, c, "snow[layers=" + (1 + s.random.nextInt(3)) + "]");
			}
		});
	}

	/** A bent trunk and long fronds that rise and then hang. */
	void palmTree(double x, int y, double z, double height) {
		double way = between(0, Math.TAU), lean = height * between(0.15, 0.4);
		double tx = x + Math.cos(way) * lean, tz = z + Math.sin(way) * lean, ty = y + height;
		limb(new double[][] {{x, y - 1, z}, {x + (tx - x) * 0.25, y + height * 0.45, z + (tz - z) * 0.25}, {tx, ty, tz}}, 0.5, 0.5, "stripped_jungle_wood");
		s.set((int) Math.round(x), y, (int) Math.round(z), "jungle_wood");
		int cx = (int) Math.round(tx), cy = (int) Math.round(ty) + 1, cz = (int) Math.round(tz);
		String leaf = "jungle_leaves[persistent=true]";
		s.set(cx, cy, cz, leaf);
		int fronds = 7;
		for (int i = 0; i < fronds; i++) {
			double a = way + Math.TAU * i / fronds + between(-0.15, 0.15), far = between(4, 5.4);
			int lx = cx, lz = cz;
			for (double t = 0.15; t <= 1; t += 0.09) {
				int px = (int) Math.round(cx + Math.cos(a) * far * t), pz = (int) Math.round(cz + Math.sin(a) * far * t), py = (int) Math.round(cy + Math.sin(t * 2.4) * 1.3 - t * t * 3.6);
				s.add(px, py, pz, leaf);
				if (px != lx && pz != lz) s.add(px, py, lz, leaf);
				if (t > 0.3 && t < 0.7) s.add((int) Math.round(px - Math.sin(a) * 0.9), py, (int) Math.round(pz + Math.cos(a) * 0.9), leaf);
				lx = px;
				lz = pz;
			}
		}
		for (int i = 0; i < 3; i++) {
			int[] side = SIDES[i];
			if (s.solid(cx, cy - 1, cz) && s.empty(cx + side[0], cy - 1, cz + side[1])) s.set(cx + side[0], cy - 1, cz + side[1], "brown_terracotta");
		}
	}

	/** Bare wood with crooked arms. */
	void bareTree(double x, int y, double z, String kind, double height) {
		double lean = between(0, Math.TAU);
		String wood = kind + "_wood";
		double[] top = {x + Math.cos(lean) * height * 0.2, y + height, z + Math.sin(lean) * height * 0.2};
		limb(new double[][] {{x, y - 1, z}, {x - Math.cos(lean) * 0.8, y + height * 0.5, z - Math.sin(lean) * 0.8}, top}, height > 7 ? 1.05 : 0.5, 0.4, wood);
		for (int i = 0; i < 5; i++) {
			double a = lean + i * 2.4, from = height * between(0.4, 0.85), far = height * between(0.28, 0.45);
			double ex = x + Math.cos(a) * far, ez = z + Math.sin(a) * far, ey = y + from + far * between(0.35, 0.8);
			limb(new double[][] {{x, y + from, z}, {(x + ex) / 2, y + from + 0.4, (z + ez) / 2}, {ex, ey, ez}}, 0.5, 0.4, wood);
			s.add((int) Math.round(ex), (int) Math.round(ey) + 1, (int) Math.round(ez), kind.startsWith("stripped") ? "spruce_fence" : kind + "_fence");
		}
	}

	/** A round bush, sometimes with flowers in it. */
	void shrub(int x, int y, int z, double size, String... leaves) {
		clump(x, y + size * 0.3, z, size, size * 0.85, leaves);
	}

	// Buildings

	/** What a house is made of. */
	record Look(String frame, String[] low, String[] high, String roof, String trim, String shutters) {
	}

	/**
	 * A roof with two slopes and its ridge from north to south, thick at the edges, and trimmed in another material.
	 *
	 * @param over how far it hangs over the walls
	 */
	void roof(Place p, int x0, int z0, int x1, int z1, int y, int over, String tiles, String trim, Block gable) {
		int left = x0 - over, right = x1 + over;
		for (int row = 0; left + row <= right - row; row++) {
			int a = left + row, b = right - row, fy = y + row;
			for (int z = z0 - over; z <= z1 + over; z++) {
				boolean end = z == z0 - over || z == z1 + over;
				String t = end ? trim : tiles;
				if (a == b) {
					p.set(a, fy, z, t + "_slab");
					p.set(a, fy - 1, z, CUT.contains(trim) ? trim : trim + "_planks");
				} else {
					p.set(a, fy, z, stairs(t, "east"));
					p.set(b, fy, z, stairs(t, "west"));
					if (end || row == 0) {
						if (row > 0) {
							p.add(a, fy - 1, z, under(trim, "west"));
							p.add(b, fy - 1, z, under(trim, "east"));
						}
					}
				}
				if ((z == z0 || z == z1) && a < b) for (int x = Math.max(x0, a + 1); x <= Math.min(x1, b - 1); x++) {
					String block = gable.at(x, fy, z);
					if (block != null) p.set(x, fy, z, block);
				}
			}
			if (b - a == 1) for (int z = z0 - over; z <= z1 + over; z++) {
				p.set(a, fy + 1, z, tiles + "_slab");
				p.set(b, fy + 1, z, tiles + "_slab");
			}
		}
	}

	/** An opening with round corners at the top. */
	void archway(Place p, int x0, int x1, int y0, int y1, int z, String cut) {
		p.open(x0, y0, z, x1, y1, z);
		if (cut == null || x1 - x0 < 1) return;
		p.set(x0, y1, z, under(cut, "west"));
		p.set(x1, y1, z, under(cut, "east"));
	}

	/** Two shutters, a sill and a window between them. Its outside is towards the south. */
	void window(Place p, int x, int y, int z, int tall, String shutters, String pane) {
		for (int up = 0; up < tall; up++) {
			p.set(x, y + up, z, pane);
			for (int side : new int[] {-1, 1}) if (p.empty(x + side, y + up, z + 1)) p.set(x + side, y + up, z + 1, shutters + "_trapdoor[facing=south,half=bottom,open=true]");
		}
	}

	/**
	 * A house with a stone foot, a wooden frame and, when it has two floors, an upper floor that sticks out. The door
	 * is on the south side, and there's another way out through the back.
	 */
	void house(Place p, int w, int d, boolean tall, Look look) {
		String post = "stripped_" + look.frame + "_log", beam = post, planks = look.frame + "_planks", dark = look.shutters;
		int up = tall ? 4 : 0, uw = tall ? w + 1 : w, ud = tall ? d + 1 : d, top = tall ? 7 : 4;
		p.open(-w - 2, 0, -d - 2, w + 2, top + w + 3, d + 2);
		p.box(-w, -1, -d, w, -1, d, (x, y, z) -> (x + z) % 5 == 0 ? dark + "_planks" : planks);
		p.box(-w, -2, -d, w, -2, d, "cobblestone");
		// Downstairs.
		p.box(-w, 0, -d, w, 2, d, (x, y, z) -> {
			boolean ex = Math.abs(x) == w, ez = Math.abs(z) == d;
			if (!ex && !ez) return null;
			if (ex && ez) return post;
			return mix(p.atX(x, z), y, p.atZ(x, z), look.low);
		});
		p.box(-w, 3, -d, w, 3, d, (x, y, z) -> {
			boolean ex = Math.abs(x) == w, ez = Math.abs(z) == d;
			return ex || ez ? beam + "[axis=" + (ez ? "x" : "z") + "]" : tall ? planks : null;
		});
		// Upstairs, a step further out, on wooden brackets.
		if (tall) {
			p.box(-uw, 3, -ud, uw, 3, ud, (x, y, z) -> Math.abs(x) == uw || Math.abs(z) == ud ? Math.abs(x) == uw && Math.abs(z) == ud ? post : beam + "[axis=" + (Math.abs(z) == ud ? "x" : "z") + "]" : null);
			for (int x = -w; x <= w; x += Math.max(1, w)) for (int side : new int[] {-1, 1}) if (x != 0) p.set(x, 2, side * ud, under(dark, side > 0 ? "north" : "south"));
			for (int z = -d; z <= d; z += Math.max(1, d)) for (int side : new int[] {-1, 1}) p.set(side * uw, 2, z, under(dark, side > 0 ? "west" : "east"));
			p.box(-uw, 4, -ud, uw, top - 1, ud, (x, y, z) -> {
				boolean ex = Math.abs(x) == uw, ez = Math.abs(z) == ud;
				if (!ex && !ez) return null;
				if (ex && ez || ez && uw > 3 && Math.abs(x) == 1 || ex && ud > 3 && z == 0) return post;
				return mix(p.atX(x, z), y, p.atZ(x, z), look.high);
			});
		}
		// Windows: beside the door, on both sides, and upstairs.
		for (int turn = 0; turn < 4; turn++) {
			boolean front = turn % 2 == 0;
			int half = front ? w : d, depth = front ? d : w;
			Place q = new Place(p.x, p.y, p.z, p.turn + turn);
			for (int side : new int[] {-1, 1}) {
				int at = side * (front ? Math.max(2, half - 1) : half > 2 ? half - 2 : 1);
				if (at == 0 || Math.abs(at) >= half) continue;
				q.set(at, 1, depth, "glass_pane");
				q.set(at, 0, depth + 1, stairs("stone_brick", "north"));
			}
			if (!tall) continue;
			int uhalf = front ? uw : ud, udepth = front ? ud : uw;
			for (int at : uhalf > 3 ? new int[] {-uhalf + 2, uhalf - 2} : new int[] {0}) {
				window(q, at, 5, udepth, 1, dark, "glass_pane");
				if (turn == 0) {
					q.set(at, 4, udepth + 1, dark + "_trapdoor[facing=south,half=top,open=false]");
					q.set(at, 5, udepth + 1, s.pick("potted_red_tulip", "potted_allium", "potted_oxeye_daisy", "potted_poppy", "potted_cornflower"));
				}
			}
		}
		// Doors, with a small roof over the front one.
		for (int side : new int[] {1, -1}) {
			String door = look.frame + "_door[facing=" + (side > 0 ? "north" : "south") + ",open=true,half=";
			p.set(0, 0, side * d, door + "lower]");
			p.set(0, 1, side * d, door + "upper]");
			p.set(0, 2, side * d, beam + "[axis=x]");
		}
		if (!tall) {
			for (int x = -1; x <= 1; x++) p.set(x, 3, d + 1, look.roof + "_stairs[facing=north]");
			for (int side : new int[] {-1, 1}) p.set(side, 2, d + 1, dark + "_trapdoor[facing=" + (side > 0 ? "east" : "west") + ",half=top,open=true]");
		}
		p.set(1, tall ? 2 : 1, d + 1, tall ? "lantern[hanging=true]" : "wall_torch[facing=south]");
		// The roof, and a chimney that smokes.
		roof(p, -uw, -ud, uw, ud, top, 1, look.roof, look.trim, (x, y, z) -> x == 0 && y < top + uw - 1 ? post : y == top ? beam + "[axis=x]" : mix(p.atX(x, z), y, p.atZ(x, z), look.high));
		if (uw > 2) for (int side : new int[] {-1, 1}) p.set(0, top + 1, side * ud, "glass_pane");
		int cx = -uw + 1;
		p.column(cx, tall ? 4 : 0, top + 3, -ud + 1, "bricks");
		p.set(cx, top + 4, -ud + 1, "brick_wall");
		p.set(cx, top + 5, -ud + 1, "campfire");
		// Inside.
		if (tall) {
			for (int i = 0; i < 4 && i < 2 * w; i++) {
				p.set(w - 1 - i > -w ? w - 1 - i : -w + 1, i, -d + 1, stairs(look.frame, "west"));
				for (int y = 0; y < i; y++) p.set(w - 1 - i, y, -d + 1, planks);
				if (w - 1 - i > -w) p.clear(w - 1 - i, 3, -d + 1);
			}
			if (2 * w - 1 >= 4) p.set(w - 4, 3, -d + 1, stairs(look.frame, "west"));
			String bed = s.pick("red", "blue", "green", "white", "yellow", "cyan");
			p.set(uw - 1, 4, ud - 2, bed + "_bed[facing=south,part=foot]");
			p.set(uw - 1, 4, ud - 1, bed + "_bed[facing=south,part=head]");
			p.set(uw - 2, 4, ud - 1, "chest[facing=north]");
			p.set(-uw + 1, 4, ud - 1, "bookshelf");
			p.set(-uw + 1, 5, ud - 1, "lantern");
			p.set(0, 7, 0, "lantern[hanging=true]");
			p.box(-uw + 1, 7, 0, uw - 1, 7, 0, (x, y, z) -> beam + "[axis=x]");
			p.set(0, 6, 0, "lantern[hanging=true]");
		}
		p.set(-w + 1, 0, 0, s.pick("barrel[facing=up]", "crafting_table", "cartography_table", "smithing_table", "loom[facing=east]"));
		p.set(-w + 1, 0, d - 1, s.pick("furnace[facing=east,lit=true]", "barrel[facing=east]", "bookshelf", "composter"));
		if (w > 2) {
			p.set(w - 1, 0, d - 1, look.frame + "_fence");
			p.set(w - 1, 1, d - 1, dark + "_pressure_plate");
			p.set(w - 2, 0, d - 1, stairs(look.frame, "west"));
			p.set(0, 0, 0, s.pick("red", "green", "blue", "yellow") + "_carpet");
		}
		p.set(0, 2, 0, "lantern[hanging=true]");
	}

	// Small things

	/** A lamp on an arm. The arm points at dx, dz. */
	void armLamp(int x, int y, int z, int dx, int dz, String wood, String foot, String lantern) {
		s.set(x, y, z, foot);
		s.column(x, y + 1, y + 3, z, wood + "_fence");
		s.set(x, y + 4, z, wood + "_fence");
		s.set(x + dx, y + 4, z + dz, wood + "_fence");
		s.set(x + dx, y + 3, z + dz, lantern + "[hanging=true]");
	}

	/** Barrels, crates and sacks, leaning together. */
	void goods(int x, int y, int z, int size, String... kinds) {
		if (kinds.length == 0) kinds = new String[] {"barrel[facing=up]", "barrel[facing=east]", "spruce_planks", "barrel[facing=south]", "stripped_oak_wood", "hay_block"};
		for (int i = 0; i < size; i++) {
			int px = x + s.random.nextInt(3) - 1, pz = z + s.random.nextInt(3) - 1, py = s.floor(px, pz);
			if (Math.abs(py - y) > 1 || !s.solid(px, py - 1, pz)) continue;
			while (s.solid(px, py, pz)) py++;
			if (!s.empty(px, py, pz) || py > y + 2) continue;
			s.set(px, py, pz, s.pick(kinds));
			if (chance(0.25)) s.add(px, py + 1, pz, s.pick("spruce_trapdoor[facing=north,half=bottom,open=false]", "lantern", "white_candle[candles=2,lit=true]"));
		}
	}

	/** A fire with logs to sit on. */
	void fireplace(int x, int y, int z, String wood) {
		s.set(x, y, z, "campfire");
		s.set(x, y - 1, z, "hay_block");
		s.set(x + 2, y, z, "stripped_" + wood + "_log[axis=z]");
		s.set(x + 2, y, z + 1, "stripped_" + wood + "_log[axis=z]");
		s.set(x - 2, y, z, stairs(wood, "west"));
		s.set(x, y, z + 2, "stripped_" + wood + "_log[axis=x]");
		s.set(x - 1, y, z + 2, "stripped_" + wood + "_log[axis=x]");
	}

	/** Still water in a hollow, with a shore anyone can climb out on. */
	void pond(double cx, double cz, double wide, double long_, int level, String[] bed, String[] shore) {
		int reach = (int) Math.max(wide, long_) + 3;
		for (int x = (int) cx - reach; x <= cx + reach; x++) for (int z = (int) cz - reach; z <= cz + reach; z++) {
			double d = Math.sqrt(Math.pow((x - cx) / wide, 2) + Math.pow((z - cz) / long_, 2)) + s.noise(x, z, 4.5, 45) * 0.2;
			double off = (d - 1) * Math.min(wide, long_);
			if (off > 1.5 || Math.hypot(x, z) > r + 1) continue;
			if (off > 0) {
				s.open(x, z, level);
				s.set(x, level - 1, z, mix(x, 0, z, shore));
				s.floor(x, z, level);
				continue;
			}
			s.open(x, z, level - 3);
			s.set(x, level - 1, z, "water");
			boolean deep = off < -1.4;
			s.set(x, level - 2, z, deep ? "water" : mix(x, 1, z, bed));
			s.set(x, level - 3, z, mix(x, 0, z, bed));
			s.floor(x, z, level);
		}
		s.take(cx, cz, Math.max(wide, long_) + 1);
	}

	/** A flag on a pole, blowing in the wind. */
	void flag(int x, int y, int z, int tall, int wide, String pole, String... colors) {
		s.column(x, y, y + tall, z, pole);
		for (int out = 1; out <= wide; out++) for (int row = 0; row < colors.length; row++) {
			int wave = (int) Math.round(Math.sin(out * 0.9) * 0.8);
			if (out == wide && row % 2 == 1) continue;
			s.set(x + out, y + tall - row - (out > wide / 2 ? 1 : 0), z + wave, colors[row] + "_wool");
		}
	}
}
