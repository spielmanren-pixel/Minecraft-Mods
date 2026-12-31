package dev.matchpoint;

/** What stands in the middle of the Bed Wars islands: one big thing for every look, that everybody can see from home. */
final class BedHeroes {
	private final BedMaps map;
	private final Sketch s;
	private final Sculpt sculpt;
	private final Trees trees;
	/** How far from the middle it may reach, and how that compares to what it's drawn for. */
	private final double core, q;

	BedHeroes(BedMaps map, double core) {
		this.map = map;
		this.core = core;
		s = map.s;
		sculpt = map.sculpt;
		trees = map.trees;
		q = core / 7;
	}

	void draw(BedPlan.Theme theme) {
		switch (theme) {
			case OASIS -> sphinx();
			case FROST -> peak();
			case RUINS -> face();
			case EMBER -> skull();
			case ENDLESS -> crystal();
			case CANDY -> cone();
			case PUMPKIN -> pumpkin();
			case NEON -> tower();
			case COVE -> chest();
			case COPPER -> watch();
			default -> bell();
		}
	}

	private static double far(double a, double b) {
		return Forms.len(a, b);
	}

	/** Makes something that's drawn for a core of seven blocks, as big as there's room for. */
	private void make(Forms.Form f, double wide, double low, double high, Sculpt.Skin skin, boolean fine) {
		sculpt.make((x, y, z) -> f.at(x / q, y / q, z / q) * q, -wide * q - 1, low, -wide * q - 1, wide * q + 1, high * q + 1, wide * q + 1, skin, true, fine);
	}

	private void line(String block, double... at) {
		double[][] line = new double[at.length / 4][];
		for (int i = 0; i < line.length; i++) line[i] = new double[] {at[i * 4] * q, at[i * 4 + 1] * q, at[i * 4 + 2] * q, at[i * 4 + 3] * q};
		trees.wood(Forms.curve(line, 7), block);
	}

