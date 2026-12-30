package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A sailing ship, from the keel to the crow's nest. Its bow points north, unless its place is turned. */
final class Ship {
	/** What it's made of. A sail has two colors, for stripes. */
	record Look(String hull, String low, String trim, String deck, String mast, String sail, String stripe, String flag) {
	}

	private final Craft map;
	private final Sketch s;
	private final Drawn.Place p;
	private final Look look;
	private final int length, wide, deck;
	private final boolean wreck;

	/**
	 * @param length from the middle to either end
	 * @param wide from the middle to either side
	 * @param deck how high the deck is above the place it's drawn at
	 * @param wreck whether it has been here for a long time
	 */
	Ship(Craft map, Drawn.Place p, Look look, int length, int wide, int deck, boolean wreck) {
		this.map = map;
		this.s = map.s;
		this.p = p;
		this.look = look;
		this.length = length;
		this.wide = wide;
		this.deck = deck;
		this.wreck = wreck;
	}

	/** Half as wide as the ship is at this point of its length, at this height. */
	private double half(int z, int y) {
		double t = (z + length - Math.max(0, deck - y) * 0.45) / (2.0 * length);
		if (t < 0) return -1;
		double bow = Math.pow(Sketch.smooth(t, -0.06, 0.42), 0.75), stern = 1 - 0.3 * Sketch.smooth(t, 0.7, 1);
		return wide * bow * stern * (0.5 + 0.5 * Sketch.smooth(y, deck - 5, deck));
	}

	private static boolean in(double half, int x) {
		return half > 0 && Math.abs(x) <= half + 0.3;
	}

	void draw() {
		int keel = deck - 5, back = (int) Math.round(length * 0.45), front = (int) Math.round(-length * 0.62), high = deck + 3;
		// The hull, hollow inside.
		for (int z = -length; z <= length; z++) for (int y = keel; y <= deck; y++) for (int x = -wide - 1; x <= wide + 1; x++) {
			double h = half(z, y);
			if (!in(h, x)) continue;
			boolean skin = y == keel || !in(half(z, y), x + (x < 0 ? -1 : 1)) || !in(half(z - 1, y), x) || z == length || !in(half(z, y - 1), x);
			if (y == deck) {
				p.set(x, y, z, skin ? look.trim + "_planks" : hatch(x, z) ? look.trim + "_trapdoor[facing=north,half=top,open=false]" : look.deck + "_planks");
				continue;
			}
			if (!skin) {
				p.clear(x, y, z);
				continue;
			}
			if (wreck && y > keel && y < deck - 1 && s.cloud(p.atX(x, z), y * 1.4, p.atZ(x, z), 3, 60) > 0.52) {
				p.clear(x, y, z);
				continue;
			}
			p.set(x, y, z, y == deck - 1 ? look.trim + "_planks" : y < deck - 3 ? look.low + "_planks" : y == deck - 3 ? "stripped_" + look.hull + "_log[axis=z]" : look.hull + "_planks");
		}
		// The hold has a floor to stand on, and things in it.
		for (int z = -length + 4; z < length; z++) for (int x = -wide; x <= wide; x++) if (in(half(z, keel + 1) - 1, x) && p.empty(x, keel + 1, z) && s.random.nextInt(9) == 0) p.set(x, keel + 1, z, s.pick("barrel[facing=up]", "barrel[facing=north]", "spruce_planks", "hay_block", "lantern"));
		// Rails all around, higher at both ends.
		for (int z = -length; z <= length; z++) for (int side : new int[] {-1, 1}) {
			int x = edge(z) * side;
			if (edge(z) < 1) continue;
			if (z >= back || z <= front) continue;
			if (wreck && s.random.nextInt(4) == 0) continue;
			p.set(x, deck + 1, z, Math.floorMod(z, 4) == 0 ? look.trim + "_planks" : look.trim + "_fence");
			if (Math.floorMod(z, 4) == 0) p.set(x, deck + 2, z, look.trim + "_slab");
		}
		for (int z = -length; z < back; z++) for (int x = -wide; x <= wide; x++) if (in(half(z, deck) - 1, x)) s.floor(p.atX(x, z), p.atZ(x, z), p.y + deck + 1);
		cabin(back, high);
		// The front deck, one step up, and a pole that reaches out over the water.
		for (int z = -length; z <= front; z++) for (int x = -wide; x <= wide; x++) {
			if (!in(half(z, deck), x)) continue;
			boolean rim = !in(half(z, deck) - 1, x) || !in(half(z - 1, deck), x);
			p.set(x, deck + 1, z, rim ? look.trim + "_planks" : z == front ? Drawn.stairs(look.deck, "north") : look.deck + "_planks");
			if (rim) p.set(x, deck + 2, z, look.trim + "_fence");
			else s.floor(p.atX(x, z), p.atZ(x, z), p.y + deck + 2);
		}
		for (int i = 0; i < 6; i++) p.set(0, deck + 2 + i / 2, -length - i, (i % 2 == 0 ? "stripped_" + look.mast + "_log[axis=z]" : look.mast + "_slab[type=bottom]"));
		p.set(0, deck + 1, -length - 1, look.trim + "_planks");
		p.set(0, deck, -length - 1, "gold_block");
		// Masts.
		int masts = length > 11 ? 3 : 2;
		for (int m = 0; m < masts; m++) {
			int z = (int) Math.round(-length * 0.5 + m * length * (masts == 3 ? 0.52 : 0.72)), tall = (m == 1 ? 17 : 14) + (length > 11 ? 2 : 0);
			mast(z, tall, m == 1);
		}
		// Ladders up both sides, to get aboard from below.
		for (int side : new int[] {-1, 1}) for (int z : new int[] {-1, 2}) {
			int x = edge(z);
			for (int y = keel; y <= deck + 1; y++) {
				p.set(side * (x + 1), y, z, "ladder[facing=" + (side > 0 ? "east" : "west") + "]");
				if (y > keel + 1 && y <= deck) p.set(side * x, y, z, look.trim + "_planks");
				else if (y > deck) p.clear(side * x, y, z);
			}
			p.clear(side * x, deck + 2, z);
			p.clear(side * (x + 1), deck + 1, z);
		}
	}

