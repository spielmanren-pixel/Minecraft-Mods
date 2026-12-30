package dev.matchpoint;

/** An old house on a hill where nobody lives anymore. Two floors, an attic, a graveyard, and a secret way between the library and the crypt. */
final class ManorMap extends Craft {
	private static final String FRAME = "dark_oak_log", TILES = "deepslate_tile", GLASS = "orange_stained_glass_pane", GHOST = "soul_lantern[hanging=true]", LAMP = "lantern[hanging=true]";
	/** How far the house reaches to the sides, and to the front and the back. */
	private final int w, d;

	ManorMap(Sketch s) {
		super(s);
		w = r < 30 ? 9 : 12;
		d = r < 30 ? 6 : 8;
	}

	void draw() {
		views(2.6);
		s.bottom = -7;
		land((x, z, far) -> {
			double house = Math.max(Math.max(Math.abs(x) - w - 3, Math.abs(z) - d - 5), 0);
			return Math.max(0, (s.rough(x, z, 13, 1) + 0.32) * 3.2 * Sketch.smooth(house, 1, 9) * calm(x, z, 3.5, 10) * (1 - Sketch.smooth(far, r - 3, r) * 0.6)) + ridge(x, z, far, 5);
		}, (x, y, z, steep) -> {
			double patch = s.noise(x, z, 6, 11);
			return steep > 2.4 ? mix(x, y, z, "tuff", "stone", "andesite") : patch > 0.42 ? mix(x, y, z, "podzol", "coarse_dirt", "podzol") : patch < -0.45 ? "pale_moss_block" : "grass_block";
		}, (x, y, z) -> y > -4 ? "dirt" : y < -14 ? fade((-y - 14) / 7.0, "tuff", "deepslate", "cobbled_deepslate") : mix(x, y, z, "stone", "tuff", "stone", "andesite"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.05 * (i % 2 == 0 ? 1 : -1);
			trail(new double[][] {{p[0] * 1.05, p[1] * 1.05}, {p[0] * 0.7 - Math.sin(a) * bend, p[1] * 0.7 + Math.cos(a) * bend}, {p[0] * 0.3, p[1] * 0.3}}, 1.5, "cobblestone", "mossy_cobblestone", "gravel", "coarse_dirt", "stone_bricks");
		}
		house();
		if (r >= 34) fence();
		int[] crypt = crypt();
		if (crypt != null) passage(crypt);
		graves();
		pumpkins();
		well();
		trees();
		s.spread(150, 1.6, 12, r - 2, this::thing);
		lanterns();
		s.glow(6, 3, 8);
		bloom(0.3, 0.05, 6, r + 8, "closed_eyeblossom", "dead_bush", "closed_eyeblossom", "white_tulip");
	}

	// The house

	private void house() {
		Place p = new Place(0, 0, 0, 0);
		int up = 5, top = 10;
		p.open(-w - 3, 0, -d - 3, w + 3, 27, d + 5);
		p.box(-w - 1, -1, -d - 1, w + 1, -1, d + 1, "stone_bricks");
		p.box(-w - 1, -3, -d - 1, w + 1, -2, d + 1, "cobblestone");
		p.floor(-w - 1, -d - 1, w + 1, d + 1, 0);
		// Floors.
		p.box(-w, -1, -d, w, -1, d, (x, y, z) -> Math.abs(x) <= 3 ? (x + z & 1) == 0 ? "polished_deepslate" : "polished_diorite" : (z & 1) == 0 ? "dark_oak_planks" : "spruce_planks");
		p.box(-w, up, -d, w, up, d, (x, y, z) -> {
			boolean edge = Math.abs(x) == w || Math.abs(z) == d;
			if (edge) return FRAME + "[axis=" + (Math.abs(z) == d ? "x" : "z") + "]";
			// You can see all the way up from the hall.
			return Math.abs(x) <= 2 && z >= -d + 2 && z <= d - 3 ? null : (z & 1) == 0 ? "dark_oak_planks" : "spruce_planks";
		});
		p.box(-w, top, -d, w, top, d, (x, y, z) -> Math.abs(x) == w || Math.abs(z) == d ? FRAME + "[axis=" + (Math.abs(z) == d ? "x" : "z") + "]" : Math.abs(x) <= 2 && Math.abs(z) <= 2 ? null : "dark_oak_planks");
		// Walls.
		for (int floor = 0; floor < 2; floor++) {
			int from = floor == 0 ? 0 : up + 1, to = floor == 0 ? up - 1 : top - 1, f = floor;
			p.box(-w, from, -d, w, to, d, (x, y, z) -> {
				boolean ex = Math.abs(x) == w, ez = Math.abs(z) == d;
				if (!ex && !ez) {
					// Between the hall and the wings.
					if (Math.abs(x) != 4) return null;
					boolean way = Math.abs(Math.abs(z) - (f == 0 ? 2 : d - 3)) <= 0 || f == 0 && z == 1;
					return way && y < from + 3 ? null : z % 4 == 0 ? FRAME : mix(x, y, z, "dark_oak_planks", "dark_oak_planks", "stripped_dark_oak_wood");
				}
				if (ex && ez || ez && Math.abs(x) == 4 || ex && z == 0) return FRAME;
				if (f == 0 && y == 0) return mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "stone_bricks");
				return mix(x, y, z, "pale_oak_planks", "pale_oak_planks", "stripped_pale_oak_wood", "pale_oak_planks");
			});
		}
		// Tall windows, some with a light behind them.
		for (int turn = 0; turn < 4; turn++) {
			boolean front = turn % 2 == 0;
			Place q = new Place(0, 0, 0, turn);
			int half = front ? w : d, depth = front ? d : w;
			for (int at = -half + 2; at <= half - 2; at++) {
				boolean here = front ? Math.abs(at) > 4 && (half - 2 - Math.abs(at)) % 3 == 0 || at == 0 : (half - 2 - Math.abs(at)) % 3 == 0 && at != 0;
				if (!here) continue;
				String glass = chance(0.7) ? GLASS : chance(0.5) ? "gray_stained_glass_pane" : null;
				if (at != 0 || !front) {
					for (int y = 1; y <= 3; y++) if (glass == null) q.clear(at, y, depth);
					else q.set(at, y, depth, glass);
					q.set(at, 4, depth + 1, "dark_oak_slab[type=bottom]");
					q.set(at, 0, depth + 1, under("stone_brick", "north"));
				}
				String high = at == 0 ? GLASS : chance(0.75) ? GLASS : "gray_stained_glass_pane";
				for (int y = up + 2; y <= up + 3; y++) {
					q.set(at, y, depth, high);
					for (int side : new int[] {-1, 1}) if (chance(0.8)) q.set(at + side, y, depth + 1, "dark_oak_trapdoor[facing=south,half=bottom,open=true]");
				}
				q.set(at, up + 4, depth + 1, "dark_oak_slab[type=bottom]");
				q.set(at, up + 1, depth + 1, "dark_oak_slab[type=top]");
			}
			// A line of trim between the floors and below the roof.
			for (int x = -half; x <= half; x++) {
				q.add(x, up, depth + 1, under("dark_oak", "north"));
				q.add(x, top, depth + 1, under("dark_oak", "north"));
			}
		}
		roofs(top);
		porch(up);
		inside(up, top);
		turret(top);
		s.heart = 0;
		for (int x = -w; x <= w; x += 3) for (int z = -d; z <= d; z += 3) s.take(x, z, 4.2);
		s.take(0, d + 4, 4);
	}

