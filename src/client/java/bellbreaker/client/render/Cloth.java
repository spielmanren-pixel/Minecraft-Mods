package bellbreaker.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/**
 * The cloak. A sheet of points pinned across the shoulders. Everything is worked out in a frame that travels and turns with the
 * wearer, in many tiny steps of equal length, so neither speed nor frame rate can shake it.
 */
public final class Cloth {
	public static final int W = 9, H = 14;
	private static final int N = W * H, FINE = 3, FW = (W - 1) * FINE + 1, FH = (H - 1) * FINE + 1;
	private static final float DROP = 0.088f;
	/** Capsules: bone, start y, end y, radius, all in bone space. Bones as Figure lays them out. */
	private static final float[][] LIMBS = {{3, 0, -0.42f, 0.105f}, {5, 0, -0.42f, 0.105f}, {4, 0, -0.42f, 0.08f}, {6, 0, -0.42f, 0.08f},
		{7, -0.03f, -0.3f, 0.085f}, {9, -0.03f, -0.3f, 0.085f}, {8, 0, -0.33f, 0.062f}, {10, 0, -0.33f, 0.062f}, {2, 0.06f, 0.2f, 0.15f}};

	private final float[] p = new float[N * 3], v = new float[N * 3], x = new float[N * 3], normal = new float[N * 3];
	private final float[] pins = new float[W * 3], pinsBefore = new float[W * 3];
	private final float[] caps = new float[LIMBS.length * 6], capsBefore = new float[LIMBS.length * 6];
	private final Matrix4f trunk = new Matrix4f(), trunkBefore = new Matrix4f(), trunkNow = new Matrix4f(), inverse = new Matrix4f();
	private final Vector3f a = new Vector3f(), b = new Vector3f(), origin = new Vector3f();
	/** Where each point hangs when the air is still. */
	private final float[] drape = new float[N * 3];
	private float yaw, calm;
	private boolean started;

	/** Vertices and indices of every cloak in view. */
	public static final class Out {
		float[] v = new float[8192];
		int[] i = new int[16384];
		int floats, indices;

		void reset() {
			floats = indices = 0;
		}
	}

	public void teleport() {
		started = false;
	}

	/**
	 * @param bones the body's bones, pelvis and torso first
	 * @param wind  air moving past the wearer, world space
	 * @param spread 0 to 1: how far the hands hold the edges out
	 */
	public void step(Matrix4f[] bones, float heading, Vector3f wind, float time, float dt, float spread, Canyon ground) {
		Matrix4f torso = bones[1];
		trunkNow.set(torso);
		torso.getTranslation(a);
		if (!started) {
			origin.set(a);
			yaw = heading;
		}
		carry(a, (float) Math.IEEEremainder(heading - yaw, Math.PI * 2) * 0.8f);
		yaw = heading;

		for (int i = 0; i < W; i++) {
			float u = i / (W - 1f) * 2 - 1, ang = u * 1.32f;
			torso.transformPosition(a.set((float) Math.sin(ang) * 0.205f, 0.482f - 0.045f * u * u, -(float) Math.cos(ang) * 0.13f - 0.02f));
			put(pins, i, a);
		}
		for (int i = 0; i < LIMBS.length; i++) {
			float[] l = LIMBS[i];
			Matrix4f bone = bones[(int) l[0]];
			put(caps, i * 2, bone.transformPosition(a.set(0, l[1], 0)));
			put(caps, i * 2 + 1, bone.transformPosition(a.set(0, l[2], 0)));
		}
		hang(heading, time);
		float still = Math.clamp(1.25f - wind.length() / 3.5f, 0f, 1f) * (1 - Math.min(1, spread * 3));
		calm = started ? calm + (still - calm) * (1 - (float) Math.exp(-dt * (still < calm ? 9 : 4))) : still;
		if (!started) {
			started = true;
			System.arraycopy(pins, 0, pinsBefore, 0, pins.length);
			System.arraycopy(caps, 0, capsBefore, 0, caps.length);
			trunkBefore.set(trunkNow);
			java.util.Arrays.fill(v, 0);
			float back = (float) Math.sin(heading), side = (float) Math.cos(heading);
			for (int n = 0; n < N; n++) {
				int c = n % W * 3, r = n / W;
				p[n * 3] = pins[c] - back * 0.012f * r;
				p[n * 3 + 1] = pins[c + 1] - r * DROP;
				p[n * 3 + 2] = pins[c + 2] - side * 0.012f * r;
			}
			settle(wind, heading, ground, spread);
		}

		int steps = Math.clamp(Math.round(dt * 300), 1, 26);
		float h = Math.min(dt, 0.09f) / steps;
		for (int s = 1; s <= steps; s++) substep(wind, heading, time, h, s / (float) steps, spread, ground);
		System.arraycopy(pins, 0, pinsBefore, 0, pins.length);
		System.arraycopy(caps, 0, capsBefore, 0, caps.length);
		trunkBefore.set(trunkNow);
	}

