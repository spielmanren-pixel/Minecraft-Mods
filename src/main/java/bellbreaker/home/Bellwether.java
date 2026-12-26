package bellbreaker.home;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The big one, once more. It stamps where people stand, calls for help, and goes down on its knees each time a third of it is gone. */
public final class Bellwether extends Beast {
	/** Asks for company. Set by whoever runs the fight. */
	Runnable call = () -> {};
	private Vec3 mark = Vec3.ZERO;
	private int stampIn = 60, callIn = 40, knelt;

	public Bellwether(EntityType<? extends Bellwether> type, Level level) {
		super(type, level);
		xpReward = 300;
	}

	@Override
	protected void registerGoals() {
		targetSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<>(this, Player.class, false));
	}

	@Override
	protected void customServerAiStep(ServerLevel l) {
		super.customServerAiStep(l);
		timer--;
		LivingEntity t = getTarget();
		if (act() == TIRED) {
			if (timer <= 0) {
				act(CALM, 0);
				callIn = 10;
			}
			return;
		}
		if (getHealth() < getMaxHealth() * (1 - (knelt + 1) / 3f) && knelt < 2) {
			knelt++;
			act(TIRED, 130);
			cry(SoundEvents.RAVAGER_STUNNED, 4, 0.4f);
			return;
		}
		if (t == null) return;
		Vec3 way = flat(t);
		double d = Math.sqrt(distanceToSqr(t.getX(), getY(), t.getZ()));
		float want = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(), want, 2.2f));
		yBodyRot = yHeadRot = getYRot();
		if (act() == CALM) {
			double speed = d > 6 ? 0.16 : d < 3 ? -0.08 : 0;
			setDeltaMovement(way.x * speed, getDeltaMovement().y, way.z * speed);
			if (tickCount % 14 == 0 && speed != 0) {
				playSound(SoundEvents.RAVAGER_STEP, 2.5f, 0.5f);
				kickUp(l, getX(), getY(), getZ(), 20, 2.5);
			}
			clear(l);
			if (--callIn <= 0) {
				callIn = 460;
				stampIn = Math.max(stampIn, 40);
				cry(SoundEvents.RAVAGER_ROAR, 6, 0.45f);
				l.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 60, 3, 0.5, 3, 0.1);
				call.run();
			} else if (--stampIn <= 0 && d < 14) {
				mark = t.position();
				act(WINDUP, 26 - 3 * knelt);
				cry(SoundEvents.RAVAGER_ATTACK, 3, 0.5f);
			}
		} else if (act() == WINDUP) {
			setDeltaMovement(0, getDeltaMovement().y, 0);
			if (timer > 9) mark = mark.lerp(t.position(), 0.25); // it follows for a while, and then it is too late to change its mind
			for (int i = 0; i < 10; i++) {
				double a = i * 0.628 + tickCount * 0.1;
				l.sendParticles(ParticleTypes.CRIT, mark.x + 3.4 * Math.cos(a), mark.y + 0.2, mark.z + 3.4 * Math.sin(a), 1, 0, 0, 0, 0);
			}
			if (timer <= 0) {
				act(ATTACK, 14);
				stampIn = 62 - 14 * knelt;
				playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 0.6f);
				for (int i = 0; i < 24; i++) kickUp(l, mark.x + 3.4 * Math.cos(i * 0.262), mark.y, mark.z + 3.4 * Math.sin(i * 0.262), 6, 0.4);
				for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(mark, mark).inflate(3.6, 2, 3.6), e -> e != this)) {
					if (e.position().multiply(1, 0, 1).distanceTo(mark.multiply(1, 0, 1)) > 3.6 || !doHurtTarget(l, e)) continue;
					Vec3 away = e.position().subtract(mark).multiply(1, 0, 1).normalize();
					e.push(away.x * 0.6, 0.6, away.z * 0.6);
					e.syncVelocity = true;
				}
			}
		} else if (timer <= 0) act(CALM, 0);
	}

	/** Trees do not stop it. */
	private void clear(ServerLevel l) {
		if (tickCount % 5 != 0 || !l.getGameRules().get(GameRules.MOB_GRIEFING)) return;
		for (BlockPos p : BlockPos.betweenClosed(getBoundingBox().inflate(0.8, 0, 0.8))) {
			var s = l.getBlockState(p);
			if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) l.destroyBlock(p.immutable(), s.is(BlockTags.LOGS), this);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return super.hurtServer(level, source, act() == TIRED ? amount * 1.75f : amount);
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.RAVAGER_AMBIENT;
	}

	@Override
	public float getVoicePitch() {
		return 0.45f;
	}

	@Override
	protected float getSoundVolume() {
		return 3;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource s) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}
}
