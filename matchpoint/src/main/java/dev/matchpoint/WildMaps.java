package dev.matchpoint;

/** Maps where the land itself is the fight: hills, trees, water and fire. */
final class WildMaps extends Drawn {
	WildMaps(Sketch s) {
		super(s);
	}

	// Frozen Lake

	/** Slippery ice, a ship that got stuck in it, and snowy shores to catch your breath. */
	void frozenLake() {
		double lake = r * 0.66;
		s.ground(r + 2, (x, z, d) -> {
			double shore = Sketch.smooth(d + s.noise(x, z, 9, 1) * 2.5, lake, lake + 6);
			return shore * (1 + (s.noise(x, z, 11, 2) + 0.7) * 1.6) * (0.25 + 0.75 * s.awayFromStarts(x, z, 3, 9));
		}, (x, y, z) -> {
			double d = Math.hypot(x, z) + s.noise(x, z, 9, 1) * 2.5;
			if (d < lake) {
				double crack = Math.abs(s.noise(x, z, 8, 5));
				return crack < 0.05 ? "blue_ice" : s.noise(x, z, 6, 6) > 0.35 ? "ice" : "packed_ice";
			}
			return d < lake + 1.4 ? "packed_ice" : s.noise(x, z, 5, 7) > 0.7 ? "packed_ice" : "snow_block";
		}, (x, y, z) -> Math.hypot(x, z) < lake ? y == -2 ? "packed_ice" : "blue_ice" : y > -3 ? "snow_block" : "stone");
		ship(r < 30 ? 7 : r < 50 ? 10 : 13);
		// Spikes of ice in clusters, and smooth shards in between.
		s.spread(130, 2.2, 5, lake - 2, (x, y, z) -> iceSpike(x, y, z, 3 + s.random.nextInt(r > 30 ? 6 : 4)));
		// Fishing holes with a little hut next to them.
		int huts = Math.max(2, r / 16);
		for (int i = 0; i < huts; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / huts + 0.4, lake * 0.72);
			if (s.free(p[0], p[1], 3)) fishingHut(p[0], 0, p[1]);
		}
		s.spread(75, 2.6, lake + 3, r - 2, (x, y, z) -> {
			if (s.random.nextInt(5) == 0) s.rock(x, y, z, 1.6, (a, b, c) -> b > y ? "snow_block" : s.mostly("stone", 2, "andesite", "cobblestone"));
			else s.pine(x, y, z, "spruce", 6 + s.random.nextInt(5), true);
		});
		igloo();
		s.sprinkle(0.3, lake + 2, r + 1, (x, y, z) -> s.set(x, y, z, "snow[layers=" + (1 + s.random.nextInt(3)) + "]"));
		s.sprinkle(0.03, lake + 2, r, (x, y, z) -> s.set(x, y, z, "spruce_fence"));
		s.sprinkle(0.02, 3, lake - 1, (x, y, z) -> s.set(x, y, z, "snow[layers=1]"));
		// Mountains all around.
		mountains((h, y, n) -> y > 7 + n * 4 ? "snow_block" : y == h - 1 && n > -0.3 ? "snow_block" : n > 0.3 ? "stone" : "andesite", 15, 9);
		s.glow(10, 6, 9);
	}

	// Cherry Grove

	/** Hills to hide behind, a river to cross, and a shrine in the middle that's worth holding. */
	void cherryGrove() {
		double hill = r < 30 ? 3 : 5, terrace = r < 30 ? 6 : 8;
		s.ground(r + 2, (x, z, d) -> {
			double rolling = (s.rough(x, z, 15, 1) + 0.55) * hill;
			double land = Math.max(0, rolling) * s.awayFromStarts(x, z, 3, 9) * Sketch.smooth(d, terrace + 1, terrace + 7);
			return land * Sketch.smooth(river(x, z), 3, 8);
		}, (x, y, z) -> s.noise(x, z, 6, 4) > 0.55 ? s.mostly("moss_block", 3, "grass_block") : "grass_block", (x, y, z) -> y > -3 ? "dirt" : "stone");
		fill(r + 2, (x, z, d) -> river(x, z) < 2.4 && d > terrace + 0.5 && s.toStart(x, z) > 3, 0, 2, "water", (x, y, z) -> s.mostly("gravel", 2, "sand", "clay", "stone"));
		s.ring(terrace, r + 1, (x, z, d) -> {
			double w = river(x, z);
			if (w >= 2.4 && w < 3.6 && s.solid(x, s.floor(x, z) - 1, z)) s.set(x, s.floor(x, z) - 1, z, s.mostly("moss_block", 2, "gravel", "coarse_dirt", "grass_block"));
		});
		// Paths of flat stones from every side to the shrine.
		int paths = 4;
		for (int i = 0; i < paths; i++) {
			double a = Math.TAU * (i + 0.5) / paths;
			int[] far = s.polar(a, r - 3), near = s.polar(a, terrace);
			double bend = (s.random.nextDouble() - 0.5) * 8;
			int mx = (int) ((far[0] + near[0]) / 2.0 - Math.sin(a) * bend), mz = (int) ((far[1] + near[1]) / 2.0 + Math.cos(a) * bend);
			Block stones = (x, y, z) -> s.random.nextInt(4) == 0 ? s.get(x, y, z) : s.mostly("stone_bricks", 2, "andesite", "polished_andesite", "mossy_stone_bricks", "gravel");
			path(near[0], near[1], mx, mz, 1.1, stones);
			path(mx, mz, far[0], far[1], 1.1, stones);
			int[] gate = s.polar(a, r * 0.72);
			if (s.toStart(gate[0], gate[1]) > 6) torii(gate[0], gate[1], Math.abs(Math.cos(a)) < Math.abs(Math.sin(a)));
			if (r >= 34) for (int side : new int[] {-1, 1}) {
				int lx = (int) Math.round(mx - Math.sin(a) * 2.5 * side), lz = (int) Math.round(mz + Math.cos(a) * 2.5 * side);
				if (river(lx, lz) > 4) stoneLantern(lx, s.floor(lx, lz), lz);
			}
		}
		shrine((int) terrace);
		// Bright red bridges where the paths meet the river, and a few more.
		for (double at : new double[] {-0.62, 0.62}) {
			int z = (int) (r * at), x = (int) Math.round(bend(z));
			archBridge(x, z);
		}
		zenGarden();
		s.spread(95, 3, terrace + 4, r - 1, (x, y, z) -> {
			if (river(x, z) < 4) return;
			s.roundTree(x, y, z, "cherry", 7 + s.random.nextInt(3), 3.6 + s.random.nextDouble() * 1.4);
		});
		s.spread(160, 2, terrace + 3, r - 2, (x, y, z) -> {
			if (river(x, z) < 4) return;
			if (s.random.nextInt(3) == 0) stoneLantern(x, y, z);
			else s.rock(x, y, z, 1.5, (a, b, c) -> s.mostly("stone", 2, "mossy_cobblestone", "andesite", "moss_block"));
		});
		// Bamboo along the edge.
		s.ring(r - 5, r + 1, (x, z, d) -> {
			int y = s.floor(x, z);
			if (s.noise(x, z, 7, 14) > 0.35 && s.toStart(x, z) > 5 && river(x, z) > 4 && s.random.nextInt(2) == 0 && s.empty(x, y, z)) s.column(x, y, y + 5 + s.random.nextInt(6), z, "bamboo[age=1,leaves=" + s.pick("small", "none") + "]");
		});
		s.disc(r, (x, z, d) -> {
			if (river(x, z) < 1.8 && d > terrace + 1 && s.random.nextInt(9) == 0 && s.empty(x, 0, z)) s.set(x, 0, z, "lily_pad");
		});
		// Petals lie thick under the trees.
		s.sprinkle(1, terrace + 1, r + 1, (x, y, z) -> {
			boolean shade = false;
			for (int up = 3; up < 14 && !shade; up++) shade = String.valueOf(s.get(x, y + up, z)).startsWith("cherry_leaves");
			String ground = s.get(x, y - 1, z);
			if (s.random.nextInt(shade ? 2 : 12) == 0 && (ground.startsWith("grass") || ground.startsWith("moss"))) s.set(x, y, z, "pink_petals[flower_amount=" + (shade ? 2 + s.random.nextInt(3) : 1) + ",facing=" + s.pick("north", "east", "south", "west") + "]");
		});
		meadow(0.12, terrace + 1, r + 1, "short_grass", "short_grass", "short_grass", "fern", "pink_tulip", "allium", "tall_grass", "lilac");
		// A great white mountain in the north, pink hills everywhere else.
		s.ring(r, r + 14, (x, z, d) -> {
			double off = Math.abs(x) + Math.max(0, z + r) * 0.8;
			double fuji = 27 - off * 0.62, hills = 4 + s.rough(x, z, 14, 60) * 3 + (d - r) * 0.7;
			boolean mountain = z < 0 && fuji > hills;
			int h = (int) Math.round(mountain ? Math.min(fuji, 3 + (d - r) * 3.2) : hills);
			for (int y = s.bottom; y < h; y++) if (y >= h - 4 || d < r + 2) s.add(x, y, z, mountain ? y > 15 + s.noise(x, z, 3, 61) * 2 ? "snow_block" : y > 8 ? s.mostly("andesite", 3, "stone", "tuff") : "stone" : y == h - 1 ? "grass_block" : "dirt");
			if (!mountain && d > r + 3 && s.random.nextInt(26) == 0) s.roundTree(x, h, z, "cherry", 4 + s.random.nextInt(3), 3.6);
		});
		s.glow(10, 5, 10);
	}

	private double bend(double z) {
		return Math.sin(z / (r * 0.42)) * r * 0.34;
	}

	/** How far this is from the middle of the river that winds from north to south, around the shrine. */
	private double river(int x, int z) {
		double middle = bend(z), near = Math.abs(x - middle);
		double slope = Math.cos(z / (r * 0.42)) * 0.34 / 0.42;
		return near / Math.sqrt(1 + slope * slope);
	}

	/** A red gate over a path. */
	private void torii(int x, int z, boolean acrossX) {
		int y = s.floor(x, z);
		int dx = acrossX ? 1 : 0, dz = acrossX ? 0 : 1;
		for (int side : new int[] {-3, 3}) {
			int px = x + dx * side, pz = z + dz * side;
			int foot = s.floor(px, pz);
			s.set(px, foot - 1, pz, "blackstone");
			s.set(px, foot, pz, "blackstone");
			s.column(px, foot + 1, y + 6, pz, "red_concrete");
		}
		String along = acrossX ? "x" : "z";
		for (int i = -3; i <= 3; i++) s.set(x + dx * i, y + 5, z + dz * i, "stripped_mangrove_log[axis=" + along + "]");
		for (int i = -5; i <= 5; i++) {
			int up = Math.abs(i) >= 4 ? 8 : 7;
			s.set(x + dx * i, y + 7, z + dz * i, Math.abs(i) == 5 ? "blackstone_slab[type=top]" : "red_concrete");
			s.set(x + dx * i, y + 8, z + dz * i, up == 8 ? "polished_blackstone" : "blackstone_slab");
		}
		s.set(x, y + 6, z, "gold_block");
		s.set(x + dx * 2, y + 4, z + dz * 2, "lantern[hanging=true]");
		s.set(x - dx * 2, y + 4, z - dz * 2, "lantern[hanging=true]");
		s.take(x + dx * 3, z + dz * 3, 1.5);
		s.take(x - dx * 3, z - dz * 3, 1.5);
		s.take(x, z, 2.5);
	}

	private void stoneLantern(int x, int y, int z) {
		s.set(x, y, z, "chiseled_stone_bricks");
		s.set(x, y + 1, z, "stone_brick_wall");
		s.set(x, y + 2, z, "lantern");
		s.set(x, y + 3, z, "stone_brick_slab");
	}

	/** A round red bridge from west to east. */
	private void archBridge(int x, int z) {
		int half = 5;
		for (int i = -half; i <= half; i++) for (int w = -2; w <= 2; w++) {
			int halves = (int) Math.round((1 - (double) (i * i) / (half * half)) * 4);
			int y = Math.floorDiv(halves - 1, 2);
			if (halves <= 0) {
				if (Math.abs(w) == 2) {
					s.set(x + i, s.floor(x + i, z + w), z + w, "red_concrete");
					s.set(x + i, s.floor(x + i, z + w) + 1, z + w, "blackstone_slab");
				}
				continue;
			}
			s.open(x + i, z + w, 0);
			s.set(x + i, y, z + w, Math.abs(w) == 2 ? "red_concrete" : "mangrove_slab[type=" + (Math.floorMod(halves, 2) == 0 ? "top" : "bottom") + "]");
			if (Math.abs(w) == 2) s.set(x + i, y + 1, z + w, i % 2 == 0 ? "mangrove_fence" : "mangrove_fence");
			s.floor(x + i, z + w, y + 1);
		}
		s.take(x, z, half + 1);
	}

	/** Raked sand with rocks in it. */
	private void zenGarden() {
		for (int attempt = 0; attempt < 80; attempt++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r * 0.55);
			if (!s.free(p[0], p[1], 5) || river(p[0], p[1]) < 9) continue;
			int y = s.floor(p[0], p[1]);
			s.box(p[0] - 5, y - 1, p[1] - 4, p[0] + 5, y - 1, p[1] + 4, (x, b, z) -> {
				s.open(x, z, y);
				for (int up = s.bottom; up < y - 1; up++) s.set(x, up, z, "dirt");
				s.floor(x, z, y);
				if (Math.abs(x - p[0]) == 5 || Math.abs(z - p[1]) == 4) return "polished_andesite";
				double ring = Math.min(Math.hypot(x - p[0] + 2, (z - p[1]) * 1.2), Math.hypot(x - p[0] - 2, (z - p[1] - 1) * 1.2));
				return (int) Math.round(ring) % 2 == 0 ? "smooth_quartz" : "calcite";
			});
			s.rock(p[0] - 2, y, p[1], 1.3, (a, b, c) -> s.mostly("andesite", 1, "stone", "moss_block"));
			s.rock(p[0] + 2, y, p[1] + 1, 0.9, (a, b, c) -> "stone");
			s.set(p[0] + 4, y, p[1] - 3, "azalea");
			s.set(p[0] - 4, y, p[1] + 3, "flowering_azalea");
			s.take(p[0], p[1], 6);
			return;
		}
	}

	/** Two roofs on red pillars, on a terrace with steps on every side. */
	private void shrine(int size) {
		int top = 2;
		s.box(-size, 0, -size, size, top - 1, size, (x, y, z) -> {
			int out = Math.max(Math.abs(x), Math.abs(z));
			if (Math.min(Math.abs(x), Math.abs(z)) > size - 2 && Math.abs(x) + Math.abs(z) > size * 2 - 3) return null;
			s.floor(x, z, top);
			return y == top - 1 ? out == size ? "polished_andesite" : (x + z & 1) == 0 ? "stone_bricks" : "polished_andesite" : s.mostly("stone_bricks", 4, "mossy_stone_bricks", "cracked_stone_bricks");
		});
		for (int side = 0; side < 4; side++) for (int w = -2; w <= 2; w++) for (int step = 0; step < top; step++) {
			int far = size + top - step;
			int x = side == 0 ? far : side == 1 ? -far : w, z = side == 2 ? far : side == 3 ? -far : w;
			for (int y = 0; y < step; y++) s.set(x, y, z, "stone_bricks");
			s.set(x, step, z, stairs("stone_brick", facing(-x, -z)));
			s.floor(x, z, step + 1);
		}
		int post = size - 3;
		for (int[] c : new int[][] {{-post, -post}, {post, -post}, {-post, post}, {post, post}}) {
			s.set(c[0], top, c[1], "polished_blackstone");
			s.column(c[0], top + 1, top + 5, c[1], "red_concrete");
		}
		roof(post + 2, top + 6, "deepslate_tile", 3);
		int upper = post - 1;
		s.box(-upper, top + 8, -upper, upper, top + 10, upper, (x, y, z) -> {
			boolean cx = Math.abs(x) == upper, cz = Math.abs(z) == upper;
			if (!cx && !cz) return y == top + 8 ? "spruce_planks" : null;
			return cx && cz ? "red_concrete" : y == top + 9 && (x + z) % 2 == 0 ? "ochre_froglight" : "stripped_birch_log";
		});
		roof(upper + 2, top + 11, "deepslate_tile", upper + 2);
		s.set(0, top + 11 + (upper + 3), 0, "gold_block");
		s.set(0, top + 12 + (upper + 3), 0, "lightning_rod");
		for (int[] c : new int[][] {{-post + 1, 0}, {post - 1, 0}, {0, -post + 1}, {0, post - 1}}) s.set(c[0], top + 5, c[1], "lantern[hanging=true]");
		// A bell in the middle, and lamps and flower pots around it.
		s.set(0, top, 0, "gold_block");
		s.set(0, top + 1, 0, "bell[attachment=floor]");
		for (int[] c : new int[][] {{-size + 1, -3}, {-size + 1, 3}, {size - 1, -3}, {size - 1, 3}, {-3, -size + 1}, {3, -size + 1}, {-3, size - 1}, {3, size - 1}}) if (s.random.nextInt(4) > 0) stoneLantern(c[0], top, c[1]);
		s.take(0, 0, size + top + 1.5);
	}

	/** A roof that curves out: steps of stairs, flatter at the edge. */
	private void roof(int half, int y, String block, int rows) {
		for (int row = 0; row < rows; row++) {
			int out = half - row, up = y + row;
			for (int a = -out; a <= out; a++) {
				s.set(a, up, -out, stairs(block, "south"));
				s.set(a, up, out, stairs(block, "north"));
				if (Math.abs(a) < out) {
					s.set(-out, up, a, stairs(block, "east"));
					s.set(out, up, a, stairs(block, "west"));
				}
			}
			if (row == 0) for (int cx : new int[] {-out, out}) for (int cz : new int[] {-out, out}) {
				s.set(cx, up, cz, block + "s");
				s.set(cx, up + 1, cz, block + "_slab");
			}
		}
		int left = half - rows;
		if (left >= 0) s.box(-left, y + rows - 1, -left, left, y + rows - 1, left, block + "s");
	}

	// Jungle

	/** You rarely see far down here. Up in the trees and on the temple you do. */
	void jungle() {
		int base = r < 30 ? 8 : r < 50 ? 11 : 13;
		s.ground(r + 2, (x, z, d) -> (s.rough(x, z, 12, 1) + 0.4) * 4 * s.awayFromStarts(x, z, 3, 9) * Sketch.smooth(d, base + 1, base + 6) * Sketch.smooth(brook(x, z), 2.5, 7), (x, y, z) -> {
			double n = s.noise(x, z, 5, 3);
			return n > 0.4 ? "moss_block" : n < -0.5 ? "podzol" : s.mostly("grass_block", 9, "coarse_dirt", "rooted_dirt");
		}, (x, y, z) -> y > -3 ? "dirt" : "stone");
		fill(r + 2, (x, z, d) -> brook(x, z) < 1.9 && s.toStart(x, z) > 3, 0, 2, "water", (x, y, z) -> s.mostly("mud", 2, "gravel", "clay", "moss_block"));
		temple(base);
		// Giant trees with a hut in the crown of each, joined by hanging bridges.
		int giants = r < 30 ? 3 : r < 50 ? 4 : 6, deck = 8;
		double turn = s.random.nextDouble();
		int[][] at = new int[giants][];
		for (int i = 0; i < giants; i++) for (int attempt = 0; attempt < 40; attempt++) {
			double a = Math.TAU * (i + turn + (s.random.nextDouble() - 0.5) * 0.4) / giants;
			at[i] = s.polar(a, r * (0.56 + s.random.nextDouble() * 0.06));
			if (brook(at[i][0], at[i][1]) > 5 && s.toStart(at[i][0], at[i][1]) > 5) break;
		}
		for (int[] p : at) {
			int y = s.floor(p[0], p[1]);
			giantTree(p[0], y, p[1], "jungle", 15 + s.random.nextInt(4), r < 30 ? 6 : 7.5);
			s.take(p[0], p[1], 4.5);
		}
		for (int i = 0; i < giants; i++) {
			int[] a = at[i], b = at[(i + 1) % giants];
			double far = Math.hypot(b[0] - a[0], b[1] - a[1]), dx = (b[0] - a[0]) / far, dz = (b[1] - a[1]) / far;
			hangingBridge(a[0] + dx * 3, deck, a[1] + dz * 3, b[0] - dx * 3, deck, b[1] - dz * 3, 1, Math.min(2.5, far / 12), "jungle", true);
		}
		for (int[] p : at) {
			treehouse(p[0], deck, p[1]);
			// And one straight to the temple.
			double far = Math.hypot(p[0], p[1]);
			if (p == at[0] || p == at[giants / 2]) hangingBridge(p[0] - p[0] / far * 3, deck, p[1] - p[1] / far * 3, p[0] / far * (base * 0.42), deck, p[1] / far * (base * 0.42), 1, 1.5, "jungle", true);
		}
		s.spread(46, 2, base + 5, r, (x, y, z) -> {
			if (brook(x, z) < 3) return;
			switch (s.random.nextInt(6)) {
				case 0, 1, 2 -> s.roundTree(x, y, z, "jungle", 6 + s.random.nextInt(5), 2.6 + s.random.nextDouble());
				case 3 -> s.bush(x, y, z, "jungle_leaves", 1.9);
				case 4 -> ruin(x, y, z);
				default -> s.rock(x, y, z, 1.6, (a, b, c) -> s.mostly("mossy_cobblestone", 3, "cobblestone", "moss_block"));
			}
		});
		// Stone heads that have been watching this place for ages.
		s.spread(700, 3, base + 5, r - 4, this::stoneHead);
		s.sprinkle(1, base + 2, r + 1, (x, y, z) -> {
			if (s.noise(x, z, 6, 15) > 0.42 && s.toStart(x, z) > 4 && s.random.nextInt(3) == 0) s.column(x, y, y + 5 + s.random.nextInt(6), z, "bamboo[age=1,leaves=small]");
		});
		meadow(0.5, base + 1, r + 1, "short_grass", "fern", "fern", "tall_grass", "large_fern", "fern", "big_dripleaf", "azalea", "melon", "blue_orchid", "firefly_bush");
		s.sprinkle(0.05, base, r, (x, y, z) -> s.set(x, y, z, "moss_carpet"));
		s.disc(r, (x, z, d) -> {
			if (brook(x, z) < 1.4 && s.random.nextInt(8) == 0 && s.empty(x, 0, z)) s.set(x, 0, z, "lily_pad");
		});
		vines(0.045, r + 1, 5);
		// Green cliffs with waterfalls around it all.
		s.ring(r, r + 14, (x, z, d) -> {
			double high = 9 + s.rough(x, z, 16, 60) * 7;
			boolean fall = beside(x, z, 5, 0.3) < 1.6;
			int h = (int) Math.round(Math.min(high, 2 + (d - r) * 2.6));
			if (fall) h = d < r + 4 ? 0 : (int) Math.round(high) - 1;
			for (int y = s.bottom; y < h; y++) if (y >= h - 5 || d < r + 6) s.add(x, y, z, y == h - 1 ? s.mostly("grass_block", 3, "moss_block") : y > h - 3 ? "dirt" : s.mostly("stone", 3, "mossy_cobblestone", "andesite", "moss_block"));
			if (fall && d >= r + 3 && d < r + 4.2) for (int y = -1; y < high - 1; y++) s.set(x, y, z, "water");
			else if (fall && d < r + 4) s.set(x, -1, z, "water");
			else if (d > r + 4 && s.random.nextInt(22) == 0) s.roundTree(x, h, z, "jungle", 4 + s.random.nextInt(5), 3.4);
		});
		s.glow(9, 4, 10);
	}

	private double brook(int x, int z) {
		double t = x * 0.8 + z * 0.6, off = -x * 0.6 + z * 0.8;
		return Math.abs(off - r * 0.4 - Math.sin(t / (r * 0.3)) * r * 0.13);
	}

	/** A stepped pyramid, overgrown, hollow, with stairs on two sides and an altar on top. */
	private void temple(int base) {
		int tiers = base / 2, high = 8;
		Block stone = (x, y, z) -> s.mostly("mossy_stone_bricks", 3, "stone_bricks", "cracked_stone_bricks", "mossy_cobblestone", "cobblestone");
		for (int tier = 0; tier < 4; tier++) {
			int half = (int) Math.round(base - tier * (base * 0.62 / 3.0)), from = tier * 2;
			s.box(-half, from, -half, half, from + 1, half, (x, y, z) -> {
				int out = Math.max(Math.abs(x), Math.abs(z));
				s.floor(x, z, y + 1);
				if (out < half - 2 && y < 6 && out < base - 4 && y >= 0) return "";
				if (y == from + 1 && out == half) return s.random.nextInt(4) == 0 ? "mossy_stone_brick_slab" : stone.at(x, y, z);
				if (y == from && out == half && (x + z & 3) == 0) return "chiseled_stone_bricks";
				return stone.at(x, y, z);
			});
		}
		// The room inside: pillars, treasure and a skylight.
		int in = base - 4;
		s.box(-in + 1, 0, -in + 1, in - 1, 5, in - 1, (x, y, z) -> "");
		s.disc(base * 2, (x, z, d) -> {
			for (int y = -1; y < 9; y++) if ("".equals(s.get(x, y, z))) s.clear(x, y, z);
		});
		int roomTop = 5;
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
			s.column(c[0], 0, roomTop, c[1], "chiseled_stone_bricks");
			s.set(c[0], 2, c[1], "mossy_stone_bricks");
		}
		s.set(0, 0, 0, "gold_block");
		s.set(0, 1, 0, "lantern");
		s.light(0, 3, 0, 13);
		// Doorways west and east, the stairs north and south.
		for (int side : new int[] {-1, 1}) for (int out = 1; out <= base + 1; out++) for (int w = -1; w <= 1; w++) for (int y = 0; y < 3; y++) if (Math.abs(w) < 1 || y < 3) s.clear(side * out, y, w);
		for (int side : new int[] {-1, 1}) {
			for (int step = 0; step < high; step++) {
				int z = side * (base + 1 - step);
				for (int w = -2; w <= 2; w++) {
					s.set(w, step, z, stairs(s.random.nextInt(3) == 0 ? "stone_brick" : "mossy_stone_brick", side > 0 ? "north" : "south"));
					for (int y = Math.max(0, step - 2); y < step; y++) s.set(w, y, z, stone.at(w, y, z));
					for (int up = step + 1; up < step + 4; up++) s.clear(w, up, z);
					s.floor(w, z, step + 1);
				}
				for (int w : new int[] {-3, 3}) s.set(w, step, z, step % 3 == 0 ? "chiseled_stone_bricks" : "mossy_stone_bricks");
			}
		}
		int top = (int) Math.round(base * 0.38);
		for (int[] c : new int[][] {{-top, -top}, {top, -top}, {-top, top}, {top, top}}) {
			s.column(c[0], high, high + 4, c[1], "mossy_stone_bricks");
			s.set(c[0], high + 3, c[1], "chiseled_stone_bricks");
		}
		for (int a = -top; a <= top; a++) for (int c : new int[] {-top, top}) {
			s.set(a, high + 5, c, "mossy_stone_brick_slab");
			s.set(c, high + 5, a, "mossy_stone_brick_slab");
		}
		s.set(0, high, 0, "emerald_block");
		s.set(0, high + 1, 0, "stone_brick_wall");
		s.set(0, high + 2, 0, "lantern");
		s.blob(-top, high + 5, -top, 2.6, 1.8, 2.6, 0.7, (a, b, c) -> "jungle_leaves[persistent=true]", false);
		s.take(0, 0, base + 3);
	}

	private void treehouse(int x, int deck, int z) {
		s.around(x, z, -1, 4.2, (a, c, d) -> {
			if (Sketch.name(String.valueOf(s.get(a, deck - 1, c))).equals("jungle_log")) return;
			for (int y = deck; y < deck + 3; y++) if (String.valueOf(s.get(a, y, c)).contains("leaves")) s.clear(a, y, c);
			s.set(a, deck - 1, c, d > 3.4 ? "stripped_jungle_log[axis=" + (Math.abs(a - x) > Math.abs(c - z) ? "z" : "x") + "]" : "jungle_slab[type=top]");
		});
		// The rail leaves gaps where bridges arrive.
		s.around(x, z, 3.4, 4.2, (a, c, d) -> {
			boolean bridge = false;
			for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) bridge |= String.valueOf(s.get(a + i, deck - 1, c + k)).startsWith("jungle_slab[type=bottom") || Math.hypot(a + i - x, c + k - z) > 4.2 && String.valueOf(s.get(a + i, deck - 1, c + k)).startsWith("jungle_slab");
			if (!bridge && s.empty(a, deck, c)) s.set(a, deck, c, "jungle_fence");
		});
		int down = s.floor(x, z);
		for (int y = down; y < deck; y++) {
			s.set(x + 2, y, z, "ladder[facing=east]");
			if (y > down && !s.empty(x + 3, y, z) && !s.solid(x + 3, y, z)) s.clear(x + 3, y, z);
		}
		s.clear(x + 2, deck, z);
		s.set(x - 1, deck, z + 2, "barrel[facing=up]");
		s.set(x - 1, deck, z - 1, "lantern");
	}

	private void ruin(int x, int y, int z) {
		boolean alongX = s.random.nextBoolean();
		int half = 2 + s.random.nextInt(2);
		for (int i = -half; i <= half; i++) {
			int px = x + (alongX ? i : 0), pz = z + (alongX ? 0 : i), up = 1 + s.random.nextInt(4), foot = s.floor(px, pz);
			for (int b = 0; b < up; b++) if (!(i == 0 && b < 2)) s.set(px, foot + b, pz, s.mostly("mossy_stone_bricks", 2, "mossy_cobblestone", "cracked_stone_bricks"));
			if (s.random.nextInt(2) == 0) s.set(px, foot + up, pz, "mossy_stone_brick_slab");
		}
	}

	private void stoneHead(int x, int y, int z) {
		String front = facing(-x, -z);
		int fx = front.equals("east") ? 1 : front.equals("west") ? -1 : 0, fz = front.equals("south") ? 1 : front.equals("north") ? -1 : 0;
		int sx = Math.abs(fz), sz = Math.abs(fx);
		for (int up = -1; up < 6; up++) for (int w = -1; w <= 1; w++) for (int back = -1; back <= 1; back++) {
			if (up == 5 && (w != 0 || back == 1)) continue;
			s.set(x + sx * w - fx * back, y + up, z + sz * w - fz * back, s.mostly("mossy_cobblestone", 2, "stone", "cobblestone", "andesite"));
		}
		// Brow, eyes and a long nose.
		for (int w = -1; w <= 1; w++) s.set(x + sx * w + fx * 2, y + 4, z + sz * w + fz * 2, "mossy_cobblestone_slab[type=bottom]");
		for (int w : new int[] {-1, 1}) s.set(x + sx * w + fx, y + 3, z + sz * w + fz, "polished_blackstone");
		s.set(x + fx * 2, y + 3, z + fz * 2, "stone");
		s.set(x + fx * 2, y + 2, z + fz * 2, "mossy_cobblestone");
		for (int w = -1; w <= 1; w++) s.set(x + sx * w + fx * 2, y, z + sz * w + fz * 2, "mossy_cobblestone_slab");
	}

	// Volcano

	/** An island with beaches all around. The way up is steep, and whoever holds the top sees everyone. */
	void volcano() {
		double beach = r * 0.7, crater = Math.max(6, r * 0.2), high = r < 30 ? 9 : r < 50 ? 14 : 18;
		s.ground(r + 14, (x, z, d) -> {
			if (d > r + 2) return -3;
			double wobble = d + s.noise(x, z, 10, 1) * r * 0.05;
			double cone = Math.pow(Sketch.clamp((beach - wobble) / (beach - crater), 0, 1), 1.25) * high;
			double ridges = Math.abs(s.noise(angle(x, z) * 4, 3, 1, 2)) * Sketch.smooth(cone, 1, 5) * 1.6;
			double inside = d < crater + 1.5 ? Sketch.smooth(d, crater - 1.5, crater + 1.5) : 1;
			double shore = Sketch.smooth(wobble, r * 0.89, r * 0.97) * 4 * s.awayFromStarts(x, z, 3, 7);
			return (cone - ridges + s.noise(x, z, 5, 3) * 0.6 * Sketch.smooth(cone, 0.5, 3)) * inside - shore;
		}, (x, y, z) -> {
			double d = Math.hypot(x, z);
			if (d > r + 2) return "sand";
			double n = s.noise(x, z, 4, 5);
			if (y < 0) return d > r * 0.66 && n < 0.75 ? "sand" : n > 0.2 ? "grass_block" : "sand";
			if (y < high * 0.3) return n > 0.3 ? "moss_block" : n < -0.4 ? "coarse_dirt" : "grass_block";
			if (y < high * 0.5) return s.mostly("tuff", 2, "coarse_dirt", "andesite", "gravel");
			return s.mostly(n > 0 ? "basalt" : "blackstone", 4, "smooth_basalt", "blackstone", y > high * 0.75 && n > 0.45 ? "magma_block" : "tuff");
		}, (x, y, z) -> y < -1 ? "sandstone" : y < high * 0.35 ? "tuff" : s.mostly("blackstone", 2, "basalt"));
		// The sea.
		s.disc(r + 14, (x, z, d) -> {
			for (int y = s.floor(x, z); y < 0; y++) if (d > r * 0.6) s.add(x, y, z, "water");
		});
		// The lake of lava at the top, and streams that run down from it.
		int rim = (int) Math.round(high) - 3;
		s.disc(crater + 0.5, (x, z, d) -> {
			for (int y = s.bottom; y < rim - 3; y++) s.set(x, y, z, "blackstone");
			s.open(x, z, rim - 3);
			s.set(x, rim - 3, z, "magma_block");
			s.set(x, rim - 2, z, "lava");
			s.set(x, rim - 1, z, "lava");
			s.floor(x, z, rim);
		});
		int streams = r < 30 ? 2 : 3;
		double turn = s.random.nextDouble() * Math.TAU;
		// An island of dark glass in the middle of it, and two ways to get there.
		s.disc(3.4, (x, z, d) -> {
			for (int y = rim - 4; y < rim; y++) s.set(x, y, z, y == rim - 1 ? s.mostly("obsidian", 2, "blackstone", "crying_obsidian", "basalt") : "blackstone");
			s.floor(x, z, rim);
		});
		for (int side = 0; side < 2; side++) {
			double a = turn + Math.PI / streams + Math.PI * side;
			s.bridge(0, rim, 0, (int) Math.round(Math.cos(a) * (crater + 1.5)), Math.max(rim, s.floor((int) Math.round(Math.cos(a) * (crater + 1.5)), (int) Math.round(Math.sin(a) * (crater + 1.5)))), (int) Math.round(Math.sin(a) * (crater + 1.5)), 1, (x, y, z) -> s.mostly("basalt", 2, "blackstone"), null);
		}
		s.heart = rim;
		for (int i = 0; i < streams; i++) {
			double a = turn + Math.TAU * i / streams, bends = s.random.nextDouble() * 3;
			for (double d = crater - 1; d < beach + 2; d += 0.4) {
				double b = a + Math.sin(d * 0.22 + bends) * 0.16;
				int x = (int) Math.round(Math.cos(b) * d), z = (int) Math.round(Math.sin(b) * d);
				double wide = 1.1 + Sketch.smooth(d, beach * 0.7, beach) * 0.8;
				s.around(x, z, -1, wide + 1.2, (p, q, off) -> {
					int y = s.floor(p, q);
					if (Math.hypot(p, q) < crater + 0.5) return;
					String now = String.valueOf(s.get(p, y - 1, q));
					if (off <= wide) {
						if (s.toStart(p, q) < 5) return;
						s.set(p, y - 1, q, "lava");
						s.set(p, y - 2, q, "magma_block");
					} else if (!now.startsWith("lava")) s.set(p, y - 1, q, s.mostly("magma_block", 1, "obsidian", "basalt", "blackstone", "crying_obsidian"));
				});
			}
			// Somewhere to cross.
			double cross = beach * 0.55, b = a + Math.sin(cross * 0.22 + bends) * 0.16;
			int[] p = s.polar(b, cross);
			double tx = -Math.sin(b), tz = Math.cos(b);
			int ya = s.floor((int) Math.round(p[0] + tx * 4), (int) Math.round(p[1] + tz * 4)), yb = s.floor((int) Math.round(p[0] - tx * 4), (int) Math.round(p[1] - tz * 4));
			hangingBridge(p[0] + tx * 4, ya + 1, p[1] + tz * 4, p[0] - tx * 4, yb + 1, p[1] - tz * 4, 1, -0.4, "dark_oak", true);
		}
		// Smoke out of the crater, and a broken lookout on the rim.
		for (int i = 0; i < 4; i++) {
			int[] p = s.polar(turn + Math.TAU * (i + 0.5) / 4, crater + 2.4);
			int y = s.floor(p[0], p[1]);
			s.set(p[0], y, p[1], i == 0 ? "obsidian" : "campfire[signal_fire=true]");
			if (i == 0) s.column(p[0], y, y + 3, p[1], "obsidian");
		}
		// Black trees high up, palms on the beach, green in between.
		s.spread(70, 1.8, crater + 5, beach * 0.62, (x, y, z) -> {
			if (s.random.nextInt(3) == 0) s.deadTree(x, y, z, "dark_oak_log", 4 + s.random.nextInt(3));
			else s.rock(x, y, z, 1.5, (a, b, c) -> s.mostly("basalt", 2, "blackstone", "magma_block", "smooth_basalt"));
		});
		s.spread(38, 2, beach * 0.68, beach + 1, (x, y, z) -> {
			switch (s.random.nextInt(4)) {
				case 0 -> s.bush(x, y, z, "jungle_leaves", 1.8);
				case 1 -> s.rock(x, y, z, 1.5, (a, b, c) -> s.mostly("mossy_cobblestone", 2, "tuff", "moss_block"));
				default -> s.palm(x, y, z, 6 + s.random.nextInt(4));
			}
		});
		s.spread(75, 2, beach + 2, r * 0.9, (x, y, z) -> {
			switch (s.random.nextInt(5)) {
				case 0 -> crates(x, y, z);
				case 1 -> beachHut(x, y, z);
				case 2 -> rowBoat(x, y, z);
				default -> s.palm(x, y, z, 5 + s.random.nextInt(4));
			}
		});
		meadow(0.35, beach * 0.5, beach + 2, "short_grass", "fern", "fern", "tall_grass", "large_fern", "poppy", "blue_orchid", "allium");
		s.sprinkle(0.012, beach, r, (x, y, z) -> s.set(x, y, z, s.pick("dead_bush", "sea_pickle", "dead_bush")));
		vines(0.01, beach, 3);
		// Little islands on the horizon.
		for (int i = 0; i < 7; i++) {
			int[] p = s.polar(Math.TAU * (i + s.random.nextDouble() * 0.6) / 7, r + 9);
			double size = 2.5 + s.random.nextDouble() * 2.5;
			s.blob(p[0], -1, p[1], size, 1.4 + size * 0.5, size, 0.2, (x, y, z) -> y < 0 ? "sand" : y < 1 ? "grass_block" : s.mostly("stone", 2, "mossy_cobblestone"), true);
			s.palm(p[0] + 1, (int) (0.4 + size * 0.5), p[1], 5);
		}
		s.glow(10, 5, 9);
	}

	private void beachHut(int x, int y, int z) {
		for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) s.column(x + c[0], y, y + 2, z + c[1], "bamboo_block");
		for (int ring = 0; ring < 3; ring++) for (int a = -3 + ring; a <= 3 - ring; a++) {
			s.set(x + a, y + 3 + ring, z - 3 + ring, stairs("bamboo_mosaic", "south"));
			s.set(x + a, y + 3 + ring, z + 3 - ring, stairs("bamboo_mosaic", "north"));
			if (Math.abs(a) < 3 - ring) {
				s.set(x - 3 + ring, y + 3 + ring, z + a, stairs("bamboo_mosaic", "east"));
				s.set(x + 3 - ring, y + 3 + ring, z + a, stairs("bamboo_mosaic", "west"));
			}
		}
		s.set(x, y + 6, z, "bamboo_mosaic_slab");
		s.set(x, y + 5, z, "bamboo_planks");
		s.set(x, y + 4, z, "lantern[hanging=true]");
		s.set(x - 1, y, z + 1, "barrel[facing=up]");
		s.set(x + 1, y, z + 1, "bamboo_slab");
	}

	/** A small boat somebody pulled up here. */
	void rowBoat(int x, int y, int z) {
		boolean alongX = s.random.nextBoolean();
		for (int i = -2; i <= 2; i++) for (int w = -1; w <= 1; w++) {
			int px = x + (alongX ? i : w), pz = z + (alongX ? w : i);
			if (Math.abs(i) == 2) {
				if (w == 0) s.set(px, y, pz, stairs("spruce", alongX ? i > 0 ? "east" : "west" : i > 0 ? "south" : "north"));
			} else if (w == 0) s.set(px, y, pz, i == 0 ? "oak_slab" : "spruce_slab");
			else s.set(px, y, pz, stairs("spruce", alongX ? w > 0 ? "south" : "north" : w > 0 ? "east" : "west"));
		}
	}

	// Canyon

	/** Tall mesas over a dry river, joined by ropes and planks. Bring a bow. */
	void canyon() {
		double[] tops = {0};
		int count = r < 30 ? 4 : r < 50 ? 6 : 10;
		double[][] mesas = new double[count][];
		double turn = s.random.nextDouble();
		for (int i = 0; i < count; i++) {
			boolean inner = r >= 30 && i % 3 == 0;
			double a = Math.TAU * (i + turn * 0.4) / count, d = r * (inner ? 0.3 : 0.52), size = (r < 30 ? 4.5 : 5.5) + s.random.nextDouble() * 2.2;
			mesas[i] = new double[] {Math.cos(a) * d, Math.sin(a) * d, size, 6 + s.random.nextInt(r < 30 ? 3 : 5), a};
		}
		java.util.function.ToDoubleBiFunction<Integer, Integer> land = (x, z) -> {
			double height = Math.max(0, s.rough(x, z, 13, 1) * 2.4) * Sketch.smooth(gorge(x, z), 3.5, 8);
			for (double[] m : mesas) {
				double d = Math.hypot(x - m[0], z - m[1]) + s.noise(x, z, 3.5, 7) * 1.5;
				double wall = 1 - Sketch.smooth(d, m[2], m[2] + 1.6);
				double mid = d < m[2] + 3 ? (1 - Sketch.smooth(d, m[2] + 1.6, m[2] + 3)) * m[3] * 0.45 : 0;
				height = Math.max(height, Math.max(wall * m[3], mid));
			}
			return height * s.awayFromStarts(x, z, 3, 7);
		};
		s.ground(r + 2, (x, z, d) -> land.applyAsDouble(x, z), (x, y, z) -> y < 1 ? s.noise(x, z, 5, 4) > 0.3 ? "red_sand" : s.mostly("red_sand", 3, "orange_terracotta", "terracotta", "red_sandstone") : strata(x, y, z), this::strata);
		fill(r + 2, (x, z, d) -> gorge(x, z) < 2.2 && s.toStart(x, z) > 3, 0, 1, "water", (x, y, z) -> s.mostly("red_sand", 2, "gravel", "clay", "terracotta"));
		s.disc(r + 1, (x, z, d) -> {
			double g = gorge(x, z);
			if (g >= 2.2 && g < 3.6 && s.floor(x, z) == 0) s.set(x, -1, z, s.mostly("coarse_dirt", 1, "red_sand", "packed_mud"));
			if (g >= 2.2 && g < 3.4 && s.floor(x, z) == 0 && s.random.nextInt(4) == 0 && s.toStart(x, z) > 3) s.column(x, 0, s.random.nextInt(3), z, "sugar_cane");
		});
		// A ramp up every mesa: carved steps that go around it.
		for (double[] m : mesas) {
			int high = (int) m[3];
			double from = m[4] + Math.PI * (0.7 + s.random.nextDouble() * 0.6), round = 1 / (m[2] + 2.2);
			for (int step = 0; step < high * 2; step++) for (double out = m[2] + 0.4; out <= m[2] + 3.2; out += 0.5) for (double part = 0; part < 1; part += 0.5) {
				double a = from + (step + part) * round;
				int x = (int) Math.round(m[0] + Math.cos(a) * out), z = (int) Math.round(m[1] + Math.sin(a) * out), y = Math.floorDiv(step, 2);
				if (s.toStart(x, z) < 3) continue;
				for (int up = y + 1; up < y + 4; up++) s.clear(x, up, z);
				for (int b = Math.min(0, s.floor(x, z)); b < y; b++) s.set(x, b, z, strata(x, b, z));
				s.set(x, y, z, "red_sandstone" + (step % 2 == 0 ? "_slab[type=bottom]" : ""));
				s.floor(x, z, y + 1);
			}
			s.take(m[0], m[1], m[2] + 3);
		}
		// Rope bridges from top to top.
		for (int i = 0; i < count; i++) {
			double[] a = mesas[i], b = mesas[(i + 1) % count];
			double far = Math.hypot(b[0] - a[0], b[1] - a[1]), dx = (b[0] - a[0]) / far, dz = (b[1] - a[1]) / far;
			if (far > r * 0.8) continue;
			hangingBridge(a[0] + dx * (a[2] - 0.5), a[3], a[1] + dz * (a[2] - 0.5), b[0] - dx * (b[2] - 0.5), b[3], b[1] - dz * (b[2] - 0.5), 1, 1.2, "spruce", true);
			int x = (int) Math.round(a[0]), z = (int) Math.round(a[1]), y = (int) a[3];
			if (i % 3 == 0) lookout(x, y, z);
			else if (i % 3 == 1) {
				crates(x, y, z);
				s.set(x - 2, y, z + 1, "campfire");
			} else s.deadTree(x, y, z, "acacia_log", 4);
		}
		arch();
		s.spread(75, 1.8, 6, r - 1, (x, y, z) -> {
			if (gorge(x, z) < 3.5 || y > 3) return;
			switch (s.random.nextInt(5)) {
				case 0, 1 -> cactus(x, y, z);
				case 2 -> s.deadTree(x, y, z, "acacia_log", 3 + s.random.nextInt(2));
				case 3 -> {
					crates(x, y, z);
					for (int i = -3; i <= 3; i++) if (s.floor(x + i, z + 2) == y && s.empty(x + i, y, z + 2)) s.set(x + i, y, z + 2, "rail[shape=east_west]");
				}
				default -> s.rock(x, y, z, 1.8, (a, b, c) -> s.mostly("red_sandstone", 2, "terracotta", "orange_terracotta"));
			}
		});
		s.sprinkle(0.025, 4, r + 1, (x, y, z) -> s.set(x, y, z, s.pick("dead_bush", "dead_bush", "short_dry_grass", "tall_dry_grass")));
		mountains((h, y, n) -> strata((int) (n * 4), y, 0), 17, 8);
		s.glow(10, 5, 8);
	}

	/** The dry river through the middle, with a little water left in it. */
	private double gorge(int x, int z) {
		return Math.abs(z - Math.sin(x / (r * 0.32)) * r * 0.18);
	}

	/** Bands of color, the same all over the canyon. */
	private String strata(int x, int y, int z) {
		String[] bands = {"terracotta", "orange_terracotta", "orange_terracotta", "yellow_terracotta", "terracotta", "red_terracotta", "white_terracotta", "orange_terracotta", "brown_terracotta", "terracotta", "light_gray_terracotta", "orange_terracotta", "red_terracotta", "yellow_terracotta"};
		return bands[Math.floorMod(y + 4 + (int) Math.round(s.noise(x, z, 9, 40) * 0.8), bands.length)];
	}

	private void cactus(int x, int y, int z) {
		int high = 2 + s.random.nextInt(3);
		String ground = Sketch.name(String.valueOf(s.get(x, y - 1, z)));
		if (!ground.endsWith("sand")) s.set(x, y - 1, z, "red_sand");
		s.column(x, y, y + high - 1, z, "cactus");
		if (s.random.nextInt(3) == 0) s.set(x, y + high, z, "cactus_flower");
	}

	private void lookout(int x, int y, int z) {
		for (int[] c : new int[][] {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) s.column(x + c[0], y, y + 3, z + c[1], "spruce_fence");
		for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) s.set(x + a, y + 4, z + c, "spruce_slab[type=top]");
		for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) if (Math.max(Math.abs(a), Math.abs(c)) == 2 && !(a == 0 && c == 2)) s.set(x + a, y + 5, z + c, "spruce_fence");
		s.set(x, y + 4, z, "spruce_planks");
		for (int up = 0; up < 5; up++) s.set(x, y + up, z + 1, "ladder[facing=south]");
		for (int up = 0; up < 5; up++) s.set(x, y + up, z, "spruce_log");
		s.set(x, y + 5, z, "campfire");
	}

	/** A bow of stone over the river. */
	private void arch() {
		int x = (int) (r * 0.02), mid = (int) Math.round(Math.sin(x / (r * 0.32)) * r * 0.18), span = 8, top = 8;
		for (int i = -span; i <= span; i++) {
			double t = (double) i / span, bow = Math.sqrt(Math.max(0, 1 - t * t)) * top;
			for (int w = -2; w <= 2; w++) {
				double thick = 2.4 + Math.abs(t) * 2 - Math.abs(w) * 0.5;
				int px = x + w, pz = mid + i;
				if (s.toStart(px, pz) < 5) continue;
				for (int y = 0; y <= top + 1; y++) if (y >= bow - thick && y <= bow + 0.8) s.set(px, y, pz, strata(px, y, pz));
				if (bow > 3) s.floor(px, pz, (int) Math.floor(bow + 0.8) + 1);
				if (Math.abs(t) > 0.92) for (int y = -1; y < 4; y++) s.set(px, y, pz, strata(px, y, pz));
			}
		}
		s.take(x, mid, span + 1);
	}

	// Mushrooms

	/** Climb the giants, jump from cap to cap, and let the slime catch you. */
	void mushrooms() {
		s.ground(r + 2, (x, z, d) -> (s.rough(x, z, 11, 1) + 0.4) * 3 * s.awayFromStarts(x, z, 3, 8), (x, y, z) -> {
			double n = s.noise(x, z, 6, 3);
			return n > 0.45 ? "moss_block" : n < -0.5 ? "podzol" : s.random.nextInt(12) == 0 ? "coarse_dirt" : "mycelium";
		}, (x, y, z) -> y > -3 ? "dirt" : "stone");
		// The biggest of all in the middle, with a spiral of small caps to walk up.
		int big = r < 30 ? 10 : 13;
		giantMushroom(0, 0, 0, big, r < 30 ? 6.5 : 8.5, "red", true);
		s.take(0, 0, 6);
		int around = r < 30 ? 5 : r < 50 ? 8 : 14;
		double turn = s.random.nextDouble();
		for (int i = 0; i < around; i++) {
			double a = Math.TAU * (i + turn) / around, d = r * (i % 2 == 0 ? 0.36 : 0.6);
			int[] p = s.polar(a, d);
			if (s.toStart(p[0], p[1]) < 6) p = s.polar(a + Math.PI / around, d);
			int high = 5 + s.random.nextInt(5);
			giantMushroom(p[0], s.floor(p[0], p[1]), p[1], high, 3.6 + s.random.nextDouble() * 2, s.pick("red", "brown", "brown", "blue"), s.random.nextInt(3) == 0);
			s.take(p[0], p[1], 4);
			// Slime to land on, and to jump back up from.
			for (int k = 0; k < 2; k++) {
				double b = s.random.nextDouble() * Math.TAU;
				int sx = p[0] + (int) Math.round(Math.cos(b) * 6), sz = p[1] + (int) Math.round(Math.sin(b) * 6);
				if (s.free(sx, sz, 1)) slimePad(sx, sz);
			}
		}
		s.spread(420, 3.5, r * 0.3, r - 5, this::mushroomHouse);
		s.spread(85, 1.8, 8, r, (x, y, z) -> {
			switch (s.random.nextInt(4)) {
				case 0, 1 -> giantMushroom(x, y, z, 3 + s.random.nextInt(2), 2.4, s.pick("red", "brown", "blue"), false);
				case 2 -> s.rock(x, y, z, 1.4, (a, b, c) -> s.mostly("mossy_cobblestone", 2, "moss_block", "stone"));
				default -> {
					s.set(x, y, z, "mushroom_stem");
					s.set(x, y + 1, z, s.pick("ochre_froglight", "verdant_froglight", "pearlescent_froglight"));
				}
			}
		});
		s.sprinkle(0.16, 3, r + 1, (x, y, z) -> s.set(x, y, z, s.pick("red_mushroom", "brown_mushroom", "brown_mushroom", "warped_fungus", "warped_roots", "nether_sprouts", "firefly_bush")));
		// A forest of them behind the edge.
		s.ring(r, r + 14, (x, z, d) -> {
			int h = (int) Math.round(3 + s.rough(x, z, 14, 60) * 3 + (d - r) * 0.8);
			for (int y = s.bottom; y < h; y++) if (y >= h - 4 || d < r + 2) s.add(x, y, z, y == h - 1 ? "mycelium" : "dirt");
			if (d > r + 4 && s.random.nextInt(34) == 0) giantMushroom(x, h, z, 6 + s.random.nextInt(7), 3.5 + s.random.nextDouble() * 2, s.pick("red", "brown", "blue"), false);
		});
		s.glow(9, 4, 9);
	}

	private void slimePad(int x, int z) {
		s.around(x, z, -1, 1.6, (a, c, d) -> {
			int y = s.floor(a, c);
			s.set(a, y - 1, c, "slime_block");
			s.set(a, y - 2, c, "slime_block");
			if (!s.solid(a, y, c)) s.clear(a, y, c);
		});
		s.take(x, z, 2);
	}

	/** A cap that curves down at the edge, spots on top, light underneath. */
	private void giantMushroom(int x, int y, int z, int height, double cap, String kind, boolean steps) {
		String skin = kind.equals("red") ? "red_mushroom_block" : kind.equals("brown") ? "brown_mushroom_block" : "warped_wart_block";
		boolean flat = kind.equals("brown");
		int top = y + height;
		double thick = cap > 5 ? 1.6 : 0.8;
		for (int up = -1; up < height; up++) {
			double wide = thick * (up < 1 ? 1.5 : 1);
			int fy = y + up;
			s.around(x, z, -1, wide, (a, c, d) -> s.set(a, fy, c, "mushroom_stem"));
		}
		int drop = flat ? 1 : Math.max(2, (int) (cap * 0.55));
		s.around(x, z, -1, cap + 0.3, (a, c, d) -> {
			double t = d / cap;
			int down = (int) Math.round(Math.pow(t, flat ? 6 : 2.4) * drop), below = (int) Math.round(Math.pow(Math.min(1, (d + 1) / cap), flat ? 6 : 2.4) * drop);
			boolean spot = !flat && s.noise(a * 1.3, c * 1.3, 2.6, 21) > 0.42;
			if (cap > 3 && d < cap - 1) s.floor(a, c, top - down + 1);
			for (int i = down; i <= Math.max(down, below); i++) s.set(a, top - i, c, spot && i == down ? kind.equals("blue") ? "shroomlight" : "mushroom_stem" : skin);
			if (d < cap - 1.5) s.add(a, top - down - 1, c, kind.equals("blue") ? "shroomlight" : (a + c & 3) == 0 ? "ochre_froglight" : "mushroom_stem");
		});
		if (!steps) {
			// Vines are ladders too.
			if (height > 4) {
				int side = (int) Math.floor(thick) + 1;
				for (int up = 0; up < height - 1; up++) if (s.solid(x + side - 1, y + up, z)) s.set(x + side, y + up, z, "ladder[facing=east]");
				for (int up = Math.max(0, height - drop - 1); up <= height + 1; up++) if (String.valueOf(s.get(x + side, y + up, z)).contains("ladder")) s.add(x + side, y + up, z, "ladder[facing=east]");
			}
			return;
		}
		int shelves = height * 2;
		for (int i = 0; i < shelves; i++) {
			double a = i * 0.62, d = thick + 1.9;
			int py = y + i / 2;
			boolean up = i % 2 == 1;
			for (double out = thick + 0.6; out <= d + 0.4; out += 0.6) for (double w = -0.3; w <= 0.31; w += 0.3) {
				int px = x + (int) Math.round(Math.cos(a + w) * out), pz = z + (int) Math.round(Math.sin(a + w) * out);
				if (s.solid(px, py, pz) && String.valueOf(s.get(px, py, pz)).equals("mushroom_stem")) continue;
				for (int over = 1; over < 4; over++) if (!"mushroom_stem".equals(s.get(px, py + over, pz)) && over > 0) s.clear(px, py + over, pz);
				s.set(px, py, pz, "crimson_slab[type=" + (up ? "top" : "bottom") + "]");
			}
		}
	}

	/** Somebody small lives here. */
	private void mushroomHouse(int x, int y, int z) {
		String front = facing(-x, -z);
		int fx = front.equals("east") ? 1 : front.equals("west") ? -1 : 0, fz = front.equals("south") ? 1 : front.equals("north") ? -1 : 0;
		s.around(x, z, -1, 3.4, (a, c, d) -> {
			for (int b = s.bottom; b < y; b++) s.set(a, b, c, "dirt");
			s.open(a, c, y);
			s.set(a, y - 1, c, d > 2.4 ? "mushroom_stem" : "oak_planks");
			s.floor(a, c, y);
			if (d > 2.4) for (int up = 0; up < 3; up++) s.set(a, y + up, c, up == 1 && (a == x || c == z) ? "yellow_stained_glass" : "mushroom_stem");
		});
		s.around(x, z, -1, 4.6, (a, c, d) -> {
			int down = d > 3.8 ? 1 : 0, up = d < 1.6 ? 2 : d < 3 ? 1 : 0;
			boolean spot = s.noise(a * 1.4, c * 1.4, 2.4, 22) > 0.4;
			for (int b = -down; b <= up; b++) if (b >= up - 1) s.set(a, y + 3 + b, c, spot && b == up ? "mushroom_stem" : "red_mushroom_block");
		});
		for (int out = 2; out <= 4; out++) for (int up = 0; up < 2; up++) s.clear(x + fx * out, y + up, z + fz * out);
		s.set(x + fx * 3, y + 2, z + fz * 3, "mushroom_stem");
		s.set(x - fx, y, z - fz, "red_bed[facing=" + opposite(front) + ",part=foot]");
		s.set(x - fx * 2, y, z - fz * 2, "red_bed[facing=" + opposite(front) + ",part=head]");
		s.set(x + fz * 2, y, z + fx * 2, "barrel[facing=up]");
		s.set(x - fz * 2, y, z - fx * 2, "crafting_table");
		s.set(x, y + 3, z, "shroomlight");
	}

	// Swamp

	/** Huts on stilts, planks over dark water, and roots to hide between. */
	void swamp() {
		s.ground(r + 14, (x, z, d) -> {
			double land = s.rough(x, z, 11, 1) * 2.6 + 0.5;
			land = Math.max(land, 1.3 * (1 - Sketch.smooth(s.toStart(x, z), 3, 6)));
			land = Math.max(land, 1.2 * (1 - Sketch.smooth(d, 6, 9)));
			if (s.toStart(x, z) < 3.2) return 0;
			return d > r + 2 ? Math.min(3, land + (d - r) * 0.25) : land < 0.35 ? Math.max(-2, land - 1.4) : Math.min(2, land - 0.6);
		}, (x, y, z) -> {
			double n = s.noise(x, z, 5, 3);
			if (y < -1) return s.mostly("mud", 3, "clay", "gravel", "muddy_mangrove_roots");
			return n > 0.35 ? "moss_block" : n < -0.45 ? "mud" : s.mostly("grass_block", 6, "muddy_mangrove_roots", "rooted_dirt");
		}, (x, y, z) -> y > -4 ? "mud" : "stone");
		s.disc(r + 14, (x, z, d) -> {
			for (int y = s.floor(x, z); y < 0; y++) s.add(x, y, z, "water");
		});
		witchHut();
		int huts = r < 30 ? 3 : r < 50 ? 5 : 8;
		int[][] at = new int[huts][];
		double turn = s.random.nextDouble();
		for (int i = 0; i < huts; i++) {
			for (int attempt = 0; attempt < 30; attempt++) {
				at[i] = s.polar(Math.TAU * (i + turn + (s.random.nextDouble() - 0.5) * 0.5) / huts, r * 0.52);
				if (s.toStart(at[i][0], at[i][1]) > 7) break;
			}
			stiltHut(at[i][0], at[i][1]);
		}
		// Planks from hut to hut, and from every hut to the witch.
		for (int i = 0; i < huts; i++) {
			int[] a = at[i], b = at[(i + 1) % huts];
			double far = Math.hypot(b[0] - a[0], b[1] - a[1]), dx = (b[0] - a[0]) / far, dz = (b[1] - a[1]) / far;
			boardwalk(a[0] + dx * 4, a[1] + dz * 4, b[0] - dx * 4, b[1] - dz * 4);
			double home = Math.hypot(a[0], a[1]);
			if (i % 2 == 0) boardwalk(a[0] - a[0] / home * 4, a[1] - a[1] / home * 4, a[0] / home * 7, a[1] / home * 7);
		}
		s.spread(105, 2.4, 9, r, (x, y, z) -> mangrove(x, y, z, 8 + s.random.nextInt(5)));
		// Trees that stand in the water don't mind.
		int wet = r * r / 130;
		for (int i = 0; i < wet; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, 9 + s.random.nextDouble() * (r - 10));
			if (s.floor(p[0], p[1]) < 0 && s.free(p[0], p[1], 2.4)) {
				mangrove(p[0], 0, p[1], 8 + s.random.nextInt(4));
				s.take(p[0], p[1], 2.4);
			}
		}
		s.spread(140, 1.6, 9, r - 1, (x, y, z) -> {
			if (s.random.nextBoolean()) s.deadTree(x, y, z, "pale_oak_log", 5 + s.random.nextInt(3));
			else {
				// A fallen, hollow log to crawl behind.
				boolean alongX = s.random.nextBoolean();
				for (int i = -3; i <= 3; i++) s.set(x + (alongX ? i : 0), s.floor(x + (alongX ? i : 0), z + (alongX ? 0 : i)), z + (alongX ? 0 : i), "mangrove_log[axis=" + (alongX ? "x" : "z") + "]");
				s.set(x, y + 1, z, "brown_mushroom");
			}
		});
		s.disc(r + 2, (x, z, d) -> {
			if (s.floor(x, z) < 0 && s.empty(x, 0, z) && s.noise(x, z, 5, 9) > 0.1 && s.random.nextInt(4) == 0) s.set(x, 0, z, "lily_pad");
			if (s.floor(x, z) < 0 && s.random.nextInt(7) == 0 && "water".equals(s.get(x, s.floor(x, z), z))) s.set(x, s.floor(x, z), z, "seagrass");
		});
		s.sprinkle(0.3, 5, r + 2, (x, y, z) -> {
			String ground = s.get(x, y - 1, z);
			if (!ground.startsWith("grass") && !ground.startsWith("moss") && !ground.startsWith("mud")) return;
			s.set(x, y, z, s.pick("short_grass", "fern", "firefly_bush", "brown_mushroom", "blue_orchid", "short_grass", "moss_carpet"));
		});
		s.ring(r + 1, r + 14, (x, z, d) -> {
			if (d > r + 4 && s.random.nextInt(17) == 0) mangrove(x, Math.max(0, s.floor(x, z)), z, 7 + s.random.nextInt(8));
		});
		hang(0.09, r + 2, 3, "mangrove_propagule[hanging=true,age=4]", 1);
		vines(0.03, r + 1, 5);
		s.glow(9, 4, 9);
	}

	/** On legs of roots, with a flat dark crown. */
	private void mangrove(int x, int y, int z, int height) {
		int foot = y + 3;
		String leaves = "mangrove_leaves[persistent=true]";
		double crown = 3.4 + s.random.nextDouble();
		s.blob(x, y + height + 1, z, crown, 1.9, crown, 0.4, (a, b, c) -> leaves, false);
		for (int i = 0; i < 3; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			s.blob(x + Math.cos(a) * crown * 0.7, y + height - 0.5, z + Math.sin(a) * crown * 0.7, 2.1, 1.3, 2.1, 0.4, (p, q, t) -> leaves, false);
		}
		s.column(x, foot, y + height, z, "mangrove_log");
		int legs = 4 + s.random.nextInt(2);
		for (int i = 0; i < legs; i++) {
			double a = Math.TAU * (i + s.random.nextDouble() * 0.4) / legs;
			for (int down = 0; down < 7; down++) {
				double out = Math.sqrt(down) * 1.05;
				int px = x + (int) Math.round(Math.cos(a) * out), pz = z + (int) Math.round(Math.sin(a) * out), py = foot - down + 1;
				if (py < s.floor(px, pz)) break;
				s.set(px, py, pz, down < 2 ? "mangrove_wood" : "mangrove_roots");
			}
		}
	}

	/** Planks just above the water, on posts, with a lamp here and there. */
	private void boardwalk(double x0, double z0, double x1, double z1) {
		double far = Math.hypot(x1 - x0, z1 - z0);
		double dx = (x1 - x0) / far, dz = (z1 - z0) / far;
		for (double along = 0; along <= far; along += 0.4) {
			double sway = Math.sin(along * 0.35) * 0.9;
			for (double side = -1; side <= 1; side += 0.5) {
				int x = (int) Math.round(x0 + dx * along - dz * (side + sway)), z = (int) Math.round(z0 + dz * along + dx * (side + sway));
				if (s.floor(x, z) > 0 || s.toStart(x, z) < 2) continue;
				if (s.empty(x, 0, z)) s.set(x, 0, z, (x * 7 + z * 13) % 11 == 0 ? "mangrove_slab" : "spruce_slab");
			}
			if (Math.floorMod((int) (along / 0.4), 14) == 6) {
				int side = Math.floorMod((int) (along / 5.6), 2) == 0 ? 1 : -1;
				int x = (int) Math.round(x0 + dx * along - dz * (side * 2 + sway)), z = (int) Math.round(z0 + dz * along + dx * (side * 2 + sway));
				if (s.floor(x, z) > 0 || s.toStart(x, z) < 2) continue;
				for (int y = s.floor(x, z); y < 3; y++) s.set(x, y, z, y < 0 ? "mangrove_log" : "mangrove_fence");
				s.set(x, 3, z, "lantern");
			}
		}
	}

	private void stiltHut(int x, int z) {
		int deck = 4;
		for (int[] c : new int[][] {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int y = s.floor(x + c[0], z + c[1]); y < deck + 4; y++) s.set(x + c[0], y, z + c[1], "mangrove_log");
		s.box(x - 3, deck - 1, z - 3, x + 3, deck - 1, z + 3, (a, b, c) -> s.empty(a, b, c) ? s.mostly("spruce_planks", 3, "mangrove_planks") : null);
		s.box(x - 2, deck, z - 2, x + 2, deck + 2, z + 2, (a, b, c) -> {
			boolean ex = Math.abs(a - x) == 2, ez = Math.abs(c - z) == 2;
			if (!ex && !ez) return null;
			if (a == x && b < deck + 2) return null;
			return ex && ez ? "stripped_mangrove_log" : b == deck + 1 && c == z ? "mangrove_fence" : "spruce_planks";
		});
		for (int row = 0; row < 4; row++) for (int a = -4; a <= 4; a++) for (int side : new int[] {-1, 1}) s.set(x + side * (4 - row), deck + 3 + row / 1 - 0, z + a, row == 3 ? "dark_oak_planks" : stairs("dark_oak", side > 0 ? "west" : "east"));
		for (int a = -4; a <= 4; a++) s.set(x, deck + 6, z + a, "dark_oak_slab");
		for (int side : new int[] {-2, 2}) for (int row = 0; row < 3; row++) for (int a = -2 + row; a <= 2 - row; a++) s.add(x + a, deck + 3 + row, z + side, "spruce_planks");
		// A ladder on the side that looks to the middle.
		int front = z > 0 ? -1 : 1;
		for (int y = s.floor(x, z + front * 4); y < deck; y++) s.set(x, y, z + front * 4, "ladder[facing=" + (front > 0 ? "south" : "north") + "]");
		s.set(x + 1, deck, z + 1, "barrel[facing=up]");
		s.set(x - 1, deck, z + 1, s.pick("crafting_table", "cauldron", "composter"));
		s.set(x, deck + 2, z, "lantern[hanging=true]");
		s.set(x + 3, deck, z - front * 3, "mangrove_log");
		// Steps down to the planks over the water.
		s.take(x, z, 5);
	}

	/** The witch isn't home. Her cauldron is. */
	private void witchHut() {
		for (int[] c : new int[][] {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}, {0, -5}, {0, 5}, {-5, 0}, {5, 0}}) for (int y = Math.min(-1, s.floor(c[0], c[1])); y < 6; y++) s.set(c[0], y, c[1], "stripped_dark_oak_log");
		s.disc(5.4, (x, z, d) -> {
			s.set(x, 3, z, d > 4.6 ? "dark_oak_planks" : s.mostly("spruce_planks", 3, "dark_oak_planks"));
			s.floor(x, z, 4);
			if (d > 4.6 && Math.abs(x) > 1 && Math.abs(z) > 1 && s.empty(x, 4, z)) s.set(x, 4, z, "dark_oak_fence");
		});
		s.disc(3.4, (x, z, d) -> {
			if (d <= 2.4 || Math.abs(x) <= 1 && d > 2.4 || Math.abs(z) < 1) return;
			for (int y = 4; y < 7; y++) s.set(x, y, z, y == 5 && Math.abs(Math.abs(x) - Math.abs(z)) > 1 ? "purple_stained_glass" : "dark_oak_planks");
		});
		// A crooked hat of a roof.
		for (int up = 0; up < 9; up++) {
			double wide = up == 0 ? 5 : 4.2 - up * 0.5, lean = Math.max(0, up - 4) * 0.5;
			int fy = 7 + up;
			s.around((int) Math.round(lean), 0, up < 6 ? wide - 1.5 : -1, Math.max(0.6, wide), (x, z, d) -> s.set(x, fy, z, fy == 8 ? "purple_wool" : s.mostly("purple_terracotta", 2, "dark_oak_planks", "purple_terracotta")));
		}
		s.set(0, 3, 0, "netherrack");
		s.set(0, 4, 0, "campfire");
		s.set(1, 4, -1, "cauldron");
		s.set(-1, 4, 1, "brewing_stand");
		s.set(0, 8, 0, "soul_lantern[hanging=true]");
		s.set(0, 9, 0, "dark_oak_planks");
		for (int side : new int[] {-1, 1}) for (int step = 0; step < 4; step++) for (int w = -1; w <= 1; w++) {
			s.set(w, step, side * (9 - step), stairs("spruce", side > 0 ? "north" : "south"));
			for (int y = 0; y < step; y++) if (Math.abs(w) == 1) s.set(w, y, side * (9 - step), "spruce_fence");
			s.clear(w, step + 1, side * (9 - step));
			s.clear(w, 4, side * 5);
		}
		s.take(0, 0, 9);
	}

	// Crystal cavern

	/** The bottom of a giant hole full of crystals. Glowing pools light the way, and the big ones can be climbed. */
	void crystals() {
		s.ground(r + 2, (x, z, d) -> {
			double steps = Math.round((s.rough(x, z, 13, 1) + 0.35) * 3) * 1.0;
			return Math.max(0, steps) * s.awayFromStarts(x, z, 3, 7) * Sketch.smooth(d, 5, 9);
		}, (x, y, z) -> {
			double n = s.noise(x, z, 5, 3);
			return n > 0.5 ? "calcite" : n > 0.32 ? "smooth_basalt" : n < -0.55 ? "moss_block" : s.mostly("deepslate", 5, "tuff", "cobbled_deepslate");
		}, (x, y, z) -> s.mostly("deepslate", 5, "tuff"));
		// Pools that shine from below.
		int pools = r < 30 ? 2 : r < 50 ? 4 : 7;
		for (int i = 0; i < pools * 4 && pools > 0; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r * (0.25 + s.random.nextDouble() * 0.6));
			double size = 3 + s.random.nextDouble() * 2.5;
			if (!s.free(p[0], p[1], size + 1.5)) continue;
			pools--;
			int level = s.floor(p[0], p[1]);
			s.pool(p[0], p[1], size, level, "water", "sea_lantern", "calcite");
			s.around(p[0], p[1], -1, size + 1, (x, z, d) -> {
				if ("sea_lantern".equals(s.get(x, level - 3, z)) && s.random.nextInt(3) > 0) s.set(x, level - 3, z, "amethyst_block");
			});
		}
		// The heart: a crown of huge crystals around a glowing core.
		s.disc(4, (x, z, d) -> {
			s.set(x, -1, z, d < 1.5 ? "crying_obsidian" : "amethyst_block");
			s.floor(x, z, 0);
		});
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * (i + 0.5) / 6;
			crystal(Math.cos(a) * 3.4, -1, Math.sin(a) * 3.4, a, 0.5, r < 30 ? 6 : 9 + s.random.nextInt(4), 1.3, s.pick("purple", "magenta"));
		}
		s.set(0, 0, 0, "budding_amethyst");
		s.set(0, 1, 0, "amethyst_cluster");
		s.take(0, 0, 6);
		// Slanting giants that work as ramps, and clusters everywhere.
		int ramps = r < 30 ? 3 : r < 50 ? 6 : 11;
		for (int i = 0; i < ramps; i++) {
			double a = Math.TAU * (i + s.random.nextDouble() * 0.5) / ramps;
			int[] p = s.polar(a, r * (i % 2 == 0 ? 0.4 : 0.62));
			if (s.toStart(p[0], p[1]) < 6 || !s.free(p[0], p[1], 2)) continue;
			crystal(p[0], s.floor(p[0], p[1]) - 1, p[1], s.random.nextDouble() * Math.TAU, 1.05, 12, 1.7, s.pick("purple", "light_blue", "magenta"));
			s.take(p[0], p[1], 3.5);
		}
		s.spread(44, 1.8, 7, r - 1, (x, y, z) -> {
			switch (s.random.nextInt(5)) {
				case 0, 1 -> {
					String color = s.pick("purple", "light_blue", "magenta", "pink");
					for (int i = 0; i < 3; i++) crystal(x, y - 1, z, s.random.nextDouble() * Math.TAU, 0.2 + s.random.nextDouble() * 0.4, 3 + s.random.nextInt(4), 0.7, color);
				}
				case 2 -> stalagmite(x, y, z, 4 + s.random.nextInt(4));
				case 3 -> s.rock(x, y, z, 1.7, (a, b, c) -> s.mostly("smooth_basalt", 1, "calcite", "deepslate"));
				default -> {
					s.set(x, y, z, "moss_block");
					s.set(x, y + 1, z, "azalea");
					s.set(x + 1, y, z, "glowstone");
				}
			}
		});
		s.sprinkle(0.05, 5, r + 1, (x, y, z) -> s.set(x, y, z, s.pick("amethyst_cluster", "medium_amethyst_bud", "large_amethyst_bud", "moss_carpet", "brown_mushroom", "amethyst_cluster")));
		// Walls that lean in over your head, with crystals in them and light falling down.
		s.ring(r - 3, r + 14, (x, z, d) -> {
			double wall = s.rough(x, z, 9, 60);
			for (int y = s.bottom; y < 26; y++) {
				double lean = Math.pow(Math.max(0, y - 5) / 20.0, 1.8) * r * 0.22, edge = r + 1 + wall * 2.4 + s.noise(x + y * 2, z - y, 5, 61) * 1.2 - lean;
				if (d < edge || d > edge + (y < 24 ? 3.4 : 12)) continue;
				if (d < r + 1 && y < 6) continue;
				double n = s.noise(x + y * 0.7, z + y * 0.4, 4, 62);
				s.add(x, y, z, y >= 24 ? y == 25 ? "grass_block" : "dirt" : n > 0.6 ? "amethyst_block" : n > 0.45 ? "calcite" : n < -0.55 ? "tuff" : "deepslate");
			}
		});
		for (int i = 0; i < r / 2; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			int y = 5 + s.random.nextInt(14);
			double d = r + 2 - Math.pow(Math.max(0, y - 5) / 20.0, 1.8) * r * 0.22;
			crystal(Math.cos(a) * d, y, Math.sin(a) * d, a + Math.PI, 1.3, 3 + s.random.nextInt(4), 0.9, s.pick("purple", "light_blue", "magenta", "pink"));
		}
		hang(0.06, r + 2, 6, "cave_vines[berries=true]", 6);
		s.glow(7, 3, 11);
	}

	/** One crystal: thicker at the foot, lighter at the edges. The tilt goes from 0, straight up, to about 1.5, flat. */
	private void crystal(double x, double y, double z, double way, double tilt, double length, double thick, String color) {
		double ux = Math.cos(way) * Math.sin(tilt), uy = Math.cos(tilt), uz = Math.sin(way) * Math.sin(tilt);
		String edge = color.equals("light_blue") ? "light_blue_stained_glass" : color.equals("pink") ? "pink_stained_glass" : color.equals("magenta") ? "magenta_stained_glass" : "purple_stained_glass";
		String core = color.equals("light_blue") ? "sea_lantern" : color.equals("pink") ? "pearlescent_froglight" : "amethyst_block";
		for (double t = 0; t <= length; t += 0.5) {
			double wide = thick * (t > length - 2 ? Math.max(0.35, (length - t) / 2) : 1);
			double cx = x + ux * t, cy = y + uy * t, cz = z + uz * t;
			for (int a = (int) Math.floor(cx - wide - 1); a <= cx + wide + 1; a++) for (int b = (int) Math.floor(cy - wide - 1); b <= cy + wide + 1; b++) for (int c = (int) Math.floor(cz - wide - 1); c <= cz + wide + 1; c++) {
				double d = Math.sqrt((a - cx) * (a - cx) + (b - cy) * (b - cy) + (c - cz) * (c - cz));
				if (d > Math.max(0.6, wide)) continue;
				String now = s.get(a, b, c);
				if (d <= Math.max(0.55, wide * 0.72)) s.set(a, b, c, core);
				else if (now == null || !now.equals(core)) s.set(a, b, c, edge);
			}
		}
	}

	private void stalagmite(int x, int y, int z, int height) {
		for (int up = -1; up <= height; up++) {
			double wide = 1.7 * Math.pow(1 - (double) Math.max(0, up) / (height + 1), 1.3);
			int fy = y + up;
			s.around(x, z, -1, Math.max(0.3, wide), (a, c, d) -> s.set(a, fy, c, s.mostly("dripstone_block", 4, "tuff")));
		}
		s.set(x, y + height + 1, z, "pointed_dripstone[thickness=tip,vertical_direction=up]");
	}

	private void iceSpike(int x, int y, int z, int height) {
		double lean = s.random.nextDouble() * Math.TAU, by = s.random.nextDouble() * height * 0.3;
		for (int up = 0; up <= height; up++) {
			double t = (double) up / height, wide = (1 - t) * (0.9 + height * 0.14);
			double cx = x + Math.cos(lean) * by * t, cz = z + Math.sin(lean) * by * t;
			int fy = y + up;
			for (int a = (int) Math.floor(cx - 2.5); a <= cx + 2.5; a++) for (int c = (int) Math.floor(cz - 2.5); c <= cz + 2.5; c++) if (Math.hypot(a - cx, c - cz) <= Math.max(0.75, wide)) s.set(a, fy, c, Math.hypot(a - cx, c - cz) < wide * 0.5 ? "blue_ice" : "packed_ice");
		}
		s.set(x + s.pick(2, -2), y, z + s.pick(1, -1), "packed_ice");
		s.light(x, y + height + 1, z, 9);
	}

	/** A wooden ship, half swallowed by the ice, that you can walk on, through and up. */
	private void ship(int half) {
		int wide = half / 3 + 1;
		s.disc(half + 4, (x, z, d) -> {
			double t = (double) z / half;
			if (Math.abs(t) > 1.05) return;
			// Pointed at the bow (north), rounder at the stern.
			double beam = wide * (t < 0 ? Math.sqrt(Math.max(0, 1 - Math.pow(-t, 2.2))) : 1 - 0.25 * t * t) + 0.3;
			int side = Math.abs(x);
			if (side > beam) return;
			boolean hull = side > beam - 1 || Math.abs(t) > 0.97;
			int rise = t < -0.55 ? 1 : t > 0.45 ? 2 : 0;
			for (int y = 0; y < 3 + rise; y++) {
				if (hull) {
					boolean hole = z > -half / 3 && z < half / 4 && x > 0 && y < 2 && Math.abs(z) < 2;
					if (!hole) s.set(x, y, z, y == 2 + rise ? "dark_oak_planks" : s.mostly("spruce_planks", 4, "dark_oak_planks", "stripped_spruce_log[axis=z]"));
				}
			}
			if (!hull) {
				boolean hatch = Math.abs(x) <= 1 && z >= 1 && z <= 2;
				if (!hatch) s.set(x, 2 + rise, z, s.mostly("spruce_planks", 5, "oak_planks"));
				s.floor(x, z, 3 + rise);
			} else if (rise > 0 || Math.floorMod(z, 3) != 0) {
				s.set(x, 3 + rise, z, "dark_oak_fence");
				s.floor(x, z, 3 + rise);
			}
		});
		// Steps from the hold to the deck, and up to the stern.
		s.set(0, 0, 3, "spruce_stairs[facing=north]");
		s.set(0, 1, 2, "spruce_stairs[facing=north]");
		s.set(0, 0, 2, "spruce_planks");
		s.set(0, 2, 1, "spruce_stairs[facing=north]");
		s.clear(1, 2, 1);
		s.clear(1, 2, 2);
		int step = (int) Math.ceil(0.45 * half);
		for (int x = -1; x <= 1; x++) {
			s.set(x, 3, step - 1, "spruce_stairs[facing=south]");
			s.set(x, 4, step, "spruce_stairs[facing=south]");
			s.clear(x, 5, step);
		}
		int bow = -(int) Math.ceil(0.55 * half);
		for (int x = -1; x <= 1; x++) s.set(x, 3, bow, "spruce_stairs[facing=north]");
		// Two masts with torn sails.
		for (int mast : new int[] {-half / 3, half / 3 + 1}) {
			int top = 9 + half / 2;
			s.column(0, 3, top, mast, "stripped_spruce_log");
			for (int y : new int[] {7, top - 1}) for (int x = -wide - 1; x <= wide + 1; x++) if (x != 0) s.set(x, y, mast, "spruce_fence");
			for (int x = -wide; x <= wide; x++) for (int y = 8; y < top - 1; y++) if (s.noise(x * 1.7 + mast, y * 1.7, 2.4, 20) < 0.32) s.set(x, y, mast - 1, "white_wool");
			s.set(0, top + 1, mast, mast < 0 ? "lantern" : "red_wool");
		}
		// The cabin at the stern: chests, a lamp and a wheel on top.
		s.set(-wide + 1, 0, half - 2, "barrel");
		s.set(wide - 1, 0, -2, "barrel[facing=up]");
		s.set(wide - 1, 0, -3, "chest[facing=west]");
		s.set(0, 1, -half / 2, "lantern[hanging=true]");
		s.set(0, 1, half - 3, "lantern[hanging=true]");
		s.set(0, 5, half - 3, "dark_oak_fence");
		s.set(0, 6, half - 3, "dark_oak_trapdoor[facing=north,open=true]");
		// Planks to climb aboard on both sides, over ice pushed up against the hull.
		for (int side : new int[] {-1, 1}) for (int i = 0; i < 4; i++) {
			int x = side * (wide + 1 + i), top = 2 - i;
			for (int z = -1; z <= 0; z++) for (int y = 0; y <= top; y++) if (side < 0 || z < 0) s.set(x, y, z - 4 * side, y == top ? stairs("spruce", side > 0 ? "west" : "east") : "packed_ice");
		}
		for (int side : new int[] {-1, 1}) for (int z = -5; z <= 4; z++) if (s.get(side * wide, 3, z) != null && s.get(side * wide, 3, z).startsWith("dark_oak_fence") && Math.abs(z + 4 * side) <= 1) s.clear(side * wide, 3, z);
		for (int i = 0; i < half * 3; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			int x = (int) Math.round(Math.cos(a) * (wide + 1.5)), z = (int) Math.round(Math.sin(a) * (half + 1));
			if (s.empty(x, 0, z)) s.set(x, 0, z, s.random.nextInt(3) == 0 ? "blue_ice" : "packed_ice");
		}
		s.take(0, 0, half + 2);
		s.light(0, 5, 0, 10);
	}

	private void fishingHut(int x, int y, int z) {
		s.box(x - 2, y, z - 1, x + 2, y + 2, z + 2, (a, b, c) -> {
			boolean edge = a == x - 2 || a == x + 2 || c == z + 2;
			if (c == z - 1) return a == x - 2 || a == x + 2 ? "spruce_log" : null;
			return edge ? b == y + 1 && c == z + 1 && a != x ? "glass_pane" : "spruce_planks" : null;
		});
		for (int a = x - 3; a <= x + 3; a++) for (int c = z - 2; c <= z + 3; c++) {
			int up = 3 - Math.abs(a - x);
			s.set(a, y + 2 + up / 2 + (up < 0 ? 0 : 1) - (Math.abs(a - x) == 3 ? 1 : 0), c, a == x ? "spruce_planks" : stairs("spruce", a < x ? "east" : "west"));
			if (s.random.nextInt(2) == 0) s.add(a, y + 3 + up / 2 + (up < 0 ? 0 : 1) - (Math.abs(a - x) == 3 ? 1 : 0) + (a == x ? 0 : 0), c, a == x ? "snow[layers=2]" : "light[level=1]");
		}
		s.set(x - 1, y, z + 1, "barrel[facing=up]");
		s.set(x + 1, y, z + 1, "spruce_slab");
		s.set(x, y + 2, z + 1, "lantern[hanging=true]");
		// The hole in front of it.
		s.box(x - 1, y - 1, z - 4, x + 1, y - 1, z - 3, "water");
		s.set(x + 2, y, z - 3, "spruce_fence");
		s.set(x + 2, y + 1, z - 3, "lantern");
		s.take(x, z - 1, 4.5);
	}

	private void igloo() {
		for (int attempt = 0; attempt < 60; attempt++) {
			double a = s.random.nextDouble() * Math.TAU;
			int[] p = s.polar(a, r * 0.86);
			int x = p[0], z = p[1];
			if (!s.free(x, z, 3.5) && attempt < 50) continue;
			int y = s.floor(x, z);
			s.around(x, z, -1, 4, (cx, cz, d) -> {
				s.open(cx, cz, y);
				for (int b = -2; b < y; b++) s.set(cx, b, cz, "snow_block");
				s.floor(cx, cz, y);
			});
			s.blob(x, y, z, 3.6, 3.6, 3.6, 0, (cx, cy, cz) -> cy < y ? null : Math.pow(cx - x, 2) + Math.pow(cy - y, 2) + Math.pow(cz - z, 2) > 6.4 ? (cy == y + 1 && s.random.nextInt(7) == 0 ? "ice" : "snow_block") : null, true);
			String in = facing(-x, -z);
			int dx = in.equals("east") ? 1 : in.equals("west") ? -1 : 0, dz = in.equals("south") ? 1 : in.equals("north") ? -1 : 0;
			for (int i = 1; i <= 5; i++) for (int up = 0; up < 2; up++) s.clear(x + dx * i, y + up, z + dz * i);
			s.set(x - dx, y, z - dz, "red_carpet");
			s.set(x, y, z, "red_carpet");
			s.set(x - dx * 2, y, z - dz * 2, "crafting_table");
			s.set(x + dz * 2, y, z + dx * 2, "lantern");
			s.take(x, z, 4.5);
			return;
		}
	}
}
