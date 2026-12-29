package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * How a round, a whole match or a whole evening went. The game makes one when a round ends, and everything the summary
 * shows comes from it. It holds only plain numbers and names, so it can be sent to the panel and kept in a file.
 */
public final class Recap {
	/** What a summary is made of. Which of these it shows, and in which order, is up to the settings. */
	public enum Part implements Settings.Named {
		BRACKET("Tournament tree", "Who fights whom and who's still in it. Only in a tournament.", "oak_sapling", true, true, true),
		PODIUM("Podium", "The best three, large, on top.", "golden_helmet", true, true, true),
		TABLE("Everyone's scores", "One line for each player, with the numbers you choose.", "paper", true, true, true),
		STORY("How it went", "After a round: who went down when, on a line. After a match: everyone's score, round by round.", "clock", true, true, true),
		ROUNDS("Round by round", "Every round of the match: what was played, where, and who won.", "filled_map", true, false, true),
		YOU("Your own round", "Only about whoever looks: their place, their numbers next to what they usually do, and their level.", "player_head", false, true, true),
		AWARDS("Awards", "Most kills, furthest shot, best helper and many more.", "nether_star", false, true, true),
		MOMENT("Best moment", "The play of the round, in words.", "spyglass", false, true, true),
		DUELS("Who got whom", "Which two went after each other most, and how that ended.", "iron_sword", false, true, true),
		TEAMS("Teams", "What each team did together.", "white_banner", false, true, true),
		NEWS("New records and badges", "Personal bests, badges and new levels.", "experience_bottle", false, true, true);

		public final String label, help, icon;
		/** Needs room, so it goes in the wide column. */
		public final boolean wide;
		public final boolean inRound, inMatch;

		Part(String label, String help, String icon, boolean wide, boolean inRound, boolean inMatch) {
			this.label = label;
			this.help = help;
			this.icon = icon;
			this.wide = wide;
			this.inRound = inRound;
			this.inMatch = inMatch;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}

		public boolean fits(boolean whole) {
			return whole ? inMatch : inRound;
		}
	}

	/** A number in everyone's line. */
	public enum Column implements Settings.Named {
		SCORE("Score", "Score", "How far they got at what the round was about.", "compass"),
		KILLS("Kills", "Kills", "How many players they took out.", "iron_sword"),
		DEATHS("Deaths", "Deaths", "How often they went down.", "skeleton_skull"),
		ASSISTS("Assists", "Helps", "Kills they helped with.", "shield"),
		RATIO("Kills per death", "K/D", "Kills for each time they went down.", "comparator"),
		DAMAGE("Damage done", "Dealt", "Hearts they took from others.", "red_dye"),
		TAKEN("Damage taken", "Taken", "Hearts others took from them.", "gray_dye"),
		HITS("Hits", "Hits", "How often they hit someone.", "arrow"),
		STREAK("Best streak", "Streak", "Most kills without going down.", "blaze_powder"),
		ALIVE("Time alive", "Alive", "How long they were in the fight.", "totem_of_undying"),
		SHOT("Furthest kill", "Furthest", "How far away they were for their furthest kill, in blocks.", "bow"),
		WALKED("Distance", "Walked", "How far they ran, in blocks.", "leather_boots"),
		POINTS("Level points", "Points", "What the round added to their level.", "experience_bottle");

		public final String label, head, help, icon;

		Column(String label, String head, String help, String icon) {
			this.label = label;
			this.head = head;
			this.help = help;
			this.icon = icon;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}

		/** What it says in someone's line. */
		public String text(Person p) {
			return switch (this) {
				case SCORE -> p.score == null || p.score.isEmpty() ? "-" : p.score;
				case KILLS -> String.valueOf(p.kills);
				case DEATHS -> String.valueOf(p.deaths);
				case ASSISTS -> String.valueOf(p.assists);
				case RATIO -> String.format(Locale.ROOT, "%.1f", p.ratio());
				case DAMAGE -> half(p.dealt);
				case TAKEN -> half(p.taken);
				case HITS -> String.valueOf(p.hits);
				case STREAK -> String.valueOf(p.streak);
				case ALIVE -> Recap.time(p.alive);
				case SHOT -> p.shot == 0 ? "-" : String.valueOf(p.shot);
				case WALKED -> String.valueOf(p.walked);
				case POINTS -> "+" + p.points;
			};
		}

