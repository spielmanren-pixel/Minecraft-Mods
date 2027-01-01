package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** What's going on, at the top of the screen, with the time that's left and a thin line that runs out. */
final class BarView {
	/** @param side the time or another number, or empty, @param full how much of the line is filled, @param hurry it's nearly over */
	record Bar(Object id, Component text, String side, float full, int color, boolean hurry) {
	}

	static final float HIGH = 18;

	private static final class One {
		Bar bar;
		Words words;
		float wordsWide, sideWide;
		boolean gone;
		double lit = -10;
		final Motion.Glide here = new Motion.Glide(0.25, 0), wide = new Motion.Glide(0.22), full = new Motion.Glide(0.35), y = new Motion.Glide(0.25);
		int from, to;
		double turned = -10;
	}

	private final Map<Object, One> all = new LinkedHashMap<>();

	void show(List<Bar> bars) {
		for (One one : all.values()) one.gone = true;
		for (Bar bar : bars) {
			One one = all.computeIfAbsent(bar.id, id -> new One());
			one.gone = false;
			if (one.bar == null || !one.bar.text.equals(bar.text)) {
				one.words = new Words(bar.text);
				one.wordsWide = Type.STRONG.width(one.words);
			}
			if (one.bar == null || one.bar.side.length() != bar.side.length()) one.sideWide = bar.side.isEmpty() ? 0 : Type.STRONG.clock(null, bar.side, 0, 0, 0);
			if (one.bar == null) one.from = one.to = bar.color;
			else if (bar.color != one.to) {
				one.from = tone(one);
				one.to = bar.color;
				one.turned = Motion.now();
			}
			one.bar = bar;
		}
	}

	private static int tone(One one) {
		return Look.mix(one.from, one.to, Motion.smooth(Motion.since(one.turned, 0.4)));
	}

	/** What they say, for the tests. */
	String words() {
		return all.values().stream().filter(o -> !o.gone).map(o -> o.bar.text.getString() + " " + o.bar.side).toList().toString();
	}

	boolean visible() {
		return !all.isEmpty();
	}

	/** Where the first one is on the screen, in real dots. */
	private float leftAt, topAt, wideAt, dot = 1;

	boolean under(double x, double y) {
		return x >= leftAt && x <= leftAt + wideAt && y >= topAt && y <= topAt + high();
	}

	float left() {
		return leftAt;
	}

	float top() {
		return topAt;
	}

	float high() {
		return HIGH * dot;
	}

	float wide() {
		return wideAt;
	}

	/** Where the widest one ends, and the last one, so something beside them can keep out of their way. In real dots. */
	float right, bottom;

	void forget() {
		right = bottom = 0;
		all.clear();
	}

	void draw(GuiGraphicsExtractor g, float screenWide, float screenHigh) {
		Taste taste = Taste.get();
		float y = taste.barX < 0 ? 4 : (screenHigh - HIGH) * taste.barY, before = Draw.alpha;
		wideAt = 0;
		right = bottom = 0;
		List<Object> over = new ArrayList<>();
		for (Map.Entry<Object, One> e : all.entrySet()) {
			One one = e.getValue();
			float here = one.here.to(one.gone ? 0 : 1);
			if (one.gone && here < 0.02f) {
				over.add(e.getKey());
				continue;
			}
			boolean side = one.sideWide > 0;
			// Only as wide as in steps, so a word that changes doesn't make it tremble.
			float needs = one.wordsWide + (side ? one.sideWide + 17 : 0) + 20;
			float w = one.wide.to(Math.clamp((float) Math.ceil(needs / 6) * 6, 108, Math.max(108, screenWide * 0.6f))), x = (screenWide - w) * (taste.barX < 0 ? 0.5f : taste.barX), at = one.y.to(y) - (1 - Motion.out(here)) * (HIGH + 10);
			Draw.alpha = before * here;
			Overlay.glass(g, x, at, w, HIGH, 7);
			int tone = tone(one);
			float middle = at + 7.5f, room = w - 20 - (side ? one.sideWide + 17 : 0);
			if (side) {
				words(g, one, x + 10, middle, room, false);
				float right = x + w - 10 - one.sideWide, pulse = one.bar.hurry ? Motion.wave(1) : 0;
				Draw.rect(g, right - 8.5f, middle - 4, 1 / (float) Type.scale, 8, 0x50FFFFFF);
				Type.STRONG.clock(g, one.bar.side, right, middle + Type.STRONG.caps() / 2, one.bar.hurry ? Look.mix(Look.BAD, 0xFFFFFFFF, pulse * 0.55f) : 0xFFE2E4E6);
			} else words(g, one, x + w / 2, middle, room, true);
			float lx = x + 9, lw = w - 18, ly = at + HIGH - 4.5f, full = Math.clamp(one.full.to(one.bar.full), 0, 1);
			Draw.round(g, lx, ly, lw, 2, 1, 0x38FFFFFF);
			if (full * lw > 1) Draw.round(g, lx, ly, Math.max(2, full * lw), 2, 1, tone);
			if (!one.gone) {
				if (wideAt == 0) {
					dot = Type.scale;
					leftAt = x * Type.scale;
					topAt = at * Type.scale;
					wideAt = w * Type.scale;
				}
				y += HIGH + 4;
				right = Math.max(right, (x + w) * Type.scale);
				bottom = y * Type.scale;
			}
		}
		over.forEach(all::remove);
		Draw.alpha = before;
	}

	private static void words(GuiGraphicsExtractor g, One one, float x, float middle, float room, boolean mid) {
		if (one.wordsWide <= room + 1) Type.STRONG.at(g, one.words, mid ? x - one.wordsWide / 2 : x, middle + Type.STRONG.caps() / 2, Look.TEXT);
		else Type.STRONG.left(g, one.words, mid ? x - room / 2 : x, middle, room, Look.TEXT);
	}
}
