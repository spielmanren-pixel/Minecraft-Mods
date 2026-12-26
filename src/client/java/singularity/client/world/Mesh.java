package singularity.client.world;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** CPU side mesh: position, normal, and four bytes of baked data whose meaning depends on the shader. */
public final class Mesh {
	public static final int STRIDE = 20;
	public float[] pos;
	public float[] nrm;
	public byte[] data;
	public int[] idx;
	public int verts, indices;

	public Mesh(int v, int i) {
		pos = new float[v * 3];
		nrm = new float[v * 3];
		data = new byte[v * 4];
		idx = new int[i];
	}

	public int vert(float x, float y, float z) {
		if (verts * 3 == pos.length) {
			int n = Math.max(64, verts * 2);
			pos = java.util.Arrays.copyOf(pos, n * 3);
			nrm = java.util.Arrays.copyOf(nrm, n * 3);
			data = java.util.Arrays.copyOf(data, n * 4);
		}
		pos[verts * 3] = x;
		pos[verts * 3 + 1] = y;
		pos[verts * 3 + 2] = z;
		return verts++;
	}

	public void normal(int v, float x, float y, float z) {
		float l = (float) Math.sqrt(x * x + y * y + z * z) + 1e-9f;
		nrm[v * 3] = x / l;
		nrm[v * 3 + 1] = y / l;
		nrm[v * 3 + 2] = z / l;
	}

	public void data(int v, float a, float b, float c, float d) {
		data[v * 4] = unorm(a);
		data[v * 4 + 1] = unorm(b);
		data[v * 4 + 2] = unorm(c);
		data[v * 4 + 3] = unorm(d);
	}

	private static byte unorm(float v) {
		return (byte) Math.round(Math.clamp(v, 0f, 1f) * 255);
	}

	public void tri(int a, int b, int c) {
		if (indices + 3 > idx.length) idx = java.util.Arrays.copyOf(idx, Math.max(256, idx.length * 2));
		idx[indices++] = a;
		idx[indices++] = b;
		idx[indices++] = c;
	}

	public void append(Mesh m) {
		int base = verts;
		for (int i = 0; i < m.verts; i++) {
			int v = vert(m.pos[i * 3], m.pos[i * 3 + 1], m.pos[i * 3 + 2]);
			System.arraycopy(m.nrm, i * 3, nrm, v * 3, 3);
			System.arraycopy(m.data, i * 4, data, v * 4, 4);
		}
		for (int i = 0; i + 2 < m.indices; i += 3) tri(base + m.idx[i], base + m.idx[i + 1], base + m.idx[i + 2]);
	}

	/** Average length of a triangle side. */
	public float edge() {
		double sum = 0;
		for (int i = 0; i < indices; i += 3) {
			int a = idx[i] * 3, b = idx[i + 1] * 3;
			sum += Math.sqrt((pos[a] - pos[b]) * (pos[a] - pos[b]) + (pos[a + 1] - pos[b + 1]) * (pos[a + 1] - pos[b + 1]) + (pos[a + 2] - pos[b + 2]) * (pos[a + 2] - pos[b + 2]));
		}
		return (float) (sum / Math.max(1, indices / 3));
	}

	/** Distance from the origin to the furthest vertex. */
	public float reach() {
		float r = 0;
		for (int v = 0; v < verts; v++) r = Math.max(r, pos[v * 3] * pos[v * 3] + pos[v * 3 + 1] * pos[v * 3 + 1] + pos[v * 3 + 2] * pos[v * 3 + 2]);
		return (float) Math.sqrt(r);
	}

