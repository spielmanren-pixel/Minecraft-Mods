package dev.matchpoint.client;

import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** The host's own saved setups, one file each. */
final class Setups {
	static final int SLOTS = 3;

	private Setups() {
	}

	private static Path file(int slot) {
		return FabricLoader.getInstance().getConfigDir().resolve("matchpoint").resolve("setup-" + (slot + 1) + ".json");
	}

	/** The saved setup, or null when the slot is empty. */
	static Settings load(int slot) {
		try {
			return Files.exists(file(slot)) ? Settings.fromJson(Files.readString(file(slot))) : null;
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file(slot), e);
			return null;
		}
	}

	static void save(int slot, Settings settings) {
		try {
			Files.createDirectories(file(slot).getParent());
			Files.writeString(file(slot), settings.toJson());
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file(slot), e);
		}
	}
}
