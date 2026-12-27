package dev.matchpoint;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Something odd about a round. Made of normal attributes, so friends without the mod get it too. */
public enum Twist {
	NONE("None", "A normal round.", Map.of()),
	RANDOM("Surprise", "A different twist every round.", Map.of()),
	MOON("Moon jumps", "Jump high and float down.", Map.of(Attributes.GRAVITY, -0.6, Attributes.FALL_DAMAGE_MULTIPLIER, -0.8)),
	SPEED("Super speed", "Everyone runs much faster.", Map.of(Attributes.MOVEMENT_SPEED, 0.6)),
	TINY("Tiny players", "Half the size and hard to hit.", Map.of(Attributes.SCALE, -0.5)),
	GIANT("Giants", "Bigger, and easier to hit.", Map.of(Attributes.SCALE, 0.5, Attributes.STEP_HEIGHT, 0.7)),
	HEAVY("Heavy hits", "Melee hits do double damage.", Map.of(Attributes.ATTACK_DAMAGE, 1.0)),
	REACH("Long arms", "Hit players from much further away.", Map.of(Attributes.ENTITY_INTERACTION_RANGE, 1.0)),
	KNOCKBACK("Big knockback", "Every hit sends people flying.", Map.of()),
	VAMPIRE("Vampires", "Hurting someone heals you for half of it.", Map.of()),
	SWAP("Musical chairs", "Everyone swaps places every 45 seconds.", Map.of()),
	GLASS("Glass hearts", "Everyone has just one heart.", Map.of()),
	GHOSTS("Ghosts", "Sneak to turn invisible. Armor and held items still show.", Map.of()),
	TNT_RAIN("TNT rain", "Lit TNT keeps falling near everyone. Don't stand still.", Map.of()),
	LUCKY("Lucky dip", "Everyone gets a random item every 30 seconds.", Map.of()),
	BLACKOUT("Blackout", "Darkness closes in on everyone.", Map.of());

	static final List<Twist> REAL = List.of(MOON, SPEED, TINY, GIANT, HEAVY, REACH, KNOCKBACK, VAMPIRE, SWAP, GLASS, GHOSTS, TNT_RAIN, LUCKY, BLACKOUT);

	public final String label;
	public final String description;
	/** How much each attribute changes, as a share of its normal value. */
	final Map<Holder<Attribute>, Double> changes;

	Twist(String label, String description, Map<Holder<Attribute>, Double> changes) {
		this.label = label;
		this.description = description;
		this.changes = changes;
	}
}
