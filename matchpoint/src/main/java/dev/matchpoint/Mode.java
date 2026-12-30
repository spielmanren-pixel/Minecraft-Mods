package dev.matchpoint;

import com.google.gson.JsonObject;
import dev.matchpoint.Settings.Goal;
import java.util.ArrayList;
import java.util.List;

/**
 * A way to play, to pick on the first page. It only decides what you play for: everything else stays the way you had
 * it. What someone puts together with it, they keep as a preset of their own, see {@link Presets}.
 *
 * @param line  what it is, in a few words
 * @param least how many players it needs to be any good
 * @param tune  the settings that matter most for it, shown right under it. Everything else is one step further
 */
public record Mode(Goal goal, String line, String icon, int least, List<String> tune) {
	private static final List<String> SURROUNDINGS = List.of("map", "teams", "gatherMode", "gatherSeconds", "itemSlots", "loadout", "randomItems", "starterGear", "heroes", "combat", "matchMode", "matchTarget", "twists");

	private static Mode of(Goal goal, String line, String icon, int least, String... first) {
		List<String> all = new ArrayList<>(List.of(first));
		for (String key : SURROUNDINGS) if (!all.contains(key)) all.add(key);
		return new Mode(goal, line, icon, least, List.copyOf(all));
	}

	/** One that has its own gear and often its own place, so there's less to choose. */
	private static Mode small(Goal goal, String line, String icon, int least, String... first) {
		List<String> all = new ArrayList<>(List.of(first));
		for (String key : List.of("matchMode", "matchTarget", "twists")) if (!all.contains(key)) all.add(key);
		return new Mode(goal, line, icon, least, List.copyOf(all));
	}

	public static final List<Mode> ALL = List.of(
		of(Goal.LAST_STANDING, "Out of lives is out. Be the last one left", "iron_sword", 2, "map", "lives", "teams", "gatherMode", "gatherSeconds", "itemSlots", "loadout", "randomItems", "starterGear", "matchMode", "matchTarget", "secondChance", "passItOn", "lootChests", "borderMinutes", "heroes", "combat"),
		of(Goal.MOST_KILLS, "You keep coming back. Most kills wins", "diamond_sword", 2, "map", "killTarget", "fightMinutes"),
		of(Goal.ONE_SHOT, "One arrow, one kill", "arrow", 2, "shotTarget", "map", "teams", "fightMinutes"),
		of(Goal.ARMS_RACE, "Every kill gives you a worse weapon", "wooden_sword", 2, "weapons", "killsPerWeapon", "armsArmor", "map"),
		of(Goal.JUGGERNAUT, "One giant against everybody", "netherite_chestplate", 3, "hillSeconds", "juggernautHearts", "juggernautDamage", "juggernautSize", "map", "fightMinutes"),
		of(Goal.ASSASSINS, "A secret target, and someone after you", "compass", 3, "assassinTarget", "map", "fightMinutes"),

		small(Goal.BEDWARS, "Guard your bed, buy gear, break theirs", "red_bed", 2, "bedLineup", "bedTheme", "combat", "bedSpeed", "bedPace", "bedStart", "bedCover", "bedDistance", "bedRespawn", "bedSale", "bedBridges"),
		of(Goal.FLAG, "Grab theirs, bring it home", "red_banner", 2, "flagTarget", "flagGround", "flagHome", "map", "teams", "fightMinutes"),
		of(Goal.HILL, "Hold the ring in the middle", "golden_helmet", 2, "hillSeconds", "hillRadius", "hillMoveSeconds", "map", "teams", "fightMinutes"),
		of(Goal.ZONES, "Take them, keep them", "beacon", 2, "zoneTarget", "zoneRadius", "map", "teams", "fightMinutes"),
		of(Goal.KINGS, "Lose yours and nobody comes back", "totem_of_undying", 4, "kingHearts", "map", "teams", "fightMinutes"),
		of(Goal.GEMS, "Carry enough of them and don't die", "emerald", 2, "gemTarget", "gemSeconds", "map", "teams", "fightMinutes"),

		small(Goal.SMASH, "Every hit throws you further", "mace", 2, "lives", "teams"),
		small(Goal.SPLEEF, "Dig the floor out from under them", "diamond_shovel", 2, "floors"),
		small(Goal.SUMO, "Push everyone off the ring", "slime_ball", 2, "lives"),
		small(Goal.CRUMBLE, "Never stop running", "sand", 2, "floors"),
		small(Goal.COLORS, "Get to the right color in time", "pink_wool", 2, "colorSeconds"),
		small(Goal.PAINT, "Cover the floor in your color", "brush", 2, "teams", "fightMinutes"),
		of(Goal.RISING, "Climb, build and don't look down", "lava_bucket", 2, "lavaSeconds", "map"),
		small(Goal.HOT_POTATO, "Pass it on before it blows up", "baked_potato", 3, "fuseSeconds", "potatoSpeed", "map"),
		small(Goal.BUILD, "Build it, then judge each other", "bricks", 2, "fightMinutes"),

		small(Goal.MYSTERY, "One of you did it", "spyglass", 3, "hunters", "goldForBow", "map", "fightMinutes"),
		small(Goal.DISGUISE, "Hide as a block. Hold still", "barrel", 3, "hideSeconds", "hunters", "map", "fightMinutes"),
		of(Goal.INFECTION, "Get caught and you join them", "zombie_head", 3, "firstInfected", "infectedSpeed", "map", "fightMinutes"),
		small(Goal.FREEZE, "Thaw your friends before it's too late", "blue_ice", 3, "hunters", "map", "fightMinutes"),

		of(Goal.BOSS, "All of you against one giant", "wither_skeleton_skull", 1, "boss", "bossHealth", "lives", "map"),
		of(Goal.SIEGE, "Wave after wave. How long can you last?", "creeper_head", 1, "siegeWaves", "siegeBreak", "waveSize", "waveGrowth", "waveMonsters", "lives", "map"),
		of(Goal.RANDOM, "A different game every round", "ender_eye", 2, "matchMode", "matchTarget", "randomTwists", "map"));

