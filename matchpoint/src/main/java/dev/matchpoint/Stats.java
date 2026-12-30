package dev.matchpoint;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * How everyone has done in every game ever played here, whatever the world. It's kept next to the game's settings, not
 * in a world, and saved after every round, with a second copy in case something goes wrong while saving.
 */
public final class Stats {
	/** Everything about one player. */
	public static final class Line {
		public String id = "", name = "";
		/** When they were first and last here, in milliseconds. */
		public long first, seen;
		/** What the worldwide leaderboard wants to know as well. It isn't shown anywhere. */
		public int xp;
		public int rounds, wins, matches, nights, kills, deaths, assists, finals, beds, scored, firsts, doubles, triples, close;
		/** Most kills in a row, furthest kill in blocks, wins in a row now and the most ever, wins without going down. */
		public int streak, shot, row, bestRow, perfect;
		/** The most hits in a row ever. */
		public int combo;
		public long seconds;
		public double damage, taken;
		/** The last ten rounds, newest last: W for a win, L for anything else. */
		public String form = "";
		public Map<String, Goal> goals = new LinkedHashMap<>();
		public Map<String, Goal> maps = new LinkedHashMap<>();
		public Bed bed = new Bed();
		/** What they took people out with. */
		public Map<String, Integer> weapons = new HashMap<>();
		/** How often they took out each other player. */
		public Map<String, Integer> took = new HashMap<>();

		public double rate() {
			return rounds == 0 ? 0 : wins / (double) rounds;
		}

		public double ratio() {
			return kills / (double) Math.max(1, deaths);
		}

		private Goal goal(Map<String, Goal> in, String key) {
			return in.computeIfAbsent(key, k -> new Goal());
		}

		/** Older or damaged files may miss some of it. */
		private Line whole(String id) {
			this.id = id;
			if (name == null) name = "?";
			if (form == null) form = "";
			if (goals == null) goals = new LinkedHashMap<>();
			if (maps == null) maps = new LinkedHashMap<>();
			if (bed == null) bed = new Bed();
			if (weapons == null) weapons = new HashMap<>();
			if (took == null) took = new HashMap<>();
			return this;
		}
	}

	public static final class Goal {
		public int rounds, wins, kills;
	}

	/** Everything that only counts in Bed Wars. Kills and deaths here are the ones someone came back from. */
	public static final class Bed {
		public int rounds, wins, row, bestRow, broken, lost, finals, finalDeaths, kills, deaths;

		public int losses() {
			return rounds - wins;
		}

		public double ratio() {
			return finals / (double) Math.max(1, finalDeaths);
		}
	}

	/** One thing two players have, side by side. */
	public record Versus(String label, double a, double b, String left, String right) {
		private static Versus of(String label, Line a, Line b, ToDoubleFunction<Line> by, java.util.function.Function<Line, String> text) {
			return new Versus(label, by.applyAsDouble(a), by.applyAsDouble(b), text.apply(a), text.apply(b));
		}
	}

	/** How two players compare. */
	public static List<Versus> versus(Line a, Line b) {
		java.util.function.Function<Double, String> plain = n -> String.format(java.util.Locale.ROOT, "%,d", Math.round(n));
		int took = a.took.getOrDefault(b.id, 0), lost = b.took.getOrDefault(a.id, 0);
		return List.of(new Versus("Killed each other", took, lost, "" + took, "" + lost), Versus.of("Wins", a, b, l -> l.wins, l -> plain.apply((double) l.wins)),
			Versus.of("Win rate", a, b, Line::rate, l -> Math.round(l.rate() * 100) + "%"), Versus.of("Kills", a, b, l -> l.kills, l -> plain.apply((double) l.kills)), Versus.of("Kills per death", a, b, Line::ratio, l -> oneDecimal(l.ratio())),
			Versus.of("Best streak", a, b, l -> l.streak, l -> "" + l.streak), Versus.of("Hits in a row", a, b, l -> l.combo, l -> "" + l.combo));
	}

	private static final class Data {
		Map<String, Line> players = new LinkedHashMap<>();
		/** Worlds whose older records are already in here. */
		Set<String> brought = new HashSet<>();
	}

	/** Something to rank everyone by. */
	public enum Sort {
		WINS("Wins", "wins", l -> l.wins), RATE("Win rate", "rate", l -> l.rounds < 5 ? -1 : l.rate()), KILLS("Kills", "kills", l -> l.kills),
		RATIO("Kills per death", "ratio", l -> l.rounds < 5 ? -1 : l.ratio()), STREAK("Best streak", "streak", l -> l.streak), BEDS("Beds broken", "beds", l -> l.beds), NIGHTS("Game nights", "nights", l -> l.nights),
		SHOT("Furthest kill", "shot", l -> l.shot), TIME("Time played", "seconds", l -> l.seconds);

