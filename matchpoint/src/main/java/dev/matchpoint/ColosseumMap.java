package dev.matchpoint;

/**
 * An arena on the day of the fight, and nothing about it is broken. An obelisk marks the middle, square arches give
 * shelter and a lookout, and a tunnel under the sand joins them. It was planned on paper first: see {@link Plan}.
 */
final class ColosseumMap extends Plan {
	/** The five kinds of block there are here: the ground, walls, corners and edges, cloth, and what shines. */
	private static final String SAND = "sand", BRICK = "mud_bricks", WHITE = "smooth_quartz", COLUMN = "quartz_pillar", CLOTH = "red_wool", GOLD = "gold_block";
	private static final String STEP = "smooth_quartz_stairs", EDGE = "smooth_quartz_slab", BRICK_STEP = "mud_brick_stairs";
	/** How many rows of seats there are. */
	private static final int ROWS = 6;
	private static final int DEEP = 5;

	/** Few people get a small one, with fewer pieces, and many get a large one with more. None of it is stretched. */
	private final boolean tiny, small, large;
	/** Where the sand ends. */
	private final double edge;
	/** How wide the steps around the obelisk are, and how high they get. */
	private final int base, high;

	ColosseumMap(Sketch s) {
		super(s);
		tiny = r < 22;
		small = r < 32;
		large = r >= 56;
		edge = edge(r);
		base = small ? 4 : large ? 9 : 7;
		high = small ? 2 : 3;
	}

	private static double edge(int r) {
		return r < 32 ? r - 2 : r - 3.5;
	}

	/** Two to four start in the gates. More start all around, and nobody right next to an arch. */
	static int[][] starts(int radius, int players) {
		double away = edge(radius) - 3, best = -1, turn = 0;
		int every = 12;
		if (players != 2 && players != 4) for (int i = 0; i < every; i++) {
			double t = Math.TAU / players * i / every, nearest = 99;
			for (int p = 0; p < players; p++) {
				double a = t + Math.TAU * p / players;
				nearest = Math.min(nearest, Math.abs(Math.IEEEremainder(a - Math.PI / 4, Math.PI / 2)));
			}
			if (nearest > best + 1e-6) {
				best = nearest;
				turn = t;
			}
		}
		int[][] starts = new int[players][];
		for (int p = 0; p < players; p++) {
			double a = turn + Math.TAU * p / players;
			starts[p] = new int[] {(int) Math.round(Math.cos(a) * away), (int) Math.round(Math.sin(a) * away)};
		}
		return starts;
	}

	@Override
	void draw() {
		s.bottom = -DEEP - 3;
		sand();
		obelisk();
		if (small) {
			if (!tiny) for (int half : new int[] {0, 2}) arch(new Turn(half), 6, 8, 2, false);
		} else quarters(t -> arch(t, 12, 10, 3, true));
		if (large) {
			quarters(this::archway);
			quarters(this::stage);
		}
		walls();
		if (!small) tunnel();
		quarters(this::gate);
		piece("Wall and seats", Job.EDGE, 0, 0, -1, -1);
		stands();
		box();
	}

	// The ground

	private void sand() {
		land(r + 13, (x, z) -> 0, (x, y, z) -> SAND, (x, y, z) -> "sandstone");
		// A paved way from every gate to the middle.
		s.disc(edge + 1, (x, z, d) -> {
			if (Math.abs(x) <= 2 || Math.abs(z) <= 2) s.set(x, -1, z, BRICK);
		});
	}

	// The middle

