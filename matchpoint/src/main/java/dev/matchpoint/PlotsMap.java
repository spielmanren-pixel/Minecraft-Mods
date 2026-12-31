package dev.matchpoint;

/**
 * Build battle: the yard where islands are made. Every plot is an island that's just been finished. A crane as tall as
 * the sky puts the next one in its place, and behind it there's one that's still nothing but ribs.
 */
final class PlotsMap extends Playground {
	private static final String IRON = "yellow_concrete", KERB = "smooth_stone", RIB = "stripped_oak_wood";
	private static final Tones ROCK = Tones.of("deepslate", "tuff", "andesite", "stone");
	/** How far the plots reach to both sides. */
	private int wx, wz;

	PlotsMap(Sketch s) {
		super(s);
	}

	@Override
	void draw() {
		int edge = Build.HALF + 1;
		for (int i = 0; i < s.players; i++) {
			int[] at = s.start(i);
			wx = Math.max(wx, Math.abs(at[0]) + edge);
			wz = Math.max(wz, Math.abs(at[1]) + edge);
		}
		for (int i = 0; i < s.players; i++) plot(s.start(i)[0], s.start(i)[1], edge, i);
		for (int i = 0; i < s.players; i++) for (int j = 0; j < i; j++) {
			int[] a = s.start(i), b = s.start(j);
			int dx = b[0] - a[0], dz = b[1] - a[1];
			if (Math.abs(dx) + Math.abs(dz) == Build.SPACING) bridge(a[0] + Integer.signum(dx) * edge, a[1] + Integer.signum(dz) * edge, b[0] - Integer.signum(dx) * edge, b[1] - Integer.signum(dz) * edge);
		}
		for (int i = 0; i < s.players; i++) hedge(s.start(i)[0], s.start(i)[1], edge);
		crane(-Math.min(wx * 0.55, 20), -wz - 15);
		ribs(wx + 16, Math.min(4, wz * 0.2));
		nursery(-wx - 15, wz * 0.3);
		clouds(8, wx * 0.5, Math.max(wx, wz) + 26, -22);
	}

