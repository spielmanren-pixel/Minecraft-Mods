package dev.matchpoint;

/** Inside of a stone egg as big as a hill: broken open on top, green at the bottom, and full of crystals. */
final class CrystalMap extends Craft {
	/** What a crystal is made of: its bright side, its dark side, what you can look through, and what shines in it. */
	private record Gem(String light, String dark, String glass, String core) {
	}

	private static final Gem[] GEMS = {
		new Gem("amethyst_block", "purple_concrete", "purple_stained_glass", "pearlescent_froglight"),
		new Gem("pink_concrete", "magenta_concrete", "pink_stained_glass", "pearlescent_froglight"),
		new Gem("light_blue_concrete", "cyan_concrete", "light_blue_stained_glass", "sea_lantern"),
		new Gem("smooth_quartz", "calcite", "white_stained_glass", "sea_lantern"),
		new Gem("amethyst_block", "purple_terracotta", "magenta_stained_glass", "pearlescent_froglight"),
	};

	CrystalMap(Sketch s) {
		super(s);
		deep = 19;
	}

	/** Where the wall begins at this height. It leans in the higher it gets. */
	private double wall(int x, int y, int z) {
		double a = angle(x, z);
		return r + 1.4 + s.cloud(Math.cos(a) * r * 0.9, y * 0.8, Math.sin(a) * r * 0.9, 7, 201) * 1.9 - Math.pow(Math.max(0, y - 7) / 18.0, 1.7) * (4 + r * 0.13);
	}

	/** How high the shell still stands here. */
	private double rim(int x, int z) {
		double a = angle(x, z);
		return 18 + s.noise(Math.cos(a) * 11, Math.sin(a) * 11, 5, 202) * 9 + s.noise(x, z, 3, 203) * 1.6;
	}

