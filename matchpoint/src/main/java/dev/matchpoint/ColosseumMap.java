package dev.matchpoint;

/** White sand under a ring of seats. To the north the arcades still stand two floors high, to the south they have come down. */
final class ColosseumMap extends Site {
	private static final double NORTH = -Math.PI / 2;
	private static final String STONE = "smooth_sandstone", MARBLE = "smooth_quartz", RED = "red_concrete";
	/** How high the wall around the sand is, how many rows of seats there are, and where the arcades begin. */
	private final int wall, rows;
	private final double arcade;

	private final Mason mason;

	ColosseumMap(Sketch s) {
		super(s);
		mason = new Mason(s);
		wall = 4;
		rows = 6;
		arcade = r + 2 + rows * 1.35;
	}

	@Override
	void draw() {
		s.bottom = -6;
		floor();
		below();
		seats();
		arcades();
		box();
		gates();
		dais();
		columns();
		show();
		outside();
	}

	/** What today's show needs stands ready along the wall, one kind of thing in each quarter: chariots, straw men to practice on, and the lions. */
	private void show() {
		if (r < 30) return;
		int each = r > 55 ? 3 : 2;
		for (int q = 0; q < 4; q++) {
			double a = Math.PI / 4 + q * Math.PI / 2, best = a, most = -1;
			for (double b = a - 0.42; b <= a + 0.42; b += 0.03) {
				double free = Math.min(12, s.toStart((int) (Math.cos(b) * r * 0.86), (int) (Math.sin(b) * r * 0.86))) - Math.abs(b - a) * 3;
				if (free > most) {
					most = free;
					best = b;
				}
			}
			for (int i = 0; i < each; i++) {
				double b = best + (i - (each - 1) / 2.0) * 7.6 / r, d = r - 4.2;
				int x = (int) Math.round(Math.cos(b) * d), z = (int) Math.round(Math.sin(b) * d);
				if (s.toStart(x, z) < 5) continue;
				switch (q) {
					case 0 -> cage(x, z, i);
					case 1 -> dummy(x, z);
					case 2 -> chariot(x, z);
					default -> dummy(x, z);
				}
			}
		}
	}

	/** Somebody made of straw, and a round target next to them. */
	private void dummy(int x, int z) {
		s.set(x, 0, z, "dark_oak_fence");
		s.set(x, 1, z, "hay_block");
		for (int q : new int[] {-1, 1}) s.set(x + q, 1, z, "dark_oak_fence");
		s.set(x, 2, z, "carved_pumpkin[facing=" + facing(-x, -z) + "]");
		for (int i = 0; i < 2; i++) {
			s.set(x + 3, i, z, "hay_block[axis=x]");
			s.set(x + 4, i, z, i == 0 ? "hay_block[axis=x]" : "target");
		}
		s.set(x + 3, 2, z, "target");
	}

	/** With straw on its floor. One of them is empty. */
	private void cage(int x, int z, int i) {
		for (int a = -2; a <= 2; a++) for (int b = -1; b <= 1; b++) {
			boolean rim = Math.abs(a) == 2 || Math.abs(b) == 1, post = Math.abs(a) == 2 && Math.abs(b) == 1, door = i == 1 && b == -Integer.signum(z) && a == 0;
			s.set(x + a, 0, z + b, "dark_oak_planks");
			for (int h = 1; h < 3; h++) if (rim && !door) s.set(x + a, h, z + b, post ? "stripped_dark_oak_log" : "iron_bars");
			s.set(x + a, 3, z + b, post ? "dark_oak_planks" : "dark_oak_slab");
		}
		s.set(x - 1, 1, z, "hay_block");
	}

