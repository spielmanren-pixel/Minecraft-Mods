package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Trees that grew somewhere: each kind has its own way of standing, and no two of the same kind are alike. */
final class Trees {
	private final Sketch s;
	private final Sculpt sculpt;

	Trees(Sketch s) {
		this.s = s;
		this.sculpt = new Sculpt(s);
	}

	private double r(double from, double to) {
		return from + s.random.nextDouble() * (to - from);
	}

	static String leaves(String kind) {
		return kind + "_leaves[persistent=true]";
	}

	/** Something long made of one kind of block, which never has a gap however thin it gets. */
	void wood(double[][] line, String bark) {
		double x0 = 1e9, y0 = 1e9, z0 = 1e9, x1 = -1e9, y1 = -1e9, z1 = -1e9;
		for (double[] p : line) {
			x0 = Math.min(x0, p[0] - p[3] - 1);
			x1 = Math.max(x1, p[0] + p[3] + 1);
			y0 = Math.min(y0, p[1] - p[3] - 1);
			y1 = Math.max(y1, p[1] + p[3] + 1);
			z0 = Math.min(z0, p[2] - p[3] - 1);
			z1 = Math.max(z1, p[2] + p[3] + 1);
		}
		for (int i = 0; i + 1 < line.length; i++) thread(line[i], line[i + 1], bark);
		sculpt.make(Forms.along(line), x0, y0, z0, x1, y1, z1, (x, y, z, up, in) -> bark, true, false);
	}

	/** One block thin, and every block of it shares a whole side with the next. */
	private void thread(double[] a, double[] b, String bark) {
		int steps = (int) Math.ceil(Forms.len(b[0] - a[0], b[1] - a[1], b[2] - a[2]) * 4) + 1, x = (int) Math.round(a[0]), y = (int) Math.round(a[1]), z = (int) Math.round(a[2]);
		s.set(x, y, z, bark);
		for (int i = 1; i <= steps; i++) {
			double t = (double) i / steps;
			int nx = (int) Math.round(Forms.mix(a[0], b[0], t)), ny = (int) Math.round(Forms.mix(a[1], b[1], t)), nz = (int) Math.round(Forms.mix(a[2], b[2], t));
			while (x != nx || y != ny || z != nz) {
				if (y != ny) y += Integer.signum(ny - y);
				else if (x != nx) x += Integer.signum(nx - x);
				else z += Integer.signum(nz - z);
				s.set(x, y, z, bark);
			}
		}
	}

	/** Roots that run out over the ground. */
	void roots(double x, double y, double z, double thick, double far, int count, String bark) {
		double turn = r(0, Math.TAU);
		for (int i = 0; i < count; i++) {
			double a = turn + Math.TAU * i / count + r(-0.3, 0.3), f = far * r(0.75, 1.2);
			wood(new double[][] {{x, y + thick * 1.2, z, thick * 0.6}, {x + Math.cos(a) * f * 0.5, y + thick * 0.2, z + Math.sin(a) * f * 0.5, thick * 0.45}, {x + Math.cos(a) * f, y - 1, z + Math.sin(a) * f, 0.4}}, bark);
		}
	}

	/** A head of leaves: flat below, and on top a heap of smaller heads, no two of them alike. */
	private void head(double x, double y, double z, double wide, double high, int lumps, Sculpt.Skin skin) {
		List<Forms.Form> heads = new ArrayList<>();
		double turn = r(0, Math.TAU), ox = r(-0.12, 0.12) * wide, oz = r(-0.12, 0.12) * wide;
		heads.add(Forms.egg(x + ox, y + high * 0.12, z + oz, wide * 0.8, high * 0.95, wide * 0.72));
		for (int i = 0; i < lumps + 1; i++) {
			double a = turn + Math.TAU * i / (lumps + 1) + r(-0.4, 0.4), out = wide * r(0.5, 0.86), size = wide * r(0.36, 0.6);
			heads.add(Forms.egg(x + Math.cos(a) * out, y + high * r(-0.35, 0.25), z + Math.sin(a) * out, size * r(0.9, 1.2), size * high / wide * r(0.95, 1.25), size * r(0.9, 1.2)));
		}
		for (int i = 0; i < 2; i++) {
			double a = r(0, Math.TAU), out = wide * r(0.2, 0.5), size = wide * r(0.35, 0.5);
			heads.add(Forms.egg(x + Math.cos(a) * out, y + high * r(0.45, 0.75), z + Math.sin(a) * out, size, size * high / wide * 1.2, size));
		}
		Forms.Form f = Forms.rough(Forms.both(Forms.grown(0.5, heads.toArray(Forms.Form[]::new)), Forms.above(y - high * 0.6)), s, 0.55, 2.1, 220);
		sculpt.make(f, x - wide * 1.6 - 2, y - high - 1, z - wide * 1.6 - 2, x + wide * 1.6 + 2, y + high * 2 + 2, z + wide * 1.6 + 2, skin, false, false);
	}

