package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Paints a picture of a place the way the game shows it: its light, its shadows in the corners, and sixteen dots to a
 * block. It works out every dot by itself, so it needs neither a world nor a graphics card, and none of the game's own
 * pictures.
 */
final class Painter {
	/** What the blocks look like from far away: a color, and whatever has it. */
	private static final String COLORS = "6A8A2C acacia_leaves A85A32 acacia_planks 676056 acacia_wood 8561BF amethyst_block B48AE0 amethyst_cluster large_amethyst_bud medium_amethyst_bud "
			+ "888889 andesite 444444 anvil 667A30 azalea flowering_azalea 5A732C azalea_leaves 5D9013 bamboo 7F9039 bamboo_block C1AD50 bamboo_mosaic bamboo_planks 86643A barrel 505156 "
			+ "basalt 555555 bedrock FCE577 bell 6F8D33 big_dripleaf 6A8B45 birch_leaves D8D7D2 birch_log birch_wood C0AF79 birch_planks 251610 black_terracotta "
			+ "2A2328 blackstone 5A5A5E blast_furnace 74A7FD blue_ice 2FA8E0 blue_orchid 4A3B5B blue_terracotta D1CEB3 bone_block 755E3B bookshelf CF5B9F brain_coral "
			+ "brain_coral_block brain_coral_fan 7A6A5A brewing_stand 966153 bricks 9A755C brown_mushroom 957050 brown_mushroom_block 4D3323 brown_terracotta A51AA2 "
			+ "bubble_coral bubble_coral_block bubble_coral_fan 8460BA budding_amethyst 5A8A3A bush potted_bamboo potted_cactus potted_cherry_sapling "
			+ "potted_cornflower potted_dandelion potted_fern potted_pink_tulip potted_red_mushroom potted_spruce_sapling potted_white_tulip 587F2C cactus D03A78 "
			+ "cactus_flower F0E8E0 cake DFE0DC calcite D98A3A campfire E8CBA0 candle 9A7B50 cartography_table loom C67618 carved_pumpkin pumpkin 494849 cauldron "
			+ "water_cauldron 6A7A2A cave_vines cave_vines_plant E5ADC2 cherry_leaves E2B2AC cherry_planks 36202C cherry_wood A2782E chest 8A6A42 chiseled_bookshelf "
			+ "363636 chiseled_deepslate 777677 chiseled_stone_bricks 5E6259 chiseled_tuff_bricks A88CAA chorus_flower 6B4A6B chorus_plant A0A6B3 clay 8A8A88 "
			+ "closed_eyeblossom 101010 coal_block 4D4D50 cobbled_deepslate 7A7A7A cobblestone E4E9EA cobweb 70502C composter 4A6BD0 cornflower 404040 "
			+ "cracked_deepslate_bricks 343434 cracked_deepslate_tiles 2C252B cracked_polished_blackstone_bricks 767575 cracked_stone_bricks 7A5A38 crafting_table "
			+ "8F2C22 crimson_fungus 821F1F crimson_nylium 653046 crimson_planks 7E0E22 crimson_roots 5C1A1D crimson_stem 2A0A52 crying_obsidian DACE9F "
			+ "chiseled_sandstone cut_sandstone smooth_sandstone 565B5B cyan_terracotta FFD83A dandelion 3E7A20 dark_oak_leaves 3C2E1A dark_oak_log dark_oak_wood "
			+ "422B14 dark_oak_planks 335B4B dark_prismarine 82745E daylight_detector 8A6B38 dead_bush 8C5340 decorated_pot flower_pot 505052 deepslate 464646 "
			+ "deepslate_bricks 363637 deepslate_tiles 62EDE4 diamond_block BCBCBC diorite polished_diorite 866043 coarse_dirt dirt rooted_dirt 947A41 dirt_path "
			+ "32381E dried_kelp_block 866B5C dripstone_block pointed_dripstone 2ACB57 emerald_block 5A2A30 enchanting_table F5EFE6 end_rod DBDE9E end_stone DAE0A2 "
			+ "end_stone_bricks 2A3B3D ender_chest 52300F farmland F0A030 fire A3232E fire_coral fire_coral_block fire_coral_fan 6A7A3A firefly_bush 7C6A55 "
			+ "flowering_azalea_leaves 6E6E6E furnace 382B26 gilded_blackstone CFE6EA glass glass_pane F6D03D gold_block 908769 gold_ore 956755 granite "
			+ "polished_granite 79A548 grass_block 847F7F gravel 392A23 gray_terracotta 4C532A green_terracotta 8A8A8A grindstone A1745B hanging_roots A68B0C hay_block FBB934 honey_block "
			+ "E5952B honeycomb_block D8C742 horn_coral horn_coral_block horn_coral_fan 91B7FD ice 888B87 iron_bars DCDCDC iron_block 4A4F60 iron_chain CACACA "
			+ "iron_trapdoor E09A2A jack_o_lantern 3F8F16 jungle_leaves 554419 jungle_log jungle_wood A07350 jungle_planks 3A7A2A kelp kelp_plant seagrass 7C6036 "
			+ "ladder E8B35A lantern 1E438C lapis_block E8741C lava C86A2A lava_cauldron AE8A52 lectern FF00FF barrier light 716C89 light_blue_terracotta 876A61 "
			+ "light_gray_terracotta C06B4F lightning_rod copper_block copper_grate cut_copper D7966A copper_bulb 997F55 piston E8F0E8 lily_of_the_valley 208030 lily_pad 677534 lime_terracotta 929297 lodestone AE36A4 "
			+ "magenta_shulker_box 95586C magenta_terracotta 8E3F1F magma_block 5E9A2E mangrove_leaves 534329 mangrove_log mangrove_wood 753630 mangrove_planks "
			+ "4B3C2A mangrove_roots 71922A melon 596D2D moss_block moss_carpet 6E775C mossy_cobblestone mossy_cobblestone_wall 737963 mossy_stone_bricks 3C393D mud "
			+ "89674F mud_brick mud_bricks 463B2D muddy_mangrove_roots CBC4B9 mushroom_stem 6F6265 mycelium 2C151A nether_brick nether_bricks 720202 "
			+ "nether_wart_block 612626 netherrack 6A4A36 jukebox note_block 4E8A2C oak_leaves 6D5532 oak_log oak_wood A2824E oak_planks 0F0A18 obsidian FAF5CE "
			+ "ochre_froglight A15325 orange_terracotta E08030 orange_tulip 8DB4FA packed_ice 8E6A4F packed_mud 6B726A pale_moss_block pale_moss_carpet 747A72 "
			+ "pale_oak_leaves E3D9D8 pale_oak_planks 574D4B pale_oak_wood F5F0EF pearlescent_froglight C88AC0 lilac peony rose_bush F7B4DA pink_petals A14E4E "
			+ "pink_terracotta E8B8E0 pink_tulip 5C3F18 podzol 848785 polished_andesite 58585B polished_basalt 353038 chiseled_polished_blackstone "
			+ "polished_blackstone 302A32 polished_blackstone_brick polished_blackstone_bricks 484849 polished_deepslate D03A2A poppy 6A9A3A potatoes B88AE0 allium "
			+ "potted_allium E8E8D8 azure_bluet oxeye_daisy potted_oxeye_daisy C83A2A potted_poppy potted_red_tulip 639C97 prismarine 63AB9E prismarine_brick "
			+ "prismarine_bricks 67209C purple_shulker_box 764656 purple_terracotta A97DA9 purpur_block purpur_pillar EBE5DE chiseled_quartz_block quartz_block "
			+ "quartz_pillar smooth_quartz 9A694F raw_copper_block DDA92E raw_gold_block D94B43 red_mushroom C82E2D red_mushroom_block 450709 red_nether_brick "
			+ "red_nether_bricks BE6621 red_sand BA6320 cut_red_sandstone red_sandstone smooth_red_sandstone 8F3D2E red_terracotta C0302A red_tulip B01505 "
			+ "redstone_block E8B070 redstone_lamp DBCFA3 sand D8CB9B sandstone ACC7BE sea_lantern 5E6B2A sea_pickle C8A868 short_dry_grass tall_dry_grass 7CA84B "
			+ "fern large_fern short_grass tall_grass F09246 shroomlight C8C8C8 skeleton_skull 70C05B slime_block 393A47 smithing_table 5A5550 smoker 48484E "
			+ "smooth_basalt 9F9F9F smooth_stone F9FEFE snow snow_block 4FC3C9 soul_campfire 6ED6DB soul_lantern 513E32 soul_soil CF619F spore_blossom 3E6240 "
			+ "spruce_leaves 3A2510 spruce_log spruce_wood 725430 spruce_planks 7E7E7E stone 7A7979 stone_bricks 606060 polished_blackstone_button stone_button "
			+ "AF5D3C stripped_acacia_log stripped_acacia_wood C1AE50 stripped_bamboo_block C4B076 stripped_birch_log C5B077 stripped_birch_wood 483823 "
			+ "stripped_dark_oak_log stripped_dark_oak_wood AB8454 stripped_jungle_log stripped_jungle_wood 7A3B36 stripped_mangrove_log stripped_mangrove_wood "
			+ "B19056 stripped_oak_log stripped_oak_wood F5EEEC stripped_pale_oak_wood 735934 stripped_spruce_log stripped_spruce_wood 95C065 sugar_cane D9CC9F "
			+ "suspicious_sand 3A8A3A tall_seagrass E2AA9E target 985E43 terracotta 3157CF tube_coral tube_coral_block tube_coral_fan 6C6D66 tuff 62675F "
			+ "chiseled_tuff polished_tuff tuff_bricks E4E0C0 turtle_egg E5F4E4 verdant_froglight 4F7F2A vine FFD866 wall_torch 149085 nether_sprouts warped_fungus "
			+ "warped_roots 2B7265 warped_nylium 2B6863 warped_planks 3A3A4E warped_stem 167779 warped_wart_block 3A66D8 water A17D67 exposed_copper exposed_copper_trapdoor exposed_cut_copper 52A284 "
			+ "oxidized_copper oxidized_cut_copper 6C996E weathered_copper weathered_cut_copper 8A0A0A weeping_vines weeping_vines_plant "
			+ "B8A040 beetroots carrots wheat D1B1A1 white_terracotta E8F0E0 white_tulip 2A2A20 wither_rose BA8523 yellow_terracotta ";
	private static final Map<String, double[]> colors = new java.util.concurrent.ConcurrentHashMap<>();
	/** Plants and the like are two flat pictures that cross. */
	private static final Set<String> CROSS = Set.of(("allium amethyst_cluster azure_bluet beetroots blue_orchid brain_coral brown_mushroom bubble_coral bush cactus_flower carrots cave_vines_plant "
			+ "closed_eyeblossom cobweb cornflower crimson_fungus crimson_roots dandelion dead_bush fern fire fire_coral firefly_bush hanging_roots horn_coral kelp "
			+ "kelp_plant large_amethyst_bud large_fern lilac lily_of_the_valley medium_amethyst_bud nether_sprouts orange_tulip oxeye_daisy peony pink_tulip poppy "
			+ "potatoes red_mushroom red_tulip rose_bush sea_pickle seagrass short_dry_grass short_grass spore_blossom sugar_cane tall_dry_grass tall_grass "
			+ "tall_seagrass tube_coral warped_fungus warped_roots weeping_vines_plant wheat white_tulip wither_rose")
					.split(" "));

