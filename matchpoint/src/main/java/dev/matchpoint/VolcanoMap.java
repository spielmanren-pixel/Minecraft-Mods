package dev.matchpoint;

/** An island in warm water: beaches with palms, jungle on the slopes, and a crater full of lava on top. */
final class VolcanoMap extends Craft {
	private static final int SEA = -1;
	private final int peak;
	private final double crater, foot, beach;

	VolcanoMap(Sketch s) {
		super(s);
		peak = r < 30 ? 11 : r < 50 ? 17 : 19;
		crater = r < 30 ? 6 : r < 50 ? 8.6 : 12;
		foot = r * (r < 30 ? 0.6 : 0.64);
		beach = r * 0.93;
		s.bottom = -6;
		deep = 14;
	}

	/** How high the mountain is this far from its middle, without anything on it. */
	private double cone(int x, int z, double d) {
		double a = angle(x, z), folds = s.noise(Math.cos(a) * 14, Math.sin(a) * 14, 3.2, 20) * 2.2 + s.rough(x, z, 9, 21) * 1.6;
		double t = Sketch.clamp((foot - d) / (foot - crater - 1), 0, 1);
		return peak * Math.pow(t, 1.3) + folds * Sketch.smooth(t, 0.02, 0.35) * (1 - Sketch.smooth(t, 0.75, 1) * 0.75);
	}

	private double stream(int x, int z) {
		double best = 99, d = Math.hypot(x, z);
		int streams = 3;
		for (int i = 0; i < streams; i++) {
			// Between two starts, winding a little on the way down.
			double a = Math.TAU * (Math.floor(i * s.players / 3.0) + 0.5) / s.players + (s.players < 3 ? i * 2.1 : 0) + Math.sin(d * 0.22 + i * 2) * 0.13;
			best = Math.min(best, Math.abs(Math.IEEEremainder(angle(x, z) - a, Math.TAU)) * d);
		}
		return best;
	}

	void draw() {
		views(2.4);
		land((x, z, d) -> {
			double shore = beach + s.noise(x, z, 8, 22) * r * 0.05 * calm(x, z, 2, 7);
			double rise = Sketch.smooth(shore - d, -5, 4) * 5 - 5;
			double dunes = Math.max(0, s.rough(x, z, 9, 23)) * 1.6 * Sketch.smooth(shore - d, 2, 6) * calm(x, z, 2.5, 7);
			double land = rise + dunes + cone(x, z, d);
			if (d < crater) land = Math.min(land, peak - 5);
			else if (d < foot && stream(x, z) < 1.5 && d > crater) land -= 1.3;
			// Rocks out in the water, and a shallow edge so it doesn't stand like a wall.
			double out = Math.max(0, s.noise(x, z, 6, 24) - 0.5) * 9 * Sketch.smooth(d, r + 3, r + 6);
			return Math.max(land + out, d > edge(x, z) - 3 ? SEA - 1.2 : -5.4 + s.noise(x, z, 6, 25));
		}, this::skin, (x, y, z) -> y < -14 ? fade((-y - 14) / 6.0, "stone", "tuff", "basalt") : Math.hypot(x, z) < foot && y > 0 ? mix(x, y, z, "blackstone", "basalt", "tuff", "deepslate") : y > -7 ? "sandstone" : mix(x, y, z, "stone", "tuff", "andesite", "stone"));
		lava();
		sea(SEA, "water", 0.8);
		reef();
		// Stairs up the mountain, right ahead from every start.
		for (int i = 0; i < s.players; i++) climb(Math.TAU * i / s.players);
		top();
		village();
		green();
		soak(SEA);
		s.glow(9, 5, 9);
	}

