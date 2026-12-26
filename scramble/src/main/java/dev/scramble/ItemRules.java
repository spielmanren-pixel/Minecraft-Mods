package dev.scramble;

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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;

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

	/** Random items, always starting with a weapon, some armor and food if those are allowed. */
	List<ItemStack> randomLoot(RandomSource random) {
		List<Item> pool = BuiltInRegistries.ITEM.stream()
			.filter(i -> i != Items.AIR && isAllowed(i) && !ItemGroups.OPERATOR_ITEMS.contains(ItemGroups.id(i)) && i.isEnabled(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS))
			.toList();
		List<ItemStack> loot = new ArrayList<>();
		if (pool.isEmpty()) return loot;
		for (String name : List.of("Melee weapons", "Armor and shields", "Food", "Armor and shields", "Blocks", "Bows and arrows")) {
			if (loot.size() >= settings.randomItems) break;
			ItemGroups.Group group = ItemGroups.ALL.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
			List<Item> choices = pool.stream().filter(group.contains()).toList();
			if (!choices.isEmpty()) loot.add(randomStack(choices, random));
		}
		while (loot.size() < settings.randomItems) loot.add(randomStack(pool, random));
		return loot;
	}

	private static ItemStack randomStack(List<Item> choices, RandomSource random) {
		ItemStack stack = new ItemStack(choices.get(random.nextInt(choices.size())));
		int max = stack.getMaxStackSize();
		if (max > 1) stack.setCount(1 + random.nextInt(Math.min(max, 32)));
		return stack;
	}
}
