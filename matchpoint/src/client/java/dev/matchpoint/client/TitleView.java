package dev.matchpoint.client;

import dev.matchpoint.Mark;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Big words in the middle of the screen. A countdown, the start, a win and an alarm each come in their own way. */
final class TitleView {
	private Component title, subtitle;
	private Words big = new Words(Component.empty()), small = new Words(Component.empty());
	private String kind = "";
	private float bigWide, smallWide;
	private Type type = Type.HERO;
	private int tone;
	/** When it came, how long it stays altogether, and when it was taken away early. */
	private double began = -100, stays, cut = -1;
	private Confetti confetti;

	/** New words. @param seconds how long they're there, with coming and going */
	void show(Component title, Component subtitle, double seconds) {
		this.title = title;
		this.subtitle = subtitle;
		String said = Mark.of(title);
		kind = said == null || title.getString().isEmpty() ? "" : said;
		big = new Words(title);
		type = kind.equals(Mark.COUNT) || kind.equals(Mark.GO) ? Type.HUGE : Type.HERO;
		bigWide = title.getString().isEmpty() ? 0 : type.width(big);
		tone = big.color(Look.TEXT);
		under(subtitle);
		began = Motion.now();
		stays = seconds;
		cut = -1;
		confetti = kind.equals(Mark.WIN) ? new Confetti(began + 0.1, 90) : null;
	}

	/** Other small words under the same big ones. */
	void under(Component subtitle) {
		this.subtitle = subtitle;
		small = new Words(subtitle);
		smallWide = subtitle.getString().isEmpty() ? 0 : Type.TITLE.width(small);
	}

	/** They go now. */
	void gone() {
		if (cut < 0) cut = Motion.now();
	}

	void forget() {
		began = -100;
		confetti = null;
	}

	boolean visible() {
		double now = Motion.now();
		return now - began < stays && (cut < 0 || now - cut < 0.15) || confetti != null && !confetti.over();
	}

	/** What it says, for the tests. */
	String words() {
		return title.getString() + "/" + subtitle.getString();
	}

	String kind() {
		return kind;
	}

	/** @param side how much is taken at the right */
	void draw(GuiGraphicsExtractor g, float wide, float high, float side) {
		double now = Motion.now();
		if (confetti != null) {
			if (confetti.over()) confetti = null;
			else confetti.draw(g, Math.round(wide), Math.round(high), Look.GOLD);
		}
		float t = (float) (now - began);
		if (t >= stays || cut >= 0 && now - cut >= 0.15) return;
		float leaves = (float) Math.min(1, (stays - t) / 0.28), before = Draw.alpha;
		if (cut >= 0) leaves = Math.min(leaves, 1 - (float) ((now - cut) / 0.15));
		if (Motion.calm) leaves = 1;
		float x = wide / 2, y = high * 0.34f;
		switch (kind) {
			case Mark.COUNT -> count(g, x, y, t, leaves, wide - side * 2);
			case Mark.GO -> go(g, x, y, t, leaves, wide - side * 2);
			default -> words(g, x, y, t, leaves, wide - side * 2);
		}
		Draw.alpha = before;
	}

	/** A number in a ring that runs out within its second. */
	private void count(GuiGraphicsExtractor g, float x, float y, float t, float leaves, float room) {
		float in = Motion.calm ? 1 : Motion.out(t / 0.2f), whole = Draw.alpha, size = Motion.mix(1.9f, 1, in) * Motion.mix(0.86f, 1, leaves);
		Draw.alpha = whole * in * leaves;
		Draw.glow(g, x, y, 74, 74, 0xA0000000);
		Draw.glow(g, x, y, 60, 60, Look.fade(tone, 0.28f * (1 - Math.min(1, t * 1.4f))));
		float left = Math.clamp(1 - t, 0, 1), r = 33;
		arc(g, x, y, r, 0, 1, 2.5f, 0x30FFFFFF);
		arc(g, x, y, r, 0, left, 3.5f, tone);
		scaled(g, big, type, bigWide, x, y, size, tone);
		sub(g, x, y + 52, t, leaves, whole, room);
	}

	/** It bursts out, and a wave goes through everything. */
	private void go(GuiGraphicsExtractor g, float x, float y, float t, float leaves, float room) {
		float whole = Draw.alpha, size = Motion.calm ? 1 : 0.5f + 0.5f * Motion.back(t / 0.3f);
		if (!Motion.calm) for (int i = 0; i < 2; i++) {
			float out = Math.clamp((t - i * 0.09f) / 0.65f, 0, 1);
			if (out <= 0 || out >= 1) continue;
			Draw.alpha = whole * (1 - out) * (1 - out);
			arc(g, x, y, 22 + 190 * Motion.out(out), 0, 1, 5 - 3 * out, i == 0 ? tone : 0xFFFFFFFF);
		}
		Draw.alpha = whole * Math.min(1, t / 0.08f) * leaves;
		if (Motion.calm) Draw.alpha = whole * leaves;
		Draw.glow(g, x, y, bigWide * 0.9f + 30, 60, 0x90000000);
		Draw.glow(g, x, y, bigWide + 40, 70, Look.fade(tone, 0.5f * (1 - Math.min(1, t / 0.5f))));
		scaled(g, big, type, bigWide, x, y, size * Motion.mix(1.15f, 1, leaves), tone);
		sub(g, x, y + 42, t, leaves, whole, room);
	}

