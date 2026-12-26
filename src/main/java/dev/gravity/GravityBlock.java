package dev.gravity;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A block that has been ripped out of the world: held, ridden, thrown, or caught in a singularity. */
public class GravityBlock extends Entity {
	public static final double GRAVITY = 0.045;
	/** A throw this much faster than another one wins when they meet. */
	private static final double CLASH_LEAD = 1.15;
	private static final int MAX_FLIGHT_TICKS = 300;
	private static final int UNCONTROLLED_TICKS = 5;
	private static final int MAX_BOUNCES = 7;
	private static final int MAX_HEAT = 4;
	private static final int RETURN_TICKS = 14;
	private static final double HOMING = 0.22;
	/** Against players it only helps a good shot along. A sidestep still beats it. */
	private static final double PLAYER_HOMING = 0.06;
	private static final double LONG_SHOT = 24.0;
	private static final EntityDataAccessor<BlockState> STATE = SynchedEntityData.defineId(GravityBlock.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(GravityBlock.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(GravityBlock.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> SLOT = SynchedEntityData.defineId(GravityBlock.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> HEAT = SynchedEntityData.defineId(GravityBlock.class, EntityDataSerializers.INT);

	public enum Mode {
		THROWN, HELD, BOARD, DEBRIS
	}

	private @Nullable ServerPlayer owner;
	private @Nullable UUID lastThrower;
	private final Set<Entity> alreadyHit = new HashSet<>();
	private Vec3 thrownFrom = Vec3.ZERO;
	private int flightTicks;
	private int bounces;
	private int lastControlled;
	private boolean crashed;
	private @Nullable Entity prey;
	private boolean returning;

	/** Whatever the client's renderer wants to remember about this block between frames. */
	public @Nullable Object visual;

	public GravityBlock(final EntityType<? extends GravityBlock> type, final Level level) {
		super(type, level);
	}

	/** Rips a block out of the world. Check {@link #canLift} first. */
	public static GravityBlock lift(final ServerLevel level, final BlockPos pos, final BlockState state) {
		return lift(level, pos, state, true);
	}

	static GravityBlock lift(final ServerLevel level, final BlockPos pos, final BlockState state, final boolean loudly) {
		GravityBlock block = new GravityBlock(Gravity.BLOCK, level);
		block.entityData.set(STATE, state.trySetValue(BlockStateProperties.WATERLOGGED, false));
		block.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		if (loudly) {
			crumble(level, pos, state);
		}

		level.setBlockAndUpdate(pos, state.getFluidState().createLegacyBlock());
		level.addFreshEntity(block);
		return block;
	}

	/** The usual breaking sound with a handful of crumbs. The game's own effect is 64 of them, for every single block. */
	private static void crumble(final ServerLevel level, final BlockPos pos, final BlockState state) {
		BlockSoundSet sounds = state.getSounds(level);
		sounds.breakSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, (sounds.volume() + 1.0F) / 2.0F, sounds.pitch() * 0.8F));
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 14, 0.25, 0.25, 0.25, 0.05);
	}

	public static boolean canLift(final ServerPlayer player, final BlockPos pos, final BlockState state, final float strength) {
		ServerLevel level = player.level();
		float hardness = state.getDestroySpeed(level, pos);
		return !state.isAir()
			&& state.getFluidState().isEmpty() | state.hasProperty(BlockStateProperties.WATERLOGGED)
			&& hardness >= 0.0F
			&& hardness <= strength
			&& !state.hasBlockEntity()
			&& !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
			&& !state.hasProperty(BlockStateProperties.BED_PART)
			&& !state.hasProperty(BlockStateProperties.EXTENDED)
			&& mayBreak(player, pos, state);
	}

	/** Whether the player is allowed to change this spot at all. */
	static boolean mayBreak(final ServerPlayer player, final BlockPos pos, final BlockState state) {
		ServerLevel level = player.level();
		return player.mayBuild()
			&& player.mayInteract(level, pos)
			&& !player.blockActionRestricted(level, pos, player.gameMode())
			// Ask other mods too, so land-claim protection is respected.
			&& net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, null);
	}

	@Override
	protected void defineSynchedData(final SynchedEntityData.Builder data) {
		data.define(STATE, Blocks.STONE.defaultBlockState());
		data.define(MODE, Mode.THROWN.ordinal());
		data.define(HOLDER, -1);
		data.define(SLOT, 0);
		data.define(HEAT, 0);
	}