	/** Leaves that get darker towards their underside. */
	private Sculpt.Skin shaded(double low, double high, String... darkToLight) {
		Tones tones = Tones.of(darkToLight);
		return (x, y, z, up, in) -> leaves(tones.at(s, 0.5 + up * 0.32 + ((y - low) / Math.max(1, high - low) - 0.5) * 0.5, x, y, z));
	}

	/** Pink clouds on a trunk that has seen a few storms. */
	void cherry(double x, int y, double z, double size) {
		cherry(x, y, z, size, r(0, Math.TAU));
	}

	/** @param lean where it leans to */
	void cherry(double x, int y, double z, double size, double lean) {
		cherry(x, y, z, size, lean, 1);
	}

	/** @param tall how much longer its trunk is than usual */
	void cherry(double x, int y, double z, double size, double lean, double tall) {
		String bark = "cherry_wood";
		Sculpt.Skin leaf = (a, b, c, up, in) -> leaves("cherry");
		double high = 7 * size * tall, off = r(1.4, 2.2) * size, thick = 0.35 + 0.5 * size;
		double bx = x + Math.cos(lean) * off * 0.9, bz = z + Math.sin(lean) * off * 0.9, tx = x - Math.cos(lean + 0.5) * off * 0.4, tz = z - Math.sin(lean + 0.5) * off * 0.4;
		double[][] trunk = Forms.curve(new double[][] {{x, y - 1, z, thick * 1.4}, {x, y + 0.6, z, thick * 1.05}, {bx, y + high * 0.5, bz, thick * 0.85}, {tx, y + high, tz, thick * 0.55}}, 7);
		wood(trunk, bark);
		if (size > 0.7) roots(x, y, z, thick * 0.9, thick * 2.8, size > 1.2 ? 5 : 3, bark);
		int limbs = size > 1.4 ? 5 : size > 0.8 ? 4 : 3;
		double turn = lean + r(-0.3, 0.3);
		head(tx, y + high + 2.1 * size, tz, 3 * size, 2.3 * size, 5, leaf);
		for (int i = 0; i < limbs; i++) {
			// The lowest one reaches out the furthest, over the side the trunk leans to.
			double t = (double) i / limbs, a = turn + Math.TAU * i * 0.618, far = Forms.mix(6.2, 3.6, t) * size, from = Forms.mix(size > 1.5 ? 0.7 : 0.52, 0.92, t);
			double[] at = trunk[(int) (from * (trunk.length - 1))];
			double ex = at[0] + Math.cos(a) * far, ez = at[2] + Math.sin(a) * far, ey = at[1] + Forms.mix(1.2, 1.9, t) * size;
			wood(Forms.curve(new double[][] {{at[0], at[1], at[2], thick * 0.55}, {Forms.mix(at[0], ex, 0.45), at[1] + 0.3 * size, Forms.mix(at[2], ez, 0.45), thick * 0.42}, {ex, ey, ez, 0.4}}, 6), bark);
			double wide = Forms.mix(2.9, 2.2, t) * size * r(0.92, 1.1);
			head(ex, ey + 1.1 * size, ez, wide, wide * 0.66, 5, leaf);
			// A second one further in, so the crown holds together.
			head(Forms.mix(at[0], ex, 0.55) + r(-0.5, 0.5) * size, ey + r(1.5, 2.3) * size, Forms.mix(at[2], ez, 0.55) + r(-0.5, 0.5) * size, wide * 0.72, wide * 0.5, 3, leaf);
		}
	}

