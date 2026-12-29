package dev.matchpoint;

import com.google.gson.JsonObject;
import dev.matchpoint.Settings.Goal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A game that's ready to play in one click. Whatever someone changes about it stays with that game, so Bed Wars comes
 * back the way they left it, however many other games they played in between.
 *
 * @param least how many players it needs to be any good
 * @param tune  the settings that matter most for it, shown right under it. Everything else is one step further
 */
public record Ready(String key, String label, String line, String icon, Group group, Goal goal, int least, Consumer<Settings> makes, List<String> tune) {
	public enum Group {
		BIG("Big games", "Bases, bosses and heroes."), FIGHTS("Fights", "Last one standing, in all kinds of ways."), PARTY("Party games", "Quick, silly and easy to explain."),
		SECRETS("Hide and bluff", "Someone isn't who you think."), TOGETHER("All together", "You against the monsters. Also good on your own.");

		public final String label, about;

		Group(String label, String about) {
			this.label = label;
			this.about = about;
		}
	}

	private static final List<String> FIGHT = List.of("map", "lives", "teams", "gatherMode", "gatherSeconds", "itemSlots", "loadout", "randomItems", "starterGear", "matchMode", "matchTarget", "heroes", "combat", "twists");

	private static List<String> with(String... first) {
		List<String> all = new ArrayList<>(List.of(first));
		for (String key : List.of("map", "teams", "gatherMode", "gatherSeconds", "starterGear", "fightMinutes", "heroes", "combat", "twists")) if (!all.contains(key)) all.add(key);
		return all;
	}

	private static List<String> party(String... first) {
		List<String> all = new ArrayList<>(List.of(first));
		all.addAll(List.of("matchMode", "matchTarget", "twists"));
		return all;
	}

	/** Straight into it: iron gear for everyone, on a map you vote on. */
	private static void straight(Settings s) {
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.starterGear = Settings.StarterGear.IRON;
		s.map = ArenaMap.VOTE;
	}

	private static void firstTo(Settings s, int target) {
		s.matchMode = Settings.MatchMode.FIRST_TO;
		s.matchTarget = target;
	}

	private static Ready of(String key, String label, String line, String icon, Group group, Goal goal, int least, Consumer<Settings> also, List<String> tune) {
		return new Ready(key, label, line, icon, group, goal, least, s -> {
			s.goal = goal;
			also.accept(s);
		}, tune);
	}

	private static Ready party(String key, String label, String line, String icon, Goal goal, int least, String... tune) {
		return of(key, label, line, icon, Group.PARTY, goal, least, s -> {
			straight(s);
			firstTo(s, 3);
		}, party(tune));
	}

	private static Ready battle(String key, String label, String line, String icon, Goal goal, int least, String... tune) {
		return of(key, label, line, icon, Group.BIG, goal, least, Ready::straight, with(tune));
	}

	public static final List<Ready> ALL = List.of(
		of("bedwars", "Bed Wars", "Guard your bed, buy gear, break theirs", "red_bed", Group.BIG, Goal.BEDWARS, 2, s -> {
		}, List.of("bedLineup", "bedTheme", "combat", "bedSpeed", "bedPace", "bedStart", "bedCover", "bedDistance", "bedRespawn", "bedSale", "bedBridges", "twists")),
		of("heroes", "Hero brawl", "14 heroes, each with their own powers", "nether_star", Group.BIG, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			s.heroes = Settings.Heroes.CHOOSE;
			s.lives = 3;
			firstTo(s, 3);
		}, FIGHT),
		battle("flag", "Capture the flag", "Grab theirs, bring it home", "red_banner", Goal.FLAG, 2, "flagTarget", "flagSlow"),
		battle("hill", "King of the hill", "Hold the ring in the middle", "golden_helmet", Goal.HILL, 2, "hillSeconds", "hillRadius", "hillMoveSeconds"),
		battle("zones", "Three zones", "Take them, keep them", "beacon", Goal.ZONES, 2, "zoneTarget", "zoneRadius"),
		battle("kings", "Protect the king", "Lose yours and nobody comes back", "totem_of_undying", Goal.KINGS, 4, "kingHearts"),
		battle("gems", "Emerald rush", "Carry enough of them and don't die", "emerald", Goal.GEMS, 2, "gemTarget", "gemSeconds"),

