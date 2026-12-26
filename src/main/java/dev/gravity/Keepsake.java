package dev.gravity;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The glove stays with whoever has it, even through death. It waits in the inventory of the dead player, which is saved
 * with the world, so quitting on the death screen does not lose it.
 */
public final class Keepsake {
	private Keepsake() {
	}

	static void init() {
		ServerPlayerEvents.COPY_FROM.register((old, player, alive) -> {
			if (alive) {
				return;
			}

			Inventory inventory = player.getInventory();
			take(old.getInventory()).forEach((slot, glove) -> {
				// With keepInventory on it is there already.
				if (inventory.getItem(slot).isEmpty()) {
					inventory.setItem(slot, glove);
				}
			});
		});
	}

	/** Takes out every glove, by slot. */
	public static Map<Integer, ItemStack> take(final Inventory inventory) {
		Map<Integer, ItemStack> gloves = new HashMap<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot).getItem() instanceof GauntletItem) {
				gloves.put(slot, inventory.removeItemNoUpdate(slot));
			}
		}

		return gloves;
	}
}
