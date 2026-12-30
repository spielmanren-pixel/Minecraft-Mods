package dev.matchpoint;

/** Golden dunes around a pyramid you can walk through, with an oasis, a bazaar and what's left of a temple. */
final class DesertMap extends Craft {
	private final int base, steps;
	private final double[] oasis;

	DesertMap(Sketch s) {
		super(s);
		base = r < 30 ? 8 : r < 50 ? 12 : 16;
		steps = r < 30 ? 6 : r < 50 ? 9 : 12;
		double a = Math.PI / s.players;
		// Off to one side, between two starts.
		oasis = new double[] {Math.cos(a) * r * 0.63, Math.sin(a) * r * 0.63, r < 30 ? 3.2 : r < 50 ? 5.4 : 8};
		deep = 16;
	}

	private String stone(int x, int y, int z) {
		return mix(x, y, z, "smooth_sandstone", "sandstone", "cut_sandstone", "smooth_sandstone", "sandstone", "cut_sandstone");
	}

	void draw() {
		views(3);
		land((x, z, d) -> {
			// The wind blows from one side: long backs, steep lee sides.
			double wave = Math.sin((x * 0.8 + z * 0.45) / 5.2 + s.noise(x, z, 14, 141) * 2.6), body = s.rough(x, z, 13, 142);
			double dune = Math.max(0, (wave > 0 ? wave : wave * 0.4) * 1.5 + body * 3.4) * calm(x, z, 3.5, 10) * Sketch.smooth(Math.max(Math.abs(x), Math.abs(z)), base + 2, base + 8);
			double far = Math.hypot(x - oasis[0], z - oasis[1]);
			dune *= Sketch.smooth(far, oasis[2] + 2.5, oasis[2] + 7);
			return dune + ridge(x, z, d, 9);
		}, (x, y, z, steep) -> {
			double far = Math.hypot(x - oasis[0], z - oasis[1]) + s.noise(x, z, 4, 143) * 1.6;
			if (far < oasis[2] + 3.4) return "grass_block";
			if (far < oasis[2] + 4.6) return "coarse_dirt";
			return steep > 1.9 ? "smooth_sandstone" : s.noise(x, z, 8, 144) > 0.6 ? "smooth_sandstone" : "sand";
		}, (x, y, z) -> y > -7 ? "sandstone" : mix(x, y, z, "sandstone", "granite", "sandstone", "terracotta", "packed_mud"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			trail(new double[][] {{p[0], p[1]}, {p[0] * 0.6, p[1] * 0.6}, {p[0] / Math.hypot(p[0], p[1]) * (base + 1), p[1] / Math.hypot(p[0], p[1]) * (base + 1)}}, 1.6, "smooth_sandstone", "cut_sandstone", "sand", "smooth_sandstone");
		}
		avenue();
		pond(oasis[0], oasis[1], oasis[2], oasis[2] * 0.8, 0, new String[] {"sand", "clay", "gravel"}, new String[] {"grass_block", "grass_block", "sand", "moss_block"});
		pyramid();
		oasis();
		if (r > 30) sphinx();
		temple();
		bazaar();
		wild();
		s.glow(10, 5, 9);
	}

	/** Stairs up on all four sides, a cross of halls through the bottom, and a tomb full of gold in the middle. */
	private void pyramid() {
		for (int y = 0; y < steps; y++) {
			int half = base - y, fy = y;
			s.box(-half, y, -half, half, y, half, (x, b, z) -> {
				int far = Math.max(Math.abs(x), Math.abs(z));
				if (far < half - 2) return fy < 6 ? "sandstone" : null;
				double worn = s.cloud(x, b, z, 4, 145);
				// The smooth skin is still there near the top.
				if (far == half) return worn > 0.42 ? stairs("sandstone", facing(-x * (Math.abs(x) == half ? 1 : 0), Math.abs(x) == half ? 0 : -z)) : fy > steps * 0.66 ? "smooth_quartz" : fy == steps * 2 / 3 ? "chiseled_sandstone" : stone(x, b, z);
				return "sandstone";
			});
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) s.floor(x, z, y + 1);
		}
		int top = base - steps;
		// The platform on top.
		s.box(-top, steps - 1, -top, top, steps - 1, top, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == top ? "smooth_quartz" : (x + z & 1) == 0 ? "gold_block" : "smooth_sandstone");
		for (int a : new int[] {-top, top}) for (int c : new int[] {-top, top}) {
			s.set(a, steps, c, "chiseled_sandstone");
			s.column(a, steps + 1, steps + 2, c, "cut_sandstone");
			s.set(a, steps + 3, c, "gold_block");
		}
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			// A flight of steps, with a wall on both sides that gets lower with it.
			for (int y = 0; y < steps; y++) for (int w = -2; w <= 2; w++) {
				int out = base + 1 - y;
				if (Math.abs(w) == 2) {
					for (int b = Math.max(0, y - 1); b <= y; b++) p.set(w, b, out, "smooth_sandstone");
					p.set(w, y + 1, out, "smooth_sandstone_slab");
					continue;
				}
				p.set(w, y, out, stairs(w == 0 ? "red_sandstone" : "smooth_sandstone", "north"));
				for (int b = 0; b < y; b++) p.set(w, b, out, "sandstone");
				for (int b = y + 1; b < y + 4; b++) p.clear(w, b, out);
			}
			for (int a : new int[] {-3, 3}) {
				p.set(a, 0, base + 2, "chiseled_sandstone");
				p.set(a, 1, base + 2, "sandstone_wall");
				p.set(a, 2, base + 2, "campfire");
			}
			// Halls beside the stairs, with paintings on the walls.
			for (int z = -1; z <= base + 1; z++) for (int x = 4; x <= 6; x++) {
				if (base - z < 0 && z <= base) continue;
				for (int y = 0; y < 4; y++) {
					if (y == 3 && x != 5) continue;
					if (base - y < z && z <= base) continue;
					p.clear(x, y, z);
				}
				if (z <= base) p.set(x, -1, z, x == 5 ? "cut_red_sandstone" : "smooth_sandstone");
				if (z % 3 == 1 && x == 5 && z < base - 3) p.set(x, 3, z, "lantern[hanging=true]");
				if (z < base - 3 && z > 0 && x != 5) {
					int wall = x == 4 ? 3 : 7;
					if (!p.empty(wall, 1, z)) p.set(wall, 1, z, z % 2 == 0 ? "chiseled_sandstone" : s.pick("blue_glazed_terracotta", "orange_terracotta", "cyan_terracotta", "yellow_terracotta"));
				}
			}
			p.set(4, 3, base - 2, under("smooth_sandstone", "west"));
		}
		tomb();
		s.take(0, 0, base * 1.42);
		s.heart = steps;
	}

	private void tomb() {
		int w = r < 30 ? 4 : 6, high = r < 30 ? 3 : 5;
		s.box(-w, -1, -w, w, high, w, (x, y, z) -> {
			if (y == -1) return Math.max(Math.abs(x), Math.abs(z)) == w - 1 ? "blue_terracotta" : (x + z) % 2 == 0 ? "smooth_sandstone" : "cut_sandstone";
			if (y == high) return Math.max(Math.abs(x), Math.abs(z)) < 3 ? "blue_concrete" : "cut_sandstone";
			return "";
		});
		for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) for (int y = 0; y < high; y++) s.clear(x, y, z);
		int c = w - 2;
		for (int a : new int[] {-c, c}) for (int b : new int[] {-c, c}) {
			s.column(a, 0, high - 1, b, "quartz_pillar");
			s.set(a, 0, b, "chiseled_sandstone");
			s.set(a, high - 1, b, "gold_block");
			s.set(a + Integer.signum(-a), high - 1, b, "lantern[hanging=true]");
		}
		// The sarcophagus.
		s.box(-1, 0, -2, 1, 0, 2, (x, y, z) -> x == 0 ? "gold_block" : stairs("smooth_quartz", x > 0 ? "west" : "east"));
		s.box(-0, 1, -2, 0, 1, 2, (x, y, z) -> z == -2 ? "chiseled_quartz_block" : z % 2 == 0 ? "lapis_block" : "gold_block");
		for (int i = 0; i < (r < 30 ? 5 : 11); i++) {
			int x = (s.random.nextBoolean() ? 1 : -1) * (w - s.random.nextInt(2)), z = s.random.nextInt(w * 2 + 1) - w;
			if (Math.abs(z) > 2 && Math.abs(z) < 8 && s.empty(x, 0, z) && !(Math.abs(z) >= 4 && Math.abs(z) <= 6)) s.set(x, 0, z, s.pick("raw_gold_block", "decorated_pot", "gold_block", "chest[facing=south]", "candle[candles=3,lit=true]"));
		}
		s.light(0, 3, 0, 13);
	}

	private void oasis() {
		int ox = (int) Math.round(oasis[0]), oz = (int) Math.round(oasis[1]);
		int palms = r < 30 ? 4 : r < 50 ? 8 : 13;
		for (int i = 0, made = 0; i < 80 && made < palms; i++) {
			double a = s.random.nextDouble() * Math.TAU, d = oasis[2] + between(0.8, 3.2);
			int x = (int) Math.round(ox + Math.cos(a) * d), z = (int) Math.round(oz + Math.sin(a) * d);
			boolean near = s.toStart(x, z) < 4 || s.toLane(x, z) < 0.6;
			for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) near |= "stripped_jungle_wood".equals(s.get(x + b, 1, z + c)) || "jungle_wood".equals(s.get(x + b, 0, z + c));
			if (near || !s.solid(x, s.floor(x, z) - 1, z)) continue;
			palmTree(x, s.floor(x, z), z, between(6, 10));
			made++;
		}
		s.around(ox, oz, -1, oasis[2] + 4, (x, z, d) -> {
			int y = s.floor(x, z);
			if (!s.empty(x, y, z)) return;
			String ground = String.valueOf(s.get(x, y - 1, z));
			if (ground.equals("water")) {
				if (chance(0.12)) s.set(x, y, z, "lily_pad");
				return;
			}
			boolean wet = false;
			for (int[] side : SIDES) wet |= "water".equals(s.get(x + side[0], y - 1, z + side[1]));
			if (wet && chance(0.35)) s.column(x, y, y + 1 + s.random.nextInt(2), z, "sugar_cane");
			else if (ground.equals("grass_block") && chance(0.55)) s.set(x, y, z, s.pick("short_grass", "short_grass", "fern", "blue_orchid", "poppy", "bush"));
		});
		// A tent by the water.
		for (int i = 0; i < 60; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			int x = (int) Math.round(ox + Math.cos(a) * (oasis[2] + 5)), z = (int) Math.round(oz + Math.sin(a) * (oasis[2] + 5));
			if (!s.free(x, z, 2.6) || s.floor(x, z) > 1 || Math.hypot(x, z) > r - 2) continue;
			tent(x, s.floor(x, z), z, "red", "white");
			s.take(x, z, 3.4);
			break;
		}
	}

	/** A round tent with stripes, open in front. */
	private void tent(int x, int y, int z, String one, String two) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.box(-2, -1, -2, 2, -1, 2, (a, b, c) -> Math.max(Math.abs(a), Math.abs(c)) == 2 ? one + "_terracotta" : "orange_terracotta");
		p.open(-3, 0, -3, 3, 5, 3);
		for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
			boolean rim = Math.max(Math.abs(a), Math.abs(c)) == 2;
			String cloth = ((Math.abs(a) == 2 ? c : a) & 1) == 0 ? one + "_wool" : two + "_wool";
			if (rim && !(c == 2 && Math.abs(a) < 2)) p.column(a, 0, 1, c, cloth);
			if (rim) p.set(a, 2, c, cloth);
			else if (Math.abs(a) + Math.abs(c) > 0) p.set(a, 3, c, cloth);
		}
		p.set(0, 4, 0, one + "_wool");
		p.set(0, 3, 0, "stripped_acacia_log");
		p.set(0, 2, 0, "lantern[hanging=true]");
		p.set(0, 5, 0, "acacia_fence");
		p.set(-1, 0, -1, "chest[facing=south]");
		p.set(1, 0, -1, one + "_bed[facing=north,part=head]");
		p.set(1, 0, 0, one + "_bed[facing=north,part=foot]");
	}

	/** Columns with painted heads, statues of cats, and a gate that still stands. */
	private void temple() {
		int want = r < 30 ? 1 : 2;
		for (int i = 0, made = 0; i < 900 && made < want; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(base + 8, r - 5));
			if (!s.free(at[0], at[1], r < 30 ? 4 : 6) || s.toStart(at[0], at[1]) < (r < 30 ? 8 : 11)) continue;
			Place p = new Place(at[0], 0, at[1], lookIn(at[0], at[1]));
			int w = r < 30 ? 3 : 5, l = r < 30 ? 3 : 4;
			for (int x = -w - 1; x <= w + 1; x++) for (int z = -l - 1; z <= l + 1; z++) {
				int fx = p.atX(x, z), fz = p.atZ(x, z);
				s.open(fx, fz, 0);
				s.set(fx, -1, fz, mix(fx, 0, fz, "cut_sandstone", "smooth_sandstone", "sand", "smooth_sandstone"));
				s.floor(fx, fz, 0);
			}
			int tall = r < 30 ? 5 : 7;
			for (int x = -w; x <= w; x += w) for (int z = -l; z <= l; z += l) {
				boolean whole = z == -l || chance(0.45);
				if (x == 0 && z != -l) continue;
				int up = whole ? tall : 1 + s.random.nextInt(4);
				for (int y = 0; y < up; y++) p.set(x, y, z, y == 0 ? "chiseled_sandstone" : y == up - 1 && whole ? "blue_terracotta" : y == up - 2 && whole ? "orange_terracotta" : "cut_sandstone");
				if (whole) for (int[] side : SIDES) p.set(x + side[0], up, z + side[1], "smooth_sandstone_slab");
				if (whole) p.set(x, up, z, "smooth_sandstone");
			}
			for (int x = -w - 1; x <= w + 1; x++) {
				p.set(x, tall + 1, -l, x % 3 == 0 ? "blue_terracotta" : "smooth_sandstone");
				p.set(x, tall + 2, -l, "smooth_sandstone_slab");
				p.set(x, tall, -l, "smooth_sandstone");
				if (Math.abs(x) == 1 || Math.abs(x) > 1 && Math.abs(x) < w) for (int y = 0; y < tall; y++) if (y < tall - 1 - s.random.nextInt(2)) p.set(x, y, -l, y == 3 ? "chiseled_sandstone" : mix(p.atX(x, -l), y, p.atZ(x, -l), "sandstone", "smooth_sandstone", "cut_sandstone"));
			}
			// The sun over the gate.
			p.set(0, tall + 1, -l + 1, "gold_block");
			for (int side : new int[] {-1, 1}) {
				cat(p, side * 2, l - 1);
				p.set(side, tall + 1, -l + 1, "lapis_block");
			}
			s.take(at[0], at[1], r < 30 ? 5 : 7);
			made++;
		}
	}

	private void cat(Place p, int x, int z) {
		p.set(x, 0, z, "polished_blackstone");
		p.set(x, 0, z - 1, "polished_blackstone");
		p.set(x, 1, z, "polished_blackstone");
		p.set(x, 1, z - 1, "polished_blackstone_stairs[facing=south]");
		p.set(x, 2, z, "chiseled_polished_blackstone");
		p.set(x, 3, z, "polished_blackstone_button[face=floor]");
		p.set(x, 0, z + 1, "polished_blackstone_slab");
	}

	/** Stalls under striped cloth, pots, carpets and houses of mud. */
	private void bazaar() {
		int want = r < 30 ? 3 : r < 50 ? 7 : 13;
		String[] cloths = {"red", "yellow", "light_blue", "orange", "magenta", "lime"};
		for (int i = 0, made = 0; i < 1800 && made < want; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(base + 6, r - 3));
			boolean house = made % 3 == 2 && r > 30;
			double size = house ? 4.2 : 2.6;
			int y = s.floor(at[0], at[1]);
			if (!s.free(at[0], at[1], size) || y > 1) continue;
			if (house) home(at[0], y, at[1]);
			else if (made % 4 == 3) tent(at[0], y, at[1], cloths[made % 6], "white");
			else stall(at[0], y, at[1], cloths[made % 6]);
			s.take(at[0], at[1], size + 0.4);
			made++;
		}
	}

	private void stall(int x, int y, int z, String cloth) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.open(-2, 0, -2, 2, 4, 2);
		p.box(-2, -1, -1, 2, -1, 1, "packed_mud");
		for (int a : new int[] {-2, 2}) {
			p.column(a, 0, 2, 1, "acacia_fence");
			p.column(a, 0, 3, -1, "acacia_fence");
		}
		for (int a = -2; a <= 2; a++) {
			String wool = (a & 1) == 0 ? cloth + "_wool" : "white_wool";
			p.set(a, 3, 1, wool);
			p.set(a, 3, 2, (a & 1) == 0 ? cloth + "_carpet" : "white_carpet");
			p.clear(a, 3, 2);
			p.set(a, 2, 2, wool);
			p.set(a, 4, 0, wool);
			p.set(a, 4, -1, wool);
			if (Math.abs(a) < 2) p.set(a, 0, 1, a == 0 ? "smooth_sandstone_slab[type=top]" : "barrel[facing=up]");
		}
		p.set(-1, 1, 1, "potted_cactus");
		p.set(1, 1, 1, "decorated_pot");
		p.set(0, 3, 0, "lantern[hanging=true]");
		p.set(-1, 0, -1, s.pick("melon", "pumpkin", "hay_block", "brown_wool"));
		p.set(1, 0, -1, s.pick(cloth + "_wool", "decorated_pot", "barrel[facing=up]"));
		p.set(2, 0, 2, "decorated_pot");
	}

	/** A small house of mud with a flat roof, a ladder up, and beams that stick out. */
	private void home(int x, int y, int z) {
		Place p = new Place(x, y, z, lookIn(x, z));
		p.open(-3, 0, -3, 3, 8, 4);
		p.box(-3, -2, -3, 3, -1, 3, (a, b, c) -> b == -1 ? "packed_mud" : "sandstone");
		p.box(-3, 0, -3, 3, 4, 3, (a, b, c) -> {
			boolean ex = Math.abs(a) == 3, ez = Math.abs(c) == 3;
			if (b == 4) return ex || ez ? "mud_bricks" : "smooth_sandstone";
			if (!ex && !ez) return null;
			if (b == 2 && (ex ? c == 0 : Math.abs(a) == 2 && c == 3 || a == 0 && c == -3)) return "orange_stained_glass_pane";
			return b == 0 ? mix(p.atX(a, c), b, p.atZ(a, c), "mud_bricks", "packed_mud", "mud_bricks") : mix(p.atX(a, c), b, p.atZ(a, c), "packed_mud", "smooth_sandstone", "packed_mud", "white_terracotta");
		});
		for (int a = -3; a <= 3; a++) for (int c = -3; c <= 3; c++) if (Math.max(Math.abs(a), Math.abs(c)) == 3 && (a + c) % 2 == 0) p.set(a, 5, c, "mud_brick_slab");
		for (int a = -2; a <= 2; a += 2) p.set(a, 3, 4, "stripped_acacia_log[axis=z]");
		p.open(0, 0, 3, 0, 1, 3);
		p.open(-1, 0, -3, -1, 1, -3);
		p.set(0, 2, 4, "orange_wall_banner[facing=south]");
		p.set(1, 2, 4, "lantern[hanging=true]");
		p.set(1, 3, 4, "stripped_acacia_log[axis=z]");
		for (int b = 0; b < 5; b++) p.set(-2, b, -2, "ladder[facing=south]");
		p.clear(-2, 4, -2);
		p.set(-2, 4, -2, "ladder[facing=south]");
		for (int b = 0; b < 4; b++) p.set(-2, b, -3, "mud_bricks");
		p.set(2, 0, -2, "barrel[facing=up]");
		p.set(2, 0, 2, "decorated_pot");
		p.set(0, 0, 0, "orange_carpet");
		p.set(1, 0, 0, "red_carpet");
		p.set(0, 3, 0, "lantern[hanging=true]");
		// Shade on the roof.
		for (int a : new int[] {0, 2}) for (int c : new int[] {0, 2}) p.column(a, 5, 6, c, "acacia_fence");
		for (int a = 0; a <= 2; a++) for (int c = 0; c <= 2; c++) p.set(a, 7, c, (a + c & 1) == 0 ? "red_wool" : "yellow_wool");
		p.set(1, 5, 1, "yellow_carpet");
	}

	private void wild() {
		s.spread(r < 30 ? 60 : 76, 1.4, base + 4, r - 1, (x, y, z) -> {
			switch (s.random.nextInt(7)) {
				case 0, 1 -> {
					int tall = 2 + s.random.nextInt(2);
					boolean room = true;
					for (int[] side : SIDES) for (int up = 0; up < tall; up++) room &= s.empty(x + side[0], y + up, z + side[1]);
					if (!room || !"sand".equals(s.get(x, y - 1, z))) return;
					s.column(x, y, y + tall - 1, z, "cactus");
					if (chance(0.4)) s.set(x, y + tall, z, "cactus_flower");
				}
				case 2 -> boulder(x, y, z, between(1.4, 2.2), between(1.1, 1.7), this::stone);
				case 3 -> bones(x, y, z);
				case 4 -> goods(x, y, z, 4, "decorated_pot", "barrel[facing=up]", "decorated_pot", "hay_block");
				case 5 -> palmTree(x, y, z, between(6, 9));
				default -> pillar(x, y, z);
			}
		});
		for (int i = 0; i < r; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3, r + 9));
			int y = s.floor(p[0], p[1]);
			if (y > 13 || !s.free(p[0], p[1], 2)) continue;
			if (chance(0.4)) boulder(p[0], y, p[1], between(1.6, 3), between(1.4, 2.6), this::stone);
			else if (chance(0.4)) palmTree(p[0], y, p[1], between(5, 8));
			else if (s.empty(p[0], y, p[1])) s.column(p[0], y, y + 2, p[1], "cactus");
			s.take(p[0], p[1], 2.4);
		}
		s.sprinkle(0.03, base + 3, r + 11, (x, y, z) -> {
			if (s.toStart(x, z) > 2 && String.valueOf(s.get(x, y - 1, z)).contains("sand")) s.set(x, y, z, s.pick("dead_bush", "short_dry_grass", "tall_dry_grass", "short_dry_grass"));
		});
	}

	private int skeletons;

	/** Something big died here, once. */
	private void bones(int x, int y, int z) {
		if (s.toStart(x, z) < 11 || skeletons++ > r / 30) {
			boulder(x, y, z, 1.6, 1.2, this::stone);
			return;
		}
		Place p = new Place(x, y, z, s.random.nextInt(4));
		for (int c = -5; c <= 4; c++) {
			double t = (c + 5) / 9.0;
			p.set(0, c > 1 ? 1 : 2, c, "bone_block[axis=z]");
			if (c % 2 != 0 || c > 2) continue;
			int wide = t < 0.3 ? 1 : 2;
			for (int side : new int[] {-1, 1}) {
				p.set(side, c > 1 ? 1 : 2, c, "bone_block[axis=x]");
				p.set(side * (wide + 1), 1, c, "bone_block");
				p.set(side * (wide + 1), 0, c, "bone_block");
				if (wide == 2) p.set(side * 2, 2, c, "bone_block[axis=x]");
			}
		}
		for (int a = -1; a <= 1; a++) for (int c = -8; c <= -6; c++) for (int b = 0; b <= 2; b++) {
			if (b == 2 && c == -8) continue;
			p.set(a, b, c, b == 1 && c == -8 && a != 0 ? "black_concrete" : b == 0 && c == -8 ? "bone_block" : "bone_block[axis=z]");
		}
		s.take(x, z, 5);
	}

	/** Two rows of small obelisks and cats on both sides of every road to the pyramid. */
	private void avenue() {
		for (int i = 0; i < s.players; i++) {
			int[] from = s.start(i);
			double away = Math.hypot(from[0], from[1]), dx = from[0] / away, dz = from[1] / away;
			int n = 0;
			for (double d = base + 4.5; d < away - 4; d += 4.5, n++) for (int side : new int[] {-1, 1}) {
				int x = (int) Math.round(dx * d - dz * side * 4), z = (int) Math.round(dz * d + dx * side * 4), y = s.floor(x, z);
				if (Math.hypot(x - oasis[0], z - oasis[1]) < oasis[2] + 2 || s.toStart(x, z) < 3 || y > 2 || Math.max(Math.abs(x), Math.abs(z)) < base + 2) continue;
				s.set(x, y - 1, z, "cut_sandstone");
				s.clear(x, y, z);
				if (n % 2 == 0) {
					s.set(x, y, z, "chiseled_sandstone");
					s.column(x, y + 1, y + 3, z, "cut_sandstone");
					s.set(x, y + 4, z, "blue_terracotta");
					s.set(x, y + 5, z, "gold_block");
				} else {
					Place p = new Place(x, y, z, lookIn((int) (-dz * side * 99), (int) (dx * side * 99)));
					p.set(0, 0, 0, "smooth_sandstone");
					p.set(0, 1, 0, "chiseled_sandstone");
					cat(new Place(x, y, z, p.turn), 0, 0);
				}
				s.take(x, z, 1.6);
			}
		}
	}

	/** A lion with the head of a king, looking at the pyramid. */
	private void sphinx() {
		for (int i = 0; i < 1500; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(base + 9, r - 6));
			if (!s.free(at[0], at[1], 6) || s.toStart(at[0], at[1]) < 13) continue;
			Place p = new Place(at[0], 0, at[1], lookIn(at[0], at[1]));
			for (int x = -5; x <= 5; x++) for (int z = -8; z <= 9; z++) {
				int fx = p.atX(x, z), fz = p.atZ(x, z);
				if (Math.hypot(fx, fz) > r + 1) continue;
				s.open(fx, fz, 0);
				s.set(fx, -1, fz, Math.max(Math.abs(x) - 4, z > 8 ? 1 : z < -7 ? 1 : 0) > 0 ? "sand" : mix(fx, 0, fz, "cut_sandstone", "smooth_sandstone", "sand"));
				s.floor(fx, fz, 0);
			}
			Block rock = (x, y, z) -> stone(p.atX(x, z), y, p.atZ(x, z));
			// Body, legs and paws.
			p.box(-3, 0, -7, 3, 4, 2, (x, y, z) -> {
				double d = Math.pow(x / 3.4, 2) + Math.pow((z + 2.5) / 5.6, 2) * (z < -2 ? 1 : 0.2) + Math.pow(Math.max(0, y - 1) / 3.6, 2);
				return d <= 1 ? rock.at(x, y, z) : null;
			});
			for (int side : new int[] {-1, 1}) {
				p.box(side * 3 - (side > 0 ? 1 : 0), 0, 2, side * 3 + (side < 0 ? 1 : 0), 1, 7, rock);
				p.set(side * 3, 1, 7, stairs("smooth_sandstone", "north"));
				p.set(side * 2, 1, 7, stairs("smooth_sandstone", "north"));
				p.box(side * 4, 0, -7, side * 4, 1, -2, (x, y, z) -> y == 0 || z < -4 ? rock.at(x, y, z) : null);
				p.set(side * 4, 0, -1, rock.at(side * 4, 0, -1));
			}
			// The head, under a striped cloth.
			p.box(-2, 3, 0, 2, 5, 4, (x, y, z) -> Math.abs(x) == 2 && z == 4 ? null : rock.at(x, y, z));
			p.box(-3, 4, 0, 3, 9, 3, (x, y, z) -> {
				boolean hood = Math.abs(x) == 3 || y == 9 || z < 2;
				if (y == 9 && Math.abs(x) == 3) return null;
				return hood ? (y & 1) == 0 ? "gold_block" : "blue_terracotta" : "smooth_sandstone";
			});
			p.box(-2, 5, 3, 2, 8, 4, (x, y, z) -> z == 4 && Math.abs(x) == 2 ? null : "smooth_sandstone");
			for (int side : new int[] {-1, 1}) p.set(side, 7, 4, "black_concrete");
			p.set(0, 6, 5, "smooth_sandstone_slab[type=top]");
			p.set(0, 5, 4, "chiseled_sandstone");
			p.set(0, 9, 4, "gold_block");
			p.set(0, 4, 5, "blue_terracotta");
			p.set(0, 3, 5, "gold_block");
			// A way through under its chest.
			for (int x = -4; x <= 4; x++) for (int z = -1; z <= 0; z++) for (int y = 0; y < 3; y++) p.clear(x, y, z);
			p.set(0, 2, 0, "lantern[hanging=true]");
			s.take(at[0], at[1], 7.5);
			return;
		}
	}

	/** One old column, half in the sand. */
	private void pillar(int x, int y, int z) {
		int tall = 3 + s.random.nextInt(4);
		for (int up = -1; up < tall; up++) s.set(x, y + up, z, up == tall - 1 ? "chiseled_sandstone" : up == 1 ? "blue_terracotta" : "cut_sandstone");
		s.set(x, y + tall, z, "smooth_sandstone_slab");
		s.set(x + 1, y, z, stairs("sandstone", "west"));
		s.set(x, y, z + 1, "smooth_sandstone_slab");
		s.set(x - 2, y, z, "cut_sandstone");
		s.set(x - 2, y, z + 1, "sandstone_slab");
	}
}
