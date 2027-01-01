package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** The roofs of a city in the evening. Every roof has one thing on it, and the streets are a long way down. */
final class RoofMap extends Site {
	private static final int STREET = -22, GAP = 4;

	/** One building, from corner to corner. */
	private static final class Block {
		int x0, z0, x1, z1, roof, look;
		final int most;
		/** 0 the one in the middle, 1 where people start, 2 in between, 3 around all of it. */
		final int kind;

		Block(int cx, int cz, int half, int most, int kind) {
			x0 = cx - half;
			x1 = cx + half;
			z0 = cz - half;
			z1 = cz + half;
			this.most = most;
			this.kind = kind;
		}

		boolean near(Block b, int gap) {
			return x0 - gap <= b.x1 && x1 + gap >= b.x0 && z0 - gap <= b.z1 && z1 + gap >= b.z0;
		}

		int wide() {
			return x1 - x0 + 1;
		}

		int deep() {
			return z1 - z0 + 1;
		}

		int mx() {
			return Math.floorDiv(x0 + x1, 2);
		}

		int mz() {
			return Math.floorDiv(z0 + z1, 2);
		}
	}

	/** What a house is built of: its wall, its piers, its ledge, and what lies on its roof. */
	private static final String[][] LOOKS = {{"bricks", "bricks", "smooth_quartz", "light_gray_terracotta"}, {"white_terracotta", "smooth_sandstone", "smooth_quartz", "terracotta"}, {"deepslate_tiles", "polished_deepslate", "polished_andesite", "andesite"},
			{"cyan_terracotta", "polished_andesite", "polished_andesite", "polished_deepslate"}, {"terracotta", "mud_bricks", "smooth_sandstone", "spruce_planks"}};
	private final List<Block> blocks = new ArrayList<>();

	RoofMap(Sketch s) {
		super(s);
		s.bottom = STREET;
	}

	@Override
	void draw() {
		plan();
		streets();
		for (Block b : blocks) walls(b);
		// Bridges between neighbors, the shortest first, and no roof without a way to all the others.
		List<Block[]> pairs = new ArrayList<>();
		for (int i = 0; i < blocks.size(); i++) for (int k = i + 1; k < blocks.size(); k++) if (blocks.get(i).kind != 3 && blocks.get(k).kind != 3 && gap(blocks.get(i), blocks.get(k)) < 99) pairs.add(new Block[] {blocks.get(i), blocks.get(k)});
		pairs.sort(java.util.Comparator.comparingInt(p -> gap(p[0], p[1])));
		java.util.Map<Block, Block> with = new java.util.HashMap<>();
		List<int[]> made = new ArrayList<>();
		java.util.Map<Block, Integer> ways = new java.util.HashMap<>();
		// Two bridges never cross, unless there's no other way at all.
		for (int turn = 0; turn < 2; turn++) {
			if (turn == 1) corners(with);
			for (Block[] p : pairs) {
			Block a = root(with, p[0]), b = root(with, p[1]);
			// More than what's needed only where a roof has just one or two so far.
			if (a == b && (turn > 0 || gap(p[0], p[1]) > 8 || ways.getOrDefault(p[0], 0) > 1 && ways.getOrDefault(p[1], 0) > 1)) continue;
			int[] over = between(p[0], p[1]);
			boolean cross = false;
			for (int[] m : made) cross |= over[0] <= m[2] + 1 && over[2] >= m[0] - 1 && over[1] <= m[3] + 1 && over[3] >= m[1] - 1;
			if (cross && turn == 0) continue;
			made.add(over);
			ways.merge(p[0], 1, Integer::sum);
			ways.merge(p[1], 1, Integer::sum);
			with.put(a, b);
			link(p[0], p[1]);
			}
		}
		for (Block b : blocks) if (b.kind == 0) pad(b);
		else if (b.kind == 3) crown(b);
		else top(b);
	}

	// The plan of the town: every house grows until it meets the street of another one