	private String skin(int x, int y, int z, double steep) {
		double d = Math.hypot(x, z), up = y + s.cloud(x, y, z, 4, 84) * 3.2;
		if (y < SEA - 1) return s.noise(x, z, 5, 26) > 0.4 ? "gravel" : "sand";
		if (d > foot + 1 || up < 1.6) return d > foot - 4 && s.noise(x, z, 5, 27) > 0.12 && d < beach - 5 && y >= 0 ? "grass_block" : "sand";
		double t = up / peak;
		if (stream(x, z) < 2.6 && d > crater && d < foot) return mix(x, y, z, "magma_block", "blackstone", "basalt", "blackstone", "magma_block");
		if (t < 0.45) return steep > 1.6 ? mix(x, y, z, "tuff", "stone", "mossy_cobblestone", "andesite") : s.noise(x, z, 5, 28) > 0.5 ? "podzol" : "grass_block";
		if (t < 0.62) return mix(x, y, z, "tuff", "coarse_dirt", "andesite", "tuff", "cobbled_deepslate");
		if (t < 0.85) return mix(x, y, z, "cobbled_deepslate", "tuff", "blackstone", "cobbled_deepslate", "basalt");
		return mix(x, y, z, "blackstone", "blackstone", "smooth_basalt", "blackstone", "magma_block");
	}

