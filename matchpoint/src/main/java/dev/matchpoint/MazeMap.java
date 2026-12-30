package dev.matchpoint;

/** Rings of walls around a pavilion. Every quarter is another place: a rose garden, a crypt, a library and a temple of water. */
final class MazeMap extends Craft {
	private static final int GARDEN = 0, CRYPT = 1, LIBRARY = 2, TEMPLE = 3;
	/** How high the walls are. Nobody jumps over them. */
	private static final int HIGH = 5;

	MazeMap(Sketch s) {
		super(s);
		deep = 16;
	}

	/** Which of the four places this is in. */
	private static int part(double x, double z) {
		return x >= 0 ? z >= 0 ? GARDEN : CRYPT : z >= 0 ? TEMPLE : LIBRARY;
	}

	/** How far this is from the wall further in, from 0 to 5. */
	private static double across(double d) {
		return ((d - 6) % 5 + 5) % 5;
	}

	void draw() {
		land((x, z, d) -> d < r + 2.5 ? 0 : Math.max(0, s.rough(x, z, 8, 251) + 0.2) * 1.6 * Sketch.smooth(d, r + 2, r + 5), this::floor, (x, y, z) -> y > -4 ? mix(x, y, z, "dirt", "stone", "dirt") : mix(x, y, z, "stone", "andesite", "tuff", "stone", "mossy_cobblestone"));
		for (int ring = 6; ring < r - 2; ring += 5) circle(ring);
		if (r > 30) water();
		finds();
		pavilion();
		palace();
		s.glow(5, 3, 9);
	}

	private String floor(int x, int y, int z, double steep) {
		double d = Math.hypot(x, z), in = across(d);
		if (d > r + 1.5) return s.noise(x, z, 5, 252) > 0.5 ? "moss_block" : "grass_block";
		if (d < 5.6) return d > 4.7 ? "polished_andesite" : Math.floorMod((int) Math.floor(angle(x, z) / Math.TAU * 16 + 32) + (d > 3 ? 1 : 0), 2) == 0 ? "smooth_quartz" : "polished_diorite";
		boolean middle = Math.abs(in - 2.5) < 0.95, border = in < 1.2 || in > 3.8;
		return switch (part(x, z)) {
			case GARDEN -> middle ? mix(x, y, z, "dirt_path", "gravel", "dirt_path", "coarse_dirt") : s.noise(x, z, 4, 253) > 0.3 ? "moss_block" : "grass_block";
			case CRYPT -> border ? "polished_deepslate" : middle && Math.floorMod((int) (angle(x, z) * d), 6) == 0 ? "chiseled_deepslate" : mix(x, y, z, "deepslate_tiles", "deepslate_tiles", "cracked_deepslate_tiles", "deepslate_bricks");
			case LIBRARY -> middle ? Math.abs(in - 2.5) > 0.6 ? "yellow_terracotta" : "red_wool" : (x + z & 1) == 0 ? "spruce_planks" : "stripped_spruce_wood";
			default -> border ? "dark_prismarine" : mix(x, y, z, "prismarine_bricks", "smooth_quartz", "prismarine_bricks", "prismarine");
		};
	}

	/** What a wall is made of here. Along is how far around the ring it is. */
	private String wall(int part, int x, int y, int z, double along) {
		return switch (part) {
			case GARDEN -> y == 0 ? mix(x, y, z, "mossy_stone_bricks", "stone_bricks", "mossy_stone_bricks") : (s.cloud(x, y, z, 2.6, 254) > 0.42 ? "flowering_azalea" : s.cloud(x, y, z, 3, 255) > 0.3 ? "azalea" : "oak") + "_leaves[persistent=true]";
			case CRYPT -> y == 0 || y == HIGH ? "polished_deepslate" : y == 2 && Math.floorMod((int) Math.floor(along), 7) == 3 ? "soul_lantern" : y == 3 && Math.floorMod((int) Math.floor(along), 7) == 3 ? "chiseled_deepslate" : mix(x, y, z, "deepslate_bricks", "deepslate_bricks", "cracked_deepslate_bricks", "deepslate_tiles");
			case LIBRARY -> y == 0 || y == HIGH ? "dark_oak_planks" : Math.floorMod((int) Math.floor(along), 5) == 0 ? "stripped_dark_oak_log" : y == 3 ? chance(0.4) ? "chiseled_bookshelf[facing=north]" : "bookshelf" : chance(0.1) ? "chiseled_bookshelf[facing=south]" : "bookshelf";
			default -> y == 0 ? "dark_prismarine" : y == HIGH ? "smooth_quartz" : y == 3 && Math.floorMod((int) Math.floor(along), 4) == 0 ? "sea_lantern" : y == 2 ? "dark_prismarine" : mix(x, y, z, "prismarine_bricks", "prismarine", "prismarine_bricks");
		};
	}

