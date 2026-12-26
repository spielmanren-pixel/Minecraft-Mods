package io.github.somethingsoff;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Makes sure no prank ever costs anyone a life. */
public final class Safe {
	private static final Map<UUID, Integer> UNTIL = new HashMap<>();

	private Safe() {
	}

	static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer p && isOn(p) && (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FLY_INTO_WALL))));
		// Whatever a prank brought along may sting, but never enough to kill. Its fireworks are only for show.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!TempMobs.is(source.getEntity()) && !TempMobs.is(source.getDirectEntity())) {
				return true;
			}
			return !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypes.FIREWORKS) && entity.getHealth() + entity.getAbsorptionAmount() - amount >= 4;
		});
	}

	/** No falling or squashing damage for this long. */
	public static void fall(ServerPlayer p, int ticks) {
		UNTIL.merge(p.getUUID(), p.level().getServer().getTickCount() + ticks, Math::max);
	}

	public static boolean isOn(ServerPlayer p) {
		return UNTIL.getOrDefault(p.getUUID(), -1) >= p.level().getServer().getTickCount();
	}

	static void reset() {
		UNTIL.clear();
	}

	/** True when there's solid ground all around and nothing that burns, so a nudge can't hurt. */
	public static boolean footing(Ctx c) {
		if (!c.p.onGround()) {
			return false;
		}
		BlockPos at = c.p.blockPosition();
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				boolean ground = false;
				for (int y = 1; y >= -3; y--) {
					BlockPos pos = at.offset(x, y, z);
					var state = c.level.getBlockState(pos);
					if (state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.LAVA) || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK)) {
						return false;
					}
					ground |= y < 1 && !state.getCollisionShape(c.level, pos).isEmpty();
				}
				if (!ground) {
					return false;
				}
			}
		}
		return true;
	}
}
