package dev.matchpoint.client;

import dev.matchpoint.Loadout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/** The owner's own gear: put it together, make it as strong as you like, and get it. */
final class GearScreen extends KitScreen {
	/** These get worse or odd at high levels, or spoil another one. */
	static final Set<ResourceKey<Enchantment>> NEVER = Set.of(Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE, Enchantments.SILK_TOUCH, Enchantments.RIPTIDE, Enchantments.FROST_WALKER);
	/** The ones that just keep getting better. */
	private static final Set<ResourceKey<Enchantment>> STRONGER = Set.of(Enchantments.PROTECTION, Enchantments.FIRE_PROTECTION, Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.FEATHER_FALLING,
		Enchantments.RESPIRATION, Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS, Enchantments.LOOTING, Enchantments.EFFICIENCY, Enchantments.UNBREAKING, Enchantments.FORTUNE, Enchantments.POWER,
		Enchantments.IMPALING, Enchantments.DENSITY, Enchantments.BREACH, Enchantments.FIRE_ASPECT);
	private static final List<Integer> LEVELS = IntStream.rangeClosed(1, 255).filter(v -> v <= 20 || v <= 100 && v % 5 == 0 || v % 25 == 0 || v == 255).boxed().toList();
	private static final List<Integer> UP_TO = IntStream.concat(IntStream.of(0), LEVELS.stream().mapToInt(v -> v)).boxed().toList();
	private static String editing = "";
	private static int level = 10;

	GearScreen(MatchpointScreen panel) {
		super(panel, "My gear", Loadouts.MINE);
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
	String editing() {
		return editing;
	}

	@Override
	void edit(String id) {
		editing = id;
	}

	@Override
	List<Integer> levels() {
		return UP_TO;
	}

	@Override
	String about() {
		return "Only for you. Click an item to add it, then take all of it whenever you like.";
	}

	@Override
	void empty(int y) {
		int half = (LoadoutView.WIDTH - 4) / 2;
		put("Make OP gear", "Fills it with netherite, totems, golden apples and more, all enchanted far beyond the normal limits. Change anything you like after.", left, y, half, () -> fill(best(), null)).tone(Look.PINK);
		put("Copy what I carry", "Exactly what you're wearing and carrying now.", left + half + 4, y, LoadoutView.WIDTH - half - 4, () -> fill(mine(), null));
	}

	@Override
	void under(int y) {
		int all = 78;
		SettingSlider slider = addRenderableWidget(new SettingSlider("Level", "enchanted_book", LoadoutView.WIDTH - all - 4, LEVELS, level, 10, v -> "" + v, v -> level = v, () -> minecraft.gui.setScreen(new NumberScreen(this, "Enchantment level", 1, 255, level, 10, v -> "" + v, v -> {
			level = v;
			again();
		}))));
		slider.setPosition(left, y);
		slider.setTooltip(MatchpointScreen.tooltip("How strong Enchant all makes things. Normal enchanting stops at 5. Right-click to type a number."));
		put("Enchant all", "Puts every good enchantment on everything here, at this level.", left + LoadoutView.WIDTH - all, y + 4, all, () -> fill(view.items().stream().map(this::enchanted).toList(), null));
	}

	@Override
	void extra(int at, int width) {
		bar("Give it to me", at, width, "Puts all of it in your inventory. What's in the way moves aside.", b -> MatchpointScreen.give(current)).tone(Look.PINK).active = current != null;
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
}
