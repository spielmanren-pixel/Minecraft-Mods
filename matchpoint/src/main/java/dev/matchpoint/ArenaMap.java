package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap implements Settings.Named {
	MY_WORLD("My world", "Right where you're standing.", 0),
	COLOSSEUM("Colosseum", "An obelisk, four arches and full stands.", 0.65),
	SKY_ISLANDS("Sky Islands", "Houses in the sky, and bridges to the middle.", 0.8),
	JUNGLE("Jungle", "A temple with a face, a river and treetops.", 0.7),
	CANYON("Canyon", "A deep canyon with a town in its walls.", 0.75),
	TOWN("Town", "A clock tower and houses joined by bridges.", 0.75),
	VOLCANO("Volcano Island", "Lava splits the island. Go over or through.", 0.8),
	CASTLE("Castle Siege", "Climb the walls, or hold them.", 0.82),
	ROOFTOPS("Rooftops", "City roofs, trampolines and big gaps.", 0.75),
	GIANTS_ROOM("Giant's Room", "You're tiny. Climb the toys and the bed.", 0.75),
	HAUNTED_MANOR("Haunted Manor", "One dark house, and a tunnel from every crypt.", 0.8),
	VOTE("Players vote", "Everyone votes on a few maps.", 0),
	RANDOM("Random map", "A new one every round.", 0),
	/** One that somebody built. Which one is in the settings. */
	OWN("Your own map", "Built by one of you.", 0.7),

	// Places that belong to a goal. They aren't in the list of maps.
	STAGE("The stage", "A giant tree stump with red mushrooms.", 0.55),
	RING("The ring", "A ring of sand between giant drums.", 0.7),
	SNOW_TOWER("The snow tower", "A ruined tower with floors of snow.", 0.75),
	PLOTS("The building site", "A plot for each of you under a big crane.", 0.8),
	BED_ISLANDS("Bed Wars islands", "An island with a bed for every team.", 0.7),
	STADIUM("The stadium", "Grass, two goals and full stands.", 0.5),
	ANVIL_YARD("The anvil yard", "An old ironworks and a floor to stay off.", 0.6),
	GLASS_BRIDGE("The glass bridge", "Two panes in every row, between crystals.", 0.9),
	BRIDGE_ISLES("Two islands", "Two islands under balloons, and a bridge.", 0.6),
	SKY_RING("Sky wars islands", "Islands around a model of the planets.", 0.7),
	LOBBY("The lobby", "Where you wait between games.", 0.5),
	/** Only to look at. */
	DETAILS("Details", "Small things for the other maps.", 0.5);

	/** The maps that get built in the sky. */
	public static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, SKY_ISLANDS, JUNGLE, CANYON, TOWN, VOLCANO, CASTLE, ROOFTOPS, GIANTS_ROOM, HAUNTED_MANOR);

	/** What you can choose: everything but the places that belong to a goal. */
	static ArenaMap[] choices() {
		return java.util.Arrays.stream(values()).filter(m -> !m.special() && m != OWN).toArray(ArenaMap[]::new);
	}

	/** What a fight there is like, in two or three words. */
	public String style() {
		return switch (this) {
			case COLOSSEUM -> "Straight-up fights";
			case SKY_ISLANDS -> "Knock them off";
			case JUNGLE -> "Sneak and ambush";
			case CANYON -> "Bows and high ground";
			case TOWN -> "House to house";
			case VOLCANO -> "Cross the lava";
			case CASTLE -> "Storm it, then hold it";
			case ROOFTOPS -> "Leaps and trampolines";
			case GIANTS_ROOM -> "Climb everything";
			case HAUNTED_MANOR -> "Room to room";
			default -> "";
		};
	}

	/** The time of day it looks best in. Never so late that it's hard to see. */
	int time() {
		return switch (this) {
			case GLASS_BRIDGE -> 12800;
			case SNOW_TOWER -> 12900;
			case ANVIL_YARD -> 12300;
			case HAUNTED_MANOR -> 12600;
			case ROOFTOPS -> 13000;
			case VOLCANO -> 12500;
			case CASTLE -> 11000;
			case SKY_ISLANDS, STAGE, RING, LOBBY, SKY_RING, BRIDGE_ISLES -> 1500;
			default -> 6000;
		};
	}

	/** Belongs to a goal, so it can't be chosen by itself. */
	public boolean special() {
		return ordinal() > OWN.ordinal();
	}

	public final String label;
	public final String description;
	/** How far from the middle players start, as a share of the map's radius. */
	final double startDistance;

	ArenaMap(String label, String description, double startDistance) {
		this.label = label;
		this.description = description;
		this.startDistance = startDistance;
	}

	@Override
	public String label() {
		return label;
	}

	@Override
	public String help() {
		return description;
	}
}