		public final String label, key;
		public final ToDoubleFunction<Line> by;

		Sort(String label, String key, ToDoubleFunction<Line> by) {
			this.label = label;
			this.key = key;
			this.by = by;
		}

		/** What it says next to someone's name. */
		public String text(Line l) {
			return switch (this) {
				case RATE -> l.rounds < 5 ? "Too few rounds" : Math.round(l.rate() * 100) + "%";
				case RATIO -> l.rounds < 5 ? "Too few rounds" : oneDecimal(l.ratio());
				case SHOT -> l.shot + " blocks";
				case TIME -> time(l.seconds);
				default -> String.format(java.util.Locale.ROOT, "%,d", (long) by.applyAsDouble(l));
			};
		}
	}

	/** What a round was worth. */
	private static int worth(Contestant c, boolean won, int seconds) {
		return 10 + Math.min(40, seconds / 15) + (won ? 40 : 0) + c.kills * 8 + c.assists * 3 + c.finals * 10 + c.beds * 25 + c.goals * 15 + c.firsts * 5;
	}

	static String oneDecimal(double n) {
		return String.format(java.util.Locale.ROOT, "%.1f", n);
	}

	public static String time(long seconds) {
		long hours = seconds / 3600, minutes = seconds % 3600 / 60;
		return hours > 0 ? hours + " h " + minutes + " min" : minutes + " min";
	}

	// Kept

	private final Path file;
	private Data data = new Data();

	private Stats(Path file) {
		this.file = file;
	}

	static Stats load(Path folder) {
		Stats stats = new Stats(folder.resolve("matchpoint-stats.json"));
		// The copy is from the round before, so at most one round is ever lost.
		for (Path from : List.of(stats.file, stats.copy())) {
			try {
				if (!Files.exists(from)) continue;
				Data saved = Settings.GSON.fromJson(Files.readString(from), Data.class);
				if (saved == null || saved.players == null) continue;
				saved.players.values().removeIf(java.util.Objects::isNull);
				saved.players.forEach((id, line) -> line.whole(id));
				if (saved.brought == null) saved.brought = new HashSet<>();
				stats.data = saved;
				break;
			} catch (IOException | JsonParseException e) {
				Matchpoint.LOGGER.warn("Could not read {}", from, e);
			}
		}
		return stats;
	}

	private Path copy() {
		return file.resolveSibling(file.getFileName() + ".bak");
	}

	void save() {
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, Settings.GSON.toJson(data));
			if (Files.exists(file)) Files.copy(file, copy(), StandardCopyOption.REPLACE_EXISTING);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Everything a world remembered from before there were lifetime stats. Once for every world. */
	void bring(String world, Records records) {
		if (!data.brought.add(world)) return;
		records.all().forEach((id, e) -> {
			if (e.rounds == 0) return;
			Line l = line(id, e.name);
			l.rounds += e.rounds;
			l.wins += e.wins;
			l.kills += e.kills;
			l.deaths += e.deaths;
			l.nights += e.nights;
			l.streak = Math.max(l.streak, e.bestStreak);
			l.xp += e.rounds * 15 + e.wins * 40 + e.kills * 8;
			if (e.took != null) e.took.forEach((other, n) -> l.took.merge(other, n, Integer::sum));
		});
		save();
	}

	private Line line(String id, String name) {
		Line l = data.players.computeIfAbsent(id, k -> {
			Line made = new Line();
			made.first = System.currentTimeMillis();
			return made.whole(k);
		});
		l.name = name;
		l.seen = System.currentTimeMillis();
		return l;
	}

	Line of(String id) {
		return data.players.get(id);
	}

	Line named(String name) {
		return data.players.values().stream().filter(l -> l.name.equalsIgnoreCase(name)).max(Comparator.comparingLong(l -> l.seen)).orElse(null);
	}

	/** Best first. Whoever never finished a round isn't in it. */
	List<Line> board(Sort sort) {
		return sorted(data.players.values(), sort);
	}

	public static List<Line> sorted(Collection<Line> lines, Sort sort) {
		return lines.stream().filter(l -> l.rounds > 0).sorted(Comparator.comparingDouble((Line l) -> -sort.by.applyAsDouble(l)).thenComparingInt(l -> -l.wins).thenComparingInt(l -> -l.kills).thenComparing(l -> l.name)).toList();
	}

