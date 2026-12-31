package dev.matchpoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** The shaft that hangs under the lobby, to fall through. Only what's where: floors of glass with a hole in each, and water at the end. */
final class Well {
	/** Its middle, and how wide it is. */
	static final int X = -12, Z = 23;
	static final double WIDE = 3.6;
	/** How far down every floor is, where the water begins, and where the shaft ends. */
	static final int[] FLOORS = {9, 18, 28, 39};
	static final int WATER = 48, END = 52;
	/** One color for each floor. */
	private static final String[] COLORS = {"yellow", "orange", "magenta", "purple"};

	private Well() {
	}

	/** Where the middle of the hole in every floor is. No hole is further from the one above it than somebody can steer on the way. */
	static List<int[]> holes(RandomGenerator random) {
		List<int[]> holes = new ArrayList<>();
		int[] last = {0, 0};
		while (holes.size() < FLOORS.length) {
			int[] at = {random.nextInt(5) - 2, random.nextInt(5) - 2};
			double far = Math.hypot(at[0] - last[0], at[1] - last[1]);
			// The first one is never right under whoever jumps in, and none is under the one before.
			if (Math.hypot(at[0], at[1]) > 2.3 || far > (holes.isEmpty() ? 3 : 2) || far < 1.4) continue;
			holes.add(at);
			last = at;
		}
		return holes;
	}

	/** Every block of the floors, from the middle of the shaft. Air where the holes are. */
	static Map<int[], String> floors(List<int[]> holes) {
		Map<int[], String> all = new LinkedHashMap<>();
		for (int i = 0; i < FLOORS.length; i++) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			if (Math.hypot(x, z) > WIDE) continue;
			int out = Math.max(Math.abs(x - holes.get(i)[0]), Math.abs(z - holes.get(i)[1]));
			all.put(new int[] {x, -FLOORS[i], z}, out <= 1 ? "air" : out == 2 ? COLORS[i] + "_concrete" : COLORS[i] + "_stained_glass");
		}
		return all;
	}
}
