package bellbreaker.client.home;

import bellbreaker.Net;
import bellbreaker.client.game.Audio;
import bellbreaker.client.game.Game;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The fights at home have the canyon's music, and the edges of the picture darken for whoever tries to leave one. */
public final class Mood {
	private static final Audio AUDIO = new Audio();
	private static int what;
	private static float pull, shown;
	private static Vec3 bell = Vec3.ZERO;
	private static int since, won = 999;

	private Mood() {}

	public static void set(Net.Mood m) {
		if (what == 0 && m.what() > 0) Minecraft.getInstance().getMusicManager().stopPlaying();
		if (m.what() == 3) {
			if (what != 3) AUDIO.once("earn", 0.9f, 1);
			won = 0;
			what = 0;
			pull = 0;
			return;
		}
		if (what == 0 && m.what() > 0) since = 0;
		if (m.what() > 0) bell = new Vec3(m.x(), m.y(), m.z());
		what = m.what();
		pull = m.pull();
	}

	/** Ours is playing, so the game's own music waits. */
	public static boolean loud() {
		return what > 0 || Farewell.age() >= 0;
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null) {
			if (what > 0) AUDIO.stop();
			what = 0;
			pull = shown = 0;
			return;
		}
		since++;
		won++;
		boolean home = Game.get() == null;
		AUDIO.bed("fight", home && what == 1 ? 0.55f : 0, true, 0.04f);
		AUDIO.bed("boss", home && what == 2 ? 0.7f : 0, true, Farewell.age() >= 0 ? 0.3f : 0.04f);
		AUDIO.bed("hum", home && what > 0 ? 0.8f * pull : 0, true, 0.08f);
		shown += ((what > 0 ? pull : 0) - shown) * 0.12f;
	}

	public static void overlay(GuiGraphicsExtractor g) {
		if (shown < 0.01f) return;
		int w = g.guiWidth(), h = g.guiHeight(), deep = Math.round(Math.min(w, h) * (0.16f + 0.22f * shown));
		int edge = Math.round(200 * Math.min(1, 0.25f + shown)) << 24 | 0x2A0E04, none = 0x002A0E04;
		g.fillGradient(0, 0, w, deep, edge, none);
		g.fillGradient(0, h - deep, w, h, none, edge);
		for (int i = 0; i < deep; i += 3) { // no sideways gradients in the game's own drawing
			int a = Math.round((edge >>> 24) * (1 - i / (float) deep) * (1 - i / (float) deep));
			g.fill(i, 0, i + 3, h, a << 24 | 0x2A0E04);
			g.fill(w - i - 3, 0, w - i, h, a << 24 | 0x2A0E04);
		}
	}

	/** How far the bell lets people go: a ring of light runs out to there when it is rung, and stands there for whoever comes near it. */
	public static void draw(LevelSubmitContext c) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && won < 150) light(c, won + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		if (what == 0 || mc.level == null || mc.player == null || Farewell.age() >= 0) return;
		float t = since + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), run = Math.min(1, t / 34), far = Net.FREE * (1 - (1 - run) * (1 - run));
		double off = Math.hypot(mc.player.getX() - bell.x, mc.player.getZ() - bell.z);
		float strong = Math.max(1 - Farewell.smooth(24, 70, t), Farewell.smooth(Net.FREE - 16, Net.FREE - 3, (float) off) * 0.8f);
		if (strong < 0.02f) return;
		Vec3 eye = c.levelState().cameraRenderState.pos;
		int n = 96;
		double facing = Math.atan2(mc.player.getZ() - bell.z, mc.player.getX() - bell.x);
		float[] x = new float[n + 1], y = new float[n + 1], z = new float[n + 1], a = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			double b = i * 2 * Math.PI / n;
			x[i] = (float) (far * Math.cos(b));
			z[i] = (float) (far * Math.sin(b));
			y[i] = (float) Math.clamp(mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(bell.x + x[i]), Mth.floor(bell.z + z[i])) - bell.y, -24, 24);
			float near = (float) Math.max(0, Math.cos(b - facing));
			a[i] = strong * (t < 70 ? 1 : near * near * near) * (0.75f + 0.25f * Mth.sin(i * 1.3f + t * 0.12f));
		}
		PoseStack p = c.poseStack();
		p.pushPose();
		p.translate(bell.x - eye.x, bell.y - eye.y, bell.z - eye.z);
		c.submitNodeCollector().submitCustomGeometry(p, RenderTypes.lightning(), (pose, b) -> {
			for (int i = 0; i < n; i++) {
				int j = i + 1, low = gold(0.42f * a[i]), next = gold(0.42f * a[j]), none = 0x00FF9A20;
				float h = 3.2f;
				b.addVertex(pose, x[i], y[i], z[i]).setColor(low);
				b.addVertex(pose, x[j], y[j], z[j]).setColor(next);
				b.addVertex(pose, x[j], y[j] + h, z[j]).setColor(none);
				b.addVertex(pose, x[i], y[i] + h, z[i]).setColor(none);
				b.addVertex(pose, x[i], y[i] + h, z[i]).setColor(none);
				b.addVertex(pose, x[j], y[j] + h, z[j]).setColor(none);
				b.addVertex(pose, x[j], y[j], z[j]).setColor(next);
				b.addVertex(pose, x[i], y[i], z[i]).setColor(low);
			}
		});
		p.popPose();
	}

	/** Straight up from a bell that has just been won. */
	private static void light(LevelSubmitContext c, float t) {
		Vec3 eye = c.levelState().cameraRenderState.pos;
		float wide = Farewell.smooth(0, 9, t) * (1 - Farewell.smooth(90, 148, t));
		if (wide < 0.02f) return;
		PoseStack p = c.poseStack();
		p.pushPose();
		p.translate(bell.x - 0.5 - eye.x, bell.y + 1.6 - eye.y, bell.z - 0.5 - eye.z);
		BeaconRenderer.submitBeaconBeam(p, c.submitNodeCollector(), BeaconRenderer.BEAM_LOCATION, 1, t, 0, 300, 0xFFFFCB66, 0.2f * wide, 0.5f * wide);
		p.popPose();
	}

	private static int gold(float a) {
		return Math.round(255 * Math.clamp(a, 0f, 1f)) << 24 | 0xFFB648;
	}
}
