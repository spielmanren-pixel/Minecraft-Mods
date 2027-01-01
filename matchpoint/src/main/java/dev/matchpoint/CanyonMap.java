package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Two levels: a canyon, and the rim around it. A rock that shouldn't be able to stand marks the middle, and stone arches
 * lead to it. Four houses are built into the cliff, and old mine tunnels join them under the rim. It was planned on
 * paper first: see {@link Plan}.
 */
final class CanyonMap extends Plan {
	/** The five kinds of block there are here: the ground, rock and the white layers in it, timber, and paint. */
	private static final String SAND = "red_sand", ROCK = "orange_terracotta", WHITE = "white_terracotta", BEAM = "dark_oak_log", PAINT = "warped_planks";
	private static final String STEP = "smooth_red_sandstone_stairs", PLANK = "dark_oak_planks", LAMP = "lantern[hanging=true]";

	private final boolean tiny, small, large;
	private final double edge;
	/** How deep the canyon is, how wide, and how far the rock in the middle reaches at the bottom. */
	private final int deep, rock;
	private final double wide;

	CanyonMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		edge = edge(r);
		deep = tiny ? 0 : small ? 5 : large ? 10 : 8;
		wide = tiny ? 99 : small ? 12.4 : large ? 36.4 : 21.4;
		rock = tiny ? 3 : small ? 4 : large ? 9 : 6;
		s.lay = (x, z) -> low(x, z) ? -deep : 0;
	}

	private static double edge(int r) {
		return r < 32 ? r - 2 : r - 3.5;
	}

	// Where everything goes: x, z, and how far it goes that way. All of it is there four times.

	private static final int BOULDER = 0, WALL = 1, CABIN = 2;

	private static List<int[]> plan(int r, int what) {
		boolean tiny = r < 22, small = r < 32, large = r >= 56;
		List<int[]> at = new ArrayList<>();
		switch (what) {
			case BOULDER -> {
				if (tiny) at.add(new int[] {-9, -4, 2, 3});
				else if (small) at.add(new int[] {-10, -4, 2, 3});
				else if (large) at.addAll(List.of(new int[] {-34, -10, 2, 5}, new int[] {-27, 18, 2, 5}, new int[] {-25, 5, 5, 2}, new int[] {-24, -14, 5, 2}));
				else at.add(new int[] {6, 9, 5, 2});
			}
			case WALL -> {
				if (tiny) return at;
				if (small) at.add(new int[] {-16, -6, 3, 2});
				else if (large) at.addAll(List.of(new int[] {-41, 4, 2, 5}, new int[] {-33, 23, 2, 5}, new int[] {-56, -5, 5, 2}));
				else {
					at.add(new int[] {6, -29, 5, 2});
					if (r >= 46) at.addAll(List.of(new int[] {-42, -5, 5, 2}, new int[] {-37, -20, 2, 5}));
				}
			}
			default -> {
				if (large) at.add(new int[] {16, -52, 8, 8});
			}
		}
		return at;
	}

	/** Where the houses begin, how wide they are, and how deep the yard in front of them is. */
	private static int[] house(int r) {
		return r < 32 ? new int[] {9, 7, 2, 5} : r >= 56 ? new int[] {30, 12, 5, 8} : new int[] {17, 10, 4, 6};
	}

	/** Everyone starts up on the rim, and nobody right next to something. */
	static int[][] starts(int radius, int players) {
		List<int[]> taken = new ArrayList<>();
		for (int what = radius < 22 ? BOULDER : WALL; what <= CABIN; what++) for (int[] at : plan(radius, what)) quarters(t -> taken.add(turned(t, at)));
		if (radius >= 22) {
			// Nor on a ramp, or where a ladder comes out.
			int from = radius < 32 ? 13 : radius >= 56 ? 37 : 22, long_ = radius < 32 ? 5 : radius >= 56 ? 10 : 8;
			halves(t -> taken.add(turned(t, new int[] {-3, -from - long_ - 1, 7, long_ + 2})));
			int[] h = house(radius);
			int x = h[0] + h[1] - 2, z = h[0] + (radius < 32 ? 2 : 3);
			for (int sx : new int[] {1, -1}) for (int sz : new int[] {1, -1}) taken.add(new int[] {x * sx - 1, z * sz - 1, 3, 3});
		}
		for (double a : buttresses(radius)) {
			double far = edge(radius) - 1;
			taken.add(new int[] {(int) Math.round(Math.sin(a) * far) - 2, (int) Math.round(-Math.cos(a) * far) - 2, 5, 5});
		}
		return around(edge(radius) - (radius < 22 ? 2.5 : radius < 32 ? 4.5 : 6.5), players, taken);
	}

	/** Columns of rock at the foot of the cliff, by where they are on a clock. */
	private static double[] buttresses(int r) {
		if (r < 22) return new double[0];
		double off = r >= 56 ? 25 : 23;
		double[] at = new double[8];
		for (int i = 0; i < 4; i++) {
			at[i] = Math.toRadians(45 + i * 90);
			at[i + 4] = Math.toRadians(45 + off + i * 90);
		}
		return at;
	}

	private static int[] turned(Turn t, int[] at) {
		int x0 = t.x(at[0], at[1]), z0 = t.z(at[0], at[1]), x1 = t.x(at[0] + at[2] - 1, at[1] + at[3] - 1), z1 = t.z(at[0] + at[2] - 1, at[1] + at[3] - 1);
		return new int[] {Math.min(x0, x1), Math.min(z0, z1), Math.abs(x1 - x0) + 1, Math.abs(z1 - z0) + 1};
	}

	private void piece(String name, Job job, int[] at) {
		piece(name, job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
	}

	@Override
	void draw() {
		s.bottom = -deep - 4;
		ground();
		balanced();
		if (!tiny) {
			halves(this::arch);
			halves(this::ramp);
			houses();
			if (!small) mines();
		}
		for (int[] at : plan(r, BOULDER)) quarters(t -> boulder(turned(t, at), -deep));
		for (int[] at : plan(r, WALL)) quarters(t -> wall(turned(t, at)));
		for (int[] at : plan(r, CABIN)) quarters(t -> cabin(turned(t, at)));
		for (double a : buttresses(r)) buttress(a);
		cliff();
		quarters(this::gate);
	}

	// The ground

	/** Rock lies in layers, and every sixth is white. */
	private String rock(int y) {
		return Math.floorMod(y + deep, 6) == (small ? 2 : 4) ? WHITE : ROCK;
	}

	/** How far a layer sticks out. The white ones are the hardest. */
	private double hard(int y) {
		return switch (Math.floorMod(y + deep - (small ? 2 : 4), 6)) {
			case 0 -> 0.9;
			case 1, 5 -> 0.3;
			default -> 0;
		};
	}

	/** Whether this is down in the canyon. Its edge isn't a perfect circle, but the same on all four sides. */
	private boolean low(int x, int z) {
		if (tiny) return false;
		int a = Math.abs(x), b = Math.abs(z);
		if (b <= 3 && a >= wide || a <= 3 && b >= wide) return false;
		if (yard(x, z)) return true;
		// The mine behind it stays closed.
		int[] h = house(r);
		if (!small && a >= h[0] + h[1] - 4 && b < h[0]) return false;
		double turn = Math.atan2(Math.min(a, b), Math.max(a, b));
		return far(x, z) <= wide + (a <= 3 || b <= 3 ? 0 : Math.cos(turn * 8 + 2.6) * (small ? 0.5 : 1.1) + s.noise(a + b, Math.abs(a - b), 4, 81) * 0.8);
	}

	/** The corner in front of a house, on the two sides where its doors are. */
	private boolean yard(int x, int z) {
		int[] h = house(r);
		if (small && x * z < 0) return false;
		int a = Math.abs(x), b = Math.abs(z), near = Math.min(a, b), off = Math.max(a, b);
		return near >= h[0] - h[2] && near < h[0] && off >= h[0] - h[2] && off < h[0] + h[3];
	}

	private void ground() {
		s.disc(r + 13, (x, z, d) -> {
			boolean low = low(x, z);
			int top = low ? -deep : 0;
			for (int y = -deep - 4; y < top - 1; y++) s.set(x, y, z, rock(y));
			s.set(x, top - 1, z, SAND);
			s.floor(x, z, top);
			if (!low || tiny) return;
			// The hard layers of the wall hang over a little.
			for (int y = -deep + 4; y < -1; y++) {
				double out = hard(y) * 1.2;
				boolean beside = false;
				for (int[] side : SIDES) beside |= !low(x + side[0], z + side[1]);
				if (beside && out > 0.8 && s.noise(x, z, 3, 82) > 0.35 && Math.abs(x) > 4 && Math.abs(z) > 4 && !yard(x, z)) s.set(x, y, z, rock(y));
			}
		});
		// Paths up on the rim, from every gate to the way down.
		s.disc(edge + 1, (x, z, d) -> {
			if (low(x, z)) return;
			if (Math.abs(x) <= 2 || Math.abs(z) <= (tiny ? 2 : 1)) s.set(x, -1, z, WHITE);
		});
	}

	// The middle

	/** A boulder on a neck of stone, and a ledge around it that the arches lead to. */
	private void balanced() {
		piece("Balanced rock", Job.LANDMARK, -rock - 1, -rock - 1, rock + 1, rock + 1);
		for (int y = -deep; y < 0; y++) {
			double in = deep < 2 ? 0 : Math.sin(Math.PI * (y + deep + 0.5) / deep) * (small ? 1 : large ? 3 : 2);
			int at = y;
			s.disc(rock + 0.35 - in, (x, z, d) -> s.set(x, at, z, at == -1 ? SAND : rock(at)));
		}
		s.disc(rock + 0.35, (x, z, d) -> s.floor(x, z, 0));
		// The neck gets thinner, and carries a frame of timber under the boulder.
		int neck = tiny ? 5 : small ? 6 : large ? 13 : 9, head = tiny ? 4 : small ? 5 : large ? 9 : 6;
		double thick = tiny ? 1.4 : small ? 2 : large ? 4.4 : 3.2, big = tiny ? 3.4 : small ? 4.4 : large ? 10 : 6.6;
		for (int y = 0; y < neck; y++) {
			int at = y;
			s.disc(thick - Math.sin(Math.PI * y / (neck - 1)) * (small ? 0.6 : 1.1), (x, z, d) -> s.set(x, at, z, rock(at)));
		}
		int half = (int) Math.round(thick);
		for (int a = -half; a <= half; a++) for (int b = -half; b <= half; b++) if (Math.abs(b) == half || Math.abs(a) < 2 || small) s.set(a, neck, b, BEAM + "[axis=" + (Math.abs(b) == half ? "x" : "z") + "]");
		for (int y = neck; y < neck + head + 1; y++) {
			double t = (y - neck + 0.3) / (head + 0.3), size = big * Math.pow(Math.sin(Math.PI * Math.min(0.97, 0.24 + t * 0.72)), 0.6);
			int at = y;
			boolean first = y == neck;
			s.around(0, 0, -1, big + 2, (x, z, d) -> {
				double here = far(x - (small ? 0 : 0.6), z * 1.08) + s.noise(x, z, 4, 83) * (small ? 0.3 : 0.8);
				if (first ? here <= size && here > half + 0.8 && far(x, z) <= half + 2.5 : here <= size) s.set(x, at, z, rock(at));
			});
		}
		s.around(0, 0, -1, big + 2, (x, z, d) -> {
			for (int y = neck + head + 1; y > neck + head - 2; y--) if (!s.empty(x, y, z) && s.empty(x, y + 1, z)) {
				s.set(x, y, z, SAND);
				return;
			}
		});
		s.heart = 0;
	}

	/** Three wide, from the ledge to the rim. Everyone fits under it. */
	private void arch(Turn half) {
		Turn t = new Turn(half.quarters() + 1);
		int from = rock, to = (int) Math.ceil(wide) + 1;
		piece("Stone arch", Job.WAY, turned(t, new int[] {-1, -to, 3, to - from + 1}));
		for (int z = from; z <= to; z++) {
			double at = (z - from + 0.5) / (to - from + 1), under = deep - 2.4 - (deep - 2.5) * Math.pow(Math.abs(at * 2 - 1), 2.6);
			for (int x = -1; x <= 1; x++) {
				for (int y = (int) Math.ceil(under - 0.01); y < deep; y++) set(t, x, y - deep, -z, y == deep - 1 ? x == 0 ? SAND : WHITE : rock(y - deep));
				s.floor(t.x(x, -z), t.z(x, -z), 0);
			}
		}
	}

	/** Cut into the rim, five wide. */
	private void ramp(Turn t) {
		int from = (int) Math.floor(wide) + 1;
		piece("Ramp", Job.WAY, turned(t, new int[] {-3, -from - deep, 7, deep + 1}));
		for (int i = 0; i < deep; i++) for (int x = -2; x <= 2; x++) {
			int z = -from - i;
			for (int y = i - deep; y < 0; y++) s.clear(t.x(x, z), y, t.z(x, z));
			for (int y = -deep; y < i - deep; y++) set(t, x, y, z, rock(y));
			set(t, x, i - deep, z, STEP, "north", "");
			s.floor(t.x(x, z), t.z(x, z), i - deep + 1);
		}
	}

	// Houses

	private void houses() {
		for (int i = 0; i < 4; i++) {
			int sx = i == 0 || i == 1 ? 1 : -1, sz = i == 1 || i == 2 ? 1 : -1;
			if (small && sx == sz) continue;
			house(sx, sz);
		}
	}

	/** Something of the house towards 1 or 2 o'clock, for the one in this corner. */
	private void put(int sx, int sz, int x, int y, int z, String block) {
		if (block.contains("facing=")) {
			if (sx < 0) block = block.contains("=east") ? block.replace("=east", "=west") : block.replace("=west", "=east");
			if (sz > 0) block = block.contains("=north") ? block.replace("=north", "=south") : block.replace("=south", "=north");
		}
		s.set(x * sx, y, -z * sz, block);
	}

	/** Its two walls with doors look at the yard, the rest of it is in the rock, and a ladder comes out on the rim. */
	private void house(int sx, int sz) {
		int[] h = house(r);
		int from = h[0], to = h[0] + h[1] - 1, f = -deep, high = small ? 3 : large ? 6 : 5;
		piece("House in the cliff", Job.BUILDING, (from - 1) * sx, (1 - from) * sz, to * sx, -to * sz);
		for (int x = from; x <= to; x++) for (int z = from; z <= to; z++) {
			boolean outside = x == from || z == from, wall = outside || x == to || z == to;
			put(sx, sz, x, f - 1, z, PLANK);
			for (int y = f; y < f + high; y++) {
				if (!wall) s.clear(x * sx, y, -z * sz);
				else if (!outside) put(sx, sz, x, y, z, PLANK);
			}
			put(sx, sz, x, f + high, z, wall ? rock(f + high) : PLANK);
		}
		// Both fronts are the same: timber in the corners and over everything, a door with a painted frame, and a window.
		int last = h[1] - 1, door = small ? 2 : 3, across = small ? 3 : 4, window = small ? 0 : door + across + 1;
		for (int k = 0; k <= last; k++) for (int y = 0; y <= high; y++) {
			boolean post = k == 0 || k == last || !small && k == door + across, open = k >= door && k < door + across && y < (small ? 3 : 3), glass = !small && k > door + across && k < last && y >= 1 && y < 3;
			String block = y == high ? BEAM + "[axis=" : post ? BEAM : k >= door - 1 && k < door + across && y == 3 && !small ? PAINT : ROCK;
			for (int side = 0; side < 2; side++) {
				int x = side == 0 ? from : from + k, z = side == 0 ? from + k : from;
				if (open || glass) s.clear(x * sx, f + y, -z * sz);
				else put(sx, sz, x, f + y, z, y == high ? block + (side == 0 ? "z" : "x") + "]" : block);
				if (glass && y == 1) put(sx, sz, x, f + y - 1, z, PAINT);
			}
		}
		// A roof over each door, which is as wide as the door.
		if (!small) for (int k = door - 1; k <= door + across; k++) {
			put(sx, sz, from - 1, f + 3, from + k, "warped_slab[type=top]");
			put(sx, sz, from + k, f + 3, from - 1, "warped_slab[type=top]");
		}
		int lz = from + (small ? 2 : 3);
		for (int y = f; y < 0; y++) put(sx, sz, to - 1, y, lz, "ladder[facing=west]");
		for (int y = f + high; y < 0; y++) put(sx, sz, to, y, lz, y == -1 ? PLANK : rock(y));
		for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a != 0 || b != 0) put(sx, sz, to - 1 + a, -1, lz + b, PLANK);
		s.clear((to - 1) * sx, 0, -lz * sz);
		put(sx, sz, (from + to) / 2, f + high - 1, (from + to) / 2, LAMP);
		s.light((from + to) / 2 * sx, f + 2, -(from + to) / 2 * sz, 12);
	}

	/** Under the rim from one house to the next, held up by timber. */
	private void mines() {
		int[] h = house(r);
		int x0 = h[0] + h[1] - 3, end = h[0];
		for (int side : new int[] {1, -1}) {
			piece("Mine tunnel", Job.WAY, 0, 0, -1, -1);
			for (int z = -end; z <= end; z++) for (int i = 0; i < 2 + (large ? 1 : 0); i++) {
				int x = side * (x0 + i);
				boolean frame = Math.floorMod(z, 6) == 3 || Math.abs(z) == end;
				for (int y = -deep; y < -deep + 3; y++) s.clear(x, y, z);
				if (!frame) continue;
				s.set(x, -deep + 3, z, BEAM + "[axis=x]");
			}
			for (int z = -end; z <= end; z++) {
				boolean frame = Math.floorMod(z, 6) == 3 || Math.abs(z) == end;
				int wide = 2 + (large ? 1 : 0);
				if (frame) for (int x : new int[] {x0 - 1, x0 + wide}) for (int y = 0; y < 4; y++) s.set(side * x, y - deep, z, BEAM);
				if (Math.floorMod(z, 12) == 0) {
					s.set(side * x0, -deep + 2, z, LAMP);
					s.light(side * (x0 + 1), -deep + 1, z, 11);
				}
			}
		}
	}

	// Cover

	/** Two high, with a flat back. */
	private void boulder(int[] at, int y0) {
		piece("Boulder", Job.COVER, at);
		for (int x = 0; x < at[2]; x++) for (int z = 0; z < at[3]; z++) {
			boolean end = at[2] > at[3] ? x == 0 || x == at[2] - 1 : z == 0 || z == at[3] - 1;
			s.set(at[0] + x, y0, at[1] + z, ROCK);
			s.set(at[0] + x, y0 + 1, at[1] + z, end && (x + z) % 2 == 0 && at[2] * at[3] > 6 ? "smooth_red_sandstone_slab" : ROCK);
		}
	}

	/** Up here it's built: white stone between two posts. */
	private void wall(int[] at) {
		piece("Low wall", Job.COVER, at);
		for (int x = 0; x < at[2]; x++) for (int z = 0; z < at[3]; z++) {
			boolean end = at[2] > at[3] ? x == 0 || x == at[2] - 1 : z == 0 || z == at[3] - 1;
			for (int y = 0; y < 2; y++) s.set(at[0] + x, y, at[1] + z, end ? BEAM : WHITE);
		}
	}

	/** A hut of timber with two doors, and a flat roof with a rail. */
	private void cabin(int[] at) {
		piece("Cabin", Job.BUILDING, at);
		int last = at[2] - 1, high = 5;
		for (int x = 0; x <= last; x++) for (int z = 0; z <= last; z++) {
			int u = Math.min(x, last - x), v = Math.min(z, last - z), out = Math.min(u, v), along = Math.max(u, v);
			int wx = at[0] + x, wz = at[1] + z;
			s.set(wx, -1, wz, PLANK);
			s.set(wx, high, wz, PLANK);
			s.floor(wx, wz, 0);
			if (out > 0) continue;
			boolean door = along == 3 && (u == 0 ? wx > 0 != x > 0 : wz > 0 != z > 0), window = !door && along == 3;
			for (int y = 0; y < high; y++) {
				if (door && y < 3 || window && y > 0 && y < 3) continue;
				s.set(wx, y, wz, u == 0 && v == 0 ? BEAM : (door || window) && y == 3 || window && y == 0 ? PAINT : PLANK);
			}
			s.set(wx, high + 1, wz, along == 0 || along == 3 ? BEAM : "dark_oak_slab");
		}
		int lx = at[0] > 0 == (at[0] + last > 0) && at[0] > 0 ? last - 1 : 1, lz = at[1] > 0 ? last - 1 : 1;
		for (int y = 0; y <= high; y++) s.set(at[0] + lx, y, at[1] + lz, "ladder[facing=" + (lz == 1 ? "south" : "north") + "]");
		s.set(at[0] + last / 2, high - 1, at[1] + last / 2, LAMP);
		s.light(at[0] + last / 2, 2, at[1] + last / 2, 12);
	}

	// The edge

	/** A column of rock that broke away from the cliff. */
	private void buttress(double a) {
		double away = edge - (small ? 0.6 : 1.4), cx = Math.sin(a) * away, cz = -Math.cos(a) * away, size = small ? 1.6 : large ? 3.2 : 2.6;
		int high = small ? 4 : large ? 9 : 7;
		piece("Rock", Job.COVER, (int) Math.floor(cx - size - 1), (int) Math.floor(cz - size - 1), (int) Math.ceil(cx + size + 1), (int) Math.ceil(cz + size + 1));
		for (int y = 0; y < high; y++) {
			double here = size + hard(y) * 0.6 - y * 0.12;
			int at = y;
			s.around((int) Math.round(cx), (int) Math.round(cz), -1, size + 2, (x, z, d) -> {
				if (d <= here) s.set(x, at, z, rock(at));
			});
		}
	}

	/** Three steps of rock, each set back a little further, and flat on top like a table. */
	private void cliff() {
		piece("Cliff", Job.EDGE, 0, 0, -1, -1);
		int first = tiny ? 5 : small ? 7 : large ? 12 : 9, second = first + (small ? 4 : 5), third = second + (small ? 3 : 5);
		s.ring(edge - 1.2, r + 13, (x, z, d) -> {
			double in = d - edge - 0.5 - Math.max(0, s.noise(x, z, 6, 84)) * 1.4, tall = s.noise(x, z, 15, 85);
			int top = tall > 0.2 ? third : tall > -0.25 ? second : first;
			int high = 0;
			for (int y = 0; y < top; y++) {
				double back = y < first ? 0 : y < second ? 2.6 : 5.4;
				if (in < back - hard(y) * 0.5) {
					if (y >= first) break;
					continue;
				}
				s.set(x, y, z, rock(y));
				high = y + 1;
			}
			if (high == 0) return;
			if (high > 1) s.set(x, high - 1, z, high == first || high == second || high == third ? SAND : rock(high - 1));
			if (!s.empty(x, 0, z)) s.floor(x, z, high);
		});
	}

	/** An old mine behind a painted frame, and that's where people come from. */
	private void gate(Turn t) {
		int from = (int) Math.floor(edge) - 1, back = r + 1, half = tiny ? 2 : 3;
		piece("Gate", Job.WAY, turned(t, new int[] {-half, -back, half * 2 + 1, back - from + 1}));
		for (int z = from; z <= back + 1; z++) for (int x = -half; x <= half; x++) {
			if (z < edge - 0.5) continue;
			boolean side = Math.abs(x) == half, front = z <= edge + 1;
			for (int y = 0; y < 6; y++) {
				if (side) set(t, x, y, -z, front ? PAINT : rock(y));
				else if (y == 5) set(t, x, y, -z, front ? BEAM + "[axis=" + ((t.quarters() & 1) == 0 ? "x" : "z") + "]" : rock(y));
				else if (z > back) set(t, x, y, -z, rock(y));
				else s.clear(t.x(x, -z), y, t.z(x, -z));
			}
			set(t, x, -1, -z, side ? ROCK : WHITE);
			if (!side) s.floor(t.x(x, -z), t.z(x, -z), 0);
		}
		s.light(t.x(0, -back + 1), 3, t.z(0, -back + 1), 9);
	}
}
