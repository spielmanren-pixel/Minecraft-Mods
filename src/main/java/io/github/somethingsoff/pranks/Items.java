package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Hotbar items and chest contents that look wrong. The real items never change. */
public final class Items {
	private Items() {
	}

	private static int slot(Ctx c, Predicate<ItemStack> which) {
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			ItemStack stack = c.p.getInventory().getItem(i);
			if (!stack.isEmpty() && which.test(stack)) {
				slots.add(i);
			}
		}
		return slots.isEmpty() ? -1 : c.any(slots);
	}

	private static void fake(int level, Kind kind, String id, String text, int ticks, Predicate<ItemStack> which, BiFunction<Ctx, ItemStack, ItemStack> change) {
		Library.add(level, kind, id, text, c -> {
			int slot = slot(c, which);
			return slot >= 0 && Fx.fakeItem(c, slot, ticks, s -> change.apply(c, s));
		});
	}

	/** What they're holding if it will do, because a name pops up when it changes. Otherwise any other slot. */
	static int held(Ctx c, Predicate<ItemStack> which) {
		ItemStack held = c.p.getMainHandItem();
		return !held.isEmpty() && which.test(held) ? c.p.getInventory().getSelectedSlot() : slot(c, which);
	}

	/** Small print only shows when they point at the item, so it appears once they've got a chest or the like open. */
	static boolean smallPrint(Ctx c, Predicate<ItemStack> which, String words, int ticks) {
		if (c.p.hasInfiniteMaterials() || slot(c, which) < 0) {
			return false;
		}
		Triggers.attempt(c, Triggers.On.OPEN, 1, 60, n -> {
			int slot = held(n, which);
			return slot >= 0 && Fx.fakeItem(n, slot, ticks, s -> {
				s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(words))));
				return s;
			});
		});
		return true;
	}

	/** The next real chest, barrel or shulker box they open. Furnaces and crafting tables don't use it up. */
	private static void chest(int level, String id, String text, Predicate<Ctx> then) {
		Library.add(level, Kind.MENU, id, text, c -> {
			Triggers.attempt(c, Triggers.On.OPEN, 1, 60, n -> n.p.containerMenu != n.p.inventoryMenu && n.p.containerMenu.slots.size() >= 63 && then.test(n));
			return true;
		});
	}

	private static boolean filled(Ctx n) {
		var menu = n.p.containerMenu;
		return menu.slots.stream().limit(menu.slots.size() - 36).anyMatch(s -> s.hasItem());
	}

	private static String swap(String s, int at) {
		return s.substring(0, at) + s.charAt(at + 1) + s.charAt(at) + s.substring(at + 2);
	}

	private static void rename(int level, String id, String text, UnaryOperator<String> change) {
		Predicate<ItemStack> which = s -> {
			String name = s.getHoverName().getString();
			return !s.has(DataComponents.CUSTOM_NAME) && name.length() > 4 && !change.apply(name).strip().equals(name);
		};
		Library.add(level, Kind.ITEM, "name " + id, "a hotbar item's name: " + text, c -> {
			int slot = held(c, which);
			return slot >= 0 && Fx.fakeItem(c, slot, 1200, s -> Fx.named(s, change.apply(s.getHoverName().getString())));
		});
	}

	private static final String TITLES = """
			2|%s (2)
			2|Old %s
			2|%s.
			2|Small %s
			2|the %s
			2|%s?
			2|Regular %s
			2|Some %s
			2|A %s
			2|%s, Folded
			3|Slightly Used %s
			3|%s (Borrowed)
			3|Return to Sender: %s
			3|%s, Allegedly
			3|Nearly %s
			3|Store Brand %s
			3|Decaf %s
			3|Damp %s
			3|%s (Do Not Lick)
			3|Someone Else's %s
			3|%s Classic
			3|Diet %s
			3|%s, Probably
			3|Left-Handed %s
			3|%s Lite
			3|Unripe %s
			3|%s (Sample)
			3|Yesterday's %s
			4|Emotional Support %s
			4|%s But It Knows
			4|Not %s
			4|%s, Don't Look Up
			4|This Is Not A %s
			4|%s (Still Warm)
			4|%s Has Seen Things
			4|Put The %s Down
			4|%s Whispers Your Name
			4|Suspicious %s
			4|%s Misses You
			""";

	private static final String LORE = """
			2|Handle with care
			2|1 of 1
			2|Does not float
			2|Best before: yesterday
			2|Made in a cave
			2|Contents may settle
			2|Property of nobody
			3|Do not feed after midnight
			3|It's heavier than it was
			3|Smells faintly of chicken
			3|Keep away from Gerald
			3|Previously owned
			3|Please rewind after use
			3|May contain gravel
			3|Not tested on creepers
			3|Warranty void if read
			3|Return if found. You know where.
			4|You read this yesterday
			4|It blinked
			4|Check your other pocket
			4|There were two of these
			4|Shh
			4|Somebody else is holding this too
			""";

	/** Items that pass for each other at a glance. */
	private static final String SWAPS = """
			1|cobblestone:andesite stone:andesite dirt:coarse_dirt iron_ingot:quartz oak_log:stripped_oak_log stick:bamboo coal:charcoal torch:soul_torch wheat_seeds:melon_seeds beetroot_seeds:pumpkin_seeds raw_iron:raw_copper gravel:suspicious_gravel sand:suspicious_sand string:cobweb glass:white_stained_glass oak_planks:birch_planks spruce_planks:dark_oak_planks arrow:spectral_arrow bucket:powder_snow_bucket cooked_beef:cooked_mutton cooked_porkchop:cooked_chicken flint:coal deepslate:cobbled_deepslate paper:map book:writable_book
			2|iron_pickaxe:stone_pickaxe iron_sword:stone_sword iron_axe:stone_axe iron_shovel:stone_shovel diamond_pickaxe:iron_pickaxe diamond_sword:iron_sword diamond_axe:iron_axe diamond_shovel:iron_shovel netherite_pickaxe:diamond_pickaxe netherite_sword:diamond_sword stone_pickaxe:wooden_pickaxe stone_sword:wooden_sword stone_axe:wooden_axe apple:beetroot bread:baked_potato carrot:sweet_berries potato:poisonous_potato cooked_beef:beef cooked_porkchop:porkchop cooked_chicken:chicken gold_ingot:copper_ingot diamond:prismarine_crystals emerald:lime_dye redstone:glowstone_dust ender_pearl:snowball egg:snowball bow:fishing_rod shears:tripwire_hook
			3|torch:stick cooked_beef:rotten_flesh bread:hay_block apple:red_dye golden_apple:apple diamond_sword:wooden_sword diamond_pickaxe:wooden_pickaxe netherite_pickaxe:golden_pickaxe bow:stick water_bucket:milk_bucket lava_bucket:water_bucket shield:oak_trapdoor compass:clock clock:compass iron_ingot:iron_nugget gold_ingot:gold_nugget diamond:diamond_block crafting_table:cartography_table furnace:dispenser chest:trapped_chest cobblestone:cooked_cod oak_log:bread
			""";

	private static final String EXTRA = "2:dirt 2:wheat_seeds 2:stick 2:gravel 2:rotten_flesh 2:feather 2:string 2:bone 3:egg 3:potato 3:poisonous_potato 3:diamond 3:cake 3:pufferfish 3:lead 3:saddle 3:name_tag 3:emerald 3:clock 3:music_disc_13 4:dragon_egg 4:totem_of_undying 4:chicken_spawn_egg 4:player_head 4:pumpkin_pie 4:nether_star";

	private static final String MENU_TITLES = "2|Chesst\n2|chest\n2|Chest.\n2|Large Chets\n2|Box\n3|Drawer\n3|Chest?\n3|Someone's Chest\n3|Chest (Read Only)\n3|Smaller Than It Looks\n3|Fridge\n3|Lost Property\n4|Not Your Chest\n4|Gerald's Things\n4|Close It\n4|We Counted These\n4|You Again";

	public static void add() {
		rename(1, "swapped", "two letters swapped", s -> swap(s, s.length() / 2));
		rename(1, "swapped end", "the last two letters swapped", s -> swap(s, s.length() - 2));
		rename(1, "missing", "one letter missing", s -> s.substring(0, s.length() / 2) + s.substring(s.length() / 2 + 1));
		rename(1, "double", "one letter doubled", s -> s.substring(0, s.length() / 2) + s.charAt(s.length() / 2) + s.substring(s.length() / 2));
		rename(1, "space", "an extra space", s -> s.contains(" ") ? s.replaceFirst(" ", "  ") : s + " ");
		rename(1, "lower", "no capitals", String::toLowerCase);
		rename(1, "o to 0", "every o is a zero", s -> s.replace('o', '0'));
		rename(1, "l to I", "every l is a capital i", s -> s.replace('l', 'I'));
		rename(1, "no end", "the last letter missing", s -> s.substring(0, s.length() - 1));
		rename(2, "backwards", "spelled backwards", s -> new StringBuilder(s).reverse().toString());
		rename(2, "vowels", "no vowels", s -> s.replaceAll("[aeiou]", ""));
		rename(2, "shouting", "all capitals", String::toUpperCase);
		rename(2, "e to a", "every e is an a", s -> s.replace('e', 'a'));
		rename(3, "one letter", "only its first letter", s -> s.substring(0, 1));
		rename(3, "dots", "nothing but dots", s -> ".".repeat(s.length()));
		for (String line : TITLES.strip().split("\n")) {
			String[] a = line.split("\\|");
			rename(Integer.parseInt(a[0]), a[1].replace("?", " what").replace(".", " dot"), a[1].replace("%s", "[item]"), s -> a[1].replace("%s", s));
		}
		rename(4, "owner", "[item] is labelled as theirs", s -> s + " (reserved)");
		Library.add(4, Kind.ITEM, "name friend", "an item says it belongs to a friend", c -> {
			var friend = c.friend();
			int slot = held(c, s -> !s.has(DataComponents.CUSTOM_NAME));
			return friend != null && slot >= 0 && Fx.fakeItem(c, slot, 1200, s -> Fx.named(s, friend.getScoreboardName() + "'s " + s.getHoverName().getString()));
		});

		for (String line : LORE.strip().split("\n")) {
			String[] a = line.split("\\|");
			Library.add(Integer.parseInt(a[0]), Kind.ITEM, "note " + a[1], "tiny text under an item, from when they next open a chest: \"" + a[1] + "\"",
					c -> smallPrint(c, s -> !s.has(DataComponents.CUSTOM_NAME), a[1], 1800));
		}

		for (String line : SWAPS.strip().split("\n")) {
			String[] a = line.split("\\|");
			for (String pair : a[1].split(" ")) {
				Item from = Fx.item(pair.split(":")[0]);
				Item to = Fx.item(pair.split(":")[1]);
				String shows = new ItemStack(to).getHoverName().getString();
				fake(Integer.parseInt(a[0]), Kind.LOOKS, "item " + pair, "their " + new ItemStack(from).getHoverName().getString() + " looks like " + shows, a[0].equals("3") ? 200 : 600,
						s -> s.is(from), (c, s) -> new ItemStack(to, Math.min(s.getCount(), to.getDefaultMaxStackSize())));
			}
		}

		for (int n : new int[]{-1, 1, -2, 2, -5, 7}) {
			fake(Math.abs(n) < 3 ? 1 : 2, Kind.ITEM, "count " + (n < 0 ? "less " : "more ") + Math.abs(n), "a stack looks " + Math.abs(n) + (n < 0 ? " short" : " bigger"), 400,
					s -> s.getCount() + n > 0 && s.getCount() + n <= s.getMaxStackSize(), (c, s) -> s.copyWithCount(s.getCount() + n));
		}
		fake(3, Kind.ITEM, "count one", "a stack looks like there's only one left", 100, s -> s.getCount() > 5, (c, s) -> s.copyWithCount(1));
		fake(3, Kind.ITEM, "count same", "a stack looks like exactly 42", 300, s -> s.getMaxStackSize() == 64 && s.getCount() > 1, (c, s) -> s.copyWithCount(42));
		for (int part : new int[]{90, 75, 50, 25, 5}) {
			fake(part > 60 ? 1 : part > 20 ? 2 : 3, Kind.ITEM, "wear " + part, "a tool looks " + (100 - part) + "% worn", 300, s -> s.isDamageableItem() && Math.abs(s.getDamageValue() * 100 / s.getMaxDamage() - (100 - part)) > 8, (c, s) -> {
				s.setDamageValue(s.getMaxDamage() * (100 - part) / 100);
				return s;
			});
		}
		fake(1, Kind.ITEM, "wear new", "a worn tool looks new", 400, s -> s.isDamaged() && s.getDamageValue() * 100 / s.getMaxDamage() > 8, (c, s) -> {
			s.setDamageValue(0);
			return s;
		});
		fake(2, Kind.ITEM, "glint", "an item has the enchanted shine", 600, s -> !s.hasFoil(), (c, s) -> {
			s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return s;
		});
		fake(2, Kind.ITEM, "no glint", "an enchanted item loses its shine", 600, ItemStack::hasFoil, (c, s) -> {
			s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
			return s;
		});
		fake(2, Kind.ITEM, "blink", "an item vanishes for a blink", 4, s -> true, (c, s) -> ItemStack.EMPTY);
		fake(3, Kind.ITEM, "gone", "an item vanishes for five seconds", 100, s -> true, (c, s) -> ItemStack.EMPTY);
		Library.add(2, Kind.ITEM, "swapped slots", "two hotbar slots look swapped", c -> {
			int a = c.rnd.nextInt(8);
			var inv = c.p.getInventory();
			ItemStack left = inv.getItem(a).copy();
			ItemStack right = inv.getItem(a + 1).copy();
			return !(left.isEmpty() && right.isEmpty()) && Fx.fakeItem(c, a, 160, s -> right) && Fx.fakeItem(c, a + 1, 160, s -> left);
		});
		Library.add(4, Kind.ITEM, "shuffle", "the whole hotbar looks shuffled along by one for a second", c -> {
			boolean any = false;
			for (int i = 0; i < 9; i++) {
				ItemStack next = c.p.getInventory().getItem((i + 1) % 9).copy();
				any |= Fx.fakeItem(c, i, 25, s -> next);
			}
			return any;
		});
		for (int seconds : new int[]{1, 3, 8}) {
			Library.add(seconds < 3 ? 2 : 3, Kind.ITEM, "cooldown " + seconds, "an item goes on cooldown for " + seconds + "s for no reason", c -> {
				int slot = slot(c, s -> true);
				if (slot >= 0) {
					Fx.send(c.p, new ClientboundCooldownPacket(BuiltInRegistries.ITEM.getKey(c.p.getInventory().getItem(slot).getItem()), seconds * 20));
				}
				return slot >= 0;
			});
		}

		for (String s : EXTRA.split(" ")) {
			Item what = Fx.item(s.substring(2));
			int level = s.charAt(0) - '0';
			String name = new ItemStack(what).getHoverName().getString();
			chest(level, "extra " + s.substring(2), "the next chest they open seems to have a " + name + " in it", n -> {
				var menu = n.p.containerMenu;
				List<Integer> empty = new ArrayList<>();
				for (int i = 0; i < menu.slots.size() - 36; i++) {
					if (!menu.getSlot(i).hasItem()) {
						empty.add(i);
					}
				}
				if (empty.isEmpty()) {
					return false;
				}
				Fx.send(n.p, new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), n.any(empty), new ItemStack(what)));
				n.undo(200, m -> m.p.containerMenu.sendAllDataToRemote());
				return true;
			});
		}
		for (String line : MENU_TITLES.split("\n")) {
			String[] a = line.split("\\|");
			chest(Integer.parseInt(a[0]), "title " + a[0] + " " + a[1].replace("?", " what").replace(".", " dot"), "the next chest is titled \"" + a[1] + "\"", n -> {
				if (!(n.p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu)) {
					return false;
				}
				Fx.send(n.p, new ClientboundOpenScreenPacket(menu.containerId, menu.getType(), Component.literal(a[1])));
				menu.sendAllDataToRemote();
				return true;
			});
		}
		chest(3, "mirror", "the next chest shows its first row backwards", n -> {
			var menu = n.p.containerMenu;
			boolean differs = false;
			for (int i = 0; i < 4; i++) {
				differs |= !ItemStack.matches(menu.getSlot(i).getItem(), menu.getSlot(8 - i).getItem());
			}
			if (!differs) {
				return false;
			}
			for (int i = 0; i < 9; i++) {
				Fx.send(n.p, new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), i, menu.getSlot(8 - i).getItem().copy()));
			}
			n.undo(120, m -> m.p.containerMenu.sendAllDataToRemote());
			return true;
		});
		chest(3, "empty", "the next chest looks empty for a moment", n -> filled(n) && blank(n, 14));
	}

	/** Shows the open menu with nothing in it, briefly. */
	static boolean blank(Ctx n, int ticks) {
		var menu = n.p.containerMenu;
		for (int i = 0; i < menu.slots.size() - 36; i++) {
			Fx.send(n.p, new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), i, ItemStack.EMPTY));
		}
		n.undo(ticks, m -> m.p.containerMenu.sendAllDataToRemote());
		return true;
	}
}