	/** Broad and round, with a crown in a few big parts. */
	void oak(double x, int y, double z, double size, String bark, String... darkToLight) {
		double high = 6 * size, thick = 0.25 + 0.55 * size, lean = r(0, Math.TAU), tx = x + Math.cos(lean) * size, tz = z + Math.sin(lean) * size;
		Sculpt.Skin leaf = shaded(y + high, y + high + 9 * size, darkToLight);
		wood(Forms.curve(new double[][] {{x, y - 1, z, thick * 1.5}, {x, y + 1, z, thick}, {(x + tx) / 2 - Math.sin(lean) * 0.5 * size, y + high * 0.6, (z + tz) / 2, thick * 0.85}, {tx, y + high * 1.25, tz, thick * 0.6}}, 6), bark);
		if (size > 0.7) roots(x, y, z, thick * 0.9, thick * 2.4, 4, bark);
		int limbs = size > 1.3 ? 6 : 5;
		for (int i = 0; i < limbs; i++) {
			double a = lean + Math.TAU * i / limbs + r(-0.2, 0.2), far = r(3.1, 4) * size, ey = y + high + r(0.2, 1.9) * size, ex = tx + Math.cos(a) * far, ez = tz + Math.sin(a) * far;
			// On a small one they'd be as thick as the trunk.
			if (size > 0.7) wood(Forms.curve(new double[][] {{Forms.mix(x, tx, 0.7), y + high * 0.72, Forms.mix(z, tz, 0.7), thick * 0.5}, {Forms.mix(tx, ex, 0.5), y + high * 0.95, Forms.mix(tz, ez, 0.5), thick * 0.4}, {ex, ey, ez, 0.4}}, 5), bark);
			head(ex, ey + size, ez, r(2.6, 3.1) * size, r(2.1, 2.5) * size, 4, leaf);
		}
		head(tx, y + high + 4.4 * size, tz, 3.6 * size, 3 * size, 5, leaf);
	}

	/** Slim as a flame, the way they stand along roads in the south. */
	void cypress(double x, int y, double z, double high, double wide) {
		wood(new double[][] {{x, y - 1, z, wide < 1.7 ? 0.35 : 0.6}, {x, y + high * 0.6, z, 0.35}}, "spruce_wood");
		Tones tones = Tones.of("spruce", "dark_oak", "mangrove");
		sculpt.make(Forms.rough(Forms.turned(x, z, y + 1, y + high, h -> 0.35 + wide * Math.pow(Math.sin(Math.PI * Math.pow((h - y) / high * 0.97 + 0.02, 0.55)), 0.8)), s, 0.28, 2, 221), x - wide - 2, y + 1, z - wide - 2, x + wide + 2, y + high + 1, z + wide + 2,
				(a, b, c, up, in) -> leaves(tones.at(s, 0.35 + up * 0.35 + (b - y) / high * 0.2, a, b, c)), false, false);
	}

	/** Skirts of needles, one above the other, each a little smaller and bent down at its rim. */
	void fir(double x, int y, double z, double high, double wide, boolean snow, String... darkToLight) {
		Tones tones = Tones.of(darkToLight);
		wood(new double[][] {{x, y - 1, z, 0.35 + high * 0.035}, {x, y + high * 0.72, z, 0.3}}, "spruce_wood");
		int skirts = Math.max(3, (int) Math.round(high / 2.7));
		double from = y + high * 0.16;
		for (int i = 0; i < skirts; i++) {
			double t = (double) i / skirts, low = from + (y + high - from) * Math.pow(t, 0.92), size = wide * Math.pow(1 - t, 0.85) + 0.7, tall = (y + high - from) / skirts * 1.75 + 0.6;
			double turn = r(0, Math.TAU);
			int points = (int) Math.round(5 + size);
			Forms.Form f = (a, b, c) -> {
				double d = Forms.len(a - x, c - z), up = (b - low) / tall;
				if (up > 1.05) return 9;
				double rim = size * (1 - 0.13 * (1 + Math.cos((Math.atan2(c - z, a - x) + turn) * points)));
				// Bent: the rim hangs a little lower than the middle.
				double r = rim * Math.pow(Sketch.clamp(1 - up, 0, 1), 0.8), under = low + (1 - d / size) * 0.9 - 0.3;
				return Math.max((d - r) * 0.8, under - b);
			};
			boolean last = i == skirts - 1;
			sculpt.make(f, x - size - 1, low - 2, z - size - 1, x + size + 1, last ? y + high + 1 : low + tall + 1, z + size + 1, (a, b, c, up, in) -> leaves(tones.at(s, 0.42 + up * 0.35 + (Forms.len(a - x, c - z) / size - 0.5) * 0.3, a, b, c)), false, false);
		}
		s.set((int) Math.round(x), (int) Math.round(y + high), (int) Math.round(z), leaves(darkToLight[darkToLight.length - 1]));
		if (snow) snow(x, y, z, high, wide);
	}

