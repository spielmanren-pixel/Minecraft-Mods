package dev.matchpoint;

import dev.matchpoint.BedPlan.Base;

/** The islands for Bed Wars, in eleven looks. Every team gets the same one, in its own color. */
final class BedMaps extends Craft {
	/** The colors of the teams, in the order of their names, as the game calls them on wool and beds. */
	static final String[] COLORS = {"red", "blue", "lime", "yellow", "light_blue", "white", "pink", "gray", "orange", "purple"};

	/**
	 * What everything is made of.
	 *
	 * @param drip what the top layer looks like where it hangs over the edge
	 * @param rock what's under it, from the top to the deepest point
	 */
	private record Kit(String top, String[] mixed, String drip, String soil, String[] rock, String[] path, String post, String trim, String lamp, String[] plants) {
	}

	/** Above 0 where there's land. */
	private interface Shape {
		double at(int x, int z);
	}

	private final BedPlan plan;
	private final Kit kit;
	/** How far from the middle of everything the thing in the middle may reach, so that the emeralds stay open. */
	private final double core;

	private BedMaps(Sketch s, BedPlan plan) {
		super(s);
		this.plan = plan;
		kit = kit(plan.theme);
		core = plan.middle - 7;
	}

	static void draw(Sketch s, BedPlan plan) {
		BedMaps m = new BedMaps(s, plan);
		s.bottom = -26;
		for (int team = 0; team < plan.teams; team++) m.base(plan.bases.get(team), COLORS[team]);
		for (int i = 0; i < plan.diamonds.size(); i++) m.diamond(plan.diamonds.get(i)[0], plan.diamonds.get(i)[2], i);
		m.middle();
		if (plan.bridges) m.bridges();
		m.plants();
		m.edges();
		m.lights();
		m.falls();
		m.beyond();
		s.fence(s.bottom);
		s.base();
	}

	private static Kit kit(BedPlan.Theme theme) {
		return switch (theme) {
			case OASIS -> new Kit("sand", new String[] {"smooth_sandstone", "sandstone"}, "smooth_sandstone", "sandstone", new String[] {"sandstone", "cut_sandstone", "sandstone", "orange_terracotta", "sandstone", "terracotta", "brown_terracotta"},
				new String[] {"cut_red_sandstone", "smooth_red_sandstone", "cut_red_sandstone"}, "cut_sandstone", "chiseled_sandstone", "lantern", new String[] {"dead_bush", "short_dry_grass", "tall_dry_grass", "short_dry_grass", "cactus_flower"});
			case FROST -> new Kit("snow_block", new String[] {"snow_block", "packed_ice"}, "snow_block", "snow_block", new String[] {"calcite", "packed_ice", "packed_ice", "blue_ice", "packed_ice", "blue_ice"},
				new String[] {"spruce_planks", "spruce_planks", "stripped_spruce_wood"}, "spruce_log", "dark_oak_planks", "lantern", new String[] {"snow[layers=1]", "snow[layers=2]", "snow[layers=1]", "snow[layers=3]"});
			case RUINS -> new Kit("grass_block", new String[] {"moss_block", "coarse_dirt", "moss_block"}, "moss_block", "rooted_dirt", new String[] {"stone", "mossy_cobblestone", "andesite", "stone", "tuff", "deepslate"},
				new String[] {"mossy_stone_bricks", "stone_bricks", "mossy_cobblestone", "cracked_stone_bricks"}, "mossy_stone_bricks", "chiseled_stone_bricks", "lantern", new String[] {"short_grass", "fern", "short_grass", "large_fern", "blue_orchid", "tall_grass", "fern"});
			case EMBER -> new Kit("crimson_nylium", new String[] {"blackstone", "netherrack", "blackstone"}, "netherrack", "netherrack", new String[] {"netherrack", "blackstone", "basalt", "blackstone", "blackstone", "magma_block"},
				new String[] {"polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone_bricks", "gilded_blackstone"}, "polished_basalt", "chiseled_polished_blackstone", "lantern", new String[] {"crimson_roots", "crimson_roots", "crimson_fungus"});
			case ENDLESS -> new Kit("end_stone", new String[] {"end_stone_bricks", "end_stone"}, "end_stone", "end_stone", new String[] {"end_stone", "end_stone", "end_stone_bricks", "end_stone", "purpur_block", "obsidian"},
				new String[] {"purpur_block", "purpur_block", "purpur_pillar"}, "purpur_pillar", "purpur_pillar", "end_rod", new String[] {});
			case CANDY -> new Kit("pink_concrete", new String[] {"pink_wool", "pink_terracotta"}, "pink_concrete", "brown_terracotta", new String[] {},
				new String[] {"honeycomb_block"}, "quartz_pillar", "white_concrete", "lantern", new String[] {});
			case PUMPKIN -> new Kit("grass_block", new String[] {"podzol", "coarse_dirt", "podzol"}, "rooted_dirt", "dirt", new String[] {"stone", "tuff", "cobbled_deepslate", "tuff", "deepslate"},
				new String[] {"cobblestone", "mossy_cobblestone", "stone_bricks", "cobblestone"}, "stripped_dark_oak_log", "polished_deepslate", "lantern", new String[] {"short_grass", "fern", "short_grass", "dead_bush", "closed_eyeblossom", "brown_mushroom"});
			case NEON -> new Kit("gray_concrete", new String[] {"gray_concrete", "polished_andesite"}, "black_concrete", "gray_concrete", new String[] {},
				new String[] {"polished_andesite", "smooth_stone", "polished_andesite"}, "black_concrete", "sea_lantern", "lantern", new String[] {});
			case COVE -> new Kit("sand", new String[] {"smooth_sandstone", "grass_block", "sandstone"}, "sandstone", "sandstone", new String[] {"sandstone", "stone", "andesite", "stone", "tuff", "deepslate"},
				new String[] {"spruce_planks", "oak_planks", "spruce_planks", "stripped_spruce_wood"}, "spruce_log", "stripped_dark_oak_wood", "lantern", new String[] {"short_dry_grass", "dead_bush", "tall_dry_grass", "short_dry_grass"});
			case COPPER -> new Kit("grass_block", new String[] {"coarse_dirt", "grass_block"}, "grass_block", "dirt", new String[] {"stone", "bricks", "stone", "tuff", "polished_tuff", "deepslate"},
				new String[] {"bricks", "stone_bricks", "polished_andesite", "stone_bricks"}, "tuff_bricks", "waxed_copper_block", "lantern", new String[] {"short_grass", "oxeye_daisy", "short_grass", "poppy", "fern"});
			default -> new Kit("grass_block", new String[] {"moss_block", "grass_block"}, "grass_block", "dirt", new String[] {"stone", "andesite", "stone", "tuff", "deepslate"},
				new String[] {"smooth_stone", "polished_andesite", "stone_bricks"}, "stripped_dark_oak_log", "polished_blackstone", "lantern", new String[] {"pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]", "short_grass", "pink_petals[flower_amount=2]", "pink_tulip"});
		};
	}

	private boolean is(BedPlan.Theme theme) {
		return plan.theme == theme;
	}

	private String path(int x, int z) {
		return mix(x, 0, z, kit.path);
	}

	/** The theme's lamp, on something or under something. */
	private String lamp(boolean hanging) {
		return kit.lamp.equals("end_rod") ? "end_rod[facing=" + (hanging ? "down" : "up") + "]" : hanging ? kit.lamp + "[hanging=true]" : kit.lamp;
	}

	// Land

	/** What the inside of an island is made of, k blocks down. */
	private String rock(int x, int z, int k, double t) {
		if (is(BedPlan.Theme.CANDY)) {
			// A layer cake: chocolate, cream, sponge, jam.
			int layer = Math.floorMod(k - 2 + (int) Math.round(s.noise(x, z, 5, 15)), 9);
			return layer < 3 ? "brown_terracotta" : layer == 3 ? "white_concrete" : layer < 7 ? "orange_terracotta" : layer == 7 ? "red_concrete" : "white_concrete";
		}
		if (is(BedPlan.Theme.NEON)) {
			// Floors full of windows, with a glowing line between some of them.
			if (k % 6 == 5) return k % 12 == 5 ? "cyan_concrete" : "magenta_concrete";
			return k % 6 != 4 && Math.floorMod(x + z, 3) != 0 && s.noise(x * 7, z * 7 + k * 5, 2, 16) > -0.1 ? s.noise(x * 5, z * 5 - k * 9, 2, 17) > 0.2 ? "sea_lantern" : "light_blue_stained_glass" : "black_concrete";
		}
		return fade(t + s.cloud(x, -k, z, 3.4, 12) * 0.22, kit.rock);
	}

