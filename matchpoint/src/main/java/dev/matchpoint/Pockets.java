package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Holes somebody could get into and never out of again: between two rocks, behind a wheel, under a branch. They're too
 * small to be a place, so they get filled with what's next to them.
 */
final class Pockets {
	private static final int LOW = 30, SMALL = 30;
	/** What's thin and still in the way. Everything else that's thin can be walked through. */
	private static final List<String> HARD = List.of("_stairs", "_fence", "_wall", "_pane", "_bars", "_leaves", "_trapdoor", "_door", "chest", "anvil", "cauldron", "lectern", "grindstone", "stonecutter", "hopper", "decorated_pot", "lantern", "chain", "bell", "composter", "farmland", "cactus", "_head", "_skull", "bamboo", "barrier", "_rod", "cobweb", "conduit", "_gate", "heavy_core", "_egg");

	private final Sketch s;
	private final int n, w, high;
	/** Every half of a block that's in the way, and every one that carries whoever is in it. */
	private final boolean[] full, soft;
	private final byte[] seen;

	private Pockets(Sketch s) {
		this.s = s;
		n = s.radius + 6;
		w = n * 2 + 1;
		high = (Sketch.CEILING + LOW + 4) * 2;
		full = new boolean[w * w * high];
		soft = new boolean[w * w * high];
		seen = new byte[w * w * high];
	}

	static void fill(Sketch s) {
		Pockets p = new Pockets(s);
		s.each((x, y, z, block) -> p.put(x, y, z, block));
		for (int turn = 0; turn < 3; turn++) if (!p.look()) return;
	}

