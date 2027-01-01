package dev.matchpoint;

/**
 * Round, bent and leaning things, described by how far away from their skin a spot is: less than nothing inside, more
 * than nothing outside. {@link Sculpt} turns them into blocks. That way a trunk can taper and a roof can swing, and
 * nothing has to be stacked out of boxes.
 */
final class Forms {
	/** How far a spot is from the skin of something, in blocks. Inside it's negative. */
	interface Form {
		double at(double x, double y, double z);
	}

	interface Flat {
		double at(double x, double z);
	}

	private Forms() {
	}

	static double len(double a, double b) {
		return Math.sqrt(a * a + b * b);
	}

	static double len(double a, double b, double c) {
		return Math.sqrt(a * a + b * b + c * c);
	}

	static double mix(double a, double b, double t) {
		return a + (b - a) * t;
	}

	static Form ball(double cx, double cy, double cz, double r) {
		return (x, y, z) -> len(x - cx, y - cy, z - cz) - r;
	}

	static Form egg(double cx, double cy, double cz, double rx, double ry, double rz) {
		double least = Math.min(rx, Math.min(ry, rz));
		return (x, y, z) -> {
			double k = len((x - cx) / rx, (y - cy) / ry, (z - cz) / rz);
			if (k < 1e-6) return -least;
			double g = len((x - cx) / (rx * rx), (y - cy) / (ry * ry), (z - cz) / (rz * rz));
			return k * (k - 1) / g;
		};
	}

	/** A box around a middle, with its corners rounded off this much. */
	static Form box(double cx, double cy, double cz, double hx, double hy, double hz, double round) {
		return (x, y, z) -> {
			double a = Math.abs(x - cx) - hx + round, b = Math.abs(y - cy) - hy + round, c = Math.abs(z - cz) - hz + round;
			return len(Math.max(a, 0), Math.max(b, 0), Math.max(c, 0)) + Math.min(Math.max(a, Math.max(b, c)), 0) - round;
		};
	}

	/** Standing up, from one height to another, as wide as this at the bottom and at the top. */
	static Form drum(double cx, double y0, double cz, double y1, double r0, double r1) {
		double slope = len(1, (r1 - r0) / (y1 - y0));
		return (x, y, z) -> {
			double t = Sketch.clamp((y - y0) / (y1 - y0), 0, 1), side = (len(x - cx, z - cz) - mix(r0, r1, t)) / slope, end = Math.max(y0 - y, y - y1);
			return side > 0 && end > 0 ? len(side, end) : Math.max(side, end);
		};
	}

	/** A round thing whose width is up to its height. */
	static Form turned(double cx, double cz, double y0, double y1, java.util.function.DoubleUnaryOperator wide) {
		return (x, y, z) -> {
			double r = wide.applyAsDouble(Sketch.clamp(y, y0, y1)), side = (len(x - cx, z - cz) - r) * 0.8, end = Math.max(y0 - y, y - y1);
			return Math.max(side, end);
		};
	}

	/** From one spot to another, round at both ends, and as thick as it says at each of them. */
	static Form limb(double x0, double y0, double z0, double r0, double x1, double y1, double z1, double r1) {
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = Math.max(1e-9, dx * dx + dy * dy + dz * dz);
		return (x, y, z) -> {
			double t = Sketch.clamp(((x - x0) * dx + (y - y0) * dy + (z - z0) * dz) / l, 0, 1);
			return len(x - x0 - dx * t, y - y0 - dy * t, z - z0 - dz * t) - mix(r0, r1, t);
		};
	}

