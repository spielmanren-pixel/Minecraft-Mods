package dev.gravity;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Hurting, launching and rewarding. */
public final class Combat {
	private Combat() {
	}

	/** Never the owner, never their pets, and other players only where the server allows PvP between them. */
	public static boolean canHurt(final ServerPlayer owner, final Entity entity) {
		if (!(entity instanceof LivingEntity living) || !living.isAlive() || entity == owner || entity instanceof ArmorStand) {
			return false;
		}

		if (entity instanceof Player player) {
			return !player.isSpectator() && !player.isCreative() && owner.canHarmPlayer(player);
		}

		return !(entity instanceof OwnableEntity pet && pet.getOwner() == owner);
	}

	public static List<LivingEntity> victims(final ServerPlayer owner, final ServerLevel level, final Vec3 pos, final double radius) {
		return level.getEntitiesOfClass(
			LivingEntity.class,
			AABB.ofSize(pos, radius * 2.0, radius * 2.0, radius * 2.0),
			e -> canHurt(owner, e) && e.getBoundingBox().distanceToSqr(pos) < radius * radius
		);
	}

	public static float strike(final ServerPlayer owner, final LivingEntity victim, final float damage, final Vec3 push) {
		if (victim instanceof ServerPlayer player && Telekinesis.deflect(player, owner, damage)) {
			return 0.0F;
		}

		// A volley lands several hits inside the usual half second of immunity, and each one should count.
		victim.damageCooldownTime = 0;
		float before = victim.getHealth();
		DamageSource source = owner.level().damageSources().playerAttack(owner);
		int level = Mastery.level(owner);
		victim.hurtServer(owner.level(), source, victim instanceof Player player ? Fair.damage(player, damage / Mastery.power(level) * Mastery.duel(level), source) : damage);
		float dealt = Math.max(0.0F, before - victim.getHealth());
		if (push != Vec3.ZERO) {
			fling(victim, victim.getDeltaMovement().add(victim instanceof Player player ? push.scale(Fair.launch(player)) : push));
		}

		if (dealt > 0.0F) {
			Net.send(owner, new Net.Fx(Net.Effect.HIT_MARKER.ordinal(), Vec3.ZERO, Vec3.ZERO, victim.isAlive() ? 1.0F : 2.0F, 0xFFFFFF));
			Telekinesis.of(owner).reward(owner, victim, dealt, !victim.isAlive());
		}

		return dealt;
	}

	public static void blast(
		final ServerPlayer owner, final ServerLevel level, final Vec3 pos, final double radius, final float damage, final double launch, final int color
	) {
		for (LivingEntity victim : victims(owner, level, pos, radius)) {
			Vec3 away = victim.position().subtract(pos).multiply(1.0, 0.0, 1.0);
			double closeness = 1.0 - Math.min(1.0, away.length() / radius) * 0.5;
			Vec3 push = (away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize().scale(launch * 0.8)).add(0.0, launch, 0.0);
			strike(owner, victim, (float)(damage * closeness), push.scale(closeness));
		}

		Net.effect(level, Net.Effect.SHOCKWAVE, pos, (float)radius, color);
	}

	public static void fling(final Entity entity, final Vec3 velocity) {
		entity.setDeltaMovement(velocity);
		entity.needsSync = true;
		// Players simulate their own movement, so they have to be told.
		entity.syncVelocity = true;
		if (velocity.y > 0.0) {
			entity.setOnGround(false);
		}
	}

	/** Rewards a feat with style and mastery. */
	public static void trick(final ServerPlayer player, final String name, final int xp) {
		Telekinesis.of(player).style().trick(player, name);
		Mastery.add(player, xp);
	}

	/** A button that did nothing: the HUD flashes instead of explaining itself. */
	public static void deny(final ServerPlayer player) {
		Net.send(player, new Net.Fx(Net.Effect.DENY.ordinal(), Vec3.ZERO, Vec3.ZERO, 1.0F, 0xFF5A5A));
	}
}
