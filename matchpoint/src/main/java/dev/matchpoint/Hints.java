package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

/**
 * The few words that show when the mouse rests on something. Only where its name could be taken the wrong way, and only
 * what the name doesn't say already. Most things have none, and that's on purpose.
 */
public final class Hints {
	/** No hint is longer than this. The tests go through all of them. */
	public static final int LONGEST = 46;
	private static final Map<String, String> SETTINGS = new HashMap<>(), POWERS = new HashMap<>();
	private static final Map<Object, String> VALUES = new HashMap<>();

	private Hints() {
	}

	/** About a setting, by its key. Null for nothing. */
	public static String setting(String key) {
		return SETTINGS.get(key);
	}

	/** About one of the choices of a setting, a twist, or a map. Null for nothing. */
	public static String value(Object value) {
		return value instanceof Settings.Goal goal ? Mode.of(goal).line() : VALUES.get(value);
	}

	/** About one of the owner's powers or pranks. Null for nothing. */
	public static String power(String what, String with) {
		String one = POWERS.get(what + ":" + with);
		return one != null ? one : POWERS.get(what);
	}

	/** About a setting the way it is now: about the choice that's made when there's something to say about it, or about the setting. */
	public static String of(Options.Option option, Settings s) {
		String about = option instanceof Options.Choice<?> choice ? value(choice.get(s)) : null;
		return about != null ? about : setting(option.key);
	}

	/** Words in chat that show a hint under the mouse, when there's one. */
	static Style hover(Style style, String text) {
		return text == null || text.isBlank() ? style : style.withHoverEvent(new HoverEvent.ShowText(Component.literal(text)));
	}

	/** All of them, for the tests. */
	static Map<String, String> all() {
		Map<String, String> all = new HashMap<>();
		SETTINGS.forEach((k, v) -> all.put("setting " + k, v));
		POWERS.forEach((k, v) -> all.put("power " + k, v));
		VALUES.forEach((k, v) -> all.put(k.getClass().getSimpleName() + " " + k, v));
		for (Mode mode : Mode.ALL) all.put("game " + mode.label(), mode.line());
		return all;
	}

	private static void settings(String... pairs) {
		for (int i = 0; i < pairs.length; i += 2) SETTINGS.put(pairs[i], pairs[i + 1]);
	}

	private static void powers(String... pairs) {
		for (int i = 0; i < pairs.length; i += 2) POWERS.put(pairs[i], pairs[i + 1]);
	}

	private static void values(Object... pairs) {
		for (int i = 0; i < pairs.length; i += 2) VALUES.put(pairs[i], (String) pairs[i + 1]);
	}

