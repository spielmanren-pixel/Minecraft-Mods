package dev.matchpoint;

/** A child's room, and you're as small as a mouse in it: wooden blocks in the middle, and a bed as big as a house. */
final class RoomMap extends Site {
	private static final String RED = "mangrove_planks", YELLOW = "bamboo_planks", TEAL = "warped_planks", PLAIN = "birch_planks", WHITE = "smooth_quartz";
	private static final int TALL = 29;
	private final int wall;
	/** How big things are here, compared to the usual room. */
	private final double q;

	RoomMap(Sketch s) {
		super(s);
		wall = r + 3;
		q = Math.pow(k, 0.85);
	}

	@Override
	void draw() {
		s.bottom = -3;
		floor();
		walls();
		beams();
		blocks();
		train();
		bed();
		desk();
		shelf();
		bear(wall - 13 * q, wall - 13 * q);
		ball(-wall + 10 * q, wall - 10.5 * q, 5.6 * q);
		toys();
		s.glow(10, 9, 12);
	}

	// The room

	private void floor() {
		double rug = 18 * k;
		for (int x = -wall - 1; x <= wall + 1; x++) for (int z = -wall - 1; z <= wall + 1; z++) {
			double d = far(x, z);
			// Long boards with a dark line between them, and a round rug.
			boolean line = Math.floorMod(x, 6) == 0 || Math.floorMod(z + Math.floorDiv(x, 6) * 13, 31) == 0;
			s.set(x, -1, z, d < rug ? d > rug - 1.3 ? "white_wool" : d > rug - 3.6 && d < rug - 2.3 ? "white_wool" : "blue_wool" : line ? "spruce_planks" : "oak_planks");
			s.set(x, -2, z, "spruce_planks");
			s.set(x, -3, z, "spruce_planks");
			s.floor(x, z, 0);
		}
	}

	/** White panels up to a rail, and one quiet color above it. */
	private void walls() {
		for (int turn = 0; turn < 4; turn++) {
			// Seen from inside: its front looks into the room.
			Mason.Plot p = new Mason.Plot(s, turn == 1 ? wall : turn == 3 ? -wall : 0, 0, turn == 0 ? -wall : turn == 2 ? wall : 0, turn);
			for (int u = -wall; u <= wall; u++) for (int h = 0; h <= TALL; h++) {
				int in = Math.floorMod(u + wall, 9);
				boolean rail = h < 2 || h == 9 || h == TALL;
				p.set(u, h, 0, rail ? WHITE : h < 9 ? in == 0 || h == 2 || h == 8 ? WHITE : "calcite" : cloud(u + turn * 97, h) ? "white_wool" : "light_blue_wool");
				p.set(u, h, 1, "white_terracotta");
				if (h == 0 || h == 9) p.set(u, h, -1, h == 0 ? WHITE : "smooth_quartz_slab[type=top]");
			}
			// Two steps of molding where the ceiling would begin.
			for (int u = -wall; u <= wall; u++) for (int v = 1; v <= 2; v++) p.set(u, TALL + v - 2, -v, WHITE);
			for (int u = -wall; u <= wall; u++) p.set(u, TALL, -1, WHITE);
			if (turn == 0) window(p);
			if (turn == 2) {
				door(p);
				clock(p, (int) Math.round(-wall * 0.55), 19);
			}
			if (turn == 3) drawing(p, (int) Math.round(-wall * 0.35), 14);
		}
	}

	/** What's left of the ceiling: beams from wall to wall, and the lamp that hangs in the middle. */
	private void beams() {
		int off = (int) Math.round(wall * 0.56);
		for (int at : new int[] {-off, 0, off}) for (int i = -wall; i <= wall; i++) for (int w = 0; w < 2; w++) for (int y = 0; y < 2; y++) {
			s.set(at + w, TALL + 1 + y, i, WHITE);
			s.set(i, TALL + 1 + y, at + w, WHITE);
		}
		double size = 3.6 * q, y = TALL - 5;
		s.column(0, (int) y, TALL, 0, "black_concrete");
		sculpt.make(Forms.turned(0, 0, y - size, y + 1, h -> size * Math.sqrt(Math.max(0, 1 - Math.pow((h - y + size) / (size + 1), 2))) + 0.6), -size - 2, y - size, -size - 2, size + 2, y + 1, size + 2, (px, py, pz, up, in) -> in < 1.2 ? TEAL : null, true, false);
		sculpt.make(Forms.ball(0, y - size + 0.4, 0, 2.1 * q), -4 * q, y - size - 3 * q, -4 * q, 4 * q, y, 4 * q, (px, py, pz, up, in) -> "ochre_froglight", true, false);
	}

	/** Wallpaper with a sky on it: a few big clouds, flat below and round above. */
	private static boolean cloud(int u, int h) {
		int n = Math.floorDiv(u, 27), at = Math.floorMod(u, 27);
		if (Math.floorMod(n * 7, 5) == 4) return false;
		double low = 13 + Math.floorMod(n * 5, 3) * 4, x = at - 13, size = 0.85 + Math.floorMod(n * 3, 4) * 0.12;
		if (h < low) return false;
		return Forms.len(x / size, (h - low) / size) < 3.9 || Forms.len(x / size + 4.4, (h - low) / size) < 2.6 || Forms.len(x / size - 4.8, (h - low) / size) < 3;
	}