		/** For putting everyone in order by it. */
		public double value(Person p) {
			return switch (this) {
				case SCORE -> -p.place;
				case KILLS -> p.kills;
				case DEATHS -> -p.deaths;
				case ASSISTS -> p.assists;
				case RATIO -> p.ratio();
				case DAMAGE -> p.dealt;
				case TAKEN -> p.taken;
				case HITS -> p.hits;
				case STREAK -> p.streak;
				case ALIVE -> p.alive;
				case SHOT -> p.shot;
				case WALKED -> p.walked;
				case POINTS -> p.points;
			};
		}
	}

	public static final List<Part> ROUND = List.of(Part.BRACKET, Part.PODIUM, Part.TABLE, Part.STORY, Part.YOU, Part.AWARDS, Part.MOMENT, Part.DUELS, Part.TEAMS, Part.NEWS);
	public static final List<Part> MATCH = List.of(Part.PODIUM, Part.BRACKET, Part.STORY, Part.TABLE, Part.ROUNDS, Part.YOU, Part.AWARDS, Part.DUELS, Part.TEAMS, Part.MOMENT, Part.NEWS);
	public static final List<Column> COLUMNS = List.of(Column.SCORE, Column.KILLS, Column.DEATHS, Column.ASSISTS, Column.DAMAGE, Column.STREAK);

	/** How one player did. */
	public static final class Person {
		public String id = "", name = "";
		/** The color of their name. */
		public int color = 0xFFFFFF;
		/** Their team or side, or empty when everyone plays for themselves. */
		public String side = "";
		/** From 1 for the best. 0 when there are sides, because then places mean nothing. */
		public int place;
		public boolean won;
		/** What the round was about, in words, such as "2 flags". */
		public String score = "";
		public int kills, deaths, assists, streak, hits, shot, walked, firsts, doubles, triples, finals, beds, close;
		/** Seconds in the fight. */
		public int alive;
		/** In half hearts. */
		public float dealt, taken;
		/** What they took most people out with. */
		public String weapon = "";
		/** What this added to their level, and what they had before. */
		public int points, before;
		/** What they usually do in a round, or below 0 when there's nothing to compare with. */
		public double usualKills = -1, usualDamage = -1;
		/** Rounds won and played, over a whole match. */
		public int wins, rounds;
		/** Their score in the match or the night after this. */
		public int total;
		/** The same after each round. Only in a summary of more than one. */
		public List<Integer> path = new ArrayList<>();

		public double ratio() {
			return kills / (double) Math.max(1, deaths);
		}
	}

	/** Someone went down. */
	public static final class Down {
		/** Seconds since the fight began. */
		public int at;
		public String who = "", by = "", with = "";
		/** They didn't come back after this one. */
		public boolean last;

		public Down() {
		}

		Down(int at, String who, String by, String with, boolean last) {
			this.at = at;
			this.who = who;
			this.by = by;
			this.with = with;
			this.last = last;
		}
	}

	/** One round, in the list of all of them. */
	public static final class Played {
		public int id, number, seconds, color;
		public String goal = "", icon = "", map = "", winner = "";
	}

	/** Two sides who meet in a tournament. */
	public static final class Tie {
		public String label = "", a = "", b = "", idA = "", idB = "";
		public int stage, number, winsA, winsB;
		/** 1 or 2 for whoever won, or 0 while nobody did. */
		public int winner;
		/** For third place, without a fight, and the one that's up next. */
		public boolean third, free, next;
	}

	/** Something someone did better, or worse, than everyone else. */
	public static final class Award {
		public String title = "", icon = "", who = "", id = "", why = "";
		public boolean silly;

		public Award() {
		}

		Award(String title, String icon, Person who, String why, boolean silly) {
			this.title = title;
			this.icon = icon;
			this.who = who.name;
			this.id = who.id;
			this.why = why;
			this.silly = silly;
		}
	}

