package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Red rock in a hundred layers: mesas with rope bridges between them, a river far below, and an old mining town. */
final class CanyonMap extends Craft {
	private static final String[] LAYERS = {"red_sandstone", "orange_terracotta", "terracotta", "orange_terracotta", "red_terracotta", "terracotta", "yellow_terracotta", "orange_terracotta", "terracotta", "white_terracotta", "terracotta", "red_terracotta", "brown_terracotta", "orange_terracotta", "terracotta", "light_gray_terracotta", "orange_terracotta", "red_terracotta"};
	private final int top = 9;
	private final double butte;

	CanyonMap(Sketch s) {
		super(s);
		butte = r < 30 ? 5.4 : r < 50 ? 7.4 : 10;
	}

	/** The color of the rock at this height. The layers go up and down a little, all of them together. */
	private String layer(int x, int y, int z) {
		int at = (int) Math.round(y + s.noise(x, z, 24, 85) * 2.4 + s.cloud(x, y, z, 5, 86) * 0.5);
		return LAYERS[Math.floorMod(at + 5, LAYERS.length)];
	}

	private double mesa(int x, int z, double d) {
		double open = calm(x, z, 4, 9) * Sketch.smooth(d, butte + 5, butte + 9);
		double n = s.noise(x, z, 12, 90) * 0.75 + s.noise(x, z, 5, 91) * 0.25 + Math.abs(s.noise(x, z, 3.2, 92)) * 0.12;
		double low = Sketch.smooth(n * open, 0.06, 0.13) * 4.4, high = Sketch.smooth(n * open, 0.24, 0.3) * (top - 4.4);
		return low + high;
	}

	void draw() {
		views(3);
		land((x, z, d) -> {
			double floor = Math.max(0, s.rough(x, z, 10, 93)) * 1.2 * calm(x, z, 3, 7) * Sketch.smooth(d, butte + 2, butte + 6);
			double h = Math.max(floor, mesa(x, z, d));
			if (d > r - 2) {
				double n = s.noise(x, z, 13, 94) * 0.7 + Math.abs(s.noise(x, z, 4, 95)) * 0.4;
				h = Math.max(h, Sketch.smooth(d, r - 0.5, r + 2.5) * (6 + Sketch.smooth(n, -0.1, 0.05) * 6 + Sketch.smooth(n, 0.25, 0.4) * 7) * (1 - Sketch.smooth(d, r + 8, r + 13) * 0.75));
			}
			// The rock in the middle, with four doors through it.
			double b = butte + s.noise(x, z, 4, 96) * 0.9;
			if (d < b + 2) h = Math.max(h, top * Sketch.smooth(b + 0.6 - d, 0, 1.2));
			return h;
		}, (x, y, z, steep) -> {
			if (steep > 2.2) return layer(x, y, z);
			double n = s.noise(x, z, 6, 97);
			if (y > 3) return n > 0.35 ? "coarse_dirt" : n < -0.5 ? "grass_block" : n > 0 ? "red_sand" : layer(x, y, z);
			return n > 0.55 ? "coarse_dirt" : n < -0.62 ? "smooth_red_sandstone" : n > 0.2 ? "red_sand" : mix(x, y, z, "red_sand", "red_sand", "orange_terracotta", "red_sand");
		}, this::layer);
		river(streamline(butte + 5.5 + r * 0.05, 2.4), r < 30 ? 1.6 : 2.2, -1, "water", new String[] {"clay", "red_sand", "light_gray_terracotta"}, new String[] {"red_sand", "red_sandstone", "grass_block", "red_sand", "coarse_dirt"});
		arches();
		lips();
		paths();
		ropes();
		town();
		wild();
		s.glow(10, 5, 8);
	}

