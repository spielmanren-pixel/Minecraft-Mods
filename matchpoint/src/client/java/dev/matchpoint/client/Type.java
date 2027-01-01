package dev.matchpoint.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * The game's own letters, in the sizes the mod's screens use. A dot of a letter always covers whole pixels of the
 * window, so they stay as sharp as they are everywhere else in the game.
 */
enum Type {
	SMALL(9, 1), LABEL(9, 1), BODY(9, 1), STRONG(9, 1), TITLE(11, 1.25f), HEAD(16, 1.8f), HERO(27, 3), HUGE(43, 4.8f);

	/** How many pixels of the screen one of the interface's is right now. */
	static int scale = 2;

	/** How high a line of it is, in pixels of the interface. */
	final int size;
	private final float times;

	Type(int size, float times) {
		this.size = size;
		this.times = times;
	}

	static Font font() {
		return Minecraft.getInstance().font;
	}

	/** How many pixels of the interface a dot of these letters is. */
	float dot() {
		return times == 1 ? 1 : Math.max(scale, Math.round(scale * times)) / (float) scale;
	}

	/** The biggest letters that still fit, from these down. */
	Type fit(Component text, float room) {
		Type type = this;
		while (type.width(text) > room && type.smaller() != type) type = type.smaller();
		return type;
	}

	Type fit(String text, float room) {
		return fit(Component.literal(text), room);
	}

	private Type smaller() {
		return switch (this) {
			case HUGE -> HERO;
			case HERO -> HEAD;
			case HEAD -> TITLE;
			case TITLE -> STRONG;
			default -> this;
		};
	}

	float width(FormattedCharSequence text) {
		return font().getSplitter().stringWidth(text) * dot();
	}

	float width(Component text) {
		return width(text.getVisualOrderText());
	}

	float width(String text) {
		return width(FormattedCharSequence.forward(text, Style.EMPTY));
	}

	/** How high its capitals are. */
	float caps() {
		return 7 * dot();
	}

	/** Hears about every text that didn't fit, so the tests can find them. */
	static java.util.function.Consumer<String> missed;

	/** Cut off with dots when it doesn't fit, in its own color. */
	String cut(String text, float room) {
		if (width(text) <= room) return text;
		if (missed != null) missed.accept(text);
		return font().plainSubstrByWidth(text, (int) (Math.max(0, room - width("\u2026")) / dot())).stripTrailing() + "\u2026";
	}

	Component cut(Component text, float room) {
		return width(text) <= room ? text : Component.literal(cut(text.getString(), room)).withStyle(text.getStyle());
	}

	List<FormattedCharSequence> lines(Component text, float room) {
		return font().split(text, (int) (room / dot()));
	}

	List<FormattedCharSequence> lines(String text, float room) {
		return lines(Component.literal(text), room);
	}

	/** Draws it with the bottom of its letters at y. */
	void at(GuiGraphicsExtractor g, FormattedCharSequence text, float x, float y, int color) {
		int shown = Draw.faded(color);
		if (shown >>> 24 < 6) return;
		g.pose().pushMatrix();
		g.pose().translate(Draw.snap(x), Draw.snap(y - caps()));
		if (dot() != 1) g.pose().scale(dot(), dot());
		g.text(font(), text, 0, 0, shown, false);
		g.pose().popMatrix();
	}

	void at(GuiGraphicsExtractor g, Component text, float x, float y, int color) {
		at(g, text.getVisualOrderText(), x, y, color);
	}

	void at(GuiGraphicsExtractor g, String text, float x, float y, int color) {
		at(g, FormattedCharSequence.forward(text, Style.EMPTY), x, y, color);
	}

	/** Draws it with the middle of its letters at y, cut off where there's no more room. */
	void left(GuiGraphicsExtractor g, Component text, float x, float middle, float room, int color) {
		at(g, cut(text, room), x, middle + caps() / 2, color);
	}

	void left(GuiGraphicsExtractor g, String text, float x, float middle, float room, int color) {
		at(g, cut(text, room), x, middle + caps() / 2, color);
	}

	/** Something that's ready to be drawn already. What doesn't fit simply ends. */
	void left(GuiGraphicsExtractor g, FormattedCharSequence text, float x, float middle, float room, int color) {
		if (width(text) <= room) {
			at(g, text, x, middle + caps() / 2, color);
			return;
		}
		float[] used = {width("\u2026")};
		Style[] last = {Style.EMPTY};
		FormattedCharSequence cut = sink -> {
			used[0] = width("\u2026");
			boolean all = text.accept((i, style, c) -> {
				used[0] += width(FormattedCharSequence.codepoint(c, style));
				last[0] = style;
				return used[0] <= room && sink.accept(i, style, c);
			});
			return sink.accept(0, last[0], 0x2026) && all;
		};
		at(g, cut, x, middle + caps() / 2, color);
	}

	/** The same, ending at x. */
	void right(GuiGraphicsExtractor g, String text, float x, float middle, float room, int color) {
		String shown = cut(text, room);
		at(g, shown, x - width(shown), middle + caps() / 2, color);
	}

	void right(GuiGraphicsExtractor g, Component text, float x, float middle, float room, int color) {
		Component shown = cut(text, room);
		at(g, shown, x - width(shown), middle + caps() / 2, color);
	}

	/** The same, with its middle at x. */
	void mid(GuiGraphicsExtractor g, String text, float x, float middle, float room, int color) {
		String shown = cut(text, room);
		at(g, shown, x - ink(width(shown)) / 2, middle + caps() / 2, color);
	}

	/** Every letter brings an empty dot after it. Nobody sees the last one, so it doesn't count for the middle. */
	private float ink(float wide) {
		return Math.max(0, wide - dot());
	}

	void mid(GuiGraphicsExtractor g, Component text, float x, float middle, float room, int color) {
		Component shown = cut(text, room);
		at(g, shown, x - ink(width(shown)) / 2, middle + caps() / 2, color);
	}

	/** One of the signs in {@link Glyph}, or an item, with its middle there. */
	static void icon(GuiGraphicsExtractor g, String icon, float x, float y, int color) {
		if (icon.length() == 1) Glyph.draw(g, icon, x, y, color);
		else Look.item(g, Look.picture(icon), Math.round(x - 8), Math.round(y - 8), 1);
	}

	/** Digits are all as wide as each other this way, so a clock doesn't wobble. */
	float clock(GuiGraphicsExtractor g, String text, float x, float y, int color) {
		float each = 0, at = x;
		for (char c = '0'; c <= '9'; c++) each = Math.max(each, width(String.valueOf(c)));
		for (int i = 0; i < text.length(); i++) {
			String c = String.valueOf(text.charAt(i));
			float wide = width(c), room = Character.isDigit(text.charAt(i)) ? each : wide;
			if (g != null) at(g, c, at + (room - wide) / 2, y, color);
			at += room;
		}
		return at - x;
	}
}
