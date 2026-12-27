package dev.matchpoint.client;

import com.google.gson.JsonParseException;
import dev.matchpoint.Loadout;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** The host's loadouts. Every change is written straight to disk, so they stay until deleted. */
final class Loadouts {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchpoint").resolve("loadouts.json");
	private static List<Loadout> all;

	private Loadouts() {
	}

	static List<Loadout> all() {
		if (all != null) return all;
		all = new ArrayList<>();
		try {
			if (Files.exists(FILE)) {
				Loadout[] saved = Settings.GSON.fromJson(Files.readString(FILE), Loadout[].class);
				if (saved != null) for (Loadout l : saved) if (l != null && l.id != null && l.name != null && l.slots != null) all.add(l);
			}
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", FILE, e);
			// Never write over loadouts that might still be rescued.
			try {
				Files.copy(FILE, FILE.resolveSibling("loadouts-unreadable.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				Matchpoint.LOGGER.warn("Could not keep a copy of {}", FILE);
			}
		}
		return all;
	}

	static Loadout find(String id) {
		return all().stream().filter(l -> l.id.equals(id)).findFirst().orElse(null);
	}

	static Loadout create() {
		Loadout loadout = new Loadout();
		int number = 1;
		while (named("Loadout " + number)) number++;
		loadout.name = "Loadout " + number;
		all().add(loadout);
		save();
		return loadout;
	}

	private static boolean named(String name) {
		return all().stream().anyMatch(l -> l.name.equals(name));
	}

	static void delete(Loadout loadout) {
		all().remove(loadout);
		save();
	}

	static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path temp = FILE.resolveSibling("loadouts.json.tmp");
			Files.writeString(temp, Settings.GSON.toJson(all()));
			Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
