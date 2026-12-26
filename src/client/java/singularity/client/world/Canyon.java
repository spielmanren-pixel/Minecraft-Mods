package singularity.client.world;

import static singularity.client.world.Noise.*;

import java.util.stream.IntStream;
import org.joml.Vector3f;

/** The shape of the world. Positive density is rock. Sampled once into a grid that also serves collision. */
public final class Canyon {
	public static final float CELL = 1.25f;
	public static final float X0 = -80, Y0 = 44, Z0 = -140;
	public static final int NX = 456, NY = 108, NZ = 224;
	public static final float WATER = 60.6f;
	public static final float LEDGE_X = 0, LEDGE_Z = 0;
	public static final float GATE_X = 408, GATE_Y = 88;
	/** Direction to the sun, 30 degrees off the canyon axis so one wall burns and the other stays blue. */
	public static final float SUN_YAW = (float) Math.toRadians(30);
	public static final Vector3f SUN = new Vector3f(
		(float) (Math.cos(Math.toRadians(15)) * Math.cos(SUN_YAW)), (float) Math.sin(Math.toRadians(15)),
		(float) (Math.cos(Math.toRadians(15)) * Math.sin(SUN_YAW)));

	/** x of each monolith along the canyon, and the side it stands on. */
	public static final float[][] MONOLITHS = {{112, 1}, {212, -1}, {308, 1}};

	public final float[] grid = new float[NX * NY * NZ];

	public Canyon() {
		IntStream.range(0, NX).parallel().forEach(i -> {
			float x = X0 + i * CELL;
			for (int k = 0; k < NZ; k++) {
				float z = Z0 + k * CELL;
				Column c = new Column(x, z);
				for (int j = 0; j < NY; j++) {
					grid[index(i, j, k)] = c.density(Y0 + j * CELL);
				}
			}
		});
	}

	public static int index(int i, int j, int k) {
		return (i * NZ + k) * NY + j;
	}

	/** The canyon's centre line. */
	public static float centre(float x) {
		float s = smooth(10, 90, x) * (1 - smooth(340, 410, x));
		return s * (26 * (float) Math.sin((x - 10) * 0.021f) + 10 * (float) Math.sin(x * 0.047f + 1));
	}

	public static float floorHeight(float x) {
		return lerp(98, 62.5f, smooth(22, 104, x)) + 3 * smooth(350, 400, x);
	}

	/** Heightfield part, valid everywhere including far away. */
	public static float height(float x, float z) {
		float cz = centre(x);
		float d = Math.abs(z - cz), side = Math.signum(z - cz);
		float wander = 9 * n3(x * 0.022f, side * 7, 3.3f) + 4 * n3(x * 0.07f, side * 3, 9.1f);
		float half = 27 + wander + 16 * smooth(345, 400, x) + 5 * smooth(40, -10, x);
		float floor = floorHeight(x);
		float ground = floor + 1.5f * fbm(x * 0.05f, 0, z * 0.05f, 3) + 0.5f * n3(x * 0.21f, 4, z * 0.21f);
		// River bed: runs along the low part of the canyon.
		float river = z - cz - 7 * (float) Math.sin(x * 0.05f);
		float bed = smooth(9.5f, 3, Math.abs(river)) * smooth(84, 112, x);
		ground -= 4.6f * bed;
		ground += 5.5f * (float) Math.pow(Math.clamp(d / half, 0f, 1f), 3);
		// Walls: terraced, lower on the sun side in places so shafts of light reach the floor.
		float gap = 0.5f + 0.5f * n3(x * 0.017f + 5, side * 11, 0);
		float top = 142 + 16 * fbm(x * 0.012f, 5, z * 0.012f, 3) - (side > 0 ? 34 * smooth(0.35f, 0.75f, gap) : 0);
		float wallT = Math.clamp((d - half) / 24f, 0f, 1.6f);
		float terrace = wallT + 0.055f * (float) Math.sin(wallT * 21 + 2 * n3(x * 0.03f, 0, z * 0.03f));
		float rise = Math.clamp(terrace, 0f, 1f);
		rise = rise * (0.55f + 0.45f * rise);
		float h = ground + (top - ground) * rise;
		h += 9 * wallT * fbm(x * 0.045f, 2, z * 0.045f, 4) * (1 - 0.85f * smooth(150, 330, Math.abs(z)));
		// Beyond the crafted area: open badlands toward the sun, mountains elsewhere.
		float behind = smooth(-30, -70, x);
		h = lerp(h, 150 + 14 * fbm(x * 0.02f, 8, z * 0.02f, 4), behind);
		float ox = Math.max(0, Math.max(-60 - x, x - 470)), oz = Math.max(0, Math.abs(z) - 120);
		float out = (float) Math.sqrt(ox * ox + oz * oz);
		if (x > 440) {
			h = lerp(h, 50 + 18 * ridged(x * 0.006f, 1, z * 0.006f, 4), smooth(440, 640, x) * smooth(700, 150, Math.abs(z)));
		}
		if (out > 0) {
			float mountains = 420 * ridged(x * 0.0011f, 3, z * 0.0011f, 4) - 60;
			float toSun = (float) Math.atan2(z, x) - SUN_YAW * 0.6f;
			mountains *= 1 - 0.86f * (float) Math.exp(-toSun * toSun * 2.6f);
			h += Math.max(0, mountains) * smooth(60, 1300, out);
		}
		return h;
	}

