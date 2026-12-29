package dev.matchpoint.client;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One setting: a picture, what it's called, and what it is now. A small light shows when it isn't how it starts, and
 * a middle click puts it back.
 */
abstract class Cell extends Piece {
	static final int HEIGHT = 28;

	final String label;
	private final ItemStack icon;
	/** Isn't how it starts. */
	boolean changed;

	Cell(String label, String icon, int width) {
		super(width, HEIGHT, Component.empty());
		this.label = label;
		this.icon = icon == null ? null : Look.picture(icon);
	}

	abstract String value();

	/** The name with the value after it, for whoever has it read out loud, and to find it by. */
	void rename() {
		setMessage(Component.literal(label + ": " + value()));
	}

	@Override
	boolean takes(int button) {
		return button == LEFT || button == RIGHT || button == MIDDLE;
	}

	int left() {
		return getX() + (icon == null ? 7 : 26);
	}

	void frame(GuiGraphicsExtractor g, float over) {
		int fill = active ? Look.mix(Look.CARD, Look.CARD_OVER, over) : Look.fade(Look.CARD, 0x90);
		Look.box(g, getX(), getY(), width, height, fill, Look.mix(Look.EDGE, Look.EDGE_OVER, over));
		if (icon != null) g.fakeItem(icon, getX() + 5, getY() + (height - 16) / 2);
		if (changed) g.fill(getX(), getY() + 6, getX() + 2, getY() + height - 6, Look.ACCENT);
	}

	/** The name small on top, the value under it. */
	void words(GuiGraphicsExtractor g, String value, int color, int room) {
		Look.text(g, label, left(), getY() + 5, room, active ? Look.QUIET : Look.FAINT);
		Look.text(g, value, left(), getY() + 15, room, active ? color : Look.QUIET);
	}

	/** On or off. */
	static final class Switch extends Cell {
		private boolean on;
		private final boolean normal;
		private final Consumer<Boolean> onChange;
		private float slid;

		Switch(String label, String icon, int width, boolean on, boolean normal, Consumer<Boolean> onChange) {
			super(label, icon, width);
			this.on = on;
			this.normal = normal;
			this.onChange = onChange;
			slid = on ? 1 : 0;
			changed = on != normal;
			rename();
		}

		@Override
		String value() {
			return on ? "ON" : "OFF";
		}

		@Override
		void press(int button) {
			if (button == MIDDLE && on == normal) return;
			on = !on;
			changed = on != normal;
			rename();
			onChange.accept(on);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			frame(g, over);
			slid += Math.clamp((on ? 1 : 0) - slid, -0.25f, 0.25f);
			int x = getRight() - 28, y = getY() + (height - 10) / 2;
			Look.box(g, x, y, 22, 10, Look.mix(0xFF39445A, active ? 0xFF2F9E5B : 0xFF3B6B50, slid), Look.mix(0xFF4B5873, active ? Look.GOOD : 0xFF4F8064, slid));
			int knob = x + 1 + Math.round(slid * 11);
			g.fill(knob, y + 1, knob + 9, y + 9, active ? 0xFFF4F7FC : 0xFF9AA5B8);
			List<net.minecraft.util.FormattedCharSequence> lines = Look.font().split(Component.literal(label), x - left() - 4);
			for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(Look.font(), lines.get(i), left(), getY() + (lines.size() == 1 ? 10 : 5 + i * 10), active ? Look.TEXT : Look.QUIET, false);
		}
	}

	/** One of a few: a click goes to the next, a right click back. */
	static final class Cycle<T> extends Cell {
		private final List<T> values;
		private T now;
		private final T normal;
		private final Function<T, String> name, help;
		private final Consumer<T> onChange;

		Cycle(String label, String icon, int width, List<T> values, T now, T normal, Function<T, String> name, Function<T, String> help, Consumer<T> onChange) {
			super(label, icon, width);
			this.values = values;
			this.now = now;
			this.normal = normal;
			this.name = name;
			this.help = help;
			this.onChange = onChange;
			show();
		}

		private void show() {
			changed = normal != null && !Objects.equals(now, normal);
			rename();
			String text = help.apply(now);
			setTooltip(text == null || text.isBlank() ? null : Tooltip.create(Component.literal(text)));
		}

		@Override
		String value() {
			return name.apply(now);
		}

		@Override
		void press(int button) {
			T next = button == MIDDLE ? normal : values.get(Math.floorMod(values.indexOf(now) + (button == RIGHT ? -1 : 1), values.size()));
			if (next == null || next.equals(now)) return;
			now = next;
			show();
			onChange.accept(now);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			frame(g, over);
			words(g, value(), changed ? Look.ACCENT : Look.TEXT, getRight() - left() - 14);
			// One dot for every choice, so it's clear how many there are.
			int n = values.size();
			if (n > 8 || n < 2) return;
			int x = getRight() - 6 - n * 4, y = getY() + 6;
			for (int i = 0; i < n; i++) g.fill(x + i * 4, y, x + i * 4 + 2, y + 2, i == values.indexOf(now) ? Look.ACCENT : 0xFF3D4A62);
		}
	}

	/** Opens something with more room to choose in. */
	static final class Pick extends Cell {
		private final String value;
		private final Runnable onPress, back;

		Pick(String label, String icon, int width, String value, boolean changed, Runnable onPress, Runnable back) {
			super(label, icon, width);
			this.value = value;
			this.changed = changed;
			this.onPress = onPress;
			this.back = back;
			setMessage(Component.literal(label + ": " + value + "..."));
		}

		@Override
		String value() {
			return value;
		}

		@Override
		void press(int button) {
			if (button != MIDDLE) onPress.run();
			else if (changed && back != null) back.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			frame(g, over);
			words(g, value, changed ? Look.ACCENT : Look.TEXT, getRight() - left() - 14);
			g.text(Look.font(), ">", getRight() - 11 + Math.round(over * 2), getY() + 10, Look.mix(Look.FAINT, Look.TEXT, over), false);
		}
	}
}
