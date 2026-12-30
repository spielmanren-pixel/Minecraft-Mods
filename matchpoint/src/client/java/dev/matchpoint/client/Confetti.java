package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Paper in many colors that flies up from both sides and comes down again. Where each piece is only depends on the time. */
final class Confetti {
	private static final int[] COLORS = {Look.GOLD, Look.GOOD, 0xFF55A5DF, 0xFFD07FD6, Look.BAD, 0xFFFFFFFF};
	private static final double LASTS = 4.2;
	private final double began;
	private final int pieces;

	Confetti(double began, int pieces) {
		this.began = began;
		this.pieces = pieces;
	}

	private static float random(int i, int salt) {
		int h = i * 0x9E3779B1 ^ salt * 0x85EBCA77;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		return (h & 0xFFFF) / 65535f;
	}

	boolean over() {
		return Motion.calm || Motion.now() - began > LASTS;
	}

	void draw(GuiGraphicsExtractor g, int width, int height, int tone) {
		float t = (float) (Motion.now() - began);
		if (over() || t < 0) return;
		for (int i = 0; i < pieces; i++) {
			float own = t - random(i, 1) * 0.35f;
			if (own <= 0) continue;
			boolean left = i % 2 == 0;
			// Thrown up fast, slowed by the air, then it sinks and sways.
			float slow = (1 - (float) Math.exp(-own * 2.6f)) / 2.6f, speed = 0.55f + random(i, 2) * 0.85f, side = 0.35f + random(i, 3) * 0.95f;
			float x = (left ? -6 : width + 6) + (left ? 1 : -1) * side * width * 0.95f * slow + (float) Math.sin(own * (2 + random(i, 4) * 2) + i) * 7;
			float y = height * (0.92f - speed * 2.1f * slow) + 34 * own * own * (0.6f + random(i, 5) * 0.5f);
			if (y > height + 6) continue;
			float turn = own * (3 + random(i, 6) * 6) * (left ? 1 : -1), flip = (float) Math.cos(own * (5 + random(i, 7) * 7)), size = 2.4f + random(i, 8) * 2.4f;
			int color = i % 5 == 0 ? tone : COLORS[i % COLORS.length];
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().rotate(turn);
			g.pose().scale(1, Math.max(0.15f, Math.abs(flip)));
			Draw.rect(g, -size, -size * 0.6f, size * 2, size * 1.2f, Look.fade(Look.mix(color, 0xFF000000, flip < 0 ? 0.25f : 0), (float) Math.clamp((LASTS - t) / 0.8, 0, 1)));
			g.pose().popMatrix();
		}
	}
}
