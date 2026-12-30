package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** Anything on the panel that can be clicked. It lights up softly under the mouse, and works with the keyboard too. */
abstract class Piece extends AbstractWidget {
	static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT, RIGHT = InputConstants.MOUSE_BUTTON_RIGHT, MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;

	private final Motion.Glide over = new Motion.Glide(0.12, 0);
	private double pressed = -10;
	/** What to say about it when the mouse stays on it, or null. */
	private String tip;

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
		tip = text == null || text.isBlank() ? null : text;
		return (T) this;
	}

	String tip() {
		return tip;
	}

	/** How round its corners are. */
	float round() {
		return Look.ROUND;
	}

	/** How much smaller it gets for a moment when it's pressed. */
	float give() {
		return Math.min(0.04f, 5f / width);
	}

	private boolean byKeys() {
		return isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
		float seen = over.to(active && (isHovered() || byKeys()) ? 1 : 0), press = Motion.since(pressed, 0.22);
		if (press < 1) {
			float size = 1 - give() * (1 - Motion.back(press));
			g.pose().pushMatrix();
			g.pose().translate(getX() + width / 2f, getY() + height / 2f);
			g.pose().scale(size, size);
			g.pose().translate(-getX() - width / 2f, -getY() - height / 2f);
			paint(g, seen);
			g.pose().popMatrix();
		} else paint(g, seen);
		if (byKeys()) Draw.ring(g, getX() - 1.5f, getY() - 1.5f, width + 3, height + 3, round() + 1.5f, 3, Look.accent());
		if (tip != null && isHovered()) Stage.tip(this, tip);
	}

	/** It was just used: it gives in a little and comes back. */
	void pushed() {
		pressed = Motion.now();
	}

	@Override
	public void playDownSound(SoundManager sounds) {
		Sounds.click();
	}

	@Override
	protected void handleCursor(GuiGraphicsExtractor g) {
		if (active && isHovered()) g.requestCursor(CursorTypes.POINTING_HAND);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || !active || !takes(event.button()) || !isMouseOver(event.x(), event.y())) return false;
		playDownSound(Minecraft.getInstance().getSoundManager());
		pushed();
		Stage.safely(() -> press(event.button()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!visible || !active || !event.isSelection()) return false;
		playDownSound(Minecraft.getInstance().getSoundManager());
		pushed();
		Stage.safely(() -> press(LEFT));
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
