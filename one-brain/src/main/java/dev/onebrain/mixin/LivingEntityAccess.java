package dev.onebrain.mixin;

import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityAccess {
	@Mutable
	@Accessor("equipment")
	void onebrain$equipment(EntityEquipment equipment);

	/** The usual way caps it at what that player could have, and friends show what the body has. */
	@Invoker("internalSetAbsorptionAmount")
	void onebrain$absorption(float amount);
}