	static {
		settings(
			"bedShare", "Everyone standing on it gets everything",
			"bedKeepTools", "Off: dying costs a tool level",
			"bedGone", "All beds break after a while",
			"bedDragons", "Every team gets one near the end",
			"killTarget", "Off: most kills when time is up",
			"hillSeconds", "Adds up, so you can leave and come back",
			"flagGround", "Off: a dropped flag goes home at once",
			"flagHome", "To score",
			"gemTarget", "A team adds up what everyone carries",
			"weapons", "From best to worst",
			"firstInfected", "Auto: fits how many you are",
			"hunters", "Auto: fits how many you are",
			"zoneTarget", "Every zone gives a point a second",
			"bossHealth", "It already grows with more players",
			"suddenDeath", "When time is up, the border closes in",
			"safeSeconds", "Ends when you attack",
			"secondChance", "The first two out duel to come back",
			"bracketSeeded", "Off: pure luck",
			"underdog", "Players who are behind get some help",
			"itemSlots", "A full stack counts as one",
			"limitSeconds", "Starts even if someone isn't ready",
			"passItOn", "You fight with what someone else picked",
			"maxSameItem", "So nobody brings 10 totems",
			"randomTwists", "New ones every round",
			"twistMinutes", "During the fight",
			"killEvery", "3 means every third kill",
			"bounty", "A reward for ending someone's streak",
			"goldenHearts", "They don't heal back",
			"rejoinSeconds", "When someone's connection drops",
			"teamChatDefault", "Start with ! to talk to everyone",
			"teamTitles", "Such as the Red Rascals",
			"fairTeams", "Spreads the best players out",
			"newTeams", "Off: the same teams all match",
			"useHandicaps", "More or fewer hearts for one player",
			"noCooldown", "Every hit is full strength",
			"headshots", "Half more damage",
			"fireDamage", "Lava too",
			"tracker", "Points at the nearest enemy",
			"cleanBeforeFight", "Clears what was built while gathering",
			"returnItems", "What everyone had before the game",
			"highlights", "The best moment again, in slow motion",
			"quietWatchers", "So nobody gives away who's hiding",
			"resultsInChat", "Off: only who won",
			"boardNext", "The next drop, monsters or the border",
			"headsUp", "Before drops, monsters and the border",
			"pointTheWay", "When nobody can find anyone",
			"hitInfo", "Your damage and their hearts",
			"bigMoments", "Such as the last two standing",
			"warnings", "Broken gear, few arrows, hunger",
			"friendsMenu", "They open it with K or /mp",
			"startersStop", "And pause and reset");

		values(
			Settings.GatherMode.ITEM_LIMIT, "Starts once everyone is ready",
			Settings.GatherMode.KIT, "Everyone gets what you carry right now",
			Settings.MatchMode.KNOCKOUT, "One duel at a time, the rest watch",
			Settings.WinBy.SURVIVAL, "Time alive in all rounds",
			Settings.AfterDying.REFILL, "Everything you started with",
			Settings.AfterDying.DROP, "You respawn with the starter gear",
			Settings.KillEffect.INVISIBILITY, "Armor still shows",
			Settings.StarterGear.IRON, "Armor, sword, shield, bow and food",
			Settings.StarterGear.DIAMOND, "Armor, sword, shield, bow and food",
			Settings.Time.FITS, "Sunset for the volcano, and so on",
			Settings.Monsters.MIXED, "Husks, spiders and later vindicators",
			Settings.Monsters.NETHER, "Blazes, wither skeletons and brutes",
			Settings.BossKind.COLOSSUS, "Slow, with slams that shake the ground",
			Settings.BossKind.BROODMOTHER, "A giant spider and her brood",
			Settings.BossKind.WARLORD, "Charges at whoever runs",
			Settings.BossKind.FROST_KING, "Shoots from afar and freezes the ground",
			Settings.MenuKind.SHARED, "Everyone changes yours",
			Settings.MenuKind.OWN, "Whoever starts a game plays with theirs",
			Settings.Pvp.FITS, "1.8.9 in Bed Wars, modern elsewhere",
			Settings.Pvp.OLD, "Fast clicks, sword blocking and combos",
			Settings.BedCover.FORT, "Wood, wool and end stone",
			Settings.BedStart.SOME, "24 iron and 6 gold",
			Settings.BedStart.RICH, "Iron, gold, 8 diamonds and 4 emeralds",
			Settings.Reveal.FLASHING, "Everyone shows through walls now and then",
			Settings.Reveal.LAST_TWO, "Shows the last two through walls",
			Settings.Reveal.ALWAYS, "Everyone sees them through walls",
			Settings.Chaos.CROWD, "Spectators vote",
			Settings.Cards.LOSERS, "They pick 1 of 3 boosts",
			Settings.Cards.EVERYONE, "Everyone picks 1 of 3 boosts",
			Settings.Heroes.CHOOSE, "Everyone gets powers on the F key",
			Settings.Heroes.RANDOM, "Everyone gets powers on the F key",
			ArenaMap.MOON, "Hardly any gravity",
			ArenaMap.SUNKEN_CITY, "You can breathe under water",
			ArenaMap.MY_WORLD, "Right where you're standing");

		values(
			Twist.BOUNCY, "Everything is a trampoline",
			Twist.DASH, "Tap sneak twice to dash forward",
			Twist.DOUBLE_JUMP, "Jump again in the air",
			Twist.HOT_FEET, "Stand still and you catch fire",
			Twist.SNOWBALL, "Every kill makes you bigger and stronger",
			Twist.SHAPESHIFT, "Everyone keeps changing size",
			Twist.HEAVY, "Hits do much more damage",
			Twist.VAMPIRE, "Hurting someone heals you",
			Twist.MIRROR, "Hurting someone hurts you too",
			Twist.RAGE, "Less health, harder hits",
			Twist.FROST, "Hits slow people down",
			Twist.GLASS, "Everyone has almost no health",
			Twist.HEART_STEAL, "Kills give hearts until you die",
			Twist.LAST_STAND, "You get stronger at your last heart",
			Twist.LONG_SHOTS, "Hits from far away do more damage",
			Twist.BERSERK, "Kills make you faster until you die",
			Twist.UPPERCUT, "Hits throw people straight up",
			Twist.EXPLOSIVE, "Whoever dies explodes",
			Twist.GOLDEN, "For staying out of trouble",
			Twist.GHOSTS, "Sneak to turn invisible",
			Twist.BLACKOUT, "It's dark around everyone",
			Twist.SPOTLIGHT, "One player at a time glows through walls",
			Twist.ANVILS, "They fall from the sky",
			Twist.PRESENTS, "Random items fall from the sky",
			Twist.SWAP, "Everyone swaps places",
			Twist.LUCKY, "Everyone gets a random item",
			Twist.ROULETTE, "A random effect for everyone",
			Twist.FLOATY, "Everyone floats up for a moment",
			Twist.RADAR, "Everyone glows through walls for a moment",
			Twist.MAGNET, "Pulls everyone to the middle",
			Twist.RED_LIGHT, "Move on red and you lose a heart",
			Twist.CLIMB, "Run into a wall to climb it",
			Twist.SHRINK, "Every hit makes you smaller",
			Twist.COMBO, "Hits in a row do more and more damage",
			Twist.JACKPOT, "Some hits do triple damage",
			Twist.CHAIN, "Hits jump to someone else nearby",
			Twist.DISARM, "Hits can knock things out of your hand",
			Twist.SWITCHEROO, "Hit someone far away to swap places",
			Twist.POTATO, "Hit someone to pass on the bomb",
			Twist.HEARTS, "Everyone gets someone else's health",
			Twist.BLOCKS, "A surprise inside, good or bad");

		values(
			Prefs.Pref.MUSIC, "When a round gets close or ends",
			Prefs.Pref.HITS, "Your damage and their hearts",
			Prefs.Pref.NUMBERS, "They float up from whoever you hit",
			Prefs.Pref.HEARTBEAT, "At 3 hearts",
			Prefs.Pref.REFILL, "More of the same, from your bag",
			Prefs.Pref.SUMMARY, "Off: one click in chat",
			Prefs.Pref.TITLES, "The countdown always shows",
			Prefs.Pref.KILL, "What everyone sees when you get someone",
			Prefs.Pref.WIN, "What everyone sees when you win");

		powers(
			"watch", "Through their eyes",
			"protect", "Nothing can hurt them",
			"lesslife", "Never their last one",
			"undoall", "Every power and prank, for everyone",
			"launch", "They land softly",
			"lightning", "Harmless",
			"glow", "Everyone sees them through walls",
			"in", "They play in this round",
			"out", "They're out of this round",
			"empty", "Everything they carry is gone",
			"kick", "They can join again",
			"swaptwo", "2 random players swap places",
			"reveal", "Through walls, for 10 seconds",
			"finish", "Whoever is ahead wins",
			"machine", "A small prank every few minutes",
			"unlimit", "For everyone",
			"event:half", "Everyone drops to 3 hearts",
			"event:wanted", "The leader glows. Kill them for a reward",
			"event:heal", "Everyone is back to full health",
			"event:swap", "Everyone swaps places",
			"event:unseen", "Everyone is invisible for 12 seconds",
			"event:butter", "Everyone drops what they hold",
			"event:gifts", "A random item for everyone",
			"event:tornado", "Throws everyone to the middle",
			"troll:creeper", "Only on their screen",
			"troll:tnt", "Only on their screen",
			"troll:thunder", "Only on their screen",
			"troll:stare", "An enderman only they see",
			"troll:warden", "A heartbeat that gets faster",
			"troll:yeet", "They fly off and land softly",
			"troll:banana", "They slip forward",
			"troll:demo", "The Minecraft demo screen",
			"troll:gold", "The ground looks like diamonds",
			"troll:win", "They think they won",
			"troll:villagers", "Villagers mumble around them",
			"sneaky:swap", "2 of their items swap places",
			"sneaky:drift", "Their slot moves by itself",
			"sneaky:roulette", "What they hold swaps with their bag",
			"sneaky:sticky", "A little slower",
			"sneaky:arms", "A little less reach",
			"sneaky:heavy", "Lower jumps",
			"sneaky:ouch", "Their screen flinches",
			"sneaky:cloud", "Rain only they see",
			"sneaky:phantom", "Blocks that aren't really there",
			"sneaky:wobble", "Their view turns a tiny bit",
			"sneaky:lag", "They snap back now and then",
			"sneaky:ding", "Sounds like someone said their name",
			"sneaky:hum", "The same 3 notes",
			"sneaky:blink", "Black for half a second",
			"sneaky:shadow", "A dark shape, far away");
	}
}
