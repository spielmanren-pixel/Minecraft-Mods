package dev.onebrain;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Everything in the menu. */
public final class Settings {
	public enum Often {
		RARE("Rare", 150), NORMAL("Normal", 60), CONSTANT("Constant", 15);

		public final String title;
		/** Average seconds between random events. */
		public final int seconds;

		Often(String title, int seconds) {
			this.title = title;
			this.seconds = seconds;
		}
	}

	public enum Preset {
		CHILL("Chill"), NORMAL("Normal"), CHAOS("Chaos"), SURPRISE_ME("Surprise Me");

		public final String title;

		Preset(String title) {
			this.title = title;
		}
	}

	public static final int NEVER = 0;
	/** What the "switch every" slider steps through, in seconds. */
	public static final int[] SWITCH_STEPS = {30, 45, 60, 90, 120, 180, 240, 300, 420, 600, 900, 1200, 1800, NEVER};
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public int players = 3;
	public int switchSeconds = 300;
	public boolean randomTiming = false;
	public int countdown = 5;
	public boolean randomOrder = false;
	public boolean swapOnDeath = true;
	public Often often = Often.NORMAL;
	public Set<Extra> extras = new LinkedHashSet<>();

	public boolean has(Extra extra) {
		return extras.contains(extra);
	}

	public void set(Extra extra, boolean on) {
		if (on) {
			extras.add(extra);
		} else {
			extras.remove(extra);
		}
	}

	/** Changes how the game plays, but not how many people play it. */
	public void apply(Preset preset, RandomGenerator random) {
		switchSeconds = 300;
		randomTiming = false;
		countdown = 5;
		randomOrder = false;
		swapOnDeath = true;
		often = Often.NORMAL;
		extras = new LinkedHashSet<>();
		switch (preset) {
			case NORMAL -> {
			}
			case CHILL -> {
				switchSeconds = 600;
				swapOnDeath = false;
			}
			case CHAOS -> {
				switchSeconds = 60;
				randomTiming = true;
				randomOrder = true;
				countdown = 3;
				often = Often.CONSTANT;
				// Not knowing your role on top of all this is just confusing.
				extras.addAll(EnumSet.complementOf(EnumSet.of(Extra.MYSTERY_ROLES)));
			}
			case SURPRISE_ME -> {
				switchSeconds = SWITCH_STEPS[random.nextInt(SWITCH_STEPS.length - 1)];
				randomTiming = random.nextBoolean();
				countdown = random.nextInt(11);
				randomOrder = random.nextBoolean();
				swapOnDeath = random.nextBoolean();
				often = Often.values()[random.nextInt(Often.values().length)];
				for (Extra extra : Extra.values()) {
					set(extra, random.nextInt(3) == 0);
				}
			}
		}
	}

	/** Puts anything out of range, or missing, back to something that works. */
	public Settings tidy() {
		players = Math.clamp(players, 2, 4);
		switchSeconds = switchSeconds <= 0 ? NEVER : Math.clamp(switchSeconds, 30, 1800);
		countdown = Math.clamp(countdown, 0, 30);
		often = often == null ? Often.NORMAL : often;
		extras = extras == null ? new LinkedHashSet<>() : new LinkedHashSet<>(extras);
		extras.removeIf(Objects::isNull);
		return this;
	}

	public String write() {
		return GSON.toJson(this);
	}

	public static Settings read(String json) {
		try {
			Settings settings = GSON.fromJson(json, Settings.class);
			return settings == null ? new Settings() : settings.tidy();
		} catch (JsonParseException e) {
			return new Settings();
		}
	}

	public static Settings load(Path file) {
		try {
			return Files.exists(file) ? read(Files.readString(file)) : new Settings();
		} catch (IOException e) {
			OneBrain.LOG.warn("Could not read {}, using the normal settings", file, e);
			return new Settings();
		}
	}

	public void save(Path file) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, write());
		} catch (IOException e) {
			OneBrain.LOG.warn("Could not save {}", file, e);
		}
	}
}
