package dev.matchpoint;

/** A black mountain with a burning top on a green island. One river of lava runs down to the sea. */
final class VolcanoMap extends Site {
	private static final Tones DARK = Tones.of("blackstone", "blackstone", "cobbled_deepslate");
	/** How wide the mountain is, how high, and how wide the hole in its top is. */
	private final double foot, high, crater;
	/** Where the lava runs down. */
	private final double lava;
	private final int rim;
	private Forms.Flat stream, finger;
	private double poolX, poolZ;
	/** The middle of the column that was looked at last. */
	private double cellX, cellZ;
	/** Where the old faces stand. */
	private double faceX = 999, faceZ = 999;

	VolcanoMap(Sketch s) {
		super(s);
		foot = r * (r < 30 ? 0.62 : 0.68);
		high = r < 30 ? 10 : 19 * Math.pow(k, 0.7);
		crater = r < 30 ? 4.6 : 6.2 * m;
		rim = (int) Math.round(high);
		lava = quiet(0.5, 1.1, s.startRadius);
	}

	/** 1 on the back of a ridge, and 0 in the gully between two of them. */
	private double ridge(double x, double z) {
		double a = Math.atan2(z, x);
		return 0.5 + 0.5 * Math.cos((a - lava) * 7 + Math.PI + s.noise(x, z, 15, 3) * 1.4);
	}

