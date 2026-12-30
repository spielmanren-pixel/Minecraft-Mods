package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;

/** A button. */
final class Flat extends Piece {
	interface OnPress {
		void press(Flat button);
	}

	private final OnPress onPress;
	private ItemStack icon;
	private String glyph;
	/** The color of a button that matters, or 0. */
	private int tone;
	/** The one button a screen is about. It's filled with its color, and light runs over it now and then. */
	private boolean main;
	/** Only seen as a button under the mouse. */
	private boolean quiet;
	/** Only its picture is on it. What it says is for whoever has it read out loud. */
	private boolean alone;
	/** Lies on a picture, so it has a dark ground of its own. */
	private boolean glass;
	/** Its words start on the left instead of being in the middle. */
	private boolean left;
	/** Shown pressed in, for the tab that's open. */
	boolean chosen;
	private final Motion.Glide lit = new Motion.Glide(0.15), there = new Motion.Glide(0.15);

	private Flat(int width, int height, Component label, OnPress onPress) {
		super(width, height, label);
		this.onPress = onPress;
	}

	static Builder builder(Component label, OnPress onPress) {
		return new Builder(label, onPress);
	}

	static Builder builder(String label, OnPress onPress) {
		return new Builder(Component.literal(label), onPress);
	}

	Flat tone(int color) {
		tone = color;
		return this;
	}

	Flat main() {
		main = true;
		return this;
	}

	Flat quiet() {
		quiet = true;
		return this;
	}

	Flat left() {
		left = true;
		return this;
	}

	/** One of the icons in {@link Glyph}, or the name of an item. */
	Flat icon(String from) {
		icon = from == null || from.length() == 1 ? null : Look.picture(from);
		glyph = from == null || from.length() > 1 ? null : from;
		return this;
	}

	Flat place(int x, int y) {
		setX(x);
		setY(y);
		return this;
	}

	/** Whether there's only an icon on it. */
	boolean bare() {
		return alone && glyph != null;
	}

	void press() {
		if (active) press(LEFT);
	}

	@Override
	void press(int button) {
		onPress.press(this);
	}

