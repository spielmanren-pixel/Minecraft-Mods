package dev.matchpoint.client;

import com.google.gson.JsonElement;
import dev.matchpoint.Stacks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Puts a list of items together, such as a reward. */
class ItemsScreen extends Screen {
	private static final int CELL = 18;

	private final Screen parent;
	private final String help;
	private final List<ItemStack> all;
	private final List<ItemStack> chosen;
	private final Consumer<List<JsonElement>> onChange;
	private String search = "";

	ItemsScreen(Screen parent, String title, String help, List<ItemStack> all, List<JsonElement> now, Consumer<List<JsonElement>> onChange) {
		super(Component.literal(title));
		this.parent = parent;
		this.help = help;
		this.all = all;
		this.chosen = new ArrayList<>(Stacks.read(now, Minecraft.getInstance().level.registryAccess()));
		this.onChange = onChange;
	}

	@Override
	protected void init() {
		int wide = Math.min(CELL * 18 + 8, width - 16);
		int left = (width - wide) / 2;
		addRenderableWidget(new Look.Window(left - 8, 0, wide + 16, height - 2, 0, 30));
		addRenderableWidget(new StringWidget(left, 6, wide, 10, title.copy().withStyle(ChatFormatting.YELLOW).append(Component.literal(help == null ? "" : "   " + help).withStyle(ChatFormatting.GRAY)), font));
		int perRow = wide / CELL;
		int rows = (Stacks.MOST + perRow - 1) / perRow;
		addRenderableWidget(new Chosen(left, 20, perRow, rows));
		int y = 20 + rows * CELL + 4;
		EditBox find = addRenderableWidget(new EditBox(font, left, y, wide - 64, 20, Component.literal("Search")));
		find.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		find.setValue(search);
		addRenderableWidget(Flat.builder(Component.literal("Clear"), b -> {
			chosen.clear();
			changed();
		}).bounds(left + wide - 60, y, 60, 20).build());
		ItemGrid grid = addRenderableWidget(new ItemGrid(wide, height - y - 24 - 32, all) {
			@Override
			int color(ItemStack stack) {
				return chosen.stream().anyMatch(c -> ItemStack.isSameItemSameComponents(c, stack)) ? 0xFF55FF55 : 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
				lines.add(Component.literal(stack.getMaxStackSize() > 1 ? "Click to add one, shift-click for a full stack" : "Click to add").withStyle(ChatFormatting.GRAY));
				return lines;
			}

			@Override
			void clicked(ItemStack stack) {
				add(stack, minecraft.hasShiftDown() ? stack.getMaxStackSize() : 1);
			}
		});
		grid.setPosition(left, y + 24);
		grid.filter(search, id -> true);
		find.setResponder(text -> {
			search = text;
			grid.filter(text, id -> true);
		});
		addRenderableWidget(Flat.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 75, height - 26, 150, 20).build());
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

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** What's in the list so far. */
	private class Chosen extends AbstractWidget {
		private final int perRow;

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
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
			Font font = Minecraft.getInstance().font;
			int hovered = indexAt(graphics.mouseX(), graphics.mouseY());
			for (int i = 0; i < Stacks.MOST; i++) {
				int x = getX() + i % perRow * CELL, y = getY() + i / perRow * CELL;
				graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, i == hovered ? 0x90909090 : 0x90404040);
				if (i >= chosen.size()) continue;
				graphics.fakeItem(chosen.get(i), x + 1, y + 1);
				graphics.itemDecorations(font, chosen.get(i), x + 1, y + 1);
			}
			if (chosen.isEmpty()) graphics.text(font, "Nothing yet. Click items below to add them.", getX() + 6, getY() + 5, 0xFFCCCCCC, true);
			if (hovered < 0) return;
			List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, chosen.get(hovered)));
			lines.add(Component.literal("Right-click to remove, scroll to change the amount").withStyle(ChatFormatting.GRAY));
			graphics.setComponentTooltipForNextFrame(font, lines, graphics.mouseX(), graphics.mouseY());
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			int index = indexAt(event.x(), event.y());
			if (index < 0 || event.buttonInfo().isLeftMouse()) return false;
			chosen.remove(index);
			changed();
			playDownSound(Minecraft.getInstance().getSoundManager());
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
