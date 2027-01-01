package dev.matchpoint;

import java.util.Locale;
import java.util.Map;

/** Says how well something fits the words someone typed, for the search in the panel and the one without it. */
public final class Finder {
	/** Doesn't fit at all. */
	public static final int NO = 9;

	/** Words people use for things that are called something else here. */
	private static final Map<String, String> ALSO = Map.ofEntries(Map.entry("combat", "pvp 1.8 1.8.9 cooldown cps fighting old new modern"), Map.entry("noCooldown", "cps spam click attack speed"), Map.entry("hearts", "hp health life"),
		Map.entry("knockback", "kb velocity"), Map.entry("reachMore", "range distance"), Map.entry("naturalRegen", "heal regeneration saturation"), Map.entry("fightMinutes", "timer time limit length"),
		Map.entry("graceSeconds", "peace protection invincible"), Map.entry("borderMinutes", "zone storm shrink"), Map.entry("gatherMode", "gear kit equipment items"), Map.entry("hostileMobs", "monsters zombies creepers spawn"),
		Map.entry("scoreboard", "sidebar hud"), Map.entry("friendlyFire", "team damage"), Map.entry("teams", "2v2 3v3 sides"), Map.entry("matchMode", "best of series rounds tournament cup bracket"), Map.entry("lives", "respawn deaths"),
		Map.entry("roundSummary", "results stats recap"), Map.entry("matchSummary", "results stats recap"), Map.entry("locatorBar", "compass tracker"), Map.entry("supplyMinutes", "airdrop chest loot"), Map.entry("showWatchers", "spectators ghost heads"),
		Map.entry("key", "hotkey shortcut bind button ping mark ready"), Map.entry("access", "permissions rights allow trust"), Map.entry("powers", "trolls pranks teleport freeze heal"), Map.entry("replays", "recording saved clip"),
		Map.entry("items", "ban allow blacklist whitelist"), Map.entry("players", "spectate sit out who plays"), Map.entry("gear", "my kit armor"), Map.entry("boardNext", "timer countdown event next"), Map.entry("breakSnow", "snowball fight"));

	private Finder() {
	}

	/** More words for a setting than the ones it shows. */
	public static String also(Options.Option option) {
		return ALSO.getOrDefault(option.key, "") + " " + (option.help() == null ? "" : option.help());
	}

	/**
	 * Whatever starts with it comes first, then what has it in its name, then what only has to do with it.
	 *
	 * @param rest everything else that says what it is
	 */
	public static int place(String name, String rest, String typed) {
		String words = typed.strip().toLowerCase(Locale.ROOT), called = name.toLowerCase(Locale.ROOT);
		if (words.isEmpty()) return NO;
		if (called.equals(words)) return 0;
		if (called.startsWith(words)) return 1;
		if (called.contains(" " + words)) return 2;
		if (called.contains(words)) return 3;
		String hay = " " + called + " " + rest.toLowerCase(Locale.ROOT);
		int worst = 4;
		for (String word : words.split("\\s+")) {
			if (!hay.contains(word)) return NO;
			if (!hay.contains(" " + word)) worst = 5;
		}
		return worst;
	}
}
