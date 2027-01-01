package dev.matchpoint;

/** Knock-off: the stump of a tree that was older than anyone, torn out with its roots, and the mushrooms that live on it. */
final class StageMap extends Playground {
	private final int main;

	StageMap(Sketch s) {
		super(s);
		main = Math.max(9, (int) (r * 0.62));
	}

	@Override
	void draw() {
		stump();
		// Turned so that no stalk stands where somebody starts.
		double aside = 0, best = -1;
		for (double t = 0; t < 0.4; t += 0.04) {
			double near = 99;
			for (int i = 0; i < 4; i++) {
				double b = Math.TAU * (i + 0.5) / 4 + t;
				near = Math.min(near, s.toStart((int) Math.round(Math.cos(b) * main * 0.96), (int) Math.round(Math.sin(b) * main * 0.96)));
			}
			if (near > best + 0.4) {
				best = near;
				aside = t;
			}
		}
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4 + aside, b = Math.TAU * i / 4 + aside;
			int[] high = s.polar(a, main * 0.62 + 1.8), low = s.polar(b, main + 5);
			// Two tall ones and two low ones, across from each other, so it's fair from every side.
			cap(high[0], i % 2 == 0 ? 6 : 5, high[1], i % 2 == 0 ? 3 : 2, "red_concrete", a, main * 0.96, -4);
			cap(low[0], i % 2 == 0 ? 2 : 1, low[1], i % 2 == 0 ? 2 : 3, "orange_concrete", b, main * 0.9, -7);
			light(high[0], 2, high[1]);
		}
		// Small ones that nobody can stand on, in bunches down its sides.
		for (int i = 0; i < 9; i++) {
			double a = 0.5 + i * 2.39996, d = main + 0.6, x = Math.cos(a) * d, z = Math.sin(a) * d;
			int y = -3 - i % 4 * 2;
			// Two half discs, the smaller one above.
			shelf(x + Math.cos(a) * 0.6, y, z + Math.sin(a) * 0.6, 2.7);
			shelf(x + Math.cos(a) * 0.2 - Math.sin(a) * 1.2, y + 2, z + Math.sin(a) * 0.2 + Math.cos(a) * 1.2, 1.7);
		}
		wall();
		others();
		clouds(5, r * 0.6, r + 16, -21);
	}

	/** Rings of wood on top, bark around it, and roots that hold a last bit of earth. */
	private void stump() {
		double turn = 0.4;
		java.util.function.DoubleUnaryOperator wide = y -> main + 0.6 - Sketch.smooth(-y, 0, 6) * main * 0.1 + Sketch.smooth(-y, 6, 11) * main * 0.16;
		Forms.Form bark = (x, y, z) -> {
			double d = far(x, z), a = Math.atan2(z, x), fold = 0.45 * Math.abs(Math.sin(a * 9 + turn + s.noise(a * 6, y, 7, 251))) + 0.3 * Math.sin(a * 5 + 1);
			return Math.max((d - wide.applyAsDouble(y) + fold * Sketch.smooth(-y, 1, 4)) * 0.85, Math.max(y + 1.5, -12.5 - y));
		};
		sculpt.make(bark, -main - 3, -13, -main - 3, main + 3, -1, main + 3, (x, y, z, up, in) -> "dark_oak_wood");
		// The earth between its roots.
		Forms.Form earth = Forms.rough(Forms.egg(0, -12, 0, main * 0.82, 6.5, main * 0.82), s, 1.2, 4, 252);
		sculpt.make(earth, -main - 1, -20, -main - 1, main + 1, -9, main + 1, (x, y, z, up, in) -> Tones.of("dirt", "rooted_dirt", "coarse_dirt").at(s, 0.4 + (y + 16) * 0.05, x, y, z), false, false);
		int roots = 7;
		for (int i = 0; i < roots; i++) {
			double a = Math.TAU * i / roots + any(-0.15, 0.15), c = Math.cos(a), sn = Math.sin(a), out = main * any(1.15, 1.45), low = any(-24, -18);
			trees.wood(Forms.curve(new double[][] {{c * main * 0.8, -7, sn * main * 0.8, 1.7}, {c * main * 1.05, -11, sn * main * 1.05, 1.3}, {c * out, -14 + any(-1, 1), sn * out, 0.9}, {Math.cos(a + 0.35) * out * 0.9, low, Math.sin(a + 0.35) * out * 0.9, 0.35}}, 7), "dark_oak_wood");
			double b = a + 0.3;
			trees.wood(Forms.curve(new double[][] {{Math.cos(b) * main * 0.5, -13, Math.sin(b) * main * 0.5, 0.9}, {Math.cos(b + 0.2) * main * 0.56, -19, Math.sin(b + 0.2) * main * 0.56, 0.6}, {Math.cos(b + 0.5) * main * 0.35, -25, Math.sin(b + 0.5) * main * 0.35, 0.35}}, 6), "dark_oak_wood");
		}
		floor(0, 0, 0, main, (x, y, z) -> {
			double d = far(x, z), a = Math.atan2(z, x), at = d + s.noise(x, z, 9, 253) * 0.5;
			if (d > main - 0.9) return "dark_oak_wood";
			// It split when it fell, along one line.
			for (double[] c : new double[][] {{0.7, 0.15}}) if (apart(a, c[0] + s.noise(d, 0, 4, 254) * 0.1) * d < 0.55 && d > main * c[1]) return "stripped_dark_oak_wood";
			if (at < 1.5) return "stripped_dark_oak_wood";
			double ring = Math.IEEEremainder(at - 0.6, 3);
			return Math.abs(ring) < 0.5 && s.noise(x, z, 6, 257) > -0.35 ? "oak_planks" : "stripped_oak_wood";
		});
		s.ring(main - 0.9, main + 0.9, (x, z, d) -> {
			if (s.noise(x, z, 5, 255) > 0.25 && s.solid(x, -1, z)) s.set(x, -1, z, "moss_block");
		});
	}

	/** A mushroom somebody can stand on. Its stalk grows out of the stump at this direction, and never stands in the way. */
	private void cap(int cx, int y, int cz, int size, String top, double a, double foot, int from) {
		double c = Math.cos(a), sn = Math.sin(a), wide = Math.sqrt(size * size + 1);
		double hx = cx, hz = cz, fx = c * foot, fz = sn * foot, out = far(cx, cz) > foot ? 0.6 : 1.12;
		double mx = c * foot * out + (far(cx, cz) > foot ? c * 3 : 0), mz = sn * foot * out + (far(cx, cz) > foot ? sn * 3 : 0);
		double lean = far(hx - mx, hz - mz);
		stalk(Forms.curve(lean < 1 ? new double[][] {{fx, from, fz, 1}, {hx, y - 2, hz, 0.9}} : y > 8 ? new double[][] {{fx, from, fz, 1.2}, {fx * 1.3, y * 0.2, fz * 1.3, 1.15}, {fx * 1.22, y * 0.62, fz * 1.22, 1.05}, {fx * 0.8, y - 1.6, fz * 0.8, 1}, {hx, y - 2.8, hz, 0.95}} : new double[][] {{fx, from, fz, 1.05}, {mx, Forms.mix(from, y - 2, 0.5), mz, 0.95}, {hx, y - 2, hz, 0.9}}, 7));
		// White dots, always in the same few places, and gills below that shine a little.
		int mirror = Tones.grain(cx, y, cz) > 0.5 ? 1 : -1;
		s.around(cx, cz, -1, wide + 1, (x, z, d) -> {
			int px = (x - cx) * mirror, pz = z - cz;
			boolean dot = size > 2 ? px == 2 && pz == -1 || px == 3 && (pz == -1 || pz == 0) || px == 0 && pz == 3 || px == -2 && (pz == 1 || pz == 2) || px == -2 && pz == -2 || (px == 0 || px == 1) && pz == 0 : px == 1 && pz == 1 || px == -1 && pz == 0;
			// A dome: its middle stands one block higher, and its rim hangs down.
			int up = d <= wide * 0.56 ? 1 : 0;
			if (d <= wide) {
				for (int b = y; b < y + 4; b++) s.clear(x, b, z);
				for (int b = 0; b <= up; b++) s.set(x, y - 1 + b, z, dot ? "white_concrete" : top);
				s.floor(x, z, y + up);
			}
			if (d > wide - 0.6) s.set(x, y - 2, z, top);
			else s.set(x, y - 2, z, d < 1.2 ? "ochre_froglight" : Math.sin(Math.atan2(z - cz, x - cx) * 8 + 0.3) > 0 ? "smooth_sandstone" : "smooth_sandstone_slab[type=top]");
		});
	}

	/** Half a disc that grows out of the bark. */
	private void shelf(double x, int y, double z, double wide) {
		s.around((int) Math.round(x), (int) Math.round(z), -1, wide, (px, pz, d) -> s.add(px, y, pz, d > wide - 0.8 ? "smooth_sandstone_slab" : "packed_mud"));
	}

	private void stalk(double[][] line) {
		for (int i = 0; i + 1 < line.length; i++) {
			double[] a = line[i], b = line[i + 1];
			double t = Math.max(a[3], b[3]) + 1;
			sculpt.make(Forms.along(new double[][] {line[Math.max(0, i - 1)], a, b, line[Math.min(line.length - 1, i + 2)]}), Math.min(a[0], b[0]) - t, Math.min(a[1], b[1]) - t, Math.min(a[2], b[2]) - t, Math.max(a[0], b[0]) + t, Math.max(a[1], b[1]) + t, Math.max(a[2], b[2]) + t, (x, y, z, up, in) -> "mushroom_stem", true, false);
		}
	}

	/** Two that still stand, far away, so everyone sees what this once was. */
	private void others() {
		double far = r + 15;
		double[][] where = {{3.75, 8.5, -9, 24}, {5.6, 6.5, -5, 17}, {1.35, 6, -11, 15}};
		for (double[] w : where) {
			double x = Math.cos(w[0]) * far, z = Math.sin(w[0]) * far;
			int y = (int) w[2];
			isle(x, z, w[1] * 1.4, blot(x, z, w[1], 0.18, 256), w[1] * 1.7, (p, q) -> y, "grass_block", GREY);
			trees.giant(x, y, z, w[3], w[1] * 0.22, "dark_oak_wood", "dark_oak", "oak", "oak", "azalea");
		}
	}
}
