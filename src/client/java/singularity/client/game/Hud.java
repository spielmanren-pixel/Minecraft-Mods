package singularity.client.game;

import static singularity.client.world.Noise.smooth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.joml.Vector3f;
import singularity.Singularity;
import singularity.client.render.Scene;
import singularity.client.world.Canyon;

/** Thin, sparse, and gone when it is not needed. */
public final class Hud {
	private static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(Singularity.id("title")));
	private static final Style SMALL = Style.EMPTY.withFont(new FontDescription.Resource(Singularity.id("hud")));
	private static final int ICE = 0xBFE3FF, EMBER = 0xFF9A50, WHITE = 0xFFFFFF;

	private Hud() {}

	private static int alpha(int rgb, float a) {
		return Math.round(Math.clamp(a, 0f, 1f) * 255) << 24 | rgb;
	}

	private static void text(GuiGraphicsExtractor g, Style style, String s, float x, float y, float size, float align, int rgb, float a) {
		if (a < 0.03f) return;
		Font font = Minecraft.getInstance().font;
		Component c = Component.literal(s).withStyle(style);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		g.text(font, c, Math.round(-font.width(c) * align), 0, alpha(rgb, a), false);
		g.pose().popMatrix();
	}

	private static void spaced(GuiGraphicsExtractor g, String s, float cx, float y, float size, float gap, float a) {
		Font font = Minecraft.getInstance().font;
		float w = -gap;
		for (char ch : s.toCharArray()) w += font.width(Component.literal("" + ch).withStyle(TITLE)) * size + gap;
		float x = cx - w / 2;
		for (int i = 0; i < s.length(); i++) {
			String ch = s.substring(i, i + 1);
			text(g, TITLE, ch, x, y, size, 0, WHITE, a);
			x += font.width(Component.literal(ch).withStyle(TITLE)) * size + gap;
		}
	}

	public static void draw(GuiGraphicsExtractor g, Game game) {
		int w = g.guiWidth(), h = g.guiHeight();
		if (game.waiting()) { // the canyon is still being carved
			float p = singularity.client.world.Baked.progress;
			int half = Math.round(50 * Math.clamp(p, 0.02f, 1f));
			g.fill(w / 2 - half, h / 2, w / 2 + half, h / 2 + 1, alpha(WHITE, 0.45f));
			return;
		}
		if (game.inOpening()) {
			float t = game.clock - Director.LAND - 2.1f;
			if (t > 0) {
				float a = smooth(0, 0.9f, t) * (1 - smooth(3.6f, 4.7f, t)), size = Math.min(1, w / 460f) * 1.15f;
				spaced(g, "SINGULARITY", w / 2f, h * 0.76f, size, 5 + t * 1.6f, a);
			}
			float hold = game.skipProgress();
			float show = Math.max(smooth(3, 4, game.clock) * (1 - smooth(8, 9, game.clock)) * 0.6f, hold > 0 ? 1 : 0);
			text(g, SMALL, "HOLD " + key(Minecraft.getInstance().options.keyJump) + " TO SKIP", w - 14, h - 16, 0.75f, 1, WHITE, show * 0.8f);
			if (hold > 0) g.fill(w - 14 - Math.round(80 * hold), h - 5, w - 14, h - 4, alpha(ICE, 0.9f));
			return;
		}
		if (game.finale >= 0) {
			float t = game.clock - game.finale - 17.4f;
			float a = smooth(0, 1.4f, t) * (1 - smooth(4, 5, t));
			spaced(g, "SINGULARITY", w / 2f, h * 0.44f, Math.min(1, w / 460f) * 1.1f, 6 + Math.max(0, t) * 1.4f, a);
			return;
		}
		if (!game.playing()) return;
		float in = smooth(0.8f, 2, game.played);
		Figure me = game.hero.figure;
		// Reticle: a dot, opening to a bracket while something is held.
		int cx = w / 2, cy = h / 2, c = alpha(me.holding ? ICE : WHITE, 0.75f * in);
		g.fill(cx, cy, cx + 1, cy + 1, c);
		if (me.holding) {
			g.fill(cx - 7, cy - 4, cx - 6, cy + 5, c);
			g.fill(cx + 7, cy - 4, cx + 8, cy + 5, c);
		}
		for (int i = 0; i < 3; i++) {
			boolean on = (game.monoliths >> i & 1) != 0;
			if (!on) marker(g, game, new Vector3f(game.monolithAt(i)).add(0, 11, 0), ICE, in, w, h);
			int x = w / 2 - 19 + i * 16, y = 13;
			diamond(g, x + 3, y, on ? 3 : 2, alpha(on ? ICE : WHITE, (on ? 1 : 0.35f) * in));
		}
		if (game.gateOpen()) marker(g, game, new Vector3f(Canyon.GATE_X, Canyon.GATE_Y, Canyon.centre(Canyon.GATE_X)), EMBER, in, w, h);
		Options o = Minecraft.getInstance().options;
		ability(g, key(o.keyDrop), "COLLAPSE", game.holeCooldown / 9, w - 12, h - 26, in);
		ability(g, key(o.keySwapOffhand), "STILL TIME", game.slowCooldown / 12, w - 12, h - 15, in);
		String[] hints = {
			"MOVE  " + key(o.keyUp) + key(o.keyLeft) + key(o.keyDown) + key(o.keyRight) + "     LEAP TWICE  " + key(o.keyJump) + "     HOLD TO GLIDE",
			"PULL STONE  RIGHT CLICK     THROW  LEFT CLICK",
			"DASH  " + key(o.keyShift) + "     IN THE AIR, LOOK DOWN TO SLAM",
			"WAKE THE THREE MONOLITHS WITH STONE"};
		float t = game.played - 2.2f;
		int i = (int) (t / 5.5f);
		if (t > 0 && i < hints.length) {
			float q = t - i * 5.5f;
			text(g, SMALL, hints[i], w / 2f, h - 26, 0.8f, 0.5f, WHITE, smooth(0, 0.6f, q) * (1 - smooth(4.7f, 5.4f, q)) * 0.92f);
		} else if (game.gateOpen()) {
			text(g, SMALL, "THE GATE IS OPEN", w / 2f, h - 26, 0.8f, 0.5f, EMBER, 0.7f + 0.3f * (float) Math.sin(game.clock * 2));
		}
	}

	private static String key(net.minecraft.client.KeyMapping k) {
		return k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
	}

	private static void ability(GuiGraphicsExtractor g, String key, String name, float wait, int x, int y, float a) {
		float ready = wait > 0 ? 0.35f : 0.85f;
		text(g, SMALL, name + "   " + key, x, y, 0.72f, 1, WHITE, ready * a);
		if (wait > 0) g.fill(x - Math.round(60 * (1 - wait)), y + 8, x, y + 9, alpha(ICE, 0.7f * a));
	}

	private static void diamond(GuiGraphicsExtractor g, int x, int y, int r, int c) {
		for (int i = -r; i <= r; i++) {
			int s = r - Math.abs(i);
			g.fill(x - s, y + i, x + s + 1, y + i + 1, c);
		}
	}

	private static void marker(GuiGraphicsExtractor g, Game game, Vector3f at, int rgb, float a, int w, int h) {
		Scene s = game.scene;
		Vector3f v = new Vector3f(at).sub(s.camera), right = new Vector3f(s.forward).cross(s.up).normalize(), top = new Vector3f(right).cross(s.forward);
		float d = v.length(), z = v.dot(s.forward);
		if (z < 1) return;
		float k = h * 0.5f / (float) Math.tan(Math.toRadians(s.fov) / 2) / z;
		int x = Math.round(w * 0.5f + v.dot(right) * k), y = Math.round(h * 0.5f - v.dot(top) * k);
		if (x < 10 || x > w - 10 || y < 24 || y > h - 24) return;
		float near = smooth(12, 30, d) * a;
		diamond(g, x, y, 2, alpha(rgb, 0.85f * near));
		text(g, SMALL, Math.round(d) + " M", x + 0.5f, y + 5, 0.62f, 0.5f, rgb, 0.7f * near);
	}
}
