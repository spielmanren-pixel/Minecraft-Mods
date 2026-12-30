package dev.matchpoint;

/**
 * The places of the games that came with 5.0: a court, a stadium, a hall full of lasers, a track of ice, a yard where
 * anvils fall, a bridge of glass, two islands with a bridge between them, and a ring of islands with chests.
 */
final class SportMaps extends PartyMaps {
	private SportMaps(Sketch s) {
		super(s, 1);
	}

	/** Draws it, if it's one of these. */
	static boolean draws(String map, Sketch s) {
		SportMaps m = new SportMaps(s);
		switch (map) {
			case "COURT" -> m.court();
			case "STADIUM" -> m.stadium();
			case "LASER_HALL" -> m.lasers();
			case "ICE_TRACK" -> m.track();
			case "ANVIL_YARD" -> m.yard();
			case "GLASS_BRIDGE" -> m.glass();
			case "BRIDGE_ISLES" -> m.bridge();
			case "SKY_RING" -> m.skies();
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Where someone's island is, when there are this many. */
	static int[] isle(int i, int all) {
		double a = Math.TAU * i / all;
		int far = SkyWars.ring(all);
		return new int[] {(int) Math.round(Math.cos(a) * far), (int) Math.round(Math.sin(a) * far)};
	}

	/** Nobody gets out of this box, and nobody sees why. */
	private void cage(int x, int z, int from, int to) {
		for (int y = from; y <= to; y++) {
			for (int a = -x; a <= x; a++) for (int side : new int[] {-1, 1}) s.add(a, y, side * z, "barrier");
			for (int b = -z; b <= z; b++) for (int side : new int[] {-1, 1}) s.add(side * x, y, b, "barrier");
		}
	}

	/** A tall lamp with a wall of lights on top that looks at the middle. */
	private void floodlight(int x, int y, int z, int tall) {
		int in = x > 0 ? -1 : 1, on = z > 0 ? -1 : 1;
		s.box(x - 1, y - 1, z - 1, x + 1, y, z + 1, "polished_deepslate");
		for (int k = 1; k <= tall; k++) s.set(x, y + k, z, k % 5 == 0 ? "polished_deepslate" : "polished_andesite");
		for (int a = -3; a <= 3; a++) for (int k = 0; k < 4; k++) {
			int px = x + a * -in * (on == in ? 1 : -1), pz = z + a * on * (on == in ? 1 : -1) * -1;
			px = x + a;
			pz = z - a * in * on;
			s.set(px, y + tall + k, pz, k == 0 || k == 3 || Math.abs(a) == 3 ? "gray_concrete" : "sea_lantern");
			s.add(px - in, y + tall + k, pz, "gray_concrete");
		}
	}

	/** Rows of seats that go up, with people's things on them. Its front is at this many blocks from the middle. */
	private void stand(Place p, int half, int front, int rows, int low, String seat, String trim, String frame) {
		for (int row = 0; row < rows; row++) for (int along = -half; along <= half; along++) {
			boolean stair = Math.floorMod(along, 12) == 6;
			int y = low + row;
			p.set(along, y, front + row, stair ? "smooth_stone_slab[type=" + (row % 2 == 0 ? "top" : "bottom") + "]" : stairs(row % 3 == 2 ? trim : seat, "south"));
			for (int k = low - 3; k < y; k++) p.set(along, k, front + row, Math.abs(along) == half || k == y - 1 ? frame : "smooth_stone");
			if (!stair && chance(0.3)) p.set(along, y + 1, front + row, s.pick("red", "blue", "yellow", "lime", "white", "orange", "light_blue", "pink") + "_carpet");
		}
		// The back wall, and a roof over the upper rows.
		int back = front + rows, high = low + rows;
		for (int along = -half; along <= half; along++) {
			for (int y = low - 3; y <= high + 5; y++) p.set(along, y, back, Math.floorMod(along, 6) == 0 ? frame : y > high + 1 && y < high + 5 ? "light_gray_stained_glass" : "smooth_stone");
			for (int k = 0; k <= Math.min(6, rows); k++) p.set(along, high + 6 - k / 4, back - k, k == Math.min(6, rows) ? "sea_lantern" : Math.floorMod(along, 6) == 0 ? frame : trim.equals("quartz") ? "quartz_slab[type=top]" : "smooth_stone_slab[type=top]");
		}
	}

	// Dodgeball

	private void court() {
		int wide = Dodge.wide(r);
		for (int x = -r; x <= r; x++) for (int z = -wide; z <= wide; z++) {
			boolean edge = Math.abs(x) == r || Math.abs(z) == wide, line = Math.abs(x) == r - 3 && Math.abs(z) < wide || Math.abs(Math.hypot(x, z) - 4) < 0.55;
			String team = x < 0 ? "red" : "blue";
			s.set(x, -1, z, x == 0 ? "yellow_concrete" : edge ? team + "_concrete" : line ? "white_concrete" : Math.floorMod(x, 4) < 2 ? "birch_planks" : "bamboo_planks");
			s.set(x, -2, z, "smooth_stone");
			s.floor(x, z, 0);
		}
		// Padded walls, then glass.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			int out = (side % 2 == 0 ? wide : r) + 1, half = side % 2 == 0 ? r + 1 : wide + 1;
			for (int along = -half; along <= half; along++) {
				String team = side % 2 == 1 ? side == 1 ? "red" : "blue" : p.atX(along, out) < 0 ? "red" : "blue";
				for (int y = -1; y <= 8; y++) p.set(along, y, out, y < 0 ? "smooth_stone" : y == 0 ? team + "_wool" : y == 1 ? Math.floorMod(along, 4) == 0 ? "white_wool" : team + "_wool" : y < 5 ? Math.floorMod(along, 5) == 0 ? "smooth_quartz" : "white_stained_glass" : y == 5 ? "smooth_quartz" : "barrier");
			}
		}
		for (int x = -r; x <= r; x++) for (int z = -wide; z <= wide; z++) s.add(x, 9, z, "barrier");
		// Seats on the long sides, a hoop and the points on the short ones.
		stand(new Place(0, 0, 0, 0), r - 1, wide + 3, 7, 1, "birch", "quartz", "smooth_quartz");
		stand(new Place(0, 0, 0, 2), r - 1, wide + 3, 7, 1, "birch", "quartz", "smooth_quartz");
		for (int side : new int[] {1, 3}) {
			Place p = new Place(0, 0, 0, side);
			String team = side == 1 ? "red" : "blue";
			p.box(-2, 5, r + 2, 2, 8, r + 2, (x, y, z) -> Math.abs(x) == 2 || y == 5 || y == 8 ? "white_concrete" : Math.abs(x) == 1 && y == 7 || y == 7 ? team + "_concrete" : "white_concrete");
			p.box(-wide - 4, -3, r + 3, wide + 4, 3, r + 6, (x, y, z) -> y == 3 ? "smooth_quartz_slab" : z == r + 3 ? "smooth_stone" : "smooth_stone");
			// A big sign with a ball on it.
			p.box(-5, 4, r + 6, 5, 13, r + 6, (x, y, z) -> {
				double d = Math.hypot(x, y - 8.5);
				return d < 3.6 ? d < 1.4 ? "white_concrete" : Math.abs(x + y - 8.5) < 0.8 ? "white_concrete" : team + "_concrete" : Math.abs(x) == 5 || y == 4 || y == 13 ? "smooth_quartz" : "gray_concrete";
			});
		}
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) floodlight(x * (r + 6), -2, z * (wide + 9), 15);
		for (int x = -r + 3; x < r; x += 6) for (int z : new int[] {-wide / 2, wide / 2}) light(x, 5, z);
		plinth(r + 9, wide + 13);
		clouds(r + 16, -23, "white_stained_glass");
	}

