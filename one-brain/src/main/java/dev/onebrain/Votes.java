package dev.onebrain;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A mutiny needs everyone but one. With two players, that means both. */
public final class Votes {
	private final Set<UUID> in = new HashSet<>();

	public static int needed(int players) {
		return Math.max(2, players - 1);
	}

	/** False if they had already voted. */
	public boolean add(UUID who) {
		return in.add(who);
	}

	public int count() {
		return in.size();
	}

	public boolean passed(int players) {
		return in.size() >= needed(players);
	}

	public void clear() {
		in.clear();
	}
}