	/** Round steps, a foot with a frame, and a white needle with a tip of gold. You see it from everywhere. */
	private void obelisk() {
		piece("Obelisk", Job.LANDMARK, -base - 1, -base - 1, base + 1, base + 1);
		s.disc(base + 0.4, (x, z, d) -> {
			int up = Math.min(high, (int) Math.ceil(base + 0.4 - d));
			if (small) up = d <= base - 0.8 ? 2 : 1;
			for (int y = 0; y < up; y++) s.set(x, y, z, WHITE);
			s.floor(x, z, up);
		});
		if (small) s.disc(base + 0.4, (x, z, d) -> {
			if (d > base + 0.2) {
				s.clear(x, 0, z);
				s.floor(x, z, 0);
			}
		});
		// Nobody has to jump: along the four ways the steps are stairs.
		quarters(t -> {
			for (int w = -2; w <= 2; w++) for (int i = 0; i < high; i++) {
				int z = -base - 1 + i;
				if (small && s.empty(t.x(w, z + 1), i, t.z(w, z + 1)) && i == 0) continue;
				set(t, w, i, z, STEP, "south", "");
				s.floor(t.x(w, z), t.z(w, z), i + 1);
			}
		});
		int half = small ? 1 : 2, thick = large ? 2 : 1, foot = high + (small ? 3 : 4), top = small ? 18 : large ? 34 : 24;
		if (large) half = 3;
		for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
			boolean corner = Math.abs(x) == half && Math.abs(z) == half, rim = Math.abs(x) == half || Math.abs(z) == half;
			for (int y = high; y < foot; y++) s.set(x, y, z, y == high || y == foot - 1 ? WHITE : corner ? COLUMN : rim ? BRICK : WHITE);
			// Not a place to be, so nothing gets put on it.
			s.floor(x, z, high);
		}
		if (!small) quarters(t -> {
			for (int w = -(large ? 3 : 2); w <= (large ? 3 : 2); w++) set(t, w, foot - 1, -(large ? 4 : 3), STEP, "south", ",half=top");
		});
		int tip = thick + 1;
		for (int y = foot; y < top - tip; y++) for (int x = -thick; x <= thick; x++) for (int z = -thick; z <= thick; z++) {
			boolean corner = Math.abs(x) == thick && Math.abs(z) == thick;
			s.set(x, y, z, y == foot ? GOLD : corner ? COLUMN : WHITE);
		}
		for (int i = 0; i < tip; i++) for (int x = -thick + i; x <= thick - i; x++) for (int z = -thick + i; z <= thick - i; z++) s.set(x, top - tip + i, z, GOLD);
		s.heart = high;
	}

	// Arches

	/**
	 * A square arch, open on all four sides, in the quarter between 12 and 3. Its legs have a white frame around brick,
	 * and ladders inside two of them lead to the roof.
	 *
	 * @param at where it begins, seen from the middle, @param wide how wide it is, @param leg how wide a leg is
	 * @param below whether the ladder in the leg that's further out also goes down
	 */
	private void arch(Turn t, int at, int wide, int leg, boolean below) {
		int far = at + wide - 1;
		piece("Arch", Job.BUILDING, t.x(at, -far), t.z(at, -far), t.x(far, -at), t.z(far, -at));
		block(t, at, -far, wide, leg);
		if (leg == 3) {
			// Up in the leg next to the middle, and up and down in the one across.
			ladder(t, at + 1, -at - 1, 0, at + 2, "east");
			ladder(t, far - 1, -far + 1, below ? -DEEP : 0, far - 2, "west");
		} else {
			// These legs are too thin for that, so the ladders are inside the arch.
			for (int i : new int[] {0, 1}) {
				int x = i == 0 ? at + 2 : far - 2, z = i == 0 ? -at : -far;
				for (int y = 0; y < 8; y++) set(t, x, y, z, "ladder", i == 0 ? "east" : "west", "");
				s.clear(t.x(x, z), 8, t.z(x, z));
			}
		}
	}

	/** A shaft in the middle of a leg, with a door towards the inside. */
	private void ladder(Turn t, int x, int z, int from, int door, String facing) {
		for (int y = from; y < 8; y++) set(t, x, y, z, "ladder", facing, "");
		for (int y = 0; y < 2; y++) s.clear(t.x(door, z), y, t.z(door, z));
		s.clear(t.x(x, z), 8, t.z(x, z));
	}

	/** The arch itself: legs, a round top to each side, a band of brick, and a roof with a wall to hide behind. */
	private void block(Turn t, int x0, int z0, int wide, int leg) {
		int x1 = x0 + wide - 1, z1 = z0 + wide - 1;
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			int u = Math.min(x - x0, x1 - x), v = Math.min(z - z0, z1 - z), out = Math.min(u, v), along = Math.max(u, v);
			boolean stands = u < leg && v < leg;
			set(t, x, -1, z, BRICK);
			for (int y = 0; y < 6; y++) {
				if (!stands) continue;
				boolean corner = out == 0 && (along == 0 || along == leg - 1) || out == leg - 1 && along == leg - 1;
				set(t, x, y, z, y == 0 ? WHITE : corner ? COLUMN : BRICK);
			}
			set(t, x, 6, z, out == 0 && along == 0 ? WHITE : BRICK);
			set(t, x, 7, z, out == 0 ? WHITE : BRICK);
			// Behind the corners a grown-up is safe, and between them one can look out.
			if (out == 0) set(t, x, 8, z, along < leg ? along == leg - 1 || along == 0 ? WHITE : BRICK : EDGE);
			if (out == 0 && along < leg) set(t, x, 9, z, EDGE);
		}
		// Round tops: a stair in every upper corner of the openings, and a white stone in the middle of each.
		for (int side = 0; side < 4; side++) for (int k = 0; k < wide; k++) {
			boolean first = k == leg, last = k == wide - 1 - leg;
			for (int row : new int[] {0, leg - 1}) {
				int x = side == 0 ? x0 + k : side == 1 ? x1 - row : side == 2 ? x0 + k : x0 + row, z = side == 0 ? z0 + row : side == 1 ? z0 + k : side == 2 ? z1 - row : z0 + k;
				if (first || last) set(t, x, 5, z, STEP, side % 2 == 0 ? first ? "west" : "east" : first ? "north" : "south", ",half=top");
				else if (row == 0 && k > leg && k < wide - 1 - leg) set(t, x, 6, z, WHITE);
			}
		}
		// The edge of the roof sticks out a little.
		for (int k = -1; k <= wide; k++) {
			String more = ",half=top";
			set(t, x0 + k, 7, z0 - 1, STEP, "south", more);
			set(t, x0 + k, 7, z1 + 1, STEP, "north", more);
			set(t, x0 - 1, 7, z0 + k, STEP, "east", more);
			set(t, x1 + 1, 7, z0 + k, STEP, "west", more);
		}
		s.light(t.x(x0 + wide / 2, z0 + wide / 2), 4, t.z(x0 + wide / 2, z0 + wide / 2), 10);
	}

	/** On a large one everyone walks in through an arch over the way. */
	private void archway(Turn t) {
		piece("Archway", Job.BUILDING, t.x(-5, -46), t.z(-5, -46), t.x(5, -36), t.z(5, -36));
		block(t, -5, -46, 11, 3);
		ladder(t, 4, -45, 0, 3, "west");
		ladder(t, -4, -37, 0, -3, "east");
	}

	/** On a large one there's also a stage under a red roof in every corner, with steps on all sides. */
	private void stage(Turn t) {
		int x0 = 30, z0 = -39, wide = 10;
		piece("Stage", Job.BUILDING, t.x(x0, z0), t.z(x0, z0), t.x(x0 + wide - 1, z0 + wide - 1), t.z(x0 + wide - 1, z0 + wide - 1));
		for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) {
			int u = Math.min(x, wide - 1 - x), v = Math.min(z, wide - 1 - z), out = Math.min(u, v), along = Math.max(u, v);
			boolean corner = u == 1 && v == 1;
			set(t, x0 + x, 0, z0 + z, out == 0 && along > 0 ? BRICK : WHITE);
			set(t, x0 + x, 1, z0 + z, out == 0 ? WHITE : BRICK);
			int up = 2;
			if (out < 2 && along >= 3) {
				String side = v < u ? z < wide / 2 ? "south" : "north" : x < wide / 2 ? "east" : "west";
				if (out == 0) s.clear(t.x(x0 + x, z0 + z), 1, t.z(x0 + x, z0 + z));
				set(t, x0 + x, out, z0 + z, STEP, side, "");
				up = out + 1;
			}
			s.floor(t.x(x0 + x, z0 + z), t.z(x0 + x, z0 + z), up);
			if (corner) for (int y = 2; y < 7; y++) set(t, x0 + x, y, z0 + z, y == 2 || y == 6 ? WHITE : COLUMN);
			// The roof: an edge of cloth that hangs lower, and a flat top with gold on its corners.
			set(t, x0 + x, 7, z0 + z, out == 1 ? WHITE : CLOTH);
			if (out > 0) set(t, x0 + x, 8, z0 + z, corner ? GOLD : CLOTH);
		}
		s.light(t.x(x0 + 5, z0 + 5), 5, t.z(x0 + 5, z0 + 5), 9);
	}

	// Low walls

	/** The walls chariots turn around. There's one every few steps along each way, once on this side and once on that. */
	private void walls() {
		if (small) {
			for (int i = 0; i < 4; i++) low(new Turn(i), i % 2 == 0 ? -4 : 3, tiny ? 1 - (int) edge : -15, false);
			return;
		}
		quarters(t -> low(t, -4, -18, false));
		quarters(t -> low(t, 3, -29, false));
		for (int i = 0, d = large ? 51 : 38; d + 4 < edge - 5; i++, d += 13) {
			int side = i % 2 == 0 ? -4 : 3, z = -d - 4;
			quarters(t -> low(t, side, z, false));
		}
		if (large) {
			quarters(t -> low(t, 17, -45, true));
			quarters(t -> low(t, 44, -21, false));
		}
	}

	/** Five long, two wide and two high, with a white end on both sides. */
	private void low(Turn t, int x0, int z0, boolean across) {
		int wx = across ? 5 : 2, wz = across ? 2 : 5;
		piece("Low wall", Job.COVER, t.x(x0, z0), t.z(x0, z0), t.x(x0 + wx - 1, z0 + wz - 1), t.z(x0 + wx - 1, z0 + wz - 1));
		for (int x = 0; x < wx; x++) for (int z = 0; z < wz; z++) {
			int k = across ? x : z;
			boolean end = k == 0 || k == 4;
			set(t, x0 + x, 0, z0 + z, end ? WHITE : BRICK);
			set(t, x0 + x, 1, z0 + z, WHITE);
		}
	}

	// Under the sand

	/** From arch to arch, with a white rib every few steps and a room under each of them. */
	private void tunnel() {
		piece("Tunnel", Job.WAY, 0, 0, -1, -1);
		quarters(t -> {
			for (int x = -21; x <= 21; x++) for (int z = -21; z <= -14; z++) {
				boolean room = Math.abs(x) >= 15 && Math.abs(x) <= 20 && z <= -15 && z >= -20, way = Math.abs(x) <= 15 && z >= -18 && z <= -15;
				if (!room && !way) {
					// Walls only next to what's open.
					boolean next = Math.abs(x) >= 14 || z >= -19;
					if (next) for (int y = -DEEP - 1; y < -1; y++) if (!open(t, x, y, z)) set(t, x, y, z, BRICK);
					continue;
				}
				set(t, x, -DEEP - 1, z, BRICK);
				set(t, x, -2, z, BRICK);
				for (int y = -DEEP; y < -2; y++) if (!String.valueOf(s.get(t.x(x, z), y, t.z(x, z))).startsWith("ladder")) hollow.add(Sketch.key(t.x(x, z), y, t.z(x, z)));
			}
		});
		for (long k : hollow) s.clear(Sketch.x(k), Sketch.y(k), Sketch.z(k));
		quarters(t -> {
			for (int x = -10; x <= 10; x += 5) {
				for (int z : new int[] {-19, -14}) for (int y = -DEEP; y < -2; y++) set(t, x, y, z, y == -DEEP || y == -3 ? WHITE : COLUMN);
				for (int z = -18; z <= -15; z++) set(t, x, -2, z, WHITE);
				set(t, x, -3, -18, STEP, "north", ",half=top");
				set(t, x, -3, -15, STEP, "south", ",half=top");
				s.light(t.x(x, -16), -4, t.z(x, -16), 14);
			}
			s.light(t.x(17, -17), -4, t.z(17, -17), 14);
		});
	}

	private final java.util.Set<Long> hollow = new java.util.LinkedHashSet<>();

	private boolean open(Turn t, int x, int y, int z) {
		return hollow.contains(Sketch.key(t.x(x, z), y, t.z(x, z))) || String.valueOf(s.get(t.x(x, z), y, t.z(x, z))).startsWith("ladder");
	}

	// The edge

	/** Five wide and as deep as it gets before nobody gets any further. A red curtain hangs at the end. */
	private void gate(Turn t) {
		int from = (int) Math.floor(edge) - 1, to = r + 1;
		piece("Gate", Job.WAY, t.x(-3, -to), t.z(-3, -to), t.x(3, -from), t.z(3, -from));
		deep = to;
	}

	private int deep;

	/** A wall with a white foot and head, rows of white seats, and arches under a red roof all the way around. */
	private void stands() {
		double front = edge, first = edge + 2;
		s.ring(front, first + ROWS + 6.5, (x, z, d) -> {
			double a = Math.atan2(z, x);
			int row = (int) Math.floor(d - first);
			// How far along the circle this is from the nearest of the ways up between the seats.
			int stairs = large ? 24 : small ? 8 : 16;
			boolean up = Sketch.beside(x, z, stairs, Math.PI / stairs) < 1.1;
			if (d <= first) {
				boolean post = Sketch.beside(x, z, large ? 60 : small ? 24 : 36, 0) < 0.55 && d < front + 1;
				for (int y = -2; y < 4; y++) s.set(x, y, z, y < 1 || y == 3 ? WHITE : post ? COLUMN : BRICK);
				if (d <= front + 1.05) s.set(x, 4, z, EDGE);
				s.floor(x, z, 4);
				return;
			}
			if (row < ROWS) {
				int y = 4 + row;
				for (int h = 0; h <= y; h++) s.set(x, h, z, h == y ? up ? BRICK : WHITE : h < y - 2 ? "sandstone" : BRICK);
				// The roof reaches out over the last seats.
				if (d > first + ROWS - 2.3) s.set(x, 4 + ROWS + 7, z, CLOTH);
				return;
			}
			arcade(x, z, d - first - ROWS);
		});
		quarters(this::opens);
	}

	/** Two blocks of wall and four of air, again and again, and a roof of cloth that leans in over the seats. */
	private void arcade(int x, int z, double in) {
		int low = 4 + ROWS, bays = 8 * (int) Math.round(Math.TAU * (edge + 2 + ROWS) / 6.2 / 8);
		double beside = Sketch.beside(x, z, bays, 0);
		boolean post = beside < 1.15;
		for (int h = 0; h < low; h++) s.set(x, h, z, h == low - 1 ? WHITE : h < low - 3 ? "sandstone" : BRICK);
		if (in < 2) {
			for (int y = low; y < low + 6; y++) if (post) s.set(x, y, z, y == low || y == low + 5 ? WHITE : beside < 0.6 ? BRICK : COLUMN);
			if (!post && beside < 1.9) s.set(x, low + 5, z, BRICK);
		} else if (in > 3.4) for (int y = low; y < low + 6; y++) s.set(x, y, z, BRICK);
		else s.light(x, low + 2, z, 7);
		s.set(x, low + 6, z, BRICK);
		s.set(x, low + 7, z, WHITE);
		s.set(x, low + 8, z, CLOTH);
	}

	/** Cuts the gate through all of that. */
	private void opens(Turn t) {
		int from = (int) Math.floor(edge) - 1, back = deep;
		for (int z = from; z <= back + 1; z++) for (int x = -3; x <= 3; x++) {
			boolean side = Math.abs(x) == 3;
			if (z < edge) continue;
			for (int y = 0; y < 6; y++) {
				if (side) set(t, x, y, -z, y == 0 || y == 5 ? WHITE : z <= edge + 1 ? COLUMN : BRICK);
				else if (y == 5) set(t, x, y, -z, z <= edge + 1 ? x == 0 ? GOLD : WHITE : BRICK);
				else if (z > back) set(t, x, y, -z, CLOTH);
				else s.clear(t.x(x, -z), y, t.z(x, -z));
			}
			if (!side && Math.abs(x) == 2 && z <= back) set(t, x, 4, -z, STEP, x < 0 ? "west" : "east", ",half=top");
			set(t, x, -1, -z, BRICK);
			if (z <= edge + 1.2) set(t, x, 6, -z, EDGE);
			if (!side) s.floor(t.x(x, -z), t.z(x, -z), 0);
		}
		s.light(t.x(0, -back + 1), 3, t.z(0, -back + 1), 10);
	}

	/** Over the gate at 12 o'clock, and nowhere else: so everyone always knows which way they look. */
	private void box() {
		piece("Emperor's box", Job.EDGE, 0, 0, -1, -1);
		int front = -(int) Math.ceil(edge), back = front - 7, half = small ? 4 : 5;
		for (int x = -half; x <= half; x++) for (int z = back; z <= front; z++) {
			for (int y = 6; y < 22; y++) s.clear(x, y, z);
			boolean rim = Math.abs(x) == half || z == front;
			s.set(x, 6, z, z == front ? WHITE : BRICK);
			for (int y = 0; y < 6; y++) if (s.empty(x, y, z) && Math.abs(x) > 3) s.set(x, y, z, BRICK);
			if (rim) s.set(x, 7, z, EDGE);
			boolean post = Math.abs(x) == half && (z == front || z == back) || Math.abs(x) == half && z == front - 4;
			if (post) for (int y = 7; y < 12; y++) s.set(x, y, z, y == 7 || y == 11 ? WHITE : COLUMN);
			if (z == back && !post) for (int y = 7; y < 12; y++) s.set(x, y, z, CLOTH);
		}
		// Its roof steps up towards the back, with a gold edge.
		for (int x = -half - 1; x <= half + 1; x++) for (int z = back - 1; z <= front + 1; z++) {
			int out = Math.min(half + 1 - Math.abs(x), Math.min(front + 1 - z, z - back + 1));
			s.set(x, 12, z, out == 0 ? WHITE : CLOTH);
			if (out > 0) s.set(x, 13, z, out == 1 ? GOLD : CLOTH);
			if (out > 1) s.set(x, 14, z, CLOTH);
		}
		// The throne, and a seat on each side of it.
		for (int side : new int[] {-1, 1}) {
			s.set(side, 7, back + 2, STEP + "[facing=north]");
			s.set(side, 8, back + 1, WHITE);
		}
		s.set(0, 7, back + 2, STEP + "[facing=north]");
		for (int y = 7; y < 10; y++) s.set(0, y, back + 1, y == 9 ? GOLD : WHITE);
		s.light(0, 10, front - 3, 11);
	}
}
