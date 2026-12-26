package dev.onebrain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;

/**
 * An invisible seat at the body's eyes. Friends' games see an ordinary, empty item display, so they need no mod,
 * and their own game glides them along with it.
 */
final class Seat extends Display.ItemDisplay {
	/** Ticks each move is spread over. Hides uneven internet without adding much delay. */
	private static final int GLIDE = 2;

	Seat(ServerLevel level) {
		super(EntityTypes.ITEM_DISPLAY, level);
		setPosRotInterpolationDuration(GLIDE);
		setNoGravity(true);
		setSilent(true);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}
}
