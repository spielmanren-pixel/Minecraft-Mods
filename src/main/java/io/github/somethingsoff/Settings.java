package io.github.somethingsoff;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What the host has chosen. Saved in config/somethingsoff.json. */
public final class Settings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Settings current = new Settings();

	/** Pranks happen by themselves. */
	public boolean auto = false;
	/** Average minutes between automatic pranks, per person. */
	public double minutes = 5;
	/** 0 means "climb from 1 to 3 by itself". */
	public int level = 0;
	/** Shows the host what each command did. */
	public boolean tell = true;
	/** The name on the level 5 title. Empty means the host's Minecraft name. */
	public String blameName = "";
	public Set<UUID> off = new HashSet<>();
	public Map<UUID, Integer> levels = new HashMap<>();
	public Set<Kind> mutedKinds = new HashSet<>();
	/** Single pranks that never get picked. */
	public Set<String> banned = new HashSet<>();
	/** The host's favourites, in the order they were added. */
	public Set<String> stars = new java.util.LinkedHashSet<>();
	/** Gives the button in the pause menu a boring name. */
	public boolean disguised = false;
	/** The version the menu last opened in. It opens by itself once after each update, so nobody has to go looking. */
	public String shownIn = "";
	/** Says in the host's chat how to open the menu, each time a world opens. */
	public boolean sayWhere = true;
	/** Tells the host above their hotbar when a friend gets pranked by auto. */
	public boolean watch = true;
	/** Only pranks that suit this get picked. Empty means anything. */
	public String theme = "";
	/** For /report: how many each level has done to friends, and how many they noticed. Index 0 isn't used. */
	public int[] done = new int[6];
	public int[] noticed = new int[6];

	public static Settings get() {
		return current;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("somethingsoff.json");
	}

	static void load() {
		try {
			if (Files.exists(file())) {
				Settings read = GSON.fromJson(Files.readString(file()), Settings.class);
				if (read != null) {
					current = read;
					if (current.done == null || current.done.length != 6 || current.noticed == null || current.noticed.length != 6) {
						current.done = new int[6];
						current.noticed = new int[6];
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			SomethingsOff.failed("reading settings", e);
		}
	}

	/** Back to how it came. Favourites and the noticed counts stay. */
	static void reset() {
		Settings fresh = new Settings();
		fresh.stars = current.stars;
		fresh.done = current.done;
		fresh.noticed = current.noticed;
		fresh.shownIn = current.shownIn;
		current = fresh;
		save();
	}

	/** Drops pranks that no longer exist from the favourites and the banned list. */
	static void forget(java.util.Set<String> real) {
		current.stars.retainAll(real);
		current.banned.retainAll(real);
		current.mutedKinds.removeIf(java.util.Objects::isNull);
	}

	static void save() {
		try {
			Files.writeString(file(), GSON.toJson(current));
		} catch (IOException e) {
			SomethingsOff.failed("saving settings", e);
		}
	}
}
