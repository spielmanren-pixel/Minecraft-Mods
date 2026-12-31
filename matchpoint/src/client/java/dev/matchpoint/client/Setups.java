package dev.matchpoint.client;

import dev.matchpoint.Loadout;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** What this computer keeps for itself, and the loadouts that come with a preset. */
final class Setups {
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
			Files.writeString(SHOWN, "You've seen the tutorial. Delete this file, or type /mp tour, to see it again.");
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

}
