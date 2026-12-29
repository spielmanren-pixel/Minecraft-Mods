package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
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
	/** The color of a button that matters, or 0. */
	private int tone;
	/** Shown pressed in, for the tab that's open. */
	boolean chosen;

	private Flat(int width, int height, Component label, OnPress onPress) {
		super(width, height, label);
		this.onPress = onPress;
	}

	static Builder builder(Component label, OnPress onPress) {
		return new Builder(label, onPress);
	}

	Flat tone(int color) {
		tone = color;
		return this;
	}

	Flat icon(String item) {
		icon = item == null ? null : Look.picture(item);
		return this;
	}

	Flat place(int x, int y) {
		setX(x);
		setY(y);
		return this;
	}

	void press() {
		if (active) press(LEFT);
	}

	@Override
	void press(int button) {
		onPress.press(this);
	}

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		int fill = tone != 0 && active ? Look.mix(Look.mix(Look.CARD, tone, 0.28f), Look.mix(Look.CARD, tone, 0.5f), over) : chosen ? Look.CARD_OVER : Look.mix(Look.CARD, Look.CARD_OVER, over);
		int edge = tone != 0 && active ? Look.mix(Look.mix(Look.CARD, tone, 0.6f), tone, over) : chosen ? Look.ACCENT : Look.mix(Look.EDGE, Look.EDGE_OVER, over);
		if (!active) {
			fill = Look.fade(Look.CARD, 0x80);
			edge = Look.fade(Look.EDGE, 0x80);
		}
		Look.box(g, getX(), getY(), width, height, fill, edge);
		TextColor own = getMessage().getStyle().getColor();
		int color = !active ? Look.FAINT : own != null ? own.getValue() | 0xFF000000 : Look.TEXT;
		int space = icon == null ? 0 : 20;
		int room = width - 10 - space, wide = Math.min(room, Look.font().width(getMessage()));
		int x = getX() + (width - wide - space) / 2;
		if (icon != null) g.fakeItem(icon, x - 1, getY() + (height - 16) / 2);
		Look.text(g, getMessage(), x + space, getY() + (height - 8) / 2, room, color);
	}

	static final class Builder {
		private final Component label;
		private final OnPress onPress;
		private int x, y, width = 150, height = 20;
		private Tooltip tooltip;
		private String icon;
		private int tone;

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

		Builder tooltip(Tooltip tooltip) {
			this.tooltip = tooltip;
			return this;
		}

		Builder icon(String item) {
			icon = item;
			return this;
		}

		Builder tone(int color) {
			tone = color;
			return this;
		}

		Flat build() {
			Flat flat = new Flat(width, height, label, onPress).tone(tone).icon(icon);
			flat.setX(x);
			flat.setY(y);
			if (tooltip != null) flat.setTooltip(tooltip);
			return flat;
		}
	}
}
