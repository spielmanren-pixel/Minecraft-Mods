package dev.matchpoint;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

/** A named set of items, saved on the host's computer until they delete it. */
public class Loadout {
	/** The backpack and hotbar, then armor from feet to head, then the off hand. */
	public static final int SLOTS = 41;
	public static final int FIRST_ARMOR = 36;
	public static final int OFF_HAND = 40;

	public String id = UUID.randomUUID().toString();
	public String name = "Loadout";
	public List<Slot> slots = new ArrayList<>();

	/** Keeps everything about the item, such as enchantments. */
	public record Slot(int slot, JsonElement item) {
	}

	/** One entry per slot. Items this game version doesn't know are left out. */
	public List<ItemStack> read(HolderLookup.Provider registries) {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < SLOTS; i++) items.add(ItemStack.EMPTY);
		var ops = registries.createSerializationContext(JsonOps.INSTANCE);
		for (Slot slot : slots) {
			if (slot == null || slot.item == null || slot.slot < 0 || slot.slot >= SLOTS) continue;
			ItemStack.CODEC.parse(ops, slot.item).result().ifPresent(stack -> items.set(slot.slot, stack));
		}
		return items;
	}

	public void write(List<ItemStack> items, HolderLookup.Provider registries) {
		var ops = registries.createSerializationContext(JsonOps.INSTANCE);
		slots = new ArrayList<>();
		for (int i = 0; i < Math.min(SLOTS, items.size()); i++) {
			int slot = i;
			if (!items.get(i).isEmpty()) ItemStack.CODEC.encodeStart(ops, items.get(i)).result().ifPresent(json -> slots.add(new Slot(slot, json)));
		}
	}
}
