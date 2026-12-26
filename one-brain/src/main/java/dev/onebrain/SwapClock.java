package dev.onebrain;

import java.util.random.RandomGenerator;

/** Counts down to the next swap, in ticks. */
public final class SwapClock {
	public static final int SECOND = 20;
	private final RandomGenerator random;
	private int left = -1;

	public SwapClock(RandomGenerator random) {
		this.random = random;
	}

	public void restart(Settings settings) {
		if (settings.switchSeconds == Settings.NEVER) {
			left = -1;
			return;
		}
		int ticks = settings.switchSeconds * SECOND;
		left = settings.randomTiming ? random.nextInt(ticks / 2, ticks * 3 / 2 + 1) : ticks;
	}

	/** True on the tick a swap is due. */
	public boolean tick() {
		return left > 0 && --left == 0;
	}

	public boolean running() {
		return left >= 0;
	}

	/** Whole seconds left, rounded up, or -1 when it never swaps. */
	public int seconds() {
		return left < 0 ? -1 : (left + SECOND - 1) / SECOND;
	}

	/** The number to show this tick, or 0 for nothing. */
	public int countdown(Settings settings) {
		return left > 0 && left % SECOND == 0 && left / SECOND <= settings.countdown ? left / SECOND : 0;
	}
}
