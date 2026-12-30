package dev.matchpoint;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Something odd about a round. Any number can be on at once. None of them need the mod, so friends get them too. */
public enum Twist implements Settings.Named {
	MOON(Group.MOVING, "Moon jumps", "Jump high and float down.", percent("Less gravity", 10, 95, 5, 60), times(Attributes.GRAVITY, -1), fixed(Attributes.FALL_DAMAGE_MULTIPLIER, -0.8)),
	LEAD(Group.MOVING, "Lead boots", "Everyone is heavy. You can barely jump.", percent("More gravity", 25, 400, 25, 100), times(Attributes.GRAVITY, 1)),
	SPEED(Group.MOVING, "Super speed", "Everyone runs much faster.", percent("Faster by", 10, 400, 10, 60), times(Attributes.MOVEMENT_SPEED, 1)),
	BOUNCY(Group.MOVING, "Bouncy", "Everything is a trampoline.", percent("Bounce", 10, 100, 5, 80), plus(Attributes.BOUNCINESS, 0.01), fixed(Attributes.FALL_DAMAGE_MULTIPLIER, -0.8)),
	SLIPPERY(Group.MOVING, "Ice skates", "The ground is slippery everywhere.", percent("Less grip", 10, 95, 5, 70), times(Attributes.FRICTION_MODIFIER, -1)),
	GROUNDED(Group.MOVING, "No jumping", "Nobody can jump, but you walk up blocks.", null, fixed(Attributes.JUMP_STRENGTH, -1), plus(Attributes.STEP_HEIGHT, 0.5)),
	DASH(Group.MOVING, "Dash", "Tap sneak twice to dash forward.", seconds("Again after", 1, 30, 4)),
	DOUBLE_JUMP(Group.MOVING, "Double jump", "Press jump again in the air. Landing doesn't hurt.", null),
	HOT_FEET(Group.MOVING, "Hot feet", "Stand still too long and you catch fire.", seconds("After", 2, 30, 5)),

	TINY(Group.SIZE, "Tiny players", "Everyone is small and hard to hit.", percent("Size", 10, 90, 5, 50), size()),
	GIANT(Group.SIZE, "Giants", "Everyone is big and easy to hit.", percent("Size", 110, 500, 10, 150), size(), fixed(Attributes.STEP_HEIGHT, 0.7)),
	SNOWBALL(Group.SIZE, "Growing", "Kills make you bigger and stronger until you die.", percent("Every kill", 5, 100, 5, 20)),
	SHAPESHIFT(Group.SIZE, "Shapeshifters", "Everyone keeps changing size.", seconds("Every", 5, 120, 15)),

	HEAVY(Group.FIGHTING, "Heavy hits", "Melee hits do much more damage.", percent("More damage", 10, 1000, 10, 100), times(Attributes.ATTACK_DAMAGE, 1)),
	REACH(Group.FIGHTING, "Long arms", "You can hit from much further away.", percent("Further by", 10, 500, 10, 100), times(Attributes.ENTITY_INTERACTION_RANGE, 1)),
	KNOCKBACK(Group.FIGHTING, "Big knockback", "Every hit sends people flying.", new Power("Strength", 1, 20, 1, 3, v -> "" + v), plus(Attributes.ATTACK_KNOCKBACK, 1)),
	VAMPIRE(Group.FIGHTING, "Vampires", "Hurting someone heals you.", percent("Heals", 10, 300, 10, 50)),
	MIRROR(Group.FIGHTING, "Mirror", "Hurting someone hurts you too.", percent("Comes back", 10, 200, 10, 50)),
	RAGE(Group.FIGHTING, "Rage", "Less health means harder hits.", percent("At most", 25, 500, 25, 100)),
	FIRE(Group.FIGHTING, "Fire fists", "Hits set people on fire.", seconds("Burns for", 1, 30, 4)),
	FROST(Group.FIGHTING, "Frostbite", "Hits slow people down.", seconds("Slow for", 1, 30, 3)),
	GLASS(Group.FIGHTING, "Glass hearts", "Everyone has almost no health.", new Power("Hearts", 1, 5, 1, 1, v -> "" + v)),
	HEART_STEAL(Group.FIGHTING, "Heart steal", "Kills give you extra hearts until you die.", new Power("Hearts per kill", 1, 5, 1, 1, v -> "" + v)),
	LAST_STAND(Group.FIGHTING, "Last stand", "At your last heart you get strong and fast, once per life.", seconds("Lasts", 2, 20, 6)),
	LONG_SHOTS(Group.FIGHTING, "Long shots", "The further away you are, the more your shots hurt.", percent("More per 10 blocks", 10, 300, 10, 50)),
	BERSERK(Group.FIGHTING, "Berserk", "Kills make you run and hit faster until you die.", percent("Every kill", 5, 100, 5, 15)),
	UPPERCUT(Group.FIGHTING, "Uppercut", "Hits throw people straight up.", new Power("Strength", 1, 10, 1, 4, v -> "" + v)),
	EXPLOSIVE(Group.FIGHTING, "Going out with a bang", "Whoever dies blows up a second later.", new Power("Blast", 1, 6, 1, 3, v -> "" + v)),
	GOLDEN(Group.FIGHTING, "Golden hearts", "Avoid damage for a while to get two golden hearts.", seconds("After", 3, 60, 10)),
	ENDLESS_ARROWS(Group.FIGHTING, "Endless arrows", "Everyone has a bow and never runs out of arrows.", null),

