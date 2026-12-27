package bellbreaker.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.config.PrepareSpawnTask;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import bellbreaker.Bellbreaker;
import bellbreaker.home.Homecoming;

/** New players start in the canyon until somebody has been through its gate. After that nobody does, wherever they left. */
@Mixin(PrepareSpawnTask.class)
abstract class PrepareSpawnTaskMixin {
	@Shadow
	@Final
	private MinecraftServer server;

	@ModifyExpressionValue(method = "start", at = @At(value = "INVOKE", target = "Ljava/util/Optional;orElse(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
	private Object bellbreaker$where(Object saved) {
		if (!Homecoming.possible(server)) return saved;
		ServerPlayer.SavedPosition at = (ServerPlayer.SavedPosition) saved;
		boolean begun = Homecoming.chapter(server).begun, there = at.dimension().filter(d -> d == Bellbreaker.CANYON_LEVEL).isPresent();
		if (begun) return there ? ServerPlayer.SavedPosition.EMPTY : saved;
		return at.position().isPresent() ? saved : Bellbreaker.canyonStart();
	}
}
