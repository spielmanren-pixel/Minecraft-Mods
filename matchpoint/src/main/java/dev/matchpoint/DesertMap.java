package dev.matchpoint;

/** A white pyramid with a golden tip, two kings who watch the way to it, an oasis, and dunes all around. */
final class DesertMap extends Site {
	private static final double SOUTH = Math.PI / 2;
	private static final String CASING = "smooth_sandstone", STONE = "cut_sandstone";
	private final Mason mason;
	/** Half of how wide the pyramid is, and how high it gets. */
	private final int half, high;
	private final double ox, oz, pond;
	/** Where the old temple stands, and where someone digs for another one. */
	private final double tx, tz, dx, dz;

	DesertMap(Sketch s) {
		super(s);
		mason = new Mason(s);
		half = r < 30 ? 11 : (int) Math.round(16 * Math.pow(k, 0.85));
		high = half - 1;
		ox = r * 0.6;
		oz = -r * 0.5;
		pond = 6.4 * m;
		double a = quiet(Math.PI + 0.1, Math.PI + 0.7, r * 0.7), b = quiet(-2.3, -1.6, r * 0.75);
		tx = Math.cos(a) * r * 0.72;
		tz = Math.sin(a) * r * 0.72;
		dx = Math.cos(b) * r * 0.8;
		dz = Math.sin(b) * r * 0.8;
	}

