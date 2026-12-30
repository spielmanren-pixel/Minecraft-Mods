package dev.matchpoint;

import com.google.gson.JsonElement;
import dev.matchpoint.Settings.AfterDying;
import dev.matchpoint.Settings.Goal;
import dev.matchpoint.Settings.Healing;
import dev.matchpoint.Settings.KillEffect;
import dev.matchpoint.Settings.KillItem;
import dev.matchpoint.Settings.MapSize;
import dev.matchpoint.Settings.MatchMode;
import dev.matchpoint.Settings.Named;
import dev.matchpoint.Settings.WinBy;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * How every setting looks: its name, its range, its explanation, and when it matters at all.
 * The host's panel and the menu for friends without the mod are both made from this, so they always agree.
 */
public final class Options {
	private Options() {
	}

	/** What a number counts. */
	enum Unit {
		PLAIN("", v -> "" + v), SECONDS("seconds", Settings::duration), MINUTES("minutes", v -> v + " min"), HEARTS("hearts", v -> v + (v == 1 ? " heart" : " hearts")),
		PERCENT("%", v -> v + "%"), BLOCKS("blocks", v -> v + (v == 1 ? " block" : " blocks")),
		MORE_HEARTS("hearts", v -> (v > 0 ? "+" : "") + v), HANDICAP_HEARTS("hearts", v -> (v > 0 ? "+" : "") + v + (Math.abs(v) == 1 ? " heart" : " hearts")), MORE_PERCENT("%", v -> (v > 0 ? "+" : "") + v + "%");

		final String name;
		final IntFunction<String> text;

		Unit(String name, IntFunction<String> text) {
			this.name = name;
			this.text = text;
		}
	}

	/** One thing to choose. The key is the name of its field in {@link Settings}. */
	public abstract static class Option {
		public final String key;
		private final Function<Settings, String> label;
		private String help;
		private Predicate<Settings> when = s -> true;
		public boolean wide;

		Option(String key, Function<Settings, String> label) {
			this.key = key;
			this.label = label;
		}

		public String label(Settings s) {
			return label.apply(s);
		}

		/** Only shows this when it would do something. */
		Option when(Predicate<Settings> also) {
			Predicate<Settings> before = when;
			when = s -> before.test(s) && also.test(s);
			return this;
		}

		Option help(String text) {
			help = text;
			return this;
		}

		Option wide() {
			wide = true;
			return this;
		}

		public boolean shown(Settings s) {
			return when.test(s);
		}

		public String help() {
			return help;
		}

