package bellbreaker.client.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/**
 * Blocks of the old world, read from the player's own copy of the game: its models, its textures, and whatever resource
 * pack is on. Each texel becomes a little square with its colour baked in, so nothing about them is redrawn or guessed.
 */
public final class OldWorld {
	/** Models for each lost piece; the bed comes in two halves, the chest is not a block model. */
	private static final String[][] PIECES = {{"grass_block"}, {"torch"}, {"oak_log"}, {"red_bed_foot", "red_bed_head"}, {}, {"oak_sapling"}, {"furnace"}, {"bookshelf"}, {"jukebox"}};
	/** Colours the game gives to grey grass and leaves on the plains. */
	private static final int GRASS = 0x91BD59, LEAVES = 0x77AB2F;

	private final Map<String, NativeImage> images = new HashMap<>();

	private OldWorld() {}

	/** One mesh per lost piece, a block being one unit across, centred. */
	public static Mesh[] pieces() {
		OldWorld w = new OldWorld();
		Mesh[] out = new Mesh[PIECES.length];
		for (int i = 0; i < out.length; i++) {
			Mesh m = out[i] = new Mesh(4096, 8192);
			if (PIECES[i].length == 0) w.chest(m);
			for (int n = 0; n < PIECES[i].length; n++) w.model(m, PIECES[i][n], PIECES[i].length == 1 ? 0 : n == 0 ? 8 : -8);
		}
		w.close();
		return out;
	}

	/** Seven tiles in a row, RGBA: grass from above and from the side, dirt, stone, log side and end, leaves. */
	public static byte[] tiles() {
		OldWorld w = new OldWorld();
		String[] names = {"grass_block_top", "dirt", "dirt", "stone", "oak_log", "oak_log_top", "oak_leaves"};
		byte[] out = new byte[8 * 16 * 16 * 4];
		for (int t = 0; t < names.length; t++) {
			w.tile(out, t, names[t], t == 0 ? GRASS : t == 6 ? LEAVES : 0xFFFFFF);
			if (t != 1) continue;
			w.tile(out, t, "grass_block_side", 0xFFFFFF);
			w.tile(out, t, "grass_block_side_overlay", GRASS);
		}
		w.close();
		return out;
	}

