package dev.matchpoint;

import java.util.List;

/** Where everyone meets: a garden in the sky with one enormous tree, a ring to fight in, and docks over the void. */
final class LobbyMap extends PartyMaps {
	/** The middle of the paved square, and how wide it is. */
	static final int SQUARE_Z = 4, SQUARE = 10;
	/** The ring: its middle, how wide it is, and how far down the floor is. */
	static final int RING_X = -20, RING_Z = 9, RING = 7, DOWN = 4;
	/** The pitch: its middle, half of its length and width, and half of a goal. */
	static final int PITCH_X = 23, PITCH_Z = 26, PITCH_HALF = 8, PITCH_WIDE = 5, PITCH_GOAL = 1;
	/** Where people arrive. */
	static final int ARRIVE_Z = 20;
	private static final int TX = Course.TREE_X, TZ = Course.TREE_Z;

	LobbyMap(Sketch s) {
		super(s, 1);
	}

	/** Everyone arrives side by side under the arch, looking at the tree. */
	static int[][] starts(int players) {
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) starts[i] = new int[] {(i % 6 % 2 == 0 ? 1 : -1) * ((i % 6 + 1) / 2) - (i % 6 == 5 ? 0 : 0), ARRIVE_Z - 1 - i / 6 * 2};
		return starts;
	}

	private double rim(double a) {
		double x = Math.cos(a) * 14, z = Math.sin(a) * 14;
		return 31.5 + s.noise(x, z, 9, 40) * 2.2 + s.noise(x, z, 4, 41) * 1.1;
	}

	/** 0 where it has to be flat, 1 where the ground may do what it likes. */
	private double loose(double x, double z) {
		double near = Math.hypot(x, z - SQUARE_Z) - SQUARE - 1.5;
		near = Math.min(near, Math.hypot(x - RING_X, z - RING_Z) - RING - 3);
		near = Math.min(near, Math.hypot(x - TX, z - TZ) - 12.5);
		near = Math.min(near, fromLine(x, z, 0, SQUARE_Z, 0, ARRIVE_Z + 2) - 5);
		near = Math.min(near, fromLine(x, z, 0, SQUARE_Z, RING_X, RING_Z) - 3);
		near = Math.min(near, Math.max(19 - x, Math.abs(z) - 17));
		near = Math.min(near, Math.max(Math.abs(x - PITCH_X) - PITCH_HALF - 4, Math.abs(z - PITCH_Z) - PITCH_WIDE - 2));
		near = Math.min(near, Math.hypot(x - Well.X, z - Well.Z) - Well.WIDE - 2.5);
		near = Math.min(near, fromLine(x, z, -5, 12, Well.X, Well.Z) - 2.5);
		near = Math.min(near, Math.hypot(x - Course.SKY.start().midX(), z - Course.SKY.start().midZ()) - 4);
		return Sketch.smooth(near, 0, 6);
	}

	void draw() {
		s.bottom = -30;
		land();
		pond();
		greatTree();
		square();
		fightRing();
		docks();
		arrival();
		parkour(Course.TREE);
		parkour(Course.SKY);
		pitch();
		well();
		garden();
		around();
	}

	// The island

	private void land() {
		s.disc(38, (x, z, d) -> {
			double edge = rim(Math.atan2(z, x));
			if (d > edge) return;
			double t = d / edge;
			int h = (int) Math.round(loose(x, z) * (1.1 + 2.3 * (s.rough(x, z, 9, 42) + 0.35)) * (1 - 0.35 * Sketch.smooth(d, edge - 5, edge)));
			h = Math.max(0, h);
			double keel = 2.2 + 21 * Math.pow(1 - Math.pow(t, 1.7), 1.25) + s.noise(x, z, 5, 43) * 3 * (1 - t) + Math.max(0, s.noise(x, z, 3, 44)) * 9 * (1 - t * t);
			int down = (int) Math.round(keel);
			for (int y = h - 1; y >= -down; y--) {
				int k = h - 1 - y;
				s.set(x, y, z, k == 0 ? s.noise(x, z, 6, 45) > 0.55 ? "moss_block" : "grass_block" : k <= 2 ? "dirt" : fade((k - 3) / 17.0 + s.cloud(x, y, z, 3, 46) * 0.22, "stone", "stone", "andesite", "tuff", "deepslate"));
			}
			s.floor(x, z, h);
			// Roots and vines under the edge.
			if (chance(t > 0.8 ? 0.2 : 0.06)) {
				boolean vine = chance(0.7);
				for (int k = 1; k <= 1 + s.random.nextInt(vine ? 5 : 3); k++) s.add(x, -down - k, z, vine ? "cave_vines_plant[berries=" + chance(0.3) + "]" : "rooted_dirt");
			}
		});
	}

	/** Around the back of the tree, with a stream that falls off the island. */
	private void pond() {
		s.disc(36, (x, z, d) -> {
			double from = Math.hypot(x - TX, z - TZ), a = Math.toDegrees(Math.atan2(z - TZ, x - TX));
			boolean front = a > 20 && a < 128;
			double wide = 10.6 + s.noise(x, z, 4, 47) * 1.1;
			boolean water = from > 4.4 && from < wide && !front;
			// The stream, out towards the northeast.
			water |= fromLine(x, z, TX + 6, TZ - 6, TX + 17, TZ - 12) < 1.6 && from > 5;
			if (!water || s.floor(x, z) == 0 && s.empty(x, -1, z)) return;
			boolean shore = from > wide - 1.1 || a > 12 && a < 24 || a > 124 && a < 134;
			int deep = shore ? 1 : 3;
			s.open(x, z, -deep);
			for (int y = 1; y <= deep; y++) s.set(x, -y, z, "water");
			s.set(x, -deep - 1, z, mix(x, -deep, z, "sand", "gravel", "clay", "sand", "moss_block"));
			if (deep == 3 && chance(0.16)) s.set(x, -3, z, "seagrass");
			else if (deep == 3 && chance(0.05)) s.set(x, -deep - 1, z, "sea_lantern");
			else if (chance(0.05) && Course.TREE.steps.stream().noneMatch(p -> Math.abs(p.midX() - x) < 2.5 && Math.abs(p.midZ() - z) < 2.5)) s.set(x, 0, z, "lily_pad");
			s.floor(x, z, 0);
			s.take(x, z, 0.4);
		});
		// Over the edge.
		for (int i = -1; i <= 1; i++) {
			double dx = 0.876, dz = -0.482;
			for (double out = 14; out < 34; out += 0.4) {
				int x = (int) Math.round(TX + 6 - 6 * dx + dx * out - dz * i), z = (int) Math.round(TZ - 6 + 6 * 0.482 + dz * out + dx * i);
				if (!s.empty(x, -1, z)) {
					s.open(x, z, -1);
					s.set(x, -1, z, "water");
					if (s.empty(x, -2, z)) s.set(x, -2, z, "gravel");
					continue;
				}
				for (int k = 1; k <= 26 - Math.abs(i) * 5; k++) if (s.empty(x, -k, z)) s.set(x, -k, z, "water[level=8]");
				break;
			}
		}
	}

	// The tree

	private void greatTree() {
		String wood = "dark_oak_wood";
		int top = Course.TREE.steps.getLast().y() - 1;
		// The trunk leans a little one way and back.
		double[][] trunk = {{TX, -3, TZ}, {TX + 0.7, 6, TZ - 0.4}, {TX - 0.5, 14, TZ + 0.3}, {TX, top - 1, TZ}};
		limb(trunk, 3.3, 1.9, wood);
		// Roots that reach over the ground and into the water.
		for (int i = 0; i < 9; i++) {
			double a = Math.TAU * i / 9 + between(-0.15, 0.15), out = between(5.5, 8);
			if (Math.toDegrees(a) > 60 && Math.toDegrees(a) < 120) out = 5;
			limb(new double[][] {{TX + Math.cos(a) * 1.6, 3.4, TZ + Math.sin(a) * 1.6}, {TX + Math.cos(a) * 3.6, 0.9, TZ + Math.sin(a) * 3.6}, {TX + Math.cos(a + 0.12) * out, -1.6, TZ + Math.sin(a + 0.12) * out}}, 1.5, 0.6, wood);
		}
		// Arms, and the leaves they carry. They stay out of the way of whoever climbs.
		String[] leaves = {"oak", "azalea", "oak", "flowering_azalea", "azalea"};
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * i / 8 + 0.3, reach = i % 2 == 0 ? 13.5 : 11.5, from = i % 2 == 0 ? 13 : 16, to = i % 2 == 0 ? 22 : 25;
			double ex = TX + Math.cos(a) * reach, ez = TZ + Math.sin(a) * reach;
			limb(new double[][] {{TX, from, TZ}, {TX + Math.cos(a) * reach * 0.5, from + (to - from) * 0.45, TZ + Math.sin(a) * reach * 0.5}, {ex, to, ez}}, 1.35, 0.6, wood);
			clump(ex, to + 1.4, ez, i % 2 == 0 ? 6.2 : 5.2, 3.6, leaves);
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6;
			clump(TX + Math.cos(a) * 8.2, top + 6.5, TZ + Math.sin(a) * 8.2, 5, 3.4, leaves);
		}
		clump(TX, top + 11, TZ, 8.5, 4.2, leaves);
		// The crown stands on thin arms, so there's air around the lookout.
		for (int i = 0; i < 5; i++) {
			double a = Math.TAU * i / 5 + 0.6;
			limb(new double[][] {{TX + Math.cos(a) * 1.8, top - 1, TZ + Math.sin(a) * 1.8}, {TX + Math.cos(a) * 4.4, top + 4, TZ + Math.sin(a) * 4.4}, {TX + Math.cos(a) * 3, top + 9, TZ + Math.sin(a) * 3}}, 0.9, 0.6, wood);
		}
		// Lanterns on chains under the arms.
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * i / 8 + 0.3;
			for (double part : new double[] {0.62, 0.9}) {
				double reach = (i % 2 == 0 ? 13.5 : 11.5) * part;
				int x = (int) Math.round(TX + Math.cos(a + 0.09) * reach), z = (int) Math.round(TZ + Math.sin(a + 0.09) * reach);
				for (int y = 26; y > 10; y--) {
					if (!s.empty(x, y, z) || s.empty(x, y + 1, z)) continue;
					int far = 2 + s.random.nextInt(4);
					for (int k = 0; k < far; k++) s.set(x, y - k, z, "iron_chain[axis=y]");
					s.set(x, y - far, z, "lantern[hanging=true]");
					s.light(x + 1, y - far, z, 15);
					break;
				}
			}
		}
	}

	// The square

	private void square() {
		s.around(0, SQUARE_Z, -1, SQUARE + 0.4, (x, z, d) -> {
			double a = Math.atan2(z - SQUARE_Z, x);
			boolean ray = Math.abs(Math.sin(a * 4)) < 1.1 / Math.max(1.5, d) && d > 3.5;
			String block = d > SQUARE - 0.7 ? "polished_andesite" : Math.abs(d - 6.5) < 0.55 ? "polished_deepslate" : ray ? "smooth_quartz" : mix(x, -1, z, "stone_bricks", "polished_andesite", "stone_bricks", "andesite", "stone_bricks", "cracked_stone_bricks");
			s.set(x, -1, z, block);
			s.open(x, z, 0);
		});
		s.take(0, SQUARE_Z, SQUARE + 1);
		// A fountain in the middle, low enough to look over.
		s.around(0, SQUARE_Z, -1, 3.2, (x, z, d) -> {
			if (d > 2.4) s.set(x, 0, z, "stone_brick_slab");
			else {
				s.set(x, -1, z, "water");
				s.set(x, -2, z, d < 1 ? "sea_lantern" : "prismarine_bricks");
			}
		});
		s.column(0, -1, 0, SQUARE_Z, "chiseled_stone_bricks");
		s.set(0, 1, SQUARE_Z, "stone_brick_wall");
		s.set(0, 2, SQUARE_Z, "lantern");
		// Lamps between the ways that lead off it.
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			lamp((int) Math.round(Math.cos(a) * (SQUARE + 0.8)), (int) Math.round(SQUARE_Z + Math.sin(a) * (SQUARE + 0.8)));
		}
	}

	private void lamp(int x, int z) {
		int y = s.floor(x, z);
		if (!s.solid(x, y - 1, z)) return;
		s.set(x, y, z, "stone_brick_wall");
		s.column(x, y + 1, y + 2, z, "spruce_fence");
		s.set(x, y + 3, z, "lantern");
		s.light(x, y + 2, z + 1, 14);
		s.take(x, z, 1.4);
	}

	// Quick PvP

	private void fightRing() {
		s.around(RING_X, RING_Z, -1, RING + 4.4, (x, z, d) -> {
			if (d <= RING + 0.4) {
				for (int y = -DOWN; y < 12; y++) s.clear(x, y, z);
				double a = Math.atan2(z - RING_Z, x - RING_X);
				s.set(x, -DOWN - 1, z, d < 1.3 ? "chiseled_tuff_bricks" : Math.abs(d - 4) < 0.5 ? "polished_tuff" : d > RING - 0.6 ? "tuff_bricks" : mix(x, 0, z, "smooth_sandstone", "sand", "sandstone", "sand"));
				for (int y = -DOWN - 2; y > -DOWN - 5; y--) s.set(x, y, z, "tuff");
				s.floor(x, z, -DOWN);
			} else if (d <= RING + 1.5) {
				for (int y = -DOWN - 1; y < 0; y++) s.set(x, y, z, y == -1 ? "polished_tuff" : y == -3 ? "chiseled_tuff_bricks" : mix(x, y, z, "tuff_bricks", "tuff_bricks", "mossy_stone_bricks", "tuff"));
				s.open(x, z, 0);
			} else if (d <= RING + 4.4) {
				s.set(x, -1, z, mix(x, -1, z, "tuff_bricks", "stone_bricks", "mossy_stone_bricks", "tuff_bricks"));
				s.open(x, z, 0);
				s.floor(x, z, 0);
			}
		});
		// Arches around the far side, some of them fallen in.
		for (int i = 0; i < 9; i++) {
			double a = Math.PI * (0.55 + 0.9 * i / 8.0) + 0.0;
			int x = (int) Math.round(RING_X + Math.cos(a) * (RING + 3.2)), z = (int) Math.round(RING_Z + Math.sin(a) * (RING + 3.2));
			int tall = i == 6 ? 3 : i == 7 ? 5 : 6;
			for (int y = Math.min(0, s.floor(x, z)) - 2; y < tall; y++) s.set(x, y, z, y == 0 || y == 5 ? "chiseled_tuff_bricks" : mix(x, y, z, "tuff_bricks", "polished_tuff", "tuff_bricks", "mossy_stone_bricks"));
			if (i == 8 || i == 6 || i == 5) continue;
			double b = Math.PI * (0.55 + 0.9 * (i + 1) / 8.0);
			double nx = RING_X + Math.cos(b) * (RING + 3.2), nz = RING_Z + Math.sin(b) * (RING + 3.2);
			for (double t = 0; t <= 1; t += 0.12) {
				int ax = (int) Math.round(x + (nx - x) * t), az = (int) Math.round(z + (nz - z) * t);
				s.set(ax, 6, az, "polished_tuff");
				s.add(ax, 7, az, "tuff_brick_slab[type=bottom]");
				if (t < 0.25 || t > 0.75) s.add(ax, 5, az, "tuff_bricks");
			}
		}
		// Flags on the two in the middle, fires along the rim.
		for (double a : new double[] {Math.PI * 0.775, Math.PI * 1.0, Math.PI * 1.1125}) {
			int x = (int) Math.round(RING_X + Math.cos(a) * (RING + 2.2)), z = (int) Math.round(RING_Z + Math.sin(a) * (RING + 2.2));
			s.add(x, 4, z, "red_wall_banner[facing=" + facing(-Math.cos(a), -Math.sin(a)) + "]");
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.35;
			int x = (int) Math.round(RING_X + Math.cos(a) * (RING - 0.2)), z = (int) Math.round(RING_Z + Math.sin(a) * (RING - 0.2));
			s.light(x, -2, z, 14);
		}
		s.take(RING_X, RING_Z, RING + 4.5);
	}

	// Practice

	private void docks() {
		// One long walk along the shore, and five docks off it.
		s.lane(22, -16, 22, 16, 3.5);
		for (Lane lane : Lane.values()) s.lane(Lane.FROM, lane.z, Lane.END, lane.z, 2.6);
		for (int z = -16; z <= 16; z++) for (int x = 20; x <= 24; x++) {
			s.open(x, z, 0);
			s.set(x, -1, z, x == 20 || x == 24 ? "stripped_spruce_log[axis=z]" : "spruce_planks");
			for (int y = -2; y > -5; y--) s.add(x, y, z, "dirt");
			s.floor(x, z, 0);
		}
		for (Lane lane : Lane.values()) {
			for (int x = Lane.FROM; x <= Lane.END; x++) for (int side = -1; side <= 1; side++) {
				s.open(x, lane.z + side, 0);
				s.set(x, -1, lane.z + side, x == Lane.END ? "stripped_spruce_log[axis=z]" : side == 0 ? "stripped_oak_log[axis=x]" : "spruce_planks");
				s.floor(x, lane.z + side, 0);
			}
			for (int side : new int[] {-2, 2}) for (int x : new int[] {27, Lane.END}) {
				int z = lane.z + side;
				for (int y = -6; y <= 1; y++) if (y >= -1 || s.empty(x, y, z)) s.set(x, y, z, "spruce_log[axis=y]");
				s.set(x, 2, z, x == Lane.END ? "lantern" : "spruce_slab[type=bottom]");
				if (x == Lane.END) s.light(x, 3, z, 14);
			}
			s.set(lane.start()[0], 0, lane.z, "heavy_weighted_pressure_plate");
			// A thing on it that says what it's for.
			int[] goal = lane.goal();
			switch (lane) {
				case BOW -> {
					for (int[] at : Lane.TARGETS) {
						isle(at[0], at[1] - 1, at[2], 1.7, 2.4, "moss_block", "stone", this::stone);
						s.set(at[0], at[1] - 1, at[2], "hay_block[axis=y]");
						s.set(at[0], at[1], at[2], "target");
					}
				}
				case BRIDGING -> platform(goal[0], goal[1], goal[2], "light_blue");
				case FIREBALLS -> platform(goal[0], goal[1], goal[2], "orange");
				case CLUTCHES -> {
					for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) s.set(goal[0] + x, -1, goal[2] + z, x == 0 && z == 0 ? "lime_wool" : "white_wool");
					for (int k = 2; k < 5; k++) s.set(goal[0], -k, goal[2], "iron_chain[axis=y]");
				}
				case BEDS -> {
					isle(goal[0], 0, goal[2], 5.2, 5, "grass_block", "dirt", this::stone);
					for (int x = Lane.END + 1; x < goal[0] - 3; x++) for (int side = -1; side <= 1; side++) if (s.empty(x, -1, goal[2] + side)) s.set(x, -1, goal[2] + side, "spruce_slab[type=top]");
				}
			}
		}
	}

	/** A small round place to reach. */
	private void platform(int cx, int y, int cz, String color) {
		s.around(cx, cz, -1, 3.3, (x, z, d) -> {
			s.set(x, y - 1, z, d > 2.4 ? color + "_concrete" : "smooth_quartz");
			int down = (int) Math.round(1 + 4 * (1 - d / 3.4));
			for (int k = 2; k <= down; k++) s.set(x, y - k, z, stone(x, y - k, z));
			s.floor(x, z, y);
		});
	}

	// Arriving

	private void arrival() {
		for (int z = SQUARE_Z + SQUARE; z <= ARRIVE_Z + 3; z++) for (int x = -3; x <= 3; x++) {
			if (z > ARRIVE_Z - 3 && Math.hypot(x, z - ARRIVE_Z) > 4.6) continue;
			if (z <= ARRIVE_Z - 3 && Math.abs(x) == 3) continue;
			s.open(x, z, 0);
			s.set(x, -1, z, Math.abs(x) == 2 && z < ARRIVE_Z - 2 ? "polished_andesite" : mix(x, -1, z, "stone_bricks", "andesite", "stone_bricks", "polished_andesite"));
			s.floor(x, z, 0);
		}
		s.take(0, ARRIVE_Z - 2, 6);
		// The arch behind them.
		int z = ARRIVE_Z + 3;
		for (int side : new int[] {-1, 1}) {
			for (int y = -2; y < 6; y++) for (int d = 0; d <= 1; d++) s.set(side * 4, y, z + d, y == 0 || y == 5 ? "chiseled_stone_bricks" : mix(side * 4, y, z, "stone_bricks", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"));
			for (int d = 0; d <= 1; d++) {
				s.set(side * 3, 5, z + d, "stone_brick_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=top]");
				s.set(side * 5, 0, z + d, "stone_brick_stairs[facing=" + (side < 0 ? "east" : "west") + "]");
			}
			s.set(side * 3, 4, z, "lantern[hanging=true]");
			s.light(side * 2, 3, z, 14);
		}
		for (int x = -5; x <= 5; x++) for (int d = 0; d <= 1; d++) {
			s.set(x, 6, z + d, Math.abs(x) == 5 ? "stone_brick_stairs[facing=" + (x < 0 ? "east" : "west") + "]" : "stone_bricks");
			if (Math.abs(x) < 5) s.set(x, 7, z + d, Math.abs(x) < 2 ? "chiseled_stone_bricks" : "stone_brick_slab[type=bottom]");
		}
		clump(-4.5, 7.4, z + 0.5, 2.2, 1.4, "flowering_azalea", "azalea");
		clump(4.8, 6.6, z + 0.8, 1.8, 1.3, "azalea", "flowering_azalea");
	}

	// The way up

	private void parkour(Course way) {
		Course.Step before = null;
		for (Course.Step step : way.steps) {
			if (before != null) room(before, step);
			before = step;
		}
		for (Course.Step p : way.steps) {
			int x1 = p.x() + p.wide() - 1, z1 = p.z() + p.wide() - 1, y = p.y() - 1;
			for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) {
				s.set(x, y, z, switch (p.kind()) {
					case STONE -> mix(x, y, z, "mossy_cobblestone", "stone_bricks", "mossy_stone_bricks");
					case WOOD -> "stripped_oak_log[axis=" + (Math.abs(p.midX() - TX) > Math.abs(p.midZ() - TZ) ? "z" : "x") + "]";
					case BRANCH -> "stripped_oak_wood[axis=y]";
					case LAMP -> "pearlescent_froglight[axis=y]";
					case SLATE -> "polished_deepslate";
					case GLASS -> "light_blue_stained_glass";
					case COPPER -> "waxed_oxidized_cut_copper";
					case PEARL -> "verdant_froglight[axis=y]";
					case REST -> p == way.start() ? "smooth_quartz" : way == Course.SKY ? "stone_bricks" : "polished_deepslate";
					case TOP -> way == Course.TREE ? "dark_oak_planks" : "smooth_quartz";
				});
			}
			int mx = (int) Math.round(p.midX()), mz = (int) Math.round(p.midZ());
			switch (p.kind()) {
				// Stones stand on the bottom of the pond.
				case STONE -> {
					for (int x = p.x(); x <= x1; x++) for (int z = p.z(); z <= z1; z++) for (int k = y - 1; k > -5; k--) {
						if (s.solid(x, k, z)) break;
						s.set(x, k, z, mix(x, k, z, "mossy_cobblestone", "cobblestone", "mossy_stone_bricks"));
					}
				}
				// Shelves are held up by a beam from the trunk.
				case WOOD, BRANCH -> limb(new double[][] {{TX + (mx - TX) * 0.3, y - 2.4, TZ + (mz - TZ) * 0.3}, {TX + (mx - TX) * 0.7, y - 1.9, TZ + (mz - TZ) * 0.7}, {mx, y - 1, mz}}, 0.5, 0.4, "dark_oak_wood");
				case LAMP -> {
					for (int k = y + 1; k < 0; k++) s.add(mx, k, mz, "air");
					s.set(mx, y - 1, mz, "iron_chain[axis=y]");
					s.set(mx, y - 2, mz, "iron_chain[axis=y]");
				}
				// Everything over the void hangs there by itself, with a piece of rock under it.
				case SLATE -> {
					s.set(mx, y - 1, mz, "deepslate_bricks");
					if (chance(0.5)) s.set(mx, y - 2, mz, "pointed_dripstone[thickness=tip,vertical_direction=down]");
				}
				case GLASS -> s.set(mx, y - 1, mz, "end_rod[facing=down]");
				case COPPER -> {
					s.set(mx, y - 1, mz, "iron_chain[axis=y]");
					s.set(mx, y - 2, mz, "lantern[hanging=true]");
				}
				case PEARL -> s.set(mx, y - 1, mz, "iron_chain[axis=y]");
				case REST -> {
					if (p == way.start()) break;
					if (way == Course.SKY) {
						isle(mx, y + 1, mz, 1.5, 3.4, "stone_bricks", "stone", this::stone);
						break;
					}
					for (int[] side : SIDES) s.set(mx + side[0] * 2, y, mz + side[1] * 2, "dark_oak_trapdoor[facing=" + facing(side[0], side[1]) + ",half=top]");
					limb(new double[][] {{TX + (mx - TX) * 0.2, y - 5, TZ + (mz - TZ) * 0.2}, {TX + (mx - TX) * 0.6, y - 3.4, TZ + (mz - TZ) * 0.6}, {mx, y - 1, mz}}, 1.1, 0.8, "dark_oak_wood");
				}
				case TOP -> {
					if (way == Course.TREE) lookout(y);
					else summit(mx, y + 1, mz);
				}
			}
			if (p == way.start()) s.take(mx, mz, 2.4);
			if (p.rest()) s.set(mx, p.y(), mz, p.kind() == Course.Kind.TOP ? "light_weighted_pressure_plate" : "heavy_weighted_pressure_plate");
			s.light(mx, p.y() + 1, mz, 11);
		}
	}

	/** Where the hard one ends: a small island of its own, with a cherry tree and a view. */
	private void summit(int x, int y, int z) {
		grassy(x + 3, y, z - 3, 5.2, 8);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) s.set(x + dx, y - 1, z + dz, Math.abs(dx) == 2 && Math.abs(dz) == 2 ? "grass_block" : Math.max(Math.abs(dx), Math.abs(dz)) == 2 ? "stone_bricks" : "smooth_quartz");
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int k = 0; k < 4; k++) s.clear(x + dx, y + k, z + dz);
		tree(x + 5, y, z - 5, "cherry", 7.5, 4.2, 0.5, 5, 2);
		petals(x + 5, y, z - 5, 4);
		fall(x + 3, y, z - 3, 5.2, -1.0, 20);
	}

	/** Two goals and a slime ball, half on the island and half over the edge. */
	private void pitch() {
		int cx = PITCH_X, cz = PITCH_Z, far = PITCH_HALF + 3, wide = PITCH_WIDE + 1;
		for (int x = -far; x <= far; x++) for (int z = -wide; z <= wide; z++) {
			for (int k = 0; k < 7; k++) s.clear(cx + x, k, cz + z);
			boolean in = Math.abs(x) <= PITCH_HALF && Math.abs(z) <= PITCH_WIDE;
			boolean line = in && (Math.abs(x) == PITCH_HALF || Math.abs(z) == PITCH_WIDE || x == 0 || Math.abs(Math.hypot(x, z) - 2.6) < 0.45);
			s.set(cx + x, -1, cz + z, !in ? "smooth_stone" : line ? "white_concrete" : Math.floorMod(Math.floorDiv(x + PITCH_HALF, 2), 2) == 0 ? "grass_block" : "moss_block");
			// Rock that carries it where there's no island under it.
			double t = Math.max(Math.abs(x) / (far + 1.0), Math.abs(z) / (wide + 1.0));
			int down = (int) Math.round(2 + 7 * (1 - t * t) + s.noise(cx + x, cz + z, 4, 51) * 2);
			for (int k = 2; k <= down; k++) s.add(cx + x, -k, cz + z, k == 2 ? "dirt" : stone(cx + x, -k, cz + z));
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
			s.column(x, 0, 3, cz + z, "spruce_log[axis=y]");
			s.set(x, 4, cz + z, "lantern");
			s.light(x, 3, cz + z, 14);
		}
		s.lane(cx - 1, 16, cx - 1, cz - wide, 2.2);
		for (int z = 17; z < cz - wide; z++) for (int x = cx - 2; x <= cx; x++) {
			s.open(x, z, 0);
			s.set(x, -1, z, "spruce_planks");
			for (int k = 2; k < 5; k++) s.add(x, -k, z, "dirt");
			s.floor(x, z, 0);
		}
		for (int x = -far; x <= far; x++) for (int z = -wide; z <= wide; z++) s.take(cx + x, cz + z, 0.6);
	}

	/** A round shaft through the island and far below it, with floors of glass and water at the end. */
	private void well() {
		int cx = Well.X, cz = Well.Z;
		s.around(cx, cz, -1, Well.WIDE + 2.6, (x, z, d) -> {
			boolean in = d <= Well.WIDE, wall = !in && d <= Well.WIDE + 1.1;
			for (int y = in ? -Well.END : 0; y < 7; y++) s.clear(x, y, z);
			if (in) {
				for (int y = -Well.WATER; y > -Well.END; y--) s.set(x, y, z, "water");
				s.set(x, -Well.END, z, d < 1.2 ? "sea_lantern" : "dark_prismarine");
				s.set(x, -Well.END - 1, z, "dark_prismarine");
				return;
			}
			s.set(x, -1, z, wall ? "polished_deepslate" : mix(x, -1, z, "deepslate_tiles", "stone_bricks", "deepslate_tiles", "cracked_deepslate_tiles"));
			for (int y = -2; y > -4; y--) s.add(x, y, z, "deepslate");
			s.floor(x, z, 0);
			if (!wall) return;
			double a = Math.atan2(z - cz, x - cx);
			for (int y = -2; y >= -Well.END - 1; y--) {
				int k = Math.floorMod(-y, 9);
				// Windows on four sides, and a band of light over every floor.
				boolean window = y < -14 && k > 2 && k < 7 && Math.abs(Math.sin(a * 2)) < 0.36;
				s.set(x, y, z, window ? "light_blue_stained_glass" : k == 0 ? "chiseled_deepslate" : k == 1 ? "polished_deepslate" : mix(x, y, z, "deepslate_bricks", "deepslate_tiles", "deepslate_bricks", "cracked_deepslate_bricks"));
			}
		});
		for (int y = 5; y < Well.END; y += 5) for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i;
			s.set(cx + (int) Math.round(Math.cos(a) * (Well.WIDE + 0.6)), -y, cz + (int) Math.round(Math.sin(a) * (Well.WIDE + 0.6)), "shroomlight");
		}
		Well.floors(Well.holes(s.random)).forEach((at, block) -> {
			if (block.equals("air")) s.clear(cx + at[0], at[1], cz + at[2]);
			else s.set(cx + at[0], at[1], cz + at[2], block);
		});
		// Four posts around it, and a way there from the square.
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i;
			int x = cx + (int) Math.round(Math.cos(a) * (Well.WIDE + 2.2)), z = cz + (int) Math.round(Math.sin(a) * (Well.WIDE + 2.2));
			for (int y = -3; y < 0; y++) s.add(x, y, z, "deepslate_bricks");
			s.set(x, 0, z, "deepslate_brick_wall");
			s.set(x, 1, z, "deepslate_brick_wall");
			s.set(x, 2, z, "lantern");
			s.light(x, 1, z, 14);
		}
		s.take(cx, cz, Well.WIDE + 3);
	}

	/** A piece of the wall around it, too high to jump over. */
	private void board(int x, int z) {
		s.set(x, 0, z, Math.floorMod(x + z, 6) < 3 ? "white_concrete" : "light_gray_concrete");
		s.set(x, 1, z, "smooth_quartz_slab[type=bottom]");
	}

	/** Nothing hangs in the way between these two. */
	private void room(Course.Step a, Course.Step b) {
		for (double t = 0; t <= 1; t += 0.08) {
			double x = a.midX() + (b.midX() - a.midX()) * t, z = a.midZ() + (b.midZ() - a.midZ()) * t;
			int low = Math.min(a.y(), b.y()), high = Math.max(a.y(), b.y()) + 4;
			for (int px = (int) Math.floor(x - 1.4); px <= x + 1.4; px++) for (int pz = (int) Math.floor(z - 1.4); pz <= z + 1.4; pz++) for (int y = low; y <= high; y++) {
				String there = s.get(px, y, pz);
				if (there != null && !there.startsWith("water") && Math.hypot(px - TX, pz - TZ) > 3.2) s.clear(px, y, pz);
			}
		}
	}

	/** The end of it: a deck around the top of the trunk, with a roof and a rail with a gap in it. */
	private void lookout(int y) {
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			if (Math.abs(x) == 3 && Math.abs(z) == 3) continue;
			for (int k = 1; k <= 5; k++) s.clear(TX + x, y + k, TZ + z);
			s.set(TX + x, y, TZ + z, Math.max(Math.abs(x), Math.abs(z)) == 3 ? "dark_oak_slab[type=top]" : "dark_oak_planks");
			if (Math.max(Math.abs(x), Math.abs(z)) == 3 && !(x == -3 && Math.abs(z) <= 1)) s.set(TX + x, y + 1, TZ + z, "dark_oak_fence");
		}
		for (int[] c : new int[][] {{-3, -2}, {-3, 2}, {3, -2}, {3, 2}, {-2, -3}, {2, -3}, {-2, 3}, {2, 3}}) for (int k = 1; k <= 3; k++) s.set(TX + c[0], y + k, TZ + c[1], "dark_oak_fence");
		for (int k = 0; k < 4; k++) for (int x = -4 + k; x <= 4 - k; x++) for (int z = -4 + k; z <= 4 - k; z++) {
			int out = Math.max(Math.abs(x), Math.abs(z));
			if (out < 4 - k && k < 3) continue;
			s.set(TX + x, y + 4 + k, TZ + z, k == 3 ? "waxed_oxidized_cut_copper" : Math.abs(x) == Math.abs(z) ? "waxed_oxidized_cut_copper" : "waxed_oxidized_cut_copper_stairs[facing=" + facing(-x, -z) + "]");
		}
		s.set(TX, y + 7, TZ, "waxed_oxidized_cut_copper");
		s.set(TX, y + 8, TZ, "lightning_rod[facing=up]");
		s.set(TX + 2, y + 3, TZ + 2, "lantern[hanging=true]");
		s.set(TX - 2, y + 3, TZ - 2, "lantern[hanging=true]");
		for (int[] c : new int[][] {{2, 2}, {-2, -2}}) s.set(TX + c[0], y + 4, TZ + c[1], "dark_oak_slab[type=bottom]");
	}

	// Everything that grows

	private void garden() {
		walk(new double[][] {{-SQUARE + 1, SQUARE_Z + 1}, {-12, 7}, {RING_X + RING + 3, RING_Z}});
		walk(new double[][] {{SQUARE - 1, SQUARE_Z - 1}, {15, 2}, {20, 1}});
		walk(new double[][] {{-4, SQUARE_Z - SQUARE + 1}, {-6, -6}, {-7, -8}});
		walk(new double[][] {{-9, -6}, {-17, -7}, {-24, -5.5}});
		walk(new double[][] {{-6, SQUARE_Z + SQUARE - 2}, {-8, 16}, {-9.5, 18.5}});
		int[][] trees = {{-22, -13, 0}, {13, 20, 1}, {-9, 24, 2}, {9, 27, 0}, {-26, -3, 2}, {-17, 23, 0}, {20, 21, 2}, {17, -22, 1}};
		for (int[] t : trees) {
			int y = s.floor(t[0], t[1]);
			if (!s.solid(t[0], y - 1, t[1]) || !s.free(t[0], t[1], 2)) continue;
			switch (t[2]) {
				case 0 -> tree(t[0], y, t[1], "cherry", between(8, 9.5), 4.6, 0.5, 6, 3);
				case 1 -> tree(t[0], y, t[1], "oak", between(7.5, 9), 4.2, 0.62, 5, 0, "oak", "azalea");
				default -> tree(t[0], y, t[1], "birch", between(8, 9.5), 3.5, 0.75, 4, 0);
			}
			s.take(t[0], t[1], 3);
			if (t[2] == 0) petals(t[0], y, t[1], 5);
		}
		// Low hedges and beds along the square.
		for (int i = 0; i < 16; i++) {
			double a = Math.TAU * (i + 0.5) / 16, out = SQUARE + 2.8;
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(SQUARE_Z + Math.sin(a) * out), y = s.floor(x, z);
			if (!s.free(x, z, 0.6) || !s.solid(x, y - 1, z) || !s.get(x, y - 1, z).startsWith("grass") && !s.get(x, y - 1, z).startsWith("moss")) continue;
			shrub(x, y, z, 1.4, i % 3 == 0 ? "flowering_azalea" : "azalea");
		}
		for (int[] b : new int[][] {{-7, 12, 1}, {7, 12, -1}}) bench(b[0], b[1]);
		s.spread(105, 1.2, 12, 30, (x, y, z) -> {
			if (chance(0.6)) shrub(x, y, z, between(1, 1.7), s.pick("azalea", "flowering_azalea", "oak"));
			else boulder(x, y - 0.2, z, between(0.9, 1.6), between(0.8, 1.3), this::stone);
		});
		bloom(0.34, 0.55, 5, 33, "pink_tulip", "azure_bluet", "lily_of_the_valley", "allium", "cornflower", "oxeye_daisy");
		s.glow(8, 3, 9);
		// Nothing grows where people play.
		for (int x = -PITCH_HALF; x <= PITCH_HALF; x++) for (int z = -PITCH_WIDE; z <= PITCH_WIDE; z++) for (int y = 0; y < 3; y++) s.clear(PITCH_X + x, y, PITCH_Z + z);
	}

	private void walk(double[][] through) {
		trail(through, 1.4, "stone_bricks", "andesite", "polished_andesite", "stone_bricks", "gravel");
		for (double[] at : curve(through, 1.5)) s.take(at[0], at[1], 1.6);
	}

	private void bench(int x, int z) {
		int y = s.floor(x, z);
		String towards = facing(-x, SQUARE_Z - z);
		boolean across = towards.equals("north") || towards.equals("south");
		for (int i = -1; i <= 1; i++) s.set(x + (across ? i : 0), y, z + (across ? 0 : i), "spruce_stairs[facing=" + opposite(towards) + "]");
		s.take(x, z, 2);
	}

	// What there is to see in the distance

	private void around() {
		double[][] isles = {{-52, -7, -24, 6.5}, {-44, 5, -46, 4.6}, {8, -5, -58, 7}, {42, 3, -48, 5.2}, {-55, 2, 22, 5}, {-30, -9, 52, 6}, {22, 1, 54, 5}, {58, -12, 34, 5.5}};
		int i = 0;
		for (double[] at : isles) {
			int y = (int) at[1];
			grassy(at[0], y, at[2], at[3], at[3] * 1.6);
			switch (i % 4) {
				case 0 -> {
					tree(at[0], y, at[2], "cherry", 9, 5, 0.5, 6, 3);
					fall(at[0], y, at[2], at[3], 1.1, 18);
					petals(at[0], y, at[2], at[3]);
				}
				case 1 -> tree(at[0], y, at[2], "oak", 7.5, 4, 0.6, 5, 0, "oak", "azalea");
				case 2 -> {
					tree(at[0] + 2, y, at[2] + 1, "oak", 9, 4.8, 0.55, 5, 2, "azalea", "oak", "flowering_azalea");
					fall(at[0], y, at[2], at[3], -0.8, 20);
				}
				default -> {
					tree(at[0] - 1.5, y, at[2], "birch", 8.5, 3.4, 0.75, 4, 0);
					tree(at[0] + 2, y, at[2] + 1.6, "birch", 6.5, 2.7, 0.75, 4, 0);
				}
			}
			i++;
		}
		balloon(-40, 12, 6, 5.5, "red", "white");
		balloon(34, 17, -38, 4.6, "light_blue", "white");
		balloon(26, 9, 46, 4.2, "yellow", "white");
		clouds(58, -27, "white_stained_glass");
	}
}
