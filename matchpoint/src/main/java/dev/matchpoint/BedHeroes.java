package dev.matchpoint;

/** What stands in the middle of the Bed Wars islands: one big thing for every look, that everybody can see from home. */
final class BedHeroes {
	private final BedMaps map;
	private final Sketch s;
	private final Sculpt sculpt;
	private final Trees trees;
	/** How far from the middle it may reach, and how that compares to what it's drawn for. */
	private final double core;
	private double q;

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
			case OASIS -> {
				q *= 1.2;
				pyramid();
			}
			case FROST -> castle();
			case RUINS -> {
				q *= 1.1;
				face();
			}
			case EMBER -> {
				q *= 1.15;
				flame();
			}
			case ENDLESS -> {
				q *= 1.12;
				crystal();
			}
			case CANDY -> cake();
			case PUMPKIN -> {
				q *= 1.2;
				pumpkin();
			}
			case NEON -> tower();
			case COVE -> octopus();
			case COPPER -> clock();
			default -> blossom();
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

	/** The oldest cherry tree there is, on a mound of its own. Its crown is as wide as the island. */
	private void blossom() {
		Forms.Form mound = Forms.rough(Forms.egg(0, -1.2, 0, core * 0.8, 3, core * 0.8), s, 0.5, 3, 82);
		sculpt.make(mound, -core, 0, -core, core, 3, core, (x, y, z, up, in) -> up > 0.5 ? "moss_block" : Tones.of("andesite", "stone").at(s, 0.6, x, y, z), true, true);
		double size = (core + 7) / 14, wide = 10.5 * size, top = 13 * size + 2;
		trees.wood(Forms.curve(new double[][] {{0, -1, 0, 2.6 * size}, {0, 2, 0, 1.9 * size}, {1.3 * size, 6 * size, 0.6 * size, 1.5 * size}, {0, top - 2, -0.6 * size, 1.1 * size}}, 7), "cherry_wood");
		trees.roots(0, 1.4, 0, 1.6 * size, 6 * size, 6, "cherry_wood");
		crown(0, top, 0, top * 0.62, wide, size, "cherry_wood", (x, y, z, up, in) -> Trees.leaves("cherry"));
		// Lights on long chains under the branches.
		int hung = 0;
		for (int i = 0; i < 60 && hung < 7; i++) {
			double a = i * 2.39996, d = Math.sqrt((i + 6) / 66.0) * (core + 2);
			int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d), y = 5;
			while (y < 20 && s.empty(x, y, z)) y++;
			if (y >= 20 || y < 8 || !s.get(x, y, z).contains("_leaves") || !s.free(x, z, 1)) continue;
			int links = 1 + s.random.nextInt(2);
			for (int j = 1; j <= links; j++) s.set(x, y - j, z, "iron_chain[axis=y]");
			s.set(x, y - links - 1, z, "lantern[hanging=true]");
			s.take(x, z, 3);
			hung++;
		}
		s.disc(core + 5, (x, z, d) -> {
			if (s.empty(x, 0, z) && s.solid(x, -1, z) && s.noise(x, z, 4, 83) > 0.1 && s.random.nextInt(3) > 0 && "grass_block".equals(s.get(x, -1, z))) s.set(x, 0, z, "pink_petals[flower_amount=" + (2 + s.random.nextInt(3)) + "]");
		});
		s.heart = 0;
	}

	/** Branches in two rings, and a cloud of leaves at the end of each. Seen from anywhere it's one wide round crown. */
	private void crown(double cx, double top, double cz, double from, double wide, double size, String bark, Sculpt.Skin leaf) {
		java.util.List<Forms.Form> parts = new java.util.ArrayList<>();
		for (int i = 0; i < 9; i++) {
			boolean low = i < 6;
			double a = low ? 0.35 + Math.TAU * i / 6 : 0.8 + Math.TAU * (i - 6) / 3, far = low ? wide * 0.66 : wide * 0.3, y = low ? top - 1.6 + (i % 2) * 1.5 : top + 2.6 * size, w = low ? wide * 0.42 : wide * 0.44, px = cx + Math.cos(a) * far, pz = cz + Math.sin(a) * far;
			if (low) trees.wood(Forms.curve(new double[][] {{cx, from, cz, size}, {Forms.mix(cx, px, 0.5), Forms.mix(from, top, 0.35), Forms.mix(cz, pz, 0.5), 0.75 * size}, {px, y - 0.6, pz, 0.45}}, 6), bark);
			parts.add(Forms.egg(px, y + 1, pz, w, w * 0.62, w));
		}
		parts.add(Forms.egg(cx, top + 1.6 * size, cz, wide * 0.6, 3.4 * size, wide * 0.6));
		Forms.Form f = Forms.rough(Forms.both(Forms.grown(1.6, parts.toArray(Forms.Form[]::new)), (x, y, z) -> top - 2.4 - y + far(x - cx, z - cz) / wide * -0.8), s, 0.7, 2.4, 223);
		sculpt.make(f, cx - wide - 3, top - 5, cz - wide - 3, cx + wide + 3, top + 10, cz + wide + 3, leaf, false, false);
	}

	/** A pyramid that let go of the ground. It hangs over its own foot, and what holds it up is light. */
	private void pyramid() {
		Forms.Form low = (x, y, z) -> (Math.max(Math.abs(x), Math.abs(z)) + Math.floor(y * q + 0.5) / q - 6.8) * 0.8;
		make(low, 7, 0, 3.4, (x, y, z, up, in) -> Math.min(Math.abs(x), Math.abs(z)) < 1.6 * q ? "smooth_red_sandstone!" : "cut_sandstone!", false);
		// Half steps in the middle of each side, so one walks up without a jump.
		int top = 0;
		while (s.solid(0, top, 0)) top++;
		for (int y = 0; y < top; y++) {
			int out = 0;
			while (s.solid(0, y, out)) out++;
			for (int u = -1; u <= 1; u++) for (int turn = 0; turn < 4; turn++) face(u, y, out, turn, "smooth_red_sandstone_slab");
		}
		int foot = top;
		s.disc(core + 1, (x, z, d) -> {
			int y = 0;
			while (y <= foot && s.solid(x, y, z)) y++;
			if (y > 0) s.floor(x, z, y);
		});
		// What floats has a flat foot of gold and light, and nothing between it and the stone below but air.
		double base = 8, high = 10, half = 6.6;
		Forms.Form tip = (x, y, z) -> (Math.max(Math.abs(x), Math.abs(z)) - half * (1 - (y - base) / high)) * 0.84;
		make(Forms.both(tip, Forms.above(base - 0.2)), 8, 5 * q, 19, (x, y, z, up, in) -> {
			double h = (y / q - base) / high;
			if (h > 0.74) return "gold_block!";
			if (h < 0.12) return Math.max(Math.abs(x), Math.abs(z)) / q < half - 2.4 ? "ochre_froglight!" : "waxed_oxidized_copper!";
			return h > 0.4 && h < 0.49 ? "waxed_oxidized_copper!" : "smooth_sandstone";
		}, true);
		// A pool on the stone, so the light is there twice.
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) s.set(x, foot - 1, z, Math.max(Math.abs(x), Math.abs(z)) == 2 ? "gold_block" : "water");
		for (int a : new int[] {-3, 3}) for (int b : new int[] {-3, 3}) s.light(a, foot + 2, b, 14);
		for (int turn = 0; turn < 4; turn++) {
			double a = Math.TAU * (turn + 0.5) / 4, x = Math.cos(a) * 7.4 * q, z = Math.sin(a) * 7.4 * q;
			if (map.open(x, z, 4, 2.6)) map.tree(x, z, 0.7);
		}
		s.heart = 0;
	}

	private void face(int u, int y, int out, int turn, String block) {
		s.set(turn == 0 ? u : turn == 1 ? out : turn == 2 ? -u : -out, y, turn == 0 ? out : turn == 1 ? -u : turn == 2 ? -out : u, block);
	}


	/** A castle of ice, as thin as needles. One can walk straight through it both ways, and somebody left the lights on. */
	private void castle() {
		double tall = 21 * Math.min(1.12, Math.max(0.85, q));
		tower(0, 0, 3.5 * q, 2.5 * q, tall, 12.5 * Math.min(1.1, q));
		double off = 4.7 * q;
		double[] high = {0.62, 0.4, 0.52, 0.34};
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4, x = Math.cos(a) * off * 1.1, z = Math.sin(a) * off * 1.1;
			tower(x, z, 1.75 * q, 1.35 * q, tall * high[i], 7 * q);
			// Bows that lean on the one in the middle.
			trees.wood(Forms.curve(new double[][] {{x, tall * high[i] * 0.75, z, 0.8}, {x * 0.7, tall * high[i] * 0.95 + 1, z * 0.7, 0.7}, {x * 0.35, tall * high[i] + 2.5, z * 0.35, 0.7}}, 6), "snow_block");
		}
		// Rock and drifts between its towers, and nothing where people walk in.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4, x = Math.cos(a) * 6.6 * q, z = Math.sin(a) * 6.6 * q;
			sculpt.make(Forms.rough(Forms.egg(x, -0.6, z, 3.2 * q, 2.6 * q, 3.2 * q), s, 0.7, 2.6, 86), x - 6, 0, z - 6, x + 6, 5, z + 6, (px, y, pz, up, in) -> up > 0.35 ? "snow_block" : "stone", false, true);
		}
		int reach = (int) (core + 1);
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) for (int y = 0; y < 6; y++) {
			double a = Math.min(Math.abs(x), Math.abs(z));
			if (far(a, Math.max(0, y - 2.4)) < 1.9 && Math.max(Math.abs(x), Math.abs(z)) < 4.4 * q) s.clear(x, y, z);
		}
		s.set(0, 6, 0, "ochre_froglight");
		s.light(0, 3, 0, 14);
		s.disc(core + 2, (x, z, d) -> {
			if (s.empty(x, 0, z) && s.solid(x, -1, z)) s.floor(x, z, 0);
		});
		s.heart = 0;
	}

	/** White below, a gallery on top, and a roof of ice as sharp as it gets. */
	private void tower(double cx, double cz, double w0, double w1, double high, double roof) {
		Forms.Form body = Forms.turned(cx, cz, -1, high, y -> Forms.mix(w0, w1, Math.pow(Sketch.clamp(y / high, 0, 1), 0.6)) + (y > high - 2 ? 0.7 : 0));
		int turns = w0 > 2.6 ? 8 : 4;
		sculpt.make(body, cx - w0 - 2, 0, cz - w0 - 2, cx + w0 + 2, high, cz + w0 + 2, (x, y, z, up, in) -> {
			double a = Math.atan2(z - cz, x - cx) / Math.TAU * turns, side = Math.abs(a - Math.round(a));
			if (y > high - 2.6) return "calcite";
			// Long windows, one above the other.
			if (side < 0.2 && in < 1.2 && y > 6 && Math.floorMod(y, 6) > 1 && w0 > 1.5) return Math.floorMod(y, 6) < 4 && Math.round(a) % 2 == 0 ? "ochre_froglight" : "blue_ice";
			return y < 3 ? "polished_diorite" : "snow_block";
		}, true, true);
		// It stands on a foot of stone.
		sculpt.make(Forms.drum(cx, -1, cz, 1.4, w0 + 1.3, w0 + 0.7), cx - w0 - 3, 0, cz - w0 - 3, cx + w0 + 3, 2, cz + w0 + 3, (x, y, z, up, in) -> "stone_bricks", true, true);
		sculpt.make(Forms.both(Forms.turned(cx, cz, high, high + roof, y -> {
			double t = (y - high) / roof;
			return (w1 + 1.3) * (0.55 * (1 - t) + 0.45 * Math.pow(1 - t, 3));
		}), Forms.above(high)), cx - w1 - 3, high, cz - w1 - 3, cx + w1 + 3, high + roof + 1, cz + w1 + 3, (x, y, z, up, in) -> y > high + roof * 0.62 ? "snow_block" : y < high + 1 ? "packed_ice" : "blue_ice", true, true);
	}

	/** Somebody carved it out of one stone. By now a tree grows on its head. */
	private void face() {
		Forms.Form skull = Forms.grown(1.2, Forms.egg(0, 5.6, 0, 4.3, 5.2, 4.3), Forms.box(0, 2.6, 0, 3.2, 3.4, 3.2, 1.2));
		Forms.Form brow = Forms.box(0, 7.1, 3.4, 2.9, 0.8, 1.2, 0.5), nose = (x, y, z) -> Math.max(Math.max(Math.abs(x) - 0.75 - (6.8 - y) * 0.22, z - 4.2 - (6.8 - y) * 0.42), Math.max(4 - y, y - 6.9)), lips = Forms.all(Forms.box(0, 2.9, 3.9, 1.9, 0.5, 0.9, 0.3), Forms.box(0, 1.7, 3.8, 1.7, 0.55, 0.9, 0.3));
		Forms.Form cheeks = Forms.all(Forms.egg(-2.4, 3.9, 3, 1.3, 1.5, 1.3), Forms.egg(2.4, 3.9, 3, 1.3, 1.5, 1.3));
		Forms.Form eyes = Forms.all(Forms.egg(-1.75, 5.7, 4.2, 1.1, 0.75, 1), Forms.egg(1.75, 5.7, 4.2, 1.1, 0.75, 1));
		Forms.Form one = Forms.without(Forms.all(skull, brow, nose, lips, cheeks), eyes);
		Tones stone = Tones.of("stone", "andesite", "andesite", "polished_andesite");
		// The same face on all four sides, so everybody is looked at.
		make((x, y, z) -> one.at(beside(x, z), y, Math.max(Math.abs(x), Math.abs(z))), 7, 0, 12, (x, y, z, up, in) -> {
			// A band around its head.
			double h = y / q, out = Math.max(Math.abs(x), Math.abs(z)) / q, ax = Math.abs(beside(x, z)) / q;
			if (h > 8.3 && h < 9.3) return "chiseled_stone_bricks!";
			// Eyes that are closed, and a mouth.
			if (out > 2.6 && (h > 5.1 && h < 6 && ax > 0.9 && ax < 2.9 || h > 1.9 && h < 2.6 && ax < 1.8)) return "cobbled_deepslate!";
			return ax > 2.6 && s.cloud(x, y, z, 3, 75) > 0.3 || up > 0.6 && h > 7 ? "moss_block" : stone.at(s, 0.6 + up * 0.3, x, y, z);
		}, true);
		int top = 0;
		for (int y = 20; y > 4 && top == 0; y--) if (s.solid(0, y, 0)) top = y + 1;
		// Its crown sits low, like hair, and its roots found the ground between the faces.
		double size = (core + 7) / 14, wide = 11.5 * size;
		trees.wood(new double[][] {{0, top - 1, 0, 2.4 * size}, {0, top + 5, 0, 1.4 * size}}, "jungle_wood");
		Tones green = Tones.of("jungle", "jungle", "azalea");
		int from = top;
		crown(0, top + 6, 0, top + 1.5, wide, size, "jungle_wood", (x, y, z, up, in) -> Trees.leaves(green.at(s, 0.45 + up * 0.35 + (y - from - 6) * 0.04, x, y, z)));
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + i * Math.PI / 2, c = Math.cos(a), sn = Math.sin(a), w = 5.6 * q;
			trees.wood(Forms.curve(new double[][] {{0, top + 0.5, 0, 1.1}, {c * w * 0.7, top - 0.2, sn * w * 0.7, 0.75}, {c * w * 1.02, top * 0.55, sn * w * 1.02, 0.6}, {c * w * 1.04, 1, sn * w * 1.04, 0.6}, {c * w * 1.12, -0.6, sn * w * 1.12, 0.6}}, 7), "jungle_wood");
		}
		// Whatever hangs from it, longer here and shorter there, and never over a way.
		s.disc(wide, (x, z, d) -> {
			if (d < 6 * q || Tones.grain(x, 5, z) < 0.55 || !map.open(x, z, 3.4, 2.4)) return;
			for (int y = from; y < 34; y++) {
				if (s.empty(x, y, z)) continue;
				if (!String.valueOf(s.get(x, y, z)).contains("leaves")) return;
				int length = 2 + (int) ((Tones.grain(z, 6, x) + 1) * 2.6);
				for (int k = 1; k <= length && y - k > 3 && s.empty(x, y - k, z); k++) s.set(x, y - k, z, Trees.leaves("jungle"));
				return;
			}
		});
		s.heart = 0;
	}

	/** A fire as tall as a house, in a bowl that's older than everything around it. It has never gone out. */
	private void flame() {
		// The bowl: a wide foot, a slim neck, and a rim with teeth.
		Forms.Form bowl = Forms.turned(0, 0, -1, 6.4, y -> y < 1 ? 4.4 : y < 3 ? 4.4 - (y - 1) * 1.05 : 2.3 + Math.pow((y - 3) / 3.4, 0.7) * 3.4);
		make(bowl, 7, 0, 6.4, (x, y, z, up, in) -> y / q > 5.6 ? "polished_blackstone" : y / q < 1.2 ? "polished_blackstone" : "polished_blackstone_bricks", true);
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8, c = Math.cos(a), sn = Math.sin(a);
			line("blackstone", c * 5.2, 5.6, sn * 5.2, 0.9, c * 6.6, 7.4, sn * 6.6, 0.65, c * 6.3, 9.6, sn * 6.3, 0.4);
		}
		java.util.List<Forms.Form> fire = new java.util.ArrayList<>();
		fire.add(Forms.along(Forms.curve(new double[][] {{0, 6, 0, 3.7}, {0.5, 9.4, 0.3, 3.5}, {-0.7, 13.4, -0.4, 2.4}, {0.8, 17.4, 0.5, 1.2}, {0.2, 20.6, -0.2, 0.3}}, 7)));
		for (int i = 0; i < 5; i++) {
			double a = Math.TAU * i / 5 + 0.3, c = Math.cos(a), sn = Math.sin(a), high = 12.5 + i * 7 % 5 * 0.9;
			fire.add(Forms.along(Forms.curve(new double[][] {{c * 2, 6, sn * 2, 2}, {c * 3.7 - sn * 0.6, 8.6, sn * 3.7 + c * 0.6, 1.5}, {c * 3.1 - sn * 1.6, 11, sn * 3.1 + c * 1.6, 0.95}, {c * 3.8 - sn * 1.4, high, sn * 3.8 + c * 1.4, 0.3}}, 6)));
		}
		make(Forms.grown(0.8, fire.toArray(Forms.Form[]::new)), 7, 6 * q, 21, (x, y, z, up, in) -> {
			double h = y / q + s.cloud(x, y, z, 3, 84) * 2;
			if (in > 1.1) return h < 12 ? "ochre_froglight" : "shroomlight";
			return h < 8.6 ? "yellow_stained_glass" : h < 14.5 ? "orange_stained_glass" : "red_stained_glass";
		}, false);
		// The ground broke in lines that run away from it, and it glows in there.
		s.disc(core + 6, (x, z, d) -> {
			if (d < 4.6 * q || !s.solid(x, -1, z)) return;
			double a = Math.atan2(z, x) + s.noise(x, z, 6, 85) * 0.2, one = Math.TAU / 6, off = Math.abs(Math.IEEEremainder(a, one)) * d;
			if (off < 0.72 && d < core + 3.5 + s.noise(x, z, 2, 87) * 2) s.set(x, -1, z, "shroomlight");
		});
		for (int i = 0; i < 8; i++) s.light((int) Math.round(Math.cos(Math.TAU * i / 8) * 7 * q), (int) Math.round(9 * q), (int) Math.round(Math.sin(Math.TAU * i / 8) * 7 * q), 15);
		s.heart = 0;
	}


	/** Four claws of pale stone. What they hold is taller than they are, and doesn't touch any of them. */
	private void crystal() {
		// Wherever they stand in nobody's way.
		double best = -1, from = 0;
		for (double o = 0; o < Math.PI / 2; o += 0.04) {
			double least = 99;
			for (int i = 0; i < 4; i++) {
				double x = Math.cos(o + Math.PI / 2 * i) * 6.6 * q, z = Math.sin(o + Math.PI / 2 * i) * 6.6 * q;
				for (int[] e : map.plan.emeralds) least = Math.min(least, far(e[0] - x, e[2] - z));
				for (BedPlan.Base b : map.plan.bases) if (x * b.x() + z * b.z() > 0) least = Math.min(least, Sketch.fromLine((int) x, (int) z, 0, 0, b.x(), b.z()) + 1);
			}
			if (least > best) {
				best = least;
				from = o;
			}
		}
		for (int i = 0; i < 4; i++) {
			double a = from + Math.PI / 2 * i, c = Math.cos(a), sn = Math.sin(a);
			line("end_stone_bricks", c * 5, -1, sn * 5, 1.5, c * 7, 3.6, sn * 7, 1.25, c * 7, 8.6, sn * 7, 0.95, c * 4.6, 13, sn * 4.6, 0.7, c * 2.6, 14.4, sn * 2.6, 0.45);
		}
		double cy = 10.4;
		Forms.Form gem = (x, y, z) -> {
			double t = Math.atan2(z, x), side = 0.84 + 0.16 * Math.abs(Math.cos(t * 3)), up = y - cy;
			return (far(x, z) / side - 3.3 * (1 - Math.abs(up) / (up > 0 ? 8.6 : 6.4))) * 0.8;
		};
		make(gem, 4, 3 * q, 20, (x, y, z, up, in) -> in > 1.05 ? "pearlescent_froglight" : "magenta_stained_glass", false);
		// Splinters of it at the foot, all leaning away.
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * i / 4 + 0.4, x = Math.cos(a) * 2.9 * q, z = Math.sin(a) * 2.9 * q, tall = new double[] {4.6, 2.8, 3.8, 2.4}[i] * q;
			sculpt.make(Forms.lean(Forms.turned(x, z, -0.5, tall, y -> 0.95 * q * (1 - y / (tall + 0.5))), x, 0, z, a, 0.35), x - 4, 0, z - 4, x + 4, tall + 1, z + 4, (px, y, pz, up, in) -> y > tall * 0.6 ? "magenta_stained_glass" : "amethyst_block", true, false);
		}
		s.light(0, 4, 0, 14);
		s.heart = 0;
	}


	/** Three floors of it, as smooth as a baker can make them, and the biggest cherry anyone has seen. */
	private void cake() {
		double[][] tiers = {{6.6, 0, 4.6}, {4.4, 4.6, 9}, {2.4, 9, 13}};
		for (int i = 0; i < tiers.length; i++) {
			double w = tiers[i][0] * q;
			int from = (int) Math.round(tiers[i][1] * q), to = (int) Math.round(tiers[i][2] * q), layer = i;
			sculpt.make(Forms.drum(0, from - 1, 0, to, w, w), -w - 1, from, -w - 1, w + 1, to - 1, w + 1, (x, y, z, up, in) -> y == from ? "white_concrete" : layer == 1 ? "white_concrete" : "pink_concrete", true, false);
			// The icing: a lid that's a little wider, and drops that never are as long as the ones next to them.
			for (int x = (int) -w - 2; x <= w + 2; x++) for (int z = (int) -w - 2; z <= w + 2; z++) {
				double d = far(x, z);
				if (d > w + 0.9) continue;
				s.set(x, to - 1, z, layer == 1 ? "magenta_concrete" : "white_concrete");
				if (d < w - 0.1) continue;
				int at = (int) Math.floor((Math.atan2(z, x) + Math.PI) * w / 1.7), run = new int[] {1, 0, 2, 0, 3, 1, 0, 2}[Math.floorMod(at, 8)];
				for (int y = 1; y <= run; y++) s.set(x, to - 1 - y, z, layer == 1 ? "magenta_concrete" : "white_concrete");
			}
			// Cream and cherries, each as far from the next as from the last.
			int many = (int) Math.round(tiers[i][0] * 1.5);
			if (i < 2) for (int j = 0; j < many; j++) {
				double a = Math.TAU * j / many;
				int x = (int) Math.round(Math.cos(a) * (w - 0.9)), z = (int) Math.round(Math.sin(a) * (w - 0.9));
				s.set(x, to, z, "white_concrete");
				if (j % 2 == 0) s.set(x, to + 1, z, "red_concrete");
			}
		}
		int top = (int) Math.round(13 * q);
		sculpt.make(Forms.egg(0, top + 1.6, 0, 2.3, 2.2, 2.3), -3, top, -3, 3, top + 5, 3, (x, y, z, up, in) -> "red_concrete", true, false);
		trees.wood(Forms.curve(new double[][] {{0, top + 3, 0, 0.45}, {0.6, top + 5.4, 0, 0.42}, {2.2, top + 7.4, 0.3, 0.42}}, 5), "stripped_oak_wood");
		// The plate.
		s.disc(6.6 * q + 1.7, (x, z, d) -> {
			if (s.empty(x, 0, z)) s.set(x, -1, z, d > 6.6 * q + 0.7 ? "magenta_concrete" : "white_concrete");
		});
		s.heart = 0;
	}


	/** As big as a house, with a face on both sides. */
	/** How far to the side something is, seen from whichever of the four sides it's on. */
	private static double beside(double x, double z) {
		return Math.abs(x) > Math.abs(z) ? x > 0 ? -z : z : z > 0 ? x : -x;
	}

	private void pumpkin() {
		double cy = 4.2;
		Forms.Form f = (x, y, z) -> {
			double a = Math.atan2(z, x), rib = 0.92 + 0.08 * Math.abs(Math.cos(a * 5)), d = far(x, z), dent = Math.max(0, 1 - d / 1.8) * 0.9;
			return (Forms.len(d / rib / 6.4, (y - cy + (y > cy ? dent : 0)) / 4.9) - 1) * 4.9;
		};
		make(f, 7, 0, 10, (x, y, z, up, in) -> {
			double py = y / q, ax = Math.abs(beside(x, z)) / q;
			if (in < 2.8) {
				double cut = 9;
				// Two triangles, a small one for the nose, and a wide grin with three teeth.
				cut = Math.min(cut, Math.max(4.9 - py, Math.abs(ax - 1.95) - (7.3 - py) * 0.6));
				cut = Math.min(cut, Math.max(3.7 - py, ax - (4.8 - py) * 0.75));
				double grin = Math.max(Math.abs(py - 2.3 - ax * ax * 0.1) - 0.85, ax - 3.3);
				if (ax > 0.9 && ax < 1.7 && py > 2.4 + ax * ax * 0.1 || ax < 0.45 && py < 2.2) grin = 0.3;
				cut = Math.min(cut, grin);
				if (cut <= 0) return in < 1.2 ? null : "shroomlight";
				if (cut < 0.55 && in < 1.2) return "orange_terracotta";
			}
			double groove = Math.abs(Math.cos(Math.atan2(z, x) * 5));
			return groove < 0.13 ? "orange_wool" : "orange_concrete";
		}, false);
		line("stripped_oak_wood", 0, 7.4, 0, 1.1, 0.3, 9.4, -0.2, 0.8, 1.6, 11, -0.9, 0.7);
		s.heart = 0;
	}

	/** Dark glass, every window lit or not lit as a whole, and a line of light up every corner, from the street to the sign on its roof. */
	private void tower() {
		int high = 30, half = (int) Math.round(core * 0.82);
		for (int y = 0; y < high; y++) {
			int w = half - (y >= 12 ? 1 : 0) - (y >= 22 ? 1 : 0), room = Math.floorDiv(y - 5, 4), row = Math.floorMod(y - 5, 4);
			boolean ledge = y == 11 || y == 21 || y == high - 1;
			for (int x = -w - 1; x <= w + 1; x++) for (int z = -w - 1; z <= w + 1; z++) {
				int out = Math.max(Math.abs(x), Math.abs(z)), in = Math.min(Math.abs(x), Math.abs(z));
				if (out > w) continue;
				if (in == w) s.set(x, y, z, x * z > 0 ? "magenta_concrete" : "light_blue_concrete");
				else if (ledge) s.set(x, y, z, out == w ? x * z > 0 ? "magenta_concrete" : "light_blue_concrete" : "black_concrete");
				else if (y < 4 && in < 2) continue;
				else if (y == 4 && out == w) s.set(x, y, z, "sea_lantern");
				else if (out < w - 1) {
					if (y < 5) s.set(x, y, z, y == 4 && in == 0 && out == 0 ? "sea_lantern" : "black_concrete");
				} else if (out == w - 1 || y < 5 || row == 3) s.set(x, y, z, "black_concrete");
				else {
					int along = (Math.abs(x) == w ? z : x) + w - 1, side = Math.abs(x) == w ? x > 0 ? 1 : 2 : z > 0 ? 3 : 4;
					boolean lit = Tones.grain(along / 3, room, side * 7) > 0.42;
					s.set(x, y, z, along % 3 == 2 ? "gray_concrete" : lit ? "ochre_froglight" : "blue_stained_glass");
				}
			}
			// Light that nobody sees makes the lines glow at night.
			if (y % 3 == 1) for (int a : new int[] {-w - 1, w + 1}) for (int b : new int[] {-w - 1, w + 1}) s.light(a, y, b, 15);
		}
		for (int y : new int[] {12, 22, high}) for (int a = -half; a <= half; a += 3) for (int b : new int[] {-half - 1, half + 1}) {
			s.light(a, y, b, 14);
			s.light(b, y, a, 14);
		}
		// Two rings around a star: the sign that every pilot knows.
		int cy = high + 4;
		for (double t = 0; t < Math.TAU; t += 0.04) {
			int u = (int) Math.round(Math.cos(t) * 4), v = (int) Math.round(Math.sin(t) * 4);
			s.set(u, cy + v, 0, "magenta_concrete");
			s.set(0, cy + v, u, "light_blue_concrete");
		}
		for (int i = -2; i <= 2; i++) s.set(0, cy + i, 0, "sea_lantern");
		for (int[] side : Site.SIDES) s.set(side[0], cy, side[1], "sea_lantern");
		for (int[] at : new int[][] {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) for (int y : new int[] {cy - 3, cy, cy + 3}) s.light(at[0], y, at[1], 15);
		s.light(0, 2, 0, 14);
		s.heart = 0;
	}


	/** The reason why no ship comes here any more. Nobody knows what it's waiting for. */
	private void octopus() {
		String skin = "magenta_terracotta", below = "pink_terracotta";
		Forms.Form head = Forms.grown(1.4, Forms.egg(0, 8.6, 0, 3.9, 5, 3.9), Forms.egg(0, 3.4, 0, 3.2, 2.8, 3.2));
		make(head, 6, 0, 14, (x, y, z, up, in) -> s.cloud(x, y, z, 3.4, 78) > 0.42 ? "purple_terracotta" : up < -0.3 ? below : skin, false);
		// Two eyes for everyone, one to each side of whoever looks at it.
		for (int i = 0; i < 4; i++) {
			double a = Math.PI / 4 + Math.PI / 2 * i, c = Math.cos(a), sn = Math.sin(a), x = c * 3 * q, y = 5.6 * q, z = sn * 3 * q;
			sculpt.make(Forms.ball(x, y, z, 1.5 * q), x - 3, y - 3, z - 3, x + 3, y + 3, z + 3, (px, py, pz, up, in) -> {
				double out = (px * c + pz * sn) / q, off = Math.abs(-px * sn + pz * c) / q;
				return out > 3.6 && Math.abs(py - y) < 0.6 && off < 1 ? "black_concrete" : out > 3.2 ? "yellow_concrete" : skin;
			}, true, false);
		}
		// Eight arms. Some of them only lie in the sand, others have got hold of something.
		int n = map.plan.teams, put = 0;
		for (int i = 0; i < 16 && put < 8; i++) {
			double a = n <= 4 ? Math.TAU * (i + 0.5) / 8 : Math.TAU * i / 16 + 0.1;
			if (n <= 4 && i > 7) break;
			double c = Math.cos(a), sn = Math.sin(a), far = core + 2.2, side = i % 2 == 0 ? 1 : -1;
			if (!map.open(c * far * 0.9, sn * far * 0.9, 3.6, 2.6)) continue;
			boolean up = put % 2 == 0;
			double[][] line = up ? new double[][] {{c * 2.2 * q, 2.2 * q, sn * 2.2 * q, 1.35}, {c * 5 * q, 1, sn * 5 * q, 1.2}, {c * far, 3.4, sn * far, 0.95}, {c * (far + 0.4) - sn * side, 7.4, sn * (far + 0.4) + c * side, 0.75}, {c * (far - 1.8) - sn * side * 1.8, 9.8, sn * (far - 1.8) + c * side * 1.8, 0.6}, {c * (far - 2.8) - sn * side * 0.8, 8.2, sn * (far - 2.8) + c * side * 0.8, 0.45}}
				: new double[][] {{c * 2.2 * q, 2 * q, sn * 2.2 * q, 1.35}, {c * 4.8 * q, 0.7, sn * 4.8 * q, 1.15}, {c * far * 0.92 - sn * side * 0.8, 0.2, sn * far * 0.92 + c * side * 0.8, 0.9}, {c * (far + 0.8) - sn * side * 2.6, 0.8, sn * (far + 0.8) + c * side * 2.6, 0.65}, {c * (far - 0.4) - sn * side * 3.4, 1.4, sn * (far - 0.4) + c * side * 3.4, 0.45}};
			double[][] bent = Forms.curve(line, 6);
			trees.wood(bent, skin);
			// Its suckers, along the inside.
			for (int j = 5; j < bent.length - 3; j += 2) {
				double[] p = bent[j];
				int x = (int) Math.round(p[0] - c * (p[3] + 0.1)), y = (int) Math.round(p[1] - (up ? 0.3 : 0)), z = (int) Math.round(p[2] - sn * (p[3] + 0.1));
				if (y > 0 && skin.equals(s.get(x, y, z))) s.set(x, y, z, below);
			}
			if (put == 4) {
				double[] p = bent[25];
				sculpt.make(Forms.box(p[0], p[1] - 1.4, p[2], 1.2, 1, 1.2, 0), p[0] - 2, p[1] - 3, p[2] - 2, p[0] + 2, p[1], p[2] + 2, (x, y, z, up2, in) -> y > p[1] - 1.6 ? "stripped_spruce_wood" : "spruce_planks", false, false);
			}
			put++;
		}
		// Sand that it pushed up, and what fell out of the last chest.
		s.disc(core + 1, (x, z, d) -> {
			double h = 1.7 - Math.max(0, d - 3.4 * q) * 0.8 + s.noise(x, z, 4, 88) * 0.5;
			for (int[] e : map.plan.emeralds) if (far(e[0] - x, e[2] - z) < 3.4) return;
			for (int y = 0; y < h; y++) s.add(x, y, z, "sand");
			if (h > 0 && s.solid(x, 0, z)) s.floor(x, z, (int) Math.ceil(h));
		});
		s.heart = 0;
	}


	/** The tower of the town that everything here runs by. One can walk through under it. */
	private void clock() {
		int half = (int) Math.round(2.9 * q), room = Math.max(half + 1, 4), body = (int) Math.round(12 * Math.min(1.1, q)), face = 11;
		for (int x = -room - 1; x <= room + 1; x++) for (int z = -room - 1; z <= room + 1; z++) {
			int a = Math.max(Math.abs(x), Math.abs(z)), i = Math.min(Math.abs(x), Math.abs(z));
			boolean corner = i >= half - 1;
			for (int y = 0; y < body; y++) {
				if (a > half + (y < 1 || y == 6 ? 1 : 0)) continue;
				// Four gates below.
				if (y < 6 && far(i, Math.max(0, y - 2.6)) < half - 1.2) continue;
				s.set(x, y, z, a > half || y == 0 ? "polished_andesite" : corner ? "waxed_cut_copper" : a == half && i == 0 && y > 7 && y < body - 1 && y % 4 != 3 ? "orange_stained_glass" : "bricks");
			}
			for (int y = body; y < body + face; y++) {
				boolean rim = y == body || y == body + face - 1;
				if (a > room + (rim ? 1 : 0)) continue;
				s.set(x, y, z, rim ? "waxed_cut_copper" : i >= room ? "waxed_exposed_cut_copper" : "bricks");
			}
		}
		// Four faces. For all of them it's four o'clock.
		int cy = body + face / 2;
		for (int side = 0; side < 4; side++) for (int u = -room; u <= room; u++) for (int v = -4; v <= 4; v++) {
			double d = far(u, v);
			if (d > 4.45) continue;
			boolean ring = d > 3.55, mark = ring && (u == 0 || v == 0), hand = u == 0 && v >= 0 && v < 3 || u == 1 && v == 0 || u == 2 && v == -1;
			int x = side == 0 ? u : side == 2 ? -u : side == 1 ? room : -room, z = side == 0 ? room : side == 2 ? -room : side == 1 ? -u : u;
			s.set(x, cy + v, z, ring ? "waxed_cut_copper" : hand ? "black_concrete" : "smooth_quartz");
			if (ring) s.set(x + (side == 1 ? 1 : side == 3 ? -1 : 0), cy + v, z + (side == 0 ? 1 : side == 2 ? -1 : 0), mark ? "gold_block" : "waxed_oxidized_cut_copper");
		}
		int top = body + face;
		new Mason(s).cone(0, top, 0, (room + 1.6) * 1.1, 13, Tones.of("waxed_weathered_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper"), "waxed_oxidized_cut_copper");
		s.column(0, top + 12, top + 14, 0, "gold_block");
		s.light(0, 3, 0, 14);
		s.heart = 0;
	}
}
