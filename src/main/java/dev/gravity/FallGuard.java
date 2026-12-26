package dev.gravity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;

/** Brief fall-damage immunity after the gauntlet launches a player, so flying about is fun instead of fatal. */
public final class FallGuard {
	private static final Map<UUID, Integer> TICKS_LEFT = new HashMap<>();

	private FallGuard() {
	}

	public static void protect(final Player player, final int ticks) {
		TICKS_LEFT.merge(player.getUUID(), ticks, Math::max);
	}

	public static boolean isProtected(final Player player) {
		return TICKS_LEFT.containsKey(player.getUUID());
	}

	static void tick() {
		TICKS_LEFT.replaceAll((id, ticks) -> ticks - 1);
		TICKS_LEFT.values().removeIf(ticks -> ticks <= 0);
	}

	static void clear() {
		TICKS_LEFT.clear();
	}
}
