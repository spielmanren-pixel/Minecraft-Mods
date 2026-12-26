package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.gravity.Gravity;
import dev.gravity.Singularity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A black disc, a halo of bent light around it, a tilted accretion disc, jets, lightning, and a shadow that dims the sky behind. */
public class SingularityRenderer extends EntityRenderer<Singularity, SingularityRenderer.State> {
	private static final RenderType CORE = RenderTypes.entityCutout(Gravity.id("textures/entity/singularity.png"));
	private static final int SEGMENTS = 56;
	private static final int BANDS = 5;
	private static final double CORE_RADIUS = 0.85;
	private static final int HOT = 0xFFF1D0;
	private static final int WARM = 0xFF9A3C;
	private static final int COLD = 0x7A2BFF;
	private static final int[] DISC = disc();
	/** The disc never changes shape, only colours, so its corners are worked out once. */
	private static final Vec3 U = new Vec3(1.0, 0.18, 0.0).normalize();
	private static final Vec3 V = new Vec3(-0.08, 0.32, 1.0).normalize();
	private static final Vec3[][] CORNERS = corners();

	public SingularityRenderer(final EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.size <= 0.01F) {
			return;
		}

		poseStack.pushPose();
		poseStack.scale(state.size, state.size, state.size);
		poseStack.pushPose();
		poseStack.rotate(camera.orientation);
		// From inside there is no black disc in your face and no shadow over everything: you are in the eye of it.
		float outside = Math.clamp(((float)state.eye.length() - 1.1F) / 1.5F, 0.0F, 1.0F);
		if (outside > 0.0F) {
			collector.submitCustomGeometry(poseStack, CORE, (pose, buffer) -> {
				corner(buffer, pose, -outside, -outside, 0.0F, 1.0F);
				corner(buffer, pose, outside, -outside, 1.0F, 1.0F);
				corner(buffer, pose, outside, outside, 1.0F, 0.0F);
				corner(buffer, pose, -outside, outside, 0.0F, 0.0F);
			});
		}

