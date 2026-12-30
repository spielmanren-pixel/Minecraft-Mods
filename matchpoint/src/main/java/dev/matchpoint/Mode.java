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
		of(Goal.LAST_STANDING, "Be the last one alive", "iron_sword", 2, "map", "lives", "teams", "gatherMode", "gatherSeconds", "itemSlots", "loadout", "randomItems", "starterGear", "matchMode", "matchTarget", "secondChance", "passItOn", "lootChests", "borderMinutes", "heroes", "combat"),
		of(Goal.MOST_KILLS, "Most kills wins", "diamond_sword", 2, "map", "killTarget", "fightMinutes"),
		small(Goal.SKYWARS, "Loot your island, then everyone else", "ender_pearl", 2, "teams", "lives", "combat", "borderMinutes", "secondChance"),
		of(Goal.ONE_SHOT, "One arrow, one hit, one kill", "arrow", 2, "shotTarget", "map", "teams", "fightMinutes"),
		of(Goal.ARMS_RACE, "Every kill gives you a worse weapon", "wooden_sword", 2, "weapons", "killsPerWeapon", "armsArmor", "map"),
		of(Goal.JUGGERNAUT, "One giant against everyone", "netherite_chestplate", 3, "hillSeconds", "juggernautHearts", "juggernautDamage", "juggernautSize", "map", "fightMinutes"),
		of(Goal.ASSASSINS, "Hunt your target. Someone is hunting you", "compass", 3, "assassinTarget", "map", "fightMinutes"),

		small(Goal.BEDWARS, "Guard your bed and break theirs", "red_bed", 2, "bedLineup", "bedTheme", "combat", "bedSpeed", "bedPace", "bedStart", "bedCover", "bedDistance", "bedRespawn", "bedSale", "bedBridges"),
		small(Goal.BRIDGE, "Jump into their hole to score", "red_terracotta", 2, "bridgeTarget", "combat", "fightMinutes"),
		of(Goal.FLAG, "Bring their flag to your base", "red_banner", 2, "flagTarget", "flagGround", "flagHome", "map", "teams", "fightMinutes"),
		of(Goal.HILL, "Hold the ring the longest", "golden_helmet", 2, "hillSeconds", "hillRadius", "hillMoveSeconds", "map", "teams", "fightMinutes"),
		of(Goal.ZONES, "Take zones and keep them", "beacon", 2, "zoneTarget", "zoneRadius", "map", "teams", "fightMinutes"),
		of(Goal.KINGS, "Your team respawns while your king lives", "totem_of_undying", 4, "kingHearts", "map", "teams", "fightMinutes"),
		of(Goal.GEMS, "Collect emeralds and don't die", "emerald", 2, "gemTarget", "gemSeconds", "map", "teams", "fightMinutes"),

		small(Goal.SMASH, "Every hit throws you further", "mace", 2, "lives", "teams"),
		small(Goal.SPLEEF, "Dig away the floor under them", "diamond_shovel", 2, "floors"),
		small(Goal.SUMO, "Push everyone off the ring", "slime_ball", 2, "lives"),
		small(Goal.CRUMBLE, "The floor falls away, so keep running", "sand", 2, "floors"),
		small(Goal.COLORS, "Get to the right color in time", "pink_wool", 2, "colorSeconds"),
		small(Goal.PAINT, "Paint the most floor to win", "brush", 2, "teams", "fightMinutes"),
		of(Goal.RISING, "Climb faster than the lava", "lava_bucket", 2, "lavaSeconds", "map"),
		small(Goal.HOT_POTATO, "Pass it on before it explodes", "baked_potato", 3, "fuseSeconds", "potatoSpeed", "map"),
		small(Goal.BUILD, "Build, then rate each other", "bricks", 2, "fightMinutes"),

		small(Goal.ANVILS, "Stay off the red", "anvil", 2, "lives"),
		small(Goal.SIMON, "Only do it when Simon says it", "goat_horn", 2),
		small(Goal.GLASS, "One pane in each row breaks", "light_blue_stained_glass", 2, "fightMinutes"),

		small(Goal.SOCCER, "A big ball of slime and two goals", "slime_block", 2, "goalTarget", "fightMinutes"),
		small(Goal.BOATS, "Laps on ice, with nasty surprises", "oak_boat", 1, "raceLaps"),
		small(Goal.LASER, "Lasers that bounce off mirrors", "breeze_rod", 2, "laserTarget", "teams", "fightMinutes"),
		small(Goal.DODGEBALL, "One hit and you're out", "snowball", 2, "lives"),

		small(Goal.MYSTERY, "One of you is the murderer", "spyglass", 3, "hunters", "goldForBow", "map", "fightMinutes"),
		small(Goal.DISGUISE, "Hide as a block", "barrel", 3, "hideSeconds", "hunters", "map", "fightMinutes"),
		of(Goal.INFECTION, "If they catch you, you join them", "zombie_head", 3, "firstInfected", "infectedSpeed", "map", "fightMinutes"),
		small(Goal.FREEZE, "Free your frozen friends", "blue_ice", 3, "hunters", "map", "fightMinutes"),

		of(Goal.BOSS, "All of you against one giant", "wither_skeleton_skull", 1, "boss", "bossHealth", "lives", "map"),
		of(Goal.SIEGE, "Survive waves of monsters together", "creeper_head", 1, "siegeWaves", "siegeBreak", "waveSize", "waveGrowth", "waveMonsters", "lives", "map"),
		of(Goal.RANDOM, "A different game every round", "ender_eye", 2, "matchMode", "matchTarget", "randomTwists", "map"));

	/** What they're grouped by on the first page. The last one, a surprise, has a button of its own. */
	public static final List<Goal.Kind> GROUPS = List.of(Goal.Kind.FIGHTS, Goal.Kind.TAKE, Goal.Kind.PARTY, Goal.Kind.SPORT, Goal.Kind.SECRETS, Goal.Kind.TOGETHER);

	public static String about(Goal.Kind kind) {
		return switch (kind) {
			case FIGHTS -> "Fight each other";
			case TAKE -> "Good with teams";
			case PARTY -> "Quick and silly";
			case SPORT -> "Balls, boats and lasers";
			case SECRETS -> "Someone is hiding something";
			case TOGETHER -> "You against monsters, also alone";
			case ANY -> "Something random";
		};
	}

	/** Its own color, for its picture, its lights and everything around it. */
	public static int tint(Goal goal) {
		return 0xFF000000 | switch (goal) {
			case LAST_STANDING, DODGEBALL, ANVILS -> 0xFF7A66;
			case MOST_KILLS, BEDWARS, MYSTERY -> 0xFF5D73;
			case ARMS_RACE, HOT_POTATO, RISING -> 0xFF9F45;
			case ONE_SHOT, HILL, KINGS, CRUMBLE, SIMON -> 0xFFC857;
			case SUMO, SOCCER, INFECTION, SIEGE -> 0xA8E05F;
			case GEMS, DISGUISE -> 0x4FD68B;
			case ZONES, BUILD, GLASS -> 0x35D6C4;
			case SKYWARS, SPLEEF, BOATS, FREEZE -> 0x4CC2FF;
			case FLAG, BRIDGE -> 0x7AA2FF;
			case JUGGERNAUT, SMASH, BOSS -> 0xA98BFF;
			case ASSASSINS, PAINT, RANDOM -> 0xE383FF;
			case COLORS, LASER -> 0xFF7EB6;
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
		for (String k : java.util.stream.Stream.concat(java.util.stream.Stream.of("bots", "botSkill", "botsTogether"), tune.stream()).toList()) for (Options.Option o : Options.all()) if (o.key.equals(k) && o.shown(s) && !shown.contains(o)) shown.add(o);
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
