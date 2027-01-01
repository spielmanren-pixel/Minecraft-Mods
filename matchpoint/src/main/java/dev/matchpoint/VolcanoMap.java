package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * A volcano fills the middle of a beach, and two streams of lava split the island in half. To the other side it's the
 * tunnel, a bridge high up on the mountain or one on the ground. It was planned on paper first: see {@link Plan}.
 */
final class VolcanoMap extends Plan {
	/** The five kinds of block there are here: the ground, the mountain, bamboo with its posts, hay, and lava. */
	private static final String SAND = "sand", ROCK = "smooth_basalt", COLUMN = "basalt", BAMBOO = "bamboo_block", HAY = "hay_block", LAVA = "lava";
	private static final String PLANK = "bamboo_planks", POST = "jungle_log", HOT = "magma_block", WALK = "polished_basalt", STEP = "polished_deepslate_stairs", LAMP = "lantern[hanging=true]";

	private final boolean tiny, small, large;
	/** Where the sand ends. */
	private final double beach;
	/** How far the volcano reaches, how high it is, and how high the way around it is. */
	private final int foot, high, terrace;
	/** Where the way around it begins and ends. */
	private final double inner, outer;
	/** Half of the lava without its edges, and half of the tunnel. */
	private final int lava, tunnel;

	VolcanoMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		beach = beach(r);
		foot = tiny ? 6 : small ? 8 : large ? 22 : 15;
		high = high(r);
		terrace = tiny ? 0 : small ? 5 : large ? 11 : 8;
		outer = small ? 6.6 : large ? 18.5 : 12.5;
		inner = small ? 4.6 : large ? 15.4 : 9.6;
		lava = small ? 0 : large ? 2 : 1;
		tunnel = small ? 1 : large ? 3 : 2;
	}

	static int high(int r) {
		return r < 22 ? 10 : r < 32 ? 13 : r < 56 ? 21 : 30;
	}

	private static double beach(int r) {
		return r < 22 ? r - 2.5 : r < 32 ? r - 3 : r - 4.5;
	}

	// Where everything goes: x, z, and how far it goes that way.

	/** The middle of a hut, and half of it. */
	private static List<int[]> huts(int r) {
		if (r < 22) return List.of();
		if (r < 32) return List.of(r < 27 ? new int[] {12, -12, 3} : new int[] {14, -14, 3});
		if (r < 56) return List.of(new int[] {21, -21, 4});
		return r < 62 ? List.of(new int[] {31, -31, 5}, new int[] {14, -43, 4}) : List.of(new int[] {33, -33, 5}, new int[] {14, -50, 4});
	}

	private static List<int[]> rocks(int r) {
		List<int[]> at = new ArrayList<>(), here;
		if (r >= 22 && r < 32) {
			// Two huts leave two corners without anything to hide behind.
			here = r < 27 ? List.of(new int[] {-12, -12, 3, 2}) : List.of(new int[] {-14, -13, 3, 2}, new int[] {-6, -21, 2, 3}, new int[] {-21, -6, 3, 2}, new int[] {5, -22, 2, 3}, new int[] {19, -6, 3, 2});
			for (int[] rock : here) {
				at.add(rock);
				at.add(across(rock));
			}
			return at;
		}
		if (r < 22) here = List.of(new int[] {7, -9, 2, 2});
		else if (r < 56) here = List.of(new int[] {7, -22, 5, 2}, new int[] {28, -12, 2, 5});
		else if (r < 62) here = List.of(new int[] {42, -6, 5, 2}, new int[] {42, -22, 2, 5}, new int[] {8, -34, 2, 5});
		else here = List.of(new int[] {51, -6, 5, 2}, new int[] {47, -23, 5, 2}, new int[] {14, -32, 5, 2}, new int[] {36, -10, 5, 2}, new int[] {25, -50, 2, 5}, new int[] {8, -40, 2, 5});
		four((x, z) -> here.forEach(rock -> at.add(put(x, z, rock))));
		// More beach, more to hide behind.
		List<int[]> wider = r < 46 || r >= 56 ? List.of() : r < 50 ? List.of(new int[] {-9, -37, 5, 2}, new int[] {-13, 35, 5, 2}) : List.of(new int[] {-9, -41, 5, 2}, new int[] {-13, 39, 5, 2}, new int[] {-36, 18, 2, 5});
		for (int[] rock : wider) quarters(t -> {
			int x0 = t.x(rock[0], rock[1]), z0 = t.z(rock[0], rock[1]), x1 = t.x(rock[0] + rock[2] - 1, rock[1] + rock[3] - 1), z1 = t.z(rock[0] + rock[2] - 1, rock[1] + rock[3] - 1);
			at.add(new int[] {Math.min(x0, x1), Math.min(z0, z1), Math.abs(x1 - x0) + 1, Math.abs(z1 - z0) + 1});
		});
		return at;
	}

	private interface Mirror {
		void at(int x, int z);
	}

	/** Once for every corner. Everything is written for the one between 12 and 3 o'clock, where both are 1. */
	private static void four(Mirror what) {
		what.at(1, 1);
		what.at(1, -1);
		what.at(-1, -1);
		what.at(-1, 1);
	}

	/** In every corner, or only in two of them where there's no room for more. */
	private void corners(boolean other, Mirror what) {
		four((x, z) -> {
			if (!small || x * z > 0 != other) what.at(x, z);
		});
	}

	private static int[] put(int sx, int sz, int[] at) {
		return new int[] {sx > 0 ? at[0] : -at[0] - at[2] + 1, sz > 0 ? at[1] : -at[1] - at[3] + 1, at[2], at[3]};
	}

	static int[][] starts(int radius, int players) {
		double beach = beach(radius);
		List<int[]> taken = new ArrayList<>(rocks(radius));
		int half = radius < 32 ? 1 : radius < 56 ? 2 : 3, far = (int) beach;
		for (int z : new int[] {-far - 1, 0}) taken.add(new int[] {-half - 1, z, half * 2 + 3, far + 2});
		four((x, z) -> {
			if (radius < 32 && x * z < 0) return;
			for (int[] hut : huts(radius)) {
				int h = hut[2] + 2;
				taken.add(put(x, z, new int[] {hut[0] - h, hut[1] - h, h * 2 + 1, h * 2 + 5}));
			}
		});
		return around(beach - 3, players, taken);
	}

	private void piece(String name, Job job, int[] at) {
		piece(name, job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
	}

	/** Something in one of the corners. What faces somewhere is turned around with it. */
	private void put(int sx, int sz, int x, int y, int z, String block) {
		if (block == null) {
			s.clear(x * sx, y, z * sz);
			return;
		}
		if (block.contains("facing=")) {
			String side = Sketch.value(block, "facing", "north"), now = switch (side) {
				case "east", "west" -> sx > 0 ? side : side.equals("east") ? "west" : "east";
				default -> sz > 0 ? side : side.equals("north") ? "south" : "north";
			};
			block = block.replace("facing=" + side, "facing=" + now);
		}
		s.set(x * sx, y, z * sz, block);
	}

	@Override
	void draw() {
		s.bottom = -6;
		island();
		volcano();
		for (int side : new int[] {-1, 1}) stream(side);
		if (!tiny) {
			for (int side : new int[] {-1, 1}) crossing(side);
			corners(true, this::steps);
			for (int[] hut : huts(r)) corners(false, (x, z) -> hut(x, z, hut));
		}
		inside();
		for (int[] at : rocks(r)) rock(at);
		for (int side : new int[] {-1, 1}) landing(side);
		stacks();
	}

	// The ground

	/** A round beach that isn't a perfect circle, and the sea around it. */
	private void island() {
		s.disc(r + 13, (x, z, d) -> {
			double end = beach + Math.sin(Math.atan2(z, x) * 8 + 0.6) * (small ? 0.4 : 0.8);
			int top = d <= end ? 0 : d <= end + 4 ? -1 : -4;
			for (int y = -6; y < top; y++) s.set(x, y, z, y >= top - 2 ? SAND : "sandstone");
			for (int y = top; y < 0; y++) s.set(x, y, z, "water");
			s.floor(x, z, 0);
		});
	}

	// The middle

	/** How far the mountain reaches at this height: steep above the way around it, and wider below. */
	private double wide(int y) {
		if (y < terrace) return foot + 0.3 + (outer - foot) * Math.pow((double) y / terrace, 0.85);
		double t = (double) (y - terrace) / (high - 1 - terrace), from = tiny ? foot + 0.3 : inner, to = tiny ? 2.6 : small ? 2.7 : large ? 8.6 : 6.1;
		return to + (from - to) * Math.pow(1 - t, 1.25);
	}

	/** Columns of basalt stand out of its sides, as far apart from each other all the way round. */
	private double ribs(double x, double z, int y) {
		if (tiny || y == terrace - 1) return 0;
		return Math.max(-0.35, Math.cos(Math.atan2(z, x) * (small ? 12 : large ? 28 : 20))) * (small ? 0.3 : 0.55);
	}

	private int level() {
		return high - (small ? 3 : large ? 7 : 5);
	}

	private void volcano() {
		piece("Volcano", Job.LANDMARK, -foot - 1, -foot - 1, foot + 1, foot + 1);
		int level = level(), deep = small ? 2 : 3;
		for (int y = 0; y < high; y++) {
			int at = y;
			double wide = wide(y), hole = y < level - deep ? -1 : wide - (small ? 1.3 : 1.9);
			s.disc(wide + 1, (x, z, d) -> {
				double out = ribs(x, z, at);
				if (d > wide + out) return;
				if (d <= hole) {
					if (at < level) s.set(x, at, z, LAVA);
					return;
				}
				s.set(x, at, z, at == terrace - 1 && d > inner - 1 ? WALK : out > (small ? 0.2 : 0.35) && d > wide - 1 ? COLUMN : ROCK);
				s.floor(x, z, at + 1);
			});
		}
		// It smokes.
		s.set(0, level - 1, 0, ROCK);
		s.set(0, level, 0, "campfire[lit=true,signal_fire=true]");
		s.heart = 0;
	}

	/** How high the mountain is this far out, where the lava comes down. */
	private int slope(int z) {
		int y = high;
		while (y > 0 && wide(y - 1) < z) y--;
		y = Math.min(y, level());
		// Under the bridge it runs deeper.
		return terrace > 0 && z > inner - 0.5 ? Math.min(y, terrace - 2) : y;
	}

	/** From the top down to the sea, between two edges that glow. */
	private void stream(int side) {
		int end = (int) Math.ceil(beach) + 3, from = (int) (wide(high - 1) - (small ? 1.3 : 1.9));
		piece("Lava", Job.EDGE, -lava - 1, side * (foot + 2), lava + 1, side * end);
		for (int z = from; z <= end; z++) {
			int top = slope(z), next = z == end ? top : slope(z + 1);
			for (int x = -lava - 1; x <= lava + 1; x++) {
				boolean rim = Math.abs(x) == lava + 1, last = z == end;
				int low = Math.min(top, next) - 1;
				for (int y = low - 2; y < top; y++) s.set(x, y, z * side, y < low ? ROCK : rim || last ? HOT : LAVA);
				if (top == 0) for (int y = -5; y < -2; y++) s.set(x, y, z * side, ROCK);
				if (!rim) for (int y = Math.max(top, 0); y <= high; y++) if (z <= foot + 1) s.clear(x, y, z * side);
				s.floor(x, z * side, Math.max(top, 0));
			}
		}
	}

	/** One bridge up on the way around the mountain, and one between the beaches. */
	private void crossing(int side) {
		int a = (int) Math.ceil(inner), b = (int) Math.ceil(outer), edge = lava + 1;
		piece("High bridge", Job.WAY, 0, 0, -1, -1);
		for (int z = a; z <= b; z++) for (int x = -edge - 2; x <= edge + 2; x++) {
			s.set(x, terrace - 1, z * side, PLANK);
			for (int y = terrace; y < terrace + 3; y++) s.clear(x, y, z * side);
			if (z == b) s.set(x, terrace, z * side, "bamboo_fence");
			if (Math.abs(x) <= edge) s.floor(x, z * side, terrace);
		}
		for (int z : small ? new int[] {13} : large ? r < 62 ? new int[] {36} : new int[] {36, 50} : new int[] {24}) {
			int long_ = small ? 2 : 3, z0 = side > 0 ? z : -z - long_ + 1;
			piece("Bridge", Job.WAY, -edge - 1, z0, edge + 1, z0 + long_ - 1);
			for (int i = 0; i < long_; i++) for (int x = -edge - 1; x <= edge + 1; x++) {
				s.set(x, 0, z0 + i, Math.abs(x) <= edge ? PLANK : "bamboo_stairs[facing=" + (x < 0 ? "east" : "west") + "]");
				s.floor(x, z0 + i, 1);
			}
		}
	}

	/** Up to the way around the mountain, right next to the mouth of the tunnel. */
	private void steps(int sx, int sz) {
		int z0 = tunnel + 1, from = (int) Math.floor(outer) - 1;
		int[] at = put(sx, sz, new int[] {foot, -z0 - 2, terrace, 3});
		piece("Steps", Job.WAY, at);
		for (int x = from; x < foot + terrace; x++) for (int z = -z0 - 2; z <= -z0; z++) {
			int up = Math.min(terrace, terrace - (x - foot));
			for (int y = 0; y < up; y++) put(sx, sz, x, y, z, y < up - 1 || x < foot ? y == up - 1 ? WALK : ROCK : STEP + "[facing=west]");
			for (int y = up; y < up + 4; y++) put(sx, sz, x, y, z, null);
			s.floor(x * sx, z * sz, up);
		}
	}

	/** The way through, and a cave in the middle with a pool of lava on two sides. */
	private void inside() {
		int tall = large ? 4 : 3, cave = tiny ? 0 : small ? 3 : large ? 10 : 6, over = small ? 3 : large ? 7 : 5;
		// Between the steps the rock is cut straight over the mouth, and you can stand on it.
		if (!tiny) for (int side : new int[] {-1, 1}) for (int x = (int) inner; x < foot; x++) for (int z = -tunnel; z <= tunnel; z++) {
			for (int y = 0; y < terrace; y++) s.set(x * side, y, z, y == terrace - 1 ? WALK : ROCK);
			if (x > outer) for (int y = terrace; y < terrace + 3; y++) s.clear(x * side, y, z);
			s.floor(x * side, z, terrace);
		}
		for (int x = -foot - 2; x <= foot + 2; x++) for (int z = -tunnel; z <= tunnel; z++) for (int y = 0; y < tall; y++) if (!s.empty(x, y, z)) s.clear(x, y, z);
		s.disc(foot + 1, (x, z, d) -> {
			if (Math.abs(z) <= tunnel || d <= cave + 0.4) s.floor(x, z, 0);
			if (d > cave + 0.4) return;
			double up = over * Math.sqrt(Math.max(0, 1 - Math.pow(d / (cave + 1.2), 4)));
			for (int y = 0; y < Math.max(tall, Math.round(up)); y++) s.clear(x, y, z);
		});
		// The ground in there is rock, and where it's hot you see it.
		for (int x = -foot; x <= foot; x++) for (int z = -Math.max(tunnel, cave); z <= Math.max(tunnel, cave); z++) if (s.empty(x, 0, z) && far(x, z) < foot) s.set(x, -1, z, WALK);
		if (cave > 0) for (int side : new int[] {-1, 1}) for (int x = -lava; x <= lava; x++) for (int out = 0; out < 3; out++) {
			int z = side * (cave + out);
			s.set(x, -1, z, out < 2 ? LAVA : ROCK);
			s.set(x, -2, z, ROCK);
			for (int y = 0; y < tall; y++) if (out == 1) s.clear(x, y, z);
			else if (out == 2) s.set(x, y, z, HOT);
			if (out > 0) s.set(x, tall, z, ROCK);
		}
		// Timber holds up both ends.
		for (int side : new int[] {-1, 1}) {
			int x = side * (foot - (tiny ? 2 : 1));
			for (int z = -tunnel - 1; z <= tunnel + 1; z++) {
				s.set(x, tall, z, POST + "[axis=z]");
				if (Math.abs(z) == tunnel + 1) for (int y = 0; y < tall; y++) s.set(x, y, z, POST);
			}
			s.light(side * (foot + cave) / 2, 2, 0, 13);
			if (cave > 0) s.light(side * cave * 2 / 3, 2, 0, 15);
		}
		s.light(0, 2, 0, 15);
	}

	// Huts

	/** On stilts, with steps towards the middle, a ladder under it, and a ledge around it under the roof. */
	private void hut(int sx, int sz, int[] hut) {
		int cx = hut[0], cz = hut[1], h = hut[2], up = h < 4 ? 3 : 4, top = up + (h < 4 ? 3 : 4);
		int[] ground = put(sx, sz, new int[] {cx - h - 1, cz - h - 1, h * 2 + 5, h * 2 + 3 + up});
		piece("Hut", Job.BUILDING, ground);
		for (int u = -h - 1; u <= h + 1; u++) for (int v = -h - 1; v <= h + 1; v++) {
			int out = Math.max(Math.abs(u), Math.abs(v)), x = cx + u, z = cz + v;
			boolean corner = Math.abs(u) == h && Math.abs(v) == h, side = out == h;
			put(sx, sz, x, up - 1, z, out > h && Math.abs(u) != Math.abs(v) && (v < h || Math.abs(u) > 2) ? "stripped_bamboo_block[axis=" + (Math.abs(u) > h ? "z" : "x") + "]" : PLANK);
			if (corner) for (int y = 0; y < top; y++) put(sx, sz, x, y, z, POST);
			else if (side) {
				int along = Math.abs(u) == h ? v : u;
				boolean door = v == h && Math.abs(along) <= 1, window = !door && (u == -h ? Math.abs(along) == 2 || h > 4 && Math.abs(along) == 3 : Math.abs(along) <= 1);
				for (int y = up; y < top; y++) {
					if (door && y < up + 3 || window && (y == up + 1 || y == up + 2) && y < top - (h < 4 ? 0 : 1)) continue;
					put(sx, sz, x, y, z, BAMBOO);
				}
			}
		}
		// Hay in layers, each a block further in. The straw lies along the edge.
		for (int i = 0; i <= h + 1; i++) {
			int wide = h + 1 - i, y = top + i;
			for (int u = -wide; u <= wide; u++) for (int v = -wide; v <= wide; v++) {
				int out = Math.max(Math.abs(u), Math.abs(v));
				if (out < wide - 1) continue;
				put(sx, sz, cx + u, y, cz + v, HAY + "[axis=" + (Math.abs(u) == out && Math.abs(u) >= Math.abs(v) ? "z" : "x") + "]");
			}
		}
		// Steps up to the door.
		for (int i = 0; i < up; i++) for (int u = -1; u <= 1; u++) {
			int y = up - 1 - i, z = cz + h + 1 + i;
			put(sx, sz, cx + u, y, z, "bamboo_stairs[facing=north]");
			if (y > 0) put(sx, sz, cx + u, y - 1, z, "bamboo_stairs[facing=south,half=top]");
			s.floor((cx + u) * sx, z * sz, y + 1);
		}
		// A ladder from below, on a post of its own.
		for (int y = 0; y < up; y++) {
			put(sx, sz, cx - h, y, cz, POST);
			put(sx, sz, cx - h + 1, y, cz, "ladder[facing=east]");
		}
		put(sx, sz, cx, top + h - 1, cz, LAMP);
		s.light(cx * sx, up + 2, cz * sz, 11);
		palm((cx + h + (h < 4 ? 2 : 3)) * sx, (cz + 2) * sz, sx, h < 4 ? 6 : 8);
	}

	/** It leans towards the sea. */
	private void palm(int x, int z, int lean, int tall) {
		for (int y = 0; y < tall; y++) s.set(x + (y >= tall / 2 ? lean : 0) + (y >= tall - 2 ? lean : 0), y, z, POST);
		int cx = x + lean * 2;
		for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b));
			boolean straight = a == 0 || b == 0, across = Math.abs(a) == Math.abs(b);
			if (!straight && !across || across && out > 3 || small && out > 3) continue;
			String leaf = "jungle_leaves[persistent=true]";
			s.add(cx + a, tall - (out < 3 ? 0 : out < 4 ? 1 : 2), z + b, leaf);
			if (out == 3) s.add(cx + a, tall, z + b, leaf);
			if (out == 1 && straight) s.add(cx + a, tall + 1, z + b, leaf);
		}
	}

	// Cover and the edge

	/** How high the columns of a rock are, from one end to the other. */
	private static final int[][] TOPS = {{1, 2, 3, 2, 2}, {2, 2, 2, 2, 1}};

	/** Where the lava came up first: a short wall of columns. */
	private void rock(int[] at) {
		piece("Rocks", Job.COVER, at);
		for (int x = at[0]; x < at[0] + at[2]; x++) for (int z = at[1]; z < at[1] + at[3]; z++) {
			int a = Math.max(at[2], at[3]) == at[2] ? x - at[0] : z - at[1], b = at[2] >= at[3] ? z - at[1] : x - at[0], long_ = Math.max(at[2], at[3]), up = long_ < 4 ? 2 : TOPS[b][a];
			for (int y = 0; y < up; y++) s.set(x, y, z, COLUMN);
			s.floor(x, z, up);
		}
	}

	/** Where the boats come in. */
	private void landing(int side) {
		int from = (int) beach - (small ? 1 : 0), to = r + 5, half = small ? 1 : 2;
		piece("Landing stage", Job.EDGE, side * from, -half - 1, side * to, half + 1);
		for (int x = from; x <= to; x++) for (int z = -half; z <= half; z++) s.set(x * side, -1, z, PLANK);
		for (int x = from; x <= to; x += (to - from) / 2) for (int z : new int[] {-half - 1, half + 1}) {
			for (int y = -5; y < 1; y++) s.set(x * side, y, z, POST);
			if (x == to) s.set(x * side, 1, z, "lantern");
		}
	}

	/** Rocks in the sea close the island off. */
	private void stacks() {
		piece("Sea", Job.EDGE, 0, 0, -1, -1);
		int[] up = {5, 9, 7, 4};
		double size = small ? 2 : large ? 3.6 : 2.7;
		for (int i = 0; i < 16; i++) {
			double a = Math.toRadians(24 + (i & 3) * 14 + (i >> 2) * 90), out = r + 1.5 + size / 2;
			int x0 = (int) Math.round(Math.sin(a) * out), z0 = (int) Math.round(-Math.cos(a) * out);
			double tall = up[(i >> 2) % 2 == 0 ? i & 3 : 3 - (i & 3)] * (small ? 0.7 : large ? 1.3 : 1);
			s.around(x0, z0, -1, size + 1, (x, z, d) -> {
				double here = tall * (1 - Math.pow(d / size, 1.6));
				for (int y = -5; y < here + 1.5; y++) s.set(x, y, z, y < here - 1 ? ROCK : COLUMN);
			});
		}
	}
}