	/** Ten past ten, like on every picture of a clock. */
	private void clock(Mason.Plot p, int u0, int h0) {
		for (int u = -5; u <= 5; u++) for (int h = -5; h <= 5; h++) {
			double d = Forms.len(u, h);
			if (d > 5.4) continue;
			boolean hand = h >= 0 && (Math.abs(u) == h && h < 4 || h == 0 && u == 0), mark = d > 3.6 && d < 4.4 && (u == 0 || h == 0);
			p.set(u0 + u, h0 + h, -1, d > 4.4 ? RED : hand || mark ? "black_concrete" : WHITE);
		}
	}

	/** A house, a tree and the sun, the way everybody has drawn them once. */
	private void drawing(Mason.Plot p, int u0, int h0) {
		String[] rows = {"GGGGGGGGGGGGG", "WWRRDRRWWBWWW", "WWRRDRRWWBWWW", "WWRBRRRWGGGWW", "WWRRRRRWGGGWW", "WOOOOOOOWGWWW", "WWOOOOOWWWWYY", "WWWOOOWWWWYYY", "WWWWWWWWWWWYY"};
		for (int h = -1; h <= rows.length; h++) for (int u = -1; u <= 13; u++) {
			boolean rim = h < 0 || h == rows.length || u < 0 || u == 13;
			char c = rim ? 'F' : rows[h].charAt(u);
			p.set(u0 + u, h0 + h, rim ? -1 : 0, switch (c) {
				case 'F' -> "stripped_dark_oak_wood";
				case 'G' -> "lime_wool";
				case 'R' -> "red_wool";
				case 'D' -> "brown_wool";
				case 'B' -> u > 7 ? "brown_wool" : "light_blue_wool";
				case 'O' -> "orange_wool";
				case 'Y' -> "yellow_wool";
				default -> "white_concrete";
			});
		}
	}

	private void window(Mason.Plot p) {
		int half = (int) Math.round(8 * q), low = 11, high = 26, off = (int) Math.round(-1 * q);
		for (int u = -half; u <= half; u++) for (int h = low; h <= high; h++) for (int v = 0; v < 2; v++) {
			boolean rim = Math.abs(u) == half || h == low || h == high, cross = Math.abs(u) < 1 || h == low + 9;
			p.set(u + off, h, v, rim || cross ? WHITE : v == 0 ? "glass" : null);
			if (!(rim || cross) && v == 1) p.clear(u + off, h, v);
		}
		for (int u = -half - 1; u <= half + 1; u++) for (int v = -2; v < 0; v++) p.set(u + off, low - 1, v, WHITE);
		// Curtains that hang in straight folds, down to the floor.
		for (int sgn : new int[] {-1, 1}) for (int i = 0; i < 5; i++) for (int h = 1; h <= high + 1; h++) p.set(off + sgn * (half - 1 + i), h, i % 2 == 0 ? -2 : -1, "yellow_wool");
		for (int u = -half - 5; u <= half + 5; u++) p.set(u + off, high + 2, -1, "stripped_spruce_wood[axis=x]");
	}

	private void door(Mason.Plot p) {
		int half = (int) Math.round(7 * q), high = 26;
		for (int u = -half; u <= half; u++) for (int h = 0; h <= high; h++) {
			boolean rim = Math.abs(u) == half || h == high, panel = Math.abs(u) >= 2 && Math.abs(u) <= half - 3 && (h >= 3 && h <= 11 || h >= 15 && h <= 23);
			p.set(u, h, 0, rim ? WHITE : panel ? "birch_planks" : "stripped_birch_wood");
			p.clear(u, h, -1);
			if (rim) p.set(u, h, -1, WHITE);
		}
		mason.make(p, Forms.ball(half - 2.5, 13, -2, 1.3), half - 5, 11, -4, half, 15, 0, (u, h, v, up, in) -> "gold_block", true);
	}

	private final Mason mason = new Mason(super.s);

	// The castle of blocks in the middle

	/** One wooden block with soft edges. */
	private void brick(double x, double y, double z, double hx, double hy, double hz, String wood) {
		sculpt.make(Forms.box(x, y - 0.5, z, hx, hy, hz, 0.9), x - hx - 1, y - hy - 1, z - hz - 1, x + hx + 1, y + hy + 1, z + hz + 1, (a, b, c, up, in) -> wood);
	}

	private static final String[] LETTERS = {"010101111101101", "110101110101110", "011100100100011"};

