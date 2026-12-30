package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.Speed;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

/**
 * How much of the game's time this mod takes, in the busiest games there are, and how long everything takes to load.
 * The numbers go in the log. The test only fails when something is far too slow, because these computers aren't fast.
 */
public class SpeedTest implements FabricClientGameTest {
	private static final int FRIENDS = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("speed")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.waitTicks(100);
			say("What the game knows: " + context.computeOnClient(c -> Speed.known()));
			pages(context);
			double alone = measure(context, server, "The world before any round", 200);
			server.runOnServer(s -> {
				for (int i = 1; i <= FRIENDS; i++) join(s, "Friend" + i);
			});
			context.waitTicks(100);
			measure(context, server, "With ten players, and no round", 200);
			check(alone >= 0, "The world can be measured");

			Settings settings = settings(Settings.Goal.MOST_KILLS, ArenaMap.JUNGLE);
			fight(context, server, "A fight in the jungle", settings, false);
			settings = settings(Settings.Goal.MOST_KILLS, ArenaMap.COLOSSEUM);
			settings.heroes = Settings.Heroes.RANDOM;
			for (dev.matchpoint.Twist twist : dev.matchpoint.Twist.values()) if (settings.twists.size() < 6) settings.twists.add(twist);
			fight(context, server, "A fight with heroes and six twists", settings, false);
			settings = settings(Settings.Goal.MOST_KILLS, ArenaMap.HAUNTED_MANOR);
			settings.bots = 8;
			// On top of the ten who are here already.
			settings.botsMakeRoom = false;
			fight(context, server, "A fight with eight bots in a big house", settings, false);
			fight(context, server, "Bed Wars with ten islands", beds(), false);
			fight(context, server, "Paint war", settings(Settings.Goal.PAINT, ArenaMap.RANDOM), false);
			fight(context, server, "Rising lava", settings(Settings.Goal.RISING, ArenaMap.RANDOM), false);
			fight(context, server, "Prop hunt", settings(Settings.Goal.DISGUISE, ArenaMap.TOWN), false);
			fight(context, server, "Monster siege", settings(Settings.Goal.SIEGE, ArenaMap.CASTLE), false);
			fight(context, server, "Three zones in the largest map", settings(Settings.Goal.ZONES, ArenaMap.CHERRY_GROVE), true);
			replay(context, server);
			say("Asked for it: " + server.computeOnServer(s -> Peek.paceWords().getString()).replace('\n', ' '));
		}
	}

	private static void say(String text) {
		Matchpoint.LOGGER.info("SPEED: {}", text);
	}

	private static Settings settings(Settings.Goal goal, ArenaMap map) {
		Settings settings = new Settings();
		settings.goal = goal;
		settings.map = map;
		settings.mapSize = Settings.MapSize.LARGE;
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.tidySeconds = 0;
		settings.hostileMobs = true;
		return settings;
	}

	private static Settings beds() {
		Settings settings = settings(Settings.Goal.BEDWARS, ArenaMap.RANDOM);
		settings.bedLineup = Settings.BedLineup.S10;
		return settings;
	}

	/** Runs for a while and says how long everything took. Gives back this mod's milliseconds for each step. */
	private static double measure(ClientGameTestContext context, TestServerContext server, String what, int ticks) {
		server.runOnServer(s -> Peek.clearPace());
		double[] pictures = new double[2];
		for (int i = 0; i < ticks; i += 5) {
			context.waitTicks(5);
			double took = context.computeOnClient(c -> Speed.picture());
			pictures[0] += took;
			pictures[1] = Math.max(pictures[1], took);
		}
		double[] pace = server.computeOnServer(s -> Peek.pace());
		int fps = context.computeOnClient(c -> c.getFps());
		say(String.format(Locale.ROOT, "%s: each step %.2f ms (at most %.1f), Matchpoint %.3f ms of it (at most %.1f), a picture takes %.1f ms (at most %.1f), %d a second", what, pace[0], pace[1], pace[2], pace[3], pictures[0] / (ticks / 5), pictures[1], fps));
		say("   " + server.computeOnServer(s -> Peek.paceParts()));
		return pace[2];
	}

	private static void fight(ClientGameTestContext context, TestServerContext server, String what, Settings settings, boolean keep) {
		server.runOnServer(s -> Peek.clearPace());
		long from = System.nanoTime();
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 2400);
		double[] building = server.computeOnServer(s -> Peek.pace());
		say(String.format(Locale.ROOT, "%s: ready after %d ms, the longest step was %.1f ms", what, (System.nanoTime() - from) / 1_000_000, building[1]));
		waitFor(server, Phase.FIGHT, 1200);
		// Everyone runs around, so there's something to do.
		context.waitTicks(20);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) p.setHealth(p.getMaxHealth());
		});
		double own = measure(context, server, what, 200);
		check(own < 12, what + ": the mod leaves enough time for the game (" + String.format(Locale.ROOT, "%.2f", own) + " ms of 50)");
		if (keep) {
			action(server, "stop", null);
			waitFor(server, Phase.ENDED, 200);
			context.waitTicks(20);
		} else {
			server.runOnServer(s -> Peek.clearPace());
			long back = System.nanoTime();
			reset(server);
			double[] restoring = server.computeOnServer(s -> Peek.pace());
			say(String.format(Locale.ROOT, "%s: put back after %d ms, the longest step was %.1f ms", what, (System.nanoTime() - back) / 1_000_000, restoring[1]));
		}
	}

	private static void pages(ClientGameTestContext context) {
		Map<String, Double> all = context.computeOnClient(c -> Speed.pages());
		StringBuilder text = new StringBuilder();
		all.forEach((name, ms) -> text.append(text.isEmpty() ? "" : ", ").append(name).append(String.format(Locale.ROOT, " %.1f", ms)));
		say("Opening every page, in ms: " + text);
		for (var e : all.entrySet()) if (e.getValue() > 150) throw new AssertionError(e.getKey() + " takes " + e.getValue() + " ms to open");
		check(true, "Every page opens quickly");
		context.runOnClient(c -> Speed.nothing());
		context.waitTicks(20);
		double empty = 0;
		for (int i = 0; i < 20; i++) {
			context.waitTicks(2);
			empty += context.computeOnClient(c -> Speed.picture());
		}
		context.runOnClient(c -> c.gui.setScreen(null));
		context.waitTicks(5);
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitTicks(20);
		double panel = 0;
		for (int i = 0; i < 20; i++) {
			context.waitTicks(2);
			panel += context.computeOnClient(c -> Speed.picture());
		}
		say(String.format(Locale.ROOT, "A picture with the panel open takes %.1f ms, and with an empty page %.1f", panel / 20, empty / 20));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(5);
	}

	private static void replay(ClientGameTestContext context, TestServerContext server) {
		long from = System.nanoTime();
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "replay", "watch"));
		server.waitFor(s -> Peek.replaying(), 600);
		say(String.format(Locale.ROOT, "A replay is ready after %d ms", (System.nanoTime() - from) / 1_000_000));
		measure(context, server, "A replay", 200);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "replay", "stop"));
		context.waitTicks(20);
		reset(server);
	}
}