	static {
		double[] now = null;
		for (String word : COLORS.split(" ")) {
			if (word.matches("[0-9A-F]{6}"))
				now = rgb(Integer.parseInt(word, 16));
			else
				colors.put(word, now);
		}
		String[] dyes = "white light_gray gray black brown red orange yellow lime green cyan light_blue blue purple magenta pink".split(" ");
		int[] wool = {0xEAECED, 0x8E8E87, 0x3F4448, 0x15151A, 0x724829, 0xA12723, 0xF17614, 0xF9C628, 0x70B91A, 0x546D1B, 0x158A91, 0x3AAFD9, 0x35399D, 0x7A2AAD, 0xBE45B4, 0xEE8DAC};
		for (String what : "_wool _carpet _banner _wall_banner _concrete _concrete_powder _stained_glass _stained_glass_pane _glazed_terracotta _bed _candle".split(" "))
			for (int i = 0; i < 16; i++) colors.put(dyes[i] + what, rgb(wool[i]));
	}

	/** One kind of block. */
	private static final class Mat {
		String spec, name;
		int[][] tex = new int[3][];
		double[][] boxes = FULL;
		boolean liquid, glow, skip, cross, leaf, clear, whole = true, twoSided, stepped;
		/** 1 and 2 for a log that lies down. */
		int emit, block, axis;
		int[] crossTex;
		double alpha = 1;
	}

	/** Where a look ends. */
	private static final class Hit {
		double t;
		Mat m;
		int x, y, z, axis, sign, texel;
		boolean cross;
	}

	private static final double[][] FULL = {{0, 0, 0, 1, 1, 1}};
	private static final double[] AIR = {15, 0, 1};
	private final List<Mat> mats = new ArrayList<>();
	private final int X0, Y0, Z0, NX, NY, NZ;
	private final short[] grid;
	private final byte[] sky, lit;
	private final double TIME, DAY;
	private final double[] SKYTINT, HZ, ZN, GRASS, LEAF, WATER;
	/** Blocks that no color is known of. There shouldn't be any. */
	final Set<String> unknown = new java.util.TreeSet<>();

