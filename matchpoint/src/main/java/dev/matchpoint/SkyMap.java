package dev.matchpoint;

/** Islands that float in the morning sun, with waterfalls, windmills and a temple. The bridges have no rails. */
final class SkyMap extends Craft {
	private final double heart;

	SkyMap(Sketch s) {
		super(s);
		heart = r < 30 ? 7.4 : r < 50 ? 10.5 : 15;
	}

	private String rock(int x, int y, int z, double t) {
		return fade(t + s.cloud(x, y, z, 3, 160) * 0.2, "stone", "andesite", "stone", "tuff", "deepslate");
	}

	/** A piece of land that hangs in the air: round on top, and torn off below. */
	private void isle(double cx, int y, double cz, double wide, double deep, double hills) {
		int reach = (int) Math.ceil(wide * 1.3) + 1;
		for (int x = (int) Math.floor(cx) - reach; x <= cx + reach; x++) for (int z = (int) Math.floor(cz) - reach; z <= cz + reach; z++) {
			double d = Math.hypot(x - cx, z - cz), a = Math.atan2(z - cz, x - cx);
			double rim = wide * (1 + 0.2 * s.noise(Math.cos(a) * 4 + cx, Math.sin(a) * 4 + cz, 2.2, 161)), t = d / rim;
			if (t > 1) continue;
			int top = y + (int) Math.round(Math.max(0, s.noise(x, z, 5, 162) + 0.1) * hills * Sketch.smooth(1 - t, 0, 0.5) * (s.toStart(x, z) < 3 ? 0 : 1));
			double below = 1.4 + deep * Math.pow(1 - t * t, 0.75) * (0.8 + 0.35 * s.noise(x, z, 3.6, 163)) + Math.pow(Math.max(0, s.noise(x, z, 2.6, 164)), 1.5) * deep * 0.7 * (1 - t);
			int low = (int) Math.round(top - below);
			for (int b = low; b < top; b++) {
				int under = top - 1 - b;
				double patch = s.noise(x, z, 4, 165);
				s.set(x, b, z, under == 0 ? patch > 0.62 ? "moss_block" : patch < -0.66 ? "podzol" : "grass_block" : under < 2 + s.noise(x, z, 3, 166) ? "dirt" : rock(x, b, z, under / (deep * 1.5)));
			}
			s.floor(x, z, top);
			// What hangs from it.
			if (chance(0.1)) for (int b = low - 1; b > low - 2 - s.random.nextInt(5); b--) s.set(x, b, z, t > 0.85 ? "vine[north=true]" : "cave_vines_plant[berries=" + chance(0.35) + "]");
			else if (chance(0.06)) s.set(x, low - 1, z, "hanging_roots");
		}
	}

	/** Water that springs up on an island and jumps off its edge. */
	private void spring(double cx, int y, double cz, double wide, double way) {
		double dx = Math.cos(way), dz = Math.sin(way);
		for (double d = wide * 0.42; d < wide * 1.4; d += 0.4) for (double side = -1.6; side <= 1.6; side += 0.4) {
			double bend = Math.sin(d * 0.7) * 0.7;
			int x = (int) Math.round(cx + dx * d - dz * (side + bend)), z = (int) Math.round(cz + dz * d + dx * (side + bend));
			int f = s.floor(x, z);
			if (!s.solid(x, f - 1, z) || Math.abs(f - y) > 2) continue;
			s.open(x, z, y);
			for (int b = f; b < y; b++) s.set(x, b, z, "dirt");
			if (Math.abs(side) < 1) {
				s.set(x, y - 1, z, "water");
				if (!s.solid(x, y - 2, z)) s.set(x, y - 2, z, "stone");
				if (!s.solid(x, f - 1, z) || d > wide * 0.72) fall(x, y - 1, z, dx, dz);
			} else if (!"water".equals(s.get(x, y - 1, z))) s.set(x, y - 1, z, mix(x, y, z, "mossy_cobblestone", "stone", "moss_block"));
			s.floor(x, z, y);
		}
	}

