package dev.matchpoint;

/** A river that cut a red mountain in two, and an arch of stone that still holds both halves together. */
final class CanyonMap extends Site {
	/** Half of how wide the river's bed is, how wide the two rocks in the middle are and how far away, how high they are, and how wide the ways up are. */
	private final double bed, rock, off, ledge;
	private final int high;
	/** Where people lived in the cliff, where they dug for something, and where a dry side valley comes in. */
	private final double home, mine, gap;
	private static final double FROM = -1.8, TO = 0.65;

	CanyonMap(Sketch s) {
		super(s);
		boolean small = r < 30;
		high = small ? 8 : (int) Math.round(11 * Math.pow(k, 0.5));
		bed = small ? 3.2 : 4.6 * m;
		rock = small ? 4.6 : r * 0.22;
		ledge = small ? 2.6 : 3.6 * m;
		off = bed + rock * 0.85;
		home = quiet(Math.PI - 0.62, Math.PI + 0.62, r * 0.84);
		mine = quiet(0.08, 0.9, r * 0.9);
		gap = quiet(-0.95, -0.25, r * 0.9);
	}

	/** Layers of stone, the same everywhere: dark and red below, paler above, and two thin light ones. */
	private String layer(int x, int y, int z) {
		int at = (int) Math.floor(y + s.noise(x, z, 26, 3) * 1.2 + 0.5);
		if (at < -1) return "brown_terracotta";
		if (at < 2) return "red_terracotta";
		if (at < 6) return "terracotta";
		if (at == 6) return "white_terracotta";
		if (at < 11) return "orange_terracotta";
		if (at < 13) return "terracotta";
		if (at == 13) return "white_terracotta";
		return at < 18 ? "orange_terracotta" : at < 21 ? "terracotta" : "red_terracotta";
	}

	/** The middle of the river at a z. */
	private double bend(double z) {
		return Math.sin(z / r * 3.1) * r * 0.2;
	}

	private double river(double x, double z) {
		return Math.abs(x - bend(z)) / Forms.len(1, Math.cos(z / r * 3.1) * 0.62) - bed - s.noise(x, z, 8, 5) * 0.9;
	}

	/** How far it is from one of the two rocks: they're the same, only turned around. */
	private double rock(double x, double z) {
		if (x < 0) {
			x = -x;
			z = -z;
		}
		double a = Math.atan2(z, x - off);
		return far(x - off, z) - rock * (1 + 0.07 * Math.sin(a * 3 + 0.6) + 0.05 * Math.sin(a * 5)) - s.noise(x, z, 5, 4) * 0.5;
	}

	/** How high the ledge is that winds up around a rock, or less than nothing where there's none. */
	private double way(double x, double z) {
		double out = rock(x, z);
		if (out < 0 || out > ledge) return -1;
		if (x < 0) {
			x = -x;
			z = -z;
		}
		double t = (Math.atan2(z, x - off) - FROM) / (TO - FROM);
		return t < 0 || t > 1.1 ? -1 : Math.min(high, high * t);
	}

