package dev.matchpoint;

/** An old house on a hill where the lights are still on, and nobody has lived there for a long time. */
final class ManorMap extends Site {
	private static final String WALL = "pale_oak_planks", TRIM = "dark_oak_planks", BEAM = "stripped_pale_oak_wood", TILE = "deepslate_tiles", STONE = "stone_bricks", GLASS = "orange_stained_glass";
	private static final int UP = 5;
	/** Half of the house, half of its hall, and the floor it stands on. */
	private final int hx, hz, hall, base;
	private final Mason mason;

	ManorMap(Sketch s) {
		super(s);
		mason = new Mason(s);
		boolean small = r < 30;
		hx = small ? 8 : 13;
		hz = small ? 6 : 9;
		hall = small ? 4 : 6;
		base = small ? 2 : 3;
	}

	/** How far outside of the house a spot is. */
	private double outside(double x, double z) {
		double a = Math.abs(x) - hx, b = Math.abs(z) - hz;
		return Forms.len(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0);
	}

	/** The terrace the house stands on: how far outside of it a spot is. */
	private double terrace(double x, double z) {
		boolean small = r < 30;
		double west = -hx - (small ? 3 : 6), east = hx + (small ? 3 : 12), north = -hz - (small ? 3 : 5), south = hz + (small ? 6 : 8);
		return Math.max(Math.max(west - x, x - east), Math.max(north - z, z - south));
	}

	private double hill(double x, double z) {
		if (terrace(x, z) <= 0) return base - 1;
		return Math.max(0, Math.round((1.4 + s.noise(x, z, 12, 132) * 1.4) * Sketch.smooth(far(x, z), r + 2.5, r + 7)));
	}

	@Override
	void draw() {
		s.bottom = -4;
		land(r + 13, this::hill, (x, y, z) -> "grass_block", (x, y, z) -> "dirt");
		coast(r + 7, r + 13, "stone");
		hem(r + 12, "grass_block", "mossy_cobblestone");
		shade(r + 13, (x, z) -> (far(x, z) - r - 2) * 0.4, "grass_block", "podzol");
		double door = hz + (r < 30 ? 6 : 8);
		path(r + 3, way(1.4, new double[] {-hx - 6, -1}, new double[] {-r * 0.6, 0}, new double[] {-r * 0.68, r * 0.2}), "gravel", "coarse_dirt", STONE);
		if (r >= 30) walk();
		avenue(door);
		if (r >= 34) fountain((int) Math.round((door + s.startRadius) / 2));
		wall();
		house();
		roof();
		tower();
		porch();
		inside();
		if (r >= 30) {
			glasshouse();
			patch();
			well();
		}
		graves();
		fence();
		trees();
		wild();
	}

