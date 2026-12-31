package dev.matchpoint;

/**
 * An old town inside its wall: a square with the market hall on one side and the church on the other, crooked streets
 * out to four gates, and a canal with a stone bridge. Houses stand wherever a street leaves room for one.
 */
final class TownMap extends Site {
	private static final Tones BRICK = Tones.of("bricks", "bricks", "bricks"), WOOD = Tones.of("dark_oak_planks", "spruce_planks", "spruce_planks"), SLATE = Tones.of("deepslate_tiles", "deepslate_tiles", "deepslate_bricks");
	private static final String POST = "stripped_dark_oak_wood", BEAM = "stripped_dark_oak_log", TRIM = "dark_oak_planks";
	private static final int FREE = 0, STREET = 1, BUILT = 2, WATER = 3;
	private final Houses houses;
	private final Mason mason;
	private final boolean small;
	/** The town may be turned, so that nobody starts inside the church. */
	private final Mason.Plot town;
	/** Half of the square, across and along. */
	private final int sx, sz;
	private final double wall;
	/** What each spot is used for. */
	private final int[][] plan;
	private final java.util.List<double[][]> streets = new java.util.ArrayList<>();
	private double[][] canal;
	private int built;

	TownMap(Sketch s) {
		super(s);
		houses = new Houses(s);
		mason = new Mason(s);
		small = r < 30;
		wall = r + 3;
		sx = small ? 9 : (int) Math.round(13 * m);
		sz = small ? 9 : (int) Math.round(11 * m);
		int best = 0;
		double most = -1;
		for (int t = 0; t < 4; t++) {
			Mason.Plot p = new Mason.Plot(s, 0, 0, 0, t);
			double room = 9;
			for (int v = 0; v < 16; v += 3) for (int u : new int[] {-6, 6}) room = Math.min(room, s.toStart(p.wx(-sx - v, -sz / 2 + u), p.wz(-sx - v, -sz / 2 + u)));
			for (int u = -10; u <= 10; u += 5) room = Math.min(room, s.toStart(p.wx(u, sz + 13), p.wz(u, sz + 13)));
			if (room > most + 0.01) {
				most = room;
				best = t;
			}
		}
		town = new Mason.Plot(s, 0, 0, 0, best);
		plan = new int[2 * (r + 16) + 1][2 * (r + 16) + 1];
	}

	private int plan(int u, int v) {
		int n = r + 16;
		return Math.abs(u) > n || Math.abs(v) > n ? BUILT : plan[u + n][v + n];
	}

	private void plan(int u, int v, int what) {
		int n = r + 16;
		if (Math.abs(u) <= n && Math.abs(v) <= n) plan[u + n][v + n] = what;
	}

	private Forms.Flat line(double half, double[][] through) {
		return way(half, through);
	}

	private Houses.Style style(int i) {
		Houses.Style st = new Houses.Style();
		st.wall = new String[] {"calcite", "smooth_sandstone", "white_terracotta", "calcite", "white_terracotta", "smooth_sandstone", "calcite"}[Math.floorMod(i, 7)];
		st.roof = i % 5 == 3 || i % 5 == 1 ? WOOD : i % 5 == 4 ? SLATE : BRICK;
		st.trim = TRIM;
		st.jut = 1;
		st.pitch = 1.2 + i * 7 % 4 * 0.1;
		st.shutter = i % 3 == 0 ? "spruce" : null;
		return st;
	}

	@Override
	void draw() {
		s.bottom = -5;
		land(r + 13, (x, z) -> far(x, z) < wall + 2 ? 0 : Math.max(0, 1.5 + s.noise(x, z, 10, 90) * 2.5) * Sketch.smooth(far(x, z), wall + 2, wall + 5), (x, y, z) -> "grass_block", (x, y, z) -> y > -2 ? "dirt" : "stone");
		coast(r + 8, r + 13, "stone");
		map();
		pave();
		if (!small) {
			water();
			church(new Mason.Plot(s, town.wx(-sx - 2, -sz / 2), 0, town.wz(-sx - 2, -sz / 2), town.turn + 3));
		}
		hall(small ? new Mason.Plot(s, 0, 0, 0, town.turn) : new Mason.Plot(s, town.wx(0, sz + 7), 0, town.wz(0, sz + 7), town.turn));
		rows();
		square();
		ring();
		yards();
	}

	// The plan

