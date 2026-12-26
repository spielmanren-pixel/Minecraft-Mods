package dev.onebrain;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

public final class BodyHooks {
	private BodyHooks() {
	}

	public static void eating(LivingEntity entity) {
		if (entity instanceof ServerPlayer player && Game.isBody(player)) {
			Game.current().fun.onEat(player, player.getUseItem());
		}
	}

	/** The body's own game reports its swings and hits like anyone's. */
	public static void swung(ServerPlayer player, boolean hit) {
		if (Game.isBody(player)) {
			Game.current().onSwing(hit);
		}
	}

	public static void dropped(ServerPlayer player) {
		if (Game.isBody(player) && !player.getInventory().getSelectedItem().isEmpty()) {
			Game.current().onDrop(player);
		}
	}

	public static void leaving(ServerPlayer player) {
		Game game = Game.current();
		if (game != null) {
			game.onLeave(player);
		}
	}
}
