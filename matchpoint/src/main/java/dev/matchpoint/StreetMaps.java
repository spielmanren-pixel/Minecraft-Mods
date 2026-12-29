package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Places where people live: a town, a castle, a harbor and the roofs of a city. */
final class StreetMaps extends Drawn {
	StreetMaps(Sketch s) {
		super(s);
	}

	// Town

	private static final String[] FRAMES = {"dark_oak", "spruce", "oak", "mangrove"};
	private static final String[] WALLS = {"white_terracotta", "smooth_sandstone", "calcite", "bricks", "yellow_terracotta", "light_blue_terracotta", "white_terracotta"};
	private static final String[] ROOFS = {"brick", "deepslate_tile", "spruce", "dark_oak", "mangrove", "cobbled_deepslate"};

	/** Houses with two floors around a square, all of them open. Fight room to room, or shoot from the windows. */
	void town() {
		int streets = 4;
		double square = r < 30 ? 6.5 : 9;
		s.ground(r + 14, (x, z, d) -> d > r ? Math.max(0, (d - r) * 0.3 + s.rough(x, z, 12, 60) * 3) : 0, (x, y, z) -> {
			double d = Math.hypot(x, z);
			if (d > r + 1) return s.noise(x, z, 9, 3) > 0.2 ? "farmland[moisture=7]" : "grass_block";
			if (street(x, z, streets, square)) return d < square ? s.mostly("stone_bricks", 2, "polished_andesite", "andesite", "cobblestone") : s.mostly("cobblestone", 2, "andesite", "gravel", "stone", "mossy_cobblestone");
			return s.mostly("grass_block", 8, "coarse_dirt", "moss_block");
		}, (x, y, z) -> y > -3 ? "dirt" : "stone");
		fountain();
		church(square);
		// Rows of houses along the streets, each looking at its own.
		List<double[]> spots = new ArrayList<>();
		for (int ring = 0; ring < 4; ring++) {
			double way = square + 6 + ring * 13;
			if (way > r - 5) break;
			int count = (int) (Math.TAU * way / 12.5);
			for (int i = 0; i < count; i++) spots.add(new double[] {Math.TAU * (i + 0.5 * (ring & 1)) / count, way});
		}
		for (double[] spot : spots) {
			int[] p = s.polar(spot[0], spot[1]);
			int w = 3 + s.random.nextInt(2), deep = 3 + s.random.nextInt(2);
			if (!s.free(p[0], p[1], Math.max(w, deep) + 0.8) || !clearOfStreets(p[0], p[1], Math.max(w, deep), streets, square)) {
				w = 2;
				deep = 3;
				if (!s.free(p[0], p[1], 3.6) || !clearOfStreets(p[0], p[1], 3, streets, square)) continue;
			}
			house(new Place(p[0], 0, p[1], lookIn(p[0], p[1])), w, deep, s.random.nextInt(4) > 0);
			s.take(p[0], p[1], Math.max(w, deep) + 1.4);
		}
		// Stalls on the square, lamps along the streets, gardens in between.
		String[] cloth = {"red", "blue", "green", "orange", "purple"};
		int stalls = r < 30 ? 3 : 5;
		for (int i = 0; i < stalls; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.25) / stalls + 0.35, square - 2);
			if (s.free(p[0], p[1], 1.6)) stall(p[0], p[1], cloth[i]);
		}
		for (int i = 0; i < streets; i++) for (double d = square + 2; d < r - 2; d += 8) for (int side : new int[] {-1, 1}) {
			double a = Math.TAU * (i + 0.5) / streets;
			int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * 3.2 * side), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * 3.2 * side);
			if (!s.free(x, z, 0.5) || !s.empty(x, 0, z)) continue;
			streetLamp(x, 0, z, side > 0);
			s.take(x, z, 0.6);
		}
		s.spread(60, 1.8, square + 1, r - 1, (x, y, z) -> {
			if (street(x, z, streets, square)) return;
			switch (s.random.nextInt(6)) {
				case 0, 1 -> s.roundTree(x, y, z, s.pick("oak", "birch", "cherry"), 5 + s.random.nextInt(3), 2.7);
				case 2 -> garden(x, z);
				case 3 -> crates(x, y, z);
				case 4 -> cart(x, y, z);
				default -> well(x, y, z);
			}
		});
		meadow(0.22, square, r + 1, "short_grass", "poppy", "dandelion", "cornflower", "oxeye_daisy", "short_grass", "rose_bush", "peony");
		// Fields, hay and windmills behind the last houses.
		s.ring(r + 2, r + 14, (x, z, d) -> {
			int y = s.floor(x, z);
			if (String.valueOf(s.get(x, y - 1, z)).startsWith("farmland")) s.add(x, y, z, s.noise(x, z, 9, 3) > 0.5 ? "carrots[age=7]" : "wheat[age=7]");
			else if (s.random.nextInt(60) == 0) s.roundTree(x, y, z, "oak", 5, 2.8);
			else if (s.random.nextInt(50) == 0) s.set(x, y, z, "hay_block");
		});
		for (int i = 0; i < 3; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.2) / 3, r + 8);
			windmill(p[0], s.floor(p[0], p[1]), p[1]);
		}
		s.glow(9, 4, 8);
	}

	private boolean street(int x, int z, int streets, double square) {
		double d = Math.hypot(x, z);
		return d < square || beside(x, z, streets, Math.PI / streets) < 2.4 || Math.abs(d - (square + 12.5)) < 1.6;
	}

	private boolean clearOfStreets(int x, int z, int size, int streets, double square) {
		for (int a = -size; a <= size; a += size) for (int c = -size; c <= size; c += size) if (street(x + a, z + c, streets, square)) return false;
		return true;
	}

	private void fountain() {
		s.disc(3.6, (x, z, d) -> {
			s.set(x, 0, z, d > 2.7 ? "stone_brick_slab" : "water");
			if (d <= 2.7) s.set(x, -1, z, "prismarine_bricks");
			if (d > 2.7 && (x == 0 || z == 0)) s.set(x, 0, z, "chiseled_stone_bricks");
		});
		s.column(0, 0, 2, 0, "stone_bricks");
		s.disc(1.5, (x, z, d) -> {
			if (d > 0) s.set(x, 2, z, stairs("stone_brick", facing(-x, -z)).replace("]", ",half=top]"));
		});
		s.set(0, 3, 0, "chiseled_stone_bricks");
		s.set(0, 4, 0, "water");
		s.set(0, 3, 0, "sea_lantern");
		s.take(0, 0, 4.5);
	}

	/** Two floors with a proper frame, stairs or a ladder inside, windows with boxes of flowers, and a chimney. Its door is on its south side. */
	private void house(Place p, int w, int deep, boolean tall) {
		String frame = s.pick(FRAMES), wall = s.pick(WALLS), roof = s.pick(ROOFS), low = s.pick("cobblestone", "stone_bricks", wall, wall);
		int top = tall ? 7 : 4;
		p.open(-w - 1, 0, -deep - 1, w + 1, top + w + 3, deep + 1);
		p.box(-w, -1, -deep, w, -1, deep, frame + "_planks");
		p.box(-w, 0, -deep, w, top - 1, deep, (x, y, z) -> {
			boolean ex = Math.abs(x) == w, ez = Math.abs(z) == deep;
			if (!ex && !ez) return null;
			if (ex && ez) return "stripped_" + frame + "_log";
			if (y == 3) return "stripped_" + frame + "_log[axis=" + (ex ? "z" : "x") + "]";
			boolean window = y % 4 == 1 && (ez ? Math.abs(x) == w - 1 || w > 2 && x == 0 && z < 0 : Math.abs(z) == 1);
			if (window) return "glass_pane";
			return y < 3 ? low : wall;
		});
		// The door, a step, and a lamp above it.
		p.open(0, 0, deep, 0, 1, deep);
		p.set(0, 0, deep, frame + "_door[facing=north,half=lower,open=true]");
		p.set(0, 1, deep, frame + "_door[facing=north,half=upper,open=true]");
		if (p.empty(1, 2, deep + 1)) p.set(1, 2, deep + 1, "wall_torch[facing=south]");
		// A second way out through the back.
		p.set(0, 0, -deep, frame + "_door[facing=south,half=lower,open=true]");
		p.set(0, 1, -deep, frame + "_door[facing=south,half=upper,open=true]");
		if (tall) {
			p.box(-w + 1, 3, -deep + 1, w - 1, 3, deep - 1, frame + "_planks");
			for (int y = 0; y < 4; y++) {
				p.set(-w + 1, y, -deep + 1, "ladder[facing=south]");
			}
			furnish(p, -w + 1, -deep + 1, w - 1, deep - 1, 4);
			String bed = s.pick("red", "blue", "green", "white", "yellow");
			p.set(w - 1, 4, 0, bed + "_bed[facing=north,part=foot]");
			p.set(w - 1, 4, -1, bed + "_bed[facing=north,part=head]");
			// Flowers under the windows upstairs.
			for (int side : new int[] {-1, 1}) if (p.empty(side * (w - 1), 4, deep + 1)) {
				p.set(side * (w - 1), 4, deep + 1, frame + "_trapdoor[facing=south,half=top,open=false]");
				p.set(side * (w - 1), 5, deep + 1, s.pick("potted_poppy", "potted_red_tulip", "potted_allium", "potted_oxeye_daisy"));
			}
			p.set(0, 6, 0, "lantern[hanging=true]");
		}
		furnish(p, -w + 1, -deep + 1, w - 1, deep - 1, 0);
		if (w > 2) {
			p.set(1, 0, 0, frame + "_fence");
			p.set(1, 1, 0, frame + "_pressure_plate");
			p.set(1, 0, 1, frame + "_stairs[facing=south]");
			p.set(1, 0, -1, frame + "_stairs[facing=north]");
		}
		p.set(0, 2, 0, "lantern[hanging=true]");
		if (!tall) p.box(-w + 1, 3, 0, w - 1, 3, 0, "stripped_" + frame + "_log[axis=x]");
		gable(p, -w, -deep, w, deep, top, roof, wall);
		int cx = w - 1;
		p.column(cx, top, top + 4, -deep + 1, "bricks");
		p.set(cx, top + 5, -deep + 1, "campfire");
	}

	/** Higher than everything else, with a bell on top. */
	private void church(double square) {
		int z = -(int) (square + 7);
		if (s.toStart(0, z) < 9) return;
		Place p = new Place(0, 0, z, 0);
		int w = 4, front = 5, back = -5;
		p.open(-w - 1, 0, back - 1, w + 1, 27, front + 5);
		p.box(-w, -1, back, w, -1, front, (x, y, c) -> (x + c & 1) == 0 ? "polished_andesite" : "stone_bricks");
		p.box(-w, 0, back, w, 7, front, (x, y, c) -> {
			boolean ex = Math.abs(x) == w, ez = c == back || c == front;
			if (!ex && !ez) return null;
			if (ex && ez) return "polished_andesite";
			if (y > 1 && y < 6 && ex && Math.floorMod(c, 3) == 0) return s.pick("red", "yellow", "light_blue", "lime") + "_stained_glass";
			if (c == back && y > 1 && Math.abs(x) + Math.abs(y - 4) <= 2) return s.pick("purple", "yellow", "orange", "blue") + "_stained_glass";
			return s.mostly("stone_bricks", 4, "mossy_stone_bricks", "cracked_stone_bricks", "stone");
		});
		gable(p, -w, back, w, front, 8, "deepslate_tile", "stone_bricks");
		// Benches, an altar and light.
		for (int c = back + 4; c < front - 1; c += 2) for (int x : new int[] {-3, -2, 2, 3}) p.set(x, 0, c, "spruce_stairs[facing=south]");
		p.box(-1, 0, back + 1, 1, 0, back + 1, "chiseled_stone_bricks");
		p.set(0, 1, back + 1, "gold_block");
		for (int x : new int[] {-1, 1}) p.set(x, 1, back + 1, "white_candle[candles=3,lit=true]");
		p.box(0, 0, back + 2, 0, 0, front, "red_carpet");
		p.set(0, 7, 0, "lantern[hanging=true]");
		// The tower over the door. A ladder goes all the way up.
		p.box(-2, 0, front, 2, 15, front + 4, (x, y, c) -> {
			boolean ex = Math.abs(x) == 2, ez = c == front || c == front + 4;
			if (!ex && !ez) return y == 12 && !(x == -1 && c == front + 3) ? "spruce_planks" : null;
			if (ex && ez) return "polished_andesite";
			if (y >= 13 && y < 15) return y == 13 ? "stone_brick_wall" : null;
			if (y == 9 && (x == 0 || c == front + 2)) return "yellow_stained_glass";
			return s.mostly("stone_bricks", 4, "mossy_stone_bricks", "cracked_stone_bricks");
		});
		p.open(-1, 0, front, 1, 2, front);
		p.open(-1, 0, front + 4, 1, 2, front + 4);
		p.set(-1, 2, front + 4, under("stone_brick", "west"));
		p.set(1, 2, front + 4, under("stone_brick", "east"));
		for (int y = 0; y < 13; y++) p.set(-1, y, front + 3, "ladder[facing=east]");
		p.set(0, 15, front + 2, "stone_bricks");
		p.set(0, 14, front + 2, "bell[attachment=ceiling]");
		for (int row = 0; row < 8; row++) {
			int half = Math.max(0, 3 - (row + 1) / 2);
			p.box(-half, 16 + row, front + 2 - half, half, 16 + row, front + 2 + half, (x, y, c) -> "deepslate_tiles");
		}
		p.set(0, 24, front + 2, "gold_block");
		p.set(0, 25, front + 2, "lightning_rod");
		s.take(0, z, 8);
		s.take(0, z + front + 2, 4);
	}

	private void stall(int x, int z, String color) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		for (int[] c : new int[][] {{-2, -1}, {2, -1}, {-2, 1}, {2, 1}}) p.column(c[0], 0, 2, c[1], "spruce_fence");
		for (int a = -2; a <= 2; a++) {
			p.set(a, 0, 1, a % 2 == 0 ? "barrel[facing=up]" : "spruce_slab[type=top]");
			for (int c = -1; c <= 1; c++) p.set(a, 3, c, Math.floorMod(a, 2) == 0 ? color + "_wool" : "white_wool");
			p.set(a, 2, 2, Math.floorMod(a, 2) == 0 ? color + "_wool" : "white_wool");
		}
		p.set(-1, 1, 1, s.pick("melon", "pumpkin", "cake", "hay_block"));
		p.set(1, 1, 1, s.pick("flower_pot", "potted_poppy", "decorated_pot", "white_candle[candles=2,lit=true]"));
		p.set(0, 2, 0, "lantern[hanging=true]");
		s.take(x, z, 2.6);
	}

	private void streetLamp(int x, int y, int z, boolean left) {
		s.set(x, y, z, "stone_brick_wall");
		s.column(x, y + 1, y + 3, z, "spruce_fence");
		s.set(x, y + 4, z, "lantern");
	}

	private void garden(int x, int z) {
		for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
			if (s.floor(x + a, z + c) != 0 || !s.empty(x + a, 0, z + c)) continue;
			boolean edge = Math.max(Math.abs(a), Math.abs(c)) == 2;
			if (edge) {
				if (!(c == 2 && a == 0)) s.set(x + a, 0, z + c, "oak_fence");
			} else {
				s.set(x + a, -1, z + c, a == 0 && c == 0 ? "water" : "farmland[moisture=7]");
				if (a != 0 || c != 0) s.set(x + a, 0, z + c, c < 0 ? "carrots[age=7]" : c == 0 ? "wheat[age=7]" : "beetroots[age=3]");
			}
		}
	}

	private void cart(int x, int y, int z) {
		boolean alongX = s.random.nextBoolean();
		Place p = new Place(x, y, z, alongX ? 1 : 0);
		p.box(-1, 1, -1, 1, 1, 1, "spruce_slab");
		for (int side : new int[] {-2, 2}) p.set(side, 0, 0, "spruce_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
		p.set(0, 0, 0, "spruce_fence");
		p.set(0, 1, 2, "spruce_fence");
		p.set(0, 2, 0, "hay_block");
		p.set(1, 2, 0, "hay_block");
		p.set(0, 2, -1, "barrel[facing=up]");
	}

	private void well(int x, int y, int z) {
		s.box(x - 1, y, z - 1, x + 1, y, z + 1, (a, b, c) -> a == x && c == z ? null : "cobblestone_wall");
		s.set(x, y - 1, z, "water");
		s.set(x, y - 2, z, "water");
		s.column(x - 1, y + 1, y + 2, z, "oak_fence");
		s.column(x + 1, y + 1, y + 2, z, "oak_fence");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) s.set(x + a, y + 3, z + c, c == 0 ? "spruce_planks" : stairs("spruce", c < 0 ? "south" : "north"));
		s.set(x, y + 2, z, "iron_chain[axis=y]");
	}

	private void windmill(int x, int y, int z) {
		for (int up = 0; up < 10; up++) {
			int fy = y + up;
			double wide = 2.9 - up * 0.1;
			s.around(x, z, wide - 1.2, wide, (a, c, d) -> s.set(a, fy, c, fy < y + 3 ? "cobblestone" : "white_terracotta"));
		}
		for (int up = 0; up < 4; up++) {
			int fy = y + 10 + up;
			s.around(x, z, -1, Math.max(0.5, 3 - up), (a, c, d) -> s.set(a, fy, c, "spruce_planks"));
		}
		double away = Math.hypot(x, z);
		int bx = (int) Math.round(x - x / away * 3.4), bz = (int) Math.round(z - z / away * 3.4), by = y + 9;
		double tx = -z / away, tz = x / away;
		for (int arm = 0; arm < 4; arm++) for (int out = 1; out <= 6; out++) {
			double a = Math.PI / 4 + Math.PI / 2 * arm;
			int px = (int) Math.round(bx + tx * Math.cos(a) * out), pz = (int) Math.round(bz + tz * Math.cos(a) * out), py = by + (int) Math.round(Math.sin(a) * out);
			s.set(px, py, pz, "spruce_fence");
			if (out > 1) s.add(px, py + (arm < 2 ? -1 : 1), pz, "white_wool");
		}
		s.set(bx, by, bz, "spruce_log");
	}

	// Castle

	/** Everybody starts outside. Over the wall, through the gate or across the moat: take the castle, then keep it. */
	void castle() {
		int half = r < 30 ? 11 : r < 50 ? 17 : 24, high = 6;
		double moat = 3.2;
		s.ground(r + 2, (x, z, d) -> {
			double out = Math.max(Math.abs(x), Math.abs(z)) - half - moat - 2;
			return Math.max(0, (s.rough(x, z, 14, 1) + 0.4) * 3.4) * Sketch.smooth(out, 1, 6) * s.awayFromStarts(x, z, 3, 8);
		}, (x, y, z) -> {
			double out = Math.max(Math.abs(x), Math.abs(z));
			if (out < half) return s.noise(x, z, 6, 4) > 0.3 ? s.mostly("coarse_dirt", 2, "gravel", "dirt_path") : s.mostly("dirt_path", 1, "cobblestone", "gravel", "andesite");
			return Math.min(Math.abs(x), Math.abs(z)) < 2.2 ? s.mostly("dirt_path", 3, "gravel", "coarse_dirt") : s.mostly("grass_block", 9, "moss_block", "coarse_dirt");
		}, (x, y, z) -> y > -3 ? "dirt" : "stone");
		fill(r + 2, (x, z, d) -> {
			double out = Math.max(Math.abs(x), Math.abs(z)) + s.noise(x, z, 5, 6) * 0.5;
			return out > half + 1.6 && out < half + 1.6 + moat && s.toStart(x, z) > 2.5;
		}, 0, 2, "water", (x, y, z) -> s.mostly("mud", 2, "gravel", "stone"));
		Block stone = (x, y, z) -> s.mostly("stone_bricks", 7, "cracked_stone_bricks", "mossy_stone_bricks", "stone", "andesite");
		// The wall, with a walk on top and stairs up on the inside.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int x = -half; x <= half; x++) for (int deep = 0; deep < 3; deep++) {
				int z = half - deep;
				for (int y = -2; y < high; y++) p.set(x, y, z, y == high - 1 ? deep == 0 ? "polished_andesite" : "stone_bricks" : y < 1 ? s.mostly("cobblestone", 2, "mossy_cobblestone", "stone_bricks") : stone.at(x, y, z));
				if (deep == 0) {
					p.set(x, high, z, Math.floorMod(x, 2) == 0 ? "stone_bricks" : "stone_brick_slab");
					if (Math.floorMod(x, 2) == 0) p.set(x, high + 1, z, "stone_brick_slab");
					if (Math.floorMod(x, 6) == 3) p.set(x, 3, z, "iron_bars");
				}
			}
			p.floor(-half, half - 2, half, half, high);
			// Stairs against the inside.
			for (int step = 0; step < high; step++) for (int w = 0; w < 2; w++) {
				p.set(half - 5 - step, step, half - 3 - w, "stone_brick_stairs[facing=west]");
				for (int y = 0; y < step; y++) p.set(half - 5 - step, y, half - 3 - w, "stone_bricks");
			}
			for (int x = -half + 4; x <= half - 4; x += 5) if (Math.abs(x) > 3) p.set(x, 4, half + 1, s.pick("red", "blue") + "_wall_banner[facing=south]");
			if (side % 2 == 0) gate(p, half, high, stone);
			else siegeLadders(p, half, high);
		}
		// Round towers on the corners, higher than the wall.
		for (int cx : new int[] {-half, half}) for (int cz : new int[] {-half, half}) cornerTower(cx, cz, high, stone);
		keep(r < 30 ? 4 : 6, stone);
		courtyard(half, r < 30 ? 4 : 6);
		// The camp of whoever came to take it.
		s.spread(110, 2.6, half * 1.42 + 5, r - 2, (x, y, z) -> {
			if (Math.max(Math.abs(x), Math.abs(z)) < half + moat + 5) return;
			switch (s.random.nextInt(6)) {
				case 0 -> tent(x, y, z);
				case 1 -> catapult(x, y, z);
				case 2 -> palisade(x, z);
				case 3 -> {
					s.set(x, y, z, "campfire");
					s.set(x + 2, y, z, "oak_log[axis=z]");
					s.set(x - 2, y, z, "oak_log[axis=z]");
				}
				default -> s.roundTree(x, y, z, "oak", 5 + s.random.nextInt(3), 2.8);
			}
		});
		meadow(0.4, half + 4, r + 1, "short_grass", "short_grass", "short_grass", "dandelion", "poppy", "tall_grass", "fern", "oxeye_daisy");
		mountains((h, y, n) -> y == h - 1 ? n > 0.4 ? "stone" : "grass_block" : y > h - 3 ? "dirt" : s.mostly("stone", 3, "andesite"), 12, 11);
		s.ring(r + 3, r + 13, (x, z, d) -> {
			if (s.random.nextInt(24) != 0) return;
			for (int y = 20; y > 0; y--) if ("grass_block".equals(s.get(x, y, z))) {
				s.pine(x, y + 1, z, "spruce", 6 + s.random.nextInt(4), false);
				break;
			}
		});
		s.glow(9, 5, 8);
	}

	private void gate(Place p, int half, int high, Block stone) {
		for (int side : new int[] {-1, 1}) p.box(side > 0 ? 3 : -6, -2, half - 2, side > 0 ? 6 : -3, high + 3, half + 1, (x, y, z) -> {
			boolean inside = x != 3 * side && x != 6 * side && z != half - 2 && z != half + 1;
			return y == high + 3 ? (x + z & 1) == 0 ? "stone_bricks" : null : inside && y > -1 && y < high ? "stone_bricks" : stone.at(x, y, z);
		});
		p.open(-2, 0, half - 2, 2, 3, half + 1);
		p.box(-2, 4, half - 2, 2, high, half + 1, (x, y, z) -> y == 4 && Math.abs(x) == 2 ? "stone_brick_stairs[facing=" + (x > 0 ? "east" : "west") + ",half=top]" : stone.at(x, y, z));
		for (int x = -2; x <= 2; x++) {
			p.set(x, 4, half, "iron_bars");
			if (Math.abs(x) == 2) p.column(x, 2, 3, half, "iron_bars");
			p.set(x, high + 1, half + 1, "stone_brick_wall");
		}
		for (int side : new int[] {-1, 1}) {
			p.set(side * 4, 4, half + 2, "red_wall_banner[facing=south]");
			p.set(side * 3, 2, half + 2, "wall_torch[facing=south]");
		}
		// The bridge is down.
		for (int z = half + 1; z <= half + 7; z++) for (int x = -2; x <= 2; x++) {
			p.set(x, -1, z, "spruce_planks");
			for (int y = 0; y < 3; y++) p.clear(x, y, z);
		}
		p.floor(-2, half - 2, 2, half + 7, 0);
		for (int side : new int[] {-1, 1}) for (int i = 0; i < 5; i++) p.set(side * 2, i == 0 ? 0 : i, half + 6 - i, i == 0 ? "spruce_fence" : "iron_chain[axis=y]");
	}

	/** Ladders and a tower on wheels that the last army left behind. */
	private void siegeLadders(Place p, int half, int high) {
		for (int x : new int[] {-half / 2, half / 2}) {
			for (int y = -1; y < high; y++) {
				p.set(x, y, half + 1, "ladder[facing=south]");
				p.set(x, y, half + 2, y < 0 ? "water" : "light[level=1]");
			}
			p.clear(x, high, half);
			p.clear(x, high + 1, half);
			for (int z = half + 1; z <= half + 6; z++) p.set(x, z == half + 1 ? -2 : -1, z, z == half + 1 ? "stone" : "spruce_planks");
		}
		if (r < 30) return;
		int z = half + 4;
		p.box(-2, -3, z - 2, 2, -1, z + 2, "spruce_planks");
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) p.column(c[0], 0, high + 3, z + c[1], "stripped_spruce_log");
		p.box(-2, 1, z - 2, 2, high + 2, z + 2, (x, y, c) -> {
			boolean ex = Math.abs(x) == 2, ez = Math.abs(c - z) == 2;
			if (ex && ez) return null;
			if (y == high) return ex || ez || x != 1 ? "spruce_planks" : null;
			if (y == high + 1 || y == high + 2) return null;
			return ex ? s.random.nextInt(5) == 0 ? null : "spruce_planks" : ez && c < z ? "spruce_planks" : null;
		});
		for (int y = 0; y <= high; y++) {
			p.set(0, y, z, "stripped_spruce_log");
			p.set(1, y, z, "ladder[facing=east]");
		}
		for (int x = -1; x <= 1; x++) for (int out = half + 1; out < z - 1; out++) p.set(x, high, out, "spruce_slab[type=top]");
		for (int x = -1; x <= 1; x++) {
			p.clear(x, high, half);
			p.clear(x, high + 1, half);
		}
		for (int side : new int[] {-3, 3}) for (int c : new int[] {-1, 1}) p.set(side, 0, z + c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
		for (int x : new int[] {-1, 0, 1}) p.set(x, high + 1, z + 2, "spruce_fence");
	}

	private void cornerTower(int cx, int cz, int high, Block stone) {
		int top = high + 4;
		for (int y = -2; y <= top; y++) {
			int fy = y;
			s.around(cx, cz, -1, 4.2, (x, z, d) -> {
				boolean wall = d > 3.1;
				if (fy == top - 1 && d <= 4.2) s.set(x, fy, z, "stone_bricks");
				else if (wall) {
					boolean slit = fy % 4 == 2 && (x == cx || z == cz);
					// Open to the walk on the wall.
					boolean door = fy >= high && fy < high + 3 && (Math.abs(x - cx) <= 1 && (cz > 0 ? z < cz : z > cz) || Math.abs(z - cz) <= 1 && (cx > 0 ? x < cx : x > cx));
					if (fy == top) s.set(x, fy, z, (x + z & 1) == 0 ? "stone_bricks" : "stone_brick_slab");
					else if (door) s.clear(x, fy, z);
					else s.set(x, fy, z, slit ? "iron_bars" : stone.at(x, fy, z));
				} else if (fy == high - 1 || fy < 0) s.set(x, fy, z, "spruce_planks");
				else s.clear(x, fy, z);
				s.floor(x, z, top);
			});
		}
		// A ladder from the ground to the roof, around a pole.
		for (int y = 0; y < top; y++) {
			s.set(cx, y, cz, "stripped_spruce_log");
			s.set(cx + 1, y, cz, "ladder[facing=east]");
		}
		int door = cz > 0 ? -1 : 1;
		for (int y = 0; y < 2; y++) for (int out = 3; out <= 4; out++) for (int w = 0; w < 1; w++) {
			int x = cx - (int) Math.signum(cx) * 2, z = cz + door * out;
			s.clear(x, y, z);
		}
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) s.column(cx + c[0], top, top + 3, cz + c[1], "spruce_fence");
		for (int row = 0; row < 6; row++) {
			int fy = top + 4 + row;
			double wide = 4.6 - row * 0.85;
			s.around(cx, cz, wide - 1.7, Math.max(0.5, wide), (x, z, d) -> s.set(x, fy, z, "blue_terracotta"));
		}
		s.column(cx, top + 10, top + 12, cz, "spruce_fence");
		for (int i = 1; i < 4; i++) s.set(cx + i, top + 12 - (i > 2 ? 1 : 0), cz, "red_wool");
		s.set(cx - 1, high, cz + 1, "lantern");
		s.take(cx, cz, 5);
	}

	/** Three floors, a hall with a long table, a bedroom, and a roof with a view over everything. */
	private void keep(int half, Block stone) {
		int[] floors = {0, 5, 10};
		int top = 14;
		s.box(-half, -1, -half, half, top - 1, half, (x, y, z) -> {
			boolean ex = Math.abs(x) == half, ez = Math.abs(z) == half;
			if (y == -1) return (x + z & 1) == 0 ? "polished_andesite" : "stone_bricks";
			if (ex && ez) return "polished_andesite";
			if (ex || ez) {
				int up = y % 5, along = ex ? z : x;
				if (y > 0 && (up == 2 || up == 1) && Math.floorMod(along, 3) == 0 && Math.abs(along) < half - 1) return up == 1 ? "iron_bars" : "glass_pane";
				return y % 5 == 4 ? "polished_andesite" : stone.at(x, y, z);
			}
			return y == 4 || y == 9 || y == top - 1 ? "spruce_planks" : null;
		});
		s.disc(half * 1.5, (x, z, d) -> {
			if (Math.max(Math.abs(x), Math.abs(z)) <= half) s.floor(x, z, top);
		});
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			// Doors on all four sides, and battlements that stick out a bit.
			p.open(-1, 0, half, 1, 2, half);
			p.set(-1, 2, half, "stone_brick_stairs[facing=west,half=top]");
			p.set(1, 2, half, "stone_brick_stairs[facing=east,half=top]");
			for (int x = -half - 1; x <= half + 1; x++) {
				p.set(x, top - 1, half + 1, "stone_brick_stairs[facing=north,half=top]");
				p.set(x, top, half + 1, Math.floorMod(x, 2) == 0 ? "stone_bricks" : "stone_brick_slab");
				if (Math.floorMod(x, 2) == 0) p.set(x, top + 1, half + 1, "stone_brick_slab");
			}
			p.set(-3, 5, half + 1, "red_wall_banner[facing=south]");
			p.set(3, 5, half + 1, "red_wall_banner[facing=south]");
			p.set(-2, 2, half + 1, "wall_torch[facing=south]");
			p.set(2, 2, half + 1, "wall_torch[facing=south]");
		}
		// Stairs from floor to floor, turning around the walls.
		for (int level = 0; level < floors.length; level++) {
			int y = floors[level], rise = level == 2 ? 4 : 5;
			Place p = new Place(0, y, 0, level);
			for (int step = 0; step < rise; step++) {
				int x = -half + 2 + step;
				if (x > half - 1) break;
				for (int w = 0; w < 1; w++) {
					p.set(x, step, -half + 1 + w, "stone_brick_stairs[facing=east]");
					for (int up = step + 1; up < step + 4; up++) if (up >= rise - 1) p.clear(x, up, -half + 1 + w);
				}
			}
			p.set(0, rise - 2, 0, "lantern[hanging=true]");
		}
		// Downstairs the hall, then the armory, then the king's room.
		for (int z = -half + 3; z <= half - 3; z++) {
			s.set(0, 0, z, "dark_oak_fence");
			s.set(0, 1, z, "dark_oak_pressure_plate");
			if (Math.floorMod(z, 2) == 0) for (int side : new int[] {-1, 1}) s.set(side, 0, z, stairs("dark_oak", side > 0 ? "east" : "west"));
		}
		for (int[] c : new int[][] {{half - 1, half - 1}, {-half + 1, half - 1}}) {
			s.set(c[0], 5, c[1], "smithing_table");
			s.set(c[0], 6, c[1], "lantern");
			s.set(c[0], 0, c[1], "barrel[facing=up]");
			s.set(c[0], 1, c[1], "barrel[facing=up]");
			s.set(c[0], 10, c[1], "bookshelf");
			s.set(c[0], 11, c[1], "bookshelf");
		}
		s.set(1, 5, half - 1, "grindstone[face=floor,facing=north]");
		s.set(-1, 5, half - 1, "anvil[facing=east]");
		for (int x = 0; x <= 1; x++) {
			s.set(x, 10, half - 2, "red_bed[facing=south,part=foot]");
			s.set(x, 10, half - 1, "red_bed[facing=south,part=head]");
		}
		s.box(-1, 10, -1, 1, 10, 1, "red_carpet");
		// A flag that can be seen from everywhere.
		s.column(0, top, top + 8, 0, "stripped_dark_oak_log");
		for (int x = 1; x < 6; x++) for (int y = 0; y < 3; y++) s.set(x, top + 6 + y - (x > 3 ? 1 : 0), 0, y == 1 ? "yellow_wool" : "red_wool");
		s.set(0, top + 9, 0, "gold_block");
		for (int[] c : new int[][] {{-half, -half}, {half, -half}, {-half, half}, {half, half}}) {
			s.set(c[0], top, c[1], "stone_brick_wall");
			s.set(c[0], top + 1, c[1], "lantern");
		}
		s.take(0, 0, half + 2.5);
	}

	private void courtyard(int half, int keep) {
		int free = (half - 3 + keep) / 2 + 1;
		// A smithy, stables, a well and targets, one in each corner.
		Place p = new Place(-free, 0, -free, 0);
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) p.column(c[0], 0, 2, c[1], "spruce_log");
		p.box(-3, 3, -3, 3, 3, 3, "spruce_slab");
		p.set(-1, 0, -1, "blast_furnace[facing=south]");
		p.set(0, 0, -1, "anvil[facing=east]");
		p.set(1, 0, -1, "lava_cauldron");
		p.set(1, 0, 1, "grindstone[face=floor]");
		p = new Place(free, 0, -free, 0);
		for (int x = -2; x <= 2; x += 2) p.column(x, 0, 2, -1, "spruce_fence");
		p.box(-3, 3, -2, 3, 3, 1, (x, y, z) -> "hay_block");
		for (int x = -1; x <= 1; x += 2) p.set(x, 0, -1, "hay_block");
		p.set(0, 0, 1, "cauldron");
		well(-free, 0, free);
		for (int i = -1; i <= 1; i++) {
			s.set(free + i * 2, 0, free + 1, "oak_fence");
			s.set(free + i * 2, 1, free + 1, i == 0 ? "carved_pumpkin[facing=north]" : "target");
			if (i == 0) s.set(free, 1, free + 1, "hay_block");
		}
		s.set(free, 2, free + 1, "carved_pumpkin[facing=north]");
		for (int i = 0; i < 6; i++) {
			int x = s.random.nextInt(half * 2 - 8) - half + 4, z = s.random.nextInt(half * 2 - 8) - half + 4;
			if (Math.max(Math.abs(x), Math.abs(z)) > keep + 3 && Math.min(Math.abs(x), Math.abs(z)) > 3 && s.empty(x, 0, z) && s.empty(x + 1, 0, z) && s.empty(x, 0, z + 1)) crates(x, 0, z);
		}
	}

	private void tent(int x, int y, int z) {
		String color = s.pick("red", "blue", "white", "green");
		for (int row = 0; row < 4; row++) for (int c = -2; c <= 2; c++) for (int side : new int[] {-1, 1}) {
			int px = x + side * (3 - row);
			s.set(px, Math.max(y + row, s.floor(px, z + c)), z + c, Math.abs(c) == 2 ? "white_wool" : color + "_wool");
		}
		for (int c : new int[] {-2, 2}) s.column(x, y, y + 3, z + c, "oak_fence");
		s.set(x, y + 4, z + 2, color + "_wool");
		s.set(x + 1, y, z, "barrel[facing=up]");
		s.set(x, y + 2, z, "lantern[hanging=true]");
	}

	private void catapult(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z) + 2);
		for (int side : new int[] {-2, 2}) {
			for (int c = -2; c <= 2; c++) p.set(side, 0, c, "stripped_oak_log[axis=z]");
			p.set(side, 1, 0, "oak_log");
			p.set(side, 2, 0, "oak_log");
			p.set(side, 1, -1, "oak_stairs[facing=south]");
			p.set(side, 1, 1, "oak_stairs[facing=north]");
		}
		p.box(-1, 2, 0, 1, 2, 0, "stripped_oak_log[axis=x]");
		p.set(0, 3, 1, "oak_fence");
		p.set(0, 4, 2, "oak_fence");
		p.set(0, 5, 3, "cauldron");
		p.set(0, 1, -2, "cobblestone");
		p.set(1, 0, 2, "cobblestone");
		p.set(0, 0, 2, "cobblestone");
	}

	/** Sharpened logs in a row. */
	private void palisade(int x, int z) {
		double away = Math.hypot(x, z), tx = -z / away, tz = x / away;
		for (int i = -3; i <= 3; i++) {
			int px = (int) Math.round(x + tx * i), pz = (int) Math.round(z + tz * i), y = s.floor(px, pz), high = 1 + s.random.nextInt(2);
			s.column(px, y, y + high, pz, "spruce_log");
			s.set(px, y + high + 1, pz, "spruce_fence");
		}
	}

	// Harbor

	/** Piers, masts and deep water. Fight from ship to ship, or swim under them. */
	void harbor() {
		s.bottom = -7;
		int isle = r < 30 ? 5 : 8;
		s.ground(r + 14, (x, z, d) -> {
			double island = Sketch.smooth(isle + 5 + s.noise(x, z, 6, 1) * 1.6 - d, 0, 5) * 6.6;
			double coast = z < 0 ? Sketch.smooth(d, r + 1, r + 5) * (7 + s.rough(x, z, 11, 60) * 4) : Sketch.smooth(d, r + 6, r + 13) * 3;
			return Math.max(-5 + s.noise(x, z, 9, 2) * 0.8, Math.max(-6 + island, -6 + coast + (z < 0 ? Sketch.smooth(d, r + 4, r + 12) * 9 : 0)));
		}, (x, y, z) -> y < -1 ? s.mostly("sand", 5, "gravel", "clay") : Math.hypot(x, z) > r ? y > 1 ? "grass_block" : "sand" : s.noise(x, z, 4, 3) > 0.2 ? "grass_block" : "sand", (x, y, z) -> "sandstone");
		lighthouse();
		// Every pier has its own look: a place to start, planks to the island, stairs into the water.
		int n = s.players;
		for (int i = 0; i < n; i++) {
			int[] p = s.start(i);
			pier(p[0], p[1], 0, 0, isle + 3);
			dock(p[0], p[1], i);
		}
		// Ships lie between the piers.
		int ships = r < 30 ? 2 : Math.min(n < 3 ? 2 : r < 50 ? 4 : 6, 6);
		int half = r < 30 ? 7 : r < 50 ? 10 : 13;
		for (int i = 0; i < ships; i++) for (int attempt = 0; attempt < 30; attempt++) {
			double a = Math.TAU * (i + 0.5 + (s.random.nextDouble() - 0.5) * 0.3 * (attempt / 10.0)) / ships;
			int[] p = s.polar(a, r * (0.56 + s.random.nextDouble() * 0.08));
			boolean alongX = Math.abs(Math.sin(a)) > Math.abs(Math.cos(a));
			boolean room = true;
			for (int k = -half; k <= half; k += 2) for (int w = -4; w <= 4; w += 2) {
				int x = p[0] + (alongX ? k : w), z = p[1] + (alongX ? w : k);
				room &= s.empty(x, -1, z) && s.toStart(x, z) > 4 && Math.hypot(x, z) < r - 0.5 && s.floor(x, z) < -2;
			}
			if (!room) continue;
			galleon(new Place(p[0], 0, p[1], (alongX ? 1 : 0) + 2 * s.random.nextInt(2)), half, i % 2 == 0);
			s.take(p[0], p[1], half * 0.8);
			break;
		}
		// Things that float.
		int bits = r * r / 60;
		for (int i = 0; i < bits; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, isle + 5 + s.random.nextDouble() * (r - isle - 7));
			boolean room = s.floor(p[0], p[1]) < -2;
			for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) room &= s.empty(p[0] + a, -1, p[1] + c) && s.empty(p[0] + a, 0, p[1] + c);
			if (!room) continue;
			switch (s.random.nextInt(4)) {
				case 0 -> {
					s.box(p[0] - 1, -1, p[1] - 1, p[0] + 1, -1, p[1] + 1, "spruce_planks");
					s.set(p[0], 0, p[1], s.pick("barrel[facing=up]", "chest", "lantern"));
				}
				case 1 -> {
					s.set(p[0], -1, p[1], "red_concrete");
					s.set(p[0], 0, p[1], "white_concrete");
					s.set(p[0], 1, p[1], "lantern");
				}
				case 2 -> sloop(p[0], p[1]);
				default -> {
					for (int a = 0; a < 3; a++) s.set(p[0] + a, -1, p[1] + a % 2, "barrel");
				}
			}
		}
		s.spread(26, 1.2, isle + 3, r + 1, (x, y, z) -> {
			if (y > -3 || !s.empty(x, y, z)) return;
			if (s.random.nextInt(3) == 0) s.rock(x, y, z, 1.4, (a, b, c) -> s.mostly("mossy_cobblestone", 1, "stone", "andesite"));
			else for (int up = 0; up < 1 + s.random.nextInt(3); up++) s.set(x, y + up, z, "kelp_plant");
		});
		// The sea, and a town that climbs up the coast in the north.
		s.disc(r + 14, (x, z, d) -> {
			for (int y = Math.min(s.floor(x, z), -1); y < 0; y++) {
				String here = s.get(x, y, z);
				if (here == null) s.set(x, y, z, "water");
				else if (!Sketch.full(here)) {
					String name = Sketch.name(here);
					if (name.endsWith("_slab") || name.endsWith("_stairs") || name.endsWith("_fence") || name.endsWith("ladder") || name.endsWith("chain")) s.set(x, y, z, Sketch.with(here, "waterlogged", "true"));
				}
			}
			if (s.floor(x, z) < -3 && s.random.nextInt(9) == 0 && "water".equals(s.get(x, s.floor(x, z), z))) s.set(x, s.floor(x, z), z, "seagrass");
		});
		for (int i = 0; i < 9; i++) {
			int[] p = s.polar(-Math.PI * (i + 0.7) / 10, r + 9.5);
			int y = s.floor(p[0], p[1]);
			cottage(p[0], y, p[1]);
		}
		s.ring(r + 3, r + 14, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y > 1 && s.random.nextInt(30) == 0 && s.empty(x, y, z) && s.empty(x + 1, y, z) && s.empty(x, y, z + 1)) s.palm(x, y, z, 5 + s.random.nextInt(3));
		});
		for (int x = -r; x <= r; x += 8) for (int z = -r; z <= r; z += 8) if (s.inside(x, z, 3) && s.floor(x, z) < -3) s.set(x, s.floor(x, z) - 1, z, "sea_lantern");
		s.glow(11, 6, 9);
	}

	/** Planks on posts, from a dock to the island in the middle. */
	private void pier(double x0, double z0, double x1, double z1, double stop) {
		double far = Math.hypot(x1 - x0, z1 - z0);
		double dx = (x1 - x0) / far, dz = (z1 - z0) / far;
		for (double along = 0; along <= far - stop + 3; along += 0.4) for (double side = -1.4; side <= 1.4; side += 0.5) {
			int x = (int) Math.round(x0 + dx * along - dz * side), z = (int) Math.round(z0 + dz * along + dx * side);
			if (s.solid(x, -1, z)) continue;
			s.set(x, -1, z, s.mostly("spruce_planks", 4, "stripped_spruce_log[axis=" + (Math.abs(dx) > Math.abs(dz) ? "z" : "x") + "]", "oak_planks"));
			s.floor(x, z, 0);
			if (Math.abs(side) > 1.2 && Math.floorMod((int) along, 5) == 0) for (int y = -6; y < -1; y++) s.set(x, y, z, "spruce_log");
		}
		for (double along = 6; along <= far - stop; along += 7) {
			int side = Math.floorMod((int) along / 7, 2) == 0 ? 1 : -1;
			int x = (int) Math.round(x0 + dx * along - dz * 2.4 * side), z = (int) Math.round(z0 + dz * along + dx * 2.4 * side);
			for (int y = -6; y < 1; y++) s.set(x, y, z, "spruce_log");
			s.set(x, 1, z, "spruce_fence");
			s.set(x, 2, z, "lantern");
			// A ladder out of the water next to every other lamp.
			int lx = (int) Math.round(x0 + dx * (along + 2) - dz * 2.4 * side), lz = (int) Math.round(z0 + dz * (along + 2) + dx * 2.4 * side);
			String way = facing(-dz * side, dx * side);
			int bx = lx - (way.equals("east") ? 1 : way.equals("west") ? -1 : 0), bz = lz - (way.equals("south") ? 1 : way.equals("north") ? -1 : 0);
			if (!s.empty(lx, -1, lz) || !s.solid(bx, -1, bz)) continue;
			for (int y = -4; y < 0; y++) {
				if (y < -1) s.set(bx, y, bz, "spruce_log");
				s.set(lx, y, lz, "ladder[facing=" + way + "]");
			}
		}
	}

	private void dock(int x, int z, int kind) {
		s.box(x - 3, -1, z - 3, x + 3, -1, z + 3, (a, b, c) -> {
			s.floor(a, c, 0);
			return Math.max(Math.abs(a - x), Math.abs(c - z)) == 3 ? "stripped_spruce_log[axis=" + (Math.abs(a - x) == 3 ? "z" : "x") + "]" : "spruce_planks";
		});
		for (int[] c : new int[][] {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
			for (int y = -6; y < 1; y++) s.set(x + c[0], y, z + c[1], "spruce_log");
			s.set(x + c[0], 1, z + c[1], "spruce_slab");
		}
		// Whatever this dock is for stands on its outer side.
		double away = Math.hypot(x, z);
		int ox = (int) Math.round(x + x / away * 2), oz = (int) Math.round(z + z / away * 2);
		if (kind % 3 == 0) {
			// A crane.
			s.column(ox, 0, 6, oz, "spruce_log");
			double tx = -z / away, tz = x / away;
			for (int i = 0; i < 5; i++) s.set((int) Math.round(ox + tx * i), 6, (int) Math.round(oz + tz * i), "spruce_fence");
			int hx = (int) Math.round(ox + tx * 4), hz = (int) Math.round(oz + tz * 4);
			s.column(hx, 3, 5, hz, "iron_chain[axis=y]");
			s.set(hx, 2, hz, "barrel");
		} else if (kind % 3 == 1) {
			s.set(ox, 0, oz, "barrel[facing=up]");
			s.set(ox, 1, oz, "lantern");
			s.set(ox + 1, 0, oz, "chest");
			s.set(ox, 0, oz + 1, "dried_kelp_block");
		} else {
			s.set(ox, 0, oz, "composter");
			s.set(ox - 1, 0, oz, "barrel");
			s.column(ox, 1, 3, oz, "spruce_fence");
			s.set(ox, 4, oz, "lantern");
		}
		s.take(x, z, 4);
	}

	/** Red and white, with a light on top and a stair inside. */
	private void lighthouse() {
		int high = r < 30 ? 14 : 18, foot = s.floor(0, 0);
		for (int y = Math.min(foot - 1, -1); y < high; y++) {
			double wide = 4.1 - Math.max(0, y) * 0.06;
			int fy = y;
			s.disc(wide, (x, z, d) -> {
				boolean wall = d > wide - 1.15;
				if (fy < foot) s.set(x, fy, z, "stone_bricks");
				else if (wall) s.set(x, fy, z, fy < foot + 2 ? "stone_bricks" : fy % 5 == 3 && (x == 0 || z == 0) ? "glass" : fy / 4 % 2 == 0 ? "red_concrete" : "white_concrete");
				else s.clear(x, fy, z);
			});
		}
		// A stair that turns around the inside.
		int turns = (high - foot) * 2;
		for (int i = 0; i < turns; i++) {
			double a = i * 0.42;
			int y = foot + i / 2;
			for (double out = 0.8; out <= 2.6; out += 0.6) for (double w = 0; w < 0.4; w += 0.2) {
				int x = (int) Math.round(Math.cos(a + w) * out), z = (int) Math.round(Math.sin(a + w) * out);
				if (s.solid(x, y, z)) continue;
				s.set(x, y, z, "spruce_slab[type=" + (i % 2 == 0 ? "bottom" : "top") + "]");
			}
		}
		s.column(0, foot, high, 0, "stripped_spruce_log");
		s.heart = foot;
		// The gallery and the lamp room.
		s.disc(5.3, (x, z, d) -> {
			boolean stair = d < 2.7 && Math.floorMod((int) Math.floor((angle(x, z) - (turns - 1) * 0.42) / Math.TAU * 8), 8) >= 5;
			if (!stair) s.set(x, high, z, d > 4.4 ? "polished_andesite" : "spruce_planks");
			if (d > 4.4) s.set(x, high + 1, z, "iron_bars");
			s.floor(x, z, high + 1);
		});
		for (int i = 0; i < 8; i++) {
			int[] p = s.polar(Math.TAU * i / 8, 2.8);
			s.column(p[0], high + 1, high + 3, p[1], "white_concrete");
		}
		s.set(0, high + 1, 0, "polished_andesite");
		s.set(0, high + 2, 0, "sea_lantern");
		s.set(0, high + 3, 0, "sea_lantern");
		for (int row = 0; row < 4; row++) {
			int fy = high + 4 + row;
			double wide = 3.8 - row;
			s.disc(Math.max(0.5, wide), (x, z, d) -> s.set(x, fy, z, "red_concrete"));
		}
		s.set(0, high + 8, 0, "lightning_rod");
		for (int[] door : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int out = 3; out <= 5; out++) for (int y = foot; y < foot + 3; y++) s.clear(door[0] * out, y, door[1] * out);
		s.take(0, 0, 6);
		s.sprinkle(0.3, 5, 12, (x, y, z) -> {
			if (String.valueOf(s.get(x, y - 1, z)).equals("grass_block")) s.set(x, y, z, s.pick("short_grass", "short_grass", "poppy", "dandelion"));
		});
		for (int i = 0; i < 5; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.3) / 5, 8);
			if (s.floor(p[0], p[1]) >= 0 && s.free(p[0], p[1], 1)) s.palm(p[0], s.floor(p[0], p[1]), p[1], 5 + s.random.nextInt(3));
		}
	}

	/** Three decks and three masts, the front to the north. Holes in the hull let swimmers in. */
	private void galleon(Place p, int half, boolean pirates) {
		int wide = half / 3 + 1;
		String hull = pirates ? "dark_oak" : "spruce", trim = pirates ? "red_terracotta" : "yellow_terracotta";
		for (int z = -half; z <= half; z++) {
			double t = (double) z / half;
			double beam = wide * (t < 0 ? Math.sqrt(Math.max(0, 1 - Math.pow(-t, 2.4))) : 1 - 0.2 * t * t) + 0.35;
			int rise = t < -0.55 ? 1 : t > 0.42 ? 2 : 0;
			for (int x = -wide - 1; x <= wide + 1; x++) {
				double side = Math.abs(x);
				for (int y = -3; y <= 2 + rise; y++) {
					// Narrower the deeper it goes.
					double here = beam - (y < 0 ? -y * 0.55 : 0);
					if (side > here) continue;
					boolean wall = side > here - 1 || Math.abs(z) == half || y == -3;
					boolean deck = y == 1 + rise || y == -2 && side <= here - 1;
					if (wall) p.set(x, y, z, y == 2 + rise ? hull + "_planks" : y == 1 ? trim : s.mostly(hull + "_planks", 5, "stripped_" + hull + "_log[axis=z]"));
					else if (deck) p.set(x, y, z, "spruce_planks");
					else p.set(x, y, z, "");
				}
				if (side <= beam - 1 && Math.abs(z) < half) p.floor(x, z, x, z, 2 + rise);
				if (side <= beam && side > beam - 1 && Math.floorMod(z, 2) == 0) p.set(x, 3 + rise, z, hull + "_fence");
			}
		}
		// Take the air inside out again, now that it has kept the water away.
		for (int z = -half; z <= half; z++) for (int x = -wide - 1; x <= wide + 1; x++) for (int y = -3; y < 6; y++) if ("".equals(p.get(x, y, z))) {
			if (y < 0) p.set(x, y, z, "light[level=9]");
			else p.clear(x, y, z);
		}
		// A hatch with a ladder, steps to the back and the front.
		int back = (int) Math.ceil(0.42 * half), bow = -(int) Math.ceil(0.55 * half);
		p.clear(0, 1, 2);
		p.clear(1, 1, 2);
		p.clear(0, 1, 1);
		p.clear(1, 1, 1);
		for (int y = -1; y < 2; y++) {
			p.set(0, y, 3, hull + "_planks");
			p.set(0, y, 2, "ladder[facing=north]");
		}
		for (int x = -1; x <= 1; x++) {
			p.set(x, 2, back - 1, "spruce_stairs[facing=south]");
			p.set(x, 3, back, "spruce_stairs[facing=south]");
			p.clear(x, 4, back);
			p.set(x, 2, bow, "spruce_stairs[facing=north]");
		}
		// Cannons on both sides, and the captain's wheel.
		for (int side : new int[] {-1, 1}) for (int z = -half / 3; z <= half / 4; z += 3) if (z != 0) {
			p.set(side * (wide - 1), 2, z, "polished_blackstone");
			p.set(side * wide, 3, z, "polished_blackstone_button[face=wall,facing=" + (side > 0 ? "east" : "west") + "]");
			p.set(side * (wide - 1), 3, z, "stone_button[face=floor]");
		}
		p.set(0, 4, half - 2, hull + "_fence");
		p.set(0, 5, half - 2, hull + "_trapdoor[facing=north,open=true]");
		p.set(-wide + 2, 4, half - 1, "chest[facing=north]");
		p.set(0, 5, half, "lantern");
		p.set(wide - 1, -1, -2, "barrel[facing=up]");
		p.set(wide - 2, -1, -2, "barrel[facing=up]");
		p.set(-wide + 2, -1, -3, "chest[facing=east]");
		p.set(-wide + 2, -1, 0, pirates ? "tnt" : "hay_block");
		// Masts with a lookout you can climb to.
		int[] masts = half < 9 ? new int[] {-1} : new int[] {-half / 2, half / 5 + 1};
		for (int mast : masts) {
			int top = 9 + half / 2 + (mast == masts[masts.length - 1] ? 2 : 0), foot = mast < bow ? 3 : 2;
			p.column(0, foot, top, mast, "stripped_spruce_log");
			for (int y = foot; y < top - 1; y++) p.set(0, y, mast + 1, "ladder[facing=south]");
			for (int sail = 0; sail < 2; sail++) {
				int low = 5 + sail * ((top - 5) / 2), upper = low + (top - 5) / 2 - 1, reach = wide + 1 - sail;
				for (int x = -reach; x <= reach; x++) if (x != 0) p.set(x, upper, mast, "spruce_fence");
				for (int y = low; y < upper; y++) for (int x = -reach + 1; x <= reach - 1; x++) {
					boolean mark = pirates && sail == 0 && half >= 9 && Math.abs(x) + Math.abs(y - (low + upper) / 2) <= 1;
					if (s.random.nextInt(14) > 0) p.set(x, y, mast - 1, mark ? "white_wool" : pirates ? "black_wool" : Math.floorMod(x, 2) == 0 ? "red_wool" : "white_wool");
				}
			}
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				if (x == 0 && z == 0 || x == 0 && z == 1) continue;
				p.set(x, top - 1, mast + z, "spruce_slab[type=top]");
				if (z != 1 || x != 0) p.set(x, top, mast + z, "spruce_fence");
			}
			p.set(0, top + 1, mast, "spruce_fence");
			for (int z = 1; z < 4; z++) p.set(0, top + 1, mast + z, pirates ? "black_wool" : "blue_wool");
		}
		// The bowsprit, a ladder up the side, and a way in under water.
		for (int i = 0; i < 4; i++) p.set(0, 3 + i / 2, -half - 1 - i, "stripped_spruce_log[axis=z]");
		p.set(0, 2, -half - 1, "gold_block");
		for (int side : new int[] {-1, 1}) {
			int x = side * (wide + 1);
			for (int y = -2; y < 3; y++) {
				if (y < 0) p.set(side * wide, y, 0, hull + "_planks");
				p.set(x, y, 0, "ladder[facing=" + (side > 0 ? "east" : "west") + "]");
			}
			p.clear(side * wide, 3, 0);
			p.clear(side * wide, 2, 0);
			p.set(side * wide, 2, 0, hull + "_slab");
		}
	}

	private void sloop(int x, int z) {
		for (int i = -2; i <= 2; i++) for (int w = -1; w <= 1; w++) if (Math.abs(i) < 2 || w == 0) {
			s.set(x + w, -1, z + i, "oak_planks");
			if (w != 0 || Math.abs(i) == 2) s.set(x + w, 0, z + i, "oak_slab");
		}
		s.column(x, 0, 5, z, "oak_fence");
		for (int y = 2; y < 6; y++) for (int i = 1; i <= 5 - y + 1; i++) if (i < 3) s.set(x, y, z + i, "white_wool");
	}

	private void cottage(int x, int y, int z) {
		String color = s.pick("white", "yellow", "light_blue", "pink", "orange", "white");
		Place p = new Place(x, y, z, lookIn(x, z));
		p.box(-2, -4, -2, 2, 3, 2, (a, b, c) -> b < 0 ? "stone_bricks" : Math.abs(a) < 2 && Math.abs(c) < 2 ? null : Math.abs(a) == 1 && b == 1 && c == 2 ? "yellow_stained_glass" : color + "_terracotta");
		p.set(0, 0, 2, "spruce_planks");
		p.set(0, 1, 2, "spruce_planks");
		gable(p, -2, -2, 2, 2, 4, s.pick("brick", "mangrove", "deepslate_tile"), color + "_terracotta");
	}

	// Rooftops

	/** One city block in the sky: houses of different heights, gaps to jump, and a street far below that nobody survives. */
	void rooftops() {
		s.bottom = -22;
		List<int[]> houses = new ArrayList<>();
		split(-r, -r, r, r, houses);
		String[] neon = {"magenta", "cyan", "lime", "orange", "pink", "light_blue", "yellow"};
		// The street: dark, wet, with lamps and lines.
		s.disc(r + 14, (x, z, d) -> {
			s.set(x, -22, z, s.random.nextInt(60) == 0 ? "sea_lantern" : Math.floorMod(x + z, 9) == 0 ? "gray_concrete" : "black_concrete");
			s.floor(x, z, -21);
		});
		int[][] tops = new int[houses.size()][];
		for (int i = 0; i < houses.size(); i++) {
			int[] h = houses.get(i);
			boolean start = false;
			for (int k = 0; k < s.players; k++) {
				int[] p = s.start(k);
				start |= p[0] >= h[0] - 1 && p[0] <= h[2] + 1 && p[1] >= h[1] - 1 && p[1] <= h[3] + 1;
			}
			int mx = (h[0] + h[2]) / 2, mz = (h[1] + h[3]) / 2;
			boolean middle = h[0] <= 0 && h[2] >= 0 && h[1] <= 0 && h[3] >= 0;
			int roof = start ? 0 : middle ? 4 : (int) Math.round(1.4 + s.noise(mx, mz, 14, 5) * 5);
			tops[i] = new int[] {h[0], h[1], h[2], h[3], roof, start ? 1 : 0, middle ? 1 : 0};
			tower(tops[i], neon[i % neon.length]);
		}
		for (int[] t : tops) roof(t, s.pick(neon));
		// Planks over the gaps, so there is always a way that needs no jump.
		for (int i = 0; i < tops.length; i++) for (int k = i + 1; k < tops.length; k++) plank(tops[i], tops[k]);
		// The rest of the city around it.
		int far = 26;
		for (int i = 0; i < far; i++) {
			double a = Math.TAU * i / far;
			int[] p = s.polar(a, r + 8.4);
			int high = 4 + s.random.nextInt(22), half = Math.max(2, (int) (Math.TAU * (r + 8) / far / 2) - 1);
			String wall = s.pick("gray_concrete", "cyan_terracotta", "light_gray_concrete", "black_concrete", "blue_terracotta"), light = s.pick("yellow_stained_glass", "white_stained_glass", "orange_stained_glass");
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) < half) {
					s.add(p[0] + x, high - 1, p[1] + z, "gray_concrete");
					continue;
				}
				for (int y = -21; y < high; y++) {
					boolean window = Math.floorMod(y, 3) != 0 && Math.floorMod(x + z, 2) == 0;
					// So far down nobody sees that it isn't glass, and glass takes a lot longer to draw.
					s.add(p[0] + x, y, p[1] + z, window ? s.random.nextInt(3) == 0 ? "sea_lantern" : y < -8 ? light.replace("_stained_glass", "_concrete") : light : wall);
				}
			}
			if (high > 15) {
				s.column(p[0], high, Math.min(high + 5, 29), p[1], "iron_bars");
				s.set(p[0], Math.min(high + 6, 30), p[1], "redstone_block");
			}
		}
		s.glow(9, 5, 11);
	}

	/** Cuts a rectangle into houses with streets between them, never through a place where someone starts. */
	private void split(int x0, int z0, int x1, int z1, List<int[]> houses) {
		int w = x1 - x0 + 1, h = z1 - z0 + 1, gap = 3, least = 6, most = r < 30 ? 11 : 14;
		if (w > most || h > most) {
			boolean acrossX = w > h || w == h && s.random.nextBoolean();
			int from = (acrossX ? x0 : z0) + least, to = (acrossX ? x1 : z1) - least - gap + 1, best = 0;
			double score = -1;
			for (int cut = from; cut <= to; cut++) {
				double clear = 5;
				for (int i = 0; i <= s.players; i++) {
					int[] p = i == s.players ? new int[] {0, 0} : s.start(i);
					if ((acrossX ? p[1] < z0 - 3 || p[1] > z1 + 3 : p[0] < x0 - 3 || p[0] > x1 + 3)) continue;
					clear = Math.min(clear, Math.abs((acrossX ? p[0] : p[1]) - (cut + 1)));
				}
				if (clear < 4) continue;
				double value = clear + s.random.nextDouble() * 3 - Math.abs(cut + 1 - (from + to) / 2.0) / (to - from + 1.0) * 2;
				if (value > score) {
					score = value;
					best = cut;
				}
			}
			if (score >= 0) {
				if (acrossX) {
					split(x0, z0, best - 1, z1, houses);
					split(best + gap, z0, x1, z1, houses);
				} else {
					split(x0, z0, x1, best - 1, houses);
					split(x0, best + gap, x1, z1, houses);
				}
				return;
			}
		}
		// Too far out to matter.
		double near = Math.hypot(Math.max(0, Math.max(x0, -x1)), Math.max(0, Math.max(z0, -z1)));
		if (near < r - 2) houses.add(new int[] {x0, z0, x1, z1});
	}

	private boolean edgeOf(int[] t, int x, int z) {
		return x == t[0] || x == t[2] || z == t[1] || z == t[3];
	}

	private void tower(int[] t, String neon) {
		String wall = s.pick("bricks", "gray_concrete", "light_gray_concrete", "cyan_terracotta", "white_terracotta", "deepslate_bricks", "brown_terracotta"), trim = s.pick("smooth_stone", "polished_andesite", "polished_deepslate");
		int roof = t[4];
		for (int x = t[0]; x <= t[2]; x++) for (int z = t[1]; z <= t[3]; z++) {
			if (Math.hypot(x, z) > r + 1.5) continue;
			boolean edge = edgeOf(t, x, z) || Math.hypot(x, z) > r + 0.5;
			if (edge) for (int y = -21; y < roof; y++) {
				boolean corner = (x == t[0] || x == t[2]) && (z == t[1] || z == t[3]);
				int up = Math.floorMod(roof - 1 - y, 4), along = x == t[0] || x == t[2] ? z : x;
				String block = up == 0 ? trim : corner ? wall : (up == 1 || up == 2) && Math.floorMod(along, 3) != 0 ? Math.floorMod(along / 3 * 7 + y / 4 * 5 + t[0], 4) == 0 ? "ochre_froglight" : y < -8 ? "light_blue_concrete" : "light_blue_stained_glass" : wall;
				s.set(x, y, z, block);
			} else {
				s.set(x, roof - 1, z, s.noise(x, z, 5, 9) > 0.4 ? "smooth_stone" : s.mostly("light_gray_concrete", 5, "andesite", "smooth_stone"));
				s.set(x, roof - 2, z, "stone");
			}
			s.floor(x, z, roof);
		}
		// A neon sign down one side.
		int nx = (t[0] + t[2]) / 2;
		if (t[3] - t[1] > 6 && Math.hypot(nx, t[3] + 1) < r - 1) for (int y = roof - 9; y < roof - 2; y++) if (s.empty(nx, y, t[3] + 1)) s.set(nx, y, t[3] + 1, Math.floorMod(y, 2) == 0 ? neon + "_stained_glass" : neon + "_concrete");
		s.light(nx, roof - 4, t[3] + 2, 12);
	}

	private void roof(int[] t, String neon) {
		int x0 = t[0], z0 = t[1], x1 = t[2], z1 = t[3], y = t[4];
		boolean start = t[5] == 1, middle = t[6] == 1;
		// A low edge with gaps in it.
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			if (!edgeOf(t, x, z) || Math.hypot(x, z) > r + 1.5 || s.toStart(x, z) < 3) continue;
			if (Math.floorMod((x + z) / 3, 3) == 0) s.set(x, y, z, "smooth_stone_slab");
		}
		int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, w = x1 - x0, h = z1 - z0;
		if (middle) {
			// A pad for a helicopter, with the letter in neon.
			s.around(0, 0, -1, 4.3, (x, z, d) -> {
				boolean letter = Math.abs(x) == 1 && Math.abs(z) <= 2 || z == 0 && x == 0;
				s.set(x, y - 1, z, d > 3.4 ? "yellow_concrete" : letter ? "white_concrete" : "gray_concrete");
			});
			for (int[] c : new int[][] {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) if (s.floor(c[0], c[1]) == y) s.set(c[0], y, c[1], "sea_lantern");
			s.take(0, 0, 4.5);
			return;
		}
		if (Math.hypot(mx, mz) > r - 1) return;
		int kind = start ? 5 + s.random.nextInt(2) : s.random.nextInt(8);
		boolean room = w > 7 && h > 7;
		switch (kind) {
			case 0 -> {
				// A water tower on legs, with a ladder.
				if (!room) return;
				for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) s.column(mx + c[0], y, y + 3, mz + c[1], "spruce_fence");
				for (int up = 4; up < 8; up++) {
					int fy = y + up;
					s.around(mx, mz, up == 4 || up == 7 ? -1 : 1.8, 2.9, (a, c, d) -> s.set(a, fy, c, fy == y + 5 ? "stripped_spruce_wood" : "spruce_planks"));
				}
				s.around(mx, mz, -1, 2.2, (a, c, d) -> s.set(a, y + 8, c, "spruce_slab"));
				for (int up = 0; up < 8; up++) s.set(mx + 3, y + up, mz, "ladder[facing=east]");
				for (int up = 0; up < 4; up++) s.set(mx + 2, y + up, mz, "spruce_planks");
			}
			case 1 -> {
				// A greenhouse.
				if (!room) return;
				s.box(mx - 3, y, mz - 2, mx + 3, y + 3, mz + 2, (a, b, c) -> {
					boolean side = Math.abs(a - mx) == 3 || Math.abs(c - mz) == 2;
					if (b == y + 3) return Math.abs(c - mz) < 2 ? "glass" : "iron_bars";
					if (!side) return b == y && c != mz ? s.pick("azalea", "flowering_azalea", "fern", "oak_leaves[persistent=true]", "composter") : null;
					if (c == mz && b < y + 2) return null;
					return Math.abs(a - mx) == 3 && Math.abs(c - mz) == 2 ? "white_concrete" : "glass_pane";
				});
				s.box(mx - 2, y - 1, mz - 1, mx + 2, y - 1, mz + 1, "moss_block");
				s.set(mx, y + 2, mz, "lantern[hanging=true]");
			}
			case 2 -> billboard(mx, y, mz, neon);
			case 3 -> {
				// A pool party that ended suddenly.
				s.box(mx - 2, y - 1, mz - 2, mx + 2, y - 1, mz + 2, (a, b, c) -> "water");
				s.box(mx - 2, y - 2, mz - 2, mx + 2, y - 2, mz + 2, (a, b, c) -> (a + c & 1) == 0 ? "sea_lantern" : "light_blue_concrete");
				for (int a = -3; a <= 3; a++) for (int c = -3; c <= 3; c++) if (Math.max(Math.abs(a), Math.abs(c)) == 3 && s.solid(mx + a, y - 1, mz + c)) s.set(mx + a, y - 1, mz + c, "smooth_quartz");
				s.set(mx + 3, y, mz + 2, "quartz_stairs[facing=east]");
				s.set(mx + 3, y, mz - 2, "quartz_stairs[facing=east]");
				parasol(mx - 3, y, mz - 3, neon);
			}
			case 4 -> {
				// A trampoline: straight up, and onto the next roof.
				s.box(mx - 1, y - 1, mz - 1, mx + 1, y - 1, mz + 1, "slime_block");
				for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) if (Math.max(Math.abs(a), Math.abs(c)) == 2 && s.solid(mx + a, y - 1, mz + c)) s.set(mx + a, y - 1, mz + c, neon + "_concrete");
				vents(x0 + 2, y, z0 + 2);
			}
			case 5 -> {
				vents(x0 + 2, y, z0 + 2);
				stairwell(x1 - 3, y, z1 - 3);
			}
			case 6 -> {
				stairwell(x0 + 3, y, z1 - 3);
				if (s.toStart(x1 - 2, z0 + 2) > 3) parasol(x1 - 2, y, z0 + 2, neon);
			}
			default -> {
				vents(mx, y, mz);
				vents(x1 - 3, y, z0 + 2);
				if (s.toStart(x0 + 2, z1 - 2) > 3) crates(x0 + 2, y, z1 - 3);
			}
		}
	}

	private void vents(int x, int y, int z) {
		if (s.toStart(x, z) < 3 || s.floor(x + 1, z + 1) != y) return;
		s.box(x, y, z, x + 1, y, z + 1, "iron_block");
		s.set(x, y + 1, z, "iron_trapdoor[half=bottom]");
		s.set(x + 1, y + 1, z + 1, "iron_trapdoor[half=bottom]");
		s.set(x + 1, y + 1, z, "campfire");
		s.set(x, y + 1, z + 1, "smooth_stone_slab");
	}

	/** The top of the stairs. The door is stuck, but the roof is a good place to stand. */
	private void stairwell(int x, int y, int z) {
		if (s.toStart(x, z) < 4 || s.floor(x + 1, z + 1) != y || s.floor(x - 1, z - 1) != y) return;
		s.box(x - 1, y, z - 1, x + 1, y + 2, z + 1, (a, b, c) -> "bricks");
		s.box(x - 1, y + 3, z - 1, x + 1, y + 3, z + 1, "smooth_stone_slab");
		s.set(x, y, z + 1, "iron_door[facing=south,half=lower]");
		s.set(x, y + 1, z + 1, "iron_door[facing=south,half=upper]");
		s.set(x, y + 2, z + 2, "wall_torch[facing=south]");
		for (int up = 0; up < 3; up++) s.set(x - 2, y + up, z, "ladder[facing=west]");
	}

	private void parasol(int x, int y, int z, String color) {
		s.column(x, y, y + 2, z, "birch_fence");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (s.empty(x + a, y + 3, z + c)) s.set(x + a, y + 3, z + c, (a + c & 1) == 0 ? color + "_carpet" : "white_carpet");
		s.set(x, y + 3, z, color + "_wool");
	}

	/** Lights up the whole street, and good cover too. */
	private void billboard(int x, int y, int z, String color) {
		boolean alongX = Math.abs(z) > Math.abs(x);
		for (int i = -3; i <= 3; i++) {
			int px = x + (alongX ? i : 0), pz = z + (alongX ? 0 : i);
			if (s.floor(px, pz) != y) continue;
			if (Math.abs(i) == 2) s.column(px, y, y + 1, pz, "iron_bars");
			for (int up = 2; up < 6; up++) {
				boolean frame = Math.abs(i) == 3 || up == 2 || up == 5;
				s.set(px, y + up, pz, frame ? "black_concrete" : (i + up & 1) == 0 ? color + "_concrete" : "sea_lantern");
			}
		}
	}

	/** One way over the gap between two houses that are next to each other. */
	private void plank(int[] a, int[] b) {
		for (int turn = 0; turn < 2; turn++) {
			boolean x = turn == 0;
			int[] low = x ? a[2] < b[0] ? a : b : a[3] < b[1] ? a : b, high = low == a ? b : a;
			int gap = x ? high[0] - low[2] : high[1] - low[3];
			if (gap < 2 || gap > 6) continue;
			int from = Math.max(x ? a[1] : a[0], x ? b[1] : b[0]) + 1, to = Math.min(x ? a[3] : a[2], x ? b[3] : b[2]) - 1;
			if (to - from < 2 || Math.abs(a[4] - b[4]) > gap + 1) continue;
			int at = from + 1 + s.random.nextInt(to - from - 1);
			int cx = x ? (low[2] + high[0]) / 2 : at, cz = x ? at : (low[3] + high[1]) / 2;
			if (Math.hypot(cx, cz) > r - 1) continue;
			for (int w = 0; w < 2; w++) for (int out = 0; out <= gap; out++) {
				int px = x ? low[2] + out : at + w, pz = x ? at + w : low[3] + out;
				double height = low[4] + (high[4] - low[4]) * (double) out / gap;
				int halves = (int) Math.round(height * 2), y = Math.floorDiv(halves, 2);
				s.clear(px, y, pz);
				if (s.solid(px, y - 1, pz) && Math.floorMod(halves, 2) == 0) continue;
				if (Math.floorMod(halves, 2) == 0) s.set(px, y - 1, pz, "spruce_slab[type=top]");
				else s.set(px, y, pz, "spruce_slab[type=bottom]");
			}
		}
	}
}
