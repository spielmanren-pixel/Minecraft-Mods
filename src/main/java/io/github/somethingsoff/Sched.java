package io.github.somethingsoff;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Delayed work. "Undo" tasks put things back; {@link #cleanUp} runs them early and drops everything else. */
public final class Sched {
	private record Task(long due, UUID who, boolean undo, Runnable run) {
	}

	private static List<Task> tasks = new ArrayList<>();
	private static long now;

	private Sched() {
	}

	public static void later(UUID who, int ticks, Runnable run) {
		tasks.add(new Task(now + Math.max(1, ticks), who, false, run));
	}

	public static void undo(UUID who, int ticks, Runnable run) {
		tasks.add(new Task(now + Math.max(1, ticks), who, true, run));
	}

	/** Runs {@code step} every {@code period} ticks until it returns false or {@code total} ticks pass. */
	public static void repeat(UUID who, int period, int total, BooleanSupplier step) {
		later(who, period, () -> {
			if (step.getAsBoolean() && total - period > 0) {
				repeat(who, period, total - period, step);
			}
		});
	}

	public static void tick() {
		now++;
		List<Task> due = new ArrayList<>();
		tasks.removeIf(t -> t.due <= now && due.add(t));
		due.forEach(Sched::run);
	}

	/** Puts everything back for one person, or for everybody when {@code who} is null. */
	public static void cleanUp(UUID who) {
		List<Task> gone = new ArrayList<>();
		tasks.removeIf(t -> (who == null || who.equals(t.who)) && gone.add(t));
		gone.stream().filter(t -> t.undo).forEach(Sched::run);
	}

	/** Undoes whatever was added since there were {@code size} tasks, for a prank that turned out not to be possible. */
	static void backTo(int size) {
		List<Task> added = tasks.subList(Math.min(size, tasks.size()), tasks.size());
		List<Task> gone = List.copyOf(added);
		added.clear();
		gone.stream().filter(t -> t.undo).forEach(Sched::run);
	}

	public static int size() {
		return tasks.size();
	}

	private static void run(Task t) {
		try {
			t.run.run();
		} catch (RuntimeException e) {
			SomethingsOff.failed("delayed step", e);
		}
	}
}