	/** Decides where everything goes before anything is built. */
	private void map() {
		double e = r + 1, q = r / 40.0;
		if (small) {
			streets.add(new double[][] {{0, sz}, {1, r * 0.7}, {0, e}});
			streets.add(new double[][] {{0, -sz}, {-1, -r * 0.7}, {0, -e}});
			streets.add(new double[][] {{sx, 0}, {r * 0.7, -1}, {e, 0}});
			streets.add(new double[][] {{-sx, 0}, {-r * 0.7, 1}, {-e, 0}});
		} else {
			canal = new double[][] {{25 * q, 52 * q}, {23 * q, 33 * q}, {sx + 6.5, sz + 4}, {sx + 5, 0}, {sx + 7, -sz - 5}, {20 * q, -32 * q}, {25 * q, -52 * q}};
			streets.add(new double[][] {{-sx + 2, sz - 2}, {-sx + 0.5, sz + 9}, {-9 * q, 30 * q}, {-7 * q, e}});
			streets.add(new double[][] {{3, -sz}, {-1, -sz - 8}, {2 * q, -30 * q}, {0, -e}});
			streets.add(new double[][] {{sx, 1}, {sx + 6, 1}, {sx + 13, 0}, {31 * q, 3 * q}, {e, 1}});
			streets.add(new double[][] {{-sx, sz * 0.45}, {-sx - 9, sz * 0.6}, {-30 * q, 3 * q}, {-e, 5 * q}});
			// Along the far side of the canal.
			if (r > 50) streets.add(new double[][] {{30 * q, 28 * q}, {sx + 14, sz + 5}, {sx + 12.5, 0}, {sx + 14.5, -sz - 4}, {28 * q, -28 * q}});
			// Around everything, where people start.
			double[][] round = new double[33][];
			for (int i = 0; i < round.length; i++) {
				double a = Math.TAU * i / 32, d = s.startRadius + Math.sin(a * 3 + 1) * 1.2;
				round[i] = new double[] {Math.cos(a) * d, Math.sin(a) * d};
			}
			streets.add(round);
			if (r > 50) {
				round = new double[33][];
				for (int i = 0; i < round.length; i++) {
					double a = Math.TAU * i / 32, d = Forms.mix(sx + 13, s.startRadius, 0.42) + Math.sin(a * 2) * 2;
					round[i] = new double[] {Math.cos(a) * d, Math.sin(a) * d};
				}
				streets.add(round);
			}
		}
		Forms.Flat[] ways = streets.stream().map(l -> line(small ? 1.8 : l.length > 30 ? 1.4 : 2, l)).toArray(Forms.Flat[]::new);
		Forms.Flat wet = canal == null ? null : line(2.7, canal);
		int n = r + 4;
		for (int u = -n; u <= n; u++) for (int v = -n; v <= n; v++) {
			if (far(u, v) > n) continue;
			int x = town.wx(u, v), z = town.wz(u, v);
			double soft = s.noise(x, z, 5, 91) * 0.5;
			if (wet != null && wet.at(u, v) + soft * 0.4 < 0 && s.toStart(x, z) > 2.6) {
				plan(u, v, WATER);
				continue;
			}
			boolean street = Math.abs(u) <= sx && Math.abs(v) <= sz && far(Math.max(0, Math.abs(u) - sx + 5), Math.max(0, Math.abs(v) - sz + 5)) < 5.5 || wet != null && wet.at(u, v) < 1.6;
			for (Forms.Flat w : ways) street |= w.at(u, v) + soft < 0;
			if (street || s.toStart(x, z) < 3) plan(u, v, STREET);
			if (far(u, v) > r + 0.6) plan(u, v, BUILT);
		}
		if (small) return;
		for (int u = -10; u <= 10; u++) for (int v = sz + 1; v <= sz + 13; v++) plan(u, v, BUILT);
		for (int u = -sx - 21; u <= -sx - 2; u++) for (int v = -sz / 2 - 6; v <= -sz / 2 + 6; v++) if (Math.abs(v + sz / 2) < 6 || u > -sx - 9) plan(u, v, BUILT);
	}

	private void pave() {
		int n = r + 2;
		for (int u = -n; u <= n; u++) for (int v = -n; v <= n; v++) {
			int here = plan(u, v), x = town.wx(u, v), z = town.wz(u, v);
			if (far(u, v) > r + 2 || here != STREET && !(here == BUILT && far(u, v) < r)) continue;
			boolean yard = Math.abs(u) <= sx && Math.abs(v) <= sz, gutter = false;
			for (int[] d : SIDES) gutter |= plan(u + d[0], v + d[1]) == FREE;
			double soft = s.noise(x, z, 5, 92), fine = s.noise(x, z, 2.5, 95);
			s.set(x, -1, z, gutter ? fine > 0.3 ? "mossy_cobblestone" : "cobblestone" : yard ? soft > 0.45 ? "cobblestone" : soft > -0.2 ? "stone_bricks" : "andesite" : soft > 0.35 ? "gravel" : fine > 0.3 ? "andesite" : "cobblestone");
		}
	}

	/** A star of light and dark stone where the four streets meet, a fountain, a tree with a bench around it, and the market. */
	private void square() {
		int size = small ? 0 : 5;
		if (small) {
			stall(new Mason.Plot(s, town.wx(-7, 6), 0, town.wz(-7, 6), town.turn + 3), "red_wool");
			stall(new Mason.Plot(s, town.wx(7, -6), 0, town.wz(7, -6), town.turn + 1), "red_wool");
			return;
		}
		s.disc(size + 1.3, (x, z, d) -> {
			double a = Math.atan2(z, x), ray = 1 - Math.abs(Math.IEEEremainder(a, Math.TAU / 8)) / (Math.PI / 8), tip = Math.abs(Math.IEEEremainder(a, Math.TAU / 4)) < Math.PI / 8 ? 1 : 0.68;
			s.set(x, -1, z, d > size + 0.4 ? "polished_andesite" : d < 1.2 ? "chiseled_stone_bricks" : d < size * tip * (0.35 + 0.65 * ray) ? "calcite" : "polished_deepslate");
		});
		s.heart = 0;
		int fx = town.wx(-sx + 5, -sz + 5), fz = town.wz(-sx + 5, -sz + 5);
		sculpt.make(Forms.both(Forms.drum(fx, -1, fz, 0.5, 3.4, 3.4), (x, y, z) -> Math.max(0.2 - y, 0) * 0), fx - 5, 0, fz - 5, fx + 5, 1, fz + 5, (x, y, z, up, in) -> "stone_bricks", true, false);
		s.around(fx, fz, -1, 2.6, (x, z, d) -> {
			s.set(x, 0, z, "water");
			s.set(x, -1, z, "polished_andesite");
		});
		s.column(fx, 0, 2, fz, "chiseled_stone_bricks");
		for (int[] d : SIDES) s.set(fx + d[0], 2, fz + d[1], "stone_brick_stairs[facing=" + facing(-d[0], -d[1]) + ",half=top]");
		s.set(fx, 3, fz, "stone_brick_wall");
		s.set(fx, 4, fz, "lantern");
		int tx = town.wx(sx - 4, -sz + 4), tz = town.wz(sx - 4, -sz + 4);
		s.around(tx, tz, -1, 2.7, (x, z, d) -> {
			s.set(x, 0, z, d > 1.6 ? "stone_bricks" : "grass_block");
			s.floor(x, z, 1);
		});
		for (int[] d : SIDES) for (int w = -1; w <= 1; w++) s.set(tx + d[0] * 3 + (d[0] == 0 ? w : 0), 0, tz + d[1] * 3 + (d[1] == 0 ? w : 0), "spruce_stairs[facing=" + facing(-d[0], -d[1]) + "]");
		trees.oak(tx, 1, tz, 0.95 * Math.min(1.1, m), "oak_wood", "dark_oak", "oak", "oak");
		// The market, in front of the hall.
		int[][] at = {{-9, sz - 3, 0}, {8, sz - 4, 1}, {sx - 3, 3, 1}, {-sx + 3, 3, 3}};
		for (int i = 0; i < at.length; i++) stall(new Mason.Plot(s, town.wx(at[i][0], at[i][1]), 0, town.wz(at[i][0], at[i][1]), town.turn + at[i][2]), i % 2 == 0 ? "red_wool" : "yellow_wool");
	}

