package dev.matchpoint;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * The games people put together themselves and want to play again. There are none until someone makes one. They're kept
 * on the computer the game runs on, for all its worlds, so everyone who may use the menu picks from the same ones.
 */
public final class Presets {
	public static final int MOST = 60, LONGEST_NAME = 32;
	/** What someone can choose from to tell theirs apart. */
	public static final List<String> ICONS = List.of("iron_sword", "diamond_sword", "netherite_axe", "mace", "trident", "bow", "crossbow", "shield", "red_bed", "white_bed", "tnt", "firework_rocket", "nether_star", "golden_helmet",
		"golden_apple", "emerald", "diamond", "gold_ingot", "ender_pearl", "ender_eye", "blaze_powder", "slime_ball", "snowball", "lava_bucket", "water_bucket", "cherry_sapling", "cactus", "oak_boat", "bell", "clock", "compass",
		"spyglass", "cake", "cookie", "pumpkin", "creeper_head", "zombie_head", "dragon_egg", "totem_of_undying", "beacon");
	/** Who plays, and what's just about now, has nothing to do with whether the game is still the preset. */
	private static final Set<String> LOOSE = Set.of("version", "preset", "loadouts", "spectators", "teamPicks", "loadoutPicks", "handicaps", "damageHandicaps");

	static final class Preset {
		String id, name, icon = "", by = "", byName = "";
		int played;
		JsonObject settings;
		/** The same, read once for looking at. */
		private transient Settings look;

		/** One to change and play with. */
		Settings read() {
			return Settings.fromJson(settings.toString());
		}

		/** One to only look at. */
		Settings look() {
			if (look == null) look = read();
			return look;
		}

		String picture() {
			return ICONS.contains(icon) ? icon : Icons.value(look().goal);
		}
	}

	/** What a menu shows of one. */
	public static final class Shown {
		public String id = "", name = "", icon = "paper", line = "", by = "";
		public int played;
		/** Whether whoever sees this may change it or throw it away. */
		public boolean mine;
	}

	private final Path file;
	private List<Preset> all;
	/** Goes up with every change, so menus know when to look again. */
	private int version = 1;
	/** The last one that was thrown away, and where it was. */
	private Preset gone;
	private int goneAt;

	Presets(Path folder) {
		file = folder.resolve("matchpoint").resolve("setups.json");
	}

	int version() {
		return version;
	}

	// The last few games, to play again just like that

	private static final int LATELY = 6;
	private List<Preset> lately;

	List<Preset> lately() {
		if (lately != null) return lately;
		lately = new ArrayList<>();
		try {
			Path from = file.resolveSibling("lately.json");
			Preset[] saved = Files.exists(from) ? Settings.GSON.fromJson(Files.readString(from), Preset[].class) : null;
			if (saved != null) for (Preset p : saved) if (p != null && p.name != null && p.settings != null && lately.size() < LATELY) lately.add(whole(p));
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read the last games", e);
		}
		return lately;
	}

