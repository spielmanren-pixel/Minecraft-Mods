package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The ground reacting: a wave of real blocks heaving up as a shockwave passes, and chunks thrown into the air. For show only. */
final class Ground {
	private static final int MAX_WAVES = 3;
	private static final int MAX_RAISED = 56;
	private static final int MAX_CHUNKS = 36;
	private static final double WAVE_WIDTH = 1.15;
	private static final double MAX_RADIUS = 8.5;
	private static final double CHUNK_SECONDS = 1.0;
	private static final double GRAVITY = 17.0;
	private static final List<Wave> WAVES = new ArrayList<>();
	private static final List<Chunk> CHUNKS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private Ground() {
	}

	private record Tile(BlockPos pos, BlockState state, double distance) {
	}

	private record Wave(List<Tile> tiles, double radius, long start) {
		private double seconds() {
			return 0.28 + this.radius * 0.035;
		}
	}

	private record Chunk(BlockState state, BlockPos light, Vec3 from, Vec3 velocity, Vec3 axis, float spin, float size, long start) {
	}

	static void clear() {
		WAVES.clear();
		CHUNKS.clear();
	}

	static boolean isQuiet() {
		return WAVES.isEmpty() && CHUNKS.isEmpty();
	}

	/** Returns whether there was any ground there to shake. */
	static boolean shake(final ClientLevel level, final Vec3 at, final float size) {
		double radius = Math.min(MAX_RADIUS, size * 1.05);
		int reach = (int)Math.ceil(radius);
		BlockPos middle = BlockPos.containing(at.x, at.y - 0.5, at.z);
		if (surface(level, middle) == null) {
			return false;
		}

		if (size < 2.4F) {
			return true;
		}

		List<Tile> tiles = new ArrayList<>();
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double distance = Math.sqrt(x * x + z * z);
				BlockPos top = distance > radius ? null : surface(level, middle.offset(x, 0, z));
				if (top != null) {
					tiles.add(new Tile(top, level.getBlockState(top), distance));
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
				tile.state, tile.pos.above(), Vec3.atCenterOf(tile.pos).add(0.0, 0.5, 0.0), new Vec3(Math.cos(angle) * out, 5.0 + RANDOM.nextDouble() * (2.0 + size * 0.55), Math.sin(angle) * out),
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

	static void render(final PoseStack pose, final SubmitNodeCollector collector, final ClientLevel level, final Vec3 eye, final long now) {
		WAVES.removeIf(wave -> (now - wave.start) / 1.0E9 > wave.seconds());
		CHUNKS.removeIf(chunk -> (now - chunk.start) / 1.0E9 > CHUNK_SECONDS);
		int raised = 0;
		for (Wave wave : WAVES) {
			double progress = (now - wave.start) / 1.0E9 / wave.seconds();
			double eased = 1.0 - (1.0 - progress) * (1.0 - progress);
			double crest = eased * (wave.radius + WAVE_WIDTH) - WAVE_WIDTH * 0.4;
			double height = 0.62 * (1.0 - progress * 0.75);
			for (Tile tile : wave.tiles) {
				double off = Math.abs(tile.distance - crest) / WAVE_WIDTH;
				if (off >= 1.0 || raised >= MAX_RAISED) {
					continue;
				}

				double lift = height * Math.cos(off * Math.PI / 2.0);
				raised++;
				pose.pushPose();
				pose.translate(tile.pos.getX() - eye.x + 0.5, tile.pos.getY() - eye.y + 0.5 + lift, tile.pos.getZ() - eye.z + 0.5);
				// A hair smaller than its neighbours, or the sides would flicker.
				pose.scale(0.995F, 0.995F, 0.995F);
				pose.translate(-0.5, -0.5, -0.5);
				collector.submitMovingBlock(pose, state(level, tile.state, tile.pos.above()), 0);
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
			collector.submitMovingBlock(pose, state(level, chunk.state, chunk.light), 0);
			pose.popPose();
		}
	}

	private static MovingBlockRenderState state(final ClientLevel level, final BlockState block, final BlockPos light) {
		MovingBlockRenderState state = new MovingBlockRenderState();
		state.randomSeedPos = BlockPos.ZERO;
		state.blockPos = light;
		state.blockState = block;
		state.biome = level.getBiome(light);
		state.cardinalLighting = level.cardinalLighting();
		state.lightEngine = level.getLightEngine();
		return state;
	}
}
