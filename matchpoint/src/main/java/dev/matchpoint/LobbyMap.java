package dev.matchpoint;

/** Where everyone meets: a garden in the sky around one enormous tree, with a clear way to everything there is to do. */
final class LobbyMap extends Site {
	/** The middle of the paved square, and how wide it is. */
	static final int SQUARE_Z = 4, SQUARE = 10;
	/** The ring: its middle, how wide it is, and how far down the floor is. */
	static final int RING_X = -25, RING_Z = 6, RING = 7, DOWN = 4;
	/** The pitch: its middle, half of its length and width, and half of a goal. */
	static final int PITCH_X = 27, PITCH_Z = 29, PITCH_HALF = 8, PITCH_WIDE = 5, PITCH_GOAL = 1;
	/** Where people arrive. */
	static final int ARRIVE_Z = 27;
	private static final int TX = Course.TREE_X, TZ = Course.TREE_Z;
	/** Light stone for everything people walk on, a darker one for its edges, and one wood. */
	private static final String PAVE = "smooth_sandstone", EDGE = "cut_sandstone", LINE = "bricks", STONE = "stone_bricks", WOOD = "spruce_planks";
	private static final Tones TILES = Tones.of("bricks", "bricks", "bricks");
	private static final Tones ROCK = Tones.of("deepslate", "tuff", "andesite", "stone", "stone");

	LobbyMap(Sketch s) {
		super(s);
	}

