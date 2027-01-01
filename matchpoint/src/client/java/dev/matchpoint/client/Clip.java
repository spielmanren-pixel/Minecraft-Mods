package dev.matchpoint.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.sounds.JOrbisAudioStream;

/**
 * A sound of someone's own, ready to be played: 24000 numbers a second, not too long, without the silence around it, and
 * about as loud as any other. It gets sent in 4 bits a number, which is how phones did it.
 */
final class Clip {
	static final int RATE = 24000, SECONDS = 20;

	final short[] wave;
	private String id, packed;

	Clip(short[] wave) {
		this.wave = wave;
	}

	double seconds() {
		return wave.length / (double) RATE;
	}

	/** The same sound always has the same name. */
	synchronized String id() {
		if (id == null) {
			try {
				id = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(packed().getBytes(StandardCharsets.US_ASCII)), 0, 8);
			} catch (NoSuchAlgorithmException e) {
				throw new IllegalStateException(e);
			}
		}
		return id;
	}

	// Reading files

	/** What's in a file, or null when it isn't a sound that this can read. */
	static Clip read(String name, byte[] file) throws IOException {
		String end = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		// What's in it says more than its name.
		boolean wav = starts(file, "RIFF"), ogg = starts(file, "OggS");
		float[] samples;
		int rate;
		if (wav) {
			Wav read = Wav.read(file);
			if (read == null) return null;
			samples = read.samples;
			rate = read.rate;
		} else if (ogg) {
			try (JOrbisAudioStream stream = new JOrbisAudioStream(new ByteArrayInputStream(file))) {
				var format = stream.getFormat();
				ByteBuffer all = stream.readAll().order(ByteOrder.LITTLE_ENDIAN);
				int channels = format.getChannels();
				rate = (int) format.getSampleRate();
				samples = new float[Math.min(all.remaining() / 2 / channels, rate * (SECONDS + 10))];
				for (int i = 0; i < samples.length; i++) for (int c = 0; c < channels; c++) samples[i] += all.getShort() / 32768f / channels;
			}
		} else if (end.equals("mp3")) {
			Mp3.Sound read = Mp3.read(file, SECONDS + 10);
			if (read == null) return null;
			samples = read.samples();
			rate = read.rate();
		} else return null;
		return of(samples, rate);
	}

	private static boolean starts(byte[] file, String with) {
		return file.length > 44 && new String(file, 0, 4, StandardCharsets.US_ASCII).equals(with);
	}

	/** Makes one out of anything, or null when there's nothing to hear. */
	static Clip of(float[] samples, int rate) {
		if (rate < 1000 || samples.length == 0) return null;
		float[] in = rate == RATE ? samples : at(samples, rate);
		double middle = 0;
		for (float f : in) middle += f;
		middle /= in.length;
		float most = 0;
		for (int i = 0; i < in.length; i++) most = Math.max(most, Math.abs(in[i] -= (float) middle));
		if (most < 0.002f) return null;
		// The silence before and after it goes, except for a moment.
		float quiet = Math.max(0.003f, most * 0.04f);
		int from = 0, to = in.length;
		while (from < to && Math.abs(in[from]) < quiet) from++;
		while (to > from && Math.abs(in[to - 1]) < quiet) to--;
		from = Math.max(0, from - RATE / 100);
		to = Math.min(in.length, Math.min(to + RATE / 10, from + SECONDS * RATE));
		// How loud it is where something happens.
		double loud = 0;
		int parts = 0, part = RATE / 20;
		for (int at = from; at < to; at += part) {
			double sum = 0;
			int n = Math.min(part, to - at);
			for (int i = 0; i < n; i++) sum += in[at + i] * in[at + i];
			if (sum / n < most * most * 0.01) continue;
			loud += sum / n;
			parts++;
		}
		float times = (float) Math.min(30, 0.2 / Math.sqrt(loud / Math.max(1, parts) + 1e-9));
		short[] wave = new short[to - from];
		int fade = Math.min(wave.length / 4, RATE / 200);
		for (int i = 0; i < wave.length; i++) {
			float f = in[from + i] * times, size = Math.abs(f);
			// Peaks get rounder instead of being cut off.
			if (size > 0.7f) f = Math.copySign(0.7f + 0.29f * (float) Math.tanh((size - 0.7f) / 0.29f), f);
			f *= Math.min(1, Math.min(i + 1, wave.length - i) / (float) Math.max(1, fade));
			wave[i] = (short) Math.round(f * 32767);
		}
		return new Clip(wave);
	}

	/** The same sound with as many numbers a second as this needs, without anything that's too high for that. */
	private static float[] at(float[] in, int rate) {
		double step = rate / (double) RATE, wide = Math.max(1, step);
		int reach = (int) Math.ceil(12 * wide);
		float[] out = new float[(int) Math.min((SECONDS + 10) * RATE, in.length / step)];
		for (int i = 0; i < out.length; i++) {
			double at = i * step, sum = 0, all = 0;
			int middle = (int) at;
			for (int j = Math.max(0, middle - reach + 1); j <= Math.min(in.length - 1, middle + reach); j++) {
				double x = (j - at) / wide, near = Math.abs(x) < 1e-6 ? 1 : Math.sin(Math.PI * x * 0.95) / (Math.PI * x * 0.95) * (0.5 + 0.5 * Math.cos(Math.PI * Math.min(1, Math.abs(x) / 12)));
				sum += in[j] * near;
				all += near;
			}
			out[i] = all == 0 ? 0 : (float) (sum / all);
		}
		return out;
	}

	/** The simplest kind of sound file, in any of the ways that programs write it. */
	record Wav(float[] samples, int rate) {
		static Wav read(byte[] file) {
			ByteBuffer in = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
			if (in.getInt(8) != 0x45564157) return null;
			int kind = 0, channels = 0, rate = 0, bits = 0, each = 0;
			for (int at = 12; at + 8 <= file.length; ) {
				int name = in.getInt(at), size = in.getInt(at + 4), from = at + 8;
				if (size < 0 || size > file.length - from) size = file.length - from;
				if (name == 0x20746d66 && size >= 16) {
					kind = in.getShort(from) & 0xFFFF;
					channels = in.getShort(from + 2);
					rate = in.getInt(from + 4);
					each = in.getShort(from + 12);
					bits = in.getShort(from + 14);
					if (kind == 0xFFFE && size >= 26) kind = in.getShort(from + 24);
				} else if (name == 0x61746164) {
					boolean whole = kind == 1 && List.of(8, 16, 24, 32).contains(bits), real = kind == 3 && (bits == 32 || bits == 64);
					if (!whole && !real || channels < 1 || each != channels * bits / 8 || rate < 1000) return null;
					float[] out = new float[(int) Math.min(size / each, rate * (SECONDS + 10L))];
					for (int i = 0; i < out.length; i++) for (int c = 0; c < channels; c++) {
						int p = from + i * each + c * bits / 8;
						out[i] += (switch (bits) {
							case 8 -> ((in.get(p) & 0xFF) - 128) / 128f;
							case 16 -> in.getShort(p) / 32768f;
							case 24 -> ((in.get(p) & 0xFF) << 8 | (in.get(p + 1) & 0xFF) << 16 | in.get(p + 2) << 24) / 2147483648f;
							case 32 -> real ? in.getFloat(p) : in.getInt(p) / 2147483648f;
							default -> (float) in.getDouble(p);
						}) / channels;
					}
					return new Wav(out, rate);
				}
				at = from + size + (size & 1);
			}
			return null;
		}
	}

	/** As a file that any program can play. */
	byte[] file() {
		ByteBuffer out = ByteBuffer.allocate(44 + wave.length * 2).order(ByteOrder.LITTLE_ENDIAN);
		out.putInt(0x46464952).putInt(36 + wave.length * 2).putInt(0x45564157).putInt(0x20746d66).putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(wave.length * 2);
		for (short s : wave) out.putShort(s);
		return out.array();
	}

	// Sending it, as IMA ADPCM: how much to go up or down from the last number, in steps that grow and shrink along

	private static final int[] MOVES = {-1, -1, -1, -1, 2, 4, 6, 8}, STEPS = new int[89];

	static {
		// Each is a tenth more than the one before.
		double step = 7;
		for (int i = 0; i < STEPS.length; i++) {
			STEPS[i] = (int) Math.round(step);
			step = Math.min(32767, Math.max(step * 1.1002, STEPS[i] + 1));
		}
	}

	/** Where it is, and how big its steps are. */
	private static final class Track {
		int at, size;

		int go(int code) {
			int step = STEPS[size], by = step >> 3;
			if ((code & 4) != 0) by += step;
			if ((code & 2) != 0) by += step >> 1;
			if ((code & 1) != 0) by += step >> 2;
			at = Math.clamp(at + ((code & 8) != 0 ? -by : by), -32768, 32767);
			size = Math.clamp(size + MOVES[code & 7], 0, STEPS.length - 1);
			return at;
		}

		int code(int to) {
			int far = to - at, step = STEPS[size], code = far < 0 ? 8 : 0;
			far = Math.abs(far);
			if (far >= step) {
				code |= 4;
				far -= step;
			}
			if (far >= step >> 1) {
				code |= 2;
				far -= step >> 1;
			}
			if (far >= step >> 2) code |= 1;
			return code;
		}
	}

	synchronized String packed() {
		if (packed == null) {
			byte[] out = new byte[(wave.length + 1) / 2];
			Track track = new Track();
			for (int i = 0; i < wave.length; i++) {
				int code = track.code(wave[i]);
				track.go(code);
				out[i / 2] |= (byte) (code << (i & 1) * 4);
			}
			packed = Base64.getEncoder().encodeToString(out);
		}
		return packed;
	}

	/** What someone sent, or null when it's nothing. */
	static Clip unpack(String packed) {
		byte[] in;
		try {
			in = Base64.getDecoder().decode(packed);
		} catch (IllegalArgumentException e) {
			return null;
		}
		if (in.length == 0 || in.length > SECONDS * RATE) return null;
		short[] wave = new short[in.length * 2];
		Track track = new Track();
		for (int i = 0; i < wave.length; i++) wave[i] = (short) track.go(in[i / 2] >> (i & 1) * 4 & 15);
		return new Clip(wave);
	}
}
