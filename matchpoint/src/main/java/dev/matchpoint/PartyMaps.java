package dev.matchpoint;

/** Which place belongs to which goal, and where everyone starts there. */
final class PartyMaps {
	private PartyMaps() {
	}

	static void draw(String map, Sketch s, int floors) {
		s.bottom = -26;
		Site place = switch (map) {
			case "STAGE" -> new StageMap(s);
			case "RING" -> new RingMap(s);
			case "SNOW_TOWER" -> new TowerMap(s, floors);
			case "PLOTS" -> new PlotsMap(s);
			case "STADIUM" -> new StadiumMap(s);
			case "ANVIL_YARD" -> new ForgeMap(s);
			case "GLASS_BRIDGE" -> new GeodeMap(s);
			case "BRIDGE_ISLES" -> new BalloonMap(s);
			case "SKY_RING" -> new OrreryMap(s);
			case "LOBBY" -> new LobbyMap(s);
			case "DETAILS" -> new DetailMap(s);
			default -> throw new IllegalArgumentException(map + " doesn't belong to a goal");
		};
		place.draw();
	}

	/** Where everyone starts, sideways and towards the south, or null where that's simply a circle. */
	static int[][] starts(String map, int players) {
		if (map.equals("LOBBY")) return LobbyMap.starts(players);
		if (map.equals("DETAILS")) return DetailMap.starts(players);
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) {
			if (map.equals("PLOTS")) {
				int columns = Build.columns(players), rows = (players + columns - 1) / columns;
				starts[i] = new int[] {(int) Math.round((i % columns - (columns - 1) / 2.0) * Build.SPACING), (int) Math.round((i / columns - (rows - 1) / 2.0) * Build.SPACING)};
			} else if (map.equals("SKY_RING")) starts[i] = OrreryMap.isle(i, players);
			else return null;
		}
		return starts;
	}
}
