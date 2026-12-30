package dev.matchpoint;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.border.WorldBorder;

/** What a fight feels like: hits in a row, and red edges when it gets close. */
final class Feel {
	/** Ticks a second while the last blow plays out, and how many of those ticks. */
	/** Hits this close together count as in a row. */
	private static final int ROW = 60;

	private final Game game;
	/** When someone last went down, or the last point was scored. */
	private final Set<UUID> red = new HashSet<>();

	Feel(Game game) {
		this.game = game;
	}

	// Hits in a row

	/** Someone landed a hit. Being hit ends your own row. */
	void hit(Contestant by, Contestant c) {
		c.combo = 0;
		by.combo = game.clock - by.comboAt <= ROW ? by.combo + 1 : 1;
		by.comboAt = game.clock;
		by.bestCombo = Math.max(by.bestCombo, by.combo);
	}

	/** Higher and higher while the row goes on. */
	static float pitch(Contestant by) {
		return Math.min(2, 1.3f + Math.min(by.combo, 8) * 0.08f);
	}

	// Every tick

	void tick() {
		if (game.phase() != Phase.FIGHT) {
			if (!red.isEmpty()) calm();
			return;
		}
		if (game.clock % 10 == 0 && game.settings.heartbeat) edges();
	}

	/** The edges of the screen turn red at three hearts. The game does that near a border, so it works without the mod. */
	private void edges() {
		game.eachFighter((c, p) -> {
			boolean low = p.isAlive() && p.getHealth() <= 6 && p.getHealth() < p.getMaxHealth() && game.prefs.on(c.id, Prefs.Pref.HEARTBEAT);
			if (!low) {
				if (red.remove(c.id)) calm(p);
				return;
			}
			double far = p.level().getWorldBorder().getDistanceToBorder(p);
			if (far <= 1) return;
			red.add(c.id);
			double beat = switch (game.clock % 30 / 10) {
				case 0 -> 1;
				case 1 -> 0.75;
				default -> 0.6;
			};
			double strong = (0.35 + 0.3 * (1 - p.getHealth() / 6)) * beat;
			WorldBorder near = new WorldBorder();
			near.setWarningBlocks((int) Math.min(Integer.MAX_VALUE, far / (1 - strong)));
			p.connection.send(new ClientboundSetBorderWarningDistancePacket(near));
		});
	}

	private static void calm(ServerPlayer p) {
		p.connection.send(new ClientboundSetBorderWarningDistancePacket(p.level().getWorldBorder()));
	}

	/** Someone went down or came back: the red goes at once. */
	void calm(UUID id) {
		ServerPlayer p = red.remove(id) ? game.server.getPlayerList().getPlayer(id) : null;
		if (p != null) calm(p);
	}

	private void calm() {
		for (UUID id : Set.copyOf(red)) calm(id);
	}
}
