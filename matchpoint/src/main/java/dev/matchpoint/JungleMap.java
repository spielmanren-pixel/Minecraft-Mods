package dev.matchpoint;

/** A temple with a face of jade on top. A tree has got hold of one of its corners. */
final class JungleMap extends Site {
	private static final Tones ROCK = Tones.of("cobbled_deepslate", "tuff", "andesite", "stone");
	private static final Tones WALL = new Tones(1.1, "mossy_stone_bricks", "stone_bricks");
	private static final String BRICK = "stone_bricks";
	/** Half of the lowest step of the temple, how many steps it has, and how high each of them is. */
	private final int foot, steps = 3, rise, top;
	/** Half of the shrine on top. */
	private final int shrine, roof;
	private final double falls = -2.2;
	private Forms.Flat stream;
	private static final int CEIL = 39;

	JungleMap(Sketch s) {
		super(s);
		rise = r < 30 ? 2 : 3;
		top = steps * rise;
		foot = (int) Math.round(r < 30 ? 10 : 14 * m);
		shrine = r < 30 ? 3 : 4;
		roof = top + (r < 30 ? 5 : 6);
	}

	/** How far in each step of the temple goes back. */
	private int half(int step) {
		return foot - step * (r < 30 ? 2 : 3);
	}

	/** How high the temple is here, or 0 next to it. */
	private int built(double x, double z) {
		double d = Math.max(Math.abs(x), Math.abs(z));
		if (d < shrine + 0.5) return roof;
		for (int i = steps - 1; i >= 0; i--) if (d < half(i) + 0.5) return (i + 1) * rise;
		return 0;
	}

