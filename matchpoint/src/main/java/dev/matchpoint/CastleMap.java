package dev.matchpoint;

/** A white castle on a rock over a river. Everyone starts outside, and there are four ways in. */
final class CastleMap extends Site {
	private static final String STONE = "stone_bricks", WHITE = "smooth_quartz", BAND = "polished_andesite", EDGE = "polished_granite";
	private static final Tones ROOF = Tones.of("mangrove_planks");
	private static final Tones WALL = Tones.of("stone_bricks", "calcite", "calcite");
	private final Mason mason;
	/** How high the rock is, and how high the walls on it. */
	private final int rock = 3, walls;
	/** From the middle to the outer walls: to the sides, to the back and to the front. */
	private final int side, back, front;
	/** Half of the great hall. */
	private final int hallX, hallZ;
	private final double tower;

	CastleMap(Sketch s) {
		super(s);
		mason = new Mason(s);
		side = r < 30 ? 9 : (int) Math.round(14 * Math.pow(k, 0.85));
		back = r < 30 ? 8 : (int) Math.round(10 * Math.pow(k, 0.85));
		front = r < 30 ? 10 : (int) Math.round(15 * Math.pow(k, 0.85));
		hallX = r < 30 ? 4 : (int) Math.round(5.2 * m);
		hallZ = r < 30 ? 3 : (int) Math.round(4.4 * m);
		tower = r < 30 ? 2.4 : 3.3 * m;
		walls = r < 30 ? 6 : 8;
	}

	private double mid() {
		return (front - back) / 2.0;
	}

	/** How far outside of the walls a spot is. */
	private double outside(double x, double z) {
		double a = Math.abs(x) - side, b = Math.abs(z - mid()) - (front + back) / 2.0;
		return Forms.len(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0);
	}

	/** The river: less than nothing over water. It comes from the west, and goes around the front. */
	private double river(double x, double z) {
		double wide = 3.6 * m;
		Forms.Flat bed = river;
		// A bank of gravel wherever someone starts.
		return Math.max(bed.at(x, z) - wide + s.noise(x, z, 6, 11) * 0.8, 3 - s.toStart((int) Math.round(x), (int) Math.round(z)) + s.noise(x, z, 3, 20) * 0.7);
	}

	private Forms.Flat river;

	private double hill(double x, double z) {
		double d = far(x, z), a = Math.atan2(z, x), out = outside(x, z);
		double high = out < 1.2 ? rock : 0;
		double edge = r + 1.6 + s.noise(x, z, 10, 13) * 2, north = Math.pow(Math.max(0, Math.cos(a + Math.PI / 2 + 0.5)), 2);
		// Cliffs to the north, and open country everywhere else.
		double cliff = Sketch.smooth(north, 0.12, 0.3), rim = cliff * ((3 + 2 * s.noise(x, z, 15, 14) + north * 4) * Sketch.smooth(d, edge, edge + 1.8) + (2 + north * 7) * Sketch.smooth(d, edge + 5.5, edge + 7.5));
		double water = Sketch.smooth(river(x, z), 2.5, 7), soft = out > tower + 6 && water >= 1 && Math.abs(x) > 5 && Math.abs(z) > 5 ? swell(x, z, 17, 0.6) : 0;
		// Everywhere else the country rolls away in green hills.
		double far = (1 - cliff) * water * (6 + 2 * s.noise(x, z, 9, 15)) * Sketch.smooth(d, r + 2.5, r + 13);
		return Math.round(Math.max(Math.max(high, rim), Math.max(soft, far)) * 2) / 2.0;
	}

	@Override
	void draw() {
		s.bottom = -5;
		double q = front + tower + 5.5 * m;
		river = way(0, new double[] {-r * 1.5, -r * 0.75}, new double[] {-r * 1.05, -r * 0.5}, new double[] {-side - tower - 6 * m, 0}, new double[] {-side * 0.8, q - 1}, new double[] {0, q}, new double[] {side * 0.9, q + 1.5}, new double[] {r * 0.9, r * 0.85}, new double[] {r * 1.3, r * 0.95});
		terrain(r + 13, this::hill, (x, y, z) -> "grass_block", Rocks.GRAY, (x, y, z) -> "stone");
		water(r + 13, this::river, 0, 3, "gravel");
		court();
		curtain();
		hall();
		gatehouse();
		stoneBridge(q);
		steps();
		postern();
		weather();
		country();
		siege();
		lists();
		farm();
		orchard();
		meadow();
	}

	/** Where the walls stand in wet ground they're green, and patched with whatever was there. */
	private void weather() {
		s.disc(r, (x, z, d) -> {
			for (int y = -1; y < 7; y++) {
				if (!STONE.equals(s.get(x, y, z))) continue;
				double wet = s.cloud(x, y, z, 5, 70) - y * 0.09;
				if (wet > 0.12) s.set(x, y, z, "mossy_stone_bricks");
				else if (y < 2 && s.cloud(x, y, z, 3.5, 71) > 0.5) s.set(x, y, z, "cracked_stone_bricks");
			}
		});
	}

	private void court() {
		for (int x = -side; x <= side; x++) for (int z = -back; z <= front; z++) {
			boolean way = Math.abs(x) <= 2 && z > hallZ || Math.abs(z) <= 1;
			s.set(x, rock - 1, z, way ? STONE : (x * x + z * z) % 1 == 0 && s.noise(x, z, 5, 16) > 0.45 ? "cobblestone" : "andesite");
			s.set(x, rock - 2, z, "stone");
			s.floor(x, z, rock);
		}
	}

