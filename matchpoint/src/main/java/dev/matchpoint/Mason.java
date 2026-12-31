package dev.matchpoint;

/** What builders know: a wall has a foot, a frame and a head, and a roof hangs over it with an edge of its own. */
final class Mason {
	final Sketch s;
	final Sculpt sculpt;

	Mason(Sketch s) {
		this.s = s;
		this.sculpt = new Sculpt(s);
	}

	/** Somewhere to build that may be turned: u goes to the right, v away from its front, and h up. Its front looks south. */
	static final class Plot {
		final Sketch s;
		final int x, y, z, turn;

		/** @param turn how many quarters it's turned: 0 looks south, 1 west, 2 north and 3 east */
		Plot(Sketch s, int x, int y, int z, int turn) {
			this.s = s;
			this.x = x;
			this.y = y;
			this.z = z;
			this.turn = Math.floorMod(turn, 4);
		}

		int wx(int u, int v) {
			return x + (turn == 0 ? u : turn == 1 ? v : turn == 2 ? -u : -v);
		}

		int wz(int u, int v) {
			return z + (turn == 0 ? -v : turn == 1 ? u : turn == 2 ? v : -u);
		}

		private static final java.util.List<String> SIDES = java.util.List.of("north", "east", "south", "west");

		/** A block the way it looks when all of this is turned. Written for a front that looks south. */
		String turned(String block) {
			if (turn == 0 || block.indexOf('[') < 0) return block;
			int at = block.indexOf("facing=");
			if (at >= 0) {
				String f = Sketch.value(block, "facing", "north");
				int i = SIDES.indexOf(f);
				if (i >= 0) block = block.replace("facing=" + f, "facing=" + SIDES.get((i + turn) % 4));
			}
			if (turn % 2 == 1) block = block.contains("axis=x") ? block.replace("axis=x", "axis=z") : block.replace("axis=z", "axis=x");
			return block;
		}

		void set(int u, int h, int v, String block) {
			if (block == null) clear(u, h, v);
			else s.set(wx(u, v), y + h, wz(u, v), turned(block));
		}

		void add(int u, int h, int v, String block) {
			if (s.empty(wx(u, v), y + h, wz(u, v))) set(u, h, v, block);
		}

		void clear(int u, int h, int v) {
			s.clear(wx(u, v), y + h, wz(u, v));
		}

		String get(int u, int h, int v) {
			return s.get(wx(u, v), y + h, wz(u, v));
		}

		void floor(int u, int v, int h) {
			s.floor(wx(u, v), wz(u, v), y + h);
		}

		void box(int u0, int h0, int v0, int u1, int h1, int v1, String block) {
			for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++) for (int h = Math.min(h0, h1); h <= Math.max(h0, h1); h++) if (block == null) clear(u, h, v);
			else set(u, h, v, block);
		}

		/** The same, but every block of it is a cube of this many. */
		void big(int q, int u0, int h0, int v0, int u1, int h1, int v1, String block) {
			int a = Math.min(u0, u1), b = Math.max(u0, u1), off = q > 1 ? -q / 2 : 0;
			box(a * q + off, h0 * q, v0 * q, b * q + q - 1 + off, h1 * q + q - 1, v1 * q + q - 1, block);
		}

