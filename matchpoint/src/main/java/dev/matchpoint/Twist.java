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
	SPEED(Group.MOVING, "Super speed", "Everyone runs much faster.", percent("Faster by", 10, 400, 10, 60), times(Attributes.MOVEMENT_SPEED, 1)),
	BOUNCY(Group.MOVING, "Bouncy", "Everything is a trampoline.", percent("Bounce", 10, 100, 5, 80), plus(Attributes.BOUNCINESS, 0.01), fixed(Attributes.FALL_DAMAGE_MULTIPLIER, -0.8)),
	SLIPPERY(Group.MOVING, "Ice skates", "The ground is slippery everywhere.", percent("Less grip", 10, 95, 5, 70), times(Attributes.FRICTION_MODIFIER, -1)),
	DOUBLE_JUMP(Group.MOVING, "Double jump", "Press jump again in the air. Landing doesn't hurt.", null),
	CLIMB(Group.MOVING, "Climb walls", "Run into a wall to climb it. Sneak to let go.", null),
	TINY(Group.SIZE, "Tiny players", "Everyone is small and hard to hit.", percent("Size", 10, 90, 5, 50), size()),
	GIANT(Group.SIZE, "Giants", "Everyone is big and easy to hit.", percent("Size", 110, 500, 10, 150), size(), fixed(Attributes.STEP_HEIGHT, 0.7)),
	KNOCKBACK(Group.FIGHTING, "Big knockback", "Every hit sends people flying.", new Power("Strength", 1, 20, 1, 3, v -> "" + v), plus(Attributes.ATTACK_KNOCKBACK, 1)),
	VAMPIRE(Group.FIGHTING, "Vampires", "Hurting someone heals you.", percent("Heals", 10, 300, 10, 50)),
	GLASS(Group.FIGHTING, "Glass hearts", "Everyone has almost no health.", new Power("Hearts", 1, 5, 1, 1, v -> "" + v)),
	EXPLOSIVE(Group.FIGHTING, "Going out with a bang", "Whoever dies blows up a second later.", new Power("Blast", 1, 6, 1, 3, v -> "" + v)),
	SWITCHEROO(Group.FIGHTING, "Switcheroo", "Hit someone from far away and you swap places.", null),
	POTATO(Group.FIGHTING, "Hot potato", "One player has a bomb. Hit someone to pass it on.", seconds("Goes off after", 5, 60, 15)),
	GHOSTS(Group.HIDING, "Ghosts", "Sneak to turn invisible. Armor and held items still show.", null),
	TNT_RAIN(Group.SKY, "TNT rain", "TNT keeps falling near everyone.", seconds("Every", 1, 60, 4)),
	METEORS(Group.SKY, "Meteors", "Burning rocks fall. Get off the marked ground!", seconds("Every", 2, 60, 6)),
	SWAP(Group.CLOCK, "Musical chairs", "Everyone swaps places.", seconds("Every", 5, 300, 45)),
	RED_LIGHT(Group.CLOCK, "Red light, green light", "Move on a red light and you lose a heart.", seconds("Every", 10, 300, 30)),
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
			case TINY -> GIANT;
			case GIANT -> TINY;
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
