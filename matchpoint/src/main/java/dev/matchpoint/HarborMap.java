package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A cove full of ships, with a rock that looks like a skull in the middle, and a town of planks around it. */
final class HarborMap extends Craft {
	private static final int SEA = -1;
	private static final Look[] LOOKS = {
		new Look("spruce", new String[] {"cobblestone", "stone_bricks", "cobblestone", "mossy_cobblestone"}, new String[] {"white_terracotta", "calcite", "white_terracotta"}, "brick", "spruce", "dark_oak"),
		new Look("oak", new String[] {"stone_bricks", "cobblestone", "andesite"}, new String[] {"light_blue_terracotta", "cyan_terracotta", "light_blue_terracotta"}, "dark_oak", "oak", "spruce"),
		new Look("dark_oak", new String[] {"cobblestone", "mossy_cobblestone", "tuff_bricks"}, new String[] {"yellow_terracotta", "smooth_sandstone", "yellow_terracotta"}, "deepslate_tile", "dark_oak", "mangrove"),
		new Look("spruce", new String[] {"spruce_planks", "stripped_spruce_wood"}, new String[] {"stripped_oak_wood", "oak_planks"}, "spruce", "dark_oak", "warped"),
	};
	private final double lagoon, rock;

	HarborMap(Sketch s) {
		super(s);
		s.bottom = -8;
		deep = 15;
		lagoon = r * (r < 30 ? 0.66 : 0.73);
		rock = r < 30 ? 4.4 : r < 50 ? 6.2 : 8;
	}

	/** How far it is to the nearest way out to the open sea. */
	private double channel(int x, int z) {
		double best = 99, d = Math.hypot(x, z);
		int ways = r < 30 ? 2 : 3;
		for (int i = 0; i < ways; i++) {
			double a = Math.TAU * (Math.floor(i * s.players / (double) ways) + 0.5) / s.players + (s.players < 3 ? i * 1.9 : 0);
			if (d > lagoon * 0.8) best = Math.min(best, Math.abs(Math.IEEEremainder(angle(x, z) - a, Math.TAU)) * d);
		}
		return best;
	}

	void draw() {
		land((x, z, d) -> {
			double shore = lagoon + s.noise(x, z, 9, 121) * r * 0.05;
			double land = -7 + 7.2 * Sketch.smooth(d, shore - 4.5, shore + 0.5);
			land += Math.max(0, s.rough(x, z, 9, 122)) * 1.8 * Sketch.smooth(d, shore, shore + 4) * calm(x, z, 5, 9);
			double cliff = Sketch.smooth(d, r - 1.5, r + 4) * (6 + s.rough(x, z, 9, 123) * 5) * (1 - Sketch.smooth(d, r + 8, r + 13) * 0.6);
			land += cliff;
			land = -6.5 + (land + 6.5) * Sketch.smooth(channel(x, z) + s.noise(x, z, 5, 124) * 1.4, 2.6, 6.4);
			double isle = -7 + 7.3 * Sketch.smooth(rock + 5.5 + s.noise(x, z, 4, 125) * 1.2 - d, 0, 5);
			return Math.max(land, isle);
		}, (x, y, z, steep) -> {
			double d = Math.hypot(x, z);
			if (y < SEA - 1) return s.noise(x, z, 5, 126) > 0.35 ? "gravel" : "sand";
			if (steep > 1.7) return mix(x, y, z, "stone", "andesite", "mossy_cobblestone", "stone");
			if (y < 0) return s.noise(x, z, 5, 127) > 0.4 ? "gravel" : "sand";
			return d < lagoon + 3 + s.noise(x, z, 5, 128) * 2 ? "sand" : s.noise(x, z, 6, 129) > 0.5 ? "coarse_dirt" : "grass_block";
		}, (x, y, z) -> y > -9 ? mix(x, y, z, "stone", "andesite", "stone", "tuff", "cobblestone") : mix(x, y, z, "stone", "tuff", "deepslate", "andesite"));
		sea(SEA, "water", 0.85);
		skull();
		for (int i = 0; i < s.players; i++) pier(i);
		ships();
		lighthouse();
		town();
		floating();
		green();
		soak(SEA);
		s.glow(9, 5, 9);
	}

