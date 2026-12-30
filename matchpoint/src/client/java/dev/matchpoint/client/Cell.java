package dev.matchpoint.client;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One setting: a picture, what it's called, and what it is now. Its value lights up when it isn't how it starts, and
 * a middle click puts it back.
 */
abstract class Cell extends Piece {
	static final int HEIGHT = 30;

	final String label;
	private final ItemStack icon;
	/** Isn't how it starts. */
	boolean changed;
	private final Motion.Glide lit;

	Cell(String label, String icon, int width) {
		super(width, HEIGHT, Component.empty());
		this.label = label;
		this.icon = icon == null ? null : Look.picture(icon);
		lit = Motion.kept(label + " lit", 0.2);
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
		return getX() + (icon == null ? 9 : 33);
	}

	void frame(GuiGraphicsExtractor g, float over) {
		Draw.round(g, getX(), getY(), width, height, Look.ROUND, active ? Look.mix(Look.CARD, Look.CARD_OVER, over) : Look.fade(Look.CARD, 0x90));
		if (over > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.EDGE_OVER, over * 0.8f));
		if (icon == null) return;
		Draw.round(g, getX() + 5, getY() + 5, 20, 20, Look.ROUND, Look.mix(Look.DEEP, Look.WINDOW, over * 0.5f));
		Look.item(g, icon, getX() + 7, getY() + 7, 1);
	}

	/** What color its value has now. */
	int shade() {
		float on = lit.to(changed ? 1 : 0);
		return active ? Look.mix(Look.TEXT, Look.mix(Look.accent(), 0xFFFFFFFF, 0.25f), on) : Look.QUIET;
	}

	/** The name small on top, the value under it. */
	void words(GuiGraphicsExtractor g, String value, float room) {
		Type.SMALL.at(g, Type.SMALL.cut(label, room), left(), getY() + 12, active ? Look.QUIET : Look.FAINT);
		Type type = Type.STRONG.fit(value, room);
		type.at(g, type.cut(value, room), left(), getY() + 23, shade());
	}

	/** On or off. */
	static final class Switch extends Cell {
		private boolean on;
		private final boolean normal;
		private final Consumer<Boolean> onChange;
		private final Motion.Glide slid;

		Switch(String label, String icon, int width, boolean on, boolean normal, Consumer<Boolean> onChange) {
			super(label, icon, width);
			this.on = on;
			this.normal = normal;
			this.onChange = onChange;
			slid = Motion.kept(label + " slid", 0.16);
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
			float at = slid.to(on ? 1 : 0);
			pill(g, getRight() - 32, getY() + height / 2f - 6.5f, at, over, active);
			List<net.minecraft.util.FormattedCharSequence> lines = Type.STRONG.lines(label, getRight() - 38 - left());
			int color = active ? Look.mix(0xFFD0D2D5, Look.TEXT, Math.max(at, over)) : Look.QUIET;
			if (lines.size() == 1) Type.STRONG.at(g, lines.getFirst(), left(), getY() + height / 2f + Type.STRONG.caps() / 2, color);
			else for (int i = 0; i < 2; i++) Type.STRONG.at(g, lines.get(i), left(), getY() + 13 + i * 10, color);
		}

		/** The switch itself. Its knob gets wider on its way, like something that's really pushed. */
		static void pill(GuiGraphicsExtractor g, float x, float y, float at, float over, boolean active) {
			int full = active ? Look.accent() : Look.mix(Look.CARD, Look.accent(), 0.4f);
			Draw.round(g, x, y, 24, 13, 6.5f, Look.mix(Look.mix(0xFF3D3F44, 0xFF4F5259, over), full, at));
			float stretch = 4 * (0.25f - (at - 0.5f) * (at - 0.5f)) * 4, wide = 9 + stretch;
			Draw.round(g, x + 2 + at * (24 - 4 - wide), y + 2, wide, 9, 4.5f, active ? 0xFFFFFFFF : 0xFFA0A3A7);
		}
	}

	/** One of a few: a click goes to the next, a right click back. */
	static final class Cycle<T> extends Cell {
		private final List<T> values;
		private T now;
		private final T normal;
		private final Function<T, String> name, help;
		private final Consumer<T> onChange;
		private String before = "";
		private double since = -10;
		private int way = 1;
		private final Motion.Glide dot;

		Cycle(String label, String icon, int width, List<T> values, T now, T normal, Function<T, String> name, Function<T, String> help, Consumer<T> onChange) {
			super(label, icon, width);
			this.values = values;
			this.now = now;
			this.normal = normal;
			this.name = name;
			this.help = help;
			this.onChange = onChange;
			dot = Motion.kept(label + " dot", 0.15);
			show();
		}

		private void show() {
			changed = normal != null && !Objects.equals(now, normal);
			rename();
			tip(help.apply(now));
		}

		@Override
		String value() {
			return name.apply(now);
		}

		@Override
		void press(int button) {
			T next = button == MIDDLE ? normal : values.get(Math.floorMod(values.indexOf(now) + (button == RIGHT ? -1 : 1), values.size()));
			if (next == null || next.equals(now)) return;
			before = value();
			since = Motion.now();
			way = button == RIGHT ? -1 : 1;
			now = next;
			show();
			onChange.accept(now);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			frame(g, over);
			int n = values.size();
			float room = getRight() - left() - 20, x = left(), t = Motion.out(Motion.since(since, 0.2));
			Type.SMALL.at(g, Type.SMALL.cut(label, room), x, getY() + 12, active ? Look.QUIET : Look.FAINT);
			// The old value slides out while the new one slides in.
			float whole = Draw.alpha;
			int shade = shade();
			if (t < 1) {
				Draw.alpha = whole * (1 - t) * (1 - t);
				Type.STRONG.at(g, Type.STRONG.cut(before, room), x - way * 9 * t, getY() + 23, shade);
				Draw.alpha = whole * t;
			}
			Type.STRONG.at(g, Type.STRONG.cut(value(), room), x + way * 9 * (1 - t), getY() + 23, shade);
			Draw.alpha = whole;
			Type.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 10 + over, getY() + height / 2f, Look.mix(Look.FAINT, Look.TEXT, over));
			// One dot for every choice, so it's clear how many there are.
			if (n > 8 || n < 2) return;
			float dx = x + 0.5f, y = getY() + height - 3.5f, here = dot.to(values.indexOf(now));
			for (int i = 0; i < n; i++) Draw.rect(g, dx + i * 5, y, 3.5f, 1, 0xFF3D4045);
			Draw.rect(g, dx + here * 5, y, 3.5f, 1, active ? Look.accent() : Look.FAINT);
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
			words(g, value, getRight() - left() - 20);
			Type.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 11, getY() + height / 2f, Look.mix(Look.FAINT, Look.TEXT, over));
		}
	}
}