		/** A shape that's described in here, for the world. */
		Forms.Form form(Forms.Form f) {
			return (a, b, c) -> {
				double dx = a - x, dz = c - z;
				return switch (turn) {
					case 0 -> f.at(dx, b - y, -dz);
					case 1 -> f.at(dz, b - y, dx);
					case 2 -> f.at(-dx, b - y, dz);
					default -> f.at(-dz, b - y, -dx);
				};
			};
		}
	}

	/** What a shape inside a plot is made of, in the plot's own directions. */
	interface Skin {
		String at(double u, double h, double v, double up, double in);
	}

	/** Makes a shape that's described inside a plot. */
	void make(Plot p, Forms.Form f, double u0, double h0, double v0, double u1, double h1, double v1, Skin skin, boolean over) {
		int ax = p.wx((int) Math.floor(u0), (int) Math.floor(v0)), az = p.wz((int) Math.floor(u0), (int) Math.floor(v0)), bx = p.wx((int) Math.ceil(u1), (int) Math.ceil(v1)), bz = p.wz((int) Math.ceil(u1), (int) Math.ceil(v1));
		sculpt.make(p.form(f), Math.min(ax, bx), p.y + h0, Math.min(az, bz), Math.max(ax, bx), p.y + h1, Math.max(az, bz), (x, y, z, up, in) -> {
			int dx = x - p.x, dz = z - p.z;
			return switch (p.turn) {
				case 0 -> skin.at(dx, y - p.y, -dz, up, in);
				case 1 -> skin.at(dz, y - p.y, dx, up, in);
				case 2 -> skin.at(-dx, y - p.y, dz, up, in);
				default -> skin.at(-dz, y - p.y, -dx, up, in);
			};
		}, over, true);
	}

	/** How a roof bends between its eaves (0) and its ridge (1). */
	interface Bend {
		double at(double t);
	}

	static final Bend STRAIGHT = t -> t, SWEPT = t -> 0.55 * t + 0.45 * t * t, HIPPED = t -> t < 0.5 ? t * 1.35 : 0.675 + (t - 0.5) * 0.65;

	/**
	 * A roof with two sides over a house from u0, v0 to u1, v1, whose ridge runs from left to right.
	 *
	 * @param eaves how high its lower edges are, @param rise how much higher the ridge is
	 * @param out how far it hangs over in front and behind, @param side how far at both ends
	 * @param trim what its edges are made of
	 */
	void gable(Plot p, double u0, double v0, double u1, double v1, double eaves, double rise, double out, double side, Bend bend, Tones tiles, String trim) {
		double mid = (v0 + v1) / 2, half = (v1 - v0) / 2 + 0.5 + out, left = u0 - 0.5 - side, right = u1 + 0.5 + side;
		Forms.Flat top = (u, v) -> eaves + rise * bend.at(Sketch.clamp(1 - Math.abs(v - mid) / half, 0, 1));
		Forms.Form f = Forms.both(Forms.sheet(top, 1.02), (u, h, v) -> Math.max(Math.max(left - u, u - right), Math.abs(v - mid) - half));
		make(p, f, left - 1, eaves - 2, mid - half - 1, right + 1, eaves + rise + 1, mid + half + 1, (u, h, v, up, in) -> u < left + 1 || u > right - 1 || Math.abs(v - mid) < 0.6 && rise > 2 ? trim : tiles.at(s, (h - eaves) / rise, (int) (u * 0.7), (int) h, (int) v), true);
	}

	/** Fills the walls at both ends under a roof like that. */
	void gableEnds(Plot p, int u0, int v0, int u1, int v1, double eaves, double rise, double out, Bend bend, String wall, String beam) {
		double mid = (v0 + v1) / 2.0, half = (v1 - v0) / 2.0 + 0.5 + out;
		for (int v = v0; v <= v1; v++) {
			double top = eaves + rise * bend.at(Sketch.clamp(1 - Math.abs(v - mid) / half, 0, 1)) - 1.1;
			for (int h = (int) Math.floor(eaves - 1); h <= top + 0.2; h++) for (int u : new int[] {u0, u1}) if (p.get(u, h, v) == null || !Sketch.full(p.get(u, h, v))) p.set(u, h, v, beam != null && Math.abs(v - mid) < 0.6 ? beam : wall);
		}
	}

	/** A pointed roof on a round tower that swings out at its foot. */
	void cone(double cx, double y, double cz, double wide, double high, Tones tiles, String trim) {
		sculpt.make(Forms.both(Forms.turned(cx, cz, y, y + high, h -> {
			double t = Sketch.clamp((h - y) / high, 0, 1);
			return 0.15 + (wide - 0.15) * (0.62 * (1 - t) + 0.38 * Math.pow(1 - t, 3.2));
		}), Forms.above(y)), cx - wide - 1, y, cz - wide - 1, cx + wide + 1, y + high + 1, cz + wide + 1, (x, h, z, up, in) -> h < y + 0.9 && Forms.len(x - cx, z - cz) > wide - 1.1 ? trim : tiles.at(s, (h - y) / high, x, h, z));
	}
}
