package dev.matchpoint;

public enum Phase {
	IDLE("Ready to play"),
	GATHER("Gathering items"),
	BUILDING("Building the map"),
	COUNTDOWN("Counting down"),
	FIGHT("Fighting"),
	ENDED("Round over"),
	RESTORING("Resetting the world"),
	/** No game is on, and everyone's in the lobby. */
	LOBBY("In the lobby"),
	/** Somebody goes on building a map they saved. */
	EDITING("Changing a map");

	public final String label;

	Phase(String label) {
		this.label = label;
	}

	/** A round is being played right now. */
	public boolean running() {
		return this == GATHER || this == BUILDING || this == COUNTDOWN || this == FIGHT;
	}
}
