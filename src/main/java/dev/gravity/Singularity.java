package dev.gravity;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A pocket black hole. It eats a crater into the world, growing all the while, then collapses and gives everything back at once. */
public class Singularity extends Entity {
	public static final int LIFETIME = 170;
	/** The last moments, when it falls in on itself. */
	public static final int COLLAPSE_TICKS = 16;
	private static final int FLIGHT_TICKS = 14;
	private static final double REACH = 26.0;
	private static final double DROP = 64.0;
	/** How far above the ground its middle is. */
	private static final double HOVER = 1.8;
	private static final double RADIUS = 22.0;
	/** Other players get a fair chance to run. */
	private static final double PLAYER_RADIUS = 12.0;
	private static final int MAX_DEBRIS = 28;
	/** Of every gulp, this many blocks are seen flying in. */
	private static final int LIFTS_PER_GULP = 6;
	/** Everything short of obsidian. Containers are always spared. */
	private static final float APPETITE = 30.0F;
	private static final double MAX_CRATER = 13.5;
	/** It bites in gulps. Changing the same chunks every single tick would keep clients redrawing them without ever getting to show the result. */
	private static final int GULP_TICKS = 8;
	private static final int BITES_PER_GULP = 900;
	/** The part of its life by which the whole crater is there, so that nothing is left to catch up on when it goes. */
	private static final float FULL_AT = 0.85F;
	/** No neighbour updates and no drops while eating. What is left standing hears about it once, at the end. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final int WAKES_PER_TICK = 90;
	/** The server's idea of its age. Clients follow it, so a busy server never leaves an invisible black hole still eating. */
	private static final EntityDataAccessor<Integer> AGE = SynchedEntityData.defineId(Singularity.class, EntityDataSerializers.INT);
	private static final int LEEWAY = 2;
	/** Set on whoever opened it while they are in the middle of it: they float there instead of dropping into the pit. */
	public static final AttachmentType<Boolean> ALOFT = AttachmentRegistry.create(Gravity.id("aloft"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	private int shownAge;
	private int lastShownAge;
	private final LongLinkedOpenHashSet rim = new LongLinkedOpenHashSet();
	private final List<Bite> meal = new ArrayList<>();
	private int eaten;
	private final List<GravityBlock> debris = new ArrayList<>();
	/** Blocks on their last way in, to make room for new ones. */
	private final List<GravityBlock> swallowed = new ArrayList<>();
	private @Nullable ServerPlayer owner;
	private int fed;

	public Singularity(final EntityType<? extends Singularity> type, final Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	static void init() {
	}

	private record Bite(BlockPos pos, double distance) {
	}

	/** How much bigger than at first it is. */
	public static float growth(final float age) {
		return 1.0F + 1.5F * Math.clamp((age - FLIGHT_TICKS) / (LIFETIME - COLLAPSE_TICKS - FLIGHT_TICKS), 0.0F, 1.0F);
	}

	static void open(final ServerPlayer player) {
		Singularity hole = new Singularity(Gravity.SINGULARITY, player.level());
		hole.owner = player;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		// Over a lake it opens at the surface, not down on the bed where nobody would see it.
		ClipContext.Fluid fluids = player.isUnderWater() ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY;
		HitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, fluids, player));
		double distance = Math.max(2.0, hit.getLocation().distanceTo(eye) - 1.5);
		Vec3 end = eye.add(look.scale(distance)).add(0.0, hit.getType() == HitResult.Type.MISS ? 0.0 : HOVER, 0.0);
		if (hit.getType() == HitResult.Type.MISS) {
			// Aimed at the sky it would hang there with nothing in reach to eat, so it comes down to the ground.
			HitResult ground = player.level().clip(new ClipContext(end, end.add(0.0, -DROP, 0.0), ClipContext.Block.COLLIDER, fluids, player));
			if (ground.getType() != HitResult.Type.MISS) {
				end = new Vec3(end.x, Math.min(end.y, ground.getLocation().y + HOVER), end.z);
			}
		}

		Vec3 start = eye.add(look);
		hole.snapTo(start.x, start.y, start.z);
		hole.setDeltaMovement(end.subtract(start).scale(1.0 / FLIGHT_TICKS));
		keepRunning(player.level(), end);
		player.level().addFreshEntity(hole);
		Gravity.sound(player.level(), end, Sounds.BLACK_HOLE, 2.0F, 1.0F);
		// The ground may well vanish from under your own feet.
		FallGuard.protect(player, LIFETIME + 100);
		Gravity.grant(player, "singularity");
	}

	/** Without this it freezes, eating nothing, wherever the world is not being simulated: far away, or as soon as its owner zips off. */
	private static void keepRunning(final ServerLevel level, final Vec3 at) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(at)), 3);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			this.follow(this.entityData.get(AGE));
			return;
		}

		this.entityData.set(AGE, this.tickCount);
		if (this.tickCount % 20 == 0) {
			keepRunning(level, this.position());
		}

		if (this.owner == null || this.owner.isRemoved() || this.owner.level() != level) {
			this.scatter(level, false);
			return;
		}

		if (this.tickCount <= FLIGHT_TICKS) {
			this.setPos(this.position().add(this.getDeltaMovement()));
			return;
		}

		this.setDeltaMovement(Vec3.ZERO);
		if (this.tickCount >= LIFETIME) {
			this.scatter(level, true);
			return;
		}

		this.carry(this.owner);
		this.pull(level);
		if (this.tickCount < LIFETIME - COLLAPSE_TICKS) {
			this.devour(level);
		} else {
			this.wake(level, WAKES_PER_TICK);
		}

		this.swirl();
		if (this.tickCount % 10 == 0) {
			Gravity.sound(level, this.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.5F + this.tickCount * 0.008F);
		}
	}

	private void carry(final ServerPlayer player) {
		boolean near = player.isAlive() && !player.isSpectator() && player.position().distanceTo(this.position()) < MAX_CRATER + 1.0;
		if (near) {
			player.setAttached(ALOFT, true);
			player.resetFallDistance();
			FallGuard.protect(player, 100);
			Hang.on(player);
		} else {
			player.removeAttached(ALOFT);
		}
	}

	@Override
	public void remove(final Entity.RemovalReason reason) {
		if (this.owner != null) {
			this.owner.removeAttached(ALOFT);
		}

		super.remove(reason);
	}

	/** Counts along by itself so that it moves smoothly, but never runs ahead of the server. */
	public void follow(final int age) {
		this.lastShownAge = this.shownAge;
		this.shownAge = this.shownAge < age - LEEWAY * 2 ? age : Math.max(this.shownAge, Math.min(this.shownAge + 1, age + LEEWAY));
	}

	/** How old it should look. */
	public float age(final float partialTicks) {
		return this.lastShownAge + (this.shownAge - this.lastShownAge) * partialTicks;
	}

	private void pull(final ServerLevel level) {
		for (Entity entity : level.getEntities(this, this.getBoundingBox().inflate(RADIUS), e -> e != this.owner && e.isAlive() && !e.isSpectator())) {
			Vec3 to = this.position().subtract(entity.getBoundingBox().getCenter());
			double distance = Math.max(0.3, to.length());
			if (distance > (entity instanceof Player ? PLAYER_RADIUS : RADIUS) || entity instanceof Singularity || entity instanceof Player player && (player.isCreative() || player.isShiftKeyDown()) || Telekinesis.isImmovable(entity)) {
				continue;
			}

			if (entity instanceof GravityBlock block) {
				// Throw things in to make the ending bigger.
				if (block.mode() == GravityBlock.Mode.THROWN && distance < 4.0 && this.debris.size() < MAX_DEBRIS) {
					block.capture(this.owner);
					this.debris.add(block);
					this.fed++;
				} else if (block.mode() == GravityBlock.Mode.THROWN) {
					block.setDeltaMovement(block.getDeltaMovement().add(to.scale(0.25 / distance)));
				}

				continue;
			}

			Vec3 inward = to.scale(1.0 / distance);
			Vec3 around = new Vec3(-inward.z, 0.0, inward.x);
			double strength = 0.12 + 0.26 * (1.0 - distance / RADIUS);
			Combat.fling(entity, entity.getDeltaMovement().scale(0.86).add(inward.scale(strength)).add(around.scale(strength * 0.55)).add(0.0, 0.04, 0.0));
			entity.resetFallDistance();
			if (entity instanceof Player friend) {
				FallGuard.protect(friend, 120);
			}

			if (distance < 1.8 + growth(this.tickCount) && this.tickCount % 8 == 0 && entity instanceof LivingEntity victim && Combat.canHurt(this.owner, victim)) {
				Combat.strike(this.owner, victim, victim instanceof Player ? 3.0F : 5.0F, Vec3.ZERO);
			}
		}
	}

	/** Eats outwards from the middle with a wavy edge that leaves no single blocks hanging. Some of it ends up in orbit, the rest is gone. */
	private void devour(final ServerLevel level) {
		if (this.meal.isEmpty() && this.eaten == 0) {
			int reach = (int)Math.ceil(MAX_CRATER);
			for (BlockPos pos : BlockPos.betweenClosed(this.blockPosition().offset(-reach, -reach, -reach), this.blockPosition().offset(reach, reach, reach))) {
				double distance = Vec3.atCenterOf(pos).distanceTo(this.position()) * (1.0 + 0.07 * Math.sin(pos.getX() * 0.8 + pos.getY() * 0.5) + 0.07 * Math.sin(pos.getZ() * 0.7 - pos.getY() * 0.6));
				if (distance <= MAX_CRATER) {
					this.meal.add(new Bite(pos.immutable(), distance));
				}
			}

			this.meal.sort(Comparator.comparingDouble(Bite::distance));
		}

		float progress = (float)(this.tickCount - FLIGHT_TICKS) / (LIFETIME - COLLAPSE_TICKS - FLIGHT_TICKS);
		if (this.tickCount % GULP_TICKS != 0) {
			return;
		}

		double radius = Math.min(MAX_CRATER, 8.5 + Mastery.level(this.owner) * 0.35 + this.fed * 0.3) * Math.sqrt(Math.min(1.0F, progress / FULL_AT));
		List<BlockPos> gulp = new ArrayList<>();
		while (this.eaten < this.meal.size() && this.meal.get(this.eaten).distance <= radius && gulp.size() < BITES_PER_GULP) {
			BlockPos pos = this.meal.get(this.eaten++).pos;
			if (this.canEat(level, pos, level.getBlockState(pos))) {
				gulp.add(pos);
			}
		}

		int every = Math.max(1, gulp.size() / LIFTS_PER_GULP);
		for (int i = 0; i < gulp.size(); i++) {
			BlockPos pos = gulp.get(i);
			BlockState state = level.getBlockState(pos);
			if (i % every == every / 2 && GravityBlock.canLift(this.owner, pos, state, APPETITE)) {
				if (this.debris.size() >= MAX_DEBRIS) {
					this.swallowed.add(this.debris.removeFirst());
				}

				GravityBlock block = GravityBlock.lift(level, pos, state, false);
				block.capture(this.owner);
				this.debris.add(block);
			}

			level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			this.rim.remove(pos.asLong());
			for (Direction side : Direction.values()) {
				BlockPos next = pos.relative(side);
				if (!level.getBlockState(next).isAir()) {
					this.rim.add(next.asLong());
				}
			}
		}
	}

	/** Everything goes, water and doors too, except what is too hard, holds items or is protected. */
	private boolean canEat(final ServerLevel level, final BlockPos pos, final BlockState state) {
		return GravityBlock.canLift(this.owner, pos, state, APPETITE)
			|| !state.isAir()
				&& !state.hasBlockEntity()
				&& (state.getBlock() instanceof LiquidBlock || state.getDestroySpeed(level, pos) >= 0.0F && state.getDestroySpeed(level, pos) <= APPETITE)
				&& GravityBlock.mayBreak(this.owner, pos, state);
	}

	/** Lets sand fall, water flow and flowers pop off around the finished crater, a few at a time. */
	private void wake(final ServerLevel level, final int most) {
		for (int i = 0; i < most && !this.rim.isEmpty(); i++) {
			BlockPos pos = BlockPos.of(this.rim.removeFirstLong());
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) {
				Block.updateOrDestroy(state, Block.updateFromNeighbourShapes(state, level, pos), level, pos, Block.UPDATE_ALL);
			}
		}
	}

	private void swirl() {
		this.debris.removeIf(Entity::isRemoved);
		double size = growth(this.tickCount) * (1.0 - 0.8 * Math.max(0.0, (double)(this.tickCount - LIFETIME + COLLAPSE_TICKS) / COLLAPSE_TICKS));
		this.swallowed.removeIf(block -> {
			block.control();
			block.setCenter(block.center().lerp(this.position(), 0.35));
			if (block.isRemoved() || block.center().distanceTo(this.position()) < 0.7) {
				block.discard();
				return true;
			}

			return false;
		});
		for (GravityBlock block : this.debris) {
			// Three nested, tilted rings, the inner ones faster. The place in them stays the same when others go.
			int ring = block.getId() % 3;
			double angle = this.tickCount * (0.22 - ring * 0.045) + block.getId() * 2.399;
			double radius = (2.0 + ring * 0.75) * size;
			double tilt = 0.35 + ring * 0.3;
			Vec3 spot = new Vec3(Math.cos(angle) * radius, Math.sin(angle) * radius * Math.sin(tilt), Math.sin(angle) * radius * Math.cos(tilt));
			block.control();
			block.setCenter(block.center().lerp(this.position().add(spot), 0.3));
		}
	}

	private void scatter(final ServerLevel level, final boolean violently) {
		boolean aloft = this.owner != null && this.owner.getAttachedOrElse(ALOFT, false);
		this.discard();
		this.swallowed.forEach(Entity::discard);
		this.wake(level, Integer.MAX_VALUE);
		if (violently && aloft && !this.owner.onGround() && !this.owner.getAbilities().flying) {
			// Rides the blast out of the crater, whichever way they are looking.
			Vec3 ahead = Vec3.directionFromRotation(0.0F, this.owner.getYRot());
			Moves.coast(this.owner, ahead.scale(1.25).add(0.0, 0.95, 0.0));
			FallGuard.protect(this.owner, 200);
		}

		for (GravityBlock block : this.debris) {
			if (!block.isRemoved()) {
				Vec3 out = block.center().subtract(this.position()).normalize();
				block.launch(this.owner, violently ? out.scale(1.3 + this.random.nextDouble() * 0.8).add(0.0, 0.7, 0.0) : Vec3.ZERO);
			}
		}

		if (violently && this.owner != null) {
			float power = (20.0F + this.fed * 2.0F) * Mastery.power(Mastery.level(this.owner));
			Combat.blast(this.owner, level, this.position(), 15.0, power, 1.6, 0xB58CFF);
			Net.effect(level, Net.Effect.NOVA, this.position(), 15.0F, 0xB58CFF);
			for (Player friend : level.players()) {
				if (friend != this.owner && !friend.isCreative() && friend.distanceTo(this) < 11.0) {
					Combat.fling(friend, friend.position().subtract(this.position()).normalize().scale(1.1).add(0.0, 0.8, 0.0));
					FallGuard.protect(friend, 160);
				}
			}

			Gravity.sound(level, this.position(), Sounds.NOVA, 3.0F, 1.0F);
			Gravity.sound(level, this.position(), SoundEvents.GENERIC_EXPLODE, 1.0F, 0.6F);
		}
	}

	@Override
	protected void defineSynchedData(final SynchedEntityData.Builder data) {
		data.define(AGE, 0);
	}

	@Override
	public boolean hurtServer(final ServerLevel level, final DamageSource source, final float damage) {
		return false;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this);
	}

	@Override
	protected void addAdditionalSaveData(final ValueOutput output) {
	}

	@Override
	protected void readAdditionalSaveData(final ValueInput input) {
	}
}
