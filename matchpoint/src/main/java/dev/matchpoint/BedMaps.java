package dev.matchpoint;

import dev.matchpoint.BedPlan.Base;

/** The islands for Bed Wars, in seven looks. Every team gets the same one, in its own color. */
final class BedMaps extends Drawn {
	/** The colors of the teams, in the order of their names, as the game calls them on wool and beds. */
	static final String[] COLORS = {"red", "blue", "lime", "yellow", "light_blue", "pink", "orange", "white", "gray", "purple"};

	/** What everything is made of. */
	private record Look(String top, String[] mixed, String soil, String[] rock, String path, String wall, String post, String roof, String trim, String lamp, String[] plants) {
	}

	private final BedPlan plan;
	private final Look look;

	private BedMaps(Sketch s, BedPlan plan) {
		super(s);
		this.plan = plan;
		look = look(plan.theme);
	}

	static void draw(Sketch s, BedPlan plan) {
		BedMaps m = new BedMaps(s, plan);
		for (int team = 0; team < plan.teams; team++) m.base(plan.bases.get(team), COLORS[team]);
		for (int i = 0; i < plan.diamonds.size(); i++) m.diamond(plan.diamonds.get(i)[0], plan.diamonds.get(i)[1], i);
		m.middle();
		if (plan.bridges) m.bridges();
		m.plants();
		m.around();
		s.bottom = -26;
		s.fence(s.bottom);
		s.base();
	}

	private static Look look(BedPlan.Theme theme) {
		return switch (theme) {
			case OASIS -> new Look("smooth_sandstone", new String[] {"sandstone[axis=y]", "sand"}, "sandstone", new String[] {"sandstone", "cut_sandstone", "terracotta"}, "cut_sandstone", "sandstone", "cut_sandstone", "smooth_red_sandstone", "chiseled_sandstone", "lantern", new String[] {"dead_bush", "short_dry_grass", "tall_dry_grass", "short_dry_grass"});
			case FROST -> new Look("snow_block", new String[] {"snow_block", "packed_ice"}, "packed_ice", new String[] {"packed_ice", "blue_ice", "stone", "snow_block"}, "spruce_planks", "stripped_spruce_wood", "spruce_log", "dark_oak", "spruce_planks", "soul_lantern", new String[] {"snow[layers=1]", "snow[layers=2]", "snow[layers=1]"});
			case RUINS -> new Look("grass_block", new String[] {"moss_block", "mossy_cobblestone", "coarse_dirt"}, "rooted_dirt", new String[] {"stone", "mossy_cobblestone", "andesite", "tuff"}, "mossy_stone_bricks", "mossy_stone_bricks", "jungle_log", "jungle", "chiseled_stone_bricks", "lantern", new String[] {"short_grass", "fern", "short_grass", "large_fern", "blue_orchid", "tall_grass"});
			case EMBER -> new Look("polished_blackstone_bricks", new String[] {"cracked_polished_blackstone_bricks", "blackstone", "gilded_blackstone"}, "blackstone", new String[] {"blackstone", "basalt", "magma_block", "blackstone"}, "red_nether_bricks", "nether_bricks", "polished_basalt", "red_nether_brick", "chiseled_polished_blackstone", "soul_lantern", new String[] {});
			case ENDLESS -> new Look("end_stone_bricks", new String[] {"end_stone", "end_stone"}, "end_stone", new String[] {"end_stone", "end_stone", "obsidian", "end_stone"}, "purpur_block", "purpur_block", "purpur_pillar", "purpur", "purpur_pillar", "end_rod", new String[] {});
			case CANDY -> new Look("pink_concrete", new String[] {"pink_wool", "magenta_wool"}, "brown_terracotta", new String[] {"brown_concrete", "brown_terracotta", "brown_wool"}, "white_concrete", "white_concrete", "quartz_pillar", "smooth_quartz", "yellow_concrete", "lantern", new String[] {"pink_tulip", "allium", "white_tulip", "orange_tulip"});
			default -> new Look("grass_block", new String[] {"grass_block", "moss_block"}, "dirt", new String[] {"stone", "andesite", "tuff"}, "cherry_planks", "stripped_cherry_wood", "cherry_log", "crimson", "chiseled_quartz_block", "lantern", new String[] {"pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]", "short_grass", "pink_petals[flower_amount=2]", "pink_tulip"});
		};
	}

