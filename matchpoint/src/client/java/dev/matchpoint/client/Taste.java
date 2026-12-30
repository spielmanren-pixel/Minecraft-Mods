package dev.matchpoint.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import dev.matchpoint.Matchpoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** How someone likes the mod to look. Only for them, kept on their computer. */
final class Taste {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchpoint").resolve("look.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Taste now;

	/** Smaller, normal or bigger: -1, 0 or 1. */
	int size;
	/** Things move, instead of being where they go right away. */
	boolean motion = true;
	/** The score, the countdowns and everything else during a game look like the menu, instead of like the game's own. */
	boolean display = true;
	/** The soft clicks. */
	boolean clicks = true;

	private Taste() {
	}

	static Taste get() {
		if (now != null) return now;
		try {
			if (Files.exists(FILE)) now = GSON.fromJson(Files.readString(FILE), Taste.class);
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", FILE, e);
		}
		if (now == null) now = new Taste();
		now.use();
		return now;
	}

	/** It was changed. */
	void keep() {
		use();
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(this));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", FILE, e);
		}
	}

	private void use() {
		size = Math.clamp(size, -1, 1);
		Motion.calm = !motion;
	}

	static int size() {
		return get().size;
	}
}
