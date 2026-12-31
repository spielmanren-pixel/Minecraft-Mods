package dev.matchpoint;

/** A ship that didn't leave in time. The lake froze around it, lifted it, and broke it in two. */
final class FrozenMap extends Site {
	private static final Tones ROCK = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone");
	private static final Tones ICE = Tones.of("blue_ice", "packed_ice", "packed_ice", "packed_ice");
	/** Its back half still stands almost straight. The front one was pushed up until it pointed at the sky. */
	private Ships ship, bow;
	private final double turn = -Math.atan(0.5);

	FrozenMap(Sketch s) {
		super(s);
	}

	/** How far from the shore: less than nothing on the lake. */
	private double shore(double x, double z) {
		double a = Math.atan2(z, x);
		return far(x, z) - r * (0.9 + 0.05 * Math.sin(a * 3 + 0.7) + 0.04 * Math.sin(a * 5)) + s.noise(x, z, 9, 50) * 2;
	}

	private double hill(double x, double z) {
		double out = shore(x, z), a = Math.atan2(z, x), north = Math.pow(Math.max(0, Math.cos(a + Math.PI / 2 - 0.35)), 1.5);
		// The shore is as flat as the lake. It only climbs where the mountain begins.
		double bank = Math.min(Math.max(0, out - 2) * 0.45, 5) * Sketch.smooth(north, 0.25, 0.75);
		// The wind heaped snow up on one side of the ship, so one can walk aboard.
		double[] p = ship.b.in(x, 0, z);
		double lee = Math.max(0, 1 - Math.max(0, ship.skin(p[0], ship.deck, p[2])) / (6.5 * m)) * Sketch.smooth(p[2], 0, 3) * Sketch.smooth(8 * m - Math.abs(p[0] + 3 * m), 0, 5 * m) * 5.6 * m;
		// Behind the first trees the land climbs all around, so nobody sees where it ends.
		double rise = Math.min(9, Math.max(0, out - 3.5 - s.noise(x, z, 9, 60) * 2) * 0.95) * (0.65 + 0.35 * s.noise(x, z, 13, 61));
		return Math.max(Math.max(bank, lee), rise) * calm(x, z);
	}

	@Override
	void draw() {
		s.bottom = -5;
		double length = r < 30 ? 28 : Math.min(62, 1.08 * r);
		Ships.Look look = new Ships.Look();
		look.wreck = true;
		look.guns = true;
		look.band = "spruce_planks";
		look.wale = "dark_oak_planks";
		look.deck = "spruce_planks";
		look.rail = "dark_oak_planks";
		look.glass = "orange_stained_glass";
		look.sails = 1;
		look.flag = "red_wool";
		look.lid = "spruce_trapdoor";
		ship = new Ships(s, new Ships.Berth(0, -0.6 * m, 0, turn, 0.15, 0.03), look, length);
		ship.to = ship.half * 0.16;
		Ships.Look front = new Ships.Look();
		front.wreck = true;
		front.guns = false;
		front.band = look.band;
		front.wale = look.wale;
		front.deck = look.deck;
		front.rail = look.rail;
		front.lid = look.lid;
		double gap = ship.half * 0.12;
		bow = new Ships(s, new Ships.Berth(Math.cos(turn) * gap, -1.4 * m, Math.sin(turn) * gap, turn + 0.12, -0.1, 0.5), front, length);
		bow.from = bow.half * 0.14;
		lake();
		mountain();
		ship.draw();
		jam();
		bow.draw();
		hold();
		// Where the ice pushed its side in.
		double[] in = {ship.half * 0.06, 1.4, -ship.beam};
		ship.cut(Forms.rough(Forms.egg(in[0], in[1] + 0.3, in[2] + 1, 4.2 * m, 2.7, 3.4), s, 0.7, 2, 53), in[0], in[1], in[2] + 1, 7);
		boards();
		ship.floors();
		bow.floors();
		gangway();
		s.heart = s.floor(0, 0);
		shards();
		camp();
		firs();
		frost();
	}

