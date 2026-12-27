package dev.matchpoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Everything the host can choose. Saved on the host's computer and sent along when they press Go. */
public class Settings {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final int NO_MOB_LIMIT = 201;
	private static final int VERSION = 2;

	public enum GatherMode {
		TIMER("Timer"), ITEM_LIMIT("Item limit"), LOADOUT("Loadouts"), KIT("Copy my kit"), RANDOM("Random loot");

		public final String label;

		GatherMode(String label) {
			this.label = label;
		}

		/** Players choose their own items, so the item list and limits matter. */
		public boolean picking() {
			return this == TIMER || this == ITEM_LIMIT;
		}
	}

	/** How a round is won. */
	public enum Goal {
		LAST_STANDING("Last one standing", "Run out of lives and you're out. The last player or team left wins."),
		MOST_KILLS("Most kills", "You keep coming back. Most kills when time runs out wins."),
		HILL("King of the hill", "You keep coming back. Hold the ring in the middle, alone or with your team, for long enough."),
		JUGGERNAUT("Juggernaut", "One player is huge, strong and always outlined. Kill them to take over. Be the juggernaut for long enough to win."),
		ARMS_RACE("Arms race", "Everyone starts with the same weapon. Each kill gives you the next, worse one. Get a kill with the last one to win."),
		INFECTION("Infection", "Someone starts infected. Whoever dies joins them. Survive until time runs out, or be the last to turn.");

		public final String label;
		public final String description;

		Goal(String label, String description) {
			this.label = label;
			this.description = description;
		}

		/** Won by collecting seconds. */
		public boolean timed() {
			return this == HILL || this == JUGGERNAUT;
		}

		/** Would never end without a time limit. */
		public boolean needsTimeLimit() {
			return this == MOST_KILLS || this == INFECTION;
		}

		/** The goal decides what you carry when you come back. */
		public boolean ownGear() {
			return this == ARMS_RACE || this == INFECTION;
		}
	}

	public enum MatchMode {
		SINGLE("Just one round"), ROUNDS("Set number of rounds"), FIRST_TO("First to a score");

		public final String label;

		MatchMode(String label) {
			this.label = label;
		}
	}

	/** What decides a match. */
	public enum WinBy {
		WINS("Rounds won", "Each round won counts as one."),
		KILLS("Most kills", "Kills from all rounds added up."),
		POINTS("Points", "3 for winning a round, 2 for second, 1 for third, and 1 for every kill."),
		SURVIVAL("Longest alive", "Time spent alive in all rounds added up. Good for careful players."),
		DAMAGE("Most damage", "Damage done to other players, added up. Rewards fighting, not hiding.");

		public final String label;
		public final String description;

		WinBy(String label, String description) {
			this.label = label;
			this.description = description;
		}
	}

	/** What happens to your items when you die with lives left. */
	public enum AfterDying {
		REFILL("Fresh gear"), KEEP("Keep items"), DROP("Lose items");

		public final String label;

		AfterDying(String label) {
			this.label = label;
		}
	}

	/** Something handed out for every kill. */
	public enum KillItem {
		NONE("Nothing"), GOLDEN_APPLE("Golden apple"), ARROWS("16 arrows"), RANDOM("Random item");

		public final String label;

		KillItem(String label) {
			this.label = label;
		}
	}

	public enum StarterGear {
		NONE("Nothing"), FOOD("Food"), IRON("Iron set"), DIAMOND("Diamond set");

		public final String label;

		StarterGear(String label) {
			this.label = label;
		}
	}

	public enum ListMode { BAN, ONLY_ALLOW }

	public enum Difficulty { PEACEFUL, EASY, NORMAL, HARD }

	public enum Time { KEEP, DAY, NIGHT, CYCLE }

	public enum Weather { KEEP, CLEAR, RAIN, THUNDER }

	public enum MapSize {
		AUTO("Auto", 40), SMALL("Small", 24), MEDIUM("Medium", 40), LARGE("Large", 64);

		public final String label;
		/** Blocks from the middle to the wall. */
		public final int radius;

		MapSize(String label, int radius) {
			this.label = label;
			this.radius = radius;
		}

