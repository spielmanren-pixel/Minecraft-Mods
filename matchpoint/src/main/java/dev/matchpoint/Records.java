package dev.matchpoint;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** How everyone has done in this world, over all rounds. Reset doesn't touch it. */
class Records {
	static class Entry {
		String name = "";
		int wins;
		int rounds;
		int kills;
		int deaths;
		int bestStreak;
		/** How often they took out each other player, by that player's id. */
		Map<String, Integer> took;
	}

	/** What someone did best at something in the lobby: a time in ticks, or how many in a row. */
	static class Best {
		String name = "";
		int value;
	}

	private static class Data {
		Map<String, Entry> players = new LinkedHashMap<>();
		Map<String, Map<String, Best>> bests = new LinkedHashMap<>();
	}

	private final Path file;
	private Data data = new Data();

	Records(Path file) {
		this.file = file;
		try {
			if (!Files.exists(file)) return;
			Data saved = Settings.GSON.fromJson(Files.readString(file), Data.class);
			if (saved != null && saved.players != null) data = saved;
			data.players.values().removeIf(e -> e == null || e.name == null);
			if (data.bests == null) data.bests = new LinkedHashMap<>();
			data.bests.values().removeIf(java.util.Objects::isNull);
			data.bests.values().forEach(all -> all.values().removeIf(b -> b == null || b.name == null));
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	/** Counts a round. Says what was a first or a best, such as "Your first win here!", or null. */
	String add(String id, String name, boolean won, int kills, int deaths, int streak) {
		Entry e = data.players.computeIfAbsent(id, i -> new Entry());
		boolean known = e.rounds > 0;
		int bestBefore = e.bestStreak;
		e.name = name;
		e.rounds++;
		if (won) e.wins++;
		e.kills += kills;
		e.deaths += deaths;
		e.bestStreak = Math.max(e.bestStreak, streak);
		if (won && e.wins == 1 && known) return "Your first win in this world!";
		if (known && streak >= 3 && streak > bestBefore) return "New personal best: " + streak + " kills in a row!";
		if (won && e.wins % 10 == 0) return e.wins + " wins in this world!";
		return null;
	}

	/** Remembers it when they never did better. @param low whether less is better, like a time. Says whether it was their best */
	boolean best(String what, String id, String name, int value, boolean low) {
		Map<String, Best> all = data.bests.computeIfAbsent(what, w -> new LinkedHashMap<>());
		Best best = all.get(id);
		if (best != null && (low ? best.value <= value : best.value >= value)) return false;
		best = new Best();
		best.name = name;
		best.value = value;
		all.put(id, best);
		save();
		return true;
	}

	/** What someone did best at this, or -1. */
	int best(String what, String id) {
		Best best = data.bests.getOrDefault(what, Map.of()).get(id);
		return best == null ? -1 : best.value;
	}

	/** The best at this in this world. */
	List<Best> top(String what, boolean low, int most) {
		Comparator<Best> order = Comparator.comparingInt(b -> b.value);
		return data.bests.getOrDefault(what, Map.of()).values().stream().sorted(low ? order : order.reversed()).limit(most).toList();
	}

	/** Everyone there is, for counting them into the lifetime stats. */
	Map<String, Entry> all() {
		return data.players;
	}

	/** One player took out another. Saved with the round. */
	void addTakedown(String killer, String victim) {
		Entry e = data.players.computeIfAbsent(killer, i -> new Entry());
		if (e.took == null) e.took = new LinkedHashMap<>();
		e.took.merge(victim, 1, Integer::sum);
	}

	/** How often a took out b, and b took out a, in this world. */
	int[] between(String a, String b) {
		Entry ea = data.players.get(a), eb = data.players.get(b);
		int ab = ea == null || ea.took == null ? 0 : ea.took.getOrDefault(b, 0);
		int ba = eb == null || eb.took == null ? 0 : eb.took.getOrDefault(a, 0);
		return new int[] {ab, ba};
	}

	private static String count(int n, String what) {
		return n + " " + what + (n == 1 ? "" : "s");
	}

	void save() {
		try {
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, Settings.GSON.toJson(data));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}
}
