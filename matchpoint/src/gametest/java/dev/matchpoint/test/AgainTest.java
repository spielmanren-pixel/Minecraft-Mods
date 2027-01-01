package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Saving;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.server.level.ServerPlayer;

/** Playing once more, with every button there is for it, and everything as it is for someone who just installed the mod. */
public class AgainTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("again")) return;
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) Matchpoint.LOGGER.info("CHAT {}", message.getString());
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			Settings settings = new Settings();
			settings.bots = 3;
			settings.gatherMode = Settings.GatherMode.NOTHING;
			settings.starterGear = Settings.StarterGear.IRON;
			settings.map = ArenaMap.COLOSSEUM;
			settings.mapSize = Settings.MapSize.SMALL;
			context.runOnClient(c -> {
				Saving.use(settings);
				c.gui.setScreen(new MatchpointScreen(null));
			});
			context.waitTicks(5);
			click(context, "Go!");
			win(context, server);

			click(context, "Play again");
			plays(server, "The button on the summary");
			win(context, server);

			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
			context.waitTicks(5);
			click(context, context.computeOnClient(c -> find(c.gui.screen(), "Play again") != null) ? "Play again" : "Go!");
			plays(server, "The button of the panel");
			win(context, server);

			context.runOnClient(c -> {
				c.gui.setScreen(null);
				c.player.connection.sendCommand("again");
			});
			plays(server, "The button in chat");
			win(context, server);

			// The world is back already, and the summary is still open.
			server.runOnServer(s -> Matchpoint.game().onAction(host(s), "reset", ""));
			waitFor(server, Phase.IDLE, 2400);
			context.runOnClient(c -> c.player.connection.sendCommand("mp summary"));
			context.waitTicks(20);
			click(context, "Play again");
			plays(server, "The button on the summary, after the world was put back");
			win(context, server);

			// A friend who isn't at their computer doesn't hold anyone up.
			server.runOnServer(s -> join(s, "Friend1"));
			context.waitTicks(20);
			click(context, "Play again");
			plays(server, "The button on the summary, with a friend who doesn't click anything");
		}
	}

	private static void plays(TestServerContext server, String what) {
		try {
			until(server, s -> Matchpoint.game().phase() == Phase.FIGHT, 1200);
		} catch (AssertionError e) {
			throw new AssertionError(what + " doesn't start anything: " + server.computeOnServer(s -> Peek.earlyState()), e);
		}
		check(true, what + " starts the game once more");
	}

	/** Takes out every bot, and waits for the summary that comes by itself. */
	private static void win(ClientGameTestContext context, TestServerContext server) {
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(10);
		check(server.computeOnServer(s -> s.getPlayerList().getPlayers().stream().filter(Peek::isBot).count()) == 3, "Three bots play along");
		for (int i = 0; i < 20 && server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.FIGHT; i++) {
			server.runOnServer(s -> {
				host(s).setHealth(host(s).getMaxHealth());
				for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) if (Peek.isBot(p) && !p.isSpectator()) p.hurtServer(p.level(), p.damageSources().playerAttack(host(s)), 10_000);
			});
			context.waitTicks(5);
		}
		waitFor(server, Phase.ENDED, 200);
		context.waitFor(c -> c.gui.screen() != null && c.gui.screen().getClass().getSimpleName().equals("SummaryScreen"), 2400);
		// It doesn't listen to clicks in the first moment, and that goes by a real clock. Ticks can be a lot faster here.
		for (long since = System.nanoTime(); System.nanoTime() - since < 1_500_000_000L; ) context.waitTicks(5);
	}
}