	private double wall(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), north = 0.5 - 0.5 * Math.sin(a);
		// Buttresses, with deep shadows in between.
		double edge = r * 1.0 + Math.abs(s.noise(x, z, 8, 7)) * 7 - 2 + 2.6 * Math.sin(a * 3 + 0.8);
		// The cliff where the houses are comes closer.
		double at = apart(a, home) * r;
		edge -= 5 * m * Sketch.smooth(13 * m - at, 0, 5);
		if (d < edge) return 0;
		double top = Forms.mix(7, 19, north * north) + 2.5 * Math.sin(a * 5 + 1) + (d > edge + 5 + s.noise(x, z, 7, 8) * 3 ? 5 * north + 2 : 0);
		top = Math.max(top, 13 * Sketch.smooth(13 * m - at, 0, 3));
		// Dry side valley, just wide enough to look into.
		double along = Math.cos(gap) * x + Math.sin(gap) * z, side = -Math.sin(gap) * x + Math.cos(gap) * z + Math.sin((d - r) * 0.35) * 2;
		if (along > 0 && Math.abs(side) < 2.6 + s.noise(x, z, 5, 9)) return d > r + 9 ? 3 : 0;
		return river(x, z) < 2 + s.noise(x, z, 6, 20) ? 0 : Math.round(top / 3 + s.noise(x, z, 12, 10) * 0.4) * 3 + 1;
	}

	@Override
	void draw() {
		s.bottom = -5;
		ground();
		water(r + 13, (x, z) -> Math.max(river(x, z) + bed * 0.36, 2.6 - s.toStart((int) Math.round(x), (int) Math.round(z))), 0, 3, "smooth_sandstone");
		arch();
		houses();
		mine();
		ladders();
		boulders();
		needles();
		plants();
	}

	/** Pale sand by the river, red sand below the cliffs, and rock in layers. */
	private void ground() {
		int n = r + 15;
		double[][] walls = new double[n * 2 + 1][n * 2 + 1];
		for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) walls[x + n][z + n] = wall(x, z);
		s.disc(r + 13, (x, z, d) -> {
			double way = way(x, z), at = rock(x, z), wet = river(x, z), wall = 0;
			// No thin posts on top of it: every spot has two neighbors that are as high.
			double[] by = {walls[x + n - 1][z + n], walls[x + n + 1][z + n], walls[x + n][z + n - 1], walls[x + n][z + n + 1]};
			java.util.Arrays.sort(by);
			wall = Math.min(walls[x + n][z + n], by[2]);
			double h = Math.max(wall, wet < 0.5 ? 0 : way >= 0 ? way : at < 0 ? high : 0);
			if (s.toStart(x, z) < 3) h = 0;
			boolean half = way >= 0 && h == way && h < high && Math.floorMod((int) Math.round(h * 2), 2) == 1;
			int full = way >= 0 && h == way ? (int) Math.round(h * 2) / 2 : (int) Math.round(h);
			String top = way >= 0 && full > 0 && full < high ? "smooth_red_sandstone" : full > 0 ? "red_sand" : near(x, z) + s.noise(x, z, 5, 11) * 1.6 < 4.2 ? "red_sand" : "sand";
			for (int y = Math.min(s.bottom, full - 3); y < full; y++) s.set(x, y, z, y == full - 1 ? top : full < 1 ? y > -4 && y > full - 3 ? top.equals("sand") ? "sandstone" : "red_sandstone" : "terracotta" : layer(x, y, z));
			if (half) s.set(x, full, z, "smooth_red_sandstone_slab");
			s.floor(x, z, half ? full + 1 : full);
		});
	}

	/** How far it is to the foot of the next cliff. */
	private double near(double x, double z) {
		return Math.min(rock(x, z) - (way(x, z) >= 0 ? ledge : 0), Math.min(9, r * 1.02 - far(x, z)));
	}

	/** The arch over the river, wide enough to fight on. */
	private void arch() {
		double span = bed + rock * 0.55, wide = 2.4 * m + 0.6;
		Forms.Flat top = (x, z) -> high + 1.4 - Math.pow(Math.abs(x) / span, 2) * 1.9;
		Forms.Form f = (x, y, z) -> {
			double t = x / span, half = wide * (1 + 0.5 * t * t) + s.cloud(x, y, z, 4, 14) * 0.7, under = high - 1.6 - Math.pow(Math.abs(t) * 1.2, 2.6) * (high + 1) + s.cloud(x, y, z, 4, 15) * 0.6;
			return Math.max(Math.max(Math.abs(z) - half, Math.abs(x) - span), Math.max(y - top.at(x, z) + 0.5, (under - y) * 0.7));
		};
		sculpt.make(f, -span - 1, -1, -wide * 2 - 2, span + 1, high + 3, wide * 2 + 2, (x, y, z, up, in) -> up > 0.55 && in < 1.1 ? "smooth_red_sandstone" : layer(x, y, z) + "!");
		for (int x = (int) -span; x <= span; x++) for (int z = (int) -wide - 2; z <= wide + 2; z++) {
			int y = high + 4;
			while (y > 1 && s.empty(x, y - 1, z)) y--;
			if (y >= high - 1) s.floor(x, z, y);
		}
		s.heart = s.floor(0, 0);
		// The big one, where the river leaves between the cliffs.
		double gz = -r * 1.04, gx = bend(gz), reach = 15 * m, tall = 24 * m, open = 14 * m;
		Forms.Form big = (x, y, z) -> {
			double t = (x - gx) / reach, half = (2.6 + 1.6 * t * t) * m + s.cloud(x, y, z, 5, 18) * 1.1, crown = tall - Math.pow(Math.abs(t), 2.4) * 8 * m + s.noise(x, z, 6, 19) * 1.2, under = open - Math.pow(Math.abs(t) * 1.45, 2.6) * open + s.cloud(x, y, z, 4, 21) * 1.1;
			return Math.max(Math.max(Math.abs(z - gz) - half, Math.abs(t) * reach - reach), Math.max(y - crown, (under - y) * 0.7));
		};
		sculpt.make(big, gx - reach - 1, -3, gz - 8 * m, gx + reach + 1, tall + 3, gz + 8 * m, (x, y, z, up, in) -> up > 0.6 && in < 1.1 ? "red_sand" : layer(x, y, z), true, false);
	}

	/** Under a roof of rock, out of the sun: a village that was left long ago. */
	private void houses() {
		double c = Math.cos(home), sn = Math.sin(home), wide = 11 * m, deep = 8 * m, front = r * 0.86;
		int tall = 8;
		// The hollow in the cliff.
		Forms.Form hollow = (x, y, z) -> {
			double u = -sn * x + c * z, v = c * x + sn * z - front, t = Sketch.clamp(Math.abs(u) / wide, 0, 1);
			return Math.max(Math.max(Math.abs(u) - wide, v - deep * Math.sqrt(1 - t * t * 0.8)), Math.max(1.5 - y, y - 1.5 - tall * Math.pow(1 - t * t * t, 0.6)));
		};
		double cx = c * (front + 4), cz = sn * (front + 4), out = wide + 4;
		sculpt.cut(hollow, cx - out, 1, cz - out, cx + out, 11, cz + out);
		s.disc(r + 13, (x, z, d) -> {
			double u = -sn * x + c * z, v = c * x + sn * z - front;
			if (Math.abs(u) > wide || v < -1 || v > deep) return;
			if (s.toStart(x, z) < 4) return;
			int y = s.floor(x, z);
			while (y > 0 && s.empty(x, y - 1, z)) y--;
			if (y == 0 && wall(x, z) == 0) {
				// The step in front of it.
				if (v < 0.3) s.set(x, 0, z, "smooth_red_sandstone");
				else for (int h = 0; h < 2; h++) s.set(x, h, z, h == 1 ? "smooth_red_sandstone" : "terracotta");
				s.floor(x, z, v < 0.3 ? 1 : 2);
				return;
			}
			if (hollow.at(x, 3, z) <= 0) {
				s.set(x, 1, z, "smooth_red_sandstone");
				s.floor(x, z, 2);
			}
		});
		int turn = Math.floorMod((int) Math.round((home + Math.PI / 2) / (Math.PI / 2)), 4);
		// Rooms of clay, one on top of the other and no two alike.
		double[][] rooms = {{-7.5, 3.4, 2, 3, 1}, {-3.4, 4.4, 2, 3, 2}, {1, 3.6, 2, 4, 1}, {5.2, 4.2, 2, 3, 2}, {8.8, 3.2, 1, 3, 1}};
		int i = 0;
		for (double[] q : rooms) {
			i++;
			double u = q[0] * m, v = front + q[1] * m;
			int x = (int) Math.round(c * v - sn * u), z = (int) Math.round(sn * v + c * u);
			if (s.toStart(x, z) < 6) continue;
			room(x, 2, z, turn, (int) q[2], (int) q[3], (int) q[4], i);
		}
	}

	private void room(int x, int y, int z, int turn, int half, int high, int floors, int i) {
		Mason.Plot p = new Mason.Plot(s, x, y, z, turn);
		String clay = i % 2 == 0 ? "smooth_sandstone" : "packed_mud";
		for (int f = 0; f < floors; f++) {
			int in = f == 0 ? 0 : 1, h0 = f * high;
			for (int u = -half; u <= half - in; u++) for (int v = in; v <= 4; v++) for (int h = 0; h < high; h++) {
				boolean side = u == -half || u == half - in || v == in || v == 4 || h == high - 1;
				if (side) p.set(u, h0 + h, v, clay);
				else p.clear(u, h0 + h, v);
			}
			// A dark door, a window, and the ends of the beams that carry the roof.
			for (int h = 0; h < 2; h++) p.clear(0, h0 + h, in);
			if (half > 1) p.set(-1 - (f == 0 && half > 2 ? 1 : 0), h0 + 1, in, f == 0 ? clay : "orange_stained_glass");
			for (int u = -half; u <= half - in; u += 2) p.add(u, h0 + high - 1, in - 1, "stripped_dark_oak_log[axis=z]");
			p.set(half - in - 1, h0, 3, "shroomlight");
		}
		for (int h = 0; h < high; h++) if (floors > 1) p.set(half, h, -1, "ladder[facing=south]");
	}

	/** Timber around a dark hole, and a track that comes out of it. */
	private void mine() {
		double c = Math.cos(mine), sn = Math.sin(mine);
		boolean across = Math.abs(c) > Math.abs(sn);
		int dx = across ? (int) Math.signum(c) : 0, dz = across ? 0 : (int) Math.signum(sn), x = (int) Math.round(c * r * 0.86), z = (int) Math.round(sn * r * 0.86);
		int n = 0;
		while (wall(x, z) < 5 && n++ < 16) {
			x += dx;
			z += dz;
		}
		if (n >= 16 || s.toStart(x, z) < 6) return;
		for (int i = -1; i < 9; i++) for (int q = -1; q <= 1; q++) {
			int px = x + dx * i - dz * q, pz = z + dz * i + dx * q;
			for (int y = 0; y < 3; y++) s.clear(px, y, pz);
			s.set(px, -1, pz, "coarse_dirt");
			s.floor(px, pz, 0);
			if (i == 8) for (int y = 0; y < 3; y++) s.set(px, y, pz, "black_concrete");
		}
		for (int i = -1; i < 8; i += 3) for (int q = -2; q <= 2; q++) {
			int px = x + dx * i - dz * q, pz = z + dz * i + dx * q;
			if (Math.abs(q) == 2) for (int y = 0; y < 3; y++) s.set(px, y, pz, "stripped_spruce_log");
			s.set(px, 3, pz, "stripped_spruce_log[axis=" + (across ? "z]" : "x]"));
			if (q == 0 && i >= 2) s.set(px, 2, pz, "lantern[hanging=true]");
		}
		for (int i = -7; i < 8; i++) {
			int px = x + dx * i, pz = z + dz * i;
			if (s.floor(px, pz) != 0 || !s.solid(px, -1, pz) || s.toStart(px, pz) < 3) continue;
			s.set(px, 0, pz, "rail[shape=" + (across ? "east_west]" : "north_south]"));
		}
	}

	/** The short way up, on the side where no ledge is. */
	private void ladders() {
		for (int sgn : new int[] {-1, 1}) {
			int x = (int) Math.round(sgn * off), z = 0;
			while (s.floor(x, z) >= high && Math.abs(z) < r) z += sgn;
			for (int y = 0; y < high; y++) {
				if (!s.solid(x, y, z - sgn)) s.set(x, y, z - sgn, layer(x, y, z - sgn));
				s.set(x, y, z, "ladder[facing=" + (sgn > 0 ? "south]" : "north]"));
			}
		}
	}

	/** Slim towers that the wind left over, each with a hat of harder stone. */
	private void needles() {
		if (r < 30) return;
		for (int side = 0; side < 2; side++) {
			double a = quiet(-0.95, -0.35, r * 0.62) + side * Math.PI, cx = Math.cos(a) * r * 0.62, cz = Math.sin(a) * r * 0.62;
			double[][] at = {{0, 0, 13, 1.7}, {3.6, 2, 9, 1.5}, {-2.4, 3.6, 6.5, 1.3}};
			for (double[] q : at) {
				double x = cx + q[0] * m, z = cz + q[1] * m, high = q[2] * m, wide = q[3] * Math.min(1.3, m);
				if (s.toStart((int) x, (int) z) < 5 || rock(x, z) < ledge + 2 || river(x, z) < 2) continue;
				sculpt.make(Forms.rough(Forms.turned(x, z, -1, high, h -> h > high - 1.6 ? wide * 1.25 : wide * (1.35 - 0.75 * h / high + 0.16 * Math.sin(h * 1.9))), s, 0.3, 2.5, 22), x - 4, 0, z - 4, x + 4, high + 1, z + 4, (px, y, pz, up, in) -> y > high - 1.6 ? "white_terracotta!" : layer(px, y, pz) + "!");
			}
		}
	}

	private static final Tones RED = Tones.of("red_terracotta", "terracotta", "orange_terracotta");

	/** What fell down from the cliffs. */
	private void boulders() {
		for (double[] t : new double[][] {{1.12, 0.93, 3.2, 4}, {2.05, 0.95, 2.6, 3}, {-1.05, 0.84, 2.8, 4}, {-2.2, 0.92, 3.4, 5}, {0.5, 0.6, 1.8, 2}, {0.5 + Math.PI, 0.6, 1.8, 2}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			if (s.toStart((int) x, (int) z) < t[2] * m + 3 || river(x, z) < 3 || rock(x, z) < 6 || apart(t[0], home) * r < 14 * m) continue;
			rocks.outcrop(x, s.floor((int) x, (int) z) - 1, z, t[2] * m, t[3] * m + 1, RED);
		}
	}

	private void plants() {
		// Trees only where the water is.
		for (double[] t : new double[][] {{-0.72, -7, 1.25}, {0.66, 7.5, 1.2}, {0.9, -6.5, 0.85}, {-0.44, 7.5, 0.8}}) {
			double z = r * t[0], x = bend(z) + t[1] * m;
			if (s.toStart((int) x, (int) z) < 5 || s.floor((int) Math.round(x), (int) Math.round(z)) != 0 || river(x, z) < 0.5) continue;
			trees.umbrella(x, 0, z, t[2] * m, "acacia_wood", "oak", "acacia", "acacia");
		}
		s.disc(r + 1, (x, z, d) -> {
			int y = s.floor(x, z);
			double shore = river(x, z) + bed * 0.36;
			if (y != 0 || !s.solid(x, -1, z) || !s.empty(x, 0, z)) return;
			// Grass where the river turns away from, and stones where it turns to.
			double inner = (x - bend(z)) * Math.sin(z / r * 3.1);
			if (shore > 0 && shore < 1.4 + 2.4 * Math.max(0, s.noise(x, z, 9, 16) + 0.35) && inner < 0) {
				s.set(x, -1, z, "grass_block");
				if (s.random.nextInt(3) == 0) s.set(x, 0, z, s.random.nextInt(4) == 0 ? "bush" : "short_grass");
			} else if (shore > 0 && shore < 3.4 * Math.abs(Math.sin(z / r * 3.1)) && inner > 0) s.set(x, -1, z, "gravel");
			else if (d < r * 0.97 && s.noise(x, z, 5, 17) > 0.62 && s.random.nextInt(7) == 0) s.set(x, 0, z, "dead_bush");
		});
		for (double[] t : new double[][] {{1.35, 0.62}, {-0.5, 0.72}, {2.62, 0.66}, {-1.85, 0.66}}) {
			int x = (int) Math.round(Math.cos(t[0]) * r * t[1]), z = (int) Math.round(Math.sin(t[0]) * r * t[1]), y = s.floor(x, z);
			if (s.toStart(x, z) < 4 || y > 0 || river(x, z) < 4 || rock(x, z) < ledge + 3) continue;
			cactus(x, y, z);
		}
	}

	/** One of the tall ones, with arms. */
	private void cactus(int x, int y, int z) {
		int high = 5;
		s.column(x, y, y + high, z, "green_terracotta");
		s.set(x + 1, y + 2, z, "green_terracotta");
		s.column(x + 2, y + 2, y + 4, z, "green_terracotta");
		s.set(x - 1, y + 3, z, "green_terracotta");
		s.column(x - 2, y + 3, y + 5, z, "green_terracotta");
	}
}