	private void lake() {
		dunes(r + 13, this::hill, "snow_block", "snow", "stone");
		// It broke where the ship pushed: cracks run from its hull to the shore.
		Forms.Flat[] cracks = new Forms.Flat[5];
		for (int i = 0; i < cracks.length; i++) {
			double a = turn + 0.5 + Math.TAU * i / cracks.length + any(-0.25, 0.25), bend = any(-0.35, 0.35), kink = any(-0.3, 0.3), end = i % 2 == 0 ? 1.02 : 0.8;
			cracks[i] = way(0.35, new double[] {0, 0}, new double[] {Math.cos(a) * r * 0.32, Math.sin(a) * r * 0.32}, new double[] {Math.cos(a + bend) * r * 0.62, Math.sin(a + bend) * r * 0.62}, new double[] {Math.cos(a + bend + kink) * r * end, Math.sin(a + bend + kink) * r * end});
		}
		s.disc(r + 13, (x, z, d) -> {
			if (hill(x, z) > 0.07) return;
			double out = shore(x, z) + s.noise(x, z, 5, 55) * 1.6;
			if (out > 0) return;
			double crack = 9;
			for (Forms.Flat c : cracks) crack = Math.min(crack, c.at(x, z));
			s.set(x, -1, z, crack < 0.3 ? "blue_ice" : "packed_ice");
			s.set(x, -2, z, "blue_ice");
			s.floor(x, z, 0);
			// Snow that the wind left on the ice, in long streaks.
			double c = Math.cos(0.5), n = Math.sin(0.5), blown = s.noise((x * c + z * n) * 0.42, -x * n + z * c, 6, 59) + 0.12 + Sketch.smooth(out, -7, -1) * 0.35;
			if (blown > 0 && crack > 0.7) {
				s.set(x, -1, z, "snow_block");
				s.set(x, 0, z, "snow[layers=" + (int) Sketch.clamp(1 + blown * 3, 1, 3) + "]");
			}
		});
	}

	/** The ice that did it: a ridge as high as the deck, right under the half that it lifted. */
	private void jam() {
		double c = Math.cos(turn), sn = Math.sin(turn);
		for (int i = 0; i < 7; i++) {
			double u = ship.half * (0.42 + i % 3 * 0.13), v = (i - 3) * 2.3 * m, x = c * u - sn * v, z = sn * u + c * v, high = (6.5 - Math.abs(i - 3) * 0.8 + i % 2 * 1.6) * m;
			blade(x, z, turn + Math.PI + (i - 3) * 0.24, high, 2.7 * m, 0.42);
		}
	}

	/** Boards from one half of the deck to the other. */
	private void gangway() {
		double v = ship.beam * 0.2, u0 = ship.to - 2.5, u1 = bow.from + 5.5;
		double[] a = ship.b.out(u0, ship.deck, v), b = bow.b.out(u1, bow.deck, v * 0.6);
		ramp(a[0], Math.round(a[1] + 0.5), a[2], b[0], Math.round(b[1] + 0.5), b[2], 1, "spruce_planks", null);
	}

	/** Below its deck: lamps, and what it carried. */
	private void hold() {
		for (double u = ship.backEnd() + 3; u < ship.half * 0.6; u += 6 * m) {
			double[] p = ship.b.out(u, ship.deck - 1.8, 0);
			int x = (int) Math.round(p[0]), y = (int) Math.round(p[1]), z = (int) Math.round(p[2]);
			while (s.empty(x, y + 1, z) && y < p[1] + 3) y++;
			if (s.solid(x, y + 1, z) && s.empty(x, y, z)) s.set(x, y, z, "lantern[hanging=true]");
		}
		for (double[] c : new double[][] {{-0.3, 0.45}, {-0.24, 0.5}, {-0.27, 0.3}, {0.3, -0.4}, {0.36, -0.35}}) {
			double[] p = ship.b.out(c[0] * ship.half, 0, c[1] * ship.beam);
			int x = (int) Math.round(p[0]), y = (int) Math.round(p[1]), z = (int) Math.round(p[2]);
			while (y > -4 && s.empty(x, y - 1, z)) y--;
			if (s.solid(x, y - 1, z) && s.empty(x, y, z)) s.set(x, y, z, "barrel[facing=up]");
		}
	}

