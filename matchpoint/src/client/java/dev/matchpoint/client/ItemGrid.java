package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Every item in the game. Click one to ban or allow it. */
class ItemGrid extends AbstractScrollArea {
	private static final int CELL = 18;

	private record Entry(String id, String name, ItemStack icon) {
	}

	private final Runnable onChange;
	private final List<Entry> all;
	private List<Entry> shown = List.of();

	ItemGrid(int width, int height, Runnable onChange) {
		super(0, 0, width, height, Component.literal("Items"), defaultSettings(CELL));
		this.onChange = onChange;
		this.all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).map(ItemGrid::entry).toList();
	}

	private static Entry entry(Item item) {
		ItemStack stack = new ItemStack(item);
		return new Entry(ItemGroups.id(item), stack.getHoverName().getString(), stack);
	}

	void filter(String search, boolean selectedOnly) {
		String wanted = search.toLowerCase(Locale.ROOT).trim();
		Settings settings = MatchpointClient.settings();
		shown = new ArrayList<>(all.stream()
			.filter(e -> !selectedOnly || settings.items.contains(e.id))
			.filter(e -> e.name.toLowerCase(Locale.ROOT).contains(wanted) || e.id.contains(wanted.replace(' ', '_')))
			.toList());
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
		Settings settings = MatchpointClient.settings();
		boolean ban = settings.listMode == Settings.ListMode.BAN;
		graphics.fill(getX(), getY(), getRight(), getBottom(), 0x60000000);
		graphics.enableScissor(getX(), getY(), getRight(), getBottom());
		int scroll = (int) scrollAmount();
		int first = scroll / CELL * columns();
		int last = Math.min(shown.size(), first + (height / CELL + 2) * columns());
		for (int i = first; i < last; i++) {
			Entry entry = shown.get(i);
			int x = getX() + i % columns() * CELL;
			int y = getY() + i / columns() * CELL - scroll;
			boolean listed = settings.items.contains(entry.id);
			if (listed) {
				graphics.fill(x, y, x + CELL, y + CELL, ban ? 0xB0A02020 : 0xB0208030);
			}
			graphics.fakeItem(entry.icon, x + 1, y + 1);
			if (listed) graphics.outline(x, y, CELL, CELL, ban ? 0xFFFF5555 : 0xFF55FF55);
		}
		Entry hovered = entryAt(graphics.mouseX(), graphics.mouseY());
		if (hovered != null) {
			int index = shown.indexOf(hovered);
			int x = getX() + index % columns() * CELL;
			int y = getY() + index / columns() * CELL - scroll;
			graphics.fill(x, y, x + CELL, y + CELL, 0x50FFFFFF);
			boolean listed = settings.items.contains(hovered.id);
			String hint = ban ? listed ? "Banned. Click to unban" : "Click to ban" : listed ? "Allowed. Click to remove" : "Click to allow";
			graphics.setTooltipForNextFrame(Component.literal(hovered.name + "\n").append(Component.literal(hint).withStyle(net.minecraft.ChatFormatting.GRAY)).getString().lines()
				.map(l -> Component.literal(l).getVisualOrderText()).toList(), graphics.mouseX(), graphics.mouseY());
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
		Settings settings = MatchpointClient.settings();
		if (!settings.items.remove(entry.id)) settings.items.add(entry.id);
		playDownSound(Minecraft.getInstance().getSoundManager());
		onChange.run();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
