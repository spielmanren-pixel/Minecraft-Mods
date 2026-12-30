package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A city at night, at the height of its roofs: neon, gardens, trampolines, and a very long way down. */
final class RoofMap extends Craft {
	private static final int STREET = -22;

	/** One building: its corners, how high its roof is, and what it's for. */
	private static final class House {
		final int x0, z0, x1, z1;
		int roof;
		boolean start, middle, far;
		int look;

		House(int x0, int z0, int x1, int z1) {
			this.x0 = x0;
			this.z0 = z0;
			this.x1 = x1;
			this.z1 = z1;
		}

		double mx() {
			return (x0 + x1) / 2.0;
		}

		double mz() {
			return (z0 + z1) / 2.0;
		}

		boolean in(int x, int z, int more) {
			return x >= x0 - more && x <= x1 + more && z >= z0 - more && z <= z1 + more;
		}
	}

	private record Wall(String main, String second, String edge, String dark) {
	}

	private static final Wall[] WALLS = {
		new Wall("bricks", "bricks", "smooth_stone", "black_stained_glass"),
		new Wall("gray_concrete", "light_gray_concrete", "black_concrete", "light_blue_stained_glass"),
		new Wall("deepslate_bricks", "deepslate_tiles", "polished_deepslate", "gray_stained_glass"),
		new Wall("cyan_terracotta", "light_gray_terracotta", "white_concrete", "black_stained_glass"),
		new Wall("white_terracotta", "smooth_sandstone", "brown_terracotta", "gray_stained_glass"),
		new Wall("blue_terracotta", "cyan_terracotta", "smooth_quartz", "blue_stained_glass"),
		new Wall("mud_bricks", "packed_mud", "smooth_sandstone", "black_stained_glass"),
	};
	private static final String[][] NEON = {{"magenta", "pearlescent_froglight"}, {"cyan", "sea_lantern"}, {"lime", "verdant_froglight"}, {"orange", "shroomlight"}, {"yellow", "ochre_froglight"}, {"pink", "pearlescent_froglight"}};
	private final List<House> houses = new ArrayList<>();

	RoofMap(Sketch s) {
		super(s);
		s.bottom = STREET;
	}

