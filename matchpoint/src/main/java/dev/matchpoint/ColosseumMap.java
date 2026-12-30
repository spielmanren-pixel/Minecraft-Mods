package dev.matchpoint;

/** Open sand under rows of marble seats. Half of the outer wall fell down long ago, and green grew into it. */
final class ColosseumMap extends Craft {
	private static final int SEATS = 4;
	private final double fallen;
	private final int arches, tier;

	ColosseumMap(Sketch s) {
		super(s);
		// The broken side is never behind the emperor.
		fallen = Math.PI / s.players + Math.PI * 0.62;
		arches = (int) Math.round(Math.TAU * (r + 12) / 7.2);
		tier = r < 30 ? 6 : 7;
		deep = 15;
	}

	@Override
	double edge(int x, int z) {
		double a = angle(x, z);
		return r + 13.7 + s.noise(Math.cos(a) * 9, Math.sin(a) * 9, 2.6, 40) * 0.5;
	}

	/** How much of the building is missing here, from 0 to 1. */
	private double ruin(int x, int z) {
		double off = Math.abs(Math.IEEEremainder(angle(x, z) - fallen, Math.TAU));
		return 1 - Sketch.smooth(off + s.noise(x, z, 5, 101) * 0.1, 0.5, 1.15);
	}

	/** Nothing of the building is left above this. */
	private double top(int x, int z) {
		double gone = ruin(x, z);
		return tier * 3 + 2 - gone * (tier * 3 - 5) + (gone > 0.02 && gone < 0.98 ? s.noise(x, z, 2.4, 102) * 2.6 : gone * s.noise(x, z, 3, 103) * 2.2);
	}

	private String marble(int x, int y, int z) {
		double old = s.cloud(x, y, z, 5, 104);
		return old > 0.45 ? mix(x, y, z, "sandstone", "cut_sandstone", "smooth_sandstone") : old < -0.5 ? mix(x, y, z, "diorite", "calcite", "smooth_quartz") : mix(x, y, z, "smooth_sandstone", "smooth_sandstone", "cut_sandstone", "smooth_sandstone", "calcite");
	}

	void draw() {
		views(2.6);
		double sun = r * 0.52;
		land((x, z, d) -> d > r + 2 ? 0 : Math.max(0, s.noise(x, z, 5, 105) - 0.35) * 2.6 * Sketch.smooth(d, r - 4, r) * calm(x, z, 3, 8), (x, y, z, steep) -> {
			double d = Math.hypot(x, z), a = angle(x, z);
			if (d > r + 1) return s.noise(x, z, 4, 106) > 0.2 || ruin(x, z) > 0.3 ? "grass_block" : mix(x, y, z, "coarse_dirt", "sandstone", "grass_block");
			boolean worn = s.noise(x, z, 3.4, 107) + s.random.nextDouble() * 0.3 > 0.5;
			// A sun with long rays, and a ring for the chariots.
			double ray = Math.abs(Math.IEEEremainder(a, Math.TAU / 16)) * d;
			boolean rays = d > 6 && d < sun && ray < 1.5 * (1 - (d - 6) / (sun - 6)) + 0.35;
			boolean ring = Math.abs(d - sun - 1.6) < 0.62 || Math.abs(d - sun - 3.6) < 0.5;
			if (!worn && rays) return d < sun * 0.62 ? "smooth_red_sandstone" : "packed_mud";
			if (!worn && ring) return Math.abs(d - sun - 1.6) < 0.62 ? "packed_mud" : "smooth_sandstone";
			double n = s.noise(x, z, 8, 108);
			return n > 0.56 ? "smooth_sandstone" : "sand";
		}, (x, y, z) -> y > -5 ? "sandstone" : mix(x, y, z, "sandstone", "stone", "andesite", "stone", "calcite"));
		podium();
		seats();
		shell();
		cloth();
		box();
		middle();
		columns();
		rubble();
		green();
		s.glow(9, 6, 9);
	}

