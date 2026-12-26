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
