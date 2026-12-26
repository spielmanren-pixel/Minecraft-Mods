package dev.onebrain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToDoubleFunction;

/** Keeps score, and hands out awards at the end. */
public final class ReportCard {
	public static final class Marks {
		public final String name;
		public int deaths;
		public float drivingDamage;
		public int swings;
		public int hits;
		public int drops;
		public int mutinies;
		public int missions;

		Marks(String name) {
			this.name = name;
		}

		double aim() {
			return swings < 5 ? 0 : Math.min(1, hits / (double) swings);
		}
	}

	public record Award(String title, String winner, String why) {
	}

	private final Map<UUID, Marks> marks = new LinkedHashMap<>();

	public Marks of(UUID who, String name) {
		return marks.computeIfAbsent(who, k -> new Marks(name));
	}

	public List<Award> awards() {
		List<Award> out = new ArrayList<>();
		add(out, "Most Deaths Caused", m -> m.deaths, m -> count(m.deaths, "death"));
		add(out, "Worst Driver", m -> m.drivingDamage, m -> count(Math.round(m.drivingDamage / 2), "heart") + " lost at the wheel");
		add(out, "Best Aim", Marks::aim, m -> Math.round(m.aim() * 100) + "% of swings hit something");
		add(out, "Biggest Butterfingers", m -> m.drops, m -> count(m.drops, "item") + " dropped");
		add(out, "Rebel Leader", m -> m.mutinies, m -> count(m.mutinies, "vote") + " for mutiny");
		add(out, "Secret Agent", m -> m.missions, m -> count(m.missions, "secret mission") + " done");
		return out;
	}

	private static String count(int n, String what) {
		return n + " " + what + (n == 1 ? "" : "s");
	}

	/** Nobody wins an award for zero. */
	private void add(List<Award> out, String title, ToDoubleFunction<Marks> score, java.util.function.Function<Marks, String> why) {
		Marks best = null;
		for (Marks m : marks.values()) {
			if (score.applyAsDouble(m) > 0 && (best == null || score.applyAsDouble(m) > score.applyAsDouble(best))) {
				best = m;
			}
		}
		if (best != null) {
			out.add(new Award(title, best.name, why.apply(best)));
		}
	}
}
