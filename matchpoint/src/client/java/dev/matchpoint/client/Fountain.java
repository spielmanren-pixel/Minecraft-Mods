package dev.matchpoint.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.matchpoint.State;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The water of the fountain in the lobby, drawn by the mod itself. {@link Jets} knows how it moves. */
public final class Fountain {
	public static int way, seen;
	public static String why = "";
	private static final Identifier WATER = Identifier.fromNamespaceAndPath("matchpoint", "textures/effect/fountain.png");
	/** From how far away it's drawn, and from how far away with every drop. */
	private static final int FAR = 110, NEAR = 36;
	/** What everyone sees is the same moment of the show. The game's own clock jumps a little now and then, and this one doesn't. */
	private static long clock;

	private static final Jets jets = new Jets();

	private Fountain() {
	}

	static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> Stage.safely(() -> draw(context)));
	}

	static void tick(Minecraft client) {
		if (client.level == null || client.isPaused()) return;
		clock++;
		if (Math.abs(client.level.getGameTime() - clock) > 40) clock = client.level.getGameTime();
	}

	private static void draw(LevelSubmitContext context) {
		Minecraft client = Minecraft.getInstance();
		int[] spots = MatchpointClient.state.spots;
		seen++;
		why = "spots " + java.util.Arrays.toString(spots);
		if (spots == null || spots.length < 3 || client.level == null) return;
		Vec3 eye = client.gameRenderer.mainCamera().position();
		BlockPos foot = new BlockPos(spots[0] + State.AWAY, spots[2], spots[1] + State.FOUNTAIN);
		double x = foot.getX() + 0.5, y = foot.getY(), z = foot.getZ() + 0.5, far = Math.sqrt(eye.distanceToSqr(x, y + 2, z));
		why = "foot " + foot + " far " + far + " there " + client.level.getBlockState(foot.above(3)) + " eye " + eye + " seen " + seen;
		if (far > FAR || !client.level.getBlockState(foot.above(3)).is(Blocks.CHISELED_SANDSTONE)) return;
		float partial = client.isPaused() ? 1 : client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		jets.at((clock % 1_728_000 + partial) / 20.0, eye.x - x, eye.y - y, eye.z - z, far < NEAR);
		why += " pieces " + jets.count();
		RenderType type = way == 1 ? RenderTypes.entityTranslucent(WATER) : way == 2 ? RenderTypes.beaconBeam(WATER, false) : way == 4 ? RenderTypes.entityCutout(WATER) : way == 5 ? RenderTypes.debugQuads() : RenderTypes.beaconBeam(WATER, true);
		PoseStack pose = context.poseStack();
		pose.pushPose();
		if (way == 3) pose.translate(x, y, z); else pose.translate(x - eye.x, y - eye.y, z - eye.z);
		context.submitNodeCollector().submitCustomGeometry(pose, type, Fountain::pour);
		pose.popPose();
	}

	private static void pour(PoseStack.Pose pose, VertexConsumer out) {
		float[] c = jets.corners();
		for (int i = 0; i < jets.count(); i++) {
			int piece = jets.piece(i), color = jets.color(piece);
			for (int at = piece * 20; at < piece * 20 + 20; at += 5) out.addVertex(pose, c[at], c[at + 1], c[at + 2]).setColor(color).setUv(c[at + 3], c[at + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
		}
	}
}
