package dev.matchpoint.client;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

/** Pictures that aren't in the file of the mod, because the mod draws them itself. To the game they're files like any other. */
public final class Made {
	private static final String SKIN = "textures/made/skin_";
	private static final Identifier ANY = Identifier.fromNamespaceAndPath("matchpoint", "icon.png");

	private static final String OWN = "textures/made/own_";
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

	/** One came from the server. */
	static void came(String map, String picture) {
		PICTURES.put(path(map), java.util.Base64.getDecoder().decode(picture));
	}

	/** One of ours, or null for anything that's a file. */
	public static Resource resource(ResourceProvider from, Identifier id) {
		if (!id.getNamespace().equals("matchpoint") || !id.getPath().startsWith(SKIN) && !id.getPath().startsWith(OWN)) return null;
		Resource file = from.getResource(ANY).orElse(null);
		if (file == null) return null;
		if (id.getPath().startsWith(OWN)) {
			byte[] picture = PICTURES.get(id.getPath());
			return picture == null ? null : new Resource(file.source(), () -> new ByteArrayInputStream(picture));
		}
		int which = Integer.parseInt(id.getPath().substring(SKIN.length(), id.getPath().length() - 4));
		return new Resource(file.source(), () -> new ByteArrayInputStream(dev.matchpoint.Png.of(SkinPaint.paint(which), SkinPaint.SIZE, SkinPaint.SIZE)));
	}
}
