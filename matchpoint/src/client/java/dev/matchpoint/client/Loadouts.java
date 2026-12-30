package dev.matchpoint.client;

import com.google.gson.JsonParseException;
import dev.matchpoint.Loadout;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** A collection of loadouts. Every change is written straight to disk, so they stay until deleted. */
final class Loadouts {
	/** For games. The server and friends get to know these. */
	static final Loadouts GAME = new Loadouts("loadouts", "Loadout");
	/** The owner's own gear. Never part of the settings, so it's never in a copied setup or in a menu for friends. */
	static final Loadouts MINE = new Loadouts("owner-gear", "My gear");

	private final Path file;
	private final String word;
	private List<Loadout> all;
	/** How all of them were before the last changes, the newest first. */
	private final Deque<String> past = new ArrayDeque<>();
	private String last;
	private long changedAt;

	private Loadouts(String file, String word) {
		this.file = FabricLoader.getInstance().getConfigDir().resolve("matchpoint").resolve(file + ".json");
		this.word = word;
	}

	List<Loadout> all() {
		// In a friend's panel the loadouts are the owner's, and only to look at.
		if (this == GAME && MatchpointClient.friendMode()) return MatchpointClient.settings().loadouts == null ? new ArrayList<>() : MatchpointClient.settings().loadouts;
		if (all != null) return all;
		all = new ArrayList<>();
		try {
			if (Files.exists(file)) {
				all.addAll(read(Files.readString(file)));
			}
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
			// Never write over loadouts that might still be rescued.
			try {
				Files.copy(file, file.resolveSibling(file.getFileName().toString().replace(".json", "-unreadable.json")), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				Matchpoint.LOGGER.warn("Could not keep a copy of {}", file);
			}
		}
		last = Settings.GSON.toJson(all);
		return all;
	}

	private static List<Loadout> read(String json) {
		List<Loadout> found = new ArrayList<>();
		Loadout[] saved = Settings.GSON.fromJson(json, Loadout[].class);
		if (saved != null) for (Loadout l : saved) if (l != null && l.id != null && l.name != null && l.slots != null) found.add(l);
		return found;
	}

	boolean canUndo() {
		return !past.isEmpty();
	}

	/** Back to how all of them were before the last change. */
	boolean undo() {
		if (past.isEmpty()) return false;
		last = past.pop();
		all().clear();
		all().addAll(read(last));
		changedAt = 0;
		write(last);
		return true;
	}

	/** Another one just like it. */
	Loadout copy(Loadout of) {
		Loadout made = new Loadout();
		made.name = freeName(of.name.replaceAll(" \\(\\d+\\)$", ""));
		made.slots = new ArrayList<>(of.slots);
		all().add(all().indexOf(of) + 1, made);
		save();
		return made;
	}

	Loadout find(String id) {
		return all().stream().filter(l -> l.id.equals(id)).findFirst().orElse(null);
	}

	Loadout create() {
		Loadout loadout = new Loadout();
		int number = 1;
		while (named(word + " " + number)) number++;
		loadout.name = word + " " + number;
		all().add(loadout);
		save();
		return loadout;
	}

	/** The same name, or with a number behind it when it's taken. */
	String freeName(String name) {
		if (!named(name)) return name;
		int number = 2;
		while (named(name + " (" + number + ")")) number++;
		return name + " (" + number + ")";
	}

	private boolean named(String name) {
		return all().stream().anyMatch(l -> l.name.equals(name));
	}

	void delete(Loadout loadout) {
		all().remove(loadout);
		save();
	}

	void save() {
		if (this == GAME && MatchpointClient.friendMode()) return;
		String now = Settings.GSON.toJson(all());
		if (now.equals(last)) return;
		// Typing a name or scrolling an amount is one change, not one for every step.
		long time = System.currentTimeMillis();
		if (last != null && (past.isEmpty() || time - changedAt > 700)) past.push(last);
		while (past.size() > 50) past.removeLast();
		changedAt = time;
		last = now;
		write(now);
	}

	private void write(String json) {
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, json);
			Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}
}
