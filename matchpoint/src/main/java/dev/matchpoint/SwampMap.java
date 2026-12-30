package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Dark water between roots, huts on stilts, and a crooked house in the middle that nobody visits twice. */
final class SwampMap extends Craft {
	private static final int WATER = -1;
	private final double isle;

	SwampMap(Sketch s) {
		super(s);
		isle = r < 30 ? 6.5 : 8;
		s.bottom = -5;
	}

	void draw() {
		views(2.2);
		land((x, z, d) -> {
			double n = s.rough(x, z, 11, 151) + 0.16 + 0.5 * (1 - calm(x, z, 2, 5)) * Sketch.smooth(s.toStart(x, z), 7, 3);
			n = Math.max(n, 0.9 * Sketch.smooth(isle + 2 + s.noise(x, z, 4, 152) * 1.4 - d, 0, 3));
			n = Math.max(n, 0.8 * Sketch.smooth(5 - s.toStart(x, z), 0, 2));
			double h = n > 0.06 ? Math.min(1, (n - 0.06) * 3.2) * calm(x, z, 2.5, 7) * Sketch.smooth(d, isle + 3, isle + 7) : Math.max(-3.4, -1.1 + (n - 0.06) * 9);
			return Math.max(h, d > r - 2 ? h * (1 - Sketch.smooth(d, r - 2, r + 2)) + ridge(x, z, d, 7) : h);
		}, (x, y, z, steep) -> {
			if (y < WATER) return s.noise(x, z, 5, 153) > 0.1 ? "mud" : mix(x, y, z, "clay", "mud", "muddy_mangrove_roots");
			double n = s.noise(x, z, 5.5, 154);
			if (steep > 1.8) return mix(x, y, z, "mud", "packed_mud", "muddy_mangrove_roots", "mud");
			return n > 0.48 ? "podzol" : n < -0.5 ? "mud" : n < -0.32 ? "moss_block" : "grass_block";
		}, (x, y, z) -> y > -6 ? mix(x, y, z, "mud", "packed_mud", "dirt", "muddy_mangrove_roots") : mix(x, y, z, "stone", "tuff", "mossy_cobblestone", "deepslate"));
		sea(WATER, "water", 0.7);
		for (int i = 0; i < s.players; i++) boards(i);
		witch();
		stilts();
		trees();
		remains();
		small();
		soak(WATER);
		s.glow(6, 3, 11);
	}

	/** Old planks from a start to the house, with lamps and a few holes. */
	private void boards(int i) {
		int[] p = s.start(i);
		double a = Math.atan2(p[1], p[0]), bend = r * 0.05 * (i % 2 == 0 ? 1 : -1);
		double[][] through = {{p[0], p[1]}, {p[0] * 0.66 - Math.sin(a) * bend, p[1] * 0.66 + Math.cos(a) * bend}, {Math.cos(a) * (isle + 1), Math.sin(a) * (isle + 1)}, {Math.cos(a) * 5, Math.sin(a) * 5}};
		trail(through, 1.3, "mud", "coarse_dirt", "packed_mud", "podzol");
		double[] last = null;
		int n = 0;
		for (double[] at : curve(through, 0.5)) {
			n++;
			if (last == null) {
				last = at;
				continue;
			}
			double far = Math.max(0.01, Math.hypot(at[0] - last[0], at[1] - last[1])), dx = (at[0] - last[0]) / far, dz = (at[1] - last[1]) / far;
			for (double side = -1.2; side <= 1.2; side += 0.4) {
				int x = (int) Math.round(at[0] - dz * side), z = (int) Math.round(at[1] + dx * side);
				if (s.floor(x, z) >= 0 || !s.empty(x, WATER, z)) continue;
				s.set(x, WATER, z, chance(0.07) && Math.abs(side) > 0.9 ? "spruce_slab[type=top]" : mix(x, 0, z, "spruce_planks", "stripped_spruce_wood[axis=x]", "spruce_planks", "dark_oak_planks"));
				s.floor(x, z, 0);
			}
			if (n % 14 == 6) {
				int side = n % 28 == 6 ? 1 : -1, x = (int) Math.round(at[0] - dz * 2 * side), z = (int) Math.round(at[1] + dx * 2 * side);
				if (s.toStart(x, z) > 3 && Math.hypot(x, z) > isle) {
					int y = -4;
					while (y < 2 && (s.solid(x, y, z))) y++;
					s.column(x, y, 1, z, "stripped_dark_oak_log");
					s.set(x, 2, z, "dark_oak_fence");
					s.set(x, 3, z, "dark_oak_fence");
					int lx = (int) Math.round(x + dz * side), lz = (int) Math.round(z - dx * side);
					if (lx != x && lz != z) lz = z;
					s.set(lx, 3, lz, "dark_oak_fence");
					s.set(lx, 2, lz, (n / 14) % 2 == 0 ? "lantern[hanging=true]" : "soul_lantern[hanging=true]");
				}
			}
			last = at;
		}
	}

