package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * A castle with a camp around it. There are two rings to fight in: the yard around the keep, and the field outside of
 * the wall. Through the gates, over the rubble where the wall broke, up a siege tower or up a ladder in a corner tower,
 * everyone gets from one to the other. It was planned on paper first: see {@link Plan}.
 */
final class CastleMap extends Plan {
	/** The five kinds of block there are here: the ground, walls, roofs, timber, and the colors of whoever lives here. */
	private static final String GRASS = "grass_block", STONE = "stone_bricks", SLATE = "deepslate_tiles", PLANK = "spruce_planks", RED = "red_wool";
	private static final String STAIR = "stone_brick_stairs", TILE = "deepslate_tile_stairs", LOG = "spruce_log", BEAM = "stripped_spruce_log", RUBBLE = "cobblestone", LAMP = "lantern[hanging=true]";

	private final boolean tiny, small, large;
	/** Where the field ends. */
	private final double field;
	/** Half of the keep, and how high the walk around its top is. */
	private final int keep, high;
	/** How far away the walk on the wall is, how high it is, half of a corner tower, and how high that is. */
	private final int wall, walk, tower, tall;
	/** Half of a gatehouse, and of the hole in the wall. */
	private final int gate, hole;

	CastleMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		field = field(r);
		keep = small ? 3 : large ? 7 : 5;
		high = tiny ? 6 : small ? 9 : large ? 19 : 14;
		wall = wall(r);
		walk = small ? 4 : large ? 8 : 6;
		tower = small ? 2 : large ? 4 : 3;
		tall = small ? 9 : large ? 16 : 12;
		gate = small ? 3 : large ? 5 : 4;
		hole = small ? 3 : large ? 5 : 4;
	}

	private static double field(int r) {
		return r < 32 ? r - 3 : r - 4;
	}

	private static int wall(int r) {
		return r < 22 ? 0 : r < 32 ? 12 : r < 56 ? 20 : 30;
	}

	// Where everything goes, for the part towards the north: x, z, and how far it goes that way.

	private static final int LOW = 0, TENT = 1, CATAPULT = 2, SIEGE = 3, PILE = 4;

	/** Who's asked for a piece: the part of the circle, whether it's in the mirror, and the piece itself. */
	private interface Made {
		void at(Turn t, boolean flip, int[] at);
	}

	private static void all(int r, int what, Made made) {
		boolean tiny = r < 22, small = r < 32, large = r >= 56;
		switch (what) {
			case LOW -> {
				if (tiny) quarters(t -> made.at(t, false, new int[] {7, -8, 2, 2}));
				else if (!small) quarters(t -> {
					made.at(t, false, large ? new int[] {13, -14, 5, 2} : new int[] {9, -10, 5, 2});
					if (large) made.at(t, false, new int[] {-22, -18, 5, 2});
				});
			}
			case TENT -> {
				if (tiny) return;
				if (small) halves(t -> made.at(t, false, new int[] {-7, -20, 3, 3}));
				else corners((t, flip) -> made.at(t, flip, large ? new int[] {41, -12, 5, 4} : new int[] {27, -11, 5, 4}));
			}
			case CATAPULT -> {
				if (tiny) return;
				if (r >= 62) quarters(t -> made.at(t, false, new int[] {-26, -51, 5, 4}));
				else halves(t -> made.at(t, false, small ? new int[] {5, -20, 3, 3} : large ? new int[] {-26, -43, 5, 4} : new int[] {-13, -30, 5, 4}));
			}
			case SIEGE -> {
				if (small) return;
				if (large) corners((t, flip) -> made.at(t, flip, new int[] {13, -37, 5, 6}));
				else halves(t -> made.at(t, false, new int[] {9, -27, 5, 6}));
			}
			default -> {
				if (r < 46) return;
				List<int[]> at = r < 50 ? List.of(new int[] {-8, 36, 5, 2}) : r < 56 ? List.of(new int[] {-5, 38, 2, 5}, new int[] {-24, 34, 5, 2}, new int[] {-35, 20, 2, 5}, new int[] {-11, -41, 5, 2})
					: r < 62 ? List.of(new int[] {-5, -48, 2, 5}, new int[] {-5, 44, 2, 5}) : List.of(new int[] {-5, -56, 2, 5}, new int[] {-19, 52, 5, 2}, new int[] {-45, -34, 2, 5});
				for (int[] pile : at) quarters(t -> made.at(t, false, pile));
			}
		}
	}

	static int[][] starts(int radius, int players) {
		List<int[]> taken = new ArrayList<>();
		for (int what = LOW; what <= PILE; what++) all(radius, what, (t, flip, at) -> taken.add(turned(t, flip, at)));
		if (radius >= 22) {
			// Nor on the rubble, or with the back against a corner tower.
			int w = wall(radius), half = radius < 32 ? 3 : radius < 56 ? 4 : 5, corner = radius < 32 ? 2 : radius < 56 ? 3 : 4;
			halves(t -> taken.add(turned(new Turn(t.quarters() + 1), false, new int[] {-half, -w - 5, half * 2 + 1, 10})));
			corners((t, flip) -> taken.add(turned(t, flip, new int[] {w - corner, -w - corner, corner * 2 + 1, corner * 2 + 1})));
		}
		return around(field(radius) - (radius < 32 ? 2 : 3), players, taken);
	}

	private void piece(String name, Job job, int[] at) {
		piece(name, job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1);
	}

	@Override
	void draw() {
		s.bottom = -6;
		ground();
		keep();
		if (!tiny) {
			quarters(this::wall);
			corners(this::tower);
			halves(this::gatehouse);
			halves(t -> rubble(new Turn(t.quarters() + 1)));
		}
		all(r, LOW, this::low);
		all(r, SIEGE, this::siege);
		all(r, TENT, this::tent);
		all(r, CATAPULT, this::catapult);
		all(r, PILE, this::pile);
		palisade();
		forest();
	}

	// The ground

	private void ground() {
		int yard = tiny ? 5 : wall + 1;
		s.disc(r + 13, (x, z, d) -> {
			boolean paved = Math.max(Math.abs(x), Math.abs(z)) <= yard, path = Math.min(Math.abs(x), Math.abs(z)) <= (small ? 1 : 2);
			for (int y = -6; y < -1; y++) s.set(x, y, z, y < -3 ? "stone" : "dirt");
			s.set(x, -1, z, paved ? STONE : path ? "dirt_path" : GRASS);
			if (!paved && path) s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		});
	}

	// The castle

	/** Everything in a square ring around a spot, this far from it. */
	private void ring(int cx, int cz, int half, int y, String block) {
		for (int a = -half; a <= half; a++) for (int b = -half; b <= half; b++) if (Math.max(Math.abs(a), Math.abs(b)) == half) s.set(cx + a, y, cz + b, block);
	}

	/** The same with stairs that go up towards the middle, or hang upside down under something. */
	private void ring(int cx, int cz, int half, int y, String stairs, boolean under) {
		for (int a = -half; a <= half; a++) for (int b = -half; b <= half; b++) {
			if (Math.max(Math.abs(a), Math.abs(b)) != half) continue;
			String up = Math.abs(a) == half ? a < 0 ? "east" : "west" : b < 0 ? "south" : "north";
			s.set(cx + a, y, cz + b, stairs + "[facing=" + up + (under ? ",half=top]" : "]"));
		}
	}

	/** A pointed roof. Every step in is one or two blocks higher. */
	private int roof(int cx, int cz, int half, int y, int rise) {
		for (int w = half; w > 0; w--) {
			if (rise > 1) ring(cx, cz, w, y++, SLATE);
			ring(cx, cz, w, y, TILE, false);
			if (w > 1) ring(cx, cz, w - 1, y, SLATE);
			else s.set(cx, y, cz, SLATE);
			y++;
		}
		s.set(cx, y, cz, SLATE);
		return y + 1;
	}

	/** Teeth, two wide and two apart. */
	private static boolean tooth(int along) {
		return Math.floorMod(Math.abs(along) + 1, 4) < 2;
	}

	/** One big tower. A walk goes around its top, and there's a hall on the ground with a door on two sides. */
	private void keep() {
		piece("Keep", Job.LANDMARK, -keep - 1, -keep - 1, keep + 1, keep + 1);
		int[] floors = tiny ? new int[0] : small ? new int[] {4} : large ? new int[] {6, 12} : new int[] {4, 9};
		for (int x = -keep; x <= keep; x++) for (int z = -keep; z <= keep; z++) {
			boolean side = Math.max(Math.abs(x), Math.abs(z)) == keep;
			for (int y = 0; y < high - 1; y++) {
				if (side) s.set(x, y, z, STONE);
				else for (int f : floors) if (f == y) s.set(x, y, z, PLANK);
			}
			s.floor(x, z, side ? high : 0);
		}
		for (int w = 0; w <= keep + 1; w++) ring(0, 0, w, high - 1, STONE);
		ring(0, 0, keep + 1, high - 2, STAIR, true);
		for (int a = -keep - 1; a <= keep + 1; a++) for (int b = -keep - 1; b <= keep + 1; b++) {
			if (Math.max(Math.abs(a), Math.abs(b)) <= keep) continue;
			s.set(a, high, b, STONE);
			if (tooth(Math.abs(a) > keep ? b : a) || Math.abs(a) == Math.abs(b)) s.set(a, high + 1, b, STONE);
		}
		// Windows on every floor, and red cloth over the doors.
		int slit = keep - 2;
		for (int f : floors) quarters(t -> {
			for (int x : small ? new int[] {0} : new int[] {-slit, 0, slit}) for (int y = f + 2; y < f + 4; y++) put(t, false, x, y, -keep, null);
		});
		halves(t -> {
			for (int x = -1; x <= 1; x++) for (int y = 0; y < (tiny ? 3 : 4); y++) put(t, false, x, y, -keep, y == 3 && x != 0 ? STAIR + "[facing=" + (x < 0 ? "west" : "east") + ",half=top]" : null);
			if (!small) for (int x = 1; x <= (large ? 3 : 2); x++) for (int y = large ? 8 : 6; y < (large ? 16 : 12); y++) for (int side : new int[] {-1, 1}) put(t, false, x * side, y, -keep - 1, RED);
			for (int z = 0; z <= keep; z++) for (int x = -1; x <= 1; x++) put(t, false, x, 0, -z, "red_carpet");
		});
		// A ladder in two corners, all the way up.
		if (!tiny) halves(t -> {
			for (int y = 0; y < high; y++) put(t, false, keep - 1, y, keep - 1, "ladder[facing=west]");
		});
		else for (int y = 0; y < high; y++) s.set(keep - 1, y, keep - 1, "ladder[facing=west]");
		// The room under the roof is open to all four sides.
		int top = keep - 2;
		if (!small) for (int y = high; y < high + 3; y++) for (int a = -top; a <= top; a++) for (int b = -top; b <= top; b++) {
			int near = Math.min(Math.abs(a), Math.abs(b));
			if (Math.max(Math.abs(a), Math.abs(b)) == top && near >= top - 1 - (large ? 1 : 0)) s.set(a, y, b, STONE);
		}
		else for (int y = high; y < high + 3; y++) for (int a : new int[] {-top, top}) for (int b : new int[] {-top, top}) s.set(a, y, b, BEAM);
		int tip = roof(0, 0, small ? keep - 1 : keep, high + 3, 1);
		for (int y = tip; y < tip + 4; y++) s.set(0, y, 0, "spruce_fence");
		for (int x = 1; x < 4; x++) for (int y = tip + 2; y < tip + 4; y++) s.set(x, y, 0, RED);
		for (int f : floors) {
			s.set(0, f - 1, 0, LAMP);
			s.light(0, f + 3, 0, 12);
		}
		s.light(0, 2, 0, 12);
		s.light(0, high + 1, 0, 10);
		s.heart = 0;
	}

	/** Three thick, with a walk on it. It's open towards the yard, so you can jump down. */
	private void wall(Turn t) {
		int end = wall - tower - 1, skip = (t.quarters() & 1) == 0 ? gate : hole;
		int[] on = turned(t, false, new int[] {-end, -wall - 1, end * 2 + 1, 3});
		if (t.quarters() == 0) piece("Castle wall", Job.BUILDING, on);
		else more(pieces.getLast(), on);
		for (int x = -end; x <= end; x++) {
			if (Math.abs(x) <= skip) continue;
			for (int b = -1; b <= 1; b++) for (int y = 0; y < walk; y++) put(t, false, x, y, -wall - b, STONE);
			for (int b = -1; b <= 1; b++) s.floor(t.x(x, -wall - b), t.z(x, -wall - b), walk);
			if (!small) put(t, false, x, walk - 1, -wall - 2, STAIR + "[facing=south,half=top]");
			// Where it broke, its teeth are gone.
			if (skip == hole && (t.quarters() & 1) == 1 && Math.abs(x) <= hole + 2) continue;
			put(t, false, x, walk, -wall - 1, STONE);
			if (tooth(x)) put(t, false, x, walk + 1, -wall - 1, STONE);
		}
	}

	/** In every corner. You come in from the yard, climb the ladder, and go out on the wall on two sides. */
	private void tower(Turn t, boolean flip) {
		int c = wall, h = tower;
		piece("Corner tower", Job.BUILDING, turned(t, flip, new int[] {c - h, -c - h, h * 2 + 1, h * 2 + 1}));
		for (int u = -h; u <= h; u++) for (int v = -h; v <= h; v++) {
			boolean side = Math.max(Math.abs(u), Math.abs(v)) == h;
			int x = c + u, z = -c + v;
			put(t, flip, x, -1, z, STONE);
			for (int y = 0; y < tall; y++) if (side) put(t, flip, x, y, z, STONE);
			else if (y == walk - 1) put(t, flip, x, y, z, PLANK);
			s.floor(t.x(flip ? -x : x, z), t.z(flip ? -x : x, z), 0);
		}
		for (int y = 0; y < 3; y++) {
			put(t, flip, c - h, y, -c + h, null);
			put(t, flip, c - h, y, -c + h - 1, null);
			put(t, flip, c - h + 1, y, -c + h, null);
			for (int k = 0; k < 2; k++) {
				put(t, flip, c - h, walk + y, -c + k, null);
				put(t, flip, c - k, walk + y, -c + h, null);
			}
		}
		for (int k : new int[] {-1, 1}) for (int y = walk + 1; y < walk + 3; y++) {
			if (small && k > 0) continue;
			put(t, flip, c + (small ? 0 : k), y, -c - h, null);
			put(t, flip, c + h, y, -c + (small ? 0 : k), null);
		}
		for (int y = 0; y < walk; y++) put(t, flip, c + h - 1, y, -c - h + 1, "ladder[facing=west]");
		int cx = t.x(flip ? -c : c, -c), cz = t.z(flip ? -c : c, -c);
		ring(cx, cz, h + 1, tall - 1, STAIR, true);
		roof(cx, cz, h + 1, tall, small ? 1 : 2);
		s.set(cx, walk - 2, cz, LAMP);
		s.light(cx, 1, cz, 11);
		s.light(cx, walk + 2, cz, 11);
	}

	/** The way in from the north and the south, with a room over it that the walk on the wall goes through. */
	private void gatehouse(Turn t) {
		int front = -wall - 2, back = -wall + 2, way = large ? 2 : 1, room = walk + 3, opening = small ? 3 : 4;
		piece("Gatehouse", Job.BUILDING, turned(t, false, new int[] {-gate, front - 1, gate * 2 + 1, back - front + 2}));
		for (int x = -gate; x <= gate; x++) for (int z = front; z <= back; z++) {
			boolean side = Math.abs(x) == gate, face = z == front || z == back;
			for (int y = 0; y <= room; y++) {
				String block = y < walk ? Math.abs(x) <= way && y < opening ? null : y == walk - 1 && !side && !face ? PLANK : STONE : y == room || side || face ? STONE : null;
				if (y >= walk && y < room && (side && (z == -wall || z == -wall + 1) || face && (z == back ? Math.abs(x) <= 1 && y > walk : Math.abs(x) == gate - 2 && y == walk + 1))) block = null;
				put(t, false, x, y, z, block);
			}
			if (side || face) {
				put(t, false, x, room + 1, z, STONE);
				if (tooth(side ? z - front : x)) put(t, false, x, room + 2, z, STONE);
			}
			s.floor(t.x(x, z), t.z(x, z), Math.abs(x) <= way ? 0 : room + 1);
		}
		for (int z : new int[] {front, back}) for (int x = -way; x <= way; x++) put(t, false, x, opening - 1, z, Math.abs(x) == way ? STAIR + "[facing=" + (x < 0 ? "west" : "east") + ",half=top]" : z == front ? "iron_bars" : null);
		for (int x : new int[] {-gate + 1, gate - 1}) for (int y = Math.max(4, walk - 2); y < room; y++) put(t, false, x, y, front - 1, RED);
		// The drawbridge is down.
		for (int z = front - (small ? 3 : 4); z < front; z++) for (int x = -way; x <= way; x++) put(t, false, x, -1, z, z == front - (small ? 3 : 4) ? LOG + "[axis=x]" : PLANK);
		s.light(t.x(0, -wall), 2, t.z(0, -wall), 10);
		s.light(t.x(0, -wall), walk + 1, t.z(0, -wall), 11);
	}

	/** A catapult went through the wall here. The stones lie in a heap that leads over it, and up on both sides of it. */
	private void rubble(Turn t) {
		piece("Broken wall", Job.WAY, turned(t, false, new int[] {-hole, -wall - 6, hole * 2 + 1, 12}));
		for (int v = -hole; v <= hole; v++) for (int u = -6; u <= 6; u++) {
			double side = (double) Math.abs(v) / hole, up = Forms.mix(walk * 0.5, walk - 0.3, Math.pow(side, 1.4)) - Math.max(0, Math.abs(u) - 1) * 1.0 + s.noise(v, u + t.quarters() * 9, 3, 77) * 0.3;
			if (Math.abs(u) > (Math.abs(v) == hole ? 4 : 5)) continue;
			int full = (int) Math.floor(up + 0.25);
			for (int y = 0; y < full; y++) put(t, false, v, y, -wall + u, RUBBLE);
			if (full >= 0 && up + 0.25 - full >= 0.5) put(t, false, v, full, -wall + u, "cobblestone_slab");
			s.floor(t.x(v, -wall + u), t.z(v, -wall + u), Math.max(0, full));
		}
	}

	// Cover in the yard

	private void low(Turn t, boolean flip, int[] at) {
		int[] on = turned(t, flip, at);
		piece("Low wall", Job.COVER, on);
		boolean wide = on[2] >= on[3];
		for (int x = 0; x < on[2]; x++) for (int z = 0; z < on[3]; z++) {
			int k = wide ? x : z, last = (wide ? on[2] : on[3]) - 1;
			s.set(on[0] + x, 0, on[1] + z, STONE);
			s.set(on[0] + x, 1, on[1] + z, STONE);
			if (last > 2 && (k == 0 || k == last)) s.set(on[0] + x, 2, on[1] + z, "stone_brick_slab");
		}
	}

	// The camp

	/** A ladder inside goes up to a bridge that lies on the wall. The back is open. */
	private void siege(Turn t, boolean flip, int[] at) {
		int x0 = at[0], x1 = at[0] + at[2] - 1, z0 = at[1], z1 = at[1] + at[3] - 1, floor = walk + 1, mid = (x0 + x1) / 2;
		piece("Siege tower", Job.WAY, turned(t, flip, at));
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			boolean side = x == x0 || x == x1, front = z == z1, corner = side && (front || z == z0);
			for (int y = 0; y < floor + 3; y++) {
				String block = null;
				if (corner) block = y == 0 ? BEAM + "[axis=x]" : LOG;
				else if (y == floor - 1) block = PLANK;
				else if (side) block = y == 0 ? BEAM + "[axis=z]" : y <= floor ? PLANK : null;
				else if (front && y < floor) block = PLANK;
				if (block != null) put(t, flip, x, y, z, block);
			}
			put(t, flip, x, floor + 3, z, RED);
		}
		for (int y = 0; y < floor; y++) put(t, flip, mid, y, z1 - 1, "ladder[facing=north]");
		for (int z = z1 + 1; z <= -wall - 1; z++) for (int x = x0 + 1; x < x1; x++) {
			put(t, flip, x, floor - 1, z, PLANK);
			for (int y = floor; y < floor + 3; y++) put(t, flip, x, y, z, null);
		}
		s.light(t.x(flip ? -mid : mid, z0 + 2), 3, t.z(flip ? -mid : mid, z0 + 2), 8);
	}

	/** Striped, and open at both ends. */
	private void tent(Turn t, boolean flip, int[] at) {
		piece("Tent", Job.COVER, turned(t, flip, at));
		for (int a = 0; a < at[2]; a++) for (int b = 0; b < at[3]; b++) {
			boolean side = b == 0 || b == at[3] - 1;
			String cloth = a % 2 == 0 ? RED : "white_wool";
			if (side) for (int y = 0; y < 2; y++) put(t, flip, at[0] + a, y, at[1] + b, cloth);
			else put(t, flip, at[0] + a, 2, at[1] + b, cloth);
		}
	}

	/** Loaded and aimed at the castle, with a shield of planks in front of it. */
	private void catapult(Turn t, boolean flip, int[] at) {
		piece("Catapult", Job.COVER, turned(t, flip, at));
		int x0 = at[0], x1 = at[0] + at[2] - 1, z0 = at[1], z1 = at[1] + at[3] - 1, mid = (x0 + x1) / 2;
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			boolean side = x == x0 || x == x1;
			put(t, flip, x, 0, z, side ? BEAM + "[axis=z]" : PLANK);
			if (z == z1) put(t, flip, x, 1, z, side ? BEAM : PLANK);
			if (side && z == z1 - 1) for (int y = 1; y < 3; y++) put(t, flip, x, y, z, LOG);
			if (z == z1 - 1) put(t, flip, x, 3, z, LOG + "[axis=x]");
		}
		// The arm, with a stone in its spoon.
		for (int z = z0; z < z1 - 1; z++) put(t, flip, mid, at[3] < 4 ? 2 : 1 + z - z0, z, BEAM + "[axis=z]");
		put(t, flip, mid, at[3] < 4 ? 3 : 2, z0, RUBBLE);
		put(t, flip, mid, 4, z1, BEAM + "[axis=z]");
	}

	/** Logs for the next one. */
	private void pile(Turn t, boolean flip, int[] at) {
		int[] on = turned(t, flip, at);
		piece("Logs", Job.COVER, on);
		for (int x = 0; x < on[2]; x++) for (int z = 0; z < on[3]; z++) for (int y = 0; y < 2; y++) s.set(on[0] + x, y, on[1] + z, LOG + "[axis=" + (on[2] > on[3] ? "x" : "z") + "]");
	}

	// The edge

	/** Sharpened logs around the camp, and a closed gate at the end of every path. */
	private void palisade() {
		piece("Palisade", Job.EDGE, 0, 0, -1, -1);
		int up = small ? 5 : large ? 8 : 7, half = small ? 2 : 3;
		s.ring(field + 0.6, field + 2.2, (x, z, d) -> {
			int y1 = up + ((x + z) & 1);
			for (int y = -1; y < y1; y++) s.set(x, y, z, LOG);
			s.floor(x, z, y1);
			// The corner towers are so close here that someone could jump out.
			if (small) for (int y = y1; y < Sketch.CEILING; y++) s.shut(x, y, z);
		});
		quarters(t -> {
			int z = -(int) Math.floor(field) - 1;
			for (int x = -half; x <= half; x++) for (int b = 0; b < 2; b++) for (int y = 0; y < up + 3; y++) {
				boolean post = Math.abs(x) == half;
				put(t, false, x, y, z - b, post ? LOG : y < up - 1 ? b == 0 ? PLANK : LOG : y == up + 1 ? LOG + "[axis=x]" : null);
			}
		});
	}

	/** Firs, all the way around. */
	private void forest() {
		int many = (int) (Math.TAU * (r + 7) / 5.5);
		for (int i = 0; i < many; i++) {
			double a = Math.TAU * (i + any(-0.25, 0.25)) / many, far = r + (i % 2 == 0 ? 4.5 : 9) + any(-0.8, 0.8), x = Math.cos(a) * far, z = Math.sin(a) * far;
			trees.fir(x, 0, z, any(10, 15) * (small ? 0.7 : 1), any(2.6, 3.2) * (small ? 0.8 : 1), false, "spruce", "spruce", "dark_oak");
		}
	}
}
