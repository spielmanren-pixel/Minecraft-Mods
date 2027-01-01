package dev.matchpoint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Where everything is kept that has to stay: stats, records, presets, loadouts, maps, replays and everyone's options.
 *
 * <p>Every modpack has a folder of its own, and whoever starts another one or makes a new world had to begin from
 * nothing. So all of it is in one place for the whole computer now, outside of any modpack. What's in a modpack's own
 * folder is brought along the first time the mod runs there, and never deleted. There's a copy of everything from every
 * day it was used.
 */
public final class Vault {
	/** How many days of copies there are. Of every month before that there's one, for good. */
	private static final int DAYS = 14;
	/** What's only ever the best someone did, and can't be added up. */
	private static final Set<String> BEST = Set.of("streak", "shot", "bestRow", "combo");

	private static Path root;

	private Vault() {
	}

	/** The folder everything is in. It has the same files in it as a modpack's own folder had before. */
	public static synchronized Path folder() {
		if (root == null) open(home(), FabricLoader.getInstance().getConfigDir());
		return root;
	}

	/** The one place for this computer. A server only has one folder anyway, and games that are only tests leave nothing behind. */
	private static Path home() {
		Path own = FabricLoader.getInstance().getConfigDir();
		if (FabricLoader.getInstance().isDevelopmentEnvironment() || FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) return own;
		String data = System.getenv("APPDATA"), user = System.getProperty("user.home", ""), system = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
		if (system.contains("win") && data != null && !data.isBlank()) return Path.of(data, "Matchpoint");
		if (user.isBlank()) return own;
		return system.contains("mac") ? Path.of(user, "Library", "Application Support", "Matchpoint") : Path.of(user, ".local", "share", "matchpoint");
	}

	/** Uses this folder from now on, and brings along what a modpack has in its own. */
	static synchronized void open(Path home, Path pack) {
		root = pack;
		if (!home.equals(pack)) try {
			Files.createDirectories(home);
			// Nobody gets further than this when it can't be written.
			Files.writeString(home.resolve("README.txt"), "Everything Matchpoint keeps for all your worlds and modpacks is in here.\nTo move to another computer, take this whole folder along.\n");
			root = home;
			bring(pack, home);
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not use all of {}, what was in {} is still there", home, pack, e);
		}
		copy();
	}

	// What's in a world

	/** The tests make many worlds, and none of them should know about the one before. */
	static boolean apart = FabricLoader.getInstance().isDevelopmentEnvironment();

	/** Where what players did and chose in a world goes, so it's there in all of their worlds. */
	static Path world(Path world) {
		return apart ? world : folder();
	}

	/** Whether what this world has of its own still has to be brought along. */
	static boolean fresh(Path world) {
		return !world(world).equals(world) && !known().contains(place(world));
	}

	/** It has been. */
	static void done(Path world) {
		Set<String> places = known();
		if (!world(world).equals(world) && places.add(place(world))) remember(places);
	}

	private static String place(Path path) {
		return path.toAbsolutePath().normalize().toString();
	}

	private static Set<String> known() {
		Set<String> places = new LinkedHashSet<>();
		if (read(root.resolve("matchpoint").resolve("brought.json")) instanceof JsonArray had) had.forEach(e -> places.add(e.getAsString()));
		return places;
	}

	private static void remember(Set<String> places) {
		keep(root.resolve("matchpoint").resolve("brought.json"), places);
	}

	// What's in a modpack's folder

	private static final List<String> LISTS = List.of("matchpoint/setups.json", "matchpoint/loadouts.json", "matchpoint/owner-gear.json"), SINGLE = List.of("matchpoint.json", "matchpoint/look.json", "matchpoint/shown-around.txt", "matchpoint/setup-1.json", "matchpoint/setup-2.json", "matchpoint/setup-3.json");

