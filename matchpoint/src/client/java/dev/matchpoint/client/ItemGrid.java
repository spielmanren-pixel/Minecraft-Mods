package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A scrolling grid of items to click. What a click does is up to whoever made it. */
abstract class ItemGrid extends AbstractScrollArea {
	private static final int CELL = 18;

	private record Entry(String id, String search, ItemStack icon) {
	}

	private final List<Entry> all;
	private List<Entry> shown = List.of();

	ItemGrid(int width, int height, List<ItemStack> items) {
		super(0, 0, width, height, Component.literal("Items"), defaultSettings(CELL));
		this.all = items.stream().map(ItemGrid::entry).toList();
		shown = all;
	}

	private static Entry entry(ItemStack stack) {
		String text = stack.getHoverName().getString();
		// All enchanted books have the same name, so search what's in them too.
		if (stack.is(Items.ENCHANTED_BOOK)) {
			text += String.join(" ", Screen.getTooltipFromItem(Minecraft.getInstance(), stack).stream().map(Component::getString).toList());
		}
		return new Entry(ItemGroups.id(stack.getItem()), text.toLowerCase(Locale.ROOT), stack);
	}

	/** The outline of an item that is marked, or 0. */
	abstract int color(ItemStack stack);

	abstract List<Component> tooltip(ItemStack stack);

	abstract void clicked(ItemStack stack);

	void filter(String search, Predicate<String> ids) {
		String wanted = search.toLowerCase(Locale.ROOT).trim();
		shown = all.stream().filter(e -> ids.test(e.id)).filter(e -> e.search.contains(wanted) || e.id.contains(wanted.replace(' ', '_'))).toList();
		setScrollAmount(0);
	}

	private int columns() {
		return Math.max(1, (width - scrollbarWidth() - 2) / CELL);
	}

	private Entry entryAt(double x, double y) {
		if (!isMouseOver(x, y)) return null;
		int column = (int) (x - getX()) / CELL;
		int row = (int) (y - getY() + scrollAmount()) / CELL;
		int index = row * columns() + column;
		return column < columns() && index >= 0 && index < shown.size() ? shown.get(index) : null;
	}

	@Override
	protected int contentHeight() {
		return (shown.size() + columns() - 1) / columns() * CELL;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		graphics.fill(getX(), getY(), getRight(), getBottom(), 0x60000000);
		graphics.enableScissor(getX(), getY(), getRight(), getBottom());
		int scroll = (int) scrollAmount();
		int first = scroll / CELL * columns();
		int last = Math.min(shown.size(), first + (height / CELL + 2) * columns());
		for (int i = first; i < last; i++) {
			Entry entry = shown.get(i);
			int x = getX() + i % columns() * CELL;
			int y = getY() + i / columns() * CELL - scroll;
			int color = color(entry.icon);
			if (color != 0) graphics.fill(x, y, x + CELL, y + CELL, color & 0xFFFFFF | 0x70000000);
			graphics.fakeItem(entry.icon, x + 1, y + 1);
			if (color != 0) graphics.outline(x, y, CELL, CELL, color);
		}
		Entry hovered = entryAt(graphics.mouseX(), graphics.mouseY());
		if (hovered != null) {
			int index = shown.indexOf(hovered);
			int x = getX() + index % columns() * CELL;
			int y = getY() + index / columns() * CELL - scroll;
			graphics.fill(x, y, x + CELL, y + CELL, 0x50FFFFFF);
			graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tooltip(hovered.icon), graphics.mouseX(), graphics.mouseY());
		}
		if (shown.isEmpty()) graphics.centeredText(Minecraft.getInstance().font, "Nothing found", getX() + width / 2, getY() + height / 2 - 4, 0xFFAAAAAA);
		graphics.disableScissor();
		extractScrollbar(graphics);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || !isMouseOver(event.x(), event.y())) return false;
		if (updateScrolling(event)) return true;
		Entry entry = entryAt(event.x(), event.y());
		if (entry == null) return false;
		clicked(entry.icon);
		playDownSound(Minecraft.getInstance().getSoundManager());
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