	/** Shares the per-column work between the samples of one vertical line. */
	private static final class Column {
		final float x, z, h, wall, cz;

		Column(float x, float z) {
			this.x = x;
			this.z = z;
			this.h = height(x, z);
			this.cz = centre(x);
			float off = Math.abs(z - cz);
			// Broken rock on the walls, smooth plateau behind them.
			this.wall = smooth(14, 34, off) * lerp(1, 0.08f, smooth(56, 80, off)) * smooth(-60, -20, x);
		}

		float density(float y) {
			float d = (h - y) * lerp(0.9f, 0.45f, wall);
			if (d > -16 && d < 16) {
				float strata = (float) Math.sin(y * 0.62f + 3 * n3(x * 0.02f, y * 0.02f, z * 0.02f)) + 0.6f * (float) Math.sin(y * 1.45f + x * 0.03f);
				d += wall * (7.5f * fbm(x * 0.055f, y * 0.042f, z * 0.055f, 4) + 0.9f * strata);
				d += wall * 3.2f * (ridged(x * 0.09f, y * 0.018f, z * 0.09f, 3) - 0.4f);
				d += 0.35f * n3(x * 0.3f, y * 0.3f, z * 0.3f);
			}
			d = union(d, arch(172, 101, 40, 7.5f, y));
			d = union(d, arch(268, 114, 46, 6, y));
			d = union(d, pillar(138, -13, 118, 5.5f, y));
			d = union(d, pillar(236, 14, 126, 6.5f, y));
			d = union(d, pillar(330, -20, 112, 7, y));
			d = union(d, pillar(352, 24, 131, 6, y));
			return d;
		}

		private static float union(float a, float b) {
			if (b < -14) return a;
			float k = 5, t = Math.clamp(0.5f + 0.5f * (a - b) / k, 0f, 1f);
			return lerp(b, a, t) + k * t * (1 - t);
		}

		private float arch(float ax, float ay, float span, float r, float y) {
			if (Math.abs(x - ax) > 26) return -99;
			float dz = (z - centre(ax)) / span;
			float cy = ay - 26 * dz * dz + 3 * n3(z * 0.05f, 1, ax);
			float dx = x - ax - 6 * (float) Math.sin(z * 0.04f);
			float dist = (float) Math.sqrt(dx * dx * 0.8f + (y - cy) * (y - cy));
			return r * (1 + 0.5f * Math.abs(dz)) - dist + 4 * fbm(x * 0.09f, y * 0.09f, z * 0.09f, 3);
		}

