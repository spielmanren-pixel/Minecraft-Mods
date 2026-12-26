package bellbreaker.client.game;

import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Things from the old world that fell through the hole first. They still have corners. {@link bellbreaker.client.world.OldWorld} makes the shapes. */
final class Keepsakes {
	static final String[] NAMES = {"A patch of grass", "A torch", "A log", "A bed", "A chest", "A sapling", "A furnace", "A bookshelf", "A jukebox"};
	private final Vector3f[] at = new Vector3f[Canyon.PIECES.length];
	private final Matrix4f base = new Matrix4f();

	Keepsakes(Canyon canyon) {
		for (int i = 0; i < at.length; i++) at[i] = canyon.piece(i);
	}

	Vector3f at(int i) {
		return at[i];
	}

	void shape(Scene s, Matrix4f base, int i, float light, float heat) {
		s.batch("keep/" + i).add(base, light, heat, 0, 11);
	}

	/** Draws the ones nobody has picked up. Returns the closest, or -1. */
	int draw(float t, Scene s, Vector3f ear, int found) {
		int near = -1;
		for (int i = 0; i < at.length; i++) {
			if ((found >> i & 1) != 0) continue;
			float d = at[i].distance(ear);
			if (near < 0 || d < at[near].distance(ear)) near = i;
			if (at[i].distanceSquared(s.camera) > 130 * 130) continue;
			base.translation(at[i].x, at[i].y + 0.12f * (float) Math.sin(t * 1.3f + i), at[i].z).rotateY(t * 0.5f + i).rotateX(0.16f).scale(0.72f);
			shape(s, base, i, 0.95f, 0);
			for (int n = 0; n < 9; n++) { // crumbs of light, falling up
				float q = (t * 0.35f + n * 0.618f) % 1, a = n * 2.4f + t * 0.6f, r = 0.75f - 0.3f * q, g = q * (1 - q) * 4;
				s.particle(at[i].x + r * (float) Math.cos(a), at[i].y - 0.6f + 1.9f * q, at[i].z + r * (float) Math.sin(a), 0.022f, 0, 0, 0, 0, 1.5f * g, 1.7f * g, 1.0f * g, 0);
			}
			if (at[i].distanceSquared(s.camera) < 1200) s.light(at[i].x, at[i].y + 0.4f, at[i].z, 7, 0.5f, 0.58f, 0.4f);
		}
		return near;
	}
}