	/** Two wheels, a red front with gold on it, and a pole for the horses that ran off. */
	private void chariot(int x, int z) {
		int turn = z > 0 ? 0 : 2;
		Mason.Plot p = new Mason.Plot(s, x, 0, z - (turn == 0 ? -2 : 2), turn);
		Mason mason = new Mason(s);
		for (int sgn : new int[] {-1, 1}) {
			Forms.Form wheel = (u, h, v) -> Math.max(Math.abs(Forms.len(v - 3, h - 1.6) - 1.7) - 0.5, Math.abs(u - sgn * 2.5) - 0.5);
			mason.make(p, wheel, sgn * 2.5 - 1, 0, 0, sgn * 2.5 + 1, 4, 6, (u, h, v, up, in) -> "dark_oak_planks", true);
			p.set(sgn * 2, 2, 3, "gold_block");
			p.set(sgn * 3, 2, 3, "gold_block");
			for (int v = 1; v < 5; v++) p.set(sgn, 2, v, v == 1 ? "gold_block" : "red_concrete");
			p.set(sgn, 3, 1, "red_concrete");
			p.set(sgn, 3, 2, "smooth_quartz_slab");
		}
		for (int v = 1; v < 5; v++) for (int u = -1; u <= 1; u++) p.set(u, 1, v, "dark_oak_planks");
		p.set(0, 2, 1, "red_concrete");
		p.set(0, 3, 1, "gold_block");
		for (int v = 0; v > -5; v--) p.set(0, 1, v, "dark_oak_fence");
		for (int u : new int[] {-1, 1}) p.set(u, 1, -4, "dark_oak_fence");
	}

	/** How whole it still is in this direction: 1 to the north, 0 where it came down. */
	private double whole(double a) {
		return Sketch.smooth(Math.cos(a - NORTH - 0.35) + 0.16 * Math.sin(a * 7) + 0.1 * Math.sin(a * 13 + 1), -0.75, 0.35);
	}

	private void floor() {
		land(r + 2, (x, z) -> 0, (x, y, z) -> "sand", (x, y, z) -> "sandstone");
		// Trodden hard where everyone walks: around the edge, and from the gates to the middle.
		cover(r, (x, z) -> Math.max(Math.min(Math.abs(x), Math.abs(z)) - 1.8, 0) + s.noise(x, z, 5, 9) * 0.8, "smooth_sandstone");
		cover(r, (x, z) -> Math.abs(far(x, z) - r * 0.83) - (r < 30 ? 0.9 : 1.7) + s.noise(x, z, 5, 9) * 0.7, "dirt_path");
		// Darker in the shade of the wall.
		cover(r, (x, z) -> r * 0.965 - far(x, z) + s.noise(x, z, 6, 10) * 1.2, "sandstone");
		s.disc(r, (x, z, d) -> {
			if ("sand".equals(s.get(x, -1, z))) s.set(x, -2, z, "sandstone");
		});
	}

	/** Where the floor is gone: how far outside of that a spot is. */
	private double open(double x, double z) {
		return r < 30 ? 99 : Math.max(Math.abs(x) - half(), Math.max(near() - z, z - far()));
	}

	/** Half of the hole in the floor, a wall on both ends of it, and four blocks from one passage to the next. */
	private int half() {
		return (int) Math.round(r * 0.3 / 4) * 4;
	}

	private int near() {
		return (int) Math.round(r * 0.27);
	}

	private int far() {
		return (int) Math.round(r * 0.52);
	}

