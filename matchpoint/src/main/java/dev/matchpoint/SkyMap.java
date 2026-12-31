package dev.matchpoint;

/**
 * An old temple with a copper dome on a rock in the sky. Around it float the places of those who used to live here: a
 * mill, a garden, a broken gate and a small house, and between them everyone's own island.
 */
final class SkyMap extends Site {
	private static final String WHITE = "smooth_quartz", STONE = "stone_bricks";
	private static final Tones ROCK = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone", "stone"), DOME = Tones.of("waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "waxed_oxidized_cut_copper");
	/** How big the island in the middle is, and the ones around it. */
	private final double middle, small;
	/** How high the rock is that the temple stands on, and how wide. */
	private final int rock = 3;
	private final double plateau, wide;
	private final Mason mason;
	/** The islands between everyone's: which way they are, and how high. */
	private final java.util.List<double[]> between = new java.util.ArrayList<>();

	SkyMap(Sketch s) {
		super(s);
		mason = new Mason(s);
		middle = Math.max(11.5, 16 * k);
		small = Sketch.clamp(Math.min(6.2 * m, Math.TAU * s.startRadius / s.players * 0.33), 4, 8);
		wide = Math.min(middle * 0.44, 7.4 * m);
		plateau = wide + 3.4;
	}

	@Override
	void draw() {
		s.bottom = -26;
		int n = s.players;
		if (r >= 30) for (int i = 0; i < n; i += n >= 6 && n % 2 == 0 ? 2 : 1) {
			int[] a = s.start(i), b = s.start((i + 1) % n);
			double at = Math.atan2(a[1], a[0]) + (n == 1 ? Math.PI : Math.floorMod((int) Math.round((Math.atan2(b[1], b[0]) - Math.atan2(a[1], a[0])) * 1e6), (int) Math.round(Math.TAU * 1e6)) / 2e6);
			int story = between.size();
			double x = Math.cos(at) * out(), z = Math.sin(at) * out(), gap = 99;
			for (int j : new int[] {i, (i + 1) % n}) {
				int[] c = s.start(j);
				gap = Math.min(gap, far(c[0] - x, c[1] - z) - edge(c[0], c[1], x, z, home(j)) - edge(x, z, c[0], c[1], spot(story, x, z)));
			}
			between.add(new double[] {at, Math.min(Math.max(0, Math.floor((gap + 2.5) / 2)), 2 + story * 3 % 4 * 0.7)});
		}
		Forms.Flat land = blot(0, 0, middle, 0.16, 21);
		isle(0, 0, middle * 1.35, land, 21 * m, (x, z) -> 0, "grass_block", ROCK);
		for (int i = 0; i < n; i++) {
			int[] at = s.start(i);
			isle(at[0], at[1], small * 1.4, home(i), (9 + i * 5 % 4) * m, (x, z) -> 0, "grass_block", ROCK);
		}
		mount();
		int story = 0;
		for (double[] b : between) {
			double x = Math.cos(b[0]) * out(), z = Math.sin(b[0]) * out(), size = size();
			int y = (int) Math.round(b[1]);
			isle(x, z, size * 1.4, spot(story, x, z), (12 + story % 3 * 2) * m, (p, q) -> y, "grass_block", ROCK);
			arch(b[0], middle * 0.9, 0, out() - size * 0.8, y);
			place(story++, x, y, z, size, b[0]);
		}
		if (between.isEmpty() || n < 5) for (int i = 0; i < n; i++) arch(Math.atan2(s.start(i)[1], s.start(i)[0]), middle * 0.86, 0, far(s.start(i)[0], s.start(i)[1]) - small * 0.72, 0);
		crossings();
		temple();
		springs(land);
		climbs();
		homes();
		grounds(land);
		outer();
		Pockets.lips(s);
		clouds(6, r * 0.45, r * 1.05, -21);
	}

	/** The shape of someone's own island. */
	private Forms.Flat home(int i) {
		int[] at = s.start(i);
		return blot(at[0], at[1], small, 0.24, 30 + i);
	}

	/** The shape of an island between two of those. */
	private Forms.Flat spot(int story, double x, double z) {
		return blot(x, z, size(), 0.2, 50 + story);
	}

	private double size() {
		return Math.min(7.6 * m, out() * Math.sin(Math.PI / s.players) * 0.72);
	}

	/** How far it is from here to the shore on the way there. */
	private static double edge(double x, double z, double tx, double tz, Forms.Flat shape) {
		double l = far(tx - x, tz - z), d = 1;
		while (d < l && shape.at(x + (tx - x) / l * d, z + (tz - z) / l * d) < 0) d += 0.25;
		return d;
	}

	/** How far out the islands in between are. */
	private double out() {
		return Forms.mix(middle, s.startRadius, 0.68);
	}

	private boolean free(double a, double at, double room) {
		for (double w : ways()) if (apart(w, a) * at < room) return false;
		return true;
	}

	/** Which ways bridges come to the middle from. */
	private double[] ways() {
		int n = s.players;
		java.util.stream.DoubleStream direct = java.util.stream.IntStream.range(0, n).mapToDouble(i -> Math.atan2(s.start(i)[1], s.start(i)[0])), others = between.stream().mapToDouble(b -> b[0]);
		return between.isEmpty() ? direct.toArray() : n < 5 ? java.util.stream.DoubleStream.concat(direct, others).toArray() : others.toArray();
	}

	/** A stone arch that starts in the direction of the middle and ends further out. */
	private void arch(double a, double from, double y0, double to, double y1) {
		double ux = Math.cos(a), uz = Math.sin(a), mid = (from + to) / 2, half = Math.max(1, (to - from) / 2), rise = Math.min(1.6, half * 0.24), side = r < 30 ? 1.4 : 1.9;
		Forms.Flat top = (x, z) -> {
			double t = Sketch.clamp((x * ux + z * uz - mid) / half, -1, 1);
			return Forms.mix(y0, y1, (t + 1) / 2) + rise * (1 - t * t);
		};
		Forms.Form deck = (x, y, z) -> {
			double t = (x * ux + z * uz - mid) / half, h = top.at(x, z);
			return Math.max(Math.max(Math.abs(t * half) - half, Math.abs(-x * uz + z * ux) - side), Math.max(y - h + 0.5, h - 1.8 - t * t * Math.min(4.5, half * 0.7) - y));
		};
		double x0 = Math.min(ux * from, ux * to) - 3, x1 = Math.max(ux * from, ux * to) + 3, z0 = Math.min(uz * from, uz * to) - 3, z1 = Math.max(uz * from, uz * to) + 3;
		sculpt.make(deck, x0, Math.min(y0, y1) - 7, z0, x1, Math.max(y0, y1) + 4, z1, (x, y, z, up, in) -> up > 0.4 ? Math.abs(-x * uz + z * ux) > side - 0.9 ? "polished_andesite" : STONE : Tones.of("cobblestone", STONE, STONE).at(s, 0.6, x, y, z));
		for (int x = (int) x0; x <= x1; x++) for (int z = (int) z0; z <= z1; z++) if (Math.abs(x * ux + z * uz - mid) <= half && Math.abs(-x * uz + z * ux) <= side) s.floor(x, z, (int) Math.ceil(top.at(x, z) - 0.2));
		// A pair of posts where it begins.
		for (int q : new int[] {-1, 1}) {
			double px = ux * (to + 0.8) - uz * q * (side + 0.9), pz = uz * (to + 0.8) + ux * q * (side + 0.9);
			int x = (int) Math.round(px), z = (int) Math.round(pz), y = s.floor(x, z);
			if (!s.solid(x, y - 1, z) || s.toStart(x, z) < 2) continue;
			s.set(x, y, z, "stone_brick_wall");
			s.set(x, y + 1, z, "lantern");
		}
	}

	/** Planks between neighbors: solid ones to the islands in between, and hanging ones where there's none. */
	private void crossings() {
		int n = s.players;
		if (r < 30 || n < 3) return;
		for (int i = 0; i < n; i++) {
			int[] a = s.start(i), b = s.start((i + 1) % n);
			double[] here = null;
			for (double[] t : between) if (apart(t[0], Math.atan2(a[1], a[0])) < Math.TAU / n * 0.6 && apart(t[0], Math.atan2(b[1], b[0])) < Math.TAU / n * 0.6) here = t;
			int next = (i + 1) % n;
			if (here == null) {
				plank(a[0], 0, a[1], small * 0.82, b[0], 0, b[1], small * 0.82, 1, 1.9);
				continue;
			}
			double x = Math.cos(here[0]) * out(), z = Math.sin(here[0]) * out();
			Forms.Flat there = spot(between.indexOf(here), x, z);
			ramp(a, home(i), x, z, there, here[1]);
			ramp(b, home(next), x, z, there, here[1]);
		}
	}

	/** Planks that climb from someone's shore to the shore of an island that lies higher. */
	private void ramp(int[] at, Forms.Flat home, double x, double z, Forms.Flat there, double up) {
		long y = Math.round(up);
		double l = far(x - at[0], z - at[1]), from = edge(at[0], at[1], x, z, home), to = edge(x, z, at[0], at[1], there);
		if (l - from - to < 0.5 && y == 0) return;
		// Where the two are close, it starts on the grass.
		double run = l - from - to, in = from - Math.max(0.6, y * 2 - run + 0.5);
		plank(at[0], 0, at[1], Math.max(2.2, in), x, y, z, to - 0.6, 1.4, 0);
	}

	private void plank(double x0, double y0, double z0, double in0, double x1, double y1, double z1, double in1, double half, double sag) {
		double dx = x1 - x0, dz = z1 - z0, l = far(dx, dz), ux = dx / l, uz = dz / l;
		double ax = x0 + ux * in0, az = z0 + uz * in0, bx = x1 - ux * in1, bz = z1 - uz * in1;
		if (l - in0 - in1 < 1.5) return;
		span(ax, y0, az, bx, y1, bz, half, sag, "spruce_planks", "spruce_planks");
		// A rail along both sides near its ends. In the middle there's nothing to hold on to.
		double all = l - in0 - in1;
		for (double t = 0; t <= 1; t += 0.5 / all) for (int sgn : new int[] {-1, 1}) {
			if (t > 0.3 && t < 0.7) continue;
			int px = (int) Math.round(Forms.mix(ax, bx, t) - uz * sgn * half), pz = (int) Math.round(Forms.mix(az, bz, t) + ux * sgn * half);
			if (s.toStart(px, pz) < 3) continue;
			for (int y = (int) Math.ceil(Math.max(y0, y1)) + 1; y > Math.min(y0, y1) - sag - 2; y--) if (s.solid(px, y - 1, pz) || !s.empty(px, y - 1, pz)) {
				if (s.get(px, y - 1, pz).startsWith("spruce_planks") && s.empty(px, y, pz)) s.set(px, y, pz, "spruce_fence");
				break;
			}
		}
		// Two posts with a lamp at each end of it.
		for (int end = 0; end < 2; end++) for (int sgn : new int[] {-1, 1}) {
			double x = (end == 0 ? ax : bx) - uz * sgn * (half + 0.6), z = (end == 0 ? az : bz) + ux * sgn * (half + 0.6);
			int px = (int) Math.round(x), pz = (int) Math.round(z), y = (int) Math.ceil((end == 0 ? y0 : y1) + 0.7);
			if (s.toStart(px, pz) < 2.5) continue;
			while (y > (end == 0 ? y0 : y1) - 3 && !s.solid(px, y - 1, pz) && s.empty(px, y - 1, pz)) y--;
			if (!s.solid(px, y - 1, pz) || !s.empty(px, y, pz) || !s.empty(px, y + 1, pz)) continue;
			s.set(px, y, pz, "spruce_fence");
			s.set(px, y + 1, pz, "lantern");
		}
	}

	/** The rock under the temple, and stairs up to it from every bridge. */
	private void mount() {
		Forms.Form body = rocks.layered((x, y, z) -> Math.max(far(x, z) - plateau - s.noise(x, z, 6, 23) * 1.1 + (y - 1) * 0.22, y - rock + 0.5), 1.4, 0.7, 24);
		rocks.stone(body, -plateau - 3, -1, -plateau - 3, plateau + 3, rock + 1, plateau + 3, 0, rock, ROCK);
		s.disc(plateau + 3, (x, z, d) -> {
			for (int y = rock; y >= 0; y--) if (s.solid(x, y, z)) {
				if (y == rock - 1 && d < plateau - 0.4) s.set(x, y, z, "grass_block");
				s.floor(x, z, y + 1);
				return;
			}
		});
		for (double a : ways()) {
			double c = Math.cos(a), sn = Math.sin(a), half = r < 30 ? 1.4 : 1.9, from = plateau + rock * 2 - 1.4, to = plateau - 1.4;
			sculpt.make((x, y, z) -> {
				double along = x * c + z * sn, off = Math.abs(-x * sn + z * c), h = rock * Sketch.clamp((from - along) / (from - to), 0, 1);
				return Math.max(Math.max(off - half - 0.95, Math.max(along - from, to - 0.5 - along)), y - Math.min(rock, h + (off > half ? 0.9 : 0)) + 0.5);
			}, Math.min(c * from, c * to) - 4, 0, Math.min(sn * from, sn * to) - 4, Math.max(c * from, c * to) + 4, rock + 1, Math.max(sn * from, sn * to) + 4, (x, y, z, up, in) -> Math.abs(-x * sn + z * c) > half ? STONE : "polished_andesite");
			s.disc(from + 3, (x, z, d) -> {
				double along = x * c + z * sn;
				if (along < to - 1 || along > from + 1 || Math.abs(-x * sn + z * c) > half + 1) return;
				for (int y = rock + 1; y >= 0; y--) if (s.solid(x, y, z) || s.get(x, y, z) != null) {
					s.floor(x, z, y + 1);
					return;
				}
			});
		}
	}

	/** A few rocks to climb back up between the bridges, for whoever ends up on the grass. */
	private void climbs() {
		double[] ways = java.util.Arrays.stream(ways()).map(a -> Math.floorMod((long) (a * 1e6), (long) (Math.TAU * 1e6)) / 1e6).sorted().toArray();
		for (int i = 0; i < ways.length; i++) {
			double next = i + 1 < ways.length ? ways[i + 1] : ways[0] + Math.TAU, a = (ways[i] + next) / 2, c = Math.cos(a), sn = Math.sin(a);
			s.disc(plateau + 5, (x, z, d) -> {
				double along = x * c + z * sn, off = Math.abs(-x * sn + z * c);
				if (along < 0 || off > 1.3) return;
				int h = (int) Math.floor((plateau + 3.6 - along) / 1.4);
				if (h < 1 || !s.solid(x, -1, z)) return;
				for (int y = 0; y < Math.min(h, rock); y++) if (!s.solid(x, y, z)) s.set(x, y, z, "andesite");
				if (s.floor(x, z) < Math.min(h, rock)) s.floor(x, z, Math.min(h, rock));
			});
		}
	}

	private void temple() {
		double ring = wide - 1.3;
		int foot = rock + 1, high = (int) Math.round(8 * m) + 1;
		// Two rings of steps, half a block each.
		for (int i = 0; i < 2; i++) {
			double w = wide + (1 - i) * 1.05, h = rock + 0.5 + i * 0.5;
			sculpt.make(Forms.drum(0, rock - 1, 0, h - 0.5, w, w), -w - 1, rock, -w - 1, w + 1, h, w + 1, (x, y, z, up, in) -> WHITE);
		}
		s.disc(wide + 1.2, (x, z, d) -> {
			if (d <= wide) {
				double ray = Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / 8)) * d;
				s.set(x, foot - 1, z, d > wide - 1.05 ? WHITE : d < 1.6 ? "gold_block" : Math.abs(d - ring * 0.62) < 0.55 || d < ring * 0.62 && ray < 0.55 ? "waxed_oxidized_cut_copper" : d > ring - 1 ? "polished_andesite" : WHITE);
			}
			s.floor(x, z, foot);
		});
		int count = 6;
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + 0.5) / count, x = Math.cos(a) * ring, z = Math.sin(a) * ring;
			int cx = (int) Math.round(x), cz = (int) Math.round(z);
			// Square feet and heads, and a shaft that's a cross, so it catches the light.
			for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int y = foot; y < foot + high; y++) s.set(cx + d[0], y, cz + d[1], "quartz_pillar");
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				s.set(cx + dx, foot, cz + dz, Math.abs(dx) + Math.abs(dz) == 2 ? WHITE + "_slab" : WHITE);
				s.set(cx + dx, foot + high - 1, cz + dz, Math.abs(dx) + Math.abs(dz) == 2 ? WHITE + "_slab[type=top]" : WHITE);
			}
		}
		// A ring of stone on the columns, and the dome on that.
		double y = foot + high - 0.5;
		sculpt.make(Forms.both(Forms.drum(0, y, 0, y + 1.5, ring + 1.5, ring + 1.5), (x, h, z) -> ring - 1.4 - far(x, z)), -ring - 3, y, -ring - 3, ring + 3, y + 2, ring + 3, (x, h, z, up, in) -> WHITE);
		double dome = ring + 0.9;
		Forms.Form shell = Forms.both(Forms.hollow(Forms.egg(0, y + 1.4, 0, dome, dome * 0.9, dome), 1.15), Forms.above(y + 1.4));
		sculpt.make(shell, -dome - 1, y + 1, -dome - 1, dome + 1, y + dome + 2, dome + 1, (x, h, z, up, in) -> Math.abs(Math.IEEEremainder(Math.atan2(z, x) - Math.PI / count, Math.TAU / count)) * far(x, z) < 0.7 ? WHITE : DOME.at(s, (h - y) / dome, x, h, z));
		double top = y + dome * 0.9 + 1.4;
		sculpt.make(Forms.all(Forms.drum(0, top - 0.6, 0, top + 0.6, 1.6, 1.6), Forms.ball(0, top + 1.6, 0, 1.1)), -3, top - 1, -3, 3, top + 4, 3, (x, h, z, up, in) -> h > top + 0.4 ? "gold_block" : WHITE);
		s.set(0, (int) Math.round(top + 3), 0, "lightning_rod[facing=up]");
		s.heart = foot;
		s.light(0, foot + 3, 0, 13);
	}

	/** Water that comes out of the rock, crosses the grass and runs over the edge. */
	private void springs(Forms.Flat land) {
		int count = 0;
		for (double a = 0.5; a < 6.5 && count < 2; a += 0.12) {
			if (!free(a, middle * 0.8, r < 30 ? 3.4 : 4.6) || count == 1 && a < 3.4) continue;
			count++;
			double c = Math.cos(a), sn = Math.sin(a), from = plateau - 1.5;
			Forms.Flat bed = way(1.5, new double[] {c * from, sn * from}, new double[] {c * middle * 0.88 - sn * 1.2, sn * middle * 0.88 + c * 1.2}, new double[] {c * middle * 1.4, sn * middle * 1.4});
			s.disc(middle * 1.3, (x, z, d) -> {
				if (bed.at(x, z) > 0) return;
				if (land.at(x, z) < 0) {
					int y = s.floor(x, z);
					if (y >= rock) {
						s.set(x, rock - 1, z, "water");
						s.floor(x, z, rock);
						return;
					}
					for (int h = rock; h >= 0; h--) s.clear(x, h, z);
					s.set(x, -1, z, "water");
					if (d < plateau + 1.6) for (int h = 0; h < rock; h++) s.set(x, h, z, "water[level=8]");
					s.floor(x, z, 0);
				} else if (land.at(x, z) < 1) for (int y = -1; y > -21; y--) {
					if (!s.empty(x, y, z)) break;
					s.set(x, y, z, "water[level=8]");
				}
			});
			// It ends in a cloud of its own.
			double edge = middle * 0.7;
			while (land.at(c * edge, sn * edge) < 0.5 && edge < middle * 1.5) edge += 0.5;
			for (int i = -1; i <= 1; i++) {
				double x = c * edge - sn * i * 4.5, z = sn * edge + c * i * 4.5, big = i == 0 ? 5.5 : 3.8;
				sculpt.make(Forms.both(Forms.egg(x, -20, z, big, big * 0.45, big * 0.85), Forms.above(-20.6)), x - 7, -21, z - 7, x + 7, -15, z + 7, (p, h, q, up, in) -> cloud(), false, false);
			}
		}
	}

	// The islands in between

	private void place(int story, double x, int y, double z, double size, double a) {
		int cx = (int) Math.round(x + Math.cos(a) * size * 0.2), cz = (int) Math.round(z + Math.sin(a) * size * 0.2);
		switch (story % 4) {
			case 0 -> mill(cx, y, cz, size, a);
			case 1 -> gate(cx, y, cz, size, a);
			case 2 -> garden(cx, y, cz, size, a);
			default -> house(cx, y, cz, size, a);
		}
	}

	/** Which quarter turn looks the most in this direction. */
	private static int quarter(double a) {
		return Math.floorMod((int) Math.round((a - Math.PI / 2) / (Math.PI / 2)), 4);
	}

	/** A white mill with a wooden cap and four sails. */
	private void mill(int x, int y, int z, double size, double a) {
		double foot = 2.8, tall = 13;
		sculpt.make(Forms.drum(x, y - 1, z, y + tall, foot + 0.35, foot - 0.75), x - 5, y - 1, z - 5, x + 5, y + tall + 1, z + 5, (p, h, q, up, in) -> h < y + 1 ? STONE : in > 1.3 ? null : h == y + 5 ? "stripped_spruce_wood" : "calcite");
		for (int h = y; h < y + tall; h++) for (int p = -1; p <= 1; p++) for (int q = -1; q <= 1; q++) s.clear(x + p, h, z + q);
		mason.cone(x, y + tall, z, foot + 0.4, 5.2, Tones.of("dark_oak_planks", "spruce_planks", "spruce_planks"), "dark_oak_planks");
		int turn = quarter(a + Math.PI);
		Mason.Plot p = new Mason.Plot(s, x, y, z, turn);
		for (int h = 0; h < 2; h++) for (int v = -4; v <= 0; v++) p.clear(0, h, v);
		p.set(0, 2, -3, "stone_brick_stairs[facing=north,half=top]");
		for (int u : new int[] {-1, 1}) for (int h = 0; h < 2; h++) p.set(u, h, -3, STONE);
		for (int h : new int[] {3, 8}) for (int q = 1; q < 4; q++) {
			Mason.Plot w = new Mason.Plot(s, x, y, z, turn + q);
			for (int v = -3; v <= 0; v++) if (w.get(0, h, v) != null) w.set(0, h, v, v == 0 ? null : "glass_pane");
		}
		// Four sails in a straight cross: a beam, and a frame with cloth on one side of it.
		int hub = 12, far = (int) Math.min(8, size + 1.6);
		p.set(0, hub, -3, "stripped_spruce_log[axis=z]");
		p.set(0, hub, -4, "stripped_spruce_log[axis=z]");
		int[][] arms = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
		for (int[] arm : arms) for (int t = 1; t <= far; t++) {
			p.set(arm[0] * t, hub + arm[1] * t, -5, "stripped_spruce_wood");
			if (t > 1) for (int w = 1; w < 3; w++) p.set(arm[0] * t - arm[1] * w, hub + arm[1] * t + arm[0] * w, -5, "white_wool");
		}
		p.set(0, hub, -5, "dark_oak_log[axis=z]");
		// Grain on the sunny side.
		field(x, y, z, size, a);
	}

	private void field(int x, int y, int z, double size, double a) {
		double cx = x - Math.cos(a) * size * 0.1 - Math.sin(a) * size * 0.78, cz = z - Math.sin(a) * size * 0.1 + Math.cos(a) * size * 0.78;
		for (int p = -3; p <= 3; p++) for (int q = -3; q <= 3; q++) {
			int gx = (int) Math.round(cx) + p, gz = (int) Math.round(cz) + q;
			if (far(p, q) > 3.4 || !on(gx, gz, "grass_block") || s.floor(gx, gz) != y || !s.empty(gx, y, gz)) continue;
			boolean edge = false;
			for (int[] d : SIDES) edge |= !s.solid(gx + d[0], y - 1, gz + d[1]);
			if (edge) continue;
			s.set(gx, y - 1, gz, p == 0 && q == 0 ? "water" : "farmland[moisture=7]");
			if (p != 0 || q != 0) s.set(gx, y, gz, "wheat[age=" + (s.random.nextInt(5) == 0 ? 6 : 7) + "]");
		}
	}

	/** What's left of a gate as big as a house. Nobody knows where it went. */
	private void gate(int x, int y, int z, double size, double a) {
		double c = -Math.sin(a), sn = Math.cos(a), wide = Math.min(3.8, size * 0.6), high = 9.5;
		Forms.Form ring = (p, h, q) -> {
			double u = (p - x) * c + (q - z) * sn, v = -(p - x) * sn + (q - z) * c, d = far(u, (h - y - high * 0.46)), low = h - y < high * 0.46 ? Math.abs(Math.abs(u) - wide) : Math.abs(d - wide);
			// A piece broke out of its top.
			double gap = far(u - 1.6, h - y - high * 0.46 - wide) - 1.9;
			return Math.max(Math.max(low - 1, Math.abs(v) - 1.1), -gap);
		};
		sculpt.make(Forms.rough(ring, s, 0.2, 2.4, 25), x - 7, y - 1, z - 7, x + 7, y + high + 3, z + 7, (p, h, q, up, in) -> up > 0.55 ? "mossy_stone_bricks" : Math.floorMod(h - y, 4) == 3 ? "chiseled_stone_bricks" : h < y + 1 ? "polished_andesite" : Tones.of("cobblestone", STONE, STONE).at(s, 0.6, p, h, q));
		// The piece lies where it fell.
		double fx = x + c * 1.8 - Math.cos(a) * 3.1, fz = z + sn * 1.8 - Math.sin(a) * 3.1;
		sculpt.make(rocks.shard(fx, y + 0.3, fz, 1.6, 1.1, 1.3, 1), fx - 3, y - 1, fz - 3, fx + 3, y + 3, fz + 3, (p, h, q, up, in) -> up > 0.5 ? "mossy_stone_bricks" : STONE);
		s.disc((int) Math.ceil(r + 6), (p, q, d) -> {
			double u = Math.abs((p - x) * c + (q - z) * sn), v = Math.abs(-(p - x) * sn + (q - z) * c);
			if (u < wide - 0.6 && v < 2.6 && s.floor(p, q) == y && s.empty(p, y, q) && s.solid(p, y - 1, q)) s.set(p, y - 1, q, "polished_andesite");
		});
		s.light(x, y + 3, z, 12);
		trees.birch(x + c * (wide + 2.2), y, z + sn * (wide + 2.2), 8, 1.9, "oak", "birch", "birch");
	}

	/** A round pond with a cherry tree that leans over it. */
	private void garden(int x, int y, int z, double size, double a) {
		double wide = size * 0.44, px = x - Math.cos(a) * size * 0.12, pz = z - Math.sin(a) * size * 0.12;
		s.disc((int) Math.ceil(r + 6), (p, q, d) -> {
			double in = far(p - px, q - pz) - wide * (1 + 0.12 * s.noise(p, q, 3, 26));
			if (s.floor(p, q) != y || !s.solid(p, y - 1, q) || in > 1.1) return;
			if (in > 0) {
				if (s.random.nextInt(5) < 3) s.set(p, y - 1, q, "mossy_cobblestone");
				return;
			}
			s.set(p, y - 1, q, "water");
			s.set(p, y - 2, q, "clay");
			if (in > -1.4 && s.random.nextInt(4) == 0) s.set(p, y, q, "lily_pad");
		});
		double b = a + 0.75;
		trees.cherry(px + Math.cos(b) * (wide + 1.8), y, pz + Math.sin(b) * (wide + 1.8), 0.95 * Math.min(1.1, m), b + Math.PI);
		// A bench to look at it from.
		int turn = quarter(a + Math.PI);
		int bx = (int) Math.round(px + Math.cos(a - 1.1) * (wide + 2.2)), bz = (int) Math.round(pz + Math.sin(a - 1.1) * (wide + 2.2));
		Mason.Plot p = new Mason.Plot(s, bx, y, bz, turn);
		if (s.solid(bx, y - 1, bz)) for (int u = -1; u <= 1; u++) if (s.solid(p.wx(u, 0), y - 1, p.wz(u, 0))) p.set(u, 0, 0, "spruce_stairs[facing=north]");
	}

	/** Someone still lives here. */
	private void house(int x, int y, int z, double size, double a) {
		Houses houses = new Houses(s);
		Houses.Style st = new Houses.Style();
		st.wall = "calcite";
		st.post = "stripped_spruce_log";
		st.beam = "stripped_spruce_log";
		st.trim = "dark_oak_planks";
		st.floor = "spruce_planks";
		st.roof = Tones.of("dark_oak_planks", "spruce_planks", "spruce_planks");
		int turn = quarter(a + Math.PI), half = size > 6.4 ? 3 : 2, deep = 6;
		int[] d = {turn == 1 ? 1 : turn == 3 ? -1 : 0, turn == 0 ? -1 : turn == 2 ? 1 : 0};
		Mason.Plot p = new Mason.Plot(s, x - d[0] * 2, y, z - d[1] * 2, turn);
		for (int u = -half - 1; u <= half + 1; u++) for (int v = 0; v <= deep + 1; v++) for (int h = -1; h > -4; h--) if (!s.solid(p.wx(u, v), y + h, p.wz(u, v)) && Math.abs(u) <= half && v <= deep) p.set(u, h, v, "cobblestone");
		houses.build(p, half, deep, 1, true, st);
		houses.chimney(p, half, 4, 0, 8, "cobblestone");
		for (int u : new int[] {-2, 2}) p.add(u, 0, -1, "potted_oxeye_daisy");
		for (int v = -1; v > -5; v--) for (int u = -0; u <= 0; u++) if (s.solid(p.wx(u, v), y - 1, p.wz(u, v))) p.set(u, -1, v, "dirt_path");
		double bx = x - Math.sin(a) * size * 0.8, bz = z + Math.cos(a) * size * 0.8;
		if (s.solid((int) Math.round(bx), y - 1, (int) Math.round(bz))) trees.oak(bx, y, bz, 0.6, "oak_wood", "oak", "oak", "azalea");
	}

	// Everything green

	/** Everyone's own island: a tree, a rock, a low wall at the far side, and flowers. */
	private void homes() {
		for (int i = 0; i < s.players; i++) {
			int[] st = s.start(i);
			double a = Math.atan2(st[1], st[0]), side = i % 2 == 0 ? 1 : -1, out = small * 0.66, x = st[0] + Math.cos(a + 0.5 * side) * out, z = st[1] + Math.sin(a + 0.5 * side) * out;
			switch (i % 4) {
				case 0 -> trees.oak(x, 0, z, 0.68 * m, "oak_wood", "oak", "oak", "azalea");
				case 2 -> grove(x, z, a);
				default -> trees.birch(x, 0, z, 10 * m, 2.4 * m, "oak", "birch", "birch");
			}
			rocks.outcrop(st[0] + Math.cos(a - 1.1 * side) * out * 1.12, -0.8, st[1] + Math.sin(a - 1.1 * side) * out * 1.12, 1.5 * m, 2.6 * m, Rocks.GRAY);
			bed(st[0] + Math.cos(a - 0.35 * side) * out, st[1] + Math.sin(a - 0.35 * side) * out, small * 0.36, i % 2 == 0 ? "oxeye_daisy" : "cornflower");
		}
	}

	/** Three white trunks that came from the same root. */
	private void grove(double x, double z, double a) {
		for (int i = 0; i < 3; i++) {
			double b = a + i * Math.TAU / 3 + 0.5, px = x + Math.cos(b) * 1.7 * m, pz = z + Math.sin(b) * 1.7 * m;
			if (s.solid((int) Math.round(px), -1, (int) Math.round(pz)) && s.toStart((int) px, (int) pz) > 2.5) trees.birch(px, 0, pz, (10.5 - i * 2.2) * m, (2.4 - i * 0.3) * m, "oak", "birch", "birch");
		}
	}

	/** One kind of flower, close together. */
	private void bed(double x, double z, double size, String flower) {
		for (int a = (int) (x - size - 1); a <= x + size + 1; a++) for (int c = (int) (z - size - 1); c <= z + size + 1; c++) {
			double d = far(a - x, c - z) - size * (1 + 0.3 * s.noise(a, c, 2.5, 27));
			int y = s.floor(a, c);
			if (d < 0 && on(a, c, "grass_block") && s.empty(a, y, c) && s.toStart(a, c) > 1.6) s.set(a, y, c, s.random.nextInt(4) == 0 ? "short_grass" : flower);
		}
	}

	private void grounds(Forms.Flat land) {
		double at = middle * 0.86;
		int planted = 0;
		int n = s.players;
		for (double a = 0.2; a < 6.4; a += 0.17) {
			if (!free(a, at, r < 30 ? 3 : 4) || on((int) Math.round(Math.cos(a) * at), (int) Math.round(Math.sin(a) * at), "water") || s.floor((int) Math.round(Math.cos(a) * at), (int) Math.round(Math.sin(a) * at)) != 0) continue;
			double x = Math.cos(a) * at, z = Math.sin(a) * at, near = 9;
			for (int i = 0; i < n; i++) near = Math.min(near, apart(a, Math.atan2(s.start(i)[1], s.start(i)[0])));
			// Nothing tall between somebody's own island and the temple.
			if (near < Math.min(0.55, 1.6 / n + 0.15)) {
				boulder(x, 0, z, 1.5 * m, 1.6 * m, Rocks.GRAY, "moss_block");
				bush(x + 1.6 * m, 0, z, 1.2 * m, 1, "azalea", "flowering_azalea");
				a += (r < 30 ? 5.2 : 6.2) / at;
				continue;
			}
			switch (planted++ % 4) {
				case 0, 1 -> grove(x, z, a);
				case 2 -> rocks.outcrop(x, -0.6, z, 2 * m, 3 * m, Rocks.GRAY);
				default -> trees.oak(x, 0, z, 0.72 * m, "oak_wood", "oak", "oak", "azalea");
			}
			a += (r < 30 ? 5.2 : 6.2) / at;
		}
		s.disc(r + 6, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!on(x, z, "grass_block") || !s.empty(x, y, z)) return;
			double soft = s.noise(x, z, 5, 60);
			if (soft > 0.4 && s.random.nextInt(3) == 0) s.set(x, y, z, "short_grass");
			else if (soft < -0.5 && s.random.nextInt(2) == 0) s.set(x, y, z, soft < -0.72 ? "allium" : "azure_bluet");
		});
	}

	/** Two islands nobody gets to, further out and higher up. */
	private void outer() {
		for (double[] t : new double[][] {{-2.45, 1.22, 11, 5}, {0.62, 1.24, 7, 4.4}}) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1], size = Math.min(t[3] * m, r + 13 - far(x, z));
			if (size < 3) continue;
			int y = (int) t[2];
			isle(x, z, size * 1.4, blot(x, z, size, 0.2, 70), 10 * m, (a, b) -> y, "grass_block", ROCK);
			for (int i = 0; i < 3; i++) {
				double a = t[0] + Math.PI + (i - 1) * 0.9, px = x + Math.cos(a) * size * 0.5, pz = z + Math.sin(a) * size * 0.5, tall = 5.5 - i * 1.7;
				sculpt.make(Forms.drum(px, y, pz, y + tall, 0.9, 0.9), px - 2, y, pz - 2, px + 2, y + tall, pz + 2, (p, h, q, up, in) -> WHITE);
			}
			trees.birch(x + Math.cos(t[0]) * size * 0.3, y, z + Math.sin(t[0]) * size * 0.3, 8.5, 2.2, "oak", "birch", "birch");
		}
	}

	/** Below everything, so that nobody looks into nothing. */
}
