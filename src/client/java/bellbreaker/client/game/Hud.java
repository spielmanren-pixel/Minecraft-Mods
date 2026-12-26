package bellbreaker.client.game;

import static bellbreaker.world.Noise.smooth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import bellbreaker.Bellbreaker;

/** Health, cooldowns, and one line of help at a time. */
public final class Hud {
	private static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(Bellbreaker.id("title")));
	private static final Style SMALL = Style.EMPTY.withFont(new FontDescription.Resource(Bellbreaker.id("hud")));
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
			float p = bellbreaker.client.world.Baked.progress;
			int half = Math.round(50 * Math.clamp(p, 0.02f, 1f));
			g.fill(w / 2 - half, h / 2, w / 2 + half, h / 2 + 1, alpha(INK, 0.45f));
			return;
		}
		if (game.inOpening()) {
			float t = game.clock - Director.LAND - 2.1f;
			if (t > 0) {
				float a = smooth(0, 0.9f, t) * (1 - smooth(3.6f, 4.7f, t)), size = Math.min(1, w / 460f) * 1.15f;
				text(g, TITLE, "Bellbreaker", w / 2f, h * 0.7f, size, 0.5f, INK, a);
			}
			float hold = game.skipProgress();
			float show = Math.max(smooth(3, 4, game.clock) * (1 - smooth(8, 9, game.clock)) * 0.6f, hold > 0 ? 1 : 0);
			text(g, SMALL, "Hold " + key(Minecraft.getInstance().options.keyJump) + " to skip", w - 14, h - 18, 0.85f, 1, INK, show * 0.8f);
			if (hold > 0) g.fill(w - 14 - Math.round(80 * hold), h - 5, w - 14, h - 4, alpha(INK, 0.9f));
			return;
		}
		if (game.finale >= 0) {
			float t = game.clock - game.finale - 17.4f;
			float a = smooth(0, 1.4f, t) * (1 - smooth(3.6f, 4.6f, t));
			results(g, game, w, h, t + 17.4f);
			text(g, TITLE, "Bellbreaker", w / 2f, h * 0.74f, Math.min(1, w / 460f) * 1.1f, 0.5f, INK, a);
			return;
		}
		if (!game.playing()) return;
		if (game.moment() != 0) {
			if (game.moment() == 7) {
				float t = game.stageAge, a = smooth(4.95f, 5.4f, t) * (1 - smooth(6.3f, 6.7f, t));
				text(g, TITLE, "The Bellwether", w / 2f, h * 0.7f, Math.min(1, w / 460f) * 0.95f, 0.5f, INK, a);
			}
			if (game.momentSkip() > 0) {
				text(g, SMALL, "Hold " + key(Minecraft.getInstance().options.keyJump) + " to skip", w - 14, h - 18, 0.85f, 1, INK, 0.8f);
				g.fill(w - 14 - Math.round(80 * game.momentSkip()), h - 5, w - 14, h - 4, alpha(INK, 0.9f));
			}
			return;
		}
		float in = smooth(0.8f, 2, game.played);
		Figure me = game.hero.figure;
		int cx = w / 2, cy = h / 2, c = alpha(INK, 0.8f * in);
		if (game.down() <= 0) {
			g.fill(cx, cy, cx + 1, cy + 1, c);
			if (me.holding) {
				g.fill(cx - 5, cy, cx - 3, cy + 1, c);
				g.fill(cx + 4, cy, cx + 6, cy + 1, c);
				// Winding up: two strokes close in on the middle and turn red when it is ready.
				if (game.charge > 0 || game.primed) {
					float k = game.primed ? 1 : game.charge;
					int far = Math.round(14 - 7 * k), ink = alpha(k >= 1 ? RUST : INK, 0.9f * in);
					g.fill(cx - far - 1, cy - 3, cx - far, cy + 4, ink);
					g.fill(cx + far + 1, cy - 3, cx + far + 2, cy + 4, ink);
				}
			}
		}
		// Health is a tally, scratched in by hand. Every third lost piece adds a stroke.
		int health = game.health();
		for (int i = 0; i < game.mostHealth(); i++) {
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
		friends(g, game, w, h, in);
		if (game.regionAge < 5 && game.region >= 0) {
			float a = smooth(0.3f, 1.3f, game.regionAge) * (1 - smooth(3.6f, 4.8f, game.regionAge));
			text(g, TITLE, REGIONS[game.region], w / 2f, h * 0.17f, Math.min(1, w / 460f) * 0.55f, 0.5f, INK, a * 0.9f * in);
		}
		if (game.findAge < 5 && game.lastFind >= 0) {
			float a = smooth(0, 0.4f, game.findAge) * (1 - smooth(3.8f, 4.8f, game.findAge));
			int n = Integer.bitCount(game.found);
			text(g, SMALL, game.findName(), w / 2f, h * 0.30f, 1.25f, 0.5f, INK, a);
			text(g, SMALL, n == 9 ? "That is all of it" : n % 3 == 0 ? n + " of 9. You can take one more hit" : n + " of 9", w / 2f, h * 0.30f + 14, 0.9f, 0.5f, FAINT, a);
		}
	}

	private static final String[] REGIONS = {"High Ledge", "Bell Floor", "The Stacks", "The Dry Mile", "Gatefoot"};

	/** How it went, a line at a time. */
	private static void results(GuiGraphicsExtractor g, Game game, int w, int h, float t) {
		int n = Integer.bitCount(game.found);
		String[] lines = {String.format(java.util.Locale.ROOT, "%d:%02d", game.seconds / 60, game.seconds % 60) + " on the clock", game.falls == 0 ? "Never fell" : game.falls == 1 ? "Fell once" : "Fell " + game.falls + " times",
			n == 9 ? "All nine pieces of home" : n + " of 9 pieces of home"};
		float out = 1 - smooth(28.8f, 29.8f, t);
		for (int i = 0; i < lines.length; i++) text(g, SMALL, lines[i], w / 2f, h * 0.70f + i * 13, 1.05f, 0.5f, i == 2 && n == 9 ? RUST : INK, smooth(22.3f + i * 0.8f, 22.8f + i * 0.8f, t) * out);
		text(g, SMALL, "It knows you now. Next time will be harder", w / 2f, h * 0.70f + 45, 0.9f, 0.5f, FAINT, smooth(25.6f, 26.6f, t) * out);
	}

	/** Names over friends, a mark at the edge for the ones out of sight, and red for anyone who needs a hand. */
	private static void friends(GuiGraphicsExtractor g, Game game, int w, int h, float in) {
		for (Game.Friend f : game.friends()) {
			float d = f.at().distance(game.hero.figure.pos);
			boolean down = f.down() > 0;
			org.joml.Vector3f p = game.onScreen(new org.joml.Vector3f(f.at()).add(0, down ? 1.6f : 2.25f, 0), w, h);
			int ink = down ? RUST : INK;
			if (p.z > 0 && p.x > 8 && p.x < w - 8 && p.y > 8 && p.y < h - 8) {
				text(g, SMALL, down && d < 5 ? "Helping " + f.name() : f.name(), p.x, p.y - 8, 0.8f, 0.5f, ink, (down ? 1 : 0.35f + 0.45f * smooth(60, 12, d)) * in);
				if (down) g.fill(Math.round(p.x) - 12, Math.round(p.y) + 2, Math.round(p.x) - 12 + Math.round(24 * Math.min(1, f.down() / 9)), Math.round(p.y) + 3, alpha(RUST, 0.9f * in));
				else if (f.health() <= 2) g.fill(Math.round(p.x) - 4, Math.round(p.y) + 2, Math.round(p.x) + 4, Math.round(p.y) + 3, alpha(RUST, 0.8f * in));
				continue;
			}
			float x = (p.x - w / 2f) * p.z, y = (p.y - h / 2f) * p.z;
			if (p.z < 0) y = Math.abs(y) + h * 0.3f; // behind: show it low
			float k = Math.min((w / 2f - 16) / Math.max(1, Math.abs(x)), (h / 2f - 40) / Math.max(1, Math.abs(y)));
			x = w / 2f + x * k;
			y = h / 2f + y * k;
			text(g, SMALL, f.name(), x, y - 4, 0.75f, x < w / 2f ? 0 : 1, ink, (down ? 1 : 0.45f) * in);
		}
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
			if (v.state != bellbreaker.Foe.WINDUP && v.state != bellbreaker.Foe.ATTACK || v.kind == bellbreaker.Foe.LOBBER) continue;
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
		if (game.down() > 0) return game.friends().stream().anyMatch(f -> f.down() <= 0) ? "Hold on. A friend can help you up" : "";
		for (Game.Friend f : game.friends()) if (f.down() > 0 && f.at().distance(game.hero.figure.pos) < 40) return "Stand by " + f.name() + " to help them up";
		if (game.dodgeAge < 2.5f) return "Clean dodge. Your next throw goes straight through";
		for (Foes.View v : game.foes.all.values()) {
			if (v.kind == bellbreaker.Foe.BULL && v.state != bellbreaker.Foe.STUNNED) return "Let the big one run into a wall, then get behind it";
			if (v.kind == bellbreaker.Foe.BURSTER && game.stage < 2) return "The swollen ones burst. Hit them while they are near the others";
			if (v.kind == bellbreaker.Foe.KITE && (game.stage == 1 || game.stage == 2)) return "Dash as a flier dives and it hits the ground";
		}
		if (game.stage % 2 == 0 && game.stage < 6 && game.busy(game.stage / 2)) return "The bell won't ring with those things around";
		switch (game.stage) {
			case 0 -> {
				if (game.round > 0 && t < 5) return "Round " + (game.round + 1) + ". They have got used to you";
				if (t < 7) return "Jump twice, then hold " + key(o.keyJump) + " to glide";
				if (t < 13) return "Right click to pull up a stone, left click to throw. Hold it to throw harder";
				if (t < 19) return key(o.keyShift) + " to dash. Nothing can touch you while you do";
				if (t < 27 && game.found == 0) return "Pieces of home fell down here too. Listen for them";
				if (x > 84 && game.foes.all.isEmpty()) return "Hit the bell with a stone";
			}
			case 1 -> {
				if (t < 9) return "They heard it";
			}
			case 2 -> {
				if (t < 10) return "New: " + key(o.keyDrop) + " opens a pit in the air that drags things in";
				if (x > 186 && x < 212) return "Climb the stacks. The next bell is at the top";
				if (t < 22) return "Follow the birds to the next bell";
			}
			case 3 -> {
				if (t < 14) return "Catch what they spit with right click. Thrown back it hits harder and heals you";
				if (game.hero.figure.pos.y < 84) return "Glide into the rising dust to get back up";
			}
			case 4 -> {
				if (t < 10) return "New: " + key(o.keySwapOffhand) + " slows everything except you";
			}
			case 5 -> {
				if (t < 15) return "Shields stop plain stones. Throw back a caught one, or get behind them";
			}
			case 6 -> {
				if (t < 11) return "New: jump, look down and press " + key(o.keyShift) + " to slam";
				if (t < 20) return "Something is waiting by the gate";
			}
			case 7 -> {
				if (game.foes.boss == null) return "";
				if (game.foes.boss.state() == bellbreaker.Walker.KNEEL) return "Now, the belly";
				if (t < 15) return "Hit the swellings on its legs";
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