	/** Snow on whatever looks up. */
	private void snow(double x, int y, double z, double high, double wide) {
		int size = (int) Math.ceil(wide) + 2;
		for (int a = (int) x - size; a <= x + size; a++) for (int c = (int) z - size; c <= z + size; c++) for (int b = y + 1; b < y + high + 3; b++) {
			String under = s.get(a, b - 1, c);
			if (under == null || !under.contains("_leaves") || !s.empty(a, b, c)) continue;
			double soft = s.cloud(a, b, c, 3, 222);
			s.set(a, b, c, "snow[layers=" + (soft > 0.3 ? 4 : soft > -0.1 ? 3 : 2) + "]");
		}
	}

	/** A trunk that bends towards the light, and leaves that rise and then hang. */
	void palm(double x, int y, double z, double high, double towards, double lean) {
		double tx = x + Math.cos(towards) * lean, tz = z + Math.sin(towards) * lean, top = y + high;
		wood(Forms.curve(new double[][] {{x, y - 1, z, 1}, {x, y + 0.6, z, 0.6}, {Forms.mix(x, tx, 0.28), y + high * 0.45, Forms.mix(z, tz, 0.28), 0.42}, {tx, top, tz, 0.4}}, 8), "stripped_jungle_wood");
		int fronds = 9;
		double turn = r(0, Math.TAU);
		String leaf = leaves("jungle");
		for (int i = 0; i < fronds; i++) {
			double a = turn + Math.TAU * i / fronds + r(-0.12, 0.12), far = high * 0.2 + r(3.4, 4.6), rise = r(1.1, 2.1);
			for (double t = 0; t <= 1; t += 0.5 / far) {
				double out = far * Math.sin(t * 1.9) / Math.sin(1.9) * 0.98, up = rise * Math.sin(t * Math.PI * 0.8) * 1.4 - far * 0.55 * t * t;
				double px = tx + Math.cos(a) * out, pz = tz + Math.sin(a) * out, py = top + 0.6 + up;
				s.add((int) Math.round(px), (int) Math.round(py), (int) Math.round(pz), leaf);
				// Wider in the middle than at the tip.
				if (t > 0.25 && t < 0.7) s.add((int) Math.round(px - Math.sin(a) * 0.75), (int) Math.round(py - 0.35), (int) Math.round(pz + Math.cos(a) * 0.75), leaf);
			}
		}
		s.add((int) Math.round(tx), (int) Math.round(top + 1), (int) Math.round(tz), leaf);
	}

	/** Big leaves straight out of the ground that bend over at their tips. */
	void frond(double x, int y, double z, double size, String kind) {
		int count = 6 + s.random.nextInt(3);
		double turn = r(0, Math.TAU);
		for (int i = 0; i < count; i++) {
			double a = turn + Math.TAU * i / count + r(-0.2, 0.2), far = size * r(0.8, 1.2), rise = size * r(0.6, 1);
			for (double t = 0; t <= 1; t += 0.4 / far) {
				double out = far * t, up = rise * Math.sin(t * 2.5) * 1.15;
				int px = (int) Math.round(x + Math.cos(a) * out), py = (int) Math.round(y + up - 0.3), pz = (int) Math.round(z + Math.sin(a) * out);
				if (py >= y) s.add(px, py, pz, leaves(kind));
			}
		}
		s.add((int) Math.round(x), y, (int) Math.round(z), leaves(kind));
	}

