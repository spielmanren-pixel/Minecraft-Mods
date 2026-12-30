package dev.matchpoint;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Three small challenges a day, the same three for everyone, so there's something to go for together. Each one gives a
 * push to someone's level.
 */
public final class Daily {
	public static final int EACH = 50, ALL = 100;

	/** What someone did in one round. */
	record Round(Contestant c, boolean won, Settings settings, int players) {
		int with(String... weapons) {
			int all = 0;
			for (String weapon : weapons) for (var used : c.weapons.entrySet()) if (weapon.isEmpty() ? used.getKey().isEmpty() : used.getKey().endsWith(weapon)) all += used.getValue();
			return all;
		}
	}

	interface Measure {
		int in(Round round);
	}

	/** @param text with a % where the amount goes, @param best whether it has to be done in one round rather than added up */
	private record Kind(String text, String icon, int least, int most, int step, boolean best, Measure measure) {
	}

	private static final List<Kind> KINDS = List.of(
		new Kind("Win % rounds", "golden_helmet", 2, 3, 1, false, r -> r.won ? 1 : 0),
		new Kind("Play % rounds", "clock", 4, 6, 1, false, r -> 1),
		new Kind("Take out % players", "iron_sword", 6, 12, 2, false, r -> r.c.kills),
		new Kind("Help with % kills", "shield", 2, 4, 1, false, r -> r.c.assists),
		new Kind("Do % hearts of damage", "red_dye", 60, 120, 20, false, r -> (int) (r.c.dealt / 2)),
		new Kind("Get % kills in a row", "blaze_powder", 2, 4, 1, true, r -> r.c.bestStreak),
		new Kind("Take someone out from % blocks away", "spectral_arrow", 12, 20, 4, true, r -> r.c.longest),
		new Kind("Take out % players with a bow or crossbow", "bow", 2, 4, 1, false, r -> r.with("bow")),
		new Kind("Take out % players with an axe", "iron_axe", 2, 3, 1, false, r -> r.with("_axe")),
		new Kind("Take out % player with your bare hands", "rabbit_foot", 1, 1, 1, false, r -> r.with("")),
		new Kind("Get the first kill of % rounds", "redstone", 1, 2, 1, false, r -> r.c.firsts),
		new Kind("Win % round without going down", "totem_of_undying", 1, 1, 1, false, r -> r.won && r.c.deaths == 0 && r.players > 1 ? 1 : 0),
		new Kind("Run % blocks", "leather_boots", 1000, 2500, 500, false, r -> (int) r.c.walked),
		new Kind("Play % party games", "slime_ball", 2, 3, 1, false, r -> r.settings.goal.kind == Settings.Goal.Kind.PARTY ? 1 : 0),
		new Kind("Win % party game", "slime_block", 1, 1, 1, false, r -> r.won && r.settings.goal.kind == Settings.Goal.Kind.PARTY ? 1 : 0),
		new Kind("Play % rounds of take and hold", "beacon", 2, 2, 1, false, r -> r.settings.goal.kind == Settings.Goal.Kind.TAKE ? 1 : 0),
		new Kind("Play % rounds with a twist", "firework_rocket", 2, 3, 1, false, r -> r.settings.twists.isEmpty() ? 0 : 1),
		new Kind("Play % rounds as a hero", "nether_star", 2, 2, 1, false, r -> r.settings.heroes == Settings.Heroes.OFF ? 0 : 1),
		new Kind("Play % rounds in a team", "white_banner", 2, 3, 1, false, r -> r.c.team >= 0 ? 1 : 0),
		new Kind("Break % bed in Bed Wars", "red_bed", 1, 2, 1, false, r -> r.c.beds),
		new Kind("Hit someone % times", "stick", 40, 100, 20, false, r -> r.c.hits));

	private Daily() {
	}

	/** One of today's three, with how far someone is. */
	public static final class Shown {
		public String text = "", icon = "paper";
		public int amount;

		public Shown() {
		}

		Shown(String text, String icon, int amount) {
			this.text = text;
			this.icon = icon;
			this.amount = amount;
		}
	}

	private record Picked(Kind kind, int amount) {
		String text() {
			String text = kind.text.replace("%", String.valueOf(amount));
			return amount != 1 ? text.replace(" bed in", " beds in") : text.replace("1 rounds", "1 round");
		}
	}

	/** For the tests, instead of the real day. */
	static Long pretend;

	static long today() {
		return pretend != null ? pretend : LocalDate.now().toEpochDay();
	}

	private static List<Picked> picked(long day) {
		Random random = new Random(day * 0x5DEECE66DL + 17);
		List<Picked> three = new ArrayList<>();
		List<Kind> left = new ArrayList<>(KINDS);
		while (three.size() < 3) {
			Kind kind = left.remove(random.nextInt(left.size()));
			three.add(new Picked(kind, kind.least + kind.step * random.nextInt((kind.most - kind.least) / kind.step + 1)));
		}
		return three;
	}

	public static List<Shown> shown() {
		return picked(today()).stream().map(p -> new Shown(p.text(), p.kind.icon, p.amount)).toList();
	}

	/** Minutes until there are new ones. */
	public static int minutesLeft() {
		LocalDateTime now = LocalDateTime.now();
		return (int) Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes() + 1;
	}

	/** How far someone is with each of them today. */
	public static int[] progress(Stats.Line l) {
		return l != null && l.day == today() && l.daily != null && l.daily.length == 3 ? l.daily : new int[3];
	}

	/** Adds a round. Gives back what they finished with it, and puts what that's worth on their level. */
	static List<String> add(Stats.Line l, Round round) {
		int[] before = progress(l).clone(), now = before.clone();
		List<Picked> three = picked(today());
		List<String> done = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			Picked p = three.get(i);
			int did = Math.max(0, p.kind.measure.in(round));
			now[i] = Math.min(p.amount, p.kind.best ? Math.max(before[i], did) : before[i] + did);
			if (now[i] < p.amount || before[i] >= p.amount) continue;
			done.add(p.text());
			l.dailies++;
			l.xp += EACH;
		}
		l.day = today();
		l.daily = now;
		if (!done.isEmpty() && finished(l)) l.xp += ALL;
		return done;
	}

	static boolean finished(Stats.Line l) {
		int[] now = progress(l);
		List<Picked> three = picked(today());
		for (int i = 0; i < 3; i++) if (now[i] < three.get(i).amount) return false;
		return true;
	}
}