	private static String post(int part) {
		return switch (part) {
			case GARDEN -> "mossy_stone_bricks";
			case CRYPT -> "polished_deepslate";
			case LIBRARY -> "stripped_dark_oak_log";
			default -> "quartz_pillar";
		};
	}

	private static String trim(int part) {
		return switch (part) {
			case GARDEN -> "mossy_stone_brick";
			case CRYPT -> "deepslate_tile";
			case LIBRARY -> "dark_oak";
			default -> "smooth_quartz";
		};
	}

	private static String lamp(int part) {
		return part == CRYPT ? "soul_lantern[hanging=true]" : "lantern[hanging=true]";
	}

	private void circle(int ring) {
		int openings = Math.max(3, ring / 5);
		double turn = s.random.nextDouble() * Math.TAU;
		double[] gaps = new double[openings];
		for (int i = 0; i < openings; i++) gaps[i] = turn + Math.TAU * (i + s.random.nextDouble() * 0.5) / openings;
		s.ring(ring - 0.5, ring + 0.5, (x, z, d) -> {
			double a = angle(x, z);
			for (double gap : gaps) if (Math.abs(Math.IEEEremainder(a - gap, Math.TAU)) * ring < 1.8) return;
			int part = part(x, z);
			for (int y = 0; y <= HIGH; y++) s.set(x, y, z, wall(part, x, y, z, a * ring));
			if (part == LIBRARY || part == CRYPT) s.set(x, HIGH + 1, z, trim(part) + "_slab");
			s.floor(x, z, HIGH + 1);
		});
		for (double gap : gaps) portal(gap, ring);
		// Pillars along the wall, with something on top of them.
		int posts = Math.max(6, (int) Math.round(Math.TAU * ring / 7));
		for (int i = 0; i < posts; i++) {
			double a = turn + Math.TAU * (i + 0.5) / posts;
			boolean open = false;
			for (double gap : gaps) open |= Math.abs(Math.IEEEremainder(a - gap, Math.TAU)) * ring < 3.6;
			if (!open) pillar(a, ring, i);
		}
		if (ring + 5 >= r - 2) return;
		// Walls across the corridor. Two of them always leave a way around.
		int across = Math.max(2, ring / 6);
		for (int i = 0; i < across; i++) {
			double a = turn + Math.TAU * (i + 0.6 + s.random.nextDouble() * 0.3) / across;
			boolean clear = true;
			int[] mid = s.polar(a, ring + 2.5);
			if (s.toStart(mid[0], mid[1]) < 4) continue;
			for (double gap : gaps) clear &= Math.abs(Math.IEEEremainder(a - gap, Math.TAU)) * ring > 3.5;
			if (!clear) continue;
			boolean window = s.random.nextInt(3) == 0;
			for (double out = 0; out <= 5; out += 0.5) {
				int[] p = s.polar(a, ring + out);
				int part = part(p[0], p[1]);
				for (int y = 0; y <= HIGH; y++) s.set(p[0], y, p[1], wall(part, p[0], y, p[1], out));
				s.floor(p[0], p[1], HIGH + 1);
				if (window && out > 1 && out < 4) {
					// A window, and under it sometimes just enough room to crawl.
					for (int y = 1; y < 4; y++) s.set(p[0], y, p[1], part == GARDEN ? y == 3 ? "oak_leaves[persistent=true]" : "" : y == 3 ? post(part) : part == LIBRARY ? "yellow_stained_glass" : part == TEMPLE ? "light_blue_stained_glass" : "iron_bars");
					for (int y = 1; y < 4; y++) if ("".equals(s.get(p[0], y, p[1]))) s.clear(p[0], y, p[1]);
				}
			}
		}
	}

