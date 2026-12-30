package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * The parkour in the lobby: up around the great tree, from the pond to the lookout in its crown. The jumps get longer
 * and the places to land get smaller on the way. Only where everything is, so the map and the game can't disagree.
 */
final class Course {
	/** The middle of the tree. */
	static final int TREE_X = 0, TREE_Z = -17;

	/** What a place to land is made of. */
	enum Kind {
		STONE, WOOD, BRANCH, LAMP, REST, TOP
	}

	/** A place to land: its corner, how wide it is, and the height somebody stands at on it. */
	record Step(int x, int y, int z, int wide, Kind kind) {
		double midX() {
			return x + (wide - 1) / 2.0;
		}

		double midZ() {
			return z + (wide - 1) / 2.0;
		}

		/** Whether there's a plate on it that remembers how far someone got. */
		boolean rest() {
			return kind == Kind.REST || kind == Kind.TOP;
		}
	}

	/** How far it is through the air from the edge of one to the edge of the other. */
	static double gap(Step a, Step b) {
		double dx = Math.max(0, Math.max(b.x - a.x - a.wide, a.x - b.x - b.wide)), dz = Math.max(0, Math.max(b.z - a.z - a.wide, a.z - b.z - b.wide));
		return Math.hypot(dx, dz);
	}

	/** Part by part: what it's made of, how wide, how far apart, how much higher each one is, and how far from the trunk. */
	private record Part(Kind kind, int wide, double[] gaps, int[] ups, double out) {
	}

	private static final List<Part> PARTS = List.of(
		new Part(Kind.STONE, 2, new double[] {1, 1, 1.5, 1, 1.5, 2, 1.5}, new int[] {0, 0, 1, 0, 1, 0, 1}, 8.5),
		new Part(Kind.WOOD, 2, new double[] {1.5, 2, 2, 2, 2.3, 2, 2.3, 2}, new int[] {1, 0, 1, 1, 0, 1, 1, 0}, 7),
		new Part(Kind.BRANCH, 1, new double[] {2, 2.3, 2.3, 2.6, 2.3, 2.6, 2.3, 2.6}, new int[] {1, 1, 0, 1, 1, 0, 1, 1}, 6.5),
		new Part(Kind.LAMP, 1, new double[] {2.6, 3, 2.6, 3, 3.2, 2.6, 3.2, 3}, new int[] {1, 0, 1, 0, 0, 1, 0, 1}, 6));

	/** Where the timer starts, on the ground. */
	static final Step START = new Step(-8, 0, -9, 3, Kind.REST);
	/** From the start to the lookout. */
	static final List<Step> STEPS = steps();

	private static List<Step> steps() {
		List<Step> all = new ArrayList<>(List.of(START));
		double angle = Math.atan2(START.midZ() - TREE_Z, START.midX() - TREE_X);
		for (int p = 0; p < PARTS.size(); p++) {
			Part part = PARTS.get(p);
			for (int i = 0; i <= part.gaps.length; i++) {
				boolean rest = i == part.gaps.length, last = rest && p == PARTS.size() - 1;
				Step from = all.getLast();
				int wide = last ? 5 : rest ? 3 : part.wide, y = from.y + (rest ? 1 : part.ups[i]);
				double want = rest ? 2 : part.gaps[i], out = last ? 0 : part.out;
				Step best = null;
				double least = Double.MAX_VALUE, turned = angle;
				// The last one is the lookout itself, right over the trunk.
				if (last) best = new Step(TREE_X - 2, y, TREE_Z - 2, wide, Kind.TOP);
				else for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
					Step to = new Step(from.x + x, y, from.z + z, wide, rest ? Kind.REST : part.kind);
					double a = Math.atan2(to.midZ() - TREE_Z, to.midX() - TREE_X), on = Math.IEEEremainder(a - angle, Math.TAU);
					if (on < 0.05 || on > 1.4) continue;
					double off = Math.abs(Math.hypot(to.midX() - TREE_X, to.midZ() - TREE_Z) - out), far = Math.abs(gap(from, to) - want);
					double cost = far * 3 + off + on * 0.01;
					if (cost < least) {
						least = cost;
						best = to;
						turned = angle + on;
					}
				}
				all.add(best);
				angle = turned;
			}
		}
		return List.copyOf(all);
	}

	private Course() {
	}
}