	private void words(GuiGraphicsExtractor g, float x, float y, float t, float leaves, float wide) {
		float whole = Draw.alpha, in = Motion.calm ? 1 : Motion.out(t / 0.24f);
		boolean won = kind.equals(Mark.WIN), alarm = kind.equals(Mark.ALARM);
		if (bigWide > 0) {
			// Beside the score there's less room in a small window. Smaller letters look better there than squeezed ones.
			Type now = bigWide > wide - 24 ? Type.HEAD : type;
			float big = now == type ? bigWide : now.width(this.big), fits = Math.min(1, Math.max(120, wide - 24) / big), size = (alarm ? Motion.mix(1.5f, 1, in) : won && !Motion.calm ? 0.7f + 0.3f * Motion.back(t / 0.4f) : Motion.mix(1.14f, 1, in)) * fits;
			float shake = alarm && !Motion.calm ? (float) Math.sin(t * 60) * 4 * Math.max(0, 1 - t / 0.45f) : 0;
			Draw.alpha = whole * in * leaves;
			Draw.glow(g, x, y + 4, big * fits * 0.72f + 46, 44, 0xB0000000);
			if (won || alarm) Draw.glow(g, x, y, big * fits * 0.75f + 40, 40, Look.fade(tone, won ? 0.20f + 0.12f * Motion.wave(1.6) : 0.35f * Math.max(0, 1 - t)));
			if (won) {
				// Two lines run outwards from the name.
				float far = 26 + 54 * Motion.out(Math.clamp((t - 0.12f) / 0.6f, 0, 1)), side = big * fits / 2 + 12;
				Draw.side(g, x + side, y - 0.5f, far, 1.5f, tone, true);
				Draw.side(g, x - side - far, y - 0.5f, far, 1.5f, tone, false);
			}
			scaled(g, this.big, now, big, x + shake, y, size, tone);
		}
		sub(g, x, bigWide <= 0 ? y + 14 : bigWide > wide - 24 ? y + 21 : y + 27, t, leaves, whole, wide);
	}

	private void sub(GuiGraphicsExtractor g, float x, float y, float t, float leaves, float whole, float room) {
		if (smallWide <= 0) return;
		boolean alone = bigWide <= 0;
		float in = Motion.calm ? 1 : Motion.out(Math.clamp((t - (alone ? 0 : 0.09f)) / 0.24f, 0, 1));
		Draw.alpha = whole * in * leaves;
		Type type = smallWide > Math.max(120, room - 30) ? Type.STRONG : Type.TITLE;
		float wide = type == Type.TITLE ? smallWide : type.width(small), w = wide + 26, at = y + (1 - in) * 7;
		if (alone) Overlay.glass(g, x - w / 2, at - 11, w, 22, 9);
		else Draw.glow(g, x, at, wide * 0.62f + 24, 16, 0x9A000000);
		type.at(g, small, x - wide / 2, at + type.caps() / 2, 0xFFECEDEF);
	}

	/** Words around a middle, a bit bigger or smaller. */
	private static void scaled(GuiGraphicsExtractor g, Words words, Type type, float wide, float x, float y, float size, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		float shade = Draw.alpha;
		Draw.alpha = shade * 0.45f;
		type.at(g, words.plain(), -wide / 2, type.caps() / 2 + 1.5f, 0xFF000000);
		Draw.alpha = shade;
		type.at(g, words, -wide / 2, type.caps() / 2, color);
		g.pose().popMatrix();
	}

	/** A part of a circle, from the top and to the right. @param from from 0 to 1, @param thick in pixels of the screen */
	static void arc(GuiGraphicsExtractor g, float x, float y, float r, float from, float to, float thick, int color) {
		if (to - from < 0.004f) return;
		int steps = Math.max(3, Math.round((to - from) * Math.clamp(r * 1.5f, 28, 110)));
		float px = 0, py = 0;
		for (int i = 0; i <= steps; i++) {
			double angle = (from + (to - from) * i / steps) * Math.TAU - Math.PI / 2;
			float nx = x + (float) Math.cos(angle) * r, ny = y + (float) Math.sin(angle) * r;
			if (i > 0) Draw.line(g, px, py, nx, ny, thick * Type.scale / 2f, color);
			px = nx;
			py = ny;
		}
	}
}
