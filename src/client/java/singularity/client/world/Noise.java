package singularity.client.world;

/** Gradient noise, stable across machines so every player bakes the same canyon. */
public final class Noise {
	private Noise() {}

	private static int hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1440662683;
		h = (h ^ (h >>> 13)) * 1274126177;
		return h ^ (h >>> 16);
	}

	/** 0..1 */
	public static float rand(int x, int y, int z) {
		return (hash(x, y, z) & 0xFFFFFF) / 16777216f;
	}

	private static float grad(int h, float x, float y, float z) {
		return switch (h & 15) {
			case 0, 12 -> x + y;
			case 1, 13 -> -x + y;
			case 2 -> x - y;
			case 3 -> -x - y;
			case 4 -> x + z;
			case 5 -> -x + z;
			case 6 -> x - z;
			case 7 -> -x - z;
			case 8 -> y + z;
			case 9, 14 -> -y + z;
			case 10 -> y - z;
			default -> -y - z;
		};
	}

	private static float fade(float t) {
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	/** roughly -1..1 */
	public static float n3(float x, float y, float z) {
		int ix = floor(x), iy = floor(y), iz = floor(z);
		float fx = x - ix, fy = y - iy, fz = z - iz;
		float u = fade(fx), v = fade(fy), w = fade(fz);
		return mix(
			mix(mix(grad(hash(ix, iy, iz), fx, fy, fz), grad(hash(ix + 1, iy, iz), fx - 1, fy, fz), u),
				mix(grad(hash(ix, iy + 1, iz), fx, fy - 1, fz), grad(hash(ix + 1, iy + 1, iz), fx - 1, fy - 1, fz), u), v),
			mix(mix(grad(hash(ix, iy, iz + 1), fx, fy, fz - 1), grad(hash(ix + 1, iy, iz + 1), fx - 1, fy, fz - 1), u),
				mix(grad(hash(ix, iy + 1, iz + 1), fx, fy - 1, fz - 1), grad(hash(ix + 1, iy + 1, iz + 1), fx - 1, fy - 1, fz - 1), u), v), w);
	}

	public static float fbm(float x, float y, float z, int octaves) {
		float sum = 0, amp = 0.5f;
		for (int i = 0; i < octaves; i++) {
			sum += amp * n3(x, y, z);
			amp *= 0.5f;
			x = x * 2.03f + 17.1f;
			y = y * 2.03f + 3.7f;
			z = z * 2.03f - 9.2f;
		}
		return sum;
	}

	/** 0..1, sharp crests */
	public static float ridged(float x, float y, float z, int octaves) {
		float sum = 0, amp = 0.5f, prev = 1;
		for (int i = 0; i < octaves; i++) {
			float n = 1 - Math.abs(n3(x, y, z));
			n *= n;
			sum += n * amp * prev;
			prev = n;
			amp *= 0.5f;
			x = x * 2.07f + 31.3f;
			y *= 2.07f;
			z = z * 2.07f - 11.8f;
		}
		return sum;
	}

	public static int floor(float v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}

	public static float smooth(float a, float b, float x) {
		float t = Math.clamp((x - a) / (b - a), 0f, 1f);
		return t * t * (3 - 2 * t);
	}

	public static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
