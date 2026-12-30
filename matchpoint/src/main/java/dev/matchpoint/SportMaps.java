package dev.matchpoint;

/**
 * The places of the games that came with 5.0: a court, a stadium, a hall full of lasers, a track of ice, a yard where
 * anvils fall, a bridge of glass, two islands with a bridge between them, and a ring of islands with chests.
 */
final class SportMaps extends PartyMaps {
	private SportMaps(Sketch s) {
		super(s, 1);
	}

	private static final String[] NEON = {"cyan", "magenta", "lime", "orange"};

	/** Draws it, if it's one of these. */
	static boolean draws(String map, Sketch s) {
		SportMaps m = new SportMaps(s);
		switch (map) {
			case "STADIUM" -> m.stadium();
			case "ANVIL_YARD" -> m.yard();
			case "GLASS_BRIDGE" -> m.glass();
			case "BRIDGE_ISLES" -> m.bridge();
			case "SKY_RING" -> m.skies();
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Where someone's island is, when there are this many. */
	static int[] isle(int i, int all) {
		double a = Math.TAU * i / all;
		int far = SkyWars.ring(all);
		return new int[] {(int) Math.round(Math.cos(a) * far), (int) Math.round(Math.sin(a) * far)};
	}

	/** A tall lamp with a wall of lights on top that looks at the middle. */
	private void floodlight(int x, int y, int z, int tall) {
		int in = x > 0 ? -1 : 1, on = z > 0 ? -1 : 1;
		s.box(x - 1, y - 1, z - 1, x + 1, y, z + 1, "polished_deepslate");
		for (int k = 1; k <= tall; k++) s.set(x, y + k, z, k % 5 == 0 ? "polished_deepslate" : "polished_andesite");
		for (int a = -3; a <= 3; a++) for (int k = 0; k < 4; k++) {
			int px = x + a * -in * (on == in ? 1 : -1), pz = z + a * on * (on == in ? 1 : -1) * -1;
			px = x + a;
			pz = z - a * in * on;
			s.set(px, y + tall + k, pz, k == 0 || k == 3 || Math.abs(a) == 3 ? "gray_concrete" : "sea_lantern");
			s.add(px - in, y + tall + k, pz, "gray_concrete");
		}
	}

	/** Rows of seats that go up, with people's things on them. Its front is at this many blocks from the middle. */
	private void stand(Place p, int half, int front, int rows, int low, String seat, String trim, String frame) {
		for (int row = 0; row < rows; row++) for (int along = -half; along <= half; along++) {
			boolean stair = Math.floorMod(along, 12) == 6;
			int y = low + row;
			p.set(along, y, front + row, stair ? "smooth_stone_slab[type=" + (row % 2 == 0 ? "top" : "bottom") + "]" : stairs(row % 3 == 2 ? trim : seat, "south"));
			for (int k = low - 3; k < y; k++) p.set(along, k, front + row, Math.abs(along) == half || k == y - 1 ? frame : "smooth_stone");
			if (!stair && chance(0.3)) p.set(along, y + 1, front + row, s.pick("red", "blue", "yellow", "lime", "white", "orange", "light_blue", "pink") + "_carpet");
		}
		// The back wall, and a roof over the upper rows.
		int back = front + rows, high = low + rows;
		for (int along = -half; along <= half; along++) {
			for (int y = low - 3; y <= high + 5; y++) p.set(along, y, back, Math.floorMod(along, 6) == 0 ? frame : y > high + 1 && y < high + 5 ? "light_gray_stained_glass" : "smooth_stone");
			for (int k = 0; k <= Math.min(6, rows); k++) p.set(along, high + 6 - k / 4, back - k, k == Math.min(6, rows) ? "sea_lantern" : Math.floorMod(along, 6) == 0 ? frame : trim.equals("quartz") ? "quartz_slab[type=top]" : "smooth_stone_slab[type=top]");
		}
	}

	/** What the whole building stands on: a slab with a rock under it. */
	private void plinth(int x, int z) {
		for (int a = -x; a <= x; a++) for (int b = -z; b <= z; b++) {
			double t = Math.max(Math.abs(a) / (double) x, Math.abs(b) / (double) z);
			s.add(a, -3, b, t > 0.96 ? "stone_bricks" : "smooth_stone");
			int down = (int) Math.round(2 + 13 * Math.pow(1 - t, 0.7) * (0.75 + 0.5 * s.noise(a, b, 4, 62)) + Math.max(0, s.noise(a, b, 2.4, 63)) * 4);
			for (int k = 4; k <= 3 + down; k++) s.add(a, -k, b, k == 4 ? "stone_bricks" : stone(a, -k, b));
			if (t > 0.97 && chance(0.12)) for (int k = 1; k <= 2 + s.random.nextInt(5); k++) s.add(a, -3 - k - 1, b, "cave_vines_plant[berries=" + chance(0.3) + "]");
		}
	}

	// Soccer

	private void stadium() {
		int wide = Soccer.wide(r);
		for (int x = -r; x <= r; x++) for (int z = -wide; z <= wide; z++) {
			int ax = Math.abs(x), az = Math.abs(z);
			boolean line = ax == r || az == wide || x == 0 || Math.abs(Math.hypot(x, z) - 5) < 0.55 || x == 0 && z == 0
				|| (ax == r - 6 && az <= 7 || ax > r - 6 && az == 7) || (ax == r - 3 && az <= 5 || ax > r - 3 && az == 5);
			s.set(x, -1, z, line ? "white_concrete" : Math.floorMod(Math.floorDiv(x + r, 4), 2) == 0 ? "lime_concrete_powder" : "green_concrete_powder");
			if (!line) s.set(x, -1, z, Math.floorMod(Math.floorDiv(x + r, 4), 2) == 0 ? "grass_block" : "moss_block");
			s.set(x, -2, z, "dirt");
			s.floor(x, z, 0);
		}
		int goal = (int) Soccer.GOAL_WIDE, tall = 4;
		for (int side : new int[] {-1, 1}) {
			String team = side < 0 ? "red" : "blue";
			// The goal: posts, a bar, and a net behind it.
			for (int k = 1; k <= 4; k++) for (int z = -goal - 1; z <= goal + 1; z++) {
				boolean post = Math.abs(z) == goal + 1;
				int x = side * (r + k);
				s.set(x, -1, z, team + "_concrete");
				s.set(x, -2, z, "dirt");
				for (int y = 0; y <= tall; y++) {
					boolean bar = y == tall;
					if (k == 1 && (post || bar)) s.set(x, y, z, "white_concrete");
					else if (post || bar || k == 4) s.set(x, y, z, "white_stained_glass");
				}
			}
			// The wall beside it.
			for (int z = -wide - 1; z <= wide + 1; z++) if (Math.abs(z) > goal + 1) for (int y = -1; y <= 1; y++) s.set(side * (r + 1), y, z, y < 0 ? "smooth_stone" : y == 1 ? "smooth_quartz_slab" : Math.floorMod(z, 6) < 3 ? team + "_concrete" : "white_concrete");
		}
		String[] ads = {"yellow", "light_blue", "magenta", "orange", "lime", "cyan"};
		for (int side : new int[] {-1, 1}) for (int x = -r - 1; x <= r + 1; x++) for (int y = -1; y <= 1; y++) s.set(x, y, side * (wide + 1), y < 0 ? "smooth_stone" : y == 1 ? "smooth_quartz_slab" : ads[Math.floorMod(Math.floorDiv(x, 5), ads.length)] + "_concrete");
		for (int y = 1; y <= 16; y++) {
			for (int x = -r - 1; x <= r + 1; x++) for (int side : new int[] {-1, 1}) s.add(x, y, side * (wide + 1), "barrier");
			for (int z = -wide - 1; z <= wide + 1; z++) for (int side : new int[] {-1, 1}) if (Math.abs(z) > goal || y >= tall) s.add(side * (r + 1), y, z, "barrier");
		}
		stand(new Place(0, 0, 0, 0), r - 2, wide + 4, 10, 1, "stone_brick", "quartz", "smooth_quartz");
		stand(new Place(0, 0, 0, 2), r - 2, wide + 4, 10, 1, "stone_brick", "quartz", "smooth_quartz");
		for (int side : new int[] {1, 3}) stand(new Place(0, 0, 0, side), wide - 2, r + 8, 6, 1, side == 1 ? "crimson" : "warped", "quartz", "smooth_quartz");
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) floodlight(x * (r + 9), -2, z * (wide + 9), 18);
		// A walk around it, and flags in both colors.
		for (int x = -r - 7; x <= r + 7; x++) for (int z = -wide - 3; z <= wide + 3; z++) if (s.empty(x, -1, z)) {
			s.set(x, -1, z, (x + z & 1) == 0 ? "polished_andesite" : "smooth_stone");
			s.set(x, -2, z, "smooth_stone");
		}
		for (int side : new int[] {-1, 1}) for (int z : new int[] {-wide - 2, wide + 2}) flag(side * (r + 4), 0, z, 9, 4, "quartz_pillar", side < 0 ? "red" : "blue", "white");
		for (int x = -r + 4; x < r; x += 8) for (int z : new int[] {-wide / 2, wide / 2}) light(x, 6, z);
		plinth(r + 15, wide + 15);
		clouds(r + 16, -25, "white_stained_glass");
	}

	// Anvil rain

	private void yard() {
		s.disc(r + 0.4, (x, z, d) -> {
			s.set(x, -1, z, Anvils.plain(x, z));
			for (int k = 2; k <= 4; k++) s.set(x, -k, z, k == 2 ? "polished_deepslate" : "deepslate_bricks");
			s.floor(x, z, 0);
		});
		// A low rim of iron, and an oven of a wall around it.
		s.ring(r + 0.4, r + 1.9, (x, z, d) -> {
			boolean post = beside(x, z, 16, 0) < 0.7;
			for (int y = -4; y <= 1; y++) s.set(x, y, z, post ? "polished_blackstone" : y == 1 ? "iron_bars" : y == 0 ? "smooth_stone" : "deepslate_bricks");
			if (post) {
				s.set(x, 2, z, "polished_blackstone");
				s.set(x, 3, z, "lantern");
			}
			for (int y = 2; y < 22; y++) s.add(x, y, z, "barrier");
		});
		// The forge around it: lava in a ring, four cranes with an anvil each, chimneys that smoke.
		s.ring(r + 1.9, r + 6, (x, z, d) -> {
			boolean bank = d > r + 5 || d < r + 2.7;
			for (int y = -5; y <= -3; y++) s.set(x, y, z, bank || y == -5 ? mix(x, y, z, "blackstone", "deepslate_bricks", "polished_blackstone_bricks") : "lava");
		});
		s.ring(r + 6, r + 12, (x, z, d) -> {
			int down = (int) Math.round(5 + (r + 12 - d) * 1.1 + s.noise(x, z, 3, 90) * 3);
			for (int k = 3; k <= down; k++) s.set(x, -k, z, k == 3 ? mix(x, k, z, "polished_andesite", "stone_bricks", "cracked_stone_bricks", "polished_andesite") : stone(x, -k, z));
			s.floor(x, z, -2);
		});
		s.disc(r + 6, (x, z, d) -> {
			int down = (int) Math.round(6 + (1 - d / (r + 6)) * 12 + s.noise(x, z, 3, 91) * 3);
			for (int k = 5; k <= down; k++) s.add(x, -k, z, k == 5 ? "deepslate_bricks" : mix(x, -k, z, "deepslate", "cobbled_deepslate", "tuff"));
		});
		double far = r + 9;
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int x = (int) Math.round(Math.cos(a) * far), z = (int) Math.round(Math.sin(a) * far);
			crane(x, -2, z, a);
			double b = Math.TAU * i / 4;
			int hx = (int) Math.round(Math.cos(b) * (far + 0.5)), hz = (int) Math.round(Math.sin(b) * (far + 0.5));
			if (i % 2 == 0) giantAnvil(hx, -2, hz, i / 2);
			else chimney(hx, -2, hz);
		}
		for (int i = 0; i < 8; i++) light(Math.cos(Math.TAU * i / 8) * r * 0.6, 5, Math.sin(Math.TAU * i / 8) * r * 0.6);
		clouds(r + 15, -23, "gray_stained_glass");
	}

