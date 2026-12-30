package dev.matchpoint.test;

/**
 * Painting takes most of a test's time, because the test computers have no graphics card. So where nobody looks at the
 * picture, only one in a few is painted. What's on it is still worked out for every one of them, by the game and by the
 * mod, and a screenshot is always painted.
 */
public final class Frames {
	/** One in so many is painted. */
	public static int each = 1;
	private static int count;
	private static boolean inFrame, skip;

	private Frames() {
	}

	public static void begins() {
		inFrame = true;
		skip = each > 1 && ++count % each != 0;
	}

	public static void ends() {
		inFrame = false;
	}

	public static boolean skips() {
		return inFrame && skip;
	}
}