	/** Lips of rock below the edge of an island, where somebody who falls would stand with no way up and no way down. They go. */
	static void lips(Sketch s) {
		int n = s.radius + 5;
		for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) for (int y = -MapBuilder.DEATH_DEPTH; y < -2; y++) {
			if (!ledge(s, x, y, z)) continue;
			List<int[]> all = new ArrayList<>(List.of(new int[] {x, y, z}));
			for (int i = 0; i < all.size() && all.size() < 9; i++) for (int[] side : Site.SIDES) for (int up = -1; up < 2; up++) {
				int a = all.get(i)[0] + side[0], b = all.get(i)[1] + up, c = all.get(i)[2] + side[1];
				if (ledge(s, a, b, c) && all.stream().noneMatch(o -> o[0] == a && o[1] == b && o[2] == c)) all.add(new int[] {a, b, c});
			}
			if (all.size() < 9) for (int[] o : all) for (int down = o[1]; s.solid(o[0], down, o[2]); down--) s.clear(o[0], down, o[2]);
		}
	}

	private static boolean ledge(Sketch s, int x, int y, int z) {
		return s.solid(x, y, z) && !s.solid(x, y + 1, z) && !s.solid(x, y + 2, z);
	}

	private int at(int x, int z, int h) {
		return ((x + n) * w + z + n) * high + h;
	}

	private void put(int x, int y, int z, String block) {
		if (Math.abs(x) > n || Math.abs(z) > n || y < -LOW || y > Sketch.CEILING) return;
		int h = (y + LOW) * 2, i = at(x, z, h);
		String name = Sketch.name(block);
		if (name.equals("water") || name.equals("ladder") || name.endsWith("vine") || name.equals("scaffolding") || name.endsWith("vines_plant") || name.endsWith("vines")) {
			soft[i] = soft[i + 1] = true;
			return;
		}
		boolean lower = true, upper = true;
		if (name.endsWith("_slab")) {
			lower = !block.contains("type=top");
			upper = !block.contains("type=bottom") && block.contains("type=");
		} else if (name.equals("snow")) {
			lower = block.matches(".*layers=[4-8].*");
			upper = block.contains("layers=8");
		} else if (name.contains("campfire")) upper = false;
		else if (!Sketch.full(block)) {
			boolean hard = false;
			for (String thin : HARD) hard |= name.equals(thin) || name.endsWith(thin);
			lower = upper = hard;
		}
		full[i] = lower;
		full[i + 1] = upper;
	}

	private boolean stands(int x, int z, int h) {
		int i = at(x, z, h);
		return full[i - 1] && !full[i] && !full[i + 1] && !full[i + 2] && !full[i + 3];
	}

	private boolean clear(int x, int z, int from, int to) {
		for (int h = from; h < to && h < high; h++) if (full[at(x, z, h)]) return false;
		return true;
	}

	/** The heights somebody gets to from here in one step to a side: up by a block, or down as far as it goes. */
	private int step(int x, int z, int h, int tx, int tz) {
		if (Math.abs(tx) > n || Math.abs(tz) > n) return -1;
		for (int up = 2; up > 0; up--) if (h + up + 4 < high && stands(tx, tz, h + up) && clear(x, z, h, h + up + 4)) return h + up;
		if (!clear(tx, tz, h, h + 4)) return -1;
		int down = h;
		while (down > 1 && !full[at(tx, tz, down - 1)]) if (soft[at(tx, tz, --down)]) return -2;
		return down > 1 ? down : -2;
	}

	/** Whether anything got filled, so that it's worth another look. */
	private boolean look() {
		java.util.Arrays.fill(seen, (byte) 0);
		boolean filled = false;
		int[] list = new int[SMALL * 4 + 8];
		for (int x = -n + 1; x < n; x++) for (int z = -n + 1; z < n; z++) for (int h = 2; h < high - 5; h++) {
			if (seen[at(x, z, h)] != 0 || !stands(x, z, h)) continue;
			int count = 0;
			boolean out = false;
			list[count++] = at(x, z, h);
			seen[at(x, z, h)] = 2;
			for (int i = 0; i < count && !out; i++) {
				int q = list[i], hq = q % high, zq = q / high % w - n, xq = q / high / w - n;
				if (soft[q] || soft[q + 1] || count > SMALL) out = true;
				for (int[] side : Site.SIDES) {
					if (out) break;
					int to = step(xq, zq, hq, xq + side[0], zq + side[1]);
					if (to == -2) out = true;
					if (to < 0) continue;
					int next = at(xq + side[0], zq + side[1], to);
					if (seen[next] == 1) out = true;
					else if (seen[next] == 0) {
						seen[next] = 2;
						list[count++] = next;
					}
				}
			}
			// Out of here is out for this spot only: whoever drops into a pit on the way isn't out yet.
			for (int i = 0; i < count; i++) seen[list[i]] = (byte) (out ? 0 : 3);
			if (out) {
				seen[at(x, z, h)] = 1;
				continue;
			}
			boolean open = false;
			for (int i = 0; i < count && !open; i++) open = open(list[i]);
			if (open) for (int i = 0; i < count; i++) filled |= close(list[i]);
		}
		return filled;
	}

	/** Whether anyone could get in here, from the side or from above. */
	private boolean open(int q) {
		int h = q % high, z = q / high % w - n, x = q / high / w - n;
		if (clear(x, z, h, Math.min(high, h + 9))) return true;
		for (int[] side : Site.SIDES) for (int from = Math.max(2, h - 2); from < Math.min(high - 5, h + 12); from++) if (Math.abs(x + side[0]) < n && Math.abs(z + side[1]) < n && stands(x + side[0], z + side[1], from) && step(x + side[0], z + side[1], from, x, z) == h) return true;
		return false;
	}

	private boolean close(int q) {
		int h = q % high, z = q / high % w - n, x = q / high / w - n, y = h / 2 - LOW;
		if (s.toStart(x, z) < 3) return false;
		String with = null;
		for (int[] side : Site.SIDES) if (with == null && s.solid(x + side[0], y, z + side[1])) with = s.get(x + side[0], y, z + side[1]);
		if (with == null && s.solid(x, y - 1, z)) with = s.get(x, y - 1, z);
		for (int[] side : Site.SIDES) if (with == null && s.get(x + side[0], y, z + side[1]) != null && s.get(x + side[0], y, z + side[1]).contains("leaves")) with = s.get(x + side[0], y, z + side[1]);
		for (int down = 2; with == null && down < 12; down++) with = s.get(x, y - down, z);
		if (with != null && (with.equals("sand") || with.equals("red_sand"))) with += "stone";
		if (with == null || with.contains("sand") && !with.contains("stone") || with.contains("gravel") || with.contains("powder")) with = "stone";
		s.set(x, y, z, with);
		full[at(x, z, h / 2 * 2)] = full[at(x, z, h / 2 * 2 + 1)] = true;
		return true;
	}
}