	private void stall(Mason.Plot p, String cloth) {
		for (int u = -2; u <= 2; u++) for (int v = -1; v <= 2; v++) if (s.toStart(p.wx(u, v), p.wz(u, v)) < 2.4 || !s.empty(p.wx(u, v), 1, p.wz(u, v))) return;
		for (int u : new int[] {-2, 2}) {
			for (int h = 0; h < 2; h++) p.set(u, h, 0, "dark_oak_fence");
			for (int h = 0; h < 3; h++) p.set(u, h, 2, "dark_oak_fence");
		}
		String wool = cloth, other = "white_wool";
		for (int u = -2; u <= 2; u++) {
			p.set(u, 2, -1, (u & 1) == 0 ? wool : other);
			p.set(u, 2, 0, (u & 1) == 0 ? wool : other);
			p.set(u, 3, 1, (u & 1) == 0 ? wool : other);
			p.set(u, 3, 2, (u & 1) == 0 ? wool : other);
			if (Math.abs(u) < 2) p.set(u, 0, 0, u == 0 ? "barrel[facing=up]" : "spruce_slab[type=top]");
		}
		p.set(1, 1, 0, "potted_poppy");
		p.set(-1, 0, 2, "hay_block");
	}

	// The canal

	private void water() {
		int n = r + 15;
		Forms.Flat wet = line(2.7, canal);
		for (int u = -n; u <= n; u++) for (int v = -n; v <= n; v++) {
			int x = town.wx(u, v), z = town.wz(u, v);
			if (!s.solid(x, s.floor(x, z) - 1, z)) continue;
			boolean in = far(u, v) <= r + 0.6 ? plan(u, v) == WATER : wet.at(u, v) < 0;
			if (in) {
				s.open(x, z, -3);
				s.set(x, -4, z, "stone");
				s.set(x, -3, z, "gravel");
				s.set(x, -2, z, "water");
				s.set(x, -1, z, "water");
				s.floor(x, z, 0);
				continue;
			}
			boolean bank = false;
			for (int[] d : SIDES) bank |= far(u + d[0], v + d[1]) <= r + 0.6 ? plan(u + d[0], v + d[1]) == WATER : wet.at(u + d[0], v + d[1]) < 0;
			if (!bank) continue;
			for (int y = -4; y < 0; y++) s.set(x, y, z, y == -1 ? "polished_andesite" : s.noise(x + z, y, 3, 96) > 0.2 ? "mossy_stone_bricks" : "stone_bricks");
			if (far(u, v) >= r || s.toStart(x, z) < 2.5 || plan(u, v) == BUILT) continue;
			// A low railing with gaps in it, and flowers on the edge where there's none.
			double open = Math.floorMod(v, 11) < 4 ? -0.3 : s.noise(u, v, 6, 98);
			if (Math.floorMod(v, 4) == 1 && open > -0.2) s.set(x, 0, z, "stone_brick_wall");
			else if (open > -0.2 && plan(u, v) != STREET) s.set(x, 0, z, "iron_bars");
			else if (open < -0.25 && plan(u, v) == FREE) {
				s.set(x, -1, z, "moss_block");
				// Reeds in some places, flowers in others.
				if (s.noise(u, v, 4, 99) > 0.1) s.column(x, 0, 1 + s.random.nextInt(2), z, "sugar_cane");
				else s.set(x, 0, z, s.random.nextInt(2) == 0 ? "pink_tulip" : "short_grass");
			}
		}
		double[] a = {town.wx(sx + 1, 1), town.wz(sx + 1, 1)}, b = {town.wx(sx + 10, 1), town.wz(sx + 10, 1)};
		vault(a[0], 0, a[1], b[0], 0, b[1], 2.2, 1.6, "stone_bricks", Tones.of("cobblestone", "stone_bricks", "stone_bricks"), "stone_bricks");
		ivy(town.wx(sx + 5, 1), town.wz(sx + 5, 1), 7, 0, 4, 0.62, "oak", "azalea");
		// Two more made of wood.
		for (double t : new double[] {21 * r / 40.0, -22 * r / 40.0}) {
			double best = 99, at = 0;
			for (double u = sx - 4; u < r; u += 0.5) if (Math.abs(wet.at(u, t) + 2.7) < best) {
				best = Math.abs(wet.at(u, t) + 2.7);
				at = u;
			}
			span(town.wx((int) Math.round(at - 5), (int) t), 0, town.wz((int) Math.round(at - 5), (int) t), town.wx((int) Math.round(at + 5), (int) t), 0, town.wz((int) Math.round(at + 5), (int) t), 1.5, -1, "spruce_planks", TRIM);
		}
		// Someone's boat.
		int bu = sx + 5, bv = -7;
		Mason.Plot p = new Mason.Plot(s, town.wx(bu, bv), 0, town.wz(bu, bv), town.turn);
		for (int v = 0; v < 5; v++) for (int u = -1; u <= 1; u++) {
			if (plan(bu + u, bv + v) != WATER || (v == 0 || v == 4) && u != 0) continue;
			p.set(u, -1, v, "spruce_planks");
			if (u != 0 || v == 0 || v == 4) p.set(u, 0, v, u == 0 ? "spruce_stairs[facing=" + (v == 0 ? "south" : "north") + "]" : "spruce_slab");
		}
	}

