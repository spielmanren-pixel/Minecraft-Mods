package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.gravity.Slam;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The ground reacting: a wave of real blocks heaving up as a shockwave passes, and chunks thrown into the air. The server hurts whoever the wave passes under. */
final class Ground {
	private static final int MAX_WAVES = 3;
	private static final int MAX_RAISED = 72;
	private static final int MAX_CHUNKS = 36;
	private static final double CHUNK_SECONDS = 1.0;
	private static final double GRAVITY = 17.0;
	private static final List<Wave> WAVES = new ArrayList<>();
	private static final List<Chunk> CHUNKS = new ArrayList<>();
	private static final List<Morsel> MORSELS = new ArrayList<>();
	private static final int MAX_MORSELS = 20;
	private static final double MORSEL_SECONDS = 1.1;
	private static long lastMorsel;
	private static final RandomSource RANDOM = RandomSource.create();

	private Ground() {
	}

	private record Tile(BlockPos pos, MovingBlockRenderState block, double distance) {
	}

	private record Wave(List<Tile> tiles, double radius, long start) {
		private double seconds() {
			return Slam.seconds(this.radius);
		}
	}

	private record Chunk(MovingBlockRenderState block, Vec3 from, Vec3 velocity, Vec3 axis, float spin, float size, long start) {
	}

	/** On its way into a black hole. */
	private record Morsel(MovingBlockRenderState block, Vec3 from, Vec3 hole, float size, long start) {
	}

