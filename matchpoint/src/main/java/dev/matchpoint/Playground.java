package dev.matchpoint;

/**
 * The place a game with a goal is played in. What people play on is always the same from every side, whatever it looks
 * like. Everything beautiful stands where nobody gets.
 */
abstract class Playground extends Site {
	static final Tones GREY = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone");

	Playground(Sketch s) {
		super(s);
		s.bottom = -26;
	}

	/** Nobody flies further than this, so whatever stands behind it can be as big as it likes. */
	void wall() {
		s.ring(r + 5, r + 6.5, (x, z, d) -> {
			for (int y = -16; y < Sketch.CEILING; y++) s.shut(x, y, z);
		});
	}

	void light(double x, int y, double z) {
		s.light((int) Math.round(x), y, (int) Math.round(z), 14);
	}

	/** An even, round floor with its top at this height: whole blocks, and no surprises. */
	void floor(double cx, int y, double cz, double size, Sketch.Paint top) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, size, (x, z, d) -> {
			s.set(x, y - 1, z, top.at(x, y - 1, z));
			s.floor(x, z, y);
		});
	}

	/** A pillar of rock that comes up out of the mist, with grass or snow on its flat top. */
	void stack(double cx, int y, double cz, double wide, Tones rock, String top) {
		double a = any(0, Math.TAU);
		Forms.Form f = Forms.all(rocks.crag(cx, cz, s.bottom, wide, wide * 0.9, y - 0.5, a, 0.95), rocks.crag(cx + Math.cos(a) * wide * 0.7, cz + Math.sin(a) * wide * 0.7, s.bottom, wide * 0.6, wide * 0.5, y - wide * 0.9, a + 1, 0.93));
		Forms.Form flat = Forms.both(rocks.layered(Forms.rough(f, s, 0.35, 3, 240), 2.6, 0.5, 241), Forms.below(y - 0.5));
		rocks.stone(flat, cx - wide * 1.9, s.bottom, cz - wide * 1.9, cx + wide * 1.9, y + 1, cz + wide * 1.9, s.bottom, y, rock);
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide * 1.9, (x, z, d) -> {
			for (int b = y; b > y - 12; b--) if (s.solid(x, b, z)) {
				if (!s.get(x, b, z).contains("_") || s.get(x, b, z).startsWith("cobbled")) s.set(x, b, z, top);
				s.floor(x, z, b + 1);
				return;
			} else if (s.get(x, b, z) != null) return;
		});
	}

	/**
	 * Makes something that's described where it stands: u to its right, h up, and v to where it looks.
	 *
	 * @param wide how far it reaches to all sides
	 */
	void place(double cx, double cy, double cz, double looks, Forms.Form f, double wide, double low, double high, Mason.Skin skin, boolean fine) {
		double c = Math.cos(looks), sn = Math.sin(looks);
		sculpt.make((x, y, z) -> f.at(-(x - cx) * sn + (z - cz) * c, y - cy, (x - cx) * c + (z - cz) * sn), cx - wide, cy + low, cz - wide, cx + wide, cy + high, cz + wide, (x, y, z, up, in) -> skin.at(-(x - cx) * sn + (z - cz) * c, y - cy, (x - cx) * c + (z - cz) * sn, up, in), true, fine);
	}

	/** A line of round pieces, thicker or thinner from point to point, in the same directions. */
	void bend(double cx, double cy, double cz, double looks, String block, boolean both, double[]... through) {
		double[][] line = Forms.curve(through, 7);
		double wide = 1, low = 0, high = 0;
		for (double[] at : line) {
			wide = Math.max(wide, far(at[0], at[2]) + at[3] + 1);
			low = Math.min(low, at[1] - at[3] - 1);
			high = Math.max(high, at[1] + at[3] + 1);
		}
		Forms.Form one = Forms.along(line);
		place(cx, cy, cz, looks, (u, h, v) -> one.at(both ? Math.abs(u) : u, h, v), wide, low, high, (u, h, v, up, in) -> block, true);
	}
}
