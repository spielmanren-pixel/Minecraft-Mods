package dev.matchpoint.client;

import dev.matchpoint.Matchpoint;
import dev.matchpoint.Pictures;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Has the pictures of the maps ready. The first time the game starts with this version they're painted while you're in
 * the menus, and kept next to the settings, so after that they're there right away.
 */
final class Gallery {
	private static final Map<String, IoSupplier<InputStream>> READY = new ConcurrentHashMap<>();
	private static final LinkedBlockingDeque<String> TODO = new LinkedBlockingDeque<>(Pictures.names());

	private Gallery() {
	}

	static void open() {
		String version = FabricLoader.getInstance().getModContainer("matchpoint").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
		Path all = FabricLoader.getInstance().getConfigDir().resolve("matchpoint").resolve("pictures"), folder = all.resolve(version);
		// As few as it takes, and only when the game has nothing better to do.
		int hands = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 3);
		for (int i = 0; i < hands; i++) {
			Thread hand = new Thread(() -> work(folder), "Matchpoint pictures " + (i + 1));
			hand.setDaemon(true);
			hand.setPriority(Thread.MIN_PRIORITY);
			hand.start();
		}
		tidy(all, version);
	}

	private static void work(Path folder) {
		for (String name; (name = TODO.pollFirst()) != null; ) {
			Path file = folder.resolve(name + ".png");
			try {
				if (Files.exists(file)) {
					READY.put(name, IoSupplier.create(file));
					continue;
				}
				byte[] picture = Pictures.paint(name);
				READY.put(name, () -> new ByteArrayInputStream(picture));
				Files.createDirectories(folder);
				Path part = folder.resolve(name + ".part");
				Files.write(part, picture);
				Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
				READY.put(name, IoSupplier.create(file));
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Could not keep the picture {}", name, e);
			} catch (RuntimeException e) {
				Matchpoint.LOGGER.warn("Could not paint the picture {}", name, e);
			}
		}
	}

	/** Those of an older version aren't needed any more. */
	private static void tidy(Path all, String version) {
		if (!Files.isDirectory(all)) return;
		try (Stream<Path> old = Files.list(all)) {
			for (Path folder : old.filter(f -> !f.getFileName().toString().equals(version)).toList()) {
				try (Stream<Path> files = Files.list(folder)) {
					for (Path file : files.filter(f -> f.toString().endsWith(".png") || f.toString().endsWith(".part")).toList()) Files.delete(file);
				}
				Files.delete(folder);
			}
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not tidy up the old pictures", e);
		}
	}

	/** Whether it's there. When it isn't, it's the next one to be painted. */
	static boolean has(String name) {
		if (READY.containsKey(name)) return true;
		if (!name.equals(TODO.peekFirst()) && TODO.remove(name)) TODO.addFirst(name);
		return false;
	}

	/** The file, or null when it isn't there yet. */
	static IoSupplier<InputStream> file(String name) {
		return READY.get(name);
	}
}
