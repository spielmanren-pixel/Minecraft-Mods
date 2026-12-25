package io.github.somethingsoff.test;

import io.github.somethingsoff.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.List;

/** Plays every prank in a real game window, and types the commands as the host. */
@SuppressWarnings("UnstableApiUsage")
public class ClientTests implements FabricClientGameTest {
	static void type(TestServerContext server, String command) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
		});
	}

	static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set noon");
			server.runCommand("execute as @a at @s run summon sheep ^2 ^ ^6");
			server.runCommand("execute as @a at @s run summon cow ^-2 ^ ^6");
			server.runCommand("execute as @a at @s run setblock ~3 ~ ~8 oak_planks");
			server.runCommand("give @a stone_pickaxe");
			server.runCommand("give @a bread 20");
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL));
			context.waitTicks(20);
			// The parts can run side by side, in windows of their own.
			String part = System.getenv("TEST_PART");
			if (part == null || part.equals("menu")) {
				MenuTest.run(context, server);
			}
			if (part == null || part.equals("posed")) {
				posed(context, server);
			}
			if (part == null || part.equals("everything")) {
				everything(context, server);
			}
		}
	}

	private static void posed(ClientGameTestContext context, TestServerContext server) {
		for (int level = 1; level <= 4; level++) {
			type(server, level + " me");
			context.waitTicks(8);
		}
		check(server.computeOnServer(s -> Director.log().size()) == 4, "The host's /1 to /4 should each do one prank");
		type(server, "0");

		String[] shots = {"giant_chicken", "rain_pig", "crowd_villager", "tower_chicken", "floor_melon", "clones", "hotbar_chicken_spawn_egg_gerald", "bars", "chant_moo"};
		for (String shot : shots) {
			type(server, "prank chaos_" + shot + " me");
			context.waitTicks(shot.startsWith("rain") ? 70 : 12);
			context.takeScreenshot(shot);
			type(server, "0");
			context.waitTicks(3);
		}
		// The quiet ones, up close: a wrong sheep, a wrong sign, a wrong name.
		server.runCommand("kill @e[type=!player]");
		server.runCommand("execute as @a at @s rotated ~ 0 run summon cow ^1.5 ^ ^4 {NoAI:1b}");
		server.runCommand("execute as @a at @s rotated ~ 0 run summon sheep ^-1.5 ^ ^4 {NoAI:1b}");
		server.runCommand("execute as @a at @s run setblock ~ ~ ~5 oak_sign{front_text:{messages:['Storage','Room','','']}}");
		context.waitTicks(5);
		context.takeScreenshot("quiet_before");
		for (String quiet : new String[]{"looks_sheep_pink", "sign_backwards", "sign_line_ask_the_cow", "chaos_chant_moo", "text_toast_hydrated"}) {
			type(server, "prank " + quiet + " me");
		}
		context.waitTicks(12);
		context.takeScreenshot("quiet_after");
		type(server, "0");
		type(server, "prank gerald_boss me");
		context.waitTicks(25);
		context.takeScreenshot("gerald_boss");
		type(server, "0");
		type(server, "blame Test Name");
		type(server, "prank chaos_the_lot me");
		context.waitTicks(20);
		context.takeScreenshot("the_lot_1");
		context.waitTicks(40);
		context.takeScreenshot("the_lot_2");
		type(server, "0");
		context.waitTicks(40);
		context.takeScreenshot("after_cleanup");

		// Things on the move.
		server.runCommand("kill @e[type=!player]");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 5");
		for (String moving : new String[]{"walker_moonwalk_cow", "walker_parade_chicken", "walker_big_to_small_pig", "walker_own_army", "walker_counting_sheep", "walker_rises_pig", "game_lava_floor", "chaos_musical_chicken", "habit_report_card"}) {
			type(server, "prank " + moving + " me");
			context.waitTicks(60);
			context.takeScreenshot(moving);
			type(server, "0");
			context.waitTicks(3);
		}

		// The rest of the host's commands do what they say.
		type(server, "level 4");
		type(server, "auto");
		check(server.computeOnServer(s -> Settings.get().auto && Director.autoLevel(s.getPlayerList().getPlayers().getFirst()) == 1), "/auto should turn on at level 1");
		type(server, "auto off");
		type(server, "auto for 5");
		type(server, "theme spooky");
		type(server, "roulette 2");
		type(server, "status");
		check(server.computeOnServer(s -> Settings.get().theme).equals("spooky"), "/theme did nothing");
		type(server, "theme off");
		check(server.computeOnServer(s -> Settings.get().theme).isEmpty(), "/theme off did nothing");
		type(server, "prank walker_past_cow me");
		type(server, "never last");
		check(server.computeOnServer(s -> Settings.get().banned.size()) == 1, "/never last did nothing");
		type(server, "allow all");
		check(server.computeOnServer(s -> Settings.get().banned.isEmpty()), "/allow all did nothing");
		int before = server.computeOnServer(s -> Director.log().size());
		type(server, "story the_leak me");
		type(server, "story random me");
		check(server.computeOnServer(s -> Director.log().size()) == before + 2, "/story did nothing");
		type(server, "noticed me");
		type(server, "report");
		context.waitTicks(3);
		context.takeScreenshot("report");
		type(server, "panic");
		context.waitTicks(3);
		check(server.computeOnServer(s -> Sched.size()) == 0, "/panic left something running");
		context.takeScreenshot("after_panic");
	}

	private static void everything(ClientGameTestContext context, TestServerContext server) {
		// Absolutely everything, a few at a time.
		// Scenery doesn't matter here, and drawing it is what takes the time.
		context.runOnClient(mc -> mc.options.renderDistance().set(2));
		SomethingsOff.failures = 0;
		List<Prank> all = List.copyOf(Library.all());
		for (int i = 0; i < all.size(); i += 12) {
			int from = i;
			server.runOnServer(s -> {
				for (Prank p : all.subList(from, Math.min(from + 12, all.size()))) {
					Director.run(p, s.getPlayerList().getPlayers().getFirst());
				}
			});
			context.waitTicks(2);
			check(context.computeOnClient(mc -> mc.player != null && mc.player.isAlive() && mc.getConnection() != null), "The game kicked us or we died near " + all.get(i).id());
			if (i % 240 == 228) {
				context.waitTicks(20);
				type(server, "0");
			}
		}
		type(server, "0");
		context.waitTicks(20);
		check(SomethingsOff.failures == 0, SomethingsOff.failures + " pranks had errors");
		check(server.computeOnServer(s -> TempMobs.count()) == 0, "Mobs left behind");
		context.takeScreenshot("after_everything");
	}
}