	/** Boards on the ice, from the camp to the hole in the ship. */
	private void boards() {
		if (r < 30) return;
		double[] in = ship.b.out(ship.half * 0.36, 0, ship.beam * 0.9);
		double a = turn + 1.62, d = r * 0.52, cx = Math.cos(a) * d, cz = Math.sin(a) * d;
		Forms.Flat way = way(1, new double[] {in[0], in[2]}, new double[] {Forms.mix(in[0], cx, 0.5) + 2, Forms.mix(in[2], cz, 0.5)}, new double[] {cx, cz});
		s.disc(r, (x, z, far) -> {
			if (way.at(x, z) > 0 || s.floor(x, z) != 0 || !s.solid(x, -1, z)) return;
			s.set(x, -1, z, "spruce_planks");
		});
	}

	/** One mountain, and its shoulders. Whatever looks up is white. */
	private void mountain() {
		double a = -Math.PI / 2 + 0.35, d = r + 9 * m;
		double[][] parts = {{0, 1, 33, 13}, {-0.27, 0.98, 19, 10}, {0.3, 0.99, 15, 10}, {-0.54, 1, 10, 9}, {0.58, 1, 8, 9}, {0.08, 0.87, 13, 7}, {-0.17, 0.86, 7, 6}};
		for (double[] p : parts) {
			double x = Math.cos(a + p[0]) * d * p[1], z = Math.sin(a + p[0]) * d * p[1], high = Math.min(34, p[2] * m), wide = p[3] * m;
			// Ridges that run up to one point, with sheer walls of bare rock where no snow holds.
			Forms.Form f = Forms.rough(rocks.peak(x, z, -6, wide * 1.7, high, a + p[0] + 0.4), s, 0.5, 6, 57);
			sculpt.make(f, x - wide * 2.6, 0, z - wide * 2.6, x + wide * 2.6, high + 1, z + wide * 2.6, (bx, y, bz, up, in) -> in < 1.8 && ((bx - x) * 0.8 + (bz - z) * 0.6 + s.noise(bx, bz, 9, 51) * 5 > 0 || y > high * 0.72 - s.noise(bx, bz, 5, 51) * 4 || y < 2) ? "snow_block!" : Tones.of("tuff", "andesite", "stone", "stone").at(s, 0.5 + up * 0.3, bx, y, bz));
		}
		// A fall that froze on its way down.
		double fx = Math.cos(a + 0.03) * d * 0.79, fz = Math.sin(a + 0.03) * d * 0.79;
		for (int i = -3; i <= 3; i++) {
			String ice = i % 2 == 0 ? "packed_ice" : "blue_ice";
			double px = fx - Math.sin(a) * i * 1.15, pz = fz + Math.cos(a) * i * 1.15, top = (12.5 - Math.abs(i) * 1.1) * m;
			double bx = px + Math.cos(a) * 3.2 * m, bz = pz + Math.sin(a) * 3.2 * m;
			sculpt.make(Forms.along(Forms.curve(new double[][] {{bx, top, bz, 0.9}, {Forms.mix(bx, px, 0.7), top * 0.86, Forms.mix(bz, pz, 0.7), 1}, {px, top * 0.4, pz, 0.95}, {px, -0.5, pz, 1.3 - Math.abs(i) * 0.12}}, 6)), Math.min(px, bx) - 2, 0, Math.min(pz, bz) - 2, Math.max(px, bx) + 2, top + 2, Math.max(pz, bz) + 2, (x, y, z, up, in) -> ice, true, false);
		}
	}

