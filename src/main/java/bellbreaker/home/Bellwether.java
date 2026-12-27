package bellbreaker.home;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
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
	private int stampIn = 60, callIn = 40, leapIn = 160, knelt, air;
	private Vec3 from = Vec3.ZERO;

	/** The end of it, in ticks after the last blow: it goes down, breaks apart, what is left rises, and it is over. */
	public static final int FALL = 150, RISE = 196, TITLE = 236, END = 310;

	public Bellwether(EntityType<? extends Bellwether> type, Level level) {
		super(type, level);
		xpReward = 300;
	}

	@Override
	protected void registerGoals() {}

	@Override
	protected boolean hunting() {
		return true;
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
		if (act() != LEAP && getHealth() < getMaxHealth() * (1 - (knelt + 1) / 3f) && knelt < 2) {
			knelt++;
			act(TIRED, 130);
			cry(SoundEvents.RAVAGER_STUNNED, 4, 0.4f);
			return;
		}
		if (t == null && act() != LEAP) return;
		if (t == null) t = this;
		Vec3 way = flat(t);
		double d = Math.sqrt(distanceToSqr(t.getX(), getY(), t.getZ()));
		float want = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		if (act() != LEAP && t != this) setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(), want, 2.2f));
		yBodyRot = yHeadRot = getYRot();
		if (act() == CALM) {
			double speed = d > 6 ? 0.16 + Math.clamp((d - 16) * 0.008, 0, 0.12) : d < 3 ? -0.08 : 0;
			setDeltaMovement(way.x * speed, horizontalCollision && speed > 0 ? 0.42 : getDeltaMovement().y, way.z * speed); // over walls, if it must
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
			} else if (--leapIn <= 0 && (d > 15 || t.getY() - getY() > 4 && d < 10) && aim(l, t)) {
				act(CROUCH, 24);
				cry(SoundEvents.RAVAGER_ATTACK, 4, 0.35f);
			} else if (--stampIn <= 0 && d < 14) {
				mark = t.position();
				act(WINDUP, 26 - 3 * knelt);
				cry(SoundEvents.RAVAGER_ATTACK, 3, 0.5f);
			}
		} else if (act() == CROUCH) {
			setDeltaMovement(0, getDeltaMovement().y, 0);
			if (timer > 8 && timer % 4 == 0) aim(l, t);
			ring(l, LAND);
			if (timer <= 0) {
				from = position();
				air = 20 + (int) (from.distanceTo(mark) * 0.35);
				act(LEAP, air);
				setNoGravity(true);
				noPhysics = true;
				playSound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8f);
				for (int i = 0; i < 6; i++) kickUp(l, getX() + 3 * Math.cos(i), getY(), getZ() + 3 * Math.sin(i), 14, 0.8);
			}
		} else if (act() == LEAP) {
			float k = Math.clamp(1 - timer / (float) air, 0, 1);
			setDeltaMovement(Vec3.ZERO);
			setPos(from.lerp(mark, k).add(0, (6 + from.distanceTo(mark) * 0.18) * 4 * k * (1 - k), 0));
			ring(l, LAND);
			if (fresh) l.sendParticles(ParticleTypes.FLAME, true, true, getX(), getY() + 5, getZ(), 24, 1.6, 1.6, 1.6, 0.03);
			if (timer <= 0) land(l);
		} else if (act() == WINDUP) {
			setDeltaMovement(0, getDeltaMovement().y, 0);
			if (timer > 9) mark = mark.lerp(t.position(), 0.25); // it follows for a while, and then it is too late to change its mind
			ring(l, 3.4);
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

	private static final double LAND = 5;

	/** What is about to be hit. */
	private void ring(ServerLevel l, double r) {
		for (int i = 0; i < 4 * r; i++) {
			double a = i * Math.PI / (2 * r) + tickCount * 0.1;
			l.sendParticles(ParticleTypes.CRIT, mark.x + r * Math.cos(a), mark.y + 0.2, mark.z + r * Math.sin(a), 1, 0, 0, 0, 0);
		}
	}

	/** Somewhere right by them that it can come down on. No wall, river or hole keeps it away for good. */
	private boolean aim(ServerLevel l, LivingEntity t) {
		Vec3 to = t.position().subtract(position()).multiply(1, 0, 1);
		double far = to.length();
		if (far > 46) to = to.scale(46 / far); // the rest with the next one
		for (int i = 0; i < 24; i++) {
			double r = i * 0.35, a = i * 2.4;
			Vec3 at = Homecoming.floor(l, (int) Math.floor(getX() + to.x + r * Math.cos(a)), (int) t.getY() + 5, (int) Math.floor(getZ() + to.z + r * Math.sin(a)), 28, i < 14 ? Beasts.BELLWETHER : Beasts.SHELLBACK);
			if (at == null) continue;
			mark = at;
			return true;
		}
		leapIn = 40;
		return false;
	}

	/** Down out of the sky. */
	void arrive(Vec3 to, double side) {
		mark = to;
		from = to.add(46 * Math.cos(side), 74, 46 * Math.sin(side));
		air = 46;
		setPos(from);
		float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(side), -Math.sin(side)));
		setYRot(yaw);
		yBodyRot = yHeadRot = yaw;
		act(LEAP, air);
		setNoGravity(true);
		noPhysics = true;
		fresh = true;
	}

	private boolean fresh;

	private void land(ServerLevel l) {
		if (fresh) {
			fresh = false;
			cry(SoundEvents.RAVAGER_ROAR, 6, 0.4f);
			l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 4, 2, 0.5, 2, 0);
			for (int i = 0; i < 60; i++) l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mark.x, mark.y + 0.4, mark.z, 0, Math.cos(i * 0.105), 0.08, Math.sin(i * 0.105), 0.35);
		}
		setPos(mark);
		setNoGravity(false);
		noPhysics = false;
		act(ATTACK, 24);
		leapIn = 230 - 40 * knelt;
		stampIn = Math.max(stampIn, 50);
		playSound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5f);
		for (int i = 0; i < 40; i++) {
			double a = i * 0.157;
			kickUp(l, mark.x + LAND * Math.cos(a), mark.y, mark.z + LAND * Math.sin(a), 7, 0.5);
		}
		for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(mark, mark).inflate(9, 3, 9), e -> !(e instanceof Beast))) {
			Vec3 away = e.position().subtract(mark).multiply(1, 0, 1);
			double d = away.length();
			if (d > 9) continue;
			if (d < LAND) doHurtTarget(l, e); // further out it only knocks people over
			double k = d < LAND ? 0.9 : 0.5;
			away = d < 0.1 ? new Vec3(1, 0, 0) : away.normalize();
			e.push(away.x * k, 0.45, away.z * k);
			e.syncVelocity = true;
		}
	}

	// --- the end of it ---

	/** Long, and the same on every side: clients pose it, light it and film it by the same count. */
	@Override
	protected void tickDeath() {
		deathTime++;
		if (deathTime == 1) {
			setNoGravity(false);
			noPhysics = false;
		}
		if (!(level() instanceof ServerLevel l)) return;
		setDeltaMovement(0, getDeltaMovement().y, 0);
		int t = deathTime;
		if (t == 1) act(CALM, 0);
		if (t < FALL && t % 3 == 0) {
			l.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 6.5, getZ(), 1 + t / 40, 1.6, 0.8, 1.6, 0.06);
			kickUp(l, getX(), getY(), getZ(), 6, 2.6);
		}
		if (t == 62 || t == 86 || t == 110) for (int i = 0; i < 8; i++) kickUp(l, getX() + 5 * Math.cos(i), getY(), getZ() + 5 * Math.sin(i), 14, 0.7);
		if (t == FALL) {
			l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 2, getZ(), 6, 3, 1, 3, 0);
			ExperienceOrb.award(l, position().add(0, 2, 0), xpReward);
		}
		if (t >= END) remove(RemovalReason.KILLED);
	}

	/** How far out the blow of its fall has got. */
	public static double wave(float t) {
		return Math.max(0, t - FALL) * 1.5;
	}

	@Override
	public boolean shouldDropExperience() {
		return false; // not yet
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