	GHOSTS(Group.HIDING, "Ghosts", "Sneak to turn invisible. Armor and held items still show.", null),
	BLACKOUT(Group.HIDING, "Blackout", "Darkness closes in on everyone.", null),
	SPOTLIGHT(Group.HIDING, "Spotlight", "One player at a time glows through walls.", seconds("Next one after", 5, 120, 20)),

	TNT_RAIN(Group.SKY, "TNT rain", "TNT keeps falling near everyone.", seconds("Every", 1, 60, 4)),
	ARROW_RAIN(Group.SKY, "Arrow rain", "Arrows keep falling near everyone.", seconds("Every", 1, 60, 3)),
	ANVILS(Group.SKY, "Anvils", "Anvils keep falling near everyone. Look up!", seconds("Every", 1, 60, 6)),
	STORM(Group.SKY, "Thunderstorm", "Lightning keeps striking near everyone.", seconds("Every", 1, 60, 10)),
	PRESENTS(Group.SKY, "Presents", "Random items fall from the sky.", seconds("Every", 3, 120, 15)),

	SWAP(Group.CLOCK, "Musical chairs", "Everyone swaps places.", seconds("Every", 5, 300, 45)),
	LUCKY(Group.CLOCK, "Lucky dip", "Everyone gets a random item.", seconds("Every", 5, 300, 30)),
	ROULETTE(Group.CLOCK, "Potion roulette", "Everyone gets a random effect, good or bad.", seconds("Every", 5, 300, 30)),
	FLOATY(Group.CLOCK, "Lift-off", "Everyone floats up for a moment.", seconds("Every", 5, 300, 40)),
	REGEN(Group.CLOCK, "Fast healing", "Everyone heals quickly.", seconds("A heart every", 1, 30, 3)),
	RADAR(Group.CLOCK, "Radar", "Everyone glows through walls for a moment.", seconds("Every", 5, 120, 20)),
	SHUFFLE(Group.CLOCK, "Hotbar shuffle", "Everyone's hotbar gets mixed up.", seconds("Every", 5, 300, 25)),
	MAGNET(Group.CLOCK, "Magnet", "Everyone is pulled toward the middle.", seconds("Every", 5, 300, 30)),
	RED_LIGHT(Group.CLOCK, "Red light, green light", "Move on a red light and you lose a heart.", seconds("Every", 10, 300, 30)),