	/** Loose cloth in still air folds up into a rope, so there is a shape for it to come back to: even folds, behind the back and clear of the legs. */
	private void hang(float heading, float time) {
		float bx = -(float) Math.sin(heading), bz = -(float) Math.cos(heading), sx = -bz, sz = bx, x0 = 0, y0 = 0, z0 = 0, floor = 1e9f;
		if ((pins[W * 3 - 3] - pins[0]) * sx + (pins[W * 3 - 1] - pins[2]) * sz < 0) {
			sx = -sx;
			sz = -sz;
		}
		for (int c = 0; c < W; c++) {
			x0 += pins[c * 3] / W;
			y0 += pins[c * 3 + 1] / W;
			z0 += pins[c * 3 + 2] / W;
		}
		for (int i = 0; i < caps.length; i += 3) floor = Math.min(floor, caps[i + 1]);
		for (int r = 1; r < H; r++) {
			float k = r / (H - 1f), open = (float) Math.sqrt(k), sway = 0.02f * k * (float) Math.sin(time * 0.9f - 1.4f * k);
			for (int c = 0; c < W; c++) {
				float u = c / (W - 1f) * 2 - 1, ang = u * (1.3f - 0.25f * k), fold = 0.045f * k * (float) Math.cos(c * Math.PI / 2 + 0.6f * k);
				float side = (float) Math.sin(ang) * (0.21f + 0.16f * open) + sway;
				float back = (float) Math.cos(ang) * (0.05f + 0.13f * open + fold) + 0.03f + 0.1f * k + 0.6f * sway;
				int o = (r * W + c) * 3;
				drape[o] = x0 + sx * side + bx * back;
				drape[o + 1] = Math.max(floor + 0.03f, y0 - 0.985f * DROP * r + 0.025f * (1 - u * u) * (1 - k));
				drape[o + 2] = z0 + sz * side + bz * back;
			}
		}
	}

	/** Lets a freshly placed cloak hang before anyone sees it. */
	private void settle(Vector3f wind, float heading, Canyon ground, float spread) {
		for (int s = 0; s < 150; s++) {
			substep(wind, heading, 0, 1 / 200f, 1, spread, ground);
			for (int i = 0; i < v.length; i++) v[i] *= 0.97f;
		}
	}

	/** Moves the whole state along with the wearer. */
	private void carry(Vector3f to, float turn) {
		float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
		for (float[] set : new float[][] {p, pinsBefore, capsBefore}) {
			for (int o = 0; o < set.length; o += 3) {
				float dx = set[o] - origin.x, dz = set[o + 2] - origin.z;
				set[o] = to.x + dx * c + dz * s;
				set[o + 1] += to.y - origin.y;
				set[o + 2] = to.z + dz * c - dx * s;
			}
		}
		for (int o = 0; o < v.length; o += 3) {
			float dx = v[o], dz = v[o + 2];
			v[o] = dx * c + dz * s;
			v[o + 2] = dz * c - dx * s;
		}
		trunkBefore.translateLocal(-origin.x, -origin.y, -origin.z).rotateLocalY(turn).translateLocal(to.x, to.y, to.z);
		origin.set(to);
	}

