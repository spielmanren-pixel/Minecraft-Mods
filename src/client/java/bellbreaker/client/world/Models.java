package bellbreaker.client.world;

import static bellbreaker.world.Noise.*;

/** Everything that is not terrain, sculpted from distance fields. Data bytes: occlusion, emissive, metal, gloss. */
public final class Models {
	private Models() {}

	private interface Sdf {
		/** Positive inside. */
		float d(float x, float y, float z);
	}

	private interface Paint {
		/** Writes occlusion, inner light, metal, polish. */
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
			return d + 0.17f * fbm(x * 1.7f + s, y * 1.7f, z * 1.7f, 3) + 0.035f * n3(x * 5 + s, y * 9, z * 5) + 0.018f * (float) Math.sin(y * 21 + 3 * n3(x + s, y, z));
		}, (x, y, z, o) -> o[3] = 0.3f, -1.15f, -1.1f, -1.15f, 1.15f, 1.1f, 1.15f, 0.085f);
	}

	/** Loose chip for scattering by the thousand. */
	public static Mesh pebble() {
		return sculpt((x, y, z) -> Math.min(Math.min(0.75f - len(x, y * 1.4f, z * 1.15f), 0.5f - x * 0.7f - z * 0.4f), 0.42f - y * 0.9f + x * 0.2f) + 0.12f * n3(x * 2.1f, y * 2.1f, z * 2.1f),
			(x, y, z, o) -> {}, -0.8f, -0.6f, -0.8f, 0.8f, 0.6f, 0.8f, 0.36f);
	}

	// --- The wanderer. +Z is forward, joints hang along -Y. ---

	// Metal below 0.35 is cloth (polish under 0.2) or leather; above 0.65 it is brass, or steel when polished past 0.75.

	public static Mesh pelvis() {
		return sculpt((x, y, z) -> {
			float d = join(ell(x, y + 0.02f, z, 0.165f, 0.13f, 0.13f), box(x, y - 0.07f, z, 0.158f, 0.03f, 0.122f, 0.025f), 0.015f);
			// Skirt of the coat, longer on one side.
			float skirt = cap(x, y, z, 0.02f, 0.02f, 0, 0.03f, -0.15f, 0.005f, 0.15f, 0.185f);
			d = Math.max(d, Math.min(skirt, y + 0.17f + 0.05f * x + 0.01f * (float) Math.sin(Math.atan2(x, z) * 9)));
			// A bag on the hip and a rolled blanket across the back of the belt.
			d = Math.max(d, box(x + 0.2f, y + 0.07f, z + 0.02f, 0.045f, 0.075f, 0.085f, 0.025f));
			d = Math.max(d, box(x + 0.215f, y + 0.035f, z + 0.02f, 0.045f, 0.045f, 0.09f, 0.02f));
			d = Math.max(d, box(x, y - 0.07f, z - 0.128f, 0.035f, 0.026f, 0.012f, 0.006f));
			return groove(d, y - 0.03f, 0.008f, 0.01f);
		}, (x, y, z, o) -> {
			boolean belt = y > 0.035f && y < 0.105f, buckle = belt && z > 0.115f && Math.abs(x) < 0.045f;
			o[2] = buckle ? 0.9f : 0.1f;
			o[3] = buckle ? 0.5f : belt || x < -0.16f ? 0.34f : 0.12f;
		}, -0.28f, -0.2f, -0.21f, 0.23f, 0.13f, 0.21f, 0.016f);
	}

	public static Mesh torso() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x);
			float d = join(ell(x, y - 0.12f, z, 0.145f, 0.17f, 0.115f), ell(x, y - 0.32f, z, 0.195f, 0.19f, 0.14f), 0.08f);
			d = join(d, cap(ax, y, z, 0, 0.46f, -0.01f, 0.19f, 0.42f, -0.01f, 0.075f, 0.07f), 0.05f);
			// Folds pulled in by the belt.
			d += 0.006f * (float) Math.sin(Math.atan2(x, z) * 11 + y * 6) * Math.max(0, 1 - Math.abs(y - 0.12f) * 7);
			// Strap of the bag from the left shoulder to the right hip, with a buckle.
			float strap = Math.abs(y - 0.3f - 0.95f * x) - 0.03f;
			d = Math.max(d, Math.min(d + 0.016f, -strap * 0.7f));
			d = Math.max(d, box(x + 0.02f, y - 0.29f, z - 0.15f, 0.026f, 0.022f, 0.012f, 0.005f));
			// Quilted front, overlapped off centre.
			if (z > 0) d = groove(d, x - 0.045f - 0.1f * y, 0.012f, 0.008f);
			float r = len(x, z * 1.1f);
			return join(d, Math.min(0.022f - Math.abs(r - 0.11f), 0.055f - Math.abs(y - 0.515f + 0.1f * z)), 0.03f);
		}, (x, y, z, o) -> {
			boolean strap = Math.abs(y - 0.3f - 0.95f * x) < 0.032f, buckle = strap && z > 0.14f && Math.abs(x + 0.02f) < 0.03f;
			o[2] = buckle ? 0.9f : 0.1f;
			o[3] = buckle ? 0.5f : strap ? 0.34f : y > 0.47f ? 0.1f : 0.17f;
		}, -0.29f, -0.08f, -0.2f, 0.29f, 0.6f, 0.2f, 0.016f);
	}

	public static Mesh head() {
		return sculpt((x, y, z) -> {
			float hood = ell(x, y - 0.12f, z + 0.015f, 0.132f, 0.172f, 0.158f);
			hood = join(hood, cap(x, y, z, 0.01f, 0.2f, -0.05f, 0.015f, 0.15f, -0.175f, 0.09f, 0.03f), 0.06f);
			hood = join(hood, cap(x, y, z, 0, 0, -0.02f, 0, -0.08f, -0.005f, 0.112f, 0.132f), 0.06f);
			// Cloth: gathered at the neck, a few long folds running up to the crown.
			hood += 0.007f * (float) Math.sin(y * 34 + x * 13) * Math.max(0, 1 - Math.abs(y + 0.03f) * 6);
			float round = (float) Math.atan2(x, -z);
			hood += 0.005f * (float) Math.sin(round * 4 + 14 * y + 2 * (float) Math.sin(y * 13)) * smooth(0.27f, 0.12f, y) + 0.006f * fbm(x * 17, y * 11, z * 17, 2);
			hood = groove(hood, x - 0.012f, z < 0.05f ? 0.006f : 0, 0.007f);
			float opening = ell(x, y - 0.1f, z - 0.15f, 0.085f, 0.122f, 0.13f);
			float d = Math.min(hood, -opening);
			// Scarf wound over the mouth, goggles above it.
			float face = ell(x, y - 0.1f, z - 0.02f, 0.084f, 0.12f, 0.09f);
			float scarf = ell(x, y - 0.035f, z - 0.03f, 0.098f, 0.07f, 0.1f) + 0.005f * (float) Math.sin(y * 95 + x * 24);
			float ax = Math.abs(x), eye = len(ax - 0.037f, y - 0.132f);
			float rim = Math.min(0.031f - eye, 0.022f - Math.abs(z - 0.1f));
			rim = Math.max(rim, Math.min(0.02f - len(y - 0.132f, z - 0.1f), 0.02f - ax));
			return Math.max(Math.max(d, face), Math.max(scarf, rim) - (eye < 0.022f ? 0.008f : 0));
		}, (x, y, z, o) -> {
			float ax = Math.abs(x), eye = len(ax - 0.037f, y - 0.132f);
			boolean goggles = z > 0.082f && eye < 0.034f;
			o[2] = goggles ? 0.95f : 0;
			o[3] = goggles ? eye < 0.023f ? 0.97f : 0.5f : z > 0.03f && y < 0.1f && y > -0.04f ? 0.14f : 0.1f;
			if (goggles && eye < 0.023f) o[0] = 1;
		}, -0.17f, -0.27f, -0.24f, 0.17f, 0.33f, 0.17f, 0.011f);
	}

	public static Mesh upperArm() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.3f, 0, 0.062f, 0.048f);
			float shell = Math.min(ell(x, y + 0.02f, z, 0.115f, 0.13f, 0.115f), 0.02f - ell(x, y + 0.03f, z, 0.095f, 0.12f, 0.095f));
			shell = Math.min(shell, y + 0.11f);
			d = Math.max(d, shell);
			d = Math.max(d, 0.066f - len(x, z) - Math.max(0, Math.abs(y + 0.2f) - 0.05f));
			return d;
		}, (x, y, z, o) -> { boolean pad = y > -0.12f, wrap = Math.abs(y + 0.2f) < 0.06f; o[2] = pad && x > 0.02f ? 0.85f : 0.1f; o[3] = pad ? 0.42f : wrap ? 0.32f : 0.14f; },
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
			boolean guard = y < -0.05f && y > -0.24f, ring = Math.abs(y + 0.07f) < 0.014f;
			o[2] = ring ? 0.9f : 0.1f;
			o[3] = ring ? 0.5f : guard ? 0.36f : 0.28f;
		}, -0.09f, -0.46f, -0.09f, 0.09f, 0.07f, 0.11f, 0.0115f);
	}

	public static Mesh thigh() {
		return sculpt((x, y, z) -> {
			float d = cap(x, y, z, 0, 0, 0, 0, -0.42f, 0.01f, 0.09f, 0.06f);
			d = Math.max(d, box(x, y + 0.2f, z - 0.065f, 0.055f, 0.13f, 0.03f, 0.025f));
			return Math.max(d, ell(x, y + 0.42f, z - 0.03f, 0.062f, 0.075f, 0.06f));
		}, (x, y, z, o) -> { boolean pad = z > 0.062f || y < -0.36f; o[2] = 0.1f; o[3] = pad ? 0.33f : 0.13f; },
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
			boolean buckle = Math.abs(y + 0.2f) < 0.014f && x > 0.03f;
			o[2] = buckle ? 0.9f : 0.1f;
			o[3] = buckle ? 0.5f : y < -0.08f ? 0.31f : 0.14f;
		}, -0.09f, -0.49f, -0.12f, 0.09f, 0.07f, 0.23f, 0.015f);
	}

	// --- Structures ---

	/** Hangs from the origin, mouth 2.6 m below. Cast by hand: a little lopsided, with a chipped lip. */
	public static Mesh bell() {
		return sculpt((x, y, z) -> {
			float r = len(x, z), h = -y, a = (float) Math.atan2(z, x);
			float t = Math.clamp((h - 0.35f) / 2.25f, 0f, 1f);
			float wall = 0.52f + 0.30f * (float) Math.pow(t, 0.6) + 0.42f * (float) Math.pow(t, 5) + 0.02f * (float) Math.sin(a * 2 + 1);
			float top = h < 0.75f ? 0.3f * (float) Math.pow(Math.max(0, 0.75f - h) / 0.4f, 2) : 0;
			float outer = Math.min(wall - top - r, Math.min(h - 0.35f, 2.6f + 0.02f * (float) Math.sin(a * 3) - h));
			float d = Math.min(outer, r - wall + 0.13f + Math.max(0, 0.75f - h));
			for (float at : new float[] {0.86f, 0.96f, 2.02f, 2.12f}) d += 0.022f * Math.max(0, 1 - Math.abs(h - at) / 0.035f) * (outer > -0.12f ? 1 : 0);
			d = Math.min(d, len(x - 1.12f, h - 2.7f, z - 0.35f) - 0.21f);
			// Loop, and the clapper.
			d = Math.max(d, 0.075f - len(len(x, h - 0.15f) - 0.2f, z));
			d = Math.max(d, cap(x, h, z, 0.03f, 0.8f, 0, 0.05f, 2.35f, 0.02f, 0.035f, 0.05f));
			return Math.max(d, 0.17f - len(x - 0.05f, h - 2.4f, z - 0.02f)) * 0.8f;
		}, (x, y, z, o) -> { o[2] = 0.9f; o[3] = 0.62f; if (len(x, z) < 0.6f && y < -0.9f) o[0] = 0.35f; }, -1.4f, -2.85f, -1.4f, 1.4f, 0.25f, 1.4f, 0.07f);
	}

	/** Four rough trunks leaned together and lashed, 9 m tall, with a beam for the bell. Local +X looks through the opening. */
	public static Mesh frame() {
		float[][] legs = {{2.6f, 2.3f, -0.35f, -0.25f, 0.26f}, {-2.7f, 2.2f, 0.3f, -0.3f, 0.24f}, {2.5f, -2.4f, -0.3f, 0.3f, 0.23f}, {-2.6f, -2.3f, 0.35f, 0.3f, 0.27f}};
		return sculpt((x, y, z) -> {
			float d = -1;
			for (float[] l : legs) {
				float bow = 0.16f * (float) Math.sin(y * 0.35f + l[0]);
				d = Math.max(d, cap(x + bow, y, z, l[0], -1.2f, l[1], l[2], 9.2f, l[3], l[4], l[4] * 0.62f));
			}
			d = Math.max(d, cap(x, y, z, -1.35f, 7.1f, 0.05f, 1.35f, 7.0f, -0.05f, 0.21f, 0.18f));
			// Rope at the top, wound a little unevenly.
			float rope = 0.46f - len(x, z) - Math.max(0, Math.abs(y - 8.35f) - 0.3f);
			d = Math.max(d, rope - 0.03f * (float) Math.sin(y * 42 + x * 3));
			for (int s = -1; s <= 1; s += 2) d = Math.max(d, 0.32f - len(x - s * 0.95f, z) - 3 * Math.max(0, Math.abs(y - 7.05f) - 0.24f));
			return d + 0.05f * fbm(x * 2, y * 0.5f, z * 2, 3);
		}, (x, y, z, o) -> { boolean iron = Math.abs(y - 7.05f) < 0.26f && Math.abs(Math.abs(x) - 0.95f) < 0.33f; o[2] = iron ? 0.8f : 0.1f; o[3] = iron ? 0.45f : 0.15f; },
			-3.2f, -1.4f, -3, 3.2f, 9.5f, 3, 0.105f);
	}

	/** One of twelve blocks of the ring, a 30 degree arc of radius 30 in the YZ plane, centred on +Y. Every joint is broken differently. */
	public static Mesh gateSegment() {
		return sculpt((x, y, z) -> {
			float r = len(y + 30, z) - 30, a = (float) Math.atan2(z, y + 30);
			float along = 0.244f - Math.abs(a) - 0.014f * n3(x * 0.7f, r * 0.7f, a > 0 ? 5 : 9);
			float d = Math.min(box(x, r, 0, 2.3f, 2.2f, 1, 0.25f), along * 26);
			d = Math.min(d, 3.4f - Math.abs(r) * 0.7f - Math.abs(x) * 0.8f);
			// Courses of cut stone, a carved band nearly worn away.
			d -= 0.10f * Math.max(0, 1 - Math.abs((float) Math.sin(a * 39)) * 7);
			d -= 0.13f * Math.max(0, 1 - Math.abs(Math.abs(r - 0.2f) - 0.75f) / 0.16f);
			return d + 0.5f * Math.min(0, fbm(x * 0.35f, y * 0.35f, z * 0.35f, 3) - 0.05f) * 2.2f + 0.1f * fbm(x * 1.4f, y * 1.4f, z * 1.4f, 2);
		}, (x, y, z, o) -> {}, -2.6f, -3.6f, -8, 2.6f, 2.8f, 8, 0.25f);
	}

	// --- Animals. Metal marks horn, inner light marks thin skin. ---

	private static final float[] PLATES = {0.9f, 3.1f, 5.6f, 7.7f, 10.6f};

	/** Upper leg along -Y, 10 long, radius about 1, knuckle at the top. Plated in front, sinew behind. */
	public static Mesh thighOf(float cell) {
		return sculpt((x, y, z) -> {
			float h = -y, t = h / 10, r = 0.5f - 0.12f * t;
			float d = Math.min(r - len(x, z + 0.1f), Math.min(h + 0.4f, 10.3f - h));
			d = join(d, 1.05f - len(x, y * 0.8f, z), 0.3f);
			for (int i = 0; i < 4; i++) {
				// Each plate flares out over the next one.
				float in = (h - PLATES[i]) / (PLATES[i + 1] - PLATES[i]);
				float flare = 0.62f - 0.1f * t + 0.3f * in * in;
				float plate = Math.min(flare - len(x * 0.95f, z - 0.12f), Math.min(h - PLATES[i] + 0.35f, PLATES[i + 1] - h - 0.25f * Math.abs(x)));
				d = Math.max(d, Math.min(plate, z + 0.32f));
				if (i > 0) d = Math.max(d, cap(x, y, z, 0.1f, -PLATES[i] + 0.7f, 0.55f, 0.16f * (i % 2 * 2 - 1), -PLATES[i] - 0.1f, 1.25f - 0.08f * i, 0.17f, 0.03f));
			}
			d = Math.max(d, 0.15f - len(x - 0.24f, z + 0.62f) - Math.max(0, Math.abs(y + 5) - 4.2f));
			d = Math.max(d, 0.12f - len(x + 0.22f, z + 0.58f) - Math.max(0, Math.abs(y + 5) - 4.4f));
			return d + 0.05f * fbm(x * 2.2f, y * 0.9f, z * 2.2f, 3);
		}, Models::shin, -1.4f, -10.6f, -1.4f, 1.4f, 1.4f, 1.5f, cell);
	}

	/** Lower leg, running out into a point with two short claws beside it. */
	public static Mesh shinOf(float cell) {
		return sculpt((x, y, z) -> {
			float h = -y, t = h / 10, r = 0.66f - 0.42f * t + 0.12f * (float) Math.exp(-(h - 2.4f) * (h - 2.4f));
			float d = Math.min(r - len(x, z * 0.8f), Math.min(h + 0.4f, 10.2f - h));
			d = join(d, 0.98f - len(x, y * 0.85f, z), 0.35f);
			// A blade down the front, notched where it has been broken.
			float notch = 0.22f * Math.max(0, 1 - Math.abs(h - 4.3f) * 2.4f) + 0.15f * Math.max(0, 1 - Math.abs(h - 6.6f) * 3);
			float blade = Math.min(0.17f - 0.1f * (z - 0.4f) - Math.abs(x), Math.min(0.98f - 0.5f * t - notch - z, Math.min(h - 0.9f, 9 - h)));
			d = join(d, Math.min(blade, z), 0.12f);
			for (int i = 0; i < 3; i++) d = Math.max(d, Math.min(r + 0.11f - len(x, z * 0.8f), 0.12f - Math.abs(h - 2.6f - i * 2.1f - 0.3f * z)));
			d = join(d, cap(x, y, z, 0, -8.7f, 0, 0.75f, -10, 0.45f, 0.25f, 0.06f), 0.1f);
			d = join(d, cap(x, y, z, 0, -8.9f, 0, -0.7f, -10, 0.3f, 0.24f, 0.06f), 0.1f);
			d = join(d, cap(x, y, z, 0, -8.6f, -0.1f, 0, -9.9f, -0.75f, 0.22f, 0.06f), 0.1f);
			return d + 0.045f * fbm(x * 2.4f, y * 0.8f, z * 2.4f, 3);
		}, Models::shin, -1.4f, -10.6f, -1.4f, 1.4f, 1.4f, 1.5f, cell);
	}

	private static void shin(float x, float y, float z, float[] o) {
		boolean horn = z > 0.42f || y < -8.8f || y > -0.6f && z > 0;
		o[2] = horn ? 0.85f : 0.1f;
		o[3] = horn ? 0.46f : 0.24f;
	}

	/** The great walker. +Z is the head. Its belly is one stretched sac. */
	public static Mesh walker() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x), spine = 0.35f * (float) Math.sin(z * 0.2f);
			float d = ell(x, y - spine, z + 1, 4.4f, 3.2f, 10.5f);
			d = join(d, ell(x, y + 1.6f, z - 9.2f, 2.0f, 1.7f, 4.2f), 1.6f);
			d = join(d, cap(ax, y, z, 0.9f, -2.2f, 12, 0.35f, -4.6f, 14.2f, 0.7f, 0.25f), 0.5f);
			d = join(d, cap(x, y, z, 0, 0.8f, -9, 0.4f, -1.5f, -15, 1.7f, 0.3f), 1.5f);
			// Overlapping back plates, each a different size, one missing.
			for (int i = 0; i < 7; i++) {
				if (i == 4) continue;
				float at = 6.5f - i * 2.5f, w = 4.6f - 0.35f * Math.abs(i - 2.4f) * Math.abs(i - 2.4f) * 0.5f + 0.4f * rand(i, 4, 2), lift = 3.1f - 0.12f * Math.abs(at + 1);
				float plate = ell(x - 0.4f * (rand(i, 9, 1) - 0.5f), y - lift * 0.62f - spine, (z - at) * 1.0f + 0.35f * (y - 2), w, 2.4f, 1.75f);
				d = Math.max(d, Math.min(plate, y - 0.6f + 0.06f * ax * ax));
				d = Math.max(d, cap(x, y, z, 0, lift + 0.7f, at - 0.4f, 0.3f * (rand(i, 2, 2) - 0.5f), lift + 1.7f + 1.1f * rand(i, 3, 3), at - 1.7f, 0.5f, 0.1f));
			}
			// Ribs showing through the flanks, and a collar of horn round each leg.
			float flank = smooth(1.2f, 0.2f, y) * smooth(-3.2f, -2, y);
			d += 0.16f * flank * Math.max(0, (float) Math.sin(z * 2.5f + 0.5f * y)) - 0.05f * flank;
			for (int i = -1; i <= 1; i++) {
				float sx = ax - 3.5f, sy = y + 0.35f, sz = z - i * 5.6f + 0.5f, r = len(sy, sz);
				d = join(d, 1.35f - len(sx, sy, sz), 0.5f);
				d = Math.max(d, Math.min(0.28f - Math.abs(r - 1.35f), 0.75f - Math.abs(sx - 0.1f)));
			}
			d = join(d, ell(x, y + 2.5f, z + 1.5f, 2.9f, 2.4f, 4.6f), 0.7f);
			return d + 0.22f * fbm(x * 0.5f, y * 0.5f, z * 0.5f, 3) + 0.05f * fbm(x * 2, y * 2, z * 2, 2);
		}, (x, y, z, o) -> {
			boolean plate = y > 1.3f, sac = len(x / 2.8f, (y + 2.9f) / 2.1f, (z + 1.5f) / 4.4f) < 1.08f && y < -2.2f;
			o[1] = sac ? smooth(-2.2f, -3.4f, y) : 0;
			float collar = 9;
			for (int i = -1; i <= 1; i++) collar = Math.min(collar, Math.abs(len(y + 0.35f, z - i * 5.6f + 0.5f) - 1.35f));
			plate |= Math.abs(x) > 3.1f && collar < 0.4f;
			o[2] = plate || z > 12.4f ? 0.85f : 0.1f;
			o[3] = sac ? 0.75f : plate ? 0.4f : 0.22f;
		}, -5.4f, -5.4f, -15.6f, 5.4f, 7, 15, 0.34f);
	}

	private static final float[] CORDS = {0.2f, 1.35f, 2.9f, 3.9f, 5.3f};

	private static float cords(float x, float y, float z) {
		float a = (float) Math.atan2(z, x) + 0.35f * (float) Math.sin(y * 2.3f), near = 9, rh = len(x, z);
		for (float c : CORDS) {
			float da = Math.abs((float) Math.IEEEremainder(a - c, 6.2831853));
			near = Math.min(near, da);
		}
		float k = len(x / 0.62f, y / 0.85f, z / 0.6f);
		return 0.05f + 0.05f * Math.abs(y) - len(Math.min(near, 1.5f) * rh, (k - 1.01f) * 0.6f);
	}

	/** Blister of resin, about a metre across, tied down by cords of hide. */
	public static Mesh sac() {
		return sculpt((x, y, z) -> {
			float d = join(ell(x, y, z, 0.62f, 0.85f, 0.6f), ell(x - 0.38f, y + 0.36f, z - 0.24f, 0.34f, 0.4f, 0.34f), 0.08f);
			d = join(d, ell(x + 0.36f, y - 0.2f, z - 0.32f, 0.26f, 0.3f, 0.25f), 0.06f);
			d = join(d, ell(x + 0.1f, y + 0.5f, z + 0.42f, 0.24f, 0.27f, 0.22f), 0.06f);
			d += 0.05f * fbm(x * 3, y * 3, z * 3, 3);
			d = join(d, cords(x, y, z), 0.05f);
			return Math.max(d, Math.max(ell(x, y - 0.82f, z, 0.3f, 0.24f, 0.3f), ell(x, y + 0.84f, z, 0.26f, 0.22f, 0.26f)));
		}, (x, y, z, o) -> {
			float hide = Math.max(smooth(-0.05f, 0.03f, cords(x, y, z)), smooth(0.62f, 0.76f, Math.abs(y)));
			o[1] = 1 - hide;
			o[3] = lerp(0.82f, 0.3f, hide);
		}, -0.85f, -1.1f, -0.8f, 0.85f, 1.1f, 0.8f, 0.058f);
	}

	/** Waist-high, six legs, all mouth. */
	public static Mesh crawler() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x);
			float d = join(ell(x, y, z + 0.12f, 0.3f, 0.2f, 0.42f), ell(x, y - 0.02f, z - 0.36f, 0.2f, 0.15f, 0.22f), 0.08f);
			for (int i = 0; i < 4; i++) d = Math.max(d, Math.min(ell(x, y - 0.06f, z + 0.42f - i * 0.21f - 0.25f * y, 0.33f - 0.035f * i, 0.21f, 0.15f), y - 0.02f));
			d = join(d, cap(ax, y, z, 0.13f, -0.05f, 0.48f, 0.045f, -0.13f, 0.72f, 0.05f, 0.014f), 0.02f);
			d = join(d, cap(x, y, z, 0.02f, 0.16f, -0.1f, 0.05f, 0.36f, -0.28f, 0.05f, 0.012f), 0.03f);
			return d + 0.012f * fbm(x * 9, y * 9, z * 9, 2);
		}, (x, y, z, o) -> {
			float ax = Math.abs(x);
			o[1] = len(ax - 0.1f, y - 0.05f, z - 0.52f) < 0.045f ? 1 : 0;
			o[2] = y > 0.05f || z > 0.56f ? 0.85f : 0.1f;
			o[3] = o[2] > 0.5f ? 0.5f : 0.3f;
		}, -0.38f, -0.26f, -0.62f, 0.38f, 0.42f, 0.78f, 0.032f);
	}

	/** A bag on stilts that spits what it eats. +Z faces its target, the neck points up and forward. */
	/** Something like a worm with a drill for a face: three hooked plates around a throat, ringed armour behind. Stands along +Y. */
	public static Mesh delver() {
		return sculpt((x, y, z) -> {
			float bend = 0.18f * (float) Math.sin(y * 1.1f + 0.6f), r = len(x, z - bend), a = (float) Math.atan2(x, z - bend);
			float ring = (y * 2.4f + 40) % 1, body = 0.62f - 0.05f * Math.abs(y) + 0.13f * ring * ring;
			float d = Math.min(body - r, Math.min(y + 2.1f, 0.75f - y));
			d = Math.min(d, r - 0.42f * smooth(0.0f, 0.75f, y)); // the throat
			for (int i = 0; i < 3; i++) {
				float t = i * 2.0944f, sx = (float) Math.sin(t), sz = (float) Math.cos(t);
				d = join(d, cap(x, y, z - bend, sx * 0.52f, 0.45f, sz * 0.52f, sx * 0.86f, 1.15f, sz * 0.86f, 0.24f, 0.17f), 0.08f);
				d = join(d, cap(x, y, z - bend, sx * 0.86f, 1.15f, sz * 0.86f, sx * 0.22f, 1.78f, sz * 0.22f, 0.17f, 0.02f), 0.05f);
			}
			for (int i = 0; i < 6; i++) { // hooks that push it along
				float t = i * 1.047f + 0.5f, sx = (float) Math.sin(t), sz = (float) Math.cos(t), h = -0.2f - 0.55f * (i % 2);
				d = join(d, cap(x, y, z - bend, sx * 0.5f, h, sz * 0.5f, sx * 0.98f, h - 0.32f, sz * 0.98f, 0.09f, 0.01f), 0.03f);
			}
			return d + 0.03f * fbm(x * 5, y * 5, z * 5, 3) - 0.02f * Math.max(0, (float) Math.sin(a * 9)) * smooth(0.5f, -0.3f, y);
		}, (x, y, z, o) -> {
			float r = len(x, z);
			o[1] = smooth(0.42f, 0.2f, r) * smooth(-0.1f, 0.5f, y);
			o[2] = y > 0.8f || r > 0.6f ? 0.85f : 0.1f;
			o[3] = 0.42f;
		}, -1.15f, -2.2f, -1.15f, 1.15f, 1.9f, 1.25f, 0.055f);
	}

	public static Mesh lobber() {
		return sculpt((x, y, z) -> {
			float d = join(ell(x, y, z + 0.1f, 0.42f, 0.5f, 0.46f), cap(x, y, z, 0.02f, 0.3f, 0.1f, 0, 0.92f, 0.42f, 0.25f, 0.17f), 0.12f);
			d = Math.min(d, len(x, y - 1.0f, z - 0.47f) - 0.155f);
			d = Math.max(d, 0.045f - Math.abs(len(x, (y - 0.92f) * 0.9f + (z - 0.42f) * 0.45f) - 0.19f) - Math.abs((y - 0.92f) * 0.8f + (z - 0.42f) * 0.6f) * 0.8f);
			for (int i = 0; i < 5; i++) d = Math.max(d, cap(x, y, z, 0.05f * (i % 2 * 2 - 1), 0.42f - i * 0.2f, -0.45f + 0.03f * i, 0.09f * (i % 2 * 2 - 1), 0.62f - i * 0.21f, -0.72f, 0.05f, 0.01f));
			return d + 0.03f * fbm(x * 5, y * 5, z * 5, 3);
		}, (x, y, z, o) -> { o[1] = smooth(0.15f, -0.4f, y) * smooth(-0.3f, 0.2f, z) * 0.8f; o[2] = z < -0.5f || y > 0.88f ? 0.8f : 0.1f; o[3] = 0.45f; },
			-0.55f, -0.6f, -0.8f, 0.55f, 1.15f, 0.7f, 0.045f);
	}

	/** Shoulder-high and armoured in front. The back end is soft. */
	public static Mesh shellback() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x);
			float d = ell(x, y, z + 0.25f, 0.72f, 0.55f, 0.95f);
			float shield = Math.min(ell(x, y + 0.15f, z - 0.35f, 1.12f, 1.05f, 0.95f), -ell(x, y + 0.2f, z - 0.1f, 0.98f, 0.9f, 0.92f));
			shield = groove(shield, x + 0.06f * (float) Math.sin(y * 7), 0.05f, 0.05f);
			shield = groove(shield, y - 0.32f - 0.25f * ax, 0.04f, 0.04f);
			d = Math.max(d, Math.min(shield, z + 0.35f));
			for (int i = -1; i <= 1; i++) d = Math.max(d, cap(x, y, z, i * 0.42f, 0.45f - 0.12f * Math.abs(i), 0.98f, i * 0.52f + 0.03f, 0.62f - 0.1f * Math.abs(i), 1.5f - 0.2f * Math.abs(i), 0.12f, 0.02f));
			d = join(d, ell(x, y + 0.02f, z + 1.05f, 0.5f, 0.46f, 0.4f), 0.1f);
			return d + 0.025f * fbm(x * 4, y * 4, z * 4, 3);
		}, (x, y, z, o) -> {
			boolean rear = z < -0.72f, horn = z > -0.3f && len(x / 0.8f, y / 0.62f, (z + 0.2f)) > 0.93f;
			o[1] = rear ? smooth(-0.72f, -1.1f, z) : 0;
			o[2] = horn ? 0.9f : 0.1f;
			o[3] = rear ? 0.7f : horn ? 0.5f : 0.25f;
		}, -1.2f, -1.2f, -1.55f, 1.2f, 1.05f, 1.6f, 0.075f);
	}

	/** Mostly mouth and tail; the wings are hung on it afterwards. */
	public static Mesh kite() {
		return sculpt((x, y, z) -> {
			float ax = Math.abs(x);
			float d = join(ell(x, y, z - 0.1f, 0.34f, 0.2f, 0.55f), cap(x, y, z, 0, 0.02f, -0.3f, 0, 0.12f, -1.5f, 0.15f, 0.02f), 0.1f);
			// The jaw hangs open.
			d = join(d, cap(ax, y, z, 0.12f, -0.06f, 0.5f, 0.06f, -0.02f, 0.98f, 0.09f, 0.03f), 0.03f);
			d = join(d, cap(x, y, z, 0, -0.16f, 0.35f, 0, -0.34f, 0.82f, 0.1f, 0.03f), 0.04f);
			d = Math.max(d, Math.min(ell(ax, y - 0.06f, z - 0.05f, 0.5f, 0.12f, 0.4f), y + 0.02f));
			for (int i = 0; i < 4; i++) d = join(d, cap(x, y, z, 0, 0.12f, 0.2f - i * 0.28f, 0, 0.33f - 0.05f * i, 0.02f - i * 0.3f, 0.04f, 0.01f), 0.02f);
			return d + 0.012f * fbm(x * 9, y * 9, z * 9, 2);
		}, (x, y, z, o) -> {
			float ax = Math.abs(x);
			o[1] = Math.max(len(ax - 0.17f, y - 0.07f, z - 0.5f) < 0.05f ? 1 : 0, smooth(0.16f, 0.02f, len(x, y + 0.1f, z - 0.52f)));
			o[2] = y > 0.1f ? 0.8f : 0.1f;
			o[3] = 0.4f;
		}, -0.55f, -0.42f, -1.55f, 0.55f, 0.42f, 1.05f, 0.042f);
	}

	/** Flat and jointed at the origin: half a bird, wing along +X, nose +Z. */
	public static Mesh wing() {
		Mesh m = new Mesh(8, 24);
		float[][] p = {{0, 0, 0.35f}, {0, 0, -0.42f}, {0.55f, 0.05f, 0.18f}, {0.5f, 0.05f, -0.16f}, {1.15f, -0.02f, -0.2f}};
		for (float[] v : p) {
			int n = m.vert(v[0], v[1], v[2]);
			m.normal(n, 0, 1, 0);
			m.data(n, 1, 0, 0, 0.1f);
		}
		int[] t = {0, 1, 2, 2, 1, 3, 2, 3, 4};
		for (int i = 0; i < t.length; i += 3) {
			m.tri(t[i], t[i + 1], t[i + 2]);
			m.tri(t[i], t[i + 2], t[i + 1]);
		}
		return m;
	}
}
