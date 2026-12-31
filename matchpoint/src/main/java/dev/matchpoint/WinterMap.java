package dev.matchpoint;

/** A village in the snow on the evening before the holidays: a round rink, the big tree, and a train that just came in. */
final class WinterMap extends Site {
	private static final Tones ROOF = Tones.of("deepslate_tiles");
	private final Houses houses;
	private final Mason mason;
	private final double rink;
	/** Where the train stands. */
	private final int rails;

	WinterMap(Sketch s) {
		super(s);
		houses = new Houses(s);
		mason = new Mason(s);
		rink = r < 30 ? 7.5 : 10.5 * m;
		rails = (int) Math.round(r * 0.56);
	}

	private double hill(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), north = 0.5 - 0.5 * Math.sin(a);
		double edge = r * 0.94 + s.noise(x, z, 12, 120) * 3, rim = Math.max(0, d - edge) * (0.35 + north * 0.6) * Sketch.smooth(Math.abs(z - rails), 3.5, 7);
		return Math.min(11, rim * calm(x, z)) * Sketch.smooth(Math.abs(z - rails), 2.5, 4);
	}

	@Override
	void draw() {
		s.bottom = -4;
		dunes(r + 13, this::hill, "snow_block", "snow", "stone");
		coast(r + 8, r + 13, "stone");
		lanes();
		ice();
		tree();
		if (r >= 30) station();
		village();
		roofs();
		lamps();
		wood();
		snow();
	}

	/** Snow on every roof, thinner where it's steep. */
	private void roofs() {
		java.util.Map<Long, Integer> tops = new java.util.HashMap<>();
		s.disc(r + 10, (x, z, d) -> {
			for (int y = 26; y > 3; y--) {
				String at = s.get(x, y, z);
				if (at == null || at.equals("light") || at.startsWith("light[")) continue;
				// A few bare places, where the chimney keeps it warm or it slid off.
				if (at.startsWith("deepslate_tile") && s.noise(x, z, 3.6, 170) < 0.52) tops.put(key(x, z), y);
				break;
			}
		});
		tops.forEach((at, y) -> {
			int x = (int) (at >> 32), z = at.intValue();
			s.set(x, y + 1, z, "snow_block");
		});
		// Half of the way up to the next step, so it lies there like a blanket.
		tops.forEach((at, y) -> {
			int x = (int) (at >> 32), z = at.intValue(), up = 0;
			for (int[] side : SIDES) up = Math.max(up, tops.getOrDefault(key(x + side[0], z + side[1]), y) - y);
			s.add(x, y + 2, z, "snow[layers=" + (up > 0 ? 4 + Math.floorMod(x * 3 + z * 5, 2) : 1 + Math.floorMod(x + z * 3, 3)) + "]");
		});
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xffffffffL;
	}

	/** Heaps from the shovel, a fort for a fight with snowballs, and what people left outside. */
	private void snow() {
		int[] n = {0};
		fill(r - 1, (int) Math.round(13 * k * k), 3.4, 5.8, (x, y, z, room) -> {
			switch (n[0]++ % 5) {
				case 0 -> {
					heap(x, z, 3.2 * m, 2.2);
					heap(x + 3 * m, z + 1, 2.2 * m, 1.2);
				}
				case 1, 3 -> heap(x, z, 2.6 * m, 1.7);
				case 2 -> {
					// Wood for the winter, under a little roof of snow.
					boolean along = Tones.grain(x, 4, z) > 0.5;
					for (int i = -1; i <= 1; i++) for (int h = 0; h < 2; h++) s.set(x + (along ? i : 0), y + h, z + (along ? 0 : i), "spruce_log[axis=" + (along ? "z" : "x") + "]");
					for (int i = -1; i <= 1; i++) s.set(x + (along ? i : 0), y + 2, z + (along ? 0 : i), "snow[layers=" + (3 + i) + "]");
				}
				default -> {
					// A sled.
					for (int i = 0; i < 3; i++) s.set(x + i, y, z, "spruce_slab");
					s.set(x - 1, y, z, "spruce_stairs[facing=west]");
					s.set(x + 1, y + 1, z, n[0] % 2 == 0 ? "red_carpet" : "green_carpet");
					heap(x + 1, z + 3, 1.8 * m, 1.1);
				}
			}
		}, "snow_block");
	}

	/** Snow in a soft heap, as smooth as it gets. */
	private void heap(double cx, double cz, double wide, double high) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide + 1, (x, z, d) -> {
			double up = high * (1 - Sketch.smooth(far(x - cx, z - cz) + s.noise(x, z, 3, 125) * 0.6, wide * 0.15, wide));
			int y = s.floor(x, z);
			if (up < 0.1 || !s.solid(x, y - 1, z) || s.solid(x, y, z) || s.toStart(x, z) < 3) return;
			int full = (int) up, layers = (int) Math.round((up - full) * 8);
			for (int h = 0; h < full; h++) s.set(x, y + h, z, "snow_block");
			if (layers > 0 && layers < 8) s.set(x, y + full, z, "snow[layers=" + layers + "]");
		});
	}

	/** Somebody swept these. */
	private void lanes() {
		Forms.Flat[] ways = {(x, z) -> Math.abs(far(x, z) - rink - 3) - 1.8, way(1.6, new double[] {rink + 3, 0}, new double[] {r * 0.55, r * 0.06}, new double[] {r * 0.86, -r * 0.04}), way(1.6, new double[] {-rink - 3, 0}, new double[] {-r * 0.55, -r * 0.05}, new double[] {-r * 0.86, r * 0.05}), way(1.6, new double[] {0, rink + 3}, new double[] {0, rails - 3}),
			way(1.4, new double[] {rink * 0.8, -rink * 0.9}, new double[] {r * 0.42, -r * 0.5}, new double[] {r * 0.55, -r * 0.62}), way(1.4, new double[] {-rink * 0.8, -rink * 0.9}, new double[] {-r * 0.42, -r * 0.5}, new double[] {-r * 0.55, -r * 0.62})};
		s.disc(r + 2, (x, z, d) -> {
			double at = 9;
			for (Forms.Flat w : ways) at = Math.min(at, w.at(x, z));
			at += s.noise(x, z, 3, 122) * 0.7;
			if (at > 0) return;
			int y = s.floor(x, z);
			if (y > 1) return;
			for (int b = 0; b < 3; b++) s.clear(x, b, z);
			s.set(x, -1, z, s.noise(x, z, 4, 123) > 0.3 ? "andesite" : "stone_bricks");
			s.floor(x, z, 0);
		});
	}

	/** The rink, and a little stage for a band in the middle of it. */
	private void ice() {
		s.disc(rink + 1.2, (x, z, d) -> {
			for (int b = 0; b < 3; b++) s.clear(x, b, z);
			boolean rim = d > rink, open = Math.min(Math.abs(x), Math.abs(z)) < 2;
			s.set(x, -1, z, rim ? "spruce_planks" : Math.abs(d - rink * 0.66) < 0.5 ? "blue_ice" : "packed_ice");
			if (rim && !open) s.set(x, 0, z, "spruce_slab");
			s.floor(x, z, 0);
		});
		double wide = r < 30 ? 2.9 : 3.6;
		for (int i = 0; i < 2; i++) {
			double w = wide + 1 - i, h = i * 0.5;
			sculpt.make(Forms.drum(0, -2, 0, h, w, w), -6, 0, -6, 6, 1, 6, (x, y, z, up, in) -> "spruce_planks");
		}
		s.disc(wide + 0.4, (x, z, d) -> {
			s.set(x, 0, z, d < 1.2 ? "dark_oak_planks" : "spruce_planks");
			s.floor(x, z, 1);
		});
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			int x = (int) Math.round(Math.cos(a) * (wide - 0.2)), z = (int) Math.round(Math.sin(a) * (wide - 0.2));
			s.column(x, 1, 4, z, "spruce_fence");
		}
		sculpt.make(Forms.turned(0, 0, 4.6, 8.4, h -> (wide + 1.2) * Math.pow(1 - (h - 4.6) / 4, 0.85)), -6, 5, -6, 6, 9, 6, (x, y, z, up, in) -> up < 0 || y < 5.6 && far(x, z) > wide ? "spruce_planks" : "snow_block");
		s.set(0, 9, 0, "gold_block");
		s.set(0, 4, 0, "lantern[hanging=true]");
		s.heart = 1;
	}

	/** The biggest one they could find, with lights that wind around it from top to bottom. */
	private void tree() {
		double x = 0, z = -rink - 7.5 * m - 2, high = r < 30 ? 18 : Math.min(30, 25 * m), wide = high * 0.31;
		int y = s.floor((int) x, (int) z);
		s.around(0, (int) z, -1, wide * 0.5, (a, b, d) -> s.floor(a, b, y));
		trees.fir(x, y, z, high, wide, false, "spruce", "spruce", "spruce");
		// The lights sit on whatever branch is there.
		int turns = 6;
		String[] balls = {"shroomlight", "red_concrete", "shroomlight", "gold_block"};
		int n = 0;
		for (double t = 0.12; t < 0.95; t += 2.6 / (Math.TAU * turns * (wide * (1 - t) + 1))) {
			double a = t * turns * Math.TAU, h = y + high * (0.14 + t * 0.82);
			for (double d = wide + 1; d > 0; d -= 0.4) {
				int px = (int) Math.round(x + Math.cos(a) * d), pz = (int) Math.round(z + Math.sin(a) * d), py = (int) Math.round(h);
				if (!String.valueOf(s.get(px, py, pz)).contains("leaves")) continue;
				s.set(px, py, pz, balls[n++ % balls.length]);
				break;
			}
		}
		int top = (int) Math.round(y + high + 1);
		for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0, 2}}) s.set((int) x + d[0], top + 1 + d[1], (int) Math.round(z), d[0] == 0 && d[1] == 0 ? "ochre_froglight" : "gold_block");
		// Presents.
		for (int[] p : new int[][] {{-3, 5, 0}, {-2, 5, 1}, {3, 5, 1}, {4, 4, 0}, {-5, 3, 1}}) {
			int px = p[0], pz = (int) z + p[1], py = s.floor(px, pz);
			s.clear(px, py, pz);
			s.set(px, Math.min(py, 0), pz, p[2] == 0 ? "red_concrete" : "white_concrete");
		}
	}

	/** A track through the snow, a platform, and a steam engine with its wagons. */
	private void station() {
		int out = (int) Math.sqrt((r + 12.0) * (r + 12) - rails * rails);
		for (int x = -out; x <= out; x++) for (int z = rails - 2; z <= rails + 2; z++) {
			for (int b = 0; b < 5; b++) s.clear(x, b, z);
			boolean rail = Math.abs(z - rails) == 1;
			s.set(x, -1, z, rail ? "polished_deepslate" : Math.floorMod(x, 2) == 0 ? "spruce_planks" : "gravel");
			s.floor(x, z, 0);
		}
		int from = (int) Math.round(-r * 0.42);
		// The platform is as high as the floor of the wagons.
		int p0 = -(int) (r * 0.3), p1 = (int) (r * 0.3);
		for (int x = p0; x <= p1; x++) for (int z = rails - 6; z <= rails - 3; z++) {
			for (int b = 0; b < 4; b++) s.clear(x, b, z);
			s.set(x, -1, z, "stone_bricks");
			s.set(x, 0, z, z == rails - 3 ? "polished_andesite" : "stone_bricks");
			if (z == rails - 6 && Math.abs(x) < 4) s.set(x, 0, z, "stone_brick_stairs[facing=south]");
			s.floor(x, z, 1);
		}
		for (int x : new int[] {p0, p1}) for (int z = rails - 5; z <= rails - 3; z++) s.set(x, 0, z, "stone_brick_stairs[facing=" + (x < 0 ? "east" : "west") + "]");
		// A roof over it on a row of posts.
		for (int x = p0 + 2; x <= p1 - 2; x++) {
			for (int z = rails - 7; z <= rails - 3; z++) {
				int h = z == rails - 5 ? 6 : z == rails - 4 || z == rails - 6 ? 5 : 5;
				boolean edge = x == p0 + 2 || x == p1 - 2;
				s.set(x, h, z, z == rails - 7 || z == rails - 3 ? "spruce_slab" : z == rails - 5 ? "spruce_slab" : edge ? "spruce_planks" : "spruce_planks");
				if (z > rails - 7 && z < rails - 3) s.set(x, h + 1, z, "snow[layers=" + (z == rails - 5 ? 1 : 4) + "]");
			}
			if (Math.floorMod(x - p0 - 2, 5) == 1) {
				s.column(x, 1, 5, rails - 5, "stripped_spruce_log");
				s.set(x, 4, rails - 6, "lantern[hanging=true]");
				s.set(x, 4, rails - 4, "lantern[hanging=true]");
				s.set(x, 5, rails - 6, "spruce_planks");
				s.set(x, 5, rails - 4, "spruce_planks");
			}
		}
		engine(from - 1);
		for (int i = 0; i < 3; i++) wagon(from + 7 + i * 11, 9);
	}

	/** It stands with its nose to the west. */
	private void engine(int x) {
		double z = rails, y = -0.5;
		String black = "polished_blackstone", red = "mangrove_planks";
		sculpt.make(Forms.box(x, y + 1.6, z, 5, 0.5, 1.6, 0), x - 6, 0, z - 3, x + 6, 2, z + 3, (a, b, c, up, in) -> black, true, false);
		// The boiler, with brass around it.
		sculpt.make((a, b, c) -> Math.max(Forms.len(b - y - 3.7, c - z) - 1.75, Math.max(x - 5.4 - a, a - x - 2)), x - 6, 1, z - 3, x + 3, 6, z + 3, (a, b, c, up, in) -> a == x - 3 || a == x + 1 ? "gold_block" : black, true, false);
		sculpt.make(Forms.turned(x - 3.6, z, 4.4, 8, h -> h < 6.6 ? 0.55 : 0.6 + (h - 6.6) * 0.75), x - 6, 4, z - 3, x, 8, z + 3, (a, b, c, up, in) -> black, true, false);
		sculpt.make(Forms.drum(x - 0.5, 4.4, z, 6, 0.9, 0.7), x - 3, 4, z - 2, x + 2, 6, z + 2, (a, b, c, up, in) -> "gold_block", true, false);
		for (int a = x + 2; a <= x + 5; a++) for (int c = (int) z - 2; c <= z + 2; c++) for (int b = 1; b < 7; b++) {
			boolean ea = a == x + 2 || a == x + 5, ec = Math.abs(c - z) == 2;
			if (b == 6) s.set(a, b, c, "polished_blackstone");
			else if (b == 1 || (ea || ec) && !(b > 3 && b < 5 && !(ea && ec)) && !(ec && b > 1 && (a == x + 3 || a == x + 4) && b < 4)) s.set(a, b, c, red);
		}
		for (double wx : new double[] {x - 4, x - 1.5, x + 1}) for (int sgn : new int[] {-1, 1}) sculpt.make((a, b, c) -> Math.max(Forms.len(a - wx, b - y - 1.1) - 1.15, Math.abs(c - z - sgn * 2) - 0.5), wx - 2, 0, z - 3, wx + 2, 2, z + 3, (a, b, c, up, in) -> red, true, false);
		s.set(x - 6, 4, (int) z, "ochre_froglight");
		for (int c = (int) z - 1; c <= z + 1; c++) s.set(x - 6, 0, c, red);
	}

	/** Red with a light band under a dark roof, on wheels with red spokes. Its doors are open on both sides. */
	private void wagon(int x, int len) {
		int z = rails;
		for (int a = x; a < x + len; a++) for (int c = z - 2; c <= z + 2; c++) {
			boolean ea = a == x || a == x + len - 1, ec = Math.abs(c - z) == 2;
			int door = x + len / 2;
			s.set(a, 0, c, "polished_blackstone");
			boolean open = ec && a == door || ea && c == z, frame = ec && Math.abs(a - door) == 1;
			for (int b = 1; b < 5; b++) {
				if (!ea && !ec || open && b < 3) s.clear(a, b, c);
				else s.set(a, b, c, frame || open || b == 4 || ec && ea ? "stripped_dark_oak_wood" : b == 1 || ea || (a - x) % 3 == 0 ? "mangrove_planks" : "orange_stained_glass");
			}
			s.set(a, 5, c, "polished_blackstone");
			if (!ec) s.set(a, 6, c, ea ? "polished_blackstone_slab" : "snow_block");
			if (c == z && !ea) s.set(a, 7, c, "snow[layers=3]");
			s.floor(a, c, 1);
		}
		// The roof sticks out on both sides, with snow on its edge.
		for (int a = x - 1; a <= x + len; a++) for (int c = z - 3; c <= z + 3; c++) if (s.empty(a, 5, c)) s.set(a, 5, c, "polished_blackstone_slab");
		for (int a : new int[] {x + 2, x + len - 3}) for (int sgn : new int[] {-1, 1}) {
			if (s.solid(a, 0, z + sgn * 3)) continue;
			double wx = a;
			sculpt.make((px, py, pz) -> Math.max(Forms.len(px - wx, py - 0.4) - 1.35, Math.abs(pz - z - sgn * 3) - 0.5), a - 2, 0, z - 4, a + 2, 2, z + 4, (px, py, pz, up, in) -> px == wx && py == 0 ? "gold_block" : "polished_blackstone", false, true);
		}
		// Between two wagons.
		s.set(x - 1, 0, z, "polished_blackstone_slab");
		s.light(x + 2, 3, z, 11);
		s.light(x + len - 3, 3, z, 11);
	}

	/** Three ways to build: logs over white plaster with a balcony, a low cabin, and a tall one on a foot of stone. */
	private Houses.Style style(int kind) {
		Houses.Style st = new Houses.Style();
		st.base = "cobblestone";
		st.wall = kind == 0 ? "calcite" : kind == 1 ? "spruce_planks" : "cobblestone";
		st.post = kind == 0 ? "calcite" : "cobblestone";
		st.beam = "dark_oak_planks";
		st.logs = kind == 2 ? "stripped_spruce_log" : "spruce_log";
		st.from = kind == 1 ? 0 : 1;
		st.frame = false;
		st.trim = "dark_oak_planks";
		st.floor = "spruce_planks";
		st.roof = ROOF;
		st.bend = Mason.STRAIGHT;
		st.pitch = kind == 2 ? 1.0 : 0.72;
		st.out = kind == 2 ? 1.4 : 2;
		st.shutter = kind == 1 ? null : "dark_oak";
		st.glass = "orange_stained_glass_pane";
		st.balcony = kind != 1;
		return st;
	}

	private void village() {
		// Around the rink first, then further up between the trees. What kind, how wide, how deep, how high.
		double[][] at = {{-0.42, 0.52, 4, 8, 2, 0}, {-2.72, 0.52, 3, 8, 3, 2}, {0.38, 0.5, 3, 6, 2, 2}, {2.76, 0.5, 4, 6, 1, 1}, {-1.02, 0.68, 3, 6, 3, 2}, {-2.12, 0.68, 4, 8, 2, 0}, {-0.3, 1.0, 4, 8, 1, 1}, {-0.75, 1.08, 3, 6, 2, 0}, {-1.57, 1.0, 5, 8, 2, 0}, {-2.4, 1.08, 4, 6, 1, 1}, {-2.84, 1.0, 3, 6, 2, 2}, {0.3, 1.02, 3, 6, 2, 0}, {2.84, 1.02, 3, 6, 2, 0}, {-1.2, 1.12, 4, 6, 1, 1}, {-1.95, 1.12, 3, 6, 2, 2}};
		int n = 0;
		for (double[] h : at) {
			int half = (int) h[2], deep = (int) h[3], kind = (int) h[5];
			if (r < 30 && h[1] < 0.9) continue;
			Mason.Plot found = null;
			// A bit to the left or to the right if somebody starts there.
			for (double off = 0; off < 0.34 && found == null; off += 0.03) for (int sgn : new int[] {1, -1}) {
				double a = h[0] + sgn * off;
				int x = (int) Math.round(Math.cos(a) * r * h[1]), z = (int) Math.round(Math.sin(a) * r * h[1]);
				int turn = Math.abs(x) > Math.abs(z) * 1.1 ? x > 0 ? 1 : 3 : z > 0 ? 2 : 0, y = s.floor(x, z);
				Mason.Plot p = new Mason.Plot(s, x, y, z, turn);
				if (found == null && Math.abs(z - rails) > deep + 4 && land(x, z) && land(p.wx(0, deep), p.wz(0, deep)) && houses.free(p, half, deep, 1)) found = p;
			}
			if (found == null) continue;
			houses.level(found, half, deep, "cobblestone", "snow_block");
			houses.build(found, half, deep, (int) h[4], kind != 1, style(kind));
			houses.chimney(found, half - 1, deep - 2, (int) h[4] * Houses.FLOOR, (int) h[4] * Houses.FLOOR + (kind == 1 ? 3 : 5), "bricks");
			// Wood for the winter, against the wall, and a lamp next to the door.
			int side = n % 2 == 0 ? half + 1 : -half - 1;
			for (int v = 2; v < 6; v++) for (int y = 0; y < (v == 2 ? 1 : 2); y++) found.add(side, y, v, "spruce_log[axis=x]");
			if ((int) h[4] > 1 && kind == 2) found.add(n % 2 == 0 ? 2 : -2, 2, -1, "lantern[hanging=true]");
			n++;
		}
		market();
	}

	/** Small huts around the ice, with striped cloth in front, and someone made of snow. */
	private void market() {
		if (r < 30) return;
		int count = 7, put = 0;
		for (int i = 0; i < 28 && put < count; i++) {
			double a = Math.PI * 0.13 + Math.TAU * i / 28, d = rink + 6.6;
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d), turn = Math.abs(x) > Math.abs(z) ? x > 0 ? 1 : 3 : z > 0 ? 2 : 0;
			Mason.Plot p = new Mason.Plot(s, x, 0, z, turn);
			boolean free = true;
			for (int u = -3; u <= 3; u++) for (int v = -1; v <= 3; v++) {
				int wx = p.wx(u, v), wz = p.wz(u, v);
				free &= s.toStart(wx, wz) > 2.6 && s.empty(wx, 1, wz) && s.empty(wx, 3, wz) && s.floor(wx, wz) <= 1 && Math.abs(wz - rails) > 8 && !(v > 0 && "stone_bricks".equals(s.get(wx, -1, wz)) && Math.min(Math.abs(wx), Math.abs(wz)) < 3);
			}
			if (!free) continue;
			String cloth = put++ % 2 == 0 ? "red_wool" : "green_wool";
			for (int u = -2; u <= 2; u++) for (int v = 0; v <= 2; v++) {
				for (int h = 0; h < 4; h++) p.clear(u, h, v);
				p.set(u, -1, v, "spruce_planks");
				boolean side = Math.abs(u) == 2;
				if (side || v == 2) {
					p.set(u, 0, v, "spruce_planks");
					p.set(u, 1, v, side && v != 2 ? null : "spruce_planks");
					p.set(u, 2, v, side && v == 0 ? "spruce_fence" : v == 2 || side ? "spruce_planks" : null);
					if (side && v != 2) p.set(u, 1, v, "spruce_fence");
				} else if (v == 0) p.set(u, 0, v, u == 0 ? "barrel[facing=up]" : "spruce_slab[type=top]");
				p.set(u, 3, v, v == 0 ? (u & 1) == 0 ? cloth : "white_wool" : "spruce_slab");
				if (v > 0) p.set(u, 3, v, "snow_block");
			}
			for (int u = -2; u <= 2; u++) p.set(u, 2, -1, (u & 1) == 0 ? cloth : "white_wool");
			p.set(0, 2, 1, "lantern[hanging=true]");
			p.set(1, 1, 0, "candle[candles=3,lit=true]");
			i += 2;
		}
		for (double a : new double[] {1.95, -0.62}) {
			int x = (int) Math.round(Math.cos(a) * (rink + 9.5)), z = (int) Math.round(Math.sin(a) * (rink + 9.5)), y = s.floor(x, z);
			if (s.toStart(x, z) < 3 || !s.empty(x, y + 1, z) || Math.abs(z - rails) < 8) continue;
			sculpt.make(Forms.all(Forms.ball(x, y + 0.6, z, 1.5), Forms.ball(x, y + 2.6, z, 1.05)), x - 3, y, z - 3, x + 3, y + 5, z + 3, (p, h, q, up, in) -> "snow_block", true, false);
			s.set(x, y + 4, z, "carved_pumpkin[facing=" + facing(-x, -z) + "]");
			for (int sgn : new int[] {-1, 1}) s.add(x + (Math.abs(x) < Math.abs(z) ? sgn * 2 : 0), y + 2, z + (Math.abs(x) < Math.abs(z) ? 0 : sgn * 2), "dark_oak_fence");
		}
	}

	private void lamps() {
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			lamp((int) Math.round(Math.cos(a) * (rink + 5.4)), (int) Math.round(Math.sin(a) * (rink + 5.4)));
		}
		for (int sgn : new int[] {-1, 1}) for (double d : new double[] {0.6, 0.8}) lamp((int) Math.round(sgn * r * d), (int) Math.round(-sgn * r * 0.0 + 3));
	}

	private void lamp(int x, int z) {
		int y = s.floor(x, z);
		if (!s.empty(x, y + 1, z) || s.toStart(x, z) < 2.5 || y > 2) return;
		// Never in front of a door.
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (s.solid(x + dx, y + 1, z + dz)) return;
		s.clear(x, y, z);
		s.column(x, y - (s.solid(x, y - 1, z) ? 0 : 1), y + 2, z, "polished_blackstone_wall");
		s.set(x, y + 3, z, "lantern");
	}

	/** A dense wood on the far side of the tracks, and thinner everywhere else. */
	private void wood() {
		int put = 0;
		for (int i = 0; i < 420 && put < 85 * k; i++) {
			double a = i * 2.39996, d = Forms.mix(r * 0.78, r + 11, Math.sqrt((i * 37 % 100) / 100.0)), x = Math.cos(a) * d, z = Math.sin(a) * d;
			boolean south = z > rails + 5;
			int px = (int) Math.round(x), pz = (int) Math.round(z), y = s.floor(px, pz);
			if (!south && (d < r * 0.93 || s.noise(x, z, 13, 124) < 0.05) || Math.abs(z - rails) < 6 || s.toStart(px, pz) < 4.6 || !land(x, z)) continue;
			boolean free = true;
			for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int b = y + 2; b < y + 7; b++) free &= s.empty(px + dx, b, pz + dz);
			if (!free) continue;
			put++;
			trees.fir(x, y, z, any(8, 17) * m, any(2.5, 3.6) * m, true, "spruce", "spruce", "spruce");
		}
	}
}
