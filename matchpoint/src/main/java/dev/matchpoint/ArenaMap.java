package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap implements Settings.Named {
	MY_WORLD("My world", "Fight right here, spread around where you're standing.", 0),
	COLOSSEUM("Colosseum", "Open sand between broken columns, and rows of seats all around. Straight-up fighting, nowhere to hide.", 0.65),
	FROZEN_LAKE("Frozen Lake", "Slippery ice, spikes to duck behind, and a ship that got stuck in the middle. Fast, slidy fights.", 0.7),
	SKY_ISLANDS("Sky Islands", "Floating islands and bridges without rails. Falling off is deadly, so knock people off!", 0.8),
	LAVA_BRIDGES("Lava Fortress", "Narrow roads over a lake of lava, towers on the way, and a throne in the middle worth holding.", 0.75),
	JUNGLE("Jungle", "A temple, a brook, and huts high up in giant trees with hanging bridges between them. Sneak and ambush.", 0.7),
	MAZE("Maze", "Four gardens in one: hedges, a crypt, a library and an old temple. Blind corners and close-up surprises.", 0.7),
	CANYON("Canyon", "Tall mesas joined by rope bridges, over a dry river. Grab the high ground and bring a bow.", 0.75),
	TOWN("Town", "Streets, houses with two floors and a church tower around a market. Fight room to room, or shoot from the windows.", 0.75),
	MUSHROOMS("Mushrooms", "Climb the giants, jump from cap to cap, and let the slime catch you.", 0.7),
	VOLCANO("Volcano Island", "Beaches, palms, and a steep climb between streams of lava. Whoever holds the crater sees everyone.", 0.8),
	CHERRY_GROVE("Cherry Grove", "Hills under pink cherry trees, a winding river with red bridges, and a shrine in the middle. Hide in the blossom, then fight for the shrine.", 0.72),
	DESERT("Desert Battleground", "Dunes to duck behind, ruins and an oasis, and a pyramid with a tomb inside. Take the top, or the treasure room.", 0.75),
	HARBOR("Pirate Harbor", "Piers, a lighthouse and big ships in deep water. Fight from deck to deck, or swim underneath and climb aboard.", 0.78),
	CASTLE("Castle Siege", "Everybody starts outside. Over the wall, through the gate or across the moat: take the castle, then keep it.", 0.82),
	SWAMP("Misty Swamp", "Huts on stilts and planks over dark water, with a witch's house in the middle. Hide between the roots.", 0.72),
	CRYSTAL_CAVERN("Crystal Cavern", "The bottom of a giant hole full of crystals. The big ones are ramps, and the pools light the way.", 0.72),
	SUNKEN_CITY("Sunken City", "Half of the fight is under water. Everyone can breathe down there, and swims like a fish.", 0.75),
	ROOFTOPS("Rooftops", "A city at the height of its roofs. Jump the gaps, use the trampolines, and don't look down.", 0.75),
	MOON("The Moon", "Hardly any gravity, craters to hide in, and a glass base to fight over. Every jump takes ages.", 0.75),
	GIANTS_ROOM("Giant's Room", "You're as small as a mouse. Climb the toys, the bed, the bookshelf and one very big teddy bear.", 0.75),
	VOTE("Players vote", "Everyone votes in chat between a few random maps.", 0),
	RANDOM("Surprise me", "A different built map every round.", 0),

	// Places that belong to a goal. They aren't in the list of maps.
	STAGE("The stage", "Platforms in the sky, with nothing under them.", 0.55),
	RING("The ring", "A ring in the sky that keeps getting smaller.", 0.7),
	SNOW_TOWER("The snow tower", "Floors of snow above each other.", 0.75),
	SAND_TOWER("The crumbling tower", "Floors that fall away under your feet.", 0.75),
	COLOR_FLOOR("The dance floor", "A floor of colors in the sky.", 0.5),
	WHITE_HALL("The white hall", "All white, until you walk on it.", 0.75),
	PLOTS("The building site", "A plot for everyone.", 0.8),
	BED_ISLANDS("Bed Wars islands", "An island with a bed for every team, over the void.", 0.7),
	LOBBY("The lobby", "The island you come back to between games.", 0.5);

	/** The maps that get built in the sky. */
	public static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, FROZEN_LAKE, SKY_ISLANDS, LAVA_BRIDGES, JUNGLE, MAZE, CANYON, TOWN, MUSHROOMS, VOLCANO, CHERRY_GROVE, DESERT, HARBOR, CASTLE, SWAMP, CRYSTAL_CAVERN, SUNKEN_CITY, ROOFTOPS, MOON, GIANTS_ROOM);

	/** What you can choose: everything but the places that belong to a goal. */
	static ArenaMap[] choices() {
		return java.util.Arrays.stream(values()).filter(m -> !m.special()).toArray(ArenaMap[]::new);
	}

	/** What a fight there is like, in two or three words. */
	public String style() {
		return switch (this) {
			case COLOSSEUM -> "Straight-up fights";
			case FROZEN_LAKE -> "Fast and slippery";
			case SKY_ISLANDS -> "Knock them off";
			case LAVA_BRIDGES -> "Narrow roads";
			case JUNGLE -> "Sneak and ambush";
			case MAZE -> "Blind corners";
			case CANYON -> "Bows and high ground";
			case TOWN -> "House to house";
			case MUSHROOMS -> "Jump from cap to cap";
			case VOLCANO -> "Fight for the top";
			case CHERRY_GROVE -> "Hide in the blossom";
			case DESERT -> "Wide open";
			case HARBOR -> "Decks and deep water";
			case CASTLE -> "Storm it, then hold it";
			case SWAMP -> "Dark and close";
			case CRYSTAL_CAVERN -> "Ramps and depths";
			case SUNKEN_CITY -> "Under water";
			case ROOFTOPS -> "Leaps and trampolines";
			case MOON -> "Huge jumps";
			case GIANTS_ROOM -> "Climb everything";
			default -> "";
		};
	}

	/** The time of day it looks best in. Never so late that it's hard to see. */
	int time() {
		return switch (this) {
			case MOON -> 18000;
			case ROOFTOPS, LAVA_BRIDGES -> 13000;
			case SWAMP -> 12200;
			case VOLCANO -> 12500;
			case HARBOR, DESERT, CASTLE -> 11000;
			case CHERRY_GROVE, SKY_ISLANDS -> 1500;
			case MUSHROOMS -> 12000;
			default -> 6000;
		};
	}

	/** Belongs to a goal, so it can't be chosen by itself. */
	boolean special() {
		return ordinal() > RANDOM.ordinal();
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