	private static void bring(Path from, Path to) throws IOException {
		Set<String> places = known();
		if (!places.add(place(from))) return;
		Files.createDirectories(to.resolve("matchpoint"));
		for (String name : SINGLE) if (Files.exists(from.resolve(name)) && !Files.exists(to.resolve(name))) Files.copy(from.resolve(name), to.resolve(name));
		for (String name : LISTS) write(to.resolve(name), both(read(to.resolve(name)), read(from.resolve(name))));
		write(to.resolve("matchpoint/shown-around.json"), strings(read(to.resolve("matchpoint/shown-around.json")), read(from.resolve("matchpoint/shown-around.json"))));
		Path maps = from.resolve("matchpoint").resolve("maps");
		if (Files.isDirectory(maps)) {
			Files.createDirectories(to.resolve("matchpoint").resolve("maps"));
			for (Path map : list(maps)) {
				Path there = to.resolve("matchpoint").resolve("maps").resolve(map.getFileName().toString());
				if (Files.isRegularFile(map) && !Files.exists(there)) Files.copy(map, there);
			}
		}
		// Only ever once, because this adds up.
		remember(places);
		write(to.resolve("matchpoint-stats.json"), stats(read(to.resolve("matchpoint-stats.json")), read(from.resolve("matchpoint-stats.json"))));
		write(to.resolve("matchpoint-online.json"), online(read(to.resolve("matchpoint-online.json")), read(from.resolve("matchpoint-online.json"))));
		Matchpoint.LOGGER.info("Brought what was in {} to {}", from, to);
	}

	/** Everything that's in one of the two lists. What's in both counts once. */
	static JsonElement both(JsonElement mine, JsonElement other) {
		if (!(other instanceof JsonArray more)) return mine;
		if (!(mine instanceof JsonArray here)) return other;
		Set<String> ids = new HashSet<>();
		for (JsonElement e : here) ids.add(id(e));
		for (JsonElement e : more) if (ids.add(id(e))) here.add(e);
		return here;
	}

	private static String id(JsonElement e) {
		return e instanceof JsonObject o && o.has("id") ? o.get("id").getAsString() : e.toString();
	}

	private static JsonElement strings(JsonElement mine, JsonElement other) {
		return both(mine, other);
	}

	/** Two lots of stats. The same player in both is added up, unless one of them is only an older copy of the other. */
	static JsonElement stats(JsonElement mine, JsonElement other) {
		if (!(other instanceof JsonObject more) || !(more.get("players") instanceof JsonObject theirs)) return mine;
		if (!(mine instanceof JsonObject here) || !(here.get("players") instanceof JsonObject ours)) return other;
		for (Map.Entry<String, JsonElement> e : theirs.entrySet()) {
			if (!(e.getValue() instanceof JsonObject b)) continue;
			if (!(ours.get(e.getKey()) instanceof JsonObject a)) {
				ours.add(e.getKey(), b);
				continue;
			}
			JsonObject newer = when(a, "seen") >= when(b, "seen") ? a : b, older = newer == a ? b : a;
			ours.add(e.getKey(), when(a, "first") == when(b, "first") ? newer : sum(newer, older));
		}
		if (more.get("brought") instanceof JsonArray worlds) here.add("brought", both(here.get("brought"), worlds));
		return here;
	}

	private static long when(JsonObject line, String what) {
		return line.has(what) ? line.get(what).getAsLong() : 0;
	}

	private static JsonObject sum(JsonObject newer, JsonObject older) {
		JsonObject all = newer.deepCopy();
		for (Map.Entry<String, JsonElement> e : older.entrySet()) {
			String what = e.getKey();
			JsonElement a = all.get(what), b = e.getValue();
			if (a == null) all.add(what, b);
			else if (a instanceof JsonObject x && b instanceof JsonObject y) all.add(what, sum(x, y));
			else if (!a.isJsonPrimitive() || !a.getAsJsonPrimitive().isNumber() || !b.isJsonPrimitive() || !b.getAsJsonPrimitive().isNumber() || what.equals("seen") || what.equals("row")) continue;
			else if (what.equals("first")) all.addProperty(what, Math.min(a.getAsLong(), b.getAsLong()));
			else {
				double value = BEST.contains(what) ? Math.max(a.getAsDouble(), b.getAsDouble()) : a.getAsDouble() + b.getAsDouble();
				if (value == Math.rint(value)) all.addProperty(what, (long) value);
				else all.addProperty(what, value);
			}
		}
		return all;
	}

	/** This computer stays who it is for the worldwide leaderboard, and whatever still waits is sent as well. */
	private static JsonElement online(JsonElement mine, JsonElement other) {
		if (!(other instanceof JsonObject more)) return mine;
		if (!(mine instanceof JsonObject here)) return other;
		if (more.get("queue") instanceof JsonArray waiting) {
			JsonArray all = here.get("queue") instanceof JsonArray had ? had : new JsonArray();
			waiting.forEach(all::add);
			here.add("queue", all);
		}
		for (String what : List.of("told", "hidden")) if (more.get(what) instanceof JsonArray) here.add(what, both(here.get(what), more.get(what)));
		return here;
	}

	// Files

