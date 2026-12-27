package bellbreaker.home;

import bellbreaker.Bellbreaker;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The creatures of the canyon as they are in the block world. What each is doing is shared with clients, which pose it from that. */
public abstract class Beast extends Monster {
	public static final int CALM = 0, WINDUP = 1, ATTACK = 2, TIRED = 3, BURIED = 4, CROUCH = 5, LEAP = 6;
	private static final EntityDataAccessor<Byte> ACT = SynchedEntityData.defineId(Beast.class, EntityDataSerializers.BYTE);

	/** When it began what it is doing now. */
	private int changed;
	protected int timer;
	/** Belongs to a fight at a bell: it does not wander off and does not vanish. */
	boolean summoned;

	protected Beast(EntityType<? extends Beast> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(ACT, (byte) 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> a) {
		if (ACT.equals(a)) changed = tickCount;
		super.onSyncedDataUpdated(a);
	}

	public int act() {
		return entityData.get(ACT);
	}

	public float since(float partial) {
		return tickCount - changed + partial;
	}

	protected void act(int what, int ticks) {
		entityData.set(ACT, (byte) what);
		timer = ticks;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
	}

	/** Has seen somebody, and will not let go again. */
	private boolean hunts;
	private Vec3 last = Vec3.ZERO;
	private int idle;

	protected boolean hunting() {
		return summoned || hunts;
	}

	/** Whom it is after: anybody in the fight, however far off. The ones that only wander about give up when their prey is gone. */
	private Player prey(ServerLevel l) {
		Player best = null;
		double least = summoned ? Double.MAX_VALUE : 160 * 160;
		for (Player p : l.players()) {
			if (!p.isAlive() || p.isSpectator() || p.isCreative()) continue;
			double d = distanceToSqr(p) * (summoned && !Homecoming.fights(p) ? 9 : 1);
			if (d < least) {
				least = d;
				best = p;
			}
		}
		return best;
	}

	private static final Identifier HASTE = Bellbreaker.id("haste");

	/** Nobody outruns them for long: the further behind they are, the faster they come. */
	protected double haste() {
		LivingEntity t = getTarget();
		return t == null ? 0 : Math.clamp((distanceTo(t) - 14) / 30, 0, 0.7);
	}

	/**
	 * Keeps the chase going over any distance. A path only ever reaches so far, so a long way is walked in pieces, and something that
	 * is stuck for good digs itself down and comes up again near whoever it is after.
	 */
	private void chase(ServerLevel l) {
		LivingEntity t = getTarget();
		var speed = getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(HASTE);
			if (haste() > 0.02) speed.addTransientModifier(new AttributeModifier(HASTE, haste(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		}
		if (t == null) return;
		double d = distanceTo(t);
		if (d > 26 && act() == CALM && getNavigation().isDone()) {
			Vec3 to = position().add(flat(t).scale(18));
			getNavigation().moveTo(to.x, l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) to.x, (int) to.z), to.z, 1.2);
		}
		if (!summoned || tickCount % 80 != 0) return;
		idle = d > 9 && position().distanceToSqr(last) < 9 && !hasLineOfSight(t) || isInWater() && d > 9 ? idle + 1 : 0;
		last = position();
		if (idle > 2 && act() == CALM) {
			idle = 0;
			Homecoming.dig(l, this, t);
		}
	}

	/** Those that came for a bell know where everybody is, trees or not. */
	@Override
	protected void customServerAiStep(ServerLevel l) {
		super.customServerAiStep(l);
		if (getTarget() instanceof Player) hunts = true;
		if (hunting() && (tickCount % 10 == 0 || getTarget() == null || !getTarget().isAlive()) && (act() == CALM || getTarget() == null)) setTarget(prey(l));
		if ((tickCount + getId()) % 10 == 0) chase(l);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return !summoned && getTarget() == null; // never in the middle of a chase
	}

	@Override
	public boolean shouldBeSaved() {
		return !summoned && super.shouldBeSaved(); // a fight that is left starts over from its bell
	}

	protected void cry(SoundEvent s, float volume, float pitch) {
		playSound(s, volume, pitch * (0.92f + 0.16f * random.nextFloat()));
	}

	/** Dirt or whatever else it stands on, thrown up. */
	protected void kickUp(ServerLevel level, double x, double y, double z, int count, double spread) {
		BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.4, z));
		if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.15, z, count, spread, 0.1, spread, 0.15);
	}

	protected Vec3 flat(LivingEntity to) {
		Vec3 d = new Vec3(to.getX() - getX(), 0, to.getZ() - getZ());
		return d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
	}

	/** An attack in steps, which keeps the creature from walking anywhere else meanwhile. */
	protected abstract class Move extends Goal {
		private int wait = 20;
		private final int pause;

		Move(int pause) {
			this.pause = pause;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		abstract boolean ready(LivingEntity target, double distance);

		abstract void begin(LivingEntity target);

		/** Once a tick. The attack ends when it goes back to CALM. */
		abstract void run(ServerLevel level, LivingEntity target);

		@Override
		public boolean canUse() {
			LivingEntity t = getTarget();
			return --wait <= 0 && t != null && t.isAlive() && ready(t, distanceTo(t));
		}

		@Override
		public boolean canContinueToUse() {
			return act() != CALM;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			getNavigation().stop();
			begin(getTarget());
		}

		@Override
		public void tick() {
			timer--;
			if (level() instanceof ServerLevel l) run(l, getTarget());
		}

		@Override
		public void stop() {
			wait = pause / 2 + random.nextInt(pause);
			if (act() != CALM) act(CALM, 0);
		}
	}

	/** Small, quick, and never alone. Walls do not stop it. */
	public static final class Crawler extends Beast {
		public Crawler(EntityType<? extends Crawler> type, Level level) {
			super(type, level);
			xpReward = 5;
		}

		@Override
		protected void registerGoals() {
			super.registerGoals();
			goalSelector.addGoal(3, new LeapAtTargetGoal(this, 0.42f));
			goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.15, true) {
				@Override
				protected boolean isTimeToAttack() { // every second and a half: they come in numbers
					return super.isTimeToAttack() && tickCount >= biteAt;
				}

				@Override
				protected void resetAttackCooldown() {
					super.resetAttackCooldown();
					biteAt = tickCount + 30;
				}
			});
		}

		private int biteAt;

		@Override
		protected PathNavigation createNavigation(Level level) {
			return new WallClimberNavigation(this, level);
		}

		@Override
		public boolean onClimbable() {
			return horizontalCollision && getTarget() != null;
		}

		@Override
		protected SoundEvent getAmbientSound() {
			return SoundEvents.SPIDER_AMBIENT;
		}

		@Override
		protected SoundEvent getHurtSound(DamageSource s) {
			return SoundEvents.SPIDER_HURT;
		}

		@Override
		protected SoundEvent getDeathSound() {
			return SoundEvents.SPIDER_DEATH;
		}

		@Override
		protected void playStepSound(BlockPos pos, BlockState state) {
			playSound(SoundEvents.SPIDER_STEP, 0.15f, 1.3f);
		}
	}

	/** Runs up, swells and goes off. It breaks no blocks, but it does hurt the others. */
	public static final class Burster extends Beast {
		public Burster(EntityType<? extends Burster> type, Level level) {
			super(type, level);
			xpReward = 5;
		}

		@Override
		protected void registerGoals() {
			super.registerGoals();
			goalSelector.addGoal(2, new Move(20) {
				@Override
				boolean ready(LivingEntity t, double d) {
					return d < 2.8;
				}

				@Override
				void begin(LivingEntity t) {
					act(WINDUP, 24);
					cry(SoundEvents.CREEPER_PRIMED, 1, 0.8f);
				}

				@Override
				void run(ServerLevel l, LivingEntity t) {
					if (t == null || distanceTo(t) > 6) act(CALM, 0);
					else if (timer <= 0) burst();
				}
			});
			goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.2, true));
		}

		private void burst() {
			dead = true;
			level().explode(this, getX(), getY() + 0.5, getZ(), 2.1f, Level.ExplosionInteraction.NONE);
			triggerOnDeathMobEffects((ServerLevel) level(), RemovalReason.KILLED);
			discard();
		}

		@Override
		public void die(DamageSource s) {
			super.die(s);
			if (!level().isClientSide() && !isRemoved()) level().explode(this, getX(), getY() + 0.5, getZ(), 1.5f, Level.ExplosionInteraction.NONE);
		}

		@Override
		protected SoundEvent getHurtSound(DamageSource s) {
			return SoundEvents.SLIME_HURT;
		}

		@Override
		protected SoundEvent getDeathSound() {
			return SoundEvents.SLIME_DEATH;
		}
	}

	/** Keeps away and throws stones. */
	public static final class Lobber extends Beast {
		public Lobber(EntityType<? extends Lobber> type, Level level) {
			super(type, level);
			xpReward = 8;
		}

		@Override
		protected void registerGoals() {
			super.registerGoals();
			goalSelector.addGoal(2, new Move(44) {
				@Override
				boolean ready(LivingEntity t, double d) {
					return d < 24 && hasLineOfSight(t);
				}

				@Override
				void begin(LivingEntity t) {
					act(WINDUP, 22);
					cry(SoundEvents.LLAMA_ANGRY, 1, 0.6f);
				}

				@Override
				void run(ServerLevel l, LivingEntity t) {
					if (t == null) {
						act(CALM, 0);
						return;
					}
					getLookControl().setLookAt(t, 30, 30);
					if (act() == WINDUP && timer <= 0) {
						Stone s = new Stone(l, Lobber.this);
						s.setPos(getX(), getY() + 2.5, getZ());
						// Timed to come down where they will be.
						double d = distanceTo(t), time = 9 + d * 0.75;
						Vec3 to = t.position().add(0, 0.6, 0).add(t.getDeltaMovement().multiply(time * 0.6, 0, time * 0.6)).subtract(s.position());
						s.setDeltaMovement(to.x / time, to.y / time + 0.5 * 0.05 * time, to.z / time);
						l.addFreshEntity(s);
						cry(SoundEvents.LLAMA_SPIT, 1.2f, 0.7f);
						act(ATTACK, 10);
					} else if (act() == ATTACK && timer <= 0) act(CALM, 0);
				}
			});
			goalSelector.addGoal(3, new Goal() {
				{
					setFlags(EnumSet.of(Flag.MOVE));
				}

				@Override
				public boolean canUse() {
					return getTarget() != null && (distanceTo(getTarget()) < 7 || distanceTo(getTarget()) > 18);
				}

				@Override
				public void tick() {
					LivingEntity t = getTarget();
					if (t == null || !getNavigation().isDone() && tickCount % 20 != 0) return;
					if (distanceTo(t) > 18) getNavigation().moveTo(t, 1);
					else {
						Vec3 away = position().subtract(flat(t).scale(9));
						getNavigation().moveTo(away.x, away.y, away.z, 1.15);
					}
				}
			});
		}

		@Override
		protected SoundEvent getAmbientSound() {
			return SoundEvents.LLAMA_AMBIENT;
		}

		@Override
		public float getVoicePitch() {
			return 0.55f + 0.1f * random.nextFloat();
		}

		@Override
		protected SoundEvent getHurtSound(DamageSource s) {
			return SoundEvents.LLAMA_HURT;
		}

		@Override
		protected SoundEvent getDeathSound() {
			return SoundEvents.LLAMA_DEATH;
		}
	}

	/** Armoured in front. After a charge, and above all after running into something, it stands there with its shell open. */
	public static class Shellback extends Beast {
		private final float force;

		public Shellback(EntityType<? extends Shellback> type, Level level) {
			this(type, level, 1, 14);
		}

		protected Shellback(EntityType<? extends Shellback> type, Level level, float force, int xp) {
			super(type, level);
			this.force = force;
			xpReward = xp;
		}

		@Override
		protected void registerGoals() {
			super.registerGoals();
			goalSelector.addGoal(2, new Move(70) {
				private Vec3 way = Vec3.ZERO;
				private boolean struck;

				@Override
				boolean ready(LivingEntity t, double d) {
					return d > 3 && d < 16 && onGround() && hasLineOfSight(t);
				}

				@Override
				void begin(LivingEntity t) {
					struck = false;
					act(WINDUP, 22);
					cry(SoundEvents.RAVAGER_ROAR, 0.8f, force > 1 ? 0.75f : 1.3f);
				}

				@Override
				void run(ServerLevel l, LivingEntity t) {
					if (act() == WINDUP) {
						if (t != null) {
							way = flat(t);
							getLookControl().setLookAt(t, 40, 40);
							turnTo(way);
						}
						kickUp(l, getX(), getY(), getZ(), 3, 0.4);
						if (timer <= 0) act(ATTACK, 24);
					} else if (act() == ATTACK) {
						turnTo(way);
						double speed = 0.62 + 0.06 * force;
						setDeltaMovement(way.x * speed, getDeltaMovement().y, way.z * speed);
						kickUp(l, getX(), getY(), getZ(), 4, 0.5);
						if (!struck) for (Player p : l.getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.5))) {
							if (doHurtTarget(l, p)) {
								p.push(way.x * 0.7 * force, 0.35, way.z * 0.7 * force);
								p.syncVelocity = true;
								struck = true;
							}
						}
						if (horizontalCollision && timer < 21) {
							act(TIRED, 80);
							cry(SoundEvents.ANVIL_LAND, 0.5f, 0.6f);
							kickUp(l, getX() + way.x, getY() + 1, getZ() + way.z, 30, 0.6);
						} else if (timer <= 0) act(TIRED, 35);
					} else if (timer <= 0) act(CALM, 0);
				}
			});
			goalSelector.addGoal(4, new MeleeAttackGoal(this, 1, true));
		}

		private void turnTo(Vec3 d) {
			float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
			setYRot(yaw);
			yBodyRot = yHeadRot = yaw;
		}

		@Override
		public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
			Vec3 from = source.getSourcePosition();
			if (act() != TIRED && from != null && !source.is(DamageTypes.GENERIC_KILL) && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
				Vec3 d = new Vec3(from.x - getX(), 0, from.z - getZ()).normalize(), look = Vec3.directionFromRotation(0, yBodyRot);
				if (d.dot(look) > 0.35) {
					cry(SoundEvents.SHIELD_BLOCK.value(), 1, 0.7f);
					if (source.getEntity() instanceof LivingEntity e) setTarget(e);
					return false;
				}
			}
			return super.hurtServer(level, source, amount);
		}

		@Override
		protected SoundEvent getAmbientSound() {
			return SoundEvents.RAVAGER_AMBIENT;
		}

		@Override
		public float getVoicePitch() {
			return force > 1 ? 0.8f : 1.35f;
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

	/** The same, twice the size. */
	public static final class Bull extends Shellback {
		public Bull(EntityType<? extends Bull> type, Level level) {
			super(type, level, 2, 40);
		}
	}

	/** Circles overhead and dives. One that misses lies on the ground for a moment. */
	public static final class Kite extends Beast {
		private double round;

		public Kite(EntityType<? extends Kite> type, Level level) {
			super(type, level);
			xpReward = 6;
			setNoGravity(true);
			round = random.nextDouble() * 6.28;
			timer = 60;
		}

		@Override
		protected void registerGoals() {
			targetSelector.addGoal(1, new HurtByTargetGoal(this));
			targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
		}

		@Override
		protected void customServerAiStep(ServerLevel l) {
			super.customServerAiStep(l);
			LivingEntity t = getTarget();
			timer--;
			round += 0.045;
			setNoGravity(act() != TIRED);
			Vec3 v = getDeltaMovement();
			switch (act()) {
				case CALM -> {
					Vec3 about = t != null ? t.position() : position();
					Vec3 to = t != null ? about.add(9 * Math.cos(round), 7 + Math.sin(round * 2.3), 9 * Math.sin(round)) : about.add(4 * Math.cos(round), Math.sin(round * 3), 4 * Math.sin(round));
					Vec3 d = to.subtract(position());
					v = v.lerp(d.length() < 0.1 ? Vec3.ZERO : d.normalize().scale(Math.min(0.5 + 0.5 * haste(), d.length() * 0.12)), 0.12);
					if (horizontalCollision) v = v.add(0, 0.08, 0);
					if (t != null && timer <= 0 && hasLineOfSight(t) && distanceTo(t) < 20) {
						act(WINDUP, 14);
						cry(SoundEvents.PHANTOM_SWOOP, 1.4f, 1.2f);
					}
				}
				case WINDUP -> {
					v = v.scale(0.8).add(0, 0.02, 0);
					if (timer <= 0 && t != null) {
						Vec3 to = t.position().add(0, 0.9, 0).add(t.getDeltaMovement().multiply(5, 0, 5)).subtract(position());
						v = to.normalize().scale(0.95);
						act(ATTACK, 28);
					} else if (t == null) act(CALM, 40);
				}
				case ATTACK -> {
					for (Player p : l.getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.35))) {
						if (doHurtTarget(l, p)) {
							v = new Vec3(v.x * 0.4, 0.5, v.z * 0.4);
							act(CALM, 60 + random.nextInt(40));
						}
					}
					if (act() == ATTACK && (onGround() || horizontalCollision || verticalCollision)) {
						act(TIRED, 45);
						kickUp(l, getX(), getY(), getZ(), 14, 0.3);
						v = Vec3.ZERO;
					} else if (timer <= 0) act(CALM, 50);
				}
				default -> {
					if (timer <= 0) {
						act(CALM, 50 + random.nextInt(40));
						v = new Vec3(0, 0.45, 0);
					}
				}
			}
			setDeltaMovement(v);
			if (v.horizontalDistanceSqr() > 0.003) {
				setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
				yBodyRot = yHeadRot = getYRot();
				setXRot((float) Math.toDegrees(-Math.atan2(v.y, v.horizontalDistance())));
			}
		}

		@Override
		public void travel(Vec3 input) {
			if (!isNoGravity()) super.travel(input);
			else if (isEffectiveAi() || level().isClientSide()) move(MoverType.SELF, getDeltaMovement());
		}

		@Override
		public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
			return false;
		}

		@Override
		protected SoundEvent getAmbientSound() {
			return SoundEvents.PHANTOM_AMBIENT;
		}

		@Override
		protected SoundEvent getHurtSound(DamageSource s) {
			return SoundEvents.PHANTOM_HURT;
		}

		@Override
		protected SoundEvent getDeathSound() {
			return SoundEvents.PHANTOM_DEATH;
		}
	}

	/** Comes along under the ground and out of it. While it is down there only the moving earth gives it away. */
	public static final class Delver extends Beast {
		public Delver(EntityType<? extends Delver> type, Level level) {
			super(type, level);
			xpReward = 10;
		}

		@Override
		protected void registerGoals() {
			super.registerGoals();
			goalSelector.addGoal(2, new Move(80) {
				@Override
				boolean ready(LivingEntity t, double d) {
					return d > 2.5 && d < 30 && onGround();
				}

				@Override
				void begin(LivingEntity t) {
					act(BURIED, 140);
					cry(Beasts.DIRT, 1.5f, 0.6f);
				}

				@Override
				void run(ServerLevel l, LivingEntity t) {
					if (act() == BURIED) {
						kickUp(l, getX(), getY(), getZ(), 5, 0.35);
						if (tickCount % 7 == 0) playSound(Beasts.GRAVEL, 0.9f, 0.6f);
						if (t != null && tickCount % 5 == 0) getNavigation().moveTo(t, 1.7);
						if (t == null || timer <= 0) act(TIRED, 20);
						else if (distanceToSqr(t) < 2.2) {
							getNavigation().stop();
							act(WINDUP, 13);
						}
					} else if (act() == WINDUP) {
						setDeltaMovement(0, getDeltaMovement().y, 0);
						kickUp(l, getX(), getY(), getZ(), 16, 0.6);
						if (timer <= 0) {
							act(ATTACK, 8);
							cry(Beasts.DIRT, 2, 0.5f);
							kickUp(l, getX(), getY(), getZ(), 60, 0.7);
							for (Player p : l.getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.7, 0.8, 0.7))) {
								if (doHurtTarget(l, p)) {
									p.push(0, 0.55, 0);
									p.syncVelocity = true;
								}
							}
						}
					} else if (act() == ATTACK && timer <= 0) act(TIRED, 55);
					else if (timer <= 0) act(CALM, 0);
				}
			});
			goalSelector.addGoal(4, new MeleeAttackGoal(this, 1, true));
		}

		private boolean under() {
			return act() == BURIED || act() == WINDUP;
		}

		@Override
		public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
			return (!under() || source.is(DamageTypes.GENERIC_KILL)) && super.hurtServer(level, source, amount);
		}

		@Override
		public boolean isPickable() {
			return !under() && super.isPickable();
		}

		@Override
		public boolean isPushable() {
			return !under() && super.isPushable();
		}

		@Override
		protected SoundEvent getHurtSound(DamageSource s) {
			return SoundEvents.SILVERFISH_HURT;
		}

		@Override
		protected SoundEvent getDeathSound() {
			return SoundEvents.SILVERFISH_DEATH;
		}

		@Override
		public float getVoicePitch() {
			return 0.6f;
		}
	}
}