	/** The outermost block of the deck on one side. */
	int edge(int z) {
		int x = 0;
		while (in(half(z, deck), x + 1)) x++;
		return x;
	}

	private boolean hatch(int x, int z) {
		return Math.abs(x) <= 1 && Math.abs(z - 1) <= 1 && false;
	}

	/** The captain's cabin, with a deck on top of it and a wheel. */
	private void cabin(int back, int high) {
		for (int z = back; z <= length; z++) for (int x = -wide - 1; x <= wide + 1; x++) {
			if (!in(half(z, deck), x)) continue;
			boolean rim = !in(half(z, deck), x + (x < 0 ? -1 : 1)) || z == length;
			for (int y = deck + 1; y < high; y++) {
				if (rim) p.set(x, y, z, z == length && Math.abs(x) % 2 == 0 && y == deck + 2 || z < length && z % 3 == 0 && y == deck + 2 ? "yellow_stained_glass" : y == deck + 1 ? look.hull + "_planks" : look.trim + "_planks");
				else if (z == back) p.set(x, y, z, Math.abs(x) <= 0 ? null == null ? look.hull + "_planks" : "" : look.hull + "_planks");
			}
			p.set(x, high, z, rim ? look.trim + "_planks" : look.deck + "_planks");
			if (rim) {
				p.set(x, high + 1, z, z == length || Math.floorMod(z, 3) == 0 ? look.trim + "_planks" : look.trim + "_fence");
				if (z == length) p.set(x, high + 2, z, Math.abs(x) < 2 ? look.trim + "_planks" : look.trim + "_slab");
			} else s.floor(p.atX(x, z), p.atZ(x, z), p.y + high + 1);
		}
		p.clear(0, deck + 1, back);
		p.clear(0, deck + 2, back);
		int w = edge(back) - 1;
		for (int side : new int[] {-1, 1}) for (int i = 0; i < 3; i++) {
			p.set(side * w, deck + 1 + i, back - 3 + i, Drawn.stairs(look.deck, "south"));
			for (int y = deck + 1; y < deck + 1 + i; y++) p.set(side * w, y, back - 3 + i, look.deck + "_planks");
		}
		p.set(0, high + 1, back + 1, look.trim + "_fence");
		p.set(0, high + 2, back + 1, look.trim + "_trapdoor[facing=south,open=true]");
		for (int side : new int[] {-1, 1}) p.set(side * edge(length), high + 3, length, "lantern");
		p.set(0, high + 3, length, "gold_block");
		if (length - back > 2) {
			p.set(1, deck + 1, length - 1, "red_bed[facing=west,part=foot]");
			p.set(0, deck + 1, length - 1, "red_bed[facing=west,part=head]");
			p.set(-1, deck + 1, length - 1, "chest[facing=north]");
			p.set(0, high - 1, back + 1, "lantern[hanging=true]");
		}
	}

	private void mast(int z, int tall, boolean main) {
		if (wreck && !main) tall -= 4;
		p.column(0, deck - 4, deck + tall, z, "stripped_" + look.mast + "_log");
		int[] yards = main ? new int[] {tall - 2, tall - 8} : new int[] {tall - 3, tall - 8};
		int lowest = deck + 5;
		for (int i = 0; i < yards.length; i++) {
			int y = deck + yards[i], reach = wide + (i == 0 ? 0 : 2), foot = Math.max(lowest, i == 0 ? deck + yards[1] + 1 : lowest);
			for (int x = -reach - 1; x <= reach + 1; x++) p.set(x, y, z, Math.abs(x) == reach + 1 ? look.mast + "_fence" : "stripped_" + look.mast + "_log[axis=x]");
			// The wind is always in them.
			int rows = y - foot;
			for (int row = 1; row <= rows; row++) for (int x = -reach; x <= reach; x++) {
				double belly = Math.sin(Math.PI * row / (rows + 1.0)) * 1.7 * (1 - Math.pow(Math.abs(x) / (reach + 1.5), 2) * 0.5);
				int out = -(int) Math.round(belly) - 1;
				if (wreck && s.cloud(p.atX(x, z), y - row, p.atZ(x, z) + 30, 3.2, 61) > 0.3) continue;
				if (row == rows && Math.abs(x) > reach - 1) continue;
				String cloth = (look.stripe.equals(look.sail) || Math.floorMod(x + reach, 4) < 2 ? look.sail : look.stripe) + "_wool";
				p.add(x, y - row, z + out, cloth);
			}
		}
		if (main) {
			int y = deck + tall - 5;
			for (int x = -1; x <= 1; x++) for (int c = -1; c <= 1; c++) if (x != 0 || c != 0) {
				p.set(x, y, z + c, look.trim + "_slab[type=top]");
				p.set(x, y + 1, z + c, look.trim + "_fence");
			}
			for (int up = deck + 1; up < y; up++) p.set(0, up, z + 1, "ladder[facing=south]");
			p.set(0, y, z + 1, "ladder[facing=south]");
			p.clear(0, y + 1, z + 1);
		}
		for (int x = 1; x < 5; x++) for (int row = 0; row < 2; row++) p.set(x, deck + tall - row - (x > 2 ? 1 : 0), z, look.flag + "_wool");
		p.set(0, deck + tall + 1, z, look.mast + "_fence");
	}
}
