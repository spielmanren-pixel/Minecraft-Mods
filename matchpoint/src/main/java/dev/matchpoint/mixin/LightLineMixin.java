package dev.matchpoint.mixin;

import dev.matchpoint.LightThreads;
import java.util.concurrent.Executor;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Light doesn't wait in line behind the land that's being made. */
@Mixin(ChunkMap.class)
abstract class LightLineMixin {
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/ConsecutiveExecutor;<init>(Ljava/util/concurrent/Executor;Ljava/lang/String;)V", ordinal = 1), index = 0, require = 0)
	private Executor matchpoint$light(Executor shared) {
		return LightThreads.OWN;
	}

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkTaskDispatcher;<init>(Lnet/minecraft/util/thread/TaskScheduler;Ljava/util/concurrent/Executor;)V", ordinal = 1), index = 1, require = 0)
	private Executor matchpoint$tasks(Executor shared) {
		return LightThreads.OWN;
	}
}
