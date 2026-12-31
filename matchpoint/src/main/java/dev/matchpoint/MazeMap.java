package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Rings of hedges around a glass house. Wherever there's a way further in, the hedge blooms. */
final class MazeMap extends Site {
	/** From one hedge to the next: two for the hedge, three for the way. The first way goes around the middle at 8.5. */
	private static final int PITCH = 5;
	private static final double FIRST = 8.5;
	private static final int HIGH = 4;
	private static final String RIB = "waxed_oxidized_cut_copper";
	private final int rings;
	/** How many parts every ring has, and what's open: to the next part of the ring, and to the ring outside. */
	private final int[] parts;
	private final boolean[][] along, outward;
	/** Open places in the maze: ring, angle, and how far they reach. */
	private final List<double[]> courts = new ArrayList<>();

	MazeMap(Sketch s) {
		super(s);
		rings = Math.max(3, (int) Math.floor((r - 2 - FIRST + 2.5) / PITCH) + 1);
		parts = new int[rings];
		along = new boolean[rings][];
		outward = new boolean[rings][];
		for (int i = 0; i < rings; i++) {
			// Twice as many whenever there's room for it, so the parts of two rings line up.
			parts[i] = i == 0 ? 6 : Math.TAU * way(i) / (parts[i - 1] * 2) > 8 ? parts[i - 1] * 2 : parts[i - 1];
			along[i] = new boolean[parts[i]];
			outward[i] = new boolean[parts[i]];
		}
	}

	private static double way(int ring) {
		return FIRST + ring * PITCH;
	}

	@Override
	void draw() {
		s.bottom = -4;
		land(r + 13, (x, z) -> far(x, z) < edge() + 6 ? 0 : Math.max(0, s.noise(x, z, 12, 100) + 0.3) * 2.6 * Sketch.smooth(far(x, z), edge() + 6, edge() + 10), (x, y, z) -> "grass_block", (x, y, z) -> y > -2 ? "dirt" : "stone");
		coast(edge() + 7, r + 13, "stone");
		plan();
		hedges();
		courts();
		house();
		around();
	}

	private double edge() {
		return way(rings - 1) + 2.5;
	}

	// Where the ways are

	private void plan() {
		int count = r < 30 ? 2 : r < 50 ? 4 : 7;
		double turn = any(0, Math.TAU);
		for (int i = 0; i < count; i++) {
			int ring = r < 30 ? 1 : 1 + (i % 2 == 0 ? 1 : rings - 4 > 1 ? rings - 4 : 0) + (r > 50 ? i % 3 : 0);
			double a = turn + Math.TAU * i / count, d = way(Math.min(rings - 2, ring)) + 2.5;
			courts.add(new double[] {Math.cos(a) * d, Math.sin(a) * d, r < 30 ? 4 : r < 50 ? 6.4 : 7.4, i});
		}
		// Every part gets reached from one other part first, and then a third of what's left opens too.
		boolean[][] seen = new boolean[rings][];
		for (int i = 0; i < rings; i++) seen[i] = new boolean[parts[i]];
		ArrayDeque<int[]> open = new ArrayDeque<>();
		open.push(new int[] {0, 0});
		seen[0][0] = true;
		while (!open.isEmpty()) {
			int[] at = open.peek();
			List<int[]> next = new ArrayList<>();
			for (int[] n : around(at[0], at[1])) if (!seen[n[0]][n[1]]) next.add(n);
			if (next.isEmpty()) {
				open.pop();
				continue;
			}
			int[] to = next.get(s.random.nextInt(next.size()));
			join(at, to);
			seen[to[0]][to[1]] = true;
			open.push(to);
		}
		for (int i = 0; i < rings; i++) for (int j = 0; j < parts[i]; j++) {
			if (s.random.nextInt(100) < 38) along[i][j] = true;
			if (i + 1 < rings && s.random.nextInt(100) < 24) outward[i + 1][j * (parts[i + 1] / parts[i])] = true;
		}
		// The first way goes all around the middle.
		java.util.Arrays.fill(along[0], true);
	}

	private List<int[]> around(int ring, int part) {
		List<int[]> out = new ArrayList<>();
		out.add(new int[] {ring, (part + 1) % parts[ring]});
		out.add(new int[] {ring, (part + parts[ring] - 1) % parts[ring]});
		if (ring > 0) out.add(new int[] {ring - 1, part / (parts[ring] / parts[ring - 1])});
		if (ring + 1 < rings) for (int k = 0; k < parts[ring + 1] / parts[ring]; k++) out.add(new int[] {ring + 1, part * (parts[ring + 1] / parts[ring]) + k});
		return out;
	}

