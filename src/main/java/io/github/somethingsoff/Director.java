package io.github.somethingsoff;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
	/** People who noticed something get a quieter twenty minutes. */
	private static final Map<UUID, Integer> CALM = new HashMap<>();
	private static int ticks;
	private static int autoUntil;

	private Director() {
	}

	static void reset() {
		NEXT.clear();
		PLAYED.clear();
		LOG.clear();
		RECENT.clear();
		CALM.clear();
		autoUntil = 0;
		ticks = 0;
	}

	/** Forgets which pranks have been used. */
	public static void freshDecks() {
		DECKS.clear();
		RECENT.clear();
	}

	public static boolean allowed(ServerPlayer p) {
		return !Settings.get().off.contains(p.getUUID()) && p.isAlive() && !p.isSpectator();
	}

	public static List<ServerPlayer> targets(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(Director::allowed).toList();
	}

	/** Set while a prank is starting, when it might still turn out not to be possible. */
	private static boolean trying;

	static <T> void note(List<T> done, T what) {
		if (trying) {
			done.add(what);
		}
	}

	/** Runs one named prank. Returns false if it isn't possible right now. */
	public static boolean run(Prank prank, ServerPlayer p) {
		return run(prank, p, null);
	}

	/** {@code seen} is what's already known about this moment, so trying lots of pranks doesn't mean looking round lots of times. */
	private static boolean run(Prank prank, ServerPlayer p, Ctx seen) {
		if (!allowed(p)) {
			return false;
		}
		boolean worked;
		int before = Sched.size();
		Real.trying();
		Triggers.trying();
		TempMobs.trying();
		trying = true;
		try {
			worked = prank.act().go(seen == null ? new Ctx(p) : seen);
		} catch (RuntimeException e) {
			SomethingsOff.failed(prank.id(), e);
			worked = false;
		}
		trying = false;
		if (!worked) {
			Sched.backTo(before);
			TempMobs.takeBack();
			Triggers.takeBack();
			Real.takeBack();
		}
		if (worked) {
			LOG.addFirst(new Done(ticks / 1200, p.getScoreboardName(), prank));
			while (LOG.size() > 200) {
				LOG.removeLast();
			}
			if (!Commands.isHost(p)) {
				Settings.get().done[prank.level()]++;
			}
		}
		return worked;
	}

	/** Someone spotted their last prank. Counts it, and goes easier on them for a while. Null if there's nothing to have noticed. */
	public static Prank noticed(ServerPlayer p) {
		for (Done done : LOG) {
			if (done.who().equals(p.getScoreboardName())) {
				LOG.remove(done);
				CALM.put(p.getUUID(), ticks + 24000);
				if (!Commands.isHost(p)) {
					Settings.get().noticed[done.prank().level()]++;
				}
				return done.prank();
			}
		}
		return null;
	}

	/** Auto always begins gently: everybody back to level 1, climbing from there. */
	public static void autoStart() {
		PLAYED.clear();
		NEXT.clear();
		Settings.get().level = 0;
		Settings.get().levels.clear();
	}

	static void autoFor(int minutes) {
		autoUntil = minutes == 0 ? 0 : ticks + minutes * 1200;
		NEXT.clear();
	}

	/** Minutes left of "/auto for", or 0. */
	static int autoLeft() {
		return Math.max(0, (autoUntil - ticks + 1199) / 1200);
	}

	/** Seconds until auto next pranks them. */
	static int next(ServerPlayer p) {
		return NEXT.getOrDefault(p.getUUID(), 0) / 20;
	}

	/** Minutes since the world opened, to compare with {@link Done#minute}. */
	static int now() {
		return ticks / 1200;
	}

	private static boolean fits(Prank prank, Kind only) {
		return !Settings.get().banned.contains(prank.id()) && (only != null || Themes.suits(Settings.get().theme, prank));
	}

	private static Deque<Prank> deck(int level, Kind kind) {
		List<Prank> fresh = new ArrayList<>(Library.of(level, kind));
		Collections.shuffle(fresh, RANDOM);
		return new ArrayDeque<>(fresh);
	}

	/** Picks something fresh from this level that works right now. */
	public static Prank surprise(int level, Kind only, ServerPlayer p) {
		return surprise(level, only, p, Long.MAX_VALUE);
	}

	/** Set when the last search ran out of time before it had tried everything. */
	private static boolean cutShort;

	/** Looks for no longer than this many milliseconds, so the game doesn't stutter. */
	private static Prank surprise(int level, Kind only, ServerPlayer p, long most) {
		long began = Util.getMillis();
		cutShort = false;
		if (!allowed(p)) {
			return null;
		}
		Ctx seen = new Ctx(p);
		List<Kind> kinds = new ArrayList<>();
		for (Kind k : only == null ? Kind.values() : new Kind[]{only}) {
			if (!Library.of(level, k).isEmpty() && (only != null || !Settings.get().mutedKinds.contains(k))) {
				kinds.add(k);
			}
		}
		Map<Kind, Deque<Prank>> decks = DECKS.computeIfAbsent(level, l -> new EnumMap<>(Kind.class));
		// Kinds with more left come up more often, but not by as much as they're bigger. So nothing takes over,
		// and the little kinds last instead of all being used up at the start.
		Map<Kind, Double> order = new EnumMap<>(Kind.class);
		for (Kind kind : kinds) {
			long left = decks.computeIfAbsent(kind, k -> deck(level, k)).stream().filter(prank -> fits(prank, only)).count();
			order.put(kind, left == 0 ? Double.MAX_VALUE : -Math.log(1 - RANDOM.nextDouble()) / Math.sqrt(left));
		}
		kinds.sort(Comparator.comparing((Kind k) -> RECENT.contains(k)).thenComparing(order::get));
		// Level 5 is mostly the two loudest kinds, and they never run dry.
		int roll = level == 5 && only == null ? RANDOM.nextInt(6) : 6;
		Kind loud = roll < 2 ? Kind.ACHIEVEMENT : roll == 2 ? Kind.CHAOS : null;
		if (loud != null && kinds.remove(loud)) {
			kinds.addFirst(loud);
			if (decks.get(loud).stream().noneMatch(prank -> fits(prank, null))) {
				decks.put(loud, deck(level, loud));
			}
		}
		// A kind that has run out waits until the others have too, so the small ones don't keep coming round.
		// Somewhere with little going on, like a bare cave, everything possible may have been used already. Then start again.
		for (int pass = 0; pass < 3; pass++) {
			for (Kind kind : kinds) {
				Deque<Prank> deck = decks.get(kind);
				if (pass == 2 || pass == 1 && deck.stream().noneMatch(prank -> fits(prank, only))) {
					deck = deck(level, kind);
					decks.put(kind, deck);
				}
				// Things that need, say, birch planks nearby go to the back of the deck until there are some.
				int tries = pass == 2 ? 60 : 12;
				for (int i = deck.size(); i > 0 && tries > 0; i--) {
					if (Util.getMillis() - began >= most) {
						cutShort = true;
						return null;
					}
					Prank prank = deck.removeFirst();
					if (!fits(prank, only)) {
						deck.addLast(prank);
						continue;
					}
					tries--;
					if (run(prank, p, seen)) {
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
		int usual = usualLevel(p);
		return CALM.getOrDefault(p.getUUID(), 0) > ticks ? Math.max(1, usual - 1) : usual;
	}

	private static int usualLevel(ServerPlayer p) {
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
		if (!Settings.get().auto && ticks >= autoUntil) {
			return;
		}
		for (ServerPlayer p : targets(server)) {
			PLAYED.merge(p.getUUID(), 1, Integer::sum);
			int left = NEXT.computeIfAbsent(p.getUUID(), u -> gap()) - 1;
			if (left <= 0 && Util.getMillis() - p.getLastActionTime() > 180000) {
				// Nobody's at the keyboard. Try again shortly rather than waste it.
				left = 200;
			}
			if (left <= 0) {
				left = gap();
				int top = autoLevel(p);
				// Mostly their level, with some from the one below so it stays uneven.
				Prank did = surprise(top > 1 && RANDOM.nextInt(3) == 0 ? top - 1 : top, null, p, 8);
				if (cutShort) {
					left = 10;
				}
				if (did != null && Settings.get().watch && !Commands.isHost(p)) {
					server.getPlayerList().getPlayers().stream().filter(Commands::isHost)
							.forEach(me -> Fx.hint(me, Component.literal(p.getScoreboardName() + ": " + did.text()).withStyle(net.minecraft.ChatFormatting.GRAY)));
				}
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