	/** A coarser copy: vertices in the same cell are merged. Open edges stay put, so tiles still meet. */
	public Mesh simplify(float cell) {
		java.util.HashMap<Long, Integer> sides = new java.util.HashMap<>();
		for (int i = 0; i < indices; i += 3)
			for (int e = 0; e < 3; e++) {
				long a = idx[i + e], b = idx[i + (e + 1) % 3];
				sides.merge(Math.min(a, b) << 32 | Math.max(a, b), 1, Integer::sum);
			}
		boolean[] fixed = new boolean[verts];
		sides.forEach((k, n) -> {
			if (n == 1) fixed[(int) (k >> 32)] = fixed[(int) (long) k] = true;
		});
		java.util.HashMap<Long, Integer> cells = new java.util.HashMap<>();
		int[] to = new int[verts];
		float[] sum = new float[verts * 11];
		int n = 0;
		for (int v = 0; v < verts; v++) {
			long key = fixed[v] ? -1L - v : (long) Math.floor(pos[v * 3] / cell) + 0x80000 << 42 | (long) Math.floor(pos[v * 3 + 1] / cell) + 0x80000 << 21 | (long) Math.floor(pos[v * 3 + 2] / cell) + 0x80000;
			// Two sides of a thin part must not collapse into one.
			if (!fixed[v]) key = key * 8 + (nrm[v * 3] > 0 ? 1 : 0) + (nrm[v * 3 + 1] > 0 ? 2 : 0) + (nrm[v * 3 + 2] > 0 ? 4 : 0) & Long.MAX_VALUE;
			Integer c = cells.putIfAbsent(key, n);
			to[v] = c == null ? n++ : c;
			int o = to[v] * 11;
			for (int i = 0; i < 3; i++) {
				sum[o + i] += pos[v * 3 + i];
				sum[o + 3 + i] += nrm[v * 3 + i];
			}
			for (int i = 0; i < 4; i++) sum[o + 6 + i] += (data[v * 4 + i] & 255) / 255f;
			sum[o + 10]++;
		}
		Mesh m = new Mesh(n, indices);
		for (int v = 0; v < n; v++) {
			int o = v * 11;
			float w = 1 / sum[o + 10];
			m.vert(sum[o] * w, sum[o + 1] * w, sum[o + 2] * w);
			m.normal(v, sum[o + 3], sum[o + 4], sum[o + 5]);
			m.data(v, sum[o + 6] * w, sum[o + 7] * w, sum[o + 8] * w, sum[o + 9] * w);
		}
		for (int i = 0; i < indices; i += 3) {
			int a = to[idx[i]], b = to[idx[i + 1]], c = to[idx[i + 2]];
			if (a != b && b != c && a != c) m.tri(a, b, c);
		}
		return m;
	}

	/** Area weighted normals from the triangles. */
	public void computeNormals() {
		java.util.Arrays.fill(nrm, 0);
		for (int i = 0; i < indices; i += 3) {
			int a = idx[i] * 3, b = idx[i + 1] * 3, c = idx[i + 2] * 3;
			float ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
			float vx = pos[c] - pos[a], vy = pos[c + 1] - pos[a + 1], vz = pos[c + 2] - pos[a + 2];
			float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
			for (int v : new int[] {a, b, c}) {
				nrm[v] += nx;
				nrm[v + 1] += ny;
				nrm[v + 2] += nz;
			}
		}
		for (int v = 0; v < verts; v++) normal(v, nrm[v * 3], nrm[v * 3 + 1], nrm[v * 3 + 2]);
	}

	public ByteBuffer vertexBytes() {
		ByteBuffer b = ByteBuffer.allocateDirect(Math.max(1, verts) * STRIDE).order(ByteOrder.nativeOrder());
		for (int v = 0; v < verts; v++) {
			b.putFloat(pos[v * 3]).putFloat(pos[v * 3 + 1]).putFloat(pos[v * 3 + 2]);
			for (int c = 0; c < 3; c++) b.put((byte) Math.round(Math.clamp(nrm[v * 3 + c], -1f, 1f) * 127));
			b.put((byte) 0);
			b.put(data, v * 4, 4);
		}
		return b.flip();
	}

	public ByteBuffer indexBytes() {
		ByteBuffer b = ByteBuffer.allocateDirect(Math.max(1, indices) * 4).order(ByteOrder.nativeOrder());
		for (int i = 0; i < indices; i++) b.putInt(idx[i]);
		return b.flip();
	}
}
