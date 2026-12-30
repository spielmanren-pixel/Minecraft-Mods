package dev.matchpoint.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** What the mod's screens sound like: soft, so clicking around a lot is still nice. */
final class Sounds {
	private Sounds() {
	}

	private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
		if (Taste.get().clicks) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
	}

	static void click() {
		play(SoundEvents.UI_BUTTON_CLICK, 1.35f, 0.13f);
	}

	/** A switch that goes on or off. */
	static void flip(boolean on) {
		play(SoundEvents.UI_BUTTON_CLICK, on ? 1.7f : 1.1f, 0.14f);
	}
}
