package io.github.somethingsoff;

import io.github.somethingsoff.pranks.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Every prank there is. */
public final class Library {
	private static final Map<String, Prank> ALL = new LinkedHashMap<>();

	private static final List<String> PROBLEMS = new ArrayList<>();

	private Library() {
	}

	public static void add(int level, Kind kind, String id, String text, Prank.Act act) {
		String key = kind.key() + "_" + id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
		if (ALL.put(key, new Prank(key, Tuning.level(key, level), kind, text, act)) != null) {
			PROBLEMS.add("two pranks called " + key);
		}
	}

	public static List<String> problems() {
		return PROBLEMS;
	}

	/** Looks something up by name. Mistakes are collected, so they all show up at once. */
	static <T> T find(Optional<? extends T> found, T instead, String id) {
		if (found.isEmpty()) {
			if (!PROBLEMS.contains("nothing called " + id)) {
				PROBLEMS.add("nothing called " + id);
			}
			return instead;
		}
		return found.get();
	}

	static void load() {
		if (ALL.isEmpty()) {
			Sounds.add();
			Reactions.add();
			Blocks.add();
			Items.add();
			Bodies.add();
			Mobs.add();
			Words.add();
			Skies.add();
			Blame.add();
			SlowBurns.add();
			Chaos.add();
			Walkers.add();
			Habits.add();
			Places.add();
			Moments.add();
			Games.add();
			Duos.add();
			Stories.add();
			Tuning.unused().forEach(id -> PROBLEMS.add("the tuning table has " + id + ", which isn't a prank"));
		}
	}

	public static Collection<Prank> all() {
		return ALL.values();
	}

	public static Prank get(String id) {
		return ALL.get(id);
	}

	public static List<Prank> of(int level, Kind kind) {
		return ALL.values().stream().filter(p -> p.level() == level && (kind == null || p.kind() == kind)).toList();
	}
}
