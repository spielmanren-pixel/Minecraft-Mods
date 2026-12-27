package dev.matchpoint.client;

import dev.matchpoint.Loadout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/** The owner's own gear: put it together, make it as strong as you like, and get it. */
class GearScreen extends Screen {
	/** These get worse or odd at high levels, or spoil another one. */
	private static final Set<ResourceKey<Enchantment>> NEVER = Set.of(Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE, Enchantments.SILK_TOUCH, Enchantments.RIPTIDE, Enchantments.FROST_WALKER);
	/** The ones that just keep getting better. */
	private static final Set<ResourceKey<Enchantment>> STRONGER = Set.of(Enchantments.PROTECTION, Enchantments.FIRE_PROTECTION, Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.FEATHER_FALLING,
		Enchantments.RESPIRATION, Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS, Enchantments.LOOTING, Enchantments.EFFICIENCY, Enchantments.UNBREAKING, Enchantments.FORTUNE, Enchantments.POWER,
		Enchantments.IMPALING, Enchantments.DENSITY, Enchantments.BREACH, Enchantments.FIRE_ASPECT);
	private static final List<Integer> LEVELS = IntStream.rangeClosed(1, 255).filter(v -> v <= 20 || v <= 100 && v % 5 == 0 || v % 25 == 0 || v == 255).boxed().toList();
	private static String editing = "";
	private static int level = 10;

	private final MatchpointScreen parent;

	GearScreen(MatchpointScreen parent) {
		super(Component.literal("My gear"));
		this.parent = parent;
	}

