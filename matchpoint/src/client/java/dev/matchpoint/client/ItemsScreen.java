package dev.matchpoint.client;

import com.google.gson.JsonElement;
import dev.matchpoint.Stacks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Puts a list of items together, such as a reward. */
class ItemsScreen extends Sheet {
	private static final int CELL = 20;

	private final String help;
	private final List<ItemStack> all;
	private final List<ItemStack> chosen;
	private final Consumer<List<JsonElement>> onChange;
	private String search = "";

	ItemsScreen(Screen parent, String title, String help, List<ItemStack> all, List<JsonElement> now, Consumer<List<JsonElement>> onChange) {
		super(parent, title);
		this.help = help;
		this.all = all;
		this.chosen = new ArrayList<>(Stacks.read(now, Minecraft.getInstance().level.registryAccess()));
		this.onChange = onChange;
	}

	@Override
	int most() {
		return CELL * 18 + 28;
	}

	@Override
	String about() {
		return help == null || help.isBlank() ? "Click items to add them. Shift-click adds a stack." : help;
	}

	@Override
	void fill() {
		int perRow = room / CELL, rows = (Stacks.MOST + perRow - 1) / perRow;
		addRenderableWidget(new Chosen(left + (room - perRow * CELL) / 2, top, perRow, rows));
		int y = top + rows * CELL + 6;
		Field find = addRenderableWidget(new Field(left, y, room, 20, "Search", "Search items", Glyph.SEARCH));
		find.setValue(search);
		ItemGrid grid = addRenderableWidget(new ItemGrid(room, tall - rows * CELL - 32, all) {
			@Override
			int color(ItemStack stack) {
				return chosen.stream().anyMatch(c -> ItemStack.isSameItemSameComponents(c, stack)) ? Look.GOOD : 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				return Look.about(stack);
			}

			@Override
			void clicked(ItemStack stack) {
				add(stack, minecraft.hasShiftDown() ? stack.getMaxStackSize() : 1);
			}
		});
		grid.setPosition(left, y + 26);
		grid.filter(search, id -> true);
		find.setResponder(text -> {
			search = text;
			grid.filter(text, id -> true);
		});
		bar("Done", 0, 80, null, b -> onClose());
		addRenderableWidget(Flat.builder("Clear", b -> {
			chosen.clear();
			changed();
		}).bounds(x0 + 12, y0 + high - BAR + 7, 80, 20).icon(Glyph.TRASH_2).build());
	}

	private void add(ItemStack stack, int count) {
		for (ItemStack c : chosen) {
			if (!ItemStack.isSameItemSameComponents(c, stack) || c.getCount() >= c.getMaxStackSize()) continue;
			c.setCount(Math.min(c.getMaxStackSize(), c.getCount() + count));
			changed();
			return;
		}
		if (chosen.size() >= Stacks.MOST) return;
		chosen.add(stack.copyWithCount(count));
		changed();
	}

	private void changed() {
		onChange.accept(Stacks.write(chosen, minecraft.level.registryAccess()));
	}

	/** What's in the list so far. */
	private class Chosen extends AbstractWidget {
		private final int perRow;
		private int on = -1;
		private double since;

		Chosen(int x, int y, int perRow, int rows) {
			super(x, y, perRow * CELL, rows * CELL, Component.literal("Chosen items"));
			this.perRow = perRow;
		}

		private int indexAt(double x, double y) {
			if (!isMouseOver(x, y)) return -1;
			int index = (int) (y - getY()) / CELL * perRow + (int) (x - getX()) / CELL;
			return index < chosen.size() ? index : -1;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			int hovered = isHovered() ? indexAt(g.mouseX(), g.mouseY()) : -1;
			if (hovered != on) since = Motion.now();
			on = hovered;
			for (int i = 0; i < Stacks.MOST; i++) {
				int x = getX() + i % perRow * CELL, y = getY() + i / perRow * CELL;
				Draw.round(g, x + 0.5f, y + 0.5f, CELL - 1, CELL - 1, 4, Look.CARD);
				if (i >= chosen.size()) continue;
				Look.slot(g, chosen.get(i), x, y, CELL, i == hovered ? Motion.out(Motion.since(since, 0.12)) : 0, 0);
				g.itemDecorations(Type.LABEL.font, chosen.get(i), x + 2, y + 2);
			}
			if (chosen.isEmpty()) Type.BODY.mid(g, "Nothing yet. Click items below to add them.", getX() + width / 2f, getY() + CELL / 2f, width, Look.QUIET);
			if (hovered < 0) return;
			List<Component> lines = new ArrayList<>(Look.about(chosen.get(hovered)));
			lines.add(Component.literal("Right-click to remove, scroll for the amount").withStyle(ChatFormatting.GRAY));
			Stage.tipNow(chosen.get(hovered), Look.words(lines));
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			int index = indexAt(event.x(), event.y());
			if (index < 0 || event.buttonInfo().isLeftMouse()) return false;
			chosen.remove(index);
			changed();
			Sounds.click();
			return true;
		}

		@Override
		public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
			int index = indexAt(x, y);
			if (index < 0 || scrollY == 0) return false;
			ItemStack stack = chosen.get(index);
			stack.setCount(Math.clamp(stack.getCount() + (scrollY > 0 ? 1 : -1), 1, stack.getMaxStackSize()));
			changed();
			return true;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
