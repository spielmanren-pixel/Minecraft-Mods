package dev.matchpoint;

/**
 * Turns {@link Forms} into blocks. It looks at every eighth of a block, and picks the stairs or the slab that comes
 * closest, so round things are twice as round as blocks alone would let them be.
 */
final class Sculpt {
	/** What something is made of at a spot of its skin. */
	interface Skin {
		/**
		 * @param up 1 where it looks straight up, -1 where it looks straight down
		 * @param in how deep below the skin, in blocks
		 */
		String at(int x, int y, int z, double up, double in);
	}

	/** What fits best for each way the eight parts of a block can be filled: null for nothing, "" for all of it. */
	private static final String[] FIT = new String[256];

	/** The part of a block at one of its corners. */
	private static int part(int x, int y, int z) {
		return 1 << (x + z * 2 + y * 4);
	}

	private static int half(int y) {
		return part(0, y, 0) | part(1, y, 0) | part(0, y, 1) | part(1, y, 1);
	}

	static {
		java.util.List<int[]> masks = new java.util.ArrayList<>();
		java.util.List<String> names = new java.util.ArrayList<>();
		masks.add(new int[] {0});
		names.add(null);
		masks.add(new int[] {255});
		names.add("");
		masks.add(new int[] {half(0)});
		names.add("_slab");
		masks.add(new int[] {half(1)});
		names.add("_slab[type=top]");
		// The four corners seen from above, going around: northwest, northeast, southeast, southwest.
		int[][] c = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
		String[] sides = {"north", "east", "south", "west"};
		for (int y = 0; y < 2; y++) {
			int base = half(y), other = 1 - y;
			String half = y == 0 ? "bottom" : "top";
			for (int d = 0; d < 4; d++) {
				int[] left = c[d], right = c[(d + 1) % 4], beforeLeft = c[(d + 3) % 4], afterRight = c[(d + 2) % 4];
				int l = part(left[0], other, left[1]), r = part(right[0], other, right[1]);
				String stairs = "_stairs[facing=" + sides[d] + ",half=" + half + ",shape=";
				masks.add(new int[] {base | l | r});
				names.add(stairs + "straight]");
				masks.add(new int[] {base | l});
				names.add(stairs + "outer_left]");
				masks.add(new int[] {base | l | r | part(beforeLeft[0], other, beforeLeft[1])});
				names.add(stairs + "inner_left]");
			}
		}
		for (int m = 0; m < 256; m++) {
			int best = 99;
			for (int i = 0; i < names.size(); i++) {
				int off = Integer.bitCount(masks.get(i)[0] ^ m);
				if (off < best) {
					best = off;
					FIT[m] = names.get(i);
				}
			}
		}
	}

	static String fit(int mask) {
		return FIT[mask];
	}

	private final Sketch s;

	Sculpt(Sketch s) {
		this.s = s;
	}

	/** Makes it, in between these corners. Whatever was there before gives way. */
	void make(Forms.Form f, double x0, double y0, double z0, double x1, double y1, double z1, Skin skin) {
		make(f, x0, y0, z0, x1, y1, z1, skin, true, true);
	}

	/**
	 * @param over whether it takes the place of what's there
	 * @param fine whether it may use stairs and slabs
	 */
	void make(Forms.Form f, double x0, double y0, double z0, double x1, double y1, double z1, Skin skin, boolean over, boolean fine) {
		for (int x = (int) Math.floor(x0); x <= x1; x++) for (int z = (int) Math.floor(z0); z <= z1; z++) for (int y = (int) Math.floor(y0); y <= y1; y++) {
			double d = f.at(x, y, z);
			if (d > 0.95 || !over && !s.empty(x, y, z)) continue;
			int mask = 255;
			if (d > -0.95) {
				mask = 0;
				for (int k = 0; k < 8; k++) if (f.at(x + (k & 1) * 0.5 - 0.25, y + (k >> 2) * 0.5 - 0.25, z + (k >> 1 & 1) * 0.5 - 0.25) <= 0) mask |= 1 << k;
			}
			if (mask == 0) continue;
			double up = 0;
			if (d > -1.6) {
				double gx = f.at(x + 0.6, y, z) - f.at(x - 0.6, y, z), gy = f.at(x, y + 0.6, z) - f.at(x, y - 0.6, z), gz = f.at(x, y, z + 0.6) - f.at(x, y, z - 0.6);
				double g = Forms.len(gx, gy, gz);
				up = g < 1e-9 ? 0 : gy / g;
			}
			String block = skin.at(x, y, z, up, -d);
			if (block == null) continue;
			// Some things only come in whole blocks.
			boolean whole = block.endsWith("!");
			if (whole) block = block.substring(0, block.length() - 1);
			String steps = fine && !whole ? Tones.steps(block) : null;
			if (steps == null) {
				if (Integer.bitCount(mask) >= 4) s.set(x, y, z, block);
				continue;
			}
			// A wall stays smooth: steps only where it slopes.
			String fit = Math.abs(up) < 0.28 ? Integer.bitCount(mask) >= 4 ? "" : null : FIT[mask];
			if (fit == null) continue;
			if (fit.isEmpty()) s.set(x, y, z, block);
			else if (over || s.empty(x, y, z)) {
				// Half a block doesn't take a whole one away.
				if (s.solid(x, y, z)) continue;
				s.set(x, y, z, steps + fit);
			}
		}
	}

	/** The same shape, but it takes away. */
	void cut(Forms.Form f, double x0, double y0, double z0, double x1, double y1, double z1) {
		for (int x = (int) Math.floor(x0); x <= x1; x++) for (int z = (int) Math.floor(z0); z <= z1; z++) for (int y = (int) Math.floor(y0); y <= y1; y++) if (f.at(x, y, z) <= 0) s.clear(x, y, z);
	}
}