	/** Even grass in a kerb of stone, and outside of it whatever grew on the way here. */
	private void plot(int cx, int cz, int edge, int i) {
		Forms.Flat shape = (x, z) -> Math.pow(Math.pow(Math.abs(x - cx), 6) + Math.pow(Math.abs(z - cz), 6), 1 / 6.0) - edge - 2 - s.noise(x, z, 5, 280) * 0.9;
		isle(cx, cz, edge + 4, shape, 17, (x, z) -> 0, "grass_block", "dirt", (x, y, z, up) -> ROCK.at(s, up, x, y / 2, z));
		for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) {
			int out = Math.max(Math.abs(dx), Math.abs(dz));
			s.set(cx + dx, -1, cz + dz, out == edge ? KERB : "grass_block");
			s.set(cx + dx, -2, cz + dz, out == edge ? "stone" : "dirt");
			s.floor(cx + dx, cz + dz, 0);
		}
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) {
			int px = cx + x * edge, pz = cz + z * edge;
			s.set(px, 0, pz, "polished_andesite");
			s.set(px, 1, pz, "smooth_stone_slab");
			s.light(px + x, 3, pz + z, 12);
			if ((x + z * 2 + i) % 3 == 0) drift(px + x, pz + z, 3.4, 0.9, "short_grass", i % 2 == 0 ? "poppy" : "cornflower", "oxeye_daisy");
			// On the corner that looks away from all others stands a tree, and no two next to each other are the same.
			if (cx * x >= 0 && cz * z >= 0 && (cx != 0 || x > 0) && (cz != 0 || z > 0)) switch (i % 4) {
				case 0 -> trees.oak(px + x * 1.8, 0, pz + z * 1.8, 0.7, "oak_wood", "oak", "oak", "azalea");
				case 1 -> trees.birch(px + x * 1.8, 0, pz + z * 1.8, 11, 2.6, "oak", "birch", "birch");
				case 2 -> trees.fir(px + x * 1.8, 0, pz + z * 1.8, 11, 3, false, "dark_oak", "spruce", "spruce");
				default -> trees.cherry(px + x * 1.8, 0, pz + z * 1.8, 0.72);
			}
		}
		// Nothing leans over the kerb.
		for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) for (int y = 0; y < 4; y++) if (String.valueOf(s.get(cx + dx, y, cz + dz)).contains("leaves") || Math.max(Math.abs(dx), Math.abs(dz)) < edge) s.clear(cx + dx, y, cz + dz);
	}

	/** A low hedge around it, with roses that climb over the way in wherever a bridge arrives. */
	private void hedge(int cx, int cz, int edge) {
		for (int turn = 0; turn < 4; turn++) {
			int[] to = SIDES[turn];
			boolean open = false;
			for (int i = 0; i < s.players; i++) open |= s.start(i)[0] == cx + to[0] * Build.SPACING && s.start(i)[1] == cz + to[1] * Build.SPACING;
			for (int u = -edge - 1; u <= edge + 1; u++) {
				int x = cx + to[0] * (edge + 1) + to[1] * u, z = cz + to[1] * (edge + 1) + to[0] * u, au = Math.abs(u);
				if (!s.solid(x, -1, z) || open && au < 2) continue;
				if (open && au == 2) s.column(x, 0, 3, z, "stripped_oak_wood");
				else if (s.empty(x, 0, z) || String.valueOf(s.get(x, 0, z)).contains("leaves")) s.set(x, 0, z, Trees.leaves("azalea"));
			}
			if (open) for (int u = -3; u <= 3; u++) {
				int x = cx + to[0] * (edge + 1) + to[1] * u, z = cz + to[1] * (edge + 1) + to[0] * u;
				s.set(x, 4, z, Math.abs(u) == 3 ? "stripped_oak_wood" : Trees.leaves(u % 2 == 0 ? "flowering_azalea" : "azalea"));
				if (Math.abs(u) < 3) s.set(x, 5, z, u == 0 || Math.abs(u) == 1 ? Trees.leaves("flowering_azalea") : null == s.get(x, 5, z) ? Trees.leaves("azalea") : s.get(x, 5, z));
				if (Math.abs(u) == 3) s.set(x, 3, z, Trees.leaves("flowering_azalea"));
			}
		}
	}

	/** Planks that hang a little. */
	private void bridge(int x0, int z0, int x1, int z1) {
		span(x0, 0, z0, x1, 0, z1, 1, 0.5, "oak_planks", "oak_planks");
	}

	/** One side of a mast or an arm: four corners, and a line that runs up and down between them. */
	private void truss(double x0, double y0, double z0, double x1, double y1, double z1, int wide, int tall) {
		int n = (int) Math.round(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
		boolean up = Math.abs(y1 - y0) > Math.abs(x1 - x0);
		for (int i = 0; i <= n; i++) {
			int x = (int) Math.round(Forms.mix(x0, x1, (double) i / n)), y = (int) Math.round(Forms.mix(y0, y1, (double) i / n)), z = (int) Math.round(z0);
			for (int a = 0; a <= wide; a++) for (int b = 0; b <= tall; b++) {
				boolean ea = a == 0 || a == wide, eb = b == 0 || b == tall;
				// Four rails, and a square of beams in every third place.
				if (!(ea && eb || (ea || eb) && i % tall == 0)) continue;
				if (up) s.set(x + b, y, z + a, IRON);
				else s.set(x, y + b, z + a, IRON);
			}
		}
	}

	/** Yellow, and taller than anything else here. The island on its hook already has its tree. */
	private void crane(double cx, double cz) {
		int x = (int) Math.round(cx), z = (int) Math.round(cz), top = 29, arm = (int) Math.min(46, wx + Math.abs(cx) + 8), back = 13;
		stack(x + 1.5, 0, z + 1.5, 7, ROCK, "grass_block");
		for (int h = 0; h < 2; h++) s.box(x - 2 + h, h, z - 2 + h, x + 5 - h, h, z + 5 - h, "light_gray_concrete");
		truss(x, 2, z, x, top - 1, z, 3, 3);
		s.box(x - 1, top, z - 1, x + 4, top, z + 4, "gray_concrete");
		// Its cabin hangs under the arm, on the side of the plots.
		s.box(x + 5, top - 4, z + 1, x + 8, top - 1, z + 4, "white_concrete");
		s.box(x + 6, top - 3, z + 1, x + 8, top - 2, z + 4, "light_blue_stained_glass");
		s.box(x + 5, top - 3, z + 4, x + 7, top - 2, z + 4, "light_blue_stained_glass");
		truss(x + 4, top + 1, z, x + arm, top + 1, z, 3, 3);
		truss(x - back, top + 1, z, x - 1, top + 1, z, 3, 3);
		truss(x, top + 1, z, x, top + 9, z, 3, 3);
		s.box(x - back, top - 3, z, x - back + 4, top + 3, z + 3, "gray_concrete");
		s.box(x - back, top - 1, z, x - back + 4, top - 1, z + 3, "light_gray_concrete");
		for (int a : new int[] {0, 3}) {
			s.line(x + 3, top + 9, z + a, x + arm * 0.72, top + 5, z + a, 0.5, "gray_concrete");
			s.line(x, top + 9, z + a, x - back + 1, top + 4, z + a, 0.5, "gray_concrete");
		}
		s.set(x + 1, top + 10, z + 1, "redstone_block");
		// What it carries.
		int hx = x + (int) (arm * 0.72), hz = z + 1, hook = 21, land = 7;
		s.box(hx - 2, top, z, hx + 2, top, z + 3, "gray_concrete");
		for (int a : new int[] {-1, 1}) s.column(hx + a, hook + 1, top - 1, hz, "iron_chain[axis=y]");
		s.box(hx - 6, hook, hz, hx + 6, hook, hz, IRON);
		s.box(hx - 1, hook, hz - 1, hx + 1, hook, hz + 1, IRON);
		isle(hx, hz, 9, blot(hx, hz, 7, 0.12, 283), 9, (p, q) -> land, "grass_block", ROCK);
		for (int a : new int[] {-6, 6}) {
			s.column(hx + a, land, hook - 1, hz, "iron_chain[axis=y]");
			s.set(hx + a, land, hz, "iron_block");
			s.set(hx + a, land - 1, hz, "stone");
		}
		trees.oak(hx, land, hz + 1, 0.62, "oak_wood", "oak", "oak", "azalea");
		for (int a = -6; a <= 6; a++) for (int y = land + 7; y < hook; y++) if (Math.abs(a) == 6) s.set(hx + a, y, hz, "iron_chain[axis=y]");
		drift(hx, hz + 4, 4, 0.8, "short_grass", "poppy", "oxeye_daisy");
	}

	/** This is what an island looks like on the inside: ribs of oak. One half has its rock already, and its grass is being rolled out. */
	private void ribs(double cx, double cz) {
		double wide = 10;
		int n = 14, deep = 15;
		java.util.function.DoubleUnaryOperator at = y -> wide * Math.pow(Sketch.clamp((y + deep + 1) / deep, 0, 1), 0.62);
		// The finished half looks to the plots.
		Forms.Flat done = (x, z) -> (x - cx) * 0.8 + (z - cz) * 0.6 + s.noise(x, z, 4, 284) * 1.6;
		Forms.Form skin = Forms.hollow(Forms.rough(Forms.turned(cx, cz, -deep, -1.5, at), s, 0.5, 3, 285), 1.6);
		sculpt.make((x, y, z) -> Math.max(skin.at(x, y, z), done.at(x, z) + 1 + y * 0.12), cx - wide - 2, -deep, cz - wide - 2, cx + wide + 2, -2, cz + wide + 2, (x, y, z, up, in) -> ROCK.at(s, 0.3 + (y + deep) * 0.04, x, y, z), true, false);
		for (int i = 0; i < n; i++) {
			double a = Math.TAU * i / n;
			double[][] line = new double[7][];
			for (int j = 0; j < 7; j++) {
				double y = -1 - (deep - 1) * j / 6.0, d = at.applyAsDouble(y) - 0.6;
				line[j] = new double[] {cx + Math.cos(a) * d, y, cz + Math.sin(a) * d, 0.62};
			}
			trees.wood(line, RIB);
		}
		for (double y : new double[] {-1, -5.5, -10}) {
			double d = at.applyAsDouble(y) - 0.6;
			for (double a = 0; a < Math.TAU; a += 0.05) s.set((int) Math.round(cx + Math.cos(a) * d), (int) Math.round(y), (int) Math.round(cz + Math.sin(a) * d), RIB);
		}
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide, (x, z, d) -> {
			double left = done.at(x, z);
			if (left < 0) {
				s.set(x, -1, z, "grass_block");
				s.set(x, -2, z, "dirt");
			} else if (Math.floorMod(x + z, 4) == 0 || d > wide - 1.2) s.set(x, -1, z, RIB);
			else if (left < 4) s.set(x, -1, z, "oak_planks");
			if (left < 4) s.floor(x, z, 0);
		});
		// The rest of the grass, rolled up like a carpet.
		double c = 0.8, sn = 0.6;
		sculpt.make((x, y, z) -> {
			double u = (x - cx) * c + (z - cz) * sn - 1.4, v = -(x - cx) * sn + (z - cz) * c;
			return Math.max(far(u, y - 1.3) - 1.9, Math.abs(v) - 6.5);
		}, cx - 10, 0, cz - 10, cx + 10, 4, cz + 10, (x, y, z, up, in) -> {
			double v = Math.abs(-(x - cx) * sn + (z - cz) * c);
			return in > 0.9 || v > 5.6 && in > 0.5 ? "dirt" : "moss_block";
		}, true, false);
		trees.birch(cx - 5, 0, cz - 4, 9, 2.4, "birch", "birch", "azalea");
	}

	/** Trees in boxes that wait for an island, and stone and wood in tidy heaps. */
	private void nursery(double cx, double cz) {
		int x = (int) Math.round(cx), z = (int) Math.round(cz);
		for (int dx = -7; dx <= 7; dx++) for (int dz = -11; dz <= 11; dz++) {
			boolean rim = Math.abs(dx) == 7 || Math.abs(dz) == 11;
			s.set(x + dx, -1, z + dz, rim ? "stripped_oak_wood[axis=" + (Math.abs(dx) == 7 ? "z" : "x") + "]" : "oak_planks");
			if (Math.floorMod(dz, 5) == 1) s.set(x + dx, -2, z + dz, RIB);
			s.floor(x + dx, z + dz, 0);
		}
		// It rests on beams that come out of a rock.
		stack(x, -3, z, 5, ROCK, "stone");
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 0, 1}) trees.wood(new double[][] {{x + sx * 6, -2, z + sz * 9, 0.6}, {x + sx * 1.5, -11, z + sz * 3, 0.6}}, RIB);
		for (int i = 0; i < 4; i++) {
			int bx = x - 3 + i % 2 * 7, bz = z - 8 + i / 2 * 7;
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < 2; y++) s.set(bx + dx, y, bz + dz, dx == 0 && dz == 0 || y == 1 && Math.abs(dx) + Math.abs(dz) == 1 ? "dirt" : "spruce_planks");
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (Math.abs(dx) + Math.abs(dz) == 2) s.set(bx + dx, 2, bz + dz, "spruce_slab");
			switch (i) {
				case 0 -> trees.oak(bx, 2, bz, 0.5, "oak_wood", "oak", "oak", "azalea");
				case 1 -> trees.fir(bx, 2, bz, 9, 2.6, false, "dark_oak", "spruce", "spruce");
				case 2 -> trees.birch(bx, 2, bz, 8, 2.1, "birch", "birch", "azalea");
				default -> trees.umbrella(bx, 2, bz, 0.7, "acacia_wood", "jungle", "acacia", "acacia");
			}
		}
		// Blocks on a pallet, and trunks with wedges next to them.
		s.box(x - 5, 0, z + 5, x - 2, 0, z + 9, "oak_slab");
		for (int dx = 0; dx < 4; dx++) for (int dz = 0; dz < 5; dz++) for (int y = 1; y < 4; y++) if (y < 3 || dz < 3 && dx > 0) s.set(x - 5 + dx, y, z + 5 + dz, "smooth_stone");
		for (int row = 0; row < 3; row++) for (int i = 0; i < 4 - row; i++) for (int dz = 4; dz <= 9; dz++) s.set(x + 1 + i + (row > 1 ? 1 : row), row, z + dz, "oak_log[axis=z]");
	}
}