		/** Keeps players close enough to find each other. */
		static MapSize fitting(int players) {
			return players <= 3 ? SMALL : players <= 7 ? MEDIUM : LARGE;
		}
	}

	/** When players are outlined through walls. */
	public enum Reveal {
		NEVER("Never"), FLASHING("Flashing"), LAST_TWO("Last two"), LEADER("The leader"), ALWAYS("Always");

		public final String label;

		Reveal(String label) {
			this.label = label;
		}
	}

	// Round
	/** 0 for settings saved before version 1.2. See {@link #update}. */
	public int version = 0;
	public MatchMode matchMode = MatchMode.SINGLE;
	/** The number of rounds, or the score to reach. */
	public int matchTarget = 3;
	public WinBy winBy = WinBy.WINS;
	public int breakSeconds = 10;
	/** Extra hearts for whoever has won fewer rounds. */
	public boolean underdog = false;
	public GatherMode gatherMode = GatherMode.TIMER;
	public int gatherSeconds = 180;
	public int itemSlots = 9;
	/** Item limit mode only. 0 means wait until everyone is ready. */
	public int limitSeconds = 0;
	public int randomItems = 12;
	public boolean sameLoot = true;
	/** Special values for {@link #loadout}. */
	public static final String RANDOM_LOADOUT = "random", PLAYERS_CHOOSE = "choose";
	/** The loadout everyone gets, unless they have their own in {@link #loadoutPicks}. */
	public String loadout = "";
	/** Player id to loadout id. */
	public Map<String, String> loadoutPicks = new LinkedHashMap<>();
	/** Filled in when a round starts. The host's computer keeps the real collection. */
	public List<Loadout> loadouts = new ArrayList<>();
	public boolean cleanBeforeFight = true;
	public boolean autoReset = true;
	public boolean returnItems = true;

	// Items
	public ListMode listMode = ListMode.BAN;
	public Set<String> items = new TreeSet<>(ItemGroups.OPERATOR_ITEMS);
	public boolean noEnchantments = false;
	/** Most slots one kind of item may fill. 0 means no limit. */
	public int maxSameItem = 0;

	// Fight
	public Goal goal = Goal.LAST_STANDING;
	public int hillSeconds = 60;
	/** How many weapons there are in an arms race. */
	public int weapons = 8;
	/** Seconds you watch before coming back. */
	public int respawnSeconds = 0;
	/** Instead of judging when time is up, close the border in on everyone. */
	public boolean suddenDeath = true;
	public Twist twist = Twist.NONE;
	/** Off means nobody can place or break blocks while fighting. */
	public boolean building = true;
	public AfterDying afterDying = AfterDying.REFILL;
	public StarterGear starterGear = StarterGear.FOOD;
	/** Mix the teams again every round of a match. */
	public boolean newTeams = false;
	public ArenaMap map = ArenaMap.MY_WORLD;
	public MapSize mapSize = MapSize.AUTO;
	public int spacing = 24;
	public int fightMinutes = 0;
	public int lives = 1;
	public int teams = 0;
	public boolean friendlyFire = false;
	public int graceSeconds = 0;
	public int hearts = 10;
	public int borderMinutes = 0;
	/** How small the shrinking border gets, in blocks. */
	public int borderSize = 10;
	public Reveal reveal = Reveal.NEVER;
	/** Everyone gets a compass that points at the nearest enemy. */
	public boolean tracker = false;
	/** Hearts given back for a kill. */
	public int healOnKill = 0;
	public KillItem killItem = KillItem.NONE;
	/** Minutes between chests in the middle. 0 means none. */
	public int supplyMinutes = 0;
	public boolean supplyAnywhere = false;
	/** Killing someone on a streak pays extra. */
	public boolean bounty = false;
	/** Killed players drop their head. */
	public boolean trophies = false;
	public boolean fireworks = true;
	/** Player id to extra hearts, or fewer when negative. */
	public Map<String, Integer> handicaps = new LinkedHashMap<>();
	/** Player id to team number. Everyone else is spread evenly. */
	public Map<String, Integer> teamPicks = new LinkedHashMap<>();

