package dev.matchpoint;

/** A castle behind a moat, with towers, a gate on two sides and a keep in the middle. Everybody starts outside. */
final class CastleMap extends Craft {
	private static final String TILES = "waxed_oxidized_cut_copper";
	private final int half, high = 7, keep;
	private final double wide;

	CastleMap(Sketch s) {
		super(s);
		half = r < 30 ? 11 : r < 50 ? 16 : 23;
		keep = r < 30 ? 4 : r < 50 ? 6 : 7;
		wide = r < 30 ? 3.1 : 3.7;
	}

	/** Old and wet at the bottom, clean and light at the top. */
	private String stone(int x, int y, int z) {
		double at = y + s.cloud(x, y, z, 5, 80) * 2.2;
		if (at < 0) return mix(x, y, z, "cobblestone", "mossy_cobblestone", "tuff_bricks", "mossy_cobblestone", "cobbled_deepslate");
		if (at < 3.4) return mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "cobblestone", "stone_bricks", "tuff_bricks", "cracked_stone_bricks");
		return mix(x, y, z, "stone_bricks", "stone_bricks", "cracked_stone_bricks", "stone_bricks", "polished_andesite", "stone_bricks", "stone");
	}

	void draw() {
		views(3);
		double out0 = half + 6;
		land((x, z, d) -> {
			double out = Math.max(Math.abs(x), Math.abs(z)) - out0;
			double hills = (s.rough(x, z, 13, 1) + 0.35) * 3.2 * Sketch.smooth(out, 1, 7) * calm(x, z, 3, 9);
			return Math.max(0, hills) + ridge(x, z, d, 13);
		}, (x, y, z, steep) -> {
			double out = Math.max(Math.abs(x), Math.abs(z));
			if (out < half) return mix(x, 0, z, "gravel", "andesite", "cobblestone", "gravel", "stone", "cobblestone");
			if (steep > 1.7) return mix(x, y, z, "stone", "andesite", "tuff", "mossy_cobblestone");
			return s.noise(x, z, 8, 4) > 0.55 ? "podzol" : "grass_block";
		}, (x, y, z) -> y < -13 ? fade((-y - 13) / 8.0, "stone", "tuff", "deepslate") : mix(x, y, z, "stone", "andesite", "stone", "tuff"));
		moat();
		roads();
		for (int side = 0; side < 4; side++) wall(new Place(0, 0, 0, side), side);
		for (int cx : new int[] {-half, half}) for (int cz : new int[] {-half, half}) cornerTower(cx, cz);
		for (int side = 0; side < 4; side += 2) gatehouse(new Place(0, 0, 0, side));
		for (int side = 1; side < 4; side += 2) breach(new Place(0, 0, 0, side));
		keep();
		courtyard();
		camp();
		woods();
		bloom(0.42, 0.55, half * 1.1, r + 12, "poppy", "oxeye_daisy", "cornflower", "dandelion", "allium", "azure_bluet");
		s.glow(9, 5, 9);
	}

	private void moat() {
		s.disc(r + 2, (x, z, d) -> {
			double out = Math.max(Math.abs(x), Math.abs(z)), off = out - half + s.noise(x, z, 5, 6) * 0.4;
			if (out <= half + 1 || off > 6) return;
			boolean bank = off > 4.6;
			for (int y = -4; y < 0; y++) s.set(x, y, z, mix(x, y, z, "cobblestone", "mossy_cobblestone", "stone_bricks", "tuff"));
			s.open(x, z, 0);
			if (off > 5.4) return;
			s.clear(x, -1, z);
			s.floor(x, z, -1);
			if (bank) {
				s.set(x, -2, z, mix(x, 0, z, "mossy_cobblestone", "gravel", "moss_block", "mud"));
				return;
			}
			s.set(x, -2, z, "water");
			s.set(x, -3, z, "water");
			s.set(x, -4, z, mix(x, 0, z, "gravel", "mud", "clay"));
			if (chance(0.09)) s.set(x, -1, z, "lily_pad");
			else if (chance(0.12)) s.set(x, -3, z, "seagrass");
		});
		// It runs off over the edge of the land, somewhere between two starts.
		double a = Math.TAU * (Math.round(s.players / 8.0 - 0.5) + 0.5) / s.players;
		double from = (half + 3) / Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a)));
		river(new double[][] {{Math.cos(a) * from, Math.sin(a) * from}, {Math.cos(a - 0.07) * (from + r + 14) / 2, Math.sin(a - 0.07) * (from + r + 14) / 2}, {Math.cos(a) * (r + 13.5), Math.sin(a) * (r + 13.5)}}, 1.7, -1, "water", new String[] {"gravel", "mud", "clay"}, new String[] {"mossy_cobblestone", "gravel", "moss_block", "grass_block"});
	}

	private void roads() {
		for (int side : new int[] {-1, 1}) trail(new double[][] {{0, side * (half + 6)}, {side * 1.5, side * (half + r) / 2.0}, {-side, side * (r + 1)}}, 1.9, "dirt_path", "dirt_path", "coarse_dirt", "dirt_path", "gravel");
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			if (Math.abs(p[0]) < 5) continue;
			int gate = p[1] >= 0 ? 1 : -1;
			trail(new double[][] {{p[0], p[1]}, {p[0] * 0.55, p[1] * 0.5 + gate * (half + 8) * 0.55}, {0, gate * (half + 7.5)}}, 1.2, "dirt_path", "coarse_dirt", "dirt_path", "gravel");
		}
	}

	private void wall(Place p, int side) {
		int step = r < 30 ? 4 : 5;
		for (int x = -half; x <= half; x++) {
			for (int z = half - 2; z <= half; z++) for (int y = -4; y < high; y++) p.set(x, y, z, y == high - 1 ? z == half - 1 ? "polished_andesite" : "stone_bricks" : stone(p.atX(x, z), y, p.atZ(x, z)));
			// Arrow slits, deep enough to be dark.
			if (Math.floorMod(x, step) == step / 2 && Math.abs(x) < half - 4) {
				p.clear(x, 3, half);
				p.clear(x, 4, half);
				p.set(x, 5, half, under("stone_brick", "north"));
			}
			// A parapet that sticks out over the wall, on brackets.
			p.set(x, high - 1, half + 1, under("stone_brick", "north"));
			p.set(x, high, half + 1, "stone_bricks");
			boolean tooth = Math.floorMod(x, 4) < 2;
			p.set(x, high + 1, half + 1, tooth ? mix(x, 9, side * 40, "stone_bricks", "cracked_stone_bricks", "stone_bricks", "mossy_stone_bricks") : "stone_brick_slab");
			if (tooth) p.set(x, high + 2, half + 1, "stone_brick_slab");
			// Pillars against the outside.
			if (Math.floorMod(x, step) == 0 && Math.abs(x) < half - 3) {
				for (int y = -4; y < high - 2; y++) p.set(x, y, half + 1, y < 2 ? mix(x, y, side * 40, "cobblestone", "mossy_cobblestone", "tuff_bricks") : "stone_bricks");
				p.set(x, high - 2, half + 1, stairs("stone_brick", "north"));
				p.set(x, high - 1, half + 1, "polished_andesite");
			} else if (Math.floorMod(x, step) == step / 2 && Math.abs(x) > 6 && Math.abs(x) < half - 4) p.set(x, 2, half + 1, side % 2 == 0 ? "red_wall_banner[facing=south]" : "yellow_wall_banner[facing=south]");
			// Wooden rails and lamps on the inside.
			if (Math.floorMod(x, 6) == 3 && Math.abs(x) < half - 4) p.set(x, high, half - 2, "lantern");
		}
		p.floor(-half, half - 2, half, half, high);
		// Stairs up from the courtyard.
		for (int i = 0; i < high; i++) for (int w = 0; w < 2; w++) {
			int x = half - (r < 30 ? 4 : 6) - i;
			p.set(x, i, half - 3 - w, stairs("stone_brick", "west"));
			for (int y = 0; y < i; y++) p.set(x, y, half - 3 - w, stone(p.atX(x, 0), y, p.atZ(x, 0)));
			p.clear(x, i + 1, half - 3 - w);
		}
		// A lean-to with hay and barrels on the other half.
		if (r >= 30) for (int x = -half + 6; x < -5; x++) {
			for (int z = half - 5; z <= half - 3; z++) p.set(x, 3, z, z == half - 5 ? "spruce_slab[type=bottom]" : z == half - 4 ? "spruce_slab[type=top]" : "spruce_planks");
			if (Math.floorMod(x, 3) == 0) p.column(x, 0, 2, half - 5, "stripped_spruce_log");
			else if (chance(0.45)) {
				String stock = s.pick("hay_block", "barrel[facing=up]", "barrel[facing=north]", "spruce_planks", "target");
				p.set(x, 0, half - 3, stock);
				if (chance(0.4)) p.set(x, 1, half - 3, s.pick("hay_block", "barrel[facing=up]", "lantern"));
			}
		}
	}

	private void cornerTower(int cx, int cz) {
		int top = high + 5;
		tube(cx, cz, wide + 0.9, 3, -4, 1, this::stone);
		tube(cx, cz, wide, 1.3, -4, top - 1, this::stone);
		tube(cx, cz, wide, 1.3, high - 1, high - 1, (x, y, z) -> "polished_andesite");
		for (int y : new int[] {0, high, top}) tower(cx, cz, wide - 1.2, wide - 1.2, y - 1, y - 1, (x, b, z) -> "spruce_planks");
		for (int y = 0; y < top - 1; y++) if (y != high - 1) tower(cx, cz, wide - 1.3, wide - 1.3, y, y, (x, b, z) -> "");
		s.around(cx, cz, -1, wide, (x, z, d) -> {
			for (int y = 0; y < top; y++) if ("".equals(s.get(x, y, z))) s.clear(x, y, z);
			s.floor(x, z, top);
		});
		// The room on top is wider than the tower.
		s.around(cx, cz, wide, wide + 1.1, (x, z, d) -> s.set(x, top - 1, z, under("stone_brick", facing(cx - x, cz - z))));
		tube(cx, cz, wide + 1.1, 1.3, top, top + 3, (x, y, z) -> {
			double a = Math.atan2(z - cz, x - cx) / Math.TAU * 8, off = Math.abs(a - Math.round(a));
			if (y == top) return "stone_bricks";
			if (y == top + 3) return "polished_andesite";
			return off < 0.24 ? null : "stone_bricks";
		});
		spire(cx, top + 4, cz, wide + 2, 9, (x, y, z) -> s.random.nextInt(7) == 0 ? "waxed_weathered_cut_copper" : TILES, "gold_block");
		// Doors to the walk on the wall and to the courtyard.
		int ix = -Integer.signum(cx), iz = -Integer.signum(cz);
		for (int y = high; y < high + 3; y++) for (int w = 0; w < 1; w++) {
			for (int out = 2; out <= 4; out++) {
				s.clear(cx + ix * out, y, cz - 0);
				s.clear(cx, y, cz + iz * out);
			}
		}
		for (int y = 0; y < 3; y++) for (int out = 2; out <= 4; out++) {
			s.clear(cx + ix * out, y, cz + iz * (out - 1));
			s.clear(cx + ix * (out - 1), y, cz + iz * out);
			s.clear(cx + ix * out, y, cz + iz * out);
		}
		for (int y = 0; y < top; y++) {
			s.set(cx, y, cz, "stripped_spruce_log");
			s.set(cx - ix, y, cz, "ladder[facing=" + facing(-ix, 0) + "]");
			if (y > 0) s.clear(cx - ix, y - 1 + 1, cz - 5 * 0 + 0 * iz + 0 == cz ? cz + 99 : cz);
		}
		s.set(cx, top, cz, "lantern");
		s.set(cx + ix, high, cz + iz, "barrel[facing=up]");
		// Slits all the way up.
		for (int y : new int[] {4, high + 2}) for (int[] side : SIDES) {
			int x = cx + side[0] * (int) Math.round(wide), z = cz + side[1] * (int) Math.round(wide);
			if ((side[0] != 0 ? side[0] != ix : side[1] != iz) && s.solid(x, y, z)) s.set(x, y, z, "iron_bars");
		}
		s.take(cx, cz, wide + 2);
	}

	/** Two towers, an arch with a gate that's stuck half way, and a bridge on chains. */
	private void gatehouse(Place p) {
		int top = high + 4, off = 5;
		for (int side : new int[] {-1, 1}) {
			int gx = p.atX(side * off, half), gz = p.atZ(side * off, half);
			tower(gx, gz, 2.9, 2.9, -4, 0, this::stone);
			tower(gx, gz, 2.4, 2.4, 1, top - 1, this::stone);
			tower(gx, gz, 2.4, 2.4, high - 1, high - 1, (x, y, z) -> "polished_andesite");
			s.around(gx, gz, 2.4, 3.3, (x, z, d) -> {
				if (s.empty(x, top - 1, z)) s.set(x, top - 1, z, under("stone_brick", facing(gx - x, gz - z)));
				double a = Math.atan2(z - gz, x - gx) / Math.TAU * 8;
				s.set(x, top, z, "stone_bricks");
				if (Math.abs(a - Math.round(a)) < 0.27) s.set(x, top + 1, z, "stone_bricks");
				else s.set(x, top + 1, z, "stone_brick_slab");
			});
			s.around(gx, gz, -1, 2.4, (x, z, d) -> s.floor(x, z, top));
			if (r >= 30) {
				for (int[] c : new int[][] {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) s.column(gx + c[0], top, top + 2, gz + c[1], "stripped_dark_oak_log");
				spire(gx, top + 3, gz, 3.4, 6, (x, y, z) -> TILES, "gold_block");
			}
			for (int y = 2; y < 5; y++) p.set(side * off, y, half + 2, y == 2 ? "iron_bars" : "iron_bars");
			p.set(side * off, 5, half + 3, "red_wall_banner[facing=south]");
			p.set(side * 3, 3, half + 3, "wall_torch[facing=south]");
		}
		p.box(-2, 0, half - 2, 2, top - 2, half + 1, (x, y, z) -> stone(p.atX(x, z), y + 3, p.atZ(x, z)));
		for (int z = half - 2; z <= half + 1; z++) {
			p.open(-1, 0, z, 1, 3, z);
			p.set(-1, 3, z, under("stone_brick", "west"));
			p.set(1, 3, z, under("stone_brick", "east"));
		}
		p.set(0, 4, half + 1, "chiseled_stone_bricks");
		for (int x = -1; x <= 1; x++) {
			if (x == 0) p.set(x, 3, half, "iron_bars");
			p.set(x, 2, half, x == 0 ? null == null ? "iron_bars" : "" : "iron_bars");
			p.clear(x, 2, half);
		}
		for (int x = -2; x <= 2; x++) {
			p.set(x, top - 2, half + 2, under("stone_brick", "north"));
			p.set(x, top - 1, half + 2, "stone_bricks");
			p.set(x, top, half + 2, Math.floorMod(x, 2) == 0 ? "stone_bricks" : "stone_brick_slab");
			for (int z = half - 2; z <= half + 1; z++) p.set(x, top - 2, z, "stone_bricks");
		}
		p.floor(-2, half - 2, 2, half + 1, high + 3);
		// The bridge.
		for (int z = half + 1; z <= half + 7; z++) for (int x = -2; x <= 2; x++) {
			for (int y = 0; y < 3; y++) p.clear(x, y, z);
			if (z == half + 1 && Math.abs(x) == 2) {
				p.column(x, 0, 3, z, "stone_bricks");
				continue;
			}
			p.set(x, -1, z, Math.abs(x) == 2 ? "stripped_dark_oak_log[axis=z]" : "spruce_planks");
		}
		p.floor(-2, half + 2, 2, half + 7, 0);
		p.floor(-1, half - 2, 1, half + 1, 0);
		for (int side : new int[] {-1, 1}) for (int i = 0; i < 5; i++) p.set(side * 2, i, half + 7 - i, i == 0 ? "stone_brick_wall" : "iron_chain[axis=y]");
	}

	/** The other two sides: ladders over the wall, and a tower on wheels that the last army left behind. */
	private void breach(Place p) {
		for (int x : new int[] {-half / 2, half / 2}) {
			int at = Math.floorMod(x, r < 30 ? 4 : 5) == 0 ? x + 1 : x;
			for (int y = -1; y < high + 1; y++) p.set(at, y, half + 2, "ladder[facing=south]");
			for (int y = -1; y < high + 1; y++) p.set(at, y, half + 1, y < high - 1 ? stone(at, y, half) : "stone_bricks");
			p.clear(at, high + 1, half + 1);
			p.clear(at, high + 2, half + 1);
			for (int z = half + 2; z <= half + 6; z++) p.set(at, -2, z, "spruce_planks");
			for (int z = half + 2; z <= half + 6; z++) p.clear(at, -1, z);
			p.set(at, -1, half + 2, "ladder[facing=south]");
			p.floor(at, half + 2, at, half + 6, -1);
		}
		if (r < 30) return;
		int z = half + 4;
		p.box(-2, -4, z - 2, 2, -1, z + 2, (x, y, c) -> y == -1 ? "spruce_planks" : mix(x, y, c, "cobblestone", "gravel", "mossy_cobblestone"));
		for (int a : new int[] {-2, 2}) for (int c : new int[] {z - 2, z + 2}) p.column(a, 0, high + 4, c, "stripped_spruce_log");
		for (int y : new int[] {3, high, high + 4}) p.box(-2, y, z - 2, 2, y, z + 2, (x, b, c) -> Math.abs(x) == 2 || Math.abs(c - z) == 2 ? "stripped_dark_oak_log[axis=" + (Math.abs(x) == 2 ? "z" : "x") + "]" : x == 1 && c == z && b < high + 4 ? null : "spruce_planks");
		p.box(-2, 1, z - 1, 2, high - 1, z + 1, (x, y, c) -> Math.abs(x) == 2 && y != 3 ? (y + c) % 4 == 0 ? "spruce_trapdoor[facing=" + (x > 0 ? "east" : "west") + ",half=top,open=true]" : "spruce_planks" : null);
		for (int x = -1; x <= 1; x++) for (int y = 1; y < high; y++) if (y != 3) p.set(x, y, z - 2, y % 3 == 1 ? "leather_x".isEmpty() ? "" : "brown_wool" : "spruce_planks");
		for (int y = 0; y <= high; y++) {
			p.set(0, y, z, "stripped_spruce_log");
			p.set(1, y, z, "ladder[facing=east]");
		}
		for (int side : new int[] {-3, 3}) for (int c : new int[] {-1, 1}) {
			p.set(side, 0, z + c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
			p.set(side, 1, z + c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
		}
		for (int x = -1; x <= 1; x++) {
			p.set(x, high, half + 1, "spruce_planks");
			p.clear(x, high + 1, half + 1);
			p.clear(x, high + 2, half + 1);
			p.set(x, high + 5, z + 2, "spruce_fence");
		}
		p.set(0, high + 5, z, "lantern");
		p.floor(-2, z - 2, 2, z + 2, high + 1);
		// Planks over the moat behind it.
		for (int x = -1; x <= 1; x++) for (int c = z + 3; c <= half + 7; c++) if (p.empty(x, -1, c)) p.set(x, -1, c, "spruce_planks");
	}

	private void keep() {
		int top = 15, k = keep;
		int[] floors = {0, 5, 10};
		Block walls = (x, y, z) -> y < 1 ? "polished_andesite" : mix(x + 90, y, z, "stone_bricks", "stone_bricks", "polished_andesite", "stone_bricks", "cracked_stone_bricks", "andesite");
		s.box(-k, -1, -k, k, top - 1, k, (x, y, z) -> {
			boolean ex = Math.abs(x) == k, ez = Math.abs(z) == k;
			if (y == -1) return (x + z & 1) == 0 ? "polished_andesite" : "stone_bricks";
			if (ex || ez) return y % 5 == 4 ? "polished_andesite" : walls.at(x, y, z);
			return y == 4 || y == 9 || y == top - 1 ? (x + z) % 4 == 0 ? "dark_oak_planks" : "spruce_planks" : null;
		});
		s.around(0, 0, -1, k * 1.5, (x, z, d) -> {
			if (Math.max(Math.abs(x), Math.abs(z)) > k) return;
			for (int y = 0; y < top; y++) if (s.empty(x, y, z)) s.clear(x, y, z);
			s.floor(x, z, top);
		});
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			// Tall windows with round tops, one above the other.
			for (int y : floors) for (int x = -k + 3; x <= k - 3; x++) {
				if (Math.floorMod(x, 3) != 0 || y == 0 && x == 0) continue;
				p.set(x, y + 1, k, "light_blue_stained_glass_pane");
				p.set(x, y + 2, k, "light_blue_stained_glass_pane");
				p.set(x, y + 3, k, under("stone_brick", "north"));
				p.set(x, y, k + 1, y == 0 ? stairs("stone_brick", "north") : under("stone_brick", "north"));
			}
			// Pillars from the ground to the battlements.
			for (int x : new int[] {-1, 1}) {
				p.column(x * 2, 0, top - 2, k + 1, "stone_bricks");
				p.set(x * 2, 0, k + 1, "polished_andesite");
				p.set(x * 2, 5, k + 1, "chiseled_stone_bricks");
				p.set(x * 2, 10, k + 1, "chiseled_stone_bricks");
			}
			p.open(-1, 0, k, 1, 3, k);
			p.set(-1, 3, k, under("stone_brick", "west"));
			p.set(1, 3, k, under("stone_brick", "east"));
			for (int x = -1; x <= 1; x++) p.set(x, 4, k + 1, x == 0 ? "chiseled_stone_bricks" : under("stone_brick", "north"));
			for (int y = 8; y > 5; y--) p.set(0, y, k + 1, y == 8 ? "red_wall_banner[facing=south]" : null == null && p.empty(0, y, k + 1) ? "light[level=9]" : "light[level=9]");
			for (int x : new int[] {-1, 1}) p.set(x * 3, 2, k + 1, "wall_torch[facing=south]");
			// Battlements on brackets.
			for (int x = -k - 1; x <= k + 1; x++) {
				p.set(x, top - 1, k + 1, under("stone_brick", "north"));
				p.set(x, top, k + 1, "stone_bricks");
				boolean tooth = Math.floorMod(x, 4) < 2;
				p.set(x, top + 1, k + 1, tooth ? "stone_bricks" : "stone_brick_slab");
				if (tooth) p.set(x, top + 2, k + 1, "stone_brick_slab");
			}
		}
		// A small round tower on every corner.
		for (int cx : new int[] {-k, k}) for (int cz : new int[] {-k, k}) {
			tower(cx, cz, 1.6, 1.6, 0, top + 4, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) < k ? null : y % 5 == 4 ? "polished_andesite" : walls.at(x, y, z));
			s.around(cx, cz, 1.6, 2.5, (x, z, d) -> s.set(x, top + 4, z, under("stone_brick", facing(cx - x, cz - z))));
			spire(cx, top + 5, cz, 2.7, 5, (x, y, z) -> TILES, "gold_block");
		}
		// Stairs from floor to floor, turning around the walls.
		for (int level = 0; level < floors.length; level++) {
			int y = floors[level], rise = 5;
			Place p = new Place(0, y, 0, level);
			for (int step = 0; step < rise; step++) {
				int x = -k + 2 + step;
				if (x > k - 1) break;
				p.set(x, step, -k + 1, stairs("stone_brick", "east"));
				for (int up = 0; up < step; up++) p.set(x, up, -k + 1, "stone_bricks");
				for (int up = step + 1; up < step + 4; up++) if (up >= rise - 1) p.clear(x, up, -k + 1);
			}
			if (k < 6) for (int x = -k + 1; x < -k + 3; x++) p.clear(x, 4, -k + 1);
		}
		// Downstairs the hall, then the armory, then the king's room.
		for (int z = -k + 3; z <= k - 3; z++) {
			s.set(0, 0, z, "dark_oak_slab[type=top]");
			if (Math.floorMod(z, 2) == 0) for (int side : new int[] {-1, 1}) s.set(side, 0, z, stairs("dark_oak", side > 0 ? "east" : "west"));
			else if (chance(0.5)) s.set(0, 1, z, s.pick("white_candle[candles=3,lit=true]", "cake", "decorated_pot"));
		}
		for (int c : new int[] {-1, 1}) {
			s.set(c * (k - 1), 5, k - 1, "smithing_table");
			s.set(c * (k - 1), 6, k - 1, "lantern");
			s.set(c * (k - 1), 0, k - 1, "barrel[facing=up]");
			s.set(c * (k - 1), 1, k - 1, "barrel[facing=up]");
			s.set(c * (k - 1), 10, k - 1, "bookshelf");
			s.set(c * (k - 1), 11, k - 1, "bookshelf");
		}
		s.set(1, 5, k - 1, "grindstone[face=floor,facing=north]");
		s.set(-1, 5, k - 1, "anvil[facing=east]");
		for (int x = 0; x <= 1; x++) {
			s.set(x, 10, k - 2, "red_bed[facing=south,part=foot]");
			s.set(x, 10, k - 1, "red_bed[facing=south,part=head]");
		}
		s.box(-1, 10, -1, 1, 10, 1, "red_carpet");
		for (int y : floors) s.set(0, y + 3, 0, "lantern[hanging=true]");
		// The flag everyone fights for.
		s.set(0, top, 0, "chiseled_stone_bricks");
		for (int[] side : SIDES) s.set(side[0], top, side[1], stairs("stone_brick", facing(-side[0], -side[1])));
		flag(0, top + 1, 0, 9, 6, "stripped_dark_oak_log", "red", "yellow", "red", "red");
		s.set(0, top + 11, 0, "gold_block");
		s.heart = top;
		s.take(0, 0, k + 3);
	}

	private void courtyard() {
		int free = (half - 3 + keep) / 2 + 1;
		// A smithy.
		Place p = new Place(-free, 0, -free, 0);
		for (int a : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) p.column(a, 0, 2, c, "stripped_spruce_log");
		roof(p, -2, -2, 2, 2, 3, 1, "dark_oak", "spruce", (x, y, z) -> "spruce_planks");
		p.box(-1, 0, -2, 1, 2, -2, (x, y, z) -> mix(x, y, z, "cobblestone", "stone_bricks", "bricks"));
		p.set(0, 0, -1, "blast_furnace[facing=south,lit=true]");
		p.set(-1, 0, -1, "lava_cauldron");
		p.set(1, 0, -1, "anvil[facing=east]");
		p.set(1, 0, 1, "grindstone[face=floor,facing=north]");
		// A well with a roof.
		p = new Place(-free, 0, free, 0);
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (a != 0 || c != 0) p.set(a, 0, c, a != 0 && c != 0 ? "polished_andesite" : stairs("stone_brick", facing(-a, -c)));
		p.set(0, -1, 0, "water");
		p.set(0, -2, 0, "water");
		for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) p.column(a, 1, 2, c, "spruce_fence");
		spire(-free, 3, free, 2.4, 3, (x, y, z) -> "dark_oak_planks", null);
		p.set(0, 2, 0, "lantern[hanging=true]");
		// Where the archers train.
		p = new Place(free, 0, free, lookIn(free, free));
		for (int a = -2; a <= 2; a += 2) {
			p.set(a, 0, -1, "hay_block[axis=x]");
			p.set(a, 1, -1, a == 0 ? "carved_pumpkin[facing=south]" : "target");
			if (a == 0) p.set(a, 1, -1, "target");
		}
		p.set(3, 0, 1, "barrel[facing=up]");
		// An old oak with a bench around it.
		tree(free, 0, -free, "oak", r < 30 ? 7 : 9, r < 30 ? 3.2 : 4.4, 0.75, 4, 0);
		for (int i = 0; i < 6; i++) {
			int x = s.random.nextInt(half * 2 - 8) - half + 4, z = s.random.nextInt(half * 2 - 8) - half + 4;
			if (Math.max(Math.abs(x), Math.abs(z)) > keep + 3 && Math.min(Math.abs(x), Math.abs(z)) > 3 && s.empty(x, 0, z) && s.empty(x + 1, 0, z) && s.empty(x, 0, z + 1)) goods(x, 0, z, 4);
		}
	}

	/** The camp of whoever came to take it. */
	private void camp() {
		String[] colors = {"red", "blue", "yellow", "green"};
		s.spread(r < 30 ? 90 : 105, 2.8, half + 8, r - 1, (x, y, z) -> {
			if (Math.max(Math.abs(x), Math.abs(z)) < half + 9) return;
			switch (s.random.nextInt(8)) {
				case 0, 1 -> tent(x, y, z, s.pick(colors));
				case 2 -> trebuchet(x, y, z);
				case 3 -> stakes(x, z);
				case 4 -> fireplace(x, y, z, "oak");
				case 5 -> boulder(x, y, z, 1.8, 1.4, (a, b, c) -> mix(a, b, c, "stone", "andesite", "mossy_cobblestone"));
				default -> tree(x, y, z, s.pick("oak", "oak", "birch"), between(6, 9), between(3, 4.2), 0.75, 4, 0);
			}
		});
	}

	private void tent(int x, int y, int z, String color) {
		Place p = new Place(x, y, z, s.random.nextInt(4));
		for (int c = -2; c <= 2; c++) for (int row = 0; row < 4; row++) for (int side : new int[] {-1, 1}) {
			String cloth = (Math.abs(c) == 2 || row == 3 ? "white" : color) + "_wool";
			p.set(side * (3 - row), row, c, cloth);
			if (row == 0 && s.solid(p.atX(side * 3, c), y - 2, p.atZ(side * 3, c)) && p.empty(side * 3, -1, c)) p.set(side * 3, -1, c, cloth);
		}
		for (int c : new int[] {-2, 2}) p.column(0, 0, 2, c == 2 ? 3 : -3, "spruce_fence");
		p.set(0, 3, 3, "spruce_fence");
		p.set(0, 3, -3, "spruce_fence");
		p.set(0, 4, 3, color + "_wool");
		p.set(0, 0, -1, color + "_carpet");
		p.set(1, 0, -1, "barrel[facing=up]");
		p.set(-1, 0, 0, "hay_block");
		p.set(0, 2, 0, "lantern[hanging=true]");
	}

	private void trebuchet(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z) + 2);
		for (int side : new int[] {-2, 2}) {
			for (int c = -3; c <= 3; c++) p.set(side, 0, c, "stripped_oak_log[axis=z]");
			for (int i = 0; i < 3; i++) {
				p.set(side, 1 + i, -2 + i, stairs("oak", "south"));
				p.set(side, 1 + i, 2 - i, stairs("oak", "north"));
				p.column(side, 1, 4, 0, "stripped_oak_log");
			}
		}
		for (int a = -1; a <= 1; a++) {
			p.set(a, 0, -3, "stripped_oak_log[axis=x]");
			p.set(a, 0, 3, "stripped_oak_log[axis=x]");
			p.set(a, 4, 0, "stripped_dark_oak_log[axis=x]");
		}
		for (int i = -2; i <= 5; i++) p.set(0, 5 + (i + 1) / 2, i, i % 2 == 0 ? "stripped_spruce_log[axis=z]" : "spruce_slab[type=" + (i % 2 == 0 ? "top" : "bottom") + "]");
		p.set(0, 3, -2, "iron_chain[axis=y]");
		p.set(0, 2, -2, "cobbled_deepslate");
		p.set(0, 4, -2, "iron_chain[axis=y]");
		p.set(1, 0, 1, "cobblestone");
		p.set(1, 0, 2, "mossy_cobblestone");
		p.set(1, 1, 1, "cobblestone_slab");
	}

	/** Sharpened logs that lean towards the castle. */
	private void stakes(int x, int z) {
		double away = Math.hypot(x, z), tx = -z / away, tz = x / away;
		for (int i = -3; i <= 3; i++) {
			int px = (int) Math.round(x + tx * i), pz = (int) Math.round(z + tz * i), y = s.floor(px, pz), up = 1 + Math.floorMod(i, 2);
			s.column(px, y, y + up, pz, "stripped_spruce_wood");
			s.set(px, y + up + 1, pz, "spruce_fence");
		}
	}

	private void woods() {
		for (int i = 0; i < r * 5; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 11));
			int y = s.floor(p[0], p[1]);
			String ground = s.get(p[0], y - 1, p[1]);
			if (!s.free(p[0], p[1], 1.3) || !"grass_block".equals(ground) && !"podzol".equals(ground)) continue;
			int tall = 7 + s.random.nextInt(8);
			if (y + tall > 26) tall = Math.max(5, 26 - y);
			fir(p[0], y, p[1], tall, 1.6 + tall * 0.14, "spruce", false);
			s.take(p[0], p[1], 1.4);
		}
	}
}
