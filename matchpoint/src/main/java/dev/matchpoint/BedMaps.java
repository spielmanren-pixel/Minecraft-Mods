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

	private BedMaps(Sketch s, BedPlan plan) {
		super(s);
		this.plan = plan;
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
		for (int i = 0; i < plan.diamonds.size(); i++) diamond(plan.diamonds.get(i)[0], plan.diamonds.get(i)[2]);
		middle();
		tidy();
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
			case RUINS -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "stone", "mossy_cobblestone", "stone"), "mossy_stone_bricks", "chiseled_stone_bricks", "mossy_stone_brick_wall", "lantern", "stone_bricks", "mossy_cobblestone", "mossy_stone_bricks",
				Tones.of("stone_bricks", "mossy_stone_bricks"), "stone_bricks");
			case EMBER -> new Kit("crimson_nylium", "netherrack", Tones.of("blackstone", "blackstone", "basalt", "netherrack", "netherrack"), "polished_blackstone_bricks", "chiseled_polished_blackstone", "polished_blackstone_wall", "lantern", "polished_blackstone_bricks", "blackstone", "polished_basalt",
				Tones.of("nether_bricks", "red_nether_bricks", "red_nether_bricks"), "polished_blackstone");
			case ENDLESS -> new Kit("end_stone", "end_stone", Tones.of("purpur_block", "end_stone", "end_stone", "end_stone"), "purpur_block", "purpur_pillar", "end_stone_brick_wall", "end_rod[facing=up]", "end_stone_bricks", "purpur_block", "purpur_pillar",
				Tones.of("purpur_block"), "purpur_pillar");
			case CANDY -> new Kit("pink_concrete", "pink_concrete", Tones.of("brown_terracotta"), "white_concrete", "red_concrete", "birch_fence", "lantern", "orange_terracotta", "white_concrete", "white_concrete",
				Tones.of("white_concrete"), "red_concrete");
			case PUMPKIN -> new Kit("grass_block", "dirt", Tones.of("deepslate", "cobbled_deepslate", "tuff", "stone"), "cobblestone", "polished_deepslate", "dark_oak_fence", "lantern", "dark_oak_planks", "cobblestone", "stripped_dark_oak_log",
				Tones.of("deepslate_tiles", "deepslate_bricks", "deepslate_bricks"), "dark_oak_planks");
			case NEON -> new Kit("gray_concrete", "gray_concrete", Tones.of("black_concrete"), "polished_andesite", "smooth_stone", "iron_bars", "sea_lantern", "black_concrete", "gray_concrete", "gray_concrete",
				Tones.of("gray_concrete"), "light_gray_concrete");
			case COVE -> new Kit("sand", "sandstone", Tones.of("deepslate", "tuff", "stone", "andesite", "sandstone"), "spruce_planks", "stripped_dark_oak_wood", "spruce_fence", "lantern", "oak_planks", "spruce_planks", "spruce_log",
				Tones.of("bamboo_mosaic"), "stripped_spruce_wood");
			case COPPER -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "stone", "stone"), "stone_bricks", "polished_andesite", "tuff_brick_wall", "lantern", "bricks", "stone_bricks", "polished_tuff",
				Tones.of("waxed_exposed_cut_copper", "waxed_cut_copper"), "waxed_weathered_cut_copper");
			default -> new Kit("grass_block", "dirt", Tones.of("deepslate", "tuff", "andesite", "stone"), "polished_andesite", "polished_blackstone", "stone_brick_wall", "lantern", "calcite", "stone_bricks", "dark_oak_log",
				Tones.of("deepslate_tiles"), "dark_oak_planks");
		};
	}

	private boolean is(Theme theme) {
		return plan.theme == theme;
	}

	// Land

	private void land(double cx, double cz, double wide, Forms.Flat shape, double deep, int y) {
		isle(cx, cz, wide, shape, deep, (x, z) -> y, kit.top, kit.soil, (x, b, z, light) -> {
			if (is(Theme.CANDY)) {
				// A layer cake: sponge, cream, and jam in between.
				int layer = Math.floorMod(-b + (int) Math.round(s.noise(x, z, 9, 15)), 7);
				return layer < 2 ? "white_concrete" : layer == 2 ? "red_concrete" : "brown_terracotta";
			}
			if (is(Theme.NEON)) {
				// Floors with a row of lit windows between them.
				int story = Math.floorMod(-b, 5);
				return story == 4 ? "gray_concrete" : story > 1 && Math.floorMod(x + z, 3) != 0 ? Tones.grain(x / 2, b / 5, z / 2) > 0.35 ? "ochre_froglight" : "light_blue_stained_glass" : "black_concrete";
			}
			return kit.rock.at(s, light, x, b / 3, z);
		});
	}

	// A team's island

	private void base(Base b, String color) {
		Mason.Plot p = new Mason.Plot(s, b.x(), 0, b.z(), b.turn());
		land(b.x(), b.z(), BedPlan.BACK + 3, (x, z) -> {
			double[] q = in(b, x, z);
			double wide = BedPlan.wide((int) Math.round(q[1]));
			return (wide < 0 ? 1 : Math.abs(q[0]) - wide) - s.noise(x, z, 3.6, 5) * 0.9;
		}, 14, 0);
		// One way, from the forge past the bed to the front.
		for (int z = -7; z <= BedPlan.FRONT; z++) for (int x = -1; x <= 1; x++) if (p.get(x, -1, -z) != null) top(p, x, z, kit.path);
		house(p, color);
		for (int side : new int[] {-1, 1}) shop(p, side, color);
		rug(p, color);
		p.set(BedPlan.Spot.CHEST.x, 0, -BedPlan.Spot.CHEST.z, "chest[facing=south]");
		p.set(BedPlan.Spot.ENDER.x, 0, -BedPlan.Spot.ENDER.z, "ender_chest[facing=south]");
		flag(p, -7, -9, color);
		int[] back = b.at(7, -10), side = b.at(-8, 4);
		tree(back[0], back[1], 1);
		tree(side[0], side[1], 0.8);
		for (int x : new int[] {-3, 3}) if (p.get(x, -1, -10) != null || p.get(x, -1, -9) != null) {
			int z = p.get(x, -1, -9) != null ? 9 : 10;
			top(p, x, z, kit.trim);
			p.set(x, 0, -z, kit.lamp);
		}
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

	/** The team's color all around the bed. */
	private void rug(Mason.Plot p, String color) {
		for (int x = -3; x <= 3; x++) for (int z = 1; z <= 8; z++) {
			boolean rim = Math.abs(x) == 3 || z == 1 || z == 8;
			top(p, x, z, rim ? color + "_concrete" : x == 0 && (z == 4 || z == 5) ? kit.trim : kit.path);
		}
		p.set(0, 0, -BedPlan.Spot.FOOT.z, color + "_bed[facing=south,part=foot]");
		p.set(0, 0, -BedPlan.Spot.HEAD.z, color + "_bed[facing=south,part=head]");
	}

	/** Cloth over a counter, tied to the house on one side and to two posts on the other. */
	private void shop(Mason.Plot p, int side, String color) {
		for (int z = -7; z <= -1; z++) for (int x = 5; x <= 9; x++) top(p, side * x, z, x == 5 || x == 9 || z == -7 || z == -1 ? kit.trim : kit.path);
		for (int z = -8; z <= 0; z++) for (int x = 4; x <= 10; x++) {
			boolean rim = z == -8 || z == 0;
			p.set(side * x, x < 6 ? 5 : x < 8 ? 4 : x < 10 ? 3 : 2, -z, x == 10 && Math.floorMod(z, 2) == 0 ? null : (rim || x == 10 ? "white".equals(color) ? "light_gray" : "white" : color) + "_wool");
		}
		for (int z : new int[] {-7, -1}) for (int y = 0; y < 3; y++) p.set(side * 9, y, -z, kit.post);
		for (int y = 0; y < 5; y++) p.set(side * 5, y, 1, kit.post);
		for (int z = -5; z <= -3; z++) p.set(side * 9, 0, -z, z == -4 ? kit.trim : "barrel[facing=up]");
		p.set(side * 9, 1, 4, kit.lamp);
	}

	/** Cloth in the wind on a tall pole, to find the way home. */
	private void flag(Mason.Plot p, int x, int z, String color) {
		if (p.get(x, -1, -z) == null) top(p, x, z, kit.soil);
		for (int y = 0; y < 13; y++) p.set(x, y, -z, y == 0 ? kit.trim : kit.post);
		for (int i = 1; i <= 5; i++) for (int y = 0; y < 3; y++) {
			int bend = (int) Math.round(Math.sin(i * 1.1) * 0.8);
			p.set(x - i, 9 + y + (i > 3 ? -1 : 0), -z + bend, color + "_wool");
		}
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
				// Deep snow on it.
				int[] mid = {p.wx(0, 10), p.wz(0, 10)};
				for (int x = mid[0] - 8; x <= mid[0] + 8; x++) for (int z = mid[1] - 8; z <= mid[1] + 8; z++) for (int y = high + 9; y > high; y--) {
					String on = s.get(x, y, z);
					if (on == null) continue;
					if (on.startsWith("spruce")) s.set(x, y, z, "snow_block");
					break;
				}
			}
			case RUINS -> {
				for (int x = -5; x <= 5; x++) for (int v = 6; v <= 14; v++) {
					double whole = s.noise(p.wx(x, v), p.wz(x, v), 3, 60) + (v - 10) * 0.12 + x * 0.05;
					if (whole < -0.25) continue;
					p.set(x, high, v, kit.roof.at(s, 0.5, p.wx(x, v), 0, p.wz(x, v)));
					if ((Math.abs(x) == 5 || v == 6 || v == 14) && whole > 0.1) p.set(x, high + 1, v, "mossy_stone_brick_slab");
				}
				double[] top = at(p, 2, 12);
				trees.oak(top[0], high, top[1], 0.55, "jungle_wood", "jungle", "jungle", "azalea");
			}
			case EMBER -> {
				tiled(p, 0, 10, 5.4, 4.6, high, 7, 0, kit.roof, kit.edge);
				for (int x : new int[] {-5, 5}) for (int v : new int[] {6, 14}) {
					double[] c = at(p, x, v);
					sculpt.make(Forms.along(Forms.curve(new double[][] {{c[0], high, c[1], 0.8}, {c[0] + (c[0] - at(p, 0, 10)[0]) * 0.25, high + 2, c[1] + (c[1] - at(p, 0, 10)[1]) * 0.25, 0.6}, {c[0] + (c[0] - at(p, 0, 10)[0]) * 0.2, high + 4.4, c[1] + (c[1] - at(p, 0, 10)[1]) * 0.2, 0.3}}, 4)), c[0] - 3, high - 1, c[1] - 3, c[0] + 3, high + 6, c[1] + 3, (x1, y, z, up, in) -> "polished_blackstone");
				}
			}
			case ENDLESS -> {
				// Wider and wider, the way they build out there.
				for (int up = 0; up < 3; up++) for (int x = -4 - up; x <= 4 + up; x++) for (int v = 7 - up; v <= 13 + up; v++) {
					boolean rim = Math.abs(x) == 4 + up || v == 7 - up || v == 13 + up;
					if (up == 0 || rim) p.set(x, high + up, v, up == 2 ? "purpur_block" : up == 1 ? "end_stone_bricks" : "purpur_block");
				}
				for (int x : new int[] {-6, 6}) for (int v : new int[] {5, 15}) p.set(x, high + 3, v, "end_rod[facing=up]");
			}
			case CANDY -> {
				mason.gableEnds(g, -6, 0, 0, 8, high, 5, 1.2, Mason.STRAIGHT, "orange_terracotta", null);
				for (int v = 6; v <= 14; v++) for (int x = -6; x <= 6; x++) {
					int y = high + 5 - Math.abs(x);
					boolean end = v == 6 || v == 14;
					p.set(x, y, v, end ? Math.floorMod(x, 2) == 0 ? "red_concrete" : "white_concrete" : "white_concrete");
					if (!end && Math.abs(x) < 6) p.set(x, y - 1, v, "white_concrete");
					// Icing that ran over the edge, and drops on top.
					if (Math.abs(x) == 6 && s.random.nextInt(3) == 0) p.add(x, y - 1, v, "white_concrete");
					if (!end && Math.abs(x) == 3 && v % 3 == 1) p.set(x, y + 1, v, new String[] {"lime", "yellow", "light_blue"}[Math.floorMod(v + x, 3)] + "_concrete");
				}
			}
			case PUMPKIN -> {
				mason.gableEnds(g, -6, 0, 0, 8, high, 8, 1, Mason.SWEPT, "dark_oak_planks", "stripped_dark_oak_log");
				mason.gable(g, -6, 0, 0, 8, high, 8, 1, 0.8, Mason.SWEPT, kit.roof, kit.edge);
				for (int y = high; y < high + 8; y++) p.set(3, y, 12, "cobblestone");
				p.set(3, high + 8, 12, "campfire");
				p.set(0, high + 2, 7, "orange_stained_glass");
			}
			case NEON -> {
				for (int x = -5; x <= 5; x++) for (int v = 6; v <= 14; v++) {
					boolean rim = Math.abs(x) == 5 || v == 6 || v == 14;
					p.set(x, high, v, rim ? color + "_concrete" : "gray_concrete");
					if (rim) p.set(x, high + 1, v, "black_concrete");
				}
				for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) p.set(x, high + 2 + y, 7, Math.abs(x) == 3 || y == 0 || y == 3 ? "black_concrete" : "ochre_froglight");
				for (int y = 0; y < high; y++) for (int x : new int[] {-4, 4}) p.set(x, y, 7, y < high - 1 ? "sea_lantern" : "black_concrete");
			}
			case COVE -> {
				mason.gableEnds(p, -4, 7, 4, 13, high, 4, 1.8, Mason.SWEPT, "oak_planks", null);
				mason.gable(p, -4, 7, 4, 13, high, 4, 1.8, 1.4, Mason.SWEPT, kit.roof, kit.edge);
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
					p.set(x, high + y, v, end ? kit.edge : kit.roof.at(s, 0.5, p.wx(x, v), y, p.wz(x, v)));
				}
				for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) if (far(x, y * 1.12) < 4.3) p.set(x, high + y, 7, y == 0 ? "polished_tuff" : "bricks");
				for (int y = high; y < high + 9; y++) p.set(3, y, 12, "bricks");
				p.set(3, high + 9, 12, "waxed_cut_copper");
				p.set(3, high + 10, 12, "campfire");
			}
		}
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

	private void diamond(int cx, int cz) {
		land(cx, cz, 8, blot(cx, cz, 5.4, 0.12, 8), 10, 0);
		pad(cx, cz, "diamond_block", "light_blue_concrete");
		double a = Math.atan2(cz, cx), x = cx + Math.cos(a) * 4, z = cz + Math.sin(a) * 4;
		prop(x, z, a);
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
		land(0, 0, size + 3, blot(0, 0, size + 0.5, 0.08, 4), 19, 0);
		s.disc(size - 0.6, (x, z, d) -> {
			double arm = 9;
			for (Base b : plan.bases) if (x * b.x() + z * b.z() > 0) arm = Math.min(arm, Sketch.fromLine(x, z, 0, 0, b.x(), b.z()));
			if (arm <= 1.45) s.set(x, -1, z, kit.path);
		});
		new BedHeroes(this, size - 7).draw(plan.theme);
		for (int[] at : plan.emeralds) {
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 5; y++) s.clear(at[0] + x, y, at[2] + z);
			pad(at[0], at[2], "emerald_block", "lime_concrete");
			s.light(at[0], 4, at[2], 14);
		}
		// Something green, or whatever stands for it here, between the ways.
		int put = 0;
		for (int i = 0; i < 40 && put < 2; i++) {
			// Behind whatever stands in the middle, which looks south.
			double a = -Math.PI / 2 + (i % 2 == 0 ? 1 : -1) * (0.25 + i * 0.035), d = size - 2.4, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (!open(x, z, 4.6, 3)) continue;
			s.take(x, z, 6);
			tree(x, z, 0.75);
			put++;
		}
	}

	/** Whether this is far enough from the emeralds and from every way in. */
	private boolean open(double x, double z, double gem, double way) {
		for (int[] e : plan.emeralds) if (far(e[0] - x, e[2] - z) < gem) return false;
		for (Base b : plan.bases) if (x * b.x() + z * b.z() > 0 && Sketch.fromLine((int) x, (int) z, 0, 0, b.x(), b.z()) < way) return false;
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
			case PUMPKIN -> bare(x, 0, z, 9 * size);
			case NEON -> lamp(x, z, 8 * size);
			default -> trees.oak(x, 0, z, 0.66 * size, "oak_wood", "oak", "oak", "azalea");
		}
	}

	/** Thin, crooked, and without a single leaf. */
	private void bare(double x, int y, double z, double high) {
		double a = any(0, Math.TAU), kx = x + Math.cos(a) * 1.4, kz = z + Math.sin(a) * 1.4;
		double[][] trunk = Forms.curve(new double[][] {{x, y - 1, z, 0.7}, {x, y + 1, z, 0.5}, {kx, y + high * 0.5, kz, 0.45}, {x, y + high, z, 0.35}}, 6);
		trees.wood(trunk, "dark_oak_wood");
		for (int i = 0; i < 4; i++) {
			double b = a + i * 2.1 + 1, far = high * (0.42 - i * 0.05);
			double[] at = trunk[(int) ((0.42 + i * 0.14) * (trunk.length - 1))];
			trees.wood(Forms.curve(new double[][] {{at[0], at[1], at[2], 0.35}, {at[0] + Math.cos(b) * far * 0.7, at[1] + 0.4, at[2] + Math.sin(b) * far * 0.7, 0.3}, {at[0] + Math.cos(b + 0.3) * far, at[1] + far * 0.6, at[2] + Math.sin(b + 0.3) * far, 0.3}}, 5), "dark_oak_wood");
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
		double cy = high + wide - 0.6, turn = s.random.nextInt(2) * Math.PI / 2, c = Math.cos(turn), sn = Math.sin(turn);
		String color = s.pick("red", "light_blue", "lime", "yellow");
		s.column(px, 0, (int) high, pz, "white_concrete");
		sculpt.make((a, y, b) -> {
			double u = (a - px) * c + (b - pz) * sn, v = -(a - px) * sn + (b - pz) * c;
			return Math.max(far(u, y - cy) - wide, Math.abs(v) - 0.6);
		}, px - wide - 1, cy - wide - 1, pz - wide - 1, px + wide + 1, cy + wide + 1, pz + wide + 1, (a, y, b, up, in) -> {
			double u = (a - px) * c + (b - pz) * sn, swirl = Math.atan2(y - cy, u) / Math.TAU + far(u, y - cy) / 4.2;
			return Math.floorMod((int) Math.floor(swirl * 3), 2) == 0 ? "white_concrete" : color + "_concrete";
		}, true, false);
	}

	/** A post that bends over, with a light at its end. */
	private void lamp(double x, double z, double high) {
		double a = Math.atan2(-z, -x), c = Math.cos(a), sn = Math.sin(a);
		trees.wood(Forms.curve(new double[][] {{x, -1, z, 0.4}, {x, high * 0.7, z, 0.4}, {x + c * 1.2, high, z + sn * 1.2, 0.4}, {x + c * 3, high + 0.2, z + sn * 3, 0.4}}, 6), "light_gray_concrete");
		s.set((int) Math.round(x + c * 3), (int) Math.round(high + 0.2) - 1, (int) Math.round(z + sn * 3), "sea_lantern");
	}

	/** One thing behind the diamonds, so every look has its own. */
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
				for (double t = 0; t < Math.TAU; t += 0.1) s.set((int) Math.round(x - Math.sin(a) * Math.cos(t) * 3.4), (int) Math.round(3.2 + Math.sin(t) * 3.4), (int) Math.round(z + Math.cos(a) * Math.cos(t) * 3.4), "light_blue_concrete");
			}
			case PUMPKIN -> {
				sculpt.make((qx, y, qz) -> {
					double t = Math.atan2(qz - z, qx - x);
					return Forms.egg(x, 1.2, z, 2.1, 1.8, 2.1).at(qx, y, qz) + 0.25 * (1 - Math.abs(Math.cos(t * 4)));
				}, x - 3, 0, z - 3, x + 3, 4, z + 3, (qx, y, qz, up, in) -> "orange_concrete", true, false);
				s.set(px, 3, pz, "stripped_oak_wood");
			}
			default -> tree(x, z, 0.8);
		}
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
			case BLOSSOM -> new String[] {"short_grass", "pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]"};
			case RUINS -> new String[] {"short_grass", "fern", "fern"};
			case PUMPKIN -> new String[] {"short_grass", "dead_bush", "short_grass"};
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
			land(x, z, wide * 1.4, blot(x, z, wide, 0.2, 41 + i), wide * 2.2, y);
			if (is(Theme.BLOSSOM)) trees.cherry(x, y, z, 0.6);
			else if (is(Theme.FROST)) trees.fir(x, y, z, 9, 2.5, true, "dark_oak", "spruce", "spruce");
			else if (is(Theme.RUINS) || is(Theme.COPPER)) trees.oak(x, y, z, 0.6, is(Theme.RUINS) ? "jungle_wood" : "oak_wood", is(Theme.RUINS) ? "jungle" : "oak", "azalea");
			else if (is(Theme.OASIS) || is(Theme.COVE)) trees.palm(x, y, z, 7, a, 2);
			else if (is(Theme.PUMPKIN)) bare(x, y, z, 7);
		}
		if (!is(Theme.EMBER) && !is(Theme.ENDLESS)) clouds(6 + plan.teams / 2, r * 0.3, r + 8, -21);
	}
}