	/** A bell as tall as two people, under a roof of its own. */
	private void bell() {
		double half = 4.4, eaves = 8.2;
		make(Forms.box(0, -0.6, 0, 5.6, 1.1, 5.6, 0), 6, 0, 1, (x, y, z, up, in) -> "stone_bricks", true);
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
			int x = (int) Math.round(sx * half * q), z = (int) Math.round(sz * half * q);
			s.column(x, 0, 0, z, "polished_andesite");
			s.column(x, 1, (int) Math.round(eaves * q), z, "stripped_dark_oak_log");
			if (q > 0.9) for (int[] d : new int[][] {{sx, 0}, {0, sz}}) s.column(x + d[0], 1, (int) Math.round(eaves * q), z + d[1], "stripped_dark_oak_log");
		}
		int high = (int) Math.round(eaves * q), reach = (int) Math.round(half * q);
		for (int i = -reach - 1; i <= reach + 1; i++) for (int side : new int[] {-reach, reach}) {
			s.set(i, high, side, "dark_oak_log[axis=x]");
			s.set(side, high, i, "dark_oak_log[axis=z]");
		}
		s.box(-reach, high, 0, reach, high, 0, "dark_oak_log[axis=x]");
		Forms.Flat top = (x, z) -> {
			double a = Math.abs(x) / 7.4, b = Math.abs(z) / 7.4, t = Sketch.clamp(1 - Math.max(a, b), 0, 1);
			return eaves + 0.4 + 6.4 * Mason.SWEPT.at(t) + 1.5 * Math.pow(Math.min(1, a) * Math.min(1, b), 4);
		};
		make(Forms.both(Forms.sheet(top, 1.1), (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) - 7.4), 8, eaves * q - 1, 17, (x, y, z, up, in) -> Math.max(Math.abs(x), Math.abs(z)) > 6.5 * q ? "dark_oak_planks" : "deepslate_tiles", true);
		s.set(0, (int) Math.round((eaves + 7) * q), 0, "gold_block");
		// Bronze, wider at its mouth, with two bands around it.
		Forms.Form bell = Forms.turned(0, 0, 2.2, 7.4, y -> y > 6 ? 2.5 * Math.sqrt(Math.max(0, 1 - Math.pow((y - 6) / 1.45, 2))) : 2.5 + 0.45 * Math.pow((6 - y) / 3.8, 3));
		make(Forms.hollow(bell, 0.9), 4, 2.2 * q - 1, 8, (x, y, z, up, in) -> Math.round(y / q) == 3 || Math.round(y / q) == 5 ? "waxed_weathered_cut_copper" : "waxed_exposed_cut_copper", true);
		for (int y = (int) Math.round(7.4 * q); y < high; y++) s.add(0, y, 0, "iron_chain[axis=y]");
		s.light(0, 2, 0, 13);
		s.heart = 0;
	}

	/** It has been lying here for longer than anyone remembers. */
	private void sphinx() {
		Forms.Form body = Forms.grown(1.2, Forms.box(0, 1.8, -1.6, 2.1, 2.1, 4.2, 1.2), Forms.egg(-2.3, 1.5, -4.2, 1.5, 2.3, 2.3), Forms.egg(2.3, 1.5, -4.2, 1.5, 2.3, 2.3), Forms.box(0, 3.4, 2.2, 1.9, 2.6, 1.6, 1));
		Forms.Form legs = Forms.all(Forms.box(-1.7, 0.4, 5, 0.85, 1.1, 2.6, 0.4), Forms.box(1.7, 0.4, 5, 0.85, 1.1, 2.6, 0.4));
		make(Forms.all(body, legs), 8, 0, 8, (x, y, z, up, in) -> y / q < 1.2 && z / q < 3 ? "cut_sandstone!" : "smooth_sandstone", true);
		// The cloth: narrow on top, wide on the shoulders, striped.
		Forms.Form cloth = (x, y, z) -> {
			double down = Sketch.clamp((10.4 - y) / 5.4, 0, 1), w = 1.7 + 1.7 * Math.pow(down, 0.8) - (y > 9.6 ? (y - 9.6) * 0.8 : 0);
			return Math.max(Math.max(Math.abs(x) - w, Math.abs(z - 1.9) - (1.1 + down * 0.5)), Math.max(5 - y, y - 10.6));
		};
		make(cloth, 5, 4 * q, 12, (x, y, z, up, in) -> Math.floorMod(y, 2) == 0 ? "lapis_block" : "gold_block", false);
		Forms.Form head = Forms.box(0, 7.9, 3, 1.45, 1.9, 1.3, 0.7);
		make(head, 5, 5 * q, 11, (x, y, z, up, in) -> "smooth_sandstone", true);
		int f = (int) Math.round(4.3 * q);
		for (int side : new int[] {-1, 1}) s.set((int) Math.round(side * 0.8 * q), (int) Math.round(8.3 * q), f, "black_concrete");
		s.set(0, (int) Math.round(7.5 * q), f + 1, "smooth_sandstone_stairs[facing=north]");
		for (int y = 0; y < 2; y++) s.set(0, (int) Math.round(5.8 * q) - y, f, "gold_block");
		s.set(0, (int) Math.round(10.2 * q), f - 1, "gold_block");
		s.heart = 0;
	}

	/** A mountain of its own, with two ways straight through it. */
	private void peak() {
		Forms.Form f = Forms.rough(Forms.all(map.rocks.peak(0, 0, -1, core * 1.15, 25 * Math.min(1.1, q), 0.4), map.rocks.peak(core * 0.45, -core * 0.4, -1, core * 0.75, 13 * q, 1.2)), s, 0.3, 3, 71);
		double top = 25 * Math.min(1.1, q);
		sculpt.make(f, -core * 1.9, 0, -core * 1.9, core * 1.9, top + 1, core * 1.9, (x, y, z, up, in) -> {
			if (far(x, z) > core + 1.4) return null;
			double snow = 0.52 - y / top * 0.5 + s.noise(x, z, 4, 72) * 0.14;
			return in < 1.6 && up > snow ? "snow_block!" : Tones.of("cobbled_deepslate", "tuff", "andesite", "stone").at(s, 0.55 + up * 0.35 + y * 0.01, x, y, z);
		});
		// Ice where water came out of the caves, and a light inside.
		for (int turn = 0; turn < 2; turn++) {
			int t = turn;
			Forms.Form cave = (x, y, z) -> {
				double off = t == 0 ? x : z;
				return Math.max(far(off * 1.0, Math.max(0, y - 1.4)) - 2.1 - s.noise(x, z, 4, 73 + t) * 0.4, -1);
			};
			for (int x = (int) -core - 2; x <= core + 2; x++) for (int z = (int) -core - 2; z <= core + 2; z++) for (int y = 0; y < 6; y++) {
				double d = cave.at(x, y, z);
				if (d <= 0) s.clear(x, y, z);
				else if (d < 1 && s.solid(x, y, z)) s.set(x, y, z, "packed_ice");
			}
		}
		s.disc(core + 2, (x, z, d) -> {
			if (s.empty(x, 0, z) && s.solid(x, -1, z)) s.floor(x, z, 0);
		});
		for (int[] at : new int[][] {{2, 2}, {-2, -2}}) s.set(at[0], 0, at[1], "soul_lantern");
		s.light(0, 3, 0, 14);
		s.heart = 0;
	}

	/** Somebody carved it out of one stone. By now a tree grows on its head. */
	private void face() {
		Forms.Form skull = Forms.grown(1.4, Forms.egg(0, 5.6, -0.4, 4.6, 5.2, 4.2), Forms.box(0, 2.6, 0.2, 3.1, 3.4, 3.1, 1.4));
		Forms.Form brow = Forms.box(0, 7.1, 3, 3.1, 0.8, 1.3, 0.5), nose = (x, y, z) -> Math.max(Math.max(Math.abs(x) - 0.75 - (6.8 - y) * 0.22, z - 3.9 - (6.8 - y) * 0.42), Math.max(4 - y, y - 6.9)), lips = Forms.all(Forms.box(0, 2.9, 3.6, 1.9, 0.5, 0.9, 0.3), Forms.box(0, 1.7, 3.5, 1.7, 0.55, 0.9, 0.3));
		Forms.Form cheeks = Forms.all(Forms.egg(-2.4, 3.9, 2.7, 1.3, 1.5, 1.3), Forms.egg(2.4, 3.9, 2.7, 1.3, 1.5, 1.3), Forms.box(-4.1, 5, 0.2, 0.7, 1.7, 1, 0.4), Forms.box(4.1, 5, 0.2, 0.7, 1.7, 1, 0.4));
		Forms.Form eyes = Forms.all(Forms.egg(-1.75, 5.7, 3.9, 1.1, 0.75, 1), Forms.egg(1.75, 5.7, 3.9, 1.1, 0.75, 1));
		Forms.Form all = Forms.without(Forms.all(skull, brow, nose, lips, cheeks), eyes), leans = Forms.lean(all, 0, 0, 0, -2.4, 0.05);
		Tones stone = Tones.of("cobblestone", "andesite", "stone", "stone");
		make(leans, 7, 0, 12, (x, y, z, up, in) -> {
			// A band around its head.
			double h = y / q;
			if (h > 8.3 && h < 9.3) return "chiseled_stone_bricks!";
			double ax = Math.abs(x / q);
			// Eyes that are closed, and a mouth.
			if (z / q > 2.3 && (h > 5.1 && h < 6 && ax > 0.9 && ax < 2.9 || h > 1.9 && h < 2.6 && ax < 1.8)) return "cobbled_deepslate!";
			return (z / q < 2 || ax > 3) && up > 0.55 && s.noise(x, z, 3, 74) > -0.2 || (z / q < 2 || ax > 3) && s.cloud(x, y, z, 3, 75) > 0.42 ? "moss_block" : stone.at(s, 0.6 + up * 0.3, x, y, z);
		}, true);
		int top = 0;
		for (int y = 20; y > 4 && top == 0; y--) if (s.solid(-1, y, -1)) top = y + 1;
		trees.oak(-1, top, -1, 0.85 * Math.min(1.15, q), "jungle_wood", "jungle", "jungle", "azalea");
		// Vines over the back of it and one side of its face.
		for (int x = (int) (-core - 1); x <= core + 1; x++) for (int z = (int) (-core - 1); z <= core + 1; z++) for (int y = 2; y < 12; y++) {
			if (!s.empty(x, y, z) || z > 1 && x > -2 || s.noise(x + z, y / 5, 2, 76) < 0.3) continue;
			for (int i = 0; i < 4; i++) if (s.solid(x + Site.SIDES[i][0], y, z + Site.SIDES[i][1]) && !s.get(x + Site.SIDES[i][0], y, z + Site.SIDES[i][1]).contains("_wood")) {
				s.set(x, y, z, "vine[" + new String[] {"north", "east", "south", "west"}[i] + "=true]");
				break;
			}
		}
		s.heart = 0;
	}

	/** Whatever this was, it had horns. Something still glows in there. */
	private void skull() {
		Forms.Form dome = Forms.grown(1, Forms.egg(0, 5.4, -1.2, 3.9, 3.7, 4.1), Forms.box(0, 3.2, 3.2, 2.1, 1.5, 2.6, 0.9)), cheeks = Forms.all(Forms.egg(-2.7, 3.4, 1.1, 1.2, 1.1, 1.8), Forms.egg(2.7, 3.4, 1.1, 1.2, 1.1, 1.8));
		Forms.Form holes = Forms.all(Forms.egg(-1.85, 5.2, 2.2, 1.25, 1.3, 1.7), Forms.egg(1.85, 5.2, 2.2, 1.25, 1.3, 1.7), Forms.egg(-0.75, 4.1, 5.8, 0.55, 0.7, 1), Forms.egg(0.75, 4.1, 5.8, 0.55, 0.7, 1));
		make(Forms.without(Forms.all(dome, cheeks), holes), 8, 0, 10, (x, y, z, up, in) -> in > 1.3 ? "shroomlight" : s.cloud(x, y, z, 3, 77) > 0.45 ? "calcite" : "bone_block", false);
		for (int side : new int[] {-1, 1}) {
			for (int i = 0; i < 4; i++) {
				int x = (int) Math.round(side * (1.9 - i * 0.12) * q), z = (int) Math.round((5.6 - i * 1.5) * q);
				for (int y = 0; y < (int) Math.round(1.9 * q); y++) if (i % 2 == 0 || y > 0) s.add(x, y, z, "bone_block");
			}
			line("blackstone", side * 3, 6.6, -2.2, 1.15, side * 5.6, 7.6, -3.2, 1.05, side * 7, 10.4, -2.4, 0.8, side * 6.2, 13.4, -0.6, 0.55, side * 4.8, 15, 0.8, 0.35);
			for (int y = 0; y < 2; y++) s.set((int) Math.round(side * 1.85 * q), (int) Math.round(5 * q) + y, (int) Math.round(1.1 * q), "shroomlight");
		}
		s.heart = 0;
	}

	/** Four claws of pale stone. What they hold doesn't touch any of them. */
	private void crystal() {
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4, c = Math.cos(a), sn = Math.sin(a);
			line("end_stone_bricks", c * 5, -1, sn * 5, 1.35, c * 6.4, 4.5, sn * 6.4, 1.05, c * 5.6, 10.5, sn * 5.6, 0.8, c * 2.6, 15.6, sn * 2.6, 0.4);
		}
		double cy = 8.6;
		Forms.Form gem = (x, y, z) -> {
			double t = Math.atan2(z, x), side = 0.86 + 0.14 * Math.abs(Math.cos(t * 3));
			return (far(x, z) / side - 3.2 * (1 - Math.abs(y - cy) / 5.4)) * 0.8;
		};
		make(gem, 4, 2 * q, 15, (x, y, z, up, in) -> in > 1.05 ? "pearlescent_froglight" : "magenta_stained_glass", false);
		s.light(0, 4, 0, 14);
		s.heart = 0;
	}

	/** Somebody dropped it. */
	private void cone() {
		String[] sprinkles = {"red", "yellow", "magenta", "white", "orange"};
		s.disc(core + 0.6, (x, z, d) -> {
			if (d < core * 0.86 + s.noise(x, z, 4, 78) * 2.2) s.set(x, -1, z, "light_blue_wool");
		});
		Forms.Form scoop = Forms.rough(Forms.grown(0.9, Forms.egg(0, 1.2, 0, 5, 4.4, 5), Forms.egg(3.2, 0.2, 2.6, 2.4, 1.4, 2.2), Forms.egg(-3.4, 0.2, -1.8, 2.2, 1.3, 2.4), Forms.egg(-1.6, 0.1, 3.9, 2, 1.1, 1.8)), s, 0.3, 3, 79);
		make(scoop, 7, 0, 7, (x, y, z, up, in) -> Tones.grain(x, y, z) > 0.88 && y > 1 ? sprinkles[Math.floorMod(x * 3 + z * 5 + y, sprinkles.length)] + "_concrete" : "light_blue_wool", false);
		double lean = 0.3, way = -0.9, c = Math.cos(way), sn = Math.sin(way), cb = Math.cos(lean), sb = Math.sin(lean);
		Forms.Form waffle = Forms.lean(Forms.all(Forms.turned(0, 0, 4.2, 17, y -> 4.1 * (17.2 - y) / 13), Forms.turned(0, 0, 4.2, 5.6, y -> 4.6)), 0, 3.4, 0, way, lean);
		make(waffle, 8, 4 * q, 18, (x, y, z, up, in) -> {
			// Back to where the cone still stood straight, for its pattern.
			double px = x / q, py = y / q - 3.4, pz = z / q, u = px * c + pz * sn, v = -px * sn + pz * c, a = Math.atan2(v, u * cb - py * sb), h = u * sb + py * cb;
			double at = a / Math.TAU * 12;
			return Math.abs(Math.IEEEremainder(at + h * 0.55, 2)) < 0.34 || Math.abs(Math.IEEEremainder(at - h * 0.55, 2)) < 0.34 ? "brown_terracotta" : "orange_terracotta";
		}, false);
		s.heart = 0;
	}

	/** As big as a house, and it looks at whoever comes from the south. */
	private void pumpkin() {
		double cy = 4.2;
		Forms.Form f = (x, y, z) -> {
			double a = Math.atan2(z, x), rib = 0.9 + 0.1 * Math.abs(Math.cos(a * 5)), d = far(x, z), dent = Math.max(0, 1 - d / 2.4) * 1.3;
			return (Forms.len(d / rib / 6.4, (y - cy + (y > cy ? dent : 0)) / 4.9) - 1) * 4.9;
		};
		make(f, 7, 0, 10, (x, y, z, up, in) -> {
			double px = x / q, py = y / q, ax = Math.abs(px);
			if (z > 0 && in < 2.6) {
				boolean eye = py > 5 && py < 7.2 && ax > 1.1 && ax < 3.7 - (py - 5) * 0.9 && ax > 1.1 + (py - 5) * 0.35, nose = py > 4 && py < 5 && ax < 0.7, mouth = py > 1.6 + ax * ax * 0.09 && py < 3.2 + ax * ax * 0.07 && ax < 4 && !(ax > 0.6 && ax < 1.6 && py > 2.6);
				if (eye || nose || mouth) return in < 1.1 ? null : "shroomlight";
			}
			double groove = Math.abs(Math.cos(Math.atan2(z, x) * 5));
			return groove < 0.25 ? "orange_terracotta" : "orange_concrete";
		}, false);
		line("stripped_oak_wood", 0, 7.4, 0, 1.1, 0.3, 9.4, -0.2, 0.8, 1.6, 11, -0.9, 0.7);
		line("mangrove_wood", 0.4, 8.2, 0, 0.35, -3.5, 8.8, 1.4, 0.35, -5.8, 6, 2.6, 0.35, -6.8, 1, 3.4, 0.35);
		for (double[] at : new double[][] {{-2, 9, 1}, {-4.6, 8, 2}}) sculpt.make(Forms.egg(at[0] * q, at[1] * q, at[2] * q, 1.9, 0.8, 1.6), at[0] * q - 3, at[1] * q - 2, at[2] * q - 3, at[0] * q + 3, at[1] * q + 2, at[2] * q + 3, (x, y, z, up, in) -> Trees.leaves("oak"), false, false);
		s.heart = 0;
	}

	/** Every floor is turned a little further than the one below. */
	private void tower() {
		int high = 30;
		for (int y = 0; y < high; y++) {
			double turn = y * 0.042, c = Math.cos(turn), sn = Math.sin(turn), half = core * 0.72 * (1 - y / (double) high * 0.32);
			boolean slab = y % 5 == 4 || y == high - 1;
			for (int x = (int) -core - 1; x <= core + 1; x++) for (int z = (int) -core - 1; z <= core + 1; z++) {
				double u = Math.abs(x * c + z * sn), v = Math.abs(-x * sn + z * c), out = Math.max(u, v), in = Math.min(u, v);
				if (out > half) continue;
				if (in > half - 1.1) s.set(x, y, z, "cyan_concrete");
				else if (slab) s.set(x, y, z, out > half - 1.1 ? "magenta_concrete" : "gray_concrete");
				else if (out > half - 1.1) s.set(x, y, z, Tones.grain((int) (in * 0.8), y / 5, x > 0 ? 1 : z > 0 ? 2 : 3) > 0.45 ? "ochre_froglight" : "blue_stained_glass");
				else if (out > half - 2.1) s.set(x, y, z, "black_concrete");
			}
		}
		s.column(0, high, high + 6, 0, "light_gray_concrete");
		s.set(0, high + 7, 0, "redstone_block");
		s.heart = 0;
	}

	/** It takes more than one pirate to carry this. */
	private void chest() {
		double lean = -0.1;
		int wx = (int) Math.round(6.2 * q), wz = (int) Math.round(3.6 * q), high = (int) Math.round(4.6 * q);
		Forms.Form box = Forms.lean(Forms.box(0, 1.5, 0, 6.2, 2.9, 3.6, 0), 0, 0, 0, 0.5, lean);
		Sculpt.Skin wood = (x, y, z, up, in) -> {
			double ax = Math.abs(x / q), az = Math.abs(z / q);
			return ax > 5.3 && az > 2.7 || Math.abs(ax - 2.6) < 0.45 ? "waxed_cut_copper!" : Math.floorMod(y, 3) == 2 ? "dark_oak_planks" : "spruce_planks";
		};
		make(box, 8, 0, 6, wood, false);
		// The lid, thrown all the way back.
		Forms.Form lid = (x, y, z) -> {
			double oy = y - 4.2, oz = z + 3.4, open = 1.15, c = Math.cos(open), sn = Math.sin(open), v = oz * c + oy * sn, h = -oz * sn + oy * c;
			return Math.max(Math.max(far(v - 3.6, h) - 3.6, -h), Math.abs(x) - 6.2);
		};
		Forms.Form lidLeans = Forms.lean(lid, 0, 0, 0, 0.5, lean);
		make(Forms.hollow(lidLeans, 1.1), 9, 3 * q, 13, (x, y, z, up, in) -> {
			double ax = Math.abs(x / q);
			return ax > 5.3 || Math.abs(ax - 2.6) < 0.45 ? "waxed_cut_copper!" : "spruce_planks";
		}, false);
		// Gold, more than fits.
		Forms.Form gold = Forms.rough(Forms.both(Forms.egg(0, 3.6, 0.4, 5.6, 2.7, 3.3), Forms.above(3)), s, 0.5, 2, 80);
		make(gold, 8, 3 * q, 8, (x, y, z, up, in) -> s.cloud(x, y, z, 2, 81) > 0.35 ? "raw_gold_block" : "gold_block", false);
		for (int side : new int[] {-1, 1}) {
			Forms.Form heap = Forms.both(Forms.egg(side * 3.2 * q, -0.4, 4.6 * q, 1.7, 1.6, 1.4), Forms.above(-0.5));
			sculpt.make(heap, side * 3.2 * q - 3, 0, 4.6 * q - 3, side * 3.2 * q + 3, 2, 4.6 * q + 3, (x, y, z, up, in) -> "gold_block", false, false);
		}
		s.box(0, high - 2, wz, 0, high - 1, wz + 1, "gold_block");
		s.heart = 0;
	}

	/** It fell out of a very big pocket. One can see its wheels turn from behind. */
	private void watch() {
		double cy = 5.6, rim = 6.3;
		double lean = 0.12;
		Forms.Form disc = (x, y, z) -> Math.max(far(x, y - cy) - rim, Math.abs(z) - 1.35);
		Forms.Form ring = (x, y, z) -> Math.max(Math.abs(far(x, y - cy) - rim) - 0.75, Math.abs(z) - 1.8), bow = (x, y, z) -> Math.max(Math.abs(far(x, y - 14.3) - 1.8) - 0.6, Math.abs(z) - 0.8), knob = Forms.box(0, 12.6, 0, 0.9, 0.7, 0.9, 0.2);
		make(Forms.lean(Forms.all(disc), 0, 0, 0, Math.PI / 2, -lean), 8, 0, 14, (x, y, z, up, in) -> z + y * lean > 0 ? "smooth_quartz!" : "polished_tuff!", false);
		make(Forms.lean(Forms.all(ring, bow, knob), 0, 0, 0, Math.PI / 2, -lean), 8, 0, 17, (x, y, z, up, in) -> "waxed_cut_copper!", false);
		// Its face, and hands that stopped at ten past ten.
		for (int x = (int) (-7 * q); x <= 7 * q; x++) for (int y = 0; y <= 13 * q; y++) {
			double u = x / q, v = y / q - cy, d = far(u, v), a = Math.atan2(u, v), hour = Math.abs(Math.IEEEremainder(a, Math.TAU / 12)) * d;
			boolean tick = d > 4.3 && d < 5.4 && hour < (Math.abs(Math.IEEEremainder(a, Math.TAU / 4)) < 0.1 ? 0.55 : 0.3), hand = hand(u, v, 5.236, 2.9, 0.5) || hand(u, v, 1.047, 4, 0.38);
			if (!tick && !hand && d > 0.8) continue;
			for (int z = (int) (4 * q); z > -4 * q; z--) if (s.solid(x, y, z)) {
				s.set(x, y, z, d < 0.8 ? "gold_block" : "black_concrete");
				break;
			}
		}
		map.gear(-1.6 * q, (cy + 1.4) * q, -2.2 * q, Math.PI / 2, 2.6 * q, false);
		map.gear(2.2 * q, (cy - 1) * q, -2.4 * q, Math.PI / 2, 1.9 * q, false);
		s.heart = 0;
	}

	/** Whether this is on a hand that points this way, clockwise from the top. */
	private static boolean hand(double u, double v, double a, double length, double half) {
		double along = u * Math.sin(a) + v * Math.cos(a), off = Math.abs(u * Math.cos(a) - v * Math.sin(a));
		return along > 0 && along < length && off < half;
	}
}
