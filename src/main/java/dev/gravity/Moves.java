package dev.gravity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Throwing yourself: zipping to whatever you look at, and dropping out of the sky like a meteor. */
public final class Moves {
	/** Where a player is being pulled to, shared so that everyone nearby sees the line. */
	public static final AttachmentType<Vec3> ZIP_TO = AttachmentRegistry.create(Gravity.id("zip"), b -> b.syncWith(Vec3.STREAM_CODEC, AttachmentSyncPredicate.all()));
	/** Set while someone is diving as a meteor. */
	public static final AttachmentType<Boolean> DIVING = AttachmentRegistry.create(Gravity.id("diving"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	/** Set while someone is winding up a zip. */
	public static final AttachmentType<Boolean> CHARGING = AttachmentRegistry.create(Gravity.id("charging"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	/** Set while someone is shooting through the sky without anything to hold on to. */
	public static final AttachmentType<Boolean> LAUNCHED = AttachmentRegistry.create(Gravity.id("launched"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()));
	public static final int ZIP_COST = 25;
	/** Swinging on before touching the ground is cheap, so a good run never has to stop. */
	private static final int CHAIN_COST = 8;
	private static final int TAP_TICKS = 6;
	private static final double TAP_REACH = 48.0;
	/** Holding for this much longer doubles the distance. */
	private static final double DOUBLING_TICKS = 13.0;
	private static final double MAX_REACH = 30000.0;
	public static final double PREY_REACH = 160.0;
	/** This many blocks of run-up make the hardest smash. */
	private static final double FULL_SMASH = 40.0;
	private static final double RAM_SPEED = 0.6;
	private static final double ZIP_SPEED = 1.9;
	private static final double MAX_SPEED = 4.5;
	private static final int ZIP_TICKS = 40;
	/** How far off the crosshair a tap still finds something to swing from, in degrees. */
	private static final float[] ASSIST = {4.0F, 8.0F, 13.0F, 19.0F, 26.0F};
	private static final int ASSIST_RAYS = 10;
	/** How far down a diver has to look. */
	public static final double DIVE_LOOK = -0.6;
	private static final double METEOR_SPEED = 2.6;
	private static final int METEOR_TICKS = 80;
	private static final double MIN_HEIGHT = 2.5;
	private static final double HERO_LANDING = 5.0;
	private @Nullable Vec3 anchor;
	private @Nullable LivingEntity prey;
	/** Below the anchor, when there is room to swoop through instead of stopping at it. */
	private @Nullable Vec3 swing;
	private Vec3 heading = Vec3.ZERO;
	private double remaining;
	private double topSpeed = ZIP_SPEED;
	private Vec3 zipFrom = Vec3.ZERO;
	private final Set<Integer> rammed = new HashSet<>();
	private int patience;
	private int charged = -1;
	private boolean chained;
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

	/** Something to be pulled towards. */
	public record Hold(Vec3 pos, Direction face) {
	}

	/** How far a zip goes after holding the button for this long. */
	public static double reach(final int ticks) {
		return ticks < TAP_TICKS ? TAP_REACH : Math.min(MAX_REACH, TAP_REACH * Math.pow(2.0, (ticks - TAP_TICKS) / DOUBLING_TICKS));
	}

	public static boolean isTap(final int ticks) {
		return ticks < TAP_TICKS;
	}

	/** Where a zip would go. Taps also look around the crosshair. Used by the client too, to show it beforehand. */
	public static @Nullable Hold find(final Player player, final int ticks) {
		Hold straight = cast(player, player.getLookAngle(), reach(ticks));
		if (straight != null || !isTap(ticks)) {
			return straight;
		}

		Vec3 look = player.getLookAngle();
		Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
		Vec3 up = right.cross(look);
		for (float degrees : ASSIST) {
			double wide = Math.tan(Math.toRadians(degrees));
			for (int i = 0; i < ASSIST_RAYS; i++) {
				// Fans out from straight up, left and right in turn: swinging works best from above.
				double angle = Math.PI * 2.0 * ((i + 1) / 2) / ASSIST_RAYS * (i % 2 == 0 ? 1 : -1);
				Hold hold = cast(player, look.add(up.scale(Math.cos(angle) * wide)).add(right.scale(Math.sin(angle) * wide)).normalize(), TAP_REACH);
				if (hold != null && hold.pos.y > player.getEyeY()) {
					return hold;
				}
			}
		}

		return null;
	}

	private static @Nullable Hold cast(final Player player, final Vec3 direction, final double reach) {
		Vec3 eye = player.getEyePosition();
		// Never past the loaded part of the world, or the server would have to build all of it on the spot.
		double clear = 0.0;
		while (clear < reach && isLoaded(player.level(), eye.add(direction.scale(Math.min(reach, clear + 8.0))))) {
			clear += 8.0;
			if (clear > 1024.0) {
				break;
			}
		}

		Vec3 end = eye.add(direction.scale(Math.min(reach, clear)));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS ? null : new Hold(hit.getLocation(), hit.getDirection());
	}

	private static boolean isLoaded(final Level level, final Vec3 at) {
		return level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(at.x), SectionPos.blockToSectionCoord(at.z));
	}

	public boolean isLaunched() {
		return this.remaining > 0.0;
	}

	public boolean isSwinging() {
		return this.swing != null;
	}

	void charge(final ServerPlayer player) {
		this.charged = 0;
		player.setAttached(CHARGING, true);
	}

	void uncharge(final ServerPlayer player) {
		this.charged = -1;
		player.removeAttached(CHARGING);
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
		this.swing = null;
		this.remaining = 0.0;
		this.falling = false;
		player.removeAttached(LAUNCHED);
		player.removeAttached(ZIP_TO);
		player.removeAttached(DIVING);
	}

	/** Fires a zip as far as the button was held for. With nothing in reach, a charged one goes there anyway. Returns the energy spent. */
	int zip(final ServerPlayer player, final Telekinesis hands) {
		int ticks = Math.max(0, this.charged);
		this.uncharge(player);
		if (player.isPassenger()) {
			return 0;
		}

		boolean busy = this.anchor != null || this.remaining > 0.0;
		int cost = busy || this.chained && !player.onGround() ? CHAIN_COST : ZIP_COST;
		LivingEntity target = Aim.best(player, Math.min(PREY_REACH, reach(ticks)), 0.05, e -> Combat.canHurt(player, e) && !hands.held().contains(e));
		Hold hold = target != null ? new Hold(target.getBoundingBox().getCenter(), Direction.UP) : find(player, ticks);
		if (hold == null && isTap(ticks)) {
			if (busy) {
				// Nothing there to go on to: let go and keep the speed.
				this.stop(player);
			} else {
				Combat.deny(player);
			}

			return 0;
		}

		if (hands.energy() < cost) {
			Combat.deny(player);
			return 0;
		}

		Vec3 eye = player.getEyePosition();
		if (hold != null && hold.pos.distanceTo(eye) < 3.0) {
			return 0;
		}

		if (player.getAbilities().flying) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}

		boolean airborne = !player.onGround();
		this.stop(player);
		this.zipTicks = 0;
		this.stuck = 0;
		this.chained = true;
		this.lastPosition = player.position();
		this.zipFrom = player.position();
		this.rammed.clear();
		Vec3 pull = hold == null ? player.getLookAngle() : hold.pos.subtract(eye).normalize();
		double distance = hold == null ? reach(ticks) : hold.pos.distanceTo(eye);
		this.topSpeed = Math.clamp(ZIP_SPEED + (distance - TAP_REACH) / 60.0, ZIP_SPEED, MAX_SPEED);
		if (hold == null) {
			this.heading = pull;
			this.remaining = distance;
			player.setAttached(LAUNCHED, true);
			Net.effect(player.level(), Net.Effect.SHOCKWAVE, player.position().add(0.0, 0.1, 0.0), 4.5F, 0xFFB45A);
			Gravity.sound(player.level(), player.position(), Sounds.PUSH, 1.2F, 0.7F);
		} else {
			this.anchor = hold.pos;
			this.prey = target;
			this.patience = ZIP_TICKS + (int)distance;
			this.swing = target == null ? swoop(player, hold, airborne) : null;
			player.setAttached(ZIP_TO, hold.pos);
			Net.effect(player.level(), Net.Effect.SPARK, hold.pos, 1.4F, 0xFFB45A);
		}

		// A hop first, or the ground eats the speed. In the air, whatever speed there was carries over.
		Vec3 carried = airborne ? player.getDeltaMovement().scale(0.5) : Vec3.ZERO;
		Combat.fling(player, pull.scale(1.1).add(carried).add(0.0, airborne ? 0.05 : 0.3, 0.0));
		Net.effect(player.level(), Net.Effect.PULSE, eye.add(0.0, -0.3, 0.0), pull.scale(3.0), 0.7F, 0xB58CFF);
		Gravity.sound(player.level(), player.position(), Sounds.ZIP, 0.9F, isTap(ticks) ? 1.0F + player.getRandom().nextFloat() * 0.12F : 0.8F);
		Gravity.grant(player, "zip");
		return cost;
	}

	/** Undersides, and in mid-air also the sides of things, are swung past when the way through is clear. */
	private static @Nullable Vec3 swoop(final ServerPlayer player, final Hold hold, final boolean airborne) {
		Vec3 eye = player.getEyePosition();
		Vec3 flat = hold.pos.subtract(eye).multiply(1.0, 0.0, 1.0);
		if (hold.face == Direction.UP || hold.face != Direction.DOWN && !airborne || hold.pos.y < eye.y + 2.0 || flat.length() < 3.0) {
			return null;
		}

		Vec3 below = hold.pos.add(0.0, -Math.clamp((hold.pos.y - eye.y) * 0.5, 2.2, 7.0), 0.0);
		Vec3 beyond = below.add(flat.normalize().scale(3.0));
		return isClear(player, eye, below) && isClear(player, below, beyond) ? below : null;
	}

	private static boolean isClear(final ServerPlayer player, final Vec3 from, final Vec3 to) {
		return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
	}

	/** Dives at the ground if the player is high enough and looking down. */
	boolean meteor(final ServerPlayer player) {
		if (this.falling || player.onGround() || player.isPassenger() || player.isInWater() || player.getLookAngle().y > DIVE_LOOK || heightBelow(player) < MIN_HEIGHT) {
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

	/** Letting go of the button pulls out of the dive, unless the ground is already here. */
	void pullOut(final ServerPlayer player) {
		if (this.falling && !player.onGround() && heightBelow(player) > MIN_HEIGHT) {
			this.stop(player);
			Combat.fling(player, player.getDeltaMovement().scale(0.35));
		}
	}

	private static double heightBelow(final ServerPlayer player) {
		Vec3 feet = player.position();
		HitResult hit = player.level().clip(new ClipContext(feet, feet.add(0.0, -MIN_HEIGHT - 0.1, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : feet.distanceTo(hit.getLocation());
	}

	void tick(final ServerPlayer player, final Telekinesis hands) {
		if ((this.anchor != null || this.remaining > 0.0) && player.position().distanceTo(this.lastPosition) > 16.0) {
			// Teleported.
			this.stop(player);
		}

		if (this.charged >= 0) {
			if (!GauntletItem.isHolding(player) || !player.isAlive()) {
				this.uncharge(player);
			} else if (++this.charged % 10 == 0 && this.charged <= 120) {
				Gravity.sound(player.level(), player.position(), SoundEvents.NOTE_BLOCK_CHIME, 0.5F, 0.6F + this.charged * 0.011F);
			}
		}

		if (player.onGround() && this.anchor == null && this.remaining <= 0.0) {
			this.chained = false;
		}

		if (this.anchor != null || this.remaining > 0.0) {
			this.ram(player, hands);
		}

		if (this.remaining > 0.0) {
			this.soar(player);
		} else if (this.anchor != null) {
			this.pull(player, hands);
		} else if (this.falling) {
			this.fall(player, hands);
		} else {
			this.land(player);
		}
	}

	/** Shooting through the sky. Looking around steers. */
	private void soar(final ServerPlayer player) {
		FallGuard.protect(player, 300);
		player.resetFallDistance();
		double moved = player.position().distanceTo(this.lastPosition);
		this.stuck = moved < 0.12 && this.zipTicks > 8 ? this.stuck + 1 : 0;
		this.lastPosition = player.position();
		this.zipTicks++;
		this.remaining -= Math.max(0.5, moved);
		if (this.remaining <= 0.0 || this.stuck > 3 || player.isShiftKeyDown() || player.isPassenger() || player.isInWater()) {
			this.stop(player);
			Combat.fling(player, player.getDeltaMovement().scale(0.6));
			return;
		}

		this.heading = this.heading.lerp(player.getLookAngle(), 0.14).normalize();
		Vec3 way = this.heading;
		if (player.getY() > player.level().getMaxY() + 48 && way.y > 0.0) {
			way = way.multiply(1.0, 0.0, 1.0);
		}

		double speed = Math.min(this.brake(player, way), 1.0 + this.remaining * 0.1);
		Combat.fling(player, player.getDeltaMovement().lerp(way.scale(speed), 0.4));
	}

	/** Slows down for land that is still loading. */
	private double brake(final ServerPlayer player, final Vec3 way) {
		if (!isLoaded(player.level(), player.position().add(way.scale(24.0)))) {
			return 0.5;
		}

		return isLoaded(player.level(), player.position().add(way.scale(64.0))) ? this.topSpeed : Math.min(1.6, this.topSpeed);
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

		Vec3 to = (this.swing == null ? this.anchor : this.swing).subtract(player.getBoundingBox().getCenter());
		FallGuard.protect(player, 160);
		player.resetFallDistance();
		if (++this.zipTicks > this.patience || player.isShiftKeyDown() || player.isPassenger()) {
			this.stop(player);
			return;
		}

		if (this.prey != null && to.length() < 2.8) {
			Vec3 direction = to.normalize();
			this.smash(player, this.prey, direction);
			this.bounce(player, direction);
			return;
		}

		this.stuck = player.position().distanceTo(this.lastPosition) < 0.12 && this.zipTicks > 6 ? this.stuck + 1 : 0;
		this.lastPosition = player.position();
		if (this.swing != null && (to.length() < 2.5 || this.zipTicks > 5 && to.multiply(1.0, 0.0, 1.0).dot(player.getDeltaMovement()) < 0.0)) {
			// The bottom of the swing: up and out the other side, bending towards wherever they look next.
			Vec3 speed = player.getDeltaMovement().multiply(1.0, 0.0, 1.0);
			Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0);
			Vec3 out = speed.lerp(look.normalize().scale(speed.length()), 0.4);
			this.stop(player);
			Combat.fling(player, out.normalize().scale(Math.clamp(speed.length() * 1.1, 1.2, 2.4)).add(0.0, 0.75, 0.0));
			return;
		}

		if (this.prey == null && to.length() < 2.0 || this.stuck > 3) {
			// Pop up over the edge that was grabbed.
			Vec3 ahead = to.multiply(1.0, 0.0, 1.0);
			this.stop(player);
			Combat.fling(player, (ahead.lengthSqr() < 0.01 ? Vec3.ZERO : ahead.normalize().scale(0.35)).add(0.0, to.y < -1.0 ? 0.1 : 0.7, 0.0));
			return;
		}

		Vec3 way = to.normalize();
		double speed = Math.min(this.brake(player, way), 0.5 + to.length() * 0.35);
		// Swings turn softly, so they curve. Straight pulls snap to the line.
		Combat.fling(player, player.getDeltaMovement().lerp(way.scale(this.swing == null ? speed : Math.max(1.5, speed)), this.swing == null ? 0.65 : 0.28));
	}

	/** Arriving at someone at full tilt. The longer the run-up, the harder it hits, and whoever stands around them feels it too. */
	private void smash(final ServerPlayer player, final LivingEntity victim, final Vec3 direction) {
		ServerLevel level = player.level();
		Vec3 at = victim.getBoundingBox().getCenter();
		float power = (float)Math.min(1.0, player.position().distanceTo(this.zipFrom) / FULL_SMASH);
		float damage = (8.0F + power * 10.0F) * Mastery.power(Mastery.level(player));
		Combat.strike(player, victim, damage, Telekinesis.isImmovable(victim) ? Vec3.ZERO : direction.multiply(1.0, 0.0, 1.0).scale(1.4 + power * 1.2).add(0.0, 0.5 + power * 0.25, 0.0));
		Slam.start(player, victim.position().add(0.0, 0.1, 0.0), 3.0 + power * 3.5, damage * 0.5F, 0.4 + power * 0.25, 0xFFB45A, victim);
		Net.effect(level, Net.Effect.SPARK, at, 2.2F + power * 1.6F, 0xFFD27A);
		Net.effect(level, Net.Effect.PULSE, at, direction.scale(5.0), 1.0F + power, 0xFFD27A);
		Gravity.sound(level, at, Sounds.HIT, 1.4F, 0.95F - power * 0.2F);
		Gravity.sound(level, at, Sounds.SLAM, 0.6F + power * 0.6F, 1.25F - power * 0.25F);
		Combat.trick(player, "smash", 10 + (int)(power * 10.0F));
	}

	/** Smashes into whoever was aimed at, or happens to be in the way. */
	private void ram(final ServerPlayer player, final Telekinesis hands) {
		Vec3 step = player.position().subtract(this.lastPosition);
		if (step.length() < RAM_SPEED) {
			return;
		}

		AABB path = player.getBoundingBox().expandTowards(step.scale(-1.0)).inflate(0.6, 0.4, 0.6);
		for (LivingEntity victim : player.level().getEntitiesOfClass(LivingEntity.class, path, e -> Combat.canHurt(player, e) && !hands.held().contains(e))) {
			if (this.rammed.add(victim.getId())) {
				boolean arrived = victim == this.prey;
				this.smash(player, victim, step.normalize());
				if (arrived) {
					this.bounce(player, step.normalize());
					return;
				}
			}
		}
	}

	/** Off the target and up, ready for whatever comes next. */
	private void bounce(final ServerPlayer player, final Vec3 direction) {
		this.stop(player);
		Combat.fling(player, direction.multiply(-0.25, 0.0, -0.25).add(0.0, 0.8, 0.0));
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
		float power = Math.min(1.0F, blocks / 28.0F);
		int load = hands.held().size();
		Vec3 at = player.position().add(0.0, 0.1, 0.0);
		Combat.trick(player, "meteor", 10 + blocks / 4);
		Slam.start(player, at, 5.0 + power * 5.5 + load * 0.2, (6.0F + power * 12.0F + load * 1.2F) * Mastery.power(Mastery.level(player)), 0.7 + power * 0.4, 0xFF8A3D);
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