	/** Solid ground at a spot: a top, some soil and rock that ends in points. */
	private void ground(int x, int z, double inside, double deep) {
		int down = (int) Math.round(1.4 + Math.pow(Sketch.clamp(inside, 0, 1), 0.7) * deep + s.noise(x, z, 2.4, 6) * 1.4);
		for (int i = 1; i <= down + 1; i++) s.add(x, -i, z, i == 1 ? s.noise(x, z, 3, 21) > 0.35 ? s.pick(look.mixed) : look.top : i <= 3 ? look.soil : s.pick(look.rock));
		s.floor(x, z, 0);
		if (inside < 0.15 || s.random.nextInt(14) > 0) return;
		switch (plan.theme) {
			case FROST -> s.column(x, -down - 2 - s.random.nextInt(3), -down - 2, z, "ice");
			case EMBER -> s.column(x, -down - 2 - s.random.nextInt(4), -down - 2, z, s.random.nextInt(3) == 0 ? "magma_block" : "basalt");
			case ENDLESS -> s.set(x, -down - 2, z, "end_rod[facing=down]");
			case CANDY -> s.column(x, -down - 2 - s.random.nextInt(3), -down - 2, z, s.pick("white_concrete", "pink_concrete", "yellow_concrete"));
			case OASIS -> s.column(x, -down - 2 - s.random.nextInt(2), -down - 2, z, "sandstone_wall");
			default -> s.set(x, -down - 2, z, "hanging_roots");
		}
	}

	// A team's island

	private void base(Base b, String color) {
		Place p = new Place(b.x(), 0, b.z(), b.turn());
		for (int px = -11; px <= 11; px++) for (int pz = -BedPlan.BACK - 1; pz <= BedPlan.FRONT; pz++) {
			int x = p.atX(px, pz), z = p.atZ(px, pz);
			double wide = BedPlan.wide(pz) + s.noise(x, z, 3.2, 5) * 0.9;
			if (Math.abs(px) > wide) continue;
			ground(x, z, 1 - Math.abs(px) / (wide + 0.5) * 0.85 - Math.max(0, pz - 6) * 0.09 - Math.max(0, -pz - 9) * 0.12, 8);
		}
		// The way from the forge past the bed to the front.
		for (int pz = -7; pz <= BedPlan.FRONT; pz++) for (int px = -1; px <= 1; px++) if (pz < 2 || pz > 7) p.set(px, -1, pz, pz % 4 == 0 && px == 0 ? color + "_concrete" : look.path);
		for (int px = -5; px <= 5; px++) if (Math.abs(px) > 1) p.set(px, -1, -4, look.path);
		// The team's color all around the bed.
		for (int px = -3; px <= 3; px++) for (int pz = 1; pz <= 8; pz++) {
			boolean edge = Math.abs(px) == 3 || pz == 1 || pz == 8, corner = Math.abs(px) == 3 && (pz == 1 || pz == 8);
			p.set(px, -1, pz, corner ? look.trim : edge ? color + "_concrete" : color + "_terracotta");
		}
		p.set(0, 0, BedPlan.FOOT[1], color + "_bed[facing=south,part=foot]");
		p.set(0, 0, BedPlan.HEAD[1], color + "_bed[facing=south,part=head]");
		forge(p, color);
		stall(p, -1, color);
		stall(p, 1, color);
		p.set(BedPlan.CHEST[0], 0, BedPlan.CHEST[1], "chest[facing=south]");
		p.set(BedPlan.ENDER[0], 0, BedPlan.ENDER[1], "ender_chest[facing=south]");
		// Two posts at the front, with a lamp and the team's flag.
		for (int side : new int[] {-3, 3}) {
			p.column(side, 0, 2, 9, look.post);
			p.set(side, 3, 9, look.trim);
			p.set(side, 4, 9, plan.theme == BedPlan.Theme.ENDLESS ? "end_rod[facing=up]" : look.lamp);
			p.set(side, 2, 10, color + "_wall_banner[facing=south]");
			p.set(side, 2, 8, color + "_wall_banner[facing=north]");
		}
		// Something that grows, or stands there, on both sides behind the bed.
		for (int side : new int[] {-1, 1}) dressed(p.atX(side * 7, 1), p.atZ(side * 7, 1), color, side);
		for (int px = -9; px <= 9; px += 6) p.add(px, 6, -2, "light[level=12]");
		p.add(0, 5, 6, "light[level=13]");
	}

