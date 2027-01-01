package dev.matchpoint;

/** The glass bridge: it hangs in a geode as big as a mountain. Its shell broke open, and stars look in. */
final class GeodeMap extends Playground {
	/** Half as long, high and wide as the hollow in the middle. */
	private final double a, b, c;
	private static final int MIDDLE = 2;

	GeodeMap(Sketch s) {
		super(s);
		a = r + 9;
		b = 21;
		c = 19;
	}

	@Override
	void draw() {
		s.bottom = -26;
		groups();
		shell();
		crystals();
		int rows = Glass.rows(r);
		for (int i = 0; i < rows; i++) for (int side : new int[] {-1, 1}) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			int x = Glass.row(i, rows) + dx, z = side * Glass.ASIDE + dz;
			s.set(x, -1, z, "light_blue_stained_glass");
			s.floor(x, z, 0);
		}
		banks(Glass.row(0, rows), Glass.row(rows - 1, rows));
		rails(Glass.row(0, rows) - 5, Glass.row(rows - 1, rows) + 5, rows);
		for (int x = -r; x <= r; x += 5) light(x, 3, 0);
		// So the walls are more than a shadow.
		for (int x = -r; x <= r; x += 8) for (int side : new int[] {-1, 1}) for (int y : new int[] {-9, 1, 9}) light(x, y, side * (c - 6) * Math.sqrt(Math.max(0.2, 1 - Math.pow(x / a, 2))));
	}

	private double hollow(double x, double y, double z) {
		return (Forms.len(x / a, (y - MIDDLE) / b, z / c) - 1) * c;
	}

	/** Dark stone outside, a white layer, and violet inside. The top is gone, further down on one side than on the other. */
	private void shell() {
		int fx = (int) a + 6, fz = (int) c + 6;
		for (int x = -fx; x <= fx; x++) for (int z = -fz; z <= fz; z++) for (int y = -24; y <= 24; y++) {
			double lump = s.cloud(x, y, z, 6, 300), d = hollow(x, y, z) + lump * 1.1;
			if (d < 0 || d > 4.6) continue;
			double rim = 9 + z * 0.35 + s.noise(x, z, 8, 301) * 4;
			if (y > rim) continue;
			// Violet where crystals grow, and calm dark rock in between.
			double grows = 9;
			for (double[] g : groups) grows = Math.min(grows, Forms.len(x - g[0], y - g[1], z - g[2]) + lump * 2.5);
			String in = grows < 5.4 ? "amethyst_block" : grows < 6.6 ? "calcite" : s.cloud(x, y, z, 7, 303) > 0.1 ? "tuff" : "smooth_basalt";
			s.set(x, y, z, d < 1.4 ? in : d < 2.7 ? "calcite" : d < 3.5 ? "smooth_basalt" : y < rim - 4 && s.cloud(x, y, z, 6, 304) > 0.3 ? "mossy_cobblestone" : Tones.of("tuff", "andesite", "stone", "stone").at(s, 0.4 + y / 30.0, x, y, z));
		}
	}

	/** They grow out of the wall in small groups, thick at their foot and pointed. Some of them glow. */
	private void crystals() {
		for (double[] g : groups) {
			double x = g[0], y = g[1], z = g[2], gx = g[3], gy = g[4], gz = g[5], size = g[6];
			int i = (int) g[7];
			boolean glows = i % 2 == 0;
			crystal(x, y, z, gx, gy, gz, 16 * size, 2.7 * size, glows);
			for (int j = 0; j < 3; j++) {
				double q = Math.TAU * j / 3 + i, out = 3.6 * size;
				boolean up = Math.abs(gy) > 0.7;
				crystal(x + Math.cos(q) * out, y + (up ? 0 : Math.sin(q) * out), z + (up ? Math.sin(q) * out : 0), gx + Math.cos(q) * 0.5, gy + Math.sin(q) * 0.3, gz + (up ? Math.sin(q) * 0.5 : 0), (6 + j * 2.4) * size, 1.6 * size, false);
			}
			// So that everyone sees them at night.
			light(x + gx * 7, (int) Math.round(y + gy * 7 + 3), z + gz * 7);
		}
	}

	/** Where they grow, which way, how big, and which one it is. */
	private final java.util.List<double[]> groups = new java.util.ArrayList<>();

	private void groups() {
		int n = 24;
		for (int i = 0; i < n; i++) {
			double t = ((i * 7 + 3) % n + 0.5) / n * 2 - 1, side = i % 2 == 0 ? 1 : -1, low = i % 4 / 3.0, turn = Forms.mix(0.35, -1.35, low) + any(-0.12, 0.12);
			double nx = t * 0.93, w = Math.sqrt(1 - nx * nx), nz = Math.cos(turn) * w * side, ny = Math.sin(turn) * w;
			double x = nx * a, y = MIDDLE + ny * b, z = nz * c;
			if (y > 4 + z * 0.35 || Math.abs(x) > r - 4 && Math.abs(z) < 12 && y > -9) continue;
			// Inwards, and a little up.
			double gx = -nx / a * c, gy = -ny / b * c + 0.45, gz = -nz, l = Forms.len(gx, gy, gz), size = any(0.8, 1.25);
			gx /= l;
			gy /= l;
			gz /= l;
			groups.add(new double[] {x, y, z, gx, gy, gz, size, i});
		}
	}

	private void crystal(double x, double y, double z, double ux, double uy, double uz, double most, double thick, boolean glows) {
		double l = Forms.len(ux, uy, uz), dx = ux / l, dy = uy / l, dz = uz / l, far = 1;
		// Nothing gets close to the bridge.
		while (far < most && !(Math.abs(z + dz * far) < 8 && y + dy * far > -8 && y + dy * far < 15)) far += 0.25;
		double length = far;
		if (length < 3) return;
		Forms.Form f = (px, py, pz) -> {
			double qx = px - x, qy = py - y, qz = pz - z, t = qx * dx + qy * dy + qz * dz, d = Math.sqrt(Math.max(0, qx * qx + qy * qy + qz * qz - t * t));
			return Math.max(d - thick * Math.min(1, Math.max(0, (length - t) / (length * 0.55)) + 0.08), Math.max(-2 - t, t - length));
		};
		double ex = x + dx * length, ey = y + dy * length, ez = z + dz * length;
		sculpt.make(f, Math.min(x, ex) - 3, Math.min(y, ey) - 3, Math.min(z, ez) - 3, Math.max(x, ex) + 3, Math.max(y, ey) + 3, Math.max(z, ez) + 3, (px, py, pz, up, in) -> {
			if (Math.abs(pz) < 7 && py > -8 && py < 15) return null;
			// Clear stone around a core of light, or violet all the way through.
			double t = ((px - x) * dx + (py - y) * dy + (pz - z) * dz) / length;
			if (glows) return in > 0.8 ? "pearlescent_froglight" : t > 0.15 ? "magenta_stained_glass" : "amethyst_block";
			return t > 0.7 ? "purple_stained_glass" : "amethyst_block";
		}, false, false);
	}

	/** A ledge at both ends: bare stone where everyone starts, and a gate of light where it's won. */
	private void banks(int first, int last) {
		for (int side : new int[] {-1, 1}) {
			int from = side < 0 ? -r - 3 : last + 4, to = side < 0 ? first - 4 : r + 3;
			boolean goal = side > 0;
			for (int x = from; x <= to; x++) for (int z = -5; z <= 5; z++) {
				double t = Math.abs(z) / 5.5, out = side < 0 ? to - x : x - from;
				boolean rim = Math.abs(z) == 5 || x == (side < 0 ? to : from);
				s.set(x, -1, z, rim ? goal ? "gold_block" : "polished_blackstone_bricks" : "smooth_quartz");
				int down = (int) Math.round(3 + out * 1.3 * (1.2 - t) + s.noise(x, z, 3, 302) * 1.5);
				for (int k = 2; k <= Math.min(20, down); k++) if (!s.solid(x, -k, z)) s.set(x, -k, z, Tones.of("blackstone", "cobbled_deepslate", "tuff").at(s, 0.7 - k * 0.03, x, -k, z));
				for (int y = 0; y < 12; y++) s.clear(x, y, z);
				s.floor(x, z, 0);
				for (int y = 0; y < 14; y++) for (int w : new int[] {-6, 6}) s.shut(x, y, w);
			}
			int back = side < 0 ? from - 1 : to + 1;
			for (int z = -6; z <= 6; z++) for (int y = 0; y < 14; y++) s.shut(back, y, z);
			// The arch at the back, cut into the wall.
			for (int z = -6; z <= 6; z++) for (int y = -1; y <= 10; y++) {
				double d = y < 4 ? Math.abs(z) : far(z, y - 4);
				if (d > 6.2) continue;
				s.set(back, y, z, d > 5.2 ? "polished_blackstone_bricks" : d > 4.2 ? goal ? "gold_block" : "smooth_quartz" : goal ? d > 3.2 ? "shroomlight" : "ochre_froglight" : "black_concrete");
				s.set(back + side, y, z, "blackstone");
			}
			for (int z : new int[] {-4, 4}) {
				int x = side < 0 ? to : from;
				s.set(x, 0, z, "polished_blackstone_brick_wall");
				s.set(x, 1, z, goal ? "lantern" : "soul_lantern");
			}
		}
	}

	/** Two chains that carry the bridge, tied to the rock above, and a small light at every row. */
	private void rails(int from, int to, int rows) {
		for (int side : new int[] {-1, 1}) {
			for (int x = from; x <= to; x++) {
				for (int y = -3; y < 14; y++) s.shut(x, y, side * 5);
				if (s.empty(x, -1, side * 6)) s.set(x, -1, side * 6, "polished_blackstone");
			}
			for (int i = 0; i < rows; i++) {
				int x = Glass.row(i, rows);
				s.set(x, 0, side * 6, "polished_blackstone_wall");
				s.set(x, 1, side * 6, "soul_lantern");
			}
		}
	}
}
