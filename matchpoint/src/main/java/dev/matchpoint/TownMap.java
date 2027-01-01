package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Small houses around a square, and a clock tower you see from every street. All of them have two floors and an attic,
 * and bridges over the streets join them in pairs, so the whole town can be crossed without touching the ground. It was
 * planned on paper first: see {@link Plan}.
 */
final class TownMap extends Plan {
	/** The five kinds of block there are here: the ground, walls, timber, roofs, and what the town is proud of. */
	private static final String COBBLE = "cobblestone", WHITE = "calcite", BEAM = "stripped_spruce_log", BRICK = "bricks", BLUE = "blue_wool";
	private static final String PAVED = "stone_bricks", PLANK = "spruce_planks", TILE = "brick_stairs", GLASS = "blue_stained_glass", LAMP = "lantern[hanging=true]";

	private final boolean tiny, small, large;
	private final double edge;

	TownMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		edge = edge(r);
	}

	private static double edge(int r) {
		return r < 32 ? r - 2 : r - 3.5;
	}

	// Where everything goes, for the quarter towards the north: x, z, and how far it goes that way.

	private static final int HOUSE = 0, CORNER = 1, STALL = 2, WALL = 3;

	private static List<int[]> plan(int r, int what) {
		boolean tiny = r < 22, small = r < 32, large = r >= 56;
		List<int[]> at = new ArrayList<>();
		switch (what) {
			case HOUSE -> {
				if (small && !tiny) at.add(new int[] {4, -17, 7, 7});
				else if (!tiny) at.add(large ? new int[] {6, -41, 12, 12} : new int[] {5, -31, 10, 10});
			}
			case CORNER -> {
				if (large) at.add(new int[] {31, -40, 10, 10});
			}
			case STALL -> {
				if (large) at.addAll(List.of(new int[] {-20, -18, 5, 2}, new int[] {-50, 22, 2, 5}));
				else if (!small) {
					at.add(new int[] {18, -20, 5, 2});
					if (r >= 46) at.add(new int[] {-41, 7, 2, 5});
				}
			}
			default -> {
				if (tiny) at.add(new int[] {8, 3, 2, 2});
				else if (small) at.add(new int[] {-17, 4, 2, 3});
				else if (large) at.addAll(List.of(new int[] {11, 3, 5, 2}, new int[] {-56, -7, 2, 5}, new int[] {-51, -24, 2, 5}));
				else {
					at.add(new int[] {9, 2, 5, 2});
					if (r >= 46) at.addAll(List.of(new int[] {-30, -30, 5, 2}, new int[] {-37, -21, 2, 5}));
				}
			}
		}
		return at;
	}

	/** Whether this is there on both sides of the street, as if it was seen in a mirror. */
	private static boolean twice(int r, int what, int[] at) {
		return r >= 32 && what == HOUSE;
	}

	private static int[] turned(Turn t, boolean flip, int[] at) {
		int a = flip ? -at[0] - at[2] + 1 : at[0], b = a + at[2] - 1, c = at[1], d = at[1] + at[3] - 1;
		int x0 = t.x(a, c), z0 = t.z(a, c), x1 = t.x(b, d), z1 = t.z(b, d);
		return new int[] {Math.min(x0, x1), Math.min(z0, z1), Math.abs(x1 - x0) + 1, Math.abs(z1 - z0) + 1};
	}

	static int[][] starts(int radius, int players) {
		List<int[]> taken = new ArrayList<>();
		for (int what = HOUSE; what <= WALL; what++) for (int[] at : plan(radius, what)) {
			boolean twice = twice(radius, what, at);
			quarters(t -> {
				taken.add(turned(t, false, at));
				if (twice) taken.add(turned(t, true, at));
			});
		}
		return around(edge(radius) - 3, players, taken);
	}

	private void piece(String name, Job job, int[] at) {
		piece(name, job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
	}

	/** Builds it in every quarter, and in the mirror where the plan says so. */
	private interface Made {
		void at(Turn t, boolean flip, int[] at);
	}

	private void all(int what, Made made) {
		for (int[] at : plan(r, what)) quarters(t -> {
			made.at(t, false, at);
			if (twice(r, what, at)) made.at(t, true, at);
		});
	}

	@Override
	void draw() {
		s.bottom = -6;
		ground();
		tower();
		all(HOUSE, (t, flip, at) -> house(t, flip, at, !small));
		all(CORNER, (t, flip, at) -> house(t, flip, at, false));
		if (!small) quarters(this::bridge);
		all(STALL, this::stall);
		all(WALL, this::wall);
		townWall();
		quarters(this::gate);
	}

	/** Something of the part towards the north, in the mirror or not, and turned. */
	private void put(Turn t, boolean flip, int x, int y, int z, String block) {
		if (block == null) {
			s.clear(t.x(flip ? -x : x, z), y, t.z(flip ? -x : x, z));
			return;
		}
		int at = block.indexOf("facing=");
		if (at >= 0) {
			String side = Sketch.value(block, "facing", "north");
			String now = t.side(flip ? side.equals("east") ? "west" : side.equals("west") ? "east" : side : side);
			block = block.replace("facing=" + side, "facing=" + now);
		}
		if ((t.quarters() & 1) == 1) block = block.contains("axis=x") ? block.replace("axis=x", "axis=z") : block.replace("axis=z", "axis=x");
		s.set(t.x(flip ? -x : x, z), y, t.z(flip ? -x : x, z), block);
	}

	// The ground

	private void ground() {
		double square = tiny ? 7 : small ? 8 : large ? 21 : 14;
		int street = small ? 1 : 2;
		s.disc(r + 13, (x, z, d) -> {
			boolean out = d > edge + 3, paved = Math.min(Math.abs(x), Math.abs(z)) <= street || d <= square;
			for (int y = -5; y < -1; y++) s.set(x, y, z, out && y > -4 ? "dirt" : "stone");
			s.set(x, -1, z, out ? "grass_block" : paved ? PAVED : COBBLE);
			s.floor(x, z, 0);
		});
	}

	// The middle

	/** An open hall with a clock over it, on a step of stone. */
	private void tower() {
		int half = small ? 2 : large ? 4 : 3, foot = half + 2, hall = small ? 4 : 5, clock = tiny ? 7 : small ? 8 : large ? 15 : 11, wide = half - 1, top = clock + wide * 2 + 1;
		piece("Clock tower", Job.LANDMARK, -foot, -foot, foot, foot);
		for (int x = -foot + 1; x < foot; x++) for (int z = -foot + 1; z < foot; z++) {
			s.set(x, 0, z, PAVED);
			s.floor(x, z, 1);
		}
		quarters(t -> {
			for (int x = -foot; x <= foot; x++) set(t, x, 0, -foot, "stone_brick_stairs", "south", "");
		});
		for (int y = 1; y <= top; y++) for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
			boolean u = Math.abs(x) == half, v = Math.abs(z) == half, ring = y == hall || y == clock - 1 || y == top;
			if (!u && !v) {
				if (y == hall) s.set(x, y, z, PLANK);
				continue;
			}
			if (u && v) s.set(x, y, z, BEAM);
			else if (ring) s.set(x, y, z, BEAM + "[axis=" + (v ? "x" : "z") + "]");
			else if (y > hall) s.set(x, y, z, WHITE);
		}
		// The four sides of the hall are open, with a brace in every corner.
		quarters(t -> {
			for (int side : new int[] {-1, 1}) set(t, side * wide, hall - 1, -half, "spruce_stairs", side < 0 ? "west" : "east", ",half=top");
			clock(t, half, clock, wide);
			if (large) for (int x : new int[] {-1, 1}) for (int y = hall + 2; y < hall + 4; y++) set(t, x, y, -half, GLASS);
			else if (!small) for (int y = hall + 2; y < hall + 4; y++) set(t, 0, y, -half, GLASS);
		});
		s.set(0, hall - 1, 0, LAMP);
		s.light(0, 3, 0, 13);
		// A pointed roof that reaches over the walls.
		for (int i = 0; i <= half + 1; i++) {
			int w = half + 1 - i, y = top + 1 + i;
			if (w == 0) s.set(0, y, 0, BRICK);
			else {
				quarters(t -> {
					for (int x = -w; x <= w; x++) set(t, x, y, -w, TILE, "south", "");
				});
				for (int x = -w + 1; x < w; x++) for (int z = -w + 1; z < w; z++) if (Math.max(Math.abs(x), Math.abs(z)) == w - 1) s.set(x, y, z, BRICK);
			}
		}
		quarters(t -> {
			for (int x = -half - 1; x <= half + 1; x++) if (Math.abs(x) <= half) set(t, x, top, -half - 1, "brick_slab[type=top]");
		});
		s.set(0, top + half + 3, 0, "gold_block");
		if (!small) s.set(0, top + half + 4, 0, "gold_block");
		s.heart = 1;
	}

	/** A white face, and it's always three o'clock. */
	private void clock(Turn t, int half, int y0, int wide) {
		int mid = y0 + wide;
		for (int x = -wide; x <= wide; x++) for (int y = y0; y <= y0 + wide * 2; y++) {
			int dx = x, dy = y - mid;
			boolean corner = wide > 1 && Math.abs(dx) + Math.abs(dy) > wide * 2 - wide / 3 - 1;
			// From outside, west is on the right.
			boolean hand = dx == 0 && dy >= 0 && dy < wide || dy == 0 && dx < 0 && dx > -wide;
			if (wide == 1) hand = dx == 0 && dy >= 0 || dy == 0 && dx < 0;
			set(t, x, y, -half, corner ? BEAM : hand ? BLUE : "smooth_quartz");
		}
	}

	// Houses

	/**
	 * Its gable looks at the square. One door is under it and one leads to the yard behind, a ladder goes up to the
	 * attic, and the bridge comes in on the second floor.
	 */
	private void house(Turn t, boolean flip, int[] at, boolean bridged) {
		int x0 = at[0], w = at[2], z0 = at[1] + at[3] - 1, last = w - 1;
		int[] ground = turned(t, flip, at);
		piece("House", Job.BUILDING, ground[0] - 1, ground[1] - 1, ground[0] + ground[2], ground[1] + ground[3]);
		int second = 4, attic = small ? 4 : 8, mid = last / 2;
		for (int u = 0; u < w; u++) for (int v = 0; v < w; v++) {
			boolean side = u == 0 || u == last, front = v == 0 || v == last, corner = side && front;
			int x = x0 + u, z = z0 - v, along = side ? v : u;
			put(t, flip, x, -1, z, PLANK);
			for (int y = 0; y <= attic; y++) {
				String block = null;
				if (y == second || y == attic) block = corner ? BEAM : side ? BEAM + "[axis=z]" : front ? BEAM + "[axis=x]" : PLANK;
				else if (corner) block = BEAM;
				else if (side || front) block = WHITE;
				if (block != null) put(t, flip, x, y, z, block);
			}
			s.floor(t.x(flip ? -x : x, z), t.z(flip ? -x : x, z), 0);
			if (corner || !side && !front) continue;
			// Windows, two on every wall, and three upstairs.
			boolean window = along == 2 || along == last - 2;
			if (window && !small) for (int y = 1; y < 3; y++) put(t, flip, x, y, z, GLASS);
			else if (window) put(t, flip, x, 2, z, GLASS);
			if (!small && (window || along == mid || along == last - mid)) for (int y = 6; y < 7; y++) put(t, flip, x, y, z, GLASS);
		}
		// The door to the square, and the one to the yard.
		int across = w % 2 == 0 ? 2 : 1;
		for (int k = -1; k <= across; k++) for (int y = 0; y < 4; y++) {
			boolean frame = k == -1 || k == across || y == 3;
			String block = frame ? y == 3 ? BEAM + "[axis=" : BEAM : null;
			put(t, flip, x0 + mid + k, y, z0, block == null ? null : y == 3 ? block + "x]" : block);
			put(t, flip, x0 + last, y, z0 - mid - k, block == null ? null : y == 3 ? block + "z]" : block);
		}
		// A blue cloth over each of them.
		for (int k = -1; k <= across; k++) {
			put(t, flip, x0 + mid + k, 3, z0 + 1, BLUE);
			put(t, flip, x0 + last + 1, 3, z0 - mid - k, BLUE);
		}
		if (bridged) for (int v = bridge() + 1; v <= bridge() + 2; v++) for (int y = 5; y < 8; y++) put(t, flip, x0, y, z0 - v, null);
		roof(t, flip, x0, z0, w, attic + 1);
		// Up to the attic, in the corner that's furthest from both doors.
		int lu = small ? 1 : last - 1, lv = last - 1;
		for (int y = 0; y <= attic; y++) put(t, flip, x0 + lu, y, z0 - lv, "ladder[facing=south]");
		for (int y = attic + 1; y < attic + 3; y++) put(t, flip, x0 + lu, y, z0 - lv, null);
		int cx = x0 + w / 2, cz = z0 - w / 2;
		// A long table downstairs and a rug upstairs, both out of the way of the doors.
		if (!small) for (int k = 0; k < 4; k++) {
			put(t, flip, x0 + 2, 0, z0 - w + 3 + k, "spruce_fence");
			put(t, flip, x0 + 2, 1, z0 - w + 3 + k, "blue_carpet");
			for (int i = 0; i < 4; i++) put(t, flip, x0 + w / 2 - 2 + k, 5, z0 - w / 2 + 2 - i, "blue_carpet");
		}
		put(t, flip, cx, second - 1, cz, LAMP);
		if (!small) put(t, flip, cx, attic - 1, cz, LAMP);
		for (int y : small ? new int[] {2, 6} : new int[] {2, 6, 10}) s.light(t.x(flip ? -cx + 1 : cx - 1, cz), y, t.z(flip ? -cx + 1 : cx - 1, cz), 11);
	}

	/** Steep, a block wider than the walls, with an open window in both gables. */
	private void roof(Turn t, boolean flip, int x0, int z0, int w, int y0) {
		int rows = (w + 2) / 2, last = w - 1;
		for (int i = 0; i < rows; i++) {
			int a = i - 1, b = w - i, y = y0 + i;
			for (int v = -1; v <= w; v++) {
				put(t, flip, x0 + a, y, z0 - v, TILE + "[facing=east]");
				put(t, flip, x0 + b, y, z0 - v, TILE + "[facing=west]");
				if (b - a == 2) put(t, flip, x0 + a + 1, y, z0 - v, BRICK);
				if (i > 0 && (v == -1 || v == w)) {
					// The edge of the roof is two thick, so it reads from below.
					put(t, flip, x0 + a, y - 1, z0 - v, TILE + "[facing=west,half=top]");
					put(t, flip, x0 + b, y - 1, z0 - v, TILE + "[facing=east,half=top]");
				}
			}
			for (int u = a + 1; u < b; u++) for (int v : new int[] {0, last}) {
				if (u < 0 || u > last) continue;
				boolean open = Math.abs(u - last / 2.0) < 1.2 && (i == 1 || i == 2 && w > 8);
				put(t, flip, x0 + u, y, z0 - v, open ? null : WHITE);
			}
		}
		if (w % 2 == 0) for (int v = -1; v <= w; v++) for (int u = 0; u < 2; u++) put(t, flip, x0 + w / 2 - 1 + u, y0 + rows - 1, z0 - v, BRICK);
		else for (int v = -1; v <= w; v++) put(t, flip, x0 + w / 2, y0 + rows, z0 - v, "brick_slab");
	}

	// Bridges

	/** How far behind the front of the houses the bridge begins. */
	private int bridge() {
		return large ? 4 : 3;
	}

	/** A covered way over the street, two wide inside, from one second floor to the other. */
	private void bridge(Turn t) {
		int[] at = plan(r, HOUSE).getFirst();
		int end = at[0] - 1, z1 = at[1] + at[3] - 1 - bridge(), z0 = z1 - 3;
		piece("Bridge", Job.WAY, 0, 0, -1, -1);
		for (int x = -end; x <= end; x++) for (int z = z0; z <= z1; z++) {
			boolean side = z == z0 || z == z1, post = Math.abs(x) == end || x == 0;
			put(t, false, x, 4, z, side ? BEAM + "[axis=x]" : PLANK);
			if (side) for (int y = 5; y < 8; y++) put(t, false, x, y, z, post ? BEAM : y == 6 ? GLASS : WHITE);
			put(t, false, x, 8, z, side ? TILE + "[facing=" + (z == z0 ? "south" : "north") + "]" : BRICK);
			if (!side) put(t, false, x, 9, z, "brick_slab");
		}
		for (int x = -end; x <= end; x++) {
			put(t, false, x, 8, z0 - 1, "brick_slab[type=top]");
			put(t, false, x, 8, z1 + 1, "brick_slab[type=top]");
		}
		// Braces under it, where it meets the houses.
		for (int z : new int[] {z0, z1}) for (int side : new int[] {-1, 1}) put(t, false, side * end, 3, z, "spruce_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=top]");
		s.light(t.x(0, z0 + 1), 6, t.z(0, z0 + 1), 11);
	}

	// Cover

	/** A counter with a striped cloth over it. */
	private void stall(Turn t, boolean flip, int[] at) {
		int[] on = turned(t, flip, at);
		piece("Market stall", Job.COVER, on[0] - 1, on[1] - 1, on[0] + on[2], on[1] + on[3]);
		boolean wide = on[2] > on[3];
		// The back of it is towards the edge.
		boolean low = wide ? on[1] + on[3] / 2.0 < 0 : on[0] + on[2] / 2.0 < 0;
		int long_ = wide ? on[2] : on[3];
		for (int k = 0; k < long_; k++) for (int b = 0; b < 2; b++) {
			int x = wide ? on[0] + k : on[0] + b, z = wide ? on[1] + b : on[1] + k;
			boolean back = low == (b == 0), end = k == 0 || k == long_ - 1;
			s.set(x, 0, z, end || back ? PLANK : "barrel[facing=" + (wide ? low ? "south" : "north" : low ? "east" : "west") + "]");
			for (int y = 1; y < 3; y++) if (end) s.set(x, y, z, "spruce_fence");
			if (back && !end) s.set(x, 1, z, PLANK);
			s.set(x, back ? 4 : 3, z, k % 2 == 0 ? BLUE : "white_wool");
			if (back) s.set(x, 3, z, "spruce_fence");
			if (back && !end) s.clear(x, 3, z);
		}
	}

	/** Two high, cobblestone with a flat top. */
	private void wall(Turn t, boolean flip, int[] at) {
		int[] on = turned(t, flip, at);
		piece("Low wall", Job.COVER, on);
		for (int x = 0; x < on[2]; x++) for (int z = 0; z < on[3]; z++) {
			s.set(on[0] + x, 0, on[1] + z, COBBLE);
			s.set(on[0] + x, 1, on[1] + z, PAVED);
		}
	}

	// The edge

	/** Where the town ends: a thick wall with a walk on it, flat towers, and teeth on both sides. */
	private void townWall() {
		piece("Town wall", Job.EDGE, 0, 0, -1, -1);
		int high = tiny ? 6 : small ? 8 : large ? 12 : 10, towers = 4 * (int) Math.round(Math.TAU * edge / 18 / 4);
		s.ring(edge - 1.5, edge + 4, (x, z, d) -> {
			double in = d - edge, beside = Sketch.beside(x, z, towers, Math.PI / towers);
			boolean tower = beside < 2.3;
			if (in <= 0 || in > 3.6) return;
			int top = tower ? high + 2 : high;
			for (int y = -1; y < top; y++) {
				// The foot of it sticks out, and so do the towers.
				if (!tower && y > 1 && in <= 0.95) continue;
				s.set(x, y, z, y < 2 ? COBBLE : PAVED);
			}
			s.floor(x, z, top);
			boolean rim = in <= (tower ? 0.95 : 1.9) || in > 2.6;
			if (rim && Math.floorMod(Math.abs(x) + Math.abs(z), 4) < 2) s.set(x, top, z, PAVED);
		});
	}

	/** A gate in the wall at the end of every street. */
	private void gate(Turn t) {
		int from = (int) Math.floor(edge) - 1, back = (int) Math.ceil(edge) + 4, half = small ? 2 : 3, high = tiny ? 6 : small ? 8 : large ? 12 : 10;
		piece("Gate", Job.WAY, turned(t, false, new int[] {-half, -back, half * 2 + 1, back - from + 1}));
		for (int z = from; z <= back; z++) for (int x = -half; x <= half; x++) {
			if (z < edge - 1) continue;
			boolean side = Math.abs(x) == half, front = z < edge;
			for (int y = 0; y < high + 2; y++) {
				if (side) set(t, x, y, -z, front ? BEAM : PAVED);
				else if (y >= 5) set(t, x, y, -z, y == 5 && front ? BEAM + "[axis=" + ((t.quarters() & 1) == 0 ? "x" : "z") + "]" : PAVED);
				else if (z == back) set(t, x, y, -z, PLANK);
				else s.clear(t.x(x, -z), y, t.z(x, -z));
			}
			if (Math.abs(x) % 2 == half % 2) set(t, x, high + 2, -z, PAVED);
			else s.clear(t.x(x, -z), high + 2, t.z(x, -z));
			set(t, x, -1, -z, PAVED);
			s.floor(t.x(x, -z), t.z(x, -z), side ? high + 2 : 0);
			if (!side && front && y(x, half)) set(t, x, 4, -z, "spruce_stairs", x < 0 ? "west" : "east", ",half=top");
		}
		// The town's colors hang on both sides.
		int f = (int) Math.ceil(edge - 1) - 1;
		for (int x : new int[] {-half - 1, half + 1}) for (int y = high - 5; y < high - 1; y++) if (y > 3) set(t, x, y, -f - 1, BLUE);
		s.light(t.x(0, -back + 2), 3, t.z(0, -back + 2), 9);
	}

	private static boolean y(int x, int half) {
		return Math.abs(x) == half - 1;
	}
}
