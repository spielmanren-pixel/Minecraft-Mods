package dev.matchpoint;

/** Ships with a real hull: wide in the middle, sharp in front, and higher at both ends. They may lie any way they like. */
final class Ships {
	/** Where a ship is, and how it lies in the water. In here u runs from the stern to the bow, h up from the water and v across. */
	static final class Berth {
		final double x, y, z;
		private final double ca, sa, ce, se, cq, sq;

		/**
		 * @param towards where its bow points
		 * @param heel how far it leans over to one side, @param pitch how far its bow is up
		 */
		Berth(double x, double y, double z, double towards, double heel, double pitch) {
			this.x = x;
			this.y = y;
			this.z = z;
			ca = Math.cos(towards);
			sa = Math.sin(towards);
			ce = Math.cos(heel);
			se = Math.sin(heel);
			cq = Math.cos(pitch);
			sq = Math.sin(pitch);
		}

		/** From the world to the ship. */
		double[] in(double wx, double wy, double wz) {
			double px = wx - x, h = wy - y, pz = wz - z, u = px * ca + pz * sa, v = -px * sa + pz * ca, v2 = v * ce + h * se, h2 = -v * se + h * ce;
			return new double[] {u * cq + h2 * sq, -u * sq + h2 * cq, v2};
		}

		/** From the ship to the world. */
		double[] out(double u, double h, double v) {
			double u1 = u * cq - h * sq, h1 = u * sq + h * cq, v1 = v * ce - h1 * se, h2 = v * se + h1 * ce;
			return new double[] {x + u1 * ca - v1 * sa, y + h2, z + u1 * sa + v1 * ca};
		}
	}

	/** What it's made of, and how much of it there still is. */
	static final class Look {
		String lid = "dark_oak_trapdoor", hull = "dark_oak_planks", low = "dark_oak_planks", wale = "spruce_planks", band = "mangrove_planks", deck = "oak_planks", rail = "spruce_planks", mast = "stripped_spruce_wood", sail = "white_wool", glass = "yellow_stained_glass", flag = "black_wool";
		/** 0 for no sails at all, 1 for all of them. */
		double sails = 1;
		int masts = 3;
		boolean guns = true, wreck;
	}

	interface Skin {
		String at(double u, double h, double v, double up, double in);
	}

	private final Sketch s;
	private final Sculpt sculpt;
	final Berth b;
	final Look look;
	/** Half of its length and its width, its decks above the water, and its keel below it. */
	final double half, beam, deck, keel, aft, fore, size;

	Ships(Sketch s, Berth berth, Look look, double length) {
		this.s = s;
		this.sculpt = new Sculpt(s);
		this.b = berth;
		this.look = look;
		size = length / 46;
		half = length / 2;
		beam = length * 0.125 + 0.6;
		deck = Math.round(5 * Math.pow(size, 0.6) * 1) - 0.5;
		keel = -4.5 * size;
		aft = deck + (size > 0.7 ? 4 : 3);
		fore = deck + (size > 0.7 ? 2 : 1);
	}

	/** Makes something that's described on the ship. */
	void make(Forms.Form f, double u0, double h0, double v0, double u1, double h1, double v1, Skin skin, boolean over, boolean fine) {
		double[] low = {1e9, 1e9, 1e9}, high = {-1e9, -1e9, -1e9};
		for (int i = 0; i < 8; i++) {
			double[] p = b.out((i & 1) == 0 ? u0 : u1, (i & 2) == 0 ? h0 : h1, (i & 4) == 0 ? v0 : v1);
			for (int k = 0; k < 3; k++) {
				low[k] = Math.min(low[k], p[k]);
				high[k] = Math.max(high[k], p[k]);
			}
		}
		sculpt.make((x, y, z) -> {
			double[] p = b.in(x, y, z);
			return f.at(p[0], p[1], p[2]);
		}, low[0] - 1, low[1] - 1, low[2] - 1, high[0] + 1, high[1] + 1, high[2] + 1, (x, y, z, up, in) -> {
			double[] p = b.in(x, y, z);
			return skin.at(p[0], p[1], p[2], up, in);
		}, over, fine);
	}

	void cut(Forms.Form f, double u, double h, double v, double wide) {
		double[] p = b.out(u, h, v);
		sculpt.cut((x, y, z) -> {
			double[] q = b.in(x, y, z);
			return f.at(q[0], q[1], q[2]);
		}, p[0] - wide, p[1] - wide, p[2] - wide, p[0] + wide, p[1] + wide, p[2] + wide);
	}

	/** Where the high deck in the back ends, and the one in front begins. */
	double backEnd() {
		return -half * 0.44;
	}

	double frontEnd() {
		return half * 0.56;
	}

