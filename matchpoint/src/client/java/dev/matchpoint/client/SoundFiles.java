package dev.matchpoint.client;

import com.mojang.blaze3d.Blaze3D;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Vault;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/** The owner's own sounds. They're files in a folder that stays, and whatever someone puts in there shows up, too. */
final class SoundFiles {
	/** Longer names don't fit, and bigger files are films. */
	private static final int NAME = 24, BIGGEST = 64 * 1024 * 1024;

	record Mine(Path file, String name, Clip clip) {
	}

	private record Stamp(long size, long time, Clip clip) {
	}

	static volatile List<Mine> all = List.of();
	private static final Map<Path, Stamp> READ = new HashMap<>();
	/** Reading takes a moment, and one after the other is quick enough. */
	private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "Matchpoint sounds");
		thread.setDaemon(true);
		return thread;
	});

	private SoundFiles() {
	}

	static Path folder() {
		return Vault.folder().resolve("matchpoint").resolve("sounds");
	}

	/** Shows it on the computer, to put files in. */
	static void open() {
		READER.execute(() -> {
			try {
				Files.createDirectories(folder());
				Blaze3D.openPath(folder());
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Couldn't open the folder", e);
			}
		});
	}

	/** Has a look at what's in the folder. */
	static void look() {
		READER.execute(SoundFiles::read);
	}

	private static void read() {
		List<Mine> found = new ArrayList<>();
		try {
			Files.createDirectories(folder());
			List<Path> files;
			try (Stream<Path> list = Files.list(folder())) {
				files = list.filter(Files::isRegularFile).sorted(Comparator.comparing((Path p) -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER)).toList();
			}
			READ.keySet().retainAll(files);
			for (Path file : files) {
				Clip clip = clip(file);
				String name = file.getFileName().toString();
				if (clip != null) found.add(new Mine(file, name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name, clip));
			}
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Couldn't look for sounds", e);
		}
		all = List.copyOf(found);
	}

	private static Clip clip(Path file) throws IOException {
		long size = Files.size(file), time = Files.getLastModifiedTime(file).toMillis();
		Stamp before = READ.get(file);
		if (before != null && before.size == size && before.time == time) return before.clip;
		Clip clip = null;
		try {
			if (size <= BIGGEST) clip = Clip.read(file.getFileName().toString(), Files.readAllBytes(file));
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Couldn't read the sound {}", file.getFileName(), e);
		}
		if (clip != null) {
			clip.id();
			READ.put(file, new Stamp(size, time, clip));
		}
		return clip;
	}

	/** Files from anywhere on the computer. Says for how many that worked. */
	static void bring(List<Path> files, java.util.function.BiConsumer<List<String>, Integer> done) {
		READER.execute(() -> {
			List<String> names = new ArrayList<>();
			int wrong = 0;
			for (Path file : files) {
				Clip clip = null;
				String name = file.getFileName().toString();
				try {
					if (Files.isRegularFile(file) && Files.size(file) <= BIGGEST) clip = Clip.read(name, Files.readAllBytes(file));
				} catch (IOException | RuntimeException e) {
					Matchpoint.LOGGER.warn("Couldn't read the sound {}", name, e);
				}
				String kept = clip == null ? null : write(name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name, clip);
				if (kept == null) wrong++;
				else names.add(kept);
			}
			read();
			done.accept(names, wrong);
		});
	}

	/** A new one, from the microphone. */
	static void keep(Clip clip, java.util.function.Consumer<String> done) {
		READER.execute(() -> {
			int next = 1;
			while (Files.exists(folder().resolve("Recording " + next + ".wav"))) next++;
			String name = write("Recording " + next, clip);
			read();
			done.accept(name);
		});
	}

	/** Gives back what it's called in the end, or null when it couldn't be saved. */
	private static String write(String wanted, Clip clip) {
		String name = clean(wanted), free = name;
		try {
			Files.createDirectories(folder());
			for (int i = 2; Files.exists(folder().resolve(free + ".wav")); i++) free = name + " " + i;
			Files.write(folder().resolve(free + ".wav"), clip.file());
			return free;
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Couldn't save a sound", e);
			return null;
		}
	}

	private static String clean(String name) {
		String clean = name.replaceAll("[^\\p{L}\\p{N} ()'&!,-]+", " ").replaceAll("\\s+", " ").strip();
		if (clean.length() > NAME) clean = clean.substring(0, NAME).strip();
		return clean.isEmpty() ? "Sound" : clean;
	}

	/** Gives back what it's called from now on. */
	static String rename(Mine one, String wanted) {
		String name = clean(wanted);
		if (name.equals(one.name) || all.stream().anyMatch(m -> m != one && m.name.equalsIgnoreCase(name))) return one.name;
		READER.execute(() -> {
			try {
				String file = one.file.getFileName().toString(), end = file.contains(".") ? file.substring(file.lastIndexOf('.')) : "";
				Path to = folder().resolve(name + end);
				if (!Files.exists(to) || Files.isSameFile(to, one.file)) Files.move(one.file, to);
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Couldn't rename a sound", e);
			}
			read();
		});
		return name;
	}

	static void delete(Mine one) {
		READER.execute(() -> {
			try {
				Files.deleteIfExists(one.file);
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Couldn't delete a sound", e);
			}
			read();
		});
	}
}
