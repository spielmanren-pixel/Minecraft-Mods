package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** When someone uses up what's in their hand, more of the same from their bag takes its place. */
final class Refill {
	private record Held(ItemStack stack, int slot, int all) {
	}

	private final Map<UUID, Held> last = new HashMap<>();

	void tick(ServerPlayer p) {
		Inventory bag = p.getInventory();
		int slot = bag.getSelectedSlot();
		ItemStack now = bag.getItem(slot);
		Held before = last.get(p.getUUID());
		if (!now.isEmpty()) {
			if (before == null || before.slot != slot || !ItemStack.isSameItem(before.stack, now) || before.all != count(bag, now)) last.put(p.getUUID(), new Held(now.copy(), slot, count(bag, now)));
			return;
		}
		last.remove(p.getUUID());
		if (p.containerMenu != p.inventoryMenu || !p.containerMenu.getCarried().isEmpty()) return;
		// It has to be the very last one, used up just now: not thrown away as a pile, put somewhere else or swapped to the other hand.
		if (before == null || before.slot != slot || before.stack.getCount() != 1 || count(bag, before.stack) != before.all - 1) return;
		int from = -1;
		for (int i = 9; i < 36; i++) if (ItemStack.isSameItem(bag.getItem(i), before.stack)) {
			if (from < 0 || bag.getItem(i).getCount() < bag.getItem(from).getCount()) from = i;
		}
		// Tools and food that aren't in the bag may still be further along the hotbar. Those stay where someone put them.
		if (from < 0) return;
		bag.setItem(slot, bag.getItem(from));
		bag.setItem(from, ItemStack.EMPTY);
	}

	private static int count(Inventory bag, ItemStack like) {
		int all = 0;
		for (int i = 0; i < bag.getContainerSize(); i++) if (ItemStack.isSameItem(bag.getItem(i), like)) all += bag.getItem(i).getCount();
		return all;
	}

	void clear() {
		last.clear();
	}
}
