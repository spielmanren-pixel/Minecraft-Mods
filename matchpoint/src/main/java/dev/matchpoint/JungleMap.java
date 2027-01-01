package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * A temple with a face in the middle of the jungle, and the river runs out of its mouth. Everything is there twice, on
 * opposite sides of the water, and there's always a second way to get behind someone: over the rope bridges, through the
 * ferns, or under the temple. It was planned on paper first: see {@link Plan}.
 */
final class JungleMap extends Plan {
	/** The five kinds of block there are here: the ground, walls, corners, treetops, and what's old and precious. */
	private static final String MOSS = "moss_block", STONE = "mossy_stone_bricks", LOG = "jungle_log", LEAF = "jungle_leaves[persistent=true]", COPPER = "oxidized_copper";
	private static final String STEP = "mossy_stone_brick_stairs", SLAB = "mossy_stone_brick_slab", PLANK = "jungle_planks", BARK = "jungle_wood", CUT = "oxidized_cut_copper", LIP = "oxidized_cut_copper_stairs";
	private static final int DEEP = 4;

	private final boolean tiny, small, large;
	private final double edge;
	/** Half the width of the river, of the ways, and of the temple's lowest step. */
	private final int river, path, base;
	/** How many big steps the temple has. Each is three high. */
	private final int steps;

	JungleMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		edge = edge(r);
		river = tiny ? 1 : large ? 3 : 2;
		path = river;
		base = tiny ? 4 : small ? 6 : large ? 13 : 9;
		steps = tiny ? 1 : small ? 2 : large ? 4 : 3;
	}

	private static double edge(int r) {
		return r < 32 ? r - 2 : r - 3.5;
	}

	// Where everything goes: x, z, and how far it goes that way. What's here once stands on the other side as well.

	private static final int TREE = 0, RUIN = 1, TRUNK = 2, FERN = 3;

	private static List<int[]> plan(int r, int what) {
		boolean tiny = r < 22, small = r < 32, large = r >= 56;
		List<int[]> at = new ArrayList<>();
		if (tiny) return at;
		switch (what) {
			case TREE -> {
				at.add(small ? new int[] {11, -12, 6, 6} : large ? new int[] {20, -31, 12, 12} : new int[] {13, -22, 10, 10});
				if (large) at.add(new int[] {42, 9, 10, 10});
			}
			case RUIN -> {
				if (!small) at.add(large ? new int[] {-31, -31, 12, 12} : new int[] {-22, -22, 10, 10});
				if (large) at.add(new int[] {42, -16, 10, 10});
			}
			case TRUNK -> {
				if (small) at.add(new int[] {-5, -17, 2, 5});
				else if (large) at.addAll(List.of(new int[] {-9, -55, 5, 2}, new int[] {-6, -33, 2, 5}, new int[] {-45, 29, 2, 5}, new int[] {-11, 38, 5, 2}, new int[] {-37, 41, 5, 2}));
				else {
					at.addAll(List.of(new int[] {27, -12, 2, 5}, new int[] {7, 22, 2, 5}));
					if (r >= 46) at.addAll(List.of(new int[] {-41, -7, 2, 5}, new int[] {-23, 34, 5, 2}, new int[] {-23, -35, 5, 2}, new int[] {-9, 40, 5, 2}));
				}
			}
			default -> {
				if (small) at.add(new int[] {-16, -8, 4, 5});
				else if (large) at.addAll(List.of(new int[] {-23, 48, 5, 4}, new int[] {-27, -49, 4, 5}, new int[] {-45, -33, 4, 5}, new int[] {-29, -7, 5, 4}, new int[] {-10, 52, 5, 4}));
				else {
					at.addAll(List.of(new int[] {5, -28, 4, 5}, new int[] {22, 5, 5, 4}));
					if (r >= 46) at.addAll(List.of(new int[] {-8, -41, 5, 4}, new int[] {-35, -23, 4, 5}, new int[] {-35, 19, 4, 5}, new int[] {-41, 5, 4, 5}));
				}
			}
		}
		return at;
	}

	/** Nobody starts in the river, and nobody right next to something. */
	static int[][] starts(int radius, int players) {
		List<int[]> taken = new ArrayList<>();
		int river = radius < 22 ? 1 : radius >= 56 ? 3 : 2, far = radius + 2;
		taken.add(new int[] {-river - 1, -far, river * 2 + 3, far * 2});
		for (int what = TREE; what <= FERN; what++) for (int[] at : plan(radius, what)) {
			taken.add(at);
			taken.add(across(at));
		}
		return around(edge(radius) - 3, players, taken);
	}

	/** Does it here, and on the other side. */
	private void both(int what, java.util.function.BiConsumer<Turn, int[]> build) {
		for (int[] at : plan(r, what)) halves(t -> build.accept(t, at));
	}

	private void piece(String name, Job job, Turn t, int[] at) {
		piece(name, job, t.x(at[0], at[1]), t.z(at[0], at[1]), t.x(at[0] + at[2] - 1, at[1] + at[3] - 1), t.z(at[0] + at[2] - 1, at[1] + at[3] - 1));
	}

	@Override
	void draw() {
		s.bottom = -DEEP - 3;
		land(r + 13, (x, z) -> 0, (x, y, z) -> MOSS, (x, y, z) -> "dirt");
		river();
		temple();
		both(TREE, this::tree);
		both(RUIN, this::ruin);
		if (!small) halves(this::bridge);
		both(TRUNK, this::trunk);
		both(FERN, this::ferns);
		wall();
		quarters(this::gate);
		if (!tiny) halves(this::crossing);
	}

	// The ground

	/** Two deep between banks of stone, with a step on both sides so anyone gets out again. */
	private void river() {
		piece("River", Job.WAY, 0, 0, -1, -1);
		int end = r + 1;
		for (int z = -end; z <= end; z++) for (int x = -river - 1; x <= river + 1; x++) {
			boolean bank = Math.abs(x) > river;
			for (int y = -DEEP; y < 0; y++) s.set(x, y, z, bank || y == -DEEP || Math.abs(z) == end ? STONE : "water");
			if (bank) continue;
			s.clear(x, -1, z);
			s.floor(x, z, -1);
			if (Math.abs(x) == river && !tiny && Math.abs(z) < end) {
				s.set(x, -2, z, STEP + "[facing=" + (x > 0 ? "east" : "west") + ",waterlogged=true]");
				s.set(x, -3, z, STONE);
			}
		}
		// Paved ways from the gates on the two other sides to the temple's stairs.
		s.disc(edge + 1, (x, z, d) -> {
			if (Math.abs(z) <= path && Math.abs(x) > base) s.set(x, -1, z, STONE);
		});
	}

	/** Stones in the water, as wide as a way. One can swim through under them. */
	private void crossing(Turn t) {
		piece("Stones", Job.WAY, 0, 0, -1, -1);
		int from = small ? 13 : large ? 44 : 23, long_ = small ? 3 : 4;
		for (int z = from; z < from + long_; z++) for (int x = -river; x <= river; x++) {
			set(t, x, -1, z, SLAB + "[type=top]");
			s.floor(t.x(x, z), t.z(x, z), 0);
		}
	}

	// The temple

	private void temple() {
		int top = base - (steps - 1) * 2, high = steps * 3, reach = top - 1 + high - 1;
		piece("Temple", Job.LANDMARK, -Math.max(base, reach), -base - 1, Math.max(base, reach), base + 1);
		for (int i = 0; i < steps; i++) step(base - i * 2, i * 3);
		head(high);
		// The river goes right through.
		int mouth = large ? 4 : 3;
		for (int z = -base; z <= base; z++) for (int x = -river; x <= river; x++) for (int y = 0; y < mouth; y++) s.clear(x, y, z);
		quarters(t -> {
			if ((t.quarters() & 1) == 1) stairs(t, top - 1, high);
			else face(t, high, mouth);
		});
		for (int z = -base + 3; z <= base - 3; z += 4) s.light(0, 1, z, 9);
		s.heart = high;
		if (tiny) return;
		room(high);
	}

	/** One of its big steps, with logs in the corners and a groove all the way around. */
	private void step(int half, int y0) {
		for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
			int u = half - Math.abs(x), v = half - Math.abs(z), out = Math.min(u, v);
			for (int y = y0; y < y0 + 3; y++) {
				boolean groove = y == y0 + 1 && out == 0 && Math.max(u, v) > 1 && Math.max(u, v) % 4 != 1;
				if (groove) s.clear(x, y, z);
				else s.set(x, y, z, u == 0 && v == 0 ? LOG : STONE);
			}
			s.floor(x, z, y0 + 3);
		}
		// The upper ones have an edge that sticks out, so every step is a line of its own from far away.
		if (y0 > 0) quarters(t -> {
			for (int x = -half - 1; x <= half + 1; x++) set(t, x, y0 + 2, -half - 1, STEP, "south", ",half=top");
		});
	}

	/** Where the face is, the temple is one straight wall up to the top. */
	private void head(int high) {
		if (tiny) return;
		int half = river + 3;
		for (int x = -half; x <= half; x++) for (int z = -base; z <= base; z++) {
			for (int y = 0; y < high; y++) s.set(x, y, z, Math.abs(x) == half && Math.abs(z) == base ? LOG : STONE);
			s.floor(x, z, high);
		}
	}

	/** Two eyes, a nose, and a mouth with teeth the river comes out of. */
	private void face(Turn t, int high, int mouth) {
		int front = -base, wide = river + 1;
		// The lip, and three teeth in it.
		for (int x = -wide; x <= wide; x++) {
			set(t, x, mouth, front, CUT);
			set(t, x, mouth, front - 1, LIP, "south", ",half=top");
		}
		for (int x = -river; x <= river; x += river == 1 ? 2 : river) set(t, x, mouth - 1, front, "oxidized_cut_copper_slab[type=top]");
		if (tiny) return;
		int eye = river + 1, y0 = mouth + (small ? 1 : 2);
		for (int side : new int[] {-1, 1}) {
			// An eye is a dark hole in a ring of copper.
			for (int u = -1; u <= 1; u++) for (int v = -1; v <= 1; v++) if (y0 + v > mouth && y0 + v < high) set(t, side * (eye + (large ? 1 : 0)) + u, y0 + v, front, u == 0 && v == 0 ? "black_concrete" : COPPER);
			set(t, side * (eye + (large ? 1 : 0)), y0 + 2 < high ? y0 + 2 : y0 + 1, front - 1, STEP, "south", ",half=top");
		}
		for (int y = mouth + 1; y <= (small ? y0 : y0 + 1); y++) set(t, 0, y, front - 1, y == (small ? y0 : y0 + 1) ? LIP + "[facing=" + t.side("south") + "]" : CUT);
		for (int side : new int[] {-1, 1}) set(t, side, mouth + 1, front - 1, LIP, side < 0 ? "east" : "west", "");
		// A brow over all of it.
		int half = river + 3;
		for (int x = -half; x <= half; x++) set(t, x, high, front, SLAB);
	}

	/** Up to the top without a jump, cut into the steps. */
	private void stairs(Turn t, int first, int high) {
		for (int i = 0; i < high; i++) {
			int z = -(first + high - 1 - i);
			for (int x = -path; x <= path; x++) {
				for (int y = 0; y < i; y++) set(t, x, y, z, STONE);
				set(t, x, i, z, STEP, "south", "");
				for (int y = i + 1; y < high; y++) s.clear(t.x(x, z), y, t.z(x, z));
				s.floor(t.x(x, z), t.z(x, z), i + 1);
			}
		}
	}

	/** A room with a door on both sides of the stairs, and a tall comb with a copper heart on its roof. You see it from everywhere. */
	private void room(int y0) {
		int half = large ? 4 : small ? 1 : 2, roof = y0 + (small ? 3 : 4), top = small ? 17 : large ? 32 : 22;
		for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
			boolean corner = Math.abs(x) == half && Math.abs(z) == half, rim = Math.abs(x) == half || Math.abs(z) == half, door = Math.abs(z) < half && Math.abs(z) <= 1 && Math.abs(x) == half, window = x == 0 && Math.abs(z) == half;
			for (int y = y0; y < roof; y++) {
				if (corner) s.set(x, y, z, LOG);
				else if (small) continue;
				else if (rim && !(door && y < y0 + 3) && !(window && y == y0 + 1)) s.set(x, y, z, STONE);
			}
			s.set(x, roof, z, CUT);
		}
		quarters(t -> {
			for (int x = -half - 1; x <= half + 1; x++) set(t, x, roof, -half - 1, LIP, "south", ",half=top");
		});
		s.light(0, y0 + 2, 0, 12);
		// The comb is widest where the face looks.
		int wide = large ? 3 : small ? 1 : 2, thick = large ? 2 : small ? 0 : 1, cap = large ? 3 : 2;
		for (int y = roof + 1; y < top; y++) for (int x = -wide; x <= wide; x++) for (int z = -thick; z <= thick; z++) {
			boolean heart = Math.abs(x) < wide && y > roof + 1 && y < top - cap - 1, front = Math.abs(z) == thick;
			if (y >= top - cap) {
				int in = y - top + cap;
				if (Math.abs(x) <= wide - in) s.set(x, y, z, CUT);
			} else if (heart && front && thick > 0) continue;
			else s.set(x, y, z, heart ? COPPER : STONE);
		}
	}

	// Trees

	/** A lookout around a giant tree. A ladder on each side of the trunk goes up to it, and the bridge ends here. */
	private void tree(Turn t, int[] at) {
		piece("Lookout tree", Job.BUILDING, t, at);
		int x0 = at[0], z0 = at[1], w = at[2], deck = small ? 6 : 7, thick = small ? 2 : large && w > 10 ? 6 : 4, in = (w - thick) / 2, up = small ? 11 : large && w > 10 ? 18 : 14;
		for (int x = 0; x < thick; x++) for (int z = 0; z < thick; z++) {
			boolean corner = thick > 4 && (x == 0 || x == thick - 1) && (z == 0 || z == thick - 1);
			for (int y = -1; y < up; y++) if (!corner || y < 2) set(t, x0 + in + x, y, z0 + in + z, LOG);
		}
		// Roots, two blocks high next to the trunk.
		if (!small) for (int i = 0; i < 4; i++) for (int side : new int[] {0, thick - 1}) {
			int x = i == 0 ? side : i == 1 ? thick : i == 2 ? side : -1, z = i == 0 ? -1 : i == 1 ? side : i == 2 ? thick : side;
			set(t, x0 + in + x, 0, z0 + in + z, BARK);
			if ((i + (side == 0 ? 0 : 1)) % 2 == 0) set(t, x0 + in + x, 1, z0 + in + z, BARK);
		}
		for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
			int u = Math.min(x, w - 1 - x), v = Math.min(z, w - 1 - z), out = Math.min(u, v);
			boolean trunk = x >= in && x < in + thick && z >= in && z < in + thick;
			if (trunk) continue;
			set(t, x0 + x, deck, z0 + z, out > 0 ? PLANK : u == 0 && v == 0 ? LOG : "jungle_log[axis=" + (u == 0 ? turned(t, "z") : turned(t, "x")) + "]");
			boolean lands = lands(x0 + x, z0 + z);
			if (out == 0 && !lands) set(t, x0 + x, deck + 1, z0 + z, "jungle_fence");
			// Beams under it, out from the trunk.
			if (!small && out > 0 && (x == in || x == in + thick - 1 || z == in || z == in + thick - 1) && Math.min(Math.abs(x - in - (thick - 1) / 2.0), Math.abs(z - in - (thick - 1) / 2.0)) < thick) set(t, x0 + x, deck - 1, z0 + z, "jungle_slab[type=top]");
		}
		ladder(t, x0 + in - 1, z0 + in + thick / 2, deck, "west");
		ladder(t, x0 + in + thick, z0 + in + thick / 2 - 1, deck, "east");
		s.light(t.x(x0 + 1, z0 + 1), deck + 3, t.z(x0 + 1, z0 + 1), 9);
		s.light(t.x(x0 + 1, z0 + 1), 3, t.z(x0 + 1, z0 + 1), 9);
		crown(t.x(x0, z0) + (t.x(x0 + w - 1, z0) - t.x(x0, z0)) / 2.0, t.z(x0, z0) + (t.z(x0, z0 + w - 1) - t.z(x0, z0)) / 2.0, up, thick);
	}

	private static String turned(Turn t, String axis) {
		return (t.quarters() & 1) == 0 ? axis : axis.equals("x") ? "z" : "x";
	}

	private void ladder(Turn t, int x, int z, int top, String facing) {
		for (int y = 0; y <= top; y++) set(t, x, y, z, "ladder", facing, "");
		s.clear(t.x(x, z), top + 1, t.z(x, z));
	}

	/** A wide, flat treetop in a few layers, on four thick branches. */
	private void crown(double cx, double cz, int up, int thick) {
		double[] wide = small ? new double[] {4.5, 5.5, 5, 3.5, 2} : thick > 4 ? new double[] {7.5, 10, 11.5, 12, 11.5, 10, 8, 5.5, 3} : new double[] {6.5, 8.5, 9.6, 10, 9, 7.5, 5.5, 3};
		int from = up - (small ? 2 : 3), n = (int) Math.ceil(wide[wide.length / 2]) + 3;
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4, long_ = wide[1] - 2;
			for (double q = thick / 2.0; q < long_; q += 0.5) s.set((int) Math.round(cx + Math.cos(a) * q), from + 1 + (int) Math.round((q - thick / 2.0) * 0.45), (int) Math.round(cz + Math.sin(a) * q), BARK);
		}
		for (int i = 0; i < wide.length; i++) for (int x = (int) cx - n; x <= cx + n; x++) for (int z = (int) cz - n; z <= cz + n; z++) {
			double d = Math.hypot(x - cx, z - cz) + (s.noise(x, z, 3.2, 60 + i / 2) - 0.5) * 2.4;
			// Hollow from below, so there's air over everyone's head.
			if (d > wide[i] || i == 0 && d < wide[0] - 2.6 || !s.empty(x, from + i, z)) continue;
			s.set(x, from + i, z, LEAF);
		}
	}

	// Ruins

	/** Four walls with two wide doors, a flat roof to stand on, and one corner of the tower it used to be. */
	private void ruin(Turn t, int[] at) {
		piece("Ruin", Job.BUILDING, t, at);
		int x0 = at[0], z0 = at[1], w = at[2], last = w - 1, roof = 7;
		// The doors are on the two sides that look to the middle.
		boolean east = x0 < 0;
		for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
			int u = Math.min(x, last - x), v = Math.min(z, last - z), out = Math.min(u, v), along = Math.max(u, v);
			boolean corner = u == 0 && v == 0;
			set(t, x0 + x, -1, z0 + z, STONE);
			set(t, x0 + x, roof, z0 + z, STONE);
			if (out == 0) for (int y = 0; y < roof; y++) {
				boolean door = along >= 3 && (east ? x == last || z == last : x == 0 || z == last), window = !door && along >= 3 && along <= 4 && y >= 2 && y < 4;
				if (door && y < 4 || window) continue;
				boolean groove = y == 5 && along > 1;
				if (groove) set(t, x0 + x, y, z0 + z, STEP, u == 0 ? x == 0 ? "east" : "west" : z == 0 ? "south" : "north", ",half=top");
				else set(t, x0 + x, y, z0 + z, corner ? LOG : door && y == 4 ? CUT : STONE);
			}
			s.floor(t.x(x0 + x, z0 + z), t.z(x0 + x, z0 + z), 0);
			if (out > 0) continue;
			if (lands(x0 + x, z0 + z)) continue;
			// What's left of the walls above: two blocks, a gap of two, and so on.
			if (corner || along % 4 == 1) set(t, x0 + x, roof + 1, z0 + z, STONE);
			else if (along % 4 == 2) set(t, x0 + x, roof + 1, z0 + z, SLAB);
		}
		// The corner that's furthest from the middle still stands, and steps down on both sides.
		int cx = east ? 0 : last;
		for (int i = 0; i < 5; i++) for (int side = 0; side < 2; side++) {
			int x = side == 0 ? cx == 0 ? i : cx - i : cx, z = side == 0 ? 0 : i;
			int top = roof + 5 - i;
			for (int y = roof + 1; y <= top; y++) set(t, x0 + x, y, z0 + z, i == 0 ? LOG : STONE);
			if (i > 0) set(t, x0 + x, top + 1, z0 + z, SLAB);
		}
		int lx = cx == 0 ? 1 : cx - 1;
		for (int y = 0; y <= roof; y++) set(t, x0 + lx, y, z0 + 1, "ladder", "south", "");
		s.clear(t.x(x0 + lx, z0 + 1), roof + 1, t.z(x0 + lx, z0 + 1));
		s.light(t.x(x0 + w / 2, z0 + w / 2), 4, t.z(x0 + w / 2, z0 + w / 2), 11);
	}

	// Bridges

	/** How wide the bridge is, and where it ends: x to the side, and z. */
	private int[] span() {
		return large ? new int[] {19, -27, -24} : new int[] {12, -19, -17};
	}

	/** Whether the bridge arrives here, so nothing stands in its way. */
	private boolean lands(int x, int z) {
		if (small) return false;
		int[] span = span();
		return Math.abs(x) == span[0] + 1 && z >= span[1] && z <= span[2];
	}

	/** Planks from a tree to a ruin, high over the river. They hang a little lower in the middle. */
	private void bridge(Turn t) {
		int[] span = span();
		piece("Rope bridge", Job.WAY, 0, 0, -1, -1);
		for (int x = -span[0]; x <= span[0]; x++) {
			int half = hang(x, span[0]), y = (half - 1) / 2, rail = half / 2;
			String plank = "jungle_slab[type=" + (half % 2 == 0 ? "top" : "bottom") + "]";
			for (int z = span[1]; z <= span[2]; z++) set(t, x, y, z, plank);
			for (int z : new int[] {span[1] - 1, span[2] + 1}) {
				set(t, x, rail, z, "jungle_fence");
				// The rope has no gap where the bridge gets higher.
				if (hang(Math.abs(x) + 1, span[0]) / 2 > rail) set(t, x, rail + 1, z, "jungle_fence");
			}
		}
	}

	/** How high the bridge is there, in half blocks. */
	private int hang(int x, int end) {
		double at = Math.abs(x) / (end + 1.0);
		return 16 - (int) Math.round((1 - at * at) * (large ? 4 : 2.4));
	}

	// Cover

	/** A tree that fell, five long and two high. */
	private void trunk(Turn t, int[] at) {
		piece("Fallen trunk", Job.COVER, t, at);
		String axis = turned(t, at[2] > at[3] ? "x" : "z");
		for (int x = 0; x < at[2]; x++) for (int z = 0; z < at[3]; z++) for (int y = 0; y < 2; y++) set(t, at[0] + x, y, at[1] + z, LOG + "[axis=" + axis + "]");
	}

	/** Taller than a person, and nobody sees who's in there. */
	private void ferns(Turn t, int[] at) {
		piece("Ferns", Job.COVER, t, at);
		for (int x = 0; x < at[2]; x++) for (int z = 0; z < at[3]; z++) s.tall(t.x(at[0] + x, at[1] + z), 0, t.z(at[0] + x, at[1] + z), "large_fern");
	}

	// The edge

	/** The ways in: two for people, and two for the river. */
	private void gate(Turn t) {
		int from = (int) Math.floor(edge) - 1, back = r + 1, half = river + 1;
		piece("Gate", Job.WAY, t.x(-half, -back), t.z(-half, -back), t.x(half, -from), t.z(half, -from));
		boolean water = (t.quarters() & 1) == 0;
		for (int z = from; z <= back + 1; z++) for (int x = -half; x <= half; x++) {
			if (z < edge) continue;
			boolean side = Math.abs(x) == half, front = z <= edge + 1;
			for (int y = 0; y < 6; y++) {
				if (side) set(t, x, y, -z, front ? LOG : STONE);
				else if (y == 5) set(t, x, y, -z, front ? CUT : STONE);
				else if (z > back) set(t, x, y, -z, STONE);
				else s.clear(t.x(x, -z), y, t.z(x, -z));
			}
			if (!side && Math.abs(x) == half - 1 && front) set(t, x, 4, -z, LIP, x < 0 ? "west" : "east", ",half=top");
			if (!water) {
				set(t, x, -1, -z, STONE);
				if (!side) s.floor(t.x(x, -z), t.z(x, -z), 0);
			}
		}
		if (water) for (int x = -river; x <= river; x++) for (int y = -3; y < 0; y++) if (y == -1) set(t, x, y, -back - 1, STONE);
		s.light(t.x(0, -back + 1), 3, t.z(0, -back + 1), 8);
	}

	/** An old wall with trees growing over it, so all you see behind it is more jungle. */
	private void wall() {
		piece("Wall with trees", Job.EDGE, 0, 0, -1, -1);
		int high = small ? 8 : large ? 13 : 11, posts = 8 * (int) Math.round(Math.TAU * edge / 11 / 8);
		s.ring(edge - 2, r + 13, (x, z, d) -> {
			double in = d - edge;
			double crown = high + 1.5 + s.noise(x, z, 7, 71) * (small ? 4 : 7) + Math.min(3, Math.max(0, in - 3) * 0.6);
			if (in <= 0) {
				// The branches reach a little over the edge.
				if (s.noise(x, z, 4, 72) > 0.52 + -in * 0.12) for (int y = high; y < crown - 2; y++) s.set(x, y, z, LEAF);
				return;
			}
			boolean post = Sketch.beside(x, z, posts, Math.PI / posts) < 1.1;
			if (in <= 2.4) {
				for (int y = -2; y < high; y++) {
					// Two grooves go all the way around, between posts that stick out.
					boolean groove = in <= 1.05 && !post && (y == 3 || y == 7);
					if (!groove) s.set(x, y, z, post && in <= 1.45 ? LOG : STONE);
				}
			} else for (int y = -2; y < high; y++) s.set(x, y, z, in < 4 ? STONE : "dirt");
			for (int y = high; y < Math.max(high + 2, crown); y++) s.set(x, y, z, LEAF);
			s.floor(x, z, high);
			// Here and there leaves hang down over the wall.
			if (in <= 1.05 && !post && s.noise(x, z, 3, 73) > 0.54) for (int y = high - 1; y > high - 2 - s.noise(x, z, 2, 74) * 6; y--) s.set(x, y, z, LEAF);
		});
	}
}