	double deckAt(double u) {
		return u < backEnd() ? aft : u > frontEnd() ? fore : deck;
	}

	private double rail(double u) {
		return deckAt(u) + 1.05;
	}

	/** The outside of the hull, as if there were no end to it at the top. */
	double skin(double u, double h, double v) {
		double line = deck + 0.5, up = Sketch.clamp((h - keel) / (line - keel), 0, 1.6);
		double stem = half - 0.24 * half * Math.pow(Math.max(0, 1 - up), 1.6) + Math.max(0, up - 1) * 1.6, stern = -half + 0.13 * half * Math.pow(Math.max(0, 1 - up), 1.4) - Math.max(0, up - 1) * 0.8;
		double t = u > 0 ? u / stem : u / stern, ends = u > 0 ? 1 - Math.pow(Math.min(1, t), 2.5) : 1 - 0.3 * Math.pow(Math.min(1, t), 2);
		double low = Math.max(0, 1 - up), sharp = u > 0 ? Forms.mix(0.5, 1.15, Math.min(1, t)) : Forms.mix(0.5, 0.95, Math.min(1, t));
		double wide = beam * ends * Math.pow(Math.max(0, 1 - Math.pow(low, 2.4)), sharp) * (up > 1 ? 1 - (up - 1) * 0.16 : 1);
		double d = Math.max((Math.abs(v) - wide) * 0.88, keel - h);
		if (u > stem) d = Math.max(d, u - stem);
		d = Math.max(d, stern - u);
		return d;
	}

	void draw() {
		hull();
		stern();
		rig();
	}

	private void hull() {
		double line = deck + 0.5;
		Forms.Form f = (u, h, v) -> {
			double out = skin(u, h, v), top = h - rail(u) - 0.45;
			// Open above the deck, hollow below it.
			double floor = deckAt(u), hold = Math.max(h - deck + 1.5, keel + 2.2 - h), room = h > floor ? floor + 0.5 - h : hold;
			// The cabin in the back, on the level of the deck. Its wall has no gap in it.
			if (u < backEnd() - 0.8 && h > deck && h < aft) room = Math.max(h - aft + 0.5, deck + 0.5 - h);
			return Math.max(Math.max(out, top), -Math.max(out + 1.2, room));
		};
		make(f, -half - 3, keel, -beam - 1, half + 3, aft + 2, beam + 1, (u, h, v, up, in) -> {
			boolean side = skin(u, h, v) > -1.25;
			if (!side) return look.deck;
			if (h > rail(u) - 0.55) return look.rail;
			double a = h - deck;
			if (Math.abs(a + 0.05) < 0.5 || Math.abs(a + 4) < 0.5 && size > 0.6) return look.wale;
			if (a < 0 && a > -4) return look.band;
			return a < -4 ? look.low : look.hull;
		}, true, true);
		if (look.guns) for (int sgn : new int[] {-1, 1}) for (double u = backEnd() + 1; u < half * 0.62; u += 4.4) {
			double at = deck - 2, wide = 0;
			while (skin(u, at, wide) < -0.3) wide += 0.1;
			double[] p = b.out(u, at, sgn * wide);
			int x = (int) Math.round(p[0]), y = (int) Math.round(p[1]), z = (int) Math.round(p[2]);
			s.set(x, y, z, "black_concrete");
			// Its lid is up.
			double[] q = b.out(u, at, sgn * (wide + 4));
			String side = Sketch.facing(q[0] - p[0], q[2] - p[2]);
			int ox = "east".equals(side) ? 1 : "west".equals(side) ? -1 : 0, oz = "south".equals(side) ? 1 : "north".equals(side) ? -1 : 0;
			if (s.empty(x + ox, y, z + oz)) s.set(x + ox, y, z + oz, look.lid + "[facing=" + side + ",half=top]");
		}
		// A door to the cabin, and stairs up on both sides of it.
		cut(Forms.box(backEnd(), deck + 1.5, 0, 1.6, 1.4, 1.1, 0), backEnd(), deck + 1.5, 0, 4);
		double run = aft - deck;
		for (int sgn : new int[] {-1, 1}) make((u, h, v) -> Math.max(Math.max(Math.abs(v - sgn * (beam * 0.62)) - 1.05, Math.max(backEnd() - u, u - backEnd() - run - 0.6)), Math.max(h - deck - run + (u - backEnd()), deck - h)), backEnd(), deck, sgn * beam * 0.62 - 1.5, backEnd() + run + 1, aft + 0.5, sgn * beam * 0.62 + 1.5, (u, h, v, up, in) -> look.rail, true, true);
		// The step up to the front.
		for (int sgn : new int[] {-1, 1}) make((u, h, v) -> Math.max(Math.max(Math.abs(v - sgn * beam * 0.4) - 1.05, Math.max(frontEnd() - (fore - deck) - 0.6 - u, u - frontEnd() - 0.2)), Math.max(h - fore + (frontEnd() - u), deck - h)), frontEnd() - 4, deck, sgn * beam * 0.4 - 1.5, frontEnd() + 1, fore + 0.5, sgn * beam * 0.4 + 1.5, (u, h, v, up, in) -> look.rail, true, true);
		if (look.wreck) return;
		// The hatch.
		make(Forms.box(half * 0.33, deck + 0.75, 0, 2 * size, 0.3, 1.6 * size, 0), half * 0.33 - 3, deck, -3, half * 0.33 + 3, deck + 1.2, 3, (u, h, v, up, in) -> look.hull, true, true);
	}

