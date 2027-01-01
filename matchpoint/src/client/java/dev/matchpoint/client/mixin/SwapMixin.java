package dev.matchpoint.client.mixin;

import dev.matchpoint.client.Swaps;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One of the game's sounds can be a recording instead. It comes from the same place, at the same moment. */
@Mixin(AbstractSoundInstance.class)
abstract class SwapMixin {
	@Shadow
	protected Sound sound;
	@Shadow
	@Final
	protected Identifier identifier;
	@Shadow
	protected float volume;

	@Inject(method = "resolveAndSelectSound", at = @At("RETURN"), require = 0)
	private void matchpoint$instead(SoundManager sounds, CallbackInfoReturnable<Boolean> found) {
		if (!found.getReturnValueZ()) return;
		Sound other = Swaps.instead(identifier, volume);
		if (other != null) sound = other;
	}
}
