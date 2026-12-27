package bellbreaker.client.world;

import static bellbreaker.world.Noise.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.joml.Vector3f;
import bellbreaker.world.Canyon;

/** Everything computed once before the experience can start. Built off the render thread. */
public final class Baked {
	/** A mesh with bounds, so tiles behind the camera are skipped. */
	public record Tile(Mesh mesh, Mesh coarse, float x, float y, float z, float radius) {}
	public record Rock(float x, float y, float z, float scale, int variant, float yaw, float ao, float sun) {}
	/** Floats per tuft: x y z scale, yaw ao sun dry. */
	public record Grass(float[] data, int count, float x, float y, float z, float radius) {}

	private static CompletableFuture<Baked> future;
	public static volatile float progress;

	public final Canyon canyon;
	public final List<Tile> terrain = new ArrayList<>();
	public final Mesh far, water;
	public final Mesh[] boulders = new Mesh[6];
	/** Lighter copies of the models, named like the original plus ~1 and ~2. */
	public final Map<String, Mesh> coarse = new java.util.concurrent.ConcurrentHashMap<>();
	public final Map<String, Mesh> models;
	public final List<Rock> rocks = new ArrayList<>();
	public final List<Grass> grass = new ArrayList<>(), pebbles = new ArrayList<>();
	/** Foot of each bell's frame. */
	public final Vector3f[] bells = new Vector3f[Canyon.BELLS.length];

