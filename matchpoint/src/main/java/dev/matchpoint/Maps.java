package dev.matchpoint;

/** How every built map looks. Each one is drawn on a {@link Sketch}, and plays differently from all the others. */
final class Maps {
	private Maps() {
	}

	static void draw(String map, Sketch s) {
		WildMaps wild = new WildMaps(s);
		BuiltMaps built = new BuiltMaps(s);
		StreetMaps street = new StreetMaps(s);
		OddMaps odd = new OddMaps(s);
		switch (map) {
			case "COLOSSEUM" -> built.colosseum();
			case "LAVA_BRIDGES" -> built.lavaBridges();
			case "MAZE" -> built.maze();
			case "DESERT" -> built.desert();
			case "FROZEN_LAKE" -> wild.frozenLake();
			case "CHERRY_GROVE" -> wild.cherryGrove();
			case "JUNGLE" -> wild.jungle();
			case "VOLCANO" -> wild.volcano();
			case "CANYON" -> wild.canyon();
			case "TOWN" -> street.town();
			case "CASTLE" -> street.castle();
			case "HARBOR" -> street.harbor();
			case "ROOFTOPS" -> street.rooftops();
			case "SKY_ISLANDS" -> odd.skyIslands();
			case "MOON" -> odd.moon();
			case "GIANTS_ROOM" -> odd.giantsRoom();
			case "SUNKEN_CITY" -> odd.sunkenCity();
			case "MUSHROOMS" -> wild.mushrooms();
			case "SWAMP" -> wild.swamp();
			case "CRYSTAL_CAVERN" -> wild.crystals();
			default -> throw new IllegalArgumentException(map + " has nothing to build");
		}
		// Nothing in anyone's way where they start.
		for (int i = 0; i < s.players; i++) {
			int[] at = s.start(i);
			s.around(at[0], at[1], -1, 1.5, (x, z, d) -> {
				for (int y = 0; y < 3; y++) if (!s.solid(x, y, z) || d == 0) s.clear(x, y, z);
			});
			// And nothing hot under their feet.
			s.around(at[0], at[1], -1, 2.5, (x, z, d) -> {
				for (int y = -1; y < 2; y++) if (String.valueOf(s.get(x, y, z)).matches("(magma_block|.*campfire|fire|cactus|sweet_berry).*")) s.set(x, y, z, "blackstone");
			});
		}
		s.fence(s.bottom);
		s.base();
	}
}
