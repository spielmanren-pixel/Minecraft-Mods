package dev.matchpoint.client;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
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
	private static final int CELL = 20;

	private record Entry(String id, String search, ItemStack icon) {
	}

	private final List<Entry> all;
	private List<Entry> shown = List.of();
	private final Motion.Glide at = new Motion.Glide(0.13);
	private final Scroller.Line line = new Scroller.Line();
	/** The one under the mouse, and since when. */
	private Entry on;
	private double since;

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

	/** The color of an item that is marked, or 0. */
	abstract int color(ItemStack stack);

	abstract List<Component> tooltip(ItemStack stack);

	abstract void clicked(ItemStack stack);

	void filter(String search, Predicate<String> ids) {
		String wanted = search.toLowerCase(Locale.ROOT).trim();
		shown = all.stream().filter(e -> ids.test(e.id)).filter(e -> e.search.contains(wanted) || e.id.contains(wanted.replace(' ', '_'))).toList();
		setScrollAmount(0);
		at.jump(0);
	}

	/** Goes there without gliding. */
	void jump(double to) {
		setScrollAmount(to);
		at.jump((float) scrollAmount());
	}

	private int columns() {
		return Math.max(1, (width - scrollbarWidth() - 4) / CELL);
	}

	/** What's left over goes to both sides. */
	private int left() {
		return getX() + (width - scrollbarWidth() - columns() * CELL) / 2;
	}

	private Entry entryAt(double x, double y) {
		if (!isMouseOver(x, y)) return null;
		int column = Math.floorDiv((int) Math.floor(x - left()), CELL);
		int row = (int) (y - getY() - 3 + scrollAmount()) / CELL;
		int index = row * columns() + column;
		return column >= 0 && column < columns() && index >= 0 && index < shown.size() ? shown.get(index) : null;
	}

	@Override
	protected int contentHeight() {
		return (shown.size() + columns() - 1) / columns() * CELL + 6;
	}

	@Override
	public void setScrollAmount(double to) {
		super.setScrollAmount(to);
		if (line != null) line.moved();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		Draw.round(graphics, getX(), getY(), width, height, Look.ROUND, Look.DEEP);
		graphics.enableScissor(getX(), getY() + 1, getRight(), getBottom() - 1);
		float scroll = at.to((float) scrollAmount());
		int columns = columns(), first = Math.max(0, (int) (scroll - 3) / CELL * columns), last = Math.min(shown.size(), first + (height / CELL + 2) * columns);
		Entry hovered = isHovered() ? entryAt(graphics.mouseX(), graphics.mouseY()) : null;
		if (hovered != on) {
			on = hovered;
			since = Motion.now();
		}
		graphics.pose().pushMatrix();
		float whole = Draw.snap(scroll);
		graphics.pose().translate(0, -whole);
		for (int i = first; i < last; i++) {
			Entry entry = shown.get(i);
			Look.slot(graphics, entry.icon, left() + i % columns * CELL, getY() + 3 + i / columns * CELL, CELL, entry == hovered ? Motion.out(Motion.since(since, 0.12)) : 0, color(entry.icon));
		}
		graphics.pose().popMatrix();
		if (shown.isEmpty()) Type.STRONG.mid(graphics, "Nothing found", getX() + width / 2f, getY() + height / 2f, width, Look.QUIET);
		int most = maxScrollAmount();
		if (most > 0) {
			if (scroll > 1) Draw.down(graphics, getX(), getY(), width, Math.min(12, scroll), Look.DEEP, Look.DEEP & 0xFFFFFF);
			if (scroll < most - 1) Draw.down(graphics, getX(), getBottom() - 14, width, 14, Look.DEEP & 0xFFFFFF, Look.DEEP);
			line.draw(graphics, this, isHovered(), scroll, most, contentHeight());
		}
		graphics.disableScissor();
		if (hovered != null) Stage.tipNow(hovered, Look.words(tooltip(hovered.icon)));
	}

	@Override
	protected void handleCursor(GuiGraphicsExtractor g) {
		if (on != null && isHovered()) g.requestCursor(CursorTypes.POINTING_HAND);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!visible || !isMouseOver(event.x(), event.y())) return false;
		if (updateScrolling(event)) return true;
		Entry entry = entryAt(event.x(), event.y());
		if (entry == null) return false;
		clicked(entry.icon);
		Sounds.click();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