	/** A tree of the plains: a slanting trunk that splits, and a few flat roofs of leaves. */
	void umbrella(double x, int y, double z, double size, String bark, String... darkToLight) {
		double a0 = r(0, Math.TAU), high = 6 * size, thick = 0.4 + 0.35 * size;
		Sculpt.Skin leaf = shaded(y + high, y + high + 4 * size, darkToLight);
		double fx = x + Math.cos(a0) * size, fz = z + Math.sin(a0) * size;
		wood(Forms.curve(new double[][] {{x, y - 1, z, thick * 1.3}, {x, y + 0.5, z, thick}, {fx, y + high * 0.45, fz, thick * 0.8}}, 5), bark);
		int limbs = size > 1.1 ? 4 : 3;
		for (int i = 0; i < limbs; i++) {
			double a = a0 + Math.TAU * i / limbs + r(-0.3, 0.3), far = r(3, 4.4) * size, ey = y + high * r(0.85, 1.25), ex = fx + Math.cos(a) * far, ez = fz + Math.sin(a) * far;
			wood(Forms.curve(new double[][] {{fx, y + high * 0.45, fz, thick * 0.6}, {Forms.mix(fx, ex, 0.55), Forms.mix(y + high * 0.45, ey, 0.4), Forms.mix(fz, ez, 0.55), thick * 0.45}, {ex, ey, ez, 0.4}}, 5), bark);
			head(ex, ey + 0.8 * size, ez, r(3, 3.8) * size, 1.35 * size, 5, leaf);
		}
	}

	/** Slender and light, with a long narrow crown. */
	void birch(double x, int y, double z, double high, double wide, String... darkToLight) {
		double a = r(0, Math.TAU), tx = x + Math.cos(a) * 0.8, tz = z + Math.sin(a) * 0.8;
		wood(Forms.curve(new double[][] {{x, y - 1, z, 0.55}, {x, y + high * 0.3, z, 0.45}, {tx, y + high * 0.9, tz, 0.4}}, 5), "birch_wood");
		Sculpt.Skin leaf = shaded(y + high * 0.4, y + high, darkToLight);
		head(tx, y + high * 0.62, tz, wide, high * 0.26, 5, leaf);
		head(tx + r(-0.6, 0.6), y + high * 0.86, tz + r(-0.6, 0.6), wide * 0.74, high * 0.2, 4, leaf);
	}

	/** Nothing but wood, twisted, with its arms up. */
	void dead(double x, int y, double z, double size, String kind) {
		String bark = kind + "_wood";
		double lean = r(0, Math.TAU), thick = 0.35 + 0.5 * size, high = 9 * size, kx = x + Math.cos(lean) * 1.9 * size, kz = z + Math.sin(lean) * 1.9 * size, tx = x - Math.cos(lean) * 0.8 * size, tz = z - Math.sin(lean) * 0.8 * size;
		double[][] trunk = Forms.curve(new double[][] {{x, y - 1, z, thick * 1.5}, {x, y + 0.8, z, thick * 1.1}, {kx, y + high * 0.45, kz, thick * 0.75}, {tx, y + high * 0.82, tz, thick * 0.45}, {tx + Math.cos(lean + 1) * 1.5 * size, y + high * 1.1, tz + Math.sin(lean + 1) * 1.5 * size, 0.35}}, 7);
		wood(trunk, bark);
		roots(x, y, z, thick, thick * 3.2, 5, bark);
		int limbs = (int) Math.round(3 + size);
		for (int i = 0; i < limbs; i++) {
			double from = Forms.mix(0.45, 0.85, (double) i / limbs), a = lean + 2.4 * i + r(-0.3, 0.3), far = r(4.4, 6) * size * (1.2 - from * 0.6);
			double[] at = trunk[(int) (from * (trunk.length - 1))];
			double[][] limb = Forms.curve(new double[][] {{at[0], at[1], at[2], Math.max(0.6, thick * 0.6)}, {at[0] + Math.cos(a) * far * 0.5, at[1] + r(-0.2, 0.7) * size, at[2] + Math.sin(a) * far * 0.5, Math.max(0.55, thick * 0.42)}, {at[0] + Math.cos(a + 0.25) * far, at[1] + r(1.8, 3) * size, at[2] + Math.sin(a + 0.25) * far, 0.42}}, 6);
			wood(limb, bark);
			double[] f = limb[limb.length - 5];
			double b = a - 0.8, out = r(2, 3) * size;
			wood(Forms.curve(new double[][] {{f[0], f[1], f[2], 0.5}, {f[0] + Math.cos(b) * out * 0.6, f[1] + 0.5 * size, f[2] + Math.sin(b) * out * 0.6, 0.45}, {f[0] + Math.cos(b) * out, f[1] + 2.2 * size, f[2] + Math.sin(b) * out, 0.42}}, 4), bark);
		}
	}