	/** An arm that reaches over the floor, high up, with an anvil on a chain. */
	private void crane(int x, int y, int z, double a) {
		int top = 19;
		s.box(x - 1, y, z - 1, x + 1, y + 1, z + 1, "polished_blackstone");
		for (int k = y + 2; k <= top; k++) {
			s.set(x, k, z, "orange_concrete");
			if (k % 3 == 0) for (int[] side : SIDES) s.set(x + side[0], k, z + side[1], "iron_bars");
		}
		double dx = -Math.cos(a), dz = -Math.sin(a), reach = Math.hypot(x, z) * 0.62;
		for (double t = -4; t <= reach; t += 0.4) {
			int px = (int) Math.round(x + dx * t), pz = (int) Math.round(z + dz * t);
			s.set(px, top + 1, pz, "orange_concrete");
			if (Math.floorMod((int) Math.round(t), 2) == 0) s.set(px, top + 2, pz, "iron_bars");
		}
		int bx = (int) Math.round(x - dx * 4), bz = (int) Math.round(z - dz * 4);
		s.box(bx - 1, top, bz - 1, bx + 1, top + 1, bz + 1, "gray_concrete");
		int hx = (int) Math.round(x + dx * reach), hz = (int) Math.round(z + dz * reach);
		s.column(hx, top - 2, top, hz, "iron_chain[axis=y]");
		s.set(hx, top - 3, hz, "anvil");
	}

