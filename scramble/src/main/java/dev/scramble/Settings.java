package dev.scramble;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/** Everything the host can choose. Saved on the host's computer and sent along when they press Go. */
public class Settings {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final int NO_MOB_LIMIT = 201;

	public enum GatherMode {
		TIMER("Timer"), ITEM_LIMIT("Item limit"), KIT("Copy my kit"), RANDOM("Random loot");

		public final String label;

		GatherMode(String label) {
			this.label = label;
		}
	}

	public enum ListMode { BAN, ONLY_ALLOW }

	public enum Difficulty { PEACEFUL, EASY, NORMAL, HARD }

	public enum Time { KEEP, DAY, NIGHT, CYCLE }

	public enum Weather { KEEP, CLEAR, RAIN, THUNDER }

	public enum MapSize {
		SMALL("Small", 24), MEDIUM("Medium", 40), LARGE("Large", 64);

		public final String label;
		/** Blocks from the middle to the wall. */
		public final int radius;

		MapSize(String label, int radius) {
			this.label = label;
			this.radius = radius;
		}
	}

	// Round
	public GatherMode gatherMode = GatherMode.TIMER;
	public int gatherSeconds = 180;
	public int itemSlots = 9;
	/** Item limit mode only. 0 means wait until everyone is ready. */
	public int limitSeconds = 0;
	public int randomItems = 12;
	public boolean sameLoot = true;
	public boolean cleanBeforeFight = true;
	public boolean autoReset = true;
	public boolean returnItems = true;

	// Items
	public ListMode listMode = ListMode.BAN;
	public Set<String> items = new TreeSet<>(ItemGroups.OPERATOR_ITEMS);
	public boolean noEnchantments = false;
	/** Most slots one kind of item may fill. 0 means no limit. */
	public int maxSameItem = 0;

	// Fight
	public ArenaMap map = ArenaMap.MY_WORLD;
	public MapSize mapSize = MapSize.MEDIUM;
	public int spacing = 24;
	public int fightMinutes = 0;
	public int lives = 1;
	public int teams = 0;
	public boolean friendlyFire = false;
	public int graceSeconds = 0;
	public int hearts = 10;
	public int borderMinutes = 0;
	public boolean glowing = false;
	public boolean starterFood = true;

	// Rules
	public boolean keepInventory = false;
	public boolean pvp = true;
	public boolean naturalRegen = true;
	public boolean hunger = true;
	public boolean fallDamage = true;
	public boolean fireDamage = true;
	public boolean fireSpread = true;
	public boolean tntExplodes = true;
	public boolean locatorBar = true;
	public Difficulty difficulty = Difficulty.NORMAL;
	public Time time = Time.DAY;
	public Weather weather = Weather.CLEAR;

	// Mobs
	public int maxMobs = 70;
	public boolean hostileMobs = true;
	public boolean passiveMobs = true;
	public boolean mobGriefing = true;

	/** Player ids that watch instead of playing. */
	public Set<String> spectators = new LinkedHashSet<>();

	public String toJson() {
		return GSON.toJson(this);
	}

	/** Reads settings, falling back to defaults for anything missing or broken. */
	public static Settings fromJson(String json) {
		Settings settings = null;
		try {
			settings = GSON.fromJson(json, Settings.class);
		} catch (JsonParseException e) {
			Scramble.LOGGER.warn("Could not read Scramble settings, using defaults", e);
		}
		return (settings == null ? new Settings() : settings).clamp();
	}

	/** Forces every value into a range the game can handle. */
	public Settings clamp() {
		Settings d = null;
		if (gatherMode == null || listMode == null || difficulty == null || time == null || weather == null || items == null || spectators == null
			|| map == null || mapSize == null) {
			d = new Settings();
		}
		if (gatherMode == null) gatherMode = d.gatherMode;
		if (listMode == null) listMode = d.listMode;
		if (difficulty == null) difficulty = d.difficulty;
		if (time == null) time = d.time;
		if (weather == null) weather = d.weather;
		if (map == null) map = d.map;
		if (mapSize == null) mapSize = d.mapSize;
		if (items == null) items = d.items;
		if (spectators == null) spectators = d.spectators;
		gatherSeconds = Math.clamp(gatherSeconds, 10, 1800);
		itemSlots = Math.clamp(itemSlots, 1, 41);
		limitSeconds = Math.clamp(limitSeconds, 0, 1800);
		randomItems = Math.clamp(randomItems, 1, 36);
		maxSameItem = Math.clamp(maxSameItem, 0, 10);
		spacing = Math.clamp(spacing, 4, 200);
		fightMinutes = Math.clamp(fightMinutes, 0, 60);
		lives = Math.clamp(lives, 1, 10);
		teams = teams < 2 ? 0 : Math.min(teams, 4);
		graceSeconds = Math.clamp(graceSeconds, 0, 300);
		hearts = Math.clamp(hearts, 1, 40);
		borderMinutes = Math.clamp(borderMinutes, 0, 30);
		maxMobs = Math.clamp(maxMobs, 0, NO_MOB_LIMIT);
		return this;
	}

	public enum Preset {
		CLASSIC("Classic", "3 minutes to gather, one life, last one standing."),
		QUICK("Quick", "1 minute to gather, close together, 5 minute fight with a shrinking border."),
		HARDCORE("Hardcore", "5 minutes to gather, no natural healing, hard mobs, shrinking border."),
		CHAOS("Chaos", "Different random loot for everyone, 3 lives, 20 hearts."),
		KIT_DUEL("Kit duel", "Everyone gets a copy of your inventory. 3 lives, no mobs.");

		public final String label;
		public final String description;

		Preset(String label, String description) {
			this.label = label;
			this.description = description;
		}
	}

	/** A fresh set of settings for the preset. Keeps the item list, the map and who is spectating. */
	public Settings withPreset(Preset preset) {
		Settings s = new Settings();
		s.listMode = listMode;
		s.items = items;
		s.spectators = spectators;
		s.map = map;
		s.mapSize = mapSize;
		switch (preset) {
			case CLASSIC -> {
			}
			case QUICK -> {
				s.gatherSeconds = 60;
				s.spacing = 16;
				s.fightMinutes = 5;
				s.borderMinutes = 4;
			}
			case HARDCORE -> {
				s.gatherSeconds = 300;
				s.spacing = 40;
				s.naturalRegen = false;
				s.difficulty = Difficulty.HARD;
				s.time = Time.NIGHT;
				s.borderMinutes = 10;
				s.graceSeconds = 30;
			}
			case CHAOS -> {
				s.gatherMode = GatherMode.RANDOM;
				s.sameLoot = false;
				s.randomItems = 18;
				s.lives = 3;
				s.hearts = 20;
			}
			case KIT_DUEL -> {
				s.gatherMode = GatherMode.KIT;
				s.lives = 3;
				s.keepInventory = true;
				s.spacing = 12;
				s.hostileMobs = false;
				s.passiveMobs = false;
			}
		}
		return s;
	}

	/** Splits seconds the way people say them: 45s, 3 min, 2:30. */
	public static String duration(int seconds) {
		if (seconds < 60) return seconds + "s";
		return seconds % 60 == 0 ? seconds / 60 + " min" : String.format("%d:%02d", seconds / 60, seconds % 60);
	}

}
