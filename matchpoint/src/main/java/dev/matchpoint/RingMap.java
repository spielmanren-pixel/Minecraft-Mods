package dev.matchpoint;

/**
 * Sumo: a ring of clay high up in the mist, between four red gates. Thick ropes of straw run from gate to gate, and two
 * giant drums and two old pines stand between them on rocks of their own.
 */
final class RingMap extends Playground {
	/** How far from the middle the gates stand, and how much bigger they are than the usual ones. */
	private final double far;
	private final double big;

	RingMap(Sketch s) {
		super(s);
		far = r + 11.5;
		big = Sketch.clamp(0.8 + r * 0.022, 0.95, 1.15);
	}

	@Override
	void draw() {
		pillar();
		ring();
		wall();
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * i / 4, x = Math.cos(a) * far, z = Math.sin(a) * far;
			stack(x, -2, z, 6.8, GREY, "stone");
			level(x, z, a, 5.4 * big, 2.4);
			gate(x, -2, z, a + Math.PI);
		}
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4, d = far + 1.5, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (i % 2 == 0) {
				stack(x, 4, z, 8.4, GREY, "stone");
				level(x, z, a, 7.4 * big, 3.6);
				drum(x, 4, z, a + Math.PI);
			} else {
				stack(x, 1, z, 4.6, GREY, "moss_block");
				pine(x, z, 1.35);
				stoneLight(x - Math.cos(a) * 3.2 - Math.sin(a) * 2, z - Math.sin(a) * 3.2 + Math.cos(a) * 2);
			}
		}
		ropes();
		clouds(6, r * 0.4, r + 17, -21);
		for (int i = 0; i < 4; i++) light(Math.cos(Math.TAU * i / 4) * r * 0.5, 5, Math.sin(Math.TAU * i / 4) * r * 0.5);
	}

	/** Light clay, and one line of straw all the way around. */
	private void ring() {
		floor(0, 0, 0, r, (x, y, z) -> {
			double d = far(x, z);
			if (Math.abs(x) == 2 && Math.abs(z) < 2) return "white_concrete";
			// Swept in one wide circle before every fight.
			return d > r - 2.3 && d <= r - 0.9 ? "bamboo_planks" : d > r - 0.9 || Math.abs(d - r * 0.56) < 0.55 ? "cut_sandstone" : "smooth_sandstone";
		});
	}

	/** As the ring gets smaller, so does the rock right under it. What's left stands on a thin foot. */
	private void pillar() {
		Tones clay = Tones.of("packed_mud", "packed_mud", "sandstone");
		Forms.Form body = rocks.layered(Forms.rough(Forms.turned(0, 0, s.bottom, -1.5, y -> y > -3.5 ? r + 0.4 : Forms.mix(r * 0.42 + 1, r - 1.4, Math.pow(Sketch.clamp((y + 17) / 13.5, 0, 1), 0.7))), s, 0.5, 4, 260), 2.4, 0.7, 261);
		sculpt.make(body, -r - 2, s.bottom, -r - 2, r + 2, -2, r + 2, (x, y, z, up, in) -> y > -4 ? clay.at(s, 0.5, x, y, z) : GREY.at(s, 0.46 + up * 0.3 + (y + 14) * 0.02, x, y, z));
	}

	/** Even ground of stone for something to stand on. */
	private void level(double x, double z, double looks, double wide, double deep) {
		int y = s.floor((int) Math.round(x), (int) Math.round(z));
		double c = Math.cos(looks), sn = Math.sin(looks);
		s.around((int) Math.round(x), (int) Math.round(z), -1, wide + deep, (px, pz, d) -> {
			double u = Math.abs(-(px - x) * sn + (pz - z) * c), v = Math.abs((px - x) * c + (pz - z) * sn);
			if (u > wide + 0.5 || v > deep + 0.5) return;
			for (int h = y; h < y + 6; h++) s.clear(px, h, pz);
			for (int h = y - 1; h > y - 3 && !s.solid(px, h, pz); h--) s.set(px, h, pz, GREY.at(s, 0.5, px, h, pz));
			s.set(px, y - 1, pz, u > wide - 0.6 || v > deep - 0.6 ? "polished_andesite" : "stone_bricks");
			s.floor(px, pz, y);
		});
	}

	/** Two posts that lean on each other, and two beams, the upper one bent like a bow. */
	private void gate(double x, int y, double z, double looks) {
		double q = big;
		bend(x, y, z, looks, "red_concrete", true, new double[] {5.4 * q, -1, 0, 1.15}, new double[] {4.9 * q, 13.6 * q, 0, 0.95});
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.max(Math.abs(Math.abs(u) - 5.4 * q), Math.abs(v)) - 1.7, Math.max(-h - 1, h - 1.2)), 9 * q, 0, 2, (u, h, v, up, in) -> "polished_blackstone", true);
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 10.4 * q) - 0.75, Math.max(Math.abs(u) - 7.4 * q, Math.abs(v) - 0.7)), 9 * q, 8 * q, 12 * q, (u, h, v, up, in) -> "red_concrete", true);
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 14 * q - 0.026 * u * u) - 0.8, Math.max(Math.abs(u) - 9 * q, Math.abs(v) - 1)), 12 * q, 12 * q, 19 * q, (u, h, v, up, in) -> "red_concrete", true);
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 15.4 * q - 0.032 * u * u) - 0.75, Math.max(Math.abs(u) - 10 * q, Math.abs(v) - 1.7)), 13 * q, 13 * q, 21 * q, (u, h, v, up, in) -> "deepslate_tiles", true);
		// The board in the middle, with a golden rim.
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 12.2 * q) - 1.6, Math.max(Math.abs(u) - 1.3, Math.abs(v) - 1.2)), 4, 9 * q, 15 * q, (u, h, v, up, in) -> Math.abs(u) < 0.6 && Math.abs(h - 12.2 * q) < 1 ? "gold_block!" : "polished_blackstone!", false);
	}

	/** From gate to gate, right above the way everybody flies when they lose. */
	private void ropes() {
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * i / 4, b = a + Math.TAU / 4, w = 4.9 * big, h = -2 + 8.2 * big;
			double[] p = {Math.cos(a) * far - Math.sin(a) * w, h, Math.sin(a) * far + Math.cos(a) * w}, q = {Math.cos(b) * far + Math.sin(b) * w, h, Math.sin(b) * far - Math.cos(b) * w};
			double dx = q[0] - p[0], dz = q[2] - p[2], l = far(dx, dz), sag = l * 0.13;
			double[][] line = new double[(int) (l * 1.5) + 1][];
			for (int j = 0; j < line.length; j++) {
				double t = (double) j / (line.length - 1);
				line[j] = new double[] {p[0] + dx * t, h - sag * 4 * t * (1 - t), p[2] + dz * t, 0.42 + 0.28 * Math.sin(Math.PI * t)};
			}
			for (int j = 0; j + 1 < line.length; j++) {
				double[] m = line[j], n = line[j + 1];
				sculpt.make(Forms.limb(m[0], m[1], m[2], m[3], n[0], n[1], n[2], n[3]), Math.min(m[0], n[0]) - 2, Math.min(m[1], n[1]) - 2, Math.min(m[2], n[2]) - 2, Math.max(m[0], n[0]) + 2, Math.max(m[1], n[1]) + 2, Math.max(m[2], n[2]) + 2, (x, y, z, up, in) -> "bamboo_planks", false, true);
			}
			// White paper between them, folded like lightning.
			for (int j = 1; j < 4; j++) {
				double t = j / 4.0;
				int x = (int) Math.round(p[0] + dx * t), z = (int) Math.round(p[2] + dz * t), y = (int) Math.round(h - sag * 4 * t * (1 - t)) + 2;
				int low = y - 5;
				while (y > low && s.empty(x, y, z)) y--;
				while (y > low && !s.empty(x, y, z)) y--;
				if (y == low) continue;
				for (int k = 0; k < 2; k++) s.add(x, y - k, z, "white_wool");
			}
		}
	}

	private void pine(double x, double z, double size) {
		trees.umbrella(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, size, "spruce_wood", "dark_oak", "spruce", "spruce");
	}

	private void stoneLight(double x, double z) {
		int px = (int) Math.round(x), pz = (int) Math.round(z), y = s.floor(px, pz);
		if (!s.solid(px, y - 1, pz)) return;
		s.set(px, y, pz, "polished_andesite");
		s.set(px, y + 1, pz, "andesite_wall");
		s.set(px, y + 2, pz, "shroomlight");
		new Mason(s).cone(px, y + 2.6, pz, 1.8, 1.8, Tones.of("polished_andesite"), "polished_andesite");
	}

	/** A drum as tall as a house, on a frame of red beams, with its skin to the ring. */
	private void drum(double x, int y, double z, double looks) {
		double q = big, wide = 4.6 * q, h0 = 6.6 * q;
		// Dark wood, thicker in the middle, with a dark rim on both ends.
		place(x, y, z, looks, (u, h, v) -> Math.max(Forms.len(u, h - h0) - wide - 0.4 + v * v * 0.06, Math.abs(v) - 2.4), 8 * q, 0, 14 * q, (u, h, v, up, in) -> {
			double d = Forms.len(u, h - h0);
			if (Math.abs(v) < 1.6) return "stripped_mangrove_wood!";
			// One black ring on a white skin.
			return d > wide - 0.9 ? "polished_blackstone!" : d < 1.9 && d > 0.8 ? "black_concrete!" : "white_concrete!";
		}, false);
		// What holds it, and a small roof against the rain.
		for (int side : new int[] {-1, 1}) {
			for (int end : new int[] {-1, 1}) place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(u - side * (wide + 1.6)), Math.abs(v - end * 1.8)) - 0.6, 9 * q, 0, 12 * q, (u, h, v, up, in) -> "red_concrete", false);
			place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 1.2) - 0.6, Math.max(Math.abs(u - side * (wide + 0.4)) - 1.8, Math.abs(v) - 3)), 9 * q, 0, 3, (u, h, v, up, in) -> "red_concrete", false);
		}
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 12.4 * q) - 0.6, Math.max(Math.abs(u) - 7.4 * q, Math.abs(v) - 2.2)), 9 * q, 11 * q, 14 * q, (u, h, v, up, in) -> "red_concrete", false);
		place(x, y, z, looks, (u, h, v) -> Math.max(Math.abs(h - 15.8 * q + Math.abs(v) * 0.62 - 0.018 * u * u) - 0.7, Math.max(Math.abs(u) - 8.8 * q, Math.abs(v) - 4.4)), 11 * q, 12 * q, 19 * q, (u, h, v, up, in) -> Math.abs(v) < 0.7 ? "polished_blackstone" : "deepslate_tiles", true);
	}
}
