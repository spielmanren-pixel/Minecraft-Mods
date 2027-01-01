package dev.matchpoint;

/**
 * What every place is drawn with: its size, its ground, and the tools for everything that isn't square. A place has one
 * thing you see from everywhere, a few big shapes around it, and quiet ground in between.
 */
abstract class Site {
	final Sketch s;
	final Sculpt sculpt;
	final Trees trees;
	final Rocks rocks;
	/** How far from the middle the edge is, and how that compares to the usual map. */
	final int r;
	final double k;
	/** The same for things that shouldn't get as small or as big as the map does. */
	final double m;

	Site(Sketch s) {
		this.s = s;
		sculpt = new Sculpt(s);
		trees = new Trees(s);
		rocks = new Rocks(s);
		r = s.radius;
		k = r / 40.0;
		m = Math.pow(k, 0.55);
	}

	abstract void draw();

	double any(double from, double to) {
		return from + s.random.nextDouble() * (to - from);
	}

	static double far(double x, double z) {
		return Forms.len(x, z);
	}

	/** How far apart two directions are, from 0 to half a turn. */
	static double apart(double a, double b) {
		return Math.abs(Math.IEEEremainder(a - b, Math.TAU));
	}

	static String facing(double dx, double dz) {
		return Sketch.facing(dx, dz);
	}

	/** How much something looks up here on the whole, whatever single blocks do: 1 on a flat top, 0 on a wall. */
	static double lie(Forms.Form f, double x, double y, double z, double wide) {
		double gx = f.at(x + wide, y, z) - f.at(x - wide, y, z), gy = f.at(x, y + wide, z) - f.at(x, y - wide, z), gz = f.at(x, y, z + wide) - f.at(x, y, z - wide), l = Forms.len(gx, gy, gz);
		return l < 1e-9 ? 0 : gy / l;
	}

	// Ground

	/** The ground as it's shaped, before anything is on it: the first open air in every column. */
	void land(double size, Forms.Flat high, Sketch.Paint top, Sketch.Paint under) {
		s.ground(size, (x, z, d) -> high.at(x, z), top, under);
	}

	/** What the ground is made of where it's flat, and where it's a cliff. */
	interface Face {
		String at(int x, int y, int z, double up);
	}

	/**
	 * Ground with cliffs in it: flat parts stay flat, and steep ones are rock with ledges half a block high.
	 *
	 * @param high the top of the ground, 0 for level with the middle
	 */
	void terrain(double size, Forms.Flat high, Sketch.Paint top, Tones rock, Sketch.Paint under) {
		int n = (int) Math.ceil(size) + 2;
		// Every height that's needed is looked up twice in each direction of each block.
		double[][] h = new double[n * 4 + 2][n * 4 + 2];
		for (int i = 0; i < h.length; i++) for (int j = 0; j < h.length; j++) h[i][j] = high.at(i * 0.5 - n - 0.25, j * 0.5 - n - 0.25);
		int[][] level = levels(n, h);
		s.disc(size, (x, z, d) -> {
			int i = (x + n) * 2, j = (z + n) * 2;
			double a = h[i][j], b = h[i + 1][j], c = h[i][j + 1], e = h[i + 1][j + 1], low = Math.min(Math.min(a, b), Math.min(c, e)), mid = (a + b + c + e) / 4;
			double lowest = low;
			for (int q = Math.max(0, i - 2); q <= Math.min(h.length - 1, i + 3); q++) lowest = Math.min(lowest, Math.min(h[q][Math.max(0, j - 2)], h[q][Math.min(h.length - 1, j + 3)]));
			for (int q = Math.max(0, j - 1); q <= Math.min(h.length - 1, j + 2); q++) lowest = Math.min(lowest, Math.min(h[Math.max(0, i - 2)][q], h[Math.min(h.length - 1, i + 3)][q]));
			boolean steep = mid - lowest > 1.3;
			int full = steep ? (int) Math.floor(low * 2 + 1e-6) / 2 : (int) Math.round(mid);
			if (steep && low < 0 && low != Math.floor(low)) full = (int) Math.floor(low);
			if (!steep && level[x + n][z + n] != NONE) full = level[x + n][z + n];
			for (int y = Math.min(s.bottom, full - 3); y < full; y++) s.set(x, y, z, steep && y > lowest - 2 ? rock.at(s, 0.4 + (y - lowest) * 0.05, x, y, z) : y == full - 1 ? top.at(x, y, z) : under.at(x, y, z));
			if (!steep) {
				s.floor(x, z, full);
				return;
			}
			int highest = (int) Math.ceil(Math.max(Math.max(a, b), Math.max(c, e)));
			for (int y = full; y < highest; y++) {
				int mask = 0;
				double[] q = {a, b, c, e};
				for (int t = 0; t < 8; t++) if (q[t & 3] >= y + 0.25 + (t >> 2) * 0.5) mask |= 1 << t;
				String stone = rock.at(s, 0.55 + (y - lowest) * 0.05, x, y, z), fit = Sculpt.fit(mask);
				if (fit == null) break;
				s.set(x, y, z, fit.isEmpty() ? stone : Tones.steps(stone) == null ? stone : Tones.steps(stone) + fit);
				full = y + 1;
			}
			s.floor(x, z, full);
		});
	}