	/** Around the house and out to the gate runs a walk of gravel, with small blue lights along it. */
	private void walk() {
		s.disc(r - 1, (x, z, d) -> {
			double at = Math.abs(terrace(x, z) - 4.2 - s.noise(x, z, 9, 146) * 1.2) - 1.1 + s.noise(x, z, 3, 147) * 0.5;
			int y = s.floor(x, z);
			if (at > 0.9 || !on(x, z, "grass_block")) return;
			if (at < 0.1) s.set(x, y - 1, z, "gravel");
			else if (s.noise(x, z, 4, 148) > 0.1) s.set(x, y - 1, z, "coarse_dirt");
		});
		int put = 0;
		for (int i = 0; i < 90; i++) {
			double a = i * 2.39996, d = r * (0.45 + 0.5 * ((i * 11 % 37) / 37.0));
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d), y = s.floor(x, z);
			double out = terrace(x, z);
			if (out < 6.1 || out > 7.4 || s.toStart(x, z) < 3 || Math.abs(x) < 9 && z > 0 || !s.free(x, z, 6) || !on(x, z, "grass_block") || put > 12 * k) continue;
			put++;
			s.take(x, z, 7);
			s.set(x, y, z, "stone_brick_wall");
			s.set(x, y + 1, z, "soul_lantern");
		}
	}

	/** Straight from the gate to the door, with lamps on both sides. */
	private void avenue(double from) {
		s.disc(r + 4, (x, z, d) -> {
			if (z < from || Math.abs(x) > 3) return;
			int y = s.floor(x, z) - 1;
			s.set(x, y, z, Math.abs(x) == 3 ? s.random.nextInt(3) == 0 ? "mossy_stone_bricks" : STONE : s.noise(x, z, 3, 140) > 0.35 ? "andesite" : "cobblestone");
		});
		for (int z = (int) from + 5; z < r - 1; z += r < 30 ? 6 : 7) for (int sgn : new int[] {-1, 1}) {
			if (s.toStart(sgn * 5, z) < 2.4) continue;
			int y = s.floor(sgn * 5, z);
			s.set(sgn * 5, y, z, "chiseled_stone_bricks");
			s.set(sgn * 5, y + 1, z, "stone_brick_wall");
			s.set(sgn * 5, y + 2, z, "stone_brick_wall");
			s.set(sgn * 5, y + 3, z, "soul_lantern");
		}
	}

	/** The way goes around it on both sides. There hasn't been water in it for a long time. */
	private void fountain(int z) {
		if (s.toStart(0, z) < 8) return;
		s.around(0, z, -1, 6.6, (x, pz, d) -> {
			int y = s.floor(x, pz);
			if (d > 3.6) s.set(x, y - 1, pz, d > 5.8 ? STONE : s.noise(x, pz, 3, 140) > 0.35 ? "andesite" : "cobblestone");
			else if (d > 2.6) s.set(x, y, pz, "polished_andesite");
			else s.set(x, y - 1, pz, "podzol");
			for (int h = d > 2.6 && d <= 3.6 ? 1 : 0; h < 5; h++) s.clear(x, y + h, pz);
			s.take(x, pz, 1);
		});
		int y = s.floor(0, z);
		s.set(0, y, z, "chiseled_stone_bricks");
		s.column(0, y + 1, y + 2, z, "stone_brick_wall");
		sculpt.make(Forms.turned(0, z, y + 2.6, y + 4.2, h -> 0.9 + (h - y - 2.6) * 0.9), -3, y + 2, z - 3, 3, y + 4, z + 3, (px, py, pz, up, in) -> px > 1 && pz > z ? null : "polished_andesite");
		s.set(0, y + 4, z, "chiseled_stone_bricks");
		s.set(0, y + 5, z, "stone_brick_wall");
		for (int[] at : new int[][] {{1, 1}, {-2, 0}, {0, -2}}) s.add(at[0], y, z + at[1], "dead_bush");
	}

	/** A wall holds the terrace, with a rail on it that has seen better days, and stairs on every side. */
	private void wall() {
		int t = base - 1;
		s.disc(r, (x, z, d) -> {
			double out = terrace(x, z);
			if (out > 0 || out <= -1) return;
			boolean stairs = Math.abs(x) <= 4 || z >= -3 && z <= 2;
			for (int y = -1; y < t; y++) s.set(x, y, z, y == t - 1 ? "polished_andesite" : s.noise(x + z, y, 3, 141) > 0.3 ? "mossy_stone_bricks" : STONE);
			if (stairs) return;
			boolean post = Math.floorMod(x + z, 6) == 0, gone = s.noise(x, z, 7, 142) > 0.62;
			if (!gone) s.set(x, t, z, post ? "stone_bricks" : "stone_brick_wall");
			if (post && !gone) s.set(x, t + 1, z, "stone_brick_slab");
		});
		boolean small = r < 30;
		for (int i = 0; i < t; i++) {
			for (int x = -4; x <= 4; x++) {
				step(x, t - 1 - i, hz + (small ? 7 : 9) + i, "north");
				step(x, t - 1 - i, -hz - (small ? 4 : 6) - i, "south");
			}
			for (int z = -3; z <= 2; z++) {
				step(-hx - (small ? 4 : 7) - i, t - 1 - i, z, "east");
				step(hx + (small ? 4 : 13) + i, t - 1 - i, z, "west");
			}
		}
		for (int sgn : new int[] {-1, 1}) for (int z : new int[] {hz + (small ? 6 : 8), -hz - (small ? 3 : 5)}) {
			s.column(sgn * 5, 0, t + 1, z, STONE);
			s.set(sgn * 5, t + 2, z, z > 0 ? "jack_o_lantern[facing=south]" : "stone_brick_slab");
		}
	}

	// The house

	private static boolean pane(int at, int half) {
		int a = Math.abs(at);
		return a < half - 1 && (half > 8 ? a == 3 || a == 4 || a == 8 || a == 9 : a == 3 || a == 4);
	}

	private void house() {
		int f = base, top = f + UP * 2 - 1;
		for (int x = -hx - 1; x <= hx + 1; x++) for (int z = -hz - 1; z <= hz + 1; z++) {
			for (int y = -1; y < f - 1; y++) s.set(x, y, z, STONE);
			boolean rim = Math.abs(x) > hx || Math.abs(z) > hz;
			s.set(x, f - 1, z, rim ? "polished_andesite" : TRIM);
			s.floor(x, z, f);
		}
		for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
			boolean ex = Math.abs(x) == hx, ez = Math.abs(z) == hz;
			for (int y = f; y < top; y++) s.clear(x, y, z);
			if (!ex && !ez) continue;
			boolean corner = ex && ez;
			int at = ez ? x : z, half = ez ? hx : hz;
			for (int y = f; y <= top; y++) {
				int h = (y - f) % UP;
				boolean band = h == UP - 1, win = !corner && pane(at, half) && h >= 1 && h <= 3;
				s.set(x, y, z, corner || band ? BEAM : win ? GLASS : WALL);
			}
			// Dark frames stand out from the wall.
			if (!corner) for (int floor = 0; floor < 2; floor++) {
				int dx = ex ? Integer.signum(x) : 0, dz = ez ? Integer.signum(z) : 0;
				if (!pane(at, half)) continue;
				String facing = facing(-dx, -dz);
				s.add(x + dx, f + floor * UP + 4, z + dz, "dark_oak_stairs[facing=" + facing + ",half=top]");
				s.add(x + dx, f + floor * UP, z + dz, "dark_oak_slab[type=top]");
			}
		}
		// Ways in on all four sides.
		for (int x = -1; x <= 1; x++) for (int y = f; y < f + 3; y++) {
			s.clear(x, y, hz);
			s.clear(x, y, -hz);
		}
		for (int z = -1; z <= 0; z++) for (int y = f; y < f + 3; y++) {
			s.clear(-hx, y, z);
			s.clear(hx, y, z);
		}
		for (int side : new int[] {-1, 1}) {
			for (int x = -2; x <= 2; x++) step(x, f - 1, side * (hz + 2), side > 0 ? "north" : "south");
			for (int z = -2; z <= 1; z++) step(side * (hx + 2), f - 1, z, side > 0 ? "west" : "east");
		}
	}

	private void step(int x, int y, int z, String facing) {
		for (int b = y + 1; b < y + 4; b++) s.clear(x, b, z);
		s.set(x, y, z, "stone_brick_stairs[facing=" + facing + "]");
		for (int b = -1; b < y; b++) s.set(x, b, z, STONE);
		s.floor(x, z, y + 1);
	}

	/** Steep, with a gable at each end, another one over the door, and tall chimneys. */
	private void roof() {
		Mason.Plot p = new Mason.Plot(s, 0, base, 0, 0);
		double eaves = UP * 2, rise = (hz + 1.7) * (r < 30 ? 1.05 : 1.18);
		mason.gableEnds(p, -hx, -hz, hx, hz, eaves, rise, 1.2, Mason.SWEPT, WALL, BEAM);
		mason.gable(p, -hx, -hz, hx, hz, eaves, rise, 1.2, 1.2, Mason.SWEPT, TILES, TRIM);
		// Beams and a tall window in both gables.
		for (int sgn : new int[] {-1, 1}) for (int z = -hz + 2; z <= hz - 2; z++) {
			if (Math.abs(z) <= 1) for (int h = UP * 2 + 1; h < UP * 2 + 4; h++) s.set(sgn * hx, base + h, z, z == 0 || h < UP * 2 + 3 ? GLASS : BEAM);
			if (Math.abs(z) < hz - 5) s.set(sgn * hx, base + UP * 2 + 4, z, BEAM);
		}
		if (r >= 30) for (int x : new int[] {-8, 9}) {
			if (x > 0) dormer(new Mason.Plot(s, x, base + UP * 2, hz, 0));
			dormer(new Mason.Plot(s, x, base + UP * 2, -hz, 2));
		}
		dormer(new Mason.Plot(s, 0, base + UP * 2, -hz, 2));
		int top = (int) Math.round(base + eaves + rise) + 2;
		for (int[] c : r < 30 ? new int[][] {{hx - 3, -2}} : new int[][] {{hx - 4, -3}, {-hx + 5, -4}}) {
			for (int y = base + UP * 2; y < top; y++) for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) s.set(c[0] + dx, y, c[1] + dz, y == top - 3 ? "polished_deepslate" : "deepslate_bricks");
			for (int dx = -1; dx < 3; dx++) for (int dz = -1; dz < 3; dz++) s.set(c[0] + dx, top, c[1] + dz, "polished_deepslate_slab");
		}
	}

	private static final Tones TILES = Tones.of("deepslate_tiles", "deepslate_tiles", "deepslate_bricks");

	private void dormer(Mason.Plot p) {
		for (int v = 0; v < 4; v++) for (int u = -2; u <= 2; u++) for (int h = 1; h < 4; h++) {
			boolean side = Math.abs(u) == 2;
			if (v == 0) p.set(u, h, v, side ? BEAM : h == 3 && u != 0 ? BEAM : GLASS);
			else if (side) p.set(u, h, v, WALL);
		}
		mason.gable(new Mason.Plot(s, p.wx(-2, 0), p.y, p.wz(-2, 0), p.turn + 1), -4, 0, 0, 4, 4, 3, 1, 0.6, Mason.STRAIGHT, Tones.of(TILE), TILE);
		p.set(0, 4, 0, BEAM);
		p.set(0, 5, 0, BEAM);
		p.set(-1, 4, 0, BEAM);
		p.set(1, 4, 0, BEAM);
	}

	/** At one corner a tower looks over everything, with a roof like a witch's hat. */
	private void tower() {
		int cx = -hx + 1, cz = hz - 1, top = base + UP * 3 + 1;
		double wide = r < 30 ? 2.6 : 4.2;
		sculpt.make(Forms.drum(cx, -1, cz, top, wide, wide), cx - 6, -1, cz - 6, cx + 6, top, cz + 6, (x, y, z, up, in) -> {
			double a = Math.atan2(z - cz, x - cx) / Math.TAU * 8;
			int h = Math.floorMod(y - base, UP);
			if (y < base) return y == base - 1 ? "polished_andesite" : STONE;
			if (h == UP - 1 || y == top) return BEAM;
			return Math.abs(a - Math.round(a)) < 0.2 && h > 0 && h < 4 ? GLASS : WALL;
		});
		// It's hollow, and open to the rooms next to it.
		for (int floor = 0; floor < 3; floor++) sculpt.cut(Forms.drum(cx, base + floor * UP - 0.4, cz, base + floor * UP + 3.4, wide - 1, wide - 1), cx - 5, base + floor * UP, cz - 5, cx + 5, base + floor * UP + 3, cz + 5);
		for (int floor = 0; floor < 2; floor++) sculpt.cut(Forms.box(cx + 1.8, base + floor * UP + 1, cz - 1.8, wide * 0.75, 1.5, wide * 0.75, 0), cx - 1, base + floor * UP, cz - 6, cx + 6, base + floor * UP + 2, cz + 1);
		s.light(cx, base + UP * 2 + 2, cz, 13);
		s.light(cx, base + 2, cz, 11);
		s.light(cx, base + UP + 2, cz, 11);
		sculpt.make(Forms.turned(cx, cz, top - 0.5, top + 14 * m, h -> {
			double t = Sketch.clamp((h - top + 0.5) / (14 * m + 0.5), 0, 1);
			return 0.2 + (wide + 1.3) * Math.pow(1 - t, 1.75);
		}), cx - 7, top, cz - 7, cx + 7, top + 14 * m, cz + 7, (x, y, z, up, in) -> y == top && far(x - cx, z - cz) > wide ? TRIM : TILE);
		s.add(cx, (int) Math.round(top + 14 * m), cz, "lightning_rod[facing=up]");
	}

	/** Posts carry a room over the door that has a gable of its own. */
	private void porch() {
		int f = base, wide = r < 30 ? 3 : 4, deep = 3, z1 = hz + deep;
		Mason.Plot p = new Mason.Plot(s, 0, f, z1, 0);
		for (int u = -wide; u <= wide; u++) for (int v = 0; v < deep; v++) {
			boolean side = Math.abs(u) == wide, front = v == 0, post = front && (side || Math.abs(u) == 2);
			for (int h = -f - 1; h < -1; h++) p.set(u, h, v, STONE);
			p.set(u, -1, v, side || front ? "polished_andesite" : TRIM);
			for (int h = 0; h < UP * 2; h++) p.clear(u, h, v);
			p.floor(u, v, 0);
			if (post) for (int h = 0; h < UP - 1; h++) p.set(u, h, v, h == 0 ? STONE : BEAM);
			else if (side) p.set(u, 0, v, "dark_oak_fence");
			p.set(u, UP - 1, v, side || front ? BEAM : TRIM);
			if (front && !post && Math.abs(u) == 1) p.set(u, UP - 2, v, "dark_oak_stairs[facing=" + (u > 0 ? "east" : "west") + ",half=top]");
			// The room above.
			p.set(u, UP * 2 - 1, v, side || front ? BEAM : TRIM);
			if (side || front) for (int h = UP; h < UP * 2 - 1; h++) p.set(u, h, v, side && front ? BEAM : front && Math.abs(u) <= 2 && h > UP ? u == 0 ? BEAM : GLASS : side && v == 1 && h > UP ? GLASS : WALL);
		}
		for (int u = -2; u <= 2; u++) {
			p.set(u, UP, -1, "dark_oak_slab[type=top]");
			step(u, f - 1, z1 + 1, "north");
		}
		for (int x = -1; x <= 1; x++) for (int y = f + UP; y < f + UP + 3; y++) s.clear(x, y, hz);
		Mason.Plot q = new Mason.Plot(s, p.wx(-wide, 0), p.y, p.wz(-wide, 0), 1);
		double rise = (wide + 1.5) * 1.5;
		mason.gableEnds(q, -deep - 3, 0, 0, wide * 2, UP * 2, rise, 1, Mason.SWEPT, WALL, BEAM);
		mason.gable(q, -deep - hz + 1, 0, 0, wide * 2, UP * 2, rise, 1, 0.9, Mason.SWEPT, TILES, TRIM);
		for (int u = -1; u <= 1; u++) for (int h = UP * 2 + 1; h < UP * 2 + 4; h++) if (Math.abs(u) + Math.max(0, h - UP * 2 - 2) < 2) p.set(u, h, 0, GLASS);
		s.light(0, f + UP + 2, hz + 1, 12);
		s.set(0, f + 3, hz + 2, "lantern[hanging=true]");
	}

	/** A hall as high as the house, with a gallery around it, and two rooms on each side of every floor. */
	private void inside() {
		int f = base, up = f + UP, open = hall - 3, first = r < 30 ? 0 : -2, last = first - UP;
		for (int x = -hx + 1; x < hx; x++) for (int z = -hz + 1; z < hz; z++) {
			boolean mid = Math.abs(x) < hall;
			s.set(x, f - 1, z, mid ? Math.abs(x) <= 1 ? "red_wool" : (x + z & 1) == 0 ? "polished_deepslate" : "calcite" : TRIM);
			boolean gap = Math.abs(x) <= open && z > last && z < hz - 2;
			if (!gap) s.set(x, up - 1, z, mid && Math.abs(x) <= open + 1 && z >= last && z <= hz - 2 && !(Math.abs(x) <= 1 && z < 0) ? BEAM : TRIM);
			else s.clear(x, up - 1, z);
			s.set(x, up + UP - 1, z, TRIM);
			// Rails along the gallery.
			if (!gap && mid && (Math.abs(x) == open + 1 && z > last && z < hz - 2 || Math.abs(x) <= open + 1 && (z == hz - 2 || z == last && Math.abs(x) > 1))) s.set(x, up, z, "dark_oak_fence");
			// Walls between the rooms.
			boolean side = Math.abs(x) == hall, cross = !mid && z == 0;
			if (side || cross) for (int floor = 0; floor < 2; floor++) for (int y = 0; y < UP - 1; y++) {
				boolean door = y < 3 && (side ? Math.abs(Math.abs(z) - hz / 2) <= 1 : Math.abs(Math.abs(x) - (hall + hx) / 2) <= 1);
				if (door) s.clear(x, f + floor * UP + y, z);
				else s.set(x, f + floor * UP + y, z, y == UP - 2 || side && cross ? BEAM : y == 0 ? TRIM : "white_terracotta");
			}
		}
		// The big stairs.
		for (int i = 0; i < UP; i++) for (int x = -1; x <= 1; x++) {
			int z = first - i;
			s.set(x, f + i, z, "dark_oak_stairs[facing=north]");
			for (int y = f; y < f + i; y++) s.set(x, y, z, TRIM);
			for (int y = f + i + 1; y < f + i + 4; y++) s.clear(x, y, z);
		}
		for (int x = -1; x <= 1; x++) for (int z = last; z > -hz; z--) s.set(x, up - 1, z, "red_wool");
		// One light for all of the hall.
		int cz = hz / 2 - 1, high = up + 1;
		for (int y = high; y < up + UP - 1; y++) s.set(0, y, cz, "iron_chain");
		for (int[] d : SIDES) {
			s.set(d[0], high, cz + d[1], "dark_oak_fence");
			s.set(d[0], high + 1, cz + d[1], "candle[candles=3,lit=true]");
		}
		s.set(0, high, cz, "shroomlight");
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) for (int floor = 0; floor < 2; floor++) s.light(sx * (hall + hx) / 2, f + floor * UP + 2, sz * hz / 2, 12);
		s.light(0, f + 2, hz - 3, 12);
		s.light(0, up + 2, -hz + 3, 12);
		furniture(f, up);
		s.heart = f;
	}

	private void furniture(int f, int up) {
		int in = hall + 1, out = hx - 1, mid = (in + out) / 2;
		// Books from the floor to the ceiling.
		for (int x = -out; x <= -in; x++) if (Math.abs(-x - mid) > 1 || r > 30) for (int y = f; y < f + 3; y++) if (Math.abs(x + mid) > 1) s.set(x, y, -hz + 1, "bookshelf");
		for (int z = -hz + 2; z < -2; z++) if (s.solid(-hx, f + 1, z) && !pane(z, hz)) for (int y = f; y < f + 3; y++) s.set(-out, y, z, "bookshelf");
		if (r < 30) return;
		// A long table that's still set.
		for (int z = 3; z <= 6; z++) for (int x = mid; x <= mid + 1; x++) s.set(x, f, z, "dark_oak_slab[type=top]");
		for (int z = 3; z <= 6; z += 3) s.set(mid, f + 1, z, "candle[candles=2,lit=true]");
		for (int z = 3; z <= 6; z += 1) if (z % 2 == 1) {
			s.set(mid - 1, f, z, "dark_oak_stairs[facing=west]");
			s.set(mid + 2, f, z, "dark_oak_stairs[facing=east]");
		}
		// The kitchen.
		for (int x = in + 1; x < out; x++) s.set(x, f, -hz + 1, x == mid ? "cauldron" : x == mid + 1 ? "smoker[facing=south]" : "polished_andesite");
		// Four posts and a red blanket upstairs.
		for (int sgn : new int[] {-1, 1}) {
			int x0 = sgn > 0 ? out - 3 : -out, z0 = -hz + 1;
			for (int x = x0; x < x0 + 4; x++) for (int z = z0; z < z0 + 4; z++) {
				boolean post = (x == x0 || x == x0 + 3) && (z == z0 || z == z0 + 3);
				s.set(x, up, z, post ? BEAM : z == z0 ? "white_wool" : "red_wool");
				if (post) for (int y = up + 1; y < up + 4; y++) s.set(x, y, z, "dark_oak_fence");
			}
		}
	}

	/** Glass and iron next to the house. What grew in here never stopped. */
	private void glasshouse() {
		int f = base, x0 = hx + 1, x1 = hx + 8, half = 5, mid = -1;
		double wide = half + 0.5;
		for (int x = x0; x <= x1; x++) for (int z = mid - half; z <= mid + half; z++) {
			int off = Math.abs(z - mid);
			double end = x > x1 - 3 ? x1 - 3 + 3.5 : 99;
			boolean rib = Math.floorMod(x - x1, 3) == 0, rim = off == half || x == x1;
			for (int y = -1; y < f - 1; y++) s.set(x, y, z, STONE);
			s.set(x, f - 1, z, rim ? "polished_andesite" : off <= 1 ? "polished_andesite" : "podzol");
			s.floor(x, z, f);
			for (int y = f; y < f + 9; y++) {
				double d = y < f + 4 ? off : Forms.len(off, y - f - 3.5);
				s.clear(x, y, z);
				boolean skin = d <= wide && d > wide - 1.02, gable = x == x1 && d <= wide;
				if (!skin && !gable) continue;
				boolean door = off <= 1 && y < f + 3 && gable && !skin;
				if (door) continue;
				boolean gone = y > f + 1 && s.noise(x + y, z, 2.2, 143) > 0.6;
				if (!gone || rib || y == f + 4) s.set(x, y, z, y == f ? STONE : rib && skin || gable && off == 2 && y < f + 5 || y == f + 4 ? "dark_oak_planks" : "light_gray_stained_glass");
			}
		}
		for (int z = -2; z <= 1; z++) for (int y = f; y < f + 3; y++) s.clear(hx, y, z);
		for (int z = mid - 1; z <= mid + 1; z++) step(x1 + 1, f - 1, z, "west");
		// One tree grew up to the roof and through it.
		trees.oak(x0 + 4, f, mid - 3, 0.62, "dark_oak_wood", "dark_oak", "dark_oak", "azalea");
		for (int x = x0; x < x1; x++) for (int z = mid - half + 1; z < mid + half; z++) if (Math.abs(z - mid) > 1 && s.empty(x, f, z)) s.set(x, f, z, switch (s.random.nextInt(4)) {
			case 0 -> "azalea_leaves[persistent=true]";
			case 1 -> "large_fern[half=lower]";
			default -> "fern";
		});
		for (int x = x0; x < x1; x++) for (int z = mid - half + 1; z < mid + half; z++) if ("large_fern[half=lower]".equals(s.get(x, f, z))) s.set(x, f + 1, z, "large_fern[half=upper]");
		s.light(x0 + 3, f + 3, mid, 11);
	}

	/** Pumpkins in rows, and someone made of straw who watches them. */
	private void patch() {
		int cx = (int) Math.round(r * 0.6), cz = (int) Math.round(r * 0.44);
		for (int i = 0; i < 8 && s.toStart(cx, cz) < 7; i++) cz -= 1;
		for (int x = -6; x <= 6; x++) for (int z = -4; z <= 4; z++) {
			int wx = cx + x, wz = cz + z, y = s.floor(wx, wz);
			boolean rim = Math.abs(x) == 6 || Math.abs(z) == 4;
			if (terrace(wx, wz) < 2 || s.toStart(wx, wz) < 2) continue;
			if (rim) {
				if (!(z == 4 && Math.abs(x) <= 1) && !(x == -6 && Math.abs(z) <= 1)) s.set(wx, y, wz, "dark_oak_fence");
				continue;
			}
			s.set(wx, y - 1, wz, z % 2 == 0 ? "coarse_dirt" : "podzol");
			if (z % 2 == 0 && Math.floorMod(x + z / 2, 3) == 0 && (x != 0 || z != 0)) s.set(wx, y, wz, s.random.nextInt(4) == 0 ? "jack_o_lantern[facing=south]" : "pumpkin");
		}
		int y = s.floor(cx, cz);
		s.set(cx, y, cz, "dark_oak_fence");
		s.set(cx, y + 1, cz, "hay_block");
		s.set(cx - 1, y + 1, cz, "dark_oak_fence");
		s.set(cx + 1, y + 1, cz, "dark_oak_fence");
		s.set(cx, y + 2, cz, "carved_pumpkin[facing=south]");
	}

	/** Deep, and with no bucket. */
	private void well() {
		int cx = (int) Math.round(r * 0.44), cz = (int) Math.round(-r * 0.62);
		for (int i = 0; i < 8 && s.toStart(cx, cz) < 6; i++) cx -= 1;
		int y = s.floor(cx, cz);
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			double d = far(x, z);
			if (d < 3.4) s.set(cx + x, y - 1, cz + z, "cobblestone");
			if (d < 1.2) {
				s.open(cx + x, cz + z, y - 4);
				s.set(cx + x, y - 3, cz + z, "water");
				s.set(cx + x, y - 2, cz + z, "water");
				s.set(cx + x, y - 1, cz + z, "water");
				s.set(cx + x, y, cz + z, "water");
			} else if (d < 2.4) s.set(cx + x, y, cz + z, "mossy_stone_bricks");
		}
		for (int sgn : new int[] {-1, 1}) for (int h = 1; h < 4; h++) s.set(cx + sgn * 2, y + h, cz, "dark_oak_fence");
		mason.gable(new Mason.Plot(s, cx, y, cz, 0), -2, -1, 2, 1, 4, 2, 0.6, 0.4, Mason.STRAIGHT, TILES, TRIM);
		for (int x = -1; x <= 1; x++) s.set(cx + x, y + 3, cz, "stripped_dark_oak_log[axis=x]");
		s.set(cx, y + 2, cz, "iron_chain");
	}

	// The grounds

	/** Rows of stones, and a small house of stone at the end of them. */
	private void graves() {
		double cx = -r * 0.62, cz = r * 0.34;
		int n = 0;
		for (int row = 0; row < (r < 30 ? 2 : (int) Math.round(6 * m)); row++) for (int i = 0; i < (r < 30 ? 3 : (int) Math.round(6 * m * m)); i++) {
			int x = (int) Math.round(cx - 8 + i * 3), z = (int) Math.round(cz - 4 + row * 3.8);
			if (s.toStart(x, z) < 3.2 || terrace(x, z) < 6 || far(x, z) > r - 2) continue;
			int y = s.floor(x, z);
			switch (n++ % 4) {
				case 0 -> {
					s.set(x, y, z, STONE);
					s.set(x, y + 1, z, "stone_brick_slab");
				}
				case 1 -> {
					s.set(x, y, z, "polished_andesite");
					s.set(x, y + 1, z, "stone_brick_wall");
					s.set(x, y + 2, z, "stone_brick_slab");
				}
				case 2 -> s.set(x, y, z, "mossy_stone_brick_stairs[facing=south]");
				default -> {
					s.set(x, y, z, "chiseled_stone_bricks");
					s.set(x, y + 1, z, "candle[candles=2,lit=true]");
				}
			}
			for (int d = 1; d < 3; d++) if (on(x, z + d, "grass_block") || on(x, z + d, "podzol")) s.set(x, s.floor(x, z + d) - 1, z + d, "coarse_dirt");
		}
		if (r < 30) return;
		int x = (int) Math.round(-r * 0.62), z = (int) Math.round(r * 0.34 - 10);
		for (int off = 0; off < 8 && s.toStart(x, z - 3) < 6; off++) x += 1;
		Mason.Plot p = new Mason.Plot(s, x, s.floor(x, z), z, 0);
		for (int u = -3; u <= 3; u++) for (int v = 0; v <= 7; v++) {
			boolean rim = Math.abs(u) == 3 || v == 7 || v == 1;
			p.set(u, -1, v, "polished_andesite");
			p.set(u, -2, v, STONE);
			for (int h = 0; h < 5; h++) {
				p.clear(u, h, v);
				if (v == 0 && Math.abs(u) != 3 && Math.abs(u) != 2) continue;
				if (v == 0) p.set(u, h, v, h == 0 || h == 4 ? "chiseled_stone_bricks" : Math.abs(u) == 2 ? "stone_brick_wall" : null);
				else if (rim && !(v == 1 && Math.abs(u) <= 1 && h < 3)) p.set(u, h, v, h == 4 ? "polished_andesite" : STONE);
				if (p.get(u, h, v) == null && h == 4) p.set(u, h, v, "polished_andesite");
			}
		}
		mason.gableEnds(new Mason.Plot(s, p.wx(-3, 0), p.y, p.wz(-3, 0), 1), -7, 0, 0, 6, 5, 3, 0.4, Mason.STRAIGHT, STONE, null);
		mason.gable(new Mason.Plot(s, p.wx(-3, 0), p.y, p.wz(-3, 0), 1), -7, 0, 0, 6, 5, 3, 0.4, 0.4, Mason.STRAIGHT, Tones.of(TILE), "polished_andesite");
		p.set(0, 0, 5, "polished_deepslate");
		p.set(0, 1, 5, "soul_lantern");
	}

	/** Iron between stone posts, all around, with a gate where the path leaves. */
	private void fence() {
		double d = r + 2.5;
		int count = (int) Math.round(Math.TAU * d / 7);
		s.disc(d + 1, (x, z, at) -> {
			if (Math.abs(at - d) > 0.55 || Math.abs(x) < 3 && z > 0) return;
			int y = s.floor(x, z);
			s.set(x, y, z, "stone_brick_wall");
			for (int h = 1; h < 3; h++) s.set(x, y + h, z, "iron_bars");
		});
		for (int i = 0; i < count; i++) {
			double a = Math.PI / 2 + Math.TAU * (i + 0.5) / count;
			pillar((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d), 4, false);
		}
		for (int sgn : new int[] {-1, 1}) pillar(sgn * 4, (int) Math.round(Math.sqrt(d * d - 16)), 5, true);
	}

	private void pillar(int x, int z, int high, boolean lamp) {
		int y = s.floor(x, z);
		s.column(x, y, y + high - 1, z, STONE);
		s.set(x, y + high, z, lamp ? "soul_lantern" : "stone_brick_slab");
		if (lamp) s.set(x, y + high - 1, z, "chiseled_stone_bricks");
	}

	private void trees() {
		double[][] dead = r < 30 ? new double[][] {{-0.75, 0.72, 1.1}} : new double[][] {{0.8, 0.84, 1.05}, {2.35, 0.8, 1.0}, {-2.3, 0.82, 1.15}, {-0.35, 0.86, 0.9}};
		// Bigger grounds have more of them.
		int more = (int) Math.round((k - 1) * 9);
		if (more > 0) {
			java.util.List<double[]> all = new java.util.ArrayList<>(java.util.Arrays.asList(dead));
			for (int i = 0; i < more; i++) all.add(new double[] {1.1 + i * 2.39996, any(0.6, 0.92), any(0.7, 1.05)});
			dead = all.toArray(double[][]::new);
		}
		for (double[] t : dead) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			for (int i = 0; i < 10 && (s.toStart((int) x, (int) z) < 4 || Math.abs(x) < 6 || terrace(x, z) < 2); i++) {
				t[0] += 0.05;
				x = Math.cos(t[0]) * r * t[1];
				z = Math.sin(t[0]) * r * t[1];
			}
			if (s.toStart((int) x, (int) z) < 4 || terrace(x, z) < 2) continue;
			double bx = x, bz = z;
			shade(r, (a, b) -> 4.5 * m - far(a - bx, b - bz), "grass_block", "podzol");
			trees.dead(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, "dark_oak");
			s.around((int) Math.round(x), (int) Math.round(z), -1, 7 * m, (a, b, d) -> {
				int y = s.floor(a, b);
				if (s.empty(a, y, b) && s.solid(a, y - 1, b) && s.toStart(a, b) > 2 && s.noise(a, b, 4, 149) > d / (7 * m) * 1.4 - 0.75) s.set(a, y, b, "leaf_litter[segment_amount=" + (d < 4 * m ? 4 : 2 + s.random.nextInt(2)) + "]");
			});
		}
		// A black forest, thicker in some places than in others.
		int count = (int) Math.round(52 * k);
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * i / count + any(-0.05, 0.05), d = r + 5.5 + (i * 5 % 3) * 3, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (Math.abs(x) < 9 && z > 0 || s.noise(x, z, 16, 144) > 0.62 || !land(x, z)) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (i % 9 == 4) trees.dead(x, y, z, 1.3 * m, "dark_oak");
			else trees.fir(x, y, z, any(12, 19) * m, any(3.2, 4.3) * m, false, "dark_oak", "spruce", "spruce");
		}
	}

	/** What came back after the gardener left: thorns, dead leaves, and the things that nobody picked up. */
	private void wild() {
		shade(r + 2, (x, z) -> s.noise(x, z, 11, 145) - 0.72, "grass_block", "podzol");
		// The hedge along the way to the door, with holes in it.
		int door = hz + (r < 30 ? 8 : 10);
		for (int z = door; z < r - 2; z++) for (int sgn : new int[] {-1, 1}) for (int w = 0; w < 2; w++) {
			int x = sgn * (6 + w);
			if (s.toStart(x, z) < 4 || s.noise(sgn * 30, z, 3.5, 147) > 0.3 || s.floor(x, z) != 0 || !s.empty(x, 0, z)) continue;
			s.set(x, 0, z, Trees.leaves("dark_oak"));
			if (s.noise(sgn * 30, z, 3.5, 147) < 0) s.set(x, 1, z, Trees.leaves("dark_oak"));
		}
		int[] n = {0};
		fill(r - 1, (int) Math.round(18 * k * k), 3.2, 5.6, (x, y, z, room) -> {
			switch (n[0]++ % 6) {
				case 0, 3 -> {
					// Thorns: a tangle of branches with few leaves.
					bush(x, y, z, 1.7 * m, 1.6, "dark_oak", "spruce");
					for (int i = 0; i < 5; i++) {
						double a = i * 1.3 + x, d = 1.2 + i % 3 * 0.7;
						int px = (int) Math.round(x + Math.cos(a) * d), pz = (int) Math.round(z + Math.sin(a) * d);
						for (int h = 0; h < 2 + i % 2; h++) s.add(px, s.floor(px, pz) + h, pz, "dark_oak_fence");
					}
					drift(x, z, 4 * m, 0.4, "dead_bush", "short_dry_grass", "short_grass");
				}
				case 1 -> {
					// A mound that leans, with a stone that leans even more.
					for (int dx = -1; dx <= 1; dx++) for (int dz = -2; dz <= 1; dz++) if (Math.abs(dx) + Math.abs(dz) < 3) s.set(x + dx, y - 1, z + dz, "coarse_dirt");
					s.set(x, y, z - 2, "mossy_stone_bricks");
					s.set(x, y + 1, z - 2, "mossy_stone_brick_stairs[facing=" + (x % 2 == 0 ? "east" : "west") + "]");
					s.set(x, y, z, "podzol");
					s.set(x, y, z + 1, "coarse_dirt");
					drift(x, z, 3.4 * m, 0.45, "short_dry_grass", "dead_bush", "wither_rose");
				}
				case 2 -> {
					boulder(x, y, z, 1.5 * m, 1.8 * m, Rocks.GRAY, "moss_block");
					drift(x, z, 3.6 * m, 0.5, "short_dry_grass", "fern", "short_grass");
				}
				case 4 -> {
					// A trunk that fell a long time ago.
					double a = any(0, 6), c = Math.cos(a), q = Math.sin(a);
					trees.wood(new double[][] {{x - c * 3.2, y + 0.1, z - q * 3.2, 0.85}, {x + c * 3.2, y + 0.1, z + q * 3.2, 0.65}}, "dark_oak_wood");
					drift(x, z, 4 * m, 0.4, "brown_mushroom", "red_mushroom", "short_grass", "fern");
				}
				default -> drift(x, z, 4.6 * m, 0.5, "short_dry_grass", "short_grass", "dead_bush", "short_grass");
			}
		}, "grass_block", "podzol");
	}
}
