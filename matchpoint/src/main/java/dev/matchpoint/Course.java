package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * The two ways to climb in the lobby: up around the great tree, from the pond to the lookout in its crown, and a harder
 * one over nothing at all, from stone to stone around the back of the island. The jumps get longer and the places to land
 * get smaller on the way. Only where everything is, so the map and the game can't disagree.
 */
final class Course {
	/** The middle of the tree. */
	static final int TREE_X = 0, TREE_Z = -21;

	/** What a place to land is made of. */
	enum Kind {
		STONE, WOOD, BRANCH, LAMP, SLATE, GLASS, COPPER, PEARL, REST, TOP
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

	/** Part by part: what it's made of, how wide, how far apart, how much higher each one is, and how far from the middle. */
	private record Part(Kind kind, int wide, double[] gaps, int[] ups, double out) {
	}

	/** Up the tree. */
	static final Course TREE = new Course("parkour", "Parkour", "the parkour", TREE_X, TREE_Z, new Step(-8, 0, -13, 3, Kind.REST), true, List.of(
		new Part(Kind.STONE, 2, new double[] {1, 1, 1.5, 1, 1.5, 2, 1.5}, new int[] {0, 0, 1, 0, 1, 0, 1}, 8.5),
		new Part(Kind.WOOD, 2, new double[] {1.5, 2, 2, 2, 2.3, 2, 2.3, 2}, new int[] {1, 0, 1, 1, 0, 1, 1, 0}, 7),
		new Part(Kind.BRANCH, 1, new double[] {2, 2.3, 2.3, 2.6, 2.3, 2.6, 2.3, 2.6}, new int[] {1, 1, 0, 1, 1, 0, 1, 1}, 6.5),
		new Part(Kind.LAMP, 1, new double[] {2.6, 3, 2.6, 3, 3.2, 2.6, 3.2, 3}, new int[] {1, 0, 1, 0, 0, 1, 0, 1}, 6)));

	/** Around the island, over the void. Hardly anything is wider than a block, and some of it goes down. */
	static final Course SKY = new Course("sky", "Hard parkour", "the hard parkour", 0, 0, new Step(-34, 0, -10, 3, Kind.REST), false, List.of(
		new Part(Kind.SLATE, 1, new double[] {2.6, 3, 3, 2.6}, new int[] {1, 0, 1, 1}, 42),
		new Part(Kind.GLASS, 1, new double[] {3.2, 3, 4, 3}, new int[] {0, 1, -1, 1}, 48),
		new Part(Kind.COPPER, 1, new double[] {3, 3.2, 3, 3.6}, new int[] {1, 0, 1, 0}, 47),
		new Part(Kind.PEARL, 1, new double[] {3.6, 4.1, 3, 3.6, 3}, new int[] {0, -2, 1, 0, 1}, 48)));

	/** What its best times are kept under, what stands above it, and what it's called in a sentence. */
	final String key, label, title;
	/** What it goes around. */
	final int x, z;
	/** How far from its middle somebody has made it to the end. */
	final double top;
	/** From the start to the end. */
	final List<Step> steps;

	private Course(String key, String label, String title, int x, int z, Step start, boolean lookout, List<Part> parts) {
		this.key = key;
		this.label = label;
		this.title = title;
		this.x = x;
		this.z = z;
		top = lookout ? 4.2 : 11;
		List<Step> all = new ArrayList<>(List.of(start));
		double angle = Math.atan2(start.midZ() - z, start.midX() - x);
		for (int p = 0; p < parts.size(); p++) {
			Part part = parts.get(p);
			for (int i = 0; i <= part.gaps.length; i++) {
				boolean rest = i == part.gaps.length, last = rest && p == parts.size() - 1;
				Step from = all.getLast();
				int wide = last ? 5 : rest ? 3 : part.wide, y = from.y + (rest ? 1 : part.ups[i]);
				double want = rest ? part.wide == 1 && !lookout ? 2.6 : 2 : part.gaps[i];
				Step best = null;
				double least = Double.MAX_VALUE, turned = angle;
				// The end of the first one is the lookout itself, right over the trunk.
				if (last && lookout) best = new Step(x - 2, y, z - 2, wide, Kind.TOP);
				else for (int dx = -16; dx <= 16; dx++) for (int dz = -16; dz <= 16; dz++) {
					Step to = new Step(from.x + dx, y, from.z + dz, wide, last ? Kind.TOP : rest ? Kind.REST : part.kind);
					double a = Math.atan2(to.midZ() - z, to.midX() - x), on = Math.IEEEremainder(a - angle, Math.TAU);
					if (on < 0.05 || on > 1.4) continue;
					double off = Math.abs(Math.hypot(to.midX() - x, to.midZ() - z) - part.out), over = gap(from, to) - want, far = over > 0.05 && !lookout ? over * 4 : Math.abs(over);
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
		steps = List.copyOf(all);
	}

	Step start() {
		return steps.getFirst();
	}

	Step end() {
		return steps.getLast();
	}
}
