package dev.matchpoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Everything the host can choose. Saved on the host's computer and sent along when they press Go. {@link Options} says how each choice looks. */
public class Settings {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final int NO_MOB_LIMIT = 301;
	private static final int VERSION = 3;

	/** A choice with a name, and maybe an explanation. */
	public interface Named {
		String label();

		default String help() {
			return null;
		}
	}

	public enum Summary implements Named {
		OPEN("Opens by itself", "Shows up after the round's best moment."),
		CHAT("A button in chat", "One click in chat."),
		OFF("Off", null);

		public final String label, help;

		Summary(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum GatherMode implements Named {
		TIMER("Timer", "Grab all you can before time runs out."),
		ITEM_LIMIT("Item limit", "Pick a set number of items. It starts when everyone's ready."),
		LOADOUT("Loadouts", "Everyone gets a loadout you made."),
		KIT("Copy my kit", "Everyone gets a copy of what you're carrying now."),
		RANDOM("Random loot", "Everyone gets random items."),
		NOTHING("Only starter gear", "Everyone fights with just the starter gear.");

		public final String label;
		public final String help;

		GatherMode(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}

		/** Players choose their own items, so the item list and limits matter. */
		public boolean picking() {
			return this == TIMER || this == ITEM_LIMIT;
		}
	}

	/** How a round is won. */
	public enum Goal implements Named {
		LAST_STANDING(Kind.FIGHTS, "Last one standing", "Be the last player or team alive.", Rule.LIVES),
		MOST_KILLS(Kind.FIGHTS, "Most kills", "Get the most kills before time runs out. You always respawn.", Rule.ENDLESS),
		SKYWARS(Kind.FIGHTS, "Sky wars", "Everyone has an island with chests. Loot it, build across and be the last one alive.", ArenaMap.SKY_RING, 0, Rule.LIVES, Rule.NO_ITEMS),
		ONE_SHOT(Kind.FIGHTS, "One in the chamber", "Your one arrow kills with a single hit. Every kill gives you a new one.", Rule.ENDLESS, Rule.COUNTED, Rule.NO_ITEMS),
		ARMS_RACE(Kind.FIGHTS, "Arms race", "Every kill gives you the next, worse weapon. Get a kill with the last one to win.", Rule.ENDLESS, Rule.NO_ITEMS),
		JUGGERNAUT(Kind.FIGHTS, "Juggernaut", "One player is huge and strong. Kill them to become the juggernaut, and stay it long enough to win.", Rule.ENDLESS, Rule.COUNTED, Rule.SECONDS),
		ASSASSINS(Kind.FIGHTS, "Assassins", "You have a secret target. Only that kill counts. Then you get a new one.", Rule.ENDLESS, Rule.COUNTED),
		HILL(Kind.TAKE, "King of the hill", "Stand in the ring longer than anyone else. You always respawn.", Rule.ENDLESS, Rule.COUNTED, Rule.SECONDS),
		ZONES(Kind.TAKE, "Three zones", "Stand in a zone to take it. Every zone you own keeps earning points.", Rule.ENDLESS, Rule.COUNTED),
		FLAG(Kind.TAKE, "Capture the flag", "Grab the other team's flag and run it back to your base.", Rule.ENDLESS, Rule.COUNTED, Rule.TEAMS),
		KINGS(Kind.TAKE, "Protect the king", "You respawn as long as your king is alive. Kill the other king, then finish the team.", Rule.TEAMS),
		BEDWARS(Kind.TAKE, "Bed Wars", "You respawn as long as your bed stands. Buy gear, cross the void and break every other bed.", ArenaMap.BED_ISLANDS, 0, Rule.TEAMS, Rule.NO_ITEMS),
		BRIDGE(Kind.TAKE, "Bridge battle", "Cross the bridge and jump into their hole to score.", ArenaMap.BRIDGE_ISLES, 10, Rule.ENDLESS, Rule.COUNTED, Rule.TEAMS, Rule.NO_ITEMS),
		GEMS(Kind.TAKE, "Emerald rush", "Collect enough emeralds to win. If you die, you drop them all.", Rule.ENDLESS, Rule.COUNTED),
		HOT_POTATO(Kind.PARTY, "Hot potato", "Hit someone to pass on the potato before it explodes. Last one left wins.", Rule.NO_ITEMS),
		SMASH(Kind.PARTY, "Knock-off", "Knock everyone off the edge. The more hits you take, the further you fly.", ArenaMap.STAGE, 0, Rule.LIVES, Rule.NO_ITEMS),
		SUMO(Kind.PARTY, "Sumo", "Push everyone off the ring. It keeps shrinking.", ArenaMap.RING, 0, Rule.LIVES, Rule.NO_ITEMS),
		SPLEEF(Kind.PARTY, "Spleef", "Dig the snow away under the others. Fall through the last floor and you're out.", ArenaMap.SNOW_TOWER, 0, Rule.NO_ITEMS),
		CRUMBLE(Kind.PARTY, "Crumbling floor", "The floor falls away under your feet, so keep running.", ArenaMap.SAND_TOWER, 0, Rule.NO_ITEMS),
		COLORS(Kind.PARTY, "Color call", "Get to the right color before the rest of the floor vanishes. It gets faster.", ArenaMap.COLOR_FLOOR, 0, Rule.NO_ITEMS),
		PAINT(Kind.PARTY, "Paint war", "Every block you walk on turns your color. Paint the most to win.", ArenaMap.WHITE_HALL, 3, Rule.ENDLESS, Rule.COUNTED, Rule.NO_ITEMS),
		RISING(Kind.PARTY, "Rising lava", "The lava keeps rising. Climb, build and knock the others in."),
		BUILD(Kind.PARTY, "Build battle", "Everyone builds the same thing. Then you visit every plot and give stars.", ArenaMap.PLOTS, 3, Rule.ENDLESS, Rule.COUNTED, Rule.NO_ITEMS),
		SOCCER(Kind.SPORT, "Slime soccer", "Walk into the ball to dribble, and swing at it to shoot.", ArenaMap.STADIUM, 5, Rule.ENDLESS, Rule.COUNTED, Rule.TEAMS, Rule.NO_ITEMS),
		DODGEBALL(Kind.SPORT, "Dodgeball", "One hit and you're out. Catch the ball, and whoever threw it is out.", ArenaMap.COURT, 0, Rule.LIVES, Rule.TEAMS, Rule.NO_ITEMS),
		BOATS(Kind.SPORT, "Boat race", "Race over the ice. The boxes help you, or hurt someone else.", ArenaMap.ICE_TRACK, 6, Rule.ENDLESS, Rule.NO_ITEMS),
		LASER(Kind.SPORT, "Laser tag", "Lasers hit at once and bounce off mirrors. Three hits is a tag.", ArenaMap.LASER_HALL, 4, Rule.ENDLESS, Rule.COUNTED, Rule.NO_ITEMS),
		ANVILS(Kind.PARTY, "Anvil rain", "Anvils fall wherever the floor turns red. The third hit is the last. You can shove.", ArenaMap.ANVIL_YARD, 0, Rule.LIVES, Rule.NO_ITEMS),
		SIMON(Kind.PARTY, "Simon says", "Do what Simon says, and nothing else. Three mistakes and you're out.", ArenaMap.COLOR_FLOOR, 0, Rule.NO_ITEMS),
		GLASS(Kind.PARTY, "Glass bridge", "Only one pane in each row holds. Be the first one across.", ArenaMap.GLASS_BRIDGE, 4, Rule.ENDLESS, Rule.NO_ITEMS),
		INFECTION(Kind.SECRETS, "Infection", "One player starts infected. Whoever dies joins them. Survive until time runs out.", null, 5, Rule.ENDLESS, Rule.SIDES),
		FREEZE(Kind.SECRETS, "Freeze tag", "Taggers freeze whoever they hit. Stand next to a frozen friend to free them.", null, 4, Rule.ENDLESS, Rule.SIDES, Rule.NO_ITEMS),
		DISGUISE(Kind.SECRETS, "Prop hunt", "Hiders turn into blocks. Seekers have to find them all.", null, 5, Rule.SIDES, Rule.NO_ITEMS),
		MYSTERY(Kind.SECRETS, "Murder mystery", "One of you is secretly the murderer. Collect gold for a bow and work out who it is.", null, 5, Rule.SIDES, Rule.NO_ITEMS),
		SIEGE(Kind.TOGETHER, "Monster siege", "All of you against waves of monsters. Survive them all.", Rule.LIVES, Rule.SIDES, Rule.TOGETHER),
		BOSS(Kind.TOGETHER, "Boss battle", "All of you against one giant boss. It gets angrier as it loses health.", Rule.LIVES, Rule.SIDES, Rule.TOGETHER),
		RANDOM(Kind.ANY, "Random game", "A different game every round.", null, 5, Rule.LIVES);

		/** What the list of goals is grouped by. */
		public enum Kind {
			FIGHTS("Fights"), TAKE("Take and hold"), PARTY("Party games"), SPORT("Sports"), SECRETS("Hide and bluff"), TOGETHER("All together"), ANY("Anything");

			public final String label;

			Kind(String label) {
				this.label = label;
			}
		}

		enum Rule {
			/** Nobody is ever out. */
			ENDLESS,
			/** The number of lives matters. */
			LIVES,
			/** Makes no sense without teams, so there are always at least two. */
			TEAMS,
			/** Makes its own sides. */
			SIDES,
			/** Everyone is on the same side. */
			TOGETHER,
			/** Won by collecting something, which the round keeps count of for every side. */
			COUNTED,
			/** What's collected is seconds. */
			SECONDS,
			/** Hands out everything you need. */
			NO_ITEMS
		}

		public final Kind kind;
		public final String label;
		public final String help;
		/** The place it's played in when it brings its own, or null. */
		public final ArenaMap arena;
		/** How long it lasts when no time is set, or 0 when it ends by itself. */
		public final int minutes;
		private final Set<Rule> rules;

		Goal(Kind kind, String label, String help, Rule... rules) {
			this(kind, label, help, null, 0, rules);
		}

		Goal(Kind kind, String label, String help, ArenaMap arena, int minutes, Rule... rules) {
			this.kind = kind;
			this.label = label;
			this.help = help;
			this.arena = arena;
			this.minutes = minutes;
			this.rules = Set.of(rules);
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}

		boolean is(Rule rule) {
			return rules.contains(rule);
		}

		public boolean counted() {
			return is(Rule.COUNTED);
		}

		public boolean timed() {
			return is(Rule.SECONDS);
		}

		public boolean needsTeams() {
			return is(Rule.TEAMS);
		}

		public boolean noTeams() {
			return is(Rule.SIDES);
		}

		public boolean together() {
			return is(Rule.TOGETHER);
		}

		/** Whether it's any good with two sides and nobody else, as in a tournament. */
		public boolean duels() {
			return !together() && kind != Kind.SECRETS && this != BUILD;
		}

		/** The goal decides what you carry when you come back. */
		public boolean ownGear() {
			return is(Rule.NO_ITEMS) || this == INFECTION;
		}

		static List<Goal> in(Kind kind) {
			return java.util.Arrays.stream(values()).filter(g -> g.kind == kind).toList();
		}
	}

	public enum MatchMode implements Named {
		SINGLE("Just one round", null),
		ROUNDS("Set number of rounds", "The best total after these rounds wins. A tie means an extra round."),
		FIRST_TO("First to a score", "Play until someone reaches the score."),
		KNOCKOUT("Tournament", "One duel at a time while everyone else watches. The winner goes on.");

		public final String label;
		public final String help;

		MatchMode(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** What decides a match. */
	public enum WinBy implements Named {
		WINS("Rounds won", null),
		KILLS("Most kills", "Kills from all rounds."),
		POINTS("Points", "Points for your place and your kills."),
		SURVIVAL("Longest alive", "Time alive in all rounds."),
		DAMAGE("Most damage", "Damage to other players in all rounds.");

		public final String label;
		public final String help;

		WinBy(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** What helps whoever is behind. */
	public enum Underdog implements Named {
		HEARTS("Extra hearts", null),
		SPEED("Speed", null),
		DAMAGE("Stronger hits", null);

		public final String label;
		public final String help;

		Underdog(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** What happens to your items when you die and come back. */
	public enum AfterDying implements Named {
		REFILL("Fresh gear", "You respawn with the gear you started with."),
		KEEP("Keep items", "You respawn with everything you had."),
		DROP("Lose items", "Your items drop. You respawn with the starter gear.");

		public final String label;
		public final String help;

		AfterDying(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Health for a kill. */
	public enum Healing implements Named {
		NONE("Off", null),
		SOME("Some hearts", null),
		FULL("To full health", null);

		public final String label;
		public final String help;

		Healing(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Something handed out for a kill. */
	public enum KillItem implements Named {
		NONE("Nothing", null),
		PICKED("Items you pick", null),
		ONE_OF("One of your picks", "One of them, at random."),
		RANDOM("Random item", null);

		public final String label;
		public final String help;

		KillItem(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}

		public boolean picked() {
			return this == PICKED || this == ONE_OF;
		}
	}

	/** A short boost for a kill. */
	public enum KillEffect implements Named {
		NONE("Off", null),
		SPEED("Speed", null),
		STRENGTH("Strength", null),
		RESISTANCE("Resistance", null),
		REGENERATION("Regeneration", null),
		INVISIBILITY("Invisibility", "Armor and held items still show."),
		ABSORPTION("Golden hearts", null),
		JUMP("Jump boost", null);

		public final String label;
		public final String help;

		KillEffect(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum StarterGear implements Named {
		NONE("Nothing", null),
		FOOD("Food", "16 steak for everyone."),
		IRON("Iron set", "Iron armor, sword, shield, bow and food. Armor you already wear stays on."),
		DIAMOND("Diamond set", "Diamond armor, sword, shield, bow and food. Armor you already wear stays on."),
		CUSTOM("Items you pick", null);

		public final String label;
		public final String help;

		StarterGear(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** What everyone wears in an arms race. */
	public enum ArmsArmor implements Named {
		NONE("None", null),
		LEATHER("Leather", null),
		CHAIN("Chainmail", null),
		IRON("Iron", null),
		DIAMOND("Diamond", null);

		public final String label;
		public final String help;

		ArmsArmor(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum ListMode { BAN, ONLY_ALLOW }

	public enum Difficulty implements Named {
		PEACEFUL("Peaceful", null),
		EASY("Easy", null),
		NORMAL("Normal", null),
		HARD("Hard", null);

		public final String label;
		public final String help;

		Difficulty(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum Time implements Named {
		KEEP("Don't change", null),
		FITS("Fits the map", "The time each map looks best at."),
		DAY("Always day", null),
		NIGHT("Always night", null),
		CYCLE("Day and night", null);

		public final String label;
		public final String help;

		Time(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum Weather implements Named {
		KEEP("Don't change", null),
		CLEAR("Clear", null),
		RAIN("Rain", null),
		THUNDER("Thunder", null);

		public final String label;
		public final String help;

		Weather(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** What comes in a wave. */
	public enum Monsters implements Named {
		MIXED("A mix", "Husks and spiders, later vindicators too."),
		ZOMBIES("Zombies", null),
		SKELETONS("Skeletons", null),
		SPIDERS("Spiders", null),
		CREEPERS("Creepers", null),
		ILLAGERS("Pillagers", "Pillagers and vindicators."),
		NETHER("Nether mobs", "Blazes, wither skeletons and piglin brutes.");

		public final String label;
		public final String help;

		Monsters(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Who you fight in a boss battle. */
	public enum BossKind implements Named {
		RANDOM("Random", null),
		COLOSSUS("The Colossus", "A giant of iron. Slow, but its slams shake the ground."),
		BROODMOTHER("The Broodmother", "A giant spider that leaps far and calls her young."),
		WARLORD("The Warlord", "A huge brute that charges at you and brings guards."),
		FROST_KING("The Frost King", "Shoots from far away, freezes the ground and calls hail.");

		public final String label;
		public final String help;

		BossKind(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum SupplyLoot implements Named {
		USEFUL("Useful things", "Weapons, armor, potions and food."),
		ANYTHING("Anything", null),
		PICKED("Items you pick", null);

		public final String label;
		public final String help;

		SupplyLoot(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Whose settings friends change. */
	public enum MenuKind implements Named {
		SHARED("Shared", "Friends change the same settings as you."),
		OWN("One for each", "Friends start from a copy of yours. Yours never change.");

		public final String label;
		public final String help;

		MenuKind(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** How good the bots are. */
	public enum BotSkill implements Named {
		EASY("Easy", "They miss a lot and turn slowly."),
		NORMAL("Normal", "About as good as most people."),
		HARD("Hard", "They block, combo and hardly miss."),
		INSANE("Insane", "As good as they get. Good luck!"),
		MIXED("A bit of everything", "Every bot is as good as it is.");

		public final String label, help;

		BotSkill(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Which fighting it is: the one from before 1.9, or today's. */
	public enum Pvp implements Named {
		FITS("What fits", "1.8.9 in Bed Wars, modern in everything else."),
		MODERN("Modern", "Like the game today: hits charge up and axes break shields."),
		OLD("1.8.9", "The old way: click fast, block with your sword, and combo.");

		public final String label, help;

		Pvp(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** How far a hit throws someone. */
	public enum Knockback implements Named {
		NONE("None", null), LESS("Less", null), NORMAL("Normal", null), MORE("More", null), HUGE("Huge", null);

		public final String label, help;

		Knockback(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** Who plays against whom in Bed Wars. */
	public enum BedLineup implements Named {
		FITS("Fits who's here", 0, 0), S2("1v1", 2, 1), S3("1v1v1", 3, 1), S4("1v1v1v1", 4, 1), S5("5 solo", 5, 1), S6("6 solo", 6, 1), S7("7 solo", 7, 1), S8("8 solo", 8, 1), S9("9 solo", 9, 1), S10("10 solo", 10, 1),
		D2("2v2", 2, 2), D3("2v2v2", 3, 2), D4("2v2v2v2", 4, 2), D5("2v2v2v2v2", 5, 2), T2("3v3", 2, 3), T3("3v3v3", 3, 3), T4("3v3v3v3", 4, 3), Q2("4v4", 2, 4), Q3("4v4v4", 3, 4), Q4("4v4v4v4", 4, 4), P2("5v5", 2, 5);

		public final String label;
		public final int teams, size;

		BedLineup(String label, int teams, int size) {
			this.label = label;
			this.teams = teams;
			this.size = size;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return this == FITS ? "Everyone alone up to 5 players, then teams of two, then four big teams." : (size == 1 ? "Everyone for themselves" : teams + " teams of " + size) + ". With more or fewer players, the teams are filled as evenly as they can be.";
		}
	}

	/** How fast the forges and generators are. */
	public enum BedSpeed implements Named {
		SLOW("Slow", 0.6), NORMAL("Normal", 1), FAST("Fast", 2), CRAZY("Crazy", 5);

		public final String label;
		final double factor;

		BedSpeed(String label, double factor) {
			this.label = label;
			this.factor = factor;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return this == NORMAL ? "The way Bed Wars is usually played." : factor < 1 ? "Every ingot counts." : "About " + Math.round(factor) + " times as much of everything.";
		}
	}

	/** How soon generators get better, beds break and dragons come. */
	public enum BedPace implements Named {
		NORMAL("Normal", 1), QUICK("Quick", 0.5), RUSH("Rush", 0.25);

		public final String label;
		final double factor;

		BedPace(String label, double factor) {
			this.label = label;
			this.factor = factor;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return "Something every " + (factor == 1 ? "6 minutes" : factor == 0.5 ? "3 minutes" : "90 seconds") + ". All beds break after " + (factor == 1 ? "30" : factor == 0.5 ? "15" : "7 and a half") + " minutes.";
		}
	}

	/** What the last page of the Bed Wars shop sells. */
	public enum Rotating implements Named {
		WEEKLY("This week's", "Two items a week, sometimes an upgrade."), ALL("All of them", null), NONE("None", null);

		public final String label, help;

		Rotating(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum BedDistance implements Named {
		CLOSE("Close", 0.86), NORMAL("Normal", 1), FAR("Far", 1.3);

		public final String label;
		final double factor;

		BedDistance(String label, double factor) {
			this.label = label;
			this.factor = factor;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return "How far apart the islands are.";
		}
	}

	public enum BedCover implements Named {
		NONE("Nothing", null), WOOL("Wool", null), FORT("A small fort", "Wood, wool and end stone. For longer games.");

		public final String label, help;

		BedCover(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum BedStart implements Named {
		NOTHING("Nothing", "A wooden sword."), SOME("A head start", "24 iron and 6 gold."), RICH("Loaded", "64 iron, 32 gold, 8 diamonds and 4 emeralds.");

		public final String label, help;

		BedStart(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum MapSize implements Named {
		AUTO("Auto", 40), SMALL("Small", 24), MEDIUM("Medium", 40), LARGE("Large", 64), CUSTOM("Your own", 40);

		public final String label;
		/** Blocks from the middle to the wall. */
		public final int radius;

		MapSize(String label, int radius) {
			this.label = label;
			this.radius = radius;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return this == AUTO ? "Picks a size that fits the number of players." : this == CUSTOM ? "Set the exact size." : radius * 2 + " blocks across. Players start evenly spaced around it.";
		}

		/** Keeps players close enough to find each other. */
		static MapSize fitting(int players) {
			return players <= 3 ? SMALL : players <= 7 ? MEDIUM : LARGE;
		}
	}

	/** When players are outlined through walls. */
	public enum Reveal implements Named {
		NEVER("Never", null),
		FLASHING("Flashing", "Everyone shows through walls for a moment, now and then."),
		LAST_TWO("Last two", "The last two players show through walls."),
		LEADER("The leader", "Whoever is winning shows through walls."),
		ALWAYS("Always", "Everyone shows through walls.");

		public final String label;
		public final String help;

		Reveal(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	// Round
	/** 0 for settings saved before version 1.2. See {@link #update}. */
	public int version = 0;
	public MatchMode matchMode = MatchMode.SINGLE;
	public enum Chaos implements Named {
		OFF("Off", null),
		CROWD("Spectators vote", "Spectators vote on what happens next, like meteors or moon gravity."),
		RANDOM("Random", "Something random happens now and then.");

		public final String label;
		public final String help;

		Chaos(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum Cards implements Named {
		OFF("Off", null),
		LOSERS("All but the winner", "Everyone except the winner picks 1 of 3 cards after a round. Cards make you stronger for the match."),
		EVERYONE("Everyone", "Everyone picks 1 of 3 cards after a round. Cards make you stronger for the match.");

		public final String label;
		public final String help;

		Cards(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public enum Heroes implements Named {
		OFF("Off", null),
		CHOOSE("Everyone picks", "Pick one of 21 heroes. F uses your power. Fighting charges a bigger one."),
		RANDOM("Random heroes", "A random hero every round. F uses your power. Fighting charges a bigger one.");

		public final String label;
		public final String help;

		Heroes(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	public Heroes heroes = Heroes.OFF;
	/** Sudden things in the middle of a fight, and who decides about them. */
	public Chaos chaos = Chaos.CROWD;
	public int chaosSeconds = 45;
	/** Who picks a card between the rounds of a match. */
	public Cards cards = Cards.LOSERS;
	/** The number of rounds, or the score to reach. */
	public int matchTarget = 3;
	/** In a tournament: how many fight on each side, and how many rounds one of them has to win to go on. */
	public int duelSize = 1;
	public int duelWins = 1;
	/** The two who lost the semifinals fight once more. */
	public boolean bracketThird = true;
	/** The best ones only meet late. Off: pure luck. */
	public boolean bracketSeeded = true;
	public WinBy winBy = WinBy.WINS;
	public int breakSeconds = 10;
	/** The winner shows for two seconds, and then the next round starts. */
	public boolean fastRounds = false;
	/** Extra hearts for whoever has won fewer rounds. */
	public boolean underdog = false;
	public Underdog underdogHelp = Underdog.HEARTS;
	/** Extra hearts for every round win behind the best, and the most there can be. */
	public int underdogHearts = 1;
	public int underdogMaxHearts = 5;
	/** The same, as a percentage, for the other kinds of help. */
	public int underdogPercent = 10;
	public int underdogMaxPercent = 50;
	/** For a match won by points. */
	public int pointsFirst = 3;
	public int pointsSecond = 2;
	public int pointsThird = 1;
	public int pointsKill = 1;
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
	/** How long players have to choose their own loadout. */
	public int chooseSeconds = 30;
	/** Player id to loadout id. */
	public Map<String, String> loadoutPicks = new LinkedHashMap<>();
	/** Filled in when a round starts, and in saved setups. The host's computer keeps the real collection. */
	public List<Loadout> loadouts = new ArrayList<>();
	public boolean cleanBeforeFight = true;
	public boolean autoReset = true;
	/** After the game, the world goes back by itself after this long. 0 leaves it to the owner. */
	public int tidySeconds = 0;
	public boolean returnItems = true;

	// Items
	public ListMode listMode = ListMode.BAN;
	public Set<String> items = new TreeSet<>(ItemGroups.OPERATOR_ITEMS);
	public boolean noEnchantments = false;
	/** Most slots one kind of item may fill. 0 means no limit. */
	public int maxSameItem = 0;

	// Fight
	public Goal goal = Goal.LAST_STANDING;
	/** Seconds to hold the hill, or to be the juggernaut. */
	public int hillSeconds = 60;
	public int hillRadius = 4;
	/** Seconds before the ring moves somewhere else. 0 means it stays in the middle. */
	public int hillMoveSeconds = 0;
	/** Kills that end a round early. 0 means only time does. */
	public int killTarget = 0;
	public int assassinTarget = 5;
	public int flagTarget = 3;
	public int flagSlow = 10;
	public boolean flagOutline = true;
	/** How long a flag lies where its carrier died before it goes home, or 0 to go at once. */
	public int flagGround = 15;
	/** A team can only score while its own flag is home. */
	public boolean flagHome = false;
	public int kingHearts = 10;
	public boolean kingOutline = true;
	public int gemTarget = 10;
	/** Seconds between new emeralds. */
	public int gemSeconds = 5;
	public int fuseSeconds = 30;
	public int potatoSpeed = 20;
	public int juggernautHearts = 10;
	public int juggernautDamage = 50;
	public int juggernautSize = 30;
	/** 0 means one for every five players. */
	public int firstInfected = 0;
	public int infectedSpeed = 15;
	public int zoneTarget = 100;
	public int goalTarget = 3;
	public int laserTarget = 15;
	public int bridgeTarget = 5;
	public int raceLaps = 3;
	public int zoneRadius = 3;
	/** Kills to win one in the chamber. */
	public int shotTarget = 10;
	/** Floors above each other in spleef and crumbling floor. */
	public int floors = 3;
	/** How long there is to reach the first color. It gets shorter every time. */
	public int colorSeconds = 6;
	/** Taggers, seekers or murderers. 0 means it fits the number of players. */
	public int hunters = 0;
	/** How long hiders have before the seekers come. */
	public int hideSeconds = 30;
	/** Gold for a bow in a murder mystery. */
	public int goldForBow = 10;
	/** Seconds between two layers of lava. */
	public int lavaSeconds = 8;
	public BossKind boss = BossKind.RANDOM;
	/** In percent. It already grows with the number of players. */
	public int bossHealth = 100;
	public int siegeWaves = 10;
	public int siegeBreak = 10;
	/** How many weapons there are in an arms race. */
	public int weapons = 8;
	public int killsPerWeapon = 1;
	public ArmsArmor armsArmor = ArmsArmor.CHAIN;
	/** Seconds you watch before coming back. */
	public int respawnSeconds = 0;
	/** How long nobody can hurt you after coming back. */
	public int safeSeconds = 3;
	/** Someone who joins during a round can play right away, in goals where you keep coming back. */
	public boolean lateJoin = false;
	/** How long a place is kept for someone who loses their connection in the fight. 0 means they're out right away. */
	public int rejoinSeconds = 30;
	/** Instead of judging when time is up, close the border in on everyone. */
	public boolean suddenDeath = true;
	public int suddenSeconds = 90;
	/** All of these at the same time. */
	public Set<Twist> twists = new LinkedHashSet<>();
	/** Built maps that never come up by themselves, in a vote or as a surprise. */
	public Set<ArenaMap> mapsOut = new LinkedHashSet<>();
	/** A new random twist this often, in the middle of the fight. 0 means never. */
	public int twistMinutes = 0;
	/** How many more to pick at random every round. */
	public int randomTwists = 0;
	/** How strong or how often, for twists where that was changed. */
	public Map<Twist, Integer> twistPower = new LinkedHashMap<>();
	/** Off means nobody can place or break blocks while fighting. */
	public boolean building = true;
	public AfterDying afterDying = AfterDying.REFILL;
	/** Whether players who are out for good leave their items behind. */
	/** Watchers float around as their own head, for everyone. */
	public boolean showWatchers = true;
	/** A small stone with last words where someone went down. */
	public boolean gravestones = true;
	/** Every swing throws a harmless snowball in the break between two rounds. */
	public boolean breakSnow = true;
	/** What someone picks while gathering goes to someone else. */
	public boolean passItOn;
	/** Whoever is out fights one more time, above the map, to get back in. */
	public boolean secondChance;
	public boolean dropLoot = true;
	public StarterGear starterGear = StarterGear.FOOD;
	public List<JsonElement> starterItems = new ArrayList<>();
	/** Mix the teams again every round of a match. */
	public boolean newTeams = false;
	public ArenaMap map = ArenaMap.MY_WORLD;
	/** The ones people built themselves that can't come up by themselves, by name. */
	public Set<String> ownOut = new LinkedHashSet<>();
	/** Which of the maps people built themselves, by its name, or nothing. */
	public String ownMap = "";
	public MapSize mapSize = MapSize.AUTO;
	/** For {@link MapSize#CUSTOM}, from the middle to the wall. */
	public int mapRadius = 40;
	/** When players vote for the map. */
	public int voteSeconds = 20;
	public int voteMaps = 4;
	public int spacing = 24;
	public int countdown = 3;
	public int fightMinutes = 0;
	public int lives = 1;
	public int teams = 0;
	public boolean friendlyFire = false;
	/** Players the computer plays, how good they are, and whether every friend takes the place of one. */
	public int bots = 0;
	public BotSkill botSkill = BotSkill.NORMAL;
	public boolean botsMakeRoom = true;
	/** All of the people on one team, all of the bots on the other. */
	public boolean botsTogether = false;
	public int graceSeconds = 0;
	public int hearts = 10;
	public int borderMinutes = 0;
	/** How small the shrinking border gets, in blocks. */
	public int borderSize = 10;
	/** Minutes before it starts to move. */
	public int borderDelay = 0;
	public Reveal reveal = Reveal.NEVER;
	public int flashSeconds = 60;
	public int flashCount = 3;
	/** Everyone gets a compass that points at the nearest enemy. */
	public boolean tracker = false;
	/** Rewards come with every kill, or every second, third and so on. */
	public int killEvery = 1;
	public Healing healing = Healing.NONE;
	/** Hearts given back for a kill. */
	public int healOnKill = 5;
	public KillItem killItem = KillItem.NONE;
	public List<JsonElement> killItems = new ArrayList<>(List.of(Stacks.of("golden_apple", 1)));
	public KillEffect killEffect = KillEffect.NONE;
	public int killEffectSeconds = 10;
	public int killEffectLevel = 1;
	/** Minutes between chests in the middle. 0 means none. */
	public int supplyMinutes = 0;
	/** Chests with loot all over the map from the start. 0 means none. */
	public int lootChests = 0;
	/** Minutes until they're filled again. 0 means never. */
	public int lootRefill = 3;
	public boolean supplyAnywhere = false;
	public SupplyLoot supplyLoot = SupplyLoot.USEFUL;
	public int supplyCount = 6;
	public List<JsonElement> supplyItems = new ArrayList<>();
	/** Killing someone on a streak pays extra. */
	public boolean bounty = false;
	public int bountyStreak = 3;
	public List<JsonElement> bountyItems = new ArrayList<>(List.of(Stacks.of("golden_apple", 2)));
	/** Pays the items again for every kill beyond the streak. */
	public boolean bountyGrows = false;
	public boolean bountyOutline = false;
	/** Killed players drop their head. */
	public boolean trophies = false;
	public boolean useHandicaps = false;
	/** Player id to extra hearts, or fewer when negative. */
	public Map<String, Integer> handicaps = new LinkedHashMap<>();
	public boolean useDamageHandicaps = false;
	/** Player id to how much harder they hit, in percent. */
	public Map<String, Integer> damageHandicaps = new LinkedHashMap<>();
	/** Player id to team number. Everyone else is spread evenly. */
	public Map<String, Integer> teamPicks = new LinkedHashMap<>();

	// Rules
	public boolean pvp = true;
	/** Hits are always at full strength, like in old versions of the game. */
	public boolean noCooldown = false;
	public boolean showHealth = false;
	public boolean lightning = false;
	public boolean heartbeat = true;
	public boolean glowDrops = true;
	public boolean hitInfo = true;
	public boolean watcherNightVision = true;
	public boolean bigMoments = true;
	/** The last blow of a round in slow motion. */
	public boolean slowFinish = true;
	/** Fire at the feet of whoever is on a streak. */
	public boolean streakFlames = true;
	public boolean safeTimer = true;
	public boolean killFeed = true;
	public boolean warnings = true;
	public boolean followKiller = true;
	public boolean teamChatDefault;
	/** While a fight is on, what players who are out say only reaches others who are out or watching. */
	public boolean quietWatchers;
	public boolean tabInfo = true;
	public boolean headsUp = true;
	public boolean pointTheWay = true;
	public boolean autoArmor = true;
	public boolean naturalRegen = true;
	public boolean hunger = true;
	public boolean fallDamage = true;
	public boolean fireDamage = true;
	public boolean fireSpread = true;
	public boolean tntExplodes = true;
	public boolean locatorBar = true;
	public boolean scoreboard = true;
	public Difficulty difficulty = Difficulty.NORMAL;
	public Time time = Time.FITS;
	public Weather weather = Weather.CLEAR;

	// Mobs
	public int maxMobs = 70;
	public boolean hostileMobs = true;
	public boolean passiveMobs = true;
	public boolean mobGriefing = true;
	/** Minutes between waves of monsters. 0 means none. */
	public int waveMinutes = 0;
	/** Monsters in the first wave, and how many more come every time. */
	public int waveSize = 6;
	public int waveGrowth = 2;
	public Monsters waveMonsters = Monsters.MIXED;

	// Fun with friends
	/** Players see whoever watches as a floating head. */
	/** What the list at the side shows. */
	public boolean boardTeams = true;
	public boolean boardPlaces = true;
	public boolean boardStreaks = true;
	/** What happens next and when, at the bottom of the scoreboard. */
	public boolean boardNext = true;
	public boolean boardDeaths = false;
	/** First blood, revenge kills and the round's best moments in chat. */
	public boolean shoutOuts = true;
	/** After a round, everyone can vote to play again. It starts once all of them want it. */
	public boolean rematch = true;
	/** After a round, everyone sees its best moment again, in slow motion. */
	public boolean highlights = true;
	/** Before a round, a camera flies around the map. */
	public boolean flyover = true;
	/** What happens with the summary after a round, and after a match. */
	public Summary roundSummary = Summary.OPEN;
	public Summary matchSummary = Summary.OPEN;
	/** Seconds until one that opened by itself closes again. 0 to stay. */
	public int summarySeconds = 25;
	/** What's on them, in this order. */
	public List<Recap.Part> roundParts = new ArrayList<>(Recap.ROUND);
	public List<Recap.Part> matchParts = new ArrayList<>(Recap.MATCH);
	/** The numbers in everyone's line, in this order. */
	public List<Recap.Column> summaryColumns = new ArrayList<>(Recap.COLUMNS);
	/** How everyone did, in chat too. */
	public boolean resultsInChat = true;
	/** Which of someone's own presets these settings came from, or nothing. */
	public String preset = "";
	public Knockback knockback = Knockback.NORMAL;
	/** How hard swords and fists hit, in percent. */
	public int meleePercent = 100;
	/** How hard arrows hit, in percent. */
	public int arrowPercent = 100;
	/** An arrow to the head does half more. */
	public boolean headshots = false;
	/** How far away someone can be hit, in tenths of a block more than normal. */
	public int reachMore = 0;
	public boolean shields = true;
	public boolean totems = true;
	/** Seconds between two ender pearls, or 0 for the usual. */
	public int pearlSeconds = 0;
	/** Seconds between two golden apples, or 0 for none. */
	public int appleSeconds = 0;
	/** Golden hearts everyone starts every life with. */
	public int goldenHearts = 0;
	/** Modern fighting, or the one from 1.8.9. */
	public Pvp combat = Pvp.FITS;
	public BedLineup bedLineup = BedLineup.FITS;
	public BedPlan.Theme bedTheme = BedPlan.Theme.RANDOM;
	/** The map somebody built that Bed Wars is on, when that's what was chosen. */
	public String bedMap = "";
	public BedSpeed bedSpeed = BedSpeed.NORMAL;
	public BedPace bedPace = BedPace.NORMAL;
	public BedDistance bedDistance = BedDistance.NORMAL;
	public BedCover bedCover = BedCover.NONE;
	public BedStart bedStart = BedStart.NOTHING;
	public Rotating bedExtras = Rotating.WEEKLY;
	public int bedRespawn = 5;
	/** How high above the islands anyone can build. */
	public int bedHeight = 24;
	/** There's a bridge from every island to the middle from the start. */
	public boolean bedBridges = false;
	/** Teammates who stand on the forge together each get all of it. */
	public boolean bedShare = true;
	/** Pickaxes and axes don't get worse when someone dies. */
	public boolean bedKeepTools = false;
	/** Everything in the shops costs half. */
	public boolean bedSale = false;
	/** All beds break at some point, so no game goes on forever. */
	public boolean bedGone = true;
	public boolean bedDragons = true;
	/** Teams are made so that whoever wins most, by the records in this world, is spread out. */
	public boolean fairTeams = false;
	/** Everyone can say which team they want to be on. */
	public boolean pickTeams = true;

	/** Player ids that watch instead of playing. */
	public Set<String> spectators = new LinkedHashSet<>();

	// Owner: what friends may do. Friends never see or change these.
	/** Lets friends open a menu of their own, also without the mod. */
	public boolean friendsMenu = false;
	public MenuKind menuKind = MenuKind.SHARED;
	/** For everyone who isn't in the maps below. */
	public boolean allMayChange = true;
	public boolean allMayStart = true;
	/** Player id to whether they may change settings, or start games. */
	public Map<String, Boolean> mayChange = new LinkedHashMap<>();
	public Map<String, Boolean> mayStart = new LinkedHashMap<>();
	/** Whoever may start games may also pause, stop and reset them. */
	public boolean startersStop = true;
	/** The owner has to agree before a friend's game starts. */
	public boolean askFirst = false;

	/** The fields only the owner decides about. */
	static final Set<String> OWNER_ONLY = Set.of("friendsMenu", "menuKind", "allMayChange", "allMayStart", "mayChange", "mayStart", "startersStop", "askFirst");

	public boolean mayChange(String id) {
		return friendsMenu && mayChange.getOrDefault(id, allMayChange);
	}

	public boolean mayStart(String id) {
		return friendsMenu && mayStart.getOrDefault(id, allMayStart);
	}

	/** Takes over what the owner decided about friends from other settings. */
	public Settings keepOwner(Settings from) {
		try {
			for (Field field : fields()) if (OWNER_ONLY.contains(field.getName())) field.set(this, field.get(from));
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}
		return this;
	}

	public String toJson() {
		version = VERSION;
		return GSON.toJson(this);
	}

	public Settings copy() {
		return fromJson(toJson());
	}

	/** Reads settings, falling back to defaults for anything missing or broken. */
	public static Settings fromJson(String json) {
		Settings settings = null;
		try {
			JsonObject object = GSON.fromJson(json, JsonObject.class);
			settings = GSON.fromJson(object, Settings.class);
			if (settings != null && settings.version < VERSION) settings.update(object);
		} catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e) {
			Matchpoint.LOGGER.warn("Could not read Matchpoint settings, using defaults", e);
			settings = null;
		}
		return (settings == null ? new Settings() : settings).clamp();
	}

	/** Carries over choices from older versions that are stored differently now. */
	private void update(JsonObject old) {
		if (version < 2) {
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
		// Before 1.4 there was one twist at a time, and rewards were fixed.
		if (old.has("twist") && twists != null) {
			String twist = old.get("twist").getAsString();
			if (twist.equals("RANDOM")) randomTwists = 1;
			for (Twist t : Twist.values()) if (t.name().equals(twist)) twists.add(t);
		}
		if (healOnKill > 0 && old.has("healOnKill")) healing = Healing.SOME;
		else healOnKill = new Settings().healOnKill;
		String item = old.has("killItem") ? old.get("killItem").getAsString() : "";
		if (item.equals("GOLDEN_APPLE")) killItem = KillItem.PICKED;
		if (item.equals("ARROWS")) {
			killItem = KillItem.PICKED;
			killItems = new ArrayList<>(List.of(Stacks.of("arrow", 16)));
		}
		if (handicaps != null && !handicaps.isEmpty()) useHandicaps = true;
		if (old.has("maxMobs") && old.get("maxMobs").getAsInt() == 201) maxMobs = NO_MOB_LIMIT;
	}

	/** The fields that hold a choice. */
	static List<Field> fields() {
		return java.util.Arrays.stream(Settings.class.getFields()).filter(f -> !Modifier.isStatic(f.getModifiers())).toList();
	}

	/** Where a round with these settings is. */
	public Place place() {
		return new Place(map, map == ArenaMap.OWN ? ownMap : "");
	}

	public void place(Place place) {
		map = place.map();
		ownMap = place.own();
	}

	/** What the map is called. */
	public String mapLabel() {
		return map == ArenaMap.OWN ? ownMap : map == ArenaMap.BED_ISLANDS && !bedMap.isEmpty() ? bedMap : map.label;
	}

	/** The maps that can come up by themselves. When every single one was left out, they're all back. */
	public List<ArenaMap> mapsIn() {
		List<ArenaMap> in = ArenaMap.BUILT.stream().filter(m -> !mapsOut.contains(m)).toList();
		return in.isEmpty() ? ArenaMap.BUILT : in;
	}

	/** Forces every value into a range the game can handle. */
	public Settings clamp() {
		Settings d = new Settings();
		try {
			for (Field field : fields()) if (field.get(this) == null) field.set(this, field.get(d));
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}
		twists.removeIf(Objects::isNull);
		mapsOut.removeIf(m -> !ArenaMap.BUILT.contains(m));
		ownOut.removeIf(Objects::isNull);
		ownMap = map == ArenaMap.OWN ? OwnMaps.clean(ownMap) : "";
		if (map == ArenaMap.OWN && ownMap.isEmpty()) map = ArenaMap.MY_WORLD;
		bedMap = bedTheme == BedPlan.Theme.OWN ? OwnMaps.clean(bedMap) : "";
		if (bedTheme == BedPlan.Theme.OWN && bedMap.isEmpty()) bedTheme = BedPlan.Theme.RANDOM;
		twistPower.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getKey().power == null);
		twistPower.replaceAll((twist, power) -> Math.clamp(power, twist.power.min(), twist.power.max()));
		items.removeIf(Objects::isNull);
		loadouts.removeIf(l -> l == null || l.id == null || l.name == null || l.slots == null);
		for (List<JsonElement> list : List.of(starterItems, killItems, bountyItems, supplyItems)) list.removeIf(e -> e == null || !e.isJsonObject());
		handicaps.values().removeIf(h -> h == null || h == 0);
		handicaps.replaceAll((id, h) -> Math.clamp(h, Options.HANDICAP.min(), Options.HANDICAP.max()));
		damageHandicaps.values().removeIf(h -> h == null || h == 0);
		damageHandicaps.replaceAll((id, h) -> Math.clamp(h, Options.DAMAGE_HANDICAP.min(), Options.DAMAGE_HANDICAP.max()));
		teamPicks.values().removeIf(Objects::isNull);
		loadoutPicks.values().removeIf(Objects::isNull);
		mayChange.values().removeIf(Objects::isNull);
		mayStart.values().removeIf(Objects::isNull);
		if (teams == 1) teams = 0;
		roundParts = once(roundParts, Recap.ROUND);
		matchParts = once(matchParts, Recap.MATCH);
		summaryColumns = once(summaryColumns, Recap.COLUMNS);
		roundParts.removeIf(p -> !p.fits(false));
		Options.clamp(this);
		if (needsTimeLimit() && fightMinutes == 0) fightMinutes = goal.minutes > 0 ? goal.minutes : 5;
		return this;
	}

	/** Each thing once, without what this version doesn't know. */
	private static <T> List<T> once(List<T> list, List<T> start) {
		return new ArrayList<>(new LinkedHashSet<>(list == null ? start : list.stream().filter(Objects::nonNull).toList()));
	}

	/** What a tournament needs, whatever else was chosen. */
	void forTournament() {
		winBy = WinBy.WINS;
		cards = Cards.OFF;
		underdog = false;
		lateJoin = false;
		newTeams = true;
		if (goal.noTeams()) duelSize = 1;
		teams = duelSize > 1 ? 2 : 0;
		bedLineup = switch (duelSize) {
			case 1 -> BedLineup.S2;
			case 2 -> BedLineup.D2;
			case 3 -> BedLineup.T2;
			case 4 -> BedLineup.Q2;
			default -> BedLineup.P2;
		};
		teams = teamCount();
	}

	/** Whether the summaries come and look the same with these. */
	public boolean sameSummaries(Settings s) {
		return roundSummary == s.roundSummary && matchSummary == s.matchSummary && summarySeconds == s.summarySeconds && roundParts.equals(s.roundParts) && matchParts.equals(s.matchParts) && summaryColumns.equals(s.summaryColumns);
	}

	/** Takes over how the summaries look. */
	void summariesFrom(Settings s) {
		roundSummary = s.roundSummary;
		matchSummary = s.matchSummary;
		summarySeconds = s.summarySeconds;
		roundParts = s.roundParts;
		matchParts = s.matchParts;
		summaryColumns = s.summaryColumns;
		resultsInChat = s.resultsInChat;
	}

	/** Takes over how fights feel, and everything that's only about what people see and hear. */
	void tasteFrom(Settings s) {
		summariesFrom(s);
		bots = s.bots;
		botSkill = s.botSkill;
		botsMakeRoom = s.botsMakeRoom;
		combat = s.combat;
		knockback = s.knockback;
		meleePercent = s.meleePercent;
		arrowPercent = s.arrowPercent;
		headshots = s.headshots;
		reachMore = s.reachMore;
		mapsOut.addAll(s.mapsOut);
		ownOut.addAll(s.ownOut);
		showWatchers = s.showWatchers;
		gravestones = s.gravestones;
		breakSnow = s.breakSnow;
		lightning = s.lightning;
		heartbeat = s.heartbeat;
		glowDrops = s.glowDrops;
		hitInfo = s.hitInfo;
		showHealth = s.showHealth;
		watcherNightVision = s.watcherNightVision;
		bigMoments = s.bigMoments;
		slowFinish = s.slowFinish;
		streakFlames = s.streakFlames;
		killFeed = s.killFeed;
		warnings = s.warnings;
		followKiller = s.followKiller;
		quietWatchers = s.quietWatchers;
		tabInfo = s.tabInfo;
		headsUp = s.headsUp;
		pointTheWay = s.pointTheWay;
		autoArmor = s.autoArmor;
		locatorBar = s.locatorBar;
		scoreboard = s.scoreboard;
		boardTeams = s.boardTeams;
		boardPlaces = s.boardPlaces;
		boardStreaks = s.boardStreaks;
		boardNext = s.boardNext;
		boardDeaths = s.boardDeaths;
		shoutOuts = s.shoutOuts;
		highlights = s.highlights;
		flyover = s.flyover;
	}

	/** Would never end without a time limit. */
	public boolean needsTimeLimit() {
		return goal == Goal.MOST_KILLS && killTarget == 0 || goal.minutes > 0;
	}

	/** Nobody is ever out. You come back until the round is over. */
	public boolean endless() {
		return goal.is(Goal.Rule.ENDLESS);
	}

	/** How often you can die, where that matters. */
	public int livesEach() {
		return usesLives() ? lives : 1;
	}

	public boolean usesLives() {
		return goal.is(Goal.Rule.LIVES);
	}

	/** Whether being out can be undone with a fight above the map. */
	public boolean hasSecondChance() {
		return goal == Goal.LAST_STANDING && matchMode != MatchMode.KNOCKOUT;
	}

	/** Whether anyone ever comes back after dying. */
	public boolean comingBack() {
		return endless() || goal == Goal.KINGS || goal == Goal.DISGUISE || livesEach() > 1;
	}

	/** Players bring items of their own. In some goals the goal hands out everything. */
	public boolean usesItems() {
		return !goal.is(Goal.Rule.NO_ITEMS);
	}

	/** Players choose their own items first. */
	public boolean gathering() {
		return usesItems() && gatherMode.picking();
	}

	/** Whether this round is fought the way it was in 1.8.9. */
	public boolean oldCombat() {
		return combat == Pvp.OLD || combat == Pvp.FITS && goal == Goal.BEDWARS;
	}

	/** The number of teams there really are, whatever was chosen. */
	public int teamCount() {
		if (againstBots() && (goal != Goal.BEDWARS || bedLineup.teams == 0)) return 2;
		if (goal == Goal.BEDWARS && bedLineup.teams > 0) return bedLineup.teams;
		return goal.noTeams() ? 0 : goal.needsTeams() ? Math.max(2, teams) : teams;
	}

	/** People on one side, bots on the other. */
	public boolean againstBots() {
		return bots > 0 && botsTogether && !goal.noTeams();
	}

	/** What a side has to collect to win, for goals that count something. */
	public int target() {
		return switch (goal) {
			case HILL, JUGGERNAUT -> hillSeconds;
			case FLAG -> flagTarget;
			case GEMS -> gemTarget;
			case ASSASSINS -> assassinTarget;
			case MOST_KILLS -> killTarget;
			case ZONES -> zoneTarget;
			case SOCCER -> goalTarget;
			case LASER -> laserTarget;
			case BRIDGE -> bridgeTarget;
			case ONE_SHOT -> shotTarget;
			default -> 0;
		};
	}

	int power(Twist twist) {
		return twist.power == null ? 0 : twistPower.getOrDefault(twist, twist.power.normal());
	}

	/** The choices that matter most, in one line. */
	public String summary() {
		String gather = !usesItems() ? "gear included" : switch (gatherMode) {
			case TIMER -> duration(gatherSeconds) + " to gather";
			case ITEM_LIMIT -> itemSlots + (itemSlots == 1 ? " item each" : " items each");
			case LOADOUT -> "loadouts";
			case KIT -> "your kit";
			case RANDOM -> "random loot";
			case NOTHING -> "starter gear";
		};
		String win = goal == Goal.LAST_STANDING && lives > 1 ? lives + " lives" : goal == Goal.RANDOM ? "random games" : goal.label.toLowerCase(java.util.Locale.ROOT);
		String match = goal.together() ? "" : switch (matchMode) {
			case SINGLE -> "";
			case ROUNDS -> ", " + matchTarget + " rounds";
			case KNOCKOUT -> ", tournament" + (duelSize > 1 ? " of " + duelSize + "s" : "");
			case FIRST_TO -> ", first to " + (winBy == WinBy.SURVIVAL ? duration(matchTarget * 10) : matchTarget);
		};
		int odd = twists.size() + randomTwists;
		return gather + ", " + (goal.arena != null ? goal.arena.label : map.label) + ", " + win + match + (odd == 0 ? "" : odd == 1 ? ", 1 twist" : ", " + odd + " twists");
	}

	/** Splits seconds the way people say them: 45s, 3 min, 2:30. */
	public static String duration(int seconds) {
		if (seconds < 60) return seconds + "s";
		return seconds % 60 == 0 ? seconds / 60 + " min" : String.format("%d:%02d", seconds / 60, seconds % 60);
	}
}