	/** Everyone arrives side by side under the arch, looking at the tree. */
	static int[][] starts(int players) {
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) starts[i] = new int[] {(i % 6 % 2 == 0 ? 1 : -1) * ((i % 6 + 1) / 2), ARRIVE_Z - 1 - i / 6 * 2};
		return starts;
	}

	// The island

	private double shore(double x, double z) {
		double a = Math.atan2(z, x), d = far(x, z) - 35.5 - 1.8 * Math.sin(a * 3 + 0.6) - 1.2 * Math.sin(a * 5 + 2) - s.noise(Math.cos(a) * 14, Math.sin(a) * 14, 5, 140) * 1.4;
		// It carries the ring, the walk along the docks and the way to the pitch, too.
		d = Math.min(d, far(x - RING_X, z - RING_Z) - RING - 6);
		d = Math.min(d, Math.max(Math.abs(x - 24) - 5.5, Math.max(Lane.NORTH - 1.5 - z, z - Lane.SOUTH - 0.5)));
		// Nothing under the docks but air.
		return z > Lane.NORTH - 1 && z < Lane.SOUTH ? Math.max(d, x - Lane.FROM - 2.6) : d;
	}

	/** 0 where it has to be flat, 1 where the ground may rise. */
	private double loose(double x, double z) {
		double near = far(x, z - SQUARE_Z) - SQUARE - 4;
		near = Math.min(near, far(x - RING_X, z - RING_Z) - RING - 5);
		near = Math.min(near, far(x - TX, z - TZ) - 13);
		near = Math.min(near, Math.max(Math.abs(x) - 9, Math.abs(z - 22) - 12));
		near = Math.min(near, Math.max(Lane.FROM - 5 - x, Math.max(Lane.NORTH - 2 - z, z - Lane.SOUTH - 1)));
		for (int[] h : HOMES) near = Math.min(near, far(x - h[0], z - h[1] - (h[2] == 0 ? -4 : 4)) - 8);
		near = Math.min(near, Math.max(Math.abs(x - PITCH_X) - PITCH_HALF - 5, Math.abs(z - PITCH_Z) - PITCH_WIDE - 3));
		near = Math.min(near, far(x - Well.X, z - Well.Z) - Well.WIDE - 4);
		near = Math.min(near, far(x - Course.SKY.start().midX(), z - Course.SKY.start().midZ()) - 4);
		near = Math.min(near, ways.at(x, z) - 1.5);
		return Sketch.smooth(near, 0, 5);
	}

	/** From the square to everything else. */
	private Forms.Flat ways;
	/** Where the houses stand, and which way they look. */
	static final int[][] HOMES = {{-17, -11, 0}, {18, -12, 0}, {20, 4, 2}};

	@Override
	void draw() {
		s.bottom = -30;
		double sx = Course.SKY.start().midX(), sz = Course.SKY.start().midZ();
		Forms.Flat[] w = {way(1.7, new double[] {-SQUARE + 1, SQUARE_Z + 1}, new double[] {RING_X + RING + 3, RING_Z}), way(1.7, new double[] {SQUARE - 1, SQUARE_Z - 1}, new double[] {17, 0}, new double[] {Lane.FROM, 1}),
			way(1.4, new double[] {-5, SQUARE_Z - SQUARE + 1.5}, new double[] {-7.5, -8}, new double[] {Course.TREE.start().midX(), Course.TREE.start().midZ()}), way(1.3, new double[] {-9, -8.5}, new double[] {-20, -8.5}, new double[] {sx, sz}), way(1.5, new double[] {-6.5, SQUARE_Z + SQUARE - 3}, new double[] {-11, 18}, new double[] {Well.X, Well.Z - 5}),
			way(1.2, new double[] {18, 0}, new double[] {18, -11}), way(1.2, new double[] {20, 0}, new double[] {20, 3}), way(1.2, new double[] {-17, -8.5}, new double[] {-17, -11})};
		ways = (x, z) -> {
			double best = 99;
			for (Forms.Flat f : w) best = Math.min(best, f.at(x, z));
			return best;
		};
		isle(0, 0, 44, this::shore, 26, (x, z) -> Math.round(loose(x, z) * (0.9 + 2.4 * Math.max(0, s.noise(x, z, 11, 141) + 0.25)) * Sketch.smooth(-shore(x, z), 0.5, 4)), "grass_block", ROCK);
		shade(46, (x, z) -> s.noise(x, z, 12, 142) * 0.9 - 0.25, "grass_block", "moss_block");
		hem(46, "grass_block", "moss_block");
		pond();
		greatTree();
		paths();
		square();
		fightRing();
		docks();
		arrival();
		parkour(Course.TREE);
		parkour(Course.SKY);
		pitch();
		clouds();
		well();
		homes();
		java.util.List<int[]> rooms = new java.util.ArrayList<>();
		for (int[] h : HOMES) for (int x = h[0] - Homes.HALF + 1; x < h[0] + Homes.HALF; x++) for (int v = 1; v < Homes.DEEP; v++) for (int y = 0; y < Homes.EAVES + 6; y++) if (s.empty(x, y, h[1] + (h[2] == 0 ? -v : v))) rooms.add(new int[] {x, y, h[1] + (h[2] == 0 ? -v : v)});
		garden();
		around();
		// Trees grow next to the houses, not into them.
		for (int[] at : rooms) if (!String.valueOf(s.get(at[0], at[1], at[2])).startsWith("light")) s.clear(at[0], at[1], at[2]);
	}

	/** Around the back of the tree, with a stream that falls off the island. */
	private void pond() {
		Forms.Flat stream = way(1.7, new double[] {TX + 6, TZ - 5}, new double[] {TX + 13, TZ - 9}, new double[] {TX + 24, TZ - 17});
		s.disc(46, (x, z, d) -> {
			double from = far(x - TX, z - TZ), a = Math.toDegrees(Math.atan2(z - TZ, x - TX)), wide = 11 + s.noise(x, z, 5, 143) * 0.8;
			boolean front = a > 24 && a < 128;
			if (!(from < wide && !front) && stream.at(x, z) > 0 || s.empty(x, -1, z)) return;
			int deep = from > wide - 1.3 || stream.at(x, z) <= 0 && from > wide ? 1 : 2;
			s.open(x, z, -deep);
			for (int y = 1; y <= deep; y++) s.set(x, -y, z, "water");
			s.set(x, -deep - 1, z, "sand");
			s.floor(x, z, 0);
			s.take(x, z, 0.4);
		});
		// Over the edge.
		double dx = 0.809, dz = -0.588;
		for (int i = -1; i <= 1; i++) for (double out = 12; out < 40; out += 0.4) {
			int x = (int) Math.round(TX + 13 + dx * (out - 12) - dz * i), z = (int) Math.round(TZ - 9 + dz * (out - 12) + dx * i);
			if (!s.empty(x, -1, z)) continue;
			for (int y = 1; y <= 27 - Math.abs(i) * 4; y++) if (s.empty(x, -y, z)) s.set(x, -y, z, "water[level=8]");
			break;
		}
	}

	// The tree

	/** Its crown is as wide as the garden, and under it there's room for a way up around the trunk. */
	private void greatTree() {
		String bark = "oak_wood";
		int top = Course.TREE.steps.getLast().y() - 1;
		double[][] trunk = Forms.curve(new double[][] {{TX, -3, TZ, 5}, {TX, 1.5, TZ, 3.7}, {TX + 0.6, 7, TZ - 0.4, 3}, {TX - 0.4, 14, TZ + 0.3, 2.7}, {TX, top - 0.5, TZ, 2.5}}, 6);
		trees.wood(trunk, bark);
		for (int i = 0; i < 9; i++) {
			double a = Math.TAU * i / 9 + 0.1, reach = i % 2 == 0 ? 6.6 : 5.6;
			trees.wood(Forms.curve(new double[][] {{TX + Math.cos(a) * 1.8, 5, TZ + Math.sin(a) * 1.8, 1.5}, {TX + Math.cos(a) * 3.5, 1.4, TZ + Math.sin(a) * 3.5, 1.2}, {TX + Math.cos(a + 0.1) * reach, -1.8, TZ + Math.sin(a + 0.1) * reach, 0.6}}, 6), bark);
		}
		Tones tones = Tones.of("oak", "oak", "azalea", "flowering_azalea");
		java.util.List<Forms.Form> crown = new java.util.ArrayList<>();
		for (int ring = 0; ring < 3; ring++) {
			int count = ring == 0 ? 8 : ring == 1 ? 5 : 1;
			double out = ring == 0 ? 13.5 : ring == 1 ? 7 : 0, y = top + (ring == 0 ? 0.5 : ring == 1 ? 8.5 : 12);
			for (int i = 0; i < count; i++) {
				double a = Math.TAU * i / count + ring * 0.35, off = any(-0.7, 0.7) - (ring == 0 && i % 2 == 1 ? 1.6 : 0), up = any(-0.8, 0.8) + (ring == 0 && i % 2 == 1 ? 4.5 : 0), wide = ring == 2 ? 6 : ring == 1 ? any(4.6, 5.6) : i % 2 == 0 ? any(5.2, 6) : any(4.2, 4.9);
				double ex = TX + Math.cos(a) * (out + off), ez = TZ + Math.sin(a) * (out + off), ey = y + up;
				crown.add(Forms.egg(ex, ey, ez, wide, wide * (ring == 2 ? 0.55 : 0.62), wide));
				if (ring == 0) arm(a, out + off, top, ey, bark);
			}
		}
		Forms.Form f = Forms.rough(Forms.without(Forms.grown(0.3, crown.toArray(Forms.Form[]::new)), Forms.box(TX, top + 3, TZ, 5, 4.6, 5, 2)), s, 0.8, 2.6, 144);
		double low = top - 3, high = top + 15;
		sculpt.make(f, TX - 22, low - 3, TZ - 22, TX + 22, Math.min(Sketch.CEILING - 1, high + 1), TZ + 22, (x, y, z, up, in) -> up < -0.35 ? Trees.leaves("oak") : Trees.leaves(tones.at(s, 0.28 + up * 0.4 + (y - low) / (high - low) * 0.32, x, y, z)), false, false);
		// Four thin arms hold up what's over the lookout.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			trees.wood(Forms.curve(new double[][] {{TX + Math.cos(a) * 2, top - 1, TZ + Math.sin(a) * 2, 0.8}, {TX + Math.cos(a) * 5, top + 3.5, TZ + Math.sin(a) * 5, 0.6}, {TX + Math.cos(a) * 4, top + 9, TZ + Math.sin(a) * 4, 0.5}}, 5), bark);
		}
		// Lanterns on chains, all around under the crown.
		for (int i = 0; i < 14; i++) {
			double a = Math.TAU * i / 14 + 0.2, d = i % 2 == 0 ? 11.5 : 14.5;
			int x = (int) Math.round(TX + Math.cos(a) * d), z = (int) Math.round(TZ + Math.sin(a) * d);
			for (int y = top + 4; y > 12; y--) {
				if (!s.empty(x, y, z) || s.empty(x, y + 1, z)) continue;
				int far = 2 + i % 3;
				for (int k = 0; k < far; k++) s.set(x, y - k, z, "iron_chain[axis=y]");
				s.set(x, y - far, z, "lantern[hanging=true]");
				break;
			}
		}
	}

	/** From the trunk to one part of the crown, past everything somebody has to jump on. */
	private void arm(double a, double out, int top, double ey, String bark) {
		double[][] best = null;
		double most = -1;
		for (double off = -0.3; off <= 0.3; off += 0.1) for (double from = top - 6; from <= top - 2; from += 2) {
			double[][] line = Forms.curve(new double[][] {{TX, from, TZ, 1.2}, {TX + Math.cos(a + off) * out * 0.45, from + 2.2, TZ + Math.sin(a + off) * out * 0.45, 0.95}, {TX + Math.cos(a) * out, ey, TZ + Math.sin(a) * out, 0.6}}, 6);
			double free = 9;
			for (Course.Step p : Course.TREE.steps) for (double[] q : line) if (far(q[0] - TX, q[2] - TZ) > 3.5) free = Math.min(free, Forms.len(q[0] - p.midX(), (q[1] - p.y() - 1) * 0.8, q[2] - p.midZ()));
			if (free > most) {
				most = free;
				best = line;
			}
		}
		trees.wood(best, bark);
	}

	// What people walk on

	private void paths() {
		s.disc(44, (x, z, d) -> {
			double at = ways.at(x, z) + s.noise(x, z, 3, 145) * 0.25;
			if (at > 0.9 || !s.solid(x, s.floor(x, z) - 1, z) || far(x - TX, z - TZ) < 7) return;
			s.open(x, z, 0);
			s.set(x, -1, z, at > 0 ? EDGE : PAVE);
			s.floor(x, z, 0);
			s.take(x, z, 0.8);
		});
	}

	/** How wide the basin in the middle is. */
	private static final double BASIN = 4.4;

	/** One big circle with thin red lines in it, and a wide, low fountain in its middle, so the tree stays in view. */
	private void square() {
		s.around(0, SQUARE_Z, -1, SQUARE + 0.4, (x, z, d) -> {
			boolean line = d > SQUARE - 0.7 || Math.abs(d - BASIN - 1.2) < 0.5;
			s.open(x, z, 0);
			s.set(x, -1, z, line ? LINE : d < BASIN + 1 ? EDGE : PAVE);
			s.floor(x, z, 0);
		});
		s.take(0, SQUARE_Z, SQUARE + 1);
		s.around(0, SQUARE_Z, -1, BASIN + 0.3, (x, z, d) -> {
			if (d > BASIN - 0.9) s.set(x, 0, z, EDGE);
			else {
				s.set(x, 0, z, "water");
				s.set(x, -1, z, d < 2 ? "sea_lantern" : "prismarine_bricks");
			}
		});
		// A bowl in the middle. The water that moves isn't made of blocks, see Fountain.
		sculpt.make(Forms.turned(0, SQUARE_Z, 0, 3.4, h -> h < 1.2 ? 1.15 : 0.6), -4, 0, SQUARE_Z - 4, 4, 5, SQUARE_Z + 4, (x, y, z, up, in) -> PAVE);
		s.around(0, SQUARE_Z, -1, 2.6, (x, z, d) -> {
			if (d < 0.7) return;
			s.set(x, 2, z, d > 1.7 ? "smooth_sandstone_slab" : "water");
			if (d < 1.7) s.set(x, 1, z, PAVE);
			else s.add(x, 1, z, "smooth_sandstone_slab[type=top]");
		});
		s.set(0, 3, SQUARE_Z, "chiseled_sandstone");
		// Beds of one kind of flower each, behind a clipped hedge, and open wherever a way leaves.
		String[] kinds = {"red_tulip", "white_tulip", "pink_tulip", "oxeye_daisy"};
		s.around(0, SQUARE_Z, SQUARE + 0.5, SQUARE + 4.2, (x, z, d) -> {
			if (ways.at(x, z) < 1.9 || Math.abs(x) < 5 && z > SQUARE_Z || !on(x, z, "grass_block") && !on(x, z, "moss_block") || far(x - RING_X, z - RING_Z) < RING + 5.6) return;
			int y = s.floor(x, z);
			boolean end = ways.at(x, z) < 2.9 || Math.abs(x) < 6 && z > SQUARE_Z;
			if (d < SQUARE + 1.4 || d > SQUARE + 3.3 || end) s.set(x, y, z, Trees.leaves("azalea"));
			else {
				s.set(x, y - 1, z, "grass_block");
				s.set(x, y, z, kinds[Math.floorMod((int) Math.floor((Math.atan2(z - SQUARE_Z, x) + 0.3) / (Math.TAU / 8)), 4)]);
			}
			s.take(x, z, 0.6);
		});
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			lamp((int) Math.round(Math.cos(a) * (SQUARE - 0.4)), (int) Math.round(SQUARE_Z + Math.sin(a) * (SQUARE - 0.4)));
		}
	}

	/** An inn by the pond, a library by the docks, and a bakery on the way to the pitch. */
	private void homes() {
		Homes homes = new Homes(s);
		for (int i = 0; i < HOMES.length; i++) {
			int[] h = HOMES[i];
			Mason.Plot p = new Mason.Plot(s, h[0], 0, h[1], h[2]);
			if (i == 0) homes.inn(p);
			else if (i == 1) homes.library(p);
			else homes.bakery(p);
			for (int u = -Homes.HALF - 2; u <= Homes.HALF + 2; u++) for (int v = -3; v <= Homes.DEEP + 2; v++) s.take(p.wx(u, v), p.wz(u, v), 0.8);
		}
	}

	private void lamp(int x, int z) {
		int y = s.floor(x, z);
		if (!s.solid(x, y - 1, z)) return;
		s.set(x, y, z, "sandstone_wall");
		s.column(x, y + 1, y + 2, z, "spruce_fence");
		s.set(x, y + 3, z, "lantern");
		s.light(x, y + 2, z + 1, 14);
		s.take(x, z, 1.2);
	}

	// Quick PvP

	/** A round pit of sand, two steps for whoever watches, and a ring of columns. */
	private void fightRing() {
		s.around(RING_X, RING_Z, -1, RING + 4.4, (x, z, d) -> {
			if (d <= RING + 0.4) {
				for (int y = -DOWN; y < 12; y++) s.clear(x, y, z);
				s.set(x, -DOWN - 1, z, d < 1.3 || Math.abs(d - 4) < 0.5 ? "smooth_red_sandstone" : "smooth_sandstone");
				for (int y = -DOWN - 2; y > -DOWN - 5; y--) s.set(x, y, z, "sandstone");
				s.floor(x, z, -DOWN);
			} else if (d <= RING + 1.5) {
				for (int y = -DOWN - 1; y < 0; y++) s.set(x, y, z, y == -1 ? LINE : y == -3 ? "chiseled_sandstone" : EDGE);
				s.open(x, z, 0);
				s.floor(x, z, 0);
			} else {
				s.set(x, -1, z, d > RING + 3.6 ? LINE : PAVE);
				s.open(x, z, 0);
				s.floor(x, z, 0);
			}
		});
		int count = 14;
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + 0.5) / count;
			int x = (int) Math.round(RING_X + Math.cos(a) * (RING + 3)), z = (int) Math.round(RING_Z + Math.sin(a) * (RING + 3));
			// Open towards the square.
			if (apart(a, 0) < 0.5) continue;
			s.set(x, 0, z, "chiseled_sandstone");
			s.column(x, 1, 5, z, "cut_sandstone");
			s.set(x, 5, z, "chiseled_sandstone");
			if (i % 3 == 0) {
				int bx = (int) Math.round(RING_X + Math.cos(a) * (RING + 2)), bz = (int) Math.round(RING_Z + Math.sin(a) * (RING + 2));
				s.add(bx, 4, bz, "red_wall_banner[facing=" + facing(-Math.cos(a), -Math.sin(a)) + "]");
			}
		}
		s.around(RING_X, RING_Z, RING + 2.1, RING + 3.9, (x, z, d) -> {
			double a = Math.atan2(z - RING_Z, x - RING_X);
			if (apart(a, 0) < 0.56) return;
			s.set(x, 6, z, "smooth_sandstone");
			s.set(x, 7, z, d > RING + 2.6 && d < RING + 3.5 ? "bricks" : "brick_slab");
		});
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.35;
			s.light((int) Math.round(RING_X + Math.cos(a) * (RING - 0.2)), -2, (int) Math.round(RING_Z + Math.sin(a) * (RING - 0.2)), 14);
		}
		s.take(RING_X, RING_Z, RING + 4.5);
	}

	// Practice

	/** One long walk along the shore, and four docks off it, far from each other. */
	private void docks() {
		s.lane(Lane.FROM, Lane.NORTH + 2, Lane.FROM, Lane.SOUTH - 2, 3.5);
		for (Lane lane : Lane.values()) s.lane(Lane.FROM, lane.z, Lane.END, lane.z, 2.6);
		for (int z = Lane.NORTH; z <= Lane.SOUTH - 1; z++) for (int x = Lane.FROM - 2; x <= Lane.FROM + 2; x++) {
			s.open(x, z, 0);
			s.set(x, -1, z, x == Lane.FROM - 2 || x == Lane.FROM + 2 || z == Lane.NORTH || z == Lane.SOUTH - 1 ? EDGE : PAVE);
			for (int y = -2; y > -6; y--) s.add(x, y, z, y > -4 ? STONE : "stone");
			s.floor(x, z, 0);
		}
		for (Lane lane : Lane.values()) {
			for (int x = Lane.FROM; x <= Lane.END; x++) for (int side = -1; side <= 1; side++) {
				s.open(x, lane.z + side, 0);
				s.set(x, -1, lane.z + side, x == Lane.END ? "stripped_spruce_wood" : side == 0 ? "birch_planks" : WOOD);
				s.floor(x, lane.z + side, 0);
			}
			for (int side : new int[] {-2, 2}) {
				int z = lane.z + side;
				for (int y = -5; y <= 0; y++) s.set(Lane.END, y, z, "stripped_spruce_log");
				s.set(Lane.END, 1, z, "lantern");
				s.light(Lane.END, 2, z, 14);
				for (int x = Lane.FROM + 4; x < Lane.END; x += 3) for (int y = -4; y < 0; y++) s.add(x, y, z, "stripped_spruce_log");
			}
			s.set(lane.start()[0], 0, lane.z, "heavy_weighted_pressure_plate");
			int[] goal = lane.goal();
			switch (lane) {
				case BOW -> {
					for (int[] at : Lane.TARGETS) {
						rock(at[0], at[1] - 1, at[2], 1.9, 3.4);
						s.set(at[0], at[1] - 1, at[2], "hay_block[axis=y]");
						s.set(at[0], at[1], at[2], "target");
					}
					// A beam between two rocks, and one more target that goes back and forth under it.
					for (int side : new int[] {-1, 1}) {
						int z = lane.z + side * (Lane.SWING + 3);
						rock(Lane.RAIL, Lane.HIGH - 1, z, 2.2, 5);
						s.column(Lane.RAIL, Lane.HIGH - 1, Lane.HIGH + 2, z, "stripped_spruce_log");
						s.set(Lane.RAIL, Lane.HIGH + 3, z, "lantern");
					}
					for (int z = lane.z - Lane.SWING - 2; z <= lane.z + Lane.SWING + 2; z++) s.set(Lane.RAIL, Lane.HIGH + 2, z, "stripped_spruce_log[axis=z]");
				}
				case BRIDGING -> platform(goal[0], goal[1], goal[2], 3.3, "light_blue", "smooth_quartz");
				case FIREBALLS -> {
					for (int[] at : Lane.PLATFORMS) platform(at[0], at[1], lane.z, at[2] / 10.0, "orange", at[0] == goal[0] ? "gold_block" : "smooth_quartz");
				}
				case BEDS -> {
					int from = Lane.END;
					for (int i = 0; i < Lane.ISLES.length; i++) {
						int at = Lane.ISLES[i];
						isle(at, lane.z, 6.5, blot(at, lane.z, 5.4, 0.1, 146 + i * 20), 6, (x, z) -> 0, "grass_block", ROCK);
						for (int x = from + 1; x < at - 3; x++) for (int side = -1; side <= 1; side++) if (s.empty(x, -1, lane.z + side)) s.set(x, -1, lane.z + side, "spruce_slab[type=top]");
						from = at + 3;
					}
				}
			}
		}
	}

	/** A small piece of rock that hangs in the air. Its top is at y, which is the first open air. */
	private void rock(double cx, int y, double cz, double wide, double deep) {
		sculpt.make(Forms.turned(cx, cz, y - deep, y - 0.5, h -> 0.35 + wide * Math.pow(Sketch.clamp((h - y + deep) / deep, 0, 1), 0.7)), cx - wide - 1, y - deep, cz - wide - 1, cx + wide + 1, y - 1, cz + wide + 1, (x, h, z, up, in) -> h == y - 1 ? "moss_block" : ROCK.at(s, 0.4 + (h - y + deep) / deep * 0.5, x, h, z), false, false);
	}

	/** A small round place to reach. */
	private void platform(int cx, int y, int cz, double size, String color, String middle) {
		sculpt.make(Forms.turned(cx, cz, y - 5, y - 1.5, h -> 0.4 + (size - 0.4) * Math.pow(Sketch.clamp((h - y + 5) / 3.5, 0, 1), 0.8)), cx - 4, y - 5, cz - 4, cx + 4, y - 2, cz + 4, (x, h, z, up, in) -> ROCK.at(s, 0.6, x, h, z), true, false);
		s.around(cx, cz, -1, size, (x, z, d) -> {
			s.set(x, y - 1, z, d > size - 0.9 ? color + "_concrete" : d < 1.1 ? middle : "smooth_quartz");
			s.floor(x, z, y);
		});
	}

	// Arriving

	/** A round terrace with a gate behind whoever just came, and a wide way between cherry trees to the square. */
	private void arrival() {
		for (int z = SQUARE_Z + SQUARE - 1; z <= ARRIVE_Z + 6; z++) for (int x = -7; x <= 7; x++) {
			double d = far(x, z - ARRIVE_Z);
			boolean round = d < 6.6;
			if (!round && Math.abs(x) > 3 || far(x, z - SQUARE_Z) < SQUARE + 0.4 && !round) continue;
			boolean line = round ? d > 5.7 && (Math.abs(x) > 3 || z > ARRIVE_Z) : Math.abs(x) == 3;
			// Diamonds down the middle, and a star where people arrive.
			double ray = Math.abs(Math.IEEEremainder(Math.atan2(z - ARRIVE_Z, x), Math.TAU / 8)) * 8 / Math.PI;
			int along = Math.floorMod(z - ARRIVE_Z + 9, 6) - 3, diamond = Math.abs(x) + Math.abs(along);
			boolean inlay = round ? d < 4.4 * (1 - ray) + 0.9 : diamond == 1 || diamond == 2;
			s.open(x, z, 0);
			s.set(x, -1, z, line || inlay && round && d < 1 || !round && diamond == 0 ? LINE : inlay ? EDGE : round && d > 4.6 && d < 5.3 ? EDGE : PAVE);
			for (int y = -2; y > -5; y--) s.add(x, y, z, "stone");
			s.floor(x, z, 0);
		}
		s.take(0, ARRIVE_Z - 2, 8);
		// A low hedge on both sides, flowers behind it, and the trees.
		for (int z = SQUARE_Z + SQUARE + 3; z <= ARRIVE_Z - 7; z++) for (int sgn : new int[] {-1, 1}) {
			for (int u = 4; u <= 6; u++) {
				int x = sgn * u, y = s.floor(x, z);
				if (ways.at(x, z) < 1.4 || !s.solid(x, y - 1, z)) continue;
				s.set(x, y, z, u == 4 ? Trees.leaves("azalea") : u == 5 ? "pink_tulip" : "oxeye_daisy");
				if (u > 4) s.set(x, y - 1, z, "grass_block");
			}
		}
		int n = 0;
		for (int z : new int[] {SQUARE_Z + SQUARE + 4, ARRIVE_Z - 4}) for (int sgn : new int[] {-1, 1}) {
			int x = sgn * (n < 2 ? 9 : 10);
			if (ways.at(x, z) < 2) x += sgn * 3;
			trees.cherry(x, s.floor(x, z), z, 0.85 + 0.12 * (n % 3), sgn > 0 ? 0 : Math.PI);
			s.take(x, z, 3);
			n++;
		}
		// The gate: four pillars, and a roof of its own.
		int z = ARRIVE_Z + 4;
		// Urns with flowers on both sides of where everyone arrives.
		for (int sgn : new int[] {-1, 1}) for (int d : new int[] {-3, 1}) {
			int x = sgn * 5;
			if (far(x, d) > 6.2 || !s.empty(x, 0, ARRIVE_Z + d)) continue;
			s.set(x, 0, ARRIVE_Z + d, "chiseled_sandstone");
			s.set(x, 1, ARRIVE_Z + d, Trees.leaves("flowering_azalea"));
		}
		for (int side : new int[] {-1, 1}) {
			for (int u = 4; u <= 5; u++) for (int d = -1; d <= 2; d++) for (int y = -4; y < 6; y++) s.set(side * u, y, z + d, y == 0 || y == 5 ? "chiseled_sandstone" : d == -1 || d == 2 ? EDGE : PAVE);
			for (int d = -1; d <= 2; d++) {
				s.set(side * 3, 5, z + d, "sandstone_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=top]");
				s.set(side * 6, 0, z + d, Trees.leaves("azalea"));
			}
			s.set(side * 4, 3, z - 2, "red_wall_banner[facing=north]");
			s.light(side * 2, 3, z, 14);
		}
		for (int x = -5; x <= 5; x++) for (int d = -1; d <= 2; d++) s.set(x, 6, z + d, d == -1 || d == 2 ? "stripped_spruce_log[axis=x]" : WOOD);
		Mason mason = new Mason(s);
		Mason.Plot p = new Mason.Plot(s, 0, 6, z + 2, 0);
		mason.gable(p, -5, 0, 5, 3, 1, 4, 1.4, 1.2, Mason.SWEPT, TILES, "dark_oak_planks");
		mason.gableEnds(p, -5, 0, 5, 3, 1, 4, 1.4, Mason.SWEPT, "smooth_sandstone", null);
		s.set(0, 5, z, "lantern[hanging=true]");
	}

	// The way up

	private void parkour(Course way) {
		boolean tree = way == Course.TREE;
		Course.Step before = null;
		for (Course.Step step : way.steps) {
			if (before != null) room(before, step);
			before = step;
		}
		for (Course.Step p : way.steps) {
			int x1 = p.x() + p.wide() - 1, z1 = p.z() + p.wide() - 1, y = p.y() - 1;
			for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) {
				s.set(x, y, z, switch (p.kind()) {
					case STONE -> "smooth_sandstone";
					case WOOD -> "stripped_oak_wood";
					case BRANCH -> "stripped_oak_wood";
					case LAMP -> "ochre_froglight";
					case SLATE -> "polished_deepslate";
					case GLASS -> "light_blue_stained_glass";
					case COPPER -> "waxed_oxidized_cut_copper";
					case PEARL -> "verdant_froglight";
					case REST -> p == way.start() || !tree ? "smooth_quartz" : WOOD;
					case TOP -> tree ? WOOD : "smooth_quartz";
				});
			}
			int mx = (int) Math.round(p.midX()), mz = (int) Math.round(p.midZ());
			// Whatever is on the tree grows out of it.
			if (tree && (p.kind() == Course.Kind.WOOD || p.kind() == Course.Kind.BRANCH || p.kind() == Course.Kind.LAMP)) {
				// A branch that starts lower down on the trunk and gets thinner on its way out.
				double a = Math.atan2(p.midZ() - TZ, p.midX() - TX), out = far(p.midX() - TX, p.midZ() - TZ), cx = Math.cos(a), cz = Math.sin(a), end = Math.max(2.5, out - p.wide() * 0.2);
				if (out > 3.4) trees.wood(Forms.curve(new double[][] {{TX + cx * 1.6, y - 2.6, TZ + cz * 1.6, 1.05}, {TX + cx * (1.6 + end) / 2, y - 2, TZ + cz * (1.6 + end) / 2, 0.75}, {TX + cx * end, y - 0.9, TZ + cz * end, 0.5}}, 5), "oak_wood");
				for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) s.set(x, y, z, p.kind() == Course.Kind.LAMP ? "shroomlight" : p.kind() == Course.Kind.BRANCH ? "stripped_oak_wood" : "brown_mushroom_block");
			}
			switch (p.kind()) {
				// Stones stand on the bottom of the pond.
				case STONE -> {
					for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) for (int k = y - 1; k > -5; k--) {
						if (s.solid(x, k, z)) break;
						s.set(x, k, z, EDGE);
					}
				}
				case WOOD -> {
					for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) s.add(x, y - 1, z, "smooth_sandstone_slab[type=top]");
				}
				case SLATE -> s.set(mx, y - 1, mz, "polished_deepslate_slab[type=top]");
				case REST -> {
					if (p == way.start()) break;
					if (!tree) {
						rock(mx, y, mz, 1.7, 4);
						break;
					}
					for (int[] side : SIDES) for (int k = -1; k <= 1; k++) s.set(mx + side[0] * 2 + (side[0] == 0 ? k : 0), y, mz + side[1] * 2 + (side[1] == 0 ? k : 0), "spruce_slab[type=top]");
					sculpt.make(Forms.turned(mx, mz, y - 3.5, y - 0.6, h -> 0.3 + 1.9 * (h - y + 3.5) / 2.9), mx - 3, y - 4, mz - 3, mx + 3, y - 1, mz + 3, (a, b, c, up, in) -> WOOD);
				}
				case TOP -> {
					if (tree) lookout(y);
					else summit(mx, y + 1, mz);
				}
				default -> {
				}
			}
			if (p == way.start()) s.take(mx, mz, 2.4);
			if (p.rest()) s.set(mx, p.y(), mz, p.kind() == Course.Kind.TOP ? "light_weighted_pressure_plate" : "heavy_weighted_pressure_plate");
			s.light(mx, p.y() + 1, mz, 11);
		}
	}

	/** Nothing hangs in the way between these two. */
	private void room(Course.Step a, Course.Step b) {
		for (double t = 0; t <= 1; t += 0.08) {
			double x = a.midX() + (b.midX() - a.midX()) * t, z = a.midZ() + (b.midZ() - a.midZ()) * t;
			int low = Math.min(a.y(), b.y()), high = Math.max(a.y(), b.y()) + 4;
			for (int px = (int) Math.floor(x - 1.4); px <= x + 1.4; px++) for (int pz = (int) Math.floor(z - 1.4); pz <= z + 1.4; pz++) for (int y = low; y <= high; y++) {
				String there = s.get(px, y, pz);
				if (there != null && !there.startsWith("water") && far(px - TX, pz - TZ) > 3.4) s.clear(px, y, pz);
			}
		}
	}

	/** Where the hard one ends: an island of its own, with a cherry tree and a view. */
	private void summit(int x, int y, int z) {
		isle(x + 3, z - 3, 7.5, blot(x + 3, z - 3, 6.2, 0.14, 147), 9, (a, b) -> y, "grass_block", ROCK);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
			s.set(x + dx, y - 1, z + dz, Math.max(Math.abs(dx), Math.abs(dz)) == 2 ? "polished_andesite" : "smooth_quartz");
			for (int k = 0; k < 4; k++) s.clear(x + dx, y + k, z + dz);
		}
		trees.cherry(x + 5.5, y, z - 5.5, 0.8);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int k = 0; k < 4; k++) s.clear(x + dx, y + k, z + dz);
	}

	/** The end of it: a round deck around the top of the trunk, with a pointed roof and a rail with a gap in it. */
	private void lookout(int y) {
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			double d = far(x, z);
			if (d > 3.7) continue;
			for (int k = 1; k <= 5; k++) s.clear(TX + x, y + k, TZ + z);
			s.set(TX + x, y, TZ + z, d > 2.9 ? "stripped_spruce_wood" : WOOD);
			if (d > 2.9 && !(x < -2 && Math.abs(z) <= 1)) s.set(TX + x, y + 1, TZ + z, "spruce_fence");
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * (i + 0.5) / 6;
			s.column(TX + (int) Math.round(Math.cos(a) * 3), y + 1, y + 4, TZ + (int) Math.round(Math.sin(a) * 3), "spruce_fence");
		}
		new Mason(s).cone(TX, y + 4.5, TZ, 4.4, 4.2, Tones.of("waxed_oxidized_cut_copper"), "waxed_oxidized_cut_copper");
		s.set(TX, y + 9, TZ, "gold_block");
		s.set(TX, y + 4, TZ, "lantern[hanging=true]");
		s.set(TX, y + 5, TZ, "spruce_planks");
	}

	/** Two goals and a slime ball, half on the island and half over the edge. */
	private void pitch() {
		int cx = PITCH_X, cz = PITCH_Z, far = PITCH_HALF + 3, wide = PITCH_WIDE + 1;
		for (int x = -far; x <= far; x++) for (int z = -wide; z <= wide; z++) {
			for (int k = 0; k < 9; k++) s.clear(cx + x, k, cz + z);
			boolean in = Math.abs(x) <= PITCH_HALF && Math.abs(z) <= PITCH_WIDE;
			boolean line = in && (Math.abs(x) == PITCH_HALF || Math.abs(z) == PITCH_WIDE || x == 0 || Math.abs(far(x, z) - 2.6) < 0.45);
			s.set(cx + x, -1, cz + z, !in ? PAVE : line ? "white_concrete" : Math.floorMod(Math.floorDiv(x + PITCH_HALF, 2), 2) == 0 ? "grass_block" : "moss_block");
			// Rock that carries it where there's no island under it.
			double t = Math.max(Math.abs(x) / (far + 1.0), Math.abs(z) / (wide + 1.0));
			int down = (int) Math.round(2 + 9 * Math.pow(1 - t * t, 0.8) + s.noise(cx + x, cz + z, 4, 148) * 2);
			for (int k = 2; k <= down; k++) s.add(cx + x, -k, cz + z, k == 2 ? "dirt" : ROCK.at(s, 0.9 - k * 0.06, cx + x, -k / 2, cz + z));
			s.floor(cx + x, cz + z, 0);
		}
		for (int side : new int[] {-1, 1}) {
			String team = side < 0 ? "red" : "blue";
			for (int k = 1; k <= 3; k++) for (int z = -PITCH_GOAL - 1; z <= PITCH_GOAL + 1; z++) {
				boolean post = Math.abs(z) == PITCH_GOAL + 1;
				int x = cx + side * (PITCH_HALF + k);
				if (!post) s.set(x, -1, cz + z, team + "_concrete");
				for (int y = 0; y <= 3; y++) {
					if (k == 1 && (post || y == 3)) s.set(x, y, cz + z, "white_concrete");
					else if (post || y == 3 || k == 3) s.set(x, y, cz + z, "white_stained_glass");
				}
			}
			for (int z = -wide; z <= wide; z++) if (Math.abs(z) > PITCH_GOAL + 1) board(cx + side * (PITCH_HALF + 1), cz + z);
		}
		// The way in is on the side of the docks.
		for (int x = -PITCH_HALF; x <= PITCH_HALF; x++) for (int side : new int[] {-1, 1}) if (side > 0 || Math.abs(x + 1) > 1) board(cx + x, cz + side * wide);
		for (int side : new int[] {-1, 1}) for (int z : new int[] {-wide, wide}) {
			int x = cx + side * (PITCH_HALF + 1);
			s.column(x, 0, 3, cz + z, "stripped_spruce_log[axis=y]");
			s.set(x, 4, cz + z, "lantern");
			s.light(x, 3, cz + z, 14);
		}
		// Two rows of seats on the far side.
		for (int x = -PITCH_HALF; x <= PITCH_HALF; x++) for (int row = 0; row < 2; row++) {
			int z = cz + wide + 1 + row;
			for (int y = row - 1; y > -3; y--) s.set(cx + x, y, z, y == -1 ? EDGE : "stone");
			s.set(cx + x, row, z, "spruce_stairs[facing=south]");
		}
		s.lane(cx - 1, 16, cx - 1, cz - wide, 2.2);
		for (int z = 17; z < cz - wide; z++) for (int x = cx - 2; x <= cx; x++) {
			s.open(x, z, 0);
			s.set(x, -1, z, WOOD);
			for (int k = 2; k < 5; k++) s.add(x, -k, z, "stone");
			s.floor(x, z, 0);
		}
		for (int x = -far; x <= far; x++) for (int z = -wide; z <= wide; z++) s.take(cx + x, cz + z, 0.6);
	}

	/** A piece of the wall around it, too high to jump over. */
	private void board(int x, int z) {
		s.set(x, 0, z, EDGE);
		s.set(x, 1, z, "brick_slab[type=bottom]");
	}

	/** A round shaft through the island and far below it, with floors of glass and water at the end. */
	private void well() {
		int cx = Well.X, cz = Well.Z;
		s.around(cx, cz, -1, Well.WIDE + 2.6, (x, z, d) -> {
			boolean in = d <= Well.WIDE, wall = !in && d <= Well.WIDE + 1.1;
			for (int y = in ? -Well.END : 0; y < 9; y++) s.clear(x, y, z);
			if (in) {
				for (int y = -Well.WATER; y > -Well.END; y--) s.set(x, y, z, "water");
				s.set(x, -Well.END, z, d < 1.2 ? "sea_lantern" : "dark_prismarine");
				s.set(x, -Well.END - 1, z, "dark_prismarine");
				return;
			}
			s.set(x, -1, z, wall ? "polished_andesite" : PAVE);
			for (int y = -2; y > -4; y--) s.add(x, y, z, "stone");
			s.floor(x, z, 0);
			if (!wall) return;
			double a = Math.atan2(z - cz, x - cx);
			for (int y = -2; y >= -Well.END - 1; y--) {
				int k = Math.floorMod(2 - y, 9);
				// Windows on four sides, and a band of light over every floor.
				boolean window = y < -14 && k > 2 && k < 7 && Math.abs(Math.sin(a * 2)) < 0.36;
				s.set(x, y, z, window ? "light_blue_stained_glass" : k <= 1 ? "polished_deepslate" : "deepslate_tiles");
			}
		});
		for (int y = 5; y < Well.END; y += 5) for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i;
			s.set(cx + (int) Math.round(Math.cos(a) * (Well.WIDE + 0.6)), -y, cz + (int) Math.round(Math.sin(a) * (Well.WIDE + 0.6)), "shroomlight");
		}
		Well.floors(Well.holes(s.random), s.random).forEach((at, block) -> {
			if (block.equals("air")) s.clear(cx + at[0], at[1], cz + at[2]);
			else s.set(cx + at[0], at[1], cz + at[2], block);
		});
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i;
			int x = cx + (int) Math.round(Math.cos(a) * (Well.WIDE + 2.2)), z = cz + (int) Math.round(Math.sin(a) * (Well.WIDE + 2.2));
			for (int y = -3; y < 0; y++) s.add(x, y, z, STONE);
			s.set(x, 0, z, "chiseled_sandstone");
			s.column(x, 1, 6, z, EDGE);
			s.set(x, 6, z, "chiseled_sandstone");
			s.light(x, 4, z + 1, 13);
		}
		// A roof on four pillars, so that everyone finds it.
		sculpt.make(Forms.both(Forms.drum(cx, 6.5, cz, 7.5, Well.WIDE + 3, Well.WIDE + 3), (x, y, z) -> Well.WIDE + 0.6 - far(x - cx, z - cz)), cx - 9, 6, cz - 9, cx + 9, 8, cz + 9, (x, y, z, up, in) -> PAVE);
		new Mason(s).cone(cx, 7.5, cz, Well.WIDE + 3.6, 6.5, TILES, "dark_oak_planks");
		s.set(cx, 14, cz, "gold_block");
		s.take(cx, cz, Well.WIDE + 4);
	}

	// Everything that grows

	private void garden() {
		double[][] at = {{-28, -13, 1.1, 0}, {-5, 34, 0.9, 1}, {-31, 22, 0.95, 0}, {21, -25, 0.95, 0}, {-22, 17, 0.7, 2}, {9, -9, 0.6, 2}, {11, 34, 0.8, 1}, {-26, 29, 0.8, 1}, {-9, -2.5, 0.6, 2}, {27, -23, 0.7, 1}};
		for (double[] t : at) {
			int x = (int) Math.round(t[0]), z = (int) Math.round(t[1]), y = s.floor(x, z);
			if (!s.solid(x, y - 1, z) || !s.free(x, z, 1.2) || shore(x, z) > -1.5) continue;
			if (t[3] == 0) trees.oak(x, y, z, t[2], "oak_wood", "oak", "oak", "azalea");
			else if (t[3] == 1) trees.birch(x, y, z, 11 * t[2], 3.6 * t[2], "birch", "birch", "birch");
			else trees.cherry(x, y, z, t[2]);
			s.take(x, z, 3);
		}
		for (double[] t : new double[][] {{-33, 14, 2}, {-19, -24, 2.4}, {4, 35, 1.8}, {24, -21, 1.6}}) if (shore(t[0], t[1]) < -0.5 && s.free(t[0], t[1], 1.5)) {
			rocks.outcrop(t[0], s.floor((int) t[0], (int) t[1]) - 0.8, t[1], t[2], t[2] * 1.5, Rocks.GRAY);
			s.take(t[0], t[1], 3);
		}
		// Flowers of one kind to a patch, and only where nobody walks.
		s.disc(40, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!s.free(x, z, 0.8) || !s.empty(x, y, z) || !on(x, z, "grass_block") && !on(x, z, "moss_block")) return;
			double patch = s.noise(x, z, 6, 149);
			if (patch > 0.42 && s.random.nextInt(100) < 42) s.set(x, y, z, s.noise(x, z, 17, 150) > 0 ? "oxeye_daisy" : "cornflower");
			else if (patch < -0.4 && s.random.nextInt(100) < 25) s.set(x, y, z, "short_grass");
		});
		s.glow(8, 3, 9);
		for (int x = -PITCH_HALF; x <= PITCH_HALF; x++) for (int z = -PITCH_WIDE; z <= PITCH_WIDE; z++) for (int y = 0; y < 3; y++) s.clear(PITCH_X + x, y, PITCH_Z + z);
	}

	/** Four islands further away, each with one thing on it, and a balloon. */
	private void around() {
		double[][] isles = {{-55, 4, -33, 9}, {32, 10, -55, 8.5}, {-52, -8, 36, 8}, {6, -5, 64, 8.5}};
		for (int i = 0; i < isles.length; i++) {
			double[] at = isles[i];
			int y = (int) at[1];
			isle(at[0], at[2], at[3] * 1.25, blot(at[0], at[2], at[3], 0.2, 151 + i), at[3] * 1.5, (x, z) -> y, "grass_block", ROCK);
			if (i % 2 == 0) trees.oak(at[0], y, at[2], 1.3, "oak_wood", "oak", "oak", "azalea");
			else trees.cherry(at[0], y, at[2], 1.15);
		}
		balloon(-40, 17, -48, 6.5);
	}

	private void clouds() {
		for (int i = 0; i < 7; i++) {
			double a = Math.TAU * (i + 0.3) / 7 + any(-0.2, 0.2), d = any(24, 50), x = Math.cos(a) * d, z = Math.sin(a) * d, y = -30 + any(0, 5), size = any(8, 12), turn = any(0, Math.PI), c = Math.cos(turn), sn = Math.sin(turn);
			Forms.Form[] puffs = new Forms.Form[6];
			for (int j = 0; j < puffs.length; j++) {
				double along = (j - 2.5) / 2.5, big = size * (0.62 - 0.36 * along * along) * any(0.85, 1.15), off = any(-0.2, 0.2) * size;
				puffs[j] = Forms.egg(x + c * along * size - sn * off, y, z + sn * along * size + c * off, big, big * 0.6, big * 0.8);
			}
			sculpt.make(Forms.both(Forms.grown(0.8, puffs), Forms.above(y - 1)), x - size * 2, y - 2, z - size * 2, x + size * 2, y + size, z + size * 2, (p, h, q, up, in) -> in > 1.6 ? null : "white_wool", false, false);
		}
	}

	private void balloon(double x, int y, double z, double wide) {
		double cy = y + wide * 1.9;
		sculpt.make((a, b, c) -> {
			double h = (b - cy) / wide, w = h > 0 ? Math.sqrt(Math.max(0, 1 - h * h)) : Math.pow(Math.max(0, 1 + h / 1.45), 0.62);
			return Math.max((far(a - x, c - z) - wide * w) * 0.8, cy - wide * 1.25 - b);
		}, x - wide - 1, cy - wide * 1.3, z - wide - 1, x + wide + 1, cy + wide + 1, z + wide + 1, (a, b, c, up, in) -> in > 1.6 ? null : Math.floorMod((int) Math.floor((Math.atan2(c - z, a - x) + Math.PI) / Math.TAU * 11.999), 2) == 0 ? "red_wool" : "white_wool", true, false);
		int bx = (int) Math.round(x), bz = (int) Math.round(z);
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) {
			s.set(bx + a, y - 1, bz + c, WOOD);
			if (a != 0 || c != 0) s.set(bx + a, y, bz + c, WOOD);
			if (a != 0 && c != 0) s.column(bx + a, y + 1, (int) (cy - wide * 1.25), bz + c, "spruce_fence");
		}
	}
}