	/** Somebody built this before dinner: four cubes, a board on them, two towers and two cubes with letters. */
	private void blocks() {
		double f = Math.max(0.72, Math.pow(k, 0.5));
		int half = (int) Math.round(8 * f), cube = (int) Math.round(5 * f), low = (int) Math.round(6 * f), high = low + 2;
		String[] woods = {RED, YELLOW, TEAL, "cherry_planks"};
		int i = 0;
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
			String wood = woods[i++];
			for (int a = 0; a < cube; a++) for (int c = 0; c < cube; c++) for (int y = 0; y < low; y++) {
				boolean edge = (a == 0 || a == cube - 1 ? 1 : 0) + (c == 0 || c == cube - 1 ? 1 : 0) + (y == 0 || y == low - 1 ? 1 : 0) > 1;
				s.set(sx * (half - a), y, sz * (half - c), edge ? wood : wood);
			}
		}
		// The board has a soft edge all around.
		for (int x = -half - 1; x <= half + 1; x++) for (int z = -half - 1; z <= half + 1; z++) {
			boolean rx = Math.abs(x) == half + 1, rz = Math.abs(z) == half + 1;
			if (rx && rz) continue;
			if (rx || rz) {
				String to = rx ? x < 0 ? "east" : "west" : z < 0 ? "south" : "north";
				s.set(x, low, z, "birch_stairs[half=top,facing=" + to + "]");
				s.set(x, low + 1, z, "birch_stairs[facing=" + to + "]");
			} else for (int y = low; y < high; y++) s.set(x, y, z, PLAIN);
			s.floor(x, z, high);
		}
		int at = half - (int) Math.round(2.4 * f);
		double wide = 2.6 * f;
		for (int sgn : new int[] {-1, 1}) {
			int x = sgn * at, z = -sgn * at;
			sculpt.make(Forms.drum(x, high - 0.5, z, high + 5 * f, wide, wide), x - 5, high, z - 5, x + 5, high + 7, z + 5, (a, b, c, up, in) -> YELLOW, true, false);
			mason.cone(x, Math.round(high + 5 * f) + 0.5, z, wide + 1.1, 6 * f, Tones.of(sgn < 0 ? RED : TEAL), sgn < 0 ? RED : TEAL);
			// A cube with a letter on each side.
			int e = (int) Math.max(5, Math.round(5 * f)), x0 = x - e / 2, z0 = -z - e / 2;
			for (int a = 0; a < e; a++) for (int c = 0; c < e; c++) for (int y = 0; y < e + 2; y++) {
				boolean ea = a == 0 || a == e - 1, ec = c == 0 || c == e - 1, ey = y == 0 || y == e + 1;
				if (!ea && !ec && !ey) continue;
				String block = ey ? sgn < 0 ? TEAL : RED : PLAIN;
				int u = (ea ? c : a) - e / 2, row = (e + 1) / 2 + 2 - y;
				if (!ey && ea != ec && Math.abs(u) <= 1 && row >= 0 && row < 5) {
					boolean flip = ea ? a == 0 : c == e - 1, in = LETTERS[sgn < 0 ? 0 : 1].charAt(row * 3 + (flip ? u : -u) + 1) == '1';
					if (in) block = sgn < 0 ? TEAL : RED;
				}
				s.set(x0 + a, high + y, z0 + c, block);
			}
		}
		// Two wedges, a xylophone, and a ladder where the train passes.
		wedge(0, -half - 2, 0, -1, high, 2, RED);
		wedge(-half - 2, 0, -1, 0, high, 2, TEAL);
		xylophone(half + 2, high);
		for (int y = 0; y < high; y++) for (int x : new int[] {-1, 0, 1}) {
			s.set(x, y, half, y >= low ? PLAIN : "stripped_spruce_wood");
			if (y >= low) s.set(x, y, half + 1, PLAIN);
			s.set(x, y, half + (y >= low ? 2 : 1), "ladder[facing=south]");
			if (y >= low - 1) s.set(x, y, half + 1, y >= low ? PLAIN : "stripped_spruce_wood");
			s.set(x, y, half + 2, "ladder[facing=south]");
			s.set(x, y, half + 1, y >= low ? PLAIN : "stripped_spruce_wood");
		}
		s.heart = high;
	}

	/** A slope cut from one piece of wood, half a block at a time. */
	private void wedge(int x, int z, int dx, int dz, int high, int half, String wood) {
		// In a small room there's only space for a steep one.
		if (Math.abs(x + z) + high * 2 > s.startRadius - 3) {
			String up = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";
			for (int i = 0; i < high; i++) for (int q = -half; q <= half; q++) {
				int px = x + dx * i + (dx == 0 ? q : 0), pz = z + dz * i + (dz == 0 ? q : 0), top = high - 1 - i;
				for (int y = 0; y < top; y++) s.set(px, y, pz, wood);
				s.set(px, top, pz, Tones.steps(wood) + "_stairs[facing=" + up + "]");
				s.floor(px, pz, top + 1);
			}
			return;
		}
		for (int i = 0; i < high * 2; i++) for (int q = -half; q <= half; q++) {
			int px = x + dx * i + (dx == 0 ? q : 0), pz = z + dz * i + (dz == 0 ? q : 0), twice = high * 2 - 1 - i;
			// Its sides have a lighter piece let into them.
			for (int y = 0; y < twice / 2; y++) s.set(px, y, pz, Math.abs(q) == half && i > 0 && y > 0 && y < twice / 2 - 1 ? "birch_planks" : wood);
			if (twice % 2 == 1) s.set(px, twice / 2, pz, Tones.steps(wood) + "_slab");
			s.floor(px, pz, (twice + 1) / 2);
		}
	}

	private static final String[] BARS = {"red_wool", "orange_wool", "yellow_wool", "lime_wool", "green_wool", "light_blue_wool", "blue_wool", "purple_wool", "magenta_wool", "pink_wool", "red_wool", "orange_wool"};

	/** Every bar is a step, and the higher they are the shorter they get. */
	private void xylophone(int x, int high) {
		int deep = x + high * 2 > s.startRadius - 3 ? 1 : 2;
		for (int i = 0; i < high; i++) {
			int y = high - 1 - i, half = 2 + i * 3 / Math.max(1, high);
			for (int d = 0; d < deep; d++) for (int z = -half; z <= half; z++) {
				s.set(x + i * deep + d, y, z, BARS[Math.min(BARS.length - 1, i)]);
				if (Math.abs(z) == half - 1) for (int b = 0; b < y; b++) s.set(x + i * deep + d, b, z, "stripped_dark_oak_wood");
				s.floor(x + i * deep + d, z, y + 1);
			}
		}
		// What one plays it with.
		if (deep < 2) return;
		double mx = x + high + 2, mz = 8;
		trees.wood(new double[][] {{mx - 5, 0, mz, 0.4}, {mx + 3, 0.4, mz - 1.5, 0.4}}, "stripped_birch_wood");
		sculpt.make(Forms.ball(mx + 3.6, 0.9, mz - 1.6, 1.5), mx, 0, mz - 4, mx + 6, 3, mz + 1, (a, b, c, up, in) -> "red_wool", true, false);
	}

	// Around it

	/** An engine and its wagons on a straight track of wood. */
	private void train() {
		double f = Math.max(0.72, Math.pow(k, 0.5));
		int q = r > 90 ? 2 : 1, z = (int) Math.round(8 * f) + 7 * q, wagons = r < 30 ? 1 : 2, long1 = 12 + wagons * 9, x0 = -(long1 * q) / 2;
		for (int x = x0 - 6 * q; x <= x0 + (long1 + 5) * q; x++) for (int c = -3 * q; c <= 4 * q - 1; c++) {
			if (s.toStart(x, z + c) < 2) continue;
			boolean rail = Math.floorDiv(c, q) == -2 || Math.floorDiv(c, q) == 2;
			if (rail || Math.floorMod(Math.floorDiv(x, q), 3) == 0) s.set(x, -1, z + c, rail ? "stripped_dark_oak_wood" : "birch_planks");
		}
		for (int x = x0; x < x0 + long1 * q; x++) if (s.toStart(x, z) < 4 * q) return;
		// Here u runs along the track to the engine, and v across it.
		Mason.Plot p = new Mason.Plot(s, x0, 0, z + 2 * q, 0);
		String[] woods = {TEAL, YELLOW}, cargo = {"red_wool", "blue_wool"};
		for (int w = 0; w < wagons; w++) {
			int u = w * 9;
			wheels(p, q, u + 2);
			wheels(p, q, u + 6);
			p.big(q, u, 1, 0, u + 7, 4, 4, woods[w % 2]);
			p.big(q, u + 1, 2, 1, u + 6, 4, 3, null);
			p.big(q, u + 1, 2, 1, u + 6, 3, 3, cargo[w % 2]);
			p.big(q, u + 2, 4, 1, u + 3, 5, 3, cargo[w % 2]);
			p.big(q, u + 5, 4, 2, u + 5, 4, 3, "white_wool");
			p.big(q, u + 8, 1, 2, u + 8, 1, 2, "black_concrete");
		}
		int u = wagons * 9;
		wheels(p, q, u + 1);
		wheels(p, q, u + 5);
		wheels(p, q, u + 9);
		p.big(q, u, 1, 0, u + 10, 1, 4, "stripped_dark_oak_wood");
		// The boiler lies on it, as round as five blocks can be.
		for (int v = 0; v < 5; v++) for (int h = 2; h < 7; h++) {
			boolean corner = (v == 0 || v == 4) && (h == 2 || h == 6);
			if (!corner) p.big(q, u + 4, h, v, u + 9, h, v, RED);
			if (!corner) p.big(q, u + 6, h, v, u + 6, h, v, "gold_block");
			if (v > 0 && v < 4 && h > 2 && h < 6) p.big(q, u + 10, h, v, u + 10, h, v, v == 2 && h == 4 ? "sea_lantern" : YELLOW);
		}
		p.big(q, u + 8, 7, 2, u + 8, 9, 2, "black_concrete");
		p.big(q, u + 7, 10, 2, u + 9, 10, 2, RED);
		p.big(q, u + 8, 10, 1, u + 8, 10, 3, RED);
		p.big(q, u + 5, 7, 2, u + 5, 7, 2, "gold_block");
		p.big(q, u, 2, 0, u + 3, 7, 4, RED);
		p.big(q, u + 1, 2, 1, u + 3, 7, 3, null);
		p.big(q, u + 1, 5, 0, u + 2, 6, 0, null);
		p.big(q, u + 1, 5, 4, u + 2, 6, 4, null);
		p.big(q, u - 1, 8, -1, u + 4, 8, 5, YELLOW);
		p.big(q, u + 11, 0, 1, u + 11, 1, 3, YELLOW);
	}

	/** Two of them, on both sides of the train, with a yellow hub. */
	private void wheels(Mason.Plot p, int q, int u) {
		double cu = (u + 0.5) * q - 0.5, ch = 1.5 * q - 0.2;
		for (int v : new int[] {-1, 5}) {
			double cv = (v + 0.5) * q - 0.5;
			mason.make(p, (a, h, c) -> Math.max(Forms.len(a - cu, h - ch) - 1.95 * q, Math.abs(c - cv) - q * 0.5), cu - 2 * q - 1, 0, cv - q, cu + 2 * q + 1, ch + 2 * q + 1, cv + q, (a, h, c, up, in) -> Forms.len(a - cu, h - ch) < 0.75 * q ? YELLOW : "polished_blackstone", true);
		}
	}

	/** What nobody put away: crayons, marbles, dice, and a row of dominoes that's about to fall. */
	private void toys() {
		int[] n = {0};
		String[] wax = {"red_concrete", "lime_concrete", "orange_concrete", "light_blue_concrete", "magenta_concrete"}, glass = {"light_blue_stained_glass", "lime_stained_glass", "orange_stained_glass"};
		fill(wall - 1, (int) Math.round(11 * k * k), 4.4, 7.5 * m, (x, y, z, room) -> {
			int kind = n[0]++;
			switch (kind % 4) {
				case 0 -> {
					// A crayon with its paper still on.
					boolean along = Tones.grain(x, 9, z) > 0.5;
					double c = along ? 1 : 0, q = along ? 0 : 1, half = Math.min(6.5, room + 1);
					for (double t = -half; t < half + 3; t += 1) if (s.toStart((int) (x + c * t), (int) (z + q * t)) < 4.2) return;
					String color = wax[kind / 4 % wax.length];
					sculpt.make((px, py, pz) -> {
						double u = (px - x) * c + (pz - z) * q, v = (px - x) * q + (pz - z) * c, w = u > half ? Math.max(0.6, 2.2 - (u - half) * 0.62) : 2.3;
						return Math.max(Forms.len(v, py - 2) - w, Math.max(-half - u, u - half - 3.4));
					}, x - half - 4, 0, z - half - 4, x + half + 4, 5, z + half + 4, (px, py, pz, up, in) -> {
						double u = (px - x) * c + (pz - z) * q;
						return u > half - 0.5 || u < -half + 0.6 ? color : Math.abs(Math.abs(u) - half + 2) < 0.6 || Math.abs(u) < 0.6 ? "black_concrete" : color.replace("concrete", "wool");
					}, true, false);
				}
				case 1 -> {
					for (int i = 0; i < 3; i++) {
						double a = i * 2.2 + x, d = i == 0 ? 0 : 3.2, w = 1.7 - i * 0.25, mx = x + Math.cos(a) * d, mz = z + Math.sin(a) * d;
						String color = glass[i];
						if (s.toStart((int) mx, (int) mz) > 3) sculpt.make(Forms.ball(mx, w - 0.5, mz, w), mx - 3, 0, mz - 3, mx + 3, 4, mz + 3, (px, py, pz, up, in) -> in > 0.9 ? "white_concrete" : color, true, false);
					}
				}
				case 2 -> {
					// Six eyes on top, and fewer on its sides.
					for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int h = 0; h < 5; h++) {
						boolean dot = h == 4 && Math.abs(a) == 1 && b != 1 && b != -1 || Math.abs(a) == 2 && (h == 2 && b == 0 || h == 1 && b == a / 2 || h == 3 && b == -a / 2) || Math.abs(b) == 2 && (h == 1 && a == 1 || h == 3 && a == -1);
						if (Math.abs(a) == 2 && Math.abs(b) == 2 && (h == 0 || h == 4)) continue;
						s.set(x + a, h, z + b, dot ? "black_concrete" : "smooth_quartz");
					}
				}
				default -> {
					boolean along = Tones.grain(x, 6, z) > 0.5;
					for (int i = -2; i <= 2; i++) for (int w = -2; w <= 2; w++) for (int h = 0; h < 9; h++) {
						int px = x + (along ? i * 3 : w), pz = z + (along ? w : i * 3);
						if (s.toStart(px, pz) < 3 || !s.empty(px, h, pz)) continue;
						// Two halves with two to five eyes each, and a line between them.
						int row = h > 4 ? h - 6 : h - 2, eyes = h > 4 ? 5 - Math.floorMod(i, 4) : 2 + Math.floorMod(i, 4);
						boolean eye = h != 4 && Math.abs(row) < 2 && (w == 0 && row == 0 ? eyes % 2 == 1 : w == row && w != 0 || w == -row && w != 0 && eyes > 3);
						s.set(px, h, pz, eye ? "black_concrete" : h == 4 ? "light_gray_concrete" : "smooth_quartz");
					}
				}
			}
		}, "oak_planks", "spruce_planks");
	}

	/** A bed with room below it, and a blanket that hangs down to the floor. */
	private void bed() {
		double x0 = -wall + 1, wide = 16 * q, z0 = -wall + 1, far = 28 * q, high = 8 * q, cx = x0 + wide / 2, z1 = z0 + far;
		String wood = "stripped_spruce_wood";
		for (double x : new double[] {x0 + 1, x0 + wide - 1}) for (double z : new double[] {z0 + 1, z1 - 1}) brick(x, 5 * q, z, 1.1, z < z0 + 2 ? 9 * q : 6 * q, 1.1, wood);
		// The board at its head swings up in the middle.
		sculpt.make((x, y, z) -> Math.max(Math.abs(z - z0 - 1) - 1, Math.max(Math.abs(x - cx) - wide / 2, Math.max(4 * q - y, y - 14.5 * q - 2.6 * q * Math.cos((x - cx) / wide * Math.PI)))), x0, 3, z0 - 1, x0 + wide, 18 * q, z0 + 3, (x, y, z, up, in) -> "spruce_planks");
		sculpt.make(Forms.box(cx, 7 * q, z1 - 1, wide / 2, 2.6 * q, 0.9, 0.5), x0, 4, z1 - 3, x0 + wide, 11 * q, z1 + 1, (x, y, z, up, in) -> "spruce_planks");
		for (double x : new double[] {x0 + 0.8, x0 + wide - 0.8}) brick(x, 5.6 * q, z0 + far / 2, 0.8, 0.9 * q, far / 2 - 1, "spruce_planks");
		sculpt.make(Forms.box(cx, 7 * q, z0 + far / 2, wide / 2 - 1, 1.6 * q, far / 2 - 2, 0.8), x0, 4, z0, x0 + wide, 10 * q, z1, (x, y, z, up, in) -> "white_wool", true, false);
		// The blanket, with a wide fold at its top.
		double from = z0 + 9.5 * q;
		sculpt.make((x, y, z) -> {
			double over = x - (x0 + wide - 0.4), wave = 0.5 * Math.sin(z * 0.9 / q) + 0.3 * Math.sin(z * 0.41 + 1), top = 8.9 * q + 0.35 * Math.sin(x * 0.7 + z * 0.33) * Math.sin(z * 0.45);
			double flat = Math.max(Math.abs(y - top) - 0.75, Math.max(x0 + 0.6 - x, over - 0.8)), side = Math.max(Math.abs(over - 0.7 - wave * Sketch.clamp((top - y) / 5, 0, 1)) - 0.65, Math.max(y - top - 0.3, 2.3 * q + wave - y));
			return Math.max(Math.min(flat, side), Math.max(from - z, z - z1 + 2.4));
		}, x0, 1, from - 1, x0 + wide + 3, 11 * q, z1, (x, y, z, up, in) -> z < from + 2.6 * q ? "white_wool" : "blue_wool", true, false);
		// Pillows.
		for (int sgn : new int[] {-1, 1}) sculpt.make((x, y, z) -> {
			double u = (x - cx - sgn * 3.7 * q) / (3.6 * q), v = (z - z0 - 5.2 * q) / (2.9 * q), h = (y - 9.7 * q) / (1.7 * q);
			return (Math.pow(Math.pow(Math.abs(u), 3.2) + Math.pow(Math.abs(v), 3.2) + Math.pow(Math.abs(h), 2), 0.4) - 1) * 1.7 * q;
		}, cx + sgn * 3.7 * q - 5 * q, 7 * q, z0, cx + sgn * 3.7 * q + 5 * q, 13 * q, z0 + 10 * q, (x, y, z, up, in) -> "white_wool", false, false);
		top(x0 + 1, z0 + 2, x0 + wide - 1, z1 - 2);
		// Books to climb on, from the foot of the bed.
		int steps = (int) Math.round(9 * q);
		int bx = (int) Math.round(cx + 1), bz = (int) Math.round(z1 + 1);
		// Closer to the wall when somebody starts right next to them.
		for (boolean near = true; near && bx > -wall + 4; ) {
			near = false;
			for (int x = bx - 3; x <= bx + 3; x++) for (int z = bz; z < bz + steps * 2 + 1; z++) near |= s.toStart(x, z) < 3;
			if (near) bx--;
		}
		books(bx, bz, steps);
	}

	/** Whatever's up there is what you stand on. */
	private void top(double x0, double z0, double x1, double z1) {
		for (int x = (int) Math.ceil(x0); x <= x1; x++) for (int z = (int) Math.ceil(z0); z <= z1; z++) {
			int y = 24;
			while (y > 0 && s.empty(x, y - 1, z)) y--;
			if (s.solid(x, y - 1, z)) s.floor(x, z, y);
		}
	}

	private static final String[] COVERS = {"red_terracotta", "cyan_terracotta", "yellow_terracotta", "blue_terracotta", "green_terracotta", "orange_terracotta"};

	/** A pile that nobody straightened: each one lies a bit further back than the one below. */
	private void books(int x, int z, int count) {
		for (int i = 0; i < count; i++) for (int a = -3; a <= 3; a++) for (int c = 0; c < 2 + (count - i) * 2 - 1; c++) {
			if (c >= 7 + (count - i) * 2 - 8 + 7) continue;
			boolean cover = a == -3 || c == (count - i) * 2 || true;
			s.set(x + a, i, z + c, Math.abs(a) == 3 && c > 0 && c < (count - i) * 2 - 1 && i % 2 == 0 ? "calcite" : COVERS[i % COVERS.length]);
			if (cover) s.floor(x + a, z + c, i + 1);
		}
	}

	private void desk() {
		double x1 = wall - 1, wide = 27 * q, z0 = -wall + 1, deep = 14 * q, high = 12 * q, x0 = x1 - wide;
		int top = (int) Math.round(high);
		brick(x0 + wide / 2, top + 0.0, z0 + deep / 2, wide / 2, 1, deep / 2, "spruce_planks");
		for (double z : new double[] {z0 + 1.4, z0 + deep - 1.4}) brick(x0 + 1.4, top / 2.0 - 0.5, z, 1, top / 2.0, 1, "stripped_spruce_wood");
		// Three drawers on the right.
		double dx = x1 - 4.2 * q;
		brick(dx, top / 2.0, z0 + deep / 2 - 0.5, 4 * q, top / 2.0 - 0.5, deep / 2 - 1, "spruce_planks");
		for (int i = 0; i < 3; i++) {
			double y = 1.6 * q + i * 3.5 * q + 1;
			brick(dx, y, z0 + deep - 1.2, 3.2 * q, 1.4 * q, 0.7, "stripped_spruce_wood");
			s.set((int) Math.round(dx), (int) Math.round(y - 0.5), (int) Math.round(z0 + deep), "gold_block");
		}
		top(x0, z0, x1, z0 + deep);
		lamp(x1 - 6 * q, top + 1, z0 + 4 * q);
		globe(x0 + 6 * q, top + 1, z0 + 5 * q, 3.7 * q);
		// Pencils in a cup.
		double px = x0 + wide * 0.52, pz = z0 + 3.4 * q, f = Math.max(0.8, q);
		sculpt.make(Forms.hollow(Forms.drum(px, top + 0.5, pz, top + 5 * f, 2.1 * f, 2.3 * f), 0.9), px - 4, top + 1, pz - 4, px + 4, top + 6, pz + 4, (x, y, z, up, in) -> TEAL);
		String[] pencils = {"red_wool", "yellow_wool", "blue_wool"};
		for (int i = 0; i < 3; i++) {
			double a = i * 2.1 + 0.4;
			trees.wood(new double[][] {{px, top + 1, pz, 0.4}, {px + Math.cos(a) * 1.8 * f, top + (9 + i) * f, pz + Math.sin(a) * 1.8 * f, 0.4}}, pencils[i]);
		}
		// A sheet of paper.
		for (int x = (int) (x0 + wide * 0.42); x < x0 + wide * 0.62; x++) for (int z = (int) (z0 + deep * 0.52); z < z0 + deep - 1.6; z++) s.set(x, top, z, Math.floorMod(z, 3) == 0 && x > x0 + wide * 0.44 && x < x0 + wide * 0.58 ? "light_gray_wool" : "white_wool");
		// A ruler leads up to it.
		int run = (top + 1) * 2 - 1, at = (int) Math.round(z0 + deep + 1.2);
		ramp(x0 + 2 - run, 0, at - 3, x0, top + 1, at - 3, 1.6, YELLOW, null);
	}

	private void lamp(double x, int y, double z) {
		double f = Math.max(0.75, q);
		sculpt.make(Forms.drum(x, y - 0.5, z, y + 0.6, 2.8 * f, 2.6 * f), x - 4, y, z - 4, x + 4, y + 1, z + 4, (a, b, c, up, in) -> RED);
		double ex = x + 2 * f, ez = z, ey = y + 7 * f, hx = x - 4 * f, hy = y + 11.5 * f, hz = z + 2 * f;
		trees.wood(new double[][] {{x, y, z, 0.5}, {ex, ey, ez, 0.5}, {hx, hy, hz, 0.5}}, "iron_block");
		// The shade looks down at the paper.
		Forms.Form shade = Forms.lean(Forms.hollow(Forms.turned(hx, hz, hy - 3.6 * f, hy + 0.6, h -> 0.8 + (hy + 0.6 - h) * 0.72), 0.95), hx, hy, hz, Math.PI * 0.8, -0.35);
		sculpt.make(shade, hx - 6, hy - 5, hz - 6, hx + 6, hy + 2, hz + 6, (a, b, c, up, in) -> RED);
		s.set((int) Math.round(hx - 0.6), (int) Math.round(hy - 2.2 * f), (int) Math.round(hz + 0.4), "shroomlight");
	}

	private void globe(double x, int y, double z, double size) {
		double cy = y + size + 1.4;
		sculpt.make(Forms.drum(x, y - 0.5, z, y + 0.6, size * 0.62, size * 0.55), x - 5, y, z - 5, x + 5, y + 1, z + 5, (a, b, c, up, in) -> "spruce_planks");
		sculpt.make(Forms.ball(x, cy, z, size), x - size - 1, cy - size - 1, z - size - 1, x + size + 1, cy + size + 1, z + size + 1, (a, b, c, up, in) -> Math.abs(b - cy) > size * 0.84 ? "white_wool" : s.cloud(a, b, c, size * 0.8, 110) > 0.12 ? "green_wool" : "light_blue_wool", true, false);
		sculpt.make((a, b, c) -> Math.max(Math.abs(Forms.len(a - x, b - cy) - size - 0.9) - 0.5, Math.max(Math.abs(c - z) - 0.5, x + 0.2 - a)), x, cy - size - 2, z - 1, x + size + 2, cy + size + 2, z + 1, (a, b, c, up, in) -> "gold_block", true, false);
	}

	/** Books on four boards, and a few things in between. */
	private void shelf() {
		double x = wall - 1, half = 9 * q, z = -wall * 0.02, deep = 5 * q;
		int floors = 4;
		double step = 6 * Math.max(0.8, q);
		if (s.toStart((int) (x - deep), (int) z) < 3) return;
		for (int sgn : new int[] {-1, 1}) brick(x - deep / 2, step * floors / 2 + 0.5, z + sgn * half, deep / 2, step * floors / 2 + 0.5, 0.6, WHITE);
		for (int i = 0; i <= floors; i++) brick(x - deep / 2, i * step + 0.5, z, deep / 2, 0.5, half, WHITE);
		String[] spines = {"red_terracotta", "blue_terracotta", "yellow_terracotta", "cyan_terracotta", "white_terracotta", "orange_terracotta"};
		for (int i = 0; i < floors; i++) for (double at = -half + 1.2; at < half - 1; ) {
			int thick = 1 + s.random.nextInt(2);
			double tall = step * any(0.55, 0.8);
			if (s.random.nextInt(9) == 0) {
				at += 2;
				continue;
			}
			String cover = s.pick(spines);
			for (int c = 0; c < thick && at + c < half - 0.8; c++) for (int y = (int) (i * step + 1); y < i * step + tall; y++) for (int d = 1; d < deep - 0.6; d++) s.set((int) Math.round(x - d + 0.4), y, (int) Math.round(z + at + c), cover);
			at += thick;
		}
	}

	/** An old friend. */
	private void bear(double x, double z) {
		double f = q * 1.12, a = Math.PI + Math.PI / 4;
		Ships.Berth b = new Ships.Berth(x, -0.5, z, a, 0, 0);
		// u is where it looks, v is to its side.
		Forms.Form body = Forms.grown(1.2 * f, Forms.egg(0, 5.4 * f, 0, 4.4 * f, 5.6 * f, 4.7 * f), Forms.ball(0.5 * f, 13.2 * f, 0, 4.1 * f)), ears = Forms.all(Forms.ball(0, 16.4 * f, 3.2 * f, 1.7 * f), Forms.ball(0, 16.4 * f, -3.2 * f, 1.7 * f));
		Forms.Form arms = Forms.all(Forms.limb(0.6 * f, 9 * f, 4 * f, 1.7 * f, 3.6 * f, 4.6 * f, 5.8 * f, 1.75 * f), Forms.limb(0.6 * f, 9 * f, -4 * f, 1.7 * f, 3.6 * f, 4.6 * f, -5.8 * f, 1.75 * f));
		Forms.Form legs = Forms.all(Forms.limb(1.5 * f, 2.2 * f, 3 * f, 2.2 * f, 7 * f, 2 * f, 4.6 * f, 2.1 * f), Forms.limb(1.5 * f, 2.2 * f, -3 * f, 2.2 * f, 7 * f, 2 * f, -4.6 * f, 2.1 * f)), nose = Forms.egg(4 * f, 12.3 * f, 0, 2 * f, 1.6 * f, 1.9 * f);
		Forms.Form feet = Forms.all(Forms.ball(9 * f, 2.2 * f, 4.9 * f, 1.5 * f), Forms.ball(9 * f, 2.2 * f, -4.9 * f, 1.5 * f)), belly = Forms.egg(3.4 * f, 5.2 * f, 0, 1.9 * f, 3.8 * f, 3.1 * f), all = Forms.all(body, ears, arms, legs, nose, belly);
		sculpt.make((px, py, pz) -> {
			double[] p = b.in(px, py, pz);
			return all.at(p[0], p[1], p[2]);
		}, x - 11 * f, 0, z - 11 * f, x + 11 * f, 19 * f, z + 11 * f, (px, py, pz, up, in) -> {
			double[] p = b.in(px, py, pz);
			return nose.at(p[0], p[1], p[2]) < 0.6 || belly.at(p[0], p[1], p[2]) < 0.5 && p[0] > 3 * f || feet.at(p[0], p[1], p[2]) < 0.5 && p[0] > 8 * f ? "smooth_sandstone" : "brown_wool";
		}, true, false);
		for (int sgn : new int[] {-1, 1}) {
			double u = 7 * f;
			while (u > 0 && body.at(u, 14.2 * f, sgn * 1.7 * f) > 0.1) u -= 0.1;
			dot(b, u, 14.2 * f, sgn * 1.7 * f, "black_concrete");
		}
		dot(b, 5.8 * f, 13 * f, 0, "black_concrete");
		// A red ribbon around its neck.
		sculpt.make((px, py, pz) -> {
			double[] p = b.in(px, py, pz);
			double ring = Math.max(Math.abs(p[1] - 9.9 * f) - 0.75, Math.abs(Forms.len(p[0] - 0.2 * f, p[2]) - 3.6 * f) - 0.7), bow = Math.min(Forms.egg(4.4 * f, 9.6 * f, 1.7 * f, 0.9 * f, 1.3 * f, 1.6 * f).at(p[0], p[1], p[2]), Forms.egg(4.4 * f, 9.6 * f, -1.7 * f, 0.9 * f, 1.3 * f, 1.6 * f).at(p[0], p[1], p[2]));
			return Math.min(ring, bow);
		}, x - 7 * f, 7 * f, z - 7 * f, x + 7 * f, 12 * f, z + 7 * f, (px, py, pz, up, in) -> "red_wool", true, false);
	}

	private void dot(Ships.Berth b, double u, double h, double v, String block) {
		double[] p = b.out(u, h, v);
		s.set((int) Math.round(p[0]), (int) Math.round(p[1]), (int) Math.round(p[2]), block);
	}

	private void ball(double x, double z, double size) {
		String[] colors = {"red_wool", "white_wool", "yellow_wool", "white_wool", "blue_wool", "white_wool"};
		sculpt.make(Forms.ball(x, size - 0.5, z, size), x - size - 1, 0, z - size - 1, x + size + 1, size * 2 + 1, z + size + 1, (a, b, c, up, in) -> {
			// Tipped over a little, so you see where the colors meet.
			double u = a - x, h = b - size, v = c - z, h2 = h * 0.8 + u * 0.6, u2 = u * 0.8 - h * 0.6;
			return Math.abs(h2) > size * 0.93 ? "white_wool" : colors[(int) Math.floor((Math.atan2(v, u2) + Math.PI) / Math.TAU * 5.999)];
		}, true, false);
	}
}
