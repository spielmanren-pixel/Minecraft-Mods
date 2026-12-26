package dev.gravity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Rules for gauntlet fights between players. Hits are capped, launches wear off, nobody can be held for long,
 * and there is always something the other side can do about it.
 */
public final class Fair {
	/** Half a mob's damage, at most three and a half hearts from one hit, at most six hearts in three seconds. */
	public static final float DAMAGE = 0.5F;
	public static final float MAX_HIT = 7.0F;
	public static final float MAX_BURST = 12.0F;
	private static final float THROUGH_ARMOR = 0.5F;
	private static final int BURST_TICKS = 60;
	private static final int JUGGLE_TICKS = 50;
	private static final double[] LAUNCH = {1.0, 0.7, 0.45, 0.25};
	private static final int HOLD_TICKS = 60;
	private static final int TAPS = 3;
	private static final int IMMUNE_TICKS = 100;
	private static final Map<UUID, Fair> ALL = new HashMap<>();
	private float taken;
	private int burstStart = -BURST_TICKS;
	private int launches;
	private int lastLaunch = -JUGGLE_TICKS;
	private int immuneUntil;
	private int heldTicks;
	private int taps;
	private boolean crouched;

	private Fair() {
	}

	private static Fair of(final Player player) {
		return ALL.computeIfAbsent(player.getUUID(), id -> new Fair());
	}

	private static int now(final Player player) {
		return player.level().getServer().getTickCount();
	}

	static void clear() {
		ALL.clear();
	}

	/** Starts over with someone, as if nobody had touched them. */
	public static void forgive(final Player player) {
		ALL.remove(player.getUUID());
	}

	/** What is left of a hit once the caps have had their say. */
	static float damage(final Player victim, final float damage, final DamageSource source) {
		return pierce(victim, damage(victim, damage), source);
	}

	static float damage(final Player victim, final float damage) {
		Fair fair = of(victim);
		int now = now(victim);
		if (now - fair.burstStart >= BURST_TICKS) {
			fair.burstStart = now;
			fair.taken = 0.0F;
		}

		float allowed = Math.min(Math.min(damage * DAMAGE, MAX_HIT), MAX_BURST - fair.taken);
		fair.taken += allowed;
		return allowed;
	}

	/** Armour helps, but never takes more than half of a hit, or full diamond would make the glove a toy. */
	private static float pierce(final Player victim, final float damage, final DamageSource source) {
		float armor = victim.getArmorValue();
		float toughness = (float)victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
		float raised = damage;
		for (int i = 0; i < 24 && CombatRules.getDamageAfterAbsorb(victim, raised, source, armor, toughness) < damage * THROUGH_ARMOR; i++) {
			raised *= 1.1F;
		}

		return raised;
	}

	/** Each launch in a row carries less far, so nobody is kept in the air forever. */
	static double launch(final Player victim) {
		Fair fair = of(victim);
		int now = now(victim);
		fair.launches = now - fair.lastLaunch > JUGGLE_TICKS ? 0 : fair.launches + 1;
		fair.lastLaunch = now;
		return LAUNCH[Math.min(fair.launches, LAUNCH.length - 1)];
	}

	static boolean isFoe(final ServerPlayer player, final Player other) {
		return player.canHarmPlayer(other);
	}

	public static boolean canGrab(final ServerPlayer player, final Player other) {
		return !isFoe(player, other) || now(other) >= of(other).immuneUntil;
	}

	static void grabbed(final Player victim) {
		Fair fair = of(victim);
		fair.heldTicks = 0;
		fair.taps = 0;
		fair.crouched = victim.isShiftKeyDown();
	}

	/** Called whenever a grip ends, however it ends. */
	static void released(final ServerPlayer holder, final Player victim) {
		if (isFoe(holder, victim)) {
			of(victim).immuneUntil = now(victim) + IMMUNE_TICKS;
		}
	}

	/** Friends slip out at once. Opponents have to mash crouch, or wait until the grip gives out. */
	static boolean breaksFree(final ServerPlayer holder, final Player victim) {
		if (!isFoe(holder, victim)) {
			return victim.isShiftKeyDown();
		}

		Fair fair = of(victim);
		boolean crouching = victim.isShiftKeyDown();
		if (crouching && !fair.crouched) {
			fair.taps++;
			Net.effect(holder.level(), Net.Effect.SPARK, victim.getBoundingBox().getCenter(), 0.6F + fair.taps * 0.3F, 0xFFFFFF);
		}

		fair.crouched = crouching;
		return ++fair.heldTicks > HOLD_TICKS || fair.taps >= TAPS;
	}
}
