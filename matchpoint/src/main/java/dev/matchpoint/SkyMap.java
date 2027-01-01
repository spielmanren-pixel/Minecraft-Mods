package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Islands in the sky, and nothing below them. A white ring with a crystal stands on the one in the middle. Everyone
 * starts higher up, next to a house on an island of its own, and every bridge leads down. It was planned on paper
 * first: see {@link Plan}.
 */
final class SkyMap extends Plan {
	/** The five kinds of block there are here: the ground, white stone, birch, roofs, and crystal. */
	private static final String GRASS = "grass_block", WHITE = "calcite", PLANK = "birch_planks", ROOF = "prismarine_bricks", CRYSTAL = "amethyst_block";
	private static final String BEAM = "stripped_birch_log", TILE = "prismarine_brick_stairs", GLASS = "light_blue_stained_glass", LAMP = "lantern[hanging=true]";

	/** An island: where its middle is, how far it reaches, how high it lies, and how far its rock hangs down. */
	private record Isle(int x, int z, double size, int y, int deep) {
		double off(double px, double pz) {
			double d = far(px - x, pz - z);
			return d - size - 0.35 * Math.sin(3 * Math.atan2(pz - z, px - x) + x + z * 0.5);
		}
	}

	private final boolean tiny, small, large;
	private final List<Isle> isles = new ArrayList<>();
	private final Isle middle;
	/** How far out the small islands are, and how high they lie. */
	private final int near, step;

	SkyMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		near = tiny ? 0 : small ? 15 : large ? 27 : 21;
		int low = tiny ? -1 : small ? -2 : large ? -3 : -4;
		step = large ? low : low - 1;
		middle = new Isle(0, 0, tiny ? 6.2 : small ? 7.4 : large ? 16 : 11.4, low, tiny ? 7 : small ? 9 : large ? 18 : 14);
		isles.add(middle);
		if (!tiny) quarters(t -> isles.add(new Isle(t.x(0, -near), t.z(0, -near), small ? 3.2 : large ? 5.5 : 4.6, step, small ? 4 : 6)));
		for (int[] at : homes(r)) isles.add(new Isle(at[0], at[1], at[2] / 10.0, 0, tiny ? 5 : small ? 7 : 10));
		s.lay = (x, z) -> {
			Isle on = on(x, z);
			return on == null ? -60 : on.y;
		};
	}

	/** The islands where everyone starts, one after the other around the middle: x, z, and ten times how far they reach. */
	private static List<int[]> homes(int r) {
		List<int[]> at = new ArrayList<>();
		int off = r < 22 ? 9 : r < 32 ? 14 : r < 56 ? 23 : 33, size = r < 22 ? 32 : r < 32 ? 56 : r < 56 ? 88 : 90;
		quarters(t -> {
			at.add(new int[] {t.x(off, -off), t.z(off, -off), size});
			if (r >= 56) at.add(new int[] {t.x(49, 0), t.z(49, 0), size});
		});
		return at;
	}

	/** The places around a house, as if the middle was down on the left. The first ones are as far apart as they get. */
	private static final int[][] SLOTS = {{-6, 0}, {6, 0}, {0, 6}, {0, -6}, {-5, 5}, {5, 5}, {-5, -5}, {5, -5}};

	static int[][] starts(int radius, int players) {
		List<int[]> homes = homes(radius);
		int n = homes.size();
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) {
			int island = i * n / players, first = (island * players + n - 1) / n, next = ((island + 1) * players + n - 1) / n, many = next - first;
			int[] home = homes.get(island), slot = many == 1 ? SLOTS[4] : SLOTS[(i - first) % SLOTS.length];
			double scale = radius < 22 ? many == 1 ? 0 : 0.34 : radius < 32 ? 0.67 : 1;
			int sx = home[0] >= 0 ? 1 : -1, sz = home[1] <= 0 ? 1 : -1;
			starts[i] = new int[] {home[0] + (int) Math.round(slot[0] * scale) * sx, home[1] + (int) Math.round(slot[1] * scale) * sz};
		}
		return starts;
	}

	/** The island that's here, or null where there's only sky. */
	private Isle on(int x, int z) {
		for (Isle i : isles) if (i.off(x, z) <= 0) return i;
		return null;
	}

	@Override
	void draw() {
		s.bottom = -30;
		for (Isle i : isles) isle(i);
		if (!tiny) cave();
		ring();
		if (!small) corners((t, flip) -> wall("Low wall", turned(t, flip, large ? new int[] {7, -9, 5, 2} : new int[] {5, -7, 4, 2})));
		if (!tiny) quarters(t -> wall("Wall", turned(t, false, new int[] {small ? -1 : -2, -near - (small ? 0 : 1), small ? 3 : 5, small ? 1 : 2})));
		bridges();
		if (!tiny) for (int i = 0; i < homes(r).size(); i++) house(isles.get(5 + i));
		clouds(6, r * 0.45, r * 1.05, -22);
	}

	// The islands

	private void isle(Isle i) {
		int reach = (int) Math.ceil(i.size) + 2;
		for (int x = i.x - reach; x <= i.x + reach; x++) for (int z = i.z - reach; z <= i.z + reach; z++) {
			double off = i.off(x, z);
			if (off > 0) continue;
			double t = Sketch.clamp(1 + off / i.size, 0, 1);
			int down = (int) Math.round(1 + i.deep * (1 - Math.pow(t, 2.2)) + s.noise(x, z, 2.5, 31) * 1.6 * (1 - t * 0.6));
			for (int k = 0; k < Math.max(2, down); k++) s.set(x, i.y - 1 - k, z, k == 0 ? GRASS : k < 3 ? "dirt" : "stone");
			s.floor(x, z, i.y);
		}
	}

	/** Under the island in the middle, with a ladder on two sides. */
	private void cave() {
		int floor = middle.y - 5;
		double size = small ? 4.6 : large ? 11.8 : 8.2;
		int lx = small ? 2 : 4, lz = small ? 5 : large ? 12 : 8;
		for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
			double d = far(x, z);
			boolean shaft = Math.abs(x) == lx && Math.abs(z) == lz && x * z < 0;
			if (d > size + 2.2 || on(x, z) != middle) continue;
			for (int y = floor - 2; y < middle.y - 1; y++) if (!s.solid(x, y, z)) s.set(x, y, z, "stone");
			if (d > size && !shaft) continue;
			if (!shaft) for (int y = floor; y < floor + 3; y++) s.clear(x, y, z);
			s.set(x, floor - 1, z, WHITE);
		}
		halves(t -> {
			set(t, lx, floor - 1, -lz, WHITE);
			for (int y = floor - 1; y < middle.y; y++) for (int k = -1; k <= 1; k++) set(t, lx + k, y, -lz - 1, y == middle.y - 1 ? GRASS : "stone");
			for (int y = floor; y < middle.y; y++) set(t, lx, y, -lz, "ladder", "south", "");
		});
		// The crystal's roots come through the ceiling.
		int thick = small ? 0 : 1;
		for (int x = -thick; x <= thick; x++) for (int z = -thick; z <= thick; z++) if (Math.abs(x) + Math.abs(z) <= thick) for (int y = floor - 1; y < floor + 3; y++) s.set(x, y, z, CRYSTAL);
		quarters(t -> s.light(t.x(0, -(int) (size * 0.55)), floor + 1, t.z(0, -(int) (size * 0.55)), 13));
	}

	// The middle

	/** You see it from everywhere: a white circle on a step, and the crystal floats in it. */
	private void ring() {
		double size = tiny ? 4.6 : small ? 5.3 : large ? 11.3 : 8.3, thick = tiny ? 1.4 : small ? 1.5 : large ? 2.9 : 2.1;
		int y0 = middle.y, deep = tiny ? 0 : large ? 2 : 1, foot = tiny ? 3 : small ? 4 : large ? 9 : 6, mid = (int) Math.ceil(size), reach = (int) Math.ceil(size);
		piece("Ring with the crystal", Job.LANDMARK, -reach, -deep - 1, reach, deep + 1);
		for (int x = -foot; x <= foot; x++) for (int z = -deep - 1; z <= deep + 1; z++) {
			boolean side = Math.abs(z) == deep + 1;
			s.set(x, y0, z, side || Math.abs(x) == foot ? "smooth_quartz_stairs[facing=" + (side ? z < 0 ? "south" : "north" : x < 0 ? "east" : "west") + "]" : WHITE);
			s.floor(x, z, y0 + 1);
		}
		for (int x = -reach; x <= reach; x++) for (int y = -reach; y <= reach; y++) {
			double d = far(x, y);
			if (d > size || d <= size - thick || y0 + mid + y < y0) continue;
			for (int z = -deep; z <= deep; z++) s.set(x, y0 + mid + y, z, WHITE);
		}
		// Twice as high as it's wide, with edges all around.
		double high = (size - thick) * 0.72, wide = high * 0.56;
		for (int x = -reach; x <= reach; x++) for (int y = -reach; y <= reach; y++) for (int z = -3; z <= 3; z++) {
			if (Math.abs(x) / wide + Math.abs(y) / high * 0.9 + Math.abs(z) / (wide * 0.8) <= 1.12) s.set(x, y0 + mid + y, z, CRYSTAL);
		}
		for (int side : new int[] {-1, 1}) s.light(0, y0 + mid, side * (deep + 2), 14);
		s.heart = y0;
	}

	// Ways

	private void bridges() {
		if (tiny) {
			for (Isle home : isles) if (home.y == 0) bridge("Bridge", home, middle, 0, 0, 0);
			return;
		}
		for (int i = 1; i < 5; i++) bridge("Bridge", isles.get(i), middle, 0, 0, 0);
		for (int i = 5; i < isles.size(); i++) {
			Isle home = isles.get(i);
			if (home.x == 0 || home.z == 0) {
				// The ones further out on the axes lead straight in, and to their neighbors on both sides.
				for (int j = 1; j < 5; j++) if (isles.get(j).x * home.x + isles.get(j).z * home.z > 0) bridge("Rope bridge", home, isles.get(j), 0, 0, 0);
				for (int j = 5; j < isles.size(); j++) {
					Isle other = isles.get(j);
					if (other.x != 0 && other.z != 0 && other.x * home.x + other.z * home.z > 0) bridge("Rope bridge", home, other, 0, 0, 1);
				}
				continue;
			}
			// A bit to the side, so it's straight.
			int sx = home.x > 0 ? 1 : -1, sz = home.z > 0 ? 1 : -1, line = (near + Math.abs(home.x)) / 2;
			for (int j = 1; j < 5; j++) {
				Isle to = isles.get(j);
				if (to.x == 0 && to.z * sz > 0) bridge("Rope bridge", home, to, 0, line * sz, 0.5);
				if (to.z == 0 && to.x * sx > 0) bridge("Rope bridge", home, to, line * sx, 0, 0.5);
			}
		}
	}

	/**
	 * Three wide, from the edge of one island to the edge of another, in steps of half a block.
	 *
	 * @param lineX where it runs, if it's straight and not from middle to middle, and the same for lineZ
	 */
	private void bridge(String name, Isle from, Isle to, int lineX, int lineZ, double sag) {
		double ax = lineX != 0 ? lineX : from.x, az = lineZ != 0 ? lineZ : from.z, bx = lineX != 0 ? lineX : to.x, bz = lineZ != 0 ? lineZ : to.z, long_ = far(bx - ax, bz - az), k0 = 0, k1 = 1;
		while (from.off(ax + (bx - ax) * k0, az + (bz - az) * k0) <= 0.3) k0 += 0.005;
		while (to.off(ax + (bx - ax) * k1, az + (bz - az) * k1) <= 0.3) k1 -= 0.005;
		int x0 = (int) Math.round(Math.min(ax + (bx - ax) * k0, ax + (bx - ax) * k1)) - 2, x1 = (int) Math.round(Math.max(ax + (bx - ax) * k0, ax + (bx - ax) * k1)) + 2, z0 = (int) Math.round(Math.min(az + (bz - az) * k0, az + (bz - az) * k1)) - 2, z1 = (int) Math.round(Math.max(az + (bz - az) * k0, az + (bz - az) * k1)) + 2;
		piece(name, Job.WAY, x0, z0, x1, z1);
		for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
			double k = ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / (long_ * long_), d = far(x - ax - (bx - ax) * k, z - az - (bz - az) * k);
			if (d > 1.25 || k < k0 - 2 / long_ || k > k1 + 2 / long_ || on(x, z) != null) continue;
			double t = Sketch.clamp((k - k0) / (k1 - k0), 0, 1), high = Math.round((Forms.mix(from.y, to.y, t) - sag * Math.sin(Math.PI * t)) * 2) / 2.0;
			int y = (int) Math.floor(high);
			if (high > y) s.set(x, y, z, "birch_slab");
			else s.set(x, y - 1, z, "birch_slab[type=top]");
			s.floor(x, z, y);
		}
		if (!name.startsWith("Rope")) return;
		// The ropes hang on two posts at the upper end, and on both where a house is at the other one, too.
		for (int end = 0; end < (to.y == 0 ? 2 : 1); end++) {
			double k = end == 0 ? k0 - 1.2 / long_ : k1 + 1.2 / long_;
			Isle on = end == 0 ? from : to;
			int[][] at = new int[2][];
			boolean fits = true;
			for (int i = 0; i < 2; i++) {
				int side = i * 2 - 1, x = (int) Math.round(ax + (bx - ax) * k - (bz - az) / long_ * side * 2), z = (int) Math.round(az + (bz - az) * k + (bx - ax) / long_ * side * 2);
				at[i] = new int[] {x, z};
				// Not where they'd be in the way next to the house.
				fits &= on(x, z) == on && Math.max(Math.abs(x - on.x), Math.abs(z - on.z)) > (small ? 5 : 7);
			}
			if (fits) for (int[] post : at) {
				s.set(post[0], on.y, post[1], BEAM);
				s.set(post[0], on.y + 1, post[1], "birch_slab");
			}
		}
	}

	// Cover

	private void wall(String name, int[] at) {
		piece(name, Job.COVER, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
		for (int x = at[0]; x < at[0] + at[2]; x++) for (int z = at[1]; z < at[1] + at[3]; z++) {
			int y = s.floor(x, z);
			for (int k = 0; k < 2; k++) s.set(x, y + k, z, WHITE);
		}
	}

	// Houses

	/** Two doors look at the bridges. A ladder goes up to the second floor, and its windows are open. */
	private void house(Isle on) {
		int h = small ? 2 : 4, sx = on.x >= 0 ? 1 : -1, sz = on.z <= 0 ? 1 : -1, second = 4, top = small ? 4 : 8;
		piece("House", Job.BUILDING, on.x - h - (small ? 1 : 2), on.z - h - (small ? 1 : 2), on.x + h + (small ? 1 : 2), on.z + h + (small ? 1 : 2));
		for (int u = -h; u <= h; u++) for (int v = -h; v <= h; v++) {
			boolean side = Math.abs(u) == h, front = Math.abs(v) == h;
			int x = on.x + u * sx, z = on.z + v * sz, along = side ? v : u;
			s.set(x, -1, z, PLANK);
			for (int y = 0; y <= top; y++) {
				String block = null;
				boolean beam = y == top || !small && y == second;
				if (side && front) block = BEAM;
				else if (side || front) block = beam ? BEAM + "[axis=" + (side ? "z" : "x") + "]" : WHITE;
				else if (!small && y == second) block = PLANK;
				if (block == null) continue;
				boolean door = (u == -h || v == h) && Math.abs(along) <= (small ? 0 : 1) && y < 3, high = !small && y > second && Math.abs(along) <= 1 && y < top && y > second + 1;
				boolean glass = !small && Math.abs(along) == 2 + 0 && y > 0 && y < 3 && !(u == -h || v == h) || small && along == 0 && y > 0 && y < 3;
				if (!(side && front) && (door || high)) continue;
				s.set(x, y, z, !(side && front) && glass ? GLASS : block);
			}
			if (small && (u == -h || v == h) && along == 0 && !(side && front)) for (int y = 0; y < 3; y++) s.clear(x, y, z);
		}
		int y = top + 1;
		for (int i = h + 1; i > 0; i--, y++) for (int a = -i; a <= i; a++) for (int b = -i; b <= i; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b));
			if (out == i) s.set(on.x + a, y, on.z + b, TILE + "[facing=" + (Math.abs(a) == i ? a < 0 ? "east" : "west" : b < 0 ? "south" : "north") + "]");
			else if (out == i - 1) s.set(on.x + a, y, on.z + b, ROOF);
		}
		s.set(on.x, y, on.z, ROOF);
		if (!small) {
			// In the corner that's furthest from both doors.
			for (int k = 0; k <= second; k++) s.set(on.x + (h - 1) * sx, k, on.z - (h - 1) * sz, "ladder[facing=" + (sx > 0 ? "west" : "east") + "]");
			s.set(on.x, second - 1, on.z, LAMP);
			s.light(on.x, second + 2, on.z, 12);
		}
		s.light(on.x, 2, on.z, 12);
		if (!small) birch(on.x + 6 * sx, on.z - 4 * sz);
	}

	private void birch(int x, int z) {
		if (s.toStart(x, z) < 3 || on(x, z) == null) return;
		for (int y = 0; y < 7; y++) s.set(x, y, z, "birch_log");
		for (int y = 4; y < 8; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
			int out = Math.max(Math.abs(a), Math.abs(b)), sum = Math.abs(a) + Math.abs(b);
			if (y > 5 ? sum < 2 || y == 6 && out < 2 : sum < 4) s.add(x + a, y, z + b, "birch_leaves[persistent=true]");
		}
	}
}
