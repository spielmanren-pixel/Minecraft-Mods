package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import dev.matchpoint.Settings;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The item groups with their names. One click marks or unmarks a whole group. */
class GroupList extends AbstractScrollArea {
	private static final int ROW = 20;

	private record Row(ItemGroups.Group group, ItemStack icon, List<String> ids, List<FormattedCharSequence> help) {
	}

	private final Runnable onChange;
	private final List<Row> rows;

	GroupList(int width, int height, Runnable onChange) {
		super(0, 0, width, height, Component.literal("Groups"), defaultSettings(ROW));
		this.onChange = onChange;
		Font font = Minecraft.getInstance().font;
		rows = ItemGroups.ALL.stream().map(group -> {
			List<ItemStack> items = ItemGroups.items(group).stream().map(ItemStack::new).toList();
			// Say exactly what a click covers when there's room for it.
			String covers = items.size() <= 8 ? String.join(", ", items.stream().map(i -> i.getHoverName().getString()).toList()) : items.size() + " items";
			return new Row(group, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(group.icon()))), items.stream().map(i -> ItemGroups.id(i.getItem())).toList(),
				font.split(Component.literal(group.name() + "\n").append(Component.literal(covers).withStyle(ChatFormatting.GRAY)), 190));
		}).toList();
	}

	@Override
	protected int contentHeight() {
		return rows.size() * ROW;
	}

	private Row rowAt(double x, double y) {
		if (!isMouseOver(x, y) || x >= getRight() - scrollbarWidth()) return null;
		int index = (int) (y - getY() + scrollAmount()) / ROW;
		return index >= 0 && index < rows.size() ? rows.get(index) : null;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		Settings settings = MatchpointClient.settings();
		int color = settings.listMode == Settings.ListMode.BAN ? 0xFFFF5555 : 0xFF55FF55;
		Font font = Minecraft.getInstance().font;
		graphics.fill(getX(), getY(), getRight(), getBottom(), 0x60000000);
		graphics.enableScissor(getX(), getY(), getRight(), getBottom());
		Row hovered = rowAt(graphics.mouseX(), graphics.mouseY());
		int right = getRight() - scrollbarWidth() - 1;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			int y = getY() + i * ROW - (int) scrollAmount();
			if (y + ROW < getY() || y > getBottom()) continue;
			long marked = row.ids.stream().filter(settings.items::contains).count();
			boolean whole = marked == row.ids.size();
			if (whole) graphics.fill(getX(), y, right, y + ROW - 1, color & 0xFFFFFF | 0x60000000);
			if (row == hovered) graphics.fill(getX(), y, right, y + ROW - 1, 0x30FFFFFF);
			graphics.fakeItem(row.icon, getX() + 2, y + 1);
			// A strip on the left shows that some, but not all, are marked.
			if (marked > 0) graphics.fill(getX(), y, getX() + 2, y + ROW - 1, color);
			List<FormattedCharSequence> name = font.split(Component.literal(row.group.name()), right - getX() - 24);
			for (int line = 0; line < Math.min(2, name.size()); line++) {
				graphics.text(font, name.get(line), getX() + 22, y + (name.size() == 1 ? 6 : 1) + line * 9, whole ? 0xFFFFFFFF : 0xFFCCCCCC, false);
			}
		}
		graphics.disableScissor();
		extractScrollbar(graphics);
		if (hovered != null) graphics.setTooltipForNextFrame(hovered.help, graphics.mouseX(), graphics.mouseY());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || !isMouseOver(event.x(), event.y())) return false;
		if (updateScrolling(event)) return true;
		Row row = rowAt(event.x(), event.y());
		if (row == null) return false;
		Settings settings = MatchpointClient.settings();
		if (settings.items.containsAll(row.ids)) ItemGroups.unmark(row.group, settings.items);
		else settings.items.addAll(row.ids);
		playDownSound(Minecraft.getInstance().getSoundManager());
		onChange.run();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
