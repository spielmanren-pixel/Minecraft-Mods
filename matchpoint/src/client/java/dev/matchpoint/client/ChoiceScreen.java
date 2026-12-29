package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A list to pick from, with every choice explained. For settings with too many choices to click through. */
class ChoiceScreen<T> extends Screen {
	private final Screen parent;
	private final List<T> values;
	private final Predicate<T> on;
	private final Function<T, String> name;
	private final Function<T, String> help;
	private final Consumer<T> onPick;
	/** The heading above each choice, for long lists. */
	private Function<T, String> group;
	/** Turns everything off. Set when any number can be on. */
	private Runnable clear;

	ChoiceScreen(Screen parent, String title, List<T> values, T current, Function<T, String> name, Function<T, String> help, Consumer<T> onPick) {
		super(Component.literal(title));
		this.parent = parent;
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
		super(Component.literal(title));
		this.parent = parent;
		this.values = values;
		this.on = on;
		this.name = name;
		this.help = help;
		this.onPick = onPick;
		this.group = group;
		this.clear = clear;
	}

	@Override
	protected void init() {
		int listWidth = Math.min(340, width - 16);
		int left = (width - listWidth) / 2;
		addRenderableWidget(new StringWidget(left, 8, listWidth, 12, title.copy().withStyle(ChatFormatting.YELLOW), font));
		Choices list = addRenderableWidget(new Choices(left, 24, listWidth, height - 24 - 32));
		list.showCurrent();
		if (clear == null) {
			addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(width / 2 - 75, height - 26, 150, 20).build());
			return;
		}
		addRenderableWidget(Button.builder(Component.literal("All off"), b -> clear.run()).bounds(width / 2 - 102, height - 26, 100, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 + 2, height - 26, 100, 20).build());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private class Choices extends AbstractScrollArea {
		private static final int ROW = 32;
		private static final int HEADING = 14;
		/** Where each choice starts. */
		private final List<Integer> tops = new ArrayList<>();
		private int total;
		private final List<List<FormattedCharSequence>> lines;

		Choices(int x, int y, int width, int height) {
			super(x, y, width, height, Component.literal("Choices"), defaultSettings(ROW));
			String above = null;
			for (T value : values) {
				if (group != null && !group.apply(value).equals(above)) {
					above = group.apply(value);
					total += HEADING;
				}
				tops.add(total);
				total += ROW;
			}
			lines = values.stream().map(v -> font.split(Component.literal(help.apply(v)), width - 20)).toList();
		}

		void showCurrent() {
			int first = values.stream().filter(on).findFirst().map(values::indexOf).orElse(0);
			setScrollAmount(tops.get(first) - height / 2.0 + ROW / 2.0);
		}

		@Override
		protected int contentHeight() {
			return total;
		}

		private int rowAt(double x, double y) {
			if (!isMouseOver(x, y) || x >= getRight() - scrollbarWidth()) return -1;
			int at = (int) (y - getY() + scrollAmount());
			for (int i = 0; i < tops.size(); i++) if (at >= tops.get(i) && at < tops.get(i) + ROW) return i;
			return -1;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
			Font font = Minecraft.getInstance().font;
			graphics.fill(getX(), getY(), getRight(), getBottom(), 0x80000000);
			graphics.enableScissor(getX(), getY(), getRight(), getBottom());
			int hovered = rowAt(graphics.mouseX(), graphics.mouseY());
			int right = getRight() - scrollbarWidth() - 1;
			for (int i = 0; i < values.size(); i++) {
				int y = getY() + tops.get(i) - (int) scrollAmount();
				if (y + ROW < getY() || y - HEADING > getBottom()) continue;
				if (group != null && (i == 0 || tops.get(i) - tops.get(i - 1) > ROW)) graphics.text(font, group.apply(values.get(i)), getX() + 6, y - 10, 0xFFFFFF55, true);
				boolean chosen = on.test(values.get(i));
				if (chosen) graphics.fill(getX(), y, right, y + ROW - 1, 0x6030A040);
				if (i == hovered) graphics.fill(getX(), y, right, y + ROW - 1, 0x30FFFFFF);
				graphics.text(font, name.apply(values.get(i)), getX() + 6, y + 3, chosen ? 0xFF55FF55 : 0xFFFFFFFF, true);
				for (int line = 0; line < Math.min(2, lines.get(i).size()); line++) graphics.text(font, lines.get(i).get(line), getX() + 6, y + 13 + line * 9, 0xFFAAAAAA, false);
			}
			graphics.disableScissor();
			extractScrollbar(graphics);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (!isMouseOver(event.x(), event.y())) return false;
			if (updateScrolling(event)) return true;
			int row = rowAt(event.x(), event.y());
			if (row < 0) return false;
			playDownSound(Minecraft.getInstance().getSoundManager());
			if (clear == null) onClose();
			onPick.accept(values.get(row));
			return true;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
