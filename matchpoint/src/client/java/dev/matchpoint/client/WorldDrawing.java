package dev.matchpoint.client;

import com.google.common.util.concurrent.ThreadFactoryBuilder;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.TracingExecutor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * The threads that draw the world, and whether it's drawn.
 *
 * <p>In your own world the game lets drawing wait in the same line as making new land. Whoever was put on a map far away
 * stood in nothing until all the land around it was made, and then everything was there at once. So drawing has its own
 * threads here, and what's in sight is worked out by one that never has anything else to do.
 */
public final class WorldDrawing {
	private static final TracingExecutor PIECES = threads("Matchpoint drawing", Math.clamp(Runtime.getRuntime().availableProcessors() - 2, 2, 8)), SIGHT = threads("Matchpoint sight", 1);
	/** Everything this close has to be there before a place counts as drawn. */
	private static final int CLOSE = 80, EDGE = 32;
	/** Whether another mod draws the world its own way. The game's own list of what's drawn stays empty then. */
	static final boolean ELSEWHERE = Stream.of("sodium", "vulkanmod").anyMatch(FabricLoader.getInstance()::isModLoaded);
	/** Since when that mod says that it's done. It has to say so for a moment, because it also does before it begins. */
	private static double ready = -1;
	/** Some of the land that came still has no light, so the game doesn't draw it yet. */
	public static boolean dark;
	/** How many pieces were in sight, since when it's no more than that, and since when everything seems to be there. */
	private static int most = -1;
	private static double same = -1, first = -1;

	private static TracingExecutor threads(String name, int count) {
		ThreadPoolExecutor pool = new ThreadPoolExecutor(count, count, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), new ThreadFactoryBuilder().setNameFormat(name + " %d").setDaemon(true).build());
		pool.allowCoreThreadTimeOut(true);
		return new TracingExecutor(pool);
	}

	public static TracingExecutor pieces() {
		return PIECES;
	}

	public static TracingExecutor sight() {
		return SIGHT;
	}

	/** Pieces of a map don't fade in one by one. The land far below and all around it does. */
	public static boolean atOnce(BlockPos piece) {
		return MatchpointClient.on() && Minecraft.getInstance().getCameraEntity() != null && near(piece, Minecraft.getInstance().getCameraEntity().getEyePosition(), CLOSE);
	}

	private static boolean near(BlockPos piece, Vec3 eye, int close) {
		return Math.abs(piece.getX() + 8 - eye.x) < close && Math.abs(piece.getZ() + 8 - eye.z) < close && Math.abs(piece.getY() + 8 - eye.y) < close;
	}

	/** Forgets what it knew about the last place. */
	static void elsewhere() {
		ready = same = first = -1;
		most = -1;
	}

	/**
	 * Everything is drawn, and nothing more has come into sight for a moment. Right after a jump the game only knows the
	 * first few pieces, and has drawn all of those long before it finds the rest.
	 */
	static boolean settled(Minecraft client) {
		double now = Motion.now();
		if (!nearly(client)) {
			same = first = -1;
			most = -1;
			return false;
		}
		if (first < 0) first = now;
		int seen = client.levelRenderer.visibleSections().size();
		if (seen > most + most / 50) {
			most = seen;
			same = now;
		}
		return now - same > 0.15 || now - first > 0.8;
	}

	/** Whether all but the last few pieces are drawn. While a camera moves there's always one more that isn't, and nobody misses it. */
	private static boolean nearly(Minecraft client) {
		if (ELSEWHERE) return done(client);
		if (client.level == null || client.getCameraEntity() == null || client.levelRenderer.viewArea() == null || dark) return false;
		Vec3 eye = client.getCameraEntity().getEyePosition();
		int close = close(client), all = 0, empty = 0;
		if (!here(client, eye, close)) return false;
		boolean something = false;
		for (RenderSection piece : client.levelRenderer.visibleSections()) {
			if (!near(piece.getRenderOrigin(), eye, close)) continue;
			all++;
			if (piece.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) empty++;
			else something |= piece.getSectionMesh().hasRenderableLayers();
		}
		return something && empty * 40 <= all;
	}

	/** How much of the land around the camera is there, from 0 to 1. */
	static float came(Minecraft client) {
		if (client.level == null || client.getCameraEntity() == null) return 0;
		int cx = (int) Math.floor(client.getCameraEntity().getX()) >> 4, cz = (int) Math.floor(client.getCameraEntity().getZ()) >> 4, far = CLOSE >> 4, all = 0, has = 0;
		for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
			all++;
			if (client.level.getChunkSource().hasChunk(cx + x, cz + z)) has++;
		}
		return (float) has / all;
	}

	/** Whether everything around the camera is there, came with its light and is drawn. */
	static boolean done(Minecraft client) {
		LevelRenderer world = client.levelRenderer;
		if (client.level == null || client.getCameraEntity() == null) return false;
		Vec3 eye = client.getCameraEntity().getEyePosition();
		int close = close(client);
		if (ELSEWHERE) {
			if (!here(client, eye, close) || !world.hasRenderedAllSections()) ready = -1;
			else if (ready < 0) ready = Motion.now();
			return ready >= 0 && Motion.now() - ready > 0.15;
		}
		if (world.viewArea() == null || dark || !here(client, eye, close)) return false;
		// What the game would show there if it only had it.
		for (long at : world.sectionOcclusionGraph().expectedChunks()) {
			if (Math.abs((ChunkPos.getX(at) << 4) + 8 - eye.x) < close && Math.abs((ChunkPos.getZ(at) << 4) + 8 - eye.z) < close) return false;
		}
		// Right after a jump the game still has what was in sight before, and none of that is near.
		boolean something = false;
		for (RenderSection piece : world.visibleSections()) {
			BlockPos at = piece.getRenderOrigin();
			if (!near(at, eye, close)) continue;
			if (piece.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) return false;
			something |= piece.getSectionMesh().hasRenderableLayers();
		}
		return something;
	}

	/** Whether anything is being drawn right now, or waits for its light. A slow computer needs its time, and that's no mistake. */
	static boolean draws(Minecraft client) {
		var pieces = client.levelRenderer.sectionRenderDispatcher();
		return ELSEWHERE || dark || pieces == null || pieces.getCompileQueueSize() > 0;
	}

	/** Whether there's land right where the camera is. */
	static boolean stands(Minecraft client) {
		return here(client, client.getCameraEntity().getEyePosition(), Math.min(EDGE, close(client)));
	}

	/** Whoever sees only a few chunks far doesn't get the others at all. */
	private static int close(Minecraft client) {
		return Math.clamp(client.options.getEffectiveRenderDistance() * 16 - EDGE, EDGE, CLOSE);
	}

	/** Whether the land around the camera came at all. */
	private static boolean here(Minecraft client, Vec3 eye, int close) {
		for (int x = (int) Math.floor(eye.x - close) >> 4; x <= (int) Math.floor(eye.x + close) >> 4; x++) {
			for (int z = (int) Math.floor(eye.z - close) >> 4; z <= (int) Math.floor(eye.z + close) >> 4; z++) {
				if (!client.level.getChunkSource().hasChunk(x, z)) return false;
			}
		}
		return true;
	}

	private WorldDrawing() {
	}
}
