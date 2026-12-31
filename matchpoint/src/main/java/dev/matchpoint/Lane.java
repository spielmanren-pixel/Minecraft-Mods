package dev.matchpoint;

/** The docks in the lobby where people practice, one next to the other over the void. Only where everything is. */
enum Lane {
	BOW("Bow", -14), FIREBALLS("Fireball jumps", -7), BRIDGING("Bridging", 0), CLUTCHES("Clutches", 7), BEDS("Bed breaking", 14);

	/** Where the planks begin and end. */
	static final int FROM = 27, END = 38;

	final String label;
	final int z;

	Lane(String label, int z) {
		this.label = label;
		this.z = z;
	}

	/** The plate that starts it, and the first open air of whatever has to be reached. */
	int[] start() {
		return new int[] {END - 1, 0, z};
	}

	int[] goal() {
		return switch (this) {
			case BRIDGING -> new int[] {END + 23, 0, z};
			case FIREBALLS -> new int[] {END + 20, 2, z};
			case CLUTCHES -> new int[] {END + 6, 0, z};
			case BEDS -> new int[] {END + 9, 0, z};
			case BOW -> new int[] {END + 20, 1, z};
		};
	}

	/** Where the targets for the bow hang. */
	static final int[][] TARGETS = {{END + 11, 1, -15}, {END + 16, 4, -11}, {END + 21, 2, -17}, {END + 25, 6, -13}, {END + 19, 7, -21}};
}
