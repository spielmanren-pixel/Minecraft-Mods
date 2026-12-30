package dev.matchpoint;

/** A black fortress on a lake of lava. Its roads stand on arches, and what misses them doesn't come back. */
final class LavaMap extends Craft {
	private static final int LAVA = -2;
	private final int keep;

	LavaMap(Sketch s) {
		super(s);
		keep = r < 30 ? 6 : r < 50 ? 8 : 10;
		s.bottom = -7;
		deep = 15;
	}

	private String brick(int x, int y, int z) {
		return s.cloud(x, y, z, 5, 171) > 0.5 ? mix(x, y, z, "nether_bricks", "red_nether_bricks", "nether_bricks") : mix(x, y, z, "polished_blackstone_bricks", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone_bricks", "blackstone", "polished_blackstone_bricks");
	}

	private String rock(int x, int y, int z) {
		return mix(x, y, z, "blackstone", "basalt", "blackstone", "netherrack", "smooth_basalt", "blackstone");
	}

	void draw() {
		land((x, z, d) -> {
			double shore = Sketch.smooth(d + s.noise(x, z, 8, 172) * 2.4, r - 5, r + 1), crag = Math.max(0, s.noise(x, z, 5, 173) - 0.42) * 14 * calm(x, z, 4, 8) * Sketch.smooth(d, keep + 5, keep + 9);
			double cliff = Sketch.smooth(d, r - 1, r + 5) * (9 + s.rough(x, z, 10, 174) * 9) * (1 - Sketch.smooth(d, r + 9, r + 14) * 0.55);
			double gap = Sketch.smooth(beside(x, z, r < 30 ? 3 : 5, 0.5), 1.8, 5);
			return -6.4 + s.noise(x, z, 6, 175) * 0.6 + Math.max(crag * 0.8, 0) + shore * 4.6 * gap + cliff * gap;
		}, (x, y, z, steep) -> {
			if (y < LAVA) return mix(x, y, z, "magma_block", "blackstone", "basalt", "netherrack");
			if (Math.hypot(x, z) > r + 1 && steep < 1.7) return s.noise(x, z, 7, 176) > 0.55 ? "warped_nylium" : "crimson_nylium";
			return steep > 2.4 ? mix(x, y, z, "basalt", "smooth_basalt", "basalt", "blackstone") : mix(x, y, z, "blackstone", "netherrack", "basalt", "magma_block", "blackstone");
		}, (x, y, z) -> {
			double n = s.cloud(x, y, z, 3.4, 177);
			return n > 0.6 ? "magma_block" : y > 2 ? mix(x, y, z, "basalt", "netherrack", "blackstone", "netherrack") : mix(x, y, z, "blackstone", "netherrack", "basalt", "deepslate");
		});
		sea(LAVA, "lava", 0.95);
		falls();
		int stops = Math.max(s.players, 4);
		double reach = s.startRadius * (r < 30 ? 0.62 : 0.6);
		int[][] at = new int[stops][];
		double wide = Math.min(r < 30 ? 3.2 : 4.2, Math.TAU * reach / stops * 0.36);
		for (int i = 0; i < stops; i++) at[i] = s.polar(Math.TAU * (i + 0.5) / stops, reach);
		// The roads first, so that everything else can stand on them.
		for (int i = 0; i < stops; i++) {
			road(at[i][0], at[i][1], 0, 0, 1.4, false);
			road(at[i][0], at[i][1], at[(i + 1) % stops][0], at[(i + 1) % stops][1], 1.4, i % 3 == 1);
		}
		for (int i = 0; i < s.players; i++) road(s.start(i)[0], s.start(i)[1], 0, 0, 2.4, false);
		for (int i = 0; i < stops; i++) bastion(at[i][0], at[i][1], wide, i);
		keep();
		for (int i = 0; i < s.players; i++) home(i);
		stones();
		woods();
		s.glow(5, 3, 14);
	}

	/** Lighter than everything around it, so you see where you can walk and who's coming. */
	private String paving(int x, int z) {
		return s.noise(x, z, 5, 180) > 0.62 ? "polished_blackstone_bricks" : mix(x, -1, z, "tuff_bricks", "polished_tuff", "tuff_bricks", "tuff_bricks", "chiseled_tuff_bricks");
	}

	/** Lava that comes down the cliffs into the lake. */
	private void falls() {
		int count = r < 30 ? 4 : 7;
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + between(0.1, 0.9)) / count;
			for (double off = -1.4; off <= 1.4; off += 0.5) {
				int last = LAVA;
				for (double d = r - 4; d < r + 8; d += 0.4) {
					int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * off), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * off), y = s.floor(x, z);
					if (y <= last) continue;
					// Down the face of the step that begins here.
					int bx = (int) Math.round(Math.cos(a) * (d - 1) - Math.sin(a) * off), bz = (int) Math.round(Math.sin(a) * (d - 1) + Math.cos(a) * off);
					for (int up = Math.max(LAVA, s.floor(bx, bz)); up < y; up++) if (s.empty(bx, up, bz)) s.set(bx, up, bz, "lava");
					s.set(x, y - 1, z, "lava");
					last = y;
				}
			}
		}
	}

	/** A road on arches. Some of the low walls fell into the lake. */
	private void road(double x0, double z0, double x1, double z1, double half, boolean broken) {
		double length = Math.hypot(x1 - x0, z1 - z0), dx = (x1 - x0) / length, dz = (z1 - z0) / length;
		s.lane(x0, z0, x1, z1, half);
		int reach = (int) Math.ceil(half + 2);
		for (int x = (int) Math.floor(Math.min(x0, x1)) - reach; x <= Math.max(x0, x1) + reach; x++) for (int z = (int) Math.floor(Math.min(z0, z1)) - reach; z <= Math.max(z0, z1) + reach; z++) {
			double along = (x - x0) * dx + (z - z0) * dz, side = Math.abs((z - z0) * dx - (x - x0) * dz);
			if (along < 0 || along > length || side > half + 0.9) continue;
			boolean rim = side > half;
			// An arch every six blocks, with a pillar that reaches the ground.
			double span = Math.abs(along / 6 - Math.round(along / 6)) * 6;
			if (broken && rim) continue;
			s.set(x, -1, z, rim ? "polished_blackstone" : side < 0.6 && half > 2 ? Math.floorMod((int) along, 4) == 0 ? "gilded_blackstone" : "red_nether_bricks" : paving(x, z));
			s.floor(x, z, 0);
			for (int up = 0; up < 5; up++) if (!s.empty(x, up, z)) s.clear(x, up, z);
			if (span < 1.1) {
				for (int y = -2; y >= -8 && !s.solid(x, y, z); y--) s.set(x, y, z, y == -2 ? "polished_blackstone_bricks" : rock(x, y, z));
			} else if (span < 2) s.set(x, -2, z, under("polished_blackstone_brick", facing((Math.round(along / 6) * 6 - along) * dx, (Math.round(along / 6) * 6 - along) * dz)));
			if (!rim || s.toStart(x, z) < 3.5) continue;
			double worn = s.noise(x, z, 3, 178);
			if (span < 0.6) {
				s.set(x, 0, z, "polished_blackstone_bricks");
				if (half > 2 && Math.round(along / 6) % 2 == 1) {
					s.set(x, 1, z, "polished_blackstone_brick_wall");
					s.set(x, 2, z, "lantern");
				} else s.set(x, 1, z, "polished_blackstone_brick_slab");
			} else if (worn < 0.3) s.set(x, 0, z, worn < 0 ? "polished_blackstone_brick_wall" : "polished_blackstone_brick_slab");
		}
	}

	/** A round platform with something on it to hide behind. */
	private void bastion(int cx, int cz, double wide, int i) {
		tower(cx, cz, wide - 0.9, wide - 0.4, -8, -3, this::rock);
		for (int k = 0; k < 8; k++) {
			double a = Math.TAU * k / 8;
			s.set((int) Math.round(cx + Math.cos(a) * wide), -3, (int) Math.round(cz + Math.sin(a) * wide), under("polished_blackstone_brick", facing(-Math.cos(a), -Math.sin(a))));
		}
		s.around(cx, cz, -1, wide + 0.4, (x, z, d) -> {
			s.set(x, -2, z, "polished_blackstone_bricks");
			s.set(x, -1, z, d > wide - 0.7 ? "polished_blackstone" : d < 1.3 ? "gilded_blackstone" : Math.abs(d - wide * 0.62) < 0.5 ? "red_nether_bricks" : paving(x, z));
			for (int y = 0; y < 5; y++) if (!s.empty(x, y, z)) s.clear(x, y, z);
			s.floor(x, z, 0);
			if (d > wide - 0.6 && s.toLane(x, z) > 0.6) s.set(x, 0, z, Math.floorMod(x + z, 2) == 0 ? "polished_blackstone_bricks" : "polished_blackstone_brick_wall");
		});
		if (i % 4 == 0 && wide > 3) {
			// A broken tower with a way through it.
			for (int y = 0; y < 13; y++) {
				double w = 2.5 - y * 0.05;
				int fy = y;
				tube(cx, cz, w, 1.1, y, y, (x, b, z) -> {
					if (fy > 6 + s.noise(x, z, 2, 179) * 5) return null;
					if (fy < 3 && (Math.abs(x - cx) <= (fy < 2 ? 1 : 0) || Math.abs(z - cz) <= (fy < 2 ? 1 : 0))) return null;
					return fy == 4 && (x + z & 1) == 0 ? "chiseled_polished_blackstone" : brick(x, b, z);
				});
			}
			s.set(cx, 0, cz, "soul_campfire");
			s.set(cx, -1, cz, "hay_block");
		} else if (i % 4 == 2) {
			// Somebody carved a skull out of one piece.
			Place p = new Place(cx, 0, cz, lookIn(cx, cz));
			shape(cx - 3, 0, cz - 3, cx + 3, 4, cz + 3, (x, y, z) -> 1 - Math.pow((x - cx) / 1.9, 2) - Math.pow((z - cz) / 1.9, 2) - Math.pow((y - 2.2) / 2.3, 2), (x, y, z) -> mix(x, y, z, "bone_block", "calcite", "bone_block"));
			for (int side : new int[] {-1, 1}) {
				p.set(side, 2, 1, "shroomlight");
				p.set(side, 0, 1, "bone_block");
			}
			p.set(0, 1, 1, "black_concrete");
			p.set(0, 0, 1, "black_concrete");
		} else {
			// Four horns around a fire.
			for (int k = 0; k < 4; k++) {
				double a = Math.PI / 4 + Math.PI / 2 * k + angle(cx, cz);
				for (int y = 0; y < 5; y++) {
					double out = wide * 0.62 - Math.pow(y / 4.0, 2) * 1.2 + 0.2;
					s.set((int) Math.round(cx + Math.cos(a) * out), y, (int) Math.round(cz + Math.sin(a) * out), y == 4 ? "polished_blackstone_wall" : y == 0 ? "polished_blackstone" : "polished_basalt");
				}
			}
			s.set(cx, 0, cz, "gilded_blackstone");
			s.set(cx, 1, cz, "polished_blackstone_slab");
			s.set(cx, 1, cz, "campfire");
		}
		s.take(cx, cz, wide);
	}

	/** Four towers, gates as high as a house, stairs to the walls, and a throne. */
	private void keep() {
		int w = keep, high = r < 30 ? 6 : 7;
		s.box(-w, -8, -w, w, -2, w, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) < w - 1 && y > -7 && y < -3 ? null : y > -4 ? "polished_blackstone_bricks" : rock(x, y, z));
		s.box(-w, -1, -w, w, -1, w, (x, y, z) -> {
			int far = Math.max(Math.abs(x), Math.abs(z)), near = Math.min(Math.abs(x), Math.abs(z));
			s.floor(x, z, 0);
			for (int up = 0; up < 6; up++) s.clear(x, up, z);
			return far == w ? "polished_blackstone" : near == 0 ? "red_nether_bricks" : near == 1 && far > 3 ? "polished_blackstone" : (x + z & 1) == 0 ? "nether_bricks" : brick(x, y, z);
		});
		// The walls, with a pointed gate on every side.
		int gate = r < 30 ? 2 : 3;
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int x = -w + 1; x < w; x++) for (int y = 0; y <= high; y++) for (int z = w - 1; z <= w; z++) {
				int out = Math.abs(x);
				double point = high - 1 - Math.pow(out / (double) gate, 2) * 2.2;
				if (out <= gate && y <= point) continue;
				boolean edge = out <= gate + 1 && y <= point + 1.4;
				String block = edge ? out == 0 ? "gold_block" : "polished_basalt" : y == high ? "smooth_basalt" : out > gate + 1 && (out - gate) % 2 == 0 && y > 1 && y < high - 1 ? z == w ? "red_stained_glass" : null : brick(p.atX(x, z), y, p.atZ(x, z));
				if (block != null) p.set(x, y, z, block);
			}
			// The walk on top, with teeth.
			for (int x = -w + 1; x < w; x++) {
				for (int z = w - 2; z <= w; z++) {
					p.set(x, high, z, z == w - 2 ? under("polished_blackstone_brick", "south") : "polished_blackstone_bricks");
					s.floor(p.atX(x, z), p.atZ(x, z), high + 1);
				}
				p.set(x, high + 1, w, Math.floorMod(x, 2) == 0 ? "polished_blackstone_bricks" : "polished_blackstone_brick_slab");
				if (Math.floorMod(x, 2) == 0) p.set(x, high + 2, w, "polished_blackstone_brick_slab");
			}
			// A window like a rose over the gate, and cloth on both sides of it.
			if (r > 30) for (int x = -2; x <= 2; x++) for (int y = 0; y < 5; y++) {
				double d = Math.hypot(x, y - 2);
				p.set(x, high + 1 + y, w, d > 2.4 ? "polished_blackstone_bricks" : d > 1.6 ? "polished_blackstone" : d < 0.5 ? "gold_block" : (x + y & 1) == 0 ? "orange_stained_glass" : "red_stained_glass");
			}
			if (r > 30) {
				for (int x = -3; x <= 3; x++) p.set(x, high + 6 - Math.max(0, Math.abs(x) - 1), w, Math.abs(x) < 1 ? "polished_blackstone_bricks" : stairs("polished_blackstone_brick", x > 0 ? "west" : "east"));
				p.set(0, high + 7, w, "polished_blackstone_brick_wall");
				p.set(0, high + 8, w, "soul_lantern");
			}
			for (int x : new int[] {-gate - 2, gate + 2}) if (Math.abs(x) < w - 1) for (int y = 2; y < high - 1; y++) if (p.empty(x, y, w + 1)) p.set(x, y, w + 1, y == high - 2 ? "gold_block" : y == 2 ? "orange_wool" : "red_wool");
			// Buttresses.
			for (int x : new int[] {-gate - 1, gate + 1}) if (p.empty(x, 3, w + 1)) p.set(x, 3, w + 1, "lantern");
			for (int x : new int[] {-gate - 1, gate + 1}) for (int y = -1; y <= 2; y++) if (Math.abs(x) < w) p.set(x, y, w + 1, y == 2 ? stairs("polished_blackstone_brick", "north") : "polished_blackstone_bricks");
		}
		stairsUp(w, high);
		// Towers with roofs like needles.
		for (int a : new int[] {-w, w}) for (int c : new int[] {-w, w}) {
			int tall = high + (r < 30 ? 4 : 6);
			tower(a, c, 2.3, 2.7, -8, -2, this::rock);
			tube(a, c, 2.6, 1.2, -1, tall, (x, y, z) -> y == high + 1 || y == tall ? "smooth_basalt" : y % 5 == 3 && (x == a || z == c) ? "orange_stained_glass" : brick(x, y, z));
			tower(a, c, 1.6, 1.6, -1, -1, (x, y, z) -> "polished_blackstone_bricks");
			tower(a, c, 1.6, 1.6, high, high, (x, y, z) -> "polished_blackstone_bricks");
			s.set(a, 3, c, "shroomlight");
			s.set(a, high + 3, c, "shroomlight");
			for (int k = 0; k < 8; k++) {
				double b = Math.TAU * k / 8;
				s.set((int) Math.round(a + Math.cos(b) * 3.1), tall, (int) Math.round(c + Math.sin(b) * 3.1), "polished_blackstone_brick_wall");
			}
			spire(a, tall + 1, c, 3, r < 30 ? 7 : 9, (x, y, z) -> mix(x, y, z, "red_nether_bricks", "nether_bricks", "red_nether_bricks"), "gold_block");
			// Doors into the tower, and out onto the walls.
			for (int[] way : new int[][] {{-Integer.signum(a), 0}, {0, -Integer.signum(c)}}) for (int out = 1; out <= 3; out++) for (int y = high + 1; y < high + 3; y++) s.clear(a + way[0] * out, y, c + way[1] * out);
			s.floor(a, c, high + 1);
		}
		throne();
		// Light from the walls, so nobody fights in the dark in here.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int x : new int[] {-w + 4, w - 4}) if (p.empty(x, high - 1, w - 2) && !p.empty(x, high, w - 2)) {
				p.set(x, high - 1, w - 2, "iron_chain");
				p.set(x, high - 2, w - 2, "lantern[hanging=true]");
			}
			for (int x : new int[] {-gate - 1, gate + 1}) if (p.empty(x, 3, w - 2)) p.set(x, 3, w - 2, "wall_torch[facing=north]");
		}
		for (int x = -w + 2; x <= w - 2; x += 3) for (int z = -w + 2; z <= w - 2; z += 3) s.light(x, 3, z, 13);
		s.take(0, 0, w * 1.42 + 2);
	}

	/** Two flights of steps from the hall to the walls. */
	private void stairsUp(int w, int high) {
		for (int side = 0; side < 4; side += 2) {
			for (int y = 0; y <= high; y++) {
				int x = w - 4 - y;
				// Along the west and east walls, turned by a quarter.
				Place q = new Place(0, 0, 0, side + 1);
				int c = w - 3;
				if (x < -w + 3) break;
				for (int deep = 0; deep < 2; deep++) {
					q.set(-x, y, c - deep, stairs("nether_brick", "east"));
					for (int b = 0; b < y; b++) q.set(-x, b, c - deep, b == y - 1 ? "nether_bricks" : (b + x) % 3 == 0 ? "polished_blackstone_bricks" : "nether_bricks");
					for (int up = y + 1; up < y + 4; up++) q.clear(-x, up, c - deep);
				}
				if (y == high) for (int z = c - 1; z <= w - 1; z++) {
					q.set(-x + 1, high, z, "polished_blackstone_bricks");
					q.set(-x + 2, high, z, "polished_blackstone_bricks");
				}
			}
		}
	}

	private void throne() {
		int size = r < 30 ? 1 : 2;
		s.box(-size - 1, 0, -size - 1, size + 1, 0, size + 1, (x, y, z) -> {
			int far = Math.max(Math.abs(x), Math.abs(z));
			if (far == size + 1) return stairs("polished_blackstone_brick", facing(Math.abs(x) >= Math.abs(z) ? -x : 0, Math.abs(x) >= Math.abs(z) ? 0 : -z));
			s.floor(x, z, 1);
			return far == size ? "gilded_blackstone" : "red_nether_bricks";
		});
		s.set(0, 0, 0, "gold_block");
		// A throne that looks at the first gate, with its back to nobody.
		s.set(0, 1, -size, stairs("polished_blackstone", "north"));
		s.column(0, 1, 3, -size - 1, "gilded_blackstone");
		s.set(0, 4, -size - 1, "gold_block");
		for (int side : new int[] {-1, 1}) {
			s.column(side, 1, 2, -size - 1, "polished_blackstone_bricks");
			s.set(side, 3, -size - 1, "soul_lantern");
			s.set(side, 1, -size, "polished_blackstone_brick_wall");
		}
		// A lamp over it, on four chains.
		int top = r < 30 ? 9 : 11;
		for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) s.set(a, top - 2, c, "soul_lantern[hanging=true]");
		s.box(-1, top - 1, -1, 1, top - 1, 1, (x, y, z) -> x == 0 && z == 0 ? "shroomlight" : "polished_blackstone_brick_slab[type=top]");
		s.set(0, top, 0, "gold_block");
		int w = keep;
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int z = 1; z < w; z++) {
				int y = (int) Math.round(top - Math.sin(Math.PI * z / w) * 1.2);
				p.set(0, y, z, "iron_chain[axis=z]");
			}
		}
		for (int a : new int[] {-1, 1}) for (int c : new int[] {-1, 1}) {
			int x = a * (size + 2), z = c * (size + 2);
			s.set(x, 0, z, "polished_blackstone");
			s.set(x, 1, z, "polished_blackstone_brick_wall");
			s.set(x, 2, z, "campfire");
		}
		s.heart = 1;
	}

	/** Where someone starts: a rock out of the lake, with a gate behind it that doesn't work any more. */
	private void home(int i) {
		int[] p = s.start(i);
		double size = r < 30 ? 3.6 : 4.6;
		tower(p[0], p[1], size + 1.5, size + 0.3, -8, -2, this::rock);
		s.around(p[0], p[1], -1, size + 0.4, (x, z, d) -> {
			s.set(x, -1, z, d > size - 0.6 ? mix(x, 0, z, "blackstone", "basalt", "polished_blackstone") : brick(x, 0, z));
			for (int y = 0; y < 5; y++) if (!s.empty(x, y, z)) s.clear(x, y, z);
			s.floor(x, z, 0);
		});
		double a = Math.atan2(p[1], p[0]);
		int gx = (int) Math.round(p[0] + Math.cos(a) * (size - 0.4)), gz = (int) Math.round(p[1] + Math.sin(a) * (size - 0.4));
		Place g = new Place(gx, 0, gz, lookIn(p[0], p[1]));
		for (int x = -2; x <= 2; x++) for (int y = -1; y <= 5; y++) {
			boolean frame = Math.abs(x) == 2 || y == -1 || y == 5;
			if (!frame) {
				if (s.cloud(gx + x, y, gz, 2, 180) < 0.35) g.set(x, y, 0, y % 2 == 0 ? "magenta_stained_glass" : "purple_stained_glass");
				continue;
			}
			if (y > 3 && x == (i % 2 == 0 ? 2 : -2)) continue;
			g.set(x, y, 0, chance(0.3) ? "crying_obsidian" : "obsidian");
		}
		for (int side : new int[] {-3, 3}) {
			int up = side == (i % 2 == 0 ? 3 : -3) ? 2 : 5;
			g.column(side, -2, up, 0, "polished_blackstone_bricks");
			g.set(side, up + 1, 0, up == 5 ? "soul_lantern" : "polished_blackstone_brick_slab");
		}
		s.take(p[0], p[1], size + 1);
	}

	/** Columns of basalt out of the lake: stepping stones for the brave. */
	private void stones() {
		int count = r * r / 24;
		for (int i = 0; i < count; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, Math.sqrt(s.random.nextDouble()) * (r - 2));
			if (s.solid(p[0], -1, p[1]) || s.toStart(p[0], p[1]) < 5 || s.toLane(p[0], p[1]) < 1 || Math.max(Math.abs(p[0]), Math.abs(p[1])) < keep + 4) continue;
			boolean tall = s.random.nextInt(7) == 0 && s.toLane(p[0], p[1]) > 2.5;
			if (tall) {
				// They grow in bundles, every one as high as it likes.
				s.around(p[0], p[1], -1, 2.3, (x, z, d) -> {
					if (s.solid(x, 0, z) || s.toLane(x, z) < 0.8) return;
					int up = (int) Math.round(7 - d * 2.4 + between(-1, 1.4));
					for (int y = -7; y < up; y++) if (!s.solid(x, y, z)) s.set(x, y, z, y == up - 1 && chance(0.2) ? "magma_block" : "basalt");
					s.floor(x, z, up);
				});
			} else s.around(p[0], p[1], -1, chance(0.4) ? 1.5 : 0.8, (x, z, d) -> {
				if (s.solid(x, -1, z)) return;
				for (int y = -7; y <= -1; y++) if (!s.solid(x, y, z)) s.set(x, y, z, y == -1 && chance(0.15) ? "magma_block" : "basalt");
				s.floor(x, z, 0);
			});
		}
	}

	/** Red and blue woods on top of the cliffs. */
	private void woods() {
		for (int i = 0; i < r * 5; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 4, r + 11));
			int y = s.floor(p[0], p[1]);
			String ground = String.valueOf(s.get(p[0], y - 1, p[1]));
			if (!ground.endsWith("nylium") || !s.free(p[0], p[1], 1.8) || y > 19) continue;
			fungus(p[0], y, p[1], ground.startsWith("warped") ? "warped" : "crimson");
			s.take(p[0], p[1], 2.2);
		}
		s.ring(r - 2, r + 12, (x, z, d) -> {
			int y = s.floor(x, z);
			String ground = String.valueOf(s.get(x, y - 1, z));
			if (!ground.endsWith("nylium") || !s.empty(x, y, z) || !chance(0.3)) return;
			String kind = ground.startsWith("warped") ? "warped" : "crimson";
			s.set(x, y, z, s.pick(kind + "_roots", kind + "_roots", kind + "_fungus", kind.equals("warped") ? "nether_sprouts" : "crimson_roots"));
		});
	}

	private void fungus(int x, int y, int z, String kind) {
		int tall = 5 + s.random.nextInt(5);
		double wide = between(2.2, 3.2);
		String cap = kind.equals("warped") ? "warped_wart_block" : "nether_wart_block";
		limb(new double[][] {{x, y - 1, z}, {x + between(-0.6, 0.6), y + tall * 0.5, z + between(-0.6, 0.6)}, {x, y + tall, z}}, 0.5, 0.5, kind + "_stem");
		for (int up = 0; up < 4; up++) {
			double w = up == 0 ? wide * 1.06 : wide * Math.sqrt(1 - Math.pow(up / 4.2, 2));
			int fy = y + tall - 1 + up;
			s.around(x, z, up == 0 ? wide - 1 : -1, w, (a, c, d) -> {
				if (!chance(0.06)) s.add(a, fy, c, chance(0.06) ? "shroomlight" : cap);
			});
		}
		if (kind.equals("crimson")) s.around(x, z, wide - 1, wide + 0.2, (a, c, d) -> {
			if (!chance(0.3)) return;
			for (int down = 2; down < 3 + s.random.nextInt(3); down++) if (s.empty(a, y + tall - down, c) && y + tall - down > s.floor(a, c)) s.set(a, y + tall - down, c, "weeping_vines_plant");
		});
	}
}
