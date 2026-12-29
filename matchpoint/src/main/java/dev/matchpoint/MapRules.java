package dev.matchpoint;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Some maps have rules of their own: you weigh nothing on the moon, and nobody drowns in the sunken city. */
final class MapRules {
	private static final Identifier RULE = Matchpoint.id("map_rule");
	private static final List<Holder<MobEffect>> SEA = List.of(MobEffects.WATER_BREATHING, MobEffects.DOLPHINS_GRACE, MobEffects.CONDUIT_POWER);

	private MapRules() {
	}

	/** At the start of every life. */
	static void apply(ServerPlayer p, ArenaMap map) {
		clear(p);
		if (map == ArenaMap.MOON) {
			Game.setModifier(p, Attributes.GRAVITY, RULE, -0.62, Operation.ADD_MULTIPLIED_TOTAL);
			Game.setModifier(p, Attributes.FALL_DAMAGE_MULTIPLIER, RULE, -0.9, Operation.ADD_MULTIPLIED_TOTAL);
		}
		if (map == ArenaMap.SUNKEN_CITY) for (Holder<MobEffect> effect : SEA) p.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	static void clear(ServerPlayer p) {
		Game.setModifier(p, Attributes.GRAVITY, RULE, 0, Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(p, Attributes.FALL_DAMAGE_MULTIPLIER, RULE, 0, Operation.ADD_MULTIPLIED_TOTAL);
	}
}
