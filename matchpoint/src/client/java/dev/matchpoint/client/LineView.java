package dev.matchpoint.client;

import dev.matchpoint.Mark;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The words above the hotbar, in a pill of their own. Something that just happened jumps in. */
final class LineView {
	private Words words;
	private String said = "";
	private float wide;
	private final Motion.Glide w = new Motion.Glide(0.16), here = new Motion.Glide(0.12, 0);
	private double came = -10;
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
		boolean before = moment, fresh = words == null;
		moment = "moment".equals(Mark.of(now));
		String says = now.getString();
		// A number that only counts on doesn't make it jump.
		if (fresh || moment && (!before || !letters(says).equals(letters(said)))) came = Motion.now();
		said = says;
		words = new Words(now);
		wide = Type.STRONG.width(words);
		if (fresh) w.jump(wide + 22);
	}

	private static String letters(String text) {
		return text.replaceAll("[0-9]", "");
	}

	/** What it says, for the tests. */
	String words() {
		return words == null ? "" : said;
	}

	boolean visible() {
		return on || here.at() > 0.01f;
	}

	void forget() {
		words = null;
		text = null;
		on = false;
		here.jump(0);
	}

	/** @param y the middle of the line */
	void draw(GuiGraphicsExtractor g, float x, float y, float room) {
		float shown = here.to(on ? 1 : 0), before = Draw.alpha;
		if (shown < 0.01f || words == null) {
			if (!on) words = null;
			return;
		}
		float now = w.to(wide + 22), t = Motion.since(came, 0.22);
		float size = Math.min(1, room / Math.max(1, wide + 22)) * (moment && !Motion.calm ? 1 + 0.10f * (1 - t) * (1 - t) : 1);
		g.pose().pushMatrix();
		g.pose().translate(size == 1 ? Draw.snap(x) : x, size == 1 ? Draw.snap(y) : y);
		g.pose().scale(size, size);
		Draw.alpha = before * shown;
		Overlay.glass(g, Draw.snap(-now / 2), Draw.snap(-8.5f), now, 17, 8);
		Draw.alpha = before * shown * Math.min(1, 0.35f + t);
		Type.STRONG.at(g, words, -wide / 2, Type.STRONG.caps() / 2, Look.TEXT);
		g.pose().popMatrix();
		Draw.alpha = before;
	}
}
