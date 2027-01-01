package dev.matchpoint;

import dev.matchpoint.BedPlan.Base;
import dev.matchpoint.BedPlan.Theme;

/**
 * The islands for Bed Wars, in eleven looks. Every team gets the same one: a house for the forge at the back, cloth in
 * the team's color over both shops, and open ground around the bed.
 */
final class BedMaps extends Site {
	/** The colors of the teams, in the order of their names, as the game calls them on wool and beds. */
	static final String[] COLORS = {"red", "blue", "lime", "yellow", "light_blue", "white", "pink", "gray", "orange", "purple"};

	/**
	 * What everything is made of.
	 *
	 * @param soil what's right under the top, and what holds it up
	 * @param rock from the deepest point to the top
	 */
	private record Kit(String top, String soil, Tones rock, String path, String trim, String post, String lamp, String wall, String foot, String beam, Tones roof, String edge) {
	}

	final BedPlan plan;
	private final Kit kit;
	private final Mason mason;
	/** Where people come from to the island in the middle. */
	final java.util.List<double[]> ways = new java.util.ArrayList<>();

	private BedMaps(Sketch s, BedPlan plan) {
		super(s);
		this.plan = plan;
		for (int[] e : plan.emeralds) ways.add(new double[] {e[0] / far(e[0], e[2]), e[2] / far(e[0], e[2])});
		if (plan.bridges) for (Base b : plan.bases) ways.add(new double[] {b.x() / far(b.x(), b.z()), b.z() / far(b.x(), b.z())});
		kit = kit(plan.theme);
		mason = new Mason(s);
	}

	static void draw(Sketch s, BedPlan plan) {
		BedMaps m = new BedMaps(s, plan);
		m.draw();
	}

	@Override
	void draw() {
		s.bottom = -26;
		for (int team = 0; team < plan.teams; team++) base(plan.bases.get(team), COLORS[team]);
		for (int i = 0; i < plan.diamonds.size(); i++) gems(plan.diamonds.get(i), BedPlan.DIAMOND, "diamond_block");
		for (int[] at : plan.emeralds) gems(at, BedPlan.GEM, "emerald_block");
		middle();
		tidy();
		if (is(Theme.PUMPKIN)) shade(r, (x, z) -> s.noise(x, z, 7, 34) - 0.45, "grass_block", "podzol");
		if (is(Theme.BLOSSOM)) for (Base b : plan.bases) gate(b);
		if (is(Theme.RUINS)) for (Base b : plan.bases) arch(b);
		if (is(Theme.PUMPKIN)) for (Base b : plan.bases) thorns(b);
		falls();
		if (plan.bridges) bridges();
		grow();
		lights();
		beyond();
		s.fence(s.bottom);
		s.base();
	}