	/** An anvil as big as a house. */
	private void giantAnvil(int cx, int y, int cz, int i) {
		boolean x = Math.abs(cx) < Math.abs(cz);
		Block iron = (a, b, c) -> mix(a, b, c, "gray_concrete", "polished_deepslate", "gray_concrete");
		int[][] tiers = {{5, 3, 0, 1}, {3, 2, 2, 2}, {2, 1, 3, 5}, {6, 3, 6, 8}};
		for (int[] t : tiers) s.box(cx - (x ? t[0] : t[1]), y + t[2], cz - (x ? t[1] : t[0]), cx + (x ? t[0] : t[1]), y + t[3], cz + (x ? t[1] : t[0]), iron::at);
		for (int k = -6; k <= 6; k++) for (int w = -3; w <= 3; w++) if (Math.abs(k) == 6 || Math.abs(w) == 3) s.set(cx + (x ? k : w), y + 8, cz + (x ? w : k), "light_gray_concrete");
	}

	private void chimney(int cx, int y, int cz) {
		for (int k = 0; k < 16; k++) {
			int at = y + k;
			double w = 3.4 - k * 0.07;
			tube(cx, cz, w, 1.3, at, at, (x, b, z) -> k0(b, y) ? "polished_blackstone_bricks" : mix(x, b, z, "bricks", "bricks", "granite", "bricks"));
		}
		s.around(cx, cz, -1, 1.6, (x, z, d) -> s.set(x, y + 13, z, "hay_block"));
		s.set(cx, y + 14, cz, "campfire[signal_fire=true]");
		s.around(cx, cz, -1, 1.6, (x, z, d) -> s.set(x, y, z, "magma_block"));
	}

