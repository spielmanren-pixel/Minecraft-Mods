package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Deep jungle around an old step pyramid, with a brook, stone faces, and huts high up in giant trees. */
final class JungleMap extends Craft {
	private final int base, tiers, step = 2;

	JungleMap(Sketch s) {
		super(s);
		base = r < 30 ? 7 : r < 50 ? 10 : 13;
		tiers = r < 30 ? 3 : r < 50 ? 4 : 5;
	}

	private String old(int x, int y, int z) {
		double at = y + s.cloud(x, y, z, 4, 81) * 3;
		if (at < 1.5) return mix(x, y, z, "mossy_cobblestone", "mossy_stone_bricks", "tuff_bricks", "mossy_cobblestone", "moss_block");
		return mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "tuff_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "andesite");
	}

	void draw() {
		views(2.6);
		land((x, z, d) -> {
			double hills = (s.rough(x, z, 12, 1) + 0.3) * 3.6 * Sketch.smooth(Math.max(Math.abs(x), Math.abs(z)), base + 3, base + 9) * calm(x, z, 3, 9);
			return Math.max(0, hills) + ridge(x, z, d, 12);
		}, (x, y, z, steep) -> {
			if (steep > 1.7) return mix(x, y, z, "stone", "mossy_cobblestone", "tuff", "mossy_cobblestone");
			double n = s.noise(x, z, 7, 4);
			return n > 0.45 ? "podzol" : n < -0.4 ? "moss_block" : "grass_block";
		}, (x, y, z) -> y < -13 ? fade((-y - 13) / 8.0, "tuff", "deepslate") : mix(x, y, z, "stone", "tuff", "mossy_cobblestone", "stone"));
		double[][] brook = streamline(base + 5 + r * 0.06, 2.2);
		river(brook, r < 30 ? 1.5 : 2.1, -1, "water", new String[] {"mud", "gravel", "clay", "moss_block"}, new String[] {"moss_block", "mossy_cobblestone", "mud", "grass_block", "gravel"});
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.TAU * i / s.players, bend = r * 0.05;
			double[][] path = {{p[0], p[1]}, {p[0] * 0.7 - Math.sin(a) * bend, p[1] * 0.7 + Math.cos(a) * bend}, {Math.cos(a) * (base + 3), Math.sin(a) * (base + 3)}};
			trail(path, 1.5, "mossy_cobblestone", "coarse_dirt", "mossy_stone_bricks", "mossy_cobblestone", "cobblestone", "moss_block");
			for (double[] w : wet(path, 1.4)) log(w);
		}
		pyramid();
		huts();
		faces();
		trees();
		smallThings(brook);
		bloom(0.62, 0.45, base + 2, r + 12, "blue_orchid", "allium", "poppy", "orange_tulip");
		waterfall();
		hang(0.05, r + 9, 5, "vine[north=true]", 5);
		vines(0.028, r + 6, 4);
		s.glow(8, 4, 10);
	}

	/** A trunk that fell over the water. */
	private void log(double[] w) {
		double length = Math.hypot(w[2] - w[0], w[3] - w[1]), dx = (w[2] - w[0]) / length, dz = (w[3] - w[1]) / length;
		String axis = Math.abs(dx) > Math.abs(dz) ? "x" : "z";
		for (double along = -1; along <= length + 1; along += 0.4) for (double side = -1; side <= 1; side += 0.5) {
			int x = (int) Math.round(w[0] + dx * along - dz * side), z = (int) Math.round(w[1] + dz * along + dx * side);
			if (s.floor(x, z) >= 0 && s.solid(x, -1, z)) continue;
			s.set(x, -1, z, "jungle_log[axis=" + axis + "]");
			if (chance(0.12)) s.set(x, 0, z, chance(0.5) ? "moss_carpet" : "brown_mushroom");
			s.floor(x, z, 0);
		}
	}

	/** Steps on all four sides, a passage through the bottom, and a temple on top. */
	private void pyramid() {
		for (int tier = 0; tier < tiers; tier++) {
			int half = base - tier * 2, y = tier * step;
			s.box(-half, y, -half, half, y + step - 1, half, (x, b, z) -> {
				int far = Math.max(Math.abs(x), Math.abs(z));
				if (far < half - 2) return b < 4 ? "stone" : "stone_bricks";
				boolean lip = b == y + step - 1;
				if (far == half && lip) {
					boolean ex = Math.abs(x) == half;
					return s.cloud(x, b, z, 4, 82) > 0.35 ? "moss_block" : ex && Math.abs(z) == half ? "chiseled_stone_bricks" : Math.floorMod(ex ? z : x, 4) == 0 ? "red_terracotta" : old(x, b, z);
				}
				return old(x, b, z);
			});
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) s.floor(x, z, y + step);
			// Moss and small plants on every ledge.
			s.ring(half - 2, half * 1.5, (x, z, d) -> {
				if (Math.max(Math.abs(x), Math.abs(z)) != half || !s.empty(x, y + step, z) || !chance(0.34)) return;
				s.set(x, y + step, z, s.pick("moss_carpet", "fern", "moss_carpet", "short_grass", "stone_brick_slab"));
			});
		}
		int top = tiers * step;
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			for (int y = 0; y < top; y++) for (int w = -2; w <= 2; w++) {
				int z = base + top - tiers * 2 + 1 - y - (top - tiers * 2);
				int out = base + 1 - y;
				if (Math.abs(w) == 2) {
					// Stone snakes on both sides of the steps.
					for (int b = Math.max(0, y - 1); b <= y + 1; b++) p.set(w, b, out, old(p.atX(w, out), b, p.atZ(w, out)));
					p.set(w, y + 1, out, y == 0 ? "chiseled_tuff" : "mossy_stone_brick_slab");
					p.clear(w, y + 2, out);
				} else {
					for (int b = 0; b < y; b++) p.set(w, b, out, old(p.atX(w, out), b, p.atZ(w, out)));
					p.set(w, y, out, stairs(chance(0.4) ? "mossy_stone_brick" : "stone_brick", "north"));
					for (int b = y + 1; b < y + 4; b++) p.clear(w, b, out);
				}
			}
			for (int w = -2; w <= 2; w++) for (int out = base - 2 * (tiers - 1); out > base + 1 - top; out--) if (out > base - 2 * tiers + 2) p.clear(w, top, out);
			for (int a : new int[] {-3, 3}) {
				p.set(a, 0, base + 2, "chiseled_stone_bricks");
				p.set(a, 1, base + 2, "mossy_stone_brick_wall");
				p.set(a, 2, base + 2, "campfire");
			}
		}
		// The passage, two ways that cross under the middle.
		if (tiers > 2) {
			for (int side = 0; side < 4; side++) {
				Place p = new Place(0, 0, 0, side);
				for (int z = 0; z <= base + 1; z++) for (int x = 3; x <= 4; x++) {
					if (base - (z > 0 ? 0 : 0) < x) continue;
					for (int y = 0; y < 3; y++) p.clear(x, y, z);
					if (z % 4 == 2) p.set(x == 3 ? 3 : 4, 2, z, "lantern[hanging=true]");
				}
				p.set(3, 2, base + 1, null == null ? "light[level=1]" : "");
			}
			s.box(-2, 0, -2, 2, 2, 2, (x, y, z) -> "");
			for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.max(Math.abs(x), Math.abs(z)) < 5) for (int y = 0; y < 3; y++) if (Math.max(Math.abs(x), Math.abs(z)) < 3 || "".equals(s.get(x, y, z))) s.clear(x, y, z);
			for (int[] c : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) s.column(c[0], 0, 2, c[1], "chiseled_tuff");
			s.set(0, 0, 0, "gold_block");
			s.set(0, 1, 0, "decorated_pot");
			s.set(1, 0, 0, "raw_gold_block");
			s.set(0, 0, 1, "gilded_blackstone");
			s.light(0, 2, 0, 12);
		}
		temple(top);
		s.take(0, 0, base * 1.42);
		s.heart = top;
	}

	/** A small house of stone, open on all sides, with a crest on its roof. */
	private void temple(int top) {
		int w = r < 30 ? 2 : 3;
		for (int a : new int[] {-w, w}) for (int c : new int[] {-w, w}) {
			s.column(a, top, top + 3, c, "tuff_bricks");
			s.set(a, top + 1, c, "chiseled_tuff_bricks");
			s.set(a, top + 4, c, "chiseled_stone_bricks");
		}
		if (w > 2) for (int side = 0; side < 4; side++) {
			Place p = new Place(0, top, 0, side);
			for (int x : new int[] {-2, 2}) {
				p.column(x, 0, 2, w, "mossy_stone_bricks");
				p.set(x, 3, w, "red_terracotta");
			}
			for (int x = -1; x <= 1; x++) p.set(x, 3, w, x == 0 ? "chiseled_stone_bricks" : under("stone_brick", x > 0 ? "east" : "west"));
		}
		s.box(-w - 1, top + 4, -w - 1, w + 1, top + 4, w + 1, (x, y, z) -> {
			boolean rim = Math.max(Math.abs(x), Math.abs(z)) == w + 1;
			return rim ? Math.floorMod(x + z, 3) == 0 ? "red_terracotta" : "tuff_bricks" : "stone_bricks";
		});
		s.box(-w, top + 5, -w, w, top + 5, w, (x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == w ? stairs("mossy_stone_brick", facing(Math.abs(x) == w ? -x : 0, Math.abs(x) == w ? 0 : -z)) : "moss_block");
		// The crest, with a face that looks both ways.
		for (int x = -w; x <= w; x++) for (int y = 0; y < 5; y++) {
			if (Math.abs(x) + y > w + 3) continue;
			boolean eye = y == 2 && Math.abs(x) == 1, mouth = y == 0 && Math.abs(x) < 2;
			s.set(x, top + 6 + y, 0, eye ? "gold_block" : mouth ? "black_terracotta" : Math.abs(x) == w || y == 4 ? "red_terracotta" : y == 3 ? "cyan_terracotta" : "tuff_bricks");
		}
		s.set(0, top + 11, 0, "gold_block");
		s.set(0, top + 3, 0, "lantern[hanging=true]");
		s.box(-w, top - 1, -w, w, top - 1, w, (x, y, z) -> (x + z & 1) == 0 ? "tuff_bricks" : "mossy_stone_bricks");
		s.set(0, top - 1, 0, "gold_block");
	}

	// Trees

	/** Taller than everything, with roots like walls and a roof of leaves in layers. */
	private void titan(double x, int y, double z, double height, double crown) {
		double turn = between(0, Math.TAU), lean = between(0, Math.TAU);
		double tx = x + Math.cos(lean) * 1.6, tz = z + Math.sin(lean) * 1.6;
		limb(new double[][] {{x, y - 2, z}, {x + Math.cos(lean) * 0.4, y + height * 0.5, z + Math.sin(lean) * 0.4}, {tx, y + height - 1, tz}}, 1.75, 1.1, "jungle_wood");
		for (int i = 0; i < 6; i++) {
			double a = turn + Math.TAU * i / 6 + between(-0.2, 0.2), far = between(2.8, 4.4);
			for (double out = 1; out <= far; out += 0.5) {
				int px = (int) Math.round(x + Math.cos(a) * out), pz = (int) Math.round(z + Math.sin(a) * out), up = (int) Math.round(4.6 * Math.pow(1 - out / (far + 0.4), 1.5));
				int floor = s.floor(px, pz);
				for (int b = Math.min(floor, y) - 1; b <= Math.max(floor, y + up); b++) if (!s.solid(px, b, pz) || b >= floor) s.set(px, b, pz, "jungle_wood");
			}
		}
		clump(tx, y + height + 0.5, tz, crown * 0.62, crown * 0.34, "jungle", "jungle", "oak");
		for (int i = 0; i < 7; i++) {
			double a = turn + Math.TAU * i / 7 + between(-0.25, 0.25), reach = crown * between(0.62, 0.95), from = height * between(0.6, 0.78), to = height * between(0.8, 1);
			double ex = x + Math.cos(a) * reach, ez = z + Math.sin(a) * reach;
			limb(new double[][] {{x, y + from, z}, {(x + ex) / 2, y + from + (to - from) * 0.6, (z + ez) / 2}, {ex, y + to, ez}}, 0.8, 0.4, "jungle_wood");
			clump(ex, y + to + 0.4, ez, crown * between(0.34, 0.46), crown * 0.2, "jungle", "jungle", "oak");
		}
	}

	/** Giants with a hut around the trunk, and rope bridges from one to the next. */
	private void huts() {
		int want = r < 30 ? 3 : r < 50 ? 5 : 8;
		List<double[]> spots = new ArrayList<>();
		double way = (base + 3 + r * 0.92) / 2 + (r < 30 ? 1 : 0);
		double turn = Math.PI / s.players + between(-0.1, 0.1);
		for (int i = 0; i < want; i++) for (int attempt = 0; attempt < 24; attempt++) {
			double a = turn + Math.TAU * (i + (attempt / 8) * 0.12 * (attempt % 2 == 0 ? 1 : -1)) / want, d = way + (attempt % 5 - 2) * 1.2;
			int[] p = s.polar(a, d);
			if (!s.free(p[0], p[1], r < 30 ? 3 : 4.4) || s.floor(p[0], p[1]) < 0 || d > r - 4) continue;
			spots.add(new double[] {p[0], p[1], a});
			s.take(p[0], p[1], 4.6);
			break;
		}
		int up = 8;
		for (double[] at : spots) {
			int x = (int) at[0], z = (int) at[1], y = s.floor(x, z);
			titan(x, y, z, between(17, 19.5) - y * 0.5, r < 30 ? 6.5 : 8.2);
			hut(x, z, y, up);
		}
		for (int i = 0; i < spots.size() && spots.size() > 1; i++) {
			double[] a = spots.get(i), b = spots.get((i + 1) % spots.size());
			double far = Math.hypot(b[0] - a[0], b[1] - a[1]);
			if (far > 34 || spots.size() == 2 && i == 1) continue;
			double dx = (b[0] - a[0]) / far, dz = (b[1] - a[1]) / far;
			hangingBridge(a[0] + dx * 4.6, up + 0.0, a[1] + dz * 4.6, b[0] - dx * 4.6, up, b[1] - dz * 4.6, 0, far * 0.055, "jungle", true);
		}
	}

	private void hut(int x, int z, int y, int up) {
		s.around(x, z, 1.2, 4.7, (a, c, d) -> {
			if (s.solid(a, up - 1, c)) return;
			boolean rim = d > 3.9;
			s.set(a, up - 1, c, rim ? "stripped_jungle_wood" : (a + c) % 3 == 0 ? "bamboo_planks" : "jungle_planks");
			if (rim && !(a == x || c == z)) s.set(a, up, c, "jungle_fence");
			for (int b = up + (rim ? 1 : 0); b < up + 4; b++) if (!s.solid(a, b, c)) s.clear(a, b, c);
		});
		s.around(x, z, 4.7, 5.4, (a, c, d) -> {
			if (chance(0.3) && s.empty(a, up - 1, c)) s.set(a, up - 1, c, "jungle_leaves[persistent=true]");
		});
		// Posts and a roof of straw.
		for (int[] c : new int[][] {{-3, -2}, {3, -2}, {-3, 2}, {3, 2}, {-2, 3}, {2, 3}, {-2, -3}, {2, -3}}) if (Math.abs(c[0]) > 2) s.column(x + c[0], up, up + 2, z + c[1], "jungle_fence");
		for (int row = 0; row < 4; row++) {
			double wide = 5.2 - row * 1.15;
			int fy = up + 3 + row;
			s.around(x, z, wide - 1.8, wide, (a, c, d) -> {
				if (!s.solid(a, fy, c)) s.set(a, fy, c, chance(0.12) ? "bamboo_mosaic" : "hay_block" + (chance(0.5) ? "[axis=x]" : "[axis=z]"));
			});
		}
		s.set(x + 2, up + 2, z + 2, "lantern[hanging=true]");
		s.set(x + 2, up + 3, z + 2, "hay_block");
		s.set(x - 2, up, z + 2, "barrel[facing=up]");
		s.set(x - 2, up + 2, z - 2, "lantern[hanging=true]");
		s.set(x - 2, up + 3, z - 2, "hay_block");
		// Ladders on the side that's away from the middle, and on the other one.
		for (int[] side : new int[][] {{0, 1}, {0, -1}}) {
			int lz = z + side[1] * 3, floor = s.floor(x, lz);
			for (int b = floor; b < up; b++) {
				s.set(x, b, z + side[1] * 2, "jungle_log");
				s.set(x, b, lz, "ladder[facing=" + facing(0, side[1]) + "]");
			}
			s.clear(x, up, lz);
			s.clear(x, up + 1, lz);
		}
	}

	/** Huge heads of stone that nobody looked after. */
	private void faces() {
		int want = r < 30 ? 1 : r < 50 ? 3 : 5;
		for (int i = 0, made = 0; i < 80 && made < want; i++) {
			int[] at = s.polar(s.random.nextDouble() * Math.TAU, between(base + 7, r - 3));
			if (!s.free(at[0], at[1], 3) || s.floor(at[0], at[1]) < 0) continue;
			int y = s.floor(at[0], at[1]) - 1;
			Place p = new Place(at[0], y, at[1], lookIn(at[0], at[1]));
			shape(at[0] - 4, y, at[1] - 4, at[0] + 4, y + 7, at[1] + 4, (x, b, z) -> {
				double u = (b - y - 3) / 3.9;
				return 1 - Math.pow((x - at[0]) / 2.9, 2) * 0.9 - Math.pow((z - at[1]) / 2.9, 2) * 0.9 - u * u * u * u - Math.abs(s.cloud(x, b, z, 3, 83)) * 0.15;
			}, this::old);
			for (int side : new int[] {-1, 1}) {
				p.set(side, 4, 3, "black_terracotta");
				p.set(side, 5, 3, "mossy_stone_brick_stairs[facing=north,half=top]");
				p.set(side * 2, 5, 3, "mossy_stone_brick_slab[type=bottom]");
				p.set(side, 1, 3, "tuff_bricks");
				p.set(side * 3, 3, 0, "chiseled_tuff");
			}
			p.set(0, 5, 3, "stone_bricks");
			p.set(0, 4, 3, "stone_bricks");
			p.set(0, 3, 3, "stone_bricks");
			p.set(0, 3, 4, stairs("mossy_stone_brick", "north"));
			p.set(0, 2, 3, "mossy_stone_brick_stairs[facing=north,half=top]");
			for (int a = -1; a <= 1; a++) p.set(a, 1, 3, "black_terracotta");
			for (int a = -1; a <= 1; a++) if (p.empty(a, 7, 0)) p.set(a, 7, 0, chance(0.5) ? "moss_carpet" : "fern");
			s.take(at[0], at[1], 3.6);
			made++;
		}
	}

	private void trees() {
		s.spread(r < 30 ? 62 : 74, 2, base + 5, r - 1, (x, y, z) -> {
			if (y < 0) return;
			switch (s.random.nextInt(7)) {
				case 0, 1 -> tree(x, y, z, "jungle", between(9, 13), between(3.8, 5), 0.5, 5, 3);
				case 2 -> palmTree(x, y, z, between(7, 10));
				case 3 -> stalks(x, z);
				case 4 -> boulder(x, y, z, 1.8, 1.6, (a, b, c) -> mix(a, b, c, "mossy_cobblestone", "stone", "moss_block", "tuff"));
				default -> {
					for (int i = 0; i < 4; i++) shrub(x + s.random.nextInt(4) - 2, y, z + s.random.nextInt(4) - 2, between(1.1, 1.8), "jungle", "azalea", "oak");
				}
			}
		});
		for (int i = 0; i < r * 4; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 3.5, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y > 12 || !s.free(p[0], p[1], 2.3) || !s.solid(p[0], y - 1, p[1])) continue;
			tree(p[0], y, p[1], "jungle", Math.min(between(8, 14), 25 - y), between(3.4, 5), 0.48, 5, 3);
			s.take(p[0], p[1], 2.6);
		}
	}

	private void stalks(int x, int z) {
		s.around(x, z, -1, 2.4, (a, c, d) -> {
			int y = s.floor(a, c);
			if (!chance(0.5) || !s.empty(a, y, c) || !s.solid(a, y - 1, c)) return;
			int tall = 7 + s.random.nextInt(7);
			s.set(a, y - 1, c, "podzol");
			for (int up = 0; up < tall; up++) s.add(a, y + up, c, "bamboo[age=1,leaves=" + (up > tall - 3 ? "large" : up > tall - 5 ? "small" : "none") + "]");
		});
	}

	private void smallThings(double[][] brook) {
		// Broken arches of something that was even older.
		s.spread(420, 2.6, base + 6, r - 3, (x, y, z) -> {
			if (y < 0) return;
			Place p = new Place(x, y, z, s.random.nextInt(4));
			int tall = 4 + s.random.nextInt(2);
			p.column(-2, -1, tall, 0, "mossy_stone_bricks");
			p.column(2, -1, tall - s.random.nextInt(3), 0, "stone_bricks");
			p.set(-2, tall + 1, 0, "chiseled_stone_bricks");
			p.set(-1, tall, 0, under("mossy_stone_brick", "west"));
			p.set(-1, tall + 1, 0, "mossy_stone_brick_slab");
			p.set(1, 0, 1, "cracked_stone_bricks");
			p.set(3, 0, 1, "mossy_stone_brick_slab");
			p.set(-3, 0, 0, stairs("stone_brick", "east"));
		});
		// Large leaves and lilies along the water.
		s.disc(r, (x, z, d) -> {
			if (s.floor(x, z) != -1 || !s.empty(x, -1, z)) return;
			boolean water = "water".equals(s.get(x, -2, z));
			if (water && chance(0.13)) s.set(x, -1, z, "lily_pad");
			else if (!water && chance(0.16)) s.set(x, -1, z, "big_dripleaf[facing=" + s.pick(NAMES) + "]");
			else if (!water && chance(0.12)) s.set(x, -1, z, "firefly_bush");
		});
		s.sprinkle(0.012, base + 3, r, (x, y, z) -> s.set(x, y, z, s.pick("melon", "flowering_azalea", "azalea", "moss_block")));
	}

	/** Water that comes down from the hills behind the map. */
	private void waterfall() {
		for (int i = 0; i < 2; i++) {
			double a = Math.TAU * (i + between(0.1, 0.4)) / 2 + 0.6;
			for (double off = -1.6; off <= 1.6; off += 0.5) {
				int last = -1;
				for (double d = r + 9; d > r + 1; d -= 0.5) {
					int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * off), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * off), y = s.floor(x, z);
					if (y < 1) break;
					s.set(x, y - 1, z, "water");
					for (int up = y; up < last; up++) s.set(x, up, z, "water[level=8]");
					last = y;
				}
			}
		}
	}
}
