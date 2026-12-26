package bellbreaker.client.game;

import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Things from the old world that fell through the hole first. They still have corners. */
final class Keepsakes {
	static final String[] NAMES = {"A patch of grass", "A torch", "A log", "A bed", "A chest", "A sapling", "A furnace", "A bookshelf", "A jukebox"};
	private static final int GRASS = 0, DIRT = 1, STONE = 2, LOG = 3, LEAF = 4, PLANK = 5, WOOL = 6, FIRE = 7, WHITE = 8, IRON = 9, DARK = 10;

	/** Boxes: centre, size, stuff. One unit is a block of the old world. */
	private static final float[][][] SHAPES = {
		{{0, 0, 0, 1, 1, 1, GRASS}},
		{{0, -0.12f, 0, 0.16f, 0.62f, 0.16f, LOG}, {0, 0.26f, 0, 0.18f, 0.16f, 0.18f, FIRE}},
		{{0, 0, 0, 1, 1, 1, LOG}},
		{{0, -0.12f, 0, 1, 0.3f, 2, WOOL}, {0, -0.10f, 0.76f, 0.98f, 0.34f, 0.5f, WHITE}, {0, -0.33f, 0, 1.02f, 0.14f, 2.02f, PLANK}},
		{{0, -0.14f, 0, 0.88f, 0.6f, 0.88f, PLANK}, {0, 0.3f, 0, 0.88f, 0.28f, 0.88f, PLANK}, {0, 0.14f, 0.46f, 0.13f, 0.24f, 0.08f, IRON}},
		{{0, -0.2f, 0, 0.12f, 0.6f, 0.12f, LOG}, {0, 0.18f, 0, 0.62f, 0.3f, 0.62f, LEAF}, {0.05f, 0.42f, 0, 0.34f, 0.22f, 0.34f, LEAF}},
		{{0, 0, 0, 1, 1, 1, STONE}, {0, -0.2f, 0.48f, 0.56f, 0.34f, 0.08f, FIRE}, {0, 0.28f, 0.48f, 0.6f, 0.12f, 0.08f, IRON}},
		{{0, 0.42f, 0, 1, 0.16f, 1, PLANK}, {0, -0.42f, 0, 1, 0.16f, 1, PLANK}, {0, 0, 0, 1, 0.12f, 1, PLANK}, {-0.28f, 0.2f, 0, 0.3f, 0.3f, 0.92f, WOOL}, {0.08f, 0.2f, 0, 0.3f, 0.3f, 0.92f, LEAF},
			{0.36f, 0.2f, 0, 0.18f, 0.3f, 0.92f, WHITE}, {-0.2f, -0.2f, 0, 0.44f, 0.3f, 0.92f, DARK}, {0.26f, -0.2f, 0, 0.36f, 0.3f, 0.92f, WOOL}},
		{{0, 0, 0, 1, 1, 1, DARK}, {0, 0.5f, 0, 0.5f, 0.04f, 0.12f, IRON}, {0, 0.52f, 0.1f, 0.42f, 0.04f, 0.42f, FIRE}}};

	private final Vector3f[] at = new Vector3f[Canyon.PIECES.length];
	private final Matrix4f m = new Matrix4f(), base = new Matrix4f();

	Keepsakes(Canyon canyon) {
		for (int i = 0; i < at.length; i++) at[i] = canyon.piece(i);
	}

	Vector3f at(int i) {
		return at[i];
	}

	void shape(Scene s, Matrix4f base, int i, float light, float heat) {
		int n = 0;
		for (float[] b : SHAPES[i]) {
			m.set(base).translate(b[0], b[1], b[2]).scale(b[3], b[4], b[5]);
			s.batch("voxel").add(m, light, heat, 0.13f * i + 0.07f * n++, b[6]);
		}
	}

	/** Draws the ones nobody has picked up. Returns the closest, or -1. */
	int draw(float t, Scene s, Vector3f ear, int found) {
		int near = -1;
		for (int i = 0; i < at.length; i++) {
			if ((found >> i & 1) != 0) continue;
			float d = at[i].distance(ear);
			if (near < 0 || d < at[near].distance(ear)) near = i;
			if (at[i].distanceSquared(s.camera) > 130 * 130) continue;
			base.translation(at[i].x, at[i].y + 0.12f * (float) Math.sin(t * 1.3f + i), at[i].z).rotateY(t * 0.5f + i).rotateX(0.22f).scale(0.62f);
			shape(s, base, i, 1.25f, 0);
			for (int n = 0; n < 9; n++) { // crumbs of light, falling up
				float q = (t * 0.35f + n * 0.618f) % 1, a = n * 2.4f + t * 0.6f, r = 0.75f - 0.3f * q, g = q * (1 - q) * 4;
				s.particle(at[i].x + r * (float) Math.cos(a), at[i].y - 0.6f + 1.9f * q, at[i].z + r * (float) Math.sin(a), 0.022f, 0, 0, 0, 0, 1.5f * g, 1.7f * g, 1.0f * g, 0);
			}
			if (at[i].distanceSquared(s.camera) < 1200) s.light(at[i].x, at[i].y + 0.4f, at[i].z, 7, 0.9f, 1.05f, 0.65f);
		}
		return near;
	}
}
