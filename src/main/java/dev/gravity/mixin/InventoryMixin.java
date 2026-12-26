package dev.gravity.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.gravity.Keepsake;
import java.util.Map;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Inventory.class)
abstract class InventoryMixin {
	/** Dying drops everything but the glove. */
	@WrapMethod(method = "dropAll")
	private void gravity$keepGlove(final Operation<Void> original) {
		Inventory inventory = (Inventory)(Object)this;
		Map<Integer, ItemStack> kept = Keepsake.take(inventory);
		original.call();
		kept.forEach(inventory::setItem);
	}
}