	/** The wall around the sand: marble, with gates, shields and lions' mouths. */
	private void podium() {
		int posts = Math.max(12, (int) Math.round(Math.TAU * r / 6));
		s.ring(r - 0.5, r + 1.6, (x, z, d) -> {
			double gate = beside(x, z, 4, Math.PI / 4), post = beside(x, z, posts, 0);
			boolean front = d < r + 0.6;
			for (int y = 0; y < SEATS; y++) {
				if (gate < 2.3 && y < 3 + (gate < 1.2 ? 1 : 0)) {
					s.set(x, y, z, front ? "iron_bars" : y == 0 && gate < 1 ? "gravel" : "black_terracotta");
					continue;
				}
				s.set(x, y, z, gate < 3.4 ? y == 3 && gate < 2.4 ? "chiseled_sandstone" : "cut_sandstone" : y == 0 ? "smooth_red_sandstone" : post < 0.62 ? "quartz_pillar" : y == 3 ? "smooth_quartz" : front && y == 2 && post > 2.2 ? "chiseled_sandstone" : marble(x, y, z));
			}
			s.set(x, SEATS, z, front ? gate < 3.4 ? "red_sandstone_slab" : "smooth_quartz_slab" : "smooth_sandstone");
			if (!front) return;
			if (post < 0.62 && gate > 3.4) s.set(x, SEATS, z, chance(0.5) ? "sandstone_wall" : "smooth_quartz");
		});
		// Torches beside the gates, flags between them.
		s.ring(r - 1.7, r - 0.5, (x, z, d) -> {
			for (int i = 0; i < 4; i++) if (s.empty(x + SIDES[i][0], 2, z + SIDES[i][1])) continue;
			else {
				if (Sketch.name(s.get(x + SIDES[i][0], 2, z + SIDES[i][1])).equals("iron_bars")) return;
				double gate = beside(x, z, 4, Math.PI / 4), flag = beside(x, z, posts, Math.PI / posts);
				String away = opposite(NAMES[i]);
				if (gate > 2.9 && gate < 3.7 && s.empty(x, 2, z)) s.set(x, 2, z, "wall_torch[facing=" + away + "]");
				else if (flag < 0.5 && s.empty(x, 2, z)) s.set(x, 2, z, s.pick("red", "red", "yellow", "white") + "_wall_banner[facing=" + away + "]");
				return;
			}
		});
	}

	/** Rows of marble, a walk halfway up, and stairs that cut them into blocks. */
	private void seats() {
		int aisles = Math.max(10, (int) Math.round(Math.TAU * r / 14));
		s.ring(r + 1.6, r + 10, (x, z, d) -> {
			int row = (int) Math.floor(d - r - 1.6), y = SEATS + row - (row > 3 ? 1 : 0);
			double gone = top(x, z);
			boolean aisle = beside(x, z, aisles, 0.2) < 0.95, walk = row == 4;
			if (y > gone) {
				// It slid down: earth, blocks of stone, and grass over it.
				int h = (int) Math.max(1, Math.min(y, gone + s.noise(x, z, 3, 109)));
				for (int up = 0; up < h; up++) s.set(x, up, z, up == h - 1 ? s.noise(x, z, 3, 110) > -0.1 ? "grass_block" : mix(x, up, z, "coarse_dirt", "sandstone", "gravel") : mix(x, up, z, "dirt", "sandstone", "dirt"));
				s.floor(x, z, h);
				return;
			}
			for (int up = Math.max(0, y - 2); up < y; up++) s.set(x, up, z, "sandstone");
			if (walk) {
				s.set(x, y, z, "smooth_red_sandstone");
				s.set(x, y + 1, z, "");
				s.clear(x, y + 1, z);
			} else s.set(x, y, z, aisle ? stairs(row % 2 == 0 ? "sandstone" : "red_sandstone", facing(x, z)) : stairs(s.cloud(x, y, z, 5, 111) > 0.4 ? "sandstone" : s.cloud(x, y, z, 5, 111) < -0.45 ? "quartz" : "smooth_sandstone", facing(x, z)));
			s.floor(x, z, y + 1);
			// What the crowd left on its seats.
			if (!aisle && !walk && ruin(x, z) < 0.3 && s.noise(x, z, 6, 112) > 0.05 && chance(0.2)) s.set(x, y + 1, z, s.pick("red", "red", "white", "yellow", "orange", "light_blue") + "_carpet");
		});
	}

