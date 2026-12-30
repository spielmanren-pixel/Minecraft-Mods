package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** An old town on a stream: a market around a fountain, a church, and crooked streets between timbered houses. */
final class TownMap extends Craft {
	private static final String[] PAVING = {"stone_bricks", "cobblestone", "andesite", "stone_bricks", "polished_andesite", "mossy_cobblestone", "cobblestone", "stone"};
	private static final Look[] LOOKS = {
		new Look("dark_oak", new String[] {"cobblestone", "stone_bricks", "mossy_cobblestone", "andesite"}, new String[] {"mushroom_stem", "mushroom_stem", "calcite"}, "spruce", "dark_oak", "dark_oak"),
		new Look("spruce", new String[] {"stone_bricks", "cobblestone", "stone_bricks", "cracked_stone_bricks"}, new String[] {"smooth_sandstone", "smooth_sandstone", "sandstone"}, "deepslate_tile", "spruce", "spruce"),
		new Look("dark_oak", new String[] {"bricks", "bricks", "granite"}, new String[] {"white_terracotta", "white_terracotta", "mushroom_stem"}, "mud_brick", "dark_oak", "dark_oak"),
		new Look("oak", new String[] {"cobblestone", "andesite", "tuff_bricks"}, new String[] {"packed_mud", "packed_mud", "mud_bricks"}, "dark_oak", "spruce", "spruce"),
		new Look("spruce", new String[] {"tuff_bricks", "polished_tuff", "stone_bricks"}, new String[] {"calcite", "calcite", "diorite"}, "waxed_weathered_cut_copper", "spruce", "spruce"),
		new Look("mangrove", new String[] {"stone_bricks", "cobblestone", "mossy_stone_bricks"}, new String[] {"mushroom_stem", "calcite", "mushroom_stem"}, "brick", "dark_oak", "dark_oak")};

	TownMap(Sketch s) {
		super(s);
	}