	public static JsonElement read(Path file) {
		return read(file, JsonElement.class);
	}

	/** What's in a file, or null when it isn't there. What can't be read is kept under another name, and the copy of it is used. */
	public static <T> T read(Path file, Class<T> as) {
		for (Path from : List.of(file, spare(file))) {
			if (!Files.exists(from)) continue;
			try {
				T read = Settings.GSON.fromJson(Files.readString(from), as);
				if (read != null && !(read instanceof JsonNull)) return read;
			} catch (IOException | RuntimeException e) {
				Matchpoint.LOGGER.warn("Could not read {}", from, e);
				broken(from);
			}
		}
		T old = fromCopies(file, as);
		if (old != null) Matchpoint.LOGGER.warn("Took {} from the newest copy of it", file);
		return old;
	}

	private static Path spare(Path file) {
		return file.resolveSibling(file.getFileName() + ".bak");
	}

	/** Never write over something that might still be rescued. */
	private static void broken(Path file) {
		try {
			Files.copy(file, file.resolveSibling(file.getFileName() + "." + System.currentTimeMillis() + ".unreadable"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not keep {}", file, e);
		}
	}

	public static void write(Path file, JsonElement what) throws IOException {
		if (what != null) write(file, Settings.GSON.toJson(what));
	}

	/** The same, for whoever can only say that it went wrong. */
	public static void keep(Path file, Object what) {
		try {
			write(file, what instanceof String text ? text : Settings.GSON.toJson(what));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** All of it or nothing: a computer that turns off in the middle of this leaves the file the way it was. */
	public static synchronized void write(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp"), spare = spare(file);
		Files.writeString(temp, text);
		// A file that broke never takes the place of its good copy.
		if (Files.exists(file) && Files.readString(file).strip().matches("(?s).*[}\\]]")) Files.copy(file, spare, StandardCopyOption.REPLACE_EXISTING);
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	private static List<Path> list(Path folder) throws IOException {
		try (Stream<Path> all = Files.list(folder)) {
			return all.sorted().toList();
		}
	}

	// Copies

	private static Path copies() {
		return root.resolve("matchpoint").resolve("copies");
	}

	/** Once a day, everything but replays as it is now. */
	static void copy() {
		try {
			Path today = copies().resolve(LocalDate.now().toString());
			if (Files.exists(today)) return;
			List<Path> all = new ArrayList<>();
			for (Path file : list(root)) if (file.getFileName().toString().matches("matchpoint.*\\.json")) all.add(file);
			if (Files.isDirectory(root.resolve("matchpoint"))) for (Path file : list(root.resolve("matchpoint"))) if (file.getFileName().toString().endsWith(".json")) all.add(file);
			Path maps = root.resolve("matchpoint").resolve("maps");
			if (Files.isDirectory(maps)) for (Path file : list(maps)) if (Files.isRegularFile(file)) all.add(file);
			if (all.isEmpty()) return;
			for (Path file : all) {
				Path to = today.resolve(root.relativize(file).toString());
				Files.createDirectories(to.getParent());
				Files.copy(file, to, StandardCopyOption.REPLACE_EXISTING);
			}
			thin();
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not make today's copy", e);
		}
	}

	/** Old days go, but the first one of every month stays. */
	private static void thin() throws IOException {
		List<Path> days = list(copies()).stream().filter(d -> d.getFileName().toString().matches("\\d{4}-\\d\\d-\\d\\d")).toList();
		Set<String> months = new HashSet<>();
		for (int i = 0; i < days.size(); i++) {
			boolean first = months.add(days.get(i).getFileName().toString().substring(0, 7));
			if (first || i >= days.size() - DAYS) continue;
			try (Stream<Path> inside = Files.walk(days.get(i))) {
				for (Path file : inside.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(file);
			}
		}
	}

	private static <T> T fromCopies(Path file, Class<T> as) {
		if (root == null || !file.startsWith(root) || !Files.isDirectory(copies())) return null;
		try {
			List<Path> days = list(copies());
			for (int i = days.size() - 1; i >= 0; i--) {
				Path there = days.get(i).resolve(root.relativize(file).toString());
				if (!Files.exists(there)) continue;
				try {
					T read = Settings.GSON.fromJson(Files.readString(there), as);
					if (read != null && !(read instanceof JsonNull)) return read;
				} catch (IOException | RuntimeException e) {
					Matchpoint.LOGGER.warn("Could not read {}", there, e);
				}
			}
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not look through the copies", e);
		}
		return null;
	}
}
