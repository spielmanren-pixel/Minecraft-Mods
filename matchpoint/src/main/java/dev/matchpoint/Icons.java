package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;

/** The little picture next to everything in the menus, the same with and without the mod. */
public final class Icons {
	private Icons() {
	}

	private static final Map<String, String> OPTIONS = new HashMap<>();
	private static final Map<ArenaMap, String> MAPS = new HashMap<>();
	private static final Map<Twist, String> TWISTS = new HashMap<>();
	private static final Map<Settings.Goal, String> GOALS = new HashMap<>();

	private static void options(String icon, String... keys) {
		for (String key : keys) OPTIONS.put(key, icon);
	}

	static {
		options("filled_map", "map", "voteMaps", "bedTheme");
		options("spyglass", "mapSize", "mapRadius", "spacing", "bedDistance", "flashCount");
		options("clock", "gatherSeconds", "limitSeconds", "fightMinutes", "respawnSeconds", "voteSeconds", "chooseSeconds", "suddenSeconds", "breakSeconds", "chaosSeconds", "twistMinutes", "countdown", "bedPace", "bedRespawn", "hillSeconds", "hillMoveSeconds",
			"siegeBreak", "hideSeconds", "colorSeconds", "lavaSeconds", "fuseSeconds", "gemSeconds", "killEffectSeconds", "flashSeconds", "supplyMinutes", "waveMinutes", "borderMinutes", "borderDelay", "tidySeconds", "rejoinSeconds", "time");
		options("chest", "gatherMode", "itemSlots", "randomItems", "sameLoot", "supplyLoot", "supplyCount", "supplyItems", "supplyAnywhere", "loadout");
		options("iron_chestplate", "starterGear", "starterItems", "armsArmor", "autoArmor", "afterDying");
		options("red_dye", "lives", "hearts", "healing", "healOnKill", "useHandicaps", "kingHearts", "juggernautHearts", "bossHealth", "showHealth", "heartbeat", "underdogHearts", "underdogMaxHearts", "naturalRegen");
		options("golden_apple", "goldenHearts", "appleSeconds", "killItem", "killItems", "bountyItems");
		options("white_banner", "teams", "friendlyFire", "fairTeams", "newTeams", "bedLineup", "flagTarget", "flagSlow", "flagOutline", "boardTeams");
		options("bookshelf", "matchMode", "winBy");
		options("gold_ingot", "matchTarget", "killTarget", "zoneTarget", "gemTarget", "shotTarget", "assassinTarget", "pointsFirst", "pointsSecond", "pointsThird", "pointsKill", "goldForBow", "bedStart", "bounty", "bountyGrows", "bountyStreak");
		options("nether_star", "heroes", "highlights");
		options("diamond_sword", "combat", "meleePercent", "noCooldown", "pvp", "useDamageHandicaps", "juggernautDamage", "weapons", "killsPerWeapon", "hitInfo", "hitSound");
		options("bow", "arrowPercent", "headshots");
		options("shield", "shields", "safeSeconds", "graceSeconds", "safeTimer");
		options("totem_of_undying", "totems", "suddenDeath");
		options("ender_pearl", "pearlSeconds", "reachMore", "zoneRadius", "hillRadius");
		options("slime_ball", "knockback", "juggernautSize");
		options("firework_rocket", "twists", "randomTwists", "chaos", "fireworks");
		options("furnace", "bedSpeed");
		options("end_stone", "bedCover", "bedHeight", "building", "floors");
		options("emerald", "bedSale", "gems");
		options("oak_planks", "bedBridges");
		options("hopper", "bedShare");
		options("iron_pickaxe", "bedKeepTools");
		options("red_bed", "bedGone");
		options("dragon_head", "bedDragons");
		options("compass", "tracker", "pointTheWay", "locatorBar", "goal");
		options("spectral_arrow", "reveal", "kingOutline", "bountyOutline");
		options("ender_eye", "showWatchers", "followKiller", "watcherNightVision", "hunters");
		options("zombie_head", "firstInfected", "infectedSpeed", "maxMobs", "hostileMobs", "waveMonsters", "waveSize", "waveGrowth", "siegeWaves", "boss");
		options("porkchop", "passiveMobs", "hunger");
		options("barrier", "borderSize");
		options("oak_sign", "killFeed", "tips", "explainGoal", "shoutOuts", "bigMoments", "headsUp", "warnings", "teamChatDefault", "quietWatchers", "scoreboard", "boardPlaces", "boardStreaks", "boardDeaths", "tabInfo");
		options("paper", "cards");

		String[] maps = {"grass_block", "chiseled_sandstone", "packed_ice", "feather", "lava_bucket", "jungle_sapling", "hedge", "red_sandstone", "bell", "red_mushroom", "magma_block", "cherry_sapling", "cactus", "oak_boat", "stone_bricks", "lily_pad", "amethyst_cluster", "prismarine",
			"iron_bars", "end_stone", "brown_wool", "paper", "ender_eye"};
		maps[6] = "oak_leaves";
		for (int i = 0; i < maps.length; i++) MAPS.put(ArenaMap.values()[i], maps[i]);

		String[] twists = {"feather", "iron_boots", "sugar", "slime_block", "ice", "lead", "elytra", "rabbit_foot", "blaze_powder", "poppy", "sunflower", "snowball", "chorus_fruit", "iron_axe", "stick", "piston", "ghast_tear", "glass", "blaze_rod", "flint_and_steel", "blue_ice", "glass_bottle",
			"wither_rose", "totem_of_undying", "spectral_arrow", "netherite_axe", "lightning_rod", "creeper_head", "golden_apple", "arrow", "white_stained_glass", "ink_sac", "glowstone", "tnt", "arrow", "anvil", "trident", "chest", "music_disc_cat", "rabbit_foot", "potion", "phantom_membrane", "glistering_melon_slice",
			"spyglass", "bundle", "iron_ingot", "redstone_lamp"};
		for (Twist t : Twist.values()) TWISTS.put(t, t.ordinal() < twists.length ? twists[t.ordinal()] : "firework_star");

		for (Ready r : Ready.ALL) GOALS.putIfAbsent(r.goal(), r.icon());
		GOALS.put(Settings.Goal.LAST_STANDING, "iron_sword");
		GOALS.put(Settings.Goal.MOST_KILLS, "diamond_sword");
	}

	public static String option(Options.Option option) {
		if (option instanceof Options.TwistPower power) return twist(power.twist);
		String icon = OPTIONS.get(option.key);
		return icon != null ? icon : option instanceof Options.Toggle ? "lever" : option instanceof Options.Number ? "repeater" : "comparator";
	}

	public static String map(ArenaMap map) {
		return MAPS.getOrDefault(map, "filled_map");
	}

	public static String twist(Twist twist) {
		return TWISTS.get(twist);
	}

	/** For one of the things a list can be set to. */
	public static String value(Object value) {
		return switch (value) {
			case ArenaMap map -> map(map);
			case Settings.Goal goal -> GOALS.getOrDefault(goal, "compass");
			case Twist twist -> twist(twist);
			default -> "paper";
		};
	}
}