	/** Which one of all there are. It only goes up. */
	public int id;
	/** More than one round. */
	public boolean whole;
	/** Such as "Alex wins!" */
	public String title = "";
	public int color = 0xFFC94D;
	/** Such as "Last one standing on Volcano Island". */
	public String line = "";
	public String icon = "compass";
	/** Such as "Round 2 of 5", or empty. */
	public String label = "";
	public String goal = "", map = "", winner = "";
	/** What a match or a night is counted in, such as "wins" or "stars". */
	public String unit = "";
	public int seconds;
	/** Teams, or sides the game makes. */
	public boolean sides;
	/** When it ended, in milliseconds. */
	public long when;
	/** Best first. */
	public List<Person> people = new ArrayList<>();
	public List<Down> downs = new ArrayList<>();
	public List<Played> rounds = new ArrayList<>();
	/** The tree of a tournament, first stage first. Empty for everything else. */
	public List<Tie> ties = new ArrayList<>();
	/** The play of the round: who, and what they did. */
	public String star = "", moment = "";
	public List<String> news = new ArrayList<>();

	public Person of(String id) {
		for (Person p : people) if (p.id.equals(id)) return p;
		return null;
	}

	/** Older or damaged files may miss some of it. */
	boolean sound() {
		if (title == null || line == null || people == null || people.contains(null) || downs == null || rounds == null || news == null || ties == null || ties.contains(null)) return false;
		downs.removeIf(java.util.Objects::isNull);
		rounds.removeIf(java.util.Objects::isNull);
		news.removeIf(java.util.Objects::isNull);
		return people.stream().allMatch(p -> p.id != null && p.name != null);
	}

	// Words

	static String half(float health) {
		int half = Math.round(health);
		return half / 2 + (half % 2 == 1 ? ".5" : "");
	}

	/** Such as 0:45 or 3:07. */
	public static String time(int seconds) {
		return seconds / 60 + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
	}

	static String many(int n, String one) {
		return n + " " + one + (n == 1 ? "" : one.endsWith("s") ? "es" : "s");
	}

	/** Everything in a few lines of plain text, to paste somewhere else. */
	public String copied(List<Award> awards) {
		StringBuilder text = new StringBuilder("Matchpoint: " + title + "\n" + line + (label.isEmpty() ? "" : ", " + label) + ", " + time(seconds) + "\n");
		for (int i = 0; i < people.size(); i++) {
			Person p = people.get(i);
			text.append("\n").append(p.place > 0 ? p.place + ". " : p.won ? "* " : "- ").append(p.name).append(p.side.isEmpty() ? "" : " (" + p.side + ")").append(": ");
			if (whole) text.append(p.total).append(" ").append(unit).append(", ");
			else if (!p.score.isEmpty()) text.append(p.score).append(", ");
			text.append(many(p.kills, "kill")).append(", ").append(many(p.deaths, "death")).append(", ").append(half(p.dealt)).append(" hearts of damage");
		}
		if (!awards.isEmpty()) text.append("\n");
		for (Award a : awards) text.append("\n").append(a.title).append(": ").append(a.who).append(" (").append(a.why).append(")");
		return text.toString();
	}

	// More than one round