	/** A small hall with an open front, where the iron and gold come from. */
	private void forge(Place p, String color) {
		for (int px = -4; px <= 4; px++) for (int pz = -12; pz <= -7; pz++) {
			boolean side = Math.abs(px) == 4, back = pz == -12, front = pz == -7;
			p.set(px, -1, pz, look.path);
			s.floor(p.atX(px, pz), p.atZ(px, pz), 0);
			if ((side && (back || front))) p.column(px, 0, 4, pz, look.post);
			else if (back) p.column(px, 0, 4, pz, look.wall);
			else if (side) {
				p.column(px, 0, 4, pz, look.wall);
				if (pz == -10 || pz == -9) p.set(px, 2, pz, color + "_stained_glass");
			}
		}
		for (int px : new int[] {-2, 0, 2}) p.set(px, 2, -12, color + "_stained_glass");
		// Over the opening: a beam, a flag on both sides.
		for (int px = -3; px <= 3; px++) p.set(px, 4, -7, Math.abs(px) == 3 ? look.trim : look.wall);
		p.set(-4, 3, -6, color + "_wall_banner[facing=south]");
		p.set(4, 3, -6, color + "_wall_banner[facing=south]");
		roof(p, color);
		// The forge itself, flat enough to run over.
		for (int px = -1; px <= 1; px++) for (int pz = -10; pz <= -8; pz++) p.set(px, -1, pz, px == 0 && pz == -9 ? "gold_block" : (px + pz & 1) == 0 ? "iron_block" : "smooth_stone");
		p.set(-3, 0, -11, "blast_furnace[facing=south]");
		p.set(-2, 0, -11, "anvil[facing=east]");
		p.set(3, 0, -11, "blast_furnace[facing=south]");
		p.set(2, 0, -11, "smithing_table");
		p.set(-3, 3, -9, look.lamp.equals("end_rod") ? "end_rod[facing=down]" : look.lamp + "[hanging=true]");
		p.set(3, 3, -9, look.lamp.equals("end_rod") ? "end_rod[facing=down]" : look.lamp + "[hanging=true]");
		p.set(-3, 4, -9, look.wall);
		p.set(3, 4, -9, look.wall);
		p.add(0, 2, -9, "light[level=14]");
	}

