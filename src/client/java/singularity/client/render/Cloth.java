package singularity.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import singularity.client.world.Canyon;

/** The cloak: a sheet of points held at the shoulders and simulated with position constraints. */
public final class Cloth {
	private static final int W = 11, H = 14;
	private static final float REST_Y = 0.088f;
	private final float[] p = new float[W * H * 3], q = new float[W * H * 3];
	private final Vector3f a = new Vector3f(), b = new Vector3f();
	private final Vector3f origin = new Vector3f(), moved = new Vector3f();
	private boolean started;

	/** Collected vertices and indices of every cloak in view. */
	public static final class Out {
		float[] v = new float[4096];
		int[] i = new int[4096];
		int floats, indices;

		void reset() {
			floats = indices = 0;
		}
	}

	public void teleport() {
		started = false;
	}

	/** torso is the bone the cloak hangs from; wind is a world-space velocity. */
	public void step(Matrix4f torso, Matrix4f pelvis, Vector3f wind, float time, float dt, Canyon ground) {
		int steps = Math.clamp((int) Math.ceil(dt / 0.009f), 1, 5);
		float h = Math.min(dt, 0.045f) / steps;
		// Carry the sheet along with the body; the passing air alone decides how it trails.
		torso.getTranslation(moved).sub(origin);
		for (int n = 0; n < W * H; n++) {
			p[n * 3] += moved.x; p[n * 3 + 1] += moved.y; p[n * 3 + 2] += moved.z;
			q[n * 3] += moved.x; q[n * 3 + 1] += moved.y; q[n * 3 + 2] += moved.z;
		}
		origin.add(moved);
		float flap = 3 + 4.5f * wind.length();
		for (int s = 0; s < steps; s++) {
			for (int i = 0; i < W; i++) { // pinned row wraps around the shoulders and collar
				float u = i / (W - 1f) * 2 - 1;
				float ang = u * 1.75f;
				torso.transformPosition(a.set((float) Math.sin(ang) * 0.2f, 0.485f - 0.05f * u * u, -(float) Math.cos(ang) * 0.135f - 0.015f));
				set(p, i, a);
				set(q, i, a);
			}
			if (!started) {
				for (int n = W; n < W * H; n++) {
					int top = n % W * 3;
					p[n * 3] = q[n * 3] = p[top];
					p[n * 3 + 1] = q[n * 3 + 1] = p[top + 1] - n / W * REST_Y;
					p[n * 3 + 2] = q[n * 3 + 2] = p[top + 2];
				}
				started = true;
			}
			for (int n = W; n < W * H; n++) {
				int o = n * 3;
				float x = p[o], y = p[o + 1], z = p[o + 2];
				float gust = (float) (Math.sin(time * 3.1 + x * 2.3 + z * 1.9) + 0.6 * Math.sin(time * 7.3 + n * 0.9));
				float vx = (x - q[o]) / h, vy = (y - q[o + 1]) / h, vz = (z - q[o + 2]) / h;
				float drag = 4.2f;
				float side = (float) Math.sin(time * 5.1 + n % W * 0.55 + n / W * 0.4) * n / (W * H);
				float ax = (wind.x * (1 + 0.28f * gust) - vx) * drag + side * flap, ay = -9.8f + (wind.y + 0.6f * gust - vy) * drag * 0.8f, az = (wind.z * (1 + 0.28f * gust) - vz) * drag + gust * 1.5f + side * flap * 0.8f;
				q[o] = x; q[o + 1] = y; q[o + 2] = z;
				p[o] = x + clamp(vx + ax * h) * h;
				p[o + 1] = y + clamp(vy + ay * h) * h;
				p[o + 2] = z + clamp(vz + az * h) * h;
			}
			for (int it = 0; it < 5; it++) {
				for (int r = 0; r < H; r++)
					for (int c = 0; c < W; c++) {
						int n = r * W + c;
						if (r > 0) link(n - W, n, REST_Y, r == 1);
						if (r > 1 && it > 2) link(n - 2 * W, n, REST_Y * 2, r == 2);
						if (c > 0 && r > 0) link(n - 1, n, 0.062f + 0.0052f * r, false);
					}
				if (it % 2 == 0) {
					collide(torso, 0.3f, 0.215f);
					collide(torso, 0.08f, 0.18f);
					collide(pelvis, -0.12f, 0.2f);
					collide(pelvis, -0.4f, 0.19f);
				}
			}
			if (ground != null) for (int n = W * 6; n < W * H; n++) {
				float d = ground.density(p[n * 3], p[n * 3 + 1] - 0.03f, p[n * 3 + 2]);
				if (d > 0) p[n * 3 + 1] += Math.min(d * 1.2f, 0.1f);
			}
		}
	}

