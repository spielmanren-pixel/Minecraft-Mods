package dev.matchpoint.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Everyone who's here, while Tab is held: faces, names, hearts and how good their connection is. */
final class TabView {
	/** @param health in half hearts, or -1, @param ping in milliseconds */
	record Person(String id, Component name, int health, int ping, boolean watching, boolean mine) {
	}

	private static final float ROW = 14, GAP = 3;
	private final Motion.Glide here = new Motion.Glide(0.14, 0);
	private List<Person> people = List.of();
	private List<Words> names = List.of();
	private List<FormattedCharSequence> above = List.of(), below = List.of();
	private float widest;
	private boolean on;

	void show(List<Person> people, Component header, Component footer) {
		on = true;
		if (!people.equals(this.people)) {
			this.people = people;
			names = people.stream().map(p -> new Words(p.name)).toList();
			widest = 0;
			for (Words name : names) widest = Math.max(widest, Type.BODY.width(name));
		}
		above = lines(header);
		below = lines(footer);
	}

	private static List<FormattedCharSequence> lines(Component text) {
		if (text == null || text.getString().isBlank()) return List.of();
		return Type.BODY.font.split(text, 330).stream().map(line -> (FormattedCharSequence) new Words(line)).toList();
	}

	void close() {
		on = false;
	}

	boolean visible() {
		return on || here.at() > 0.01f;
	}

	void draw(GuiGraphicsExtractor g, float wide, float high) {
		float in = here.to(on ? 1 : 0), before = Draw.alpha;
		if (in < 0.01f || people.isEmpty()) return;
		int columns = Math.clamp((people.size() + 9) / 10, 1, 4), rows = (people.size() + columns - 1) / columns;
		float cell = Math.clamp(widest + 82, 150, Math.max(150, (wide - 60) / columns)), w = columns * (cell + GAP) - GAP + 18;
		float words = 0;
		for (FormattedCharSequence line : above) words = Math.max(words, Type.BODY.width(line));
		for (FormattedCharSequence line : below) words = Math.max(words, Type.BODY.width(line));
		w = Math.min(wide - 20, Math.max(w, words + 26));
		float head = above.isEmpty() ? 9 : above.size() * 12 + 14, foot = below.isEmpty() ? 9 : below.size() * 11 + 14, h = head + rows * (ROW + GAP) - GAP + foot;
		float x = (wide - w) / 2, y = 36 - (1 - Motion.out(in)) * 12;
		Draw.alpha = before * in;
		Draw.shadow(g, x, y + 4, w, h, 18, 0xA0000000);
		Draw.round(g, x, y, w, h, Look.ROUND, 0xE0101113);
		Draw.ring(g, x, y, w, h, Look.ROUND, 0x30FFFFFF);
		for (int i = 0; i < above.size(); i++) Type.STRONG.at(g, above.get(i), wide / 2 - Type.STRONG.width(above.get(i)) / 2, y + 16 + i * 12, Look.TEXT);
		float inner = (w - 18 - (columns - 1) * GAP) / columns;
		for (int i = 0; i < people.size(); i++) {
			float cx = x + 9 + i / rows * (inner + GAP), cy = y + head + i % rows * (ROW + GAP);
			person(g, people.get(i), names.get(i), cx, cy, inner, before * in);
		}
		Draw.alpha = before * in;
		for (int i = 0; i < below.size(); i++) Type.BODY.at(g, below.get(i), wide / 2 - Type.BODY.width(below.get(i)) / 2, y + h - foot + 15 + i * 11, 0xFFBCBEC2);
		Draw.alpha = before;
	}

	private static void person(GuiGraphicsExtractor g, Person p, Words name, float x, float y, float w, float alpha) {
		float middle = y + ROW / 2;
		Draw.alpha = alpha * (p.watching ? 0.55f : 1);
		Draw.round(g, x, y, w, ROW, Look.ROUND, p.mine ? Look.fade(Look.accent(), 0.24f) : 0x16FFFFFF);
		Look.face(g, p.id, x + 3, middle - 5, 10);
		Type.BODY.left(g, name, x + 17, middle, w - 76, Look.TEXT);
		if (p.watching) Type.icon(g, Glyph.EYE, x + w - 30, middle, Look.QUIET);
		else if (p.health >= 0) {
			String hearts = p.health % 2 == 0 ? String.valueOf(p.health / 2) : p.health / 2 + ".5";
			Type.STRONG.right(g, hearts, x + w - 31, middle, 30, p.health <= 6 ? Look.BAD : Look.TEXT);
			Type.BODY.at(g, "\u2764", x + w - 29, middle + Type.BODY.caps() / 2, Look.BAD);
		}
		int bars = p.ping < 0 ? 0 : p.ping < 150 ? 4 : p.ping < 300 ? 3 : p.ping < 600 ? 2 : 1, color = bars >= 3 ? Look.GOOD : bars == 2 ? Look.GOLD : Look.BAD;
		for (int i = 0; i < 4; i++) Draw.rect(g, x + w - 14 + i * 2.5f, middle + 4 - (2 + i * 2), 1.5f, 2 + i * 2, i < bars ? color : 0x40FFFFFF);
	}
}
