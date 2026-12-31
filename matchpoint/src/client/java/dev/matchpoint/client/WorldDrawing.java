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
		return MatchpointClient.state.phase != dev.matchpoint.Phase.IDLE && Minecraft.getInstance().getCameraEntity() != null && near(piece, Minecraft.getInstance().getCameraEntity().getEyePosition(), CLOSE);
	}

	private static boolean near(BlockPos piece, Vec3 eye, int close) {
		return Math.abs(piece.getX() + 8 - eye.x) < close && Math.abs(piece.getZ() + 8 - eye.z) < close && Math.abs(piece.getY() + 8 - eye.y) < close;
	}

	/** Whether everything around the camera is there, came with its light and is drawn. */
	static boolean done(Minecraft client) {
		LevelRenderer world = client.levelRenderer;
		if (client.level == null || client.getCameraEntity() == null) return false;
		Vec3 eye = client.getCameraEntity().getEyePosition();
		// Whoever sees only a few chunks far doesn't get the others at all.
		int close = Math.clamp(client.options.getEffectiveRenderDistance() * 16 - EDGE, EDGE, CLOSE);
		if (ELSEWHERE) {
			if (!here(client, eye, close) || !world.hasRenderedAllSections()) ready = -1;
			else if (ready < 0) ready = Motion.now();
			return ready >= 0 && Motion.now() - ready > 0.15;
		}
		if (world.viewArea() == null) return false;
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
