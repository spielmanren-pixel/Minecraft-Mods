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
		Piece piece = new Piece(pieces.size() + 1, name, job, Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1));
		pieces.add(piece);
		return piece;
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

	/** Something of the part towards the north, turned. */
	void set(Turn t, int x, int y, int z, String block) {
		s.set(t.x(x, z), y, t.z(x, z), block);
	}

	/** The same for a block that faces somewhere. */
	void set(Turn t, int x, int y, int z, String block, String facing, String more) {
		set(t, x, y, z, block + "[facing=" + t.side(facing) + more + "]");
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
			int y = 0;
			for (; y < 4 && block == null; y++) {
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
			int gap = 99;
			for (int[] a : ground.get(stand.get(i))) for (int[] b : ground.get(stand.get(j))) gap = Math.min(gap, Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])) - 1);
			if (gap > 0 && gap < 3) wrong.add(stand.get(j).number + " and " + stand.get(i).number + " are only " + gap + " apart");
		}
		return wrong;
	}
}