	// Walls and towers

	/** The outer walls: a foot that slopes, white in between, and a walk on top with teeth on its outside. */
	private void curtain() {
		int top = rock + walls;
		for (int turn = 0; turn < 4; turn++) {
			boolean ns = turn % 2 == 0;
			int half = ns ? side : (front + back) / 2, away = turn == 0 ? front : turn == 2 ? back : side;
			// Its front looks outwards.
			Mason.Plot p = new Mason.Plot(s, ns ? 0 : turn == 1 ? -away : away, 0, ns ? turn == 0 ? away : -away : (int) Math.round(mid()), turn);
			int from = -half, to = half;
			for (int u = from; u <= to; u++) {
				for (int h = rock - 1; h < top; h++) for (int v = -1; v <= 1; v++) p.set(u, h, v, h < rock + 2 || h == top - 1 ? STONE : v == 0 ? STONE : WHITE);
				// It stands on the ground with a wide foot, held up by a buttress between every two fields.
				boolean pier = Math.floorMod(u, 6) == 0;
				for (int h = -4; h < rock; h++) for (int v = -2; v <= 1; v++) p.set(u, h, v, STONE);
				p.set(u, rock, -2, "stone_brick_stairs[facing=north]");
				for (int h = -4; h < (pier ? rock + 1 : 1); h++) p.set(u, h, -3, h < 1 && !pier ? "cobbled_deepslate" : STONE);
				p.set(u, pier ? rock + 1 : 1, -3, pier ? "stone_brick_stairs[facing=north]" : "cobbled_deepslate_stairs[facing=north]");
				if (pier) {
					for (int h = -4; h < 1; h++) p.set(u, h, -4, STONE);
					p.set(u, 1, -4, "stone_brick_stairs[facing=north]");
				}
				p.floor(u, -3, pier ? rock + 2 : 2);
				p.set(u, top - 2, -1, BAND);
				// The walk sticks out on a row of corbels.
				p.set(u, top - 1, -2, "stone_brick_stairs[facing=north,half=top]");
				p.set(u, top, -2, STONE);
				if (Math.floorMod(u, 3) != 1) {
					p.set(u, top + 1, -2, STONE);
					if (Math.floorMod(u, 3) == 0) p.set(u, top + 2, -2, "stone_brick_slab");
					else p.set(u, top + 2, -2, "stone_brick_slab");
				}
				for (int v = -1; v <= 1; v++) p.floor(u, v, top);
				// Piers divide the white into fields, and each field has a slit in it.
				if (Math.floorMod(u, 6) == 0) for (int h = rock; h < top - 1; h++) p.set(u, h, -2, h == top - 2 ? "stone_brick_stairs[facing=north]" : STONE);
				int at = Math.floorMod(u, 6);
				if (at >= 2 && at <= 4 && walls > 6) for (int h = rock + 2; h < rock + 6; h++) {
					// A slit in a frame of stone, set back into the wall.
					if (at == 3 && h > rock + 2 && h < rock + 5) {
						p.clear(u, h, -1);
						p.set(u, h, 0, "black_concrete");
					} else if (at == 3) p.set(u, h, -2, "stone_brick_stairs[facing=north" + (h == rock + 2 ? ",half=top]" : "]"));
					else if (h > rock + 2 && h < rock + 5) p.set(u, h, -1, STONE);
				}
			}
		}
		// One of them is the keep, twice as high as any other.
		double[][] at = {{-side, front, tower, 2, 0}, {side, front, tower, 2, 0}, {-side + 1, -back + 1, tower * 1.7, 15, 12.5}, {side, -back, tower * 0.9, 4, 9}};
		for (double[] t : at) tower(t[0], t[1], t[2], Math.min((int) (35 - t[4] * m), top + (int) Math.round(t[3] * m)), t[4] * m);
		// Up to the walk, on both sides of the court.
		for (int sgn : new int[] {-1, 1}) for (int i = 0; i < walls; i++) for (int w = 2; w < 4; w++) {
			int x = sgn * (side - w), z = front - 4 - (int) Math.ceil(tower) - i + (walls - 1) - walls + 1;
			for (int y = rock; y < rock + walls - i - 1; y++) s.set(x, y, z, STONE);
			s.set(x, rock + walls - 1 - i, z, "stone_brick_stairs[facing=south]");
			s.floor(x, z, rock + walls - i);
		}
	}

