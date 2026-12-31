package dev.matchpoint;

/**
 * The three houses in the lobby, with everything in them: an inn, a library and a bakery. All of them are nine blocks
 * wide and deep, have two floors and a staircase along the back wall, and share their stone, wood and roofs.
 */
final class Homes {
	/** Half as wide as a house, how deep it is, and where the floor upstairs and the roof begin. */
	static final int HALF = 4, DEEP = 8, UP = 5, EAVES = 9;
	private static final String STONE = "cut_sandstone", LOW = "smooth_sandstone", HIGH = "mushroom_stem", POST = "stripped_dark_oak_log", WOOD = "dark_oak", PLANKS = "spruce_planks";
	private static final Tones TILES = Tones.of("bricks", "bricks", "bricks");

	private final Sketch s;
	private final Mason mason;
	private Mason.Plot p;

	Homes(Sketch s) {
		this.s = s;
		mason = new Mason(s);
	}

	// What all of them have

	/** Walls, floors, posts at the corners, a door, and a staircase. */
	private void shell(Mason.Plot plot, boolean gable) {
		p = plot;
		new Houses(s).level(p, HALF + 1, DEEP + 1, "stone", "grass_block");
		// Whatever hangs over from the great tree stays out of the rooms.
		for (int u = -HALF - 2; u <= HALF + 2; u++) for (int v = -2; v <= DEEP + 2; v++) for (int h = 0; h < EAVES + 9; h++) if (String.valueOf(p.get(u, h, v)).contains("_leaves") || Math.abs(u) <= HALF && v >= 0 && v <= DEEP) p.clear(u, h, v);
		for (int u = -HALF; u <= HALF; u++) for (int v = 0; v <= DEEP; v++) {
			boolean side = Math.abs(u) == HALF, end = v == 0 || v == DEEP, corner = side && end;
			for (int h = 0; h < EAVES; h++) p.clear(u, h, v);
			p.set(u, -1, v, side || end ? STONE : PLANKS);
			for (int h = -2; h > -4; h--) p.set(u, h, v, "stone");
			p.floor(u, v, 0);
			p.set(u, UP - 1, v, side || end ? POST + "[axis=" + (corner ? "y" : end ? "x" : "z") + "]" : PLANKS);
			if (!side && !end) continue;
			for (int h = 0; h < EAVES; h++) if (h != UP - 1) p.set(u, h, v, corner ? POST + "[axis=y]" : h == EAVES - 1 ? POST + "[axis=" + (end ? "x" : "z") + "]" : h == 0 ? STONE : h < UP - 1 ? LOW : HIGH);
		}
		// The door, between two posts, with a step in front of it.
		for (int sgn : new int[] {-1, 1}) for (int h = 0; h < UP - 1; h++) p.set(sgn, h, 0, POST + "[axis=y]");
		p.set(0, 2, 0, "glass");
		for (String half : new String[] {"lower", "upper"}) p.set(0, half.equals("lower") ? 0 : 1, 0, WOOD + "_door[facing=north,half=" + half + ",hinge=left,open=false,powered=false]");
		p.set(0, 3, 0, POST + "[axis=x]");
		for (int u = -1; u <= 1; u++) p.set(u, -1, -1, "smooth_sandstone");
		stairs();
		double rise = (HALF + 0.5 + 1) * 1.12;
		Mason.Plot q = gable ? new Mason.Plot(s, p.wx(-HALF, 0), p.y, p.wz(-HALF, 0), p.turn + 1) : p;
		int u0 = gable ? -DEEP : -HALF, u1 = gable ? 0 : HALF, deep = gable ? HALF * 2 : DEEP;
		mason.gableEnds(q, u0, 0, u1, deep, EAVES, rise, 1, Mason.SWEPT, HIGH, POST);
		mason.gable(q, u0, 0, u1, deep, EAVES, rise, 1, 0.8, Mason.SWEPT, TILES, WOOD + "_planks");
		// Beams under the roof.
		for (int k : new int[] {2, 6}) for (int i = gable ? -HALF + 1 : 1; i < (gable ? HALF : DEEP); i++) p.set(gable ? i : k - 4, EAVES - 1, gable ? k : i, POST + "[axis=" + (gable ? "x" : "z") + "]");
		s.light(p.wx(0, 3), p.y + 2, p.wz(0, 3), 12);
		s.light(p.wx(0, 3), p.y + UP + 2, p.wz(0, 3), 12);
	}

