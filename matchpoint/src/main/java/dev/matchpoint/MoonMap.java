package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Gray dust, deep craters and a black sky, with a base under glass, a rocket, and somebody who landed badly. */
final class MoonMap extends Craft {
	private record Crater(double x, double z, double size, double deep) {
	}

	private final List<Crater> craters = new ArrayList<>();
	private final double base;

	MoonMap(Sketch s) {
		super(s);
		base = r < 30 ? 6.4 : r < 50 ? 8.4 : 11;
		deep = 20;
		int want = r < 30 ? 9 : r < 50 ? 17 : 38;
		for (int i = 0; i < 2500 && craters.size() < want; i++) {
			double size = craters.size() < want / 3 ? between(5.5, 8.5) : between(2.4, 4.5);
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(base + size + 3, r + 7));
			boolean room = s.toStart(p[0], p[1]) > size + 3.5;
			for (Crater c : craters) room &= Math.hypot(c.x - p[0], c.z - p[1]) > (c.size + size) * 0.92;
			if (room) craters.add(new Crater(p[0], p[1], size, size * between(0.36, 0.5)));
		}
	}

	private double dust(int x, int z, double d) {
		double h = Math.max(-0.5, s.rough(x, z, 14, 231) * 2.6 + 0.4) * Sketch.smooth(d, base + 2, base + 8) * calm(x, z, 3, 9);
		for (Crater c : craters) {
			double far = Math.hypot(x - c.x, z - c.z) / (c.size * (1 + 0.09 * s.noise(x, z, 3, 232)));
			if (far > 2.2) continue;
			// A bowl with a rim that got thrown up around it.
			double bowl = far < 1 ? -c.deep * (1 - Math.pow(far, 2.4)) : 0, rim = c.deep * 0.5 * Math.exp(-Math.pow((far - 1.04) / 0.26, 2));
			h = h * (far < 1 ? Math.pow(far, 2) : 1) + bowl + rim;
		}
		return h;
	}

	void draw() {
		views(2);
		land((x, z, d) -> dust(x, z, d) + ridge(x, z, d, 8), (x, y, z, steep) -> {
			double n = s.noise(x, z, 7, 233) + y * 0.12;
			return n > 0.55 ? "calcite" : n > 0.15 ? "diorite" : n < -0.6 ? "tuff" : s.cloud(x, y, z, 3, 234) > 0.55 ? "smooth_stone" : "andesite";
		}, (x, y, z) -> y > -4 ? mix(x, y, z, "andesite", "stone", "diorite", "andesite") : mix(x, y, z, "stone", "tuff", "andesite", "deepslate", "stone"));
		for (int i = 0; i < s.players; i++) landing(i);
		station();
		rocket();
		saucer();
		things();
		earth();
		s.glow(6, 4, 14);
		// The hills behind the edge get some of it too.
		for (double d = r; d < r + 13; d += 5) for (int i = 0; i < Math.TAU * d / 6; i++) {
			int[] p = s.polar(i * 6 / d, d);
			s.light(p[0], s.floor(p[0], p[1]) + 3, p[1], 13);
		}
	}

	/** A plate with lamps in its corners, and the capsule somebody came in. */
	private void landing(int i) {
		int[] p = s.start(i);
		double a = Math.atan2(p[1], p[0]);
		s.around(p[0], p[1], -1, 3.6, (x, z, d) -> {
			s.open(x, z, 0);
			for (int y = s.floor(x, z); y < 0; y++) s.set(x, y, z, "andesite");
			s.set(x, -1, z, d > 3 ? "light_gray_concrete" : Math.abs(d - 2.1) < 0.5 ? "orange_concrete" : d < 0.8 ? "white_concrete" : "gray_concrete");
			s.floor(x, z, 0);
		});
		for (int k = 0; k < 4; k++) s.set((int) Math.round(p[0] + Math.cos(a + Math.PI / 4 + Math.PI / 2 * k) * 3), -1, (int) Math.round(p[1] + Math.sin(a + Math.PI / 4 + Math.PI / 2 * k) * 3), "sea_lantern");
		int x = (int) Math.round(p[0] + Math.cos(a) * 6.4), z = (int) Math.round(p[1] + Math.sin(a) * 6.4);
		if (Math.hypot(x, z) < r + 6) capsule(x, Math.max(0, s.floor(x, z)), z, new String[] {"orange", "light_blue", "red", "yellow", "lime", "magenta"}[i % 6]);
		s.take(p[0], p[1], 4);
	}

	/** Four legs, gold foil, and a round cabin with a window. */
	private void capsule(int x, int y, int z, String color) {
		Place p = new Place(x, y, z, lookIn(x, z));
		for (int a : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) {
			int f = s.floor(p.atX(a, c), p.atZ(a, c)) - y;
			for (int b = Math.min(0, f); b < 2; b++) p.set(a, b, c, "iron_bars");
			p.set(a, Math.min(0, f), c, "smooth_stone_slab");
			p.set(a - Integer.signum(a), 2, c - Integer.signum(c), "gold_block");
		}
		tower(x, z, 1.6, 1.6, y + 2, y + 2, (a, b, c) -> "gold_block");
		tower(x, z, 1.9, 1.9, y + 3, y + 3, (a, b, c) -> "yellow_terracotta");
		for (int up = 4; up < 8; up++) {
			double w = up == 4 ? 2.3 : up == 5 ? 2.3 : up == 6 ? 1.7 : 0.9;
			String paint = up == 6 ? color + "_concrete" : "white_concrete";
			tower(x, z, w, w, y + up, y + up, (a, b, c) -> paint);
		}
		p.set(0, 5, 2, "black_stained_glass");
		p.set(-1, 5, 2, "black_stained_glass");
		p.set(1, 5, 2, "black_stained_glass");
		p.set(0, 8, 0, "lightning_rod[facing=up]");
		p.set(0, 1, 0, "polished_blackstone");
		for (int b = 0; b < 4; b++) p.set(0, b, 3, b < 3 ? "ladder[facing=south]" : "iron_bars");
		for (int b = 0; b < 3; b++) p.set(0, b, 2, b == 2 ? "gold_block" : "iron_bars");
		s.take(x, z, 3.2);
	}

	/** A round house of glass with a frame, and nothing but dust around it. */
	private void bubble(double cx, int floor, double cz, double wide, String frame, String glass) {
		int reach = (int) Math.ceil(wide) + 1;
		for (int x = (int) cx - reach; x <= cx + reach; x++) for (int z = (int) cz - reach; z <= cz + reach; z++) {
			double d = Math.hypot(x - cx, z - cz);
			if (d > wide + 0.4) continue;
			s.open(x, z, floor);
			for (int y = Math.min(s.floor(x, z), floor) - 1; y < floor; y++) s.set(x, y, z, "smooth_stone");
			s.set(x, floor - 1, z, d > wide - 0.8 ? "light_gray_concrete" : d > wide - 1.9 ? "white_concrete" : (x + z & 1) == 0 ? "smooth_quartz" : "light_gray_concrete");
			s.floor(x, z, floor);
		}
		int ribs = wide > 6 ? 12 : 8;
		dome(cx, floor - 0.4, cz, wide + 0.3, wide * 0.86, 1.05, (x, y, z) -> {
			double rib = Math.abs(Math.IEEEremainder(Math.atan2(z - cz, x - cx), Math.TAU / ribs)) * Math.hypot(x - cx, z - cz);
			boolean ring = y == floor || y == floor + (int) (wide * 0.45) || y >= floor + (int) (wide * 0.8);
			return rib < 0.55 || ring ? frame : glass;
		});
	}

	/** A door through a dome, with a frame and a light over it. */
	private void lock(Place p, int from, int to) {
		for (int z = from; z <= to; z++) for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++) {
			boolean wall = Math.abs(x) == 2 || y == 3;
			if (Math.abs(x) == 2 && y == 3) continue;
			if (wall) p.set(x, y, z, z % 2 == 0 ? "white_concrete" : y == 1 ? "light_blue_stained_glass" : "white_concrete");
			else p.clear(x, y, z);
			if (y == 0 && !wall) {
				p.set(x, -1, z, x == 0 ? "yellow_concrete" : "gray_concrete");
				p.floor(x, z, x, z, 0);
			}
		}
		for (int x = -1; x <= 1; x++) p.set(x, 3, to, x == 0 ? "sea_lantern" : "orange_concrete");
	}

	private void station() {
		bubble(0, 0, 0, base, "white_concrete", "light_blue_stained_glass");
		int edge = (int) Math.round(base);
		for (int side = 0; side < 4; side++) lock(new Place(0, 0, 0, side), edge - 1, edge + 2);
		// Inside: a garden in rings, and a core that keeps everyone warm.
		s.disc(base - 1.5, (x, z, d) -> {
			boolean way = Math.abs(x) < 2 || Math.abs(z) < 2;
			if (way) {
				s.set(x, -1, z, x == 0 || z == 0 ? "light_blue_concrete" : "white_concrete");
				return;
			}
			if (d > base - 2.6 || d < 2.6) return;
			s.set(x, -1, z, "moss_block");
			if (chance(0.6)) s.set(x, 0, z, s.pick("short_grass", "fern", "azalea", "flowering_azalea", "blue_orchid", "allium", "short_grass"));
		});
		int t = (int) Math.round(base * 0.52);
		for (int a : new int[] {-t, t}) for (int c : new int[] {-t, t}) {
			s.set(a, -1, c, "grass_block");
			tree(a, 0, c, a * c > 0 ? "cherry" : "oak", base * 0.42, base * 0.24, 0.6, 3, 0);
		}
		s.set(0, -1, 0, "sea_lantern");
		for (int[] side : SIDES) s.set(side[0], -1, side[1], "gold_block");
		int top = (int) Math.round(base * 0.86);
		while (top > 2 && s.empty(0, top, 0)) top--;
		s.set(0, top - 1, 0, "sea_lantern");
		s.take(0, 0, base + 4);
		// Small ones around it, joined by tubes.
		int more = r < 30 ? 1 : r < 50 ? 3 : 5;
		for (int i = 0, made = 0; i < 700 && made < more; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(base + 9, r - 6));
			double w = between(3.6, 4.6);
			if (!s.free(p[0], p[1], w + 1) || s.toStart(p[0], p[1]) < w + 6) continue;
			int floor = Math.max(0, s.floor(p[0], p[1]));
			boolean mine = false;
			for (Crater c : craters) mine |= Math.hypot(c.x - p[0], c.z - p[1]) < c.size + w * 0.4;
			if (mine) continue;
			bubble(p[0], floor, p[1], w, "white_concrete", made % 2 == 0 ? "orange_stained_glass" : "lime_stained_glass");
			Place q = new Place(p[0], floor, p[1], lookIn(p[0], p[1]));
			lock(q, (int) w - 1, (int) w + 1);
			lock(new Place(p[0], floor, p[1], q.turn + 2), (int) w - 1, (int) w + 1);
			if (made % 2 == 0) {
				q.set(-2, 0, -1, "smithing_table");
				q.set(-2, 0, 0, "blast_furnace[facing=east,lit=true]");
				q.set(2, 0, 0, "barrel[facing=up]");
				q.set(2, 0, -1, "crafting_table");
				q.set(2, 1, 0, "end_rod[facing=up]");
			} else for (int a : new int[] {-2, 2}) for (int c = -1; c <= 1; c++) {
				q.set(a, -1, c, "farmland[moisture=7]");
				q.set(a, 0, c, s.pick("wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"));
			}
			s.light(p[0], floor + 3, p[1], 14);
			s.take(p[0], p[1], w + 2);
			made++;
		}
	}

	/** White and red, taller than everything else, and ready to go. */
	private void rocket() {
		for (int i = 0; i < 1200; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(base + 8, r - 5));
			if (!s.free(p[0], p[1], 5) || s.toStart(p[0], p[1]) < 11) continue;
			boolean mine = false;
			for (Crater c : craters) mine |= Math.hypot(c.x - p[0], c.z - p[1]) < c.size + 3;
			if (mine) continue;
			int x = p[0], z = p[1], y = Math.max(0, s.floor(x, z)), tall = r < 30 ? 15 : 19;
			s.around(x, z, -1, 5.4, (a, c, d) -> {
				s.open(a, c, y);
				for (int b = Math.min(s.floor(a, c), y) - 1; b < y; b++) s.set(a, b, c, "smooth_stone");
				s.set(a, y - 1, c, d > 4.7 ? "yellow_concrete" : d > 3.8 ? "black_concrete" : "gray_concrete");
				s.floor(a, c, y);
			});
			for (int up = 2; up < tall; up++) {
				double t = (double) up / tall, w = up == 2 ? 1.5 : t < 0.62 ? 2.4 : 2.4 * Math.sqrt(Math.max(0, 1 - Math.pow((t - 0.62) / 0.4, 2)));
				int fu = up;
				tower(x, z, w, w, y + up, y + up, (a, b, c) -> fu == 2 ? "gray_concrete" : fu > tall * 0.8 || fu == 6 || fu == 7 ? "red_concrete" : fu == (int) (tall * 0.55) ? "light_gray_concrete" : "white_concrete");
			}
			s.set(x, y + tall, z, "red_concrete");
			s.set(x, y + tall + 1, z, "lightning_rod[facing=up]");
			for (int[] side : SIDES) {
				for (int out = 2; out <= 4; out++) for (int up = 0; up < 8; up++) if (up < 9 - out * 2 + 1 && up >= (out == 4 ? 0 : out - 2) + (out == 2 ? 2 : 0)) s.set(x + side[0] * out, y + up, z + side[1] * out, out == 4 || up == 0 ? "red_concrete" : "red_terracotta");
				s.set(x + side[0] * 2, y + tall / 2 + 1, z + side[1] * 2, "light_blue_stained_glass");
				s.set(x + side[0] * 2, y + tall / 2 + 2, z + side[1] * 2, "sea_lantern");
			}
			s.set(x, y + 1, z, "magma_block");
			// The tower beside it, with a ladder and an arm.
			for (int up = 0; up < tall - 4; up++) {
				for (int a : new int[] {4, 6}) for (int c : new int[] {-1, 1}) if (Math.hypot(x + a, z + c) < r + 1) s.set(x + a, y + up, z + c, up % 4 == 3 ? "red_concrete" : "iron_bars");
				s.set(x + 5, y + up, z, "polished_andesite");
				s.set(x + 5, y + up, z + 1, "ladder[facing=south]");
			}
			for (int a = 3; a <= 5; a++) s.set(x + a, y + tall - 6, z - 1, "red_concrete");
			s.take(x, z, 7);
			return;
		}
	}

	/** Not one of ours, and not in one piece either. */
	private void saucer() {
		Crater best = null;
		for (Crater c : craters) if (Math.hypot(c.x, c.z) < r - 4 && (best == null || c.size > best.size) && s.toLane(c.x, c.z) > 5) best = c;
		if (best == null) return;
		double cx = best.x, cz = best.z, cy = s.floor((int) cx, (int) cz) + 3, tilt = 0.32, way = between(0, Math.TAU), w = Math.min(6.4, best.size * 0.95);
		shape(cx - w - 1, cy - 5, cz - w - 1, cx + w + 1, cy + 7, cz + w + 1, (x, y, z) -> {
			double along = (x - cx) * Math.cos(way) + (z - cz) * Math.sin(way), up = y - cy - along * tilt, d = Math.hypot(x - cx, z - cz);
			double disc = 1 - Math.pow(d / w, 2) - Math.pow(up / 1.7, 2), cabin = 1 - Math.pow(d / (w * 0.48), 2) - Math.pow((up - 1) / (w * 0.5), 2);
			return Math.max(disc, up > 0 ? cabin : 0);
		}, (x, y, z) -> {
			double along = (x - cx) * Math.cos(way) + (z - cz) * Math.sin(way), up = y - cy - along * tilt, d = Math.hypot(x - cx, z - cz);
			if (up > 1.2) return "lime_stained_glass";
			if (d < w * 0.36 && up > -0.5) return "verdant_froglight";
			if (Math.abs(up) < 0.6 && d > w - 1.4) return Math.floorMod((int) Math.floor(Math.atan2(z - cz, x - cx) / Math.TAU * 16 + 32), 2) == 0 ? "verdant_froglight" : "gray_concrete";
			return d > w * 0.75 ? "light_gray_concrete" : mix(x, y, z, "smooth_stone", "light_gray_concrete", "smooth_stone");
		});
		s.take(cx, cz, w);
		for (int i = 0; i < 5; i++) {
			int x = (int) Math.round(cx + between(-w - 3, w + 3)), z = (int) Math.round(cz + between(-w - 3, w + 3)), y = s.floor(x, z);
			if (s.toLane(x, z) > 1 && s.empty(x, y, z) && s.solid(x, y - 1, z)) s.set(x, y, z, s.pick("light_gray_concrete", "verdant_froglight", "smooth_stone_slab"));
		}
	}

	private void things() {
		s.spread(r < 30 ? 62 : 78, 2.2, base + 4, r - 2, (x, y, z) -> {
			Place p = new Place(x, y, z, s.random.nextInt(4));
			switch (s.random.nextInt(8)) {
				case 0 -> {
					// A car for the moon.
					for (int a : new int[] {-1, 1}) for (int c : new int[] {-2, 0, 2}) p.set(a * 2 - Integer.signum(a) + Integer.signum(a), 0, c, "black_concrete");
					p.box(-1, 1, -2, 1, 1, 2, (a, b, c) -> a == 0 ? "light_gray_concrete" : "white_concrete");
					p.set(-1, 2, 0, "quartz_stairs[facing=north]");
					p.set(1, 2, 0, "quartz_stairs[facing=north]");
					p.set(0, 2, 2, "iron_bars");
					p.set(0, 3, 2, "daylight_detector");
					p.set(-1, 2, -2, "lantern");
					p.set(1, 2, 2, "orange_concrete");
				}
				case 1 -> {
					// Panels that look at the sun.
					p.column(0, 0, 1, 0, "iron_bars");
					for (int a = -2; a <= 2; a++) for (int c = -1; c <= 1; c++) p.set(a, 2 + (c < 0 ? 1 : 0), c, a == 0 ? "light_gray_concrete" : c == 0 ? "blue_concrete" : (a & 1) == 0 ? "blue_stained_glass" : "blue_concrete");
				}
				case 2 -> {
					// Somebody is listening.
					p.column(0, 0, 2, 0, "polished_andesite");
					for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
						double d = Math.hypot(a, b);
						if (d > 2.4) continue;
						p.set(a, 5 + b, d > 1.6 ? 1 : 0, "white_concrete");
					}
					p.set(0, 5, 1, "iron_bars");
					p.set(0, 5, 2, "redstone_lamp[lit=true]");
				}
				case 3 -> {
					for (int i = 0; i < 4; i++) {
						int px = x + s.random.nextInt(3) - 1, pz = z + s.random.nextInt(3) - 1, py = s.floor(px, pz);
						while (s.solid(px, py, pz)) py++;
						if (py < y + 2) s.set(px, py, pz, s.pick("white_concrete", "orange_concrete", "light_gray_concrete", "barrel[facing=up]"));
					}
				}
				case 4 -> flag(x, y, z, 5, 4, "iron_bars", s.pick("red", "light_blue", "orange"), "white", s.pick("red", "blue", "yellow"));
				case 5 -> {
					// It fell from far away and still glows.
					boulder(x, y, z, 1.7, 1.5, (a, b, c) -> mix(a, b, c, "blackstone", "obsidian", "blackstone", "crying_obsidian"));
					for (int i = 0; i < 3; i++) limb(new double[][] {{x, y, z}, {x + between(-2, 2), y + between(2, 4), z + between(-2, 2)}}, 0.5, 0.4, "amethyst_block");
					s.light(x + 2, y + 2, z, 12);
				}
				default -> boulder(x, y, z, between(1.3, 2.4), between(1, 1.9), (a, b, c) -> mix(a, b, c, "andesite", "diorite", "stone", "calcite"));
			}
		});
		// Footprints, small stones, and dust in the bowls.
		s.sprinkle(0.02, base + 2, r + 9, (x, y, z) -> {
			if (s.toStart(x, z) > 2) s.set(x, y, z, s.pick("andesite_slab", "diorite_slab", "stone_button[face=floor]", "tuff_slab"));
		});
	}

	/** Home, a long way off. */
	private void earth() {
		double a = Math.PI / s.players + Math.PI * 0.5, d = r + 6, w = r < 30 ? 5 : 6.5, cx = Math.cos(a) * d, cz = Math.sin(a) * d, cy = 23 - (r < 30 ? 0 : 1);
		shape(cx - w - 1, cy - w - 1, cz - w - 1, cx + w + 1, cy + w + 1, cz + w + 1, (x, y, z) -> w * w - Math.pow(x - cx, 2) - Math.pow(y - cy, 2) - Math.pow(z - cz, 2), (x, y, z) -> {
			double near = Math.sqrt(Math.pow(x - cx, 2) + Math.pow(y - cy, 2) + Math.pow(z - cz, 2));
			if (near < w - 2.2) return near < w - 3.2 ? null : "sea_lantern";
			if (Math.abs(y - cy) > w - 1.4) return "white_concrete";
			double land = s.cloud(x, y, z, 3.4, 235);
			if (s.cloud(x, y * 1.6, z, 2.6, 236) > 0.42) return "white_stained_glass";
			return land > 0.12 ? land > 0.5 ? "yellow_terracotta" : "lime_concrete" : land > -0.05 ? "light_blue_concrete" : "blue_concrete";
		});
	}
}