	private void roof(Place p, String color) {
		String tiles = look.roof;
		if (plan.theme == BedPlan.Theme.CANDY) {
			// A cupcake: frosting on top, sprinkles and a cherry.
			s.blob(p.atX(0, -10), 5, p.atZ(0, -10), 5.4, 3.2, 4.4, 0, (x, y, z) -> y < 5 ? null : y > 6 && s.random.nextInt(9) == 0 ? s.pick("yellow_concrete", "light_blue_concrete", "lime_concrete", "red_concrete") : (y & 1) == 0 ? "pink_wool" : "white_wool", true);
			p.set(0, 9, -10, color + "_concrete");
			p.set(0, 10, -10, "red_concrete");
			return;
		}
		if (plan.theme == BedPlan.Theme.OASIS || plan.theme == BedPlan.Theme.ENDLESS) {
			// Flat, with a rim to hide behind.
			for (int px = -5; px <= 5; px++) for (int pz = -13; pz <= -6; pz++) {
				boolean rim = Math.abs(px) == 5 || pz == -13 || pz == -6;
				p.set(px, 5, pz, rim ? tiles + (plan.theme == BedPlan.Theme.OASIS ? "_stairs[half=top,facing=" : "_stairs[half=top,facing=") + (px == -5 ? "east" : px == 5 ? "west" : pz == -13 ? "south" : "north") + "]" : look.top);
				if (rim && (px + pz & 1) == 0) p.set(px, 6, pz, look.wall.equals("purpur_block") ? "purpur_slab" : "sandstone_wall");
			}
			for (int px = -2; px <= 2; px++) for (int pz = -11; pz <= -8; pz++) p.set(px, 6, pz, Math.abs(px) == 2 || pz == -11 || pz == -8 ? color + "_terracotta" : color + "_concrete");
			p.set(0, 7, -10, look.trim);
			p.set(0, 7, -9, look.trim);
			return;
		}
		// Two slopes, the gable over the opening, and a band of the team's color.
		for (int row = 0; row <= 5; row++) for (int pz = -13; pz <= -6; pz++) {
			int left = -5 + row, right = 5 - row;
			if (left == right) p.set(0, 5 + row, pz, tiles + "_slab");
			else {
				p.set(left, 5 + row, pz, stairs(tiles, "east"));
				p.set(right, 5 + row, pz, stairs(tiles, "west"));
			}
			if (pz == -12 || pz == -7) for (int px = left + 1; px < right; px++) p.set(px, 5 + row, pz, px == 0 && row == 2 ? "shroomlight" : (row == 1 ? color + "_terracotta" : look.wall));
		}
	}

	/** Where a shopkeeper stands: posts, a counter behind them and an awning in the team's color. */
	private void stall(Place p, int side, String color) {
		int out = side * 8, in = side * 5;
		for (int pz : new int[] {-7, -2}) {
			p.column(out, 0, 2, pz, look.post);
			if (pz == -7) p.column(in, 0, 2, pz, look.post);
		}
		for (int pz = -7; pz <= -2; pz++) {
			for (int step = 0; step <= 4; step++) {
				int px = side * (8 - step);
				String cloth = Math.floorMod(pz, 2) == 0 ? color + "_wool" : "white_wool";
				if (step == 4) p.set(px, 3, pz, cloth);
				else p.set(px, step < 2 ? 3 : 4, pz, cloth);
			}
			int x = p.atX(out, pz), z = p.atZ(out, pz);
			if (s.empty(x, 0, z)) s.set(x, 0, z, pz % 2 == 0 ? "barrel[facing=up]" : look.path.endsWith("_planks") ? look.path : look.trim);
		}
		p.set(side * 7, 2, -7, look.lamp.equals("end_rod") ? "end_rod[facing=down]" : look.lamp + "[hanging=true]");
		p.set(side * 6, -1, -4, color + "_concrete");
	}

