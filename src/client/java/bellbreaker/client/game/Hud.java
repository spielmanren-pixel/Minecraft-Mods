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
	private static final int INK = 0xEFE6D6, FAINT = 0xB9AD9A, RUST = 0xC8563A, SOULS = 0xBFE0B4;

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
		// What is left of the wind to glide on, while it matters.
		if (!me.grounded && game.hero.lift < 0.99f && game.down() <= 0) {
			int half = Math.round(13 * game.hero.lift);
			g.fill(cx - 13, cy + 14, cx + 14, cy + 15, alpha(FAINT, 0.18f * in));
			g.fill(cx - half, cy + 14, cx + half + 1, cy + 15, alpha(game.hero.lift < 0.3f ? RUST : INK, 0.85f * in));
		}
		tracker(g, game, w, h, in);
		marker(g, game, w, h, in);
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
		souls(g, game, h, in);
		boolean paid = game.soul() >= bellbreaker.Story.SPEND;
		int row = h - 20; // each one is listed from the moment it has been introduced
		boolean slowed = game.slowUntil > game.clock;
		if (game.guide.knows("slow")) {
			text(g, SMALL, "Slow  " + key(o.keySwapOffhand), w - 14, row, 0.9f, 1, slowed ? SOULS : INK, (paid || slowed ? 0.85f : 0.35f) * in);
			row -= 12;
		}
		if (game.guide.knows("pit")) {
			text(g, SMALL, "Pit  " + key(o.keyDrop), w - 14, row, 0.9f, 1, INK, (paid && game.holeCooldown <= 0 ? 0.85f : 0.35f) * in);
			row -= 12;
		}
		if (game.guide.knows("slam")) {
			text(g, SMALL, "Slam  " + key(o.keyShift) + " in the air", w - 14, row, 0.9f, 1, INK, (game.slamCooldown <= 0 ? 0.85f : 0.35f) * in);
			row -= 12;
		}
		if (health < game.mostHealth()) text(g, SMALL, "Heal  " + key(o.keyInventory), w - 14, row, 0.9f, 1, INK, (paid ? 0.85f : 0.35f) * in);
		if (slowed) g.fill(w - 14 - Math.round(50 * Math.min(1, (game.slowUntil - game.clock) / 9)), h - 10, w - 14, h - 9, alpha(SOULS, 0.9f * in));
		String hint = hint(game);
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

	private static float soul;

	/** Souls, in a bar under the tally. A notch in the middle marks what a pit or a heal costs. */
	private static void souls(GuiGraphicsExtractor g, Game game, int h, float in) {
		soul += (game.soul() - soul) * 0.12f;
		int x = 14, y = h - 9, full = 60, fill = Math.round(full * soul / bellbreaker.Story.SOUL), half = full * bellbreaker.Story.SPEND / bellbreaker.Story.SOUL;
		g.fill(x, y, x + full, y + 2, alpha(FAINT, 0.2f * in));
		g.fill(x, y, x + fill, y + 2, alpha(SOULS, (game.soul() >= bellbreaker.Story.SPEND ? 0.95f : 0.55f) * in));
		g.fill(x + half, y - 1, x + half + 1, y + 3, alpha(INK, 0.55f * in));
		float k = game.mended();
		if (k > 0) {
			int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
			g.fill(cx - 13, cy + 18, cx - 13 + Math.round(27 * k), cy + 20, alpha(SOULS, 0.95f * in));
		}
	}

	/** During a fight: a stroke for each wave, filled in as they come, and how many are left of this one. After it, that it is over. */
	private static void tracker(GuiGraphicsExtractor g, Game game, int w, int h, float in) {
		int left = game.foes.all.size() + game.foes.queued, n = game.foes.waves;
		if (n > 0 && game.stage % 2 == 1 && game.foes.wave > 0 || game.stage == 7 && game.foes.boss != null) // it has to be read against the brightest part of the sky
			g.fillGradient(0, 0, w, 44, alpha(0x120906, 0.6f * in), alpha(0x120906, 0));
		if (n > 0 && game.stage % 2 == 1 && game.foes.wave > 0) {
			for (int i = 0; i < n; i++) {
				boolean now = i == game.foes.wave - 1;
				g.fill(w / 2 - n * 9 + i * 18 + 1, 12, w / 2 - n * 9 + i * 18 + 17, now ? 14 : 13, alpha(now ? RUST : i < game.foes.wave ? INK : FAINT, (i < game.foes.wave ? 0.9f : 0.3f) * in));
			}
			text(g, SMALL, left == 0 ? "More coming" : left + " left", w / 2f, 18, 0.9f, 0.5f, INK, 0.8f * in);
		}
		bellbreaker.Net.Boss b = game.foes.boss;
		if (game.stage == 7 && b != null && b.phase() < 4 && b.state() != bellbreaker.Walker.ARRIVE) { // three rounds, and how far into this one
			boolean down = b.state() == bellbreaker.Walker.KNEEL;
			int need = b.legs(), open = Math.min(need, 6 - Integer.bitCount(b.sacs()));
			float part = down ? 0.5f * Math.clamp(b.core() / (float) b.whole(), 0f, 1f) : 1 - 0.5f * open / need;
			for (int i = 0; i < 3; i++) {
				int x = w / 2 - 63 + i * 43;
				g.fill(x, 12, x + 40, 13, alpha(FAINT, 0.3f * in));
				float full = i + 1 < b.phase() ? 0 : i + 1 == b.phase() ? part : 1;
				if (full > 0) g.fill(x, 12, x + Math.max(1, Math.round(40 * full)), 14, alpha(i + 1 == b.phase() ? RUST : INK, 0.9f * in));
			}
			text(g, SMALL, down ? "Now, the belly" : need - open + (need - open == 1 ? " swelling" : " swellings") + " until it kneels", w / 2f, 18, 0.9f, 0.5f, INK, 0.8f * in);
		}
		float t = game.guide.won;
		if (t < 4.5f) text(g, TITLE, game.stage == 6 ? "The last bell is free" : "The bell is free", w / 2f, h * 0.2f, Math.min(1, w / 460f) * 0.6f, 0.5f, INK, smooth(0, 0.4f, t) * (1 - smooth(3.4f, 4.4f, t)) * in);
	}

	/** Which way to go, for a few seconds after there is somewhere new to be. */
	private static void marker(GuiGraphicsExtractor g, Game game, int w, int h, float in) {
		org.joml.Vector3f to = game.goal();
		float a = smooth(0, 0.8f, game.guide.marker) * 0.85f * in;
		if (to == null || a < 0.03f || game.stage % 2 == 1) return;
		org.joml.Vector3f p = game.onScreen(new org.joml.Vector3f(to).add(0, 3, 0), w, h);
		float x = (p.x - w / 2f) * p.z, y = (p.y - h / 2f) * p.z, k = Math.min(1, Math.min((w / 2f - 24) / Math.max(1, Math.abs(x)), (h / 2f - 44) / Math.max(1, Math.abs(y))));
		if (p.z < 0) k = (w / 2f - 24) / Math.max(1, Math.abs(x));
		int px = Math.round(w / 2f + x * k), py = Math.round(Math.clamp(h / 2f + y * k, 40, h - 50));
		for (int i = 0; i < 4; i++) g.fill(px - i, py - 7 + i, px + i + 1, py - 6 + i, alpha(RUST, a));
		for (int i = 0; i < 3; i++) g.fill(px - 2 + i, py - 3 + i, px + 3 - i, py - 2 + i, alpha(RUST, a));
		text(g, SMALL, Math.round(to.distance(game.hero.figure.pos)) + " m", px, py + 4, 0.8f, 0.5f, INK, a);
	}

	private static final String[] REGIONS = {"High Ledge", "Bell Floor", "The Stacks", "The Dry Mile", "Gatefoot"};

	/** How it went, a line at a time. */
	private static void results(GuiGraphicsExtractor g, Game game, int w, int h, float t) {
		int n = Integer.bitCount(game.found);
		String[] lines = {String.format(java.util.Locale.ROOT, "%d:%02d", game.seconds / 60, game.seconds % 60) + " on the clock", game.falls == 0 ? "Never fell" : game.falls == 1 ? "Fell once" : "Fell " + game.falls + " times",
			n == 9 ? "All nine pieces of home" : n + " of 9 pieces of home"};
		float out = 1 - smooth(28.8f, 29.8f, t);
		for (int i = 0; i < lines.length; i++) text(g, SMALL, lines[i], w * 0.09f, h * 0.44f + i * 15, 1.15f, 0, i == 2 && n == 9 ? RUST : INK, smooth(22.3f + i * 0.8f, 22.8f + i * 0.8f, t) * out);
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
			if (v.state != bellbreaker.Foe.WINDUP && v.state != bellbreaker.Foe.ATTACK || v.kind == bellbreaker.Foe.LOBBER || v.kind == bellbreaker.Foe.DELVER) continue;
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

	/** Help for a friend comes first; the rest is up to the guide. */
	private static String hint(Game game) {
		if (game.down() > 0) return game.friends().stream().anyMatch(f -> f.down() <= 0) ? "Hold on. A friend can help you up" : "";
		for (Game.Friend f : game.friends()) if (f.down() > 0 && f.at().distance(game.hero.figure.pos) < 40) return "Stand by " + f.name() + " to help them up";
		return game.guide.line();
	}

	private static String key(net.minecraft.client.KeyMapping k) {
		String s = k.getTranslatedKeyMessage().getString();
		return s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s;
	}
}