	private double hill(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), out = Math.max(Math.abs(x), Math.abs(z)) - half;
		// Long dunes behind the edge: steep on one side, lazy on the other.
		double w = x * 0.82 + z * 0.57 + s.noise(x, z, 26, 3) * 9, t = w / 21 - Math.floor(w / 21), crest = t < 0.7 ? Math.pow(t / 0.7, 1.4) : 1 - Sketch.smooth(t, 0.7, 1);
		double rim = Sketch.smooth(d, r - 1, r + 9) * (3 + crest * 7 + s.noise(x, z, 17, 4) * 2);
		// One dune wandered in, and covers half of the old temple.
		double c = Math.cos(0.5), n = Math.sin(0.5), u = (x - tx + 5 * m) * c + (z - tz + 6 * m) * n, v = -(x - tx + 5 * m) * n + (z - tz + 6 * m) * c, lone = Math.max(0, 1 - Forms.len(u / (13 * m), v / (8 * m))) * 7.5 * m;
		// Everywhere else the wind left low waves, but none on the ways to the doors.
		double low = Math.max(0, s.noise(x, z, 11, 12) * 2.6 - 0.2) * Sketch.smooth(Math.min(Math.abs(x), Math.abs(z)), 4, 9) * Sketch.smooth(out, 2, 6) * Sketch.smooth(far(x - ox, z - oz), pond + 3, pond + 7) * Sketch.smooth(far(x - dx, z - dz), 6, 10);
		// And it heaped sand up against the corners of the pyramid.
		double corner = out > 0 ? Math.max(0, 2.6 - out * 0.6 - Math.max(0, half - Math.min(Math.abs(x), Math.abs(z))) * 0.32) : 0;
		low = Math.max(low, corner);
		return Math.max(Math.max(lone * Sketch.smooth(out, 1, 4), low) * calm(x, z), rim);
	}

	@Override
	void draw() {
		dunes(r + 13, this::hill, "sand", "smooth_sandstone_slab", "sandstone");
		pyramid();
		avenue();
		oasis();
		temple();
		dig();
		trails();
		fallen();
		rams();
		sand();
	}

	/** Where people walk every day: from the doors to the water, to the old temple, and to the hole that somebody digs. */
	private void trails() {
		if (r < 30) return;
		double e = half + 6;
		double[][][] all = {{{e, 1}, {ox * 0.86, oz * 0.4}, {ox - pond * 0.7, oz + pond * 0.9}}, {{-e, 1}, {tx * 0.8, tz * 0.35}, {tx, tz}}, {{1, -e}, {dx * 0.35, dz * 0.8}, {dx + 1, dz + 6}}};
		for (double[][] line : all) {
			Forms.Flat way = way(0.9, line);
			s.disc(r, (x, z, d) -> {
				int y = s.floor(x, z);
				if (way.at(x, z) + s.noise(x, z, 4, 15) * 0.8 < 0.3 && "sand".equals(s.get(x, y - 1, z)) && s.empty(x, y, z)) s.set(x, y - 1, z, s.noise(x, z, 3, 16) > 0.45 ? "sandstone" : "packed_mud");
			});
		}
	}

	/** To the other three doors lead ways of stone between small sphinxes. */
	private void rams() {
		if (r < 30) return;
		for (int turn = 1; turn < 4; turn++) {
			int out = (int) Math.round(r * 0.97), door = half + 5;
			Mason.Plot p = new Mason.Plot(s, turn == 1 ? -out : turn == 3 ? out : 0, 0, turn == 2 ? -out : 0, turn);
			for (int v = 0; v <= out - door; v++) for (int u = -2; u <= 2; u++) if (s.solid(p.wx(u, v), -1, p.wz(u, v)) && p.get(u, 0, v) == null && s.noise(p.wx(u, v), p.wz(u, v), 4, 14) < (Math.abs(u) == 2 ? 0.1 : 0.62)) p.set(u, -1, v, Math.abs(u) == 2 ? CASING : STONE);
			for (int v = out - door - 3; v > 6; v -= 8) for (int sgn : new int[] {-1, 1}) {
				boolean free = true;
				for (int u = 3; u <= 6; u++) for (int d = -4; d <= 4; d++) free &= s.toStart(p.wx(sgn * u, v + d), p.wz(sgn * u, v + d)) > 3.5 && p.get(sgn * u, 0, v + d) == null && s.solid(p.wx(sgn * u, v + d), -1, p.wz(sgn * u, v + d)) && !"grass_block".equals(p.get(sgn * u, -1, v + d));
				if (free) ram(p, sgn * 5, v, sgn);
			}
		}
	}

	/** It lies on a block of stone and looks across the way. */
	private void ram(Mason.Plot p, int u, int v, int side) {
		for (int a = -2; a <= 2; a++) for (int b = -1; b <= 1; b++) p.set(u + a, 0, v + b, STONE);
		int in = -side;
		// Paws, body and haunches.
		p.set(u + 2 * in, 1, v - 1, "smooth_sandstone_slab");
		p.set(u + 2 * in, 1, v + 1, "smooth_sandstone_slab");
		for (int a = -2; a <= 1; a++) for (int b = -1; b <= 1; b++) p.set(u + a * in, 1, v + b, CASING);
		for (int b = -1; b <= 1; b++) p.set(u - in, 2, v + b, b == 0 ? CASING : "smooth_sandstone_slab");
		p.set(u - 2 * in, 2, v, "smooth_sandstone_slab");
		p.set(u, 2, v, "smooth_sandstone_slab");
		// A head in a striped cloth.
		p.set(u + in, 2, v, CASING);
		for (int b : new int[] {-1, 1}) p.set(u + in, 2, v + b, "lapis_block");
		p.set(u + in, 3, v, CASING);
		for (int b : new int[] {-1, 1}) p.set(u + in, 3, v + b, "smooth_sandstone_stairs[facing=" + Sketch.facing(p.wx(0, 0) - p.wx(0, b), p.wz(0, 0) - p.wz(0, b)) + "]");
		p.set(u + in, 4, v, "smooth_sandstone_slab");
	}

	/** Dry bushes, stones and what's left of older walls. */
	private void sand() {
		int[] n = {0};
		fill(r - 1, (int) Math.round(8 * k * k), 4.2, 8, (x, y, z, room) -> {
			if (Math.min(Math.abs(x), Math.abs(z)) < 5) return;
			switch (n[0]++ % 4) {
				case 0 -> {
					rocks.outcrop(x, y - 0.8, z, 1.9 * m, 2.2 * m, Tones.of("sandstone", "smooth_sandstone", "sandstone"));
					drift(x, z, 4 * m, 0.3, "dead_bush", "short_dry_grass", "short_dry_grass");
				}
				case 1 -> {
					// The corner of a house that isn't there anymore.
					for (int i = 0; i < 5; i++) for (int side = 0; side < 2; side++) {
						int px = x + (side == 0 ? i - 1 : -1), pz = z + (side == 0 ? -1 : i - 1), high = 3 - i + (i * 7 + side) % 2;
						if (s.toStart(px, pz) < 3) continue;
						int b = s.floor(px, pz);
						for (int h = -1; h < high; h++) s.set(px, b + h, pz, "mud_bricks");
						if (high > 0) s.set(px, b + high, pz, "mud_brick_slab");
					}
					s.set(x + 1, s.floor(x + 1, z + 1), z + 1, "decorated_pot");
					drift(x, z, 4 * m, 0.25, "dead_bush", "short_dry_grass");
				}
				case 2 -> drift(x, z, 5 * m, 0.42, "short_dry_grass", "short_dry_grass", "tall_dry_grass", "dead_bush");
				default -> {
					// A drum of a column, and another one that rolled away.
					for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a == 0 || b == 0) for (int h = -1; h < 2; h++) s.set(x + a, y + h, z + b, h == 1 ? CASING : STONE);
					int px = x + 3, pz = z + 2, b = s.floor(px, pz);
					for (int a = 0; a < 3; a++) for (int q = -1; q <= 1; q++) for (int h = -1; h < 2; h++) if (q == 0 || h == 0) s.set(px + a, b + h, pz + q, a == 1 ? "smooth_red_sandstone" : CASING);
					drift(x, z, 4 * m, 0.25, "dead_bush", "short_dry_grass");
				}
			}
		}, "sand", CASING);
	}

	/** White where its casing is still on, bare stone where it was taken, and a golden tip on four posts. */
	private void pyramid() {
		int top = high - 3;
		for (int y = 0; y < top; y++) {
			int w = half - y;
			for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
				int a = Math.abs(x), b = Math.abs(z), far = Math.max(a, b);
				if (far < w - 2 && y > 5 && y < top - 2) continue;
				// Seen along the side it's on, so a crack looks the same on both of its edges.
				double side = a > b ? z + (x > 0 ? 100 : 300) : x + (z > 0 ? 500 : 700);
				// The casing broke off along one line that runs all the way around, higher on one side than on the other.
				boolean cased = y > top * (0.46 + 0.24 * Math.cos(Math.atan2(z, x) - 2.4)) + Math.floorMod((int) Math.floor(side / 2.5), 2);
				String stone = cased ? "smooth_quartz" : y < 2 ? "mud_brick" : "sandstone";
				if (far < w) {
					s.set(x, y, z, far == w - 1 ? stone.equals("mud_brick") ? "mud_bricks" : stone : CASING);
					continue;
				}
				String f = a > b || a == b && x * z > 0 ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south";
				if (a == b) f = x > 0 ? "west" : "east";
				boolean broken = !cased && a != b && s.noise(side, y * 3, 2.2, 7) > 0.52;
				s.set(x, y, z, broken && y > 1 ? "sandstone_slab" : stone + "_stairs[facing=" + f + (a == b ? ",shape=" + (x > 0 == z > 0 ? "outer_right" : "outer_left") : "") + "]");
				s.floor(x, z, y + 1);
			}
		}
		int w = half - top;
		for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
			int far = Math.max(Math.abs(x), Math.abs(z));
			s.set(x, top - 1, z, far == w ? "gold_block" : far < 2 ? "lapis_block" : "smooth_quartz");
			s.floor(x, z, top);
			if (Math.abs(x) == w && Math.abs(z) == w) for (int y = 0; y < 4; y++) s.set(x, top + y, z, "quartz_pillar");
		}
		s.heart = top;
		for (int y = 0; y <= w; y++) for (int x = y - w; x <= w - y; x++) for (int z = y - w; z <= w - y; z++) if (Math.max(Math.abs(x), Math.abs(z)) == w - y || y == 0) s.set(x, top + 4 + y, z, "gold_block");
		// Ways in from all four sides, to a room in the middle.
		int room = r < 30 ? 3 : 4;
		for (int turn = 0; turn < 4; turn++) {
			Mason.Plot p = new Mason.Plot(s, turn == 1 ? -half - 1 : turn == 3 ? half + 1 : 0, 0, turn == 0 ? half + 1 : turn == 2 ? -half - 1 : 0, turn);
			for (int v = 1; v <= half + 1 - room; v++) for (int u = -1; u <= 1; u++) {
				for (int h = 0; h < 3; h++) p.clear(u, h, v);
				p.set(u, -1, v, STONE);
				if (p.get(u, 3, v) != null || v > 4) p.set(u, 3, v, CASING);
				p.floor(u, v, 0);
			}
			// The doorway to the avenue is the tall one, and all of them lean back a little like the walls of a temple.
			int tall = turn == 0 && r >= 30 ? 7 : r < 30 ? 4 : 5, wide = turn == 0 && r >= 30 ? 4 : 3;
			for (int v = 0; v <= tall; v++) for (int h = 0; h <= tall; h++) {
				int edge = wide - (h > tall / 2 ? 1 : 0);
				for (int u = -edge; u <= edge; u++) {
					if (v < (h > tall / 2 ? 1 : 0) || Math.abs(u) <= 1 && h < 3) continue;
					boolean front = v == (h > tall / 2 ? 1 : 0);
					if (h == tall) p.set(u, h, v, "smooth_quartz_slab");
					else p.set(u, h, v, front && Math.abs(u) <= 1 && h < Math.max(3, tall - 2) ? null : front && h == tall - 2 ? "lapis_block" : front && h == tall - 1 ? u == 0 ? "gold_block" : "smooth_quartz" : front && Math.abs(u) == 2 ? "chiseled_sandstone" : CASING);
				}
			}
			// Panels set back into its sides, a carved row at the height of your eyes, and a rim on top that swings out.
			for (int v = 1; v <= tall; v++) for (int side : new int[] {-1, 1}) {
				for (int h = 1; h <= tall / 2; h++) {
					if (p.get(side * wide, h, v) == null) continue;
					if (h == 2) p.set(side * wide, h, v, "chiseled_sandstone");
					else if (v % 3 == 2) p.clear(side * wide, h, v);
				}
				if (p.get(side * wide, tall - 1, v) == null) p.set(side * wide, tall - 1, v, "smooth_quartz_stairs[half=top,facing=" + (side < 0 ? "east" : "west") + "]");
				p.set(side * wide, tall, v, "smooth_quartz_slab");
			}
			for (int u = -wide; u <= wide; u++) {
				if (p.get(u, tall - 1, 0) == null) p.set(u, tall - 1, 0, "smooth_quartz_stairs[half=top,facing=north]");
				p.set(u, tall, 0, "smooth_quartz_slab");
			}
			for (int h = 0; h < tall - 2; h++) for (int u = -1; u <= 1; u++) {
				p.clear(u, h, h > tall / 2 ? 1 : 0);
				if (h >= 3) p.set(u, h, 2, h == 3 ? "gold_block" : CASING);
				else p.clear(u, h, 2);
				p.clear(u, h, 1);
			}
		}
		for (int x = -room; x <= room; x++) for (int z = -room; z <= room; z++) for (int y = 0; y < 6; y++) {
			boolean post = Math.abs(x) == room && Math.abs(z) == room;
			s.set(x, y, z, post ? y == 4 ? "lapis_block" : STONE : null);
			if (!post) s.clear(x, y, z);
			s.set(x, -1, z, Math.max(Math.abs(x), Math.abs(z)) == room - 1 && room > 2 ? "lapis_block" : STONE);
			s.set(x, 6, z, CASING);
		}
		s.set(0, 5, 0, "lantern[hanging=true]");
		s.light(0, 2, 0, 13);
	}

	/** Slabs that lead up to the pyramid, kings on their thrones to both sides, and two needles where it begins. */
	private void avenue() {
		int from = half + 1, to = (int) Math.round(r * 0.98);
		for (int z = from; z <= to; z++) for (int x = -3; x <= 3; x++) {
			int y = s.floor(x, z);
			if (y > 0 || s.noise(x, z, 4, 6) > 0.5 && Math.abs(x) == 3) continue;
			s.set(x, y - 1, z, Math.abs(x) == 3 ? "sandstone" : Math.abs(x) == 2 ? "smooth_red_sandstone" : STONE);
		}
		int nz = (int) Math.round(Math.min(r * 0.93, s.startRadius + 5));
		if (r >= 30) {
			int q = r > 90 ? 2 : 1, step = 15 * q, room = (int) Math.round(r * 0.9) - half - 3;
			for (int i = 0; i < Math.max(1, room / step); i++) for (int sgn : new int[] {-1, 1}) king(sgn * 10 * q, half + 3 + i * step, q);
		} else nz = half + 5;
		for (int sgn : new int[] {-1, 1}) needle(sgn * 6, nz, (int) Math.round((r < 30 ? 9 : 13) * m));
	}

	private void needle(int x, int z, int tall) {
		if (s.toStart(x, z) < 3) return;
		s.box(x - 1, 0, z - 1, x + 1, 0, z + 1, CASING);
		sculpt.make(Forms.both((a, b, c) -> Math.max(Math.abs(a - x), Math.abs(c - z)) - 1.5 + b * 0.02, Forms.below(tall)), x - 2, 1, z - 2, x + 2, tall, z + 2, (a, b, c, up, in) -> b == 1 || b == tall - 2 ? "lapis_block" : b == 2 ? "gold_block" : b > 4 && b < tall - 3 && (b * 2 + (int) (a + c)) % 5 == 0 ? "chiseled_sandstone" : CASING);
		s.set(x, tall, z, "gold_block");
		s.box(x - 1, tall, z - 1, x + 1, tall, z + 1, "gold_block");
		s.set(x, tall + 1, z, "gold_block");
	}

	/** A king on his throne, cut from one stone. He looks to the south, and holds still. */
	private void king(int x, int z, int q) {
		for (int dx = -5; dx <= 5; dx++) for (int dz = 0; dz < 12; dz++) if (s.toStart(x + dx * q, z + dz * q) < 3.5) return;
		String body = CASING, blue = "lapis_block", gold = "gold_block";
		Mason.Plot p = new Mason.Plot(s, x, 0, z + 11 * q, 0);
		// The throne, and what it stands on.
		p.big(q, -5, 0, 0, 5, 0, 11, STONE);
		p.big(q, -4, 1, 4, 4, 6, 10, "sandstone");
		p.big(q, -3, 7, 10, 3, 12, 10, "sandstone");
		for (int sgn : new int[] {-1, 1}) {
			// Foot, shin and thigh.
			p.big(q, sgn, 1, 1, sgn * 3, 1, 2, body);
			p.big(q, sgn, 1, 3, sgn * 3, 6, 4, body);
			p.big(q, sgn, 5, 3, sgn * 3, 6, 8, body);
			// Upper arm, elbow, and a hand flat on the knee.
			p.big(q, sgn * 4, 7, 7, sgn * 4, 11, 8, body);
			p.big(q, sgn * 3, 7, 4, sgn * 3, 7, 8, body);
			p.big(q, sgn * 2, 7, 3, sgn * 3, 7, 4, body);
		}
		p.big(q, 0, 1, 4, 0, 6, 4, STONE);
		p.big(q, 0, 3, 3, 0, 6, 3, blue);
		// Slim at the belt, wide at the shoulders.
		p.big(q, -2, 7, 7, 2, 8, 9, body);
		p.big(q, -2, 7, 7, 2, 7, 7, gold);
		p.big(q, -3, 9, 7, 3, 11, 9, body);
		p.big(q, -2, 11, 6, 2, 11, 6, gold);
		p.big(q, -1, 10, 6, 1, 10, 6, blue);
		// The headdress in stripes: wide at the ears, with two ends on his chest.
		for (int h = 11; h <= 18; h++) {
			int wide = h > 17 ? 2 : h > 14 ? 3 : 4;
			String cloth = h == 17 ? gold : h % 2 == 0 ? blue : body;
			p.big(q, -wide, h, 7, wide, h, h > 17 ? 9 : 10, cloth);
		}
		for (int sgn : new int[] {-1, 1}) for (int h = 9; h <= 12; h++) p.big(q, sgn * 3, h, 6, sgn * 3, h, 6, h % 2 == 0 ? blue : body);
		// The face, as calm as it can be.
		p.big(q, -2, 12, 6, 2, 16, 6, body);
		p.big(q, -2, 17, 6, 2, 17, 6, gold);
		for (int sgn : new int[] {-1, 1}) p.big(q, sgn, 15, 6, sgn, 15, 6, "black_terracotta");
		p.big(q, 0, 14, 5, 0, 14, 5, body);
		p.big(q, 0, 9, 5, 0, 12, 5, blue);
		p.big(q, 0, 17, 5, 0, 18, 5, gold);
	}

	private void oasis() {
		Forms.Flat shore = (x, z) -> Math.max(far(x - ox, z - oz) - pond + s.noise(x, z, 6, 8) * 1.4, pond * 0.62 - far(x - ox - pond * 0.55, z - oz + pond * 0.62));
		Forms.Flat green = (x, z) -> far(x - ox, z - oz) - pond - 3.2 + s.noise(x, z, 5, 9) * 1.6;
		s.disc(r + 6, (x, z, d) -> {
			int y = s.floor(x, z);
			if (green.at(x, z) > 0 || shore.at(x, z) <= 0) return;
			s.clear(x, y - 1, z);
			while (y > s.bottom && !s.solid(x, y - 1, z)) y--;
			s.set(x, y - 1, z, "grass_block");
			s.floor(x, z, y);
		});
		water(r + 6, shore, 0, 2, "sand");
		double[][] palms = {{-0.6, 1.25, 8, -0.4, 2.5}, {0.35, 1.3, 10, 0.6, 3.5}, {1.5, 1.2, 7, 1.7, 2.5}, {2.5, 1.3, 9, 2.5, 3}, {-1.9, 1.35, 11, -1.7, 3}, {-2.8, 1.2, 7, 3.0, 2}};
		for (double[] t : palms) {
			double x = ox + Math.cos(t[0]) * pond * t[1], z = oz + Math.sin(t[0]) * pond * t[1];
			if (s.toStart((int) x, (int) z) < 3 || shore.at(x, z) < 0.5) continue;
			trees.palm(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, t[3], t[4] * m);
		}
		// Two more far out, so it isn't the only green.
		for (double[] t : new double[][] {{2.6, 1.1, 9}, {2.75, 1.16, 7}, {0.95, 1.12, 8}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			trees.palm(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, t[0] + 2, 2.5 * m);
		}
		s.disc(r + 5, (x, z, d) -> {
			double at = shore.at(x, z);
			int y = s.floor(x, z);
			if (at > 0 && at < 1.6 && on(x, z, "grass_block") && s.empty(x, y, z) && s.noise(x, z, 3, 10) > 0.25) for (int up = 0; up < 2 + s.random.nextInt(2); up++) s.set(x, y + up, z, "sugar_cane");
			else if (on(x, z, "grass_block") && s.empty(x, y, z) && s.noise(x, z, 4, 11) > 0.3) s.set(x, y, z, "short_grass");
		});
	}

	/** What was a temple once: its floor, the way in between two walls, and two rows of columns. The sand has most of its back already. */
	private void temple() {
		int cx = (int) Math.round(tx), cz = (int) Math.round(tz), wide = r < 30 ? 4 : 6, deep = r < 30 ? 5 : 9;
		Mason.Plot p = new Mason.Plot(s, cx, 0, cz + deep / 2, 0);
		for (int u = -wide; u <= wide; u++) for (int v = -1; v <= deep; v++) {
			int x = p.wx(u, v), z = p.wz(u, v);
			if (s.toStart(x, z) < 3 || Math.max(Math.abs(x), Math.abs(z)) < half + 2) continue;
			boolean buried = s.floor(x, z) > 1;
			if (!buried) {
				s.clear(x, 0, z);
				s.set(x, -1, z, Math.abs(u) == wide || v == -1 || v == deep ? "smooth_red_sandstone" : STONE);
				s.floor(x, z, 0);
			}
			// Walls that get lower the further they are from the door.
			boolean side = Math.abs(u) == wide && v >= 0, front = v == 0 && Math.abs(u) > 1;
			if (side || front) {
				double high = front ? 6.4 - Math.max(0, Math.abs(u) - 3) * 1.3 : 3.4 - v * 0.45 + (u > 0 ? 0 : 0.8);
				for (int h = 0; h < high; h++) p.set(u, h, v, h > high - 1 && high % 1 < 0.6 ? "smooth_sandstone_slab" : h == 1 ? "chiseled_sandstone" : front && Math.abs(u) == 2 ? CASING : "sandstone");
			}
		}
		for (int u = -2; u <= 2; u++) if (p.get(-2, 0, 0) != null) {
			p.set(u, 5, 0, "lapis_block");
			p.set(u, 6, 0, CASING);
			p.set(u, 7, 0, "smooth_sandstone_slab");
		}
		int[][] stand = r < 30 ? new int[][] {{-2, 3, 5}, {2, 3, 7}} : new int[][] {{-3, 3, 8}, {3, 3, 8}, {-3, 6, 8}, {3, 6, 4}, {-3, 9, 5}, {3, 9, 2}};
		for (int[] at : stand) {
			int x = p.wx(at[0], at[1]), z = p.wz(at[0], at[1]);
			if (s.toStart(x, z) < 3.5 || Math.max(Math.abs(x), Math.abs(z)) < half + 3) continue;
			for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int h = 0; h < at[2]; h++) {
				boolean corner = a != 0 && b != 0, end = h == 0 || h == at[2] - 1 && at[2] > 7;
				if (!corner || end) s.set(x + a, h, z + b, end ? STONE : h == 5 ? "lapis_block" : CASING);
			}
		}
		// Two whole ones still carry their beam.
		if (r >= 30 && p.get(-3, 7, 3) != null && p.get(-3, 7, 6) != null) p.box(-3, 8, 2, -3, 8, 7, CASING);
	}

	/** Someone found another door, under the sand. */
	private void dig() {
		int cx = (int) Math.round(dx), cz = (int) Math.round(dz), a = r < 30 ? 3 : 4;
		if (s.toStart(cx, cz) < 7) return;
		for (int x = -a - 1; x <= a + 1; x++) for (int z = -a; z <= a; z++) {
			boolean rim = Math.abs(x) == a + 1 || Math.abs(z) == a;
			for (int y = 0; y < 6; y++) s.clear(cx + x, y, cz + z);
			// Steps on the side to the pyramid, a wall of old stone on the other.
			int low = rim ? 0 : z > a - 4 ? -(a - z) : -3;
			for (int y = -1; y >= low; y--) s.clear(cx + x, y, cz + z);
			for (int y = low - 1; y > low - 3; y--) s.set(cx + x, y, cz + z, y == low - 1 ? rim ? "spruce_planks" : z > a - 4 ? "sandstone" : STONE : "sandstone");
			if (rim) for (int y = -2; y > -5; y--) s.set(cx + x, y, cz + z, "sandstone");
			s.floor(cx + x, cz + z, low);
		}
		// The door.
		int back = cz - a;
		for (int x = -2; x <= 2; x++) for (int y = -3; y <= 1; y++) s.set(cx + x, y, back, Math.abs(x) == 2 || y == 0 ? "smooth_red_sandstone" : y == 1 ? "smooth_sandstone_slab" : "black_concrete");
		s.set(cx, 0, back, "lapis_block");
		// What they brought.
		for (int[] c : new int[][] {{-a - 1, a}, {a + 1, a}, {-a - 1, -a}, {a + 1, -a}}) {
			s.column(cx + c[0], 0, 3, cz + c[1], "spruce_fence");
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (c[1] < 0) s.set(cx + c[0] + x, 4, cz + c[1] + z, "white_carpet");
		}
		for (int z = -a + 1; z < a; z++) s.add(cx - a - 1, 1, cz + z, "spruce_fence");
		for (int z = -a + 1; z < a; z++) s.add(cx - a - 1, 0, cz + z, "spruce_fence");
		s.set(cx + a + 2, 0, cz + 1, "barrel[facing=up]");
		s.set(cx + a + 2, 0, cz + 2, "barrel[facing=up]");
		s.set(cx + a + 2, 1, cz + 1, "lantern");
	}

	/** A needle that broke when it fell, a long time ago. */
	private void fallen() {
		if (r < 30) return;
		double a = quiet(0.15, 0.75, r * 0.72), x = Math.cos(a) * r * 0.74, z = Math.sin(a) * r * 0.74;
		if (s.toStart((int) x, (int) z) < 8) return;
		double b = a + 1.9, c = Math.cos(b), n = Math.sin(b);
		for (int part = 0; part < 2; part++) {
			double from = part == 0 ? -7 * m : 1.4, to = part == 0 ? 0 : 6 * m, tilt = part == 0 ? 0.04 : -0.08, off = part == 0 ? 0 : 0.8;
			boolean tip = part == 1;
			sculpt.make((px, py, pz) -> {
				double u = (px - x) * c + (pz - z) * n, v = -(px - x) * n + (pz - z) * c - off, wide = 1.7 - (u + 7 * m) * 0.04;
				if (tip && u > to - 2) wide *= (to - u) / 2;
				return Math.max(Math.max(from - u, u - to), Math.max(Math.abs(v) - wide, Math.max(py - 1.6 - u * tilt - (wide - 1.6), -1.5 - py)));
			}, x - 9 * m, -1, z - 9 * m, x + 9 * m, 4, z + 9 * m, (px, py, pz, up, in) -> tip && (px - x) * c + (pz - z) * n > to - 2 ? "gold_block" : CASING);
		}
	}
}