	CLIMB(Group.MOVING, "Climb walls", "Run into a wall to climb it. Sneak to let go.", null),
	SHRINK(Group.SIZE, "Shrinking", "Every hit makes you smaller until you die.", percent("Every hit", 2, 30, 1, 6)),
	COMBO(Group.FIGHTING, "Hot streak", "Each hit in a row does more damage, until someone hits you.", percent("Every hit", 5, 50, 5, 10)),
	JACKPOT(Group.FIGHTING, "Lucky hits", "Some hits do triple damage.", new Power("One in", 2, 20, 1, 6, v -> "" + v)),
	CHAIN(Group.FIGHTING, "Chain lightning", "Hits jump to someone else nearby.", percent("Of the damage", 10, 100, 10, 50)),
	DISARM(Group.FIGHTING, "Disarm", "Some hits knock what you hold into your bag.", new Power("One in", 2, 20, 1, 5, v -> "" + v)),
	SWITCHEROO(Group.FIGHTING, "Switcheroo", "Hit someone from far away and you swap places.", null),
	POTATO(Group.FIGHTING, "Hot potato", "One player has a bomb. Hit someone to pass it on.", seconds("Goes off after", 5, 60, 15)),
	METEORS(Group.SKY, "Meteors", "Burning rocks fall. Get off the marked ground!", seconds("Every", 2, 60, 6)),
	CREEPERS(Group.CLOCK, "Creeper post", "Everyone gets a creeper.", seconds("Every", 10, 300, 40)),
	WIND(Group.CLOCK, "Gusts", "The wind pushes everyone the same way.", seconds("Every", 3, 120, 12)),
	HEARTS(Group.CLOCK, "Health swap", "Everyone gets someone else's health.", seconds("Every", 10, 300, 30)),
	BLOCKS(Group.CLOCK, "Lucky blocks", "Everyone gets a block with a surprise inside, good or bad.", seconds("Every", 5, 300, 25));

	public enum Group {
		MOVING("Moving"), SIZE("Size"), FIGHTING("Fighting"), HIDING("Hiding"), SKY("From the sky"), CLOCK("Every so often");

		public final String label;

		Group(String label) {
			this.label = label;
		}
	}

	/** How strong a twist is, or how often it happens. */
	public record Power(String label, int min, int max, int step, int normal, IntFunction<String> text) {
	}

	/** A changed attribute: an amount that never changes, plus an amount for every point of power. */
	record Change(Holder<Attribute> attribute, Operation operation, double fixed, double perPoint) {
		double amount(int power) {
			return fixed + perPoint * power;
		}
	}

	public final Group group;
	public final String label;
	public final String description;
	/** Null when there is nothing to set. */
	public final Power power;
	final List<Change> changes;

	Twist(Group group, String label, String description, Power power, Change... changes) {
		this.group = group;
		this.label = label;
		this.description = description;
		this.power = power;
		this.changes = List.of(changes);
	}

	@Override
	public String label() {
		return label;
	}

	@Override
	public String help() {
		return description;
	}

	/** Two of a kind that would cancel each other out. */
	public Twist opposite() {
		return switch (this) {
			case MOON -> LEAD;
			case LEAD -> MOON;
			case TINY -> GIANT;
			case GIANT -> TINY;
			case GROUNDED -> DOUBLE_JUMP;
			case DOUBLE_JUMP -> GROUNDED;
			default -> null;
		};
	}

	/** Adds or removes a twist, making room for it when its opposite is on. */
	public static void toggle(java.util.Set<Twist> twists, Twist twist) {
		if (twists.remove(twist)) return;
		if (twist.opposite() != null) twists.remove(twist.opposite());
		twists.add(twist);
	}

	static List<Twist> in(Group group) {
		return Arrays.stream(values()).filter(t -> t.group == group).toList();
	}

	private static Power percent(String label, int min, int max, int step, int normal) {
		return new Power(label, min, max, step, normal, v -> v + "%");
	}

	private static Power seconds(String label, int min, int max, int normal) {
		return new Power(label, min, max, 1, normal, Settings::duration);
	}

	/** Changes by this share of its normal value, times the power in percent. */
	private static Change times(Holder<Attribute> attribute, double share) {
		return new Change(attribute, Operation.ADD_MULTIPLIED_TOTAL, 0, share / 100);
	}

	private static Change plus(Holder<Attribute> attribute, double perPoint) {
		return new Change(attribute, Operation.ADD_VALUE, 0, perPoint);
	}

	private static Change fixed(Holder<Attribute> attribute, double share) {
		return new Change(attribute, Operation.ADD_MULTIPLIED_TOTAL, share, 0);
	}

	private static Change size() {
		return new Change(Attributes.SCALE, Operation.ADD_MULTIPLIED_TOTAL, -1, 0.01);
	}
}
