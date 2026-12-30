package dev.matchpoint;

/** A child's bedroom, seen by somebody as small as a mouse: a bear, a bed, a desk, and toys everywhere. */
final class RoomMap extends Craft {
	private static final String[] COLORS = {"red", "yellow", "lime", "light_blue", "orange", "magenta"};
	private final int wall;
	private final boolean small;
	private final double track;

	RoomMap(Sketch s) {
		super(s);
		wall = r + 3;
		small = r < 30;
		track = r * 0.53;
	}

	void draw() {
		views(2);
		floor();
		walls();
		bear();
		bed();
		desk();
		shelf();
		train();
		toys();
		s.glow(9, 8, 13);
	}

	/** Boards with a grain, and a round rug with a sun on it. */
	private void floor() {
		double rug = r * 0.47;
		for (int x = -wall - 1; x <= wall + 1; x++) for (int z = -wall - 1; z <= wall + 1; z++) {
			for (int y = -5; y < -1; y++) s.set(x, y, z, y == -5 ? "dark_oak_planks" : "spruce_planks");
			s.set(x, -1, z, board(x, z, rug));
			s.floor(x, z, 0);
		}
	}

	private String board(int x, int z, double rug) {
		double d = Math.hypot(x, z), a = angle(x, z);
		if (d < rug) {
			if (d > rug - 1.2) return "white_wool";
			if (d > rug - 2.6) return "red_wool";
			if (d > rug - 3.6) return "white_wool";
			double ray = Math.abs(Math.IEEEremainder(a, Math.TAU / 10)) / (Math.PI / 10);
			if (d > rug * 0.42) return ray < 0.8 - (d - rug * 0.42) / (rug * 0.62) ? "yellow_wool" : "light_blue_wool";
			return d > rug * 0.36 ? "orange_wool" : "yellow_wool";
		}
		int board = Math.floorDiv(x, 5), in = Math.floorMod(x, 5), end = Math.floorMod(z + board * 11, 23);
		return in == 0 || end == 0 ? "dark_oak_planks" : s.noise(x * 2.4, z * 0.35, 4, 261 + Math.floorMod(board, 5)) > 0.28 ? "spruce_planks" : Math.floorMod(board * 7, 3) == 0 ? "stripped_oak_wood[axis=z]" : "oak_planks";
	}

