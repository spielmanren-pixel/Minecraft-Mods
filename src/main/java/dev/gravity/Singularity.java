package dev.gravity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A pocket black hole. It drags in mobs and chunks of scenery for a few seconds, then gives them all back at once. */
public class Singularity extends Entity {
	public static final int LIFETIME = 100;
	private static final int FLIGHT_TICKS = 14;
	private static final double RADIUS = 11.0;
	private static final int MAX_DEBRIS = 24;
	private static final float DEBRIS_STRENGTH = 3.0F;
	private final List<GravityBlock> debris = new ArrayList<>();
	private @Nullable ServerPlayer owner;
	private int fed;

	public Singularity(final EntityType<? extends Singularity> type, final Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	static void open(final ServerPlayer player) {
		Singularity hole = new Singularity(Gravity.SINGULARITY, player.level());
		hole.owner = player;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		HitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(20.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		double distance = Math.max(2.0, hit.getLocation().distanceTo(eye) - 1.5);
		Vec3 end = eye.add(look.scale(distance)).add(0.0, hit.getType() == HitResult.Type.MISS ? 0.0 : 1.8, 0.0);
		Vec3 start = eye.add(look);
		hole.snapTo(start.x, start.y, start.z);
		hole.setDeltaMovement(end.subtract(start).scale(1.0 / FLIGHT_TICKS));
		player.level().addFreshEntity(hole);
		Gravity.sound(player.level(), end, Sounds.BLACK_HOLE, 2.0F, 1.0F);
		Gravity.grant(player, "singularity");
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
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

		this.pull(level);
		if (this.tickCount % 2 == 0 && this.tickCount < LIFETIME - 15) {
			this.tearUp(level);
		}

		this.swirl();
		if (this.tickCount % 10 == 0) {
			Gravity.sound(level, this.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.6F + this.tickCount * 0.012F);
		}
	}

	private void pull(final ServerLevel level) {
		for (Entity entity : level.getEntities(this, this.getBoundingBox().inflate(RADIUS), e -> e != this.owner && e.isAlive() && !e.isSpectator())) {
			Vec3 to = this.position().subtract(entity.getBoundingBox().getCenter());
			double distance = Math.max(0.3, to.length());
			if (distance > RADIUS || entity instanceof Singularity || entity instanceof Player player && (player.isCreative() || player.isShiftKeyDown()) || Telekinesis.isImmovable(entity)) {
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
			double strength = 0.10 + 0.22 * (1.0 - distance / RADIUS);
			Combat.fling(entity, entity.getDeltaMovement().scale(0.86).add(inward.scale(strength)).add(around.scale(strength * 0.55)).add(0.0, 0.04, 0.0));
			entity.resetFallDistance();
			if (entity instanceof Player friend) {
				FallGuard.protect(friend, 120);
			}

			if (distance < 2.6 && this.tickCount % 10 == 0 && entity instanceof LivingEntity victim && Combat.canHurt(this.owner, victim)) {
				Combat.strike(this.owner, victim, 3.0F, Vec3.ZERO);
			}
		}
	}

	private void tearUp(final ServerLevel level) {
		if (this.debris.size() >= MAX_DEBRIS) {
			return;
		}

		Vec3 direction = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() - 0.9, this.random.nextGaussian()).normalize();
		BlockHitResult hit = level.clip(new ClipContext(this.position(), this.position().add(direction.scale(7.5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		if (GravityBlock.canLift(this.owner, pos, state, DEBRIS_STRENGTH)) {
			GravityBlock block = GravityBlock.lift(level, pos, state);
			block.capture(this.owner);
			this.debris.add(block);
		}
	}

	private void swirl() {
		this.debris.removeIf(Entity::isRemoved);
		double shrink = 1.0 - 0.75 * Math.max(0.0, (this.tickCount - LIFETIME + 20) / 20.0);
		for (int i = 0; i < this.debris.size(); i++) {
			GravityBlock block = this.debris.get(i);
			// Three nested, tilted rings, the inner ones faster.
			int ring = i % 3;
			double angle = this.tickCount * (0.22 - ring * 0.045) + i * 2.399;
			double radius = (2.2 + ring * 0.95) * shrink;
			double tilt = 0.35 + ring * 0.3;
			Vec3 spot = new Vec3(Math.cos(angle) * radius, Math.sin(angle) * radius * Math.sin(tilt), Math.sin(angle) * radius * Math.cos(tilt));
			block.control();
			block.setCenter(block.center().lerp(this.position().add(spot), 0.3));
		}
	}

	private void scatter(final ServerLevel level, final boolean violently) {
		this.discard();
		for (GravityBlock block : this.debris) {
			if (!block.isRemoved()) {
				Vec3 out = block.center().subtract(this.position()).normalize();
				block.launch(this.owner, violently ? out.scale(1.1 + this.random.nextDouble() * 0.6).add(0.0, 0.55, 0.0) : Vec3.ZERO);
			}
		}

		if (violently && this.owner != null) {
			float power = (12.0F + this.fed * 1.5F) * Mastery.power(Mastery.level(this.owner));
			Combat.blast(this.owner, level, this.position(), 9.0, power, 1.25, 0xB58CFF);
			for (Player friend : level.players()) {
				if (friend != this.owner && !friend.isCreative() && friend.distanceTo(this) < 7.0) {
					Combat.fling(friend, friend.position().subtract(this.position()).normalize().scale(1.1).add(0.0, 0.8, 0.0));
					FallGuard.protect(friend, 160);
				}
			}

			Gravity.sound(level, this.position(), SoundEvents.WARDEN_SONIC_BOOM, 2.5F, 0.6F);
			Gravity.sound(level, this.position(), SoundEvents.GENERIC_EXPLODE, 2.0F, 0.6F);
		}
	}

	@Override
	protected void defineSynchedData(final SynchedEntityData.Builder data) {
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