	@Override
	float round() {
		return Math.min(6, height / 3.4f);
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int x = getX(), y = getY();
		float on = lit.to(chosen ? 1 : 0), alive = there.to(active ? 1 : 0), r = round();
		int words;
		TextColor own = getMessage().getStyle().getColor();
		if (main) {
			int from = Look.mix(tone, 0xFFFFFFFF, 0.10f + 0.12f * over), to = Look.mix(tone, 0xFF000000, 0.14f - 0.08f * over);
			if (alive > 0.02f) {
				float whole = Draw.alpha;
				Draw.alpha = whole * alive;
				Draw.shadow(g, x + 3, y + 3, width - 6, height - 3, 7 + 4 * over, Look.fade(tone, 0.30f + 0.22f * over));
				Draw.round(g, x, y, width, height, r, to);
				Draw.round(g, x, y, width, height - 1.5f, r, from);
				Draw.alpha = whole;
			}
			if (alive < 1) Draw.round(g, x, y, width, height, r, Look.fade(Look.CARD, 1 - alive));
			// A band of light that crosses it now and then.
			double at = Motion.now() % 3.6 / 0.9;
			if (active && at < 1 && !Motion.calm) {
				Draw.only(g, x + 1, y + 1, width - 2, height - 3);
				Draw.shine(g, x - 40 + (width + 80) * (float) at - 20, y, 40, height, 0x50FFFFFF);
				g.disableScissor();
			}
			words = Look.mix(Look.FAINT, 0xFF08140D, alive);
		} else {
			int fill = tone != 0 ? Look.mix(Look.mix(Look.CARD, tone, 0.14f), Look.mix(Look.CARD, tone, 0.30f), over) : Look.mix(Look.CARD, Look.CARD_OVER, over);
			fill = Look.mix(fill, Look.mix(Look.CARD, Look.accent(), 0.32f), on);
			if (quiet) fill = Look.fade(Look.mix(Look.CARD_OVER, Look.accent(), on * 0.3f), Math.max(over, on));
			if (glass) fill = Look.fade(Look.mix(0xFF0A0D14, Look.CARD_OVER, over), 0.62f + 0.3f * over);
			if (alive < 1) fill = Look.mix(Look.fade(Look.CARD, quiet ? 0 : 0x70), fill, alive);
			Draw.round(g, x, y, width, height, r, fill);
			if (!quiet && over + on > 0) Draw.ring(g, x, y, width, height, r, Look.fade(tone != 0 ? tone : on > 0 ? Look.accent() : Look.EDGE_OVER, Math.max(over * 0.8f, on * 0.7f) * alive));
			int plain = own != null ? own.getValue() | 0xFF000000 : tone != 0 ? Look.mix(tone, 0xFFFFFFFF, 0.45f + 0.3f * over) : quiet || glass ? Look.mix(Look.QUIET, Look.TEXT, Math.max(over, on)) : Look.TEXT;
			words = Look.mix(Look.FAINT, plain, alive);
		}
		Type type = height >= 26 || alone ? Type.TITLE : Type.STRONG;
		boolean bare = alone || getMessage().getString().isEmpty();
		float space = icon != null ? bare ? 16 : 20 : glyph != null ? bare ? type.size : type.size + 5 : 0, room = width - 12 - space, wide;
		if (!bare && type.width(getMessage()) > room) {
			// Smaller letters and less room around them, before anything is cut off.
			room += 5;
			type = type.fit(getMessage(), room);
		}
		wide = bare ? 0 : Math.min(room, type.width(getMessage()));
		float at = left ? x + 8 : x + (width - wide - space) / 2, middle = y + height / 2f - (main ? 0.5f : 0);
		if (icon != null) Look.item(g, icon, at - (bare ? 0 : 1), y + (height - 16) / 2f, 1);
		if (glyph != null) type.icon(g, glyph, at + type.size / 2f, middle, tone != 0 && !main ? Look.mix(words, tone, 0.6f * alive) : own != null || main || tone != 0 || bare ? words : Look.mix(words, Look.accent(), 0.55f * alive));
		if (!bare) type.left(g, getMessage(), at + space, middle, room, words);
	}

	static final class Builder {
		private final Component label;
		private final OnPress onPress;
		private int x, y, width = 150, height = 20;
		private String tip;
		private String icon;
		private int tone;
		private boolean main, quiet, left, alone, glass;

		private Builder(Component label, OnPress onPress) {
			this.label = label;
			this.onPress = onPress;
		}

		Builder width(int width) {
			this.width = width;
			return this;
		}

		Builder height(int height) {
			this.height = height;
			return this;
		}

		Builder bounds(int x, int y, int width, int height) {
			this.x = x;
			this.y = y;
			this.width = width;
			this.height = height;
			return this;
		}

		Builder tip(String tip) {
			this.tip = tip;
			return this;
		}

		Builder icon(String icon) {
			this.icon = icon;
			return this;
		}

		Builder tone(int color) {
			tone = color;
			return this;
		}

		Builder main() {
			main = true;
			return this;
		}

		Builder quiet() {
			quiet = true;
			return this;
		}

		Builder left() {
			left = true;
			return this;
		}

		Builder alone() {
			alone = true;
			return this;
		}

		Builder glass() {
			glass = true;
			return this;
		}

		Flat build() {
			Flat flat = new Flat(width, height, label, onPress).tone(tone).icon(icon);
			flat.main = main;
			flat.quiet = quiet;
			flat.left = left;
			flat.alone = alone;
			flat.glass = glass;
			flat.setX(x);
			flat.setY(y);
			flat.tip(tip);
			return flat;
		}
	}
}
