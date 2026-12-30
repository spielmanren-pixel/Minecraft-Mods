package dev.matchpoint.client;

import dev.matchpoint.Mark;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The words above the hotbar. Each thing has a pill of its own, and something that just happened jumps in. */
final class LineView {
	private static final class Pill {
		Words words;
		String said = "";
		float wide;
		final Motion.Glide w = new Motion.Glide(0.16), x = new Motion.Glide(0.18);
		double came = -10;
	}

	private final List<Pill> pills = new ArrayList<>();
	private final Motion.Glide here = new Motion.Glide(0.12, 0);
	private Component text;
	private boolean on, moment;

	/** @param now what it says, or null for nothing */
	void show(Component now) {
		on = now != null && !now.getString().isEmpty();
		if (!on || now.equals(text)) {
			if (!on) text = null;
			return;
		}
		text = now;
		boolean before = moment;
		moment = "moment".equals(Mark.of(now));
		List<Component> parts = Mark.has(now, Mark.NEXT) ? List.of(Mark.part(now, Mark.NEXT, true), Mark.part(now, Mark.NEXT, false)) : inside(now);
		while (pills.size() > parts.size()) pills.removeLast();
		for (int i = 0; i < parts.size(); i++) {
			boolean fresh = i >= pills.size();
			if (fresh) pills.add(new Pill());
			Pill pill = pills.get(i);
			String said = parts.get(i).getString();
			// A number that only counts on doesn't make it jump.
			if (fresh || moment && (!before || !letters(said).equals(letters(pill.said)))) pill.came = Motion.now();
			pill.said = said;
			pill.words = new Words(parts.get(i));
			pill.wide = Type.STRONG.width(pill.words);
		}
	}

	/** Two things next to each other are one step deeper when something else was said about them. */
	private static List<Component> inside(Component now) {
		for (Component part : now.getSiblings()) if (Mark.has(part, Mark.NEXT)) return List.of(Mark.part(part, Mark.NEXT, true), Mark.part(part, Mark.NEXT, false));
		return List.of(now);
	}

	private static String letters(String text) {
		return text.replaceAll("[0-9]", "");
	}

	/** What it says, for the tests. */
	String words() {
		return pills.stream().map(p -> p.said).toList().toString();
	}

	boolean visible() {
		return on || here.at() > 0.01f;
	}

	void forget() {
		pills.clear();
		text = null;
		on = false;
		here.jump(0);
	}

	/** @param y the middle of the line */
	void draw(GuiGraphicsExtractor g, float x, float y, float room) {
		float shown = here.to(on ? 1 : 0), before = Draw.alpha;
		if (shown < 0.01f) {
			if (!on) pills.clear();
			return;
		}
		float all = -5;
		for (Pill pill : pills) all += pill.wide + 22 + 5;
		float at = x - all / 2, fits = Math.min(1, room / Math.max(1, all));
		g.pose().pushMatrix();
		if (fits < 1) {
			g.pose().translate(x, y);
			g.pose().scale(fits, fits);
			g.pose().translate(-x, -y);
		}
		for (Pill pill : pills) {
			float w = pill.w.to(pill.wide + 22), px = pill.x.to(at + (pill.wide + 22) / 2), t = Motion.since(pill.came, 0.22), size = moment && !Motion.calm ? 1 + 0.10f * (1 - t) * (1 - t) : 1;
			g.pose().pushMatrix();
			g.pose().translate(size == 1 ? Draw.snap(px) : px, size == 1 ? Draw.snap(y) : y);
			g.pose().scale(size, size);
			Draw.alpha = before * shown;
			Overlay.glass(g, Draw.snap(-w / 2), Draw.snap(-8.5f), w, 17, 8);
			Draw.alpha = before * shown * Math.min(1, 0.35f + t);
			Type.STRONG.at(g, pill.words, -pill.wide / 2, Type.STRONG.caps() / 2, Look.TEXT);
			g.pose().popMatrix();
			at += pill.wide + 22 + 5;
		}
		g.pose().popMatrix();
		Draw.alpha = before;
	}
}