	private static final int NONE = 99;

	/** How high the ground is where people walk, without the little bumps and dents: every level is wide, and its edge is one clean line. */
	private int[][] levels(int n, double[][] h) {
		int w = n * 2 + 1;
		int[][] level = new int[w][w];
		for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
			double low = 99, high = -99, sum = 0;
			for (int i = x * 2; i < x * 2 + 2; i++) for (int j = z * 2; j < z * 2 + 2; j++) {
				low = Math.min(low, h[i][j]);
				high = Math.max(high, h[i][j]);
				sum += h[i][j];
			}
			int full = (int) Math.round(sum / 4);
			level[x][z] = high - low > 1.3 || full < 0 || full > 4 ? NONE : full;
		}
		for (int turn = 0; turn < 3; turn++) {
			int[][] next = new int[w][];
			for (int x = 0; x < w; x++) next[x] = level[x].clone();
			for (int x = 3; x < w - 3; x++) for (int z = 3; z < w - 3; z++) {
				if (level[x][z] == NONE) continue;
				int[] many = new int[5];
				int all = 0;
				for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
					int o = level[x + a][z + b];
					if (o == NONE || a * a + b * b > 11) continue;
					many[o]++;
					all++;
				}
				int at = 0;
				for (int seen = many[0]; seen * 2 < all; seen += many[at]) at++;
				next[x][z] = at;
			}
			level = next;
		}
		return level;
	}

	/**
	 * Soft ground without a single hard step: whatever is left over above a whole block becomes half a block.
	 *
	 * @param half what half a block of it is called, or "snow" for layers as thin as they come
	 */
	void dunes(double size, Forms.Flat high, String top, String half, String under) {
		s.disc(size, (x, z, d) -> {
			double h = high.at(x, z);
			int full = (int) Math.floor(h + (half.equals("snow") ? 0.06 : 0.25));
			double rest = h - full;
			// On a steep slope half blocks would only draw stripes.
			if (!half.equals("snow") && rest >= 0.25 && Math.max(Math.abs(high.at(x + 1, z) - high.at(x - 1, z)), Math.abs(high.at(x, z + 1) - high.at(x, z - 1))) > 1) {
				full = (int) Math.round(h);
				rest = 0;
			}
			for (int y = Math.min(s.bottom, full - 3); y < full; y++) s.set(x, y, z, y >= full - 2 ? top : under);
			int up = full;
			if (half.equals("snow")) {
				int layers = (int) Math.round(rest * 8);
				if (layers > 0) s.set(x, full, z, "snow[layers=" + Math.min(7, layers) + "]");
				if (layers > 4) up++;
			} else if (rest >= 0.25) {
				s.set(x, full, z, half);
				up++;
			}
			s.floor(x, z, up);
		});
	}

	/** The direction between these two where nobody starts, this far from the middle. */
	double quiet(double from, double to, double far) {
		double best = from, most = -1;
		for (double a = from; a <= to; a += 0.03) {
			double free = Math.min(14, s.toStart((int) Math.round(Math.cos(a) * far), (int) Math.round(Math.sin(a) * far))) - Math.abs(a - (from + to) / 2) * 2;
			if (free <= most) continue;
			most = free;
			best = a;
		}
		return best;
	}

	/** Another top for the ground wherever this is less than nothing. */
	void cover(double size, Forms.Flat where, String top) {
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z) - 1;
			if (where.at(x, z) <= 0 && s.solid(x, y, z)) s.set(x, y, z, top);
		});
	}

	/** How far a spot is from a line that bends through these, minus half its width. */
	Forms.Flat way(double half, double[]... through) {
		double[][] p = new double[through.length][];
		for (int i = 0; i < p.length; i++) p[i] = new double[] {through[i][0], 0, through[i][1], half};
		Forms.Form line = Forms.along(Forms.curve(p, 8));
		return (x, z) -> line.at(x, 0, z);
	}

	/** A trodden path: its edges fray into what's next to it, in patches and not everywhere. Where it climbs, there's a step. */
	void path(double size, Forms.Flat where, String core, String edge, String step) {
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z) - 1;
			double at = where.at(x, z) + s.noise(x, z, 5, 40) * 0.7;
			if (at > 1.7 || !s.solid(x, y, z) || !s.empty(x, y + 1, z)) return;
			double soft = s.noise(x, z, 3, 41);
			boolean drop = false;
			for (int[] side : SIDES) drop |= s.floor(x + side[0], z + side[1]) <= y;
			if (drop && at <= 0.6) s.set(x, y, z, step);
			else if (at <= 0) s.set(x, y, z, soft > 0.62 ? edge : core);
			else if (soft > 0.05 + at * 0.3) s.set(x, y, z, edge);
		});
	}

	/** Another shade of the same ground in wide patches, wherever this is more than nothing. */
	void shade(double size, Forms.Flat where, String on, String with) {
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z) - 1;
			if (on.equals(s.get(x, y, z)) && where.at(x, z) + s.noise(x, z, 6, 42) * 0.6 + Tones.grain(x, y, z) * 0.12 > 0) s.set(x, y, z, with);
		});
	}

	/** Where the ground goes down more than a step, its edge gets another block, so nobody looks at bare earth. */
	void hem(double size, String on, String edge) {
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z) - 1;
			if (!on.equals(s.get(x, y, z))) return;
			for (int[] side : SIDES) if (s.floor(x + side[0], z + side[1]) < y && !s.solid(x + side[0], y, z + side[1])) {
				s.set(x, y, z, edge);
				s.set(x, y - 1, z, "stone");
				return;
			}
		});
	}

	/** Where the land ends, out of everyone's reach: not in a circle, but in bays and tongues of rock. Before anything grows there. */
	void coast(double least, double most, String rock) {
		s.disc(r + 16, (x, z, d) -> {
			if (d < least - 3) return;
			double edge = Forms.mix(least, most, 0.5 + 0.5 * Sketch.clamp(s.noise(x, z, 19, 43) * 1.5 + s.noise(x, z, 6, 44) * 0.3, -1, 1));
			int y = s.floor(x, z);
			if (d > edge) {
				if (s.solid(x, y - 1, z) || !s.empty(x, y - 1, z)) s.open(x, z, s.bottom - 2);
				for (int h = y; h >= s.bottom - 2; h--) s.clear(x, h, z);
			} else if (d > edge - 2.2) for (int h = y - 2; h >= s.bottom; h--) if (s.solid(x, h, z)) s.set(x, h, z, rock);
		});
	}

	/** Whether there's ground here to put something on. */
	boolean land(double x, double z) {
		int a = (int) Math.round(x), c = (int) Math.round(z);
		return s.solid(a, s.floor(a, c) - 1, c);
	}

	static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

	/** How much the ground may rise here: not at all where someone starts. */
	double calm(double x, double z) {
		return Sketch.smooth(s.toStart((int) Math.round(x), (int) Math.round(z)), 3, 6.5);
	}

	/** Water with an even surface wherever this is less than nothing, deeper towards its middle. */
	void water(double size, Forms.Flat where, int level, int deepest, String bed) {
		s.disc(size, (x, z, d) -> {
			double in = -where.at(x, z);
			if (in < 0) return;
			int deep = (int) Sketch.clamp(1 + in * 0.8, 1, deepest);
			s.open(x, z, level - deep - 1);
			for (int y = Math.min(s.bottom, level - deep - 1); y < level - deep; y++) s.set(x, y, z, bed);
			for (int y = level - deep; y < level; y++) s.set(x, y, z, "water");
			s.floor(x, z, level);
		});
	}

	/** Small things on the ground, only as many as this says for each spot. */
	void scatter(double size, Forms.Flat chance, String what) {
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z);
			if (s.random.nextDouble() < chance.at(x, z) && s.empty(x, y, z) && s.solid(x, y - 1, z)) s.set(x, y, z, what);
		});
	}

	// What stands in the empty parts

	interface Group {
		/** @param room how far it is from here to the next thing */
		void at(int x, int y, int z, double room);
	}

	/**
	 * Puts something into the emptiest spots, one after another: away from ways, walls, water and everyone who starts.
	 *
	 * @param most how many at the most
	 * @param least how much room a spot needs
	 * @param keep how much room is taken afterwards
	 * @param grounds what counts as empty ground
	 */
	void fill(double size, int most, double least, double keep, Group group, String... grounds) {
		int n = (int) Math.ceil(size) + 2, w = n * 2 + 1;
		double[] free = new double[w * w];
		s.disc(size, (x, z, d) -> {
			int y = s.floor(x, z);
			boolean open = s.toStart(x, z) > 3.5 && !s.solid(x, y, z) && !s.solid(x, y + 1, z) && !s.solid(x, y + 2, z);
			if (open) {
				open = false;
				for (String ground : grounds) open |= ground.equals(s.get(x, y - 1, z));
			}
			if (open) for (int[] side : SIDES) open &= Math.abs(s.floor(x + side[0], z + side[1]) - y) < 2;
			if (open) free[(x + n) * w + z + n] = 99;
		});
		for (int i = 0; i < most; i++) {
			double best = least;
			int at = -1;
			for (int pass = 0; pass < 2; pass++) for (int a = 1; a < w - 1; a++) for (int b = 1; b < w - 1; b++) {
				int q = pass == 0 ? a * w + b : (w - 1 - a) * w + w - 1 - b, back = pass == 0 ? -1 : 1;
				double v = free[q];
				if (v == 0) continue;
				v = Math.min(v, Math.min(free[q + back], free[q + back * w]) + 1);
				v = Math.min(v, Math.min(free[q + back * (w + 1)], free[q + back * (w - 1)]) + 1.41);
				free[q] = v;
				if (pass == 1 && v + Tones.grain(q, i, 5) * 0.9 > best) {
					best = v + Tones.grain(q, i, 5) * 0.9;
					at = q;
				}
			}
			if (at < 0) return;
			int x = at / w - n, z = at % w - n;
			group.at(x, s.floor(x, z), z, free[at]);
			for (int a = (int) -keep; a <= keep; a++) for (int b = (int) -keep; b <= keep; b++) {
				int p = x + a + n, q = z + b + n;
				if (p >= 0 && q >= 0 && p < w && q < w && a * a + b * b <= keep * keep) free[p * w + q] = 0;
			}
		}
	}

	private static final java.util.Set<String> TWO_HIGH = java.util.Set.of("tall_grass", "large_fern", "peony", "rose_bush", "lilac", "sunflower");

	/** A patch of plants, thick in its middle and thin at its edge. */
	void drift(double cx, double cz, double wide, double thick, String... plants) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide + 1, (x, z, d) -> {
			double in = 1 - far(x - cx, z - cz) / wide + s.noise(x, z, 3, 45) * 0.35;
			int y = s.floor(x, z);
			if (in <= 0 || s.random.nextDouble() > in * thick * 1.6 || !s.empty(x, y, z) || !s.solid(x, y - 1, z)) return;
			String soil = String.valueOf(s.get(x, y - 1, z));
			if (!(soil.contains("grass_block") || soil.contains("moss") || soil.contains("podzol") || soil.contains("dirt") && !soil.contains("path") || soil.contains("sand"))) return;
			String plant = plants[s.random.nextInt(plants.length)];
			if (!TWO_HIGH.contains(plant)) s.set(x, y, z, plant);
			else if (s.empty(x, y + 1, z)) s.tall(x, y, z, plant);
		});
	}

	/** Green that hangs down the walls here, thick in some places and absent in others. */
	void ivy(double cx, double cz, double wide, int low, int high, double much, String... leaves) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide, (x, z, d) -> {
			for (int[] side : SIDES) for (int y = high; y > low; y--) {
				if (!s.solid(x + side[0], y, z + side[1]) || !s.empty(x, y, z)) continue;
				String wall = String.valueOf(s.get(x + side[0], y, z + side[1]));
				if (!(wall.contains("stone") || wall.contains("andesite") || wall.contains("brick")) || wall.contains("stairs") || wall.contains("slab")) continue;
				if (s.noise(x + side[0] * 9, z + side[1] * 9, 3, 47) + s.noise(x + z, y, 4, 48) * 0.5 < 1 - much * 2) continue;
				s.set(x, y, z, Trees.leaves(leaves[s.random.nextInt(leaves.length)]));
				break;
			}
		});
		// What started somewhere grows down from there.
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide, (x, z, d) -> {
			for (int y = high; y > low; y--) {
				String at = s.get(x, y, z);
				if (at == null || !at.contains("leaves") || !s.empty(x, y - 1, z)) continue;
				int length = s.random.nextInt(3);
				for (int h = 1; h <= length && y - h >= low && s.empty(x, y - h, z); h++) s.set(x, y - h, z, at);
				break;
			}
		});
	}

	/** A round bush, wider than it's high. */
	void bush(double x, double y, double z, double wide, double high, String... leaves) {
		sculpt.make(Forms.rough(Forms.egg(x, y + high * 0.2, z, wide, high * 0.8, wide), s, 0.45, 1.8, 86), x - wide - 1, y - 0.4, z - wide - 1, x + wide + 1, y + high + 1, z + wide + 1, (px, py, pz, up, in) -> Trees.leaves(leaves[(int) Sketch.clamp((py - y) / high * leaves.length + Tones.grain((int) px, (int) py, (int) pz) * 0.5, 0, leaves.length - 1)]), false, false);
	}

	/** A stone with a smaller one next to it, and moss on their backs. */
	void boulder(double x, double y, double z, double wide, double high, Tones tones, String moss) {
		double a = Tones.grain((int) x, 3, (int) z) * Math.TAU;
		// Broad and low, half of it in the ground.
		rocks.stone(Forms.all(rocks.shard(x, y, z, wide * 1.3, high * 0.8, wide, 0.7), rocks.shard(x + Math.cos(a) * wide * 1.5, y - 0.3, z + Math.sin(a) * wide * 1.5, wide * 0.75, high * 0.55, wide * 0.7, 0.7)), x - wide * 3, y - 2, z - wide * 3, x + wide * 3, y + high, z + wide * 3, y - 1, y + high, tones);
		if (moss != null) rocks.overgrow(x, z, wide * 2, (int) y, (int) (y + high + 2), 0.62, moss);
	}

	/** Swells of the ground that are one step high, and none where people start. */
	double swell(double x, double z, double wide, double much) {
		return s.noise(x, z, wide, 46) > 1 - much && calm(x, z) > 0.7 ? 1 : 0;
	}

	boolean on(int x, int z, String ground) {
		return ground.equals(s.get(x, s.floor(x, z) - 1, z));
	}

	/** A way that climbs from one spot to another, half a block at a time. */
	void ramp(double x0, double y0, double z0, double x1, double y1, double z1, double half, String planks, String rail) {
		double dx = x1 - x0, dz = z1 - z0, l = far(dx, dz), ux = dx / l, uz = dz / l;
		String slab = Tones.steps(planks) + "_slab";
		for (int x = (int) Math.floor(Math.min(x0, x1) - half - 1); x <= Math.max(x0, x1) + half + 1; x++) for (int z = (int) Math.floor(Math.min(z0, z1) - half - 1); z <= Math.max(z0, z1) + half + 1; z++) {
			double along = (x - x0) * ux + (z - z0) * uz, off = Math.abs(-(x - x0) * uz + (z - z0) * ux);
			if (along < -0.5 || along > l + 0.5 || off > half + 0.5) continue;
			int h = (int) Math.round(Forms.mix(y0, y1, Sketch.clamp(along / l, 0, 1)) * 2);
			if (rail != null && off > half - 0.5) {
				s.add(x, Math.floorDiv(h + 1, 2), z, rail);
			}
			if (Math.floorMod(h, 2) == 0) s.set(x, Math.floorDiv(h, 2) - 1, z, planks);
			else s.set(x, Math.floorDiv(h, 2), z, slab);
			s.floor(x, z, Math.floorDiv(h + 1, 2));
		}
	}

	/**
	 * A bridge between two spots that hangs down in the middle, or arches up when that's less than nothing. It climbs by
	 * half a block at a time.
	 */
	void span(double x0, double y0, double z0, double x1, double y1, double z1, double half, double sag, String planks, String edge) {
		double dx = x1 - x0, dz = z1 - z0, l = far(dx, dz), ux = dx / l, uz = dz / l;
		for (int x = (int) Math.floor(Math.min(x0, x1) - half - 1); x <= Math.max(x0, x1) + half + 1; x++) for (int z = (int) Math.floor(Math.min(z0, z1) - half - 1); z <= Math.max(z0, z1) + half + 1; z++) {
			double along = (x - x0) * ux + (z - z0) * uz, off = Math.abs(-(x - x0) * uz + (z - z0) * ux), t = Sketch.clamp(along / l, 0, 1);
			if (along < -0.5 || along > l + 0.5 || off > half + 0.5) continue;
			int h = (int) Math.round((Forms.mix(y0, y1, t) - sag * 4 * t * (1 - t)) * 2), y = Math.floorDiv(h, 2);
			String wood = off > half - 0.5 && half > 0.8 ? edge : planks;
			if (s.solid(x, y, z) || Math.floorMod(h, 2) == 0 && s.solid(x, y - 1, z)) continue;
			if (Math.floorMod(h, 2) == 0) s.set(x, y - 1, z, wood);
			else s.set(x, y, z, Tones.steps(wood) + "_slab");
			s.floor(x, z, Math.floorDiv(h + 1, 2));
		}
	}

	/** A bridge of stone with an arch below it and a low wall on both sides. */
	void vault(double x0, double y0, double z0, double x1, double y1, double z1, double half, double rise, String deck, Tones body, String rail) {
		double l = far(x1 - x0, z1 - z0), ux = (x1 - x0) / l, uz = (z1 - z0) / l;
		Forms.Flat top = (x, z) -> {
			double t = Sketch.clamp(((x - x0) * ux + (z - z0) * uz) / l, 0, 1);
			return Forms.mix(y0, y1, t) + rise * Math.sin(Math.PI * t);
		};
		Forms.Form f = (x, y, z) -> {
			double along = (x - x0) * ux + (z - z0) * uz, off = Math.abs(-(x - x0) * uz + (z - z0) * ux), t = along / l * 2 - 1, h = top.at(x, z);
			return Math.max(Math.max(Math.max(-along, along - l), off - half - 1), Math.max(y - h + (off > half ? -0.5 : 0.5), h - 1.9 - t * t * Math.min(5, l * 0.4) - y));
		};
		double ax = Math.min(x0, x1) - half - 2, bx = Math.max(x0, x1) + half + 2, az = Math.min(z0, z1) - half - 2, bz = Math.max(z0, z1) + half + 2;
		sculpt.make(f, ax, Math.min(y0, y1) - 6, az, bx, Math.max(y0, y1) + rise + 2, bz, (x, y, z, up, in) -> Math.abs(-(x - x0) * uz + (z - z0) * ux) > half ? rail : up > 0.35 ? deck : body.at(s, 0.6, x, y, z));
		for (int x = (int) ax; x <= bx; x++) for (int z = (int) az; z <= bz; z++) {
			double along = (x - x0) * ux + (z - z0) * uz, off = Math.abs(-(x - x0) * uz + (z - z0) * ux);
			if (along >= 0 && along <= l && off <= half + 0.4) s.floor(x, z, (int) Math.ceil(top.at(x, z) - 0.2));
		}
	}

	// Islands

	/**
	 * A piece of land in the sky: flat on top, with a skirt of rock that runs down into a few long points.
	 *
	 * @param shape how far a spot is from its shore, less than nothing on land
	 * @param deep how far down its longest point reaches
	 * @param high how high its ground is
	 */
	void isle(double cx, double cz, double wide, Forms.Flat shape, double deep, Forms.Flat high, String top, Tones rock) {
		isle(cx, cz, wide, shape, deep, high, top, "dirt", (x, y, z, up) -> rock.at(s, up, x, y / 3, z));
	}

	/** What the rock under an island is made of. Its light goes from 0 at the lowest point to 1 under the grass. */
	interface Under {
		String at(int x, int y, int z, double light);
	}

	void isle(double cx, double cz, double wide, Forms.Flat shape, double deep, Forms.Flat high, String top, String soil, Under rock) {
		int layer = 300 + (int) Math.floorMod(Math.round(cx * 7 + cz * 13), 97L);
		for (int x = (int) Math.floor(cx - wide); x <= cx + wide; x++) for (int z = (int) Math.floor(cz - wide); z <= cz + wide; z++) {
			double in = -shape.at(x, z);
			if (in <= 0) continue;
			int y = (int) Math.round(high.at(x, z));
			double t = Sketch.clamp(in / (wide * 0.82), 0, 1);
			// Long points where the noise is high, and a rim that's a few blocks thick.
			double down = 2 + Math.pow(t, 0.85) * deep * (0.42 + 0.58 * Math.pow(Sketch.clamp(s.rough(x, z, wide * 0.62, layer) * 0.75 + 0.55 + t * 0.35, 0, 1.2), 1.7)) + s.noise(x, z, 2.5, layer + 1) * 1.2 * Math.min(1, in);
			int low = (int) Math.round(y - down);
			double streak = s.noise(x, z, 2.2, layer + 2);
			for (int b = low; b < y - 1; b++) {
				if (!s.empty(x, b, z)) continue;
				double up = (double) (b - low) / Math.max(1, y - low);
				s.set(x, b, z, b == y - 2 && in > 1.2 ? soil : rock.at(x, b, z, 0.28 + up * 0.5 + streak * 0.24));
			}
			if (s.empty(x, y - 1, z)) s.set(x, y - 1, z, top);
			s.floor(x, z, y);
		}
	}

	/** What clouds are made of here. */
	String cloud() {
		return "snow_block";
	}

	/** Clouds below everything, flat at their feet and round at their heads. */
	void clouds(int many, double from, double to, int y) {
		// Only a few, and most of them out where nobody looks straight down on them.
		int count = Math.max(3, many * 2 / 3);
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + 0.3) / count + any(-0.2, 0.2), d = Forms.mix(from, to, Math.sqrt((i * 5 % count + 0.7) / count)), x = Math.cos(a) * d, z = Math.sin(a) * d;
			double size = Math.min(14, any(7, 10) * m), low = Math.min(y + any(0, 3), -16.5 - size * 0.4), turn = any(0, Math.PI), c = Math.cos(turn), sn = Math.sin(turn);
			// Long and low, and flat below: a wide base with a few soft heads on it.
			Forms.Form[] puffs = new Forms.Form[7];
			for (int j = 0; j < puffs.length; j++) {
				double along = (j - 3) / 3.0, big = size * (0.66 - 0.34 * along * along) * any(0.85, 1.15), off = any(-0.22, 0.22) * size;
				puffs[j] = Forms.egg(x + c * along * size * 1.35 - sn * off, low, z + sn * along * size * 1.35 + c * off, big, big * (0.26 + 0.1 * (j % 2)), big * 0.8);
			}
			sculpt.make(Forms.both(Forms.grown(1.6, puffs), Forms.above(low - 0.6)), x - size * 2.2, low - 1, z - size * 2.2, x + size * 2.2, low + size * 0.7, z + size * 2.2, (p, h, q, up, in) -> cloud(), false, false);
		}
	}

	/** A round island that isn't quite round. */
	Forms.Flat blot(double cx, double cz, double size, double uneven, int layer) {
		return (x, z) -> far(x - cx, z - cz) - size * (1 + uneven * s.noise(cx + (x - cx) * 0.5, cz + (z - cz) * 0.5, size * 0.45, layer));
	}
}
