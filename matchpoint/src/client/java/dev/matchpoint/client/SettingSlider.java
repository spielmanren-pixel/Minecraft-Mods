package dev.matchpoint.client;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * A number, with a bar to drag. It stops at chosen numbers, so it can be exact at one end and still reach far.
 * Right-click to type any other number.
 */
final class SettingSlider extends Cell {
	private final List<Integer> stops;
	private final IntFunction<String> text;
	private final IntConsumer onChange;
	private final Runnable onType;
	/** A typed number can lie between two stops. */
	private int now;
	/** How it starts, for a middle click. */
	private final int normal;
	private boolean dragging;

	SettingSlider(String label, String icon, int width, List<Integer> stops, int now, int normal, IntFunction<String> text, IntConsumer onChange, Runnable onType) {
		super(label, icon, width);
		this.stops = stops;
		this.text = text;
		this.onChange = onChange;
		this.onType = onType;
		this.now = now;
		this.normal = normal;
		show();
	}

	private void show() {
		changed = now != normal;
		rename();
	}

	@Override
	String value() {
		return text.apply(now);
	}

	private int nearest() {
		int best = 0;
		for (int i = 0; i < stops.size(); i++) if (Math.abs(stops.get(i) - now) < Math.abs(stops.get(best) - now)) best = i;
		return best;
	}

	private void set(int value) {
		if (value == now) return;
		now = value;
		show();
		onChange.accept(now);
	}

	private void follow(double x) {
		double at = Math.clamp((x - left()) / Math.max(1, getRight() - 7 - left()), 0, 1);
		set(stops.get((int) Math.round(at * (stops.size() - 1))));
	}

	@Override
	void press(int button) {
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!super.mouseClicked(event, doubleClick)) return false;
		if (event.button() == MIDDLE) set(normal);
		else if (event.button() == RIGHT) {
			// Not every one of them takes a typed number.
			if (onType != null) onType.run();
		} else {
			dragging = true;
			follow(event.x());
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging) return false;
		follow(event.x());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean was = dragging;
		dragging = false;
		return was;
	}

	/** One key press is one stop. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!active || !event.isLeft() && !event.isRight()) return false;
		set(stops.get(Math.clamp(nearest() + (event.isLeft() ? -1 : 1), 0, stops.size() - 1)));
		return true;
	}

	private final Motion.Glide full = Motion.kept(label + " full", 0.1), grown = new Motion.Glide(0.12, 0);

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		frame(g, dragging ? 1 : over);
		float x = left(), right = getRight() - 9, y = getY() + height - 6.5f;
		String value = value();
		float wide = Math.min(Type.STRONG.width(value), (right - x) * 0.7f);
		Type.STRONG.right(g, value, right, getY() + 11, wide + 1, shade());
		Type.SMALL.at(g, Type.SMALL.cut(label, right - x - wide - 5), x, getY() + 14, active ? Look.QUIET : Look.FAINT);
		float at = full.to(stops.size() < 2 ? 0 : nearest() / (float) (stops.size() - 1)), knob = grown.to(dragging ? 1 : over * 0.7f);
		Draw.round(g, x, y - 1, right - x, 2, 1, 0xFF3D4045);
		Draw.round(g, x, y - 1, Math.max(2, (right - x) * at), 2, 1, active ? Look.accent() : 0xFF606368);
		if (!active) return;
		float r = 2.6f + 1.3f * knob, kx = x + (right - x) * at;
		if (knob > 0) Draw.circle(g, kx, y, r + 2.5f * knob, Look.fade(Look.accent(), 0.25f * knob));
		Draw.circle(g, kx, y, r, 0xFFFFFFFF);
	}
}