	void draw() {
		views(2.4);
		land((x, z, d) -> {
			double n = (s.rough(x, z, 12, 204) + 0.2) * 5;
			// Terraces, the way stone breaks.
			double step = Math.floor(n) + Sketch.smooth(n - Math.floor(n), 0.55, 1);
			return Math.max(0, step) * calm(x, z, 3, 8) * Sketch.smooth(d, 9, 13) + Sketch.smooth(d, r - 4, r + 2) * 3 * calm(x, z, 3, 8);
		}, (x, y, z, steep) -> {
			double n = s.noise(x, z, 6, 205);
			if (steep > 1.4) return mix(x, y, z, "smooth_basalt", "tuff", "calcite", "smooth_basalt");
			return n > 0.62 ? mix(x, y, z, "calcite", "diorite", "calcite") : n < -0.55 ? "tuff" : n < 0.12 ? "moss_block" : n < 0.28 ? "rooted_dirt" : "grass_block";
		}, (x, y, z) -> y > -3 ? mix(x, y, z, "calcite", "tuff", "calcite", "diorite") : y > -5 ? "amethyst_block" : y > -7 ? "calcite" : mix(x, y, z, "smooth_basalt", "deepslate", "smooth_basalt", "tuff"));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			double a = Math.atan2(p[1], p[0]), bend = r * 0.05 * (i % 2 == 0 ? 1 : -1);
			trail(new double[][] {{p[0], p[1]}, {p[0] * 0.62 - Math.sin(a) * bend, p[1] * 0.62 + Math.cos(a) * bend}, {Math.cos(a) * 5, Math.sin(a) * 5}}, 1.4, "calcite", "polished_diorite", "calcite", "tuff");
		}
		crown();
		pools();
		ramps();
		shell();
		clusters();
		lush();
		s.glow(8, 4, 10);
	}

	/**
	 * One crystal with six sides and a point.
	 *
	 * @param way which way it leans, and up how steep it stands, from 0 to a quarter turn
	 */
	private void crystal(double x, double y, double z, double way, double up, double length, double wide, Gem gem) {
		double ux = Math.cos(way) * Math.cos(up), uy = Math.sin(up), uz = Math.sin(way) * Math.cos(up);
		// Two directions across it.
		double ax = -Math.sin(way), az = Math.cos(way), bx = -Math.cos(way) * uy, by = Math.cos(up), bz = -Math.sin(way) * uy, spin = between(0, 1);
		double ex = x + ux * length, ey = y + uy * length, ez = z + uz * length;
		double pad = wide + 1;
		for (int px = (int) Math.floor(Math.min(x, ex) - pad); px <= Math.max(x, ex) + pad; px++) for (int py = (int) Math.floor(Math.min(y, ey) - pad); py <= Math.max(y, ey) + pad; py++) for (int pz = (int) Math.floor(Math.min(z, ez) - pad); pz <= Math.max(z, ez) + pad; pz++) {
			double dx = px - x, dy = py - y, dz = pz - z, along = dx * ux + dy * uy + dz * uz;
			if (along < -0.6 || along > length) continue;
			double a = dx * ax + dz * az, b = dx * bx + dy * by + dz * bz, around = Math.atan2(b, a) + spin;
			double w = wide * Math.min(1, (length - along) / (length * 0.32) + 0.12);
			// A hexagon: closer to the middle in the middle of every side.
			double side = Math.IEEEremainder(around, Math.TAU / 6), far = Math.hypot(a, b) * Math.cos(side) / Math.cos(Math.PI / 6) * 0.94;
			if (far > w) continue;
			int face = Math.floorMod((int) Math.round(around / (Math.TAU / 6)), 6);
			boolean tip = along > length * 0.66;
			String block = far < w - 1.05 ? gem.core : tip ? face % 2 == 0 ? gem.glass : gem.light : face % 3 == 0 ? gem.glass : face % 3 == 1 ? gem.light : gem.dark;
			s.set(px, py, pz, block);
		}
	}

	/** Six of the biggest around the place everyone wants. */
	private void crown() {
		double out = r < 30 ? 5 : 6.4;
		s.disc(out + 1, (x, z, d) -> {
			s.open(x, z, 0);
			for (int y = s.floor(x, z); y < 0; y++) s.set(x, y, z, "calcite");
			s.set(x, -1, z, d < 1.4 ? "gold_block" : d < 2.6 ? "amethyst_block" : Math.floorMod((int) Math.floor(angle(x, z) / Math.TAU * 12 + 24), 2) == 0 ? "calcite" : d > out - 0.6 ? "smooth_basalt" : "polished_diorite");
			s.floor(x, z, 0);
		});
		int count = 6;
		for (int i = 0; i < count; i++) {
			double a = Math.TAU * (i + 0.5) / count + (s.players % 3 == 0 ? 0 : Math.PI / 12);
			double x = Math.cos(a) * out, z = Math.sin(a) * out;
			if (s.toLane(x, z) < 0.6) {
				a += 0.42;
				x = Math.cos(a) * out;
				z = Math.sin(a) * out;
			}
			crystal(x, -1.5, z, a + between(-0.2, 0.2), between(1.05, 1.25), (r < 30 ? 9 : 13) + between(-2, 4), r < 30 ? 1.5 : 2, GEMS[i % 3]);
			for (int k = 0; k < 3; k++) crystal(x + between(-1.6, 1.6), -1, z + between(-1.6, 1.6), a + between(-1.2, 1.2), between(0.6, 1.1), between(3, 6), 0.8, GEMS[(i + k) % 3]);
			s.take(x, z, 2);
		}
		s.take(0, 0, out + 2);
	}

	private void pools() {
		int want = r < 30 ? 2 : r < 50 ? 4 : 8;
		for (int i = 0, made = 0; i < 400 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(12, r - 3));
			double w = between(3, 4.8);
			if (!s.free(p[0], p[1], w + 1)) continue;
			int level = Math.max(0, Math.min(1, s.floor(p[0], p[1])));
			pond(p[0], p[1], w, w * between(0.7, 1), level, new String[] {"sea_lantern", "amethyst_block", "calcite", "sea_lantern", "prismarine"}, new String[] {"moss_block", "calcite", "moss_block", "clay"});
			made++;
			// Leaves to stand on, and flowers on the water.
			s.around(p[0], p[1], -1, w + 1.6, (x, z, d) -> {
				String ground = String.valueOf(s.get(x, level - 1, z));
				if (!s.empty(x, level, z)) return;
				if (ground.equals("water") && chance(0.08)) s.set(x, level, z, "lily_pad");
				else if (ground.equals("moss_block") && chance(0.3)) s.set(x, level, z, s.pick("big_dripleaf[facing=north]", "big_dripleaf[facing=east]", "moss_carpet", "azalea", "firefly_bush"));
			});
		}
	}

	/** Giants that fell over. Their flat sides are the way up. */
	private void ramps() {
		int want = r < 30 ? 4 : r < 50 ? 9 : 18;
		for (int i = 0, made = 0; i < 900 && made < want; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(11, r - 6));
			if (!s.free(p[0], p[1], 2.4)) continue;
			double way = s.random.nextDouble() * Math.TAU, length = between(11, 16);
			int ex = (int) Math.round(p[0] + Math.cos(way) * length * 0.8), ez = (int) Math.round(p[1] + Math.sin(way) * length * 0.8);
			if (Math.hypot(ex, ez) > r - 1 || Math.hypot(ex, ez) < 9 || s.toLane(ex, ez) < 1 || s.toStart(ex, ez) < 5 || s.toStart((p[0] + ex) / 2, (p[1] + ez) / 2) < 5) continue;
			Gem gem = GEMS[made % GEMS.length];
			crystal(p[0], s.floor(p[0], p[1]) - 1, p[1], way, between(0.42, 0.6), length, between(1.9, 2.4), gem);
			for (int k = 0; k < 4; k++) crystal(p[0] + between(-2, 2), s.floor(p[0], p[1]) - 1, p[1] + between(-2, 2), way + between(1, 5), between(0.6, 1.3), between(4, 8), between(0.7, 1.2), GEMS[(made + k % 2) % GEMS.length]);
			s.take(p[0], p[1], 3);
			s.take((p[0] * 2 + ex) / 3.0, (p[1] * 2 + ez) / 3.0, 2.4);
			made++;
		}
	}

	/** The egg: violet inside, then white, then black, and gray stone around it. */
	private void shell() {
		s.ring(r - 9 - r * 0.1, r + 13.5, (x, z, d) -> {
			double limit = rim(x, z);
			for (int y = -5; y < limit; y++) {
				double in = d - wall(x, y, z), thick = 5.4 + (y < 6 ? (6 - y) * 0.45 : 0) + s.cloud(x, y, z, 4, 206) * 1.4;
				if (in < 0 || in > thick || y < s.floor(x, z) - 1 && d < r + 1) continue;
				String block = in < 1.3 ? s.cloud(x, y, z, 3, 207) > 0.5 ? "calcite" : s.cloud(x, y, z, 3, 208) > 0.62 ? "budding_amethyst" : "amethyst_block" : in < 2.6 ? "calcite" : in < 4 ? "smooth_basalt" : mix(x, y, z, "deepslate", "tuff", "stone", "andesite", "deepslate");
				if (y > limit - 1.6 && in > 2.6 && chance(0.6)) block = "grass_block";
				s.set(x, y, z, block);
			}
			s.floor(x, z, Math.max(s.floor(x, z), d > wall(x, 0, z) ? (int) limit + 1 : 0));
		});
		// Crystals out of the wall, over everyone's head.
		int count = r * 2;
		for (int i = 0; i < count; i++) {
			double a = s.random.nextDouble() * Math.TAU;
			int y = 3 + s.random.nextInt(14);
			int[] p = s.polar(a, r);
			if (y > rim(p[0], p[1]) - 3) continue;
			double from = wall(p[0], y, p[1]) + 1;
			crystal(Math.cos(a) * from, y, Math.sin(a) * from, a + Math.PI + between(-0.5, 0.5), between(-0.35, 0.5), between(3, y > 8 ? 8 : 5), between(0.7, 1.5), GEMS[s.random.nextInt(GEMS.length)]);
		}
		// Water finds its way in through the cracks.
		int falls = r < 30 ? 2 : 4;
		for (int i = 0; i < falls; i++) {
			double a = Math.TAU * (i + between(0.2, 0.8)) / falls;
			int[] at = s.polar(a, r);
			int y = (int) Math.min(12, rim(at[0], at[1]) - 3);
			if (y < 5 || beside(at[0], at[1], s.players, 0) < 5) continue;
			for (double off = -1; off <= 1; off += 0.5) {
				double d = wall(at[0], y, at[1]) - 0.8;
				int x = (int) Math.round(Math.cos(a) * d - Math.sin(a) * off), z = (int) Math.round(Math.sin(a) * d + Math.cos(a) * off), f = Math.min(6, s.floor(x, z));
				for (int b = y; b >= f; b--) if (s.empty(x, b, z)) s.set(x, b, z, b == y ? "water" : "water[level=8]");
			}
		}
	}

	private void clusters() {
		s.spread(r < 30 ? 44 : 52, 1.7, 9, r - 1, (x, y, z) -> {
			if (y > 7) return;
			switch (s.random.nextInt(6)) {
				case 0, 1, 2 -> {
					Gem gem = GEMS[s.random.nextInt(GEMS.length)];
					for (int i = 0; i < 4; i++) crystal(x + between(-0.8, 0.8), y - 1, z + between(-0.8, 0.8), s.random.nextDouble() * Math.TAU, between(0.7, 1.45), between(2.6, 6.5), between(0.55, 1), i < 3 ? gem : GEMS[3]);
				}
				case 3 -> {
					// A dripstone that grew from below.
					int tall = 3 + s.random.nextInt(4);
					tower(x, z, 1.7, 0.6, y - 1, y + tall - 1, (a, b, c) -> mix(a, b, c, "dripstone_block", "calcite", "dripstone_block"));
					s.set(x, y + tall, z, "pointed_dripstone[vertical_direction=up,thickness=frustum]");
					s.set(x, y + tall + 1, z, "pointed_dripstone[vertical_direction=up,thickness=tip]");
				}
				case 4 -> tree(x, y, z, "oak", between(4.5, 6.5), between(2.6, 3.6), 0.6, 4, 3, "azalea", "flowering_azalea");
				default -> boulder(x, y, z, 1.7, 1.3, (a, b, c) -> mix(a, b, c, "smooth_basalt", "tuff", "moss_block", "smooth_basalt"));
			}
		});
	}

	/** Everything that likes it damp and warm. */
	private void lush() {
		s.disc(r + 3, (x, z, d) -> {
			int y = s.floor(x, z);
			if (y > 8 || s.toStart(x, z) < 2) return;
			// What hangs from the wall that leans in.
			for (int up = y + 6; up < 26; up++) if (s.empty(x, up, z) && s.solid(x, up + 1, z) && d > r * 0.6) {
				if (chance(0.16)) for (int far = 2 + s.random.nextInt(6), down = 0; down < far && s.empty(x, up - down, z) && up - down > y + 3; down++) s.set(x, up - down, z, "cave_vines_plant[berries=" + chance(0.45) + "]");
				else if (chance(0.03)) s.set(x, up, z, "spore_blossom");
				break;
			}
			if (!s.empty(x, y, z)) return;
			String ground = Sketch.name(String.valueOf(s.get(x, y - 1, z)));
			if (ground.equals("moss_block") && chance(0.34)) s.set(x, y, z, s.pick("moss_carpet", "short_grass", "short_grass", "azalea", "pink_petals[flower_amount=2]", "fern", "flowering_azalea"));
			else if ((ground.equals("calcite") || ground.equals("amethyst_block") || ground.equals("tuff")) && s.toLane(x, z) > 0 && chance(0.07)) s.set(x, y, z, s.pick("amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud"));
		});
		bloom(0.5, 0.4, 6, r + 1, "allium", "oxeye_daisy", "blue_orchid");
	}
}
