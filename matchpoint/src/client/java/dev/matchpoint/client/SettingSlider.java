package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A slider that stops at chosen numbers, so it can be exact at one end and still reach far. Right-click to type a number. */
class SettingSlider extends AbstractSliderButton {
	private final List<Integer> stops;
	private final IntFunction<String> text;
	private final IntConsumer onChange;
	private final Runnable onType;
	/** A typed number can lie between two stops. */
	private int now;
	/** How it starts, for a middle click. */
	private Integer normal;

	SettingSlider(int width, List<Integer> stops, int now, IntFunction<String> text, IntConsumer onChange, Runnable onType) {
		super(0, 0, width, 20, Component.empty(), 0);
		this.stops = stops;
		this.text = text;
		this.onChange = onChange;
		this.onType = onType;
		this.now = now;
		value = at(nearest());
		updateMessage();
	}

	private int nearest() {
		int best = 0;
		for (int i = 0; i < stops.size(); i++) if (Math.abs(stops.get(i) - now) < Math.abs(stops.get(best) - now)) best = i;
		return best;
	}

	private double at(int stop) {
		return stops.size() < 2 ? 0 : (double) stop / (stops.size() - 1);
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.literal(text.apply(now)));
	}

	@Override
	protected void applyValue() {
		int chosen = stops.get((int) Math.round(value * (stops.size() - 1)));
		if (chosen == now) return;
		now = chosen;
		onChange.accept(now);
	}

	/** One key press is one stop. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!canChangeValue || !event.isLeft() && !event.isRight()) return super.keyPressed(event);
		setValue(at(Math.clamp(nearest() + (event.isLeft() ? -1 : 1), 0, stops.size() - 1)));
		return true;
	}

	SettingSlider normal(int value) {
		normal = value;
		return this;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// A middle click puts it back to how it starts.
		if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE && normal != null && active && visible && isMouseOver(event.x(), event.y())) {
			if (now != normal) {
				now = normal;
				value = at(nearest());
				updateMessage();
				onChange.accept(now);
			}
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && active && visible && isMouseOver(event.x(), event.y())) {
			onType.run();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
}