	/**
	 * Several rounds as one.
	 *
	 * @param totals whether everyone's total is already right, as in a match. Otherwise it's the rounds they won.
	 */
	static Recap whole(List<Recap> of, String title, String line, String unit, boolean totals) {
		Recap all = new Recap();
		all.whole = true;
		all.title = title;
		all.line = line;
		all.unit = unit;
		all.icon = "golden_helmet";
		all.when = of.isEmpty() ? 0 : of.getLast().when;
		Map<String, Person> people = new LinkedHashMap<>();
		Map<String, Map<String, Integer>> weapons = new HashMap<>();
		int number = 0, best = -1;
		for (Recap r : of) {
			number++;
			for (Person p : r.people) {
				Person sum = people.computeIfAbsent(p.id, i -> {
					Person made = new Person();
					made.id = p.id;
					made.before = p.before;
					return made;
				});
				sum.name = p.name;
				sum.color = p.color;
				sum.side = p.side;
				sum.rounds++;
				if (p.won) sum.wins++;
				sum.kills += p.kills;
				sum.deaths += p.deaths;
				sum.assists += p.assists;
				sum.hits += p.hits;
				sum.walked += p.walked;
				sum.firsts += p.firsts;
				sum.doubles += p.doubles;
				sum.triples += p.triples;
				sum.finals += p.finals;
				sum.beds += p.beds;
				sum.close += p.close;
				sum.alive += p.alive;
				sum.points += p.points;
				sum.dealt += p.dealt;
				sum.taken += p.taken;
				sum.streak = Math.max(sum.streak, p.streak);
				sum.shot = Math.max(sum.shot, p.shot);
				if (p.weapon != null && !p.weapon.isEmpty()) weapons.computeIfAbsent(p.id, i -> new HashMap<>()).merge(p.weapon, Math.max(1, p.kills), Integer::sum);
				sum.total = totals ? p.total : sum.wins;
				// Whoever joined later starts at nothing.
				while (sum.path.size() < number - 1) sum.path.add(sum.path.isEmpty() ? 0 : sum.path.getLast());
				sum.path.add(sum.total);
			}
			for (Down d : r.downs) all.downs.add(new Down(all.seconds + d.at, d.who, d.by, d.with, d.last));
			all.seconds += r.seconds;
			all.news.addAll(r.news);
			Played played = new Played();
			played.id = r.id;
			played.number = number;
			played.seconds = r.seconds;
			played.color = r.color;
			played.goal = r.goal;
			played.icon = r.icon;
			played.map = r.map;
			played.winner = r.winner;
			all.rounds.add(played);
			// The best moment of all is one from the round with the most going on.
			if (r.moment != null && !r.moment.isEmpty() && r.downs.size() > best) {
				best = r.downs.size();
				all.star = r.star;
				all.moment = r.moment;
			}
		}
		for (Person p : people.values()) {
			while (p.path.size() < number) p.path.add(p.path.isEmpty() ? 0 : p.path.getLast());
			p.weapon = weapons.getOrDefault(p.id, Map.of()).entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
			p.score = p.total + " " + unit;
		}
		all.people.addAll(people.values());
		all.order();
		return all;
	}

	/** Puts a summary of more than one round in order, once everyone's total is right. */
	void order() {
		people.sort(Comparator.comparingInt((Person p) -> -p.total).thenComparingInt(p -> -p.wins).thenComparingInt(p -> -p.kills).thenComparing(p -> p.name));
		int top = people.isEmpty() ? 0 : people.getFirst().total;
		for (int i = 0; i < people.size(); i++) {
			Person p = people.get(i);
			// Whoever has as many shares the place.
			p.place = i > 0 && people.get(i - 1).total == p.total ? people.get(i - 1).place : i + 1;
			p.won = top > 0 && p.total == top;
			if (p.path.isEmpty()) p.path.add(p.total);
			else p.path.set(p.path.size() - 1, p.total);
			p.score = p.total + " " + unit;
		}
	}

	/** Puts everyone in the place they have in a tournament, whatever they won on the way there. */
	void placed(java.util.function.ToIntFunction<String> place) {
		people.sort(Comparator.comparingInt((Person p) -> place.applyAsInt(p.id)).thenComparingInt(p -> -p.kills).thenComparing(p -> p.name));
		for (Person p : people) {
			p.place = place.applyAsInt(p.id);
			p.won = p.place == 1;
		}
	}

	// Awards

	private record Prize(String title, String icon, boolean silly, ToDoubleFunction<Person> by, double least, Function<Person, String> why) {
	}

	private static final List<Prize> PRIZES = new ArrayList<>();

	private static void prize(String title, String icon, ToDoubleFunction<Person> by, double least, Function<Person, String> why) {
		PRIZES.add(new Prize(title, icon, false, by, least, why));
	}

	private static void silly(String title, String icon, ToDoubleFunction<Person> by, double least, Function<Person, String> why) {
		PRIZES.add(new Prize(title, icon, true, by, least, why));
	}

