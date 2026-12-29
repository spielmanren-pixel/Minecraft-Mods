package dev.matchpoint;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * How smoothly the game runs, and how much of that is this mod's doing. The game has 50 milliseconds for each of its
 * 20 steps a second. As long as everything fits in that, nobody notices anything.
 */
final class Pace {
	/** Ten seconds of steps. */
	private static final int KEPT = 200;
	private static final double ROOM = 50;

	/** Milliseconds, for the whole world and for this mod. */
	private final double[] world = new double[KEPT], own = new double[KEPT];
	private int at, seen;
	/** What each part of the mod took since it was last cleared: all together, the longest, and how often. */
	private final Map<String, double[]> parts = new LinkedHashMap<>();
	private long worldFrom, ownFrom, partFrom;
	private double ownNow;
	private String part;
	/** Seconds in a row that it couldn't keep up. */
	private int slow;
	private boolean told;
	private long secondFrom;
	private double perSecond = 20;

	/** The world begins a step. */
	void worldBegins() {
		worldFrom = System.nanoTime();
	}

	/** This mod's part of it begins. */
	void begin() {
		ownFrom = partFrom = System.nanoTime();
		part = null;
	}

	/** From here on it's about something else. */
	void part(String name) {
		long now = System.nanoTime();
		if (part != null) {
			double took = (now - partFrom) / 1e6;
			double[] sum = parts.computeIfAbsent(part, p -> new double[3]);
			sum[0] += took;
			sum[1] = Math.max(sum[1], took);
			sum[2]++;
		}
		part = name;
		partFrom = now;
	}

	/** This mod is done, and with it the step. Gives back true when the owner should hear that it's too much. */
	boolean end() {
		part(null);
		long now = System.nanoTime();
		own[at] = (now - ownFrom) / 1e6;
		world[at] = worldFrom == 0 ? own[at] : (now - worldFrom) / 1e6;
		at = (at + 1) % KEPT;
		seen = Math.min(KEPT, seen + 1);
		if (at % 20 != 0) return false;
		if (secondFrom != 0) perSecond = Math.min(20, 20 * 1e9 / Math.max(1, now - secondFrom));
		secondFrom = now;
		// Building a map takes all the room there is for a moment, and that's fine.
		slow = perSecond < 14 ? slow + 1 : 0;
		if (slow < 12 || told) return false;
		told = true;
		return true;
	}

	private double average(double[] of) {
		return seen == 0 ? 0 : Arrays.stream(of, 0, seen).sum() / seen;
	}

	private double most(double[] of) {
		return seen == 0 ? 0 : Arrays.stream(of, 0, seen).max().orElse(0);
	}

	double worldAverage() {
		return average(world);
	}

	double worldMost() {
		return most(world);
	}

	double ownAverage() {
		return average(own);
	}

	double ownMost() {
		return most(own);
	}

	/** From here on only what comes now counts. */
	void clear() {
		at = seen = 0;
		parts.clear();
	}

	/** What each part takes on average, and at most, in milliseconds. */
	Map<String, double[]> parts() {
		Map<String, double[]> all = new LinkedHashMap<>();
		parts.forEach((name, sum) -> all.put(name, new double[] {sum[0] / Math.max(1, sum[2]), sum[1]}));
		return all;
	}

	private static String ms(double n) {
		return String.format(Locale.ROOT, n < 10 ? "%.1f" : "%.0f", n) + " ms";
	}

	/** In plain words, for /mp speed. */
	Component words() {
		double all = worldAverage(), mine = ownAverage();
		Runtime java = Runtime.getRuntime();
		long used = (java.totalMemory() - java.freeMemory()) >> 20, room = java.maxMemory() >> 20;
		boolean behind = perSecond < 18.5, close = all > ROOM * 0.7;
		MutableComponent text = Component.literal(behind ? "The world can't keep up. " : close ? "It's busy, but it keeps up. " : "The world runs smoothly. ").withStyle(behind ? ChatFormatting.RED : close ? ChatFormatting.YELLOW : ChatFormatting.GREEN)
			.append(Component.literal(String.format(Locale.ROOT, "%.0f of 20 steps a second.", perSecond)).withStyle(ChatFormatting.GRAY));
		text.append(Component.literal("\nEach step may take 50 ms. It takes " + ms(all) + ", and Matchpoint is " + ms(mine) + " of that.").withStyle(ChatFormatting.GRAY));
		text.append(Component.literal("\nMemory: " + used + " of " + room + " MB.").withStyle(ChatFormatting.GRAY));
		String advice = room < 3000 ? "With 4 GB or more for Minecraft it runs a lot better. That's in the launcher, under Installations." : behind || close ? advice() : null;
		if (advice != null) text.append(Component.literal("\n" + advice).withStyle(ChatFormatting.YELLOW));
		return text;
	}

	static String advice() {
		return "What helps most: a lower simulation distance in the host's video settings, a smaller map, and fewer mobs.";
	}
}