	public BlockState getBlockState() {
		return this.entityData.get(STATE);
	}

	public Mode mode() {
		return Mode.values()[this.entityData.get(MODE)];
	}

	@Nullable ServerPlayer getOwner() {
		return this.owner;
	}

	/** The entity id of the player holding or riding this, or -1. */
	public int holderId() {
		return this.entityData.get(HOLDER);
	}

	public Stance stance() {
		return Stance.byId(this.entityData.get(SLOT) >> 8);
	}

	public int slotIndex() {
		return this.entityData.get(SLOT) & 15;
	}

	public int slotCount() {
		return Math.max(1, this.entityData.get(SLOT) >> 4 & 15);
	}

	/** How many times this has been passed on without touching the ground. */
	public int heat() {
		return this.entityData.get(HEAT);
	}

	public Power power() {
		return BlockPowers.of(this.getBlockState());
	}

	public Vec3 center() {
		return this.position().add(0.0, this.getBbHeight() / 2.0, 0.0);
	}

	public void setCenter(final Vec3 center) {
		this.setPos(center.x, center.y - this.getBbHeight() / 2.0, center.z);
	}

	/** Puts the block under someone's control. They must call this or {@link #control} every tick to keep it. */
	void take(final ServerPlayer holder, final Mode mode) {
		if (this.mode() == Mode.THROWN && this.lastThrower != null && !this.lastThrower.equals(holder.getUUID())) {
			this.heatUp(holder);
		}

		this.owner = holder;
		this.entityData.set(HOLDER, holder.getId());
		this.entityData.set(MODE, mode.ordinal());
		this.setDeltaMovement(Vec3.ZERO);
		this.alreadyHit.clear();
		this.control();
	}

	private void heatUp(final ServerPlayer holder) {
		int heat = Math.min(MAX_HEAT, this.heat() + 1);
		this.entityData.set(HEAT, heat);
		Combat.trick(holder, "volley", 5 * heat);
		Gravity.grant(holder, "volley");
		Gravity.sound(this.level(), this.position(), SoundEvents.NOTE_BLOCK_BELL, 1.0F, 0.7F + heat * 0.25F);
	}

	void cool() {
		this.entityData.set(HEAT, 0);
	}

	void control() {
		this.lastControlled = this.tickCount;
		this.resetFallDistance();
	}

	void setSlot(final Stance stance, final int index, final int count) {
		this.entityData.set(SLOT, stance.ordinal() << 8 | count << 4 | index);
	}

	void capture(final @Nullable ServerPlayer owner) {
		this.owner = owner;
		this.entityData.set(HOLDER, -1);
		this.entityData.set(MODE, Mode.DEBRIS.ordinal());
		this.setDeltaMovement(Vec3.ZERO);
		this.control();
	}

	/** Lets go with the given velocity. */
	public void launch(final @Nullable ServerPlayer thrower, final Vec3 velocity) {
		if (this.mode() == Mode.THROWN && thrower != null && this.lastThrower != null && !this.lastThrower.equals(thrower.getUUID())) {
			this.heatUp(thrower);
		}

		this.owner = thrower;
		this.lastThrower = thrower == null ? null : thrower.getUUID();
		this.entityData.set(MODE, Mode.THROWN.ordinal());
		this.entityData.set(HOLDER, -1);
		this.alreadyHit.clear();
		this.prey = null;
		this.returning = false;
		this.crashed = false;
		this.flightTicks = 0;
		this.bounces = 0;
		this.thrownFrom = this.position();
		this.ejectPassengers();
		Combat.fling(this, velocity);
	}

	/** Bends the flight towards something, enough to follow a dodge but not to turn around. */
	void seek(final @Nullable Entity target) {
		this.prey = target;
	}