	/** The middle is a natural bridge: hollow below, with a ledge that winds up to the top. */
	private void arches() {
		int reach = (int) butte + 3;
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) for (int y = 0; y < top; y++) {
			double a = Math.min(tunnel(x, y, z), Math.min(tunnel(z, y, x), Math.pow(x / 3.4, 2) + Math.pow(z / 3.4, 2) + Math.pow(y / 6.2, 2)));
			if (a + s.cloud(x, y, z, 3, 98) * 0.22 < 1 && y < top - 2) s.clear(x, y, z);
		}
		// The ledge.
		double turns = r < 30 ? 1.12 : 0.95;
		int last = 0;
		for (double t = 0; t <= 1; t += 0.004) {
			double a = Math.PI / s.players + Math.PI / 4 + t * Math.TAU * turns, out = butte + 1.6 - t * 1.4;
			int halves = (int) Math.round(t * top * 2), y = halves / 2;
			for (double w = -0.6; w <= 1; w += 0.4) {
				int x = (int) Math.round(Math.cos(a) * (out + w)), z = (int) Math.round(Math.sin(a) * (out + w));
				if (s.floor(x, z) > y && Math.hypot(x, z) < butte - 1.6 || y == 0 && halves == 0) continue;
				for (int up = y; up < y + 4; up++) s.clear(x, up, z);
				String step = halves % 2 == 1 ? "red_sandstone_slab" : null;
				s.set(x, y - 1, z, layer(x, y - 1, z));
				if (y > 1 && s.empty(x, y - 2, z)) s.set(x, y - 2, z, under("red_sandstone", facing(-x, -z)));
				if (step != null) s.set(x, y, z, step);
				if (y >= top - 1) s.floor(x, z, y);
			}
			last = y;
		}
		s.around(0, 0, -1, butte - 1.2, (x, z, d) -> s.floor(x, z, top));
		// Up there: a fire, an old tree and a flag.
		fireplace(0, top, 0, "acacia");
		int[] tree = s.polar(2.1, butte - 2.2);
		bareTree(tree[0], top, tree[1], "stripped_acacia", 6);
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(Math.PI / 4 + Math.PI / 2 * i, 3);
			s.set(p[0], 0, p[1], "red_sandstone_wall");
			s.set(p[0], 1, p[1], "lantern");
		}
		s.set(0, -1, 0, "gold_ore");
		s.heart = top;
		s.take(0, 0, butte + 3);
	}

	private static double tunnel(double along, double y, double across) {
		return Math.pow(across / 2.7, 2) + Math.pow(y / 5.2, 2);
	}

	/** The hard layer on top sticks out over the softer rock under it. */
	private void lips() {
		s.disc(r + 9, (x, z, d) -> {
			int y = s.floor(x, z);
			for (int[] side : SIDES) {
				int over = s.floor(x + side[0], z + side[1]);
				if (over < y + 4 || !chance(0.62) || s.toStart(x, z) < 3) continue;
				if (s.empty(x, over - 1, z) && s.solid(x + side[0], over - 1, z + side[1])) {
					s.set(x, over - 1, z, chance(0.4) ? under("red_sandstone", facing(side[0], side[1])) : layer(x, over - 1, z));
					return;
				}
			}
		});
	}

	private void paths() {
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			trail(new double[][] {{p[0], p[1]}, {p[0] * 0.6, p[1] * 0.6}, {p[0] * 0.2, p[1] * 0.2}}, 1.5, "coarse_dirt", "packed_mud", "red_sand", "packed_mud", "smooth_red_sandstone");
			for (double[] w : wet(new double[][] {{p[0], p[1]}, {p[0] * 0.6, p[1] * 0.6}, {p[0] * 0.2, p[1] * 0.2}}, 1.6)) hangingBridge(w[0], 0, w[1], w[2], 0, w[3], 1, -0.5, "spruce", true);
		}
		// Steps up the mesas, and up again.
		int want = r < 30 ? 6 : r < 50 ? 12 : 22, made = 0;
		for (int i = 0; i < 900 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(butte + 5, r - 3)), side = SIDES[s.random.nextInt(4)];
			if (s.toLane(p[0], p[1]) < 0.5 || s.floor(p[0], p[1]) < 0 || s.floor(p[0], p[1]) > 5) continue;
			if (stairway(p[0], p[1], side[0], side[1], 1, "red_sandstone", "red_sandstone")) made++;
		}
	}

	/** Bridges of rope and planks from one mesa to the next. */
	private void ropes() {
		int want = r < 30 ? 3 : r < 50 ? 6 : 12;
		List<double[]> made = new ArrayList<>();
		for (int i = 0; i < 6000 && made.size() < want; i++) {
			int[] a = s.polar(s.random.nextDouble() * Math.TAU, between(0, r - 3));
			double way = s.random.nextDouble() * Math.TAU, far = between(8, 21);
			int bx = (int) Math.round(a[0] + Math.cos(way) * far), bz = (int) Math.round(a[1] + Math.sin(way) * far);
			int ya = s.floor(a[0], a[1]), yb = s.floor(bx, bz);
			if (ya < 6 || Math.abs(ya - yb) > 1 || Math.hypot(bx, bz) > r - 2) continue;
			int low = 0, n = (int) far;
			for (int k = 1; k < n; k++) if (s.floor((int) Math.round(a[0] + Math.cos(way) * k), (int) Math.round(a[1] + Math.sin(way) * k)) < ya - 4) low++;
			// Mostly over nothing, with its ends right at the edge.
			if (low < n - 3) continue;
			double ax = a[0], az = a[1], fx = bx, fz = bz;
			boolean close = false;
			for (double[] m : made) close |= Math.hypot(m[0] - (ax + fx) / 2, m[1] - (az + fz) / 2) < 7;
			if (close) continue;
			hangingBridge(ax, ya, az, fx, yb, fz, 0, far * 0.06, "spruce", true);
			for (double[] end : new double[][] {{ax - Math.cos(way), az - Math.sin(way), ya}, {fx + Math.cos(way), fz + Math.sin(way), yb}}) for (int side : new int[] {-1, 1}) {
				int px = (int) Math.round(end[0] - Math.sin(way) * side * 1.4), pz = (int) Math.round(end[1] + Math.cos(way) * side * 1.4), y = s.floor(px, pz);
				if (y < 5) continue;
				s.column(px, y, y + 1, pz, "stripped_spruce_log");
				s.set(px, y + 2, pz, "lantern");
			}
			made.add(new double[] {(ax + fx) / 2, (az + fz) / 2});
		}
	}

	/** What's left of the miners: a saloon, a water tower, and rails into the rock. */
	private void town() {
		int kinds = 0, want = r < 30 ? 3 : r < 50 ? 6 : 11;
		for (int i = 0; i < 700 && kinds < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(butte + 6, r - 4));
			int kind = kinds % 5;
			double size = kind == 0 ? 5 : kind == 1 ? 3 : 2.6;
			int y = s.floor(p[0], p[1]);
			if (y < 0 || y > 2 || !s.free(p[0], p[1], size) || !flat(p[0], p[1], size)) continue;
			switch (kind) {
				case 0 -> saloon(p[0], y, p[1]);
				case 1 -> waterTower(p[0], y, p[1]);
				case 2 -> wagon(p[0], y, p[1]);
				case 3 -> pump(p[0], y, p[1]);
				default -> goods(p[0], y, p[1], 6, "barrel[facing=up]", "barrel[facing=south]", "spruce_planks", "raw_copper_block", "raw_gold_block", "hay_block");
			}
			s.take(p[0], p[1], size);
			kinds++;
		}
		// Mines, wherever a wall is high enough.
		int mines = r < 30 ? 1 : 3;
		for (int i = 0, made = 0; i < 2500 && made < mines; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(butte + 6, r - 2)), side = SIDES[s.random.nextInt(4)];
			int y = s.floor(p[0], p[1]);
			if (y < 0 || y > 2 || s.toLane(p[0], p[1]) < 2 || s.toStart(p[0], p[1]) < 6) continue;
			boolean wall = true;
			for (int w = -2; w <= 2; w++) for (int in = 1; in < 5; in++) wall &= s.floor(p[0] + side[0] * in - side[1] * w, p[1] + side[1] * in + side[0] * w) >= y + 6 || in == 1 && Math.abs(w) == 2;
			for (int out = 0; out < 4; out++) wall &= Math.abs(s.floor(p[0] - side[0] * out, p[1] - side[1] * out) - y) < 1;
			if (!wall) continue;
			mine(p[0], y, p[1], side[0], side[1]);
			made++;
		}
	}

	private boolean flat(int x, int z, double size) {
		boolean[] even = {true};
		int y = s.floor(x, z);
		s.around(x, z, -1, size, (a, c, d) -> even[0] &= Math.abs(s.floor(a, c) - y) <= 1 && s.floor(a, c) >= 0);
		return even[0];
	}

	private void mine(int x, int y, int z, int dx, int dz) {
		String rail = "rail[shape=" + (dx != 0 ? "east_west" : "north_south") + "]", beam = dx != 0 ? "z" : "x";
		for (int in = -3; in < 7; in++) {
			int px = x + dx * in, pz = z + dz * in;
			if (in >= 1) for (int w = -1; w <= 1; w++) for (int up = y; up < y + 3; up++) {
				int wx = px - dz * w, wz = pz + dx * w;
				if (s.floor(wx, wz) > y + 4 || Math.hypot(wx, wz) < r) s.clear(wx, up, wz);
			}
			if (in < 6 && s.solid(px, y - 1, pz)) s.set(px, y, pz, rail);
			if (in == 1 || in == 4) {
				for (int w : new int[] {-1, 1}) s.column(px - dz * w, y, y + 1, pz + dx * w, "stripped_spruce_log");
				for (int w = -1; w <= 1; w++) s.set(px - dz * w, y + 2, pz + dx * w, "stripped_spruce_log[axis=" + beam + "]");
				s.set(px, y + 1, pz, "light[level=9]");
			}
			if (in == 6) for (int w = -1; w <= 1; w++) for (int up = y; up < y + 3; up++) s.set(px - dz * w, up, pz + dx * w, s.pick("deepslate_gold_ore", "copper_ore", "stone", "gold_ore", "raw_gold_block"));
		}
		s.set(x - dz * 2, y, z + dx * 2, "barrel[facing=up]");
		s.set(x - dz * 2, y + 1, z + dx * 2, "lantern");
		s.set(x + dz * 2, y, z - dx * 2, "raw_copper_block");
		s.take(x, z, 2.5);
	}

	/** Two floors of front, one floor of house. */
	private void saloon(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.open(-4, 0, -4, 4, 8, 5);
		p.box(-4, -2, -3, 4, -1, 4, (a, b, c) -> b == -1 ? "spruce_planks" : "red_sandstone");
		p.box(-3, 0, -3, 3, 3, 2, (a, b, c) -> {
			boolean ex = Math.abs(a) == 3, ez = c == -3 || c == 2;
			if (!ex && !ez) return null;
			if (ex && ez) return "stripped_dark_oak_log";
			if (b == 1 && (ez ? Math.abs(a) == 2 : c == 0)) return "glass_pane";
			return b == 3 ? "stripped_dark_oak_log[axis=" + (ex ? "z" : "x") + "]" : mix(a, b, c, "acacia_planks", "acacia_planks", "stripped_acacia_wood", "spruce_planks");
		});
		p.open(0, 0, 2, 0, 1, 2);
		p.set(0, 0, 2, "acacia_fence_gate[facing=south,open=true]");
		p.open(0, 0, -3, 0, 1, -3);
		p.box(-3, 4, -3, 3, 4, 2, "spruce_slab");
		// The front that wants to look bigger than the house.
		for (int a = -4; a <= 4; a++) for (int b = 4; b <= 7; b++) {
			if (b == 7 && Math.abs(a) > 2 || b == 6 && Math.abs(a) > 3) continue;
			p.set(a, b, 2, b == 4 || Math.abs(a) == 4 ? "stripped_dark_oak_log[axis=x]" : b == 7 ? "dark_oak_slab" : b == 5 && Math.abs(a) < 3 ? "dark_oak_planks" : "acacia_planks");
		}
		for (int a = -1; a <= 1; a++) p.set(a, 5, 3, "oak_wall_sign[facing=south]");
		for (int a : new int[] {-4, -2, 2, 4}) p.column(a, 0, 2, 4, "dark_oak_fence");
		for (int a = -4; a <= 4; a++) for (int c = 3; c <= 5; c++) p.set(a, 3, c, c == 5 ? "spruce_slab[type=bottom]" : "spruce_slab[type=top]");
		p.set(-3, 2, 3, "lantern[hanging=true]");
		p.set(3, 2, 3, "lantern[hanging=true]");
		p.set(-3, 0, 3, stairs("dark_oak", "south"));
		p.set(3, 0, 3, "barrel[facing=up]");
		for (int a = -2; a <= 1; a++) p.set(a, 0, -1, a == 1 ? "barrel[facing=up]" : "spruce_slab[type=top]");
		p.set(-1, 1, -1, "white_candle[candles=2,lit=true]");
		p.set(-2, 0, -2, "bookshelf");
		p.set(-2, 1, -2, "potted_cactus");
		p.set(0, 2, 0, "lantern[hanging=true]");
		p.set(0, 3, 0, "spruce_planks");
	}

	private void waterTower(int x, int y, int z) {
		for (int a : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) {
			s.column(x + a, Math.min(y, s.floor(x + a, z + c)) - 1, y + 5, z + c, "stripped_spruce_log");
			s.set(x + a, y + 3, z + c - Integer.signum(c), "spruce_fence");
			s.set(x + a, y + 3, z, "spruce_fence");
			s.set(x, y + 3, z + c, "spruce_fence");
			s.set(x + a - Integer.signum(a), y + 3, z + c, "spruce_fence");
		}
		tower(x, z, 3.2, 3.2, y + 6, y + 6, (a, b, c) -> "spruce_planks");
		tube(x, z, 2.7, 1.2, y + 7, y + 10, (a, b, c) -> b == y + 8 ? "stripped_dark_oak_wood" : "spruce_planks");
		tower(x, z, 1.7, 1.7, y + 7, y + 9, (a, b, c) -> "water");
		spire(x, y + 11, z, 3.2, 4, (a, b, c) -> "dark_oak_planks", null);
		for (int b = y; b < y + 11; b++) {
			s.set(x + 3, b, z, b < y + 6 ? "stripped_spruce_log" : "ladder[facing=east]");
			if (b < y + 7) s.set(x + 3, b, z, "stripped_spruce_log");
			s.set(x + 4, b, z, "ladder[facing=east]");
		}
		s.set(x - 2, y + 5, z, "lantern[hanging=true]");
	}

	private void wagon(int x, int y, int z) {
		Place p = new Place(x, y, z, s.random.nextInt(4));
		p.box(-1, 1, -2, 1, 1, 2, "spruce_planks");
		for (int side : new int[] {-2, 2}) for (int c : new int[] {-2, 1}) {
			p.set(side, 0, c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
			p.set(side, 1, c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
		}
		for (int c = -2; c <= 2; c++) {
			for (int side : new int[] {-1, 1}) {
				p.set(side, 2, c, c == 0 ? "white_wool" : "white_wool");
				p.set(side, 3, c, "white_carpet");
			}
			p.set(0, 3, c, "white_wool");
		}
		p.set(0, 2, 1, "barrel[facing=up]");
		p.set(0, 1, 3, "spruce_fence");
		p.set(0, 0, 4, "spruce_fence");
	}

	/** A small windmill that pumps water into a trough. */
	private void pump(int x, int y, int z) {
		for (int up = 0; up < 9; up++) {
			int out = up < 4 ? 1 : 0;
			if (out == 1) for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) s.set(x + a, y + up, z + c, up == 3 ? "spruce_planks" : "spruce_fence");
			else s.set(x, y + up, z, "spruce_fence");
			if (up == 3) for (int[] side : SIDES) s.set(x + side[0], y + up, z + side[1], "spruce_slab[type=top]");
			if (up == 3) s.set(x, y + up, z, "spruce_planks");
		}
		boolean alongX = Math.abs(x) < Math.abs(z);
		int face = alongX ? -Integer.signum(z) : -Integer.signum(x);
		int hx = x + (alongX ? 0 : face), hz = z + (alongX ? face : 0), hy = y + 9;
		s.set(x, hy, z, "stripped_spruce_log");
		for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
			if (Math.abs(a) + Math.abs(b) > 3 || a == 0 && b == 0) continue;
			s.set(hx + (alongX ? a : 0), hy + b, hz + (alongX ? 0 : a), (a + b & 1) == 0 ? "white_wool" : "spruce_trapdoor[facing=" + facing(alongX ? 0 : face, alongX ? face : 0) + ",open=true,half=bottom]");
		}
		s.set(hx, hy, hz, "dark_oak_planks");
		s.set(x + 2, y, z, "water_cauldron[level=3]");
		s.set(x + 2, y, z + 1, "water_cauldron[level=3]");
	}

	private void wild() {
		s.spread(r < 30 ? 34 : 40, 1.2, butte + 3, r + 1, (x, y, z) -> {
			if (y < 0) return;
			switch (s.random.nextInt(8)) {
				case 0, 1, 2 -> cactus(x, y, z);
				case 3 -> boulder(x, y, z, between(1.2, 2), between(1, 1.7), (a, b, c) -> layer(a, b, c));
				case 4 -> tree(x, y, z, "acacia", between(5, 7), between(3, 4), 0.26, 3, 0);
				case 5 -> bareTree(x, y, z, "stripped_acacia", between(4, 6));
				case 6 -> hoodoo(x, y, z);
				default -> {
					s.set(x, y, z, "bone_block[axis=x]");
					s.set(x + 1, y, z, "bone_block[axis=x]");
					s.set(x + 2, y, z, "skeleton_skull");
				}
			}
		});
		for (int i = 0; i < r * 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3, r + 9));
			int y = s.floor(p[0], p[1]);
			if (y > 18 || !s.free(p[0], p[1], 2)) continue;
			if (chance(0.5)) tree(p[0], y, p[1], "acacia", between(5, 7), between(3, 4.4), 0.26, 4, 0);
			else cactus(p[0], y, p[1]);
			s.take(p[0], p[1], 2);
		}
		s.sprinkle(0.05, 3, r + 11, (x, y, z) -> {
			String ground = String.valueOf(s.get(x, y - 1, z));
			if (s.toStart(x, z) < 2) return;
			if (ground.equals("grass_block")) s.set(x, y, z, s.pick("short_grass", "short_grass", "fern"));
			else s.set(x, y, z, s.pick("dead_bush", "short_dry_grass", "tall_dry_grass", "short_dry_grass"));
		});
		bloom(0.6, 0, 3, r + 11);
	}

	private void cactus(int x, int y, int z) {
		for (int[] side : SIDES) if (!s.empty(x + side[0], y, z + side[1]) || !s.empty(x + side[0], y + 1, z + side[1]) || !s.empty(x + side[0], y + 2, z + side[1]) || !s.empty(x + side[0], y + 3, z + side[1])) return;
		int tall = 2 + s.random.nextInt(4);
		s.set(x, y - 1, z, "red_sand");
		s.column(x, y, y + tall - 1, z, "cactus");
		if (chance(0.5)) s.set(x, y + tall, z, "cactus_flower");
	}

	/** A thin tower that the wind left standing, with a hat of harder rock. */
	private void hoodoo(int x, int y, int z) {
		int tall = 4 + s.random.nextInt(4);
		tower(x, z, 1.5, 0.8, y - 1, y + tall - 1, this::layer);
		s.around(x, z, -1, 1.6, (a, c, d) -> s.set(a, y + tall, c, "red_sandstone"));
		s.around(x, z, -1, 1.1, (a, c, d) -> s.set(a, y + tall + 1, c, "red_sandstone_slab"));
	}
}