	private double hill(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), edge = r * 0.98 + s.noise(x, z, 10, 80) * 3;
		double wild = Math.pow(Math.max(0, Math.cos(a - falls)), 3);
		double rim = (2 + wild * 4) * Sketch.smooth(d, edge, edge + 1.5) + (2.5 + s.noise(x, z, 12, 81) * 1.5 + wild * 6) * Sketch.smooth(d, edge + 4.5, edge + 6);
		return rim;
	}

	@Override
	void draw() {
		s.bottom = -5;
		double fx = Math.cos(falls), fz = Math.sin(falls);
		stream = way(2.4 * m, new double[] {fx * r * 1.02, fz * r * 1.02}, new double[] {fx * r * 0.82, fz * r * 0.82}, new double[] {-foot - 6 * m, r * 0.06}, new double[] {-foot * 0.75, foot + 5.5 * m}, new double[] {foot * 0.6, foot + 6.5 * m}, new double[] {r * 0.8, r * 0.52}, new double[] {r * 1.25, r * 0.75});
		terrain(r + 13, this::hill, (x, y, z) -> "grass_block", ROCK, (x, y, z) -> y > -2 ? "dirt" : "stone");
		water(r + 13, (x, z) -> Math.max(stream.at(x, z) + s.noise(x, z, 5, 83) * 0.8, 3 - s.toStart((int) Math.round(x), (int) Math.round(z))), 0, 2, "stone");
		cascade(fx, fz);
		temple();
		coast(r + 8, r + 13, "stone");
		hem(r + 12, "grass_block", "moss_block");
		ways();
		rocks();
		statue();
		houses();
		wood();
		bamboo();
		under();
	}

	/** Damp ground, bare ground, and old stones on the ways that people took. */
	private void ways() {
		shade(r + 12, (x, z) -> 0.55 - Math.min(stream.at(x, z) * 0.15, Math.max(0, Math.max(Math.abs(x), Math.abs(z)) - foot) * 0.13), "grass_block", "moss_block");
		shade(r + 12, (x, z) -> s.noise(x, z, 9, 88) * 1.2 - 0.6 + Sketch.smooth(far(x, z), r * 0.8, r) * 0.5, "grass_block", "podzol");
		double end = r * 0.94;
		for (double[][] line : new double[][][] {{{0, foot + 9}, {-2 * k, r * 0.72}, {3 * k, end}}, {{0, -foot - 9}, {3 * k, -r * 0.75}, {-2 * k, -end}}, {{foot + 1, 0}, {r * 0.62, 3 * k}, {end, -1 * k}}, {{-foot - 1, 0}, {-r * 0.66, -3 * k}, {-end, 2 * k}}}) {
			Forms.Flat way = way(1.9, line);
			s.disc(r, (x, z, d) -> {
				int y = s.floor(x, z) - 1;
				double at = way.at(x, z) + s.noise(x, z, 4, 89) * 0.6;
				if (at > 0.4 || y != -1 || !s.solid(x, y, z) || stream.at(x, z) < 0.4) return;
				double worn = s.noise(x, z, 3.5, 90);
				s.set(x, y, z, worn > 0.45 ? "mossy_cobblestone" : at < -0.3 ? worn > -0.5 ? BRICK : "mossy_stone_bricks" : worn > 0 ? "mossy_stone_bricks" : "mossy_cobblestone");
			});
		}
		// Flowers beside the ways, a patch here and a patch there.
		double[][] beds = {{2.4, foot + 12, 0}, {-3.4, -foot - 12, 1}, {foot + 8, 4.2, 0}, {r * 0.78, -3.6, 1}, {-foot - 8, -4.2, 0}, {-r * 0.78, 3.6, 1}, {4.6, r * 0.8, 1}, {-4.4, -r * 0.82, 0}};
		for (double[] b : beds) if (stream.at(b[0], b[1]) > 1.5) drift(b[0] + (Math.abs(b[0]) < 6 ? Math.signum(b[0]) * 2 : 0), b[1], 3.2, 0.8, b[2] == 0 ? new String[] {"blue_orchid", "allium", "blue_orchid"} : new String[] {"orange_tulip", "red_tulip", "peony"});
		// A slab of stone over the stream where the stairs come down.
		s.disc(r, (x, z, d) -> {
			if (Math.abs(x) > 3 || z < foot || stream.at(x, z) > 1.6 || z > foot + 14 * m) return;
			if (Math.abs(x) == 3 && s.noise(x, z, 2, 91) > 0) return;
			if (s.floor(x, z) > 0) return;
			s.set(x, -1, z, Math.abs(x) == 3 ? "mossy_stone_bricks" : "polished_andesite");
			s.floor(x, z, 0);
		});
	}

	/** Big stones that came down from the edge a long time ago. */
	private void rocks() {
		int put = 0;
		for (int i = 0; i < 40 && put < (r < 30 ? 2 : Math.round(5 * k)); i++) {
			double a = i * 2.39996 + 0.9, d = r * (0.62 + (i * 7 % 5) * 0.06), x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (s.toStart((int) x, (int) z) < 6 || stream.at(x, z) < 3 || Math.min(Math.abs(x), Math.abs(z)) < 6) continue;
			put++;
			rocks.outcrop(x, -0.8, z, any(2, 3.2) * m, any(2.6, 5) * m, ROCK);
			rocks.overgrow(x, z, 6 * m, 0, 9, 0.8, "moss_block");
		}
	}

	/** Someone important, up to the chin in the ground. */
	private void statue() {
		if (r < 30) return;
		double a = 0.74, best = -1, at = a, d = r * 0.68;
		for (double b = a - 0.5; b < a + 0.5; b += 0.05) {
			double free = Math.min(8, s.toStart((int) (Math.cos(b) * d), (int) (Math.sin(b) * d))) + Math.min(4, stream.at(Math.cos(b) * d, Math.sin(b) * d)) - Math.abs(b - a) * 3;
			if (free > best) {
				best = free;
				at = b;
			}
		}
		int x = (int) Math.round(Math.cos(at) * d), z = (int) Math.round(Math.sin(at) * d), turn = Math.abs(x) > Math.abs(z) ? x > 0 ? 1 : 3 : z > 0 ? 2 : 0;
		Mason.Plot p = new Mason.Plot(s, x, 0, z, turn);
		Mason mason = new Mason(s);
		// v runs away from the face.
		Forms.Form head = Forms.box(0, 2.8, 0.5, 3.5, 4.4, 3.4, 1.7);
		Forms.Form band = Forms.box(0, 6.2, 0.4, 3.9, 0.9, 3.8, 1.2);
		mason.make(p, Forms.all(head, band), -6, -1, -5, 6, 9, 6, (u, h, v, up, in) -> up > 0.6 && s.noise(p.wx((int) u, (int) v), p.wz((int) u, (int) v), 3, 92) > -0.2 ? "moss_block" : h > 5.1 ? "polished_andesite" : s.noise(p.wx((int) u, (int) v) + h, p.wz((int) u, (int) v), 3, 93) > 0.45 ? "andesite" : "stone", true);
		int f = -3;
		for (int sgn : new int[] {-1, 1}) {
			for (int u = 1; u <= 2; u++) {
				p.set(sgn * u, 4, f, null);
				p.set(sgn * u, 4, f + 1, "black_concrete");
				p.set(sgn * u, 5, f - 1, "stone_stairs[facing=north,half=top]");
			}
			p.set(sgn * 4, 3, 0, "andesite");
			p.set(sgn * 4, 2, 0, "polished_andesite");
		}
		p.set(0, 4, f - 1, "stone_stairs[facing=north]");
		p.set(0, 3, f - 1, "stone");
		p.set(0, 2, f - 1, "stone");
		for (int sgn : new int[] {-1, 1}) p.set(sgn, 2, f - 1, "stone_slab");
		for (int u = -2; u <= 2; u++) {
			p.set(u, 0, f - 1, "stone_slab[type=top]");
			p.set(u, 1, f, null);
			p.set(u, 1, f + 1, "polished_deepslate");
		}
		trees.wood(new double[][] {{p.wx(3, 2), 7, p.wz(3, 2), 0.6}, {p.wx(4, 1), 5, p.wz(4, 1), 0.5}, {p.wx(4, -1), 2, p.wz(4, -1), 0.5}, {p.wx(6, -2), -1, p.wz(6, -2), 0.5}}, "jungle_wood");
	}

	private void bamboo() {
		double a = 2.55, d = r * 0.8, cx = Math.cos(a) * d, cz = Math.sin(a) * d;
		s.disc(r + 3, (x, z, away) -> {
			double in = far(x - cx, z - cz) - 5.5 * m + s.noise(x, z, 3, 94) * 1.5;
			if (in > 0 || s.toStart(x, z) < 4 || stream.at(x, z) < 1.5 || s.floor(x, z) > 1 || !s.solid(x, s.floor(x, z) - 1, z)) return;
			int y = s.floor(x, z);
			s.set(x, y - 1, z, "podzol");
			if (!s.empty(x, y, z) || Math.floorMod(x * 3 + z * 5, 4) > 1 || s.random.nextInt(3) == 0) return;
			int high = 7 + s.random.nextInt(6);
			for (int h = 0; h < high; h++) if (s.empty(x, y + h, z)) s.set(x, y + h, z, "bamboo[age=1,leaves=" + (h > high - 3 ? "large" : h > high - 6 ? "small" : "none") + "]");
		});
	}

	/** Water that comes over the edge, between two shoulders of rock. */
	private void cascade(double fx, double fz) {
		double cx = fx * r * 1.03, cz = fz * r * 1.03, high = 9 * m;
		for (int sgn : new int[] {-1, 1}) {
			double x = cx - fz * sgn * 5.2 * m + fx * 2, z = cz + fx * sgn * 5.2 * m + fz * 2;
			rocks.outcrop(x, 0, z, 4.4 * m, high + sgn * 2 + 2, ROCK);
			rocks.overgrow(x, z, 9 * m, 0, 24, 0.75, "moss_block");
		}
		for (int x = (int) (cx - 12); x <= cx + 12; x++) for (int z = (int) (cz - 12); z <= cz + 12; z++) {
			double along = (x - cx) * fx + (z - cz) * fz, off = Math.abs(-(x - cx) * fz + (z - cz) * fx), half = 1.9 * m + s.noise(x, z, 3, 84) * 0.5;
			if (off > half || along < -1.6 || along > 9) continue;
			if (along < 0.4) for (int y = -1; y < high; y++) s.set(x, y, z, "water");
			else {
				for (int y = 0; y < high; y++) if (s.empty(x, y, z)) s.set(x, y, z, "stone");
				s.set(x, (int) high - 1, z, "water");
			}
		}
	}

	private void temple() {
		for (int i = 0; i < steps; i++) {
			int h = half(i), from = i * rise;
			for (int x = -h; x <= h; x++) for (int z = -h; z <= h; z++) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				boolean corner = Math.abs(x) == h && Math.abs(z) == h;
				for (int y = i == 0 ? -2 : from; y < from + rise; y++) if (d >= h - 1 || y == from + rise - 1 || i == 0 && y < 0) s.set(x, y, z, y == from + rise - 1 && d == h ? "polished_andesite" : corner ? BRICK : WALL.at(s, 0.35 + (y - from) * 0.12, x, y, z));
				else s.set(x, y, z, "stone");
				s.floor(x, z, from + rise);
			}
			// Flat pillars along the lowest wall, so it isn't one gray face.
			if (i == 0) for (int k = -h; k <= h; k++) if (Math.floorMod(k + h, 4) == 0 || Math.abs(k) == h) for (int[] side : SIDES) for (int y = -2; y < rise - 1; y++) s.set(side[0] != 0 ? side[0] * (h + 1) : k, y, side[0] != 0 ? k : side[1] * (h + 1), y == 0 ? "chiseled_stone_bricks" : BRICK);
			// The edge of every step sticks out a little.
			for (int k = -h; k <= h; k++) for (int[] side : SIDES) {
				int x = side[0] != 0 ? side[0] * (h + 1) : k, z = side[0] != 0 ? k : side[1] * (h + 1);
				s.set(x, from + rise - 1, z, "stone_brick_stairs[facing=" + facing(-side[0], -side[1]) + ",half=top]");
			}
		}
		s.disc(foot * 1.5, (x, z, d) -> {
			int y = built(x, z);
			if (y > 0 && y < roof && s.noise(x, z, 5, 87) > 0.18 && !"polished_andesite".equals(s.get(x, y - 1, z))) s.set(x, y - 1, z, "moss_block");
		});
		// Strands from every step to the one below.
		s.disc(foot * 1.5, (x, z, d) -> {
			for (int i = 0; i < steps; i++) if (Math.max(Math.abs(x), Math.abs(z)) == half(i) + 2 && Math.min(Math.abs(x), Math.abs(z)) > 5 && s.noise(x + z, i * 9, 2.2, 96) > 0.25) {
				int y = (i + 1) * rise - 1, length = 1 + s.random.nextInt(rise);
				for (int h = 0; h < length; h++) if (s.empty(x, y - h, z)) s.set(x, y - h, z, Trees.leaves("jungle"));
			}
		});
		shrine();
		comb();
		for (int turn : new int[] {0, 2}) flight(turn);
		tunnel();
		for (int side : new int[] {1, 3}) mask(side);
		s.heart = top;
		tree();
	}

	/** Wide stairs all the way up, with a slope of stone on both sides. */
	private void flight(int turn) {
		int from = half(steps - 1);
		Mason.Plot p = new Mason.Plot(s, 0, 0, 0, turn);
		for (int i = 0; i < top; i++) {
			int v = -(from + i), h = top - 1 - i;
			for (int u = -3; u <= 3; u++) {
				boolean side = Math.abs(u) == 3;
				for (int y = -1; y < h; y++) p.set(u, y, v, side ? BRICK : "stone");
				if (i == 0 && !side) {
					p.set(u, h, v, "polished_andesite");
					continue;
				}
				p.set(u, h, v, side ? BRICK : "stone_brick_stairs[facing=north]");
				if (side) p.set(u, h + 1, v, "stone_brick_stairs[facing=north]");
				p.floor(u, v, h + (side ? 2 : 1));
				if (!side) for (int y = h + 1; y < h + 4; y++) p.clear(u, y, v);
			}
		}
		for (int u : new int[] {-3, 3}) {
			for (int v = -from - top; v > -from - top - 2; v--) for (int du = 0; du < 2; du++) for (int y = -1; y < 2; y++) p.set(u + (u < 0 ? -du : du), y, v, y == 1 ? "polished_andesite" : BRICK);
			// A fire on both sides of the first stair.
			p.set(u + (u < 0 ? -1 : 1), 2, -from - top - 1, "campfire[lit=true]");
		}
	}

	/** A face as high as the temple's steps, cut from pale stone. Its mouth is the way in, and its eyes glow. */
	private void mask(int turn) {
		boolean small = r < 30;
		int out = foot + (small ? 2 : 3);
		// It looks away from the middle: u to its left, v into the temple.
		Mason.Plot p = new Mason.Plot(s, turn == 1 ? -out : out, 0, 0, turn);
		Mason mason = new Mason(s);
		double f = small ? 0.72 : 1;
		Forms.Form head = Forms.box(0, 4.4 * f, 3.4 * f, 5.6 * f, 5.4 * f, 3.4 * f, 1.6), jaw = Forms.box(0, 0.6, 2.6 * f, 4.2 * f, 1.4, 3.2 * f, 0.8), brow = Forms.box(0, 7.6 * f, 0.4, 5.2 * f, 0.9, 1.3, 0.5);
		Forms.Form nose = (u, h, v) -> Math.max(Math.max(Math.abs(u) - 0.8 - (7.4 * f - h) * 0.22, -v - 0.4 - (7.4 * f - h) * 0.34), Math.max(4.6 * f - h, h - 7.4 * f));
		Forms.Form crown = Forms.all(Forms.box(0, 10 * f, 3 * f, 6.2 * f, 0.8, 3.4 * f, 0.4), (u, h, v) -> Math.max(Math.max(Math.abs(v - 1) - 1.1, Math.abs(u) - 6.6 * f), Math.max(9 * f - h, h - 11.4 * f - 4.6 * f * Math.pow(Math.max(0, 1 - Math.abs(u) / (7.2 * f)), 0.6)))), ears = Forms.all(Forms.box(-6.2 * f, 5 * f, 2.6 * f, 0.9, 2.4 * f, 1.4, 0.5), Forms.box(6.2 * f, 5 * f, 2.6 * f, 0.9, 2.4 * f, 1.4, 0.5));
		mason.make(p, Forms.all(head, jaw, brow, nose, crown, ears), -9, -1, -4, 9, 17, 8, (u, h, v, up, in) -> {
			double au = Math.abs(u);
			// Feathers over a golden band.
			if (h > 10.8 * f) return h > 10.9 * f + 4.6 * f * Math.pow(Math.max(0, 1 - au / (7.2 * f)), 0.6) - 1.1 && v < 1 ? "waxed_oxidized_cut_copper!" : "polished_andesite!";
			if (h > 9.2 * f) return au < 0.6 ? "gold_block" : Math.floorMod((int) Math.round(u), 3) == 0 ? "waxed_oxidized_cut_copper" : "polished_andesite";
			if (up > 0.6 && s.noise(p.wx((int) u, (int) v), p.wz((int) u, (int) v), 3, 97) > 0.1) return "moss_block";
			if (au > 5.4 * f && h < 4.2 * f) return "waxed_oxidized_cut_copper";
			return s.noise(u * 2 + turn * 40, h * 2, 4, 98) > 0.5 ? "mossy_cobblestone" : s.noise(u * 2 + turn * 40, h * 2, 5, 99) > 0.2 ? "andesite" : "polished_andesite";
		}, true);
		// Eyes in deep sockets, and teeth over the way in.
		for (int sgn : new int[] {-1, 1}) for (int u = 2; u <= (small ? 2 : 4); u++) for (int h = 0; h < (small ? 1 : 2); h++) for (int v = -2; v < 3; v++) {
			int y = (int) Math.round(5.6 * f) + h;
			if (v < 2) p.clear(sgn * u, y, v);
			else p.set(sgn * u, y, v, u == 3 || small ? "shroomlight" : "black_concrete");
		}
		for (int v = -3; v < 9; v++) for (int u = -2; u <= 2; u++) for (int h = 0; h < 4; h++) {
			boolean open = Math.abs(u) < 2 && h < 3 || h == 3 && v < 3 && !small || Math.abs(u) == 2 && h > 0 && v < 2;
			if (open) p.clear(u, h, v);
			if (Math.abs(u) < 2) p.set(u, -1, v, "polished_andesite");
			if (Math.abs(u) < 2) p.floor(u, v, 0);
		}
		if (!small) for (int u : new int[] {-2, 0, 2}) p.set(u, 3, 0, "quartz_stairs[half=top,facing=" + Sketch.facing(p.wx(0, 1) - p.wx(0, 0), p.wz(0, 1) - p.wz(0, 0)) + "]");
	}

	/** A passage below, from one side to the other, with a room in the middle of it. */
	private void tunnel() {
		int room = r < 30 ? 3 : 5, high = r < 30 ? 3 : 5;
		for (int x = -foot - 1; x <= foot + 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 3; y++) s.clear(x, y, z);
		for (int x = -room; x <= room; x++) for (int z = -room + 1; z <= room - 1; z++) {
			for (int y = 0; y < high; y++) s.clear(x, y, z);
			s.set(x, -1, z, Math.max(Math.abs(x), Math.abs(z)) < 2 ? "polished_andesite" : BRICK);
			s.set(x, high, z, BRICK);
		}
		for (int x = -foot; x <= foot; x++) for (int z = -1; z <= 1; z++) s.set(x, -1, z, "polished_andesite");
		for (int x : new int[] {-room + 1, room - 1}) for (int z : new int[] {-room + 2, room - 2}) for (int y = 0; y < high; y++) s.set(x, y, z, "chiseled_stone_bricks");
		s.set(0, high, 0, "shroomlight");
		for (int sgn : new int[] {-1, 1}) {
			// A frame around each way in.
			for (int y = 0; y < 4; y++) for (int z = -2; z <= 2; z++) if (Math.abs(z) == 2 || y == 3) for (int out = 0; out < 2; out++) s.set(sgn * (foot + out), y, z, y == 3 ? "polished_andesite" : BRICK);
			s.light(sgn * (foot - 3), 2, 0, 9);
		}
		s.light(0, 2, 0, 13);
	}

	/** Four doors, and a roof that has carried more than it was built for. */
	private void shrine() {
		for (int x = -shrine; x <= shrine; x++) for (int z = -shrine; z <= shrine; z++) {
			int d = Math.max(Math.abs(x), Math.abs(z)), off = Math.min(Math.abs(x), Math.abs(z));
			s.set(x, top - 1, z, d < 2 ? "gold_block" : d == shrine ? "polished_andesite" : BRICK);
			if (d < 2 && off + d > 0) s.set(x, top - 1, z, "chiseled_stone_bricks");
			for (int y = top; y < roof; y++) {
				if (y >= roof - 1) s.set(x, y, z, d == shrine ? "polished_andesite" : BRICK);
				else if (d == shrine && off > 1) s.set(x, y, z, WALL.at(s, 0.6, x, y, z));
				else if (d == shrine && y > top + 2) s.set(x, y, z, off == 1 && y == top + 3 ? BRICK : BRICK);
				else s.clear(x, y, z);
			}
		}
		for (int k = -shrine - 1; k <= shrine + 1; k++) for (int[] side : SIDES) {
			int x = side[0] != 0 ? side[0] * (shrine + 1) : k, z = side[0] != 0 ? k : side[1] * (shrine + 1);
			s.set(x, roof - 1, z, "stone_brick_stairs[facing=" + facing(-side[0], -side[1]) + ",half=top]");
		}
		// The round of each door.
		for (int[] side : SIDES) for (int sgn : new int[] {-1, 1}) {
			int x = side[0] != 0 ? side[0] * shrine : sgn, z = side[0] != 0 ? sgn : side[1] * shrine;
			s.set(x, top + 2, z, "stone_brick_stairs[facing=" + facing(x - side[0] * shrine, z - side[1] * shrine) + ",half=top]");
		}
		s.light(0, top + 2, 0, 12);
	}

	/** Over the shrine, as wide as it is: a wall that nobody ever needed, with a face of jade on both sides of it. */
	private void comb() {
		boolean small = r < 30;
		String jade = "waxed_oxidized_cut_copper", dark = "deepslate_tiles";
		int wide = shrine, high = small ? 8 : 10;
		for (int h = 0; h < high; h++) {
			int half = h < 2 ? wide : h > high - 3 ? wide - (h - high + 3) : wide + (small ? 0 : 1);
			for (int x = -half; x <= half; x++) for (int z = -1; z <= 1; z++) {
				boolean edge = Math.abs(x) == half || h == high - 1;
				s.set(x, roof + h, z, h == 0 ? "polished_andesite" : h == 1 || edge ? BRICK : z == 0 ? "stone" : "andesite");
			}
		}
		// The face, row by row from its chin: j jade, w white, k black, r red, g gold.
		String[] face = small ? new String[] {".jjj.", "jrrrj", "jjjjj", "wkjkw", "jjjjj"} : new String[] {".jjjjj.", "jrrrrrj", "jwrwrwj", "jjjjjjj", "wkkjkkw", "jjjjjjj", "jjjgjjj"};
		for (int side : new int[] {-1, 1}) for (int h = 0; h < face.length; h++) for (int x = 0; x < face[h].length(); x++) {
			char at = face[h].charAt(x);
			int px = x - face[h].length() / 2, y = roof + 2 + h;
			if (at == '.') continue;
			s.set(px, y, side * 2, switch (at) {
				case 'w' -> "smooth_quartz";
				case 'k' -> "black_concrete";
				case 'r' -> dark;
				case 'g' -> "gold_block";
				default -> jade;
			});
			boolean nose = px == 0 && h > face.length - 5 - (small ? 0 : 1) && h < face.length - 1, brow = h == face.length - (small ? 1 : 2);
			if (nose || brow && Math.abs(px) < face[h].length() / 2) s.set(px, y, side * 3, brow && !nose ? "waxed_oxidized_cut_copper_slab" : jade);
		}
		// Rings in its ears, and feathers that stand up behind it.
		if (!small) for (int side : new int[] {-1, 1}) for (int x : new int[] {-4, 4}) for (int h = 3; h < 6; h++) s.set(x, roof + h, side * 2, h == 4 ? "polished_andesite" : jade);
		for (int x = -wide; x <= wide; x++) {
			int tall = high + (small ? 2 : 3) - Math.abs(x) / 2;
			for (int h = high - 1; h < tall; h++) if (s.empty(x, roof + h, 0)) s.set(x, roof + h, 0, Math.abs(x) % 2 == 0 ? h == tall - 1 ? jade : BRICK : "polished_andesite");
		}
		s.light(0, roof + 4, 5, 10);
		s.light(0, roof + 4, -5, 10);
	}

	/** It sprouted in a crack of the lowest step, on the corner that nobody comes past. Now its roots hold that side together. */
	private void tree() {
		double thick = r < 30 ? 1.4 : 2.1 * Math.min(1.25, m), corner = half(0) - 1.2, x = corner, z = -corner;
		int y = rise;
		for (int i = 0; i < 9; i++) {
			// Fanned out over the steps, up as far as they got, and down over the edge.
			double a = Math.PI * 0.75 + (i - 4) * 0.68, far = (Math.abs(i - 4) < 3 ? 8.5 : 6.5) * m * any(0.8, 1.15), wave = any(0, 6);
			double[][] line = new double[14][];
			for (int j = 0; j < line.length; j++) {
				double t = j / 13.0, d = far * t, b = a + Math.sin(t * 5 + wave) * 0.16, px = x + Math.cos(b) * d, pz = z + Math.sin(b) * d;
				line[j] = new double[] {px, built(px, pz) - 0.1 + (1 - t) * thick * 0.7, pz, Forms.mix(thick * 0.62, 0.45, Math.pow(t, 0.7))};
			}
			trees.wood(line, "jungle_wood");
		}
		trees.giant(x, y, z, Math.min(38 - y - thick * 3.4, 19 * m), thick, 0, "jungle_wood", "dark_oak", "jungle", "jungle");
		trees.strands(x, z, thick * 5, y + 12, CEIL, r < 30 ? 8 : 20, Trees.leaves("jungle"));
	}


	/** Three trees with a round deck around each, and a bridge of rope from there to the temple. */
	private void houses() {
		int count = r < 30 ? 2 : 3;
		double[] ways = r < 30 ? new double[] {0.12, Math.PI + 0.1} : new double[] {0.1, Math.PI - 0.12, -1.02};
		for (int i = 0; i < count; i++) {
			double a = ways[i], d = r * 0.63;
			// As far from where people start as it gets.
			double best = a, most = -1;
			for (double b = a - 0.35; b <= a + 0.35; b += 0.05) {
				double free = Math.min(9, s.toStart((int) (Math.cos(b) * d), (int) (Math.sin(b) * d))) - Math.abs(b - a) * 4;
				if (free > most) {
					most = free;
					best = b;
				}
			}
			double x = Math.cos(best) * d, z = Math.sin(best) * d, wide = 4.2 * m, thick = 1.35 * m;
			int y = top - 1, ground = s.floor((int) x, (int) z);
			trees.giant(x, ground, z, 17 * m, thick, "jungle_wood", "dark_oak", "jungle", "jungle");
			s.around((int) Math.round(x), (int) Math.round(z), -1, wide + 1, (px, pz, away) -> {
				double f = far(px - x, pz - z);
				if (f > wide + 0.4) return;
				for (int b = y; b < y + 3; b++) if (f > thick + 0.6) s.clear(px, b, pz);
				s.set(px, y - 1, pz, f > wide - 0.7 ? "stripped_jungle_wood" : "jungle_planks");
				if (f > wide - 0.6) s.set(px, y, pz, "jungle_fence");
				s.floor(px, pz, y);
			});
			// Up along the trunk.
			double turn = best + 1.2;
			for (double t = 0; t < 1; t += 0.02) {
				double b = turn - t * 4.4, away = thick + 1.9 + (1 - t) * 1.4, h = ground + t * (y - ground);
				for (double w = -0.9; w <= 0.9; w += 0.45) {
					int px = (int) Math.round(x + Math.cos(b) * (away + w)), pz = (int) Math.round(z + Math.sin(b) * (away + w)), half = (int) Math.round(h * 2);
					for (int c = (half + 1) / 2; c < (half + 1) / 2 + 3; c++) if (!String.valueOf(s.get(px, c, pz)).contains("wood")) s.clear(px, c, pz);
					if (half % 2 == 0) s.add(px, half / 2 - 1, pz, "jungle_planks");
					else s.add(px, half / 2, pz, "jungle_slab");
				}
			}
			rope(x, z, y, wide);
			// A roof of straw, open on the side of the bridge.
			double in = Math.atan2(-z, -x);
			for (int c = 0; c < 5; c++) {
				double b = in + 0.75 + c * (Math.TAU - 1.5) / 4;
				int px = (int) Math.round(x + Math.cos(b) * (wide - 1.2)), pz = (int) Math.round(z + Math.sin(b) * (wide - 1.2));
				for (int h = y; h < y + 4; h++) s.set(px, h, pz, "stripped_jungle_wood");
			}
			double eaves = y + 3.6;
			sculpt.make(Forms.both(Forms.turned(x, z, eaves, eaves + 3.2, h -> Forms.mix(wide + 1, thick + 0.4, Math.pow((h - eaves) / 3.2, 0.8))), (px, h, pz) -> Forms.mix(wide + 1, thick + 0.4, Math.pow(Sketch.clamp((h - eaves) / 3.2, 0, 1), 0.8)) - 1.7 - far(px - x, pz - z)), x - wide - 2, eaves, z - wide - 2, x + wide + 2, eaves + 4, z + wide + 2, (px, h, pz, up, w) -> "bamboo_mosaic", false, true);
			s.set((int) Math.round(x + Math.cos(in) * (wide - 1)), y + 3, (int) Math.round(z + Math.sin(in) * (wide - 1)), "lantern[hanging=true]");
			trees.strands(x, z, thick * 5, y + 6, CEIL, 8, Trees.leaves("jungle"));
		}
	}

	private void rope(double x, double z, int y, double wide) {
		double d = far(x, z), ux = x / d, uz = z / d, from = half(steps - 1) / Math.max(Math.abs(ux), Math.abs(uz)), to = d - wide + 0.4, l = to - from;
		for (double t = -0.03; t <= 1.03; t += 0.25 / l) {
			double at = from + l * t, h = Forms.mix(top, y, Sketch.clamp(t, 0, 1)) - Math.sin(Math.PI * Sketch.clamp(t, 0, 1)) * Math.min(2.2, l * 0.12);
			int half = (int) Math.round(h * 2);
			for (double w = -1.2; w <= 1.2; w += 0.4) {
				int px = (int) Math.round(ux * at - uz * w), pz = (int) Math.round(uz * at + ux * w);
				for (int c = (half + 1) / 2; c < (half + 1) / 2 + 3; c++) if (t > 0.05) s.clear(px, c, pz);
				if (s.solid(px, half / 2 - 1, pz)) continue;
				if (half % 2 == 0) s.set(px, half / 2 - 1, pz, "jungle_slab[type=top]");
				else s.set(px, half / 2, pz, "jungle_slab");
				s.floor(px, pz, (half + 1) / 2);
			}
		}
	}

	/** A wall of trees at the edge, and a few very tall ones inside, whose leaves close far above everybody. */
	private void wood() {
		int inside = 0;
		for (int i = 0; i < 60 && inside < Math.round(6 * k * k); i++) {
			double a = i * 2.39996 + 0.7, d = r * (0.66 + (i * 7 % 6) * 0.055), x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (s.toStart((int) x, (int) z) < 6 || stream.at(x, z) < 2.5 || Math.max(Math.abs(x), Math.abs(z)) < foot + 5 || !s.free(x, z, 5 * m) || !land(x, z) || Math.min(Math.abs(x), Math.abs(z)) < 3.5) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			boolean open = y < 2;
			for (int dx = -3; dx <= 3 && open; dx++) for (int dz = -3; dz <= 3; dz++) for (int h = 2; h < 16; h += 2) if (s.solid((int) x + dx, y + h, (int) z + dz)) open = false;
			if (!open) continue;
			s.take(x, z, 6 * m);
			trees.giant(x, y, z, any(16, 21) * Math.min(1.1, m), any(1.1, 1.45) * m, "jungle_wood", "dark_oak", "jungle", "jungle");
			trees.strands(x, z, 6 * m, y + 12, CEIL, 9, Trees.leaves("jungle"));
			inside++;
		}
		for (int i = 0; i < 95; i++) {
			double a = i * 2.39996 + 0.4, d = r * 0.985 + 1 + (i * 5 % 9) * 1.35 * m, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (apart(a, falls) < 0.3 || stream.at(x, z) < 3 || !land(x, z) || s.toStart((int) x, (int) z) < 5) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (i % 3 == 0) trees.giant(x, y, z, any(13, 18) * m, any(1.2, 1.6) * m, "jungle_wood", "dark_oak", "jungle", "jungle");
			else trees.oak(x, y, z, any(0.75, 1.15) * m, "jungle_wood", "dark_oak", "jungle", "jungle");
		}
		drape();
	}

	/** Moss and long strands over every wall of rock around here. */
	private void drape() {
		for (int i = 0; i < 28; i++) {
			double a = Math.TAU * i / 28;
			if (apart(a, falls) > 0.2) rocks.overgrow(Math.cos(a) * r * 1.02, Math.sin(a) * r * 1.02, 9 * m, 0, 22, 0.95, "moss_block");
		}
		s.ring(r * 0.9, r + 7, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y < 3 || apart(Math.atan2(z, x), falls) < 0.16) return;
			// Down from the edge, on the side of the middle.
			int px = x - (int) Math.round(x / d), pz = z - (int) Math.round(z / d), low = s.floor(px, pz);
			if (low > y - 2 || s.noise(x, z, 3, 95) < -0.1) return;
			int length = 1 + s.random.nextInt(Math.max(1, y - low));
			for (int h = y - 1; h >= y - length && h >= low; h--) if (s.empty(px, h, pz)) s.set(px, h, pz, Trees.leaves("jungle"));
		});
	}

	/** Ferns where it's damp, and nothing on the ways through. */
	private void under() {
		s.disc(r + 8, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!s.empty(x, y, z) || !(on(x, z, "grass_block") || on(x, z, "moss_block"))) return;
			// Thick in places, and always at the foot of something.
			double next = 0;
			for (int[] q : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (!s.empty(x + q[0], y, z + q[1]) && s.solid(x + q[0], y, z + q[1])) next = 0.7;
			double thick = s.noise(x, z, 6, 85) + Sketch.smooth(d, r * 0.7, r) * 0.6 + next;
			if (thick < 0.25 || s.toStart(x, z) < 4 || Math.min(Math.abs(x), Math.abs(z)) < 5 && thick < 1.1) return;
			int pick = s.random.nextInt(12);
			if (pick < 3 && s.empty(x, y + 1, z)) s.tall(x, y, z, "large_fern");
			else if (pick < 6) s.set(x, y, z, "fern");
			else if (pick < 9) s.set(x, y, z, "short_grass");
			else if (pick == 9 && thick > 0.7) s.set(x, y, z, "blue_orchid");
		});
		// Leaves as big as doors, in the corners where nobody runs.
		int big = 0;
		for (int i = 0; i < 80 && big < 16 * k * k; i++) {
			double a = i * 2.39996 + 2.2, d = r * (0.5 + (i * 5 % 7) * 0.075), x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (s.toStart((int) x, (int) z) < 7.5 || stream.at(x, z) < 0.8 || Math.max(Math.abs(x), Math.abs(z)) < foot + 2.5 || Math.min(Math.abs(x), Math.abs(z)) < 3.5 || !s.free(x, z, 2) || !land(x, z)) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (y > 2 || !s.empty((int) Math.round(x), y, (int) Math.round(z)) && s.solid((int) Math.round(x), y, (int) Math.round(z))) continue;
			s.take(x, z, 2.6);
			trees.frond(x, y, z, any(2.2, 3.6), i % 3 == 0 ? "azalea" : "jungle");
			big++;
		}
		for (int i = 0; i < 16 * k; i++) {
			double a = i * 2.39996 + 1, d = r * (0.55 + (i * 3 % 5) * 0.09), x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (s.toStart((int) x, (int) z) < 8 || stream.at(x, z) < 1 || s.floor((int) x, (int) z) > 3 || Math.max(Math.abs(x), Math.abs(z)) < foot + 3) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			sculpt.make(Forms.rough(Forms.egg(x, y - 0.4, z, any(1.6, 2.6), any(1.4, 2.2), any(1.6, 2.6)), s, 0.4, 2, 86), x - 4, y - 1, z - 4, x + 4, y + 4, z + 4, (px, py, pz, up, in) -> Trees.leaves("jungle"), false, false);
		}
	}
}
