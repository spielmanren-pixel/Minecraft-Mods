package dev.onebrain;

import java.util.random.RandomGenerator;

/** Which player has which role. {@code role[i]} is the role number of player i. */
public final class Turns {
	private Turns() {
	}

	public static int[] first(int players, RandomGenerator random) {
		int[] role = new int[players];
		int start = random.nextInt(players);
		for (int i = 0; i < players; i++) {
			role[i] = (i + start) % players;
		}
		return role;
	}

	/** Everyone always gets a new role. Taking turns moves everyone along by one. */
	public static int[] next(int[] now, boolean shuffled, RandomGenerator random) {
		int players = now.length;
		int[] next = new int[players];
		if (!shuffled) {
			for (int i = 0; i < players; i++) {
				next[i] = (now[i] + 1) % players;
			}
			return next;
		}
		do {
			next = now.clone();
			for (int i = players - 1; i > 0; i--) {
				int j = random.nextInt(i + 1);
				int t = next[i];
				next[i] = next[j];
				next[j] = t;
			}
		} while (anySame(now, next));
		return next;
	}

	private static boolean anySame(int[] a, int[] b) {
		for (int i = 0; i < a.length; i++) {
			if (a[i] == b[i]) {
				return true;
			}
		}
		return false;
	}
}