		Object read(Settings s) {
			try {
				return field().get(s);
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}

		void write(Settings s, Object value) {
			try {
				field().set(s, value);
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}

		private Field field() {
			try {
				return Settings.class.getField(key);
			} catch (NoSuchFieldException e) {
				throw new AssertionError(e);
			}
		}

		/** What is chosen now, for people. */
		public abstract String value(Settings s);
	}

	public static final class Toggle extends Option {
		Toggle(String key, Function<Settings, String> label) {
			super(key, label);
		}

		public boolean on(Settings s) {
			return (Boolean) read(s);
		}

		public void set(Settings s, boolean on) {
			write(s, on);
		}

		@Override
		public String value(Settings s) {
			return on(s) ? "On" : "Off";
		}
	}

	public static class Number extends Option {
		private final List<Integer> stops = new ArrayList<>();
		private final Unit unit;
		private final String zero;
		private String top;
		private ToIntFunction<Settings> least = s -> Integer.MIN_VALUE;
		private ToIntFunction<Settings> most = s -> Integer.MAX_VALUE;

		Number(String key, Function<Settings, String> label, Unit unit, String zero, int min, int max, int step) {
			super(key, label);
			this.unit = unit;
			this.zero = zero;
			stops.add(min);
			then(max, step);
		}

		/** Goes on further, usually in bigger steps, so a slider can reach far and still be exact at the low end. */
		Number then(int max, int step) {
			for (int v = stops.getLast() + step; v <= max; v += step) stops.add(v);
			if (stops.getLast() != max) stops.add(max);
			return this;
		}

		Number least(ToIntFunction<Settings> least) {
			this.least = least;
			return this;
		}

		Number most(ToIntFunction<Settings> most) {
			this.most = most;
			return this;
		}

		private IntFunction<String> texts;

		/** For numbers that need words of their own. */
		Number texts(IntFunction<String> texts) {
			this.texts = texts;
			return this;
		}

		/** A name for the highest value. */
		Number top(String top) {
			this.top = top;
			return this;
		}

		int min() {
			return stops.getFirst();
		}

		int max() {
			return stops.getLast();
		}

		/** The values the slider stops at. */
		public List<Integer> stops(Settings s) {
			int min = least.applyAsInt(s), max = most.applyAsInt(s);
			return stops.stream().filter(v -> v >= min && v <= max).toList();
		}

		public int get(Settings s) {
			return (Integer) read(s);
		}

		/** Any whole number in range, also between two stops. */
		public void set(Settings s, int value) {
			List<Integer> stops = stops(s);
			write(s, Math.clamp(value, stops.getFirst(), stops.getLast()));
		}

		public String text(int value) {
			return texts != null ? texts.apply(value) : value == 0 && zero != null ? zero : top != null && value == max() ? top : unit.text.apply(value);
		}

		@Override
		public String value(Settings s) {
			return text(get(s));
		}

		/** For a place that can only show the bare number, such as "seconds, 0 = off". */
		public String unit() {
			String off = zero == null ? "" : "0 = " + zero.toLowerCase(java.util.Locale.ROOT);
			return unit.name + (unit.name.isEmpty() || off.isEmpty() ? "" : ", ") + off + (top == null ? "" : ", " + max() + " = " + top.toLowerCase(java.util.Locale.ROOT));
		}
	}

	/** How strong a twist is. Kept in a map, because most are never changed. */
	public static final class TwistPower extends Number {
		public final Twist twist;

		TwistPower(Twist twist) {
			super("power_" + twist.name(), s -> twist.label, Unit.PLAIN, null, twist.power.min(), twist.power.max(), twist.power.step());
			this.twist = twist;
			when(s -> s.twists.contains(twist));
			help(twist.power.label() + ". " + twist.description);
		}

		@Override
		Object read(Settings s) {
			return s.power(twist);
		}

		@Override
		void write(Settings s, Object value) {
			if ((Integer) value == twist.power.normal()) s.twistPower.remove(twist);
			else s.twistPower.put(twist, (Integer) value);
		}

		@Override
		public String text(int value) {
			return twist.power.text().apply(value);
		}

		@Override
		public String unit() {
			String shown = text(1);
			return shown.endsWith("%") ? "%" : shown.endsWith("s") ? "seconds" : "";
		}
	}

	/** One of a few. With many choices the panel opens a list instead of clicking through them. */
	public static final class Choice<T> extends Option {
		public final List<T> values;
		private final Function<T, String> name;
		private final Function<T, String> about;
		public boolean list;
		/** The heading a value belongs under, for lists with so much in them that it needs some. */
		public Function<T, String> group;

		Choice(String key, Function<Settings, String> label, List<T> values, Function<T, String> name, Function<T, String> about) {
			super(key, label);
			this.values = values;
			this.name = name;
			this.about = about;
		}

		Choice<T> list() {
			list = true;
			return this;
		}

		Choice<T> grouped(Function<T, String> heading) {
			group = heading;
			return list();
		}

		/** The headings, in order. */
		public List<String> groups() {
			return group == null ? List.of() : values.stream().map(group).distinct().toList();
		}

		@SuppressWarnings("unchecked")
		public T get(Settings s) {
			return (T) read(s);
		}

		public void set(Settings s, T value) {
			write(s, value);
		}

		public String name(T value) {
			return name.apply(value);
		}

		/** What this value means, or what the whole setting is for. */
		public String about(T value) {
			String text = about.apply(value);
			return text == null ? help() : help() == null ? text : text + "\n\n" + help();
		}

		@Override
		public String value(Settings s) {
			T now = get(s);
			return now == ArenaMap.OWN ? s.ownMap : now == BedPlan.Theme.OWN ? s.bedMap : name(now);
		}
	}

	/** A list of items, such as a reward. */
	public static final class Items extends Option {
		Items(String key, Function<Settings, String> label) {
			super(key, label);
		}

		@SuppressWarnings("unchecked")
		public List<JsonElement> get(Settings s) {
			return (List<JsonElement>) read(s);
		}

		public void set(Settings s, List<JsonElement> items) {
			write(s, new ArrayList<>(items));
		}

		@Override
		public String value(Settings s) {
			return Stacks.summary(get(s));
		}
	}

	/** A line of explanation. */
	public static final class Note extends Option {
		/** Whether nothing works before someone does something about it. */
		private boolean must;

		Note(Function<Settings, String> text) {
			super("", text);
			wide();
		}

		@Override
		public String value(Settings s) {
			return label(s);
		}
	}

	/** Something that depends on more than the settings, such as who is online. Each menu shows it in its own way. */
	public static final class Special extends Option {
		Special(String key, String name) {
			this(key, s -> name);
		}

		Special(String key, java.util.function.Function<Settings, String> name) {
			super(key, name);
			wide();
		}

		@Override
		public String value(Settings s) {
			return "";
		}
	}

	/** @param house whether this stays the same whatever game someone picks */
	public record Section(String title, List<Option> options, boolean house) {
		public List<Option> shown(Settings s) {
			return options.stream().filter(o -> o.shown(s)).toList();
		}
	}

	/** @param icon the item next to its name */
	public record Page(String title, String icon, List<Section> sections) {
	}

	// Building blocks

	private static Toggle toggle(String key, String label, String help) {
		Toggle toggle = new Toggle(key, s -> label);
		toggle.help(help);
		return toggle;
	}

	private static Number number(String key, String label, Unit unit, String zero, int min, int max, int step) {
		return new Number(key, s -> label, unit, zero, min, max, step);
	}

	private static <T extends Named> Choice<T> choice(String key, String label, T[] values) {
		return new Choice<>(key, s -> label, List.of(values), Named::label, Named::help);
	}

	private static Items items(String key, String label) {
		return new Items(key, s -> label);
	}

	private static Note note(String text) {
		return new Note(s -> text);
	}

	private static Note must(String text) {
		Note note = note(text);
		note.must = true;
		return note;
	}

	private static Section section(String title, Option... options) {
		return new Section(title, List.of(options), false);
	}

	/** How many settings a page shows before its More button. */
	public static final int FIRST = 10;
	/** The ones that matter most. A page shows these first, and fills up with others. */
	private static final Set<String> MATTER = Set.of(
		"goal", "lives", "map", "matchMode", "bedLineup", "bedTheme", "fightMinutes", "mapSize", "afterDying", "respawnSeconds", "matchTarget", "winBy",
		"twists", "heroes", "cards", "chaos", "lootChests", "supplyMinutes", "healing", "killItem", "killItems", "bounty", "trophies",
		"players", "bots", "botSkill", "botsTogether", "teams", "pickTeams", "lateJoin", "hearts", "useHandicaps", "handicaps",
		"pvp", "combat", "knockback", "building", "naturalRegen", "hunger", "fallDamage", "graceSeconds", "tracker", "borderMinutes",
		"time", "weather", "hostileMobs", "passiveMobs", "difficulty", "waveMinutes", "tntExplodes", "autoReset", "tidySeconds", "returnItems",
		"scoreboard", "showHealth", "killFeed", "highlights", "followKiller", "roundSummary");

	/** What a page shows right away. Everything, when there isn't much. */
	static List<Option> first(List<Option> shown, int most) {
		if (shown.stream().filter(o -> !(o instanceof Note)).count() <= most) return shown;
		Set<Option> first = new java.util.HashSet<>();
		for (Option option : shown) if (option instanceof Note note ? note.must : MATTER.contains(option.key)) first.add(option);
		for (Option option : shown) if (first.size() < most && !(option instanceof Note)) first.add(option);
		return shown.stream().filter(first::contains).toList();
	}

	/** The same for a page of the panel. */
	public static List<Option> first(Page page, Settings s, int most) {
		return first(page.sections().stream().flatMap(section -> section.shown(s).stream()).toList(), most);
	}

	private static Section house(String title, Option... options) {
		return new Section(title, List.of(options), true);
	}

	/** For the sliders with one line per player. */
	public static final Number HANDICAP = number("handicaps", "", Unit.HANDICAP_HEARTS, "None", -50, -20, 5).then(20, 1).then(100, 5);
	public static final Number DAMAGE_HANDICAP = number("damageHandicaps", "", Unit.MORE_PERCENT, "None", -90, 100, 5).then(500, 25);

	public static final Number SAME_ITEM = number("maxSameItem", "Slots per item", Unit.PLAIN, "Any", 0, 36, 1);

	static {
		SAME_ITEM.help("Stops anyone from bringing 10 totems.");
	}

	private static final List<Integer> TEAMS = List.of(0, 2, 3, 4, 5, 6, 7, 8, 9, 10);
	private static final String TEAMS_HELP = "Teams are random and even. To choose someone's team, use the list above.";

	private static boolean beds(Settings s) {
		return s.goal == Goal.BEDWARS;
	}

	private static boolean match(Settings s) {
		return s.matchMode != MatchMode.SINGLE && !s.goal.together();
	}

	/** A match that adds up a score, so not a tournament. */
	private static boolean rounds(Settings s) {
		return match(s) && s.matchMode != MatchMode.KNOCKOUT;
	}

	private static boolean knockout(Settings s) {
		return match(s) && s.matchMode == MatchMode.KNOCKOUT;
	}

	private static boolean rewards(Settings s) {
		return s.healing != Healing.NONE || s.killItem != KillItem.NONE || s.killEffect != KillEffect.NONE;
	}

	private static boolean waves(Settings s) {
		return s.goal == Goal.SIEGE || s.waveMinutes > 0 && canHaveWaves(s);
	}

	private static boolean canHaveWaves(Settings s) {
		return s.goal != Goal.SIEGE && s.hostileMobs && s.maxMobs > 0 && s.difficulty != Settings.Difficulty.PEACEFUL;
	}

	private static Option[] twists() {
		List<Option> options = new ArrayList<>(List.of(new Special("twists", "Twists"),
			number("randomTwists", "Random twists", Unit.PLAIN, "Off", 0, 6, 1).help("Extra twists, picked at random every round."),
			number("twistMinutes", "Add one every", Unit.MINUTES, "Off", 0, 15, 1).help("Adds a random twist again and again during the fight.")));
		for (Twist twist : Twist.values()) if (twist.power != null) options.add(new TwistPower(twist));
		return options.toArray(Option[]::new);
	}

	/** What you play, how a round and a match are won, and where. */
	private static final Page GOAL = new Page("Goal", "compass", List.of(
		section("What you play",
			choice("goal", "Goal", Goal.values()).grouped(g -> g.kind.label).wide(),
			number("lives", "Lives", Unit.PLAIN, null, 1, 20, 1).then(100, 5).help("After this many deaths, you're out.").when(Settings::usesLives),
			choice("bedLineup", "Line-up", Settings.BedLineup.values()).wide().when(Options::beds),
			choice("bedTheme", "Map", BedPlan.THEMES.toArray(BedPlan.Theme[]::new)).list().when(Options::beds),
			choice("bedSpeed", "Resource speed", Settings.BedSpeed.values()).when(Options::beds),
			choice("bedPace", "Game speed", Settings.BedPace.values()).when(Options::beds),
			choice("bedDistance", "Island distance", Settings.BedDistance.values()).when(Options::beds),
			choice("bedCover", "Bed cover", Settings.BedCover.values()).when(Options::beds),
			choice("bedStart", "Starting gear", Settings.BedStart.values()).when(Options::beds),
			choice("bedExtras", "Rotating items", Settings.Rotating.values()).when(Options::beds),
			number("bedRespawn", "Respawn time", Unit.SECONDS, "No wait", 0, 30, 1).when(Options::beds),
			number("bedHeight", "Build limit", Unit.BLOCKS, null, 6, 26, 2).help("Counted from the islands up.").when(Options::beds),
			toggle("bedBridges", "Ready-made bridges", "Every island is already connected to the middle.").when(Options::beds),
			toggle("bedShare", "Share the forge", "Teammates at the forge each get all of it.").when(Options::beds),
			toggle("bedKeepTools", "Keep tools", "When you die, you keep your pickaxe and axe as they are.").when(Options::beds),
			toggle("bedSale", "Half price", null).when(Options::beds),
			toggle("bedGone", "Beds break late", "After a while every bed breaks, so games always end.").when(Options::beds),
			toggle("bedDragons", "Dragons in sudden death", "Ten minutes after that, every team gets a dragon.").when(Options::beds),
			number("killTarget", "First to", Unit.PLAIN, "Off", 0, 50, 1).then(200, 5).help("The first player or team with this many kills wins.").when(s -> s.goal == Goal.MOST_KILLS),
			number("hillSeconds", "Time to hold", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(1800, 60).help("Your time adds up. It stops while an enemy is in the ring too.").when(s -> s.goal == Goal.HILL),
			number("hillRadius", "Ring size", Unit.BLOCKS, null, 1, 25, 1).when(s -> s.goal == Goal.HILL),
			number("hillMoveSeconds", "Ring moves", Unit.SECONDS, "Never", 0, 120, 10).then(600, 30).help("The ring jumps to a random place this often.").when(s -> s.goal == Goal.HILL),
			number("flagTarget", "Flags to win", Unit.PLAIN, null, 1, 20, 1).then(50, 5).when(s -> s.goal == Goal.FLAG),
			number("flagSlow", "Slow carriers", Unit.PERCENT, "No", 0, 80, 5).help("Gives the other team a chance to catch them.").when(s -> s.goal == Goal.FLAG),
			number("flagGround", "Dropped flags", Unit.SECONDS, "No", 0, 60, 5).help("After the carrier dies. Touch your own flag to send it home.").when(s -> s.goal == Goal.FLAG),
			toggle("flagHome", "Own flag must be home", "You can't score while someone has your flag.").when(s -> s.goal == Goal.FLAG),
			toggle("flagOutline", "Outline carriers", "Everyone sees them through walls.").when(s -> s.goal == Goal.FLAG),
			number("kingHearts", "King hearts", Unit.MORE_HEARTS, "Normal", 0, 40, 1).then(100, 5).when(s -> s.goal == Goal.KINGS),
			toggle("kingOutline", "Outline kings", "Everyone sees them through walls.").when(s -> s.goal == Goal.KINGS),
			number("gemTarget", "Emeralds to win", Unit.PLAIN, null, 3, 50, 1).then(300, 10).help("Teammates' emeralds count together.").when(s -> s.goal == Goal.GEMS),
			number("gemSeconds", "Emerald every", Unit.SECONDS, null, 1, 30, 1).then(120, 5).when(s -> s.goal == Goal.GEMS),
			number("assassinTarget", "Targets to win", Unit.PLAIN, null, 1, 30, 1).then(100, 5).help("Your compass points at your target.").when(s -> s.goal == Goal.ASSASSINS),
			number("hillSeconds", "Time to win", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(1800, 60).help("Your time adds up over the round.").when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautHearts", "Extra hearts", Unit.MORE_HEARTS, "Normal", 0, 50, 1).then(200, 10).when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautDamage", "Extra damage", Unit.MORE_PERCENT, "Normal", 0, 200, 10).then(1000, 50).when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautSize", "Extra size", Unit.MORE_PERCENT, "Normal", 0, 100, 5).then(400, 20).when(s -> s.goal == Goal.JUGGERNAUT),
			number("fuseSeconds", "Explodes after", Unit.SECONDS, null, 5, 60, 1).then(300, 10).when(s -> s.goal == Goal.HOT_POTATO),
			number("potatoSpeed", "Faster holder", Unit.PERCENT, "No", 0, 100, 5).then(300, 20).help("Helps them catch someone.").when(s -> s.goal == Goal.HOT_POTATO),
			number("weapons", "Weapons", Unit.PLAIN, null, 3, 20, 1).help("How many you go through, from best to worst.").when(s -> s.goal == Goal.ARMS_RACE),
			number("killsPerWeapon", "Kills per weapon", Unit.PLAIN, null, 1, 10, 1).when(s -> s.goal == Goal.ARMS_RACE),
			choice("armsArmor", "Armor", Settings.ArmsArmor.values()).when(s -> s.goal == Goal.ARMS_RACE),
			number("firstInfected", "First infected", Unit.PLAIN, "Auto", 0, 20, 1).help("Auto means one for every five players.").when(s -> s.goal == Goal.INFECTION),
			number("infectedSpeed", "Faster infected", Unit.PERCENT, "No", 0, 100, 5).then(300, 20).when(s -> s.goal == Goal.INFECTION),
			number("zoneTarget", "Points to win", Unit.PLAIN, null, 20, 300, 10).then(1000, 50).help("Each zone you own gives a point a second.").when(s -> s.goal == Goal.ZONES),
			number("zoneRadius", "Zone size", Unit.BLOCKS, null, 1, 12, 1).when(s -> s.goal == Goal.ZONES),
			number("goalTarget", "Goals to win", Unit.PLAIN, null, 1, 20, 1).when(s -> s.goal == Goal.SOCCER),
			number("laserTarget", "Tags to win", Unit.PLAIN, null, 3, 50, 1).then(200, 10).when(s -> s.goal == Goal.LASER),
			number("bridgeTarget", "Points to win", Unit.PLAIN, null, 1, 20, 1).when(s -> s.goal == Goal.BRIDGE),
			number("raceLaps", "Laps", Unit.PLAIN, null, 1, 15, 1).when(s -> s.goal == Goal.BOATS),
			number("shotTarget", "Kills to win", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> s.goal == Goal.ONE_SHOT),
			number("floors", "Floors", Unit.PLAIN, null, 1, 6, 1).when(s -> s.goal == Goal.SPLEEF || s.goal == Goal.CRUMBLE),
			number("colorSeconds", "First color", Unit.SECONDS, null, 2, 15, 1).help("You get less time for every next one.").when(s -> s.goal == Goal.COLORS),
			new Number("hunters", s -> s.goal == Goal.FREEZE ? "Taggers" : s.goal == Goal.MYSTERY ? "Murderers" : "Seekers", Unit.PLAIN, "Auto", 0, 10, 1).help("Auto picks a fair number for the group.").when(s -> s.goal == Goal.FREEZE || s.goal == Goal.MYSTERY || s.goal == Goal.DISGUISE),
			number("hideSeconds", "Time to hide", Unit.SECONDS, null, 5, 60, 5).then(180, 10).when(s -> s.goal == Goal.DISGUISE),
			number("goldForBow", "Gold for a bow", Unit.PLAIN, null, 1, 30, 1).help("Pick up this much gold to get a bow with one arrow.").when(s -> s.goal == Goal.MYSTERY),
			number("lavaSeconds", "Rises every", Unit.SECONDS, null, 2, 30, 1).then(120, 5).when(s -> s.goal == Goal.RISING),
			choice("boss", "Boss", Settings.BossKind.values()).when(s -> s.goal == Goal.BOSS),
			number("bossHealth", "Boss health", Unit.PERCENT, null, 25, 200, 25).then(1000, 100).help("More players already make it stronger.").when(s -> s.goal == Goal.BOSS),
			number("siegeWaves", "Waves", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> s.goal == Goal.SIEGE),
			number("siegeBreak", "Rest", Unit.SECONDS, null, 3, 60, 1).then(300, 10).when(s -> s.goal == Goal.SIEGE),
			number("waveSize", "First wave", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> s.goal == Goal.SIEGE),
			number("waveGrowth", "Extra each wave", Unit.PLAIN, "No", 0, 20, 1).then(50, 5).when(s -> s.goal == Goal.SIEGE),
			choice("waveMonsters", "Monsters", Settings.Monsters.values()).when(s -> s.goal == Goal.SIEGE),
			number("fightMinutes", "Time limit", Unit.MINUTES, "None", 0, 30, 1).then(180, 5).least(s -> s.needsTimeLimit() ? 1 : 0).when(s -> !s.goal.together() && s.goal != Goal.BEDWARS),
			toggle("suddenDeath", "Sudden death", "When time is up, nobody heals, everyone is outlined, and the border closes in.").when(s -> (s.goal == Goal.LAST_STANDING || s.goal == Goal.RANDOM) && s.fightMinutes > 0),
			number("suddenSeconds", "Lasts", Unit.SECONDS, null, 20, 120, 10).then(600, 30).help("After that, whoever has the most lives left wins, then the most health.").when(s -> s.goal == Goal.LAST_STANDING && s.fightMinutes > 0 && s.suddenDeath)),
		section("Where",
			note("This game has its own arena.").when(s -> s.goal.arena != null),
			choice("map", "Map", ArenaMap.choices()).list().when(s -> s.goal.arena == null),
			choice("mapSize", "Map size", MapSize.values()).when(s -> s.goal.arena == null && s.map != ArenaMap.MY_WORLD && s.map != ArenaMap.OWN),
			new Number("mapRadius", s -> "Radius", Unit.BLOCKS, null, 16, 100, 1).help("Bigger maps take longer to build.").when(s -> s.goal.arena == null && s.map != ArenaMap.MY_WORLD && s.map != ArenaMap.OWN && s.mapSize == MapSize.CUSTOM),
			number("spacing", "Spacing", Unit.BLOCKS, null, 4, 60, 2).then(200, 10).then(500, 25).help("How far apart everyone starts.").when(s -> s.goal.arena == null && s.map == ArenaMap.MY_WORLD),
			number("voteMaps", "Maps to vote on", Unit.PLAIN, null, 2, 10, 1).when(s -> s.goal.arena == null && s.map == ArenaMap.VOTE),
			number("voteSeconds", "Time to vote", Unit.SECONDS, null, 5, 60, 5).then(300, 15).when(s -> s.goal.arena == null && s.map == ArenaMap.VOTE && !s.gathering())),
		section("When you die",
			choice("afterDying", "Your items", AfterDying.values()).when(s -> s.comingBack() && !s.goal.ownGear()),
			number("respawnSeconds", "Respawn time", Unit.SECONDS, "No wait", 0, 30, 1).then(120, 5).when(Settings::comingBack),
			number("safeSeconds", "Safe time", Unit.SECONDS, "None", 0, 30, 1).help("Nobody can hurt you after you come back, unless you attack first.").when(Settings::comingBack),
			toggle("secondChance", "Second chance", "Your first time out, you duel the next player who's out. The winner gets back in. Needs 4 players.").when(s -> s.usesLives() && s.hasSecondChance()),
			toggle("dropLoot", "Drop loot when out", "Players who are out drop their items.").when(s -> !s.endless() && s.usesItems())),
		section("How to win the match",
			choice("matchMode", "Play", MatchMode.values()).wide().when(s -> !s.goal.together()),
			note("This game is always one long round.").when(s -> s.goal.together()),
			must("This game can't be a tournament.").when(s -> knockout(s) && !s.goal.duels()),
			number("duelSize", "Players per side", Unit.PLAIN, "One player", 1, 5, 1).help("With two or more, everyone gets partners.").when(s -> knockout(s) && !s.goal.noTeams()),
			number("duelWins", "Rounds per duel", Unit.PLAIN, "One round", 1, 5, 1).when(Options::knockout),
			toggle("bracketThird", "Play for third place", "The semifinal losers fight each other before the final.").when(Options::knockout),
			toggle("bracketSeeded", "Best players meet late", "Keeps the best players apart until the end. Off is pure luck.").when(Options::knockout),
			choice("winBy", "Decided by", WinBy.values()).when(Options::rounds),
			new Number("matchTarget", s -> s.matchMode == MatchMode.ROUNDS ? "Rounds" : s.winBy == WinBy.SURVIVAL ? "First to (x10 seconds)" : "First to", Unit.PLAIN, null, 2, 50, 1).then(500, 10).most(s -> s.matchMode == MatchMode.ROUNDS ? 100 : 500).help("The next round starts by itself.").when(Options::rounds),
			toggle("fastRounds", "Faster rounds", "The winner shows for 2 seconds, then it goes on.").when(Options::match),
			number("breakSeconds", "Break", Unit.SECONDS, null, 3, 60, 1).then(600, 15).when(s -> match(s) && !s.fastRounds),
			number("pointsFirst", "Points for 1st", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsSecond", "Points for 2nd", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsThird", "Points for 3rd", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsKill", "Points per kill", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			toggle("underdog", "Help who's behind", "Players who are behind in the match get some help.").when(Options::rounds),
			choice("underdogHelp", "What helps", Settings.Underdog.values()).when(s -> rounds(s) && s.underdog),
			number("underdogHearts", "Per round", Unit.MORE_HEARTS, null, 1, 20, 1).when(s -> rounds(s) && s.underdog && s.underdogHelp == Settings.Underdog.HEARTS),
			number("underdogMaxHearts", "At most", Unit.MORE_HEARTS, null, 1, 50, 1).then(100, 5).when(s -> rounds(s) && s.underdog && s.underdogHelp == Settings.Underdog.HEARTS),
			number("underdogPercent", "Per round", Unit.MORE_PERCENT, null, 5, 100, 5).when(s -> rounds(s) && s.underdog && s.underdogHelp != Settings.Underdog.HEARTS),
			number("underdogMaxPercent", "At most", Unit.MORE_PERCENT, null, 5, 100, 5).then(500, 25).when(s -> rounds(s) && s.underdog && s.underdogHelp != Settings.Underdog.HEARTS))));

	/** The panel has a page of its own for every single item. */
	private static final Page ITEMS = new Page("Items", "chest", List.of(
		section("Where items come from",
			note("This game gives you everything you need.").when(s -> !s.usesItems()),
			choice("gatherMode", "Items from", Settings.GatherMode.values()).when(Settings::usesItems),
			number("gatherSeconds", "Time", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(3600, 60).help("How long everyone can grab items.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.TIMER),
			number("itemSlots", "Items each", Unit.PLAIN, null, 1, 41, 1).help("A full stack counts as one.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.ITEM_LIMIT),
			number("limitSeconds", "Time limit", Unit.SECONDS, "Off", 0, 120, 10).then(600, 30).then(3600, 60).help("Then the fight starts, even if someone isn't ready.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.ITEM_LIMIT),
			new Special("loadout", "Loadout").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.LOADOUT),
			number("chooseSeconds", "Time to choose", Unit.SECONDS, null, 5, 60, 5).then(300, 15).when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.LOADOUT && s.loadout.equals(Settings.PLAYERS_CHOOSE)),
			number("randomItems", "Items each", Unit.PLAIN, null, 1, 36, 1).when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.RANDOM),
			toggle("sameLoot", "Same loot for all", "Everyone gets the same random items.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.RANDOM),
			toggle("passItOn", "Swap bags", "After gathering, you get someone else's items, and they get yours.").when(Settings::gathering),
			choice("starterGear", "Starter gear", Settings.StarterGear.values()).when(Settings::usesItems),
			items("starterItems", "Starter gear").when(s -> s.usesItems() && s.starterGear == Settings.StarterGear.CUSTOM)),
		house("What players can't take",
			note("Only the marked items are allowed.").when(s -> s.listMode == Settings.ListMode.ONLY_ALLOW),
			new Special("items", s -> s.listMode == Settings.ListMode.BAN ? "Banned items" : "Allowed items"),
			toggle("noEnchantments", "No enchantments", "Takes the enchantments off everything."),
			SAME_ITEM)));

	private static final Page EXTRAS = new Page("Extras", "firework_rocket", List.of(
		section("Twists", twists()),
		section("Heroes",
			note("Heroes don't work with this game.").when(s -> !Heroes.fits(s.goal)),
			choice("heroes", "Heroes", Settings.Heroes.values()).wide().when(s -> Heroes.fits(s.goal))),
		section("Cards between rounds",
			note("Cards need a match of more than one round.").when(s -> !rounds(s)),
			choice("cards", "Cards", Settings.Cards.values()).when(Options::rounds)),
		section("Events",
			note("Events don't work with this game.").when(s -> !Events.fits(s.goal)),
			choice("chaos", "Who decides", Settings.Chaos.values()).when(s -> Events.fits(s.goal)),
			number("chaosSeconds", "One every", Unit.SECONDS, null, 20, 180, 5).then(600, 30).when(s -> Events.fits(s.goal) && s.chaos != Settings.Chaos.OFF)),
		section("Supply drops",
			number("lootChests", "Loot chests", Unit.PLAIN, "None", 0, 30, 1).then(60, 5).help("Weapons, armor and food. The best chests are near the middle."),
			number("lootRefill", "Refill after", Unit.MINUTES, "Never", 0, 10, 1).help("All chests get new loot at once.").when(s -> s.lootChests > 0),
			number("supplyMinutes", "Supply drops", Unit.MINUTES, "Off", 0, 30, 1).help("A chest full of loot lands on the map."),
			new Choice<>("supplyAnywhere", s -> "Drops land", List.of(false, true), v -> v ? "Anywhere" : "In the middle", v -> "Chat says where.").when(s -> s.supplyMinutes > 0),
			choice("supplyLoot", "Drop loot", Settings.SupplyLoot.values()).when(s -> s.supplyMinutes > 0),
			number("supplyCount", "Items in a drop", Unit.PLAIN, null, 1, 27, 1).when(s -> s.supplyMinutes > 0 && s.supplyLoot != Settings.SupplyLoot.PICKED),
			items("supplyItems", "In every drop").when(s -> s.supplyMinutes > 0 && s.supplyLoot == Settings.SupplyLoot.PICKED)),
		section("Reward for a kill",
			choice("healing", "Healing", Healing.values()),
			number("healOnKill", "Heals", Unit.HEARTS, null, 1, 40, 1).then(200, 10).when(s -> s.healing == Healing.SOME),
			choice("killItem", "Item", KillItem.values()),
			items("killItems", "Reward").when(s -> s.killItem.picked()),
			choice("killEffect", "Boost", KillEffect.values()).help("A short effect after every kill."),
			number("killEffectSeconds", "Boost lasts", Unit.SECONDS, null, 1, 60, 1).then(600, 30).when(s -> s.killEffect != KillEffect.NONE),
			number("killEffectLevel", "Boost level", Unit.PLAIN, null, 1, 10, 1).when(s -> s.killEffect != KillEffect.NONE && s.killEffect != KillEffect.INVISIBILITY),
			number("killEvery", "Kills per reward", Unit.PLAIN, null, 1, 20, 1).help("1 is every kill, 3 is every third kill.").when(Options::rewards),
			toggle("trophies", "Drop heads", "Whoever dies drops their head.")),
		section("Bounties",
			toggle("bounty", "Bounties", "Kill someone on a streak to get paid."),
			number("bountyStreak", "Streak needed", Unit.PLAIN, null, 1, 20, 1).then(50, 5).help("Kills without dying.").when(s -> s.bounty),
			items("bountyItems", "Bounty reward").when(s -> s.bounty),
			toggle("bountyGrows", "Growing reward", "The longer the streak, the more it pays.").when(s -> s.bounty),
			toggle("bountyOutline", "Outline bounties", "Everyone sees them through walls.").when(s -> s.bounty))));

	private static final Page PLAYERS = new Page("Players", "player_head", List.of(
		house("Who's playing",
			new Special("players", "Who's playing"),
			toggle("lateJoin", "Join mid-round", "Whoever joins during a round can play right away.").when(Settings::endless),
			number("rejoinSeconds", "Reconnect", Unit.SECONDS, "No", 0, 60, 5).then(600, 30).help("Whoever loses connection can come back within this time and play on."),
			toggle("showWatchers", "Spectator heads", "Whoever is out or watching floats around as their own head. Everyone sees them.")),
		section("Bots",
			number("bots", "Bots", Unit.PLAIN, "None", 0, Bots.MOST, 1).help("Players that the computer plays. They know every game."),
			choice("botSkill", "Bot skill", Settings.BotSkill.values()).when(s -> s.bots > 0),
			toggle("botsTogether", "Players against bots", "All people on one team, all bots on the other.").when(s -> s.bots > 0 && !s.goal.noTeams()),
			toggle("botsMakeRoom", "Friends replace bots", "Every friend who plays takes the place of one bot.").when(s -> s.bots > 0)),
		section("Teams",
			note("This game makes its own teams.").when(s -> s.goal.noTeams()),
			new Choice<>("teams", s -> "Teams", TEAMS, n -> n == 0 ? "Off" : n + " teams", n -> TEAMS_HELP).when(s -> !s.goal.noTeams() && s.goal != Goal.BEDWARS),
			must("This game needs at least two teams.").when(s -> s.goal.needsTeams() && s.teams == 0 && s.goal != Goal.BEDWARS),
			toggle("friendlyFire", "Friendly fire", "Teammates can hurt each other.").when(s -> s.teamCount() > 0),
			toggle("teamChatDefault", "Team chat by default", "Chat goes to your team. Start with ! to talk to everyone.").when(s -> s.teamCount() > 0),
			toggle("pickTeams", "Players pick teams", "In the menu or with /mp team. Teams stay even.").when(s -> s.teamCount() > 0),
			toggle("fairTeams", "Fair teams", "Spreads the best players over the teams.").when(s -> s.teamCount() > 0),
			toggle("newTeams", "New teams each round", "Mixes the teams every round. Everyone scores for themselves.").when(s -> s.teamCount() > 0 && s.matchMode != MatchMode.SINGLE)),
		section("Health",
			number("hearts", "Hearts", Unit.PLAIN, null, 1, 40, 1).then(200, 10).help("Normal is 10."),
			new Number("goldenHearts", s -> "Golden hearts", Unit.PLAIN, "None", 0, 20, 2).texts(v -> v == 0 ? "None" : "" + v / 2).help("Extra health at the start of every life. It doesn't heal.")),
		house("Help for weaker players",
			toggle("useHandicaps", "Handicaps", "Give some players more or fewer hearts."),
			toggle("useDamageHandicaps", "Damage handicaps", "Make some players hit harder or softer."),
			new Special("handicaps", "Handicaps for each player").when(s -> s.useHandicaps || s.useDamageHandicaps)),
		new Section("Records in this world", List.of(new Special("records", "Records in this world")), true)));

	private static final Page RULES = new Page("Rules", "iron_sword", List.of(
		section("Fighting",
			toggle("pvp", "PvP", "Players can hurt each other."),
			choice("combat", "PvP style", Settings.Pvp.values()).wide(),
			toggle("noCooldown", "No hit cooldown", "Every hit is full strength, however fast you click.").when(s -> !s.oldCombat()),
			number("meleePercent", "Melee damage", Unit.PERCENT, null, 10, 200, 10).then(500, 50).help("Swords, axes and fists."),
			number("arrowPercent", "Arrow damage", Unit.PERCENT, null, 10, 200, 10).then(500, 50).help("Bows and crossbows."),
			choice("knockback", "Knockback", Settings.Knockback.values()),
			new Number("reachMore", s -> "Reach", Unit.PLAIN, "Normal", -10, 30, 5).then(60, 10).texts(v -> v == 0 ? "Normal" : (v > 0 ? "+" : "") + v / 10.0 + " blocks").help("Normal is 3 blocks."),
			toggle("headshots", "Headshots", "Arrows to the head do 50% more damage."),
			toggle("shields", "Shields", "Shields block hits.").when(s -> !s.oldCombat()),
			toggle("totems", "Totems", "Totems of undying save you."),
			number("pearlSeconds", "Ender pearls", Unit.SECONDS, "Normal", 0, 30, 1).then(120, 10),
			number("appleSeconds", "Golden apples", Unit.SECONDS, "None", 0, 30, 1).then(120, 10)),
		section("Building",
			toggle("building", "Build and break", "Place and break blocks during the fight.")),
		section("Staying alive",
			toggle("naturalRegen", "Natural healing", "A full food bar heals you."),
			toggle("hunger", "Hunger", "Off keeps food bars full."),
			toggle("fallDamage", "Fall damage", null),
			toggle("fireDamage", "Fire damage", "Also from lava.")),
		section("The start",
			number("countdown", "Countdown", Unit.SECONDS, null, 1, 30, 1),
			number("graceSeconds", "Grace period", Unit.SECONDS, "Off", 0, 60, 5).then(600, 15).then(1800, 60).help("Nobody can get hurt for this long after GO.")),
		section("Keep it moving",
			choice("reveal", "Outline players", Settings.Reveal.values()),
			toggle("tracker", "Tracker compass", "A compass that points at the nearest enemy."),
			number("flashSeconds", "Flash every", Unit.SECONDS, null, 10, 120, 5).then(600, 30).when(s -> s.reveal == Settings.Reveal.FLASHING),
			number("flashCount", "Flashes each time", Unit.PLAIN, null, 1, 10, 1).when(s -> s.reveal == Settings.Reveal.FLASHING),
			number("borderMinutes", "Border", Unit.MINUTES, "Off", 0, 30, 1).then(180, 5).help("The border closes in over this long."),
			number("borderSize", "Down to", Unit.BLOCKS, null, 2, 60, 2).then(500, 20).when(s -> s.borderMinutes > 0),
			number("borderDelay", "Starts in", Unit.MINUTES, "Now", 0, 30, 1).then(120, 5).when(s -> s.borderMinutes > 0))));

	private static final Page WORLD = new Page("World", "clock", List.of(
		section("Time and weather",
			choice("time", "Time", Settings.Time.values()),
			choice("weather", "Weather", Settings.Weather.values())),
		section("Mobs",
			number("maxMobs", "Mob limit", Unit.PLAIN, "None", 0, 300, 5).then(Settings.NO_MOB_LIMIT, 1).top("No limit").help("Extra mobs vanish during the round. Pets are always safe.").wide(),
			toggle("hostileMobs", "Hostile mobs", "Zombies, creepers and so on."),
			toggle("passiveMobs", "Peaceful mobs", "Cows, villagers, fish and so on."),
			choice("difficulty", "Difficulty", Settings.Difficulty.values()),
			toggle("mobGriefing", "Mobs break blocks", "Creepers leave holes, endermen take blocks.")),
		section("Monster waves",
			number("waveMinutes", "A wave every", Unit.MINUTES, "Off", 0, 30, 1).help("Groups of monsters attack. Every wave is bigger.").when(Options::canHaveWaves),
			number("waveSize", "First wave", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> waves(s) && s.goal != Goal.SIEGE),
			number("waveGrowth", "Extra each wave", Unit.PLAIN, "No", 0, 20, 1).then(50, 5).when(s -> waves(s) && s.goal != Goal.SIEGE),
			choice("waveMonsters", "Monsters", Settings.Monsters.values()).when(s -> waves(s) && s.goal != Goal.SIEGE)),
		section("Blocks",
			toggle("fireSpread", "Fire spreads", null),
			toggle("tntExplodes", "TNT explodes", null)),
		house("Putting things back",
			toggle("cleanBeforeFight", "Clean up before the fight", "What you built or broke while gathering is put back before the fight.").when(Settings::gathering),
			toggle("autoReset", "Reset between rounds", "Puts the world back when you press Go again."),
			number("tidySeconds", "Reset after", Unit.SECONDS, "Off", 0, 60, 5).then(600, 30).help("After the game, the world goes back by itself. A button in chat keeps it."),
			toggle("returnItems", "Give items back", "Everyone gets back the items and XP they had before the game."))));

	/** The same whatever you play. */
	public static final Page DISPLAY = new Page("Display", "painting", List.of(
		house("During a game",
			toggle("shoutOuts", "Shout-outs", "First blood, revenge, double kills and streaks in chat."),
			toggle("slowFinish", "Slow motion finish", "The last blow of a round plays in slow motion."),
			toggle("highlights", "Play of the game", "The round's best moment again, in slow motion. Sneak skips it."),
			toggle("flyover", "Flight around the map", "See the map from above before the round starts."),
			toggle("rematch", "Rematch vote", "A Play again button after a round. Starts when everyone clicked it."),
			toggle("breakSnow", "Snowballs between rounds", "Swing to throw snowballs between rounds. They don't hurt."),
			toggle("gravestones", "Gravestones", "A stone with their name where someone died."),
			toggle("quietWatchers", "Private spectator chat", "During a fight, only spectators see what spectators type.")),
		house("After a round or a match",
			choice("roundSummary", "Round summary", Settings.Summary.values()),
			choice("matchSummary", "Match summary", Settings.Summary.values()),
			new Special("summary", "What summaries show").when(s -> s.roundSummary != Settings.Summary.OFF || s.matchSummary != Settings.Summary.OFF),
			number("summarySeconds", "Closes after", Unit.SECONDS, "Never", 0, 60, 5).then(180, 15).help("It stays open if you click something.").when(s -> s.roundSummary == Settings.Summary.OPEN || s.matchSummary == Settings.Summary.OPEN),
			toggle("resultsInChat", "Results in chat", "Kills, damage and highlights in chat.").when(s -> s.roundSummary != Settings.Summary.OPEN || s.matchSummary != Settings.Summary.OPEN)),
		house("On screen",
			toggle("scoreboard", "Scoreboard", "Score, lives and kills at the side of the screen."),
			toggle("boardTeams", "Team lines", "A line per team, with its players below.").when(s -> s.scoreboard),
			toggle("boardPlaces", "Place numbers", "1, 2, 3 in front of the names.").when(s -> s.scoreboard),
			toggle("boardStreaks", "Show streaks", "For 3 or more kills in a row.").when(s -> s.scoreboard),
			toggle("boardNext", "What's next", "Counts down to supply drops, monsters, the border and more.").when(s -> s.scoreboard),
			toggle("boardDeaths", "Show deaths", null).when(s -> s.scoreboard),
			toggle("showHealth", "Show health", "Under everyone's name, and in the Tab list."),
			toggle("tabInfo", "Round info in Tab", "Hold Tab to see the goal, map, time and who's left."),
			toggle("locatorBar", "Locator bar", "Shows where players are, above the hotbar."),
			toggle("lightning", "Lightning on death", "It's harmless."),
			toggle("streakFlames", "Flames on a streak", "From 3 kills in a row, until they die.")),
		house("Hints and help",
			toggle("headsUp", "Heads-up", "Says when the border, monsters or supply drops are coming."),
			toggle("pointTheWay", "Point the way", "When the last players can't find each other, shows the way."),
			toggle("heartbeat", "Low health warning", "Red edges at 3 hearts. Only for you."),
			toggle("glowDrops", "Glowing drops", "Items dropped by the dead glow for 30 seconds."),
			toggle("autoArmor", "Auto armor", "Armor you pick up goes on right away."),
			toggle("hitInfo", "Hit info", "Shows your damage and their hearts after a hit."),
			toggle("watcherNightVision", "Spectator night vision", "Spectators see in the dark."),
			toggle("followKiller", "Kill cam", "Your last seconds, through the killer's eyes."),
			toggle("bigMoments", "Big moments", "Big words for the final two and the last one on a team."),
			toggle("safeTimer", "Safe timer", "Shows how long you're safe after coming back."),
			toggle("killFeed", "Kill feed", "Who killed whom, in chat."),
			toggle("warnings", "Warnings", "Says when gear is about to break, or arrows or food run low.")),
		new Section("Keys", List.of(new Special("key", "Keys")), true)));

	/** Only for the owner. Nobody else sees it, even with the mod, and the server refuses all of it from anyone else. */
	private static final Page OWNER = new Page("Owner", "nether_star", List.of(
		new Section("Players", List.of(new Special("powers", "Players and powers")), true),
		house("Friends",
			toggle("friendsMenu", "Friends' menu", "Friends get this menu too, even without the mod. They open it with /matchpoint, or with K if they have the mod.").wide(),
			new Special("access", "What friends can do").when(s -> s.friendsMenu),
			choice("menuKind", "Settings", Settings.MenuKind.values()).when(s -> s.friendsMenu),
			toggle("askFirst", "Ask me first", "You say yes or no before a friend starts a game.").when(s -> s.friendsMenu),
			toggle("startersStop", "Starters can stop games", "Whoever may start games can also pause, stop and reset them.").when(s -> s.friendsMenu),
			new Special("seeMenu", "See their menu").when(s -> s.friendsMenu)),
		house("My own gear",
			new Special("gear", "My own gear")),
		house("Replays",
			new Special("replays", "Watch a replay"))));

	/** What friends can see. */
	static final List<Page> SHARED = List.of(GOAL, ITEMS, EXTRAS, PLAYERS, RULES, WORLD, DISPLAY);
	public static final List<Page> PAGES = List.of(GOAL, ITEMS, EXTRAS, PLAYERS, RULES, WORLD, DISPLAY, OWNER);

	/** Where a page is in the list, by its name. */
	static int page(Option of) {
		for (int i = 0; i < PAGES.size(); i++) for (Section section : PAGES.get(i).sections()) if (section.options().contains(of)) return i;
		return 0;
	}

	/** Where a tab is, by its name. */
	public static int page(String title) {
		for (int i = 0; i < PAGES.size(); i++) if (PAGES.get(i).title().equals(title)) return i;
		throw new IllegalArgumentException(title);
	}

	private static Set<String> gameKeys;

	/** The fields that belong to a game. The rest, such as who plays and what's on screen, stays whatever you play. */
	static Set<String> gameKeys() {
		if (gameKeys != null) return gameKeys;
		Set<String> keys = new java.util.LinkedHashSet<>();
		for (Page page : PAGES) for (Section section : page.sections()) if (!section.house()) for (Option option : section.options()) {
			switch (option) {
				case Note note -> {
				}
				case TwistPower power -> keys.add("twistPower");
				case Special special -> {
					if (special.key.equals("twists") || special.key.equals("loadout")) keys.add(special.key);
				}
				default -> keys.add(option.key);
			}
		}
		return gameKeys = java.util.Collections.unmodifiableSet(keys);
	}

	/** Every option there is, shown or not. */
	public static List<Option> all() {
		return PAGES.stream().flatMap(p -> p.sections().stream()).flatMap(s -> s.options().stream()).toList();
	}

	static void clamp(Settings s) {
		for (Option option : all()) {
			if (option instanceof Number n && !(n instanceof TwistPower)) n.write(s, Math.clamp(n.get(s), n.min(), n.max()));
		}
		if (!TEAMS.contains(s.teams)) s.teams = Math.clamp(s.teams, 0, 10);
	}

	/** Which options show, to notice when a choice makes others appear. Labels and ranges can change too. */
	public static List<Object> visible(Settings s) {
		List<Object> shown = new ArrayList<>();
		for (Option option : all()) {
			if (!option.shown(s)) continue;
			shown.add(option);
			shown.add(option.label(s));
			if (option instanceof Number n) shown.add(n.stops(s));
		}
		return shown;
	}
}