		// Additive light needs something dark behind it, drawn first, or by day it would only be white on white.
		collector.order(-1).submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			Glow shade = new Glow(pose, buffer);
			Vec3 x = new Vec3(1.0, 0.0, 0.0);
			Vec3 y = new Vec3(0.0, 1.0, 0.0);
			Vec3 behind = new Vec3(0.0, 0.0, -0.6);
			shade.ring(behind, x, y, 0.0, 1.7, Glow.color(0x0A0416, 0.92F * outside), Glow.color(0x12062A, 0.8F * outside), 48);
			shade.ring(behind, x, y, 1.7, 3.9, Glow.color(0x12062A, 0.8F * outside), Glow.color(0x1A0A3C, 0.0F), 48);
		});
		float flicker = 0.9F + 0.1F * Mth.sin(state.age * 0.9F);
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			Vec3 x = new Vec3(1.0, 0.0, 0.0);
			Vec3 y = new Vec3(0.0, 1.0, 0.0);
			glow.ring(new Vec3(0.0, 0.0, 0.02), x, y, CORE_RADIUS * 0.94 * outside, CORE_RADIUS * 1.06 * outside, Glow.color(HOT, flicker * outside), Glow.color(HOT, flicker * outside), 48);
			glow.ring(new Vec3(0.0, 0.0, 0.01), x, y, CORE_RADIUS * 1.06 * outside, CORE_RADIUS * 1.75 * outside, Glow.color(WARM, 0.75F * flicker * outside), Glow.color(COLD, 0.0F), 48);
			// Streaks of light spiralling in.
			for (int i = 0; i < 26; i++) {
				double along = (state.age * 0.028 + i * 0.381) % 1.0;
				double far = 3.6 - along * 2.75;
				double angle = i * 2.399 + 5.0 / far + state.age * 0.03;
				Vec3 head = new Vec3(Math.cos(angle) * far, Math.sin(angle) * far, 0.03);
				Vec3 tail = new Vec3(Math.cos(angle - 0.32) * (far + 0.3), Math.sin(angle - 0.32) * (far + 0.3), 0.03);
				float bright = (float)Math.sin(along * Math.PI) * 0.8F * outside;
				glow.ribbon(head, tail, new Vec3(0.0, 0.0, 9.0), 0.035, 0.0, Glow.color(HOT, bright), Glow.color(i % 3 == 0 ? COLD : WARM, 0.0F));
			}

			// Lightning crawling off the edge, a new shape every few ticks.
			for (int bolt = 0; bolt < 4; bolt++) {
				long seed = (long)(state.age / 3.0F + bolt * 0.7F) * 31L + bolt * 977L;
				double angle = Effects.noise(seed) * Math.PI;
				double far = CORE_RADIUS;
				Vec3 last = new Vec3(Math.cos(angle) * far, Math.sin(angle) * far, 0.05);
				for (int step = 1; step <= 5; step++) {
					angle += Effects.noise(seed + step) * 0.35;
					far += 0.3 + Effects.noise(seed + step + 50) * 0.12;
					Vec3 next = new Vec3(Math.cos(angle) * far, Math.sin(angle) * far, 0.05);
					float dim = 1.0F - step / 5.0F;
					glow.ribbon(last, next, new Vec3(0.0, 0.0, 9.0), 0.05 * (dim + 0.2), 0.05 * dim, Glow.color(0xD9B8FF, (dim + 0.2F) * outside), Glow.color(0xB06BFF, dim * outside));
					last = next;
				}
			}
		});
		poseStack.popPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			Vec3 pole = V.cross(U).normalize();
			for (int side = -1; side <= 1; side += 2) {
				for (int step = 0; step < 6; step++) {
					double near = 0.4 + step * 1.25;
					float dim = step == 0 ? 0.0F : (1.0F - step / 6.0F) * outside;
					float next = (1.0F - (step + 1) / 6.0F) * outside;
					double pulse = 1.0 + 0.3 * Math.sin(state.age * 0.8 - step * 1.4);
					Vec3 from = pole.scale(near * side);
					Vec3 to = pole.scale((near + 1.25) * side);
					glow.ribbon(from, to, state.eye, 0.32 * pulse, 0.32 * pulse, Glow.color(0x7A3BFF, 0.7F * dim), Glow.color(0x7A3BFF, 0.7F * next));
					// A little nearer than the glow around it, or the two fight over the same pixels.
					Vec3 nearer = state.eye.subtract(from).normalize().scale(0.12);
					glow.ribbon(from.add(nearer), to.add(nearer), state.eye, 0.09, 0.09, Glow.color(0xFFFFFF, 0.9F * dim), Glow.color(0xFFFFFF, 0.9F * next));
				}
			}

			for (int band = 0; band < BANDS; band++) {
				// Inner bands turn faster, like the real thing.
				double turn = state.age * (0.34 - band * 0.045);
				int near = heat(band, -turn);
				int far = heat(band + 1, -turn);
				for (int i = 0; i < SEGMENTS; i++) {
					double angle = Math.PI * 2.0 * (i + 1) / SEGMENTS - turn;
					int nextNear = heat(band, angle);
					int nextFar = heat(band + 1, angle);
					glow.quad(CORNERS[band][i], near, CORNERS[band + 1][i], far, CORNERS[band + 1][i + 1], nextFar, CORNERS[band][i + 1], nextNear);
					near = nextNear;
					far = nextFar;
				}
			}
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	private static Vec3[][] corners() {
		Vec3[][] corners = new Vec3[BANDS + 1][SEGMENTS + 1];
		for (int band = 0; band <= BANDS; band++) {
			for (int i = 0; i <= SEGMENTS; i++) {
				double angle = Math.PI * 2.0 * i / SEGMENTS;
				corners[band][i] = U.scale(Math.cos(angle)).add(V.scale(Math.sin(angle))).scale(1.15 + band * 0.42);
			}
		}

		return corners;
	}

	/** From white hot at the inside to violet at the rim. */
	private static int[] disc() {
		int[] colors = new int[BANDS + 1];
		for (int band = 0; band <= BANDS; band++) {
			float out = (float)band / BANDS;
			colors[band] = 0xFFFFFF & (out < 0.4F ? ARGB.srgbLerp(out / 0.4F, 0xFF000000 | HOT, 0xFF000000 | WARM) : ARGB.srgbLerp((out - 0.4F) / 0.6F, 0xFF000000 | WARM, 0xFF000000 | COLD));
		}

		return colors;
	}

	/** Two bright arms on a disc that cools towards its rim. */
	private static int heat(final int band, final double angle) {
		float out = (float)band / BANDS;
		float arms = 0.55F + 0.45F * (float)Math.sin(angle * 2.0 + band * 0.9) * (0.7F + 0.3F * (float)Math.sin(angle * 5.0));
		return Glow.color(DISC[band], arms * (1.0F - out) * 0.95F);
	}

	private static void corner(final VertexConsumer buffer, final PoseStack.Pose pose, final float x, final float y, final float u, final float v) {
		buffer.addVertex(pose, x * (float)CORE_RADIUS, y * (float)CORE_RADIUS, 0.0F)
			.setColor(-1)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(LightCoordsUtil.FULL_BRIGHT)
			.setNormal(pose, 0.0F, 1.0F, 0.0F);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(final Singularity entity, final State state, final float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.age = entity.tickCount + partialTicks;
		// Swells open with a little overshoot, breathes, then falls in on itself.
		float life = entity.age(partialTicks);
		float open = Math.clamp(life / 18.0F, 0.0F, 1.0F);
		float swell = 1.0F + 2.2F * (float)Math.pow(open - 1.0F, 3.0) + 1.2F * (open - 1.0F) * (open - 1.0F);
		float left = Math.clamp((Singularity.LIFETIME - life) / Singularity.COLLAPSE_TICKS, 0.0F, 1.0F);
		state.size = Math.max(0.0F, swell) * (1.0F + 0.04F * Mth.sin(state.age * 0.35F)) * (left * left * (3.0F - 2.0F * left)) * 1.35F * Singularity.growth(life);
		Vec3 at = entity.getPosition(partialTicks);
		LocalPlayer player = Minecraft.getInstance().player;
		state.eye = player == null || state.size < 0.01F ? new Vec3(0.0, 0.0, 9.0) : Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(at).scale(1.0 / state.size);
		if (player != null && life > 14.0F && left >= 1.0F) {
			Ground.feed((ClientLevel)entity.level(), at, 6.0 + 4.5 * Singularity.growth(life), System.nanoTime());
			CameraFeel.shake((0.12F + 0.14F * Singularity.growth(life)) * (float)Math.max(0.0, 1.0 - player.position().distanceTo(at) / 34.0));
		}
	}

	@Override
	protected boolean affectedByCulling(final Singularity entity) {
		return false;
	}

	public static class State extends EntityRenderState {
		private float age;
		private float size;
		private Vec3 eye = Vec3.ZERO;
	}
}
