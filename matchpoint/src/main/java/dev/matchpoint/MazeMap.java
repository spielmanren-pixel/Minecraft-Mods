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
	private static final String RIB = "waxed_cut_copper";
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
		return Math.min(best, s.toStart((int) Math.round(x), (int) Math.round(z)) - 2.7);
	}

	/** What blooms in each quarter of the maze, and what grows at the foot of its hedges. */
	private static final String[] BLOOM = {"flowering_azalea", "cherry", "birch", "azalea"}, GREEN = {"dark_oak", "spruce", "jungle", "oak"}, TOP = {"azalea", "spruce", "jungle", "azalea"}, FOOT = {"stone_bricks", "deepslate_bricks", "mud_bricks", "bricks"};
	private static final String[][] BEDS = {{"allium", "allium", "purple_tulip"}, {"pink_tulip", "pink_tulip", "peony"}, {"oxeye_daisy", "white_tulip", "lily_of_the_valley"}, {"orange_tulip", "dandelion", "torchflower"}};

	private static int quarter(double x, double z) {
		return Math.floorMod((int) Math.floor(Math.atan2(z, x) / Math.TAU * 4 + 0.5), 4);
	}

	private void hedges() {
		List<double[]> openings = new ArrayList<>();
		for (int i = 1; i < rings; i++) for (int j = 0; j < parts[i]; j++) if (outward[i][j]) {
			double line = FIRST - PITCH / 2.0 + i * PITCH, a = (j + 0.5) / parts[i] * Math.TAU;
			openings.add(new double[] {Math.cos(a) * line, Math.sin(a) * line, a});
		}
		s.disc(edge() + 2, (x, z, d) -> {
			double in = hedge(x, z);
			if (in < 0) {
				// Everyone begins on a round floor of stone.
				double start = s.toStart(x, z);
				if (start < 2.7) s.set(x, -1, z, start > 1.8 ? "polished_andesite" : "stone_bricks");
				else if (d < edge() + 1 && d > 5) s.set(x, -1, z, d < FIRST + 2 ? s.noise(x, z, 3, 106) > 0.3 ? "stone_bricks" : "polished_andesite" : "dirt_path");
				return;
			}
			s.set(x, -1, z, "grass_block");
			for (int y = 0; y < HIGH; y++) {
				// Every quarter has a green of its own, so one always knows where one is.
				s.set(x, y, z, y == 0 ? FOOT[quarter(x, z)] : Trees.leaves(y == HIGH - 1 ? TOP[quarter(x, z)] : GREEN[quarter(x, z)]));
			}
			s.floor(x, z, HIGH);
		});
		arches(openings);
		beds();
		ends();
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

	/** A round arch in flower over every way further in, with a light under each second one. */
	private void arches(List<double[]> openings) {
		int n = 0;
		for (double[] o : openings) {
			double c = Math.cos(o[2]), q = Math.sin(o[2]);
			boolean free = s.toStart((int) o[0], (int) o[1]) > 4;
			for (double[] court : courts) free &= far(o[0] - court[0], o[1] - court[1]) > court[2] + 2;
			n++;
			if (!free) continue;
			int kind = quarter(o[0], o[1]);
			sculpt.make((x, y, z) -> {
				double u = x * c + z * q - far(o[0], o[1]), v = -(x - o[0]) * q + (z - o[1]) * c, away = Forms.len(v, (y - 2.2) * 1.05);
				return Math.max(Math.max(Math.abs(away - 2.95) - 0.75, Math.abs(u) - 1.05), 2.4 - y);
			}, o[0] - 5, 2, o[1] - 5, o[0] + 5, 6, o[1] + 5, (x, y, z, up, in) -> Trees.leaves(BLOOM[kind]), false, false);
			int x = (int) Math.round(o[0]), z = (int) Math.round(o[1]);
			// It rests on two piers.
			for (int sgn : new int[] {-1, 1}) {
				int px = (int) Math.round(o[0] - q * 2.9 * sgn), pz = (int) Math.round(o[1] + c * 2.9 * sgn);
				if (hedge(px, pz) < -0.9) continue;
				for (int h = 0; h < 3; h++) s.set(px, h, pz, h == 2 ? "smooth_quartz" : FOOT[kind]);
			}
			if (kind == 3) {
				for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (!s.empty(x + a, 5, z + b) && s.empty(x + a, 4, z + b) && Tones.grain(x + a, n, z + b) > 0.4) s.set(x + a, 4, z + b, "cave_vines[age=1,berries=true]");
			} else if (n % 2 == 0 && s.empty(x, 4, z) && !s.empty(x, 5, z)) s.set(x, 4, z, "lantern[hanging=true]");
		}
	}

	/** Flowers along the foot of the hedges, a stretch here and a stretch there. */
	private void beds() {
		s.disc(edge(), (x, z, d) -> {
			if (d < 7.5 || hedge(x, z) >= 0 || !on(x, z, "dirt_path") || s.toStart(x, z) < 3 || s.noise(x, z, 5, 105) < 0.12) return;
			int next = 0;
			for (int[] side : SIDES) if (s.solid(x + side[0], 0, z + side[1])) next++;
			if (next == 0) return;
			s.set(x, -1, z, "grass_block");
			String[] bed = BEDS[quarter(x, z)];
			String flower = bed[s.random.nextInt(bed.length)];
			if (flower.equals("purple_tulip")) flower = "short_grass";
			if (flower.equals("peony")) s.tall(x, 0, z, flower);
			else s.set(x, 0, z, flower);
		});
	}

	/** Where a way ends, there's something to find: a bench with a lamp, an urn, or somebody made of stone. */
	private void ends() {
		int n = 0;
		for (int ring = 1; ring < rings; ring++) for (int part = 0; part < parts[ring]; part++) {
			boolean left = along[ring][(part + parts[ring] - 1) % parts[ring]], right = along[ring][part];
			if (left == right) continue;
			// At the closed end of this part.
			double a = (part + (left ? 1 : 0)) * Math.TAU / parts[ring], turn = (left ? -1 : 1) * 2.1 / way(ring), x = Math.cos(a + turn) * way(ring), z = Math.sin(a + turn) * way(ring);
			int px = (int) Math.round(x), pz = (int) Math.round(z);
			boolean free = s.toStart(px, pz) > 4 && hedge(px, pz) < -0.4 && s.empty(px, 0, pz);
			for (double[] court : courts) free &= far(x - court[0], z - court[1]) > court[2] + 3;
			if (!free) continue;
			switch (n++ % 3) {
				case 0 -> {
					s.set(px, 0, pz, "chiseled_quartz_block");
					s.set(px, 1, pz, "quartz_pillar");
					s.set(px, 2, pz, "smooth_quartz");
					s.set(px, 3, pz, "smooth_quartz_slab");
					String way = facing(Math.cos(a + turn + Math.PI / 2) * (left ? 1 : -1), Math.sin(a + turn + Math.PI / 2) * (left ? 1 : -1));
					for (int[] side : SIDES) if (s.empty(px + side[0], 2, pz + side[1]) && way != null && !facing(side[0], side[1]).equals(way) && hedge(px + side[0], pz + side[1]) < 0) s.set(px + side[0], 2, pz + side[1], "smooth_quartz_stairs[half=top,facing=" + facing(-side[0], -side[1]) + "]");
				}
				case 1 -> {
					s.set(px, 0, pz, "polished_andesite");
					s.set(px, 1, pz, "decorated_pot");
				}
				default -> {
					s.set(px, 0, pz, "stone_brick_wall");
					s.set(px, 1, pz, "stone_brick_wall");
					s.set(px, 2, pz, "lantern");
				}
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
					sculpt.make(Forms.turned(x, z, 0, 3.4, h -> h < 1.9 ? 0.6 : 0.6 + (h - 1.9) * 1.65), x - 3, 0, z - 3, x + 3, 3, z + 3, (a, y, b, up, in) -> "smooth_quartz");
					s.around(x, z, -1, 1.2, (px, pz, d) -> s.set(px, 3, pz, "water"));
					if (size > 5) {
						s.column(x, 3, 5, z, "quartz_pillar");
						for (int[] d : SIDES) s.set(x + d[0], 6, z + d[1], "smooth_quartz_stairs[facing=" + facing(-d[0], -d[1]) + ",half=top]");
						s.set(x, 6, z, "water");
					}
				}
				case 1 -> dial(x, z, size);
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

	/** A dial as wide as the court. Its hand is of copper, and flowers stand for the hours. */
	private void dial(int x, int z, double size) {
		int n = (int) Math.round(size - 1.6);
		s.around(x, z, -1, n + 0.4, (px, pz, d) -> {
			if (hedge(px, pz) >= 0) return;
			int a = px - x, b = pz - z;
			boolean ray = a == 0 || b == 0 || Math.abs(a) == Math.abs(b);
			s.set(px, -1, pz, d > n - 0.6 ? "polished_andesite" : d > n - 2 && ray ? RIB : d < 1.6 ? "polished_andesite" : "smooth_quartz");
		});
		if (s.toStart(x, z) < 4) return;
		// The hand points to the sky, thin as a sail.
		int tall = size > 5 ? 5 : 3;
		for (int i = 0; i < tall; i++) {
			int b = z + 1 - i;
			for (int y = 0; y < i; y++) s.set(x, y, b, RIB);
			s.set(x, i, b, RIB + "_stairs[facing=north]");
		}
		for (int i = 0; i < 12; i++) {
			double a = Math.TAU * (i + 0.5) / 12, d = n + 1;
			int px = (int) Math.round(x + Math.cos(a) * d), pz = (int) Math.round(z + Math.sin(a) * d);
			if (on(px, pz, "grass_block") && s.empty(px, 0, pz)) s.set(px, 0, pz, i % 3 == 0 ? "allium" : "white_tulip");
		}
	}

	/** The glass house: thin white ribs, a roof that leans in from all sides, and a lantern on top of it. */
	private void house() {
		for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
			int out = Math.max(Math.abs(x), Math.abs(z)), in = Math.min(Math.abs(x), Math.abs(z));
			if (out == 7) {
				if (in > 2) continue;
				s.set(x, 0, z, "smooth_quartz_slab");
			} else s.set(x, 0, z, out == 0 ? "gold_block" : out == 3 || in == 0 && out < 3 ? "polished_andesite" : "smooth_quartz");
			s.floor(x, z, 1);
		}
		// Glass between white ribs, as even as a page of squared paper, and a door in the middle of each side.
		int half = 5, up = 5;
		for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
			int out = Math.max(Math.abs(x), Math.abs(z)), in = Math.min(Math.abs(x), Math.abs(z));
			boolean rib = in == out;
			if (out == half) for (int y = 1; y <= up; y++) if (in > 1 || y > 3) s.set(x, y, z, rib || y == up || in == 2 && y < 4 || y == 4 && in < 2 ? "smooth_quartz" : "light_blue_stained_glass");
			// The roof leans in from all four sides and leaves a square for the lantern on top.
			if (out < half && out > 1) for (int y = 0; y < (out == 3 ? 1 : 2); y++) s.set(x, up + (half - out) * 3 / 2 - y, z, rib ? "smooth_quartz" : "light_blue_stained_glass");
		}
		int top = up + (half - 2) * 3 / 2 + 1;
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			int out = Math.max(Math.abs(x), Math.abs(z)), in = Math.min(Math.abs(x), Math.abs(z));
			if (out == 2) s.set(x, top - 1, z, "smooth_quartz");
			if (out == 1) for (int y = 0; y < 2; y++) s.set(x, top + y, z, in == 1 ? "smooth_quartz" : "light_blue_stained_glass");
			s.set(x, top + 2, z, out == 2 ? RIB + "_slab" : RIB);
			if (out < 2) s.set(x, top + 3, z, out == 0 ? RIB : RIB + "_slab");
		}
		s.set(0, top + 4, 0, "lightning_rod[facing=up]");
		// Orange trees between the doors.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * i / 4 + Math.PI / 4;
			int x = (int) Math.round(Math.cos(a) * 4), z = (int) Math.round(Math.sin(a) * 4);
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
		// The gates: a white arch with a copper roof.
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
			mason.gable(p, -5, 0, 5, 3, 8, 4, 1.2, 1, Mason.SWEPT, Tones.of(RIB), RIB);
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
