package dev.matchpoint;

/**
 * Sumo: a ring of clay and straw on a pillar in the mist, between two old rocks. A thick rope of straw hangs from one to
 * the other and holds them together.
 */
final class RingMap extends Playground {
	RingMap(Sketch s) {
		super(s);
	}

	@Override
	void draw() {
		pillar();
		ring();
		wall();
		pair();
		lanterns();
		clouds(6, r * 0.4, r + 17, -21);
		for (int i = 0; i < 4; i++) light(Math.cos(Math.TAU * i / 4) * r * 0.5, 5, Math.sin(Math.TAU * i / 4) * r * 0.5);
	}

	/** Clay with a rope of straw let into it, and two white lines to start from. */
	private void ring() {
		floor(0, 0, 0, r, (x, y, z) -> {
			double d = far(x, z);
			if (Math.abs(x) == 2 && Math.abs(z) < 2) return "smooth_quartz";
			if (d > r - 1.7 && d <= r - 0.7) return "bamboo_planks";
			return "packed_mud";
		});
	}

	/** As the ring gets smaller, so does the rock right under it. What's left stands on a thin foot. */
	private void pillar() {
		Tones clay = Tones.of("terracotta", "packed_mud");
		Forms.Form body = rocks.layered(Forms.rough(Forms.turned(0, 0, s.bottom, -1.5, y -> y > -3.5 ? r + 0.4 : Forms.mix(r * 0.42 + 1, r - 1.4, Math.pow(Sketch.clamp((y + 17) / 13.5, 0, 1), 0.7))), s, 0.5, 4, 260), 2.4, 0.7, 261);
		sculpt.make(body, -r - 2, s.bottom, -r - 2, r + 2, -2, r + 2, (x, y, z, up, in) -> y > -4 ? clay.at(s, 0.5, x, y, z) : GREY.at(s, 0.46 + up * 0.3 + (y + 14) * 0.02, x, y, z));
	}

	private void pair() {
		double far = r + 14, a = -0.35, c = Math.cos(a), sn = Math.sin(a);
		double[] big = {c * far, sn * far, 6.6, 25}, small = {-c * (far - 1.5), -sn * (far - 1.5), 4.6, 18};
		for (double[] at : new double[][] {big, small}) {
			double w = at[2], top = at[3];
			// Worn round by the wind, a little thinner where the rope is.
			Forms.Form f = Forms.all(Forms.lean(Forms.turned(at[0], at[1], s.bottom, top, y -> w * (1.12 - 0.3 * Sketch.smooth(y, -14, 10) + 0.12 * Math.sin((y - top) * 0.2)) * Math.sqrt(Sketch.clamp((top - y) / (w * 0.7), 0, 1))), at[0], s.bottom, at[1], a + 1.2, 0.05),
				rocks.crag(at[0] - sn * w * 0.8, at[1] + c * w * 0.8, s.bottom, w * 0.75, w * 0.7, top * 0.1 - 2, a + 2, 0.9));
			rocks.stone(rocks.layered(Forms.rough(f, s, 0.7, 4, 262), 4, 0.35, 263), at[0] - w * 2, s.bottom, at[1] - w * 2, at[0] + w * 2, top + 2, at[1] + w * 2, s.bottom + 6, top, GREY);
			rocks.overgrow(at[0], at[1], w * 2, -8, (int) top + 2, 0.7, "moss_block");
		}
		double high = 19, low = 13.5;
		rope(new double[] {big[0] - c * 3, high, big[1] - sn * 3}, new double[] {small[0] + c * 2, low, small[1] + sn * 2}, 3.4);
		// Around both of them, where it's tied.
		sling(big[0], high, big[1], 6.6, 0.1);
		sling(small[0], low, small[1], 4.6, -0.1);
		pine(big[0] + c, big[1] + sn, 0.95);
		pine(small[0] - c * 4.5, small[1] - sn * 4.5, 0.6);
	}

	private void pine(double x, double z, double size) {
		for (int y = 30; y > -10; y--) if (s.solid((int) Math.round(x), y, (int) Math.round(z))) {
			trees.umbrella(x, y + 1, z, size, "spruce_wood", "dark_oak", "spruce", "spruce");
			return;
		}
	}

