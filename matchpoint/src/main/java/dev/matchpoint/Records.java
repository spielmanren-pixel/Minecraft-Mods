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
		/** Game nights they won. */
		int nights;
		/** How often they took out each other player, by that player's id. */
		Map<String, Integer> took;
	}

	private static class Data {
		Map<String, Entry> players = new LinkedHashMap<>();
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

	/** How likely someone is to win, from 0 to about 1.25. Someone new counts as average. */
	double skill(String id) {
		Entry e = data.players.get(id);
		if (e == null || e.rounds == 0) return 0.6;
		return (e.wins + 1.0) / (e.rounds + 2.0) + Math.min(1, e.kills / (double) e.rounds) * 0.25;
	}

	/** This player's own line, or null if they never finished a round here. */
	String lineOf(String id) {
		Entry e = data.players.get(id);
		if (e == null || e.rounds == 0) return null;
		return "You: " + count(e.wins, "win") + " in " + count(e.rounds, "round") + ", " + count(e.kills, "kill") + ", " + count(e.deaths, "death") + ", best streak " + e.bestStreak;
	}

	/** Someone's line by the name they had in their last round here, or null. */
	String lineByName(String name) {
		Entry e = data.players.values().stream().filter(x -> x.name.equalsIgnoreCase(name) && x.rounds > 0).findFirst().orElse(null);
		if (e == null) return null;
		int place = 1;
		for (Entry o : data.players.values()) if (o != e && (o.wins > e.wins || o.wins == e.wins && o.kills > e.kills)) place++;
		return e.name + ": " + count(e.wins, "win") + " in " + count(e.rounds, "round") + ", " + count(e.kills, "kill") + ", " + count(e.deaths, "death") + ", best streak " + e.bestStreak
			+ "  (" + place + " of " + data.players.size() + " here)";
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

	/** Best first, in words. */
	List<String> lines() {
		return data.players.values().stream()
			.sorted(Comparator.comparingInt((Entry e) -> -e.wins).thenComparingInt(e -> -e.kills).thenComparing(e -> e.name)).limit(8)
			.map(e -> e.name + ": " + count(e.wins, "win") + " in " + count(e.rounds, "round") + ", " + count(e.kills, "kill") + ", " + count(e.deaths, "death") + ", best streak " + e.bestStreak + (e.nights > 0 ? ", " + count(e.nights, "crown") : "")).toList();
	}

	private static String count(int n, String what) {
		return n + " " + what + (n == 1 ? "" : "s");
	}

	void wonNight(String id, String name) {
		Entry e = data.players.computeIfAbsent(id, i -> new Entry());
		e.name = name;
		e.nights++;
		save();
	}

	void clear() {
		data = new Data();
		save();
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
