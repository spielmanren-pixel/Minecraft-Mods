package dev.matchpoint.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** The mod's screens click like all of the game's own. */
final class Sounds {
	private Sounds() {
	}

	private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
		if (Taste.get().clicks) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
	}

	static void click() {
		play(SoundEvents.UI_BUTTON_CLICK, 1, 0.25f);
	}

}
