package dev.matchpoint;

public enum Phase {
	IDLE("Ready to play"),
	GATHER("Gathering items"),
	BUILDING("Building the map"),
	COUNTDOWN("Counting down"),
	FIGHT("Fighting"),
	ENDED("Round over"),
	RESTORING("Restoring the world");

	public final String label;

	Phase(String label) {
		this.label = label;
	}

	/** A round is being played right now. */
	public boolean running() {
		return this == GATHER || this == BUILDING || this == COUNTDOWN || this == FIGHT;
	}
}