	/** Where the ice broke, it stands up as tall as a house: three blades to a heap, all tipped away from the ship. */
	private void shards() {
		double[][] at = {{-0.72, 0.5, 17, 3.5}, {2.55, 0.52, 14, 3.1}, {-2, 0.58, 10, 2.6}, {0.75, 0.66, 9, 2.4}};
		for (double[] p : at) {
			double a = p[0] + turn, x = Math.cos(a) * r * p[1], z = Math.sin(a) * r * p[1], high = p[2] * m, wide = p[3] * m;
			if (s.toStart((int) x, (int) z) < 4 + wide) continue;
			double[] q = ship.b.in(x, 1, z), w = bow.b.in(x, 5, z);
			if (ship.skin(q[0], q[1], q[2]) < wide || bow.skin(w[0], w[1], w[2]) < wide) continue;
			double c = Math.cos(a), sn = Math.sin(a);
			blade(x, z, a, high, wide, 0.26);
			blade(x - sn * wide * 1.35, z + c * wide * 1.35, a + 0.75, high * 0.62, wide * 0.8, 0.5);
			blade(x + sn * wide * 1.3 + c * 0.8, z - c * wide * 1.3 + sn * 0.8, a - 0.7, high * 0.42, wide * 0.7, 0.66);
		}
	}

	/** Four flat sides that run into one point. */
	private void blade(double x, double z, double towards, double high, double wide, double tip) {
		double t0 = towards + any(-0.3, 0.3), c = Math.cos(t0), sn = Math.sin(t0), off = any(-0.25, 0.25);
		Forms.Form f = Forms.lean((px, py, pz) -> {
			double u = (px - x) * c + (pz - z) * sn, v = -(px - x) * sn + (pz - z) * c, t = Sketch.clamp(py / high, 0, 1), w = wide * Math.pow(1 - t, 0.75) + 0.2;
			v -= off * wide * t;
			return Math.max(Math.max(Math.abs(u) / 0.62 + Math.abs(v) - w * 1.25, Math.abs(u) - w * 0.55) * 0.66, Math.max(py - high, -3 - py));
		}, x, 0, z, towards, tip);
		double out = high * 0.7 + wide + 2;
		sculpt.make(f, x - out, -1, z - out, x + out, high + 1, z + out, (a, y, b, up, in) -> up > 0.45 && y > high * 0.3 || y > high * (0.74 + 0.12 * s.noise(a, b, 3, 62)) ? "snow_block!" : ICE.at(s, 0.1 + y / high * 0.8 + up * 0.3, a, y, b), true, false);
	}

	/** Whoever was on board lives here now: two tents, a fire, and a sledge that's ready to go. */
	private void camp() {
		double a = turn + 1.62, d = r * 0.52;
		int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
		if (s.toStart(x, z) < 8 && r < 30) return;
		s.around(x, z, -1, 8, (px, pz, away) -> {
			for (int b = 0; b < 4; b++) s.clear(px, b, pz);
			if (away < 7 + s.noise(px, pz, 4, 59) * 1.5) s.set(px, -1, pz, away < 1.6 ? "stone" : "snow_block");
			s.floor(px, pz, 0);
		});
		s.set(x, 0, z, "campfire[lit=true]");
		for (int[] c : new int[][] {{2, -1}, {-1, 2}}) s.set(x + c[0], 0, z + c[1], "stripped_spruce_log[axis=" + (c[0] > 0 ? "z]" : "x]"));
		for (int[] c : new int[][] {{2, 0}, {0, 2}}) s.set(x + c[0], 0, z + c[1], "stripped_spruce_log[axis=" + (c[0] > 0 ? "z]" : "x]"));
		tent(x - 5, z + 1, 3);
		tent(x + 1, z - 5, 0);
		sledge(x + 6, z + 4);
	}

