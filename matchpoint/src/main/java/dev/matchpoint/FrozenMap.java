package dev.matchpoint;

/** A lake that froze over, in a ring of white mountains, with a ship that never got out again. */
final class FrozenMap extends Craft {
	FrozenMap(Sketch s) {
		super(s);
	}

	private double shore(int x, int z) {
		return r * 0.86 + s.noise(x, z, 9, 5) * 3 * calm(x, z, 2, 6);
	}

	private String rock(int x, int y, int z) {
		return mix(x, y, z, "stone", "andesite", "stone", "tuff", "calcite", "diorite");
	}

	void draw() {
		views(2.4);
		deep = 15;
		land((x, z, d) -> {
			double bank = Sketch.smooth(d, shore(x, z), shore(x, z) + 5) * (1.6 + s.noise(x, z, 6, 2) * 0.9) * calm(x, z, 2.5, 6);
			double crag = Math.pow(1 - Math.abs(s.noise(x, z, 9, 6)), 1.6), peak = Sketch.smooth(d, r - 1, r + 7) * (1 - Sketch.smooth(d, r + 8, r + 14) * 0.75) * (5 + crag * 17 * (0.5 + 0.5 * Sketch.smooth(s.noise(x, z, 21, 7), -0.4, 0.5)));
			return bank + peak;
		}, (x, y, z, steep) -> {
			double d = Math.hypot(x, z);
			if (d < shore(x, z)) return ice(x, z);
			return steep > 2.1 + s.noise(x, z, 3, 9) ? rock(x, y, z) : "snow_block";
		}, (x, y, z) -> y < -12 ? fade((-y - 12) / 9.0, "packed_ice", "packed_ice", "blue_ice") : y < 0 && Math.hypot(x, z) < r ? fade((-y) / 12.0, "packed_ice", "stone", "andesite") : rock(x, y, z));
		// Snow that the wind blew onto the ice.
		s.ring(-1, r, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y != 0 || !s.empty(x, 0, z) || s.toStart(x, z) < 1.5) return;
			double drift = s.rough(x * 1.6, z * 0.8, 9, 11) * 3 + Sketch.smooth(d, r * 0.66, r * 0.86) * 1.5 - 0.7;
			if (drift > 0.2) s.set(x, 0, z, "snow[layers=" + (int) Sketch.clamp(Math.ceil(drift * 2.2), 1, 5) + "]");
		});
		boolean big = r >= 34;
		boolean turn = s.random.nextBoolean();
		wreck(big ? 13 : 9, big ? 4 : 3, turn);
		spikes();
		places();
		falls();
		woods();
		icicles();
		s.glow(10, 5, 8);
	}

	/** Dark ice with light cracks through it. */
	private String ice(int x, int z) {
		double crack = Math.abs(s.noise(x, z, 8, 12)), fine = Math.abs(s.noise(x, z, 4, 13));
		if (crack < 0.045) return "snow_block";
		if (crack < 0.11 || fine < 0.05) return "blue_ice";
		return s.noise(x, z, 6, 14) > 0.35 ? "blue_ice" : "packed_ice";
	}

	/** The ship, half in the ice, with drifts of snow against its sides that work as ramps. */
	private void wreck(int length, int wide, boolean turn) {
		int deck = 3;
		for (int side : new int[] {-1, 1}) for (int i = 0; i < 2; i++) {
			double way = (i == 0 ? -0.35 : 0.3) * length;
			double bx = turn ? way : side * (wide + 1.2), bz = turn ? side * (wide + 1.2) : way;
			s.around((int) Math.round(bx), (int) Math.round(bz), -1, 7, (x, z, d) -> {
				double h = (deck + 1.3) * (1 - Math.pow(d / 6.6, 1.2)) + s.noise(x, z, 3, 15) * 0.3;
				int up = (int) Math.floor(h);
				if (h <= 0.1 || s.toStart(x, z) < 3) return;
				for (int y = 0; y < up; y++) s.set(x, y, z, "snow_block");
				int layers = (int) ((h - up) * 8);
				s.clear(x, up, z);
				if (layers > 0) s.set(x, up, z, "snow[layers=" + layers + "]");
				s.floor(x, z, Math.max(0, up));
			});
		}
		Ship ship = new Ship(this, new Place(0, 0, 0, turn ? 1 : 0), new Ship.Look("spruce", "dark_oak", "dark_oak", "spruce", "spruce", "white", "light_gray", "red"), length, wide, deck, true);
		ship.draw();
		// Snow lies on everything that's flat.
		s.around(0, 0, -1, length + 3, (x, z, d) -> {
			for (int y = 24; y > 2; y--) {
				String under = s.get(x, y - 1, z);
				if (under == null || !s.empty(x, y, z)) continue;
				if (Sketch.full(under) && !under.startsWith("snow") && chance(0.62)) s.set(x, y, z, "snow[layers=" + (1 + s.random.nextInt(2)) + "]");
				break;
			}
		});
		// Pushed up ice around the hull.
		for (int i = 0; i < 26; i++) {
			double a = Math.TAU * i / 26, along = Math.cos(a) * (length + 2), out = Math.sin(a) * (wide + 2.6);
			int x = (int) Math.round(turn ? along : out), z = (int) Math.round(turn ? out : along);
			if (s.floor(x, z) != 0 || s.solid(x, 0, z) || chance(0.4)) continue;
			spike(x, 0, z, between(1.2, 2.8), 0.9, a);
		}
		s.take(0, 0, length * 0.62);
		for (int i = -2; i <= 2; i++) s.take(turn ? i * length / 2.4 : 0, turn ? 0 : i * length / 2.4, wide + 3);
		s.heart = deck + 1;
	}

	/** One leaning tooth of ice, clear at the tip and dark inside. */
	private void spike(double x, int y, double z, double tall, double wide, double way) {
		double lean = tall * between(0.05, 0.22);
		for (int up = -1; up <= tall; up++) {
			double t = Math.max(0, up) / tall, w = wide * Math.pow(1 - t, 0.85), cx = x + Math.cos(way) * lean * t * t, cz = z + Math.sin(way) * lean * t * t;
			int fy = y + up;
			boolean tip = w < 0.75;
			if (tip) {
				s.set((int) Math.round(cx), fy, (int) Math.round(cz), t > 0.93 ? "ice" : "packed_ice");
				continue;
			}
			s.around((int) Math.round(cx), (int) Math.round(cz), -1, w + 0.2, (a, c, d) -> s.set(a, fy, c, d < w * 0.45 || s.cloud(a, fy, c, 3, 16) > 0.3 ? "blue_ice" : "packed_ice"));
		}
	}

	/** Groups of them, large ones with small ones at their feet. */
	private void spikes() {
		s.spread(r < 30 ? 105 : 140, 2.6, r * 0.24, r * 0.92, (x, y, z) -> {
			double way = s.random.nextDouble() * Math.TAU, tall = between(5, r < 30 ? 9 : 13);
			spike(x, y, z, tall, between(1.7, 2.7), way);
			for (int i = 0; i < 4; i++) {
				double a = way + Math.TAU * i / 4 + between(-0.4, 0.4), out = between(1.8, 3);
				spike(x + Math.cos(a) * out, y, z + Math.sin(a) * out, tall * between(0.2, 0.5), between(0.8, 1.2), a);
			}
			s.around(x, z, 1.5, 4.2, (a, c, d) -> {
				if (s.floor(a, c) == 0 && s.empty(a, 0, c) && chance(0.6)) s.set(a, 0, c, "snow[layers=" + (1 + s.random.nextInt(3)) + "]");
			});
		});
	}

	/** An igloo, a hole to fish in with a hut beside it, and camps. */
	private void places() {
		int made = 0;
		for (int i = 0; i < 80 && made < (r < 30 ? 2 : r < 50 ? 4 : 7); i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r * 0.4, r * 0.8));
			if (!s.free(p[0], p[1], 3.6) || s.floor(p[0], p[1]) != 0) continue;
			s.around(p[0], p[1], -1, 4, (x, z, d) -> {
				if (s.floor(x, z) == 0) s.clear(x, 0, z);
			});
			if (made % 2 == 0) hut(p[0], p[1]);
			else igloo(p[0], p[1]);
			s.take(p[0], p[1], 4);
			made++;
		}
	}

	private void igloo(int x, int z) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		dome(x, -0.6, z, 3.5, 3.6, 1.2, (a, b, c) -> b < 0 ? null : (a + b * 2 + c) % 5 == 0 ? "packed_ice" : "snow_block");
		for (int c = 3; c <= 5; c++) for (int a = -1; a <= 1; a++) for (int y = 0; y < 3; y++) if (a != 0 || y == 2) p.set(a, y, c, "snow_block");
		p.open(0, 0, 2, 0, 1, 5);
		p.set(-1, 0, 0, "white_wool");
		p.set(-1, 0, -1, "white_wool");
		p.set(1, 0, -1, "barrel[facing=up]");
		p.set(1, 1, -1, "lantern");
		p.set(0, -1, 0, "blue_ice");
		s.around(x, z, -1, 4, (a, c, d) -> s.floor(a, c, 0));
	}

	private void hut(int x, int z) {
		Place p = new Place(x, 0, z, lookIn(x, z));
		p.box(-2, 0, -2, 2, 2, 1, (a, y, c) -> {
			boolean ex = Math.abs(a) == 2, ez = c == -2 || c == 1;
			if (!ex && !ez) return null;
			if (ex && ez) return "stripped_spruce_log";
			return y == 1 && ex && c == 0 ? "glass_pane" : c == 1 && Math.abs(a) < 1 ? null : "spruce_planks";
		});
		roof(p, -2, -2, 2, 1, 3, 1, "dark_oak", "spruce", (a, y, c) -> "spruce_planks");
		for (int a = -3; a <= 3; a++) for (int c = -3; c <= 2; c++) for (int y = 7; y > 2; y--) if (!p.empty(a, y, c)) {
			if (p.empty(a, y + 1, c) && chance(0.7)) p.set(a, y + 1, c, "snow[layers=1]");
			break;
		}
		p.set(-1, 0, -1, "barrel[facing=up]");
		p.set(1, 0, -1, "furnace[facing=south,lit=true]");
		p.set(0, 2, 0, "lantern[hanging=true]");
		// The hole, with a stool and a rod beside it.
		for (int a = -1; a <= 1; a++) for (int c = 4; c <= 5; c++) {
			p.set(a, -1, c, "water");
			p.set(a, -2, c, "water");
			p.set(a, -3, c, "packed_ice");
		}
		p.set(2, 0, 4, "spruce_stairs[facing=east]");
		p.set(2, 0, 5, "barrel[facing=up]");
		p.set(-2, 0, 5, "campfire");
		p.set(-2, 0, 3, "lantern");
	}

	/** Waterfalls that stopped in the middle of falling. */
	private void falls() {
		int falls = r < 30 ? 2 : 3;
		for (int i = 0; i < falls; i++) {
			double a = Math.TAU * (i + 0.37) / falls + between(-0.2, 0.2);
			for (double off = -2.6; off <= 2.6; off += 0.5) {
				int last = -1;
				for (double d = r + 9; d > r * 0.86; d -= 0.5) {
					int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * off), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * off), y = s.floor(x, z);
					String kind = Math.floorMod((int) Math.round(off * 2), 3) == 0 ? "blue_ice" : "packed_ice";
					for (int up = Math.max(0, y - 1); up <= Math.max(y, last - (last - y > 4 ? 0 : 1)); up++) s.set(x, up, z, kind);
					last = y;
				}
			}
		}
	}

	private void woods() {
		for (int i = 0; i < r * 5; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r * 0.9, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y < 1 || y > 13 || !s.free(p[0], p[1], 1.4) || !"snow_block".equals(s.get(p[0], y - 1, p[1])) || s.toStart(p[0], p[1]) < 5) continue;
			int tall = Math.min(26 - y, 7 + s.random.nextInt(8));
			s.clear(p[0], y, p[1]);
			fir(p[0], y, p[1], tall, 1.7 + tall * 0.14, "spruce", true);
			s.take(p[0], p[1], 1.6);
		}
	}

	/** Under the land, for whoever flies there. */
	private void icicles() {
		s.ring(r * 0.3, r + 11, (x, z, d) -> {
			if (!chance(0.05)) return;
			for (int y = -26; y < 0; y++) if (!s.empty(x, y, z)) {
				int far = 2 + s.random.nextInt(5);
				for (int down = 1; down <= far; down++) s.set(x, y - down, z, down == far ? "ice" : "packed_ice");
				return;
			}
		});
	}
}
