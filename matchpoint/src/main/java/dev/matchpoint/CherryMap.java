package dev.matchpoint;

/** A pagoda on a rock in a still pond, a red bridge that leads to it, and old cherry trees all around. */
final class CherryMap extends Site {
	private static final double SOUTH = Math.PI / 2, NORTH = -Math.PI / 2, SPIT = SOUTH + 0.8;
	/** How far the pond reaches, how wide the rock in it is, and half of how wide the pagoda is. */
	private final double pond, rock;
	private final int half;
	private final double gx, gz, garden;

	CherryMap(Sketch s) {
		super(s);
		half = r < 30 ? 3 : r < 34 ? 4 : r < 55 ? 5 : 6;
		rock = half + 6.5;
		pond = Math.max(rock + 6, 21 * k);
		gx = r * 0.6;
		gz = r * 0.36;
		garden = 7.5 * m;
	}

	/** The shore: less than nothing over water. */
	private double shore(double x, double z) {
		double a = Math.atan2(z, x), d = far(x, z);
		// To the southwest the land reaches all the way to the rock.
		double reach = pond * (1 + 0.13 * Math.cos(a * 2 + 0.9) + 0.06 * Math.sin(a * 3)) + s.noise(x, z, 7, 3) * 1.2;
		// The spit gets narrower towards the rock.
		double spit = Sketch.fromLine(x, z, Math.cos(SPIT) * pond * 1.25, Math.sin(SPIT) * pond * 1.25, 0, 0) - (3.2 + Sketch.smooth(d, rock, pond * 1.2) * 6 * m) + s.noise(x, z, 5, 12);
		return Math.max(-Forms.melt(-(d - reach), spit, 3), rock - d + s.noise(x, z, 5, 3) * 0.9);
	}

