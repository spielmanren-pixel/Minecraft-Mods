package dev.matchpoint;

/** Where the fight happens. Each built map is meant to play differently, not just look different. */
public enum ArenaMap implements Settings.Named {
	MY_WORLD("My world", "Fight right here, spread around where you're standing.", 0),
	COLOSSEUM("Colosseum", "Wide open sand with a few pillars. Straight-up melee, nowhere to hide.", 0.65),
	FROZEN_LAKE("Frozen Lake", "A huge slippery lake with ice spikes. Fast, slidy fights.", 0.7),
	SKY_ISLANDS("Sky Islands", "Floating islands and thin bridges. Falling off is deadly, so knock people off!", 0.8),
	LAVA_BRIDGES("Lava Bridges", "Narrow paths over a lava lake. Control the middle and mind your step.", 0.75),
	JUNGLE("Jungle", "Tall trees, bushes and old walls. Sneak, hide and ambush.", 0.7),
	MAZE("Maze", "Tight rings of corridors with blind corners. Close-up surprises.", 0.7),
	CANYON("Canyon", "Tall mesas with ramps. Grab the high ground and bring a bow.", 0.75),
	TOWN("Town", "Houses with two floors around a square. Fight room to room, or shoot from the windows.", 0.75),
	MUSHROOMS("Mushrooms", "Climb giant mushrooms and jump down. Slime pads break your fall.", 0.7),
	VOLCANO("Volcano", "A steep climb to a crater full of lava. Whoever holds the top sees everyone.", 0.8),
	CHERRY_GROVE("Cherry Grove", "Rolling hills under pink cherry trees, with a pond and a shrine on the middle. Hide in the blossom, then fight for the shrine.", 0.72),
	VOTE("Players vote", "Everyone votes in chat between a few random maps.", 0),
	RANDOM("Surprise me", "A different built map every round.", 0);

	/** The maps that get built in the sky. */
	static final java.util.List<ArenaMap> BUILT = java.util.List.of(COLOSSEUM, FROZEN_LAKE, SKY_ISLANDS, LAVA_BRIDGES, JUNGLE, MAZE, CANYON, TOWN, MUSHROOMS, VOLCANO, CHERRY_GROVE);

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
