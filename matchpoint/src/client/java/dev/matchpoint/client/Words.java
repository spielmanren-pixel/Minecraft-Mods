package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

/** A line of the game's, made ready once for being drawn many times: thick letters where it's bold, and softer colors. */
final class Words implements FormattedCharSequence {
	private static final int[][] SOFT = {{0x000000, 0x3A4356}, {0x0000AA, 0x5C78EA}, {0x00AA00, 0x34B27B}, {0x00AAAA, 0x3FB6C9}, {0xAA0000, 0xE5484D}, {0xAA00AA, 0xB36BE8}, {0xFFAA00, 0xFFC857}, {0xAAAAAA, 0xB4BFD0},
		{0x555555, 0x8290A8}, {0x5555FF, 0x7C93FF}, {0x55FF55, 0x4FE3A0}, {0x55FFFF, 0x63D2FF}, {0xFF5555, 0xFF6470}, {0xFF55FF, 0xF08CFF}, {0xFFFF55, 0xFFE27A}, {0xFFFFFF, 0xF2F5FA}};

	private final List<Style> styles = new ArrayList<>();
	private final List<Integer> letters = new ArrayList<>();
	private Words plain;

	private Words() {
	}

	Words(Component text) {
		this(text.getVisualOrderText());
	}

	Words(FormattedCharSequence text) {
		Style[] last = new Style[2];
		Type.sharp(text).accept((i, style, c) -> {
			if (style != last[0]) {
				last[0] = style;
				last[1] = style.getColor() == null ? style : style.withColor(TextColor.fromRgb(soft(style.getColor().getValue()) & 0xFFFFFF));
			}
			styles.add(last[1]);
			letters.add(c);
			return true;
		});
	}

	/** The game's bright colors are made for its own letters. These are the same ones, a little calmer. */
	static int soft(int color) {
		for (int[] pair : SOFT) if (pair[0] == (color & 0xFFFFFF)) return 0xFF000000 | pair[1];
		return 0xFF000000 | color;
	}

	/** The first color in it, or another one when it has none. */
	int color(int otherwise) {
		for (Style style : styles) if (style.getColor() != null) return 0xFF000000 | style.getColor().getValue();
		return otherwise;
	}

	/** The same letters without any color of their own. */
	Words plain() {
		if (plain == null) {
			plain = new Words();
			for (Style style : styles) plain.styles.add(style.withColor((TextColor) null));
			plain.letters.addAll(letters);
		}
		return plain;
	}

	boolean empty() {
		return letters.isEmpty();
	}

	@Override
	public boolean accept(FormattedCharSink sink) {
		for (int i = 0; i < letters.size(); i++) if (!sink.accept(i, styles.get(i), letters.get(i))) return false;
		return true;
	}
}