	private void fall(int x, int y, int z, double dx, double dz) {
		int px = (int) Math.round(x + dx * 1.1), pz = (int) Math.round(z + dz * 1.1);
		if (!s.empty(px, y, pz) || !s.empty(px, y - 1, pz)) return;
		s.set(px, y, pz, "water[level=1]");
		int far = 12 + s.random.nextInt(6);
		for (int b = y - 1; b > y - far; b--) if (s.empty(px, b, pz)) s.set(px, b, pz, "water[level=8]");
	}

	void draw() {
		int inner = Math.max(s.players, 4);
		double reach = s.startRadius * (r < 30 ? 0.66 : 0.63), size = Math.min(3.6 + r / 16.0, Math.TAU * reach / inner * 0.37), home = Math.min(4.2 + r / 26.0, Math.TAU * s.startRadius / Math.max(2, s.players) * 0.36);
		isle(0, 0, 0, heart, 9 + r / 8.0, 0.6);
		double[][] stops = new double[inner][];
		for (int i = 0; i < inner; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / inner, reach);
			stops[i] = new double[] {p[0], new int[] {2, -1, 1, -2, 3, 0}[(i + s.random.nextInt(2)) % 6], p[1], size};
			isle(p[0], (int) stops[i][1], p[1], size, 5.5 + r / 14.0, 0.8);
		}
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			isle(p[0], 0, p[1], home, 6 + r / 14.0, 0);
		}
		double[] middle = {0, 0, 0, heart};
		for (int i = 0; i < inner; i++) hop(stops[i], middle, true);
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double[] here = {p[0], 0, p[1], home};
			int nearest = (int) Math.floor((double) i / s.players * inner);
			hop(here, stops[nearest % inner], false);
			hop(here, stops[Math.floorMod(nearest - 1, inner)], false);
		}
		rocks();
		views(1.6);
		temple();
		for (int i = 0; i < s.players; i++) gate(i, home);
		for (int i = 0; i < inner; i++) special(i, stops[i]);
		beyond();
		plants();
		clouds();
		s.bottom = -20;
		s.glow(12, 4, 7);
	}

	/** From one island to the next: stone where it's old, rope where it isn't. */
	private void hop(double[] a, double[] b, boolean stone) {
		double far = Math.hypot(b[0] - a[0], b[2] - a[2]), dx = (b[0] - a[0]) / far, dz = (b[2] - a[2]) / far;
		double[] from = shore(a, dx, dz), to = shore(b, -dx, -dz);
		s.lane(a[0], a[2], b[0], b[2], 1.4);
		if (stone) arch(from[0], from[1], from[2], to[0], to[1], to[2], 1.4, 1.2, 2.6, (x, y, z) -> mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "stone_bricks", "andesite", "cracked_stone_bricks"), null);
		else hangingBridge(from[0], from[1], from[2], to[0], to[1], to[2], 1, Math.hypot(to[0] - from[0], to[2] - from[2]) * 0.05, "spruce", false);
		for (double[] end : new double[][] {from, to}) for (int side : new int[] {-1, 1}) {
			int x = (int) Math.round(end[0] - dz * side * 2.1), z = (int) Math.round(end[2] + dx * side * 2.1), y = s.floor(x, z);
			if (!s.solid(x, y - 1, z) || !s.empty(x, y, z)) continue;
			s.set(x, y, z, stone ? "mossy_stone_brick_wall" : "stripped_spruce_log");
			s.set(x, y + 1, z, stone ? "stone_brick_wall" : "spruce_fence");
			s.set(x, y + 2, z, "lantern");
		}
	}

	private double[] shore(double[] isle, double dx, double dz) {
		double d = 0;
		while (d < isle[3] * 1.4 && s.solid((int) Math.round(isle[0] + dx * (d + 0.6)), s.floor((int) Math.round(isle[0] + dx * (d + 0.6)), (int) Math.round(isle[2] + dz * (d + 0.6))) - 1, (int) Math.round(isle[2] + dz * (d + 0.6)))) d += 0.3;
		double x = isle[0] + dx * (d - 0.4), z = isle[2] + dz * (d - 0.4);
		return new double[] {x, s.floor((int) Math.round(x), (int) Math.round(z)), z};
	}

	/** Small rocks from start to start, for whoever dares. */
	private void rocks() {
		if (s.players < 2) return;
		for (int i = 0; i < s.players; i++) {
			double a0 = Math.TAU * i / s.players, a1 = Math.TAU * (i + 1) / s.players;
			int steps = (int) Math.round((a1 - a0) * s.startRadius / 3.7);
			if (steps > 40) continue;
			for (int k = 1; k < steps; k++) {
				double a = a0 + (a1 - a0) * k / steps;
				int x = (int) Math.round(Math.cos(a) * s.startRadius), z = (int) Math.round(Math.sin(a) * s.startRadius), up = (int) Math.round(Math.sin(k * 1.3) * 0.8);
				if (!s.empty(x, -1, z) || !s.empty(x, 0, z) || !s.empty(x, 1, z)) continue;
				s.around(x, z, -1, 1.2, (px, pz, d) -> {
					if (d > 0.5 && chance(0.4)) return;
					s.set(px, up - 1, pz, d < 0.5 || chance(0.6) ? "grass_block" : "mossy_cobblestone");
					s.set(px, up - 2, pz, chance(0.6) ? "stone" : "andesite");
					if (d < 0.5) {
						s.set(px, up - 3, pz, "stone");
						s.set(px, up - 4, pz, "andesite_wall");
					}
					s.floor(px, pz, up);
				});
				s.take(x, z, 2);
			}
		}
	}

	/** Round, open on all sides, and only half of its roof is still up there. */
	private void temple() {
		double w = r < 30 ? 3.6 : r < 50 ? 4.8 : 6;
		int tall = r < 30 ? 5 : 6;
		s.disc(w + 1.6, (x, z, d) -> {
			for (int y = 0; y < s.floor(x, z); y++) s.clear(x, y, z);
			s.open(x, z, 0);
			s.set(x, -1, z, d > w ? "smooth_quartz" : "calcite");
			if (d > w + 0.6) {
				s.set(x, 0, z, "smooth_quartz_slab");
				s.floor(x, z, 0);
				return;
			}
			double a = angle(x, z);
			s.set(x, 0, z, d < 1.2 ? "gold_block" : Math.abs(d - w * 0.62) < 0.55 ? "cyan_terracotta" : Math.floorMod((int) Math.floor(a / Math.TAU * 16 + 32), 2) == 0 ? "smooth_quartz" : "polished_diorite");
			s.floor(x, z, 1);
		});
		int columns = r < 30 ? 8 : 10;
		boolean[] whole = new boolean[columns];
		for (int i = 0; i < columns; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / columns, w + 0.1);
			whole[i] = i % 5 != 3;
			int up = whole[i] ? tall : 2;
			s.set(p[0], 1, p[1], "chiseled_quartz_block");
			s.column(p[0], 2, up, p[1], "quartz_pillar");
			s.set(p[0], up + 1, p[1], whole[i] ? "chiseled_quartz_block" : "quartz_slab");
		}
		s.ring(w - 0.6, w + 0.9, (x, z, d) -> {
			int i = Math.floorMod((int) Math.floor((angle(x, z) + Math.TAU) / Math.TAU * columns), columns);
			if (!whole[i]) return;
			s.set(x, tall + 2, z, d > w + 0.2 ? "smooth_quartz" : "calcite");
			if (d > w + 0.2) s.set(x, tall + 3, z, chance(0.8) ? "smooth_quartz_slab" : "moss_carpet");
		});
		dome(0, tall + 2.6, 0, w + 0.2, w * 0.86, 1.15, (x, y, z) -> s.cloud(x, y, z, 4.5, 167) > 0.24 && y > tall + 3 ? null : mix(x, y, z, "waxed_oxidized_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "waxed_oxidized_copper"));
		int top = (int) Math.round(tall + 2.6 + w * 0.86);
		if (s.solid(0, top, 0)) s.set(0, top + 1, 0, "gold_block");
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.PI / 2 * i, w * 0.5);
			for (int y = top; y > tall; y--) if (s.solid(p[0], y, p[1])) {
				s.set(p[0], y - 1, p[1], "iron_chain");
				s.set(p[0], y - 2, p[1], "lantern[hanging=true]");
				break;
			}
		}
		s.heart = 1;
		s.take(0, 0, w + 1.5);
		// Two springs, and old trees around it.
		int springs = r < 30 ? 2 : 3;
		for (int i = 0, made = 0; i < 40 && made < springs; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			int[] p = s.polar(a, heart * 0.95), q = s.polar(a, heart * 0.7);
			if (s.toLane(p[0], p[1]) < 1.6 || s.toLane(q[0], q[1]) < 1.2) continue;
			spring(0, 0, 0, heart, a);
			for (double d = heart * 0.4; d < heart * 1.2; d += 1) s.take(Math.cos(a) * d, Math.sin(a) * d, 1.4);
			made++;
		}
		int trees = r < 30 ? 2 : 4;
		for (int i = 0, made = 0; i < 200 && made < trees; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, heart * between(0.72, 0.86));
			if (!s.free(p[0], p[1], 1) || !s.solid(p[0], s.floor(p[0], p[1]) - 1, p[1])) continue;
			tree(p[0], s.floor(p[0], p[1]), p[1], "cherry", between(6.5, 9), between(3.6, 4.6), 0.5, 5, 3);
			s.take(p[0], p[1], 2);
			made++;
		}
	}

	/** An arch behind every start, with flowers on it. */
	private void gate(int i, double home) {
		int[] p = s.start(i);
		double a = Math.atan2(p[1], p[0]);
		int x = (int) Math.round(p[0] + Math.cos(a) * home * 0.62), z = (int) Math.round(p[1] + Math.sin(a) * home * 0.62), y = s.floor(x, z);
		if (!s.solid(x, y - 1, z)) return;
		Place g = new Place(x, y, z, lookIn(p[0], p[1]));
		for (int side : new int[] {-2, 2}) {
			g.column(side, -1, 3, 0, "stone_bricks");
			g.set(side, 0, 0, "chiseled_stone_bricks");
			g.set(side - Integer.signum(side), 3, 0, under("mossy_stone_brick", side > 0 ? "east" : "west"));
			g.set(side, 5, 0, "lantern");
			for (int up = 0; up < 3; up++) if (chance(0.6)) g.set(side + Integer.signum(side), up, 0, "cherry_leaves[persistent=true]");
		}
		for (int w = -2; w <= 2; w++) {
			g.set(w, 4, 0, Math.abs(w) == 2 ? "stone_bricks" : w == 0 ? "gold_block" : "mossy_stone_bricks");
			if (Math.abs(w) < 2) g.set(w, 5, 0, w == 0 ? "stone_brick_slab" : "moss_carpet");
		}
		int[] side = s.polar(a + 0.9, 1);
		int tx = (int) Math.round(p[0] + Math.cos(a + 1) * home * 0.72), tz = (int) Math.round(p[1] + Math.sin(a + 1) * home * 0.72);
		if (s.solid(tx, s.floor(tx, tz) - 1, tz) && s.toLane(tx, tz) > 0.5) tree(tx, s.floor(tx, tz), tz, i % 2 == 0 ? "birch" : "cherry", between(5, 7), between(2.6, 3.4), 0.6, 4, 0);
		if (home > 4) spring(p[0], 0, p[1], home, a - 1.1);
	}

	/** Every island on the way has its own story. */
	private void special(int i, double[] at) {
		double a = Math.atan2(at[2], at[0]);
		int x = (int) Math.round(at[0] + Math.cos(a) * at[3] * 0.36), z = (int) Math.round(at[2] + Math.sin(a) * at[3] * 0.36), y = s.floor(x, z);
		s.take(x, z, 2);
		switch (i % 6) {
			case 0 -> windmill(x, y, z);
			case 1 -> tree(x, y, z, "cherry", between(8, 10), between(4.4, 5.4), 0.46, 6, 4);
			case 2 -> {
				spring(at[0], (int) at[1], at[2], at[3], a);
				int[] q = {(int) Math.round(at[0] + Math.cos(a + 1.3) * at[3] * 0.6), (int) Math.round(at[2] + Math.sin(a + 1.3) * at[3] * 0.6)};
				if (s.solid(q[0], s.floor(q[0], q[1]) - 1, q[1])) tree(q[0], s.floor(q[0], q[1]), q[1], "birch", between(7, 9), between(3, 3.8), 0.6, 5, 3);
			}
			case 3 -> {
				// An arch that leads nowhere any more.
				Place p = new Place(x, y, z, lookIn(x, z));
				p.column(-2, -1, 5, 0, "mossy_stone_bricks");
				p.column(2, -1, 3, 0, "stone_bricks");
				p.set(-1, 5, 0, under("stone_brick", "west"));
				p.set(-2, 6, 0, "chiseled_stone_bricks");
				p.set(-1, 6, 0, "mossy_stone_brick_slab");
				p.set(2, 4, 0, "stone_brick_slab");
				p.set(1, 0, 1, "cracked_stone_bricks");
				p.set(3, 0, 1, "stone_brick_slab");
				boulder(x + 2, y, z - 2, 1.5, 1.4, (b, c, d) -> mix(b, c, d, "mossy_cobblestone", "stone", "andesite"));
			}
			case 4 -> {
				balloon(x, y, z, new String[][] {{"red", "white"}, {"orange", "yellow"}, {"magenta", "pink"}}[i / 6 % 3], true);
				goods((int) at[0], (int) at[1], (int) at[2], 4);
			}
			default -> {
				// A crystal that keeps all of this in the air, they say.
				for (int k = 0; k < 6; k++) {
					double b = Math.TAU * k / 6;
					s.set((int) Math.round(x + Math.cos(b) * 2), y, (int) Math.round(z + Math.sin(b) * 2), k % 2 == 0 ? "calcite" : "amethyst_block");
				}
				limb(new double[][] {{x, y + 2, z}, {x, y + 4.4, z}}, 0.9, 1.5, "amethyst_block");
				limb(new double[][] {{x, y + 4.8, z}, {x, y + 7.4, z}}, 1.4, 0.3, "amethyst_block");
				s.set(x, y + 1, z, "amethyst_cluster[facing=down]");
				s.light(x + 2, y + 4, z, 12);
			}
		}
	}

	private void windmill(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z));
		int tall = 8;
		tower(x, z, 2.7, 2.7, y - 2, y - 1, (a, b, c) -> "stone_bricks");
		for (int up = 0; up < tall; up++) {
			double w = 2.7 - up * 0.1;
			int fy = up;
			tube(x, z, w, 1.1, y + up, y + up, (a, b, c) -> fy < 2 ? mix(a, b, c, "cobblestone", "stone_bricks", "mossy_cobblestone") : fy == 5 ? "stripped_oak_wood" : mix(a, b, c, "white_terracotta", "calcite", "white_terracotta"));
		}
		p.open(0, 0, 1, 0, 1, 3);
		p.set(0, 0, 0, "hay_block");
		p.set(0, 2, 3, "lantern[hanging=true]");
		for (int side : new int[] {-1, 1}) p.set(side * 2, 3, 0, "glass_pane");
		spire(x, y + tall, z, 3, 5, (a, b, c) -> "dark_oak_planks", null);
		// Four sails, a little turned.
		int hub = tall - 1;
		p.set(0, hub, 3, "stripped_oak_log[axis=z]");
		p.set(0, hub, 4, "stripped_dark_oak_log[axis=z]");
		for (int k = 0; k < 4; k++) {
			int dx = new int[] {1, 0, -1, 0}[k], dy = new int[] {0, 1, 0, -1}[k];
			for (int out = 1; out <= 5; out++) {
				p.set(dx * out, hub + dy * out, 4, dx != 0 ? "stripped_spruce_log[axis=x]" : "stripped_spruce_log");
				if (out > 1) p.set(dx * out - dy, hub + dy * out + dx, 4, "white_wool");
			}
		}
	}

	/** A balloon with stripes. One that's tied up has a rope. */
	private void balloon(int x, int y, int z, String[] colors, boolean tied) {
		int up = y + (tied ? 5 : 0);
		double w = tied ? 3.2 : 3.8, cy = up + 6;
		shape(x - w - 1, cy - w - 2, z - w - 1, x + w + 1, cy + w + 1, z + w + 1, (a, b, c) -> {
			double v = (b - cy) / (b > cy ? w : w * 1.35), wide = w * Math.sqrt(Math.max(0, 1 - v * v));
			double d = Math.hypot(a - x, c - z);
			return d <= wide && (d > wide - 1.25 || Math.abs(v) > 0.8) && b > cy - w * 1.25 ? 1 : 0;
		}, (a, b, c) -> Math.abs(b - cy) < 0.6 ? "yellow_wool" : colors[Math.floorMod((int) Math.floor((Math.atan2(c - z, a - x) + Math.PI) / Math.TAU * 8), 2)] + "_wool");
		s.box(x - 1, up - 1, z - 1, x + 1, up - 1, z + 1, "spruce_planks");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (a != 0 || c != 0) s.set(x + a, up, z + c, a != 0 && c != 0 ? "stripped_spruce_log" : "spruce_trapdoor[facing=" + facing(a, c) + ",open=true]");
		for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) s.set(x + a, up + 1, z + c, "spruce_fence");
		s.set(x, up, z, "campfire");
		if (tied) {
			s.set(x, up - 2, z, "iron_chain");
			for (int b = y + 1; b < up - 1; b++) s.set(x, b, z, "iron_chain");
			s.set(x, y, z, "stripped_spruce_log");
		}
	}

	/** More islands that nobody can reach, balloons, and a ship that found out how to fly. */
	private void beyond() {
		int more = r < 30 ? 5 : r < 50 ? 7 : 11;
		double turn = s.random.nextDouble();
		for (int i = 0; i < more; i++) {
			double a = Math.TAU * (i + turn + between(-0.15, 0.15)) / more;
			int[] p = s.polar(a, r + between(7.5, 9.5));
			int y = i % 2 == 0 ? 4 + s.random.nextInt(6) : -5 - s.random.nextInt(4);
			double size = between(3, 4.4);
			if (i == 1 && r > 30) {
				boolean along = Math.abs(p[0]) > Math.abs(p[1]);
				new Ship(this, new Place(p[0], 5, p[1], along ? 0 : 1), new Ship.Look("oak", "spruce", "dark_oak", "oak", "spruce", "white", "light_blue", "light_blue"), 7, 2, 2, false).draw();
				continue;
			}
			if (i % 3 == 2) {
				balloon(p[0], between(0, 1) < 0.5 ? 1 : 7, p[1], new String[][] {{"red", "white"}, {"yellow", "orange"}, {"light_blue", "white"}, {"lime", "yellow"}, {"magenta", "pink"}}[i % 5], false);
				continue;
			}
			isle(p[0], y, p[1], size, 5, 1);
			tree(p[0], s.floor(p[0], p[1]), p[1], s.pick("cherry", "birch", "oak"), between(5, 8), between(2.8, 4), 0.55, 4, 2);
			spring(p[0], y, p[1], size, a + between(-1, 1));
		}
	}

	private void plants() {
		s.spread(20, 0.8, 0, r + 2, (x, y, z) -> {
			if (chance(0.5)) shrub(x, y, z, between(0.9, 1.4), "azalea", "flowering_azalea", "cherry");
			else boulder(x, y, z, 1, 0.9, (a, b, c) -> mix(a, b, c, "stone", "mossy_cobblestone", "andesite"));
		});
		bloom(0.6, 0.65, -1, r + 12, "pink_petals[flower_amount=4]", "cornflower", "oxeye_daisy", "poppy", "allium", "dandelion", "pink_tulip");
	}

	/** So far below that whoever touches them has already lost. */
	private void clouds() {
		for (int i = 0; i < r / 2; i++) {
			double a = s.random.nextDouble() * Math.TAU, d = Math.sqrt(s.random.nextDouble()) * (r + 6), cx = Math.cos(a) * d, cz = Math.sin(a) * d, cy = -17 - s.random.nextInt(2);
			for (int k = 0; k < 3; k++) {
				double w = between(3, 6), l = between(2.4, 4), px = cx + between(-4, 4), pz = cz + between(-3, 3);
				shape(px - w, cy - 1, pz - l, px + w, cy + 2, pz + l, (x, y, z) -> Math.hypot(x, z) > r + 13 || !s.empty((int) x, (int) y, (int) z) ? 0 : 1 - Math.pow((x - px) / w, 2) - Math.pow((z - pz) / l, 2) - Math.pow((y - cy) / 2, 2), (x, y, z) -> "white_stained_glass");
			}
		}
	}
}
