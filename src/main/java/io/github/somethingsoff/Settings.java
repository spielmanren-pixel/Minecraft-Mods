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
				}
			}
		} catch (IOException | RuntimeException e) {
			SomethingsOff.failed("reading settings", e);
		}
	}

	static void save() {
		try {
			Files.writeString(file(), GSON.toJson(current));
		} catch (IOException e) {
			SomethingsOff.failed("saving settings", e);
		}
	}
}
