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
		words("spooky", "behind|watch|look(s|ing)? (at|this)|statue|scarecrow|closer|twin|night|dark|cave|grave|memorial|somebody|someone|snowman|corner|bricked|follow");
		words("farmyard", "\\b(chicken|gerald|egg|cow|pig|sheep|goat|horse|llama|rabbit|crop|hen|turtle|animal|farmland|wheat|bee)s?\\b");
		words("musical", "\\b(tune|note|music|song|musical|band|bell|humming|party|disco|dancing|opera|doorbell|van|ding)s?\\b");
		words("neighbours", "neighbour|next door|visitor|trader|letter|parcel|door|villager|inspector|agent|landlord|court|police|brian|bus stop|house");
		words("painful", "hurt|heart|burn|sting|shock|bite|fingers|slip|falls? |lands? |lightning|explo|anvil|hit|slap|charges|fired|fine\\b|punch|boxing|zap|train|rake|poison|splinter");
		kinds("messy", EnumSet.of(Kind.THING, Kind.BUILD, Kind.ANIMAL, Kind.HOME));
		kinds("glitch", EnumSet.of(Kind.ITEM, Kind.BODY, Kind.SCREEN, Kind.SKY));
		kinds("interactive", EnumSet.of(Kind.GAME, Kind.REACTION, Kind.STORY));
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
