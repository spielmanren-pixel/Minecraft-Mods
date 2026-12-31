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
		double d = far(x, z), a = Math.atan2(z, x), back = ridge(x, z), wide = foot * (0.8 + 0.3 * back), t = Sketch.clamp((d - crater) / (wide - crater), 0, 1);
		double h = high * Math.pow(1 - t, 1.55) - (1 - back) * 0.16 * high * Math.sin(Math.PI * Math.pow(t, 0.8)) + s.noise(x, z, 4, 12) * 0.5 * Math.sin(Math.PI * t);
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

	private double hill(double x, double z) {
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
		double c = Math.cos(lava), n = Math.sin(lava), w = r < 30 ? 0.75 : 1;
		poolX = c * foot * 0.62 - n * 1.5;
		poolZ = n * foot * 0.62 + c * 1.5;
		double ex = Math.cos(lava + 0.12), ez = Math.sin(lava + 0.12), fx = Math.cos(lava - 0.3), fz = Math.sin(lava - 0.3);
		stream = way(w, new double[] {c * (crater - 1), n * (crater - 1)}, new double[] {c * foot * 0.4 + n, n * foot * 0.4 - c}, new double[] {poolX, poolZ}, new double[] {ex * foot * 0.95 - n, ez * foot * 0.95 + c}, new double[] {ex * r * 0.86, ez * r * 0.86}, new double[] {ex * r * 1.03, ez * r * 1.03});
		finger = way(w * 0.7, new double[] {poolX, poolZ}, new double[] {fx * foot * 0.85, fz * foot * 0.85}, new double[] {fx * foot * 1.06, fz * foot * 1.06});
		terrain(r + 13, this::hill, this::top, Tones.of("tuff"), (x, y, z) -> y > 0 ? "tuff" : y > -2 ? "stone" : "sand");
		shades();
		sea();
		stairs(-1, 0);
		stairs(0, -1);
		lava();
		peak();
		green();
	}

	/** How far a spot is from the next lava. */
	private double hot(double x, double z) {
		return Math.min(Math.min(stream.at(x, z), finger.at(x, z)), far(x - poolX, z - poolZ) - 2.7 * m);
	}

	private String top(int x, int y, int z) {
		double d = far(x, z), sand = r * 0.83 + s.noise(x, z, 9, 6) * 3.4;
		if (d > sand) return "sand";
		if (trail(x, z)[0] < 1.7 && y > 0) return "gravel";
		return y < 1 + high * 0.2 * (1.1 - ridge(x, z)) + s.noise(x, z, 6, 7) * 1.4 ? "grass_block" : "tuff";
	}

	/** Almost black where it burned last, and gray and mossy where that's long ago. */
	private void shades() {
		s.disc(foot * 1.3, (x, z, d) -> {
			for (int y = 0; y < rim * 1.6; y++) {
				String at = s.get(x, y, z);
				if (at == null || !at.startsWith("tuff")) continue;
				double v = y / high + s.noise(x, z, 5, 13) * 0.13 + (1 - ridge(x, z)) * 0.16 - Sketch.smooth(hot(x, z), 1, 4) * 0.35 + 0.35 + Tones.grain(x, y, z) * 0.05;
				String stone = v > 0.52 ? "blackstone" : v > 0.33 ? "cobbled_deepslate" : v > 0.12 ? "tuff" : "andesite";
				s.set(x, y, z, stone + at.substring(4));
			}
		});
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
				s.set(x, h, z, i % 6 == 3 ? "chiseled_polished_blackstone" : "polished_blackstone_brick_wall");
				if (i % 6 == 3) s.set(x, h + 1, z, "campfire[lit=true]");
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
				s.set(x, y - 1, z, "lava");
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
				if (s.toStart((int) x, (int) z) < 4 || hot(x, z) < 3 || !land(x, z)) continue;
				trees.palm(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, (i == 1 ? 11 : 7.5) * m, a + (i - 1) * 0.6, (2 + i) * m);
			}
		}
		// Big leaves in the gullies, where the rain runs down.
		for (int i = 0; i < 7; i++) {
			double a = lava + Math.TAU * (i + 0.5) / 7 + Math.PI / 7, d = foot * 0.98, x = Math.cos(a) * d, z = Math.sin(a) * d;
			boolean way = Math.abs(z) < 7 * m && x < 0 || Math.abs(x) < 7 * m && z < 0;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (way || y > 3 || s.toStart((int) x, (int) z) < 6 || hot(x, z) < 5 || trail(x, z)[0] < 3) continue;
			trees.oak(x, y, z, (i % 2 == 0 ? 0.95 : 0.75) * m, "jungle_wood", "dark_oak", "jungle", "jungle", "mangrove");
		}
		s.disc(r, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!on(x, z, "grass_block") || !s.empty(x, y, z)) return;
			double soft = s.noise(x, z, 6, 11);
			if (soft > 0.4 && s.random.nextInt(3) > 0) s.set(x, y, z, s.random.nextInt(3) == 0 ? "fern" : "short_grass");
			else if (soft > 0.3 && s.random.nextInt(5) == 0) s.set(x, y, z, "azalea");
		});
		canoes();
		// Black stones in the surf.
		for (double[] t : new double[][] {{-0.05, 1.1, 2.4, 5}, {2.4, 1.12, 3.2, 8}, {2.55, 1.08, 1.8, 4}, {-2.4, 1.13, 2.8, 6}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			rocks.outcrop(x, -4, z, t[2] * m, t[3] * m + 4, DARK);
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
}
