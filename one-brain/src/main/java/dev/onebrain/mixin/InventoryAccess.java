package dev.onebrain.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Inventory.class)
public interface InventoryAccess {
	@Accessor("items")
	NonNullList<ItemStack> onebrain$items();

	@Mutable
	@Accessor("items")
	void onebrain$items(NonNullList<ItemStack> items);

	@Accessor("equipment")
	EntityEquipment onebrain$equipment();

	@Mutable
	@Accessor("equipment")
	void onebrain$equipment(EntityEquipment equipment);
}
