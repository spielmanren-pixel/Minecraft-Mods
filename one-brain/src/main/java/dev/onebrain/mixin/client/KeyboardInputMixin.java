package dev.onebrain.mixin.client;

import dev.onebrain.client.Controls;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void onebrain$merge(CallbackInfo ci) {
		Controls.turn();
		Input merged = Controls.keys(keyPresses);
		if (merged != keyPresses) {
			keyPresses = merged;
			float forward = (merged.forward() ? 1 : 0) - (merged.backward() ? 1 : 0);
			float left = (merged.left() ? 1 : 0) - (merged.right() ? 1 : 0);
			moveVector = new Vec2(left, forward).normalized();
		}
	}
}