	static {
		prize("Star of the show", "nether_star", p -> p.kills * 10 + p.assists * 4 + p.dealt / 2 + p.beds * 25 + p.finals * 8 + (p.won ? 12 : 0) - p.deaths * 2, 14, p -> many(p.kills, "kill") + " and " + half(p.dealt) + " hearts of damage");
		prize("Bed breaker", "red_bed", p -> p.beds, 1, p -> many(p.beds, "bed") + " broken");
		prize("Three at once", "trident", p -> p.triples, 1, p -> many(p.triples, "triple kill"));
		prize("Unstoppable", "blaze_powder", p -> p.streak, 3, p -> p.streak + " kills without going down");
		prize("Eagle eye", "bow", p -> p.shot, 18, p -> "A kill from " + p.shot + " blocks away");
		prize("Untouched", "totem_of_undying", p -> p.deaths == 0 && p.kills > 0 ? p.kills + p.dealt / 100 : 0, 1, p -> "Never went down");
		prize("Hits hardest", "netherite_axe", p -> p.dealt, 10, p -> half(p.dealt) + " hearts of damage");
		prize("Best friend", "shield", p -> p.assists, 2, p -> "Helped with " + many(p.assists, "kill"));
		prize("Two at once", "crossbow", p -> p.doubles, 1, p -> many(p.doubles, "double kill"));
		prize("First blood", "redstone", p -> p.firsts, 1, p -> p.firsts == 1 ? "The first kill" : "The first kill, " + p.firsts + " times");
		prize("By a hair", "golden_apple", p -> p.close, 1, p -> "Won a fight with a heart left");
		prize("Final word", "netherite_sword", p -> p.finals, 1, p -> many(p.finals, "final kill"));
		prize("Tough one", "iron_chestplate", p -> p.taken, 20, p -> "Took " + half(p.taken) + " hearts and kept going");
		prize("Never gives up", "phantom_membrane", p -> p.deaths, 3, p -> "Came back " + p.deaths + " times");
		prize("Quick hands", "feather", p -> p.hits, 25, p -> p.hits + " hits");
		silly("Marathon", "leather_boots", p -> p.walked, 250, p -> "Ran " + p.walked + " blocks");
		silly("Peace lover", "poppy", p -> p.hits == 0 && p.dealt == 0 && p.alive >= 30 ? p.alive : 0, 30, p -> "Didn't hurt anyone");
		silly("Glass cannon", "tnt", p -> p.kills >= 2 && p.deaths >= 2 ? p.kills + p.deaths : 0, 5, p -> many(p.kills, "kill") + ", " + many(p.deaths, "death"));
		silly("Magnet", "lodestone", p -> p.kills == 0 ? p.taken : 0, 12, p -> "Everyone hit them: " + half(p.taken) + " hearts");
		silly("So polite", "cake", p -> p.dealt > 0 && p.kills == 0 ? p.dealt : 0, 14, p -> half(p.dealt) + " hearts of damage, and left every kill to others");
		silly("Just looking", "spyglass", p -> p.walked < 25 && p.alive >= 45 ? 100 - p.walked : 0, 1, p -> "Ran only " + many(p.walked, "block"));
	}

	/**
	 * Who gets what. Nobody shares one, and nobody gets a second before the others had a chance.
	 *
	 * @param silly also the ones that aren't quite a compliment
	 * @param everyone nobody goes home with nothing
	 */
	public static List<Award> awards(Recap of, int most, boolean silly, boolean everyone) {
		List<Award> awards = new ArrayList<>();
		if (of.people.size() < 2 || most <= 0) return awards;
		List<Award> all = new ArrayList<>();
		for (Prize prize : PRIZES) {
			if (prize.silly && !silly) continue;
			Person best = null;
			boolean shared = false;
			for (Person p : of.people) {
				double now = prize.by.applyAsDouble(p);
				if (now < prize.least) continue;
				if (best == null || now > prize.by.applyAsDouble(best)) {
					best = p;
					shared = false;
				} else if (now == prize.by.applyAsDouble(best)) shared = true;
			}
			if (best != null && !shared) all.add(new Award(prize.title, prize.icon, best, prize.why.apply(best), prize.silly));
		}
		if (silly) story(of, all);
		// First one for everybody who earned any, then the rest, always the grandest first.
		Set<String> had = new HashSet<>();
		Predicate<Award> first = a -> had.add(a.id);
		for (Award a : all) if (awards.size() < most && first.test(a)) awards.add(a);
		if (everyone) for (Person p : of.people) if (awards.size() < Math.max(most, Math.min(10, of.people.size())) && had.add(p.id)) awards.add(comfort(p, awards.size()));
		for (Award a : all) if (awards.size() < most && !awards.contains(a)) awards.add(a);
		return awards;
	}

