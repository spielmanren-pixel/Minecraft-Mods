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
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.loader.api.FabricLoader;

/** Presets as text, to send to someone else, and the loadouts that come with one. Both hold every single choice. */
final class Setups {
	private static final int LONGEST = 8 * 1024 * 1024;
	private static final String PREFIX = "MATCHPOINT:";
	private static final Path FOLDER = FabricLoader.getInstance().getConfigDir().resolve("matchpoint");
	private static final Path FILE = FOLDER.resolve("setups.json");
	private static final Path SHOWN = FOLDER.resolve("shown-around.txt");

	/** Whether whoever plays on this computer has been shown around in the panel. */
	static boolean shownAround() {
		return Files.exists(SHOWN);
	}

	static void shown() {
		try {
			Files.createDirectories(FOLDER);
			Files.writeString(SHOWN, "You've been shown around in the panel. Delete this file, or type /mp tour, to see it again.");
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", SHOWN, e);
		}
	}

	/** What's saved on this computer, for a server somewhere else that has no presets yet. Null when there's nothing. */
	static String mine() {
		try {
			return Files.exists(FILE) ? Files.readString(FILE) : null;
		} catch (IOException e) {
			return null;
		}
	}

	private Setups() {
	}

	private static JsonObject everything(Settings settings) {
		Settings copy = settings.copy();
		copy.loadouts = Loadouts.GAME.all();
		return Settings.GSON.fromJson(copy.toJson(), JsonObject.class);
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
		return text(everything(settings));
	}

	/** The same for a preset, which has its own loadouts in it. */
	static String text(JsonObject whole) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (GZIPOutputStream zip = new GZIPOutputStream(bytes)) {
			zip.write(whole.toString().getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	/** One loadout, to send to a friend who makes games too. */
	static String text(Loadout loadout) {
		JsonObject whole = new JsonObject();
		whole.add("loadout", Settings.GSON.toJsonTree(loadout));
		return text(whole);
	}

	/** Reads a copied loadout. It becomes a new one here. Null when the text is something else. */
	static Loadout loadout(String text) {
		String json = plain(text);
		if (json == null || !json.startsWith("{\"loadout\"")) return null;
		try {
			Loadout sent = Settings.GSON.fromJson(Settings.GSON.fromJson(json, JsonObject.class).get("loadout"), Loadout.class);
			if (sent == null || sent.name == null || sent.slots == null) return null;
			Loadout made = new Loadout();
			made.name = sent.name.length() > 24 ? sent.name.substring(0, 24) : sent.name;
			made.slots = sent.slots;
			return made;
		} catch (JsonParseException e) {
			return null;
		}
	}

	/** Takes apart what was made short to send it, or gives it back as it is. Null when it's broken. */
	private static String plain(String text) {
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
		return json;
	}

	/** Reads a copied setup, also from before 1.4. Null when it isn't one. */
	static Settings read(String text) {
		String json = plain(text);
		if (json == null || !json.startsWith("{") || !json.contains("\"gatherMode\"")) return null;
		try {
			Settings.GSON.fromJson(json, JsonObject.class);
		} catch (JsonParseException e) {
			return null;
		}
		return Settings.fromJson(json);
	}
}
