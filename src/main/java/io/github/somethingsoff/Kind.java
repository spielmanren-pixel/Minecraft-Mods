package io.github.somethingsoff;

/** What sort of prank it is. The picker rotates through these so nothing gets samey. */
public enum Kind {
	/** Real things that turn up and stay: small ones, then whole builds. */
	THING, BUILD,
	/** Real animals and visitors. */
	ANIMAL, VISITOR, GERALD,
	/** Their own chests, doors and pockets. Nothing is ever taken. */
	HOME, ITEM,
	/** Waits for them to do something. */
	REACTION, GAME,
	SOUND, BODY, SKY, SCREEN,
	/** Only when there's someone to share it with. */
	FRIEND,
	/** Goes on for a while, in several parts. */
	STORY,
	/** The big level 5 shows. */
	CHAOS,
	/** Pop-ups. None before level 4, a few there, and lots at 5. */
	ACHIEVEMENT;

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