	/** A gate through a wall, made of whatever the place is made of. */
	private void portal(double a, int ring) {
		for (double off = -2.6; off <= 2.6; off += 0.4) {
			int[] p = s.polar(a + off / ring, ring);
			int part = part(p[0], p[1]);
			boolean pier = Math.abs(off) > 1.7;
			for (int y = 0; y <= HIGH + 1; y++) {
				if (!pier && y < (Math.abs(off) > 1 ? HIGH - 1 : HIGH)) continue;
				s.set(p[0], y, p[1], y == HIGH + 1 ? pier ? post(part) : trim(part) + "_slab" : pier && y == 0 && part != LIBRARY ? trim(part).equals("smooth_quartz") ? "chiseled_quartz_block" : post(part) : post(part).equals("quartz_pillar") && !pier ? "smooth_quartz" : post(part).endsWith("_log") && !pier ? "dark_oak_planks" : post(part));
			}
			if (!pier) s.floor(p[0], p[1], 0);
		}
		int[] m = s.polar(a, ring);
		s.set(m[0], HIGH - 1, m[1], lamp(part(m[0], m[1])));
		if (part(m[0], m[1]) == GARDEN) for (double off = -2.6; off <= 2.6; off += 0.5) for (int side : new int[] {-1, 1}) {
			// Roses over the gate.
			int[] p = s.polar(a + off / ring, ring + side);
			if (chance(0.5) && s.empty(p[0], HIGH, p[1])) s.set(p[0], HIGH, p[1], s.pick("flowering_azalea_leaves[persistent=true]", "cherry_leaves[persistent=true]"));
		}
	}

	private void pillar(double a, int ring, int i) {
		int[] p = s.polar(a, ring);
		int part = part(p[0], p[1]);
		String post = post(part);
		s.column(p[0], 0, HIGH, p[1], post);
		boolean outward = ring + 5 < r;
		switch (part) {
			case GARDEN -> {
				s.set(p[0], HIGH + 1, p[1], "mossy_stone_brick_wall");
				if (i % 2 == 0) clump(p[0], HIGH + 3, p[1], 1.6, 1.6, "azalea", "oak");
				else {
					s.set(p[0], HIGH + 1, p[1], "stone_bricks");
					s.set(p[0], HIGH + 2, p[1], "lantern");
				}
			}
			case CRYPT -> {
				if (outward && i % 2 == 0) rib(a, ring, "polished_deepslate", "deepslate_tile", "soul_lantern[hanging=true]");
				else {
					s.set(p[0], HIGH + 1, p[1], "polished_deepslate");
					s.set(p[0], HIGH + 2, p[1], "white_candle[candles=3,lit=true]");
				}
			}
			case LIBRARY -> {
				if (outward) rib(a, ring, "stripped_dark_oak_log", "dark_oak", "lantern[hanging=true]");
			}
			default -> {
				s.set(p[0], 0, p[1], "chiseled_quartz_block");
				s.set(p[0], HIGH, p[1], "chiseled_quartz_block");
				if (outward && i % 2 == 0) rib(a, ring, "smooth_quartz", "smooth_quartz", "lantern[hanging=true]");
				else s.set(p[0], HIGH + 1, p[1], "sea_lantern");
			}
		}
	}

