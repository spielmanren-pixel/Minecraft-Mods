package dev.matchpoint;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

/** The one-click item groups. */
public final class ItemGroups {
	/** Things only server operators should hold. Banned by default. */
	public static final Set<String> OPERATOR_ITEMS = ids("command_block", "chain_command_block", "repeating_command_block",
		"command_block_minecart", "structure_block", "structure_void", "jigsaw", "barrier", "light", "debug_stick",
		"bedrock", "test_block", "test_instance_block", "knowledge_book", "end_portal_frame", "reinforced_deepslate");

	private static final String[] EXPLOSIVES = {"tnt", "tnt_minecart", "end_crystal", "respawn_anchor", "fire_charge", "wither_skeleton_skull"};

	public record Group(String name, String icon, Predicate<Item> contains) {
	}

	/**
	 * Apart from "Everything netherite", no item is in two groups, so a click never marks something unexpected.
	 * Every group has a name that covers all that's in it.
	 */
	public static final List<Group> ALL = List.of(
		new Group("Totems and god apples", "totem_of_undying", in("totem_of_undying", "enchanted_golden_apple")),
		new Group("Maces and spears", "mace", i -> tagged(i, ItemTags.SPEARS) || in("mace").test(i)),
		new Group("Swords and axes", "diamond_sword", i -> tagged(i, ItemTags.SWORDS) || tagged(i, ItemTags.AXES)),
		new Group("Bows, crossbows and tridents", "bow", in("bow", "crossbow", "trident", "arrow")),
		new Group("Tipped and glowing arrows", "spectral_arrow", in("tipped_arrow", "spectral_arrow")),
		new Group("Potions", "splash_potion", in("potion", "splash_potion", "lingering_potion")),
		new Group("Everything netherite", "netherite_ingot", i -> id(i).contains("netherite")),
		new Group("Explosives", "tnt", in(EXPLOSIVES)),
		new Group("Flying and teleporting", "elytra", in("elytra", "firework_rocket", "ender_pearl", "chorus_fruit", "wind_charge")),
		new Group("Armor", "diamond_chestplate", i -> tagged(i, ItemTags.HEAD_ARMOR) || tagged(i, ItemTags.CHEST_ARMOR) || tagged(i, ItemTags.LEG_ARMOR) || tagged(i, ItemTags.FOOT_ARMOR)),
		new Group("Shields", "shield", in("shield")),
		new Group("Food", "cooked_beef", i -> i.components().has(DataComponents.FOOD) && !in("enchanted_golden_apple", "chorus_fruit").test(i) && !id(i).endsWith("bucket")),
		new Group("Tools", "iron_pickaxe", i -> tagged(i, ItemTags.PICKAXES) || tagged(i, ItemTags.SHOVELS) || tagged(i, ItemTags.HOES) || in("shears", "fishing_rod", "brush").test(i)),
		new Group("Lava and fire", "lava_bucket", in("lava_bucket", "flint_and_steel")),
		new Group("Other buckets", "water_bucket", i -> id(i).endsWith("bucket") && !in("lava_bucket").test(i)),
		new Group("Blocks", "grass_block", i -> i instanceof BlockItem && !i.components().has(DataComponents.FOOD) && !in(EXPLOSIVES).test(i) && !id(i).endsWith("bucket")
			&& !id(i).contains("netherite") && !OPERATOR_ITEMS.contains(id(i))),
		new Group("Spawn eggs", "zombie_spawn_egg", i -> i instanceof SpawnEggItem),
		new Group("Operator items", "command_block", i -> OPERATOR_ITEMS.contains(id(i)))
	);

	/** Unmarks a group, except for items that another fully marked group also covers. */
	public static void unmark(Group group, Set<String> marked) {
		Set<String> keep = new java.util.HashSet<>();
		for (Group other : ALL) {
			if (other == group) continue;
			List<String> ids = items(other).stream().map(ItemGroups::id).toList();
			if (marked.containsAll(ids)) keep.addAll(ids);
		}
		items(group).stream().map(ItemGroups::id).filter(id -> !keep.contains(id)).forEach(marked::remove);
	}

	private ItemGroups() {
	}

	public static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	public static List<Item> items(Group group) {
		return BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && group.contains.test(i)).toList();
	}

	private static boolean tagged(Item item, net.minecraft.tags.TagKey<Item> tag) {
		return new ItemStack(item).is(tag);
	}

	private static Set<String> ids(String... names) {
		return java.util.Arrays.stream(names).map(n -> "minecraft:" + n).collect(java.util.stream.Collectors.toUnmodifiableSet());
	}

	private static Predicate<Item> in(String... names) {
		Set<String> ids = ids(names);
		return i -> ids.contains(id(i));
	}
}