	private void join(int[] a, int[] b) {
		if (a[0] == b[0]) {
			int n = parts[a[0]];
			if ((a[1] + 1) % n == b[1]) along[a[0]][a[1]] = true;
			else along[a[0]][b[1]] = true;
		} else {
			int[] out = a[0] > b[0] ? a : b;
			outward[out[0]][out[1]] = true;
		}
	}

	/** How deep in a hedge a spot is, or less than nothing on a way. */
	private double hedge(double x, double z) {
		double d = far(x, z);
		if (d < way(0) - 2.5 - 0.5 || d > edge() + 1) return -9;
		double turn = Math.atan2(z, x) / Math.TAU;
		if (turn < 0) turn += 1;
		int ring = (int) Math.floor((d - (FIRST - PITCH / 2.0)) / PITCH);
		double best = -9;
		// The hedge between two rings.
		for (int i = Math.max(0, ring); i <= ring + 1; i++) {
			double line = FIRST - PITCH / 2.0 + i * PITCH, in = 1.05 - Math.abs(d - line);
			if (i == 0 || i > rings) continue;
			if (i < rings) {
				int part = (int) (turn * parts[i]);
				double mid = (part + 0.5) / parts[i], off = Math.abs(Math.IEEEremainder(turn - mid, 1)) * Math.TAU * line;
				if (outward[i][part]) in = Math.min(in, off - 1.7);
			} else {
				// Two gates to the outside.
				for (double gate : new double[] {0.25, 0.75}) in = Math.min(in, Math.abs(Math.IEEEremainder(turn - gate, 1)) * Math.TAU * line - 2.2);
			}
			best = Math.max(best, in);
		}
		// The hedge across a way.
		if (ring >= 0 && ring < rings) {
			double at = turn * parts[ring];
			int line = (int) Math.round(at) % parts[ring], before = (line + parts[ring] - 1) % parts[ring];
			if (!along[ring][before]) best = Math.max(best, 1.05 - Math.abs(Math.IEEEremainder(at - line, parts[ring])) / parts[ring] * Math.TAU * d);
		}
		for (double[] c : courts) best = Math.min(best, far(x - c[0], z - c[1]) - c[2]);
		return Math.min(best, s.toStart((int) Math.round(x), (int) Math.round(z)) - 1.6);
	}

	private void hedges() {
		List<double[]> openings = new ArrayList<>();
		for (int i = 1; i < rings; i++) for (int j = 0; j < parts[i]; j++) if (outward[i][j]) {
			double line = FIRST - PITCH / 2.0 + i * PITCH, a = (j + 0.5) / parts[i] * Math.TAU;
			openings.add(new double[] {Math.cos(a) * line, Math.sin(a) * line});
		}
		s.disc(edge() + 2, (x, z, d) -> {
			double in = hedge(x, z);
			if (in < 0) {
				if (d < edge() + 1 && d > 5) s.set(x, -1, z, "dirt_path");
				return;
			}
			// It blooms on both sides of every way further in.
			double nearest = 99;
			for (double[] o : openings) nearest = Math.min(nearest, far(x - o[0], z - o[1]));
			s.set(x, -1, z, "grass_block");
			for (int y = 0; y < HIGH; y++) {
				boolean rose = nearest + s.cloud(x, y * 1.4, z, 2.6, 101) * 0.8 < 3.7 && y > 0;
				s.set(x, y, z, y == 0 ? s.noise(x, z, 4, 102) > 0.25 ? "mossy_stone_bricks" : "stone_bricks" : Trees.leaves(rose ? "flowering_azalea" : y == HIGH - 1 ? "azalea" : "dark_oak"));
			}
			s.floor(x, z, HIGH);
		});
		// A ball on both sides of each way to the middle, and of both gates.
		for (int i = 1; i <= rings; i += rings - 1) for (int j = 0; j < (i < rings ? parts[i] : 2); j++) {
			if (i < rings && !outward[i][j]) continue;
			double line = FIRST - PITCH / 2.0 + i * PITCH;
			for (int sgn : new int[] {-1, 1}) {
				double a = (i < rings ? (j + 0.5) / parts[i] : 0.25 + j * 0.5) * Math.TAU + sgn * (i < rings ? 2.9 : 3.6) / line, x = Math.cos(a) * line, z = Math.sin(a) * line;
				if (hedge(x, z) > 0.2) ball(x, HIGH + 0.9, z, 1.7);
			}
		}
	}

	private void ball(double x, double y, double z, double size) {
		sculpt.make(Forms.ball(x, y, z, size), x - 3, y - 3, z - 3, x + 3, y + 3, z + 3, (a, b, c, up, in) -> Trees.leaves(up > 0.2 ? "azalea" : "dark_oak"), false, false);
	}

	// What you find in there

