package dev.gravity;

import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** What a thrown block does beyond hurting: every material is a different kind of ammunition. */
public enum Material {
	PLAIN(0xB58CFF),
	EXPLOSIVE(0xFF6A3D),
	BOUNCY(0x7CFF6B),
	FREEZING(0x8FE9FF),
	BURNING(0xFF9A2E),
	SPIKY(0x4FD35A),
	BLINDING(0xF2DC9B),
	SHATTERING(0xDFF6FF),
	SHOCKING(0xFFB37A),
	STICKY(0xFFB52E),
	SILLY(0xFFA136),
	HEAVY(0xC9D2E6);

	public final int color;

	Material(final int color) {
		this.color = color;
	}

	public static Material of(final BlockState state) {
		if (state.is(Blocks.TNT)) {
			return EXPLOSIVE;
		} else if (state.is(Blocks.SLIME_BLOCK)) {
			return BOUNCY;
		} else if (state.is(Blocks.HONEY_BLOCK)) {
			return STICKY;
		} else if (state.is(BlockTags.ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
			return FREEZING;
		} else if (state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.NETHERRACK) || state.is(Blocks.GLOWSTONE)) {
			return BURNING;
		} else if (state.is(Blocks.CACTUS)) {
			return SPIKY;
		} else if (state.is(Blocks.CARVED_PUMPKIN) || state.is(Blocks.PUMPKIN)) {
			return SILLY;
		} else if (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) {
			return BLINDING;
		} else if (state.is(BlockTags.IMPERMEABLE)) {
			return SHATTERING;
		} else if (state.is(BlockTags.COPPER)) {
			return SHOCKING;
		} else {
			return state.getBlock().defaultDestroyTime() >= 5.0F ? HEAVY : PLAIN;
		}
	}

	/** Extra effect on something hit directly. */
	void hit(final GravityBlock block, final ServerPlayer owner, final LivingEntity victim, final float damage) {
		switch (this) {
			case FREEZING -> {
				victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 4), owner);
				victim.setTicksFrozen(victim.getTicksRequiredToFreeze() + 120);
			}
			case BURNING -> victim.igniteForSeconds(6.0F);
			case SPIKY -> Combat.strike(owner, victim, damage * 0.5F, Vec3.ZERO);
			case STICKY -> {
				victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 9), owner);
				victim.setDeltaMovement(Vec3.ZERO);
			}
			case SHOCKING -> this.chain(owner, victim, damage * 0.6F);
			case SILLY -> {
				if (victim instanceof Mob mob && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
					mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Blocks.CARVED_PUMPKIN));
					mob.setDropChance(EquipmentSlot.HEAD, 1.0F);
					victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200), owner);
					Combat.trick(owner, "headshot", 10);
					block.discard();
				}
			}
			default -> {
			}
		}
	}

	/** The effect on impact with anything. Returns true if the block was used up. */
	boolean burst(final GravityBlock block, final ServerPlayer owner, final float power) {
		ServerLevel level = (ServerLevel)block.level();
		Vec3 pos = block.center();
		switch (this) {
			case EXPLOSIVE -> {
				if (!level.getGameRules().get(GameRules.TNT_EXPLODES)) {
					return false;
				}

				block.discard();
				level.explode(block, level.damageSources().explosion(block, owner), null, pos, 3.5F, false, Level.ExplosionInteraction.TNT);
				return true;
			}
			case SHATTERING -> {
				block.breakApart();
				Combat.blast(owner, level, pos, 3.0, power * 0.7F, 0.15, this.color);
				return true;
			}
			case BLINDING -> {
				for (LivingEntity victim : Combat.victims(owner, level, pos, 3.0)) {
					victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100), owner);
					victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), owner);
					if (victim instanceof Mob mob) {
						mob.setTarget(null);
					}
				}

				level.levelEvent(2001, block.blockPosition(), Block.getId(block.getBlockState()));
				return false;
			}
			case HEAVY -> {
				Combat.blast(owner, level, pos, 3.5, power * 0.5F, 0.55, this.color);
				Gravity.sound(level, pos, Sounds.SLAM, 0.8F, 1.05F);
				return false;
			}
			default -> {
				return false;
			}
		}
	}

	private void chain(final ServerPlayer owner, final LivingEntity first, final float damage) {
		ServerLevel level = owner.level();
		Vec3 from = first.getBoundingBox().getCenter();
		List<LivingEntity> targets = Combat.victims(owner, level, from, 7.0).stream()
			.filter(e -> e != first)
			.sorted(Comparator.comparingDouble(e -> e.distanceToSqr(first)))
			.limit(4)
			.toList();
		for (LivingEntity target : targets) {
			Vec3 to = target.getBoundingBox().getCenter();
			Net.effect(level, Net.Effect.PULSE, from, to.subtract(from), 0.0F, 0x9FE8FF);
			Combat.strike(owner, target, damage, Vec3.ZERO);
			from = to;
		}

		Gravity.sound(level, from, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.8F);
	}
}
