package bellbreaker.client.game;

import static bellbreaker.world.Noise.lerp;
import static bellbreaker.world.Noise.rand;
import static bellbreaker.world.Noise.smooth;

import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;
import org.joml.Vector3f;

/** Light and air change along the way: gold at first, rain over the stacks, blown sand after them, and then the sun goes. Follows the shared clock, so everybody gets the same lightning. */
final class Weather {
	private static final int SUN = 0, AMBIENT = 1, FOG = 2, GLOOM = 3, RAIN = 4, SAND = 5, HOLE = 6, GLOW = 7, COLOUR = 8;
	private static final float[] CLEAR = {7.5f, 0.9f, 0.0016f, 0, 0, 0, 34, 1, 1.02f}, STORM = {2.9f, 0.95f, 0.0036f, 0.55f, 1, 0, 34, 0.8f, 0.94f},
		BLOWN = {5.6f, 1.0f, 0.0085f, 0.1f, 0, 1, 34, 1, 0.98f}, ECLIPSE = {2.1f, 0.8f, 0.0026f, 0.62f, 0, 0, 25, 1.8f, 0.96f}, AFTER = {9, 1.0f, 0.0013f, 0, 0, 0, 30, 1.3f, 1.08f};

	private final float[] now = new float[9], want = new float[9];
	private boolean set;
	private float shelter, sinceLook, last;

	void reset() {
		set = false;
	}

	float rain() {
		return now[RAIN] * (1 - 0.75f * shelter);
	}

	float sand() {
		return now[SAND];
	}

	private void mix(float[] a, float[] b, float k) {
		for (int i = 0; i < want.length; i++) want[i] = lerp(a[i], b[i], k);
	}

	void step(float dt, float clock, int stage, float x, Scene s, Canyon canyon, Audio audio) {
		if (stage < 2) mix(CLEAR, CLEAR, 0);
		else if (stage < 4) mix(CLEAR, STORM, stage == 3 ? 1 : 0.25f + 0.75f * smooth(140, 190, x));
		else if (stage < 6) mix(STORM, BLOWN, stage == 5 ? 1 : smooth(236, 270, x));
		else mix(stage == 8 ? AFTER : ECLIPSE, CLEAR, 0);
		for (int i = 0; i < now.length; i++) now[i] = set ? lerp(now[i], want[i], Math.min(1, dt * 0.45f)) : want[i];
		set = true;
		sinceLook -= dt;
		if (sinceLook < 0) {
			sinceLook = 0.25f;
			shelter = lerp(shelter, canyon.raycast(s.camera.x, s.camera.y + 0.3f, s.camera.z, 0, 1, 0, 45) < 44 ? 1 : 0, 0.5f);
		}
		s.sun = now[SUN];
		s.ambient = now[AMBIENT];
		s.fog = now[FOG];
		s.gloom = now[GLOOM];
		s.wet = now[RAIN];
		s.dust = now[SAND];
		s.holeDistance = now[HOLE];
		s.holeGlow = now[GLOW];
		s.saturation = now[COLOUR];
		if (now[RAIN] > 0.05f) lightning(clock, s, audio);
		last = clock;
	}

	private void lightning(float clock, Scene s, Audio audio) {
		int n = (int) (clock / 11);
		float at = n * 11 + 1 + 6 * rand(n, 71, 0), late = 0.5f + 1.6f * rand(n, 72, 0), power = 0.45f + 0.55f * rand(n, 73, 0);
		s.flash = Math.max(s.flash, Director.flash(clock, at) * power * now[RAIN]);
		if (last < at + late && clock >= at + late && clock - last < 1) audio.once("thunder", (0.75f - 0.25f * late / 2) * power * now[RAIN], 0.85f + 0.25f * rand(n, 74, 0));
	}

	private static float wrap(float seed, float drift, float centre, float size) {
		float v = (seed * size + drift - centre) % size;
		return centre + (v < 0 ? v + size : v) - size / 2;
	}

	void draw(float t, Scene s, Canyon canyon, Effects fx, float dt) {
		Vector3f c = s.camera;
		float rain = rain();
		if (rain > 0.03f) {
			float l = 0.13f + 0.5f * s.flash;
			for (int i = 0; i < 190 * rain; i++) {
				float v = 19 + 6 * rand(i, 81, 3);
				float x = wrap(rand(i, 81, 0), -3.2f * t, c.x, 22), y = wrap(rand(i, 81, 1), -v * t, c.y, 15), z = wrap(rand(i, 81, 2), -1.2f * t, c.z, 22);
				s.particle(x, y, z, 0.0055f, -0.14f, -0.95f, -0.05f, 0, l * 0.85f, l * 0.95f, l * 1.2f, 0);
			}
			for (float n = dt * 60 * rain + (float) Math.random(); n >= 1; n--) { // drops breaking on the ground
				float x = c.x + ((float) Math.random() - 0.5f) * 13, z = c.z + ((float) Math.random() - 0.5f) * 13, y = canyon.ground(x, c.y + 1.5f, z);
				if (Math.abs(y - c.y) < 7) fx.add(x, y + 0.05f, z, 0, 0.9f, 0, 0.16f, 0.018f, 0.02f, 0, 0.30f, 0.34f, 0.42f);
			}
		}
		float sand = now[SAND];
		if (sand > 0.03f) {
			for (int i = 0; i < 110 * sand; i++) {
				float v = 13 + 8 * rand(i, 91, 3), r = rand(i, 91, 1);
				float x = wrap(rand(i, 91, 0), -v * t, c.x, 26), y = wrap(r, 0.6f * (float) Math.sin(t * 1.7f + i), c.y, 9), z = wrap(rand(i, 91, 2), -0.35f * v * t, c.z, 26);
				s.particle(x, y, z, 0.007f, -0.55f, 0.02f, -0.2f, 0, 0.36f * sand, 0.22f * sand, 0.11f * sand, 0);
			}
			for (int i = 0; i < 12; i++) {
				float x = wrap(rand(i, 92, 0), -9 * t, c.x, 44), z = wrap(rand(i, 92, 2), -3 * t, c.z, 44), y = c.y - 1 + 3 * rand(i, 92, 1), d = (float) Math.hypot(x - c.x, z - c.z);
				float a = 0.10f * sand * smooth(22, 14, d) * smooth(3, 8, d);
				s.particle(x, y, z, 3.6f, 0, 0, 0, Scene.smoke(i), 0.62f * a, 0.40f * a, 0.23f * a, a);
			}
		}
	}
}