	/** A game begins. The same one only counts once, as the newest. */
	private void keep(Settings s) {
		Preset from = of(s), now = whole(new Preset());
		now.settings = tree(s);
		now.name = from != null ? from.name : suggest(s, List.of());
		now.icon = from != null ? from.icon : "";
		JsonObject plain = bare(now.settings);
		lately().removeIf(p -> bare(p.settings).equals(plain));
		lately().addFirst(now);
		while (lately().size() > LATELY) lately().removeLast();
		version++;
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file.resolveSibling("lately.json"), Settings.GSON.toJson(lately()));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save the last games", e);
		}
	}

	/** Only what makes it this game, without who plays and who may do what. */
	private static JsonObject bare(JsonObject settings) {
		JsonObject plain = settings.deepCopy();
		for (String key : List.copyOf(plain.keySet())) if (LOOSE.contains(key) || Settings.OWNER_ONLY.contains(key)) plain.remove(key);
		return plain;
	}

	Preset played(String id) {
		return lately().stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
	}

	List<Preset> all() {
		if (all == null) all = load();
		return all;
	}

	private List<Preset> load() {
		List<Preset> found = new ArrayList<>();
		try {
			if (Files.exists(file)) {
				Preset[] saved = Settings.GSON.fromJson(Files.readString(file), Preset[].class);
				if (saved != null) for (Preset p : saved) if (p != null && p.name != null && p.settings != null) found.add(whole(p));
				return found;
			}
			// Before 1.4 there were three, one file each.
			for (int i = 1; i <= 3; i++) {
				Path old = file.resolveSibling("setup-" + i + ".json");
				if (!Files.exists(old)) continue;
				Preset p = new Preset();
				p.name = "My preset " + i;
				p.settings = tree(Settings.fromJson(Files.readString(old)));
				found.add(whole(p));
			}
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read the presets", e);
			// Never write over presets that might still be rescued.
			try {
				if (Files.exists(file)) Files.copy(file, file.resolveSibling("setups-unreadable.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				Matchpoint.LOGGER.warn("Could not keep a copy of {}", file);
			}
		}
		return found;
	}

	/** Those saved before 4.0 had only a name and the settings. */
	private static Preset whole(Preset p) {
		if (p.id == null || p.id.isBlank()) p.id = UUID.randomUUID().toString().substring(0, 8);
		if (p.icon == null) p.icon = "";
		if (p.by == null) p.by = "";
		if (p.byName == null) p.byName = "";
		return p;
	}

	private void save() {
		version++;
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling("setups.json.tmp");
			Files.writeString(temp, Settings.GSON.toJson(all()));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	private static JsonObject tree(Settings s) {
		return Settings.GSON.fromJson(s.toJson(), JsonObject.class);
	}

	Preset find(String id) {
		return id == null || id.isEmpty() ? null : all().stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
	}

	/** By its name, or the start of it when that fits only one. */
	Preset named(String name) {
		String wanted = name.strip().toLowerCase(Locale.ROOT);
		for (Preset p : all()) if (p.name.toLowerCase(Locale.ROOT).equals(wanted)) return p;
		List<Preset> starts = all().stream().filter(p -> p.name.toLowerCase(Locale.ROOT).startsWith(wanted)).toList();
		return starts.size() == 1 && !wanted.isEmpty() ? starts.getFirst() : null;
	}

	/** The one these settings came from, or null. */
	Preset of(Settings s) {
		return find(s.preset);
	}

	// Whether it's still the same, asked every second and answered from memory as long as nothing changed.
	private Settings lookedAt;
	private int lookedVersion;
	private boolean differs;

	/** Whether something about the game was changed since this preset was picked. */
	boolean changed(Settings now) {
		if (now == lookedAt && lookedVersion == version) return differs;
		Preset p = of(now);
		boolean result = false;
		if (p != null) {
			JsonObject mine = tree(now), plain = tree(p.look());
			for (String key : plain.keySet()) if (!LOOSE.contains(key) && !Settings.OWNER_ONLY.contains(key) && !plain.get(key).equals(mine.get(key))) result = true;
		}
		lookedAt = now;
		lookedVersion = version;
		return differs = result;
	}

	/** The name someone gave it, as short as it has to be and unlike any other. */
	private String free(String wanted, Preset self) {
		return free(wanted, all().stream().filter(p -> p != self).map(p -> p.name).toList());
	}

	private static String free(String wanted, List<String> taken) {
		String name = wanted.strip().replaceAll("\\s+", " ");
		if (name.length() > LONGEST_NAME) name = name.substring(0, LONGEST_NAME).strip();
		String tried = name;
		for (int i = 2; ; i++) {
			String now = tried;
			if (taken.stream().noneMatch(now::equalsIgnoreCase)) return tried;
			String end = " " + i;
			tried = name.substring(0, Math.min(name.length(), LONGEST_NAME - end.length())).strip() + end;
		}
	}

	String suggest(Settings s) {
		return suggest(s, all().stream().map(p -> p.name).toList());
	}

	/** A name to start from, from what it is. */
	public static String suggest(Settings s, List<String> taken) {
		String name = s.goal.label;
		if (s.goal == Settings.Goal.BEDWARS && s.bedLineup != Settings.BedLineup.values()[0]) name += " " + s.bedLineup.label;
		else if (s.matchMode == Settings.MatchMode.KNOCKOUT) name = "Tournament";
		else if (s.heroes != Settings.Heroes.OFF) name += " with heroes";
		else if (s.goal.arena == null && ArenaMap.BUILT.contains(s.map)) name += " on " + s.map.label;
		return free(name, taken);
	}

	/** Keeps these settings under a name. Null when there's no room for more. */
	Preset add(ServerPlayer by, String name, String icon, Settings s) {
		if (all().size() >= MOST) return null;
		Preset p = whole(new Preset());
		p.name = free(name == null || name.isBlank() ? suggest(s) : name, (Preset) null);
		p.icon = icon == null ? "" : icon;
		if (by != null) {
			p.by = by.getStringUUID();
			p.byName = by.getPlainTextName();
		}
		p.settings = tree(s);
		all().add(p);
		save();
		return p;
	}

	void update(Preset p, Settings s) {
		p.settings = tree(s);
		p.look = null;
		save();
	}

	void rename(Preset p, String name) {
		if (name == null || name.isBlank()) return;
		p.name = free(name, p);
		save();
	}

	void icon(Preset p, String icon) {
		if (!ICONS.contains(icon)) return;
		p.icon = icon;
		save();
	}

	void move(Preset p, int by) {
		int at = all().indexOf(p), to = Math.clamp(at + by, 0, all().size() - 1);
		if (at == to) return;
		all().remove(at);
		all().add(to, p);
		save();
	}

	void remove(Preset p) {
		gone = p;
		goneAt = all().indexOf(p);
		all().remove(p);
		save();
	}

	/** The name of the last one that was thrown away, or empty. */
	String gone() {
		return gone == null ? "" : gone.name;
	}

	void bringBack() {
		if (gone == null || all().size() >= MOST) return;
		gone.name = free(gone.name, gone);
		all().add(Math.min(goneAt, all().size()), gone);
		gone = null;
		save();
	}

	/** Someone is really playing it. */
	void played(Settings s) {
		keep(s);
		Preset p = of(s);
		if (p == null) return;
		p.played++;
		save();
	}

	/** Everything an owner has on their own computer, for a server that has none yet. */
	void bring(String json) {
		if (!all().isEmpty()) return;
		try {
			Preset[] saved = Settings.GSON.fromJson(json, Preset[].class);
			if (saved != null) for (Preset p : saved) if (p != null && p.name != null && p.settings != null && all().size() < MOST) all().add(whole(p));
			save();
		} catch (JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read the presets that were sent", e);
		}
	}

	boolean mine(ServerPlayer p, Preset preset, boolean owner) {
		return owner || preset.by.equals(p.getStringUUID());
	}

	List<Shown> shown(ServerPlayer to, boolean owner) {
		return shown(to, owner, all());
	}

	List<Shown> shown(ServerPlayer to, boolean owner, List<Preset> from) {
		List<Shown> list = new ArrayList<>();
		for (Preset p : from) {
			Shown one = new Shown();
			one.id = p.id;
			one.name = p.name;
			one.icon = p.picture();
			one.line = p.look().summary().replace("  -  ", ", ");
			one.by = p.byName;
			one.played = p.played;
			one.mine = mine(to, p, owner);
			list.add(one);
		}
		return list;
	}

	/** The settings of one, for whoever has these now. Who may use the menu is never part of it. */
	static Settings use(Preset p, Settings now) {
		Settings s = p.read().keepOwner(now);
		s.preset = p.id;
		List<Loadout> loadouts = new ArrayList<>(now.loadouts);
		for (Loadout l : s.loadouts) if (loadouts.stream().noneMatch(h -> h.id.equals(l.id))) loadouts.add(l);
		s.loadouts = loadouts;
		return s;
	}
}