	private void tower(double cx, double cz, double wide, int top, double roof) {
		Forms.Form body = Forms.turned(cx, cz, -1, top, h -> wide + 1.3 * Math.pow(Sketch.clamp((rock + 3 - h) / 4, 0, 1), 1.4));
		int x0 = (int) Math.floor(cx - wide - 2), x1 = (int) Math.ceil(cx + wide + 2), z0 = (int) Math.floor(cz - wide - 2), z1 = (int) Math.ceil(cz + wide + 2);
		sculpt.make(body, x0, -1, z0, x1, top, z1, (x, y, z, up, in) -> y < rock + 3 || y == top || y == top - 1 ? STONE : y == rock + walls - 2 ? BAND : in > 1.2 ? STONE : WHITE);
		// A head that's wider than the tower, on corbels.
		sculpt.make(Forms.turned(cx, cz, top - 1, top + 3, h -> h < top + 0.2 ? wide + 0.1 + (h - top + 1) * 0.9 : wide + 1.1), x0, top - 1, z0, x1, top + 3, z1, (x, y, z, up, in) -> STONE);
		int x = (int) Math.round(cx), z = (int) Math.round(cz), y = (int) Math.round(top + 3 + roof);
		// Slits on all four sides, set into the wall: high up in the head, and further down where there's room.
		for (int[] d : SIDES) for (int h : new int[] {top + 1, top + 2, top - 4, top - 3}) {
			if (h < rock + walls + 1 && h > rock + walls - 4 || h > top && wide < 2.6) continue;
			int out = (int) wide + 3;
			while (out > 0 && !s.solid(x + d[0] * out, h, z + d[1] * out)) out--;
			for (int more = 1; more < 3; more++) if (s.solid(x + d[0] * (out + more), h, z + d[1] * (out + more))) out += more;
			s.set(x + d[0] * out, h, z + d[1] * out, "black_concrete");
			// Stone around it.
			for (int q : new int[] {-1, 1}) if (h < top && s.solid(x + d[0] * out + d[1] * q, h, z + d[1] * out + d[0] * q)) s.set(x + d[0] * out + d[1] * q, h, z + d[1] * out + d[0] * q, STONE);
			if (h == top - 4) s.add(x + d[0] * (out + 1), h - 1, z + d[1] * (out + 1), "stone_brick_stairs[half=top,facing=" + facing(-d[0], -d[1]) + "]");
			if (h == top - 3) s.add(x + d[0] * (out + 1), h + 1, z + d[1] * (out + 1), "stone_brick_stairs[facing=" + facing(-d[0], -d[1]) + "]");
		}
		if (roof < 1) {
			// No roof on the two in front: a floor to stand on, teeth around it, and a flag.
			s.around(x, z, -1, wide + 2, (px, pz, d) -> {
				int h = top + 4;
				while (h > top && !s.solid(px, h - 1, pz)) h--;
				if (h <= top + 1) return;
				if (d < wide) {
					for (int b = top + 1; b < h; b++) s.clear(px, b, pz);
					s.set(px, top, pz, STONE);
					s.floor(px, pz, top + 1);
				} else if (Math.floorMod((int) Math.floor((Math.atan2(pz - cz, px - cx) / Math.TAU + 0.5) * 12), 2) == 0) s.set(px, h, pz, STONE);
			});
			for (int h = top + 1; h < top + 9; h++) s.set(x, h, z, "dark_oak_fence");
			for (int i = 1; i < 6; i++) for (int h = 0; h < 3; h++) if (i < 5 || h != 1) s.set(x + i, top + 8 - h, z + (i > 2 ? 1 : 0), h == 1 && (i == 2 || i == 3) ? "yellow_wool" : "red_wool");
			return;
		}
		mason.cone(cx, top + 2.5, cz, wide + 2, roof, ROOF, EDGE);
		finial(x, y, z, wide > 2.6);
	}

	/** A pole on the tip of a roof, and on a big one a flag that flies to the east. */
	private void finial(int x, int y, int z, boolean flag) {
		int low = y;
		while (low > y - 4 && !s.solid(x, low - 1, z)) low--;
		int top = Math.min(39, y + (flag ? 4 : 1));
		for (int h = low; h < top; h++) s.set(x, h, z, "dark_oak_fence");
		if (!flag) {
			s.set(x, top, z, "gold_block");
			return;
		}
		s.set(x, top, z, "gold_block");
		for (int i = 1; i < 5; i++) for (int h = 0; h < (i == 4 ? 1 : 2); h++) if (top - 1 - h > low) s.set(x + i, top - 1 - h, z + (i > 2 ? 1 : 0), i == 1 ? "yellow_wool" : "red_wool");
	}

	// The hall in the middle

