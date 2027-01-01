package dev.matchpoint;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A ball and two goals next to the docks. No teams and no score: walk on and play. Only who ever scored the most is counted. */
final class Kickabout extends Lobby.Fun {
	static final String GOALS = "goals";
	private final Set<UUID> on = new HashSet<>();
	private final Map<UUID, Vec3> were = new HashMap<>();
	private final Map<UUID, Integer> kicked = new HashMap<>();
	Slimeball ball;
	private UUID last;
	private Entity board;
	private int serveAt, restless;

	Kickabout(Lobby lobby) {
		super(lobby);
	}

	@Override
	boolean has(UUID id) {
		return on.contains(id);
	}

	Slimeball.Pitch pitch() {
		return new Slimeball.Pitch(lobby.at(LobbyMap.PITCH_X, 0, LobbyMap.PITCH_Z), LobbyMap.PITCH_HALF, LobbyMap.PITCH_WIDE, LobbyMap.PITCH_GOAL, 2.6);
	}

	@Override
	void open() {
		on.clear();
		were.clear();
		// The clock begins anew each time everyone comes back, so nothing from before may count.
		kicked.clear();
		serveAt = 0;
		board = null;
		show();
		serve();
	}

	/** Over the seats, where nobody has to look past it. */
	@Override
	void show() {
		board = lobby.words(board, lobby.at(LobbyMap.PITCH_X, 3.6, LobbyMap.PITCH_Z + LobbyMap.PITCH_WIDE + 4.5), lobby.board("Most goals", GOALS, 3), 1.2f);
	}

	@Override
	void close() {
		if (ball != null) ball.gone();
		ball = null;
	}

	/** Back on the spot in the middle. */
	private void serve() {
		close();
		last = null;
		restless = game.clock;
		ball = new Slimeball(game.arenaLevel(), pitch().middle().add(0, Slimeball.BALL, 0), Vec3.ZERO);
	}

	private boolean inside(ServerPlayer p) {
		Vec3 at = lobby.from(p);
		return Math.abs(at.x - LobbyMap.PITCH_X) < LobbyMap.PITCH_HALF + 3 && Math.abs(at.z - LobbyMap.PITCH_Z) < LobbyMap.PITCH_WIDE + 0.7 && at.y > -1 && at.y < 6;
	}

	@Override
	void tick(ServerPlayer p, int now) {
		if (!inside(p)) {
			leave(p);
			return;
		}
		on.add(p.getUUID());
		Vec3 at = p.position(), pace = at.subtract(were.getOrDefault(p.getUUID(), at)).multiply(1, 0, 1);
		were.put(p.getUUID(), at);
		if (ball == null || pace.lengthSqr() > 4) return;
		if (ball.walked(p, at, pace)) last = p.getUUID();
	}

	@Override
	void tick(int now) {
		if (ball == null) {
			if (serveAt > 0 && now >= serveAt) {
				serveAt = 0;
				serve();
			}
			return;
		}
		Slimeball.Pitch grass = pitch();
		int in = 0;
		for (int i = 0; i < 2 && in == 0; i++) in = ball.roll(0.5, grass);
		ball.show();
		if (ball.goes.lengthSqr() > 0.002 || ball.at.distanceTo(grass.middle()) < 2) restless = now;
		// Left in a corner, it goes back to the middle.
		if (on.isEmpty() && now - restless > 200) serve();
		if (in == 0) return;
		ball.burst();
		ServerPlayer by = last == null ? null : game.server.getPlayerList().getPlayer(last);
		if (by != null && !Bots.is(by)) {
			game.records.best(GOALS, by.getStringUUID(), by.getPlainTextName(), Math.max(0, game.records.best(GOALS, by.getStringUUID())) + 1);
			show();
		}
		for (UUID id : on) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p == null) continue;
			Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 0.8f);
			game.flash(p, Component.literal(by == null ? "Goal!" : by.getPlainTextName() + " scored!").withStyle(ChatFormatting.GREEN));
		}
		close();
		serveAt = now + 30;
	}

	@Override
	void swings(ServerPlayer p) {
		if (ball == null || !has(p.getUUID()) || game.clock - kicked.getOrDefault(p.getUUID(), -100) < 6 || !ball.reached(p)) return;
		kicked.put(p.getUUID(), game.clock);
		last = p.getUUID();
		ball.kick(p, p.getLookAngle());
	}

	@Override
	void leave(ServerPlayer p) {
		on.remove(p.getUUID());
		were.remove(p.getUUID());
	}
}
