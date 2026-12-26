package singularity.client.world;

/** Naive surface nets: a smooth mesh from a density grid, one vertex per surface cell. */
public final class SurfaceNets {
	private SurfaceNets() {}

	public interface Field {
		float at(int i, int j, int k);
	}

	public static Mesh build(Field f, int i0, int i1, int nj, int k0, int k1, float x0, float y0, float z0, float cell) {
		int ni = i1 - i0, nk = k1 - k0;
		int[] vertexOf = new int[ni * nj * nk];
		java.util.Arrays.fill(vertexOf, -1);
		Mesh m = new Mesh(4096, 16384);
		float[] c = new float[8];
		for (int i = 0; i < ni - 1; i++) {
			for (int k = 0; k < nk - 1; k++) {
				for (int j = 0; j < nj - 1; j++) {
					int mask = 0;
					for (int n = 0; n < 8; n++) {
						c[n] = f.at(i0 + i + (n & 1), j + (n >> 1 & 1), k0 + k + (n >> 2 & 1));
						if (c[n] > 0) mask |= 1 << n;
					}
					if (mask == 0 || mask == 255) continue;
					float sx = 0, sy = 0, sz = 0;
					int count = 0;
					for (int a = 0; a < 8; a++) {
						for (int axis = 1; axis < 8; axis <<= 1) {
							int b = a | axis;
							if (b == a || (mask >> a & 1) == (mask >> b & 1)) continue;
							float t = c[a] / (c[a] - c[b]);
							sx += (a & 1) + (axis == 1 ? t : 0);
							sy += (a >> 1 & 1) + (axis == 2 ? t : 0);
							sz += (a >> 2 & 1) + (axis == 4 ? t : 0);
							count++;
						}
					}
					vertexOf[(i * nk + k) * nj + j] = m.vert(
						x0 + (i0 + i + sx / count) * cell, y0 + (j + sy / count) * cell, z0 + (k0 + k + sz / count) * cell);
				}
			}
		}
		int di = nk * nj, dk = nj;
		for (int i = 1; i < ni - 1; i++) {
			for (int k = 1; k < nk - 1; k++) {
				for (int j = 1; j < nj - 1; j++) {
					boolean s = f.at(i0 + i, j, k0 + k) > 0;
					int v = (i * nk + k) * nj + j;
					if (s != f.at(i0 + i + 1, j, k0 + k) > 0) quad(m, vertexOf, v - 1 - dk, v - dk, v, v - 1, s);
					if (s != f.at(i0 + i, j + 1, k0 + k) > 0) quad(m, vertexOf, v - di - dk, v - di, v, v - dk, s);
					if (s != f.at(i0 + i, j, k0 + k + 1) > 0) quad(m, vertexOf, v - di - 1, v - 1, v, v - di, s);
				}
			}
		}
		return m;
	}

	private static void quad(Mesh m, int[] map, int a, int b, int c, int d, boolean flip) {
		int va = map[a], vb = map[b], vc = map[c], vd = map[d];
		if (va < 0 || vb < 0 || vc < 0 || vd < 0) return;
		if (flip) {
			m.tri(va, vb, vc);
			m.tri(va, vc, vd);
		} else {
			m.tri(va, vc, vb);
			m.tri(va, vd, vc);
		}
	}
}
