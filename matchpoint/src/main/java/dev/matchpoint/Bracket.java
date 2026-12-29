package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A tournament. Two sides fight while everyone else watches, whoever wins goes on, and in the end there's one left.
 * When it doesn't add up to 2, 4, 8 or 16, the best ones start a round later.
 */
final class Bracket {
	/** One player, or a few who fight together. */
	static final class Side {
		final List<UUID> who = new ArrayList<>();
		final List<String> names = new ArrayList<>();

		void add(UUID id, String name) {
			who.add(id);
			names.add(name);
		}

		String name() {
			return names.size() < 3 ? String.join(" and ", names) : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
		}
	}

	/** Two sides who meet, and how that went. */
	static final class Tie {
		final int stage, number;
		Side a, b, winner;
		int winsA, winsB;
		/** Nobody had to fight for it. */
		boolean free;

		Tie(int stage, int number) {
			this.stage = stage;
			this.number = number;
		}

		Side loser() {
			return winner == null || a == null || b == null ? null : loserIf(winner);
		}

		Side loserIf(Side goes) {
			return goes == a ? b : a;
		}
	}

	final List<List<Tie>> stages = new ArrayList<>();
	/** The two who lost the semifinals, or null. */
	final Tie third;
	/** Rounds someone has to win to go on. */
	final int needed;
	private final List<Side> sides;
	/** The one that's played now, or that was played last. */
	Tie current;

	/** @param sides the best first, or in any order when it's left to chance */
	Bracket(List<Side> sides, int needed, boolean third) {
		this.sides = List.copyOf(sides);
		this.needed = Math.max(1, needed);
		int size = 2;
		while (size < sides.size()) size *= 2;
		List<Integer> order = new ArrayList<>(List.of(0, 1));
		while (order.size() < size) {
			// The best two can only meet in the final, the best four only in a semifinal, and so on.
			List<Integer> next = new ArrayList<>();
			for (int seed : order) {
				next.add(seed);
				next.add(order.size() * 2 - 1 - seed);
			}
			order = next;
		}
		for (int stage = 0, ties = size / 2; ties > 0; stage++, ties /= 2) {
			List<Tie> all = new ArrayList<>();
			for (int i = 0; i < ties; i++) all.add(new Tie(stage, i));
			stages.add(all);
		}
		this.third = third && size >= 4 && sides.size() >= 4 ? new Tie(stages.size() - 1, 1) : null;
		for (int i = 0; i < size / 2; i++) {
			Tie tie = stages.getFirst().get(i);
			tie.a = at(order.get(i * 2));
			tie.b = at(order.get(i * 2 + 1));
			if (tie.a != null && tie.b != null) continue;
			tie.free = true;
			settle(tie, tie.a != null ? tie.a : tie.b);
		}
	}

	private Side at(int seed) {
		return seed < sides.size() ? sides.get(seed) : null;
	}

	/** Puts players together. The best with the best ones after everyone else had their pick, so no side stands out. */
	static List<Side> pair(List<UUID> players, java.util.function.Function<UUID, String> names, int each) {
		int many = Math.max(1, Math.ceilDiv(players.size(), Math.max(1, each)));
		List<Side> sides = new ArrayList<>();
		for (int i = 0; i < many; i++) sides.add(new Side());
		// First one for every side in order, then back the other way.
		for (int i = 0; i < players.size(); i++) {
			int turn = i / many, at = i % many;
			sides.get(turn % 2 == 0 ? at : many - 1 - at).add(players.get(i), names.apply(players.get(i)));
		}
		return sides;
	}

	private void settle(Tie tie, Side winner) {
		tie.winner = winner;
		if (tie == third || tie.stage + 1 >= stages.size()) return;
		Tie next = stages.get(tie.stage + 1).get(tie.number / 2);
		if (tie.number % 2 == 0) next.a = winner;
		else next.b = winner;
		if (third != null && tie.stage + 2 == stages.size()) {
			if (tie.number == 0) third.a = tie.loser();
			else third.b = tie.loser();
		}
	}

	/** Which one is up, or null when it's all decided. */
	Tie next() {
		for (int stage = 0; stage < stages.size(); stage++) {
			if (stage == stages.size() - 1 && third != null && third.winner == null && third.a != null && third.b != null) return third;
			for (Tie tie : stages.get(stage)) if (tie.winner == null && tie.a != null && tie.b != null) return tie;
		}
		return null;
	}

