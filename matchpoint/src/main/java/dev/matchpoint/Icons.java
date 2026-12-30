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
		options("clock", "gatherSeconds", "limitSeconds", "fightMinutes", "respawnSeconds", "voteSeconds", "chooseSeconds", "suddenSeconds", "breakSeconds", "summarySeconds", "chaosSeconds", "twistMinutes", "countdown", "bedPace", "bedRespawn", "hillSeconds", "hillMoveSeconds",
			"siegeBreak", "hideSeconds", "colorSeconds", "lavaSeconds", "fuseSeconds", "gemSeconds", "killEffectSeconds", "flashSeconds", "supplyMinutes", "waveMinutes", "borderMinutes", "borderDelay", "tidySeconds", "rejoinSeconds", "time");
		options("chest", "gatherMode", "itemSlots", "randomItems", "sameLoot", "supplyLoot", "supplyCount", "supplyItems", "supplyAnywhere", "loadout", "lootChests", "lootRefill");
		options("iron_chestplate", "starterGear", "starterItems", "armsArmor", "autoArmor", "afterDying");
		options("red_dye", "lives", "hearts", "healing", "healOnKill", "useHandicaps", "kingHearts", "juggernautHearts", "bossHealth", "showHealth", "heartbeat", "underdogHearts", "underdogMaxHearts", "naturalRegen");
		options("golden_apple", "goldenHearts", "appleSeconds", "killItem", "killItems", "bountyItems");
		options("armor_stand", "bots", "botsMakeRoom", "botsTogether");
		options("target", "botSkill");
		options("oak_sign", "botChat");
		options("white_banner", "teams", "friendlyFire", "fairTeams", "pickTeams", "teamTitles", "newTeams", "bedLineup", "flagTarget", "flagSlow", "flagGround", "flagHome", "flagOutline", "boardTeams");
		options("bookshelf", "matchMode", "winBy");
		options("bundle", "passItOn");
		options("mossy_stone_brick_wall", "gravestones");
		options("beetroot", "cheers");
		options("snowball", "breakSnow");
		options("gold_ingot", "matchTarget", "duelWins", "killTarget", "zoneTarget", "gemTarget", "shotTarget", "assassinTarget", "goalTarget", "laserTarget", "bridgeTarget", "raceLaps", "pointsFirst", "pointsSecond", "pointsThird", "pointsKill", "goldForBow", "bedStart", "bounty", "bountyGrows", "bountyStreak");
		options("elytra", "flyover");
		options("leather_chestplate", "allLooks");
		options("nether_star", "heroes", "highlights", "summaryAwards", "slowFinish");
		options("paper", "roundSummary", "resultsInChat");
		options("golden_helmet", "matchSummary", "bracketThird");
		options("player_head", "duelSize");
		options("compass", "bracketSeeded");
		options("cookie", "awardForAll", "sillyAwards");
		options("diamond_sword", "combat", "meleePercent", "noCooldown", "pvp", "useDamageHandicaps", "juggernautDamage", "weapons", "killsPerWeapon", "hitInfo", "hitSound");
		options("bow", "arrowPercent", "headshots");
		options("shield", "shields", "safeSeconds", "graceSeconds", "safeTimer");
		options("totem_of_undying", "totems", "suddenDeath", "secondChance");
		options("ender_pearl", "pearlSeconds", "reachMore", "zoneRadius", "hillRadius");
		options("slime_ball", "knockback", "juggernautSize");
		options("firework_rocket", "twists", "randomTwists", "chaos", "fireworks");
		options("blaze_powder", "streakFlames");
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
		options("oak_sign", "killFeed", "tips", "explainGoal", "shoutOuts", "bigMoments", "headsUp", "warnings", "teamChatDefault", "quietWatchers", "scoreboard", "boardPlaces", "boardStreaks", "boardNext", "boardDeaths", "tabInfo");
		options("paper", "cards");

		String[] maps = {"grass_block", "chiseled_sandstone", "packed_ice", "feather", "lava_bucket", "jungle_sapling", "hedge", "red_sandstone", "bell", "red_mushroom", "magma_block", "cherry_sapling", "cactus", "oak_boat", "stone_bricks", "lily_pad", "amethyst_cluster", "prismarine",
			"iron_bars", "end_stone", "brown_wool", "minecart", "snowball", "skeleton_skull", "cake", "paper", "ender_eye"};
		maps[6] = "oak_leaves";
		for (int i = 0; i < maps.length; i++) MAPS.put(ArenaMap.values()[i], maps[i]);

		String[] twists = {"feather", "iron_boots", "sugar", "slime_block", "ice", "lead", "elytra", "rabbit_foot", "blaze_powder", "poppy", "sunflower", "snowball", "chorus_fruit", "iron_axe", "stick", "piston", "ghast_tear", "glass", "blaze_rod", "flint_and_steel", "blue_ice", "glass_bottle",
			"wither_rose", "totem_of_undying", "spectral_arrow", "netherite_axe", "lightning_rod", "creeper_head", "golden_apple", "arrow", "white_stained_glass", "ink_sac", "glowstone", "tnt", "arrow", "anvil", "trident", "chest", "music_disc_cat", "rabbit_foot", "potion", "phantom_membrane", "glistering_melon_slice",
			"spyglass", "bundle", "iron_ingot", "redstone_lamp", "ladder", "red_mushroom", "blaze_powder", "gold_nugget", "copper_ingot", "crossbow", "ender_eye", "tnt_minecart", "fire_charge", "creeper_head", "wind_charge", "red_dye", "yellow_shulker_box"};
		for (Twist t : Twist.values()) TWISTS.put(t, t.ordinal() < twists.length ? twists[t.ordinal()] : "firework_star");

		for (Mode m : Mode.ALL) GOALS.put(m.goal(), m.icon());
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

	private static final Map<String, String> POWERS = new HashMap<>();

	private static void powers(String... keysAndIcons) {
		for (int i = 0; i < keysAndIcons.length; i += 2) POWERS.put(keysAndIcons[i], keysAndIcons[i + 1]);
	}

	static {
		powers("bring", "ender_pearl", "goto", "compass", "swapme", "ender_eye", "start", "respawn_anchor", "freeze", "ice", "watch", "spyglass", "fly", "elytra", "heal", "golden_apple", "protect", "shield", "life", "totem_of_undying", "lesslife", "wither_rose", "repair", "anvil",
			"hearts:more", "red_dye", "hearts:less", "gray_dye", "hearts:normal", "pink_dye", "boost:speed", "sugar", "boost:strength", "blaze_powder", "boost:jump", "rabbit_foot", "boost:invisible", "glass", "launch", "firework_rocket", "lightning", "lightning_rod", "fireworks", "firework_star",
			"glow", "glowstone_dust", "size", "cake", "givehand", "bundle", "surprise", "chest", "tell", "oak_sign", "say", "oak_hanging_sign", "out", "barrier", "in", "lime_dye", "empty", "lava_bucket", "kick", "iron_door", "undoall", "milk_bucket", "unlimit", "lime_concrete",
			"supplies", "barrel", "wave", "zombie_head", "swap", "chorus_fruit", "swaptwo", "popped_chorus_fruit", "twist", "nether_star", "loot", "chest_minecart", "reveal", "spectral_arrow", "minute:more", "clock", "minute:less", "clock", "sudden", "wither_skeleton_skull", "finish", "golden_helmet",
			"event", "tnt", "event:random", "ghast_tear", "event:meteors", "fire_charge", "event:supplies", "barrel", "event:monsters", "zombie_head", "event:creepers", "creeper_head", "event:chickens", "egg", "event:swap", "chorus_fruit", "event:apples", "golden_apple", "event:heal", "glistering_melon_slice",
			"event:half", "paper", "event:wanted", "gold_ingot", "event:stop", "ice", "event:liftoff", "firework_rocket", "event:lights", "glowstone", "event:unseen", "glass", "event:butter", "honey_bottle", "event:gifts", "chest", "event:tornado", "wind_charge", "event:pinata", "pink_wool", "event:bat", "gold_nugget", "event:bees", "honeycomb", "event:lottery", "red_mushroom", "event:next", "diamond_sword", "event:trade", "red_dye", "event:nothing", "gray_dye", "countdown", "repeater", "flip", "gold_nugget", "dice", "quartz_block", "pick", "name_tag", "show", "firework_rocket", "speed", "minecart", "day", "sunflower", "night", "black_bed", "clear", "feather", "rain", "water_bucket", "storm", "trident",
			"limit:BUILD", "bricks", "limit:OPEN", "chest", "limit:ITEMS", "bow", "limit:FIGHT", "iron_sword", "limit:CHAT", "writable_book", "machine", "dispenser", "troll:random", "ghast_tear");
		// Pranks
		powers("troll:jumpscare", "ghast_spawn_egg", "troll:creeper", "creeper_head", "troll:tnt", "tnt", "troll:hiss", "gunpowder", "troll:cave", "jukebox", "troll:dark", "black_concrete", "troll:stare", "ender_eye", "troll:warden", "echo_shard", "troll:thunder", "lightning_rod", "troll:spin", "music_disc_cat",
			"troll:dizzy", "pufferfish", "troll:pumpkin", "carved_pumpkin", "troll:shuffle", "hopper", "troll:butter", "honey_bottle", "troll:yeet", "piston", "troll:cage", "glass", "troll:web", "cobweb", "troll:turn", "compass", "troll:hands", "shield", "troll:banana", "yellow_dye", "troll:fish", "cod",
			"troll:balloon", "red_wool", "troll:chickens", "chicken", "troll:snail", "nautilus_shell", "troll:moon", "end_stone", "troll:hungry", "rotten_flesh", "troll:nearby", "chorus_fruit", "troll:demo", "painting", "troll:gold", "diamond_ore", "troll:win", "golden_helmet", "troll:shutdown", "redstone_torch",
			"troll:party", "cake", "troll:disco", "note_block", "troll:villagers", "emerald", "troll:bats", "black_dye", "troll:twin", "armor_stand", "troll:herobrine", "player_head", "troll:conga", "music_disc_cat", "troll:boss", "wither_skeleton_skull", "troll:paparazzi", "spyglass", "sic", "bone");
		powers("sneaky:swap", "ender_pearl", "sneaky:drift", "hopper", "sneaky:roulette", "crossbow", "sneaky:shrink", "red_mushroom", "sneaky:grow", "brown_mushroom", "sneaky:sticky", "slime_ball", "sneaky:arms", "stick", "sneaky:heavy", "iron_ingot", "sneaky:peckish", "bread", "sneaky:hiccups", "honey_bottle",
			"sneaky:sneeze", "dandelion", "sneaky:footsteps", "leather_boots", "sneaky:bee", "honeycomb", "sneaky:ouch", "red_dye", "sneaky:cloud", "water_bucket", "sneaky:phantom", "phantom_membrane", "sneaky:wobble", "spyglass", "sneaky:lag", "clock", "sneaky:chilly", "snowball", "sneaky:levelup", "experience_bottle",
			"sneaky:slowhands", "wooden_sword", "sneaky:twitch", "bone", "sneaky:squelch", "kelp", "sneaky:knock", "oak_door", "sneaky:moo", "leather", "sneaky:ding", "bell", "sneaky:hum", "music_disc_cat", "sneaky:blink", "black_wool", "sneaky:shadow", "coal", "sneaky:petals", "pink_petals", "sneaky:stink", "rotten_flesh", "sneaky:glitter", "gold_nugget", "sneaky:squeaky", "leather_boots", "sneaky:trombone", "note_block", "sneaky:echo", "goat_horn", "sneaky:narrator", "writable_book");
	}

	/** For one of the owner's powers. */
	public static String power(String what, String text) {
		String icon = POWERS.get(what + ":" + text);
		if (icon == null && what.equals("event") && Events.named(text) != null) {
			// The ones that are a twist for a while look like that twist, and the ones of a map like that map.
			for (Twist twist : Twist.values()) if (twist.name().equalsIgnoreCase(text)) return twist(twist);
			if (Events.named(text).map() != null) return map(Events.named(text).map());
		}
		return icon != null ? icon : POWERS.getOrDefault(what, "command_block");
	}

	/** For one of the things a list can be set to. */
	public static String value(Object value) {
		return switch (value) {
			case ArenaMap map -> map(map);
			case Settings.Goal goal -> GOALS.getOrDefault(goal, "compass");
			case Twist twist -> twist(twist);
			case BedPlan.Theme theme -> switch (theme) {
				case BLOSSOM -> "cherry_sapling";
				case OASIS -> "chiseled_sandstone";
				case FROST -> "packed_ice";
				case RUINS -> "mossy_cobblestone";
				case EMBER -> "magma_block";
				case ENDLESS -> "end_stone";
				case CANDY -> "cake";
				case PUMPKIN -> "jack_o_lantern";
				case NEON -> "sea_lantern";
				default -> "ender_eye";
			};
			default -> "paper";
		};
	}
}
