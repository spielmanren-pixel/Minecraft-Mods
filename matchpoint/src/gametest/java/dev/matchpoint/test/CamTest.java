package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

/** The last seconds before someone went down, through the eyes of whoever got them. */
public class CamTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("killcam")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			Settings settings = new Settings();
			settings.bots = 3;
			settings.gatherMode = Settings.GatherMode.NOTHING;
			settings.starterGear = Settings.StarterGear.IRON;
			settings.map = ArenaMap.COLOSSEUM;
			settings.mapSize = Settings.MapSize.SMALL;
			settings.countdown = 1;
			settings.graceSeconds = 0;
			settings.lives = 1;
			settings.summarySeconds = 0;

			// Out for good: all of it, until it ends by itself.
			action(server, "start", settings);
			downed(context, server);
			check(rolling(context, server), "It starts by itself");
			context.waitTicks(20);
			context.takeScreenshot("killcam");
			check(others(context) == 0, "Nobody who's there now is in the picture: " + others(context));
			int took = 0;
			for (; took < 200 && context.computeOnClient(c -> c.getCameraEntity() != c.player); took += 5) context.waitTicks(5);
			check(took > 15 && took < 140, "It ends by itself after a few seconds: " + took);
			context.waitTicks(5);
			check(others(context) > 0, "Then everyone's there again: " + others(context));
			check(context.computeOnClient(c -> count(c, EntityTypes.MANNEQUIN)) == 0, "And nobody from the past");
			check(server.computeOnServer(s -> host(s).isSpectator()), "Whoever is out flies around from then on");
			action(server, "stop", null);
			reset(server);

			// Sneaking ends it.
			action(server, "start", settings);
			downed(context, server);
			check(rolling(context, server), "It starts the next time too");
			context.waitTicks(12);
			context.getInput().holdKeyFor(o -> o.keyShift, 4);
			context.waitTicks(4);
			check(context.computeOnClient(c -> c.getCameraEntity() == c.player) && others(context) > 0, "Sneaking skips it");
			action(server, "stop", null);
			reset(server);

			// With a few seconds to wait it's over before they're back in.
			settings.lives = 3;
			settings.respawnSeconds = 5;
			action(server, "start", settings);
			downed(context, server);
			check(rolling(context, server), "It fills the wait for the next life");
			until(server, s -> !host(s).isSpectator(), 200);
			context.waitTicks(5);
			check(context.computeOnClient(c -> c.getCameraEntity() == c.player) && context.computeOnClient(c -> count(c, EntityTypes.MANNEQUIN)) == 0, "Back in the game, nothing of it is left");
			action(server, "stop", null);
			reset(server);

			// Turned off, there's none.
			settings.followKiller = false;
			settings.lives = 1;
			action(server, "start", settings);
			downed(context, server);
			context.waitTicks(40);
			check(context.computeOnClient(c -> c.getCameraEntity() == c.player), "It can be turned off");
			action(server, "stop", null);
			reset(server);
		}
	}

	private static void reset(TestServerContext server) {
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 2400);
	}

	/** One of the bots gets the player who sits here. */
	private static void downed(ClientGameTestContext context, TestServerContext server) {
		waitFor(server, Phase.FIGHT, 2400);
		for (int i = 0; i < 8; i++) {
			context.waitTicks(10);
			server.runOnServer(s -> host(s).setHealth(host(s).getMaxHealth()));
		}
		server.runOnServer(s -> {
			ServerPlayer me = host(s), by = s.getPlayerList().getPlayers().stream().filter(Peek::isBot).filter(p -> !p.isSpectator()).findFirst().orElseThrow();
			me.setInvulnerableTime(0);
			me.damageCooldownTime = 0;
			me.hurtServer(me.level(), me.damageSources().playerAttack(by), 10_000);
			check(me.isDeadOrDying(), "A bot got the player");
		});
		// All of it is there already, so nothing says that it has to be loaded.
		String[] loads = {null};
		context.waitTicks(1);
		for (int i = 0; i < 25; i++) {
			context.runOnClient(c -> {
				if (c.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen) loads[0] = "the game's own screen";
				if (dev.matchpoint.client.Curtain.down()) loads[0] = "the dark one";
			});
			context.waitTicks(1);
		}
		check(loads[0] == null, "Dying never shows a loading screen: " + loads[0]);
	}

	private static boolean rolling(ClientGameTestContext context, TestServerContext server) {
		for (int i = 0; i < 40; i++) {
			if (context.computeOnClient(c -> c.getCameraEntity() != null && c.getCameraEntity().getType() == EntityTypes.ITEM_DISPLAY)) return true;
			context.waitTicks(1);
		}
		return false;
	}

	private static int others(ClientGameTestContext context) {
		return context.computeOnClient(c -> count(c, EntityTypes.PLAYER) - 1);
	}

	private static int count(Minecraft c, EntityType<?> type) {
		int count = 0;
		for (var e : c.level.entitiesForRendering()) if (e.getType() == type) count++;
		return count;
	}
}
