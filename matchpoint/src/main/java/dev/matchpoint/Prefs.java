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
		SOUNDS("Sounds", "Sounds from Matchpoint, like the countdown.", "On", "Quiet", "Off"),
		MUSIC("Tunes", "Short tunes when a round gets close or ends.", "On", "Off"),
		HITS("Hit info", "Your damage and their hearts after a hit.", "On", "Off"),
		NUMBERS("Damage numbers", "A number floats up when you hit someone.", "On", "Off"),
		TICK("Hit sound", "A soft tick when you hit someone.", "On", "Off"),
		HEARTBEAT("Low health warning", "A heartbeat and red edges at 3 hearts.", "On", "Off"),
		TIPS("Tips and hints", "Tips, and warnings about hunger, arrows and gear.", "On", "Off"),
		REFILL("Refill my hand", "Refills your hand from your bag.", "On", "Off"),
		SUMMARY("Summary after a round", "Opens the scores and awards by itself.", "On", "Off"),
		TITLES("Big titles", "Big words in the middle of your screen.", "On", "Off"),
		MOTION("Moving menus", "Pages, titles and the score move a little.", "On", "Off"),
		// How they look to everyone. The number is the level that brings it.
		KILL(true, "Kill effect", "soul_lantern", "What everyone sees when you get a kill.", "Souls", "Sparks", "Hearts", "Confetti", "Notes", "Petals", "Embers", "Magic", "Snow", "Lightning@2", "Gold@3", "Bubbles@4", "Rainbow@5", "Ghost@7", "Black hole@8", "Fireworks@10", "Falling anvil@12", "Off"),
		WIN(true, "Win effect", "firework_rocket", "What everyone sees when you win.", "Fireworks", "Confetti", "Hearts", "Notes", "Petals", "Lightning", "Gold@3", "Rainbow@5", "Thunder@7", "Volcano@9", "Big show@12", "Off"),
		DANCE(true, "Win dance", "music_disc_cat", "What you do when you win.", "Off", "Dancers@2", "Crown@4", "Statue@6", "Chickens@9"),
		TRAIL(true, "Trail", "leather_boots", "What you leave behind when you run.", "Off", "Sparks@2", "Petals@3", "Notes@4", "Flames@5", "Snow@6", "Hearts@7", "Magic@8", "Gold@10", "Rainbow@11", "Stars@13"),
		SOUND(true, "Kill sound", "bell", "What you hear when you get a kill.", "Pling", "Bell@2", "Crystal@3", "Meow@4", "Anvil@5", "Level up@6", "Goat@8", "Villager@9", "Wither@11", "Dragon@13", "Off"),
		TITLE(true, "Title", "name_tag", "Behind your name when you win.", "Off", "the Brave@2", "the Quick@3", "the Lucky@4", "the Sneaky@5", "the Loud@6", "the Unlucky@7", "the Chosen@8", "the Wise@10", "the Unstoppable@11", "the Great@13", "the Legend@15");

		final String label;
		final String help;
		final List<String> choices;
		/** For the ones in the wardrobe: their picture, and what one of them is called in a sentence. */
		final String icon, one;
		private final Map<String, Integer> levels = new HashMap<>();

		Pref(String label, String help, String... choices) {
			this.label = label;
			this.help = help;
			this.choices = List.of(choices);
			icon = one = null;
		}

		Pref(boolean looks, String label, String icon, String help, String first, String... others) {
			this.label = label;
			this.help = help;
			this.icon = icon;
			one = label.toLowerCase(java.util.Locale.ROOT);
			List<String> all = new java.util.ArrayList<>(List.of(first));
			for (String other : others) {
				String[] parts = other.split("@");
				all.add(parts[0]);
				if (parts.length > 1) levels.put(parts[0], Integer.parseInt(parts[1]));
			}
			choices = List.copyOf(all);
		}

		/** Whether it's in the wardrobe, and not in the settings. */
		boolean looks() {
			return icon != null;
		}

		/** The level someone needs for it. */
		int level(String choice) {
			return levels.getOrDefault(choice, 1);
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
