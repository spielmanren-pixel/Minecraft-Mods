package dev.gravity;

import dev.gravity.mixin.ConnectionAccessor;
import net.minecraft.server.level.ServerPlayer;

/** Servers throw out anyone who stays in the air for too long. Being up there on the gauntlet is no cheating. */
final class Hang {
	private Hang() {
	}

	static void on(final ServerPlayer player) {
		if (player.connection instanceof ConnectionAccessor connection) {
			connection.gravitygauntlet$setTicksInAir(0);
		}
	}
}
