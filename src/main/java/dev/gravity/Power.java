package dev.gravity;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What something does when it is thrown: how hard it hits, how it flies, and what happens to whoever it lands on. */
public record Power(float damage, int color, Flying flying, Hit hit, Burst burst) {
	private static final Hit NOTHING = i -> {
	};
	private static final Burst STAYS = i -> false;
	/** Status effects wear off much sooner on players. */
	private static final float PLAYER_DURATION = 0.4F;

	public enum Flying {
		NORMAL,
		/** Bounces from one enemy to the next. */
		BOUNCY,
		/** Goes straight through a crowd without slowing down. */
		PIERCING,
		/** Comes back to the hand that threw it. */
		BOOMERANG
	}

	/** One collision. There is no victim when only the scenery was hit. */
	public record Impact(ServerLevel level, ServerPlayer owner, Entity missile, Vec3 pos, @Nullable LivingEntity victim, float damage, Vec3 velocity, int color) {
	}

	@FunctionalInterface
	public interface Hit {
		void apply(Impact impact);

		default Hit and(final Hit next) {
			return i -> {
				this.apply(i);
				next.apply(i);
			};
		}
	}

	/** Returns true if the missile was used up. */
	@FunctionalInterface
	public interface Burst {
		boolean apply(Impact impact);
	}

	static Power of(final double damage, final int color) {
		return new Power((float)damage, color, Flying.NORMAL, NOTHING, STAYS);
	}

	Power flying(final Flying next) {
		return new Power(this.damage, this.color, next, this.hit, this.burst);
	}

	Power hit(final Hit next) {
		return new Power(this.damage, this.color, this.flying, this.hit == NOTHING ? next : this.hit.and(next), this.burst);
	}

	Power burst(final Burst next) {
		return new Power(this.damage, this.color, this.flying, this.hit, next);
	}

	Power scaled(final float factor) {
		return new Power(this.damage * factor, this.color, this.flying, this.hit, this.burst);
	}

	// ---------------------------------------------------------------- hits

	static void afflict(final Impact i, final LivingEntity victim, final Holder<MobEffect> effect, final double seconds, final int strength) {
		boolean player = victim instanceof Player;
		int ticks = (int)(seconds * 20.0 * (player ? PLAYER_DURATION : 1.0F));
		victim.addEffect(new MobEffectInstance(effect, ticks, player ? Math.min(2, strength) : strength), i.owner);
	}

	static Hit effect(final Holder<MobEffect> effect, final double seconds, final int strength) {
		return i -> afflict(i, i.victim, effect, seconds, strength);
	}

	static Hit fire(final double seconds) {
		return i -> i.victim.igniteForSeconds((float)(seconds * (i.victim instanceof Player ? PLAYER_DURATION : 1.0F)));
	}

	static Hit freeze(final double seconds) {
		return effect(MobEffects.SLOWNESS, seconds, 4).and(i -> {
			if (!(i.victim instanceof Player)) {
				i.victim.setTicksFrozen(i.victim.getTicksRequiredToFreeze() + (int)(seconds * 24.0));
			}
		});
	}

	/** Pushes along the flight path, and up. */
	static Hit knock(final double away, final double up) {
		return i -> push(i.victim, i.velocity.multiply(1.0, 0.0, 1.0).normalize().scale(away).add(0.0, up, 0.0));
	}

	static Hit hook(final double strength) {
		return i -> push(i.victim, i.owner.position().subtract(i.victim.position()).normalize().scale(strength).add(0.0, 0.3, 0.0));
	}

	private static void push(final LivingEntity victim, final Vec3 push) {
		if (!Telekinesis.isImmovable(victim)) {
			Combat.fling(victim, victim.getDeltaMovement().add(victim instanceof Player player ? push.scale(Fair.launch(player)) : push));
		}
	}

	/** A second, delayed-looking hit for part of the damage. */
	static Hit again(final double part) {
		return i -> Combat.strike(i.owner, i.victim, (float)(i.damage * part), Vec3.ZERO);
	}

	/** A chance of hitting much harder. */
	static Hit lucky(final double chance, final double part) {
		return i -> {
			if (i.owner.getRandom().nextDouble() < chance) {
				again(part).apply(i);
				Net.effect(i.level, Net.Effect.SPARK, i.pos, 2.4F, i.color);
				Gravity.sound(i.level, i.pos, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 1.2F);
			}
		};
	}

	/** Hits harder the longer the throw. */
	static Hit sniper(final double perBlock) {
		return i -> Combat.strike(i.owner, i.victim, (float)Math.min(10.0, i.owner.distanceTo(i.victim) * perBlock), Vec3.ZERO);
	}

	/** Weighs more against anything already hurt. */
	static Hit execute(final double part) {
		return i -> {
			if (i.victim.getHealth() < i.victim.getMaxHealth() * 0.4F) {
				again(part).apply(i);
			}
		};
	}

	static Hit heal(final double hearts) {
		return i -> i.owner.heal((float)hearts * 2.0F);
	}

	static Hit boost(final Holder<MobEffect> effect, final double seconds, final int strength) {
		return i -> i.owner.addEffect(new MobEffectInstance(effect, (int)(seconds * 20.0), strength));
	}

