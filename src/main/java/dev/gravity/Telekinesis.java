package dev.gravity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Everything one player is doing with their gauntlet right now. */
public final class Telekinesis {
	private static final Map<UUID, Telekinesis> ALL = new HashMap<>();
	/** Energy comes in cells: a push or a zip is one, and everything else is a part of one. */
	public static final int CELL = 40;
	public static final int CELLS = 5;
	private static final int MAX_ENERGY = CELL * CELLS;
	private static final float RECHARGE = 1.5F;
	/** Not spending any for a moment makes it come back twice as fast. */
	private static final int REST_TICKS = 15;
	private static final float REST = 2.0F;
	/** Landing hits pays for the next move. */
	private static final float HIT_ENERGY = 2.0F;
	private static final float MOST_HIT_ENERGY = CELL / 2.0F;
	/** Fills the singularity in about four minutes even without a fight. */
	private static final float TRICKLE = 0.02F;
	/** A button pressed this much too early still counts, as soon as it can. */
	private static final int EARLY_TICKS = 6;
	private static final int MAX_CHARGE = 100;
	private static final int PULSE_COST = CELL;
	private static final int GRACE_TICKS = 8;
	private static final int HEAT_TICKS = 100;
	private static final double PULSE_REACH = 8.0;
	/** How long a push keeps knocking things back, and how long until the next one if it met nothing. */
	private static final int PARRY_TICKS = 7;
	/** Underwater a push is a jet: cheap and quick enough to swim with. */
	private static final double JET_SPEED = 2.2;
	private static final int JET_COST = 20;
	private static final int JET_COOLDOWN = 8;
	private static final int JET_TICKS = 14;
	private static final int PUSH_COOLDOWN = 10;
	/** After a good one, everything bounces off from every side for a moment. */
	private static final int AUTO_PARRY_TICKS = 7;
	private static final float COUNTER = 0.6F;
	private static final float KILL_ENERGY = 60.0F;
	/** Set while a hit is on its way back, so that two people cannot bat the same one to and fro forever. */
	private static boolean countering;

	/** Ids of everything a player holds, shared with everyone nearby so their clients can draw the beams. */
	public static final AttachmentType<List<Integer>> HELD_IDS = AttachmentRegistry.create(
		Gravity.id("held"), b -> b.syncWith(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.all())
	);

	/** Attachments must exist before anyone connects, or their clients are never told about them. */
	static void init() {
	}

	private final List<Entity> held = new ArrayList<>();
	private final Map<Entity, Integer> lastTouched = new HashMap<>();
	private final Style style = new Style();
	private final Map<UUID, Mastery.Lesson> lessons = new HashMap<>();
	final Moves moves = new Moves();
	private Stance stance = Stance.ORBIT;
	private float energy = MAX_ENERGY;
	private float charge;
	private int rested;
	private @Nullable Early early;
	private int throwCooldown;
	private int pushCooldown;
	private int parryTicks;
	private int jetTicks;
	private Vec3 jet = Vec3.ZERO;
	private int autoParryTicks;
	private int barrage = -1;
	private final Set<Integer> served = new HashSet<>();
	private int slamCooldown;
	private int emptyHanded;
	private int heatTicks;
	private @Nullable GravityBlock board;
	private static final double THRUST = 0.026;
	private static final double DRAG = 0.975;
	/** Speed gained by pointing straight down, and lost pointing straight up. */
	private static final double SLOPE = 0.048;
	private static final double MAX_BOARD_SPEED = 1.9;
	/** Slower than this, the board starts to sink. */
	private static final double LIFT_SPEED = 0.5;
	private static final double CRASH_SPEED = 0.95;
	private Vec3 boardVelocity = Vec3.ZERO;
	private Vec3 boardHeading = Vec3.ZERO;
	private double boardSpeed;
	private @Nullable Vec3 hammer;
	private Vec3 hammerVelocity = Vec3.ZERO;
	private Net.@Nullable Hud lastHud;

	/** A button that was pressed a moment too soon. */
	private record Early(Net.Button button, int charged, int left) {
	}

	private Telekinesis() {
	}

	public static Telekinesis of(final ServerPlayer player) {
		return ALL.computeIfAbsent(player.getUUID(), id -> new Telekinesis());
	}

