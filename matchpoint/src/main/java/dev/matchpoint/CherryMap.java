package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A garden in spring: cherry trees over soft hills, a stream with red bridges, and a pagoda in the middle. */
final class CherryMap extends Craft {
	private static final String RED = "red_concrete";

	CherryMap(Sketch s) {
		super(s);
	}

	void draw() {
		views(3);
		int half = r < 30 ? 4 : 5;
		double foot = -Math.PI / 2 - 0.42;
		int[] fuji = s.polar(foot, r + 7);
		land((x, z, d) -> {
			double hills = (s.rough(x, z, 15, 1) + 0.25) * 3.6 * Sketch.smooth(d, half + 5, half + 12) * calm(x, z, 3.5, 10);
			double far = Math.hypot(x - fuji[0], z - fuji[1]), peak = 25 * Math.pow(Math.max(0, 1 - far / 24), 1.35) * Sketch.smooth(d, r - 0.5, r + 4) * (1 - Sketch.smooth(d, r + 9, r + 14) * 0.6);
			return Math.max(Math.max(0, hills) + ridge(x, z, d, 7), peak);
		}, (x, y, z, steep) -> {
			if (Math.hypot(x, z) > r && y > 9 + s.noise(x, z, 3, 7) * 2) return y > 15 + s.noise(x, z, 3, 7) * 2.5 ? "snow_block" : mix(x, y, z, "andesite", "stone", "tuff");
			if (steep > 1.7) return mix(x, y, z, "stone", "andesite", "mossy_cobblestone");
			return s.noise(x, z, 7, 4) > 0.6 ? "moss_block" : "grass_block";
		}, (x, y, z) -> y < -13 ? fade((-y - 13) / 8.0, "stone", "andesite", "deepslate") : mix(x, y, z, "stone", "andesite", "stone", "diorite"));
		stream(half);
		List<double[][]> paths = new ArrayList<>();
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.05 * (i % 2 == 0 ? 1 : -1);
			paths.add(new double[][] {{p[0] * 1.05, p[1] * 1.05}, {p[0] * 0.72 - Math.sin(a) * bend, p[1] * 0.72 + Math.cos(a) * bend}, {p[0] * 0.45, p[1] * 0.45}, {Math.cos(a) * (half + 4), Math.sin(a) * (half + 4)}});
		}
		for (double[][] path : paths) trail(path, 1.5, "stone", "andesite", "gravel", "polished_andesite", "stone", "mossy_cobblestone");
		for (double[][] path : paths) for (double[] w : wet(path, 1.6)) bridge(w);
		pagoda(half);
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players;
			// A gate to walk through, and lanterns along the way.
			gate(p[0] * 0.74, p[1] * 0.74, a, 3, 6);
			for (double t = 0.36; t < 0.95; t += 0.2) for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(p[0] * t - Math.sin(a) * 3.4 * side), z = (int) Math.round(p[1] * t + Math.cos(a) * 3.4 * side);
				int y = s.floor(x, z);
				if (y < 0 || !s.solid(x, y - 1, z) || !s.empty(x, y, z) || Math.hypot(x, z) < half + 5) continue;
				stoneLantern(x, y, z);
				s.take(x, z, 1);
			}
		}
		places(half);
		trees(half);
		petals();
		bloom(0.4, 0.5, half + 3, r + 12, "pink_tulip", "allium", "azure_bluet", "lily_of_the_valley", "oxeye_daisy");
		s.glow(9, 4, 8);
	}

	private void stream(int half) {
		double[][] water = streamline(half + 6 + r * 0.08, 2);
		river(water, r < 30 ? 1.5 : 2, -1, "water", new String[] {"gravel", "sand", "clay"}, new String[] {"grass_block", "moss_block", "gravel", "grass_block", "stone"});
		s.disc(r, (x, z, d) -> {
			if ("water".equals(s.get(x, s.floor(x, z) - 1, z)) && s.empty(x, s.floor(x, z), z) && chance(0.09)) s.set(x, s.floor(x, z), z, "lily_pad");
		});
	}

	/** A red bridge with a round back. */
	private void bridge(double[] w) {
		hangingBridge(w[0], 0, w[1], w[2], 0, w[3], 1, -1.6, "mangrove", false);
		double length = Math.hypot(w[2] - w[0], w[3] - w[1]), dx = (w[2] - w[0]) / length, dz = (w[3] - w[1]) / length;
		for (int side : new int[] {-1, 1}) {
			double last = 99;
			for (double along = 0; along <= length; along += 0.5) {
				double t = along / length;
				int x = (int) Math.round(w[0] + dx * along - dz * side * 2), z = (int) Math.round(w[1] + dz * along + dx * side * 2), y = (int) Math.floor(1.6 * 4 * t * (1 - t) + 0.25);
				if (!s.empty(x, y, z)) continue;
				boolean post = along < 0.4 || along > length - 0.6 || Math.abs(along - length / 2) < 0.3;
				s.set(x, y - 1, z, RED);
				s.set(x, y, z, post ? RED : "mangrove_fence");
				if (post) s.set(x, y + 1, z, Math.abs(along - length / 2) < 0.3 ? "blackstone_wall" : "lantern");
				last = y;
			}
		}
	}

	/** A gate without doors: two posts and two beams, the upper one bent at the ends. */
	private void gate(double x, double z, double a, int half, int tall) {
		// It stands across the path, so along whichever axis is closest.
		boolean alongX = Math.abs(Math.sin(a)) > 0.707;
		int cx = (int) Math.round(x), cz = (int) Math.round(z), y = s.floor(cx, cz);
		Place p = new Place(cx, y, cz, alongX ? 0 : 1);
		for (int side : new int[] {-1, 1}) {
			int low = s.floor(p.atX(side * half, 0), p.atZ(side * half, 0)) - y;
			p.column(side * half, Math.min(-1, low - 1), tall, 0, RED);
			p.set(side * half, Math.max(0, low), 0, "polished_blackstone");
			for (int c : new int[] {-1, 1}) if (p.empty(side * half, Math.max(0, low), c)) p.set(side * half, Math.max(0, low), c, "blackstone_slab");
		}
		for (int w = -half - 1; w <= half + 1; w++) {
			p.set(w, tall - 2, 0, RED);
			p.set(w, tall, 0, RED);
			p.set(w, tall + 1, 0, "polished_blackstone");
			for (int c : new int[] {-1, 1}) p.set(w, tall + 1, c, "polished_blackstone_slab[type=bottom]");
		}
		for (int side : new int[] {-1, 1}) {
			p.set(side * (half + 2), tall, 0, under("red_nether_brick", side > 0 ? "west" : "east"));
			p.set(side * (half + 2), tall + 1, 0, "polished_blackstone");
			p.set(side * (half + 2), tall + 2, 0, "polished_blackstone_slab");
			p.set(side * (half + 3), tall + 2, 0, "polished_blackstone_slab");
			p.set(side, tall - 1, 0, "iron_chain[axis=y]");
			p.set(side * (half - 1), tall - 3, 0, "lantern[hanging=true]");
		}
		p.set(0, tall - 1, 0, "gold_block");
		s.take(p.atX(half, 0), p.atZ(half, 0), 1);
		s.take(p.atX(-half, 0), p.atZ(-half, 0), 1);
	}

	private void stoneLantern(int x, int y, int z) {
		s.set(x, y, z, "polished_andesite");
		s.set(x, y + 1, z, "stone_brick_wall");
		s.set(x, y + 2, z, "lantern");
		s.set(x, y + 3, z, "stone_brick_slab");
	}

	/** Three roofs above each other, on a stone foot with steps on all four sides. */
	private void pagoda(int half) {
		int foot = half + 3;
		s.box(-foot, -1, -foot, foot, 0, foot, (x, y, z) -> {
			boolean edge = Math.max(Math.abs(x), Math.abs(z)) == foot;
			return y == -1 ? "stone" : edge ? Math.min(Math.abs(x), Math.abs(z)) == foot ? "polished_andesite" : "stone_bricks" : (x + z & 1) == 0 ? "polished_andesite" : "smooth_stone";
		});
		s.disc(foot * 1.5, (x, z, d) -> {
			if (Math.max(Math.abs(x), Math.abs(z)) <= foot) {
				for (int y = 1; y < Sketch.CEILING; y++) s.clear(x, y, z);
				s.floor(x, z, 1);
			}
		});
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int x = -2; x <= 2; x++) {
				p.set(x, 0, foot, Math.abs(x) == 2 ? "polished_andesite" : stairs("stone_brick", "north"));
				if (Math.abs(x) == 2) p.set(x, 1, foot, "stone_brick_wall");
				if (Math.abs(x) == 2) p.set(x, 2, foot, "lantern");
			}
			for (int x = 4; x < foot; x++) for (int a : new int[] {-1, 1}) p.set(a * x, 1, foot, "mangrove_fence");
			p.set(foot, 1, foot, RED);
			p.set(foot, 2, foot, "lantern");
		}
		int y = 1, w = half;
		for (int tier = 0; tier < 3; tier++) {
			int tall = tier == 0 ? 5 : 3;
			tier(y, w, tall, tier);
			roof(y + tall, w, tier == 2);
			y += tall + 2;
			w--;
		}
		s.set(0, y, 0, "gold_block");
		s.set(0, y + 1, 0, "polished_blackstone");
		s.set(0, y + 2, 0, "gold_block");
		s.set(0, y + 3, 0, "lightning_rod[facing=up]");
		s.heart = 1;
		s.take(0, 0, foot + 2);
	}

	private void tier(int y, int w, int tall, int tier) {
		s.box(-w, y, -w, w, y + tall - 1, w, (x, up, z) -> {
			boolean ex = Math.abs(x) == w, ez = Math.abs(z) == w;
			if (!ex && !ez) return null;
			int along = ex ? z : x, level = up - y;
			if (ex && ez || Math.abs(along) == 2 && w > 2) return RED;
			if (level == tall - 1) return "mangrove_planks";
			// The ground floor is open on all sides.
			if (tier == 0) return Math.abs(along) < 2 ? null : level == 0 ? "stripped_dark_oak_log[axis=" + (ex ? "z" : "x") + "]" : level == 1 || level == 2 ? "white_stained_glass_pane" : "calcite";
			return level == 0 ? "calcite" : Math.abs(along) < 2 ? "yellow_stained_glass_pane" : "calcite";
		});
		if (tier == 0) {
			for (int a : new int[] {-1, 1}) for (int[] c : new int[][] {{a, 0}, {0, a}}) {
				// An altar with candles.
				s.set(c[0], y, c[1], "dark_oak_slab[type=top]");
				s.set(c[0], y + 1, c[1], "white_candle[candles=" + (2 + s.random.nextInt(3)) + ",lit=true]");
			}
			s.set(0, y, 0, "gold_block");
			s.set(0, y + 1, 0, "decorated_pot");
			for (int a : new int[] {-w + 1, w - 1}) for (int c : new int[] {-w + 1, w - 1}) s.set(a, y, c, "potted_cherry_sapling");
			s.set(0, y + tall - 1, 0, "bell[attachment=ceiling]");
		} else s.set(0, y + tall - 1, 0, "shroomlight");
		s.box(-w, y + tall, -w, w, y + tall, w, "dark_oak_planks");
	}

	/** Wide eaves that turn up at the corners. */
	private void roof(int y, int w, boolean last) {
		int out = w + 2;
		for (int x = -out; x <= out; x++) for (int z = -out; z <= out; z++) {
			int ax = Math.abs(x), az = Math.abs(z), far = Math.max(ax, az), corner = Math.min(ax, az);
			String in = facing(ax >= az ? -x : 0, ax >= az ? 0 : -z);
			if (far == out) {
				s.set(x, corner >= out - 1 ? y + 1 : y, z, corner >= out - 1 ? "dark_prismarine_slab" : "dark_prismarine_slab[type=top]");
				if (corner == out) s.set(x, y, z, "lantern[hanging=true]");
				if (corner == out - 1) s.set(x, y, z, "dark_prismarine_slab[type=top]");
			} else if (far == out - 1) s.set(x, y, z, stairs("dark_prismarine", in));
			else if (far == out - 2) {
				s.set(x, y, z, "dark_oak_planks");
				s.set(x, y + 1, z, stairs("dark_prismarine", in));
			} else {
				s.set(x, y + 1, z, "dark_prismarine");
				if (last) {
					int up = out - 2 - far;
					for (int k = 1; k <= up; k++) s.set(x, y + 1 + k, z, k == up ? far == 0 ? "gold_block" : stairs("dark_prismarine", in) : "dark_prismarine");
				}
			}
		}
	}

	/** A tea house, a garden of raked sand, and a grove of bamboo. */
	private void places(int half) {
		int made = 0;
		for (int i = 0; i < 60 && made < (r < 30 ? 2 : r < 50 ? 4 : 7); i++) {
			int kind = made % 3;
			double size = kind == 0 ? 5 : kind == 1 ? 5 : 4;
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(half + 9, r - 4));
			if (!s.free(p[0], p[1], size)) continue;
			int y = s.floor(p[0], p[1]);
			if (y < 0) continue;
			level(p[0], p[1], y, size);
			if (kind == 0) teaHouse(p[0], y, p[1]);
			else if (kind == 1) rakedSand(p[0], y, p[1]);
			else bamboo(p[0], p[1], size);
			s.take(p[0], p[1], size);
			made++;
		}
	}

	/** Flat ground for something to stand on, that joins the slopes around it. */
	private void level(int cx, int cz, int y, double size) {
		s.around(cx, cz, -1, size + 0.5, (x, z, d) -> {
			int was = s.floor(x, z);
			if (was < 0 || Math.hypot(x, z) > r) return;
			for (int up = Math.min(was, y) - 1; up < y; up++) s.set(x, up, z, up == y - 1 ? "grass_block" : "dirt");
			s.open(x, z, y);
			s.floor(x, z, y);
		});
	}

	private void teaHouse(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.box(-3, 0, -2, 3, 0, 2, (a, b, c) -> Math.abs(a) == 3 && Math.abs(c) == 2 ? "stripped_dark_oak_log" : Math.abs(a) == 3 || Math.abs(c) == 2 ? "dark_oak_slab[type=top]" : "bamboo_mosaic");
		for (int a : new int[] {-3, 0, 3}) for (int c : new int[] {-2, 2}) if (a != 0 || c < 0) p.column(a, 1, 3, c, "stripped_dark_oak_log");
		for (int a = -2; a <= 2; a++) if (a != 0) {
			p.set(a, 1, -2, "calcite");
			p.set(a, 2, -2, "white_stained_glass_pane");
			p.set(a, 3, -2, "calcite");
		}
		for (int c = -1; c <= 1; c++) {
			p.set(-3, 1, c, "white_stained_glass_pane");
			p.set(-3, 2, c, "white_stained_glass_pane");
			p.set(-3, 3, c, "calcite");
		}
		for (int row = 0; row < 3; row++) for (int a = -5 + row; a <= 5 - row; a++) for (int c = -4 + row; c <= 4 - row; c++) {
			boolean ex = Math.abs(a) == 5 - row, ez = Math.abs(c) == 4 - row;
			if (!ex && !ez && row < 2) continue;
			p.set(a, 4 + row, c, ex || ez ? stairs("deepslate_tile", ez ? c > 0 ? "north" : "south" : a > 0 ? "west" : "east") : "deepslate_tile_slab");
		}
		p.box(-3, 4, -2, 3, 4, 2, (a, b, c) -> "dark_oak_planks");
		p.set(0, 1, 0, "dark_oak_slab");
		p.set(0, 2, 0, "white_candle[candles=2,lit=true]");
		for (int a : new int[] {-1, 1}) p.set(a, 1, 0, "red_carpet");
		p.set(2, 1, -1, "potted_bamboo");
		p.set(0, 3, 0, "lantern[hanging=true]");
		p.set(0, -1, 3, "stone_bricks");
		p.set(0, 0, 3, "stone_brick_slab");
		s.floor(x, z, y + 1);
	}

	private void rakedSand(int x, int y, int z) {
		s.around(x, z, -1, 4.6, (a, c, d) -> {
			if (d > 3.8) {
				s.set(a, y, c, chance(0.75) ? "stone_brick_slab" : "mossy_cobblestone_slab");
				return;
			}
			double one = Math.hypot(a - x + 1.2, c - z + 0.8), two = Math.hypot(a - x - 1.8, c - z - 1.6);
			s.set(a, y - 1, c, Math.floorMod((int) Math.round(Math.min(one, two)), 2) == 0 ? "calcite" : "sand");
		});
		boulder(x - 1.2, y, z - 0.8, 1.2, 1.9, (a, b, c) -> mix(a, b, c, "stone", "andesite", "mossy_cobblestone"));
		boulder(x + 1.8, y, z + 1.6, 0.9, 0.8, (a, b, c) -> mix(a, b, c, "andesite", "tuff"));
	}

	private void bamboo(int x, int z, double size) {
		s.around(x, z, -1, size, (a, c, d) -> {
			int y = s.floor(a, c);
			if (!s.solid(a, y - 1, c) || !chance(0.34)) {
				if (s.solid(a, y - 1, c) && chance(0.5)) s.set(a, y - 1, c, "podzol");
				return;
			}
			int tall = 7 + s.random.nextInt(6);
			s.set(a, y - 1, c, "podzol");
			for (int up = 0; up < tall; up++) s.set(a, y + up, c, "bamboo[age=1,leaves=" + (up > tall - 3 ? "large" : up > tall - 5 ? "small" : "none") + "]");
		});
	}

	private void trees(int half) {
		s.spread(r < 30 ? 80 : 105, 2.8, half + 6, r - 1, (x, y, z) -> {
			if (y < 0) return;
			if (s.random.nextInt(9) == 0) boulder(x, y, z, 1.8, 1.5, (a, b, c) -> mix(a, b, c, "stone", "andesite", "mossy_cobblestone", "stone"));
			else tree(x, y, z, "cherry", between(7, 10.5), between(4, 5.6), 0.52, 6, 3);
		});
		for (int i = 0; i < r * 1.6; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y > 12 || !s.free(p[0], p[1], 2.6) || !"grass_block".equals(s.get(p[0], y - 1, p[1]))) continue;
			if (chance(0.72)) tree(p[0], y, p[1], "cherry", between(6, 9), between(3.2, 4.6), 0.55, 5, 3);
			else fir(p[0], y, p[1], 9 + s.random.nextInt(4), 2.8, "spruce", false);
			s.take(p[0], p[1], 2.8);
		}
	}

	/** What fell from the trees lies under them. */
	private void petals() {
		s.sprinkle(1, 0, r + 11, (x, y, z) -> {
			if (s.toStart(x, z) < 1.5) return;
			int over = 0;
			for (int up = 3; up < 14; up++) if (String.valueOf(s.get(x, y + up, z)).startsWith("cherry_leaves")) over++;
			String ground = Sketch.name(s.get(x, y - 1, z));
			if (!ground.equals("grass_block") && !ground.equals("moss_block")) return;
			if (chance(over > 0 ? 0.55 : 0.05)) s.set(x, y, z, "pink_petals[flower_amount=" + (1 + s.random.nextInt(4)) + ",facing=" + s.pick(NAMES) + "]");
		});
	}
}
