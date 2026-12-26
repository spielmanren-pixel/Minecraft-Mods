package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.gravity.Gravity;
import dev.gravity.Singularity;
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

/** A black disc, a halo of bent light around it, and a tilted accretion disc that passes in front of and behind it. */
public class SingularityRenderer extends EntityRenderer<Singularity, SingularityRenderer.State> {
	private static final RenderType CORE = RenderTypes.entityCutout(Gravity.id("textures/entity/singularity.png"));
	private static final int SEGMENTS = 72;
	private static final int BANDS = 5;
	private static final double CORE_RADIUS = 0.85;
	private static final int HOT = 0xFFF1D0;
	private static final int WARM = 0xFF9A3C;
	private static final int COLD = 0x7A2BFF;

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
		collector.submitCustomGeometry(poseStack, CORE, (pose, buffer) -> {
			corner(buffer, pose, -1, -1, 0.0F, 1.0F);
			corner(buffer, pose, 1, -1, 1.0F, 1.0F);
			corner(buffer, pose, 1, 1, 1.0F, 0.0F);
			corner(buffer, pose, -1, 1, 0.0F, 0.0F);
		});
		float flicker = 0.9F + 0.1F * Mth.sin(state.age * 0.9F);
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			Vec3 x = new Vec3(1.0, 0.0, 0.0);
			Vec3 y = new Vec3(0.0, 1.0, 0.0);
			glow.ring(new Vec3(0.0, 0.0, 0.02), x, y, CORE_RADIUS * 0.94, CORE_RADIUS * 1.06, Glow.color(HOT, flicker), Glow.color(HOT, flicker), 48);
			glow.ring(new Vec3(0.0, 0.0, 0.01), x, y, CORE_RADIUS * 1.06, CORE_RADIUS * 1.75, Glow.color(WARM, 0.75F * flicker), Glow.color(COLD, 0.0F), 48);
		});
		poseStack.popPose();

		Vec3 u = new Vec3(1.0, 0.18, 0.0).normalize();
		Vec3 v = new Vec3(-0.08, 0.32, 1.0).normalize();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
			Glow glow = new Glow(pose, buffer);
			for (int band = 0; band < BANDS; band++) {
				double inner = 1.15 + band * 0.42;
				double outer = inner + 0.42;
				// Inner bands turn faster, like the real thing.
				double turn = state.age * (0.34 - band * 0.045);
				for (int i = 0; i < SEGMENTS; i++) {
					double a = Math.PI * 2.0 * i / SEGMENTS;
					double b = Math.PI * 2.0 * (i + 1) / SEGMENTS;
					Vec3 from = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
					Vec3 to = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
					glow.quad(
						from.scale(inner), heat(band, a - turn), from.scale(outer), heat(band + 1, a - turn), to.scale(outer), heat(band + 1, b - turn), to.scale(inner), heat(band, b - turn)
					);
				}
			}
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** Two bright arms on a disc that cools towards its rim. */
	private static int heat(final int band, final double angle) {
		float out = (float)band / BANDS;
		float arms = 0.55F + 0.45F * (float)Math.sin(angle * 2.0 + band * 0.9) * (0.7F + 0.3F * (float)Math.sin(angle * 5.0));
		int rgb = out < 0.4F ? ARGB.srgbLerp(out / 0.4F, 0xFF000000 | HOT, 0xFF000000 | WARM) : ARGB.srgbLerp((out - 0.4F) / 0.6F, 0xFF000000 | WARM, 0xFF000000 | COLD);
		return Glow.color(rgb & 0xFFFFFF, arms * (1.0F - out) * 0.95F);
	}

	private static void corner(final VertexConsumer buffer, final PoseStack.Pose pose, final int x, final int y, final float u, final float v) {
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
		float open = Math.clamp(state.age / 18.0F, 0.0F, 1.0F);
		float swell = 1.0F + 2.2F * (float)Math.pow(open - 1.0F, 3.0) + 1.2F * (open - 1.0F) * (open - 1.0F);
		float left = Math.clamp((Singularity.LIFETIME - state.age) / 12.0F, 0.0F, 1.0F);
		state.size = Math.max(0.0F, swell) * (1.0F + 0.04F * Mth.sin(state.age * 0.35F)) * (left * left * (3.0F - 2.0F * left)) * 1.35F;
	}

	@Override
	protected boolean affectedByCulling(final Singularity entity) {
		return false;
	}

	public static class State extends EntityRenderState {
		private float age;
		private float size;
	}
}
