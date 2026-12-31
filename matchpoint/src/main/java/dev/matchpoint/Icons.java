package dev.matchpoint;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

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
		options("filled_map", "map", "voteMaps", "bedTheme", "skyTheme");
		options("spyglass", "mapSize", "mapRadius", "spacing", "bedDistance");
		options("clock", "gatherSeconds", "limitSeconds", "fightMinutes", "respawnSeconds", "voteSeconds", "chooseSeconds", "suddenSeconds", "breakSeconds", "fastRounds", "summarySeconds", "chaosSeconds", "twistMinutes", "countdown", "bedPace", "bedRespawn", "hillSeconds", "hillMoveSeconds",
			"siegeBreak", "hideSeconds", "ideaSeconds", "lavaSeconds", "fuseSeconds", "killEffectSeconds", "supplyMinutes", "borderMinutes", "borderDelay", "tidySeconds", "rejoinSeconds", "time");
		options("chest", "gatherMode", "itemSlots", "randomItems", "sameLoot", "supplyLoot", "supplyCount", "supplyItems", "supplyAnywhere", "loadout", "lootChests", "lootRefill");
		options("iron_chestplate", "starterGear", "starterItems", "armsArmor", "autoArmor", "afterDying");
		options("red_dye", "lives", "hearts", "healing", "healOnKill", "useHandicaps", "juggernautHearts", "bossHealth", "showHealth", "underdogHearts", "underdogMaxHearts", "naturalRegen");
		options("golden_apple", "goldenHearts", "appleSeconds", "killItem", "killItems", "bountyItems");
		options("armor_stand", "bots", "botsMakeRoom", "botsTogether");
		options("target", "botSkill");
		options("white_banner", "teams", "friendlyFire", "fairTeams", "pickTeams", "newTeams", "bedLineup", "flagTarget", "flagSlow", "flagGround", "flagHome", "flagOutline", "boardTeams");
		options("bookshelf", "matchMode", "winBy");
		options("bundle", "passItOn");
		options("snowball", "breakSnow");
		options("gold_ingot", "matchTarget", "duelWins", "killTarget", "shotTarget", "goalTarget", "bridgeTarget", "pointsFirst", "pointsSecond", "pointsThird", "pointsKill", "goldForBow", "bedStart", "bounty", "bountyGrows", "bountyStreak");
		options("elytra", "flyover");
		options("nether_star", "heroes");
		options("paper", "roundSummary");
		options("golden_helmet", "matchSummary", "bracketThird");
		options("player_head", "duelSize");
		options("compass", "bracketSeeded");
		options("diamond_sword", "combat", "meleePercent", "noCooldown", "pvp", "useDamageHandicaps", "juggernautDamage", "weapons", "killsPerWeapon", "hitInfo");
		options("bow", "arrowPercent");
		options("shield", "shields", "safeSeconds", "graceSeconds", "safeTimer");
		options("totem_of_undying", "totems", "suddenDeath");
		options("ender_pearl", "pearlSeconds", "reachMore", "hillRadius");
		options("slime_ball", "knockback", "juggernautSize");
		options("firework_rocket", "twists", "randomTwists", "chaos");
		options("furnace", "bedSpeed");
		options("end_stone", "bedCover", "bedHeight", "building", "floors");
		options("emerald", "bedSale", "gems");
		options("oak_planks", "bedBridges");
		options("totem_of_undying", "bedLives");
		options("white_bed", "bedRebuy");
		options("feather", "bedSafeVoid");
		options("cracked_stone_bricks", "bedFade");
		options("ender_pearl", "bedSwap");
		options("enchanting_table", "bedUpgrades");
		options("hopper", "bedShare");
		options("clock", "bedExtras");
		options("iron_pickaxe", "bedKeepTools");
		options("red_bed", "bedGone");
		options("dragon_head", "bedDragons");
		options("compass", "pointTheWay", "locatorBar", "goal");
		options("spectral_arrow", "reveal", "bountyOutline");
		options("ender_eye", "showWatchers", "followKiller", "watcherNightVision", "hunters");
		options("zombie_head", "firstInfected", "infectedSpeed", "maxMobs", "hostileMobs", "waveMonsters", "waveSize", "waveGrowth", "siegeWaves", "boss");
		options("porkchop", "passiveMobs", "hunger");
		options("barrier", "borderSize");
		options("oak_sign", "killFeed", "bigMoments", "teamChatDefault", "quietWatchers", "scoreboard", "boardPlaces", "boardStreaks", "boardNext", "boardDeaths", "tabInfo");
		options("paper", "cards");

		// Each by its name, so taking one out never shifts the others.
		Object[] maps = {ArenaMap.MY_WORLD, "grass_block", ArenaMap.COLOSSEUM, "chiseled_sandstone", ArenaMap.FROZEN_LAKE, "packed_ice", ArenaMap.SKY_ISLANDS, "feather", ArenaMap.JUNGLE, "jungle_sapling", ArenaMap.MAZE, "oak_leaves", ArenaMap.CANYON, "red_sandstone", ArenaMap.TOWN, "bell",
			ArenaMap.VOLCANO, "magma_block", ArenaMap.CHERRY_GROVE, "cherry_sapling", ArenaMap.DESERT, "cactus", ArenaMap.HARBOR, "oak_boat", ArenaMap.CASTLE, "stone_bricks", ArenaMap.ROOFTOPS, "iron_bars", ArenaMap.GIANTS_ROOM, "brown_wool", ArenaMap.WINTER_VILLAGE, "snowball",
			ArenaMap.HAUNTED_MANOR, "skeleton_skull", ArenaMap.VOTE, "paper", ArenaMap.RANDOM, "ender_eye"};
		for (int i = 0; i < maps.length; i += 2) MAPS.put((ArenaMap) maps[i], (String) maps[i + 1]);

		Object[] twists = {Twist.MOON, "feather", Twist.SPEED, "sugar", Twist.BOUNCY, "slime_block", Twist.SLIPPERY, "ice", Twist.DOUBLE_JUMP, "rabbit_foot", Twist.CLIMB, "ladder", Twist.TINY, "poppy", Twist.GIANT, "sunflower", Twist.VAMPIRE, "redstone", Twist.EXPLOSIVE, "creeper_head",
			Twist.SWITCHEROO, "ender_eye", Twist.GHOSTS, "white_stained_glass", Twist.TNT_RAIN, "tnt", Twist.SWAP, "music_disc_cat", Twist.RED_LIGHT, "redstone_lamp", Twist.BLOCKS, "yellow_shulker_box"};
		for (int i = 0; i < twists.length; i += 2) TWISTS.put((Twist) twists[i], (String) twists[i + 1]);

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
		return TWISTS.getOrDefault(twist, "firework_star");
	}

	private static final Map<String, String> POWERS = new HashMap<>();

	private static void powers(String... keysAndIcons) {
		for (int i = 0; i < keysAndIcons.length; i += 2) POWERS.put(keysAndIcons[i], keysAndIcons[i + 1]);
	}

	static {
		powers("bring", "ender_pearl", "goto", "compass", "swapme", "ender_eye", "start", "respawn_anchor", "freeze", "ice", "watch", "spyglass", "fly", "elytra", "heal", "golden_apple", "protect", "shield", "life", "totem_of_undying", "lesslife", "wither_rose", "repair", "anvil",
			"hearts:more", "red_dye", "hearts:less", "gray_dye", "hearts:normal", "pink_dye", "boost:speed", "sugar", "boost:strength", "blaze_powder", "boost:jump", "rabbit_foot", "boost:invisible", "glass", 
			"glow", "glowstone_dust", "size", "cake", "givehand", "bundle", "surprise", "chest", "tell", "oak_sign", "say", "oak_hanging_sign", "out", "barrier", "in", "lime_dye", "empty", "lava_bucket", "kick", "iron_door", "undoall", "milk_bucket", "unlimit", "lime_concrete",
			"supplies", "barrel", "wave", "zombie_head", "swaptwo", "popped_chorus_fruit", "twist", "nether_star", "loot", "chest_minecart", "reveal", "spectral_arrow", "minute:more", "clock", "minute:less", "clock", "sudden", "wither_skeleton_skull", "finish", "golden_helmet",
			"event", "tnt", "event:random", "ghast_tear", "event:meteors", "fire_charge", "event:creepers", "creeper_head", "event:chickens", "egg", "event:swap", "chorus_fruit", "event:apples", "golden_apple", "event:heal", "glistering_melon_slice",
			"event:half", "paper", "event:wanted", "gold_ingot", "event:stop", "ice", "event:liftoff", "firework_rocket", "event:lights", "glowstone", "event:unseen", "glass", "event:butter", "honey_bottle", "event:gifts", "chest", "event:tornado", "wind_charge", "event:pinata", "pink_wool", "event:bat", "gold_nugget", "event:bees", "honeycomb", "event:lottery", "red_mushroom", "event:next", "diamond_sword", "event:trade", "red_dye", "event:nothing", "gray_dye", "countdown", "repeater", "flip", "gold_nugget", "dice", "quartz_block", "pick", "name_tag", "speed", "minecart", "day", "sunflower", "night", "black_bed", "clear", "feather", "rain", "water_bucket", "storm", "trident",
			"limit:BUILD", "bricks", "limit:OPEN", "chest", "limit:ITEMS", "bow", "limit:FIGHT", "iron_sword", "limit:CHAT", "writable_book", "machine", "dispenser", "troll:random", "ghast_tear",
			"still", "armor_stand", "skill", "target", "ways", "lead", "numbers", "clock", "winnow", "golden_helmet", "coins", "emerald", "hurry", "diamond", "beds", "red_bed", "walkon", "lime_dye", "walkoff", "barrier");
		// Pranks
		powers("troll:jumpscare", "ghast_spawn_egg", "troll:creeper", "creeper_head", "troll:tnt", "tnt", "troll:cave", "jukebox", "troll:dark", "black_concrete", "troll:stare", "ender_eye", "troll:warden", "echo_shard", "troll:thunder", "lightning_rod", "troll:spin", "music_disc_cat",
			"troll:dizzy", "pufferfish", "troll:pumpkin", "carved_pumpkin", "troll:shuffle", "hopper", "troll:butter", "honey_bottle", "troll:yeet", "piston", "troll:cage", "glass", "troll:hands", "shield", "troll:banana", "yellow_dye", "troll:fish", "cod",
			"troll:balloon", "red_wool", "troll:chickens", "chicken", "troll:snail", "nautilus_shell", "troll:moon", "end_stone", "troll:hungry", "rotten_flesh", "troll:nearby", "chorus_fruit", "troll:demo", "painting", "troll:gold", "diamond_ore", "troll:win", "golden_helmet", "troll:shutdown", "redstone_torch",
			"troll:villagers", "emerald", "troll:bats", "black_dye", "troll:twin", "armor_stand", "troll:herobrine", "player_head", "troll:boss", "wither_skeleton_skull", "sic", "bone");
		powers("sneaky:swap", "ender_pearl", "sneaky:drift", "hopper", "sneaky:roulette", "crossbow", "sneaky:shrink", "red_mushroom", "sneaky:grow", "brown_mushroom", "sneaky:sticky", "slime_ball", "sneaky:arms", "stick", "sneaky:heavy", "iron_ingot", "sneaky:peckish", "bread", "sneaky:hiccups", "honey_bottle",
			"sneaky:sneeze", "dandelion", "sneaky:footsteps", "leather_boots", "sneaky:bee", "honeycomb", "sneaky:ouch", "red_dye", "sneaky:cloud", "water_bucket", "sneaky:phantom", "phantom_membrane", "sneaky:wobble", "spyglass", "sneaky:lag", "clock", "sneaky:chilly", "snowball", "sneaky:levelup", "experience_bottle",
			"sneaky:slowhands", "wooden_sword", "sneaky:twitch", "bone", "sneaky:squelch", "kelp", "sneaky:knock", "oak_door", "sneaky:moo", "leather", "sneaky:ding", "bell", "sneaky:hum", "music_disc_cat", "sneaky:blink", "black_wool", "sneaky:shadow", "coal", "sneaky:petals", "pink_petals", "sneaky:stink", "rotten_flesh", "sneaky:glitter", "gold_nugget", "sneaky:squeaky", "leather_boots", "sneaky:trombone", "note_block", "sneaky:echo", "goat_horn", "sneaky:narrator", "writable_book");
	}

	/** For one of the owner's powers. */
	public static String power(String what, String text) {
		String icon = POWERS.get(what + ":" + text);
		if (what.equals("visit")) return Stream.of(Visit.maps(), Visit.beds(), Visit.arenas()).flatMap(List::stream).filter(s -> s.key().equals(text)).map(Visit.Stop::icon).findFirst().orElse("filled_map");
		if (what.equals("walk")) return java.util.Arrays.stream(Walkthrough.Part.values()).filter(p -> p.name().equals(text)).map(p -> p.icon).findFirst().orElse("writable_book");
		if (what.equals("spot")) return Spot.all().stream().filter(s -> s.key().equals(text)).map(Spot::icon).findFirst().orElse("compass");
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
			case SkyTheme theme -> "ender_pearl";
			case Settings.BotSkill skill -> switch (skill) {
				case VERY_EASY -> "wooden_sword";
				case EASY -> "stone_sword";
				case NORMAL -> "iron_sword";
				case HARD -> "diamond_sword";
				case INSANE -> "netherite_sword";
				case MIXED -> "armor_stand";
			};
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
				case COVE -> "oak_boat";
				case COPPER -> "copper_block";
				default -> "ender_eye";
			};
			default -> "paper";
		};
	}

	/** What stands for something a player sets for themselves. */
	public static String pref(Prefs.Pref pref) {
		return YouPage.icon(pref);
	}
}