	/** The ones that take a look at who took out whom. */
	private static void story(Recap of, List<Award> all) {
		if (of.downs.isEmpty()) return;
		Map<String, Integer> alone = new HashMap<>();
		Map<String, Map<String, Integer>> by = new HashMap<>();
		for (Down d : of.downs) {
			if (d.by.isEmpty()) alone.merge(d.who, 1, Integer::sum);
			else by.computeIfAbsent(d.who, i -> new HashMap<>()).merge(d.by, 1, Integer::sum);
		}
		alone.entrySet().stream().filter(e -> e.getValue() >= 2).max(Map.Entry.comparingByValue()).ifPresent(e -> {
			Person p = of.of(e.getKey());
			if (p != null) all.add(new Award("Their own worst enemy", "cactus", p, "Went down " + e.getValue() + " times without any help", true));
		});
		String who = null, whose = null;
		int most = 2;
		for (var e : by.entrySet()) for (var k : e.getValue().entrySet()) if (k.getValue() > most) {
			most = k.getValue();
			who = e.getKey();
			whose = k.getKey();
		}
		Person victim = who == null ? null : of.of(who), hunter = whose == null ? null : of.of(whose);
		if (victim != null && hunter != null) all.add(new Award(hunter.name + "'s favorite", "target", victim, "Taken out by " + hunter.name + " " + most + " times", true));
		Person early = of.whole ? null : of.of(of.downs.getFirst().who);
		if (early != null && of.downs.getFirst().at <= 20) all.add(new Award("Quickest exit", "rabbit_foot", early, "Down after " + many(of.downs.getFirst().at, "second"), true));
	}

	private static final List<String> KIND = List.of("Good sport", "Next one's yours", "Heart of gold", "Always up for it", "Secret weapon");

	/** For whoever got nothing else. */
	private static Award comfort(Person p, int i) {
		String why = p.walked >= 60 ? "Ran " + p.walked + " blocks" : p.hits > 0 ? many(p.hits, "hit") : "Played to the end";
		return new Award(KIND.get(Math.floorMod(p.name.hashCode() + i, KIND.size())), "cookie", p, why, false);
	}

	/** Two players who had something to settle, most of it first: who, against whom, and how that ended. */
	public record Duel(Person a, Person b, int won, int lost) {
	}

	public List<Duel> duels() {
		Map<String, int[]> pairs = new LinkedHashMap<>();
		for (Down d : downs) {
			if (d.by.isEmpty() || d.by.equals(d.who)) continue;
			boolean straight = d.by.compareTo(d.who) < 0;
			int[] n = pairs.computeIfAbsent(straight ? d.by + " " + d.who : d.who + " " + d.by, i -> new int[2]);
			n[straight ? 0 : 1]++;
		}
		List<Duel> all = new ArrayList<>();
		pairs.forEach((ids, n) -> {
			String[] two = ids.split(" ");
			Person a = of(two[0]), b = two.length > 1 ? of(two[1]) : null;
			if (a == null || b == null) return;
			all.add(n[0] >= n[1] ? new Duel(a, b, n[0], n[1]) : new Duel(b, a, n[1], n[0]));
		});
		all.sort(Comparator.comparingInt((Duel d) -> -(d.won + d.lost)).thenComparingInt(d -> d.won - d.lost));
		return all;
	}

