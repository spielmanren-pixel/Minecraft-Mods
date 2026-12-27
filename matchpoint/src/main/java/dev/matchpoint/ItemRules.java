package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.Equippable;

/** Applies the item settings to what players carry. */
class ItemRules {
	private final Settings settings;
	/** Which slots each player was already using, so going over a limit removes the newest item. */
	private final Map<UUID, Set<Integer>> usedSlots = new HashMap<>();

	ItemRules(Settings settings) {
		this.settings = settings;
	}

	boolean isAllowed(Item item) {
		boolean listed = settings.items.contains(ItemGroups.id(item));
		return listed == (settings.listMode == Settings.ListMode.ONLY_ALLOW);
	}

	private boolean isAllowed(ItemStack stack) {
		if (!isAllowed(stack.getItem())) return false;
		if (settings.noEnchantments && stack.is(Items.ENCHANTED_BOOK)) return false;
		Stream<ItemStack> inside = Stream.of(
			stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream(),
			stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).itemCopies(),
			stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).itemCopies()
		).flatMap(s -> s);
		return inside.allMatch(this::isAllowed);
	}

	static int usedSlots(ServerPlayer player) {
		int n = 0;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (!inventory.getItem(i).isEmpty()) n++;
		return n;
	}

	/** Removes anything the player isn't allowed to have, and tells them why. */
	void enforce(ServerPlayer player, boolean gathering) {
		// While fighting, "only allow these" would eat every block and drop people pick up.
		boolean checkList = gathering || settings.listMode == Settings.ListMode.BAN;
		Inventory inventory = player.getInventory();
		String message = null;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty()) continue;
			if (!glowingArrowsStay()) {
				ItemStack plain = withoutGlow(stack);
				if (plain != stack) inventory.setItem(i, stack = plain);
			}
			if (checkList && !isAllowed(stack)) {
				message = stack.getHoverName().getString() + " is not allowed this round";
				inventory.setItem(i, ItemStack.EMPTY);
			} else if (settings.noEnchantments && stack.isEnchanted()) {
				stack.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
			}
		}
		ItemStack carried = player.containerMenu.getCarried();
		if (checkList && !carried.isEmpty() && !isAllowed(carried)) player.containerMenu.setCarried(ItemStack.EMPTY);
		if (gathering) {
			String limit = enforceLimits(player, inventory);
			if (limit != null) message = limit;
		}
		if (message != null) player.sendOverlayMessage(Component.literal(message).withStyle(ChatFormatting.RED));
	}

	private String enforceLimits(ServerPlayer player, Inventory inventory) {
		Set<Integer> before = usedSlots.getOrDefault(player.getUUID(), Set.of());
		// Slots that were already in use come first, so they win.
		List<Integer> order = new ArrayList<>(before);
		Collections.sort(order);
		for (int i = 0; i < inventory.getContainerSize(); i++) if (!before.contains(i)) order.add(i);
		int slotLimit = settings.gatherMode == Settings.GatherMode.ITEM_LIMIT ? settings.itemSlots : Integer.MAX_VALUE;
		Map<Item, Integer> sameItem = new HashMap<>();
		Set<Integer> now = new HashSet<>();
		String message = null;
		for (int slot : order) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) continue;
			if (settings.maxSameItem > 0 && sameItem.merge(stack.getItem(), 1, Integer::sum) > settings.maxSameItem) {
				message = "Limit: " + settings.maxSameItem + " of the same item";
				inventory.setItem(slot, ItemStack.EMPTY);
			} else if (now.size() >= slotLimit) {
				message = "You can only take " + slotLimit + (slotLimit == 1 ? " item" : " items");
				inventory.setItem(slot, ItemStack.EMPTY);
			} else {
				now.add(slot);
			}
		}
		usedSlots.put(player.getUUID(), now);
		return message;
	}

	private boolean glowingArrowsStay() {
		return settings.glowingArrows || settings.listMode == Settings.ListMode.ONLY_ALLOW && settings.items.contains(ItemGroups.id(Items.SPECTRAL_ARROW));
	}

	private ItemStack withoutGlow(ItemStack stack) {
		if (stack.is(Items.SPECTRAL_ARROW)) return new ItemStack(Items.ARROW, stack.getCount());
		ChargedProjectiles loaded = stack.get(DataComponents.CHARGED_PROJECTILES);
		if (loaded != null && loaded.itemCopies().anyMatch(s -> s.is(Items.SPECTRAL_ARROW))) {
			stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(loaded.itemCopies().map(this::withoutGlow).toList()));
		}
		return stack;
	}

	/** Items worth fighting with. Arrows are missing because they only come along with a bow. */
	private static final Set<String> USEFUL = Set.of("Melee weapons", "Bows and arrows", "Armor and shields", "Food", "Totems and golden apples",
		"Potions", "Explosives", "Tools", "Flying and teleporting", "Lava, water and other buckets");

	private List<Item> pool() {
		return BuiltInRegistries.ITEM.stream()
			.filter(i -> i != Items.AIR && isAllowed(i) && !isArrow(i) && !ItemGroups.OPERATOR_ITEMS.contains(ItemGroups.id(i)) && i.isEnabled(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS))
			.toList();
	}

	private static boolean isArrow(Item item) {
		return new ItemStack(item).is(ItemTags.ARROWS);
	}

	private static List<Item> useful(List<Item> pool) {
		return pool.stream().filter(i -> ItemGroups.ALL.stream().anyMatch(g -> USEFUL.contains(g.name()) && g.contains().test(i))).toList();
	}

	/** Random items, always starting with a weapon, some armor and food if those are allowed. */
	List<ItemStack> randomLoot(RandomSource random) {
		List<Item> pool = pool();
		List<ItemStack> loot = new ArrayList<>();
		for (String name : List.of("Melee weapons", "Armor and shields", "Food", "Armor and shields", "Bows and arrows", "Blocks")) {
			ItemGroups.Group group = ItemGroups.ALL.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
			List<Item> choices = pool.stream().filter(group.contains()).filter(i -> loot.stream().noneMatch(have -> sameSlot(have, i))).toList();
			if (!choices.isEmpty()) add(loot, choices, random);
		}
		List<Item> useful = useful(pool);
		while (!pool.isEmpty() && loot.size() < settings.randomItems) add(loot, useful.isEmpty() || random.nextInt(4) == 0 ? pool : useful, random);
		return loot.size() > settings.randomItems ? new ArrayList<>(loot.subList(0, settings.randomItems)) : loot;
	}

	/** What a supply drop holds. */
	List<ItemStack> supplies(RandomSource random) {
		List<Item> useful = useful(pool());
		List<ItemStack> loot = new ArrayList<>();
		while (!useful.isEmpty() && loot.size() < 6) add(loot, useful, random);
		return loot;
	}

	/** Two helmets are no use to anyone. */
	private static boolean sameSlot(ItemStack have, Item item) {
		Equippable a = have.get(DataComponents.EQUIPPABLE);
		Equippable b = item.components().get(DataComponents.EQUIPPABLE);
		return a != null && b != null && a.slot() == b.slot();
	}

	private void add(List<ItemStack> loot, List<Item> choices, RandomSource random) {
		Item item = choices.get(random.nextInt(choices.size()));
		ItemStack stack = new ItemStack(item);
		// Without this, potions would come out empty.
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			List<Holder.Reference<Potion>> potions = BuiltInRegistries.POTION.listElements().filter(p -> !p.value().getEffects().isEmpty()).toList();
			stack = PotionContents.createItemStack(item, potions.get(random.nextInt(potions.size())));
		}
		int max = stack.getMaxStackSize();
		if (max > 1) stack.setCount(1 + random.nextInt(Math.min(max, 32)));
		loot.add(stack);
		if ((item == Items.BOW || item == Items.CROSSBOW) && isAllowed(Items.ARROW)) loot.add(new ItemStack(Items.ARROW, 16 + random.nextInt(17)));
	}
}