	// Rules
	public boolean pvp = true;
	/** Hits are always at full strength, like in old versions of the game. */
	public boolean noCooldown = false;
	public boolean showHealth = false;
	public boolean lightning = false;
	public boolean naturalRegen = true;
	public boolean hunger = true;
	public boolean fallDamage = true;
	public boolean fireDamage = true;
	public boolean fireSpread = true;
	public boolean tntExplodes = true;
	public boolean locatorBar = true;
	public boolean scoreboard = true;
	public Difficulty difficulty = Difficulty.NORMAL;
	public Time time = Time.DAY;
	public Weather weather = Weather.CLEAR;

	// Mobs
	public int maxMobs = 70;
	public boolean hostileMobs = true;
	public boolean passiveMobs = true;
	public boolean mobGriefing = true;
	/** Minutes between waves of monsters. 0 means none. */
	public int waveMinutes = 0;

	/** Player ids that watch instead of playing. */
	public Set<String> spectators = new LinkedHashSet<>();

	public String toJson() {
		version = VERSION;
		return GSON.toJson(this);
	}

	/** Reads settings, falling back to defaults for anything missing or broken. */
	public static Settings fromJson(String json) {
		Settings settings = null;
		try {
			JsonObject object = GSON.fromJson(json, JsonObject.class);
			settings = GSON.fromJson(object, Settings.class);
			if (settings != null && settings.version < VERSION) settings.update(object);
		} catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
			Matchpoint.LOGGER.warn("Could not read Matchpoint settings, using defaults", e);
		}
		return (settings == null ? new Settings() : settings).clamp();
	}

	/** Carries over choices from older versions that are stored differently now. */
	private void update(JsonObject old) {
		if (old.has("winsNeeded") && old.get("winsNeeded").getAsInt() > 1) {
			matchMode = MatchMode.FIRST_TO;
			matchTarget = old.get("winsNeeded").getAsInt();
		}
		if (old.has("keepInventory") && old.get("keepInventory").getAsBoolean()) afterDying = AfterDying.KEEP;
		if (old.has("starterFood") && !old.get("starterFood").getAsBoolean()) starterGear = StarterGear.NONE;
		// The Potions and Explosives buttons used to mark these as well, without saying so.
		if (items != null && listMode == ListMode.BAN) {
			if (items.contains("minecraft:lingering_potion")) items.remove("minecraft:tipped_arrow");
			if (items.contains("minecraft:tnt_minecart") && !items.contains("minecraft:zombie_spawn_egg")) items.remove("minecraft:creeper_spawn_egg");
		}
	}

	/** Forces every value into a range the game can handle. */
	public Settings clamp() {
		Settings d = null;
		if (gatherMode == null || listMode == null || difficulty == null || time == null || weather == null || items == null || spectators == null
			|| map == null || mapSize == null || reveal == null || teamPicks == null || goal == null || matchMode == null || winBy == null || twist == null
			|| afterDying == null || starterGear == null || killItem == null || loadout == null || loadoutPicks == null || loadouts == null || handicaps == null) {
			d = new Settings();
		}
		if (gatherMode == null) gatherMode = d.gatherMode;
		if (listMode == null) listMode = d.listMode;
		if (difficulty == null) difficulty = d.difficulty;
		if (time == null) time = d.time;
		if (weather == null) weather = d.weather;
		if (map == null) map = d.map;
		if (mapSize == null) mapSize = d.mapSize;
		if (goal == null) goal = d.goal;
		if (matchMode == null) matchMode = d.matchMode;
		if (winBy == null) winBy = d.winBy;
		if (twist == null) twist = d.twist;
		if (afterDying == null) afterDying = d.afterDying;
		if (killItem == null) killItem = d.killItem;
		if (starterGear == null) starterGear = d.starterGear;
		if (loadout == null) loadout = d.loadout;
		if (loadoutPicks == null) loadoutPicks = d.loadoutPicks;
		if (loadouts == null) loadouts = d.loadouts;
		if (handicaps == null) handicaps = d.handicaps;
		if (reveal == null) reveal = d.reveal;
		if (teamPicks == null) teamPicks = d.teamPicks;
		if (items == null) items = d.items;
		if (spectators == null) spectators = d.spectators;
		gatherSeconds = Math.clamp(gatherSeconds, 10, 1800);
		itemSlots = Math.clamp(itemSlots, 1, 41);
		limitSeconds = Math.clamp(limitSeconds, 0, 1800);
		randomItems = Math.clamp(randomItems, 1, 36);
		maxSameItem = Math.clamp(maxSameItem, 0, 10);
		spacing = Math.clamp(spacing, 4, 200);
		fightMinutes = Math.clamp(fightMinutes, 0, 60);
		if (goal.needsTimeLimit() && fightMinutes == 0) fightMinutes = 5;
		hillSeconds = Math.clamp(hillSeconds, 10, 600);
		matchTarget = Math.clamp(matchTarget, 2, 100);
		weapons = Math.clamp(weapons, 3, 12);
		respawnSeconds = Math.clamp(respawnSeconds, 0, 60);
		borderSize = Math.clamp(borderSize, 4, 100);
		waveMinutes = Math.clamp(waveMinutes, 0, 10);
		handicaps.values().removeIf(h -> h == null || h == 0);
		handicaps.replaceAll((id, h) -> Math.clamp(h, -5, 10));
		breakSeconds = Math.clamp(breakSeconds, 3, 60);
		healOnKill = Math.clamp(healOnKill, 0, 20);
		supplyMinutes = Math.clamp(supplyMinutes, 0, 10);
		lives = Math.clamp(lives, 1, 10);
		teams = teams < 2 ? 0 : Math.min(teams, 4);
		graceSeconds = Math.clamp(graceSeconds, 0, 300);
		hearts = Math.clamp(hearts, 1, 40);
		borderMinutes = Math.clamp(borderMinutes, 0, 30);
		maxMobs = Math.clamp(maxMobs, 0, NO_MOB_LIMIT);
		return this;
	}

	/** Nobody is ever out. You come back until the round is over. */
	public boolean endless() {
		return goal != Goal.LAST_STANDING;
	}

	/** Players bring items of their own. In an arms race the goal hands out everything. */
	public boolean usesItems() {
		return goal != Goal.ARMS_RACE;
	}

	/** Players choose their own items first. */
	public boolean gathering() {
		return usesItems() && gatherMode.picking();
	}

	/** A complete game in one click. */
	public enum Preset {
		CLASSIC("Classic", "3 minutes to gather anything you like, then last one standing."),
		QUICK("Quick", "1 minute to gather, a small arena, and 5 minutes until sudden death."),
		KIT_DUEL("Kit duel", "Everyone gets a copy of what you're carrying. No mobs. First to 3 rounds."),
		HARDCORE("Hardcore", "5 minutes to gather. No healing from food, hard mobs, night, and a shrinking border."),
		CHAOS("Chaos", "Truly random items, a random map and a random twist every round. 3 lives, supply drops."),
		KILL_RACE("Kill race", "Iron gear and 5 minutes. You keep coming back, and most kills wins."),
		HILL("King of hill", "Iron gear on Lava Bridges. Hold the middle for a minute to win."),
		TOURNAMENT("Tournament", "5 rounds on random maps. Points for placing well and for kills."),
		ARMS_RACE("Arms race", "No gathering. Every kill gives you the next weapon. First through all 8 wins."),
		INFECTION("Infection", "Iron gear in a town. Whoever dies joins the infected. Survive for 5 minutes."),
		JUGGERNAUT("Juggernaut", "Iron gear. Kill the juggernaut to become it. A minute as the juggernaut wins."),
		MIX("Mix it up", "Goal, map, twist and items all picked at random. Click again for another mix.");

		public final String label;
		public final String description;

		Preset(String label, String description) {
			this.label = label;
			this.description = description;
		}
	}

	/** A fresh set of settings for the preset. Keeps the item list, the loadouts and who does what. */
	public Settings withPreset(Preset preset) {
		Settings s = new Settings();
		s.version = VERSION;
		s.listMode = listMode;
		s.items = items;
		s.noEnchantments = noEnchantments;
		s.maxSameItem = maxSameItem;
		s.spectators = spectators;
		s.teamPicks = teamPicks;
		s.loadout = loadout;
		s.loadoutPicks = loadoutPicks;
		s.handicaps = handicaps;
		switch (preset) {
			case CLASSIC -> {
			}
			case QUICK -> {
				s.gatherSeconds = 60;
				s.map = ArenaMap.COLOSSEUM;
				s.fightMinutes = 5;
				s.reveal = Reveal.LAST_TWO;
			}
			case KIT_DUEL -> {
				s.gatherMode = GatherMode.KIT;
				s.map = ArenaMap.COLOSSEUM;
				s.matchMode = MatchMode.FIRST_TO;
				s.hostileMobs = false;
				s.passiveMobs = false;
			}
			case HARDCORE -> {
				s.gatherSeconds = 300;
				s.spacing = 40;
				s.naturalRegen = false;
				s.difficulty = Difficulty.HARD;
				s.time = Time.NIGHT;
				s.borderMinutes = 10;
				s.graceSeconds = 30;
				s.reveal = Reveal.LAST_TWO;
			}
			case CHAOS -> {
				s.gatherMode = GatherMode.RANDOM;
				s.sameLoot = false;
				s.randomItems = 27;
				s.map = ArenaMap.RANDOM;
				s.twist = Twist.RANDOM;
				s.lives = 3;
				s.supplyMinutes = 1;
			}
			case KILL_RACE -> {
				s.goal = Goal.MOST_KILLS;
				s.gatherSeconds = 30;
				s.starterGear = StarterGear.IRON;
				s.fightMinutes = 5;
				s.map = ArenaMap.CANYON;
				s.healOnKill = 5;
			}
			case HILL -> {
				s.goal = Goal.HILL;
				s.gatherSeconds = 30;
				s.starterGear = StarterGear.IRON;
				s.map = ArenaMap.LAVA_BRIDGES;
			}
			case TOURNAMENT -> {
				s.gatherSeconds = 60;
				s.map = ArenaMap.RANDOM;
				s.matchMode = MatchMode.ROUNDS;
				s.matchTarget = 5;
				s.winBy = WinBy.POINTS;
				s.fightMinutes = 5;
				s.reveal = Reveal.LAST_TWO;
				s.underdog = true;
			}
			case ARMS_RACE -> {
				s.goal = Goal.ARMS_RACE;
				s.map = ArenaMap.COLOSSEUM;
				s.building = false;
			}
			case INFECTION -> {
				s.goal = Goal.INFECTION;
				s.gatherSeconds = 30;
				s.starterGear = StarterGear.IRON;
				s.fightMinutes = 5;
				s.map = ArenaMap.TOWN;
				s.building = false;
			}
			case JUGGERNAUT -> {
				s.goal = Goal.JUGGERNAUT;
				s.gatherSeconds = 30;
				s.starterGear = StarterGear.IRON;
				s.map = ArenaMap.VOLCANO;
			}
			case MIX -> {
				java.util.Random random = new java.util.Random();
				s.goal = Goal.values()[random.nextInt(Goal.values().length)];
				s.map = ArenaMap.BUILT.get(random.nextInt(ArenaMap.BUILT.size()));
				s.twist = Twist.REAL.get(random.nextInt(Twist.REAL.size()));
				s.gatherMode = random.nextBoolean() ? GatherMode.RANDOM : GatherMode.TIMER;
				s.gatherSeconds = 60;
				s.starterGear = StarterGear.IRON;
				s.fightMinutes = 5;
			}
		}
		return s;
	}

	/** Who plays, teams and so on depend on who is here today, not on a saved setup. */
	public static void keepPeople(Settings from, Settings to) {
		to.spectators = from.spectators;
		to.teamPicks = from.teamPicks;
		to.loadoutPicks = from.loadoutPicks;
		to.handicaps = from.handicaps;
	}

	/** Splits seconds the way people say them: 45s, 3 min, 2:30. */
	public static String duration(int seconds) {
		if (seconds < 60) return seconds + "s";
		return seconds % 60 == 0 ? seconds / 60 + " min" : String.format("%d:%02d", seconds / 60, seconds % 60);
	}

}
