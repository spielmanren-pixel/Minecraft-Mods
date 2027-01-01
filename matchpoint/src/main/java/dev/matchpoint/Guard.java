package dev.matchpoint;

import java.util.function.Supplier;

/**
 * A mistake in the mod must never close anyone's world. Whatever goes wrong in here is written to the log and ends the
 * game that's being played, and then the world and everyone's things come back like they do after any other game.
 */
public final class Guard {
	/** The play tests want to hear about every mistake at once, so for them nothing is caught. */
	public static boolean strict;
	/** Every mistake goes to the log, not only the first few. */
	public static boolean loud;
	/** This many in a row, and it can't be helped from in here. What has to come back is on the disk by then. */
	private static final int MOST = 60;
	private static int row;
	private static boolean trouble;

	private Guard() {
	}

	/** Does it, whatever happens. */
	public static void run(String what, Runnable part) {
		try {
			part.run();
		} catch (RuntimeException | StackOverflowError e) {
			if (failed(what, e)) throw e;
		}
	}

	/** The answer, or this one when there is none. */
	static <T> T ask(String what, T otherwise, Supplier<T> part) {
		try {
			return part.get();
		} catch (RuntimeException | StackOverflowError e) {
			if (failed(what, e)) throw e;
			return otherwise;
		}
	}

	/** One step of the game, twenty times a second. After a mistake it cleans up first. */
	static void tick(Game game) {
		try {
			if (trouble) {
				trouble = false;
				game.recover();
			}
			game.tick();
			row = 0;
		} catch (RuntimeException | StackOverflowError e) {
			if (failed("a step of the game", e)) throw e;
		}
	}

	/** Remembers it, and says whether it's too much. */
	private static boolean failed(String what, Throwable e) {
		if (strict) return true;
		if (loud || row < 3 || row % 200 == 0) Matchpoint.LOGGER.error("Something went wrong in Matchpoint: {}", what, e);
		trouble = true;
		return ++row > MOST && Matchpoint.JOURNAL.isActive();
	}

	static void forget() {
		row = 0;
		trouble = false;
	}
}
