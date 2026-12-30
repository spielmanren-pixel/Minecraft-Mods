package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.scores.DisplaySlot;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Plays one game after another that nobody would think of: any settings, any game, any map, with bots, and with people
 * who come, go, pause and stop in the middle of it. After each of them the world, the people and their items have to be
 * exactly as they were, and nothing may have gone wrong on the way.
 */
public class SoakTest implements FabricClientGameTest {
	private static final int REACH = 76, DOWN = 14, UP = 62;
	private static final List<String> TROUBLE = new CopyOnWriteArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		int seed = IntStream.rangeClosed(1, 40).filter(i -> wanted("soak" + i) && System.getenv("MATCHPOINT_TESTS") != null).findFirst().orElse(0);
		if (seed == 0) return;
		listen();
		long end = System.nanoTime() + 8L * 60 * 1_000_000_000;
		int games = 0, ticks = 0;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.runOnClient(c -> c.options.renderDistance().set(4));
			server.runOnServer(s -> {
				// Grass that spreads and animals that wander in have nothing to do with the mod.
				s.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, s);
				s.getGameRules().set(GameRules.SPAWN_MOBS, false, s);
				s.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
				for (Entity e : List.copyOf(com.google.common.collect.Lists.newArrayList(s.overworld().getAllEntities()))) if (!(e instanceof ServerPlayer)) e.discard();
				join(s, "Friend1");
				join(s, "Friend2");
				for (ServerPlayer p : s.getPlayerList().getPlayers()) {
					p.setGameMode(GameType.SURVIVAL);
					p.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 7));
					p.getInventory().setItem(39, new ItemStack(Items.GOLDEN_HELMET));
					p.getInventory().setItem(20, new ItemStack(Items.TOTEM_OF_UNDYING));
				}
				BlockPos at = host(s).blockPosition();
				for (int i = 0; i < 40; i++) s.overworld().setBlock(at.offset(i % 9 - 4, i / 9, 6), (i % 3 == 0 ? Blocks.OAK_FENCE : i % 3 == 1 ? Blocks.GLASS : Blocks.STONE_BRICKS).defaultBlockState(), 2);
				s.overworld().setBlock(at.offset(7, 0, 7), Blocks.CHEST.defaultBlockState(), 3);
				((net.minecraft.world.Container) s.overworld().getBlockEntity(at.offset(7, 0, 7))).setItem(3, new ItemStack(Items.EMERALD, 5));
			});
			context.waitTicks(30);
			BlockPos here = server.computeOnServer(s -> host(s).blockPosition());
			int[] before = server.computeOnServer(s -> blocks(s.overworld(), here));
			Map<String, String> people = server.computeOnServer(SoakTest::people);
			while (System.nanoTime() < end) {
				Random random = new Random(seed * 1000L + games);
				Settings settings = game(random);
				String what = "soak" + seed + " game " + games + ": " + settings.goal + " on " + settings.map + " with " + settings.bots + " bots and " + settings.twists + ", " + settings.gatherMode + ", teams " + settings.teams + ", " + settings.matchMode;
				Matchpoint.LOGGER.info("SOAK: {}", what);
				Matchpoint.LOGGER.info("SOAK settings: {}", server.computeOnServer(s -> Peek.unusual(settings)));
				ticks += play(context, server, settings, random, what);
				server.runOnServer(s -> back(s, here, before, people, what, settings));
				if (!TROUBLE.isEmpty()) throw new AssertionError(what + " went wrong: " + TROUBLE.stream().limit(5).toList());
				games++;
			}
		}
		Matchpoint.LOGGER.info("SOAK: soak{} played {} games in {} ticks without anything going wrong", seed, games, ticks);
		check(games > 3, "Many games were played: " + games);
	}

	/** Everything that's logged as a mistake, or comes with one. */
	private static void listen() {
		AbstractAppender ear = new AbstractAppender("matchpoint-soak", null, null, false, Property.EMPTY_ARRAY) {
			@Override
			public void append(LogEvent event) {
				Throwable thrown = event.getThrown();
				boolean ours = event.getLoggerName().toLowerCase(java.util.Locale.ROOT).contains("matchpoint") && event.getLevel().isMoreSpecificThan(Level.WARN);
				if (thrown != null) for (StackTraceElement line : thrown.getStackTrace()) ours |= line.getClassName().startsWith("dev.matchpoint.") && !line.getClassName().startsWith("dev.matchpoint.test.");
				String said = event.getMessage().getFormattedMessage();
				if (!ours && !said.contains("moved too quickly") && !said.contains("Can't keep up")) return;
				if (said.contains("Can't keep up") || said.contains("moved too quickly")) return;
				StringBuilder where = new StringBuilder();
				if (thrown != null) for (StackTraceElement line : thrown.getStackTrace()) if (where.length() < 900) where.append("\n\tat ").append(line);
				TROUBLE.add(event.getLevel() + " " + said + (thrown == null ? "" : " " + thrown + where));
			}
		};
		ear.start();
		((Logger) LogManager.getRootLogger()).addAppender(ear);
	}

	private static Settings game(Random random) {
		Settings s = Peek.anything(random);
		List<Settings.Goal> goals = List.of(Settings.Goal.values());
		s.goal = goals.get(random.nextInt(goals.size()));
		s.map = random.nextInt(8) == 0 ? ArenaMap.MY_WORLD : random.nextInt(6) == 0 ? ArenaMap.RANDOM : ArenaMap.BUILT.get(random.nextInt(ArenaMap.BUILT.size()));
		Settings.GatherMode[] ways = Settings.GatherMode.values();
		s.gatherMode = ways[random.nextInt(ways.length)];
		if (s.gatherMode == Settings.GatherMode.LOADOUT) s.gatherMode = Settings.GatherMode.KIT;
		s.gatherSeconds = 10;
		s.mapSize = random.nextInt(3) == 0 ? Settings.MapSize.NORMAL : Settings.MapSize.SMALL;
		s.bots = 1 + random.nextInt(6);
		s.countdown = 1;
		s.fightMinutes = 1;
		s.breakSeconds = 3;
		s.voteSeconds = 3;
		s.chooseSeconds = 3;
		s.flyover = false;
		s.matchMode = random.nextInt(3) == 0 ? Settings.MatchMode.FIRST_TO : Settings.MatchMode.SINGLE;
		s.matchTarget = 2;
		s.highlights = random.nextInt(4) == 0;
		s.roundSummary = Settings.Summary.OFF;
		return s.clamp();
	}

	/** Plays it until it's over, or until someone has had enough. */
	private static int play(ClientGameTestContext context, TestServerContext server, Settings settings, Random random, String what) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "start", settings.toJson()));
		int most = 20 * (random.nextInt(3) == 0 ? 25 : 100), ticks = 0, still = 0;
		Phase last = null;
		boolean gone = false;
		while (ticks < most) {
			context.waitTicks(10);
			ticks += 10;
			Phase phase = server.computeOnServer(s -> Matchpoint.game().phase());
			boolean between = server.computeOnServer(s -> Matchpoint.game().isBetweenRounds());
			if (phase != last) still = 0;
			last = phase;
			still += 10;
			if (phase == Phase.IDLE || phase == Phase.ENDED && !between && still > 60) break;
			if (phase != Phase.FIGHT && phase != Phase.LOBBY && still > 2400) throw new AssertionError(what + " hangs in " + phase);
			int dice = random.nextInt(60);
			server.runOnServer(s -> {
				ServerPlayer one = friend(s, "Friend1"), host = host(s);
				for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) {
					if (!Double.isFinite(p.getX() + p.getY() + p.getZ()) || !Float.isFinite(p.getHealth())) throw new AssertionError(what + ": " + p.getPlainTextName() + " is nowhere, " + p.position() + ", " + p.getHealth());
				}
				switch (dice) {
					case 0 -> Matchpoint.game().onAction(host, "pause", "");
					case 1, 2 -> Matchpoint.game().onAction(host, "skip", "");
					case 3 -> {
						if (one != null && phase == Phase.FIGHT && !one.isSpectator()) one.hurtServer(one.level(), one.damageSources().fall(), 1000);
					}
					case 4 -> s.getCommands().performPrefixedCommand(host.createCommandSourceStack(), "mp sitout");
					case 5 -> {
						if (phase == Phase.FIGHT && !host.isSpectator()) for (ServerPlayer p : s.getPlayerList().getPlayers()) if (p != host && !p.isSpectator() && p.isAlive()) p.hurtServer(p.level(), p.damageSources().playerAttack(host), 4);
					}
					case 6 -> Matchpoint.game().onAction(host, "more", "");
					case 7 -> {
						if (one != null) s.getCommands().performPrefixedCommand(one.createCommandSourceStack(), "mp me");
					}
					default -> {
					}
				}
			});
			// Whoever's dead clicks Respawn, and a paused game goes on.
			respawn(server);
			server.runOnServer(s -> {
				ServerPlayer host = host(s);
				if (dice > 40 && Matchpoint.game().isPaused()) Matchpoint.game().onAction(host, "pause", "");
			});
			context.runOnClient(c -> {
				if (c.player != null && c.player.isDeadOrDying()) c.player.respawn();
				if (c.gui.screen() != null && c.player != null && !c.player.isDeadOrDying()) c.gui.setScreen(null);
			});
			if (dice == 8 && !gone) {
				gone = true;
				server.runOnServer(s -> s.getPlayerList().remove(friend(s, "Friend2")));
			} else if (dice > 50 && gone) {
				gone = false;
				server.runOnServer(s -> join(s, "Friend2"));
			}
		}
		if (gone) server.runOnServer(s -> join(s, "Friend2"));
		context.waitTicks(3);
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), "reset", ""));
		try {
			waitFor(server, Phase.IDLE, 1600);
		} catch (AssertionError e) {
			throw new AssertionError(what + " can't be reset, it's " + server.computeOnServer(s -> Matchpoint.game().phase()), e);
		}
		context.waitTicks(12);
		respawn(server);
		context.runOnClient(c -> {
			if (c.player != null && c.player.isDeadOrDying()) c.player.respawn();
		});
		context.waitTicks(12);
		return ticks;
	}

	private static int[] blocks(ServerLevel level, BlockPos middle) {
		int side = REACH * 2 + 1, n = 0;
		int[] all = new int[side * side * (DOWN + UP)];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = -DOWN; y < UP; y++) for (int x = -REACH; x <= REACH; x++) for (int z = -REACH; z <= REACH; z++) all[n++] = Block.getId(level.getBlockState(pos.set(middle.getX() + x, middle.getY() + y, middle.getZ() + z)));
		return all;
	}

	/** How everyone is: what they carry, how they feel, and what the world is like for them. */
	private static Map<String, String> people(MinecraftServer s) {
		Map<String, String> all = new TreeMap<>();
		for (ServerPlayer p : s.getPlayerList().getPlayers()) {
			String name = p.getPlainTextName().startsWith("Friend") ? p.getPlainTextName() : "Host";
			List<String> bag = new ArrayList<>();
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (!p.getInventory().getItem(i).isEmpty()) bag.add(i + ":" + p.getInventory().getItem(i));
			all.put(name + " carries", bag.toString());
			all.put(name + " plays", p.gameMode.getGameModeForPlayer().toString());
			all.put(name + " effects", p.getActiveEffects().toString());
			all.put(name + " glows, flies, is seen", p.isCurrentlyGlowing() + ", " + p.getAbilities().flying + ", " + !p.isInvisible());
			for (var a : List.of(Attributes.SCALE, Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.KNOCKBACK_RESISTANCE, Attributes.FALL_DAMAGE_MULTIPLIER, Attributes.SNEAKING_SPEED, Attributes.GRAVITY, Attributes.JUMP_STRENGTH, Attributes.STEP_HEIGHT, Attributes.BLOCK_INTERACTION_RANGE, Attributes.ENTITY_INTERACTION_RANGE))
				all.put(name + " " + a.getRegisteredName(), of(p, a));
		}
		all.put("players", String.valueOf(s.getPlayerList().getPlayers().size()));
		all.put("speed", String.valueOf(s.tickRateManager().tickrate()));
		all.put("difficulty", String.valueOf(s.overworld().getDifficulty()));
		all.put("rules", s.getGameRules().availableRules().map(rule -> rule.id() + "=" + s.getGameRules().getAsString(rule)).sorted().toList().toString());
		all.put("list at the side", String.valueOf(s.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR)));
		all.put("teams", s.getScoreboard().getPlayerTeams().stream().map(t -> t.getName()).sorted().toList().toString());
		all.put("border", s.overworld().getWorldBorder().getSize() + "");
		return all;
	}

	private static String of(ServerPlayer p, net.minecraft.core.Holder<Attribute> what) {
		var a = p.getAttribute(what);
		return a == null ? "none" : a.getBaseValue() + " " + a.getModifiers().stream().filter(m -> m.id().getNamespace().equals("matchpoint")).toList();
	}

	/** Looks whether everything is as it was. */
	private static void back(MinecraftServer s, BlockPos here, int[] before, Map<String, String> people, String what, Settings settings) {
		List<String> wrong = new ArrayList<>(Peek.leftovers());
		int[] now = blocks(s.overworld(), here);
		int side = REACH * 2 + 1, n = 0;
		for (int i = 0; i < now.length; i++) if (now[i] != before[i]) {
			if (n++ < 6) wrong.add("block at " + (i / side % side - REACH) + ", " + (i / side / side - DOWN) + ", " + (i % side - REACH) + " was " + Block.stateById(before[i]) + " and is " + Block.stateById(now[i]));
		}
		if (n > 6) wrong.add(n + " blocks in all");
		if (!((net.minecraft.world.Container) s.overworld().getBlockEntity(here.offset(7, 0, 7))).getItem(3).is(Items.EMERALD)) wrong.add("the chest lost its emeralds");
		Map<String, String> after = people(s);
		people.forEach((k, v) -> {
			if (!v.equals(after.get(k))) wrong.add(k + ": " + v + " became " + after.get(k));
		});
		for (var level : s.getAllLevels()) for (Entity e : level.getAllEntities()) if (!(e instanceof ServerPlayer)) wrong.add("left behind: " + e.getType().toShortString() + " " + e.getPlainTextName() + " at " + e.blockPosition().subtract(here).toShortString());
		if (!wrong.isEmpty()) throw new AssertionError(what + " left something: " + wrong.stream().limit(14).toList() + "\nSettings: " + Peek.unusual(settings));
		Matchpoint.LOGGER.info("PASS: everything is as it was after {}", what);
	}
}
