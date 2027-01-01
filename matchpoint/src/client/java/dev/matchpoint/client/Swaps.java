package dev.matchpoint.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.matchpoint.Net;
import dev.matchpoint.Noise;
import dev.matchpoint.Settings;
import dev.matchpoint.SoundSwaps;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import javax.sound.sampled.AudioFormat;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.lwjgl.BufferUtils;

/** Sounds of the game that are something else right now, because the owner of this world says so. */
public final class Swaps {
	private static final String PLACE = "swap/", FILE = "sounds/" + PLACE;
	/** No more than this many of the same one at a time, or a few steps would drown out everything else. */
	private static final int AT_ONCE = 4;
	private static final long APART = 120;

	private static volatile Map<Noise, Clip> on = Map.of();
	/** Everything that came, and what's ready to be played. */
	private static final Map<String, Clip> CLIPS = new ConcurrentHashMap<>();
	private static final Map<String, CompletableFuture<SoundBuffer>> READY = new ConcurrentHashMap<>();
	private static final Map<String, Optional<Noise>> KNOWN = new ConcurrentHashMap<>();
	/** When the last few of each began. */
	private static final Map<String, ArrayDeque<Long>> BEGAN = new ConcurrentHashMap<>();
	/** How many were heard, for the tests. */
	static volatile int heard;

	private Swaps() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(Net.SoundsMessage.TYPE, (message, context) -> Stage.safely(() -> receive(Settings.GSON.fromJson(message.json(), SoundSwaps.Told.class))));
	}

	private static void receive(SoundSwaps.Told told) {
		if (told.clip != null && told.data != null) {
			Clip clip = Clip.unpack(told.data);
			if (clip != null) CLIPS.put(told.clip, clip);
		}
		if (told.swaps == null) return;
		Map<Noise, Clip> now = new EnumMap<>(Noise.class);
		for (Noise noise : Noise.values()) {
			String id = told.swaps.get(noise.name());
			if (id != null && CLIPS.containsKey(id)) now.put(noise, CLIPS.get(id));
		}
		on = now;
	}

	/** Out of this world, so everything sounds the way it should again. */
	static void forget() {
		on = Map.of();
		BEGAN.clear();
	}

	static int count() {
		return on.size();
	}

	/** What's heard instead of this one, or null when it stays. */
	public static Sound instead(Identifier event, float volume) {
		if (on.isEmpty() || !event.getNamespace().equals("minecraft")) return null;
		Noise noise = KNOWN.computeIfAbsent(event.getPath(), path -> Optional.ofNullable(Noise.of(path))).orElse(null);
		Clip clip = noise == null ? null : on.get(noise);
		if (clip == null) return null;
		heard++;
		// Steps are so quiet in the game that nobody would hear what was said.
		return sound(clip, volume <= 0 || !begins(clip) ? 0 : Math.clamp(0.85f / volume, 1, 7));
	}

	private static boolean begins(Clip clip) {
		ArrayDeque<Long> began = BEGAN.computeIfAbsent(clip.id(), id -> new ArrayDeque<>());
		long now = System.currentTimeMillis(), length = (long) (clip.seconds() * 1000);
		synchronized (began) {
			began.removeIf(at -> now - at > length && now - at > APART);
			if (began.size() >= AT_ONCE || !began.isEmpty() && now - began.peekLast() < APART) return false;
			began.add(now);
			return true;
		}
	}

	private static Sound sound(Clip clip, float volume) {
		CLIPS.putIfAbsent(clip.id(), clip);
		return new Sound(Identifier.fromNamespaceAndPath("matchpoint", PLACE + clip.id()), ConstantFloat.of(volume), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, 16);
	}

	/** The sound that belongs to a file which isn't really there, or null for any other. */
	public static CompletableFuture<SoundBuffer> buffer(Identifier file) {
		if (!file.getNamespace().equals("matchpoint") || !file.getPath().startsWith(FILE)) return null;
		String id = file.getPath().substring(FILE.length(), file.getPath().length() - 4);
		Clip clip = CLIPS.get(id);
		if (clip == null) return null;
		return READY.computeIfAbsent(id, key -> {
			ByteBuffer wave = BufferUtils.createByteBuffer(clip.wave.length * 2);
			wave.asShortBuffer().put(clip.wave);
			return CompletableFuture.completedFuture(new SoundBuffer(wave, new AudioFormat(Clip.RATE, 16, 1, true, false)));
		});
	}

	/** The sound card starts over, so it has none of them any more. */
	public static void restart() {
		READY.values().forEach(one -> one.thenAccept(SoundBuffer::discardAlBuffer));
		READY.clear();
	}

	// For whoever chooses them

	private static Heard playing;

	/** Plays one, in place of the one that was played before. */
	static void play(Clip clip) {
		stop();
		playing = new Heard(clip);
		Minecraft.getInstance().getSoundManager().play(playing);
	}

	static void stop() {
		if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
		playing = null;
	}

	static boolean plays(Clip clip) {
		return playing != null && playing.clip == clip && Minecraft.getInstance().getSoundManager().isActive(playing);
	}

	/** One of them by itself. */
	private static final class Heard extends AbstractSoundInstance {
		private final Clip clip;

		Heard(Clip clip) {
			super(Identifier.fromNamespaceAndPath("matchpoint", PLACE + clip.id()), SoundSource.MASTER, RandomSource.create());
			this.clip = clip;
			relative = true;
			volume = 0.8f;
		}

		@Override
		public boolean resolveAndSelectSound(SoundManager sounds) {
			soundEvent = new WeighedSoundEvents(null);
			sound = Swaps.sound(clip, 1);
			return true;
		}
	}
}
