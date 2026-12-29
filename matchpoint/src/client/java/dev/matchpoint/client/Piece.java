package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Anything on the panel that can be clicked. It lights up softly under the mouse, and works with the keyboard too. */
abstract class Piece extends AbstractWidget {
	static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT, RIGHT = InputConstants.MOUSE_BUTTON_RIGHT, MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;

	private float over;
	private long drawn;

	Piece(int width, int height, Component message) {
		super(0, 0, width, height, message);
	}

	/** Draws it. Over goes from 0 to 1 while the mouse is on it. */
	abstract void paint(GuiGraphicsExtractor g, float over);

	abstract void press(int button);

	/** Whether this button of the mouse does anything here. */
	boolean takes(int button) {
		return button == LEFT;
	}

	@SuppressWarnings("unchecked")
	<T extends Piece> T tip(String text) {
		setTooltip(text == null || text.isBlank() ? null : Tooltip.create(Component.literal(text)));
		return (T) this;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
		long now = System.currentTimeMillis();
		float step = drawn == 0 ? 1 : Math.min(1, (now - drawn) / 110f);
		drawn = now;
		float wanted = active && (isHovered() || isFocused()) ? 1 : 0;
		over += Math.clamp(wanted - over, -step, step);
		paint(g, over);
		if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) g.outline(getX() - 1, getY() - 1, width + 2, height + 2, Look.ACCENT);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || !active || !takes(event.button()) || !isMouseOver(event.x(), event.y())) return false;
		playDownSound(Minecraft.getInstance().getSoundManager());
		press(event.button());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!visible || !active || !event.isSelection()) return false;
		playDownSound(Minecraft.getInstance().getSoundManager());
		press(LEFT);
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
