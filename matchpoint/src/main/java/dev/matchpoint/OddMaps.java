package dev.matchpoint;

/** Maps that follow their own rules: islands in the sky, the moon, a room where you're as small as a mouse. */
final class OddMaps extends Drawn {
	OddMaps(Sketch s) {
		super(s);
	}

	// Sky Islands

	/** Falling is deadly here. The bridges have no rails, on purpose. */
	void skyIslands() {
		int middle = Math.max(6, r / 5 + 1);
		island(0, 0, 0, middle, 1.1);
		int inner = Math.max(s.players, 4);
		double reach = s.startRadius * 0.62;
		int[][] stops = new int[inner][];
		for (int i = 0; i < inner; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / inner, reach);
			stops[i] = new int[] {p[0], s.random.nextInt(3) - 1, p[1]};
			island(p[0], stops[i][1], p[1], 2.6 + r / 20.0, 1.2);
		}
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			island(p[0], 0, p[1], 3.6 + r / 24.0, 1.3);
		}
		for (int i = 0; i < inner; i++) hop(stops[i], new int[] {0, 0, 0}, "spruce");
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i), here = {p[0], 0, p[1]};
			int nearest = (int) Math.floor((double) i / s.players * inner);
			hop(here, stops[nearest % inner], "oak");
			hop(here, stops[Math.floorMod(nearest - 1, inner)], "oak");
		}
		// Rocks to jump across for whoever dares, from start to start.
		for (int i = 0; i < s.players && s.players > 1; i++) {
			double a0 = Math.TAU * i / s.players, a1 = Math.TAU * (i + 1) / s.players;
			int steps = (int) Math.round((a1 - a0) * s.startRadius / 3.6);
			if (steps > 40) continue;
			for (int k = 2; k < steps - 1; k++) {
				double a = a0 + (a1 - a0) * k / steps;
				int x = (int) Math.round(Math.cos(a) * s.startRadius), z = (int) Math.round(Math.sin(a) * s.startRadius);
				if (!s.empty(x, -1, z)) continue;
				int up = -1 + (int) Math.round(Math.sin(k * 1.3) * 0.8);
				s.set(x, up, z, s.mostly("mossy_cobblestone", 2, "stone", "andesite"));
				s.set(x + s.pick(0, 1), up, z + s.pick(0, 1), s.mostly("mossy_cobblestone", 1, "stone"));
				if (s.random.nextBoolean()) s.set(x, up - 1, z, "stone");
			}
		}
		// A broken temple in the middle, with a tree that grew through it.
		int ring = middle - 2;
		for (int i = 0; i < 8; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 8, ring);
			int high = i % 3 == 0 ? 1 + s.random.nextInt(2) : 5;
			s.column(p[0], 0, high - 1, p[1], "quartz_pillar");
			s.set(p[0], high, p[1], high == 5 ? "chiseled_quartz_block" : "quartz_slab");
			s.take(p[0], p[1], 1);
		}
		s.ring(ring - 0.6, ring + 0.6, (x, z, d) -> {
			if (s.noise(x, z, 4, 8) > -0.15 && s.solid(x, 5, z) || s.noise(x, z, 5, 9) > 0.2) s.set(x, 6, z, "smooth_quartz_slab");
		});
		s.roundTree(0, 0, 0, "cherry", 8, 4.2);
		// Every other island has something of its own.
		for (int i = 0; i < inner; i++) {
			int x = stops[i][0], y = stops[i][1], z = stops[i][2];
			switch (i % 4) {
				case 0 -> s.roundTree(x, y, z, "birch", 5, 2.4);
				case 1 -> crates(x, y, z);
				case 2 -> s.rock(x, y, z, 1.4, (a, b, c) -> s.mostly("mossy_cobblestone", 1, "stone"));
				default -> {
					s.set(x, y, z, "campfire");
					s.set(x + 2, y, z, "oak_stairs[facing=east]");
					s.set(x - 2, y, z, "oak_stairs[facing=west]");
				}
			}
		}
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double away = Math.hypot(p[0], p[1]);
			int x = (int) Math.round(p[0] * (1 + 2.6 / away)), z = (int) Math.round(p[1] * (1 + 2.6 / away));
			s.set(x, 0, z, "oak_fence");
			s.set(x, 1, z, "lantern");
		}
		s.disc(r + 1, (x, z, d) -> {
			int y = s.floor(x, z);
			String ground = s.get(x, y - 1, z);
			if (ground == null || !ground.equals("grass_block") || !s.empty(x, y, z) || s.random.nextInt(3) > 0) return;
			s.set(x, y, z, s.pick("short_grass", "short_grass", "short_grass", "dandelion", "cornflower", "oxeye_daisy", "poppy"));
		});
		// Clouds below, balloons far away.
		for (int i = 0; i < r / 3; i++) {
			double a = s.random.nextDouble() * Math.TAU, d = Math.sqrt(s.random.nextDouble()) * r;
			double cx = Math.cos(a) * d, cz = Math.sin(a) * d, cy = -15 - s.random.nextInt(3);
			for (int k = 0; k < 3; k++) s.blob(cx + s.random.nextInt(7) - 3, cy, cz + s.random.nextInt(5) - 2, 4 + s.random.nextInt(3), 1.2, 3 + s.random.nextInt(2), 0.3, (x, y, z) -> s.inside(x, z, 0) ? "white_stained_glass" : null, false);
		}
		String[][] colors = {{"red", "white"}, {"yellow", "orange"}, {"light_blue", "white"}, {"lime", "yellow"}, {"magenta", "pink"}, {"blue", "light_blue"}};
		for (int i = 0; i < 6; i++) {
			int[] p = s.polar(Math.TAU * (i + s.random.nextDouble() * 0.5) / 6, r + 8.5);
			balloon(p[0], 1 + s.random.nextInt(9), p[1], colors[i]);
		}
		s.bottom = -20;
		s.glow(12, 4, 7);
	}

	private void hop(int[] from, int[] to, String wood) {
		double far = Math.hypot(to[0] - from[0], to[2] - from[2]), dx = (to[0] - from[0]) / far, dz = (to[2] - from[2]) / far;
		// From edge to edge, wherever the edges are.
		double a = 0, b = far;
		while (a < far && s.solid((int) Math.round(from[0] + dx * a), from[1] - 1, (int) Math.round(from[2] + dz * a))) a += 0.5;
		while (b > 0 && s.solid((int) Math.round(from[0] + dx * b), to[1] - 1, (int) Math.round(from[2] + dz * b))) b -= 0.5;
		if (b <= a) return;
		a -= 1;
		b += 1;
		hangingBridge(from[0] + dx * a, from[1], from[2] + dz * a, from[0] + dx * b, to[1], from[2] + dz * b, 1, Math.min(1.6, (b - a) / 9), wood, false);
		for (double end : new double[] {a, b}) for (int side : new int[] {-2, 2}) {
			int x = (int) Math.round(from[0] + dx * end - dz * side), z = (int) Math.round(from[2] + dz * end + dx * side), y = end == a ? from[1] : to[1];
			if (s.solid(x, y - 1, z) && s.empty(x, y, z)) s.set(x, y, z, wood + "_fence");
		}
	}

	/** Grass on top, rock below, ending in a point, with roots and sometimes a waterfall. */
	private void island(int x, int y, int z, double size, double deep) {
		s.around(x, z, -1, size + 1.5, (a, c, d) -> {
			double edge = size + s.noise(a, c, 3.5, 5) * 0.9;
			if (d > edge) return;
			int down = (int) Math.round(Math.pow(1 - d / (edge + 0.4), 0.75) * size * deep + s.noise(a, c, 2.5, 6) * 0.8 + 1);
			for (int i = 1; i <= down + 1; i++) s.add(a, y - i, c, i == 1 ? "grass_block" : i <= 3 ? "dirt" : s.mostly("stone", 4, "andesite", "mossy_cobblestone", i > 5 ? "tuff" : "coal_ore"));
			s.floor(a, c, y);
			if (s.random.nextInt(5) == 0) s.add(a, y - down - 2, c, "hanging_roots");
		});
		s.take(x, z, size);
		if (s.random.nextInt(3) == 0) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, size);
			for (int i = 1; i < 15; i++) if (s.empty(x + p[0], y - i, z + p[1]) || i == 1) s.set(x + p[0], y - i, z + p[1], i == 1 ? "water" : "water[level=8]");
		}
	}

	private void balloon(int x, int y, int z, String[] colors) {
		double size = 4.2;
		for (int up = -5; up <= 4; up++) {
			double wide = up >= -1 ? Math.sqrt(Math.max(0, size * size - up * up)) : size * 0.95 - (-1 - up) * 0.75;
			int fy = y + 8 + up;
			s.around(x, z, wide - 1.3, wide, (a, c, d) -> s.set(a, fy, c, colors[Math.floorMod((int) Math.floor((Math.atan2(c - z, a - x) + Math.PI) / Math.TAU * 8), 2)] + "_wool"));
		}
		s.set(x, y + 12, z, colors[0] + "_wool");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) {
			s.set(x + a, y - 1, z + c, "spruce_planks");
			if (a != 0 || c != 0) s.set(x + a, y, z + c, Math.abs(a) + Math.abs(c) == 2 ? "spruce_fence" : "spruce_trapdoor[half=top]");
			if (Math.abs(a) + Math.abs(c) == 2) for (int up = 1; up < 3; up++) s.set(x + a, y + up, z + c, "iron_chain[axis=y]");
		}
		s.set(x, y + 1, z, "campfire");
	}

	// The Moon

	/** Craters to hide in, a base to fight over, and jumps that never seem to end. */
	void moon() {
		int count = r < 30 ? 6 : r < 50 ? 13 : 30;
		double[][] craters = new double[count][];
		for (int i = 0; i < count; i++) {
			craters[i] = new double[] {0, 0, 0};
			for (int attempt = 0; attempt < 40; attempt++) {
				double size = 3.5 + s.random.nextDouble() * (i < count / 3 ? 5 : 2);
				int[] p = s.polar(s.random.nextDouble() * Math.TAU, 11 + Math.sqrt(s.random.nextDouble()) * (r - 12));
				if (s.toStart(p[0], p[1]) < size + 4) continue;
				boolean clear = true;
				for (int k = 0; k < i; k++) clear &= Math.hypot(craters[k][0] - p[0], craters[k][1] - p[1]) > (craters[k][2] + size) * 0.95;
				if (!clear) continue;
				craters[i] = new double[] {p[0], p[1], size};
				break;
			}
		}
		s.ground(r + 14, (x, z, d) -> {
			double h = (s.rough(x, z, 16, 1) + 0.3) * 2.4 * s.awayFromStarts(x, z, 3, 9) * Sketch.smooth(d, 9, 14);
			if (d > r + 1) return h + (d - r) * 0.5 + s.rough(x, z, 9, 60) * 4;
			for (double[] c : craters) {
				if (c[2] == 0) continue;
				double t = Math.hypot(x - c[0], z - c[1]) / c[2];
				if (t < 1) h = h * t - (1 - t * t) * Math.min(3, c[2] * 0.55) + Sketch.smooth(t, 0.6, 1) * 1.6;
				else if (t < 1.5) h += (1.5 - t) / 0.5 * 1.6;
			}
			return Math.max(-2, h);
		}, (x, y, z) -> {
			double n = s.noise(x, z, 6, 3);
			return y < -1 ? s.mostly("polished_andesite", 2, "tuff", "smooth_stone") : n > 0.45 ? "smooth_stone" : n < -0.4 ? s.mostly("andesite", 3, "tuff") : s.mostly("light_gray_concrete", 5, "smooth_stone", "clay");
		}, (x, y, z) -> s.mostly("andesite", 2, "stone", "tuff"));
		moonBase();
		// A lander, a rover and the flag everybody knows.
		boolean landed = false;
		for (int attempt = 0; attempt < 60 && !landed; attempt++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, r * 0.5);
			if (!s.free(p[0], p[1], 5)) continue;
			lander(p[0], s.floor(p[0], p[1]), p[1]);
			landed = true;
		}
		s.spread(520, 3, 12, r - 4, this::rover);
		s.spread(300, 2, 12, r - 2, (x, y, z) -> {
			for (int i = 0; i < 3; i++) s.set(x + (i == 0 ? 0 : i == 1 ? 1 : -1), y, z + (i == 2 ? 1 : 0), "iron_block");
			s.column(x, y + 1, y + 3, z, "lightning_rod");
			s.set(x, y + 4, z, "daylight_detector");
			s.light(x + 1, y + 2, z, 10);
		});
		s.spread(70, 1.6, 11, r, (x, y, z) -> s.rock(x, y, z, 1.2 + s.random.nextDouble(), (a, b, c) -> s.mostly("andesite", 2, "tuff", "smooth_stone")));
		s.sprinkle(0.02, 10, r, (x, y, z) -> s.set(x, y, z, s.pick("stone_button[face=floor]", "andesite_slab", "stone_button[face=floor]")));
		// Space: black, with stars in it, and home.
		double ex = 0, ey = 17, ez = -(r + 13);
		s.ring(r + 12.4, r + 14, (x, z, d) -> {
			for (int y = s.bottom; y < 30; y++) if (y > s.floor(x, z)) s.set(x, y, z, s.random.nextInt(70) == 0 ? s.pick("sea_lantern", "white_concrete", "ochre_froglight", "white_concrete") : "black_concrete");
		});
		for (int x = -9; x <= 9; x++) for (int y = -9; y <= 9; y++) for (int z = -9; z <= 9; z++) {
			double d = Math.sqrt(x * x + y * y + z * z);
			if (d > 8.4 || d < 6.8 || z < -2) continue;
			double land = s.noise(x * 1.1 + 40, y * 1.1 + z * 0.4, 5, 70);
			String color = Math.abs(y) > 7 ? "white_concrete" : land > 0.15 ? land > 0.5 ? "green_concrete" : "lime_concrete" : s.noise(x, y, 4, 71) > 0.5 ? "white_concrete" : "blue_concrete";
			s.set((int) ex + x, (int) ey + y, (int) ez + 4 + z, color);
		}
		s.glow(8, 4, 12);
	}

	/** Three glass domes joined by tunnels, with an open roof hatch to jump out of. */
	private void moonBase() {
		int size = r < 30 ? 5 : 7;
		dome(0, 0, size);
		int far = size + (r < 30 ? 5 : 7);
		if (r >= 34) for (int i = 0; i < 2; i++) {
			int x = i == 0 ? far + 3 : -far - 3;
			if (s.toStart(x, 0) < 8) continue;
			dome(x, 0, 4);
		}
		for (int side : new int[] {-1, 1}) for (int out = size - 1; out <= far; out++) for (int w = -2; w <= 2; w++) {
			int x = side * out;
			if (s.toStart(x, w) < 3) continue;
			for (int y = Math.min(-1, s.floor(x, w) - 1); y < 5; y++) s.clear(x, y, w);
			for (int y = s.bottom; y < 0; y++) s.set(x, y, w, y == -1 ? "smooth_quartz" : "andesite");
			s.floor(x, w, 0);
			boolean rib = out % 3 == 0;
			if (Math.abs(w) == 2) for (int y = 0; y < 2; y++) s.set(x, y, w, rib ? "white_concrete" : "light_blue_stained_glass");
			else s.set(x, 3, w, rib ? "white_concrete" : "light_blue_stained_glass");
			if (Math.abs(w) == 2) s.set(x, 2, w, rib ? "white_concrete" : "smooth_quartz");
			if (Math.abs(w) < 2 && out <= size + 0.5) for (int y = 0; y < 3; y++) s.clear(x, y, w);
		}
		// The middle: a reactor with consoles around it.
		s.column(0, 0, 3, 0, "sea_lantern");
		s.set(0, 4, 0, "beacon");
		for (int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			s.set(c[0], 0, c[1], "iron_block");
			s.set(c[0], 1, c[1], "iron_trapdoor[half=bottom]");
		}
		for (int[] c : new int[][] {{3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) {
			s.set(c[0], 0, c[1], "quartz_stairs[facing=" + facing(c[0], 0) + "]");
			s.set(c[0] + (int) Math.signum(c[0]), 0, c[1], "observer[facing=" + facing(-c[0], 0) + "]");
			s.set(c[0] + (int) Math.signum(c[0]), 1, c[1], "cyan_stained_glass");
		}
		s.take(0, 0, size + 2);
	}

	private void dome(int cx, int cz, int size) {
		s.around(cx, cz, -1, size + 0.4, (x, z, d) -> {
			s.open(x, z, 0);
			for (int y = s.bottom; y < 0; y++) s.set(x, y, z, y == -1 ? d > size - 1 ? "white_concrete" : (x + z & 1) == 0 ? "smooth_quartz" : "light_gray_concrete" : "andesite");
			s.floor(x, z, 0);
		});
		s.blob(cx, -0.5, cz, size + 0.4, size + 0.4, size + 0.4, 0, (x, y, z) -> {
			double d = Math.sqrt((x - cx) * (x - cx) + (y + 0.5) * (y + 0.5) + (z - cz) * (z - cz));
			if (y < 0 || d < size - 0.7) return null;
			// Ribs from the ground to the top, glass between, and doors to all sides.
			boolean door = y < 3 && (Math.abs(x - cx) <= 1 || Math.abs(z - cz) <= 1);
			if (door) return null;
			if (y > size - 1.5) return Math.max(Math.abs(x - cx), Math.abs(z - cz)) <= 1 ? null : "white_concrete";
			double a = Math.atan2(z - cz, x - cx) / Math.TAU * 8;
			return Math.abs(a - Math.round(a) + 0.5) < 0.08 || Math.abs(Math.abs(a - Math.floor(a)) - 0.5) < 0.09 || y == 3 ? "white_concrete" : "light_blue_stained_glass";
		}, true);
		s.take(cx, cz, size + 1);
	}

	private void lander(int x, int y, int z) {
		for (int[] c : new int[][] {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
			int foot = s.floor(x + c[0], z + c[1]);
			s.set(x + c[0], foot, z + c[1], "smooth_quartz_slab");
			s.line(x + c[0], foot + 0.6, z + c[1], x + c[0] * 0.4, y + 3, z + c[1] * 0.4, 0.5, "iron_bars");
		}
		s.box(x - 2, y + 3, z - 2, x + 2, y + 5, z + 2, (a, b, c) -> Math.abs(a - x) == 2 && Math.abs(c - z) == 2 ? null : b == y + 4 ? "gold_block" : "raw_gold_block");
		s.box(x - 1, y + 6, z - 1, x + 1, y + 8, z + 1, (a, b, c) -> b == y + 7 && c == z + 1 && a == x ? "black_stained_glass" : "white_concrete");
		s.set(x, y + 9, z, "lightning_rod");
		s.set(x + 1, y + 9, z, "smooth_quartz_slab");
		s.set(x, y + 2, z, "cauldron");
		for (int up = 0; up < 6; up++) s.set(x, y + up, z + 3, "ladder[facing=south]");
		for (int up = 0; up < 3; up++) s.set(x, y + up, z + 2, "iron_block");
		int fy = s.floor(x + 5, z + 3);
		s.column(x + 5, fy, fy + 4, z + 3, "iron_bars");
		for (int i = 1; i < 4; i++) for (int up = 0; up < 2; up++) s.set(x + 5 + i, fy + 3 + up, z + 3, up == 1 && i == 1 ? "blue_wool" : up == 0 ? "red_wool" : "white_wool");
		s.take(x, z, 5);
	}

	private void rover(int x, int y, int z) {
		Place p = new Place(x, y, z, s.random.nextInt(4));
		for (int side : new int[] {-2, 2}) for (int at : new int[] {-2, 0, 2}) p.set(side, 0, at, "polished_blackstone");
		p.box(-1, 1, -2, 1, 1, 2, "white_concrete");
		p.set(-1, 2, 1, "quartz_stairs[facing=south]");
		p.set(1, 2, 1, "quartz_stairs[facing=south]");
		p.set(0, 2, -2, "observer[facing=north]");
		p.set(-1, 2, -2, "iron_bars");
		p.set(-1, 3, -2, "daylight_detector");
		p.set(1, 2, -1, "gold_block");
	}

	// Giant's Room

	/** You're as big as a mouse, and the toys are as big as houses. */
	void giantsRoom() {
		s.ground(r + 14, (x, z, d) -> 0, (x, y, z) -> {
			// Floorboards, wide ones, and a rug with rings in the middle.
			double d = Math.hypot(x, z);
			if (d < r * 0.5) {
				int band = (int) (d / (r * 0.5) * 7);
				return new String[] {"yellow", "light_blue", "white", "red", "white", "light_blue", "blue"}[band] + "_wool";
			}
			int board = Math.floorDiv(x, 5);
			boolean seam = Math.floorMod(x, 5) == 0 || Math.floorMod(z + board * 11, 23) == 0;
			return seam ? "dark_oak_planks" : (board & 1) == 0 ? "oak_planks" : "spruce_planks";
		}, (x, y, z) -> "oak_planks");
		// The walls: wallpaper, a skirting board, a window and a door for someone enormous.
		int wall = r + 3;
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			int kind = side;
			p.box(-wall, 0, -wall, wall, 27, -wall, (x, y, z) -> {
				if (y < 3) return y == 2 ? "smooth_quartz" : "white_concrete";
				if (kind == 0 && Math.abs(x) <= 13 && y >= 8 && y <= 25) {
					boolean frame = Math.abs(x) >= 12 || Math.abs(x) == 0 || y == 8 || y == 25 || y == 17;
					return frame ? "white_concrete" : "light_blue_stained_glass";
				}
				if (kind == 2 && x >= -9 && x <= 9 && y <= 25) return Math.abs(x) == 9 || y == 25 ? "spruce_planks" : Math.abs(x) >= 2 && Math.abs(x) <= 6 && (y >= 6 && y <= 12 || y >= 15 && y <= 22) ? "stripped_dark_oak_log" : "dark_oak_planks";
				boolean star = Math.floorMod(x, 9) == 4 && Math.floorMod(y + (Math.floorDiv(x, 9) & 1) * 4, 8) == 5;
				return star ? "yellow_concrete" : Math.floorMod(x, 6) < 3 ? "light_blue_concrete" : "cyan_concrete";
			});
			if (kind == 0) for (int x : new int[] {-16, 16}) for (int w = -2; w <= 2; w++) p.box(x + w, 6, -wall + 1, x + w, 27, -wall + 1, Math.floorMod(w, 2) == 0 ? "red_wool" : "red_terracotta");
			if (kind == 2) p.box(6, 12, -wall + 1, 7, 13, -wall + 2, "gold_block");
		}
		teddy();
		bed();
		shelf();
		train();
		int cubes = r < 30 ? 5 : r < 50 ? 10 : 22;
		String[] colors = {"red", "yellow", "lime", "light_blue", "orange", "magenta"};
		for (int i = 0; i < cubes * 6 && cubes > 0; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, 10 + s.random.nextDouble() * (r - 14));
			if (!s.free(p[0], p[1], 3.5)) continue;
			cubes--;
			int size = 4;
			toyBlock(p[0], 0, p[1], size, colors[i % 6]);
			if (s.random.nextInt(3) == 0) toyBlock(p[0] + 1, size, p[1], size - 1, colors[(i + 2) % 6]);
			else if (s.random.nextInt(2) == 0) {
				// A domino leans on it: a way up.
				for (int k = 0; k < 4; k++) for (int w = 0; w < 2; w++) {
					s.set(p[0] - 2 - k - 1, 3 - k, p[1] + w, "white_concrete");
					s.set(p[0] - 2 - k - 1, 4 - k, p[1] + w, "smooth_quartz_slab");
				}
			}
			s.take(p[0], p[1], 3.6);
		}
		s.spread(95, 2, 10, r - 2, (x, y, z) -> {
			switch (s.random.nextInt(6)) {
				case 0 -> brick(x, y, z, colors[s.random.nextInt(6)]);
				case 1 -> pencil(x, y, z, s.pick("yellow", "red", "light_blue"));
				case 2 -> {
					String[] c = {s.pick("red", "blue", "lime"), "white"};
					s.blob(x, y + 2, z, 2.6, 2.6, 2.6, 0, (a, b, d) -> c[Math.floorMod((int) Math.floor((Math.atan2(d - z, a - x) + Math.PI) / Math.TAU * 6), 2)] + "_concrete", true);
				}
				case 3 -> coin(x, y, z);
				case 4 -> {
					// Building bricks nobody wants to step on.
					brick(x, y, z, colors[s.random.nextInt(6)]);
					brick(x + 1, y + 2, z, colors[s.random.nextInt(6)]);
				}
				default -> spinningTop(x, y, z);
			}
		});
		s.sprinkle(0.004, 10, r, (x, y, z) -> s.set(x, y, z, s.pick("white_carpet", "red_carpet", "lime_carpet")));
		s.glow(9, 8, 13);
	}

	/** Somebody's best friend, sitting in the middle of the rug. His lap and his head are both worth climbing. */
	private void teddy() {
		String fur = "brown_wool", light = "white_terracotta";
		double k = r < 30 ? 0.7 : 1;
		s.blob(0, 4.2 * k, -0.5, 4.6 * k, 5 * k, 3.8 * k, 0, (x, y, z) -> z > 2.2 * k && Math.hypot(x, y - 4 * k) < 2.8 * k ? light : fur, true);
		s.blob(0, 11.2 * k, 0, 3.9 * k, 3.6 * k, 3.6 * k, 0, (x, y, z) -> fur, true);
		for (int side : new int[] {-1, 1}) {
			s.blob(side * 3.2 * k, 14.2 * k, 0, 1.6 * k, 1.6 * k, 0.9 * k, 0, (x, y, z) -> z > 0 ? light : fur, true);
			s.blob(side * 3.4 * k, 1.2 * k, 4.6 * k, 1.9 * k, 1.8 * k, 3.4 * k, 0, (x, y, z) -> z > 6.8 * k ? light : fur, true);
			s.blob(side * 5 * k, 5.6 * k, 1.6 * k, 1.5 * k, 2.6 * k, 1.7 * k, 0, (x, y, z) -> fur, true);
			s.set((int) Math.round(side * 1.7 * k), (int) Math.round(12 * k), (int) Math.round(3.4 * k), "polished_blackstone");
		}
		s.blob(0, 10.4 * k, 3.2 * k, 1.7 * k, 1.3 * k, 1.3 * k, 0, (x, y, z) -> light, true);
		s.set(0, (int) Math.round(11 * k), (int) Math.round(4.5 * k), "black_concrete");
		// A bow tie.
		for (int x = -2; x <= 2; x++) if (x != 0) for (int y = 0; y < (Math.abs(x) == 2 ? 2 : 1); y++) s.set(x, (int) Math.round(7.4 * k) + y, (int) Math.round(3.6 * k), "red_wool");
		s.set(0, (int) Math.round(7.4 * k), (int) Math.round(3.6 * k), "gold_block");
		// Everything that's part of him is ground you can stand on.
		s.disc(9, (x, z, d) -> {
			for (int y = 17; y >= 0; y--) if (s.solid(x, y, z)) {
				s.floor(x, z, y + 1);
				return;
			}
		});
		s.heart = 5;
		s.take(0, 1, 7);
	}

	/** A bed as big as a house, with a cave underneath and a blanket that hangs down like a slope. */
	private void bed() {
		int z0 = (int) (r * 0.62), half = r < 30 ? 6 : 9;
		Place p = new Place(0, 0, 0, 1);
		if (s.toStart(p.atX(0, -z0 - 2), p.atZ(0, -z0 - 2)) < half - 1) p = new Place(0, 0, 0, 0);
		int end = -r - 1;
		for (int x = -half; x <= half; x++) for (int z = end; z <= -z0; z++) {
			if (s.toStart(p.atX(x, z), p.atZ(x, z)) < 3.5) continue;
			boolean leg = Math.abs(x) >= half - 1 && (z >= -z0 - 1 || z <= end + 1);
			if (leg) p.column(x, 0, 3, z, "spruce_log");
			p.set(x, 4, z, Math.abs(x) == half || z == -z0 ? "spruce_planks" : "white_wool");
			p.set(x, 5, z, z > end + 6 ? Math.floorMod(x + z, 6) < 3 ? "blue_wool" : "light_blue_wool" : "white_wool");
			if (z <= end + 4 && Math.abs(x) < half - 1) p.set(x, 6, z, "white_wool");
			if (z == end) p.column(x, 6, 12 - Math.abs(x) / 3, z, "spruce_planks");
		}
		// The blanket hangs over the foot end, all the way to the floor.
		for (int w = -3; w <= 3; w++) for (int step = 0; step < 6; step++) {
			int z = -z0 + 1 + step;
			if (s.toStart(p.atX(w, z), p.atZ(w, z)) < 2.5) continue;
			for (int y = Math.max(0, 4 - step); y <= 5 - step; y++) p.set(w, y, z, y == 5 - step ? Math.floorMod(w + z, 6) < 3 ? "blue_wool" : "light_blue_wool" : "blue_wool");
		}
		s.take(p.atX(0, -(int) (r * 0.8)), p.atZ(0, -(int) (r * 0.8)), half + 1);
	}

	/** Books for steps, all the way up to the top shelf. */
	private void shelf() {
		Place p = new Place(0, 0, 0, 3);
		int half = r < 30 ? 7 : 11, back = -r - 1, deep = 5;
		if (s.toStart(p.atX(0, back + 3), p.atZ(0, back + 3)) < 5) p = new Place(0, 0, 0, 2);
		String[] covers = {"red", "blue", "green", "yellow", "purple", "orange", "brown", "cyan"};
		for (int level = 0; level < 4; level++) {
			int y = level * 5;
			for (int x = -half; x <= half; x++) for (int z = back; z < back + deep; z++) {
				if (s.toStart(p.atX(x, z), p.atZ(x, z)) < 3.5) continue;
				p.set(x, y + 4, z, "birch_planks");
				if (z == back || Math.abs(x) == half) p.column(x, y, y + 3, z, "birch_planks");
			}
			int x = -half + 1;
			while (x < half - 1) {
				int thick = 1 + s.random.nextInt(2), high = 2 + s.random.nextInt(2);
				if (s.random.nextInt(4) > 0) {
					String cover = covers[s.random.nextInt(covers.length)];
					for (int w = 0; w < thick && x + w < half; w++) for (int z = back + 1; z < back + 4; z++) {
						if (s.toStart(p.atX(x + w, z), p.atZ(x + w, z)) < 3.5) continue;
						for (int up = 0; up < high; up++) p.set(x + w, y + up, z, up == 1 && z == back + 3 ? "yellow_concrete" : cover + "_concrete");
					}
				}
				x += thick;
			}
		}
		// A stack of books next to it that goes up like stairs.
		int px = half - 1;
		for (int i = 0; i < 9; i++) {
			String cover = covers[i % covers.length];
			for (int a = 0; a < 3; a++) for (int c = 0; c < 3; c++) {
				int x = px - i * 2 - a, z = back + deep + c;
				if (x < -half - 4 || s.toStart(p.atX(x, z), p.atZ(x, z)) < 3) continue;
				for (int y = 0; y <= i; y++) p.set(x, y, z, y == i ? cover + "_concrete" : c == 2 ? "white_concrete" : covers[y % covers.length] + "_concrete");
			}
		}
		s.take(p.atX(0, back + 4), p.atZ(0, back + 4), half * 0.8);
	}

	/** A wooden train on a track around the rug. */
	private void train() {
		double way = r * 0.5 + 3;
		s.ring(way - 1.6, way + 1.6, (x, z, d) -> {
			if (s.toStart(x, z) < 2.5) return;
			boolean rail = Math.abs(Math.abs(d - way) - 1) < 0.5, sleeper = beside(x, z, (int) (way * 1.6), 0) < 0.8;
			if (rail) s.set(x, 0, z, "light_gray_carpet");
			if (sleeper) s.set(x, -1, z, "stripped_oak_log");
		});
		String[] colors = {"red", "lime", "yellow", "blue"};
		double at = -Math.PI / 2 + 0.35;
		for (int car = 0; car < 4; car++) {
			double a = at - car * 7.5 / way;
			int cx = (int) Math.round(Math.cos(a) * way), cz = (int) Math.round(Math.sin(a) * way);
			if (s.toStart(cx, cz) < 5) continue;
			boolean alongX = Math.abs(Math.sin(a)) > Math.abs(Math.cos(a));
			Place p = new Place(cx, 0, cz, alongX ? 1 : 0);
			for (int z = -3; z <= 3; z++) for (int x = -1; x <= 1; x++) {
				p.set(x, 1, z, colors[car] + "_concrete");
				if (Math.abs(x) == 1 && Math.abs(z) == 2) p.set(x * 2, 0, z, "black_concrete");
				if (Math.abs(x) == 1 && Math.abs(z) == 2) p.set(x * 2, 1, z, "gray_concrete");
				if (car > 0 && (Math.abs(x) == 1 || Math.abs(z) == 3)) p.set(x, 2, z, colors[car] + "_concrete");
			}
			if (car == 0) {
				p.box(-1, 2, 0, 1, 3, 3, "red_concrete");
				p.box(-1, 2, -3, 1, 4, -1, (x, y, z) -> y == 3 && z == -2 && x != 0 ? "light_blue_stained_glass" : "blue_concrete");
				p.box(-1, 5, -4, 1, 5, 0, "yellow_concrete");
				p.column(0, 4, 5, 2, "black_concrete");
				p.set(0, 6, 2, "gray_concrete");
			} else if (car == 2) p.box(0, 2, -2, 0, 2, 2, s.pick("hay_block", "gold_block"));
			s.take(cx, cz, 4);
		}
	}

	private void toyBlock(int x, int y, int z, int size, String color) {
		int from = -size / 2, to = from + size - 1;
		for (int a = from; a <= to; a++) for (int b = 0; b < size; b++) for (int c = from; c <= to; c++) {
			int edges = (a == from || a == to ? 1 : 0) + (b == 0 || b == size - 1 ? 1 : 0) + (c == from || c == to ? 1 : 0);
			if (edges == 0) continue;
			String block = edges >= 2 ? "birch_planks" : color + "_concrete";
			s.set(x + a, y + b, z + c, block);
			s.floor(x + a, z + c, y + size);
		}
	}

	private void brick(int x, int y, int z, String color) {
		for (int a = -2; a <= 1; a++) for (int c = -1; c <= 0; c++) {
			for (int b = 0; b < 2; b++) s.set(x + a, y + b, z + c, color + "_concrete");
			s.set(x + a, y + 2, z + c, color + "_carpet");
		}
	}

	private void pencil(int x, int y, int z, String color) {
		boolean alongX = s.random.nextBoolean();
		for (int i = -5; i <= 5; i++) {
			int px = x + (alongX ? i : 0), pz = z + (alongX ? 0 : i);
			if (!s.empty(px, y, pz)) continue;
			s.set(px, y, pz, i == -5 ? "pink_concrete" : i == -4 ? "iron_block" : i == 5 ? "black_concrete" : i == 4 ? "birch_planks" : color + "_concrete");
			if (i > -4 && i < 4) s.set(px + (alongX ? 0 : 1), y, pz + (alongX ? 1 : 0), color + "_concrete");
		}
	}

	private void coin(int x, int y, int z) {
		s.around(x, z, -1, 2.5, (a, c, d) -> s.set(a, y, c, d > 1.8 ? "gold_block" : "raw_gold_block"));
		s.around(x + 1, z + 1, -1, 2.2, (a, c, d) -> s.set(a, y + 1, c, "waxed_copper_block"));
	}

	private void spinningTop(int x, int y, int z) {
		s.set(x, y, z, "iron_block");
		double[] wide = {1.2, 2.2, 2.8, 2.2, 1.2};
		String[] colors = {"yellow", "red", "white", "red", "yellow"};
		for (int i = 0; i < 5; i++) {
			int fy = y + 1 + i, k = i;
			s.around(x, z, -1, wide[i], (a, c, d) -> s.set(a, fy, c, colors[k] + "_concrete"));
		}
		s.column(x, y + 6, y + 7, z, "stripped_oak_log");
	}

	// Sunken City

	/** Half of the fight is under water. Everyone can breathe there, and swims like a fish. */
	void sunkenCity() {
		s.bottom = -11;
		int deep = -9;
		s.ground(r + 14, (x, z, d) -> deep + (s.rough(x, z, 12, 1) + 0.4) * 2 + Sketch.smooth(d, r - 4, r + 12) * 5, (x, y, z) -> {
			double n = s.noise(x, z, 5, 3);
			// Old streets show through the sand.
			if (Math.abs(Math.floorMod(x + 6, 12) - 6) < 2 && n > -0.2 || Math.abs(Math.floorMod(z + 6, 12) - 6) < 2 && n > 0.1) return s.mostly("prismarine_bricks", 2, "prismarine", "mossy_stone_bricks");
			return n > 0.4 ? "gravel" : n < -0.5 ? "clay" : "sand";
		}, (x, y, z) -> "sandstone");
		// The great dome in the middle, broken open, with light coming out.
		int size = r < 30 ? 7 : 9;
		s.disc(size + 2.5, (x, z, d) -> {
			for (int y = deep - 1; y <= deep; y++) s.set(x, y, z, d > size + 1.4 ? "dark_prismarine" : (x + z & 1) == 0 ? "prismarine_bricks" : "dark_prismarine");
			s.open(x, z, deep + 1);
			s.floor(x, z, deep + 1);
		});
		for (int i = 0; i < 12; i++) {
			int[] p = s.polar(Math.TAU * i / 12, size);
			s.column(p[0], deep + 1, deep + 7, p[1], "quartz_pillar");
			s.set(p[0], deep + 8, p[1], "chiseled_quartz_block");
		}
		s.ring(size - 0.7, size + 0.7, (x, z, d) -> s.set(x, deep + 9, z, "prismarine_bricks"));
		s.blob(0, deep + 9, 0, size + 0.4, size * 0.85, size + 0.4, 0, (x, y, z) -> {
			double d = Math.sqrt(Math.pow(x / (size + 0.4), 2) + Math.pow((y - deep - 9) / (size * 0.85), 2) + Math.pow(z / (size + 0.4), 2));
			if (y < deep + 9 || d < 1 - 1.25 / size) return null;
			if (s.noise(x * 1.3 + y, z * 1.3, 5, 9) > 0.28) return null;
			return Math.floorMod(y, 3) == 0 ? "waxed_oxidized_copper" : s.mostly("waxed_oxidized_cut_copper", 3, "waxed_weathered_cut_copper");
		}, true);
		s.set(0, deep + 1, 0, "gold_block");
		s.set(0, deep + 2, 0, "sea_lantern");
		s.set(0, deep + 3, 0, "conduit");
		for (int[] c : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
			s.set(c[0], deep + 1, c[1], "sea_lantern");
			s.set(c[0], deep + 2, c[1], "prismarine_brick_slab");
		}
		s.take(0, 0, size + 3);
		// Everyone starts on a roof that still sticks out.
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			tower(p[0], p[1], 3, 0, true);
			s.take(p[0], p[1], 4.5);
		}
		s.spread(92, 3.8, size + 4, r - 3, (x, y, z) -> {
			switch (s.random.nextInt(6)) {
				case 0, 1 -> tower(x, z, 3, s.random.nextInt(5) - 1, false);
				case 2 -> temple(x, y, z);
				case 3 -> statue(x, y, z);
				default -> tower(x, z, 2, -5 + s.random.nextInt(4), false);
			}
		});
		// Planks and wrecks to walk on between the roofs.
		int rafts = r * r / 90;
		for (int i = 0; i < rafts; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, size + 3 + s.random.nextDouble() * (r - size - 6));
			if (!s.empty(p[0], -1, p[1]) || !s.empty(p[0] + 2, -1, p[1] + 1)) continue;
			for (int a = -1; a <= 2; a++) for (int c = -1; c <= 1; c++) if (s.random.nextInt(7) > 0) s.add(p[0] + a, -1, p[1] + c, a == 0 ? "stripped_spruce_log[axis=z]" : "spruce_planks");
			if (s.random.nextInt(3) == 0) s.add(p[0], 0, p[1], "barrel");
		}
		s.spread(30, 1.2, size + 3, r + 1, (x, y, z) -> {
			String kind = s.pick("tube", "brain", "bubble", "fire", "horn");
			switch (s.random.nextInt(4)) {
				case 0 -> s.blob(x, y + 0.5, z, 1.6, 1.4, 1.6, 0.6, (a, b, c) -> kind + "_coral_block", false);
				case 1 -> {
					int high = 3 + s.random.nextInt(5);
					for (int up = 0; up < high; up++) s.set(x, y + up, z, up == high - 1 ? "kelp" : "kelp_plant");
				}
				case 2 -> {
					s.set(x, y, z, kind + "_coral_block");
					s.set(x, y + 1, z, kind + "_coral_fan[waterlogged=true]");
				}
				default -> s.rock(x, y, z, 1.5, (a, b, c) -> s.mostly("mossy_cobblestone", 1, "prismarine", "stone"));
			}
		});
		s.disc(r, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y < -4 && s.empty(x, y, z) && s.solid(x, y - 1, z)) {
				if (s.random.nextInt(4) == 0) s.set(x, y, z, "seagrass");
				else if (s.random.nextInt(40) == 0) s.set(x, y, z, "sea_pickle[pickles=" + (2 + s.random.nextInt(3)) + ",waterlogged=true]");
			}
		});
		// Water everywhere else, out to the horizon, with an old aqueduct.
		for (int i = 0; i < 9; i++) {
			double a = Math.PI * (1.15 + 0.7 * i / 8);
			int[] p = s.polar(a, r + 8);
			if (i < 8) for (int y = deep; y < 9; y++) s.around(p[0], p[1], -1, 1.6, waterproof(y));
		}
		s.ring(r + 7, r + 9.4, (x, z, d) -> {
			double a = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z, x))), 360);
			if (a > 200 && a < 330) for (int y = 8; y < 11; y++) if (y < 10 || d < r + 7.8 || d > r + 8.6) s.set(x, y, z, s.mostly("stone_bricks", 2, "mossy_stone_bricks"));
		});
		s.disc(r + 14, (x, z, d) -> {
			for (int y = s.bottom + 1; y < 0; y++) {
				String here = s.get(x, y, z);
				if (here == null) s.set(x, y, z, "water");
				else if (!Sketch.full(here)) wet(x, y, z, here);
			}
		});
		for (int x = -r; x <= r; x += 9) for (int z = -r; z <= r; z += 9) if (s.inside(x, z, 3)) {
			int y = s.floor(x, z) - 1;
			String ground = s.get(x, y, z);
			if (ground != null && (ground.equals("sand") || ground.equals("gravel") || ground.equals("clay") || ground.startsWith("prismarine"))) s.set(x, y, z, "sea_lantern");
		}
		s.glow(12, 9, 9);
	}

	private Sketch.Cell waterproof(int y) {
		return (x, z, d) -> s.set(x, y, z, s.mostly("stone_bricks", 2, "mossy_stone_bricks"));
	}

	/** Whatever can hold water under water, does. */
	private void wet(int x, int y, int z, String block) {
		String name = Sketch.name(block);
		if (name.endsWith("_slab") && !block.contains("double") || name.endsWith("_stairs") || name.endsWith("_fence") || name.endsWith("_wall") || name.endsWith("_bars") || name.endsWith("_pane") || name.endsWith("chain") || name.equals("conduit") || name.endsWith("ladder")) s.set(x, y, z, Sketch.with(block, "waterlogged", "true"));
		else if (name.equals("light")) s.set(x, y, z, "water");
	}

	/** What's left of a building. Its roof can be above the water or below it. */
	private void tower(int x, int z, int half, int roof, boolean start) {
		int from = s.floor(x, z) - 1;
		String wall = s.pick("prismarine_bricks", "stone_bricks", "prismarine_bricks"), corner = wall.equals("stone_bricks") ? "chiseled_stone_bricks" : "dark_prismarine";
		for (int a = -half; a <= half; a++) for (int c = -half; c <= half; c++) {
			boolean ea = Math.abs(a) == half, ec = Math.abs(c) == half;
			for (int y = from; y < roof; y++) {
				boolean floor = Math.floorMod(roof - 1 - y, 4) == 0;
				boolean window = !floor && (Math.abs(a) <= 1 && ec || Math.abs(c) <= 1 && ea) && Math.floorMod(roof - 1 - y, 4) != 3;
				if (ea && ec) s.set(x + a, y, z + c, corner);
				else if (ea || ec) {
					if (!window) s.set(x + a, y, z + c, s.random.nextInt(9) == 0 ? "prismarine" : wall);
					else s.clear(x + a, y, z + c);
				} else if (floor && (y == roof - 1 || !(a == half - 1 && c == half - 1)) && (start || y != roof - 1 || s.random.nextInt(9) > 0)) s.set(x + a, y, z + c, y == roof - 1 ? s.mostly("dark_prismarine", 3, "prismarine_bricks") : "prismarine_bricks");
				else s.clear(x + a, y, z + c);
			}
			for (int y = roof; y < roof + 4; y++) s.clear(x + a, y, z + c);
			s.floor(x + a, z + c, roof);
			if ((ea || ec) && (a + c & 1) == 0 && !(start && Math.abs(a) + Math.abs(c) < half + 1)) s.set(x + a, roof, z + c, ea && ec ? "prismarine_wall" : "prismarine_brick_slab");
		}
		// A lamp inside, and a ladder out of the water.
		s.set(x, roof - 2, z, "sea_lantern");
		for (int y = Math.max(from + 1, -6); y < roof; y++) {
			s.set(x + half, y, z, wall);
			s.set(x + half + 1, y, z, "ladder[facing=east]");
		}
		if (roof > 0) for (int[] c : new int[][] {{half, half}, {-half, -half}}) {
			s.set(x + c[0], roof, z + c[1], "prismarine_wall");
			s.set(x + c[0], roof + 1, z + c[1], "lantern");
		}
	}

	private void temple(int x, int y, int z) {
		s.box(x - 3, y - 1, z - 4, x + 3, y, z + 4, (a, b, c) -> b == y && (Math.abs(a - x) == 3 || Math.abs(c - z) == 4) ? "prismarine_brick_slab" : "prismarine_bricks");
		for (int a : new int[] {-2, 2}) for (int c = -3; c <= 3; c += 3) s.column(x + a, y + 1, y + 4, z + c, "quartz_pillar");
		s.box(x - 3, y + 5, z - 4, x + 3, y + 5, z + 4, "smooth_quartz");
		for (int row = 0; row < 3; row++) for (int c = -4; c <= 4; c++) {
			s.set(x - 3 + row, y + 6 + row, z + c, "dark_prismarine_stairs[facing=east]");
			s.set(x + 3 - row, y + 6 + row, z + c, "dark_prismarine_stairs[facing=west]");
		}
		for (int c = -4; c <= 4; c++) s.set(x, y + 9, z + c, "dark_prismarine_slab");
		s.set(x, y + 1, z, "sea_lantern");
		s.set(x, y + 2, z, "gold_block");
	}

	/** An old king with a trident, up to his chest in sand. */
	private void statue(int x, int y, int z) {
		s.box(x - 2, y - 1, z - 2, x + 2, y, z + 2, "stone_bricks");
		s.box(x - 1, y + 1, z, x + 1, y + 6, z + 1, (a, b, c) -> b < y + 4 && a == x ? null : s.mostly("smooth_quartz", 3, "calcite", "diorite"));
		s.box(x - 1, y + 7, z - 1, x + 1, y + 9, z + 1, (a, b, c) -> s.mostly("smooth_quartz", 3, "calcite"));
		s.box(x - 1, y + 10, z - 1, x + 1, y + 10, z + 1, (a, b, c) -> a == x && c == z ? null : (a + c - x - z & 1) == 0 ? "gold_block" : null);
		for (int side : new int[] {-1, 1}) s.box(x + side * 2, y + 4, z, x + side * 2, y + 6, z, "smooth_quartz");
		s.box(x + 3, y + 5, z - 1, x + 3, y + 5, z, "smooth_quartz");
		s.column(x + 3, y + 1, y + 10, z - 2, "waxed_oxidized_copper");
		for (int a = 2; a <= 4; a++) s.set(x + a, y + 9, z - 2, "waxed_oxidized_copper");
		for (int a : new int[] {2, 4}) s.set(x + a, y + 10, z - 2, "waxed_oxidized_copper");
	}
}
