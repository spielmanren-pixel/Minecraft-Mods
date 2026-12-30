package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/**
 * Smooth shapes: round corners, thin rings, shadows and light. They're put together from pictures of them, exactly on
 * the pixels of the screen, so a line can be thinner than the game's own and a corner is really round.
 */
final class Draw {
	private static final Identifier SHAPES = Identifier.fromNamespaceAndPath("matchpoint", "textures/look/shapes.png"), SOFT = Identifier.fromNamespaceAndPath("matchpoint", "textures/look/soft.png");
	/** The biggest circle in the picture, and how big the part for each kind is. */
	private static final int MOST = 48, CELL = 256;
	private static final int FULL = 0, CUT = 4;
	private static final int[] AT_X = new int[MOST + 1], AT_Y = new int[MOST + 1];

	static {
		// The same order they were drawn in, by tools/make_look.py.
		int x = 0, y = 0, row = 0;
		for (int r = MOST; r > 0; r--) {
			if (x + r > CELL) {
				x = 0;
				y += row + 1;
				row = 0;
			}
			AT_X[r] = x;
			AT_Y[r] = y;
			x += r + 1;
			row = Math.max(row, r);
		}
	}

	/** Everything is drawn this visible, for screens that come and go. */
	static float alpha = 1;

	private Draw() {
	}

	/** Exactly on a pixel of the screen. */
	static float snap(float at) {
		return Math.round(at * Type.scale) / (float) Type.scale;
	}

	static int faded(int color) {
		return alpha >= 1 ? color : color & 0xFFFFFF | Math.round((color >>> 24) * Math.max(0, alpha)) << 24;
	}

	private static int px(float at) {
		return Math.round(at * Type.scale);
	}

	/** From here on, one step is one pixel of the screen. */
	private static void pixels(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().scale(1f / Type.scale, 1f / Type.scale);
	}

	private static void piece(GuiGraphicsExtractor g, int x, int y, int w, int h, float u, float v, int uw, int vh, int color) {
		g.blit(GuiPipeline.TEXTURED, SHAPES, x, y, u, v, w, h, uw, vh, CELL * 4, CELL * 2, color);
	}

