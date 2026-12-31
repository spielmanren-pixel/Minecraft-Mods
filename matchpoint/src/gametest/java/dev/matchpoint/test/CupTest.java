package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

/** A tournament from the first fight to the last one, with everyone else watching. */
public class CupTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("cup")) return;
		trees();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 4; i++) join(s, "Friend" + i);
				Peek.summaries(s, true);
			});
			context.waitTicks(20);
			five(context, server);
			pairs(context, server);
			refused(context, server);
		}
	}

	private static void trees() {
		Random random = new Random(7);
		for (int players = 1; players <= 33; players++) for (int each = 1; each <= 5; each++) for (int needed = 1; needed <= 3; needed++) for (boolean third : new boolean[] {false, true}) {
			String wrong = Peek.tournament(players, each, needed, third, random);
			if (wrong != null) throw new AssertionError("A tournament with " + players + " players, " + each + " on each side: " + wrong);
		}
		check(true, "Tournaments from 1 to 33 players all end with one winner");
	}

	private static Settings settings() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.map = ArenaMap.COLOSSEUM;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.tidySeconds = 0;
		settings.matchMode = Settings.MatchMode.KNOCKOUT;
		settings.breakSeconds = 20;
		settings.summarySeconds = 0;
		return settings;
	}

	private static List<String> fighters(TestServerContext server) {
		return server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().filter(p -> !p.isSpectator()).map(ServerPlayer::getPlainTextName).toList());
	}

	/** Whoever fights now, the first one wins. Gives back who that was. */
	private static String fight(ClientGameTestContext context, TestServerContext server) {
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(15);
		List<String> two = fighters(server);
		check(two.size() == 2, "Two fight and the others watch: " + two + ", " + server.computeOnServer(s -> Peek.tie()));
		slay(server, two.get(1), two.get(0));
		waitFor(server, Phase.ENDED, 60);
		respawn(server);
		if (!two.get(1).startsWith("Friend")) context.runOnClient(c -> {
			if (c.player != null && c.player.isDeadOrDying()) c.player.respawn();
		});
		return two.get(0);
	}

	private static void five(ClientGameTestContext context, TestServerContext server) {
		action(server, "start", settings());
		int fights = 0;
		String last = "";
		while (server.computeOnServer(s -> !Peek.tie().isEmpty()) || fights == 0) {
			last = fight(context, server);
			fights++;
			context.waitTicks(20);
			if (fights == 1) {
				context.waitTicks(60);
				check(server.computeOnServer(s -> Peek.upNext().size()) == 2, "The next two are known right away");
				click(context, "Details");
				context.waitTicks(5);
				check(shows(context, "Tournament tree"), "The summary shows the tree");
				context.getInput().setCursorPos(5, 200);
				context.waitTicks(20);
				context.takeScreenshot("tournament-first");
				server.runOnServer(s -> {
					ServerPlayer p = friend(s, "Friend4");
					s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "mp bracket");
					Map<Integer, String> page = Peek.pictures(p);
					check(page.getOrDefault(4, "").startsWith("Tournament") && page.values().stream().anyMatch(x -> x.contains("Goes straight")) && page.values().stream().anyMatch(x -> x.startsWith("Final") || x.contains("Final")), "/mp bracket shows everyone, also who went straight on");
					p.closeContainer();
				});
			}
			if (fights > 6) throw new AssertionError("The tournament doesn't end");
			if (server.computeOnServer(s -> Peek.tie().isEmpty())) break;
			// Both say they're ready, so nobody waits.
			server.runOnServer(s -> {
				for (String name : Peek.upNext()) {
					ServerPlayer p = s.getPlayerList().getPlayerByName(name);
					s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "ready");
				}
			});
		}
		// 5 players: one fight to get to four, two semifinals, one for third place and the final.
		check(fights == 5, "Five players make five fights");
		String winner = last;
		context.waitTicks(70);
		check(shows(context, "Tournament tree"), "After the final it opens with the tree");
		click(context, "Details");
		context.waitTicks(5);
		check(shows(context, "Tournament tree") && shows(context, "Every round"), "And all of it is summed up a click further");
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(30);
		context.takeScreenshot("tournament-final");
		server.runOnServer(s -> {
			ServerPlayer p = friend(s, "Friend3");
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "mp bracket");
			check(Peek.pictures(p).getOrDefault(4, "").startsWith(winner), winner + " won the final, and the tournament");
			p.closeContainer();
		});
		reset(server);
	}

	private static void pairs(ClientGameTestContext context, TestServerContext server) {
		Settings settings = settings();
		settings.duelSize = 2;
		settings.bracketThird = false;
		server.runOnServer(s -> Peek.summaries(s, false));
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(15);
		List<String> now = fighters(server);
		check(now.size() >= 3, "With two on each side, partners fight together: " + now);
		// Everyone on one side leaves, so the other one goes on.
		action(server, "stop", null);
		waitFor(server, Phase.ENDED, 100);
		check(server.computeOnServer(s -> Peek.tie().isEmpty()), "Stop ends the whole tournament");
		reset(server);
	}

	private static void refused(ClientGameTestContext context, TestServerContext server) {
		Settings settings = settings();
		settings.goal = Settings.Goal.DISGUISE;
		action(server, "start", settings);
		context.waitTicks(5);
		check(server.computeOnServer(s -> dev.matchpoint.Matchpoint.game().phase()) == Phase.IDLE, "A goal that needs more than two sides says so, and nothing starts");
	}
}