	private void substep(Vector3f wind, float heading, float time, float h, float f, float spread, Canyon ground) {
		normals();
		float force = wind.length(), bx = -(float) Math.sin(heading), bz = -(float) Math.cos(heading);
		// Two slow swells travelling down the cloth. Neighbouring points always feel nearly the same air.
		for (int n = W; n < N; n++) {
			int o = n * 3, r = n / W, c = n % W;
			float swell = (float) Math.sin(time * 6.1f - r * 0.55f + c * 0.35f) + 0.7f * (float) Math.sin(time * 3.7f - r * 0.3f - c * 0.5f + 1.3f);
			float gust = swell * (0.16f * force + 0.12f);
			float nx = normal[o], ny = normal[o + 1], nz = normal[o + 2];
			float rx = wind.x - v[o] + nx * gust, ry = wind.y - v[o + 1] + ny * gust, rz = wind.z - v[o + 2] + nz * gust;
			float into = rx * nx + ry * ny + rz * nz, push = into * (1.4f + 0.26f * Math.abs(into));
			v[o] += (nx * push + rx * 1.25f) * h;
			v[o + 1] += (ny * push + ry * 1.25f - 9.8f) * h;
			v[o + 2] += (nz * push + rz * 1.25f) * h;
			if (calm > 0.01f) {
				float pull = 70 * calm * h, drag = 1 / (1 + 7 * calm * h);
				v[o] = (v[o] + (drape[o] - p[o]) * pull) * drag;
				v[o + 1] = (v[o + 1] + (drape[o + 1] - p[o + 1]) * pull) * drag;
				v[o + 2] = (v[o + 2] + (drape[o + 2] - p[o + 2]) * pull) * drag;
			}
			float speed = (float) Math.sqrt(v[o] * v[o] + v[o + 1] * v[o + 1] + v[o + 2] * v[o + 2]), keep = speed > 9 ? 9 / speed : 1;
			for (int k = 0; k < 3; k++) {
				v[o + k] *= keep;
				x[o + k] = p[o + k];
				p[o + k] += v[o + k] * h;
			}
		}
		for (int i = 0; i < W * 3; i++) p[i] = x[i] = pinsBefore[i] + (pins[i] - pinsBefore[i]) * f;

		float soft = 6e-6f / (h * h);
		for (int r = 1; r < H; r++) {
			float across = 0.056f + 0.0050f * r, slant = (float) Math.sqrt(DROP * DROP + across * across);
			for (int c = 0; c < W; c++) {
				int n = r * W + c;
				link(n - W, n, DROP, 0, r == 1 ? 0 : 1);
				if (c > 0) link(n - 1, n, across, 0, 1);
				if (c > 0) link(n - W - 1, n, slant, soft, r == 1 ? 0 : 1);
				if (c < W - 1) link(n - W + 1, n, slant, soft, r == 1 ? 0 : 1);
				if (r > 1) link(n - 2 * W, n, DROP * 2, soft * 14, r == 2 ? 0 : 1);
				if (c > 1) link(n - 2, n, across * 2, soft * 40, 1);
			}
		}
		if (spread > 0.01f) { // gliding: the hands hold the edges and the cloak fills like a wing
			hold(6 * W, 7, 0.10f * spread, f);
			hold(6 * W + W - 1, 6, 0.10f * spread, f);
		}
		for (int n = W; n < N; n++) { // however hard it is pulled, wool does not stretch
			int o = n * 3, t = n % W * 3;
			float dx = p[o] - p[t], dy = p[o + 1] - p[t + 1], dz = p[o + 2] - p[t + 2], most = n / W * DROP * 1.03f;
			float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (d > most) {
				d = most / d;
				p[o] = p[t] + dx * d;
				p[o + 1] = p[t + 1] + dy * d;
				p[o + 2] = p[t + 2] + dz * d;
			}
		}

		trunkBefore.lerp(trunkNow, f, trunk).invert(inverse);
		for (int n = W; n < N; n++) {
			int o = n * 3;
			// The trunk is wider than deep, and the cloak belongs behind it.
			inverse.transformPosition(a.set(p[o], p[o + 1], p[o + 2]));
			if (a.y > -0.34f && a.y < 0.5f) {
				float half = a.y < 0.08f ? 0.158f : 0.172f, sx = a.x / 1.32f, sz = a.z - 0.01f, d = (float) Math.sqrt(sx * sx + sz * sz);
				if (d < half) {
					if (d < 1e-4f) sz = -1e-4f;
					sz -= 0.02f;
					d = half / (float) Math.sqrt(sx * sx + sz * sz);
					a.x = sx * d * 1.32f;
					a.z = sz * d + 0.01f;
					trunk.transformPosition(a);
					ease(o, a.x, a.y, a.z);
				}
			}
			for (int i = 0; i < LIMBS.length; i++) {
				if (spread > 0.3f && i >= 4 && i < 8) continue; // held in the hands
				int e = i * 6;
				float sx = mix(capsBefore[e], caps[e], f), sy = mix(capsBefore[e + 1], caps[e + 1], f), sz = mix(capsBefore[e + 2], caps[e + 2], f);
				float ex = mix(capsBefore[e + 3], caps[e + 3], f) - sx, ey = mix(capsBefore[e + 4], caps[e + 4], f) - sy, ez = mix(capsBefore[e + 5], caps[e + 5], f) - sz;
				float px = p[o] - sx, py = p[o + 1] - sy, pz = p[o + 2] - sz, rad = LIMBS[i][3];
				float t = Math.clamp((px * ex + py * ey + pz * ez) / (ex * ex + ey * ey + ez * ez), 0f, 1f);
				px -= ex * t;
				py -= ey * t;
				pz -= ez * t;
				float d2 = px * px + py * py + pz * pz;
				if (d2 >= rad * rad) continue;
				px += bx * 0.012f;
				pz += bz * 0.012f;
				float d = rad / ((float) Math.sqrt(px * px + py * py + pz * pz) + 1e-6f);
				ease(o, sx + ex * t + px * d, sy + ey * t + py * d, sz + ez * t + pz * d);
			}
			if (ground != null && n >= W * 7) {
				float d = ground.density(p[o], p[o + 1] - 0.02f, p[o + 2]);
				if (d > 0) {
					p[o + 1] += Math.min(d, 0.012f);
					x[o] += (p[o] - x[o]) * 0.3f; // drags a little
					x[o + 2] += (p[o + 2] - x[o + 2]) * 0.3f;
				}
			}
		}
		float rate = (1 - 0.6f * h) / h;
		for (int o = W * 3; o < N * 3; o++) v[o] = (p[o] - x[o]) * rate;
	}