	// Buildings

	/** Goes along every street and puts a house wherever there's room for one, wall to wall where it can. */
	private void rows() {
		// The square first, then the streets.
		java.util.List<double[]> spots = new java.util.ArrayList<>();
		for (int u = -sx - 6; u <= sx + 6; u++) spots.add(new double[] {u, -sz, 2});
		for (int v = -sz - 4; v <= sz + 4; v++) {
			spots.add(new double[] {-sx, v, 3});
			if (small) spots.add(new double[] {sx, v, 1});
		}
		if (small) for (int u = -sx - 4; u <= sx + 4; u++) spots.add(new double[] {u, sz, 0});
		java.util.List<double[][]> lines = new java.util.ArrayList<>(streets);
		if (canal != null) lines.add(canal);
		for (double[][] line : lines) {
			double[][] p = new double[line.length][];
			for (int i = 0; i < p.length; i++) p[i] = new double[] {line[i][0], 0, line[i][1], 0};
			double[][] c = Forms.curve(p, 24);
			double last = 0;
			for (int i = 1; i < c.length; i++) {
				last += far(c[i][0] - c[i - 1][0], c[i][2] - c[i - 1][2]);
				if (last < 0.9) continue;
				last = 0;
				boolean across = Math.abs(c[i][0] - c[i - 1][0]) > Math.abs(c[i][2] - c[i - 1][2]);
				spots.add(new double[] {c[i][0], c[i][2], across ? 0 : 3});
				spots.add(new double[] {c[i][0], c[i][2], across ? 2 : 1});
			}
		}
		for (double[] at : spots) {
			int turn = (int) at[2];
			// Which way is away from the street.
			int du = turn == 1 ? 1 : turn == 3 ? -1 : 0, dv = turn == 0 ? 1 : turn == 2 ? -1 : 0;
			int[][] sizes = {{built * 5 % 4 == 1 ? 4 : 3, small ? 6 : built * 3 % 5 < 2 ? 8 : 6}, {3, 6}, {3, 4}};
			found:
			for (int[] size : sizes) for (int off = 1; off < 7; off++) {
				int u = (int) Math.round(at[0]) + du * off, v = (int) Math.round(at[1]) + dv * off;
				if (!fits(u, v, turn, size[0], size[1])) continue;
				house(u, v, turn, size[0], size[1]);
				break found;
			}
		}
	}

	private boolean fits(int u, int v, int turn, int half, int deep) {
		Mason.Plot here = new Mason.Plot(s, u, 0, 0, turn);
		for (int a = -half - 1; a <= half + 1; a++) for (int b = -1; b <= deep + 1; b++) {
			// A plot in the plan: its v runs the other way than the world's z.
			int pu = u + (turn == 0 ? a : turn == 1 ? b : turn == 2 ? -a : -b), pv = v + (turn == 0 ? b : turn == 1 ? -a : turn == 2 ? -b : a), what = plan(pu, pv);
			boolean in = Math.abs(a) <= half && b >= 0 && b <= deep;
			if (in ? what != FREE : what == BUILT || what == WATER) return false;
			if (in && (far(pu, pv) > r - 1 || s.toStart(town.wx(pu, pv), town.wz(pu, pv)) < 3.4)) return false;
		}
		return true;
	}

	private void house(int u, int v, int turn, int half, int deep) {
		Mason.Plot p = new Mason.Plot(s, town.wx(u, v), 0, town.wz(u, v), town.turn + turn);
		int n = built++, floors = small ? 2 : n * 7 % 5 == 0 ? 3 : n % 6 == 4 ? 1 : 2;
		boolean gable = n * 3 % 4 != 1;
		Houses.Style st = style(n);
		houses.build(p, half, deep, floors, gable, st);
		// A door in the back too.
		for (int y = 0; y < 2; y++) p.clear(-2, y, deep);
		p.set(-2, -1, deep, "stone_bricks");
		if (floors > 1 && n % 3 != 1) houses.chimney(p, half - 1, 2, floors * Houses.FLOOR, floors * Houses.FLOOR + (gable ? 4 : 6), "bricks");
		if (floors > 1) p.set(n % 2 == 0 ? 2 : -2, 2, -1, "lantern[hanging=true]");
		int side = n % 2 == 0 ? -1 : 1;
		if (n % 3 == 0) p.add(side * (half - 1), 0, -1, "barrel[facing=up]");
		else if (n % 3 == 1) p.add(side * (half - 1), 0, -1, "potted_oxeye_daisy");
		for (int a = -half - 1; a <= half + 1; a++) for (int b = 0; b <= deep; b++) {
			int pu = u + (turn == 0 ? a : turn == 1 ? b : turn == 2 ? -a : -b), pv = v + (turn == 0 ? b : turn == 1 ? -a : turn == 2 ? -b : a);
			if (Math.abs(a) <= half || plan(pu, pv) == FREE) plan(pu, pv, BUILT);
		}
	}