	/** To the south the floor is gone and shows the passages under it. You can go down there, or balance over it on the walls. */
	private void below() {
		if (r < 30) return;
		int deep = 3, wide = half(), z0 = near(), z1 = far(), mid = (z0 + z1) / 2;
		for (int x = -wide; x <= wide; x++) for (int z = z0; z <= z1; z++) {
			boolean rim = Math.abs(x) == wide || z == z0 || z == z1, wall = rim || Math.floorMod(x, 4) == 0 && x != 0;
			// Each wall has its doors somewhere else than the one next to it.
			int n = Math.floorDiv(x, 4), door = Math.floorMod(n, 2) == 0 ? z0 + 3 : z1 - 3;
			boolean way = !rim && (Math.abs(z - door) <= 1 || Math.abs(n) % 3 == 0 && Math.abs(z - mid) <= 1);
			s.set(x, -deep - 1, z, s.noise(x, z, 4, 10) > 0.3 ? "packed_mud" : "sandstone");
			s.set(x, -deep - 2, z, "sandstone");
			for (int y = -deep; y < 0; y++) {
				if (!wall || way && y < -1) s.clear(x, y, z);
				else if (!rim && y == -2 && Math.floorMod(z - z0, 3) == 1) s.set(x, y, z, "iron_bars");
				else s.set(x, y, z, y == -1 ? "cut_sandstone" : s.noise(x + z, y * 2, 3, 12) > 0.3 ? "packed_mud" : "mud_bricks");
			}
			s.floor(x, z, wall ? 0 : -deep);
		}
		// Down at both ends, half a block at a time.
		for (int sgn : new int[] {-1, 1}) for (int i = 0; i < deep * 2; i++) for (int w = 0; w < 4; w++) {
			int x = sgn * (wide + deep * 2 - 1 - i), z = z0 + 1 + w, down = i / 2 + 1;
			for (int y = -deep - 1; y < 0; y++) s.clear(x, y, z);
			for (int y = -deep - 1; y < -down; y++) s.set(x, y, z, "sandstone");
			s.set(x, -down, z, i % 2 == 0 ? "smooth_sandstone" : "sandstone_slab");
			if (i % 2 == 0) s.set(x, -down, z, "sandstone_slab");
			s.floor(x, z, i % 2 == 0 ? -down + 1 : -down);
			if (i % 2 == 1) s.clear(x, -down, z);
			if (i % 2 == 1) s.set(x, -down - 1, z, STONE);
			for (int side : new int[] {z0, z0 + 5}) {
				for (int y = -deep - 1; y < -1; y++) s.set(x, y, side, "mud_bricks");
				s.set(x, -1, side, "cut_sandstone");
			}
		}
		for (int sgn : new int[] {-1, 1}) for (int w = 0; w < 4; w++) for (int y = -deep; y < 0; y++) s.clear(sgn * wide, y, z0 + 1 + w);
		// Planks from the south gate straight to the middle.
		for (int z = z0 - 1; z <= z1 + 1; z++) for (int x = -1; x <= 1; x++) {
			s.set(x, -1, z, "spruce_planks");
			s.floor(x, z, 0);
		}
		for (int i = 0; i < 6; i++) {
			int x = (i % 2 == 0 ? -1 : 1) * (2 + i / 2 * 4), z = i % 4 < 2 ? z0 + 1 : z1 - 1;
			if (Math.abs(x) >= wide || !s.empty(x, -deep, z)) continue;
			s.set(x, -deep, z, "lantern");
		}
		for (int x = 2; x < wide; x += 4) for (int sgn : new int[] {-1, 1}) s.light(sgn * x, -2, mid, 11);
	}

	private void seats() {
		s.ring(r + 0.5, arcade + 1, (x, z, d) -> {
			double a = Math.atan2(z, x);
			if (d <= r + 2) {
				for (int y = -2; y < wall; y++) s.set(x, y, z, y == wall - 1 ? MARBLE : y == wall - 2 ? RED : y < 1 ? "sandstone" : MARBLE);
				s.set(x, wall, z, "smooth_quartz_slab");
				return;
			}
			int row = (int) Math.floor((d - r - 2) / 1.35), before = (int) Math.floor((far(x - x / d, z - z / d) - r - 2) / 1.35), y = wall + row;
			double worn = whole(a);
			if (worn < 0.25) y -= (int) Math.round((0.25 - worn) * 7 * (0.6 + 0.4 * s.noise(x, z, 5, 3)));
			// Flights of steps between the blocks of seats.
			boolean aisle = Sketch.beside(x, z, 16, NORTH + Math.TAU / 32) < 1.1;
			s.set(x, y - 1, z, STONE);
			for (int b = y - 4; b < y - 1; b++) s.set(x, b, z, "sandstone");
			// A walk behind every third row, and dark steps in between, so one can count the blocks of seats.
			boolean walk = row == 2 || row == 5;
			if (row != before) s.set(x, y, z, stairs(aisle ? "mud_brick" : STONE, facing(x, z)));
			else if (aisle || walk) s.set(x, y - 1, z, aisle ? "packed_mud" : "terracotta");
			// The doors the people came in through.
			if (aisle && row == 3 && worn > 0.25) for (int h = 0; h < 2; h++) if (Sketch.beside(x, z, 16, NORTH + Math.TAU / 32) < 0.7) s.set(x, y + h, z, "black_concrete");
			s.floor(x, z, y);
		});
	}

