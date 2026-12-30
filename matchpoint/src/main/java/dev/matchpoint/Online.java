package dev.matchpoint;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The worldwide leaderboard: every round that ends here is added to it, and so is every round anyone else hosts with
 * the mod. It only ever sends what the leaderboard shows: names, player ids and scores. All of it happens on the
 * side, so the game never waits for it, and rounds played without internet are sent once there is some.
 */
public final class Online {
	/** One player's part in a round. */
	record Played(String id, String name, boolean won, int xp, Contestant c, int seconds) {
	}

	private static final class Saved {
		/** Where the leaderboard is, or empty when there is none. */
		String address = "";
		/** The owner wants none at all, so the one that comes with the mod isn't used either. */
		boolean none;
		/** This computer, for the leaderboard. Made up, and not anyone's real id. */
		String host = UUID.randomUUID().toString();
		String secret = UUID.randomUUID().toString() + UUID.randomUUID();
		boolean share = true;
		/** The leaderboard that already has what was played here before there was one. */
		String brought = "";
		List<Waiting> queue = new ArrayList<>();
		/** Players who already know about it, and players who don't want to be on it. */
		Set<String> told = new LinkedHashSet<>(), hidden = new LinkedHashSet<>();
	}

	private record Waiting(String path, String body) {
	}

	/** What the leaderboard answered, for one way of sorting it. */
	public static final class Board {
		public String by = "xp", goal = "";
		/** Everyone on it, also those further down. */
		public int total;
		public List<Stats.Line> players = new ArrayList<>();
		/** What went wrong, in words, or null. */
		public String problem;
		transient long at;
		transient boolean asking;
	}

	private static final int MOST_WAITING = 500;
	/** How long an answer is good for, in milliseconds. */
	private static final long FRESH = 45_000;
	private static HttpClient client;

	private final Game game;
	private final Path file;
	private Saved saved = new Saved();
	private final Map<String, Board> boards = new HashMap<>();
	/** Who gets the page again once an answer comes in. */
	private final Set<UUID> watching = new LinkedHashSet<>();
	private boolean sending;
	private long nextTry;
	private int failed;

