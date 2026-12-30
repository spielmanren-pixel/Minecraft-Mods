package dev.matchpoint;

/**
 * The places that belong to a goal: a stage to be knocked off, a ring, towers of floors, a dance floor, a hall to
 * paint, building plots and the island between the games of a Game Night. What people play on is always the same from
 * every side. Everything beautiful stands where nobody gets.
 */
class PartyMaps extends Craft {
	static final String[] RAINBOW = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple", "magenta"};

	private final int floors;

	PartyMaps(Sketch s, int floors) {
		super(s);
		this.floors = floors;
	}

	static void draw(String map, Sketch s, int floors) {
		s.bottom = -26;
		if (SportMaps.draws(map, s)) return;
		PartyMaps m = new PartyMaps(s, floors);
		switch (map) {
			case "STAGE" -> m.stage();
			case "RING" -> m.ring();
			case "SNOW_TOWER" -> m.snowTower();
			case "SAND_TOWER" -> m.sandTower();
			case "COLOR_FLOOR" -> m.danceFloor();
			case "WHITE_HALL" -> m.whiteHall();
			case "PLOTS" -> m.plots();
			case "LOBBY" -> m.lobby();
			default -> throw new IllegalArgumentException(map + " doesn't belong to a goal");
		}
	}

	/** Where everyone starts, sideways and towards the south, or null where that's simply a circle. */
	static int[][] starts(String map, int players) {
		int[][] starts = new int[players][];
		for (int i = 0; i < players; i++) {
			if (map.equals("LOBBY")) {
				double angle = Math.PI * (0.15 + 0.7 * i / Math.max(1, players - 1));
				starts[i] = new int[] {(int) Math.round(Math.cos(angle) * 6), (int) Math.round(Math.sin(angle) * 5)};
			} else if (map.equals("PLOTS")) {
				int columns = Build.columns(players), rows = (players + columns - 1) / columns;
				starts[i] = new int[] {(int) Math.round((i % columns - (columns - 1) / 2.0) * Build.SPACING), (int) Math.round((i / columns - (rows - 1) / 2.0) * Build.SPACING)};
			} else if (map.equals("SKY_RING")) starts[i] = SportMaps.isle(i, players);
			else if (map.equals("ICE_TRACK")) starts[i] = Boats.grid(i);
			else return null;
		}
		return starts;
	}

	// What hangs in the air around them

	String stone(int x, int y, int z) {
		return mix(x, y, z, "stone", "andesite", "stone", "mossy_cobblestone", "tuff");
	}

	/** A rock that hangs in the air, with grass on top. Its first open air is at this height. */
	void isle(double cx, int y, double cz, double wide, double deep, String top, String soil, Block rock) {
		int reach = (int) Math.ceil(wide * 1.3) + 1;
		for (int x = (int) Math.floor(cx) - reach; x <= cx + reach; x++) for (int z = (int) Math.floor(cz) - reach; z <= cz + reach; z++) {
			double t = Math.hypot(x - cx, z - cz) / (wide * (1 + 0.22 * s.noise(x, z, 3, 61)));
			if (t > 1) continue;
			int down = (int) Math.round(1.6 + deep * Math.pow(1 - t * t, 0.8) * (0.8 + 0.4 * s.noise(x, z, 3, 62)) + Math.max(0, s.noise(x, z, 2.1, 63)) * deep * 0.5 * (1 - t));
			for (int k = 1; k <= down; k++) s.set(x, y - k, z, k == 1 ? top : k <= 3 ? soil : rock.at(x, y - k, z));
			s.floor(x, z, y);
			if (chance(0.14)) for (int k = 1; k <= 1 + s.random.nextInt(4); k++) s.add(x, y - down - k, z, top.equals("grass_block") ? "cave_vines_plant[berries=" + chance(0.3) + "]" : rock.at(x, y - down, z));
		}
	}

	void grassy(double cx, int y, double cz, double wide, double deep) {
		isle(cx, y, cz, wide, deep, "grass_block", "dirt", this::stone);
	}

	/** Water off the side of a rock, away from the middle. */
	void fall(double cx, int y, double cz, double wide, double turn, int far) {
		double a = Math.atan2(cz, cx) + turn, dx = Math.cos(a), dz = Math.sin(a);
		for (int side = -1; side <= 1; side++) {
			int px = 0, pz = 0;
			for (double out = 0; out < wide * 1.5 + 1; out += 0.5) {
				px = (int) Math.round(cx + dx * out - dz * side);
				pz = (int) Math.round(cz + dz * out + dx * side);
				if (!s.solid(px, y - 1, pz)) break;
				if (out > wide * 0.35) s.set(px, y - 1, pz, "water");
			}
			for (int k = 1; k <= far - Math.abs(side) * 3; k++) if (!s.solid(px, y - k, pz)) s.set(px, y - k, pz, "water[level=8]");
		}
	}

	void petals(double cx, int y, double cz, double wide) {
		s.around((int) Math.round(cx), (int) Math.round(cz), -1, wide, (x, z, d) -> {
			if (chance(0.45) && s.empty(x, y, z) && "grass_block".equals(s.get(x, y - 1, z))) s.set(x, y, z, "pink_petals[flower_amount=" + (1 + s.random.nextInt(4)) + ",facing=" + s.pick(NAMES) + "]");
		});
	}

	/** Clouds far below. Whoever sees them from close by is out already. */
	void clouds(double wide, int y, String glass) {
		for (int i = 0; i < wide / 2.5; i++) {
			double a = s.random.nextDouble() * Math.TAU, d = Math.sqrt(s.random.nextDouble()) * wide, cx = Math.cos(a) * d, cz = Math.sin(a) * d;
			for (int k = 0; k < 3; k++) {
				double w = between(3, 6.5), l = between(2.4, 4), px = cx + between(-4, 4), pz = cz + between(-3, 3);
				shape(px - w, y - 1, pz - l, px + w, y + 2, pz + l, (x, b, z) -> !s.empty((int) x, (int) b, (int) z) ? 0 : 1 - Math.pow((x - px) / w, 2) - Math.pow((z - pz) / l, 2) - Math.pow((b - y) / 1.7, 2), (x, b, z) -> glass);
			}
		}
	}

