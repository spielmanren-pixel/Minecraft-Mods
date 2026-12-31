package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** What a watcher with the mod needs to draw the time line of a replay. */
public class ReplayInfo {
	/** What it was saved as, or empty for the last match. */
	public String name = "";
	/** May press the buttons. */
	public boolean controls;
	public int round;
	public List<String> rounds = new ArrayList<>();
	/** All in ticks from the start of the round. */
	public double at;
	public int length, fight;
	public boolean paused;
	/** It stands still until everyone's game has drawn everything. */
	public boolean waits;
	public double speed = 1;
	/** When someone was knocked out. */
	public List<Integer> marks = new ArrayList<>();
	/** Whose eyes this watcher looks through, or empty. */
	public String whom = "";
	public List<Who> players = new ArrayList<>();

	public static class Who {
		public String id, name;
		public boolean here;

		public Who() {
		}

		public Who(String id, String name, boolean here) {
			this.id = id;
			this.name = name;
			this.here = here;
		}
	}
}
