package dev.onebrain.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftAccess {
	@Invoker("startAttack")
	boolean onebrain$attack();

	@Invoker("continueAttack")
	void onebrain$mine(boolean down);

	@Invoker("startUseItem")
	void onebrain$use();

	@Accessor("rightClickDelay")
	int onebrain$useDelay();
}