	/** The hall stands on posts, so the market goes on under it when it rains. Its front looks at the square. */
	private void hall(Mason.Plot p) {
		int hu = small ? 4 : 8, hv = small ? 3 : 5, low = small ? 4 : 6, eaves = low + 5;
		for (int u = -hu; u <= hu; u++) for (int v = -hv; v <= hv; v++) {
			int au = Math.abs(u), av = Math.abs(v);
			p.set(u, -1, v, au == hu || av == hv ? "polished_andesite" : (u + v & 1) == 0 ? "stone_bricks" : "andesite");
			boolean post = (au == hu || au == (small ? 9 : 3)) && (av == hv || av == 0 && small);
			if (post) for (int h = 0; h < low; h++) p.set(u, h, v, h == 0 ? "chiseled_stone_bricks" : POST);
			boolean along = av == hv || av == 0, across = au == hu || au == (small ? 9 : 3);
			if (!post && (along || across)) p.set(u, low - 1, v, BEAM + "[axis=" + (along ? "x" : "z") + "]");
		}
		// Braces from the posts to the beams.
		for (int u : small ? new int[] {-hu, hu} : new int[] {-hu, -3, 3, hu}) for (int v : small ? new int[] {-hv, 0, hv} : new int[] {-hv, hv}) for (int sgn : new int[] {-1, 1}) {
			if (Math.abs(u + sgn) < hu) p.add(u + sgn, low - 2, v, "dark_oak_stairs[facing=" + (sgn > 0 ? "west" : "east") + ",half=top]");
			if (Math.abs(v + sgn) < hv) p.add(u, low - 2, v + sgn, "dark_oak_stairs[facing=" + (sgn > 0 ? "south" : "north") + ",half=top]");
		}
		int fu = hu + 1, fv = hv + 1;
		for (int u = -fu; u <= fu; u++) for (int v = -fv; v <= fv; v++) {
			int au = Math.abs(u), av = Math.abs(v);
			boolean side = au == fu, end = av == fv, corner = side && end;
			if (!side && !end) {
				p.set(u, low, v, "spruce_planks");
				p.set(u, eaves - 1, v, "spruce_planks");
				for (int h = low + 1; h < eaves - 1; h++) p.clear(u, h, v);
				continue;
			}
			p.set(u, low, v, corner ? POST : BEAM + "[axis=" + (end ? "x" : "z") + "]");
			int at = end ? au : av, len = end ? fu : fv;
			boolean post = corner || end && (at == 3 || at == 6 && !small) || side && at == 3, win = !post && (end ? at <= 1 || at == 4 || at == 5 || at == 7 && fu > 8 : at <= 1);
			for (int h = low + 1; h < eaves; h++) p.set(u, h, v, h == eaves - 1 && !corner ? BEAM + "[axis=" + (end ? "x" : "z") + "]" : post ? POST : win && h > low + 1 ? "glass_pane" : "calcite");
			if (end && !corner && Math.floorMod(u, 2) == 0) p.add(u, low - 1, v, "dark_oak_stairs[facing=" + (v < 0 ? "north" : "south") + ",half=top]");
		}
		// Up from below, at the back.
		for (int i = 0; i <= low; i++) for (int v = hv - 2; v < hv; v++) {
			int u = -hu + 1 + i;
			p.set(u, low - i, v, "dark_oak_stairs[facing=west]");
			if (low - i > 0) p.set(u, low - i - 1, v, "dark_oak_stairs[facing=east,half=top]");
			for (int h = low - i + 1; h < low - i + 4; h++) if (h != eaves - 1) p.clear(u, h, v);
			for (int h = low - i + 1; h <= low; h++) p.clear(u, h, v);
		}
		double rise = (fv + 1.5) * (small ? 1.3 : 1.4);
		mason.gableEnds(p, -fu, -fv, fu, fv, eaves, rise, 1, Mason.SWEPT, "calcite", POST);
		mason.gable(p, -fu, -fv, fu, fv, eaves, rise, 1, 1, Mason.SWEPT, BRICK, TRIM);
		// A gable over the middle, on both sides.
		int half = small ? 2 : 3;
		for (int back = 0; back < 2; back++) {
			Mason.Plot f = new Mason.Plot(s, p.wx(0, back == 0 ? -fv : fv), p.y, p.wz(0, back == 0 ? -fv : fv), p.turn + back * 2), q = new Mason.Plot(s, f.wx(-half, 0), p.y, f.wz(-half, 0), f.turn + 1);
			double up = (half + 1.5) * 1.6;
			mason.gableEnds(q, -3, 0, 0, half * 2, eaves, up, 1, Mason.SWEPT, "calcite", POST);
			mason.gable(q, -fv, 0, 0, half * 2, eaves, up, 1, 1, Mason.SWEPT, BRICK, TRIM);
			for (int u = -1; u <= 1; u++) for (int h = eaves + 1; h < eaves + 3; h++) f.set(u, h, 0, u == 0 ? POST : "glass_pane");
		}
		clock(p, eaves, rise);
		for (int u : small ? new int[] {0} : new int[] {-5, 0, 5}) for (int v : small ? new int[] {-2} : new int[] {-2, 2}) {
			s.set(p.wx(u, v), low - 1, p.wz(u, v), "lantern[hanging=true]");
			s.light(p.wx(u, v), 1, p.wz(u, v), 13);
		}
		s.light(p.x, 2, p.z, 13);
		for (int u : small ? new int[] {0} : new int[] {-5, 0, 5}) s.light(p.wx(u, 0), low + 2, p.wz(u, 0), 13);
		if (small) s.heart = 0;
	}

