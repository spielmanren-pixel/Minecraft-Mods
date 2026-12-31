package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.scores.DisplaySlot;

/** Matches over several rounds, and the extras that go with them. */
public class MatchTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("match")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			replay(server);
			randomLoot(server);
			match(context, server);
			fast(server);
			teams(server);
			action(server, "reset", null);
			waitFor(server, Phase.IDLE, 400);
			server.runOnServer(s -> {
				same(before, snapshot(s.overworld(), middle, 40), "Everything is put back after a match");
				check(s.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) == null, "The scoreboard is gone");
			});
		}
	}

	private static Settings kit() {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.KIT;
		settings.spacing = 12;
		return settings;
	}

	private static void replay(TestServerContext server) {
		server.runOnServer(s -> host(s).getInventory().setItem(0, new ItemStack(Items.BOW)));
		action(server, "start", kit());
		waitFor(server, Phase.FIGHT, 200);
		action(server, "stop", null);
		server.runOnServer(s -> host(s).getInventory().clearContent());
		action(server, "start", kit());
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> check(friend(s, "Friend1").getInventory().getItem(0).is(Items.BOW), "Playing again uses the first kit, not what was left after the fight"));
	}

	private static void randomLoot(TestServerContext server) {
		Settings settings = kit();
		settings.gatherMode = Settings.GatherMode.RANDOM;
		settings.sameLoot = false;
		settings.randomItems = 36;
		settings.items.add("minecraft:diamond");
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (int i = 0; i < 3; i++) {
			action(server, "stop", null);
			action(server, "start", settings);
			waitFor(server, Phase.COUNTDOWN, 400);
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					for (int slot = 0; slot < 41; slot++) {
						ItemStack x = p.getInventory().getItem(slot);
						if (x.isEmpty()) continue;
						seen.add(x.getItem().toString());
						if (x.has(DataComponents.POTION_CONTENTS) && !x.get(DataComponents.POTION_CONTENTS).hasEffects()) throw new AssertionError("Useless potion " + x);
						if (settings.items.contains(dev.matchpoint.ItemGroups.id(x.getItem()))) throw new AssertionError("Banned item in random loot: " + x);
					}
				}
			});
		}
		// 432 picks out of about 1500 items. A fair draw repeats itself little.
		check(seen.size() > 300, "Random loot really is random: " + seen.size() + " different items");
	}

	/** With faster rounds, the winner shows for two seconds, and the next round starts. */
	private static void fast(TestServerContext server) {
		Settings settings = kit();
		settings.matchMode = Settings.MatchMode.ROUNDS;
		settings.matchTarget = 2;
		settings.breakSeconds = 60;
		settings.fastRounds = true;
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 400);
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		for (String name : List.of("Friend1", "Friend2", "Friend3")) slay(server, name, "Player0");
		waitFor(server, Phase.ENDED, 40);
		server.runOnServer(s -> check(Peek.untilNext() <= 40, "The next round comes after 2 seconds: " + Peek.untilNext()));
		waitFor(server, Phase.FIGHT, 1200);
		for (String name : List.of("Friend1", "Friend2", "Friend3")) slay(server, name, "Player0");
		waitFor(server, Phase.ENDED, 40);
	}

	private static void match(ClientGameTestContext context, TestServerContext server) {
		Settings settings = kit();
		settings.matchMode = Settings.MatchMode.FIRST_TO;
		settings.matchTarget = 2;
		settings.healing = Settings.Healing.SOME;
		settings.healOnKill = 4;
		settings.map = ArenaMap.RANDOM;
		settings.supplyMinutes = 1;
		action(server, "reset", null);
		waitFor(server, Phase.IDLE, 400);
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 1200);
		context.waitTicks(70);
		server.runOnServer(s -> {
			check(s.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) != null, "The scoreboard shows");
			int chests = chests(s.overworld(), host(s).blockPosition(), 45);
			Matchpoint.game().dropSupplies();
			check(chests(s.overworld(), host(s).blockPosition(), 45) == chests + 1, "A supply chest with items lands in the arena");
		});
		slay(server, "Friend1", "Friend2");
		server.runOnServer(s -> check(friend(s, "Friend2").getHealth() == 13, "A kill gives health back"));
		slay(server, "Friend3", "Friend2");
		context.waitTicks(25);
		context.takeScreenshot("scoreboard");
		server.runOnServer(s -> {
			var board = s.getScoreboard();
			var objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
			List<String> lines = board.listPlayerScores(objective).stream().map(e -> e.owner()).toList();
			check(lines.containsAll(List.of("Friend1", "Friend2", "Friend3", "Player0")), "Everyone who plays has a line on the scoreboard");
			check(board.listPlayerScores(objective).stream().filter(e -> e.owner().equals("Friend2")).findFirst().orElseThrow().value() > board.listPlayerScores(objective).stream().filter(e -> e.owner().equals("Friend1")).findFirst().orElseThrow().value(),
				"Who has more kills stands higher");
		});
		slay(server, "Player0", "Friend2");
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(20);
		context.takeScreenshot("between-rounds");
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			check(s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isAlive), "The next round starts by itself with everyone alive");
			check(friend(s, "Friend1").getInventory().getItem(0).is(Items.BOW), "Everyone has the kit again");
			friend(s, "Friend3").setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			friend(s, "Friend1").setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
		});
		context.waitTicks(6);
		server.runOnServer(s -> {
			check(Peek.heads() == 2 * (s.getPlayerList().getPlayerCount() - 1), "Everyone sees the head of whoever watches, other watchers too: " + Peek.heads());
			check(!Peek.sees(host(s), friend(s, "Friend3")) && !Peek.sees(friend(s, "Friend1"), friend(s, "Friend3")), "And nobody sees the game's own see-through version");
			friend(s, "Friend3").setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			friend(s, "Friend1").setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		});
		context.waitTicks(6);
		server.runOnServer(s -> check(Peek.heads() == 0 && Peek.sees(host(s), friend(s, "Friend3")), "Once they play, everyone sees them again as they are"));
		context.waitTicks(64);
		for (String name : List.of("Friend1", "Friend3", "Player0")) slay(server, name, "Friend2");
		waitFor(server, Phase.ENDED, 20);
		context.waitTicks(10);
		context.takeScreenshot("match-won");
		context.waitTicks(230);
		server.runOnServer(s -> check(Matchpoint.game().phase() == Phase.ENDED, "The match stops once someone has won it"));
		replay(context, server);
	}

	private static void replay(ClientGameTestContext context, TestServerContext server) {
		java.util.Map<String, net.minecraft.world.level.GameType> modes = new java.util.HashMap<>();
		server.runOnServer(s -> {
			int[] size = Peek.recorded();
			check(size[2] == 2 && size[0] > 200, "The whole match was recorded, both rounds");
			s.getPlayerList().getPlayers().forEach(p -> modes.put(p.getPlainTextName(), p.gameMode()));
			Peek.replay(host(s), "watch");
		});
		until(server, s -> Peek.replayStarted(), 400);
		context.waitTicks(20);
		server.runOnServer(s -> {
			check(Matchpoint.game().replaying(), "The owner can watch the last match");
			check(s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isSpectator), "Everyone watches in spectator mode");
			check(Peek.puppets() > 0, "The players show up in the replay");
			Peek.replay(host(s), "faster");
			Peek.replay(host(s), "round:1");
			Peek.replay(host(s), "fight");
			Peek.replay(host(s), "back");
			Peek.replay(host(s), "pause");
			Peek.replay(host(s), "saveround");
		});
		context.waitTicks(20);
		context.takeScreenshot("replay");
		server.runOnServer(s -> {
			check(Matchpoint.game().replaying() && Peek.puppets() > 0, "Switching rounds, speed and pausing keep it going");
			Peek.replay(host(s), "stop");
			check(!Matchpoint.game().replaying(), "The owner can stop it");
			check(s.getPlayerList().getPlayers().stream().allMatch(p -> p.gameMode() == modes.get(p.getPlainTextName())), "Afterwards everyone is back the way they were");
		});
	}

	private static int chests(net.minecraft.server.level.ServerLevel level, BlockPos middle, int reach) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -15, -reach), middle.offset(reach, 25, reach))) {
			if (level.getBlockState(pos).is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest && !chest.isEmpty()) found++;
		}
		return found;
	}

	private static void teams(TestServerContext server) {
		Settings settings = kit();
		settings.teams = 2;
		server.runOnServer(s -> {
			settings.teamPicks.put(friend(s, "Friend1").getStringUUID(), 1);
			settings.teamPicks.put(friend(s, "Friend2").getStringUUID(), 1);
		});
		action(server, "start", settings);
		waitFor(server, Phase.COUNTDOWN, 400);
		server.runOnServer(s -> {
			for (String name : List.of("Friend1", "Friend2")) check(s.getScoreboard().getPlayersTeam(name).getName().endsWith("blue"), name + " is on the chosen team");
			for (String name : List.of("Friend3", "Player0")) check(s.getScoreboard().getPlayersTeam(name).getName().endsWith("red"), name + " evens out the teams");
		});
	}
}
