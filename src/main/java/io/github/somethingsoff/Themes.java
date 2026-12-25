package io.github.somethingsoff;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Moods for an evening. While one is on, only pranks that suit it get picked. */
public final class Themes {
	private static final Map<String, Predicate<Prank>> ALL = new LinkedHashMap<>();
	private static final Map<String, Set<String>> FITS = new LinkedHashMap<>();

	static {
		words("spooky", "ghost|behind|watch|star(e|es|ing)\\b|whisper|creak|footstep|knock|haunt|night|dark|shadow|somebody|someone|door|scream|warden|statue|follow|heartbeat|twin|copy of them");
		words("farmyard", "\\b(chicken|gerald|egg|cow|pig|sheep|goat|horse|llama|rabbit|crop|hen|rooster|moo)s?\\b");
		words("musical", "\\b(tune|note|notes|music|song|band|piano|bell|chime|drum|trumpet|trombone|lullaby|flute|harp|jingle|hum|scale|sing|sung|choir|orchestra|performed|xylophone|guitar|ode to joy|disco|dance|dancer|conga|doorbell)s?\\b");
		words("neighbours", "villager|neighbour|next door|upstairs|downstairs|postman|visitor|trader|someone|somebody|footstep|steps|knock|\\b(door|chest|barrel|gate|trapdoor|house|floorboard)\\b");
		kinds("glitch", EnumSet.of(Kind.BLOCK, Kind.ITEM, Kind.BODY, Kind.SCREEN, Kind.MENU, Kind.SKY, Kind.LOOKS, Kind.TEXT, Kind.MEMORY, Kind.TIME));
		kinds("impossible", EnumSet.of(Kind.MEMORY, Kind.SPACE, Kind.TIME, Kind.PARADOX, Kind.DOUBLE));
		kinds("people", EnumSet.of(Kind.BLAME, Kind.DUO, Kind.HABIT, Kind.STEPS));
		kinds("interactive", EnumSet.of(Kind.GAME, Kind.REACTION, Kind.PATTERN, Kind.MOMENT));
	}

	private Themes() {
	}

	private static void words(String name, String words) {
		Pattern pattern = Pattern.compile(words, Pattern.CASE_INSENSITIVE);
		ALL.put(name, p -> pattern.matcher(p.text()).find());
	}

	private static void kinds(String name, Set<Kind> kinds) {
		ALL.put(name, p -> kinds.contains(p.kind()));
	}

	public static Set<String> names() {
		return ALL.keySet();
	}

	/** True when no theme is on, or this prank suits the one that is. */
	public static boolean suits(String theme, Prank prank) {
		Predicate<Prank> test = ALL.get(theme);
		return test == null || FITS.computeIfAbsent(theme, t -> {
			Set<String> ids = new java.util.HashSet<>();
			Library.all().stream().filter(test).forEach(p -> ids.add(p.id()));
			return ids;
		}).contains(prank.id());
	}
}
