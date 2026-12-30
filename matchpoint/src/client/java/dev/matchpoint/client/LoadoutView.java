package dev.matchpoint.client;

import dev.matchpoint.Loadout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/** An inventory to fill in: armor on the left, backpack, hotbar, and the off hand on the right. */
class LoadoutView extends AbstractWidget {
	/** How big a place is. A little smaller on a small window. */
	static int cell() {
		return Minecraft.getInstance().getWindow().getGuiScaledHeight() < 270 ? 18 : 20;
	}

	static int wide() {
		return cell() * 11 + 8;
	}

	static int high() {
		return cell() * 4 + 4;
	}

	private final int CELL = cell();

	private final Loadouts from;
	private final Loadout loadout;
	private final List<ItemStack> items;
	/** Where the next item goes, or -1 to pick a fitting slot. */
	private int selected = -1;
	/** What the mouse was on when it was last drawn. */
	private int hovered = -1;
	private double since;
	/** A double click on something that can be enchanted. */
	java.util.function.IntConsumer onEnchant = slot -> {
	};

	LoadoutView(Loadouts from, Loadout loadout) {
		super(0, 0, wide(), high(), Component.literal("Loadout"));
		this.from = from;
		this.loadout = loadout;
		this.items = loadout == null ? List.of() : new ArrayList<>(loadout.read(Minecraft.getInstance().level.registryAccess()));
	}

	private void save() {
		loadout.write(items, Minecraft.getInstance().level.registryAccess());
		from.save();
	}

	List<ItemStack> items() {
		return items;
	}

	boolean isEmpty() {
		return items.stream().allMatch(ItemStack::isEmpty);
	}

	int selected() {
		return selected;
	}

	ItemStack get(int slot) {
		return items.get(slot);
	}

	void set(int slot, ItemStack stack) {
		items.set(slot, stack.copy());
		save();
	}

	private void swap(int a, int b) {
		ItemStack was = items.get(a);
		items.set(a, items.get(b));
		items.set(b, was);
		selected = -1;
		save();
	}

	/** Puts what's under the mouse on the hotbar, and what was there where it came from. */
	boolean toHotbar(int place) {
		if (hovered < 0 || hovered == place || items.get(hovered).isEmpty() && items.get(place).isEmpty()) return false;
		swap(hovered, place);
		return true;
	}

	void add(ItemStack stack) {
		ItemStack added = stack.copyWithCount(stack.getMaxStackSize());
		int slot = selected >= 0 ? selected : slotFor(stack);
		if (slot < 0) return;
		items.set(slot, added);
		selected = -1;
		save();
	}

	private int slotFor(ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		if (worn != null) {
			EquipmentSlot slot = worn.slot();
			int index = switch (slot) {
				case FEET -> 36;
				case LEGS -> 37;
				case CHEST -> 38;
				case HEAD -> 39;
				case OFFHAND -> Loadout.OFF_HAND;
				default -> -1;
			};
			if (index >= 0 && items.get(index).isEmpty()) return index;
		}
		for (int i = 0; i < Loadout.FIRST_ARMOR; i++) if (items.get(i).isEmpty()) return i;
		return -1;
	}

	private int slotX(int slot) {
		if (slot == Loadout.OFF_HAND) return getX() + CELL * 10 + 8;
		if (slot >= Loadout.FIRST_ARMOR) return getX();
		return getX() + CELL + 4 + slot % 9 * CELL;
	}

	private int slotY(int slot) {
		if (slot == Loadout.OFF_HAND) return getY() + CELL * 3 + 4;
		if (slot >= Loadout.FIRST_ARMOR) return getY() + (39 - slot) * CELL;
		return getY() + (slot < 9 ? CELL * 3 + 4 : (slot / 9 - 1) * CELL);
	}

	private int slotAt(double x, double y) {
		for (int i = 0; i < items.size(); i++) {
			if (x >= slotX(i) && x < slotX(i) + CELL && y >= slotY(i) && y < slotY(i) + CELL) return i;
		}
		return -1;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		if (loadout == null) {
			Draw.round(graphics, getX(), getY(), width, height, 6, Look.DEEP);
			Type.BODY.mid(graphics, "Click the plus, or an item", getX() + width / 2f, getY() + height / 2f, width, Look.QUIET);
			return;
		}
		int now = isHovered() ? slotAt(graphics.mouseX(), graphics.mouseY()) : -1;
		if (now != hovered) since = Motion.now();
		hovered = now;
		for (int i = 0; i < items.size(); i++) {
			int x = slotX(i), y = slotY(i);
			ItemStack stack = items.get(i);
			Draw.round(graphics, x + 0.5f, y + 0.5f, CELL - 1, CELL - 1, 4, Look.CARD);
			if (stack.isEmpty() && i >= Loadout.FIRST_ARMOR) Type.TITLE.icon(graphics, i == Loadout.OFF_HAND ? Glyph.SHIELD : i == 39 ? Glyph.HARD_HAT : i == 38 ? Glyph.SHIRT : Glyph.FOOTPRINTS, x + CELL / 2f, y + CELL / 2f, Look.fade(Look.FAINT, 0.45f));
			Look.slot(graphics, stack, x, y, CELL, i == hovered ? Motion.out(Motion.since(since, 0.12)) : 0, i == selected ? Look.GOLD : 0);
			if (!stack.isEmpty()) graphics.itemDecorations(Type.LABEL.font, stack, x + CELL / 2 - 8, y + CELL / 2 - 8);
		}
		if (hovered < 0) return;
		List<Component> help = new ArrayList<>();
		if (items.get(hovered).isEmpty()) {
			help.add(Component.literal(hovered == Loadout.OFF_HAND ? "Off hand" : hovered >= Loadout.FIRST_ARMOR ? List.of("Boots", "Leggings", "Chestplate", "Helmet").get(hovered - 36) : hovered < 9 ? "Hotbar" : "Backpack"));
		} else {
			help.addAll(Look.about(items.get(hovered)));
			help.add(gray("Right-click to remove, scroll for the amount"));
			if (EnchantScreen.fits(items.get(hovered))) help.add(gray("Double-click to enchant it"));
		}
		Stage.tipNow(items.get(hovered).isEmpty() ? hovered + "" : items.get(hovered), Look.words(help));
	}

	private static Component gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int slot = visible ? slotAt(event.x(), event.y()) : -1;
		if (slot < 0) return false;
		if (event.buttonInfo().isLeftMouse()) {
			if (doubleClick && EnchantScreen.fits(items.get(slot))) {
				selected = slot;
				onEnchant.accept(slot);
			} else if (selected >= 0 && selected != slot && !items.get(selected).isEmpty()) swap(selected, slot);
			else selected = selected == slot ? -1 : slot;
		} else {
			items.set(slot, ItemStack.EMPTY);
			save();
		}
		Sounds.click();
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int slot = visible ? slotAt(x, y) : -1;
		if (slot < 0 || items.get(slot).isEmpty() || scrollY == 0) return false;
		ItemStack stack = items.get(slot);
		int by = Minecraft.getInstance().hasShiftDown() ? 8 : 1;
		stack.setCount(Math.clamp(stack.getCount() + (scrollY > 0 ? by : -by), 1, stack.getMaxStackSize()));
		save();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