	private static void plain(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w > 0 && h > 0) piece(g, x, y, w, h, CELL * 4 - 5, CELL * 2 - 5, 1, 1, color);
	}

	/** The four corners of something, one of the kinds. */
	private static void corners(GuiGraphicsExtractor g, int kind, int x, int y, int w, int h, int r, int color, int which) {
		if (r <= 0) return;
		int from = Math.min(r, MOST), u = kind % 4 * CELL + AT_X[from], v = kind / 4 * CELL + AT_Y[from];
		if ((which & 1) != 0) piece(g, x, y, r, r, u, v, from, from, color);
		if ((which & 2) != 0) piece(g, x + w - r, y, r, r, u + from, v, -from, from, color);
		if ((which & 4) != 0) piece(g, x + w - r, y + h - r, r, r, u + from, v + from, -from, -from, color);
		if ((which & 8) != 0) piece(g, x, y + h - r, r, r, u, v + from, from, -from, color);
	}

	static final int TOP_LEFT = 1, TOP_RIGHT = 2, BOTTOM_RIGHT = 4, BOTTOM_LEFT = 8, ALL = 15, TOP = 3, BOTTOM = 12, LEFT = 9, RIGHT = 6;

	static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		int x0 = px(x), y0 = px(y);
		plain(g, x0, y0, px(x + w) - x0, px(y + h) - y0, color);
		g.pose().popMatrix();
	}

	static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
		round(g, x, y, w, h, r, color, ALL);
	}

	/** @param which corners are round */
	static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color, int which) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		int x0 = px(x), y0 = px(y), wide = px(x + w) - x0, tall = px(y + h) - y0, round = Math.min(px(r), Math.min(wide, tall) / 2);
		if (round <= 0) plain(g, x0, y0, wide, tall, color);
		else {
			corners(g, FULL, x0, y0, wide, tall, round, color, which);
			int a = (which & 1) != 0 ? round : 0, b = (which & 2) != 0 ? round : 0, c = (which & 4) != 0 ? round : 0, d = (which & 8) != 0 ? round : 0;
			plain(g, x0 + a, y0, wide - a - b, round, color);
			plain(g, x0, y0 + round, wide, tall - round * 2, color);
			plain(g, x0 + d, y0 + tall - round, wide - c - d, round, color);
		}
		g.pose().popMatrix();
	}

	static void circle(GuiGraphicsExtractor g, float x, float y, float r, int color) {
		round(g, x - r, y - r, r * 2, r * 2, r, color);
	}

	/** Only the edge of it, thinner than a pixel of the game when there's room for that. */
	static void ring(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
		ring(g, x, y, w, h, r, Type.scale >= 5 ? 2 : 1, color);
	}

	/** @param thick in pixels of the screen, 3 at most */
	static void ring(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int thick, int color) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		thick = Math.clamp(thick, 1, 3);
		pixels(g);
		int x0 = px(x), y0 = px(y), wide = px(x + w) - x0, tall = px(y + h) - y0, round = Math.min(px(r), Math.min(wide, tall) / 2);
		corners(g, thick, x0, y0, wide, tall, round, color, ALL);
		plain(g, x0 + round, y0, wide - round * 2, thick, color);
		plain(g, x0 + round, y0 + tall - thick, wide - round * 2, thick, color);
		plain(g, x0, y0 + round, thick, tall - round * 2, color);
		plain(g, x0 + wide - thick, y0 + round, thick, tall - round * 2, color);
		g.pose().popMatrix();
	}

	/** Makes the corners of a picture round, by painting over them with what's behind it. */
	static void cut(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int behind, int which) {
		behind = faded(behind);
		if (behind >>> 24 == 0) return;
		pixels(g);
		int x0 = px(x), y0 = px(y);
		corners(g, CUT, x0, y0, px(x + w) - x0, px(y + h) - y0, px(r), behind, which);
		g.pose().popMatrix();
	}

	private static void soft(GuiGraphicsExtractor g, int x, int y, int w, int h, float u, float v, int uw, int vh, int color) {
		if (w > 0 && h > 0) g.blit(GuiPipeline.TEXTURED, SOFT, x, y, u, v, w, h, uw, vh, 256, 256, color);
	}

	/** A soft shadow around something, that far out. */
	static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h, float far, int color) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		int out = px(far), in = out, x0 = px(x) - out, y0 = px(y) - out, x1 = px(x + w) + out, y1 = px(y + h) + out, c = Math.min(out + in, Math.min(x1 - x0, y1 - y0) / 2);
		int mx = x1 - x0 - c * 2, my = y1 - y0 - c * 2;
		int u = 128, v = 0, part = 60, mid = 8;
		soft(g, x0, y0, c, c, u, v, part, part, color);
		soft(g, x0 + c, y0, mx, c, u + part, v, mid, part, color);
		soft(g, x1 - c, y0, c, c, u + part + mid, v, part, part, color);
		soft(g, x0, y0 + c, c, my, u, v + part, part, mid, color);
		soft(g, x0 + c, y0 + c, mx, my, u + part, v + part, mid, mid, color);
		soft(g, x1 - c, y0 + c, c, my, u + part + mid, v + part, part, mid, color);
		soft(g, x0, y1 - c, c, c, u, v + part + mid, part, part, color);
		soft(g, x0 + c, y1 - c, mx, c, u + part, v + part + mid, mid, part, color);
		soft(g, x1 - c, y1 - c, c, c, u + part + mid, v + part + mid, part, part, color);
		g.pose().popMatrix();
	}

	/** Light with its middle there. */
	static void glow(GuiGraphicsExtractor g, float x, float y, float wide, float tall, int color) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		soft(g, px(x - wide), px(y - tall), px(wide * 2), px(tall * 2), 0, 0, 128, 128, color);
		g.pose().popMatrix();
	}

	/** Light that comes from one side and is gone at the other. */
	static void side(GuiGraphicsExtractor g, float x, float y, float w, float h, int color, boolean fromLeft) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		soft(g, px(x), px(y), px(x + w) - px(x), px(y + h) - px(y), fromLeft ? 127.5f : 0.5f, 140, fromLeft ? -127 : 127, 6, color);
		g.pose().popMatrix();
	}

	/** The same under a corner that's round at the top. */
	static void side(GuiGraphicsExtractor g, float x, float y, float w, float h, int color, boolean fromLeft, float r) {
		int shown = faded(color), round = px(r), x0 = px(x), y0 = px(y), wide = px(x + w) - x0;
		if (shown >>> 24 == 0) return;
		side(g, x, y + r, w, h - r, color, fromLeft);
		pixels(g);
		for (int i = 0; i < round; i++) {
			int in = (int) Math.ceil(round - Math.sqrt(Math.max(0, round * (double) round - (round - i - 0.5) * (round - i - 0.5))));
			float from = 127f * in / wide;
			soft(g, fromLeft ? x0 + in : x0, y0 + i, wide - in, 1, fromLeft ? 127.5f - from : 0.5f, 140, fromLeft ? -Math.round(127 - from) : Math.round(127 - from), 6, shown);
		}
		g.pose().popMatrix();
	}

	/** A band of light, brightest in its middle. */
	static void shine(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
		color = faded(color);
		if (color >>> 24 == 0) return;
		pixels(g);
		soft(g, px(x), px(y), px(w), px(h), 0, 172, 128, 6, color);
		g.pose().popMatrix();
	}

	/** A line in any direction. @param thick in pixels of the screen */
	static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float thick, int color) {
		color = faded(color);
		float dx = (x1 - x0) * Type.scale, dy = (y1 - y0) * Type.scale, far = (float) Math.sqrt(dx * dx + dy * dy);
		if (color >>> 24 == 0 || far < 0.01f) return;
		pixels(g);
		g.pose().translate(x0 * Type.scale, y0 * Type.scale);
		g.pose().rotate((float) Math.atan2(dy, dx) - (float) Math.PI / 2);
		// Drawn eight times as big and then made smaller, because pictures only come in whole sizes.
		g.pose().scale(0.125f, 0.125f);
		int wide = Math.round((thick + 1.4f) * 8);
		soft(g, -wide / 2, 0, wide, Math.round(far * 8), 0, 204, 64, 6, color);
		g.pose().popMatrix();
	}

	/** From one color at the top to another at the bottom. */
	static void down(GuiGraphicsExtractor g, float x, float y, float w, float h, int top, int bottom) {
		pixels(g);
		g.fillGradient(px(x), px(y), px(x + w), px(y + h), faded(top), faded(bottom));
		g.pose().popMatrix();
	}

	/** Nothing is drawn outside of this until {@link GuiGraphicsExtractor#disableScissor}. */
	static void only(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		pixels(g);
		g.enableScissor(px(x), px(y), px(x + w), px(y + h));
		g.pose().popMatrix();
	}
}
