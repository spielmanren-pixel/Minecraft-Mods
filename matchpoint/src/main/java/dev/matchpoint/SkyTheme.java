package dev.matchpoint;

import java.util.List;

/** Where Sky wars is played. */
public enum SkyTheme implements Settings.Named {
	ISLANDS("Sky wars islands"),
	OWN("Your own map");

	/** The ones that come with the mod. */
	public static final List<SkyTheme> BUILT = java.util.Arrays.stream(values()).filter(t -> t != OWN).toList();

	private final String label;

	SkyTheme(String label) {
		this.label = label;
	}

	@Override
	public String label() {
		return label;
	}

	/** Somebody's own map needs a place to start for two, and a chest to loot. */
	static boolean fits(OwnMaps.Own map) {
		if (map.chests < 0) map.chests = (int) java.util.Arrays.stream(map.blocks).filter(b -> b.is(net.minecraft.world.level.block.Blocks.CHEST)).count();
		return map.starts.length > 1 && map.chests > 0;
	}
}
