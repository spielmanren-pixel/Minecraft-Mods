package dev.matchpoint;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Maps that are drawn before anyone needs them: the ones people vote on while they vote, and the next one while everyone
 * still looks at the results. Drawing a big map takes a second or two, and this way nobody ever waits for it.
 */
final class Blueprints {
	/** What a drawing depends on. When someone joins just before it starts, it doesn't fit any more and is made again. */
	record Key(ArenaMap map, int radius, int players, int floors, OwnMaps.Own own) {
		Key(ArenaMap map, int radius, int players, int floors) {
			this(map, radius, players, floors, null);
		}
	}

	/** Each of them takes some memory, so only as many as there are maps in a vote. */
	private static final int MOST = 5;
	private final Map<Key, CompletableFuture<MapBuilder.Drawing>> ready = new LinkedHashMap<>();
	/** The lobby always looks the same, so it's drawn once, before any world is open, and kept. */
	static final Key LOBBY = new Key(ArenaMap.LOBBY, Lobby.RADIUS, 12, 1);
	private static CompletableFuture<MapBuilder.Drawing> lobby;

	static synchronized CompletableFuture<MapBuilder.Drawing> lobby() {
		if (lobby == null || lobby.isCompletedExceptionally()) lobby = MapBuilder.drawing(LOBBY);
		return lobby;
	}

	/** This one may be needed soon. Drawn away from the game, so nobody notices. */
	void want(Key key) {
		if (key.equals(LOBBY)) {
			lobby();
			return;
		}
		if (key.map == ArenaMap.MY_WORLD || key.map == ArenaMap.RANDOM || key.map == ArenaMap.VOTE || key.map == ArenaMap.BED_ISLANDS || ready.containsKey(key)) return;
		for (Iterator<Key> old = ready.keySet().iterator(); ready.size() >= MOST && old.hasNext();) {
			old.next();
			old.remove();
		}
		ready.put(key, MapBuilder.drawing(key));
	}

	/** Gives it away, because everyone gets a map of their own. Null when nobody saw it coming. */
	CompletableFuture<MapBuilder.Drawing> take(Key key) {
		if (key.equals(LOBBY)) return lobby();
		CompletableFuture<MapBuilder.Drawing> drawing = ready.remove(key);
		return drawing == null || drawing.isCompletedExceptionally() ? null : drawing;
	}

	/** Just this one. The rest isn't needed any more. */
	void only(Key key) {
		ready.keySet().removeIf(k -> !k.equals(key));
		want(key);
	}

	/** Whether it's drawn already. */
	boolean has(Key key) {
		if (key.equals(LOBBY)) return lobby().isDone();
		return ready.containsKey(key) && ready.get(key).isDone();
	}

	/** Once a round is on its way, the rest is only in the way. */
	void clear() {
		ready.clear();
	}

	boolean finished() {
		return ready.values().stream().allMatch(CompletableFuture::isDone);
	}

	int size() {
		return ready.size();
	}
}
