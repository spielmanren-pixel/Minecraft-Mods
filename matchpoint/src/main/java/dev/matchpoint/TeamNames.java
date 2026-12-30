package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;

/** What teams are called, such as the Red Rascals. The color always comes first, so nobody has to guess who's meant. */
final class TeamNames {
	static final int LONGEST = 16;
	private static final List<List<String>> IDEAS = List.of(
		List.of("Rascals", "Rockets", "Radishes", "Raccoons", "Hot Heads", "Ravioli"),
		List.of("Bandits", "Biscuits", "Bananas", "Blobfish", "Bagpipes", "Barnacles"),
		List.of("Goblins", "Gherkins", "Geckos", "Grandmas", "Garden Gnomes", "Gremlins"),
		List.of("Yaks", "Submarines", "Yodelers", "Noodles", "Rubber Ducks", "Yo-yos"),
		List.of("Otters", "Aliens", "Acrobats", "Axolotls", "Alpacas", "Umbrellas"),
		List.of("Pandas", "Pirates", "Pancakes", "Piglets", "Popsicles", "Panthers"),
		List.of("Oddballs", "Octopuses", "Omelets", "Ostriches", "Outlaws", "Ogres"),
		List.of("Walruses", "Wizards", "Waffles", "Wombats", "Wigs", "Weasels"),
		List.of("Geese", "Gargoyles", "Gorillas", "Pigeons", "Ghosts", "Socks"),
		List.of("Pickles", "Penguins", "Pretzels", "Puffins", "Potatoes", "Parrots"));

	private final Map<Integer, String> now = new HashMap<>();
	/** What the players on a team came up with themselves. Stays as long as the world is open. */
	private final Map<Integer, String> own = new HashMap<>();

	/** New names for new teams. */
	void roll(int teams, RandomSource random) {
		now.clear();
		for (int team = 0; team < teams; team++) now.put(team, own.containsKey(team) ? own.get(team) : idea(team, random));
	}

	void clear() {
		now.clear();
	}

	private static String idea(int team, RandomSource random) {
		List<String> ideas = IDEAS.get(team % IDEAS.size());
		return ideas.get(random.nextInt(ideas.size()));
	}

	/** Another one from the list, never the same again. */
	String another(int team, RandomSource random) {
		List<String> ideas = new ArrayList<>(IDEAS.get(team % IDEAS.size()));
		ideas.remove(now.get(team));
		return ideas.get(random.nextInt(ideas.size()));
	}

	void choose(int team, String name) {
		now.put(team, name);
		own.put(team, name);
	}

	boolean named(int team) {
		return now.containsKey(team);
	}

	/** Such as "Red Rascals", or "Red team" without a name. */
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