	public static synchronized CompletableFuture<Baked> start() {
		if (future == null) {
			future = new CompletableFuture<>();
			Thread t = new Thread(() -> {
				try {
					future.complete(new Baked());
				} catch (Throwable e) {
					future.completeExceptionally(e);
				}
			}, "Bellbreaker world bake");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY + 1);
			t.start();
		}
		return future;
	}

	private Baked() {
		canyon = Canyon.get();
		progress = 0.3f;
		int span = 48;
		List<int[]> tiles = new ArrayList<>();
		for (int i = 0; i < Canyon.NX - 1; i += span)
			for (int k = 0; k < Canyon.NZ - 1; k += 56) tiles.add(new int[] {i, k});
		IntStream.range(0, tiles.size()).parallel().mapToObj(n -> {
			int[] t = tiles.get(n);
			return tile(t[0], Math.min(t[0] + span + 2, Canyon.NX), t[1], Math.min(t[1] + 58, Canyon.NZ));
		}).toList().forEach(t -> { if (t.mesh.indices > 0) terrain.add(t); });
		progress = 0.7f;
		far = farTerrain();
		water = waterMesh();
		IntStream.range(0, boulders.length).parallel().forEach(i -> boulders[i] = Models.boulder(i));
		Map<String, java.util.function.Supplier<Mesh>> makers = Map.ofEntries(
			Map.entry("pelvis", Models::pelvis), Map.entry("torso", Models::torso), Map.entry("head", Models::head),
			Map.entry("upperArm", Models::upperArm), Map.entry("forearm", Models::forearm), Map.entry("thigh", Models::thigh),
			Map.entry("shin", Models::shin), Map.entry("bell", Models::bell), Map.entry("frame", Models::frame), Map.entry("rock/gate", Models::gateSegment),
			Map.entry("strider", Models::walker), Map.entry("striderThigh", () -> Models.thighOf(0.17f)), Map.entry("striderShin", () -> Models.shinOf(0.15f)), Map.entry("striderSac", Models::sac), Map.entry("thigh2", () -> Models.thighOf(0.36f)), Map.entry("shin2", () -> Models.shinOf(0.3f)),
			Map.entry("crawler", Models::crawler), Map.entry("lobber", Models::lobber), Map.entry("shellback", Models::shellback), Map.entry("wing", Models::wing), Map.entry("kite", Models::kite), Map.entry("blister", Models::sac), Map.entry("delver", Models::delver));
		for (int i = 0; i < boulders.length; i++) {
			coarse.put("rock/" + i + "~1", boulders[i].simplify(boulders[i].edge() * 2));
			coarse.put("rock/" + i + "~2", boulders[i].simplify(boulders[i].edge() * 4));
		}
		models = makers.entrySet().parallelStream().collect(java.util.stream.Collectors.toConcurrentMap(Map.Entry::getKey, e -> e.getValue().get()));
		models.entrySet().parallelStream().filter(e -> e.getValue().indices > 1200).forEach(e -> {
			float edge = e.getValue().edge();
			coarse.put(e.getKey() + "~1", e.getValue().simplify(edge * 2));
			coarse.put(e.getKey() + "~2", e.getValue().simplify(edge * 4));
		});
		progress = 0.85f;
		for (int i = 0; i < bells.length; i++) bells[i] = canyon.bell(i);
		scatterRocks();
		scatterGrass();
		scatterPebbles();
		progress = 1;
	}

	private Tile tile(int i0, int i1, int k0, int k1) {
		float[] g = canyon.grid;
		Mesh m = SurfaceNets.build((i, j, k) -> g[Canyon.index(i, j, k)], i0, i1, Canyon.NY, k0, k1, Canyon.X0, Canyon.Y0, Canyon.Z0, Canyon.CELL);
		Vector3f n = new Vector3f();
		Vector3f lo = new Vector3f(1e9f), hi = new Vector3f(-1e9f);
		for (int v = 0; v < m.verts; v++) {
			float x = m.pos[v * 3], y = m.pos[v * 3 + 1], z = m.pos[v * 3 + 2];
			canyon.normal(x, y, z, n);
			m.normal(v, n.x, n.y, n.z);
			float ao = occlusion(x + n.x * 0.7f, y + n.y * 0.7f, z + n.z * 0.7f, n);
			float sun = n.dot(Canyon.SUN) > -0.25f ? canyon.sunlight(x + n.x * 0.9f, y + n.y * 0.9f, z + n.z * 0.9f, 4) : 0;
			float wet = smooth(Canyon.WATER + 2.6f, Canyon.WATER + 0.3f, y + 0.6f * n3(x * 0.3f, 0, z * 0.3f));
			float green = smooth(0.62f, 0.86f, n.y) * smooth(-0.25f, 0.2f, n3(x * 0.06f, y * 0.06f, z * 0.06f) + 0.15f);
			m.data(v, ao, sun, wet, green);
			lo.min(n.set(x, y, z));
			hi.max(n);
		}
		Vector3f c = new Vector3f(lo).add(hi).mul(0.5f);
		return new Tile(m, m.simplify(2.2f * m.edge()), c.x, c.y, c.z, c.distance(hi));
	}

	private static final float[][] DIRS = new float[14][3];
	static {
		for (int i = 0; i < DIRS.length; i++) {
			float y = 1 - (i + 0.5f) / DIRS.length * 1.25f, r = (float) Math.sqrt(1 - y * y), a = i * 2.39996f;
			DIRS[i] = new float[] {(float) Math.cos(a) * r, y, (float) Math.sin(a) * r};
		}
	}

	/** Mostly sky visibility, so deep places go dark. */
	public float occlusion(float x, float y, float z, Vector3f n) {
		float sum = 0, weight = 0;
		for (float[] d : DIRS) {
			float c = d[0] * n.x + d[1] * n.y + d[2] * n.z;
			if (c < 0.05f) continue;
			float vis = 1;
			for (float t = 1.2f; t < 46; t *= 1.75f) {
				float s = canyon.density(x + d[0] * t, y + d[1] * t, z + d[2] * t);
				if (s > 0) {
					vis = Math.min(vis, 0.55f * smooth(0, 46, t));
					break;
				}
				vis = Math.min(vis, 0.45f + 2.2f * -s / t);
			}
			sum += vis * c;
			weight += c;
		}
		return weight == 0 ? 0.3f : (float) Math.pow(sum / weight, 1.25);
	}

	private Mesh farTerrain() {
		int rings = 150, seg = 380;
		Mesh m = new Mesh((rings + 1) * seg, rings * seg * 6);
		float cx = 190;
		for (int r = 0; r <= rings; r++) {
			float t = r / (float) rings;
			float rad = 60 + 5200 * (float) Math.pow(t, 2.6);
			for (int s = 0; s < seg; s++) {
				float a = (s + 0.5f * (r & 1)) / seg * 6.2831853f;
				float x = cx + rad * 1.35f * (float) Math.cos(a), z = rad * (float) Math.sin(a);
				float y = Canyon.height(x, z);
				// Hide beneath the detailed mesh.
				float inX = Math.min(x - Canyon.X0, Canyon.X0 + (Canyon.NX - 2) * Canyon.CELL - x);
				float inZ = Math.min(z - Canyon.Z0, Canyon.Z0 + (Canyon.NZ - 2) * Canyon.CELL - z);
				float inside = Math.min(inX, inZ);
				if (inside > 0) y -= 1 + 45 * smooth(2, 24, inside);
				m.vert(x, y, z);
			}
		}
		for (int r = 0; r < rings; r++) {
			for (int s = 0; s < seg; s++) {
				int a = r * seg + s, b = r * seg + (s + 1) % seg, c = a + seg, d = b + seg;
				if ((r & 1) == 0) {
					m.tri(a, b, c);
					m.tri(b, d, c);
				} else {
					m.tri(a, d, c);
					m.tri(a, b, d);
				}
			}
		}
		// Everything here is sampled once per corner, so whatever is finer than the net has to be ironed out.
		float[] tall = new float[m.verts], sun = new float[m.verts];
		for (int v = 0; v < m.verts; v++) tall[v] = m.pos[v * 3 + 1];
		iron(tall, seg, 60, 2);
		for (int v = 0; v < m.verts; v++) m.pos[v * 3 + 1] = tall[v];
		m.computeNormals();
		IntStream.range(0, m.verts).parallel().forEach(v -> {
			float x = m.pos[v * 3], y = m.pos[v * 3 + 1], z = m.pos[v * 3 + 2], vis = 1;
			for (float t = 20; t < 1800; t *= 1.22f) {
				float over = y + 4 + Canyon.SUN.y * t - Canyon.height(x + Canyon.SUN.x * t, z + Canyon.SUN.z * t);
				vis = Math.min(vis, smooth(-0.05f, 0.05f, over / t));
				if (vis <= 0) break;
			}
			sun[v] = vis;
		});
		iron(sun, seg, 50, 3);
		for (int v = 0; v < m.verts; v++) m.data(v, 0.85f, sun[v], 0, 0.5f * smooth(0.8f, 0.95f, m.nrm[v * 3 + 1]));
		return m;
	}

	/** Averages each corner of the staggered rings with its six neighbours, from the given ring outward. */
	private static void iron(float[] a, int seg, int from, int times) {
		for (int n = 0; n < times; n++) {
			float[] was = a.clone();
			for (int r = from; r < a.length / seg - 1; r++) {
				int near = (r & 1) == 0 ? seg - 1 : 1;
				for (int s = 0; s < seg; s++) {
					int o = (s + near) % seg;
					a[r * seg + s] = 0.25f * was[r * seg + s] + 0.125f * (was[r * seg + (s + 1) % seg] + was[r * seg + (s + seg - 1) % seg]
						+ was[(r - 1) * seg + s] + was[(r - 1) * seg + o] + was[(r + 1) * seg + s] + was[(r + 1) * seg + o]);
				}
			}
		}
	}

	private Mesh waterMesh() {
		Mesh m = new Mesh(16384, 65536);
		int nx = 230, nz = 60;
		int[] id = new int[nx * nz];
		java.util.Arrays.fill(id, -1);
		for (int i = 0; i < nx; i++) {
			float x = 66 + i * 1.8f;
			float mid = Canyon.centre(x) + 7 * (float) Math.sin(x * 0.05f);
			for (int k = 0; k < nz; k++) {
				float z = mid + (k - nz / 2) * 0.75f;
				float depth = 0;
				for (float y = Canyon.WATER; y > Canyon.WATER - 6; y -= 0.4f) {
					if (canyon.density(x, y, z) > 0) break;
					depth += 0.4f;
				}
				if (depth == 0) depth = Math.max(-0.4f, -canyon.density(x, Canyon.WATER, z));
				int v = m.vert(x, Canyon.WATER, z);
				m.normal(v, 0, 1, 0);
				m.data(v, Math.max(0, depth) / 6, canyon.sunlight(x, Canyon.WATER + 0.5f, z, 1), 0, 0);
				id[i * nz + k] = v;
			}
		}
		for (int i = 0; i < nx - 1; i++)
			for (int k = 0; k < nz - 1; k++) {
				int a = i * nz + k, b = a + 1, c = a + nz, d = c + 1;
				if ((m.data[a * 4] | m.data[b * 4] | m.data[c * 4] | m.data[d * 4]) == 0) continue;
				m.tri(a, b, c);
				m.tri(b, d, c);
			}
		return m;
	}

	/** Loose stones: thickest around the bells and in the arena, where people need them, and never far apart in between. */
	private void scatterRocks() {
		Vector3f n = new Vector3f();
		for (int b = 0; b < 4; b++) {
			float cx = b < 3 ? bells[b].x : Canyon.ARENA_X, cz = b < 3 ? bells[b].z : Canyon.centre(Canyon.ARENA_X), top = b < 3 ? bells[b].y : Canyon.floorHeight(cx);
			int want = b == 1 ? 9 : b == 3 ? 24 : 18;
			for (int i = 0, got = 0; got < want && i < 400; i++) {
				float a = rand(i, b, 41) * 6.283f, r = b == 1 ? 3.4f + 3.6f * rand(i, b, 42) : 6 + 17 * rand(i, b, 42);
				if (stone(cx + r * (float) Math.cos(a), top + 5, cz + r * (float) Math.sin(a), 0.5f + 0.4f * rand(i, b, 43), i, n, top)) got++;
			}
		}
		for (int i = 0; rocks.size() < 250 && i < 1500; i++) {
			float x = lerp(6, 392, rand(i, 5, 1)), off = (rand(i, 5, 2) * 2 - 1) * 27;
			float z = Canyon.centre(x) + off;
			if (Math.hypot(x, z) < 5) continue;
			boolean clear = true;
			for (Vector3f m : bells) clear &= Math.hypot(m.x - x, m.z - z) > 5;
			if (clear) stone(x, Canyon.floorHeight(x) + 14, z, 0.45f + 1.25f * (float) Math.pow(rand(i, 5, 3), 2.2), i, n, -1);
		}
	}

	/** Lays a stone down if it is a sensible place for one. */
	private boolean stone(float x, float from, float z, float s, int i, Vector3f n, float level) {
		float y = canyon.ground(x, from, z);
		if (y < Canyon.WATER - 0.5f || level > 0 && Math.abs(y - level) > 5) return false;
		canyon.normal(x, y, z, n);
		if (n.y < 0.7f) return false;
		for (Rock r : rocks) if (Math.hypot(r.x() - x, r.z() - z) < 1.6f && Math.abs(r.y() - y) < 3) return false;
		return rocks.add(new Rock(x, y + s * 0.42f, z, s, i % boulders.length, rand(i, 5, 4) * 6.28f, occlusion(x, y + s, z, n), canyon.sunlight(x, y + s, z, 2)));
	}

	private void scatterPebbles() {
		int cell = 20;
		List<int[]> cells = new ArrayList<>();
		for (int x = -20; x < 440; x += cell) for (int z = -60; z < 60; z += cell) cells.add(new int[] {x, z});
		cells.parallelStream().map(c -> {
			Vector3f n = new Vector3f();
			float[] d = new float[520 * 8];
			int count = 0;
			float ySum = 0;
			for (int i = 0; i < 900 && count < 520; i++) {
				float x = c[0] + rand(i, c[0], c[1] + 31) * cell, z = c[1] + rand(i, c[1], c[0] + 57) * cell;
				if (Math.abs(z - Canyon.centre(x)) > 40) continue;
				// They gather in drifts, thickest under the walls.
				float drift = n3(x * 0.13f, 7, z * 0.13f) + 0.5f * n3(x * 0.4f, 1, z * 0.4f) + 0.35f * smooth(14, 30, Math.abs(z - Canyon.centre(x)));
				if (drift < 0.02f + 0.4f * rand(i, 6, c[0])) continue;
				float y = canyon.ground(x, Canyon.floorHeight(x) + 12, z);
				if (y < Canyon.WATER - 0.4f) continue;
				canyon.normal(x, y, z, n);
				if (n.y < 0.62f) continue;
				int o = count++ * 8;
				float size = 0.05f + 0.3f * (float) Math.pow(rand(i, 8, c[1]), 5);
				d[o] = x;
				d[o + 1] = y + size * 0.1f;
				d[o + 2] = z;
				d[o + 3] = size;
				d[o + 4] = rand(i, 3, c[0]) * 6.28f;
				d[o + 5] = occlusion(x, y + 0.6f, z, n);
				d[o + 6] = canyon.sunlight(x, y + 0.5f, z, 1);
				d[o + 7] = rand(i, 4, c[1]);
				ySum += y;
			}
			return new Grass(d, count, c[0] + cell / 2f, count == 0 ? 0 : ySum / count, c[1] + cell / 2f, cell * 0.8f);
		}).toList().forEach(g -> { if (g.count > 0) pebbles.add(g); });
	}

	private void scatterGrass() {
		int cell = 20;
		List<int[]> cells = new ArrayList<>();
		for (int x = -40; x < 440; x += cell) for (int z = -80; z < 80; z += cell) cells.add(new int[] {x, z});
		cells.parallelStream().map(c -> {
			Vector3f n = new Vector3f();
			float[] d = new float[1300 * 8];
			int count = 0;
			float ySum = 0;
			for (int i = 0; i < 2600 && count < 1300; i++) {
				float x = c[0] + rand(i, c[0], c[1]) * cell, z = c[1] + rand(i, c[1], c[0] + 7) * cell;
				if (Math.abs(z - Canyon.centre(x)) > 34) continue;
				float patch = n3(x * 0.09f, 3, z * 0.09f) + 0.45f * n3(x * 0.31f, 9, z * 0.31f);
				if (patch < 0.02f + 0.25f * rand(i, 1, c[0])) continue;
				float y = canyon.ground(x, Canyon.floorHeight(x) + 12, z);
				if (y < Canyon.WATER + 0.12f) continue;
				canyon.normal(x, y, z, n);
				if (n.y < 0.78f) continue;
				int o = count++ * 8;
				d[o] = x;
				d[o + 1] = y - 0.05f;
				d[o + 2] = z;
				d[o + 3] = (0.32f + 0.5f * rand(i, 2, c[1])) * (0.7f + 0.8f * Math.clamp(patch, 0f, 1f));
				d[o + 4] = rand(i, 3, c[0]) * 6.28f;
				d[o + 5] = occlusion(x, y + 0.6f, z, n);
				d[o + 6] = canyon.sunlight(x, y + 0.8f, z, 1);
				d[o + 7] = rand(i, 4, c[1]);
				ySum += y;
			}
			return new Grass(d, count, c[0] + cell / 2f, count == 0 ? 0 : ySum / count, c[1] + cell / 2f, cell * 0.8f);
		}).toList().forEach(g -> { if (g.count > 0) grass.add(g); });
	}
}
