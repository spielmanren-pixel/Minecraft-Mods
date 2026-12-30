package dev.matchpoint.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a parrot on someone's shoulder get off before a game, so it's still there when they come back. */
@Mixin(ServerPlayer.class)
public interface ShoulderAccess {
	@Invoker("removeEntitiesOnShoulder")
	void matchpoint$offShoulder();
}