	/** A sheet over a ridge pole, open in front. */
	private void tent(int x, int z, int turn) {
		Mason.Plot p = new Mason.Plot(s, x, 0, z, turn);
		if (s.toStart(p.wx(0, 3), p.wz(0, 3)) < 6) return;
		String sheet = "orange_wool", edge = "white_wool";
		for (int v = 0; v < 7; v++) {
			String here = v == 0 || v == 6 ? edge : sheet;
			for (int h = 0; h < 4; h++) for (int sgn : new int[] {-1, 1}) p.set(sgn * (h == 0 ? 3 : 4 - h), h, v, here);
			p.set(0, 4, v, "spruce_planks");
			for (int u = -2; u <= 2; u++) p.set(u, -1, v, "spruce_planks");
		}
		for (int u = -2; u <= 2; u++) for (int h = 0; h < 4 - Math.max(0, Math.abs(u) - 1) * 1; h++) if (h < 4 - Math.abs(u) || h == 0) p.set(u, h, 6, edge);
		p.set(0, 4, -1, "spruce_planks");
		p.set(0, 3, 2, "lantern[hanging=true]");
		p.set(-1, 0, 5, "red_bed[facing=north,part=head]");
		p.set(-1, 0, 4, "red_bed[facing=north,part=foot]");
		p.set(1, 0, 5, "barrel[facing=up]");
	}

	private void sledge(int x, int z) {
		if (s.toStart(x, z) < 6) return;
		for (int dx = -2; dx <= 2; dx++) for (int sgn : new int[] {-1, 1}) s.set(x + dx, 0, z + sgn, "dark_oak_slab[type=bottom]");
		s.set(x + 3, 0, z - 1, "dark_oak_stairs[facing=east]");
		s.set(x + 3, 0, z + 1, "dark_oak_stairs[facing=east]");
		for (int dx = -2; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) s.set(x + dx, 1, z + dz, "spruce_slab");
		s.set(x - 2, 1, z, "barrel[facing=up]");
		s.set(x - 1, 1, z, "barrel[facing=up]");
		s.set(x - 2, 2, z, "orange_carpet");
		s.set(x, 1, z, "orange_wool");
	}

	private void firs() {
		for (int i = 0; i < 190 * k; i++) {
			double a = i * 2.39996, d = r * 0.97 + (i * 7 % 13) * 1.05 * m, x = Math.cos(a) * d, z = Math.sin(a) * d;
			// One thick wood all around, with a few gaps in it.
			if (s.noise(x, z, 12, 58) < -0.42 || shore(x, z) < 2 || apart(a, -Math.PI / 2 + 0.35) < 0.6) continue;
			trees.fir(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, any(9, 17) * m, any(2.6, 3.4) * m, true, "spruce", "spruce", "spruce");
		}
	}

	/** Snow on everything of the ship that looks up and isn't the way over the deck. */
	private void frost() {
		int out = (int) ship.half + 10;
		for (int x = -out; x <= out; x++) for (int z = -out; z <= out; z++) for (int y = 38; y > 0; y--) {
			String at = s.get(x, y - 1, z);
			if (at == null || !s.empty(x, y, z)) continue;
			double[] p = ship.b.in(x, y, z);
			if (Math.abs(p[0]) > ship.half * 1.4 || Math.abs(p[2]) > ship.beam * 2.4) break;
			double[] w = bow.b.in(x, y, z);
			if (w[0] > bow.from - 2 && bow.skin(w[0], w[1], w[2]) < 2) break;
			boolean wood = at.contains("spruce") || at.contains("oak") || at.contains("wool");
			if (!wood || !Sketch.full(at)) continue;
			// Its masts are white on top, and one long drift lies across the deck.
			boolean deck = p[1] < ship.deckAt(p[0]) + 3.4;
			if (deck && (p[1] > ship.deckAt(p[0]) + 0.8 || ship.skin(p[0], p[1], p[2]) > -1.4)) break;
			double drift = Math.abs(p[0] - ship.half * 0.34 - p[2] * 0.9 + s.noise(x, z, 5, 58) * 2) / (3.2 * m);
			if (deck && drift > 1) break;
			s.set(x, y, z, "snow[layers=" + (deck ? drift < 0.4 ? 3 : 2 : 2) + "]");
			if (deck) break;
		}
	}
}
