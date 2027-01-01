package dev.matchpoint;

/** How every built map looks. Each one is drawn on a {@link Sketch}, and plays differently from all the others. */
final class Maps {
	private Maps() {
	}

	/** Where everyone starts on this one, or null where that's simply a circle. */
	static int[][] starts(String map, int radius, int players) {
		return switch (map) {
			case "COLOSSEUM" -> ColosseumMap.starts(radius, players);
			case "JUNGLE" -> JungleMap.starts(radius, players);
			case "CANYON" -> CanyonMap.starts(radius, players);
			case "TOWN" -> TownMap.starts(radius, players);
			case "VOLCANO" -> VolcanoMap.starts(radius, players);
			case "CASTLE" -> CastleMap.starts(radius, players);
			case "HAUNTED_MANOR" -> ManorMap.starts(radius, players);
			case "SKY_ISLANDS" -> SkyMap.starts(radius, players);
			default -> null;
		};
	}

	static void draw(String map, Sketch s) {
		s.ownStarts = starts(map, s.radius, s.players);
		switch (map) {
			case "COLOSSEUM" -> new ColosseumMap(s).draw();
			case "JUNGLE" -> new JungleMap(s).draw();
			case "VOLCANO" -> new VolcanoMap(s).draw();
			case "CANYON" -> new CanyonMap(s).draw();
			case "TOWN" -> new TownMap(s).draw();
			case "CASTLE" -> new CastleMap(s).draw();
			case "ROOFTOPS" -> new RoofMap(s).draw();
			case "SKY_ISLANDS" -> new SkyMap(s).draw();
			case "GIANTS_ROOM" -> new RoomMap(s).draw();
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
		skirts(s);
		// The wall around it first: what's shut in between a rock and the wall is a hole too.
		s.fence(s.bottom);
		Pockets.fill(s);
		s.base();
	}

	/** Grass grows where the ground goes up a step, so nobody looks at bare earth. */
	private static void skirts(Sketch s) {
		s.disc(s.radius + 12, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!s.empty(x, y, z) || !"grass_block".equals(s.get(x, y - 1, z)) || s.toStart(x, z) < 1.5) return;
			for (int[] side : Site.SIDES) if ("grass_block".equals(s.get(x + side[0], y, z + side[1])) && s.empty(x + side[0], y + 1, z + side[1])) {
				if (Tones.grain(x, y, z) < 0.8) s.set(x, y, z, Tones.grain(z, y + 7, x) < 0.12 ? "fern" : "short_grass");
				return;
			}
		});
	}
}
