package dev.matchpoint.client;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.server.packs.resources.ResourceProvider;

/** Pictures that aren't in the file of the mod, because the mod draws them itself. To the game they're files like any other. */
public final class Made {
	private static final String SKIN = "textures/made/skin_";
	private static final Identifier ANY = Identifier.fromNamespaceAndPath("matchpoint", "icon.png");

	private static final String OWN = "textures/made/own_", MAP = "textures/made/map_";
	/** Bigger or smaller, these stay smooth. */
	private static final byte[] SMOOTH = "{\"texture\":{\"blur\":true,\"clamp\":true}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
	/** Pictures of maps that people built, by the name of their file here, and when this last asked for one. */
	private static final Map<String, byte[]> PICTURES = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();

	private Made() {
	}

	private static String path(String map) {
		return OWN + Integer.toHexString(map.hashCode()) + ".png";
	}

	/** The picture of a map somebody built, or null as long as it isn't here yet. */
	static Identifier own(String name) {
		dev.matchpoint.OwnMaps.Shown map = MatchpointClient.maps.stream().filter(m -> m.name.equals(name)).findFirst().orElse(null);
		if (map == null) return null;
		String path = path(map.name + ":" + map.version);
		if (PICTURES.containsKey(path)) return Identifier.fromNamespaceAndPath("matchpoint", path);
		long now = System.currentTimeMillis();
		if (now - ASKED.getOrDefault(path, 0L) > 5000) {
			ASKED.put(path, now);
			MatchpointClient.map("picture", map.name, "", 0);
		}
		return null;
	}

	/** The picture of a map that comes with the mod, or null as long as it isn't painted yet. */
	static Identifier map(String name) {
		return Gallery.has(name) ? Identifier.fromNamespaceAndPath("matchpoint", MAP + name + ".png") : null;
	}

	/** One came from the server. */
	static void came(String map, String picture) {
		PICTURES.put(path(map), java.util.Base64.getDecoder().decode(picture));
	}

	private static Resource smooth(Resource from, IoSupplier<InputStream> picture) {
		return new Resource(from.source(), picture, () -> ResourceMetadata.fromJsonStream(new ByteArrayInputStream(SMOOTH)));
	}

	/** One of ours, or null for anything that's a file. */
	public static Resource resource(ResourceProvider from, Identifier id) {
		String path = id.getPath();
		if (!id.getNamespace().equals("matchpoint") || !path.startsWith(SKIN) && !path.startsWith(OWN) && !path.startsWith(MAP)) return null;
		Resource file = from.getResource(ANY).orElse(null);
		if (file == null) return null;
		if (path.startsWith(OWN)) {
			byte[] picture = PICTURES.get(path);
			return picture == null ? null : smooth(file, () -> new ByteArrayInputStream(picture));
		}
		if (path.startsWith(MAP)) {
			IoSupplier<InputStream> picture = Gallery.file(path.substring(MAP.length(), path.length() - 4));
			return picture == null ? null : smooth(file, picture);
		}
		int which = Integer.parseInt(path.substring(SKIN.length(), path.length() - 4));
		return new Resource(file.source(), () -> new ByteArrayInputStream(dev.matchpoint.Png.of(SkinPaint.paint(which), SkinPaint.SIZE, SkinPaint.SIZE)));
	}
}
