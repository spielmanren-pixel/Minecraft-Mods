package dev.matchpoint;

import java.util.concurrent.ForkJoinPool;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.Util;

/** Only on the try-out branch: says when a map is there, and when its light is. */
public final class ProbeServer {
	private static MapBuilder was;
	private static Phase phase;
	private static long placed, begun;
	private static long before;
	public static volatile long worst;
	public static volatile int[] middle;

	public static void say(String text) {
		Matchpoint.LOGGER.info("PROBE {}", text);
	}

	private static net.minecraft.server.MinecraftServer server;

	/** One of the owner's powers for testing. */
	public static void act(String what) {
		server.execute(() -> Matchpoint.game().testing.act(server.getPlayerList().getPlayers().getFirst(), what, ""));
	}

	public static void walk(String part, int first) {
		server.execute(() -> {
			var p = server.getPlayerList().getPlayers().getFirst();
			Matchpoint.game().testing.walk.start(p, part);
			if (first > 0) Matchpoint.game().testing.walk.go(p, Matchpoint.game().testing.walk.at() + first);
		});
	}

	public static void die() {
		server.execute(() -> {
			var p = server.getPlayerList().getPlayers().getFirst();
			p.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
		});
	}

	public static boolean early() {
		return Matchpoint.game() != null && Matchpoint.game().builtEarly() != null;
	}

	public static void start() {
		if (System.getenv("PROBE") == null) return;
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			ProbeServer.server = server;
			long now = System.nanoTime();
			if (before != 0) worst = Math.max(worst, now - before);
			before = now;
			Game game = Matchpoint.game();
			if (game == null) return;
			if (game.phase() != phase) {
				phase = game.phase();
				say("SERVER phase " + phase + " map " + game.settings.map);
			}
			if (game.builder != null && was == null) {
				begun = now;
				say("SERVER begins to build at " + game.builder.center.toShortString());
			}
			if (game.builder != null) middle = new int[] {game.builder.center.getX(), game.builder.center.getY(), game.builder.center.getZ(), game.builder.radius};
			if (game.builder == null && was != null) {
				placed = now;
				ServerLevel level = game.arenaLevel();
				BlockPos c = was.center;
				say("SERVER map placed after " + (now - begun) / 1_000_000 + " ms, " + (was.blocks() == null ? 0 : was.blocks().length) + " blocks");
				ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
				int r = (was.radius >> 4) + 2;
				for (int[] at : new int[][] {{0, 0}, {r / 2, 0}, {r, 0}, {0, -r}}) {
					String name = at[0] + "," + at[1];
					light.waitForPendingTasks((c.getX() >> 4) + at[0], (c.getZ() >> 4) + at[1]).whenComplete((a, b) -> say("SERVER light of chunk " + name + " done " + (System.nanoTime() - now) / 1_000_000 + " ms after the map"));
				}
			}
			was = game.builder;
		});
	}

	public static String pools() {
		String text = "";
		if (Util.backgroundExecutor().service() instanceof ForkJoinPool pool) text = "bg " + pool.getActiveThreadCount() + "/" + pool.getParallelism() + "+" + (pool.getQueuedSubmissionCount() + pool.getQueuedTaskCount());
		ForkJoinPool common = ForkJoinPool.commonPool();
		return text + " common " + common.getActiveThreadCount() + "/" + common.getParallelism() + "+" + (common.getQueuedSubmissionCount() + common.getQueuedTaskCount());
	}

	private ProbeServer() {
	}
}
