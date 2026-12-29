package dev.matchpoint;

/** Stands in for the real settings, which need the game, so {@link Pictures} can draw the Bed Wars islands without it. */
class Settings {
	interface Named {
		String label();

		String help();
	}
}