	/** The spire in the middle of the roof, with a big clock on two sides. */
	private void clock(Mason.Plot p, int eaves, double rise) {
		int half = small ? 1 : 2, from = (int) (eaves + rise * 0.55), to = (int) (eaves + rise + (small ? 3 : 5));
		for (int u = -half; u <= half; u++) for (int v = -half; v <= half; v++) for (int h = from; h <= to; h++) p.set(u, h, v, Math.abs(u) == half && Math.abs(v) == half || h == to ? POST : "calcite");
		if (!small) for (int t = 0; t < 4; t++) {
			Mason.Plot f = new Mason.Plot(s, p.x, p.y, p.z, p.turn + t);
			if (t % 2 == 1) {
				for (int a = -1; a <= 1; a++) for (int b = 0; b < 3; b++) f.set(a, to - 4 + b, -half, a == 0 ? "black_concrete" : b == 1 ? TRIM : "calcite");
				continue;
			}
			// Round and wider than the tower, white in a dark rim, and it's three o'clock.
			for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
				double d = Math.sqrt(a * a + b * b);
				if (d > 2.4) continue;
				f.set(a, to - 3 + b, -half - 1, d > 1.9 ? TRIM : a == 0 && b >= 0 || b == 0 && a == 1 ? "black_concrete" : "smooth_quartz");
			}
		}
		mason.cone(p.x, to + 0.6, p.z, half + 1.6, small ? 6 : 9, BRICK, TRIM);
		int tip = to + (small ? 7 : 10);
		s.set(p.x, tip, p.z, "gold_block");
		s.set(p.x, tip + 1, p.z, "lightning_rod[facing=up]");
	}

	/** Gray and tall, with a tower that everyone finds the square by. The door is at the plot. */
	private void church(Mason.Plot p) {
		int half = 4, length = 17, eaves = 8, tower = 3;
		// The nave, behind the tower.
		for (int u = -half; u <= half; u++) for (int v = 5; v <= length; v++) {
			boolean side = Math.abs(u) == half, end = v == length;
			p.set(u, -1, v, side || end ? "polished_andesite" : u == 0 ? "red_wool" : "andesite");
			p.set(u, -2, v, "stone_bricks");
			for (int h = 0; h < eaves; h++) {
				p.clear(u, h, v);
				if (!side && !end) continue;
				int at = end ? Math.abs(u) : v % 3;
				boolean win = side && at == 1 && h > 1 && h < 6 && v < length - 1 || end && at <= 1 && h > 1 && h < 7 - at;
				p.set(u, h, v, win ? h == (side ? 5 : 6 - at) ? "stone_brick_wall" : side ? "light_blue_stained_glass" : at == 0 ? "yellow_stained_glass" : "red_stained_glass" : h == 0 ? "polished_andesite" : s.noise(p.wx(u, v) + h, p.wz(u, v), 3, 97) > 0.45 ? "andesite" : "stone_bricks");
				if (win && side && h == 5) p.set(u, h, v, "stone_bricks");
			}
			// Buttresses between the windows.
			if (side && v % 3 == 2 && v > 5) for (int h = 0; h < 7; h++) p.set(u + Integer.signum(u), h, v, h == 6 ? "stone_brick_stairs[facing=" + (u < 0 ? "east" : "west") + "]" : h == 0 ? "polished_andesite" : "stone_bricks");
		}
		double rise = (half + 1.5) * 1.55;
		Mason.Plot q = new Mason.Plot(s, p.wx(-half, 0), p.y, p.wz(-half, 0), p.turn + 1);
		mason.gableEnds(q, -length, 0, -6, half * 2, eaves, rise, 1, Mason.STRAIGHT, "stone_bricks", null);
		mason.gable(q, -length, 0, -5, half * 2, eaves, rise, 1, 0.8, Mason.STRAIGHT, SLATE, "polished_andesite");
		// The tower.
		int top = 17;
		for (int u = -tower; u <= tower; u++) for (int v = 0; v <= tower * 2; v++) {
			int av = Math.abs(v - tower), au = Math.abs(u), d = Math.max(au, av), off = Math.min(au, av);
			boolean rim = d == tower, corner = au == tower && av == tower;
			p.set(u, -1, v, "polished_andesite");
			p.set(u, -2, v, "stone_bricks");
			for (int h = 0; h <= top + 5; h++) {
				p.clear(u, h, v);
				if (h == 6 || h == top) p.set(u, h, v, rim ? "polished_andesite" : "stone_bricks");
				else if (rim) {
					boolean door = h < 4 - (off == 1 ? 1 : 0) && off <= 1 && (av == tower);
					boolean bell = h > top && h < top + 5 && off <= 1, slit = off == 0 && h > 9 && h < 13;
					if (door || bell) continue;
					p.set(u, h, v, slit ? "glass_pane" : corner || h == 0 || h == top + 5 ? "polished_andesite" : "stone_bricks");
				}
			}
			if (corner) for (int h = 0; h < 12; h++) p.set(u + Integer.signum(u), h, v, h == 11 ? "stone_brick_slab" : "stone_bricks");
		}
		for (int u : new int[] {-1, 1}) {
			p.set(u, 3, 0, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
			p.set(u, top + 4, 0, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
			p.set(u, top + 4, tower * 2, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
		}
		// A rose over the door.
		for (int u = -1; u <= 1; u++) for (int h = 7; h < 10; h++) if (Math.abs(u) + Math.abs(h - 8) < 2) p.set(u, h, 0, u == 0 && h == 8 ? "yellow_stained_glass" : "light_blue_stained_glass");
		p.set(0, top + 3, tower, "bell[attachment=ceiling,facing=north]");
		p.set(0, top + 4, tower, "dark_oak_planks");
		for (int u = -2; u <= 2; u++) p.set(u, top + 5, tower, "dark_oak_planks");
		mason.cone(p.wx(0, tower), top + 5.6, p.wz(0, tower), tower + 1.3, 13, SLATE, "polished_andesite");
		int tip = Math.min(38, top + 19);
		s.set(p.wx(0, tower), tip, p.wz(0, tower), "gold_block");
		for (int h = 0; h < 4; h++) for (int u = -1; u <= 1; u++) if (h < 3 || u == 0) p.clear(u, h, 5);
		// Ivy took the side with the shade.
		ivy(p.wx(0, 11), p.wz(0, 11), 10, 0, 6, 0.5, "oak", "oak", "azalea");
		// Benches, and a table with candles at the end.
		for (int v = 8; v < length - 4; v += 2) for (int u = -half + 1; u < half; u++) if (Math.abs(u) > 1) p.set(u, 0, v, "dark_oak_stairs[facing=south]");
		for (int u = -1; u <= 1; u++) p.set(u, 0, length - 2, u == 0 ? "chiseled_stone_bricks" : "polished_andesite");
		for (int u = -1; u <= 1; u += 2) p.set(u, 1, length - 2, "candle[candles=3,lit=true]");
		for (int v = 7; v < length; v += 4) s.light(p.wx(0, v), 4, p.wz(0, v), 12);
		s.light(p.wx(0, 3), 2, p.wz(0, 3), 10);
	}

	// Around it

	/** The old wall, with a walk on it, round towers, and a gate wherever a street arrives. */
	private void ring() {
		int high = small ? 5 : 7;
		java.util.List<Double> gates = new java.util.ArrayList<>();
		for (int i = 0; i < 4; i++) {
			double[] end = streets.get(i)[streets.get(i).length - 1];
			gates.add(Math.atan2(town.wz((int) Math.round(end[0]), (int) Math.round(end[1])), town.wx((int) Math.round(end[0]), (int) Math.round(end[1]))));
		}
		Forms.Flat wet = canal == null ? (u, v) -> 99 : line(2.7, canal);
		s.disc(wall + 1.6, (x, z, d) -> {
			if (d < wall - 1.4) return;
			int u = town.turn == 0 ? x : town.turn == 1 ? z : town.turn == 2 ? -x : -z, v = town.turn == 0 ? -z : town.turn == 1 ? x : town.turn == 2 ? z : -x;
			boolean front = d > wall + 0.6, arch = wet.at(u, v) < 0.3;
			for (int y = arch ? 1 : -1; y < high; y++) s.set(x, y, z, y == high - 1 || y == 1 ? "polished_andesite" : y < 1 ? "cobblestone" : s.noise(x + z, y * 3, 5, 93) > 0.4 ? "cobblestone" : "stone_bricks");
			// On the inside a row of round niches, so it isn't one long blank wall.
			double round = Math.atan2(z, x) * wall / 7, off = Math.abs(round - Math.round(round)) * 7;
			if (!arch && !small && d < wall - 0.4 && off < 2.2) for (int y = 2; y < high - 1 - (off > 1.3 ? 1 : 0); y++) {
				s.clear(x, y, z);
				if (y == 2) s.set(x, 1, z, "polished_andesite");
			}
			if (arch && front) s.set(x, 0, z, "iron_bars");
			if (front) {
				s.set(x, high, z, "stone_bricks");
				if (Math.floorMod((int) Math.floor(Math.atan2(z, x) * wall / 2), 2) == 0) s.set(x, high + 1, z, "stone_brick_slab");
			}
			s.floor(x, z, high);
		});
		int count = small ? 4 : r < 50 ? 6 : 8;
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + 0.5) / count;
			boolean near = false;
			for (double g : gates) near |= apart(a, g) * wall < 9;
			if (near) continue;
			tower(a, 3 * m, high, 4, BRICK);
		}
		for (double g : gates) {
			double gx = Math.cos(g), gz = Math.sin(g);
			for (int sgn : new int[] {-1, 1}) tower(g + sgn * 5.4 / wall, 2.5, high, 5, SLATE);
			// Between the towers: an arch with a grate in it, and a room over it.
			s.disc(wall + 3, (x, z, d) -> {
				double off = Math.abs(-x * gz + z * gx), along = x * gx + z * gz - wall;
				if (along < -2.2 || along > 2.2 || off > 4 || x * gx + z * gz < 0) return;
				for (int y = 0; y < high + 3; y++) {
					boolean open = off < 2.6 && y < 5 - (off > 1.6 ? 1 : 0);
					if (open) {
						s.clear(x, y, z);
						if (Math.abs(along - 0.4) < 0.72) s.set(x, y, z, "iron_bars");
					} else s.set(x, y, z, y == high + 2 ? "polished_andesite" : "stone_bricks");
				}
				if (along > 1.2 && Math.floorMod((int) Math.floor(off + 0.5), 2) == 0) s.set(x, high + 3, z, "stone_bricks");
				s.set(x, -1, z, "cobblestone");
			});
		}
	}

	private void tower(double a, double wide, int high, int more, Tones roof) {
		double x = Math.cos(a) * (wall + 0.4), z = Math.sin(a) * (wall + 0.4);
		sculpt.make(Forms.turned(x, z, -1, high + more, h -> wide + Math.max(0, 2 - h) * 0.35), x - 6, -1, z - 6, x + 6, high + more, z + 6, (px, y, pz, up, in) -> y < 1 ? "cobblestone" : y == high || y == high + more ? "polished_andesite" : "stone_bricks", true, false);
		mason.cone(x, high + more + 0.4, z, wide + 1.1, wide * 2.4, roof, TRIM);
	}

	/** What's behind the houses: vegetables, a tree or two, hay. */
	private void yards() {
		int n = 0;
		for (int i = 0; i < 90; i++) {
			double a = i * 2.39996 + 0.7, d = r * Math.sqrt((i + 6) / 97.0) * 0.98;
			int u = (int) Math.round(Math.cos(a) * d), v = (int) Math.round(Math.sin(a) * d);
			boolean free = true;
			for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) free &= plan(u + du, v + dv) == FREE && far(u + du, v + dv) < r - 0.5;
			int x = town.wx(u, v), z = town.wz(u, v);
			if (!free || s.toStart(x, z) < 4.5) continue;
			for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) plan(u + du, v + dv, BUILT);
			if (n++ % 3 == 1) {
				String crop = new String[] {"wheat[age=7]", "carrots[age=7]", "beetroots[age=3]"}[n / 3 % 3];
				for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
					boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
					s.set(x + dx, -1, z + dz, rim ? "coarse_dirt" : dx == 0 && dz == 0 ? "water" : "farmland[moisture=7]");
					if (!rim && (dx != 0 || dz != 0)) s.set(x + dx, 0, z + dz, crop);
				}
			} else trees.oak(x, 0, z, any(0.6, 0.82) * m, "oak_wood", "dark_oak", "oak", n % 2 == 0 ? "oak" : "azalea");
		}
		for (int i = 0; i < 20 * k; i++) {
			double a = i * 2.39996 + 0.3, d = wall + 6 + i % 5, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (land(x, z) && !on((int) Math.round(x), (int) Math.round(z), "water") && s.floor((int) Math.round(x), (int) Math.round(z)) > 0) trees.oak(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, any(0.9, 1.3) * m, "oak_wood", "dark_oak", "oak", "oak");
		}
		corners();
		s.disc(r + 1, (x, z, d) -> {
			if (!on(x, z, "grass_block") || !s.empty(x, 0, z)) return;
			double soft = s.noise(x, z, 5, 94);
			if (soft > 0.25 && s.random.nextInt(4) == 0) s.set(x, 0, z, "short_grass");
			else if (soft < -0.55 && s.random.nextInt(3) == 0) s.set(x, 0, z, soft < -0.7 ? "poppy" : "oxeye_daisy");
		});
	}

	/** What people keep behind their houses: hedges, a bench, a cart, firewood and washing. */
	private void corners() {
		int[] n = {0};
		fill(r, (int) Math.round(20 * k * k), 2, 4.6, (x, y, z, room) -> {
			if (y != 0) return;
			boolean along = Tones.grain(x, 7, z) > 0.5;
			switch (n[0]++ % 6) {
				case 0 -> {
					for (int i = -2; i <= 2; i++) if (s.empty(x + (along ? i : 0), 0, z + (along ? 0 : i))) s.set(x + (along ? i : 0), 0, z + (along ? 0 : i), Trees.leaves(i % 2 == 0 ? "azalea" : "flowering_azalea"));
					drift(x, z, 2.6, 0.5, "pink_tulip", "short_grass", "oxeye_daisy");
				}
				case 1 -> {
					// A cart with hay.
					for (int i = -1; i <= 1; i++) s.set(x + (along ? i : 0), 0, z + (along ? 0 : i), i == 1 ? "spruce_slab" : "hay_block[axis=" + (along ? "x" : "z") + "]");
					s.set(x - (along ? 1 : 0), 1, z - (along ? 0 : 1), "spruce_slab");
				}
				case 2 -> {
					for (int i = -1; i <= 1; i++) for (int h = 0; h < 2; h++) if (h == 0 || i == 0) s.set(x + (along ? i : 0), h, z + (along ? 0 : i), "spruce_log[axis=" + (along ? "z" : "x") + "]");
				}
				case 3 -> {
					// Washing on a line.
					for (int i = -2; i <= 2; i++) {
						int px = x + (along ? i : 0), pz = z + (along ? 0 : i);
						if (Math.abs(i) == 2) for (int h = 0; h < 3; h++) s.set(px, h, pz, "spruce_fence");
						else {
							s.set(px, 2, pz, "spruce_fence");
							if (i != 0) s.set(px, 1, pz, i < 0 ? "white_wool" : "light_blue_wool");
						}
					}
				}
				case 4 -> drift(x, z, 3, 0.8, "poppy", "cornflower", "short_grass", "allium");
				default -> {
					s.set(x, 0, z, "spruce_stairs[facing=" + (along ? "east" : "south") + "]");
					s.set(x + (along ? 0 : 1), 0, z + (along ? 1 : 0), "spruce_stairs[facing=" + (along ? "east" : "south") + "]");
					drift(x, z, 2.4, 0.4, "short_grass", "oxeye_daisy");
				}
			}
		}, "grass_block");
	}
}