	/** Puts the victim somewhere else nearby. */
	static Hit blink(final double range) {
		return i -> {
			if (Telekinesis.isImmovable(i.victim)) {
				return;
			}

			for (int attempt = 0; attempt < 8; attempt++) {
				double x = i.victim.getX() + (i.owner.getRandom().nextDouble() - 0.5) * 2.0 * range;
				double z = i.victim.getZ() + (i.owner.getRandom().nextDouble() - 0.5) * 2.0 * range;
				if (i.victim.randomTeleport(x, i.victim.getY() + 2.0, z, true, BlockTags.ENDERMAN_DOES_NOT_TELEPORT_TO)) {
					Gravity.sound(i.level, i.victim.position(), SoundEvents.PLAYER_TELEPORT, 0.8F, 1.0F);
					return;
				}
			}
		};
	}

	/** Lightning that jumps on to others close by. */
	static Hit chain(final int jumps, final double part) {
		return i -> {
			Vec3 from = i.victim.getBoundingBox().getCenter();
			List<LivingEntity> targets = Combat.victims(i.owner, i.level, from, 7.0).stream()
				.filter(e -> e != i.victim)
				.sorted(Comparator.comparingDouble(e -> e.distanceToSqr(i.victim)))
				.limit(jumps)
				.toList();
			for (LivingEntity target : targets) {
				Vec3 to = target.getBoundingBox().getCenter();
				Net.effect(i.level, Net.Effect.PULSE, from, to.subtract(from), 0.0F, 0x9FE8FF);
				Combat.strike(i.owner, target, (float)(i.damage * part), Vec3.ZERO);
				from = to;
			}

			Gravity.sound(i.level, from, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
		};
	}

	static Hit wearPumpkin() {
		return i -> {
			if (i.victim instanceof Mob mob && i.missile instanceof GravityBlock block && block.mode() == GravityBlock.Mode.THROWN && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Blocks.CARVED_PUMPKIN));
				mob.setDropChance(EquipmentSlot.HEAD, 1.0F);
				block.discard();
			}
		};
	}

	// ---------------------------------------------------------------- bursts

	/** A ring that hurts and lifts everything around the landing. The missile survives. */
	static Burst quake(final double radius, final double part, final double lift) {
		return i -> {
			Combat.blast(i.owner, i.level, i.pos, radius, (float)(i.damage * part), lift, i.color);
			Gravity.sound(i.level, i.pos, Sounds.SLAM, 0.8F, 1.05F);
			return false;
		};
	}

	/** Breaks into splinters that hurt everyone close by. */
	static Burst shatter(final double radius, final double part) {
		return i -> {
			breakUp(i);
			Combat.blast(i.owner, i.level, i.pos, radius, (float)(i.damage * part), 0.15, i.color);
			return true;
		};
	}

	/** Breaks into a cloud that applies something to everyone close by. */
	static Burst cloud(final double radius, final Hit inside) {
		return i -> {
			breakUp(i);
			splash(i, radius, inside);
			return true;
		};
	}

	/** The same, but the missile survives. */
	static Burst wave(final double radius, final Hit inside) {
		return i -> {
			splash(i, radius, inside);
			return false;
		};
	}

	private static void splash(final Impact i, final double radius, final Hit inside) {
		for (LivingEntity victim : Combat.victims(i.owner, i.level, i.pos, radius)) {
			inside.apply(new Impact(i.level, i.owner, i.missile, i.pos, victim, i.damage, victim.position().subtract(i.pos), i.color));
		}

		Net.effect(i.level, Net.Effect.SHOCKWAVE, i.pos, (float)radius * 0.8F, i.color);
	}

	private static void breakUp(final Impact i) {
		if (i.missile instanceof GravityBlock block) {
			block.breakApart();
		} else {
			i.level.levelEvent(2001, i.missile.blockPosition(), Block.getId(Blocks.SLIME_BLOCK.defaultBlockState()));
		}
	}

	static Burst explode(final double size) {
		return i -> {
			boolean block = i.missile instanceof GravityBlock;
			if (block && !i.level.getGameRules().get(GameRules.TNT_EXPLODES)) {
				return false;
			}

			i.missile.discard();
			i.level.explode(
				i.missile, i.level.damageSources().explosion(i.missile, i.owner), new Blast(i.owner), i.pos, (float)size, false, block ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.MOB
			);
			return true;
		};
	}

	/** Explosions follow the same limits against players as everything else. */
	private static final class Blast extends ExplosionDamageCalculator {
		private static final float SELF_DAMAGE = 4.0F;
		private final ServerPlayer owner;

		private Blast(final ServerPlayer owner) {
			this.owner = owner;
		}

		@Override
		public boolean shouldDamageEntity(final Explosion explosion, final Entity entity) {
			return entity == this.owner || !(entity instanceof LivingEntity) || Combat.canHurt(this.owner, entity);
		}

		@Override
		public float getEntityDamageAmount(final Explosion explosion, final Entity entity, final float exposure) {
			float damage = super.getEntityDamageAmount(explosion, entity, exposure);
			return entity == this.owner ? Math.min(SELF_DAMAGE, damage) : entity instanceof Player player ? Fair.damage(player, damage) : damage;
		}
	}
}
