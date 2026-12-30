package dev.matchpoint;

/**
 * Something a player can do right now, such as saying they're ready. The panel shows these as buttons, and the menu for
 * whoever doesn't have the mod as pictures, so both always offer the same.
 */
public final class Deed {
	/** What a click asks for, the way {@link Menus#me} knows it. */
	public String what;
	/** The name of an item, or "head:" and a player's id. */
	public String icon;
	public String name;
	/** What it's set to now, or empty. */
	public String now = "";
	public String tip = "";
	/** It's the one they chose. */
	public boolean on;
	/** One of a few to choose from, which stand together: "map", "loadout" or "bet". */
	public String of = "";

	public Deed() {
	}

	Deed(String what, String icon, String name) {
		this.what = what;
		this.icon = icon;
		this.name = name;
	}

	Deed now(String now) {
		this.now = now;
		return this;
	}

	Deed tip(String tip) {
		this.tip = tip == null ? "" : tip;
		return this;
	}

	Deed on(boolean on) {
		this.on = on;
		return this;
	}

	Deed of(String of) {
		this.of = of;
		return this;
	}
}
