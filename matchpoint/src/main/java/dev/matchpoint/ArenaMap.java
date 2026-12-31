package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap implements Settings.Named {
	MY_WORLD("My world", "Right where you're standing.", 0),
	COLOSSEUM("Colosseum", "Open sand, columns and stands.", 0.65),
	FROZEN_LAKE("Frozen Lake", "A ship that broke in two in the ice.", 0.7),
	SKY_ISLANDS("Sky Islands", "A temple and a mill on islands in the sky.", 0.8),
	JUNGLE("Jungle", "A temple with a jade face, a river and huts.", 0.7),
	MAZE("Maze", "Hedges, small towers and a glass house.", 0.7),
	CANYON("Canyon", "Red cliffs, a stone arch and a river.", 0.75),
	TOWN("Town", "A square, a church, a canal and old houses.", 0.75),
	VOLCANO("Volcano Island", "A black mountain, lava and stone faces.", 0.8),
	CHERRY_GROVE("Cherry Grove", "A pagoda in a pond, and pink trees.", 0.72),
	DESERT("Desert", "A white pyramid, an oasis and dunes.", 0.75),
	HARBOR("Pirate Harbor", "A big ship in a bay, piers and white houses.", 0.78),
	CASTLE("Castle Siege", "A white castle. Everyone starts outside.", 0.82),
	ROOFTOPS("Rooftops", "City roofs, trampolines and big gaps.", 0.75),
	GIANTS_ROOM("Giant's Room", "You're tiny. Climb the toys and the bed.", 0.75),
	WINTER_VILLAGE("Winter Village", "Log cabins, an ice rink and a train.", 0.8),
	HAUNTED_MANOR("Haunted Manor", "An old white house and a graveyard.", 0.8),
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
	LOBBY("The lobby", "Where you wait between games.", 0.5);

	/** The maps that get built in the sky. */
	public static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, FROZEN_LAKE, SKY_ISLANDS, JUNGLE, MAZE, CANYON, TOWN, VOLCANO, CHERRY_GROVE, DESERT, HARBOR, CASTLE, ROOFTOPS, GIANTS_ROOM, WINTER_VILLAGE, HAUNTED_MANOR);

	/** What you can choose: everything but the places that belong to a goal. */
	static ArenaMap[] choices() {
		return java.util.Arrays.stream(values()).filter(m -> !m.special() && m != OWN).toArray(ArenaMap[]::new);
	}

	/** What a fight there is like, in two or three words. */
	public String style() {
		return switch (this) {
			case COLOSSEUM -> "Straight-up fights";
			case FROZEN_LAKE -> "Fast and slippery";
			case SKY_ISLANDS -> "Knock them off";
			case JUNGLE -> "Sneak and ambush";
			case MAZE -> "Blind corners";
			case CANYON -> "Bows and high ground";
			case TOWN -> "House to house";
			case VOLCANO -> "Fight for the top";
			case CHERRY_GROVE -> "Hide in the blossom";
			case DESERT -> "Wide open";
			case HARBOR -> "Decks and deep water";
			case CASTLE -> "Storm it, then hold it";
			case ROOFTOPS -> "Leaps and trampolines";
			case GIANTS_ROOM -> "Climb everything";
			case WINTER_VILLAGE -> "Street to street";
			case HAUNTED_MANOR -> "Room to room";
			default -> "";
		};
	}

	/** The time of day it looks best in. Never so late that it's hard to see. */
	int time() {
		return switch (this) {
			case GLASS_BRIDGE -> 12800;
			case SNOW_TOWER -> 12900;
			case ANVIL_YARD, WINTER_VILLAGE -> 12300;
			case HAUNTED_MANOR -> 12600;
			case ROOFTOPS -> 13000;
			case VOLCANO -> 12500;
			case HARBOR, DESERT, CASTLE -> 11000;
			case CHERRY_GROVE, SKY_ISLANDS, STAGE, RING, LOBBY, SKY_RING, BRIDGE_ISLES -> 1500;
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