	/** A soft line through a few spots: x, y, z and how thick it is there. */
	static double[][] curve(double[][] through, int parts) {
		int n = through.length, count = (n - 1) * parts + 1;
		double[][] out = new double[count][4];
		for (int i = 0; i < count; i++) {
			int at = Math.min(n - 2, i / parts);
			double t = (double) (i - at * parts) / parts;
			double[] a = through[Math.max(0, at - 1)], b = through[at], c = through[at + 1], d = through[Math.min(n - 1, at + 2)];
			for (int k = 0; k < 4; k++) out[i][k] = 0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t);
		}
		return out;
	}

	/** Something long and bent, like a trunk. */
	static Form along(double[][] line) {
		return (x, y, z) -> {
			double best = 1e9;
			for (int i = 0; i + 1 < line.length; i++) {
				double[] a = line[i], b = line[i + 1];
				double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.max(1e-9, dx * dx + dy * dy + dz * dz);
				double t = Sketch.clamp(((x - a[0]) * dx + (y - a[1]) * dy + (z - a[2]) * dz) / l, 0, 1);
				best = Math.min(best, len(x - a[0] - dx * t, y - a[1] - dy * t, z - a[2] - dz * t) - mix(a[3], b[3], t));
			}
			return best;
		};
	}

	/** All of them together. */
	static Form all(Form... of) {
		return (x, y, z) -> {
			double best = 1e9;
			for (Form f : of) best = Math.min(best, f.at(x, y, z));
			return best;
		};
	}

	static Form all(java.util.List<Form> of) {
		return all(of.toArray(Form[]::new));
	}

	/** Together, and where they meet they grow into each other. */
	static Form grown(double soft, Form... of) {
		return (x, y, z) -> {
			double best = of[0].at(x, y, z);
			for (int i = 1; i < of.length; i++) best = melt(best, of[i].at(x, y, z), soft);
			return best;
		};
	}

	static double melt(double a, double b, double soft) {
		double h = Math.max(soft - Math.abs(a - b), 0) / soft;
		return Math.min(a, b) - h * h * soft / 4;
	}

	/** Only where all of them are. */
	static Form both(Form a, Form b) {
		return (x, y, z) -> Math.max(a.at(x, y, z), b.at(x, y, z));
	}

	static Form without(Form a, Form b) {
		return (x, y, z) -> Math.max(a.at(x, y, z), -b.at(x, y, z));
	}

	/** Only its skin, this thick, on the inside. */
	static Form hollow(Form a, double thick) {
		return (x, y, z) -> {
			double d = a.at(x, y, z);
			return Math.max(d, -thick - d);
		};
	}

	/** Everything above a height. */
	static Form above(double from) {
		return (x, y, z) -> from - y;
	}

	static Form below(double to) {
		return (x, y, z) -> y - to;
	}

	/** Turned around a post at cx, cz. */
	static Form turn(Form f, double cx, double cz, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle);
		return (x, y, z) -> f.at(cx + (x - cx) * c + (z - cz) * s, y, cz - (x - cx) * s + (z - cz) * c);
	}

	/** Tips over: whatever pointed up now leans towards an angle. Its foot stays where it is. */
	static Form lean(Form f, double cx, double cy, double cz, double towards, double by) {
		double c = Math.cos(towards), s = Math.sin(towards), cb = Math.cos(by), sb = Math.sin(by);
		return (x, y, z) -> {
			double px = x - cx, py = y - cy, pz = z - cz, u = px * c + pz * s, v = -px * s + pz * c;
			double u2 = u * cb - py * sb, y2 = u * sb + py * cb;
			return f.at(cx + u2 * c - v * s, cy + y2, cz + u2 * s + v * c);
		};
	}

	/** Lumps and dents. */
	static Form rough(Form f, Sketch s, double much, double scale, int layer) {
		return (x, y, z) -> {
			double d = f.at(x, y, z);
			return d > much * 1.5 + 1 || d < -much * 1.5 - 2 ? d : d + s.cloud(x, y, z, scale, layer) * much;
		};
	}

	/** Everything under a surface that has its own height everywhere, down to a depth below it. */
	static Form sheet(Flat top, double thick) {
		return (x, y, z) -> {
			double h = top.at(x, z), gx = (top.at(x + 0.5, z) - top.at(x - 0.5, z)), gz = (top.at(x, z + 0.5) - top.at(x, z - 0.5)), slope = len(1, gx, gz);
			return Math.max((y - h) / slope, (h - thick * slope - y) / slope);
		};
	}
}