	private static Kit kit(Theme theme) {
		return switch (theme) {
			case OASIS -> new Kit("sand", "sandstone", Tones.of("brown_terracotta", "terracotta", "sandstone", "sandstone", "cut_sandstone"), "smooth_red_sandstone", "chiseled_sandstone", "sandstone_wall", "lantern", "smooth_sandstone", "cut_sandstone", "sandstone",
				Tones.of("smooth_sandstone"), "cut_sandstone");
			case FROST -> new Kit("snow_block", "snow_block", Tones.of("cobbled_deepslate", "tuff", "andesite", "stone", "calcite"), "spruce_planks", "stripped_spruce_wood", "spruce_fence", "lantern", "spruce_planks", "cobblestone", "stripped_spruce_log",
				Tones.of("snow_block"), "dark_oak_planks");
			case RUINS -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "stone", "mossy_cobblestone", "stone"), "mossy_stone_bricks", "chiseled_stone_bricks", "mossy_stone_brick_wall", "lantern", "stone_bricks", "mossy_cobblestone", "chiseled_stone_bricks",
				Tones.of("dark_oak_planks", "jungle_planks"), "stripped_jungle_wood");
			case EMBER -> new Kit("crimson_nylium", "netherrack", Tones.of("blackstone", "blackstone", "basalt", "netherrack", "netherrack"), "polished_andesite", "polished_blackstone_bricks", "polished_blackstone_wall", "lantern", "polished_blackstone_bricks", "blackstone", "polished_basalt",
				Tones.of("nether_bricks", "red_nether_bricks", "red_nether_bricks"), "polished_blackstone");
			case ENDLESS -> new Kit("end_stone", "end_stone", Tones.of("purpur_block", "end_stone", "end_stone", "end_stone"), "purpur_block", "purpur_pillar", "end_stone_brick_wall", "end_rod[facing=up]", "end_stone_bricks", "purpur_block", "purpur_pillar",
				Tones.of("deepslate_tiles"), "purpur_pillar");
			case CANDY -> new Kit("pink_concrete", "pink_concrete", Tones.of("brown_terracotta"), "white_concrete", "magenta_concrete", "birch_fence", "lantern", "packed_mud", "white_concrete", "white_concrete",
				Tones.of("brown_concrete"), "white_concrete");
			case PUMPKIN -> new Kit("grass_block", "dirt", Tones.of("deepslate", "cobbled_deepslate", "tuff", "stone"), "stone_bricks", "polished_deepslate", "dark_oak_fence", "lantern", "calcite", "cobblestone", "stripped_dark_oak_log",
				Tones.of("deepslate_tiles"), "stripped_dark_oak_wood");
			case NEON -> new Kit("gray_concrete", "gray_concrete", Tones.of("black_concrete"), "light_gray_concrete", "cyan_terracotta", "iron_bars", "sea_lantern", "black_concrete", "gray_concrete", "gray_concrete",
				Tones.of("gray_concrete"), "magenta_concrete");
			case COVE -> new Kit("sand", "sandstone", Tones.of("deepslate", "tuff", "stone", "andesite", "sandstone"), "spruce_planks", "stripped_dark_oak_wood", "spruce_fence", "lantern", "oak_planks", "spruce_planks", "spruce_log",
				Tones.of("bamboo_mosaic"), "stripped_spruce_wood");
			case COPPER -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "stone", "stone"), "stone_bricks", "polished_andesite", "tuff_brick_wall", "lantern", "bricks", "stone_bricks", "polished_tuff",
				Tones.of("waxed_exposed_cut_copper", "waxed_cut_copper"), "waxed_weathered_cut_copper");
			default -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "andesite", "stone"), "polished_andesite", "polished_blackstone", "stone_brick_wall", "lantern", "calcite", "stone_bricks", "dark_oak_log",
				Tones.of("dark_prismarine"), "deepslate_tiles");
		};
	}

	private boolean is(Theme theme) {
		return plan.theme == theme;
	}

	// Land

	private void land(double cx, double cz, double wide, Forms.Flat shape, double deep, int y) {
		switch (plan.theme) {
			case OASIS, FROST, EMBER, ENDLESS, CANDY, NEON -> slab(cx, cz, wide, shape, deep, y);
			default -> isle(cx, cz, wide, shape, deep, (x, z) -> y, kit.top, kit.soil, (x, b, z, light) -> is(Theme.COPPER) && b > y - 5 ? b == y - 4 ? "polished_tuff" : "stone_bricks" : kit.rock.at(s, light, x, b / 3, z));
		}
	}

	/** Land that nobody would call an island: ice, black columns, a cake, a piece of city, or plates of pale stone. */
	private void slab(double cx, double cz, double wide, Forms.Flat shape, double deep, int y) {
		int layer = (int) Math.floorMod(Math.round(cx * 5 + cz * 11), 89L);
		for (int x = (int) Math.floor(cx - wide); x <= cx + wide; x++) for (int z = (int) Math.floor(cz - wide); z <= cz + wide; z++) {
			double in = -shape.at(x, z);
			if (in <= 0) continue;
			double t = Sketch.clamp(in / (wide * 0.8), 0, 1);
			int down = switch (plan.theme) {
				case FROST -> 4 + icicle(x, z, layer, 0.35 + t);
				case EMBER -> column(x, z, layer, 3 + t * deep * 0.85);
				case CANDY -> (int) Math.min(8, 4 + in * 1.6);
				case NEON -> 4 + (int) (in / 2.6) * 4;
				case OASIS -> 3 + (int) Math.round(Math.floor(Sketch.clamp(in + s.noise(x, z, 4, 16) * 1.1, 0, 99) / (wide * 0.2)) * deep * 0.24);
				default -> in < 1 ? 2 : 3;
			};
			for (int b = Math.max(s.bottom, y - down); b < y - 1; b++) if (s.empty(x, b, z)) s.set(x, b, z, inside(x, b - y, z, in, down));
			if (is(Theme.ENDLESS)) for (int i = 1; i <= 2; i++) {
				// Smaller plates below, and nothing that holds them.
				double less = in - wide * (0.02 + i * 0.24);
				if (less <= 0) continue;
				for (int b = 0; b < 2; b++) s.add(x, y - 1 - i * 5 - b, z, b == 1 && less < 1.1 ? "purpur_block" : b == 1 && less < 2.1 ? "pearlescent_froglight" : "end_stone_bricks");
			}
			if (s.empty(x, y - 1, z)) s.set(x, y - 1, z, kit.top);
			s.floor(x, z, y);
		}
	}

	/** What the land is made of below its top, where 0 is the top. */
	private String inside(int x, int h, int z, double in, int down) {
		return switch (plan.theme) {
			case CANDY -> {
				// A layer cake: sponge, cream, and jam in between.
				int at = Math.floorMod(-h, 4);
				yield at == 0 ? "white_concrete" : at == 1 && h < -2 ? "magenta_concrete" : "brown_terracotta";
			}
			case NEON -> {
				// Floors with a row of windows between them, and a line of light below each of them.
				int story = Math.floorMod(-h, 4);
				yield story == 0 ? in < 1.2 + (-h / 4 - 1) * 2.6 ? h < -5 ? "light_blue_concrete" : "magenta_concrete" : "gray_concrete" : story == 2 && Math.floorMod(x + z, 3) != 0 ? Tones.grain(x / 3, h / 4, z / 3) > 0.3 ? "ochre_froglight" : "blue_stained_glass" : "black_concrete";
			}
			case FROST -> h > -4 ? "packed_ice" : h < -down * 0.62 ? "packed_ice" : "blue_ice";
			case EMBER -> h > -3 ? "blackstone" : h == -down ? "polished_blackstone" : "polished_basalt";
			case OASIS -> new String[] {"sandstone", "sandstone", "terracotta", "terracotta", "brown_terracotta", "sandstone", "orange_terracotta", "terracotta"}[Math.floorMod(-h + (int) Math.round(s.noise(x, z, 9, 17)), 8)];
			default -> in < 1.2 ? "purpur_block" : "end_stone";
		};
	}

	/** How long the icicle is that hangs here, or 0. */
	private int icicle(int x, int z, int layer, double much) {
		double most = 0;
		int gx = Math.floorDiv(x, 4), gz = Math.floorDiv(z, 4);
		for (int a = gx - 1; a <= gx + 1; a++) for (int b = gz - 1; b <= gz + 1; b++) {
			double px = a * 4 + 2 + Tones.grain(a, layer, b) * 1.2, pz = b * 4 + 2 + Tones.grain(b, layer + 1, a) * 1.2, tall = (7 + Tones.grain(a, layer + 2, b) * 5) * much;
			most = Math.max(most, tall * (1 - far(x - px, z - pz) / 2.1));
		}
		return (int) Math.round(most);
	}

	/** Columns with a flat end, three blocks wide, each as long as it likes. */
	private int column(int x, int z, int layer, double deep) {
		int row = Math.floorDiv(z, 3), at = Math.floorDiv(x + (row % 2 == 0 ? 0 : 1), 3);
		return (int) Math.round(Math.max(3, deep * (0.75 + Tones.grain(at, layer, row) * 0.42)));
	}

	/** What the shore of a round island adds to its size or takes away in this direction. Every look has its own kind of edge. */
	private double shore(double a, double size, double x, double z, int layer) {
		return switch (plan.theme) {
			case CANDY -> Math.abs(Math.sin(a * Math.round(size * 0.75))) * 0.9;
			case FROST -> facet(a, 6, size, layer) - size;
			case NEON -> facet(a, 4, size, 0) - size;
			case EMBER -> (Math.abs(Math.IEEEremainder(a * Math.round(size * 0.9), Math.TAU)) / Math.PI - 0.4) * 2.2;
			case RUINS -> Math.round(s.noise(Math.round(x / 2.5) * 2.5, Math.round(z / 2.5) * 2.5, 4, 20 + layer) * 1.6);
			case ENDLESS, COPPER -> 0.3;
			default -> s.noise(x * 0.5, z * 0.5, size * 0.4, 20 + layer) * size * 0.2;
		};
	}

	/** Straight edges, and corners that are cut off. */
	private static double facet(double a, int sides, double size, double turn) {
		double one = Math.TAU / sides;
		return Math.min(size * 1.16, size * 0.97 / Math.cos(Math.IEEEremainder(a - turn, one)));
	}

	/** An island that's as big as this wherever anybody needs it. */
	private Forms.Flat round(double cx, double cz, double size, int layer) {
		return (x, z) -> far(x - cx, z - cz) - size - shore(Math.atan2(z - cz, x - cx), size, x, z, layer);
	}

	/** The one in the middle. It looks the same from every team's island. */
	private double middle(double x, double z, double size) {
		double a = Math.atan2(z, x), off = 9, half = Math.PI / plan.teams;
		for (Base b : plan.bases) off = Math.min(off, apart(a, Math.atan2(b.z(), b.x())));
		double t = off / half, more = switch (plan.theme) {
			case BLOSSOM -> 3 * Sketch.smooth(t, 0.35, 0.8);
			case COVE -> 2.6 * Sketch.smooth(t, 0.3, 0.9) + s.noise(x, z, 6, 18) * 0.8;
			case PUMPKIN -> 1.6 * Sketch.smooth(t, 0.4, 0.6) + s.noise(x, z, 5, 18) * 0.7;
			case OASIS -> Math.min(5, facet(a, plan.teams, size + 0.2, 0) - size);
			case EMBER -> 0.3 + (1 - Math.abs(Math.IEEEremainder(t * 3, 1)) * 2) * 2.6 * Sketch.smooth(t, 0.15, 0.4);
			case RUINS -> Math.round((facet(a, plan.teams < 5 ? 8 : plan.teams, size, 0) - size) / 1.5) * 1.5 + (Math.floorMod((int) Math.floor(a * 7), 3) == 0 ? 1 : 0) * Sketch.smooth(t, 0.3, 0.4);
			case FROST, NEON -> Math.min(3, facet(a, plan.teams < 5 ? plan.teams * 2 : plan.teams, size + 0.4, 0) - size);
			case CANDY -> 0.3 + Math.abs(Math.sin(a * 11)) * 0.9;
			default -> 0;
		};
		return far(x, z) - size - Math.max(-0.4, more);
	}

	/** How far the sides of a team's island stand out behind its bed. All of them get the same. */
	private double side(double x, double z, double wide) {
		if (wide < 0) return -1;
		double behind = 1 - Sketch.smooth(z, 0, 3);
		return wide + switch (plan.theme) {
			case NEON -> z < 3 ? Math.max(0, 10.4 - wide) : 0;
			case COPPER, ENDLESS -> 0;
			case FROST -> (1 - Math.abs(Math.IEEEremainder(z + 3, 7)) / 3.5) * 1.6 * behind;
			case EMBER -> Math.abs(Math.IEEEremainder(z + x * 0.2, 4)) * 1.1 * behind;
			case CANDY -> Math.abs(Math.sin(z * 0.62)) * 1.3 * behind;
			case RUINS -> Math.floorMod((int) Math.floor(z / 3), 2) * 1.4 * behind;
			default -> Math.max(0, s.noise(x + 50, z, 5, 19) + 0.3) * 1.9 * behind;
		};
	}


	// A team's island

	private void base(Base b, String color) {
		Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
		land(b.x(), b.z(), BedPlan.BACK + 3, (x, z) -> {
			double[] q = in(b, x, z);
			double wide = side(Math.signum(q[0]) * 10, q[1], BedPlan.wide((int) Math.round(q[1]))), rough = is(Theme.NEON) || is(Theme.COPPER) || is(Theme.CANDY) || is(Theme.ENDLESS) || is(Theme.FROST) || is(Theme.EMBER) ? 0 : 0.9;
			return (wide < 0 ? 1 : Math.abs(q[0]) - wide) - s.noise(x, z, 3.6, 5) * rough;
		}, 14, 0);
		// One way, from the forge past the bed to the front.
		for (int z = -7; z <= BedPlan.FRONT; z++) for (int x = -1; x <= 1; x++) if (p.get(x, -1, -z) != null) top(p, x, z, kit.path);
		house(p, color);
		for (int side : new int[] {-1, 1}) shop(p, side, color);
		rug(p, color);
		p.set(BedPlan.Spot.CHEST.x, 0, -BedPlan.Spot.CHEST.z, "chest[facing=south]");
		p.set(BedPlan.Spot.ENDER.x, 0, -BedPlan.Spot.ENDER.z, "ender_chest[facing=south]");
		if (is(Theme.FROST) || is(Theme.RUINS) || is(Theme.COVE)) flag(p, -8, 3, color);
		else if (!is(Theme.NEON) && !is(Theme.CANDY) && !is(Theme.ENDLESS)) curtain(p, color);
		// Trees only behind the house, so nothing stands between a bed and whoever looks for it.
		int[] back = b.at(8, -10), other = b.at(-8, -11);
		if (!is(Theme.COVE)) tree(back[0], back[1], 1);
		if (!is(Theme.PUMPKIN) && !is(Theme.NEON) && !is(Theme.CANDY)) tree(other[0], other[1], 0.85);
		int[] beside = b.at(8, 3);
		thing(beside[0], beside[1]);
		for (int x = -9; x <= 9; x += 6) p.add(x, 6, 2, "light[level=12]");
		p.add(0, 5, -6, "light[level=13]");
	}

	/** Nothing hangs over a bed, into a house or over what comes out of the ground, and no sand hangs in the air. */
	private void tidy() {
		for (Base b : plan.bases) {
			Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
			for (int x = -4; x <= 4; x++) for (int z = -12; z <= 10; z++) for (int y = 0; y <= (z < -1 ? 3 : 9); y++) {
				String there = String.valueOf(p.get(x, y, -z));
				if (there.contains("_leaves") || z >= -1 && there.contains("_wood")) p.clear(x, y, -z);
			}
		}
		for (java.util.List<int[]> all : java.util.List.of(plan.diamonds, plan.emeralds)) for (int[] at : all) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 6; y++) if (String.valueOf(s.get(at[0] + x, y, at[2] + z)).contains("_leaves")) s.clear(at[0] + x, y, at[2] + z);
		s.disc(r, (x, z, d) -> {
			if ("sand".equals(s.get(x, -1, z)) && s.empty(x, -2, z)) s.set(x, -2, z, kit.soil);
		});
	}

	/** Back from the map to the island's own directions. */
	private static double[] in(Base b, double x, double z) {
		double dx = x - b.x(), dz = z - b.z();
		return switch (b.turn()) {
			case 1 -> new double[] {dz, -dx};
			case 2 -> new double[] {-dx, -dz};
			case 3 -> new double[] {-dz, dx};
			default -> new double[] {dx, dz};
		};
	}

	private void top(Mason.Plot p, int x, int z, String block) {
		p.set(x, -1, -z, block);
		if (p.get(x, -2, -z) == null) p.set(x, -2, -z, kit.soil);
		p.floor(x, -z, 0);
	}

	/** The team's color around the bed. Every look has its own pattern for that. */
	private void rug(Mason.Plot p, String color) {
		for (int x = -4; x <= 4; x++) for (int z = 0; z <= 9; z++) {
			int ax = Math.abs(x);
			double mid = Math.abs(z - 4.5), round = far(x, z - 4.5);
			boolean box = ax < 4 && z > 0 && z < 9, rim = ax == 3 || z == 1 || z == 8;
			String on = switch (plan.theme) {
				case OASIS -> ax + mid < 5 ? ax + mid > 3.6 || ax + mid < 2 && ax > 0 ? color : "" : null;
				case FROST -> round < 4.3 ? round > 3.1 ? color : "" : null;
				case ENDLESS -> round < 4.4 ? Math.max(ax, mid) > 2.9 || ax + mid > 4.4 ? color : "" : null;
				case CANDY -> round < 4.4 ? round > 2.4 ? color : "" : null;
				case RUINS -> box ? rim ? color : "" : null;
				case EMBER -> box ? ax == 3 && mid > 1 || (z == 1 || z == 8) && ax > 1 || ax == 2 && mid == 2.5 ? color : "" : null;
				case NEON -> ax < 4 && z > -1 ? ax == 3 ? color : ax == 2 && z % 3 == 1 ? "?pearlescent_froglight" : "" : null;
				case COVE -> ax < 4 && z > 0 && z < 9 ? z % 2 == 1 && ax > 0 ? color : "" : null;
				case PUMPKIN -> box ? ax == 3 && (z == 1 || z == 8) ? "?shroomlight" : rim ? color : "" : null;
				case COPPER -> round < 2.5 && ax > 0 ? "?waxed_cut_copper" : round < 4.6 ? round > 3.4 && Math.floorMod((int) Math.floor((Math.atan2(z - 4.5, x) / Math.TAU + 0.5) * 12), 2) == 0 || round > 2.4 && round <= 3.4 ? color : round > 3.4 ? null : "" : null;
				default -> box ? rim ? color : "" : null;
			};
			if (on != null) top(p, x, z, on.startsWith("?") ? on.substring(1) : on.isEmpty() ? x == 0 && (z == 4 || z == 5) ? kit.trim : kit.path : on + "_concrete");
		}
		p.set(0, 0, -BedPlan.Spot.FOOT.z, color + "_bed[facing=south,part=foot]");
		p.set(0, 0, -BedPlan.Spot.HEAD.z, color + "_bed[facing=south,part=head]");
	}

	/** Somewhere to buy things: a counter, and over it whatever people here put up against the sun. */
	private void shop(Mason.Plot p, int side, String color) {
		for (int z = -7; z <= -1; z++) for (int x = 5; x <= 9; x++) top(p, side * x, z, x == 5 || x == 9 || z == -7 || z == -1 ? kit.trim : kit.path);
		for (int z = -5; z <= -3; z++) p.set(side * 9, 0, -z, z == -4 ? kit.trim : "barrel[facing=up]");
		switch (plan.theme) {
			case OASIS -> {
				// Striped cloth between four poles, and it hangs down a little in between.
				for (int v : new int[] {0, 8}) for (int u : new int[] {5, 10}) for (int y = 0; y < (u == 5 ? 5 : 4); y++) if (p.get(side * u, y, v) == null && p.get(side * u, -1, v) != null) p.set(side * u, y, v, kit.post);
				for (int v = 0; v <= 8; v++) for (int u = 5; u <= 10; u++) p.set(side * u, (int) Math.round(5.2 - (u - 5) * 0.24 - Math.sin(Math.PI * v / 8) * 0.9), v, Math.floorMod(v, 4) < 2 ? color + "_wool" : "white_wool");
			}
			case COVE -> {
				// A sail that used to be bigger, tied to the house and to one mast.
				for (int y = 0; y < 8; y++) p.set(side * 10, y, 0, "stripped_spruce_log");
				for (int u = 5; u <= 10; u++) for (int v = 0; v <= 8; v++) {
					double t = (u - 5) / 5.0, back = v / 8.0;
					if (back > 1.02 - t * 0.42) continue;
					p.set(side * u, (int) Math.round(4.2 + t * (1 - back) * 2.4 - Math.sin(Math.PI * back) * 0.7 - t * back * 1.4), v, v == 4 ? "white_wool" : color + "_wool");
				}
			}
			case CANDY -> {
				// A sweet as wide as the counter, on one stick.
				double[] c = {side * 8, 4};
				for (int y = 0; y < 5; y++) p.set(side * 8, y, 4, "white_concrete");
				mason.make(p, Forms.both(Forms.egg(c[0], 3.4, c[1], 4.6, 2.9, 4.6), Forms.both(Forms.above(3.5), (u, h, v) -> 4.6 - u * side)), c[0] - 5, 3, c[1] - 5, c[0] + 5, 7, c[1] + 5, (u, h, v, up, in) -> Math.floorMod((int) Math.floor((Math.atan2(v - c[1], u - c[0]) / Math.TAU + 0.5) * 12 + 0.01), 2) == 0 ? color + "_concrete!" : "white_concrete!", true);
				p.set(side * 8, 6, 4, "white_concrete");
			}
			case ENDLESS -> {
				// Glass in the team's color between thin beams, so it glows on whoever stands below.
				for (int v : new int[] {0, 8}) for (int y = 0; y < 5; y++) p.set(side * 10, y, v, "purpur_pillar");
				for (int u = 5; u <= 10; u++) for (int v = 0; v <= 8; v++) {
					boolean beam = u == 10 || v % 4 == 0;
					p.set(side * u, 5, v, beam ? "purpur_block" : color + "_stained_glass");
				}
				p.add(side * 7, 7, 2, "light[level=12]");
				p.add(side * 7, 7, 6, "light[level=12]");
			}
			case NEON -> {
				for (int v : new int[] {0, 8}) for (int y = 0; y < 4; y++) p.set(side * 10, y, v, "black_concrete");
				for (int u = 5; u <= 10; u++) for (int v = 0; v <= 8; v++) p.set(side * u, 4, v, u == 10 || v == 0 || v == 8 ? color + "_concrete" : "gray_concrete");
				for (int v = 2; v <= 6; v += 2) p.set(side * 7, 4, v, "sea_lantern");
				for (int v = 0; v <= 8; v += 4) p.add(side * 11, 4, v, "light[level=15]");
				for (int u = 6; u <= 9; u += 3) for (int v : new int[] {-1, 9}) p.add(side * u, 5, v, "light[level=15]");
			}
			case BLOSSOM -> {
				// A roof of its own, lower than the one of the house, on four slim posts.
				tiled(p, side * 7.9, 4, 3.1, 4.7, 3.9, 2.4, 1, kit.roof, kit.edge);
				for (int v : new int[] {1, 7}) for (int u : new int[] {6, 10}) for (int y = 0; y < 4; y++) if (p.get(side * u, -1, v) != null) p.set(side * u, y, v, "stripped_mangrove_log");
				for (int v = 1; v <= 7; v++) p.set(side * 10, 3, v, v == 1 || v == 7 ? "stripped_mangrove_log" : color + "_wool");
				for (int v = 3; v <= 5; v += 2) p.set(side * 10, 2, v, color + "_wool");
			}
			case RUINS -> {
				// What's left of a hall: four pillars and their beams, and cloth in between against the rain.
				for (int v : new int[] {0, 8}) for (int u : new int[] {5, 10}) for (int y = 0; y < 4; y++) if (p.get(side * u, -1, v) != null && p.get(side * u, y, v) == null) p.set(side * u, y, v, y == 0 || y == 3 ? "chiseled_stone_bricks" : "mossy_stone_bricks");
				for (int u = 5; u <= 10; u++) for (int v = 0; v <= 8; v++) {
					boolean beam = u == 5 || u == 10 || v == 0 || v == 8;
					if (!beam && Tones.grain(u * side + v, 9, v) > 0.72) continue;
					p.set(side * u, beam ? 4 : u > 6 && u < 9 && v > 2 && v < 6 ? 4 : 5, v, beam ? Tones.grain(u, 8, v) > 0.2 ? "mossy_stone_bricks" : "stone_bricks" : color + "_wool");
				}
				int[] at = {p.wx(side * 8, 4), p.wz(side * 8, 4)};
				ivy(at[0], at[1], 4.4, 3, 5, 0.42, "jungle", "azalea");
			}
			case PUMPKIN -> {
				// Somebody very tall forgot a hat here.
				double cu = side * 7.6, cv = 4;
				mason.make(p, Forms.both((u, h, v) -> Math.max(far(u - cu, v - cv) - 4.4, Math.abs(h - 4.2 + far(u - cu, v - cv) * 0.12) - 0.6), (u, h, v) -> 4.6 - u * side), cu - 6, 3, cv - 6, cu + 6, 6, cv + 6, (u, h, v, up, in) -> "black_wool!", true);
				Forms.Form hat = Forms.along(Forms.curve(new double[][] {{cu, 4.4, cv, 2.7}, {cu, 6.6, cv, 1.9}, {cu + side * 0.5, 8.8, cv + 0.3, 1.1}, {cu + side * 2, 10.6, cv + 0.8, 0.6}}, 5));
				mason.make(p, Forms.both(hat, Forms.above(4.4)), cu - 5, 4, cv - 5, cu + 5, 12, cv + 5, (u, h, v, up, in) -> h < 6 ? color + "_wool!" : "black_wool!", true);
				for (int v : new int[] {1, 7}) for (int y = 0; y < 4; y++) p.set(side * 9, y, v, kit.post);
				p.set(side * 7, 3, 4, "lantern[hanging=true]");
			}
			case EMBER -> {
				// Ribs of black stone, and cloth over them.
				Forms.Flat bow = (u, v) -> 5.6 - Math.pow(Sketch.clamp((u * side - 4.5) / 5.9, 0, 1), 2.6) * 3.4;
				mason.make(p, Forms.both(Forms.sheet(bow, 0.95), (u, h, v) -> Math.max(Math.max(4.6 - u * side, u * side - 10.4), Math.abs(v - 4) - 4.5)), side < 0 ? -12 : 4, 0, -1, side < 0 ? -4 : 12, 7, 9, (u, h, v, up, in) -> Math.floorMod((int) v, 4) == 0 ? "polished_blackstone_bricks!" : color + "_wool!", true);
				for (int v = 0; v <= 8; v += 4) for (int y = 0; y < 3; y++) p.set(side * 10, y, v, "polished_blackstone_bricks");
			}
			default -> {
				Tones tiles = is(Theme.FROST) ? Tones.of("spruce_planks") : kit.roof;
				// Half a block lower with every step away from the house.
				mason.make(p, Forms.both(Forms.sheet((u, v) -> 5.2 - (Math.abs(u) - 4.5) * 0.5, 0.9), (u, h, v) -> Math.max(Math.max(4.4 - u * side, u * side - 9.6), Math.abs(v - 4) - 3.6)), side < 0 ? -11 : 4, 1, 0, side < 0 ? -4 : 11, 7, 8, (u, h, v, up, in) -> tiles.at(s, 0.5, (int) u, (int) h, (int) v), true);
				for (int z = -8; z <= 0; z++) {
					p.set(side * 10, 3, -z, z == -8 || z == 0 ? kit.edge : color + "_wool");
					if (Math.floorMod(z, 2) == 0 && z != -4) p.set(side * 10, 2, -z, color + "_wool");
				}
				if (is(Theme.FROST)) blanket(p.wx(side * 7, 4), p.wz(side * 7, 4), 3, 2, 7, "spruce_");
				for (int z : new int[] {-7, -1}) for (int y = 0; y < 3; y++) p.set(side * 9, y, -z, kit.post);
				for (int y = 0; y < 5; y++) if (p.get(side * 5, y, 1) == null) p.set(side * 5, y, 1, kit.post);
			}
		}
		p.set(side * 9, 1, 4, kit.lamp);
	}

	/** Cloth over the way into the house. */
	private void curtain(Mason.Plot p, String color) {
		int high = is(Theme.OASIS) ? 5 : 4;
		for (int x = -3; x <= 3; x++) for (int y = high - 1; y >= high - (Math.abs(x) == 2 ? 2 : 1); y--) p.set(x, y, 6, color + "_wool");
	}

	/** To find the way home: cloth on a tall pole, or on the one pillar that's still standing. */
	private void flag(Mason.Plot p, int x, int z, String color) {
		if (p.get(x, -1, -z) == null) top(p, x, z, kit.soil);
		if (is(Theme.RUINS)) {
			for (int y = 0; y < 10; y++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) if (y < 8 + a - b) p.set(x - a, y, -z + b, y == 0 || y == 7 ? "chiseled_stone_bricks" : Tones.grain(y, a, b) > 0.3 ? "mossy_stone_bricks" : "stone_bricks");
			for (int y = 2; y < 7; y++) for (int a = 0; a < 2; a++) p.set(x - a, y, -z - 1, color + "_wool");
			return;
		}
		for (int y = 0; y < 13; y++) p.set(x, y, -z, y == 0 ? kit.trim : kit.post);
		p.set(x, 13, -z, kit.trim);
		// A long cloth that hangs straight down from an arm, with a point at its end.
		for (int i = 1; i <= 4; i++) p.set(x - i, 12, -z, kit.post);
		for (int i = 1; i <= 3; i++) for (int y = i == 2 ? 4 : 5; y < 12; y++) p.set(x - i, y, -z, color + "_wool");
	}

	// The house with the forge in it

	/** A wide opening in front, windows in the team's color, and a real forge inside. */
	private void house(Mason.Plot p, String color) {
		int high = is(Theme.OASIS) || is(Theme.ENDLESS) || is(Theme.NEON) ? 5 : 4;
		for (int x = -4; x <= 4; x++) for (int z = -13; z <= -7; z++) {
			top(p, x, z, kit.path);
			for (int y = 0; y < 14; y++) p.clear(x, y, -z);
			boolean side = Math.abs(x) == 4, back = z == -13, front = z == -7;
			if (!side && !back && !front) continue;
			for (int y = 0; y < high; y++) {
				boolean post = side && (back || front || z == -10 && !is(Theme.NEON) && !is(Theme.OASIS)) || back && Math.abs(x) == 1 && !is(Theme.NEON) && !is(Theme.OASIS);
				if (front && !side) {
					if (y == high - 1) p.set(x, y, -z, kit.beam.endsWith("_log") || kit.beam.endsWith("pillar") || kit.beam.endsWith("basalt") ? kit.beam + "[axis=x]" : kit.beam);
					continue;
				}
				boolean window = y > 0 && y < high - 1 && !post;
				p.set(x, y, -z, post ? kit.beam : y == 0 ? kit.foot : window && (side ? Math.floorMod(z, 3) != 2 : Math.abs(x) == 2 || x == 0) ? color + "_stained_glass" : kit.wall);
			}
		}
		// The forge itself, flat enough to run over.
		for (int x = -1; x <= 1; x++) for (int z = -10; z <= -8; z++) p.set(x, -1, -z, x == 0 && z == -9 ? "gold_block" : "iron_block");
		p.set(-3, 0, 12, "blast_furnace[facing=south,lit=true]");
		p.set(3, 0, 12, "blast_furnace[facing=south,lit=true]");
		p.set(-2, 0, 12, "anvil[facing=east]");
		p.set(2, 0, 12, "smithing_table");
		p.add(0, 2, 9, "light[level=14]");
		roof(p, high, color);
	}

	private void roof(Mason.Plot p, int high, String color) {
		// Turned so that its gable looks at the bed.
		Mason.Plot g = new Mason.Plot(s, p.wx(-4, 7), 0, p.wz(-4, 7), p.turn + 1);
		switch (plan.theme) {
			case BLOSSOM -> {
				tiled(p, 0, 10, 5.7, 5, high, 4.2, 1.4, kit.roof, kit.edge);
				p.set(0, high + 4, 10, "gold_block");
			}
			case OASIS -> {
				for (int x = -4; x <= 4; x++) for (int v = 7; v <= 13; v++) p.set(x, high, v, "smooth_sandstone");
				for (int x = -5; x <= 5; x++) for (int v = 6; v <= 14; v++) if (Math.abs(x) == 5 || v == 6 || v == 14) {
					p.set(x, high, v, color + "_terracotta");
					p.set(x, high + 1, v, "cut_sandstone_slab");
				} else if (Math.abs(x) == 4 || v == 7 || v == 13) p.set(x, high + 1, v, "smooth_sandstone_slab");
				double[] top = at(p, 0, 10);
				sculpt.make(Forms.both(Forms.egg(top[0], high + 0.5, top[1], 3.1, 3.4, 3.1), Forms.above(high + 0.5)), top[0] - 4, high + 1, top[1] - 4, top[0] + 4, high + 5, top[1] + 4, (x, y, z, up, in) -> "smooth_red_sandstone");
				p.set(0, high + 4, 10, "gold_block");
			}
			case FROST -> {
				mason.gableEnds(g, -6, 0, 0, 8, high, 6.4, 1.6, Mason.STRAIGHT, "spruce_planks", "stripped_spruce_log");
				mason.gable(g, -6, 0, 0, 8, high, 6.4, 1.6, 1, Mason.STRAIGHT, Tones.of("spruce_planks"), "dark_oak_planks");
				// Deep snow on it, with a few places where it slid off.
				blanket(p.wx(0, 10), p.wz(0, 10), 8, high, high + 10, "spruce_");
			}
			case RUINS -> {
				// A small temple with steps for a roof. One corner of it is gone, and a tree stands there now.
				for (int up = 0; up < 5; up++) for (int x = -5 + up; x <= 5 - up; x++) for (int v = 6 + Math.max(0, up - 1); v <= 14 - Math.max(0, up - 1); v++) {
					if (x + (v - 10) * 0.8 + up * 0.7 + s.noise(x, v, 2, 60) > 6) continue;
					boolean rim = Math.abs(x) == 5 - up || v == 6 + Math.max(0, up - 1) || v == 14 - Math.max(0, up - 1);
					p.set(x, high + up, v, up == 1 && rim ? "chiseled_stone_bricks" : rim && Tones.grain(x, up, v) > 0.35 ? "mossy_stone_bricks" : up == 4 ? "moss_block" : "stone_bricks");
				}
				double[] top = at(p, 3, 12);
				trees.oak(top[0], high, top[1], 0.62, "jungle_wood", "jungle", "jungle", "azalea");
				ivy(p.wx(0, 10), p.wz(0, 10), 8, 1, high + 3, 0.5, "jungle", "azalea");
			}

			case EMBER -> {
				tiled(p, 0, 10, 5.4, 4.6, high, 7, 0, kit.roof, kit.edge);
				for (int x : new int[] {-5, 5}) for (int v : new int[] {6, 14}) {
					double[] c = at(p, x, v);
					sculpt.make(Forms.along(Forms.curve(new double[][] {{c[0], high, c[1], 0.8}, {c[0] + (c[0] - at(p, 0, 10)[0]) * 0.25, high + 2, c[1] + (c[1] - at(p, 0, 10)[1]) * 0.25, 0.6}, {c[0] + (c[0] - at(p, 0, 10)[0]) * 0.2, high + 4.4, c[1] + (c[1] - at(p, 0, 10)[1]) * 0.2, 0.3}}, 4)), c[0] - 3, high - 1, c[1] - 3, c[0] + 3, high + 6, c[1] + 3, (x1, y, z, up, in) -> "polished_blackstone");
				}
			}
			case ENDLESS -> {
				// Wider at the top than at its foot, with a rod of light on every corner.
				for (int up = 0; up < 6; up++) {
					int w = up == 0 || up > 3 ? 5 : 4;
					for (int x = -w; x <= w; x++) for (int v = 11 - w; v <= 9 + w; v++) {
						boolean ex = Math.abs(x) == w, ev = Math.abs(v - 10) == w - 1;
						if (up == 0 || up == 4) p.set(x, high + up, v, ex || ev ? "purpur_block" : "end_stone_bricks");
						else if (up == 5) {
							if ((ex || ev) && (ex && ev || (x + v & 1) == 0)) p.set(x, high + up, v, ex && ev ? "purpur_pillar" : "purpur_slab");
							if (ex && ev) p.set(x, high + up + 1, v, "end_rod[facing=up]");
						} else if (ex || ev) p.set(x, high + up, v, ex && ev ? "purpur_pillar" : up > 1 && Math.floorMod(ex ? v : x, 3) != 1 ? color + "_stained_glass" : "end_stone_bricks");
					}
				}
				p.add(0, high + 2, 10, "light[level=15]");
			}
			case CANDY -> {
				// Chocolate, and icing that ran down as far as it wanted.
				mason.gableEnds(g, -6, 0, 0, 8, high, 5, 1.2, Mason.STRAIGHT, "packed_mud", null);
				for (int v = 6; v <= 14; v++) for (int x = -6; x <= 6; x++) {
					int y = high + 5 - Math.abs(x);
					boolean end = v == 6 || v == 14, icing = Math.abs(x) < 2 + (Tones.grain(v, 3, x > 0 ? 1 : 2) + 1) * 1.6;
					p.set(x, y, v, end || icing ? "white_concrete" : "brown_concrete");
					if (!end && Math.abs(x) < 6) p.set(x, y - 1, v, "brown_concrete");
					if (!end && x == 0 && v % 3 == 1) p.set(x, y + 1, v, color + "_concrete");
				}
				for (int x : new int[] {-2, 2}) p.set(x, high + 1, 7, "magenta_concrete");
				p.set(0, high + 2, 7, "magenta_concrete");
			}

			case PUMPKIN -> {
				mason.gableEnds(g, -6, 0, 0, 8, high, 8, 1, Mason.SWEPT, "calcite", "stripped_dark_oak_log");
				mason.gable(g, -6, 0, 0, 8, high, 8, 1, 0.8, Mason.SWEPT, kit.roof, kit.edge);
				for (int y = high; y < high + 8; y++) p.set(3, y, 12, "cobblestone");
				p.set(3, high + 8, 12, "campfire");
				p.set(0, high + 2, 7, "orange_stained_glass");
			}
case NEON -> {
				// Flat, with a line of light around it, a sign over the way in, and what every roof in a city has on it.
				for (int x = -5; x <= 5; x++) for (int v = 6; v <= 14; v++) {
					boolean rim = Math.abs(x) == 5 || v == 6 || v == 14;
					p.set(x, high, v, rim ? "black_concrete" : "gray_concrete");
					if (rim) p.set(x, high + 1, v, Math.abs(x) == 5 && (v == 6 || v == 14) ? "black_concrete" : v == 6 || v == 14 ? "magenta_concrete" : "light_blue_concrete");
				}
				for (int x = -4; x <= 4; x++) for (int y = 0; y < 5; y++) p.set(x, high + 2 + y, 7, Math.abs(x) == 4 || y == 0 || y == 4 ? "black_concrete" : color + "_concrete");
				for (int x = -2; x <= 2; x++) p.set(x, high + 4, 7, x % 2 == 0 ? "sea_lantern" : color + "_concrete");
				for (int x : new int[] {-3, 0, 3}) {
					p.add(x, high + 4, 5, "light[level=15]");
					p.add(x, high + 2, 4, "light[level=15]");
					p.add(x, high + 2, 16, "light[level=15]");
				}
				for (int side : new int[] {-1, 1}) for (int v : new int[] {8, 12}) p.add(side * 6, high + 2, v, "light[level=15]");
				p.box(-3, high + 1, 11, -1, high + 2, 12, "light_gray_concrete");
				p.box(2, high + 1, 10, 3, high + 3, 12, "polished_deepslate");
				for (int y = 0; y < high; y++) for (int x : new int[] {-4, 4}) p.set(x, y, 7, "black_concrete");
			}

			case COVE -> {
				// Half of a boat, turned over: planks from bow to stern, and its keel on top.
				Forms.Form hull = (u, h, v) -> {
					double t = (v - 10) / 7.6, w = 6.2 * Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(t), 2.6)));
					return (far(u, (h - high + 0.6) * 1.25) - w) * 0.8;
				};
				mason.make(p, Forms.both(Forms.hollow(hull, 1.3), Forms.above(high - 0.6)), -8, high - 1, 1, 8, high + 6, 19, (u, h, v, up, in) -> Math.abs(u) < 0.6 ? "stripped_dark_oak_wood" : h < high + 1 ? color + "_concrete!" : h < high + 2 ? "white_concrete!" : "spruce_planks", true);
			}
			default -> {
				// Half a barrel of copper, and a chimney.
				for (int v = 6; v <= 14; v++) for (int x = -6; x <= 6; x++) for (int y = 0; y <= 5; y++) {
					double d = far(x, (y + 0.4) * 1.12);
					if (d > 5.7 || d < 4.5 && v > 6 && v < 14) continue;
					boolean end = v == 6 || v == 14;
					if (end && d < 4.5) {
						if (v == 6 || Math.abs(x) > 4) continue;
						p.set(x, high + y, 13, "bricks");
						continue;
					}
					// The rain reaches its top first, so that's where it's green.
					double old = y + s.noise(p.wx(x, v), p.wz(x, v), 3, 61) * 0.8;
					p.set(x, high + y, v, end ? "waxed_oxidized_cut_copper" : old > 4.2 ? "waxed_oxidized_cut_copper" : old > 2.6 ? "waxed_weathered_cut_copper" : old > 1 ? "waxed_exposed_cut_copper" : "waxed_cut_copper");
				}
				for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) if (far(x, y * 1.12) < 4.3) p.set(x, high + y, 7, y == 0 ? "polished_tuff" : "bricks");
				for (int y = high; y < high + 9; y++) p.set(3, y, 12, "bricks");
				p.set(3, high + 9, 12, "waxed_cut_copper");
				p.set(3, high + 10, 12, "campfire");
			}
		}
	}

	/** Snow as thick as a block on whatever is made of this, softer where it goes up. */
	private void blanket(int cx, int cz, int wide, int from, int to, String on) {
		java.util.Map<Long, Integer> tops = new java.util.HashMap<>();
		for (int x = cx - wide; x <= cx + wide; x++) for (int z = cz - wide; z <= cz + wide; z++) for (int y = to; y > from; y--) {
			String at = s.get(x, y, z);
			if (at == null || at.startsWith("light")) continue;
			if (at.startsWith(on) && !at.contains("fence") && !at.contains("log") && s.noise(x, z, 3.2, 62) < 0.5) tops.put((long) x << 32 | z & 0xffffffffL, y);
			break;
		}
		tops.forEach((key, y) -> s.set((int) (key >> 32), y + 1, key.intValue(), "snow_block"));
		tops.forEach((key, y) -> {
			int x = (int) (key >> 32), z = key.intValue(), up = 0;
			for (int[] side : SIDES) up = Math.max(up, tops.getOrDefault((long) (x + side[0]) << 32 | z + side[1] & 0xffffffffL, y) - y);
			s.add(x, y + 2, z, "snow[layers=" + (up > 0 ? 4 : 1 + Math.floorMod(x + z * 3, 3)) + "]");
		});
	}

	private static double[] at(Mason.Plot p, int u, int v) {
		return new double[] {p.wx(u, v), p.wz(u, v)};
	}

	/** A roof with four sides that swings out at its foot and turns up at its corners. */
	private void tiled(Mason.Plot p, double u0, double v0, double wide, double deep, double eaves, double rise, double curl, Tones tiles, String trim) {
		Forms.Flat top = (u, v) -> {
			double a = Math.abs(u - u0) / wide, b = Math.abs(v - v0) / deep, t = Sketch.clamp(1 - Math.max(a, b), 0, 1);
			return eaves + rise * Mason.SWEPT.at(t) + curl * Math.pow(Math.min(1, a) * Math.min(1, b), 4);
		};
		Forms.Form f = Forms.both(Forms.sheet(top, 1.05), (u, h, v) -> Math.max(Math.abs(u - u0) - wide, Math.abs(v - v0) - deep));
		mason.make(p, f, u0 - wide - 1, eaves - 2, v0 - deep - 1, u0 + wide + 1, eaves + rise + curl + 1, v0 + deep + 1, (u, h, v, up, in) -> {
			double a = Math.abs(u - u0) / wide, b = Math.abs(v - v0) / deep;
			return Math.max(a, b) > 1 - 1 / wide ? trim : tiles.at(s, (h - eaves) / rise, (int) u, (int) h, (int) v);
		}, true);
	}

	// Diamonds and emeralds

	private void gems(int[] at, double wide, String gem) {
		int cx = at[0], cz = at[2];
		land(cx, cz, wide + 2.6, round(cx, cz, wide, cx * 3 + cz), 10, 0);
		pad(cx, cz, gem, kit.path);
		double a = Math.atan2(cz, cx), out = wide - 1.4, x = cx + Math.cos(a) * out, z = cz + Math.sin(a) * out;
		prop(x, z, a);
		if (!is(Theme.COPPER) && !is(Theme.NEON)) beside(cx + Math.cos(a + 2.1) * (out + 0.1), cz + Math.sin(a + 2.1) * (out + 0.1), 1);
		if (!is(Theme.COPPER) && !is(Theme.NEON)) beside(cx + Math.cos(a - 1.7) * (out + 0.4), cz + Math.sin(a - 1.7) * (out + 0.4), 0.7);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 0; y < 5; y++) s.clear(cx + dx, y, cz + dz);
		s.light(cx, 4, cz, 14);
	}

	/** Where they come out of the ground: easy to see and easy to reach. */
	private void pad(int cx, int cz, String gem, String ring) {
		s.around(cx, cz, -1, 2.9, (x, z, d) -> {
			s.set(x, -1, z, d == 0 ? gem : d < 1.5 ? ring : kit.trim);
			if (!s.solid(x, -2, z)) s.set(x, -2, z, kit.soil);
			s.floor(x, z, 0);
		});
	}

	private void middle() {
		double size = plan.middle;
		land(0, 0, size + 5, (x, z) -> middle(x, z, size + 0.5), 19, 0);
		if (is(Theme.EMBER)) s.disc(size + 6, (x, z, d) -> {
			if (kit.top.equals(s.get(x, -1, z))) s.set(x, -1, z, "blackstone");
		});
		s.disc(size - 0.6, (x, z, d) -> {
			double arm = 9;
			for (double[] w : ways) if (x * w[0] + z * w[1] > 0) arm = Math.min(arm, Math.abs(x * w[1] - z * w[0]));
			if (arm <= 1.45) s.set(x, -1, z, kit.path);
		});
		posts(size);
		new BedHeroes(this, size - 7).draw(plan.theme);
	}

	/** Lights on both sides of every way, where it reaches the middle. */
	private void posts(double size) {
		for (double[] w : ways) {
			double ux = w[0], uz = w[1];
			for (int side : new int[] {-1, 1}) {
				double d = size - 1.6, off = 2.6 * side;
				int x = (int) Math.round(ux * d - uz * off), z = (int) Math.round(uz * d + ux * off);
				if (!s.solid(x, -1, z)) continue;
				post(x, z);
			}
		}
	}

	/** A small light that fits the rest. */
	private void post(int x, int z) {
		switch (plan.theme) {
			case CANDY -> {
				s.column(x, 0, 2, z, "white_concrete");
				s.set(x, 3, z, "shroomlight");
			}
			case ENDLESS -> {
				s.set(x, 0, z, "purpur_pillar");
				s.set(x, 1, z, "end_rod[facing=up]");
			}
			case NEON -> {
				s.column(x, 0, 2, z, "black_concrete");
				s.set(x, 3, z, "sea_lantern");
			}
			case BLOSSOM -> stoneLight(x, z);
			case EMBER -> s.set(x, -1, z, "shroomlight");
			case PUMPKIN -> s.set(x, 0, z, "jack_o_lantern[facing=" + facing(x, z) + "]");
			case OASIS, RUINS -> s.set(x, -1, z, "ochre_froglight");
			default -> {
				s.set(x, 0, z, kit.trim);
				s.set(x, 1, z, kit.post);
				s.set(x, 2, z, kit.lamp);
			}
		}
	}

	private void stoneLight(int x, int z) {
		s.set(x, 0, z, "polished_andesite");
		s.set(x, 1, z, "andesite_wall");
		s.set(x, 2, z, "shroomlight");
		mason.cone(x, 2.6, z, 1.7, 1.8, Tones.of("polished_andesite"), "polished_andesite");
	}

	/** One small thing beside the bed's ground that says where one is. */
	private void thing(int x, int z) {
		switch (plan.theme) {
			case BLOSSOM -> stoneLight(x, z);
			case OASIS -> {
				for (int y = 0; y < 6; y++) s.set(x, y, z, y == 5 ? "gold_block" : y == 0 ? "chiseled_sandstone" : "cut_sandstone");
			}
			case FROST -> trees.fir(x, 0, z, 5, 1.7, true, "dark_oak", "spruce", "spruce");
			case RUINS -> {
				s.column(x, 0, 2, z, "mossy_stone_bricks");
				s.set(x + 1, 0, z, "mossy_cobblestone");
				s.set(x, 3, z, "mossy_stone_brick_slab");
			}
			case EMBER -> spike(x, z, 5, 1, "basalt", "polished_basalt");
			case ENDLESS -> spike(x, z, 4.5, 0.9, "amethyst_block", "magenta_stained_glass");
			case CANDY -> sculpt.make(Forms.both(Forms.egg(x, 0, z, 1.5, 2, 1.5), Forms.above(0)), x - 3, 0, z - 3, x + 3, 3, z + 3, (a, y, b, up, in) -> "purple_concrete", true, false);
			case PUMPKIN -> gourd(x, z, 1.6);
			case NEON -> lamp(x, z, 7);
			case COVE -> {
				s.set(x, 0, z, "barrel[facing=up]");
				s.set(x, 1, z, "barrel[facing=up]");
				s.set(x + 1, 0, z, "spruce_planks");
				s.set(x, 0, z + 1, "barrel[facing=east]");
			}
			default -> trees.oak(x, 0, z, 0.35, "oak_wood", "oak", "oak", "azalea");
		}
	}

	// The way out

	/** A shape that's drawn across the way, seen from the bed: how far to the side, how high, and how far to the front. */
	private void across(Mason.Plot p, Forms.Form f, double wide, double high, Mason.Skin skin) {
		mason.make(p, (u, h, v) -> f.at(u, h, v + GATE), -wide - 1, -1, -GATE - 3, wide + 1, high + 1, -GATE + 3, skin, true);
	}

	/** Both halves of something that's the same on both sides. */
	private void arms(Mason.Plot p, String block, double[]... through) {
		double[][] line = Forms.curve(through, 7);
		double wide = 0, high = 0;
		for (double[] at : line) {
			wide = Math.max(wide, Math.abs(at[0]) + 1);
			high = Math.max(high, at[1] + 1);
		}
		Forms.Form one = Forms.along(line);
		across(p, (u, h, v) -> one.at(Math.abs(u), h, v), wide, high, (u, h, v, up, in) -> block);
	}

	private static final int GATE = 9;

	/** Two dead trees that grew towards each other, with lanterns where they meet. */
	private void thorns(Base b) {
		Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
		arms(p, "dark_oak_wood", new double[] {5, -1, 0, 0.75}, new double[] {5.6, 3, 0, 0.6}, new double[] {4.9, 6.4, 0, 0.5}, new double[] {2.6, 8.7, 0, 0.45}, new double[] {0, 9.2, 0, 0.45});
		arms(p, "dark_oak_wood", new double[] {5, 6.2, 0, 0.45}, new double[] {6.2, 8.4, 0, 0.4}, new double[] {6.8, 10.6, 0, 0.35});
		arms(p, "dark_oak_wood", new double[] {2.8, 8.6, 0, 0.45}, new double[] {2.4, 10.4, 0, 0.35}, new double[] {3.4, 12, 0, 0.35});
		for (int u : new int[] {-3, 0, 3}) for (int y = 10; y > 4; y--) if (p.get(u, y, -GATE) != null) {
			int far = u == 0 ? 2 : 1;
			for (int k = 1; k <= far; k++) p.set(u, y - k, -GATE, "iron_chain[axis=y]");
			p.set(u, y - far - 1, -GATE, "lantern[hanging=true]");
			break;
		}
		for (int side : new int[] {-1, 1}) p.add(side * 4, 0, -GATE, "jack_o_lantern[facing=" + facing(b.x(), b.z()) + "]");
	}

	/** Once it was a bow of stone over the way. Half of it still tries. */
	private void arch(Base b) {
		Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
		Tones stone = Tones.of("mossy_cobblestone", "mossy_stone_bricks", "stone_bricks", "stone_bricks");
		for (int side : new int[] {-1, 1}) across(p, (u, h, w) -> Math.max(Math.max(Math.abs(u - side * 5), Math.abs(w)) - (h < 1 ? 1.2 : 0.7), Math.max(-h - 1, h - (side < 0 ? 5.4 : 3.2) - Math.abs(w) * 0.8)), 7, 7, (u, h, w, up, in) -> h == 0 || side < 0 && h == 4 ? "chiseled_stone_bricks!" : stone.at(s, 0.5, (int) u, (int) h, (int) w) + "!");
		across(p, (u, h, w) -> Math.max(Math.max(Math.abs(far(u, h - 4.4) - 5) - 0.7, Math.abs(w) - 0.7), Math.max(4 - h, u - 0.6 + Math.abs(w) * 0.7)), 7, 11, (u, h, w, up, in) -> stone.at(s, 0.5, (int) u, (int) h, (int) w) + "!");
		int[] at = b.at(-5, GATE);
		ivy(at[0], at[1], 4, 0, 9, 0.5, "jungle", "azalea");
	}

	/** The red gate that everyone runs through on their way to the middle. */
	private void gate(Base b) {
		Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
		// Two slim posts that lean on each other, and two beams. The upper one swings up at its ends.
		String red = "mangrove_planks";
		arms(p, "stripped_mangrove_wood", new double[] {5, -1, 0, 0.5}, new double[] {4.7, 9, 0, 0.5});
		for (int side : new int[] {-1, 1}) across(p, (u, h, w) -> Math.max(Math.max(Math.abs(u - side * 5), Math.abs(w)) - 0.7, Math.max(-h - 1, h - 0.6)), 7, 1, (u, h, w, up, in) -> "polished_blackstone!");
		across(p, (u, h, w) -> Math.max(Math.abs(h - 6) - 0.5, Math.max(Math.abs(u) - 6, Math.abs(w) - 0.5)), 7, 8, (u, h, w, up, in) -> red + "!");
		across(p, (u, h, w) -> Math.max(Math.abs(h - 9 - 0.022 * u * u) - 0.55, Math.max(Math.abs(u) - 7.2, Math.abs(w) - 0.6)), 8, 12, (u, h, w, up, in) -> red + "!");
		across(p, (u, h, w) -> Math.max(Math.abs(h - 9.9 - 0.026 * u * u) - 0.5, Math.max(Math.abs(u) - 8, Math.abs(w) - 1.3)), 9, 13, (u, h, w, up, in) -> "deepslate_tiles");
		for (int u : new int[] {-3, 3}) p.set(u, 5, -GATE, "lantern[hanging=true]");
	}

	/** What runs over the edges: water, or what they have here instead of it. */
	private void falls() {
		String fluid = switch (plan.theme) {
			case BLOSSOM, RUINS, COVE, COPPER, OASIS -> "water";
			case EMBER -> "lava";
			default -> null;
		};
		if (fluid == null) return;
		for (Base b : plan.bases) {
			int[] from = b.at(-5, -9), to = b.at(-9, -15);
			fall(from[0], from[1], to[0] - from[0], to[1] - from[1], fluid, 15);
		}
		for (int i = 0, left = 3; i < 24 && left > 0; i++) {
			// In the middle, wherever nobody comes in.
			double a = 0.4 + i * 2.39996;
			if (!open(Math.cos(a) * (plan.middle - 1), Math.sin(a) * (plan.middle - 1), 4.2, 4.2)) continue;
			s.take(Math.cos(a) * (plan.middle - 1), Math.sin(a) * (plan.middle - 1), 7);
			fall(0, 0, Math.cos(a), Math.sin(a), fluid, 19);
			left--;
		}
	}

	/** From somewhere on an island in this direction: a small stream at the edge, and a long way down. */
	private void fall(double x, double z, double dx, double dz, String fluid, int deep) {
		double l = far(dx, dz), ux = dx / l, uz = dz / l;
		boolean ice = fluid.contains("ice");
		double edge = 0;
		for (double d = 0; d < 40; d += 0.25) if (s.solid((int) Math.round(x + ux * d), -1, (int) Math.round(z + uz * d))) edge = d;
		java.util.Set<Long> done = new java.util.HashSet<>();
		// A pool in a notch, and as many ends as there are columns.
		for (double i = -2.1; i <= 2.1; i += 0.35) for (double d = edge - 2.6 + Math.abs(i) * 0.9; d < edge + 4; d += 0.25) {
			int px = (int) Math.round(x + ux * d - uz * i), pz = (int) Math.round(z + uz * d + ux * i);
			if (s.solid(px, -1, pz)) {
				if (Math.abs(i) > 1.6 || !s.empty(px, 0, pz)) continue;
				s.set(px, -1, pz, fluid);
				if (!s.solid(px, -2, pz)) s.set(px, -2, pz, kit.soil);
				continue;
			}
			if (Math.abs(i) > 1.6 || !done.add(px * 4096L + pz) || !s.empty(px, -1, pz)) break;
			int length = (int) Math.round(deep - Math.abs(i) * 3.4 + Tones.grain(px, 7, pz) * 4);
			for (int y = 1; y <= length; y++) if (s.empty(px, -y, pz)) s.set(px, -y, pz, ice ? y > length / 2 ? "blue_ice" : fluid : fluid + "[level=8]");
			break;
		}
	}

	/** Whether this is far enough from the emeralds and from every way in. */
	boolean open(double x, double z, double gem, double way) {
		for (int[] e : plan.emeralds) if (far(e[0] - x, e[2] - z) < gem) return false;
		for (double[] w : ways) if (x * w[0] + z * w[1] > 0 && Math.abs(x * w[1] - z * w[0]) < way) return false;
		return s.free(x, z, 0);
	}

	// What grows here

	/** A tree, or whatever people have here instead of trees. */
	void tree(double x, double z, double size) {
		int px = (int) Math.round(x), pz = (int) Math.round(z);
		if (!s.solid(px, -1, pz)) return;
		switch (plan.theme) {
			case BLOSSOM -> trees.cherry(x, 0, z, 0.72 * size);
			case OASIS, COVE -> trees.palm(x, 0, z, 8 * size, Math.atan2(z, x) + any(-0.6, 0.6), 2 * size);
			case FROST -> trees.fir(x, 0, z, 11 * size, 2.9 * size, true, "dark_oak", "spruce", "spruce");
			case RUINS -> trees.oak(x, 0, z, 0.72 * size, "jungle_wood", "jungle", "jungle", "azalea");
			case EMBER -> spike(x, z, 8 * size, 1.3, "basalt", "polished_basalt");
			case ENDLESS -> spike(x, z, 7 * size, 1.1, "amethyst_block", "magenta_stained_glass");
			case CANDY -> lollipop(x, z, 7 * size, 2.9 * size);
			case PUMPKIN -> bare(x, 0, z, 11.5 * size);
			case NEON -> lamp(x, z, 8 * size);
			default -> trees.oak(x, 0, z, 0.66 * size, "oak_wood", "oak", "oak", "azalea");
		}
	}

	/** Crooked, without a single leaf, and every arm of it reaches up. */
	private void bare(double x, int y, double z, double high) {
		double a = any(0, Math.TAU), fx = x + Math.cos(a) * high * 0.16, fz = z + Math.sin(a) * high * 0.16, fork = y + high * 0.42;
		trees.wood(Forms.curve(new double[][] {{x, y - 1, z, 0.95}, {x, y + 0.6, z, 0.62}, {(x + fx) / 2, y + high * 0.22, (z + fz) / 2, 0.5}, {fx, fork, fz, 0.48}}, 5), "dark_oak_wood");
		for (int i = 0; i < 3; i++) {
			double b = a + 1.2 + i * 2.1, far = high * (0.36 - i * 0.05), up = high * (0.5 + i * 0.06), mx = fx + Math.cos(b) * far * 0.6, mz = fz + Math.sin(b) * far * 0.6, my = fork + up * 0.5;
			trees.wood(Forms.curve(new double[][] {{fx, fork, fz, 0.45}, {mx, my, mz, 0.4}, {fx + Math.cos(b) * far * 0.9, fork + up, fz + Math.sin(b) * far * 0.9, 0.35}}, 5), "dark_oak_wood");
			double e = b + 0.9;
			trees.wood(new double[][] {{mx, my, mz, 0.4}, {mx + Math.cos(e) * far * 0.6, my + up * 0.42, mz + Math.sin(e) * far * 0.6, 0.35}}, "dark_oak_wood");
		}
	}


	/** Three points of stone that lean apart. */
	void spike(double x, double z, double high, double wide, String body, String tip) {
		double turn = any(0, Math.TAU);
		for (int i = 0; i < 3; i++) {
			double a = turn + Math.TAU * i / 3, tall = high * (1 - i * 0.25), w = wide * (1 - i * 0.16), fx = x + Math.cos(a) * wide * 0.7 * Math.min(1, i), fz = z + Math.sin(a) * wide * 0.7 * Math.min(1, i);
			Forms.Form f = Forms.lean(Forms.turned(fx, fz, -1, tall, y -> w * Math.pow(Sketch.clamp(1 - y / (tall + 0.4), 0, 1), 0.8)), fx, 0, fz, a, 0.2 + i * 0.12);
			sculpt.make(f, fx - 5, 0, fz - 5, fx + 5, tall + 1, fz + 5, (px, y, pz, up, in) -> y > tall * 0.66 ? tip : body, false, false);
		}
	}

	private void lollipop(double x, double z, double high, double wide) {
		int px = (int) Math.round(x), pz = (int) Math.round(z);
		double cy = high + wide - 0.6, turn = s.random.nextInt(2) * Math.PI / 2, c = Math.cos(turn), sn = Math.sin(turn), thick = wide > 2.2 ? 1.2 : 0.6;
		String color = s.pick("magenta", "orange", "purple");
		s.column(px, 0, (int) high, pz, "white_concrete");
		sculpt.make((a, y, b) -> {
			double u = (a - px) * c + (b - pz) * sn, v = -(a - px) * sn + (b - pz) * c;
			return Math.max(far(u, y - cy) - wide, Math.abs(v) - thick);
		}, px - wide - 2, cy - wide - 1, pz - wide - 2, px + wide + 2, cy + wide + 1, pz + wide + 2, (a, y, b, up, in) -> {
			// Two colors that wind out of its middle.
			double u = (a - px) * c + (b - pz) * sn, d = far(u, y - cy), at = Math.atan2(y - cy, u) / Math.TAU + d / 3.4;
			return at - Math.floor(at) < 0.5 ? color + "_concrete" : "white_concrete";
		}, true, false);
	}

	/** A post that bends over, with a light at its end. */
	private void lamp(double x, double z, double high) {
		double a = Math.atan2(-z, -x), c = Math.cos(a), sn = Math.sin(a);
		trees.wood(Forms.curve(new double[][] {{x, -1, z, 0.4}, {x, high * 0.7, z, 0.4}, {x + c * 1.2, high, z + sn * 1.2, 0.4}, {x + c * 3, high + 0.2, z + sn * 3, 0.4}}, 6), "light_gray_concrete");
		s.set((int) Math.round(x + c * 3), (int) Math.round(high + 0.2) - 1, (int) Math.round(z + sn * 3), "sea_lantern");
	}

	/** One thing behind the diamonds, so every look has its own. */
	/** Something low that grows next to it, or lies there. */
	private void beside(double x, double z, double size) {
		int px = (int) Math.round(x), pz = (int) Math.round(z);
		if (!s.solid(px, -1, pz) || !s.empty(px, 0, pz)) return;
		switch (plan.theme) {
			case BLOSSOM -> bush(x, 0, z, 1.5 * size, 1.2 * size, "azalea", "flowering_azalea");
			case OASIS, COVE -> {
				if (size == 1) trees.palm(x, 0, z, 6, Math.atan2(z, x), 1.6);
				else rocks.outcrop(x, -0.8, z, 1.3, 1.3, kit.rock);
			}
			case FROST -> sculpt.make(Forms.lean(Forms.turned(x, z, -0.5, 4 * size, h -> 1.2 * size * (1 - h / (4.4 * size))), x, 0, z, Math.atan2(z, x), 0.25), x - 3, 0, z - 3, x + 3, 5, z + 3, (a, y, b, up, in) -> up > 0.4 ? "packed_ice" : "blue_ice", true, false);
			case EMBER -> sculpt.make(Forms.lean(Forms.turned(x, z, -0.5, 4 * size, h -> 1.1 * size * (1 - h / (4.4 * size))), x, 0, z, Math.atan2(z, x), -0.3), x - 3, 0, z - 3, x + 3, 5, z + 3, (a, y, b, up, in) -> "blackstone", true, true);
			case ENDLESS -> sculpt.make(Forms.lean(Forms.turned(x, z, -0.5, 3.4 * size, h -> size * (1 - h / (3.8 * size))), x, 0, z, Math.atan2(z, x), 0.3), x - 3, 0, z - 3, x + 3, 5, z + 3, (a, y, b, up, in) -> "amethyst_block", true, false);
			case CANDY -> sculpt.make(Forms.both(Forms.egg(x, 0, z, 1.4 * size, 1.9 * size, 1.4 * size), Forms.above(0)), x - 3, 0, z - 3, x + 3, 3, z + 3, (a, y, b, up, in) -> size == 1 ? "magenta_concrete" : "purple_concrete", true, false);
			case PUMPKIN -> {
				if (size == 1) bare(x, 0, z, 5.5);
				else s.set(px, 0, pz, "jack_o_lantern[facing=" + facing(-x, -z) + "]");
			}
			case NEON -> {
				s.column(px, 0, size == 1 ? 3 : 1, pz, "black_concrete");
				s.set(px, size == 1 ? 4 : 2, pz, "sea_lantern");
			}
			default -> bush(x, 0, z, 1.5 * size, 1.4 * size, "oak", "azalea");
		}
	}

	private void prop(double x, double z, double a) {
		int px = (int) Math.round(x), pz = (int) Math.round(z);
		switch (plan.theme) {
			case BLOSSOM -> {
				s.set(px, 0, pz, "polished_andesite");
				s.set(px, 1, pz, "andesite_wall");
				s.set(px, 2, pz, "polished_andesite");
				s.set(px, 3, pz, "shroomlight");
				mason.cone(px, 3.6, pz, 1.9, 2, Tones.of("polished_andesite"), "polished_andesite");
			}
			case COPPER -> gear(px, 3.2, pz, a, 3.6, true);
			case NEON -> {
				// A sign on two legs: an arrow that points at the diamonds.
				String[] sign = new String[][] {{"...m...", "..mmm..", ".mmmmm.", "...m...", "...m..."}, {"...m...", "..mmm..", ".mmmmm.", ".mmmmm.", "..m.m.."}, {".mmmmm.", "..mmm..", "...m...", "..mmm..", ".mmmmm."}, {"..mmm..", ".m...m.", ".m.m.m.", ".m...m.", "..mmm.."}}[Math.floorMod(px * 3 + pz * 5, 4)];
				for (int side : new int[] {-3, 3}) for (int y = 0; y < 3; y++) s.set((int) Math.round(x - Math.sin(a) * side), y, (int) Math.round(z + Math.cos(a) * side), "black_concrete");
				for (int h = 0; h < 7; h++) for (int u = -4; u <= 4; u++) {
					boolean rim = h == 0 || h == 6 || Math.abs(u) == 4, on = !rim && sign[h - 1].charAt(u + 3) == 'm';
					s.set((int) Math.round(x - Math.sin(a) * u), 3 + h, (int) Math.round(z + Math.cos(a) * u), rim ? "light_blue_concrete" : on ? "magenta_concrete" : "black_concrete");
				}
				for (int side : new int[] {-1, 1}) for (int u : new int[] {-2, 2}) s.light((int) Math.round(x + Math.cos(a) * side * 1.6 - Math.sin(a) * u), 6, (int) Math.round(z + Math.sin(a) * side * 1.6 + Math.cos(a) * u), 15);
			}
			case PUMPKIN -> gourd(x, z, 2.1);
			case RUINS -> {
				for (int i = -1; i <= 1; i++) s.column((int) Math.round(x - Math.sin(a) * i * 2), 0, 4 - Math.abs(i) * 2 + (i > 0 ? 1 : 0), (int) Math.round(z + Math.cos(a) * i * 2), "mossy_stone_bricks");
				s.set((int) Math.round(x), 5, (int) Math.round(z), "chiseled_stone_bricks");
			}
			case OASIS -> {
				for (int y = 0; y < 8; y++) s.set(px, y, pz, y == 7 ? "gold_block" : y == 0 ? "chiseled_sandstone" : "cut_sandstone");
			}
			case COVE -> {
				double half = 1.6;
				sculpt.make((qx, y, qz) -> {
					double u = -(qx - x) * Math.sin(a) + (qz - z) * Math.cos(a), w = (qx - x) * Math.cos(a) + (qz - z) * Math.sin(a);
					return Math.max(Math.max(Math.abs(u) - half - 0.6, Math.abs(w) - 1.1), Math.max(-y - 0.5, y - 1.6));
				}, x - 4, 0, z - 4, x + 4, 3, z + 4, (qx, y, qz, up, in) -> y == 1 ? "gold_block" : "spruce_planks", true, false);
			}
			default -> tree(x, z, 0.8);
		}
	}

	/** A pumpkin that nobody has carved yet. */
	private void gourd(double x, double z, double wide) {
		int px = (int) Math.round(x), pz = (int) Math.round(z), high = (int) Math.round(wide * 1.3);
		for (int y = 0; y < high; y++) {
			double w = wide + 0.35 - (y == high - 1 ? 0.7 : 0);
			for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (far(dx, dz) <= w) s.set(px + dx, y, pz + dz, (dx + dz & 1) == 0 ? "orange_concrete" : "orange_terracotta");
		}
		s.set(px, high, pz, "stripped_oak_wood");
	}

	/** A wheel with teeth that stands up, at this height and in this direction. */
	void gear(double x, double cy, double z, double a, double wide, boolean open) {
		int teeth = (int) Math.round(wide * 2.6);
		double c = Math.cos(a), sn = Math.sin(a);
		sculpt.make((px, y, pz) -> {
			double v = (px - x) * c + (pz - z) * sn, u = -(px - x) * sn + (pz - z) * c, d = far(u, y - cy), t = Math.atan2(y - cy, u) / Math.TAU * teeth, tooth = Math.abs(t - Math.round(t)) < 0.27 ? 0.9 : 0;
			double body = d - wide - tooth;
			if (open && d < wide - 1.2 && d > 0.9 && Math.abs(Math.sin(Math.atan2(y - cy, u) * 2)) * d > 0.6) return 1;
			return Math.max(body, Math.abs(v) - 0.55);
		}, x - wide - 2, Math.max(0, cy - wide - 2), z - wide - 2, x + wide + 2, cy + wide + 2, z + wide + 2, (px, y, pz, up, in) -> far(far(px - x, pz - z), y - cy) < 1 ? "gold_block" : far(far(px - x, pz - z), y - cy) > wide - 0.4 ? "waxed_weathered_cut_copper!" : "waxed_cut_copper!", true, false);
	}

	/** Grass in a few patches, and nothing where people build or wait. */
	private void grow() {
		String[] plants = switch (plan.theme) {
			case BLOSSOM -> new String[] {"pink_petals[flower_amount=2]", "pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]"};
			case RUINS -> new String[] {"short_grass", "fern", "fern"};
			case PUMPKIN -> new String[] {"short_grass", "leaf_litter[segment_amount=4]", "leaf_litter[segment_amount=3]"};
			case COPPER -> new String[] {"short_grass", "short_grass", "oxeye_daisy"};
			case OASIS, COVE -> new String[] {"short_dry_grass", "dead_bush"};
			case EMBER -> new String[] {"crimson_roots", "crimson_roots"};
			default -> new String[0];
		};
		if (plants.length == 0) return;
		s.disc(r, (x, z, d) -> {
			if (s.floor(x, z) != 0 || !s.empty(x, 0, z) || !kit.top.equals(s.get(x, -1, z)) || s.noise(x, z, 5, 33) < 0.32 || s.random.nextInt(5) > 1) return;
			for (Base b : plan.bases) if (far(x - b.x(), z - b.z()) < 3) return;
			s.set(x, 0, z, s.pick(plants));
		});
	}

	private void bridges() {
		String wood = switch (plan.theme) {
			case BLOSSOM -> "cherry";
			case OASIS -> "acacia";
			case RUINS -> "jungle";
			case EMBER -> "crimson";
			case ENDLESS -> "birch";
			case PUMPKIN -> "dark_oak";
			case NEON -> "warped";
			case FROST, COVE -> "spruce";
			default -> "oak";
		};
		for (Base b : plan.bases) {
			int[] from = b.at(0, BedPlan.FRONT - 1);
			double far = far(from[0], from[1]), stop = plan.middle - 1;
			span(from[0], 0, from[1], from[0] / far * stop, 0, from[1] / far * stop, 1.4, 1.5, wood + "_planks", wood + "_planks");
		}
	}

	/** Nobody sees where it comes from, but no corner is too dark to fight in. */
	private void lights() {
		int bright = is(Theme.EMBER) || is(Theme.ENDLESS) || is(Theme.PUMPKIN) || is(Theme.NEON) ? 13 : 10;
		for (int x = -r; x <= r; x += 5) for (int z = -r; z <= r; z += 5) if (s.solid(x, -1, z) && s.floor(x, z) == 0) s.light(x, 3, z, bright);
	}

	/** A few islands that nobody can reach, and clouds far below, so the sky isn't empty. */
	private void beyond() {
		int many = 5;
		double turn = any(0, Math.TAU);
		for (int i = 0; i < many; i++) {
			double a = turn + Math.TAU * i / many + any(-0.3, 0.3), x = Math.cos(a) * (r + 9), z = Math.sin(a) * (r + 9), wide = any(3, 4.4);
			int y = -8 + i * 7 % 15;
			land(x, z, wide * 1.4, round(x, z, wide, 41 + i), wide * 2.2, y);
			if (is(Theme.BLOSSOM)) trees.cherry(x, y, z, 0.62);
			else if (is(Theme.FROST)) trees.fir(x, y, z, 9, 2.5, true, "dark_oak", "spruce", "spruce");
			else if (is(Theme.RUINS) || is(Theme.COPPER)) trees.oak(x, y, z, 0.6, is(Theme.RUINS) ? "jungle_wood" : "oak_wood", is(Theme.RUINS) ? "jungle" : "oak", "azalea");
			else if (is(Theme.OASIS) || is(Theme.COVE)) trees.palm(x, y, z, 7, a, 2);
			else if (is(Theme.PUMPKIN)) bare(x, y, z, 7);
			else if (is(Theme.ENDLESS)) {
				sculpt.make(Forms.turned(x, z, y - 0.5, y + 5.5, h -> 1.2 * (1 - (h - y) / 6)), x - 3, y, z - 3, x + 3, y + 6, z + 3, (px, h, pz, up, in) -> in > 0.6 ? "pearlescent_froglight" : "magenta_stained_glass", true, false);
				s.light((int) x + 2, y + 2, (int) z, 14);
			}
		}
		if (is(Theme.COPPER)) clouds(4 + plan.teams / 2, r * 0.5, r + 4, -33);
	}
}