	static void tickAll(final MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Telekinesis state = ALL.get(player.getUUID());
			if (state != null || GauntletItem.isHolding(player)) {
				(state == null ? of(player) : state).tick(player);
			}
		}
	}

	static void forget(final ServerPlayer player) {
		Telekinesis state = ALL.remove(player.getUUID());
		if (state != null) {
			state.releaseAll(player);
		}
	}

	static void clear() {
		ALL.clear();
	}

	public List<Entity> held() {
		return List.copyOf(this.held);
	}

	public Stance stance() {
		return this.stance;
	}

	public float energy() {
		return this.energy;
	}

	public float charge() {
		return this.charge;
	}

	public Style style() {
		return this.style;
	}

	public Moves moves() {
		return this.moves;
	}

	public boolean isSurfing() {
		return this.board != null;
	}

	/** Damage dealt fills the singularity and earns mastery. */
	void reward(final ServerPlayer player, final LivingEntity victim, final float dealt, final boolean killed) {
		int level = Mastery.level(player);
		this.style.hit(player, dealt, killed);
		this.charge = Math.min(MAX_CHARGE, this.charge + dealt * 0.8F * Mastery.appetite(level));
		Mastery.learn(player, victim, dealt, killed, this.lessons);
		this.energy = Math.min(MAX_ENERGY, this.energy + Math.min(MOST_HIT_ENERGY, dealt * HIT_ENERGY));
		if (killed) {
			this.energy = Math.min(MAX_ENERGY, this.energy + (level == Mastery.MAX ? MAX_ENERGY : KILL_ENERGY));
		}
	}

	public void press(final ServerPlayer player, final Net.Button button) {
		if (!GauntletItem.isHolding(player) || !player.isAlive() || player.isSpectator()) {
			return;
		}

		this.act(player, button, button == Net.Button.ZIP ? this.moves.release(player) : 0, EARLY_TICKS);
	}

	/** Takes energy for a move. Without enough of it, the move waits if that is only a matter of moments. */
	private boolean spend(final ServerPlayer player, final int cost, final Early again) {
		if (this.energy >= cost) {
			this.energy -= cost;
			this.rested = 0;
			return true;
		}

		if (again.left > 0 && this.board == null && this.energy + this.recharge(player) * again.left >= cost) {
			this.early = again;
		} else {
			Combat.deny(player);
		}

		return false;
	}

	private float recharge(final ServerPlayer player) {
		return (RECHARGE * (this.rested > REST_TICKS ? REST : 1.0F) + 0.3F * this.style.rank()) * Mastery.recharge(Mastery.level(player));
	}

	private void act(final ServerPlayer player, final Net.Button button, final int charged, final int left) {
		int level = Mastery.level(player);
		Early again = new Early(button, charged, left - 1);
		this.early = null;
		switch (button) {
			case THROW -> {
				if (this.throwCooldown > 0 || this.held.isEmpty() && this.pushCooldown > 0) {
					this.early = left > 0 ? again : null;
				} else {
					this.throwCooldown = 2;
					if (this.held.isEmpty()) {
						if (!this.breakOut(player, again)) {
							this.pulse(player, again);
						}
					} else {
						this.throwOne(player, 0.0, this.target(player));
					}
				}
			}
			case THROW_ALL -> {
				if (this.throwCooldown <= 0 && !this.held.isEmpty()) {
					this.barrage = 0;
					this.served.clear();
				}
			}
			case STANCE -> {
				Stance next = this.stance.next(level);
				if (next == this.stance) {
					locked(player);
				} else {
					this.stance = next;
					this.hammer = null;
					Gravity.sound(player.level(), player.position(), SoundEvents.BEACON_POWER_SELECT, 0.5F, 1.2F + next.ordinal() * 0.25F);
				}
			}
			case ZIP -> {
				int cost = this.moves.zip(player, this, charged);
				if (cost == Moves.SHORT) {
					this.spend(player, this.moves.price(), again);
				} else if (cost > 0) {
					this.spend(player, cost, again);
				}
			}
			case DIVE -> this.moves.meteor(player);
			case DIVE_END -> this.moves.pullOut(player);
			case ZIP_CHARGE -> this.moves.charge(player);
			case ZIP_CANCEL -> this.moves.uncharge(player);
			case SURF -> {
				if (this.board != null) {
					player.stopRiding();
				} else if (level < Mastery.SURF) {
					locked(player);
				} else {
					this.surf(player);
				}
			}
			case SINGULARITY -> {
				if (level < Mastery.SINGULARITY) {
					locked(player);
				} else if (this.charge < MAX_CHARGE && !player.isCreative()) {
					Combat.deny(player);
				} else {
					this.charge = 0.0F;
					Singularity.open(player);
				}
			}
		}
	}

	private static void locked(final ServerPlayer player) {
		Combat.deny(player);
		Gravity.sound(player.level(), player.position(), SoundEvents.DISPENSER_FAIL, 0.4F, 1.4F);
	}

	// ---------------------------------------------------------------- grabbing

	/** Grabs whatever the player is looking at. Holding the button calls this several times a second. */
	public void grab(final ServerPlayer player) {
		int level = Mastery.level(player);
		this.vacuum(player);
		if (this.held.size() + (this.board == null ? 0 : 1) >= Mastery.slots(level)) {
			return;
		}

		double reach = 14.0 + level;
		Entity target = this.findTarget(player, reach);
		if (target == null) {
			BlockHitResult hit = player.level().clip(
				new ClipContext(player.getEyePosition(), player.getEyePosition().add(player.getLookAngle().scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)
			);
			if (hit.getType() != HitResult.Type.BLOCK) {
				return;
			}

			BlockPos pos = hit.getBlockPos();
			BlockState state = player.level().getBlockState(pos);
			if (!GravityBlock.canLift(player, pos, state, Mastery.strength(level))) {
				if (state.getDestroySpeed(player.level(), pos) > Mastery.strength(level)) {
					Combat.deny(player);
				}

				return;
			}

			target = GravityBlock.lift(player.level(), pos, state);
			Net.effect(player.level(), Net.Effect.RIP, Vec3.atCenterOf(pos), 1.0F, BlockPowers.of(state).color());
		}

		this.take(player, target);
	}

	private void take(final ServerPlayer player, final Entity target) {
		for (Telekinesis other : ALL.values()) {
			if (other.held.remove(target) && other != this) {
				Combat.trick(player, "yoink", 5);
			}
		}

		Flight.cancel(target);
		target.stopRiding();
		this.held.add(target);
		if (target instanceof GravityBlock block) {
			block.take(player, GravityBlock.Mode.HELD);
			if (block.heat() > 0) {
				this.heatTicks = HEAT_TICKS;
			}
		} else if (target instanceof Projectile projectile) {
			projectile.setOwner(player);
			projectile.setNoGravity(true);
			projectile.setDeltaMovement(Vec3.ZERO);
			Combat.trick(player, "caught", 5);
			Gravity.grant(player, "caught");
		} else if (target instanceof Player victim) {
			Fair.grabbed(victim);
		}

		boolean caught = target instanceof Projectile || target instanceof GravityBlock block && block.heat() > 0;
		// Each extra thing in the pile chimes a little higher.
		Gravity.sound(player.level(), target.position(), caught ? Sounds.CATCH : Sounds.GRAB, 0.8F, 0.88F + this.held.size() * 0.04F);
	}

	private @Nullable Entity findTarget(final ServerPlayer player, final double reach) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity entity : player.level().getEntities(player, player.getBoundingBox().expandTowards(look.scale(reach)).inflate(3.0), e -> this.canHold(player, e))) {
			Vec3 to = entity.getBoundingBox().getCenter().subtract(eye);
			double distance = to.length();
			double angle = Math.acos(Math.clamp(to.dot(look) / Math.max(0.01, distance), -1.0, 1.0));
			// Things flying at you are hard to click on, so catching them is generous.
			boolean flying = entity instanceof Projectile || entity instanceof GravityBlock block && block.mode() == GravityBlock.Mode.THROWN;
			double allowed = Math.atan2(Math.max(entity.getBbWidth(), entity.getBbHeight()) * 0.55, distance) + (flying ? 0.22 : 0.02);
			if (distance < reach && angle < allowed && angle + distance * 0.01 < bestScore && player.hasLineOfSight(entity)) {
				best = entity;
				bestScore = angle + distance * 0.01;
			}
		}

		return best;
	}

	private boolean canHold(final ServerPlayer player, final Entity entity) {
		if (!entity.isAlive() || this.held.contains(entity) || entity == player.getVehicle() || entity.hasPassenger(player)) {
			return false;
		}

		if (entity instanceof GravityBlock block) {
			return block.mode() == GravityBlock.Mode.THROWN || block.mode() == GravityBlock.Mode.HELD;
		}

		if (entity instanceof Player friend) {
			return (!friend.isShiftKeyDown() || Fair.isFoe(player, friend)) && !friend.getAbilities().flying && !friend.isSpectator() && Fair.canGrab(player, friend);
		}

		return isCatchable(entity) || entity instanceof PrimedTnt || entity instanceof FallingBlockEntity || entity instanceof LivingEntity && !isImmovable(entity);
	}

	static boolean isImmovable(final Entity entity) {
		return entity instanceof EnderDragon || entity instanceof WitherBoss || entity instanceof Warden || entity instanceof ArmorStand;
	}

	private static boolean isCatchable(final Entity entity) {
		return (entity instanceof AbstractArrow || entity instanceof AbstractHurtingProjectile || entity instanceof ThrowableItemProjectile)
			&& entity.getDeltaMovement().lengthSqr() > 0.01;
	}

	/** Loose items fly to your hand while you sweep the beam over them. */
	private void vacuum(final ServerPlayer player) {
		Vec3 look = player.getLookAngle();
		AABB area = player.getBoundingBox().expandTowards(look.scale(10.0)).inflate(2.0);
		for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, area)) {
			Vec3 to = item.position().subtract(player.getEyePosition());
			if (to.normalize().dot(look) > 0.85) {
				item.setDeltaMovement(to.normalize().scale(-0.8).add(0.0, 0.12, 0.0));
				item.needsSync = true;
				item.syncVelocity = true;
			}
		}
	}

	// ---------------------------------------------------------------- throwing

	/** The velocity that carries a block from one point to another at the given speed, allowing for its drop. */
	static Vec3 lob(final Vec3 from, final Vec3 to, final double speed) {
		Vec3 path = to.subtract(from);
		double ticks = Math.max(1.0, path.length() / speed);
		return path.scale(1.0 / ticks).add(0.0, GravityBlock.GRAVITY * (ticks + 1.0) * 0.5, 0.0);
	}

	private void throwOne(final ServerPlayer player, final double spread, final @Nullable LivingEntity target) {
		Entity entity = this.held.removeLast();
		// A throw on the run gets the run on top.
		double run = Math.clamp(player.getKnownMovement().dot(player.getLookAngle()) * 0.4, 0.0, 1.0);
		double speed = (2.3 + 0.07 * Mastery.level(player)) * (1.0 + 0.04 * this.style.rank()) + run;
		Vec3 eye = player.getEyePosition();
		Vec3 aim = aimAt(player, target);
		Vec3 center = entity.getBoundingBox().getCenter();
		if (!(entity instanceof LivingEntity) && !player.level().noCollision(entity, entity.getBoundingBox().deflate(0.05))) {
			// Held blocks pass through walls. Thrown ones do not, so start from somewhere open.
			Vec3 start = eye.add(player.getLookAngle().scale(0.8));
			entity.setPos(start.x, start.y - entity.getBbHeight() / 2.0, start.z);
			center = start;
		}

		Vec3 velocity = lob(center, aim, speed);
		if (spread > 0.0) {
			velocity = velocity.add(player.getRandom().triangle(0.0, spread * speed), player.getRandom().triangle(0.0, spread * speed * 0.6), player.getRandom().triangle(0.0, spread * speed));
		}

		if (entity instanceof GravityBlock block) {
			block.launch(player, velocity);
			block.seek(target);
		} else if (entity instanceof Projectile projectile) {
			projectile.setNoGravity(false);
			projectile.setOwner(player);
			Combat.fling(projectile, aim.subtract(center).normalize().scale(3.0));
		} else {
			if (entity instanceof Player friend) {
				Fair.released(player, friend);
			}

			Flight.start(entity, player, velocity.scale(0.92));
		}

		Net.effect(player.level(), Net.Effect.PULSE, center, velocity.normalize().scale(1.5), 0.7F, 0xB58CFF);
		Gravity.sound(player.level(), player.position(), Sounds.THROW, 0.9F, 0.94F + player.getRandom().nextFloat() * 0.12F);
	}

	private @Nullable LivingEntity target(final ServerPlayer player) {
		return Aim.best(player, Aim.REACH, Aim.CONE, e -> Combat.canHurt(player, e) && !this.held.contains(e));
	}

	private static Vec3 aimAt(final ServerPlayer player, final @Nullable LivingEntity target) {
		Vec3 eye = player.getEyePosition();
		if (target != null) {
			// Lead the target by roughly the flight time.
			Vec3 at = target.getBoundingBox().getCenter();
			return at.add(target.getDeltaMovement().multiply(1.0, 0.0, 1.0).scale(at.distanceTo(eye) / 2.6));
		}

		return player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(72.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
	}

	/** Anyone being held can blast themselves free, if they have a gauntlet with some energy left. */
	private boolean breakOut(final ServerPlayer player, final Early again) {
		for (ServerPlayer holder : player.level().players()) {
			Telekinesis grip = ALL.get(holder.getUUID());
			if (holder == player || grip == null || !grip.held.contains(player)) {
				continue;
			}

			if (!this.spend(player, PULSE_COST, again)) {
				return true;
			}

			this.throwCooldown = 6;
			grip.held.remove(player);
			release(holder, player);
			Vec3 away = holder.position().subtract(player.position()).multiply(1.0, 0.0, 1.0).normalize();
			if (Combat.canHurt(player, holder)) {
				Combat.strike(player, holder, 4.0F * Mastery.power(Mastery.level(player)), away.scale(1.1).add(0.0, 0.4, 0.0));
			}

			Combat.fling(player, away.scale(-0.4).add(0.0, 0.5, 0.0));
			Net.effect(player.level(), Net.Effect.SPARK, player.getBoundingBox().getCenter(), 2.4F, 0xFFFFFF);
			Net.effect(player.level(), Net.Effect.SHOCKWAVE, player.position().add(0.0, 0.1, 0.0), 2.5F, 0xB58CFF);
			Gravity.sound(player.level(), player.position(), Sounds.PUSH, 1.0F, 1.2F);
			Combat.trick(player, "break_out", 10);
			return true;
		}

		return false;
	}

	/** A boomerang landing back in the hand. */
	boolean reclaim(final ServerPlayer player, final Entity entity) {
		if (!GauntletItem.isHolding(player) || this.held.size() >= Mastery.slots(Mastery.level(player))) {
			return false;
		}

		this.take(player, entity);
		return true;
	}

	/** Empty hands still push: shove a crowd, bat something back, or aim down and leap. */
	private void pulse(final ServerPlayer player, final Early again) {
		boolean underwater = player.isUnderWater() && !player.isPassenger();
		if (!this.spend(player, underwater ? JET_COST : PULSE_COST, again)) {
			return;
		}

		this.throwCooldown = 6;
		this.pushCooldown = underwater ? JET_COOLDOWN : PUSH_COOLDOWN;
		this.parryTicks = PARRY_TICKS;
		ServerLevel level = player.level();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		for (Entity entity : level.getEntities(player, player.getBoundingBox().inflate(PULSE_REACH), Entity::isAlive)) {
			Vec3 to = entity.getBoundingBox().getCenter().subtract(eye);
			if (to.length() > PULSE_REACH || to.normalize().dot(look) < 0.6 || !player.hasLineOfSight(entity)) {
				continue;
			}

			if (entity instanceof GravityBlock block && block.mode() == GravityBlock.Mode.THROWN) {
				if (!this.sendBack(player, block)) {
					block.launch(player, look.scale(2.6).add(0.0, 0.1, 0.0));
				}
			} else if (isCatchable(entity) && entity instanceof Projectile projectile) {
				projectile.setOwner(player);
				Combat.fling(projectile, look.scale(2.5));
				Combat.trick(player, "return", 5);
			} else if (entity instanceof LivingEntity victim && Combat.canHurt(player, victim)) {
				Combat.strike(player, victim, 2.0F * Mastery.power(Mastery.level(player)), isImmovable(victim) ? Vec3.ZERO : look.scale(1.2).add(0.0, 0.4, 0.0));
			} else if (entity instanceof ItemEntity) {
				Combat.fling(entity, look.scale(0.8));
			}
		}

		if (underwater) {
			// Water pushes back: off you go the other way.
			this.jet = look.scale(-1.0);
			this.jetTicks = JET_TICKS;
			Combat.fling(player, this.jet.scale(JET_SPEED));
			level.sendParticles(ParticleTypes.BUBBLE, eye.x + look.x, eye.y + look.y - 0.3, eye.z + look.z, 30, 0.25, 0.25, 0.25, 0.4);
			Gravity.sound(level, player.position(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.6F, 1.3F);
		} else if (look.y < -0.6 && level.clip(new ClipContext(eye, eye.add(look.scale(6.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.BLOCK) {
			Vec3 moving = player.getKnownMovement();
			Moves.coast(player, new Vec3(moving.x * 1.5 - look.x * 1.3, -look.y * 1.15, moving.z * 1.5 - look.z * 1.3));
			FallGuard.protect(player, 100);
			Net.effect(level, Net.Effect.SHOCKWAVE, player.position().add(0.0, 0.1, 0.0), 2.5F, 0xB58CFF);
		}

		Net.effect(level, Net.Effect.PULSE, eye.add(look.scale(0.6)).add(0.0, -0.25, 0.0), look.scale(PULSE_REACH), 1.0F, 0xB58CFF);
		Gravity.sound(level, player.position(), Sounds.PUSH, 0.9F, 1.0F);
	}

	/** Bubbles start out ahead and stream back past the player, thinning out as the boost does. */
	private void bubbles(final ServerPlayer player) {
		if (this.jetTicks <= 0) {
			return;
		}

		this.jetTicks--;
		if (!player.isInWater()) {
			this.jetTicks = 0;
			return;
		}

		Vec3 from = player.getBoundingBox().getCenter().add(this.jet.scale(4.0));
		Vec3 past = this.jet.scale(-3.0);
		for (int i = 0; i < 6 + this.jetTicks * 2; i++) {
			// A count of zero makes the spread a velocity instead.
			Vec3 at = from.add(player.getRandom().triangle(0.0, 2.2), player.getRandom().triangle(0.0, 2.2), player.getRandom().triangle(0.0, 2.2));
			player.level().sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z, 0, past.x, past.y, past.z, 1.0);
		}
	}

	/** Straight back at whoever threw it, hotter than it came. */
	private boolean sendBack(final ServerPlayer player, final GravityBlock block) {
		Entity sender = block.getOwner();
		if (sender == null || sender == player) {
			return false;
		}

		block.launch(player, lob(block.center(), sender.getBoundingBox().getCenter(), 2.9));
		block.seek(sender);
		this.parried(player, block.center());
		return true;
	}

	/** A push meets throws for a moment longer than it takes, so being a touch early still counts. */
	private void parryThrows(final ServerPlayer player) {
		if (this.parryTicks <= 0 && this.autoParryTicks <= 0) {
			return;
		}

		for (GravityBlock block : player.level().getEntitiesOfClass(GravityBlock.class, player.getBoundingBox().inflate(4.0), b -> b.mode() == GravityBlock.Mode.THROWN)) {
			Vec3 to = block.center().subtract(player.getBoundingBox().getCenter());
			if (block.getDeltaMovement().dot(to) < 0.0 && this.guards(player, block.center())) {
				this.sendBack(player, block);
			}
		}
	}

	private boolean guards(final ServerPlayer player, final Vec3 from) {
		return this.autoParryTicks > 0 || this.parryTicks > 0 && from.subtract(player.getEyePosition()).normalize().dot(player.getLookAngle()) > 0.35;
	}

	/** The push is ready again at once and cost nothing. */
	private void parried(final ServerPlayer player, final Vec3 at) {
		if (this.parryTicks > 0) {
			this.parryTicks = 0;
			this.autoParryTicks = AUTO_PARRY_TICKS;
			this.pushCooldown = 0;
			this.energy = Math.min(MAX_ENERGY, this.energy + (player.isUnderWater() ? JET_COST : PULSE_COST));
		}

		Net.effect(player.level(), Net.Effect.SPARK, at, 2.2F, 0xFFFFFF);
		Gravity.sound(player.level(), at, Sounds.CATCH, 1.0F, 1.3F);
		Combat.trick(player, "parry", 12);
	}

	/** Meeting any hit with a well-timed push undoes it, and gives most of it back. Returns whether that happened. */
	static boolean deflect(final ServerPlayer player, final @Nullable Entity attacker, final float damage) {
		Telekinesis state = ALL.get(player.getUUID());
		if (countering || state == null || attacker == null || attacker == player || !player.isAlive() || !state.guards(player, attacker.getBoundingBox().getCenter())) {
			return false;
		}

		Vec3 away = attacker.position().subtract(player.position()).multiply(1.0, 0.0, 1.0).normalize();
		state.parried(player, player.getEyePosition().add(away.scale(0.8)));
		if (Combat.canHurt(player, attacker) && attacker instanceof LivingEntity foe) {
			countering = true;
			try {
				boolean near = attacker.distanceToSqr(player) < 36.0 && !isImmovable(attacker);
				Combat.strike(player, foe, damage * COUNTER, near ? away.scale(1.1).add(0.0, 0.45, 0.0) : Vec3.ZERO);
			} finally {
				countering = false;
			}
		}

		return true;
	}

	public void releaseAll(final ServerPlayer player) {
		for (Entity entity : this.held) {
			release(player, entity);
		}

		this.held.clear();
		this.barrage = -1;
		if (this.board != null) {
			player.stopRiding();
			this.board.launch(player, Vec3.ZERO);
			this.board = null;
		}

		this.shareHeld(player);
	}

	private static void release(final ServerPlayer player, final Entity entity) {
		if (entity.isRemoved()) {
			return;
		}

		if (entity instanceof GravityBlock block) {
			block.launch(player, Vec3.ZERO);
		} else if (entity instanceof Projectile) {
			entity.setNoGravity(false);
		} else {
			Combat.fling(entity, Vec3.ZERO);
			if (entity instanceof Player friend) {
				Fair.released(player, friend);
				FallGuard.protect(friend, 80);
			}
		}
	}

	// ---------------------------------------------------------------- every tick

	private void tick(final ServerPlayer player) {
		this.throwCooldown--;
		this.pushCooldown--;
		this.style.tick();
		this.slamCooldown--;
		boolean ready = GauntletItem.isHolding(player) && player.isAlive() && !player.isSpectator();
		this.emptyHanded = ready ? 0 : this.emptyHanded + 1;
		if (this.emptyHanded > (player.isAlive() ? GRACE_TICKS : 0)) {
			if (this.moves.isZipping() || this.moves.isMeteor()) {
				this.moves.stop(player);
			}

			if (!this.held.isEmpty() || this.board != null) {
				this.releaseAll(player);
			}

			return;
		}

		if (ready) {
			Gravity.awaken(player);
		}

		this.rested++;
		if (this.early != null) {
			Early now = this.early;
			this.early = null;
			if (ready) {
				this.act(player, now.button, now.charged, now.left);
			}
		}

		if (this.heatTicks > 0 && --this.heatTicks == 0) {
			this.held.forEach(e -> {
				if (e instanceof GravityBlock block) {
					block.cool();
				}
			});
		}

		this.held.removeIf(e -> {
			boolean lost = !e.isAlive()
				|| e.level() != player.level()
				|| e.distanceToSqr(player) > 40.0 * 40.0
				|| e instanceof Player friend && (friend.isSpectator() || Fair.breaksFree(player, friend));
			if (lost) {
				release(player, e);
			}

			return lost;
		});
		this.parryThrows(player);
		this.bubbles(player);
		this.parryTicks--;
		this.autoParryTicks--;
		this.steer(player);
		this.moves.tick(player, this);
		this.unload(player);
		if (this.board == null) {
			this.energy = Math.min(MAX_ENERGY, this.energy + this.recharge(player));
		}

		if (Mastery.level(player) >= Mastery.SINGULARITY) {
			this.charge = Math.min(MAX_CHARGE, this.charge + TRICKLE);
		}

		if (player.isCreative()) {
			this.energy = MAX_ENERGY;
			this.charge = MAX_CHARGE;
		}

		this.arrange(player);
		if (!this.held.isEmpty()) {
			switch (this.formation()) {
				case ORBIT -> this.orbit(player);
				case HAMMER -> {
					if (!this.moves.isMeteor()) {
						this.swing(player);
					}
				}
				case WALL -> this.shield(player);
			}
		}

		if (player.tickCount % 100 == 0) {
			this.lastTouched.values().removeIf(at -> player.tickCount - at > 100);
		}

		this.shareHeld(player);
		this.sendHud(player);
	}

	/** Everything bunches up in front during a dive. */
	private Stance formation() {
		return this.moves.isMeteor() ? Stance.HAMMER : this.stance;
	}

	/** Throwing everything is a burst, one a tick, dealt out over every target in view. */
	private void unload(final ServerPlayer player) {
		if (this.barrage < 0) {
			return;
		}

		if (this.held.isEmpty()) {
			this.barrage = -1;
			this.throwCooldown = 8;
			return;
		}

		List<LivingEntity> targets = Aim.all(player, Aim.REACH, 0.5, e -> Combat.canHurt(player, e) && !this.held.contains(e) && (e instanceof Enemy || e instanceof Player || !(e instanceof Mob)));
		if (targets.isEmpty()) {
			this.throwOne(player, this.barrage == 0 ? 0.0 : 0.07, this.target(player));
		} else {
			// One each before anyone gets seconds.
			LivingEntity next = targets.stream().filter(e -> !this.served.contains(e.getId())).findFirst().orElse(null);
			if (next == null) {
				this.served.clear();
				next = targets.getFirst();
			}

			this.served.add(next.getId());
			this.throwOne(player, 0.0, next);
		}

		this.barrage++;
	}

	/** Sets off any TNT being carried. */
	void detonate(final ServerPlayer player) {
		for (Entity entity : List.copyOf(this.held)) {
			if (entity instanceof GravityBlock block && block.getBlockState().is(Blocks.TNT)) {
				this.held.remove(entity);
				block.power().burst().apply(block.impact(player.level(), player, null, 6.0F, Vec3.ZERO));
			}
		}
	}

	private void arrange(final ServerPlayer player) {
		int count = this.held.size();
		Vec3 eye = player.getEyePosition();
		for (int i = 0; i < count; i++) {
			Entity entity = this.held.get(i);
			Vec3 target = eye.add(this.formation().offset(player, eye, player.getYRot(), player.getXRot(), i, count, player.level().getGameTime()));
			Vec3 center = entity.getBoundingBox().getCenter();
			entity.resetFallDistance();
			if (entity instanceof GravityBlock block) {
				block.control();
				block.setSlot(this.formation(), i, count);
				block.setCenter(center.lerp(target, 0.6));
				block.setYRot(player.getYRot());
			} else if (entity instanceof Projectile) {
				Vec3 at = center.lerp(target, 0.6);
				entity.setPos(at.x, at.y - entity.getBbHeight() / 2.0, at.z);
				entity.needsSync = true;
			} else {
				// Living things keep their own collision, so pull them instead of placing them.
				Vec3 away = target.subtract(eye).multiply(1.0, 0.0, 1.0).normalize().scale(entity.getBbWidth() * 0.5);
				Vec3 pull = target.add(away).subtract(center).scale(0.4);
				entity.setDeltaMovement(pull.lengthSqr() > 4.0 ? pull.normalize().scale(2.0) : pull);
				entity.needsSync = true;
				if (entity instanceof Mob mob) {
					mob.setTarget(null);
				} else if (entity instanceof Player friend) {
					friend.syncVelocity = true;
					FallGuard.protect(friend, 60);
				}
			}
		}
	}

	/** True at most once every {@code ticks} for each victim, so contact damage does not turn into a blender. */
	private boolean touch(final ServerPlayer player, final Entity victim, final int ticks) {
		Integer last = this.lastTouched.get(victim);
		if (last != null && player.tickCount - last < ticks) {
			return false;
		}

		this.lastTouched.put(victim, player.tickCount);
		return true;
	}

	private void orbit(final ServerPlayer player) {
		int level = Mastery.level(player);
		for (Projectile projectile : this.incoming(player, 4.0)) {
			if (this.held.size() < Mastery.slots(level)) {
				this.take(player, projectile);
			} else {
				Combat.fling(projectile, projectile.getDeltaMovement().scale(-0.9));
				projectile.setOwner(player);
			}
		}

		for (Entity entity : List.copyOf(this.held)) {
			if (!(entity instanceof GravityBlock block)) {
				continue;
			}

			Power power = block.power();
			for (LivingEntity victim : player.level().getEntitiesOfClass(LivingEntity.class, block.getBoundingBox().inflate(0.25), e -> this.isFoe(player, e))) {
				if (this.touch(player, victim, 10)) {
					float damage = (1.0F + power.damage() * 0.25F) * Mastery.power(level);
					Vec3 away = victim.position().subtract(player.position()).multiply(1.0, 0.0, 1.0).normalize().scale(0.55);
					Combat.strike(player, victim, damage, away.add(0.0, 0.22, 0.0));
					Net.effect(player.level(), Net.Effect.SPARK, block.center(), 0.8F, power.color());
					Gravity.sound(player.level(), block.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F, 0.9F);
					power.hit().apply(block.impact(player.level(), player, victim, damage, away));
				}
			}
		}
	}

	/** Passive contact only bothers things that deserve it; swinging and throwing hit anything. */
	private boolean isFoe(final ServerPlayer player, final LivingEntity entity) {
		return Combat.canHurt(player, entity) && !this.held.contains(entity) && (entity instanceof Enemy || entity instanceof Mob mob && mob.getTarget() == player);
	}

	private List<Projectile> incoming(final ServerPlayer player, final double radius) {
		Vec3 middle = player.getBoundingBox().getCenter();
		return player.level().getEntitiesOfClass(
			Projectile.class,
			player.getBoundingBox().inflate(radius + 3.0),
			p -> {
				if (!isCatchable(p) || p.getOwner() == player || this.held.contains(p)) {
					return false;
				}

				// Arrows cover several blocks a tick, so look at where it is about to be.
				Vec3 to = middle.subtract(p.position());
				return p.getDeltaMovement().dot(to) > 0.0 && to.length() - p.getDeltaMovement().length() < radius;
			}
		);
	}

	private void swing(final ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 target = eye.add(this.stance.hammerHead(player, eye, player.getYRot(), player.getXRot()));
		if (this.hammer == null) {
			this.hammer = target;
			this.hammerVelocity = Vec3.ZERO;
			return;
		}

		Vec3 before = this.hammer;
		Vec3 lastVelocity = this.hammerVelocity;
		this.hammer = before.lerp(target, 0.6);
		this.hammerVelocity = this.hammer.subtract(before);
		double speed = this.hammerVelocity.length();
		float mass = 0.0F;
		for (Entity entity : this.held) {
			mass += entity instanceof GravityBlock block ? 0.6F + block.power().damage() * 0.22F : 0.6F + MobPowers.of(entity).damage() * 0.2F;
		}

		float power = Mastery.power(Mastery.level(player));
		boolean grounded = target.distanceTo(eye) < Stance.hammerReach(player) - 0.1;
		if (grounded && this.slamCooldown <= 0 && Math.min(lastVelocity.y, this.hammerVelocity.y) < -0.62) {
			this.slamCooldown = 14;
			double radius = 2.8 + this.held.size() * 0.3;
			Slam.start(player, target, radius * 1.4, (4.0F + mass * 1.1F) * power, 0.75, 0xFFD27A);
			this.detonate(player);
			BlockPos below = BlockPos.containing(target.x, target.y - 0.6, target.z);
			player.level().levelEvent(2001, below, net.minecraft.world.level.block.Block.getId(player.level().getBlockState(below)));
			Gravity.sound(player.level(), target, Sounds.SLAM, 1.0F, 1.0F);
			Gravity.grant(player, "slam");
			return;
		}

		if (speed < 0.5) {
			return;
		}

		double size = 0.9 + this.held.size() * 0.08;
		AABB path = AABB.ofSize(before, size * 2.0, size * 2.0, size * 2.0).expandTowards(this.hammerVelocity);
		for (LivingEntity victim : player.level().getEntitiesOfClass(LivingEntity.class, path, e -> Combat.canHurt(player, e) && !this.held.contains(e))) {
			if (this.touch(player, victim, 9)) {
				float damage = (2.0F + mass) * (float)Math.min(2.2, speed) * power;
				Combat.strike(player, victim, damage, this.hammerVelocity.normalize().scale(Math.min(1.8, 0.5 + speed * 0.6)).add(0.0, 0.3, 0.0));
				Vec3 at = victim.getBoundingBox().getCenter();
				Net.effect(player.level(), Net.Effect.SPARK, at, 1.0F + damage * 0.05F, 0xFFD27A);
				Gravity.sound(player.level(), at, Sounds.HIT, 1.0F, 0.92F);
				for (Entity entity : List.copyOf(this.held)) {
					if (entity instanceof GravityBlock block) {
						block.power().hit().apply(block.impact(player.level(), player, victim, damage * 0.3F, this.hammerVelocity));
						break;
					}
				}
			}
		}
	}

	private void shield(final ServerPlayer player) {
		Vec3 look = player.getLookAngle();
		for (Projectile projectile : this.incoming(player, 4.5)) {
			// Only what is coming at the front of the wall.
			if (projectile.position().subtract(player.getEyePosition()).normalize().dot(look) > 0.35) {
				projectile.setOwner(player);
				Combat.fling(projectile, look.scale(Math.max(1.2, projectile.getDeltaMovement().length())));
				Net.effect(player.level(), Net.Effect.SPARK, projectile.position(), 0.9F, 0x8FE9FF);
				Gravity.sound(player.level(), projectile.position(), SoundEvents.SHIELD_BLOCK, 0.8F, 1.1F);
				Combat.trick(player, "return", 5);
			}
		}

		for (Entity entity : this.held) {
			for (LivingEntity mob : player.level().getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(0.2), e -> this.isFoe(player, e) && !isImmovable(e))) {
				Vec3 push = look.multiply(1.0, 0.0, 1.0).normalize().scale(0.45);
				Combat.fling(mob, new Vec3(push.x, Math.max(0.1, mob.getDeltaMovement().y), push.z));
			}
		}
	}

	// ---------------------------------------------------------------- surfing

	private void surf(final ServerPlayer player) {
		if (this.energy < 20.0F || player.isPassenger()) {
			return;
		}

		// Standing on a block takes that much more headroom.
		if (!player.level().noCollision(player, player.getBoundingBox().deflate(1.0E-3).expandTowards(0.0, 1.1, 0.0))) {
			Combat.deny(player);
			return;
		}

		GravityBlock ride = null;
		for (Entity entity : this.held) {
			if (entity instanceof GravityBlock block) {
				ride = block;
			}
		}

		if (ride != null) {
			this.held.remove(ride);
		} else {
			// Nothing in hand: rip out the ground underfoot.
			BlockPos below = player.getBlockPosBelowThatAffectsMyMovement();
			BlockState state = player.level().getBlockState(below);
			if (!player.onGround() || !GravityBlock.canLift(player, below, state, Mastery.strength(Mastery.level(player)))) {
				Combat.deny(player);
				return;
			}

			ride = GravityBlock.lift(player.level(), below, state);
		}

		ride.take(player, GravityBlock.Mode.BOARD);
		ride.snapTo(player.getX(), player.getY() + 0.1, player.getZ(), player.getYRot(), 0.0F);
		this.board = ride;
		this.boardVelocity = player.getKnownMovement().multiply(1.0, 0.0, 1.0).add(0.0, 0.25, 0.0);
		// Kicks off with a shove, then has to earn its speed.
		this.boardHeading = player.getLookAngle();
		this.boardSpeed = Math.min(MAX_BOARD_SPEED, Math.max(this.boardVelocity.horizontalDistance(), Math.min(1.2, 0.7 + this.boardVelocity.horizontalDistance())));
		player.startRiding(ride, true, true);
		Gravity.sound(player.level(), player.position(), Sounds.SURF, 0.8F, 1.0F);
		Gravity.grant(player, "surf");
	}

	private void steer(final ServerPlayer player) {
		GravityBlock ride = this.board;
		if (ride == null) {
			return;
		}

		Input input = player.getLastClientInput();
		boolean lost = ride.isRemoved() || ride.level() != player.level() || player.getVehicle() != ride;
		if (lost || input.jump()) {
			this.board = null;
			player.stopRiding();
			FallGuard.protect(player, 120);
			if (!ride.isRemoved()) {
				if (this.held.size() < Mastery.slots(Mastery.level(player)) && ride.level() == player.level()) {
					ride.ejectPassengers();
					ride.take(player, GravityBlock.Mode.HELD);
					this.held.add(ride);
				} else {
					ride.launch(player, Vec3.ZERO);
				}
			}

			if (input.jump()) {
				Moves.coast(player, this.boardVelocity.scale(1.1).add(0.0, 0.85, 0.0));
				Gravity.sound(player.level(), player.position(), SoundEvents.BREEZE_JUMP, 0.8F, 1.0F);
			}

			return;
		}

		boolean empty = this.energy <= 0.0F;
		boolean boosting = !empty && input.sprint() && input.forward();
		boolean pushing = !empty && input.forward();
		double climb = this.boardVelocity.y;
		// Going up is hard work, coasting downhill is free.
		this.energy = Math.max(0.0F, this.energy - (pushing ? 0.4F : 0.1F) - (boosting ? 1.0F : 0.0F) - (float)Math.max(0.0, climb) * 1.6F + (climb < -0.3 ? 0.5F : 0.0F));
		Vec3 aim = player.getLookAngle();
		if (input.left() != input.right()) {
			aim = aim.add(Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(input.right() ? 0.7 : -0.7)).normalize();
		}

		// The faster it goes, the wider it turns.
		Vec3 turned = this.boardHeading.lerp(aim, 0.17 / (1.0 + this.boardSpeed * 1.1));
		this.boardHeading = turned.lengthSqr() < 1.0E-4 ? aim : turned.normalize();
		this.boardSpeed = this.boardSpeed * (input.backward() ? 0.92 : DRAG) + (pushing ? THRUST : 0.0) + (boosting ? THRUST * 0.8 : 0.0) - this.boardHeading.y * SLOPE;
		this.boardSpeed = Math.clamp(this.boardSpeed, 0.0, MAX_BOARD_SPEED);
		BlockPos under = BlockPos.containing(ride.getX(), ride.getY() - 1.3, ride.getZ());
		BlockState ground = player.level().getBlockState(under);
		boolean skimming = !ground.getCollisionShape(player.level(), under).isEmpty();
		double sink = skimming ? 0.0 : Math.max(0.0, LIFT_SPEED - this.boardSpeed) * 1.1;
		this.boardVelocity = this.boardVelocity.lerp(this.boardHeading.scale(this.boardSpeed).add(0.0, -sink, 0.0), 0.3);
		if (skimming && !ground.isAir() && this.boardSpeed > 0.6 && player.tickCount % 2 == 0) {
			player.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), ride.getX(), under.getY() + 1.1, ride.getZ(), 5, 0.4, 0.05, 0.4, 0.15);
		}

		ride.control();
		ride.setYRot(player.getYRot());
		Vec3 before = ride.position();
		// Whoever stands on it has to fit through as well, or their head would go through the ceiling.
		Vec3 allowed = Entity.collideBoundingBox(ride, this.boardVelocity, Flow.body(ride), player.level(), List.of());
		boolean bumped = Math.abs(allowed.x - this.boardVelocity.x) > 1.0E-5 || Math.abs(allowed.z - this.boardVelocity.z) > 1.0E-5;
		boolean stopped = Math.abs(allowed.y - this.boardVelocity.y) > 1.0E-5;
		ride.setDeltaMovement(allowed);
		ride.move(MoverType.SELF, allowed);
		ride.needsSync = true;
		Vec3 moved = ride.position().subtract(before);
		if (ride.horizontalCollision || bumped) {
			Vec3 shed = this.boardVelocity.subtract(moved).multiply(1.0, 0.0, 1.0);
			Vec3 ahead = this.boardVelocity.multiply(1.0, 0.0, 1.0).normalize().scale(0.4);
			if (Flow.isFree(ride, new Vec3(0.0, 1.05, 0.0)) && Flow.isFree(ride, ahead.add(0.0, 1.05, 0.0))) {
				// Just a ledge: ride up and over it.
				this.boardVelocity = new Vec3(this.boardVelocity.x, Math.max(this.boardVelocity.y, 0.42), this.boardVelocity.z);
			} else if (Flow.meet(ride, this.boardVelocity) instanceof Flow.Contact contact && contact.kind() == Flow.Kind.SKIM) {
				// A glancing touch: grind along it.
				this.boardVelocity = contact.velocity();
				this.boardHeading = this.boardVelocity.normalize();
			} else if (shed.length() > CRASH_SPEED) {
				// Hits like something heavy, and bounces off.
				Slam.start(player, ride.position(), 4.0, 6.0F * (float)shed.length() * Mastery.power(Mastery.level(player)), 0.5, ride.power().color());
				Gravity.sound(player.level(), ride.position(), Sounds.SLAM, 0.8F, 1.2F);
				this.boardHeading = moved.subtract(shed.scale(0.5)).add(0.0, 0.2, 0.0).normalize();
				this.boardVelocity = this.boardHeading.scale(0.4);
				this.boardSpeed = 0.4;
			} else {
				this.boardVelocity = new Vec3(moved.x, this.boardVelocity.y, moved.z);
				this.boardSpeed = Math.min(this.boardSpeed, moved.length() + 0.05);
			}
		}

		if (ride.verticalCollision || stopped) {
			this.boardVelocity = this.boardVelocity.multiply(1.0, 0.0, 1.0);
			if (this.boardHeading.y < 0.0 && Math.abs(this.boardHeading.y) < 0.98) {
				this.boardHeading = this.boardHeading.multiply(1.0, 0.0, 1.0).normalize();
			}
		}

		for (Entity rider : ride.getPassengers()) {
			rider.resetFallDistance();
			if (rider instanceof Player p) {
				FallGuard.protect(p, 60);
			}
		}

		if (moved.length() > 0.45) {
			for (LivingEntity victim : player.level().getEntitiesOfClass(LivingEntity.class, ride.getBoundingBox().inflate(0.5, 0.6, 0.5), e -> Combat.canHurt(player, e) && !ride.hasPassenger(e) && !this.held.contains(e))) {
				if (this.touch(player, victim, 10)) {
					Combat.strike(player, victim, 7.0F * (float)moved.length() * Mastery.power(Mastery.level(player)), moved.scale(0.9).add(0.0, 0.45, 0.0));
					Net.effect(player.level(), Net.Effect.SPARK, victim.getBoundingBox().getCenter(), 1.3F, ride.power().color());
					Gravity.sound(player.level(), victim.position(), Sounds.HIT, 1.0F, 1.0F);
					Combat.trick(player, "roadkill", 5);
				}
			}
		}

		if (empty && ride.onGround()) {
			player.stopRiding();
		}
	}

	// ---------------------------------------------------------------- telling clients

	private void shareHeld(final ServerPlayer player) {
		List<Integer> ids = this.held.stream().map(Entity::getId).toList();
		if (!ids.equals(player.getAttachedOrElse(HELD_IDS, List.of()))) {
			player.setAttached(HELD_IDS, ids);
		}
	}

	private void sendHud(final ServerPlayer player) {
		int level = Mastery.level(player);
		int heat = !this.held.isEmpty() && this.held.getLast() instanceof GravityBlock block ? block.heat() : 0;
		Net.Hud hud = new Net.Hud(
			this.stance.ordinal(),
			this.held.size() + (this.board == null ? 0 : 1),
			Mastery.slots(level),
			(int)(this.energy * 100.0F / MAX_ENERGY),
			(int)this.charge,
			level,
			Mastery.progress(player),
			heat,
			this.style.rank(),
			this.style.percent()
		);
		if (!hud.equals(this.lastHud) || player.tickCount % 40 == 0) {
			this.lastHud = hud;
			Net.send(player, hud);
		}
	}
}