	/** Windows in the back, a lantern above them, and the wheel. */
	private void stern() {
		double at = -half - 0.4;
		for (int row = 0; row < 2; row++) for (int i = -2; i <= 2; i++) {
			double v = i * beam * 0.34, h = row == 0 ? deck + 2 : deck - 2;
			if (row == 1 && Math.abs(i) == 2) continue;
			for (int up = 0; up < 2 - row; up++) {
				double u = at - 2;
				while (u < at + 4 && skin(u, h + up, v) > -0.2) u += 0.1;
				double[] p = b.out(u, h + up, v);
				int x = (int) Math.round(p[0]), y = (int) Math.round(p[1]), z = (int) Math.round(p[2]);
				if (s.solid(x, y, z)) s.set(x, y, z, look.glass);
			}
		}
		double[] p = b.out(-half + 0.2, aft + 4, 0);
		int x0 = (int) Math.round(p[0]), y0 = (int) Math.round(p[1]), z0 = (int) Math.round(p[2]);
		while (y0 > b.y && s.empty(x0, y0 - 1, z0)) y0--;
		s.set(x0, y0, z0, look.hull);
		s.set(x0, y0 + 1, z0, "shroomlight");
		if (look.wreck) return;
		make(Forms.box(-half * 0.72, aft + 1.5, 0, 0.3, 1, 0.3, 0), -half * 0.72 - 1, aft, -1, -half * 0.72 + 1, aft + 3, 1, (u, h, v, up, in) -> look.hull, true, false);
	}

	private void rig() {
		double[][] masts = look.masts == 3 ? new double[][] {{0.12, 1}, {0.68, 0.84}, {-0.62, 0.8}} : look.masts == 2 ? new double[][] {{0.3, 1}, {-0.5, 0.75}} : new double[][] {{0.12, 1}};
		for (int i = 0; i < masts.length; i++) {
			double u = masts[i][0] * half, tall = masts[i][1], from = deckAt(u), top = deck + 27 * size * tall;
			mast(u, from, top, tall, i);
		}
		// Out over the bow.
		double tip = half + 9 * size, high = fore + 5.5 * size;
		line(half - 3, fore, 0, 0.62, tip, high, 0, 0.45, look.mast);
		if (look.sails > 0.6 && !look.wreck) for (int i = 0; i < 2; i++) {
			// Two sails with three corners, as flat as a board.
			double u0 = half * 0.72 + 1.4 + i * 4.6 * size, u1 = half + (3.4 + i * 4.6) * size, h0 = fore + (2.4 + i * 1.6) * size + 0.5, h1 = deck + (16.5 + i) * size;
			make((u, h, v) -> {
				double t = (h - h0) / (h1 - h0), c = Forms.mix(u1, u0 + 0.6, t), a = u0 + (c - u0) * 0.12 * Math.sin(Math.PI * Sketch.clamp(t, 0, 1));
				return Math.max(Math.abs(v) - 0.5, Math.max(Math.max(h0 + (u - u0) * 0.12 - h, h - h1), Math.max(a - u, u - c) * 0.85));
			}, u0 - 1, h0 - 1, -2, u1 + 1, h1 + 1, 3, (u, h, v, up, in) -> look.sail, false, false);
		}
	}