	/** Up along the back wall, with things kept under it, and a rail around the hole in the floor. */
	private void stairs() {
		int back = DEEP - 1;
		for (int i = 0; i < UP; i++) {
			int u = i - 1;
			p.set(u, i, back, "spruce_stairs[facing=east]");
			if (i > 0) for (int h = i + 1; h < i + 4; h++) p.clear(u, h, back);
			if (i > 1) p.set(u, i - 1, back, "spruce_stairs[facing=west,half=top]");
		}
		for (int u = 0; u < HALF - 1; u++) p.set(u, UP, back - 1, WOOD + "_fence");
		p.set(-1, UP, back, WOOD + "_fence");
		p.set(-1, UP, back - 1, WOOD + "_fence");
	}

	/** Glass from one place to another in a wall, with a sill, and shutters next to it when there's room. */
	private void window(boolean end, int at, int from, int to, int low, int high, boolean shutters) {
		int out = at == 0 || at == -HALF ? -1 : 1;
		for (int i = from; i <= to; i++) for (int h = low; h <= high; h++) set(end, i, h, at, "glass_pane");
		if (!shutters) return;
		String facing = end ? out < 0 ? "south" : "north" : out < 0 ? "west" : "east";
		for (int i : new int[] {from - 1, to + 1}) for (int h = low; h <= high; h++) set(end, i, h, at + out, "spruce_trapdoor[facing=" + facing + ",open=true,half=" + (h == low ? "bottom" : "top") + "]");
	}

	private void set(boolean end, int along, int h, int at, String block) {
		if (end) p.set(along, h, at, block);
		else p.set(at, h, along, block);
	}

	/** A box of flowers under a window at the front. */
	private void flowers(int from, int to, int h, String... kinds) {
		for (int u = from; u <= to; u++) {
			p.set(u, h, -1, "moss_block");
			p.set(u, h, -2, "spruce_trapdoor[facing=south,open=true,half=bottom]");
			p.set(u, h + 1, -1, kinds[Math.floorMod(u - from, kinds.length)]);
			if (h > 0) p.set(u, h - 1, -1, "spruce_trapdoor[facing=south,open=false,half=top]");
		}
		p.set(from - 1, h, -1, "spruce_trapdoor[facing=west,open=true,half=bottom]");
		p.set(to + 1, h, -1, "spruce_trapdoor[facing=east,open=true,half=bottom]");
	}

	/** A fire in the wall on the left, and a chimney that goes up outside. */
	private void hearth(int v, String fire) {
		for (int k = -1; k <= 1; k++) for (int h = -1; h < UP; h++) {
			p.set(-HALF, h, v + k, "bricks");
			p.set(-HALF - 1, h, v + k, h == UP - 1 && k != 0 ? "brick_stairs[facing=" + (k < 0 ? "north" : "south") + "]" : "bricks");
		}
		for (int h = -2; h > -5; h--) for (int k = -1; k <= 1; k++) if (!s.solid(p.wx(-HALF - 1, v + k), p.y + h, p.wz(-HALF - 1, v + k))) p.set(-HALF - 1, h, v + k, "stone");
		p.set(-HALF, 0, v, fire);
		p.clear(-HALF, 1, v);
		for (int h = UP; h <= EAVES + 7; h++) p.set(-HALF - 1, h, v, "bricks");
		p.set(-HALF - 1, EAVES + 8, v, "brick_slab");
		for (int k = -1; k <= 1; k++) p.set(-HALF + 1, -1, v + k, "bricks");
	}

	/** One leg and a top. */
	private void table(int u, int h, int v) {
		p.set(u, h, v, WOOD + "_fence");
		p.set(u, h + 1, v, WOOD + "_pressure_plate");
	}

	private void chair(int u, int h, int v, String back) {
		p.set(u, h, v, "spruce_stairs[facing=" + back + "]");
	}

