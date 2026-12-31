package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;

/**
 * Colors that belong together, from the darkest to the lightest. Light falls from above, so whatever looks up gets one
 * of the light ones and whatever looks down one of the dark ones, the way builders shade by hand.
 */
final class Tones {
	/** What the steps and half blocks of a block are called. Anything that isn't in here has none. */
	private static final Map<String, String> STEPS = new HashMap<>();

	static {
		for (String same : ("stone cobblestone mossy_cobblestone andesite polished_andesite granite polished_granite diorite polished_diorite tuff polished_tuff cobbled_deepslate polished_deepslate blackstone "
				+ "polished_blackstone sandstone smooth_sandstone red_sandstone smooth_red_sandstone smooth_quartz prismarine dark_prismarine cut_copper exposed_cut_copper weathered_cut_copper oxidized_cut_copper bamboo_mosaic").split(" ")) STEPS.put(same, same);
		for (String brick : "stone_brick mossy_stone_brick tuff_brick deepslate_brick deepslate_tile polished_blackstone_brick prismarine_brick end_stone_brick mud_brick nether_brick red_nether_brick resin_brick".split(" ")) STEPS.put(brick + "s", brick);
		STEPS.put("bricks", "brick");
		STEPS.put("purpur_block", "purpur");
		STEPS.put("quartz_block", "quartz");
		for (String wood : "oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak bamboo crimson warped".split(" ")) STEPS.put(wood + "_planks", wood);
		// These have no steps of their own, but something else looks almost the same.
		String[] nearly = "sand smooth_sandstone cut_sandstone smooth_sandstone red_sand smooth_red_sandstone terracotta granite packed_mud mud_brick calcite polished_diorite white_concrete smooth_quartz deepslate cobbled_deepslate smooth_basalt cobbled_deepslate snow_block smooth_quartz".split(" ");
		for (int i = 0; i < nearly.length; i += 2) STEPS.put(nearly[i], nearly[i + 1]);
		for (String copper : "cut_copper exposed_cut_copper weathered_cut_copper oxidized_cut_copper".split(" ")) STEPS.put("waxed_" + copper, "waxed_" + copper);
	}

	/** What its stairs and slabs begin with, or null when there are none. */
	static String steps(String block) {
		return STEPS.get(block);
	}

	private final String[] from;
	/** How ragged the border between two tones is, as a share of one. */
	private final double ragged;

	Tones(double ragged, String... darkToLight) {
		this.ragged = ragged;
		this.from = darkToLight;
	}

	static Tones of(String... darkToLight) {
		return new Tones(0.5, darkToLight);
	}

	/** One of them: 0 is the darkest and 1 the lightest. */
	String at(Sketch s, double light, int x, int y, int z) {
		double soft = s.cloud(x, y, z, 5, 210) * 0.7 + grain(x, y, z) * 0.3;
		int i = (int) Math.floor(Sketch.clamp(light, 0, 0.9999) * from.length + soft * ragged);
		return from[Math.max(0, Math.min(from.length - 1, i))];
	}

	/** From -1 to 1, always the same for the same spot. */
	static double grain(int x, int y, int z) {
		long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L;
		h = (h ^ h >>> 13) * 1274126177L;
		h ^= h >>> 16;
		return (h & 0xFFFF) / 32767.5 - 1;
	}
}