	void draw() {
		int reach = r + 13;
		int hub = r < 30 ? 5 : 6;
		// The middle one first, then the rest of the town around it.
		House middle = new House(-hub, -hub, hub, hub);
		middle.middle = true;
		int gap = 3;
		houses.add(middle);
		split(-reach, -reach, reach, -hub - gap - 1, 0);
		split(-reach, hub + gap + 1, reach, reach, 0);
		split(-reach, -hub, -hub - gap - 1, hub, 0);
		split(hub + gap + 1, -hub, reach, hub, 0);
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			House home = null;
			double best = 99;
			for (House h : houses) {
				double off = Math.hypot(Math.max(0, Math.max(h.x0 - p[0], p[0] - h.x1)), Math.max(0, Math.max(h.z0 - p[1], p[1] - h.z1)));
				if (off < best) {
					best = off;
					home = h;
				}
			}
			home.start = true;
		}
		streets();
		int n = 0;
		for (House h : houses) {
			double d = Math.hypot(h.mx(), h.mz());
			h.far = !h.start && !h.middle && d > r + 2;
			h.look = Math.floorMod(n++ * 3 + s.random.nextInt(2), WALLS.length);
			h.roof = h.middle ? 3 : h.start ? 0 : h.far ? 7 + s.random.nextInt(16) : (int) Math.round(0.6 + s.noise(h.mx(), h.mz(), 15, 241) * 4.4);
			walls(h);
		}
		// Where someone starts in the middle of an alley there's a steel platform.
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			s.around(p[0], p[1], -1, 3.2, (x, z, d) -> {
				if (s.solid(x, -1, z) || Math.max(Math.abs(x - p[0]), Math.abs(z - p[1])) > 2) return;
				s.set(x, -1, z, "polished_andesite");
				s.floor(x, z, 0);
			});
		}
		for (House h : houses) if (!h.far) roof(h);
		for (int i = 0; i < houses.size(); i++) for (int k = i + 1; k < houses.size(); k++) link(houses.get(i), houses.get(k));
		skyline();
		s.glow(6, 3, 11);
	}

	private void split(int x0, int z0, int x1, int z1, int depth) {
		int w = x1 - x0 + 1, l = z1 - z0 + 1, gap = depth < 2 ? 4 : 3, most = r < 30 ? 10 : 13;
		if (w <= most && l <= most || w < 12 && l < 12) {
			if (w > 3 && l > 3 && Math.hypot((x0 + x1) / 2.0, (z0 + z1) / 2.0) < r + 12) houses.add(new House(x0, z0, x1, z1));
			return;
		}
		boolean along = w > l || w == l && s.random.nextBoolean();
		int size = along ? w : l, cut = 5 + s.random.nextInt(Math.max(1, size - 10 - gap));
		cut = (int) Sketch.clamp((cut + (size - gap) / 2.0) / 2, 4, size - gap - 5);
		if (along) {
			split(x0, z0, x0 + cut, z1, depth + 1);
			split(x0 + cut + gap + 1, z0, x1, z1, depth + 1);
		} else {
			split(x0, z0, x1, z0 + cut, depth + 1);
			split(x0, z0 + cut + gap + 1, x1, z1, depth + 1);
		}
	}

	/** Wet asphalt with lines, and the lights of cars that never stop. */
	private void streets() {
		s.disc(r + 13.9, (x, z, d) -> {
			boolean side = false;
			for (House h : houses) side |= h.in(x, z, 1);
			s.set(x, STREET, z, side ? "smooth_stone" : s.noise(x, z, 4, 242) > 0.4 ? "gray_concrete" : "black_concrete");
			s.floor(x, z, STREET + 1);
			if (!side && chance(0.05)) {
				String light = s.pick("shroomlight", "redstone_lamp[lit=true]", "sea_lantern", "ochre_froglight");
				s.set(x, STREET, z, light);
			}
		});
	}

	private boolean here(int x, int z) {
		return Math.hypot(x, z) <= r + 13.5;
	}

	private void walls(House h) {
		Wall w = WALLS[h.look];
		int style = h.look % 3, floors = 4;
		String[] neon = NEON[Math.floorMod(h.x0 * 7 + h.z0 * 3, NEON.length)];
		s.box(h.x0, STREET + 1, h.z0, h.x1, h.roof - 1, h.z1, (x, y, z) -> {
			if (!here(x, z)) return null;
			boolean ex = x == h.x0 || x == h.x1, ez = z == h.z0 || z == h.z1;
			if (!ex && !ez) return y == h.roof - 1 ? "roof" : null;
			int up = h.roof - 2 - y, row = Math.floorMod(up, floors), along = ex ? z - h.z0 : x - h.x0, far = ex ? h.z1 - h.z0 : h.x1 - h.x0;
			if (ex && ez) return w.edge;
			if (y >= h.roof - 2) return y == h.roof - 1 ? w.edge : w.second;
			if (row == 0 || row == 3 && style != 1) return row == 0 && style == 1 ? w.main : row == 0 ? w.second : w.main;
			boolean pane = style == 0 ? along % 3 != 0 && along < far : style == 1 ? along % 4 != 0 : along % 3 == 1 || along % 3 == 2 && along < far - 1;
			if (!pane) return w.main;
			// Some people are still awake.
			int group = style == 0 ? along / 3 : along / 2;
			double awake = s.noise((h.x0 + group * 5 + (ex ? 37 : 0)) * 1.0, (up / floors * 7 + h.z0) * 1.0, 1.3, 243);
			return awake > 0.34 ? awake > 0.6 ? "ochre_froglight" : "redstone_lamp[lit=true]" : w.dark;
		});
		// The roof itself.
		String ground = h.look % 2 == 0 ? "smooth_stone" : "light_gray_concrete", second = h.look % 2 == 0 ? "andesite" : "gray_concrete";
		s.box(h.x0, h.roof - 1, h.z0, h.x1, h.roof - 1, h.z1, (x, y, z) -> {
			if (!here(x, z)) return null;
			s.floor(x, z, h.roof);
			boolean edge = x == h.x0 || x == h.x1 || z == h.z0 || z == h.z1;
			return edge ? w.edge : s.noise(x, z, 3.5, 244) > 0.3 ? second : ground;
		});
		// A sign that runs down one corner.
		if (h.far || chance(0.5)) {
			int side = s.random.nextInt(4), x = side % 2 == 0 ? h.x0 - 1 : h.x1 + 1, z = side < 2 ? h.z0 + 1 : h.z1 - 1, top = h.roof - 2;
			for (int y = top; y > top - 9; y--) if (here(x, z) && s.empty(x, y, z)) s.set(x, y, z, y == top || y == top - 8 ? "black_concrete" : y % 2 == 0 ? neon[1] : neon[0] + "_concrete");
		}
	}

	/** How far it is to the nearest start, or something in the way. */
	private boolean room(House h, int x0, int z0, int x1, int z1) {
		if (x0 <= h.x0 || z0 <= h.z0 || x1 >= h.x1 || z1 >= h.z1) return false;
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (s.toStart(x, z) < 2.4 || Math.hypot(x, z) > r + 0.5 || !s.empty(x, h.roof, z) || !s.solid(x, h.roof - 1, z)) return false;
		return true;
	}

	/** Something of this size somewhere on the roof: its corner, or null. */
	private int[] place(House h, int w, int l) {
		for (int i = 0; i < 30; i++) {
			int x = h.x0 + 1 + s.random.nextInt(Math.max(1, h.x1 - h.x0 - w)), z = h.z0 + 1 + s.random.nextInt(Math.max(1, h.z1 - h.z0 - l));
			if (room(h, x, z, x + w - 1, z + l - 1)) return new int[] {x, z};
		}
		return null;
	}

	private void roof(House h) {
		Wall w = WALLS[h.look];
		String[] neon = NEON[s.random.nextInt(NEON.length)];
		int y = h.roof;
		// A low wall with gaps, so there's cover, but never all the way around.
		for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) {
			boolean ex = x == h.x0 || x == h.x1, ez = z == h.z0 || z == h.z1;
			if (!ex && !ez || Math.hypot(x, z) > r + 1 || s.toStart(x, z) < 2) continue;
			int along = ex ? z - h.z0 : x - h.x0, far = ex ? h.z1 - h.z0 : h.x1 - h.x0;
			boolean open = along > 1 && along < far - 1 && (s.noise(x + h.x0, z, 3, 245) > -0.25 || Math.abs(along - far / 2) < 2);
			if (!open) s.set(x, y, z, ex && ez ? w.edge : slab(w.edge, false) != null ? slab(w.edge, false) : "smooth_stone_slab");
		}
		if (h.middle) {
			pad(h);
			return;
		}
		if (h.start) {
			int[] p = place(h, 2, 2);
			if (p != null) vent(p[0], y, p[1]);
			p = place(h, 3, 3);
			if (p != null) trampoline(p[0], y, p[1], neon[0]);
			// The stairs come out behind whoever starts here, never in front of them.
			for (int i = 0; i < 20; i++) {
				p = place(h, 1, 2);
				if (p == null || Math.hypot(p[0], p[1]) < s.startRadius) continue;
				hut(h, p[0], p[1]);
				break;
			}
			return;
		}
		int kind = Math.floorMod(h.x0 * 5 + h.z1 * 11 + houses.indexOf(h), 7);
		switch (kind) {
			case 0 -> garden(h);
			case 1 -> tank(h);
			case 2 -> pool(h, neon);
			case 3 -> sign(h);
			case 4 -> greenhouse(h);
			case 5 -> lounge(h, neon[0]);
			default -> machines(h);
		}
		for (int i = 0; i < 3; i++) {
			int[] p = i == 0 ? place(h, 3, 3) : place(h, 2, 2);
			if (p == null) continue;
			if (i == 0) trampoline(p[0], y, p[1], neon[0]);
			else if (chance(0.6)) vent(p[0], y, p[1]);
			else skylight(p[0], y, p[1]);
		}
		if (h.x1 - h.x0 > 6) hut(h, 0, 0);
	}

	/** Slime with a frame around it. Jump on it, and the next roof isn't far. */
	private void trampoline(int x, int y, int z, String color) {
		for (int a = 0; a < 3; a++) for (int c = 0; c < 3; c++) {
			boolean corner = a != 1 && c != 1;
			s.set(x + a, y - 1, z + c, corner ? color + "_concrete" : "slime_block");
		}
	}

	private void vent(int x, int y, int z) {
		for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) {
			s.set(x + a, y, z + c, "light_gray_concrete");
			s.set(x + a, y + 1, z + c, a == c ? "iron_trapdoor[facing=north,half=bottom,open=false]" : "smooth_stone_slab");
		}
	}

	private void skylight(int x, int y, int z) {
		for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) {
			s.set(x + a, y - 1, z + c, "ochre_froglight");
			s.set(x + a, y, z + c, "yellow_stained_glass");
		}
	}

	/** The top of the stairs: a small house with a door that's stuck open. */
	private void hut(House h, int px, int pz) {
		int[] p = place(h, 4, 4);
		if (p == null) return;
		Wall w = WALLS[h.look];
		int x = p[0], z = p[1], y = h.roof;
		s.box(x, y, z, x + 3, y + 3, z + 3, (a, b, c) -> {
			boolean ex = a == x || a == x + 3, ez = c == z || c == z + 3;
			if (b == y + 3) return ex || ez ? w.edge : "smooth_stone";
			if (!ex && !ez) return null;
			if (b < y + 2 && (a == x + 1 && ez || c == z + 2 && ex)) return null;
			return w.main;
		});
		s.set(x + 1, y + 2, z - 1, s.empty(x + 1, y + 2, z - 1) ? "wall_torch[facing=north]" : "smooth_stone");
		s.set(x + 2, y + 2, z + 1, "lantern[hanging=true]");
		s.set(x + 2, y + 4, z + 2, "lightning_rod[facing=up]");
		s.set(x + 1, y + 4, z + 1, "smooth_stone_slab");
	}

	/** Trees, benches and lamps between flower beds. */
	private void garden(House h) {
		int y = h.roof;
		for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
			if (Math.hypot(x, z) > r + 1 || s.toStart(x, z) < 2) continue;
			boolean path = Math.abs(x - h.mx()) < 1.2 || Math.abs(z - h.mz()) < 1.2;
			s.set(x, y - 1, z, path ? "smooth_stone" : "grass_block");
			if (!path && chance(0.4)) s.set(x, y, z, s.pick("short_grass", "poppy", "cornflower", "oxeye_daisy", "allium", "short_grass"));
		}
		for (int side : new int[] {-1, 1}) {
			int x = (int) Math.round(h.mx() + side * (h.x1 - h.x0) * 0.28), z = (int) Math.round(h.mz() + side * (h.z1 - h.z0) * 0.28);
			if (Math.hypot(x, z) < r - 1) tree(x, y, z, side > 0 ? "cherry" : "oak", between(5, 6.5), between(2.4, 3), 0.6, 4, 2);
			int lx = (int) Math.round(h.mx() + side * 2), lz = (int) Math.round(h.mz() - side * 2);
			if (s.toStart(lx, lz) > 2 && Math.hypot(lx, lz) < r) {
				s.set(lx, y, lz, "polished_blackstone_wall");
				s.set(lx, y + 1, lz, "polished_blackstone_wall");
				s.set(lx, y + 2, lz, "lantern");
			}
		}
	}

	/** Water for the whole house, on four legs. */
	private void tank(House h) {
		int[] p = place(h, 5, 5);
		if (p == null) {
			machines(h);
			return;
		}
		int x = p[0] + 2, z = p[1] + 2, y = h.roof;
		for (int a : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) s.column(x + a, y, y + 3, z + c, "stripped_dark_oak_log");
		for (int[] side : SIDES) s.set(x + side[0] * 2, y + 3, z + side[1] * 2, "dark_oak_fence");
		tower(x, z, 2.7, 2.7, y + 4, y + 4, (a, b, c) -> "dark_oak_planks");
		tower(x, z, 2.4, 2.4, y + 5, y + 8, (a, b, c) -> b == y + 6 || b == y + 8 ? "stripped_spruce_wood" : "spruce_planks");
		spire(x, y + 9, z, 2.9, 3, (a, b, c) -> "dark_oak_planks", null);
		for (int up = 0; up < 5; up++) {
			s.set(x, y + up, z, "stripped_dark_oak_log");
			s.set(x, y + up, z + 1, up < 4 ? "ladder[facing=south]" : "dark_oak_planks");
		}
	}

	/** Lit from below, with chairs around it. */
	private void pool(House h, String[] neon) {
		int[] p = place(h, 6, 4);
		boolean turned = p == null;
		if (turned) p = place(h, 4, 6);
		if (p == null) {
			lounge(h, neon[0]);
			return;
		}
		int w = turned ? 4 : 6, l = turned ? 6 : 4, y = h.roof;
		for (int a = 0; a < w; a++) for (int c = 0; c < l; c++) {
			boolean rim = a == 0 || c == 0 || a == w - 1 || c == l - 1;
			s.set(p[0] + a, y - 1, p[1] + c, rim ? "smooth_quartz" : "water");
			s.set(p[0] + a, y - 2, p[1] + c, rim ? "smooth_quartz" : (a + c) % 2 == 0 ? neon[1] : "light_blue_concrete");
		}
		if (s.empty(p[0], y, p[1])) s.set(p[0], y, p[1], "quartz_stairs[facing=north]");
		if (s.empty(p[0] + 1, y, p[1])) s.set(p[0] + 1, y, p[1], "lantern");
	}

	/** Big pictures made of light. */
	private void sign(House h) {
		String[][] pictures = {
			{".aa.aa.", "aaaaaaa", "aaaaaaa", ".aaaaa.", "..aaa..", "...a..."},
			{"...b...", "..bbb..", "bbbbbbb", ".bbbbb.", ".bb.bb.", "bb...bb"},
			{"b..b..b", "bb.b.bb", "bbbbbbb", "bbcbcbb", "bbbbbbb", "bbbbbbb"},
			{"...ccc.", "..ccc..", ".cccc..", "...cc..", "..cc...", "..c...."},
			{".ddddd.", "ddddddd", "dd.d.dd", "ddddddd", "d.ddd.d", ".d...d."}};
		String[] picture = pictures[s.random.nextInt(pictures.length)];
		boolean alongX = Math.abs(h.mz()) > Math.abs(h.mx());
		int back = alongX ? h.mz() > 0 ? h.z1 - 1 : h.z0 + 1 : h.mx() > 0 ? h.x1 - 1 : h.x0 + 1, from = (int) Math.round(alongX ? h.mx() : h.mz()) - 4, y = h.roof;
		if ((alongX ? h.x1 - h.x0 : h.z1 - h.z0) < 8) {
			machines(h);
			return;
		}
		for (int a = 0; a < 9; a++) for (int b = 0; b < 8; b++) {
			int x = alongX ? from + a : back, z = alongX ? back : from + a;
			if (Math.hypot(x, z) > r + 9) continue;
			boolean frame = a == 0 || a == 8 || b == 0 || b == 7;
			char c = frame ? ' ' : picture[6 - b].charAt(a - 1);
			s.set(x, y + 2 + b, z, frame ? "gray_concrete" : switch (c) {
				case 'a' -> "pearlescent_froglight";
				case 'b' -> "ochre_froglight";
				case 'c' -> "shroomlight";
				case 'd' -> "verdant_froglight";
				default -> "black_concrete";
			});
			if (b == 0 && (a == 1 || a == 7)) for (int down = 0; down < 2; down++) s.set(x, y + down, z, "iron_bars");
		}
	}

	private void greenhouse(House h) {
		int[] p = place(h, 6, 5);
		if (p == null) {
			garden(h);
			return;
		}
		int x = p[0], z = p[1], y = h.roof;
		s.box(x, y, z, x + 5, y + 3, z + 4, (a, b, c) -> {
			boolean ex = a == x || a == x + 5, ez = c == z || c == z + 4;
			if (b == y + 3) return c == z + 2 ? "waxed_oxidized_cut_copper" : "lime_stained_glass";
			if (!ex && !ez) return null;
			if (b < y + 2 && c == z + 2 && ex) return null;
			return ex && ez || a == x + 2 && ez ? "waxed_oxidized_cut_copper" : "glass";
		});
		for (int a = x + 1; a < x + 5; a++) for (int c : new int[] {z + 1, z + 3}) {
			s.set(a, y - 1, c, "farmland[moisture=7]");
			s.set(a, y, c, s.pick("wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"));
		}
		s.set(x + 2, y + 2, z + 2, "lantern[hanging=true]");
		s.set(x + 2, y + 3, z + 2, "waxed_oxidized_cut_copper");
	}

	/** Sofas, a bar and lights on a string. */
	private void lounge(House h, String color) {
		int[] p = place(h, 6, 6);
		if (p == null) {
			machines(h);
			return;
		}
		int x = p[0], z = p[1], y = h.roof;
		s.box(x, y - 1, z, x + 5, y - 1, z + 5, (a, b, c) -> (a + c & 1) == 0 ? "spruce_planks" : "stripped_spruce_wood");
		for (int a = 0; a < 4; a++) s.set(x + a, y, z, stairs("quartz", "north"));
		for (int c = 1; c < 3; c++) s.set(x, y, z + c, stairs("quartz", "west"));
		s.set(x + 2, y, z + 2, color + "_carpet");
		s.set(x + 3, y, z + 2, color + "_carpet");
		s.set(x + 1, y, z + 5, "barrel[facing=up]");
		s.set(x + 2, y, z + 5, "dark_oak_planks");
		s.set(x + 3, y, z + 5, "barrel[facing=up]");
		s.set(x + 2, y + 1, z + 5, "lantern");
		for (int a : new int[] {0, 5}) for (int c : new int[] {0, 5}) if (s.empty(x + a, y, z + c)) s.column(x + a, y, y + 3, z + c, "dark_oak_fence");
			else s.column(x + a, y + 1, y + 3, z + c, "dark_oak_fence");
		for (int k = 0; k <= 5; k++) for (int c : new int[] {0, 5}) {
			s.set(x + k, y + 4, z + c, "dark_oak_slab");
			if (k == 2 || k == 4) s.set(x + k, y + 3, z + c, "lantern[hanging=true]");
		}
	}

	private void machines(House h) {
		int y = h.roof;
		for (int i = 0; i < 3; i++) {
			int[] p = place(h, 3, 2);
			if (p == null) return;
			for (int a = 0; a < 3; a++) for (int c = 0; c < 2; c++) {
				s.set(p[0] + a, y, p[1] + c, i == 0 ? "light_gray_concrete" : "gray_concrete");
				if (i == 0) s.set(p[0] + a, y + 1, p[1] + c, a == 1 ? "black_concrete" : "light_gray_concrete");
			}
			if (i == 1) s.column(p[0] + 1, y + 1, y + 5, p[1], "iron_bars");
			if (i == 1) s.set(p[0] + 1, y + 6, p[1], "redstone_lamp[lit=true]");
			if (i == 2) s.set(p[0], y + 1, p[1], "campfire");
		}
	}

	/** Where the helicopter lands, and where everyone wants to be. */
	private void pad(House h) {
		int y = h.roof;
		s.box(h.x0 + 1, y - 1, h.z0 + 1, h.x1 - 1, y - 1, h.z1 - 1, (x, b, z) -> {
			double d = Math.hypot(x, z), out = h.x1 - 1.6;
			boolean letter = Math.abs(z) <= 2 && Math.abs(x) == 2 || z == 0 && Math.abs(x) < 2;
			return letter ? "white_concrete" : Math.abs(d - out) < 0.6 ? "yellow_concrete" : d < out ? "gray_concrete" : "smooth_stone";
		});
		for (int a : new int[] {-h.x1 + 1, h.x1 - 1}) for (int c : new int[] {-h.z1 + 1, h.z1 - 1}) {
			s.set(a, y - 1, c, "sea_lantern");
			s.set(a, y, c, "red_stained_glass");
		}
		if (r > 30) {
			// Nobody knows who parked it like that.
			Place p = new Place(0, y, -h.z1 + 2, 1);
			for (int c = -3; c <= 3; c++) {
				if (c == -3 || c == 3) p.set(1, 0, c, "iron_bars");
				p.set(0, 1, c, c > 1 ? "light_blue_stained_glass" : "red_concrete");
				p.set(0, 2, c, c > 1 ? "light_blue_stained_glass" : c < -1 ? "white_concrete" : "red_concrete");
			}
			p.set(0, 0, -1, "iron_bars");
			p.set(0, 0, 1, "iron_bars");
			p.set(1, 0, -3, "smooth_stone");
			p.clear(1, 0, -3);
			p.clear(1, 0, 3);
			for (int c = -7; c < -3; c++) p.set(0, 2, c, c == -7 ? "red_concrete" : "white_concrete");
			p.set(0, 3, -7, "red_concrete");
			p.set(0, 3, 0, "iron_bars");
			for (int c = -4; c <= 4; c++) p.set(0, 4, c, "smooth_stone_slab");
			for (int a = -4; a <= 4; a++) p.set(a, 4, 0, "smooth_stone_slab");
		}
		s.heart = y;
		s.take(0, 0, 3);
	}

	/** Planks, steel and ladders, so there's always a way that needs no jump. */
	private void link(House a, House b) {
		if (a.far || b.far) return;
		boolean alongX;
		int from, to, low, high;
		int zo = Math.max(a.z0, b.z0), zu = Math.min(a.z1, b.z1), xo = Math.max(a.x0, b.x0), xu = Math.min(a.x1, b.x1);
		House one = a, two = b;
		if (zu - zo >= 3) {
			alongX = true;
			if (a.x0 > b.x0) {
				one = b;
				two = a;
			}
			from = one.x1;
			to = two.x0;
			low = zo;
			high = zu;
		} else if (xu - xo >= 3) {
			alongX = false;
			if (a.z0 > b.z0) {
				one = b;
				two = a;
			}
			from = one.z1;
			to = two.z0;
			low = xo;
			high = xu;
		} else return;
		int gap = to - from;
		if (gap < 2 || gap > 7) return;
		int mid = (low + high) / 2;
		double far = alongX ? Math.hypot((from + to) / 2.0, mid) : Math.hypot(mid, (from + to) / 2.0);
		if (far > r - 1) return;
		int bottom = Math.min(one.roof, two.roof), top = Math.max(one.roof, two.roof), rise = top - bottom;
		for (int w = 0; w <= 1; w++) {
			int side = mid + w;
			// Open the low walls at both ends.
			for (int end : new int[] {from, to}) for (int y = 0; y < 3; y++) {
				int x = alongX ? end : side, z = alongX ? side : end;
				s.clear(x, (end == from ? one.roof : two.roof) + y, z);
			}
			if (rise <= 1) {
				for (int k = from + 1; k < to; k++) {
					int x = alongX ? k : side, z = alongX ? side : k;
					if (s.empty(x, bottom - 1, z)) {
						s.set(x, bottom - 1, z, w == 0 ? "spruce_planks" : "stripped_spruce_wood");
						s.floor(x, z, bottom);
					}
				}
				continue;
			}
			// Steel at the lower roof, and a ladder up the wall of the higher one.
			boolean up = two.roof > one.roof;
			for (int k = from + 1; k < to; k++) {
				int x = alongX ? k : side, z = alongX ? side : k;
				if (!s.empty(x, bottom - 1, z)) continue;
				s.set(x, bottom - 1, z, "polished_andesite");
				s.floor(x, z, bottom);
			}
			int at = up ? to - 1 : from + 1;
			String facing = alongX ? up ? "west" : "east" : up ? "north" : "south";
			for (int y = bottom; y < top; y++) {
				int x = alongX ? at : side, z = alongX ? side : at;
				s.set(x, y, z, "ladder[facing=" + facing + "]");
				int wx = alongX ? up ? to : from : side, wz = alongX ? side : up ? to : from;
				if (!s.solid(wx, y, wz)) s.set(wx, y, wz, "polished_andesite");
			}
		}
		// Lights over some of the alleys.
		if (chance(0.5) && gap > 2) {
			int y = top + 3, side = high - 1;
			for (int end : new int[] {from, to}) {
				int x = alongX ? end : side, z = alongX ? side : end, base = end == from ? one.roof : two.roof;
				for (int up = base; up <= y; up++) if (s.empty(x, up, z) || !s.solid(x, up, z)) s.set(x, up, z, "polished_blackstone_wall");
			}
			for (int k = from + 1; k < to; k++) {
				int x = alongX ? k : side, z = alongX ? side : k;
				s.set(x, y, z, k % 2 == 0 ? "lantern[hanging=true]" : "iron_chain[axis=" + (alongX ? "x" : "z") + "]");
				if (k % 2 == 0) s.set(x, y + 1, z, "smooth_stone_slab");
			}
		}
	}

	/** What stands around the fight: crowns, masts and red lights on the tallest towers. */
	private void skyline() {
		for (House h : houses) {
			if (!h.far) continue;
			int x = (int) Math.round(h.mx()), z = (int) Math.round(h.mz()), y = h.roof;
			if (!here(x, z)) continue;
			Wall w = WALLS[h.look];
			int steps = Math.min(3, (26 - y) / 3), half = Math.min(h.x1 - h.x0, h.z1 - h.z0) / 2;
			for (int k = 1; k <= steps && half - k * 2 + 1 > 0; k++) {
				int out = half - k * 2 + 1, from = y + (k - 1) * 3;
				s.box(x - out, from, z - out, x + out, from + 2, z + out, (a, b, c) -> {
					if (!here(a, c) || Math.max(Math.abs(a - x), Math.abs(c - z)) < out && b < from + 2) return null;
					return b == from + 2 ? w.edge : (a + c) % 3 == 0 ? "ochre_froglight" : w.main;
				});
			}
			int top = y;
			while (top < 27 && !s.empty(x, top, z)) top++;
			if (h.look % 2 == 0) {
				for (int up = top; up < Math.min(30, top + 5); up++) s.set(x, up, z, "iron_bars");
				s.set(x, Math.min(30, top + 5), z, "redstone_lamp[lit=true]");
			}
		}
	}
}
