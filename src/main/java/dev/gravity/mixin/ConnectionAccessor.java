package dev.gravity.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerGamePacketListenerImpl.class)
public interface ConnectionAccessor {
	@Accessor("aboveGroundTickCount")
	void gravitygauntlet$setTicksInAir(int ticks);
}
