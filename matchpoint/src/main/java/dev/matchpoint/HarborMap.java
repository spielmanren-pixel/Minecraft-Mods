package dev.matchpoint;

/** A round bay with one way out to the sea. A big ship lies in the middle of it, and white houses climb up behind the quay. */
final class HarborMap extends Site {
	private static final Tones ROCK = Tones.of("tuff", "andesite", "stone", "stone");
	private final double bay, mouth, gate;
	private Ships ship;

	HarborMap(Sketch s) {
		super(s);
		bay = r * 0.63;
		mouth = 5.5 * m;
		// The way out is to the south, between two people.
		double best = Math.PI / 2, most = -1;
		for (double a = Math.PI / 2 - 0.5; a <= Math.PI / 2 + 0.5; a += 0.02) {
			double free = Math.min(9, s.toStart((int) Math.round(Math.cos(a) * s.startRadius), (int) Math.round(Math.sin(a) * s.startRadius))) - Math.abs(a - Math.PI / 2) * 3;
			if (free > most) {
				most = free;
				best = a;
			}
		}
		gate = best;
	}

	/** Less than nothing over water: in the bay, in its mouth, and outside. */
	private double sea(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), in = d - bay * (1 + 0.05 * Math.sin(a * 3 + 1) + 0.04 * Math.sin(a * 5)) + s.noise(x, z, 9, 60) * 1.6;
		// The quay to the north is straight.
		in = Math.max(in, -z - bay * 0.8);
		double along = Math.cos(gate) * x + Math.sin(gate) * z, off = Math.abs(-Math.sin(gate) * x + Math.cos(gate) * z), out = Math.max(off - mouth - Math.max(0, d - r * 0.9) * 0.6 + s.noise(x, z, 6, 61), -along);
		double coast = r + 6 + Math.sin(a * 4 + 2) * 1.5 + s.noise(x, z, 9, 62) * 2 - d;
		if (z < 0) coast += Sketch.smooth(-z, 0, r * 0.4) * 14;
		return Math.max(Math.min(in, Math.min(out, coast)), 3.2 - s.toStart((int) Math.round(x), (int) Math.round(z)));
	}

	/** Where the street begins, and the two streets above it. */
	private int row(int i) {
		int first = (int) Math.round(-bay * 0.8) - 8, second = r > 44 ? Math.min(first - 7, (int) Math.round(-s.startRadius) - 5) : first - 7;
		return i == 0 ? first : i == 1 ? second : second - 11;
	}

	/** How far the town reaches to both sides on each of its streets. */
	private double reach(int i) {
		return r * (i == 0 ? 0.74 : i == 1 ? 0.72 : 0.52);
	}

	private double hill(double x, double z) {
		double up = 0, wave = s.noise(x, z, 9, 63) * 2;
		for (int i = 1; i < 3; i++) {
			double side = Math.abs(x) - reach(i) - 2, back = row(i) + 0.5 - z;
			up += 5 * (side <= 0 ? back > 0 ? 1 : 0 : Sketch.smooth(back - side * 0.4 + wave, 0, 2.5) * Sketch.smooth(r * 0.55 - side, 0, r * 0.3));
		}
		double cape = 0;
		for (int sgn : new int[] {-1, 1}) {
			double a = gate + sgn * (mouth + 7.5 * m) / r, d = far(x - Math.cos(a) * r * 1.02, z - Math.sin(a) * r * 1.02);
			cape = Math.max(cape, (sgn < 0 ? 5 : 3) * (1 - Sketch.smooth(d + s.noise(x, z, 5, 64), 4.2 * m, 5.4 * m)));
		}
		return Math.max(up, cape) * calm(x, z);
	}

	@Override
	void draw() {
		s.bottom = -8;
		terrain(r + 13, this::hill, (x, y, z) -> z < -r * 0.45 + s.noise(x, z, 9, 65) * 5 ? "grass_block" : "sand", ROCK, (x, y, z) -> z < -r * 0.45 ? "stone" : "sandstone");
		water(r + 13, (x, z) -> sea(x, z), -1, 5, "sand");
		quay();
		shore();
		walls();
		double length = r < 30 ? 26 : Math.min(60, bay * 1.62);
		Ships.Look look = new Ships.Look();
		ship = new Ships(s, new Ships.Berth(0, -1, r < 30 ? 0 : -1, Math.PI / 2, 0, 0), look, length);
		ship.draw();
		ship.floors();
		s.heart = s.floor(0, 0);
		piers();
		town();
		lighthouse();
		small();
		plants();
		beach();
	}

	/** What the sea and the sailors left on the sand. */
	private void beach() {
		int[] n = {0};
		fill(r - 1, (int) Math.round(9 * k * k), 3.6, 8, (x, y, z, room) -> {
			switch (n[0]++ % 6) {
				case 0 -> {
					// An anchor that leans on its arm.
					if (s.toStart(x, z) < 6) return;
					double a = any(0, 3), c = Math.cos(a), q = Math.sin(a);
					double[][] shaft = {{x - c * 2.2, y - 0.4, z - q * 2.2, 0.62}, {x + c * 2.4, y + 4.8, z + q * 2.4, 0.55}};
					trees.wood(shaft, "polished_deepslate");
					trees.wood(new double[][] {{x + c * 1.7 - q * 1.7, y + 4, z + q * 1.7 + c * 1.7, 0.45}, {x + c * 1.7 + q * 1.7, y + 4, z + q * 1.7 - c * 1.7, 0.45}}, "stripped_dark_oak_wood");
					for (int sgn : new int[] {-1, 1}) trees.wood(Forms.curve(new double[][] {{x - c * 2.2, y - 0.2, z - q * 2.2, 0.6}, {x - c * 2 - q * sgn * 1.7, y, z - q * 2 + c * sgn * 1.7, 0.55}, {x - c * 0.9 - q * sgn * 2.8, y + 1.5, z - q * 0.9 + c * sgn * 2.8, 0.5}}, 4), "polished_deepslate");
				}
				case 1, 4 -> {
					drift(x, z, 4.2 * m, 0.5, "short_dry_grass", "tall_dry_grass", "short_dry_grass");
					rocks.outcrop(x, y - 0.8, z, 1.4 * m, 1.5 * m, ROCK);
				}
				case 2 -> {
					// Barrels that rolled off a boat, and one that broke.
					s.set(x, y, z, "barrel[facing=up]");
					s.set(x, y + 1, z, "barrel[facing=up]");
					s.set(x + 1, y, z, "barrel[facing=north]");
					s.set(x, y, z + 1, "barrel[facing=up]");
					s.set(x - 2, y, z + 2, "barrel[facing=east]");
					s.set(x + 1, y + 1, z, "lantern");
				}
				case 3 -> {
					// Somebody dug here, and found what they were looking for.
					s.around(x, z, -1, 2.2, (px, pz, d) -> {
						if (s.floor(px, pz) != y || !on(px, pz, "sand")) return;
						s.clear(px, y - 1, pz);
						s.set(px, y - 2, pz, "sandstone");
						s.floor(px, pz, y - 1);
					});
					s.set(x, y - 1, z, "chest[facing=" + facing(-x, -z) + "]");
					s.set(x + 1, y - 1, z, "gold_block");
					heap(x + 3, z + 1);
				}
				default -> {
					// A fire between two logs.
					s.set(x, y, z, "campfire[lit=true]");
					for (int i = -1; i <= 1; i++) {
						s.set(x + i, y, z + 2, "stripped_spruce_log[axis=x]");
						s.set(x + 2, y, z - 1 + i, "stripped_spruce_log[axis=z]");
					}
				}
			}
		}, "sand");
	}

	private void heap(int x, int z) {
		s.around(x, z, -1, 1.6, (px, pz, d) -> {
			int y = s.floor(px, pz);
			if (s.toStart(px, pz) < 3 || !on(px, pz, "sand")) return;
			s.set(px, y, pz, d < 0.8 ? "sand" : "smooth_sandstone_slab");
		});
	}

	/** Stone where the ships land, and a street behind it. */
	private void quay() {
		int z0 = (int) Math.round(-bay * 0.8);
		s.disc(r + 1, (x, z, d) -> {
			double in = sea(x, z);
			if (z > z0 + 2 || z < z0 - 7 || in <= 0 || s.floor(x, z) != 0) return;
			boolean edge = sea(x, z + 1) <= 0 || sea(x + 1, z) <= 0 || sea(x - 1, z) <= 0;
			s.set(x, -1, z, edge ? "polished_andesite" : s.noise(x, z, 6, 66) > 0.3 ? "andesite" : "stone_bricks");
			if (edge) for (int y = -2; y > -7; y--) s.set(x, y, z, "stone_bricks");
		});
	}

	/** The beach goes down to the water, so that everybody gets out again, and the quay has ladders. */
	private void shore() {
		s.disc(r + 13, (x, z, d) -> {
			double in = sea(x, z);
			if (in < 0 || s.floor(x, z) != 0) return;
			if (in < 2.2 + s.noise(x, z, 5, 71) && s.toStart(x, z) > 3 && "sand".equals(s.get(x, -1, z))) {
				s.clear(x, -1, z);
				s.set(x, -2, z, "sand");
				s.floor(x, z, -1);
			} else if (Math.floorMod(x, 9) == 4 && "polished_andesite".equals(s.get(x, -1, z)) && sea(x, z + 1) < 0) {
				s.set(x, -1, z + 1, "ladder[facing=south]");
				for (int y = -2; y > -4; y--) if ("water".equals(s.get(x, y, z + 1))) s.set(x, y, z + 1, "ladder[facing=south,waterlogged=true]");
			}
		});
	}

	private void deck(int x0, int z0, int x1, int z1) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
			if (sea(x, z) > 0.5 && s.floor(x, z) == 0) continue;
			s.set(x, -1, z, "spruce_planks");
			s.floor(x, z, 0);
			boolean long1 = Math.abs(x1 - x0) > Math.abs(z1 - z0), edge = long1 ? z == z0 || z == z1 : x == x0 || x == x1;
			if (edge && Math.floorMod(long1 ? x : z, 4) == 0) {
				s.column(x, -7, 0, z, "stripped_dark_oak_log");
				s.set(x, 1, z, "dark_oak_slab");
				// Whoever falls in climbs out at a post.
				int out = long1 ? 0 : x == Math.min(x0, x1) ? -1 : 1, down = !long1 ? 0 : z == Math.min(z0, z1) ? -1 : 1;
				if ("water".equals(s.get(x + out, -2, z + down)) && s.empty(x + out, -1, z + down)) {
					String side = out < 0 ? "west" : out > 0 ? "east" : down < 0 ? "north" : "south";
					s.set(x + out, -1, z + down, "ladder[facing=" + side + "]");
					for (int y = -2; y > -4; y--) if ("water".equals(s.get(x + out, y, z + down))) s.set(x + out, y, z + down, "ladder[facing=" + side + ",waterlogged=true]");
				}
			}
		}
	}

	/** Two piers with a gangway each, one from every side. */
	private void piers() {
		double y = -1 + ship.deck + 0.5, wide = ship.beam;
		int high = (int) Math.round(y), run = (int) Math.round(high * 1.9);
		for (int sgn : new int[] {-1, 1}) {
			int z = sgn > 0 ? 3 : -2, edge = (int) Math.round(wide) + 1;
			deck(sgn * (int) (bay * 1.2), z - 2, sgn * (edge + 1), z + 2);
			for (int x = edge - 2; x <= edge; x++) for (int dz = -1; dz <= 1; dz++) for (int b = high; b < high + 3; b++) s.clear(sgn * x, b, z + dz);
			for (int dz = -1; dz <= 1; dz++) for (int x = edge - 1; x <= edge; x++) {
				s.set(sgn * x, high - 1, z + dz, "spruce_planks");
				s.floor(sgn * x, z + dz, high);
			}
			ramp(sgn * (edge + run), 0, z, sgn * (edge + 1), high, z, 1, "spruce_planks", null);
		}
		// From the quay up to the stern.
		int stern = (int) Math.round(-ship.half) + (r < 30 ? 0 : -1), quay = (int) Math.round(-bay * 0.8), top = (int) Math.round(-1 + ship.aft + 0.5);
		deck(-2, quay, 2, stern - 1);
		if (stern - quay > 5) {
			int x = (int) Math.round(ship.beam * 0.72) + 3;
			deck(x - 1, quay, x + 1, stern + 9);
			ramp(x, 0, stern + 1, x, high, stern + 1 + run, 1, "spruce_planks", null);
			for (int z = stern + 1 + run; z <= stern + 3 + run; z++) for (int px = (int) Math.round(ship.beam * 0.72) - 3; px <= x + 1; px++) {
				for (int b = high; b < high + 3; b++) s.clear(px, b, z);
				if (!s.solid(px, high - 1, z)) s.set(px, high - 1, z, "spruce_planks");
				s.floor(px, z, high);
			}
		}
	}

	private static final String[] WALLS = {"calcite", "white_terracotta", "smooth_sandstone", "calcite", "pink_terracotta", "white_terracotta"};

	private Houses.Style style(int i) {
		Houses.Style st = new Houses.Style();
		st.wall = WALLS[Math.floorMod(i, WALLS.length)];
		st.base = "sandstone";
		st.post = st.wall;
		st.frame = false;
		st.trim = "smooth_red_sandstone";
		st.roof = Tones.of("smooth_red_sandstone", "smooth_red_sandstone", "cut_red_sandstone");
		st.shutter = i % 2 == 0 ? "warped" : "spruce";
		st.floor = "birch_planks";
		st.bend = Mason.STRAIGHT;
		st.pitch = 0.6;
		st.step = "sandstone";
		return st;
	}

	/** Where a street ends at the one above it, there's a wall of cut stone and no rock. */
	private void walls() {
		for (int i = 1; i < 3; i++) for (int x = (int) -reach(i) - 1; x <= reach(i) + 1; x++) for (int z = row(i) - 1; z <= row(i) + 2; z++) for (int y = i * 5 - 5; y < i * 5; y++) {
			String at = s.get(x, y, z);
			if (at != null && (at.contains("andesite") || at.contains("tuff") || at.equals("stone") || at.startsWith("stone_s"))) s.set(x, y, z, "stone_bricks");
		}
	}

	/** Wall to wall along three streets, with stairs in the middle that lead up to the church. */
	private void town() {
		Houses houses = new Houses(s);
		int[][] kinds = {{3, 2}, {4, 3}, {3, 2}, {4, 2}, {3, 3}, {4, 1}, {3, 2}, {4, 3}, {3, 2}, {3, 1}, {4, 2}, {3, 3}};
		java.util.List<int[]> all = new java.util.ArrayList<>();
		for (int row = 0; row < 3; row++) for (int sgn : new int[] {-1, 1}) {
			double from = row == 0 ? 5 : row == 1 ? 12 : 0;
			for (int i = 0; from < reach(row); i++) {
				int[] kind = kinds[Math.floorMod(i + row * 5 + (sgn > 0 ? 3 : 0), kinds.length)];
				int half = kind[0], x = (int) Math.round(sgn * (from + half)), z = row(row) - (row == 0 ? 0 : 3) - (i + row) % 2, y = row * 5;
				from += half * 2 + 1;
				if (row == 2 && sgn < 0 && i == 0) continue;
				if (far(x, z - 6) > r + 13 || row == 0 && (sea(x, z + 2) < 1 || near(x, z, half + 1, 6))) continue;
				all.add(new int[] {x, y, z, half, row == 0 || kind[1] < 3 ? kind[1] : 2, i * 2 + row + (sgn > 0 ? 1 : 0)});
			}
		}
		// Whoever is taller is built later, and stands over the roof next door.
		all.sort(java.util.Comparator.comparingInt(h -> h[4]));
		for (int[] h : all) {
			level(h[0], h[2], h[3], 6, h[1]);
			Mason.Plot p = new Mason.Plot(s, h[0], h[1], h[2], 0);
			houses.build(p, h[3], 6, h[4], false, style(h[5]));
			if (h[5] % 3 == 0) houses.chimney(p, h[3] - 1, 5, h[4] * Houses.FLOOR, h[4] * Houses.FLOOR + 3, "calcite");
		}
		stairs();
		church();
		stalls();
	}

	/** Up from the street to the square in front of the church, half a block at a time. */
	private void stairs() {
		int from = Math.min(row(1) + 1, (int) Math.round(-s.startRadius - 4)), y = 0;
		for (int x = -5; x <= 5; x++) for (int z = row(0) + 1; z > row(1) - 8; z--) {
			boolean side = Math.abs(x) > 3;
			int top = z > from ? 0 : Math.min(5, from - z);
			if (z <= row(1) - 6) top = 5;
			if (side && z <= from) top = Math.max(top, z > row(1) ? 0 : 5);
			for (int b = top; b < top + 9; b++) s.clear(x, b, z);
			for (int b = -1; b < top - 1; b++) s.set(x, b, z, "stone_bricks");
			s.set(x, top - 1, z, side ? "stone_bricks" : top == 5 ? Math.abs(x) == 3 ? "polished_andesite" : "smooth_sandstone" : Math.abs(x) == 3 || top > 0 ? "polished_andesite" : "andesite");
			s.floor(x, z, top);
			if (!side && z <= from && top < 5) {
				s.set(x, top, z, "polished_andesite_stairs[facing=north]");
			}
			if (side && top == 5 && z > from - 6 && z <= from && Math.abs(x) == 4) s.set(x, 5, z, "stone_brick_wall");
		}
		for (int sgn : new int[] {-1, 1}) trees.cypress(sgn * 7, 5, row(1) - 3, 9, 1.4);
	}

	/** The one building everybody sees: a white front with a round window, and a bell tower next to it. */
	private void church() {
		int z = row(1) - 8, half = 5, deep = 9, high = 9;
		if (r < 30) deep = 6;
		level(0, z, half + 1, deep, 5);
		Mason.Plot p = new Mason.Plot(s, 0, 5, z, 0);
		Mason mason = new Mason(s);
		for (int u = -half; u <= half; u++) for (int v = 0; v <= deep; v++) {
			boolean wall = Math.abs(u) == half || v == 0 || v == deep;
			p.set(u, -1, v, wall ? "sandstone" : "smooth_sandstone");
			if (wall) for (int h = 0; h < high; h++) p.set(u, h, v, Math.abs(u) == half && (v == 0 || v == deep) || h == 0 ? "smooth_sandstone" : "calcite");
		}
		Mason.Plot q = new Mason.Plot(s, p.wx(-half, 0), 5, p.wz(-half, 0), 1);
		Tones tiles = style(0).roof;
		mason.gableEnds(q, -deep, 0, 0, half * 2, high, 5, 0, Mason.STRAIGHT, "calcite", null);
		mason.gable(q, -deep, 0, 0, half * 2, high, 5, 0.6, 0.4, Mason.STRAIGHT, tiles, "smooth_sandstone");
		for (int u = -1; u <= 1; u++) for (int h = 0; h < 4; h++) if (h < 3 || u == 0) p.set(u, h, 0, h < 3 && u != 0 ? "warped_planks" : h < 3 ? "warped_planks" : "calcite");
		for (int u : new int[] {-2, 2}) for (int h = 0; h < 4; h++) p.set(u, h, 0, "smooth_sandstone");
		for (int u = -2; u <= 2; u++) p.set(u, 4, 0, "smooth_sandstone");
		p.set(-1, 3, 0, "smooth_sandstone_stairs[facing=west,half=top]");
		p.set(1, 3, 0, "smooth_sandstone_stairs[facing=east,half=top]");
		p.set(0, 3, 0, "smooth_sandstone_slab[type=top]");
		for (int u = -1; u <= 1; u++) for (int h = 7; h < 10; h++) p.set(u, h, 0, Math.abs(u) + Math.abs(h - 8) < 2 ? "cyan_stained_glass" : "smooth_sandstone");
		for (int side : new int[] {-half, half}) for (int v = 2; v < deep; v += 3) for (int h = 3; h < 6; h++) p.set(side, h, v, "cyan_stained_glass");
		// The tower: open where its bells are, and a small dome on top.
		int tx = half + 3, tall = r < 30 ? 13 : 17;
		for (int u = tx - 2; u <= tx + 2; u++) for (int v = 0; v <= 4; v++) {
			boolean edge = u == tx - 2 || u == tx + 2 || v == 0 || v == 4, corner = (u == tx - 2 || u == tx + 2) && (v == 0 || v == 4);
			for (int b = 4; p.y - 5 + b >= 0 && b > -1; b--) if (!s.solid(p.wx(u, v), b, p.wz(u, v))) s.set(p.wx(u, v), b, p.wz(u, v), "stone_bricks");
			for (int h = 0; h <= tall; h++) {
				boolean open = h > tall - 5 && h < tall - 1, band = h == tall - 5 || h >= tall - 1;
				if (corner) p.set(u, h, v, "smooth_sandstone");
				else if (edge && !(open && (u == tx || v == 2))) p.set(u, h, v, band ? "smooth_sandstone" : "calcite");
				else if (!edge && (h == tall - 5 || h == tall)) p.set(u, h, v, "smooth_sandstone");
				else p.clear(u, h, v);
			}
		}
		p.set(tx, tall - 1, 2, "smooth_sandstone");
		p.set(tx, tall - 2, 2, "bell[attachment=ceiling]");
		for (int u = tx - 3; u <= tx + 3; u++) for (int v = -1; v <= 5; v++) if (u == tx - 3 || u == tx + 3 || v == -1 || v == 5) p.add(u, tall, v, "smooth_sandstone_slab");
		int wx = p.wx(tx, 2), wz = p.wz(tx, 2), wy = 5 + tall;
		sculpt.make(Forms.both(Forms.egg(wx, wy + 0.4, wz, 2.6, 3.4, 2.6), Forms.above(wy + 0.5)), wx - 3, wy + 1, wz - 3, wx + 3, wy + 5, wz + 3, (a, y, b, up, in) -> tiles.at(s, 0.6, a, y, b));
		s.set(wx, wy + 4, wz, "smooth_sandstone");
		s.set(wx, wy + 5, wz, "gold_block");
	}

	/** A market where the ships land. */
	private void stalls() {
		int z = (int) Math.round(-bay * 0.8) - 5;
		int i = 0;
		for (int x : new int[] {-10, 11, -18, 19}) {
			i++;
			if (Math.abs(x) > r * 0.6 || s.toStart(x, z) < 6 || sea(x, z + 3) < 0.5) continue;
			String cloth = i % 2 == 0 ? "yellow_wool" : "cyan_wool";
			for (int u = -2; u <= 2; u++) {
				for (int v = 0; v < 3; v++) s.set(x + u, 3 + (v == 0 ? 1 : 0), z - 1 + v, u % 2 == 0 ? cloth : "white_wool");
				s.set(x + u, 0, z + 1, "spruce_planks");
			}
			for (int u : new int[] {-2, 2}) {
				for (int h = 0; h < 3; h++) s.set(x + u, h, z + 1, "spruce_fence");
				for (int h = 0; h < 4; h++) s.set(x + u, h, z - 1, "spruce_fence");
			}
			s.set(x - 1, 1, z + 1, "barrel[facing=up]");
			s.set(x + 1, 1, z + 1, i % 2 == 0 ? "melon" : "hay_block");
		}
	}

	private boolean near(int x, int z, int half, int deep) {
		for (int dx = -half; dx <= half; dx++) for (int dz = -2; dz <= deep; dz++) if (s.toStart(x + dx, z - dz) < 3) return true;
		return false;
	}

	/** Even ground for a house, cut into the slope or filled up with stone. */
	private void level(int x, int z, int half, int deep, int y) {
		for (int dx = -half; dx <= half; dx++) for (int dz = -1; dz <= deep; dz++) {
			for (int b = y; b < y + 14; b++) if (z - dz > row(1) || y > 0 || dz <= deep) s.clear(x + dx, b, z - dz);
			for (int b = y - 1; b > y - 9 && !s.solid(x + dx, b, z - dz); b--) s.set(x + dx, b, z - dz, "stone_bricks");
			s.floor(x + dx, z - dz, y);
		}
	}

	/** White, with a red band, on the rocks where the bay opens. */
	private void lighthouse() {
		double a = gate - (mouth + 7.5 * m) / r;
		int x = (int) Math.round(Math.cos(a) * r * 1.02), z = (int) Math.round(Math.sin(a) * r * 1.02), y = 5;
		double high = 19 * m, foot = 3.4 * m, head = 2.2 * m;
		sculpt.make(Forms.turned(x, z, -1, y + high, h -> head + (foot - head) * Math.pow(Sketch.clamp((y + high - h) / high, 0, 1.4), 1.8)), x - foot - 3, -1, z - foot - 3, x + foot + 3, y + high, z + foot + 3, (bx, h, bz, up, in) -> h < y + 1.5 ? "stone_bricks" : h > y + high * 0.42 && h < y + high * 0.66 ? "red_concrete" : "smooth_quartz");
		int top = (int) Math.round(y + high);
		sculpt.make(Forms.turned(x, z, top - 1.4, top + 0.5, h -> head + 0.5 + (h - top + 1.4) * 0.6), x - 6, top - 2, z - 6, x + 6, top + 1, z + 6, (bx, h, bz, up, in) -> "polished_andesite");
		s.around(x, z, -1, head + 1.6, (px, pz, d) -> {
			if (d > head + 0.6) s.add(px, top + 1, pz, "iron_bars");
			else if (d > head - 0.8 && d < head + 0.2) for (int h = top + 1; h < top + 4; h++) s.set(px, h, pz, "glass");
			else if (d < head - 0.8) for (int h = top + 1; h < top + 3; h++) s.set(px, h, pz, "shroomlight");
		});
		new Mason(s).cone(x, top + 3.6, z, head + 0.9, 3.4 * m, Tones.of("red_concrete"), "red_concrete");
	}

	/** What the people here live from: boats at the quay, boats on the sand, and one that never left it again. */
	private void small() {
		double z = -bay * 0.62;
		if (r >= 30) {
			skiff(-bay * 0.62, -1, z * 0.7, 1.9, 4.8, "red_wool");
			skiff(bay * 0.5, -1, z * 0.86, 1.2, 4.2, "yellow_wool");
			skiff(-bay * 0.52, -1, bay * 0.56, 0.7, 4.8, "cyan_wool");
		}
		double a = quiet(-0.25, 0.75, r * 0.88);
		skiff(Math.cos(a) * r * 0.86, 0, Math.sin(a) * r * 0.86, a + 0.5, 3.8, null);
		if (r >= 30) skiff(Math.cos(a + 0.2) * r * 0.95, 0, Math.sin(a + 0.2) * r * 0.95, a + 1.1, 3.6, null);
		bones(quiet(2.5, 3.4, r * 0.92));
	}

	/** A boat for two, with a sail in one color or none. */
	private void skiff(double x, double y, double z, double towards, double half, String sail) {
		if (s.toStart((int) x, (int) z) < half + 1.5) return;
		Ships.Berth b = new Ships.Berth(x, y, z, towards, 0, 0);
		double beam = half * 0.44;
		Forms.Form f = (px, py, pz) -> {
			double[] q = b.in(px, py, pz);
			double t = q[0] / half, w = beam * (1 - Math.pow(Math.min(1, Math.abs(t)), 2.6)) * Math.sqrt(Sketch.clamp((q[1] + 0.9) / 1.4, 0, 1));
			return Math.max(Math.max(Math.abs(q[2]) - w, Math.abs(q[0]) - half), Math.max(-0.7 - q[1], q[1] - 0.95 - t * t * 0.6));
		};
		double out = half + 2;
		sculpt.make(Forms.without(f, (px, py, pz) -> Math.max(f.at(px, py, pz) + 0.85, -0.1 - (py - y))), x - out, y - 1, z - out, x + out, y + 3, z + out, (px, h, pz, up, in) -> h >= y + 0.9 ? "dark_oak_planks" : "spruce_planks");
		if (sail == null) return;
		double[] foot = b.out(half * 0.2, 0, 0);
		int mx = (int) Math.round(foot[0]), mz = (int) Math.round(foot[2]);
		s.column(mx, (int) y, (int) (y + half * 2.2), mz, "stripped_spruce_wood");
		// One corner at the top of the mast, one behind it, and one at its foot.
		for (double h = 2.6; h < half * 2; h += 0.5) for (double u = 0; u < (1 - (h - 2.6) / (half * 2 - 2.6)) * half * 1.05; u += 0.4) {
			double[] q = b.out(half * 0.2 - 0.8 - u, h, 0);
			s.add((int) Math.round(q[0]), (int) Math.round(q[1]), (int) Math.round(q[2]), sail);
		}
	}

	/** An old hull in the sand, and only its ribs are left. */
	private void bones(double a) {
		double x = Math.cos(a) * r * 0.9, z = Math.sin(a) * r * 0.9, half = 8 * m;
		if (s.toStart((int) x, (int) z) < 7) half = 5;
		if (s.toStart((int) x, (int) z) < 5) return;
		Ships.Berth b = new Ships.Berth(x, -0.4, z, a + 1.35, 0.16, 0.06);
		String wood = "dark_oak_wood";
		double[] p = b.out(-half, 0, 0), q = b.out(half, 0.2, 0), e = b.out(half * 1.28, half * 0.6, 0);
		trees.wood(new double[][] {{p[0], p[1], p[2], 0.6}, {q[0], q[1], q[2], 0.6}, {e[0], e[1], e[2], 0.45}}, wood);
		int ribs = (int) Math.round(half * 0.8);
		for (int i = 0; i < ribs; i++) for (int sgn : new int[] {-1, 1}) {
			double t = (i + 0.4) / ribs * 2 - 1, u = t * half, wide = half * 0.42 * (1 - Math.pow(Math.abs(t), 2.6) * 0.75), high = half * (0.62 + 0.1 * t);
			// A few are broken off.
			if ((i * 3 + (sgn > 0 ? 1 : 0)) % 7 == 2) high *= 0.45;
			double[] p0 = b.out(u, 0, 0), p1 = b.out(u, 0.3, sgn * wide * 0.65), p2 = b.out(u, high * 0.5, sgn * wide), p3 = b.out(u, high, sgn * wide * 0.92);
			trees.wood(Forms.curve(new double[][] {{p0[0], p0[1], p0[2], 0.4}, {p1[0], p1[1], p1[2], 0.4}, {p2[0], p2[1], p2[2], 0.4}, {p3[0], p3[1], p3[2], 0.35}}, 4), wood);
		}
	}

	private void plants() {
		// Palms in groups, each a little taller than the next.
		double[][] groups = {{0.42, 1.06}, {1.0, 1.12}, {2.15, 1.1}, {2.72, 1.08}, {-0.2, 1.12}, {3.4, 1.12}, {0.2, 0.84}, {0.95, 0.86}, {2.4, 0.84}, {2.95, 0.9}, {0.62, 0.96}, {2.6, 0.97}};
		for (double[] g : r > 36 ? groups : java.util.Arrays.copyOf(groups, 6)) for (int i = 0; i < 3; i++) {
			double a = g[0] + (i - 1) * 3.4 * m / r, d = r * g[1] + (i % 2) * 2.6 * m, x = Math.cos(a) * d, z = Math.sin(a) * d;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (sea(x, z) < 1.2 || y > 1 || s.toStart((int) x, (int) z) < 4 || !"sand".equals(s.get((int) Math.round(x), y - 1, (int) Math.round(z)))) continue;
			trees.palm(x, y, z, (i == 1 ? 11 : 7.5) * m, a + Math.PI + (i - 1) * 0.7, (2 + i) * m);
		}
		// Slim and dark on the hill beside the town.
		for (int i = 0; i < 26; i++) {
			double a = -Math.PI / 2 + (i % 2 == 0 ? 1 : -1) * (0.62 + (i / 2) * 0.075), d = r * (0.98 + (i * 5 % 7) * 0.045), x = Math.cos(a) * d, z = Math.sin(a) * d;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (!on((int) Math.round(x), (int) Math.round(z), "grass_block") || s.toStart((int) x, (int) z) < 4 || !s.empty((int) Math.round(x), y + 1, (int) Math.round(z))) continue;
			trees.cypress(x, y, z, any(8, 13), any(1.3, 1.8));
		}
		// Rocks on the capes and in the water.
		for (double[] t : new double[][] {{gate + (mouth + 7) / r, 1.02, 3.4, 5}, {gate - (mouth + 15 * m) / r, 1.12, 2.4, 3}, {gate + 0.75, 1.14, 2.6, 3.4}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			if (s.toStart((int) x, (int) z) > 6) rocks.outcrop(x, Math.max(-3, s.floor((int) x, (int) z) - 1), z, t[2] * m, t[3] * m, ROCK);
		}
		scatter(r + 8, (x, z) -> on((int) x, (int) z, "grass_block") && s.noise(x, z, 7, 69) > 0.15 ? 0.12 : 0, "short_grass");
		// Dry grass where the beach ends.
		scatter(r + 8, (x, z) -> on((int) x, (int) z, "sand") && s.toStart((int) x, (int) z) > 3 ? Sketch.smooth(far(x, z), r * 0.9, r + 2) * Sketch.clamp(s.noise(x, z, 6, 70) + 0.5, 0, 1) * 0.4 : 0, "short_dry_grass");
	}
}
