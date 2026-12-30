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

/** What a fight feels like: the last blow in slow motion, hits in a row, flames on a streak, and red edges when it gets close. */
final class Feel {
	/** Ticks a second while the last blow plays out, and how many of those ticks. */
	private static final float SLOW = 5;
	private static final int SLOW_TICKS = 8;
	/** Hits this close together count as in a row. */
	private static final int ROW = 60;

	private final Game game;
	/** When someone last went down, or the last point was scored. */
	private int lastBlow = -100;
	private int slow = -1;
	private final Set<UUID> red = new HashSet<>();

	Feel(Game game) {
		this.game = game;
	}

	// The last blow

	/** Something happened that could end the round. */
	void blow() {
		lastBlow = game.server.getTickCount();
	}

	/** The round is over. When it ended with a blow, everyone gets to enjoy it. */
	void finish() {
		var rate = game.server.tickRateManager();
		if (!game.settings.slowFinish || game.server.getTickCount() - lastBlow > 4 || rate.tickrate() != 20 || rate.isFrozen()) return;
		rate.setTickRate(SLOW);
		slow = SLOW_TICKS;
		game.sound(SoundEvents.PLAYER_ATTACK_CRIT, 0.5f);
	}

	boolean slowed() {
		return slow >= 0;
	}

	/** Back to normal, unless someone set another speed in between. */
	private void normal() {
		slow = -1;
		var rate = game.server.tickRateManager();
		if (rate.tickrate() < 20) rate.setTickRate(20);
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
		if (slow >= 0 && --slow < 0) normal();
		if (game.phase() != Phase.FIGHT) {
			if (!red.isEmpty()) calm();
			return;
		}
		if (game.clock % 4 == 0 && game.settings.streakFlames && !game.secret()) game.eachFighter((c, p) -> flames(c, p));
		if (game.clock % 10 == 0 && game.settings.heartbeat) edges();
	}

	/** From three kills in a row there's fire at their feet, and it changes the longer it goes on. */
	private void flames(Contestant c, ServerPlayer p) {
		if (c.streak < 3 || !p.isAlive() || p.isShiftKeyDown() || p.hasEffect(MobEffects.INVISIBILITY)) return;
		ParticleOptions what = c.streak >= 8 ? ParticleTypes.END_ROD : c.streak >= 5 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
		Flair.send(p.level(), what, p.position().add(0, 0.12, 0), Math.min(4, c.streak - 1), 0.22, 0.04, 0.01);
	}

	/** The edges of the screen turn red at three hearts, in time with the heartbeat. The game does that near a border, so it works without the mod. */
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