	private void plan() {
		blocks.add(new Block(0, 0, r < 30 ? 4 : 6, r < 30 ? 9 : 13, 0));
		for (int i = 0; i < s.players; i++) {
			int[] p = s.start(i);
			Block home = new Block(p[0], p[1], 2, r < 30 ? 11 : 13, 1), with = null;
			for (Block b : blocks) if (b.kind == 1 && b.near(home, GAP + 1)) with = b;
			if (with == null) blocks.add(home);
			else {
				// Two who start close to each other share a roof.
				with.x0 = Math.min(with.x0, home.x0);
				with.z0 = Math.min(with.z0, home.z0);
				with.x1 = Math.max(with.x1, home.x1);
				with.z1 = Math.max(with.z1, home.z1);
			}
		}
		grow(2);
		for (int ring = 0; ring < 5; ring++) for (int i = 0; i < 24; i++) {
			double a = Math.TAU * i / 24 + ring * 0.13, d = r * (0.42 + ring * 0.14);
			seed(new Block((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d), 3, 13, 2));
		}
		grow(12);
		for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 48; i++) {
			double a = Math.TAU * i / 48, d = r + 9 - ring * 2;
			seed(new Block((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d), 3, 11, 3));
		}
		grow(8);
		int n = 0;
		for (Block b : blocks) {
			b.look = Math.floorMod(n++ * 2, LOOKS.length);
			double a = Math.atan2(b.mz(), b.mx());
			b.roof = b.kind == 0 ? 3 : b.kind == 1 ? 0 : b.kind == 2 ? 1 + Math.floorMod(b.mx() * 3 + b.mz() * 5, 3) : 5 + (int) Math.round(9 * Math.pow(0.5 + 0.5 * Math.sin(a * 2 + 2.4), 1.5) + Math.floorMod(b.mx() * 7 + b.mz() * 3, 9));
		}
	}

	private void seed(Block b) {
		if (!fits(b)) return;
		for (Block other : blocks) if (b.near(other, GAP + 1)) return;
		blocks.add(b);
	}

	private boolean fits(Block b) {
		double far = 0;
		for (int x : new int[] {b.x0, b.x1}) for (int z : new int[] {b.z0, b.z1}) far = Math.max(far, far(x, z));
		return far < (b.kind == 3 ? r + 13.5 : r + 3) && (b.kind != 3 || far(b.mx(), b.mz()) > r + 1);
	}

	private void grow(int times) {
		for (int t = 0; t < times; t++) for (Block b : blocks) for (int side = 0; side < 4; side++) {
			if (side % 2 == 0 && b.wide() >= b.most || side % 2 == 1 && b.deep() >= b.most) continue;
			int dir = side < 2 ? 1 : -1;
			if (side == 0) b.x1++;
			if (side == 1) b.z1++;
			if (side == 2) b.x0--;
			if (side == 3) b.z0--;
			boolean ok = fits(b);
			for (Block other : blocks) ok &= other == b || !b.near(other, GAP + 1);
			if (ok) continue;
			if (side == 0) b.x1--;
			if (side == 1) b.z1--;
			if (side == 2) b.x0++;
			if (side == 3) b.z0++;
		}
	}

	// Houses

	/** Lit from the shops, with lamps along every house and cars in between. */
	private void streets() {
		int[][] close = new int[r * 2 + 41][r * 2 + 41];
		int o = r + 20;
		s.disc(r + 13.9, (x, z, d) -> {
			int c = 99;
			for (Block b : blocks) c = Math.min(c, Math.max(Math.max(b.x0 - x, x - b.x1), Math.max(b.z0 - z, z - b.z1)));
			close[x + o][z + o] = c;
			s.set(x, STREET, z, c <= 1 ? "smooth_stone" : c == 2 ? "gray_concrete" : "gray_concrete");
			// Stripes to walk over, where two streets meet.
			if (c >= 2 && c <= 6) for (Block b : blocks) {
				boolean over = x > b.x1 && x < b.x1 + 7 && z >= b.z1 - 2 && z <= b.z1, side = z > b.z1 && z < b.z1 + 7 && x >= b.x1 - 2 && x <= b.x1;
				if (over && Math.floorMod(x, 2) == 0 || side && Math.floorMod(z, 2) == 0) s.set(x, STREET, z, "white_concrete");
			}
			if (c == 1 && Math.floorMod(x + z, 6) == 0) {
				for (int y = 1; y < 3; y++) s.set(x, STREET + y, z, "polished_blackstone_wall");
				s.set(x, STREET + 3, z, "lantern");
			}
			s.floor(x, z, STREET + 1);
		});
		String[] paint = {"red_concrete", "white_concrete", "yellow_concrete", "light_blue_concrete", "black_concrete", "yellow_concrete"};
		for (int i = 0; i < 90 * k * k; i++) {
			int x = s.random.nextInt(2 * r) - r, z = s.random.nextInt(2 * r) - r;
			boolean along = s.random.nextBoolean(), ok = true;
			for (int u = -3; u <= 3 && ok; u++) for (int v = -1; v <= 2 && ok; v++) {
				int px = x + (along ? u : v), pz = z + (along ? v : u);
				ok = Math.abs(px) < o && Math.abs(pz) < o && close[px + o][pz + o] >= (v < 0 || v > 1 ? 1 : 2) && close[px + o][pz + o] < 9 && s.empty(px, STREET + 1, pz);
			}
			if (!ok) continue;
			String color = paint[s.random.nextInt(paint.length)];
			for (int u = -2; u <= 2; u++) for (int v = 0; v < 2; v++) {
				int px = x + (along ? u : v), pz = z + (along ? v : u);
				s.set(px, STREET + 1, pz, u == -2 ? "ochre_froglight" : u == 2 ? "redstone_block" : color);
				if (Math.abs(u) < 2) s.set(px, STREET + 2, pz, u == 0 ? color : "gray_stained_glass");
			}
		}
		// Shops with an awning.
		String[][] cloth = {{"red_wool", "white_wool"}, {"green_wool", "white_wool"}, {"yellow_wool", "white_wool"}};
		for (Block b : blocks) if (b.kind != 3 && Math.floorMod(b.mx() + b.mz(), 3) != 0) for (int x = b.x0 - 1; x <= b.x1 + 1; x++) for (int z = b.z0 - 1; z <= b.z1 + 1; z++) {
			boolean ex = x < b.x0 || x > b.x1, ez = z < b.z0 || z > b.z1;
			if (ex != ez) s.set(x, STREET + 4, z, cloth[Math.floorMod(b.mx(), 3)][Math.floorMod(ex ? z : x, 2)]);
		}
	}

	/** Piers from the street to the roof, windows between them, and a ledge that sticks out on top. */
	private void walls(Block b) {
		String[] look = LOOKS[b.look];
		for (int x = b.x0; x <= b.x1; x++) for (int z = b.z0; z <= b.z1; z++) {
			boolean ex = x == b.x0 || x == b.x1, ez = z == b.z0 || z == b.z1;
			s.set(x, b.roof - 1, z, ex || ez ? look[2] : look[3]);
			s.floor(x, z, b.roof);
			if (!ex && !ez) continue;
			int along = ex ? z - b.z0 : x - b.x0, far = ex ? b.z1 - b.z0 : b.x1 - b.x0, from = (far + 1) % 3;
			// Bays of two windows and a pier, and whatever is left over goes to the corners.
			int in = along - (from + 1) / 2;
			boolean pier = ex && ez || in < 0 || in > far - from || Math.floorMod(in, 3) == 0;
			for (int y = b.kind == 3 ? -4 : STREET + 1; y < b.roof - 1; y++) {
				int up = b.roof - 2 - y, row = up % 4, floor = up / 4, bay = Math.floorDiv(in, 3);
				if (up == 0) s.set(x, y, z, look[0]);
				else if (y < STREET + 4 && b.kind != 3) {
					s.set(x, y, z, pier ? look[1] : y == STREET + 3 ? look[2] : "glass");
					// Shelves behind the shop window, and light on them.
					if (!pier && !(ex && ez)) {
						int ix = ex ? x == b.x0 ? 1 : -1 : 0, iz = ez ? z == b.z0 ? 1 : -1 : 0;
						if (x + ix * 2 > b.x0 && x + ix * 2 < b.x1 && z + iz * 2 > b.z0 && z + iz * 2 < b.z1) {
							s.set(x + ix * 2, y, z + iz * 2, y == STREET + 1 ? "birch_planks" : Math.floorMod(in, 3) == 1 ? "bookshelf" : "shroomlight");
							if (y == STREET + 2) s.light(x + ix, y, z + iz, 14);
						}
					}
				}
				else if (pier) s.set(x, y, z, look[1]);
				else if (row == 1 || row == 2) {
					// Somebody's at home in every fourth room or so.
					boolean lit = Math.floorMod((bay * 31 + floor * 17 + b.x0 * 7 + b.z0 * 3 + (ex ? 5 : 0)) * 2654435, 100) < (floor > 3 ? 20 : 34);
					s.set(x, y, z, lit ? "ochre_froglight" : "black_stained_glass");
				} else s.set(x, y, z, look[0]);
			}
			if (b.kind == 3) for (int y = STREET + 1; y < -4; y++) s.set(x, y, z, look[0]);
		}
		// The ledge.
		String stairs = Tones.steps(look[2]) + "_stairs[facing=", slab = Tones.steps(look[2]) + "_slab";
		for (int x = b.x0 - 1; x <= b.x1 + 1; x++) for (int z = b.z0 - 1; z <= b.z1 + 1; z++) {
			boolean ex = x < b.x0 || x > b.x1, ez = z < b.z0 || z > b.z1;
			if (!ex && !ez) continue;
			String facing = ex ? x < b.x0 ? "east" : "west" : z < b.z0 ? "south" : "north";
			s.set(x, b.roof - 1, z, stairs + facing + ",half=top]");
			s.floor(x, z, b.roof);
		}
		if (b.kind != 3) for (int x = b.x0 - 1; x <= b.x1 + 1; x++) for (int z = b.z0 - 1; z <= b.z1 + 1; z++) {
			boolean corner = (x <= b.x0 || x >= b.x1) && (z <= b.z0 || z >= b.z1);
			if (corner && (x < b.x0 || x > b.x1 || z < b.z0 || z > b.z1)) s.set(x, b.roof, z, slab);
		}
	}

	private static Block root(java.util.Map<Block, Block> with, Block b) {
		while (with.getOrDefault(b, b) != b) b = with.get(b);
		return b;
	}

	/** How wide the street between two of them is, or 99 when they don't face each other or something stands in between. */
	private int gap(Block a, Block b) {
		int over = Math.min(a.x1, b.x1) - Math.max(a.x0, b.x0), beside = Math.min(a.z1, b.z1) - Math.max(a.z0, b.z0);
		if (over >= 1 == beside >= 1) return 99;
		boolean along = beside >= 1;
		int from = along ? Math.min(a.x1, b.x1) : Math.min(a.z1, b.z1), to = along ? Math.max(a.x0, b.x0) : Math.max(a.z0, b.z0), mid = along ? (Math.max(a.z0, b.z0) + Math.min(a.z1, b.z1)) / 2 : (Math.max(a.x0, b.x0) + Math.min(a.x1, b.x1)) / 2;
		for (Block c : blocks) if (c != a && c != b && (along ? c.x1 > from && c.x0 < to && c.z1 >= mid - 2 && c.z0 <= mid + 2 : c.z1 > from && c.z0 < to && c.x1 >= mid - 2 && c.x0 <= mid + 2)) return 99;
		return to - from - 1;
	}

	/** Roofs that only meet at their corners get a bridge from one corner to the other. */
	private void corners(java.util.Map<Block, Block> with) {
		List<Block[]> near = new ArrayList<>();
		for (int i = 0; i < blocks.size(); i++) for (int k = i + 1; k < blocks.size(); k++) if (blocks.get(i).kind != 3 && blocks.get(k).kind != 3 && apart(blocks.get(i), blocks.get(k)) < 13) near.add(new Block[] {blocks.get(i), blocks.get(k)});
		near.sort(java.util.Comparator.comparingDouble(p -> apart(p[0], p[1])));
		for (Block[] p : near) {
			Block a = root(with, p[0]), b = root(with, p[1]);
			if (a == b) continue;
			with.put(a, b);
			Block from = p[0].roof <= p[1].roof ? p[0] : p[1], to = from == p[0] ? p[1] : p[0];
			double sx = Math.signum(to.mx() - from.mx()), sz = Math.signum(to.mz() - from.mz()), low = from.roof + (from.kind == 0 ? 1 : 0), high = to.roof + (to.kind == 0 ? 1 : 0);
			double x1 = to.mx() - sx * (to.wide() / 2 - (to.kind == 0 ? 1.5 : 1)), z1 = to.mz() - sz * (to.deep() / 2 - (to.kind == 0 ? 1.5 : 1)), x0 = from.mx() + sx * (from.wide() / 2 - 1), z0 = from.mz() + sz * (from.deep() / 2 - 1), l = far(x1 - x0, z1 - z0), more = Math.max(0, (high - low) * 2 - l + 2);
			if (to.kind == 0) {
				// Onto the round deck, straight towards its middle.
				double a1 = Math.atan2(z0, x0), wide = to.wide() / 2.0 - 0.5;
				x1 = Math.cos(a1) * wide;
				z1 = Math.sin(a1) * wide;
				l = far(x1 - x0, z1 - z0);
				more = Math.max(0, (high - low) * 2 - l + 2);
			}
			ramp(x0 - (x1 - x0) / l * more, low, z0 - (z1 - z0) / l * more, x1, high, z1, 1.2, "polished_deepslate", null);
		}
	}

	private static double apart(Block a, Block b) {
		return far(Math.max(0, Math.max(a.x0 - b.x1, b.x0 - a.x1)), Math.max(0, Math.max(a.z0 - b.z1, b.z0 - a.z1)));
	}

	/** The air a bridge between these two takes, from corner to corner. */
	private static int[] between(Block a, Block b) {
		int x0 = Math.max(a.x0, b.x0), x1 = Math.min(a.x1, b.x1), z0 = Math.max(a.z0, b.z0), z1 = Math.min(a.z1, b.z1);
		if (z1 - z0 >= 1) return new int[] {x1 + 1, (z0 + z1) / 2 - 1, x0 - 1, (z0 + z1) / 2 + 1};
		return new int[] {(x0 + x1) / 2 - 1, z1 + 1, (x0 + x1) / 2 + 1, z0 - 1};
	}

	/** A walkway between two roofs that lie next to each other. It climbs if it has to. */
	private void link(Block a, Block b) {
		int x0 = Math.max(a.x0, b.x0), x1 = Math.min(a.x1, b.x1), z0 = Math.max(a.z0, b.z0), z1 = Math.min(a.z1, b.z1);
		boolean along = z1 - z0 >= 1;
		int gap = along ? Math.max(a.x0 - b.x1, b.x0 - a.x1) - 1 : Math.max(a.z0 - b.z1, b.z0 - a.z1) - 1;
		int mid = along ? (z0 + z1) / 2 : (x0 + x1) / 2;
		boolean first = along ? a.x1 < b.x0 : a.z1 < b.z0;
		Block l = first ? a : b, h = first ? b : a;
		// The round deck in the middle is a step higher, and sticks out a little.
		int low = l.roof + (l.kind == 0 ? 1 : 0), high = h.roof + (h.kind == 0 ? 1 : 0), from = (along ? l.x1 : l.z1) + (l.kind == 0 ? 2 : 0), to = (along ? h.x0 : h.z0) - (h.kind == 0 ? 2 : 0), more = Math.max(0, Math.abs(low - high) * 2 - (to - from));
		if (low < high) from -= more;
		else to += more;
		// Of steel, of steel with a railing, or of wood with one.
		int kind = low != high && Math.min(x1 - x0, z1 - z0) < 0 && more > 0 ? 0 : Math.floorMod(from * 5 + mid * 3 + low, 3);
		if (Math.max(x1 - x0, z1 - z0) < 5) kind = 0;
		String deck = kind == 2 ? "spruce_planks" : "polished_deepslate", rail = kind == 1 ? "iron_bars" : "spruce_fence";
		if (along) ramp(from, low, mid, to, high, mid, 1, deck, null);
		else ramp(mid, low, from, mid, high, to, 1, deck, null);
		if (kind > 0) for (int i = (along ? l.x1 : l.z1) + 2; i < (along ? h.x0 : h.z0) - 1; i++) for (int off : new int[] {-2, 2}) {
			double t = Sketch.clamp((double) (i - from) / Math.max(1, to - from), 0, 1);
			int y = (int) Math.floor(Forms.mix(low, high, t) + 0.01), x = along ? i : mid + off, z = along ? mid + off : i;
			s.set(x, y - 1, z, deck);
			s.add(x, y, z, rail);
			// A light in the railing every few steps.
			if (kind == 1 && Math.floorMod(i, 4) == 1 && rail.equals(s.get(x, y, z)) && s.empty(x, y + 1, z)) s.set(x, y + 1, z, "lantern");
		}
		for (int end = 0; end < 2; end++) {
			int off = end == 0 ? -2 : 2, at = end == 0 ? (along ? l.x1 : l.z1) + 1 : (along ? h.x0 : h.z0) - 1, y = end == 0 ? l.roof : h.roof;
			s.set(along ? at : mid + off, y, along ? mid + off : at, "polished_blackstone_wall");
			s.set(along ? at : mid + off, y + 1, along ? mid + off : at, "lantern");
		}
	}

	// What's on the roofs

	/** Where a helicopter could land: a round deck that sticks out over the house. */
	private void pad(Block b) {
		double wide = (b.wide() + 1) / 2.0 + 0.4;
		int y = b.roof + 1;
		for (int x = b.x0; x <= b.x1; x++) for (int z = b.z0; z <= b.z1; z++) if (far(x, z) < wide - 1) s.set(x, y - 1, z, "polished_deepslate");
		sculpt.make(Forms.turned(0, 0, y - 1.5, y - 0.5, h -> wide - (y - 0.5 - h) * 0.8), -12, y - 2, -12, 12, y, 12, (px, py, pz, up, in) -> "polished_deepslate");
		s.disc(wide, (x, z, d) -> {
			boolean h = Math.abs(x) == 2 && Math.abs(z) <= 3 || z == 0 && Math.abs(x) <= 2, ring = Math.abs(d - (wide - 1.6)) < 0.6;
			if (!s.solid(x, y - 1, z)) return;
			s.set(x, y - 1, z, h ? "white_concrete" : ring ? "yellow_concrete" : "gray_concrete");
			s.floor(x, z, y);
		});
		for (int i = 0; i < 8; i++) {
			double a = Math.TAU * (i + 0.5) / 8;
			s.set((int) Math.round(Math.cos(a) * (wide - 0.4)), y - 1, (int) Math.round(Math.sin(a) * (wide - 0.4)), "sea_lantern");
		}
		// Up from the roof, on all four sides.
		s.heart = y;
	}

	/** Is there room on a roof for something of this size, with a way around it? */
	private int[] room(Block b, int w, int l) {
		int[] best = null;
		double most = -1;
		for (int x = b.x0 + 1; x + w - 1 < b.x1; x++) for (int z = b.z0 + 1; z + l - 1 < b.z1; z++) {
			boolean free = true;
			double start = 9;
			for (int a = -1; a <= w && free; a++) for (int c = -1; c <= l && free; c++) {
				free = s.empty(x + a, b.roof, z + c) && s.empty(x + a, b.roof + 1, z + c);
				start = Math.min(start, s.toStart(x + a, z + c));
			}
			if (!free || start < 2.6) continue;
			// Away from whoever starts here, and off to the side that looks away from the middle.
			double score = start + far(x + w / 2.0, z + l / 2.0) * 0.2;
			if (score > most) {
				most = score;
				best = new int[] {x, z};
			}
		}
		return best;
	}

	private final java.util.ArrayDeque<Integer> jobs = new java.util.ArrayDeque<>(List.of(0, 3, 9, 1, 6, 4, 2, 5, 7, 8, 10, 11, 12));
	private int springs, gardens;

	/** One thing for every roof, and nothing comes twice before everything has come once. */
	private void top(Block b) {
		for (int i = jobs.size(); i > 0; i--) {
			int job = jobs.poll();
			if (does(b, job)) {
				// There's only one place to play, and one picture as big as a house.
				if (job != 3 && job != 2) jobs.add(job);
				if (job == 3 || job == 0) return;
				break;
			}
			jobs.add(job);
		}
		int[] p;
		if (springs < 2 + s.players / 5 && Math.floorMod(b.mx() * 3 + b.mz(), 3) == 0 && (p = room(b, 3, 3)) != null) {
			trampoline(p[0], b.roof, p[1]);
			springs++;
		}
	}

	private boolean does(Block b, int job) {
		int y = b.roof;
		int[] p;
		switch (job) {
			case 0 -> {
				if (Math.min(b.wide(), b.deep()) < 8 || gardens >= 1 + r / 32 || room(b, 3, 3) == null) return false;
				gardens++;
				garden(b);
			}
			case 1 -> {
				if ((p = room(b, 5, 5)) == null) return false;
				tank(p[0] + 2, y, p[1] + 2);
			}
			case 2 -> {
				// It stands at the edge that's furthest from the middle, and looks in.
				boolean wide = Math.abs(b.mz()) > Math.abs(b.mx());
				if ((p = wide ? room(b, 9, 2) : room(b, 2, 9)) == null) return false;
				billboard(p[0], y, p[1], wide, (wide ? b.mz() : b.mx()) > 0);
			}
			case 3 -> {
				if (Math.min(b.wide(), b.deep()) < 9 || Math.max(b.wide(), b.deep()) < 12) return false;
				court(b);
			}
			case 4 -> {
				if ((p = room(b, 7, 5)) != null) glass(p[0] + 3, y, p[1], 0);
				else if ((p = room(b, 5, 7)) != null) glass(p[0], y, p[1] + 3, 1);
				else return false;
			}
			case 5 -> {
				if ((p = room(b, 7, 5)) != null) laundry(p[0], y, p[1], true);
				else if ((p = room(b, 5, 7)) != null) laundry(p[0], y, p[1], false);
				else return false;
			}
			case 6 -> {
				if ((p = room(b, 6, 6)) == null) return false;
				pool(p[0], y, p[1], 6, 4);
				for (int i = 0; i < 6; i += 2) s.set(p[0] + i, y, p[1] + 5, i == 2 ? "spruce_fence" : "smooth_quartz_stairs[facing=south]");
				s.set(p[0] + 2, y + 1, p[1] + 5, "spruce_fence");
				for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) if (a == 0 || c == 0) s.set(p[0] + 2 + a, y + 2, p[1] + 5 + c, a == 0 && c == 0 ? "red_wool" : "white_wool");
			}
			case 7 -> {
				if ((p = room(b, 3, 8)) != null) skylights(p[0], y, p[1], false);
				else if ((p = room(b, 8, 3)) != null) skylights(p[0], y, p[1], true);
				else return false;
			}
			case 8 -> {
				if ((p = room(b, 6, 5)) == null) return false;
				vents(p[0], y, p[1]);
			}
			case 9 -> {
				if ((p = room(b, 7, 7)) == null) return false;
				cafe(p[0], y, p[1]);
			}
			case 10 -> {
				if ((p = room(b, 4, 4)) == null) return false;
				hut(p[0], y, p[1], b.look);
			}
			case 11 -> {
				if ((p = room(b, 2, 2)) == null) return false;
				for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) s.column(p[0] + a, y, y + 3, p[1] + c, "bricks");
				s.set(p[0], y + 4, p[1], "campfire[lit=true]");
				s.set(p[0] + 1, y + 4, p[1] + 1, "brick_wall");
			}
			default -> {
				boolean along = true;
				if ((p = room(b, 6, 1)) == null) {
					along = false;
					if ((p = room(b, 1, 6)) == null) return false;
				}
				for (int i = 0; i < 6; i++) {
					int x = p[0] + (along ? i : 0), z = p[1] + (along ? 0 : i);
					s.set(x, y, z, "moss_block");
					s.set(x, y + 1, z, i % 3 == 1 ? "flowering_azalea" : i % 2 == 0 ? "fern" : "azalea");
				}
			}
		}
		return true;
	}

	/** A sunset over the sea, nine wide, on a steel frame and lit from below. */
	private void billboard(int x, int y, int z, boolean wide, boolean far) {
		String[] rows = {"BBBYYYBBB", "OOOYYYOOO", "OOYYYYYOO", "MMOYYYOMM", "PPMMOMMPP", "PPPPPPPPP"};
		for (int i = 0; i < 9; i++) {
			int back = far ? 1 : 0, front = 1 - back;
			for (int h = 0; h < rows.length; h++) {
				char c = rows[h].charAt(i);
				String color = c == 'B' ? "blue_concrete" : c == 'Y' ? "yellow_concrete" : c == 'O' ? "orange_concrete" : c == 'M' ? "magenta_concrete" : "purple_concrete";
				s.set(wide ? x + i : x + back, y + 3 + h, wide ? z + back : z + i, color);
			}
			if (i % 4 == 0) for (int h = 0; h < 3; h++) s.set(wide ? x + i : x + back, y + h, wide ? z + back : z + i, "polished_deepslate_wall");
			s.set(wide ? x + i : x + front, y + 2, wide ? z + front : z + i, i % 4 == 0 ? "sea_lantern" : "polished_deepslate_slab[type=top]");
		}
	}

	/** Lines on the roof and a basket at both ends. */
	private void court(Block b) {
		boolean along = b.wide() >= b.deep();
		int half = along ? b.wide() / 2 - 2 : b.deep() / 2 - 2, side = (along ? b.deep() : b.wide()) / 2 - 2;
		for (int u = -half; u <= half; u++) for (int v = -side; v <= side; v++) {
			int x = b.mx() + (along ? u : v), z = b.mz() + (along ? v : u);
			boolean line = Math.abs(u) == half || Math.abs(v) == side || u == 0 || Math.abs(far(u, v) - 2.4) < 0.5;
			s.set(x, b.roof - 1, z, line ? "white_concrete" : Math.abs(u) > half - 4 && Math.abs(v) < 2 ? "orange_concrete" : "blue_concrete");
		}
		for (int sgn : new int[] {-1, 1}) {
			int x = b.mx() + (along ? sgn * (half + 1) : 0), z = b.mz() + (along ? 0 : sgn * (half + 1)), ix = along ? -sgn : 0, iz = along ? 0 : -sgn;
			if (s.toStart(x, z) < 6) continue;
			for (int h = 0; h < 3; h++) s.set(x, b.roof + h, z, "polished_deepslate_wall");
			// A white board with a red square on it, behind the ring.
			for (int q = -2; q <= 2; q++) for (int h = 3; h < 6; h++) s.set(x + (along ? 0 : q), b.roof + h, z + (along ? q : 0), Math.abs(q) < 2 && h < 5 && !(q == 0 && h == 3) ? "red_concrete" : "white_concrete");
			s.set(x + ix, b.roof + 3, z + iz, "orange_stained_glass");
		}
	}

	/** Two lines of sheets in the wind. */
	private void laundry(int x, int y, int z, boolean along) {
		String[] cloth = {"white_wool", "light_blue_wool", "white_wool", "yellow_wool", "white_wool"};
		for (int row = 0; row < 5; row += 4) for (int i = 0; i < 7; i++) {
			int px = along ? x + i : x + row, pz = along ? z + row : z + i;
			boolean post = i == 0 || i == 6;
			if (post) s.column(px, y, y + 3, pz, "spruce_fence");
			else {
				s.set(px, y + 3, pz, "iron_chain[axis=" + (along ? "x]" : "z]"));
				if (i != 3 - row / 4) for (int h = i % 2 == 0 ? 1 : 2; h < 3; h++) s.set(px, y + h, pz, cloth[(i + row) % 5]);
			}
		}
		s.set(along ? x + 3 : x + 2, y, along ? z + 2 : z + 3, "barrel[facing=up]");
	}

	/** Light from the rooms below. */
	private void skylights(int x, int y, int z, boolean along) {
		for (int i = 0; i < 2; i++) for (int a = 0; a < 3; a++) for (int c = 0; c < 3; c++) {
			int px = x + (along ? i * 5 : 0) + a, pz = z + (along ? 0 : i * 5) + c;
			s.set(px, y - 1, pz, "ochre_froglight");
			s.set(px, y, pz, "white_stained_glass");
		}
	}

	/** Boxes and a pipe that keep the house cool. */
	private void vents(int x, int y, int z) {
		for (int i = 0; i < 2; i++) for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) for (int h = 0; h < 2; h++) s.set(x + i * 4 + a, y + h, z + c, h == 0 ? "iron_block" : "light_gray_concrete");
		for (int i = 0; i < 2; i++) for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) s.set(x + i * 4 + a, y + 2, z + c, "iron_trapdoor[half=bottom]");
		for (int a = 0; a < 6; a++) s.set(x + a, y, z + 3, "light_gray_concrete");
		for (int h = 0; h < 3; h++) s.set(x + 5, y + h, z + 3, "light_gray_concrete");
		s.set(x + 5, y + 2, z + 4, "light_gray_concrete");
	}

	/** Three tables under a net of lights. */
	private void cafe(int x, int y, int z) {
		for (int a = 0; a < 7; a += 6) for (int c = 0; c < 7; c += 6) s.column(x + a, y, y + 3, z + c, "spruce_fence");
		for (int i = 1; i < 6; i++) for (int e = 0; e < 7; e += 3) {
			s.set(x + i, y + 3, z + e, i % 2 == 1 ? "iron_chain[axis=x]" : "ochre_froglight");
			if (e == 3 && (i == 1 || i == 5)) for (int c = 0; c < 7; c += 6) if (c == 0) s.set(x, y + 3, z + 3, "spruce_fence");
		}
		for (int a = 0; a < 7; a += 6) for (int c = 1; c < 6; c++) s.set(x + a, y + 3, z + c, "iron_chain[axis=z]");
		for (int[] t : new int[][] {{1, 1}, {4, 2}, {2, 5}}) {
			s.set(x + t[0], y, z + t[1], "spruce_fence");
			s.set(x + t[0], y + 1, z + t[1], "red_carpet");
			s.set(x + t[0] + 1, y, z + t[1], "spruce_stairs[facing=east]");
		}
	}

	/** Slime in a white frame. From one of them you get a lot further than from the edge. */
	private void trampoline(int x, int y, int z) {
		for (int a = -1; a < 4; a++) for (int c = -1; c < 4; c++) {
			boolean rim = a < 0 || a > 2 || c < 0 || c > 2;
			if (s.solid(x + a, y - 1, z + c)) s.set(x + a, y - 1, z + c, rim ? "white_concrete" : "slime_block");
		}
	}

	/** Water for the whole house: a barrel with a pointed hat, on four legs. */
	private void tank(int x, int y, int z) {
		for (int a : new int[] {-2, 2}) for (int c : new int[] {-2, 2}) s.column(x + a, y, y + 4, z + c, "stripped_spruce_log");
		sculpt.make(Forms.drum(x, y + 3.5, z, y + 4.5, 2.9, 2.9), x - 3, y + 4, z - 3, x + 3, y + 4, z + 3, (a, b, c, up, in) -> "dark_oak_planks");
		sculpt.make(Forms.drum(x, y + 4.5, z, y + 9.5, 2.6, 2.45), x - 3, y + 5, z - 3, x + 3, y + 9, z + 3, (a, b, c, up, in) -> "stripped_oak_log");
		sculpt.make(Forms.turned(x, z, y + 9.4, y + 12.6, h -> 3.1 * (y + 12.7 - h) / 3.2), x - 4, y + 9, z - 4, x + 4, y + 13, z + 4, (a, b, c, up, in) -> "waxed_weathered_cut_copper");
	}

	/** Somebody grows tomatoes up here. */
	private void glass(int x, int y, int z, int turn) {
		Mason.Plot p = turn == 0 ? new Mason.Plot(s, x, y, z + 4, 0) : new Mason.Plot(s, x, y, z, 1);
		for (int u = -3; u <= 3; u++) for (int v = 0; v <= 4; v++) {
			boolean side = Math.abs(u) == 3, end = v == 0 || v == 4, post = side && end || (end || side) && (end ? Math.abs(u) == 1 && v == 0 : v == 2);
			for (int h = 0; h < 5; h++) {
				int roof = v == 2 ? 4 : v == 1 || v == 3 ? 3 : 2;
				boolean skin = h == roof || h < roof && (side || end);
				if (skin) p.set(u, h, v, post && h < 3 || h == roof && v == 2 ? "white_concrete" : "white_stained_glass");
			}
			if (!side && !end && v != 2) {
				p.set(u, -1, v, "moss_block");
				p.set(u, 0, v, u % 2 == 0 ? "sweet_berry_bush[age=1]" : "fern");
			}
		}
		for (int h = 0; h < 2; h++) for (int v : new int[] {0, 4}) p.clear(0, h, v);
		for (int u : new int[] {-3, 3}) for (int h = 0; h < 2; h++) p.clear(u, h, 2);
		for (int v = 0; v < 5; v++) p.clear(0, 0, v);
		for (int u = -2; u <= 2; u++) if (u % 2 == 0) for (int v : new int[] {1, 3}) p.set(u, 0, v, u == 0 ? "fern" : "azalea");
		p.set(0, 3, 2, "shroomlight");
	}

	private void pool(int x, int y, int z, int w, int l) {
		for (int a = -1; a <= w; a++) for (int c = -1; c <= l; c++) {
			boolean rim = a < 0 || a == w || c < 0 || c == l;
			s.set(x + a, y - 1, z + c, rim ? "smooth_quartz" : "water");
			s.set(x + a, y - 2, z + c, rim ? "smooth_stone" : (a + c) % 3 == 0 ? "sea_lantern" : "light_blue_concrete");
		}
	}

	/** Grass, a tree, and a bench under it. */
	private void garden(Block b) {
		for (int x = b.x0 + 2; x <= b.x1 - 2; x++) for (int z = b.z0 + 2; z <= b.z1 - 2; z++) if (s.empty(x, b.roof, z) && s.toStart(x, z) > 2) {
			s.set(x, b.roof - 1, z, "grass_block");
			s.set(x, b.roof - 2, z, "dirt");
		}
		int[] p = room(b, 3, 3);
		if (p != null) trees.oak(p[0] + 1, b.roof, p[1] + 1, 0.62, "oak_wood", "dark_oak", "oak", "azalea");
	}

	/** Where the stairs come out. */
	private void hut(int x, int y, int z, int look) {
		String[] l = LOOKS[look];
		for (int a = 0; a < 4; a++) for (int c = 0; c < 4; c++) {
			boolean rim = a == 0 || a == 3 || c == 0 || c == 3;
			for (int h = 0; h < 3; h++) if (rim) s.set(x + a, y + h, z + c, l[0]);
			s.set(x + a, y + 3, z + c, l[2]);
		}
		for (int h = 0; h < 2; h++) {
			s.clear(x + 1, y + h, z + 3);
			s.clear(x + 2, y + h, z + 3);
			s.clear(x + 3, y + h, z + 1);
		}
		s.light(x + 1, y + 1, z + 1, 11);
	}

	private static final int[] ENDS = {0, 2, 4, 1, 3, 4, 0, 4, 2, 3, 4, 0};
	private int crowns;

	/** The towers around it all end in their own way: in steps with a needle, a green dome, a slope of glass, or a tank. */
	private void crown(Block b) {
		String[] look = LOOKS[b.look];
		int x0 = b.x0, x1 = b.x1, z0 = b.z0, z1 = b.z1, y = b.roof, kind = ENDS[crowns++ % ENDS.length], small = Math.min(b.wide(), b.deep());
		if (kind == 1 && small > 6) {
			double wide = small / 2.0 - 1;
			sculpt.make(Forms.drum(b.mx(), y - 0.5, b.mz(), y + 2.5, wide, wide), b.x0, y, b.z0, b.x1, y + 2, b.z1, (px, py, pz, up, in) -> Math.floorMod(px + pz, 2) == 0 ? "ochre_froglight" : look[1], true, false);
			sculpt.make(Forms.both(Forms.egg(b.mx(), y + 2.5, b.mz(), wide + 0.4, wide * 1.1, wide + 0.4), Forms.above(y + 2.5)), b.x0 - 1, y + 3, b.z0 - 1, b.x1 + 1, y + 10, b.z1 + 1, (px, py, pz, up, in) -> "waxed_oxidized_cut_copper");
			s.column(b.mx(), (int) (y + 3 + wide * 1.1), (int) (y + 6 + wide * 1.1), b.mz(), "lightning_rod");
			return;
		}
		if (kind == 2) {
			// One slope of glass, from the front to the back.
			int run = z1 - z0 - 2;
			for (int x = x0 + 1; x < x1; x++) for (int i = 0; i <= run; i++) {
				boolean side = x == x0 + 1 || x == x1 - 1;
				int z = b.mz() > 0 ? z0 + 1 + i : z1 - 1 - i;
				for (int h = side || i == run ? 0 : i; h <= i; h++) s.set(x, y + h, z, h == i && !side ? i % 3 == 1 ? "ochre_froglight" : "light_blue_stained_glass" : look[0]);
			}
			return;
		}
		if (kind == 3 && small > 6) {
			tank(b.mx(), y, b.mz());
			return;
		}
		int steps = kind == 0 ? 3 : 1;
		for (int i = 0; i < steps && x1 - x0 > 5 && z1 - z0 > 5; i++) {
			x0 += 2;
			x1 -= 2;
			z0 += 2;
			z1 -= 2;
			int high = i == 0 ? 5 : 3;
			for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int h = 0; h < high; h++) {
				boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
				if (h == high - 1) s.set(x, y + h, z, look[2]);
				else if (ex || ez) s.set(x, y + h, z, ex && ez || Math.floorMod(ex ? z - z0 : x - x0, 3) == 0 || h == 0 ? look[1] : h < 3 ? "ochre_froglight" : look[0]);
			}
			y += high;
		}
		if (kind == 0) {
			s.line(b.mx(), y, b.mz(), b.mx(), Math.min(38, y + 9), b.mz(), 0.5, "iron_block");
			s.set(b.mx(), Math.min(39, y + 10), b.mz(), "redstone_block");
		}
	}
}
