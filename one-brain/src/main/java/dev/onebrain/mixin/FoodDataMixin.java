package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Everyone shares one stomach, so only the body may digest. */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void onebrain$once(ServerPlayer player, CallbackInfo ci) {
		if (Game.isRider(player)) {
			ci.cancel();
		}
	}
}