	/** Scraps of whatever is around a black hole, streaming into it. */
	static void feed(final ClientLevel level, final Vec3 hole, final double reach, final long now) {
		if (now - lastMorsel < 54_000_000L || MORSELS.size() >= MAX_MORSELS) {
			return;
		}

		lastMorsel = now;
		Vec3 way = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian() - 0.8, RANDOM.nextGaussian()).normalize();
		for (double far = 2.0; far < reach; far++) {
			Vec3 at = hole.add(way.scale(far));
			BlockPos pos = BlockPos.containing(at);
			BlockState state = level.getBlockState(pos);
			if (state.getRenderShape() == RenderShape.MODEL) {
				MORSELS.add(new Morsel(state(level, state, BlockPos.containing(hole.add(way.scale(far - 1.0))), level.getBiome(pos)), at, hole, 0.18F + RANDOM.nextFloat() * 0.38F, now));
				return;
			}
		}
	}

	static void clear() {
		MORSELS.clear();
		WAVES.clear();
		CHUNKS.clear();
	}

	static boolean isQuiet() {
		return WAVES.isEmpty() && CHUNKS.isEmpty() && MORSELS.isEmpty();
	}

	/** Returns whether there was any ground there to shake. */
	static boolean shake(final ClientLevel level, final Vec3 at, final float size) {
		double radius = Slam.radius(size);
		int reach = (int)Math.ceil(radius);
		BlockPos middle = BlockPos.containing(at.x, at.y - 0.5, at.z);
		if (surface(level, middle) == null) {
			return false;
		}

		if (size < 2.4F) {
			return true;
		}

		List<Tile> tiles = new ArrayList<>();
		// Looking up the biome is slow, and one for the whole patch will do.
		Holder<Biome> biome = level.getBiome(middle);
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double distance = Math.sqrt(x * x + z * z);
				BlockPos top = distance > radius ? null : surface(level, middle.offset(x, 0, z));
				if (top != null) {
					tiles.add(new Tile(top, state(level, level.getBlockState(top), top.above(), biome), distance));
				}
			}
		}

		if (WAVES.size() >= MAX_WAVES) {
			WAVES.removeFirst();
		}

		long now = System.nanoTime();
		WAVES.add(new Wave(tiles, radius, now));
		List<Tile> close = tiles.stream().filter(t -> t.distance < radius * 0.5).toList();
		int count = Math.min(14, 4 + (int)(size * 1.2F));
		for (int i = 0; i < count && !close.isEmpty(); i++) {
			Tile tile = close.get(RANDOM.nextInt(close.size()));
			double angle = Math.PI * 2.0 * (i + RANDOM.nextDouble()) / count;
			double out = 1.5 + RANDOM.nextDouble() * size * 0.7;
			if (CHUNKS.size() >= MAX_CHUNKS) {
				CHUNKS.removeFirst();
			}

			CHUNKS.add(new Chunk(
				tile.block, Vec3.atCenterOf(tile.pos).add(0.0, 0.5, 0.0), new Vec3(Math.cos(angle) * out, 5.0 + RANDOM.nextDouble() * (2.0 + size * 0.55), Math.sin(angle) * out),
				new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize(), 5.0F + RANDOM.nextFloat() * 9.0F, 0.14F + RANDOM.nextFloat() * 0.2F, now
			));
		}

		return true;
	}

	/** The top block of a column near this height, if it is a plain cube with nothing on it. */
	private static BlockPos surface(final ClientLevel level, final BlockPos near) {
		for (int dy = 1; dy >= -1; dy--) {
			BlockPos pos = near.above(dy);
			BlockState state = level.getBlockState(pos);
			if (state.getRenderShape() == RenderShape.MODEL && state.isCollisionShapeFullBlock(level, pos) && !level.getBlockState(pos.above()).isCollisionShapeFullBlock(level, pos.above())) {
				return pos;
			}
		}

		return null;
	}

	static void render(final PoseStack pose, final SubmitNodeCollector collector, final Vec3 eye, final Vec3 look, final long now) {
		WAVES.removeIf(wave -> (now - wave.start) / 1.0E9 > wave.seconds());
		CHUNKS.removeIf(chunk -> (now - chunk.start) / 1.0E9 > CHUNK_SECONDS);
		renderMorsels(pose, collector, eye, look, now);
		LocalPlayer player = Minecraft.getInstance().player;
		int raised = 0;
		for (Wave wave : WAVES) {
			double progress = (now - wave.start) / 1.0E9 / wave.seconds();
			double crest = Slam.crest(wave.radius, progress);
			double height = 0.62 * (1.0 - progress * 0.75);
			for (Tile tile : wave.tiles) {
				double off = Math.abs(tile.distance - crest) / Slam.WIDTH;
				if (off >= 1.0 || raised >= MAX_RAISED || isBehind(tile.pos.getX() + 0.5 - eye.x, tile.pos.getY() + 0.5 - eye.y, tile.pos.getZ() + 0.5 - eye.z, look)) {
					continue;
				}

				double lift = height * Math.cos(off * Math.PI / 2.0);
				if (player != null) {
					// Never up around your own feet, or it looks like you are sinking into the ground.
					double beside = Math.max(Math.abs(tile.pos.getX() + 0.5 - player.getX()), Math.abs(tile.pos.getZ() + 0.5 - player.getZ()));
					lift *= Math.clamp((beside - 1.0) / 2.0, 0.0, 1.0);
					if (lift < 0.02) {
						continue;
					}
				}

				raised++;
				pose.pushPose();
				pose.translate(tile.pos.getX() - eye.x + 0.5, tile.pos.getY() - eye.y + 0.5 + lift, tile.pos.getZ() - eye.z + 0.5);
				// A hair smaller than its neighbours, or the sides would flicker.
				pose.scale(0.995F, 0.995F, 0.995F);
				pose.translate(-0.5, -0.5, -0.5);
				collector.submitMovingBlock(pose, tile.block, 0);
				pose.popPose();
			}
		}

		for (Chunk chunk : CHUNKS) {
			double time = (now - chunk.start) / 1.0E9;
			float shrink = chunk.size * (float)Math.min(1.0, (CHUNK_SECONDS - time) * 4.0);
			pose.pushPose();
			pose.translate(chunk.from.x + chunk.velocity.x * time - eye.x, chunk.from.y + chunk.velocity.y * time - GRAVITY * 0.5 * time * time - eye.y, chunk.from.z + chunk.velocity.z * time - eye.z);
			pose.rotate(new Quaternionf().rotationAxis(chunk.spin * (float)time, (float)chunk.axis.x, (float)chunk.axis.y, (float)chunk.axis.z));
			pose.scale(shrink, shrink, shrink);
			pose.translate(-0.5, -0.5, -0.5);
			collector.submitMovingBlock(pose, chunk.block, 0);
			pose.popPose();
		}
	}

	private static void renderMorsels(final PoseStack pose, final SubmitNodeCollector collector, final Vec3 eye, final Vec3 look, final long now) {
		MORSELS.removeIf(morsel -> (now - morsel.start) / 1.0E9 > MORSEL_SECONDS);
		for (Morsel morsel : MORSELS) {
			double time = (now - morsel.start) / 1.0E9 / MORSEL_SECONDS;
			// Slow to come loose, then faster and faster around and in.
			double in = time * time;
			Vec3 out = morsel.from.subtract(morsel.hole).scale(1.0 - in);
			Vec3 at = morsel.hole.add(out.yRot((float)(in * 3.6))).subtract(eye);
			if (isBehind(at.x, at.y, at.z, look)) {
				continue;
			}

			float size = morsel.size * (float)Math.min(1.0, (1.0 - in) * 2.5);
			pose.pushPose();
			pose.translate(at.x, at.y, at.z);
			pose.rotate(new Quaternionf().rotationXYZ((float)time * 7.0F, (float)time * 9.0F, 0.0F));
			pose.scale(size, size * (1.0F + (float)in * 1.6F), size);
			pose.translate(-0.5, -0.5, -0.5);
			collector.submitMovingBlock(pose, morsel.block, 0);
			pose.popPose();
		}
	}

	private static boolean isBehind(final double x, final double y, final double z, final Vec3 look) {
		return x * look.x + y * look.y + z * look.z < -1.5;
	}

	private static MovingBlockRenderState state(final ClientLevel level, final BlockState block, final BlockPos light, final Holder<Biome> biome) {
		MovingBlockRenderState state = new MovingBlockRenderState();
		state.randomSeedPos = BlockPos.ZERO;
		state.blockPos = light;
		state.blockState = block;
		state.biome = biome;
		state.cardinalLighting = level.cardinalLighting();
		state.lightEngine = level.getLightEngine();
		return state;
	}
}
