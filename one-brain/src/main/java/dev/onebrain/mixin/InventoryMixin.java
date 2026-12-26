package dev.onebrain.mixin;

import dev.onebrain.Game;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shared items tick once, on the body. */
@Mixin(Inventory.class)
public abstract class InventoryMixin {
	@Shadow
	@Final
	public Player player;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void onebrain$once(CallbackInfo ci) {
		if (Game.isRider(player)) {
			ci.cancel();
		}
	}
}
