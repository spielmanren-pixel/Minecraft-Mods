package dev.matchpoint;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/** How everyone has done in this world, over all rounds, and the best they ever did in the lobby. Reset doesn't touch it. */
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
		/** Before 6.2 every world had its own. They aren't touched any more. */
		Map<String, Map<String, Best>> bests;
	}

	private static class Lobby {
		Map<String, Map<String, Best>> bests = new LinkedHashMap<>();
	}

	/** Where more is better. Everything else is a time. */
	private static final Set<String> MORE = Set.of("dropper", "ring", "pit", "goals");

	private final Path file, lobbyFile;
	private Data data = new Data();
	private Lobby lobby = new Lobby();

	/** @param lobbyFile the same one for all worlds @param bring whether what this world has of its own still has to go in there */
	Records(Path file, Path lobbyFile, boolean bring) {
		this.file = file;
		this.lobbyFile = lobbyFile;
		Data saved = Vault.read(file, Data.class);
		if (saved != null && saved.players != null) data = saved;
		data.players.values().removeIf(e -> e == null || e.name == null);
		Lobby there = Vault.read(lobbyFile, Lobby.class);
		if (there != null && there.bests != null) lobby = there;
		clean(lobby.bests);
		if (!bring || data.bests == null) return;
		clean(data.bests);
		data.bests.forEach((what, all) -> all.forEach((id, b) -> put(what, id, b.name, b.value)));
		saveLobby();
	}

	private static void clean(Map<String, Map<String, Best>> bests) {
		bests.values().removeIf(java.util.Objects::isNull);
		bests.values().forEach(all -> all.values().removeIf(b -> b == null || b.name == null));
	}

	static boolean low(String what) {
		return !MORE.contains(what);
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

	private boolean put(String what, String id, String name, int value) {
		Map<String, Best> all = lobby.bests.computeIfAbsent(what, w -> new LinkedHashMap<>());
		Best best = all.get(id);
		if (best != null && (low(what) ? best.value <= value : best.value >= value)) return false;
		best = new Best();
		best.name = name;
		best.value = value;
		all.put(id, best);
		return true;
	}

	/** Remembers it when they never did better. Says whether it was their best. */
	boolean best(String what, String id, String name, int value) {
		if (!put(what, id, name, value)) return false;
		saveLobby();
		if (told != null) told.accept(what, id);
		return true;
	}

	/** Who wants to know about every new best: what it's in, and whose it is. */
	BiConsumer<String, String> told;

	/** All of them, by what they're in and then by player. */
	Map<String, Map<String, Best>> bests() {
		return lobby.bests;
	}

	private void saveLobby() {
		Vault.keep(lobbyFile, lobby);
	}

	/** What someone did best at this, or -1. */
	int best(String what, String id) {
		Best best = lobby.bests.getOrDefault(what, Map.of()).get(id);
		return best == null ? -1 : best.value;
	}

	/** The best at this on this computer. */
	List<Best> top(String what, int most) {
		Comparator<Best> order = Comparator.comparingInt(b -> b.value);
		return lobby.bests.getOrDefault(what, Map.of()).values().stream().sorted(low(what) ? order : order.reversed()).limit(most).toList();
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
		Vault.keep(file, data);
	}
}