	/** What they're grouped by on the first page. The last one, a surprise, has a button of its own. */
	public static final List<Goal.Kind> GROUPS = List.of(Goal.Kind.FIGHTS, Goal.Kind.TAKE, Goal.Kind.PARTY, Goal.Kind.SECRETS, Goal.Kind.TOGETHER);

	public static String about(Goal.Kind kind) {
		return switch (kind) {
			case FIGHTS -> "Last one standing, in all kinds of ways.";
			case TAKE -> "Bases, beds, flags and kings. Good with teams.";
			case PARTY -> "Quick, silly and easy to explain.";
			case SECRETS -> "Someone isn't who you think.";
			case TOGETHER -> "You against the monsters. Also good on your own.";
			case ANY -> "Whatever comes up.";
		};
	}

	public static Mode of(Goal goal) {
		for (Mode mode : ALL) if (mode.goal == goal) return mode;
		throw new IllegalStateException("Nothing about " + goal);
	}

	public static List<Mode> in(Goal.Kind kind) {
		return ALL.stream().filter(m -> m.goal.kind == kind).toList();
	}

	public String label() {
		return goal.label;
	}

	public String icon() {
		return icon;
	}

	/** Its most important settings, as far as they do something now. */
	public List<Options.Option> options(Settings s) {
		List<Options.Option> shown = new ArrayList<>();
		for (String k : tune) for (Options.Option o : Options.all()) if (o.key.equals(k) && o.shown(s) && !shown.contains(o)) shown.add(o);
		return shown;
	}

	/** How many players it takes, in a few words. */
	public String players() {
		return least <= 1 ? "Any number of players" : least + " or more players";
	}

	/** The same settings, played this way. It isn't the preset it came from any more. */
	public static Settings pick(Settings now, Goal goal) {
		if (now.goal == goal) return now;
		Settings s = now.copy();
		s.loadouts = now.loadouts;
		s.goal = goal;
		s.preset = "";
		return s.clamp();
	}

	private static JsonObject tree(Settings s) {
		return Settings.GSON.fromJson(s.toJson(), JsonObject.class);
	}

	/** Everything about the game is back to how it starts. Who plays, what's banned and what's on screen stays. */
	public static Settings fresh(Settings now) {
		JsonObject all = tree(now), fresh = tree(new Settings());
		for (String k : Options.gameKeys()) {
			all.remove(k);
			if (fresh.has(k)) all.add(k, fresh.get(k));
		}
		Settings s = Settings.fromJson(all.toString());
		s.loadouts = now.loadouts;
		s.preset = "";
		return s.clamp();
	}
}