	/** White panels below, a painted sky above, a window with curtains, and a door nobody here can open. */
	private void walls() {
		int high = 27;
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			int kind = side;
			p.box(-wall, 0, -wall, wall, high, -wall, (x, y, z) -> {
				if (y < 2) return "smooth_quartz";
				if (y < 8) {
					int in = Math.floorMod(x, 8);
					return y == 7 ? "birch_planks" : in == 0 || y == 2 || y == 6 ? "white_concrete" : "calcite";
				}
				if (y == high) return "birch_planks";
				double cloud = s.noise(x + kind * 91, y * 2.2, 9, 262);
				if (cloud > 0.42 && y > 11) return "white_wool";
				boolean star = Math.floorMod(x * 7 + y * 13 + kind * 5, 61) == 0;
				return star ? "yellow_concrete" : y > 20 ? "blue_concrete" : y > 15 ? s.noise(x, y, 3, 263) > 0 ? "light_blue_concrete" : "blue_wool" : "light_blue_concrete";
			});
			// A board on the outside, so it's a house from there.
			p.box(-wall - 1, -1, -wall - 1, wall + 1, high, -wall - 1, (x, y, z) -> y % 4 == 0 ? "stripped_birch_wood" : "white_terracotta");
			if (kind == 0) {
				int w = small ? 9 : 13;
				p.box(-w, 9, -wall, w, 25, -wall, (x, y, z) -> Math.abs(x) >= w - 1 || y == 9 || y == 25 ? "white_concrete" : Math.abs(x) < 1 || y == 17 ? "smooth_quartz" : "light_blue_stained_glass");
				p.box(-w + 2, 10, -wall - 1, w - 2, 24, -wall - 1, (x, y, z) -> "white_stained_glass");
				p.box(-w - 1, 8, -wall + 1, w + 1, 8, -wall + 2, "smooth_quartz_slab[type=top]");
				p.box(-w - 5, 26, -wall + 1, w + 5, 26, -wall + 1, "stripped_dark_oak_log[axis=x]");
				for (int hand : new int[] {-1, 1}) for (int x = w - 1; x <= w + 4; x++) for (int y = 5; y < 26; y++) {
					// They're tied together at one height.
					if (Math.abs(y - 13) < 2 && x < w + 2) continue;
					p.set(hand * x, y, -wall + 1 + (x % 2 == 0 ? 1 : 0), Math.abs(y - 13) < 1 ? "gold_block" : x % 3 == 0 ? "red_terracotta" : "red_wool");
				}
			}
			if (kind == 2) {
				int w = small ? 7 : 9;
				p.box(-w, 0, -wall, w, 25, -wall, (x, y, z) -> {
					if (Math.abs(x) == w || y == 25) return "birch_planks";
					boolean panel = Math.abs(x) >= 2 && Math.abs(x) <= w - 3 && (y >= 4 && y <= 10 || y >= 14 && y <= 21);
					return panel ? "stripped_spruce_wood" : "spruce_planks";
				});
				p.box(w - 3, 12, -wall + 1, w - 2, 13, -wall + 2, "gold_block");
			}
			if (kind % 2 == 1) for (int x : new int[] {-wall / 2, wall / 2}) {
				// Pictures somebody drew.
				p.box(x - 4, 11, -wall + 1, x + 4, 19, -wall + 1, (a, y, z) -> {
					int u = a - x, v = y - 15;
					if (Math.abs(u) == 4 || Math.abs(v) == 4) return "stripped_oak_wood";
					if (x < 0) return v < -1 ? "lime_concrete" : Math.hypot(u - 2, v - 2) < 1.3 ? "yellow_concrete" : Math.abs(u + 1) < 2 && v < 2 ? v == 1 ? "red_concrete" : "orange_concrete" : "light_blue_concrete";
					double heart = Math.pow(u * 0.42, 2) + Math.pow(v * 0.42 - Math.sqrt(Math.abs(u * 0.42)) * 0.75, 2);
					return heart < 1 ? "red_concrete" : "white_concrete";
				});
			}
		}
	}

	private Inside egg(double x, double y, double z, double a, double b, double c) {
		return (px, py, pz) -> 1 - Math.pow((px - x) / a, 2) - Math.pow((py - y) / b, 2) - Math.pow((pz - z) / c, 2);
	}

	private void egg(double x, double y, double z, double a, double b, double c, Block paint) {
		shape(x - a - 1, y - b - 1, z - c - 1, x + a + 1, y + b + 1, z + c + 1, egg(x, y, z, a, b, c), paint);
	}

	private static Block plain(String block) {
		return (x, y, z) -> block;
	}

	/** It sits behind a cushion, and it has seen everything. */
	private void bear() {
		double k = small ? 0.78 : 1, bz = small ? -6 : -7.4;
		Block fur = (x, y, z) -> s.cloud(x, y, z, 2.6, 264) > 0.35 ? "brown_terracotta" : "brown_wool", cream = plain("white_terracotta");
		// Legs, body, arms.
		for (int side : new int[] {-1, 1}) {
			for (double t = 0; t <= 1; t += 0.1) egg(side * (2.9 + t * 1.3) * k, 1.9 * k, bz + (1 + t * 6.4) * k, 2.1 * k, 2.1 * k, 2 * k, fur);
			egg(side * 4.2 * k, 2.1 * k, bz + 8.8 * k, 1.7 * k, 1.8 * k, 0.8 * k, cream);
		}
		egg(0, 5.6 * k, bz, 4.7 * k, 5.4 * k, 4 * k, fur);
		egg(0, 5 * k, bz + 1.5 * k, 3.3 * k, 3.7 * k, 3.2 * k, cream);
		for (int side : new int[] {-1, 1}) for (double t = 0; t <= 1; t += 0.08) egg(side * (4.2 + Math.sin(t * Math.PI) * 1.5) * k, (8.6 - t * 5.2) * k, bz + t * 4.6 * k, 1.65 * k, 1.65 * k, 1.65 * k, t > 0.86 ? cream : fur);
		// The head.
		double hy = 13.6 * k;
		egg(0, hy, bz + 0.4, 4.4 * k, 3.9 * k, 3.7 * k, fur);
		for (int side : new int[] {-1, 1}) {
			egg(side * 3.5 * k, hy + 3.4 * k, bz + 0.2, 1.9 * k, 1.9 * k, 1.2 * k, fur);
			egg(side * 3.5 * k, hy + 3.4 * k, bz + 1.1, 1.1 * k, 1.1 * k, 0.8 * k, cream);
		}
		egg(0, hy - 1 * k, bz + 3.5 * k, 2.2 * k, 1.6 * k, 1.7 * k, cream);
		int front = 0;
		while (!s.empty(0, (int) Math.round(hy - 0.4 * k), (int) bz + front) && front < 9) front++;
		int nz = (int) bz + front - 1, ny = (int) Math.round(hy - 0.4 * k);
		for (int x = -1; x <= 1; x++) s.set(x, ny, nz + (x == 0 ? 1 : 0), "black_concrete");
		s.set(0, ny - 1, nz, "black_concrete");
		for (int side : new int[] {-1, 1}) {
			int ex = (int) Math.round(side * 1.9 * k), ey = (int) Math.round(hy + 0.9 * k), ez = (int) bz + 8;
			while (s.empty(ex, ey, ez) && ez > bz - 2) ez--;
			s.set(ex, ey, ez, "black_concrete");
			if (!small) s.set(ex, ey + 1, ez, "black_concrete");
		}
		// A bow around its neck, and a patch where it was mended.
		int by = (int) Math.round(9.9 * k), z = (int) bz + 8;
		while (s.empty(0, by, z) && z > bz) z--;
		for (int x = -3; x <= 3; x++) for (int y = -1; y <= 1; y++) if (Math.abs(y) < Math.abs(x) || y == 0) s.set(x, by + y, z + 1, x == 0 ? "gold_block" : "red_wool");
		s.set(0, by, z + 1, "gold_block");
		// The cushion in front of it, where everyone wants to sit.
		double w = small ? 3.6 : 4.6;
		s.disc(w + 0.5, (x, c, d) -> {
			int top = d > w - 0.4 ? 0 : 1;
			for (int y = 0; y <= top; y++) if (s.empty(x, y, c) || d < 2) s.set(x, y, c, d < 1.2 && y == top ? "gold_block" : (Math.floorMod((int) Math.floor(angle(x, c) / Math.TAU * 12 + 24), 2) == 0 ? "magenta" : "purple") + "_wool");
			for (int y = top + 1; y < top + 4; y++) if (d < 3) s.clear(x, y, c);
			s.floor(x, c, top + 1);
		});
		for (int k4 = 0; k4 < 4; k4++) {
			int[] p = s.polar(Math.PI / 4 + Math.PI / 2 * k4, w + 1);
			if (s.empty(p[0], 0, p[1])) s.set(p[0], 0, p[1], "yellow_wool");
		}
		s.heart = 2;
		s.take(0, 0, w + 1);
		s.take(0, bz, 7 * k);
	}

	/** Where along a wall something this wide is the least in anyone's way. */
	private int along(int half, int deep, Place p, int from, int to) {
		int best = from;
		double most = -1;
		for (int x = from; x <= to; x++) {
			double near = 99;
			for (int a = -half; a <= half; a += 2) for (int z = -wall; z < -wall + deep; z += 2) near = Math.min(near, s.toStart(p.atX(x + a, z), p.atZ(x + a, z)));
			if (near > most + 0.2) {
				most = near;
				best = x;
			}
		}
		return best;
	}

	/** Under the window. The blanket hangs down to the floor on one side: that's the way up. */
	private void bed() {
		Place wallSide = new Place(0, 0, 0, 0);
		int half = small ? 5 : 7, length = small ? 15 : 21, top = small ? 6 : 7;
		int at = along(half + 2, length, wallSide, -r / 3, r / 3);
		Place p = new Place(at, 0, -wall + 1, 0);
		for (int a : new int[] {-half, half - 1}) for (int c : new int[] {0, length - 2}) p.box(a, 0, c, a + 1, top - 2, c + 1, "stripped_spruce_wood");
		p.box(-half, top - 1, 0, half, top - 1, length, (x, y, z) -> Math.abs(x) == half || z == length ? "stripped_spruce_wood" : "spruce_planks");
		p.box(-half, top, 0, half, top + 1, length - 1, (x, y, z) -> "white_wool");
		String[][] quilt = {{"red", "white", "light_blue"}, {"yellow", "lime", "orange"}, {"light_blue", "magenta", "white"}, {"white", "yellow", "red"}};
		int fold = small ? 6 : 8;
		p.box(-half - 1, 2, fold, half + 1, top + 2, length, (x, y, z) -> {
			boolean out = Math.abs(x) == half + 1 || z == length;
			if (!out && y != top + 2 || out && y == top + 2 && Math.abs(x) == half + 1) return null;
			if (out && y < 3 + s.noise(x * 3 + z, z, 3, 265) * 1.5) return null;
			int px = Math.floorMod(Math.floorDiv(x + half + 1 + (out ? top - y : 0), 4), 3), pz = Math.floorMod(Math.floorDiv(z, 4), 4);
			boolean seam = Math.floorMod(x + half + 1, 4) == 0 || Math.floorMod(z, 4) == 0;
			return z == fold ? "white_wool" : seam && !out ? "white_wool" : quilt[pz][px] + "_wool";
		});
		egg(p.atX(0, 4), top + 2.4, p.atZ(0, 4), half - 1.4, 1.5, 2.6, (x, y, z) -> s.cloud(x, y, z, 3, 266) > 0.4 ? "light_gray_wool" : "white_wool");
		// The headboard, and a low one at the feet.
		for (int x = -half; x <= half; x++) {
			int up = (int) Math.round(top + 6 + 3 * Math.cos(x * Math.PI / 2 / half));
			p.box(x, top, 0, x, up, 0, (a, y, z) -> y == up || Math.abs(a) == half ? "stripped_dark_oak_wood" : Math.hypot(a, y - top - 5) < 1.8 ? "red_wool" : "spruce_planks");
		}
		// The blanket slid down over a corner: steps of cloth.
		int side = p.atX(0, 0) > 0 ? -1 : 1;
		for (int i = 0; i < top + 2; i++) for (int w = 0; w < 4; w++) {
			int x = side * (half + 1 + i), y = top + 1 - i, z = fold + 2 + w;
			for (int b = Math.max(0, y - 1); b <= y; b++) p.set(x, b, z, quilt[i / 3 % 4][w / 2] + "_wool");
			for (int b = y + 1; b < y + 4; b++) p.clear(x, b, z);
			p.floor(x, z, x, z, y + 1);
		}
		s.lane(p.atX(side * half, fold + 3), p.atZ(side * half, fold + 3), p.atX(side * (half + top + 3), fold + 3), p.atZ(0, fold + 3), 2.4);
		p.floor(-half, 0, half, length, top + 3);
		// Two eyes under there. They mean no harm.
		p.set(-1, 2, 1, "ochre_froglight");
		p.set(1, 2, 1, "ochre_froglight");
		p.box(-3, 0, 0, 3, 4, 0, (x, y, z) -> y == 2 && Math.abs(x) == 1 ? null : Math.hypot(x, y - 1) < 3.4 ? "black_wool" : null);
		// A slipper.
		int sx = p.atX(-side * (half - 3), 0), sz = p.atZ(0, length + 3);
		if (s.toStart(sx, sz) > 6) {
			egg(sx, 0.4, sz, 1.8, 1.5, 3.4, (x, y, z) -> y < 0 ? null : z > sz ? "pink_wool" : y > 0 ? null : "pink_terracotta");
			s.take(sx, sz, 4);
		}
		s.take(p.atX(0, 0), p.atZ(0, 4), half);
		s.take(p.atX(0, 0), p.atZ(0, length - 4), half);
	}

	/** A desk with a lamp, a mug, books and a letter. A ruler leans on it. */
	private void desk() {
		Place wallSide = new Place(0, 0, 0, 1);
		int half = small ? 6 : 9, depth = small ? 7 : 9, top = small ? 8 : 10, at = along(half + 2, depth, wallSide, -r / 3, r / 3);
		Place p = new Place(wallSide.atX(at, -wall + 1), 0, wallSide.atZ(at, -wall + 1), 1);
		for (int a : new int[] {-half, half - 1}) for (int c : new int[] {0, depth - 2}) p.box(a, 0, c, a + 1, top - 2, c + 1, "stripped_birch_wood");
		p.box(-half, top - 1, 0, half, top - 1, depth, (x, y, z) -> Math.abs(x) == half || z == depth ? "stripped_birch_wood" : "birch_planks");
		p.box(-half + 2, top - 4, 1, half - 2, top - 2, depth - 1, (x, y, z) -> z == depth - 1 ? Math.floorMod(x, half) == 0 ? "stripped_birch_wood" : y == top - 3 && Math.abs(Math.abs(x) - half / 2) == 0 ? "gold_block" : "birch_planks" : null);
		p.floor(-half, 0, half, depth, top);
		// The lamp.
		int lx = -half + 3;
		egg(p.atX(lx, 3), top, p.atZ(lx, 3), 2, 1, 2, (x, y, z) -> y < top ? null : "red_concrete");
		for (int i = 0; i < 6; i++) p.set(lx + (i > 3 ? i - 3 : 0), top + 1 + Math.min(i, 5), 3, "light_gray_concrete");
		int hx = lx + 4;
		for (int row = 0; row < 3; row++) {
			int fr = row;
			double w = 1.1 + row;
			s.around(p.atX(hx, 3), p.atZ(hx, 3), row == 0 ? -1 : w - 1.1, w, (x, z, d) -> s.set(x, top + 7 - fr, z, "red_concrete"));
		}
		p.set(hx, top + 6, 3, "shroomlight");
		p.set(hx, top + 5, 3, "shroomlight");
		// A mug with pencils in it.
		int mx = half - 3;
		tube(p.atX(mx, 3), p.atZ(mx, 3), 1.9, 1, top, top + 3, plain("light_blue_concrete"));
		for (int i = 0; i < 3; i++) {
			int px = mx + (i == 0 ? 0 : i == 1 ? 1 : -1), pz = 3 + (i == 0 ? 1 : 0);
			String color = COLORS[(i * 2) % 6];
			for (int y = 0; y < 7 + i; y++) p.set(px, top + y, pz, y < 6 + i ? color + "_concrete" : "stripped_birch_wood");
			p.set(px, top + 7 + i, pz, "black_concrete");
		}
		// Books, and a letter to somebody.
		p.box(1, top, 5, 4, top, 7, (x, y, z) -> x == 1 ? "green_concrete" : z == 7 || x == 4 ? "white_concrete" : "green_concrete");
		p.box(1, top + 1, 5, 3, top + 1, 7, (x, y, z) -> x == 1 ? "blue_concrete" : "blue_concrete");
		for (int x = -half + 2; x <= -1; x++) for (int z = 5; z < depth; z++) p.set(x, top, z, (z & 1) == 0 && x < -2 && x > -half + 2 ? "light_gray_carpet" : "white_carpet");
		// The ruler: up to the top, a step at a time.
		int side = s.toStart(p.atX(half + 3, 3), p.atZ(half + 3, 3)) > s.toStart(p.atX(-half - 3, 3), p.atZ(-half - 3, 3)) ? 1 : -1;
		for (int i = 0; i < top + 1; i++) for (int w = 0; w < 3; w++) {
			int x = side * (half + 1 + i), y = top - 1 - i, z = 3 + w;
			if (y < 0) break;
			p.set(x, y, z, w == 0 && i % 2 == 0 ? "black_concrete" : "yellow_concrete");
			for (int b = y + 1; b < y + 4; b++) p.clear(x, b, z);
			p.floor(x, z, x, z, y + 1);
		}
		s.lane(p.atX(side * half, 4), p.atZ(side * half, 4), p.atX(side * (half + top + 2), 4), p.atZ(side * (half + top + 2), 4), 2.4);
		s.take(p.atX(-half / 2, 4), p.atZ(-half / 2, 4), half * 0.7);
		s.take(p.atX(half / 2, 4), p.atZ(half / 2, 4), half * 0.7);
	}

	/** Shelves with giant books, a globe and a plant. A ribbon hangs down for whoever climbs. */
	private void shelf() {
		Place wallSide = new Place(0, 0, 0, 3);
		int half = small ? 8 : 12, at = along(half + 1, 8, wallSide, -r / 3, r / 3), rows = 3, each = small ? 6 : 7;
		boolean clash = false;
		for (int a = -half; a <= half; a++) for (int c = 0; c < 7; c++) clash |= s.toStart(wallSide.atX(at + a, -wall + 1 + c), wallSide.atZ(at + a, -wall + 1 + c)) < 3;
		Place p = new Place(wallSide.atX(at, -wall + 1), 0, wallSide.atZ(at, -wall + 1), 3);
		int first = clash ? 1 : 0;
		for (int row = first; row <= rows; row++) {
			int y = row * each;
			p.box(-half, y, 0, half, y, 6, (x, b, z) -> z == 6 ? "stripped_dark_oak_wood" : "dark_oak_planks");
			p.floor(-half, 0, half, 6, y + 1);
		}
		for (int x : new int[] {-half, half}) p.box(x, clash ? each - 2 : 0, 0, x, rows * each, 6, "stripped_dark_oak_wood");
		p.box(-half, first * each, 0, half, rows * each, 0, (x, y, z) -> p.empty(x, y, z) ? "spruce_planks" : null);
		String[] covers = {"red_concrete", "blue_concrete", "green_concrete", "purple_concrete", "orange_concrete", "cyan_concrete", "brown_concrete", "yellow_concrete", "white_concrete"};
		for (int row = first; row < rows; row++) {
			int x = -half + 1, y = row * each + 1;
			while (x < half - 1) {
				if (chance(0.16)) {
					x += 2;
					continue;
				}
				int thick = 1 + s.random.nextInt(2), tall = each - 3 + s.random.nextInt(2);
				String cover = s.pick(covers), band = s.pick("gold_block", "white_concrete", "yellow_concrete");
				if (x + thick > half) break;
				for (int k = 0; k < thick; k++) for (int b = 0; b < tall; b++) for (int z = 1; z <= 3; z++) p.set(x + k, y + b, z, z == 3 && (b == 1 || b == tall - 2) ? band : cover);
				x += thick;
			}
		}
		// On top: the world, and something green.
		int y = rows * each + 1;
		egg(p.atX(-half / 2, 3), y + 3.4, p.atZ(-half / 2, 3), 2.7, 2.7, 2.7, (a, b, c) -> s.cloud(a, b, c, 2.4, 267) > 0.05 ? "lime_concrete" : "blue_concrete");
		p.set(-half / 2, y, 3, "gold_block");
		tube(p.atX(half / 2, 3), p.atZ(half / 2, 3), 1.8, 2, y, y + 2, plain("orange_terracotta"));
		clump(p.atX(half / 2, 3), y + 4.5, p.atZ(half / 2, 3), 2.6, 2.2, "azalea", "oak", "flowering_azalea");
		// The ribbon.
		for (int side : new int[] {-1, 1}) for (int b = 0; b <= rows * each; b++) {
			p.set(side * (half - 2), b, 7, "ladder[facing=south]");
			if (p.empty(side * (half - 2), b, 6)) p.set(side * (half - 2), b, 6, "red_concrete");
		}
		s.take(p.atX(-half / 2, 3), p.atZ(-half / 2, 3), half * 0.6);
		s.take(p.atX(half / 2, 3), p.atZ(half / 2, 3), half * 0.6);
	}

	/** Tracks once around the rug, a bridge, and an engine with two cars that ran out of steam. */
	private void train() {
		s.ring(track - 1.9, track + 1.9, (x, z, d) -> {
			if (!s.empty(x, 0, z) || !s.solid(x, -1, z)) return;
			boolean rail = Math.abs(Math.abs(d - track) - 1.1) < 0.5;
			if (rail) s.set(x, 0, z, "smooth_stone_slab");
			else if (beside(x, z, (int) (track * 1.9), 0) < 0.8) s.set(x, -1, z, "stripped_spruce_wood");
		});
		// Where the track runs straight along one side of the room, between two starts.
		int turn = 0;
		double best = -1;
		for (int k = 0; k < 4; k++) for (int off : new int[] {-5, 5}) {
			Place p = new Place(0, 0, 0, k);
			double near = Math.min(s.toStart(p.atX(off, (int) track), p.atZ(off, (int) track)), s.toLane(p.atX(off, (int) track), p.atZ(off, (int) track)) + 2);
			if (near > best) {
				best = near;
				turn = k * 2 + (off > 0 ? 1 : 0);
			}
		}
		Place p = new Place(0, 0, 0, turn / 2);
		int dir = turn % 2 == 0 ? -1 : 1;
		car(p, dir * 5, 0);
		if (!small) {
			car(p, dir * 11, 1);
			car(p, dir * 16, 2);
		}
	}

	private void car(Place p, int x, int kind) {
		int z = (int) Math.round(Math.sqrt(Math.max(0, track * track - x * x)));
		if (s.toStart(p.atX(x, z), p.atZ(x, z)) < 5) return;
		for (int a = -2; a <= 2; a++) for (int c = -1; c <= 1; c++) {
			p.set(x + a, 1, z + c, kind == 0 ? "black_concrete" : "brown_concrete");
			for (int b = 2; b < 6; b++) p.clear(x + a, b, z + c);
		}
		for (int a : new int[] {-2, 0, 2}) for (int c : new int[] {-2, 2}) p.set(x + a, 1, z + c, a == 0 && kind > 0 ? "" : "red_concrete");
		for (int c : new int[] {-2, 2}) if ("".equals(p.get(x, 1, z + c))) p.clear(x, 1, z + c);
		if (kind == 0) {
			p.box(x - 2, 2, z - 1, x + 2, 3, z + 1, (a, b, c) -> a > x ? "red_concrete" : "blue_concrete");
			p.box(x - 2, 4, z - 1, x - 1, 5, z + 1, (a, b, c) -> b == 5 ? "blue_concrete" : c == z ? "yellow_stained_glass" : "blue_concrete");
			p.set(x + 2, 4, z, "black_concrete");
			p.set(x + 2, 5, z, "black_concrete");
			p.set(x + 2, 6, z, "campfire");
			p.set(x + 1, 4, z, "gold_block");
			p.set(x + 3, 2, z, "ochre_froglight");
		} else {
			p.box(x - 2, 2, z - 1, x + 2, 3, z + 1, (a, b, c) -> Math.abs(a - x) == 2 || Math.abs(c - z) == 1 ? kind == 1 ? "yellow_concrete" : "lime_concrete" : null);
			for (int a = -1; a <= 1; a++) p.set(x + a, 2, z, kind == 1 ? "gold_block" : s.pick("red_concrete", "orange_concrete", "white_concrete"));
		}
		s.take(p.atX(x, z), p.atZ(x, z), 3.4);
	}

	/** Everything else that should have been put away. */
	private void toys() {
		int n = small ? 7 : r < 50 ? 16 : 38, made = 0;
		for (int i = 0; i < 5000 && made < n; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(small ? 8 : 11, r - 3));
			int kind = made % 9;
			double size = kind == 0 ? 4.4 : kind == 1 ? 3.7 : kind < 5 ? 3.2 : 2.6;
			if (!s.free(at[0], at[1], size) || s.floor(at[0], at[1]) != 0 || !s.empty(at[0], 0, at[1])) continue;
			String one = COLORS[made % 6], two = COLORS[(made + 2) % 6];
			int x = at[0], z = at[1];
			switch (kind) {
				case 0 -> {
					// A castle of blocks, with an arch to run through.
					cube(x - 4, 0, z - 1, 3, one, 0);
					cube(x + 2, 0, z - 1, 3, two, 1);
					s.box(x - 4, 3, z - 1, x + 4, 4, z + 1, (a, b, c) -> b == 4 && Math.abs(a - x) < 2 ? COLORS[4] + "_concrete" : b == 3 ? COLORS[4] + "_concrete" : null);
					cube(x - 1, 5, z - 1, 3, COLORS[(made + 4) % 6], 2);
					for (int row = 0; row < 2; row++) for (int a = -1 + row; a <= 1 - row; a++) for (int c = -1; c <= 1; c++) s.set(x + a, 8 + row, z + c, stripes(row, "red", "red") + "_concrete");
					for (int k = 0; k < 3; k++) s.set(x - 5, k == 0 ? 0 : k, z - 1 + k, "white_concrete");
				}
				case 1 -> {
					cube(x - 3, 0, z - 2, 5, one, s.random.nextInt(8));
					if (chance(0.5)) cube(x - 2, 5, z - 2, 3, two, 1);
					// Steps, or nobody gets up there.
					cube(x + 2, 0, z, 2, COLORS[(made + 3) % 6], 3);
					cube(x + 2, 0, z - 2, 3, COLORS[(made + 1) % 6], 3);
					s.set(x + 2, 3, z - 2, "white_concrete");
				}
				case 2 -> {
					// Rings on a stick, the biggest at the bottom.
					String[] rings = {"red", "orange", "yellow", "lime", "light_blue"};
					for (int k = 0; k < 5; k++) {
						int fk = k;
						s.around(x, z, -1, 3.1 - k * 0.45, (a, c, d) -> s.set(a, fk, c, rings[fk] + "_concrete"));
					}
					s.column(x, 5, 6, z, "stripped_birch_wood");
					s.set(x, 7, z, "red_concrete");
				}
				case 3 -> duck(x, z);
				case 4 -> robot(x, z, one);
				case 5 -> {
					// A ball with stripes.
					egg(x, 2.4, z, 2.8, 2.8, 2.8, (a, b, c) -> {
						double turn = Math.atan2(c - z, a - x) + (b - 2.4) * 0.25;
						return new String[] {one, "white", two}[Math.floorMod((int) Math.floor(turn / Math.TAU * 6 + 12), 3)] + "_concrete";
					});
				}
				case 6 -> {
					// Bricks with studs. Never step on them.
					for (int k = 0; k < 3; k++) {
						int fy = k * 2, sx = x - 2 + k, w = k == 2 ? 2 : 4;
						String color = COLORS[(made + k) % 6];
						s.box(sx, fy, z - 1, sx + w - 1, fy + 1, z, (a, b, c) -> color + "_concrete");
						for (int a = sx; a < sx + w; a++) for (int c = z - 1; c <= z; c++) if (s.empty(a, fy + 2, c)) s.set(a, fy + 2, c, color + "_carpet");
					}
				}
				case 7 -> {
					// Crayons, some of them broken.
					for (int k = 0; k < 3; k++) {
						String color = COLORS[(made + k) % 6];
						boolean alongX = k % 2 == 0;
						for (int a = -3; a <= 3; a++) {
							int px = x + (alongX ? a : k - 1), pz = z + (alongX ? k - 1 : a);
							s.set(px, k == 1 ? 1 : 0, pz, Math.abs(a) == 2 ? "black_concrete" : a == 3 ? color + "_terracotta" : color + "_concrete");
						}
					}
				}
				default -> car(x, z, one);
			}
			s.take(x, z, size);
			made++;
		}
		// Dominoes in a row, ready to fall.
		for (int i = 0; i < 200; i++) {
			double a0 = s.random.nextDouble() * Math.TAU, d = r * between(0.7, 0.86);
			boolean room = true;
			for (int k = 0; k < 7; k++) {
				int[] p = s.polar(a0 + k * 2.4 / d, d);
				room &= s.free(p[0], p[1], 0.8) && s.empty(p[0], 0, p[1]);
			}
			if (!room) continue;
			for (int k = 0; k < 7; k++) {
				int[] p = s.polar(a0 + k * 2.4 / d, d);
				for (int y = 0; y < 3; y++) s.set(p[0], y, p[1], y == 1 ? "black_concrete" : "white_concrete");
				s.take(p[0], p[1], 0.6);
			}
			break;
		}
		// Marbles, buttons and crumbs.
		s.spread(60, 0.8, 8, r - 1, (x, y, z) -> {
			if (y != 0) return;
			if (chance(0.5)) s.set(x, 0, z, s.pick("light_blue_stained_glass", "lime_stained_glass", "magenta_stained_glass", "sea_lantern"));
			else s.set(x, 0, z, s.pick("red_carpet", "yellow_carpet", "white_carpet", "lime_carpet"));
		});
		// A paper plane somebody just threw.
		int[] p = s.polar(Math.PI / 4, r * 0.4);
		for (int c = -4; c <= 4; c++) for (int a = -4; a <= 4; a++) if (Math.abs(a) <= (c + 4) / 2) s.set(p[0] + a, 18 + (Math.abs(a) > 1 ? 1 : 0) - (a == 0 ? 1 : 0), p[1] - c, "white_concrete");
	}

	private static String stripes(int row, String one, String two) {
		return row % 2 == 0 ? one : two;
	}

	/** A wooden block with a picture on every side. */
	private void cube(int x, int y, int z, int size, String color, int sign) {
		// Letters, three by three: A, C, H, T, L, X, O and U.
		String[] letters = {"010111101", "111100111", "101111101", "111010010", "100100111", "101010101", "111101111", "101101111"};
		int on = size - 1;
		s.box(x, y, z, x + on, y + on, z + on, (a, b, c) -> {
			int u = a - x, v = b - y, w = c - z;
			if ((u == 0 || u == on ? 1 : 0) + (v == 0 || v == on ? 1 : 0) + (w == 0 || w == on ? 1 : 0) != 1 || size < 3) return color + "_concrete";
			if (size != 5 || v == 0 || v == on) return "birch_planks";
			int row = 3 - v, column = w == 0 ? 3 - u : w == on ? u - 1 : u == 0 ? w - 1 : 3 - w;
			return letters[sign % letters.length].charAt(row * 3 + column) == '1' ? color + "_concrete" : "birch_planks";
		});
		for (int a = x; a < x + size; a++) for (int c = z; c < z + size; c++) s.floor(a, c, y + size);
	}

	/** For the bath, but it gets around. */
	private void duck(int x, int z) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		egg(x, 1.8, z, 2.6, 2, 2.6, (a, b, c) -> b < 0 ? null : "yellow_concrete");
		egg(p.atX(0, 1), 5, p.atZ(0, 1), 1.9, 1.9, 1.9, (a, b, c) -> "yellow_concrete");
		p.set(0, 5, 3, "orange_concrete");
		p.set(-1, 5, 3, "orange_concrete");
		p.set(1, 5, 3, "orange_concrete");
		p.set(0, 5, 4, "orange_concrete");
		for (int side : new int[] {-1, 1}) {
			p.set(side, 6, 2, "black_concrete");
			p.set(side * 3, 3, -1, "yellow_wool");
			p.set(side * 3, 3, 0, "yellow_wool");
		}
		p.set(0, 3, -3, "yellow_wool");
		p.set(0, 4, -3, "yellow_wool");
	}

	/** Its key is still in its back. */
	private void robot(int x, int z, String color) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		for (int side : new int[] {-1, 1}) {
			p.box(side, 0, 0, side, 1, 0, "light_gray_concrete");
			p.set(side, 0, 1, "gray_concrete");
			p.box(side * 3, 2, 0, side * 3, 4, 0, "light_gray_concrete");
			p.set(side * 3, 4, 0, "gray_concrete");
			p.set(side * 3, 2, 1, "gray_concrete");
		}
		p.box(-2, 2, -1, 2, 5, 1, (a, b, c) -> c == 1 && Math.abs(a) < 2 && b > 2 && b < 5 ? b == 4 ? a == 0 ? "ochre_froglight" : "red_concrete" : a == 0 ? "lime_concrete" : "white_concrete" : color + "_concrete");
		p.set(0, 6, 0, "light_gray_concrete");
		p.box(-2, 7, -1, 2, 9, 1, (a, b, c) -> c == 1 && b == 8 && Math.abs(a) == 1 ? "sea_lantern" : c == 1 && b == 7 && Math.abs(a) < 2 ? "black_concrete" : "light_gray_concrete");
		p.set(0, 10, 0, "lightning_rod[facing=up]");
		p.set(0, 4, -2, "gold_block");
		p.set(-1, 4, -3, "gold_block");
		p.set(0, 4, -3, "gold_block");
		p.set(1, 4, -3, "gold_block");
	}

	/** Fast, even when it stands still. */
	private void car(int x, int z, String color) {
		Place p = new Place(x, 0, z, s.random.nextInt(4));
		for (int side : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) {
			p.set(side, 0, c, "black_concrete");
			p.set(side, 1, c, "gray_concrete");
		}
		p.box(-1, 1, -3, 1, 1, 3, (a, b, c) -> c == 3 && a != 0 ? "ochre_froglight" : c == -3 ? "red_concrete" : color + "_concrete");
		p.box(-1, 0, -3, 1, 0, 3, "gray_concrete");
		p.box(-1, 2, -2, 1, 2, 1, (a, b, c) -> c == 1 || c == -2 ? "light_blue_stained_glass" : Math.abs(a) == 1 ? "light_blue_stained_glass" : color + "_concrete");
		p.box(-1, 3, -1, 1, 3, 0, (a, b, c) -> a == 0 ? "white_concrete" : color + "_concrete");
	}
}
