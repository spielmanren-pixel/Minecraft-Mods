package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.sun.net.httpserver.HttpServer;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Stats;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

/** Lifetime stats, the page that shows them, and the worldwide leaderboard, against a stand-in for the real one. */
public class StatsTest implements FabricClientGameTest {
	private record Sent(String path, String body) {
		JsonObject json() {
			return Settings.GSON.fromJson(body, JsonObject.class);
		}
	}

	private static final List<Sent> SENT = new CopyOnWriteArrayList<>();
	private static volatile int answer = 200;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("stats")) return;
		HttpServer board = null;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 2; i++) join(s, "Friend" + i);
			});
			context.waitTicks(20);
			play(context, server);
			chest(context, server);
			panel(context, server);
			board = board();
			worldwide(context, server, "http://127.0.0.1:" + board.getAddress().getPort());
		} catch (IOException e) {
			throw new AssertionError("The stand-in for the leaderboard didn't start", e);
		} finally {
			if (board != null) board.stop(0);
		}
	}

	private static void type(TestServerContext server, String who, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = who == null ? host(s) : friend(s, who);
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	/** Friend1 takes out Friend2, and then the host takes out Friend1. */
	private static void round(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.tidySeconds = 0;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(20);
		slay(server, "Friend2", "Friend1");
		context.waitTicks(5);
		slay(server, "Friend1", "Player0");
		waitFor(server, Phase.ENDED, 60);
		context.waitTicks(3);
	}

	private static void play(ClientGameTestContext context, TestServerContext server) {
		round(context, server);
		server.runOnServer(s -> {
			Stats.Line me = Peek.stats("Player0"), one = Peek.stats("Friend1"), two = Peek.stats("Friend2");
			check(me.rounds == 1 && me.wins == 1 && me.kills == 1 && me.deaths == 0 && me.perfect == 1 && me.form.equals("W"), "A win counts for the winner");
			check(one.wins == 0 && one.kills == 1 && one.deaths == 1 && one.firsts == 1 && one.took.get(two.id) == 1, "A kill counts for whoever got it, and who it was");
			check(two.rounds == 1 && two.deaths == 1 && Stats.sorted(List.of(one, me, two), Stats.Sort.WINS).getFirst() == me, "Whoever won is first");
			check(me.goals.get("LAST_STANDING").wins == 1 && me.maps.get("COLOSSEUM").rounds == 1, "What was played, and where, counts too");
			check(Peek.statsOnDisk("Player0").wins == 1, "It's saved right after the round");
		});
		reset(server);
		round(context, server);
		server.runOnServer(s -> {
			check(Peek.stats("Player0").wins == 2 && Peek.stats("Player0").bestRow == 2 && Peek.statsOnDisk("Friend1").kills == 2, "The next round is added to it");
			check(Peek.statsBackup("Player0").wins == 1, "The copy is one round behind, in case the file breaks");
		});
		reset(server);
		// Trying something out never counts, for nobody.
		LobbyTest.power(server, "testing", "");
		server.runOnServer(s -> check(Peek.testing(), "Test mode is on"));
		round(context, server);
		server.runOnServer(s -> check(Peek.stats("Player0").wins == 2 && Peek.stats("Player0").rounds == 2 && Peek.stats("Friend1").kills == 2 && Peek.stats("Friend2").deaths == 2, "A round in test mode isn't in any stats: " + Peek.stats("Player0").rounds + " rounds, " + Peek.stats("Friend1").kills + " kills"));
		reset(server);
		LobbyTest.power(server, "testing", "");
		server.runOnServer(s -> check(!Peek.testing(), "Test mode is off again"));
		context.waitTicks(25);
		server.runOnServer(s -> {
			check("Player0  2 wins in a row".equals(Peek.tab(host(s))) && Peek.tab(friend(s, "Friend1")) == null, "Tab has how many games in a row someone won: " + Peek.tab(host(s)));
			check(s.getStatus().description().getString().contains("Nobody is playing right now"), "The list of servers says what's going on: " + s.getStatus().description().getString());
		});
	}

	private static void chest(ClientGameTestContext context, TestServerContext server) {
		type(server, "Friend1", "mp stats");
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend1");
			Map<Integer, String> page = Peek.pictures(p);
			check(page.get(4).startsWith("Friend1") && page.get(21).startsWith("2 kills") && !page.containsKey(32), "Without the mod, a page shows your stats");
			Peek.press(p, 40);
			check(Peek.pictures(p).get(11).contains("Assists"), "And more of them after a click");
			Peek.press(p, 1);
			page = Peek.pictures(p);
			check(page.get(9).startsWith("1.  Player0") && page.containsKey(11), "The leaderboard has everyone, best first");
			for (int i = 0; i < Stats.Sort.values().length; i++) Peek.press(p, 4);
			for (int i = 0; i < Settings.Goal.values().length; i++) Peek.press(p, 5);
			check(Peek.pictures(p).get(9).startsWith("1.  Player0"), "It can be sorted every way there is, and for every kind of game");
			Peek.press(p, 9);
			check(Peek.pictures(p).get(4).startsWith("Player0"), "A click on someone shows theirs");
			check(Peek.pictures(p).get(6).startsWith("You against Player0") && Peek.pictures(p).get(6).contains("Wins: 0 to 2"), "And how you compare: " + Peek.pictures(p).get(6));
			Peek.press(p, 2);
			check(Peek.pictures(p).get(22).startsWith("Not set up yet"), "Without a worldwide leaderboard it says so");
			p.closeContainer();
		});
	}

	private static void tab(ClientGameTestContext context, String label, String name) {
		click(context, label);
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(10);
		context.takeScreenshot("stats-" + name);
	}

	private static void panel(ClientGameTestContext context, TestServerContext server) {
		type(server, null, "mp stats");
		context.waitTicks(10);
		context.takeScreenshot("stats-mine");
		check(shows(context, "2 wins") && shows(context, "2 kills") && !shows(context, "Friend1: 2 to 0"), "/mp stats opens the page in the panel, with the few numbers that matter most");
		click(context, "More");
		context.waitTicks(10);
		check(shows(context, "Friend1: 2 to 0"), "And everything else is one click away");
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(-20);
		context.waitTicks(3);
		context.takeScreenshot("stats-mine-2");
		tab(context, "Leaderboard", "here");
		check(shows(context, "Number 1: Player0"), "The leaderboard shows who's first");
		click(context, "Best by: Wins...");
		context.waitTicks(3);
		click(context, "Kills");
		context.waitTicks(10);
		check(shows(context, "Best by: Kills..."), "It can be sorted by something else");
		click(context, "Number 2: Friend1");
		context.waitTicks(10);
		check(shows(context, "You against Friend1"), "Someone else's page compares them with you");
		context.takeScreenshot("stats-against");
		tab(context, "Worldwide", "nowhere");
		tab(context, "Home", "home");
		tab(context, "Stats", "again");
		check(shows(context, "Worldwide"), "The page is in the strip on the left");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		type(server, null, "mp me");
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.matchpoint.client.MatchpointScreen), "Your own page is in the panel too, and not the one for people without the mod");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
	}

	/** Whether nobody is on the leaderboard yet. */
	private static volatile boolean empty = true;

	private static HttpServer board() throws IOException {
		HttpServer board = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		board.createContext("/", exchange -> {
			String path = exchange.getRequestURI().toString(), body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			SENT.add(new Sent(path, body));
			String says = path.startsWith("/top") && empty ? "{\"by\":\"wins\",\"goal\":null,\"total\":0,\"players\":[]}" : path.startsWith("/top") ? "{\"by\":\"xp\",\"goal\":null,\"total\":7,\"players\":[{\"id\":\"00000000-0000-4000-8000-000000000001\",\"name\":\"Someone\",\"seen\":5,\"xp\":5000,\"rounds\":80,\"wins\":40,\"kills\":200,\"deaths\":90,\"streak\":9,\"shot\":44,\"seconds\":9000,\"damage\":1500},"
				+ "{\"id\":\"00000000-0000-4000-8000-000000000002\",\"name\":\"Another\",\"xp\":300,\"rounds\":9,\"wins\":2}]}" : "{\"ok\":true}";
			byte[] bytes = says.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(answer, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		board.start();
		return board;
	}

	private static Sent last(String path) {
		return SENT.stream().filter(s -> s.path.equals(path)).reduce((a, b) -> b).orElse(null);
	}

	private static void worldwide(ClientGameTestContext context, TestServerContext server, String address) {
		check(server.computeOnServer(s -> Peek.leaderboard().isEmpty() && Peek.leaderboardNext().isEmpty()), "Nothing from these tests goes to the real leaderboard");
		check(Peek.shipped().startsWith("https://matchpoint-leaderboard") && Peek.shipped().endsWith(".workers.dev"), "The mod comes with the leaderboard's address");
		type(server, "Friend1", "mp leaderboard " + address);
		check(server.computeOnServer(s -> Peek.leaderboard().isEmpty()), "Friends can't set the address");
		type(server, null, "mp leaderboard not an address");
		check(server.computeOnServer(s -> Peek.leaderboard().isEmpty()), "Something that isn't an address is refused");
		type(server, null, "mp leaderboard " + address);
		until(server, s -> last("/bring") != null && Peek.waiting() == 0, 200);
		JsonObject before = last("/bring").json();
		check(before.getAsJsonArray("players").size() == 3 && before.get("host").getAsString().length() == 36 && before.get("secret").getAsString().length() >= 16, "Everything played before is brought along");
		type(server, null, "mp leaderboard");
		until(server, s -> SENT.stream().anyMatch(x -> x.path.startsWith("/top")), 200);
		for (int i = 0; i < 60 && !shows(context, "Nobody is on it yet. Games with bots don't count here."); i++) context.waitTicks(5);
		check(shows(context, "Nobody is on it yet. Games with bots don't count here."), "When nobody is on it, the page says so, and doesn't go on loading");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		empty = false;
		SENT.removeIf(x -> x.path.startsWith("/top"));
		round(context, server);
		until(server, s -> last("/round") != null && Peek.waiting() == 0, 200);
		JsonObject sent = last("/round").json(), first = sent.getAsJsonArray("players").get(0).getAsJsonObject();
		check(sent.get("goal").getAsString().equals("LAST_STANDING") && sent.get("id").getAsString().length() == 36 && first.has("name") && first.get("rounds").getAsInt() == 1, "A round goes there by itself");
		reset(server);

		type(server, null, "mp leaderboard");
		until(server, s -> SENT.stream().anyMatch(x -> x.path.startsWith("/top")), 200);
		context.waitTicks(20);
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(3);
		context.takeScreenshot("stats-world");
		check(shows(context, "Number 1: Someone"), "The best in the world are on the page");
		click(context, "Show me on it: ON");
		until(server, s -> last("/hide") != null && Peek.waiting() == 0, 200);
		check(last("/hide").json().get("hidden").getAsBoolean(), "Anyone can take themselves off it");
		context.waitTicks(10);
		check(shows(context, "Show me on it: OFF"), "And the page shows it");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		server.runOnServer(s -> Peek.stats(friend(s, "Friend2"), "world"));
		until(server, s -> Peek.pictures(friend(s, "Friend2")).getOrDefault(9, "").startsWith("1.  Someone"), 100);
		check(true, "Without the mod the worldwide leaderboard is there too");
		server.runOnServer(s -> friend(s, "Friend2").closeContainer());

		answer = 503;
		int already = SENT.size();
		round(context, server);
		until(server, s -> SENT.size() > already, 200);
		context.waitTicks(10);
		check(server.computeOnServer(s -> Peek.waiting()) == 1, "When the leaderboard can't be reached, the round waits");
		check(!last("/round").body.contains("Player0"), "Whoever took themselves off isn't sent any more");
		answer = 200;
		server.runOnServer(s -> Peek.tryAgain());
		until(server, s -> Peek.waiting() == 0, 300);
		check(true, "And it's sent once it can be");
		reset(server);
		type(server, null, "mp leaderboard off");
		int count = SENT.size();
		round(context, server);
		context.waitTicks(20);
		check(SENT.size() == count && Peek.stats("Player0").rounds == 5, "Turned off, nothing is sent, and lifetime stats still count");
		reset(server);

		// As if the mod came with the stand-in, the way it comes with the real one.
		Peek.included(address);
		type(server, null, "mp leaderboard none");
		check(server.computeOnServer(s -> Peek.leaderboard().isEmpty() && Peek.leaderboardNext().isEmpty()), "Without a leaderboard it stays that way in the next world");
		server.runOnServer(s -> Peek.stats(friend(s, "Friend2"), "world"));
		until(server, s -> Peek.pictures(friend(s, "Friend2")).getOrDefault(22, "").startsWith("Off"), 100);
		check(true, "And the page says so");
		server.runOnServer(s -> friend(s, "Friend2").closeContainer());
		type(server, null, "mp leaderboard on");
		check(server.computeOnServer(s -> Peek.leaderboard().equals(address) && Peek.leaderboardNext().equals(address)), "Turning it on brings back the one that comes with the mod");
		long brought = SENT.stream().filter(x -> x.path.equals("/bring")).count();
		check(server.computeOnServer(s -> Peek.newcomer()).equals(address), "Someone new has it without typing anything");
		until(server, s -> SENT.stream().filter(x -> x.path.equals("/bring")).count() > brought, 200);
		check(true, "And what they played before is brought along by itself");
		type(server, null, "mp leaderboard none");
		Peek.included("");
	}
}