	/** One thing that makes the island look like somewhere. */
	private void dressed(int x, int z, String color, int side) {
		if (!s.solid(x, -1, z)) return;
		switch (plan.theme) {
			case BLOSSOM -> s.roundTree(x, 0, z, "cherry", 5, 2.7);
			case OASIS -> {
				if (side < 0) s.palm(x, 0, z, 6);
				else {
					s.set(x, 0, z, "cactus");
					s.set(x, 1, z, "cactus");
					s.set(x, 2, z, "cactus_flower");
				}
			}
			case FROST -> s.pine(x, 0, z, "spruce", 7, true);
			case RUINS -> {
				if (side < 0) s.roundTree(x, 0, z, "jungle", 5, 2.6);
				else {
					s.column(x, 0, 3, z, "mossy_stone_bricks");
					s.set(x, 4, z, "mossy_stone_brick_slab");
					s.set(x + 1, 0, z, "mossy_cobblestone");
					s.bush(x, 0, z + 1, "jungle_leaves", 1.2);
				}
			}
			case EMBER -> {
				s.column(x, 0, 3, z, "polished_basalt");
				s.set(x, 4, z, "magma_block");
				s.set(x, 5, z, "fire");
				s.column(x + side, 0, 1, z, "basalt");
			}
			case ENDLESS -> {
				int high = 4 + s.random.nextInt(2);
				s.column(x, 0, high, z, "chorus_plant[up=true,down=true]");
				s.set(x, high + 1, z, "chorus_flower[age=5]");
				s.set(x, high - 1, z + 1, "chorus_plant[north=true,up=true]");
				s.set(x, high, z + 1, "chorus_flower[age=5]");
			}
			case CANDY -> lollipop(x, z, side < 0 ? "red_concrete" : "light_blue_concrete");
			default -> {
			}
		}
	}

