package dev.matchpoint.client;

import dev.matchpoint.Matchpoint;
import java.nio.ShortBuffer;
import java.util.function.Consumer;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;

/** Records from the microphone, until it's stopped or the time is up. */
final class Recorder {
	private static final int RATE = 48000;

	/** How loud it is right now, from 0 to 1, and for how long it has been going. */
	volatile float level;
	volatile double seconds;
	private volatile boolean stop, drop;

	/** Gives back what was recorded, or null and what went wrong. */
	Recorder(Consumer<Clip> done, Consumer<String> wrong) {
		Thread thread = new Thread(() -> {
			try {
				Clip clip = record();
				if (drop) return;
				if (clip == null) wrong.accept("Nothing to hear. Is your microphone on?");
				else done.accept(clip);
			} catch (NoMicrophone e) {
				if (!drop) wrong.accept("No microphone found");
			} catch (RuntimeException | LinkageError e) {
				Matchpoint.LOGGER.warn("Couldn't record", e);
				if (!drop) wrong.accept("Your microphone doesn't work here");
			}
		}, "Matchpoint microphone");
		thread.setDaemon(true);
		thread.start();
	}

	/** That's all of it. */
	void stop() {
		stop = true;
	}

	/** Nobody needs it any more. */
	void drop() {
		drop = stop = true;
	}

	private static final class NoMicrophone extends RuntimeException {
	}

	private Clip record() {
		long mic = ALC11.alcCaptureOpenDevice((CharSequence) null, RATE, AL10.AL_FORMAT_MONO16, RATE);
		if (mic == 0) throw new NoMicrophone();
		try {
			float[] all = new float[RATE * Clip.SECONDS];
			int got = 0;
			ShortBuffer part = BufferUtils.createShortBuffer(RATE);
			ALC11.alcCaptureStart(mic);
			long began = System.nanoTime();
			while (!stop && got < all.length && System.nanoTime() - began < (Clip.SECONDS + 2) * 1_000_000_000L) {
				int there = Math.min(Math.min(ALC10.alcGetInteger(mic, ALC11.ALC_CAPTURE_SAMPLES), part.capacity()), all.length - got);
				if (there < RATE / 50) {
					try {
						Thread.sleep(8);
					} catch (InterruptedException e) {
						break;
					}
					continue;
				}
				part.clear();
				ALC11.alcCaptureSamples(mic, part, there);
				float most = 0;
				for (int i = 0; i < there; i++) most = Math.max(most, Math.abs(all[got++] = part.get(i) / 32768f));
				level = Math.min(1, most * 1.6f);
				seconds = got / (double) RATE;
			}
			ALC11.alcCaptureStop(mic);
			return Clip.of(java.util.Arrays.copyOf(all, got), RATE);
		} finally {
			ALC11.alcCaptureCloseDevice(mic);
		}
	}
}