	int place(String id, Sort sort) {
		List<Line> all = board(sort);
		for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(id)) return i + 1;
		return 0;
	}

	// Counting

	/** A round is over: adds everything that happened to everyone's lifetime, and saves it. */
	void round(Game game, Collection<Contestant> all, Predicate<Contestant> won) {
		// Bots have no numbers of their own, and beating them counts half. It also stays here: the world only ranks real games.
		boolean bots = all.stream().anyMatch(c -> Bots.is(c.id));
		if (all.isEmpty()) return;
		String goal = game.settings.goal.name(), map = game.settings.map == ArenaMap.MY_WORLD || game.settings.map == ArenaMap.OWN || game.settings.goal.arena != null ? null : game.settings.map.name();
		int seconds = game.clock / 20;
		List<Online.Played> played = new ArrayList<>();
		for (Contestant c : all) {
			if (Bots.is(c.id)) continue;
			Line l = line(c.id.toString(), c.name);
			boolean yes = won.test(c);
			int lasted = c.outAt >= 0 ? c.outAt / 20 : seconds, worth = worth(c, yes, seconds) / (bots ? 2 : 1);
			l.xp += worth;
			l.combo = Math.max(l.combo, c.bestCombo);
			l.rounds++;
			l.seconds += seconds;
			l.kills += c.kills;
			l.deaths += c.deaths;
			l.assists += c.assists;
			l.finals += c.finals;
			l.beds += c.beds;
			l.scored += c.goals;
			l.firsts += c.firsts;
			l.doubles += c.doubles;
			l.triples += c.triples;
			l.close += c.close;
			l.damage += c.dealt / 2;
			l.taken += c.taken / 2;
			l.streak = Math.max(l.streak, c.bestStreak);
			l.shot = Math.max(l.shot, c.longest);
			c.weapons.forEach((what, n) -> l.weapons.merge(what, n, Integer::sum));
			if (yes) {
				l.wins++;
				l.row++;
				l.bestRow = Math.max(l.bestRow, l.row);
				if (c.deaths == 0 && all.size() > 1) l.perfect++;
			} else l.row = 0;
			if (game.settings.goal == Settings.Goal.BEDWARS) {
				boolean out = c.lives <= 0;
				l.bed.rounds++;
				l.bed.broken += c.beds;
				l.bed.finals += c.finals;
				l.bed.kills += Math.max(0, c.kills - c.finals);
				l.bed.deaths += Math.max(0, c.deaths - (out ? 1 : 0));
				if (out) l.bed.finalDeaths++;
				if (c.bedless) l.bed.lost++;
				if (yes) l.bed.wins++;
				l.bed.row = yes ? l.bed.row + 1 : 0;
				l.bed.bestRow = Math.max(l.bed.bestRow, l.bed.row);
			}
			l.form = (l.form + (yes ? "W" : "L")).substring(Math.max(0, l.form.length() - 9));
			for (Goal g : map == null ? List.of(l.goal(l.goals, goal)) : List.of(l.goal(l.goals, goal), l.goal(l.maps, map))) {
				g.rounds++;
				g.kills += c.kills;
				if (yes) g.wins++;
			}
			played.add(new Online.Played(l.id, l.name, yes, worth, c, seconds));
		}
		save();
		if (!bots) game.online.round(goal, played);
	}

	/** Someone took out someone else. Saved with the round. */
	void took(String killer, String name, String victim) {
		line(killer, name).took.merge(victim, 1, Integer::sum);
	}

	/** How likely someone is to win, from 0 to about 1.25. Someone new counts as average. */
	double skill(String id) {
		Line l = data.players.get(id);
		if (l == null || l.rounds == 0) return 0.6;
		return (l.wins + 1.0) / (l.rounds + 2.0) + Math.min(1, l.kills / (double) l.rounds) * 0.25;
	}

	void match(Game game, Collection<Contestant> all, List<String> champions) {
		boolean any = false;
		for (Contestant c : all) {
			if (!champions.contains(c.name) || Bots.is(c.id)) continue;
			Line l = line(c.id.toString(), c.name);
			l.matches++;
			l.xp += 60;
			if (all.stream().noneMatch(o -> Bots.is(o.id))) game.online.extra(l.id, l.name, 60, false);
			any = true;
		}
		if (any) save();
	}

	void night(Game game, String id, String name) {
		if (Bots.is(java.util.UUID.fromString(id))) return;
		Line l = line(id, name);
		l.nights++;
		l.xp += 150;
		save();
		if (game.bots.all().isEmpty()) game.online.extra(id, name, 150, true);
	}
}
