package dev.onebrain;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;

public final class BodyHooks {
	private BodyHooks() {
	}

	public static void eating(LivingEntity entity) {
		if (entity instanceof ServerPlayer player && Game.isBody(player)) {
			Game.current().fun.onEat(player, player.getUseItem());
		}
	}

	public static void hit(ServerPlayer player) {
		if (Game.isBody(player)) {
			Game.current().onHit();
		}
	}

	/** Every arm swing arrives here, mining included. Only swings at thin air are misses. */
	public static void punched(ServerPlayer player) {
		if (Game.isBody(player)) {
			Game.current().onPunch(player.pick(player.blockInteractionRange(), 1, false).getType() == HitResult.Type.MISS);
		}
	}

	public static void dropped(ServerPlayer player) {
		if (Game.isBody(player) && !player.getInventory().getSelectedItem().isEmpty()) {
			Game.current().onDrop(player);
		}
	}

	public static void dying(ServerPlayer player) {
		if (Game.isBody(player)) {
			Game.current().riders.values().forEach(Rider::closeMenus);
		}
	}

	public static void leaving(ServerPlayer player) {
		Game game = Game.current();
		if (game != null) {
			game.onLeave(player);
		}
	}
}