	/** Out of the body, but never further than a hand's width in one step. */
	private void ease(int o, float tx, float ty, float tz) {
		float dx = tx - p[o], dy = ty - p[o + 1], dz = tz - p[o + 2], d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), k = d > 0.05f ? 0.05f / d : 1;
		p[o] += dx * k;
		p[o + 1] += dy * k;
		p[o + 2] += dz * k;
	}

	private void hold(int n, int limb, float k, float f) {
		int o = n * 3, e = limb * 6 + 3;
		for (int i = 0; i < 3; i++) p[o + i] += (mix(capsBefore[e + i], caps[e + i], f) - p[o + i]) * k;
	}

	private static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static void put(float[] f, int n, Vector3f v) {
		f[n * 3] = v.x;
		f[n * 3 + 1] = v.y;
		f[n * 3 + 2] = v.z;
	}

	private void link(int i, int j, float rest, float soft, float weight) {
		i *= 3;
		j *= 3;
		float dx = p[j] - p[i], dy = p[j + 1] - p[i + 1], dz = p[j + 2] - p[i + 2];
		float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-6f, k = (d - rest) / (d * (1 + weight + soft));
		p[j] -= dx * k;
		p[j + 1] -= dy * k;
		p[j + 2] -= dz * k;
		k *= weight;
		p[i] += dx * k;
		p[i + 1] += dy * k;
		p[i + 2] += dz * k;
	}

	private void normals() {
		for (int r = 0; r < H; r++)
			for (int c = 0; c < W; c++) {
				int n = (r * W + c) * 3, l = (r * W + Math.max(0, c - 1)) * 3, m = (r * W + Math.min(W - 1, c + 1)) * 3;
				int t = (Math.max(0, r - 1) * W + c) * 3, d = (Math.min(H - 1, r + 1) * W + c) * 3;
				float ux = p[m] - p[l], uy = p[m + 1] - p[l + 1], uz = p[m + 2] - p[l + 2], vx = p[d] - p[t], vy = p[d + 1] - p[t + 1], vz = p[d + 2] - p[t + 2];
				float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, s = 1 / ((float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-9f);
				normal[n] = nx * s;
				normal[n + 1] = ny * s;
				normal[n + 2] = nz * s;
			}
	}

	/** Fastest any point is moving relative to the wearer, for tests. */
	public float unrest() {
		float most = 0;
		for (int o = W * 3; o < v.length; o += 3) most = Math.max(most, v[o] * v[o] + v[o + 1] * v[o + 1] + v[o + 2] * v[o + 2]);
		return (float) Math.sqrt(most);
	}

	/** A copy of the points, for tests. */
	public float[] points() {
		return p.clone();
	}

	/** A degenerate scrap, only there to be drawn once. */
	static void sample(Out out) {
		out.floats = 15;
		out.indices = 3;
		out.i[1] = 1;
		out.i[2] = 2;
	}

	/** Catmull-Rom weights for the points between the simulated ones, value then slope. */
	private static final float[][] CURVE = new float[FINE][8];
	static {
		for (int i = 0; i < FINE; i++) {
			float t = i / (float) FINE, t2 = t * t, t3 = t2 * t;
			CURVE[i] = new float[] {-0.5f * t3 + t2 - 0.5f * t, 1.5f * t3 - 2.5f * t2 + 1, -1.5f * t3 + 2 * t2 + 0.5f * t, 0.5f * t3 - 0.5f * t2,
				-1.5f * t2 + 2 * t - 0.5f, 4.5f * t2 - 5 * t, -4.5f * t2 + 4 * t + 0.5f, 1.5f * t2 - t};
		}
	}

	private final float[] rows = new float[H * FW * 6];

	/** Draws a finer sheet that passes smoothly through the simulated points. */
	public void emit(Out out, float ao, float sun, int dye) {
		if (!started) return;
		int need = FW * FH * 5, base = out.floats / 5, tris = (FW - 1) * (FH - 1) * 6;
		if (out.floats + need > out.v.length) out.v = java.util.Arrays.copyOf(out.v, out.v.length * 2 + need);
		if (out.indices + tris > out.i.length) out.i = java.util.Arrays.copyOf(out.i, out.i.length * 2 + tris);
		for (int r = 0; r < H; r++)
			for (int i = 0; i < FW; i++) {
				int c = Math.min(i / FINE, W - 2);
				float[] k = i == FW - 1 ? new float[] {0, 0, 1, 0, 0, -1, 1, 0} : CURVE[i % FINE];
				int o = (r * FW + i) * 6;
				for (int q = 0; q < 3; q++) {
					float p0 = c == 0 ? 2 * at(r, 0, q) - at(r, 1, q) : at(r, c - 1, q), p1 = at(r, c, q), p2 = at(r, c + 1, q);
					float p3 = c == W - 2 ? 2 * p2 - p1 : at(r, c + 2, q);
					rows[o + q] = p0 * k[0] + p1 * k[1] + p2 * k[2] + p3 * k[3];
					rows[o + 3 + q] = p0 * k[4] + p1 * k[5] + p2 * k[6] + p3 * k[7];
				}
			}
		float[] pos = new float[3], du = new float[3], dv = new float[3];
		for (int j = 0; j < FH; j++) {
			int r = Math.min(j / FINE, H - 2);
			float[] k = j == FH - 1 ? new float[] {0, 0, 1, 0, 0, -1, 1, 0} : CURVE[j % FINE];
			for (int i = 0; i < FW; i++) {
				for (int q = 0; q < 6; q++) {
					float p1 = rows[(r * FW + i) * 6 + q], p2 = rows[((r + 1) * FW + i) * 6 + q];
					float p0 = r == 0 ? 2 * p1 - p2 : rows[((r - 1) * FW + i) * 6 + q], p3 = r == H - 2 ? 2 * p2 - p1 : rows[((r + 2) * FW + i) * 6 + q];
					float value = p0 * k[0] + p1 * k[1] + p2 * k[2] + p3 * k[3];
					if (q < 3) {
						pos[q] = value;
						dv[q] = p0 * k[4] + p1 * k[5] + p2 * k[6] + p3 * k[7];
					} else du[q - 3] = value;
				}
				a.set(du).cross(b.set(dv));
				if (a.lengthSquared() > 1e-14f) a.normalize();
				float u = i / (FW - 1f), down = j / (FH - 1f);
				out.v[out.floats++] = pos[0];
				out.v[out.floats++] = pos[1];
				out.v[out.floats++] = pos[2];
				out.v[out.floats++] = Float.intBitsToFloat(pack(a.x * 127, a.y * 127, a.z * 127, u * 127));
				out.v[out.floats++] = Float.intBitsToFloat(pack(ao * 255, sun * 255, down * 255, dye * 60));
			}
		}
		int[] o = out.i;
		for (int r = 0; r < FH - 1; r++)
			for (int c = 0; c < FW - 1; c++) {
				int n = base + r * FW + c;
				o[out.indices++] = n;
				o[out.indices++] = n + 1;
				o[out.indices++] = n + FW;
				o[out.indices++] = n + 1;
				o[out.indices++] = n + FW + 1;
				o[out.indices++] = n + FW;
			}
	}

	private float at(int r, int c, int q) {
		return p[(r * W + c) * 3 + q];
	}

	private static int pack(float a, float b, float c, float d) {
		return Math.round(a) & 255 | (Math.round(b) & 255) << 8 | (Math.round(c) & 255) << 16 | (Math.round(d) & 255) << 24;
	}
}
