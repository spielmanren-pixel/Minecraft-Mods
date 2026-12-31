package dev.matchpoint;

/** Build battle: a real building site. A plot of grass for everyone, sand paths between them, and big machines around. */
final class PlotsMap extends Playground {
	private static final String IRON = "yellow_concrete";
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
		ground();
		for (int i = 0; i < s.players; i++) plot(s.start(i)[0], s.start(i)[1], edge);
		crane(wx + 9, -wz - 8, 2.5, 33);
		if (s.players > 2) crane(-wx - 9, wz + 9, -0.65, 27);
		frame(-wx - 11, -wz - 10);
		digger(wx + 10, wz + 7);
		stacks();
		trees();
		clouds(6, wx * 0.5, Math.max(wx, wz) + 24, -23);
	}

	/** How far a spot is from the edge of the land. */
	private double land1(double x, double z) {
		double round = 14, ax = Math.abs(x) - (wx + 20 - round), az = Math.abs(z) - (wz + 20 - round);
		return Math.min(Math.max(ax, az), 0) + far(Math.max(ax, 0), Math.max(az, 0)) - round + s.noise(x, z, 9, 280) * 2;
	}

	private void ground() {
		int far = Math.max(wx, wz) + 24;
		for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
			double in = -land1(x, z);
			if (in <= 0) continue;
			double site = Math.max(Math.abs(x) - wx, Math.abs(z) - wz) + s.noise(x, z, 7, 281) * 2.4;
			s.set(x, -1, z, site < 6 ? "sand" : site < 7.6 && Tones.grain(x, 0, z) > -0.2 ? "coarse_dirt" : "grass_block");
			s.set(x, -2, z, site < 6 ? "sandstone" : "dirt");
			double down = 3 + Math.min(16, in * 0.9) * (0.75 + 0.35 * s.noise(x, z, 6, 282)) + s.noise(x, z, 2.6, 283);
			for (int y = 3; y <= down; y++) s.set(x, -y, z, GREY.at(s, 0.75 - y * 0.03, x, -y, z));
			s.floor(x, z, 0);
		}
	}

	/** Grass with a frame of stone, a post in every corner, and nothing else: the rest is up to whoever builds there. */
	private void plot(int cx, int cz, int edge) {
		for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) {
			boolean rim = Math.max(Math.abs(dx), Math.abs(dz)) == edge;
			s.set(cx + dx, -1, cz + dz, rim ? "polished_andesite" : "grass_block");
			if (!rim) s.set(cx + dx, -2, cz + dz, "dirt");
		}
		for (int x : new int[] {-edge, edge}) for (int z : new int[] {-edge, edge}) {
			s.set(cx + x, 0, cz + z, "stripped_spruce_log");
			s.set(cx + x, 1, cz + z, "stripped_spruce_log");
			s.set(cx + x, 2, cz + z, "lantern");
		}
	}

	/** A line of steel, up or sideways: four rails, and a rung between them every few blocks. */
	private void truss(double x0, double y0, double z0, double x1, double y1, double z1) {
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = Forms.len(dx, dy, dz);
		boolean up = dy > l * 0.7;
		int n = (int) Math.ceil(l * 1.6);
		for (int i = 0; i <= n; i++) {
			double t = (double) i / n, x = x0 + dx * t, y = y0 + dy * t, z = z0 + dz * t;
			int at = (int) Math.round(t * l);
			boolean rung = at % 4 == 0;
			for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
				if (a == 0 && b == 0 || a * b == 0 && !rung) continue;
				if (up) s.set((int) Math.round(x) + a, (int) Math.round(y), (int) Math.round(z) + b, IRON);
				else s.set((int) Math.round(x - dz / l * a), (int) Math.round(y) + b, (int) Math.round(z + dx / l * a), IRON);
			}
		}
	}

	/** A tower crane that swings something over the plots, far above everybody. */
	private void crane(int x, int z, double towards, int top) {
		s.box(x - 3, 0, z - 3, x + 3, 0, z + 3, "smooth_stone");
		s.box(x - 2, 1, z - 2, x + 2, 1, z + 2, "smooth_stone");
		truss(x, 1, z, x, top, z);
		double c = Math.cos(towards), sn = Math.sin(towards), reach = 27, back = 9;
		truss(x - c * back, top + 2, z - sn * back, x + c * reach, top + 2, z + sn * reach);
		// The cabin, the point above it, and the cables that hold the arm.
		int px = (int) Math.round(x + sn * 2 + c), pz = (int) Math.round(z - c * 2 + sn);
		s.box(px - 1, top - 1, pz - 1, px + 1, top + 1, pz + 1, (a, y, b) -> y == top ? "light_blue_stained_glass" : IRON);
		s.line(x, top + 3, z, x, top + 7, z, 0.4, IRON);
		s.line(x, top + 7, z, x + c * reach * 0.7, top + 3, z + sn * reach * 0.7, 0.2, "gray_concrete");
		s.line(x, top + 7, z, x - c * back, top + 3, z - sn * back, 0.2, "gray_concrete");
		int bx = (int) Math.round(x - c * back), bz = (int) Math.round(z - sn * back);
		s.box(bx - 1, top - 2, bz - 1, bx + 1, top + 1, bz + 1, "gray_concrete");
		int hx = (int) Math.round(x + c * reach * 0.86), hz = (int) Math.round(z + sn * reach * 0.86);
		s.box(hx - 1, top, hz - 1, hx + 1, top, hz + 1, "gray_concrete");
		s.column(hx, top - 9, top - 1, hz, "iron_chain[axis=y]");
		s.set(hx, top - 10, hz, "polished_blackstone");
		for (int a = -2; a <= 2; a++) for (int b = -1; b <= 1; b++) s.set(hx + a, top - 12, hz + b, "oak_planks");
		s.line(hx, top - 10, hz, hx - 2, top - 11, hz, 0.2, "gray_concrete");
		s.line(hx, top - 10, hz, hx + 2, top - 11, hz, 0.2, "gray_concrete");
	}

	/** A house that's half done: floors and pillars, and brick up to where they stopped today. */
	private void frame(int cx, int cz) {
		int hx = 7, hz = 6, story = 5;
		for (int dx = -hx; dx <= hx; dx++) for (int dz = -hz; dz <= hz; dz++) {
			int x = cx + dx, z = cz + dz;
			boolean ex = Math.abs(dx) == hx, ez = Math.abs(dz) == hz, post = (ex || dx == 0) && (ez || dz == 0);
			for (int f = 0; f < 3; f++) {
				int y = f * story;
				if (f < 2 || dx < 2) s.set(x, y - (f == 0 ? 1 : 0), z, "light_gray_concrete");
				if (post && (f < 2 || dx < 2)) for (int h = 0; h < story; h++) s.set(x, y + h + (f == 0 ? 0 : 1), z, "light_gray_concrete");
			}
			// The front is done downstairs, with holes where the windows go.
			if ((ex || ez) && !post) for (int h = 0; h < story - 1; h++) {
				boolean window = h > 0 && h < 3 && Math.floorMod(ex ? dz : dx, 6) > 1 && Math.floorMod(ex ? dz : dx, 6) < 5;
				if (!window) s.set(x, h, z, "bricks");
				if (dz == hz && dx < -1 && h < 2 + (dx + hx) * -0.3 + 2) s.set(x, story + 1 + h, z, "bricks");
			}
		}
		// Scaffolding in front of it.
		for (int dx = -hx - 1; dx <= hx + 1; dx++) for (int f = 1; f < 3; f++) for (int dz = 1; dz <= 2; dz++) s.set(cx + dx, f * story - 1, cz + hz + dz, "spruce_slab[type=top]");
		for (int dx = -hx - 1; dx <= hx + 1; dx += 4) for (int y = 0; y < 2 * story + 2; y++) s.add(cx + dx, y, cz + hz + 2, "scaffolding");
	}

	/** Big, yellow, and it just took a bite out of the ground. */
	private void digger(int cx, int cz) {
		for (int side : new int[] {-1, 1}) sculpt.make(Forms.box(cx, 1, cz + side * 3, 5, 1.5, 1.2, 1.2), cx - 6, 0, cz + side * 3 - 2, cx + 6, 3, cz + side * 3 + 2, (x, y, z, up, in) -> Math.abs(x - cx) < 4 && y == 1 ? "gray_concrete" : "black_concrete", true, false);
		s.box(cx - 3, 1, cz - 2, cx + 3, 2, cz + 2, "gray_concrete");
		s.box(cx - 4, 3, cz - 3, cx + 5, 5, cz + 3, (x, y, z) -> x > cx + 3 && y == 5 ? null : IRON);
		s.box(cx - 4, 3, cz + 1, cx - 1, 8, cz + 3, (x, y, z) -> y > 5 && y < 8 && !(x == cx - 4 && z == cz + 1 || x == cx - 1 && z == cz + 3) ? "light_blue_stained_glass" : IRON);
		// The arm: up, over, and down to the shovel.
		double[][] arm = {{cx - 3, 4, cz - 1, 1}, {cx - 8, 10, cz - 1, 0.9}, {cx - 13, 8, cz - 1, 0.8}, {cx - 15, 3, cz - 1, 0.7}};
		for (int i = 0; i < 3; i++) {
			double[] a = arm[i], b = arm[i + 1];
			s.line(a[0], a[1], a[2], b[0], b[1], b[2], i == 0 ? 0.9 : 0.6, IRON);
		}
		s.box(cx - 16, 0, cz - 2, cx - 14, 2, cz, (x, y, z) -> x == cx - 16 && y == 1 || x == cx - 15 && y == 2 ? null : "gray_concrete");
		// Next to it, what it dug out.
		sculpt.make(Forms.both(Forms.rough(Forms.egg(cx - 9, -1, cz + 6, 5, 4.2, 3.6), s, 0.5, 3, 284), Forms.above(-0.5)), cx - 15, 0, cz + 2, cx - 3, 4, cz + 11, (x, y, z, up, in) -> Tones.of("dirt", "coarse_dirt", "coarse_dirt").at(s, 0.5 + up * 0.2, x, y, z), false, false);
	}

	/** Pipes, planks and bricks, in neat piles. */
	private void stacks() {
		int z = wz + 6, x = -wx + 6;
		for (int i = 0; i < 6; i++) {
			int row = i < 3 ? 0 : i < 5 ? 1 : 2, at = i < 3 ? i * 3 : i < 5 ? (i - 3) * 3 + 1 : 3;
			for (int l = 0; l < 9; l++) for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) if (a != 1 || b != 1) {
				if (a % 2 == 0 && b % 2 == 0) continue;
				s.set(x + l, row * 2 + b, z + at + a, "orange_terracotta");
			}
		}
		int px = wx - 14, pz = -wz - 6;
		for (int k = 0; k < 3; k++) {
			int layers = 3 - k % 2;
			for (int l = 0; l < layers; l++) s.box(px + k * 6 - 14, l, pz - 4, px + k * 6 - 11, l, pz, l % 2 == 0 ? k == 1 ? "bricks" : "spruce_planks" : k == 1 ? "bricks" : "oak_planks");
		}
	}

	private void trees() {
		for (int i = 0; i < 40; i++) {
			double a = i * 2.39996, x = Math.cos(a) * (wx + 16), z = Math.sin(a) * (wz + 16);
			if (land1(x, z) > -2.5 || !on((int) Math.round(x), (int) Math.round(z), "grass_block") || !s.empty((int) x, 1, (int) z)) continue;
			boolean room = true;
			for (int dx = -4; dx <= 4 && room; dx++) for (int dz = -4; dz <= 4; dz++) if (s.solid((int) x + dx, 2, (int) z + dz) || s.solid((int) x + dx, 7, (int) z + dz)) room = false;
			if (room) trees.birch(x, 0, z, any(9, 12), any(2.2, 2.8), "birch", "birch", "azalea");
		}
	}
}
