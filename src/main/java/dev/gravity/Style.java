package dev.gravity;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/** How good you look doing it. Mixing up moves climbs the ranks, and each rank throws harder and recharges faster. */
public final class Style {
	public static final int[] COLORS = {0xA97BFF, 0x6BC8FF, 0x6BFF9E, 0xFFD84A, 0xFF7A3A, 0xFF3BD0};
	private static final int[] THRESHOLDS = {0, 15, 35, 55, 75, 92};
	private static final int MAX = 100;
	private static final int HOLD_TICKS = 60;
	private static final int REMEMBERED = 3;
	private final Deque<String> recent = new ArrayDeque<>();
	private float points;
	private int idle;

	public int rank() {
		int rank = 0;
		while (rank + 1 < THRESHOLDS.length && this.points >= THRESHOLDS[rank + 1]) {
			rank++;
		}

		return rank;
	}

	public int percent() {
		return (int)this.points;
	}

	void hit(final ServerPlayer player, final float dealt, final boolean killed) {
		this.add(player, Math.min(6.0F, dealt * 0.35F) + (killed ? 5.0F : 0.0F));
	}

	/** Doing the same thing over and over is worth less and less. */
	void trick(final ServerPlayer player, final String name) {
		long repeats = this.recent.stream().filter(name::equals).count();
		this.recent.addLast(name);
		if (this.recent.size() > REMEMBERED) {
			this.recent.removeFirst();
		}

		this.add(player, 12.0F / (1 << repeats));
	}

	private void add(final ServerPlayer player, final float amount) {
		int before = this.rank();
		this.points = Math.min(MAX, this.points + amount);
		this.idle = 0;
		int after = this.rank();
		if (after > before) {
			Gravity.sound(player.level(), player.position(), SoundEvents.NOTE_BLOCK_CHIME, 0.7F, 0.7F + after * 0.2F);
			if (after == COLORS.length - 1) {
				Gravity.grant(player, "style");
			}
		}
	}

	void tick() {
		if (++this.idle > HOLD_TICKS) {
			this.points = Math.max(0.0F, this.points - 0.4F);
		}
	}
}
