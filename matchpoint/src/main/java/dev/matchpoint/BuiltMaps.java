package dev.matchpoint;

/** Maps people built: stone, streets, walls and towers. */
final class BuiltMaps extends Drawn {
	BuiltMaps(Sketch s) {
		super(s);
	}

	// Colosseum

	/** Straight-up fighting on open sand, with a crowd's worth of stone around it. */
	void colosseum() {
		double emblem = Math.max(5, r * 0.3);
		s.ground(r + 2, (x, z, d) -> 0, (x, y, z) -> {
			double d = Math.hypot(x, z), a = angle(x, z);
			// A sun in the middle and a ring near the edge, worn away in places.
			boolean worn = s.noise(x, z, 4, 1) > 0.45;
			boolean ray = d > 5 && d < emblem + 2 && Math.abs(Math.sin(a * 6)) * d < 1.5 - (d - 5) * 0.12;
			boolean ring = Math.abs(d - emblem - 3) < 0.6 || Math.abs(d - r + 3) < 0.6;
			if (!worn && (ray || ring)) return ray ? "red_sandstone" : "smooth_red_sandstone";
			double n = s.noise(x, z, 7, 2);
			return n > 0.5 ? "smooth_sandstone" : n < -0.62 ? "red_sand" : "sand";
		}, (x, y, z) -> "sandstone");
		// The stage in the middle: one step up, with a fire on every corner.
		s.disc(4.4, (x, z, d) -> {
			if (d > 3.4) s.set(x, 0, z, stairs("smooth_sandstone", facing(-x, -z)));
			else {
				s.set(x, 0, z, d < 1.2 ? "chiseled_red_sandstone" : (x + z & 1) == 0 ? "cut_sandstone" : "smooth_sandstone");
				s.floor(x, z, 1);
			}
		});
		s.take(0, 0, 5.5);
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 4, 7);
			brazier(p[0], 0, p[1], "cut_sandstone", "sandstone_wall");
			s.take(p[0], p[1], 1.5);
		}
		// Two rings of columns. Time has not been kind to all of them.
		int columns = Math.max(6, (int) Math.round(r / 4.0));
		for (int i = 0; i < columns; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / columns, r * 0.44);
			column(p[0], 0, p[1], i % 3 == 1 ? 2 + s.random.nextInt(2) : 6);
			s.take(p[0], p[1], 2.5);
		}
		if (r >= 32) for (int i = 0; i < columns; i++) {
			int[] p = s.polar(Math.TAU * i / columns + 0.06, r * 0.82);
			if (s.toStart(p[0], p[1]) > 5) column(p[0], 0, p[1], i % 2 == 0 ? 1 + s.random.nextInt(3) : 5);
			s.take(p[0], p[1], 2.5);
		}
		// Fallen pieces, crates and spears to duck behind.
		s.spread(150, 2, 9, r - 4, (x, y, z) -> {
			switch (s.random.nextInt(4)) {
				case 0 -> {
					boolean alongX = s.random.nextBoolean();
					for (int i = 0; i < 4; i++) s.set(x + (alongX ? i - 2 : 0), y, z + (alongX ? 0 : i - 2), "quartz_pillar[axis=" + (alongX ? "x" : "z") + "]");
					s.set(x + (alongX ? 2 : 1), y, z + (alongX ? 1 : 2), "smooth_quartz_slab");
				}
				case 1 -> {
					s.set(x, y, z, "barrel");
					s.set(x + 1, y, z, "barrel[facing=up]");
					s.set(x, y + 1, z, "barrel[facing=up]");
					s.set(x, y, z + 1, "hay_block");
				}
				case 2 -> s.rock(x, y, z, 1.4, (a, b, c) -> s.mostly("cut_sandstone", 2, "smooth_sandstone", "sandstone"));
				default -> {
					for (int i = -1; i <= 1; i++) s.set(x + i, y, z, "sandstone_wall");
					s.set(x, y + 1, z, "chiseled_sandstone");
					s.set(x + 1, y + 1, z, "sandstone_slab");
				}
			}
		});
		s.sprinkle(0.006, 6, r - 1, (x, y, z) -> s.set(x, y, z, "dead_bush"));

		// The wall around the sand, with gates the beasts come through.
		int gates = 4;
		s.ring(r, r + 1.7, (x, z, d) -> {
			double gate = beside(x, z, gates, Math.PI / 4);
			for (int y = 0; y < 6; y++) {
				if (gate < 2.2 && y < 4 - (gate > 1.4 ? 1 : 0)) {
					s.set(x, y, z, d < r + 0.8 ? "iron_bars" : "black_concrete");
					continue;
				}
				boolean post = beside(x, z, Math.max(12, r / 2), 0) < 0.8;
				s.set(x, y, z, y == 5 ? "cut_sandstone" : y == 0 ? "smooth_sandstone" : post ? "chiseled_sandstone" : s.mostly("sandstone", 5, "cut_sandstone", "smooth_sandstone"));
			}
			if (d < r + 0.8) s.set(x, 6, z, gate < 4 ? "smooth_red_sandstone_slab" : "smooth_sandstone_slab");
		});
		for (String side : new String[] {"north", "south", "east", "west"}) {
			int bx = side.equals("east") ? -r : side.equals("west") ? r : 0, bz = side.equals("south") ? -r : side.equals("north") ? r : 0;
			for (int off = -3; off <= 3; off += 3) {
				int x = bx == 0 ? off : bx, z = bz == 0 ? off : bz;
				// The banner hangs on whichever block of the wall is behind it.
				int inX = (int) Math.signum(-bx), inZ = (int) Math.signum(-bz);
				while (s.solid(x, 4, z)) {
					x += inX;
					z += inZ;
				}
				if (s.empty(x, 4, z)) s.set(x, 4, z, (off == 0 ? "yellow" : "red") + "_wall_banner[facing=" + side + "]");
			}
		}
		// Rows and rows of seats, stairs between them, and cloth over the best ones.
		int rows = 9;
		s.ring(r + 1.7, r + 3 + rows, (x, z, d) -> {
			int row = Math.max(0, (int) (d - r - 2.4)), y = 5 + row / 2 + row / 4;
			boolean aisle = beside(x, z, 12, 0.13) < 1.1;
			for (int up = Math.max(0, y - 3); up < y; up++) s.set(x, up, z, "sandstone");
			s.set(x, y, z, row % 2 == 0 && !aisle ? stairs("smooth_sandstone", facing(x, z)) : aisle ? "smooth_red_sandstone" : "cut_sandstone");
			if (!aisle && row % 2 == 1 && s.random.nextInt(9) == 0) s.set(x, y + 1, z, s.pick("red", "white", "yellow", "orange", "light_blue") + "_carpet");
		});
		int crown = r + 3 + rows, arches = Math.max(20, (int) (crown * 0.95));
		s.ring(crown, crown + 1.6, (x, z, d) -> {
			double post = beside(x, z, arches, 0);
			for (int y = 0; y <= 19; y++) {
				boolean opening = post > 1.5 && (y > 11 && y < 16 || y == 16 && post > 2.4);
				if (opening) continue;
				s.set(x, y, z, y == 11 || y == 18 ? "smooth_sandstone" : y == 19 ? "chiseled_sandstone" : post < 0.7 ? "quartz_pillar" : "sandstone");
			}
			if (post < 0.7) s.set(x, 20, z, "smooth_sandstone_slab");
		});
		s.ring(crown - 6, crown, (x, z, d) -> {
			int stripe = (int) Math.floor((angle(x, z) + Math.PI) / Math.TAU * arches / 2);
			if (stripe % 3 == 2) return;
			int y = 17 - (int) Math.round((crown - d) * 0.35);
			s.set(x, y, z, stripe % 3 == 0 ? "red_wool" : "white_wool");
		});
		s.glow(9, 5, 11);
	}

	// Lava Bridges

	/** A fortress in a lake of lava. Control the middle, and mind your step. */
	void lavaBridges() {
		s.disc(r + 14, (x, z, d) -> {
			s.set(x, -4, z, d > r + 1 ? "netherrack" : s.mostly("netherrack", 3, "blackstone", "magma_block"));
			s.set(x, -3, z, "lava");
			s.set(x, -2, z, "lava");
			s.floor(x, z, -1);
		});
		int middle = r < 30 ? 6 : 8;
		Block brick = (x, y, z) -> s.mostly("polished_blackstone_bricks", 4, "cracked_polished_blackstone_bricks", "blackstone");
		// The keep in the middle: two floors, open arches on every side, and a throne.
		s.disc(middle, (x, z, d) -> {
			for (int y = -4; y < 0; y++) s.set(x, y, z, y == -1 ? d > middle - 1 ? "polished_blackstone" : (x + z) % 3 == 0 ? "red_nether_bricks" : brick.at(x, y, z) : "blackstone");
			s.floor(x, z, 0);
		});
		int half = middle - 3;
		for (int[] c : new int[][] {{-half, -half}, {half, -half}, {-half, half}, {half, half}}) {
			s.column(c[0], 0, 9, c[1], "polished_blackstone_bricks");
			s.set(c[0], 3, c[1], "chiseled_polished_blackstone");
			s.set(c[0], 10, c[1], "polished_blackstone_brick_wall");
			s.set(c[0], 11, c[1], "soul_lantern");
		}
		s.box(-half - 1, 4, -half - 1, half + 1, 4, half + 1, (x, y, z) -> {
			int out = Math.max(Math.abs(x), Math.abs(z));
			if (out <= 1 && z != -1) return null;
			return out == half + 1 ? "polished_blackstone" : (x + z & 1) == 0 ? "red_nether_bricks" : "nether_bricks";
		});
		for (int a = -half - 1; a <= half + 1; a++) for (int b : new int[] {-half - 1, half + 1}) if (Math.floorMod(a, 2) == 0 && Math.abs(a) > 1) {
			s.set(a, 5, b, "nether_brick_wall");
			s.set(b, 5, a, "nether_brick_wall");
		}
		for (int a = -half + 1; a < half; a++) for (int b : new int[] {-half, half}) {
			if (Math.abs(a) == half - 1) {
				s.set(a, 3, b, "polished_blackstone_brick_stairs[facing=" + (a > 0 ? "east" : "west") + ",half=top]");
				s.set(b, 3, a, "polished_blackstone_brick_stairs[facing=" + (a > 0 ? "south" : "north") + ",half=top]");
			}
		}
		// Steps inside, up through the hole.
		for (int step = 0; step < 5; step++) {
			int z = half - 1 - step;
			for (int x = -half + 1; x <= -half + 2; x++) {
				if (z < -half + 1) continue;
				s.set(x, step, z, "nether_brick_stairs[facing=north]");
				for (int y = 0; y < step; y++) s.set(x, y, z, "nether_bricks");
				for (int y = step + 1; y < step + 4; y++) if (y >= 4) s.clear(x, y, z);
			}
		}
		s.set(0, 0, 0, "gilded_blackstone");
		s.set(0, 1, 0, "polished_blackstone_brick_stairs[facing=north]");
		s.set(0, 2, -1, "gold_block");
		s.set(0, 1, -1, "gilded_blackstone");
		s.set(0, 0, -1, "gilded_blackstone");
		s.set(-1, 1, 0, "polished_blackstone_brick_wall");
		s.set(1, 1, 0, "polished_blackstone_brick_wall");
		for (int side : new int[] {-1, 1}) s.set(side, 0, 0, "polished_blackstone_bricks");
		s.take(0, 0, middle);
		// Towers on the way, joined into a ring.
		int stops = Math.max(s.players, 4);
		double reach = s.startRadius * 0.6;
		int[][] at = new int[stops][];
		for (int i = 0; i < stops; i++) {
			at[i] = s.polar(Math.TAU * (i + 0.5) / stops, reach);
			rock(at[i][0], at[i][1], 3.2);
			s.take(at[i][0], at[i][1], 3);
		}
		for (int i = 0; i < stops; i++) {
			causeway(at[i][0], at[i][1], 0, 0, 1);
			causeway(at[i][0], at[i][1], at[(i + 1) % stops][0], at[(i + 1) % stops][1], 1);
			if (i % 2 == 0 && r >= 30) spire(at[i][0], at[i][1]);
			else {
				s.column(at[i][0], 0, 2, at[i][1], "basalt");
				s.set(at[i][0], 3, at[i][1], "shroomlight");
			}
		}
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			rock(p[0], p[1], 3.8);
			causeway(p[0], p[1], 0, 0, 2);
			double away = Math.hypot(p[0], p[1]);
			for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(p[0] * (1 + 2.4 / away) - p[1] / away * 2.4 * side), z = (int) Math.round(p[1] * (1 + 2.4 / away) + p[0] / away * 2.4 * side);
				s.column(x, 0, 2, z, "polished_blackstone_brick_wall");
				s.set(x, 3, z, "lantern");
			}
		}
		// Pillars out of the lava: stepping stones for the brave, and cover for everyone.
		int stones = r * r / 26;
		for (int i = 0; i < stones; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, Math.sqrt(s.random.nextDouble()) * (r - 1));
			if (s.solid(p[0], -1, p[1]) || s.toStart(p[0], p[1]) < 5) continue;
			int high = s.random.nextInt(9) == 0 ? 2 + s.random.nextInt(4) : -1;
			s.around(p[0], p[1], -1, s.random.nextInt(3) == 0 ? 1.5 : 0.8, (x, z, d) -> {
				int up = high - (d > 0.5 ? s.random.nextInt(2) * (high > 0 ? 2 : 0) : 0);
				for (int y = -4; y <= up; y++) s.set(x, y, z, y == up && s.random.nextInt(8) == 0 ? "magma_block" : "basalt");
				s.floor(x, z, up + 1);
			});
		}
		// The walls of the cave, with lava pouring down and red woods on top.
		s.ring(r, r + 14, (x, z, d) -> {
			double high = 12 + s.rough(x, z, 13, 60) * 9;
			boolean fall = beside(x, z, 7, 0.2) < 1.5;
			int h = (int) Math.round(Math.min(high, 1 + (d - r) * 4));
			if (fall && d < r + 4) h = -1;
			for (int y = -3; y < h; y++) if (y >= h - 5 || d < r + 6) {
				double n = s.noise(x + y, z - y, 4, 62);
				s.set(x, y, z, y == h - 1 && d > r + 3 ? "crimson_nylium" : n > 0.62 ? "glowstone" : n < -0.55 ? "blackstone" : n > 0.35 ? "magma_block" : "netherrack");
			}
			if (fall && d >= r + 3 && d < r + 4) for (int y = -1; y < high - 1; y++) s.set(x, y, z, "lava");
			else if (d > r + 5 && h > 2 && s.random.nextInt(24) == 0) crimsonTree(x, h, z);
		});
		s.glow(10, 5, 9);
	}

	private void crimsonTree(int x, int y, int z) {
		int high = 4 + s.random.nextInt(4);
		s.blob(x, y + high, z, 2.6, 1.7, 2.6, 0.5, (a, b, c) -> s.random.nextInt(9) == 0 ? "shroomlight" : "nether_wart_block", false);
		s.column(x, y, y + high, z, "crimson_stem");
	}

	/** Dark rock that stands in the lava, with a flat top. */
	private void rock(int x, int z, double size) {
		s.around(x, z, -1, size + 1, (a, c, d) -> {
			double edge = size + s.noise(a, c, 3, 5) * 0.6;
			for (int y = -4; y < 0; y++) if (d <= edge + (y < -2 ? 1 : 0)) {
				s.set(a, y, c, y == -1 ? s.mostly("polished_blackstone_bricks", 3, "cracked_polished_blackstone_bricks", "polished_blackstone", "blackstone") : s.mostly("blackstone", 3, "basalt", "magma_block"));
				if (y == -1) s.floor(a, c, 0);
			}
		});
	}

	/** A road on arches. The walls beside it have gaps, big enough to be pushed through. */
	private void causeway(int x0, int z0, int x1, int z1, int half) {
		double far = Math.hypot(x1 - x0, z1 - z0);
		if (far < 1) return;
		double dx = (x1 - x0) / far, dz = (z1 - z0) / far;
		for (double along = 0; along <= far; along += 0.5) for (double side = -half - 0.5; side <= half + 0.5; side += 0.5) {
			int x = (int) Math.round(x0 + dx * along - dz * side), z = (int) Math.round(z0 + dz * along + dx * side);
			if (s.solid(x, -1, z)) continue;
			s.set(x, -1, z, s.mostly("nether_bricks", 5, "cracked_nether_bricks", "red_nether_bricks"));
			s.floor(x, z, 0);
			if (Math.floorMod((int) along, 7) == 3) for (int y = -4; y < -1; y++) s.set(x, y, z, "nether_bricks");
		}
		for (double along = 4; along <= far - 4; along += 0.5) for (int side : new int[] {-1, 1}) {
			if (Math.floorMod((int) along, 7) > 2) continue;
			int x = (int) Math.round(x0 + dx * along - dz * side * (half + 1)), z = (int) Math.round(z0 + dz * along + dx * side * (half + 1));
			if (!s.empty(x, 0, z) || s.solid(x, -1, z) && s.floor(x, z) == 0 && s.get(x, -1, z).contains("blackstone")) continue;
			s.set(x, -1, z, "nether_bricks");
			s.set(x, 0, z, "nether_brick_wall");
			s.floor(x, z, 0);
		}
	}

	/** Four legs you can walk under, and a lookout with a ladder. */
	private void spire(int x, int z) {
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
			for (int y = -4; y < 7; y++) s.set(x + c[0], y, z + c[1], y % 3 == 0 ? "chiseled_nether_bricks" : "nether_bricks");
			s.set(x + c[0], 8, z + c[1], "nether_brick_fence");
			s.set(x + c[0], 9, z + c[1], "nether_brick_fence");
		}
		s.box(x - 2, 6, z - 2, x + 2, 6, z + 2, (a, b, c) -> a == x + 1 && c == z ? null : "nether_bricks");
		s.box(x - 2, 7, z - 2, x + 2, 7, z + 2, (a, b, c) -> Math.max(Math.abs(a - x), Math.abs(c - z)) == 2 && (a != x && c != z) ? "nether_brick_fence" : null);
		for (int row = 0; row < 3; row++) {
			int out = 3 - row;
			for (int a = -out; a <= out; a++) {
				s.set(x + a, 10 + row, z - out, stairs("red_nether_brick", "south"));
				s.set(x + a, 10 + row, z + out, stairs("red_nether_brick", "north"));
				if (Math.abs(a) < out) {
					s.set(x - out, 10 + row, z + a, stairs("red_nether_brick", "east"));
					s.set(x + out, 10 + row, z + a, stairs("red_nether_brick", "west"));
				}
			}
		}
		s.set(x, 12, z, "shroomlight");
		s.set(x, 13, z, "nether_brick_fence");
		for (int y = 0; y < 7; y++) {
			s.set(x, y, z, "polished_basalt");
			s.set(x + 1, y, z, "ladder[facing=east]");
		}
	}

	// Maze

	/** Four gardens of corridors around one courtyard: hedges, a crypt, a library and an old temple. */
	void maze() {
		String[][] floors = {{"grass_block", "moss_block", "dirt_path"}, {"deepslate_tiles", "cracked_deepslate_tiles", "polished_deepslate"}, {"spruce_planks", "dark_oak_planks", "stripped_spruce_log[axis=x]"}, {"prismarine_bricks", "prismarine", "dark_prismarine"}};
		s.ground(r + 2, (x, z, d) -> 0, (x, y, z) -> {
			double d = Math.hypot(x, z);
			if (d < 5.5) return d > 4.6 ? "polished_andesite" : (x + z & 1) == 0 ? "smooth_quartz" : "polished_andesite";
			String[] f = floors[part(x, z)];
			boolean middle = Math.abs(Math.floorMod((int) Math.round(d * 10) - 60, 50) - 25) < 9;
			return middle ? f[2].equals("dirt_path") ? "moss_block" : f[2] : s.mostly(f[0], 3, f[1]);
		}, (x, y, z) -> "deepslate");
		int high = 5;
		for (int ring = 6; ring < r - 2; ring += 5) {
			int openings = Math.max(3, ring / 5);
			double turn = s.random.nextDouble() * Math.TAU;
			double[] gaps = new double[openings];
			for (int i = 0; i < openings; i++) gaps[i] = turn + Math.TAU * (i + s.random.nextDouble() * 0.5) / openings;
			int at = ring;
			s.ring(ring - 0.5, ring + 0.5, (x, z, d) -> {
				double a = angle(x, z);
				for (double gap : gaps) if (Math.abs(Math.IEEEremainder(a - gap, Math.TAU)) * at < 1.8) return;
				hedge(x, z, high, a);
			});
			// A lamp on both sides of every opening.
			for (double gap : gaps) for (int side : new int[] {-1, 1}) {
				int[] p = s.polar(gap + side * 2.4 / ring, ring);
				post(p[0], p[1], high);
			}
			if (ring + 5 >= r - 2) continue;
			// Walls across the corridor. Two of them always leave a way around.
			int across = Math.max(2, ring / 6);
			for (int i = 0; i < across; i++) {
				double a = turn + Math.TAU * (i + 0.6 + s.random.nextDouble() * 0.3) / across;
				boolean clear = true;
				int[] mid = s.polar(a, ring + 2.5);
				if (s.toStart(mid[0], mid[1]) < 4) continue;
				for (double gap : gaps) clear &= Math.abs(Math.IEEEremainder(a - gap, Math.TAU)) * at > 3.5;
				if (!clear) continue;
				boolean window = s.random.nextInt(3) == 0;
				for (double out = 0; out <= 5; out += 0.5) {
					int[] p = s.polar(a, ring + out);
					hedge(p[0], p[1], high, a);
					if (window && out > 1 && out < 4) {
						s.set(p[0], 1, p[1], "iron_bars");
						if (s.random.nextBoolean()) s.clear(p[0], 0, p[1]);
					}
				}
			}
		}
		// Things to find around the corners.
		int finds = r * r / 45;
		for (int i = 0; i < finds; i++) {
			double way = 8.5 + 5 * s.random.nextInt(Math.max(1, (r - 9) / 5));
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, way + (s.random.nextBoolean() ? 1.4 : -1.4));
			if (!s.empty(p[0], 0, p[1]) || s.toStart(p[0], p[1]) < 3.5) continue;
			String[][] things = {{"flowering_azalea", "rose_bush", "bee_nest", "azalea", "pumpkin", "composter"}, {"cobweb", "white_candle[candles=3,lit=true]", "skeleton_skull", "decorated_pot", "soul_lantern", "bone_block"}, {"lectern", "bookshelf", "red_carpet", "chest", "white_candle[candles=4,lit=true]", "cartography_table"}, {"sea_lantern", "wet_sponge", "decorated_pot", "prismarine_wall", "tube_coral_block", "brain_coral_block"}};
			String thing = things[part(p[0], p[1])][s.random.nextInt(6)];
			if (thing.equals("rose_bush")) s.tall(p[0], 0, p[1], thing);
			else s.set(p[0], 0, p[1], thing);
			if (thing.equals("bookshelf") || thing.equals("bone_block")) s.set(p[0], 1, p[1], thing.equals("bookshelf") ? "bookshelf" : "wither_skeleton_skull");
		}
		// The courtyard: a fountain with whoever built this place on top.
		s.ring(1.8, 3.1, (x, z, d) -> s.set(x, 0, z, "smooth_quartz_slab"));
		s.disc(1.8, (x, z, d) -> {
			s.set(x, -1, z, "water");
			s.set(x, -2, z, "sea_lantern");
		});
		s.column(0, -1, 1, 0, "quartz_pillar");
		s.set(0, 2, 0, "gold_block");
		s.set(0, 3, 0, "carved_pumpkin[facing=south]");
		s.set(-1, 3, 0, "lightning_rod[facing=west]");
		s.set(1, 3, 0, "lightning_rod[facing=east]");
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 4, 4.6);
			s.set(p[0], 0, p[1], "polished_andesite");
			s.set(p[0], 1, p[1], "lantern");
		}
		s.ring(r, r + 1.6, (x, z, d) -> {
			for (int y = 0; y < 9; y++) hedgeBlock(x, y, z, 9, angle(x, z));
		});
		// Towers of a palace behind it.
		for (int i = 0; i < 10; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.3) / 10, r + 7);
			int up = 12 + s.random.nextInt(8);
			boolean dark = part(p[0], p[1]) == 1;
			for (int y = s.bottom; y < up; y++) {
				int fy = y;
				s.around(p[0], p[1], 1.6, 2.9, (x, z, d) -> s.set(x, fy, z, fy == up - 1 ? "polished_andesite" : fy % 5 == 3 && (x == p[0] || z == p[1]) ? "yellow_stained_glass" : dark ? "deepslate_bricks" : "stone_bricks"));
			}
			for (int row = 0; row < 7; row++) {
				int fy = up + row;
				double wide = 3.6 - row * 0.55;
				s.around(p[0], p[1], wide - 1.6, Math.max(0.5, wide), (x, z, d) -> s.set(x, fy, z, new String[] {"green", "gray", "brown", "cyan"}[part(p[0], p[1])] + "_terracotta"));
			}
		}
		s.ring(r + 1.6, r + 14, (x, z, d) -> {
			for (int y = s.bottom; y < 0; y++) s.add(x, y, z, y == -1 ? "grass_block" : "dirt");
			if (s.random.nextInt(40) == 0 && s.empty(x, 0, z)) s.roundTree(x, 0, z, "oak", 5 + s.random.nextInt(4), 2.8);
		});
		s.glow(5, 3, 6);
	}

	/** Which of the four gardens this is in: hedges, crypt, library or temple. */
	private int part(int x, int z) {
		return x >= 0 ? z >= 0 ? 0 : 1 : z >= 0 ? 3 : 2;
	}

	private void hedge(int x, int z, int high, double a) {
		for (int y = 0; y < high; y++) hedgeBlock(x, y, z, high, a);
	}

	private void hedgeBlock(int x, int y, int z, int high, double a) {
		String block = switch (part(x, z)) {
			case 0 -> y == 0 ? "mossy_stone_bricks" : s.random.nextInt(9) == 0 ? "flowering_azalea_leaves[persistent=true]" : "oak_leaves[persistent=true]";
			case 1 -> y == high - 1 ? "chiseled_deepslate" : s.mostly("deepslate_bricks", 4, "cracked_deepslate_bricks", "deepslate_tiles");
			case 2 -> y == 0 || y == high - 1 ? "dark_oak_planks" : s.random.nextInt(11) == 0 ? "chiseled_bookshelf" : "bookshelf";
			default -> y == high - 1 ? "dark_prismarine" : y == 2 ? "prismarine_bricks" : s.mostly("prismarine", 3, "prismarine_bricks");
		};
		s.set(x, y, z, block);
	}

	private void post(int x, int z, int high) {
		String[] posts = {"oak_log", "polished_blackstone_bricks", "stripped_dark_oak_log", "quartz_pillar"}, lamps = {"lantern", "soul_lantern", "lantern", "sea_lantern"};
		int part = part(x, z);
		s.column(x, 0, high, z, posts[part]);
		s.set(x, high + 1, z, lamps[part]);
		s.light(x, 2, z, 1);
	}

	// Desert

	/** Dunes to duck behind, ruins to fight over, and a pyramid with a way in. */
	void desert() {
		double base = r < 30 ? 8 : r < 50 ? 12 : 16;
		int[] oasis = s.polar(Math.TAU / s.players / 2, r * 0.56);
		s.ground(r + 14, (x, z, d) -> {
			double dune = Math.pow(1 - Math.abs(s.noise(x * 0.8 + z * 0.5, z - x * 0.3, 13, 1)), 2) * 5 - 0.6;
			double out = d > r ? (d - r) * 0.45 + s.rough(x, z, 12, 60) * 5 : 0;
			return Math.max(0, dune) * s.awayFromStarts(x, z, 3, 9) * Sketch.smooth(Math.max(Math.abs(x), Math.abs(z)), base + 1, base + 6) * Sketch.smooth(Math.hypot(x - oasis[0], z - oasis[1]), 5, 11) + out;
		}, (x, y, z) -> s.noise(x, z, 5, 3) > 0.72 ? "sandstone" : "sand", (x, y, z) -> y > -3 ? "sand" : "sandstone");
		pyramid((int) base);
		// Water, palms and shade.
		s.pool(oasis[0], oasis[1], r < 30 ? 3.4 : 4.6, 0, "water", "clay", "grass_block");
		s.around(oasis[0], oasis[1], -1, 9, (x, z, d) -> {
			int y = s.floor(x, z);
			if (s.solid(x, y - 1, z) && d + s.noise(x, z, 4, 8) * 2 < 7.5) {
				s.set(x, y - 1, z, "grass_block");
				if (s.random.nextInt(3) == 0 && s.empty(x, y, z)) s.set(x, y, z, s.pick("short_grass", "fern", "short_grass", "blue_orchid", "poppy"));
			}
			if ("water".equals(s.get(x, y - 1, z)) && s.random.nextInt(6) == 0) s.set(x, y, z, "lily_pad");
		});
		for (int i = 0; i < 5; i++) {
			int[] p = s.polar(Math.TAU * i / 5 + 0.4, r < 30 ? 5.4 : 6.8);
			int x = oasis[0] + p[0], z = oasis[1] + p[1];
			if (s.toStart(x, z) > 3 && Math.hypot(x, z) < r) s.palm(x, s.floor(x, z), z, 6 + s.random.nextInt(4));
		}
		s.take(oasis[0], oasis[1], 7.5);
		// Obelisks at the corners of the pyramid, a long lost giant, and a camp.
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 4, base * 1.62);
			if (s.toStart(p[0], p[1]) < 5) continue;
			obelisk(p[0], s.floor(p[0], p[1]), p[1], 8);
			s.take(p[0], p[1], 2);
		}
		boolean bones = false;
		for (int attempt = 0; attempt < 80 && !bones; attempt++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r * 0.68);
			if (!s.free(p[0], p[1], 6)) continue;
			skeleton(p[0], p[1]);
			bones = true;
		}
		s.spread(430, 4, base + 5, r - 4, (x, y, z) -> {
			if (s.random.nextInt(3) == 0) camp(x, y, z);
			else brokenHall(x, z);
		});
		s.spread(75, 1.8, base + 3, r, (x, y, z) -> {
			switch (s.random.nextInt(6)) {
				case 0, 1 -> {
					int high = 2 + s.random.nextInt(3);
					s.set(x, y - 1, z, "sand");
					s.column(x, y, y + high - 1, z, "cactus");
					if (s.random.nextBoolean()) s.set(x, y + high, z, "cactus_flower");
				}
				case 2 -> {
					int high = 1 + s.random.nextInt(4);
					s.column(x, y, y + high - 1, z, "cut_sandstone");
					s.set(x, y + high, z, "sandstone_slab");
				}
				case 3 -> {
					s.set(x, y, z, "decorated_pot");
					s.set(x + 1, y, z, "decorated_pot");
					s.set(x, y, z + 1, "suspicious_sand");
				}
				default -> s.rock(x, y, z, 1.7, (a, b, c) -> s.mostly("sandstone", 2, "smooth_sandstone", "cut_sandstone"));
			}
		});
		s.sprinkle(0.02, base + 2, r + 12, (x, y, z) -> s.set(x, y, z, s.pick("dead_bush", "short_dry_grass", "tall_dry_grass")));
		// Two more pyramids, far away.
		for (double a : new double[] {-Math.PI / 2 - 0.35, -Math.PI / 2 + 0.3}) {
			int[] p = s.polar(a, r + 12);
			int size = a < -Math.PI / 2 ? 16 : 11;
			for (int y = 0; y < size; y++) for (int x = -size + y; x <= size - y; x++) for (int z = -size + y; z <= size - y; z++) {
				int px = p[0] + x, pz = p[1] + z;
				if (Math.hypot(px, pz) < r + 4 || Math.hypot(px, pz) > r + 14 || Math.max(Math.abs(x), Math.abs(z)) < size - y - 1) continue;
				s.set(px, y + 3, pz, y > size - 3 ? "gold_block" : s.mostly("sandstone", 3, "cut_sandstone", "smooth_sandstone"));
			}
		}
		s.glow(11, 5, 7);
	}

	private void pyramid(int base) {
		int tiers = base - 1;
		for (int y = 0; y < tiers; y++) {
			int half = base - y;
			int fy = y;
			s.box(-half, y, -half, half, y, half, (x, b, z) -> {
				int out = Math.max(Math.abs(x), Math.abs(z));
				s.floor(x, z, fy + 1);
				if (out == half) return fy > tiers - 4 ? "smooth_red_sandstone" : s.noise(x + fy, z - fy, 4, 11) > 0.55 ? "sandstone" : s.mostly("smooth_sandstone", 3, "cut_sandstone");
				return "sandstone";
			});
		}
		s.set(0, tiers, 0, "gold_block");
		s.set(0, tiers + 1, 0, "lightning_rod");
		// Stairs up all four sides.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int y = 0; y < tiers; y++) for (int w = -1; w <= 1; w++) {
				p.set(w, y, base - y, "smooth_sandstone_stairs[facing=north]");
			}
		}
		// Halls from the west and east into the tomb. The way up is a ladder behind the king.
		int room = Math.max(3, base / 3);
		s.box(-room, 0, -room, room, 4, room, (x, y, z) -> "");
		s.disc(base * 1.5, (x, z, d) -> {
			for (int y = 0; y < 5; y++) if ("".equals(s.get(x, y, z))) s.clear(x, y, z);
		});
		for (int side : new int[] {-1, 1}) for (int out = room; out <= base + 1; out++) for (int w = -1; w <= 1; w++) for (int y = 0; y < 3; y++) s.clear(side * out, y, w);
		for (int side : new int[] {-1, 1}) {
			int gate = base - 1;
			for (int w : new int[] {-2, 2}) {
				s.column(side * gate, 0, 3, w, "chiseled_sandstone");
				s.column(side * (base + 1), 0, 3, w, "cut_sandstone");
				s.set(side * (base + 1), 4, w, "sandstone_slab");
			}
			for (int w = -2; w <= 2; w++) for (int out = base - 2; out <= base + 1; out++) s.set(side * out, 3, w, w == 0 ? "gold_block" : "cut_sandstone");
			for (int out = room + 1; out < base - 1; out += 3) s.set(side * out, 2, -1, "wall_torch[facing=south]");
		}
		s.box(-room - 1, -1, -room - 1, room + 1, -1, room + 1, (x, y, z) -> (x + z) % 3 == 0 ? "blue_terracotta" : "cut_sandstone");
		for (int[] c : new int[][] {{-room, -room}, {room, -room}, {-room, room}, {room, room}}) {
			s.column(c[0], 0, 4, c[1], "chiseled_sandstone");
			s.set(c[0], 2, c[1], "gold_block");
		}
		s.set(0, 0, 0, "gold_block");
		s.set(0, 0, -1, "blue_terracotta");
		s.set(0, 0, 1, "gold_block");
		s.set(0, 1, -1, "carved_pumpkin[facing=south]");
		s.set(0, 1, 0, "smooth_sandstone_slab");
		s.set(0, 1, 1, "smooth_sandstone_slab");
		s.light(0, 3, 0, 14);
		for (int y = 0; y < base - room; y++) {
			s.set(0, y, -room - 1, "cut_sandstone");
			if (y < tiers + 1) s.set(0, y, -room, "ladder[facing=south]");
		}
		s.take(0, 0, base * 1.42);
	}

	private void obelisk(int x, int y, int z, int high) {
		s.box(x - 1, y - 1, z - 1, x + 1, y, z + 1, "smooth_sandstone");
		for (int up = 1; up < high; up++) s.set(x, y + up, z, up == high - 2 ? "gold_block" : up % 3 == 0 ? "chiseled_red_sandstone" : "cut_red_sandstone");
		for (int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int up = 1; up < 3; up++) s.set(x + c[0], y + up, z + c[1], up == 1 ? "cut_sandstone" : stairs("sandstone", facing(-c[0], -c[1])));
		s.set(x, y + high, z, "smooth_sandstone_slab");
	}

	/** Ribs of something enormous that died of thirst here. */
	private void skeleton(int x, int z) {
		boolean alongX = s.random.nextBoolean();
		for (int i = -7; i <= 7; i++) {
			int px = x + (alongX ? i : 0), pz = z + (alongX ? 0 : i), y = s.floor(px, pz);
			s.set(px, y, pz, "bone_block[axis=" + (alongX ? "x" : "z") + "]");
			if (Math.floorMod(i, 3) != 0 || i > 5) continue;
			int high = 5 - Math.abs(i) / 3;
			for (int side : new int[] {-1, 1}) for (int up = 0; up <= high; up++) {
				double bow = Math.sin((double) up / high * Math.PI) * 1.4 + 2.2 - (up == high ? 1.2 : 0);
				int w = (int) Math.round(bow) * side;
				s.set(px + (alongX ? 0 : w), y + up, pz + (alongX ? w : 0), "bone_block[axis=y]");
			}
		}
		int hx = x + (alongX ? 9 : 0), hz = z + (alongX ? 0 : 9), y = s.floor(hx, hz);
		s.blob(hx, y + 1.2, hz, 2.3, 1.8, 2.3, 0, (a, b, c) -> b < y ? null : "bone_block", true);
		for (int side : new int[] {-1, 1}) s.set(hx + (alongX ? 2 : side), y + 2, hz + (alongX ? side : 2), "black_concrete");
		s.take(x, z, 7);
	}

	private void camp(int x, int y, int z) {
		String color = s.pick("red", "blue", "orange", "purple");
		for (int row = 0; row < 4; row++) for (int c = -2; c <= 2; c++) for (int side : new int[] {-1, 1}) {
			int px = x + side * (3 - row);
			s.set(px, s.floor(px, z + c) > y ? s.floor(px, z + c) : y + row, z + c, Math.floorMod(c, 2) == 0 ? color + "_wool" : "white_wool");
		}
		for (int c : new int[] {-2, 2}) s.column(x, y, y + 3, z + c, "oak_fence");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (s.empty(x + a, y, z + c)) s.set(x + a, y, z + c, color + "_carpet");
		s.set(x, y + 2, z, "lantern[hanging=true]");
		s.set(x + 1, y, z - 1, "barrel[facing=up]");
		int fy = s.floor(x, z + 4);
		s.set(x, fy, z + 4, "campfire");
		if (s.floor(x + 2, z + 4) == fy) s.set(x + 2, fy, z + 4, "stripped_oak_log[axis=z]");
	}

	/** What's left of a hall: a floor, columns in rows, half a wall. */
	private void brokenHall(int x, int z) {
		int y = Math.max(0, s.floor(x, z) - 1);
		for (int a = -4; a <= 4; a++) for (int c = -3; c <= 3; c++) {
			if (s.noise(x + a, z + c, 3, 13) < -0.35) continue;
			if (s.floor(x + a, z + c) > y + 1) continue;
			for (int b = Math.min(-1, s.floor(x + a, z + c) - 1); b < y; b++) s.set(x + a, b, z + c, "sandstone");
			s.set(x + a, y, z + c, s.mostly("cut_sandstone", 2, "smooth_sandstone", "chiseled_sandstone"));
			s.floor(x + a, z + c, y + 1);
		}
		for (int a = -3; a <= 3; a += 3) for (int c : new int[] {-3, 3}) {
			int high = s.random.nextInt(3) == 0 ? 5 : 1 + s.random.nextInt(4);
			s.column(x + a, y + 1, y + high, z + c, "chiseled_sandstone");
			s.set(x + a, y + high + 1, z + c, high == 5 ? "smooth_sandstone" : "sandstone_slab");
		}
		for (int a = -4; a <= 4; a++) for (int b = 1; b < 4; b++) if (b < 2 + s.noise(x + a, z, 3, 14) * 3 + 1 && a != 0) s.set(x + a, y + b, z - 4, s.mostly("sandstone", 2, "cut_sandstone", "smooth_sandstone"));
	}
}
