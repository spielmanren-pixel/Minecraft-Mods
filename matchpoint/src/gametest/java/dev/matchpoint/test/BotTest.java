package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Settings.Goal;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Bots play every game from beginning to end while the host watches, so everything in them really happens. */
public class BotTest implements FabricClientGameTest {
	private static final Map<String, List<Goal>> PARTS = new java.util.TreeMap<>(Map.of(
		"botfights", List.of(Goal.LAST_STANDING, Goal.MOST_KILLS, Goal.ARMS_RACE, Goal.JUGGERNAUT),
		"botplaces", List.of(Goal.HILL),
		"botteams", List.of(Goal.FLAG, Goal.INFECTION, Goal.HOT_POTATO),
		"bottogether", List.of(Goal.SIEGE, Goal.BOSS, Goal.RISING),
		"botparty", List.of(Goal.SUMO, Goal.SMASH, Goal.SPLEEF),
		"botsecrets", List.of(Goal.DISGUISE, Goal.MYSTERY, Goal.ONE_SHOT),
		"botbeds", List.of(Goal.BEDWARS),
		"botbuild", List.of(Goal.BUILD),
		"botballs", List.of(Goal.SOCCER)));

	static {
		PARTS.put("botraces", List.of(Goal.GLASS));
		PARTS.put("botislands", List.of(Goal.SKYWARS, Goal.BRIDGE));
		PARTS.put("botrain", List.of(Goal.ANVILS));
	}

	private static final List<ArenaMap> MAPS = List.of(ArenaMap.COLOSSEUM, ArenaMap.JUNGLE, ArenaMap.CASTLE, ArenaMap.ROOFTOPS, ArenaMap.CANYON, ArenaMap.TOWN, ArenaMap.VOLCANO, ArenaMap.HARBOR);

