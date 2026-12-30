package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A forest of mushrooms as big as houses, some of them with a door. The best way through it is over their caps. */
final class MushroomMap extends Craft {
	/** One big mushroom: where it stands, how far its cap reaches, and how high the top of it is. */
	private record Cap(int x, int z, double wide, int top) {
	}

	/** What a kind of mushroom is made of. */
	private record Kind(String cap, String second, String dots, String gills, String glow) {
	}

	private static final Kind RED = new Kind("red_mushroom_block", "red_mushroom_block", "calcite", "mushroom_stem", "shroomlight");
	private static final Kind[] KINDS = {
		RED,
		new Kind("brown_mushroom_block", "brown_mushroom_block", "packed_mud", "mushroom_stem", "ochre_froglight"),
		new Kind("warped_wart_block", "cyan_terracotta", "verdant_froglight", "light_blue_terracotta", "verdant_froglight"),
		new Kind("purple_wool", "purple_terracotta", "pearlescent_froglight", "pink_terracotta", "pearlescent_froglight"),
		new Kind("orange_wool", "orange_terracotta", "yellow_wool", "white_terracotta", "ochre_froglight"),
	};
	private final List<Cap> caps = new ArrayList<>();
	private final int high;
	private final double crown;

	MushroomMap(Sketch s) {
		super(s);
		high = r < 30 ? 12 : 16;
		crown = r < 30 ? 7 : r < 50 ? 9.5 : 13;
	}

