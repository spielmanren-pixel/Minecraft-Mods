package dev.matchpoint;

/** Hits in a row. */
final class Feel {
	/** Hits this close together count as in a row. */
	private static final int ROW = 60;

	private final Game game;

	Feel(Game game) {
		this.game = game;
	}

	/** Someone landed a hit. Being hit ends your own row. */
	void hit(Contestant by, Contestant c) {
		c.combo = 0;
		by.combo = game.clock - by.comboAt <= ROW ? by.combo + 1 : 1;
		by.comboAt = game.clock;
		by.bestCombo = Math.max(by.bestCombo, by.combo);
	}

	/** Higher and higher while the row goes on. */
	static float pitch(Contestant by) {
		return Math.min(2, 1.3f + Math.min(by.combo, 8) * 0.08f);
	}
}