	/** The lake in the crater, and what runs out of it down to the sea. */
	private void lava() {
		int level = peak - 2;
		s.disc(crater + 1, (x, z, d) -> {
			if (s.floor(x, z) >= level) return;
			for (int y = s.floor(x, z); y < level; y++) s.set(x, y, z, y < level - 3 ? "blackstone" : "lava");
			s.floor(x, z, level);
		});
		s.ring(crater - 1, foot + 3, (x, z, d) -> {
			if (stream(x, z) > 1) return;
			int y = s.floor(x, z);
			if (d < crater + 2.5) {
				// A notch in the rim, where it runs over.
				for (int up = level; up < 27; up++) if (!s.empty(x, up, z)) s.clear(x, up, z);
				s.set(x, level - 1, z, "lava");
				s.set(x, level - 2, z, "blackstone");
				s.floor(x, z, level);
				return;
			}
			if (y < 1) return;
			s.clear(x, y, z);
			s.set(x, y - 1, z, "lava");
			s.set(x, y - 2, z, "blackstone");
		});
		// Falls between the steps of the stream.
		s.ring(crater, foot + 2, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!"lava".equals(s.get(x, y - 1, z))) return;
			for (int[] side : SIDES) {
				int ny = s.floor(x + side[0], z + side[1]);
				if (ny < y - 1 && "lava".equals(s.get(x + side[0], ny - 1, z + side[1]))) for (int up = ny; up < y - 1; up++) if (s.empty(x + side[0], up, z + side[1])) s.set(x + side[0], up, z + side[1], "lava");
			}
		});
		// Where it reached the sea it turned to stone.
		s.ring(foot, beach + 4, (x, z, d) -> {
			if (stream(x, z) > 2.2 + s.noise(x, z, 3, 29) || s.toStart(x, z) < 4) return;
			int y = Math.max(s.floor(x, z), SEA);
			for (int up = s.floor(x, z) - 1; up < y; up++) s.set(x, up, z, mix(x, up, z, "blackstone", "basalt", "magma_block", "obsidian", "blackstone"));
			s.floor(x, z, y);
			if (chance(0.04)) {
				s.set(x, y - 1, z, "magma_block");
			}
		});
	}

	/** A way up with half steps, between low walls of rock. */
	private void climb(double a) {
		int last = 0;
		for (double d = foot + 3; d > crater - 0.5; d -= 0.5) {
			int mx = (int) Math.round(Math.cos(a) * d), mz = (int) Math.round(Math.sin(a) * d);
			double want = Math.min(peak - 1 + 0.0, cone(mx, mz, d));
			int halves = (int) Math.round(Sketch.clamp(want, last / 2.0 - 0.5, last / 2.0 + 0.5) * 2);
			last = halves;
			int y = Math.floorDiv(halves, 2);
			boolean half = Math.floorMod(halves, 2) == 1;
			for (double w = -2; w <= 2; w += 0.5) {
				int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * w), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * w);
				if (Math.abs(w) > 1.6) {
					if (s.floor(x, z) < y && chance(0.4)) s.set(x, y, z, "blackstone_wall");
					continue;
				}
				for (int up = y; up < y + 5; up++) s.clear(x, up, z);
				for (int up = Math.min(y - 1, s.floor(x, z) - 1); up < y; up++) s.set(x, up, z, up == y - 1 ? mix(x, up, z, "polished_blackstone_bricks", "cobbled_deepslate", "tuff", "cracked_polished_blackstone_bricks") : "blackstone");
				if (half) s.set(x, y, z, s.pick("polished_blackstone_brick_slab", "cobbled_deepslate_slab", "blackstone_slab"));
				s.floor(x, z, y);
			}
			if (Math.floorMod((int) (d * 2), 14) == 0) for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * 2.8 * side), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * 2.8 * side), at = Math.max(s.floor(x, z), y);
				s.set(x, at - 1, z, "blackstone");
				s.set(x, at, z, "polished_blackstone_wall");
				s.set(x, at + 1, z, "lantern");
			}
		}
	}

	/** An island in the lava, with a black gate of stone teeth around it and a road to it from every climb. */
	private void top() {
		double isle = r < 30 ? 2.6 : r < 50 ? 3.6 : 5;
		int y = peak - 1;
		s.disc(crater + 1.5, (x, z, d) -> {
			boolean road = false;
			for (int i = 0; i < s.players; i++) road |= beside(x, z, s.players, 0) < 1.4;
			if (d > isle + s.noise(x, z, 3, 30) * 0.5 && !(road && d < crater + 1.5)) return;
			for (int up = y - 6; up < y; up++) s.set(x, up, z, up == y - 1 ? d < isle ? mix(x, up, z, "polished_blackstone_bricks", "polished_blackstone", "gilded_blackstone", "cracked_polished_blackstone_bricks") : mix(x, up, z, "polished_blackstone_bricks", "blackstone", "magma_block", "basalt") : "blackstone");
			for (int up = y; up < y + 5; up++) s.clear(x, up, z);
			s.floor(x, z, y);
		});
		s.set(0, y - 1, 0, "crying_obsidian");
		int teeth = r < 30 ? 6 : 9;
		for (int i = 0; i < teeth; i++) {
			double a = Math.TAU * (i + 0.5) / teeth;
			boolean road = false;
			for (int k = 0; k < s.players; k++) road |= Math.abs(Math.IEEEremainder(a - Math.TAU * k / s.players, Math.TAU)) * isle < 1.7;
			if (road) continue;
			for (int up = 0; up < 5 + i % 3; up++) {
				double out = isle + 0.6 - up * up * 0.045;
				s.set((int) Math.round(Math.cos(a) * out), y + up, (int) Math.round(Math.sin(a) * out), up == 4 + i % 3 ? "blackstone_wall" : mix(i * 5, up, 0, "basalt", "blackstone", "polished_basalt"));
			}
		}
		// The rim is broken and it smokes.
		int smokes = r < 30 ? 6 : 10;
		for (int i = 0; i < smokes; i++) {
			int[] p = s.polar(Math.TAU * (i + s.random.nextDouble()) / smokes, crater + 1.6);
			int at = s.floor(p[0], p[1]);
			if (beside(p[0], p[1], s.players, 0) < 3 || !s.solid(p[0], at - 1, p[1])) continue;
			s.set(p[0], at - 1, p[1], "hay_block");
			s.set(p[0], at, p[1], "campfire[signal_fire=true]");
			boulder(p[0] + 1.4, at, p[1], 1, between(0.8, 2), (a, b, c) -> mix(a, b, c, "blackstone", "basalt", "blackstone"));
			s.set(p[0], at, p[1], "campfire[signal_fire=true]");
		}
		s.heart = y;
		s.take(0, 0, crater + 2);
	}

	/** Coral, kelp and sand in the shallow water. */
	private void reef() {
		String[] corals = {"tube", "brain", "bubble", "fire", "horn"};
		s.spread(34, 1.4, beach + 1, r + 9, (x, y, z) -> {
		});
		for (int i = 0; i < r * 5; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(beach + 1, r + 9));
			int bed = SEA - 1;
			while (bed > -9 && "water".equals(s.get(p[0], bed, p[1]))) bed--;
			if (bed > SEA - 3 || !s.solid(p[0], bed, p[1])) continue;
			String kind = corals[Math.floorMod((int) Math.floor(s.noise(p[0], p[1], 7, 31) * 6 + 9), 5)];
			int size = 1 + s.random.nextInt(3), fb = bed;
			s.around(p[0], p[1], -1, size * 0.8, (x, z, d) -> {
				for (int up = 1; up <= size - d; up++) if ("water".equals(s.get(x, fb + up, z)) && fb + up < SEA - 1) s.set(x, fb + up, z, kind + "_coral_block");
			});
			int over = bed + 1;
			while (s.solid(p[0], over, p[1])) over++;
			if ("water".equals(s.get(p[0], over, p[1]))) s.set(p[0], over, p[1], chance(0.4) ? "sea_pickle[pickles=" + (1 + s.random.nextInt(4)) + ",waterlogged=true]" : kind + "_coral[waterlogged=true]");
		}
		s.ring(beach, r + 11, (x, z, d) -> {
			for (int y = SEA - 2; y > -8; y--) if (s.solid(x, y - 1, z)) {
				if ("water".equals(s.get(x, y, z)) && chance(0.12)) s.set(x, y, z, "seagrass");
				return;
			}
		});
	}

	/** Huts of straw and bamboo on the beach, torches, boats and carved faces. */
	private void village() {
		int want = r < 30 ? 2 : r < 50 ? 4 : 7;
		for (int i = 0, made = 0; i < 120 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(foot + 4, beach - 3));
			int y = s.floor(p[0], p[1]);
			if (y < 0 || y > 2 || !s.free(p[0], p[1], 3.6) || stream(p[0], p[1]) < 6) continue;
			hut(p[0], y, p[1]);
			s.take(p[0], p[1], 4);
			made++;
		}
		for (int i = 0; i < s.players; i++) {
			double a = Math.TAU * i / s.players;
			for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(Math.cos(a) * (foot + 4.5) - Math.sin(a) * 3.2 * side), z = (int) Math.round(Math.sin(a) * (foot + 4.5) + Math.cos(a) * 3.2 * side);
				if (s.toStart(x, z) > 2.5) totem(x, s.floor(x, z), z, lookIn(x, z) + 2);
			}
		}
		// A canoe on the sand.
		for (int i = 0, made = 0; i < 40 && made < 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, beach - 2);
			int y = s.floor(p[0], p[1]);
			if (!s.free(p[0], p[1], 2.6) || y < -1 || y > 0) continue;
			Place q = new Place(p[0], y, p[1], s.random.nextInt(4));
			for (int c = -2; c <= 2; c++) {
				q.set(0, 0, c, "jungle_slab");
				for (int side : new int[] {-1, 1}) if (Math.abs(c) < 2) q.set(side, 0, c, stairs("jungle", side > 0 ? "west" : "east"));
			}
			q.set(0, 1, -3, "jungle_slab");
			q.set(0, 1, 3, "jungle_slab");
			q.set(1, 1, 1, "jungle_trapdoor[facing=south,half=bottom]");
			s.take(p[0], p[1], 3);
			made++;
		}
	}

	private void hut(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.open(-4, 0, -4, 4, 7, 4);
		p.box(-3, -2, -3, 3, -1, 3, (a, b, c) -> b == -1 ? (a + c) % 3 == 0 ? "bamboo_mosaic" : "bamboo_planks" : "sandstone");
		for (int a : new int[] {-3, 3}) for (int c : new int[] {-3, 3}) p.column(a, 0, 3, c, "stripped_jungle_log");
		for (int a = -2; a <= 2; a++) {
			for (int up = 0; up < 3; up++) p.set(a, up, -3, up == 1 && Math.abs(a) == 1 ? "jungle_trapdoor[facing=north,half=bottom,open=true]" : "stripped_bamboo_block");
			if (Math.abs(a) == 2) p.column(a, 0, 1, 3, "bamboo_fence");
		}
		for (int c = -2; c <= 2; c++) for (int side : new int[] {-3, 3}) for (int up = 0; up < 3; up++) if (up != 1 || Math.abs(c) == 2) p.set(side, up, c, "stripped_bamboo_block");
		for (int row = 0; row < 5; row++) for (int a = -4 + row; a <= 4 - row; a++) for (int c = -4 + row; c <= 4 - row; c++) {
			if (Math.max(Math.abs(a), Math.abs(c)) < 3 - row && row < 4) continue;
			p.set(a, 3 + row, c, chance(0.12) ? "bamboo_mosaic" : "hay_block[axis=" + (Math.abs(a) > Math.abs(c) ? "z" : "x") + "]");
		}
		for (int a = -4; a <= 4; a += 2) p.set(a, 2, 4, a == 0 ? "lantern[hanging=true]" : "jungle_trapdoor[facing=south,half=top,open=true]");
		p.set(-2, 0, -2, "barrel[facing=up]");
		p.set(2, 0, -2, s.pick("melon", "barrel[facing=up]", "crafting_table"));
		p.set(2, 0, 0, "orange_carpet");
		p.set(1, 0, 0, "orange_carpet");
		p.set(0, 3, 0, "lantern[hanging=true]");
		p.set(0, 4, 0, "hay_block");
	}

	private void totem(int x, int y, int z, int turn) {
		Place p = new Place(x, y, z, turn);
		String[] paint = {"orange_terracotta", "cyan_terracotta", "yellow_terracotta", "red_terracotta", "lime_terracotta"};
		int first = s.random.nextInt(5);
		p.set(0, -1, 0, "stone");
		for (int i = 0; i < 3; i++) {
			p.set(0, i, 0, i == 1 ? "carved_pumpkin[facing=south]" : paint[(first + i) % 5]);
			if (i == 1) for (int side : new int[] {-1, 1}) p.set(side, i, 0, "jungle_trapdoor[facing=" + (side > 0 ? "east" : "west") + ",half=bottom,open=false]");
		}
		p.set(0, 3, 0, "jungle_fence");
		p.set(0, 4, 0, "lantern");
		s.take(x, z, 1);
	}

	private void green() {
		s.spread(r < 30 ? 30 : 40, 1.5, crater + 6, beach - 1, (x, y, z) -> {
			String ground = s.get(x, y - 1, z);
			if (y < 0 || stream(x, z) < 4) return;
			boolean sand = "sand".equals(ground);
			if (!sand && !"grass_block".equals(ground) && !"podzol".equals(ground)) {
				if (chance(0.3)) boulder(x, y, z, 1.4, 1.3, (a, b, c) -> mix(a, b, c, "blackstone", "tuff", "basalt"));
				return;
			}
			if (sand || chance(0.45)) {
				if (chance(0.75)) palmTree(x, y, z, between(6, 10));
				else boulder(x, y, z, 1.5, 1.1, (a, b, c) -> mix(a, b, c, "sandstone", "andesite", "stone"));
			} else if (chance(0.5)) tree(x, y, z, "jungle", between(6, 9), between(3, 4.2), 0.5, 4, 2);
			else for (int i = 0; i < 3; i++) shrub(x + s.random.nextInt(4) - 2, y, z + s.random.nextInt(4) - 2, between(1.1, 1.7), "jungle", "azalea", "flowering_azalea");
		});
		bloom(0.5, 0.6, crater + 2, beach, "orange_tulip", "red_tulip", "allium", "blue_orchid", "poppy");
		s.sprinkle(0.006, foot, beach, (x, y, z) -> {
			if ("sand".equals(s.get(x, y - 1, z))) s.set(x, y, z, s.pick("dead_bush", "turtle_egg[eggs=3]", "decorated_pot", "short_dry_grass"));
		});
	}
}