	private static float clamp(float v) {
		return Math.clamp(v, -70f, 70f);
	}

	private static void set(float[] f, int n, Vector3f v) {
		f[n * 3] = v.x; f[n * 3 + 1] = v.y; f[n * 3 + 2] = v.z;
	}

	private void link(int i, int j, float rest, boolean firstPinned) {
		i *= 3;
		j *= 3;
		float dx = p[j] - p[i], dy = p[j + 1] - p[i + 1], dz = p[j + 2] - p[i + 2];
		float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-6f;
		float k = (d - rest) / d * (firstPinned ? 1 : 0.5f);
		p[j] -= dx * k; p[j + 1] -= dy * k; p[j + 2] -= dz * k;
		if (!firstPinned) {
			p[i] += dx * k; p[i + 1] += dy * k; p[i + 2] += dz * k;
		}
	}

	private void collide(Matrix4f bone, float y, float r) {
		bone.transformPosition(a.set(0, y, 0));
		for (int n = W; n < W * H; n++) {
			b.set(p[n * 3], p[n * 3 + 1], p[n * 3 + 2]).sub(a);
			float d = b.length();
			if (d < r && d > 1e-5f) {
				b.mul(r / d).add(a);
				set(p, n, b);
			}
		}
	}

	/** A degenerate scrap, only there to be drawn once. */
	static void sample(Out out) {
		out.floats = 15;
		out.indices = 3;
		out.i[1] = 1;
		out.i[2] = 2;
	}

	public void emit(Out out, float ao, float sun) {
		if (!started) return;
		int need = W * H * 5, base = out.floats / 5, tris = (W - 1) * (H - 1) * 6;
		if (out.floats + need > out.v.length) out.v = java.util.Arrays.copyOf(out.v, out.v.length * 2 + need);
		if (out.indices + tris > out.i.length) out.i = java.util.Arrays.copyOf(out.i, out.i.length * 2 + tris);
		for (int r = 0; r < H; r++)
			for (int c = 0; c < W; c++) {
				int n = (r * W + c) * 3;
				int l = (r * W + Math.max(0, c - 1)) * 3, m = (r * W + Math.min(W - 1, c + 1)) * 3;
				int t = (Math.max(0, r - 1) * W + c) * 3, d = (Math.min(H - 1, r + 1) * W + c) * 3;
				a.set(p[m] - p[l], p[m + 1] - p[l + 1], p[m + 2] - p[l + 2]).cross(p[d] - p[t], p[d + 1] - p[t + 1], p[d + 2] - p[t + 2]);
				if (a.lengthSquared() > 1e-12f) a.normalize();
				float shade = ao * (0.72f + 0.28f * (float) Math.cos(c * 1.9f));
				out.v[out.floats++] = p[n];
				out.v[out.floats++] = p[n + 1];
				out.v[out.floats++] = p[n + 2];
				out.v[out.floats++] = Float.intBitsToFloat(pack(a.x * 127, a.y * 127, a.z * 127, 0));
				out.v[out.floats++] = Float.intBitsToFloat(pack(shade * 255, sun * 255, 0, 30));
			}
		for (int r = 0; r < H - 1; r++)
			for (int c = 0; c < W - 1; c++) {
				int n = base + r * W + c;
				int[] o = out.i;
				o[out.indices++] = n; o[out.indices++] = n + 1; o[out.indices++] = n + W;
				o[out.indices++] = n + 1; o[out.indices++] = n + W + 1; o[out.indices++] = n + W;
			}
	}

	private static int pack(float a, float b, float c, float d) {
		return Math.round(a) & 255 | (Math.round(b) & 255) << 8 | (Math.round(c) & 255) << 16 | (Math.round(d) & 255) << 24;
	}
}