	private void lollipop(int x, int z, String color) {
		s.column(x, 0, 4, z, "quartz_pillar");
		boolean across = Math.abs(x) > Math.abs(z);
		for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
			double d = Math.hypot(a, b);
			if (d > 2.4) continue;
			String block = Math.floorMod((int) Math.round((Math.atan2(b, a) / Math.TAU) * 6 + d * 1.2), 2) == 0 ? color : "white_concrete";
			s.set(x + (across ? 0 : a), 7 + b, z + (across ? a : 0), block);
		}
	}

	// Between the teams

	/** A little island with a diamond block to stand around. */
	private void diamond(int cx, int cz, int i) {
		double size = 4.8;
		s.around(cx, cz, -1, size + 1.4, (x, z, d) -> {
			double edge = size + s.noise(x, z, 3, 8) * 0.8;
			if (d <= edge) ground(x, z, 1 - d / (edge + 0.4), 5.5);
		});
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			boolean edge = Math.max(Math.abs(x), Math.abs(z)) == 2, corner = Math.abs(x) + Math.abs(z) == 4;
			s.set(cx + x, -1, cz + z, corner ? look.trim : edge ? look.path : x == 0 && z == 0 ? "diamond_block" : "light_blue_terracotta");
		}
		// An arch over it, so it can be seen from afar.
		boolean across = Math.abs(cx) > Math.abs(cz);
		for (int side : new int[] {-3, 3}) {
			int x = cx + (across ? 0 : side), z = cz + (across ? side : 0);
			for (int y = 0; y < 5; y++) s.set(x, y, z, look.post);
			s.set(x, 5, z, look.trim);
			s.set(x, 6, z, look.lamp.equals("end_rod") ? "end_rod[facing=up]" : look.lamp);
		}
		s.light(cx, 4, cz, 13);
	}

	/** Emeralds, and whatever everybody wants to stand on. */
	private void middle() {
		double size = plan.middle;
		s.disc(size + 2, (x, z, d) -> {
			double edge = size + s.noise(x, z, 5, 4) * 1.3;
			if (d <= edge) ground(x, z, 1 - d / (edge + 0.4), 11);
		});
		s.disc(size - 2, (x, z, d) -> {
			boolean cross = Math.min(Math.abs(x), Math.abs(z)) <= 1;
			if (d > size - 3.4 && d < size - 2.2 || cross && d < size - 2) s.set(x, -1, z, (x + z) % 5 == 0 ? look.trim : look.path);
		});
		switch (plan.theme) {
			case BLOSSOM -> shrine();
			case OASIS -> pyramid();
			case FROST -> spire();
			case RUINS -> temple();
			case EMBER -> altar();
			case ENDLESS -> pillars();
			case CANDY -> cake();
			default -> {
			}
		}
		for (int[] at : plan.emeralds) {
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
				for (int y = 0; y < 5; y++) s.clear(at[0] + x, y, at[1] + z);
				boolean edge = Math.max(Math.abs(x), Math.abs(z)) == 2, corner = Math.abs(x) + Math.abs(z) == 4;
				if (corner) {
					s.set(at[0] + x, -1, at[1] + z, look.trim);
					s.set(at[0] + x, 0, at[1] + z, look.lamp.equals("end_rod") ? "end_rod[facing=up]" : look.lamp);
				} else s.set(at[0] + x, -1, at[1] + z, edge ? look.path : x == 0 && z == 0 ? "emerald_block" : "lime_terracotta");
			}
			s.light(at[0], 4, at[1], 13);
		}
	}

	private void shrine() {
		s.roundTree(0, 0, 0, "cherry", 9, 4.6);
		for (int i = 0; i < 4; i++) {
			// A red gate on each of the four roads.
			Place p = new Place(0, 0, 0, i);
			int z = (int) plan.middle - 3;
			for (int side : new int[] {-2, 2}) {
				p.column(side, 0, 4, z, "red_concrete");
				p.set(side, 0, z, "polished_blackstone");
				p.set(side, 5, z, "red_concrete");
			}
			for (int x = -3; x <= 3; x++) {
				p.set(x, 4, z, Math.abs(x) == 3 ? "crimson_slab[type=top]" : "crimson_planks");
				p.set(x, 6, z, Math.abs(x) == 3 ? "polished_blackstone_brick_slab" : "polished_blackstone_bricks");
			}
			p.set(-4, 6, z, "polished_blackstone_brick_stairs[facing=east]");
			p.set(4, 6, z, "polished_blackstone_brick_stairs[facing=west]");
			p.set(0, 5, z, "red_concrete");
			p.set(-1, 3, z, "lantern[hanging=true]");
			p.set(1, 3, z, "lantern[hanging=true]");
		}
	}

	private void pyramid() {
		for (int up = 0; up < 5; up++) {
			int half = 4 - up;
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
				boolean stair = Math.min(Math.abs(x), Math.abs(z)) == 0 && Math.max(Math.abs(x), Math.abs(z)) == half && half > 0;
				s.set(x, up, z, up == 4 ? "gold_block" : stair ? stairs("sandstone", facing(-x, -z)) : up % 2 == 0 ? "cut_sandstone" : "smooth_sandstone");
			}
		}
		for (int[] c : new int[][] {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}}) {
			s.column(c[0], 0, 4, c[1], "chiseled_sandstone");
			s.set(c[0], 5, c[1], "gold_block");
		}
	}

	private void spire() {
		for (int up = 0; up < 15; up++) {
			double wide = 3.4 * Math.pow(1 - up / 15.0, 1.3);
			int y = up;
			s.around(0, 0, -1, wide, (x, z, d) -> s.set(x, y, z, s.pick("packed_ice", "packed_ice", "blue_ice", "ice")));
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.4, far = 3.6;
			int high = 3 + s.random.nextInt(4);
			for (int up = 0; up < high; up++) s.set((int) Math.round(Math.cos(a) * (far + up * 0.35)), up, (int) Math.round(Math.sin(a) * (far + up * 0.35)), up == high - 1 ? "ice" : "blue_ice");
		}
	}

	private void temple() {
		// Three floors of steps, the top one open, with an old tree growing out of it.
		for (int up = 0; up < 3; up++) {
			int half = 5 - up;
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
				boolean stair = Math.min(Math.abs(x), Math.abs(z)) <= 1 && Math.max(Math.abs(x), Math.abs(z)) == half;
				if (!stair && s.random.nextInt(16) == 0 && Math.max(Math.abs(x), Math.abs(z)) == half) continue;
				s.set(x, up, z, stair ? stairs("mossy_stone_brick", facing(-x, -z)) : s.pick("mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_cobblestone"));
			}
		}
		for (int[] c : new int[][] {{3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) {
			int high = 3 + s.random.nextInt(3);
			s.column(c[0], 3, 2 + high, c[1], "mossy_stone_bricks");
			s.set(c[0], 3 + high, c[1], "mossy_stone_brick_slab");
		}
		s.roundTree(0, 3, 0, "jungle", 6, 3.4);
	}

	private void altar() {
		for (int up = 0; up < 3; up++) {
			int half = 4 - up;
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
				boolean stair = Math.min(Math.abs(x), Math.abs(z)) <= 1 && Math.max(Math.abs(x), Math.abs(z)) == half;
				s.set(x, up, z, stair ? stairs("polished_blackstone_brick", facing(-x, -z)) : s.pick("polished_blackstone_bricks", "blackstone", "gilded_blackstone", "polished_blackstone_bricks"));
			}
		}
		// A well of lava behind bars.
		s.set(0, 3, 0, "lava");
		for (int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) s.set(c[0], 3, c[1], "chiseled_polished_blackstone");
		for (int[] c : new int[][] {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
			s.column(c[0], 3, 6, c[1], "nether_brick_fence");
			s.set(c[0], 7, c[1], "nether_bricks");
		}
		for (int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0, 0}}) s.set(c[0], 7, c[1], c[0] == 0 && c[1] == 0 ? "shroomlight" : "red_nether_brick_slab");
		for (int i = 0; i < 6; i++) {
			int[] at = s.polar(Math.TAU * i / 6 + 0.5, plan.middle - 1.5);
			int high = 3 + s.random.nextInt(6);
			s.column(at[0], 0, high, at[1], "basalt");
			s.column(at[0] + s.pick(-1, 1), 0, high / 2, at[1], "polished_basalt");
		}
	}

	private void pillars() {
		int[][] spots = {{0, 0}, {5, 2}, {-5, -2}, {2, -5}, {-2, 5}};
		for (int i = 0; i < spots.length; i++) {
			int high = i == 0 ? 12 : 5 + s.random.nextInt(5);
			int x = spots[i][0], z = spots[i][1];
			s.around(x, z, -1, i == 0 ? 1.5 : 1, (a, c, d) -> s.column(a, 0, high, c, "obsidian"));
			s.set(x, high + 1, z, i == 0 ? "purpur_pillar" : "end_rod[facing=up]");
			if (i == 0) {
				s.around(0, 0, 0.6, 1.5, (a, c, d) -> s.set(a, high + 1, c, "iron_bars"));
				s.set(0, high + 2, 0, "sea_lantern");
			}
			s.set(x, high, z, "crying_obsidian");
		}
	}

	private void cake() {
		// Two layers with cream between them, strawberries on top and one big candle.
		s.around(0, 0, -1, 5.2, (x, z, d) -> {
			for (int y = 0; y < 5; y++) {
				double edge = y < 3 ? 5.2 : 3.4;
				if (d > edge) continue;
				boolean rim = d > edge - 1.05;
				s.set(x, y, z, y == 2 || y == 4 ? "white_concrete" : rim && y == 1 && s.random.nextInt(3) == 0 ? "white_concrete" : y == 3 ? "pink_concrete" : "brown_terracotta");
			}
		});
		for (int i = 0; i < 8; i++) {
			int[] at = s.polar(Math.TAU * i / 8 + 0.2, 4.2);
			s.set(at[0], 3, at[1], i % 2 == 0 ? "red_concrete" : "red_wool");
		}
		s.column(0, 5, 9, 0, "light_blue_concrete");
		s.set(0, 7, 0, "white_concrete");
		s.set(0, 10, 0, "shroomlight");
		// Steps up, so nobody needs blocks.
		for (int i = 0; i < 4; i++) {
			Place p = new Place(0, 0, 0, i);
			p.set(0, 0, 6, "smooth_quartz_stairs[facing=north]");
			p.set(0, 0, 5, "white_concrete");
			p.set(0, 1, 5, "smooth_quartz_stairs[facing=north]");
			p.set(0, 2, 4, "smooth_quartz_slab");
		}
	}

	// Everything around it

	/** For a quick game: a way to the middle that's already there. */
	private void bridges() {
		String wood = switch (plan.theme) {
			case BLOSSOM -> "cherry";
			case OASIS -> "acacia";
			case FROST -> "spruce";
			case RUINS -> "jungle";
			case EMBER -> "crimson";
			case ENDLESS -> "birch";
			default -> "oak";
		};
		for (Base b : plan.bases) {
			int[] from = b.at(new int[] {0, BedPlan.FRONT - 1});
			double far = Math.hypot(from[0], from[1]), stop = plan.middle - 1;
			hangingBridge(from[0], 0, from[1], from[0] / far * stop, 0, from[1] / far * stop, 1, 1, wood, false);
		}
	}

	private void plants() {
		if (look.plants.length == 0) return;
		s.disc(r, (x, z, d) -> {
			if (s.floor(x, z) != 0 || !s.empty(x, 0, z) || !s.solid(x, -1, z)) return;
			String ground = Sketch.name(s.get(x, -1, z));
			if (!ground.equals(Sketch.name(look.top)) && !ground.equals("moss_block") && !ground.equals("sand") || s.random.nextDouble() > 0.3 * (1 + s.noise(x, z, 5, 33))) return;
			// Not where people build around their bed or stand waiting for iron.
			for (Base b : plan.bases) if (Math.hypot(x - b.x(), z - b.z()) < 3) return;
			String plant = s.pick(look.plants);
			boolean snow = plant.startsWith("snow"), candy = plan.theme == BedPlan.Theme.CANDY;
			if (candy) {
				if (s.random.nextInt(3) == 0) s.set(x, 0, z, s.pick("pink_carpet", "white_carpet", "magenta_carpet"));
				return;
			}
			if (snow || !plan.theme.equals(BedPlan.Theme.OASIS)) {
				if (plant.equals("tall_grass") || plant.equals("large_fern")) s.tall(x, 0, z, plant);
				else s.set(x, 0, z, plant);
			} else if (ground.equals("sand")) s.set(x, 0, z, plant.equals("tall_dry_grass") ? "short_dry_grass" : plant);
		});
	}

	/** Far below and far away, so the sky isn't empty. */
	private void around() {
		String[] small = switch (plan.theme) {
			case EMBER -> new String[] {"blackstone", "basalt", "magma_block"};
			case ENDLESS -> new String[] {"end_stone", "end_stone", "purpur_block"};
			case FROST -> new String[] {"packed_ice", "snow_block", "blue_ice"};
			case CANDY -> new String[] {"pink_wool", "white_wool", "light_blue_wool"};
			case OASIS -> new String[] {"sandstone", "smooth_sandstone", "terracotta"};
			default -> new String[] {"white_stained_glass", "white_stained_glass", "white_stained_glass"};
		};
		// Between a base and the edge nobody can stand on them, so they don't become a way around.
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, r + 6 + s.random.nextInt(6));
			double y = -12 + s.random.nextInt(24), size = 1.4 + s.random.nextDouble() * 2;
			s.blob(at[0], y, at[1], size, size * (small[0].contains("glass") ? 0.5 : 1.1), size, 0.4, (a, b, c) -> s.pick(small), false);
			if (!small[0].contains("glass")) continue;
			s.blob(at[0] + 2, y - 0.5, at[1] + 1, size * 1.2, 0.8, size, 0.3, (a, b, c) -> small[0], false);
		}
	}
}