	/** The outside: three floors of arches with lit halls behind them. */
	private void shell() {
		int roof = tier * 3 - 1;
		s.ring(r + 10, r + 13.1, (x, z, d) -> {
			double post = beside(x, z, arches, 0), limit = top(x, z), half = Math.PI * d / arches, center = half - post;
			boolean out = d > r + 11.7;
			for (int y = -1; y <= roof; y++) {
				if (y > limit) break;
				int floor = Math.min(2, (y + 1) / tier), up = y + 1 - floor * tier;
				String block;
				if (up == tier - 1 || y == roof) block = d > r + 12.5 ? "smooth_quartz" : "smooth_sandstone";
				else if (!out) {
					// The hall behind the arches.
					if (d > r + 10.9) {
						if (center < 0.5 && up == tier - 2) s.set(x, y, z, "lantern[hanging=true]");
						else if (up == 0 && y >= 0) s.set(x, y, z, "sandstone");
						continue;
					}
					block = up == 0 ? "sandstone" : fade(up / 5.0, "packed_mud", "brown_terracotta", "brown_terracotta", "gray_terracotta");
				} else {
					double open = floor == 2 ? up < 2 || up > tier - 3 ? 0 : 1.1 : up == 0 && floor > 0 ? 0 : up == tier - 2 ? 1 : 2.1;
					if (center < open) {
						if (up == 1 && floor == 1 && d > r + 12.4) s.set(x, y, z, "sandstone_wall");
						continue;
					}
					boolean pillar = post < 0.62;
					if (d > r + 12.5 && !pillar) continue;
					block = pillar && d > r + 12.3 ? up == 0 || up == tier - 2 ? "chiseled_quartz_block" : "quartz_pillar" : marble(x, y, z);
				}
				s.set(x, y, z, block);
			}
			if (limit > roof && out) s.set(x, roof + 1, z, post < 0.62 || center < 0.5 ? "smooth_quartz" : "smooth_sandstone_slab");
			s.floor(x, z, (int) Math.min(roof + 1, limit) + 1);
		});
		// The hall on top, open to the inside, with a row of thin columns.
		s.ring(r + 9.4, r + 10.4, (x, z, d) -> {
			double post = beside(x, z, arches * 2, 0);
			for (int y = 10; y <= roof - 1; y++) {
				if (y > top(x, z)) break;
				if (y == 10) s.set(x, y, z, "smooth_sandstone");
				else if (y >= roof - 2) s.set(x, y, z, y == roof - 2 ? "smooth_quartz" : "smooth_sandstone_slab");
				else if (post < 0.55) s.set(x, y, z, "quartz_pillar");
			}
		});
	}

	/** Cloth on ropes over the best seats, red and white. */
	private void cloth() {
		int sails = (int) Math.round(arches / 1.5);
		s.ring(r + 1, r + 11, (x, z, d) -> {
			if (ruin(x, z) > 0.02) return;
			double a = (angle(x, z) + Math.PI) / Math.TAU * sails;
			int sail = (int) Math.floor(a);
			double across = a - sail, t = (r + 11 - d) / 10;
			if (Math.floorMod(sail * 7, 5) == 0 || t > 0.72 + 0.24 * Math.sin(across * Math.PI)) return;
			double h = tier * 3 + 1.4 - t * 4.2 - Math.sin(across * Math.PI) * 1.3 - Math.sin(t * Math.PI) * 0.8;
			String wool = (int) Math.floor(a * 2) % 2 == 0 ? "red_wool" : "white_wool";
			s.set(x, (int) Math.round(h), z, wool);
		});
	}

