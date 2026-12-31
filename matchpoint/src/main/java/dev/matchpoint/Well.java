package dev.matchpoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** The shaft that hangs under the lobby, to fall through. Only what's where: floors of glass with a small hole in each, beams between them, and water at the end. */
final class Well {
	/** Its middle, and how wide it is. */
	static final int X = -16, Z = 27;
	static final double WIDE = 3.6;
	/** How far down every floor is, where the water begins, and where the shaft ends. */
	static final int[] FLOORS = {8, 16, 25, 34, 43, 52};
	static final int WATER = 61, END = 65;
	/** One color for each floor. */
	private static final String[] COLORS = {"yellow", "orange", "red", "magenta", "purple", "blue"};
	/** How far the next hole is, and how much room there always is between a beam and the shortest way. */
	private static final double LEAST = 1, MOST = 2.1, ROOM = 1.5;

	private Well() {
	}

	/** The corner of the hole in every floor, which is two blocks wide. No hole is further from the one above it than somebody can steer on the way. */
	static List<int[]> holes(RandomGenerator random) {
		List<int[]> holes = new ArrayList<>();
		while (holes.size() < FLOORS.length) {
			int[] at = {random.nextInt(4) - 2, random.nextInt(4) - 2};
			if (!holes.isEmpty()) {
				double far = Math.hypot(at[0] - holes.getLast()[0], at[1] - holes.getLast()[1]);
				if (far < LEAST || far > MOST) continue;
			}
			holes.add(at);
		}
		return holes;
	}

	/** Every block of the floors and the beams, from the middle of the shaft. Air where there's nothing. */
	static Map<int[], String> floors(List<int[]> holes, RandomGenerator random) {
		Map<int[], String> all = new LinkedHashMap<>();
		for (int i = 0; i < FLOORS.length; i++) {
			int[] hole = holes.get(i);
			boolean last = i == FLOORS.length - 1;
			// One beam across in most of it, and two in what's left at the end.
			int[] beam = last ? null : new int[] {beam(hole[0], holes.get(i + 1)[0], random), beam(hole[1], holes.get(i + 1)[1], random)};
			if (beam != null && i < 4) beam[random.nextInt(2)] = 99;
			for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
				if (Math.hypot(x, z) > WIDE) continue;
				int out = Math.max(Math.max(hole[0] - x, x - hole[0] - 1), Math.max(hole[1] - z, z - hole[1] - 1));
				all.put(new int[] {x, -FLOORS[i], z}, out <= 0 ? "air" : out == 1 ? COLORS[i] + "_concrete" : COLORS[i] + "_stained_glass");
				if (beam != null) all.put(new int[] {x, -(FLOORS[i] + FLOORS[i + 1]) / 2, z}, x == beam[0] || z == beam[1] ? COLORS[i] + "_concrete" : "air");
			}
		}
		return all;
	}

	/** Where a beam lies between two holes: close to the way from one to the other, and never in it. */
	private static int beam(int a, int b, RandomGenerator random) {
		// The middle of a hole is half a block further than its corner.
		double from = Math.min(a, b) + 0.5, to = Math.max(a, b) + 0.5;
		int under = (int) Math.floor(from - ROOM), over = (int) Math.ceil(to + ROOM);
		return over > 3 || under >= -3 && random.nextBoolean() ? under : over;
	}
}
