package bellbreaker.client.game;

import java.util.Random;
import org.joml.Vector3f;
import bellbreaker.client.render.Scene;
import bellbreaker.world.Canyon;

/** Particles, shockwaves and camera shake. Only for show, so each client rolls its own dice. */
public final class Effects {
	private static final int MAX = 2600, F = 14;
	private final float[] p = new float[MAX * F];
	private int next;
	private final Random r = new Random();
	/** xyz, age, strength */
	private final float[][] waves = new float[2][5];
	public float shake;
	Canyon canyon;

	public void clear() {
		java.util.Arrays.fill(p, 0);
		for (float[] w : waves) w[4] = 0;
		shake = 0;
	}

	private float g() {
		return (float) r.nextGaussian();
	}

	/** Fields: pos3 vel3 age life size grow kind r g b (negative kind = pulled up by gravity powers). */
	public void add(float x, float y, float z, float vx, float vy, float vz, float life, float size, float grow, int kind, float cr, float cg, float cb) {
		int o = next * F;
		next = (next + 1) % MAX;
		p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = vx; p[o + 4] = vy; p[o + 5] = vz; p[o + 6] = 0; p[o + 7] = life;
		p[o + 8] = size; p[o + 9] = grow; p[o + 10] = kind; p[o + 11] = cr; p[o + 12] = cg; p[o + 13] = cb;
	}

	public void dust(Vector3f at, int count, float power) {
		float lit = canyon == null ? 1 : 0.3f + 0.7f * canyon.sunlight(at.x, at.y + 1, at.z, 1);
		for (int i = 0; i < count; i++) {
			float a = r.nextFloat() * 6.283f, s = power * (0.4f + r.nextFloat());
			add(at.x + (float) Math.cos(a) * 0.4f, at.y + 0.15f, at.z + (float) Math.sin(a) * 0.4f, (float) Math.cos(a) * s, 0.3f + r.nextFloat() * power * 0.35f,
				(float) Math.sin(a) * s, 0.9f + r.nextFloat() * 1.6f, 0.25f + 0.09f * power, 0.5f + 0.2f * power, 1, 0.42f * lit, 0.24f * lit, 0.15f * lit + 0.03f * (1 - lit));
		}
	}

	public void sparks(Vector3f at, int count, float power, float cr, float cg, float cb) {
		for (int i = 0; i < count; i++) {
			add(at.x, at.y, at.z, g() * power, Math.abs(g()) * power, g() * power, 0.3f + r.nextFloat() * 0.9f, 0.018f + r.nextFloat() * 0.02f, 0, 3, cr, cg, cb);
		}
	}

	/** Grit drawn toward a point, for pulling things loose. */
	public void inhale(Vector3f at, int count, float radius, float cr, float cg, float cb) {
		for (int i = 0; i < count; i++) {
			float x = g(), y = g(), z = g(), l = (float) Math.sqrt(x * x + y * y + z * z) + 0.01f, life = 0.35f + r.nextFloat() * 0.3f;
			x *= radius / l; y *= radius / l; z *= radius / l;
			add(at.x + x, at.y + y, at.z + z, -x / life, -y / life, -z / life, life, 0.02f, 0, 0, cr, cg, cb);
		}
	}

	public void wave(Vector3f at, float strength) {
		float[] w = waves[0][4] <= 0 || waves[0][3] > waves[1][3] ? waves[0] : waves[1];
		w[0] = at.x; w[1] = at.y; w[2] = at.z; w[3] = 0; w[4] = strength;
	}

	public void shake(float amount, float distance) {
		shake = Math.max(shake, amount / (1 + distance * 0.09f));
	}

	/** Drifting embers and motes around the camera. */
	public void ambient(Vector3f cam, float dt) {
		if (r.nextFloat() < dt * 26) {
			float x = cam.x + g() * 14, y = cam.y + g() * 5, z = cam.z + g() * 14;
			boolean hot = r.nextFloat() < 0.55f;
			add(x, y, z, 0.6f + g() * 0.3f, 0.25f + g() * 0.2f, 0.2f + g() * 0.3f, 5, hot ? 0.016f : 0.011f, 0, 0,
				hot ? 2.6f : 0.35f, hot ? 0.8f : 0.33f, hot ? 0.2f : 0.38f);
		}
	}

	public void step(float dt, Scene s, Canyon canyon) {
		shake = Math.max(0, shake - dt * (0.6f + shake * 2.2f));
		for (float[] w : waves) {
			if (w[4] <= 0) continue;
			w[3] += dt;
			float radius = w[3] * 34;
			if (radius > 30 + 50 * w[4]) w[4] = 0;
			else s.shock(w[0], w[1], w[2], radius + 0.1f);
		}
		for (int i = 0; i < MAX; i++) {
			int o = i * F;
			if (p[o + 7] <= 0) continue;
			p[o + 6] += dt;
			float t = p[o + 6] / p[o + 7];
			if (t >= 1) {
				p[o + 7] = 0;
				continue;
			}
			int kind = (int) p[o + 10];
			boolean smoke = kind == 1, heavy = kind == 3;
			float drag = (float) Math.exp(-dt * (smoke ? 2.1f : heavy ? 0.5f : 0.1f));
			p[o + 3] *= drag; p[o + 4] *= drag; p[o + 5] *= drag;
			if (heavy) p[o + 4] -= 13 * dt;
			p[o] += p[o + 3] * dt; p[o + 1] += p[o + 4] * dt; p[o + 2] += p[o + 5] * dt;
			if (heavy && canyon.density(p[o], p[o + 1], p[o + 2]) > 0) {
				p[o + 4] = Math.abs(p[o + 4]) * 0.4f;
				p[o + 1] += 0.05f;
			}
			float fade = smoke ? Math.min(1, t * 9) * (1 - t) * (1 - t) : Math.min(1, t * 12) * (1 - t);
			float size = p[o + 8] + p[o + 9] * (float) Math.sqrt(t);
			if (smoke) s.particle(p[o], p[o + 1], p[o + 2], size, 0, 0, 0, Scene.smoke(i), p[o + 11] * fade * 0.34f, p[o + 12] * fade * 0.32f, p[o + 13] * fade * 0.29f, fade * 0.36f);
			else {
				float k = heavy ? 0.035f : 0.02f;
				float fast = p[o + 3] * p[o + 3] + p[o + 4] * p[o + 4] + p[o + 5] * p[o + 5] > 1.5f ? k : 0;
				s.particle(p[o], p[o + 1], p[o + 2], size, p[o + 3] * fast, p[o + 4] * fast, p[o + 5] * fast, 0, p[o + 11] * fade, p[o + 12] * fade, p[o + 13] * fade, 0);
			}
		}
	}
}
