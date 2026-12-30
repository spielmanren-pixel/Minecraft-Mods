package dev.matchpoint;

/** An island like a slice of cake. A gingerbread castle stands in the middle, and nearly everything around it can be eaten. */
final class CandyMap extends Craft {
	private static final String[] BRIGHT = {"red_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete", "magenta_concrete", "orange_concrete"};
	private static final String[] ICING = {"red", "light_blue", "pink", "red", "yellow", "purple"};
	private static final String COOKIE = "terracotta", BAKED = "packed_mud";

	CandyMap(Sketch s) {
		super(s);
	}

	void draw() {
		views(2.6);
		int castle = r < 30 ? 7 : 9;
		land((x, z, d) -> Math.max(0, (s.rough(x, z, 15, 1) + 0.3) * 3.4 * Sketch.smooth(d, castle + 6, castle + 14) * calm(x, z, 3.5, 10) * (1 - Sketch.smooth(d, r - 3, r) * 0.6)) + ridge(x, z, d, 3.5),
			(x, y, z, steep) -> {
				double swirl = s.noise(x, z, 9, 11) + s.noise(x, z, 4, 12) * 0.35;
				return steep > 2.4 ? "pink_concrete" : Math.abs(swirl) < 0.07 ? "white_wool" : mix(x, y, z, "pink_wool", "pink_wool", "pink_wool", "pink_concrete");
			},
			(x, y, z) -> {
				// Icing that runs down the side, then sponge, cream and jam.
				if (y > -4 - 2.5 * s.noise(x, z, 3, 13)) return "pink_concrete";
				int layer = Math.floorMod(-y, 9);
				return layer == 7 ? "white_concrete" : layer == 8 ? "red_concrete" : y < -17 ? "brown_concrete" : mix(x, y, z, "yellow_terracotta", "smooth_sandstone", "sandstone", "yellow_terracotta");
			});
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.06 * (i % 2 == 0 ? 1 : -1);
			trail(new double[][] {{p[0] * 1.05, p[1] * 1.05}, {p[0] * 0.68 - Math.sin(a) * bend, p[1] * 0.68 + Math.cos(a) * bend}, {p[0] * 0.2, p[1] * 0.2}}, 1.6, "waxed_cut_copper", "waxed_cut_copper", "acacia_planks", "waxed_cut_copper", "stripped_acacia_wood");
		}
		castle(castle);
		if (r >= 34) donutGate();
		int cakes = r < 30 ? 2 : r < 50 ? 5 : 9;
		for (int i = 0, made = 0; i < 260 && made < cakes; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(castle + 7, r - 5));
			if (!s.free(p[0], p[1], 4.6)) continue;
			cupcake(p[0], Math.max(0, s.floor(p[0], p[1])), p[1], made++);
			s.take(p[0], p[1], 5);
		}
		jelly(castle);
		canes(castle);
		cotton(castle);
		s.spread(r < 30 ? 260 : 330, 2.4, castle + 5, r - 2, this::lollipop);
		s.spread(190, 1.9, castle + 4, r - 1.5, this::gumdrop);
		s.spread(300, 1.8, castle + 4, r - 2, this::treat);
		scoops();
		sprinkles(castle);
		s.glow(7, 4, 9);
	}

	// The castle

	private void castle(int half) {
		s.disc(half + 3.4, (x, z, d) -> {
			s.open(x, z, 0);
			s.set(x, -1, z, Math.max(Math.abs(x), Math.abs(z)) <= half ? (x + z & 1) == 0 ? "brown_concrete" : "white_concrete" : "waxed_cut_copper");
			s.set(x, -2, z, "brown_terracotta");
			s.floor(x, z, 0);
		});
		int top = 8;
		// Walls of gingerbread, with icing on every edge and sweets for buttons.
		s.box(-half, 0, -half, half, top, half, (x, y, z) -> {
			int ex = Math.abs(x), ez = Math.abs(z);
			if (ex != half && ez != half) return y == 4 && (ex > 3 || ez > 3) ? (ex + ez) % 4 == 0 ? "smooth_quartz" : "acacia_planks" : null;
			int along = ex == half ? ez : ex;
			if (y == 0 || y == 4) return "smooth_quartz";
			if (y == top) return (along & 1) == 0 ? "smooth_quartz" : null;
			if (y == top - 1) return "smooth_quartz";
			if (y == 2 && along > 2 && along % 3 == 1) return BRIGHT[Math.floorMod(x * 3 + z * 5, BRIGHT.length)];
			return mix(x, y, z, BAKED, BAKED, COOKIE);
		});
		// A drip of icing below the top.
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			for (int x = -half + 1; x < half; x++) {
				if (chance(0.45)) p.set(x, top - 2, half, "smooth_quartz");
				if (Math.abs(x) > 2 && Math.abs(x) < half - 1 && Math.abs(x) % 3 == 0) {
					p.set(x, 5, half, "pink_stained_glass");
					p.set(x, 1, half, "pink_stained_glass");
				}
			}
			// The way in: an arch of candy cane.
			p.open(-1, 0, half, 1, 2, half);
			for (int side : new int[] {-1, 1}) for (int y = 0; y <= 4; y++) p.set(side * 2, y, half + 1, y % 2 == 0 ? "red_concrete" : "white_concrete");
			for (int x = -1; x <= 1; x++) p.set(x, 4, half + 1, (x & 1) == 0 ? "red_concrete" : "white_concrete");
			p.set(0, 3, half, "pearlescent_froglight[axis=y]");
			p.set(0, 5, half + 1, "red_concrete");
		}
		// Stairs beside every door, up to the gallery, and more of them to the top of the wall.
		for (int turn = 0; turn < 4; turn++) {
			Place p = new Place(0, 0, 0, turn);
			for (int i = 0; i < 4; i++) {
				int x = 3 + i;
				if (x > half - 1) break;
				p.set(x, i, half - 1, stairs("smooth_quartz", "east"));
				for (int y = 0; y < i; y++) p.set(x, y, half - 1, COOKIE);
				for (int y = i + 1; y <= 4; y++) p.clear(x, y, half - 1);
			}
			p.set(Math.min(half - 1, 7), 4, half - 1, "smooth_quartz");
			// On to the top of the wall.
			for (int i = 0; i < top - 4; i++) {
				if (-3 - i <= -half) break;
				p.set(-3 - i, 5 + i, half - 1, stairs("smooth_quartz", "west"));
				for (int y = 5; y < 5 + i; y++) p.set(-3 - i, y, half - 1, COOKIE);
			}
			for (int x = 4; x < half; x++) p.clear(-x, top, half);
		}
		// Towers like rolls of candy, with roofs like ice cream.
		String[] cream = {"pink", "light_blue", "light_blue", "pink"};
		int n = 0;
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
			int cx = sx * (half + 1), cz = sz * (half + 1);
			String color = cream[n++];
			int tall = top + 2;
			tower(cx, cz, 2.6, 2.6, 0, tall, (x, y, z) -> (Math.floorMod(y + (int) Math.round(Math.atan2(z - cz, x - cx) * 3 / Math.PI), 4) < 2) ? "white_concrete" : color.equals("white") ? "red_concrete" : color + "_concrete");
			spire(cx, tall + 1, cz, 3.2, 6, (x, y, z) -> mix(x, y, z, color + "_wool", color + "_concrete", color + "_wool"), "red_concrete");
		}
		// The big one in the middle: a cone upside down on four legs of candy cane, and a scoop with a cherry on it.
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) for (int y = 0; y <= 4; y++) s.set(sx * 3, y, sz * 3, (y + (sx * sz > 0 ? 1 : 0)) % 2 == 0 ? "red_concrete" : "white_concrete");
		s.box(-3, 5, -3, 3, 5, 3, (x, y, z) -> Math.abs(x) == 3 || Math.abs(z) == 3 ? "smooth_quartz" : null);
		int tip = r < 30 ? 18 : 21;
		tube(0, 0, 3.6, 1.2, 6, tip - 6, (x, y, z) -> y == tip - 6 ? "smooth_quartz" : y > 7 && y < 11 && (Math.abs(x) < 1 || Math.abs(z) < 1) ? "pink_stained_glass" : (y + (int) Math.round(angle(x, z) * 2.2) & 3) == 0 ? "smooth_quartz" : mix(x, y, z, BAKED, COOKIE));
		s.disc(3.6, (x, z, d) -> {
			if (d > 0.5) s.set(x, 5, z, d < 1.2 ? "pink_stained_glass" : "acacia_planks");
		});
		dome(0, tip - 5, 0, 4.9, 5.6, 1.6, (x, y, z) -> s.noise(x, z, 3, 21) * 2.4 + tip - 2.5 < y ? "brown_concrete" : mix(x, y, z, "pink_wool", "pink_concrete", "pink_wool"));
		s.disc(4.9, (x, z, d) -> {
			if (d > 4 && chance(0.5)) s.set(x, tip - 6, z, "pink_concrete");
		});
		s.blob(0, tip + 1.6, 0, 1.6, 1.6, 1.6, 0, (x, y, z) -> "red_concrete", true);
		s.column(0, tip + 3, tip + 4, 0, "green_concrete");
		s.set(1, tip + 5, 0, "green_concrete");
		// Someone's throne would be in the way of a king, so the middle is a big round cookie instead.
		s.disc(2.6, (x, z, d) -> s.set(x, -1, z, d < 0.5 ? "pearlescent_froglight[axis=y]" : chance(0.25) ? "brown_concrete" : "waxed_cut_copper"));
		s.set(0, 5, 0, "pearlescent_froglight[axis=y]");
		s.heart = 0;
		s.take(0, 0, half + 4);
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) s.take(sx * (half + 1), sz * (half + 1), 3.6);
	}

	// Around it

	/** A donut on its edge, so big that you walk through it. */
	private void donutGate() {
		for (int i = 0; i < 2; i++) {
			double at = 0;
			boolean found = false;
			for (int t = 0; t < 60 && !found; t++) {
				at = Math.TAU * s.random.nextInt(Math.max(1, s.players)) / s.players;
				int[] p = s.polar(at, r * 0.56);
				found = s.free(p[0], p[1], 0) || s.toLane(p[0], p[1]) < 1 && open(p[0], p[1], 6);
			}
			if (!found) return;
			int[] p = s.polar(at, r * 0.56);
			String color = i == 0 ? "pink" : "light_blue";
			double nx = Math.cos(at), nz = Math.sin(at), big = 5.2, thick = 2;
			int base = s.floor(p[0], p[1]);
			double cy = base + big - thick - 0.9;
			shape(p[0] - 9, base - 2, p[1] - 9, p[0] + 9, cy + 9, p[1] + 9, (x, y, z) -> {
				double out = (x - p[0]) * nx + (z - p[1]) * nz, side = -(x - p[0]) * nz + (z - p[1]) * nx, up = y - cy, ring = Math.hypot(side, up) - big;
				return thick * thick - ring * ring - out * out;
			}, (x, y, z) -> {
				double out = (x - p[0]) * nx + (z - p[1]) * nz;
				if (out < 0.1 + s.noise(x * 1.7 + y, z * 1.7 - y, 3, 31) * 0.8) return mix(x, y, z, "smooth_sandstone", "yellow_terracotta", "smooth_sandstone");
				return chance(0.16) ? s.pick(BRIGHT) : color + "_concrete";
			});
			s.take(p[0], p[1], 6.5);
		}
	}

	/** Nothing but a path is near here. */
	private boolean open(int x, int z, double size) {
		return Math.hypot(x, z) + size < r && s.free(x + size, z, 0.1) | s.free(x - size, z, 0.1) | s.free(x, z + size, 0.1) | s.free(x, z - size, 0.1);
	}

	/** A cupcake with a door. Its cup is a room, and the cream can be climbed from behind. */
	private void cupcake(int cx, int y, int cz, int kind) {
		String cup = new String[] {"light_blue", "red", "purple", "yellow"}[kind % 4], cream = new String[] {"pink", "white", "pink", "white"}[kind % 4];
		s.around(cx, cz, -1, 5, (x, z, d) -> {
			for (int up = Math.min(s.floor(x, z), y) - 1; up < y; up++) s.set(x, up, z, up == y - 1 ? d < 3.4 ? "brown_concrete" : "pink_concrete" : "pink_terracotta");
			s.open(x, z, y);
			s.floor(x, z, y);
		});
		for (int up = 0; up < 4; up++) {
			double wide = 3.3 + up * 0.28;
			int fy = y + up;
			tube(cx, cz, wide + 0.2, 1.25, fy, fy, (x, h, z) -> ((int) Math.floor(Math.atan2(z - cz, x - cx) * 10 / Math.PI) & 1) == 0 ? cup + "_concrete" : "white_concrete");
		}
		// Cream in rings, each smaller than the one below, with a cherry on top.
		double[] rings = {4.9, 4.5, 3.6, 3.2, 2.2, 1.6};
		for (int i = 0; i < rings.length; i++) {
			int fy = y + 4 + i;
			double w = rings[i];
			s.around(cx, cz, -1, w + 0.2, (x, z, d) -> {
				if (fy == y + 4 && d < 2.6) return;
				s.set(x, fy, z, chance(0.04) ? s.pick(BRIGHT) : cream + (chance(0.3) ? "_concrete" : "_wool"));
			});
		}
		s.set(cx, y + 10, cz, "red_concrete");
		s.set(cx, y + 11, cz, "lightning_rod[facing=up]");
		s.set(cx, y + 5, cz, "pearlescent_froglight[axis=y]");
		// Doors to the middle and out of the back, and steps up the cream.
		int look = lookIn(cx, cz);
		Place p = new Place(cx, y, cz, look);
		for (int side : new int[] {-1, 1}) for (int x = -1; x <= 1; x++) for (int up = 0; up < 3; up++) for (int out = 2; out <= 4; out++) if (up < 2 || x == 0) p.clear(x, up, side * out);
		for (int side : new int[] {-1, 1}) p.set(side * 2, 0, 5, "potted_pink_tulip");
		for (int up = 0; up < 5; up++) {
			p.set(5, up, up - 2, "smooth_quartz_slab[type=top]");
			p.set(6, up, up - 2, "smooth_quartz_slab[type=top]");
			if (up == 0) {
				p.set(5, 0, -3, "smooth_quartz_slab");
				p.set(6, 0, -3, "smooth_quartz_slab");
			}
		}
		p.set(-2, 0, 0, "cake");
		p.set(2, 0, 0, stairs("cherry", "west"));
	}

	/** Ponds of jelly. They're bouncy. */
	private void jelly(int castle) {
		int most = r < 30 ? 1 : r < 50 ? 3 : 6;
		for (int i = 0, made = 0; i < 160 && made < most; i++) {
			double wide = between(2.4, 3.6);
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(castle + 6, r - 5));
			if (!s.free(p[0], p[1], wide + 1)) continue;
			int y = s.floor(p[0], p[1]);
			boolean honey = made % 2 == 1;
			s.around(p[0], p[1], -1, wide + 1, (x, z, d) -> {
				double edge = d + s.noise(x, z, 3, 41) * 0.5;
				s.open(x, z, y);
				if (edge > wide) {
					s.set(x, y - 1, z, "white_concrete");
					if (chance(0.35)) s.set(x, y, z, "smooth_quartz_slab");
				} else {
					s.set(x, y - 1, z, honey ? "honey_block" : "slime_block");
					s.set(x, y - 2, z, honey ? "orange_concrete" : "lime_concrete");
				}
				s.floor(x, z, y);
			});
			s.take(p[0], p[1], wide + 1.4);
			made++;
		}
	}

	/** Candy canes in pairs that make a gate over every path. */
	private void canes(int castle) {
		for (int i = 0; i < s.players; i++) {
			double a = Math.TAU * i / s.players;
			for (double out : r < 30 ? new double[] {castle + 6} : new double[] {castle + 7, r * 0.72}) {
				int[] m = s.polar(a, out);
				for (int side : new int[] {-1, 1}) {
					double x = m[0] - Math.sin(a) * side * 3.4, z = m[1] + Math.cos(a) * side * 3.4;
					int px = (int) Math.round(x), pz = (int) Math.round(z);
					if (!s.empty(px, s.floor(px, pz), pz)) continue;
					cane(px, s.floor(px, pz), pz, Math.sin(a) * side, -Math.cos(a) * side, 7, side > 0 ? "red" : "green");
				}
			}
		}
		for (int i = 0; i < r * 0.35; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 1.5, r + 7));
			if (!s.free(p[0], p[1], 2.2) || !s.solid(p[0], s.floor(p[0], p[1]) - 1, p[1])) continue;
			double a = between(0, Math.TAU);
			cane(p[0], s.floor(p[0], p[1]), p[1], Math.cos(a), Math.sin(a), 8 + s.random.nextInt(5), s.pick("red", "red", "green", "light_blue"));
			s.take(p[0], p[1], 2.4);
		}
	}

	private void cane(int x, int y, int z, double dx, double dz, int tall, String color) {
		int n = 0;
		for (int up = 0; up < tall; up++) s.set(x, y + up, z, n++ % 4 < 2 ? color + "_concrete" : "white_concrete");
		double bow = tall * 0.21;
		int lx = x, ly = y + tall - 1, lz = z;
		for (double t = 0.12; t <= 1.15; t += 0.08) {
			double w = Math.PI * t;
			int px = (int) Math.round(x + dx * bow * (1 - Math.cos(w))), pz = (int) Math.round(z + dz * bow * (1 - Math.cos(w))), py = (int) Math.round(y + tall - 1 + Math.sin(w) * bow);
			if (px == lx && py == ly && pz == lz) continue;
			s.set(px, py, pz, n++ % 4 < 2 ? color + "_concrete" : "white_concrete");
			lx = px;
			ly = py;
			lz = pz;
		}
	}

	/** Trees with cotton candy for leaves. */
	private void cotton(int castle) {
		s.spread(r < 30 ? 300 : 340, 3.2, castle + 6, r - 2, (x, y, z) -> candyTree(x, y, z, 6 + s.random.nextInt(4)));
		for (int i = 0; i < r * 0.6; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 2.5, r + 9));
			int y = s.floor(p[0], p[1]);
			if (!s.free(p[0], p[1], 3) || !s.solid(p[0], y - 1, p[1])) continue;
			candyTree(p[0], y, p[1], 8 + s.random.nextInt(5));
			s.take(p[0], p[1], 3.2);
		}
	}

	private void candyTree(int x, int y, int z, int tall) {
		String color = s.pick("pink", "light_blue", "pink", "white");
		for (int up = -1; up < tall; up++) s.set(x, y + up, z, up % 3 == 0 ? "white_concrete" : "stripped_birch_wood");
		double wide = tall * 0.36 + 0.5;
		for (int i = 0; i < 4; i++) {
			double a = i * 2.2 + tall, out = i == 0 ? 0 : wide * 0.6, w = i == 0 ? wide : wide * 0.72;
			double cx = x + Math.cos(a) * out, cz = z + Math.sin(a) * out, cy = y + tall + (i == 0 ? 0.6 : between(-1.2, 0.4));
			s.blob(cx, cy, cz, w, w * 0.72, w, 0.35, (px, py, pz) -> chance(0.85) ? color + "_wool" : color.equals("white") ? "pink_wool" : "white_wool", false);
		}
	}

	private void lollipop(int x, int y, int z) {
		int tall = 6 + s.random.nextInt(4);
		String a = s.pick(ICING), b = a.equals("pink") ? "magenta" : "white";
		double turn = between(0, Math.PI), wide = between(2.6, 3.6), cy = y + tall + wide - 0.5;
		s.column(x, y - 1, (int) Math.round(cy), z, "white_concrete");
		boolean flat = Math.abs(Math.cos(turn)) > 0.7;
		for (int u = -4; u <= 4; u++) for (int v = -4; v <= 4; v++) {
			double d = Math.hypot(u, v);
			if (d > wide + 0.15) continue;
			boolean stripe = Math.sin(Math.atan2(v, u) + d * 2.4) > 0;
			s.set(flat ? x + u : x, (int) Math.round(cy) + v, flat ? z : z + u, (stripe ? a : b) + "_concrete");
		}
		s.take(x, z, 1.6);
	}

	private void gumdrop(int x, int y, int z) {
		String color = s.pick("red", "lime", "yellow", "purple", "orange", "light_blue");
		double w = between(1.3, 2.3);
		s.blob(x, y - 0.4, z, w, w * 1.15, w, 0, (px, py, pz) -> chance(0.14) ? "white_concrete" : color + (chance(0.5) ? "_stained_glass" : "_concrete"), true);
		s.set(x, y - 1, z, "shroomlight");
	}

	/** Something small to eat: a slab of chocolate, a cookie, a biscuit or a wrapped sweet. */
	private void treat(int x, int y, int z) {
		switch (s.random.nextInt(4)) {
			case 0 -> {
				int tall = 3 + s.random.nextInt(2);
				boolean way = chance(0.5);
				for (int a = 0; a < 3; a++) for (int up = 0; up < tall; up++) if (up < tall - 1 || a > 0) s.set(way ? x + a - 1 : x, y + up, way ? z : z + a - 1, up < 1 ? "red_concrete" : (a + up & 1) == 0 ? "brown_concrete" : "brown_terracotta");
			}
			case 1 -> s.around(x, z, -1, 1.6, (px, pz, d) -> s.set(px, s.floor(px, pz), pz, chance(0.25) ? "brown_carpet" : "waxed_cut_copper_slab"));
			case 2 -> {
				for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
					s.set(x + a, y, z + b, "brown_concrete");
					s.set(x + a, y + 1, z + b, "smooth_quartz_slab[type=double]");
					s.set(x + a, y + 2, z + b, "brown_concrete");
				}
			}
			default -> {
				String color = s.pick("red", "blue", "lime", "purple", "orange");
				s.set(x, y, z, color + "_concrete");
				s.set(x, y + 1, z, color + "_concrete");
				s.set(x + 1, y, z, color + "_concrete");
				s.set(x + 1, y + 1, z, color + "_concrete");
				s.set(x - 1, y, z, color + "_stained_glass_pane");
				s.set(x + 2, y, z, color + "_stained_glass_pane");
			}
		}
	}

	/** Mountains of ice cream behind everything, with sauce that runs down and a wafer in them. */
	private void scoops() {
		String[] kinds = {"pink", "white", "brown", "light_blue"};
		int count = r < 30 ? 5 : r < 50 ? 7 : 9;
		double turn = between(0, Math.TAU);
		for (int i = 0; i < count; i++) {
			double a = turn + Math.TAU * i / count + between(-0.12, 0.12), wide = between(5.5, 8);
			int[] p = s.polar(a, r + wide + 0.8);
			String color = kinds[i % kinds.length], sauce = color.equals("brown") || color.equals("pink") ? "white" : i % 2 == 0 ? "brown" : "red";
			int base = Math.min(3, s.floor(p[0], p[1])) - 1;
			double tall = wide * 1.35;
			s.blob(p[0], base, p[1], wide, tall, wide, 0.12, (x, y, z) -> {
				if (Math.hypot(x, z) < r + 0.6) return null;
				double run = base + tall * (0.62 + s.noise(x, z, 3.2, 51) * 0.3);
				return y > run ? sauce + "_concrete" : chance(0.02) ? s.pick(BRIGHT) : color + (chance(0.7) ? "_wool" : "_concrete");
			}, true);
			int top = base + (int) Math.round(tall);
			if (i % 2 == 0) s.blob(p[0], top + 0.8, p[1], 1.7, 1.7, 1.7, 0, (x, y, z) -> "red_concrete", true);
			else for (int up = -1; up < 7; up++) for (int side = -1; side <= 1; side++) s.set((int) Math.round(p[0] + up * 0.35 - Math.sin(a) * side), top + up - 1, (int) Math.round(p[1] + Math.cos(a) * side), (up + side & 1) == 0 ? "waxed_cut_copper" : "acacia_planks");
			s.take(p[0], p[1], wide);
		}
	}

	private void sprinkles(int castle) {
		s.sprinkle(0.014, castle + 4, r + 9, (x, y, z) -> {
			String under = s.get(x, y - 1, z);
			if (under != null && (under.startsWith("pink") || under.startsWith("white") || under.startsWith("magenta")) && s.empty(x, y, z)) s.set(x, y, z, s.pick("red", "yellow", "lime", "light_blue", "orange", "white", "purple") + "_carpet");
		});
	}
}
