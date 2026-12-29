package dev.matchpoint.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.matchpoint.Loadout;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.loader.api.FabricLoader;

/** The host's own saved setups, and setups as text. Both hold every single choice, the loadouts included. */
final class Setups {
	static final int MOST = 50;
	private static final int LONGEST = 8 * 1024 * 1024;
	private static final String PREFIX = "MATCHPOINT:";
	private static final Path FOLDER = FabricLoader.getInstance().getConfigDir().resolve("matchpoint");
	private static final Path FILE = FOLDER.resolve("setups.json");
	private static final Path WELCOMED = FOLDER.resolve("welcomed.txt");
	private static Boolean welcomed;

	/** Whether they've seen the first few words about how this works. */
	static boolean welcomed() {
		if (welcomed == null) welcomed = Files.exists(WELCOMED);
		return welcomed;
	}

	static void welcome() {
		welcomed = true;
		try {
			Files.createDirectories(FOLDER);
			Files.writeString(WELCOMED, "The first words in the panel were read. Delete this file to see them again.");
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", WELCOMED, e);
		}
	}

	private static List<Setup> all;

	static final class Setup {
		String name;
		JsonObject settings;

		Setup(String name, JsonObject settings) {
			this.name = name;
			this.settings = settings;
		}

		Settings read() {
			return Settings.fromJson(settings.toString());
		}
	}

	private Setups() {
	}

	static List<Setup> all() {
		if (all != null) return all;
		all = new ArrayList<>();
		try {
			if (Files.exists(FILE)) {
				Setup[] saved = Settings.GSON.fromJson(Files.readString(FILE), Setup[].class);
				if (saved != null) for (Setup s : saved) if (s != null && s.name != null && s.settings != null) all.add(s);
				return all;
			}
			// Before 1.4 there were three, one file each.
			for (int i = 1; i <= 3; i++) {
				Path old = FOLDER.resolve("setup-" + i + ".json");
				if (Files.exists(old)) all.add(new Setup("My setup " + i, Settings.GSON.fromJson(Settings.fromJson(Files.readString(old)).toJson(), JsonObject.class)));
			}
			if (!all.isEmpty()) save();
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read the setups", e);
			// Never write over setups that might still be rescued.
			try {
				if (Files.exists(FILE)) Files.copy(FILE, FOLDER.resolve("setups-unreadable.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				Matchpoint.LOGGER.warn("Could not keep a copy of {}", FILE);
			}
		}
		return all;
	}

	static void save() {
		try {
			Files.createDirectories(FOLDER);
			Path temp = FOLDER.resolve("setups.json.tmp");
			Files.writeString(temp, Settings.GSON.toJson(all()));
			Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", FILE, e);
		}
	}

	private static JsonObject everything(Settings settings) {
		Settings copy = settings.copy();
		copy.loadouts = Loadouts.GAME.all();
		return Settings.GSON.fromJson(copy.toJson(), JsonObject.class);
	}

	static void add(String name, Settings settings) {
		if (all().size() >= MOST) return;
		all().add(new Setup(name.isBlank() ? freeName() : name.trim(), everything(settings)));
		save();
	}

	static void update(Setup setup, Settings settings) {
		setup.settings = everything(settings);
		save();
	}

	static void delete(Setup setup) {
		all().remove(setup);
		save();
	}

	static String freeName() {
		int number = 1;
		while (named("My setup " + number)) number++;
		return "My setup " + number;
	}

	private static boolean named(String name) {
		return all().stream().anyMatch(s -> s.name.equals(name));
	}

	/** Makes a setup ready to use. Its loadouts join the ones that are here already, without replacing any. */
	static Settings use(Settings setup) {
		Map<String, String> renamed = new HashMap<>();
		boolean added = false;
		for (Loadout loadout : setup.loadouts) {
			Loadout here = Loadouts.GAME.find(loadout.id);
			Loadout same = here != null && same(here, loadout) ? here : Loadouts.GAME.all().stream().filter(l -> same(l, loadout)).findFirst().orElse(null);
			if (same == null) {
				same = new Loadout();
				if (here == null) same.id = loadout.id;
				same.name = Loadouts.GAME.freeName(loadout.name);
				same.slots = loadout.slots;
				Loadouts.GAME.all().add(same);
				added = true;
			}
			renamed.put(loadout.id, same.id);
		}
		if (added) Loadouts.GAME.save();
		setup.loadout = renamed.getOrDefault(setup.loadout, setup.loadout);
		setup.loadoutPicks.replaceAll((player, id) -> renamed.getOrDefault(id, id));
		setup.loadouts = new ArrayList<>();
		return setup;
	}

	private static boolean same(Loadout a, Loadout b) {
		return Settings.GSON.toJson(a.slots).equals(Settings.GSON.toJson(b.slots));
	}

	/** One line of text, short enough to send in a chat app. */
	static String text(Settings settings) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (GZIPOutputStream zip = new GZIPOutputStream(bytes)) {
			zip.write(everything(settings).toString().getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	/** Reads a copied setup, also from before 1.4. Null when it isn't one. */
	static Settings read(String text) {
		String json = text.trim();
		if (json.startsWith(PREFIX)) {
			// Some chat apps break long lines.
			try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(json.substring(PREFIX.length()).replaceAll("\\s", ""))))) {
				byte[] bytes = zip.readNBytes(LONGEST + 1);
				if (bytes.length > LONGEST) return null;
				json = new String(bytes, StandardCharsets.UTF_8);
			} catch (IOException | IllegalArgumentException e) {
				return null;
			}
		}
		if (!json.startsWith("{") || !json.contains("\"gatherMode\"")) return null;
		try {
			Settings.GSON.fromJson(json, JsonObject.class);
		} catch (JsonParseException e) {
			return null;
		}
		return Settings.fromJson(json);
	}
}