		private float pillar(float px, float off, float top, float r, float y) {
			float dx = x - px, dz = z - centre(px) - off;
			float dist = (float) Math.sqrt(dx * dx + dz * dz);
			if (dist > 30) return -99;
			float t = (y - 62) / (top - 62);
			float rad = r * (1.35f - 0.6f * smooth(0, 0.6f, t) + 0.35f * smooth(0.6f, 0.95f, t));
			float side = rad - dist + 3.4f * fbm(x * 0.1f, y * 0.05f, z * 0.1f, 4) + 0.7f * (float) Math.sin(y * 0.7f);
			return Math.min(side, (top - y) * 0.7f);
		}
	}

	/** Trilinear density. Outside the grid falls back to the heightfield. */
	public float density(float x, float y, float z) {
		float gx = (x - X0) / CELL, gy = (y - Y0) / CELL, gz = (z - Z0) / CELL;
		if (gx < 0 || gz < 0 || gx >= NX - 1 || gz >= NZ - 1) return (height(x, z) - y) * 0.6f;
		if (gy < 0) return 8;
		if (gy >= NY - 1) return -4;
		int i = (int) gx, j = (int) gy, k = (int) gz;
		float u = gx - i, v = gy - j, w = gz - k;
		int a = index(i, j, k), sx = NZ * NY, sz = NY;
		float c00 = lerp(grid[a], grid[a + sx], u), c10 = lerp(grid[a + 1], grid[a + sx + 1], u);
		float c01 = lerp(grid[a + sz], grid[a + sx + sz], u), c11 = lerp(grid[a + sz + 1], grid[a + sx + sz + 1], u);
		return lerp(lerp(c00, c10, v), lerp(c01, c11, v), w);
	}

	/** Unit vector pointing out of the rock. */
	public Vector3f normal(float x, float y, float z, Vector3f out) {
		float e = 0.6f;
		out.set(density(x - e, y, z) - density(x + e, y, z), density(x, y - e, z) - density(x, y + e, z), density(x, y, z - e) - density(x, y, z + e));
		return out.lengthSquared() < 1e-9f ? out.set(0, 1, 0) : out.normalize();
	}

	/** First ground at or below y. */
	public float ground(float x, float y, float z) {
		float step = 0.6f;
		for (int i = 0; i < 260; i++, y -= step) {
			if (density(x, y, z) > 0) {
				float lo = y, hi = y + step;
				for (int b = 0; b < 7; b++) {
					float m = (lo + hi) / 2;
					if (density(x, m, z) > 0) lo = m; else hi = m;
				}
				return hi;
			}
		}
		return y;
	}

	/** Distance along a unit ray to rock, or max if nothing is hit. */
	public float raycast(float x, float y, float z, float dx, float dy, float dz, float max) {
		float t = 0;
		while (t < max) {
			float d = density(x + dx * t, y + dy * t, z + dz * t);
			if (d > 0) return t;
			t += Math.clamp(-d * 0.8f, 0.25f, 4f);
		}
		return max;
	}

	/** 0 in shadow, 1 lit; softened with a few jittered rays. */
	public float sunlight(float x, float y, float z, int rays) {
		float lit = 0;
		for (int r = 0; r < rays; r++) {
			float jx = SUN.x + 0.05f * (r % 2 - 0.5f), jy = SUN.y + 0.035f * (r / 2 - 0.5f), jz = SUN.z - 0.05f * (r % 2 - 0.5f);
			float t = 1.5f, vis = 1;
			while (t < 420) {
				float py = y + jy * t;
				if (py > 178) break;
				float d = density(x + jx * t, py, z + jz * t);
				if (d > 0) {
					vis = 0;
					break;
				}
				t += Math.clamp(-d * 0.8f, 1f, 7f);
			}
			lit += vis;
		}
		return lit / rays;
	}
}
