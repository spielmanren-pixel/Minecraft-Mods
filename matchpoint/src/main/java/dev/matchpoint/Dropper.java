package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** A long way down with a small hole in every floor, beams between them and water at the end. The holes are somewhere else every time. */
final class Dropper extends Lobby.Fun {
	private static final String KEY = "dropper";
	private static final Identifier SLOW = Matchpoint.id("dropper");
	/** How far around it somebody's still at it. */
	private static final double NEAR = Well.WIDE + 2.4;

	/** Everyone who's there, and how often in a row they got through. */
	private final Map<UUID, Integer> streaks = new HashMap<>();
	private Entity board;
	/** Someone got through or hit a floor, so the holes move once nobody is in there. */
	private boolean used;

	Dropper(Lobby lobby) {
		super(lobby);
	}

	@Override
	boolean has(UUID id) {
		return streaks.containsKey(id);
	}

	@Override
	void open() {
		streaks.clear();
		board = null;
		used = false;
		show();
	}

	private void show() {
		board = lobby.words(board, lobby.at(Well.X - 1, 2.7, Well.Z + Well.WIDE + 1), lobby.board("Dropper", KEY, false, 3), 1);
	}

	/** Where they are, from the middle of the opening. */
	private Vec3 from(ServerPlayer p) {
		return lobby.from(p).subtract(Well.X, 0, Well.Z);
	}

	private boolean near(ServerPlayer p) {
		Vec3 at = from(p);
		return Math.hypot(at.x, at.z) < (at.y < -1 ? Well.WIDE + 1 : NEAR) && at.y > -Well.END - 2 && at.y < 4;
	}

	/** On their way down, so nobody has to bring them back. */
	boolean falls(ServerPlayer p) {
		return has(p.getUUID()) && from(p).y < -1 && near(p);
	}

	@Override
	void tick(ServerPlayer p, int now) {
		if (!near(p)) {
			leave(p);
			return;
		}
		if (streaks.putIfAbsent(p.getUUID(), 0) == null) {
			// A lot lighter, so there's time to steer.
			Game.setModifier(p, Attributes.GRAVITY, SLOW, -0.75, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		double y = from(p).y;
		if (y > -2) return;
		if (y < 1 - Well.WATER || p.isInWater()) {
			int streak = streaks.merge(p.getUUID(), 1, Integer::sum);
			game.arenaLevel().sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + 0.5, p.getZ(), 30, 0.5, 0.2, 0.5, 0.1);
			back(p);
			lobby.done(p, KEY, "the dropper", streak, false);
			show();
		} else if (p.onGround()) {
			streaks.put(p.getUUID(), 0);
			back(p);
			Game.soundFor(p, "entity.player.small_fall", 1);
		}
	}

	/** On the edge again, looking in. */
	private void back(ServerPlayer p) {
		used = true;
		double x = 0.53, z = -0.85, out = Well.WIDE + 1.2;
		lobby.put(p, lobby.at(Well.X + x * out, 0, Well.Z + z * out), lobby.at(Well.X, 0, Well.Z));
		p.setDeltaMovement(Vec3.ZERO);
	}

	@Override
	void tick(int now) {
		if (!used || game.server.getPlayerList().getPlayers().stream().anyMatch(this::falls)) return;
		used = false;
		java.util.random.RandomGenerator random = java.util.random.RandomGenerator.getDefault();
		Well.floors(Well.holes(random), random).forEach((at, block) -> lobby.set(lobby.middle.offset(Well.X + at[0], at[1], Well.Z + at[2]), block));
	}

	static void clear(ServerPlayer p) {
		Game.setModifier(p, Attributes.GRAVITY, SLOW, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	@Override
	void leave(ServerPlayer p) {
		if (streaks.remove(p.getUUID()) == null) return;
		clear(p);
		if (from(p).y < -1) back(p);
	}
}
