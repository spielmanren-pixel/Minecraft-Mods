package io.github.somethingsoff;

/** What sort of prank it is. The picker rotates through these so nothing gets samey. */
public enum Kind {
	SOUND, STEPS, REACTION, PATTERN, MUSIC, BLOCK, GADGET, PARTICLE, ITEM, BODY, SCREEN, MOB, GHOST, LOOKS,
	SIGN, TEXT, SKY, MENU, BLAME, SLOWBURN, CHAOS, GERALD,
	WALKER, HABIT, PLACE, MOMENT, GAME, DUO, STORY;

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
