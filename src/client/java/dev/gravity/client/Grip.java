package dev.gravity.client;

import com.mojang.serialization.MapCodec;
import dev.gravity.Moves;
import dev.gravity.Telekinesis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** How closed the glove is, from an open palm (0) to a fist (1). The hand opens to hold things and snaps shut to throw. */
public record Grip() implements RangeSelectItemModelProperty {
	public static final MapCodec<Grip> CODEC = MapCodec.unit(new Grip());
	private static final float RELAXED = 0.55F;
	private static final Map<LivingEntity, Hand> HANDS = new WeakHashMap<>();

	private static final class Hand {
		private float closed = RELAXED;
		private long last = System.nanoTime();
	}

	@Override
	public float get(final ItemStack stack, final @Nullable ClientLevel level, final @Nullable ItemOwner owner, final int seed) {
		LivingEntity entity = owner == null ? null : owner.asLivingEntity();
		if (entity == null) {
			return RELAXED;
		}

		float wanted = RELAXED;
		if (entity.isSwinging()) {
			wanted = 1.0F;
		} else if (entity == Minecraft.getInstance().player && (GloveMotion.isYanking() || Hud.wound() > 0.0F) || entity.getAttachedOrElse(Moves.LAUNCHED, false) || entity.getAttachedOrElse(Moves.DIVING, false)) {
			wanted = 1.0F;
		} else if (entity == Minecraft.getInstance().player && Minecraft.getInstance().options.keyUse.isDown()) {
			wanted = 0.0F;
		} else if (entity.hasAttached(Moves.ZIP_TO) || !entity.getAttachedOrElse(Telekinesis.HELD_IDS, List.of()).isEmpty()) {
			wanted = 0.0F;
		}

		Hand hand = HANDS.computeIfAbsent(entity, e -> new Hand());
		long now = System.nanoTime();
		double seconds = Math.clamp((now - hand.last) / 1.0E9, 0.0, 0.1);
		hand.last = now;
		// Snaps shut, opens softly.
		hand.closed += (wanted - hand.closed) * (float)BlockVisual.ease(wanted > hand.closed ? 34.0 : 13.0, seconds);
		return hand.closed;
	}

	@Override
	public MapCodec<Grip> type() {
		return CODEC;
	}
}