	private String bone(int x, int y, int z) {
		double old = y + s.cloud(x, y, z, 3.5, 130) * 4;
		return old < 1 ? mix(x, y, z, "mossy_cobblestone", "andesite", "stone", "tuff") : old < 4 ? mix(x, y, z, "andesite", "diorite", "stone", "andesite") : mix(x, y, z, "diorite", "calcite", "diorite", "andesite");
	}

	/** Hollow, with a cave on every side: the mouth, both ears and the neck. */
	private void skull() {
		double w = rock, tall = rock * 1.55;
		int face = s.random.nextInt(4);
		Place p = new Place(0, 0, 0, face);
		double cy = rock * 0.95;
		p.box((int) -w - 2, -1, (int) -w - 2, (int) w + 2, (int) (cy + tall), (int) w + 3, (x, y, z) -> {
			double rough = s.cloud(p.atX(x, z), y, p.atZ(x, z), 3, 131) * 0.13;
			double head = Math.pow(x / (w * 1.02), 2) + Math.pow((z + 0.6) / (w * 1.1), 2) + Math.pow((y - cy - 0.6) / (tall * 0.62), 2) + rough;
			// Cheeks and teeth stand out below.
			double jaw = Math.pow(x / (w * 0.72), 2) + Math.pow((z - w * 0.35) / (w * 0.72), 2) + Math.pow((y - 1) / 3.4, 2) + rough;
			if (Math.min(head, jaw) > 1) return null;
			double hollow = Math.pow(x / (w * 0.7), 2) + Math.pow((z + 0.4) / (w * 0.76), 2) + Math.pow((y - 0.5) / (cy + tall * 0.2), 2);
			if (hollow < 1 && y >= 0) return null;
			double ex = Math.abs(x) - w * 0.42;
			if (z > 0 && Math.pow(ex / (w * 0.27), 2) + Math.pow((y - cy - 0.4) / (w * 0.27), 2) < 1) return z > w * 0.62 ? null : "black_concrete";
			if (z > 0 && Math.abs(x) <= (y < cy - w * 0.3 ? 1 : 0) && y > cy - w * 0.55 && y < cy - w * 0.12) return z > w * 0.7 ? null : "black_concrete";
			return bone(p.atX(x, z), y, p.atZ(x, z));
		});
		int out = (int) w + 4, high = r < 30 ? 2 : 3;
		// The mouth, with teeth from above.
		for (int z = 0; z <= out; z++) for (int x = -2; x <= 2; x++) for (int y = 0; y <= high; y++) {
			if (y == high && Math.abs(x) == 2) continue;
			boolean front = p.empty(x, y, z + 1) && !p.empty(x, y, z);
			p.clear(x, y, z);
			if (front && y == high && x % 2 == 0) p.set(x, y, z, "smooth_quartz");
		}
		for (int side = 1; side < 4; side++) {
			Place q = new Place(0, 0, 0, face + side);
			for (int z = 0; z <= out; z++) for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) if (y < 2 || x == 0) q.clear(x, y, z);
		}
		// Two fires burn behind its eyes, and what the crews brought here lies under them.
		for (int side : new int[] {-1, 1}) {
			int ex = (int) Math.round(side * w * 0.42), ey = (int) Math.round(cy + 0.4), ez = (int) (w * 0.62);
			p.set(ex, ey, ez, "shroomlight");
			p.set(ex, ey - 1, ez, "magma_block");
		}
		s.disc(w * 0.7, (x, z, d) -> {
			s.set(x, -1, z, d < 1.5 ? "gold_block" : mix(x, 0, z, "sand", "gravel", "sand", "suspicious_sand"));
			s.floor(x, z, 0);
		});
		int k = (int) Math.round(w * 0.42);
		int[][] heaps = {{-k, -k}, {k, -k}, {-k, k}, {k, k}};
		for (int i = 0; i < 4; i++) {
			int x = heaps[i][0], z = heaps[i][1];
			s.set(x, 0, z, i == 0 ? "chest[facing=south]" : i == 1 ? "gold_block" : i == 2 ? "raw_gold_block" : "barrel[facing=up]");
			s.set(x, 1, z, i == 1 ? "lantern" : i == 2 ? "decorated_pot" : "");
			if (i != 1 && i != 2) s.clear(x, 1, z);
			if (i == 3) s.set(x, 1, z, "lantern");
		}
		for (int y = 5; y < cy + tall; y++) if (s.solid(0, y, 0)) {
			s.set(0, y - 1, 0, "lantern[hanging=true]");
			break;
		}
		// Bushes and a flag on top.
		int top = (int) (cy + tall);
		while (top > 3 && s.empty(0, top, -1)) top--;
		flag(0, top + 1, -1, 5, 4, "stripped_spruce_log", "black", "black", "black");
		s.set(2, top + 5, -1, "white_wool");
		s.around(0, 0, -1, w + 1, (x, z, d) -> {
			for (int y = (int) (cy + tall); y > 2; y--) {
				if (s.empty(x, y, z)) continue;
				if (s.solid(x, y, z) && chance(0.24) && y > cy) {
					s.set(x, y, z, "moss_block");
					if (s.empty(x, y + 1, z)) s.set(x, y + 1, z, s.pick("short_grass", "moss_carpet", "fern", "azalea"));
				}
				return;
			}
		});
		s.take(0, 0, w + 3);
	}

	/** Planks on posts, from the stone quay to the skull. */
	private void pier(int i) {
		int[] from = s.start(i);
		double away = Math.hypot(from[0], from[1]), dx = -from[0] / away, dz = -from[1] / away, reach = away - rock - 2.5;
		s.lane(from[0], from[1], from[0] + dx * reach, from[1] + dz * reach, 2);
		double shore = away - lagoon - 1;
		// The quay.
		for (double along = -3; along <= shore + 2.5; along += 0.5) for (double side = -5; side <= 5; side += 0.5) {
			int x = (int) Math.round(from[0] + dx * along - dz * side), z = (int) Math.round(from[1] + dz * along + dx * side);
			if (along < shore - 0.5) {
				if (Math.abs(side) < 1.8 + s.noise(x, z, 3, 132) * 0.7 && s.solid(x, -1, z) && s.floor(x, z) == 0) s.set(x, -1, z, mix(x, 0, z, "cobblestone", "stone_bricks", "gravel", "andesite"));
				continue;
			}
			boolean rim = Math.abs(side) > 4.3 || along > shore + 1.8;
			s.open(x, z, 0);
			for (int y = -7; y < 0; y++) s.set(x, y, z, y == -1 ? rim ? "polished_andesite" : mix(x, y, z, "stone_bricks", "cobblestone", "andesite", "stone_bricks") : y > -4 ? mix(x, y, z, "mossy_stone_bricks", "stone_bricks", "mossy_cobblestone") : "stone_bricks");
			s.floor(x, z, 0);
		}
		for (int side : new int[] {-4, 4}) {
			int x = (int) Math.round(from[0] + dx * (shore + 1) - dz * side), z = (int) Math.round(from[1] + dz * (shore + 1) + dx * side);
			if (s.toStart(x, z) < 2) continue;
			s.set(x, 0, z, "polished_andesite");
			s.set(x, 1, z, "stone_brick_wall");
			s.set(x, 2, z, "lantern");
			int gx = (int) Math.round(from[0] + dx * (shore - 1.5) - dz * side * 1.4), gz = (int) Math.round(from[1] + dz * (shore - 1.5) + dx * side * 1.4);
			if (s.toStart(gx, gz) > 3 && s.floor(gx, gz) >= 0) {
				goods(gx, s.floor(gx, gz), gz, 5);
				s.take(gx, gz, 2);
			}
		}
		// The pier.
		int n = 0;
		for (double along = shore + 2; along <= reach; along += 0.5, n++) {
			boolean wide = Math.abs(along - (shore + reach) / 2) < 2.6;
			double half = wide ? 2.6 : 1.3;
			for (double side = -half; side <= half; side += 0.5) {
				int x = (int) Math.round(from[0] + dx * along - dz * side), z = (int) Math.round(from[1] + dz * along + dx * side);
				if (s.solid(x, 0, z) || s.floor(x, z) == 0 && s.solid(x, -1, z) && !s.get(x, -1, z).contains("planks")) continue;
				s.set(x, -1, z, mix(x, 0, z, "spruce_planks", "spruce_planks", "stripped_spruce_wood[axis=x]", "oak_planks"));
				s.floor(x, z, 0);
			}
			if (n % 8 != 3) continue;
			for (double side : new double[] {-half - 0.7, half + 0.7}) {
				int x = (int) Math.round(from[0] + dx * along - dz * side), z = (int) Math.round(from[1] + dz * along + dx * side);
				if (s.floor(x, z) >= 0) continue;
				int bed = -1;
				while (bed > -9 && !s.solid(x, bed, z)) bed--;
				s.column(x, bed + 1, 0, z, "stripped_spruce_log");
				if (n % 16 == 3) {
					s.set(x, 1, z, "spruce_fence");
					s.set(x, 2, z, "lantern");
				} else s.set(x, 1, z, "spruce_slab");
				// A ladder up from the water.
				String way = facing(-dz * side, dx * side);
				int lx = x + (way.equals("east") ? 1 : way.equals("west") ? -1 : 0), lz = z + (way.equals("south") ? 1 : way.equals("north") ? -1 : 0);
				if (s.floor(lx, lz) < 0 && !s.solid(lx, -2, lz)) for (int y = -4; y < 1; y++) s.set(lx, y, lz, "ladder[facing=" + way + "]");
			}
		}
	}

	/** Big ships, wherever there's enough water for them. */
	private void ships() {
		Ship.Look[] looks = {
			new Ship.Look("spruce", "dark_oak", "dark_oak", "spruce", "dark_oak", "black", "gray", "black"),
			new Ship.Look("oak", "spruce", "spruce", "oak", "spruce", "white", "red", "red"),
			new Ship.Look("mangrove", "dark_oak", "dark_oak", "spruce", "oak", "white", "white", "yellow"),
			new Ship.Look("acacia", "spruce", "spruce", "oak", "spruce", "yellow", "white", "light_blue"),
		};
		int want = r < 30 ? 2 : r < 50 ? 4 : 7, made = 0, half = r < 30 ? 6 : r < 50 ? 9 : 12, wide = r < 30 ? 2 : 3;
		List<int[]> decks = new ArrayList<>();
		for (int size = half; size >= Math.max(6, half - 3) && made < want; size--) for (int i = 0; i < 900 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(rock + 3, lagoon - 2));
			int turn = s.random.nextInt(4);
			boolean room = true;
			for (int k = -size - 1; k <= size + 1 && room; k++) for (int w = -wide - 1; w <= wide + 1 && room; w++) {
				// The bow is narrow.
				if (k < -size * 0.6 && Math.abs(w) > wide - 1) continue;
				int x = p[0] + (turn % 2 == 0 ? w : k * (turn == 1 ? -1 : 1)), z = p[1] + (turn % 2 == 0 ? k * (turn == 0 ? 1 : -1) : w);
				room = s.floor(x, z) == SEA && "water".equals(s.get(x, -3, z)) && s.toLane(x, z) > 0 && s.empty(x, 0, z);
			}
			for (int[] other : decks) room &= Math.hypot(p[0] - other[0], p[1] - other[1]) > size + 4;
			if (!room) continue;
			Place place = new Place(p[0], 0, p[1], turn);
			new Ship(this, place, looks[made % looks.length], size, wide, 2, false).draw();
			decks.add(p);
			s.take(p[0], p[1], size * 0.8);
			plank(place, wide);
			made++;
		}
	}

	/** A gangway from the deck to the nearest pier or quay. */
	private void plank(Place ship, int wide) {
		double best = 15;
		double[] way = null;
		for (int side : new int[] {-1, 1}) for (int z = -3; z <= 3; z++) {
			int x = ship.atX(side * wide, z), c = ship.atZ(side * wide, z), sx = ship.atX(side * (wide + 1), z) - x, sz = ship.atZ(side * (wide + 1), z) - c;
			for (int out = 2; out < best; out++) {
				int px = x + sx * out, pz = c + sz * out;
				if (s.floor(px, pz) != 0 || !s.solid(px, -1, pz)) continue;
				best = out;
				way = new double[] {x, c, px, pz, side * wide, z};
				break;
			}
		}
		if (way == null) return;
		for (int y = 3; y < 6; y++) ship.clear((int) way[4], y, (int) way[5]);
		hangingBridge(way[0], 3, way[1], way[2], 0, way[3], 0, 0, "spruce", best > 5);
	}

	/** Red and white, on the cliff, with a light that burns all day. */
	private void lighthouse() {
		for (int i = 0; i < 600; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r + 4.5);
			int y = s.floor(p[0], p[1]);
			if (y < 4 || y > 10 || channel(p[0], p[1]) < 9 || beside(p[0], p[1], s.players, 0) < 7) continue;
			int tall = r < 30 ? 12 : 14, x = p[0], z = p[1];
			tower(x, z, 4.4, 4.2, y - 6, y - 1, (a, b, c) -> mix(a, b, c, "stone_bricks", "cobblestone", "andesite"));
			for (int up = 0; up < tall; up++) {
				double w = 3.3 - 1.1 * up / tall;
				String color = up / 3 % 2 == 0 ? "white_concrete" : "red_concrete";
				tube(x, z, w, 1.2, y + up, y + up, (a, b, c) -> color);
				if (up % 3 == 1) s.set(x + (int) Math.round(w), y + up, z, "glass_pane");
			}
			int top = y + tall;
			tower(x, z, 3.4, 3.4, top, top, (a, b, c) -> "polished_andesite");
			s.around(x, z, 2.6, 3.4, (a, c, d) -> s.set(a, top + 1, c, "iron_bars"));
			tower(x, z, 1.5, 1.5, top + 1, top + 3, (a, b, c) -> Math.hypot(a - x, c - z) < 1 ? "sea_lantern" : "yellow_stained_glass");
			spire(x, top + 4, z, 2.4, 3, (a, b, c) -> "red_concrete", "red_concrete");
			// A little house at its foot.
			s.take(x, z, 5);
			return;
		}
	}

	private void town() {
		int want = r < 30 ? 4 : r < 50 ? 8 : 15, made = 0;
		for (int i = 0; i < 2500 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(lagoon + 3.5, r - 2));
			int w = 2 + s.random.nextInt(r < 30 ? 1 : 2), y = 0;
			if (!s.free(p[0], p[1], w + 1.8) || channel(p[0], p[1]) < w + 6) continue;
			boolean flat = true;
			for (int a = -w; a <= w; a += w) for (int c = -w; c <= w; c += w) flat &= s.floor(p[0] + a, p[1] + c) >= 0 && s.floor(p[0] + a, p[1] + c) < 3;
			if (!flat) continue;
			house(new Place(p[0], y, p[1], lookIn(p[0], p[1])), w, 2, chance(0.55), LOOKS[made % LOOKS.length]);
			for (int a = -w - 1; a <= w + 1; a++) for (int c = -w - 1; c <= w + 1; c++) if (Math.max(Math.abs(a), Math.abs(c)) > w) s.floor(p[0] + a, p[1] + c, Math.max(0, Math.min(1, s.floor(p[0] + a, p[1] + c))));
			s.take(p[0], p[1], w + 1.6);
			made++;
		}
		// A crane, stalls with fish, nets that dry in the sun, and cannons that watch the way in.
		s.spread(r < 30 ? 60 : 90, 2, lagoon + 2, r - 1.5, (x, y, z) -> {
			if (y < 0) return;
			Place p = new Place(x, y, z, lookIn(x, z));
			switch (s.random.nextInt(6)) {
				case 0 -> {
					p.column(0, 0, 6, 0, "stripped_spruce_log");
					for (int c = 0; c < 5; c++) p.set(0, 7, c, "stripped_spruce_log[axis=z]");
					p.set(0, 6, 1, under("spruce", "south"));
					p.set(0, 6, 4, "iron_chain");
					p.set(0, 5, 4, "iron_chain");
					p.set(0, 4, 4, "barrel[facing=up]");
					p.set(1, 0, 0, stairs("spruce", "west"));
					p.set(-1, 0, 0, stairs("spruce", "east"));
				}
				case 1, 2 -> {
					String cloth = s.pick("red", "light_blue", "yellow", "lime");
					for (int a : new int[] {-1, 1}) {
						p.column(a, 0, 2, 1, "spruce_fence");
						p.column(a, 0, 1, -1, "spruce_fence");
						p.set(a, 2, -1, "spruce_fence");
					}
					for (int a = -1; a <= 1; a++) {
						p.set(a, 0, 1, "barrel[facing=up]");
						for (int c = -1; c <= 2; c++) p.set(a, 3, c, (a & 1) == 0 ? "white_wool" : cloth + "_wool");
					}
					p.clear(0, 1, 1);
					p.set(-1, 0, 1, "blue_ice");
					p.set(0, 0, 1, "barrel[facing=up]");
					p.set(1, 0, 1, "dried_kelp_block");
				}
				case 3 -> {
					for (int a : new int[] {-2, 2}) p.column(a, 0, 3, 0, "stripped_oak_log");
					for (int a = -1; a <= 1; a++) {
						p.set(a, 3, 0, "stripped_oak_log[axis=x]");
						for (int up = 0; up < 3; up++) if (chance(0.8)) p.set(a, up, 0, "white_stained_glass_pane");
					}
				}
				case 4 -> {
					p.set(0, 0, 0, "dark_oak_planks");
					p.set(0, 0, 1, "dark_oak_slab");
					p.set(0, 1, 0, "black_concrete");
					p.set(0, 1, 1, "polished_blackstone");
					p.set(0, 1, 2, "polished_blackstone_wall");
					for (int side : new int[] {-1, 1}) p.set(side, 0, 0, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
					p.set(1, 0, -1, "black_concrete_powder");
				}
				default -> goods(x, y, z, 6);
			}
		});
	}

	/** Small boats, buoys and barrels. */
	private void floating() {
		int bits = (int) (r * r / 190.0);
		for (int i = 0, made = 0; i < 900 && made < bits; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(rock + 3, lagoon));
			boolean room = s.free(p[0], p[1], 2);
			for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) room &= "water".equals(s.get(p[0] + a, -2, p[1] + c)) && s.empty(p[0] + a, -1, p[1] + c) && s.empty(p[0] + a, 0, p[1] + c);
			if (!room) continue;
			Place p1 = new Place(p[0], -2, p[1], s.random.nextInt(4));
			switch (made % 3) {
				case 0 -> {
					// A rowing boat.
					for (int c = -2; c <= 2; c++) {
						int w = Math.abs(c) == 2 ? 0 : 1;
						for (int a = -w; a <= w; a++) p1.set(a, 0, c, "spruce_planks");
						if (w == 1) for (int side : new int[] {-1, 1}) p1.set(side, 1, c, "oak_slab");
					}
					p1.set(0, 1, -2, stairs("oak", "south"));
					p1.set(0, 1, 2, stairs("oak", "north"));
					p1.set(0, 1, 1, "barrel[facing=up]");
					for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) s.floor(p1.atX(a, c), p1.atZ(a, c), 0);
				}
				case 1 -> {
					p1.set(0, 0, 0, "red_concrete");
					p1.set(0, 1, 0, "white_concrete");
					p1.set(0, 2, 0, "red_concrete");
					p1.set(0, 3, 0, "lantern");
				}
				default -> {
					for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) p1.set(a, 0, c, "stripped_oak_log[axis=x]");
					p1.set(0, 1, 0, "chest[facing=south]");
					p1.set(1, 1, 1, "barrel[facing=up]");
				}
			}
			s.take(p[0], p[1], 2.5);
			made++;
		}
		for (int i = 0; i < r * 6; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(0, r + 9));
			int bed = -3;
			while (bed > -10 && "water".equals(s.get(p[0], bed, p[1]))) bed--;
			if (bed == -3 || !s.solid(p[0], bed, p[1])) continue;
			if (chance(0.3) && bed < -5) for (int y = bed + 1; y < bed + 2 + s.random.nextInt(3); y++) s.set(p[0], y, p[1], "kelp_plant");
			else s.set(p[0], bed + 1, p[1], "seagrass");
		}
	}

	private void green() {
		s.spread(34, 1.4, lagoon + 1, r + 1, (x, y, z) -> {
			if (y < 0) return;
			if (chance(0.7)) palmTree(x, y, z, between(6, 10));
			else boulder(x, y, z, 1.5, 1.2, (a, b, c) -> mix(a, b, c, "stone", "andesite", "mossy_cobblestone"));
		});
		for (int i = 0; i < r * 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 1.5, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y < 1 || y > 15 || !s.free(p[0], p[1], 1.8) || !s.solid(p[0], y - 1, p[1])) continue;
			if (chance(0.4)) palmTree(p[0], y, p[1], between(5, 9));
			else shrub(p[0], y, p[1], between(1.2, 2.2), "jungle", "azalea", "oak");
			s.take(p[0], p[1], 2);
		}
		bloom(0.5, 0.5, lagoon, r + 11, "poppy", "dandelion", "oxeye_daisy", "allium");
		s.ring(lagoon - 3, r, (x, z, d) -> {
			if (s.floor(x, z) >= 0 && chance(0.02) && s.empty(x, s.floor(x, z), z) && "sand".equals(s.get(x, s.floor(x, z) - 1, z)) && s.toLane(x, z) > 0) s.set(x, s.floor(x, z), z, s.pick("dead_bush", "short_dry_grass", "turtle_egg[eggs=2]"));
		});
		vines(0.02, r + 9, 3);
	}
}