	private void tile(byte[] out, int t, String name, int tint) {
		NativeImage image = image("minecraft:block/" + name);
		int size = image.getWidth();
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
			int c = image.getPixel(x * size / 16, y * size / 16), o = (y * 128 + t * 16 + x) * 4;
			if (c >>> 24 < 100) continue;
			out[o] = (byte) ((c >> 16 & 255) * (tint >> 16 & 255) / 255);
			out[o + 1] = (byte) ((c >> 8 & 255) * (tint >> 8 & 255) / 255);
			out[o + 2] = (byte) ((c & 255) * (tint & 255) / 255);
			out[o + 3] = (byte) 255;
		}
	}

	private void close() {
		images.values().forEach(NativeImage::close);
	}

	private NativeImage image(String id) {
		return images.computeIfAbsent(id.contains(":") ? id : "minecraft:" + id, k -> {
			Identifier at = Identifier.parse(k).withPath(p -> "textures/" + p + ".png");
			try (InputStream in = Minecraft.getInstance().getResourceManager().open(at)) {
				return NativeImage.read(in);
			} catch (IOException e) {
				throw new IllegalStateException("Cannot read " + at, e);
			}
		});
	}

	// --- block models ---

	private void model(Mesh out, String name, float shift) {
		Map<String, String> textures = new HashMap<>();
		JsonArray elements = null;
		String next = "minecraft:block/" + name;
		while (next != null) {
			Identifier at = Identifier.parse(next).withPath(p -> "models/" + p + ".json");
			JsonObject o;
			try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(at)) {
				o = JsonParser.parseReader(in).getAsJsonObject();
			} catch (IOException e) {
				throw new IllegalStateException("Cannot read " + at, e);
			}
			if (o.has("textures")) o.getAsJsonObject("textures").entrySet().forEach(e -> {
				JsonElement v = e.getValue();
				textures.putIfAbsent(e.getKey(), v.isJsonObject() ? v.getAsJsonObject().get("sprite").getAsString() : v.getAsString());
			});
			if (elements == null && o.has("elements")) elements = o.getAsJsonArray("elements");
			next = o.has("parent") ? o.get("parent").getAsString() : null;
		}
		if (elements == null) return;
		int layer = 0;
		for (JsonElement e : elements) box(out, e.getAsJsonObject(), textures, shift, 0.03f * layer++);
	}

	private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
	/** Corners of each side in the order top left, bottom left, bottom right, top right: 0 for the low end of an axis, 1 for the high one. */
	private static final int[][] CORNERS = {{0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1}, {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, {1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0}, {0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1},
		{0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1}, {1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0}};
	private static final float[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

	private static float[] floats(JsonElement e) {
		JsonArray a = e.getAsJsonArray();
		float[] f = new float[a.size()];
		for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
		return f;
	}

	private void box(Mesh out, JsonObject e, Map<String, String> textures, float shift, float swell) {
		float[] a = floats(e.get("from")), b = floats(e.get("to"));
		boolean shade = !e.has("shade") || e.get("shade").getAsBoolean();
		if (e.has("shade_direction_override")) shade = false;
		JsonObject turn = e.has("rotation") && e.get("rotation").isJsonObject() ? e.getAsJsonObject("rotation") : null;
		for (int s = 0; s < 6; s++) {
			JsonObject face = e.getAsJsonObject("faces").getAsJsonObject(SIDES[s]);
			if (face == null) continue;
			float[] uv = face.has("uv") ? floats(face.get("uv")) : switch (s) {
				case 0 -> new float[] {a[0], 16 - b[2], b[0], 16 - a[2]};
				case 1 -> new float[] {a[0], a[2], b[0], b[2]};
				case 2 -> new float[] {16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]};
				case 3 -> new float[] {a[0], 16 - b[1], b[0], 16 - a[1]};
				case 4 -> new float[] {a[2], 16 - b[1], b[2], 16 - a[1]};
				default -> new float[] {16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]};
			};
			Vector3f normal = new Vector3f(NORMALS[s]);
			Vector3f[] at = new Vector3f[4];
			int start = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
			for (int c = 0; c < 4; c++) {
				int k = (c + start) % 4 * 3;
				Vector3f p = new Vector3f(CORNERS[s][k] == 0 ? a[0] : b[0], CORNERS[s][k + 1] == 0 ? a[1] : b[1], CORNERS[s][k + 2] == 0 ? a[2] : b[2]).fma(swell, normal);
				at[c] = turn == null ? p : turned(p, turn);
				at[c].sub(8, 8, 8 - shift);
			}
			if (turn != null) normal = new Vector3f(at[1]).sub(at[0]).cross(new Vector3f(at[3]).sub(at[0])).normalize();
			String texture = face.get("texture").getAsString();
			while (texture.startsWith("#")) texture = textures.get(texture.substring(1));
			NativeImage image = image(texture);
			float k = image.getWidth() / 16f;
			quad(out, image, at, uv[0] * k, uv[1] * k, uv[2] * k, uv[3] * k, normal, face.has("tintindex") ? GRASS : 0xFFFFFF, shade);
		}
	}

	private static Vector3f turned(Vector3f p, JsonObject turn) {
		if (!turn.has("angle")) return p;
		float[] o = floats(turn.get("origin"));
		float angle = (float) Math.toRadians(turn.get("angle").getAsFloat());
		String axis = turn.get("axis").getAsString();
		float grow = turn.has("rescale") && turn.get("rescale").getAsBoolean() ? 1 / (float) Math.cos(angle) : 1;
		p.sub(o[0], o[1], o[2]);
		switch (axis) {
			case "x" -> p.rotateX(angle).mul(1, grow, grow);
			case "y" -> p.rotateY(angle).mul(grow, 1, grow);
			default -> p.rotateZ(angle).mul(grow, grow, 1);
		}
		return p.add(o[0], o[1], o[2]);
	}

	/** Corners in the order top left, bottom left, bottom right, top right of the given patch of texture. */
	private static void quad(Mesh out, NativeImage image, Vector3f[] at, float u0, float v0, float u1, float v1, Vector3f normal, int tint, boolean shade) {
		int w = Math.max(1, Math.round(Math.abs(u1 - u0))), h = Math.max(1, Math.round(Math.abs(v1 - v0)));
		Vector3f p = new Vector3f(), q = new Vector3f();
		// Which way round the triangles go depends on the corners given.
		boolean flip = new Vector3f(at[1]).sub(at[0]).cross(new Vector3f(at[3]).sub(at[0])).dot(normal) < 0;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int tx = (int) Math.floor(u0 + (u1 - u0) * (x + 0.5f) / w), ty = (int) Math.floor(v0 + (v1 - v0) * (y + 0.5f) / h);
			int c = image.getPixel(Math.floorMod(tx, image.getWidth()), Math.floorMod(ty, image.getHeight()));
			if (c >>> 24 < 100) continue;
			int base = out.verts;
			for (int n = 0; n < 4; n++) {
				float s = (x + (n >= 2 ? 1 : 0)) / (float) w, t = (y + (n == 1 || n == 2 ? 1 : 0)) / (float) h;
				at[0].lerp(at[3], s, p).lerp(at[1].lerp(at[2], s, q), t);
				int v = out.vert(p.x / 16, p.y / 16, p.z / 16);
				out.normal(v, normal.x, normal.y, normal.z);
				out.data(v, (c >> 16 & 255) / 255f * (tint >> 16 & 255) / 255, (c >> 8 & 255) / 255f * (tint >> 8 & 255) / 255, (c & 255) / 255f * (tint & 255) / 255, shade ? 1 : 0);
			}
			out.tri(base, base + (flip ? 2 : 1), base + (flip ? 1 : 2));
			out.tri(base, base + (flip ? 3 : 2), base + (flip ? 2 : 3));
		}
	}

	// --- the chest, laid out like a creature's skin ---

	private void chest(Mesh out) {
		NativeImage skin = image("minecraft:entity/chest/normal");
		limb(out, skin, 0, 19, 1, 0, 1, 14, 10, 14);
		limb(out, skin, 0, 0, 1, 9, 1, 14, 5, 14);
		limb(out, skin, 0, 0, 7, 7, 15, 2, 4, 1);
	}

	private static void limb(Mesh out, NativeImage skin, int u, int v, float x, float y, float z, int w, int h, int d) {
		float k = skin.getWidth() / 64f, x1 = x + w, y1 = y + h, z1 = z + d;
		side(out, skin, k, u + d, v, u + d + w, v + d, 0, x, y, z1, x, y, z, x1, y, z, x1, y, z1);
		side(out, skin, k, u + d + w, v, u + d + 2 * w, v + d, 1, x, y1, z1, x, y1, z, x1, y1, z, x1, y1, z1);
		side(out, skin, k, u + d, v + d, u + d + w, v + d + h, 2, x, y, z, x, y1, z, x1, y1, z, x1, y, z);
		side(out, skin, k, u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h, 3, x1, y, z1, x1, y1, z1, x, y1, z1, x, y, z1);
		side(out, skin, k, u, v + d, u + d, v + d + h, 4, x, y, z1, x, y1, z1, x, y1, z, x, y, z);
		side(out, skin, k, u + d + w, v + d, u + 2 * d + w, v + d + h, 5, x1, y, z, x1, y1, z, x1, y1, z1, x1, y, z1);
	}

	private static void side(Mesh out, NativeImage skin, float k, int u0, int v0, int u1, int v1, int face, float... c) {
		Vector3f[] at = new Vector3f[4];
		for (int i = 0; i < 4; i++) at[i] = new Vector3f(c[i * 3] - 8, c[i * 3 + 1] - 8, c[i * 3 + 2] - 8);
		quad(out, skin, at, u0 * k, v0 * k, u1 * k, v1 * k, new Vector3f(NORMALS[face]), 0xFFFFFF, true);
	}
}
