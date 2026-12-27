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

/** The one-click item groups. Groups can overlap. */
public final class ItemGroups {
	/** Things only server operators should hold. Banned by default. */
	public static final Set<String> OPERATOR_ITEMS = ids("command_block", "chain_command_block", "repeating_command_block",
		"command_block_minecart", "structure_block", "structure_void", "jigsaw", "barrier", "light", "debug_stick",
		"bedrock", "test_block", "test_instance_block", "knowledge_book", "end_portal_frame", "reinforced_deepslate");

	public record Group(String name, String icon, Predicate<Item> contains) {
	}

	public static final List<Group> ALL = List.of(
		new Group("Explosives", "tnt", in("tnt", "tnt_minecart", "end_crystal", "respawn_anchor", "creeper_spawn_egg", "fire_charge", "wither_skeleton_skull")),
		new Group("Flying and teleporting", "elytra", in("elytra", "firework_rocket", "ender_pearl", "chorus_fruit", "wind_charge")),
		new Group("Totems and golden apples", "totem_of_undying", in("totem_of_undying", "golden_apple", "enchanted_golden_apple")),
		new Group("Potions", "splash_potion", in("potion", "splash_potion", "lingering_potion", "tipped_arrow")),
		new Group("Netherite", "netherite_ingot", i -> id(i).contains("netherite")),
		new Group("Melee weapons", "diamond_sword", i -> tagged(i, ItemTags.SWORDS) || tagged(i, ItemTags.AXES) || tagged(i, ItemTags.SPEARS) || in("mace", "trident").test(i)),
		new Group("Bows and arrows", "bow", i -> tagged(i, ItemTags.ARROWS) || in("bow", "crossbow").test(i)),
		new Group("Armor and shields", "diamond_chestplate", i -> tagged(i, ItemTags.HEAD_ARMOR) || tagged(i, ItemTags.CHEST_ARMOR) || tagged(i, ItemTags.LEG_ARMOR)
			|| tagged(i, ItemTags.FOOT_ARMOR) || in("shield").test(i)),
		new Group("Tools", "iron_pickaxe", i -> tagged(i, ItemTags.PICKAXES) || tagged(i, ItemTags.SHOVELS) || tagged(i, ItemTags.HOES) || in("shears", "flint_and_steel", "fishing_rod", "brush").test(i)),
		new Group("Food", "cooked_beef", i -> i.components().has(DataComponents.FOOD)),
		new Group("Lava, water and other buckets", "lava_bucket", i -> id(i).endsWith("bucket")),
		new Group("Blocks", "grass_block", i -> i instanceof BlockItem && !i.components().has(DataComponents.FOOD) && !OPERATOR_ITEMS.contains(id(i))),
		new Group("Spawn eggs", "zombie_spawn_egg", i -> i instanceof SpawnEggItem),
		new Group("Operator items", "command_block", i -> OPERATOR_ITEMS.contains(id(i)))
	);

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
