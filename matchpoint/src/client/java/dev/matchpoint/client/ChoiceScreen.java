package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Things to pick from, with every one explained. For settings with too many choices to click through. */
final class ChoiceScreen<T> extends Sheet {
	private final List<T> values;
	private final Predicate<T> on;
	private final Function<T, String> name;
	private final Function<T, String> help;
	private final Consumer<T> onPick;
	/** The heading above each choice, for long lists. */
	private Function<T, String> group;
	/** Turns everything off. Set when any number can be on. */
	private Runnable clear;
	private Scroller scroll;
	private double scrolled = -1;
	private String find = "";

	ChoiceScreen(Screen parent, String title, List<T> values, T current, Function<T, String> name, Function<T, String> help, Consumer<T> onPick) {
		super(parent, title);
		this.values = values;
		this.on = v -> v.equals(current);
		this.name = name;
		this.help = help;
		this.onPick = onPick;
	}

	ChoiceScreen<T> grouped(Function<T, String> group) {
		this.group = group;
		return this;
	}

	/** Several can be on at once. A click turns one on or off, and the list stays open. */
	ChoiceScreen(Screen parent, String title, List<T> values, Predicate<T> on, Function<T, String> group, Function<T, String> name, Function<T, String> help, Consumer<T> onPick, Runnable clear) {
		super(parent, title);
		this.values = values;
		this.on = on;
		this.name = name;
		this.help = help;
		this.onPick = onPick;
		this.group = group;
		this.clear = clear;
	}

	@Override
	int most() {
		return values.size() > 6 ? 500 : 340;
	}

	@Override
	int highest() {
		return values.size() > 6 ? 420 : 46 + (values.size() * (One.HIGH + 5)) + bar();
	}

	@Override
	int bar() {
		return clear == null ? 10 : BAR;
	}

	@Override
	void fill() {
		boolean pictures = values.stream().anyMatch(Scenery::has);
		int columns = values.size() > 6 && room >= 330 ? 2 : 1, column = (room - 8 - 5 * (columns - 1)) / columns, y = top;
		if (values.size() > 14) {
			Field box = addRenderableWidget(new Field(left, y, room - 6, 20, "Search in these", "Search", Glyph.SEARCH));
			box.setValue(find);
			box.setResponder(text -> {
				find = text;
				list(columns, column, top + 26, pictures);
			});
			y += 26;
		}
		list(columns, column, y, pictures);
		if (clear == null) return;
		bar("Done", 0, 84, null, b -> onClose()).tone(Look.GOOD);
		bar("All off", 1, 84, null, b -> {
			clear.run();
			scrolled = scroll.getScrollAmount();
			list(columns, column, top + (values.size() > 14 ? 26 : 0), pictures);
		});
	}

	private void list(int columns, int column, int y, boolean pictures) {
		if (scroll != null) removeWidget(scroll);
		GridLayout grid = new GridLayout().spacing(5);
		GridLayout.RowHelper rows = grid.createRowHelper(columns);
		String above = null, words = find.strip().toLowerCase(java.util.Locale.ROOT);
		One<T> chosen = null;
		for (T value : values) {
			if (!words.isEmpty() && !(name.apply(value) + " " + help.apply(value)).toLowerCase(java.util.Locale.ROOT).contains(words)) continue;
			if (group != null && !group.apply(value).equals(above)) {
				above = group.apply(value);
				rows.addChild(new Still.Heading(column * columns + 5 * (columns - 1), above), columns);
			}
			One<T> one = new One<>(this, value, column, pictures);
			if (chosen == null && on.test(value)) chosen = one;
			rows.addChild(one);
		}
		scroll = addRenderableWidget(new Scroller(grid, left, y, room - 2, y0 + high - bar() - 2 - y));
		if (scrolled >= 0) scroll.jump(scrolled);
		else {
			// It opens with what's chosen now in view.
			if (chosen != null) scroll.jump(chosen.getY() - scroll.getY() - scroll.getHeight() / 2.0 + One.HIGH / 2.0);
			scroll.come(1);
		}
		scrolled = -1;
	}

	/** One of them. */
	private static final class One<T> extends Piece {
		static final int HIGH = 38;
		private final ChoiceScreen<T> screen;
		private final T value;
		private final ItemStack icon;
		private final boolean picture;
		private final List<FormattedCharSequence> lines;
		private final Motion.Glide lit = new Motion.Glide(0.16);

		One(ChoiceScreen<T> screen, T value, int width, boolean pictures) {
			super(width, HIGH, Component.literal(screen.name.apply(value)));
			this.screen = screen;
			this.value = value;
			String of = dev.matchpoint.Icons.value(value);
			picture = pictures;
			icon = of.equals("paper") ? null : Look.picture(of);
			lines = Type.SMALL.lines(screen.help.apply(value), width - left() - 9);
			if (lines.size() > 2) tip(screen.help.apply(value));
		}

		private int left() {
			return picture ? 62 : icon != null ? 38 : 10;
		}

		@Override
		void press(int button) {
			if (screen.clear == null) screen.onClose();
			else Sounds.flip(!screen.on.test(value));
			screen.onPick.accept(value);
		}

		@Override
		float round() {
			return 6;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float on = lit.to(screen.on.test(value) ? 1 : 0);
			int x = getX(), y = getY(), accent = Look.accent(), n = Math.min(2, lines.size());
			int fill = Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.CARD, accent, 0.24f), on);
			Draw.round(g, x, y, width, height, 6, fill);
			if (over + on > 0) Draw.ring(g, x, y, width, height, 6, Look.fade(on > 0 ? accent : Look.EDGE_OVER, Math.max(over * 0.7f, on * 0.8f)));
			if (picture) {
				Scenery.still(g, value, x + 5, y + 5, 49, 28);
				Draw.cut(g, x + 5, y + 5, 49, 28, 4, fill, Draw.ALL);
			} else if (icon != null) {
				Draw.round(g, x + 6, y + 6, 26, 26, 7, Look.mix(Look.DEEP, accent, 0.25f * on));
				Look.item(g, icon, x + 11, y + 11, 1);
			}
			float at = x + left();
			Type.STRONG.at(g, Type.STRONG.cut(getMessage(), width - left() - 18), at, y + (n > 1 ? 12 : n == 1 ? 17 : 22), Look.mix(Look.TEXT, Look.mix(accent, 0xFFFFFFFF, 0.6f), on));
			for (int i = 0; i < n; i++) Type.SMALL.at(g, lines.get(i), at, y + (n > 1 ? 22 : 28) + i * 9.5f, Look.mix(Look.QUIET, 0xFFC4CEDD, over));
			if (on > 0) Type.STRONG.icon(g, Glyph.CHECK, getRight() - 11, y + 10, Look.fade(Look.mix(accent, 0xFFFFFFFF, 0.3f), on));
		}
	}
}
