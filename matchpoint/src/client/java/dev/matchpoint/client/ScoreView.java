package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The score at the side of the screen. Everyone keeps their own line, so whoever passes someone glides past them, and
 * a number that changes lights up for a moment.
 */
final class ScoreView {
	/** @param key whose line it is, @param face whose face goes in front of it, or null, @param mine it's about you */
	record Line(String key, Component name, Component value, String face, boolean mine) {
	}

	private static final float ROW = 12.5f, HEAD = 23, PAD = 9;

	private static final class Row {
		Line line;
		Words name, value;
		float nameWide, valueWide;
		String said = "";
		double lit = -10;
		boolean gone;
		final Motion.Glide y = new Motion.Glide(0.22), here = new Motion.Glide(0.18, 0);
	}

	private final Map<String, Row> rows = new LinkedHashMap<>();
	private final Motion.Glide shown = new Motion.Glide(0.3, 0), wide = new Motion.Glide(0.25), high = new Motion.Glide(0.25);
	private Words title = new Words(Component.empty());
	private float titleWide;
	private boolean on, faces;

	/** What it says now, from top to bottom. Null when there's no score at all. */
	void show(Component heading, List<Line> lines) {
		on = heading != null;
		if (!on) return;
		title = new Words(heading);
		// The game's light blue means nothing. Another color does, like the yellow of Bed Wars.
		if (title.color(0) == Words.soft(0x55FFFF)) title = title.plain();
		titleWide = Type.TITLE.width(title);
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
				row.name = new Words(line.name);
				row.nameWide = Type.BODY.width(row.name);
			}
			if (row.line == null || !row.line.value.equals(line.value)) {
				row.value = new Words(line.value);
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

	/** How high it is now, and where it begins, so nothing else gets in its way. */
	float top(float screen) {
		return Math.max(8, screen * 0.47f - high.at() / 2);
	}

	float wide() {
		return wide.at() + 7;
	}

	void draw(GuiGraphicsExtractor g, float screenWide, float screenHigh) {
		float here = shown.to(on ? 1 : 0);
		if (here < 0.01f) {
			if (!on) rows.clear();
			return;
		}
		float needs = titleWide + 4, y = HEAD;
		for (String key : order) {
			Row row = rows.get(key);
			if (row == null) continue;
			if (key.equals("~gap")) {
				row.y.to(y);
				y += 6;
				continue;
			}
			boolean side = key.startsWith("~side");
			if (side && y > HEAD) y += 3;
			row.y.to(y);
			y += ROW;
			needs = Math.max(needs, row.nameWide + row.valueWide + 14 + (indent(row)));
		}
		float w = wide.to(Math.clamp(needs + PAD * 2, 104, Math.max(104, screenWide * 0.34f))), h = high.to(y + 6), top = top(screenHigh), x = screenWide - (w + 7) * Motion.out(here);
		float before = Draw.alpha;
		Draw.alpha = before * here;
		Overlay.glass(g, x, top, w, h, 8);
		int accent = Look.accent();
		Type.TITLE.at(g, title, x + PAD, top + 11.5f + Type.TITLE.caps() / 2, Look.TEXT);
		Draw.side(g, x + PAD, top + 20, w - PAD * 2, 1, Look.fade(accent, 0.9f), true);
		for (Iterator<Map.Entry<String, Row>> i = rows.entrySet().iterator(); i.hasNext();) {
			Map.Entry<String, Row> e = i.next();
			Row row = e.getValue();
			float in = row.here.to(row.gone ? 0 : 1);
			if (row.gone && in < 0.02f) {
				i.remove();
				continue;
			}
			line(g, e.getKey(), row, x + (1 - in) * 10, top + row.y.at(), w, before * here * in);
		}
		Draw.alpha = before;
	}

	private float indent(Row row) {
		return faces && row.line.face != null ? 13 : 0;
	}

	private void line(GuiGraphicsExtractor g, String key, Row row, float x, float y, float w, float alpha) {
		Draw.alpha = alpha;
		if (key.equals("~gap")) {
			Draw.rect(g, x + PAD, y + 2.5f, w - PAD * 2, 1 / (float) Type.scale, 0x38FFFFFF);
			return;
		}
		float lit = 1 - Motion.since(row.lit, 0.9), middle = y + ROW / 2;
		if (row.line.mine) Draw.round(g, x + 4, y, w - 8, ROW, Look.ROUND, Look.fade(Look.accent(), 0.22f));
		if (lit > 0) Draw.round(g, x + 4, y, w - 8, ROW, Look.ROUND, Look.fade(0xFFFFFFFF, 0.28f * lit * lit));
		float at = x + PAD, in = indent(row);
		if (in > 0) Look.face(g, row.line.face, at, middle - 4.5f, 9);
		boolean side = key.startsWith("~side");
		Type type = side ? Type.STRONG : Type.BODY;
		float room = w - PAD * 2 - in - row.valueWide - 6;
		if (row.nameWide <= room + 0.5f) type.at(g, row.name, at + in, middle + type.caps() / 2, Look.TEXT);
		else type.left(g, row.name, at + in, middle, room, Look.TEXT);
		Type.BODY.at(g, row.value, x + w - PAD - row.valueWide, middle + Type.BODY.caps() / 2, Look.TEXT);
	}
}
