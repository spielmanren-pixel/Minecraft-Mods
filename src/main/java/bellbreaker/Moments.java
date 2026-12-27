package bellbreaker;

/** How long each short scene lasts, in seconds. The server holds the fight back until they are over. */
public final class Moments {
	/** A bell rings and something answers. */
	public static final float TOLL = 5.4f;
	/** When things break out of the ground in that scene. What comes out is the first wave. */
	public static final float[] OUT = {2.35f, 2.9f, 3.3f, 3.8f, 4.3f};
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
