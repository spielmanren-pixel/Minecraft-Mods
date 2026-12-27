package dev.matchpoint.client;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** A slider over whole numbers with a fixed step. */
class SettingSlider extends AbstractSliderButton {
	private final int min;
	private final int max;
	private final int step;
	private final IntFunction<String> text;
	private final IntConsumer onChange;

	SettingSlider(int width, int min, int max, int step, int value, IntFunction<String> text, IntConsumer onChange) {
		super(0, 0, width, 20, Component.empty(), (double) (value - min) / (max - min));
		this.min = min;
		this.max = max;
		this.step = step;
		this.text = text;
		this.onChange = onChange;
		updateMessage();
	}

	private int current() {
		int raw = (int) Math.round((min + value * (max - min) - min) / step) * step + min;
		return Math.clamp(raw, min, max);
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.literal(text.apply(current())));
	}

	@Override
	protected void applyValue() {
		onChange.accept(current());
	}
}