	private String wall(int x, int y, int z) {
		return mix(x, y, z, "mud_bricks", "packed_mud", "mud_bricks", "dark_oak_planks", "packed_mud");
	}

	/** Round, crooked, on legs like roots, and with a roof like a hat that somebody sat on. */
	private void witch() {
		double w = r < 30 ? 3.4 : 4.3;
		int floor = 3, up = floor + 4;
		double lean = between(0, Math.TAU), lx = Math.cos(lean) * 0.7, lz = Math.sin(lean) * 0.7;
		// Legs.
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			limb(new double[][] {{Math.cos(a) * (w - 0.6), floor - 1, Math.sin(a) * (w - 0.6)}, {Math.cos(a) * (w + 0.6), 1.2, Math.sin(a) * (w + 0.6)}, {Math.cos(a) * (w + 1.8), -1, Math.sin(a) * (w + 1.8)}}, 0.5, 0.5, "dark_oak_wood");
		}
		tower(0, 0, w + 0.9, w + 0.9, floor - 1, floor - 1, (x, y, z) -> Math.hypot(x, z) > w ? "stripped_dark_oak_wood" : (x + z) % 3 == 0 ? "dark_oak_planks" : "spruce_planks");
		tube(0, 0, w, 1.1, floor, floor + 2, this::wall);
		tower(lx * 0.5, lz * 0.5, w + 0.5, w + 0.5, floor + 3, floor + 3, (x, y, z) -> Math.hypot(x, z) > w - 0.6 ? "stripped_dark_oak_wood" : "spruce_planks");
		tube(lx * 0.7, lz * 0.7, w - 0.5, 1.1, up, up + 2, this::wall);
		// The hat: a wide brim, and a tip that bends over.
		int tall = r < 30 ? 10 : 13;
		for (int row = 0; row <= tall; row++) {
			double t = (double) row / tall, wide = row == 0 ? w + 1.9 : row == 1 ? w + 0.7 : (w + 0.2) * Math.pow(1 - t, 0.95) + 0.3;
			double cx = lx * 0.7 + Math.cos(lean) * 4.2 * Math.pow(t, 2.6), cz = lz * 0.7 + Math.sin(lean) * 4.2 * Math.pow(t, 2.6);
			int y = up + 2 + row - (t > 0.86 ? 1 : 0), fr = row;
			for (int x = (int) Math.floor(cx - wide - 1); x <= cx + wide + 1; x++) for (int z = (int) Math.floor(cz - wide - 1); z <= cz + wide + 1; z++) {
				double d = Math.hypot(x - cx, z - cz);
				if (d > wide || row > 1 && d < wide - 1.7 || row == 0 && d < w - 1.6) continue;
				String tile = fr == 2 ? "purple_terracotta" : mix(x, y, z, "dark_oak_planks", "gray_wool", "dark_oak_planks", "deepslate_tiles");
				s.set(x, y, z, row == 0 && d > wide - 1 && chance(0.6) ? "dark_oak_slab[type=top]" : tile);
			}
		}
		int bx = (int) Math.round(lx * 0.7 + Math.cos(lean + Math.PI) * (w + 0.3)), bz = (int) Math.round(lz * 0.7 + Math.sin(lean + Math.PI) * (w + 0.3));
		s.set(bx, up + 4, bz, "gold_block");
		// Doors on four sides, with steps, and windows that glow green between them.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			int out = (int) Math.floor(w);
			for (int z = out - 1; z <= out + 1; z++) for (int y = floor; y < floor + 3; y++) for (int x = 0; x <= 1; x++) if (y < floor + 2) p.clear(x, y, z);
			p.set(0, floor + 2, out, "stripped_dark_oak_log[axis=x]");
			p.set(1, floor + 2, out, "stripped_dark_oak_log[axis=x]");
			int edge = (int) Math.floor(w + 0.9) + 1;
			for (int step = 0; step < floor; step++) for (int x = 0; x <= 1; x++) {
				p.set(x, floor - 1 - step, edge + step, stairs("dark_oak", "north"));
				for (int y = floor - step; y < floor + 3; y++) p.clear(x, y, edge + step);
				if (step < floor - 1) p.set(x, floor - 2 - step, edge + step, "stripped_dark_oak_wood");
			}
			p.set(-1, floor, edge - 1, "dark_oak_fence");
			p.set(-1, floor + 1, edge - 1, side % 2 == 0 ? "soul_lantern" : "carved_pumpkin[facing=south]");
			p.set(2, floor, edge - 1, "dark_oak_fence");
			double a = Math.PI / 4 + Math.PI / 2 * side;
			for (int y : new int[] {floor + 1, up + 1}) {
				double at = y > up ? w - 0.9 : w - 0.4, ox = y > up ? lx * 0.7 : 0, oz = y > up ? lz * 0.7 : 0;
				int wx = (int) Math.round(ox + Math.cos(a) * at), wz = (int) Math.round(oz + Math.sin(a) * at);
				s.set(wx, y, wz, "lime_stained_glass");
				s.set(wx - Integer.signum(wx), y, wz - Integer.signum(wz), "verdant_froglight");
				if (y > up) s.set(wx - Integer.signum(wx), y, wz - Integer.signum(wz), "light[level=12]");
			}
		}
		// Inside: the cauldron, books, bottles and a way up.
		s.set(0, floor, 0, "water_cauldron[level=3]");
		s.set(0, floor - 1, 0, "magma_block");
		int c = (int) Math.floor(w - 1.6);
		s.set(-c, floor, -c + 1, "brewing_stand");
		s.set(-c, floor, c - 1, "bookshelf");
		s.set(-c, floor + 1, c - 1, "skeleton_skull[rotation=4]");
		s.set(c, floor, -c, "bookshelf");
		s.set(c, floor + 1, -c, "bookshelf");
		for (int y = 0; y < up; y++) {
			s.set(c, y, c - 1, "stripped_dark_oak_log");
			s.set(c - 1, y, c - 1, "ladder[facing=west]");
		}
		s.set(-c + 1, up, 0, "purple_bed[facing=west,part=head]");
		s.set(-c + 2, up, 0, "purple_bed[facing=west,part=foot]");
		s.set(0, up, -c + 1, "enchanting_table");
		s.set(0, floor + 2, -1, "soul_lantern[hanging=true]");
		s.light(0, up + 1, 1, 11);
		// A chimney that can't decide where to go.
		double ca = lean + Math.PI * 0.75;
		limb(new double[][] {{Math.cos(ca) * (w + 0.4), 0, Math.sin(ca) * (w + 0.4)}, {Math.cos(ca) * (w + 1), up, Math.sin(ca) * (w + 1)}, {Math.cos(ca) * (w - 0.2), up + 6, Math.sin(ca) * (w - 0.2)}}, 0.8, 0.75, "cobblestone");
		s.set((int) Math.round(Math.cos(ca) * (w - 0.2)), up + 7, (int) Math.round(Math.sin(ca) * (w - 0.2)), "campfire");
		s.heart = floor;
		s.take(0, 0, isle);
		// Pumpkins and strange mushrooms around it.
		s.ring(isle - 1, isle + 2.5, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y < 0 || !s.empty(x, y, z) || s.toLane(x, z) < 0.5 || !chance(0.16)) return;
			s.set(x, y, z, s.pick("pumpkin", "red_mushroom", "brown_mushroom", "jack_o_lantern", "fern", "firefly_bush"));
		});
	}

	/** Huts high above the water, joined by bridges that swing. */
	private void stilts() {
		int want = r < 30 ? 3 : r < 50 ? 5 : 8;
		List<int[]> spots = new ArrayList<>();
		for (int i = 0; i < want; i++) for (int attempt = 0; attempt < 60; attempt++) {
			double a = Math.PI / s.players + Math.TAU * (i + between(-0.2, 0.2)) / want, d = between(isle + 6, r - 5);
			int[] p = s.polar(a, d);
			if (!s.free(p[0], p[1], 3.8)) continue;
			spots.add(p);
			hut(p[0], p[1]);
			s.take(p[0], p[1], 4.6);
			break;
		}
		for (int i = 0; i < spots.size() && spots.size() > 1; i++) {
			int[] a = spots.get(i), b = spots.get((i + 1) % spots.size());
			double far = Math.hypot(b[0] - a[0], b[1] - a[1]);
			if (far > 30 || spots.size() == 2 && i == 1) continue;
			double dx = (b[0] - a[0]) / far, dz = (b[1] - a[1]) / far;
			hangingBridge(a[0] + dx * 3.6, 5, a[1] + dz * 3.6, b[0] - dx * 3.6, 5, b[1] - dz * 3.6, 0, far * 0.05, "spruce", true);
		}
	}

	private void hut(int x, int z) {
		int floor = 5;
		Place p = new Place(x, 0, z, lookIn(x, z));
		for (int a : new int[] {-3, 3}) for (int c : new int[] {-3, 3}) {
			int bed = -5;
			while (s.solid(p.atX(a, c), bed, p.atZ(a, c)) && bed < 3) bed++;
			p.column(a, bed, floor + 3, c, "stripped_spruce_log");
			p.set(a - Integer.signum(a), floor - 2, c, under("spruce", a > 0 ? "east" : "west"));
		}
		p.box(-3, floor - 1, -3, 3, floor - 1, 3, (a, y, c) -> Math.max(Math.abs(a), Math.abs(c)) == 3 ? "stripped_spruce_log[axis=" + (Math.abs(c) == 3 ? "x" : "z") + "]" : "spruce_planks");
		p.box(-2, floor, -2, 2, floor + 2, 1, (a, y, c) -> {
			boolean ex = Math.abs(a) == 2, ez = c == -2 || c == 1;
			if (!ex && !ez) return null;
			if (y == floor + 1 && (ex ? c == 0 : Math.abs(a) == 0 && c == -2)) return "";
			return ex && ez ? "spruce_log" : mix(p.atX(a, c), y, p.atZ(a, c), "mangrove_planks", "spruce_planks", "stripped_mangrove_wood");
		});
		for (int a = -3; a <= 3; a++) for (int c = -3; c <= 2; c++) if ("".equals(p.get(a, floor + 1, c))) p.clear(a, floor + 1, c);
		p.open(0, floor, 1, 0, floor + 1, 1);
		for (int a = -3; a <= 3; a++) if (Math.abs(a) > 1 && Math.abs(a) < 3) p.set(a, floor, 3, "spruce_fence");
		roof(p, -2, -2, 2, 1, floor + 3, 1, chance(0.5) ? "dark_oak" : "spruce", "mangrove", (a, y, c) -> "mangrove_planks");
		p.set(0, floor + 2, 0, "lantern[hanging=true]");
		p.set(0, floor + 3, 0, "spruce_planks");
		p.set(1, floor, -1, "barrel[facing=up]");
		p.set(-1, floor, -1, s.pick("chest[facing=south]", "crafting_table", "composter"));
		p.set(2, floor + 2, 2, "soul_lantern[hanging=true]");
		for (int y = -3; y < floor; y++) {
			p.set(0, y, 3, y < floor - 1 ? "stripped_spruce_log" : "spruce_planks");
			p.set(0, y, 4, "ladder[facing=south]");
		}
	}

	/** A giant that stands on its own roots, with curtains of leaves. */
	private void willow(double x, int y, double z, double height, double crown) {
		double turn = between(0, Math.TAU);
		int legs = 6;
		for (int i = 0; i < legs; i++) {
			double a = turn + Math.TAU * i / legs + between(-0.25, 0.25), far = between(2.6, 4.4);
			int ex = (int) Math.round(x + Math.cos(a) * far), ez = (int) Math.round(z + Math.sin(a) * far), bed = 0;
			while (bed > -5 && !s.solid(ex, bed, ez)) bed--;
			limb(new double[][] {{x, y + 3.6, z}, {x + Math.cos(a) * far * 0.62, y + 2.4, z + Math.sin(a) * far * 0.62}, {ex, bed, ez}}, 0.62, 0.4, i % 2 == 0 ? "mangrove_wood" : "mangrove_roots");
		}
		limb(new double[][] {{x, y + 2, z}, {x + between(-0.8, 0.8), y + height * 0.6, z + between(-0.8, 0.8)}, {x, y + height, z}}, 1.35, 0.8, "mangrove_wood");
		clump(x, y + height, z, crown * 0.72, crown * 0.34, "mangrove", "oak", "mangrove");
		for (int i = 0; i < 6; i++) {
			double a = turn + Math.TAU * i / 6 + between(-0.25, 0.25), reach = crown * between(0.62, 0.86), to = height * between(0.8, 0.98);
			double ex = x + Math.cos(a) * reach, ez = z + Math.sin(a) * reach;
			limb(new double[][] {{x, y + height * 0.62, z}, {(x + ex) / 2, y + to, (z + ez) / 2}, {ex, y + to - 0.6, ez}}, 0.62, 0.4, "mangrove_wood");
			clump(ex, y + to, ez, crown * between(0.36, 0.5), crown * 0.24, "mangrove", "oak", "mangrove");
		}
		strands(x, y + height, z, crown + 2.5, 7, 0.34, "mangrove_leaves[persistent=true]");
		strands(x, y + height, z, crown + 2.5, 6, 0.14, "vine[north=true]");
	}

	private void trees() {
		int want = r < 30 ? 4 : r < 50 ? 10 : 24;
		for (int i = 0, made = 0; i < 1500 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(isle + 6, r - 2));
			if (!s.free(p[0], p[1], 3)) continue;
			willow(p[0], 0, p[1], between(10, 14), between(5.4, 7.2));
			s.take(p[0], p[1], 4.4);
			made++;
		}
		s.spread(r < 30 ? 70 : 85, 1.6, isle + 3, r - 1, (x, y, z) -> {
			switch (s.random.nextInt(6)) {
				case 0, 1 -> bareTree(x, y, z, chance(0.5) ? "dark_oak" : "mangrove", between(6, 10));
				case 2 -> {
					if (Math.hypot(x, z) > isle + 9) toadstool(x, y, z);
				}
				case 3 -> boulder(x, y, z, 1.6, 1.2, (a, b, c) -> mix(a, b, c, "mossy_cobblestone", "moss_block", "tuff", "mossy_cobblestone"));
				default -> {
					if (y >= 0) shrub(x, y, z, between(1.2, 2), "mangrove", "azalea", "oak");
				}
			}
		});
		for (int i = 0; i < r * 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y > 9 || !s.free(p[0], p[1], 2.6) || !s.solid(p[0], y - 1, p[1])) continue;
			if (chance(0.6)) willow(p[0], y, p[1], between(9, 13), between(4.6, 6.4));
			else bareTree(p[0], y, p[1], "dark_oak", between(7, 11));
			s.take(p[0], p[1], 3.4);
		}
	}

	/** A mushroom somebody could live under. */
	private void toadstool(int x, int y, int z) {
		int tall = 4 + s.random.nextInt(3);
		String cap = s.pick("red_mushroom_block", "brown_mushroom_block", "brown_mushroom_block");
		s.column(x, y - 1, y + tall - 1, z, "mushroom_stem");
		double wide = between(2.2, 3);
		s.around(x, z, -1, wide, (a, c, d) -> s.set(a, y + tall, c, cap));
		s.around(x, z, wide - 0.9, wide + 0.4, (a, c, d) -> s.add(a, y + tall - 1, c, cap));
		s.around(x, z, -1, wide - 1.1, (a, c, d) -> s.set(a, y + tall + 1, c, cap));
		s.set(x + 1, y + tall - 1, z, "shroomlight");
	}

	/** What the swamp kept: graves, a boat, bones, and trunks to balance on. */
	private void remains() {
		int graves = r < 30 ? 1 : 3;
		for (int i = 0, made = 0; i < 500 && made < graves; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(isle + 4, r - 3));
			if (!s.free(at[0], at[1], 2.4) || s.floor(at[0], at[1]) != 0 && s.floor(at[0], at[1]) != 1) continue;
			for (int k = 0; k < 4; k++) {
				int x = at[0] + (k % 2) * 3 - 1, z = at[1] + (k / 2) * 3 - 1, y = s.floor(x, z);
				if (y < 0 || !s.solid(x, y - 1, z) || !s.solid(x, s.floor(x, z + 1) - 1, z + 1)) continue;
				s.set(x, y, z, k % 2 == 0 ? "mossy_cobblestone_wall" : "chiseled_stone_bricks");
				if (k % 2 == 0) s.set(x, y + 1, z, "mossy_cobblestone_slab");
				s.set(x, s.floor(x, z + 1) - 1, z + 1, "podzol");
				if (chance(0.5)) s.set(x, s.floor(x, z + 1), z + 1, s.pick("wither_rose", "white_candle[candles=3,lit=true]", "dead_bush"));
			}
			s.take(at[0], at[1], 3);
			made++;
		}
		int logs = r / 5;
		for (int i = 0, made = 0; i < 700 && made < logs; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(isle + 3, r - 3));
			boolean along = s.random.nextBoolean();
			int far = 4 + s.random.nextInt(4);
			boolean water = true;
			for (int k = 1; k < far - 1; k++) water &= "water".equals(s.get(p[0] + (along ? k : 0), WATER - 1, p[1] + (along ? 0 : k))) && s.empty(p[0] + (along ? k : 0), WATER, p[1] + (along ? 0 : k));
			if (!water) continue;
			for (int k = 0; k < far; k++) {
				int x = p[0] + (along ? k : 0), z = p[1] + (along ? 0 : k);
				if (!s.empty(x, WATER, z)) continue;
				s.set(x, WATER, z, "mangrove_log[axis=" + (along ? "x" : "z") + "]");
				if (chance(0.25)) s.set(x, 0, z, s.pick("moss_carpet", "brown_mushroom", "red_mushroom"));
				s.floor(x, z, 0);
			}
			made++;
		}
	}

	private void small() {
		s.disc(r + 12, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y > 12 || !s.empty(x, y, z) || s.toStart(x, z) < 2) return;
			String ground = String.valueOf(s.get(x, y - 1, z));
			if (ground.equals("water")) {
				boolean shore = false;
				for (int[] side : SIDES) shore |= s.solid(x + side[0], y, z + side[1]) || s.floor(x + side[0], z + side[1]) >= 0;
				if (chance(s.noise(x, z, 5, 155) > 0 ? 0.24 : 0.05)) s.set(x, y, z, "lily_pad");
				else if (shore && chance(0.05)) s.set(x, y, z, "lily_pad");
				return;
			}
			boolean wet = false;
			for (int[] side : SIDES) wet |= "water".equals(s.get(x + side[0], y - 1, z + side[1])) || "water".equals(s.get(x + side[0], WATER - 1, z + side[1]));
			if (s.toLane(x, z) < -0.4) return;
			if (wet && chance(0.13)) s.column(x, y, y + 1 + s.random.nextInt(2), z, "sugar_cane");
			else if (wet && chance(0.1)) s.set(x, y, z, "firefly_bush");
			else if (ground.equals("mud") && chance(0.06)) s.set(x, y, z, s.pick("brown_mushroom", "dead_bush", "moss_carpet"));
			else if (ground.equals("podzol") && chance(0.2)) s.set(x, y, z, s.pick("brown_mushroom", "red_mushroom", "fern", "fern"));
		});
		bloom(0.55, 0.45, isle, r + 12, "blue_orchid", "allium", "firefly_bush");
		vines(0.012, r + 9, 5);
	}
}
