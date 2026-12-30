package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Guard;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Seen;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A mistake in the mod ends a game and gives everything back. It never closes the world. */
public class GuardTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("guard")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				host(s).getInventory().setItem(5, new ItemStack(Items.DIAMOND, 7));
				host(s).setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				friend(s, "Friend1").getInventory().setItem(0, new ItemStack(Items.EMERALD, 3));
			});
			context.waitTicks(20);
			lives(context, server);
			anyway(context, server);
			try {
				Guard.strict = false;
				mistake(context, server, ArenaMap.TOWN, Phase.FIGHT, false);
				mistake(context, server, ArenaMap.TOWN, Phase.FIGHT, true);
				mistake(context, server, ArenaMap.JUNGLE, Phase.BUILDING, true);
				page(context);
			} finally {
				Guard.strict = true;
			}
			// And the next game is like any other.
			start(server, game(ArenaMap.TOWN), Phase.FIGHT);
			context.waitTicks(20);
			reset(server);
		}
	}

	private static Settings game(ArenaMap map) {
		Settings s = new Settings();
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.map = map;
		s.mapSize = Settings.MapSize.SMALL;
		s.countdown = 1;
		s.graceSeconds = 0;
		s.tidySeconds = 0;
		return s;
	}

	private static void start(TestServerContext server, Settings settings, Phase until) {
		action(server, "start", settings);
		waitFor(server, until, 1200);
	}

	private static void mistake(ClientGameTestContext context, TestServerContext server, ArenaMap map, Phase when, boolean always) {
		String what = (always ? "Mistakes in every step" : "A mistake") + " while it's " + when;
		BlockPos here = server.computeOnServer(s -> host(s).blockPosition());
		Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), here, 40));
		start(server, game(map), when);
		context.waitTicks(when == Phase.FIGHT ? 20 : 3);
		server.runOnServer(s -> Peek.mistake(always));
		waitFor(server, Phase.IDLE, 1200);
		context.waitTicks(10);
		check(true, what + " only ends the game");
		Map<String, String> after = server.computeOnServer(s -> snapshot(s.overworld(), here, 40));
		int[] wrong = {0};
		before.forEach((where, was) -> {
			if (where.contains(",") && !was.equals(after.get(where))) wrong[0]++;
		});
		check(wrong[0] == 0, what + ": the world is back, " + wrong[0] + " blocks differ");
		server.runOnServer(s -> {
			check(host(s).getInventory().getItem(5).getCount() == 7 && host(s).getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), what + ": the host has everything again");
			check(friend(s, "Friend1").getInventory().getItem(0).getCount() == 3, what + ": and so does a friend");
			check(host(s).blockPosition().equals(here), what + ": and everyone is where they were");
		});
	}

	/** The page closes, the game goes on, and it opens again. */
	private static void page(ClientGameTestContext context) {
		context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
		context.waitTicks(20);
		context.runOnClient(c -> Seen.mistake());
		context.waitTicks(10);
		context.runOnClient(c -> {
			check(c.gui.screen() == null, "A page with a mistake on it closes: " + c.gui.screen());
			c.gui.setScreen(new MatchpointScreen(null));
		});
		context.waitTicks(20);
		context.runOnClient(c -> {
			check(c.gui.screen() instanceof MatchpointScreen, "And opens again: " + c.gui.screen());
			c.gui.setScreen(null);
		});
		context.waitTicks(5);
	}

	/** Someone who presses Go! again and then changes their mind gets no new game. */
	private static void anyway(ClientGameTestContext context, TestServerContext server) {
		start(server, game(ArenaMap.JUNGLE), Phase.FIGHT);
		context.waitTicks(10);
		action(server, "stop", null);
		waitFor(server, Phase.ENDED, 100);
		server.runOnServer(s -> {
			Matchpoint.game().onAction(host(s), "start", game(ArenaMap.TOWN).toJson());
			check(Matchpoint.game().phase() == Phase.RESTORING, "The world is put back before the next game");
			Matchpoint.game().onAction(host(s), "stop", "");
		});
		waitFor(server, Phase.IDLE, 1200);
		context.waitTicks(10);
		check(server.computeOnServer(s -> Matchpoint.game().phase()) == Phase.IDLE, "No new game after Stop");
	}

	/** Three anvils for every life. */
	private static void lives(ClientGameTestContext context, TestServerContext server) {
		Settings s = game(ArenaMap.MY_WORLD);
		s.goal = Settings.Goal.ANVILS;
		s.lives = 3;
		s.respawnSeconds = 1;
		start(server, s, Phase.FIGHT);
		for (int life = 3; life > 1; life--) {
			int now = life;
			server.runOnServer(m -> {
				check(Peek.marks("Friend1").length() == 3, "Three hearts with " + now + " lives: " + Peek.marks("Friend1"));
				Peek.squash("Friend1");
				Peek.squash("Friend1");
				check(Peek.marks("Friend1").length() == 1, "One is left after two anvils: " + Peek.marks("Friend1"));
				Peek.squash("Friend1");
				check(Peek.lives("Friend1") == now - 1, "The third one costs a life: " + Peek.lives("Friend1"));
			});
			respawn(server);
			server.waitFor(m -> Peek.marks("Friend1").length() == 3, 200);
			context.waitTicks(3);
		}
		reset(server);
	}
}