	private void courts() {
		for (double[] c : courts) {
			int x = (int) Math.round(c[0]), z = (int) Math.round(c[1]);
			double size = c[2];
			s.around(x, z, -1, size + 1, (px, pz, d) -> {
				if (hedge(px, pz) >= 0) return;
				if (d < size - 0.4) s.set(px, -1, pz, d > size - 1.5 ? "polished_andesite" : "grass_block");
			});
			if (s.toStart(x, z) < 4) continue;
			switch ((int) c[3] % 4) {
				case 0 -> {
					// Water in three bowls, one above the other.
					double w = size > 5 ? 3.6 : 2.6;
					sculpt.make(Forms.drum(x, -1, z, 0.5, w, w), x - 5, 0, z - 5, x + 5, 1, z + 5, (a, y, b, up, in) -> "smooth_quartz");
					s.around(x, z, -1, w - 0.8, (px, pz, d) -> s.set(px, 0, pz, "water"));
					sculpt.make(Forms.turned(x, z, 0, 3.4, h -> h < 1.9 ? 0.6 : 0.6 + (h - 1.9) * 1.1), x - 3, 0, z - 3, x + 3, 3, z + 3, (a, y, b, up, in) -> "smooth_quartz");
					s.around(x, z, -1, 1.2, (px, pz, d) -> s.set(px, 3, pz, "water"));
					if (size > 5) {
						s.column(x, 3, 5, z, "quartz_pillar");
						for (int[] d : SIDES) s.set(x + d[0], 6, z + d[1], "smooth_quartz_stairs[facing=" + facing(-d[0], -d[1]) + ",half=top]");
						s.set(x, 6, z, "water");
					}
				}
				case 1 -> trees.cherry(x, 0, z, size > 5 ? 0.95 : 0.45);
				case 2 -> {
					// A tree cut into balls, and one like a pawn on each side of it.
					double big = size > 5 ? 1.35 : 1;
					s.column(x, 0, (int) (8 * big), z, "oak_fence");
					ball(x, 1.7 * big, z, 2.3 * big);
					ball(x, 5 * big, z, 1.8 * big);
					ball(x, 7.7 * big, z, 1.25 * big);
				}
				default -> {
					// A round roof on eight columns.
					double w = size > 5 ? 3.8 : 2.7;
					int high = size > 5 ? 5 : 4;
					for (int i = 0; i < 8; i++) {
						double a = Math.TAU * (i + 0.5) / 8;
						s.column((int) Math.round(x + Math.cos(a) * w), 0, high - 1, (int) Math.round(z + Math.sin(a) * w), "quartz_pillar");
					}
					sculpt.make(Forms.drum(x, high - 0.4, z, high + 0.5, w + 0.6, w + 0.6), x - 6, high, z - 6, x + 6, high + 1, z + 6, (a, y, b, up, in) -> "smooth_quartz");
					sculpt.make(Forms.both(Forms.egg(x, high + 0.4, z, w + 0.3, w * 0.9, w + 0.3), Forms.above(high + 0.5)), x - 6, high, z - 6, x + 6, high + 6, z + 6, (a, y, b, up, in) -> RIB);
					s.set(x, (int) Math.round(high + 1 + w * 0.9), z, "gold_block");
					s.set(x, high - 1, z, "lantern[hanging=true]");
				}
			}
		}
	}