	private void roofs(int top) {
		// The long one from side to side, and one that crosses it over the hall.
		Place turned = new Place(0, 0, 0, 1);
		Block wall = (x, y, z) -> mix(x, y, z, "pale_oak_planks", "stripped_pale_oak_wood", "pale_oak_planks");
		roof(turned, -d, -w, d, w, top + 1, 1, TILES, "dark_oak", (x, y, z) -> y < top + 5 && Math.abs(x) == 0 ? GLASS : wall.at(x, y, z));
		Place p = new Place(0, 0, 0, 0);
		int half = 4;
		for (int row = 0; row <= half + 1; row++) for (int side : new int[] {-1, 1}) {
			int x = half + 1 - row, y = top + 1 + row;
			for (int z = 0; z <= d + 2; z++) {
				boolean end = z == d + 2;
				// Only where it sticks out of the long roof.
				if (z < d + 1 - row) continue;
				p.set(side * x, y, z, x == 0 ? (end ? "dark_oak" : TILES) + "_slab" : stairs(end ? "dark_oak" : TILES, side > 0 ? "west" : "east"));
				if (x == 0) p.set(0, y - 1, z, end ? "dark_oak_planks" : "deepslate_tiles");
			}
			for (int in = 0; in < x; in++) p.set(side * in, y, d + 1, in == 0 && row < 3 && row > 0 ? GLASS : y == top + 1 ? "stripped_dark_oak_log[axis=x]" : wall.at(side * in, y, d + 1));
			for (int in = 0; in < x; in++) for (int z = d - row; z <= d; z++) p.clear(side * in, y, z);
		}
		// Holes where the rain comes in, and chimneys.
		for (int i = 0; i < 3; i++) {
			int x = (i - 1) * 7 + 3, z = chance(0.5) ? 4 : -4;
			for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int y = top + 2; y < top + 9; y++) if (Sketch.name(String.valueOf(s.get(x + a, y, z + b))).startsWith(TILES)) s.clear(x + a, y, z + b);
		}
		for (int side : new int[] {-1, 1}) {
			int x = side * (w - 3);
			s.column(x, 0, top + 7, -d + 1, "bricks");
			s.column(x + 1, 0, top + 7, -d + 1, "bricks");
			s.set(x, top + 8, -d + 1, "brick_wall");
			s.set(x + 1, top + 8, -d + 1, "brick_wall");
		}
	}

	private void porch(int up) {
		Place p = new Place(0, 0, 0, 0);
		p.box(-5, -1, d + 1, 5, -1, d + 3, (x, y, z) -> (x & 1) == 0 ? "dark_oak_planks" : "spruce_planks");
		for (int x : new int[] {-5, -2, 2, 5}) {
			p.column(x, 0, up - 1, d + 3, Math.abs(x) == 5 ? "stripped_pale_oak_wood" : "pale_oak_fence");
			if (Math.abs(x) == 5) p.set(x, 0, d + 3, "chiseled_stone_bricks");
		}
		p.box(-6, up, d + 1, 6, up, d + 4, (x, y, z) -> z == d + 4 || Math.abs(x) == 6 ? "deepslate_tile_slab" : "deepslate_tiles");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 3, up - 1, d + 2, LAMP);
			p.set(side * 4, 0, d + 2, chance(0.5) ? "jack_o_lantern[facing=south]" : "carved_pumpkin[facing=south]");
			for (int x = 3; x < 5; x++) p.set(side * x, 0, d + 3, "dark_oak_fence");
		}
		// The front door hangs open. There are two ways out at the back, and one on each side.
		p.open(-1, 0, d, 1, 3, d);
		for (int side : new int[] {-1, 1}) {
			p.set(side * 2, 0, d, "stripped_dark_oak_log");
			p.set(side * 2, 1, d, "stripped_dark_oak_log");
			p.set(side * 2, 2, d, "stripped_dark_oak_log");
			p.set(side * 2, 3, d, "stripped_dark_oak_log");
			p.set(side, 3, d, under("dark_oak", side > 0 ? "east" : "west"));
			int back = side * 3;
			p.open(back, 0, -d, back, 2, -d);
			p.set(back, 0, -d - 1, "stone_brick_slab");
			p.clear(back, 0, -d - 1);
			p.open(side * w, 0, side * 3, side * w, 2, side * 3);
		}
	}

	private void inside(int up, int top) {
		Place p = new Place(0, 0, 0, 0);
		// The big stairs in the hall, and a railing around the opening above.
		for (int i = 0; i <= up; i++) {
			int z = -d + 1 + up - i;
			for (int x = -1; x <= 1; x++) {
				p.set(x, i, z, stairs("dark_oak", "north"));
				for (int y = 0; y < i; y++) p.set(x, y, z, "dark_oak_planks");
				for (int y = i + 1; y < i + 4 && y <= top - 1; y++) p.clear(x, y, z);
			}
			if (i < up) for (int side : new int[] {-1, 1}) p.set(side * 2, i, z, i > 3 ? "dark_oak_fence" : "dark_oak_planks");
		}
		// A runner from the door to the stairs.
		for (int z = -d + up + 2; z < d; z++) if (z != 0) p.add(0, 0, z, "red_carpet");
		for (int z = -d + 2; z <= d - 3; z++) for (int side : new int[] {-1, 1}) if (p.empty(side * 3, up + 1, z) && z > -d + 3) p.set(side * 3, up + 1, z, "dark_oak_fence");
		for (int x = -2; x <= 2; x++) p.set(x, up + 1, d - 2, "dark_oak_fence");
		// A chandelier that somebody still lights.
		for (int y = top; y >= up + 3; y--) p.set(0, y, 1, "iron_chain");
		for (int[] side : SIDES) for (int far = 1; far <= 2; far++) p.set(side[0] * far, up + 2, 1 + side[1] * far, far == 1 ? "dark_oak_fence" : "lantern[hanging=false]");
		p.set(0, up + 2, 1, "dark_oak_planks");
		// The library, with a bookcase that stands a little open.
		for (int z = -d + 1; z < d; z++) {
			if (z == -3) continue;
			if (p.empty(-w + 1, 0, z) && z % 3 != 0) p.box(-w + 1, 0, z, -w + 1, 3, z, (x, y, c) -> chance(0.86) ? "bookshelf" : chance(0.5) ? "chiseled_bookshelf[facing=east]" : null);
		}
		for (int x = -w + 4; x <= -6; x++) for (int z : new int[] {-d + 4, d - 3}) p.box(x, 0, z, x, 2, z, (a, y, c) -> chance(0.9) ? "bookshelf" : null);
		p.set(-7, 0, 0, "dark_oak_fence");
		p.set(-7, 1, 0, "red_carpet");
		p.set(-8, 0, 0, stairs("dark_oak", "west"));
		p.set(-6, 0, 0, stairs("dark_oak", "east"));
		p.set(-7, 4, 0, LAMP);
		// The dining room. Dinner's been waiting for a while.
		for (int z = -d + 3; z <= d - 3; z++) {
			p.set(8, 0, z, z == -d + 3 || z == d - 3 ? "dark_oak_planks" : "dark_oak_slab[type=top]");
			if (z % 2 == 0) {
				p.set(7, 0, z, stairs("dark_oak", "west"));
				if (w > 9) p.set(9, 0, z, stairs("dark_oak", "east"));
			}
			String on = Math.floorMod(z, 3) == 0 ? "black_candle[candles=3,lit=true]" : chance(0.35) ? "cake[bites=3]" : null;
			if (on != null) p.set(8, 1, z, on);
		}
		p.set(8, 4, 0, LAMP);
		p.box(w - 4, 0, -d + 1, w - 1, 2, -d + 1, (x, y, z) -> x == w - 4 || x == w - 1 || y == 2 ? "bricks" : y == 0 ? "soul_campfire" : null);
		p.set(5, 0, d - 1, "black_concrete");
		p.set(6, 0, d - 1, "black_concrete");
		p.set(5, 0, d - 2, "smooth_quartz_slab[type=top]");
		p.set(6, 0, d - 2, "smooth_quartz_slab[type=top]");
		// Upstairs: bedrooms with a wall between them.
		for (int side : new int[] {-1, 1}) {
			for (int x = 5; x < w; x++) for (int y = up + 1; y < top; y++) if (!(x == 6 && y < up + 4)) p.set(side * x, y, 0, "dark_oak_planks");
			for (int back : new int[] {-1, 1}) {
				String bed = s.pick("gray", "purple", "black", "red");
				p.set(side * (w - 1), up + 1, back * (d - 2), bed + "_bed[facing=" + (back > 0 ? "south" : "north") + ",part=foot]");
				p.set(side * (w - 1), up + 1, back * (d - 1), bed + "_bed[facing=" + (back > 0 ? "south" : "north") + ",part=head]");
				p.set(side * (w - 2), up + 1, back * (d - 1), "barrel[facing=up]");
				p.set(side * (w - 2), up + 2, back * (d - 1), "white_candle[candles=2,lit=true]");
				p.set(side * 7, top - 1, back * 4, back > 0 ? LAMP : GHOST);
				p.set(side * 5, up + 1, back * (d - 1), s.pick("bookshelf", "chest[facing=" + (back > 0 ? "north" : "south") + "]", "loom[facing=north]", "note_block"));
			}
		}
		// A ladder to the attic, where the boxes are.
		for (int y = up + 1; y < top; y++) p.set(-w + 1, y, 0, "dark_oak_planks");
		for (int y = up + 1; y <= top; y++) p.set(-w + 1, y, -1, "ladder[facing=north]");
		goodsAt(6, top + 1, 2);
		goodsAt(-5, top + 1, -2);
		for (int x : new int[] {-6, 5}) p.set(x, top + 5, 0, LAMP);
		for (int y = top + 6; y < top + d + 1; y++) for (int x : new int[] {-6, 5}) if (p.empty(x, y, 0)) p.set(x, y, 0, "iron_chain");
		// Cobwebs, high up where nobody gets stuck.
		for (int i = 0; i < 46; i++) {
			int x = s.random.nextInt(2 * w - 1) - w + 1, z = s.random.nextInt(2 * d - 1) - d + 1, y = chance(0.5) ? up - 1 : top - 1;
			if (p.empty(x, y, z) && (!p.empty(x + 1, y, z) || !p.empty(x - 1, y, z) || !p.empty(x, y, z + 1) || !p.empty(x, y, z - 1))) p.set(x, y, z, "cobweb");
		}
	}

	private void goodsAt(int x, int y, int z) {
		for (int i = 0; i < 9; i++) {
			int px = x + s.random.nextInt(4), pz = z + s.random.nextInt(3) - 1;
			if (s.empty(px, y, pz)) s.set(px, y, pz, s.pick("barrel[facing=up]", "spruce_planks", "chest[facing=south]", "white_wool", "hay_block", "bookshelf"));
		}
	}

	/** A round tower on one corner. Its stairs go all the way up to a room with a view. */
	private void turret(int top) {
		int cx = -w - 1, cz = d + 1, high = top + 5;
		s.around(cx, cz, -1, 4.4, (x, z, far) -> {
			for (int y = 0; y <= high; y++) {
				if (far > 3.6) continue;
				if (far <= 2.6) s.clear(x, y, z);
				else s.set(x, y, z, y == 0 ? mix(x, y, z, "stone_bricks", "mossy_stone_bricks") : y == 5 || y == top || y == high ? "stripped_dark_oak_wood" : mix(x, y, z, "pale_oak_planks", "stripped_pale_oak_wood", "pale_oak_planks"));
			}
			s.set(x, -1, z, far > 3.6 ? s.get(x, -1, z) : "dark_oak_planks");
		});
		// Steps around the inside.
		int steps = 0;
		for (double a = Math.PI; steps <= top + 1; a += 0.42, steps++) {
			for (double out = 1.2; out < 2.7; out += 0.5) {
				int x = (int) Math.round(cx + Math.cos(a) * out), z = (int) Math.round(cz + Math.sin(a) * out);
				if (Math.hypot(x - cx, z - cz) <= 2.6) s.set(x, steps, z, "dark_oak_slab[type=top]");
			}
		}
		s.column(cx, 0, high - 1, cz, "stripped_dark_oak_log");
		// Windows on every level, and ways into the house.
		for (int level : new int[] {2, 7, top + 2}) for (int[] side : new int[][] {{-1, 0}, {0, 1}, {1, 0}, {0, -1}}) {
			int x = cx + side[0] * 3, z = cz + side[1] * 3;
			if (Math.abs(x) <= w && Math.abs(z) <= d || !s.solid(x, level, z)) continue;
			s.set(x, level, z, GLASS);
			s.set(x, level + 1, z, GLASS);
		}
		for (int level : new int[] {0, 6}) for (int i = 1; i <= 3; i++) for (int y = 0; y < 3; y++) {
			// A diagonal way through the corner.
			for (int[] off : new int[][] {{i, -i}, {i, -i + 1}}) s.clear(cx + off[0], level + y, cz + off[1]);
		}
		for (int i = 1; i <= 3; i++) for (int[] off : new int[][] {{i, -i}, {i, -i + 1}}) if (s.empty(cx + off[0], 5, cz + off[1])) s.set(cx + off[0], 5, cz + off[1], "dark_oak_planks");
		for (int y = 0; y < 3; y++) s.clear(cx - 3, y, cz);
		spire(cx, high + 1, cz, 4.3, 26 - high - 2 < 9 ? 26 - high - 2 : 9, (x, y, z) -> "deepslate_tiles", "polished_deepslate");
		s.set(cx, high, cz, "stripped_dark_oak_log");
		s.set(cx + 1, high, cz, GHOST);
		s.take(cx, cz, 4.6);
	}

	// Around it

	/** An iron fence with posts, open wherever a path goes and broken in some places. */
	private void fence() {
		int fw = w + 6, fd = d + 7;
		for (int turn = 0; turn < 4; turn++) {
			boolean front = turn % 2 == 0;
			int half = front ? fw : fd, depth = front ? fd : fw;
			Place q = new Place(0, 0, 0, turn);
			int gap = s.random.nextInt(2 * half - 4) - half + 2;
			for (int x = -half; x <= half; x++) {
				int px = q.atX(x, depth), pz = q.atZ(x, depth);
				if (Math.hypot(px, pz) > r - 2 || s.toLane(px, pz) < 1.6 || Math.abs(x - gap) < 2 || x == 0 || Math.abs(x) == 1) continue;
				int y = s.floor(px, pz);
				boolean post = Math.abs(x) % 6 == 2 || Math.abs(x) == half;
				if (post) {
					s.set(px, y, pz, "stone_bricks");
					s.set(px, y + 1, pz, mix(px, y, pz, "stone_bricks", "mossy_stone_bricks"));
					s.set(px, y + 2, pz, "stone_brick_wall");
					s.set(px, y + 3, pz, chance(0.5) ? "soul_lantern" : "stone_brick_slab");
				} else {
					s.set(px, y, pz, "iron_bars");
					s.set(px, y + 1, pz, "iron_bars");
				}
			}
		}
	}

	private int[] spot(double size, double from, double to) {
		for (int i = 0; i < 400; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(from, Math.max(from + 0.1, to)));
			if (Math.max(Math.abs(p[0]) - w, Math.abs(p[1]) - d) < size + 2) continue;
			if (s.free(p[0], p[1], size * (i < 250 ? 1 : 0.8))) return p;
		}
		return null;
	}

	private void level(int cx, int cz, double size, int y) {
		s.around(cx, cz, -1, size, (x, z, far) -> {
			if (Math.hypot(x, z) > r) return;
			for (int up = Math.min(s.floor(x, z), y) - 2; up < y; up++) s.set(x, up, z, up == y - 1 ? "grass_block" : "dirt");
			s.open(x, z, y);
			s.floor(x, z, y);
		});
	}

	/** A small temple for the dead, with steps down into the dark. */
	private int[] crypt() {
		int[] at = spot(5.4, 12, r - 6);
		if (at == null) return null;
		level(at[0], at[1], 6.4, 0);
		Place p = new Place(at[0], 0, at[1], lookIn(at[0], at[1]));
		p.box(-3, -1, -4, 3, -1, 4, "polished_tuff");
		p.box(-3, 0, -4, 3, 4, 3, (x, y, z) -> {
			boolean ex = Math.abs(x) == 3, ez = z == -4 || z == 3;
			if (y == 4) return ex || ez ? "chiseled_tuff" : "tuff_bricks";
			if (!ex && !ez) return null;
			if (ex && ez) return "polished_tuff";
			return mix(p.atX(x, z), y, p.atZ(x, z), "tuff_bricks", "mossy_cobblestone", "tuff_bricks", "tuff");
		});
		p.box(-2, 5, -3, 2, 5, 2, (x, y, z) -> Math.abs(x) == 2 ? stairs("tuff_brick", x < 0 ? "east" : "west") : "tuff_bricks");
		p.box(-1, 6, -3, 1, 6, 2, (x, y, z) -> Math.abs(x) == 1 ? stairs("tuff_brick", x < 0 ? "east" : "west") : "tuff_bricks");
		p.set(0, 7, 2, "stone_brick_wall");
		p.open(-1, 0, 3, 1, 2, 3);
		for (int side : new int[] {-1, 1}) {
			p.column(side * 2, 0, 3, 4, "polished_tuff_wall");
			p.set(side * 2, 4, 4, "tuff_brick_slab");
			p.set(side * 2, 3, 2, GHOST);
			p.box(side * 2, 0, -3, side * 2, 0, -1, (x, y, z) -> "stone_brick_slab[type=top]");
		}
		// Steps down at the back.
		for (int i = 0; i < 5; i++) {
			int z = 1 - i;
			for (int y = -i - 1; y < 4; y++) p.clear(0, y, z);
			p.set(0, -i - 1, z, stairs("tuff_brick", "south"));
			p.set(0, -i - 2, z, "tuff_bricks");
			for (int side : new int[] {-1, 1}) for (int y = -i - 1; y < 0; y++) p.set(side, y, z, "tuff_bricks");
		}
		s.take(at[0], at[1], 5.6);
		return new int[] {at[0], at[1], p.atX(0, -4), p.atZ(0, -4)};
	}

	/** Under the ground, from the bottom of the crypt to a corner of the library. */
	private void passage(int[] crypt) {
		int deep = -6, sx = -w + 3, sz = -d + 2;
		// Down from the library, behind the books.
		for (int i = 0; i < 6; i++) {
			int x = sx + i;
			for (int y = -i - 1; y < Math.min(4, 4 - i); y++) s.clear(x, y, sz);
			s.set(x, -i - 1, sz, stairs("stone_brick", "west"));
			s.set(x, -i - 2, sz, "stone_bricks");
			for (int side : new int[] {-1, 1}) for (int y = -i - 1; y < -1; y++) s.set(x, y, sz + side, "stone_bricks");
		}
		double[][] through = {{sx + 6, deep, sz}, {(sx + 6 + crypt[2]) * 0.5 + between(-3, 3), deep, (sz + crypt[3]) * 0.5 + between(-3, 3)}, {crypt[2], deep, crypt[3]}};
		java.util.List<double[]> points = curve(through, 0.5);
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < points.size(); i++) {
			double[] at = points.get(i);
			double wide = 1.5 + (i > points.size() * 0.42 && i < points.size() * 0.58 ? 1.6 : 0);
			int reach = pass == 0 ? 2 : 1;
			for (int x = (int) Math.floor(at[0] - wide - 1); x <= at[0] + wide + 1; x++) for (int z = (int) Math.floor(at[2] - wide - 1); z <= at[2] + wide + 1; z++) {
				double off = Math.hypot(x - at[0], z - at[2]);
				if (off > wide + (pass == 0 ? 1 : 0)) continue;
				for (int y = deep - 1; y <= deep + 3; y++) {
					boolean shell = y == deep - 1 || y == deep + 3;
					if (pass == 0) s.set(x, y, z, y == deep - 1 ? mix(x, y, z, "cobblestone", "mossy_cobblestone", "gravel", "stone_bricks") : mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "cobblestone"));
					else if (!shell) s.clear(x, y, z);
				}
			}
		}
		for (int i = 5; i < points.size(); i += 12) s.set((int) Math.round(points.get(i)[0]), deep + 2, (int) Math.round(points.get(i)[2]), GHOST);
		// A chest that somebody hid in the widest part.
		double[] middle = points.get(points.size() / 2);
		s.set((int) Math.round(middle[0]) + 2, deep, (int) Math.round(middle[2]), "chest[facing=west]");
		s.set((int) Math.round(middle[0]) - 2, deep, (int) Math.round(middle[2]), "skeleton_skull[rotation=4]");
	}

	private void graves() {
		int yards = r < 30 ? 1 : r < 50 ? 2 : 4;
		for (int yard = 0; yard < yards; yard++) {
			int[] at = spot(4.8, 11, r - 5);
			if (at == null) return;
			int y = Math.max(0, s.floor(at[0], at[1]));
			level(at[0], at[1], 6, y);
			int look = lookIn(at[0], at[1]);
			Place p = new Place(at[0], y, at[1], look);
			for (int x = -4; x <= 4; x += 2) for (int z = -3; z <= 3; z += 3) {
				if (chance(0.14) || Math.hypot(x, z) > 5) continue;
				stone(p, x, z);
			}
			s.take(at[0], at[1], 5.2);
		}
	}

	private void stone(Place p, int x, int z) {
		p.set(x, -1, z + 1, s.pick("coarse_dirt", "podzol", "rooted_dirt"));
		p.set(x, -1, z, "coarse_dirt");
		switch (s.random.nextInt(5)) {
			case 0 -> {
				p.set(x, 0, z, "stone_bricks");
				p.set(x, 1, z, "stone_brick_slab");
			}
			case 1 -> p.set(x, 0, z, "mossy_stone_brick_wall");
			case 2 -> {
				p.set(x, 0, z, "polished_andesite");
				p.set(x, 1, z, "stone_brick_wall");
			}
			case 3 -> p.set(x, 0, z, "chiseled_stone_bricks");
			default -> {
				p.set(x, 0, z, "cobblestone_wall");
				p.set(x, 1, z, "andesite_wall");
			}
		}
		if (chance(0.3)) p.set(x, 0, z + 1, s.pick("potted_white_tulip", "potted_fern", "white_candle[candles=2,lit=true]", "soul_lantern"));
		if (chance(0.12)) {
			// This one's open.
			p.clear(x, -1, z + 1);
			p.set(x, -2, z + 1, "soul_soil");
		}
	}

	private void pumpkins() {
		int[] at = spot(4.6, 11, r - 5);
		if (at == null) return;
		int y = Math.max(0, s.floor(at[0], at[1]));
		level(at[0], at[1], 6, y);
		s.around(at[0], at[1], -1, 4.6, (x, z, far) -> {
			boolean row = Math.floorMod(x, 3) != 0;
			s.set(x, y - 1, z, row ? "coarse_dirt" : "podzol");
			if (!row || far < 1.4) return;
			if (chance(0.3)) s.set(x, y, z, chance(0.22) ? "jack_o_lantern[facing=" + s.pick("north", "south", "east", "west") + "]" : "pumpkin");
			else if (chance(0.3)) s.set(x, y, z, "fern");
		});
		// A scarecrow.
		s.set(at[0], y, at[1], "dark_oak_fence");
		s.set(at[0], y + 1, at[1], "hay_block");
		s.set(at[0] + 1, y + 1, at[1], "dark_oak_fence");
		s.set(at[0] - 1, y + 1, at[1], "dark_oak_fence");
		s.set(at[0], y + 2, at[1], "jack_o_lantern[facing=" + facing(-at[0], -at[1]) + "]");
		s.set(at[0], y + 3, at[1], "black_carpet");
		s.take(at[0], at[1], 4.8);
	}

	private void well() {
		int[] at = spot(2.6, 11, r - 4);
		if (at == null) return;
		int y = Math.max(0, s.floor(at[0], at[1]));
		level(at[0], at[1], 3.2, y);
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			boolean middle = x == 0 && z == 0;
			s.set(at[0] + x, y, at[1] + z, middle ? "water" : mix(x, y, z, "cobblestone", "mossy_cobblestone"));
			if (middle) s.set(at[0], y - 1, at[1], "water");
			if (middle) s.set(at[0], y - 2, at[1], "cobblestone");
			if (x != 0 && z != 0) s.column(at[0] + x, y + 1, y + 2, at[1] + z, "dark_oak_fence");
			s.set(at[0] + x, y + 3, at[1] + z, middle ? "dark_oak_planks" : "dark_oak_slab");
		}
		s.set(at[0], y + 2, at[1], "iron_chain");
		s.take(at[0], at[1], 2.8);
	}

	private void trees() {
		s.spread(r < 30 ? 190 : 210, 2.6, 12, r - 1.5, this::deadTree);
		for (int i = 0; i < r * 1.5; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 2.8, r + 10));
			int y = s.floor(p[0], p[1]);
			if (!s.free(p[0], p[1], 2) || !s.solid(p[0], y - 1, p[1])) continue;
			deadTree(p[0], y, p[1]);
			s.take(p[0], p[1], 2.3);
		}
	}

	private void deadTree(int x, int y, int z) {
		boolean pale = chance(0.35);
		bareTree(x, y, z, pale ? "pale_oak" : "dark_oak", between(6, 10.5));
		if (chance(0.3)) s.around(x, z, -1, 2.4, (px, pz, far) -> {
			int at = s.floor(px, pz);
			if (s.empty(px, at, pz) && s.solid(px, at - 1, pz) && chance(0.4)) s.set(px, at, pz, "pale_moss_carpet");
		});
	}

	/** What lies around near an old house. */
	private void thing(int x, int y, int z) {
		switch (s.random.nextInt(5)) {
			case 0 -> boulder(x, y, z, 1.4, 1.1, (a, b, c) -> mix(a, b, c, "tuff", "mossy_cobblestone", "andesite"));
			case 1 -> shrub(x, y, z, 1.7, "dark_oak", "pale_oak", "dark_oak");
			case 2 -> {
				s.set(x, y, z, "stone_bricks");
				s.set(x, y + 1, z, "stone_brick_wall");
				s.set(x, y + 2, z, "skeleton_skull[rotation=" + s.random.nextInt(16) + "]");
			}
			case 3 -> {
				for (int i = 0; i < 3; i++) if (s.empty(x + i - 1, y, z + i % 2)) s.set(x + i - 1, y, z + i % 2, i == 1 ? "jack_o_lantern[facing=" + facing(-x, -z) + "]" : "pumpkin");
			}
			default -> {
				s.set(x, y, z, "cobblestone_wall");
				s.set(x + 1, y, z, "cobblestone_wall");
				s.set(x + 2, y, z, "mossy_cobblestone_wall");
				s.set(x, y + 1, z, "candle[candles=3,lit=true]");
			}
		}
	}

	/** Lanterns with blue fire along the paths. */
	private void lanterns() {
		for (int i = 0; i < s.players; i++) {
			double a = Math.TAU * i / s.players;
			int n = 0;
			for (double out = Math.max(w, d) + 5; out < r - 4; out += 7) {
				int side = n++ % 2 == 0 ? 1 : -1;
				int x = (int) Math.round(Math.cos(a) * out - Math.sin(a) * side * 3), z = (int) Math.round(Math.sin(a) * out + Math.cos(a) * side * 3), y = s.floor(x, z);
				if (!s.empty(x, y, z) || !s.empty(x, y + 4, z) || !s.solid(x, y - 1, z)) continue;
				boolean along = Math.abs(Math.cos(a)) > 0.7;
				armLamp(x, y, z, along ? 0 : side * (Math.sin(a) > 0 ? 1 : -1), along ? side * (Math.cos(a) > 0 ? -1 : 1) : 0, "dark_oak", "cobblestone_wall", "soul_lantern");
			}
		}
	}
}
