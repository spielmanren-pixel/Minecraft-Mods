package dev.matchpoint;

import com.google.gson.JsonObject;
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

	/** What friends changed in the menu since the last message, by the name of the setting. */
	public JsonObject changes;

	public static class PlayerInfo {
		public String id;
		public String name;
		/** Playing in the round that's going on. */
		public boolean in;
		public boolean frozen;
		public boolean safe;
		public boolean flying;
		/** Isn't in this round, but could be. */
		public boolean canJoin;
		/** Such as "7 of 10 hearts, 2 kills". */
		public String about = "";

		public PlayerInfo() {
		}

		public PlayerInfo(String id, String name) {
			this.id = id;
			this.name = name;
		}

		public String id() {
			return id;
		}

		public String name() {
			return name;
		}

		/** Everything that should make the panel draw itself again. */
		@Override
		public String toString() {
			return id + name + in + frozen + safe + flying + canJoin;
		}
	}
}
