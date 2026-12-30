package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Where things go in someone's hotbar. Everyone chooses that once, and every game keeps to it. */
final class Slots {
	enum Kind {
		SWORD("Sword", "iron_sword"), BLOCKS("Blocks", "white_wool"), TOOLS("Tools", "iron_pickaxe"), BOW("Bow", "bow"), POTIONS("Potions", "potion"), OTHER("Food and the rest", "golden_apple"), COMPASS("Compass", "compass");

		final String label, icon;

		Kind(String label, String icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	private Slots() {
	}

	/** What something counts as, or null when nobody needs it in their hand. */
	static Kind kind(ItemStack s) {
		if (s.isEmpty() || s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW) || s.is(Items.IRON_INGOT) || s.is(Items.GOLD_INGOT) || s.is(Items.DIAMOND) || s.is(Items.EMERALD)) return null;
		if (s.is(ItemTags.SWORDS) || s.is(Items.MACE) || s.is(Items.TRIDENT) || s.is(Items.STICK) || s.is(ItemTags.SPEARS)) return Kind.SWORD;
		if (s.is(ItemTags.PICKAXES) || s.is(ItemTags.AXES) || s.is(ItemTags.SHOVELS) || s.is(ItemTags.HOES) || s.is(Items.SHEARS)) return Kind.TOOLS;
		if (s.is(Items.BOW) || s.is(Items.CROSSBOW)) return Kind.BOW;
		if (s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION)) return Kind.POTIONS;
		if (s.is(Items.COMPASS)) return Kind.COMPASS;
		if (s.getItem() instanceof BlockItem && !s.is(Items.TNT) && !s.is(Items.LADDER) && !s.is(Items.SPONGE) && !s.is(Items.TRAPPED_CHEST)) return Kind.BLOCKS;
		return Kind.OTHER;
	}

	private static Kind[] of(ServerPlayer p) {
		List<String> mine = Matchpoint.game().prefs.bar(p.getUUID());
		Kind[] all = new Kind[9];
		if (mine != null) for (int i = 0; i < Math.min(9, mine.size()); i++) for (Kind k : Kind.values()) if (k.name().equals(mine.get(i))) all[i] = k;
		return all;
	}

	/** Puts everything they were just given where they want it. */
	static void arrange(ServerPlayer p) {
		for (Kind k : Kind.values()) arrange(p, k);
	}

	/** The same for one kind of thing. What was in the way swaps places with it. */
	static void arrange(ServerPlayer p, Kind kind) {
		if (kind == null || Bots.is(p)) return;
		Kind[] mine = of(p);
		Inventory bag = p.getInventory();
		for (int slot = 0; slot < 9; slot++) {
			if (mine[slot] != kind || kind(bag.getItem(slot)) == kind) continue;
			for (int i = 0; i < 36; i++) {
				if (i < 9 && mine[i] == kind || kind(bag.getItem(i)) != kind) continue;
				ItemStack there = bag.getItem(slot);
				bag.setItem(slot, bag.getItem(i));
				bag.setItem(i, there);
				break;
			}
		}
	}

	/** The page where they choose: a kind of thing first, then where it goes. */
	static void open(ServerPlayer p, Runnable back) {
		Kind[] picked = {Kind.SWORD};
		Prefs prefs = Matchpoint.game().prefs;
		Chest.open(p, "Hotbar", page -> {
			Kind[] mine = of(p);
			for (Kind k : Kind.values()) {
				ItemStack icon = Chest.picture(k.icon, Chest.text(k.label, picked[0] == k ? ChatFormatting.GREEN : ChatFormatting.WHITE), List.of());
				page.put(10 + k.ordinal(), picked[0] == k ? Chest.shining(icon) : icon, () -> picked[0] = k);
			}
			for (int i = 0; i < 9; i++) {
				int slot = i;
				ItemStack icon = Chest.picture(mine[i] == null ? "light_gray_stained_glass_pane" : mine[i].icon, Component.literal("Slot " + (i + 1) + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(mine[i] == null ? "Anything" : mine[i].label).withStyle(ChatFormatting.WHITE)), List.of());
				icon.setCount(i + 1);
				page.put(27 + i, icon, () -> {
					List<String> all = new ArrayList<>();
					for (int j = 0; j < 9; j++) {
						Kind k = j != slot ? mine[j] : mine[slot] == picked[0] ? null : picked[0];
						all.add(k == null ? "" : k.name());
					}
					prefs.bar(p.getUUID(), all);
				});
			}
			page.line(4, "cyan");
			if (back != null) page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> {
				p.closeContainer();
				back.run();
			});
			page.put(49, Chest.picture("barrier", Chest.text("Clear all", ChatFormatting.RED), List.of()), () -> prefs.bar(p.getUUID(), List.of()));
		});
	}
}