	/** Where the emperor sits. */
	private void box() {
		double a = fallen + Math.PI;
		double snap = Math.round(a / (Math.PI / 2)) * (Math.PI / 2);
		int[] at = {(int) Math.round(Math.cos(snap) * (r + 4)), (int) Math.round(Math.sin(snap) * (r + 4))};
		Place p = new Place(at[0], SEATS + 1, at[1], lookIn(at[0], at[1]));
		int w = r < 30 ? 3 : 4;
		p.open(-w, 1, -4, w, 16, 3);
		p.box(-w, -4, -3, w, 0, 3, (x, y, z) -> y == 0 ? Math.abs(x) == w || z == 3 ? "smooth_quartz" : "red_concrete" : z == 3 || Math.abs(x) == w ? Math.abs(x) % 2 == 0 ? "quartz_pillar" : "smooth_quartz" : "sandstone");
		for (int x = -w; x <= w; x += w) for (int z : new int[] {-3, 2}) if (x != 0) {
			p.column(x, 1, 6, z, "quartz_pillar");
			p.set(x, 7, z, "chiseled_quartz_block");
		}
		for (int x = -w; x <= w; x++) {
			if (Math.abs(x) < w && x != 0) p.set(x, 1, 3, "iron_bars");
			else p.set(x, 1, 3, "smooth_quartz");
			p.column(x, 1, 7, -4, Math.abs(x) % 2 == 0 ? "smooth_quartz" : "red_terracotta");
		}
		// A roof with a low gable, and gold on it.
		p.box(-w - 1, 8, -4, w + 1, 8, 3, (x, y, z) -> z == 3 ? x % 2 == 0 ? "chiseled_quartz_block" : "smooth_quartz" : "smooth_quartz");
		for (int row = 0; row * 2 <= w + 1; row++) for (int x = -w - 1 + row * 2; x <= w + 1 - row * 2; x++) for (int z = -4; z <= 3; z++) p.set(x, 9 + row, z, z == 3 && x == 0 && row == 0 ? "gold_block" : z == 3 ? "smooth_quartz" : "brick_slab");
		for (int x = -w + 1; x < w; x++) p.set(x, 7, 2, (x & 1) == 0 ? "red_wool" : "yellow_wool");
		p.set(0, 1, -2, "gold_block");
		p.set(0, 2, -3, "red_wool");
		p.set(0, 3, -3, "red_wool");
		p.set(0, 1, -1, "quartz_stairs[facing=north]");
		p.set(-1, 1, -2, "quartz_stairs[facing=west]");
		p.set(1, 1, -2, "quartz_stairs[facing=east]");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 2, 1, -2, "gold_block");
			p.set(side * 2, 2, -2, "lantern");
			for (int y = -3; y <= -1; y++) p.set(side * 2, y, 4, y == -1 ? "yellow_wool" : "red_wool");
		}
		p.set(0, 6, 0, "lantern[hanging=true]");
		p.set(0, 7, 0, "smooth_quartz");
	}

	/** Three low steps, with four stone needles around them. */
	private void middle() {
		double size = r < 30 ? 4.6 : 5.6;
		s.disc(size, (x, z, d) -> {
			if (d > size - 1) s.set(x, 0, z, "smooth_quartz_slab");
			else {
				s.set(x, 0, z, d < 1.2 ? "gold_block" : d < 2.4 ? "red_terracotta" : Math.floorMod((int) Math.floor(angle(x, z) / Math.TAU * 16), 2) == 0 ? "smooth_sandstone" : "smooth_quartz");
				s.floor(x, z, 1);
			}
		});
		double out = size + 1.6;
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i + (s.players == 8 ? Math.PI / 8 : 0);
			int[] p = s.polar(a, out);
			for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0, 0}}) s.set(p[0] + side[0], 0, p[1] + side[1], side[0] == 0 && side[1] == 0 ? "smooth_quartz" : stairs("smooth_quartz", facing(-side[0], -side[1])));
			int tall = r < 30 ? 5 : 7;
			for (int y = 1; y <= tall; y++) s.set(p[0], y, p[1], y == tall ? "smooth_quartz" : y % 3 == 1 ? "chiseled_sandstone" : "cut_sandstone");
			s.set(p[0], tall + 1, p[1], "gold_block");
			s.set(p[0], tall + 2, p[1], "lightning_rod[facing=up]");
			s.take(p[0], p[1], 1.6);
		}
		s.take(0, 0, size + 0.5);
	}

	/** A drum of marble as thick as three blocks, whole or broken off. */
	private void pillar(int x, int z, int tall, boolean whole) {
		int y = s.floor(x, z);
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) {
			boolean corner = a != 0 && c != 0;
			s.set(x + a, y - 1, z + c, "smooth_sandstone");
			s.set(x + a, y, z + c, corner ? "smooth_quartz_slab" : a == 0 && c == 0 ? "smooth_quartz" : stairs("smooth_quartz", facing(-a, -c)));
			if (corner) continue;
			int up = whole ? tall : a == 0 && c == 0 ? tall : Math.max(1, tall - 1 - (a + c + 2) / 2 - s.random.nextInt(2));
			for (int b = 1; b <= up; b++) s.set(x + a, y + b, z + c, s.cloud(x + a, y + b, z + c, 3, 113) > 0.42 ? "calcite" : "quartz_pillar");
			if (!whole) s.set(x + a, y + up + 1, z + c, chance(0.6) ? "quartz_slab" : "quartz_stairs[facing=" + s.pick(NAMES) + "]");
		}
		if (whole) for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) s.set(x + a, y + tall + 1, z + c, a == 0 && c == 0 ? "smooth_quartz" : a != 0 && c != 0 ? "smooth_quartz_slab[type=top]" : under("smooth_quartz", facing(-a, -c)));
	}

	/** What's left of a ring of columns, some still carrying their beams. */
	private void columns() {
		int count = Math.max(6, (int) Math.round(r / 3.6));
		if (count % s.players == 0 && s.players > 2) count++;
		double way = r < 30 ? r * 0.8 : r * 0.7;
		int tall = r < 30 ? 6 : 8;
		int[][] at = new int[count][];
		boolean[] whole = new boolean[count];
		for (int i = 0; i < count; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / count, way);
			if (!s.free(p[0], p[1], 1.6)) continue;
			at[i] = p;
			whole[i] = i % 6 < 4;
			pillar(p[0], p[1], whole[i] ? tall : 2 + s.random.nextInt(3), whole[i]);
			s.take(p[0], p[1], 2);
		}
		for (int i = 0; i < count; i++) {
			int j = (i + 1) % count;
			if (at[i] == null || at[j] == null || !whole[i] || !whole[j]) continue;
			double far = Math.hypot(at[i][0] - at[j][0], at[i][1] - at[j][1]);
			for (double t = 0; t <= 1; t += 0.4 / far) for (double w = -0.5; w <= 0.5; w += 0.5) {
				double nx = (at[j][1] - at[i][1]) / far, nz = -(at[j][0] - at[i][0]) / far;
				int x = (int) Math.round(at[i][0] + (at[j][0] - at[i][0]) * t + nx * w), z = (int) Math.round(at[i][1] + (at[j][1] - at[i][1]) * t + nz * w);
				s.set(x, tall + 2, z, marble(x, tall + 2, z));
				s.set(x, tall + 3, z, Math.abs(t * far - Math.round(t * far / 2) * 2) < 0.5 ? "smooth_quartz" : "smooth_sandstone_slab");
			}
		}
		// An inner ring on bigger maps.
		if (r < 34) return;
		int inner = Math.max(6, (int) Math.round(r / 6.0));
		for (int i = 0; i < inner; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.25) / inner, r * 0.4);
			if (!s.free(p[0], p[1], 1.4)) continue;
			pillar(p[0], p[1], 2 + s.random.nextInt(4), i % 3 == 0);
			s.take(p[0], p[1], 2);
		}
	}

	private void rubble() {
		s.spread(r < 30 ? 90 : 115, 1.9, 9, r - 3, (x, y, z) -> {
			switch (s.random.nextInt(6)) {
				case 0, 1 -> {
					// A column that fell and broke into drums.
					boolean along = s.random.nextBoolean();
					for (int i = -3; i <= 3; i++) {
						if (i == 1) continue;
						int px = x + (along ? i : 0), pz = z + (along ? 0 : i);
						int side = i > 1 ? 1 : 0;
						for (int up = 0; up < 2; up++) for (int w = 0; w < 2; w++) if (!(up == 1 && w == 1) && !(i == 3 && up == 1)) s.set(px + (along ? 0 : w + side), y + up, pz + (along ? w + side : 0), "quartz_pillar[axis=" + (along ? "x" : "z") + "]");
					}
					s.set(x + (along ? 1 : -1), y, z + (along ? -1 : 1), "quartz_slab");
				}
				case 2 -> goods(x, y, z, 6, "barrel[facing=up]", "barrel[facing=east]", "hay_block", "spruce_planks", "hay_block[axis=x]");
				case 3 -> {
					// Shields and spears on a rack.
					for (int i = -1; i <= 1; i++) {
						s.set(x + i, y, z, i == 0 ? "stripped_spruce_wood" : "spruce_fence");
						s.set(x + i, y + 1, z, "spruce_fence");
						s.set(x + i, y + 2, z, i == 0 ? "lightning_rod[facing=up]" : "spruce_fence");
					}
					s.set(x, y + 1, z + 1, "red_wall_banner[facing=south]");
					s.set(x - 1, y + 1, z + 1, "spruce_trapdoor[facing=south,half=bottom,open=true]");
					s.set(x + 1, y + 1, z + 1, "spruce_trapdoor[facing=south,half=bottom,open=true]");
				}
				case 4 -> boulder(x, y, z, 1.7, 1.2, (a, b, c) -> mix(a, b, c, "cut_sandstone", "smooth_sandstone", "calcite", "sandstone"));
				default -> {
					// A chariot without its horses.
					Place p = new Place(x, y, z, s.random.nextInt(4));
					for (int a = -1; a <= 1; a++) for (int c = -1; c <= 0; c++) p.set(a, 1, c, "red_terracotta");
					for (int side : new int[] {-2, 2}) for (int up = 0; up < 2; up++) for (int c = -1; c <= 0; c++) p.set(side, up, c, "dark_oak_trapdoor[facing=" + (side < 0 ? "west" : "east") + ",open=true]");
					for (int a = -1; a <= 1; a++) p.set(a, 2, 1, a == 0 ? "gold_block" : "red_concrete");
					p.set(0, 1, 1, "gold_block");
					p.set(0, 1, 2, "spruce_fence");
					p.set(0, 1, 3, "spruce_fence");
					p.set(0, 0, 4, "spruce_fence");
				}
			}
		});
		// Swords in the sand would be nice. Bones and dry grass have to do.
		s.sprinkle(0.012, 7, r - 1, (x, y, z) -> {
			String ground = Sketch.name(s.get(x, y - 1, z));
			if (s.toStart(x, z) > 2) s.set(x, y, z, ground.equals("sand") ? s.pick("dead_bush", "short_dry_grass", "tall_dry_grass", "short_dry_grass", "skeleton_skull[rotation=5]") : "sandstone_slab");
		});
	}

	private void cypress(int x, int y, int z, int tall) {
		s.column(x, y, y + tall - 2, z, "spruce_log");
		for (int up = 1; up <= tall; up++) {
			double t = (double) up / tall, w = up == tall ? 0.4 : t > 0.8 ? 0.9 : t < 0.12 ? 0.9 : 1.45;
			int fy = y + up;
			s.around(x, z, -1, w, (a, c, d) -> {
				if (d < 1.2 || !chance(0.3)) s.add(a, fy, c, "dark_oak_leaves[persistent=true]");
			});
		}
	}

	/** Ivy, olive trees in the broken half, and cypresses outside. */
	private void green() {
		s.ring(r + 3, r + 13, (x, z, d) -> {
			int y = s.floor(x, z);
			String ground = s.get(x, y - 1, z);
			if (!"grass_block".equals(ground) || !s.empty(x, y, z)) return;
			if (chance(0.012) && y < 12) tree(x, y, z, "oak", between(4, 6), between(2.4, 3.2), 0.6, 3, 0, "oak", "azalea", "oak");
			else if (chance(0.05)) shrub(x, y, z, between(1, 1.6), "oak", "azalea", "flowering_azalea");
			else if (chance(0.5)) s.set(x, y, z, s.pick("short_grass", "short_grass", "fern", "poppy", "oxeye_daisy"));
		});
		// Cypresses, as thin as candles, in the gap and outside.
		int rows = (int) (r * 0.7);
		for (int i = 0; i < rows * 6; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 6, r + 13));
			int y = s.floor(p[0], p[1]);
			if (ruin(p[0], p[1]) < 0.75 || y > 9 || !s.free(p[0], p[1], 1.4) || !"grass_block".equals(s.get(p[0], y - 1, p[1]))) continue;
			cypress(p[0], y, p[1], (int) between(9, 15));
			s.take(p[0], p[1], 1.6);
		}
		// Ivy climbs up the columns.
		s.disc(r - 1, (x, z, d) -> {
			if (s.noise(x, z, 6, 115) < 0.1) return;
			for (int y = 10; y > 0; y--) {
				if (!s.empty(x, y, z) || !chance(0.16)) continue;
				for (int i = 0; i < 4; i++) {
					String on = s.get(x + SIDES[i][0], y, z + SIDES[i][1]);
					if (on == null || !on.contains("quartz") && !on.contains("calcite") && !on.contains("sandstone") || !Sketch.full(on)) continue;
					int far = 1 + s.random.nextInt(4);
					for (int down = 0; down < far && s.empty(x, y - down, z) && y - down > 0; down++) s.set(x, y - down, z, "vine[" + NAMES[i] + "=true]");
					break;
				}
			}
		});
		s.ring(r - 1, r + 13.6, (x, z, d) -> {
			double gone = ruin(x, z);
			for (int y = tier * 3; y >= Math.min(1, s.floor(x, z)); y--) {
				if (!s.empty(x, y, z) || !chance((0.03 + 0.14 * gone) * (0.4 + Math.max(0, s.noise(x, z, 5, 114)) * 3))) continue;
				for (int i = 0; i < 4; i++) {
					if (!s.solid(x + SIDES[i][0], y, z + SIDES[i][1])) continue;
					int far = 2 + s.random.nextInt(5);
					for (int down = 0; down < far && s.empty(x, y - down, z); down++) s.set(x, y - down, z, "vine[" + NAMES[i] + "=true]");
					break;
				}
			}
		});
	}
}
