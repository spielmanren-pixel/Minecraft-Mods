package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToDoubleFunction;

/** The score over several rounds. */
class Match {
	/** Rounds added to break a tie before everyone on top shares the win. */
	private static final int MAX_EXTRA = 3;

	static final class Stats {
		final String name;
		int wins;
		int kills;
		int points;
		int secondsAlive;
		float damage;

		Stats(String name) {
			this.name = name;
		}
	}

	private final Settings rules;
	/** Keyed by player id, and also by team number when teams stay together. */
	private final Map<Object, Stats> stats = new HashMap<>();
	/** Who was on which team, so teams can stay the same all match. */
	final Map<UUID, Integer> teams = new HashMap<>();
	int round;
	private int extra;
	/** Who fights whom, when it's a tournament. */
	Bracket bracket;

	Match(Settings rules) {
		this.rules = rules;
	}

	boolean single() {
		return rules.matchMode == Settings.MatchMode.SINGLE;
	}

	boolean byTeam() {
		return rules.teamCount() > 0 && !rules.newTeams;
	}

	/** Whether these settings can carry on with this score. */
	boolean continuesWith(Settings s) {
		return s.matchMode == rules.matchMode && s.matchTarget == rules.matchTarget && s.winBy == rules.winBy && s.teams == rules.teams && s.newTeams == rules.newTeams && s.duelSize == rules.duelSize && s.duelWins == rules.duelWins;
	}

	Stats stats(Object key, String name) {
		return stats.computeIfAbsent(key, k -> new Stats(name));
	}

	int score(Object key) {
		Stats s = stats.get(key);
		if (s == null) return 0;
		return switch (rules.winBy) {
			case WINS -> s.wins;
			case KILLS -> s.kills;
			case POINTS -> s.points;
			case SURVIVAL -> s.secondsAlive;
			case DAMAGE -> Math.round(s.damage / 2);
		};
	}

	/** What the score is counted in. */
	String unit() {
		return switch (rules.winBy) {
			case WINS -> "wins";
			case KILLS -> "kills";
			case POINTS -> "points";
			case SURVIVAL -> "seconds";
			case DAMAGE -> "hearts";
		};
	}

	String scoreText(int score) {
		return switch (rules.winBy) {
			case WINS -> score + (score == 1 ? " win" : " wins");
			case KILLS -> score + (score == 1 ? " kill" : " kills");
			case POINTS -> score + (score == 1 ? " point" : " points");
			case SURVIVAL -> Settings.duration(score) + " alive";
			case DAMAGE -> score + (score == 1 ? " heart" : " hearts") + " of damage";
		};
	}

	/** Everyone competing, best first. */
	List<Map.Entry<Object, Stats>> standings() {
		return stats.entrySet().stream().filter(e -> e.getKey() instanceof Integer == byTeam())
			.sorted(Comparator.comparingInt((Map.Entry<Object, Stats> e) -> -score(e.getKey())).thenComparing(e -> e.getValue().name)).toList();
	}

	/** Time alive counts in steps of 10 seconds. */
	private int target() {
		return rules.winBy == Settings.WinBy.SURVIVAL ? rules.matchTarget * 10 : rules.matchTarget;
	}

	String label() {
		if (bracket != null) return bracket.label();
		if (rules.matchMode == Settings.MatchMode.FIRST_TO) return "First to " + scoreText(target());
		return round > rules.matchTarget ? "Tiebreaker" : "Round " + round + " of " + rules.matchTarget;
	}

	/** Who has won the match now that a round is over, or an empty list to play on. */
	List<String> champions() {
		if (bracket != null) return bracket.champion() == null ? List.of() : List.copyOf(bracket.champion().names);
		List<Map.Entry<Object, Stats>> standings = standings();
		if (standings.isEmpty()) return List.of();
		int best = score(standings.getFirst().getKey());
		boolean over = rules.matchMode == Settings.MatchMode.ROUNDS ? round >= rules.matchTarget : best >= target();
		if (!over) return List.of();
		List<String> top = standings.stream().filter(e -> score(e.getKey()) == best).map(e -> e.getValue().name).toList();
		if (top.size() > 1 && extra < MAX_EXTRA) {
			extra++;
			return List.of();
		}
		return top;
	}

	boolean tied() {
		return extra > 0;
	}

	/** Small honours for the end of a match, for things that didn't decide it. */
	List<String> awards() {
		List<String> awards = new ArrayList<>();
		if (rules.winBy != Settings.WinBy.KILLS) award(awards, "Most kills", s -> s.kills, "%.0f");
		if (rules.winBy != Settings.WinBy.DAMAGE) award(awards, "Most damage", s -> Math.round(s.damage / 2), "%.0f hearts");
		if (rules.winBy != Settings.WinBy.WINS) award(awards, "Most rounds won", s -> s.wins, "%.0f");
		return awards;
	}

	private void award(List<String> awards, String title, ToDoubleFunction<Stats> value, String format) {
		List<Stats> players = stats.entrySet().stream().filter(e -> e.getKey() instanceof UUID).map(Map.Entry::getValue).toList();
		double best = players.stream().mapToDouble(value).max().orElse(0);
		if (best <= 0) return;
		List<String> names = players.stream().filter(s -> value.applyAsDouble(s) == best).map(s -> s.name).sorted().toList();
		if (names.size() <= 2) awards.add(title + ": " + String.join(" and ", names) + " (" + String.format(format, best) + ")");
	}
}
