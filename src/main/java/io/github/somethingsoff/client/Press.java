package io.github.somethingsoff.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** The menu's button: flat, coloured, and its words can change while it's on screen. */
final class Press extends AbstractButton {
	private final Supplier<String> words;
	private final Runnable act;
	private IntSupplier colour = () -> Look.BUTTON;
	private BooleanSupplier chosen = () -> false;
	private ItemStack icon = ItemStack.EMPTY;
	private java.util.UUID face;
	private boolean careful;
	private long sureUntil;

	Press(Supplier<String> words, Runnable act) {
		super(0, 0, 20, 18, Component.literal(words.get()));
		this.words = words;
		this.act = act;
	}

	Press(String words, Runnable act) {
		this(() -> words, act);
	}

	Press colour(int colour) {
		return colour(() -> colour);
	}

	Press colour(IntSupplier colour) {
		this.colour = colour;
		return this;
	}

	/** Gets a yellow edge while this is true. */
	Press chosen(BooleanSupplier chosen) {
		this.chosen = chosen;
		return this;
	}

	Press icon(ItemStack icon) {
		this.icon = icon;
		return this;
	}

	Press face(java.util.UUID face) {
		this.face = face;
		return this;
	}

	Press tip(String text) {
		setTooltip(Tooltip.create(Component.literal(text)));
		return this;
	}

	/** Needs a second click, for things there's no taking back. */
	Press careful() {
		careful = true;
		return this;
	}

	Press at(int x, int y, int width, int height) {
		setRectangle(width, height, x, y);
		return this;
	}

	private boolean asking() {
		return System.currentTimeMillis() < sureUntil;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (careful && !asking()) {
			sureUntil = System.currentTimeMillis() + 3000;
			return;
		}
		sureUntil = 0;
		act.run();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g) {
		Font font = Minecraft.getInstance().font;
		String text = asking() ? "Sure? Click again" : words.get();
		setMessage(Component.literal(text));
		int fill = colour.getAsInt();
		boolean picked = chosen.getAsBoolean();
		g.fill(getX(), getY(), getRight(), getBottom(), picked ? Look.YOLK : isHighlighted() ? Look.WHITE : Look.EDGE);
		g.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, active && isHighlighted() ? Look.lighter(fill) : fill);
		int space = width - 4;
		int left = getX() + 2;
		if (!icon.isEmpty() && space > 40) {
			g.item(icon, left, getY() + (height - 16) / 2);
			left += 18;
			space -= 18;
		}
		if (face != null) {
			Faces.draw(g, face, left, getY() + (height - 12) / 2, 12);
			left += 14;
			space -= 14;
		}
		String shown = Look.cut(font, text, space);
		g.text(font, shown, left + (space - font.width(shown)) / 2, getY() + (height - 8) / 2, !active ? Look.DIM : picked && fill == Look.BUTTON ? Look.YOLK : Look.WHITE);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
