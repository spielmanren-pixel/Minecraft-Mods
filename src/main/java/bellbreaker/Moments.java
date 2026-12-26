package bellbreaker;

/** How long each short scene lasts, in seconds. The server holds the fight back until they are over. */
public final class Moments {
	/** A bell rings and something answers. */
	public static final float TOLL = 5.4f;
	/** The walker comes in through the gate. */
	public static final float ARRIVAL = 6.8f;
	/** The walker goes down. */
	public static final float FALL = 6.4f;
	/** The gate pulls itself together. */
	public static final float GATE = 6;

	private Moments() {}

	/** Length of the scene that opens a stage, or 0. */
	public static float opening(int stage) {
		return stage == 1 || stage == 3 || stage == 5 ? TOLL : stage == 7 ? ARRIVAL : stage == 8 ? GATE : 0;
	}
}
