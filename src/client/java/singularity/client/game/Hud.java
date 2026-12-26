package singularity.client.game;

import static singularity.world.Noise.smooth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import singularity.Singularity;

/** Health, cooldowns, and one line of help at a time. */
public final class Hud {
	private static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(Singularity.id("title")));
	private static final Style SMALL = Style.EMPTY.withFont(new FontDescription.Resource(Singularity.id("hud")));
	private static final int INK = 0xEFE6D6, FAINT = 0xB9AD9A, RUST = 0xC8563A;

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

	public static void draw(GuiGraphicsExtractor g, Game game) {
		int w = g.guiWidth(), h = g.guiHeight();
		if (game.waiting()) { // the canyon is still being carved
			float p = singularity.client.world.Baked.progress;
			int half = Math.round(50 * Math.clamp(p, 0.02f, 1f));
			g.fill(w / 2 - half, h / 2, w / 2 + half, h / 2 + 1, alpha(INK, 0.45f));
			return;
		}
		if (game.inOpening()) {
			float t = game.clock - Director.LAND - 2.1f;
			if (t > 0) {
				float a = smooth(0, 0.9f, t) * (1 - smooth(3.6f, 4.7f, t)), size = Math.min(1, w / 460f) * 1.15f;
				text(g, TITLE, "Singularity", w / 2f, h * 0.7f, size, 0.5f, INK, a);
			}
			float hold = game.skipProgress();
			float show = Math.max(smooth(3, 4, game.clock) * (1 - smooth(8, 9, game.clock)) * 0.6f, hold > 0 ? 1 : 0);
			text(g, SMALL, "Hold " + key(Minecraft.getInstance().options.keyJump) + " to skip", w - 14, h - 18, 0.85f, 1, INK, show * 0.8f);
			if (hold > 0) g.fill(w - 14 - Math.round(80 * hold), h - 5, w - 14, h - 4, alpha(INK, 0.9f));
			return;
		}
		if (game.finale >= 0) {
			float t = game.clock - game.finale - 17.4f;
			float a = smooth(0, 1.4f, t) * (1 - smooth(4, 5, t));
			text(g, TITLE, "Singularity", w / 2f, h * 0.74f, Math.min(1, w / 460f) * 1.1f, 0.5f, INK, a);
			return;
		}
		if (!game.playing()) return;
		float in = smooth(0.8f, 2, game.played);
		Figure me = game.hero.figure;
		int cx = w / 2, cy = h / 2, c = alpha(INK, 0.8f * in);
		if (game.down() <= 0) {
			g.fill(cx, cy, cx + 1, cy + 1, c);
			if (me.holding) {
				g.fill(cx - 5, cy, cx - 3, cy + 1, c);
				g.fill(cx + 4, cy, cx + 6, cy + 1, c);
			}
		}
		// Health is a tally, five strokes, scratched in by hand.
		int health = game.health();
		for (int i = 0; i < 5; i++) {
			boolean on = i < health;
			int x = 14 + i * 5, y = h - 25 + (i * 7 + 2) % 3;
			int ink = alpha(on ? health <= 2 ? RUST : INK : FAINT, (on ? 0.9f : 0.22f) * in);
			g.fill(x, y, x + 1, y + 6, ink);
			g.fill(x + (i % 2 == 0 ? 1 : 0), y + 5, x + (i % 2 == 0 ? 2 : 1), y + 12, ink);
		}
		Options o = Minecraft.getInstance().options;
		if (game.stage >= 2) ability(g, key(o.keyDrop), "Pit", game.holeCooldown / 9, w - 14, h - 32, in);
		if (game.stage >= 4) ability(g, key(o.keySwapOffhand), "Slow", game.slowCooldown / 12, w - 14, h - 20, in);
		String hint = hint(game, o);
		if (!hint.equals(shown)) {
			fade = Math.max(0, fade - 0.06f);
			if (fade == 0) shown = hint;
		} else fade = Math.min(1, fade + 0.04f);
		lines(g, shown, w / 2f, h - 30, w - 150, 0.92f * fade * in);
		if (game.down() <= 0) around(g, game, cx, cy, in);
	}

	/** One line if it fits between the marks and the powers, otherwise two of about the same length. */
	private static void lines(GuiGraphicsExtractor g, String s, float x, float y, int room, float a) {
		int cut = -1, middle = s.length() / 2;
		if (Minecraft.getInstance().font.width(Component.literal(s).withStyle(SMALL)) > room) {
			for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ' ' && (cut < 0 || Math.abs(i - middle) < Math.abs(cut - middle))) cut = i;
		}
		if (cut > 0) {
			text(g, SMALL, s.substring(0, cut), x, y - 12, 1, 0.5f, INK, a);
			s = s.substring(cut + 1);
		}
		text(g, SMALL, s, x, y, 1, 0.5f, INK, a);
	}

	/** A tick by the crosshair for a hit, and short strokes toward anything about to jump from out of sight. */
	private static void around(GuiGraphicsExtractor g, Game game, int cx, int cy, float in) {
		if (game.marked > 0) {
			int c = alpha(game.felled ? RUST : INK, Math.min(1, game.marked * 6) * in);
			for (int i = 0; i < 4; i++) for (int k = 4; k < (game.felled ? 8 : 6); k++) {
				int x = cx + (i < 2 ? k : -k), y = cy + (i % 2 == 0 ? k : -k);
				g.fill(x, y, x + 1, y + 1, c);
			}
		}
		for (Foes.View v : game.foes.all.values()) {
			if (v.state != singularity.Foe.WINDUP && v.state != singularity.Foe.ATTACK || v.kind == singularity.Foe.LOBBER) continue;
			float dx = v.pos.x - game.hero.figure.pos.x, dz = v.pos.z - game.hero.figure.pos.z;
			if (dx * dx + dz * dz > 260) continue;
			float a = (float) (Math.atan2(dx, dz) - game.hero.figure.aimHeading);
			if (Math.cos(a) > 0.72) continue; // in plain view
			g.pose().pushMatrix();
			g.pose().translate(cx + 0.5f, cy + 0.5f);
			g.pose().rotate(-a);
			g.fill(-7, -47, 7, -45, alpha(RUST, 0.9f * in));
			g.fill(-3, -49, 3, -47, alpha(RUST, 0.9f * in));
			g.pose().popMatrix();
		}
	}

	private static String shown = "";
	private static float fade;

	/** Whatever is worth knowing right now, or nothing. */
	private static String hint(Game game, Options o) {
		float t = game.stageAge < 98 ? game.stageAge : game.played;
		float x = game.hero.figure.pos.x;
		if (game.down() > 0) return "";
		if (game.stage % 2 == 0 && game.stage < 6 && game.busy(game.stage / 2)) return "The bell won't ring with those things around";
		switch (game.stage) {
			case 0 -> {
				if (t < 7) return "Jump twice, then hold " + key(o.keyJump) + " to glide";
				if (t < 13) return "Right click to pull up a stone, left click to throw it";
				if (t < 19) return key(o.keyShift) + " to dash. Nothing can touch you while you do";
				if (x > 84 && game.foes.all.isEmpty()) return "Hit the bell with a stone";
			}
			case 1 -> {
				if (t < 6) return "They heard it";
			}
			case 2 -> {
				if (t < 10) return "New: " + key(o.keyDrop) + " opens a pit in the air that drags things in";
				if (x > 186 && x < 212) return "Climb the stacks. The next bell is at the top";
				if (t < 22) return "Follow the birds to the next bell";
			}
			case 3 -> {
				if (t < 8) return "Catch what they spit with right click. Thrown back it hits harder and heals you";
				if (game.hero.figure.pos.y < 84) return "Glide into the rising dust to get back up";
			}
			case 4 -> {
				if (t < 10) return "New: " + key(o.keySwapOffhand) + " slows everything except you";
			}
			case 5 -> {
				if (t < 9) return "Shields stop plain stones. Throw back a caught one, or get behind them";
			}
			case 6 -> {
				if (t < 11) return "New: jump, look down and press " + key(o.keyShift) + " to slam";
				if (t < 20) return "Something is waiting by the gate";
			}
			case 7 -> {
				if (game.foes.boss == null) return "";
				if (game.foes.boss.state() == singularity.Walker.KNEEL) return "Now, the belly";
				if (t < 14) return "Hit the swellings on its legs";
				if (t < 22) return "Jump over the wave when it stamps";
			}
			default -> {
				return "Go through the gate";
			}
		}
		return "";
	}

	private static String key(net.minecraft.client.KeyMapping k) {
		String s = k.getTranslatedKeyMessage().getString();
		return s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s;
	}

	private static void ability(GuiGraphicsExtractor g, String key, String name, float wait, int x, int y, float a) {
		text(g, SMALL, name + "  " + key, x, y, 0.9f, 1, INK, (wait > 0 ? 0.35f : 0.85f) * a);
		if (wait > 0) g.fill(x - Math.round(30 * (1 - wait)), y + 10, x, y + 11, alpha(FAINT, 0.7f * a));
	}
}
