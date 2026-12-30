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
public final class Prefs {
	/** Something to set, with its choices. The first one is what everyone starts with. */
	public enum Pref {
		SOUNDS("Sounds", "Sounds from Matchpoint, like the countdown.", "On", "Quiet", "Off"),
		HITS("Hit info", "Your damage and their hearts after a hit.", "On", "Off"),
		NUMBERS("Damage numbers", "A number floats up when you hit someone.", "On", "Off"),
		HEARTBEAT("Low health warning", "Red edges at 3 hearts.", "On", "Off"),
		REFILL("Refill my hand", "Refills your hand from your bag.", "On", "Off"),
		SUMMARY("Summary after a round", "Opens the scores by itself.", "On", "Off"),
		TITLES("Big titles", "Big words in the middle of your screen.", "On", "Off"),
		MOTION("Moving menus", "Pages, titles and the score move a little.", "On", "Off");

		public final String label, help;
		public final List<String> choices;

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
	/** What goes in which place of their hotbar. */
	private final Map<UUID, List<String>> bar = new HashMap<>();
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
				list(e, "QUICK", quick);
				list(e, "BAR", bar);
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
		Map.of("QUICK", quick, "BAR", bar).forEach((what, lists) -> lists.forEach((id, keys) -> {
			JsonObject one = saved.get(id.toString()) instanceof JsonObject had ? had : new JsonObject();
			com.google.gson.JsonArray page = new com.google.gson.JsonArray();
			keys.forEach(page::add);
			one.add(what, page);
			saved.add(id.toString(), one);
		}));
		try {
			Files.writeString(file, Settings.GSON.toJson(saved));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	private static void list(Map.Entry<String, com.google.gson.JsonElement> e, String what, Map<UUID, List<String>> into) {
		if (!(e.getValue().getAsJsonObject().get(what) instanceof com.google.gson.JsonArray page)) return;
		List<String> keys = new java.util.ArrayList<>();
		page.forEach(k -> keys.add(k.getAsString()));
		into.put(UUID.fromString(e.getKey()), keys);
	}

	/** What goes where in someone's hotbar, or null when they never chose. */
	List<String> bar(UUID id) {
		return bar.get(id);
	}

	void bar(UUID id, List<String> kinds) {
		if (kinds.isEmpty()) bar.remove(id);
		else bar.put(id, List.copyOf(kinds));
		changed = true;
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

	/** One choice for one thing. Both come from their computer, so they may be anything. */
	void choose(UUID id, String name, String choice) {
		for (Pref pref : Pref.values()) if (pref.name().equals(name)) set(id, pref, choice);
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