		of("classic", "Classic", "Grab anything you like, then fight", "iron_sword", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
		}, FIGHT),
		of("quick", "Quick fight", "Iron gear, a map you vote on, first to 3", "iron_chestplate", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			firstTo(s, 3);
		}, FIGHT),
		of("old", "1.8.9 brawl", "Click fast, block, and keep the combo", "fishing_rod", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			firstTo(s, 5);
			s.combat = Settings.Pvp.OLD;
			s.map = ArenaMap.COLOSSEUM;
			s.starterGear = Settings.StarterGear.CUSTOM;
			s.starterItems = new ArrayList<>(List.of(Stacks.of("diamond_sword", 1), Stacks.of("fishing_rod", 1), Stacks.of("iron_helmet", 1), Stacks.of("iron_chestplate", 1), Stacks.of("iron_leggings", 1), Stacks.of("iron_boots", 1),
				Stacks.of("golden_apple", 3), Stacks.of("snowball", 16), Stacks.of("cooked_beef", 16)));
		}, List.of("map", "teams", "starterGear", "starterItems", "lives", "matchMode", "matchTarget", "twists")),
		of("tournament", "Tournament", "Two at a time while the others bet, until one is left", "golden_helmet", Group.FIGHTS, Goal.LAST_STANDING, 3, s -> {
			straight(s);
			s.matchMode = Settings.MatchMode.KNOCKOUT;
			s.map = ArenaMap.RANDOM;
			s.breakSeconds = 15;
		}, List.of("duelSize", "duelWins", "bracketThird", "bracketSeeded", "map", "gatherMode", "gatherSeconds", "starterGear", "loadout", "combat", "heroes", "twists")),
		of("teams", "Team battle", "Two fair teams, last team standing", "shield", Group.FIGHTS, Goal.LAST_STANDING, 4, s -> {
			s.teams = 2;
			s.fairTeams = true;
			s.gatherSeconds = 120;
			s.map = ArenaMap.VOTE;
		}, FIGHT),
		of("uhc", "Ultra hardcore", "No healing by itself, and the border is coming", "golden_apple", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			s.gatherSeconds = 300;
			s.naturalRegen = false;
			s.borderMinutes = 10;
		}, List.of("gatherMode", "gatherSeconds", "map", "teams", "borderMinutes", "borderSize", "hearts", "naturalRegen", "headshots", "tracker", "combat", "twists")),
		of("pit", "Second chances", "Out? Win a duel in the sky and you're back in", "totem_of_undying", Group.FIGHTS, Goal.LAST_STANDING, 4, s -> {
			straight(s);
			s.secondChance = true;
			firstTo(s, 3);
		}, List.of("secondChance", "map", "lives", "gatherMode", "gatherSeconds", "starterGear", "matchMode", "matchTarget", "heroes", "combat", "twists")),
		of("swapped", "Swapped bags", "You pick it, somebody else gets it", "bundle", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			s.passItOn = true;
			s.gatherSeconds = 90;
			s.map = ArenaMap.VOTE;
			firstTo(s, 3);
		}, List.of("passItOn", "gatherSeconds", "map", "lives", "teams", "matchMode", "matchTarget", "combat", "twists")),
		of("loot", "Random loot", "Nobody knows what they'll get", "bundle", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			s.gatherMode = Settings.GatherMode.RANDOM;
			s.starterGear = Settings.StarterGear.FOOD;
			s.sameLoot = false;
			firstTo(s, 3);
		}, List.of("randomItems", "sameLoot", "map", "lives", "teams", "matchMode", "matchTarget", "combat", "twists")),
		of("hunt", "Chest hunt", "Start with nothing. Everything's in the chests", "chest", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			s.starterGear = Settings.StarterGear.NONE;
			s.lootChests = 18;
			s.borderMinutes = 4;
			s.borderDelay = 3;
			s.graceSeconds = 15;
		}, List.of("lootChests", "lootRefill", "map", "mapSize", "teams", "graceSeconds", "borderDelay", "borderMinutes", "heroes", "combat", "matchMode", "matchTarget", "twists")),
		of("chaos", "Chaos", "Three surprise twists, supply drops and worse", "firework_rocket", Group.FIGHTS, Goal.MOST_KILLS, 2, s -> {
			straight(s);
			s.randomTwists = 3;
			s.supplyMinutes = 2;
			s.chaos = Settings.Chaos.RANDOM;
			s.chaosSeconds = 30;
		}, List.of("randomTwists", "chaos", "chaosSeconds", "killTarget", "fightMinutes", "supplyMinutes", "map", "teams", "starterGear", "heroes", "twists")),
		of("oneshot", "One in the chamber", "One arrow, one kill", "arrow", Group.FIGHTS, Goal.ONE_SHOT, 2, Ready::straight, List.of("shotTarget", "map", "teams", "fightMinutes", "twists")),
		of("arms", "Arms race", "Every kill gives you a worse weapon", "wooden_sword", Group.FIGHTS, Goal.ARMS_RACE, 2, Ready::straight, List.of("weapons", "killsPerWeapon", "armsArmor", "map", "teams", "combat", "twists")),
		of("juggernaut", "Juggernaut", "One giant against everybody", "netherite_chestplate", Group.FIGHTS, Goal.JUGGERNAUT, 3, Ready::straight, with("hillSeconds", "juggernautHearts", "juggernautDamage", "juggernautSize")),
		of("assassins", "Assassins", "A secret target, and someone after you", "compass", Group.FIGHTS, Goal.ASSASSINS, 3, Ready::straight, with("assassinTarget")),
		of("moon", "Moon bash", "Hardly any gravity and huge knockback", "end_stone", Group.FIGHTS, Goal.LAST_STANDING, 2, s -> {
			straight(s);
			s.map = ArenaMap.MOON;
			s.twists.add(Twist.KNOCKBACK);
			s.twists.add(Twist.DOUBLE_JUMP);
			s.lives = 3;
		}, FIGHT),

		party("smash", "Knock-off", "Every hit throws you further", "mace", Goal.SMASH, 2, "lives", "teams"),
		party("spleef", "Spleef", "Dig the floor out from under them", "diamond_shovel", Goal.SPLEEF, 2, "floors"),
		party("sumo", "Sumo", "Push everyone off the ring", "slime_ball", Goal.SUMO, 2, "lives"),
		party("crumble", "Crumbling floor", "Never stop running", "sand", Goal.CRUMBLE, 2, "floors"),
		party("colors", "Color call", "Get to the right color in time", "pink_wool", Goal.COLORS, 2, "colorSeconds"),
		party("paint", "Paint war", "Cover the floor in your color", "brush", Goal.PAINT, 2, "teams", "fightMinutes"),
		party("rising", "Rising lava", "Climb, build and don't look down", "lava_bucket", Goal.RISING, 2, "lavaSeconds", "map"),
		party("potato", "Hot potato", "Pass it on before it blows up", "baked_potato", Goal.HOT_POTATO, 3, "fuseSeconds", "potatoSpeed", "map"),
		party("build", "Build battle", "Build it, then judge each other", "bricks", Goal.BUILD, 2, "fightMinutes"),

		of("mystery", "Murder mystery", "One of you did it", "spyglass", Group.SECRETS, Goal.MYSTERY, 3, Ready::straight, List.of("hunters", "goldForBow", "map", "fightMinutes", "twists")),
		of("props", "Prop hunt", "Hide as a block. Hold still", "barrel", Group.SECRETS, Goal.DISGUISE, 3, Ready::straight, List.of("hideSeconds", "hunters", "map", "fightMinutes", "twists")),
		of("infection", "Infection", "Get caught and you join them", "zombie_head", Group.SECRETS, Goal.INFECTION, 3, Ready::straight, with("firstInfected", "infectedSpeed")),
		of("freeze", "Freeze tag", "Thaw your friends before it's too late", "blue_ice", Group.SECRETS, Goal.FREEZE, 3, Ready::straight, List.of("hunters", "map", "fightMinutes", "twists")),

		of("boss", "Boss battle", "All of you against one giant", "wither_skeleton_skull", Group.TOGETHER, Goal.BOSS, 1, s -> {
			straight(s);
			s.lives = 3;
			s.starterGear = Settings.StarterGear.DIAMOND;
		}, List.of("boss", "bossHealth", "lives", "map", "gatherMode", "gatherSeconds", "starterGear", "heroes", "twists")),
		of("siege", "Monster siege", "Wave after wave. How long can you last?", "creeper_head", Group.TOGETHER, Goal.SIEGE, 1, s -> {
			straight(s);
			s.lives = 3;
		}, List.of("siegeWaves", "siegeBreak", "waveSize", "waveGrowth", "waveMonsters", "lives", "map", "gatherMode", "gatherSeconds", "starterGear", "heroes", "twists")),
		of("surprise", "Surprise me", "A different game and map every round", "ender_eye", Group.PARTY, Goal.RANDOM, 2, s -> {
			straight(s);
			s.map = ArenaMap.RANDOM;
			s.randomTwists = 1;
			s.matchMode = Settings.MatchMode.ROUNDS;
			s.matchTarget = 5;
		}, List.of("matchMode", "matchTarget", "randomTwists", "map", "starterGear", "heroes", "teams", "twists")));

	/** What's on the first page until someone picks their own. */
	static final List<String> FAVORITES = List.of("bedwars", "heroes", "quick", "smash", "mystery", "boss");

	public static Ready find(String key) {
		for (Ready r : ALL) if (r.key.equals(key)) return r;
		return null;
	}

	/** The game these settings are, or null when they've become something of their own. */
	public static Ready current(Settings s) {
		Ready r = find(s.game);
		return r != null && r.goal == s.goal ? r : null;
	}

	/** What to call these settings. */
	public static String name(Settings s) {
		Ready r = current(s);
		return r != null ? r.label : "My own mix";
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

	// Going from one to another

	private static JsonObject tree(Settings s) {
		return Settings.GSON.fromJson(s.toJson(), JsonObject.class);
	}

	/** Everything that's about how you play stays the same: who plays, what's banned, what's on screen. The rest starts over. */
	private static Settings base(Settings now, Ready ready) {
		JsonObject all = tree(now), fresh = tree(new Settings());
		for (String k : Options.gameKeys()) {
			all.remove(k);
			if (fresh.has(k)) all.add(k, fresh.get(k));
		}
		Settings s = Settings.fromJson(all.toString());
		if (ready != null) ready.makes.accept(s);
		return s.clamp();
	}

	/** What someone changed about the game they have now. */
	static JsonObject changes(Settings now) {
		JsonObject mine = tree(now), plain = tree(base(now, current(now))), changed = new JsonObject();
		for (String k : Options.gameKeys()) if (mine.has(k) && !Objects.equals(mine.get(k), plain.get(k))) changed.add(k, mine.get(k));
		return changed;
	}

	public static boolean changed(Settings now) {
		return !changes(now).isEmpty();
	}

	private static String keyOf(Settings now) {
		Ready r = current(now);
		return r == null ? "" : r.key;
	}

	/** Goes to this game, the way it was left. An empty key goes back to what someone put together by themselves. */
	public static Settings pick(Settings now, String key) {
		String was = keyOf(now);
		if (was.equals(key)) return now;
		JsonObject before = changes(now);
		Settings s = base(now, find(key));
		if (before.isEmpty()) s.tuned.remove(was);
		else s.tuned.put(was, before);
		JsonObject mine = s.tuned.get(key);
		if (mine != null) s = Menus.merge(s, mine);
		s.game = key;
		return s;
	}

	/** The same game, exactly the way it comes. */
	public static Settings fresh(Settings now) {
		Settings s = base(now, current(now));
		s.tuned.remove(keyOf(now));
		s.game = keyOf(now);
		return s;
	}

	/** On the first page, or not any more. */
	public static void star(Settings s, String key) {
		if (!s.starred.remove(key) && find(key) != null) s.starred.add(key);
	}

	public static List<Ready> favorites(Settings s) {
		return s.starred.stream().map(Ready::find).filter(Objects::nonNull).toList();
	}
}
