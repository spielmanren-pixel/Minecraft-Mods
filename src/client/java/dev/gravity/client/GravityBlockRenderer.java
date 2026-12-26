package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.gravity.GravityBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The block itself, tumbling, with a streak of light behind it when it moves fast. */
public class GravityBlockRenderer extends EntityRenderer<GravityBlock, GravityBlockRenderer.State> {
	private static final int[] HEAT_COLORS = {0, 0xFFE15A, 0xFFA02E, 0xFF5A2E, 0xFF3BD0};

	private static final Vec3[] NONE = {};

	public GravityBlockRenderer(final EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.45F;
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.block.blockState.getRenderShape() == RenderShape.MODEL) {
			poseStack.pushPose();
			if (state.stretch > 1.01F) {
				// Longer along the flight path and slimmer across it, whichever way the block is tumbling.
				Quaternionf along = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float)state.direction.x, (float)state.direction.y, (float)state.direction.z);
				float slim = 1.0F / (float)Math.sqrt(state.stretch);
				poseStack.rotate(along);
				poseStack.scale(slim, state.stretch, slim);
				poseStack.rotate(along.conjugate());
			}

			poseStack.rotate(state.rotation);
			poseStack.scale(state.scale, state.scale, state.scale);
			poseStack.translate(-0.5, -0.5, -0.5);
			collector.submitMovingBlock(poseStack, state.block, state.outlineColor);
			poseStack.popPose();
		}

		if (state.trail.length > 1) {
			Vec3 eye = camera.pos.subtract(state.x, state.y, state.z);
			Vec3[] trail = state.trail;
			int color = state.trailColor;
			float strength = state.heat > 0 ? 0.85F : 0.45F;
			collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
				Glow glow = new Glow(pose, buffer);
				for (int i = 1; i < trail.length; i++) {
					float near = 1.0F - (float)(i - 1) / (trail.length - 1);
					float far = 1.0F - (float)i / (trail.length - 1);
					if (state.riding) {
						// Two thin lines off the edges, like wingtips.
						for (int side = -1; side <= 1; side += 2) {
							Vec3 a = trail[i - 1].add(state.wake[i - 1].scale(side));
							Vec3 b = trail[i].add(state.wake[i].scale(side));
							glow.ribbon(a, b, eye, 0.13 * near, 0.13 * far, Glow.color(color, strength * near), Glow.color(color, strength * far));
							glow.ribbon(a, b, eye, 0.035, 0.035, Glow.color(0xFFFFFF, strength * near), Glow.color(0xFFFFFF, strength * far));
						}

						continue;
					}

					glow.ribbon(trail[i - 1], trail[i], eye, 0.11 * near, 0.11 * far, Glow.color(0xFFFFFF, strength * near * near), Glow.color(0xFFFFFF, strength * far * far));
					glow.ribbon(trail[i - 1], trail[i], eye, 0.42 * near, 0.42 * far, Glow.color(color, strength * near), Glow.color(color, strength * far));
				}
			});
		}

		super.submit(state, poseStack, collector, camera);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(final GravityBlock entity, final State state, final float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		BlockVisual visual = BlockVisual.of(entity);
		visual.update(entity, partialTicks);
		state.x = visual.position.x + visual.jitter.x;
		state.y = visual.position.y;
		state.z = visual.position.z + visual.jitter.z;
		state.rotation.set(visual.rotation);
		state.scale = visual.scale;
		state.stretch = visual.stretch;
		state.direction = visual.direction;
		state.heat = Math.min(entity.heat(), HEAT_COLORS.length - 1);
		state.trailColor = state.heat > 0 ? HEAT_COLORS[state.heat] : entity.power().color();
		state.riding = entity.mode() == GravityBlock.Mode.BOARD;
		int dots = visual.trail.size();
		if (state.trail.length != dots) {
			state.trail = dots == 0 ? NONE : new Vec3[dots];
			state.wake = dots == 0 ? NONE : new Vec3[dots];
		}

		int dot = 0;
		for (BlockVisual.Dot at : visual.trail) {
			state.trail[dot] = at.position().subtract(visual.position);
			state.wake[dot++] = state.riding ? at.side().scale(0.46) : Vec3.ZERO;
		}

		BlockPos pos = BlockPos.containing(visual.position);
		state.block.randomSeedPos = BlockPos.ZERO;
		state.block.blockPos = pos;
		state.block.blockState = entity.getBlockState();
		if (entity.level() instanceof ClientLevel level) {
			if (visual.biome == null || !pos.closerThan(visual.biomeAt, 12.0)) {
				visual.biome = level.getBiome(pos);
				visual.biomeAt = pos;
			}

			// Passing through the ground it would turn pitch black, so it takes its light from above.
			for (int up = 0; up < 4 && level.getBlockState(state.block.blockPos).isSolidRender(); up++) {
				state.block.blockPos = state.block.blockPos.above();
			}

			state.block.biome = visual.biome;
			state.block.cardinalLighting = level.cardinalLighting();
			state.block.lightEngine = level.getLightEngine();
		}
	}

	@Override
	protected boolean affectedByCulling(final GravityBlock entity) {
		// The entity lags behind what is drawn, so its box is no guide to what is on screen.
		return entity.mode() == GravityBlock.Mode.DEBRIS;
	}

	public static class State extends EntityRenderState {
		private final MovingBlockRenderState block = new MovingBlockRenderState();
		private final Quaternionf rotation = new Quaternionf();
		private Vec3[] trail = NONE;
		private int trailColor;
		private Vec3[] wake = NONE;
		private boolean riding;
		private int heat;
		private float scale = 1.0F;
		private float stretch = 1.0F;
		private Vec3 direction = new Vec3(0.0, 1.0, 0.0);
	}
}
