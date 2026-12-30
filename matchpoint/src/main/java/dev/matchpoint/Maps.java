package dev.matchpoint;

/** How every built map looks. Each one is drawn on a {@link Sketch}, and plays differently from all the others. */
final class Maps {
	private Maps() {
	}

	static void draw(String map, Sketch s) {
		switch (map) {
			case "COLOSSEUM" -> new ColosseumMap(s).draw();
			case "LAVA_BRIDGES" -> new LavaMap(s).draw();
			case "MAZE" -> new MazeMap(s).draw();
			case "DESERT" -> new DesertMap(s).draw();
			case "FROZEN_LAKE" -> new FrozenMap(s).draw();
			case "CHERRY_GROVE" -> new CherryMap(s).draw();
			case "JUNGLE" -> new JungleMap(s).draw();
			case "VOLCANO" -> new VolcanoMap(s).draw();
			case "CANYON" -> new CanyonMap(s).draw();
			case "TOWN" -> new TownMap(s).draw();
			case "CASTLE" -> new CastleMap(s).draw();
			case "HARBOR" -> new HarborMap(s).draw();
			case "ROOFTOPS" -> new RoofMap(s).draw();
			case "SKY_ISLANDS" -> new SkyMap(s).draw();
			case "MOON" -> new MoonMap(s).draw();
			case "GIANTS_ROOM" -> new RoomMap(s).draw();
			case "SUNKEN_CITY" -> new SunkenMap(s).draw();
			case "MUSHROOMS" -> new MushroomMap(s).draw();
			case "SWAMP" -> new SwampMap(s).draw();
			case "CRYSTAL_CAVERN" -> new CrystalMap(s).draw();
			case "CARNIVAL" -> new CarnivalMap(s).draw();
			case "WINTER_VILLAGE" -> new WinterMap(s).draw();
			case "CANDY_ISLAND" -> new CandyMap(s).draw();
			case "HAUNTED_MANOR" -> new ManorMap(s).draw();
			default -> throw new IllegalArgumentException(map + " has nothing to build");
		}
		// Nothing in anyone's way where they start.
		for (int i = 0; i < s.players; i++) {
			int[] at = s.start(i);
			s.around(at[0], at[1], -1, 1.5, (x, z, d) -> {
				// Dry ground under everyone's feet, whatever the map has there.
				if (!s.solid(x, -1, z)) {
					String near = "stone_bricks";
					for (int out = 2; out < 6; out++) if (s.solid(x + out, -1, z)) near = s.get(x + out, -1, z);
					s.set(x, -1, z, near);
					s.set(x, -2, z, "stone");
				}
				if (d < 1.2) s.floor(x, z, 0);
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