	void draw() {
		double square = r < 30 ? 6.2 : 8.5;
		land((x, z, d) -> ridge(x, z, d, 8), (x, y, z, steep) -> steep > 1.6 ? mix(x, y, z, "stone", "andesite", "mossy_cobblestone") : s.noise(x, z, 9, 3) > 0.62 ? "moss_block" : "grass_block",
			(x, y, z) -> y < -12 ? fade((-y - 12) / 9.0, "stone", "deepslate") : mix(x, y, z, "stone", "stone", "andesite", "tuff"));
		// The stream comes out of the hills in the east and leaves in the south-west.
		double[][] water = streamline(r * 0.42, 1.6);
		river(water, r < 30 ? 1.6 : 2.2, -1, "water", new String[] {"gravel", "sand", "clay", "gravel"}, new String[] {"cobblestone", "mossy_cobblestone", "stone_bricks", "andesite"});
		// A street from every start to the square, and one that goes all the way around.
		List<double[][]> streets = new ArrayList<>();
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.045;
			streets.add(new double[][] {{p[0] * 1.08, p[1] * 1.08}, {p[0] * 0.75 - Math.sin(a) * bend, p[1] * 0.75 + Math.cos(a) * bend}, {p[0] * 0.5 + Math.sin(a) * bend, p[1] * 0.5 - Math.cos(a) * bend}, {p[0] * 0.2, p[1] * 0.2}});
		}
		if (r >= 34) {
			double[][] ring = new double[17][];
			for (int i = 0; i <= 16; i++) ring[i] = new double[] {Math.cos(Math.TAU * i / 16) * (square + 12 + (i % 16 % 3)), Math.sin(Math.TAU * i / 16) * (square + 12 + (i % 16 % 3))};
			streets.add(ring);
		}
		for (double[][] street : streets) crossing(street, 1.7, new String[] {"stone_bricks", "stone_bricks", "polished_andesite"}, "stone_brick_wall");
		for (double[][] street : streets) trail(street, 2.1, PAVING);
		square(square);
		church(square);
		houses(square);
		details(square);
		bloom(0.34, 0.6, 0, r + 12, "poppy", "cornflower", "oxeye_daisy", "dandelion", "azure_bluet", "pink_tulip", "allium", "red_tulip");
		country();
		s.glow(9, 4, 9);
	}

	private void square(double size) {
		s.disc(size, (x, z, d) -> {
			if (s.floor(x, z) != 0) return;
			boolean spoke = d > 4.2 && beside(x, z, 8, 0) < 0.6;
			s.set(x, -1, z, d > size - 1 ? "polished_andesite" : spoke || Math.abs(d - 5) < 0.5 ? "stone_bricks" : mix(x, 0, z, "cobblestone", "andesite", "stone_bricks", "cobblestone", "gravel"));
		});
		// Three bowls above each other, the lowest one big enough to jump in.
		s.disc(3.5, (x, z, d) -> {
			if (d > 2.6) {
				s.set(x, 0, z, d > 3 && (x == 0 || z == 0) ? "chiseled_stone_bricks" : stairs("stone_brick", facing(-x, -z)));
			} else {
				s.set(x, 0, z, "water");
				s.set(x, -1, z, (x + z & 1) == 0 ? "prismarine_bricks" : "dark_prismarine");
			}
		});
		s.set(0, -1, 0, "sea_lantern");
		s.column(0, 0, 3, 0, "chiseled_stone_bricks");
		for (int[] side : SIDES) {
			s.set(side[0], 1, side[1], stairs("polished_andesite", facing(-side[0], -side[1])));
			s.set(side[0], 3, side[1], under("stone_brick", facing(-side[0], -side[1])));
			s.set(side[0], 4, side[1], "stone_brick_slab");
			s.set(side[0] * 2, 1, side[1] * 2, "water[level=8]");
		}
		for (int a : new int[] {-1, 1}) for (int b : new int[] {-1, 1}) s.set(a, 3, b, "stone_brick_slab[type=top]");
		s.set(0, 4, 0, "polished_andesite");
		s.set(0, 5, 0, "stone_brick_wall");
		s.set(0, 6, 0, "gold_block");
		s.take(0, 0, 4.6);
		String[] cloth = {"red", "blue", "lime", "orange", "purple", "yellow"};
		int stalls = r < 30 ? 3 : 6;
		for (int i = 0; i < stalls; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / stalls + 0.18, size - 0.2);
			boolean open = true;
			for (int k = 0; k < s.players; k++) open &= Math.abs(Math.IEEEremainder(Math.atan2(p[1], p[0]) - Math.TAU * k / s.players, Math.TAU)) * size > 3.8;
			if (open && s.floor(p[0], p[1]) == 0) stall(p[0], p[1], cloth[i]);
		}
	}

	/** A counter under a striped cloth that hangs down in front. */
	private void stall(int x, int z, String color) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		for (int a : new int[] {-2, 2}) {
			p.column(a, 0, 2, -1, "stripped_spruce_log");
			p.column(a, 0, 2, 1, "spruce_fence");
		}
		String[][] goods = {{"melon", "pumpkin", "hay_block"}, {"decorated_pot", "potted_blue_orchid", "potted_red_tulip"}, {"cake", "white_candle[candles=3,lit=true]", "potted_poppy"}, {"brown_wool", "white_wool", color + "_wool"}};
		String[] sold = s.pick(goods);
		for (int a = -1; a <= 1; a++) {
			p.set(a, 0, 1, a == 0 ? "barrel[facing=south]" : under("spruce", "south"));
			if (chance(0.8)) p.set(a, 1, 1, s.pick(sold));
		}
		p.set(-2, 0, 0, "barrel[facing=up]");
		p.set(1, 0, -1, "barrel[facing=up]");
		for (int a = -2; a <= 2; a++) {
			String c = (Math.floorMod(a, 2) == 0 ? color : "white") + "_wool";
			p.set(a, 4, -1, c);
			p.set(a, 4, 0, c);
			p.set(a, 3, 1, c);
			p.set(a, 3, -2, c);
			p.set(a, 2, 2, (Math.floorMod(a, 2) == 0 ? color : "white") + "_wall_banner[facing=south]");
			p.set(a, 3, 2, c);
		}
		p.set(0, 3, 0, "lantern[hanging=true]");
		s.take(x, z, 2.8);
	}

	/** The church stands a little higher than everything else, and its tower is what you see from every street. */
	private void church(double square) {
		boolean small = r < 30;
		int w = small ? 3 : 4, front = small ? 3 : 5, back = small ? -4 : -6, wall = 7;
		// Wherever there's the most room between the streets and the stream.
		int[] at = null;
		double best = -1;
		for (int i = 0; i < 48; i++) for (double way = square + 7; way < square + 13 && way < r - 5; way += 1.5) {
			int[] c = s.polar(-Math.PI / 2 + Math.TAU * i / 48, way);
			Place p = new Place(c[0], 0, c[1], lookIn(c[0], c[1]));
			double room = 99;
			for (int a = -w - 2; a <= w + 2; a += w + 2) for (int b = back - 1; b <= front + 4; b += 3) room = Math.min(room, Math.min(s.toLane(p.atX(a, b), p.atZ(a, b)) + 1.2, Math.min(s.toStart(p.atX(a, b), p.atZ(a, b)) - 4, r + 1 - Math.hypot(p.atX(a, b), p.atZ(a, b)))));
			if (room - i * 0.01 > best) {
				best = room - i * 0.01;
				at = c;
			}
		}
		if (at == null || best < 0) return;
		int z = at[1];
		Place p = new Place(at[0], 0, z, lookIn(at[0], z));
		p.open(-w - 3, 0, back - 2, w + 3, 27, front + 1);
		Block stone = (x, y, c) -> mix(x, y, c + 50, "stone_bricks", "stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "andesite");
		p.box(-w - 1, -1, back - 1, w + 1, -1, front + 1, (x, y, c) -> (x + c & 1) == 0 ? "polished_andesite" : "stone_bricks");
		String[] glass = {"red", "yellow", "light_blue", "orange", "blue", "lime"};
		p.box(-w, 0, back, w, wall, front, (x, y, c) -> {
			boolean ex = Math.abs(x) == w, ez = c == back || c == front;
			if (!ex && !ez) return null;
			if (ex && ez) return "polished_andesite";
			if (y == 0) return "polished_andesite";
			if (ex && Math.floorMod(c - front, 3) == 1 && y > 1 && y < 6) return glass[Math.floorMod(c + y, 6)] + "_stained_glass";
			if (c == back && y > 1 && Math.hypot(x, y - 4.5) < 2.2) return glass[Math.floorMod(x * 2 + y, 6)] + "_stained_glass";
			return stone.at(x, y, c);
		});
		// Buttresses between the windows.
		for (int side : new int[] {-1, 1}) for (int c = back; c < front; c += 3) {
			p.column(side * (w + 1), 0, 4, c, "stone_bricks");
			p.set(side * (w + 1), 5, c, stairs("stone_brick", side > 0 ? "west" : "east"));
			p.set(side * (w + 2), 0, c, stairs("stone_brick", side > 0 ? "west" : "east"));
		}
		roof(p, -w, back, w, front, wall + 1, 1, "deepslate_tile", "cobbled_deepslate", stone);
		for (int c = back + 3; c < front; c += 2) for (int x : new int[] {-w + 1, -w + 2, w - 2, w - 1}) if (Math.abs(x) > 1) p.set(x, 0, c, "dark_oak_stairs[facing=south]");
		p.box(-1, 0, back + 1, 1, 0, back + 1, "chiseled_stone_bricks");
		p.set(0, 1, back + 1, "gold_block");
		for (int x : new int[] {-1, 1}) p.set(x, 1, back + 1, "white_candle[candles=4,lit=true]");
		for (int c = back + 2; c <= front; c++) p.set(0, 0, c, "red_carpet");
		for (int c = back + 2; c < front; c += 3) {
			p.set(0, wall + 1, c, "stripped_dark_oak_log[axis=x]");
			p.set(0, wall, c, "iron_chain[axis=y]");
			p.set(0, wall - 1, c, "lantern[hanging=true]");
		}
		// The tower, with a clock, a bell and a tall spire.
		int t = front + 2;
		p.box(-2, 0, t - 2, 2, 15, t + 2, (x, y, c) -> {
			boolean ex = Math.abs(x) == 2, ez = Math.abs(c - t) == 2;
			if (!ex && !ez) return y == 12 && !(x == -1 && c == t + 1) ? "spruce_planks" : null;
			if (ex && ez) return y > 11 ? "polished_andesite" : null;
			if (y == 8 || y == 12) return "polished_andesite";
			if (y > 12 && y < 15) return y == 13 && !(x == 0 || c == t) ? "stone_brick_wall" : null;
			if ((x == 0 || c == t) && y > 4 && y < 7) return "yellow_stained_glass_pane";
			return stone.at(x, y, c);
		});
		for (int a : new int[] {-2, 2}) for (int c : new int[] {t - 2, t + 2}) {
			p.column(a, 0, 11, c, "stone_bricks");
			int ox = a > 0 ? 3 : -3, oz = c > t ? t + 3 : t - 3;
			if (c > t) {
				p.column(ox, 0, 6, c, "stone_bricks");
				p.set(ox, 7, c, stairs("stone_brick", a > 0 ? "west" : "east"));
				p.column(a, 0, 6, oz, "stone_bricks");
				p.set(a, 7, oz, stairs("stone_brick", "north"));
			}
		}
		for (int a = -1; a <= 1; a++) for (int up = 9; up <= 11; up++) p.set(a, up, t + 2, a == 0 && up == 10 ? "gold_block" : "smooth_quartz");
		for (int a : new int[] {-1, 1}) {
			p.set(a, 14, t + 2, under("stone_brick", a > 0 ? "east" : "west"));
			p.set(a, 14, t - 2, under("stone_brick", a > 0 ? "east" : "west"));
			p.set(2, 14, t + a, under("stone_brick", a > 0 ? "south" : "north"));
			p.set(-2, 14, t + a, under("stone_brick", a > 0 ? "south" : "north"));
		}
		archway(p, -1, 1, 0, 2, t - 2, "stone_brick");
		archway(p, -1, 1, 0, 3, t + 2, "stone_brick");
		for (int y = 0; y < 13; y++) p.set(-1, y, t + 1, "ladder[facing=north]");
		for (int y = 0; y < 3; y++) p.set(-1, y, t + 1, "ladder[facing=east]");
		for (int y = 3; y < 13; y++) p.set(-1, y, t + 1, "ladder[facing=north]");
		p.set(0, 15, t, "stone_bricks");
		p.set(0, 14, t, "bell[attachment=ceiling]");
		for (int a = -3; a <= 3; a++) for (int c = -3; c <= 3; c++) if (Math.max(Math.abs(a), Math.abs(c)) == 3) p.set(a, 15, t + c, Math.abs(a) == 3 && Math.abs(c) == 3 ? "stone_brick_slab[type=top]" : under("stone_brick", Math.abs(a) == 3 ? a > 0 ? "west" : "east" : c > 0 ? "north" : "south"));
		for (int row = 0; row < 10; row++) {
			int half = Math.max(0, (int) Math.round(2.6 * (1 - row / 9.0)));
			for (int a = -half; a <= half; a++) for (int c = -half; c <= half; c++) {
				boolean ex = Math.abs(a) == half, ez = Math.abs(c) == half;
				p.set(a, 16 + row, t + c, half > 0 && (ex || ez) && row % 3 == 0 ? stairs("deepslate_tile", ex ? a > 0 ? "west" : "east" : c > 0 ? "north" : "south") : "deepslate_tiles");
			}
		}
		p.set(0, 25, t, "gold_block");
		p.set(0, 26, t, "lightning_rod[facing=up]");
		s.take(at[0], z, w + 4);
		s.take(p.atX(0, t), p.atZ(0, t), 5);
		s.lane(p.atX(0, t + 3), p.atZ(0, t + 3), 0, 0, 1.4);
	}

	/** Houses along the streets, each with its door towards the nearest one. */
	private void houses(double square) {
		List<int[]> spots = new ArrayList<>();
		for (int x = -r; x <= r; x += 2) for (int z = -r; z <= r; z += 2) if (s.inside(x, z, 5) && Math.hypot(x, z) > square + 4) spots.add(new int[] {x, z});
		java.util.Collections.shuffle(spots, s.random);
		int want = Math.max(4, r * r / 145), built = 0;
		for (int pass = 0; pass < 2; pass++) for (int[] at : spots) {
			if (built >= want) return;
			int w = pass == 0 ? 3 : 2, d = pass == 0 ? 3 + s.random.nextInt(2) : 3;
			double room = Math.max(w, d) + 1.9, lane = s.toLane(at[0], at[1]);
			if (lane > room + 2.5 || !s.free(at[0], at[1], room)) continue;
			// Towards the street.
			int best = 0;
			double near = Double.MAX_VALUE;
			for (int turn = 0; turn < 4; turn++) {
				int[] side = SIDES[(turn + 2) % 4];
				double far = s.toLane(at[0] + side[0] * 4, at[1] + side[1] * 4);
				if (far < near) {
					near = far;
					best = turn;
				}
			}
			Place p = new Place(at[0], 0, at[1], best);
			house(p, w, d, pass == 0 && chance(0.85), s.pick(LOOKS));
			// A few steps to the street.
			for (int out = d + 1; out < d + 6; out++) for (int a = 0; a <= 1; a++) {
				String under = p.get(a, -1, out);
				if ("grass_block".equals(under) || "moss_block".equals(under)) p.set(a, -1, out, s.pick("dirt_path", "gravel", "dirt_path", "coarse_dirt"));
			}
			s.lane(p.atX(0, d + 1), p.atZ(0, d + 1), p.atX(0, d + 5), p.atZ(0, d + 5), 1);
			for (int side : new int[] {-1, 1}) if (chance(0.7) && p.empty(side * w, 0, d + 1)) p.set(side * w, 0, d + 1, "flowering_azalea_leaves[persistent=true]");
			s.take(at[0], at[1], room);
			built++;
		}
	}

	private void details(double square) {
		// Lamps on both sides of the streets.
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players;
			for (double d = square + 2.5; d < r * 0.75; d += 7) for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * 4.2 * side), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * 4.2 * side);
				if (s.floor(x, z) != 0 || !s.empty(x, 0, z) || !s.empty(x, 4, z) || s.toStart(x, z) < 3) continue;
				int[] in = SIDES[java.util.List.of(NAMES).indexOf(facing(Math.sin(a) * side, -Math.cos(a) * side))];
				if (!s.empty(x + in[0], 4, z + in[1])) continue;
				armLamp(x, 0, z, in[0], in[1], "spruce", "cobblestone_wall", "lantern");
				s.take(x, z, 0.8);
			}
		}
		s.spread(46, 1.7, square + 1, r - 1, (x, y, z) -> {
			switch (s.random.nextInt(9)) {
				case 0, 1, 2 -> tree(x, y, z, s.pick("oak", "oak", "cherry"), between(6, 8), between(3, 4), 0.7, 4, 0);
				case 3 -> tree(x, y, z, "birch", between(7, 9), 2.4, 1.1, 3, 0);
				case 4 -> garden(x, z);
				case 5 -> goods(x, y, z, 6);
				case 6 -> cart(x, y, z);
				case 7 -> well(x, y, z);
				default -> {
					for (int i = 0; i < 3; i++) shrub(x + s.random.nextInt(4) - 2, y, z + s.random.nextInt(4) - 2, between(1, 1.6), "oak", "flowering_azalea", "azalea");
				}
			}
		});
	}

	private void garden(int x, int z) {
		String crop = s.pick("carrots[age=7]", "wheat[age=7]", "beetroots[age=3]", "potatoes[age=7]");
		for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
			if (s.floor(x + a, z + c) != 0 || !s.empty(x + a, 0, z + c)) continue;
			boolean edge = Math.max(Math.abs(a), Math.abs(c)) == 2;
			if (edge) {
				if (!(c == 2 && a == 0)) s.set(x + a, 0, z + c, Math.abs(a) == 2 && Math.abs(c) == 2 ? "stripped_spruce_log" : "spruce_fence");
				continue;
			}
			s.set(x + a, -1, z + c, a == 0 && c == 0 ? "water" : "farmland[moisture=7]");
			if (a != 0 || c != 0) s.set(x + a, 0, z + c, crop);
		}
	}

	private void cart(int x, int y, int z) {
		Place p = new Place(x, y, z, s.random.nextInt(4));
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) p.set(a, 1, c, "spruce_slab");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 2, 0, 0, "spruce_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
			p.set(side * 2, 1, 0, "spruce_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
			p.set(side, 2, -1, "spruce_trapdoor[facing=north,open=true]");
		}
		p.set(0, 0, 0, "stripped_spruce_log[axis=x]");
		p.set(0, 1, 2, "spruce_fence");
		p.set(0, 0, 3, "spruce_fence");
		p.set(0, 2, 0, "hay_block");
		p.set(1, 2, 0, s.pick("hay_block", "pumpkin", "barrel[facing=up]"));
		p.set(-1, 2, 0, s.pick("hay_block", "melon", "barrel[facing=up]"));
	}

	private void well(int x, int y, int z) {
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (a != 0 || c != 0) s.set(x + a, y, z + c, a != 0 && c != 0 ? "mossy_cobblestone" : stairs("cobblestone", facing(-a, -c)));
		s.set(x, y - 1, z, "water");
		s.set(x, y - 2, z, "water");
		for (int a : new int[] {-1, 1}) {
			s.column(x + a, y + 1, y + 2, z - 1, "spruce_fence");
			s.column(x + a, y + 1, y + 2, z + 1, "spruce_fence");
		}
		for (int c = -2; c <= 2; c++) for (int a = -2; a <= 2; a++) {
			if (Math.abs(a) == 2) s.set(x + a, y + 3, z + c, stairs("dark_oak", a > 0 ? "west" : "east"));
			else if (Math.abs(a) == 1) s.set(x + a, y + 4, z + c, stairs("dark_oak", a > 0 ? "west" : "east"));
			else s.set(x, y + 5, z + c, "dark_oak_slab");
		}
		s.set(x, y + 4, z, "stripped_spruce_log[axis=z]");
		s.set(x, y + 3, z, "iron_chain[axis=y]");
		s.set(x, y + 2, z, "lantern[hanging=true]");
	}

	/** Fields, stone walls, a few windmills and woods, for whoever looks up from the fight. */
	private void country() {
		int mills = 3;
		for (int i = 0; i < mills; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.27) / mills, r + 7);
			if (s.toLane(p[0], p[1]) > 4) windmill(p[0], s.floor(p[0], p[1]), p[1]);
		}
		s.ring(r + 3.5, r + 11, (x, z, d) -> {
			int y = s.floor(x, z);
			double field = s.noise(x, z, 8, 3);
			if (!"grass_block".equals(s.get(x, y - 1, z)) || field < 0.18 || high(x, z) > 7 || s.toLane(x, z) < 1) return;
			boolean border = s.noise(x + 1, z, 8, 3) < 0.18 || s.noise(x - 1, z, 8, 3) < 0.18 || s.noise(x, z + 1, 8, 3) < 0.18 || s.noise(x, z - 1, 8, 3) < 0.18;
			s.clear(x, y, z);
			s.clear(x, y + 1, z);
			if (border) s.set(x, y, z, s.pick("cobblestone_wall", "mossy_cobblestone_wall", "cobblestone_wall"));
			else if (chance(0.02)) s.set(x, y, z, "hay_block");
			else {
				s.set(x, y - 1, z, "farmland[moisture=7]");
				s.set(x, y, z, "wheat[age=7]");
			}
		});
		for (int i = 0; i < r * 3; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 10));
			int y = s.floor(p[0], p[1]);
			if (!s.free(p[0], p[1], 2) || !"grass_block".equals(s.get(p[0], y - 1, p[1]))) continue;
			tree(p[0], y, p[1], s.pick("oak", "oak", "birch", "dark_oak"), between(5, 8), between(2.6, 3.8), 0.75, 3, 0);
			s.take(p[0], p[1], 2.6);
		}
	}

	private void windmill(int x, int y, int z) {
		tube(x, z, 3.4, 1.4, y - 2, y + 2, (a, b, c) -> mix(a, b, c, "cobblestone", "stone_bricks", "mossy_cobblestone"));
		for (int up = 3; up < 11; up++) {
			double wide = 3.2 - up * 0.08;
			tube(x, z, wide, 1.4, y + up, y + up, (a, b, c) -> (a == x || c == z) && Math.floorMod(b - y, 4) == 1 ? "glass" : mix(a, b, c, "mushroom_stem", "calcite", "mushroom_stem"));
		}
		spire(x, y + 11, z, 3.2, 5, (a, b, c) -> "spruce_planks", null);
		double away = Math.hypot(x, z), nx = -x / away, nz = -z / away, tx = -nz, tz = nx;
		double hx = x + nx * 4, hz = z + nz * 4, hy = y + 10;
		s.line(x, hy, z, hx, hy, hz, 0.4, "stripped_spruce_log");
		for (int arm = 0; arm < 4; arm++) {
			double a = Math.PI / 4 + Math.PI / 2 * arm;
			for (int out = 1; out <= 7; out++) {
				double wx = tx * Math.cos(a) * out, wz = tz * Math.cos(a) * out;
				int px = (int) Math.round(hx + wx), pz = (int) Math.round(hz + wz), py = (int) Math.round(hy + Math.sin(a) * out);
				s.set(px, py, pz, "spruce_fence");
				if (out < 3) continue;
				double b = a + Math.PI / 2;
				s.add((int) Math.round(hx + wx + tx * Math.cos(b)), (int) Math.round(hy + Math.sin(a) * out + Math.sin(b)), (int) Math.round(hz + wz + tz * Math.cos(b)), "white_wool");
			}
		}
		s.set((int) Math.round(hx), (int) Math.round(hy), (int) Math.round(hz), "dark_oak_log");
		s.take(x, z, 6);
	}
}
