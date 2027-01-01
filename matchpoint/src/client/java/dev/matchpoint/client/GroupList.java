package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import dev.matchpoint.Settings;
import java.util.List;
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
	private static final int ROW = 24;

	private record Row(ItemGroups.Group group, ItemStack icon, List<String> ids, List<FormattedCharSequence> help, Motion.Glide lit, Motion.Glide over) {
	}

	private final Motion.Glide at = new Motion.Glide(0.13);
	private final Scroller.Line line = new Scroller.Line();
	private final Runnable onChange;
	private final List<Row> rows;

	GroupList(int width, int height, Runnable onChange) {
		super(0, 0, width, height, Component.literal("Groups"), defaultSettings(ROW));
		this.onChange = onChange;
		rows = ItemGroups.ALL.stream().map(group -> {
			List<ItemStack> items = ItemGroups.items(group).stream().map(ItemStack::new).toList();
			// Say exactly what a click covers when there's room for it.
			String covers = items.size() <= 3 ? String.join(", ", items.stream().map(i -> i.getHoverName().getString()).toList()) : items.size() + " items";
			return new Row(group, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(group.icon()))), items.stream().map(i -> ItemGroups.id(i.getItem())).toList(),
				Type.SMALL.lines(covers, 190), new Motion.Glide(0.15), new Motion.Glide(0.12, 0));
		}).toList();
	}

	@Override
	protected int contentHeight() {
		return rows.size() * ROW + 6;
	}

	private Row rowAt(double x, double y) {
		if (!isMouseOver(x, y) || x >= getRight() - Scroller.BAR - 1) return null;
		int index = (int) (y - getY() - 3 + scrollAmount()) / ROW;
		return index >= 0 && index < rows.size() ? rows.get(index) : null;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		Settings settings = MatchpointClient.settings();
		int color = settings.listMode == Settings.ListMode.BAN ? Look.BAD : Look.GOOD;
		float scroll = at.to((float) scrollAmount());
		Draw.round(graphics, getX(), getY(), width, height, Look.ROUND, Look.DEEP);
		graphics.enableScissor(getX(), getY() + 1, getRight(), getBottom() - 1);
		Row hovered = isHovered() ? rowAt(graphics.mouseX(), graphics.mouseY()) : null;
		int x = getX() + 3, wide = width - 6 - Scroller.BAR;
		graphics.pose().pushMatrix();
		graphics.pose().translate(0, -Draw.snap(scroll));
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			int y = getY() + 3 + i * ROW;
			long marked = row.ids.stream().filter(settings.items::contains).count();
			boolean whole = marked == row.ids.size();
			float lit = row.lit.to(whole ? 1 : marked > 0 ? 0.35f : 0), over = row.over.to(row == hovered ? 1 : 0);
			if (y + ROW < getY() + scroll || y > getBottom() + scroll) continue;
			if (lit > 0) Draw.round(graphics, x, y, wide, ROW - 1, Look.ROUND, Look.mix(Look.DEEP, color, 0.24f * lit));
			if (over > 0) Draw.round(graphics, x, y, wide, ROW - 1, Look.ROUND, Look.fade(0xFFFFFF, 0.07f * over));
			// A strip on the left shows that some, but not all, are marked.
			if (marked > 0) Draw.round(graphics, x, y + 5, 2, ROW - 11, 1, color);
			Look.item(graphics, row.icon, x + 5, y + (ROW - 17) / 2f, 1);
			List<FormattedCharSequence> name = Type.BODY.lines(row.group.name(), wide - 30);
			int shade = Look.mix(Look.QUIET, Look.TEXT, Math.max(over, whole ? 1 : 0)), n = Math.min(2, name.size());
			for (int l = 0; l < n; l++) Type.BODY.at(graphics, name.get(l), x + 26, y + (n == 1 ? 15 : 10.5f + l * 9), shade);
		}
		graphics.pose().popMatrix();
		int most = maxScrollAmount();
		if (most > 0) line.draw(graphics, this, isHovered(), scroll, most, contentHeight());
		graphics.disableScissor();
		if (hovered != null) Stage.tip(hovered, hovered.help);
	}

	@Override
	public void setScrollAmount(double to) {
		super.setScrollAmount(to);
		if (line != null) line.moved();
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
		Sounds.click();
		onChange.run();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