	/** Steep at the top and soft at the bottom, with deep gullies down its sides. */
	private double cone(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), back = ridge(x, z), wide = foot * (0.72 + 0.42 * back), t = Sketch.clamp((d - crater) / (wide - crater), 0, 1);
		double h = high * Math.pow(1 - t, 1.55) - (1 - back) * 0.24 * high * Math.sin(Math.PI * Math.pow(t, 0.8)) + s.noise(x, z, 4, 12) * 0.5 * Math.sin(Math.PI * t);
		// Its lip broke off on the side where the lava leaves, and stands high on the other.
		double lip = 0.17 * high * Math.pow(Math.max(0, Math.cos(a - lava - Math.PI) + 0.35), 0.7) * (1 + 0.3 * Math.sin(a * 5 + 1)) * (1 - Sketch.smooth(d, crater + 1.8, crater + 6));
		// Its foot rises from level ground, and not in steps.
		return (h < 1.6 ? Math.max(0, h - 0.8) * 2 : h) + lip;
	}

	/** Two trails that wind up from both sides of the lava. Gives how far a spot is from the nearest one, and how high it is there. */
	private double[] trail(double x, double z) {
		double d = far(x, z), best = 99, at = 0;
		for (int way : new int[] {-1, 1}) {
			double turn = Math.IEEEremainder(Math.atan2(z, x) - lava, Math.TAU) * way, t = (turn - 0.42) / 1.5;
			if (t < -0.1 || t > 1.06) continue;
			double c = Sketch.clamp(t, 0, 1), dist = Forms.mix(foot * 1.04, crater + 1.8, Math.pow(c, 0.9)), off = Math.abs(d - dist);
			if (off < best) {
				best = off;
				at = rim * Math.pow(c, 1.1);
			}
		}
		return new double[] {best, at};
	}

	/** Where the mountain begins, the rock stands in columns, as it does when lava cools slowly. Gives how high one is, or -1 where there is none. */
	private double column(double x, double z) {
		int gx = (int) Math.floor(x / 2.7), gz = (int) Math.floor(z / 2.7);
		double best = 99, cx = 0, cz = 0, more = 0;
		for (int a = gx - 1; a <= gx + 1; a++) for (int b = gz - 1; b <= gz + 1; b++) {
			double px = (a + 0.2 + 0.6 * Tones.grain(a, 5, b)) * 2.7, pz = (b + 0.2 + 0.6 * Tones.grain(b, 9, a)) * 2.7, d = far(x - px, z - pz);
			if (d >= best) continue;
			best = d;
			cx = px;
			cz = pz;
			more = Tones.grain(a, 13, b);
		}
		cellX = cx;
		cellZ = cz;
		double h = cone(cx, cz), d = far(cx, cz);
		if (d < crater + 3 || h > high * 0.42 || ridge(cx, cz) < 0.42 || trail(cx, cz)[0] < 1.9 || hot(cx, cz) < 2.6) return -1;
		double[] l = trail(cx, cz);
		// Along the trails they hold up its edge.
		if (l[0] < 3.6) h = Math.max(h, l[1] + 0.4);
		h *= calm(cx, cz);
		return h < 1.2 ? 0 : Math.max(1, Math.round(h + (more - 0.4) * 2));
	}

	private double hill(double x, double z) {
		double low = slope(x, z);
		if (r < 30 || low < 0) return low;
		double bx = Math.round(x), bz = Math.round(z);
		double[] l = trail(bx, bz);
		if (l[0] < 1.8 && far(bx, bz) > crater + 3) return Math.round(l[1] * calm(bx, bz));
		double col = column(bx, bz);
		return col >= 0 ? col : low;
	}

	private double slope(double x, double z) {
		double d = far(x, z), beach = r * 0.95 + s.noise(x, z, 11, 4) * 2.6, h = cone(x, z);
		double[] l = trail(x, z);
		if (d > crater + 0.4 && l[0] < 3.2) h = Forms.mix(Math.round(l[1]), h, Sketch.smooth(l[0], 1.6, 3.2));
		if (d < crater) h = rim - 3;
		if (d > crater) h *= calm(x, z);
		return Math.round((h - 4 * Sketch.smooth(d, beach, beach + 5)) * 2) / 2.0;
	}

	@Override
	void draw() {
		s.bottom = -6;
		double c = Math.cos(lava), n = Math.sin(lava), w = r < 30 ? 0.75 : 1.7;
		poolX = c * foot * 0.62 - n * 1.5;
		poolZ = n * foot * 0.62 + c * 1.5;
		double ex = Math.cos(lava + 0.12), ez = Math.sin(lava + 0.12), fx = Math.cos(lava - 0.3), fz = Math.sin(lava - 0.3);
		stream = way(w, new double[] {c * (crater - 1), n * (crater - 1)}, new double[] {c * foot * 0.4 + n, n * foot * 0.4 - c}, new double[] {poolX, poolZ}, new double[] {ex * foot * 0.95 - n, ez * foot * 0.95 + c}, new double[] {ex * r * 0.86, ez * r * 0.86}, new double[] {ex * r * 1.03, ez * r * 1.03});
		finger = way(w * 0.7, new double[] {poolX, poolZ}, new double[] {fx * foot * 0.85, fz * foot * 0.85}, new double[] {fx * foot * 1.06, fz * foot * 1.06});
		terrain(r + 13, this::hill, this::top, Tones.of("tuff"), (x, y, z) -> y > 0 ? "tuff" : y > -2 ? "stone" : "sand");
		hem(r + 12, "grass_block", "moss_block");
		shades();
		sea();
		stairs(-1, 0);
		stairs(0, -1);
		lava();
		peak();
		way(-1, 0);
		way(0, -1);
		faces();
		green();
	}

	/** From the beach to the foot of the stairs: black stone, worn down, with a fire on a post here and there. */
	private void way(int dx, int dz) {
		int from = (int) Math.round(crater + 1) + rim + 1, to = (int) Math.round(r * 0.97);
		Forms.Flat line = way(1.7, new double[] {dx * from, dz * from}, new double[] {dx * (from + to) / 2.0 + dz * 1.5, dz * (from + to) / 2.0 + dx * 1.5}, new double[] {dx * to, dz * to});
		s.disc(r, (x, z, d) -> {
			int y = s.floor(x, z);
			double at = line.at(x, z) + s.noise(x, z, 4, 89) * 0.6;
			if (at > 0.3 || y > 2 || !s.solid(x, y - 1, z) || !s.empty(x, y, z)) return;
			double worn = s.noise(x, z, 3, 90);
			if (worn < 0.5 || at < -1) s.set(x, y - 1, z, worn > 0.2 ? "cracked_polished_blackstone_bricks" : worn > -0.3 ? "polished_blackstone_bricks" : "blackstone");
		});
		for (int i = from + 4; i < to - 1; i += 9) for (int sgn : new int[] {-1, 1}) {
			int x = dx * i + dz * sgn * 3, z = dz * i + dx * sgn * 3, y = s.floor(x, z);
			if (s.toStart(x, z) < 3.5 || !s.empty(x, y, z) || !s.solid(x, y - 1, z)) continue;
			s.set(x, y, z, "polished_blackstone_wall");
			s.set(x, y + 1, z, "chiseled_polished_blackstone");
			s.set(x, y + 2, z, "campfire[lit=true]");
		}
	}

	/** Old stone faces in a row, on a wall by the sea. They look at the mountain and wait for it. */
	private void faces() {
		if (r < 30) return;
		double at = quiet(lava + 2.6, lava + 3.7, r * 0.8), best = -1e9, bx = 0, bz = 0;
		int row = r > 60 ? 5 : 3, turn = 0, long2 = row * 7 / 2 - 1;
		// The best place for it is far from the ways, the starts and the lava.
		for (double a = lava + 1.2; a < lava + 5.4; a += 0.06) for (double out = 0.72; out < 0.88; out += 0.05) {
			double x = Math.cos(a) * r * out, z = Math.sin(a) * r * out, room = -apart(a, at) - Math.abs(out - 0.8);
			int t = Math.abs(x) > Math.abs(z) ? x < 0 ? 3 : 1 : z < 0 ? 0 : 2;
			boolean along = t % 2 == 0, free = true;
			for (int i = -long2; i <= long2 && free; i += 2) {
				double px = x + (along ? i : 0), pz = z + (along ? 0 : i);
				free = s.toStart((int) px, (int) pz) > 4 && !(Math.abs(pz) < 5 && px < 0) && !(Math.abs(px) < 5 && pz < 0) && hot(px, pz) > 3 && trail(px, pz)[0] > 3 && hill(px, pz) < 1 && hill(px, pz) > -2 && far(px, pz) < r * 1.02;
			}
			if (free && room > best) {
				best = room;
				bx = x;
				bz = z;
				turn = t;
			}
		}
		if (best < -1e8) return;
		faceX = bx;
		faceZ = bz;
		Mason.Plot p = new Mason.Plot(s, (int) Math.round(bx), 0, (int) Math.round(bz), turn);
		for (int u = -long2 - 1; u <= long2 + 1; u++) for (int v = -2; v <= 4; v++) {
			boolean end = Math.abs(u) == long2 + 1, front = v == -2;
			for (int h = -1; h < 5; h++) p.clear(u, h, v);
			p.set(u, -1, v, "cobbled_deepslate");
			p.set(u, 0, v, front || end ? "andesite_slab" : s.noise(p.wx(u, v), p.wz(u, v), 3, 77) > 0.3 ? "cobblestone" : "andesite");
			s.take(p.wx(u, v), p.wz(u, v), 1);
			p.floor(u, v, 1);
		}
		for (int i = 0; i < row; i++) {
			int u = (i - row / 2) * 7;
			// One of them fell on its face.
			if (i == row - 2 && row > 3) {
				for (int v = -7; v <= 1; v++) for (int q = -1; q <= 1; q++) for (int h = 0; h < 3; h++) if (h < 2 || q == 0 && v > -6) if (p.get(u + q, h, v) == null || h > 0) p.set(u + q, h + (v > -3 ? 1 : 0), v, "tuff");
				continue;
			}
			face(p, u, i == 1, i % 2);
		}
	}

	private void face(Mason.Plot p, int u, boolean hat, int up) {
		String stone = "tuff", worn = "andesite";
		int b = 1;
		// Shoulders, with thin arms that lie on the belly.
		for (int h = 0; h < 3 + up; h++, b++) for (int q = -2; q <= 2; q++) for (int v = 1; v <= 3; v++) p.set(u + q, b, v, h == 0 ? worn : stone);
		for (int q : new int[] {-1, 1}) p.set(u + q, b - 3, 0, "tuff_slab");
		// The chin stands out, then the mouth, a long nose, eyes deep below a heavy brow, and a flat top.
		for (int h = 0; h < 8; h++) for (int q = -1; q <= 1; q++) for (int v = 0; v <= 3; v++) {
			boolean front = v == 0;
			if (front && (h == 1 && q != 0 || h > 2 && h < 6 && q != 0)) {
				if (h == 5) p.set(u + q, b + h, 1, "black_terracotta");
				continue;
			}
			if (front && h == 7) continue;
			p.set(u + q, b + h, v, stone);
		}
		for (int h = 2; h < 6; h++) p.set(u, b + h, -1, h == 5 ? "tuff_stairs[facing=" + s.facing(p.wx(0, 1) - p.wx(0, 0), p.wz(0, 1) - p.wz(0, 0)) + "]" : h == 2 ? "tuff_slab[type=top]" : stone);
		for (int q : new int[] {-2, 2}) {
			// Ears that hang down to the jaw, and the ends of the brow.
			for (int h = 2; h < 6; h++) p.set(u + q, b + h, 2, stone);
			p.set(u + q, b + 6, 1, "tuff_slab");
			p.set(u + q, b + 6, 0, "tuff_slab");
		}
		for (int q = -1; q <= 1; q++) p.set(u + q, b + 6, -1, "tuff_slab");
		if (hat) for (int q = -1; q <= 1; q++) for (int v = 0; v <= 3; v++) for (int h = 8; h < 10; h++) if (h == 8 || q == 0 && v > 0) p.set(u + q, b + h, v, "polished_blackstone");
	}

	/** How far a spot is from the next lava. */
	private double hot(double x, double z) {
		return Math.min(Math.min(stream.at(x, z), finger.at(x, z)), far(x - poolX, z - poolZ) - 2.7 * m);
	}

	private String top(int x, int y, int z) {
		double d = far(x, z), sand = r * 0.83 + s.noise(x, z, 9, 6) * 3.4;
		if (d > sand) return "sand";
		if (trail(x, z)[0] < 1.7 && y > 0) return "gravel";
		if (y >= 0 && r >= 30) return "tuff";
		// Where it gets steep, the earth is washed away.
		if (y > 0 && Math.abs(hill(x + 1, z) - hill(x - 1, z)) + Math.abs(hill(x, z + 1) - hill(x, z - 1)) >= 1) return "tuff";
		return y < 1 + high * 0.2 * (1.1 - ridge(x, z)) + s.noise(x, z, 6, 7) * 1.4 ? "grass_block" : "tuff";
	}

	/** Almost black where it burned last, and gray and mossy where that's long ago. */
	private void shades() {
		cracks();
		s.disc(foot * 1.3, (x, z, d) -> {
			boolean col = r >= 30 && trail(x, z)[0] >= 1.8 && column(x, z) > 0;
			for (int y = 0; y < rim * 1.6; y++) {
				String at = s.get(x, y, z);
				if (at == null || !at.startsWith("tuff")) continue;
				if (r >= 30 && !col && y < high * 0.5 && at.length() == 4 && trail(x, z)[0] < 1.8) {
					s.set(x, y, z, "smooth_basalt");
					continue;
				}
				if (col) {
					s.set(x, y, z, Tones.grain((int) (cellX * 10), 3, (int) (cellZ * 10)) < 0.4 ? "polished_basalt" : "basalt");
					continue;
				}
				double v = y / high + s.noise(x, z, 5, 13) * 0.13 + (1 - ridge(x, z)) * 0.3 - Sketch.smooth(hot(x, z), 1, 4) * 0.35 + 0.35 + Tones.grain(x, y, z) * 0.05;
				String stone = v > 0.42 ? "blackstone" : v > 0.2 ? "cobbled_deepslate" : "deepslate";
				if (at.length() > 4 && stone.equals("deepslate")) stone = "cobbled_deepslate";
				s.set(x, y, z, stone + at.substring(4));
			}
		});
	}

	/** The fire shows through in a few places near the top, always in the deepest gullies. */
	private void cracks() {
		for (int i = 0; i < 4; i++) {
			double a = lava + Math.TAU * (i + 1) / 7 * (i % 2 == 0 ? 1 : -1) + 0.1 * i;
			for (double d = crater + 1.5; d < crater + (foot - crater) * (i % 2 == 0 ? 0.42 : 0.28); d += 0.4) {
				double b = a + 0.1 * Math.sin(d * 0.9 + i * 2) + 0.05 * Math.sin(d * 2.1);
				int x = (int) Math.round(Math.cos(b) * d), z = (int) Math.round(Math.sin(b) * d);
				if (Math.abs(x) < 5 && z < 0 || Math.abs(z) < 5 && x < 0 || trail(x, z)[0] < 2.4) continue;
				int y = s.floor(x, z);
				while (y > 1 && !s.solid(x, y - 1, z)) y--;
				s.set(x, y - 1, z, "magma_block");
			}
		}
	}

	private void sea() {
		s.disc(r + 13, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y >= 0) return;
			for (int b = y; b < 0; b++) s.set(x, b, z, "water");
			s.floor(x, z, 0);
		});
	}

	/** Straight up to the fire, the way people built when they feared a mountain. */
	private void stairs(int dx, int dz) {
		String up = dx != 0 ? "east" : "south";
		int from = (int) Math.round(crater + 1);
		for (int i = -1; i <= rim + 1; i++) for (int q = -2; q <= 2; q++) {
			int x = dx * (from + i) + (dx == 0 ? q : 0), z = dz * (from + i) + (dz == 0 ? q : 0), h = i < 0 ? rim : rim - i;
			boolean side = Math.abs(q) == 2;
			if (h < 0 || h == 0 && !side || s.toStart(x, z) < 3) continue;
			for (int y = h; y < h + 7; y++) s.clear(x, y, z);
			for (int y = h - 2; y >= 0; y--) s.set(x, y, z, "blackstone");
			if (side) {
				if (h > 0) s.set(x, h - 1, z, "polished_blackstone_bricks");
				s.set(x, h, z, i % 9 == 3 ? "chiseled_polished_blackstone" : "polished_blackstone_brick_wall");
				if (i % 9 == 3) s.set(x, h + 1, z, "campfire[lit=true]");
			} else if (i < 0) s.set(x, h - 1, z, "polished_blackstone_bricks");
			else s.set(x, h - 1, z, "polished_blackstone_brick_stairs[facing=" + up + "]");
			s.floor(x, z, side ? h + 1 : h);
		}
		// Two pillars where it begins.
		for (int q : new int[] {-3, 3}) {
			int d = from + rim + 1, x = dx * d + (dx == 0 ? q : 0), z = dz * d + (dz == 0 ? q : 0);
			if (s.toStart(x, z) < 2.5) continue;
			int y = s.floor(x, z);
			s.column(x, y, y + 2, z, "polished_blackstone");
			s.set(x, y + 3, z, "chiseled_polished_blackstone");
			s.set(x, y + 4, z, "campfire[lit=true]");
		}
	}

	/** Bright, slow, and never wider than a jump where people run. Everything next to it is burned. */
	private void lava() {
		s.disc(r + 3, (x, z, d) -> {
			double at = hot(x, z) + s.noise(x, z, 5, 8) * 0.25;
			if (d < crater - 0.5 || at > 3.4 || s.toStart(x, z) < 4) return;
			int y = s.floor(x, z);
			if (y <= 0 && "water".equals(s.get(x, -1, z))) {
				// Where it meets the sea it turned to stone.
				if (at <= 2.2 + s.noise(x, z, 3, 14)) for (int b = -4; b <= -1; b++) s.set(x, b, z, b == -1 && at < 0 ? "magma_block" : "blackstone");
				if (at <= 2.2 + s.noise(x, z, 3, 14)) s.floor(x, z, 0);
				return;
			}
			while (y > -2 && !s.solid(x, y - 1, z)) {
				s.clear(x, y - 1, z);
				y--;
			}
			if (at <= 0) {
				// The pool lies level.
				boolean pool = far(x - poolX, z - poolZ) < 2.7 * m;
				if (pool) {
					int level = s.floor((int) Math.round(poolX), (int) Math.round(poolZ));
					for (int b = y; b > level; b--) s.clear(x, b - 1, z);
					for (int b = y; b < level; b++) s.set(x, b, z, "blackstone");
					y = Math.min(y, Math.max(1, level));
				}
				// It cools where it's slow, and cracks open again.
				boolean crust = pool && at < -0.7 && s.noise(x, z, 3.4, 91) > 0.1;
				s.set(x, y - 1, z, crust ? s.noise(x, z, 2, 92) > 0.3 ? "magma_block" : "blackstone" : "lava");
				s.clear(x, y, z);
				// Where it falls, it falls all the way.
				int low = y;
				for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (hot(x + dx, z + dz) <= 0) low = Math.min(low, s.floor(x + dx, z + dz));
				for (int b = y - 2; b >= low - 1; b--) s.set(x, b, z, "lava");
				s.set(x, Math.min(low, y) - 2, z, "blackstone");
			} else if (at < 1.2 + s.noise(x, z, 4, 9) * 0.9 || "grass_block".equals(s.get(x, y - 1, z)) && at < 2.2 + s.noise(x, z, 4, 9) * 1.6 || "sand".equals(s.get(x, y - 1, z)) && at < 1.8) s.set(x, y - 1, z, at < 0.8 && s.noise(x, z, 3, 10) > 0.35 ? "magma_block" : "blackstone");
			s.floor(x, z, y);
		});
	}

	/** A lake of lava in the top, with a black stone in its middle and two bridges to it. */
	private void peak() {
		int level = rim - 2;
		double stone = crater * 0.42;
		s.disc(crater + 0.6, (x, z, d) -> {
			boolean bridge = Math.abs(z) <= 1 && x < 0 || Math.abs(x) <= 1 && z < 0;
			if (d > crater - 0.4 && s.floor(x, z) >= level && !bridge) return;
			for (int y = level + 1; y < level + 14; y++) s.clear(x, y, z);
			for (int y = level - 4; y < level; y++) s.set(x, y, z, "blackstone");
			boolean dry = d < stone + s.noise(x, z, 3, 10) * 0.5 || bridge || d > crater - 1.2 && apart(Math.atan2(z, x), lava) > 0.4;
			s.set(x, level, z, dry ? d < 1.4 ? "chiseled_polished_blackstone" : d < stone - 0.6 || bridge ? "polished_blackstone_bricks" : "blackstone" : "lava");
			s.floor(x, z, level + 1);
			if (bridge && d > crater - 1.3 && level + 1 < rim) s.set(x, level + 1, z, "polished_blackstone_brick_stairs[facing=" + (x < -1 ? "west]" : "north]"));
		});
		s.heart = level + 1;
	}

	private void green() {
		// Palms in groups that lean over the beach.
		for (int g = 0; g < 6; g++) {
			double a0 = lava + 0.62 + g * 0.94;
			for (int i = 0; i < 3; i++) {
				double a = a0 + (i - 1) * 3.2 * m / r, d = r * (0.9 + 0.035 * (i % 2)), x = Math.cos(a) * d, z = Math.sin(a) * d;
				if (s.toStart((int) x, (int) z) < 4 || hot(x, z) < 3 || !land(x, z) || far(x - faceX, z - faceZ) < 14) continue;
				trees.palm(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, (i == 1 ? 11 : 7.5) * m, a + (i - 1) * 0.6, (2 + i) * m);
			}
		}
		// Big leaves in the gullies, where the rain runs down.
		for (int i = 0; i < 7; i++) {
			double a = lava + Math.TAU * (i + 0.5) / 7 + Math.PI / 7, d = foot * 0.98, x = Math.cos(a) * d, z = Math.sin(a) * d;
			boolean way = Math.abs(z) < 7 * m && x < 0 || Math.abs(x) < 7 * m && z < 0;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (way || y > 3 || far(x - faceX, z - faceZ) < 12 || s.toStart((int) x, (int) z) < 6 || hot(x, z) < 5 || trail(x, z)[0] < 3) continue;
			trees.oak(x, y, z, (i % 2 == 0 ? 0.95 : 0.75) * m, "jungle_wood", "dark_oak", "jungle", "jungle", "mangrove");
		}
		s.disc(r, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!on(x, z, "grass_block") || !s.empty(x, y, z)) return;
			double soft = s.noise(x, z, 6, 11);
			if (soft > 0.4 && s.random.nextInt(3) > 0) s.set(x, y, z, s.random.nextInt(3) == 0 ? "fern" : "short_grass");
			else if (soft > 0.3 && s.random.nextInt(5) == 0) s.set(x, y, z, "large_fern");
		});
		scree();
		canoes();
		burned();
		// Black stones in the surf.
		for (double[] t : new double[][] {{-0.05, 1.1, 2.4, 5}, {2.4, 1.12, 3.2, 8}, {2.55, 1.08, 1.8, 4}, {-2.4, 1.13, 2.8, 6}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			rocks.outcrop(x, -4, z, t[2] * m, t[3] * m + 4, DARK);
		}
	}

	/** What rolled down and stayed at its foot, with ferns that grew up between the stones. */
	private void scree() {
		int many = (int) Math.round(15 * k);
		for (int i = 0; i < many; i++) {
			double a = i * 2.39996 + 0.3, d = foot * (0.86 + 0.1 * Math.sin(i * 1.7)) * (0.8 + 0.3 * ridge(Math.cos(a) * foot, Math.sin(a) * foot)), x = Math.cos(a) * d, z = Math.sin(a) * d, size = 1 + i * 7 % 5 * 0.45;
			if (Math.abs(x) < 6 && z < 0 || Math.abs(z) < 6 && x < 0 || s.toStart((int) x, (int) z) < 4 || hot(x, z) < 3 || trail(x, z)[0] < 3.2 || far(x - faceX, z - faceZ) < 9 || !s.free(x, z, size * 0.7)) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			s.take(x, z, size * m);
			rocks.outcrop(x, y - 1.2, z, size * 1.5 * m, size * 1.5 * m, DARK);
			if (i % 2 == 0) bush(x + Math.cos(a) * size * 1.8 * m, y - 0.6, z + Math.sin(a) * size * 1.8 * m, 1.5 * m, 1.2, "jungle", "azalea");
			drift(x + Math.cos(a) * 2, z + Math.sin(a) * 2, 3.4 * m, 0.6, "fern", "large_fern", "fern", "short_grass");
		}
	}

	/** Two narrow boats that were pulled up on the sand. */
	private void canoes() {
		double a = quiet(lava + 1.2, lava + 2.4, r * 0.93);
		for (int i = 0; i < 2; i++) {
			double x = Math.cos(a) * r * 0.92 - Math.sin(a) * (i * 5 - 2.5), z = Math.sin(a) * r * 0.92 + Math.cos(a) * (i * 5 - 2.5);
			if (s.toStart((int) x, (int) z) < 6 || !on((int) Math.round(x), (int) Math.round(z), "sand")) continue;
			Ships.Berth b = new Ships.Berth(x, 0, z, a + (i - 0.5) * 0.4, 0, 0);
			Forms.Form f = (px, py, pz) -> {
				double[] q = b.in(px, py, pz);
				double t = q[0] / 4.2, w = 1.15 * (1 - Math.pow(Math.min(1, Math.abs(t)), 3));
				return Math.max(Math.max(Math.abs(q[2]) - w, Math.abs(q[0]) - 4.2), Math.max(-0.6 - q[1], q[1] - 0.35 - t * t));
			};
			String wood = i == 0 ? "stripped_mangrove_wood" : "stripped_acacia_wood";
			sculpt.make(Forms.without(f, (px, py, pz) -> Math.max(f.at(px, py, pz) + 0.6, 0.1 - py)), x - 6, 0, z - 6, x + 6, 2, z + 6, (px, h, pz, up, in) -> wood, true, false);
		}
	}

	/** Black ribs that came down in older times, stones that were thrown, and trees that didn't survive it. */
	private void burned() {
		// Ribs of old lava between the gullies, out into the green.
		for (int i = 0; i < 7; i++) {
			double a = lava + Math.TAU * i / 7 + 0.28, from = foot * 0.9, to = foot * any(1.12, 1.3), c = Math.cos(a), n = Math.sin(a), tx = Math.cos(a + 0.12) * to, tz = Math.sin(a + 0.12) * to;
			if (s.toStart((int) tx, (int) tz) < 6 || s.toStart((int) (c * from), (int) (n * from)) < 6 || Math.abs(tz) < 6 && tx < 0 || Math.abs(tx) < 6 && tz < 0 || trail(tx, tz)[0] < 4 || trail(c * from, n * from)[0] < 4) continue;
			Forms.Form rib = Forms.rough(Forms.along(Forms.curve(new double[][] {{c * from, 0.4, n * from, 2.4 * m}, {(c * from + tx) / 2, -0.1, (n * from + tz) / 2, 1.9 * m}, {tx, -0.6, tz, 1.3 * m}}, 6)), s, 0.7, 2.6, 88);
			sculpt.make(rib, Math.min(c * from, tx) - 4, -1, Math.min(n * from, tz) - 4, Math.max(c * from, tx) + 4, 4, Math.max(n * from, tz) + 4, (x, y, z, up, in) -> DARK.at(s, 0.5, (int) x, (int) y, (int) z), true, true);
		}
		int[] n = {0};
		fill(r * 0.86, (int) Math.round(16 * k * k), 3.2, 5.4, (x, y, z, room) -> {
			if (hot(x, z) < 3 || far(x - faceX, z - faceZ) < 9) return;
			switch (n[0]++ % 5) {
				case 0, 2 -> {
					// A stone that flew this far, in the hole that it made.
					s.around(x, z, -1, 2.6 * m, (px, pz, d) -> {
						if (s.floor(px, pz) == y && (on(px, pz, "grass_block") || on(px, pz, "podzol"))) s.set(px, y - 1, pz, d < 1.9 * m ? "coarse_dirt" : "podzol");
					});
					rocks.outcrop(x, y - 0.8, z, 1.6 * m, 2.1 * m, DARK);
					s.set(x, y, z, "magma_block");
					drift(x, z, 4.4 * m, 0.4, "fern", "short_grass", "short_grass");
				}
				case 1 -> {
					trees.dead(x, y, z, 0.62 * m, "dark_oak");
					drift(x, z, 3.6 * m, 0.5, "dead_bush", "short_dry_grass", "fern");
				}
				case 3 -> {
					trees.frond(x, y, z, 2.6 * m, "jungle");
					drift(x, z, 4 * m, 0.55, "large_fern", "fern", "short_grass", "red_tulip");
				}
				default -> {
					trees.frond(x, y, z, 2.1 * m, "mangrove");
					drift(x, z, 4 * m, 0.5, "short_grass", "fern", "orange_tulip");
				}
			}
		}, "grass_block");
	}
}