	/** What's in it, one line per kind of item. */
	static String contents(Loadout gear) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (ItemStack stack : gear.read(Minecraft.getInstance().level.registryAccess())) if (!stack.isEmpty()) counts.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
		if (counts.isEmpty()) return "Nothing yet";
		List<String> lines = new ArrayList<>(counts.entrySet().stream().limit(12).map(e -> (e.getValue() > 1 ? e.getValue() + " " : "") + e.getKey()).toList());
		if (counts.size() > 12) lines.add("and " + (counts.size() - 12) + " more");
		return String.join("\n", lines);
	}

	@Override
	protected void init() {
		List<Loadout> all = Loadouts.MINE.all();
		Loadout found = Loadouts.MINE.find(editing);
		Loadout current = found == null && !all.isEmpty() ? all.getFirst() : found;
		editing = current == null ? "" : current.id;
		int wide = Math.min(width - 16, 460);
		int left = (width - wide) / 2;
		int half = LoadoutView.WIDTH;

		EditBox name = addRenderableWidget(new EditBox(font, left, 8, half - 60, 20, Component.literal("Name")));
		name.setMaxLength(24);
		name.setHint(Component.literal(current == null ? "No gear yet" : "Name").withStyle(EditBox.SEARCH_HINT_STYLE));
		name.setValue(current == null ? "" : current.name);
		name.setEditable(current != null);
		name.setResponder(text -> {
			if (current == null || text.isBlank()) return;
			current.name = text.trim();
			Loadouts.MINE.save();
		});
		button(current == null ? "Next" : all.indexOf(current) + 1 + " of " + all.size(), "Show the next one. Shift-click goes back.", left + half - 56, 8, 56, all.size() > 1, () -> {
			editing = all.get((all.indexOf(current) + (minecraft.hasShiftDown() ? all.size() - 1 : 1)) % all.size()).id;
			rebuildWidgets();
		});
		int third = (wide - half - 12) / 3;
		int x = left + half + 4;
		button("New", "Make another one. They stay saved until you delete them.", x, 8, third, true, () -> {
			editing = Loadouts.MINE.create().id;
			rebuildWidgets();
		});
		LoadoutView view = addRenderableWidget(new LoadoutView(Loadouts.MINE, current));
		view.setPosition(left, 32);
		button("Copy mine", "Save exactly what you're wearing and carrying now.", x + third + 4, 8, third, true, () -> {
			List<ItemStack> mine = new ArrayList<>();
			for (int i = 0; i < Loadout.SLOTS; i++) mine.add(minecraft.player.getInventory().getItem(i));
			fill(current, mine);
		});
		Button delete = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> {
			if (!b.getMessage().getString().equals("Sure?")) {
				b.setMessage(Component.literal("Sure?").withStyle(ChatFormatting.RED));
				return;
			}
			Loadouts.MINE.delete(current);
			rebuildWidgets();
		}).bounds(x + 2 * third + 8, 8, third, 20).build());
		delete.active = current != null;

		int y = 32 + LoadoutView.HEIGHT + 4;
		if (current == null || view.items().stream().allMatch(ItemStack::isEmpty)) {
			button("Make OP gear", "Fills it with netherite, totems, golden apples and more, all enchanted far beyond the normal limits. Change anything you like after.", left, y, half, true, () -> fill(current, best()));
		} else {
			SettingSlider slider = addRenderableWidget(new SettingSlider(half - 84, LEVELS, level, v -> "Level " + v, v -> level = v, () -> minecraft.gui.setScreen(new NumberScreen(this, "Enchantment level", 1, 255, level, 10, v -> "" + v, v -> {
				level = v;
				rebuildWidgets();
			}))));
			slider.setPosition(left, y);
			slider.setTooltip(tip("How strong Enchant all makes things. Normal enchanting stops at 5. Right-click to type a number."));
			button("Enchant all", "Puts every good enchantment on everything here, at this level.", left + half - 80, y, 80, true, () -> fill(current, view.items().stream().map(this::enchanted).toList()));
		}
		Button give = button("Give it to me", "Puts all of it in your inventory. What's in the way moves aside.", left, y + 24, half, current != null, () -> MatchpointScreen.give(current));
		give.setMessage(give.getMessage().copy().withStyle(ChatFormatting.LIGHT_PURPLE));

		int gridWidth = wide - half - 4;
		EditBox find = addRenderableWidget(new EditBox(font, x, 32, gridWidth, 20, Component.literal("Search")));
		find.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		ItemGrid grid = addRenderableWidget(new ItemGrid(gridWidth, height - 56 - 32, parent.creativeItems()) {
			@Override
			int color(ItemStack stack) {
				return 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
				if (current != null) lines.add(Component.literal("Click to add").withStyle(ChatFormatting.GRAY));
				return lines;
			}

			@Override
			void clicked(ItemStack stack) {
				if (current == null) return;
				boolean empty = view.items().stream().allMatch(ItemStack::isEmpty);
				view.add(stack);
				// The buttons for enchanting only make sense now.
				if (empty) rebuildWidgets();
			}
		});
		grid.setPosition(x, 56);
		find.setResponder(text -> grid.filter(text, id -> true));
		button("Back", null, width / 2 - 75, height - 26, 150, true, this::onClose);
	}

	private Button button(String text, String help, int x, int y, int width, boolean active, Runnable action) {
		Button button = addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, width, 20).tooltip(help == null ? null : tip(help)).build());
		button.active = active;
		return button;
	}

	private static Tooltip tip(String text) {
		return Tooltip.create(Component.literal(text));
	}

	/** Makes a new one when there's none yet. */
	private void fill(Loadout current, List<ItemStack> items) {
		Loadout gear = current == null ? Loadouts.MINE.create() : current;
		gear.write(items, minecraft.level.registryAccess());
		Loadouts.MINE.save();
		editing = gear.id;
		rebuildWidgets();
	}

	/** Every enchantment that fits and helps. */
	private ItemStack enchanted(ItemStack stack) {
		ItemStack result = stack.copy();
		if (stack.isEmpty() || stack.is(Items.BOOK) || stack.has(DataComponents.STORED_ENCHANTMENTS)) return result;
		List<Holder.Reference<Enchantment>> all = minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
			.filter(e -> e.value().canEnchant(stack) && NEVER.stream().noneMatch(e::is)).toList();
		if (!all.isEmpty()) EnchantmentHelper.updateEnchantments(result, now -> all.forEach(e -> now.set(e, STRONGER.stream().anyMatch(e::is) ? level : e.value().getMaxLevel())));
		return result;
	}

	private List<ItemStack> best() {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < Loadout.SLOTS; i++) items.add(ItemStack.EMPTY);
		List<Item> first = List.of(Items.NETHERITE_SWORD, Items.MACE, Items.BOW, Items.NETHERITE_AXE, Items.NETHERITE_PICKAXE, Items.ENCHANTED_GOLDEN_APPLE, Items.ENDER_PEARL, Items.WATER_BUCKET, Items.COOKED_BEEF,
			Items.ELYTRA, Items.FIREWORK_ROCKET, Items.NETHERITE_SPEAR, Items.TRIDENT, Items.CROSSBOW, Items.NETHERITE_SHOVEL, Items.SHIELD, Items.ARROW, Items.WIND_CHARGE, Items.TOTEM_OF_UNDYING, Items.TOTEM_OF_UNDYING, Items.OBSIDIAN);
		for (int i = 0; i < first.size(); i++) items.set(i, full(first.get(i)));
		items.set(36, full(Items.NETHERITE_BOOTS));
		items.set(37, full(Items.NETHERITE_LEGGINGS));
		items.set(38, full(Items.NETHERITE_CHESTPLATE));
		items.set(39, full(Items.NETHERITE_HELMET));
		items.set(Loadout.OFF_HAND, full(Items.TOTEM_OF_UNDYING));
		return items.stream().map(this::enchanted).toList();
	}

	private static ItemStack full(Item item) {
		ItemStack stack = new ItemStack(item);
		stack.setCount(stack.getMaxStackSize());
		return stack;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