	/** A hot-air balloon with stripes and a basket. */
	void balloon(double x, int y, double z, double w, String one, String two) {
		int bx = (int) Math.round(x), bz = (int) Math.round(z);
		double cy = y + w * 1.35 + 2;
		shape(bx - w - 1, cy - w * 1.4, bz - w - 1, bx + w + 1, cy + w + 1, bz + w + 1, (a, b, c) -> {
			double v = (b - cy) / (b > cy ? w : w * 1.35), wide = w * Math.sqrt(Math.max(0, 1 - v * v)), d = Math.hypot(a - bx, c - bz);
			return d <= wide && (d > wide - 1.25 || Math.abs(v) > 0.8) ? 1 : 0;
		}, (a, b, c) -> Math.abs(b - cy) < 0.6 ? "white_wool" : (Math.floorMod((int) Math.floor((Math.atan2(c - bz, a - bx) + Math.PI) / Math.TAU * 8), 2) == 0 ? one : two) + "_wool");
		for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) {
			s.set(bx + a, y - 1, bz + c, "spruce_planks");
			if (a != 0 && c != 0) s.column(bx + a, y, y + 1, bz + c, "spruce_fence");
			else if (a != 0 || c != 0) s.set(bx + a, y, bz + c, "spruce_trapdoor[facing=" + facing(a, c) + ",open=true]");
		}
		s.set(bx, y, bz, "lantern");
	}

	/** One big chain, straight down. */
	void bigChain(double cx, double cz, int from, int to, String block) {
		int link = 0;
		for (double y = from; y > to; y -= 4.2, link++) for (double a = 0; a < Math.TAU; a += 0.2) {
			double out = Math.sin(a) * 1.5, up = Math.cos(a) * 2.7;
			s.set((int) Math.round(cx + (link % 2 == 0 ? out : 0)), (int) Math.round(y + up), (int) Math.round(cz + (link % 2 == 0 ? 0 : out)), block);
		}
	}

	/** Lights on a string. */
	void lights(double x0, double y0, double z0, double x1, double y1, double z1, double sag, int every, String... kinds) {
		int[] i = {0};
		cord(x0, y0, z0, x1, y1, z1, sag, (x, y, z) -> {
			if (i[0]++ % every != 0) return;
			String kind = kinds[i[0] / every % kinds.length];
			s.add(x, y, z, kind);
		});
	}

	/** A red gate that looks at the middle of the map. */
	void torii(double x, int y, double z, int half, int tall) {
		double a = Math.atan2(z, x), dx = -Math.sin(a), dz = Math.cos(a);
		for (int side : new int[] {-1, 1}) for (int up = -1; up <= tall; up++) for (double thick = 0; thick < 1; thick += 0.5) {
			double out = half * side + thick * side;
			s.set((int) Math.round(x + dx * out), y + up, (int) Math.round(z + dz * out), up <= 0 ? "polished_blackstone" : "red_concrete");
		}
		for (double out = -half - 3; out <= half + 3; out += 0.4) {
			int px = (int) Math.round(x + dx * out), pz = (int) Math.round(z + dz * out), bend = Math.abs(out) > half + 1.6 ? 1 : 0;
			if (Math.abs(out) < half + 1.6) s.set(px, y + tall - 2, pz, "red_concrete");
			s.set(px, y + tall + bend, pz, "red_concrete");
			s.set(px, y + tall + 1 + bend, pz, "polished_blackstone");
			s.add(px, y + tall + 2 + bend, pz, "polished_blackstone_slab");
		}
		int cx = (int) Math.round(x), cz = (int) Math.round(z);
		s.set(cx, y + tall - 1, cz, "gold_block");
		s.set(cx, y + tall - 3, cz, "lantern[hanging=true]");
	}

	/** A small tower with three roofs that turn up at the corners. */
	private void pagoda(int cx, int y, int cz) {
		s.box(cx - 3, y - 1, cz - 3, cx + 3, y - 1, cz + 3, "stone_bricks");
		int at = y;
		for (int tier = 0; tier < 3; tier++) {
			int w = 2 - tier / 2, tall = 3, from = at;
			s.box(cx - w, at, cz - w, cx + w, at + tall - 1, cz + w, (x, b, z) -> {
				int ax = Math.abs(x - cx), az = Math.abs(z - cz);
				if (ax != w && az != w) return null;
				return ax == w && az == w ? "red_concrete" : Math.min(ax, az) == 0 ? b == from + tall - 1 ? "red_concrete" : "yellow_stained_glass" : b == from ? "dark_oak_planks" : "calcite";
			});
			s.set(cx, at, cz, "shroomlight");
			at += tall;
			for (int x = -w - 2; x <= w + 2; x++) for (int z = -w - 2; z <= w + 2; z++) {
				int far = Math.max(Math.abs(x), Math.abs(z)), near = Math.min(Math.abs(x), Math.abs(z));
				String in = facing(Math.abs(x) >= Math.abs(z) ? -x : 0, Math.abs(x) >= Math.abs(z) ? 0 : -z);
				if (far == w + 2) s.set(cx + x, near >= w + 1 ? at + 1 : at, cz + z, "dark_prismarine_slab[type=" + (near >= w + 1 ? "bottom" : "top") + "]");
				else if (far == w + 1) s.set(cx + x, at, cz + z, stairs("dark_prismarine", in));
				else {
					s.set(cx + x, at, cz + z, "dark_oak_planks");
					if (tier == 2) s.set(cx + x, at + 1, cz + z, far == 0 ? "dark_prismarine" : stairs("dark_prismarine", in));
				}
				if (far == w + 2 && near == w + 2) s.add(cx + x, at, cz + z, "lantern[hanging=true]");
			}
			at++;
		}
		s.set(cx, at + 1, cz, "gold_block");
		s.set(cx, at + 2, cz, "lightning_rod[facing=up]");
	}

	/** Nobody flies further than this, so whatever stands behind it can be as big as it likes. */
	void wall() {
		s.ring(r + 5, r + 6.5, (x, z, d) -> {
			for (int y = -16; y < Sketch.CEILING; y++) s.add(x, y, z, "barrier");
		});
	}

	void light(double x, int y, double z) {
		s.light((int) Math.round(x), y, (int) Math.round(z), 14);
	}

	// Sumo

	/** Rings of two colors, so everyone sees how much of it is left. */
	private void ring() {
		s.disc(r, (x, z, d) -> {
			s.set(x, -1, z, d < 1.5 ? "gold_block" : d < 2.4 ? "polished_blackstone" : (int) (d / 2) % 2 == 0 ? "smooth_quartz" : "bamboo_mosaic");
			int down = (int) Math.round(1.4 + (r * 0.42 + 1) * Math.sqrt(Math.max(0, 1 - d * d / ((r + 0.5) * (r + 0.5)))) + s.noise(x, z, 2.4, 60));
			for (int k = 2; k <= down; k++) s.set(x, -k, z, k == 2 ? "dark_oak_planks" : stone(x, -k, z));
			s.floor(x, z, 0);
		});
		wall();
		double far = r + 13;
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * i / 8 + Math.PI / 8, x = Math.cos(a) * far, z = Math.sin(a) * far;
			boolean gate = i % 2 == 0;
			int y = gate ? 1 : 4;
			grassy(x, y, z, gate ? 5.6 : 4.8, gate ? 9 : 8);
			if (gate) {
				torii(x - Math.cos(a) * 2.4, y, z - Math.sin(a) * 2.4, 2, 6);
				tree(x + Math.cos(a) * 2, y, z + Math.sin(a) * 2, "cherry", 9, 5, 0.5, 6, 3);
				fall(x, y, z, 5.4, 1.3, 20);
			} else {
				pagoda((int) Math.round(x), y, (int) Math.round(z));
				double b = a + 0.9;
				tree(x + Math.cos(b) * 3.6, y, z + Math.sin(b) * 3.6, "cherry", 6.5, 3.2, 0.52, 5, 2);
			}
			petals(x, y, z, 5.5);
			double b = a + Math.TAU / 8;
			lights(x - Math.cos(a) * 3, y + 7, z - Math.sin(a) * 3, Math.cos(b) * (far - 3), (gate ? 4 : 1) + 7, Math.sin(b) * (far - 3), 1.4, 2, "lantern", "ochre_froglight");
			light(Math.cos(a) * r * 0.6, 5, Math.sin(a) * r * 0.6);
		}
		clouds(r + 14, -23, "white_stained_glass");
	}

	// Knock-off

	/** One wide platform in the sky, and smaller ones above it to jump to. */
	private void stage() {
		int main = Math.max(9, (int) (r * 0.62));
		s.disc(main, (x, z, d) -> {
			// A star of quartz in a ring of dark stone, so the middle is easy to find at a glance.
			double a = Math.atan2(z, x);
			boolean rim = d > main - 1.2, seam = Math.abs(d - main * 0.72) < 0.6, star = d < main * (0.3 + 0.32 * Math.pow(Math.abs(Math.cos(a * 4)), 3));
			s.set(x, -1, z, d < 1.5 ? "sea_lantern" : rim ? Math.abs(Math.sin(a * 6)) < 0.14 ? "gilded_blackstone" : "polished_blackstone_bricks" : seam ? "polished_blackstone_bricks" : star ? "smooth_quartz" : (x + z & 1) == 0 ? "polished_andesite" : "smooth_stone");
			double t = d / (main + 0.5);
			int down = (int) Math.round(1.4 + main * 0.75 * Math.pow(1 - t * t, 1.1) + Math.max(0, s.noise(x, z, 2.4, 63)) * 5 * (1 - t) + s.noise(x, z, 4, 64) * 1.4);
			for (int k = 2; k <= down; k++) s.set(x, -k, z, k == 2 ? "stone_bricks" : fade((k - 3) / (main * 0.8) + s.cloud(x, -k, z, 3, 65) * 0.2, "stone", "andesite", "tuff", "deepslate", "cobbled_deepslate"));
			s.floor(x, z, 0);
			// Crystals grow out of the rock underneath.
			if (t < 0.85 && chance(0.05)) for (int k = 1; k <= 2 + s.random.nextInt(4); k++) s.set(x, -down - k, z, k == 1 ? "amethyst_block" : "purple_stained_glass");
			else if (chance(0.05)) for (int k = 1; k <= 3; k++) s.set(x, -down - k, z, "cave_vines_plant[berries=true]");
		});
		for (int i = 0; i < 4; i++) {
			int[] at = s.polar(Math.TAU * (i + 0.5) / 4, main * 0.62), side = s.polar(Math.TAU * i / 4, main + 5);
			platform(at[0], 5, at[1], 3, "purpur_block", "purpur_pillar", "sea_lantern");
			platform(side[0], 2, side[1], 2, "prismarine_bricks", "dark_prismarine", "sea_lantern");
		}
		platform(0, 10, 0, 3, "gold_block", "polished_blackstone_bricks", "shroomlight");
		wall();
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			bigChain(Math.cos(a) * main * 0.55, Math.sin(a) * main * 0.55, -main / 2 - 4, -27, "polished_deepslate");
			light(Math.cos(a) * main * 0.7, 3, Math.sin(a) * main * 0.7);
		}
		double far = r + 13;
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * i / 8, x = Math.cos(a) * far, z = Math.sin(a) * far;
			boolean pillar = i % 2 == 0;
			int y = pillar ? -5 : -10 + i;
			grassy(x, y, z, pillar ? 5.4 : 4.6, pillar ? 9 : 8);
			if (pillar) colossus((int) Math.round(x), y, (int) Math.round(z), 15 + i % 4 * 2, i);
			else {
				tree(x, y, z, i % 4 == 1 ? "pale_oak" : "oak", 7.5, 4, 0.5, 5, 3);
				fall(x, y, z, 4.4, 0.6, 16);
				for (int k = 0; k < 3; k++) {
					double b = a + 2 + k;
					int cx = (int) Math.round(x + Math.cos(b) * 3), cz = (int) Math.round(z + Math.sin(b) * 3);
					if (s.solid(cx, y - 1, cz)) s.column(cx, y, y + 1 + k, cz, "quartz_pillar");
				}
			}
		}
		clouds(r + 13, -23, "white_stained_glass");
	}

	/** One old column as thick as a house, with a fire on its head. */
	private void colossus(int cx, int y, int cz, int tall, int i) {
		Block old = (x, b, z) -> mix(x, b, z, "quartz_block", "quartz_pillar", "smooth_quartz", "quartz_pillar", "calcite");
		s.box(cx - 3, y, cz - 3, cx + 3, y, cz + 3, (x, b, z) -> "polished_andesite");
		tower(cx, cz, 2.9, 2.9, y + 1, y + 1, (x, b, z) -> "smooth_quartz");
		tower(cx, cz, 2.4, 2.1, y + 2, y + tall, (x, b, z) -> Math.floorMod((int) Math.round(Math.atan2(z - cz, x - cx) * 3), 2) == 0 ? "quartz_pillar" : old.at(x, b, z));
		tower(cx, cz, 2.9, 3.3, y + tall + 1, y + tall + 2, (x, b, z) -> "smooth_quartz");
		s.box(cx - 3, y + tall + 3, cz - 3, cx + 3, y + tall + 3, cz + 3, (x, b, z) -> Math.max(Math.abs(x - cx), Math.abs(z - cz)) == 3 ? "gold_block" : "polished_andesite");
		tube(cx, cz, 2.3, 1.2, y + tall + 4, y + tall + 4, (x, b, z) -> "polished_blackstone_brick_wall");
		s.around(cx, cz, -1, 1.2, (x, z, d) -> {
			s.set(x, y + tall + 4, z, "netherrack");
			s.set(x, y + tall + 5, z, "fire");
		});
		// Ivy all the way up on the side that looks at the stage.
		for (int b = y + 2; b < y + tall; b++) for (int[] side : SIDES) {
			int x = cx + side[0] * 3, z = cz + side[1] * 3;
			if (s.noise(x + b, z - b, 3, 66 + i) > 0.15 && s.empty(x, b, z) && s.solid(x - side[0], b, z - side[1])) s.set(x, b, z, "vine[" + facing(-side[0], -side[1]) + "=true]");
		}
	}

	/** A round platform to stand on, its top at this height. It gets narrower below. */
	private void platform(int cx, int y, int cz, int size, String top, String rim, String lamp) {
		s.around(cx, cz, -1, Math.sqrt(size * size + 1), (x, z, d) -> {
			s.set(x, y - 1, z, d > size - 0.7 ? rim : top);
			if (d < size - 1.4) s.set(x, y - 2, z, rim);
		});
		s.set(cx, y - 2, cz, lamp);
	}

	// Towers of floors

	private void snowTower() {
		tower(new String[] {"snow_block"}, new String[] {"packed_ice", "packed_ice", "blue_ice", "packed_ice"}, "polished_diorite", "quartz_pillar", new String[] {"light_blue_stained_glass", "white_stained_glass", "blue_stained_glass"}, (x, y, z) -> "dark_prismarine", "sea_lantern", true);
	}

	private void sandTower() {
		tower(new String[] {"smooth_sandstone", "smooth_red_sandstone", "prismarine_bricks", "polished_deepslate", "waxed_cut_copper", "purpur_block"}, new String[] {"cut_sandstone", "sandstone", "cut_sandstone", "smooth_sandstone"}, "chiseled_sandstone", "red_sandstone", new String[] {"orange_stained_glass", "yellow_stained_glass", "red_stained_glass"}, (x, y, z) -> s.cloud(x, y, z, 2, 31) > 0.3 ? "waxed_weathered_copper" : "waxed_oxidized_copper", "shroomlight", false);
	}

	/** Floors above each other in a round tower. Below the last one there's nothing. */
	private void tower(String[] kinds, String[] walls, String trim, String pillar, String[] glass, Block tiles, String lamp, boolean snow) {
		int gap = Floors.GAP, low = -(floors - 1) * gap - 5, posts = 8;
		s.bottom = low - 14;
		for (int f = 0; f < floors; f++) {
			int y = -1 - f * gap;
			String floor = kinds[f % kinds.length];
			s.disc(r, (x, z, d) -> s.set(x, y, z, floor));
			for (int i = 0; i < 8; i++) light(Math.cos(Math.TAU * i / 8) * r * 0.7, y + 5, Math.sin(Math.TAU * i / 8) * r * 0.7);
			s.light(0, y + 5, 0, 14);
		}
		// Windows with a point at the top, pillars between them, and a lamp on every pillar on every floor.
		s.ring(r, r + 1.5, (x, z, d) -> {
			double a = Math.atan2(z, x), post = beside(x, z, posts, 0), window = beside(x, z, posts * 2, 0.5);
			for (int y = low; y < 4; y++) {
				int up = Math.floorMod(y + 1, gap);
				double open = up >= 2 && up <= 4 ? 1.7 : up == 5 ? 1.2 : up == 6 ? 0.5 : -1, frame = up >= 1 && up <= 6 ? open < 0 ? 1.7 : open + 1 : -1;
				if (post < 1.1) s.set(x, y, z, up == 3 ? lamp : pillar);
				else if (up == 0 || up == 7 || y == low) s.set(x, y, z, trim);
				else if (window < open && y > low + 1) s.set(x, y, z, glass[Math.floorMod(up + (int) Math.round(a * 8), glass.length)]);
				else if (window < frame && y > low + 1) s.set(x, y, z, trim);
				else s.set(x, y, z, mix(x, y, z, walls));
			}
		});
		// Buttresses outside, and a rim with teeth.
		s.ring(r + 1.5, r + 3.6, (x, z, d) -> {
			double post = beside(x, z, posts, 0);
			for (int y = low; y < 5; y++) {
				int up = Math.floorMod(y + 1, gap);
				if (post < 1.6 && d < r + 3.6 - (y - low) / (double) (5 - low) * 1.2) s.set(x, y, z, up == 0 ? trim : pillar);
				else if (d < r + 2.5 && up == 0) s.set(x, y, z, trim);
			}
			if (d < r + 2.6) {
				s.set(x, 3, z, trim);
				s.set(x, 4, z, (x + z & 1) == 0 ? walls[0] : trim);
				if (Math.floorMod((int) Math.round(Math.atan2(z, x) * r / 2), 2) == 0) s.set(x, 5, z, walls[0]);
			}
			if (snow && post >= 1.6 && d < r + 2.5 && chance(0.4)) for (int k = 1; k <= 1 + s.random.nextInt(4); k++) s.add(x, low - k, z, "ice");
		});
		for (int i = 0; i < posts; i++) {
			int[] at = s.polar(Math.TAU * i / posts, r + 2.4);
			s.column(at[0], 5, 8, at[1], pillar);
			s.set(at[0], 9, at[1], trim);
			s.set(at[0], 10, at[1], snow ? "sea_lantern" : "gold_block");
			s.set(at[0], 11, at[1], "end_rod[facing=up]");
		}
		// Four round towers around it, on rocks of their own.
		double far = r + 10;
		for (int i = 0; i < 4; i++) {
			double a = Math.TAU * (i + 0.5) / 4;
			int cx = (int) Math.round(Math.cos(a) * far), cz = (int) Math.round(Math.sin(a) * far), from = low + 2, to = 4 + i % 2 * 4;
			isle(cx, from, cz, 5.8, 9, snow ? "snow_block" : "sand", snow ? "packed_ice" : "sandstone", (x, y, z) -> snow ? mix(x, y, z, "packed_ice", "blue_ice", "stone") : mix(x, y, z, "sandstone", "terracotta", "cut_sandstone"));
			tube(cx, cz, 3.6, 1.3, from, to, (x, y, z) -> {
				int up = Math.floorMod(y - from, 7);
				double turn = Math.abs(Math.sin((Math.atan2(z - cz, x - cx)) * 2));
				return up == 6 ? trim : turn < 0.3 && up >= 2 && up <= 4 ? glass[0] : mix(x, y, z, walls);
			});
			tube(cx, cz, 4.6, 1.3, to, to + 1, (x, y, z) -> y == to ? trim : (x + z & 1) == 0 ? walls[0] : null);
			tower(cx, cz, 3.4, 3.4, to, to, (x, y, z) -> trim);
			if (snow) spire(cx, to + 1, cz, 3.9, 9, tiles, "sea_lantern");
			else {
				dome(cx, to + 1, cz, 3.7, 4.4, 1.6, tiles);
				s.set(cx, to + 6, cz, "gold_block");
				s.set(cx, to + 7, cz, "lightning_rod[facing=up]");
			}
			s.set(cx, from + 3, cz, lamp);
			// A bridge that holds the two together.
			for (double out = r + 2; out < far - 3; out += 0.5) for (double side = -1; side <= 1; side += 0.5) {
				int x = (int) Math.round(Math.cos(a) * out - Math.sin(a) * side), z = (int) Math.round(Math.sin(a) * out + Math.cos(a) * side);
				double t = (out - r - 2) / (far - r - 5);
				int bend = (int) Math.round(2.4 * 4 * (t - 0.5) * (t - 0.5));
				for (int y = -1 - bend; y <= 0; y++) s.add(x, y, z, y == 0 ? trim : walls[0]);
			}
			for (int k = 0; k < 3; k++) {
				double b = a + 1.2 + k * 1.3;
				double tx = cx + Math.cos(b) * 5, tz = cz + Math.sin(b) * 5;
				if (snow) fir((int) Math.round(tx), from, (int) Math.round(tz), 6 + k, 2.1, "spruce", true);
				else if (k != 1) palmTree(tx, from, tz, 6 + k);
			}
		}
		// Nobody climbs out, and nobody watches from the rim.
		s.ring(r, r + 3, (x, z, d) -> {
			for (int y = d > r + 1.5 ? 0 : 4; y < 24; y++) s.add(x, y, z, "barrier");
		});
		clouds(r + 14, low - 12, "white_stained_glass");
	}

	// Color call

	/** Colors come later. This is the club around them. */
	private void danceFloor() {
		int half = Floors.Colors.TILE * Floors.Colors.ACROSS / 2;
		s.box(-half, -1, -half, half - 1, -1, half - 1, "white_concrete");
		// A frame that glows, on the outside of the walls nobody sees.
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			int out = half + (side == 1 || side == 2 ? 1 : 0);
			for (int along = -half - 7; along <= half + 6; along++) for (int y = -1; y < 10; y++) p.set(along, y, out + 4, "barrier");
			// Bars of light, high and low like the music.
			for (int bar = -5; bar <= 5; bar++) {
				int high = 4 + (int) Math.round(5 * Math.abs(Math.sin(bar * 1.3 + side)) + 3 * Math.abs(Math.cos(bar * 0.7 + side * 2)));
				String color = RAINBOW[Math.floorMod(bar + side * 2, 8)];
				for (int y = -3; y < high; y++) for (int w = 0; w < 2; w++) p.set(bar * 3 + w, y, out + 7, y % 3 == 0 && y >= 0 ? "sea_lantern" : y == high - 1 ? "white_concrete" : color + "_stained_glass");
				for (int y = -4; y < high; y++) for (int w = -1; w < 3; w++) p.add(bar * 3 + w, y, out + 8, "black_concrete");
			}
			if (side == 0) booth(p, out + 8);
			else sign(p, out + 9, side);
			// Speakers as tall as a house.
			for (int c : new int[] {-half - 3, half + 2}) speaker(p, c, out + 7);
		}
		// Beams from the corners up to the mirror ball.
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) {
			int cx = x * (half + 6), cz = z * (half + 6);
			String color = x > 0 ? z > 0 ? "magenta" : "light_blue" : z > 0 ? "yellow" : "lime";
			tower(cx, cz, 2.6, 2.2, -7, 7, (a, y, c) -> Math.hypot(a - cx, c - cz) < 1 ? "sea_lantern" : Math.floorMod(y, 5) == 0 ? "black_concrete" : color + "_stained_glass");
			tower(cx, cz, 2.6, 2.6, 8, 8, (a, y, c) -> "black_concrete");
			s.set(cx, 9, cz, "sea_lantern");
			for (double t = 0.06; t < 0.86; t += 0.012) s.add((int) Math.round(cx * (1 - t)), (int) Math.round(9 + 8 * t), (int) Math.round(cz * (1 - t)), color + "_stained_glass");
		}
		shape(-4, 14, -4, 4, 22, 4, (x, y, z) -> {
			double d = Math.sqrt(x * x + (y - 18) * (y - 18) + z * z);
			return d <= 3.7 && d > 2.5 ? 1 : 0;
		}, (x, y, z) -> Math.floorMod(x + y + z, 3) == 0 ? "sea_lantern" : Math.floorMod(x - y + z, 2) == 0 ? "iron_block" : "light_gray_stained_glass");
		s.column(0, 22, 27, 0, "iron_chain[axis=y]");
		for (int x = -half + 2; x < half; x += 4) for (int z = -half + 2; z < half; z += 4) s.light(x, 2, z, 14);
		clouds(half + 12, -22, "purple_stained_glass");
	}

	/** Two records, a mixer and a wall of lights behind them. */
	private void booth(Place p, int out) {
		p.box(-10, -3, out, 10, 3, out + 7, (x, y, z) -> y == 3 ? Math.abs(x) == 10 || z == out ? "purple_concrete" : "black_concrete" : z == out ? (x + y & 1) == 0 ? "magenta_concrete" : "purple_concrete" : "black_concrete");
		for (int side : new int[] {-1, 1}) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			double d = Math.hypot(x, z);
			if (d <= 3.3) p.set(side * 6 + x, 4, out + 4 + z, d < 0.7 ? "white_concrete" : d < 1.6 ? side < 0 ? "red_concrete" : "light_blue_concrete" : Math.floorMod((int) Math.round(d * 2), 2) == 0 ? "black_concrete" : "gray_concrete");
		}
		for (int x = -1; x <= 1; x++) for (int z = 2; z <= 6; z++) p.set(x, 4, out + z, z == 2 ? RAINBOW[x + 3] + "_concrete" : (x + z & 1) == 0 ? "sea_lantern" : "gray_concrete");
		for (int side : new int[] {-1, 1}) {
			p.set(side * 9, 5, out + 2, "iron_block");
			p.set(side * 8, 5, out + 3, "iron_block");
		}
		for (int x = -11; x <= 11; x++) for (int y = 4; y <= 15; y++) {
			double d = Math.hypot(x, y - 7);
			if (d > 11.5) continue;
			p.set(x, y, out + 9, "black_concrete");
			p.set(x, y, out + 8, d > 10.4 ? "sea_lantern" : RAINBOW[Math.floorMod((int) Math.floor((Math.atan2(y - 7, x) + Math.PI) / Math.TAU * 16), 8)] + ((int) d % 3 == 0 ? "_stained_glass" : "_concrete"));
		}
	}

	private void speaker(Place p, int cx, int out) {
		p.box(cx - 2, -4, out, cx + 2, 9, out + 2, "black_concrete");
		for (int part = 0; part < 2; part++) {
			int cy = part == 0 ? 1 : 6;
			double w = part == 0 ? 2.3 : 1.5;
			for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) {
				double d = Math.hypot(x, y);
				if (d <= w) p.set(cx + x, cy + y, out, d < 0.6 ? "sea_lantern" : d < w - 0.8 ? "gray_concrete" : "light_gray_concrete");
			}
		}
	}

	private static final String[][] SIGNS = {
		{" ## ## ", "#######", "#######", " ##### ", "  ###  ", "   #   "},
		{"  #####", "  #   #", "  #   #", "  #   #", "### ###", "### ###"},
		{"   #   ", "   #   ", "#######", " ##### ", " ## ## ", "##   ##"}};

	/** A sign out of light: a heart, a note or a star. */
	private void sign(Place p, int out, int which) {
		String[] rows = SIGNS[which - 1];
		String color = which == 1 ? "magenta" : which == 2 ? "light_blue" : "yellow";
		for (int row = 0; row < rows.length; row++) for (int i = 0; i < 7; i++) {
			if (rows[row].charAt(i) != '#') continue;
			for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
				p.set((i - 3) * 2 + a, 21 - row * 2 + b, out, color + "_stained_glass");
				p.set((i - 3) * 2 + a, 21 - row * 2 + b, out + 1, "sea_lantern");
				p.set((i - 3) * 2 + a, 21 - row * 2 + b, out + 2, "black_concrete");
			}
		}
	}

	// Paint war

	private static final String WHITE = "white_concrete";

	/** White floors, ramps and blocks, the same from every side, so nobody starts with a better spot. */
	private void whiteHall() {
		s.disc(r, (x, z, d) -> {
			s.set(x, -1, z, WHITE);
			s.set(x, -2, z, "smooth_quartz");
			s.floor(x, z, 0);
		});
		// A square hill in the middle with steps on all sides, and an arch over it.
		for (int size = 5; size >= 3; size--) s.box(-size, 5 - size, -size, size, 5 - size, size, WHITE);
		for (int side = 0; side < 4; side++) {
			Place p = new Place(0, 0, 0, side);
			// Low walls to hide behind, with a gap in the middle.
			int out = (int) Math.round(r * 0.36) + 2;
			for (int x = 2; x <= 5; x++) for (int m : new int[] {-1, 1}) for (int y = 0; y < (x == 5 ? 3 : 2); y++) p.set(m * x, y, out, WHITE);
			// A bridge to run over and under, halfway to the edge.
			double a = Math.PI / 4;
			int far = (int) Math.round(r * 0.5);
			for (int i = -7; i <= 7; i++) for (int w = 0; w <= 2; w++) {
				int high = Math.min(3, 7 - Math.abs(i));
				int x = (int) Math.round(Math.cos(a) * (far + w - 1) - Math.sin(a) * i), z = (int) Math.round(Math.sin(a) * (far + w - 1) + Math.cos(a) * i);
				if (Math.hypot(x, z) > r - 2 || high < 1) continue;
				for (int y = Math.abs(i) > 3 ? 0 : high - 1; y < high; y++) {
					p.set(x, y, z, WHITE);
					p.add(x + 1, y, z, WHITE);
				}
			}
		}
		int around = Math.max(8, r / 3);
		for (int i = 0; i < around; i++) {
			int[] out = s.polar(Math.TAU * (i + 0.5) / around, r * 0.8);
			boolean clear = s.toStart(out[0], out[1]) >= 4;
			if (clear) s.box(out[0] - 1, 0, out[1] - 1, out[0] + 1, i % 2, out[1] + 1, WHITE);
		}
		// The wall, with every color there is on top.
		s.ring(r, r + 1.5, (x, z, d) -> {
			String color = RAINBOW[Math.floorMod((int) Math.floor((Math.atan2(z, x) + Math.PI) / Math.TAU * 32), 8)];
			for (int y = -2; y < 5; y++) s.set(x, y, z, y == 4 ? color + "_glazed_terracotta" : y == 3 ? "gray_concrete" : "smooth_quartz");
		});
		s.fence(5);
		// Whoever painted here before left their things around, as big as houses.
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8, x = Math.cos(a) * (r + 9), z = Math.sin(a) * (r + 9);
			String color = RAINBOW[i];
			switch (i % 4) {
				case 0, 2 -> tin(x, z, color, a);
				case 1 -> brush(x, z, color, a);
				default -> easel(x, z, a);
			}
		}
		for (int x = -r; x <= r; x += 9) for (int z = -r; z <= r; z += 9) if (Math.hypot(x, z) < r) s.light(x, 7, z, 14);
		clouds(r + 14, -22, "white_stained_glass");
	}

	/** A tin of paint that ran over on the side everyone sees. */
	private void tin(double x, double z, String color, double a) {
		tube(x, z, 4.8, 1.3, -6, 9, (px, y, pz) -> {
			double seen = Math.cos(Math.atan2(pz - z, px - x) - a);
			int drip = (int) Math.round(4 + 4 * s.noise(px, pz, 2, 67));
			return y == 9 || y == -6 ? "iron_block" : seen < -0.3 && y > 8 - drip ? color + "_concrete" : y > 1 && y < 6 ? color + "_concrete" : "light_gray_concrete";
		});
		tower(x, z, 3.6, 3.6, 8, 8, (px, y, pz) -> color + "_concrete");
		tower(x, z, 4.4, 4.4, -6, -6, (px, y, pz) -> "iron_block");
		// The handle.
		for (double t = 0; t <= Math.PI; t += 0.08) s.set((int) Math.round(x - Math.sin(a) * Math.cos(t) * 5), (int) Math.round(9 + Math.sin(t) * 6), (int) Math.round(z + Math.cos(a) * Math.cos(t) * 5), "iron_block");
		// A puddle that drips into the sky.
		s.around((int) Math.round(x), (int) Math.round(z), -1, 6.5, (px, pz, d) -> {
			if (d > 4.6 + s.noise(px, pz, 2.4, 68) * 1.8) return;
			s.set(px, -7, pz, color + "_concrete");
			if (chance(0.2)) for (int k = 1; k < 2 + s.random.nextInt(5); k++) s.set(px, -7 - k, pz, color + "_concrete");
		});
	}

	/** A brush that stands on its handle, with wet paint on its hair. */
	private void brush(double x, double z, String color, double a) {
		double lean = 0.16;
		for (int y = -8; y < 19; y++) {
			double w = y < 6 ? 1.1 + 0.5 * Math.sin((y + 8) / 14.0 * Math.PI) : y < 10 ? 2.1 : 2.3 - (y - 10) * 0.16, cx = x + Math.cos(a) * (y - 4) * lean, cz = z + Math.sin(a) * (y - 4) * lean;
			int fy = y;
			tower(cx, cz, w, w, y, y, (px, b, pz) -> fy < 6 ? "stripped_spruce_wood" : fy < 10 ? fy == 7 ? "gold_block" : "iron_block" : fy < 13 + s.noise(px, pz, 1.5, 69) * 1.5 ? "white_wool" : color + "_wool");
		}
	}

	/** A canvas on three legs, with somebody's first picture on it. */
	private void easel(double x, double z, double a) {
		double dx = -Math.sin(a), dz = Math.cos(a), bx = Math.cos(a), bz = Math.sin(a);
		for (int side : new int[] {-1, 1}) s.line(x + dx * side * 5, -8, z + dz * side * 5, x + dx * side * 1.5 + bx, 17, z + dz * side * 1.5 + bz, 0.6, "stripped_oak_wood");
		s.line(x + bx * 6, -8, z + bz * 6, x + bx, 15, z + bz, 0.6, "stripped_oak_wood");
		for (double w = -6.5; w <= 6.5; w += 0.45) for (int y = 0; y <= 11; y++) {
			int px = (int) Math.round(x + dx * w - bx), pz = (int) Math.round(z + dz * w - bz);
			boolean frame = Math.abs(w) > 5.9 || y == 0 || y == 11;
			double sun = Math.hypot(w - 3, y - 8.5), hill = 3.4 + 1.6 * Math.sin(w * 0.7);
			boolean house = Math.abs(w + 2) < 1.7 && y >= 3 && y <= 5, top = y > 5 && Math.abs(w + 2) < 8 - y;
			s.set(px, y, pz, frame ? "stripped_dark_oak_wood" : sun < 1.6 ? "yellow_concrete" : top ? "red_concrete" : house ? Math.abs(w + 2) < 0.5 && y < 5 ? "brown_concrete" : "orange_concrete" : y < hill ? "lime_concrete" : Math.hypot((w + 3) / 1.8, y - 9.3) < 1 ? "smooth_quartz" : "light_blue_concrete");
		}
		for (double w = -7; w <= 7; w += 0.45) s.set((int) Math.round(x + dx * w - bx * 1.6), -1, (int) Math.round(z + dz * w - bz * 1.6), "stripped_oak_wood");
	}

	// Build battle

	/** An island for everyone, all in one square, on a building site in the sky. */
	private void plots() {
		int edge = Build.HALF + 1, wx = 0, wz = 0;
		for (int i = 0; i < s.players; i++) {
			int[] at = s.start(i);
			for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) {
				int x = at[0] + dx, z = at[1] + dz, off = edge - Math.max(Math.abs(dx), Math.abs(dz));
				s.set(x, -1, z, off > 0 ? "grass_block" : (dx + dz & 3) == 0 ? "chiseled_stone_bricks" : "stone_bricks");
				double t = 1 - Math.min(1, Math.hypot(dx, dz) / (edge * 1.3));
				int down = (int) Math.round(1.6 + 9 * Math.pow(t, 0.8) + s.noise(x, z, 3.4, 62) * 1.6 + Math.max(0, s.noise(x, z, 2.1, 63)) * 4 * t);
				for (int k = 2; k <= down; k++) s.set(x, -k, z, off == 0 && k == 2 ? "stone_bricks" : k <= 3 ? "dirt" : stone(x, -k, z));
				if (chance(0.08)) for (int k = 1; k <= 1 + s.random.nextInt(4); k++) s.set(x, -down - k, z, "cave_vines_plant[berries=" + chance(0.4) + "]");
				s.floor(x, z, 0);
			}
			for (int x : new int[] {-edge, edge}) for (int z : new int[] {-edge, edge}) {
				s.set(at[0] + x, 0, at[1] + z, "stone_brick_wall");
				s.set(at[0] + x, 1, at[1] + z, "lantern");
			}
			wx = Math.max(wx, Math.abs(at[0]) + edge);
			wz = Math.max(wz, Math.abs(at[1]) + edge);
		}
		crane(wx + 8, wz + 7, -1);
		crane(-wx - 8, -wz - 7, 1);
		skeleton(wx + 9, -wz - 8);
		skeleton(-wx - 9, wz + 8);
		// Tools as big as trees, halfway along the sides.
		pencil(0, -wz - 11);
		hammer(wx + 11, 0);
		pencil(0, wz + 11);
		hammer(-wx - 11, 0);
		balloon(wx + 11, 15, -wz / 2.0, 4, "orange", "yellow");
		balloon(-wx - 11, 18, wz / 2.0, 4, "light_blue", "white");
		clouds(Math.max(wx, wz) + 12, -22, "white_stained_glass");
	}

	/** A tower crane on a rock of its own, with a crate on its hook. The arm goes over the building site. */
	private void crane(int x, int z, int towards) {
		isle(x, -3, z, 5, 8, "coarse_dirt", "dirt", this::stone);
		int top = 24;
		s.box(x - 2, -3, z - 2, x + 2, -3, z + 2, "smooth_stone");
		for (int y = -2; y < top; y++) for (int a = 0; a <= 1; a++) for (int c = 0; c <= 1; c++) s.set(x + a, y, z + c, Math.floorMod(y, 4) == a + 2 * c ? "black_concrete" : "yellow_concrete");
		for (int i = -7; i <= 22; i++) {
			int px = x + i * towards;
			for (int c = 0; c <= 1; c++) s.set(px, top, z + c, Math.floorMod(i, 4) == 0 ? "black_concrete" : "yellow_concrete");
			if (i > 1 && i < 21) {
				s.set(px, top + 2, z, "yellow_concrete");
				if (i % 2 == 0) s.set(px, top + 1, z, "yellow_stained_glass");
			}
		}
		s.box(x - 7 * towards - 1, top - 3, z - 1, x - 7 * towards + 1, top - 1, z + 2, "gray_concrete");
		s.box(x, top + 1, z, x + 1, top + 5, z + 1, (a, y, c) -> y == top + 5 ? "redstone_block" : "yellow_concrete");
		s.line(x, top + 5, z, x + 18 * towards, top + 3, z, 0.4, "iron_block");
		s.line(x, top + 5, z, x - 6 * towards, top + 1, z, 0.4, "iron_block");
		s.box(x + 2 * towards, top - 3, z, x + 3 * towards, top - 1, z + 1, (a, y, c) -> y == top - 2 ? "light_blue_stained_glass" : "yellow_concrete");
		int hook = x + 17 * towards;
		s.column(hook, top - 7, top - 1, z, "iron_chain[axis=y]");
		s.box(hook - 1, top - 10, z - 1, hook + 1, top - 8, z + 1, (a, y, c) -> Math.abs(a - hook) + Math.abs(c - z) + Math.abs(y - top + 9) == 3 ? "stripped_spruce_log" : "spruce_planks");
	}

	/** A building that isn't finished: beams, floors, and a wall that somebody started. */
	private void skeleton(int cx, int cz) {
		isle(cx, -3, cz, 6.2, 9, "coarse_dirt", "dirt", this::stone);
		s.box(cx - 4, -3, cz - 4, cx + 4, 17, cz + 4, (x, y, z) -> {
			int ax = Math.abs(x - cx), az = Math.abs(z - cz), up = Math.floorMod(y + 3, 5);
			boolean post = ax == 4 && az == 4 || ax == 4 && az == 0 || ax == 0 && az == 4;
			if (y > 12 && !(post && y < 16)) return null;
			if (post) return "red_terracotta";
			if (up == 0) return ax == 4 || az == 4 ? "red_terracotta" : y > 7 && x > cx ? null : "smooth_stone";
			if (y < 2 && (ax == 4 || az == 4)) return up == 2 && Math.min(ax, az) == 2 ? "glass" : "bricks";
			return y < 4 && az == 4 && x < cx + s.noise(y, z, 2, 70) * 3 ? "bricks" : null;
		});
		for (int y = -2; y < 13; y++) for (int a = -3; a <= 3; a += 3) s.add(cx + a, y, cz + 5, Math.floorMod(y + 3, 5) == 4 ? "spruce_slab[type=top]" : "bamboo_fence");
		for (int a = -4; a <= 4; a++) for (int y = 1; y < 13; y += 5) s.add(cx + a, y, cz + 5, "spruce_slab[type=top]");
	}

	private void pencil(int x, int z) {
		tower(x, z, 2.4, 2.4, -7, 13, (a, y, c) -> y < -4 ? "pink_concrete" : y < -2 ? "iron_block" : Math.floorMod((int) Math.round((Math.atan2(c - z, a - x) + Math.PI) / Math.TAU * 6), 2) == 0 ? "yellow_concrete" : "orange_concrete");
		tower(x, z, 2.4, 0.4, 14, 19, (a, y, c) -> y > 17 ? "black_concrete" : "stripped_birch_wood");
	}

	private void hammer(int x, int z) {
		tower(x, z, 1.4, 1.2, -9, 9, (a, y, c) -> y < -5 ? "red_concrete" : "stripped_oak_wood");
		s.box(x - 2, 10, z - 5, x + 2, 14, z + 5, (a, y, c) -> c - z > 3 ? Math.abs(a - x) < 2 && y > 10 && y < 14 ? "iron_block" : null : c - z < -1 ? Math.abs(a - x) * 2 + Math.abs(y - 12) < 5 + (c - z) ? "iron_block" : null : Math.abs(a - x) == 2 && (y == 10 || y == 14) ? null : "light_gray_concrete");
	}

	// Game Night

	/** The island between games: three circles to choose from, a podium, and stairs around a tower with a bell on top. */
	private void lobby() {
		s.disc(r, (x, z, d) -> {
			boolean edge = d > r - 1.3, ray = d > 4.5 && Math.abs(Math.sin(Math.atan2(z, x) * 4)) < 1.1 / d;
			s.set(x, -1, z, edge ? "smooth_quartz" : d < 4.2 ? (x + z & 1) == 0 ? "smooth_quartz" : "polished_andesite" : ray || Math.abs(d - 9.5) < 0.7 ? mix(x, 0, z, "smooth_quartz", "polished_diorite", "smooth_quartz") : s.noise(x, z, 4, 71) > 0.45 ? "moss_block" : "grass_block");
			double t = d / (r + 1);
			int down = (int) Math.round(1.6 + 13 * Math.pow(1 - t * t, 0.9) + s.noise(x, z, 4, 62) * 2 + Math.max(0, s.noise(x, z, 2.1, 63)) * 6 * (1 - t));
			for (int k = 2; k <= down; k++) s.set(x, -k, z, k <= 3 ? "dirt" : fade((k - 4) / 14.0 + s.cloud(x, -k, z, 3, 65) * 0.2, "stone", "andesite", "stone", "tuff", "deepslate"));
			if (chance(0.1)) for (int k = 1; k <= 1 + s.random.nextInt(5); k++) s.set(x, -down - k, z, "cave_vines_plant[berries=" + chance(0.4) + "]");
			s.floor(x, z, 0);
		});
		// Something soft to lean on, with gaps to be pushed through.
		for (int i = 0; i < 24; i++) {
			int[] at = s.polar(Math.TAU * i / 24, r - 0.6);
			s.set(at[0], 0, at[1], i % 3 == 0 ? "stone_bricks" : "stone_brick_wall");
			if (i % 3 == 0) {
				s.set(at[0], 1, at[1], "stone_brick_wall");
				s.set(at[0], 2, at[1], "lantern");
			}
		}
		// The three games, each in a ring of its color.
		String[] rims = {"red", "lime", "light_blue"};
		for (int i = 0; i < 3; i++) {
			int[] pad = Night.pads(i);
			String color = rims[i];
			s.around(pad[0], pad[1], -1, 3.7, (x, z, d) -> {
				s.set(x, -1, z, d < 0.5 ? "sea_lantern" : d > 2.9 ? "smooth_quartz" : d > 2.1 ? color + "_concrete" : d > 1.2 ? "smooth_quartz" : color + "_terracotta");
				s.clear(x, 0, z);
			});
			s.take(pad[0], pad[1], 4.2);
		}
		podium();
		// A thin tower with stairs around it. First to the bell gets a star.
		int top = Night.BELL[1];
		for (int y = 0; y < top; y++) s.set(0, y, 0, y == top - 1 ? "gold_block" : y % 4 == 3 ? "sea_lantern" : y % 4 == 1 ? "white_concrete" : "red_concrete");
		for (int i = 0; i < top - 1; i++) {
			double angle = Math.TAU * i * 0.17;
			s.set((int) Math.round(Math.cos(angle) * 2.6), i, (int) Math.round(Math.sin(angle) * 2.6), i % 2 == 0 ? "cherry_planks" : "smooth_quartz");
		}
		s.take(0, 0, 6);
		s.take(0, -10, 6.5);
		// Trees to sit under, and stalls with something to eat.
		for (int side : new int[] {-1, 1}) {
			tree(side * 13, 0, -7, "cherry", 9, 5, 0.5, 6, 3);
			s.take(side * 13, -7, 3);
			snack(side * 14, 0, side < 0 ? "red" : "light_blue");
			for (int a = -1; a <= 1; a++) s.set(side * 10 + a, 0, -4, stairs("cherry", "north"));
		}
		petals(0, 0, 0, r - 2);
		s.disc(r - 2, (x, z, d) -> {
			if (d < 6 || !chance(0.16) || !s.empty(x, 0, z) || s.toStart(x, z) < 1.5 || !s.get(x, -1, z).equals("grass_block") && !s.get(x, -1, z).equals("moss_block")) return;
			s.set(x, 0, z, s.pick("short_grass", "short_grass", "poppy", "dandelion", "azure_bluet", "pink_tulip", "oxeye_daisy", "cornflower"));
		});
		for (int i = 0; i < 4; i++) light(Math.cos(Math.TAU * i / 4 + 0.6) * 9, 5, Math.sin(Math.TAU * i / 4 + 0.6) * 9);
		// The fair around it: a big wheel, a tent, a carousel, balloons.
		s.ring(r + 1.5, r + 3, (x, z, d) -> {
			for (int y = 4; y < 20; y++) s.add(x, y, z, "barrier");
		});
		wheel(0, 9, r + 12);
		circus(-r - 9, -2, -8);
		carousel(r + 9, -1, -7);
		grassy(-r - 7, -5, 11, 4, 7);
		tree(-r - 7, -5, 11, "cherry", 6.5, 3.6, 0.52, 5, 3);
		fall(-r - 7, -5, 11, 4, 0, 14);
		grassy(r + 7, -6, 11, 4.4, 7);
		tree(r + 7, -6, 11, "oak", 6.5, 3.6, 0.52, 5, 2);
		fall(r + 7, -6, 11, 4.2, 0, 14);
		String[][] colors = {{"red", "white"}, {"yellow", "orange"}, {"lime", "yellow"}, {"magenta", "pink"}};
		for (int i = 0; i < 4; i++) {
			double a = Math.PI + Math.PI * (i + 0.5) / 4;
			balloon(Math.cos(a) * (r + 9), 9 + i * 5 % 8, Math.sin(a) * (r + 9), 3.6, colors[i][0], colors[i][1]);
		}
		clouds(r + 14, -23, "white_stained_glass");
	}

	/** Gold in the middle, with a wall of stars behind it. */
	private void podium() {
		String[] metals = {"gold_block", "iron_block", "waxed_copper_block"}, cloth = {"yellow", "light_gray", "orange"};
		for (int i = 0; i < 3; i++) {
			int[] step = Night.STEPS[i];
			int fi = i;
			s.box(step[0] - 1, 0, step[1] - 1, step[0] + 1, step[2] - 1, step[1] + 1, (x, y, z) -> y == step[2] - 1 ? x == step[0] && z == step[1] ? metals[fi] : "smooth_quartz" : z == step[1] + 1 && x == step[0] ? cloth[fi] + "_concrete" : "polished_andesite");
		}
		for (int x = -5; x <= 5; x++) for (int y = 0; y < 7; y++) {
			double arch = 6.4 - x * x * 0.12;
			if (y < arch) s.set(x, y, -13, Math.abs(x) == 5 || y + 1 >= arch ? "gold_block" : (x + y) % 4 == 0 ? "sea_lantern" : "purple_concrete");
		}
		for (int x : new int[] {-6, 6}) {
			s.column(x, 0, 4, -12, "polished_blackstone_wall");
			s.set(x, 5, -12, "lantern");
		}
	}

	/** Four posts, striped cloth, and a counter. */
	private void snack(int cx, int cz, String color) {
		for (int x : new int[] {-1, 1}) for (int z : new int[] {-2, 2}) s.column(cx + x, 0, 2, cz + z, "stripped_cherry_log");
		int in = -Integer.signum(cx);
		for (int z = -3; z <= 3; z++) for (int x = -2; x <= 2; x++) s.set(cx + x, x * in > 0 ? 3 : 4, cz + z, Math.floorMod(z, 2) == 0 ? color + "_wool" : "white_wool");
		for (int z = -1; z <= 1; z++) {
			s.set(cx + in, 0, cz + z, "cherry_planks");
			s.set(cx + in, 1, cz + z, z == 0 ? "cake" : "white_candle[candles=3,lit=true]");
			s.set(cx - in, 0, cz + z, s.pick("melon", "pumpkin", "barrel[facing=up]"));
		}
		s.take(cx, cz, 3);
	}

	/** A big wheel, with a cabin in every color. */
	private void wheel(int cx, int cy, int cz) {
		double wide = 12;
		grassy(cx, cy - 15, cz, 6, 8);
		for (double a = 0; a < Math.TAU; a += 0.03) for (int side : new int[] {-1, 1}) {
			s.set((int) Math.round(cx + Math.cos(a) * wide), (int) Math.round(cy + Math.sin(a) * wide), cz + side, Math.floorMod((int) Math.round(a / Math.TAU * 48), 4) == 0 ? "sea_lantern" : "white_concrete");
			s.set((int) Math.round(cx + Math.cos(a) * wide * 0.45), (int) Math.round(cy + Math.sin(a) * wide * 0.45), cz + side, "light_gray_concrete");
		}
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * i / 8;
			for (int side : new int[] {-1, 1}) s.line(cx, cy, cz + side, cx + Math.cos(a) * wide, cy + Math.sin(a) * wide, cz + side, 0.4, "white_concrete");
			int x = (int) Math.round(cx + Math.cos(a) * wide), y = (int) Math.round(cy + Math.sin(a) * wide);
			String color = RAINBOW[i];
			s.set(x, y, cz, "iron_chain[axis=y]");
			s.box(x - 1, y - 4, cz - 1, x + 1, y - 1, cz + 1, (px, b, pz) -> b == y - 1 ? color + "_concrete" : b == y - 4 ? color + "_concrete" : px != x && pz != cz ? color + "_concrete" : px == x && pz == cz ? null : b == y - 3 ? color + "_terracotta" : null);
		}
		tower(cx, cz, 1.6, 1.6, cy, cy, (x, y, z) -> "gold_block");
		s.box(cx - 1, cy - 1, cz - 2, cx + 1, cy + 1, cz + 2, (x, y, z) -> x == cx || y == cy ? "gold_block" : null);
		for (int side : new int[] {-3, 3}) for (int leg : new int[] {-4, 4}) s.line(cx, cy, cz + side, cx + leg, cy - 15, cz + side, 0.7, "red_concrete");
	}

	/** A round tent with stripes and a flag. */
	private void circus(int cx, int y, int cz) {
		grassy(cx, y, cz, 7.6, 10);
		Block stripes = (x, b, z) -> Math.floorMod((int) Math.floor((Math.atan2(z - cz, x - cx) + Math.PI) / Math.TAU * 16), 2) == 0 ? "red_wool" : "white_wool";
		tube(cx, cz, 5.6, 1.2, y, y + 3, (x, b, z) -> x > cx && Math.abs(z - cz) < 2 && b < y + 3 ? null : stripes.at(x, b, z));
		for (int up = 0; up < 8; up++) {
			double w = 6.4 * Math.pow(1 - up / 8.0, 1.35) + 0.3;
			tube(cx, cz, w, up > 5 ? 9 : 1.9, y + 4 + up, y + 4 + up, stripes);
		}
		for (int i = 0; i < 16; i++) {
			double a = Math.TAU * i / 16;
			s.set((int) Math.round(cx + Math.cos(a) * 6.3), y + 3, (int) Math.round(cz + Math.sin(a) * 6.3), i % 2 == 0 ? "yellow_wool" : "shroomlight");
		}
		flag(cx, y + 12, cz, 3, 3, "oak_fence", "yellow", "yellow");
		s.set(cx, y + 5, cz, "shroomlight");
	}

	/** Horses would run away, so it has little boats. */
	private void carousel(int cx, int y, int cz) {
		grassy(cx, y, cz, 7.2, 10);
		tower(cx, cz, 5.2, 5.2, y, y, (x, b, z) -> Math.hypot(x - cx, z - cz) > 4.3 ? "gold_block" : (x + z & 1) == 0 ? "pink_concrete" : "white_concrete");
		tower(cx, cz, 1.4, 1.4, y + 1, y + 5, (x, b, z) -> b % 2 == 0 ? "sea_lantern" : "yellow_concrete");
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * i / 6;
			int x = (int) Math.round(cx + Math.cos(a) * 3.8), z = (int) Math.round(cz + Math.sin(a) * 3.8);
			s.column(x, y + 1, y + 5, z, "end_rod[facing=up]");
			s.set(x, y + 2 + i % 2, z, RAINBOW[i] + "_concrete");
			s.set(x + (Math.abs(Math.sin(a)) > 0.5 ? 1 : 0), y + 2 + i % 2, z + (Math.abs(Math.sin(a)) > 0.5 ? 0 : 1), RAINBOW[i] + "_concrete");
		}
		for (int up = 0; up < 5; up++) {
			double w = 6 * Math.pow(1 - up / 5.0, 1.2) + 0.4;
			tube(cx, cz, w, up > 3 ? 9 : 2.2, y + 6 + up, y + 6 + up, (x, b, z) -> Math.floorMod((int) Math.floor((Math.atan2(z - cz, x - cx) + Math.PI) / Math.TAU * 12), 2) == 0 ? "light_blue_wool" : "white_wool");
		}
		s.set(cx, y + 11, cz, "gold_block");
	}
}