	/** What one side did together. */
	public static final class Side {
		public String name = "";
		public int color, kills, deaths, players;
		public float dealt;
		public boolean won;
	}

	public List<Side> teams() {
		Map<String, Side> all = new LinkedHashMap<>();
		for (Person p : people) {
			if (p.side == null || p.side.isEmpty()) continue;
			Side side = all.computeIfAbsent(p.side, n -> new Side());
			side.name = p.side;
			side.color = p.color;
			side.players++;
			side.kills += p.kills;
			side.deaths += p.deaths;
			side.dealt += p.dealt;
			side.won |= p.won;
		}
		return all.size() < 2 ? List.of() : List.copyOf(all.values());
	}

	/** A made-up one, for trying out what a summary can look like. */
	public static Recap example(boolean whole) {
		List<Recap> rounds = new ArrayList<>();
		String[] names = {"Alex", "Steve", "Sunny", "Zuri"};
		String[] goals = {"Last one standing", "Hot potato", "Most kills", "Knock-off", "Last one standing"}, icons = {"iron_sword", "baked_potato", "diamond_sword", "slime_ball", "iron_sword"}, maps = {"Volcano Island", "Colosseum", "Cherry Grove", "", "Harbor"};
		int[] winners = {0, 2, 0, 1, 0}, wins = new int[4];
		for (int r = 0; r < 5; r++) {
			Recap one = new Recap();
			int won = winners[r];
			one.title = names[won] + " wins!";
			one.winner = names[won];
			one.goal = goals[r];
			one.icon = icons[r];
			one.map = maps[r];
			one.line = goals[r] + (maps[r].isEmpty() ? "" : " on " + maps[r]);
			one.label = "Round " + (r + 1) + " of 5";
			one.seconds = 150 + r * 23;
			wins[won]++;
			for (int i = 0; i < 4; i++) {
				Person p = new Person();
				p.id = "00000000-0000-0000-0000-00000000000" + i;
				p.name = names[i];
				p.color = new int[] {0xFF7B7B, 0x7FB2FF, 0xFFD75E, 0x8EE69A}[i];
				p.won = i == won;
				p.kills = i == won ? 5 - r % 2 : (i * 2 + r) % 4;
				p.deaths = i == won ? 1 : 1 + (i + r) % 3;
				p.assists = (i + r) % 3;
				p.dealt = p.kills * 19 + 7 + i * 3;
				p.taken = p.deaths * 20 + r;
				p.hits = p.kills * 4 + 5;
				p.streak = Math.max(1, p.kills - 1);
				p.shot = i == 2 ? 31 : 0;
				p.walked = 180 + i * 60;
				p.alive = i == won ? one.seconds : one.seconds - 25 * (i + 1);
				p.points = 20 + p.kills * 8 + (p.won ? 40 : 0);
				p.before = 420 + i * 130;
				p.usualKills = 2.4;
				p.usualDamage = 26;
				p.total = wins[i];
				p.firsts = i == won ? 1 : 0;
				p.weapon = i == 2 ? "bow" : "iron_sword";
				one.people.add(p);
			}
			one.people.sort(Comparator.comparing((Person p) -> !p.won).thenComparingInt(p -> -p.kills));
			for (int i = 0; i < 4; i++) one.people.get(i).place = i + 1;
			for (int i = 0; i < 9; i++) {
				int down = i % 3 == 0 ? (won + 2) % 4 : (won + 1 + i % 3) % 4;
				one.downs.add(new Down(18 + i * (one.seconds - 25) / 9, "00000000-0000-0000-0000-00000000000" + down, i == 4 ? "" : "00000000-0000-0000-0000-00000000000" + (i % 4 == down ? won : i % 4 == 0 ? won : i % 4), "iron_sword", i > 5));
			}
			one.star = names[won];
			one.moment = r % 2 == 0 ? "Double kill" : "From 31 blocks away";
			if (r % 2 == 0) one.news.add(names[2] + " earned a badge: Sharpshooter (bronze)");
			rounds.add(one);
		}
		return whole ? whole(rounds, "Alex wins the match!", "First to 3 wins", "wins", true) : rounds.getFirst();
	}
}