	/** What the whole building stands on: a slab with a rock under it. */
	private void plinth(int x, int z) {
		for (int a = -x; a <= x; a++) for (int b = -z; b <= z; b++) {
			double t = Math.max(Math.abs(a) / (double) x, Math.abs(b) / (double) z);
			s.add(a, -3, b, t > 0.96 ? "stone_bricks" : "smooth_stone");
			int down = (int) Math.round(2 + 13 * Math.pow(1 - t, 0.7) * (0.75 + 0.5 * s.noise(a, b, 4, 62)) + Math.max(0, s.noise(a, b, 2.4, 63)) * 4);
			for (int k = 4; k <= 3 + down; k++) s.add(a, -k, b, k == 4 ? "stone_bricks" : stone(a, -k, b));
			if (t > 0.97 && chance(0.12)) for (int k = 1; k <= 2 + s.random.nextInt(5); k++) s.add(a, -3 - k - 1, b, "cave_vines_plant[berries=" + chance(0.3) + "]");
		}
	}

	// Soccer

	private void stadium() {
		int wide = Soccer.wide(r);
		for (int x = -r; x <= r; x++) for (int z = -wide; z <= wide; z++) {
			int ax = Math.abs(x), az = Math.abs(z);
			boolean line = ax == r || az == wide || x == 0 || Math.abs(Math.hypot(x, z) - 5) < 0.55 || x == 0 && z == 0
				|| (ax == r - 6 && az <= 7 || ax > r - 6 && az == 7) || (ax == r - 3 && az <= 5 || ax > r - 3 && az == 5);
			s.set(x, -1, z, line ? "white_concrete" : Math.floorMod(Math.floorDiv(x + r, 4), 2) == 0 ? "lime_concrete_powder" : "green_concrete_powder");
			if (!line) s.set(x, -1, z, Math.floorMod(Math.floorDiv(x + r, 4), 2) == 0 ? "grass_block" : "moss_block");
			s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		}
		int goal = (int) Soccer.GOAL_WIDE, tall = 4;
		for (int side : new int[] {-1, 1}) {
			String team = side < 0 ? "red" : "blue";
			// The goal: posts, a bar, and a net behind it.
			for (int k = 1; k <= 4; k++) for (int z = -goal - 1; z <= goal + 1; z++) {
				boolean post = Math.abs(z) == goal + 1;
				int x = side * (r + k);
				s.set(x, -1, z, team + "_concrete");
				s.set(x, -2, z, "dirt");
				for (int y = 0; y <= tall; y++) {
					boolean bar = y == tall;
					if (k == 1 && (post || bar)) s.set(x, y, z, "white_concrete");
					else if (post || bar || k == 4) s.set(x, y, z, "white_stained_glass");
				}
			}
			// The wall beside it.
			for (int z = -wide - 1; z <= wide + 1; z++) if (Math.abs(z) > goal + 1) for (int y = -1; y <= 1; y++) s.set(side * (r + 1), y, z, y < 0 ? "smooth_stone" : y == 1 ? "smooth_quartz_slab" : Math.floorMod(z, 6) < 3 ? team + "_concrete" : "white_concrete");
		}
		String[] ads = {"yellow", "light_blue", "magenta", "orange", "lime", "cyan"};
		for (int side : new int[] {-1, 1}) for (int x = -r - 1; x <= r + 1; x++) for (int y = -1; y <= 1; y++) s.set(x, y, side * (wide + 1), y < 0 ? "smooth_stone" : y == 1 ? "smooth_quartz_slab" : ads[Math.floorMod(Math.floorDiv(x, 5), ads.length)] + "_concrete");
		for (int y = 1; y <= 16; y++) {
			for (int x = -r - 1; x <= r + 1; x++) for (int side : new int[] {-1, 1}) s.add(x, y, side * (wide + 1), "barrier");
			for (int z = -wide - 1; z <= wide + 1; z++) for (int side : new int[] {-1, 1}) if (Math.abs(z) > goal || y >= tall) s.add(side * (r + 1), y, z, "barrier");
		}
		stand(new Place(0, 0, 0, 0), r - 2, wide + 4, 10, 1, "stone_brick", "quartz", "smooth_quartz");
		stand(new Place(0, 0, 0, 2), r - 2, wide + 4, 10, 1, "stone_brick", "quartz", "smooth_quartz");
		for (int side : new int[] {1, 3}) stand(new Place(0, 0, 0, side), wide - 2, r + 8, 6, 1, side == 1 ? "crimson" : "warped", "quartz", "smooth_quartz");
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) floodlight(x * (r + 9), -2, z * (wide + 9), 18);
		// A walk around it, and flags in both colors.
		for (int x = -r - 7; x <= r + 7; x++) for (int z = -wide - 3; z <= wide + 3; z++) if (s.empty(x, -1, z)) {
			s.set(x, -1, z, (x + z & 1) == 0 ? "polished_andesite" : "smooth_stone");
			s.set(x, -2, z, "smooth_stone");
		}
		for (int side : new int[] {-1, 1}) for (int z : new int[] {-wide - 2, wide + 2}) flag(side * (r + 4), 0, z, 9, 4, "quartz_pillar", side < 0 ? "red" : "blue", "white");
		for (int x = -r + 4; x < r; x += 8) for (int z : new int[] {-wide / 2, wide / 2}) light(x, 6, z);
		plinth(r + 15, wide + 15);
		clouds(r + 16, -25, "white_stained_glass");
	}

	// Laser tag

	private static final String[] NEON = {"cyan", "magenta", "lime", "orange"};

	/** Black walls with light on their edges. Every quarter of it is the same, turned. */
	private void lasers() {
		s.disc(r + 0.5, (x, z, d) -> {
			boolean grid = Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0;
			int quarter = (x >= 0 ? 0 : 1) + (z >= 0 ? 0 : 2);
			s.set(x, -1, z, d < 2 ? "sea_lantern" : grid ? NEON[quarter] + "_terracotta" : "black_concrete");
			if (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0) s.set(x, -1, z, "sea_lantern");
			s.set(x, -2, z, "deepslate_tiles");
			s.floor(x, z, 0);
		});
		// The wall around it: ribs, and three lines of light all the way around.
		s.ring(r + 0.5, r + 2.2, (x, z, d) -> {
			double rib = beside(x, z, 24, 0);
			for (int y = -2; y <= 9; y++) s.set(x, y, z, rib < 0.8 ? "polished_blackstone" : y == 2 ? "cyan_stained_glass" : y == 5 ? "magenta_stained_glass" : y == 9 ? "polished_blackstone" : "black_concrete");
		});
		s.ring(r + 2.2, r + 3.4, (x, z, d) -> {
			for (int y : new int[] {2, 5}) s.set(x, y, z, "sea_lantern");
			for (int y = -2; y <= 8; y++) s.add(x, y, z, "black_concrete");
		});
		s.ring(r + 0.5, r + 2, (x, z, d) -> {
			for (int y = 10; y < 22; y++) s.add(x, y, z, "barrier");
		});
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			String neon = NEON[turn];
			int far = Math.max(12, (int) Math.round(r * 0.62));
			// Around the middle: a broken ring with mirrors in the gaps.
			neon(p, 3, 6, 4, 1, 3, neon);
			mirror(p, -2, 6, 5, 1, 3);
			neon(p, 7, -3, 1, 4, 2, neon);
			// Further out: corners to hide in, and big mirrors on the walls between them.
			neon(p, far - 4, far - 4, 5, 1, 3, neon);
			neon(p, far, far - 8, 1, 5, 3, neon);
			mirror(p, -3, far, 7, 1, 4);
			neon(p, -4, far, 1, 1, 5, neon);
			neon(p, 4, far, 1, 1, 5, neon);
			if (r > 24) {
				neon(p, 8, r - 7, 4, 1, 2, neon);
				neon(p, -12, r - 6, 1, 3, 3, neon);
				mirror(p, -9, r - 9, 1, 4, 3);
			}
			// A block with steps to shoot from.
			for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) for (int y = 0; y < 2; y++) p.set(-far + 3 + x, y, far - 6 + z, y == 1 && (x == 0 || x == 3 || z == 0 || z == 3) ? neon + "_terracotta" : "black_concrete");
			for (int z = 0; z < 4; z++) {
				p.set(-far + 7, 0, far - 6 + z, stairs("polished_blackstone", "west"));
				p.set(-far + 6, 1, far - 6 + z, stairs("polished_blackstone", "west"));
			}
			p.floor(-far + 3, far - 6, -far + 5, far - 3, 2);
		}
		for (int x = -r + 4; x < r; x += 7) for (int z = -r + 4; z < r; z += 7) if (Math.hypot(x, z) < r - 1) light(x, 4, z);
		// A city at night around it.
		for (int i = 0; i < 20; i++) {
			double a = Math.TAU * i / 20 + between(-0.05, 0.05), out = r + between(9, 13);
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out), high = 6 + s.random.nextInt(17), w = 2 + s.random.nextInt(2);
			String color = NEON[i % 4];
			s.box(x - w, -14, z - w, x + w, high, z + w, (px, y, pz) -> {
				boolean corner = Math.abs(px - x) == w && Math.abs(pz - z) == w;
				if (Math.abs(px - x) < w && Math.abs(pz - z) < w && y < high) return null;
				return y == high ? color + "_terracotta" : corner ? "polished_blackstone" : Math.floorMod(y, 3) == 1 && s.noise(px * 3.1 + y, pz * 2.7 - y, 1.7, 70) > -0.05 ? s.noise(px, y, 2, 71) > 0.3 ? color + "_stained_glass" : "yellow_stained_glass" : "gray_concrete";
			});
			for (int y = -12; y < high; y += 3) s.set(x, y, z, "sea_lantern");
			if (high > 14) {
				s.column(x, high + 1, high + 4, z, "iron_bars");
				s.set(x, high + 5, z, "redstone_block");
			}
		}
	}

	private void neon(Place p, int x, int z, int wide, int deep, int tall, String color) {
		for (int a = 0; a < wide; a++) for (int b = 0; b < deep; b++) for (int y = 0; y < tall; y++) p.set(x + a, y, z + b, y == tall - 1 ? color + "_concrete" : (wide > 1 ? a == 0 || a == wide - 1 : b == 0 || b == deep - 1) && deep + wide > 3 ? "polished_blackstone" : "gray_concrete");
	}

	private void mirror(Place p, int x, int z, int wide, int deep, int tall) {
		for (int a = 0; a < wide; a++) for (int b = 0; b < deep; b++) for (int y = 0; y < tall; y++) p.set(x + a, y, z + b, Lasers.MIRROR);
	}

	// Boat race

	private void track() {
		String[] trees = {"spruce", "spruce", "birch"};
		s.disc(r + 6, (x, z, d) -> {
			double a = Math.atan2(z, x), off = off(x, z), outside = d - Boats.out(a);
			boolean ice = off <= Boats.WIDE;
			// Hills on both sides, low where the track is.
			double hill = Sketch.smooth(off, Boats.WIDE + 2, Boats.WIDE + 12) * (outside > 0 ? 5 + 7 * (0.5 + s.rough(x, z, 13, 80)) : 2.2 + 3 * (0.5 + s.noise(x, z, 9, 81)));
			int top = ice ? 0 : (int) Math.round(hill);
			// Thin in the middle, where nobody sees how thick it is.
			int down = d < r + 1 ? 3 : (int) Math.round(7 + s.noise(x, z, 4, 82) * 4 - (d - r - 1) * 0.6);
			for (int y = top - 1; y >= -down; y--) s.set(x, y, z, y == top - 1 ? ice ? "packed_ice" : "snow_block" : y > top - 4 ? "snow_block" : mix(x, y, z, "stone", "andesite", "packed_ice", "stone"));
			s.floor(x, z, top);
			if (ice) {
				// A line in the middle, and a chequered one to start from.
				double along = a * Boats.out(a);
				if (Math.abs(along) < 1.6 && Math.abs(a) < 1) s.set(x, -1, z, Math.floorMod((int) Math.floor(along) + (int) Math.round(d), 2) == 0 ? "white_concrete" : "black_concrete");
				else if (off < 0.6 && Math.floorMod((int) Math.round(a * 40), 3) == 0) s.set(x, -1, z, "blue_ice");
			} else if (!ice && off > Boats.WIDE + 1.4 && chance(0.03)) s.add(x, top, z, "snow[layers=" + (1 + s.random.nextInt(3)) + "]");
		});
		// The start is white and black, but still ice to ride on.
		s.disc(r, (x, z, d) -> {
			String on = s.get(x, -1, z);
			if (on != null && (on.equals("black_concrete") || on.equals("white_concrete")) && off(x, z) <= Boats.WIDE) s.set(x, -1, z, on.startsWith("b") ? "blue_ice" : "packed_ice");
		});
		// Low walls on both sides, red and white in the bends.
		s.disc(r + 2, (x, z, d) -> {
			double off = off(x, z);
			if (off <= Boats.WIDE || off > Boats.WIDE + 1.5) return;
			double a = Math.atan2(z, x);
			double[] here = Boats.way(a), later = Boats.way(a + 0.25);
			boolean bend = here[0] * later[0] + here[1] * later[1] < 0.965;
			String wall = bend ? Math.floorMod((int) Math.round(a * 26), 2) == 0 ? "red_concrete" : "white_concrete" : "snow_block";
			for (int y = -1; y <= 1; y++) s.set(x, y, z, wall);
			if (!bend && Math.floorMod((int) Math.round(a * 60), 9) == 0) s.set(x, 2, z, "lantern");
			for (int y = 2; y <= 7; y++) s.add(x, y, z, "barrier");
			s.floor(x, z, 2);
		});
		// An arch over the start.
		double[] in = Boats.track(0, -Boats.WIDE - 2), out = Boats.track(0, Boats.WIDE + 2);
		for (double[] foot : new double[][] {in, out}) {
			int fx = (int) Math.round(foot[0]), fz = (int) Math.round(foot[1]);
			s.box(fx - 1, -1, fz - 1, fx + 1, 9, fz + 1, (x, y, z) -> Math.abs(x - fx) == 1 && Math.abs(z - fz) == 1 ? "polished_blackstone" : y % 3 == 0 ? "sea_lantern" : "red_concrete");
		}
		for (double t = 0; t <= 1; t += 0.02) for (int y = 7; y <= 10; y++) for (int thick = 0; thick <= 1; thick++) {
			int x = (int) Math.round(in[0] + (out[0] - in[0]) * t), z = (int) Math.round(in[1] + (out[1] - in[1]) * t) + thick;
			s.set(x, y, z, y == 7 || y == 10 ? "gold_block" : (int) (t * 16) % 2 == y % 2 ? "white_concrete" : "black_concrete");
		}
		// A frozen lake in the middle with a cabin, a snowman and a big tree full of lights.
		s.around(-4, 5, -1, 9, (x, z, d) -> {
			double edge = d + s.noise(x, z, 4, 84) * 1.6;
			if (edge > 8) return;
			int f = s.floor(x, z);
			for (int y = f; y >= 1; y--) s.clear(x, y - 1, z);
			for (int y = 0; y < 14; y++) s.clear(x, y, z);
			s.set(x, -1, z, edge > 7 ? "snow_block" : s.noise(x, z, 2.5, 85) > 0.25 ? "blue_ice" : "ice");
			s.set(x, -2, z, "packed_ice");
			s.floor(x, z, 0);
		});
		int cx = 10, cz = -9;
		flat(cx, cz, 5);
		tree(cx, s.floor(cx, cz), cz);
		cabin(-9, -9);
		snowman(4, -2);
		// Pines everywhere, and mountains behind.
		s.spread(100, 2.4, 0, r + 3, (x, y, z) -> {
			double off = off(x, z);
			if (off < Boats.WIDE + 4 || Math.hypot(x + 4, z - 5) < 11 || Math.hypot(x - cx, z - cz) < 7 || Math.hypot(x + 9, z + 9) < 8) return;
			fir(x, y, z, 6 + s.random.nextInt(6), 2 + s.random.nextDouble() * 0.8, s.pick(trees), true);
		});
		for (int i = 0; i < 4; i++) {
			double a = 0.9 + i * 1.45, out2 = Boats.out(a) + Boats.WIDE + 5;
			if (out2 > r - 1) continue;
			igloo((int) Math.round(Math.cos(a) * out2), (int) Math.round(Math.sin(a) * out2));
		}
		for (int i = 0; i < 28; i++) {
			double[] at = Boats.track(Math.TAU * i / 28, 0);
			light(at[0], 5, at[1]);
		}
		s.ring(r + 6, r + 7.4, (x, z, d) -> {
			for (int y = -2; y < 24; y++) s.add(x, y, z, "barrier");
		});
		clouds(r + 8, -22, "white_stained_glass");
	}

	/** How far a spot is from the middle of the track. */
	private static double off(double x, double z) {
		double a = Math.atan2(z, x), near = 99;
		for (int i = -6; i <= 6; i++) {
			double b = a + i * 0.035;
			near = Math.min(near, Math.hypot(Math.cos(b) * Boats.out(b) - x, Math.sin(b) * Boats.out(b) - z));
		}
		return near;
	}

	private void flat(int cx, int cz, double wide) {
		int level = s.floor(cx, cz);
		s.around(cx, cz, -1, wide, (x, z, d) -> {
			for (int y = level; y < level + 10; y++) s.clear(x, y, z);
			for (int y = level - 1; y >= level - 5; y--) s.set(x, y, z, "snow_block");
			s.floor(x, z, level);
		});
	}

	/** A pine as big as a house, with lights all over and a star. */
	private void tree(int cx, int y, int cz) {
		s.column(cx, y, y + 3, cz, "spruce_log");
		for (int k = 0; k < 14; k++) {
			double w = (1 - k / 14.0) * 5 * (0.72 + 0.28 * (1 - k % 4 / 4.0)) + 0.4;
			int at = y + 2 + k;
			s.around(cx, cz, -1, w, (x, z, d) -> {
				boolean rim = d > w - 1.1;
				s.set(x, at, z, d < 0.5 && at < y + 14 ? "spruce_log" : rim && s.noise(x * 3 + at, z * 3 - at, 1.4, 86) > 0.34 ? s.pick("redstone_block", "sea_lantern", "gold_block", "shroomlight") : "spruce_leaves[persistent=true]");
				if (rim && chance(0.4) && s.empty(x, at + 1, z)) s.set(x, at + 1, z, "snow");
			});
		}
		s.set(cx, y + 16, cz, "gold_block");
		s.set(cx, y + 17, cz, "end_rod[facing=up]");
	}

	private void cabin(int cx, int cz) {
		flat(cx, cz, 6);
		house(new Place(cx, s.floor(cx, cz), cz, lookIn(cx, cz)), 3, 3, false, new Look("spruce", new String[] {"cobblestone", "stone_bricks"}, new String[] {"spruce_planks", "stripped_spruce_wood"}, "dark_oak", "spruce", "spruce"));
	}

	private void snowman(int cx, int cz) {
		int y = s.floor(cx, cz);
		shape(cx - 3, y - 1, cz - 3, cx + 3, y + 9, cz + 3, (x, b, z) -> {
			double low = 2.5 - Math.sqrt(sq(x - cx) + sq(b - y - 1.4) + sq(z - cz)), mid = 1.9 - Math.sqrt(sq(x - cx) + sq(b - y - 4.4) + sq(z - cz)), head = 1.45 - Math.sqrt(sq(x - cx) + sq(b - y - 6.9) + sq(z - cz));
			return Math.max(low, Math.max(mid, head));
		}, (x, b, z) -> "snow_block");
		s.set(cx, y + 7, cz - 2, "orange_terracotta");
		s.set(cx - 1, y + 8, cz - 1, "coal_block");
		s.set(cx + 1, y + 8, cz - 1, "coal_block");
		s.box(cx - 1, y + 9, cz - 1, cx + 1, y + 9, cz + 1, "black_concrete");
		s.set(cx, y + 10, cz, "black_concrete");
	}

	private static double sq(double v) {
		return v * v;
	}

	private void igloo(int cx, int cz) {
		flat(cx, cz, 4.5);
		int y = s.floor(cx, cz);
		dome(cx, y - 0.5, cz, 3.6, 3.6, 1.2, (x, b, z) -> (x + b + z & 3) == 0 ? "packed_ice" : "snow_block");
		int[] in = {-Integer.signum(cx), -Integer.signum(cz)};
		if (Math.abs(cx) > Math.abs(cz)) in[1] = 0;
		else in[0] = 0;
		for (int k = 2; k <= 5; k++) for (int b = 0; b < 2; b++) s.clear(cx + in[0] * k, y + b, cz + in[1] * k);
		s.set(cx, y, cz, "campfire");
	}

	// Anvil rain

	private void yard() {
		s.disc(r + 0.4, (x, z, d) -> {
			s.set(x, -1, z, Anvils.plain(x, z));
			for (int k = 2; k <= 4; k++) s.set(x, -k, z, k == 2 ? "polished_deepslate" : "deepslate_bricks");
			s.floor(x, z, 0);
		});
		// A low rim of iron, and an oven of a wall around it.
		s.ring(r + 0.4, r + 1.9, (x, z, d) -> {
			boolean post = beside(x, z, 16, 0) < 0.7;
			for (int y = -4; y <= 1; y++) s.set(x, y, z, post ? "polished_blackstone" : y == 1 ? "iron_bars" : y == 0 ? "smooth_stone" : "deepslate_bricks");
			if (post) {
				s.set(x, 2, z, "polished_blackstone");
				s.set(x, 3, z, "lantern");
			}
			for (int y = 2; y < 22; y++) s.add(x, y, z, "barrier");
		});
		// The forge around it: lava in a ring, four cranes with an anvil each, chimneys that smoke.
		s.ring(r + 1.9, r + 6, (x, z, d) -> {
			boolean bank = d > r + 5 || d < r + 2.7;
			for (int y = -5; y <= -3; y++) s.set(x, y, z, bank || y == -5 ? mix(x, y, z, "blackstone", "deepslate_bricks", "polished_blackstone_bricks") : "lava");
		});
		s.ring(r + 6, r + 12, (x, z, d) -> {
			int down = (int) Math.round(5 + (r + 12 - d) * 1.1 + s.noise(x, z, 3, 90) * 3);
			for (int k = 3; k <= down; k++) s.set(x, -k, z, k == 3 ? mix(x, k, z, "polished_andesite", "stone_bricks", "cracked_stone_bricks", "polished_andesite") : stone(x, -k, z));
			s.floor(x, z, -2);
		});
		s.disc(r + 6, (x, z, d) -> {
			int down = (int) Math.round(6 + (1 - d / (r + 6)) * 12 + s.noise(x, z, 3, 91) * 3);
			for (int k = 5; k <= down; k++) s.add(x, -k, z, k == 5 ? "deepslate_bricks" : mix(x, -k, z, "deepslate", "cobbled_deepslate", "tuff"));
		});
		double far = r + 9;
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int x = (int) Math.round(Math.cos(a) * far), z = (int) Math.round(Math.sin(a) * far);
			crane(x, -2, z, a);
			double b = Math.TAU * i / 4;
			int hx = (int) Math.round(Math.cos(b) * (far + 0.5)), hz = (int) Math.round(Math.sin(b) * (far + 0.5));
			if (i % 2 == 0) giantAnvil(hx, -2, hz, i / 2);
			else chimney(hx, -2, hz);
		}
		for (int i = 0; i < 8; i++) light(Math.cos(Math.TAU * i / 8) * r * 0.6, 5, Math.sin(Math.TAU * i / 8) * r * 0.6);
		clouds(r + 15, -23, "gray_stained_glass");
	}

	/** An arm that reaches over the floor, high up, with an anvil on a chain. */
	private void crane(int x, int y, int z, double a) {
		int top = 19;
		s.box(x - 1, y, z - 1, x + 1, y + 1, z + 1, "polished_blackstone");
		for (int k = y + 2; k <= top; k++) {
			s.set(x, k, z, "orange_concrete");
			if (k % 3 == 0) for (int[] side : SIDES) s.set(x + side[0], k, z + side[1], "iron_bars");
		}
		double dx = -Math.cos(a), dz = -Math.sin(a), reach = Math.hypot(x, z) * 0.62;
		for (double t = -4; t <= reach; t += 0.4) {
			int px = (int) Math.round(x + dx * t), pz = (int) Math.round(z + dz * t);
			s.set(px, top + 1, pz, "orange_concrete");
			if (Math.floorMod((int) Math.round(t), 2) == 0) s.set(px, top + 2, pz, "iron_bars");
		}
		int bx = (int) Math.round(x - dx * 4), bz = (int) Math.round(z - dz * 4);
		s.box(bx - 1, top, bz - 1, bx + 1, top + 1, bz + 1, "gray_concrete");
		int hx = (int) Math.round(x + dx * reach), hz = (int) Math.round(z + dz * reach);
		s.column(hx, top - 2, top, hz, "iron_chain[axis=y]");
		s.set(hx, top - 3, hz, "anvil");
	}

	/** An anvil as big as a house. */
	private void giantAnvil(int cx, int y, int cz, int i) {
		boolean x = Math.abs(cx) < Math.abs(cz);
		Block iron = (a, b, c) -> mix(a, b, c, "gray_concrete", "polished_deepslate", "gray_concrete");
		int[][] tiers = {{5, 3, 0, 1}, {3, 2, 2, 2}, {2, 1, 3, 5}, {6, 3, 6, 8}};
		for (int[] t : tiers) s.box(cx - (x ? t[0] : t[1]), y + t[2], cz - (x ? t[1] : t[0]), cx + (x ? t[0] : t[1]), y + t[3], cz + (x ? t[1] : t[0]), iron::at);
		for (int k = -6; k <= 6; k++) for (int w = -3; w <= 3; w++) if (Math.abs(k) == 6 || Math.abs(w) == 3) s.set(cx + (x ? k : w), y + 8, cz + (x ? w : k), "light_gray_concrete");
	}

	private void chimney(int cx, int y, int cz) {
		for (int k = 0; k < 16; k++) {
			int at = y + k;
			double w = 3.4 - k * 0.07;
			tube(cx, cz, w, 1.3, at, at, (x, b, z) -> k0(b, y) ? "polished_blackstone_bricks" : mix(x, b, z, "bricks", "bricks", "granite", "bricks"));
		}
		s.around(cx, cz, -1, 1.6, (x, z, d) -> s.set(x, y + 13, z, "hay_block"));
		s.set(cx, y + 14, cz, "campfire[signal_fire=true]");
		s.around(cx, cz, -1, 1.6, (x, z, d) -> s.set(x, y, z, "magma_block"));
	}

	private static boolean k0(int b, int y) {
		return Math.floorMod(b - y, 5) == 0;
	}

	// The glass bridge

	private void glass() {
		int rows = Glass.rows(r), first = Glass.row(0, rows), last = Glass.row(rows - 1, rows);
		for (int i = 0; i < rows; i++) for (int side : new int[] {-1, 1}) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			s.set(Glass.row(i, rows) + a, -1, side * Glass.ASIDE + b, "light_blue_stained_glass");
			s.floor(Glass.row(i, rows) + a, side * Glass.ASIDE + b, 0);
		}
		// The start and the finish, like two stages of a show.
		for (int side : new int[] {-1, 1}) {
			int from = side < 0 ? -r - 3 : last + 4, to = side < 0 ? first - 4 : r + 3;
			boolean goal = side > 0;
			for (int x = from; x <= to; x++) for (int z = -5; z <= 5; z++) {
				boolean rim = Math.abs(z) == 5 || x == from || x == to;
				s.set(x, -1, z, rim ? goal ? "gold_block" : "polished_blackstone_bricks" : goal ? (x + z & 1) == 0 ? "white_concrete" : "black_concrete" : (x + z & 1) == 0 ? "red_concrete" : "white_concrete");
				double t = Math.max(Math.abs(z) / 5.0, Math.abs(x - (from + to) / 2.0) / ((to - from) / 2.0 + 0.5));
				for (int k = 2; k <= 3 + (int) ((1 - t) * 8 + s.noise(x, z, 3, 92) * 2 + 2); k++) s.set(x, -k, z, k == 2 ? "polished_blackstone" : stone(x, -k, z));
				s.floor(x, z, 0);
			}
			// Curtains at the back.
			int back = side < 0 ? from - 1 : to + 1;
			for (int z = -7; z <= 7; z++) for (int y = -1; y <= 11; y++) {
				boolean open = Math.abs(z) < 4 - y / 4 && y < 8;
				s.set(back, y, z, y >= 9 ? y == 9 ? "gold_block" : "red_wool" : open ? "black_concrete" : Math.floorMod(z, 3) == 0 ? "red_concrete" : goal ? "yellow_wool" : "red_wool");
			}
			for (int z : new int[] {-7, 7}) for (int y = -1; y <= 12; y++) s.set(back - side, y, z, y == 12 ? "shroomlight" : y % 4 == 3 ? "gold_block" : "polished_blackstone");
			for (int z = -6; z <= 6; z += 2) s.set(back - side, 10, z, z % 4 == 0 ? "sea_lantern" : "shroomlight");
			// Steps down from nothing: barriers, so nobody walks around it.
			for (int x = from; x <= to; x++) for (int y = 0; y < 14; y++) for (int z : new int[] {-6, 6}) s.add(x, y, z, "barrier");
			for (int z = -6; z <= 6; z++) for (int y = 0; y < 14; y++) s.add(back, y, z, "barrier");
		}
		// Two rails of lights, out of reach.
		for (int side : new int[] {-1, 1}) {
			for (int x = first - 5; x <= last + 5; x++) {
				for (int y = -3; y < 14; y++) s.add(x, y, side * 5, "barrier");
				s.set(x, 1, side * 8, Math.floorMod(x, 4) == 0 ? "shroomlight" : "yellow_concrete");
				s.set(x, 0, side * 8, "polished_blackstone");
				if (Math.floorMod(x, 8) == 0) {
					for (int y = -6; y <= 9; y++) s.set(x, y, side * 9, y == 9 ? "sea_lantern" : "polished_blackstone");
					s.set(x, 9, side * 8, "polished_blackstone");
					s.set(x, 8, side * 8, "pearlescent_froglight");
				}
			}
			for (int x = first - 4; x + 8 <= last + 5; x += 8) lights(x, 8, side * 9, x + 8, 8, side * 9, 2.2, 2, "shroomlight", "lantern[hanging=true]");
		}
		// Glowing dice, stars and rings that float around.
		for (int i = 0; i < 10; i++) {
			double a = Math.TAU * i / 10 + 0.3, out = r + between(4, 11);
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out), y = -4 + s.random.nextInt(12), w = 2;
			if (Math.abs(z) < 13) continue;
			String color = NEON[i % 4];
			if (i % 2 == 0) s.box(x - w, y, z - w, x + w, y + 4, z + w, (px, b, pz) -> {
				int ax = Math.abs(px - x), az = Math.abs(pz - z), ay = Math.abs(b - y - 2);
				if (Math.max(ax, Math.max(az, ay)) < 2) return null;
				boolean dot = (ax == 1 || ax == 2) && (az == 1 || az == 2) && (ay == 1 || ay == 2) && (ax == 2 ? 1 : 0) + (az == 2 ? 1 : 0) + (ay == 2 ? 1 : 0) == 1;
				return dot ? "black_concrete" : color.equals("cyan") ? "light_blue_concrete" : color.equals("magenta") ? "pink_concrete" : color.equals("lime") ? "lime_concrete" : "yellow_concrete";
			});
			else for (double t = 0; t < Math.TAU; t += 0.12) s.set((int) Math.round(x + Math.cos(t) * 4 * Math.sin(a)), (int) Math.round(y + 2 + Math.sin(t) * 4), (int) Math.round(z - Math.cos(t) * 4 * Math.cos(a)), (int) (t * 4) % 2 == 0 ? "sea_lantern" : color + "_stained_glass");
		}
		for (int x = -r; x <= r; x += 6) light(x, 3, 0);
		clouds(r + 10, -20, "purple_stained_glass");
	}

	// Bridge battle

	private void bridge() {
		int shore = Bridges.SHORE, hole = Bridges.HOLE, isle = Bridges.ISLE;
		for (int side : new int[] {-1, 1}) {
			String team = side < 0 ? "red" : "blue", wood = side < 0 ? "crimson" : "warped";
			for (int x = shore - 1; x <= hole + 6; x++) for (int z = -isle - 2; z <= isle + 2; z++) {
				double t = Math.max(Math.abs(z) / (isle + 1.5), Math.abs(x - (shore + hole + 4) / 2.0) / ((hole + 4 - shore) / 2.0 + 1.2)) + s.noise(x * side, z, 3, 93) * 0.09;
				if (t > 1 && Math.abs(z) > 1) continue;
				if (t > 1.15) continue;
				boolean path = Math.abs(z) <= 1 && x < hole - 2, ring = Math.max(Math.abs(x - hole), Math.abs(z)) == 2, inside = Math.max(Math.abs(x - hole), Math.abs(z)) <= 1;
				if (!inside) s.set(side * x, -1, z, ring ? team + "_concrete" : path ? team + "_terracotta" : t > 0.86 ? "stone_bricks" : s.noise(x, z, 2.5, 94) > 0.3 ? "moss_block" : "grass_block");
				int down = (int) Math.round(3 + (1 - Math.min(1, t)) * 13 + s.noise(x, z, 3, 95) * 3);
				if (inside || ring) down = Math.max(down, 9);
				for (int k = 2; k <= down; k++) {
					if (inside && k <= 6) continue;
					s.set(side * x, -k, z, inside && k == 7 ? "purple_stained_glass" : inside && k == 8 ? "sea_lantern" : ring ? k < 7 ? team + "_concrete" : "polished_blackstone" : k <= 3 ? "dirt" : stone(side * x, -k, z));
				}
				if (!inside) s.floor(side * x, z, 0);
			}
			// A tower behind the hole with their color, and trees in the back corners.
			int tx = side * (hole + 9);
			isle(tx, 0, 0, 5.4, 10, "grass_block", "dirt", this::stone);
			tube(tx, 0, 3.4, 1.3, 0, 13, (x, y, z) -> y == 13 || y == 0 ? "polished_andesite" : y % 5 == 4 && Math.abs(z) < 1 ? team + "_stained_glass" : mix(x, y, z, "stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks"));
			tube(tx, 0, 4.2, 1.3, 13, 14, (x, y, z) -> y == 13 ? "polished_andesite" : (x + z & 1) == 0 ? "stone_bricks" : null);
			spire(tx, 15, 0, 3.8, 9, (x, y, z) -> y % 3 == 0 ? "white_concrete" : team + "_concrete", "gold_block");
			s.set(tx, 5, 0, "sea_lantern");
			for (int z : new int[] {-1, 1}) {
				tree(side * (shore + 13), 0, z * (isle + 7), "oak", 7.5, 3.6, 0.55, 5, 2);
				isle(side * (shore + 13), 0, z * (isle + 7), 4.6, 8, "grass_block", "dirt", this::stone);
				fall(side * (shore + 13), 0, z * (isle + 7), 4.4, 0.7 * z * side, 15);
				flag(side * (shore + 1), 0, z * (isle - 1), 7, 3, wood + "_fence", team, "white");
				s.set(side * (hole + 3), 0, z * 4, "lantern");
				light(side * (shore + 5), 4, z * 4);
			}
		}
		for (int x = -shore + 1; x < shore; x++) for (int z = -1; z <= 1; z++) {
			s.set(x, -1, z, (x == 0 ? "white" : x < 0 ? "red" : "blue") + "_terracotta");
			s.floor(x, z, 0);
		}
		for (int x = -shore + 3; x < shore; x += 6) light(x, 5, 0);
		for (int i = 0; i < 6; i++) {
			double a = Math.PI / 2 + (i - 2.5) * 0.36 + (i % 2) * Math.PI;
			balloon(Math.cos(a) * 36, 3 + i * 2, Math.sin(a) * 36, 3.6 + i % 3 * 0.5, RAINBOW[i], "white");
		}
		wall();
		clouds(r + 8, -23, "white_stained_glass");
	}

	// Sky wars

	private void skies() {
		int all = s.players, ring = SkyWars.ring(all);
		// The middle: a wide island with a round temple, and a giant tree in it.
		int main = 9;
		s.disc(main + 2, (x, z, d) -> {
			double t = d / (main + 1 + s.noise(x, z, 4, 96) * 1.2);
			if (t > 1) return;
			boolean path = d > 4.4 && d < 6 || (Math.abs(x) < 2 || Math.abs(z) < 2) && d > 3;
			s.set(x, -1, z, path ? mix(x, 0, z, "stone_bricks", "mossy_stone_bricks", "polished_andesite", "cracked_stone_bricks") : "grass_block");
			int down = (int) Math.round(3 + 14 * Math.pow(1 - t, 0.75) + Math.max(0, s.noise(x, z, 2.2, 97)) * 5);
			for (int k = 2; k <= down; k++) s.set(x, -k, z, k < 4 ? "dirt" : stone(x, -k, z));
			s.floor(x, z, 0);
		});
		tree(0, 0, 0, "cherry", 12, 6, 0.5, 7, 5);
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int px = (int) Math.round(Math.cos(a) * 7), pz = (int) Math.round(Math.sin(a) * 7);
			column(px, 0, pz, 5 + i % 2);
			int[] at = {(int) Math.round(Math.cos(a) * 4.6), (int) Math.round(Math.sin(a) * 4.6)};
			s.set(at[0], 0, at[1], "chest[facing=" + facing(at[0], at[1]) + "]");
			s.set(at[0], -1, at[1], "gold_block");
			light(px, 4, pz);
		}
		fall(0, 0, 0, main * 0.8, 1.1, 18);
		petals(0, 0, 0, main);
		String[] woods = {"oak", "cherry", "birch", "spruce", "acacia", "dark_oak", "jungle", "mangrove"};
		for (int i = 0; i < all; i++) {
			int[] at = isle(i, all);
			double a = Math.atan2(at[1], at[0]);
			grassy(at[0], 0, at[1], 5.6, 9);
			// Everyone gets the same ground to stand on, whatever shape the rock has.
			s.around(at[0], at[1], -1, 4.3, (x, z, d) -> {
				if (!s.solid(x, -1, z)) s.set(x, -1, z, "grass_block");
				if (!s.solid(x, -2, z)) s.set(x, -2, z, "dirt");
				s.floor(x, z, 0);
			});
			s.set(at[0], -1, at[1], "polished_andesite");
			double back = a + 0.0;
			String wood = woods[i % woods.length];
			int tx = at[0] + (int) Math.round(Math.cos(back) * 3.4), tz = at[1] + (int) Math.round(Math.sin(back) * 3.4);
			if (wood.equals("spruce")) fir(tx, 0, tz, 8, 2.4, "spruce", false);
			else tree(tx, 0, tz, wood, 5.5, 2.8, 0.55, 4, 2);
			for (int k = 0; k < 3; k++) {
				double b = a + Math.PI + (k - 1) * 1.55 + (k == 1 ? 0.5 : 0);
				int cx = at[0] + (int) Math.round(Math.cos(b) * 3.1), cz = at[1] + (int) Math.round(Math.sin(b) * 3.1);
				for (int y = 0; y < 4; y++) s.clear(cx, y, cz);
				if (!s.solid(cx, -1, cz)) s.set(cx, -1, cz, "grass_block");
				s.set(cx, 0, cz, "chest[facing=" + facing(at[0] - cx, at[1] - cz) + "]");
			}
			for (int y = 0; y < 4; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if ((dx | dz) == 0 || y < 2) if (!String.valueOf(s.get(at[0] + dx, y, at[1] + dz)).startsWith("chest")) s.clear(at[0] + dx, y, at[1] + dz);
			if (i % 2 == 0) fall(at[0], 0, at[1], 5, 0.4, 14);
			petals(at[0], 0, at[1], 4.5);
			light(at[0], 4, at[1]);
		}
		// Small rocks between the middle and everyone, to rest on.
		if (ring >= 28) for (int i = 0; i < all; i++) {
			double a = Math.TAU * (i + 0.5) / all, out = (ring + main) / 2.0;
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out);
			if (all > 10 && i % 2 == 1) continue;
			grassy(x, i % 2 == 0 ? 2 : -1, z, 2.4, 5);
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.2;
			if (i % 2 == 0) balloon(Math.cos(a) * (r + 7), 6 + i * 2, Math.sin(a) * (r + 7), 5, RAINBOW[i + 1], "white");
			else grassy(Math.cos(a) * (r + 8), 8 - i, Math.sin(a) * (r + 8), 5, 9);
		}
		s.ring(r + 2, r + 3.4, (x, z, d) -> {
			for (int y = -20; y < Sketch.CEILING; y++) s.add(x, y, z, "barrier");
		});
		clouds(r + 10, -24, "white_stained_glass");
	}
}
