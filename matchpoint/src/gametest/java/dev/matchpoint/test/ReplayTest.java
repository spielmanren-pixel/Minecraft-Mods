package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Records a match and plays it back, and compares every step with what is really on the screen of someone who watches. */
public class ReplayTest implements FabricClientGameTest {
	private static final Map<String, Vec3> STOOD = new HashMap<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("replays")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos middle = server.computeOnServer(s -> {
				for (int i = 1; i <= 3; i++) join(s, "Friend" + i);
				return host(s).blockPosition();
			});
			context.waitTicks(20);
			Map<String, String> before = server.computeOnServer(s -> snapshot(s.overworld(), middle, 40));
			match(context, server);
			watch(context, server);
			cameras(context, server);
			keep(context, server);
			fromTheLobby(context, server);
			server.runOnServer(s -> same(before, snapshot(s.overworld(), middle, 40), "A replay changes nothing in the world"));
		}
	}

	/** A round on a map of its own, with a walk, a hole, an arrow, a dropped sword and a few knock-outs. */
	private static void match(ClientGameTestContext context, TestServerContext server) {
		Settings settings = new Settings();
		settings.gatherMode = Settings.GatherMode.NOTHING;
		settings.starterGear = Settings.StarterGear.IRON;
		settings.map = ArenaMap.COLOSSEUM;
		settings.mapSize = Settings.MapSize.SMALL;
		settings.countdown = 1;
		settings.graceSeconds = 0;
		settings.lives = 1;
		settings.chaos = Settings.Chaos.OFF;
		action(server, "start", settings);
		waitFor(server, Phase.FIGHT, 2400);
		context.waitTicks(20);
		for (int i = 0; i < 40; i++) {
			int step = i;
			server.runOnServer(s -> {
				ServerPlayer p = friend(s, "Friend1");
				p.teleportTo(p.getX() + 0.2, p.getY(), p.getZ());
				if (step == 5) p.level().setBlockAndUpdate(Peek.middle().above(6), Blocks.GOLD_BLOCK.defaultBlockState());
				if (step == 10) {
					AbstractArrow arrow = EntityTypes.ARROW.create(p.level(), EntitySpawnReason.TRIGGERED);
					arrow.setPos(p.getX(), p.getY() + 4, p.getZ());
					arrow.setDeltaMovement(0.4, 0.2, 0);
					p.level().addFreshEntity(arrow);
				}
				if (step == 20) p.spawnAtLocation(p.level(), new ItemStack(Items.DIAMOND_SWORD));
				if (step == 30) p.level().explode(null, p.getX() + 6, p.getY() + 1, p.getZ(), 1.5f, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
			});
			context.waitTicks(1);
		}
		slay(server, "Friend2", "Friend1");
		context.waitTicks(40);
		slay(server, "Friend3", "Friend1");
		context.waitTicks(30);
		server.runOnServer(s -> {
			ServerPlayer p = host(s);
			p.setInvulnerableTime(0);
			p.damageCooldownTime = 0;
			p.hurtServer(p.level(), p.damageSources().playerAttack(friend(s, "Friend1")), 500);
		});
		waitFor(server, Phase.ENDED, 60);
		reset(server);
		context.waitTicks(20);
		server.runOnServer(s -> {
			int[] kept = Peek.recorded();
			check(kept[2] == 1 && kept[0] > 150 && kept[1] > 5000, "The round was recorded, with the whole map being built: " + java.util.Arrays.toString(kept));
			check(kept[3] >= 2, "Arrows and dropped items are in it: " + kept[3]);
			check(kept[4] > 0, "And its sounds: " + kept[4]);
			for (ServerPlayer p : s.getPlayerList().getPlayers()) STOOD.put(p.getPlainTextName(), p.position());
		});
	}

	/**
	 * The way people play: the map goes up while everyone's in the lobby, long before the match, and it's on its way out
	 * when they watch. Everything has to be there anyway, and the lobby has to leave them alone.
	 */
	private static void fromTheLobby(ClientGameTestContext context, TestServerContext server) {
		action(server, "lobby", null);
		waitFor(server, Phase.LOBBY, 1200);
		server.runOnServer(s -> Peek.choose(c -> {
			c.goal = Settings.Goal.LAST_STANDING;
			c.map = ArenaMap.CASTLE;
			c.mapSize = Settings.MapSize.SMALL;
			c.gatherMode = Settings.GatherMode.NOTHING;
			c.matchMode = Settings.MatchMode.ROUNDS;
			c.matchTarget = 2;
			c.breakSeconds = 2;
			c.countdown = 1;
			c.graceSeconds = 0;
			c.lives = 1;
			c.bots = 0;
			c.teams = 0;
			c.chaos = Settings.Chaos.OFF;
		}));
		for (int i = 0; i < 40 && !server.computeOnServer(s -> Peek.early().equals("CASTLE")); i++) context.waitTicks(20);
		String state = server.computeOnServer(s -> Peek.earlyState());
		check(server.computeOnServer(s -> Peek.early().equals("CASTLE")), "The map stands there before the match: " + state);
		context.waitTicks(40);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", Peek.chosen()));
		List<Map<BlockPos, BlockState>> stood = new ArrayList<>();
		for (int round = 0; round < 2; round++) {
			waitFor(server, Phase.FIGHT, 1200);
			context.waitTicks(5);
			stood.add(server.computeOnServer(s -> {
				Map<BlockPos, BlockState> all = new HashMap<>();
				BlockPos middle = Peek.middle();
				for (int x = -22; x <= 22; x += 2) for (int z = -22; z <= 22; z += 2) for (int y = -2; y < 14; y += 3) all.put(middle.offset(x, y, z), s.overworld().getBlockState(middle.offset(x, y, z)));
				return all;
			}));
			// Slower than the game turns heads.
			for (int i = 0; i < 60; i++) {
				server.runOnServer(s -> {
					ServerPlayer p = friend(s, "Friend1");
					p.setYRot(p.getYRot() + 0.5f);
					p.setYHeadRot(p.getYRot());
				});
				context.waitTicks(1);
			}
			server.runOnServer(s -> {
				for (ServerPlayer p : s.getPlayerList().getPlayers()) p.setHealth(p.getPlainTextName().equals("Friend1") ? p.getMaxHealth() : 6);
				Peek.finishNow();
			});
			until(server, s -> Matchpoint.game().phase() != Phase.FIGHT, 100);
		}
		waitFor(server, Phase.LOBBY, 1200);
		context.waitTicks(5);
		BlockPos island = server.computeOnServer(s -> Peek.island());
		server.runOnServer(s -> {
			check(Peek.recorded()[2] == 2, "Both rounds were recorded: " + java.util.Arrays.toString(Peek.recorded()));
			Peek.replay(host(s), "watch");
		});
		for (int round = 0; round < 2; round++) {
			int now = round;
			if (round > 0) server.runOnServer(s -> Peek.replay(host(s), "round:1"));
			until(server, s -> Peek.replayStarted() && Peek.replayRound() == now && !Peek.replayWaits(), 600);
			context.takeScreenshot("replay-lobby-" + round);
			Map<BlockPos, BlockState> should = stood.get(round);
			String wrong = context.computeOnClient(c -> {
				List<String> bad = new ArrayList<>();
				for (Map.Entry<BlockPos, BlockState> e : should.entrySet()) if (c.level.getBlockState(e.getKey()) != e.getValue()) bad.add(e.getKey().toShortString() + " is " + c.level.getBlockState(e.getKey()) + " and not " + e.getValue());
				return bad.isEmpty() ? null : bad.size() + " of " + should.size() + ": " + bad.subList(0, Math.min(3, bad.size()));
			});
			check(wrong == null, "The whole map of round " + (round + 1) + " is there" + (wrong == null ? "" : ", but " + wrong));
			check(should.values().stream().filter(b -> !b.isAir()).count() > 300, "And it was a map");
			for (int i = 0; i < 6; i++) {
				context.waitTicks(10);
				server.runOnServer(s -> {
					for (ServerPlayer p : s.getPlayerList().getPlayers()) check(p.isSpectator() && !p.blockPosition().closerThan(island, 120), p.getPlainTextName() + " watches the replay and isn't brought back: " + p.position());
				});
			}
			BlockPos eye = context.computeOnClient(c -> c.player.blockPosition().above());
			check(server.computeOnServer(s -> Peek.replayAir(eye)), "Nobody starts with their head in a wall: " + eye.toShortString());
			// Through someone's eyes it has to be as smooth as it was for them.
			server.runOnServer(s -> {
				Peek.replayFight(host(s));
				String problem = Peek.look(host(s), "Friend1");
				check(problem == null, "You can look through Friend1's eyes" + (problem == null ? "" : ", but: " + problem));
			});
			context.waitTicks(20);
			List<Float> turns = new ArrayList<>();
			for (int i = 0; i < 25; i++) {
				turns.add(context.computeOnClient(c -> c.getCameraEntity().getYRot()));
				context.waitTicks(1);
			}
			float most = 0, least = 9;
			for (int i = 1; i < turns.size(); i++) {
				float step = net.minecraft.util.Mth.wrapDegrees(turns.get(i) - turns.get(i - 1));
				most = Math.max(most, step);
				least = Math.min(least, step);
			}
			check(most < 0.9 && least > 0.1, "Turning is smooth: between " + least + " and " + most + " degrees a tick");
			server.runOnServer(s -> check(Peek.look(host(s), "free") == null && Peek.eyes(host(s).getPlainTextName()).isEmpty(), "And flying again"));
		}
		server.runOnServer(s -> Peek.replay(host(s), "stop"));
		context.waitTicks(5);
		server.runOnServer(s -> {
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(!p.isSpectator() && p.blockPosition().closerThan(island, 40), p.getPlainTextName() + " is back in the lobby");
		});
		context.waitTicks(60);
		Map<BlockPos, BlockState> real = server.computeOnServer(s -> {
			Map<BlockPos, BlockState> all = new HashMap<>();
			for (int x = -20; x <= 20; x += 2) for (int z = -20; z <= 20; z += 2) for (int y = -4; y < 8; y += 2) all.put(island.offset(x, y, z), s.overworld().getBlockState(island.offset(x, y, z)));
			return all;
		});
		check(context.computeOnClient(c -> real.entrySet().stream().allMatch(e -> c.level.getBlockState(e.getKey()) == e.getValue())), "The whole lobby is there again");
		until(server, s -> !Peek.tidying(), 600);
		action(server, "lobby", null);
		waitFor(server, Phase.IDLE, 1200);
	}

	/** What a real player sees has to be exactly what was recorded. */
	private static void sees(ClientGameTestContext context, TestServerContext server, String when) {
		Map<BlockPos, BlockState> should = server.computeOnServer(s -> Peek.replayBlocks(400));
		String wrong = context.computeOnClient(c -> {
			int looked = 0;
			List<String> bad = new ArrayList<>();
			for (Map.Entry<BlockPos, BlockState> e : should.entrySet()) {
				BlockState is = c.level.getBlockState(e.getKey());
				// Too far away to be there at all.
				if (is.is(Blocks.VOID_AIR)) continue;
				looked++;
				if (is != e.getValue()) bad.add(e.getKey().toShortString() + " is " + is + " and not " + e.getValue());
			}
			return looked < 50 ? "only " + looked + " of " + should.size() + " blocks are there" : bad.isEmpty() ? null : bad.size() + " of " + looked + ": " + bad.subList(0, Math.min(3, bad.size()));
		});
		check(wrong == null, when + ", every block is there" + (wrong == null ? "" : ", but " + wrong));
		Map<Integer, Vec3> dolls = server.computeOnServer(s -> Peek.dolls());
		context.waitTicks(4);
		String lost = context.computeOnClient(c -> {
			for (Map.Entry<Integer, Vec3> e : dolls.entrySet()) {
				Entity entity = c.level.getEntity(e.getKey());
				if (entity == null) return "someone is missing";
				if (entity.position().distanceTo(e.getValue()) > 0.3) return "someone is at " + entity.position() + " and not at " + e.getValue();
			}
			return null;
		});
		check(lost == null, when + ", everyone is where they were" + (lost == null ? "" : ", but " + lost));
	}

	private static void watch(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Peek.replay(host(s), "watch"));
		until(server, s -> Peek.replayStarted(), 400);
		context.waitTicks(50);
		context.takeScreenshot("replay-begins");
		server.runOnServer(s -> {
			check(Matchpoint.game().replaying() && Peek.puppets() == 4, "The owner can watch the last match, with everyone in it");
			check(s.getPlayerList().getPlayers().stream().allMatch(ServerPlayer::isSpectator), "Everyone watches in spectator mode");
			int[] stage = Peek.stage();
			check(stage[1] > 0 && stage[2] > 5000, "The map is shown in whole pieces: " + java.util.Arrays.toString(stage));
			Peek.replay(host(s), "pause");
		});
		context.waitTicks(40);
		sees(context, server, "At the start");
		// Forward and back, close by and far.
		for (String to : List.of("to:40", "to:140", "back", "to:0", "forward", "to:190")) {
			server.runOnServer(s -> Peek.replay(host(s), to));
			context.waitTicks(12);
			sees(context, server, "After " + to);
		}
		context.takeScreenshot("replay-middle");
		// The walk, tick by tick, on a real screen.
		server.runOnServer(s -> {
			Peek.replayFight(host(s));
			Peek.replay(host(s), "pause");
		});
		context.waitTicks(30);
		int id = server.computeOnServer(s -> Peek.doll("Friend1"));
		List<Vec3> path = new ArrayList<>();
		for (int i = 0; i < 24; i++) {
			path.add(context.computeOnClient(c -> c.level.getEntity(id).position()));
			context.waitTicks(1);
		}
		double most = 0, least = 9;
		for (int i = 1; i < path.size(); i++) {
			double step = path.get(i).x - path.get(i - 1).x;
			most = Math.max(most, step);
			least = Math.min(least, step);
		}
		check(most < 0.45 && least > -0.01 && path.getLast().x - path.getFirst().x > 2, "Someone who walked still walks, without a jump: " + least + " to " + most + " blocks a tick, " + (path.getLast().x - path.getFirst().x) + " in all");
		// Slow motion has everything in between.
		server.runOnServer(s -> {
			Peek.replayFight(host(s));
			Peek.replay(host(s), "forward");
			Peek.replay(host(s), "back");
			for (int i = 0; i < 2; i++) Peek.replay(host(s), "slower");
		});
		context.waitTicks(20);
		for (String what : List.of("faster", "faster", "faster", "faster", "faster")) {
			server.runOnServer(s -> Peek.replay(host(s), what));
			context.waitTicks(8);
		}
		context.takeScreenshot("replay-fast");
		until(server, s -> Peek.replayPaused(), 600);
		server.runOnServer(s -> {
			check(true, "It stops at the end by itself");
			for (int i = 0; i < 2; i++) Peek.replay(host(s), "slower");
			Peek.replay(host(s), "to:60");
		});
		context.waitTicks(20);
		sees(context, server, "Going back from the end");
	}

	private static void cameras(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			String problem = Peek.look(host(s), "Friend1");
			check(problem == null, "You can look through Friend1's eyes" + (problem == null ? "" : ", but: " + problem));
		});
		context.waitTicks(12);
		check(context.computeOnClient(c -> c.getCameraEntity() != c.player), "The screen shows what Friend1 saw");
		context.takeScreenshot("replay-eyes");
		server.runOnServer(s -> {
			check(Peek.look(host(s), "Nobody") != null, "Someone who isn't there has no eyes to look through");
			host(s).setShiftKeyDown(true);
		});
		context.waitTicks(4);
		server.runOnServer(s -> host(s).setShiftKeyDown(false));
		context.waitTicks(6);
		check(context.computeOnClient(c -> c.getCameraEntity() == c.player), "Sneaking goes back to flying around");
		// The controls, with the mod and without.
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_K);
		context.waitTicks(5);
		context.takeScreenshot("replay-controls");
		check(shows(context, "Fly around") && shows(context, "Slower") && shows(context, "Save") && shows(context, "Friend1") && !shows(context, "Next kill"), "K opens the controls");
		context.runOnClient(c -> c.gui.setScreen(null));
		server.runOnServer(s -> {
			Friend one = new Friend(s, "Friend1");
			one.look();
			s.getCommands().performPrefixedCommand(friend(s, "Friend1").createCommandSourceStack(), "watch");
			one.look();
			check(one.title().equals("Whose eyes?") && one.shows("Fly around") && !one.shows("Pause") && !one.shows("Stop"), "Friends without the mod choose whose eyes they look through, and nothing else");
			one.click("Friend2");
			check(Peek.eyes("Friend1").equals("Friend2") && Peek.eyes("Friend2").isEmpty(), "Everyone chooses for themselves");
			one.click("Fly around");
			check(Peek.eyes("Friend1").isEmpty(), "And can fly around again");
			Peek.replay(friend(s, "Friend1"), "x");
			Peek.openReplay(host(s));
			check(Peek.pictures(host(s)).values().stream().anyMatch(p -> p.startsWith("Pause") || p.startsWith("Play")) && Peek.pictures(host(s)).values().stream().anyMatch(p -> p.matches("(?s).*[0-9] kills?.*")), "The owner has the time line, also without the mod");
		});
		context.waitTicks(5);
		context.takeScreenshot("replay-page");
		server.runOnServer(s -> host(s).closeContainer());
	}

	private static void keep(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Peek.replay(host(s), "save");
			Peek.replay(host(s), "save");
		});
		until(server, s -> !Peek.savedReplays().isEmpty(), 200);
		context.waitTicks(10);
		server.runOnServer(s -> {
			check(Peek.savedReplays().size() == 1, "The match can be kept, once");
			Peek.replay(host(s), "stop");
			check(!Matchpoint.game().replaying(), "The owner can stop it");
			for (ServerPlayer p : s.getPlayerList().getPlayers()) check(!p.isSpectator() && p.position().distanceTo(STOOD.get(p.getPlainTextName())) < 1.5, p.getPlainTextName() + " is back where they were");
		});
		context.waitTicks(20);
		Map<BlockPos, BlockState> real = server.computeOnServer(s -> {
			Map<BlockPos, BlockState> all = new HashMap<>();
			for (BlockPos at : Peek.lastStage()) all.put(at, s.overworld().getBlockState(at));
			return all;
		});
		check(context.computeOnClient(c -> real.entrySet().stream().allMatch(e -> c.level.getBlockState(e.getKey()).is(Blocks.VOID_AIR) || c.level.getBlockState(e.getKey()) == e.getValue())), "The world looks the way it is again");
		check(context.computeOnClient(c -> c.getCameraEntity() == c.player), "And everyone looks through their own eyes");

		// The same from the disk.
		server.runOnServer(s -> Peek.replay(host(s), "open:" + Peek.savedReplays().getFirst()));
		until(server, s -> Peek.replayStarted(), 400);
		context.waitTicks(50);
		server.runOnServer(s -> {
			check(Peek.puppets() == 4, "A saved replay has everyone in it");
			Peek.replay(host(s), "pause");
			Peek.replay(host(s), "to:70");
		});
		context.waitTicks(30);
		sees(context, server, "From the disk");
		server.runOnServer(s -> {
			Peek.replay(host(s), "stop");
			Peek.replay(host(s), "delete:" + Peek.savedReplays().getFirst());
			check(Peek.savedReplays().isEmpty(), "A saved replay can be deleted");
		});
	}
}
