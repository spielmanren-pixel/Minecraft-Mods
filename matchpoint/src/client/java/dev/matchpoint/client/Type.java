package dev.matchpoint.client;

import dev.matchpoint.client.mixin.FontAccess;
import java.util.BitSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.RandomSource;

/**
 * The letters on the mod's screens. There's a file for each of them at each size of the interface, so a letter is
 * always made exactly as big as it's shown, and stays sharp. Whatever they don't have, like Chinese, comes from the
 * game's own letters.
 */
enum Type {
	SMALL(8), LABEL(8), BODY(9), STRONG(9), TITLE(12), HEAD(18), HERO(30), HUGE(48);

	/** How many pixels of the screen one of the interface's is right now. */
	static int scale = 2;
	private static final int MOST = 8;
	private static final BitSet HAS = new BitSet();
	/** Stands for the thicker letters inside a line. */
	private static final FontDescription THICK = new FontDescription.Resource(Identifier.fromNamespaceAndPath("matchpoint", "thick"));

	static {
		HAS.set(0x20, 0x7F);
		HAS.set(0xA0, 0x180);
		for (int c : new int[] {0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x20AC, 0x2122, 0x2605, 0x2606, 0x2764, 0x2665, 0x2714, 0x2718, 0x2620, 0x25BC, 0x25B2, 0x25B6, 0x25A0, 0x25CE, 0x25C6, 0x25CF, 0x2744, 0x2726, 0x26A1, 0x265A, 0x2694, 0x2691}) HAS.set(c);
	}

	/** How high it is, in pixels of the interface. */
	final int size;
	/** For anything of the game's that wants letters of its own. */
	final Font font;
	private final GlyphSource[] sources = new GlyphSource[MOST + 1];

	Type(int size) {
		this.size = size;
		for (int i = 1; i <= MOST; i++) sources[i] = new Source(new FontDescription.Resource(Identifier.fromNamespaceAndPath("matchpoint", name().toLowerCase(java.util.Locale.ROOT) + "_" + i)));
		font = new Font(new Font.Provider() {
			@Override
			public GlyphSource glyphs(FontDescription from) {
				Type type = from == THICK ? thick() : from.equals(FontDescription.DEFAULT) ? Type.this : null;
				// On the smallest interface there aren't enough pixels for round letters. The game's own are made for that.
				return type == null ? game().glyphs(from) : scale < 2 && size < 12 ? game().glyphs(FontDescription.DEFAULT) : type.sources[Math.clamp(scale, 1, MOST)];
			}

			@Override
			public EffectGlyph effect() {
				return game().effect();
			}
		});
	}

	private static Font.Provider game() {
		return ((FontAccess) Minecraft.getInstance().font).matchpoint$provider();
	}

	private Type thick() {
		return this == SMALL ? LABEL : this == BODY ? STRONG : this;
	}

	/** Letters from one of the files, and from the game for whatever isn't in it. */
	private record Source(FontDescription from) implements GlyphSource {
		@Override
		public BakedGlyph getGlyph(int c) {
			return game().glyphs(HAS.get(c) ? from : FontDescription.DEFAULT).getGlyph(c);
		}

		@Override
		public BakedGlyph getRandomGlyph(RandomSource random, int width) {
			return game().glyphs(FontDescription.DEFAULT).getRandomGlyph(random, width);
		}
	}

	/** Bold text gets letters that are really thicker, instead of the same ones drawn twice. */
	static FormattedCharSequence sharp(FormattedCharSequence text) {
		return sink -> text.accept((i, style, c) -> sink.accept(i, style.isBold() ? style.withBold(false).withFont(THICK) : style, c));
	}

	static FormattedCharSequence sharp(Component text) {
		return sharp(text.getVisualOrderText());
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
			case STRONG -> LABEL;
			case BODY -> SMALL;
			default -> this;
		};
	}

	float width(FormattedCharSequence text) {
		return font.getSplitter().stringWidth(sharp(text));
	}

	float width(Component text) {
		return width(text.getVisualOrderText());
	}

	float width(String text) {
		return font.getSplitter().stringWidth(FormattedCharSequence.forward(text, Style.EMPTY));
	}

	/** How high its capitals are. */
	float caps() {
		return size * 0.7f;
	}

	/** Hears about every text that didn't fit, so the tests can find them. */
	static java.util.function.Consumer<String> missed;

	/** Cut off with dots when it doesn't fit, in its own color. */
	String cut(String text, float room) {
		if (width(text) <= room) return text;
		if (missed != null) missed.accept(text);
		return font.plainSubstrByWidth(text, (int) Math.max(0, room - width("\u2026"))).stripTrailing() + "\u2026";
	}

	Component cut(Component text, float room) {
		return width(text) <= room ? text : Component.literal(cut(text.getString(), room)).withStyle(text.getStyle());
	}

	List<FormattedCharSequence> lines(Component text, float room) {
		return font.split(text, (int) room).stream().map(Type::sharp).toList();
	}

	List<FormattedCharSequence> lines(String text, float room) {
		return lines(Component.literal(text), room);
	}

	/** Draws it with the bottom of its letters at y. */
	void at(GuiGraphicsExtractor g, FormattedCharSequence text, float x, float y, int color) {
		int shown = Draw.faded(color);
		if (shown >>> 24 < 6) return;
		g.pose().pushMatrix();
		g.pose().translate(Draw.snap(x), Draw.snap(y) - 7);
		g.text(font, text, 0, 0, shown, false);
		g.pose().popMatrix();
	}

	void at(GuiGraphicsExtractor g, Component text, float x, float y, int color) {
		at(g, sharp(text), x, y, color);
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
				used[0] += font.getSplitter().stringWidth(FormattedCharSequence.codepoint(c, style));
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
		at(g, shown, x - width(shown) / 2, middle + caps() / 2, color);
	}

	void mid(GuiGraphicsExtractor g, Component text, float x, float middle, float room, int color) {
		Component shown = cut(text, room);
		at(g, shown, x - width(shown) / 2, middle + caps() / 2, color);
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
