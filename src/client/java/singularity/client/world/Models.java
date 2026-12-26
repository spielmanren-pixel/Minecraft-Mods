package singularity.client.world;

import static singularity.client.world.Noise.*;

/** Everything that is not terrain, sculpted from distance fields. Data bytes: occlusion, emissive, metal, gloss. */
public final class Models {
	private Models() {}

	private interface Sdf {
		/** Positive inside. */
		float d(float x, float y, float z);
	}

	private interface Paint {
		/** Writes occlusion, emissive, metal, gloss. */
		void at(float x, float y, float z, float[] out);
	}

	private static Mesh sculpt(Sdf f, Paint paint, float x0, float y0, float z0, float x1, float y1, float z1, float cell) {
		x0 -= 2 * cell; y0 -= 2 * cell; z0 -= 2 * cell;
		int ni = (int) Math.ceil((x1 - x0) / cell) + 3, nj = (int) Math.ceil((y1 - y0) / cell) + 3, nk = (int) Math.ceil((z1 - z0) / cell) + 3;
		float[] g = new float[ni * nj * nk];
		for (int i = 0; i < ni; i++)
			for (int k = 0; k < nk; k++)
				for (int j = 0; j < nj; j++) g[(i * nk + k) * nj + j] = f.d(x0 + i * cell, y0 + j * cell, z0 + k * cell);
		Mesh m = SurfaceNets.build((i, j, k) -> g[(i * nk + k) * nj + j], 0, ni, nj, 0, nk, x0, y0, z0, cell);
		float e = cell * 0.6f;
		float[] o = new float[4];
		for (int v = 0; v < m.verts; v++) {
			float x = m.pos[v * 3], y = m.pos[v * 3 + 1], z = m.pos[v * 3 + 2];
			float nx = f.d(x - e, y, z) - f.d(x + e, y, z), ny = f.d(x, y - e, z) - f.d(x, y + e, z), nz = f.d(x, y, z - e) - f.d(x, y, z + e);
			m.normal(v, nx, ny, nz);
			o[0] = 1; o[1] = 0; o[2] = 0; o[3] = 0.4f;
			paint.at(x, y, z, o);
			// Cavity occlusion from the field itself.
			float r = cell * 4;
			float out = -f.d(x + m.nrm[v * 3] * r, y + m.nrm[v * 3 + 1] * r, z + m.nrm[v * 3 + 2] * r);
			o[0] *= Math.clamp(0.25f + 0.75f * out / r, 0.15f, 1f);
			m.data(v, o[0], o[1], o[2], o[3]);
		}
		return m;
	}

	private static float len(float x, float y) { return (float) Math.sqrt(x * x + y * y); }
	private static float len(float x, float y, float z) { return (float) Math.sqrt(x * x + y * y + z * z); }

	private static float ell(float x, float y, float z, float rx, float ry, float rz) {
		float k = len(x / rx, y / ry, z / rz);
		return (1 - k) * Math.min(rx, Math.min(ry, rz));
	}