	/** The glass house: thin white ribs, a dome, and a smaller dome on top of it. */
	private void house() {
		double wide = 5.6, wall = 4;
		for (int i = 0; i < 2; i++) {
			double w = wide + 1.2 - i, h = i * 0.5;
			sculpt.make(Forms.drum(0, -2, 0, h, w, w), -8, 0, -8, 8, 1, 8, (x, y, z, up, in) -> "smooth_quartz");
		}
		s.disc(7.5, (x, z, d) -> {
			if (d < wide + 0.7) {
				double ray = Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / 8)) * d;
				s.set(x, 0, z, d < 1.4 ? "gold_block" : d < 3.4 && ray < 0.5 || Math.abs(d - 3.5) < 0.5 ? "polished_andesite" : "smooth_quartz");
				s.floor(x, z, 1);
			}
		});
		Forms.Form shell = Forms.hollow(Forms.turned(0, 0, 0.5, 14, h -> h < 0.5 + wall ? wide : h < 10.4 ? wide * Math.sqrt(Math.max(0, 1 - Math.pow((h - 0.5 - wall) / 6.1, 2))) : 0.2), 1);
		sculpt.make(shell, -7, 1, -7, 7, 11, 7, (x, y, z, up, in) -> {
			double a = Math.abs(Math.IEEEremainder(Math.atan2(z, x), Math.TAU / 8)) * far(x, z);
			return y == 5 || y == 1 ? "smooth_quartz" : a < 0.62 && far(x, z) > 1.2 ? RIB : "white_stained_glass";
		}, true, false);
		// A door on each of the four sides, between two ribs.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4 - Math.PI / 8;
			sculpt.cut((x, y, z) -> {
				double u = x * Math.cos(a) + z * Math.sin(a), v = Math.abs(-x * Math.sin(a) + z * Math.cos(a));
				return Math.max(Math.max(3.5 - u, v - 1.25), Math.max(y - 3.6, 0.5 - y));
			}, -8, 1, -8, 8, 4, 8);
		}
		sculpt.make(Forms.drum(0, 10, 0, 11.6, 1.7, 1.7), -3, 10, -3, 3, 11, 3, (x, y, z, up, in) -> RIB);
		sculpt.make(Forms.both(Forms.egg(0, 11.5, 0, 1.9, 1.9, 1.9), Forms.above(11.5)), -3, 11, -3, 3, 14, 3, (x, y, z, up, in) -> RIB);
		s.set(0, 13, 0, "gold_block");
		s.set(0, 14, 0, "lightning_rod[facing=up]");
		// Orange trees between the doors.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * i / 4 + Math.PI / 4 + Math.PI / 8;
			int x = (int) Math.round(Math.cos(a) * 3.6), z = (int) Math.round(Math.sin(a) * 3.6);
			s.set(x, 1, z, "terracotta");
			s.set(x, 2, z, "oak_fence");
			for (int y = 3; y < 5; y++) s.set(x, y, z, Trees.leaves("azalea"));
		}
		s.light(0, 3, 0, 14);
		s.heart = 1;
	}

	/** A wall of hedge with two gates, and the park behind it. */
	private void around() {
		double line = edge() + 4.6;
		s.ring(edge() + 1.5, line - 0.9, (x, z, d) -> s.set(x, -1, z, "dirt_path"));
		s.ring(line - 1, line + 1, (x, z, d) -> {
			if (Math.abs(x) < 4) return;
			double turn = Math.atan2(z, x) / Math.TAU * 36, off = Math.abs(turn - Math.round(turn)) / 36 * Math.TAU * d;
			boolean post = off < 1.1;
			for (int y = 0; y < (post ? 6 : 5); y++) s.set(x, y, z, post ? y == 0 || y == 5 ? "polished_andesite" : "stone_bricks" : y == 0 ? "stone_bricks" : Trees.leaves(y == 4 ? "azalea" : "dark_oak"));
			if (post && off < 0.55 && Math.abs(d - line) < 0.6) s.set(x, 6, z, "stone_brick_slab");
			s.floor(x, z, 5);
		});
		// The gates: a white arch with a green roof.
		Mason mason = new Mason(s);
		for (int turn : new int[] {0, 2}) {
			Mason.Plot p = new Mason.Plot(s, 0, 0, turn == 0 ? (int) Math.round(line) + 1 : -(int) Math.round(line) - 1, turn);
			for (int u = -5; u <= 5; u++) for (int v = 0; v <= 3; v++) {
				int au = Math.abs(u);
				p.set(u, -1, v, "polished_andesite");
				for (int h = 0; h < 8; h++) {
					boolean open = au < 3 && h < 5 && (h < 4 || au < 2);
					if (open) p.clear(u, h, v);
					else p.set(u, h, v, h == 0 || h == 7 ? "polished_andesite" : au == 3 || h == 5 && au < 3 ? "smooth_quartz" : "calcite");
				}
				if (au == 5 && (v == 0 || v == 3)) for (int h = 0; h < 7; h++) p.set(u, h, v, "smooth_quartz");
				if (v == 2 && au < 3) for (int h = 0; h < 5; h++) if (h < 4 || au < 2) p.set(u, h, v, "iron_bars");
			}
			mason.gable(p, -5, 0, 5, 3, 8, 4, 1.2, 1, Mason.SWEPT, Tones.of(RIB), "smooth_quartz");
			mason.gableEnds(p, -5, 0, 5, 3, 8, 4, 1.2, Mason.SWEPT, "calcite", null);
			for (int u : new int[] {-4, 4}) {
				p.set(u, 3, 4, "lantern");
				p.set(u, 2, 4, "smooth_quartz_slab[type=top]");
			}
		}
		// Outside they stand together in groups.
		for (int i = 0; i < 130 * k; i++) {
			double a = i * 2.39996, d = line + 3.5 + i * 7 % 10 * 0.55, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (s.noise(x, z, 11, 103) < -0.1 || Math.abs(x) < 8 || !land(x, z)) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			boolean free = true;
			for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) free &= s.empty((int) Math.round(x) + dx, y + 3, (int) Math.round(z) + dz);
			if (!free) continue;
			if (i % 4 == 0) trees.oak(x, y, z, any(0.8, 1.1) * m, "oak_wood", "dark_oak", "oak", "azalea");
			else trees.cypress(x, y, z, any(10, 16) * m, any(1.7, 2.2) * m);
		}
	}
}