	Online(Game game, Path folder) {
		this.game = game;
		file = folder.resolve("matchpoint-online.json");
		try {
			if (Files.exists(file)) {
				Saved read = Settings.GSON.fromJson(Files.readString(file), Saved.class);
				if (read != null) saved = read;
			}
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
		if (saved.address == null) saved.address = "";
		if (saved.brought == null) saved.brought = "";
		if (saved.queue == null) saved.queue = new ArrayList<>();
		if (saved.told == null) saved.told = new LinkedHashSet<>();
		if (saved.hidden == null) saved.hidden = new LinkedHashSet<>();
		if (saved.host == null || saved.secret == null) {
			Saved fresh = new Saved();
			saved.host = fresh.host;
			saved.secret = fresh.secret;
		}
		if (saved.address.isEmpty() && !saved.none) saved.address = included;
	}

	/**
	 * The leaderboard that comes with the mod, so nobody has to type an address. There is none while the mod is being
	 * made and tested, because nobody really played those rounds.
	 */
	static String included = FabricLoader.getInstance().isDevelopmentEnvironment() ? "" : builtIn();

	static String builtIn() {
		try (InputStream in = Online.class.getResourceAsStream("/matchpoint-leaderboard.txt")) {
			String address = in == null ? null : clean(new String(in.readAllBytes(), StandardCharsets.UTF_8));
			return address == null ? "" : address;
		} catch (IOException e) {
			return "";
		}
	}

	private void save() {
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, Settings.GSON.toJson(saved));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** An address as it's used, or null when it isn't one. */
	static String clean(String address) {
		try {
			String typed = address.strip();
			if (!typed.contains("://")) typed = "https://" + typed;
			URI uri = URI.create(typed);
			boolean here = "127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost());
			if (uri.getHost() == null || uri.getUserInfo() != null || !uri.getHost().contains(".") && !here) return null;
			if (!"https".equals(uri.getScheme()) && !(here && "http".equals(uri.getScheme()))) return null;
			return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public String address() {
		return saved.address;
	}

	/** There is none now, but the one that comes with the mod can be turned back on. */
	public boolean canReturn() {
		return saved.address.isEmpty() && !included.isEmpty();
	}

	/** There is a leaderboard, and what's played here counts on it. */
	public boolean on() {
		return saved.share && !saved.address.isEmpty();
	}

	public boolean shares() {
		return saved.share;
	}

	public boolean hides(String id) {
		return saved.hidden.contains(id);
	}

	public int waiting() {
		return saved.queue.size();
	}

	/** Uses another leaderboard, or none when it's empty. Gives back what's wrong with the address, or null. */
	String use(String address) {
		String clean = address.isBlank() ? "" : clean(address);
		if (clean == null) return "That doesn't look like the address of a leaderboard. It's something like https://matchpoint-leaderboard.yourname.workers.dev";
		saved.address = clean;
		saved.none = clean.isEmpty();
		boards.clear();
		failed = 0;
		nextTry = 0;
		save();
		start();
		return null;
	}

	/**
	 * A friend's mod heard about the leaderboard in someone else's world. From now on their own rounds count too. Only
	 * for the free place it's meant to run in, and never in place of one they already have.
	 */
	public static void learn(Path folder, String address) {
		String clean = clean(address);
		if (clean == null || !clean.startsWith("https://") || !URI.create(clean).getHost().endsWith(".workers.dev") || !included.isEmpty()) return;
		Path file = folder.resolve("matchpoint-online.json");
		try {
			JsonObject there = Files.exists(file) ? Settings.GSON.fromJson(Files.readString(file), JsonObject.class) : new JsonObject();
			if (there == null || there.has("address") && !there.get("address").getAsString().isEmpty()) return;
			there.addProperty("address", clean);
			Files.createDirectories(folder);
			Files.writeString(file, Settings.GSON.toJson(there));
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Turning it on brings back the one that comes with the mod when there was none. */
	void share(boolean on) {
		saved.share = on;
		if (on && saved.address.isEmpty() && !included.isEmpty()) use(included);
		if (!on) saved.queue.clear();
		save();
		if (on) start();
	}

	/** Someone doesn't want to be on it, or does again. */
	void hide(ServerPlayer p, boolean hidden) {
		String id = p.getStringUUID();
		if (hidden == saved.hidden.contains(id)) return;
		if (hidden) saved.hidden.add(id);
		else saved.hidden.remove(id);
		if (!saved.address.isEmpty()) {
			JsonObject body = from();
			body.addProperty("player", id);
			body.addProperty("hidden", hidden);
			queue("/hide", body);
		}
		boards.clear();
		save();
		flush();
	}

	/** Once for everyone: that there is a leaderboard, and how to stay off it. */
	void greet(ServerPlayer p) {
		if (!on() || !saved.told.add(p.getStringUUID())) return;
		save();
		p.sendSystemMessage(Component.literal("Rounds you finish here count on the worldwide Matchpoint leaderboard, with your name and scores.  ").withStyle(ChatFormatting.GRAY)
			.append(link("[See it]", "/mp leaderboard", ChatFormatting.AQUA)).append("  ").append(link("[Leave me out]", "/mp leaderboard hide", ChatFormatting.GRAY)));
	}

	private static Component link(String text, String command, ChatFormatting color) {
		return Component.literal(text).withStyle(st -> st.withColor(color).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(command)));
	}

	// Sending

	private JsonObject from() {
		JsonObject body = new JsonObject();
		body.addProperty("host", saved.host);
		body.addProperty("secret", saved.secret);
		return body;
	}

	private void queue(String path, JsonObject body) {
		saved.queue.add(new Waiting(path, body.toString()));
		while (saved.queue.size() > MOST_WAITING) saved.queue.removeFirst();
	}

	/** What everyone did here before there was a leaderboard, once, and then whatever is still waiting. */
	void start() {
		if (!on()) return;
		if (!saved.brought.equals(saved.address)) {
			saved.queue.clear();
			List<Stats.Line> all = game.stats.board(Stats.Sort.LEVEL);
			for (int from = 0; from < all.size(); from += 100) {
				JsonArray players = new JsonArray();
				for (Stats.Line l : all.subList(from, Math.min(all.size(), from + 100))) {
					if (hides(l.id)) continue;
					JsonObject one = player(l.id, l.name, l.xp, l.rounds, l.wins, l.kills, l.deaths, l.assists, l.finals, l.beds, l.seconds, l.damage, l.streak, l.shot);
					one.addProperty("nights", l.nights);
					JsonObject goals = new JsonObject();
					l.goals.forEach((goal, g) -> {
						JsonObject o = new JsonObject();
						o.addProperty("rounds", g.rounds);
						o.addProperty("wins", g.wins);
						o.addProperty("kills", g.kills);
						goals.add(goal, o);
					});
					one.add("goals", goals);
					players.add(one);
				}
				JsonObject body = from();
				body.add("players", players);
				if (!players.isEmpty()) queue("/bring", body);
			}
			saved.brought = saved.address;
			save();
		}
		flush();
	}

	private static JsonObject player(String id, String name, int xp, int rounds, int wins, int kills, int deaths, int assists, int finals, int beds, long seconds, double damage, int streak, int shot) {
		JsonObject p = new JsonObject();
		p.addProperty("id", id);
		p.addProperty("name", name);
		p.addProperty("xp", xp);
		p.addProperty("rounds", rounds);
		p.addProperty("wins", wins);
		p.addProperty("kills", kills);
		p.addProperty("deaths", deaths);
		p.addProperty("assists", assists);
		p.addProperty("finals", finals);
		p.addProperty("beds", beds);
		p.addProperty("seconds", seconds);
		p.addProperty("damage", Math.round(damage));
		p.addProperty("streak", streak);
		p.addProperty("shot", shot);
		return p;
	}

	void round(String goal, List<Played> played) {
		if (!on()) return;
		JsonArray players = new JsonArray();
		for (Played p : played) {
			if (hides(p.id)) continue;
			Contestant c = p.c;
			players.add(player(p.id, p.name, p.xp, 1, p.won ? 1 : 0, c.kills, c.deaths, c.assists, c.finals, c.beds, p.seconds, c.dealt / 2, c.bestStreak, c.longest));
		}
		send(goal, players);
	}

	/** Something won outside a round: a match or a whole game night. */
	void extra(String id, String name, int xp, boolean night) {
		if (!on() || hides(id)) return;
		JsonObject p = player(id, name, xp, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		if (night) p.addProperty("nights", 1);
		JsonArray players = new JsonArray();
		players.add(p);
		send(null, players);
	}

	private void send(String goal, JsonArray players) {
		if (players.isEmpty()) return;
		JsonObject body = from();
		body.addProperty("id", UUID.randomUUID().toString());
		if (goal != null) body.addProperty("goal", goal);
		body.add("players", players);
		queue("/round", body);
		save();
		flush();
	}

	private static synchronized HttpClient client() {
		if (client == null) client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
		return client;
	}

	private HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create(saved.address + path)).timeout(Duration.ofSeconds(15)).header("User-Agent", "Matchpoint");
	}

	/** Every so often, for whatever couldn't be sent before. */
	void tick() {
		if (!saved.queue.isEmpty() && game.server.getTickCount() % 100 == 0) flush();
	}

	/** Doesn't wait any longer after something went wrong. */
	void tryAgain() {
		nextTry = 0;
		failed = 0;
		flush();
	}

	private void flush() {
		if (sending || !on() || saved.queue.isEmpty() || System.currentTimeMillis() < nextTry) return;
		sending = true;
		Waiting first = saved.queue.getFirst();
		client().sendAsync(request(first.path).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(first.body)).build(), HttpResponse.BodyHandlers.ofString())
			.whenComplete((answer, problem) -> game.server.execute(() -> sent(first, problem == null ? answer.statusCode() : 0)));
	}

	private void sent(Waiting what, int status) {
		sending = false;
		boolean fine = status >= 200 && status < 300;
		// Too many for today, or something is down: later. Anything it doesn't understand would never work, so that goes.
		if (!fine && (status < 400 || status == 429 || status >= 500 || status == 408)) {
			nextTry = System.currentTimeMillis() + Math.min(30, 1L << Math.min(5, failed++)) * 60_000;
			return;
		}
		if (!fine) Matchpoint.LOGGER.warn("The leaderboard didn't want {}: {}", what.path, status);
		failed = 0;
		saved.queue.remove(what);
		save();
		if (saved.queue.isEmpty()) {
			// The next look shows what was just sent.
			boards.values().forEach(b -> b.at = 0);
			for (UUID id : List.copyOf(watching)) {
				ServerPlayer p = game.server.getPlayerList().getPlayer(id);
				if (p != null) game.sendStats(p, null);
			}
		} else flush();
	}

	// Looking

	/** The best in the world. Answers with what's known now, and sends the page again when there's something newer. */
	Board board(ServerPlayer p, String by, String goal) {
		String key = by + "/" + goal;
		Board now = boards.computeIfAbsent(key, k -> {
			Board made = new Board();
			made.by = by;
			made.goal = goal;
			return made;
		});
		if (saved.address.isEmpty()) return now;
		watching.add(p.getUUID());
		if (now.asking || System.currentTimeMillis() - now.at < FRESH) return now;
		now.asking = true;
		client().sendAsync(request("/top?limit=100&by=" + by + (goal.isEmpty() ? "" : "&goal=" + goal)).GET().build(), HttpResponse.BodyHandlers.ofString())
			.whenComplete((answer, problem) -> game.server.execute(() -> {
				now.asking = false;
				now.at = System.currentTimeMillis();
				now.problem = problem != null ? "The leaderboard can't be reached right now. What you play is kept and sent later." : answer.statusCode() == 429 ? "The leaderboard is full for today. It's back tomorrow, and nothing gets lost."
					: answer.statusCode() != 200 ? "The leaderboard isn't answering the way it should. What you play is kept and sent later." : null;
				if (now.problem == null) {
					try {
						Board got = Settings.GSON.fromJson(answer.body(), Board.class);
						now.total = got.total;
						now.players = got.players == null ? List.of() : got.players.stream().filter(l -> l != null && l.id != null && l.name != null).toList();
					} catch (JsonParseException e) {
						now.problem = "The leaderboard sent something this version can't read.";
					}
				}
				for (UUID id : List.copyOf(watching)) {
					ServerPlayer back = game.server.getPlayerList().getPlayer(id);
					if (back == null) watching.remove(id);
					else game.sendStats(back, null);
				}
			}));
		return now;
	}

	void forget(ServerPlayer p) {
		watching.remove(p.getUUID());
	}
}
