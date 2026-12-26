package dev.onebrain;

import java.util.Collection;

/** One piece of the controls. Every piece belongs to exactly one player at a time. */
public enum Part {
	WALK("walk"), SPRINT("sprint, swim"), JUMP("jump"), SNEAK("sneak"), LOOK("look"), ATTACK("attack, mine"),
	HOTBAR("hotbar"), USE("place, use, eat"), INVENTORY("inventory, crafting");

	public final String label;

	Part(String label) {
		this.label = label;
	}

	public int bit() {
		return 1 << ordinal();
	}

	public boolean in(int mask) {
		return (mask & bit()) != 0;
	}

	public static int mask(Collection<Part> parts) {
		int mask = 0;
		for (Part part : parts) {
			mask |= part.bit();
		}
		return mask;
	}
}
