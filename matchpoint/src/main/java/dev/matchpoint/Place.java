package dev.matchpoint;

/** Where a round can be: one of the maps that come with the mod, or one that somebody built, by its name. */
public record Place(ArenaMap map, String own) implements Settings.Named {
	private static final String OWN = "own:";

	static Place of(ArenaMap map) {
		return new Place(map, "");
	}

	static Place of(OwnMaps.Own map) {
		return new Place(ArenaMap.OWN, map.name);
	}

	/** For a message to a panel, and back. */
	public String key() {
		return map == ArenaMap.OWN ? OWN + own : map.name();
	}

	public static Place read(String key) {
		if (key.startsWith(OWN)) return new Place(ArenaMap.OWN, key.substring(OWN.length()));
		for (ArenaMap map : ArenaMap.values()) if (map.name().equals(key)) return of(map);
		return of(ArenaMap.RANDOM);
	}

	@Override
	public String label() {
		return map == ArenaMap.OWN ? own : map.label;
	}

	@Override
	public String help() {
		return map == ArenaMap.OWN ? null : map.help();
	}
}