	/**
	 * The one to play now. Whoever isn't here gives the other side their place.
	 *
	 * @param here  who can play
	 * @param given hears about every place that was given away, one line each
	 */
	Tie ready(Predicate<UUID> here, List<String> given) {
		for (Tie tie; (tie = next()) != null; ) {
			boolean a = tie.a.who.stream().anyMatch(here), b = tie.b.who.stream().anyMatch(here);
			if (a && b) {
				current = tie;
				return tie;
			}
			Side goes = a || !b ? tie.a : tie.b;
			given.add(tie.loserIf(goes).name() + (tie.loserIf(goes).who.size() > 1 ? " aren't" : " isn't") + " here, so " + goes.name() + (goes.who.size() > 1 ? " go on." : " goes on."));
			tie.free = true;
			current = tie;
			settle(tie, goes);
		}
		return null;
	}

	/** Someone won a round of the one that's played now. Gives back true when that decides it. */
	boolean won(Side side) {
		if (current == null || current.winner != null || side == null) return false;
		if (side == current.a) current.winsA++;
		else current.winsB++;
		if (Math.max(current.winsA, current.winsB) < needed) return false;
		settle(current, side);
		return true;
	}

	/** Which side of the one that's played now this player is on, or null. */
	Side sideOf(UUID id) {
		if (current == null) return null;
		return current.a != null && current.a.who.contains(id) ? current.a : current.b != null && current.b.who.contains(id) ? current.b : null;
	}

	/** Who's up next, for whoever has to get ready. */
	List<UUID> upNext() {
		Tie tie = next();
		if (tie == null) return List.of();
		List<UUID> all = new ArrayList<>(tie.a.who);
		all.addAll(tie.b.who);
		return all;
	}

	Tie decider() {
		return stages.getLast().getFirst();
	}

	/** Whoever won all of it, or null. */
	Side champion() {
		return decider().winner;
	}

	/** Such as "Semifinal 1". */
	String label(Tie tie) {
		if (tie == null) return "Tournament";
		if (tie == third) return "For third place";
		int left = stages.size() - 1 - tie.stage;
		String name = left == 0 ? "Final" : left == 1 ? "Semifinal" : left == 2 ? "Quarterfinal" : "Round " + (tie.stage + 1);
		return stages.get(tie.stage).size() == 1 ? name : name + (left > 2 ? ", fight " : " ") + (tie.number + 1);
	}

	String label() {
		return label(current);
	}

	/** Such as "Semifinal 1: Alex against Steve". */
	String line(Tie tie) {
		return label(tie) + ": " + (tie.a == null ? "someone" : tie.a.name()) + " against " + (tie.b == null ? "someone" : tie.b.name());
	}

	/** Which place someone has, from 1. Whoever went out in the same round shares one. */
	int place(UUID id) {
		if (holds(champion(), id)) return 1;
		if (holds(decider().loser(), id)) return 2;
		if (third != null && third.winner != null) {
			if (holds(third.winner, id)) return 3;
			if (holds(third.loser(), id)) return 4;
		}
		for (int stage = stages.size() - 1; stage >= 0; stage--) for (Tie tie : stages.get(stage)) if (holds(tie.a, id) || holds(tie.b, id)) return stage == stages.size() - 1 ? 2 : (1 << stages.size() - 1 - stage) + 1;
		return sides.size() + 1;
	}

	private static boolean holds(Side side, UUID id) {
		return side != null && side.who.contains(id);
	}

	/** Everyone who takes part, in the order they started. */
	List<Side> sides() {
		return Collections.unmodifiableList(sides);
	}

	/** All of it, for a page or a summary. */
	List<Recap.Tie> told() {
		List<Recap.Tie> all = new ArrayList<>();
		for (List<Tie> stage : stages) for (Tie tie : stage) all.add(told(tie));
		if (third != null) all.add(told(third));
		return all;
	}

	private Recap.Tie told(Tie tie) {
		Recap.Tie t = new Recap.Tie();
		t.label = label(tie);
		t.stage = tie.stage;
		t.number = tie.number;
		t.third = tie == third;
		t.free = tie.free;
		if (tie.a != null) {
			t.a = tie.a.name();
			t.idA = tie.a.who.getFirst().toString();
		}
		if (tie.b != null) {
			t.b = tie.b.name();
			t.idB = tie.b.who.getFirst().toString();
		}
		t.winsA = tie.winsA;
		t.winsB = tie.winsB;
		t.winner = tie.winner == null ? 0 : tie.winner == tie.a ? 1 : 2;
		t.next = tie == next();
		return t;
	}
}