	private double hill(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), edge = r + 1.5 + s.noise(x, z, 9, 4) * 2.2, north = Math.pow(Math.max(0, Math.cos(a - NORTH - 0.35)), 3);
		// Terraces with grass on them, each one cut back by the rain in other places than the one below.
		edge += 1.3 * Math.sin(a * 11 + s.noise(x, z, 14, 32) * 3);
		double first = (2.4 + 1.2 * s.noise(x, z, 16, 5) + north) * Sketch.smooth(d, edge, edge + 0.9);
		double second = (2.4 + north * 3) * Sketch.smooth(d + s.noise(x, z, 7, 7) * 1.6, edge + 3.4, edge + 4.3);
		double third = (1.6 + 1.4 * s.noise(x, z, 12, 33) + north * 4.5) * Sketch.smooth(d + s.noise(x, z, 6, 34) * 1.6, edge + 6.8, edge + 7.8) + north * 5 * Sketch.smooth(d + s.noise(x, z, 6, 35), edge + 9.4, edge + 10.4);
		// One low knoll to the west, for the oldest tree.
		double kx = -r * 0.56, kz = -r * 0.3, off = far(x - kx, z - kz), knoll = Math.min(2, Math.floor(3.2 * (1 - Sketch.smooth(off + s.noise(x, z, 6, 9), 3 * k, 10 * k))));
		double soft = shore(x, z) > 2.5 && Math.abs(x) > 5 && far(x - gx, z - gz) > garden + 5 ? swell(x, z, 8, 0.42) : 0;
		return Math.round(Math.max(Math.max(first + second + third, soft), knoll * calm(x, z)) * 2) / 2.0;
	}

	@Override
	void draw() {
		s.bottom = -5;
		terrain(r + 13, this::hill, (x, y, z) -> "grass_block", Rocks.GRAY, (x, y, z) -> y < -3 ? "stone" : "dirt");
		water(r, this::shore, 0, 3, "sand");
		islet();
		ways();
		sandGarden();
		pagoda(r < 30 ? 2 : 3);
		bridge();
		hem(r + 12, "grass_block", "moss_block");
		stones();
		gate(0, gate(), r < 30 ? 4 : 5);
		blossom();
		lanterns();
		petals();
		moss();
	}

	private void islet() {
		Forms.Form f = Forms.rough(Forms.drum(0, -5, 0, 0.5, rock + 1.8, rock - 0.2), s, 1.2, 4, 8);
		rocks.stone(Forms.both(f, (x, y, z) -> shoreOnly(x, z)), -rock - 3, -5, -rock - 3, rock + 3, 0, rock + 3, -4, 2, Rocks.GRAY);
		s.disc(rock - 1.5, (x, z, d) -> {
			s.set(x, -1, z, "moss_block");
			s.floor(x, z, 0);
		});
	}

	private double shoreOnly(double x, double z) {
		return Sketch.fromLine(x, z, Math.cos(SPIT) * pond, Math.sin(SPIT) * pond, 0, 0) < 3 ? 1 : -1;
	}

	/** One path from the gate to the steps, and others that lead to the bridge, to the old tree and to the sand. */
	private void ways() {
		double q = r * 0.66;
		Forms.Flat main = way(1.6, new double[] {0, r * 0.99}, new double[] {0, shoreAt() + 1});
		Forms.Flat west = way(1.1, new double[] {-1, gate() + 3}, new double[] {-r * 0.34, r * 0.68}, new double[] {-q, r * 0.24}, new double[] {-r * 0.62, -r * 0.06}, new double[] {-r * 0.5, -r * 0.2});
		Forms.Flat east = way(1.1, new double[] {1, gate() + 3}, new double[] {r * 0.3, r * 0.68}, new double[] {gx - 2, gz + garden * 0.9});
		double sx = Math.cos(STONES) * (pond + 3), sz = Math.sin(STONES) * (pond + 3);
		Forms.Flat back = way(1.1, new double[] {sx, sz}, new double[] {sx * 1.25 + 2, sz * 1.25}, new double[] {r * 0.8, -r * 0.1}, new double[] {gx + garden * 0.9, gz - garden * 0.8});
		path(r + 1, (x, z) -> shore(x, z) < 0.6 ? 9 : Math.min(Math.min(main.at(x, z), west.at(x, z)), Math.min(east.at(x, z), back.at(x, z))), "dirt_path", "coarse_dirt", "stone_bricks");
		shade(r + 1, (x, z) -> 0.35 - shore(x, z) * 0.12, "grass_block", "moss_block");
	}

	private static final double STONES = -0.62;

	/** Where the pond ends on the way to the gate, and where the gate is. */
	private double shoreAt() {
		double z = rock + 2;
		while (z < r && shore(0, z) < 0.4) z += 0.5;
		return z;
	}

	private int gate() {
		return (int) Math.round(Math.min(shoreAt() + 3.5, s.startRadius - 4));
	}

	/** Flat stones to jump on, for whoever comes from behind. */
	private void stones() {
		double c = Math.cos(STONES), n = Math.sin(STONES);
		int i = 0;
		for (double d = rock - 1; d < pond * 1.25; d += 2.9) {
			double off = i++ % 2 == 0 ? 0.7 : -0.7, x = c * d - n * off, z = n * d + c * off;
			if (shore(x, z) > 0.6) continue;
			s.around((int) Math.round(x), (int) Math.round(z), -1, 1.2, (px, pz, away) -> {
				if (shore(px, pz) > 0) return;
				for (int y = -4; y < 0; y++) s.set(px, y, pz, y == -1 ? "smooth_stone" : "stone");
				s.floor(px, pz, 0);
			});
		}
	}

	/** Raked sand and three rocks. */
	private void sandGarden() {
		// Two circles that run into each other.
		Forms.Flat bed = (x, z) -> Forms.melt(far(x - gx, z - gz) - garden * 0.86, far(x - gx - garden * 0.75, z - gz + garden * 0.7) - garden * 0.55, 4);
		cover(r, (x, z) -> bed.at(x, z) - 1.05, "stone_bricks");
		cover(r, bed, "sand");
		cover(r, (x, z) -> Math.abs(bed.at(x, z) + 2.4) - 0.5, "smooth_sandstone");
		rocks.outcrop(gx - 1.5 * m, 0, gz - 1.2 * m, 1.7 * m + 0.4, 3.4 * m, Rocks.GRAY);
		rocks.overgrow(gx, gz, 5 * m, 0, 6, 0.5, "moss_block");
	}

	private static final String TILES = "deepslate_tiles", RIDGE = "polished_deepslate", RED = "red_concrete";

	/** A roof that swings up at its corners. */
	private void roof(double y, double out, double in, double rise, double lift) {
		Forms.Flat top = (x, z) -> {
			double a = Math.abs(x), b = Math.abs(z), far = Math.max(a, b), t = Sketch.clamp((out - far) / (out - in), 0, 1), corner = far < 0.1 ? 0 : Math.pow(Math.min(a, b) / far, 5);
			return y + rise * Math.pow(t, 1.55) + lift * corner * Math.pow(1 - t, 1.6);
		};
		Forms.Form shape = Forms.both(Forms.sheet(top, 1), (x, yy, z) -> Math.max(Math.abs(x), Math.abs(z)) - out);
		sculpt.make(shape, -out - 1, y - 2, -out - 1, out + 1, y + rise + lift + 2, out + 1, (x, yy, z, up, d) -> {
			double a = Math.abs(x), b = Math.abs(z);
			return Math.abs(a - b) < 0.6 || Math.max(a, b) > out - 0.9 ? RIDGE : TILES;
		});
		// Red beams under it.
		int e = (int) Math.floor(out) - 1;
		for (int i = -e; i <= e; i++) for (int side : new int[] {-e, e}) if (Math.abs(i) < e) {
			s.add(i, (int) Math.floor(y) - 1, side, "mangrove_slab[type=top]");
			s.add(side, (int) Math.floor(y) - 1, i, "mangrove_slab[type=top]");
		}
	}

	private void pagoda(int floors) {
		int base = 3, p = half + 3;
		s.box(-p, 0, -p, p, base - 1, p, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == p && y == base - 1 ? "polished_andesite" : "stone_bricks");
		for (int x = -p; x <= p; x++) for (int z = -p; z <= p; z++) s.floor(x, z, base);
		for (int i = 0; i < 4; i++) for (int side = -2; side <= 2; side++) for (int step = 0; step < base; step++) for (int y = 0; y <= base - 1 - step; y++) {
			int out = p + 1 + step, dx = i == 0 ? out : i == 1 ? -out : side, dz = i == 2 ? out : i == 3 ? -out : side;
			String f = i == 0 ? "west" : i == 1 ? "east" : i == 2 ? "north" : "south";
			boolean cheek = Math.abs(side) == 2;
			s.set(dx, y, dz, cheek || y < base - 1 - step ? "stone_bricks" : "polished_andesite_stairs[facing=" + f + "]");
			s.floor(dx, dz, base - step);
		}
		int y = base, h = half;
		for (int floor = 0; floor < floors; floor++) {
			int tall = floor == 0 ? 5 : 4;
			for (int x = -h; x <= h; x++) for (int z = -h; z <= h; z++) {
				int a = Math.abs(x), b = Math.abs(z), far = Math.max(a, b), other = Math.min(a, b);
				if (floor > 0) s.set(x, y - 1, z, "spruce_planks");
				if (far != h) continue;
				boolean post = other == h || other == 2;
				for (int up = 0; up < tall; up++) {
					boolean open = other < 2 && up < 3 && floor == 0;
					String block = post ? RED : open ? null : up == tall - 1 || up == 3 && other < 2 ? "stripped_mangrove_wood" : up == 0 || up == 2 ? "stripped_dark_oak_wood" : other < 2 ? "white_stained_glass" : "white_concrete";
					if (block != null) s.set(x, y + up, z, block);
				}
			}
			boolean last = floor == floors - 1;
			roof(y + tall + 0.5, h + 3.7 - floor * 0.5, last ? 0.3 : h - 0.6, last ? 4.5 : 2.4, 1.4 - floor * 0.15);
			y += tall + (last ? 4 : 2);
			h--;
		}
		s.set(0, y, 0, "gold_block");
		s.set(0, y + 1, 0, "gold_block");
		s.column(0, y + 2, y + 4, 0, "end_rod");
		s.light(0, base + 3, 0, 13);
		s.heart = base;
	}

	/** From the gate over the water to the steps: narrow, and in a long low arch. */
	private void bridge() {
		double from = rock - 1, to = shoreAt() + 1.5, mid = (from + to) / 2, span = (to - from) / 2, rise = Math.min(2.6, span * 0.4);
		Forms.Flat top = (x, z) -> {
			double t = Sketch.clamp((z - mid) / span, -1, 1);
			return rise * (1 - t * t);
		};
		for (int z = (int) Math.ceil(from); z <= to; z++) {
			int h = (int) Math.round(top.at(0, z) * 2), y = Math.floorDiv(h, 2);
			for (int x = -2; x <= 2; x++) {
				boolean edge = Math.abs(x) == 2;
				String wood = edge ? "mangrove" : "spruce";
				for (int b = y + 1; b < y + 4; b++) s.clear(x, b, z);
				if (h % 2 == 0) {
					s.clear(x, y, z);
					s.set(x, y - 1, z, y == 0 ? wood + "_planks" : wood + "_slab[type=top]");
				} else s.set(x, y, z, wood + "_slab");
				if (!edge) {
					s.floor(x, z, Math.floorDiv(h + 1, 2));
					continue;
				}
				int foot = Math.floorDiv(h + 1, 2);
				boolean post = Math.abs(z - Math.round(mid)) % 4 == 0;
				s.set(x, foot, z, post ? RED : "mangrove_fence");
				if (post) {
					s.set(x, foot + 1, z, "polished_deepslate_slab");
					for (int b = y - 2; b > -4; b--) if (!s.solid(x, b, z)) s.set(x, b, z, RED);
				}
			}
		}
	}

	/** Two posts that lean in, and two beams across them. The upper one bends up at its ends. */
	private void gate(int x, int z, int wide) {
		int high = wide + 2;
		for (int side : new int[] {-1, 1}) {
			sculpt.make(Forms.limb(x + side * (wide + 0.6), 0, z, 0.85, x + side * wide, high, z, 0.75), x + side * wide - 3, 0, z - 2, x + side * wide + 3, high, z + 2, (a, b, c, up, in) -> RED, true, false);
			s.box(x + side * (wide + 1) - 1, 0, z - 1, x + side * (wide + 1) + 1, 0, z + 1, "polished_deepslate");
		}
		s.box(x - wide - 1, high - 2, z, x + wide + 1, high - 2, z, RED);
		s.box(x - 0, high - 1, z, x, high - 1, z, "gold_block");
		Forms.Flat bend = (a, c) -> high + 0.9 + Math.pow(Math.abs(a - x) / (wide + 4.0), 2.4) * 1.7;
		sculpt.make(Forms.both(Forms.sheet((a, c) -> bend.at(a, c) + 1, 1), (a, b, c) -> Math.max(Math.abs(a - x) - wide - 4.4, Math.abs(c - z) - 1.2)), x - wide - 6, high - 1, z - 2, x + wide + 6, high + 6, z + 2, (a, b, c, up, in) -> Math.abs(c - z) == 1 ? RIDGE : TILES);
		sculpt.make(Forms.both(Forms.sheet(bend, 1.2), (a, b, c) -> Math.max(Math.abs(a - x) - wide - 3.4, Math.abs(c - z) - 0.7)), x - wide - 5, high - 1, z - 2, x + wide + 5, high + 5, z + 2, (a, b, c, up, in) -> RED, false, false);
	}

	private void blossom() {
		trees.cherry(-r * 0.56, 2, -r * 0.3, 1.75 * m, 0.2);
		double[][] at = {{NORTH + 0.24, 1.08, 1.6}, {NORTH - 0.5, 0.94, 1.15}, {-0.1, 1.02, 1.35}, {0.3, 1.14, 1.5}, {1.02, 1.0, 1.3}, {2.12, 0.98, 1.3}, {2.45, 1.14, 1.6}, {-2.75, 1.13, 1.5}};
		for (double[] t : at) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			trees.cherry(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, t[0] + Math.PI + any(-0.5, 0.5));
		}
	}

	/** What's small: petals where they'd fall, reeds and lilies at the shore, and firs in the rocks. */
	private void petals() {
		double kx = -r * 0.56, kz = -r * 0.3;
		s.disc(r + 12, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!s.empty(x, y, z) || !s.solid(x, y - 1, z)) return;
			boolean under = false;
			for (int up = y + 3; up < y + 16 && !under; up++) under = String.valueOf(s.get(x, up, z)).startsWith("cherry_leaves");
			double soft = s.noise(x, z, 4, 30);
			if (under && (on(x, z, "grass_block") || on(x, z, "moss_block")) && soft > -0.1 && s.random.nextInt(10) < 6) s.set(x, y, z, "pink_petals[flower_amount=" + (soft > 0.35 ? 4 : 2 + s.random.nextInt(2)) + "]");
			else if (!under && on(x, z, "grass_block") && soft < -0.5 && s.random.nextInt(3) == 0) s.set(x, y, z, "short_grass");
		});
		s.disc(r, (x, z, d) -> {
			double at = shore(x, z), soft = s.noise(x, z, 6, 31);
			if (at < -0.5 && at > -3.5 && soft > 0.42 && s.random.nextInt(5) < 3 && String.valueOf(s.get(x, -1, z)).equals("water")) s.add(x, 0, z, "lily_pad");
		});
		double[][] stones = {{SPIT + 0.55, 1.6}, {SPIT - 0.62, 1.3}, {NORTH + 0.25, 1.9}, {NORTH - 0.6, 1.3}, {0.62, 1.4}};
		for (double[] t : stones) {
			double d = pond;
			while (shore(Math.cos(t[0]) * d, Math.sin(t[0]) * d) > 0 && d > rock) d -= 0.5;
			while (shore(Math.cos(t[0]) * d, Math.sin(t[0]) * d) < 0.8 && d < r) d += 0.5;
			rocks.outcrop(Math.cos(t[0]) * d, -1, Math.sin(t[0]) * d, t[1] * m + 0.8, t[1] * any(0.7, 1.1) * m + 1, Rocks.GRAY);
			rocks.overgrow(Math.cos(t[0]) * d, Math.sin(t[0]) * d, t[1] * 2 * m + 2, 0, 7, 0.62, "moss_block");
		}
		// Green on the ledges of the cliff.
		for (int i = 0; i < 34 * k; i++) {
			double a = i * 2.39996, d = r + 3 + (i * 7 % 11) * 0.8, x = Math.cos(a) * d, z = Math.sin(a) * d;
			int px = (int) Math.round(x), pz = (int) Math.round(z), y = s.floor(px, pz);
			if (!on(px, pz, "grass_block") || !s.empty(px, y, pz)) continue;
			bush(x, y - 0.3, z, any(1.1, 1.9) * m, any(1, 1.7), i % 3 == 0 ? new String[] {"azalea", "flowering_azalea"} : new String[] {"azalea"});
		}
		double[][] firs = {{NORTH + 0.05, 1.2, 15}, {NORTH - 0.2, 1.24, 12}, {NORTH + 0.45, 1.25, 13}, {NORTH - 0.75, 1.2, 12}, {0.62, 1.25, 11}, {2.2, 1.26, 12}, {-2.35, 1.24, 13}};
		for (double[] t : firs) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			if (far(x, z) < r + 11.5) trees.fir(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, 3.4 * m, false, "spruce", "spruce", "dark_oak");
		}
	}

	/** Stone lanterns next to the ways, one here and one there. */
	private void lanterns() {
		int put = 0, most = (int) Math.round(14 * k);
		for (int i = 0; i < 700 && put < most; i++) {
			double a = i * 2.39996, d = r * (0.3 + 0.66 * ((i * 7 % 31) / 31.0));
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d), y = s.floor(x, z);
			if (s.toStart(x, z) < 5 || shore(x, z) < 1 || !s.free(x, z, 5 * m) || !s.empty(x, y, z) || !(on(x, z, "grass_block") || on(x, z, "moss_block"))) continue;
			boolean way = false;
			for (int[] side : SIDES) way |= on(x + side[0] * 2, z + side[1] * 2, "dirt_path");
			if (!way) continue;
			put++;
			s.take(x, z, 5 * m);
			s.set(x, y - 1, z, "stone_bricks");
			s.set(x, y, z, "stone_brick_wall");
			s.set(x, y + 1, z, "chiseled_stone_bricks");
			s.set(x, y + 2, z, "shroomlight");
			for (int[] side : SIDES) s.set(x + side[0], y + 2, z + side[1], "stone_brick_wall");
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) s.set(x + dx, y + 3, z + dz, dx == 0 && dz == 0 ? "polished_deepslate" : dx == 0 || dz == 0 ? "deepslate_tile_stairs[facing=" + facing(-dx, -dz) + "]" : "deepslate_tile_slab");
			s.set(x, y + 4, z, "deepslate_tile_slab");
		}
	}

	/** Round bushes, mossy stones and patches of flowers where there'd be nothing but lawn. */
	private void moss() {
		int[] n = {0};
		fill(r - 1, (int) Math.round(17 * k * k), 3.3, 5.8, (x, y, z, room) -> {
			switch (n[0]++ % 4) {
				case 0 -> {
					boulder(x, y, z, 1.7 * m, 1.8 * m, Rocks.GRAY, "moss_block");
					bush(x + 2.4 * m, y, z - 1, 1.3 * m, 1.1, "azalea");
					drift(x, z, 3.8 * m, 0.5, "fern", "short_grass", "fern");
				}
				case 1 -> {
					bush(x, y, z, 1.9 * m, 1.6, "azalea", "flowering_azalea");
					bush(x - 2 * m, y, z + 1.6 * m, 1.4 * m, 1.1, "azalea");
					drift(x, z, 4 * m, 0.4, "pink_tulip", "short_grass", "short_grass");
				}
				case 2 -> drift(x, z, 4.6 * m, 0.6, "pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]", "short_grass");
				default -> {
					drift(x, z, 4.4 * m, 0.5, "allium", "short_grass", "short_grass", "fern");
				}
			}
		}, "grass_block", "moss_block");
	}
}
