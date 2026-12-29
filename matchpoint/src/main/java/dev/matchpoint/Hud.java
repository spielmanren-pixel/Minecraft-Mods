package dev.matchpoint;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The line above each player's hotbar. Many things want to be there at once: a hit, the ring, the tracker, how long
 * you're safe. This puts them in one calm line instead of letting them flicker over each other: something that just
 * happened comes first for a moment, then the two most important ongoing lines, side by side.
 */
final class Hud {
	/** Ongoing lines, the most important first. The first few fill the line on their own. */
	enum Line {
		PAUSED(true), LOADING(true), BACK(true), SAFE(false), GRACE(false), GOAL(false), EVENT(false), TRACKER(false), CROWD(false), WATCHING(false), HERO(false);

		final boolean alone;

		Line(boolean alone) {
			this.alone = alone;
		}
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
		p.sendOverlayMessage(text);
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
			p.sendOverlayMessage(text);
		}
	}

	private static Component compose(Screen s) {
		List<Component> parts = new ArrayList<>();
		for (Map.Entry<Line, Shown> e : s.lines.entrySet()) {
			if (e.getKey().alone) return e.getValue().text();
			parts.add(e.getValue().text());
			if (parts.size() == 2) break;
		}
		if (parts.isEmpty()) return null;
		if (parts.size() == 1) return parts.getFirst();
		MutableComponent both = Component.empty().append(parts.get(0));
		return both.append(Component.literal("   |   ").withStyle(ChatFormatting.DARK_GRAY)).append(parts.get(1));
	}

	/** What someone's line says now, for the tests. */
	String reads(UUID id) {
		Screen s = screens.get(id);
		Component text = s == null ? null : compose(s);
		return text == null ? "" : text.getString();
	}
}
