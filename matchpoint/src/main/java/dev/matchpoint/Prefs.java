package dev.matchpoint;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** What each player set just for themselves. It's kept in the world, so nobody has to set it twice. */
final class Prefs {
	/** Something to set, with its choices. The first one is what everyone starts with. */
	enum Pref {
		SOUNDS("Sounds", "Matchpoint's own sounds, like the countdown and the heartbeat.", "On", "Quiet", "Off"),
		HITS("Hit info", "What your hits did and how much health is left, above your hotbar.", "On", "Off"),
		NUMBERS("Damage numbers", "A number floats up from whoever you hit, with what it did. Only you see it.", "On", "Off"),
		TICK("Hit sound", "A soft tick when your sword or fist lands a hit.", "On", "Off"),
		HEARTBEAT("Low health heartbeat", "A heartbeat when you're down to 3 hearts.", "On", "Off"),
		TIPS("Tips and hints", "A tip each round, and warnings about hunger, arrows and things about to break.", "On", "Off"),
		REFILL("Refill my hand", "When you use up what you're holding, more of the same from your bag takes its place.", "On", "Off"),
		SUMMARY("Summary after a round", "The page with everyone's scores and awards. When it's off, it's one click in chat.", "On", "Off"),
		TITLES("Big titles", "Numbers and words in the middle of your screen. The countdown always shows.", "On", "Off"),
		KILL("My kill effect", "What everyone sees when you take someone out.", "Souls", "Sparks", "Hearts", "Confetti", "Notes", "Petals", "Embers", "Magic", "Snow", "Off"),
		WIN("My win effect", "What everyone sees around you when you win.", "Fireworks", "Confetti", "Hearts", "Notes", "Petals", "Lightning", "Off");

		final String label;
		final String help;
		final List<String> choices;

		Pref(String label, String help, String... choices) {
			this.label = label;
			this.help = help;
			this.choices = List.of(choices);
		}
	}

	private final Path file;
	private final Map<UUID, Map<Pref, Integer>> all = new HashMap<>();
	/** What everyone put on the first page of the Bed Wars shop. */
	private final Map<UUID, List<String>> quick = new HashMap<>();
	private boolean changed;

	Prefs(Path file) {
		this.file = file;
		try {
			if (!Files.exists(file)) return;
			JsonObject saved = Settings.GSON.fromJson(Files.readString(file), JsonObject.class);
			if (saved == null) return;
			for (var e : saved.entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				Map<Pref, Integer> mine = new EnumMap<>(Pref.class);
				if (e.getValue().getAsJsonObject().get("QUICK") instanceof com.google.gson.JsonArray page) {
					List<String> keys = new java.util.ArrayList<>();
					page.forEach(k -> keys.add(k.getAsString()));
					quick.put(UUID.fromString(e.getKey()), keys);
				}
				for (Pref pref : Pref.values()) {
					var choice = e.getValue().getAsJsonObject().get(pref.name());
					if (choice == null || !choice.isJsonPrimitive()) continue;
					int i = pref.choices.indexOf(choice.getAsString());
					if (i > 0) mine.put(pref, i);
				}
				if (!mine.isEmpty()) all.put(UUID.fromString(e.getKey()), mine);
			}
		} catch (IOException | JsonParseException | IllegalArgumentException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	void save() {
		if (!changed) return;
		changed = false;
		JsonObject saved = new JsonObject();
		all.forEach((id, mine) -> {
			JsonObject one = new JsonObject();
			mine.forEach((pref, i) -> one.addProperty(pref.name(), pref.choices.get(i)));
			if (!mine.isEmpty()) saved.add(id.toString(), one);
		});
		quick.forEach((id, keys) -> {
			JsonObject one = saved.get(id.toString()) instanceof JsonObject had ? had : new JsonObject();
			com.google.gson.JsonArray page = new com.google.gson.JsonArray();
			keys.forEach(page::add);
			one.add("QUICK", page);
			saved.add(id.toString(), one);
		});
		try {
			Files.writeString(file, Settings.GSON.toJson(saved));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Someone's first page in the shop, or null when they never changed it. */
	List<String> quick(UUID id) {
		return quick.get(id);
	}

	void quick(UUID id, List<String> keys) {
		quick.put(id, List.copyOf(keys));
		changed = true;
	}

	private int at(UUID id, Pref pref) {
		return all.getOrDefault(id, Map.of()).getOrDefault(pref, 0);
	}

	/** The choice, in words. */
	String shown(UUID id, Pref pref) {
		return pref.choices.get(at(id, pref));
	}

	boolean on(UUID id, Pref pref) {
		return !shown(id, pref).equals("Off");
	}

	void set(UUID id, Pref pref, String choice) {
		int i = pref.choices.indexOf(choice);
		if (i < 0) return;
		Map<Pref, Integer> mine = all.computeIfAbsent(id, x -> new EnumMap<>(Pref.class));
		if (i == 0) mine.remove(pref);
		else mine.put(pref, i);
		if (mine.isEmpty()) all.remove(id);
		// The sounds everything asks about on its way out.
		if (pref == Pref.SOUNDS) {
			if (choice.equals("Off")) Game.QUIET.add(id);
			else Game.QUIET.remove(id);
		}
		changed = true;
	}

	/** On to the next choice. The name comes from their computer, so it may be anything. */
	void click(ServerPlayer player, String name, int by) {
		for (Pref pref : Pref.values()) if (pref.name().equals(name)) set(player.getUUID(), pref, pref.choices.get(Math.floorMod(at(player.getUUID(), pref) + by, pref.choices.size())));
	}

	/** Who turned the sounds off, for when the world opens. */
	List<UUID> silent() {
		return all.keySet().stream().filter(id -> shown(id, Pref.SOUNDS).equals("Off")).toList();
	}
}
