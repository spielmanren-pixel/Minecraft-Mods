package dev.gravity;

import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Throwing yourself: zipping to whatever you look at, and dropping out of the sky like a meteor. */
public final class Moves {
	/** Where a player is being pulled to, shared so that everyone nearby sees the line. */
	public static final AttachmentType<Vec3> ZIP_TO = AttachmentRegistry.create(Gravity.id("zip"), b -> b.syncWith(Vec3.STREAM_CODEC, AttachmentSyncPredicate.all()));
	/** Set while someone is diving as a meteor. */
	public static final AttachmentType<Boolean> DIVING = AttachmentRegistry.create(Gravity.id("diving"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	public static final int ZIP_COST = 25;
	private static final double ZIP_REACH = 44.0;
	private static final double ZIP_SPEED = 1.9;
	private static final int ZIP_TICKS = 40;
	private static final double METEOR_SPEED = 2.6;
	private static final int METEOR_TICKS = 80;
	private static final double MIN_HEIGHT = 2.5;
	private static final double HERO_LANDING = 5.0;
	private @Nullable Vec3 anchor;
	private @Nullable LivingEntity prey;
	private Vec3 lastPosition = Vec3.ZERO;
	private int zipTicks;
	private int stuck;
	private boolean falling;
	private double fallFrom;
	private int fallTicks;
	private double peak;
	private boolean airborne;

	static void init() {
	}

	public boolean isZipping() {
		return this.anchor != null;
	}

	public boolean isMeteor() {
		return this.falling;
	}

	void stop(final ServerPlayer player) {
		this.anchor = null;
		this.prey = null;
		this.falling = false;
		player.removeAttached(ZIP_TO);
		player.removeAttached(DIVING);
	}

	/** Starts a zip, or lets go of one early to keep the speed. Returns the energy spent. */
	int zip(final ServerPlayer player, final Telekinesis hands) {
		if (this.anchor != null) {
			this.stop(player);
			return 0;
		}

		if (player.isPassenger()) {
			return 0;
		}

		if (hands.energy() < ZIP_COST) {
			Combat.deny(player);
			return 0;
		}

		Vec3 eye = player.getEyePosition();
		LivingEntity target = Aim.best(player, ZIP_REACH, 0.05, e -> Combat.canHurt(player, e) && !hands.held().contains(e));
		HitResult hit = player.level().clip(
			new ClipContext(eye, eye.add(player.getLookAngle().scale(ZIP_REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)
		);
		Vec3 to = target != null ? target.getBoundingBox().getCenter() : hit.getLocation();
		if (target == null && hit.getType() == HitResult.Type.MISS) {
			Combat.deny(player);
			return 0;
		}

		if (to.distanceTo(eye) < 3.0) {
			return 0;
		}

		this.stop(player);
		this.anchor = to;
		this.prey = target;
		this.zipTicks = 0;
		this.stuck = 0;
		this.lastPosition = player.position();
		player.setAttached(ZIP_TO, to);
		Vec3 pull = to.subtract(eye).normalize();
		// A hop first, or the ground eats the speed.
		Combat.fling(player, pull.scale(1.1).add(0.0, player.onGround() ? 0.3 : 0.05, 0.0));
		Net.effect(player.level(), Net.Effect.PULSE, eye.add(0.0, -0.3, 0.0), pull.scale(3.0), 0.7F, 0xB58CFF);
		Net.effect(player.level(), Net.Effect.SPARK, to, 1.4F, 0xFFB45A);
		Gravity.sound(player.level(), player.position(), Sounds.ZIP, 0.9F, 1.0F);
		Gravity.grant(player, "zip");
		return ZIP_COST;
	}

	/** Dives at the ground if the player is high enough and looking down. */
	boolean meteor(final ServerPlayer player) {
		if (this.falling || player.onGround() || player.isPassenger() || player.isInWater() || player.getLookAngle().y > -0.6 || heightBelow(player) < MIN_HEIGHT) {
			return false;
		}

		this.stop(player);
		if (player.getAbilities().flying) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}

		this.falling = true;
		player.setAttached(DIVING, true);
		this.fallFrom = player.getY();
		this.fallTicks = 0;
		Gravity.sound(player.level(), player.position(), Sounds.THROW, 1.0F, 0.7F);
		return true;
	}

	private static double heightBelow(final ServerPlayer player) {
		Vec3 feet = player.position();
		HitResult hit = player.level().clip(new ClipContext(feet, feet.add(0.0, -MIN_HEIGHT - 0.1, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : feet.distanceTo(hit.getLocation());
	}

	void tick(final ServerPlayer player, final Telekinesis hands) {
		if (this.anchor != null) {
			this.pull(player, hands);
		} else if (this.falling) {
			this.fall(player, hands);
		} else {
			this.land(player);
		}
	}

	private void pull(final ServerPlayer player, final Telekinesis hands) {
		if (this.prey != null) {
			if (!this.prey.isAlive() || this.prey.level() != player.level()) {
				this.stop(player);
				return;
			}

			this.anchor = this.prey.getBoundingBox().getCenter();
			player.setAttached(ZIP_TO, this.anchor);
		}

		Vec3 to = this.anchor.subtract(player.getBoundingBox().getCenter());
		FallGuard.protect(player, 100);
		player.resetFallDistance();
		if (++this.zipTicks > ZIP_TICKS || player.isShiftKeyDown() || player.isPassenger()) {
			this.stop(player);
			return;
		}

		if (this.prey != null && to.length() < 2.8) {
			this.kick(player, this.prey, to.normalize());
			return;
		}

		this.stuck = player.position().distanceTo(this.lastPosition) < 0.12 && this.zipTicks > 6 ? this.stuck + 1 : 0;
		this.lastPosition = player.position();
		if (this.prey == null && to.length() < 2.0 || this.stuck > 3) {
			// Pop up over the edge that was grabbed.
			Vec3 ahead = to.multiply(1.0, 0.0, 1.0);
			this.stop(player);
			Combat.fling(player, (ahead.lengthSqr() < 0.01 ? Vec3.ZERO : ahead.normalize().scale(0.35)).add(0.0, to.y < -1.0 ? 0.1 : 0.7, 0.0));
			return;
		}

		double speed = Math.min(ZIP_SPEED, 0.5 + to.length() * 0.35);
		Combat.fling(player, player.getDeltaMovement().lerp(to.normalize().scale(speed), 0.65));
	}

	private void kick(final ServerPlayer player, final LivingEntity victim, final Vec3 direction) {
		this.stop(player);
		ServerLevel level = player.level();
		Vec3 at = victim.getBoundingBox().getCenter();
		Combat.strike(player, victim, 8.0F * Mastery.power(Mastery.level(player)), Telekinesis.isImmovable(victim) ? Vec3.ZERO : direction.multiply(1.6, 0.0, 1.6).add(0.0, 0.55, 0.0));
		Net.effect(level, Net.Effect.SPARK, at, 2.2F, 0xFFD27A);
		Net.effect(level, Net.Effect.PULSE, at, direction.scale(5.0), 1.0F, 0xFFD27A);
		Gravity.sound(level, at, Sounds.HIT, 1.2F, 0.8F);
		// Bounce off, ready for whatever comes next.
		Combat.fling(player, direction.multiply(-0.25, 0.0, -0.25).add(0.0, 0.8, 0.0));
		Combat.trick(player, "kick", 10);
	}

	private void fall(final ServerPlayer player, final Telekinesis hands) {
		FallGuard.protect(player, 40);
		player.resetFallDistance();
		if (++this.fallTicks > METEOR_TICKS || player.isInWater() || player.isPassenger()) {
			this.stop(player);
			return;
		}

		// The client takes a moment to start moving, so the first report can still be the old one.
		if (player.onGround() && this.fallTicks > 2) {
			this.stop(player);
			this.impact(player, hands);
			return;
		}

		Vec3 look = player.getLookAngle();
		Combat.fling(player, new Vec3(look.x * 0.9, -METEOR_SPEED, look.z * 0.9));
		if (this.fallTicks % 2 == 0) {
			Net.effect(player.level(), Net.Effect.PULSE, player.position(), new Vec3(0.0, 2.0, 0.0), 1.1F, 0xFF8A3D);
		}
	}

	private void impact(final ServerPlayer player, final Telekinesis hands) {
		ServerLevel level = player.level();
		int blocks = (int)Math.max(0.0, this.fallFrom - player.getY());
		float power = Math.min(1.0F, blocks / 24.0F);
		int load = hands.held().size();
		Vec3 at = player.position().add(0.0, 0.1, 0.0);
		Combat.trick(player, "meteor", 10 + blocks / 4);
		Combat.blast(player, level, at, 3.5 + power * 3.0 + load * 0.2, (6.0F + power * 12.0F + load * 1.2F) * Mastery.power(Mastery.level(player)), 0.7 + power * 0.4, 0xFF8A3D);
		Net.effect(level, Net.Effect.METEOR, at, 3.5F + power * 5.0F, 0xFF7A2A);
		hands.detonate(player);
		for (int i = 0; i < 6; i++) {
			double angle = Math.PI * i / 3.0;
			BlockPos pos = BlockPos.containing(at.x + Math.cos(angle) * 2.0, at.y - 0.5, at.z + Math.sin(angle) * 2.0);
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) {
				level.levelEvent(2001, pos.above(), Block.getId(state));
			}
		}

		Gravity.sound(level, at, Sounds.SLAM, 1.4F, 1.05F - power * 0.25F);
		Combat.fling(player, Vec3.ZERO);
		this.airborne = false;
		Gravity.grant(player, "meteor");
	}

	/** Coming down from any big leap deserves a ring in the dust. */
	private void land(final ServerPlayer player) {
		if (player.onGround()) {
			if (this.airborne && FallGuard.isProtected(player) && this.peak - player.getY() > HERO_LANDING) {
				Net.effect(player.level(), Net.Effect.SHOCKWAVE, player.position().add(0.0, 0.1, 0.0), 3.0F, 0xB58CFF);
				Gravity.sound(player.level(), player.position(), Sounds.SLAM, 0.5F, 1.2F);
			}

			this.airborne = false;
		} else {
			this.peak = this.airborne ? Math.max(this.peak, player.getY()) : player.getY();
			this.airborne = !player.isPassenger() && !player.getAbilities().flying;
		}
	}
}