	/** Three strands turned around each other, and strips of white paper between them. */
	private void rope(double[] p, double[] q, double sag) {
		double dx = q[0] - p[0], dz = q[2] - p[2], l = far(dx, dz), ux = dx / l, uz = dz / l;
		int n = (int) (l * 2);
		for (int strand = 0; strand < 3; strand++) {
			double[][] line = new double[n + 1][];
			for (int i = 0; i <= n; i++) {
				double t = (double) i / n, thick = 0.8 + 0.6 * Math.sin(Math.PI * t), w = t * l * 0.42 + Math.TAU * strand / 3, y = Forms.mix(p[1], q[1], t) - sag * 4 * t * (1 - t);
				line[i] = new double[] {p[0] + dx * t - uz * Math.cos(w) * thick * 0.75, y + Math.sin(w) * thick * 0.75, p[2] + dz * t + ux * Math.cos(w) * thick * 0.75, thick * 0.78};
			}
			String straw = strand == 1 ? "birch_planks" : "bamboo_planks";
			for (int i = 0; i < n; i++) {
				double[] a = line[i], b = line[i + 1];
				sculpt.make(Forms.limb(a[0], a[1], a[2], a[3], b[0], b[1], b[2], b[3]), Math.min(a[0], b[0]) - 2, Math.min(a[1], b[1]) - 2, Math.min(a[2], b[2]) - 2, Math.max(a[0], b[0]) + 2, Math.max(a[1], b[1]) + 2, Math.max(a[2], b[2]) + 2,
					(x, y, z, up, in) -> straw, false, true);
			}
		}
		// Paper folded like lightning, and tassels of straw.
		for (int i = 0; i < 5; i++) {
			double t = (i + 1) / 6.0, y = Forms.mix(p[1], q[1], t) - sag * 4 * t * (1 - t) - 2.2;
			int x = (int) Math.round(p[0] + dx * t), z = (int) Math.round(p[2] + dz * t), top = (int) Math.round(y);
			while (s.empty(x, top, z) && top < y + 3) top++;
			top--;
			boolean paper = i % 2 == 0;
			if (!paper) {
				for (int h = 0; h < 3; h++) s.add(x, top - h, z, "hay_block");
				continue;
			}
			boolean alongX = Math.abs(ux) > Math.abs(uz);
			for (int h = 0; h < 4; h++) for (int w = 0; w < 2; w++) {
				int off = w - (h / 2 % 2 == 0 ? 0 : 1);
				s.add(x + (alongX ? off : 0), top - h, z + (alongX ? 0 : off), "white_wool");
			}
		}
	}

	private void sling(double cx, double y, double cz, double wide, double tilt) {
		for (double a = 0; a < Math.TAU; a += 0.05) for (double out = wide + 2.5; out > 1; out -= 0.4) {
			int x = (int) Math.round(cx + Math.cos(a) * out), z = (int) Math.round(cz + Math.sin(a) * out), h = (int) Math.round(y + Math.cos(a) * out * tilt);
			if (!s.solid(x, h, z) || String.valueOf(s.get(x, h, z)).contains("hay") || String.valueOf(s.get(x, h, z)).contains("bamboo")) continue;
			int px = (int) Math.round(cx + Math.cos(a) * (out + 0.9)), pz = (int) Math.round(cz + Math.sin(a) * (out + 0.9));
			for (int b = 0; b < 2; b++) s.set(px, h + b, pz, "bamboo_planks");
			break;
		}
	}

	/** Two stone lanterns on rocks of their own, to the north and the south. */
	private void lanterns() {
		for (int side : new int[] {-1, 1}) {
			double a = -0.35 + side * Math.PI / 2 + 0.12, d = r + 11, x = Math.cos(a) * d, z = Math.sin(a) * d;
			int y = side < 0 ? -1 : -3, px = (int) Math.round(x), pz = (int) Math.round(z);
			stack(x, y, z, 3.6, GREY, "moss_block");
			for (int b = y; b < y + 4; b++) s.clear(px, b, pz);
			s.box(px - 1, y, pz - 1, px + 1, y, pz + 1, "polished_andesite");
			s.set(px, y + 1, pz, "polished_andesite");
			s.set(px, y + 2, pz, "andesite_wall");
			s.box(px - 1, y + 3, pz - 1, px + 1, y + 3, pz + 1, "polished_andesite_slab[type=top]");
			s.set(px, y + 4, pz, "shroomlight");
			for (int[] q : new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) s.set(px + q[0], y + 4, pz + q[1], "andesite_wall");
			new Mason(s).cone(px, y + 5, pz, 2.6, 2.2, Tones.of("andesite", "polished_andesite"), "polished_andesite");
			trees.umbrella(x + Math.cos(a) * 2.4, s.floor((int) Math.round(x + Math.cos(a) * 2.4), (int) Math.round(z + Math.sin(a) * 2.4)), z + Math.sin(a) * 2.4, 0.55, "spruce_wood", "dark_oak", "spruce");
		}
	}
}
