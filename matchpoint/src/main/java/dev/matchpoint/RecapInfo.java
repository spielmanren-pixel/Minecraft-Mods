package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** A summary on its way to someone's panel, with how it should look and what they can do next. */
public final class RecapInfo {
	public Recap recap;
	public List<Recap.Award> awards = new ArrayList<>();
	/** Who's looking. */
	public String me = "";
	public List<Recap.Part> parts = new ArrayList<>();
	public List<Recap.Column> columns = new ArrayList<>();
	/** Nobody asked for it, so it only shows when nothing else is open. */
	public boolean byItself;
	/** Then it closes by itself too, after this many seconds, unless they touch it. 0 to stay. */
	public int seconds;
	/** Which one this is: "round", "match" or "all". */
	public String tab = Recaps.ROUND;
	/** Which round of the ones that are kept, and how many there are. */
	public int index, count;
	/** The number of each round that is kept. */
	public List<Integer> ids = new ArrayList<>();
	/** There's a match to look at, and an evening. */
	public boolean match, all;
	/** What they can do next: say they're ready, vote to play again, say good game. */
	public boolean ready, again, gg;
	/** Only for the owner: start the next round now, or watch the best moment once more. */
	public boolean now, watch;
	/** Ticks until the next round, or 0. */
	public int next;
}
