package dev.matchpoint.client;

import dev.matchpoint.Mark;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Who knocked out whom, at the top right: two faces, two names and what it was done with. */
final class FeedView {
	private static final double STAYS = 6;
	private static final float ROW = 18;
	private static final int MOST = 5;

	private static final class Kill {
		float wide, shoutWide;
		String killer, killerId, victim, victimId, shout, note;
		int killerColor, victimColor, far;
		ItemStack weapon = ItemStack.EMPTY;
		boolean out, mine;
		double came = Motion.now();
		final Motion.Glide y = new Motion.Glide(0.2);
	}

	private final List<Kill> kills = new ArrayList<>();
	/** When you last knocked someone out. */
	private double hit = -10;

	/** Takes one from what a chat line says about it. False when it isn't one. */
	boolean add(String said, String you) {
		String[] parts = said.split("\\|", -1);
		if (parts.length < 12 || !parts[0].equals(Mark.KILL)) return false;
		Kill kill = new Kill();
		kill.killer = parts[1];
		kill.killerId = parts[2];
		kill.killerColor = color(parts[3]);
		kill.victim = parts[4];
		kill.victimId = parts[5];
		kill.victimColor = color(parts[6]);
		if (!parts[7].isEmpty()) kill.weapon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(parts[7])));
		kill.far = parts[8].matches("[0-9]{1,4}") ? Integer.parseInt(parts[8]) : 0;
		kill.out = !parts[9].isEmpty();
		kill.shout = parts[10];
		kill.note = parts[11];
		kill.mine = kill.killerId.equals(you) || kill.victimId.equals(you);
		if (kill.killerId.equals(you) && !kill.victimId.equals(you)) hit = Motion.now();
		kills.add(kill);
		while (kills.size() > MOST) kills.removeFirst();
		return true;
	}

	private static int color(String hex) {
		try {
			return Words.soft(Integer.parseInt(hex, 16) & 0xFFFFFF);
		} catch (NumberFormatException e) {
			return Look.TEXT;
		}
	}

	/** What it says, for the tests. */
	String words() {
		return kills.stream().map(k -> k.killer.isEmpty() ? note(k) : k.killer + ">" + k.victim).toList().toString();
	}

	boolean visible() {
		return !kills.isEmpty() || Motion.now() - hit < 0.5;
	}

	void forget() {
		kills.clear();
		hit = -10;
	}

	/** @param top where the first one begins, @param bottom where something else begins, so there's room for fewer */
	void draw(GuiGraphicsExtractor g, float wide, float high, float top, float bottom, BarView bars) {
		float before = Draw.alpha;
		// In a small window there's no room beside the bar, so they begin under it.
		for (Kill kill : kills) if (kill.wide > 0 && wide - 7 - kill.wide - kill.shoutWide < bars.right + 5) top = Math.max(top, bars.bottom + 1);
		double now = Motion.now();
		// A small cross around the crosshair says it was you.
		float since = (float) ((now - hit) / 0.45);
		if (since < 1) {
			Draw.alpha = before * (1 - since * since);
			float in = 5 + 5 * Motion.out(since), out = in + 6;
			for (int i = 0; i < 4; i++) {
				int sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
				Draw.line(g, wide / 2 + sx * in * 0.7f, high / 2 + sy * in * 0.7f, wide / 2 + sx * out * 0.7f, high / 2 + sy * out * 0.7f, Type.scale * 1.3f, Look.BAD);
			}
		}
		kills.removeIf(k -> now - k.came > STAYS);
		int room = Math.max(1, (int) ((bottom - top) / (ROW + 3)));
		int first = Math.max(0, kills.size() - room);
		float y = top;
		for (int i = first; i < kills.size(); i++) {
			Kill kill = kills.get(i);
			float in = Motion.out(Motion.since(kill.came, 0.28)), out = (float) Math.clamp((STAYS - (now - kill.came)) / 0.35, 0, 1);
			if (Motion.calm) out = 1;
			Draw.alpha = before * in * out;
			if (kill.wide == 0) measure(kill);
			row(g, kill, wide - 7 + (1 - in) * 60, kill.y.to(y));
			y += (ROW + 3) * out;
		}
		Draw.alpha = before;
	}

	private static void row(GuiGraphicsExtractor g, Kill kill, float right, float y) {
		boolean by = !kill.killer.isEmpty();
		float killer = by ? Type.STRONG.width(kill.killer) : 0, victim = Type.STRONG.width(kill.victim), note = by ? 0 : Type.BODY.width(note(kill)), far = by && kill.far >= 10 ? Type.SMALL.width(kill.far + "m") + 3 : 0;
		float middle = y + ROW / 2, w = kill.wide, x = right - w;
		if (!kill.shout.isEmpty()) {
			float s = Type.SMALL.width(kill.shout);
			Type.SMALL.at(g, kill.shout, x - s - 7 + 0.5f, middle + Type.SMALL.caps() / 2 + 0.5f, 0xB0000000);
			Type.SMALL.at(g, kill.shout, x - s - 7, middle + Type.SMALL.caps() / 2, Look.GOLD);
		}
		Overlay.glass(g, x, y, w, ROW, 7);
		if (kill.mine) Draw.ring(g, x, y, w, ROW, Look.ROUND, Look.fade(Look.accent(), 0.95f));
		float at = x + 7;
		if (by) {
			Look.face(g, kill.killerId, at, middle - 5.5f, 11);
			at += 14;
			Type.STRONG.at(g, kill.killer, at, middle + Type.STRONG.caps() / 2, kill.killerColor);
			at += killer + 6;
			if (kill.weapon.isEmpty()) {
				Type.icon(g, Glyph.CHEVRON_RIGHT, at + 4.5f, middle, Look.QUIET);
				at += 9;
			} else {
				Look.item(g, kill.weapon, at - 0.5f, middle - 7, 14 / 16f);
				at += 13;
			}
			if (far > 0) Type.SMALL.at(g, kill.far + "m", at + 3, middle + Type.SMALL.caps() / 2, Look.QUIET);
			at += far + 6;
		}
		Look.face(g, kill.victimId, at, middle - 5.5f, 11);
		at += 14;
		if (by) Type.STRONG.at(g, kill.victim, at, middle + Type.STRONG.caps() / 2, kill.victimColor);
		else Type.BODY.at(g, note(kill), at, middle + Type.BODY.caps() / 2, 0xFFCACDD0);
		at += by ? victim : note;
		if (kill.out) Type.icon(g, Glyph.SKULL, at + 9, middle, Look.BAD);
	}

	/** How much room it needs, once, when it comes. */
	private static void measure(Kill kill) {
		boolean by = !kill.killer.isEmpty();
		float far = by && kill.far >= 10 ? Type.SMALL.width(kill.far + "m") + 3 : 0;
		kill.wide = 7 + (by ? 11 + 3 + Type.STRONG.width(kill.killer) + 6 + (kill.weapon.isEmpty() ? 9 : 13) + far + 6 : 0) + 11 + 3 + (by ? Type.STRONG.width(kill.victim) : Type.BODY.width(note(kill))) + (kill.out ? 14 : 0) + 8;
		kill.shoutWide = kill.shout.isEmpty() ? 0 : Type.SMALL.width(kill.shout) + 9;
	}

	private static String note(Kill kill) {
		return kill.note.isEmpty() ? kill.victim + " died" : kill.note;
	}
}
