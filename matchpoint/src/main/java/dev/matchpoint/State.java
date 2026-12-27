package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** What the panel shows about the running game. */
public class State {
	/** Whether this player may run rounds. The pause menu button only shows when true. */
	public boolean allowed;
	public Phase phase = Phase.IDLE;
	public boolean canReset;
	public int changedBlocks;
	/** Gathering is on a timer, so there is time to add. */
	public boolean canExtend;
	public boolean paused;
	/** Such as "Round 2 of 5", or empty outside a match. */
	public String match = "";
	/** A match is waiting to start its next round. */
	public boolean nextRound;
	public List<PlayerInfo> players = new ArrayList<>();

	/** All-time results in this world, one line per player. */
	public List<String> records = new ArrayList<>();

	public record PlayerInfo(String id, String name) {
	}
}