	/** A beam from one wall to the next, with a lamp on it. */
	private void rib(double a, int ring, String beam, String cut, String lamp) {
		String axis = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? "x" : "z";
		for (double out = 0; out <= 5; out += 0.4) {
			int[] p = s.polar(a, ring + out);
			s.set(p[0], HIGH + 1, p[1], beam.endsWith("_log") ? beam + "[axis=" + axis + "]" : beam);
			if (out > 0.6 && out < 1.5 || out > 3.5 && out < 4.4) if (s.empty(p[0], HIGH, p[1])) s.set(p[0], HIGH, p[1], under(cut, out < 2 ? facing(-Math.cos(a), -Math.sin(a)) : facing(Math.cos(a), Math.sin(a))));
			if (!beam.endsWith("_log") && s.empty(p[0], HIGH + 2, p[1]) && Math.abs(out - 2.5) < 1.2) s.set(p[0], HIGH + 2, p[1], cut + "_slab");
		}
		int[] m = s.polar(a, ring + 2.5);
		s.set(m[0], HIGH, m[1], lamp);
	}

	/** Channels through the temple, one step wide, with lamps under the water. */
	private void water() {
		s.disc(r - 1, (x, z, d) -> {
			if (d < 7 || part(x, z) != TEMPLE || x > -2 || z < 2 || Math.abs(across(d) - 2.5) > 0.6 || s.toStart(x, z) < 3 || !s.empty(x, 0, z)) return;
			// Stones to step on, now and then.
			if (Math.floorMod((int) (angle(x, z) * d), 9) == 0) return;
			s.set(x, -1, z, "water");
			s.set(x, -2, z, chance(0.3) ? "sea_lantern" : "prismarine_bricks");
			if (chance(0.09)) s.set(x, 0, z, "lily_pad");
		});
	}

	/** Something small around every other corner. */
	private void finds() {
		int want = r * r / 30;
		for (int i = 0; i < want; i++) {
			double way = 8.5 + 5 * s.random.nextInt(Math.max(1, (r - 9) / 5)), a = s.random.nextDouble() * Math.TAU;
			boolean outer = s.random.nextBoolean();
			int[] p = s.polar(a, way + (outer ? 1.4 : -1.4));
			if (!s.empty(p[0], 0, p[1]) || !s.empty(p[0], 1, p[1]) || !s.solid(p[0], -1, p[1]) || s.toStart(p[0], p[1]) < 3.5) continue;
			String away = outer ? facing(Math.cos(a), Math.sin(a)) : facing(-Math.cos(a), -Math.sin(a));
			int kind = s.random.nextInt(5);
			switch (part(p[0], p[1])) {
				case GARDEN -> {
					if (kind == 0) s.set(p[0], 0, p[1], stairs("birch", away));
					else if (kind == 1) {
						// A small statue on a foot.
						s.set(p[0], 0, p[1], "polished_diorite");
						s.set(p[0], 1, p[1], "diorite_wall");
						s.set(p[0], 2, p[1], "carved_pumpkin[facing=" + opposite(away) + "]");
					} else if (kind == 2) s.tall(p[0], 0, p[1], s.pick("rose_bush", "peony", "lilac"));
					else if (kind == 3) {
						s.set(p[0], 0, p[1], "stone_brick_wall");
						s.set(p[0], 1, p[1], "water_cauldron[level=3]");
					} else shrub(p[0], 0, p[1], 1.1, "azalea", "flowering_azalea");
				}
				case CRYPT -> {
					if (kind == 0) {
						s.set(p[0], 0, p[1], "polished_deepslate");
						s.set(p[0], 1, p[1], "skeleton_skull[rotation=" + s.random.nextInt(16) + "]");
					} else if (kind == 1) s.set(p[0], 0, p[1], "white_candle[candles=4,lit=true]");
					else if (kind == 2) s.set(p[0], 3, p[1], "cobweb");
					else if (kind == 3) {
						// A coffin along the wall.
						boolean along = away.equals("north") || away.equals("south");
						for (int k = 0; k < 2; k++) {
							int x = p[0] + (along ? k : 0), z = p[1] + (along ? 0 : k);
							if (s.empty(x, 0, z)) s.set(x, 0, z, "dark_oak_planks");
							if (s.empty(x, 1, z)) s.set(x, 1, z, k == 0 ? "dark_oak_slab" : "dark_oak_trapdoor[facing=north,half=bottom,open=false]");
						}
					} else s.set(p[0], 0, p[1], "bone_block[axis=x]");
				}
				case LIBRARY -> {
					if (kind == 0) {
						s.set(p[0], 0, p[1], "dark_oak_fence");
						s.set(p[0], 1, p[1], "dark_oak_slab");
						s.set(p[0], 2, p[1], "white_candle[candles=3,lit=true]");
					} else if (kind == 1) s.set(p[0], 0, p[1], "lectern[facing=" + opposite(away) + "]");
					else if (kind == 2) s.set(p[0], 0, p[1], stairs("dark_oak", away));
					else if (kind == 3) {
						s.set(p[0], 0, p[1], "bookshelf");
						s.set(p[0], 1, p[1], "lantern");
					} else s.set(p[0], 0, p[1], s.pick("cartography_table", "decorated_pot", "chest[facing=" + opposite(away) + "]"));
				}
				default -> {
					if (kind == 0) s.set(p[0], 0, p[1], "decorated_pot");
					else if (kind == 1) {
						s.set(p[0], 0, p[1], "prismarine_wall");
						s.set(p[0], 1, p[1], "sea_lantern");
					} else if (kind == 2) {
						s.set(p[0], 0, p[1], "dark_prismarine");
						s.set(p[0], 1, p[1], "azalea");
					} else if (kind == 3) s.set(p[0], 0, p[1], s.pick("brain_coral_block", "tube_coral_block", "horn_coral_block"));
					else s.set(p[0], 0, p[1], stairs("smooth_quartz", away));
				}
			}
		}
		// Flowers along the hedges.
		s.disc(r - 1, (x, z, d) -> {
			if (d < 6 || part(x, z) != GARDEN || !s.empty(x, 0, z) || s.toStart(x, z) < 1.5) return;
			String ground = String.valueOf(s.get(x, -1, z));
			if ((ground.equals("grass_block") || ground.equals("moss_block")) && chance(0.4)) s.set(x, 0, z, s.pick("poppy", "allium", "oxeye_daisy", "short_grass", "short_grass", "pink_tulip", "cornflower"));
		});
	}

