package bellbreaker.client.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import bellbreaker.client.game.Game;

/** The vanilla body stays still; our own figure reads the keys. */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void bellbreaker$still(CallbackInfo ci) {
		if (Game.get() == null && !bellbreaker.client.home.Farewell.watching()) return;
		keyPresses = Input.EMPTY;
		moveVector = Vec2.ZERO;
	}
}