	void draw() {
		views(2.4);
		land((x, z, d) -> Math.max(0, (s.rough(x, z, 11, 191) + 0.22) * 3.6) * calm(x, z, 3, 9) * Sketch.smooth(d, 6, 11) + ridge(x, z, d, 9), (x, y, z, steep) -> {
			if (steep > 1.8) return mix(x, y, z, "dirt", "podzol", "mossy_cobblestone", "coarse_dirt");
			double n = s.noise(x, z, 7, 192);
			return n > 0.5 ? "podzol" : n < 0.05 ? "moss_block" : n < 0.2 ? "grass_block" : "mycelium";
		}, (x, y, z) -> y > -5 ? mix(x, y, z, "dirt", "coarse_dirt", "rooted_dirt", "dirt") : mix(x, y, z, "stone", "tuff", "dirt", "stone", "andesite"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.atan2(p[1], p[0]), bend = r * 0.04 * (i % 2 == 0 ? 1 : -1);
			trail(new double[][] {{p[0], p[1]}, {p[0] * 0.6 - Math.sin(a) * bend, p[1] * 0.6 + Math.cos(a) * bend}, {Math.cos(a) * 5, Math.sin(a) * 5}}, 1.4, "dirt_path", "coarse_dirt", "packed_mud", "dirt_path");
		}
		mother();
		ponds();
		houses();
		giants();
		ropes();
		slime();
		small();
		s.glow(8, 4, 10);
	}

	/** A round cap with a rim that curls down, dots on top and gills below. */
	private void cap(double cx, int top, double cz, double wide, double tall, Kind kind) {
		int reach = (int) Math.ceil(wide) + 1;
		double[][] dots = new double[(int) (wide * wide / 9) + 3][];
		for (int i = 0; i < dots.length; i++) {
			double a = i * 2.4 + s.random.nextDouble(), d = wide * 0.94 * Math.sqrt((i + 0.5) / dots.length);
			dots[i] = new double[] {cx + Math.cos(a) * d, cz + Math.sin(a) * d, between(0.5, wide > 7 ? 1.6 : 1.12)};
		}
		int gills = (int) Math.max(10, wide * 4);
		for (int x = (int) Math.floor(cx) - reach; x <= cx + reach; x++) for (int z = (int) Math.floor(cz) - reach; z <= cz + reach; z++) {
			double d = Math.hypot(x - cx, z - cz), t = d / (wide + s.noise(x, z, 4, 193) * wide * 0.06);
			if (t > 1) continue;
			double fall = tall * (1 - Math.sqrt(Math.max(0, 1 - Math.pow(t, 2.1))));
			int y = top - 1 - (int) Math.round(fall);
			double out = (d + 1) / wide, next = tall * (1 - Math.sqrt(Math.max(0, 1 - Math.pow(Math.min(1, out), 2.1))));
			int low = Math.min(y, top - (int) Math.round(next) - (t > 0.82 ? 1 : 0));
			boolean dot = false;
			for (double[] p : dots) dot |= Math.hypot(x - p[0], z - p[1]) < p[2];
			String skin = dot ? kind.dots : s.cloud(x, y, z, 3.5, 194) > 0.3 ? kind.second : kind.cap;
			for (int b = low; b <= y; b++) s.set(x, b, z, skin);
			if (s.floor(x, z) < y + 1) s.floor(x, z, y + 1);
			if (t > 0.9) continue;
			// Gills, from the stem to the rim.
			boolean blade = Math.floorMod((int) Math.floor((Math.atan2(z - cz, x - cx) + Math.PI) / Math.TAU * gills), 2) == 0;
			if (s.empty(x, low - 1, z)) s.set(x, low - 1, z, blade ? kind.gills : t > 0.3 && chance(0.05) ? kind.glow : kind.cap);
			if (blade && s.empty(x, low - 2, z) && t < 0.8) s.set(x, low - 2, z, kind.gills);
		}
	}

	/** A bent stem, thicker at the foot, with a torn skirt. */
	private void stem(double x, int y, double z, double top, double thick, double lean, double way) {
		double tx = x + Math.cos(way) * lean, tz = z + Math.sin(way) * lean;
		limb(new double[][] {{x, y - 1.4, z}, {x + (tx - x) * 0.2, y + (top - y) * 0.45, z + (tz - z) * 0.2}, {tx, top - 1, tz}}, thick * 1.25, thick * 0.92, "mushroom_stem");
		s.around((int) Math.round(x), (int) Math.round(z), -1, thick + 1.3, (a, c, d) -> {
			int f = s.floor(a, c);
			if (d > thick && chance(0.6) && s.empty(a, f, c) && s.solid(a, f - 1, c) && f < y + 3) s.set(a, f, c, chance(0.5) ? "mushroom_stem" : "calcite");
		});
		double t = 0.7, sy = y + (top - y) * t, sx = x + (tx - x) * t * 0.8, sz = z + (tz - z) * t * 0.8;
		for (int a = (int) (sx - thick - 3); a <= sx + thick + 3; a++) for (int c = (int) (sz - thick - 3); c <= sz + thick + 3; c++) {
			double d = Math.hypot(a - sx, c - sz);
			if (d > thick + 1.5 || d < thick - 0.3 || !s.empty(a, (int) sy, c)) continue;
			s.set(a, (int) sy, c, "calcite");
			if (d > thick + 0.7 && chance(0.7)) s.set(a, (int) sy - 1, c, "calcite");
		}
	}

	/** Shelves that grow around a stem, one a step higher than the other. */
	private void shelves(double x, int from, double z, int to, double thick, double start, double each) {
		int n = 0;
		for (int y = from; y < to; y++, n++) {
			double a = start + n * each;
			for (double out = thick; out <= thick + 1.9; out += 0.4) for (double off = -0.45; off <= 0.45; off += 0.15) {
				int px = (int) Math.round(x + Math.cos(a + off) * out), pz = (int) Math.round(z + Math.sin(a + off) * out);
				if (s.solid(px, y, pz)) continue;
				s.set(px, y, pz, n % 3 == 2 ? "orange_terracotta" : "brown_mushroom_block");
				for (int up = 1; up < 4; up++) if (!s.solid(px, y + up, pz) || String.valueOf(s.get(px, y + up, pz)).endsWith("mushroom_block")) s.clear(px, y + up, pz);
			}
		}
	}

	/** The oldest one, in the middle. Two ways wind up around it to the top. */
	private void mother() {
		double thick = r < 30 ? 2.5 : 3.3;
		for (int y = -2; y < high; y++) {
			double w = thick * (y < 3 ? 1 + 0.32 * Math.pow(1 - y / 3.0, 1.5) : 1);
			int fy = y;
			tower(0, 0, w, w, y, y, (x, b, z) -> s.cloud(x, fy, z, 3, 195) > 0.4 ? "calcite" : "mushroom_stem");
		}
		cap(0, high, 0, crown, r < 30 ? 3.4 : 4.6, RED);
		// It's hollow at the foot, and four doors lead in.
		for (int y = 0; y < 4; y++) for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
			boolean door = y < 3 && (Math.abs(x) <= (y < 2 ? 1 : 0) || Math.abs(z) <= (y < 2 ? 1 : 0));
			if (Math.hypot(x, z) < thick - 1 + (y == 3 ? -0.6 : 0) || door && Math.hypot(x, z) < thick + 2) s.clear(x, y, z);
		}
		s.disc(thick, (x, z, d) -> {
			s.set(x, -1, z, d < 0.8 ? "gold_block" : (x + z & 1) == 0 ? "stripped_oak_wood" : "oak_planks");
			s.floor(x, z, 0);
		});
		s.set(0, 3, 0, "shroomlight");
		shelves(0, 0, 0, high - 1, thick, 0.8, r < 30 ? 0.68 : 0.54);
		shelves(0, 0, 0, high - 1, thick, 0.8 + Math.PI, r < 30 ? 0.68 : 0.54);
		// Openings where the shelves reach the cap.
		for (double from : new double[] {0.8, 0.8 + Math.PI}) {
			double each = r < 30 ? 0.68 : 0.54;
			for (int k = high - 4; k <= high; k++) {
				double a = from + k * each;
				for (double out = thick + 0.2; out <= thick + 2.4; out += 0.4) for (double off = -0.4; off <= 0.4; off += 0.2) {
					int x = (int) Math.round(Math.cos(a + off) * out), z = (int) Math.round(Math.sin(a + off) * out);
					for (int y = Math.min(k, high - 1) + 1; y < high + 3; y++) s.clear(x, y, z);
					if (k >= high - 1) s.set(x, high - 1, z, "red_mushroom_block");
					s.floor(x, z, Math.min(k, high - 1) + 1);
				}
			}
		}
		for (int i = 0; i < 6; i++) {
			int[] p = s.polar(Math.TAU * i / 6 + 0.3, crown * 0.72);
			int y = high + 1;
			while (y > 5 && s.empty(p[0], y - 1, p[1])) y--;
			s.set(p[0], y, p[1], i % 2 == 0 ? "red_mushroom" : "lantern");
		}
		s.around(0, 0, thick + 2.6, crown - 1, (x, z, d) -> {
			if (!chance(0.05)) return;
			for (int y = high - 1; y > 4; y--) if (!s.empty(x, y, z) && s.empty(x, y - 1, z)) {
				int far = 1 + s.random.nextInt(3);
				for (int down = 1; down <= far; down++) s.set(x, y - down, z, down == far ? "lantern[hanging=true]" : "iron_chain");
				return;
			}
		});
		caps.add(new Cap(0, 0, crown, high));
		s.heart = high;
		s.take(0, 0, thick + 3);
	}