	/** One big room with doors on three sides, on a terrace, under the highest roof there is. */
	private void hall() {
		int base = rock + (r < 30 ? 2 : 3), tall = r < 30 ? 7 : 9, top = base + tall, mx = r < 30 ? 1 : 3, mz = r < 30 ? 2 : 3;
		// The terrace.
		for (int x = -hallX - mx; x <= hallX + mx; x++) for (int z = -hallZ - mz + 1; z <= hallZ + mz; z++) {
			boolean rim = Math.abs(x) == hallX + mx || z == -hallZ - mz + 1 || z == hallZ + mz;
			for (int y = rock; y < base; y++) s.set(x, y, z, y == base - 1 && rim ? BAND : STONE);
			s.floor(x, z, base);
		}
		for (int i = 0; i < base - rock; i++) {
			for (int x = -3; x <= 3; x++) stair(x, base - 1 - i, hallZ + mz + 1 + i, "north");
			for (int z = -1; z <= 1; z++) for (int sgn : new int[] {-1, 1}) stair(sgn * (hallX + mx + 1 + i), base - 1 - i, z, sgn > 0 ? "west" : "east");
		}
		for (int x = -hallX; x <= hallX; x++) for (int z = -hallZ; z <= hallZ; z++) {
			boolean wall = Math.abs(x) == hallX || Math.abs(z) == hallZ;
			s.set(x, base - 1, z, Math.abs(x) <= 1 && !wall ? "red_wool" : "polished_deepslate");
			if (!wall) continue;
			boolean corner = Math.abs(x) == hallX && Math.abs(z) == hallZ;
			int along = Math.abs(z) == hallZ ? x : z, len = Math.abs(z) == hallZ ? hallX : hallZ;
			boolean pier = corner || Math.floorMod(along, 4) == 2 && Math.abs(along) < len - 1;
			boolean door = Math.abs(along) <= 1 && !(z == -hallZ);
			for (int y = base; y < top; y++) {
				if (door && y < base + 4) continue;
				boolean window = !pier && Math.floorMod(along, 4) == 0 && y >= base + 3 && y < top - 1 && !door;
				s.set(x, y, z, pier || y < base + 1 || y == top - 1 ? STONE : window ? "light_blue_stained_glass" : WHITE);
			}
		}
		// Piers stand out from the wall.
		for (int x = -hallX; x <= hallX; x++) if (Math.floorMod(x, 4) == 2 && Math.abs(x) < hallX - 1) for (int sgn : new int[] {-1, 1}) {
			for (int y = base; y < top - 2; y++) s.set(x, y, sgn * (hallZ + 1), STONE);
			s.set(x, top - 2, sgn * (hallZ + 1), "stone_brick_stairs[facing=" + (sgn > 0 ? "north" : "south") + "]");
		}
		for (int z = -hallZ; z <= hallZ; z++) if (Math.floorMod(z, 4) == 2 && Math.abs(z) < hallZ - 1) for (int sgn : new int[] {-1, 1}) for (int y = base; y < top - 1; y++) s.set(sgn * (hallX + 1), y, z, STONE);
		arch(0, base, hallZ, 0);
		arch(hallX, base, 0, 3);
		arch(-hallX, base, 0, 1);
		Mason.Plot p = new Mason.Plot(s, 0, 0, hallZ, 0);
		double rise = hallZ * 1.75 + 2;
		mason.gableEnds(p, -hallX, 0, hallX, hallZ * 2, top, rise, 1.2, Mason.SWEPT, WHITE, STONE);
		mason.gable(p, -hallX, 0, hallX, hallZ * 2, top, rise, 1.2, 0.8, Mason.SWEPT, ROOF, EDGE);
		// A round window in each gable.
		for (int sgn : new int[] {-1, 1}) for (int y = top + 1; y < top + 4; y++) for (int z = -1; z <= 1; z++) if (Math.abs(z) + Math.abs(y - top - 2) < 2) s.set(sgn * hallX, y, z, "light_blue_stained_glass");
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) turret(sx * (hallX + 0.3), sz * (hallZ + 0.3), base, top + (sz < 0 ? 5 : 3), 1.7 * Math.max(0.85, m));
		for (int x = -hallX + 2; x <= hallX - 2; x += hallX * 2 - 4) for (int sgn : new int[] {-1, 1}) s.set(x, base + 4, sgn * (hallZ - 1), "lantern");
		for (int z : new int[] {-hallZ + 1}) for (int x = -1; x <= 1; x++) s.set(x, base, z, "polished_blackstone_stairs[facing=north]");
		s.light(0, base + 4, 0, 14);
		s.light(-hallX + 2, base + 4, 0, 13);
		s.light(hallX - 2, base + 4, 0, 13);
		s.heart = base;
	}

	private void stair(int x, int y, int z, String facing) {
		s.set(x, y, z, "stone_brick_stairs[facing=" + facing + "]");
		for (int b = rock; b < y; b++) s.set(x, b, z, STONE);
		s.floor(x, z, y + 1);
	}

	/** Rounds off the top of a door that's three wide and four high, and gives it a frame. */
	private void arch(int x, int y, int z, int turn) {
		Mason.Plot p = new Mason.Plot(s, x, y, z, turn);
		p.set(-1, 3, 0, "stone_brick_stairs[facing=west,half=top]");
		p.set(1, 3, 0, "stone_brick_stairs[facing=east,half=top]");
		for (int u : new int[] {-2, 2}) for (int h = 0; h < 5; h++) p.set(u, h, 0, STONE);
		for (int u = -1; u <= 1; u++) p.set(u, 4, 0, STONE);
	}

	private void turret(double cx, double cz, int from, int top, double wide) {
		sculpt.make(Forms.drum(cx, from, cz, top, wide, wide), cx - wide - 1, from, cz - wide - 1, cx + wide + 1, top, cz + wide + 1, (x, y, z, up, in) -> y < from + 1 || y >= top - 1 ? STONE : WHITE);
		mason.cone(cx, top + 0.5, cz, wide + 1.1, 6.5 * m, ROOF, EDGE);
		finial((int) Math.round(cx), (int) Math.round(top + 1 + 6.5 * m), (int) Math.round(cz), false);
	}

	// The ways in

	private void gatehouse() {
		int top = rock + walls + (r < 30 ? 2 : 4), half = 2;
		double w = r < 30 ? 1.8 : 2.2 * m;
		for (int sgn : new int[] {-1, 1}) tower(sgn * (half + w + 0.4), front + 0.6, w, top - 1, 7 * m);
		Mason.Plot p = new Mason.Plot(s, 0, 0, front + 2, 0);
		int thick = r < 30 ? 3 : 4;
		p.box(-half, rock, 0, half, top - 1, thick, WHITE);
		p.box(-half, top - 1, 0, half, top - 1, thick, STONE);
		p.box(-half, rock + 6, 0, half, rock + 6, thick, STONE);
		// A gate with a round top, five wide.
		for (int v = 0; v <= thick; v++) for (int u = -half; u <= half; u++) for (int h = 0; h < 6; h++) {
			boolean open = Math.abs(u) <= half && h < 4 || Math.abs(u) < half && h < 5;
			if (open) p.clear(u, rock + h, v);
			else p.set(u, rock + h, v, STONE);
			if (h == 4 && Math.abs(u) == half) p.set(u, rock + h, v, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
		}
		for (int u = -half; u <= half; u++) {
			p.set(u, rock + 4, 1, Math.abs(u) == half ? STONE : "iron_bars");
			for (int v = 0; v <= thick; v++) {
				p.set(u, rock - 1, v, STONE);
				p.floor(u, v, rock);
			}
			p.set(u, top, 0, u % 2 == 0 ? STONE : "stone_brick_slab");
			p.set(u, top, thick, u % 2 == 0 ? STONE : "stone_brick_slab");
			p.set(u, top - 2, 0, u == 0 ? "black_concrete" : WHITE);
		}
		// Teeth of the portcullis, and long red cloths on both towers.
		for (int u = -half; u <= half; u += 2) p.set(u, rock + 3, 1, "iron_bars");
		if (r >= 30) for (int sgn : new int[] {-1, 1}) cloth(p, (int) Math.round(sgn * (half + w + 0.4)), 1, rock + walls + 1, 8);
		s.light(0, rock + 3, front, 12);
	}

	/** A long cloth with a gold sign on it, in front of whatever wall is behind. It ends in a point. */
	private void cloth(Mason.Plot p, int u, int half, int top, int len) {
		int v = -8;
		while (v < 8 && p.get(u, top - 2, v) == null) v++;
		for (int i = 0; i < len; i++) for (int q = -half; q <= half; q++) {
			if (i == len - 1 && q != 0 && half > 0) continue;
			boolean sign = half == 0 ? i == 0 || i == len - 1 : i == 0 || Math.abs(q) + Math.abs(i - 3) == 1;
			p.set(u + q, top - i, v - 1, sign ? "yellow_wool" : "red_wool");
			for (int b = v; b < v + 2; b++) if (p.get(u + q, top - i, b) == null) p.set(u + q, top - i, b, "red_wool");
		}
	}

	/** Three arches over the river, up to the gate. */
	private void stoneBridge(double q) {
		int from = front + 3, to = (int) Math.ceil(q + 3.6 * m + 3);
		for (int z = from; z <= to; z++) {
			double t = (double) (z - from) / (to - from), high = rock * (1 - Sketch.smooth(t, 0.1, 1));
			int twice = (int) Math.round(high * 2), y = twice / 2;
			boolean over = river(0, z) < 0.6;
			double span = (z - from) % 5 - 2;
			for (int x = -3; x <= 3; x++) {
				boolean wall = Math.abs(x) == 3;
				if (y > 0 || over) {
					s.set(x, y - 1, z, wall ? STONE : "andesite");
					if (!over || Math.abs(span) == 2) for (int b = -4; b < y - 1; b++) s.set(x, b, z, STONE);
					else if (Math.abs(span) == 1 && y > 1) s.set(x, y - 2, z, STONE);
				}
				if (wall && (y > 0 || over)) {
					s.set(x, y, z, Math.abs(span) == 2 ? STONE : "stone_brick_wall");
					if (Math.abs(span) == 2) s.set(x, y + 1, z, "stone_brick_slab");
				} else {
					// Half a block at a time.
					if (twice % 2 == 1) s.set(x, y, z, "andesite_slab");
					s.floor(x, z, y + twice % 2);
				}
			}
		}
	}

	/** To the east and to the north a straight stair leads up to a gate in the wall. */
	private void steps() {
		stair(3, 2);
		stair(2, r < 30 ? 1 : 2);
	}

	private void stair(int turn, int half) {
		int away = turn == 3 ? side : back;
		Mason.Plot p = new Mason.Plot(s, turn == 3 ? away : 0, 0, turn == 3 ? 0 : -away, turn);
		// Through the wall, with a round top.
		for (int v = -2; v <= 1; v++) for (int u = -half - 1; u <= half + 1; u++) for (int h = rock - 1; h < rock + 6; h++) {
			boolean in = Math.abs(u) <= half && h >= rock && h < rock + (Math.abs(u) == half ? 4 : 5);
			if (h < rock) {
				p.set(u, h, v, STONE);
				if (Math.abs(u) <= half) p.floor(u, v, rock);
			} else if (in) p.clear(u, h, v);
			else p.set(u, h, v, STONE);
			if (Math.abs(u) == half && h == rock + 4) p.set(u, h, v, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
		}
		int flat = (int) Math.ceil(tower + 1);
		for (int i = 0; i < flat + rock * 2 + 1; i++) for (int u = -half - 1; u <= half + 1; u++) {
			int v = -3 - i, down = Math.max(0, i - flat);
			boolean wall = Math.abs(u) == half + 1;
			// Two steps deep each, half a block at a time.
			int twice = Math.max(0, rock * 2 - down), h = twice / 2;
			if (s.toStart(p.wx(u, v), p.wz(u, v)) < 2) continue;
			for (int y = h + (twice % 2); y < rock + 6; y++) if (y >= h) p.clear(u, y, v);
			for (int y = -1; y < h; y++) p.set(u, y, v, wall ? STONE : i <= flat && y == h - 1 ? "polished_andesite" : STONE);
			if (twice == 0 && !wall) continue;
			if (wall) {
				p.set(u, h, v, STONE);
				boolean post = i == flat || i == flat + rock * 2 || i == 0;
				p.set(u, h + 1, v, post ? STONE : "stone_brick_slab");
				if (post) p.set(u, h + 2, v, "lantern");
			} else {
				if (twice % 2 == 1) p.set(u, h, v, "polished_andesite_slab");
				p.floor(u, v, h + twice % 2);
			}
		}
	}

	/** To the west a wooden bridge runs straight to a gate of its own. */
	private void postern() {
		Mason.Plot p = new Mason.Plot(s, -side, 0, 0, 1);
		for (int v = -2; v <= 1; v++) for (int u = -2; u <= 2; u++) for (int h = rock - 1; h < rock + 5; h++) {
			if (h < rock) {
				p.set(u, h, v, STONE);
				if (Math.abs(u) < 2) p.floor(u, v, rock);
			} else if (Math.abs(u) < 2 && h < rock + (u == 0 ? 4 : 3)) p.clear(u, h, v);
			else p.set(u, h, v, STONE);
			if (Math.abs(u) == 1 && h == rock + 3) p.set(u, h, v, "stone_brick_stairs[facing=" + (u < 0 ? "west" : "east") + ",half=top]");
		}
		double over = 3;
		while (over < r && (river(-side - over, 0) < 1.5 || over < tower + 9 * m)) over++;
		int length = (int) over, flat = Math.max(2, length - rock * 2 - 2);
		for (int i = 0; i <= length; i++) {
			int v = -3 - i, twice = Math.max(0, rock * 2 - Math.max(0, i - flat)), h = twice / 2;
			if (twice == 0) break;
			for (int u = -2; u <= 2; u++) {
				for (int y = h; y < h + 5; y++) p.clear(u, y, v);
				if (Math.abs(u) == 2) {
					boolean post = i % 4 == 0;
					p.set(u, h - 1 + twice % 2, v, "stripped_spruce_log[axis=z]");
					p.set(u, h + twice % 2, v, post ? "stripped_spruce_log" : "spruce_fence");
					if (post) for (int y = h - 2 + twice % 2; y > -5 && !s.solid(p.wx(u, v), y, p.wz(u, v)); y--) p.set(u, y, v, "stripped_spruce_log");
				} else {
					if (twice % 2 == 0) p.set(u, h - 1, v, "spruce_planks");
					else p.set(u, h, v, "spruce_slab");
					p.floor(u, v, h + twice % 2);
				}
			}
		}
	}

	private static final String[][] CLOTHS = {{"red_wool", "white_wool"}, {"blue_wool", "white_wool"}, {"yellow_wool", "red_wool"}};

	/** Where the knights ride at each other: a long fence on sand, tents in their colors, and flags. */
	private void lists() {
		if (r < 30) return;
		double a = quiet(-0.75, -0.1, r * 0.76);
		int cx = (int) Math.round(Math.cos(a) * r * 0.78), cz = (int) Math.round(Math.sin(a) * r * 0.78) - 3, half = (int) Math.round(6.5 * m);
		s.around(cx, cz, -1, half * 1.5, (x, z, d) -> {
			double in = Math.max(Math.abs(x - cx) / 4.2, Math.abs(z - cz) / (half + 1.5));
			if (in > 1 + s.noise(x, z, 3, 21) * 0.08 || s.toStart(x, z) < 2.5 || s.floor(x, z) != 0) return;
			s.set(x, -1, z, "sand");
		});
		for (int z = -half; z <= half; z++) if (s.toStart(cx, cz + z) > 3) {
			s.set(cx, 0, cz + z, Math.floorMod(z, 4) == 0 ? "stripped_dark_oak_log" : "dark_oak_fence");
			s.set(cx, 1, cz + z, Math.floorMod(z, 4) == 0 ? "dark_oak_slab" : Math.floorMod(z, 8) < 4 ? "red_carpet" : "white_carpet");
		}
		int i = 0;
		for (int z : new int[] {-half + 2, half - 3}) {
			int x = cx + 8;
			if (far(x, cz + z) > r + 5) x = cx - 9;
			if (outside(x, cz + z) > tower + 9 && s.toStart(x, cz + z) > 5) pavilion(x, cz + z, CLOTHS[i]);
			i++;
		}
		for (int sx : new int[] {-5, 5}) for (int z = -half; z <= half; z += half) if (s.toStart(cx + sx, cz + z) > 3 && s.floor(cx + sx, cz + z) == 0) {
			s.column(cx + sx, 0, 4, cz + z, "stripped_dark_oak_log");
			String[] cloth = CLOTHS[Math.floorMod(z / Math.max(1, half) + (sx > 0 ? 1 : 0), 3)];
			for (int y = 2; y < 5; y++) for (int o = 1; o < 3 - (y == 2 ? 1 : 0); o++) s.set(cx + sx, y, cz + z + o, cloth[y % 2]);
		}
	}

	/** A round tent in two colors with a point on top. */
	private void pavilion(int x, int z, String[] cloth) {
		int y = s.floor(x, z);
		s.around(x, z, -1, 3.6, (px, pz, d) -> {
			double a = Math.atan2(pz - z, px - x);
			String color = cloth[Math.floorMod((int) Math.floor(a / Math.TAU * 8 + 0.5), 2)];
			boolean door = pz < z && px == x || px < x && pz == z;
			if (d > 2.5 && !door) for (int h = 0; h < 3; h++) s.set(px, y + h, pz, color);
			s.set(px, y + 3, pz, color);
			if (d < 2.7) s.set(px, y + 4, pz, color);
			if (d < 1.7) s.set(px, y + 5, pz, color);
			if (d < 0.8) for (int h = 6; h < 8; h++) s.set(px, y + h, pz, h == 7 ? "gold_block" : color);
			if (d < 2.6) for (int h = 3; h < 5; h++) if (h == 3 || d < 1.7) s.clear(px, y + h, pz);
		});
	}

	/** Across the river somebody grows wheat for everyone in the castle. */
	private void farm() {
		if (r < 30) return;
		double a = quiet(1.75, 2.25, r * 0.86);
		int cx = (int) Math.round(Math.cos(a) * r * 0.88), cz = (int) Math.round(Math.sin(a) * r * 0.88), wide = (int) Math.round(5 * m), deep = (int) Math.round(3.5 * m);
		for (int x = -wide; x <= wide; x++) for (int z = -deep; z <= deep; z++) {
			int px = cx + x, pz = cz + z;
			if (s.toStart(px, pz) < 4 || river(px, pz) < 1.5 || s.floor(px, pz) != 0) continue;
			boolean rim = Math.abs(x) == wide || Math.abs(z) == deep;
			if (rim) s.set(px, 0, pz, "spruce_fence");
			else if (z == 0) {
				s.clear(px, -1, pz);
				s.set(px, -1, pz, "water");
				s.set(px, -2, pz, "dirt");
			} else {
				s.set(px, -1, pz, "farmland[moisture=7]");
				s.set(px, 0, pz, z < 0 ? "wheat[age=7]" : "carrots[age=7]");
			}
		}
		Houses.Style st = new Houses.Style();
		st.wall = "calcite";
		st.base = "cobblestone";
		st.roof = Tones.of("spruce_planks", "spruce_planks", "dark_oak_planks");
		st.step = "cobblestone";
		Houses houses = new Houses(s);
		int hx = cx - wide - 6, hz = cz + 3;
		Mason.Plot p = new Mason.Plot(s, hx, 0, hz, 2);
		boolean dry = true;
		for (int u = -4; u <= 4; u++) for (int v = -2; v <= 8; v++) dry &= river(p.wx(u, v), p.wz(u, v)) > 1.5;
		if (!dry || !houses.free(p, 3, 6, 1)) {
			p = new Mason.Plot(s, cx + wide + 6, 0, cz - 3, 0);
			dry = true;
			for (int u = -4; u <= 4; u++) for (int v = -2; v <= 8; v++) dry &= river(p.wx(u, v), p.wz(u, v)) > 1.5;
			if (!dry || !houses.free(p, 3, 6, 1)) return;
		}
		houses.level(p, 3, 6, "cobblestone", "grass_block");
		houses.build(p, 3, 6, 1, false, st);
		houses.chimney(p, 2, 5, 0, 9, "bricks");
		p.set(-5, 0, 2, "hay_block");
		p.set(-5, 0, 3, "hay_block");
		p.set(-5, 1, 2, "hay_block");
	}

	private void country() {
		Forms.Flat south = way(1.7, new double[] {0, r * 0.62}, new double[] {1, r * 0.8}, new double[] {-1, r * 1.0});
		double out = side + tower + 7;
		Forms.Flat east = way(1.4, new double[] {out, 0}, new double[] {out + 5 * m, 1}, new double[] {r * 0.86, r * 0.3}, new double[] {r * 0.7, r * 0.75});
		path(r + 1, (x, z) -> !on((int) x, (int) z, "grass_block") || river(x, z) < 1 ? 9 : Math.min(south.at(x, z), east.at(x, z)), "dirt_path", "coarse_dirt", "stone");
		shade(r + 12, (x, z) -> 0.2 - river(x, z) * 0.12, "grass_block", "moss_block");
		hem(r + 12, "grass_block", "moss_block");
		double[][] oaks = {{0.42, 1.0, 1.35}, {0.62, 1.12, 1.6}, {2.62, 1.12, 1.6}, {2.86, 1.02, 1.2}, {-2.75, 1.08, 1.4}, {1.15, 1.14, 1.4}};
		for (double[] t : oaks) {
			double x = Math.cos(t[0]) * r * t[1], z = Math.sin(t[0]) * r * t[1];
			if (river(x, z) > 2 && s.toStart((int) x, (int) z) > 4) trees.oak(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, t[2] * m, "oak_wood", "spruce", "dark_oak", "oak", "oak");
		}
		for (int i = 0; i < 16; i++) {
			double a = -Math.PI / 2 - 0.4 + (i - 8) * 0.13, d = r + 5 + (i * 7 % 5) * 1.5, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (river(x, z) > 2) trees.fir(x, s.floor((int) Math.round(x), (int) Math.round(z)), z, (11 + i * 5 % 6) * m, 3.2 * m, false, "spruce", "spruce", "dark_oak");
		}
		// A wood all around, open only where the road and the river leave.
		for (int i = 0; i < 80 * k; i++) {
			double a = i * 2.39996, d = r + 3 + (i * 7 % 9) * 1.1, x = Math.cos(a) * d, z = Math.sin(a) * d;
			if (river(x, z) < 2 || Math.abs(x) < 6 && z > 0 || s.noise(x, z, 14, 72) < -0.4 || apart(a, -Math.PI / 2 - 0.4) < 1 || !s.empty((int) Math.round(x), s.floor((int) Math.round(x), (int) Math.round(z)), (int) Math.round(z))) continue;
			int y = s.floor((int) Math.round(x), (int) Math.round(z));
			if (i % 4 == 0) trees.oak(x, y, z, any(0.9, 1.2) * m, "oak_wood", "spruce", "dark_oak", "oak", "oak");
			else trees.fir(x, y, z, any(10, 16) * m, any(2.8, 3.4) * m, false, "spruce", "spruce", "dark_oak");
		}
	}

	/** Two machines that threw stones at the wall, and a heap of what they still have. */
	private void siege() {
		if (r < 30) return;
		for (double[] range : new double[][] {{2.0, 2.5}, {0.75, 1.15}}) {
			double a = quiet(range[0], range[1], r * 0.74);
			int x = (int) Math.round(Math.cos(a) * r * 0.72), z = (int) Math.round(Math.sin(a) * r * 0.72);
			if (s.toStart(x, z) < 5.5 || river(x, z) < 4.5 || s.floor(x, z) > 1) continue;
			Mason.Plot p = new Mason.Plot(s, x, s.floor(x, z), z, Math.abs(x) > Math.abs(z) * 1.3 ? x > 0 ? 3 : 1 : z > 0 ? 0 : 2);
			String wood = "stripped_spruce_wood";
			for (int v = -4; v <= 4; v++) for (int u : new int[] {-2, 2}) p.set(u, 0, v, wood);
			for (int v : new int[] {-4, 0, 4}) for (int u = -1; u <= 1; u++) p.set(u, 0, v, wood);
			// Two frames shaped like an A, and the arm between them with its weight down.
			for (int u : new int[] {-2, 2}) for (int h = 1; h < 7; h++) for (int sgn : new int[] {-1, 1}) p.set(u, h, (int) Math.round(sgn * 3 * (1 - h / 6.0)), wood);
			for (int u = -2; u <= 2; u++) p.set(u, 6, 0, "iron_block");
			double[] from = {p.wx(0, 3), p.y + 3.5, p.wz(0, 3)}, to = {p.wx(0, -6), p.y + 13, p.wz(0, -6)};
			s.line((int) from[0], (int) from[1], (int) from[2], to[0], to[1], to[2], 0.4, wood);
			for (int u = -1; u <= 1; u++) for (int v = 2; v <= 4; v++) for (int h = 2; h < 4; h++) p.set(u, h, v, h == 3 && v == 3 && u == 0 ? wood : "cobblestone");
			for (int[] b : new int[][] {{4, 0, 1}, {4, 0, 2}, {5, 0, 1}, {4, 1, 1}}) if (s.solid(p.wx(b[0], b[2]), p.y - 1, p.wz(b[0], b[2]))) p.set(b[0], b[1], b[2], "cobblestone");
			s.take(x, z, 6);
		}
	}

	/** Apple trees in rows behind a low wall, where the sun is. */
	private void orchard() {
		if (r < 30) return;
		double a = quiet(-2.75, -2.2, r * 0.76);
		int cx = (int) Math.round(Math.cos(a) * r * 0.76), cz = (int) Math.round(Math.sin(a) * r * 0.76);
		for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
			int x = cx + (int) Math.round(i * 6 * m), z = cz + (int) Math.round(j * 6 * m);
			if (far(x, z) > r - 1 || s.toStart(x, z) < 5 || outside(x, z) < tower + 6 || river(x, z) < 3 || !on(x, z, "grass_block") || Math.abs(z) < 4) continue;
			trees.oak(x, s.floor(x, z), z, 0.5 * m, "oak_log", "oak", "oak", "azalea", "flowering_azalea");
			drift(x, z, 2.6, 0.5, "dandelion", "short_grass", "short_grass");
		}
	}

	/** Grass that nobody cut, stones that were always there, and flowers in one color at a time. */
	private void meadow() {
		int[] n = {0};
		fill(r - 1, (int) Math.round(9 * k * k), 3.6, 7.4, (x, y, z, room) -> {
			switch (n[0]++ % 5) {
				case 0 -> {
					boulder(x, y, z, 1.7 * m, 1.9 * m, Rocks.GRAY, "moss_block");
					drift(x, z, 4.2 * m, 0.55, "short_grass", "short_grass", "short_grass", "oxeye_daisy", "tall_grass");
				}
				case 1 -> {
					bush(x, y, z, 1.8 * m, 1.7, "oak", "azalea");
					bush(x + 2 * m, y, z + 1, 1.3 * m, 1.2, "azalea", "flowering_azalea");
					drift(x, z, 4 * m, 0.5, "short_grass", "cornflower", "short_grass");
				}
				case 2 -> drift(x, z, 5 * m, 0.62, "poppy", "short_grass", "short_grass", "short_grass");
				case 3 -> {
					// What's left of a wall between two fields.
					boolean along = Tones.grain(x, 1, z) > 0.5;
					for (int i = -3; i <= 3; i++) {
						int px = x + (along ? i : 0), pz = z + (along ? 0 : i);
						if (s.toStart(px, pz) < 4 || s.floor(px, pz) != y || !on(px, pz, "grass_block")) continue;
						if (i != 1) s.set(px, y, pz, Tones.grain(px, 2, pz) > 0.5 ? "cobblestone" : "mossy_cobblestone");
						if (i < 0 && i > -3) s.set(px, y + 1, pz, "cobblestone_slab");
					}
					drift(x, z, 4 * m, 0.45, "short_grass", "tall_grass", "fern");
				}
				default -> drift(x, z, 5 * m, 0.6, "cornflower", "short_grass", "short_grass", "short_grass");
			}
		}, "grass_block", "moss_block");
	}
}
