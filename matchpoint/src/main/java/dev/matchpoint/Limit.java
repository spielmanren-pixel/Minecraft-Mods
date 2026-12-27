package dev.matchpoint;

/** Something the owner can stop one player from doing. It lasts until the owner allows it again, also after a restart. */
public enum Limit {
	BUILD("Building", "breaking or placing blocks"),
	OPEN("Opening chests", "opening chests, barrels, furnaces and other containers"),
	ITEMS("Using items", "eating, drinking, throwing and shooting"),
	FIGHT("Fighting", "hurting players and mobs"),
	CHAT("Chatting", "talking in chat");

	public final String label;
	/** For "The owner stopped you from ...". */
	public final String what;

	Limit(String label, String what) {
		this.label = label;
		this.what = what;
	}

	/** The limit with this name, or null. The name comes from someone's computer, so it can be anything. */
	public static Limit named(String name) {
		for (Limit limit : values()) if (limit.name().equals(name)) return limit;
		return null;
	}
}
