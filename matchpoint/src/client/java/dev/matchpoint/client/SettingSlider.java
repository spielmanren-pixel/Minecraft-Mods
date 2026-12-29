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
		else if (event.button() == RIGHT) onType.run();
		else {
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

	@Override
	void paint(GuiGraphicsExtractor g, float over) {
		frame(g, dragging ? 1 : over);
		int x = left(), right = getRight() - 7;
		Look.text(g, label, x, getY() + 4, right - x, active ? Look.QUIET : Look.FAINT);
		Look.text(g, value(), x, getY() + 13, right - x, !active ? Look.QUIET : changed ? Look.ACCENT : Look.TEXT);
		int y = getY() + height - 5, at = stops.size() < 2 ? 0 : Math.round((right - x) * (float) nearest() / (stops.size() - 1));
		g.fill(x, y, right, y + 2, 0xFF36435B);
		g.fill(x, y, x + at, y + 2, active ? Look.ACCENT : 0xFF5B7288);
		if (active) g.fill(x + at - 1, y - 1 - Math.round(over), x + at + 1, y + 3, Look.TEXT);
	}
}
