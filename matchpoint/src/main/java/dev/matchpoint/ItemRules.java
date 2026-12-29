package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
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

	/** The item that isn't allowed: this one, or something inside it. Null when all is fine. */
	private ItemStack notAllowed(ItemStack stack) {
		if (!isAllowed(stack.getItem()) || settings.noEnchantments && stack.is(Items.ENCHANTED_BOOK)) return stack;
		return Stream.of(
			stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream(),
			stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).itemCopies(),
			stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).itemCopies()
		).flatMap(s -> s).map(this::notAllowed).filter(Objects::nonNull).findFirst().orElse(null);
	}

	static int usedSlots(ServerPlayer player) {
		int n = 0;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (!inventory.getItem(i).isEmpty()) n++;
		return n;
	}

	/** Removes anything the player isn't allowed to have, and says why, or gives null when nothing was taken. */
	String enforce(ServerPlayer player, boolean gathering) {
		// While fighting, "only allow these" would eat every block and drop people pick up.
		boolean checkList = listApplies() && (gathering || settings.listMode == Settings.ListMode.BAN);
		Inventory inventory = player.getInventory();
		String message = null;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty() || Goals.isPartOfGoal(stack)) continue;
			ItemStack problem = checkList ? notAllowed(stack) : null;
			if (problem != null) {
				String name = problem.getHoverName().getString();
				message = problem == stack ? name + " is banned this round" : stack.getHoverName().getString() + " has something banned inside: " + name;
				inventory.setItem(i, ItemStack.EMPTY);
			} else if (settings.noEnchantments && listApplies()) {
				plain(stack);
			}
		}
		ItemStack carried = player.containerMenu.getCarried();
		if (settings.noEnchantments && listApplies() && !carried.isEmpty()) plain(carried);
		ItemStack carriedProblem = checkList && !carried.isEmpty() ? notAllowed(carried) : null;
		if (carriedProblem != null) {
			message = carriedProblem.getHoverName().getString() + " is banned this round";
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}
		if (gathering && listApplies()) {
			String limit = enforceLimits(player, inventory);
			if (limit != null) message = limit;
		}
		return message;
	}

	/** Takes the enchantments off, also off what's inside a shulker box or a bundle. */
	private static void plain(ItemStack stack) {
		if (stack.isEnchanted()) stack.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		ItemContainerContents box = stack.get(DataComponents.CONTAINER);
		if (box != null && box.nonEmptyItemCopyStream().anyMatch(ItemStack::isEnchanted)) {
			List<ItemStack> inside = new ArrayList<>(box.nonEmptyItemCopyStream().toList());
			inside.forEach(ItemRules::plain);
			stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
		}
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

	/** Every allowed item, each just as likely. */
	private List<Item> pool() {
		return BuiltInRegistries.ITEM.stream()
			.filter(i -> i != Items.AIR && isAllowed(i) && !(settings.noEnchantments && i == Items.ENCHANTED_BOOK) && i.isEnabled(FeatureFlags.DEFAULT_FLAGS))
			.toList();
	}

	/** Truly random: any allowed item, in any amount. */
	List<ItemStack> randomLoot(RandomSource random, HolderLookup.Provider registries) {
		List<Item> pool = pool();
		List<ItemStack> loot = new ArrayList<>();
		while (!pool.isEmpty() && loot.size() < settings.randomItems) loot.add(randomStack(pool.get(random.nextInt(pool.size())), random, registries));
		return loot;
	}

	private static final Set<String> SUPPLIES = Set.of("Totems and god apples", "Maces and spears", "Swords and axes", "Bows, crossbows and tridents",
		"Potions", "Explosives", "Flying and teleporting", "Armor", "Shields", "Food");

	/** One random allowed item, for a kill. */
	ItemStack randomItem(RandomSource random, HolderLookup.Provider registries) {
		List<Item> pool = pool();
		return pool.isEmpty() ? ItemStack.EMPTY : randomStack(pool.get(random.nextInt(pool.size())), random, registries);
	}

	/** What a supply drop holds. Usually only things worth running for. */
	List<ItemStack> supplies(RandomSource random, HolderLookup.Provider registries) {
		if (settings.supplyLoot == Settings.SupplyLoot.PICKED) return Stacks.read(settings.supplyItems, registries);
		List<Item> useful = settings.supplyLoot == Settings.SupplyLoot.ANYTHING ? pool() : pool().stream().filter(i -> ItemGroups.ALL.stream().anyMatch(g -> SUPPLIES.contains(g.name()) && g.contains().test(i))).toList();
		List<ItemStack> loot = new ArrayList<>();
		while (!useful.isEmpty() && loot.size() < settings.supplyCount) loot.add(randomStack(useful.get(random.nextInt(useful.size())), random, registries));
		return loot;
	}

	private static ItemStack randomStack(Item item, RandomSource random, HolderLookup.Provider registries) {
		ItemStack stack = new ItemStack(item);
		// Without these two, potions, tipped arrows and books would come out blank.
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION) || stack.is(Items.TIPPED_ARROW)) {
			List<Holder.Reference<Potion>> potions = BuiltInRegistries.POTION.listElements().filter(p -> !p.value().getEffects().isEmpty()).toList();
			stack = PotionContents.createItemStack(item, potions.get(random.nextInt(potions.size())));
		} else if (item == Items.ENCHANTED_BOOK) {
			List<Holder.Reference<Enchantment>> all = registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
			Holder<Enchantment> chosen = all.get(random.nextInt(all.size()));
			stack = EnchantmentHelper.createBook(new EnchantmentInstance(chosen, 1 + random.nextInt(chosen.value().getMaxLevel())));
		}
		stack.setCount(1 + random.nextInt(stack.getMaxStackSize()));
		return stack;
	}

	/** The gear everyone gets when the fight starts. Armor only goes on empty slots. */
	void giveStarterGear(ServerPlayer player) {
		Settings.StarterGear gear = settings.starterGear;
		if (gear == Settings.StarterGear.NONE) return;
		Inventory inventory = player.getInventory();
		if (gear == Settings.StarterGear.CUSTOM) {
			for (ItemStack stack : Stacks.read(settings.starterItems, player.registryAccess())) wearOrGive(player, stack);
			return;
		}
		if (gear != Settings.StarterGear.FOOD) {
			boolean iron = gear == Settings.StarterGear.IRON;
			wear(inventory, 36, iron ? Items.IRON_BOOTS : Items.DIAMOND_BOOTS);
			wear(inventory, 37, iron ? Items.IRON_LEGGINGS : Items.DIAMOND_LEGGINGS);
			wear(inventory, 38, iron ? Items.IRON_CHESTPLATE : Items.DIAMOND_CHESTPLATE);
			wear(inventory, 39, iron ? Items.IRON_HELMET : Items.DIAMOND_HELMET);
			wear(inventory, Inventory.SLOT_OFFHAND, Items.SHIELD);
			give(inventory, new ItemStack(iron ? Items.IRON_SWORD : Items.DIAMOND_SWORD));
			give(inventory, new ItemStack(Items.BOW));
			give(inventory, new ItemStack(Items.ARROW, 16));
		}
		give(inventory, new ItemStack(Items.COOKED_BEEF, 16));
	}

	/** A ban applies here too. "Only allow these" is about gathering, so it doesn't. */
	private boolean banned(Item item) {
		return settings.listMode == Settings.ListMode.BAN && listApplies() && !isAllowed(item);
	}

	private void wear(Inventory inventory, int slot, Item item) {
		if (inventory.getItem(slot).isEmpty() && !banned(item)) inventory.setItem(slot, new ItemStack(item));
	}

	/** Puts armor on if there's room for it. The host picked these one by one, so the banned list has no say. */
	private static void wearOrGive(ServerPlayer player, ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		if (worn != null && worn.slot() != EquipmentSlot.MAINHAND && player.getItemBySlot(worn.slot()).isEmpty() && worn.slot().getType() != EquipmentSlot.Type.ANIMAL_ARMOR && worn.slot() != EquipmentSlot.SADDLE) player.setItemSlot(worn.slot(), stack.copy());
		else Game.hand(player, stack.copy());
	}

	private void give(Inventory inventory, ItemStack stack) {
		if (banned(stack.getItem()) || inventory.add(stack)) return;
		// With a full bag it lands at their feet instead of being lost.
		Game.hand((ServerPlayer) inventory.player, stack);
	}

	/** Loadouts are exactly what the host picked, and an arms race brings its own, so the list has no say in them. */
	private boolean listApplies() {
		return settings.usesItems() && settings.gatherMode != Settings.GatherMode.LOADOUT && settings.gatherMode != Settings.GatherMode.NOTHING;
	}
}
