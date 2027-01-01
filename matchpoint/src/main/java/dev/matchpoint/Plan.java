package dev.matchpoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A map that was planned on paper first. It's made of a few pieces, each with a number, a place, a size and a job, and
 * nothing stands on the ground that isn't one of them. Everything on it is made of the same five kinds of block.
 */
abstract class Plan extends Site {
	/** What a piece is there for. One without any of these isn't built. */
	enum Job {
		/** Seen from everywhere. */
		LANDMARK,
		/** Something to be under and on top of. */
		BUILDING,
		/** Something to hide behind. */
		COVER,
		/** Where to go. */
		WAY,
		/** Where the map ends. */
		EDGE
	}

	/** One piece, and the ground it takes up. */
	record Piece(int number, String name, Job job, int x0, int z0, int x1, int z1) {
		boolean covers(int x, int z) {
			return x >= x0 && x <= x1 && z >= z0 && z <= z1;
		}
	}

	/** Every piece there is on this one, in the order of their numbers. */
	final List<Piece> pieces = new ArrayList<>();

	Plan(Sketch s) {
		super(s);
		s.pieces = pieces;
	}

	Piece piece(String name, Job job, int x0, int z0, int x1, int z1) {
		Piece piece = new Piece(pieces.isEmpty() ? 1 : pieces.getLast().number + 1, name, job, Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1));
		pieces.add(piece);
		return piece;
	}

	/** More ground that belongs to the same piece. */
	void more(Piece piece, int[] at) {
		pieces.add(new Piece(piece.number, piece.name, piece.job, at[0], at[1], at[0] + at[2] - 1, at[1] + at[3] - 1));
	}

	/** Four times the same, each turned a quarter further around the middle. A quarter turn takes 12 to 3 o'clock. */
	interface Turned {
		void at(Turn turn);
	}

	/** Which way something faces after so many quarters. Written for the side towards the north. */
	record Turn(int quarters) {
		int x(int x, int z) {
			return switch (quarters & 3) {
				case 0 -> x;
				case 1 -> -z;
				case 2 -> -x;
				default -> z;
			};
		}

		int z(int x, int z) {
			return switch (quarters & 3) {
				case 0 -> z;
				case 1 -> x;
				case 2 -> -z;
				default -> -x;
			};
		}

		private static final List<String> SIDES = List.of("north", "east", "south", "west");

		String side(String side) {
			return SIDES.get((SIDES.indexOf(side) + quarters) & 3);
		}
	}

	static void quarters(Turned what) {
		for (int i = 0; i < 4; i++) what.at(new Turn(i));
	}

	/** Once in every corner, each in the mirror of the next. Written for the one between 12 and 3 o'clock. */
	interface Mirrored {
		void at(Turn turn, boolean flip);
	}

	static void corners(Mirrored what) {
		for (int i = 0; i < 4; i += 2) for (boolean flip : new boolean[] {false, true}) what.at(new Turn(i), flip);
	}

	/** Twice the same, on opposite sides of the middle. */
	static void halves(Turned what) {
		for (int i = 0; i < 4; i += 2) what.at(new Turn(i));
	}

	/**
	 * Everyone the same way apart on a circle, turned until nobody starts in a piece or right next to one.
	 *
	 * @param away how far from the middle, @param taken what takes up ground there: x, z, and how far it goes that way
	 */
	static int[][] around(double away, int players, List<int[]> taken) {
		double best = -1, turn = 0;
		for (int i = 0; i < 120; i++) {
			double t = Math.TAU / players * i / 120, nearest = 6;
			for (int p = 0; p < players && nearest > best; p++) {
				double x = Math.cos(t + Math.TAU * p / players) * away, z = Math.sin(t + Math.TAU * p / players) * away;
				for (int[] at : taken) nearest = Math.min(nearest, Math.hypot(Math.max(0, Math.max(at[0] - x, x - at[0] - at[2] + 1)), Math.max(0, Math.max(at[1] - z, z - at[1] - at[3] + 1))));
			}
			if (nearest > best + 0.01) {
				best = nearest;
				turn = t;
			}
		}
		int[][] starts = new int[players][];
		for (int p = 0; p < players; p++) starts[p] = new int[] {(int) Math.round(Math.cos(turn + Math.TAU * p / players) * away), (int) Math.round(Math.sin(turn + Math.TAU * p / players) * away)};
		return starts;
	}

	/** The same place on the other side of the middle. */
	static int[] across(int[] at) {
		return new int[] {1 - at[0] - at[2], 1 - at[1] - at[3], at[2], at[3]};
	}

	/** Something of the part towards the north, turned. */
	void set(Turn t, int x, int y, int z, String block) {
		s.set(t.x(x, z), y, t.z(x, z), block);
	}

	/** The same for a block that faces somewhere. */
	void set(Turn t, int x, int y, int z, String block, String facing, String more) {
		set(t, x, y, z, block + "[facing=" + t.side(facing) + more + "]");
	}

	/** Something of the part towards the north, in the mirror or not, and turned. */
	void put(Turn t, boolean flip, int x, int y, int z, String block) {
		if (block == null) {
			s.clear(t.x(flip ? -x : x, z), y, t.z(flip ? -x : x, z));
			return;
		}
		int at = block.indexOf("facing=");
		if (at >= 0) {
			String side = Sketch.value(block, "facing", "north");
			String now = t.side(flip ? side.equals("east") ? "west" : side.equals("west") ? "east" : side : side);
			block = block.replace("facing=" + side, "facing=" + now);
		}
		if ((t.quarters() & 1) == 1) block = block.contains("axis=x") ? block.replace("axis=x", "axis=z") : block.replace("axis=z", "axis=x");
		s.set(t.x(flip ? -x : x, z), y, t.z(flip ? -x : x, z), block);
	}

	/** Where a piece of the part towards the north ends up: x, z, and how far it goes that way. */
	static int[] turned(Turn t, boolean flip, int[] at) {
		int a = flip ? -at[0] - at[2] + 1 : at[0], b = a + at[2] - 1, c = at[1], d = at[1] + at[3] - 1;
		int x0 = t.x(a, c), z0 = t.z(a, c), x1 = t.x(b, d), z1 = t.z(b, d);
		return new int[] {Math.min(x0, x1), Math.min(z0, z1), Math.abs(x1 - x0) + 1, Math.abs(z1 - z0) + 1};
	}

	/**
	 * What's wrong with this plan by its own rules. Empty when it's fine. What hangs over someone's head, like the edge
	 * of a roof, isn't in anyone's way.
	 */
	static List<String> wrong(Sketch s, double edge) {
		List<String> wrong = new ArrayList<>();
		Map<Piece, List<int[]>> ground = new LinkedHashMap<>();
		int reach = (int) edge;
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
			if (Math.hypot(x, z) > edge) continue;
			String block = null;
			int from = s.lay.applyAsInt(x, z), y = from;
			for (; y < from + 4 && block == null; y++) {
				block = s.get(x, y, z);
				if (block != null && (block.startsWith("light") || block.startsWith("barrier"))) block = null;
			}
			if (block == null) continue;
			Piece mine = null;
			for (Piece p : s.pieces) if (mine == null && p.covers(x, z)) mine = p;
			if (mine == null) wrong.add(block + " at " + x + ", " + (y - 1) + ", " + z + " belongs to nothing");
			else ground.computeIfAbsent(mine, p -> new ArrayList<>()).add(new int[] {x, z});
		}
		// Two pieces touch, or two people can pass between them.
		List<Piece> stand = List.copyOf(ground.keySet());
		for (int i = 0; i < stand.size(); i++) for (int j = 0; j < i; j++) {
			if (stand.get(i).number == stand.get(j).number) continue;
			int gap = 99;
			for (int[] a : ground.get(stand.get(i))) for (int[] b : ground.get(stand.get(j))) gap = Math.min(gap, Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])) - 1);
			if (gap > 0 && gap < 3) wrong.add(stand.get(j).number + " and " + stand.get(i).number + " are only " + gap + " apart");
		}
		return wrong;
	}
}