	/** Tapered capsule. */
	private static float cap(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float ra, float rb) {
		float dx = bx - ax, dy = by - ay, dz = bz - az;
		float t = Math.clamp(((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz), 0f, 1f);
		return lerp(ra, rb, t) - len(x - ax - dx * t, y - ay - dy * t, z - az - dz * t);
	}

	private static float box(float x, float y, float z, float hx, float hy, float hz, float r) {
		float qx = Math.abs(x) - hx + r, qy = Math.abs(y) - hy + r, qz = Math.abs(z) - hz + r;
		return r - len(Math.max(qx, 0), Math.max(qy, 0), Math.max(qz, 0)) - Math.min(Math.max(qx, Math.max(qy, qz)), 0);
	}

	private static float join(float a, float b, float k) {
		float t = Math.clamp(0.5f + 0.5f * (a - b) / k, 0f, 1f);
		return lerp(b, a, t) + k * t * (1 - t);
	}

	private static float groove(float d, float at, float depth, float width) {
		return d - depth * Math.max(0, 1 - Math.abs(at) / width);
	}

	public static Mesh boulder(int seed) {
		float[][] cuts = new float[11][4];
		for (int i = 0; i < cuts.length; i++) {
			float a = rand(seed, i, 1) * 6.283f, b = rand(seed, i, 2) * 2 - 1, r = (float) Math.sqrt(1 - b * b);
			cuts[i] = new float[] {(float) Math.cos(a) * r, b, (float) Math.sin(a) * r, 0.5f + 0.34f * rand(seed, i, 3)};
		}
		float s = seed * 13.7f;
		return sculpt((x, y, z) -> {
			float d = 1 - len(x, y * 1.15f, z);
			for (float[] c : cuts) d = Math.min(d, c[3] - (x * c[0] + y * c[1] + z * c[2]));
			return d + 0.24f * fbm(x * 1.7f + s, y * 1.7f, z * 1.7f, 3) + 0.05f * n3(x * 6 + s, y * 6, z * 6);
		}, (x, y, z, o) -> o[3] = 0.3f, -1.15f, -1.1f, -1.15f, 1.15f, 1.1f, 1.15f, 0.12f);
	}

	// --- The wanderer. +Z is forward, joints hang along -Y. ---

	public static Mesh pelvis() {
		return sculpt((x, y, z) -> {
			float d = join(ell(x, y + 0.02f, z, 0.17f, 0.13f, 0.13f), box(x, y - 0.07f, z, 0.16f, 0.035f, 0.125f, 0.03f), 0.02f);
			d = join(d, box(x, y + 0.12f, z - 0.09f, 0.055f, 0.13f, 0.03f, 0.02f), 0.02f);
			return groove(d, y - 0.03f, 0.012f, 0.012f);
		}, (x, y, z, o) -> { o[2] = y > 0.03f ? 0.9f : 0.35f; o[3] = y > 0.03f ? 0.65f : 0.25f; }, -0.2f, -0.27f, -0.16f, 0.2f, 0.13f, 0.16f, 0.018f);
	}

	public static Mesh torso() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x);
			float d = join(ell(x, y - 0.12f, z, 0.145f, 0.17f, 0.11f), ell(x, y - 0.32f, z, 0.205f, 0.19f, 0.145f), 0.08f);
			d = join(d, cap(ax, y, z, 0, 0.46f, -0.01f, 0.2f, 0.42f, -0.01f, 0.075f, 0.075f), 0.05f);
			float plate = box(ax - 0.085f, y - 0.35f, z - 0.115f - 0.05f * (1 - ax * 4), 0.08f, 0.09f, 0.035f, 0.03f);
			d = Math.max(d, plate);
			d = groove(d, ax - 0.004f, z > 0 ? 0.02f : 0, 0.012f);
			d = Math.max(d, box(x, y - 0.32f, z + 0.14f, 0.045f, 0.15f, 0.03f, 0.02f));
			d = groove(d, y - 0.2f - 0.3f * ax, 0.012f, 0.01f);
			// raised collar that the hood falls over
			float r = len(x, z * 1.1f);
			d = join(d, Math.min(0.018f - Math.abs(r - 0.115f), 0.05f - Math.abs(y - 0.52f)), 0.03f);
			return d;
		}, (x, y, z, o) -> {
			float ax = Math.abs(x);
			o[2] = 0.8f; o[3] = 0.6f;
			if (y < 0.19f) { o[2] = 0.2f; o[3] = 0.25f; }
			if (z > 0.1f && ax < 0.02f && y > 0.24f && y < 0.42f) o[1] = 1;
			if (z < -0.15f && ax < 0.012f && y > 0.2f) o[1] = 1;
		}, -0.3f, -0.08f, -0.2f, 0.3f, 0.6f, 0.2f, 0.018f);
	}

	public static Mesh head() {
		return sculpt((x, y, z) -> {
			float hood = ell(x, y - 0.12f, z + 0.015f, 0.135f, 0.175f, 0.16f);
			hood = join(hood, cap(x, y, z, 0, 0.2f, -0.05f, 0, 0.17f, -0.17f, 0.09f, 0.035f), 0.06f);
			hood = join(hood, cap(x, y, z, 0, 0, -0.03f, 0, -0.1f, -0.05f, 0.11f, 0.15f), 0.06f);
			float opening = ell(x, y - 0.1f, z - 0.15f, 0.082f, 0.125f, 0.13f);
			float d = Math.min(hood, -opening);
			float mask = ell(x, y - 0.1f, z - 0.03f, 0.088f, 0.125f, 0.098f);
			mask = groove(mask, y - 0.125f + 0.25f * Math.abs(x), 0.02f, 0.014f);
			return Math.max(d, mask);
		}, (x, y, z, o) -> {
			boolean mask = z > 0.055f && Math.abs(x) < 0.085f && y > -0.02f && y < 0.21f;
			if (mask) {
				o[2] = 1; o[3] = 0.85f;
				if (Math.abs(y - 0.125f + 0.25f * Math.abs(x)) < 0.011f && Math.abs(x) < 0.062f) o[1] = 1;
			} else { o[2] = 0; o[3] = 0.1f; }
		}, -0.17f, -0.24f, -0.24f, 0.17f, 0.33f, 0.17f, 0.012f);
	}

	public static Mesh upperArm() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.3f, 0, 0.062f, 0.048f);
			float shell = Math.min(ell(x, y + 0.02f, z, 0.115f, 0.13f, 0.115f), 0.02f - ell(x, y + 0.03f, z, 0.095f, 0.12f, 0.095f));
			shell = Math.min(shell, y + 0.11f);
			d = Math.max(d, shell);
			d = Math.max(d, 0.066f - len(x, z) - Math.max(0, Math.abs(y + 0.2f) - 0.05f));
			return d;
		}, (x, y, z, o) -> { boolean metal = y > -0.12f || Math.abs(y + 0.2f) < 0.06f; o[2] = metal ? 0.9f : 0.1f; o[3] = metal ? 0.62f : 0.2f; },
			-0.13f, -0.36f, -0.13f, 0.13f, 0.13f, 0.13f, 0.014f);
	}

	public static Mesh forearm() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.26f, 0, 0.05f, 0.036f);
			float g = cap(x, y, z, 0, -0.06f, 0, 0, -0.23f, 0, 0.066f, 0.05f);
			g = groove(g, Math.abs(z) - 0.01f, x > 0 ? 0.014f : 0, 0.01f);
			d = Math.max(d, g);
			d = Math.max(d, 0.072f - len(x, z) - 3 * Math.max(0, Math.abs(y + 0.07f) - 0.012f));
			float hand = box(x, y + 0.31f, z - 0.01f, 0.024f, 0.055f, 0.045f, 0.02f);
			hand = join(hand, cap(x, y, z, -0.01f, -0.35f, 0.035f, -0.03f, -0.42f, 0.04f, 0.013f, 0.01f), 0.01f);
			hand = Math.max(hand, cap(x, y, z, -0.01f, -0.35f, 0.01f, -0.03f, -0.435f, 0.012f, 0.013f, 0.01f));
			hand = Math.max(hand, cap(x, y, z, -0.01f, -0.35f, -0.018f, -0.03f, -0.42f, -0.02f, 0.013f, 0.01f));
			hand = Math.max(hand, cap(x, y, z, 0, -0.29f, 0.05f, -0.03f, -0.35f, 0.085f, 0.014f, 0.011f));
			return join(d, hand, 0.015f);
		}, (x, y, z, o) -> {
			boolean metal = y < -0.05f && y > -0.24f;
			o[2] = metal ? 0.95f : 0.3f; o[3] = metal ? 0.7f : 0.3f;
			if (metal && x > 0.02f && Math.abs(z) < 0.014f) o[1] = 1;
			if (Math.abs(y + 0.07f) < 0.012f) o[1] = 0.55f;
		}, -0.09f, -0.46f, -0.09f, 0.09f, 0.07f, 0.11f, 0.0115f);
	}

	public static Mesh thigh() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.42f, 0.01f, 0.09f, 0.06f);
			d = Math.max(d, box(x, y + 0.2f, z - 0.065f, 0.055f, 0.13f, 0.03f, 0.025f));
			return Math.max(d, ell(x, y + 0.42f, z - 0.03f, 0.062f, 0.075f, 0.06f));
		}, (x, y, z, o) -> { boolean metal = z > 0.062f || y < -0.36f; o[2] = metal ? 0.85f : 0.05f; o[3] = metal ? 0.6f : 0.15f; },
			-0.11f, -0.5f, -0.11f, 0.11f, 0.1f, 0.12f, 0.016f);
	}

	public static Mesh shin() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.4f, -0.01f, 0.058f, 0.045f);
			float boot = cap(x, y, z, 0, -0.1f, -0.008f, 0, -0.36f, -0.01f, 0.074f, 0.058f);
			boot = groove(boot, y + 0.2f, 0.01f, 0.012f);
			d = join(d, boot, 0.015f);
			float foot = join(cap(x, y, z, 0, -0.41f, -0.03f, 0, -0.425f, 0.14f, 0.052f, 0.042f), box(x, y + 0.445f, z - 0.05f, 0.05f, 0.022f, 0.14f, 0.018f), 0.02f);
			return Math.min(join(d, foot, 0.03f), y + 0.468f);
		}, (x, y, z, o) -> {
			o[2] = y < -0.08f ? 0.6f : 0.1f; o[3] = 0.45f;
			if (Math.abs(y + 0.2f) < 0.009f) o[1] = 0.8f;
		}, -0.09f, -0.49f, -0.12f, 0.09f, 0.07f, 0.23f, 0.015f);
	}

	// --- Structures ---

	/** Nine metre slab with carved channels that light up. */
	public static Mesh monolith() {
		return sculpt((x, y, z) -> {
			float t = y / 9;
			float d = box(x + 0.25f * t, y - 4, z, 1.35f - 0.35f * t, 5.2f, 0.62f - 0.12f * t, 0.1f);
			d = Math.min(d, (9.4f - y - 0.7f * x) * 0.8f);
			return d - 0.13f * glyph(x, y) + 0.05f * fbm(x, y, z, 3);
		}, (x, y, z, o) -> { o[1] = glyph(x, y) > 0.55f ? 1 : 0; o[2] = 0.55f; o[3] = 0.7f; }, -1.7f, -1.2f, -0.85f, 1.7f, 9.6f, 0.85f, 0.105f);
	}

	private static float glyph(float x, float y) {
		if (y < 1 || y > 8.2f) return 0;
		float line = Math.max(0, 1 - Math.abs(x + 0.12f) / 0.13f);
		float r = len(x + 0.12f, y - 5.9f);
		line = Math.max(line * (r > 0.62f ? 1 : 0), Math.max(0, 1 - Math.abs(r - 0.62f) / 0.13f));
		for (int i = 0; i < 4; i++) {
			float yy = 1.7f + i * 0.85f, side = i % 2 == 0 ? 1 : -1, w = 0.45f + 0.25f * (i % 3);
			if ((x + 0.12f) * side > 0 && Math.abs(x + 0.12f) < w) line = Math.max(line, Math.max(0, 1 - Math.abs(y - yy) / 0.12f));
		}
		return line;
	}

	/** One of twelve segments of the gate, a 30 degree arc of radius 30 in the YZ plane, centred on +Y. */
	public static Mesh gateSegment() {
		return sculpt((x, y, z) -> {
			float r = len(y + 30, z) - 30, a = (float) Math.atan2(z, y + 30);
			float along = 0.232f - Math.abs(a);
			float d = Math.min(box(x, r, 0, 2.3f, 2.1f, 1, 0.5f), along * 26);
			d = Math.min(d, 2.9f - Math.abs(r) * 0.6f - Math.abs(x) * 0.8f);
			d -= 0.5f * Math.max(0, 1 - Math.abs(r - 0.1f) / 0.38f);
			d -= 0.4f * Math.max(0, 1 - Math.abs(Math.abs(a) - 0.12f) * 30 / 0.4f) * (r < 0 ? 1 : 0.3f);
			return d + 0.16f * fbm(x * 0.6f, y * 0.6f, z * 0.6f, 3);
		}, (x, y, z, o) -> {
			float r = len(y + 30, z) - 30, a = (float) Math.atan2(z, y + 30);
			o[2] = 0.6f; o[3] = 0.6f;
			o[1] = Math.abs(r - 0.1f) < 0.3f || r < -1.2f && Math.abs(Math.abs(a) - 0.12f) * 30 < 0.3f ? 1 : 0;
		}, -2.6f, -3.6f, -7.6f, 2.6f, 2.6f, 7.6f, 0.27f);
	}

	/** Unit length leg segment along -Y, radius scaled by the instance. */
	public static Mesh striderLimb() {
		return sculpt((x, y, z) -> {
			float r = 1 - 0.45f * -y / 10;
			float d = Math.min(r - len(x, z), Math.min(-y + 0.4f, y + 10.4f));
			d = Math.max(d, 1.35f - len(x, y, z));
			d = groove(d, x, 0.14f, 0.16f);
			return d - 0.12f * Math.max(0, (float) Math.sin(y * 3.2f));
		}, (x, y, z, o) -> { o[2] = 0.7f; o[3] = 0.5f; }, -1.4f, -10.6f, -1.4f, 1.4f, 1.4f, 1.4f, 0.24f);
	}

	public static Mesh striderBody() {
		return sculpt((x, y, z) -> {
			float d = ell(x, y, z, 5, 4, 11);
			d = join(d, ell(x, y + 1.5f, z - 9, 2.6f, 2.2f, 4.5f), 2);
			d = join(d, cap(x, y, z, 0, 2, -4, 0, 5, -13, 2, 0.4f), 2);
			d = Math.min(d, 6 - len(x * 0.9f, y - 1));
			d -= 0.45f * Math.max(0, 1 - Math.abs((float) Math.sin(z * 0.55f)) * 3);
			d = groove(d, y + 0.8f, 0.5f, 0.35f);
			return d + 0.3f * fbm(x * 0.4f, y * 0.4f, z * 0.4f, 3);
		}, (x, y, z, o) -> { o[1] = Math.abs(y + 0.8f) < 0.3f || z > 12.6f ? 1 : 0; o[2] = 0.7f; o[3] = 0.5f; }, -5.6f, -5, -14.5f, 5.6f, 7, 14.5f, 0.5f);
	}
}
