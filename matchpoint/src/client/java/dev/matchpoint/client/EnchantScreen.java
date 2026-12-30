package dev.matchpoint.client;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** One item: every enchantment that fits it, as high as you like, a name of its own, and whether it ever breaks. */
final class EnchantScreen extends Sheet {
	private final LoadoutView view;
	private final int slot;
	private final List<Integer> levels;
	private ItemStack stack;

	EnchantScreen(Screen parent, LoadoutView view, int slot, List<Integer> levels) {
		super(parent, view.get(slot).getHoverName().getString());
		this.view = view;
		this.slot = slot;
		this.levels = levels;
		stack = view.get(slot).copy();
	}

	private static List<Holder.Reference<Enchantment>> all(ItemStack stack) {
		return Minecraft.getInstance().level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().filter(e -> e.value().canEnchant(stack)).toList();
	}

	/** Whether there's anything to enchant about an item. */
	static boolean fits(ItemStack stack) {
		return !stack.isEmpty() && !stack.has(DataComponents.STORED_ENCHANTMENTS) && !all(stack).isEmpty();
	}

	@Override
	int most() {
		return 520;
	}

	@Override
	String about() {
		return "Drag, scroll with the arrow keys, or right-click to type a level.";
	}

	private void keep() {
		view.set(slot, stack);
	}

	private void set(Holder<Enchantment> what, int level) {
		EnchantmentHelper.updateEnchantments(stack, now -> now.set(what, level));
		keep();
	}

	@Override
	void build() {
		int columns = Math.clamp(room / 124, 2, 4), each = (room - 4 * (columns - 1)) / columns;
		EditBox name = addRenderableWidget(new EditBox(font, left, top, room - each - 4, 20, Component.literal("Its name")));
		name.setMaxLength(40);
		name.setHint(Component.literal("Give it a name of its own").withStyle(EditBox.SEARCH_HINT_STYLE));
		name.setValue(stack.has(DataComponents.CUSTOM_NAME) ? stack.get(DataComponents.CUSTOM_NAME).getString() : "");
		name.setResponder(text -> {
			if (text.isBlank()) stack.remove(DataComponents.CUSTOM_NAME);
			else stack.set(DataComponents.CUSTOM_NAME, Component.literal(text.strip()).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.AQUA)));
			keep();
		});
		if (stack.isDamageableItem() || stack.has(DataComponents.UNBREAKABLE)) {
			boolean never = stack.has(DataComponents.UNBREAKABLE);
			Flat breaks = addRenderableWidget(Flat.builder(Component.literal(never ? "Never breaks" : "Wears out"), b -> {
				if (never) stack.remove(DataComponents.UNBREAKABLE);
				else stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
				keep();
				rebuildWidgets();
			}).bounds(left + room - each, top, each, 20).build());
			if (never) breaks.tone(Look.GOOD);
		}
		List<Holder.Reference<Enchantment>> all = all(stack);
		int fit = Math.max(1, (tall - 24) / (Cell.HEIGHT + 3)) * columns;
		for (int i = 0; i < Math.min(fit, all.size()); i++) {
			Holder.Reference<Enchantment> what = all.get(i);
			String label = what.value().description().getString();
			int now = EnchantmentHelper.getItemEnchantmentLevel(what, stack);
			SettingSlider slider = addRenderableWidget(new SettingSlider(label, null, each, levels, now, 0, v -> v == 0 ? "None" : "" + v, v -> set(what, v), () -> minecraft.gui.setScreen(new NumberScreen(this, label, 0, levels.getLast(), now, 0, v -> "" + v, v -> {
				set(what, v);
				rebuildWidgets();
			}))));
			slider.setPosition(left + i % columns * (each + 4), top + 24 + i / columns * (Cell.HEIGHT + 3));
			slider.setTooltip(MatchpointScreen.tooltip("Normally up to " + what.value().getMaxLevel() + "."));
		}
		bar("Done", 0, 72, null, b -> onClose());
		bar("All of them", 1, 72, "Every one of them as high as it normally goes, apart from curses.", b -> {
			for (Holder.Reference<Enchantment> what : all) if (what.unwrapKey().map(key -> !GearScreen.NEVER.contains(key)).orElse(true)) EnchantmentHelper.updateEnchantments(stack, now -> now.set(what, what.value().getMaxLevel()));
			keep();
			rebuildWidgets();
		});
		bar("None", 2, 72, null, b -> {
			for (Holder.Reference<Enchantment> what : all) EnchantmentHelper.updateEnchantments(stack, now -> now.set(what, 0));
			keep();
			rebuildWidgets();
		});
	}
}
