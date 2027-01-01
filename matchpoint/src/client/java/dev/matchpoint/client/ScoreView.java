package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The score at the side of the screen. It looks like the game's own, but everyone keeps their own line, so whoever
 * passes someone glides past them, and a number that changes lights up for a moment.
 */
final class ScoreView {
	/** @param key whose line it is, @param face whose face goes in front of it, or null, @param mine it's about you */
	record Line(String key, Component name, Component value, String face, boolean mine) {
	}

	private static final float ROW = 9, HEAD = 11, PAD = 2;

	private static final class Row {
		Line line;
		FormattedCharSequence name, value;
		float nameWide, valueWide;
		String said = "";
		double lit = -10;
		boolean gone;
		final Motion.Glide y = new Motion.Glide(0.22), here = new Motion.Glide(0.18, 0);
	}

	private final Map<String, Row> rows = new LinkedHashMap<>();
	private final Motion.Glide shown = new Motion.Glide(0.3, 0), wide = new Motion.Glide(0.25), high = new Motion.Glide(0.25);
	private FormattedCharSequence title = FormattedCharSequence.EMPTY;
	private float titleWide;
	private boolean on, faces;

	/** What it says now, from top to bottom. Null when there's no score at all. */
	void show(Component heading, List<Line> lines) {
		on = heading != null;
		if (!on) return;
		title = heading.getVisualOrderText();
		titleWide = Type.BODY.width(title);
		faces = lines.stream().anyMatch(l -> l.face != null);
		List<String> now = new ArrayList<>();
		for (Line line : lines) {
			now.add(line.key);
			Row row = rows.computeIfAbsent(line.key, k -> new Row());
			row.gone = false;
			String value = line.value.getString();
			if (row.line != null && !value.equals(row.said) && !line.key.equals("~next")) row.lit = Motion.now();
			row.said = value;
			if (row.line == null || !row.line.name.equals(line.name)) {
				row.name = line.name.getVisualOrderText();
				row.nameWide = Type.BODY.width(row.name);
			}
			if (row.line == null || !row.line.value.equals(line.value)) {
				row.value = line.value.getVisualOrderText();
				row.valueWide = Type.BODY.width(row.value);
			}
			row.line = line;
		}
		for (Map.Entry<String, Row> e : rows.entrySet()) e.getValue().gone = !now.contains(e.getKey());
		order = now;
	}

	private List<String> order = List.of();

	boolean visible() {
		return on || shown.at() > 0.01f;
	}

	/** Forgets everything, so the next game begins with a fresh one. */
	void forget() {
		rows.clear();
		on = false;
		shown.jump(0);
	}

	/** Where it is on the screen now, in real dots. */
	private float leftAt, topAt, wideAt, highAt, screenAt = 1;

	/** Whether it's on the right, where other things have to keep out of its way. */
	boolean aside() {
		return leftAt > screenAt / 2;
	}

	/** Where it begins, in the size something else is drawn in. */
	float top() {
		return topAt / Type.scale;
	}

	/** How much room it takes on the right. */
	float wide() {
		return aside() ? (screenAt - leftAt) / Type.scale : 0;
	}

	float left() {
		return leftAt;
	}

	float topDots() {
		return topAt;
	}

	float wideDots() {
		return wideAt;
	}

	float high() {
		return highAt;
	}

	boolean under(double x, double y) {
		return x >= leftAt && x <= leftAt + wideAt && y >= topAt && y <= topAt + highAt;
	}

	/** Draws it the way the game does: the same letters, rows and dark ground. */
	void draw(GuiGraphicsExtractor g, float screenWide, float screenHigh) {
		float here = shown.to(on ? 1 : 0);
		if (here < 0.01f) {
			if (!on) rows.clear();
			return;
		}
		float needs = titleWide, y = HEAD;
		for (String key : order) {
			Row row = rows.get(key);
			if (row == null) continue;
			row.y.to(y);
			y += ROW;
			needs = Math.max(needs, row.nameWide + (row.valueWide > 0 ? row.valueWide + 8 : 0) + indent(row));
		}
		Taste taste = Taste.get();
		float w = wide.to(needs + PAD * 2), h = high.to(y), x, top;
		if (taste.scoreX < 0) {
			x = screenWide - w - 1;
			top = Math.max(1, screenHigh / 2 - (h - HEAD) * 2 / 3 - HEAD);
		} else {
			x = (screenWide - w) * taste.scoreX;
			top = (screenHigh - h) * taste.scoreY;
		}
		leftAt = x * Type.scale;
		topAt = top * Type.scale;
		wideAt = w * Type.scale;
		highAt = h * Type.scale;
		screenAt = screenWide * Type.scale;
		x += (aside() ? 1 : -1) * (w + 3) * (1 - Motion.out(here));
		float before = Draw.alpha;
		Draw.alpha = before * here;
		Draw.rect(g, x, top, w, HEAD - 1, 0x66000000);
		Draw.rect(g, x, top + HEAD - 1, w, h - HEAD + 1, 0x4D000000);
		Type.BODY.at(g, title, x + (w - titleWide) / 2, top + 8, 0xFFFFFFFF);
		for (Iterator<Map.Entry<String, Row>> i = rows.entrySet().iterator(); i.hasNext();) {
			Map.Entry<String, Row> e = i.next();
			Row row = e.getValue();
			float in = row.here.to(row.gone ? 0 : 1);
			if (row.gone && in < 0.02f) {
				i.remove();
				continue;
			}
			line(g, row, x, top + row.y.at(), w, before * here * in);
		}
		Draw.alpha = before;
	}

	private float indent(Row row) {
		return faces && row.line.face != null ? 10 : 0;
	}

	private void line(GuiGraphicsExtractor g, Row row, float x, float y, float w, float alpha) {
		Draw.alpha = alpha;
		float lit = 1 - Motion.since(row.lit, 0.9);
		if (row.line.mine) Draw.rect(g, x, y, w, ROW, 0x26FFFFFF);
		if (lit > 0) Draw.rect(g, x, y, w, ROW, Look.fade(0xFFFFFFFF, 0.28f * lit * lit));
		float in = indent(row);
		if (in > 0) Look.face(g, row.line.face, x + PAD, y, 8);
		Type.BODY.at(g, row.name, x + PAD + in, y + 7, 0xFFFFFFFF);
		if (row.valueWide > 0) Type.BODY.at(g, row.value, x + w - PAD - row.valueWide, y + 7, 0xFFFFFFFF);
	}
}
