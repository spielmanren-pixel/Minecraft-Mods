package dev.matchpoint;

/** The docks in the lobby where people practice, each on its own stretch of the shore. Only where everything is. */
enum Lane {
	BOW("Bow", "practice_moving_bow", -17), FIREBALLS("Fireball jumps", "practice_platforms", -3), BRIDGING("Bridging", "practice_bridging", 11), BEDS("Bed breaking", "practice_three_beds", 25);

	/** Where the planks begin and end. */
	static final int FROM = 31, END = 42;
	/** The walk along the shore that all of them start from. */
	static final int NORTH = -20, SOUTH = 29;

	final String label, key;
	final int z;

	Lane(String label, String key, int z) {
		this.label = label;
		this.key = key;
		this.z = z;
	}

	/** The plate that starts it, and the first open air of whatever has to be reached. */
	int[] start() {
		return new int[] {END - 1, 0, z};
	}

	int[] goal() {
		return switch (this) {
			case BRIDGING -> new int[] {END + 23, 0, z};
			case FIREBALLS -> {
				int[] last = PLATFORMS[PLATFORMS.length - 1];
				yield new int[] {last[0], last[1], z};
			}
			case BEDS -> new int[] {ISLES[0], 0, z};
			case BOW -> new int[] {END + 20, 1, z};
		};
	}

	/** From one of these to the next with nothing but fireballs: where, how high, and ten times how wide from the middle. They get further apart and smaller. */
	static final int[][] PLATFORMS = {{END + 20, 2, 33}, {END + 40, 3, 29}, {END + 61, 5, 25}};
	/** The islands with a bed on each. */
	static final int[] ISLES = {END + 9, END + 21, END + 33};

	/** Where the targets for the bow hang. */
	static final int[][] TARGETS = {{END + 11, 1, -18}, {END + 16, 4, -13}, {END + 21, 2, -21}, {END + 25, 6, -16}, {END + 19, 7, -24}};
	/** The one that never stays where it is: under which beam, how high, and how far it goes to both sides. */
	static final int RAIL = END + 29, HIGH = 9, SWING = 6;
}
