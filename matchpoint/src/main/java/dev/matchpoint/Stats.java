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
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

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
		public int xp, rounds, wins, matches, nights, kills, deaths, assists, finals, beds, scored, firsts, doubles, triples, close;
		/** Most kills in a row, furthest kill in blocks, wins in a row now and the most ever, wins without going down. */
		public int streak, shot, row, bestRow, perfect;
		/** Bets on who wins: how many, how many were right, and right in a row now. */
		public int bets, called, calledRow;
		/** Which day the three numbers are about, how far they are with each of that day's challenges, and how many they ever did. */
		public long day;
		public int[] daily = new int[3];
		public int dailies;
		/** Points in the week that number is about, and the most hits in a row ever. */
		public int week, weekXp, combo;
		public long seconds;
		public double damage, taken;
		/** The last ten rounds, newest last: W for a win, L for anything else. */
		public String form = "";
		public Map<String, Goal> goals = new LinkedHashMap<>();
		public Map<String, Goal> maps = new LinkedHashMap<>();
		/** What they took people out with. */
		public Map<String, Integer> weapons = new HashMap<>();
		/** How often they took out each other player. */
		public Map<String, Integer> took = new HashMap<>();

		/** Points, for the level and for this week. */
		void gain(int points) {
			int now = weekNow();
			if (week != now) weekXp = 0;
			week = now;
			weekXp += points;
			xp += points;
		}

		/** Points since Monday. */
		public int thisWeek() {
			return week == weekNow() ? weekXp : 0;
		}

		public double rate() {
			return rounds == 0 ? 0 : wins / (double) rounds;
		}

		public double ratio() {
			return kills / (double) Math.max(1, deaths);
		}

		public int level() {
			return levelAt(xp);
		}

		/** How far the next level is, from 0 to 1. */
		public double toNext() {
			int level = level();
			return (xp - needed(level)) / (double) (needed(level + 1) - needed(level));
		}

		public String title() {
			return titleAt(level());
		}

		/** What they play most. */
		public String favorite() {
			return goals.entrySet().stream().max(Comparator.comparingInt(e -> e.getValue().rounds)).map(Map.Entry::getKey).orElse("");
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
			if (weapons == null) weapons = new HashMap<>();
			if (took == null) took = new HashMap<>();
			return this;
		}
	}

	public static final class Goal {
		public int rounds, wins, kills;
	}

	/** Counts weeks. A new one begins on Monday. */
	public static int weekNow() {
		return (int) Math.floorDiv(java.time.LocalDate.now().toEpochDay() + 3, 7);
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
		return List.of(new Versus("Killed each other", took, lost, "" + took, "" + lost), Versus.of("Level", a, b, l -> l.xp, l -> "" + l.level()), Versus.of("Wins", a, b, l -> l.wins, l -> plain.apply((double) l.wins)),
			Versus.of("Win rate", a, b, Line::rate, l -> Math.round(l.rate() * 100) + "%"), Versus.of("Kills", a, b, l -> l.kills, l -> plain.apply((double) l.kills)), Versus.of("Kills per death", a, b, Line::ratio, l -> oneDecimal(l.ratio())),
			Versus.of("Best streak", a, b, l -> l.streak, l -> "" + l.streak), Versus.of("Hits in a row", a, b, l -> l.combo, l -> "" + l.combo), Versus.of("This week", a, b, Line::thisWeek, l -> plain.apply((double) l.thisWeek())));
	}

	private static final class Data {
		/** The week the last round was in. */
		int week;
		Map<String, Line> players = new LinkedHashMap<>();
		/** Worlds whose older records are already in here. */
		Set<String> brought = new HashSet<>();
	}

	/** Something to rank everyone by. */
	public enum Sort {
		LEVEL("Level", "xp", l -> l.xp), WEEK("This week", "week", Line::thisWeek), WINS("Wins", "wins", l -> l.wins), RATE("Win rate", "rate", l -> l.rounds < 5 ? -1 : l.rate()), KILLS("Kills", "kills", l -> l.kills),
		RATIO("Kills per death", "ratio", l -> l.rounds < 5 ? -1 : l.ratio()), STREAK("Best streak", "streak", l -> l.streak), BEDS("Beds broken", "beds", l -> l.beds), NIGHTS("Game nights", "nights", l -> l.nights),
		SHOT("Furthest kill", "shot", l -> l.shot), TIME("Time played", "seconds", l -> l.seconds);

		public final String label, key;
		public final ToDoubleFunction<Line> by;

		/** The worldwide leaderboard knows no weeks. */
		public static List<Sort> all(boolean world) {
			return java.util.Arrays.stream(values()).filter(s -> !world || s != WEEK).toList();
		}

		Sort(String label, String key, ToDoubleFunction<Line> by) {
			this.label = label;
			this.key = key;
			this.by = by;
		}

		/** What it says next to someone's name. */
		public String text(Line l) {
			return switch (this) {
				case LEVEL -> "Level " + l.level();
				case WEEK -> String.format(java.util.Locale.ROOT, "%,d points", l.thisWeek());
				case RATE -> l.rounds < 5 ? "Too few rounds" : Math.round(l.rate() * 100) + "%";
				case RATIO -> l.rounds < 5 ? "Too few rounds" : oneDecimal(l.ratio());
				case SHOT -> l.shot + " blocks";
				case TIME -> time(l.seconds);
				default -> String.format(java.util.Locale.ROOT, "%,d", (long) by.applyAsDouble(l));
			};
		}
	}

	// Levels

	/** What it takes to be at a level: 0, 100, 300, 600, 1000 and so on. */
	public static int needed(int level) {
		return 50 * (level - 1) * level;
	}

	public static int levelAt(int xp) {
		int level = (int) ((1 + Math.sqrt(1 + xp / 12.5)) / 2);
		while (needed(level + 1) <= xp) level++;
		while (level > 1 && needed(level) > xp) level--;
		return level;
	}

	public static String titleAt(int level) {
		return level >= 50 ? "Myth" : level >= 35 ? "Legend" : level >= 25 ? "Champion" : level >= 18 ? "Elite" : level >= 12 ? "Veteran" : level >= 7 ? "Fighter" : level >= 3 ? "Regular" : "Rookie";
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

	// Badges

	/** Something to go for, in three steps: bronze, silver and gold. */
	public record Badge(String key, String name, String icon, String how, ToDoubleFunction<Line> by, int bronze, int silver, int gold) {
		public int now(Line l) {
			return (int) by.applyAsDouble(l);
		}

		/** From 0 for nothing yet to 3 for gold. */
		public int tier(Line l) {
			int now = now(l);
			return now >= gold ? 3 : now >= silver ? 2 : now >= bronze ? 1 : 0;
		}

		public int next(Line l) {
			return switch (tier(l)) {
				case 0 -> bronze;
				case 1 -> silver;
				default -> gold;
			};
		}

		public String text(int number) {
			return how.replace("%", String.format(java.util.Locale.ROOT, "%,d", number));
		}
	}

	private static int won(Line l, String... goals) {
		int n = 0;
		for (String goal : goals) if (l.goals.get(goal) != null) n += l.goals.get(goal).wins;
		return n;
	}

	public static final List<Badge> BADGES = List.of(
		new Badge("winner", "Winner", "golden_helmet", "Win % rounds", l -> l.wins, 5, 50, 250),
		new Badge("fighter", "Fighter", "iron_sword", "Kill % players", l -> l.kills, 25, 250, 1500),
		new Badge("regular", "Always here", "clock", "Play % rounds", l -> l.rounds, 25, 200, 1000),
		new Badge("streak", "Unstoppable", "blaze_powder", "% kills in a row", l -> l.streak, 5, 10, 20),
		new Badge("row", "On a roll", "firework_rocket", "Win % rounds in a row", l -> l.bestRow, 3, 5, 10),
		new Badge("perfect", "Untouched", "totem_of_undying", "Win % rounds without dying", l -> l.perfect, 3, 25, 100),
		new Badge("shot", "Sharpshooter", "bow", "Kill someone from % blocks away", l -> l.shot, 20, 40, 70),
		new Badge("first", "First blood", "redstone", "Get the first kill % times", l -> l.firsts, 5, 40, 200),
		new Badge("combo", "Combo king", "firework_star", "Land % hits in a row", l -> l.combo, 5, 12, 25),
		new Badge("double", "Two at once", "crossbow", "Get % double kills", l -> l.doubles, 3, 25, 100),
		new Badge("triple", "Three at once", "trident", "Get % triple kills", l -> l.triples, 1, 10, 50),
		new Badge("close", "By a hair", "golden_apple", "Win % fights with 1 heart left", l -> l.close, 3, 20, 100),
		new Badge("helper", "Good friend", "shield", "Help with % kills", l -> l.assists, 10, 100, 500),
		new Badge("beds", "Bed breaker", "red_bed", "Break % beds", l -> l.beds, 3, 25, 150),
		new Badge("finals", "Final word", "netherite_sword", "Get % final kills in Bed Wars", l -> l.finals, 5, 50, 300),
		new Badge("bedwars", "Sleeps well", "white_bed", "Win % games of Bed Wars", l -> won(l, "BEDWARS"), 1, 15, 75),
		new Badge("party", "Life of the party", "slime_ball", "Win % party games", l -> won(l, "SMASH", "SPLEEF", "SUMO", "CRUMBLE", "COLORS", "RISING", "PAINT", "BUILD", "ANVILS", "SIMON", "GLASS", "HOT_POTATO"), 5, 40, 200),
		new Badge("sport", "Good sport", "rabbit_foot", "Win % sports", l -> won(l, "SOCCER", "DODGEBALL", "BOATS", "LASER"), 3, 25, 120),
		new Badge("scorer", "Top scorer", "slime_block", "Score % goals", l -> l.scored, 3, 30, 200),
		new Badge("daily", "Every day", "sunflower", "Finish % daily challenges", l -> l.dailies, 3, 30, 200),
		new Badge("bluff", "Good liar", "spyglass", "Win % rounds of hide and bluff", l -> won(l, "MYSTERY", "DISGUISE", "FREEZE", "INFECTION", "TAG"), 3, 25, 100),
		new Badge("boss", "Monster hunter", "wither_skeleton_skull", "Beat the boss or a siege % times", l -> won(l, "BOSS", "SIEGE"), 1, 10, 50),
		new Badge("night", "Night owl", "nether_star", "Win % game nights", l -> l.nights, 1, 5, 25),
		new Badge("match", "Match winner", "gold_ingot", "Win % matches", l -> l.matches, 3, 25, 100),
		new Badge("bets", "Crystal ball", "amethyst_shard", "Guess % winners right", l -> l.called, 3, 25, 150),
		new Badge("goals", "Tries everything", "compass", "Play % different games", l -> l.goals.size(), 5, 18, 34),
		new Badge("maps", "Traveler", "filled_map", "Play on % different maps", l -> l.maps.size(), 5, 12, 20),
		new Badge("weapons", "Whatever works", "wooden_axe", "Kill with % different things", l -> l.weapons.size(), 5, 15, 40),
		new Badge("time", "One more round", "jukebox", "Play for % hours", l -> l.seconds / 3600.0, 1, 10, 50));

	public static String tierName(int tier) {
		return tier == 3 ? "gold" : tier == 2 ? "silver" : tier == 1 ? "bronze" : "not yet";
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
		return lines.stream().filter(l -> l.rounds > 0 && (sort != Sort.WEEK || l.thisWeek() > 0)).sorted(Comparator.comparingDouble((Line l) -> -sort.by.applyAsDouble(l)).thenComparingInt(l -> -l.wins).thenComparingInt(l -> -l.kills).thenComparing(l -> l.name)).toList();
	}

	int place(String id, Sort sort) {
		List<Line> all = board(sort);
		for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(id)) return i + 1;
		return 0;
	}

	// Counting

	/** What the last round added to everyone's level, and what they had before. */
	final Map<String, int[]> earned = new HashMap<>();
	/** The badges and levels that came with it, in words. */
	final List<String> news = new ArrayList<>();

	/** A round is over: adds everything that happened to everyone's lifetime, and saves it. */
	void round(Game game, Collection<Contestant> all, Predicate<Contestant> won) {
		earned.clear();
		news.clear();
		// Bots have no numbers of their own, and beating them counts half. It also stays here: the world only ranks real games.
		boolean bots = all.stream().anyMatch(c -> Bots.is(c.id));
		if (all.isEmpty()) return;
		newWeek(game);
		String goal = game.settings.goal.name(), map = game.settings.map == ArenaMap.MY_WORLD || game.settings.goal.arena != null ? null : game.settings.map.name();
		int seconds = game.clock / 20;
		List<Online.Played> played = new ArrayList<>();
		for (Contestant c : all) {
			if (Bots.is(c.id)) continue;
			Line l = line(c.id.toString(), c.name);
			boolean yes = won.test(c);
			int level = l.level();
			int[] tiers = tiers(l);
			int lasted = c.outAt >= 0 ? c.outAt / 20 : seconds, worth = worth(c, yes, seconds) / (bots ? 2 : 1);
			earned.put(l.id, new int[] {l.xp, worth});
			l.gain(worth);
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
			l.form = (l.form + (yes ? "W" : "L")).substring(Math.max(0, l.form.length() - 9));
			for (Goal g : map == null ? List.of(l.goal(l.goals, goal)) : List.of(l.goal(l.goals, goal), l.goal(l.maps, map))) {
				g.rounds++;
				g.kills += c.kills;
				if (yes) g.wins++;
			}
			int points = l.xp;
			List<String> done = Daily.add(l, new Daily.Round(c, yes, game.settings, all.size()));
			worth += l.xp - points;
			earned.put(l.id, new int[] {l.xp - worth, worth});
			Integer bet = bets.remove(l.id);
			played.add(new Online.Played(l.id, l.name, yes, worth + (bet == null ? 0 : bet), c, seconds));
			ServerPlayer p = game.server.getPlayerList().getPlayer(c.id);
			for (String what : done) news.add(l.name + " did a daily challenge: " + what);
			if (p != null && !done.isEmpty()) {
				for (String what : done) p.sendSystemMessage(Component.literal("\u2714 Daily challenge: ").withStyle(ChatFormatting.GREEN).append(Component.literal(what).withStyle(ChatFormatting.WHITE)).append(Component.literal("  +" + Daily.EACH + " points").withStyle(ChatFormatting.GOLD)));
				if (Daily.finished(l)) p.sendSystemMessage(Component.literal("You finished all of today's challenges! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(Component.literal("+" + Daily.ALL + " points. New ones at midnight.").withStyle(st -> st.withBold(false).withColor(ChatFormatting.GOLD))));
				Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.6f);
			}
			rose(game, l, level);
			badges(game, l, tiers);
		}
		save();
		if (!bots) game.online.round(goal, played);
		// Whoever only watched and was right.
		bets.forEach((id, worth) -> game.online.extra(id, of(id).name, worth, false));
		bets.clear();
	}

	/** The first round of a week: whoever was best in the one before hears it from everyone. */
	private void newWeek(Game game) {
		int now = weekNow(), before = data.week;
		if (before == now) return;
		data.week = now;
		Line best = data.players.values().stream().filter(l -> l.week == before && l.weekXp > 0).max(Comparator.comparingInt(l -> l.weekXp)).orElse(null);
		if (before == 0 || best == null) return;
		game.broadcast(Component.literal("\u2605 ").withStyle(ChatFormatting.GOLD).append(Component.literal(best.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)).append(Component.literal(" was the best player of the last week, with " + String.format(java.util.Locale.ROOT, "%,d", best.weekXp) + " points. A new week starts now!").withStyle(ChatFormatting.YELLOW)));
	}

	/** Says so when someone is on a higher level than before. */
	private void rose(Game game, Line l, int before) {
		if (l.level() <= before) return;
		boolean title = !titleAt(l.level()).equals(titleAt(before));
		news.add(l.name + " is level " + l.level() + " now" + (title ? ", and a " + l.title().toLowerCase(java.util.Locale.ROOT) : ""));
		ServerPlayer p = game.server.getPlayerList().getPlayer(java.util.UUID.fromString(l.id));
		if (p == null) return;
		p.sendSystemMessage(Component.literal("Level " + l.level() + "!  ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD).append(Component.literal(title ? "You're a " + l.title().toLowerCase(java.util.Locale.ROOT) + " now. " : "").withStyle(st -> st.withBold(false)))
			.append(Component.literal("[Your stats]").withStyle(st -> st.withBold(false).withColor(ChatFormatting.GRAY).withUnderlined(true).withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/mp stats")))));
		if (!Wardrobe.unlocks(before, l.level()).isEmpty() && !game.settings.allLooks) p.sendSystemMessage(Wardrobe.news(before, l.level()));
		Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1);
	}

	/** Someone took out someone else. Saved with the round. */
	void took(String killer, String name, String victim) {
		line(killer, name).took.merge(victim, 1, Integer::sum);
	}

	private static int[] tiers(Line l) {
		return BADGES.stream().mapToInt(b -> b.tier(l)).toArray();
	}

	/** Tells everyone about each badge that wasn't there before. */
	private void badges(Game game, Line l, int[] before) {
		for (int i = 0; i < before.length; i++) {
			Badge badge = BADGES.get(i);
			int tier = badge.tier(l);
			if (tier <= before[i]) continue;
			ChatFormatting color = tier == 3 ? ChatFormatting.GOLD : tier == 2 ? ChatFormatting.WHITE : ChatFormatting.RED;
			String how = badge.text(tier == 3 ? badge.gold : tier == 2 ? badge.silver : badge.bronze);
			news.add(l.name + " earned a badge: " + badge.name + " (" + tierName(tier) + ")");
			game.broadcast(Component.literal("\u2605 ").withStyle(color).append(Component.literal(l.name).withStyle(ChatFormatting.WHITE)).append(Component.literal(" earned a badge: ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(badge.name + " (" + tierName(tier) + ")").withStyle(st -> st.withColor(color).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(how))))));
		}
	}

	/** Points for bets that were right, which go out to the world together with the round. */
	private final Map<String, Integer> bets = new HashMap<>();

	/** Someone bet on who wins. Gives back how many they had right in a row. Saved with the round. */
	int guess(Game game, String id, String name, boolean right, int worth) {
		Line l = line(id, name);
		int[] tiers = tiers(l);
		int level = l.level();
		l.bets++;
		if (right) {
			l.called++;
			l.gain(worth);
			bets.merge(id, worth, Integer::sum);
			rose(game, l, level);
		}
		badges(game, l, tiers);
		return l.calledRow = right ? l.calledRow + 1 : 0;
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
			l.gain(60);
			if (all.stream().noneMatch(o -> Bots.is(o.id))) game.online.extra(l.id, l.name, 60, false);
			any = true;
		}
		if (any) save();
	}

	void night(Game game, String id, String name) {
		if (Bots.is(java.util.UUID.fromString(id))) return;
		Line l = line(id, name);
		l.nights++;
		l.gain(150);
		save();
		if (game.bots.all().isEmpty()) game.online.extra(id, name, 150, true);
	}
}
