package dev.matchpoint;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The line above each player's hotbar. Most of the time it's empty. It's there for what someone waits for, for a run
 * they're timing, and for a moment when something just happened. What always counts, like the score or how many are
 * left, belongs to the bar at the top and the list at the side.
 */
final class Hud {
	/** Ongoing lines, the most important first. Only one is there at a time. */
	enum Line {
		PAUSED, LOADING, BACK,
		/** A countdown to something they can't do yet. */
		WAIT,
		/** Something they have to do right now. */
		HINT,
		/** How long they've been at the parkour or the docks. */
		RUN,
		/** The compass in their hand, and only while it's there. */
		TRACKER,
		/** Whose eyes they look through after a kill. */
		KILL_CAM
	}

	/** How long something that just happened stays readable. */
	private static final int MOMENT = 40;
	/** An ongoing line goes when nobody has renewed it for this long. */
	private static final int KEEP = 45;
	/** The game fades the line out by itself, so it's sent again before that. */
	private static final int AGAIN = 25;

	private record Shown(Component text, int until) {
	}

	private static final class Screen {
		int momentUntil;
		final Map<Line, Shown> lines = new EnumMap<>(Line.class);
		Component last;
		int sentAt;
	}

	private final MinecraftServer server;
	private final Map<UUID, Screen> screens = new HashMap<>();

	Hud(MinecraftServer server) {
		this.server = server;
	}

	private Screen screen(ServerPlayer p) {
		return screens.computeIfAbsent(p.getUUID(), id -> new Screen());
	}

	/** Something that just happened, like a hit or a warning. It's there right away, and ongoing lines wait for it. */
	void moment(ServerPlayer p, Component text) {
		Screen s = screen(p);
		s.momentUntil = server.getTickCount() + MOMENT;
		s.last = null;
		p.sendOverlayMessage(Mark.on(text, Mark.MOMENT));
	}

	/** Something that goes on, like the ring or the tracker. Whoever sets it renews it at least every two seconds. */
	void ongoing(ServerPlayer p, Line line, Component text) {
		screen(p).lines.put(line, new Shown(text, server.getTickCount() + KEEP));
	}

	/** This line isn't true any more, so it goes now. */
	void gone(ServerPlayer p, Line line) {
		Screen s = screens.get(p.getUUID());
		if (s != null) s.lines.remove(line);
	}

	/** Nothing of the round is left above anyone's hotbar. */
	void clear() {
		int now = server.getTickCount();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Screen s = screens.get(p.getUUID());
			if (s == null) continue;
			s.lines.clear();
			if (s.last != null && now >= s.momentUntil) p.sendOverlayMessage(Component.empty());
			s.last = null;
		}
	}

	void forget(ServerPlayer p) {
		screens.remove(p.getUUID());
	}

	void tick() {
		if (screens.isEmpty()) return;
		int now = server.getTickCount();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Screen s = screens.get(p.getUUID());
			if (s == null || now < s.momentUntil) continue;
			s.lines.values().removeIf(l -> now > l.until());
			Component text = compose(s);
			if (text == null) {
				// What was there last isn't true any more, so it doesn't linger while it fades.
				if (s.last != null) p.sendOverlayMessage(Component.empty());
				s.last = null;
				continue;
			}
			if (text.equals(s.last) && now - s.sentAt < AGAIN) continue;
			s.last = text;
			s.sentAt = now;
			p.sendOverlayMessage(Mark.on(text, Mark.PLAIN));
		}
	}

	private static Component compose(Screen s) {
		return s.lines.isEmpty() ? null : s.lines.values().iterator().next().text();
	}

	/** What someone's line says now, for the tests. */
	String reads(UUID id) {
		Screen s = screens.get(id);
		Component text = s == null ? null : compose(s);
		return text == null ? "" : text.getString();
	}
}