	/**
	 * @param blocks where what is, as {@link Sketch} has it
	 * @param time of the day, as the game counts it
	 * @param tint the colors of grass, leaves and water, and of the sky far away and above when it isn't the usual one
	 */
	Painter(Map<Long, String> blocks, double time, int... tint) {
		TIME = time;
		double d = time / 24000 - 0.25;
		d -= Math.floor(d);
		double turn = d + (0.5 - Math.cos(d * Math.PI) / 2 - d) / 3, high = Math.cos(turn * Math.PI * 2) * 2, f = clamp(high + 0.5);
		DAY = clamp(high + 0.2) * 0.8 + 0.2;
		SKYTINT = mix(new double[] {0.55, 0.62, 1}, new double[] {1, 1, 1}, f);
		double[] far = mix(rgb(0x0B0E18), rgb(0xC0D8FF), f * 0.94 + 0.06), above = mix(rgb(0x05070F), rgb(0x78A7FF), f);
		HZ = tint.length > 3 ? mix(far, rgb(tint[3]), 0.55) : far;
		ZN = tint.length > 4 ? mix(above, rgb(tint[4]), 0.55) : above;
		GRASS = mul(rgb(tint[0]), 0.76);
		LEAF = mul(rgb(tint[1]), 0.66);
		WATER = rgb(tint[2]);
		int[] lo = {9999, 9999, 9999}, hi = {-9999, -9999, -9999};
		for (Map.Entry<Long, String> e : blocks.entrySet()) {
			if (e.getValue().equals("barrier")) continue;
			int[] p = {Sketch.x(e.getKey()), Sketch.y(e.getKey()), Sketch.z(e.getKey())};
			for (int i = 0; i < 3; i++) {
				lo[i] = Math.min(lo[i], p[i]);
				hi[i] = Math.max(hi[i], p[i]);
			}
		}
		X0 = lo[0] - 1;
		Y0 = lo[1] - 1;
		Z0 = lo[2] - 1;
		NX = hi[0] - X0 + 2;
		NY = hi[1] - Y0 + 2;
		NZ = hi[2] - Z0 + 2;
		grid = new short[NX * NY * NZ];
		Map<String, Short> ids = new HashMap<>();
		blocks.forEach((at, spec) -> {
			if (spec.equals("barrier")) return;
			grid[idx(Sketch.x(at) - X0, Sketch.y(at) - Y0, Sketch.z(at) - Z0)] = ids.computeIfAbsent(spec.startsWith("barrier") ? "water" : spec, s -> {
				mats.add(make(s));
				return (short) mats.size();
			});
		});
		sky = new byte[grid.length];
		lit = new byte[grid.length];
		light();
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	/**
	 * One picture, line by line, as 0xRRGGBB.
	 *
	 * @param cam where the eye is, and what it looks at
	 * @param fov how much it sees, in degrees from top to bottom
	 * @param fine how many looks go into a dot, across and down
	 */
	int[] paint(int w, int h, double[] cam, double fov, int fine) {
		double fx = cam[3] - cam[0], fy = cam[4] - cam[1], fz = cam[5] - cam[2], fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
		fx /= fl;
		fy /= fl;
		fz /= fl;
		double rl = Math.hypot(fz, fx), rx = -fz / rl, rz = fx / rl, ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy, wide = Math.tan(Math.toRadians(fov) / 2);
		int[] out = new int[w * h];
		double[] sum = new double[3];
		for (int j = 0; j < h; j++)
			for (int i = 0; i < w; i++) {
				Arrays.fill(sum, 0);
				for (int q = 0; q < fine * fine; q++) {
					double u = (2 * (i + (q % fine + 0.5) / fine) / w - 1) * wide * w / h, v = (1 - 2 * (j + (q / fine + 0.5) / fine) / h) * wide;
					double dx = fx + rx * u + ux * v, dy = fy + uy * v, dz = fz + rz * u + uz * v, l = Math.sqrt(dx * dx + dy * dy + dz * dz);
					double[] c = shade(cam[0], cam[1], cam[2], dx / l, dy / l, dz / l, 0, true, -9999, 0, 0);
					for (int k = 0; k < 3; k++) sum[k] += Math.min(1, c[k]);
				}
				double k = 255.0 / (fine * fine);
				out[j * w + i] = (int) (sum[0] * k) << 16 | (int) (sum[1] * k) << 8 | (int) (sum[2] * k);
			}
		return out;
	}

	/** What a block looks like that nothing here knows about. */
	static void learn(String name, int color) {
		colors.putIfAbsent(name, rgb(color));
	}

	private static double[] rgb(int c) {
		return new double[] {(c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0};
	}

	private double[] color(String n) {
		double[] c = colors.get(n);
		if (c != null) return c;
		if (n.startsWith("waxed_")) return color(n.substring(6));
		for (String part : PARTS)
			if (n.endsWith(part)) {
				String b = n.substring(0, n.length() - part.length());
				for (String t : new String[] {b + "_planks", b, b + "s", b + "_block"})
					if (colors.containsKey(t)) return colors.get(t);
			}
		unknown.add(n);
		return rgb(0x808080);
	}

	private static final String[] PARTS = "_stairs _slab _wall _fence_gate _fence _trapdoor _door _button _pressure_plate _wall_sign _sign".split(" ");

	private static double[] b(double x0, double y0, double z0, double x1, double y1, double z1) {
		return new double[] {x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16};
	}

	/** What a block says about itself, like facing=north. */
	private static String val(String s, String p, String o) {
		int i = s.indexOf(p + "=");
		if (i < 0) return o;
		int e = i + p.length() + 1, j = e;
		while (j < s.length() && s.charAt(j) != ',' && s.charAt(j) != ']') j++;
		return s.substring(e, j);
	}

	private static double h(int a, int b, int c) {
		long q = a * 73856093L ^ b * 19349663L ^ c * 83492791L;
		q = (q ^ q >>> 13) * 1274126177L;
		q ^= q >>> 16;
		return (q & 0xFFFF) / 65535.0;
	}
	private static double soft(int x, int y, int cell, int seed) { // soft blotches that tile
		int n = 16 / cell;
		double fx = (double) x / cell, fy = (double) y / cell;
		int ix = (int) fx, iy = (int) fy;
		fx -= ix;
		fy -= iy;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		double a = h(ix % n, iy % n, seed), bb = h((ix + 1) % n, iy % n, seed), cc = h(ix % n, (iy + 1) % n, seed), d = h((ix + 1) % n, (iy + 1) % n, seed);
		return a + (bb - a) * fx + (cc - a) * fy + (a - bb - cc + d) * fx * fy;
	}
	private static int pack(double[] c, double k) {
		int r = (int) Math.max(0, Math.min(255, c[0] * k * 255)), g = (int) Math.max(0, Math.min(255, c[1] * k * 255)), bb = (int) Math.max(0, Math.min(255, c[2] * k * 255));
		return r << 16 | g << 8 | bb;
	}
	private static double[] mix(double[] a, double[] b, double t) {
		return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}
	private interface Shade {
		double at(int x, int y);
	}
	private static int[] tex(double[] c, Shade s) {
		int[] t = new int[256];
		for (int y = 0; y < 16; y++)
			for (int x = 0; x < 16; x++) {
				double k = s.at(x, y);
				t[y * 16 + x] = k < 0 ? -1 : pack(c, k);
			}
		return t;
	}
	private int[] texture(String n, double[] c, int face) { // face 0 side, 1 top, 2 bottom. y=0 is the top row
		int s = n.hashCode();
		if (n.equals("grass_block")) {
			double[] dirt = rgb(0x866043);
			int[] g = tex(GRASS, (x, y) -> 0.86 + 0.26 * h(x, y, s));
			if (face == 1) return g;
			int[] t = tex(dirt, (x, y) -> 0.85 + 0.3 * h(x, y, s + 1));
			if (face == 0)
				for (int x = 0; x < 16; x++) {
					int d = 2 + (int) (h(x, 3, s) * 3);
					for (int y = 0; y < d; y++) t[y * 16 + x] = g[y * 16 + x];
				}
			return t;
		}
		if (n.equals("podzol") || n.equals("mycelium") || n.equals("dirt_path") || n.endsWith("nylium")) {
			int[] g = tex(c, (x, y) -> 0.85 + 0.3 * h(x, y, s));
			if (face == 1) return g;
			double[] under = n.endsWith("nylium") ? rgb(0x612626) : rgb(0x866043);
			int[] t = tex(under, (x, y) -> 0.85 + 0.3 * h(x, y, s + 1));
			if (face == 0)
				for (int x = 0; x < 16; x++) {
					int d = 2 + (int) (h(x, 3, s) * 3);
					for (int y = 0; y < d; y++) t[y * 16 + x] = g[y * 16 + x];
				}
			return t;
		}
		if (n.endsWith("_leaves")) return tex(c, (x, y) -> h(x, y, s) < 0.24 ? -1 : 0.62 + 0.75 * h(x / 2, y / 2, s + 2) * 0.6 + 0.3 * h(x, y, s + 3));
		if (n.endsWith("concrete")) return tex(c, (x, y) -> 0.985 + 0.03 * h(x, y, s));
		if (n.endsWith("glazed_terracotta"))
			return tex(c, (x, y) -> {
				int q = Math.min(x, 15 - x), w = Math.min(y, 15 - y);
				return (q + w) % 5 < 2 ? 1.25 : q == w ? 0.6 : 0.95;
			});
		if (n.endsWith("terracotta")) return tex(c, (x, y) -> 0.97 + 0.06 * h(x, y / 2, s));
		if (n.endsWith("wool") || n.endsWith("carpet")) return tex(c, (x, y) -> 0.92 + 0.1 * ((x + y) % 3 == 0 ? 1 : 0) + 0.08 * h(x, y, s));
		if (n.endsWith("concrete_powder")) return tex(c, (x, y) -> 0.93 + 0.14 * h(x, y, s));
		if (n.equals("bookshelf") || n.equals("chiseled_bookshelf")) {
			if (face != 0) return texture("oak_planks", colors.get("oak_planks"), 0);
			int[] t = texture("oak_planks", colors.get("oak_planks"), 0);
			int[] cs = {0x8E2C22, 0x2E4C7E, 0x3F6B35, 0xB99B4A, 0x5A3A6E, 0x7A4A2A, 0xC9BFA5};
			for (int y = 0; y < 16; y++)
				for (int x = 0; x < 16; x++) {
					int r = y % 8;
					if (r >= 1 && r <= 6) {
						int bk = (x + (y / 8) * 5) / 2;
						t[y * 16 + x] = x % 2 == 0 && h(bk, y / 8, 9) > 0.8 ? 0x2A1A0E
								: r < 1 + (int) (h(bk, y / 8, 7) * 2)		? 0x3A2614
																			: pack(rgb(cs[(int) (h(bk, y / 8, s) * 7) % 7]), x % 2 == 0 ? 1 : 0.8);
					}
				}
			return t;
		}
		if (n.contains("planks") || n.equals("crafting_table") || n.equals("barrel") || n.equals("composter") || n.equals("cartography_table") || n.equals("loom") || n.equals("lectern")
				|| n.equals("chest") || n.equals("trapped_chest") || n.equals("beehive") || n.equals("jukebox") || n.equals("note_block")) {
			boolean band = n.equals("barrel");
			return tex(c, (x, y) -> {
				int row = y / 4;
				int seam = (int) (h(row, 1, s) * 16);
				if (y % 4 == 3) return 0.72;
				if (x == seam) return 0.76;
				if (band && face == 0 && (y == 2 || y == 13)) return 0.5;
				return 0.93 + 0.1 * h(row, 2, s) + 0.07 * h(x / 3, y, s + 4);
			});
		}
		if (n.endsWith("_mosaic")) return tex(c, (x, y) -> (x / 4 + y / 4) % 2 == 0 ? x % 4 == 0 ? 0.75 : 1.02 : y % 4 == 0 ? 0.75 : 0.94);
		if (n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_stem") || n.endsWith("_hyphae") || n.equals("bamboo_block") || n.equals("stripped_bamboo_block")) {
			boolean strip = n.startsWith("stripped");
			boolean birch = n.equals("birch_log") || n.equals("birch_wood");
			if (face != 0 && !n.endsWith("wood") && !n.endsWith("hyphae")) {
				double[] in = n.contains("cherry") ? rgb(0xD89A92)
						: n.contains("dark_oak")   ? rgb(0x6A4A28)
						: n.contains("mangrove")   ? rgb(0x7A3A32)
						: n.contains("crimson")	   ? rgb(0x7A3A52)
						: n.contains("warped")	   ? rgb(0x3A8A82)
						: n.contains("spruce")	   ? rgb(0x8A6A3E)
						: n.contains("birch")	   ? rgb(0xC8B688)
						: n.contains("pale")	   ? rgb(0xD8CCCA)
												   : rgb(0xB0905A);
				double[] bark = c;
				int[] t = tex(in, (x, y) -> {
					int q = Math.max(Math.abs(x * 2 - 15), Math.abs(y * 2 - 15)) / 2;
					return q % 2 == 0 ? 0.88 : 1.05;
				});
				for (int k = 0; k < 16; k++) {
					t[k] = t[240 + k] = t[k * 16] = t[k * 16 + 15] = pack(bark, 1);
				}
				return t;
			}
			if (birch) return tex(c, (x, y) -> h(x / 4, y, s) > 0.86 ? 0.25 : 0.92 + 0.12 * h(x, y, s));
			return tex(c, (x, y) -> {
				double k = h(x, y / 5, s);
				return strip ? 0.93 + 0.12 * h(x, y / 8, s) : 0.7 + 0.55 * k * (0.6 + 0.4 * h(x, y, s + 1));
			});
		}
		if (n.equals("quartz_pillar") || n.equals("purpur_pillar"))
			return face != 0 ? tex(c, (x, y) -> Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y)) % 3 == 0 ? 0.88 : 1.0) : tex(c, (x, y) -> x % 4 == 0 ? 0.86 : x % 4 == 1 ? 1.04 : 0.98);
		if (n.startsWith("chiseled") || n.equals("lodestone") || n.equals("gilded_blackstone")) {
			if (n.contains("gilded")) return tex(c, (x, y) -> soft(x, y, 4, s) > 0.68 ? 2.6 : 0.75 + 0.5 * h(x, y, s));
			return tex(c, (x, y) -> {
				int q = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
				return q == 0 ? 0.75 : q == 2 ? 0.7 : q == 4 ? 1.12 : q == 6 ? 0.8 : 0.98 + 0.05 * h(x, y, s);
			});
		}
		if (n.equals("stone_bricks") || n.equals("mossy_stone_bricks") || n.equals("cracked_stone_bricks") || n.equals("quartz_bricks") || n.equals("tuff_bricks") || n.equals("prismarine_bricks")
				|| n.equals("resin_bricks") || n.endsWith("deepslate_bricks") || n.equals("end_stone_bricks") || n.endsWith("blackstone_bricks")) {
			boolean moss = n.startsWith("mossy"), crack = n.contains("cracked");
			int[] t = tex(c, (x, y) -> {
				int row = y / 8, col = (x + row * 8) % 16;
				if (y % 8 == 7) return 0.68;
				if (col == 15) return 0.7;
				if (y % 8 == 0 || col == 0) return 1.13;
				double k = 0.94 + 0.1 * h(x, y, s);
				if (crack && Math.abs(x - y + 3 * Math.sin(y)) < 1) return 0.62;
				return k;
			});
			if (moss)
				for (int y = 0; y < 16; y++)
					for (int x = 0; x < 16; x++)
						if (soft(x, y, 4, s) > 0.62) t[y * 16 + x] = pack(rgb(0x5E7A32), 0.8 + 0.4 * h(x, y, s));
			return t;
		}
		if (n.contains("bricks"))
			return tex(c, (x, y) -> {
				int row = y / 4, col = (x + (row % 2) * 4) % 8;
				if (y % 4 == 3) return n.equals("bricks") ? 1.12 : 0.66;
				if (col == 7) return n.equals("bricks") ? 1.12 : 0.7;
				return 0.9 + 0.16 * h(row * 3 + (x + (row % 2) * 4) / 8, row, s) + 0.05 * h(x, y, s);
			});
		if (n.contains("tiles") || n.contains("cut_copper"))
			return tex(c, (x, y) -> {
				int row = y / 8, col = x % 8;
				if (y % 8 == 7 || col == 7) return 0.72;
				if (y % 8 == 0 || col == 0) return 1.16;
				return 0.95 + 0.08 * h(x, y, s);
			});
		if (n.contains("cobble") || n.equals("magma_block")) {
			boolean moss = n.startsWith("mossy"), magma = n.equals("magma_block");
			double[][] p = new double[9][2];
			for (int i = 0; i < 9; i++) {
				p[i][0] = (i % 3) * 5.33 + h(i, 1, s) * 5;
				p[i][1] = (i / 3) * 5.33 + h(i, 2, s) * 5;
			}
			int[] t = tex(c, (x, y) -> {
				double b1 = 99, b2 = 99;
				int bi = 0;
				for (int i = 0; i < 9; i++) {
					double dx = Math.abs(p[i][0] - x), dy = Math.abs(p[i][1] - y);
					dx = Math.min(dx, 16 - dx);
					dy = Math.min(dy, 16 - dy);
					double d = Math.hypot(dx, dy);
					if (d < b1) {
						b2 = b1;
						b1 = d;
						bi = i;
					} else if (d < b2)
						b2 = d;
				}
				return magma ? (b2 - b1 < 1.1 ? 1.9 : 0.62 + 0.2 * h(bi, 3, s)) : b2 - b1 < 0.9 ? 0.66 : 0.93 + 0.24 * h(bi, 3, s) - 0.02 * b1 * 2;
			});
			if (moss)
				for (int y = 0; y < 16; y++)
					for (int x = 0; x < 16; x++)
						if (soft(x, y, 4, s) > 0.6) t[y * 16 + x] = pack(rgb(0x5E7A32), 0.8 + 0.4 * h(x, y, s));
			return t;
		}
		if (n.startsWith("polished_") || n.equals("smooth_stone") || n.equals("iron_block") || n.equals("gold_block") || n.equals("diamond_block") || n.equals("lapis_block")
				|| n.equals("emerald_block") || n.endsWith("copper_block") || n.endsWith("_copper") || n.equals("netherite_block") || n.equals("cut_sandstone") || n.equals("cut_red_sandstone")
				|| n.equals("quartz_block"))
			return tex(c, (x, y) -> {
				int q = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
				return q == 0 ? (x == 0 || y == 0 ? 1.1 : 0.84) : 0.96 + 0.08 * soft(x, y, 4, s);
			});
		if (n.contains("sandstone") && !n.startsWith("smooth")) return tex(c, (x, y) -> face == 1 ? 0.97 + 0.05 * h(x, y, s) : y < 3 ? 1.03 : y == 3 || y == 12 ? 0.84 : 0.94 + 0.1 * soft(x, y, 4, s));
		if (n.contains("smooth_") || n.equals("calcite") || n.endsWith("mushroom_block") || n.equals("mushroom_stem") || n.equals("snow_block") || n.equals("snow") || n.equals("powder_snow")
				|| n.equals("bone_block") || n.equals("clay"))
			return tex(c, (x, y) -> 0.965 + 0.05 * soft(x, y, 4, s) + 0.02 * h(x, y, s));
		if (n.contains("ice")) return tex(c, (x, y) -> 0.92 + 0.16 * soft(x, y, 4, s));
		if (n.contains("amethyst_block") || n.equals("budding_amethyst")) return tex(c, (x, y) -> 0.7 + 0.65 * h(x / 4 + y / 4, (x - y + 16) / 4, s));
		if (n.equals("basalt") || n.equals("polished_basalt")) return face != 0 ? tex(c, (x, y) -> 0.85 + 0.3 * soft(x, y, 4, s)) : tex(c, (x, y) -> 0.75 + 0.45 * h(x / 2, y / 6, s));
		if (n.equals("hay_block")) return face != 0 ? tex(c, (x, y) -> 0.85 + 0.35 * h(x / 2, y / 2, s)) : tex(c, (x, y) -> y == 4 || y == 11 ? 0.45 : 0.78 + 0.45 * h(x, y / 4, s));
		if (n.equals("glass") || n.endsWith("glass_pane") && !n.contains("stained")) return tex(rgb(0xCFE6EA), (x, y) -> x == 0 || y == 0 || x == 15 || y == 15 || (x - y == 3 && x < 9) ? 1 : -1);
		if (n.contains("stained_glass") || n.equals("tinted_glass")) return tex(c, (x, y) -> x == 0 || y == 0 || x == 15 || y == 15 ? 1.25 : 0.95);
		if (n.equals("iron_bars")) return tex(c, (x, y) -> x % 4 == 1 || y % 8 == 0 ? x % 4 == 1 ? 1 : 0.8 : -1);
		if (n.equals("ladder")) return tex(c, (x, y) -> x == 2 || x == 13 || y % 4 == 1 && x > 1 && x < 14 ? 1 : -1);
		if (n.equals("vine") || n.equals("glow_lichen") || n.startsWith("cave_vines")) return tex(c, (x, y) -> h(x / 2, y / 2, s) < 0.42 ? -1 : 0.65 + 0.6 * h(x, y, s));
		if (n.endsWith("_trapdoor")) {
			boolean holes = !n.startsWith("dark_oak") && !n.startsWith("spruce") && !n.startsWith("birch") && !n.startsWith("warped") && !n.startsWith("crimson");
			return tex(c, (x, y) -> {
				int q = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
				if (holes && q > 2 && Math.abs(x - 7.5) > 1 && Math.abs(y - 7.5) > 1) return -1;
				return q == 0 || q == 3 ? 0.75 : 1;
			});
		}
		if (n.endsWith("_door")) return tex(c, (x, y) -> x > 2 && x < 13 && y > 2 && y < 9 && x != 7 && y != 5 ? -1 : x % 5 == 0 ? 0.8 : 1);
		if (n.contains("sculk")) return tex(c, (x, y) -> h(x, y, s) > 0.93 ? 4 : 0.8 + 0.5 * h(x, y, s + 1));
		if (n.equals("cactus")) return tex(c, (x, y) -> x % 4 == 1 ? 0.72 : h(x, y, s) > 0.93 ? 1.7 : 1);
		if (n.equals("shroomlight") || n.equals("glowstone") || n.equals("sea_lantern")) return tex(c, (x, y) -> 0.8 + 0.6 * h(x / 2, y / 2, s));
		if (n.equals("target"))
			return tex(rgb(0xE8E0D8), (x, y) -> {
				double d = Math.hypot(x - 7.5, y - 7.5);
				return d < 2.5 || d > 5 && d < 7.5 ? 0.55 : 1;
			});
		if (n.endsWith("sand") || n.equals("gravel") || n.contains("dirt") || n.equals("mud") || n.equals("soul_soil") || n.equals("netherrack") || n.contains("moss")) {
			double a = n.equals("gravel") || n.equals("netherrack") || n.equals("soul_sand") ? 0.42 : n.contains("sand") ? 0.1 : 0.28;
			return tex(c, (x, y) -> 1 - a / 2 + a * h(x, y, s));
		}
		return tex(c, (x, y) -> 0.9 + 0.13 * soft(x, y, 4, s) + 0.08 * h(x, y, s));
	}
	private static double[] mul(double[] c, double k) {
		return new double[] {c[0] * k, c[1] * k, c[2] * k};
	}
	private int[] plant(String n) { // flat cut-out pictures of plants
		int[] t = new int[256];
		Arrays.fill(t, -1);
		int s = n.hashCode();
		double[] g = n.contains("dry") || n.equals("dead_bush") ? color(n) : GRASS;
		if (n.contains("grass") || n.contains("fern") || n.equals("wheat") || n.equals("nether_sprouts") || n.endsWith("roots") || n.equals("dead_bush") || n.equals("sugar_cane")
				|| n.equals("seagrass") || n.startsWith("kelp") || n.equals("firefly_bush") || n.equals("bush") || n.equals("sweet_berry_bush")) {
			double[] c = n.contains("grass") && !n.contains("sea") && !n.contains("dry") || n.contains("fern") || n.equals("bush") ? mix(g, new double[] {0, 0, 0}, 0.08) : color(n);
			boolean tall = n.startsWith("tall_") || n.startsWith("large_") || n.equals("sugar_cane") || n.startsWith("kelp");
			for (int i = 0; i < (n.equals("sugar_cane") ? 4 : 11); i++) {
				double x = 1 + h(i, 1, s) * 14, lean = (h(i, 2, s) - 0.5) * (n.equals("sugar_cane") ? 0.1 : 0.7);
				int top = tall ? 0 : (int) (3 + h(i, 3, s) * 8);
				for (int y = 15; y >= top; y--) {
					int xx = (int) (x + lean * (15 - y) * 0.6);
					if (xx >= 0 && xx < 16) t[y * 16 + xx] = pack(c, 0.7 + 0.5 * h(i, y / 3, s));
				}
			}
			if (n.equals("bush") || n.contains("fern") || n.equals("sweet_berry_bush"))
				for (int y = 4; y < 16; y++)
					for (int x = 1; x < 15; x++)
						if (h(x, y, s) < 0.5 && Math.hypot(x - 7.5, (y - 11) * 1.1) < 7) t[y * 16 + x] = pack(c, 0.65 + 0.6 * h(x, y, s + 1));
			if (n.equals("firefly_bush"))
				for (int i = 0; i < 6; i++) t[(4 + (int) (h(i, 5, s) * 9)) * 16 + 2 + (int) (h(i, 6, s) * 12)] = 0xFFE070;
			return t;
		}
		double[] c = color(n);
		boolean mush = n.endsWith("mushroom") || n.endsWith("fungus");
		int head = mush ? 9 : n.equals("lily_of_the_valley") || n.equals("allium") || n.equals("blue_orchid") || n.equals("cornflower") ? 4 : 7;
		boolean big = n.equals("peony") || n.equals("lilac") || n.equals("rose_bush") || n.equals("sunflower");
		if (big) {
			for (int y = 0; y < 16; y++)
				for (int x = 1; x < 15; x++)
					if (h(x, y, s) < 0.62) t[y * 16 + x] = h(x / 2, y / 2, s + 5) > 0.52 ? pack(c, 0.8 + 0.4 * h(x, y, s)) : pack(GRASS, 0.6 + 0.4 * h(x, y, s));
			return t;
		}
		for (int y = head; y < 16; y++) {
			t[y * 16 + 7] = mush ? pack(rgb(0xDDD0C0), 0.95) : pack(rgb(0x4F8A2C), 0.9);
			if (!mush && y > 11) {
				t[y * 16 + 5 + (y & 1)] = pack(rgb(0x4F8A2C), 0.75);
				t[y * 16 + 9 - (y & 1)] = pack(rgb(0x4F8A2C), 0.8);
			}
			if (mush) t[y * 16 + 8] = t[y * 16 + 7];
		}
		for (int y = 0; y < 5; y++)
			for (int x = -3; x <= 3; x++) {
				if (Math.abs(x) + Math.abs(y - 2) * (mush ? 0.5 : 1) > 3.2) continue;
				int yy = head - 2 + y - (mush ? 2 : 1), xx = 7 + x;
				if (yy >= 0 && xx >= 0) t[yy * 16 + xx] = x == 0 && y == 2 && !mush ? pack(rgb(0xF0D050), 1) : pack(c, 0.85 + 0.3 * h(x + 5, y, s));
			}
		return t;
	}
	private static int emit(String n, String spec) {
		if (n.equals("light")) return Integer.parseInt(val(spec, "level", "15"));
		if (Set.of("lava", "glowstone", "sea_lantern", "shroomlight", "jack_o_lantern", "campfire", "ochre_froglight", "verdant_froglight", "pearlescent_froglight", "conduit", "beacon", "fire")
						.contains(n)
				|| n.equals("lantern") || n.endsWith("copper_lantern"))
			return 15;
		if (n.equals("redstone_lamp")) return spec.contains("lit=true") ? 15 : 0;
		if (n.endsWith("copper_bulb")) return spec.contains("lit=true") ? (n.contains("oxidized") ? 4 : n.contains("weathered") ? 8 : n.contains("exposed") ? 12 : 15) : 0;
		if (n.contains("soul_") && (n.endsWith("lantern") || n.endsWith("torch") || n.endsWith("campfire") || n.endsWith("fire"))) return 10;
		if (n.equals("end_rod") || n.endsWith("torch")) return 14;
		if (n.equals("magma_block")) return 3;
		if (n.equals("crying_obsidian")) return 10;
		if (n.equals("respawn_anchor")) return 11;
		if (n.endsWith("candle")) return spec.contains("lit=true") ? 3 * Integer.parseInt(val(spec, "candles", "1")) : 0;
		if (n.equals("glow_lichen")) return 7;
		if (n.startsWith("cave_vines") && spec.contains("berries=true")) return 14;
		if (n.equals("amethyst_cluster")) return 5;
		if (n.equals("large_amethyst_bud")) return 4;
		if (n.equals("sea_pickle")) return spec.contains("pickles") ? 3 + 3 * Integer.parseInt(val(spec, "pickles", "1")) : 6;
		if (n.equals("firefly_bush")) return 2;
		if (n.equals("lava_cauldron")) return 15;
		if (n.equals("furnace") || n.equals("blast_furnace") || n.equals("smoker")) return spec.contains("lit=true") ? 13 : 0;
		if (n.equals("sculk_catalyst")) return 6;
		if (n.equals("ender_chest")) return 7;
		if (n.equals("enchanting_table")) return 7;
		return 0;
	}
	private Mat make(String spec) {
		Mat m = new Mat();
		m.spec = spec;
		int i = spec.indexOf('[');
		m.name = i < 0 ? spec : spec.substring(0, i);
		String n = m.name.startsWith("waxed_") ? m.name.substring(6) : m.name;
		m.emit = emit(n, spec);
		if (n.equals("light") || n.equals("barrier") || n.equals("structure_void")) {
			m.skip = true;
			m.clear = true;
			return m;
		}
		m.glow = m.emit >= 10 && !n.equals("campfire") || n.equals("magma_block");
		if (CROSS.contains(n)) {
			m.cross = true;
			m.clear = true;
			m.crossTex = n.contains("amethyst") || n.equals("cobweb") || n.contains("fire") || n.contains("vines") || n.contains("coral") || n.equals("spore_blossom") || n.contains("moss")
							|| n.contains("dripleaf") || n.equals("sea_pickle")
					? tex(color(n), (x, y) -> h(x / 2, y / 2, n.hashCode()) < 0.45 || Math.abs(x - 7.5) > y * 0.4 + 3 ? -1 : 0.7 + 0.6 * h(x, y, 3))
					: plant(n);
			return m;
		}
		double[] c = n.endsWith("_leaves") && !n.startsWith("cherry") && !n.startsWith("azalea") && !n.startsWith("flowering") && !n.startsWith("spruce") && !n.startsWith("birch")
						&& !n.startsWith("pale") && !n.startsWith("mangrove")
				? LEAF
				: n.equals("vine")	? LEAF
				: n.equals("water") ? WATER
									: color(n);
		if (n.endsWith("_leaves") && !n.startsWith("cherry") && c == LEAF) {
			double k = n.startsWith("jungle") ? 1.0 : n.startsWith("dark_oak") ? 0.86 : n.startsWith("acacia") ? 0.98 : 0.93;
			c = new double[] {c[0] * k, c[1] * k, c[2] * k};
		}
		String base = n;
		for (String suf : new String[] {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_button", "_pressure_plate"})
			if (n.endsWith(suf)) {
				String q = n.substring(0, n.length() - suf.length());
				for (String t : new String[] {q + "_planks", q, q + "s", q + "_block"})
					if (colors.containsKey(t)) {
						base = t;
						break;
					}
			}
		if (n.endsWith("_wall_banner") || n.endsWith("_banner")) base = "white_wool";
		if (n.endsWith("_bed")) base = n.substring(0, n.length() - 4) + "_wool";
		if (n.endsWith("_sign")) base = "oak_planks";
		if (n.endsWith("_shelf")) base = "oak_planks";
		m.tex[0] = texture(base, c, 0);
		m.tex[1] = texture(base, c, 1);
		m.tex[2] = texture(base, c, 2);
		m.leaf = n.endsWith("_leaves");
		String half = val(spec, "half", "bottom"), f = val(spec, "facing", "north");
		if (n.equals("water")) {
			m.liquid = true;
			m.alpha = 0.66;
			m.tex[0] = m.tex[1] = m.tex[2] = tex(c, (x, y) -> 0.93 + 0.12 * soft(x, y, 4, 5));
			m.boxes = new double[][] {b(0, 0, 0, 16, 14.2, 16)};
		}
		if (n.equals("lava")) {
			m.boxes = new double[][] {b(0, 0, 0, 16, 14.2, 16)};
			m.tex[0] = m.tex[1] = m.tex[2] = tex(rgb(0xD9641A), (x, y) -> 0.8 + 0.6 * soft(x, y, 4, 5));
		}
		if (n.contains("stained_glass") || n.equals("tinted_glass")) m.alpha = 0.5;
		if (n.equals("ice")) m.alpha = 0.72;
		if (n.equals("slime_block") || n.equals("honey_block")) m.alpha = 0.75;
		if (n.endsWith("_slab")) {
			String t = val(spec, "type", "bottom");
			m.boxes = new double[][] {t.equals("top") ? b(0, 8, 0, 16, 16, 16) : t.equals("double") ? b(0, 0, 0, 16, 16, 16) : b(0, 0, 0, 16, 8, 16)};
		} else if (n.endsWith("_stairs")) {
			boolean up = half.equals("top");
			double y0 = up ? 8 : 0, y1 = up ? 16 : 8, s0 = up ? 0 : 8, s1 = up ? 8 : 16;
			String sh = val(spec, "shape", "straight");
			List<double[]> bs = new ArrayList<>();
			bs.add(b(0, y0, 0, 16, y1, 16));
			int d = List.of("north", "east", "south", "west").indexOf(f);
			boolean[] q = new boolean[4];
			int[][] on = {{0, 1}, {1, 2}, {2, 3}, {3, 0}};
			int[] h = on[d];
			if (sh.equals("straight") || sh.startsWith("inner")) {
				q[h[0]] = true;
				q[h[1]] = true;
			}
			if (sh.equals("outer_left")) q[h[0]] = true;
			if (sh.equals("outer_right")) q[h[1]] = true;
			if (sh.equals("inner_left")) q[(h[0] + 3) % 4] = true;
			if (sh.equals("inner_right")) q[(h[1] + 1) % 4] = true;
			double[][] p = {{0, 0}, {8, 0}, {8, 8}, {0, 8}};
			for (int k = 0; k < 4; k++)
				if (q[k]) bs.add(b(p[k][0], s0, p[k][1], p[k][0] + 8, s1, p[k][1] + 8));
			m.boxes = bs.toArray(new double[0][]);
		} else if (n.endsWith("_fence_gate")) {
			boolean ns = f.equals("north") || f.equals("south");
			boolean open = spec.contains("open=true");
			m.boxes = ns ? open ? new double[][] {b(0, 5, 7, 2, 16, 9), b(14, 5, 7, 16, 16, 9), b(0, 6, 9, 2, 15, 15), b(14, 6, 9, 16, 15, 15)}
								: new double[][] {b(0, 5, 7, 2, 16, 9), b(14, 5, 7, 16, 16, 9), b(2, 6, 7, 14, 9, 9), b(2, 12, 7, 14, 15, 9)}
						 : new double[][] {b(7, 5, 0, 9, 16, 2), b(7, 5, 14, 9, 16, 16), b(7, 6, 2, 9, 9, 14), b(7, 12, 2, 9, 15, 14)};
		} else if (n.endsWith("_fence") || n.endsWith("_pane") || n.endsWith("_bars") || n.endsWith("_wall") && !n.contains("sign")) {
			boolean w = n.endsWith("_wall"), p = !w && !n.endsWith("_fence");
			double a = w ? 4 : p ? 7 : 6, z = 16 - a;
			List<double[]> bs = new ArrayList<>();
			if (!w || !val(spec, "up", "true").equals("false")) bs.add(b(a, 0, a, z, 16, z));
			String[] sn = {"north", "east", "south", "west"};
			double lo = w ? 5 : 7, hi = 16 - lo;
			for (int k = 0; k < 4; k++) {
				String v = val(spec, sn[k], "false");
				if (v.equals("false") || v.equals("none")) continue;
				double ty = w ? v.equals("tall") ? 16 : 14 : p ? 16 : 15;
				double[][] ys = w || p ? new double[][] {{0, ty}} : new double[][] {{6, 9}, {12, 15}};
				for (double[] y : ys) bs.add(k == 0 ? b(lo, y[0], 0, hi, y[1], 8) : k == 1 ? b(8, y[0], lo, 16, y[1], hi) : k == 2 ? b(lo, y[0], 8, hi, y[1], 16) : b(0, y[0], lo, 8, y[1], hi));
			}
			m.boxes = bs.toArray(new double[0][]);
		} else if (n.endsWith("lantern") && !n.equals("sea_lantern") && !n.equals("jack_o_lantern")) {
			boolean hg = val(spec, "hanging", "false").equals("true");
			m.boxes = hg ? new double[][] {b(5, 1, 5, 11, 8, 11), b(6, 8, 6, 10, 10, 10), b(7, 10, 7.5, 9, 16, 8.5)} : new double[][] {b(5, 0, 5, 11, 7, 11), b(6, 7, 6, 10, 9, 10)};
		} else if (n.endsWith("chain")) {
			String ax = val(spec, "axis", "y");
			m.boxes = new double[][] {ax.equals("y") ? b(7, 0, 7, 9, 16, 9) : ax.equals("x") ? b(0, 7, 7, 16, 9, 9) : b(7, 7, 0, 9, 9, 16)};
		} else if (n.equals("pink_petals") || n.equals("leaf_litter") || n.equals("wildflowers") || n.equals("lily_pad")) {
			m.boxes = new double[][] {b(0, 0, 0, 16, n.equals("lily_pad") ? 0.5 : n.equals("leaf_litter") ? 0.4 : 2, 16)};
			double[] cc = c;
			int amt = n.equals("lily_pad") ? 4 : Integer.parseInt(val(spec, n.equals("leaf_litter") ? "segment_amount" : "flower_amount", "4"));
			int[] t = tex(cc,
					(x, y)
							-> n.equals("lily_pad") ? Math.hypot(x - 7.5, y - 7.5) < 7.4 && !(Math.abs(y - 7.5) < x * 0.1 && x > 8) ? 0.9 + 0.2 * h(x, y, 1) : -1
							: (x / 8 + (y / 8) * 2) < amt && h(x / 2, y / 2, 4) < (n.equals("leaf_litter") ? 0.5 : 0.42) ? 0.85 + 0.3 * h(x, y, 2)
																														 : -1);
			m.tex[0] = tex(cc, (x, y) -> - 1);
			m.tex[1] = m.tex[2] = t;
		} else if (n.endsWith("_carpet") || n.endsWith("pressure_plate"))
			m.boxes = new double[][] {n.endsWith("plate") ? b(1, 0, 1, 15, 1, 15) : b(0, 0, 0, 16, 1, 16)};
		else if (n.equals("snow"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 2 * Integer.parseInt(val(spec, "layers", "1")), 16)};
		else if (n.equals("ladder") || n.equals("vine") || n.endsWith("_wall_banner") || n.equals("glow_lichen") || n.endsWith("_wall_sign") || n.endsWith("_shelf") || n.equals("tripwire_hook")
				|| n.endsWith("wall_fan")) {
			String g = n.equals("vine") || n.equals("glow_lichen") ? spec.contains("north=true") ? "south"
							: spec.contains("south=true")										 ? "north"
							: spec.contains("east=true")										 ? "west"
							: spec.contains("west=true")										 ? "east"
							: spec.contains("up=true")											 ? "up"
																								 : "down"
																   : f;
			double t = n.endsWith("banner") ? 1.5 : n.endsWith("_shelf") ? 5 : n.endsWith("sign") ? 2 : 0.6;
			double y0 = n.endsWith("banner") ? -14 : n.endsWith("sign") ? 4 : 0, y1 = n.endsWith("banner") ? 14 : n.endsWith("sign") ? 12 : 16;
			m.boxes = new double[][] {g.equals("up") ? b(0, 15.4, 0, 16, 16, 16)
							: g.equals("down")		 ? b(0, 0, 0, 16, 0.6, 16)
							: g.equals("north")		 ? b(0, y0, 16 - t, 16, y1, 16)
							: g.equals("south")		 ? b(0, y0, 0, 16, y1, t)
							: g.equals("west")		 ? b(16 - t, y0, 0, 16, y1, 16)
													 : b(0, y0, 0, t, y1, 16)};
		} else if (n.endsWith("_trapdoor")) {
			boolean open = val(spec, "open", "false").equals("true");
			m.boxes = new double[][] {!open		? (half.equals("top") ? b(0, 13, 0, 16, 16, 16) : b(0, 0, 0, 16, 3, 16))
							: f.equals("north") ? b(0, 0, 13, 16, 16, 16)
							: f.equals("south") ? b(0, 0, 0, 16, 16, 3)
							: f.equals("west")	? b(13, 0, 0, 16, 16, 16)
												: b(0, 0, 0, 3, 16, 16)};
		} else if (n.equals("bamboo")) {
			String lv = val(spec, "leaves", "none");
			m.boxes = lv.equals("none") ? new double[][] {b(6.5, 0, 6.5, 9.5, 16, 9.5)} : new double[][] {b(6.5, 0, 6.5, 9.5, 16, 9.5), b(2, 6, 7.6, 14, 14, 8.4), b(7.6, 5, 2, 8.4, 13, 14)};
		} else if (n.endsWith("wall_torch"))
			m.boxes = new double[][] {f.equals("north") ? b(7, 3, 12, 9, 13, 14) : f.equals("south") ? b(7, 3, 2, 9, 13, 4) : f.equals("west") ? b(12, 3, 7, 14, 13, 9) : b(2, 3, 7, 4, 13, 9)};
		else if (n.endsWith("torch"))
			m.boxes = new double[][] {b(7, 0, 7, 9, 10, 9)};
		else if (n.endsWith("candle")) {
			int k = Integer.parseInt(val(spec, "candles", "1"));
			m.boxes = new double[k][];
			double[][] at = {{7, 7, 6}, {10, 6, 4}, {5, 9, 3}, {9, 10, 5}};
			for (int q = 0; q < k; q++) m.boxes[q] = b(at[q][0], 0, at[q][1], at[q][0] + 2, at[q][2], at[q][1] + 2);
		} else if (n.equals("end_rod") || n.endsWith("lightning_rod")) {
			boolean v = f.equals("up") || f.equals("down") || i < 0 || !spec.contains("facing");
			m.boxes = new double[][] {v ? b(7, 0, 7, 9, 16, 9) : f.equals("north") || f.equals("south") ? b(7, 7, 0, 9, 9, 16) : b(0, 7, 7, 16, 9, 9)};
		} else if (n.endsWith("_banner"))
			m.boxes = new double[][] {b(1, 2, 7, 15, 30, 8.5), b(7.5, 0, 7.5, 8.5, 30, 8.5)};
		else if (n.endsWith("campfire")) {
			m.boxes = new double[][] {b(0, 0, 1, 16, 4, 5), b(0, 0, 11, 16, 4, 15), b(1, 3, 0, 5, 7, 16), b(11, 3, 0, 15, 7, 16), b(5, 1, 5, 11, 13, 11)};
		} else if (n.equals("cactus"))
			m.boxes = new double[][] {b(1, 0, 1, 15, 16, 15)};
		else if (n.equals("pointed_dripstone")) {
			String th = val(spec, "thickness", "tip");
			double w = th.startsWith("tip") ? 5.5 : th.equals("frustum") ? 4.5 : th.equals("middle") ? 3 : 2;
			m.boxes = new double[][] {b(w, 0, w, 16 - w, 16, 16 - w)};
		} else if (n.equals("bell"))
			m.boxes = new double[][] {b(5, 4, 5, 11, 11, 11), b(4, 3, 4, 12, 5, 12), b(7, 11, 0, 9, 14, 16)};
		else if (n.endsWith("azalea"))
			m.boxes = new double[][] {b(0, 8, 0, 16, 16, 16), b(6, 0, 6, 10, 8, 10)};
		else if (n.equals("big_dripleaf"))
			m.boxes = new double[][] {b(0, 11, 0, 16, 14.5, 16), b(7, 0, 7, 9, 11, 9)};
		else if (n.equals("big_dripleaf_stem"))
			m.boxes = new double[][] {b(7, 0, 7, 9, 16, 9)};
		else if (n.equals("dirt_path") || n.equals("farmland"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 15, 16)};
		else if (n.endsWith("_bed"))
			m.boxes = new double[][] {b(0, 3, 0, 16, 9, 16)};
		else if (n.endsWith("chest"))
			m.boxes = new double[][] {b(1, 0, 1, 15, 14, 15)};
		else if (n.equals("decorated_pot"))
			m.boxes = new double[][] {b(1, 0, 1, 15, 13, 15), b(4, 13, 4, 12, 16, 12)};
		else if (n.equals("flower_pot") || n.startsWith("potted_"))
			m.boxes = n.startsWith("potted") ? new double[][] {b(5, 0, 5, 11, 6, 11), b(4, 6, 4, 12, 14, 12)} : new double[][] {b(5, 0, 5, 11, 6, 11)};
		else if (n.endsWith("_door")) {
			boolean open = spec.contains("open=true");
			boolean ns = f.equals("north") || f.equals("south");
			if (open) ns = !ns;
			m.boxes = new double[][] {ns	   ? f.equals("south") || f.equals("east") && open ? b(0, 0, 0, 16, 16, 3) : b(0, 0, 13, 16, 16, 16)
							: f.equals("east") ? b(0, 0, 0, 3, 16, 16)
											   : b(13, 0, 0, 16, 16, 16)};
		} else if (n.equals("scaffolding"))
			m.boxes = new double[][] {b(0, 14, 0, 16, 16, 16), b(0, 0, 0, 2, 14, 2), b(14, 0, 14, 16, 14, 16), b(14, 0, 0, 16, 14, 2), b(0, 0, 14, 2, 14, 16)};
		else if (n.equals("anvil"))
			m.boxes = new double[][] {b(2, 0, 2, 14, 4, 14), b(6, 4, 5, 10, 10, 11), b(3, 10, 0, 13, 16, 16)};
		else if (n.endsWith("cauldron") || n.equals("composter") || n.equals("hopper"))
			m.boxes = new double[][] {b(0, 3, 0, 16, 16, 2), b(0, 3, 14, 16, 16, 16), b(0, 3, 0, 2, 16, 16), b(14, 3, 0, 16, 16, 16),
					b(0, n.equals("lava_cauldron") || n.startsWith("water") ? 13 : 3, 0, 16, n.equals("lava_cauldron") || n.startsWith("water") ? 14 : 4, 16)};
		else if (n.equals("lectern"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 2, 16), b(4, 2, 4, 12, 13, 12), b(0, 12, 2, 16, 16, 14)};
		else if (n.endsWith("_skull") || n.endsWith("_head"))
			m.boxes = new double[][] {b(4, 0, 4, 12, 8, 12)};
		else if (n.endsWith("rail"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 1, 16)};
		else if (n.endsWith("_button") || n.equals("lever")) {
			String fc = val(spec, "face", "wall");
			m.boxes = new double[][] {fc.equals("floor") ? b(5, 0, 6, 11, 2, 10)
							: fc.equals("ceiling")		 ? b(5, 14, 6, 11, 16, 10)
							: f.equals("north")			 ? b(5, 6, 14, 11, 10, 16)
							: f.equals("south")			 ? b(5, 6, 0, 11, 10, 2)
							: f.equals("west")			 ? b(14, 6, 5, 16, 10, 11)
														 : b(0, 6, 5, 2, 10, 11)};
		} else if (n.equals("conduit"))
			m.boxes = new double[][] {b(5, 5, 5, 11, 11, 11)};
		else if (n.equals("cocoa"))
			m.boxes = new double[][] {b(5, 4, 5, 11, 12, 11)};
		else if (n.equals("turtle_egg") || n.equals("dragon_egg"))
			m.boxes = new double[][] {b(3, 0, 3, 13, 14, 13)};
		else if (n.equals("cake"))
			m.boxes = new double[][] {b(1, 0, 1, 15, 8, 15)};
		else if (n.equals("daylight_detector"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 6, 16)};
		else if (n.equals("stonecutter"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 9, 16)};
		else if (n.equals("grindstone"))
			m.boxes = new double[][] {b(4, 4, 2, 12, 16, 14), b(2, 0, 6, 4, 13, 10), b(12, 0, 6, 14, 13, 10)};
		else if (n.equals("brewing_stand"))
			m.boxes = new double[][] {b(7, 0, 7, 9, 14, 9), b(2, 0, 2, 14, 2, 14)};
		else if (n.endsWith("coral_fan"))
			m.boxes = new double[][] {b(1, 0, 1, 15, 3, 15)};
		else if (n.equals("enchanting_table"))
			m.boxes = new double[][] {b(0, 0, 0, 16, 12, 16)};
		else if (n.endsWith("_hanging_sign"))
			m.boxes = new double[][] {b(1, 0, 7, 15, 10, 9), b(2, 10, 7.5, 4, 16, 8.5), b(12, 10, 7.5, 14, 16, 8.5)};
		else if (n.endsWith("_sign"))
			m.boxes = new double[][] {b(0, 9, 7, 16, 16, 9), b(7, 0, 7, 9, 9, 9)};
		else if (n.equals("sniffer_egg"))
			m.boxes = new double[][] {b(1, 0, 2, 15, 16, 14)};
		else if (n.endsWith("golem_statue"))
			m.boxes = new double[][] {b(4, 0, 5, 12, 14, 11)};
		m.whole = m.boxes == FULL;
		m.stepped = n.endsWith("_stairs") || n.endsWith("_slab");
		m.axis = spec.contains("axis=x") ? 1 : spec.contains("axis=z") ? 2 : 0;
		m.twoSided = n.equals("glass") || n.endsWith("pane") || n.endsWith("bars") || n.endsWith("trapdoor") || n.endsWith("door") || n.equals("ladder") || n.equals("vine");
		m.clear = !m.whole && !n.equals("lava") && !(n.endsWith("_slab") && spec.contains("double")) || m.alpha < 1 || n.equals("glass") || m.leaf;
		m.block = m.leaf || m.liquid ? 1 : m.clear ? 0 : 15;
		if ((n.endsWith("_slab") || n.endsWith("_stairs") || n.equals("farmland") || n.equals("dirt_path"))) m.block = 0;
		return m;
	}
	private int idx(int x, int y, int z) {
		return (y * NZ + z) * NX + x;
	}

	/** What's there, or null. */
	private Mat at(int x, int y, int z) {
		x -= X0;
		y -= Y0;
		z -= Z0;
		if (x < 0 || y < 0 || z < 0 || x >= NX || y >= NY || z >= NZ) return null;
		int id = grid[idx(x, y, z)];
		return id == 0 ? null : mats.get(id - 1);
	}

	/** Follows a look until it meets something. It steps from block to block, and doesn't see the one it starts in. */
	private Hit trace(double ox, double oy, double oz, double dx, double dy, double dz, boolean water, int inX, int inY, int inZ) {
		int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double tx = dx == 0 ? 1e9 : ((dx > 0 ? x + 1 - ox : x - ox) / dx), ty = dy == 0 ? 1e9 : ((dy > 0 ? y + 1 - oy : y - oy) / dy), tz = dz == 0 ? 1e9 : ((dz > 0 ? z + 1 - oz : z - oz) / dz);
		double ddx = dx == 0 ? 1e9 : Math.abs(1 / dx), ddy = dy == 0 ? 1e9 : Math.abs(1 / dy), ddz = dz == 0 ? 1e9 : Math.abs(1 / dz), t = 0;
		while (t < 420) {
			Mat m = at(x, y, z);
			if (m != null && !m.skip && (water || !m.liquid) && !(x == inX && y == inY && z == inZ)) {
				Hit h = m.cross ? plants(m, ox - x, oy - y, oz - z, dx, dy, dz) : boxes(m, ox - x, oy - y, oz - z, dx, dy, dz);
				if (h != null) {
					h.m = m;
					h.x = x;
					h.y = y;
					h.z = z;
					return h;
				}
			}
			if (tx < ty && tx < tz) {
				x += sx;
				t = tx;
				tx += ddx;
			} else if (ty < tz) {
				y += sy;
				t = ty;
				ty += ddy;
			} else {
				z += sz;
				t = tz;
				tz += ddz;
			}
			if (x < X0 && sx < 0 || x > X0 + NX && sx > 0 || z < Z0 && sz < 0 || z > Z0 + NZ && sz > 0 || y < Y0 && sy < 0 || y > Y0 + NY && sy > 0) return null;
		}
		return null;
	}

	private static Hit plants(Mat m, double ox, double oy, double oz, double dx, double dy, double dz) {
		Hit best = null;
		for (int k = 0; k < 2; k++) {
			double nx = 0.7071, nz = k == 0 ? nx : -nx, den = dx * nx + dz * nz;
			if (Math.abs(den) < 1e-6) continue;
			double q = ((0.5 - ox) * nx + (0.5 - oz) * nz) / den;
			if (q < 1e-4 || q > 420) continue;
			double px = ox + dx * q - 0.5, py = oy + dy * q, pz = oz + dz * q - 0.5, u = (px * nx + (k == 1 ? pz : -pz) * nx) / 1.2728 + 0.5;
			if (py < 0 || py >= 1 || u < 0 || u >= 1) continue;
			int dot = m.crossTex[(15 - (int) (py * 16)) * 16 + (int) (u * 16)];
			if (dot == -1 || best != null && q >= best.t) continue;
			best = new Hit();
			best.t = q;
			best.axis = best.sign = 1;
			best.texel = dot;
			best.cross = true;
		}
		return best;
	}

	private static int dot(double at) {
		return Math.max(0, Math.min(15, (int) ((at - Math.floor(at)) * 16)));
	}

	private static Hit boxes(Mat m, double ox, double oy, double oz, double dx, double dy, double dz) {
		double near = 1e8;
		int axis = 0, sign = 1, dot = -1;
		for (double[] q : m.boxes) {
			double t0 = -1e9, t1 = 1e9;
			int a0 = 0, s0 = 1, a1 = 0, s1 = 1;
			boolean miss = false;
			for (int a = 0; a < 3 && !miss; a++) {
				double d = a == 0 ? dx : a == 1 ? dy : dz, o = a == 0 ? ox : a == 1 ? oy : oz;
				if (Math.abs(d) < 1e-9) {
					miss = o < q[a] || o > q[a + 3];
					continue;
				}
				double n = (q[a] - o) / d, f = (q[a + 3] - o) / d;
				int s = -1;
				if (n > f) {
					double k = n;
					n = f;
					f = k;
					s = 1;
				}
				if (n > t0) {
					t0 = n;
					a0 = a;
					s0 = s;
				}
				if (f < t1) {
					t1 = f;
					a1 = a;
					s1 = -s;
				}
			}
			if (miss || t0 > t1 || t1 < 1e-6) continue;
			// Its near side, and through the holes in that one its far side.
			for (int side = 0; side < (m.twoSided ? 2 : 1); side++) {
				double t = side == 0 ? t0 : t1;
				int a = side == 0 ? a0 : a1, s = side == 0 ? s0 : s1;
				if (t < 1e-5 || t >= near) continue;
				int u = dot(a == 0 ? oz + dz * t : ox + dx * t), v = dot(a == 1 ? oz + dz * t : oy + dy * t), found;
				if (m.axis != 0) {
					boolean end = m.axis == 1 ? a == 0 : a == 2;
					int[] tex = m.tex[end ? 1 : 0];
					found = end ? tex[(15 - v) * 16 + u] : m.axis == 1 || a == 0 ? tex[u * 16 + v] : tex[v * 16 + u];
				} else
					found = m.tex[a == 1 ? s > 0 ? 1 : 2 : 0][(a == 1 ? v : 15 - v) * 16 + u];
				if (found == -1) continue;
				near = t;
				axis = a;
				sign = s;
				dot = found;
				break;
			}
		}
		if (dot == -1 || near >= 420) return null;
		Hit h = new Hit();
		h.t = near;
		h.axis = axis;
		h.sign = sign;
		h.texel = dot;
		return h;
	}

	/** How far daylight gets, and the light of lamps and lava. */
	private void light() {
		ArrayDeque<Integer> todo = new ArrayDeque<>();
		for (int x = 0; x < NX; x++)
			for (int z = 0; z < NZ; z++) {
				int l = 15;
				for (int y = NY - 1; y >= 0 && l > 0; y--) {
					int i = idx(x, y, z), b = grid[i] == 0 ? 0 : mats.get(grid[i] - 1).block;
					l = b >= 15 ? 0 : Math.max(0, l - Math.min(1, b));
					sky[i] = (byte) l;
				}
			}
		for (int i = 0; i < grid.length; i++)
			if (sky[i] > 1 && edge(i)) todo.add(i);
		flood(sky, todo);
		for (int i = 0; i < grid.length; i++)
			if (grid[i] > 0 && mats.get(grid[i] - 1).emit > 0) {
				lit[i] = (byte) mats.get(grid[i] - 1).emit;
				todo.add(i);
			}
		flood(lit, todo);
	}

	/** Whether it's darker next to it. Only from there can daylight go any further. */
	private boolean edge(int i) {
		int x = i % NX, z = i / NX % NZ, l = sky[i] - 1;
		return l > 0
				&& (x > 0 && sky[i - 1] < l || x < NX - 1 && sky[i + 1] < l || z > 0 && sky[i - NX] < l || z < NZ - 1 && sky[i + NX] < l || i >= NX * NZ && sky[i - NX * NZ] < l
						|| i + NX * NZ < sky.length && sky[i + NX * NZ] < l);
	}

	private void flood(byte[] l, ArrayDeque<Integer> todo) {
		int[] step = {1, -1, NX, -NX, NX * NZ, -NX * NZ};
		while (!todo.isEmpty()) {
			int i = todo.poll(), v = l[i], x = i % NX, z = i / NX % NZ;
			if (v <= 1) continue;
			for (int k = 0; k < 6; k++) {
				int j = i + step[k];
				if (k == 0 && x == NX - 1 || k == 1 && x == 0 || k == 2 && z == NZ - 1 || k == 3 && z == 0 || j < 0 || j >= l.length) continue;
				int b = grid[j] == 0 ? 0 : mats.get(grid[j] - 1).block, w = v - Math.max(1, b);
				if (b >= 15 || w <= l[j]) continue;
				l[j] = (byte) w;
				todo.add(j);
			}
		}
	}

	private static final double[] BRIGHT = new double[1501];

	static {
		for (int i = 0; i < BRIGHT.length; i++) {
			double f = i / 1500.0, g = f / (4 - 3 * f);
			BRIGHT[i] = 0.5 * g + 0.5 * (1 - Math.pow(1 - g, 4));
		}
	}

	private static double bright(double level) {
		return BRIGHT[(int) (level * 100 + 0.5)];
	}

	/** Daylight, lamplight, and 0 inside of something solid. */
	private double[] lightAt(int x, int y, int z) {
		x -= X0;
		y -= Y0;
		z -= Z0;
		if (x < 0 || y < 0 || z < 0 || x >= NX || y >= NY || z >= NZ) return AIR;
		int i = idx(x, y, z);
		return new double[] {sky[i], lit[i], grid[i] > 0 && mats.get(grid[i] - 1).block >= 15 ? 0 : 1};
	}

	/** The color at the end of a look. */
	private double[] shade(double ox, double oy, double oz, double dx, double dy, double dz, int depth, boolean water, int ix, int iy, int iz) {
		Hit h = trace(ox, oy, oz, dx, dy, dz, water, ix, iy, iz);
		if (h == null) return sky(dx, dy, dz);
		double[] c = rgb(h.texel);
		double px = ox + dx * h.t, py = oy + dy * h.t, pz = oz + dz * h.t, day, lamp, corner = 1, face = h.cross ? 1 : h.axis == 1 ? h.sign > 0 ? 1 : 0.5 : h.axis == 2 ? 0.8 : 0.6;
		int nx = h.axis == 0 ? h.sign : 0, ny = h.axis == 1 ? h.sign : 0, nz = h.axis == 2 ? h.sign : 0;
		if (h.cross || !h.m.whole) {
			double[] out = lightAt(h.x + nx, h.y + ny, h.z + nz), in = lightAt(h.x, h.y, h.z);
			if (in[2] == 0) in = out;
			day = Math.max(in[0], h.cross ? 0 : out[0]);
			lamp = Math.max(in[1], out[1]);
			if (h.m.stepped && ny == 0 && at(h.x, h.y - 1, h.z) != null && py - h.y < 0.3) corner = 0.92;
		} else {
			// Every corner of a side has the light of the four blocks around it, and between them it changes softly.
			int cx = h.x + nx, cy = h.y + ny, cz = h.z + nz, ux = h.axis == 0 ? 0 : 1, uz = 1 - ux, vy = h.axis == 1 ? 0 : 1, vz = 1 - vy;
			double u = clamp(h.axis == 0 ? pz - h.z : px - h.x), v = clamp(h.axis == 1 ? pz - h.z : py - h.y);
			double[] mid = lightAt(cx, cy, cz);
			day = lamp = corner = 0;
			for (int a = -1; a < 2; a += 2)
				for (int b = -1; b < 2; b += 2) {
					double w = (a < 0 ? 1 - u : u) * (b < 0 ? 1 - v : v);
					if (w == 0) continue;
					double[] l1 = lightAt(cx + ux * a, cy, cz + uz * a), l2 = lightAt(cx, cy + vy * b, cz + vz * b),
							 l3 = l1[2] == 0 && l2[2] == 0 ? l1 : lightAt(cx + ux * a, cy + vy * b, cz + uz * a + vz * b);
					double n = mid[2] + l1[2] + l2[2] + l3[2];
					day += w * (n == 0 ? mid[0] : (mid[0] * mid[2] + l1[0] * l1[2] + l2[0] * l2[2] + l3[0] * l3[2]) / n);
					lamp += w * (n == 0 ? mid[1] : (mid[1] * mid[2] + l1[1] * l1[2] + l2[1] * l2[2] + l3[1] * l3[2]) / n);
					corner += w * (1 + 0.6 + 0.8 * (l1[2] + l2[2] + l3[2])) / 4;
				}
		}
		if (h.m.glow) {
			face = corner = 1;
			lamp = 15;
		}
		double s = bright(day) * DAY, b = bright(lamp);
		for (int i = 0; i < 3; i++) c[i] *= Math.max(0.045, Math.min(1, s * SKYTINT[i] + b * (i == 0 ? 1 : i == 1 ? 0.9 : 0.72))) * face * corner;
		if (h.m.alpha < 1 && depth < 5) {
			double e = 1e-4, a = h.m.liquid ? Math.min(0.93, h.m.alpha + 0.25 * (1 - Math.abs(dy))) : h.m.alpha;
			c = mix(shade(px + dx * e, py + dy * e, pz + dz * e, dx, dy, dz, depth + 1, !h.m.liquid && water, h.x, h.y, h.z), c, a);
		}
		double fog = Math.min(0.55, Math.max(0, h.t - 30) / 420);
		return fog == 0 ? c : mix(c, sky(dx, 0.02, dz), fog);
	}

	private double[] sky(double dx, double dy, double dz) {
		double[] c = mix(HZ, ZN, Math.pow(clamp(dy * 1.6 + 0.05), 0.6));
		if (TIME > 11000 && TIME < 13800) c = mix(c, rgb(0xF08A3A), Math.max(0, -dx) * Math.max(0, 1 - Math.abs(dy) * 2.2) * Math.max(0, 1 - Math.abs(TIME - 12400) / 1700) * 0.85);
		if (DAY < 0.4 && dy > 0 && h((int) (Math.atan2(dz, dx) * 90), (int) (dy * 140), 77) > 0.996) c = mix(c, new double[] {1, 1, 1}, 0.8 * (1 - DAY * 2));
		return c;
	}
}