	private static String stairs(String block, String facing) {
		return block + "_stairs[facing=" + facing + "]";
	}

	/** Arches with the sky behind them, one floor above the other as long as there's a wall to hold them. */
	private void arcades() {
		int bays = (int) Math.round(Math.TAU * (arcade + 1.5) / 5.2), foot = wall + rows, floor = 7;
		s.ring(arcade, arcade + 3.2, (x, z, d) -> {
			double a = Math.atan2(z, x), whole = whole(a), at = (a - NORTH) / Math.TAU * bays, off = Math.abs(at - Math.floor(at) - 0.5) / bays * Math.TAU * d;
			double ruin = foot - 2 + whole * (floor * 2 + 3.4) + (whole < 0.95 ? s.noise(x, z, 2.5, 4) * 2.2 * (1 - whole) + 0.5 : 0);
			// It comes down bay by bay, not evenly.
			int top = whole > 0.97 ? foot + floor * 2 + 1 : (int) Math.round(ruin);
			for (int y = wall; y <= top; y++) {
				int up = y - foot, level = Math.floorDiv(up, floor), h = Math.floorMod(up, floor);
				boolean pier = off > 1.55, open = !pier && up >= 0 && h < 5 && (h < 4 || off < 1.0) && level < 2;
				// Below, a corridor in the shade. Above, nothing but sky.
				if (open && level == 0 && d > arcade + 1.6 && d < arcade + 2.7) {
					s.set(x, y, z, "brown_terracotta");
					continue;
				}
				if (open) continue;
				boolean band = h == floor - 1 || h == floor - 2 && !pier;
				boolean out = d > arcade + 2.6 || d < arcade + 0.7;
				if (out && !band && !(off > 2.0 && up >= 0) && y > foot) continue;
				String block = h == floor - 1 && up > 0 ? MARBLE : band ? STONE : off > 2.0 ? "cut_sandstone" : pier ? STONE : "terracotta";
				s.set(x, y, z, block);
			}
			if (whole > 0.97) s.set(x, top + 1, z, "smooth_quartz_slab");
			for (int level = 0; level < 2; level++) if (off <= 1.55 && off >= 0.8 && d > arcade + 0.7 && d < arcade + 2.6 && top >= foot + level * floor + 5) {
				int y = foot + level * floor + 4;
				if (s.empty(x, y, z)) {
					double turn = (at - Math.floor(at) - 0.5) > 0 ? 1 : -1;
					s.set(x, y, z, "smooth_sandstone_stairs[half=top,facing=" + facing(-Math.sin(a) * turn, Math.cos(a) * turn) + "]");
				}
			}
			s.floor(x, z, top + 1);
		});
		sails(foot + floor * 2 + 2, bays);
	}

	/** Cloth in red and white, from masts on top of the wall towards the middle. */
	private void sails(int high, int bays) {
		double left = NORTH - 0.68, width = 2.06;
		int strips = Math.max(6, (int) Math.round(width * arcade / 2.6));
		s.ring(r - 1.5, arcade + 2, (x, z, d) -> {
			double at = (Math.atan2(z, x) - left) / width * strips;
			if (at < 0 || at >= strips) return;
			double in = Math.abs(at - Math.floor(at) - 0.5) * 2, t = (arcade + 2 - d) / (arcade + 3.5 - r);
			// Every strip ends in a round edge, and all of them hang the same way.
			if (d < r - 1.5 + in * in * 2.2) return;
			s.set(x, high + 2 - (int) Math.floor(t * 3.4), z, (int) at % 2 == 0 ? "red_wool" : "white_wool");
		});
		for (int i = 0; i <= strips; i++) {
			double a = left + width * i / strips;
			int x = (int) Math.round(Math.cos(a) * (arcade + 2.4)), z = (int) Math.round(Math.sin(a) * (arcade + 2.4));
			s.column(x, high - 1, high + 4, z, "stripped_dark_oak_log");
			s.set(x, high + 5, z, "gold_block");
		}
	}

