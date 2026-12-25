package io.github.somethingsoff;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Decides what happens to whom, and when. */
public final class Director {
	public record Done(int minute, String who, Prank prank) {
	}

	private static final Random RANDOM = new Random();
	/** Pranks not used yet, by level and kind. Each is refilled only once it runs out, so repeats are rare. */
	private static final Map<Integer, Map<Kind, Deque<Prank>>> DECKS = new HashMap<>();
	private static final Deque<Kind> RECENT = new ArrayDeque<>();
	private static final Map<UUID, Integer> NEXT = new HashMap<>();
	private static final Map<UUID, Integer> PLAYED = new HashMap<>();
	private static final Deque<Done> LOG = new ArrayDeque<>();
	private static int ticks;

	private Director() {
	}

	static void reset() {
		NEXT.clear();
		PLAYED.clear();
		LOG.clear();
		RECENT.clear();
		ticks = 0;
	}

	public static boolean allowed(ServerPlayer p) {
		return !Settings.get().off.contains(p.getUUID()) && p.isAlive() && !p.isSpectator();
	}

	public static List<ServerPlayer> targets(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(Director::allowed).toList();
	}

	/** Runs one named prank. Returns false if it isn't possible right now. */
	public static boolean run(Prank prank, ServerPlayer p) {
		if (!allowed(p)) {
			return false;
		}
		boolean worked;
		int before = Sched.size();
		try {
			worked = prank.act().go(new Ctx(p));
		} catch (RuntimeException e) {
			SomethingsOff.failed(prank.id(), e);
			worked = false;
		}
		if (!worked) {
			Sched.backTo(before);
		}
		if (worked) {
			LOG.addFirst(new Done(ticks / 1200, p.getScoreboardName(), prank));
			while (LOG.size() > 200) {
				LOG.removeLast();
			}
		}
		return worked;
	}

	/** Picks something fresh from this level that works right now. */
	public static Prank surprise(int level, Kind only, ServerPlayer p) {
		List<Kind> kinds = new ArrayList<>();
		for (Kind k : only == null ? Kind.values() : new Kind[]{only}) {
			if (!Library.of(level, k).isEmpty() && (only != null || !Settings.get().mutedKinds.contains(k))) {
				kinds.add(k);
			}
		}
		Collections.shuffle(kinds, RANDOM);
		kinds.sort((a, b) -> Boolean.compare(RECENT.contains(a), RECENT.contains(b)));
		Map<Kind, Deque<Prank>> decks = DECKS.computeIfAbsent(level, l -> new EnumMap<>(Kind.class));
		// A kind that has run out waits until the others have too, so the small ones don't keep coming round.
		for (boolean refill : new boolean[]{false, true}) {
			for (Kind kind : kinds) {
				Deque<Prank> deck = decks.get(kind);
				if (deck == null || refill && deck.isEmpty()) {
					List<Prank> fresh = new ArrayList<>(Library.of(level, kind));
					Collections.shuffle(fresh, RANDOM);
					deck = new ArrayDeque<>(fresh);
					decks.put(kind, deck);
				}
				// Things that need, say, birch planks nearby go to the back of the deck until there are some.
				for (int i = Math.min(deck.size(), 150); i > 0; i--) {
					Prank prank = deck.removeFirst();
					if (run(prank, p)) {
						RECENT.addLast(kind);
						if (RECENT.size() > 5) {
							RECENT.removeFirst();
						}
						return prank;
					}
					deck.addLast(prank);
				}
			}
		}
		return null;
	}

	/** The level automatic pranks use for this person: theirs, else everyone's, else climbing 1 to 3 as they play. */
	public static int autoLevel(ServerPlayer p) {
		Integer own = Settings.get().levels.get(p.getUUID());
		if (own != null) {
			return own;
		}
		if (Settings.get().level > 0) {
			return Settings.get().level;
		}
		int minutes = PLAYED.getOrDefault(p.getUUID(), 0) / 1200;
		return minutes < 40 ? 1 : minutes < 90 ? 2 : 3;
	}

	static void tick(MinecraftServer server) {
		ticks++;
		if (!Settings.get().auto) {
			return;
		}
		for (ServerPlayer p : targets(server)) {
			PLAYED.merge(p.getUUID(), 1, Integer::sum);
			int left = NEXT.computeIfAbsent(p.getUUID(), u -> gap()) - 1;
			if (left <= 0) {
				left = gap();
				int top = autoLevel(p);
				// Mostly their level, with some from the one below so it stays uneven.
				surprise(top > 1 && RANDOM.nextInt(3) == 0 ? top - 1 : top, null, p);
			}
			NEXT.put(p.getUUID(), left);
		}
	}

	static void newGaps() {
		NEXT.clear();
	}

	private static int gap() {
		return (int) Math.max(100, Settings.get().minutes * 1200 * (0.5 + RANDOM.nextDouble()));
	}

	public static List<Done> log() {
		return List.copyOf(LOG);
	}

	public static Component describe(Done d) {
		return Component.literal(d.minute() + "m  " + d.who() + "  [" + d.prank().level() + "] " + d.prank().text());
	}
}
