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
		MORE_HEARTS("hearts", v -> (v > 0 ? "+" : "") + v + (Math.abs(v) == 1 ? " heart" : " hearts")), MORE_PERCENT("%", v -> (v > 0 ? "+" : "") + v + "%");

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
			return name(get(s));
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
	public record Page(String title, String icon, String about, List<Section> sections) {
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

	private static Section section(String title, Option... options) {
		return new Section(title, List.of(options), false);
	}

	private static Section house(String title, Option... options) {
		return new Section(title, List.of(options), true);
	}

	/** For the sliders with one line per player. */
	public static final Number HANDICAP = number("handicaps", "", Unit.MORE_HEARTS, "None", -50, -20, 5).then(20, 1).then(100, 5);
	public static final Number DAMAGE_HANDICAP = number("damageHandicaps", "", Unit.MORE_PERCENT, "None", -90, 100, 5).then(500, 25);

	public static final Number SAME_ITEM = number("maxSameItem", "Slots per item", Unit.PLAIN, "No limit", 0, 36, 1);

	static {
		SAME_ITEM.help("How many slots the same item can fill while gathering. Stops 10 totems.");
	}

	private static final List<Integer> TEAMS = List.of(0, 2, 3, 4, 5, 6, 7, 8, 9, 10);
	private static final String TEAMS_HELP = "Teams are made at random, as even as possible. Choose someone's team above.";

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
			number("randomTwists", "Surprise twists", Unit.PLAIN, "Off", 0, 6, 1).help("This many more twists, picked at random every round. They never cancel each other out."),
			number("twistMinutes", "Another one every", Unit.MINUTES, "Off", 0, 15, 1).help("A new twist on top, picked at random, this often during the fight. It gets wilder the longer it lasts.")));
		for (Twist twist : Twist.values()) if (twist.power != null) options.add(new TwistPower(twist));
		return options.toArray(Option[]::new);
	}

	/** What you play, how a round and a match are won, and where. */
	private static final Page GOAL = new Page("Goal", "compass", "What you play, how you win, and where.", List.of(
		section("What you play",
			choice("goal", "Goal", Goal.values()).grouped(g -> g.kind.label).wide(),
			new Note(s -> s.goal.help),
			number("lives", "Lives", Unit.PLAIN, null, 1, 20, 1).then(100, 5).help("How many times you can die before you're out.").when(Settings::usesLives),
			choice("bedLineup", "Line-up", Settings.BedLineup.values()).wide().when(Options::beds),
			choice("bedTheme", "Islands", BedPlan.Theme.values()).list().when(Options::beds),
			choice("bedSpeed", "Forges and generators", Settings.BedSpeed.values()).when(Options::beds),
			choice("bedPace", "Game speed", Settings.BedPace.values()).when(Options::beds),
			choice("bedDistance", "Islands are", Settings.BedDistance.values()).when(Options::beds),
			choice("bedCover", "Beds start covered in", Settings.BedCover.values()).when(Options::beds),
			choice("bedStart", "Everyone starts with", Settings.BedStart.values()).when(Options::beds),
			number("bedRespawn", "Come back after", Unit.SECONDS, "No wait", 0, 30, 1).when(Options::beds),
			number("bedHeight", "Building height", Unit.BLOCKS, null, 6, 26, 2).help("How high above the islands anyone can build.").when(Options::beds),
			toggle("bedBridges", "Ready-made bridges", "From every island to the middle, for a quick game.").when(Options::beds),
			toggle("bedShare", "Share the forge", "Teammates who stand on it together each get everything.").when(Options::beds),
			toggle("bedKeepTools", "Tools never get worse", "Off: when you die, your pickaxe and axe go down one step.").when(Options::beds),
			toggle("bedSale", "Half price", "Everything in both shops costs half.").when(Options::beds),
			toggle("bedGone", "Beds break in the end", "After a while all beds are gone, so the game can't go on forever.").when(Options::beds),
			toggle("bedDragons", "Dragons in sudden death", "Ten minutes later, every team gets a dragon that hunts the others.").when(Options::beds),
			number("killTarget", "First to", Unit.PLAIN, "Off", 0, 50, 1).then(200, 5).help("The round ends as soon as a player or team has this many kills. Off: only when time runs out.").when(s -> s.goal == Goal.MOST_KILLS),
			number("hillSeconds", "Hold it for", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(1800, 60).help("Time adds up, so you can leave and come back. It only counts while no enemy is in the ring.").when(s -> s.goal == Goal.HILL),
			number("hillRadius", "Ring size", Unit.BLOCKS, null, 1, 25, 1).help("From the middle to the edge of the ring.").when(s -> s.goal == Goal.HILL),
			number("hillMoveSeconds", "Ring moves", Unit.SECONDS, "Never", 0, 120, 10).then(600, 30).help("After this long the ring jumps to a random place. Chat says where.").when(s -> s.goal == Goal.HILL),
			number("flagTarget", "Flags to win", Unit.PLAIN, null, 1, 20, 1).then(50, 5).help("How often a team has to bring a flag home.").when(s -> s.goal == Goal.FLAG),
			number("flagSlow", "Carriers are slower", Unit.PERCENT, "No", 0, 80, 5).help("So the other team can catch them.").when(s -> s.goal == Goal.FLAG),
			number("flagGround", "Flags lie where they fall", Unit.SECONDS, "No", 0, 60, 5).help("When a carrier dies. Their team can pick it up again, and its own team brings it home by touching it. No: it's home at once.").when(s -> s.goal == Goal.FLAG),
			toggle("flagHome", "Your own flag has to be home", "You can only score while nobody has yours.").when(s -> s.goal == Goal.FLAG),
			toggle("flagOutline", "Outline carriers", "Everyone can see who has a flag, also through walls.").when(s -> s.goal == Goal.FLAG),
			number("kingHearts", "Kings get", Unit.MORE_HEARTS, "Nothing extra", 0, 40, 1).then(100, 5).help("Extra health, so one lucky hit doesn't decide it.").when(s -> s.goal == Goal.KINGS),
			toggle("kingOutline", "Outline kings", "Everyone can see where the kings are, also through walls.").when(s -> s.goal == Goal.KINGS),
			number("gemTarget", "Emeralds to win", Unit.PLAIN, null, 3, 50, 1).then(300, 10).help("A team adds up what everyone on it carries.").when(s -> s.goal == Goal.GEMS),
			number("gemSeconds", "A new one every", Unit.SECONDS, null, 1, 30, 1).then(120, 5).when(s -> s.goal == Goal.GEMS),
			number("assassinTarget", "Targets to win", Unit.PLAIN, null, 1, 30, 1).then(100, 5).help("Hold a tracker compass to be led to your target.").when(s -> s.goal == Goal.ASSASSINS),
			number("hillSeconds", "Be it for", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(1800, 60).help("Time adds up over the round.").when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautHearts", "Health", Unit.MORE_HEARTS, "Normal", 0, 50, 1).then(200, 10).help("For the juggernaut, on top of what everyone has.").when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautDamage", "Damage", Unit.MORE_PERCENT, "Normal", 0, 200, 10).then(1000, 50).help("How much harder the juggernaut hits.").when(s -> s.goal == Goal.JUGGERNAUT),
			number("juggernautSize", "Size", Unit.MORE_PERCENT, "Normal", 0, 100, 5).then(400, 20).help("How much bigger the juggernaut is.").when(s -> s.goal == Goal.JUGGERNAUT),
			number("fuseSeconds", "It explodes after", Unit.SECONDS, null, 5, 60, 1).then(300, 10).when(s -> s.goal == Goal.HOT_POTATO),
			number("potatoSpeed", "Holder is faster", Unit.PERCENT, "No", 0, 100, 5).then(300, 20).help("So whoever has it can catch someone.").when(s -> s.goal == Goal.HOT_POTATO),
			number("weapons", "Weapons", Unit.PLAIN, null, 3, 20, 1).help("How many different ones there are, from best to worst.").when(s -> s.goal == Goal.ARMS_RACE),
			number("killsPerWeapon", "Kills for the next", Unit.PLAIN, null, 1, 10, 1).when(s -> s.goal == Goal.ARMS_RACE),
			choice("armsArmor", "Armor", Settings.ArmsArmor.values()).help("What everyone wears.").when(s -> s.goal == Goal.ARMS_RACE),
			number("firstInfected", "Start infected", Unit.PLAIN, "Auto", 0, 20, 1).help("Auto: one for every five players. There is always at least one survivor.").when(s -> s.goal == Goal.INFECTION),
			number("infectedSpeed", "Infected are faster", Unit.PERCENT, "No", 0, 100, 5).then(300, 20).when(s -> s.goal == Goal.INFECTION),
			number("zoneTarget", "Points to win", Unit.PLAIN, null, 20, 300, 10).then(1000, 50).help("Every zone you own gives a point a second.").when(s -> s.goal == Goal.ZONES),
			number("zoneRadius", "Zone size", Unit.BLOCKS, null, 1, 12, 1).help("From the middle to the edge of a zone.").when(s -> s.goal == Goal.ZONES),
			number("shotTarget", "Kills to win", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> s.goal == Goal.ONE_SHOT),
			number("floors", "Floors", Unit.PLAIN, null, 1, 6, 1).help("More floors last longer.").when(s -> s.goal == Goal.SPLEEF || s.goal == Goal.CRUMBLE),
			number("colorSeconds", "First color", Unit.SECONDS, null, 2, 15, 1).help("How long there is to get there. It gets shorter every time.").when(s -> s.goal == Goal.COLORS),
			new Number("hunters", s -> s.goal == Goal.FREEZE ? "Taggers" : s.goal == Goal.MYSTERY ? "Murderers" : "Seekers at the start", Unit.PLAIN, "Auto", 0, 10, 1).help("Auto: as many as fits the number of players. There's always at least one player on the other side.").when(s -> s.goal == Goal.FREEZE || s.goal == Goal.MYSTERY || s.goal == Goal.DISGUISE),
			number("hideSeconds", "Time to hide", Unit.SECONDS, null, 5, 60, 5).then(180, 10).help("How long hiders have before the seekers come.").when(s -> s.goal == Goal.DISGUISE),
			number("goldForBow", "Gold for a bow", Unit.PLAIN, null, 1, 30, 1).help("Gold lies around the map. This much gives you a bow with one arrow.").when(s -> s.goal == Goal.MYSTERY),
			number("lavaSeconds", "It rises every", Unit.SECONDS, null, 2, 30, 1).then(120, 5).when(s -> s.goal == Goal.RISING),
			choice("boss", "Boss", Settings.BossKind.values()).when(s -> s.goal == Goal.BOSS),
			number("bossHealth", "Its health", Unit.PERCENT, null, 25, 200, 25).then(1000, 100).help("It already grows with the number of players.").when(s -> s.goal == Goal.BOSS),
			number("siegeWaves", "Waves to survive", Unit.PLAIN, null, 1, 30, 1).then(100, 5).when(s -> s.goal == Goal.SIEGE),
			number("siegeBreak", "Rest between waves", Unit.SECONDS, null, 3, 60, 1).then(300, 10).help("The next wave comes once every monster is dead.").when(s -> s.goal == Goal.SIEGE),
			number("waveSize", "First wave", Unit.PLAIN, null, 1, 30, 1).then(100, 5).help("How many monsters.").when(s -> s.goal == Goal.SIEGE),
			number("waveGrowth", "More every wave", Unit.PLAIN, "No", 0, 20, 1).then(50, 5).when(s -> s.goal == Goal.SIEGE),
			choice("waveMonsters", "Monsters", Settings.Monsters.values()).when(s -> s.goal == Goal.SIEGE),
			number("fightMinutes", "Time limit", Unit.MINUTES, "None", 0, 30, 1).then(180, 5).least(s -> s.needsTimeLimit() ? 1 : 0).help("How long a round can last.").when(s -> !s.goal.together() && s.goal != Goal.BEDWARS),
			toggle("suddenDeath", "Sudden death", "When time is up, everyone is outlined, healing stops and the border closes in. Off: most lives wins, then most health.").when(s -> (s.goal == Goal.LAST_STANDING || s.goal == Goal.RANDOM) && s.fightMinutes > 0),
			number("suddenSeconds", "It lasts", Unit.SECONDS, null, 20, 120, 10).then(600, 30).help("After this, most lives wins, then most health.").when(s -> s.goal == Goal.LAST_STANDING && s.fightMinutes > 0 && s.suddenDeath)),
		section("Where",
			note("This game is played in a place of its own.").when(s -> s.goal.arena != null),
			choice("map", "Map", ArenaMap.choices()).list().when(s -> s.goal.arena == null),
			choice("mapSize", "Size", MapSize.values()).when(s -> s.goal.arena == null && s.map != ArenaMap.MY_WORLD),
			new Number("mapRadius", s -> "Middle to wall", Unit.BLOCKS, null, 16, 100, 1).help("Big maps take longer to build and to reset.").when(s -> s.goal.arena == null && s.map != ArenaMap.MY_WORLD && s.mapSize == MapSize.CUSTOM),
			number("spacing", "Spacing", Unit.BLOCKS, null, 4, 60, 2).then(200, 10).then(500, 25).help("How far each player starts from the next one.").when(s -> s.goal.arena == null && s.map == ArenaMap.MY_WORLD),
			number("voteMaps", "Maps to vote on", Unit.PLAIN, null, 2, 10, 1).help("Picked at random.").when(s -> s.goal.arena == null && s.map == ArenaMap.VOTE),
			number("voteSeconds", "Time to vote", Unit.SECONDS, null, 5, 60, 5).then(300, 15).help("When there is gathering first, players vote while they gather.").when(s -> s.goal.arena == null && s.map == ArenaMap.VOTE && !s.gathering())),
		section("When you die",
			choice("afterDying", "Items", AfterDying.values()).when(s -> s.comingBack() && !s.goal.ownGear()),
			number("respawnSeconds", "Come back after", Unit.SECONDS, "No wait", 0, 30, 1).then(120, 5).help("How long you watch before you're back in.").when(Settings::comingBack),
			number("safeSeconds", "Safe for", Unit.SECONDS, "No time", 0, 30, 1).help("Nobody can hurt you for this long after you come back, unless you attack first.").when(Settings::comingBack),
			toggle("secondChance", "Second chance", "The first time you're out, you fight the next one who's out, on a small platform high above the map. Whoever wins comes back in. With four players or more.").when(s -> s.usesLives() && s.hasSecondChance()),
			toggle("dropLoot", "Leave loot behind", "Whether players who are out for good drop their items.").when(s -> !s.endless() && s.usesItems())),
		section("How to win the match",
			choice("matchMode", "Play", MatchMode.values()).wide().when(s -> !s.goal.together()),
			note("This is one long round, with all of you on the same side.").when(s -> s.goal.together()),
			note("This goal needs more than two sides, so it can't be a tournament. Pick another one, or play rounds.").when(s -> knockout(s) && !s.goal.duels()),
			number("duelSize", "On each side", Unit.PLAIN, "One player", 1, 5, 1).help("Two or more: everyone gets a partner, and good players are spread over the sides.").when(s -> knockout(s) && !s.goal.noTeams()),
			number("duelWins", "Win a fight by", Unit.PLAIN, "One round", 1, 5, 1).help("How many rounds one side has to win to go on.").when(Options::knockout),
			toggle("bracketThird", "Play for third place", "The two who lost the semifinals fight once more, right before the final.").when(Options::knockout),
			toggle("bracketSeeded", "Best players meet late", "From everyone's lifetime wins. Off: who meets whom is pure luck.").when(Options::knockout),
			choice("winBy", "Winner by", WinBy.values()).when(Options::rounds),
			new Number("matchTarget", s -> s.matchMode == MatchMode.ROUNDS ? "Rounds" : s.winBy == WinBy.SURVIVAL ? "First to (x10 seconds)" : "First to", Unit.PLAIN, null, 2, 50, 1).then(500, 10).most(s -> s.matchMode == MatchMode.ROUNDS ? 100 : 500).help("The world resets and the next round starts by itself.").when(Options::rounds),
			number("breakSeconds", "Break", Unit.SECONDS, null, 3, 60, 1).then(600, 15).help("Time between rounds.").when(Options::match),
			number("pointsFirst", "Points for winning", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsSecond", "For second", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsThird", "For third", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			number("pointsKill", "For every kill", Unit.PLAIN, null, 0, 20, 1).when(s -> rounds(s) && s.winBy == WinBy.POINTS),
			toggle("underdog", "Help who's behind", "Players who have won fewer rounds than the best player get some help. Keeps it fun with mixed skill.").when(Options::rounds),
			choice("underdogHelp", "They get", Settings.Underdog.values()).when(s -> rounds(s) && s.underdog),
			number("underdogHearts", "Per round behind", Unit.MORE_HEARTS, null, 1, 20, 1).when(s -> rounds(s) && s.underdog && s.underdogHelp == Settings.Underdog.HEARTS),
			number("underdogMaxHearts", "At most", Unit.MORE_HEARTS, null, 1, 50, 1).then(100, 5).when(s -> rounds(s) && s.underdog && s.underdogHelp == Settings.Underdog.HEARTS),
			number("underdogPercent", "Per round behind", Unit.MORE_PERCENT, null, 5, 100, 5).when(s -> rounds(s) && s.underdog && s.underdogHelp != Settings.Underdog.HEARTS),
			number("underdogMaxPercent", "At most", Unit.MORE_PERCENT, null, 5, 100, 5).then(500, 25).when(s -> rounds(s) && s.underdog && s.underdogHelp != Settings.Underdog.HEARTS))));

	/** The panel has a page of its own for every single item. */
	private static final Page ITEMS = new Page("Items", "chest", "What everyone fights with, and what's off limits.", List.of(
		section("Where items come from",
			note("This game hands out everything you need, so there is nothing to gather.").when(s -> !s.usesItems()),
			choice("gatherMode", "Items from", Settings.GatherMode.values()).when(Settings::usesItems),
			number("gatherSeconds", "Time", Unit.SECONDS, null, 10, 120, 5).then(600, 15).then(3600, 60).help("How long everyone has to grab items. You can add a minute while they gather.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.TIMER),
			number("itemSlots", "Items each", Unit.PLAIN, null, 1, 41, 1).help("How many inventory slots each player may fill. A full stack counts as one.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.ITEM_LIMIT),
			number("limitSeconds", "Time cap", Unit.SECONDS, "Off", 0, 120, 10).then(600, 30).then(3600, 60).help("Start anyway after this long, even if someone isn't ready.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.ITEM_LIMIT),
			new Special("loadout", "Loadout").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.LOADOUT),
			number("chooseSeconds", "Time to choose", Unit.SECONDS, null, 5, 60, 5).then(300, 15).help("How long players have to choose a loadout.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.LOADOUT && s.loadout.equals(Settings.PLAYERS_CHOOSE)),
			number("randomItems", "Items each", Unit.PLAIN, null, 1, 36, 1).help("How many random stacks everyone gets.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.RANDOM),
			toggle("sameLoot", "Same loot for all", "On: everyone gets the same random items. Off: pure luck.").when(s -> s.usesItems() && s.gatherMode == Settings.GatherMode.RANDOM),
			toggle("passItOn", "Swap what everyone picked", "When gathering ends, everyone gets the bag of someone else. Pick well, or pick badly on purpose.").when(Settings::gathering),
			choice("starterGear", "Starter gear", Settings.StarterGear.values()).when(Settings::usesItems),
			items("starterItems", "Starter gear").help("What everyone gets when the fight starts.").when(s -> s.usesItems() && s.starterGear == Settings.StarterGear.CUSTOM)),
		house("What players can't take",
			note("Marked items are the only ones allowed.").when(s -> s.listMode == Settings.ListMode.ONLY_ALLOW),
			new Special("items", s -> s.listMode == Settings.ListMode.BAN ? "Banned items" : "Allowed items"),
			toggle("noEnchantments", "No enchantments", "Removes enchantments from everything players take."),
			SAME_ITEM)));

	private static final Page EXTRAS = new Page("Extras", "firework_rocket", "Twists, heroes, surprises and rewards. All off until you want them.", List.of(
		section("Twists", twists()),
		section("Heroes",
			note("Heroes don't go with this goal.").when(s -> !Heroes.fits(s.goal)),
			choice("heroes", "Heroes", Settings.Heroes.values()).wide().when(s -> Heroes.fits(s.goal))),
		section("Cards between rounds",
			note("Cards come between the rounds of a match. On the Goal page, choose more than one round.").when(s -> !rounds(s)),
			choice("cards", "Cards between rounds", Settings.Cards.values()).when(Options::rounds)),
		section("Surprises in the fight",
			note("Nothing sudden happens with this goal.").when(s -> !Events.fits(s.goal)),
			choice("chaos", "Who decides", Settings.Chaos.values()).when(s -> Events.fits(s.goal)),
			number("chaosSeconds", "One every", Unit.SECONDS, null, 20, 180, 5).then(600, 30).help("From one to the next. The crowd gets 12 seconds to choose.").when(s -> Events.fits(s.goal) && s.chaos != Settings.Chaos.OFF)),
		section("Supply drops",
			number("lootChests", "Loot chests on the map", Unit.PLAIN, "None", 0, 30, 1).then(60, 5).help("Chests with weapons, armor and food, all over the map from the start. The best ones are near the middle."),
			number("lootRefill", "Filled again after", Unit.MINUTES, "Never", 0, 10, 1).help("They all get new loot at once, and everyone hears it.").when(s -> s.lootChests > 0),
			number("supplyMinutes", "Supply drops every", Unit.MINUTES, "Off", 0, 30, 1).help("A chest appears. Good for getting people to meet."),
			new Choice<>("supplyAnywhere", s -> "Drops land", List.of(false, true), v -> v ? "Anywhere" : "In the middle", v -> "Chat tells everyone the exact spot.").when(s -> s.supplyMinutes > 0),
			choice("supplyLoot", "Drops have", Settings.SupplyLoot.values()).when(s -> s.supplyMinutes > 0),
			number("supplyCount", "Items in a drop", Unit.PLAIN, null, 1, 27, 1).when(s -> s.supplyMinutes > 0 && s.supplyLoot != Settings.SupplyLoot.PICKED),
			items("supplyItems", "In every drop").help("Exactly these, every time.").when(s -> s.supplyMinutes > 0 && s.supplyLoot == Settings.SupplyLoot.PICKED)),
		section("Reward for a kill",
			choice("healing", "Heal", Healing.values()),
			number("healOnKill", "Heals", Unit.HEARTS, null, 1, 40, 1).then(200, 10).when(s -> s.healing == Healing.SOME),
			choice("killItem", "Gives", KillItem.values()),
			items("killItems", "Reward").help("What a kill gives.").when(s -> s.killItem.picked()),
			choice("killEffect", "Boost", KillEffect.values()).help("A short effect for whoever gets the kill."),
			number("killEffectSeconds", "Boost lasts", Unit.SECONDS, null, 1, 60, 1).then(600, 30).when(s -> s.killEffect != KillEffect.NONE),
			number("killEffectLevel", "Boost level", Unit.PLAIN, null, 1, 10, 1).when(s -> s.killEffect != KillEffect.NONE && s.killEffect != KillEffect.INVISIBILITY),
			number("killEvery", "Reward after kills", Unit.PLAIN, null, 1, 20, 1).help("1 means every kill gets the reward, 3 means every third kill.").when(Options::rewards),
			toggle("trophies", "Drop heads", "Killed players drop their head, as a trophy.")),
		section("Bounties",
			toggle("bounty", "Bounties", "Whoever kills someone on a streak gets paid."),
			number("bountyStreak", "After a streak of", Unit.PLAIN, null, 1, 20, 1).then(50, 5).help("How many kills without dying put a bounty on you.").when(s -> s.bounty),
			items("bountyItems", "Pays").help("What claiming a bounty gives.").when(s -> s.bounty),
			toggle("bountyGrows", "Pays more each kill", "Every kill past that streak adds the same items again.").when(s -> s.bounty),
			toggle("bountyOutline", "Outline them", "Whoever has a bounty on them can be seen through walls.").when(s -> s.bounty))));

	private static final Page PLAYERS = new Page("Players", "player_head", "Who plays, on which team, and with how many hearts.", List.of(
		house("Who's playing",
			new Special("players", "Who's playing"),
			toggle("lateJoin", "Join halfway", "Someone who joins or comes back during a round can play right away, with the same gear as someone else.").when(Settings::endless),
			number("rejoinSeconds", "Keep their place", Unit.SECONDS, "No", 0, 60, 5).then(600, 30).help("When someone loses their connection, they can come back within this time and carry on where they were. Leaving in the middle of a fight still gives the kill away."),
			toggle("showWatchers", "Heads of whoever watches", "Whoever watches, or is out, floats around as their own head, and everyone can see it. Nobody can touch, hit or bump into them.")),
		section("Teams",
			note("This goal makes its own sides.").when(s -> s.goal.noTeams()),
			new Choice<>("teams", s -> "Teams", TEAMS, n -> n == 0 ? "Off" : n + " teams", n -> TEAMS_HELP).when(s -> !s.goal.noTeams() && s.goal != Goal.BEDWARS),
			note("This goal needs teams, so there will be two.").when(s -> s.goal.needsTeams() && s.teams == 0 && s.goal != Goal.BEDWARS),
			toggle("friendlyFire", "Friendly fire", "Whether teammates can hurt each other.").when(s -> s.teamCount() > 0),
			toggle("teamChatDefault", "Team chat by default", "What you type in chat goes to your team. Start with ! to talk to everyone.").when(s -> s.teamCount() > 0),
			toggle("teamTitles", "Teams have names", "Like the Red Rascals and the Blue Biscuits. A team can choose its own with /mp teamname. Off: just the colors.").when(s -> s.teamCount() > 0 && s.goal != Goal.BEDWARS),
			toggle("pickTeams", "Everyone picks a team", "With /mp team, or on their own page. The teams still stay the same size.").when(s -> s.teamCount() > 0),
			toggle("fairTeams", "Fair teams", "Whoever wins most is spread over the teams, so no team stacks the best players. Choices above still count.").when(s -> s.teamCount() > 0),
			toggle("newTeams", "New teams each round", "On: teams are mixed every round and everyone scores for themselves. Off: teams stay together and score together.").when(s -> s.teamCount() > 0 && s.matchMode != MatchMode.SINGLE)),
		section("Health",
			number("hearts", "Hearts", Unit.PLAIN, null, 1, 40, 1).then(200, 10).help("Everyone's maximum health. Normal is 10."),
			number("goldenHearts", "Golden hearts", Unit.HEARTS, "None", 0, 20, 2).help("On top of everyone's health, at the start of every life. They don't heal back.")),
		house("Help for weaker players",
			toggle("useHandicaps", "Handicaps", "Give weaker players more hearts, or strong ones fewer."),
			toggle("useDamageHandicaps", "Damage handicaps", "Make someone's melee hits stronger or weaker."),
			new Special("handicaps", "Handicaps for each player").when(s -> s.useHandicaps || s.useDamageHandicaps)),
		new Section("Records in this world", List.of(new Special("records", "Records in this world")), true)));

	private static final Page RULES = new Page("Rules", "iron_sword", "How fighting works, and what keeps a round moving.", List.of(
		section("Fighting",
			toggle("pvp", "PvP", "Whether players can hurt each other at all."),
			choice("combat", "Fighting", Settings.Pvp.values()).wide(),
			toggle("noCooldown", "No hit cooldown", "Every hit is at full strength, however fast you click. 1.8.9 fighting always has this.").when(s -> !s.oldCombat()),
			number("meleePercent", "Hits do", Unit.PERCENT, null, 10, 200, 10).then(500, 50).help("How hard swords, axes and fists hit. 100% is normal."),
			number("arrowPercent", "Arrows do", Unit.PERCENT, null, 10, 200, 10).then(500, 50).help("How hard bows and crossbows hit. 100% is normal."),
			choice("knockback", "Knockback", Settings.Knockback.values()),
			new Number("reachMore", s -> "Reach", Unit.PLAIN, "Normal", -10, 30, 5).then(60, 10).texts(v -> v == 0 ? "Normal" : (v > 0 ? "+" : "") + v / 10.0 + " blocks").help("How far away you can hit someone, on top of the usual 3 blocks."),
			toggle("headshots", "Headshots", "An arrow to the head does half more, with a sound for whoever shot it."),
			toggle("shields", "Shields", "Off: shields don't block anything.").when(s -> !s.oldCombat()),
			toggle("totems", "Totems", "Off: a totem of undying doesn't save anyone."),
			number("pearlSeconds", "Between ender pearls", Unit.SECONDS, "Normal", 0, 30, 1).then(120, 10).help("How long before someone can throw the next one."),
			number("appleSeconds", "Between golden apples", Unit.SECONDS, "Normal", 0, 30, 1).then(120, 10).help("How long before someone can eat the next one.")),
		section("Building",
			toggle("building", "Build and break", "Off means nobody can place or break blocks while fighting.")),
		section("Staying alive",
			toggle("naturalRegen", "Natural healing", "Heal by having a full food bar."),
			toggle("hunger", "Hunger", "Off keeps everyone's food bar full."),
			toggle("fallDamage", "Fall damage", null),
			toggle("fireDamage", "Fire damage", "Includes lava.")),
		section("The start",
			number("countdown", "Countdown", Unit.SECONDS, null, 1, 30, 1).help("Everyone stands still while it counts down."),
			number("graceSeconds", "Grace period", Unit.SECONDS, "Off", 0, 60, 5).then(600, 15).then(1800, 60).help("Players can't hurt each other for this long after GO.")),
		section("Keep it moving",
			choice("reveal", "Outline players", Settings.Reveal.values()),
			toggle("tracker", "Tracker compass", "Everyone gets a compass that points at the nearest enemy. Hold it to see who it is and how far."),
			number("flashSeconds", "Flash every", Unit.SECONDS, null, 10, 120, 5).then(600, 30).when(s -> s.reveal == Settings.Reveal.FLASHING),
			number("flashCount", "Flashes each time", Unit.PLAIN, null, 1, 10, 1).when(s -> s.reveal == Settings.Reveal.FLASHING),
			number("borderMinutes", "Shrinking border", Unit.MINUTES, "Off", 0, 30, 1).then(180, 5).help("The world border closes in over this long, forcing everyone together."),
			number("borderSize", "Shrinks to", Unit.BLOCKS, null, 2, 60, 2).then(500, 20).help("How wide the last bit of ground is.").when(s -> s.borderMinutes > 0),
			number("borderDelay", "Starts after", Unit.MINUTES, "Right away", 0, 30, 1).then(120, 5).when(s -> s.borderMinutes > 0))));

	private static final Page WORLD = new Page("World", "clock", "Time, weather, monsters, and what happens to your world.", List.of(
		section("Time and weather",
			choice("time", "Time", Settings.Time.values()),
			choice("weather", "Weather", Settings.Weather.values())),
		section("Mobs",
			number("maxMobs", "Most mobs at once", Unit.PLAIN, "None", 0, 300, 5).then(Settings.NO_MOB_LIMIT, 1).top("No limit").help("Extra mobs disappear during the round. Pets and named mobs are always left alone, and Reset brings the rest back.").wide(),
			toggle("hostileMobs", "Hostile mobs", "Zombies, creepers and friends."),
			toggle("passiveMobs", "Peaceful mobs", "Cows, villagers, fish and so on."),
			choice("difficulty", "Difficulty", Settings.Difficulty.values()),
			toggle("mobGriefing", "Mobs break blocks", "Creeper holes, endermen moving blocks and so on.")),
		section("Monster waves",
			number("waveMinutes", "A wave every", Unit.MINUTES, "Off", 0, 30, 1).help("Groups of monsters attack, and every wave is bigger. Counts towards the mob limit.").when(Options::canHaveWaves),
			number("waveSize", "First wave", Unit.PLAIN, null, 1, 30, 1).then(100, 5).help("How many monsters.").when(s -> waves(s) && s.goal != Goal.SIEGE),
			number("waveGrowth", "More every wave", Unit.PLAIN, "No", 0, 20, 1).then(50, 5).when(s -> waves(s) && s.goal != Goal.SIEGE),
			choice("waveMonsters", "Monsters", Settings.Monsters.values()).when(s -> waves(s) && s.goal != Goal.SIEGE)),
		section("Blocks",
			toggle("fireSpread", "Fire spreads", null),
			toggle("tntExplodes", "TNT explodes", null)),
		house("Putting things back",
			toggle("cleanBeforeFight", "Undo building", "Removes anything placed, broken or dropped while gathering before the fight starts.").when(Settings::gathering),
			toggle("autoReset", "Reset between rounds", "Puts the world back by itself when you press Go again."),
			number("tidySeconds", "Put it back after", Unit.SECONDS, "Off", 0, 60, 5).then(600, 30).help("Once a game is over, the world goes back by itself after this long. Chat has a button to keep it as it is."),
			toggle("returnItems", "Give old items back", "Reset hands everyone the inventory and XP they had before the first round."))));

	/** The same whatever you play. */
	private static final Page DISPLAY = new Page("Display", "painting", "What everyone sees and hears. Stays the same whatever you play.", List.of(
		house("Fun with friends",
			toggle("bets", "Bets", "Before the fight, everyone can guess who wins, by clicking a name in chat or with /bet. Who guessed right gets a shout-out."),
			toggle("shoutOuts", "Shout-outs", "First blood, revenge kills, double and triple kills, and the best streak of the round in chat."),
			toggle("highlights", "Play of the game", "After a round, everyone sees its best moment again, in slow motion and from the best side. Sneak to skip it."),
			toggle("flyover", "Flight around the map", "Before a round, everyone sees the map from above while it's being built, and then swoops down to where they start."),
			toggle("rematch", "Rematch vote", "After a round, everyone gets a Play again button in chat. Once everyone who plays has clicked it, the same game starts again."),
			toggle("cheers", "Cheers and tomatoes", "Whoever watches can cheer for someone or throw a tomato at them, with /cheer and /tomato. Neither does anything to them."),
			toggle("breakSnow", "Snowballs in the break", "Between two rounds of a match, everyone is back on the ground, and every swing throws a snowball. They don't hurt, and nobody needs to have any."),
			toggle("gravestones", "Gravestones", "A small stone with a few last words where someone went down, for a minute and a half."),
			toggle("quietWatchers", "Watchers talk among themselves", "During a fight, what players who are out type only reaches others who are out or watching, so nobody gives away where someone hides.")),
		house("After a round or a match",
			choice("roundSummary", "Round summary", Settings.Summary.values()),
			choice("matchSummary", "Match summary", Settings.Summary.values()),
			new Special("summary", "What the summaries show").when(s -> s.roundSummary != Settings.Summary.OFF || s.matchSummary != Settings.Summary.OFF),
			number("summarySeconds", "Closes by itself after", Unit.SECONDS, "Never", 0, 60, 5).then(180, 15).help("Only when it opened by itself. It stays open for whoever clicks something on it.").when(s -> s.roundSummary == Settings.Summary.OPEN || s.matchSummary == Settings.Summary.OPEN),
			number("summaryAwards", "Awards", Unit.PLAIN, "None", 0, 16, 1).help("The most there are after a round or a match, such as most kills or the furthest shot.").when(s -> s.roundParts.contains(Recap.Part.AWARDS) || s.matchParts.contains(Recap.Part.AWARDS)),
			toggle("awardForAll", "Everyone gets an award", "Nobody goes home with nothing.").when(s -> s.summaryAwards > 0),
			toggle("sillyAwards", "Silly awards too", "Such as Peace lover, Magnet and Their own worst enemy.").when(s -> s.summaryAwards > 0),
			toggle("resultsInChat", "Results in chat", "Everyone's kills and damage, and the round's highlights, as a few lines in chat. Off: only who won.")),
		house("On screen",
			toggle("scoreboard", "Scoreboard", "Shows score, lives and kills at the side of everyone's screen."),
			toggle("boardTeams", "Team lines", "With teams, each team gets a line with its total, and its players under it.").when(s -> s.scoreboard),
			toggle("boardPlaces", "Number the places", "1., 2., 3. in front of the names, when everyone plays for themselves.").when(s -> s.scoreboard),
			toggle("boardStreaks", "Show streaks", "A lightning sign and the number for whoever has 3 or more kills in a row.").when(s -> s.scoreboard),
			toggle("boardNext", "Show what's next", "A countdown to the next supply drop, full chests, monsters, the border or sudden death. It's in Tab too.").when(s -> s.scoreboard),
			toggle("boardDeaths", "Show deaths", "How often everyone died, next to their kills.").when(s -> s.scoreboard),
			toggle("showHealth", "Show health", "Everyone's health under their name, and in the list of players when you hold Tab."),
			toggle("tabInfo", "Round info in Tab", "Holding Tab shows the goal, the map, the time, how many are still in, and how you're doing."),
			toggle("locatorBar", "Locator bar", "Shows where other players are above the hotbar."),
			toggle("lightning", "Lightning on death", "Harmless lightning strikes where someone dies."),
			toggle("fireworks", "Fireworks for winners", "They can't hurt anyone.")),
		house("Hints and help",
			toggle("headsUp", "Heads-up", "A word before the border closes, monsters come, supplies drop, and when 1 minute or 30 seconds are left."),
			toggle("pointTheWay", "Point the way", "When only 2 or 3 are left and nobody has been hurt for 45 seconds, everyone sees which way the nearest enemy is."),
			toggle("heartbeat", "Low health warning", "A soft heartbeat when you're down to 3 hearts, only you hear it."),
			toggle("glowDrops", "Find dropped items", "What someone drops when they die glows for 30 seconds, so it's easy to find."),
			toggle("autoArmor", "Put armor on by itself", "Armor you pick up goes on right away when that slot is empty."),
			toggle("hitInfo", "Hit info", "After a hit, the attacker sees how much it did and how many hearts are left."),
			toggle("hitSound", "Hit sound", "A soft tick when your sword or fist lands a hit, only you hear it. Bows already ding."),
			toggle("watcherNightVision", "Night vision for watchers", "Whoever is out or watching can see in the dark, and is brought back if they fly too far off."),
			toggle("followKiller", "Watch who got you", "Once you're out, you see through the eyes of whoever got you for a moment. Sneak to fly free."),
			toggle("explainGoal", "Explain the goal", "The first time a goal is played, everyone gets one line on how it works. /matchpoint how shows it again."),
			toggle("tips", "A tip each round", "One short tip in chat before each round, about something handy that's easy to miss."),
			toggle("bigMoments", "Big moments", "A title for the final two, and a word to whoever is the last one left on their team."),
			toggle("safeTimer", "Safe timer", "After coming back, you see how long nothing can hurt you."),
			toggle("killFeed", "Kill feed", "Who took out whom, as a short grey line in chat."),
			toggle("warnings", "Friendly warnings", "A word when your weapon or armor is about to break, your arrows run low, you're hungry, or the border is close.")),
		new Section("Keys", List.of(new Special("key", "Keys")), true)));

	/** Only for the owner. Nobody else sees it, even with the mod, and the server refuses all of it from anyone else. */
	private static final Page OWNER = new Page("Owner", "nether_star", "Only yours. Nobody else sees this page.", List.of(
		new Section("Players", List.of(new Special("powers", "Players and powers")), true),
		house("Friends",
			toggle("friendsMenu", "Friends' menu", "Friends get a menu that looks like this panel, also without the mod. They open it with /matchpoint, the Quick Actions key (G), or K and the Esc menu button if they have the mod.").wide(),
			new Special("access", "What friends can do").when(s -> s.friendsMenu),
			choice("menuKind", "Settings", Settings.MenuKind.values()).when(s -> s.friendsMenu),
			toggle("askFirst", "Ask me first", "When a friend wants to start a game, you get a message to allow it.").when(s -> s.friendsMenu),
			toggle("startersStop", "Starters can stop", "Whoever can start games can also pause, stop and reset them.").when(s -> s.friendsMenu),
			new Special("seeMenu", "See their menu").when(s -> s.friendsMenu)),
		house("My own gear",
			new Special("gear", "My own gear")),
		house("Replays",
			new Special("replays", "Watch a replay"))));

	/** What friends can see. */
	static final List<Page> SHARED = List.of(GOAL, ITEMS, EXTRAS, PLAYERS, RULES, WORLD, DISPLAY);
	public static final List<Page> PAGES = List.of(GOAL, ITEMS, EXTRAS, PLAYERS, RULES, WORLD, DISPLAY, OWNER);

	/** Where a page is in the list, by its name. */
	public static int page(String title) {
		for (int i = 0; i < PAGES.size(); i++) if (PAGES.get(i).title().equals(title)) return i;
		throw new IllegalArgumentException(title);
	}

	private static java.util.Set<String> gameKeys;

	/** The fields that belong to a game. The rest, such as who plays and what's on screen, stays whatever you play. */
	static java.util.Set<String> gameKeys() {
		if (gameKeys != null) return gameKeys;
		java.util.Set<String> keys = new java.util.LinkedHashSet<>();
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
	static List<Option> all() {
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