	/** In the middle: eight columns, a roof of glass and roses, and water to splash through. */
	private void pavilion() {
		s.disc(2.3, (x, z, d) -> {
			if (d > 1.7) {
				s.set(x, -1, z, "chiseled_quartz_block");
				return;
			}
			s.set(x, -1, z, "water");
			s.set(x, -2, z, "sea_lantern");
		});
		for (int i = 0; i < 8; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / 8, 4.6);
			for (int y = 0; y < 6; y++) s.set(p[0], y, p[1], y == 0 || y == 5 ? "chiseled_quartz_block" : "quartz_pillar");
			if (i % 2 == 0) s.set(p[0], 6, p[1], "smooth_quartz");
		}
		s.ring(3.9, 5.4, (x, z, d) -> {
			s.set(x, 6, z, "smooth_quartz");
			if (d > 4.8) s.set(x, 7, z, "smooth_quartz_slab");
		});
		dome(0, 6.6, 0, 4.7, 4.6, 1.1, (x, y, z) -> {
			double rib = Math.abs(Math.IEEEremainder(angle(x, z), Math.TAU / 8)) * Math.hypot(x, z);
			return rib < 0.55 || Math.hypot(x, z) < 1.2 ? "waxed_oxidized_cut_copper" : s.cloud(x, y, z, 3, 256) > 0.3 ? "flowering_azalea_leaves[persistent=true]" : "white_stained_glass";
		});
		s.set(0, 11, 0, "gold_block");
		s.set(0, 12, 0, "lightning_rod[facing=up]");
		s.set(0, 10, 0, "iron_chain");
		s.set(0, 9, 0, "lantern[hanging=true]");
		s.take(0, 0, 6);
	}

	/** The wall around it all, towers with pointed roofs, and a park. */
	private void palace() {
		int posts = (int) Math.round(Math.TAU * r / 8);
		s.ring(r - 0.4, r + 1.6, (x, z, d) -> {
			int part = part(x, z);
			double post = beside(x, z, posts, 0);
			boolean front = d < r + 0.6;
			for (int y = 0; y < 9; y++) {
				String block = post < 0.8 ? post(part) : y == 8 ? post(part).endsWith("_log") ? "dark_oak_planks" : post(part).equals("quartz_pillar") ? "smooth_quartz" : post(part) : y < 5 ? wall(part, x, y, z, angle(x, z) * r) : part == GARDEN ? mix(x, y, z, "stone_bricks", "mossy_stone_bricks", "stone_bricks") : part == LIBRARY ? "dark_oak_planks" : part == CRYPT ? "deepslate_tiles" : "prismarine_bricks";
				if (y >= 5 && y < 8 && post > 2.4) block = front ? new String[] {"lime", "purple", "orange", "light_blue"}[part] + "_stained_glass" : y == 6 ? "ochre_froglight" : block;
				s.set(x, y, z, block);
			}
			s.set(x, 9, z, post < 0.8 ? trim(part).equals("smooth_quartz") ? "smooth_quartz" : post(part) : trim(part) + "_slab");
			s.floor(x, z, 10);
		});
		int towers = r < 30 ? 8 : 12;
		String[] roofs = {"dark_prismarine", "deepslate_tiles", "bricks", "waxed_oxidized_cut_copper"};
		for (int i = 0; i < towers; i++) {
			int[] p = s.polar(Math.TAU * (i + 0.5) / towers, r + 4.5);
			int part = part(p[0], p[1]), up = 11 + s.random.nextInt(5);
			String[] main = {"stone_bricks", "deepslate_bricks", "smooth_sandstone", "calcite"};
			tube(p[0], p[1], 2.7, 1.2, -2, up, (x, y, z) -> y == up || y == 5 ? post(part).endsWith("_log") ? "dark_oak_planks" : post(part).equals("quartz_pillar") ? "smooth_quartz" : post(part) : y % 5 == 3 && (x == p[0] || z == p[1]) ? "yellow_stained_glass" : mix(x, y, z, main[part], main[part], part == GARDEN ? "mossy_stone_bricks" : main[part]));
			s.set(p[0], 3, p[1], "ochre_froglight");
			s.set(p[0], 8, p[1], "ochre_froglight");
			for (int k = 0; k < 10; k++) {
				double b = Math.TAU * k / 10;
				s.set((int) Math.round(p[0] + Math.cos(b) * 3), up, (int) Math.round(p[1] + Math.sin(b) * 3), under(trim(part), facing(-Math.cos(b), -Math.sin(b))));
			}
			spire(p[0], up + 1, p[1], 3.2, 8, (x, y, z) -> roofs[part], "gold_block");
			s.take(p[0], p[1], 4);
		}
		for (int i = 0; i < r * 2; i++) {
			int[] p = s.polar(s.random.nextDouble() * Math.TAU, between(r + 4, r + 10));
			int y = s.floor(p[0], p[1]);
			if (y > 5 || !s.free(p[0], p[1], 1.6)) continue;
			switch (part(p[0], p[1])) {
				case GARDEN -> tree(p[0], y, p[1], "cherry", between(5, 8), between(2.8, 4), 0.55, 4, 2);
				case CRYPT -> bareTree(p[0], y, p[1], "dark_oak", between(5, 8));
				case LIBRARY -> tree(p[0], y, p[1], "oak", between(6, 8), between(3, 4), 0.6, 4, 0);
				default -> palmTree(p[0], y, p[1], between(5, 8));
			}
			s.take(p[0], p[1], 2.4);
		}
		bloom(0.5, 0.6, r + 2, r + 12, "poppy", "cornflower", "allium", "oxeye_daisy", "pink_tulip");
	}
}