	/** One of the giants: roots like walls, a trunk without a branch, and a wide roof high up. */
	void giant(double x, int y, double z, double high, double thick, String bark, String... darkToLight) {
		giant(x, y, z, high, thick, 6, bark, darkToLight);
	}

	/** @param fins how many roots stand up around its foot */
	void giant(double x, int y, double z, double high, double thick, int fins, String bark, String... darkToLight) {
		double lean = r(0, Math.TAU), tx = x + Math.cos(lean) * 1.5, tz = z + Math.sin(lean) * 1.5;
		wood(Forms.curve(new double[][] {{x, y - 1, z, thick * 1.35}, {x, y + 2, z, thick}, {x + Math.cos(lean) * 1.2, y + high * 0.55, z + Math.sin(lean) * 1.2, thick * 0.78}, {tx, y + high, tz, thick * 0.6}}, 6), bark);
		for (int i = 0; i < fins; i++) {
			double a = lean + Math.TAU * i / fins + r(-0.2, 0.2), far = thick * r(2.4, 3.4), c = Math.cos(a), sn = Math.sin(a), tall = thick * r(1.9, 2.8);
			sculpt.make((px, py, pz) -> {
				double u = (px - x) * c + (pz - z) * sn, v = Math.abs(-(px - x) * sn + (pz - z) * c), t = Sketch.clamp(u / far, 0, 1);
				return Math.max(Math.max(v - 0.55, -u), (py - y - tall * Math.pow(1 - t, 1.7) + 0.6) * 0.6);
			}, x - far - 1, y - 1, z - far - 1, x + far + 1, y + tall + 1, z + far + 1, (p, q, w, up, in) -> bark, true, false);
		}
		Sculpt.Skin leaf = shaded(y + high - 1, y + high + thick * 3.4, darkToLight);
		int limbs = 6;
		for (int i = 0; i < limbs; i++) {
			double a = lean + Math.TAU * i / limbs + r(-0.25, 0.25), far = thick * r(2.7, 3.7), ey = y + high + r(-0.4, 2), ex = tx + Math.cos(a) * far, ez = tz + Math.sin(a) * far;
			wood(Forms.curve(new double[][] {{tx, y + high * 0.82, tz, thick * 0.45}, {Forms.mix(tx, ex, 0.5), y + high * 0.93, Forms.mix(tz, ez, 0.5), thick * 0.32}, {ex, ey, ez, 0.5}}, 6), bark);
			head(ex, ey + thick * 0.55, ez, thick * r(1.8, 2.2), thick * r(0.85, 1.05), 5, leaf);
		}
		head(tx, y + high + thick * 1.5, tz, thick * 2.5, thick * 1.35, 6, leaf);
	}

	/** Strands that hang down from the leaves around here. */
	void strands(double x, double z, double wide, int from, int to, int count, String leaf) {
		for (int i = 0; i < count; i++) {
			double a = r(0, Math.TAU), d = wide * Math.sqrt(r(0.35, 1));
			int px = (int) Math.round(x + Math.cos(a) * d), pz = (int) Math.round(z + Math.sin(a) * d), y = from;
			while (y < to && (s.get(px, y, pz) == null || !s.get(px, y, pz).contains("_leaves"))) y++;
			if (y >= to) continue;
			int length = 2 + s.random.nextInt(4);
			for (int h = 1; h <= length && s.empty(px, y - h, pz) && s.empty(px, y - h - 3, pz); h++) s.set(px, y - h, pz, leaf);
		}
	}
}