	private void ponds() {
		int want = r < 30 ? 1 : r < 50 ? 3 : 6;
		for (int i = 0, made = 0; i < 300 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(crown + 3, r - 5));
			double w = between(2.6, 4);
			if (!s.free(p[0], p[1], w + 1.5)) continue;
			pond(p[0], p[1], w, w * between(0.7, 1), Math.min(0, s.floor(p[0], p[1])), new String[] {"sea_lantern", "clay", "prismarine", "clay", "mud"}, new String[] {"moss_block", "podzol", "mycelium"});
			made++;
		}
	}

	/** Somebody lives here: a stem with a door, windows that glow, and smoke out of the cap. */
	private void houses() {
		int want = r < 30 ? 2 : r < 50 ? 5 : 9;
		for (int i = 0, made = 0; i < 900 && made < want; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(crown * 0.8 + 4, r - 4));
			if (!s.free(at[0], at[1], 4) || s.toLane(at[0], at[1]) < 4.8) continue;
			int y = s.floor(at[0], at[1]);
			Place p = new Place(at[0], y, at[1], lookIn(at[0], at[1]));
			s.around(at[0], at[1], -1, 4.4, (x, z, d) -> {
				if (s.toStart(x, z) < 2.5) return;
				s.open(x, z, y);
				for (int b = Math.min(s.floor(x, z), y) - 1; b < y; b++) s.set(x, b, z, b == y - 1 ? d < 2.2 ? "oak_planks" : "mycelium" : "dirt");
				s.floor(x, z, y);
			});
			for (int up = 0; up < 4; up++) {
				double w = up == 0 ? 3.2 : up == 1 ? 3 : 2.8;
				tube(at[0], at[1], w, 1.1, y + up, y + up, (x, b, z) -> "mushroom_stem");
			}
			for (int z = 2; z <= 4; z++) {
				p.clear(0, 0, z);
				p.clear(0, 1, z);
				p.clear(0, 0, -z);
				p.clear(0, 1, -z);
			}
			p.set(0, 2, 3, "stripped_oak_log[axis=x]");
			for (int side : new int[] {-1, 1}) {
				p.set(side, 2, 3, "stripped_oak_log[axis=x]");
				p.set(side * 3, 1, 0, "yellow_stained_glass_pane");
				p.set(side, 1, 4, side > 0 ? "lantern" : "potted_red_mushroom");
				p.set(side, 0, 4, "oak_slab[type=top]");
				p.set(side * 2, 1, 2, "yellow_stained_glass_pane");
			}
			Kind kind = KINDS[new int[] {0, 0, 1, 4, 3}[made % 5]];
			cap(at[0], y + 7, at[1], 4.6, 3, kind);
			caps.add(new Cap(at[0], at[1], 4.6, y + 7));
			p.column(2, 4, 8, -1, "bricks");
			p.set(2, 9, -1, "campfire");
			p.set(0, 3, 0, "lantern[hanging=true]");
			p.set(0, 4, 0, "mushroom_stem");
			p.set(-1, 0, -1, s.pick("crafting_table", "barrel[facing=up]", "bookshelf"));
			p.set(1, 0, 1, s.pick("red_carpet", "orange_carpet"));
			p.set(1, 0, -1, "red_bed[facing=west,part=foot]");
			p.set(0, 0, -1, "red_carpet");
			p.set(1, 0, -1, "barrel[facing=up]");
			s.take(at[0], at[1], 4.4);
			made++;
		}
	}

	private void giants() {
		int want = r < 30 ? 6 : r < 50 ? 14 : 32;
		for (int i = 0, made = 0; i < 3000 && made < want; i++) {
			double d = between(crown * 0.7 + 3, r - 2.5);
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, d);
			boolean large = made % 3 != 2;
			double wide = large ? between(4.6, 6.6) : between(2.8, 4);
			int y = s.floor(p[0], p[1]);
			if (y > 3 || !s.free(p[0], p[1], 2) || s.toLane(p[0], p[1]) < wide * 0.75) continue;
			int top = 0;
			boolean room = false;
			for (int attempt = 0; attempt < 6 && !room; attempt++) {
				top = y + (large ? 7 + s.random.nextInt(7) : 5 + s.random.nextInt(5));
				top = Math.min(top, high - 2);
				room = true;
				for (Cap c : caps) {
					double far = Math.hypot(c.x - p[0], c.z - p[1]);
					if (far < c.wide + wide + 0.5 && (Math.abs(c.top - top) < 5 || far < Math.max(c.wide, wide) * 0.9)) room = false;
				}
			}
			if (!room) continue;
			Kind kind = KINDS[Math.floorMod((int) Math.floor((s.noise(p[0], p[1], 14, 196) + 1) * 6) + made % 2, KINDS.length)];
			double way = between(0, Math.TAU), lean = large ? between(0, 1.6) : between(0, 0.9), thick = large ? between(1, 1.5) : 0.62;
			stem(p[0], y, p[1], top - 1.5, thick, lean, way);
			double tx = p[0] + Math.cos(way) * lean, tz = p[1] + Math.sin(way) * lean;
			cap(tx, top, tz, wide, wide * between(0.42, 0.6), kind);
			if (large && made % 2 == 0) shelves(p[0], y, p[1], top - (int) (wide * 0.3) - 2, thick, way + Math.PI, 0.85);
			caps.add(new Cap((int) Math.round(tx), (int) Math.round(tz), wide, top));
			s.take(p[0], p[1], thick + 2);
			made++;
		}
		for (int i = 0; i < r * 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 9.5));
			int y = s.floor(p[0], p[1]);
			if (y > 10 || !s.free(p[0], p[1], 3)) continue;
			double wide = between(3, 5.4);
			int top = y + 6 + s.random.nextInt(9);
			stem(p[0], y, p[1], top - 1.5, between(0.6, 1.2), 0.5, 0);
			cap(p[0], top, p[1], wide, wide * between(0.4, 0.7), KINDS[s.random.nextInt(KINDS.length)]);
			s.take(p[0], p[1], 3.6);
		}
	}

	/** Ropes between caps that are too far apart to jump. */
	private void ropes() {
		int made = 0;
		for (int i = 0; i < caps.size(); i++) for (int k = i + 1; k < caps.size(); k++) {
			Cap a = caps.get(i), b = caps.get(k);
			double far = Math.hypot(a.x - b.x, a.z - b.z), gap = far - (a.wide + b.wide) * 0.8;
			if (gap < 2.5 || gap > 9 || Math.abs(a.top - b.top) > gap * 0.45 + 1 || made > r / 5) continue;
			double dx = (b.x - a.x) / far, dz = (b.z - a.z) / far, ax = a.x + dx * a.wide * 0.74, az = a.z + dz * a.wide * 0.74, bx = b.x - dx * b.wide * 0.74, bz = b.z - dz * b.wide * 0.74;
			int ya = top(ax, az, a.top), yb = top(bx, bz, b.top);
			if (Math.abs(ya - yb) > gap * 0.5) continue;
			hangingBridge(ax, ya, az, bx, yb, bz, 0, 0.5, "oak", true);
			made++;
		}
	}

	private int top(double x, double z, int from) {
		int y = from + 1;
		while (y > from - 6 && s.empty((int) Math.round(x), y - 1, (int) Math.round(z))) y--;
		return y;
	}

	/** Whoever jumps on it flies right back up. */
	private void slime() {
		int want = r < 30 ? 4 : r < 50 ? 9 : 18;
		for (int i = 0, made = 0; i < 600 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(crown * 0.6, r - 3));
			if (!s.free(p[0], p[1], 1.8)) continue;
			int y = s.floor(p[0], p[1]);
			if (!s.solid(p[0], y - 1, p[1])) continue;
			s.around(p[0], p[1], -1, 2.2, (x, z, d) -> {
				int f = s.floor(x, z);
				if (Math.abs(f - y) > 1 || !s.solid(x, f - 1, z)) return;
				if (d < 1.6) {
					s.set(x, f - 1, z, "slime_block");
					s.set(x, f - 2, z, "verdant_froglight");
				} else if (chance(0.5)) s.set(x, f - 1, z, "moss_block");
			});
			s.take(p[0], p[1], 2.4);
			made++;
		}
	}

	private void small() {
		s.spread(24, 1, crown * 0.5, r + 1, (x, y, z) -> {
			// Not on anyone's roof.
			if (y < 0 || y > 3 || !String.valueOf(s.get(x, y - 1, z)).matches("mycelium|podzol|moss_block|grass_block")) return;
			switch (s.random.nextInt(5)) {
				case 0 -> boulder(x, y, z, 1.2, 1, (a, b, c) -> mix(a, b, c, "mossy_cobblestone", "moss_block", "mossy_cobblestone"));
				case 1 -> {
					// Three little ones in a row.
					for (int i = 0; i < 3; i++) {
						int px = x + i - 1, pz = z + s.random.nextInt(3) - 1, f = s.floor(px, pz), tall = 1 + s.random.nextInt(3);
						if (!s.empty(px, f, pz) || !s.solid(px, f - 1, pz)) continue;
						for (int up = 0; up < tall; up++) s.set(px, f + up, pz, "mushroom_stem");
						String cap = s.pick("red_mushroom_block", "brown_mushroom_block", "shroomlight");
						s.set(px, f + tall, pz, cap);
						if (tall > 1) for (int[] side : SIDES) s.add(px + side[0], f + tall, pz + side[1], cap);
					}
				}
				case 2 -> shrub(x, y, z, between(1, 1.6), "azalea", "flowering_azalea");
				default -> {
					for (int i = 0; i < 5; i++) {
						int px = x + s.random.nextInt(4) - 2, pz = z + s.random.nextInt(4) - 2, f = s.floor(px, pz);
						if (s.empty(px, f, pz) && s.solid(px, f - 1, pz)) s.set(px, f, pz, s.pick("red_mushroom", "brown_mushroom", "warped_fungus", "crimson_fungus", "firefly_bush"));
					}
				}
			}
		});
		s.sprinkle(0.2, 4, r + 11, (x, y, z) -> {
			String ground = Sketch.name(s.get(x, y - 1, z));
			if (s.toStart(x, z) < 2) return;
			if (ground.equals("mycelium")) {
				if (chance(0.5)) s.set(x, y, z, s.pick("red_mushroom", "brown_mushroom", "warped_roots", "crimson_roots", "nether_sprouts", "warped_roots"));
			} else if (ground.equals("moss_block") || ground.equals("podzol")) s.set(x, y, z, s.pick("moss_carpet", "fern", "pink_petals[flower_amount=3]", "short_grass"));
		});
		bloom(0.4, 0.5, 4, r + 11, "allium", "blue_orchid", "pink_tulip", "oxeye_daisy");
	}
}
