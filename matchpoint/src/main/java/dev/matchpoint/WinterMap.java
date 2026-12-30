package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A village in the snow: warm windows, a market, an ice rink, a small train, and a tree full of lights in the middle. */
final class WinterMap extends Craft {
	private static final String LAMP = "lantern[hanging=true]", GREEN = "spruce_leaves[persistent=true]";
	private static final String[] BALLS = {"red_concrete", "gold_block", "light_blue_concrete", "red_concrete", "magenta_concrete", "shroomlight"};

	WinterMap(Sketch s) {
		super(s);
	}

	void draw() {
		views(2.6);
		int square = r < 30 ? 9 : 11;
		double back = -Math.PI / 2 + 0.3;
		int[] peak = s.polar(back, r + 8), other = s.polar(back + 1.15, r + 9);
		land((x, z, d) -> {
			double hills = (s.rough(x, z, 14, 1) + 0.25) * 3.2 * Sketch.smooth(d, square + 5, square + 13) * calm(x, z, 3.5, 10) * (1 - Sketch.smooth(d, r - 3, r) * 0.5);
			double a = 21 * Math.pow(Math.max(0, 1 - Math.hypot(x - peak[0], z - peak[1]) / 21), 1.25), b = 14 * Math.pow(Math.max(0, 1 - Math.hypot(x - other[0], z - other[1]) / 16), 1.2);
			return Math.max(Math.max(0, hills) + ridge(x, z, d, 6), Math.max(a, b) * Sketch.smooth(d, r - 0.5, r + 4) + s.noise(x, z, 3, 8) * (d > r + 2 ? 0.8 : 0));
		}, (x, y, z, steep) -> steep > 2.2 ? mix(x, y, z, "stone", "andesite", "tuff") : "snow_block",
			(x, y, z) -> y < -13 ? fade((-y - 13) / 8.0, "stone", "andesite", "deepslate") : mix(x, y, z, "stone", "andesite", "stone", "diorite"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.05 * (i % 2 == 0 ? 1 : -1);
			trail(new double[][] {{p[0] * 1.06, p[1] * 1.06}, {p[0] * 0.7 - Math.sin(a) * bend, p[1] * 0.7 + Math.cos(a) * bend}, {p[0] * 0.25, p[1] * 0.25}}, 1.6, "stone_bricks", "cobblestone", "andesite", "gravel", "stone_bricks", "snow_block");
		}
		square(square);
		greatTree(square);
		rink();
		if (r >= 34) train();
		village(square);
		market(square);
		lamps(square);
		woods();
		snowmen();
		s.glow(8, 4, 9);
		frost();
	}

	private void square(int size) {
		s.disc(size + 0.4, (x, z, d) -> {
			s.open(x, z, 0);
			s.set(x, -1, z, d > size - 1 ? "polished_andesite" : Math.abs(d - size * 0.6) < 0.6 ? "polished_diorite" : mix(x, 0, z, "stone_bricks", "cobblestone", "stone_bricks", "andesite", "cracked_stone_bricks"));
			s.set(x, -2, z, "stone");
			s.floor(x, z, 0);
		});
	}

	/** So big that there's room inside of its trunk. */
	private void greatTree(int size) {
		int tall = r < 30 ? 20 : 23, first = 6;
		double wide = r < 30 ? 6.2 : 7.4;
		s.around(0, 0, -1, 3.4, (x, z, d) -> {
			for (int y = 0; y < first + 2; y++) {
				boolean open = Math.min(Math.abs(x), Math.abs(z)) < 1.1 && y < 4;
				if (d <= 1.7 && y < first) continue;
				if (d > 1.7 && (d <= 2.9 || y == 0 && d <= 3.4) && !open) s.set(x, y, z, "spruce_wood");
				else if (d <= 1.7) s.set(x, y, z, "spruce_wood");
			}
		});
		s.set(0, first - 1, 0, LAMP);
		for (int up = first; up <= tall; up++) {
			double t = (double) (up - first) / (tall - first + 1);
			int skirt = Math.floorMod(tall - up, 4);
			double w = wide * Math.pow(1 - t, 0.92) * (skirt == 0 ? 0.62 : skirt == 1 ? 0.8 : skirt == 2 ? 0.96 : 1.12) + 0.4;
			int fy = up;
			s.disc(w + 0.5, (x, z, d) -> {
				double ragged = Math.cos((angle(x, z) + fy * 0.7) * 9) * 0.35;
				if (d <= w + ragged) s.add(x, fy, z, GREEN);
			});
		}
		s.column(0, first, tall - 1, 0, "spruce_log");
		// Balls and lights in a spiral, on the tips where everyone sees them.
		int n = 0;
		for (double a = 0; a < Math.TAU * 6.5; a += 0.34) {
			double t = a / (Math.TAU * 6.5);
			int y = first + (int) Math.round(t * (tall - first - 2));
			for (double out = wide * 1.3; out > 0.6; out -= 0.3) {
				int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out);
				if (s.empty(x, y, z)) continue;
				if (!s.get(x, y, z).startsWith("spruce_leaves")) break;
				s.set(x, y, z, BALLS[n++ % BALLS.length]);
				break;
			}
		}
		s.disc(wide + 1, (x, z, d) -> {
			if (d > 3 && s.empty(x, first - 1, z) && !s.empty(x, first, z) && chance(0.2)) s.set(x, first - 1, z, LAMP);
		});
		for (int[] side : SIDES) s.set(side[0], tall + 2, side[1], "gold_block");
		s.set(0, tall + 1, 0, "gold_block");
		s.set(0, tall + 2, 0, "sea_lantern");
		s.set(0, tall + 3, 0, "gold_block");
		// Presents.
		for (int i = 0; i < 12; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 12 + 0.13, 5.2);
			if (Math.min(Math.abs(p[0]), Math.abs(p[1])) < 2) continue;
			present(p[0], p[1], i);
		}
		s.heart = 0;
		s.take(0, 0, 7);
	}

	private void present(int x, int z, int kind) {
		int y = s.floor(x, z);
		String[] paper = {"red", "green", "white", "blue", "purple"}, ribbon = {"yellow", "red", "red", "white", "yellow"};
		int k = Math.floorMod(kind, paper.length);
		if (kind % 3 == 0) {
			for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int up = 0; up < 2; up++) s.set(x + a, y + up, z + b, up == 1 && a == 0 ? ribbon[k] + "_wool" : paper[k] + "_wool");
			s.set(x, y + 2, z, ribbon[k] + "_carpet");
		} else {
			s.set(x, y, z, paper[k] + "_wool");
			s.set(x, y + 1, z, ribbon[k] + "_carpet");
		}
	}

	/** Smooth ice in an oval with a low fence, and someone's hockey goals. */
	private void rink() {
		double wide = r < 30 ? 6 : r < 50 ? 8 : 10, deep = wide * 0.68;
		int[] best = spot(wide + 1, r * 0.42, r - wide - 1.5);
		if (best == null) return;
		int cx = best[0], cz = best[1];
		flat(cx, cz, wide + 1.6, 0);
		s.around(cx, cz, -1, wide + 2, (x, z, d) -> {
			double e = Math.sqrt(Math.pow((x - cx) / wide, 2) + Math.pow((z - cz) / deep, 2));
			if (e > 1.16) return;
			s.set(x, -1, z, e > 1 ? "polished_andesite" : Math.abs(x - cx) == 0 && e < 0.95 ? "red_stained_glass" : mix(x, 0, z, "packed_ice", "ice", "packed_ice", "ice"));
			if (e <= 1) s.set(x, -2, z, "blue_ice");
			if (e > 1 && Math.min(Math.abs(x - cx), Math.abs(z - cz)) > 1) s.set(x, 0, z, "spruce_fence");
		});
		for (int side : new int[] {-1, 1}) {
			int x = cx + side * (int) Math.round(wide * 0.78);
			for (int z = -1; z <= 1; z += 2) s.set(x, 0, cz + z, "red_concrete");
			for (int z = -1; z <= 1; z++) s.set(x, 1, cz + z, "iron_bars");
		}
		s.take(cx, cz, wide + 1.8);
	}

	/** Somewhere nothing stands yet, or null. */
	private int[] spot(double size, double from, double to) {
		for (int i = 0; i < 400; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(from, Math.max(from + 0.1, to)));
			if (s.free(p[0], p[1], size * (i < 250 ? 1 : 0.85))) return p;
		}
		return null;
	}

	/** Level ground at this height that joins the hills around it. */
	private void flat(int cx, int cz, double size, int y) {
		s.around(cx, cz, -1, size, (x, z, d) -> {
			int was = s.floor(x, z);
			if (Math.hypot(x, z) > r) return;
			for (int up = Math.min(was, y) - 2; up < y; up++) s.set(x, up, z, up == y - 1 ? "snow_block" : "dirt");
			s.open(x, z, y);
			s.floor(x, z, y);
		});
	}

	/** An engine and two wagons in a small station. The wagons are open, and the roof of the platform can be climbed. */
	private void train() {
		int[] at = null;
		for (int i = 0; i < 300 && at == null; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r - 6.5);
			if (Math.min(Math.abs(p[0]), Math.abs(p[1])) < r * 0.45 && s.free(p[0], p[1], 5.5)) at = p;
		}
		if (at == null) return;
		int look = lookIn(at[0], at[1]);
		flat(at[0], at[1], 9.5, 0);
		Place p = new Place(at[0], 0, at[1], look);
		for (int x = -11; x <= 11; x++) for (int z = -3; z <= 0; z++) {
			if (Math.hypot(p.atX(x, z), p.atZ(x, z)) > r + 1) continue;
			for (int y = 0; y < 8; y++) p.clear(x, y, z);
			p.set(x, -1, z, z == -2 || z == 0 ? "light_gray_concrete" : (x & 1) == 0 ? "spruce_planks" : "gravel");
			p.set(x, -2, z, "gravel");
			s.floor(p.atX(x, z), p.atZ(x, z), 0);
		}
		// The engine.
		p.box(5, 0, -2, 9, 0, 0, (x, y, z) -> z == -1 ? "black_concrete" : x == 5 || x == 7 || x == 9 ? "red_concrete" : "polished_blackstone");
		p.box(5, 1, -2, 9, 2, 0, (x, y, z) -> x == 9 && z == -1 && y == 1 ? "gold_block" : y == 2 && z != -1 ? "polished_blackstone_slab" : (x & 1) == 0 && y == 1 ? "gold_block" : "black_concrete");
		p.set(8, 3, -1, "black_concrete");
		p.set(8, 4, -1, "blackstone_wall");
		p.set(8, 5, -1, "campfire");
		p.set(10, 0, -1, stairs("polished_blackstone", "west"));
		p.set(6, 3, -1, "gold_block");
		p.box(2, 0, -2, 4, 4, 0, (x, y, z) -> y == 0 ? "red_concrete" : y == 4 ? "black_concrete" : x == 4 || z == -2 && x == 2 || z == 0 && x == 2 ? "red_concrete" : z == -2 ? "glass_pane" : null);
		for (int car = 0; car < 2; car++) {
			int from = -3 - car * 5;
			String color = car == 0 ? "green" : "blue";
			int c = car;
			p.box(from, 0, -2, from + 3, 4, 0, (x, y, z) -> {
				if (y == 0) return z == -1 ? "spruce_planks" : (x - from) % 3 == 0 ? "polished_blackstone" : color + "_concrete";
				if (y == 4) return c == 0 ? "spruce_slab" : null;
				boolean corner = (x == from || x == from + 3) && z != -1;
				if (corner) return y < 4 && (c == 0 || y < 2) ? "gold_block" : null;
				return z != -1 && y == 1 && (x != from + 1 || z != 0) ? color + "_concrete" : z == -2 && y > 1 && c == 0 ? "glass_pane" : null;
			});
			p.set(from + 4, 0, -1, "iron_chain[axis=x]");
			if (car == 1) for (int x = from + 1; x < from + 3; x++) p.set(x, 1, -1, x % 2 == 0 ? "red_wool" : "white_wool");
		}
		// The platform.
		p.box(-6, 0, 1, 6, 0, 4, (x, y, z) -> z == 1 ? "yellow_concrete" : z == 4 || Math.abs(x) == 6 ? "stone_bricks" : "spruce_planks");
		p.floor(-6, 1, 6, 4, 1);
		for (int x = -3; x <= 3; x++) p.set(x, 0, 5, stairs("stone_brick", "north"));
		for (int x : new int[] {-5, 0, 5}) {
			p.column(x, 1, 4, 3, "stripped_spruce_log");
			p.set(x, 3, 2, under("spruce", "south"));
		}
		for (int x = -6; x <= 6; x++) for (int z = 1; z <= 4; z++) p.set(x, 5, z, z == 1 ? "spruce_slab" : z == 4 ? "spruce_slab" : "spruce_planks");
		for (int x : new int[] {-3, 3}) p.set(x, 4, 3, LAMP);
		p.set(-4, 1, 3, stairs("spruce", "north"));
		p.set(-3, 1, 3, stairs("spruce", "north"));
		p.set(4, 1, 3, "chest[facing=south]");
		p.set(4, 2, 3, "red_carpet");
		s.take(at[0], at[1], 9);
	}

	private void village(int square) {
		Look[] looks = {
			new Look("spruce", new String[] {"stone_bricks", "cobblestone", "stone_bricks"}, new String[] {"white_terracotta", "calcite"}, "smooth_quartz", "spruce", "dark_oak"),
			new Look("dark_oak", new String[] {"bricks", "bricks", "granite"}, new String[] {"spruce_planks", "stripped_spruce_wood"}, "smooth_quartz", "dark_oak", "spruce"),
			new Look("oak", new String[] {"cobblestone", "andesite", "cobblestone"}, new String[] {"red_terracotta", "terracotta"}, "smooth_quartz", "spruce", "spruce")
		};
		int most = r < 30 ? 4 : r < 50 ? 8 : 14, made = 0;
		for (int i = 0; i < 260 && made < most; i++) {
			boolean tall = made % 3 != 2;
			int w = 2 + s.random.nextInt(r < 30 ? 1 : 2), d = 2 + (made + i) % 2;
			double size = Math.max(w, d) + 2.6;
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(square + size + 1, r - size + 1));
			if (!s.free(p[0], p[1], size)) continue;
			int y = Math.max(0, s.floor(p[0], p[1]));
			flat(p[0], p[1], size + 0.3, y);
			house(new Place(p[0], y, p[1], lookIn(p[0], p[1])), w, d, tall, looks[made % looks.length]);
			wreath(new Place(p[0], y, p[1], lookIn(p[0], p[1])), d, tall);
			s.take(p[0], p[1], size);
			made++;
		}
	}

	/** Green around the door, and colored lamps along the front. */
	private void wreath(Place p, int d, boolean tall) {
		for (int side : new int[] {-1, 1}) {
			p.add(side, 2, d + 1, GREEN);
			if (p.empty(side * 2, 0, d + 1)) p.set(side * 2, 0, d + 1, "potted_spruce_sapling");
		}
		if (tall) p.add(0, 3, d + 2, "redstone_lamp[lit=true]");
	}

	private void market(int square) {
		int made = 0, most = r < 30 ? 4 : 7;
		for (int i = 0; i < 120 && made < most; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(square - 1.8, square + 5));
			if (!s.free(p[0], p[1], 2.5)) continue;
			int y = s.floor(p[0], p[1]);
			flat(p[0], p[1], 3, y);
			stall(new Place(p[0], y, p[1], lookIn(p[0], p[1])), made);
			s.take(p[0], p[1], 2.7);
			made++;
		}
	}

	private void stall(Place p, int kind) {
		String color = kind % 2 == 0 ? "red" : "green";
		p.box(-2, -1, -1, 2, -1, 1, "spruce_planks");
		for (int x : new int[] {-2, 2}) for (int z : new int[] {-1, 1}) p.column(x, 0, 2, z, "spruce_fence");
		p.box(-1, 0, 1, 1, 0, 1, (x, y, z) -> x == 0 ? "barrel[facing=up]" : "spruce_planks");
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) p.set(x, z == 2 || z == -2 ? 3 : 4, z, (x & 1) == 0 ? color + "_wool" : "white_wool");
		p.set(0, 3, 0, LAMP);
		switch (kind % 4) {
			case 0 -> {
				p.set(-1, 1, 1, "cake");
				p.set(1, 1, 1, "red_candle[candles=3,lit=true]");
				p.set(-1, 0, -1, "smoker[facing=south,lit=true]");
			}
			case 1 -> {
				p.set(-1, 1, 1, "potted_spruce_sapling");
				p.set(1, 1, 1, "potted_red_tulip");
				p.set(1, 0, -1, "red_wool");
				p.set(1, 1, -1, "yellow_carpet");
			}
			case 2 -> {
				p.set(-1, 0, -1, "cauldron");
				p.set(1, 1, 1, "white_candle[candles=4,lit=true]");
				p.set(1, 0, -1, "barrel[facing=south]");
			}
			default -> {
				p.set(-1, 0, -1, "bookshelf");
				p.set(1, 0, -1, "note_block");
				p.set(-1, 1, 1, "decorated_pot");
			}
		}
	}

	/** Lamp posts around the square, with green garlands and lights between them. */
	private void lamps(int square) {
		int posts = 10;
		List<int[]> all = new ArrayList<>();
		for (int i = 0; i < posts; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / posts, square + 0.6);
			all.add(p);
			if (s.toLane(p[0], p[1]) < 0) {
				s.set(p[0], 6, p[1], "spruce_planks");
				continue;
			}
			int y = Math.min(1, s.floor(p[0], p[1]));
			s.set(p[0], y, p[1], "polished_andesite");
			s.column(p[0], y + 1, 5, p[1], "spruce_fence");
			s.set(p[0], 6, p[1], "spruce_planks");
			s.set(p[0], 7, p[1], "lantern");
			s.take(p[0], p[1], 0.8);
		}
		for (int i = 0; i < posts; i++) {
			int[] a = all.get(i), b = all.get((i + 1) % posts);
			int[] n = {0};
			cord(a[0], 6, a[1], b[0], 6, b[1], 1.1, (x, y, z) -> {
				if (!s.empty(x, y, z)) return;
				s.set(x, y, z, GREEN);
				if (n[0]++ % 2 == 1 && s.empty(x, y - 1, z)) s.set(x, y - 1, z, LAMP);
			});
		}
	}

	private void woods() {
		s.spread(r < 30 ? 90 : 120, 2.4, 13, r - 1, (x, y, z) -> {
			if (y < 0) return;
			if (s.random.nextInt(6) == 0) boulder(x, y, z, 1.5, 1.2, (a, b, c) -> b > y ? "snow_block" : mix(a, b, c, "stone", "andesite"));
			else fir(x, y, z, 7 + s.random.nextInt(5), between(2.4, 3.3), "spruce", false);
		});
		for (int i = 0; i < r * 2.4; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.4, r + 10.5));
			int y = s.floor(p[0], p[1]);
			if (y > 11 || !s.free(p[0], p[1], 1.9) || !s.solid(p[0], y - 1, p[1])) continue;
			fir(p[0], y, p[1], 8 + s.random.nextInt(6), between(2.4, 3.4), "spruce", false);
			s.take(p[0], p[1], 2.1);
		}
	}

	private void snowmen() {
		s.spread(230, 1.6, 10, r - 2, (x, y, z) -> {
			if (!s.solid(x, y - 1, z)) return;
			if (chance(0.62)) {
				s.set(x, y, z, "snow_block");
				s.set(x, y + 1, z, "snow_block");
				s.set(x, y + 2, z, "carved_pumpkin[facing=" + facing(-x, -z) + "]");
				if (chance(0.5)) s.set(x, y + 3, z, "black_carpet");
			} else {
				// A sled with something on it.
				s.set(x, y, z, "spruce_slab");
				s.set(x + 1, y, z, stairs("spruce", "east"));
				s.set(x - 1, y, z, "spruce_slab");
				if (s.empty(x, y + 1, z)) s.set(x, y + 1, z, s.pick("red", "green") + "_carpet");
			}
		});
	}

	/** Snow on top of everything that lies open to the sky, and never on a path. */
	private void frost() {
		s.disc(r + 13, (x, z, d) -> {
			for (int y = Sketch.CEILING + 4; y > -3; y--) {
				String under = s.get(x, y - 1, z);
				if (under == null || under.startsWith("light[")) continue;
				String name = Sketch.name(under);
				boolean leaves = name.endsWith("_leaves"), roof = name.endsWith("_wool") || name.endsWith("_planks") || name.endsWith("spruce_wood");
				if (y - 1 >= s.floor(x, z) && (leaves || roof && Sketch.full(under)) && s.empty(x, y, z) && chance(leaves ? 0.8 : 0.9)) s.set(x, y, z, "snow[layers=" + (1 + s.random.nextInt(leaves ? 3 : 2)) + "]");
				else if (y - 1 < s.floor(x, z) && (name.equals("snow_block")) && s.empty(x, y, z) && s.toStart(x, z) > 2 && chance(0.1)) s.set(x, y, z, chance(0.06) ? "fern" : "snow[layers=1]");
				return;
			}
		});
	}
}
