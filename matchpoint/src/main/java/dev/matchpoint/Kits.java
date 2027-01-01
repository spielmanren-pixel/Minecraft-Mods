package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Makes up a loadout on the spot: things that belong together, and hardly ever the same twice. */
public final class Kits {
	private record Theme(String name, Consumer<Kit> makes) {
	}

	private static final List<Theme> THEMES = List.of(
		new Theme("Knight", k -> {
			k.sword(Enchantments.SHARPNESS, 2);
			k.off("shield");
			k.armor(k.one("iron", "iron", "diamond"));
		}),
		new Theme("Archer", k -> {
			k.with("bow", Enchantments.POWER, 1 + k.random.nextInt(3));
			k.add("stone_sword", 1);
			k.pack("arrow", 32 + k.random.nextInt(3) * 16);
			k.armor(k.one("chainmail", "leather", "iron"));
		}),
		new Theme("Berserker", k -> {
			k.with(k.one("iron", "diamond", "netherite") + "_axe", Enchantments.SHARPNESS, 1 + k.random.nextInt(2));
			k.potion(Items.SPLASH_POTION, "strength", 1);
			k.armor(k.one("leather", "golden"));
		}),
		new Theme("Tank", k -> {
			k.with("mace", Enchantments.DENSITY, 1);
			k.off("shield");
			k.armor("netherite");
		}),
		new Theme("Trickster", k -> {
			k.sword(Enchantments.KNOCKBACK, 1);
			k.add("ender_pearl", 4 + k.random.nextInt(5));
			k.add("cobweb", 8);
			k.add("fishing_rod", 1);
			k.add("snowball", 16);
			k.armor(k.one("iron", "chainmail"));
		}),
		new Theme("Firestarter", k -> {
			k.sword(Enchantments.FIRE_ASPECT, 1);
			k.add("flint_and_steel", 1);
			k.add("lava_bucket", 1);
			k.potion(Items.POTION, "long_fire_resistance", 1);
			k.armor(k.one("iron", "golden"));
		}),
		new Theme("Alchemist", k -> {
			k.sword(Enchantments.SHARPNESS, 1);
			k.potion(Items.SPLASH_POTION, "strong_healing", 3);
			k.potion(Items.SPLASH_POTION, "harming", 3);
			k.potion(Items.SPLASH_POTION, "poison", 2);
			k.potion(Items.POTION, "swiftness", 1);
			k.armor(k.one("chainmail", "iron"));
		}),
		new Theme("Harpooner", k -> {
			k.with("trident", Enchantments.LOYALTY, 3);
			k.add("water_bucket", 1);
			k.armor(k.one("iron", "copper"));
		}),
		new Theme("Builder", k -> {
			k.sword(Enchantments.SHARPNESS, 1);
			k.add(k.one("oak_planks", "cobblestone", "bricks"), 64);
			k.add("scaffolding", 32);
			k.add("water_bucket", 1);
			k.add("iron_pickaxe", 1);
			k.armor("iron");
		}),
		new Theme("Wind dancer", k -> {
			k.with("mace", Enchantments.WIND_BURST, 1);
			k.add("wind_charge", 24);
			k.armor(k.one("chainmail", "iron"));
		}),
		new Theme("Sharpshooter", k -> {
			k.with("crossbow", Enchantments.QUICK_CHARGE, 1 + k.random.nextInt(3));
			k.add("iron_sword", 1);
			k.pack("arrow", 48);
			k.pack("spectral_arrow", 8);
			k.armor(k.one("iron", "chainmail"));
		}),
		new Theme("Demolition crew", k -> {
			k.sword(Enchantments.SHARPNESS, 0);
			k.add("tnt", 12);
			k.add("flint_and_steel", 1);
			k.add("obsidian", 16);
			k.armor(k.one("iron", "diamond"));
		}));

	/** One that's being filled. */
	private static final class Kit {
		final RandomSource random;
		private final HolderLookup.Provider from;
		private final List<ItemStack> items = new ArrayList<>();
		private int next, bag = 9;

		Kit(HolderLookup.Provider from, RandomSource random) {
			this.from = from;
			this.random = random;
			for (int i = 0; i < Loadout.SLOTS; i++) items.add(ItemStack.EMPTY);
		}

		String one(String... of) {
			return of[random.nextInt(of.length)];
		}

		private static ItemStack stack(String id, int count) {
			ItemStack stack = new ItemStack(Play.item(id));
			stack.setCount(Math.min(count, stack.getMaxStackSize()));
			return stack;
		}

		void add(ItemStack stack) {
			if (next < 9) items.set(next++, stack);
			else items.set(bag++, stack);
		}

		void add(String id, int count) {
			add(stack(id, count));
		}

		/** Something nobody needs in their hand. */
		void pack(String id, int count) {
			items.set(bag++, stack(id, count));
		}

		void off(String id) {
			items.set(Loadout.OFF_HAND, stack(id, 1));
		}

		void with(String id, ResourceKey<Enchantment> what, int level) {
			ItemStack stack = stack(id, 1);
			enchant(stack, what, level);
			add(stack);
		}

		void sword(ResourceKey<Enchantment> what, int level) {
			with(one("iron", "iron", "diamond", "stone") + "_sword", what, level);
		}

		private void enchant(ItemStack stack, ResourceKey<Enchantment> what, int level) {
			if (level > 0) stack.enchant(from.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(what), level);
		}

		void potion(Item bottle, String what, int count) {
			var potion = from.lookupOrThrow(Registries.POTION).getOrThrow(ResourceKey.create(Registries.POTION, Identifier.withDefaultNamespace(what)));
			for (int i = 0; i < count; i++) add(PotionContents.createItemStack(bottle, potion));
		}

		void armor(String of) {
			List<String> pieces = List.of("boots", "leggings", "chestplate", "helmet");
			for (int i = 0; i < 4; i++) {
				ItemStack piece = stack(of + "_" + pieces.get(i), 1);
				if (random.nextInt(3) == 0) enchant(piece, Enchantments.PROTECTION, 1 + random.nextInt(2));
				items.set(Loadout.FIRST_ARMOR + i, piece);
			}
		}
	}

	private Kits() {
	}

	/** One with a bit of everything it takes to win, around one idea. */
	public static Loadout surprise(HolderLookup.Provider from, RandomSource random) {
		Theme theme = THEMES.get(random.nextInt(THEMES.size()));
		Kit kit = new Kit(from, random);
		theme.makes.accept(kit);
		if (random.nextBoolean()) kit.add("golden_apple", 1 + random.nextInt(4));
		kit.add(kit.one("cooked_beef", "bread", "golden_carrot", "cooked_salmon"), 16);
		Loadout made = new Loadout();
		made.name = theme.name;
		made.write(kit.items, from);
		return made;
	}

	/** What stands for a loadout in a picture: what they hold first, or whatever else there is. */
	public static ItemStack face(List<ItemStack> items) {
		for (ItemStack stack : items) if (!stack.isEmpty()) return stack.copyWithCount(1);
		return new ItemStack(Items.CHEST);
	}

	/** A name for what someone carries, such as "Diamond Sword kit". */
	public static String name(List<ItemStack> items) {
		ItemStack face = face(items);
		return face.is(Items.CHEST) ? "Loadout" : face.getHoverName().getString() + " kit";
	}
}
