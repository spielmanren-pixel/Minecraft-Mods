package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A fair in the evening: a carousel in the middle, a circus tent, a big wheel, and a roller coaster you can run on. */
final class CarnivalMap extends Craft {
	private static final String[] BRIGHT = {"red", "yellow", "light_blue", "lime", "orange", "magenta", "white"};
	private static final String LAMP = "lantern[hanging=true]";
	private double turn;

	CarnivalMap(Sketch s) {
		super(s);
	}

	void draw() {
		views(2.6);
		turn = Math.PI / s.players;
		int plaza = r < 30 ? 9 : 11;
		land((x, z, d) -> (s.rough(x, z, 13, 1) + 0.2) * 1.6 * Sketch.smooth(d, r * 0.8, r) * calm(x, z, 3.5, 9) * (d < r ? 1 : 0.4) + ridge(x, z, d, 6), (x, y, z, steep) -> s.noise(x, z, 6, 4) > 0.55 ? "moss_block" : "grass_block",
			(x, y, z) -> y < -12 ? fade((-y - 12) / 8.0, "stone", "andesite", "deepslate") : mix(x, y, z, "stone", "andesite", "stone", "granite"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			trail(new double[][] {{p[0] * 1.08, p[1] * 1.08}, {p[0] * 0.6, p[1] * 0.6}, {p[0] * 0.2, p[1] * 0.2}}, 1.9, "dirt_path", "dirt_path", "coarse_dirt", "gravel", "dirt_path");
		}
		s.disc(r * 0.62 + 1.2, (x, z, d) -> {
			if (Math.abs(d - r * 0.62) < 1.2 && s.solid(x, s.floor(x, z) - 1, z)) s.set(x, s.floor(x, z) - 1, z, mix(x, 0, z, "dirt_path", "coarse_dirt", "dirt_path", "gravel"));
		});
		plaza(plaza);
		carousel(plaza < 10 ? 5 : 6);
		// The big things stand between two starts, as far from both as they can.
		List<double[]> sites = new ArrayList<>();
		int gaps = Math.max(4, s.players);
		for (int i = 0; i < gaps; i++) sites.add(new double[] {turn + Math.TAU * i / gaps});
		coaster();
		wheel(sites.get(0)[0]);
		tent(sites.get(sites.size() / 2)[0]);
		if (r >= 34) bumpers(sites.get(sites.size() / 4)[0]);
		if (r >= 34) dropTower(sites.get(sites.size() * 3 / 4)[0]);
		stalls(plaza);
		lights(plaza);
		scenery();
		bloom(0.25, 0.3, plaza + 3, r + 12, "dandelion", "poppy", "oxeye_daisy", "azure_bluet");
		litter();
		s.glow(8, 4, 9);
	}

	private void plaza(int size) {
		s.disc(size + 0.4, (x, z, d) -> {
			double a = (angle(x, z) + Math.TAU) / Math.TAU * 16;
			String tile = d > size - 1 ? "polished_granite" : d > size - 2 ? "smooth_sandstone" : ((int) Math.floor(a) + (d > size * 0.68 ? 1 : 0)) % 2 == 0 ? "white_terracotta" : "terracotta";
			s.set(x, -1, z, tile);
			s.floor(x, z, 0);
		});
	}

	/** Eight horses on golden poles under a striped roof. */
	private void carousel(int size) {
		int up = 1, top = 7;
		s.disc(size + 0.5, (x, z, d) -> {
			boolean rim = d > size - 0.6;
			s.set(x, 0, z, rim ? "smooth_quartz" : (int) Math.floor((angle(x, z) + Math.TAU) / Math.TAU * 12) % 2 == 0 ? "stripped_birch_wood" : "birch_planks");
			s.floor(x, z, up);
		});
		s.disc(size + 1.5, (x, z, d) -> {
			if (d > size + 0.5) s.set(x, 0, z, slab("smooth_quartz", false));
		});
		// The drum in the middle, full of mirrors.
		s.around(0, 0, -1, 1.5, (x, z, d) -> {
			for (int y = up; y <= top; y++) s.set(x, y, z, y == up || y == top ? "gold_block" : d < 0.5 ? "sea_lantern" : (y % 2 == 0) == (Math.abs(x) == Math.abs(z)) ? "white_stained_glass" : "light_blue_stained_glass");
		});
		int horses = 8;
		for (int i = 0; i < horses; i++) {
			double a = Math.TAU * (i + 0.5) / horses;
			int[] at = s.polar(a, size - 1.7);
			int lift = i % 2 == 0 ? 1 : 0;
			String way = facing(-Math.sin(a), Math.cos(a)), back = opposite(way);
			int dx = way.equals("east") ? 1 : way.equals("west") ? -1 : 0, dz = way.equals("south") ? 1 : way.equals("north") ? -1 : 0;
			String coat = i % 4 == 0 ? "white_concrete" : i % 4 == 1 ? "brown_terracotta" : i % 4 == 2 ? "light_gray_concrete" : "black_terracotta";
			for (int y = up; y < top; y++) s.set(at[0], y, at[1], "lightning_rod[facing=up]");
			s.set(at[0], up + lift, at[1], coat);
			if (s.empty(at[0] + dx, up + lift + 1, at[1] + dz)) s.set(at[0] + dx, up + lift + 1, at[1] + dz, stairs(i % 4 == 0 ? "smooth_quartz" : i % 4 == 1 ? "dark_oak" : i % 4 == 2 ? "andesite" : "blackstone", back));
			if (s.empty(at[0] + dx, up + lift, at[1] + dz)) s.set(at[0] + dx, up + lift, at[1] + dz, under(i % 4 == 0 ? "smooth_quartz" : i % 4 == 1 ? "dark_oak" : i % 4 == 2 ? "andesite" : "blackstone", back));
			s.set(at[0], up + lift + 1, at[1], BRIGHT[i % BRIGHT.length] + "_carpet");
		}
		// The roof: twelve stripes, a golden edge, and lamps all around.
		for (int layer = 0; layer < 4; layer++) {
			double wide = size + 1.4 - layer * (size + 1) / 4.0;
			int fy = top + layer;
			double inner = size + 1.4 - (layer + 1) * (size + 1) / 4.0 - 0.6;
			s.disc(wide, (x, z, d) -> {
				if (d < inner - 0.6 && fy > top) return;
				boolean red = (int) Math.floor((angle(x, z) + Math.TAU) / Math.TAU * 12) % 2 == 0;
				s.set(x, fy, z, red ? "red_concrete" : "white_concrete");
				if (d > wide - 1 && fy == top) {
					s.set(x, fy, z, "gold_block");
					s.set(x, fy - 1, z, beside(x, z, 12, 0) < 0.6 ? LAMP : red ? "red_stained_glass_pane" : "yellow_stained_glass_pane");
				}
			});
		}
		s.set(0, top + 4, 0, "gold_block");
		s.set(0, top + 5, 0, "red_wool");
		s.set(0, top + 6, 0, "lightning_rod[facing=up]");
		s.heart = up;
		s.take(0, 0, size + 3);
	}

	/** Rails all the way around, up and down. It's as wide as a path, so people run on it. */
	private void coaster() {
		int n = s.players, steps = (int) (r * 0.66 * Math.TAU * 2.2);
		double phase = turn;
		int gaps = Math.max(4, n);
		double long_ = Sketch.clamp(r * 0.655 * Math.PI / gaps * 1.2, 12, 17);
		double[] px = new double[steps], pz = new double[steps], py = new double[steps];
		for (int i = 0; i < steps; i++) {
			double a = Math.TAU * i / steps, far = r * 0.655 + Math.sin(a * 3 + phase) * r * 0.05;
			px[i] = Math.cos(a) * far;
			pz[i] = Math.sin(a) * far;
			// Down to the ground in front of the wheel and the tower, and high over every way in.
			double hills = 7.5 + Math.sin(a * 2 + 1.1) * 2.4 + Math.sin(a * 5) * 0.8;
			double dip = Math.min(Math.abs(Math.IEEEremainder(a - turn, Math.TAU)), Math.abs(Math.IEEEremainder(a - turn - Math.TAU * (gaps * 3 / 4) / gaps, Math.TAU)));
			py[i] = Math.max(1, hills * Sketch.smooth(dip * r * 0.655, 1.5, long_) + 0.9);
		}
		java.util.Set<Long> done = new java.util.HashSet<>();
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < steps; i++) {
			int j = (i + 1) % steps;
			double dx = px[j] - px[i], dz = pz[j] - pz[i], length = Math.hypot(dx, dz);
			dx /= length;
			dz /= length;
			int halves = (int) Math.round(py[i] * 2), y = Math.floorDiv(halves - 1, 2);
			boolean high = Math.floorMod(halves, 2) == 0;
			if (pass == 0) for (double side = -1; side <= 1; side += 0.5) {
				int x = (int) Math.round(px[i] - dz * side), z = (int) Math.round(pz[i] + dx * side);
				if (!done.add((long) x << 32 | z & 0xFFFFFFFFL)) continue;
				for (int up = 0; up < 4; up++) if (up > 0 || s.solid(x, y, z)) s.clear(x, y + up, z);
				s.set(x, y, z, "dark_oak_slab[type=" + (high ? "top" : "bottom") + "]");
			} else for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(px[i] - dz * side * 2), z = (int) Math.round(pz[i] + dx * side * 2);
				if (done.contains((long) x << 32 | z & 0xFFFFFFFFL) || !s.empty(x, y, z)) continue;
				// Half a step higher than the boards, so it's a curb and not a wall.
				s.set(x, high ? y + 1 : y, z, high ? "mangrove_slab" : "mangrove_slab[type=top]");
				if (high) s.add(x, y, z, "red_concrete");
				if (!high && i % 11 == 0) s.add(x, y + 1, z, "end_rod[facing=up]");
			}
			// Legs, crossed like scaffolding.
			if (pass == 1 && i % 13 == 0) for (int side : new int[] {-2, 2}) {
				int x = (int) Math.round(px[i] - dz * side), z = (int) Math.round(pz[i] + dx * side), low = s.floor(x, z);
				if (y - low < 2 || s.toLane(x, z) < 0.5) continue;
				for (int up = low; up < y; up++) if (s.empty(x, up, z)) s.set(x, up, z, up == low ? "stone_bricks" : "white_concrete");
				if (side > 0) {
					int ox = (int) Math.round(px[i] + dz * 2), oz = (int) Math.round(pz[i] - dx * 2);
					for (int up = low + 3; up < y - 1; up += 4) s.line(x, up, z, ox, up + 2, oz, 0.5, "white_concrete");
				}
				s.take(x, z, 0.8);
			}
		}
		// A train that stopped on the way down, open enough to walk through.
		int from = steps / 5;
		for (int car = 0; car < 3; car++) {
			int i = (from + car * 7) % steps, j = (i + 1) % steps;
			double dx = px[j] - px[i], dz = pz[j] - pz[i], length = Math.hypot(dx, dz);
			int y = Math.floorDiv((int) Math.round(py[i] * 2) - 1, 2) + 1;
			String color = BRIGHT[car * 2];
			for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(px[i] - dz / length * side), z = (int) Math.round(pz[i] + dx / length * side);
				s.set(x, y, z, color + "_concrete");
			}
			if (car == 0) s.set((int) Math.round(px[i]), y, (int) Math.round(pz[i]), "gold_block");
		}
	}

	/** Where something big goes: this far out, and the way it looks. */
	private int[] site(double a, double far) {
		return s.polar(a, far);
	}

	/** Twice as tall as a house, with eight cabins. The lowest two are in reach. */
	private void wheel(double a) {
		int size = r < 30 ? 8 : 10, hub = size + 3;
		int[] at = site(a, r - 3);
		int look = lookIn(at[0], at[1]);
		Place p = new Place(at[0], s.floor(at[0], at[1]), at[1], look);
		for (int side : new int[] {-2, 2}) {
			for (int foot : new int[] {-1, 1}) for (int up = -2; up <= hub; up++) p.set((int) Math.round(foot * (hub - up) * 0.42), up, side, up < 1 ? "stone_bricks" : "blue_concrete");
			p.set(0, hub, side, "gold_block");
		}
		for (int c = -1; c <= 1; c++) p.set(0, hub, c, "iron_block");
		for (int side : new int[] {-1, 1}) {
			for (double t = 0; t < Math.TAU; t += 0.02) {
				int x = (int) Math.round(Math.cos(t) * size), y = (int) Math.round(Math.sin(t) * size);
				p.set(x, hub + y, side, Math.floorMod((int) Math.round(t / Math.TAU * 24), 3) == 0 ? "shroomlight" : "white_concrete");
			}
			for (int i = 0; i < 8; i++) for (double out = 1; out < size; out += 0.4) {
				double t = Math.TAU * (i + 0.5) / 8;
				int x = (int) Math.round(Math.cos(t) * out), y = (int) Math.round(Math.sin(t) * out);
				if (p.empty(x, hub + y, side)) p.set(x, hub + y, side, "light_blue_concrete");
			}
		}
		for (int i = 0; i < 8; i++) {
			double t = Math.TAU * i / 8 - Math.PI / 2;
			int x = (int) Math.round(Math.cos(t) * size), y = hub + (int) Math.round(Math.sin(t) * size);
			String color = BRIGHT[i % BRIGHT.length];
			// A cabin hangs from the rim: a floor, low sides and a small roof.
			for (int w = -1; w <= 1; w++) for (int c = -1; c <= 1; c++) {
				p.set(x + w, y - 3, c, color + "_concrete");
				if (w != 0) p.set(x + w, y - 2, c, c == 0 ? color + "_concrete" : "white_concrete");
				else p.clear(x + w, y - 2, c);
				p.clear(x + w, y - 1, c);
				p.set(x + w, y, c, color + "_concrete");
			}
			for (int w : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) p.set(x + w, y - 1, c, "iron_bars");
			p.set(x, y - 1, 0, LAMP);
		}
		// Up to the lowest cabin.
		p.box(-3, 0, 2, 3, 0, 4, (x, y, z) -> z == 4 ? stairs("stone_brick", "north") : "stone_bricks");
		s.take(at[0], at[1], size + 1.5);
	}

	/** Red and white, with a ring of sand and benches inside, and ways in on all four sides. */
	private void tent(double a) {
		int size = r < 30 ? 7 : 9, wall = 4, tall = r < 30 ? 7 : 9;
		int[] at = site(a, r - size - 2.5);
		int cx = at[0], cz = at[1], y0 = 0;
		s.around(cx, cz, -1, size + 1.5, (x, z, d) -> {
			s.open(x, z, 0);
			for (int y = -3; y < 0; y++) s.set(x, y, z, y == -1 ? d < size * 0.52 ? "sand" : d < size ? "spruce_planks" : "dirt_path" : "dirt");
			s.floor(x, z, 0);
		});
		s.around(cx, cz, -1, size + 0.5, (x, z, d) -> {
			double way = (Math.atan2(z - cz, x - cx) + Math.TAU) / Math.TAU * 16;
			boolean red = (int) Math.floor(way) % 2 == 0;
			String cloth = red ? "red_wool" : "white_wool";
			int open = Math.min(Math.abs(x - cx), Math.abs(z - cz));
			if (d > size - 0.6) for (int y = y0; y < wall; y++) if (open > 1 || y == wall - 1) s.set(x, y, z, cloth);
			// Up to the middle, steep at first and then bent like cloth.
			double h = wall + tall * Math.pow(1 - Math.min(1, d / (size + 0.5)), 1.35), next = wall + tall * Math.pow(1 - Math.min(1, Math.max(0, d - 1) / (size + 0.5)), 1.35);
			for (int y = (int) Math.round(h); y <= Math.max(Math.round(h), Math.round(next) - 1); y++) s.set(x, y, z, cloth);
			if (Math.abs(d - size * 0.56) < 0.5 && open > 1) s.set(x, 0, z, (int) Math.floor(way * 2) % 2 == 0 ? "red_concrete" : "yellow_concrete");
			if (d > size * 0.64 && d < size - 0.6 && open > 1) {
				int row = d > size * 0.8 ? 1 : 0;
				for (int y = 0; y < row; y++) s.set(x, y, z, "spruce_planks");
				s.set(x, row, z, stairs("spruce", facing(x - cx, z - cz)));
			}
		});
		int top = wall + tall;
		s.set(cx, top + 1, cz, "gold_block");
		flag(cx, top + 2, cz, 3, 3, "spruce_fence", "yellow", "red");
		// Two poles, a tightrope, and a podium for the star of the show.
		for (int side : new int[] {-1, 1}) {
			int x = cx + side * (int) Math.round(size * 0.45);
			s.column(x, 0, wall + 1, cz, "stripped_spruce_log");
			s.set(x, wall + 2, cz, "spruce_slab");
			s.set(x, 0, cz + 1, "ladder[facing=south]");
			for (int y = 1; y < wall + 2; y++) s.set(x, y, cz + 1, "ladder[facing=south]");
		}
		for (int x = cx - (int) Math.round(size * 0.45) + 1; x < cx + (int) Math.round(size * 0.45); x++) s.set(x, wall + 1, cz, "iron_chain[axis=x]");
		s.set(cx, 0, cz, "blue_concrete");
		s.set(cx, 1, cz, "yellow_carpet");
		for (int i = 0; i < 4; i++) {
			int[] side = SIDES[i];
			s.set(cx + side[0] * 2, top - 4, cz + side[1] * 2, LAMP);
			s.light(cx + side[0] * 4, 3, cz + side[1] * 4, 13);
		}
		s.take(cx, cz, size + 1.5);
	}

	/** A black floor with small cars on it, under a flat roof on poles. */
	private void bumpers(double a) {
		int[] at = site(a, r - 8.5);
		int look = lookIn(at[0], at[1]), y = s.floor(at[0], at[1]);
		Place p = new Place(at[0], y, at[1], look);
		p.open(-7, 0, -5, 7, 9, 5);
		p.box(-6, -3, -4, 6, -1, 4, (x, h, z) -> h < -1 ? "stone" : Math.abs(x) == 6 || Math.abs(z) == 4 ? "yellow_concrete" : (x + z & 1) == 0 ? "gray_concrete" : "black_concrete");
		p.floor(-6, -4, 6, 4, 0);
		for (int x = -6; x <= 6; x++) for (int z : new int[] {-4, 4}) if (Math.abs(x) > 1) p.set(x, 0, z, "smooth_quartz_slab");
		for (int z = -3; z <= 3; z++) for (int x : new int[] {-6, 6}) if (z != 0) p.set(x, 0, z, "smooth_quartz_slab");
		for (int x : new int[] {-6, 0, 6}) for (int z : new int[] {-4, 4}) if (x != 0 || z < 0) p.column(x, 0, 3, z, "magenta_concrete");
		p.box(-7, 4, -5, 7, 4, 5, (x, h, z) -> Math.abs(x) == 7 || Math.abs(z) == 5 ? (x + z & 1) == 0 ? "yellow_concrete" : "shroomlight" : (x & 3) == 0 && (z & 3) == 0 ? "sea_lantern" : "purple_concrete");
		int[][] cars = {{-4, -2, 0}, {-1, 1, 1}, {2, -1, 2}, {4, 2, 3}};
		for (int[] car : cars) {
			String color = BRIGHT[car[2] + 1];
			p.set(car[0], 0, car[1], color + "_concrete");
			p.set(car[0] + 1, 0, car[1], stairs(car[2] % 2 == 0 ? "smooth_quartz" : "polished_blackstone", "west"));
			p.set(car[0], 1, car[1], color + "_carpet");
		}
		s.take(at[0], at[1], 8);
	}

	/** Straight up, with a seat ring halfway. A ladder leads to the ring. */
	private void dropTower(double a) {
		int[] at = site(a, r - 5);
		int x = at[0], z = at[1], y = s.floor(x, z), top = 20;
		s.around(x, z, -1, 3.4, (px, pz, d) -> {
			s.open(px, pz, y);
			s.set(px, y - 1, pz, d > 2.4 ? "yellow_concrete" : "smooth_stone");
			s.floor(px, pz, y);
		});
		for (int up = 0; up < top; up++) for (int[] side : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) s.set(x + side[0], y + up, z + side[1], up % 6 == 5 ? "shroomlight" : (up / 3) % 2 == 0 ? "orange_concrete" : "white_concrete");
		for (int up = 0; up < 9; up++) s.set(x + 1, y + up, z + 1, "ladder[facing=south]");
		s.around(x, z, 1.3, 3.2, (px, pz, d) -> {
			if (px == x + 1 && pz == z + 1) return;
			s.set(px, y + 8, pz, "blue_concrete");
			if (d > 2.4 && (px + pz & 1) == 0) s.set(px, y + 9, pz, stairs("smooth_quartz", facing(x - px, z - pz)));
		});
		s.around(x, z, -1, 2.3, (px, pz, d) -> s.set(px, y + top, pz, d > 1.4 ? "gold_block" : "orange_concrete"));
		s.set(x, y + top + 1, z, "sea_lantern");
		s.set(x, y + top + 2, z, "lightning_rod[facing=up]");
		s.take(x, z, 4);
	}

	private void stalls(int plaza) {
		int made = 0, most = r < 30 ? 5 : r < 50 ? 10 : 16;
		for (int i = 0; i < 160 && made < most; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, i < 90 ? between(plaza + 3.5, r * 0.62 - 3.5) : between(r * 0.74, r - 4));
			if (!s.free(p[0], p[1], 2.7)) continue;
			int y = s.floor(p[0], p[1]);
			stall(new Place(p[0], y, p[1], lookIn(p[0], p[1])), made);
			s.take(p[0], p[1], 2.9);
			made++;
		}
	}

	/** Open to the south: a counter, something to win or eat, and a striped roof. */
	private void stall(Place p, int kind) {
		String color = BRIGHT[kind % (BRIGHT.length - 1)];
		p.open(-3, 0, -2, 3, 6, 3);
		p.box(-2, -1, -2, 2, -1, 1, "spruce_planks");
		p.floor(-2, -2, 2, 1, 0);
		p.box(-2, 0, -2, 2, 3, 1, (x, y, z) -> {
			boolean side = Math.abs(x) == 2, back = z == -2;
			if (side && (back || z == 1)) return "stripped_birch_log";
			if (back) return y == 3 ? color + "_concrete" : (x & 1) == 0 ? color + "_concrete" : "white_concrete";
			if (side) return y == 0 ? "birch_planks" : null;
			return z == 1 && y == 0 ? x == 0 ? null : "barrel[facing=up]" : null;
		});
		for (int x = -3; x <= 3; x++) {
			String cloth = (x & 1) == 0 ? color + "_wool" : "white_wool";
			p.set(x, 4, -2, cloth);
			p.set(x, 5, -1, cloth);
			p.set(x, 5, 0, cloth);
			p.set(x, 4, 1, cloth);
			p.set(x, 4, 2, cloth);
			p.set(x, 3, 3, (x & 1) == 0 ? color + "_wool" : "white_wool");
		}
		p.set(-1, 3, 1, LAMP);
		p.set(1, 3, 1, LAMP);
		switch (kind % 5) {
			case 0 -> {
				// Targets to throw at.
				for (int x = -1; x <= 1; x++) p.set(x, 1 + (x == 0 ? 1 : 0), -1, "target");
				p.set(-1, 0, -1, "hay_block");
				p.set(1, 0, -1, "hay_block");
				p.set(0, 0, -1, "hay_block");
				p.set(0, 1, -1, "hay_block");
			}
			case 1 -> {
				// Sweets.
				p.set(-1, 1, 1, "cake");
				p.set(1, 1, 1, "cake[bites=2]");
				p.set(-1, 0, -1, "pink_wool");
				p.set(-1, 1, -1, "pink_wool");
				p.set(1, 0, -1, "light_blue_wool");
			}
			case 2 -> {
				// Prizes: toys as big as children.
				p.set(-1, 0, -1, "brown_wool");
				p.set(-1, 1, -1, "jack_o_lantern[facing=south]");
				p.set(1, 0, -1, "yellow_wool");
				p.set(1, 1, -1, "carved_pumpkin[facing=south]");
				p.set(1, 1, 1, "red_candle[candles=3,lit=true]");
			}
			case 3 -> {
				// Popcorn in a glass box.
				p.set(-1, 1, 1, "yellow_stained_glass");
				p.set(-1, 0, -1, "smoker[facing=south,lit=true]");
				p.set(1, 0, -1, "cauldron");
				p.set(1, 1, 1, "potted_dandelion");
			}
			default -> {
				p.set(-1, 0, -1, "melon");
				p.set(1, 0, -1, "pumpkin");
				p.set(-1, 1, 1, "sea_pickle[pickles=3,waterlogged=false]");
				p.set(1, 1, 1, "potted_poppy");
			}
		}
		if (kind % 3 == 0) balloons(p, 3, -2);
	}

	/** Four of them, tied to the back of a stall. */
	private void balloons(Place p, int x, int z) {
		for (int i = 0; i < 3; i++) {
			int bx = x + (i == 1 ? 1 : i == 2 ? -1 : 0), bz = z - (i == 0 ? 0 : 1), up = 7 + i * 2;
			for (int y = i == 0 ? 0 : 6; y < up; y++) if (p.empty(i == 0 ? x : bx, y, i == 0 ? z : bz)) p.set(i == 0 ? x : bx, y, i == 0 ? z : bz, "iron_chain[axis=y]");
			String color = BRIGHT[Math.floorMod(p.x + i * 2, BRIGHT.length - 1)] + "_wool";
			for (int y = 0; y < 3; y++) for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (Math.abs(a) + Math.abs(c) < (y == 1 ? 3 : 2)) p.add(bx + a, up + y, bz + c, color);
		}
	}

	/** Poles around the square, with strings of lamps from one to the next and to the carousel. */
	private void lights(int plaza) {
		int poles = 10;
		for (int i = 0; i < poles; i++) {
			double a = Math.TAU * (i + 0.5) / poles, b = Math.TAU * (i + 1.5) / poles;
			int[] one = s.polar(a, plaza + 1), two = s.polar(b, plaza + 1);
			if (s.toLane(one[0], one[1]) > 0) {
				s.set(one[0], 0, one[1], "polished_blackstone");
				s.column(one[0], 1, 5, one[1], "dark_oak_fence");
				s.set(one[0], 6, one[1], "gold_block");
				s.take(one[0], one[1], 0.8);
			} else s.column(one[0], 5, 6, one[1], "gold_block");
			string(one[0], 6, one[1], two[0], 6, two[1], 1.2);
			string(one[0], 6, one[1], (int) Math.round(Math.cos(a) * 6.6), 7, (int) Math.round(Math.sin(a) * 6.6), 0.8);
		}
	}

	private void string(int x0, int y0, int z0, int x1, int y1, int z1, double sag) {
		int[] n = {0};
		boolean alongX = Math.abs(x1 - x0) > Math.abs(z1 - z0);
		cord(x0, y0, z0, x1, y1, z1, sag, (x, y, z) -> {
			if (!s.empty(x, y, z)) return;
			s.set(x, y, z, "iron_chain[axis=" + (alongX ? "x" : "z") + "]");
			if (n[0]++ % 2 == 0 && s.empty(x, y - 1, z)) s.set(x, y - 1, z, LAMP);
		});
	}

	/** Woods behind the fair, and two balloons with baskets over it. */
	private void scenery() {
		for (int i = 0; i < r * 1.7; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 10.5));
			int y = s.floor(p[0], p[1]);
			if (!s.free(p[0], p[1], 2.3) || !s.solid(p[0], y - 1, p[1])) continue;
			if (chance(0.6)) tree(p[0], y, p[1], "oak", between(6, 9), between(3, 4.3), 0.62, 4, 0, "oak", "oak", "azalea");
			else tree(p[0], y, p[1], "birch", between(8, 11), between(2.6, 3.4), 0.7, 4, 0);
			s.take(p[0], p[1], 2.4);
		}
		for (int i = 0; i < 2; i++) {
			int[] at = s.polar(turn + Math.PI * i + 0.75, r + 5.5);
			airBalloon(at[0], 13 + i * 4, at[1], i == 0 ? new String[] {"red", "yellow", "orange"} : new String[] {"light_blue", "white", "blue"});
		}
	}

	private void airBalloon(int cx, int y, int cz, String[] colors) {
		double wide = 4.6;
		shape(cx - 5, y + 3, cz - 5, cx + 5, y + 14, cz + 5, (x, h, z) -> {
			double up = h - y - 8.5, w = up > 0 ? Math.sqrt(Math.max(0, 1 - up * up / 27)) * wide : wide * (1 + up / 7.5);
			double d = Math.hypot(x - cx, z - cz);
			return w > 0 && d <= w && (d > w - 1.3 || up > 3.6) ? 1 : 0;
		}, (x, h, z) -> colors[Math.floorMod((int) Math.floor((Math.atan2(z - cz, x - cx) + Math.TAU) / Math.TAU * 9), 3)] + "_wool");
		s.box(cx - 1, y, cz - 1, cx + 1, y + 1, cz + 1, (x, h, z) -> h == y ? "spruce_planks" : x != cx || z != cz ? "spruce_trapdoor[facing=" + facing(cx - x, cz - z) + ",half=bottom,open=true]" : "campfire");
		for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) s.column(cx + a, y + 1, y + 2, cz + c, "spruce_fence");
	}

	/** What people leave behind: confetti, and benches to sit on. */
	private void litter() {
		s.sprinkle(0.018, 8, r - 1, (x, y, z) -> {
			if (s.toStart(x, z) > 2 && y == 0) s.set(x, y, z, s.pick("red", "yellow", "light_blue", "lime", "pink", "orange") + "_carpet");
		});
		s.spread(110, 1.6, 12, r - 3, (x, y, z) -> {
			String look = facing(-x, -z);
			boolean along = look.equals("north") || look.equals("south");
			for (int w = -1; w <= 1; w++) {
				int px = x + (along ? w : 0), pz = z + (along ? 0 : w);
				if (s.empty(px, y, pz) && s.solid(px, y - 1, pz)) s.set(px, y, pz, stairs("spruce", opposite(look)));
			}
		});
	}
}
