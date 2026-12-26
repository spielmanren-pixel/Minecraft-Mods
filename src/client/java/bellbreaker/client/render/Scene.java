package bellbreaker.client.render;

import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What one frame looks like. The game fills it in, the renderer draws it. */
public final class Scene {
	public enum Mode { BLACK, SPACE, WORLD }

	/** A growing list of floats for one kind of instance. */
	public static final class Batch {
		float[] f = new float[256];
		int size;

		public int count() {
			return size / 16;
		}

		void grow(int n) {
			if (size + n > f.length) f = java.util.Arrays.copyOf(f, Math.max(f.length * 2, size + n));
		}

		public void add(Matrix4f m, float a, float b, float c, float d) {
			grow(16);
			f[size++] = m.m00(); f[size++] = m.m10(); f[size++] = m.m20(); f[size++] = m.m30();
			f[size++] = m.m01(); f[size++] = m.m11(); f[size++] = m.m21(); f[size++] = m.m31();
			f[size++] = m.m02(); f[size++] = m.m12(); f[size++] = m.m22(); f[size++] = m.m32();
			f[size++] = a; f[size++] = b; f[size++] = c; f[size++] = d;
		}
	}

	public Mode mode = Mode.BLACK;
	public final Vector3f camera = new Vector3f(), forward = new Vector3f(1, 0, 0), up = new Vector3f(0, 1, 0);
	public float fov = 65;
	public float time;
	public float flash, fog = 0.0016f, exposure = 1, sun = 7.5f, ambient = 0.9f;
	public final Vector3f hole = new Vector3f(0.9f, 0.36f, -0.12f).normalize(), holeUp = new Vector3f(0.12f, 0.93f, 0.34f).normalize();
	public float holeDistance = 34, holeGlow = 1;
	/** Weather: a dark sky, wet ground, sand in the air. */
	public float gloom, wet, dust;
	public float black, bars, saturation = 1.02f, white, slow, aberration, speed, hurt;
	/** Middle of the sharp shadows, and of the wide ones if anything huge needs them (reach above 0). */
	public final Vector3f shadowFocus = new Vector3f(), farFocus = new Vector3f();
	public float shadowReach;
	/** The player's figure, so its pixels can be followed from frame to frame. */
	public final Vector3f body = new Vector3f();
	public boolean bodyShown, cut;
	public final float[] lens = new float[16], occluders = new float[32], lights = new float[32], lightColours = new float[32], shocks = new float[8];
	public int lensCount, occluderCount, lightCount, shockCount;
	/** Mesh name to instances. Names starting with "hero/" use the character shader, "rock/" the stone shader. */
	public final Map<String, Batch> batches = new HashMap<>();
	/** Cloth in world space: interleaved like {@link bellbreaker.client.world.Mesh}, as floats. */
	public final Cloth.Out cloth = new Cloth.Out();
	/** Kind of a puff of smoke. Each number gives one of its own shape and angle, which it keeps for life. */
	public static float smoke(int seed) {
		return 1 + 0.45f * ((seed * 0.6180340f) % 1);
	}

	public float[] particles = new float[12 * 4096];
	public int particleFloats;

	public void reset() {
		mode = Mode.WORLD;
		up.set(0, 1, 0);
		fov = 65;
		flash = black = bars = white = slow = aberration = speed = hurt = shadowReach = gloom = wet = dust = 0;
		sun = 7.5f;
		ambient = 0.9f;
		saturation = 1.02f;
		bodyShown = cut = false;
		fog = 0.0016f;
		exposure = holeGlow = 1;
		holeDistance = 34;
		hole.set(0.9f, 0.36f, -0.12f).normalize();
		holeUp.set(0.12f, 0.93f, 0.34f).normalize();
		lensCount = occluderCount = lightCount = shockCount = particleFloats = 0;
		batches.values().forEach(b -> b.size = 0);
		cloth.reset();
	}

	/** Too big for the sharp shadow map. */
	boolean distant(String mesh) {
		return mesh.startsWith("strider");
	}

	public Batch batch(String mesh) {
		return batches.computeIfAbsent(mesh, k -> new Batch());
	}

	public void light(float x, float y, float z, float radius, float r, float g, float b) {
		if (lightCount == 8) return;
		int o = lightCount++ * 4;
		lights[o] = x; lights[o + 1] = y; lights[o + 2] = z; lights[o + 3] = radius;
		lightColours[o] = r; lightColours[o + 1] = g; lightColours[o + 2] = b;
	}

	public void occluder(float x, float y, float z, float radius) {
		if (occluderCount == 8) return;
		int o = occluderCount++ * 4;
		occluders[o] = x; occluders[o + 1] = y; occluders[o + 2] = z; occluders[o + 3] = radius;
	}

	public void shock(float x, float y, float z, float radius) {
		if (shockCount == 2) return;
		int o = shockCount++ * 4;
		shocks[o] = x; shocks[o + 1] = y; shocks[o + 2] = z; shocks[o + 3] = radius;
	}

	/** A world-space lens; projected by the renderer. */
	public void lens(float x, float y, float z, float radius, float strength) {
		Vector3f v = new Vector3f(x, y, z).sub(camera);
		float depth = v.dot(forward);
		if (lensCount == 4 || depth < 0.5f) return;
		Vector3f right = new Vector3f(forward).cross(up).normalize(), top = new Vector3f(right).cross(forward);
		float k = 1 / (float) Math.tan(Math.toRadians(fov) / 2) / depth;
		int o = lensCount++ * 4;
		lens[o] = v.dot(right) * k; // divided by aspect in the renderer
		lens[o + 1] = v.dot(top) * k * 0.5f + 0.5f;
		lens[o + 2] = radius * k * 0.5f;
		lens[o + 3] = strength;
	}

	/** kind 0 spark, 1 smoke, 2 ring. cover 0 adds light, 1 hides what is behind. */
	public void particle(float x, float y, float z, float size, float sx, float sy, float sz, float kind, float r, float g, float b, float cover) {
		if (particleFloats + 12 > particles.length) return;
		float[] p = particles;
		int o = particleFloats;
		p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = size;
		p[o + 4] = sx; p[o + 5] = sy; p[o + 6] = sz; p[o + 7] = kind;
		p[o + 8] = r; p[o + 9] = g; p[o + 10] = b; p[o + 11] = cover;
		particleFloats += 12;
	}
}
