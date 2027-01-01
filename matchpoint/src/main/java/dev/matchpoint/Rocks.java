package dev.matchpoint;

/** Stone the way it breaks: with flat faces and edges, in layers, darker below than above. */
final class Rocks {
	/** Gray, for almost everywhere. */
	static final Tones GRAY = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone", "stone");
	private final Sketch s;
	private final Sculpt sculpt;

	Rocks(Sketch s) {
		this.s = s;
		this.sculpt = new Sculpt(s);
	}

	private double r(double from, double to) {
		return from + s.random.nextDouble() * (to - from);
	}

	/**
	 * A piece of rock with a few flat faces.
	 *
	 * @param sharp 0 for a rounded one, 1 for one that just broke off
	 */
	Forms.Form shard(double cx, double cy, double cz, double rx, double ry, double rz, double sharp) {
		int faces = 13;
		double[][] n = new double[faces][4];
		double turn = r(0, Math.TAU);
		for (int i = 0; i < faces; i++) {
			// Spread evenly over a ball, then nudged.
			double h = 1 - 2 * (i + 0.5) / faces, a = turn + i * 2.39996 + r(-0.35, 0.35), w = Math.sqrt(1 - h * h);
			double x = Math.cos(a) * w, z = Math.sin(a) * w, y = h + r(-0.15, 0.15), l = Forms.len(x, y, z);
			n[i][0] = x / l;
			n[i][1] = y / l;
			n[i][2] = z / l;
			n[i][3] = r(0.72, 0.98);
		}
		double least = Math.min(rx, Math.min(ry, rz));
		Forms.Form egg = Forms.egg(cx, cy, cz, rx, ry, rz);
		return (x, y, z) -> {
			double px = (x - cx) / rx, py = (y - cy) / ry, pz = (z - cz) / rz, d = -9;
			for (double[] f : n) d = Math.max(d, px * f[0] + py * f[1] + pz * f[2] - f[3]);
			return Forms.mix(egg.at(x, y, z), d * least, sharp);
		};
	}

	/** Cuts a rock into layers: some stick out, others stand back. */
	Forms.Form layered(Forms.Form f, double thick, double much, int layer) {
		return (x, y, z) -> {
			double d = f.at(x, y, z);
			if (d > much + 1 || d < -much - 2) return d;
			double at = y / thick + s.noise(x, z, 14, layer) * 0.8, k = Math.floor(at), t = at - k;
			double here = Tones.grain((int) k, layer, 7), next = Tones.grain((int) k + 1, layer, 7);
			return d + Forms.mix(here, next, Sketch.smooth(t, 0.8, 1)) * much;
		};
	}

	/**
	 * A block of rock that stands up: steep flat sides, and a top that slants a little. Several of them side by side make
	 * a cliff.
	 *
	 * @param steep how upright its sides are: 1 is straight up
	 */
	Forms.Form crag(double cx, double cz, double foot, double wide, double deep, double top, double turn, double steep) {
		int sides = 6;
		double[][] n = new double[sides + 2][4];
		double c = Math.cos(turn), sn = Math.sin(turn);
		for (int i = 0; i < sides; i++) {
			double a = Math.TAU * i / sides + r(-0.3, 0.3), up = (1 - steep) * r(0.5, 1.4), l = Forms.len(1, up);
			n[i] = new double[] {Math.cos(a) / l, up / l, Math.sin(a) / l, r(0.82, 1.02)};
		}
		double way = r(0, Math.TAU), slant = r(0.08, 0.28), l = Forms.len(1, slant);
		n[sides] = new double[] {Math.cos(way) * slant / l, 1 / l, Math.sin(way) * slant / l, 0};
		// One corner of the top broke off.
		double cut = way + r(-0.7, 0.7);
		n[sides + 1] = new double[] {Math.cos(cut) * 0.75, 0.66, Math.sin(cut) * 0.75, r(0.42, 0.62)};
		return (x, y, z) -> {
			double px = x - cx, pz = z - cz, u = px * c + pz * sn, v = -px * sn + pz * c, k = deep / wide, d = -99;
			for (int i = 0; i < sides; i++) d = Math.max(d, u * n[i][0] + v * n[i][2] / k + (y - foot) * n[i][1] - wide * n[i][3]);
			d = Math.max(d, px * n[sides][0] + (y - top) * n[sides][1] + pz * n[sides][2]);
			return Math.max(d, px * n[sides + 1][0] + (y - top) * n[sides + 1][1] + pz * n[sides + 1][2] - wide * n[sides + 1][3]);
		};
	}