	private void mast(double u, double from, double top, double tall, int which) {
		double thick = 0.45 + 0.35 * size * tall;
		double end = look.wreck && which == 1 ? from + (top - from) * 0.42 : look.wreck && which == 2 ? from + (top - from) * 0.55 : top;
		line(u, from - 1, 0, thick, u, end, 0, 0.45, look.mast);
		double wide = beam * 1.45 * tall, low = from + (which == 2 ? 3.4 : 5) * size + 1.5, room = top - low;
		// A few yards with a sail between each two of them.
		int rows = which == 2 || size < 0.65 ? 2 : 3;
		double[] at = rows == 3 ? new double[] {0, 0.43, 0.75, 0.96} : new double[] {0, 0.55, 0.94};
		for (int i = 0; i < rows; i++) {
			double h1 = low + room * at[i + 1], h0 = low + room * at[i] + (i == 0 ? 0 : 0.9), w = wide * (1 - i * 0.24);
			if (h1 > end - 0.5) break;
			line(u + 0.9, h1, -w - 0.8, 0.45, u + 0.9, h1, w + 0.8, 0.45, look.mast);
			if (look.sails * rows > rows - i - 0.5 && look.sails > 0) sail(u + 0.9, h0, h1 - 0.6, w * 1.04, w * 0.88, (1.5 + w * 0.1) * Math.pow(size, 0.6), i);
			else if (look.sails >= 0.3) for (double v = -w + 0.6; v <= w - 0.6; v += 0.5) {
				// Rolled up below the yard.
				double[] p = b.out(u + 0.9, h1 - 0.9 - 0.25 * Math.abs(Math.sin(v * 1.2)), v);
				s.add((int) Math.round(p[0]), (int) Math.round(p[1]), (int) Math.round(p[2]), look.sail);
			}
		}
		if (which == 0 && !look.wreck) {
			// The lookout.
			double nest = low + room * 0.79;
			make(Forms.hollow(Forms.drum(u, nest, 0, nest + 1.3, 1.5, 1.7), 0.8), u - 3, nest - 1, -3, u + 3, nest + 2, 3, (a, h, v, up, in) -> look.rail, true, true);
		}
		if (end == top && which < 2) {
			// A flag that flies backwards.
			for (int i = 1; i <= (which == 0 ? 5 : 3) * Math.max(1, Math.round(size)); i++) for (int k = 0; k < (which == 0 ? 3 : 2); k++) {
				double[] p = b.out(u - i, top + 0.4 - k + Math.sin(i * 1.1) * 0.5, 0);
				s.add((int) Math.round(p[0]), (int) Math.round(p[1]), (int) Math.round(p[2]), look.flag);
			}
		}
	}

	/** Full of wind: every row of it is straight, and only its height decides how far it bellies out. */
	private void sail(double at, double h0, double h1, double low, double high, double belly, int row) {
		boolean torn = look.wreck && row > 0;
		java.util.function.DoubleUnaryOperator bend = t -> belly * Math.sin(Math.PI * (0.1 + 0.85 * (1 - Sketch.clamp(t, 0, 1))));
		make((u, h, v) -> {
			double t = (h - h0) / (h1 - h0), w = Forms.mix(low, high, Sketch.clamp(t, 0, 1)), k = Math.min(1, Math.abs(v) / w);
			double slope = (bend.applyAsDouble(t + 0.05) - bend.applyAsDouble(t - 0.05)) / (0.1 * (h1 - h0)), full = bend.applyAsDouble(t) * (1 - 0.45 * Math.pow(k, 6));
			// Its foot is cut in an arch, and one that tore hangs from one end of its yard.
			double foot = h0 + (row == 0 ? (1 - k * k) * 1.7 : 0.2);
			if (torn) foot = Math.max(foot, h0 + (h1 - h0) * Sketch.clamp(0.42 + v / w * 0.75, 0, 0.9));
			return Math.max(Math.abs(u - at - full) / Forms.len(1, slope) - 0.56, Math.max(Math.abs(v) - w, Math.max(foot - h, h - h1)));
		}, at - 1, h0 - 1, -low - 1, at + belly + 2, h1 + 1, low + 1, (u, h, v, up, in) -> look.sail, false, false);
	}

	/** A spar from one spot to another. */
	void line(double u0, double h0, double v0, double r0, double u1, double h1, double v1, double r1, String block) {
		double[] p = b.out(u0, h0, v0), q = b.out(u1, h1, v1);
		new Trees(s).wood(new double[][] {{p[0], p[1], p[2], r0}, {q[0], q[1], q[2], r1}}, block);
	}

	/** Tells the map where one can stand on it. */
	void floors() {
		double[] c = b.out(0, deck, 0);
		int out = (int) Math.ceil(half) + 2;
		for (int x = (int) c[0] - out; x <= c[0] + out; x++) for (int z = (int) c[2] - out; z <= c[2] + out; z++) {
			// Down from above, to the deck at this spot.
			for (int y = (int) (b.y + aft + half * 0.4) + 2; y > b.y - 2; y--) {
				double[] p = b.in(x, y - 0.5, z);
				if (skin(p[0], p[1], p[2]) > -1.2 || p[1] > deckAt(p[0]) + 0.6) continue;
				if (p[1] < deckAt(p[0]) - 1.2) break;
				if (s.solid(x, y - 1, z) || !s.empty(x, y - 1, z)) {
					s.floor(x, z, y);
					break;
				}
			}
		}
	}
}
