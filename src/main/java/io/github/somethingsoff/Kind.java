package io.github.somethingsoff;

/** What sort of prank it is. The picker rotates through these so nothing gets samey. */
public enum Kind {
	SOUND, STEPS, REACTION, PATTERN, MUSIC, BLOCK, GADGET, PARTICLE, ITEM, BODY, SCREEN, MOB, GHOST, LOOKS,
	SIGN, TEXT, SKY, MENU, BLAME, SLOWBURN, CHAOS, GERALD,
	/** The impossible ones: changes nobody sees happen, places that don't add up, time, cause and effect, and copies. */
	MEMORY, SPACE, TIME, PARADOX, DOUBLE,
	WALKER, HABIT, PLACE, MOMENT, GAME, DUO, STORY,
	/** Pop-ups and chat lines. None before level 4, a few there, and lots at 5. */
	ACHIEVEMENT;

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