	private static boolean k0(int b, int y) {
		return Math.floorMod(b - y, 5) == 0;
	}

	// The glass bridge

	private void glass() {
		int rows = Glass.rows(r), first = Glass.row(0, rows), last = Glass.row(rows - 1, rows);
		for (int i = 0; i < rows; i++) for (int side : new int[] {-1, 1}) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			s.set(Glass.row(i, rows) + a, -1, side * Glass.ASIDE + b, "light_blue_stained_glass");
			s.floor(Glass.row(i, rows) + a, side * Glass.ASIDE + b, 0);
		}
		// The start and the finish, like two stages of a show.
		for (int side : new int[] {-1, 1}) {
			int from = side < 0 ? -r - 3 : last + 4, to = side < 0 ? first - 4 : r + 3;
			boolean goal = side > 0;
			for (int x = from; x <= to; x++) for (int z = -5; z <= 5; z++) {
				boolean rim = Math.abs(z) == 5 || x == from || x == to;
				s.set(x, -1, z, rim ? goal ? "gold_block" : "polished_blackstone_bricks" : goal ? (x + z & 1) == 0 ? "white_concrete" : "black_concrete" : (x + z & 1) == 0 ? "red_concrete" : "white_concrete");
				double t = Math.max(Math.abs(z) / 5.0, Math.abs(x - (from + to) / 2.0) / ((to - from) / 2.0 + 0.5));
				for (int k = 2; k <= 3 + (int) ((1 - t) * 8 + s.noise(x, z, 3, 92) * 2 + 2); k++) s.set(x, -k, z, k == 2 ? "polished_blackstone" : stone(x, -k, z));
				s.floor(x, z, 0);
			}
			// Curtains at the back.
			int back = side < 0 ? from - 1 : to + 1;
			for (int z = -7; z <= 7; z++) for (int y = -1; y <= 11; y++) {
				boolean open = Math.abs(z) < 4 - y / 4 && y < 8;
				s.set(back, y, z, y >= 9 ? y == 9 ? "gold_block" : "red_wool" : open ? "black_concrete" : Math.floorMod(z, 3) == 0 ? "red_concrete" : goal ? "yellow_wool" : "red_wool");
			}
			for (int z : new int[] {-7, 7}) for (int y = -1; y <= 12; y++) s.set(back - side, y, z, y == 12 ? "shroomlight" : y % 4 == 3 ? "gold_block" : "polished_blackstone");
			for (int z = -6; z <= 6; z += 2) s.set(back - side, 10, z, z % 4 == 0 ? "sea_lantern" : "shroomlight");
			// Steps down from nothing: barriers, so nobody walks around it.
			for (int x = from; x <= to; x++) for (int y = 0; y < 14; y++) for (int z : new int[] {-6, 6}) s.add(x, y, z, "barrier");
			for (int z = -6; z <= 6; z++) for (int y = 0; y < 14; y++) s.add(back, y, z, "barrier");
		}
		// Two rails of lights, out of reach.
		for (int side : new int[] {-1, 1}) {
			for (int x = first - 5; x <= last + 5; x++) {
				for (int y = -3; y < 14; y++) s.add(x, y, side * 5, "barrier");
				s.set(x, 1, side * 8, Math.floorMod(x, 4) == 0 ? "shroomlight" : "yellow_concrete");
				s.set(x, 0, side * 8, "polished_blackstone");
				if (Math.floorMod(x, 8) == 0) {
					for (int y = -6; y <= 9; y++) s.set(x, y, side * 9, y == 9 ? "sea_lantern" : "polished_blackstone");
					s.set(x, 9, side * 8, "polished_blackstone");
					s.set(x, 8, side * 8, "pearlescent_froglight");
				}
			}
			for (int x = first - 4; x + 8 <= last + 5; x += 8) lights(x, 8, side * 9, x + 8, 8, side * 9, 2.2, 2, "shroomlight", "lantern[hanging=true]");
		}
		// Glowing dice, stars and rings that float around.
		for (int i = 0; i < 10; i++) {
			double a = Math.TAU * i / 10 + 0.3, out = r + between(4, 11);
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out), y = -4 + s.random.nextInt(12), w = 2;
			if (Math.abs(z) < 13) continue;
			String color = NEON[i % 4];
			if (i % 2 == 0) s.box(x - w, y, z - w, x + w, y + 4, z + w, (px, b, pz) -> {
				int ax = Math.abs(px - x), az = Math.abs(pz - z), ay = Math.abs(b - y - 2);
				if (Math.max(ax, Math.max(az, ay)) < 2) return null;
				boolean dot = (ax == 1 || ax == 2) && (az == 1 || az == 2) && (ay == 1 || ay == 2) && (ax == 2 ? 1 : 0) + (az == 2 ? 1 : 0) + (ay == 2 ? 1 : 0) == 1;
				return dot ? "black_concrete" : color.equals("cyan") ? "light_blue_concrete" : color.equals("magenta") ? "pink_concrete" : color.equals("lime") ? "lime_concrete" : "yellow_concrete";
			});
			else for (double t = 0; t < Math.TAU; t += 0.12) s.set((int) Math.round(x + Math.cos(t) * 4 * Math.sin(a)), (int) Math.round(y + 2 + Math.sin(t) * 4), (int) Math.round(z - Math.cos(t) * 4 * Math.cos(a)), (int) (t * 4) % 2 == 0 ? "sea_lantern" : color + "_stained_glass");
		}
		for (int x = -r; x <= r; x += 6) light(x, 3, 0);
		clouds(r + 10, -20, "purple_stained_glass");
	}

	// Bridge battle

	private void bridge() {
		int shore = Bridges.SHORE, hole = Bridges.HOLE, isle = Bridges.ISLE;
		for (int side : new int[] {-1, 1}) {
			String team = side < 0 ? "red" : "blue", wood = side < 0 ? "crimson" : "warped";
			for (int x = shore - 1; x <= hole + 6; x++) for (int z = -isle - 2; z <= isle + 2; z++) {
				double t = Math.max(Math.abs(z) / (isle + 1.5), Math.abs(x - (shore + hole + 4) / 2.0) / ((hole + 4 - shore) / 2.0 + 1.2)) + s.noise(x * side, z, 3, 93) * 0.09;
				if (t > 1 && Math.abs(z) > 1) continue;
				if (t > 1.15) continue;
				boolean path = Math.abs(z) <= 1 && x < hole - 2, ring = Math.max(Math.abs(x - hole), Math.abs(z)) == 2, inside = Math.max(Math.abs(x - hole), Math.abs(z)) <= 1;
				if (!inside) s.set(side * x, -1, z, ring ? team + "_concrete" : path ? team + "_terracotta" : t > 0.86 ? "stone_bricks" : s.noise(x, z, 2.5, 94) > 0.3 ? "moss_block" : "grass_block");
				int down = (int) Math.round(3 + (1 - Math.min(1, t)) * 13 + s.noise(x, z, 3, 95) * 3);
				if (inside || ring) down = Math.max(down, 9);
				for (int k = 2; k <= down; k++) {
					if (inside && k <= 6) continue;
					s.set(side * x, -k, z, inside && k == 7 ? "purple_stained_glass" : inside && k == 8 ? "sea_lantern" : ring ? k < 7 ? team + "_concrete" : "polished_blackstone" : k <= 3 ? "dirt" : stone(side * x, -k, z));
				}
				if (!inside) s.floor(side * x, z, 0);
			}
			// A tower behind the hole with their color, and trees in the back corners.
			int tx = side * (hole + 9);
			isle(tx, 0, 0, 5.4, 10, "grass_block", "dirt", this::stone);
			tube(tx, 0, 3.4, 1.3, 0, 13, (x, y, z) -> y == 13 || y == 0 ? "polished_andesite" : y % 5 == 4 && Math.abs(z) < 1 ? team + "_stained_glass" : mix(x, y, z, "stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks"));
			tube(tx, 0, 4.2, 1.3, 13, 14, (x, y, z) -> y == 13 ? "polished_andesite" : (x + z & 1) == 0 ? "stone_bricks" : null);
			spire(tx, 15, 0, 3.8, 9, (x, y, z) -> y % 3 == 0 ? "white_concrete" : team + "_concrete", "gold_block");
			s.set(tx, 5, 0, "sea_lantern");
			for (int z : new int[] {-1, 1}) {
				tree(side * (shore + 13), 0, z * (isle + 7), "oak", 7.5, 3.6, 0.55, 5, 2);
				isle(side * (shore + 13), 0, z * (isle + 7), 4.6, 8, "grass_block", "dirt", this::stone);
				fall(side * (shore + 13), 0, z * (isle + 7), 4.4, 0.7 * z * side, 15);
				flag(side * (shore + 1), 0, z * (isle - 1), 7, 3, wood + "_fence", team, "white");
				s.set(side * (hole + 3), 0, z * 4, "lantern");
				light(side * (shore + 5), 4, z * 4);
			}
		}
		for (int x = -shore + 1; x < shore; x++) for (int z = -1; z <= 1; z++) {
			s.set(x, -1, z, (x == 0 ? "white" : x < 0 ? "red" : "blue") + "_terracotta");
			s.floor(x, z, 0);
		}
		for (int x = -shore + 3; x < shore; x += 6) light(x, 5, 0);
		for (int i = 0; i < 6; i++) {
			double a = Math.PI / 2 + (i - 2.5) * 0.36 + (i % 2) * Math.PI;
			balloon(Math.cos(a) * 36, 3 + i * 2, Math.sin(a) * 36, 3.6 + i % 3 * 0.5, RAINBOW[i], "white");
		}
		wall();
		clouds(r + 8, -23, "white_stained_glass");
	}

	// Sky wars

	private void skies() {
		int all = s.players, ring = SkyWars.ring(all);
		// The middle: a wide island with a round temple, and a giant tree in it.
		int main = 9;
		s.disc(main + 2, (x, z, d) -> {
			double t = d / (main + 1 + s.noise(x, z, 4, 96) * 1.2);
			if (t > 1) return;
			boolean path = d > 4.4 && d < 6 || (Math.abs(x) < 2 || Math.abs(z) < 2) && d > 3;
			s.set(x, -1, z, path ? mix(x, 0, z, "stone_bricks", "mossy_stone_bricks", "polished_andesite", "cracked_stone_bricks") : "grass_block");
			int down = (int) Math.round(3 + 14 * Math.pow(1 - t, 0.75) + Math.max(0, s.noise(x, z, 2.2, 97)) * 5);
			for (int k = 2; k <= down; k++) s.set(x, -k, z, k < 4 ? "dirt" : stone(x, -k, z));
			s.floor(x, z, 0);
		});
		tree(0, 0, 0, "cherry", 12, 6, 0.5, 7, 5);
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int px = (int) Math.round(Math.cos(a) * 7), pz = (int) Math.round(Math.sin(a) * 7);
			column(px, 0, pz, 5 + i % 2);
			int[] at = {(int) Math.round(Math.cos(a) * 4.6), (int) Math.round(Math.sin(a) * 4.6)};
			s.set(at[0], 0, at[1], "chest[facing=" + facing(at[0], at[1]) + "]");
			s.set(at[0], -1, at[1], "gold_block");
			light(px, 4, pz);
		}
		fall(0, 0, 0, main * 0.8, 1.1, 18);
		petals(0, 0, 0, main);
		String[] woods = {"oak", "cherry", "birch", "spruce", "acacia", "dark_oak", "jungle", "mangrove"};
		for (int i = 0; i < all; i++) {
			int[] at = isle(i, all);
			double a = Math.atan2(at[1], at[0]);
			grassy(at[0], 0, at[1], 5.6, 9);
			// Everyone gets the same ground to stand on, whatever shape the rock has.
			s.around(at[0], at[1], -1, 4.3, (x, z, d) -> {
				if (!s.solid(x, -1, z)) s.set(x, -1, z, "grass_block");
				if (!s.solid(x, -2, z)) s.set(x, -2, z, "dirt");
				s.floor(x, z, 0);
			});
			s.set(at[0], -1, at[1], "polished_andesite");
			double back = a + 0.0;
			String wood = woods[i % woods.length];
			int tx = at[0] + (int) Math.round(Math.cos(back) * 3.4), tz = at[1] + (int) Math.round(Math.sin(back) * 3.4);
			if (wood.equals("spruce")) fir(tx, 0, tz, 8, 2.4, "spruce", false);
			else tree(tx, 0, tz, wood, 5.5, 2.8, 0.55, 4, 2);
			for (int k = 0; k < 3; k++) {
				double b = a + Math.PI + (k - 1) * 1.55 + (k == 1 ? 0.5 : 0);
				int cx = at[0] + (int) Math.round(Math.cos(b) * 3.1), cz = at[1] + (int) Math.round(Math.sin(b) * 3.1);
				for (int y = 0; y < 4; y++) s.clear(cx, y, cz);
				if (!s.solid(cx, -1, cz)) s.set(cx, -1, cz, "grass_block");
				s.set(cx, 0, cz, "chest[facing=" + facing(at[0] - cx, at[1] - cz) + "]");
			}
			for (int y = 0; y < 4; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if ((dx | dz) == 0 || y < 2) if (!String.valueOf(s.get(at[0] + dx, y, at[1] + dz)).startsWith("chest")) s.clear(at[0] + dx, y, at[1] + dz);
			if (i % 2 == 0) fall(at[0], 0, at[1], 5, 0.4, 14);
			petals(at[0], 0, at[1], 4.5);
			light(at[0], 4, at[1]);
		}
		// Small rocks between the middle and everyone, to rest on.
		if (ring >= 28) for (int i = 0; i < all; i++) {
			double a = Math.TAU * (i + 0.5) / all, out = (ring + main) / 2.0;
			int x = (int) Math.round(Math.cos(a) * out), z = (int) Math.round(Math.sin(a) * out);
			if (all > 10 && i % 2 == 1) continue;
			grassy(x, i % 2 == 0 ? 2 : -1, z, 2.4, 5);
		}
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6 + 0.2;
			if (i % 2 == 0) balloon(Math.cos(a) * (r + 7), 6 + i * 2, Math.sin(a) * (r + 7), 5, RAINBOW[i + 1], "white");
			else grassy(Math.cos(a) * (r + 8), 8 - i, Math.sin(a) * (r + 8), 5, 9);
		}
		s.ring(r + 2, r + 3.4, (x, z, d) -> {
			for (int y = -20; y < Sketch.CEILING; y++) s.add(x, y, z, "barrier");
		});
		clouds(r + 10, -24, "white_stained_glass");
	}
}