	/** A piece of land that hangs in the air. How deep it goes depends on how far away its edge is. */
	private void isle(int x0, int z0, int x1, int z1, int y, Shape shape, double deep) {
		int w = x1 - x0 + 3, h = z1 - z0 + 3;
		double[][] far = new double[w][h];
		for (int i = 1; i < w - 1; i++) for (int j = 1; j < h - 1; j++) far[i][j] = shape.at(x0 + i - 1, z0 + j - 1) > 0 ? 99 : 0;
		// Only what hangs together with the middle, no crumbs beside it.
		java.util.ArrayDeque<int[]> next = new java.util.ArrayDeque<>(java.util.List.of(new int[] {w / 2, h / 2}));
		boolean[][] joined = new boolean[w][h];
		while (!next.isEmpty()) {
			int[] at = next.poll();
			if (far[at[0]][at[1]] == 0 || joined[at[0]][at[1]]) continue;
			joined[at[0]][at[1]] = true;
			for (int[] side : SIDES) next.add(new int[] {at[0] + side[0], at[1] + side[1]});
		}
		for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) if (!joined[i][j]) far[i][j] = 0;
		double diagonal = Math.sqrt(2);
		for (int i = 1; i < w - 1; i++) for (int j = 1; j < h - 1; j++) far[i][j] = Math.min(far[i][j], Math.min(Math.min(far[i - 1][j], far[i][j - 1]) + 1, Math.min(far[i - 1][j - 1], far[i - 1][j + 1]) + diagonal));
		double most = 1;
		for (int i = w - 2; i > 0; i--) for (int j = h - 2; j > 0; j--) {
			far[i][j] = Math.min(far[i][j], Math.min(Math.min(far[i + 1][j], far[i][j + 1]) + 1, Math.min(far[i + 1][j + 1], far[i + 1][j - 1]) + diagonal));
			most = Math.max(most, far[i][j]);
		}
		for (int i = 1; i < w - 1; i++) for (int j = 1; j < h - 1; j++) if (far[i][j] > 0) ground(x0 + i - 1, y, z0 + j - 1, far[i][j], far[i][j] / most, deep);
	}

	/** One column of it: a top that hangs over the edge, some soil, and rock that ends in teeth. */
	private void ground(int x, int y, int z, double far, double t, double deep) {
		double teeth = Math.max(0, s.noise(x, z, 2.2, 9) - 0.05) * deep * 0.42 * Math.min(1, t * 1.7);
		// Two at the least, because sand with nothing under it falls.
		int down = Math.max(2, (int) Math.round(1.2 + deep * (0.34 * Math.sqrt(t) + 0.6 * Math.pow(t, 1.6)) + s.noise(x, z, 4.5, 6) * deep * 0.13 + teeth));
		int drip = far < 1.5 ? (int) Math.round((s.noise(x, z, 1.8, 14) + 0.55) * 2.4) : 0;
		for (int k = 1; k <= Math.max(down, 1 + drip); k++) {
			String block = k == 1 ? s.noise(x, z, 3.4, 21) > 0.3 ? s.pick(kit.mixed) : kit.top : k <= 1 + drip ? kit.drip : k <= (far < 2.2 ? 2 : 3) ? kit.soil : rock(x, z, k, (k - 3) / (deep + 1));
			if (k > 1 && block.equals("sand")) block = "sandstone";
			if (k > 1 && block.equals("grass_block")) block = "dirt";
			s.add(x, y - k, z, block);
		}
		s.floor(x, z, y);
	}

	// A team's island

	private void base(Base b, String color) {
		Place p = new Place(b.x(), 0, b.z(), b.turn());
		int reach = BedPlan.BACK + 3;
		isle(b.x() - reach, b.z() - reach, b.x() + reach, b.z() + reach, 0, (x, z) -> {
			// Back from the map to the island's own directions.
			int dx = x - b.x(), dz = z - b.z();
			int px = switch (b.turn()) {
				case 1 -> dz;
				case 2 -> -dx;
				case 3 -> -dz;
				default -> dx;
			}, pz = switch (b.turn()) {
				case 1 -> -dx;
				case 2 -> -dz;
				case 3 -> dx;
				default -> dz;
			};
			return BedPlan.wide(pz) + s.noise(x, z, 3.2, 5) * 1.1 - Math.abs(px);
		}, 13);
		// The way from the forge past the bed to the front, with a stripe of the team's color.
		for (int pz = -7; pz <= BedPlan.FRONT; pz++) for (int px = -2; px <= 2; px++) {
			int x = p.atX(px, pz), z = p.atZ(px, pz);
			if (!s.solid(x, -1, z) || Math.abs(px) == 2 && s.noise(x, z, 2, 17) < 0.1) continue;
			p.set(px, -1, pz, px == 0 && Math.floorMod(pz, 3) == 0 ? color + "_concrete" : path(x, z));
		}
		for (int px = -6; px <= 6; px++) for (int pz = -5; pz <= -3; pz++) if (pz == -4 || chance(0.55)) p.set(px, -1, pz, path(p.atX(px, pz), p.atZ(px, pz)));
		square(p, color);
		forge(p, color);
		for (int side : new int[] {-1, 1}) stall(p, side, color);
		p.set(BedPlan.Spot.CHEST.x, 0, BedPlan.Spot.CHEST.z, "chest[facing=south]");
		p.set(BedPlan.Spot.ENDER.x, 0, BedPlan.Spot.ENDER.z, "ender_chest[facing=south]");
		gate(p, color);
		for (int side : new int[] {-1, 1}) dressed(p, side, color);
		// Nothing hangs over the bed: that's where people build.
		for (int px = -4; px <= 4; px++) for (int pz = 0; pz <= 9; pz++) for (int y = 0; y <= 7; y++) if (String.valueOf(p.get(px, y, pz)).contains("_leaves")) p.clear(px, y, pz);
		for (int px = -9; px <= 9; px += 6) p.add(px, 6, -2, "light[level=12]");
		p.add(0, 5, 6, "light[level=13]");
	}

	/** The team's color all around the bed. */
	private void square(Place p, String color) {
		for (int px = -4; px <= 4; px++) for (int pz = 0; pz <= 9; pz++) {
			double off = Math.max(Math.abs(px) - 3, Math.abs(pz - 4.5) - 3.5);
			boolean corner = Math.abs(px) == 4 && (pz == 0 || pz == 9);
			if (corner) continue;
			int x = p.atX(px, pz), z = p.atZ(px, pz);
			if (!s.solid(x, -1, z)) continue;
			boolean inner = Math.abs(px) <= 1 && pz >= 3 && pz <= 6;
			p.set(px, -1, pz, off > 0 ? path(x, z) : off == 0 ? Math.abs(px) == 3 && (pz == 1 || pz == 8) ? kit.trim : color + "_concrete" : inner ? kit.trim : (px + pz & 1) == 0 ? color + "_terracotta" : path(x, z));
		}
		p.set(0, 0, BedPlan.Spot.FOOT.z, color + "_bed[facing=south,part=foot]");
		p.set(0, 0, BedPlan.Spot.HEAD.z, color + "_bed[facing=south,part=head]");
	}

	// The forge

	/** Four walls with a wide opening in front, and a real forge inside. */
	private void hall(Place p, String color, int high, Block wall, String corner, String arch) {
		for (int px = -4; px <= 4; px++) for (int pz = -13; pz <= -7; pz++) {
			int x = p.atX(px, pz), z = p.atZ(px, pz);
			for (int k = 1; k <= 3; k++) p.add(px, -k, pz, k == 1 ? "stone" : kit.soil);
			p.set(px, -1, pz, path(x, z));
			s.floor(x, z, 0);
			boolean side = Math.abs(px) == 4, back = pz == -13, front = pz == -7;
			if (!side && !back && !front) continue;
			for (int y = 0; y < high; y++) {
				String block = side && (back || front) ? corner : front && y < high - 1 ? null : wall.at(x, y, z);
				if (block != null) p.set(px, y, pz, block);
			}
		}
		if (arch != null) for (int side : new int[] {-1, 1}) p.set(side * 3, high - 2, -7, under(arch, side < 0 ? "west" : "east"));
		// The forge itself, flat enough to run over.
		for (int px = -1; px <= 1; px++) for (int pz = -10; pz <= -8; pz++) p.set(px, -1, pz, px == 0 && pz == -9 ? "gold_block" : (px + pz & 1) == 0 ? "iron_block" : "smooth_stone");
		p.set(-3, 0, -12, "blast_furnace[facing=south,lit=true]");
		p.set(-3, 1, -12, "blast_furnace[facing=south]");
		p.set(-2, 0, -12, "anvil[facing=east]");
		p.set(0, 0, -12, "lava_cauldron");
		p.set(2, 0, -12, "smithing_table");
		p.set(3, 0, -12, "blast_furnace[facing=south,lit=true]");
		p.set(3, 1, -12, "barrel[facing=south]");
		p.set(3, 0, -11, "barrel[facing=up]");
		for (int side : new int[] {-1, 1}) p.add(side * 2, high - 1, -10, lamp(true));
		p.add(0, 2, -9, "light[level=14]");
	}

	/** Windows of the team's glass, two high, on both sides and at the back. */
	private void windows(Place p, String color, int y) {
		for (int up = 0; up < 2; up++) {
			for (int side : new int[] {-4, 4}) for (int pz : new int[] {-11, -9}) p.set(side, y + up, pz, color + "_stained_glass");
			for (int px : new int[] {-1, 1}) p.set(px, y + up, -13, color + "_stained_glass");
		}
	}

	/** The team's flags beside the opening. */
	private void banners(Place p, String color, int y) {
		for (int side : new int[] {-4, 4}) p.set(side, y, -6, color + "_wall_banner[facing=south]");
	}

	private void forge(Place p, String color) {
		switch (plan.theme) {
			case OASIS -> palace(p, color);
			case FROST -> lodge(p, color);
			case RUINS -> crypt(p, color);
			case EMBER -> smithy(p, color);
			case ENDLESS -> outpost(p, color);
			case CANDY -> gingerbread(p, color);
			case PUMPKIN -> cottage(p, color);
			case NEON -> station(p, color);
			case COVE -> shack(p, color);
			case COPPER -> works(p, color);
			default -> dojo(p, color);
		}
		// A big flag, to find the way home.
		int fx = p.atX(-7, -9), fz = p.atZ(-7, -9);
		if (s.solid(fx, -1, fz) && s.empty(fx, 0, fz)) flag(fx, 0, fz, 11, 4, is(BedPlan.Theme.ENDLESS) ? "end_stone_brick_wall" : is(BedPlan.Theme.EMBER) ? "blackstone_wall" : is(BedPlan.Theme.CANDY) ? "birch_fence" : is(BedPlan.Theme.NEON) ? "iron_bars" : "dark_oak_fence", color, color, color);
	}

	private void dojo(Place p, String color) {
		hall(p, color, 5, (x, y, z) -> y == 0 ? "dark_oak_planks" : y == 4 ? "stripped_dark_oak_wood" : "calcite", "red_concrete", "dark_oak");
		windows(p, "white", 1);
		eaves(p, 0, -10, 4, 3, 5, "dark_prismarine", "dark_oak_planks");
		// Paper lanterns and the team's cloth over the way in.
		for (int px : new int[] {-2, 2}) p.set(px, 3, -7, "lantern[hanging=true]");
		for (int px = -2; px <= 2; px++) p.set(px, 4, -6, color + "_wall_banner[facing=south]");
	}

	/** A wide roof with corners that turn up, over a box around cx, cz. */
	private void eaves(Place p, int cx, int cz, int hx, int hz, int y, String tiles, String beam) {
		for (int row = 0; hx + 2 - row >= 0 && hz + 2 - row >= 0; row++) {
			int a = hx + 2 - row, b = hz + 2 - row, fy = y + Math.max(0, row - 1);
			for (int x = -a; x <= a; x++) for (int z = -b; z <= b; z++) {
				boolean ex = Math.abs(x) == a, ez = Math.abs(z) == b;
				if (!ex && !ez) continue;
				int near = Math.max(Math.abs(x) - a, Math.abs(z) - b) + Math.min(a - Math.abs(x), 9) + Math.min(b - Math.abs(z), 9);
				if (row == 0) {
					boolean corner = near <= 1;
					p.set(cx + x, corner ? fy + 1 : fy, cz + z, tiles + "_slab[type=" + (corner ? "bottom" : "top") + "]");
					if (near == 1) p.set(cx + x, fy, cz + z, tiles + "_slab[type=top]");
					if (near == 0) p.set(cx + x, fy, cz + z, "lantern[hanging=true]");
					continue;
				}
				String in = ez && !ex ? z > 0 ? "north" : "south" : x > 0 ? "west" : "east";
				p.set(cx + x, fy, cz + z, a == 0 || b == 0 ? tiles + "_slab" : stairs(tiles, in));
				if (row > 1) p.add(cx + x, fy - 1, cz + z, beam);
			}
		}
		// A ridge with golden ends.
		int top = y + Math.min(hx, hz) + 2, along = Math.abs(hx - hz);
		for (int i = -along; i <= along; i++) p.set(cx + (hx > hz ? i : 0), top, cz + (hx > hz ? 0 : i), Math.abs(i) == along ? "gold_block" : "polished_blackstone_slab");
	}

	private void palace(Place p, String color) {
		hall(p, color, 6, (x, y, z) -> y == 0 ? "cut_sandstone" : y == 4 ? color + "_terracotta" : y == 5 ? "chiseled_sandstone" : mix(x, y, z, "sandstone", "smooth_sandstone", "sandstone", "cut_sandstone"), "cut_sandstone", "sandstone");
		windows(p, color, 1);
		p.box(-5, 6, -14, 5, 6, -6, (x, y, z) -> {
			boolean ex = Math.abs(x) == 5, ez = z == -14 || z == -6;
			return ex || ez ? under("smooth_sandstone", ez ? z == -6 ? "north" : "south" : x > 0 ? "west" : "east") : "smooth_sandstone";
		});
		for (int px = -5; px <= 5; px++) for (int pz = -14; pz <= -6; pz++) if ((Math.abs(px) == 5 || pz == -14 || pz == -6) && (px + pz & 1) == 0) p.set(px, 7, pz, "sandstone_wall");
		// A dome in the team's color with a golden tip.
		dome(p.atX(0, -10), 7, p.atZ(0, -10), 3.7, 4.2, 1.6, (x, y, z) -> y == 7 ? "chiseled_sandstone" : s.cloud(x, y, z, 2, 31) > 0.25 ? color + "_concrete" : color + "_terracotta");
		p.set(0, 11, -10, "gold_block");
		p.set(0, 12, -10, "lightning_rod[facing=up]");
		// Two thin towers in front.
		for (int side : new int[] {-5, 5}) {
			p.column(side, 0, 8, -7, "cut_sandstone");
			p.set(side, 4, -7, "chiseled_sandstone");
			for (int[] c : SIDES) p.set(side + c[0], 8, -7 + c[1], "sandstone_slab[type=top]");
			p.set(side, 9, -7, "sandstone_wall");
			p.set(side, 10, -7, color + "_concrete");
			p.set(side, 11, -7, "gold_block");
			p.set(side, 12, -7, "lightning_rod[facing=up]");
		}
		banners(p, color, 3);
	}

	private void lodge(Place p, String color) {
		hall(p, color, 5, (x, y, z) -> y == 0 ? mix(x, y, z, "cobblestone", "stone", "andesite") : y == 2 ? "stripped_spruce_wood" : "spruce_wood", "stripped_dark_oak_log", "dark_oak");
		windows(p, "orange", 1);
		roof(p, -4, -13, 4, -7, 5, 1, "dark_oak", "spruce", (x, y, z) -> x == 0 && y == 7 ? "orange_stained_glass" : y == 5 ? color + "_terracotta" : "stripped_spruce_wood");
		// A chimney of stone.
		p.column(5, 0, 10, -11, "cobblestone");
		p.column(5, 0, 6, -10, "cobblestone");
		p.set(5, 7, -10, "cobblestone_slab");
		p.set(5, 11, -11, "cobblestone_wall");
		p.set(5, 12, -11, "campfire");
		snowy(p, -6, -15, 6, -5);
		banners(p, color, 3);
		for (int px = -5; px <= 5; px++) for (int pz : new int[] {-14, -6}) if (chance(0.5)) p.add(px, 5 + 5 - Math.abs(px) - 1, pz, "ice");
	}

	/** Snow on everything that sees the sky. */
	private void snowy(Place p, int x0, int z0, int x1, int z1) {
		for (int px = x0; px <= x1; px++) for (int pz = z0; pz <= z1; pz++) for (int y = 16; y > 3; y--) {
			String under = p.get(px, y - 1, pz);
			if (under == null || !p.empty(px, y, pz)) continue;
			boolean step = under.contains("_stairs") && !under.contains("half=top");
			if (step && chance(0.7) || Sketch.full(under)) p.set(px, y, pz, step ? "snow[layers=1]" : "snow[layers=" + (2 + s.random.nextInt(2)) + "]");
			break;
		}
	}

	private void crypt(Place p, String color) {
		Block old = (x, y, z) -> mix(x, y, z, "mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_cobblestone");
		hall(p, color, 5, (x, y, z) -> y == 4 ? "chiseled_stone_bricks" : old.at(x, y, z), "mossy_stone_bricks", "mossy_stone_brick");
		windows(p, color, 1);
		// Three steps of a roof, and a comb of stone on the last one. Time took a few bites out of it.
		for (int up = 0; up < 3; up++) {
			int half = 5 - up, from = -14 + up, to = -6 - up, fy = 5 + up;
			p.box(-half, fy, from, half, fy, to, (x, y, z) -> {
				boolean ex = Math.abs(x) == half, ez = z == from || z == to;
				if (ex && ez && chance(0.4)) return null;
				return (ex || ez) && fy == 5 ? under("mossy_stone_brick", ez ? z == to ? "north" : "south" : x > 0 ? "west" : "east") : (ex || ez) && chance(0.3) ? "mossy_stone_brick_slab" : old.at(p.atX(x, z), y, p.atZ(x, z));
			});
		}
		p.box(-2, 8, -10, 2, 10, -10, (x, y, z) -> Math.abs(x) + y - 8 > 3 ? null : x == 0 && y == 9 ? color + "_concrete" : Math.abs(x) == 1 && y == 9 ? "gold_block" : y == 10 ? "mossy_stone_brick_wall" : "chiseled_stone_bricks");
		banners(p, color, 3);
		// A tree that found a way through the roof.
		tree(p.atX(3, -12), 7, p.atZ(3, -12), "jungle", 6, 3.2, 0.5, 4, 3, "jungle", "jungle", "oak");
	}

	private void smithy(Place p, String color) {
		Block brick = (x, y, z) -> mix(x, y, z, "polished_blackstone_bricks", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "blackstone", "gilded_blackstone");
		hall(p, color, 5, (x, y, z) -> y == 0 ? "polished_blackstone" : y == 4 ? "red_nether_bricks" : brick.at(x, y, z), "polished_basalt", "polished_blackstone_brick");
		// Fire behind bars.
		for (int side : new int[] {-1, 1}) for (int pz : new int[] {-11, -9}) for (int y = 1; y <= 2; y++) {
			p.set(side * 4, y, pz, "shroomlight");
			p.set(side * 5, y, pz, "iron_bars");
		}
		roof(p, -4, -13, 4, -7, 5, 1, "red_nether_brick", "polished_blackstone", (x, y, z) -> x == 0 && y == 7 ? "shroomlight" : y == 5 ? color + "_terracotta" : brick.at(p.atX(x, z), y, p.atZ(x, z)));
		// Two chimneys that glow.
		for (int side : new int[] {-1, 1}) {
			p.box(side * 5 - (side < 0 ? 1 : 0), 0, -13, side * 5 + (side > 0 ? 1 : 0), 10, -12, (x, y, z) -> y == 10 ? "polished_blackstone_brick_wall" : y == 6 ? "magma_block" : brick.at(p.atX(x, z), y, p.atZ(x, z)));
			p.set(side * 5, 10, -12, "campfire");
			// Horns over the way in.
			p.column(side * 5, 5, 7, -6, "basalt");
			p.set(side * 5, 8, -6, "polished_blackstone_brick_wall");
			p.set(side * 5, 9, -6, "lantern");
			p.set(side * 2, 3, -7, "iron_chain[axis=y]");
			p.set(side * 2, 2, -7, "lantern[hanging=true]");
		}
		banners(p, color, 3);
	}

	private void outpost(Place p, String color) {
		hall(p, color, 5, (x, y, z) -> y == 0 || y == 4 ? "purpur_block" : "end_stone_bricks", "purpur_pillar", "purpur");
		windows(p, color, 1);
		flared(p, 0, -10, 4, 3, 5, color);
		p.box(-2, 6, -12, 2, 9, -8, (x, y, z) -> Math.abs(x) == 2 && (z == -12 || z == -8) ? "purpur_pillar" : Math.abs(x) == 2 || z == -12 || z == -8 ? y > 6 && y < 9 && (x == 0 || z == -10) ? "magenta_stained_glass" : "end_stone_bricks" : null);
		flared(p, 0, -10, 2, 2, 10, color);
		p.set(0, 11, -10, color + "_concrete");
		p.set(0, 12, -10, "end_rod[facing=up]");
		banners(p, color, 3);
	}

	/** A floor that sticks out all around, like the ones of an end city, with lights on its corners. */
	private void flared(Place p, int cx, int cz, int hx, int hz, int y, String color) {
		int a = hx + 1, b = hz + 1;
		for (int x = -a; x <= a; x++) for (int z = -b; z <= b; z++) {
			boolean ex = Math.abs(x) == a, ez = Math.abs(z) == b;
			p.set(cx + x, y, cz + z, ex && ez ? "purpur_block" : ex || ez ? under("purpur", ez ? z > 0 ? "north" : "south" : x > 0 ? "west" : "east") : "purpur_block");
			if (ex && ez) {
				p.set(cx + x, y + 1, cz + z, "end_rod[facing=up]");
				p.set(cx + x, y - 1, cz + z, "end_rod[facing=down]");
			} else if ((ex || ez) && (x + z & 1) == 0) p.set(cx + x, y + 1, cz + z, "purpur_slab");
		}
	}

	private void gingerbread(Place p, String color) {
		hall(p, color, 5, (x, y, z) -> y == 0 ? "white_concrete" : y == 4 ? "white_concrete" : "packed_mud", "white_concrete", "smooth_quartz");
		windows(p, color, 1);
		// Candies stuck to the walls.
		for (int side : new int[] {-1, 1}) for (int pz : new int[] {-12, -10, -8}) p.set(side * 4, 2, pz, s.pick("red_concrete", "lime_concrete", "yellow_concrete", "light_blue_concrete", "magenta_concrete"));
		roof(p, -4, -13, 4, -7, 5, 1, "cherry", "smooth_quartz", (x, y, z) -> x == 0 && y == 7 ? color + "_concrete" : y == 5 ? "white_concrete" : "packed_mud");
		// Icing that runs down, and drops along the ridge.
		for (int pz = -14; pz <= -6; pz++) {
			for (int side : new int[] {-5, 5}) if (chance(0.55)) p.add(side, 4, pz, "white_concrete");
			if (Math.floorMod(pz, 2) == 0) p.set(0, 11, pz, s.pick("red_concrete", "lime_concrete", "yellow_concrete", "light_blue_concrete", "magenta_concrete", "orange_concrete"));
		}
		for (int side : new int[] {-1, 1}) cane(p.atX(side * 5, -6), p.atZ(side * 5, -6), 5, "red", p.atX(0, -6) - p.atX(side, -6), p.atZ(0, -6) - p.atZ(side, -6));
		// A chimney with whipped cream.
		p.column(-3, 7, 11, -12, "bricks");
		p.set(-3, 12, -12, "white_wool");
		p.set(-3, 13, -12, "smooth_quartz_slab");
	}

	/** A crooked house with a roof like a witch's hat, and pumpkins that watch the door. */
	private void cottage(Place p, String color) {
		Block wood = (x, y, z) -> mix(x, y, z, "pale_oak_planks", "stripped_pale_oak_wood", "pale_oak_planks");
		hall(p, color, 5, (x, y, z) -> y == 0 ? mix(x, y, z, "cobbled_deepslate", "mossy_cobblestone", "cobblestone") : y == 4 ? "stripped_dark_oak_wood" : wood.at(x, y, z), "dark_oak_log", "dark_oak");
		windows(p, color, 1);
		roof(p, -4, -13, 4, -7, 5, 1, "deepslate_tile", "dark_oak", (x, y, z) -> x == 0 && y == 7 ? "orange_stained_glass" : y == 5 ? color + "_terracotta" : wood.at(p.atX(x, z), y, p.atZ(x, z)));
		// The hat on top leans to one side.
		for (int up = 0; up < 6; up++) {
			double w = 2.4 * (1 - up / 6.0) + 0.3, lean = up * up * 0.06;
			int fy = 9 + up;
			for (int x = -3; x <= 4; x++) for (int z = -13; z <= -7; z++) if (Math.hypot(x - lean, z + 10) <= w) p.set(x, fy, z, "deepslate_tiles");
		}
		p.set(2, 15, -10, "lightning_rod[facing=up]");
		p.column(-3, 7, 11, -12, "bricks");
		p.set(-3, 12, -12, "campfire");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 5, 0, -6, "jack_o_lantern[facing=south]");
			if (side > 0) p.set(side * 5, 1, -6, "jack_o_lantern[facing=south]");
			p.set(side * 3, 4, -6, "soul_lantern[hanging=true]");
			p.set(side * 3, 5, -6, under("dark_oak", "north"));
		}
		banners(p, color, 3);
	}

	/** A small power station with edges that glow in the team's color. */
	private void station(Place p, String color) {
		hall(p, color, 5, (x, y, z) -> y == 0 || y == 4 ? color + "_concrete" : "black_concrete", "sea_lantern", "polished_blackstone");
		windows(p, color, 1);
		p.box(-5, 5, -14, 5, 5, -6, (x, y, z) -> Math.abs(x) == 5 || z == -14 || z == -6 ? "black_concrete" : "gray_concrete");
		for (int x = -5; x <= 5; x++) for (int z = -14; z <= -6; z++) if ((Math.abs(x) == 5 || z == -14 || z == -6) && (x + z & 1) == 0) p.set(x, 6, z, color + "_stained_glass_pane");
		// A landing place, a dish and a mast.
		for (int x = -2; x <= 2; x++) for (int z = -12; z <= -8; z++) if (Math.abs(x) == 1 && z > -12 && z < -8 || x == 0 && z == -10) p.set(x, 5, z, "white_concrete");
		p.column(-4, 6, 13, -13, "iron_bars");
		p.set(-4, 14, -13, "redstone_lamp[lit=true]");
		p.set(-4, 10, -12, color + "_concrete");
		p.box(2, 6, -13, 4, 7, -12, (x, y, z) -> y == 7 ? "smooth_stone_slab" : "light_gray_concrete");
		p.box(-3, 7, -6, 3, 10, -6, (x, y, z) -> y == 7 || y == 10 || Math.abs(x) == 3 ? "black_concrete" : (x + y & 1) == 0 ? color + "_concrete" : color + "_stained_glass");
		banners(p, color, 3);
	}

	/** A cane with stripes that bends towards dx, dz at the top. */
	private void cane(int x, int z, int tall, String color, int dx, int dz) {
		for (int y = 0; y <= tall; y++) s.set(x, y, z, y % 2 == 0 ? "white_concrete" : color + "_concrete");
		s.set(x + dx, tall + 1, z + dz, color + "_concrete");
		s.set(x, tall + 1, z, tall % 2 == 0 ? color + "_concrete" : "white_concrete");
		s.set(x + 2 * dx, tall + 1, z + 2 * dz, "white_concrete");
		s.set(x + 2 * dx, tall, z + 2 * dz, color + "_concrete");
	}

	// Around the island

	/** Where a shopkeeper stands: a roof of striped cloth, a counter and shelves full of goods. */
	private void stall(Place p, int side, String color) {
		int in = side * 5, out = side * 9;
		String[] goods = switch (plan.theme) {
			case OASIS -> new String[] {"decorated_pot", "barrel[facing=up]", "melon", "hay_block", "orange_wool"};
			case FROST -> new String[] {"barrel[facing=up]", "spruce_wood", "barrel[facing=up]", "white_wool", "pumpkin"};
			case EMBER -> new String[] {"barrel[facing=up]", "gilded_blackstone", "crying_obsidian", "bone_block", "barrel[facing=up]"};
			case ENDLESS -> new String[] {"magenta_shulker_box", "purple_shulker_box", "barrel[facing=up]", "amethyst_block", "crying_obsidian"};
			case CANDY -> new String[] {"cake", "red_concrete", "lime_concrete", "honey_block", "light_blue_concrete", "cake"};
			case PUMPKIN -> new String[] {"pumpkin", "carved_pumpkin[facing=south]", "hay_block", "barrel[facing=up]", "jack_o_lantern[facing=south]"};
			case COVE -> new String[] {"barrel[facing=up]", "barrel[facing=south]", "melon", "hay_block", "gold_block"};
			case COPPER -> new String[] {"waxed_copper_block", "barrel[facing=up]", "piston[facing=up]", "redstone_block", "blast_furnace[facing=south]"};
			case NEON -> new String[] {"iron_block", "redstone_lamp[lit=true]", "barrel[facing=up]", "light_blue_concrete", "jukebox"};
			default -> new String[] {"barrel[facing=up]", "melon", "hay_block", "decorated_pot", "pumpkin"};
		};
		for (int pz = -7; pz <= -1; pz++) for (int step = 5; step <= 9; step++) {
			int px = side * step, x = p.atX(px, pz), z = p.atZ(px, pz);
			if (!s.solid(x, -1, z)) s.set(x, -1, z, kit.soil);
			p.set(px, -1, pz, path(x, z));
			s.floor(x, z, 0);
		}
		for (int pz : new int[] {-7, -1}) {
			p.column(in, 0, 2, pz, kit.post);
			p.column(out, 0, 4, pz, kit.post);
		}
		for (int pz = -8; pz <= 0; pz++) {
			String cloth = (Math.floorMod(pz, 2) == 0 ? color : color.equals("white") ? "light_gray" : "white") + "_wool";
			for (int step = 4; step <= 9; step++) p.set(side * step, step < 6 ? 3 : step < 8 ? 4 : 5, pz, cloth);
			if (Math.floorMod(pz, 2) == 0) p.set(side * 4, 2, pz, cloth);
		}
		// Shelves at the back, and a counter on both ends.
		for (int pz = -6; pz <= -2; pz++) {
			p.set(out, 0, pz, Math.floorMod(pz, 2) == 0 ? "bookshelf" : kit.trim);
			String good = s.pick(goods);
			p.set(out, 1, pz, good);
			if (!good.equals("cake") && chance(0.5)) p.set(out, 2, pz, lampOrPot());
		}
		for (int pz : new int[] {-7, -1}) for (int step = 6; step <= 8; step++) p.set(side * step, 0, pz, step == 7 ? s.pick(goods) : s.pick("barrel[facing=up]", "barrel[facing=south]", kit.trim));
		for (int pz : new int[] {-6, -2}) p.set(side * 7, 3, pz, lamp(true));
		p.set(side * 6, -1, -4, color + "_concrete");
	}

	private String lampOrPot() {
		return is(BedPlan.Theme.ENDLESS) ? "end_rod[facing=up]" : is(BedPlan.Theme.CANDY) ? "pink_candle[candles=3,lit=true]" : s.pick("flower_pot", "lantern", "white_candle[candles=3,lit=true]");
	}

	/** Two posts at the front, where the way to the others begins. */
	private void gate(Place p, String color) {
		int z = 9;
		switch (plan.theme) {
			case BLOSSOM -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 6, z, "red_concrete");
					p.set(side, 0, z, "polished_blackstone");
				}
				for (int x = -4; x <= 4; x++) {
					p.set(x, 4, z, "red_concrete");
					p.set(x, 6, z, "red_concrete");
					p.set(x, 7, z, "polished_blackstone");
				}
				for (int side : new int[] {-1, 1}) {
					p.set(side * 5, 6, z, under("red_nether_brick", side > 0 ? "west" : "east"));
					p.set(side * 5, 7, z, "polished_blackstone");
					p.set(side * 5, 8, z, "polished_blackstone_slab");
					p.set(side * 6, 8, z, "polished_blackstone_slab");
					p.set(side, 5, z, "red_concrete");
					p.set(side * 2, 3, z, "lantern[hanging=true]");
				}
				p.set(0, 5, z, color + "_concrete");
			}
			case OASIS -> {
				for (int side : new int[] {-3, 3}) {
					for (int[] c : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) p.set(side + c[0], 0, z + c[1], "sandstone_slab");
					p.column(side, 0, 5, z, "cut_sandstone");
					p.set(side, 0, z, "chiseled_sandstone");
					p.set(side, 4, z, color + "_terracotta");
					p.set(side, 6, z, "sandstone_wall");
					p.set(side, 7, z, "gold_block");
				}
			}
			case FROST -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 3, z, "stripped_spruce_log");
					p.set(side, 4, z, "dark_oak_planks");
					p.set(side, 5, z, "lantern");
					for (int[] c : SIDES) p.set(side + c[0], 4, z + c[1], "dark_oak_stairs[half=top,facing=" + facing(-c[0], -c[1]) + "]");
					s.around(p.atX(side, z), p.atZ(side, z), 0.5, 1.5, (a, c, d) -> {
						if (s.solid(a, -1, c) && s.empty(a, 0, c)) s.set(a, 0, c, "snow[layers=" + (2 + s.random.nextInt(4)) + "]");
					});
				}
			}
			case RUINS -> {
				for (int side : new int[] {-3, 3}) {
					int high = side < 0 ? 5 : 3;
					p.column(side, 0, high, z, "mossy_stone_bricks");
					p.set(side, 0, z, "chiseled_stone_bricks");
					p.set(side, high, z, "chiseled_stone_bricks");
					p.set(side, high + 1, z, side < 0 ? "lantern" : "mossy_stone_brick_slab");
					for (int[] c : SIDES) if (chance(0.7)) p.add(side + c[0], 0, z + c[1], stairs("mossy_stone_brick", facing(-c[0], -c[1])));
				}
				p.set(-2, 5, z, under("mossy_stone_brick", "west"));
			}
			case EMBER -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 3, z, "polished_basalt");
					p.set(side, 0, z, "chiseled_polished_blackstone");
					p.set(side, 4, z, "polished_blackstone_bricks");
					for (int[] c : SIDES) {
						p.set(side + c[0], 4, z + c[1], "polished_blackstone_brick_stairs[half=top,facing=" + facing(-c[0], -c[1]) + "]");
						p.add(side + c[0], 0, z + c[1], stairs("polished_blackstone_brick", facing(-c[0], -c[1])));
					}
					p.set(side, 5, z, "netherrack");
					p.set(side, 6, z, "fire");
				}
			}
			case ENDLESS -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 4, z, "purpur_pillar");
					p.set(side, 5, z, "purpur_block");
					p.set(side, 6, z, "end_rod[facing=up]");
					for (int[] c : SIDES) {
						p.set(side + c[0], 5, z + c[1], "end_rod[facing=" + facing(c[0], c[1]) + "]");
						p.add(side + c[0], 0, z + c[1], stairs("purpur", facing(-c[0], -c[1])));
					}
				}
			}
			case PUMPKIN -> {
				for (int side : new int[] {-3, 3}) {
					p.set(side, 0, z, "polished_deepslate");
					p.column(side, 1, 4, z, "dark_oak_log");
					p.set(side, 5, z, "jack_o_lantern[facing=south]");
					p.set(side, 6, z, "dark_oak_slab");
					p.add(side + Integer.signum(side), 0, z, s.pick("pumpkin", "orange_candle[candles=3,lit=true]"));
				}
				// Two branches that meet over the way.
				for (int side : new int[] {-1, 1}) {
					p.set(side * 2, 5, z, "dark_oak_wood");
					p.set(side * 2, 6, z, "dark_oak_fence");
					p.set(side, 6, z, "dark_oak_wood");
				}
				p.set(0, 6, z, color + "_concrete");
				p.set(0, 5, z, "soul_lantern[hanging=true]");
			}
			case NEON -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 5, z, "black_concrete");
					p.set(side, 1, z, color + "_concrete");
					p.set(side, 3, z, color + "_concrete");
					p.set(side, 6, z, "sea_lantern");
				}
				for (int x = -2; x <= 2; x++) p.set(x, 6, z, x == 0 ? "sea_lantern" : color + "_stained_glass");
			}
			case COVE -> {
				// Two masts with a rope between them, and a flag nobody wants to see at sea.
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 6, z, "stripped_spruce_log");
					p.set(side, 0, z, "stripped_dark_oak_wood");
					p.set(side, 7, z, "spruce_fence");
					p.set(side, 8, z, "lantern");
					for (int[] c : SIDES) p.add(side + c[0], 5, z + c[1], "spruce_trapdoor[facing=" + facing(c[0], c[1]) + ",open=true]");
				}
				for (int x = -2; x <= 2; x++) {
					p.set(x, 6, z, "stripped_spruce_log[axis=x]");
					if (Math.abs(x) < 2) for (int y = 4; y < 6; y++) p.set(x, y, z, x == 0 && y == 5 ? "white_wool" : "black_wool");
				}
			}
			case COPPER -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 4, z, "waxed_cut_copper");
					p.set(side, 0, z, "bricks");
					p.set(side, 5, z, "waxed_copper_bulb[lit=true]");
					p.set(side, 6, z, "waxed_cut_copper_slab");
					for (int[] c : SIDES) p.add(side + c[0], 0, z + c[1], stairs("brick", facing(-c[0], -c[1])));
				}
				// Half a gear over the way.
				gear(p, 0, 5, z, 3.4, true, true);
				p.set(0, 5, z, color + "_concrete");
			}
			case CANDY -> {
				for (int side : new int[] {-1, 1}) cane(p.atX(side * 3, z), p.atZ(side * 3, z), 5, side < 0 ? "red" : "lime", p.atX(0, z) - p.atX(side, z), p.atZ(0, z) - p.atZ(side, z));
			}
			default -> {
			}
		}
		for (int side : new int[] {-3, 3}) {
			if (is(BedPlan.Theme.CANDY)) continue;
			p.set(side, 2, z + 1, color + "_wall_banner[facing=south]");
			p.set(side, 2, z - 1, color + "_wall_banner[facing=north]");
		}
	}

	/** Whatever makes the island look like somewhere. */
	private void dressed(Place p, int side, String color) {
		int x = p.atX(side * 8, 3), z = p.atZ(side * 8, 3), bx = p.atX(side * 7, -12), bz = p.atZ(side * 7, -12);
		switch (plan.theme) {
			case BLOSSOM -> {
				tree(x, 0, z, "cherry", side < 0 ? 9 : 7.5, side < 0 ? 4.8 : 4, 0.5, 6, 3);
				lanternStone(p.atX(side * 5, 7), p.atZ(side * 5, 7));
				grove(bx, bz);
			}
			case OASIS -> {
				palmTree(x, 0, z, side < 0 ? 9 : 7);
				if (side < 0) {
					column3(p.atX(-6, 6), p.atZ(-6, 6), "cactus", 3);
					s.set(p.atX(-6, 6), 3, p.atZ(-6, 6), "cactus_flower");
				} else for (int i = 0; i < 4; i++) stand(p.atX(5 + i % 2, 5 + i / 2), p.atZ(5 + i % 2, 5 + i / 2), s.pick("decorated_pot", "decorated_pot", "barrel[facing=up]"));
				if (standing(bx, bz)) palmTree(bx, 0, bz, 6);
			}
			case FROST -> {
				if (standing(x, z)) fir(x, 0, z, side < 0 ? 12 : 9, side < 0 ? 3.4 : 2.8, "spruce", true);
				if (standing(bx, bz)) fir(bx, 0, bz, 8, 2.4, "spruce", true);
				if (side > 0) snowman(p, 6, 6, color);
				else spike(p.atX(-6, 7), 0, p.atZ(-6, 7), 5, 1.2, between(0, 6));
			}
			case RUINS -> {
				if (side < 0) tree(x, 0, z, "jungle", 10, 4.8, 0.45, 6, 5, "jungle", "jungle", "oak");
				else {
					boulder(x, 0, z, 1.8, 1.7, (a, b, c) -> mix(a, b, c, "stone", "mossy_cobblestone", "andesite", "moss_block"));
					shrub(p.atX(6, 6), 0, p.atZ(6, 6), 1.3, "azalea", "flowering_azalea", "jungle");
					broken(p.atX(8, 0), p.atZ(8, 0), 3);
				}
				if (standing(bx, bz)) shrub(bx, 0, bz, 1.6, "jungle", "azalea", "flowering_azalea");
			}
			case EMBER -> {
				fungus(x, z, side < 0 ? 8 : 6, side < 0 ? 3 : 2.4);
				claw(p.atX(side * 6, 7), p.atZ(side * 6, 7), 5, p.atX(0, 7), p.atZ(0, 7));
				if (standing(bx, bz)) claw(bx, bz, 7, p.atX(0, -12), p.atZ(0, -12));
			}
			case ENDLESS -> {
				chorus(x, 0, z, side < 0 ? 9 : 7);
				if (side < 0) chorus(p.atX(-6, 7), 0, p.atZ(-6, 7), 4);
				else crystal(p.atX(7, 6), p.atZ(7, 6), 4);
				if (standing(bx, bz)) chorus(bx, 0, bz, 5);
			}
			case CANDY -> {
				if (side < 0) lollipop(x, z, 7, 3, "red_concrete", p.turn % 2 == 0);
				else cottonCandy(x, z, 7, 2.8, "light_blue_wool", "pink_wool");
				gumdrop(p.atX(side * 6, 6), p.atZ(side * 6, 6), s.pick("lime", "yellow", "orange", "magenta"));
				if (standing(bx, bz)) lollipop(bx, bz, 5, 2, side < 0 ? "lime_concrete" : "orange_concrete", p.turn % 2 == 0);
			}
			case PUMPKIN -> {
				bareTree(x, 0, z, side < 0 ? "dark_oak" : "pale_oak", side < 0 ? 9 : 7);
				if (side < 0) for (int i = 0; i < 6; i++) stand(p.atX(-5 - i % 3, 5 + i / 3), p.atZ(-5 - i % 3, 5 + i / 3), chance(0.3) ? "jack_o_lantern[facing=" + facing(-x, -z) + "]" : "pumpkin");
				else {
					// Someone made of straw.
					int hx = p.atX(6, 6), hz = p.atZ(6, 6);
					if (standing(hx, hz)) {
						s.set(hx, 0, hz, "dark_oak_fence");
						s.set(hx, 1, hz, "hay_block");
						s.set(hx, 2, hz, "carved_pumpkin[facing=" + facing(-x, -z) + "]");
						p.add(5, 1, 6, "dark_oak_fence");
						p.add(7, 1, 6, "dark_oak_fence");
					}
				}
				if (standing(bx, bz)) bareTree(bx, 0, bz, "dark_oak", 6);
			}
			case COVE -> {
				palmTree(x, 0, z, side < 0 ? 10 : 8);
				if (side < 0) {
					// What came ashore: a boat with a hole in it.
					for (int a = -2; a <= 2; a++) for (int c = -1; c <= 1; c++) {
						boolean rim = Math.abs(a) == 2 || c != 0;
						if (standing(p.atX(-6 + c, 6 + a), p.atZ(-6 + c, 6 + a)) && !(Math.abs(a) == 2 && c != 0)) p.set(-6 + c, 0, 6 + a, !rim ? "spruce_slab" : a == 1 && c == 1 ? "spruce_slab" : "stripped_dark_oak_wood");
					}
				} else {
					// And where somebody dug.
					stand(p.atX(6, 6), p.atZ(6, 6), "chest[facing=" + facing(-x, -z) + "]");
					stand(p.atX(5, 7), p.atZ(5, 7), "gold_block");
					stand(p.atX(7, 6), p.atZ(7, 6), "barrel[facing=up]");
				}
				if (standing(bx, bz)) palmTree(bx, 0, bz, 7);
			}
			case COPPER -> {
				if (side < 0) {
					tree(x, 0, z, "oak", 7.5, 3.8, 0.55, 5, 0, "oak", "azalea");
					for (int i = 0; i < 4; i++) stand(p.atX(-5 - i % 2, 6 + i / 2), p.atZ(-5 - i % 2, 6 + i / 2), s.pick("barrel[facing=up]", "waxed_copper_block", "piston[facing=up]"));
				} else {
					// A steam engine that puffs along.
					for (int a = 0; a < 3; a++) if (standing(p.atX(7, 3 + a), p.atZ(7, 3 + a))) {
						p.set(7, 0, 3 + a, "waxed_cut_copper");
						p.set(7, 1, 3 + a, a == 2 ? "waxed_copper_grate" : "waxed_copper_block");
						p.add(8, 0, 3 + a, "waxed_exposed_copper_trapdoor[facing=east,open=true]");
					}
					p.add(7, 2, 3, "lightning_rod[facing=up]");
					p.add(7, 2, 5, "campfire");
				}
				if (standing(bx, bz)) chimney(bx, bz, 7);
			}
			case NEON -> {
				neonPalm(x, z, side < 0 ? 9 : 7, side < 0 ? "magenta" : "cyan");
				if (side < 0) {
					// A machine with cold drinks.
					for (int up = 0; up < 2; up++) p.add(-6, up, 6, up == 0 ? "iron_block" : "redstone_lamp[lit=true]");
					p.add(-6, 2, 6, color + "_carpet");
				} else for (int i = 0; i < 3; i++) stand(p.atX(5 + i, 6), p.atZ(5 + i, 6), i == 1 ? "sea_lantern" : "polished_andesite_slab");
				if (standing(bx, bz)) neonPalm(bx, bz, 5, "light_blue");
			}
			default -> {
			}
		}
	}

	private boolean standing(int x, int z) {
		return s.solid(x, -1, z) && s.empty(x, 0, z) && s.empty(x, 1, z);
	}

	private void stand(int x, int z, String block) {
		if (standing(x, z)) s.set(x, 0, z, block);
	}

	private void column3(int x, int z, String block, int high) {
		if (standing(x, z)) s.column(x, 0, high - 1, z, block);
	}

	// Things

	private void lanternStone(int x, int z) {
		if (!standing(x, z)) return;
		s.set(x, 0, z, "polished_andesite");
		s.set(x, 1, z, "stone_brick_wall");
		s.set(x, 2, z, "lantern");
		s.set(x, 3, z, "stone_brick_slab");
	}

	/** A few stalks of bamboo. */
	private void grove(int x, int z) {
		s.around(x, z, -1, 2.2, (a, c, d) -> {
			if (!standing(a, c) || !chance(0.6)) return;
			int tall = 6 + s.random.nextInt(5);
			s.set(a, -1, c, "podzol");
			for (int up = 0; up < tall; up++) s.set(a, up, c, "bamboo[age=1,leaves=" + (up > tall - 3 ? "large" : up > tall - 5 ? "small" : "none") + "]");
		});
	}

	private void snowman(Place p, int px, int pz, String color) {
		int x = p.atX(px, pz), z = p.atZ(px, pz);
		if (!standing(x, z)) return;
		p.set(px, 0, pz, "snow_block");
		p.set(px, 1, pz, "snow_block");
		p.set(px, 2, pz, "carved_pumpkin[facing=west]");
		p.set(px, 3, pz, color + "_carpet");
		for (int side : new int[] {-1, 1}) p.add(px, 1, pz + side, "spruce_fence");
	}

	/** One leaning tooth of ice, clear at the tip and dark inside. */
	private void spike(double x, int y, double z, double tall, double wide, double way) {
		double lean = tall * between(0.04, 0.15);
		for (int up = -1; up <= tall; up++) {
			double t = Math.max(0, up) / tall, w = wide * Math.pow(1 - t, 0.85), cx = x + Math.cos(way) * lean * t * t, cz = z + Math.sin(way) * lean * t * t;
			int fy = y + up;
			if (w < 0.75) s.set((int) Math.round(cx), fy, (int) Math.round(cz), t > 0.93 ? "ice" : "packed_ice");
			else s.around((int) Math.round(cx), (int) Math.round(cz), -1, w + 0.2, (a, c, d) -> s.set(a, fy, c, d < w * 0.45 || s.cloud(a, fy, c, 3, 16) > 0.3 ? "blue_ice" : "packed_ice"));
		}
	}

	/** One old column. Some are still whole. */
	private void broken(int x, int z, int high) {
		if (!standing(x, z)) return;
		s.column(x, 0, high - 1, z, "stone_bricks");
		s.set(x, 0, z, "chiseled_stone_bricks");
		s.set(x, high, z, chance(0.5) ? "mossy_stone_brick_slab" : "mossy_stone_brick_wall");
		for (int[] c : SIDES) if (standing(x + c[0], z + c[1]) && chance(0.7)) s.set(x + c[0], 0, z + c[1], stairs("mossy_stone_brick", facing(-c[0], -c[1])));
	}

	private void fungus(int x, int z, int tall, double wide) {
		limb(new double[][] {{x, -1, z}, {x + between(-0.6, 0.6), tall * 0.5, z + between(-0.6, 0.6)}, {x, tall, z}}, 0.5, 0.5, "crimson_stem");
		for (int up = 0; up < 4; up++) {
			double w = up == 0 ? wide * 1.06 : wide * Math.sqrt(1 - Math.pow(up / 4.2, 2));
			int fy = tall - 1 + up;
			s.around(x, z, up == 0 ? wide - 1 : -1, w, (a, c, d) -> s.add(a, fy, c, chance(0.09) ? "shroomlight" : "nether_wart_block"));
		}
		s.around(x, z, wide - 1, wide + 0.2, (a, c, d) -> {
			if (chance(0.3)) for (int down = 2; down < 3 + s.random.nextInt(3); down++) if (s.empty(a, tall - down, c) && tall - down > 2) s.set(a, tall - down, c, "weeping_vines_plant");
		});
	}

	/** A horn of basalt out of the ground that bends towards a spot, with an ember at its tip. */
	private void claw(double x, double z, double tall, double tx, double tz) {
		if (!s.solid((int) x, -1, (int) z)) return;
		double far = Math.max(1, Math.hypot(tx - x, tz - z)), dx = (tx - x) / far, dz = (tz - z) / far;
		double[] tip = {x + dx * tall * 0.35, tall, z + dz * tall * 0.35};
		limb(new double[][] {{x, -1, z}, {x - dx * tall * 0.12, tall * 0.5, z - dz * tall * 0.12}, tip}, tall > 6 ? 1.3 : 0.9, 0.4, "basalt");
		s.set((int) Math.round(tip[0]), (int) Math.round(tip[1]), (int) Math.round(tip[2]), "magma_block");
	}

	/** A plant from the end, with arms that end in flowers. */
	private void chorus(int x, int y, int z, int tall) {
		java.util.Map<Long, Boolean> cells = new java.util.HashMap<>();
		int up = 0;
		while (up < tall) {
			cells.put(chorusKey(x, up, z), false);
			if (up >= 2 && up < tall - 1 && chance(0.8)) {
				int[] way = SIDES[s.random.nextInt(4)];
				int far = 1 + s.random.nextInt(2), high = 1 + s.random.nextInt(3);
				for (int i = 1; i <= far; i++) cells.put(chorusKey(x + way[0] * i, up, z + way[1] * i), false);
				for (int i = 1; i <= high; i++) cells.put(chorusKey(x + way[0] * far, up + i, z + way[1] * far), i == high);
			}
			up++;
		}
		cells.put(chorusKey(x, tall, z), true);
		for (var cell : cells.entrySet()) {
			int cx = (int) (cell.getKey() >> 40) - 1000, cy = (int) (cell.getKey() >> 20 & 0xFFFFF) - 1000, cz = (int) (cell.getKey() & 0xFFFFF) - 1000;
			if (cell.getValue()) {
				s.set(cx, y + cy, cz, "chorus_flower[age=" + (chance(0.5) ? 5 : 2) + "]");
				continue;
			}
			StringBuilder joined = new StringBuilder("chorus_plant[up=" + cells.containsKey(chorusKey(cx, cy + 1, cz)) + ",down=" + (cy == 0 || cells.containsKey(chorusKey(cx, cy - 1, cz))));
			for (int i = 0; i < 4; i++) joined.append(',').append(NAMES[i]).append('=').append(cells.containsKey(chorusKey(cx + SIDES[i][0], cy, cz + SIDES[i][1])));
			s.set(cx, y + cy, cz, joined.append(']').toString());
		}
	}

	private static long chorusKey(int x, int y, int z) {
		return (long) (x + 1000) << 40 | (long) (y + 1000) << 20 | z + 1000;
	}

	/** A black pillar with a light in a cage on top. */
	private void crystal(int x, int z, int high) {
		if (!s.solid(x, -1, z)) return;
		tower(x, z, high > 7 ? 1.5 : 1, high > 7 ? 1.5 : 1, 0, high - 1, (a, y, c) -> chance(0.12) ? "crying_obsidian" : "obsidian");
		s.set(x, high, z, "bedrock");
		s.set(x, high + 1, z, "pearlescent_froglight");
		for (int[] c : SIDES) for (int up = 0; up < 2; up++) s.set(x + c[0], high + up, z + c[1], "iron_bars");
		s.set(x, high + 2, z, "end_rod[facing=up]");
	}

	private void lollipop(int x, int z, int tall, double wide, String color, boolean across) {
		if (!s.solid(x, -1, z)) return;
		s.column(x, 0, tall, z, "quartz_pillar");
		int reach = (int) Math.ceil(wide);
		double cy = tall + wide * 0.6;
		for (int a = -reach; a <= reach; a++) for (int b = -reach; b <= reach; b++) {
			double d = Math.hypot(a, b);
			if (d > wide + 0.3) continue;
			String block = Math.floorMod((int) Math.floor(Math.atan2(b, a) / Math.TAU * 6 + d * 0.9), 2) == 0 ? color : "white_concrete";
			s.set(x + (across ? a : 0), (int) Math.round(cy + b), z + (across ? 0 : a), block);
		}
	}

	/** A cloud of sugar on a stick. */
	private void cottonCandy(int x, int z, int tall, double wide, String... wool) {
		if (!s.solid(x, -1, z)) return;
		s.column(x, 0, tall, z, "quartz_pillar");
		for (int i = 0; i < 4; i++) {
			double a = i * 2.1, off = i == 0 ? 0 : wide * 0.55;
			s.blob(x + Math.cos(a) * off, tall + (i == 0 ? 1 : between(-0.6, 1.6)), z + Math.sin(a) * off, wide * (i == 0 ? 0.95 : 0.7), wide * (i == 0 ? 0.85 : 0.6), wide * (i == 0 ? 0.95 : 0.7), 0.3, (px, py, pz) -> mix(px, py, pz, wool), false);
		}
	}

	private void gumdrop(int x, int z, String color) {
		if (!s.solid(x, -1, z)) return;
		dome(x, 0, z, 1.6, 2.4, 3, (a, y, c) -> chance(0.15) ? "white_concrete" : color + "_concrete");
	}

	// Between the teams

	/** A little island with a diamond block to stand around. */
	private void diamond(int cx, int cz, int i) {
		double size = 5.2;
		isle(cx - 8, cz - 8, cx + 8, cz + 8, 0, (x, z) -> size + s.noise(x, z, 3, 8) * 1.1 - Math.hypot(x - cx, z - cz), 9);
		s.around(cx, cz, -1, 3.4, (x, z, d) -> {
			int ax = Math.abs(x - cx), az = Math.abs(z - cz);
			s.set(x, -1, z, ax == 0 && az == 0 ? "diamond_block" : d < 1.5 ? "light_blue_terracotta" : d < 2.4 ? kit.trim : path(x, z));
			s.floor(x, z, 0);
		});
		Place p = new Place(cx, 0, cz, lookIn(cx, cz));
		switch (plan.theme) {
			case BLOSSOM -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 5, 0, "red_concrete");
					p.set(side, 0, 0, "polished_blackstone");
				}
				for (int x = -4; x <= 4; x++) {
					p.set(x, 5, 0, "red_concrete");
					p.set(x, 7, 0, "red_concrete");
					p.set(x, 8, 0, Math.abs(x) == 4 ? "polished_blackstone" : "polished_blackstone_slab");
				}
				for (int side : new int[] {-1, 1}) {
					p.set(side * 3, 6, 0, "red_concrete");
					p.set(side * 5, 8, 0, "polished_blackstone_slab[type=top]");
					p.set(side * 2, 4, 0, "lantern[hanging=true]");
				}
				p.set(0, 6, 0, "gold_block");
				tree(p.atX(-3, -3), 0, p.atZ(-3, -3), "cherry", 7.5, 3.4, 0.5, 5, 2);
			}
			case OASIS -> {
				for (int x : new int[] {-3, 3}) for (int z : new int[] {-3, 3}) {
					int high = x == 3 && z == -3 ? 2 : 5;
					if (!s.solid(p.atX(x, z), -1, p.atZ(x, z))) p.set(x, -1, z, "sandstone");
					p.column(x, 0, high, z, "cut_sandstone");
					p.set(x, 0, z, "chiseled_sandstone");
					p.set(x, high + 1, z, high > 3 ? "gold_block" : "sandstone_slab");
				}
				for (int a = -2; a <= 2; a++) {
					p.set(a, 6, 3, a == 0 ? "chiseled_sandstone" : "smooth_sandstone_slab[type=bottom]");
					p.set(-3, 6, a, "smooth_sandstone_slab[type=bottom]");
				}
				palmTree(p.atX(4, -2), 0, p.atZ(4, -2), 7);
			}
			case FROST -> {
				for (int k = 0; k < 6; k++) {
					double a = Math.TAU * k / 6 + 0.5;
					spike(cx + Math.cos(a) * 4, -1, cz + Math.sin(a) * 4, k % 3 == 0 ? 8 : between(3, 5.5), k % 3 == 0 ? 1.3 : 0.9, a);
				}
				s.set(p.atX(-3, 0), 0, p.atZ(-3, 0), "lantern");
				s.set(p.atX(3, 0), 0, p.atZ(3, 0), "lantern");
			}
			case RUINS -> {
				// An arch, half of it fell.
				for (int side : new int[] {-3, 3}) p.box(side, 0, 0, side, 4, 0, (x, y, z) -> y == 0 ? "chiseled_stone_bricks" : mix(p.atX(x, z), y, p.atZ(x, z), "mossy_stone_bricks", "stone_bricks", "mossy_cobblestone"));
				for (int x = -4; x <= 1; x++) p.set(x, 5, 0, x == 0 ? "chiseled_stone_bricks" : "mossy_stone_bricks");
				p.set(-2, 4, 0, under("mossy_stone_brick", "west"));
				p.set(3, 5, 0, "mossy_stone_brick_slab");
				p.set(2, 5, 0, "mossy_stone_brick_slab[type=top]");
				p.set(-3, 6, 0, "mossy_stone_brick_wall");
				p.set(-3, 7, 0, "lantern");
				broken(p.atX(2, 4), p.atZ(2, 4), 2);
				tree(p.atX(-3, -3), 0, p.atZ(-3, -3), "jungle", 7, 3.4, 0.45, 5, 4, "jungle", "jungle", "azalea");
			}
			case EMBER -> {
				for (int k = 0; k < 4; k++) {
					double a = Math.PI / 4 + Math.PI / 2 * k;
					claw(cx + Math.cos(a) * 4.2, cz + Math.sin(a) * 4.2, 7, cx, cz);
				}
			}
			case ENDLESS -> {
				for (int side : new int[] {-3, 3}) {
					p.column(side, 0, 5, 0, "purpur_pillar");
					p.set(side, 6, 0, "purpur_block");
					p.set(side, 7, 0, "end_rod[facing=up]");
					p.set(side - Integer.signum(side), 6, 0, under("purpur", side < 0 ? "west" : "east"));
					p.set(side + Integer.signum(side), 6, 0, "end_rod[facing=" + (side < 0 ? "west" : "east") + "]");
				}
				chorus(p.atX(-3, -3), 0, p.atZ(-3, -3), 6);
				chorus(p.atX(3, 3), 0, p.atZ(3, 3), 3);
			}
			case PUMPKIN -> {
				for (int x : new int[] {-3, 3}) for (int z : new int[] {-3, 3}) {
					if (!s.solid(p.atX(x, z), -1, p.atZ(x, z))) p.set(x, -1, z, "cobbled_deepslate");
					p.set(x, 0, z, "polished_deepslate");
					p.column(x, 1, 3, z, "cobbled_deepslate_wall");
					p.set(x, 4, z, "jack_o_lantern[facing=" + (z > 0 ? "south" : "north") + "]");
				}
				for (int a = -2; a <= 2; a++) for (int side : new int[] {-3, 3}) p.set(a, Math.abs(a) == 2 ? 5 : 4, side, "iron_chain[axis=x]");
				bareTree(p.atX(-4, -1), 0, p.atZ(-4, -1), "dark_oak", 7);
			}
			case COVE -> {
				// A crow's nest on what's left of a mast, and planks that lead there.
				p.column(-3, 0, 9, -3, "stripped_spruce_log");
				for (int a = -2; a <= 2; a++) p.set(-3 + a, 7, -3, Math.abs(a) == 2 ? "spruce_fence" : "stripped_spruce_log[axis=x]");
				for (int a = -2; a <= 1; a++) for (int y = 4; y < 7; y++) if (chance(0.85)) p.set(-3 + a, y, -3 + 1, (a & 1) == 0 ? "white_wool" : "red_wool");
				for (int[] c : SIDES) p.add(-3 + c[0], 9, -3 + c[1], "spruce_slab");
				p.set(-3, 10, -3, "lantern");
				palmTree(p.atX(3, -3), 0, p.atZ(3, -3), 7);
				for (int[] c : new int[][] {{3, 3}, {4, 3}, {3, 4}}) stand(p.atX(c[0], c[1]), p.atZ(c[0], c[1]), s.pick("barrel[facing=up]", "barrel[facing=south]"));
			}
			case COPPER -> {
				for (int sx : new int[] {-3, 3}) for (int sz : new int[] {-3, 3}) {
					if (!s.solid(p.atX(sx, sz), -1, p.atZ(sx, sz))) p.set(sx, -1, sz, "bricks");
					p.column(sx, 0, 4, sz, "waxed_cut_copper");
					p.set(sx, 5, sz, "waxed_copper_bulb[lit=true]");
				}
				gear(p, 0, 6, -3, 4.2, true, false);
			}
			case NEON -> {
				// A ring of light, standing up.
				for (int k = 0; k < 40; k++) {
					double a = Math.TAU * k / 40;
					int up = (int) Math.round(3.2 + Math.sin(a) * 4.4);
					if (up >= 0) p.set((int) Math.round(Math.cos(a) * 4.2), up, 0, k % 5 == 0 ? "sea_lantern" : "light_blue_concrete");
				}
				neonPalm(p.atX(-3, -3), p.atZ(-3, -3), 6, "magenta");
			}
			case CANDY -> {
				for (int k = 0; k < 4; k++) {
					Place q = new Place(cx, 0, cz, k);
					cane(q.atX(-3, -3), q.atZ(-3, -3), 5, k % 2 == 0 ? "red" : "light_blue", q.atX(0, 0) - q.atX(-1, 0), q.atZ(0, 0) - q.atZ(-1, 0));
				}
			}
			default -> {
			}
		}
		// What people look for stays easy to see and to reach.
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 5; y++) if (!String.valueOf(s.get(cx + x, y, cz + z)).startsWith("lantern")) s.clear(cx + x, y, cz + z);
		s.light(cx, 4, cz, 14);
	}

	/** Emeralds, and whatever everybody wants to stand on. */
	private void middle() {
		double size = plan.middle;
		int reach = (int) size + 3;
		isle(-reach, -reach, reach, reach, 0, (x, z) -> size + s.noise(x, z, 5, 4) * 1.6 - Math.hypot(x, z), 17);
		// A round way with an arm towards every team.
		s.disc(size + 2, (x, z, d) -> {
			if (!s.solid(x, -1, z)) return;
			double arm = 9;
			for (Base b : plan.bases) if (x * b.x() + z * b.z() > 0) arm = Math.min(arm, fromLine(x, z, 0, 0, b.x(), b.z()));
			double round = Math.abs(d - (size - 3.2));
			if (arm <= 1.3 + s.noise(x, z, 2.5, 18) * 0.4 || round <= 0.9 + s.noise(x, z, 2.5, 18) * 0.4) s.set(x, -1, z, arm < 0.5 && Math.floorMod((int) Math.round(d), 4) == 0 ? kit.trim : path(x, z));
		});
		switch (plan.theme) {
			case BLOSSOM -> shrine();
			case OASIS -> pyramid();
			case FROST -> glacier();
			case RUINS -> temple();
			case EMBER -> keep();
			case ENDLESS -> city();
			case CANDY -> cake();
			case PUMPKIN -> pumpkin();
			case NEON -> skyscraper();
			case COVE -> wreck();
			case COPPER -> clock();
			default -> {
			}
		}
		for (int[] at : plan.emeralds) {
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 5; y++) s.clear(at[0] + x, y, at[2] + z);
			s.around(at[0], at[2], -1, 2.9, (x, z, d) -> {
				s.set(x, -1, z, d == 0 ? "emerald_block" : d < 1.5 ? "lime_terracotta" : d < 2.3 ? kit.trim : path(x, z));
				s.floor(x, z, 0);
			});
			for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) {
				s.set(at[0] + x, -1, at[2] + z, kit.trim);
				s.set(at[0] + x, 0, at[2] + z, lamp(false));
			}
			s.light(at[0], 4, at[2], 14);
		}
	}

	/** A red gate over every way in, as far as there's room. */
	private void shrine() {
		// The oldest tree there is, in a ring of stone, with lanterns in its branches.
		s.around(0, 0, -1, 4.4, (x, z, d) -> {
			if (d > 3.4) s.set(x, 0, z, Math.floorMod(x + z, 3) == 0 ? "stone_brick_wall" : "stone_brick_slab");
			else {
				s.set(x, 0, z, "moss_block");
				s.floor(x, z, 1);
			}
		});
		tree(0, 1, 0, "cherry", 16, plan.middle - 2.5, 0.42, 9, 5);
		int hung = 0;
		for (int i = 0; i < 80 && hung < 12; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(3, plan.middle - 3));
			for (int y = 6; y < 20; y++) {
				if (!s.empty(at[0], y, at[1])) break;
				if (!String.valueOf(s.get(at[0], y + 1, at[1])).contains("_leaves")) continue;
				if (y < 8) break;
				s.set(at[0], y, at[1], "iron_chain[axis=y]");
				s.set(at[0], y - 1, at[1], "iron_chain[axis=y]");
				s.set(at[0], y - 2, at[1], "lantern[hanging=true]");
				hung++;
				break;
			}
		}
		for (int i = 0; i < 4; i++) {
			Place p = new Place(0, 0, 0, i);
			int z = (int) plan.middle - 1;
			if (!s.solid(p.atX(-3, z), -1, p.atZ(-3, z)) || !s.solid(p.atX(3, z), -1, p.atZ(3, z))) z--;
			boolean room = true;
			for (int[] e : plan.emeralds) if (Math.hypot(e[0] - p.atX(0, z), e[2] - p.atZ(0, z)) < 5) room = false;
			if (!room) continue;
			for (int side : new int[] {-3, 3}) {
				for (int k = 1; k <= 2; k++) p.add(side, -k, z, "stone");
				p.column(side, 0, 6, z, "red_concrete");
				p.set(side, 0, z, "polished_blackstone");
			}
			for (int x = -4; x <= 4; x++) {
				p.set(x, 4, z, "red_concrete");
				p.set(x, 6, z, "red_concrete");
				p.set(x, 7, z, "polished_blackstone");
			}
			for (int side : new int[] {-1, 1}) {
				p.set(side * 5, 7, z, "polished_blackstone");
				p.set(side * 5, 8, z, "polished_blackstone_slab");
				p.set(side * 6, 8, z, "polished_blackstone_slab");
				p.set(side * 2, 3, z, "lantern[hanging=true]");
			}
			p.set(0, 5, z, "gold_block");
		}
		for (int i = 0; i < 6; i++) {
			int[] at = s.polar(Math.TAU * i / 6 + 0.3, plan.middle - 5);
			lanternStone(at[0], at[1]);
		}
	}

	/** Steps on all sides, in layers two blocks high with a stairway up the middle of each side. */
	private int steps(double wide, int layers, Block paint, String cut, String rail) {
		for (int layer = 0; layer < layers; layer++) {
			double half = wide - layer * 1.9;
			int from = layer * 2;
			s.disc(half * 1.5 + 1, (x, z, d) -> {
				double m = Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * 0.78);
				if (m > half + 0.3) return;
				for (int y = from; y < from + 2; y++) s.set(x, y, z, paint.at(x, y, z));
				s.floor(x, z, from + 2);
			});
		}
		int top = layers * 2, foot = (int) Math.floor(wide + 0.3);
		for (int i = 0; i < 4; i++) {
			Place p = new Place(0, 0, 0, i);
			for (int y = 0; y < top; y++) for (int x = -2; x <= 2; x++) {
				// One block further in for every block up.
				int z = foot - y;
				if (z < 1) continue;
				for (int k = 0; k < y; k++) p.add(x, k, z, paint.at(p.atX(x, z), k, p.atZ(x, z)));
				for (int up = y + 1; up < y + 4; up++) if (Math.abs(x) < 2) p.clear(x, up, z);
				p.set(x, y, z, Math.abs(x) == 2 ? rail : stairs(cut, "north"));
				s.floor(p.atX(x, z), p.atZ(x, z), y + 1);
			}
		}
		return top;
	}

	private void pyramid() {
		int layers = (int) Math.round(core * 0.5 + 0.6);
		int top = steps(core, layers, (x, y, z) -> y % 2 == 1 ? (x + z & 1) == 0 ? "chiseled_sandstone" : "cut_sandstone" : mix(x, y, z, "sandstone", "smooth_sandstone", "sandstone"), "smooth_red_sandstone", "red_sandstone_wall");
		// A small temple of gold and blue on top.
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) {
			s.set(x, top - 1, z, "cut_sandstone");
			s.column(x, top, top + 2, z, "cut_sandstone");
		}
		s.set(0, top - 1, 0, "gold_block");
		s.set(0, top, 0, "gold_block");
		s.set(0, top + 1, 0, "lantern");
		s.box(-2, top + 3, -2, 2, top + 3, 2, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == 2 ? "blue_terracotta" : "gold_block");
		s.box(-1, top + 4, -1, 1, top + 4, 1, (x, y, z) -> "blue_concrete");
		s.set(0, top + 5, 0, "gold_block");
		s.set(0, top + 6, 0, "gold_block");
		s.set(0, top + 7, 0, "lightning_rod[facing=up]");
		// Needles of stone and palms around it.
		int made = 0;
		for (int i = 0; i < 24; i++) {
			int[] at = s.polar(Math.TAU * i / 24 + 0.13, plan.middle - 2);
			if (!clear(at[0], at[1])) continue;
			if (made++ % 2 == 0) {
				s.around(at[0], at[1], -1, 1.5, (x, z, d) -> s.set(x, 0, z, d < 0.5 ? "chiseled_sandstone" : "sandstone_slab"));
				s.column(at[0], 0, 6, at[1], "cut_sandstone");
				s.set(at[0], 3, at[1], "blue_terracotta");
				s.set(at[0], 7, at[1], "sandstone_wall");
				s.set(at[0], 8, at[1], "gold_block");
			} else palmTree(at[0], 0, at[1], between(6, 8.5));
			s.take(at[0], at[1], 2.2);
		}
	}

	/** Room for something here: on land, away from the emeralds, the roads and whatever already stands. */
	private boolean clear(int x, int z) {
		if (!s.solid(x, -1, z) || !s.empty(x, 0, z)) return false;
		for (int[] e : plan.emeralds) if (Math.hypot(e[0] - x, e[2] - z) < 4.4) return false;
		for (Base b : plan.bases) if (x * b.x() + z * b.z() > 0 && fromLine(x, z, 0, 0, b.x(), b.z()) < 3) return false;
		return s.free(x, z, 2);
	}

	private void glacier() {
		double big = core * 0.62;
		// Light that shines through the ice.
		s.column(0, 0, 9, 0, "sea_lantern");
		spike(0, 0, 0, 20, Math.min(3.6, big), 0.6);
		int around = 7;
		for (int i = 0; i < around; i++) {
			double a = Math.TAU * i / around + 0.35, far = Math.min(core - 1.2, 2.6 + big * 0.6);
			spike(Math.cos(a) * far, 0, Math.sin(a) * far, i % 2 == 0 ? between(10, 13) : between(5, 8), i % 2 == 0 ? 1.9 : 1.3, a);
		}
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.2, plan.middle - 1.8);
			if (!clear(at[0], at[1])) continue;
			if (i % 3 == 0) fir(at[0], 0, at[1], 7 + s.random.nextInt(4), 2.4, "spruce", true);
			else spike(at[0], 0, at[1], between(3, 6), 1.1, Math.atan2(at[1], at[0]));
			s.take(at[0], at[1], 1.6);
		}
		// Lanterns frozen into the ground around it.
		for (int i = 0; i < 8; i++) {
			int[] at = s.polar(Math.TAU * i / 8, core + 0.6);
			if (standing(at[0], at[1])) s.set(at[0], -1, at[1], "sea_lantern");
		}
	}

	private void temple() {
		Block old = (x, y, z) -> mix(x, y, z, "mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_cobblestone", "mossy_stone_bricks", "stone");
		int layers = (int) Math.round(core * 0.45);
		int top = steps(core, layers, (x, y, z) -> y % 2 == 1 && s.random.nextInt(5) == 0 ? "moss_block" : old.at(x, y, z), "mossy_stone_brick", "mossy_stone_brick_wall");
		// Pillars that carried a roof once.
		for (int[] c : new int[][] {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
			int high = 2 + s.random.nextInt(4);
			s.column(c[0], top, top + high, c[1], "stone_bricks");
			s.set(c[0], top + high + 1, c[1], high > 3 ? "chiseled_stone_bricks" : "mossy_stone_brick_slab");
			if (high > 3) s.set(c[0], top + high + 2, c[1], "lantern");
		}
		// The tree that owns the place now. Its roots run down the steps.
		tree(0, top, 0, "jungle", 14, Math.min(9.5, plan.middle - 3), 0.4, 8, 7, "jungle", "jungle", "oak", "azalea");
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.5, far = core + 0.4;
			for (double out = 0.8; out <= far; out += 0.4) {
				int x = (int) Math.round(Math.cos(a + out * 0.05) * out), z = (int) Math.round(Math.sin(a + out * 0.05) * out), y = s.floor(x, z);
				if (Math.min(Math.abs(x), Math.abs(z)) <= 1 && Math.max(Math.abs(x), Math.abs(z)) > 1) continue;
				if (s.empty(x, y, z)) s.set(x, y, z, "jungle_wood");
			}
		}
		for (int i = 0; i < 20; i++) {
			int[] at = s.polar(Math.TAU * i / 20 + 0.1, plan.middle - 2);
			if (!clear(at[0], at[1])) continue;
			if (i % 3 == 0) broken(at[0], at[1], 2 + s.random.nextInt(4));
			else if (i % 3 == 1) shrub(at[0], 0, at[1], 1.4, "azalea", "flowering_azalea", "jungle");
			else boulder(at[0], 0, at[1], 1.4, 1.3, (a, b, c) -> mix(a, b, c, "stone", "mossy_cobblestone", "moss_block"));
			s.take(at[0], at[1], 1.6);
		}
	}

	/** A round tower, open below on all four sides, with embers in its walls and horns around it. */
	private void keep() {
		Block brick = (x, y, z) -> mix(x, y, z, "polished_blackstone_bricks", "blackstone", "cracked_polished_blackstone_bricks", "polished_blackstone_bricks", "gilded_blackstone");
		double wide = Math.min(4.4, core - 0.4);
		int floor = 6, high = 14;
		s.around(0, 0, -1, wide + 0.9, (x, z, d) -> {
			s.set(x, -1, z, d < 1.5 ? "magma_block" : d < 2.4 ? "chiseled_polished_blackstone" : "polished_blackstone_bricks");
			if (d < 1.5) s.set(x, 0, z, d < 0.5 ? "lodestone" : "polished_blackstone_slab");
		});
		tube(0, 0, wide + 0.3, 1.3, 0, high, (x, y, z) -> {
			int along = Math.min(Math.abs(x), Math.abs(z));
			if (y < 4 && along <= 1 || y == 4 && along == 0) return null;
			if (y == floor || y == high) return "red_nether_bricks";
			if (y > floor + 1 && y < high - 2 && along == 0) return "shroomlight";
			return brick.at(x, y, z);
		});
		s.disc(wide - 0.5, (x, z, d) -> {
			s.set(x, floor, z, d < 1.4 ? "orange_stained_glass" : "polished_blackstone_bricks");
			s.set(x, high, z, "polished_blackstone_bricks");
		});
		s.set(0, floor + 1, 0, "shroomlight");
		for (int[] c : SIDES) for (int y = floor + 2; y < high - 2; y++) {
			int x = (int) Math.round(c[0] * (wide + 1)), z = (int) Math.round(c[1] * (wide + 1));
			s.add(x, y, z, "iron_bars");
		}
		// A crown that hangs over, and a roof with a fire on its tip.
		s.around(0, 0, wide - 0.4, wide + 1.4, (x, z, d) -> {
			s.add(x, high, z, "polished_blackstone_brick_stairs[half=top,facing=" + facing(-x, -z) + "]");
			s.set(x, high + 1, z, (x + z & 1) == 0 ? "polished_blackstone_bricks" : "polished_blackstone_brick_wall");
		});
		spire(0, high + 1, 0, wide - 0.6, 7, (x, y, z) -> "red_nether_bricks", null);
		s.set(0, high + 8, 0, "netherrack");
		s.set(0, high + 9, 0, "fire");
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.12, plan.middle - 2);
			if (!clear(at[0], at[1])) continue;
			if (i % 4 == 1) fungus(at[0], at[1], 5 + s.random.nextInt(3), 2.3);
			else claw(at[0], at[1], between(6, 10), 0, 0);
			s.take(at[0], at[1], 1.6);
		}
	}

	/** A tower out of an end city, with floors that stick out, and black pillars around it. */
	private void city() {
		Place p = new Place(0, 0, 0, 0);
		int half = core > 6 ? 3 : 2, y = 0;
		for (int storey = 0; storey < 3; storey++) {
			int w = half - (storey == 2 ? 1 : 0), tall = storey == 0 ? 5 : 4, fy = y;
			boolean open = storey == 0;
			s.box(-w, y, -w, w, y + tall - 1, w, (x, b, z) -> {
				int ax = Math.abs(x), az = Math.abs(z);
				if (ax != w && az != w) return null;
				if (ax == w && az == w) return "purpur_pillar";
				int along = Math.min(ax, az), up = b - fy;
				if (open) return along <= w - 1 && up < 4 ? along == w - 1 && up == 3 ? "purpur_block" : null : "purpur_block";
				return up == 0 || up == tall - 1 ? "purpur_block" : along == 0 ? "magenta_stained_glass" : "end_stone_bricks";
			});
			y += tall;
			flared(p, 0, 0, w + (storey == 1 ? 1 : 0), w + (storey == 1 ? 1 : 0), y, "magenta");
			for (int[] c : SIDES) if (storey > 0) s.set(c[0] * (w + 1), y - 2, c[1] * (w + 1), "magenta_wall_banner[facing=" + facing(c[0], c[1]) + "]");
			y++;
		}
		s.set(0, y, 0, "purpur_pillar");
		s.set(0, y + 1, 0, "purpur_pillar");
		s.set(0, y + 2, 0, "pearlescent_froglight");
		s.set(0, y + 3, 0, "end_rod[facing=up]");
		s.set(0, -1, 0, "crying_obsidian");
		s.set(0, 4, 0, "end_rod[facing=down]");
		int made = 0;
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.12, plan.middle - 2.2);
			if (!clear(at[0], at[1])) continue;
			if (made++ % 2 == 0) crystal(at[0], at[1], 8 + s.random.nextInt(6));
			else chorus(at[0], 0, at[1], 5 + s.random.nextInt(4));
			s.take(at[0], at[1], 1.6);
		}
	}

	/** Three layers with icing that runs down, strawberries, candles, and steps up on four sides. */
	private void cake() {
		double wide = core + 0.3;
		int layers = 3, tall = 4;
		for (int layer = 0; layer < layers; layer++) {
			double w = wide - layer * (wide / 3.4);
			int from = layer * tall;
			String icing = layer == 1 ? "white_concrete" : "pink_concrete", cake = layer == 1 ? "pink_terracotta" : "brown_terracotta";
			s.disc(w, (x, z, d) -> {
				boolean rim = d > w - 1;
				int drip = (int) Math.round(1.3 + Math.sin(Math.atan2(z, x) * Math.round(w * 1.7)) * 1.1);
				for (int y = from; y < from + tall; y++) s.set(x, y, z, y == from + tall - 1 || rim && y >= from + tall - 1 - drip ? icing : y == from + 1 ? "white_concrete" : cake);
				s.floor(x, z, from + tall);
			});
			// Cream along the foot and berries on the rim.
			int spots = (int) Math.round(w * 2.6);
			for (int i = 0; i < spots; i++) {
				int[] at = s.polar(Math.TAU * i / spots, w - 0.7);
				if (Math.min(Math.abs(at[0]), Math.abs(at[1])) <= 1) continue;
				s.set(at[0], from + tall, at[1], i % 2 == 0 ? "red_concrete" : "smooth_quartz_slab");
			}
		}
		int top = layers * tall;
		for (int[] c : new int[][] {{0, 0}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
			String color = c[0] == 0 ? "light_blue" : s.pick("yellow", "lime", "magenta", "orange");
			int high = c[0] == 0 ? 4 : 2;
			for (int up = 0; up < high; up++) s.set(c[0], top + up, c[1], up % 2 == 0 ? color + "_concrete" : "white_concrete");
			s.set(c[0], top + high, c[1], "shroomlight");
			s.set(c[0], top + high + 1, c[1], color + "_candle[candles=1,lit=true]");
		}
		// Wafers to climb, so nobody needs blocks.
		for (int i = 0; i < 4; i++) {
			Place p = new Place(0, 0, 0, i);
			int foot = (int) Math.floor(wide) + 1;
			for (int up = 0; up < tall * 2; up++) {
				double w = up < tall ? wide : wide - wide / 3.4;
				int z = up < tall ? foot + tall - 1 - up - (tall - 1) : (int) Math.floor(w) + tall - up;
				if (up < tall) z = foot - up;
				else z = Math.min(foot - tall, (int) Math.floor(w)) - (up - tall);
				if (z < 1) break;
				for (int x = -1; x <= 1; x++) {
					for (int k = up < tall ? 0 : tall; k < up; k++) p.set(x, k, z, "honeycomb_block");
					for (int k = up + 1; k < up + 4; k++) p.clear(x, k, z);
					p.set(x, up, z, "smooth_quartz_stairs[facing=north]");
					s.floor(p.atX(x, z), p.atZ(x, z), up + 1);
				}
			}
		}
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.12, plan.middle - 2);
			if (!clear(at[0], at[1])) continue;
			switch (i % 4) {
				case 0 -> lollipop(at[0], at[1], 6, 2.4, s.pick("red_concrete", "lime_concrete", "light_blue_concrete", "orange_concrete"), chance(0.5));
				case 1 -> gumdrop(at[0], at[1], s.pick("yellow", "magenta", "lime", "orange"));
				case 2 -> cottonCandy(at[0], at[1], 5, 2.1, "pink_wool", "magenta_wool");
				default -> cane(at[0], at[1], 4, "red", Integer.signum(-at[0]), 0);
			}
			s.take(at[0], at[1], 1.8);
		}
	}

	/** A pumpkin as big as a house. Its mouth is the door, on every side, and there's a way up inside. */
	private void pumpkin() {
		double wide = Math.min(7.2, core + 0.2), high = wide * 0.74, up = high - 0.6;
		int top = (int) Math.round(up + high);
		for (int x = (int) -wide - 2; x <= wide + 2; x++) for (int z = (int) -wide - 2; z <= wide + 2; z++) for (int y = 0; y <= top; y++) {
			double a = Math.atan2(z, x), d = Math.hypot(x, z), rib = 1 - 0.07 * Math.abs(Math.sin(a * 5)), flat = Math.sqrt(Math.max(0, 1 - Math.pow((y - up) / high, 2)));
			double w = wide * rib * Math.pow(flat, 0.75) - Math.max(0, 1.6 - d * 0.5) * (y > up ? 0.6 : 0);
			if (d > w) continue;
			boolean skin = d > w - 1.25 || y >= top - 1;
			if (y == 0 && d < wide - 1) s.set(x, -1, z, (x + z & 1) == 0 ? "dark_oak_planks" : "spruce_planks");
			s.set(x, y, z, skin ? Math.abs(Math.sin(a * 5)) > 0.9 ? "orange_terracotta" : mix(x, y, z, "orange_concrete", "orange_wool", "orange_concrete") : null);
			if (!skin) s.clear(x, y, z);
		}
		// Two eyes and a mouth with teeth, cut out on four sides.
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			int far = (int) wide + 1;
			for (int out = 2; out <= far; out++) for (int x = -3; x <= 3; x++) for (int y = 0; y < 3; y++) if (Math.abs(x) <= 2 || y == 2) if (!(y == 2 && Math.abs(x) == 1)) p.clear(x, y, out);
			for (int out = (int) wide - 3; out <= far; out++) {
				for (int side : new int[] {-1, 1}) for (int y = 5; y <= 6; y++) for (int x = 1; x <= 3 - (y - 5); x++) if (!p.empty(side * x, y, out)) p.set(side * x, y, out, "shroomlight");
				if (!p.empty(0, 4, out)) p.set(0, 4, out, "shroomlight");
			}
		}
		// A floor inside, and vines and a ladder to it and out on top.
		int mid = 4;
		s.disc(wide - 1.6, (x, z, d) -> {
			if (s.empty(x, mid, z) && !(x == 0 && z == 0)) s.set(x, mid, z, "dark_oak_planks");
		});
		for (int y = 0; y <= top + 1; y++) {
			s.set(0, y, 0, "dark_oak_log");
			s.set(1, y, 0, "ladder[facing=east]");
			if (y > mid) s.clear(2, y, 0);
		}
		s.clear(2, mid, 0);
		// The stem.
		limb(new double[][] {{0, top, 0}, {0.4, top + 2, 0.3}, {2, top + 3.6, 1}}, 1.05, 0.5, "dark_oak_wood");
		s.set(1, top, 0, "ladder[facing=east]");
		s.clear(1, top + 1, 0);
		s.clear(2, top, 0);
		for (int[] c : SIDES) s.set(c[0] * 3, 3, c[1] * 3, "soul_lantern[hanging=true]");
		s.light(0, 6, 3, 13);
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.12, plan.middle - 2);
			if (!clear(at[0], at[1])) continue;
			switch (i % 4) {
				case 0, 2 -> bareTree(at[0], 0, at[1], i % 8 == 0 ? "pale_oak" : "dark_oak", between(5, 8));
				case 1 -> {
					s.set(at[0], 0, at[1], "jack_o_lantern[facing=" + facing(-at[0], -at[1]) + "]");
					stand(at[0] + 1, at[1], "pumpkin");
				}
				default -> {
					s.set(at[0], 0, at[1], "stone_bricks");
					s.set(at[0], 1, at[1], "stone_brick_wall");
				}
			}
			s.take(at[0], at[1], 1.6);
		}
	}

	/** A trunk and long leaves made of light. */
	private void neonPalm(int x, int z, int tall, String color) {
		if (!s.solid(x, -1, z)) return;
		double way = between(0, Math.TAU);
		int tx = (int) Math.round(x + Math.cos(way) * tall * 0.2), tz = (int) Math.round(z + Math.sin(way) * tall * 0.2);
		limb(new double[][] {{x, -1, z}, {x + (tx - x) * 0.2, tall * 0.5, z + (tz - z) * 0.2}, {tx, tall, tz}}, 0.5, 0.5, "white_concrete");
		s.set(tx, tall + 1, tz, "sea_lantern");
		for (int i = 0; i < 6; i++) {
			double a = way + Math.TAU * i / 6;
			for (double t = 0.2; t <= 1; t += 0.12) s.add((int) Math.round(tx + Math.cos(a) * 3.6 * t), (int) Math.round(tall + 1 + Math.sin(t * 2.5) * 1.3 - t * t * 2.8), (int) Math.round(tz + Math.sin(a) * 3.6 * t), color + "_stained_glass");
		}
	}

	/** A wheel with teeth, standing up or lying down. Half of one only shows its upper part. */
	private void gear(Place p, int cx, int y, int z, double wide, boolean up, boolean half) {
		int reach = (int) Math.ceil(wide) + 1, teeth = wide > 4 ? 10 : 8;
		for (int a = -reach; a <= reach; a++) for (int b = half ? 0 : -reach; b <= reach; b++) {
			double d = Math.hypot(a, b), turn = Math.atan2(b, a) / Math.TAU * teeth;
			boolean tooth = Math.abs(turn - Math.round(turn)) < 0.27;
			if (d > wide + (tooth ? 0.9 : 0) || d < wide - 1.2 && !(Math.abs(a) < 0.5 || Math.abs(b) < 0.5) && d > 0.5) continue;
			String block = d < 0.5 ? "gold_block" : d > wide - 0.1 ? "waxed_weathered_cut_copper" : d < wide - 1.2 ? "waxed_cut_copper" : "waxed_copper_block";
			if (up) p.set(cx + a, y + b, z, block);
			else p.set(cx + a, y, z + b, block);
		}
	}

	private void chimney(int x, int z, int tall) {
		if (!s.solid(x, -1, z)) return;
		for (int y = 0; y < tall; y++) s.set(x, y, z, "bricks");
		s.set(x, tall, z, "brick_wall");
		s.set(x, tall + 1, z, "campfire");
	}

	/** A hut out of old planks, with a crooked roof and half a boat over the door. */
	private void shack(Place p, String color) {
		Block old = (x, y, z) -> mix(x, y, z, "spruce_planks", "stripped_spruce_wood", "oak_planks", "spruce_planks");
		hall(p, color, 5, (x, y, z) -> y == 0 ? "stripped_dark_oak_wood" : y == 4 ? "stripped_spruce_wood" : old.at(x, y, z), "spruce_log", "dark_oak");
		windows(p, color, 1);
		roof(p, -4, -13, 4, -7, 5, 1, "dark_oak", "spruce", (x, y, z) -> x == 0 && y == 7 ? "yellow_stained_glass" : y == 5 ? color + "_terracotta" : old.at(p.atX(x, z), y, p.atZ(x, z)));
		// A few boards came off, and somebody nailed others over it.
		for (int i = 0; i < 9; i++) p.set(s.random.nextInt(9) - 4, 6 + s.random.nextInt(3), -13 + s.random.nextInt(7), "oak_planks");
		// A lookout at the back.
		p.column(5, 0, 13, -12, "stripped_spruce_log");
		for (int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
			p.set(5 + c[0], 11, -12 + c[1], "spruce_slab[type=top]");
			p.set(5 + c[0], 12, -12 + c[1], "spruce_fence");
		}
		for (int a = 1; a <= 4; a++) for (int y = 14; y <= 15; y++) p.set(5 + a, y, -12, a == 2 && y == 15 ? "white_wool" : "black_wool");
		p.column(5, 14, 15, -12, "spruce_fence");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 5, 0, -6, "barrel[facing=up]");
			p.set(side * 5, 1, -6, side < 0 ? "lantern" : "barrel[facing=south]");
		}
		banners(p, color, 3);
	}

	/** A workshop of brick, with a green roof, a wheel on the wall and pipes that lead nowhere. */
	private void works(Place p, String color) {
		Block brick = (x, y, z) -> "bricks";
		hall(p, color, 5, (x, y, z) -> y == 0 ? "polished_andesite" : y == 4 ? "waxed_cut_copper" : brick.at(x, y, z), "tuff_bricks", "brick");
		windows(p, color, 1);
		roof(p, -4, -13, 4, -7, 5, 1, "waxed_oxidized_cut_copper", "dark_oak", (x, y, z) -> x == 0 && y == 7 ? "waxed_copper_bulb[lit=true]" : y == 5 ? color + "_terracotta" : brick.at(p.atX(x, z), y, p.atZ(x, z)));
		for (int side : new int[] {-1, 1}) {
			// Boilers, with a pipe to the roof.
			p.box(side * 5, 0, -12, side * 5, 3, -10, (x, y, z) -> y == 3 ? "waxed_cut_copper_slab" : z == -11 && y == 1 ? "waxed_copper_grate" : "waxed_exposed_copper");
			p.column(side * 5, 3, 7, -11, "waxed_copper_block");
			p.set(side * 4, 7, -11, "waxed_copper_block");
			p.set(side * 3, 4, -6, "lantern[hanging=true]");
		}
		p.column(3, 8, 12, -12, "bricks");
		p.set(3, 13, -12, "campfire");
		p.column(-3, 8, 10, -12, "bricks");
		p.set(-3, 11, -12, "campfire");
		gear(p, 0, 7, -5, 3.2, true, false);
		p.set(0, 7, -5, color + "_concrete");
		banners(p, color, 2);
	}

	/** A ship that ran onto the rocks a long time ago, with its cargo all over the beach. */
	private void wreck() {
		int length = (int) Math.clamp(Math.round(core) + 2, 7, 12);
		new Ship(this, new Place(0, 0, 0, s.random.nextInt(2)), new Ship.Look("spruce", "dark_oak", "dark_oak", "spruce", "dark_oak", "white", "light_gray", "black"), length, Math.max(2, length / 3), 4, true).draw();
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.1, plan.middle - 2.2 - i % 2);
			if (!clear(at[0], at[1])) continue;
			switch (i % 5) {
				case 0 -> palmTree(at[0], 0, at[1], between(6, 9));
				case 1 -> {
					s.set(at[0], 0, at[1], "barrel[facing=up]");
					stand(at[0] + 1, at[1], s.pick("barrel[facing=south]", "gold_block"));
				}
				case 2 -> boulder(at[0], 0, at[1], 1.5, 1.3, (x, y, z) -> mix(x, y, z, "stone", "andesite", "mossy_cobblestone"));
				case 3 -> {
					// A rib of the ship that came off.
					s.column(at[0], 0, 2, at[1], "stripped_dark_oak_log");
					s.set(at[0], 3, at[1], "dark_oak_fence");
				}
				default -> stand(at[0], at[1], "spruce_slab");
			}
			s.take(at[0], at[1], 1.6);
		}
	}

	/** A tower with a clock on every side, and wheels as tall as a house around it. */
	private void clock() {
		int half = core > 6 ? 3 : 2, tall = 15;
		s.box(-half, 0, -half, half, tall, half, (x, y, z) -> {
			int ax = Math.abs(x), az = Math.abs(z), along = ax == half ? az : ax;
			if (ax != half && az != half) return y == 0 || y == 7 ? "polished_andesite" : null;
			if (ax == half && az == half) return y % 5 == 4 ? "waxed_copper_block" : "tuff_bricks";
			if (y > 0 && y < 4 && along <= 1) return y == 3 ? "waxed_copper_grate" : null;
			return y == 0 ? "polished_andesite" : y == 7 || y == tall ? "waxed_cut_copper" : "bricks";
		});
		s.floor(0, 0, 1);
		// A way up inside, to the floor behind the clocks, and one more to the roof.
		for (int y = 1; y <= tall; y++) {
			s.set(-half + 1, y, 0, "ladder[facing=east]");
			s.set(-half, y, 0, y < 4 ? "bricks" : s.get(-half, y, 0));
		}
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			int out = half + 1;
			for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
				double d = Math.hypot(a, b);
				if (d > 3.3 || Math.abs(a) > half) continue;
				p.set(a, 11 + b, out, d > 2.6 ? "waxed_copper_block" : a == 0 && b >= 0 || b == 0 && a > 0 && a < 2 ? "black_concrete" : d > 2.1 && (a == 0 || b == 0) ? "gold_block" : "smooth_quartz");
			}
			// Steps up to every door.
			for (int a = -1; a <= 1; a++) p.set(a, 0, out, stairs("brick", "north"));
		}
		// A roof that comes to a point.
		for (int up = 0; up <= half + 1; up++) {
			int w = half + 1 - up;
			for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
				int ax = Math.abs(x), az = Math.abs(z);
				if (Math.max(ax, az) != w) continue;
				for (int k = 0; k < 2; k++) s.set(x, tall + 1 + up * 2 + k, z, k == 1 && w > 0 && ax != az ? "waxed_oxidized_cut_copper_stairs[facing=" + (az == w ? z > 0 ? "north" : "south" : x > 0 ? "west" : "east") + "]" : "waxed_oxidized_cut_copper");
			}
		}
		int top = tall + 1 + (half + 2) * 2;
		s.set(0, top, 0, "gold_block");
		s.set(0, top + 1, 0, "lightning_rod[facing=up]");
		for (int i = 0; i < 4; i++) {
			Place p = new Place(0, 0, 0, i);
			int far = (int) Math.round(plan.middle - 4);
			if (far - half < 4 || !clear(p.atX(far - 2, far - 2), p.atZ(far - 2, far - 2))) continue;
			if (i % 2 == 0) gear(p, far - 2, 1, far - 3, 3.4, true, false);
			else chimney(p.atX(far - 2, far - 2), p.atZ(far - 2, far - 2), 9);
		}
		for (int i = 0; i < 24; i++) {
			int[] at = s.polar(Math.TAU * i / 24 + 0.1, plan.middle - 2.2);
			if (!clear(at[0], at[1])) continue;
			switch (i % 4) {
				case 0 -> tree(at[0], 0, at[1], "oak", between(5.5, 7.5), 3.2, 0.6, 4, 0, "oak", "azalea");
				case 1 -> {
					s.column(at[0], 0, 2, at[1], "waxed_cut_copper");
					s.set(at[0], 3, at[1], "waxed_copper_bulb[lit=true]");
				}
				case 2 -> {
					s.set(at[0], 0, at[1], "piston[facing=up]");
					stand(at[0] + 1, at[1], "barrel[facing=up]");
				}
				default -> shrub(at[0], 0, at[1], 1.4, "azalea", "flowering_azalea");
			}
			s.take(at[0], at[1], 1.6);
		}
		s.light(0, 9, 0, 14);
		s.light(0, 3, 0, 14);
	}

	/** A tower that gets thinner twice, with signs, terraces to stand on, and pads that throw you up. */
	private void skyscraper() {
		int half = Math.max(3, Math.min(6, (int) core - 1)), y = 0;
		String[] lines = {"cyan_concrete", "magenta_concrete", "light_blue_concrete"};
		for (int part = 0; part < 3; part++) {
			int w = half - part * (half > 4 ? 2 : 1), tall = part == 0 ? 6 : 5, from = y, k = part;
			if (w < 1) break;
			s.box(-w, y, -w, w, y + tall, w, (x, b, z) -> {
				int ax = Math.abs(x), az = Math.abs(z), up = b - from;
				if (up == tall) return ax == w || az == w ? lines[k] : "gray_concrete";
				if (ax != w && az != w) return null;
				if (ax == w && az == w) return up % 2 == 0 ? lines[k] : "black_concrete";
				int along = ax == w ? az : ax;
				// Doors on every side, and windows above.
				if (up < 3 && along <= 1) return null;
				return up == 0 ? "black_concrete" : along % 2 == 1 ? "black_concrete" : up % 3 == 2 ? "sea_lantern" : "light_blue_stained_glass";
			});
			// Bouncy pads on the corners of every terrace, and a hole inside for a ladder.
			if (part > 0) for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
				int out = w + 1;
				if (out <= half - (part - 1) * (half > 4 ? 2 : 1)) s.set(sx * out, y - 1, sz * out, "slime_block");
			}
			for (int b = y; b <= y + tall; b++) {
				s.set(0, b, 0, "iron_block");
				s.set(0, b, 1, "ladder[facing=south]");
				if (b == y + tall && w > 1) s.clear(0, b, 2);
			}
			y += tall + 1;
		}
		s.clear(0, y, 1);
		// Its floor glows, and a mast blinks on top.
		s.box(-half, -1, -half, half, -1, half, (x, b, z) -> (x & 1) == 0 && (z & 1) == 0 ? "sea_lantern" : "black_concrete");
		for (int up = 0; up < 5; up++) s.set(0, y + up, 0, up == 4 ? "redstone_lamp[lit=true]" : "iron_bars");
		// Signs on two sides.
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			String color = turn % 2 == 0 ? "magenta" : "cyan";
			for (int b = 4; b < 10; b++) for (int x = 0; x < 2; x++) if (half > 3) p.set(half - 1 + x, b, half + 1, b == 4 || b == 9 ? "black_concrete" : (b + x & 1) == 0 ? color + "_concrete" : "sea_lantern");
		}
		s.light(2, 2, 2, 13);
		for (int i = 0; i < 26; i++) {
			int[] at = s.polar(Math.TAU * i / 26 + 0.12, plan.middle - 2.2);
			if (!clear(at[0], at[1])) continue;
			if (i % 3 == 0) neonPalm(at[0], at[1], 5 + s.random.nextInt(4), s.pick("magenta", "cyan", "light_blue"));
			else {
				int high = 3 + s.random.nextInt(5);
				String color = s.pick("magenta", "cyan", "light_blue", "purple");
				for (int b = 0; b < high; b++) s.set(at[0], b, at[1], b % 3 == 2 ? color + "_concrete" : "black_concrete");
				s.set(at[0], high, at[1], "sea_lantern");
			}
			s.take(at[0], at[1], 1.6);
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
			case PUMPKIN -> "dark_oak";
			case NEON -> "warped";
			case COVE -> "spruce";
			case COPPER -> "oak";
			default -> "oak";
		};
		for (Base b : plan.bases) {
			int[] from = b.at(0, BedPlan.FRONT - 1);
			double far = Math.hypot(from[0], from[1]), stop = plan.middle - 1;
			hangingBridge(from[0], 0, from[1], from[0] / far * stop, 0, from[1] / far * stop, 1, 1, wood, false);
		}
	}

	private void plants() {
		s.disc(r, (x, z, d) -> {
			if (s.floor(x, z) != 0 || !s.empty(x, 0, z) || !s.solid(x, -1, z)) return;
			String ground = Sketch.name(s.get(x, -1, z));
			if (!ground.equals(kit.top) && !java.util.List.of(kit.mixed).contains(ground)) return;
			// Not where people build around their bed or stand waiting for iron.
			for (Base b : plan.bases) if (Math.hypot(x - b.x(), z - b.z()) < 3) return;
			double thick = 0.36 * (1 + s.noise(x, z, 5, 33));
			if (is(BedPlan.Theme.CANDY)) {
				if (chance(0.12)) s.set(x, 0, z, s.pick("white_carpet", "red_candle[candles=1]", "yellow_candle[candles=2]", "lime_candle[candles=1]", "light_blue_candle[candles=3]", "magenta_carpet"));
				return;
			}
			if (kit.plants.length == 0 || !chance(is(BedPlan.Theme.COVE) ? thick * 0.45 : thick) || is(BedPlan.Theme.COVE) && !ground.equals("sand")) return;
			String plant = s.pick(kit.plants);
			if (plant.equals("cactus_flower") || is(BedPlan.Theme.EMBER) && !ground.equals("crimson_nylium")) return;
			if (plant.equals("tall_grass") || plant.equals("large_fern")) s.tall(x, 0, z, plant);
			else if (plant.startsWith("pink_petals")) s.set(x, 0, z, plant.replace("]", ",facing=" + s.pick(NAMES) + "]"));
			else s.set(x, 0, z, plant);
		});
	}

	/** Whatever hangs from the edges and from below. */
	private void edges() {
		s.disc(r + 2, (x, z, d) -> {
			if (s.solid(x, -1, z) && s.floor(x, z) >= 0) {
				int low = -1;
				while (low > -24 && s.solid(x, low - 1, z)) low--;
				if (low > -3 || !s.empty(x, low - 1, z) || !chance(0.12)) return;
				int far = 1 + s.random.nextInt(4);
				for (int i = 1; i <= far && low - i > -25; i++) {
					String block = switch (plan.theme) {
						case OASIS -> i < 3 ? "sandstone_wall" : null;
						case FROST -> "ice";
						case EMBER -> "weeping_vines_plant";
						case ENDLESS -> i == 1 ? "end_rod[facing=down]" : null;
						case CANDY -> i < 3 ? "white_concrete" : null;
						case COVE -> i < 3 ? "sandstone_wall" : null;
						case COPPER -> i < 4 ? "iron_chain" : i == 4 ? "lantern[hanging=true]" : null;
						case NEON -> i < 4 ? "iron_chain" : i == 4 ? "lantern[hanging=true]" : null;
						case RUINS -> "cave_vines_plant[berries=" + chance(0.4) + "]";
						default -> i == 1 ? "hanging_roots" : null;
					};
					if (block != null) s.set(x, low - i, z, block);
				}
				return;
			}
			if (!is(BedPlan.Theme.BLOSSOM) && !is(BedPlan.Theme.RUINS) || !chance(is(BedPlan.Theme.RUINS) ? 0.5 : 0.28)) return;
			for (int i = 0; i < 4; i++) {
				if (!s.solid(x + SIDES[i][0], -2, z + SIDES[i][1])) continue;
				int far = 1 + s.random.nextInt(is(BedPlan.Theme.RUINS) ? 8 : 5);
				for (int k = 0; k < far && s.empty(x, -1 - k, z); k++) s.set(x, -1 - k, z, "vine[" + NAMES[i] + "=true]");
				return;
			}
		});
	}

	/** Nobody sees where it comes from, but no corner is too dark to fight in. */
	private void lights() {
		int bright = is(BedPlan.Theme.EMBER) || is(BedPlan.Theme.ENDLESS) || is(BedPlan.Theme.PUMPKIN) || is(BedPlan.Theme.NEON) ? 13 : 10;
		for (int x = -r; x <= r; x += 5) for (int z = -r; z <= r; z += 5) if (s.solid(x, -1, z) && s.floor(x, z) == 0) s.light(x, 3, z, bright);
	}

	/** Water, or lava, that comes out of the rock under every island and falls until nobody sees it any more. */
	private void falls() {
		if (is(BedPlan.Theme.ENDLESS) || is(BedPlan.Theme.OASIS) || is(BedPlan.Theme.NEON)) return;
		String fluid = is(BedPlan.Theme.EMBER) ? "lava" : "water";
		if (is(BedPlan.Theme.FROST) || is(BedPlan.Theme.CANDY)) fluid = is(BedPlan.Theme.FROST) ? "packed_ice" : "brown_concrete";
		for (Base b : plan.bases) for (int side : new int[] {-1, 1}) {
			int[] at = b.at(side * 7, 1), out = b.at(side * 8, 1);
			fall(at, out[0] - at[0], out[1] - at[1], fluid);
		}
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i;
			int[] at = s.polar(a, plan.middle - 4);
			fall(at, i == 0 || i == 3 ? 1 : -1, 0, fluid);
		}
	}

	private void fall(int[] at, int dx, int dz, String fluid) {
		int x = at[0], z = at[1], y = -4;
		for (int i = 0; i < 14 && s.solid(x, y, z); i++) {
			x += dx;
			z += dz;
		}
		boolean wet = fluid.equals("water") || fluid.equals("lava");
		int wide = wet ? 1 : 0, far = wet ? 16 : 6 + s.random.nextInt(5);
		for (int side = -wide; side <= wide; side++) {
			int px = x + (dz != 0 ? side : 0), pz = z + (dx != 0 ? side : 0);
			// Back until it touches the rock.
			for (int i = 0; i < 4 && !s.solid(px - dx, y, pz - dz); i++) {
				px -= dx;
				pz -= dz;
			}
			if (!s.solid(px - dx, y, pz - dz)) continue;
			for (int k = 0; k < far - Math.abs(side) * 4; k++) if (s.empty(px, y - k, pz) || !s.solid(px, y - k, pz)) s.set(px, y - k, pz, wet ? fluid + "[level=8]" : fluid);
		}
	}

	/** Small islands that nobody can reach, and clouds far below, so the sky isn't empty. */
	private void beyond() {
		int many = 7 + plan.teams / 2;
		double turn = between(0, Math.TAU);
		for (int i = 0; i < many; i++) {
			int[] at = s.polar(turn + Math.TAU * i / many + between(-0.2, 0.2), r + 9.5);
			int y = -9 + s.random.nextInt(19);
			double wide = between(2, 3.6);
			islet(at[0], y, at[1], wide);
		}
		if (is(BedPlan.Theme.EMBER) || is(BedPlan.Theme.ENDLESS)) return;
		String cloud = is(BedPlan.Theme.CANDY) ? "pink_stained_glass" : is(BedPlan.Theme.NEON) ? "purple_stained_glass" : is(BedPlan.Theme.PUMPKIN) ? "light_gray_stained_glass" : "white_stained_glass";
		for (int i = 0; i < r / 3; i++) {
			double a = s.random.nextDouble() * Math.TAU, d = Math.sqrt(s.random.nextDouble()) * (r + 4), cx = Math.cos(a) * d, cz = Math.sin(a) * d, cy = -24;
			for (int k = 0; k < 3; k++) {
				double w = between(3, 6), l = between(2.4, 4), px = cx + between(-4, 4), pz = cz + between(-3, 3);
				shape(px - w, cy - 1, pz - l, px + w, cy + 2, pz + l, (x, y, z) -> Math.hypot(x, z) > r + 12 || !s.empty((int) x, (int) y, (int) z) ? 0 : 1 - Math.pow((x - px) / w, 2) - Math.pow((z - pz) / l, 2) - Math.pow((y - cy) / 1.6, 2), (x, y, z) -> cloud);
			}
		}
	}

	private void islet(int cx, int y, int cz, double wide) {
		if (is(BedPlan.Theme.CANDY)) {
			doughnut(cx, y, cz, wide + 0.6);
			return;
		}
		int reach = (int) wide + 2;
		isle(cx - reach, cz - reach, cx + reach, cz + reach, y, (x, z) -> wide + s.noise(x, z, 2.4, 41) * 0.8 - Math.hypot(x - cx, z - cz), wide * 2);
		switch (plan.theme) {
			case BLOSSOM -> tree(cx, y, cz, "cherry", 5, 2.8, 0.55, 4, 0);
			case OASIS -> {
				if (chance(0.5)) palmTree(cx, y, cz, 5);
				else {
					s.column(cx, y, y + 3, cz, "cut_sandstone");
					s.set(cx, y + 4, cz, "gold_block");
				}
			}
			case FROST -> {
				if (chance(0.5)) fir(cx, y, cz, 6, 2.2, "spruce", true);
				else spike(cx, y, cz, 6, 1.3, between(0, 6));
			}
			case RUINS -> tree(cx, y, cz, "jungle", 5.5, 2.8, 0.5, 4, 3, "jungle", "azalea");
			case EMBER -> limb(new double[][] {{cx, y - 1, cz}, {cx + 1, y + 2.5, cz}, {cx, y + 5, cz}}, 1.1, 0.4, "magma_block");
			case ENDLESS -> chorus(cx, y, cz, 4);
			case PUMPKIN -> {
				if (chance(0.5)) bareTree(cx, y, cz, "dark_oak", 6);
				else s.set(cx, y, cz, "jack_o_lantern[facing=" + facing(-cx, -cz) + "]");
			}
			case COVE -> palmTree(cx, y, cz, 5);
			case COPPER -> {
				// A balloon that's tied to its little island.
				if (chance(0.4)) tree(cx, y, cz, "oak", 5, 2.6, 0.6, 4, 0, "oak", "azalea");
				else {
					s.column(cx, y, y + 5, cz, "waxed_cut_copper");
					gear(new Place(cx, y, cz, s.random.nextInt(2)), 0, 5, 0, 2.6, true, false);
				}
			}
			case NEON -> {
				for (int b = 0; b < 7; b++) s.set(cx, y + b, cz, b == 6 ? "sea_lantern" : b % 2 == 0 ? "black_concrete" : "cyan_concrete");
			}
			default -> {
			}
		}
		// It's out of reach, so nothing on it counts as ground.
		s.around(cx, cz, -1, reach + 1, (x, z, d) -> s.floor(x, z, 0));
	}

	private void doughnut(int cx, int cy, int cz, double wide) {
		String icing = s.pick("pink_concrete", "white_concrete", "brown_concrete", "light_blue_concrete", "magenta_concrete");
		double tube = wide * 0.42, tilt = between(-0.5, 0.5);
		shape(cx - wide * 2, cy - 4, cz - wide * 2, cx + wide * 2, cy + 4, cz + wide * 2, (x, y, z) -> {
			double up = y - cy - (x - cx) * tilt;
			return tube - Math.hypot(Math.hypot(x - cx, z - cz) - wide, up);
		}, (x, y, z) -> y - cy - (x - cx) * tilt > 0.2 ? chance(0.18) ? s.pick("red_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete") : icing : "orange_terracotta");
	}
}
