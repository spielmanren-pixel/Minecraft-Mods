package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * One big house is the middle, and the fight is in it: a hall, four wings with two floors and an attic, and a cellar.
 * Doors lead in from all four sides, and a tunnel from the crypt in every corner of the garden. It was planned on paper
 * first: see {@link Plan}.
 */
final class ManorMap extends Plan {
	/** The five kinds of block there are here: the ground, wood, bricks, roofs, and purple light. */
	private static final String EARTH = "podzol", PLANK = "dark_oak_planks", BRICK = "deepslate_bricks", TILE = "deepslate_tiles", GLASS = "purple_stained_glass";
	private static final String LOG = "dark_oak_log", STAIR = "deepslate_tile_stairs", LEAF = "dark_oak_leaves[persistent=true]";

	private final boolean tiny, small, large;
	/** Where the garden ends. */
	private final double field;
	/** How far a wing reaches, and half of its width. */
	private final int wing, half;
	/** How high the second floor and the attic are. Where there's no second floor, the first one is all there is. */
	private final int second, attic;
	/** Half of the tower, and how high its walls are. */
	private final int tower, tall;
	/** Half of the way between the hall and a wing. */
	private final int open;

	ManorMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		field = field(r);
		wing = wing(r);
		half = half(r);
		second = large ? 5 : 4;
		attic = tiny ? second : small ? 8 : large ? 11 : 9;
		tower = tiny ? 0 : small ? 3 : large ? 6 : 4;
		tall = small ? 17 : large ? 27 : 21;
		open = small ? 1 : large ? 3 : 2;
	}

	private static double field(int r) {
		return r < 32 ? r - 3 : r - 4;
	}

	private static int wing(int r) {
		return r < 22 ? 6 : r < 32 ? 9 : r < 56 ? 14 : 20;
	}

	private static int half(int r) {
		return r < 22 ? 3 : r < 32 ? 4 : r < 56 ? 6 : 8;
	}

	// Where everything goes, for the quarter towards the north: x, z, and how far it goes that way.

	private static List<int[]> crypts(int r) {
		if (r < 22) return List.of();
		return List.of(r < 32 ? new int[] {10, -15, 5, 5} : r < 56 ? new int[] {19, -25, 7, 7} : r < 62 ? new int[] {25, -35, 9, 9} : new int[] {28, -38, 9, 9});
	}

	private static List<int[]> hedges(int r) {
		if (r < 22) return List.of(new int[] {8, -9, 2, 2});
		if (r < 27) return List.of(new int[] {-18, -5, 2, 3});
		if (r < 32) return List.of(new int[] {-22, -5, 2, 3}, new int[] {-21, 6, 2, 3});
		if (r >= 62) return List.of(new int[] {-57, 4, 7, 2}, new int[] {-54, -19, 2, 7}, new int[] {-52, 18, 2, 7}, new int[] {-41, -8, 7, 2}, new int[] {-40, 10, 7, 2});
		if (r >= 56) return List.of(new int[] {-49, 4, 7, 2}, new int[] {-46, -18, 2, 7}, new int[] {-45, 14, 2, 7}, new int[] {-37, -8, 7, 2}, new int[] {-35, 13, 7, 2});
		List<int[]> at = new ArrayList<>(List.of(new int[] {18, -12, 7, 2}, new int[] {-33, -7, 2, 5}));
		if (r >= 46) at.addAll(r < 50 ? List.of(new int[] {-37, 9, 2, 5}) : List.of(new int[] {-41, 10, 2, 5}, new int[] {-37, -21, 2, 5}));
		return at;
	}

	static int[][] starts(int radius, int players) {
		List<int[]> taken = new ArrayList<>();
		for (int[] at : crypts(radius)) quarters(t -> taken.add(turned(t, false, at)));
		for (int[] at : hedges(radius)) quarters(t -> taken.add(turned(t, false, at)));
		if (radius >= 32) quarters(t -> taken.add(turned(t, false, graves(radius))));
		return around(field(radius) - (radius < 32 ? 2 : 3), players, taken);
	}

	/** Three in a row, near the fence. */
	private static int[] graves(int r) {
		return new int[] {11, -(int) field(r) + 5, 7, 1};
	}

	private void piece(String name, Job job, int[] at) {
		piece(name, job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
	}

	@Override
	void draw() {
		s.bottom = -9;
		ground();
		house();
		if (!tiny) {
			cellar();
			for (int[] at : crypts(r)) quarters(t -> crypt(t, at));
		}
		for (int[] at : hedges(r)) quarters(t -> hedge(t, at));
		if (!small) quarters(this::grave);
		fence();
		forest();
	}

	// The ground

	private void ground() {
		int path = small ? 1 : 2;
		s.disc(r + 13, (x, z, d) -> {
			for (int y = -9; y < -1; y++) s.set(x, y, z, y < -3 ? "deepslate" : "dirt");
			s.set(x, -1, z, Math.min(Math.abs(x), Math.abs(z)) <= path ? "gravel" : EARTH);
			s.floor(x, z, 0);
		});
	}

	// The house

	/** Whether this is part of the house, which looks like a cross from above. */
	private boolean in(int x, int z) {
		int a = Math.abs(x), b = Math.abs(z);
		return a <= wing && b <= half || a <= half && b <= wing;
	}

	/** How high the roof is here: the higher one of the two that cross, or -1 where there's none. */
	private int top(int x, int z) {
		int a = Math.abs(x), b = Math.abs(z), high = -1;
		if (a <= wing + 1 && b <= half + 1) high = attic + half + 1 - b;
		if (b <= wing + 1 && a <= half + 1) high = Math.max(high, attic + half + 1 - a);
		return high;
	}

	private void house() {
		piece("Manor", Job.LANDMARK, -wing - 1, -half - 1, wing + 1, half + 1);
		more(pieces.getLast(), new int[] {-half - 1, -wing - 1, half * 2 + 3, wing * 2 + 3});
		int reach = wing + 1;
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
			int roof = top(x, z);
			if (roof < 0) continue;
			roof(x, z, roof);
			if (!in(x, z)) continue;
			boolean wall = !in(x - 1, z) || !in(x + 1, z) || !in(x, z - 1) || !in(x, z + 1);
			s.set(x, -1, z, PLANK);
			s.floor(x, z, 0);
			if (wall) {
				int a = Math.abs(x), b = Math.abs(z);
				boolean corner = (a == wing || a == half) && (b == half || b == wing);
				String along = LOG + "[axis=" + (a == wing || a == half && b > half ? "z" : "x") + "]";
				for (int y = 0; y < roof; y++) s.set(x, y, z, y == 0 ? BRICK : corner && y <= attic ? LOG : y == second || y == attic ? along : PLANK);
			} else {
				s.set(x, second, z, PLANK);
				s.set(x, attic, z, PLANK);
			}
		}
		quarters(this::arm);
		if (tiny) {
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.clear(x, second, z);
			s.light(0, 2, 0, 12);
			s.heart = 0;
			return;
		}
		tower();
		// The hall goes up through both floors.
		int hole = small ? 1 : large ? 3 : 2;
		for (int x = -hole; x <= hole; x++) for (int z = -hole; z <= hole; z++) {
			s.clear(x, second, z);
			if (!small && Math.max(Math.abs(x), Math.abs(z)) == hole) {
				s.set(x, second, z, LOG + "[axis=" + (Math.abs(z) == hole ? "x" : "z") + "]");
				if (Math.min(Math.abs(x), Math.abs(z)) > 0) s.set(x, second + 1, z, "dark_oak_fence");
			}
		}
		lamp(0, attic - 1, 0);
		s.light(0, 2, 0, 15);
		s.light(0, second + 2, 0, 15);
		s.light(0, attic + 2, 0, 15);
		s.heart = 0;
	}

	/** A purple light on a chain. */
	private void lamp(int x, int y, int z) {
		s.set(x, y, z, "iron_chain");
		s.set(x, y - 1, z, "pearlescent_froglight");
	}

	private void roof(int x, int z, int y) {
		int a = Math.abs(x), b = Math.abs(z);
		if (!tiny && Math.max(a, b) < tower) return;
		int over = attic + half + 1, first = a <= wing + 1 && b <= half + 1 ? over - b : -1, other = b <= wing + 1 && a <= half + 1 ? over - a : -1;
		if (first == other || b == 0 && first > other || a == 0 && other > first) s.set(x, y, z, TILE);
		else if (first > other) s.set(x, y, z, STAIR + "[facing=" + (z < 0 ? "south" : "north") + "]");
		else s.set(x, y, z, STAIR + "[facing=" + (x < 0 ? "east" : "west") + "]");
		// The edge of it is two thick.
		if (a == wing + 1 && b > 0) s.set(x, y - 1, z, STAIR + "[facing=" + (z < 0 ? "north" : "south") + ",half=top]");
		if (b == wing + 1 && a > 0) s.set(x, y - 1, z, STAIR + "[facing=" + (x < 0 ? "west" : "east") + ",half=top]");
	}

	/** Glass with light on both sides of it, so it glows in the dark. x and z are how to get outside from it. */
	private void window(Turn t, int x, int y, int z, int ox, int oz) {
		put(t, false, x, y, z, GLASS);
		s.light(t.x(x - ox, z - oz), y, t.z(x - ox, z - oz), 15);
		s.light(t.x(x + ox, z + oz), y, t.z(x + ox, z + oz), 13);
	}

	/** The wing towards the north, with the door at its end and a ladder up to the attic next to it. */
	private void arm(Turn t) {
		int end = -wing, door = small ? 1 : 2, mid = (wing + half + 1) / 2;
		// The door, and a window over it on every floor.
		for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) put(t, false, x, y, end, null);
		for (int x : new int[] {-2, 2}) for (int y = 0; y < (second > 3 ? 4 : 3); y++) put(t, false, x, y, end, LOG);
		for (int x = -1; x <= 1; x++) put(t, false, x, 3, end, LOG + "[axis=x]");
		if (!tiny) {
			for (int x = -1; x <= 1; x++) for (int y = second + 2; y < second + (small ? 3 : 4); y++) window(t, x, y, end, 0, -1);
			for (int y = attic + 2; y < attic + (small ? 3 : 4); y++) window(t, 0, y, end, 0, -1);
		} else window(t, 0, second + 2, end, 0, -1);
		// Windows on both long sides.
		for (int side : new int[] {-1, 1}) for (int z : tiny ? new int[0] : small ? new int[] {-7} : large ? new int[] {-18, -14, -11} : new int[] {-12, -9}) for (int w = 0; w < 2; w++) {
			for (int y = 1; y < 3; y++) window(t, side * half, y, z + w, side, 0);
			for (int y = second + 2; y < second + (small ? 3 : 4); y++) window(t, side * half, y, z + w, side, 0);
		}
		if (tiny) return;
		// A wall with a wide way through it between the hall and the wing.
		for (int x = -half + 1; x < half; x++) for (int y = 0; y < attic; y++) {
			boolean frame = Math.abs(x) == open + 1;
			if (y == second || Math.abs(x) <= open && (y < second || y < second + 4 && y < attic - 1)) continue;
			put(t, false, x, y, -half, frame ? LOG : y == 0 ? BRICK : PLANK);
		}
		// Up to the second floor and the attic.
		for (int y = 0; y <= attic; y++) put(t, false, small ? 2 : 3, y, end + 1, "ladder[facing=south]");
		// Something to hide behind: a long table downstairs, and shelves upstairs.
		if (!small) for (int k = 0; k < 4; k++) {
			int z = -mid - 1 + k;
			put(t, false, -half + 2, 0, z, k == 0 || k == 3 ? "dark_oak_fence" : null);
			put(t, false, -half + 2, 1, z, "dark_oak_slab");
			if (k < 3) for (int y = second + 1; y < second + 3; y++) put(t, false, k - 1, y, -mid, "bookshelf");
		}
		for (int y : new int[] {2, second + 2, attic + 2}) s.light(t.x(0, -mid), y, t.z(0, -mid), 14);
		if (!small) lamp(t.x(0, -mid + 2), second - 1, t.z(0, -mid + 2));
	}

	/** It stands on the roof where the wings cross, and the attic is open to it from below. */
	private void tower() {
		int w = tower, glass = small ? 1 : large ? 2 : 1, up = attic + half + 2;
		for (int a = -w; a <= w; a++) for (int b = -w; b <= w; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b));
			if (out < w) continue;
			boolean corner = Math.abs(a) == Math.abs(b), face = Math.min(Math.abs(a), Math.abs(b)) <= glass;
			for (int y = corner ? attic + 1 : top(a, b) + (small ? 0 : 0); y < tall; y++) {
				boolean beam = y == tall - 1, window = face && y > up && y < tall - 1;
				s.set(a, y, b, corner ? LOG : beam ? LOG + "[axis=" + (Math.abs(b) == w ? "x" : "z") + "]" : window ? GLASS : PLANK);
			}
			s.floor(a, b, tall);
		}
		int y = tall;
		for (int i = w + 1; i > 0; i--, y++) for (int a = -i; a <= i; a++) for (int b = -i; b <= i; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b));
			if (out == i) s.set(a, y, b, STAIR + "[facing=" + (Math.abs(a) == i ? a < 0 ? "east" : "west" : b < 0 ? "south" : "north") + "]");
			else if (out == i - 1) s.set(a, y, b, TILE);
		}
		for (int i = 0; i < 2; i++) s.set(0, y + i, 0, i == 0 ? TILE : "deepslate_tile_wall");
		s.set(0, y + 2, 0, "lightning_rod");
		for (int at = up + 2; at < tall - 1; at += 2) for (int out : new int[] {-1, 1}) {
			s.light(out * (w - 1), at, 0, 15);
			s.light(0, at, out * (w - 1), 15);
			s.light(out * (w + 1), at, 0, 14);
			s.light(0, at, out * (w + 1), 14);
		}
	}

	// Under the ground

	private static final int DEEP = 5;

	/** Under the hall. A tunnel comes in at every corner, and four ladders lead up into the house. */
	private void cellar() {
		int in = half - 1;
		for (int x = -in - 1; x <= in + 1; x++) for (int z = -in - 1; z <= in + 1; z++) {
			boolean side = Math.max(Math.abs(x), Math.abs(z)) > in;
			for (int y = -DEEP - 1; y < -1; y++) if (side || y == -DEEP - 1 || y == -2) s.set(x, y, z, BRICK);
			else s.clear(x, y, z);
		}
		int at = small ? 0 : large ? 4 : 2;
		if (!small) for (int x : new int[] {-at, at}) for (int z : new int[] {-at, at}) for (int y = -DEEP; y < -2; y++) s.set(x, y, z, LOG);
		quarters(t -> {
			for (int y = -DEEP; y < 0; y++) put(t, false, half - 2, y, -in, "ladder[facing=south]");
			glow(t.x(0, -in + 1), t.z(0, -in + 1));
		});
		s.light(0, -DEEP + 1, 0, 15);
	}

	/** Purple light comes out of the floor. */
	private void glow(int x, int z) {
		s.set(x, -DEEP - 1, z, GLASS);
		s.set(x, -DEEP - 2, z, "sea_lantern");
	}

	/** Two doors, steps down along the back wall, and the tunnel. */
	private void crypt(Turn t, int[] at) {
		int w = at[2], x0 = at[0], z0 = at[1], x1 = x0 + w - 1, z1 = z0 + w - 1, cx = x0 + w / 2, cz = z0 + w / 2, high = small ? 4 : 5;
		piece("Crypt", Job.BUILDING, turned(t, false, at));
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			boolean side = x == x0 || x == x1 || z == z0 || z == z1, corner = (x == x0 || x == x1) && (z == z0 || z == z1);
			put(t, false, x, -1, z, TILE);
			if (side) for (int y = 0; y < high; y++) put(t, false, x, y, z, corner ? "polished_deepslate" : BRICK);
			s.floor(t.x(x, z), t.z(x, z), 0);
		}
		// Both doors look at the house.
		int door = small ? 0 : 1;
		for (int k = -door; k <= door; k++) for (int y = 0; y < 3; y++) {
			put(t, false, x0, y, cz + k, null);
			put(t, false, cx + k, y, z1, null);
		}
		int top = high;
		for (int i = w / 2 + 1; i > 0; i--, top++) for (int a = -i; a <= i; a++) for (int b = -i; b <= i; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b));
			if (out == i) put(t, false, cx + a, top, cz + b, STAIR + "[facing=" + (Math.abs(a) == i ? a < 0 ? "east" : "west" : b < 0 ? "south" : "north") + "]");
			else if (out == i - 1) put(t, false, cx + a, top, cz + b, TILE);
		}
		// Down.
		double fx, fz;
		if (small) {
			for (int y = -DEEP; y < 0; y++) {
				for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (y < -2) put(t, false, cx + a, y, cz + b, null);
				put(t, false, x1 - 1, y, z0 + 1, "ladder[facing=west]");
				for (int k = 0; k < 2; k++) put(t, false, x1, y, z0 + 1 - k, BRICK);
			}
			fx = cx;
			fz = cz;
		} else {
			int wide = 2;
			for (int k = 0; k < DEEP; k++) for (int b = 0; b < wide; b++) {
				int x = x1 - 1 - k, z = z0 + 1 + b;
				for (int y = -DEEP - 1; y < 0; y++) put(t, false, x, y, z, y < -1 - k ? BRICK : null);
				put(t, false, x, -1 - k, z, "deepslate_brick_stairs[facing=east]");
			}
			for (int x = x0; x <= x1; x++) for (int y = -DEEP - 1; y < -1; y++) {
				put(t, false, x, y, z0, BRICK);
				put(t, false, x, y, z0 + 1 + wide, BRICK);
			}
			for (int b = 0; b < wide; b++) for (int y = -DEEP; y < -1; y++) put(t, false, x1, y, z0 + 1 + b, BRICK);
			fx = x1 - 1.5 - DEEP;
			fz = z0 + 1.5;
		}
		tunnel(t, fx, fz);
		s.light(t.x(cx, cz + 1), 2, t.z(cx, cz + 1), 14);
	}

	/** Three wide and three high, from the crypt to the corner of the cellar. */
	private void tunnel(Turn t, double fx, double fz) {
		double tx = half, tz = -half, long_ = far(tx - fx, tz - fz), wide = small ? 1.3 : 1.55;
		int lamps = Math.max(1, (int) Math.round(long_ / 6));
		for (int x = half - 1; x <= fx + 3; x++) for (int z = (int) fz - 3; z <= -half + 1; z++) {
			double k = Sketch.clamp(((x - fx) * (tx - fx) + (z - fz) * (tz - fz)) / (long_ * long_), 0, 1), d = far(x - fx - (tx - fx) * k, z - fz - (tz - fz) * k);
			if (d > wide + 1.5) continue;
			int a = t.x(x, z), b = t.z(x, z);
			boolean open = d <= wide;
			for (int y = -DEEP - 1; y < -1; y++) {
				String has = s.get(a, y, b);
				boolean rock = has != null && (has.equals("deepslate") || has.equals("dirt"));
				if (open && y > -DEEP - 1 && y < -2) {
					if (rock || BRICK.equals(has) && Math.max(x, -z) > half - 1 && !(has = String.valueOf(s.get(a, y + 1, b))).contains("stairs")) s.clear(a, y, b);
				} else if (rock) s.set(a, y, b, BRICK);
			}
		}
		for (int i = 0; i < lamps; i++) {
			double k = (i + 0.5) / lamps;
			int x = (int) Math.round(Forms.mix(fx, tx, k)), z = (int) Math.round(Forms.mix(fz, tz, k));
			glow(t.x(x, z), t.z(x, z));
			s.light(t.x(x, z), -DEEP + 1, t.z(x, z), 13);
		}
	}

	// The garden

	private void hedge(Turn t, int[] at) {
		int[] on = turned(t, false, at);
		piece("Hedge", Job.COVER, on);
		for (int x = 0; x < on[2]; x++) for (int z = 0; z < on[3]; z++) for (int y = 0; y < 2; y++) s.set(on[0] + x, y, on[1] + z, LEAF);
	}

	private void grave(Turn t) {
		int[] at = graves(r);
		piece("Graves", Job.COVER, turned(t, false, at));
		for (int i = 0; i < 3; i++) {
			put(t, false, at[0] + i * 3, 0, at[1], "chiseled_deepslate");
			put(t, false, at[0] + i * 3, 1, at[1], "polished_deepslate_slab");
		}
	}

	// The edge

	/** Iron bars between posts of brick, and a closed gate at the end of every path. */
	private void fence() {
		piece("Iron fence", Job.EDGE, 0, 0, -1, -1);
		int up = small ? 5 : large ? 7 : 6, posts = 4 * (int) Math.round(Math.TAU * field / 7 / 4), half = small ? 2 : 3;
		s.ring(field + 0.6, field + 2.1, (x, z, d) -> {
			boolean post = Sketch.beside(x, z, posts, Math.PI / posts) < 1.1;
			for (int y = -1; y < (post ? up + 1 : up); y++) if (post || y < 1 || d < field + 1.5) s.set(x, y, z, post || y < 1 ? BRICK : "iron_bars");
			if (post && d < field + 1.6) s.set(x, up + 1, z, "deepslate_brick_slab");
			s.floor(x, z, up);
		});
		quarters(t -> {
			int z = -(int) Math.floor(field) - 1;
			for (int x = -half; x <= half; x++) for (int b = 0; b < 2; b++) for (int y = 0; y < up + 3; y++) {
				boolean post = Math.abs(x) == half;
				put(t, false, x, y, z - b, post ? y < up + 2 ? BRICK : b == 0 ? "deepslate_brick_slab" : null : y < up && b == 0 ? "iron_bars" : null);
			}
		});
	}

	/** Dead trees in the dark. */
	private void forest() {
		int many = (int) (Math.TAU * (r + 7) / 8);
		for (int i = 0; i < many; i++) {
			double a = Math.TAU * (i + 0.5 + any(-0.2, 0.2)) / many, far = r + (i % 2 == 0 ? 5.5 : 9.5);
			trees.dead(Math.cos(a) * far, 0, Math.sin(a) * far, any(1, 1.35) * (small ? 0.75 : 1), "dark_oak");
		}
	}
}
