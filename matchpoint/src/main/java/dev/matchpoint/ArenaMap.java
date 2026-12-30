package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap implements Settings.Named {
	MY_WORLD("My world", "Fight in your own world, right where you're standing.", 0),
	COLOSSEUM("Colosseum", "Open sand, broken columns and full stands. Nowhere to hide.", 0.65),
	FROZEN_LAKE("Frozen Lake", "Slippery ice, tall spikes and a pirate ship stuck in the middle.", 0.7),
	SKY_ISLANDS("Sky Islands", "Islands in the sky with bridges between them. Don't fall off.", 0.8),
	LAVA_BRIDGES("Lava Fortress", "A black castle in a lake of lava, with a throne worth fighting for.", 0.75),
	JUNGLE("Jungle", "A lost temple, tree houses and hanging bridges.", 0.7),
	MAZE("Maze", "A garden, a crypt, a library and a water temple, all in one maze.", 0.7),
	CANYON("Canyon", "Red cliffs, rope bridges and an old mine. Get up high and bring a bow.", 0.75),
	TOWN("Town", "Houses you can walk into, a market and a church tower.", 0.75),
	MUSHROOMS("Mushrooms", "Giant mushrooms to climb and bounce on.", 0.7),
	VOLCANO("Volcano Island", "A beach, a jungle and a volcano. Fight your way to the crater.", 0.8),
	CHERRY_GROVE("Cherry Grove", "Pink trees, red gates and a tall temple in the middle.", 0.72),
	DESERT("Desert Battleground", "A pyramid with a tomb inside, an oasis and a market.", 0.75),
	HARBOR("Pirate Harbor", "Pirate ships, piers and a cave shaped like a skull.", 0.78),
	CASTLE("Castle Siege", "You all start outside. Get in, take the castle and keep it.", 0.82),
	SWAMP("Misty Swamp", "Dark water, crooked trees and a witch's house.", 0.72),
	CRYSTAL_CAVERN("Crystal Cavern", "A valley of giant crystals you can climb.", 0.72),
	SUNKEN_CITY("Sunken City", "Ruins under the sea. You can breathe and you swim fast.", 0.75),
	ROOFTOPS("Rooftops", "Neon lights, trampolines and big gaps. Don't look down.", 0.75),
	MOON("The Moon", "A moon base, a rocket and a crashed saucer. Every jump is huge.", 0.75),
	GIANTS_ROOM("Giant's Room", "You're as small as a mouse. Climb the bed, the desk and the toys.", 0.75),
	CARNIVAL("The Carnival", "A roller coaster you can run on, a big wheel and a circus tent.", 0.8),
	WINTER_VILLAGE("Winter Village", "Snowy streets, an ice rink, a train and a giant tree full of lights.", 0.8),
	HAUNTED_MANOR("Haunted Manor", "A big old house, a graveyard, and a secret way in.", 0.8),
	CANDY_ISLAND("Candy Island", "A gingerbread castle, donuts to run through and bouncy jelly.", 0.78),
	VOTE("Players vote", "Everyone votes between a few random maps.", 0),
	RANDOM("Surprise me", "A random map every round.", 0),

	// Places that belong to a goal. They aren't in the list of maps.
	STAGE("The stage", "Platforms in the sky with nothing below.", 0.55),
	RING("The ring", "A ring in the sky that keeps shrinking.", 0.7),
	SNOW_TOWER("The snow tower", "Floors of snow, one above the other.", 0.75),
	SAND_TOWER("The crumbling tower", "Floors that fall away under your feet.", 0.75),
	COLOR_FLOOR("The dance floor", "A floor full of colors.", 0.5),
	WHITE_HALL("The white hall", "White until you walk on it.", 0.75),
	PLOTS("The building site", "A plot for each of you.", 0.8),
	BED_ISLANDS("Bed Wars islands", "An island with a bed for every team.", 0.7),
	COURT("The court", "Two halves, a line and a few balls.", 0.7),
	STADIUM("The stadium", "Grass, two goals and full stands.", 0.5),
	LASER_HALL("The laser hall", "Dark walls, bright edges and mirrors.", 0.8),
	ICE_TRACK("The ice track", "A track of ice through snowy hills.", 0.7),
	ANVIL_YARD("The anvil yard", "Cranes, chimneys and a floor to stay off.", 0.6),
	GLASS_BRIDGE("The glass bridge", "Two panes in every row.", 0.9),
	BRIDGE_ISLES("Two islands", "Two islands with a bridge between them.", 0.6),
	SKY_RING("Sky wars islands", "An island with chests for each of you.", 0.7),
	LOBBY("The lobby", "Where you wait between games.", 0.5);

	/** The maps that get built in the sky. */
	public static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, FROZEN_LAKE, SKY_ISLANDS, LAVA_BRIDGES, JUNGLE, MAZE, CANYON, TOWN, MUSHROOMS, VOLCANO, CHERRY_GROVE, DESERT, HARBOR, CASTLE, SWAMP, CRYSTAL_CAVERN, SUNKEN_CITY, ROOFTOPS, MOON, GIANTS_ROOM, CARNIVAL, WINTER_VILLAGE, HAUNTED_MANOR, CANDY_ISLAND);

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
			case CARNIVAL -> "Fight on the rides";
			case WINTER_VILLAGE -> "Street to street";
			case HAUNTED_MANOR -> "Room to room";
			case CANDY_ISLAND -> "Bounce and climb";
			default -> "";
		};
	}

	/** The time of day it looks best in. Never so late that it's hard to see. */
	int time() {
		return switch (this) {
			case MOON, COLOR_FLOOR, LASER_HALL -> 18000;
			case GLASS_BRIDGE -> 14000;
			case ANVIL_YARD, CARNIVAL, WINTER_VILLAGE -> 12300;
			case HAUNTED_MANOR -> 12600;
			case ICE_TRACK, COURT -> 9000;
			case ROOFTOPS, LAVA_BRIDGES -> 13000;
			case SWAMP -> 12200;
			case VOLCANO -> 12500;
			case HARBOR, DESERT, CASTLE -> 11000;
			case CHERRY_GROVE, SKY_ISLANDS, STAGE, RING, LOBBY, SKY_RING, BRIDGE_ISLES -> 1500;
			case SAND_TOWER -> 11000;
			case MUSHROOMS -> 12000;
			default -> 6000;
		};
	}

	/** Belongs to a goal, so it can't be chosen by itself. */
	public boolean special() {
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
