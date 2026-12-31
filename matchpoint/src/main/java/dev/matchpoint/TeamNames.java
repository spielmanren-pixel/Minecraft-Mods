package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;

/** What teams call themselves. The color always comes first, so nobody has to guess who's meant. */
final class TeamNames {
	static final int LONGEST = 16;
	private final Map<Integer, String> now = new HashMap<>();
	/** What the players on a team came up with themselves. Stays as long as the world is open. */
	private final Map<Integer, String> own = new HashMap<>();

	/** Back to what the players named them themselves. */
	void roll(int teams) {
		now.clear();
		for (int team = 0; team < teams; team++) if (own.containsKey(team)) now.put(team, own.get(team));
	}

	void clear() {
		now.clear();
	}

	void choose(int team, String name) {
		now.put(team, name);
		own.put(team, name);
	}

	boolean named(int team) {
		return now.containsKey(team);
	}

	/** Its color and its name, or "Red team" without one. */
	String of(int team) {
		return Game.TEAM_NAMES.get(team) + " " + now.getOrDefault(team, "team");
	}

	/** A name the way it's shown, or null when nothing of it is left. */
	static String clean(String typed, int team) {
		String name = typed.replaceAll("[^\\p{L}\\p{N} '&!.-]", "").replaceAll("\\s+", " ").strip();
		// The color is there already.
		String color = Game.TEAM_NAMES.get(team);
		if (name.toLowerCase(java.util.Locale.ROOT).startsWith(color.toLowerCase(java.util.Locale.ROOT) + " ")) name = name.substring(color.length() + 1).strip();
		if (name.length() > LONGEST) name = name.substring(0, LONGEST).strip();
		return name.isEmpty() ? null : name;
	}
}