	/** Where the emperor sat: columns, a roof with a gable, and red cloth down to the sand. */
	private void box() {
		int half = r < 30 ? 5 : 8, z0 = -r - 1, foot = wall + 2, high = r < 30 ? 5 : 7;
		Mason.Plot p = new Mason.Plot(s, 0, 0, z0 + 2, 0);
		p.box(-half, 0, 0, half, wall + 1, 9, MARBLE);
		p.box(-half, foot, 1, half, foot + 15, 11, null);
		p.box(-half, foot, 8, half, foot + high + 1, 9, STONE);
		p.box(-half + 1, foot + 1, 8, half - 1, foot + high - 1, 8, RED);
		for (int u = -half; u <= half; u++) {
			boolean post = Math.abs(u) == half || (half > 5 ? Math.abs(u) == 5 : false) || Math.abs(u) == 2;
			for (int h = 1; h <= wall; h++) p.set(u, h, -1, Math.abs(u) <= 1 ? h == 1 ? "gold_block" : RED : MARBLE);
			p.set(u, wall + 1, -1, "smooth_quartz_stairs[facing=north,half=top]");
			p.set(u, foot, -1, "smooth_quartz_slab");
			if (post) for (int v : new int[] {0, 6}) {
				p.box(u, foot, v, u, foot + high - 1, v, "quartz_pillar");
				p.set(u, foot + high, v, "chiseled_quartz_block");
			} else if (Math.abs(u) > 2) p.set(u, foot, 0, "smooth_quartz_slab");
			for (int v = 1; v < 8; v++) p.floor(u, v, foot);
		}
		p.box(-half - 1, foot + high + 1, -1, half + 1, foot + high + 1, 8, MARBLE);
		p.box(-half, foot + high + 1, -1, half, foot + high + 1, -1, STONE);
		double rise = half * 0.52 + 1, eaves = foot + high + 2;
		// The gable looks at the sand.
		Forms.Flat top = (u, v) -> eaves + rise * (1 - Math.abs(u) / (half + 2.0));
		mason.make(p, Forms.both(Forms.both((u, h, v) -> h - top.at(u, v) + 0.6, Forms.above(eaves - 0.5)), (u, h, v) -> Math.max(-v, v - 8)), -half - 2, eaves, -1, half + 2, eaves + rise, 9, (u, h, v, up, in) -> MARBLE, true);
		mason.make(p, Forms.both(Forms.sheet(top, 1), (u, h, v) -> Math.max(Math.max(-1.5 - v, v - 8.5), Math.abs(u) - half - 2)), -half - 3, eaves - 1, -2, half + 3, eaves + rise + 1, 9, (u, h, v, up, in) -> v < 0 ? MARBLE : "waxed_cut_copper", true);
		for (int h = 0; h < 2; h++) p.set(0, (int) eaves + h, 0, "gold_block");
		// The seat.
		for (int u = -1; u <= 1; u++) for (int v = 5; v < 8; v++) p.set(u, foot, v, v == 5 ? "smooth_quartz_stairs[facing=north]" : RED);
		p.set(0, foot + 1, 6, "smooth_quartz_stairs[facing=north]");
		for (int h = 1; h < 4; h++) p.set(0, foot + h, 7, h == 3 ? "gold_block" : MARBLE);
		s.light(0, foot + 3, z0 - 1, 13);
		s.light(-half + 1, foot + 3, z0 - 1, 13);
		s.light(half - 1, foot + 3, z0 - 1, 13);
	}

	/** Three dark gates with bars, where the lions came out. */
	private void gates() {
		for (int turn : new int[] {1, 2, 3}) {
			int ox = turn == 1 ? r : turn == 3 ? -r : 0, oz = turn == 2 ? r : 0;
			// They look towards the middle.
			Mason.Plot p = new Mason.Plot(s, ox, 0, oz, turn);
			p.box(-4, 0, 0, 4, wall + 2, 3, STONE);
			for (int u = -4; u <= 4; u++) {
				p.set(u, wall + 3, 0, "smooth_sandstone_slab");
				p.set(u, wall + 1, -1, "smooth_quartz_stairs[facing=north,half=top]");
				p.set(u, wall + 2, -1, "smooth_quartz_slab");
			}
			for (int u = -2; u <= 2; u++) for (int h = 0; h < 5; h++) {
				boolean open = h < 3 || h == 3 && Math.abs(u) < 2 || h == 4 && u == 0;
				if (!open) {
					if (h == 3) p.set(u, h, 0, "smooth_sandstone_stairs[half=top,facing=" + (u < 0 ? "west" : "east") + "]");
					continue;
				}
				p.clear(u, h, 0);
				p.set(u, h, 1, "iron_bars");
				p.set(u, h, 2, "black_concrete");
			}
			for (int u : new int[] {-3, 3}) for (int h = 0; h < 4; h++) p.set(u, h, -1, h == 0 || h == 3 ? "chiseled_quartz_block" : "quartz_pillar");
		}
	}