	/**
	 * A mountain with a point: a handful of flat faces that meet in ridges.
	 *
	 * @param foot where it's as wide as it says
	 */
	Forms.Form peak(double cx, double cz, double foot, double wide, double top, double turn) {
		int faces = 6;
		double[][] n = new double[faces * 2][];
		double steep = (top - foot) / wide;
		for (int i = 0; i < faces * 2; i++) {
			// A steep half on top, and a flatter skirt below it that's turned a little.
			boolean skirt = i >= faces;
			double a = turn + Math.TAU * (i + (skirt ? 0.5 : 0)) / faces + r(-0.25, 0.25), rise = steep * (skirt ? 0.62 : 1.25) * r(0.85, 1.2), l = Forms.len(1, 1 / rise);
			n[i] = new double[] {Math.cos(a) / l, 1 / rise / l, Math.sin(a) / l, skirt ? wide * r(0.24, 0.3) : r(0, 0.5)};
		}
		return (x, y, z) -> {
			double d = -99;
			for (double[] f : n) d = Math.max(d, (x - cx) * f[0] + (y - top) * f[1] + (z - cz) * f[2] - f[3]);
			return d;
		};
	}

	/** A whole outcrop that sits deep in the ground, made of a few pieces of different heights. */
	void outcrop(double x, double y, double z, double wide, double high, Tones tones) {
		double a = r(0, Math.TAU), b = a + r(1.8, 2.6), c = b + r(1.5, 2.2);
		Forms.Form f = Forms.all(crag(x, z, y, wide * 0.72, wide * 0.6, y + high, a, 0.86), crag(x + Math.cos(b) * wide * 0.62, z + Math.sin(b) * wide * 0.62, y, wide * 0.6, wide * 0.5, y + high * 0.62, b, 0.84),
				crag(x + Math.cos(c) * wide * 0.7, z + Math.sin(c) * wide * 0.7, y, wide * 0.5, wide * 0.46, y + high * 0.36, c, 0.8));
		stone(Forms.rough(f, s, 0.3, 3, 230), x - wide * 1.7, y - 3, z - wide * 1.7, x + wide * 1.7, y + high * 1.2, z + wide * 1.7, y, y + high, tones);
	}

	/** Moss on the flat tops of whatever stone is around here. */
	void overgrow(double x, double z, double wide, int from, int to, double much, String moss) {
		for (int a = (int) Math.floor(x - wide); a <= x + wide; a++) for (int c = (int) Math.floor(z - wide); c <= z + wide; c++) for (int b = to; b >= from; b--) {
			if (s.empty(a, b, c)) continue;
			String block = s.get(a, b, c);
			if (s.solid(a, b, c) && s.empty(a, b + 1, c) && (block.contains("stone") || block.equals("andesite") || block.equals("tuff")) && s.noise(a, c, 3.5, 231) < much * 2 - 1) s.set(a, b, c, moss);
			break;
		}
	}

	/** Colors a shape like stone. */
	void stone(Forms.Form f, double x0, double y0, double z0, double x1, double y1, double z1, double low, double high, Tones tones) {
		sculpt.make(f, x0, y0, z0, x1, y1, z1, (x, y, z, up, in) -> tones.at(s, 0.46 + up * 0.3 + ((y - low) / Math.max(1, high - low) - 0.5) * 0.34, x, y, z));
	}
}
