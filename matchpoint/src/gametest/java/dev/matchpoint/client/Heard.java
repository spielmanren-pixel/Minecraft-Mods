package dev.matchpoint.client;

import dev.matchpoint.Noise;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;

/** What the sounds of the game are right now. */
public final class Heard {
	private Heard() {
	}

	/** Names in the list that don't stand for anything, and pictures that aren't there. */
	public static List<String> wrong() {
		List<String> events = BuiltInRegistries.SOUND_EVENT.keySet().stream().filter(k -> k.getNamespace().equals("minecraft")).map(k -> k.getPath()).toList(), wrong = new ArrayList<>();
		for (Noise noise : Noise.values()) {
			for (String one : noise.parts()) if (events.stream().noneMatch(e -> e.matches(one))) wrong.add(noise + " " + one);
			if (events.stream().noneMatch(e -> Noise.of(e) == noise)) wrong.add(noise + " is never the one");
			if (Look.picture(noise.icon).isEmpty() || Look.picture(noise.icon).is(Items.BARRIER)) wrong.add(noise + " " + noise.icon);
		}
		return wrong;
	}

	/** A sound file with a tone in it. */
	public static Path tone(String name, double seconds, int high) {
		try {
			float[] wave = new float[(int) (44100 * seconds)];
			for (int i = 0; i < wave.length; i++) wave[i] = (float) (0.3 * Math.sin(2 * Math.PI * high * i / 44100.0));
			Path file = Files.createTempDirectory("tones").resolve(name);
			Files.write(file, Clip.of(wave, 44100).file());
			return file;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static void page(String id) {
		Minecraft client = Minecraft.getInstance();
		client.gui.setScreen(new SoundsScreen(new PowersScreen(new MatchpointScreen(null), id), id));
	}

	public static List<String> mine() {
		return SoundFiles.all.stream().map(SoundFiles.Mine::name).toList();
	}

	public static int swapped() {
		return Swaps.count();
	}

	public static int heard() {
		return Swaps.heard;
	}

	/** Where the game gets this one from, and how long it is. Nothing for the second when it isn't one of ours. */
	public static String from(SoundEvent event) {
		Minecraft client = Minecraft.getInstance();
		SimpleSoundInstance one = one(event);
		if (!one.resolveAndSelectSound(client.getSoundManager())) return "nothing";
		SoundBufferLibrary files = new SoundBufferLibrary(client.getResourceManager());
		boolean there = files.getCompleteBuffer(one.getSound().getPath()).join() != null;
		return one.getSound().getPath() + " " + there + " " + one.getVolume();
	}

	private static SimpleSoundInstance one(SoundEvent event) {
		var at = Minecraft.getInstance().player.position();
		return new SimpleSoundInstance(event, SoundSource.MASTER, 0.15f, 1, RandomSource.create(), at.x, at.y, at.z);
	}

	public static void play(SoundEvent event) {
		Minecraft.getInstance().getSoundManager().play(one(event));
	}

	/** Whether there's a speaker, if only a pretended one. */
	public static String device() {
		return Minecraft.getInstance().getSoundManager().getAvailableSoundDevices().toString();
	}
}
