package dev.scramble;

import java.util.ArrayList;
import java.util.List;

/** What the panel shows about the running game. */
public class State {
	/** Whether this player may run rounds. The pause menu button only shows when true. */
	public boolean allowed;
	public Phase phase = Phase.IDLE;
	public boolean canReset;
	public int changedBlocks;
	public List<PlayerInfo> players = new ArrayList<>();

	public record PlayerInfo(String id, String name) {
	}
}