	private Vec3 steer(final Vec3 velocity) {
		if (this.flightTicks == RETURN_TICKS && this.power().flying() == Power.Flying.BOOMERANG && !this.crashed) {
			this.returning = velocity.lengthSqr() > 0.5;
		}

		if (this.returning && this.owner != null && this.owner.isAlive() && this.flightTicks < MAX_FLIGHT_TICKS / 3) {
			Vec3 home = this.owner.getEyePosition().add(0.0, -0.4, 0.0).subtract(this.center());
			return velocity.lerp(home.normalize().scale(1.7), 0.35);
		}

		if (this.prey == null) {
			return velocity.add(0.0, -GRAVITY, 0.0);
		}

		Vec3 to = this.prey.getBoundingBox().getCenter().subtract(this.center());
		if (!this.prey.isAlive() || this.alreadyHit.contains(this.prey) || this.bounces > 0 || this.crashed || to.dot(velocity) <= 0.0) {
			this.prey = null;
			return velocity.add(0.0, -GRAVITY, 0.0);
		}

		return velocity.normalize().lerp(to.normalize(), this.prey instanceof Player ? PLAYER_HOMING : HOMING).normalize().scale(velocity.length());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) {
			return;
		}

		if (this.mode() == Mode.THROWN) {
			this.fly(level);
		} else if (this.tickCount - this.lastControlled > UNCONTROLLED_TICKS) {
			// Whoever had this is gone.
			this.launch(null, Vec3.ZERO);
		}
	}

	private void fly(final ServerLevel level) {
		if (++this.flightTicks > MAX_FLIGHT_TICKS) {
			this.dropAsItem(level);
			return;
		}

		if (this.owner != null && (this.owner.isRemoved() || this.owner.level() != level)) {
			this.owner = null;
		}

		Vec3 velocity = this.steer(this.getDeltaMovement());
		this.setDeltaMovement(velocity);
		AABB before = this.getBoundingBox();
		Vec3 from = this.position();
		this.move(MoverType.SELF, velocity);
		this.needsSync = true;
		if (this.owner != null && velocity.lengthSqr() > 0.16 && this.hitEntities(level, before.expandTowards(this.position().subtract(from)), velocity)) {
			return;
		}

		if (this.owner != null && this.returning && this.center().distanceTo(this.owner.getEyePosition()) < 2.2 && Telekinesis.of(this.owner).reclaim(this.owner, this)) {
			return;
		}

		if (this.clash(level, velocity)) {
			return;
		}

		if (this.horizontalCollision || this.verticalCollision) {
			this.returning = false;
			this.crash(level, velocity);
		}
	}

	Power.Impact impact(final ServerLevel level, final ServerPlayer thrower, final @Nullable LivingEntity victim, final float damage, final Vec3 velocity) {
		return new Power.Impact(level, thrower, this, this.center(), victim, damage, velocity, this.power().color());
	}

	private float damage(final double speed) {
		float level = this.owner == null ? 1.0F : Mastery.power(Mastery.level(this.owner));
		return this.power().damage() * (float)Math.min(1.6, speed / 1.6) * (1.0F + 0.5F * this.heat()) * level;
	}

	/** Returns true if the block did not survive. */
	private boolean hitEntities(final ServerLevel level, final AABB path, final Vec3 velocity) {
		List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, path.inflate(0.3), e -> !this.alreadyHit.contains(e) && Combat.canHurt(this.owner, e));
		victims.sort(Comparator.comparingDouble(e -> e.distanceToSqr(this.thrownFrom)));
		ServerPlayer thrower = this.owner;
		Power power = this.power();
		float damage = this.damage(velocity.length());
		for (LivingEntity victim : victims) {
			this.alreadyHit.add(victim);
			boolean airborne = !victim.onGround() && !victim.isInWater() && level.noCollision(victim, victim.getBoundingBox().move(0.0, -1.5, 0.0));
			Combat.strike(thrower, victim, damage, velocity.normalize().scale(0.45).add(0.0, 0.28, 0.0));
			Mastery.discover(thrower, this.getBlockState());
			Vec3 at = victim.getBoundingBox().getCenter();
			Net.effect(level, Net.Effect.SPARK, at, 1.0F + damage * 0.04F, power.color());
			Gravity.sound(level, at, Sounds.HIT, 0.9F, 0.94F + this.random.nextFloat() * 0.12F + Telekinesis.of(thrower).style().rank() * 0.05F);
			Gravity.grant(thrower, "throw");
			if (this.thrownFrom.distanceTo(victim.position()) > LONG_SHOT) {
				Combat.trick(thrower, "long_shot", 10);
			}

			if (airborne) {
				Combat.trick(thrower, "airmail", 8);
			}

			if (this.alreadyHit.size() == 3) {
				Combat.trick(thrower, "bowling", 15);
				Gravity.grant(thrower, "bowling");
			}

			power.hit().apply(this.impact(level, thrower, victim, damage, velocity));
			if (this.isRemoved()) {
				return true;
			}
		}

		if (victims.isEmpty()) {
			return false;
		}

		if (power.flying() == Power.Flying.BOUNCY) {
			this.ricochet(level, velocity.scale(-0.8));
			return false;
		}

		if (power.flying() == Power.Flying.PIERCING) {
			return false;
		}

		this.returning = power.flying() == Power.Flying.BOOMERANG;
		this.setDeltaMovement(velocity.scale(0.62));
		return power.burst().apply(this.impact(level, thrower, null, damage, velocity));
	}

	private void crash(final ServerLevel level, final Vec3 velocity) {
		double speed = velocity.length();
		Vec3 left = this.getDeltaMovement();
		if (this.power().flying() == Power.Flying.BOUNCY && speed > 0.4 && this.bounces < MAX_BOUNCES) {
			this.ricochet(level, new Vec3(
				Math.abs(left.x) < 1.0E-6 ? -velocity.x : velocity.x, this.verticalCollision ? -velocity.y : velocity.y, Math.abs(left.z) < 1.0E-6 ? -velocity.z : velocity.z
			).scale(0.86));
			return;
		}

		if (!this.crashed && speed > 0.7) {
			this.crashed = true;
			Vec3 at = this.center();
			if (this.owner != null && this.power().burst().apply(this.impact(level, this.owner, null, this.damage(speed), velocity))) {
				return;
			}

			Net.effect(level, Net.Effect.SPARK, at, 1.4F, this.power().color());
			crumble(level, this.blockPosition(), this.getBlockState());
			Gravity.sound(level, at, SoundEvents.MACE_SMASH_GROUND, 0.7F, 0.8F);
		}

		if (this.onGround()) {
			this.settle(level);
		} else {
			this.setDeltaMovement(new Vec3(-velocity.x * 0.12, Math.min(0.1, velocity.y * 0.4), -velocity.z * 0.12));
		}
	}

	/** Two throws from different people meet in the air. The faster one goes on through, and close ones knock each other out of it. */
	private boolean clash(final ServerLevel level, final Vec3 velocity) {
		if (this.owner == null || velocity.lengthSqr() < 0.5) {
			return false;
		}

		for (GravityBlock other : level.getEntitiesOfClass(GravityBlock.class, this.getBoundingBox().inflate(0.4).expandTowards(velocity.reverse()), b -> b != this && b.mode() == Mode.THROWN)) {
			if (other.owner != null && other.owner != this.owner && other.getDeltaMovement().dot(velocity) < 0.0) {
				Vec3 at = this.center().lerp(other.center(), 0.5);
				Net.effect(level, Net.Effect.SPARK, at, 2.6F, 0xFFFFFF);
				Gravity.sound(level, at, Sounds.HIT, 1.2F, 1.4F);
				Combat.trick(this.owner, "clash", 8);
				Combat.trick(other.owner, "clash", 8);
				double mine = velocity.length();
				double theirs = other.getDeltaMovement().length();
				if (mine * CLASH_LEAD <= theirs) {
					this.launch(null, velocity.scale(-0.25).add(0.0, 0.4, 0.0));
					return true;
				}

				other.launch(null, velocity.scale(0.25).add(0.0, 0.4, 0.0));
				if (mine >= theirs * CLASH_LEAD) {
					return false;
				}

				this.launch(null, velocity.scale(-0.25).add(0.0, 0.4, 0.0));
				return true;
			}
		}

		return false;
	}

	/** Slime does not stop. It looks for someone else to visit. */
	private void ricochet(final ServerLevel level, final Vec3 bounce) {
		Vec3 next = bounce;
		if (++this.bounces <= MAX_BOUNCES && this.owner != null) {
			Vec3 center = this.center();
			LivingEntity target = level.getEntitiesOfClass(
					LivingEntity.class, this.getBoundingBox().inflate(14.0), e -> e instanceof Enemy && !this.alreadyHit.contains(e) && Combat.canHurt(this.owner, e)
				)
				.stream()
				.filter(this::canSee)
				.min(Comparator.comparingDouble(this::distanceToSqr))
				.orElse(null);
			if (target != null) {
				next = Telekinesis.lob(center, target.getBoundingBox().getCenter(), 1.7);
			}
		}

		this.setDeltaMovement(next);
		this.getBlockState().getSounds(level).placeSound().ifPresent(sound -> Gravity.sound(level, this.position(), sound.value(), 1.0F, 0.8F + this.bounces * 0.1F));
	}

	private boolean canSee(final Entity target) {
		return this.level().clip(new net.minecraft.world.level.ClipContext(
			this.center(), target.getBoundingBox().getCenter(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this
		)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
	}

	/** Becomes a real block again, or an item if there is no room for one. */
	private void settle(final ServerLevel level) {
		BlockState state = this.getBlockState();
		BlockPos base = BlockPos.containing(this.getX(), this.getY() + 0.3, this.getZ());
		for (BlockPos pos : List.of(base, base.above())) {
			boolean allowed = this.owner == null || this.owner.mayBuild() && this.owner.mayInteract(level, pos);
			if (allowed
				&& level.getBlockState(pos).canBeReplaced()
				&& !isTaken(level, pos)
				&& state.canSurvive(level, pos)
				&& level.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())) {
				this.discard();
				level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(state, level, pos));
				state.getSounds(level).placeSound().ifPresent(sound -> Gravity.sound(level, this.position(), sound.value(), 1.0F, 0.8F));
				return;
			}
		}

		this.dropAsItem(level);
	}

	/** Whether somebody is there, or about to be: their own game is always a little ahead, and would find them stuck in the block. */
	private static boolean isTaken(final ServerLevel level, final BlockPos pos) {
		AABB space = new AABB(pos);
		return level.players().stream().anyMatch(player -> !player.isSpectator() && player.getBoundingBox().expandTowards(player.getKnownMovement().scale(4.0)).inflate(0.4, 0.2, 0.4).intersects(space));
	}

	private void dropAsItem(final ServerLevel level) {
		this.discard();
		Block.popResource(level, this.blockPosition(), new ItemStack(this.getBlockState().getBlock()));
	}

	void breakApart() {
		if (this.level() instanceof ServerLevel level) {
			crumble(level, this.blockPosition(), this.getBlockState());
		}

		this.discard();
	}

	@Override
	public InteractionResult interact(final Player player, final InteractionHand hand, final Vec3 location) {
		if (this.mode() != Mode.BOARD || player.isShiftKeyDown()) {
			return InteractionResult.PASS;
		}

		if (!this.level().isClientSide() && player.startRiding(this) && this.getFirstPassenger() instanceof ServerPlayer surfer && surfer != player) {
			Gravity.grant(surfer, "tandem");
			Gravity.grant((ServerPlayer)player, "tandem");
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	protected boolean canAddPassenger(final Entity passenger) {
		return this.mode() == Mode.BOARD && this.getPassengers().size() < 3;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(final Entity passenger, final EntityDimensions dimensions, final float scale) {
		// Riders stand rather than sit, so undo the offset that lowers a seated player into a seat.
		int seat = Math.max(0, this.getPassengers().indexOf(passenger));
		Vec3 behind = Vec3.directionFromRotation(0.0F, this.getYRot()).scale(-0.55 * seat);
		return new Vec3(behind.x, dimensions.height() + 0.6, behind.z);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(final LivingEntity passenger) {
		return this.position().add(0.0, this.getBbHeight() + 0.01, 0.0);
	}

	@Override
	public boolean isPickable() {
		return this.mode() == Mode.BOARD;
	}

	@Override
	public boolean hurtServer(final ServerLevel level, final DamageSource source, final float damage) {
		return false;
	}

	@Override
	public boolean ignoreExplosion(final net.minecraft.world.level.Explosion explosion) {
		return true;
	}

	@Override
	protected Entity.MovementEmission getMovementEmission() {
		return Entity.MovementEmission.NONE;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this);
	}

	@Override
	protected void addAdditionalSaveData(final ValueOutput output) {
		output.store("block_state", BlockState.CODEC, this.getBlockState());
	}

	@Override
	protected void readAdditionalSaveData(final ValueInput input) {
		// Always comes back as thrown, so a block saved while held simply falls and becomes a block again.
		this.entityData.set(STATE, input.read("block_state", BlockState.CODEC).orElse(Blocks.STONE.defaultBlockState()));
	}
}