	private void rug(int u0, int u1, int h, int v0, int v1, String inside, String edge) {
		for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) p.add(u, h, v, (u == u0 || u == u1 || v == v0 || v == v1 ? edge : inside) + "_carpet");
	}

	/** Its head is at this place, next to the wall it looks at. */
	private void bed(int u, int h, int v, String facing, String color) {
		int du = facing.equals("west") ? 1 : facing.equals("east") ? -1 : 0, dv = facing.equals("north") ? -1 : facing.equals("south") ? 1 : 0;
		p.set(u, h, v, color + "_bed[facing=" + facing + ",part=head]");
		p.set(u + du, h, v + dv, color + "_bed[facing=" + facing + ",part=foot]");
	}

	private void lamp(int u, int h, int v, int chain) {
		for (int i = 0; i < chain; i++) p.set(u, h - i, v, "iron_chain[axis=y]");
		p.set(u, h - chain, v, "lantern[hanging=true]");
	}

	/** Lanterns on both sides of the door. */
	private void porch() {
		for (int sgn : new int[] {-1, 1}) {
			p.set(sgn, 3, -1, "spruce_trapdoor[facing=south,open=false,half=top]");
			p.set(sgn, 2, -1, "lantern[hanging=true]");
		}
		p.set(0, 3, -1, "spruce_trapdoor[facing=south,open=false,half=top]");
	}

	// The inn

	/** A fire with two armchairs, a bar, and a room with two beds under the roof. */
	void inn(Mason.Plot plot) {
		shell(plot, true);
		hearth(4, "campfire[lit=true]");
		window(true, 0, -3, -2, 1, 2, false);
		window(true, 0, 2, 3, 1, 2, false);
		window(false, HALF, 3, 5, 1, 2, true);
		window(true, 0, -1, 1, UP + 1, UP + 2, false);
		window(false, HALF, 3, 5, UP + 1, UP + 2, true);
		window(true, DEEP, -2, -1, UP + 1, UP + 2, true);
		flowers(-3, -2, 0, "red_tulip", "white_tulip");
		flowers(2, 3, 0, "white_tulip", "red_tulip");
		porch();
		balcony();
		bench(6, 3, "west");
		p.set(5, 0, 1, "barrel[facing=up]");
		p.set(5, 0, 7, "barrel[facing=up]");
		p.set(5, 1, 7, "potted_fern");
		// The mantel, and the chairs in front of it.
		for (int v = 3; v <= 5; v++) p.set(-3, 2, v, "spruce_slab[type=top]");
		p.set(-3, 3, 3, "candle[candles=3,lit=true]");
		p.set(-3, 3, 4, "potted_fern");
		p.set(-3, 3, 5, "candle[candles=2,lit=true]");
		chair(-1, 0, 3, "east");
		chair(-1, 0, 5, "east");
		table(-1, 0, 4);
		rug(-2, -2, 0, 2, 6, "red", "red");
		// A table at the window.
		table(-3, 0, 1);
		chair(-2, 0, 1, "east");
		// The bar: a counter around whoever works there, kegs, a stove and a sink.
		for (int v = 3; v <= 5; v++) p.set(1, 0, v, WOOD + "_stairs[facing=east,half=top]");
		p.set(1, 0, 2, WOOD + "_stairs[facing=east,half=top]");
		p.set(2, 0, 2, WOOD + "_stairs[facing=north,half=top]");
		p.set(3, 0, 2, "barrel[facing=up]");
		p.set(1, 1, 2, "potted_red_tulip");
		p.set(1, 1, 4, "cake");
		p.set(3, 1, 2, "decorated_pot[facing=south]");
		p.set(3, 0, 3, "smoker[facing=west,lit=false]");
		p.set(3, 0, 4, "barrel[facing=west]");
		p.set(3, 0, 5, "water_cauldron[level=3]");
		p.set(3, 0, 6, "barrel[facing=west]");
		p.set(3, 1, 6, "barrel[facing=west]");
		p.set(3, 2, 6, "candle[candles=1,lit=true]");
		for (int v : new int[] {3, 5}) p.set(0, 0, v, "spruce_slab[type=bottom]");
		// What's kept under the stairs, and a plant in the corner.
		p.set(1, 0, 7, "barrel[facing=south]");
		p.set(2, 0, 7, "barrel[facing=up]");
		p.set(2, 1, 7, "barrel[facing=south]");
		p.set(-3, 0, 7, "potted_azalea_bush");
		shelf(-3, 2, 7, "south", "decorated_pot[facing=south]", "candle[candles=2,lit=true]");
		lamp(0, 3, 4, 0);
		lamp(-2, 3, 6, 0);
		// Upstairs.
		bed(-3, UP, 2, "west", "red");
		bed(-3, UP, 5, "west", "red");
		for (int v : new int[] {2, 5}) p.set(-3, UP + 1, v, "spruce_trapdoor[facing=east,open=true,half=bottom]");
		p.set(-3, UP, 3, "barrel[facing=east]");
		p.set(-3, UP, 4, "barrel[facing=east]");
		p.set(-3, UP + 1, 3, "lantern");
		p.set(-3, UP + 1, 4, "potted_cornflower");
		p.set(-3, UP, 1, "spruce_planks");
		p.set(-3, UP + 1, 1, "potted_fern");
		p.set(-3, UP, 7, "chest[facing=east]");
		p.set(3, UP, 1, "bookshelf");
		p.set(3, UP + 1, 1, "bookshelf");
		p.set(3, UP + 2, 1, "potted_white_tulip");
		p.set(3, UP, 3, WOOD + "_stairs[facing=east,half=top]");
		p.set(3, UP, 4, WOOD + "_stairs[facing=east,half=top]");
		p.set(3, UP + 1, 3, "candle[candles=2,lit=true]");
		chair(2, UP, 4, "west");
		rug(-1, 1, UP, 2, 5, "white", "red");
		lamp(0, EAVES + 3, 4, 3);
	}

	/** Over the door, with a rail and flowers. */
	private void balcony() {
		for (int u = -2; u <= 2; u++) for (int v = -2; v < 0; v++) p.set(u, UP - 1, v, "spruce_slab[type=top]");
		for (int u = -2; u <= 2; u++) p.set(u, UP, -2, WOOD + "_fence");
		for (int sgn : new int[] {-2, 2}) {
			p.set(sgn, UP, -1, WOOD + "_fence");
			p.set(sgn, UP - 2, -1, WOOD + "_stairs[facing=north,half=top]");
		}
		p.set(0, UP, 0, WOOD + "_door[facing=north,half=lower,hinge=left,open=false,powered=false]");
		p.set(0, UP + 1, 0, WOOD + "_door[facing=north,half=upper,hinge=left,open=false,powered=false]");
		p.set(0, UP + 2, 0, "glass");
		p.set(-1, UP, -1, "potted_azalea_bush");
	}

	// The library

	/** Shelves up to the ceiling, a long table, a seat in the window, and a study under the roof. */
	void library(Mason.Plot plot) {
		shell(plot, false);
		window(true, 0, -3, -2, 1, 2, false);
		window(true, 0, 2, 3, 1, 2, false);
		window(false, -HALF, 3, 5, 1, 2, true);
		window(false, HALF, 3, 5, 1, 2, true);
		for (int u : new int[] {-3, 2}) window(true, 0, u, u + 1, UP + 1, UP + 2, true);
		window(false, -HALF, 3, 5, UP + 1, UP + 2, true);
		window(false, HALF, 3, 5, UP + 1, UP + 2, true);
		window(true, DEEP, -1, 1, UP + 1, UP + 2, true);
		dormer();
		bench(-6, 3, "east");
		flowers(-3, -2, 0, "cornflower", "oxeye_daisy");
		flowers(2, 3, 0, "oxeye_daisy", "cornflower");
		porch();
		// Shelves in every corner, and seats in the windows between them.
		for (int sgn : new int[] {-1, 1}) {
			for (int v : new int[] {1, 2, 6}) for (int h = 0; h < UP - 1; h++) if (sgn < 0 || v < 6) p.set(sgn * 3, h, v, Math.floorMod(h * 3 + v + sgn, 5) == 0 ? "chiseled_bookshelf[facing=" + (sgn < 0 ? "east" : "west") + "]" : "bookshelf");
			for (int v = 3; v <= 5; v++) {
				p.set(sgn * 3, 0, v, "spruce_slab[type=bottom]");
				p.set(sgn * 3, 3, v, "bookshelf");
			}
		}
		for (int h = 0; h < UP - 1; h++) p.set(-3, h, 7, h == 2 ? "chiseled_bookshelf[facing=south]" : "bookshelf");
		for (int h = 0; h < UP - 1; h++) p.set(-2, h, 1, "ladder[facing=east]");
		// The long table.
		for (int v = 3; v <= 5; v++) p.set(0, 0, v, WOOD + "_slab[type=top]");
		p.set(0, 1, 3, "candle[candles=3,lit=true]");
		p.set(0, 1, 5, "potted_blue_orchid");
		for (int v : new int[] {3, 5}) {
			chair(-1, 0, v, "west");
			chair(1, 0, v, "east");
		}
		rug(-2, 2, 0, 2, 6, "green", "green");
		p.set(2, 0, 1, "lectern[facing=west]");
		p.set(1, 0, 7, "cartography_table");
		p.set(2, 0, 7, "bookshelf");
		p.set(2, 1, 7, "bookshelf");
		p.set(3, 0, 7, "bookshelf");
		p.set(3, 1, 7, "bookshelf");
		p.set(3, 2, 7, "bookshelf");
		lamp(0, 3, 4, 0);
		// The study: a desk in the window, an armchair, stones from far away, and more books.
		for (int u = -1; u <= 1; u++) p.set(u, UP, 1, WOOD + "_stairs[facing=south,half=top]");
		p.set(-1, UP + 1, 1, "lantern");
		p.set(1, UP + 1, 1, "potted_fern");
		chair(0, UP, 2, "north");
		for (int h = UP; h < UP + 3; h++) for (int v : new int[] {1, 2}) p.set(-3, h, v, h == UP + 1 && v == 2 ? "chiseled_bookshelf[facing=east]" : "bookshelf");
		p.set(-3, UP, 6, "bookshelf");
		p.set(-3, UP + 1, 6, "amethyst_cluster[facing=up]");
		p.set(-3, UP, 7, "bookshelf");
		p.set(-3, UP + 1, 7, "bookshelf");
		p.set(-3, UP, 4, "spruce_slab[type=bottom]");
		p.set(-3, UP, 3, "spruce_slab[type=bottom]");
		p.set(-3, UP, 5, "spruce_slab[type=bottom]");
		p.set(3, UP, 1, "chest[facing=west]");
		p.set(3, UP, 2, "bookshelf");
		p.set(3, UP + 1, 2, "decorated_pot[facing=west]");
		bed(3, UP, 4, "east", "green");
		shelf(-2, UP + 1, 7, "south", "candle[candles=3,lit=true]");
		p.set(3, UP, 3, "barrel[facing=west]");
		p.set(3, UP + 1, 3, "candle[candles=2,lit=true]");
		rug(-1, 1, UP, 3, 5, "light_gray", "green");
		lamp(0, EAVES + 3, 4, 3);
	}

	/** A small window with a roof of its own, in the big one. */
	private void dormer() {
	}

	/** A place for two outside, with a rail at both ends, that looks away from this side. */
	private void bench(int u, int v, String back) {
		boolean along = back.equals("east") || back.equals("west");
		for (int i = -1; i <= 2; i++) {
			int a = along ? u : u + i, b = along ? v + i : v;
			if (!s.solid(p.wx(a, b), p.y - 1, p.wz(a, b))) continue;
			for (int k = 0; k < 2; k++) p.clear(a, k, b);
			if (i == 0 || i == 1) p.set(a, 0, b, "spruce_stairs[facing=" + back + "]");
			else p.set(a, 0, b, "spruce_trapdoor[facing=" + (along ? i < 0 ? "south" : "north" : i < 0 ? "west" : "east") + ",open=true,half=bottom]");
		}
	}

	/** A board on a wall with something on it. */
	private void shelf(int u, int h, int v, String away, String... things) {
		boolean along = away.equals("east") || away.equals("west");
		for (int i = 0; i < things.length; i++) {
			int a = along ? u : u + i, b = along ? v + i : v;
			p.set(a, h, b, "spruce_trapdoor[facing=" + away + ",open=false,half=top]");
			if (!things[i].isEmpty()) p.set(a, h + 1, b, things[i]);
		}
	}

	// The bakery

	/** Cakes in both windows, a counter, an oven, and a home for the baker upstairs. */
	void bakery(Mason.Plot plot) {
		shell(plot, true);
		hearth(5, "campfire[lit=true]");
		window(true, 0, -3, -2, 1, 2, false);
		window(true, 0, 2, 3, 1, 2, false);
		window(false, HALF, 3, 5, 1, 2, true);
		window(true, 0, -1, 1, UP + 1, UP + 2, true);
		window(false, HALF, 3, 5, UP + 1, UP + 2, true);
		window(false, -HALF, 2, 3, UP + 1, UP + 2, true);
		window(true, DEEP, -2, -1, UP + 1, UP + 2, true);
		awning();
		table(-6, 0, 0);
		chair(-7, 0, 0, "west");
		chair(-5, 0, 0, "east");
		bench(6, 3, "west");
		// In the windows.
		for (int u : new int[] {-3, -2, 2, 3}) p.set(u, 0, 1, "spruce_slab[type=top]");
		p.set(-3, 1, 1, "cake");
		p.set(-2, 1, 1, "cake");
		p.set(2, 1, 1, "cake");
		p.set(3, 1, 1, "potted_dandelion");
		// The counter goes from the wall on the right to where the baker walks around it.
		for (int u = -1; u <= 3; u++) p.set(u, 0, 4, u == -1 ? WOOD + "_planks" : WOOD + "_stairs[facing=north,half=top]");
		p.set(-1, 1, 4, "candle[candles=2,lit=true]");
		p.set(1, 1, 4, "cake");
		p.set(3, 1, 4, "decorated_pot[facing=south]");
		// The oven, with bricks around its mouth, wood for it, and dough on the table next to it.
		for (int v : new int[] {4, 6}) for (int h = 0; h < 2; h++) p.set(-3, h, v, h == 0 ? "bricks" : "brick_slab[type=bottom]");
		p.set(-3, 2, 4, "potted_fern");
		for (int v = 4; v <= 6; v++) p.set(-3, 3, v, "brick_stairs[facing=west,half=top]");
		p.set(3, 0, 5, "smoker[facing=west,lit=true]");
		p.set(3, 0, 6, "furnace[facing=west,lit=true]");
		p.set(3, 1, 6, "barrel[facing=west]");
		p.set(-3, 0, 7, "hay_block[axis=y]");
		p.set(-3, 1, 7, "hay_block[axis=y]");
		p.set(-2, 0, 7, "hay_block[axis=x]");
		p.set(1, 0, 7, "barrel[facing=south]");
		p.set(2, 0, 7, "barrel[facing=up]");
		p.set(2, 1, 7, "barrel[facing=south]");
		p.set(3, 0, 2, WOOD + "_fence");
		p.set(3, 1, 2, WOOD + "_pressure_plate");
		chair(3, 0, 3, "north");
		p.set(-3, 0, 2, "potted_flowering_azalea_bush");
		shelf(-3, 2, 1, "east", "potted_dandelion", "decorated_pot[facing=east]", "candle[candles=1,lit=true]");
		p.set(3, UP + 1, 2, "spruce_trapdoor[facing=west,open=true,half=bottom]");
		rug(-1, 1, 0, 1, 2, "orange", "orange");
		lamp(-1, 3, 2, 0);
		lamp(1, 3, 5, 0);
		// Upstairs.
		bed(3, UP, 2, "east", "orange");
		p.set(3, UP, 1, "barrel[facing=west]");
		p.set(3, UP + 1, 1, "lantern");
		p.set(3, UP, 3, "bookshelf");
		p.set(3, UP + 1, 3, "potted_oxeye_daisy");
		p.set(-3, UP, 1, "chest[facing=east]");
		for (int v : new int[] {4, 5, 6}) p.set(-3, UP, v, WOOD + "_stairs[facing=west,half=top]");
		p.set(-3, UP, 7, "barrel[facing=east]");
		p.set(-3, UP + 1, 7, "potted_azalea_bush");
		p.set(-3, UP + 1, 4, "decorated_pot[facing=east]");
		p.set(-3, UP + 1, 6, "candle[candles=3,lit=true]");
		table(-3, UP, 2);
		chair(-2, UP, 2, "east");
		rug(-1, 1, UP, 2, 5, "white", "orange");
		lamp(0, EAVES + 3, 4, 3);
	}

	/** Red and white over the windows, and a place to eat what came out of the oven. */
	private void awning() {
		for (int u = -HALF; u <= HALF; u++) {
			String color = Math.floorMod(u, 2) == 0 ? "smooth_quartz" : "mangrove";
			p.set(u, 3, -1, color + "_stairs[facing=north,half=bottom]");
			p.set(u, 2, -2, color + "_slab[type=top]");
		}
	}
}
