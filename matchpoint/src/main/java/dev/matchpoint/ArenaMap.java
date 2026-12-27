package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap {
	MY_WORLD("My world", "Fight right here, spread around where you're standing.", 0),
	COLOSSEUM("Colosseum", "Wide open sand with a few pillars. Straight-up melee, nowhere to hide.", 0.65),
	FROZEN_LAKE("Frozen Lake", "A huge slippery lake with ice spikes. Fast, slidy fights.", 0.7),
	SKY_ISLANDS("Sky Islands", "Floating islands and thin bridges. Falling off is deadly, so knock people off!", 0.8),
	LAVA_BRIDGES("Lava Bridges", "Narrow paths over a lava lake. Control the middle and mind your step.", 0.75),
	JUNGLE("Jungle", "Tall trees, bushes and old walls. Sneak, hide and ambush.", 0.7),
	MAZE("Maze", "Tight rings of corridors with blind corners. Close-up surprises.", 0.7),
	CANYON("Canyon", "Tall mesas with ramps. Grab the high ground and bring a bow.", 0.75),
	RANDOM("Surprise me", "A different built map every round.", 0);

	/** The maps that get built in the sky. */
	static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, FROZEN_LAKE, SKY_ISLANDS, LAVA_BRIDGES, JUNGLE, MAZE, CANYON);

	public final String label;
	public final String description;
	/** How far from the middle players start, as a share of the map's radius. */
	final double startDistance;

	ArenaMap(String label, String description, double startDistance) {
		this.label = label;
		this.description = description;
		this.startDistance = startDistance;
	}
}
