package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Everything the page with lifetime stats shows. The game sends it when someone opens that page. */
public final class StatsInfo {
	/** Everyone who ever finished a round here. */
	public List<Stats.Line> players = new ArrayList<>();
	/** Today's three challenges, the number of the day, and how many minutes there are left for them. */
	public List<Daily.Shown> today = new ArrayList<>();
	public long day;
	public int minutes;
	/** Who's looking. */
	public String me = "";
	/** The best in the world, or null when that wasn't asked for. */
	public Online.Board world;
	/** There is a worldwide leaderboard at all. */
	public boolean online;
	/** The owner turned it off altogether, and can turn it back on. */
	public boolean canReturn;
	/** What's played here counts on it. Only the owner can change that. */
	public boolean shares;
	/** They don't want to be on it. */
	public boolean hidden;
	/** Rounds that still have to be sent. */
	public int waiting;
	/** Set when the page should open by itself: a player's id for theirs, "" for everyone here, "world" for everyone. */
	public String open;

	/** What someone wants to see. */
	public static final class Ask {
		public boolean world;
		public String by = "xp", goal = "";

		public Ask() {
		}

		Ask(String by, String goal) {
			world = true;
			this.by = by;
			this.goal = goal;
		}
	}
}