	/** Two round steps in the middle, with a sun on them, and a tall column with a bowl of fire on each side of it. */
	private void dais() {
		double wide = 6.2 * m;
		sculpt.make(Forms.drum(0, -1, 0, 0.5, wide + 1.5, wide + 1.5), -wide - 3, 0, -wide - 3, wide + 3, 0, wide + 3, (x, y, z, up, in) -> STONE);
		s.disc(wide + 1.5, (x, z, d) -> {
			double a = Math.atan2(z, x), ray = Math.abs(Math.IEEEremainder(a, Math.TAU / 8)) * 8 / Math.PI;
			if (d > wide) {
				s.set(x, 0, z, "smooth_quartz_slab");
				s.floor(x, z, 1);
				return;
			}
			boolean sun = d < wide * 0.34 || d < wide * 0.86 * (1 - ray) + wide * 0.1;
			s.set(x, 0, z, d > wide - 1.1 ? MARBLE : sun ? d < wide * 0.2 ? "gold_block" : "red_terracotta" : STONE);
			s.floor(x, z, 1);
		});
		s.heart = 1;
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + i * Math.PI / 2, d = wide - 1.2;
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
			// A tall column carries each of them, so the middle is seen from every seat.
			int tall = r < 30 ? 6 : 9;
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				s.set(x + dx, 1, z + dz, dx == 0 && dz == 0 ? MARBLE : dx == 0 || dz == 0 ? "smooth_quartz_stairs[facing=" + facing(-dx, -dz) + "]" : "smooth_quartz_slab");
				s.set(x + dx, tall, z + dz, dx == 0 && dz == 0 ? MARBLE : dx == 0 || dz == 0 ? "smooth_quartz_stairs[half=top,facing=" + facing(-dx, -dz) + "]" : "smooth_quartz_slab[type=top]");
				if (dx != 0 || dz != 0) s.set(x + dx, tall + 1, z + dz, dx == 0 || dz == 0 ? "gold_block" : "smooth_quartz_slab");
			}
			s.column(x, 2, tall - 1, z, "quartz_pillar");
			s.set(x, tall + 1, z, "shroomlight");
			s.set(x, tall + 2, z, "campfire[lit=true]");
		}
	}

	/** A row of columns on each side of the way from the middle to the emperor, all as tall as each other. */
	private void columns() {
		int line = (int) Math.round(6 * m + 2), step = r < 30 ? 5 : 6, from = (int) Math.round(6.2 * m + 5), high = r < 30 ? 7 : 10, count = Math.max(2, (r - 4 - from) / step + 1);
		for (int side : new int[] {-1, 1}) {
			for (int i = 0; i < count; i++) column(side * line, -from - i * step, high, true);
			beam(side * line, -from - (count - 1) * step - 1, -from + 1, high + 1);
			// The last cover before the wall: a low piece of an older one, the same on both sides.
			for (double[] at : new double[][] {{0.44, 0.62}, {0.58, -0.2}}) {
				int x = side * (int) Math.round(r * at[0]), w = (int) Math.round(r * at[1]);
				if (s.toStart(x, w) < 5 || open(x, w) < 4) continue;
				if (at[1] > 0) lying(x, w);
				else plinth(x, w, side);
			}
		}
	}


	/** A column that fell and broke into drums. Its foot still stands. */
	private void lying(int x, int z) {
		for (int a = -4; a <= 4; a++) {
			if (a == -2 || a == 2) continue;
			int off = a > 2 ? 1 : 0;
			for (int b = -1; b <= 1; b++) for (int y = 0; y < 3; y++) {
				if (a < -2) {
					// What still stands: a square foot and the lowest drum.
					if (y == 0) s.set(x + a, 0, z + b, MARBLE);
					continue;
				}
				if (Math.abs(b) + Math.abs(y - 1) < 2) s.set(x + a, y, z + b + off, a == -1 || a == 1 || a == 3 ? MARBLE : "quartz_pillar[axis=x]");
			}
		}
		for (int y = 1; y < 3; y++) s.set(x - 3, y, z, "quartz_pillar");
		s.set(x - 4, 1, z, "smooth_quartz_slab");
	}

	/** Somebody famous stood here. Only the feet are left. */
	private void plinth(int x, int z, int side) {
		for (int a = -2; a <= 2; a++) for (int b = -1; b <= 1; b++) {
			s.set(x + b, 0, z + a, MARBLE);
			s.set(x + b, 1, z + a, Math.abs(a) == 2 || b == 0 ? MARBLE : a == 0 ? "gold_block" : RED);
			s.set(x + b, 2, z + a, "smooth_quartz_slab");
		}
		for (int a : new int[] {-1, 1}) {
			s.set(x, 2, z + a, MARBLE);
			s.set(x - side, 2, z + a, "smooth_quartz_stairs[facing=" + (side > 0 ? "east" : "west") + "]");
			s.set(x, 3, z + a, a > 0 ? "quartz_pillar" : "smooth_quartz_slab");
		}
	}

	/** Round, with a square foot and a square head. */
	private void column(int x, int z, int high, boolean whole) {
		if (s.toStart(x, z) < 4) return;
		int wide = r < 55 ? 1 : 2;
		for (int a = -wide - 1; a <= wide + 1; a++) for (int b = -wide - 1; b <= wide + 1; b++) {
			int d = Math.abs(a) + Math.abs(b), box = Math.max(Math.abs(a), Math.abs(b));
			if (box <= wide) s.set(x + a, 0, z + b, MARBLE);
			else if (d < wide * 2 + 2) s.set(x + a, 0, z + b, "smooth_quartz_slab");
			if (d <= wide) for (int y = 1; y < high - (whole ? 0 : (a + 2 * b + 8) % 3); y++) s.set(x + a, y, z + b, "quartz_pillar");
			if (whole && box <= wide) {
				s.set(x + a, high, z + b, d <= wide ? MARBLE : "smooth_quartz_slab[type=top]");
				if (d > wide) s.set(x + a, high - 1, z + b, null == s.get(x + a, high - 1, z + b) ? "smooth_quartz_slab[type=top]" : MARBLE);
			}
		}
		if (whole) for (int a = -wide; a <= wide; a++) for (int b = -wide; b <= wide; b++) if (Math.abs(a) + Math.abs(b) > wide) {
			s.clear(x + a, high - 1, z + b);
			s.set(x + a, high, z + b, MARBLE);
		}
	}

	private void beam(int x, int z0, int z1, int y) {
		int wide = r < 55 ? 1 : 2;
		for (int z = z0; z <= z1; z++) for (int a = -wide; a <= wide; a++) {
			if (Math.abs(a) == wide && wide > 1) {
				s.set(x + a, y, z, STONE);
				s.set(x + a, y + 1, z, MARBLE);
			} else {
				s.set(x + a, y, z, STONE);
				s.set(x + a, y + 1, z, MARBLE);
			}
		}
		for (int z = z0; z <= z1; z++) for (int sgn : new int[] {-1, 1}) s.set(x + sgn * (wide + 1), y + 1, z, "smooth_quartz_slab[type=top]");
	}

	/** Ivy on what came down, and trees that look over it. */
	private void outside() {
		for (double[] t : new double[][] {{1.12, 11}, {1.24, 15}, {1.36, 12}, {1.82, 12}, {1.95, 16}, {2.07, 13}, {0.38, 13}, {0.5, 10}}) trees.cypress(Math.cos(t[0]) * (arcade + 1.5), wall + 2, Math.sin(t[0]) * (arcade + 1.5), t[1] + 2, 1.35);
	}
}