	/** Every built map, four at a time: they find each other, and one of them is the last. */
	private static final Map<String, List<ArenaMap>> TOUR = new java.util.TreeMap<>(Map.of(
		"botmaps1", List.of(ArenaMap.COLOSSEUM, ArenaMap.MAZE, ArenaMap.DESERT, ArenaMap.FROZEN_LAKE),
		"botmaps2", List.of(ArenaMap.CHERRY_GROVE, ArenaMap.JUNGLE, ArenaMap.VOLCANO, ArenaMap.CANYON),
		"botmaps3", List.of(ArenaMap.TOWN, ArenaMap.CASTLE, ArenaMap.HARBOR, ArenaMap.ROOFTOPS),
		"botmaps4", List.of(ArenaMap.SKY_ISLANDS, ArenaMap.GIANTS_ROOM, ArenaMap.WINTER_VILLAGE, ArenaMap.HAUNTED_MANOR)));

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> parts = PARTS.keySet().stream().filter(TestWorld::wanted).toList();
		List<String> tours = TOUR.keySet().stream().filter(TestWorld::wanted).toList();
		if (parts.isEmpty() && tours.isEmpty() && !wanted("bots") && !wanted("ladder")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			if (wanted("bots")) {
				basics(context, server);
			}
			if (wanted("ladder")) for (int[] two : new int[][] {{0, 4}, {0, 1}, {1, 2}, {2, 3}, {3, 4}}) ladder(server, two[0], two[1]);
			for (String part : parts) for (Goal goal : PARTS.get(part)) play(context, server, goal);
			for (String tour : tours) for (ArenaMap map : TOUR.get(tour)) travel(server, map);
		}
	}

	private static Settings settings(Goal goal) {
		Settings s = new Settings();
		s.goal = goal;
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.starterGear = Settings.StarterGear.IRON;
		s.map = MAPS.get(goal.ordinal() % MAPS.size());
		s.mapSize = Settings.MapSize.SMALL;
		s.countdown = 1;
		s.graceSeconds = 0;
		s.lives = 1;
		s.tidySeconds = 0;
		s.bots = 6;
		s.botSkill = Settings.BotSkill.MIXED;
		return s;
	}

	/** They come, count, fight, fall, are pushed, die, come back and leave. */
	private static void basics(ClientGameTestContext context, TestServerContext server) {
		Settings s = settings(Goal.MOST_KILLS);
		s.map = ArenaMap.COLOSSEUM;
		s.bots = 3;
		s.killTarget = 0;
		s.fightMinutes = 10;
		s.respawnSeconds = 0;
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		server.runOnServer(x -> {
			check(x.getPlayerList().getPlayers().size() == 4 && Peek.plays("Jaxonn04") && Peek.plays("lilyrose_") && Peek.plays("notmarcus"), "3 bots came along to play: " + Peek.bots());
			ServerPlayer bot = friend(x, "Jaxonn04");
			check(bot.gameMode.getGameModeForPlayer().isSurvival(), "They play like anyone else: " + bot.gameMode.getGameModeForPlayer());
			host(x).setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			// Someone else of the three falls down from high up.
			ServerPlayer falls = friend(x, "lilyrose_");
			// Some of these maps have vines up there, and nobody gets hurt who falls through those.
			for (BlockPos at : BlockPos.betweenClosed(falls.blockPosition().offset(-4, 0, -4), falls.blockPosition().offset(4, 11, 4))) {
				if (falls.level().getBlockState(at).is(net.minecraft.tags.BlockTags.CLIMBABLE)) falls.level().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			}
			falls.getInventory().clearContent();
			falls.setHealth(20);
			falls.teleportTo(falls.getX(), falls.getY() + 9, falls.getZ());
		});
		int fell = server.computeOnServer(x -> x.getTickCount());
		until(server, x -> x.getTickCount() > fell + 25 && (friend(x, "lilyrose_").onGround() || friend(x, "lilyrose_").isDeadOrDying()), 80);
		server.runOnServer(x -> {
			ServerPlayer p = friend(x, "lilyrose_");
			check(p.getHealth() < 19 && p.getHealth() > 9, "Falling hurts a bot once: " + p.getHealth());
		});
		context.waitTicks(200);
		server.runOnServer(x -> {
			Matchpoint.LOGGER.info("BOTS basics: {}", Peek.bots());
			double[] work = Peek.botWork();
			check(work[0] > 20, "They walk: " + work[0]);
			ServerPlayer p = friend(x, "notmarcus");
			Vec3 before = p.position();
			p.setHealth(20);
			p.setInvulnerableTime(0);
			p.damageCooldownTime = 0;
			p.hurtServer(p.level(), p.damageSources().playerAttack(host(x)), 1);
			check(p.getDeltaMovement().horizontalDistance() > 0.1, "A hit pushes a bot: " + p.getDeltaMovement() + " from " + before);
		});
		context.takeScreenshot("bots");
		kill(server, "Jaxonn04", false);
		until(server, x -> !friend(x, "Jaxonn04").isDeadOrDying() && friend(x, "Jaxonn04").isAlive(), 100);
		server.runOnServer(x -> check(Peek.isBot(friend(x, "Jaxonn04")), "A bot that died comes back as one"));
		until(server, x -> Peek.botWork()[1] > 0, 1200);
		server.runOnServer(x -> check(Peek.botTrouble().isEmpty(), "Nothing went wrong in their heads: " + Peek.botTrouble()));
		action(server, "stop", null);
		reset(server);
		until(server, x -> x.getPlayerList().getPlayers().size() == 1, 100);
		server.runOnServer(x -> check(!java.nio.file.Files.exists(x.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(java.util.UUID.nameUUIDFromBytes("matchpoint-bot:Jaxonn04".getBytes()) + ".dat")), "They leave no files behind"));

		// One against one, with a shield and something to eat, and not in the best of health.
		s.bots = 1;
		s.botSkill = Settings.BotSkill.NORMAL;
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		server.runOnServer(x -> {
			ServerPlayer p = friend(x, "Jaxonn04");
			host(x).addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 12000, 4));
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
			p.getInventory().setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 3));
			p.setHealth(6);
			p.teleportTo(host(x).getX() + 3, host(x).getY(), host(x).getZ());
		});
		Vec3 stood = server.computeOnServer(x -> host(x).position());
		until(server, x -> Peek.botManners(friend(x, "Jaxonn04")).get(1) > 0, 1200);
		server.runOnServer(x -> check(friend(x, "Jaxonn04").isAlive(), "It steps back and eats when it's hurt: " + Peek.botManners(friend(x, "Jaxonn04"))));
		for (int i = 0; i < 12 && !server.computeOnServer(x -> Peek.botManners(friend(x, "Jaxonn04")).stream().allMatch(n -> n > 0)); i++) {
			server.runOnServer(x -> Matchpoint.LOGGER.info("BOTS manners {} at {} of {}, foe at {}: {}", Peek.botManners(friend(x, "Jaxonn04")), friend(x, "Jaxonn04").position(), Peek.center(), host(x).position(), Peek.bots()));
			// Nobody moves this player, so it ends up in a corner with its back to the bot, where there's nothing to wait for. Back to the start, eye to eye.
			if (i > 0) server.runOnServer(x -> {
				Vec3 to = friend(x, "Jaxonn04").position().subtract(stood);
				host(x).teleportTo(host(x).level(), stood.x, stood.y, stood.z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90, 0, true);
			});
			int next = server.computeOnServer(x -> x.getTickCount()) + 200;
			until(server, x -> x.getTickCount() >= next || Peek.botManners(friend(x, "Jaxonn04")).stream().allMatch(n -> n > 0), 300);
		}
		server.runOnServer(x -> check(Peek.botManners(friend(x, "Jaxonn04")).stream().allMatch(n -> n > 0), "It uses its shield, eats and waits for its moment: " + Peek.botManners(friend(x, "Jaxonn04"))));
		server.runOnServer(x -> {
			Matchpoint.LOGGER.info("BOTS shield, bites, waits: {}", Peek.botManners(friend(x, "Jaxonn04")));
			check(Peek.botTrouble().isEmpty(), "Its shield goes up, and it doesn't always go straight in: " + Peek.botTrouble());
		});
		action(server, "stop", null);
		reset(server);

		// All alone, and walled in with nothing to break it with.
		s.bots = 1;
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		BlockPos cell = server.computeOnServer(x -> {
			ServerPlayer p = friend(x, "Jaxonn04");
			p.getInventory().clearContent();
			BlockPos at = p.blockPosition();
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 2; dy++) if (dx != 0 || dz != 0 || dy == 2) p.level().setBlock(at.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState(), 3);
			p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			host(x).setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			host(x).teleportTo(host(x).getX(), at.getY() + 30, host(x).getZ());
			return at;
		});
		// It looks around and thinks in between, so give it a while.
		until(server, x -> !friend(x, "Jaxonn04").blockPosition().closerThan(cell, 2), 1100);
		action(server, "stop", null);
		reset(server);
	}

	/** Two of them, one better than the other, with the same things in their hands for a minute and a half. */
	private static void ladder(TestServerContext server, int worse, int better) {
		Settings s = settings(Goal.MOST_KILLS);
		s.map = ArenaMap.COLOSSEUM;
		s.bots = 2;
		s.killTarget = 0;
		s.fightMinutes = 10;
		s.respawnSeconds = 0;
		server.runOnServer(x -> s.spectators.add(host(x).getStringUUID()));
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 2400);
		int from = server.computeOnServer(x -> {
			Peek.grade(friend(x, "Jaxonn04"), worse);
			Peek.grade(friend(x, "lilyrose_"), better);
			return x.getTickCount();
		});
		until(server, x -> x.getTickCount() > from + 1800, 2400);
		server.runOnServer(x -> {
			int[] kills = {Peek.kills("Jaxonn04"), Peek.kills("lilyrose_")};
			Matchpoint.LOGGER.info("LADDER {} against {}: {} to {} kills, {}", worse, better, kills[0], kills[1], Peek.bots());
			check(better - worse < 4 || kills[1] > kills[0] + 1, "Ultra beats very easy: " + kills[1] + " to " + kills[0]);
		});
		action(server, "stop", null);
		reset(server);
	}

	/** Six of them fight it out on one map, at the size it has for that many. */
	private static void travel(TestServerContext server, ArenaMap map) {
		Settings s = settings(Goal.LAST_STANDING);
		s.map = map;
		s.mapSize = Settings.MapSize.AUTO;
		s.fightMinutes = 5;
		server.runOnServer(x -> s.spectators.add(host(x).getStringUUID()));
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 3000);
		int from = server.computeOnServer(x -> x.getTickCount()), met = 0;
		for (int i = 0; i < 12 && server.computeOnServer(x -> Matchpoint.game().phase() == Phase.FIGHT); i++) {
			int next = from + (i + 1) * 400;
			until(server, x -> x.getTickCount() >= next || Matchpoint.game().phase() != Phase.FIGHT, 600);
			if (met == 0 && server.computeOnServer(x -> Peek.botWork()[1] > 0)) met = i + 1;
			if (i % 3 == 0) server.runOnServer(x -> Matchpoint.LOGGER.info("TRAVEL {} at {}: {}", map, x.getTickCount() - from, Peek.bots()));
		}
		int first = met;
		server.runOnServer(x -> {
			boolean over = Matchpoint.game().phase() != Phase.FIGHT;
			Matchpoint.LOGGER.info("TRAVELED {} {} after {} ticks, first hurt in part {}: {}", map, over ? "to the end" : "and it GOES ON", x.getTickCount() - from, first, Peek.bots());
			Matchpoint.LOGGER.info("SNAGS {}: {}", map, Peek.snags());
			check(Peek.botTrouble().isEmpty(), "Nothing went wrong in their heads on " + map + ": " + Peek.botTrouble());
			check(first > 0, "They find each other on " + map);
		});
		if (server.computeOnServer(x -> Matchpoint.game().phase() == Phase.FIGHT)) action(server, "stop", null);
		reset(server);
	}

	private static void play(ClientGameTestContext context, TestServerContext server, Goal goal) {
		Settings s = settings(goal);
		int most = 4000;
		switch (goal) {
			case MOST_KILLS, ONE_SHOT, JUGGERNAUT, ARMS_RACE, INFECTION, MYSTERY, DISGUISE -> s.fightMinutes = 2;
			case SOCCER, GLASS -> s.fightMinutes = 2;
			case BRIDGE -> s.fightMinutes = 3;
			case FLAG, HILL, HOT_POTATO, SIEGE, BOSS -> s.fightMinutes = 3;
			case BUILD -> {
				s.fightMinutes = 1;
				s.bots = 4;
			}
			case BEDWARS -> {
				s.bots = 4;
				s.botSkill = Settings.BotSkill.HARD;
				s.bedSpeed = Settings.BedSpeed.values()[Settings.BedSpeed.values().length - 1];
				most = 12000;
			}
			default -> {
			}
		}
		server.runOnServer(x -> s.spectators.add(host(x).getStringUUID()));
		action(server, "start", s);
		waitFor(server, Phase.FIGHT, 3000);
		context.waitTicks(100);
		server.runOnServer(x -> watchNext(host(x)));
		int step = most / 8;
		for (int i = 0; i < 8; i++) {
			if (server.computeOnServer(x -> Matchpoint.game().phase() != Phase.FIGHT)) break;
			int at = i;
			server.runOnServer(x -> Matchpoint.LOGGER.info("BOTS {} part {}: {}", goal, at, Peek.bots()));
			if (i < 4) context.takeScreenshot("bots-" + goal.name().toLowerCase() + "-" + i);
			int until = server.computeOnServer(x -> x.getTickCount()) + step;
			until(server, x -> x.getTickCount() >= until || Matchpoint.game().phase() != Phase.FIGHT, step + 100);
		}
		server.runOnServer(x -> {
			boolean over = Matchpoint.game().phase() != Phase.FIGHT;
			Matchpoint.LOGGER.info("BOTS {} {}: {}", goal, over ? "is over" : "GOES ON", Peek.bots());
			double[] work = Peek.botWork();
			check(Peek.botTrouble().isEmpty(), "Nothing went wrong in their heads in " + goal + ": " + Peek.botTrouble());
			check(work[0] > (goal == Goal.BUILD ? 10 : 60), "They got around in " + goal + ": " + work[0]);
			check(over || goal == Goal.BEDWARS, goal + " came to an end by itself");
		});
		context.takeScreenshot("bots-" + goal.name().toLowerCase() + "-end");
		if (server.computeOnServer(x -> Matchpoint.game().phase() == Phase.FIGHT)) action(server, "stop", null);
		reset(server);
	}

	private static void watchNext(ServerPlayer host) {
		Matchpoint.game().watchNext(host);
	}
}
