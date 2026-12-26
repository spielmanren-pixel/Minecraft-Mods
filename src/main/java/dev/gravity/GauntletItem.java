package dev.gravity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Right click grabs. Everything else arrives as a {@link Net.Press}, because vanilla only has one use button. */
public class GauntletItem extends Item {
	public GauntletItem(final Properties properties) {
		super(properties);
	}

	public static boolean isHolding(final LivingEntity player) {
		return player.getMainHandItem().getItem() instanceof GauntletItem || player.getOffhandItem().getItem() instanceof GauntletItem;
	}

	@Override
	public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			if (player.isShiftKeyDown()) {
				Telekinesis.of(serverPlayer).releaseAll(serverPlayer);
			} else {
				Telekinesis.of(serverPlayer).grab(serverPlayer);
			}
		}

		// Not SUCCESS: a swing every few ticks while sweeping looks frantic.
		return InteractionResult.CONSUME;
	}
}
