package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Lasers that hit at once, however far away, and bounce off every mirror. Three hits and you're tagged. */
final class Lasers extends Arcade {
	/** What a mirror is made of. */
	static final String MIRROR = "light_blue_stained_glass";
	/** Blocks a laser goes, and how many mirrors it takes on its way. */
	private static final double FAR = 60;
	private static final int BOUNCES = 3;
	/** Shots until it's empty, and ticks until it's full again. */
	private static final int SHOTS = 8, CHARGES = 36;

	private record Light(Entity shown, int until) {
	}

	private final List<Light> lights = new ArrayList<>();
	private final Map<UUID, Integer> shots = new HashMap<>(), shotAt = new HashMap<>(), hitAt = new HashMap<>(), over = new HashMap<>();
	private final List<ItemEntity> powers = new ArrayList<>();
	/** The way the last shot went, for the tests. */
	List<Vec3> path = List.of();

	Lasers(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		super.settle(s);
		s.hearts = 3;
		s.respawnSeconds = Math.clamp(s.respawnSeconds, 2, 5);
		s.killFeed = true;
	}

	@Override
	int radius(int players) {
		return Math.min(36, 20 + players * 2);
	}

	@Override
	String subtitle() {
		return "Lasers bounce off mirrors. First to " + settings().laserTarget;
	}

	@Override
	String barText() {
		return game.leaderText("First to " + settings().laserTarget + " tags");
	}

	private static boolean gun(ItemStack s) {
		return s.is(Items.BREEZE_ROD);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		Hue hue = Hue.of(game, c.side());
		put(p, 0, tool(Items.BREEZE_ROD, "Laser", hue.chat()));
		shots.put(c.id, SHOTS);
		over.remove(c.id);
	}

	@Override
	void tick() {
		super.tick();
		for (Iterator<Light> it = lights.iterator(); it.hasNext(); ) {
			Light l = it.next();
			if (game.clock < l.until) continue;
			Displays.remove(l.shown);
			it.remove();
		}
		if (every(10)) game.eachFighter((c, p) -> {
			// Whoever stays out of it for a moment is as good as new.
			if (p.getHealth() < p.getMaxHealth() && game.clock - hitAt.getOrDefault(c.id, -1000) > 70) p.heal(2);
			tell(c, p);
		});
		if (game.clock % 300 == 200) {
			powers.removeIf(i -> !i.isAlive());
			if (powers.size() < 3) {
				Vec3 at = open();
				powers.add(game.random().nextBoolean() ? floats(at, Items.GLOWSTONE_DUST, "Overcharge", "8 seconds of endless shots") : floats(at, Items.PHANTOM_MEMBRANE, "Ghost", "6 seconds unseen"));
				noise(at, "block.beacon.activate", 1, 1.6f);
			}
		}
		// Powers work the moment someone has them.
		game.eachFighter((c, p) -> {
			for (int i = 1; i < p.getInventory().getContainerSize(); i++) {
				ItemStack s = p.getInventory().getItem(i);
				if (s.isEmpty() || !Goals.marked(s, "tool")) continue;
				if (s.is(Items.GLOWSTONE_DUST)) {
					over.put(c.id, game.clock + 160);
					game.titleFor(p, Component.empty(), Component.literal("Overcharge!").withStyle(ChatFormatting.YELLOW), 25);
				} else if (s.is(Items.PHANTOM_MEMBRANE)) {
					p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, false, false));
					game.titleFor(p, Component.empty(), Component.literal("Nobody sees you").withStyle(ChatFormatting.AQUA), 25);
				} else continue;
				Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.6f);
				p.getInventory().setItem(i, ItemStack.EMPTY);
			}
		});
	}

	/** Somewhere to stand that isn't a wall. */
	private Vec3 open() {
		int reach = reach() - 4;
		for (int i = 0; i < 40; i++) {
			net.minecraft.core.BlockPos at = game.center.offset(game.random().nextInt(reach * 2 + 1) - reach, 0, game.random().nextInt(reach * 2 + 1) - reach);
			if (at.distSqr(game.center) < reach * reach && game.arenaLevel().getBlockState(at).isAir() && game.arenaLevel().getBlockState(at.above()).isAir() && game.arenaLevel().getBlockState(at.below()).isSolidRender()) return Vec3.atBottomCenterOf(at).add(0, 0.6, 0);
		}
		return middle().add(0, 0.6, 0);
	}

	private void tell(Contestant c, ServerPlayer p) {
		int left = shots.getOrDefault(c.id, SHOTS);
		boolean endless = game.clock < over.getOrDefault(c.id, 0);
		game.steady(p, endless ? Component.literal("Overcharge!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
			: left == 0 ? Component.literal("Charging...").withStyle(ChatFormatting.RED)
			: Component.literal("|".repeat(left)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(Component.literal("|".repeat(SHOTS - left)).withStyle(ChatFormatting.DARK_GRAY)));
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (!gun(held)) return false;
		if (p.getCooldowns().isOnCooldown(held)) return true;
		boolean endless = game.clock < over.getOrDefault(c.id, 0);
		if (game.clock - shotAt.getOrDefault(c.id, -100) < (endless ? 4 : 7)) return true;
		shotAt.put(c.id, game.clock);
		shoot(c, p);
		if (!endless && shots.merge(c.id, -1, Integer::sum) <= 0) {
			shots.put(c.id, 0);
			p.getCooldowns().addCooldown(held, CHARGES);
			later(CHARGES, () -> {
				shots.put(c.id, SHOTS);
				Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.8f);
			});
		}
		tell(c, p);
		return true;
	}

	private void shoot(Contestant c, ServerPlayer p) {
		ServerLevel level = p.level();
		c.safeUntil = 0;
		BlockState color = Hue.of(game, c.side()).block("concrete").defaultBlockState();
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), from = eye;
		double left = FAR;
		List<Vec3> way = new ArrayList<>(List.of(eye));
		noise(eye, "block.note_block.bit", 0.7f, 2);
		noise(eye, "entity.blaze.shoot", 0.25f, 2);
		for (int bounce = 0; bounce <= BOUNCES && left > 1; bounce++) {
			Vec3 end = from.add(look.scale(left));
			BlockHitResult hit = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			if (hit.getType() != HitResult.Type.MISS) end = hit.getLocation();
			Contestant got = null;
			double near = Double.MAX_VALUE;
			for (Contestant o : game.fighters()) {
				if (!o.against(c)) continue;
				Optional<Vec3> at = game.player(o).getBoundingBox().inflate(0.2).clip(from, end);
				if (at.isEmpty() || at.get().distanceToSqr(from) >= near) continue;
				near = at.get().distanceToSqr(from);
				got = o;
			}
			if (got != null) end = from.add(look.scale(Math.sqrt(near) + 0.3));
			// The first one starts beside the eye, or whoever shoots would see nothing else.
			Vec3 side = bounce == 0 ? new Vec3(-look.z, 0, look.x).scale(0.28).add(0, -0.22, 0).add(look.scale(0.5)) : Vec3.ZERO;
			Entity beam = Displays.beam(level, from.add(side), end, color, 0.07f);
			if (beam != null) lights.add(new Light(beam, game.clock + 3));
			way.add(end);
			if (got != null) {
				tag(c, p, got, bounce);
				break;
			}
			if (hit.getType() == HitResult.Type.MISS) break;
			BlockState at = level.getBlockState(hit.getBlockPos());
			if (!at.is(block(MIRROR))) {
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 5, 0.05, 0.05, 0.05, 0.3);
				break;
			}
			left -= end.distanceTo(from);
			Direction.Axis axis = hit.getDirection().getAxis();
			look = new Vec3(axis == Direction.Axis.X ? -look.x : look.x, axis == Direction.Axis.Y ? -look.y : look.y, axis == Direction.Axis.Z ? -look.z : look.z);
			from = end.add(look.scale(0.02));
			noise(end, "block.amethyst_block.hit", 0.7f, 1.7f);
		}
		path = List.copyOf(way);
	}

	private void tag(Contestant c, ServerPlayer p, Contestant o, int bounce) {
		ServerPlayer victim = game.player(o);
		if (game.clock < o.safeUntil) return;
		hitAt.put(o.id, game.clock);
		victim.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + 1.1, victim.getZ(), 18, 0.3, 0.5, 0.3, 0.4);
		Game.soundFor(p, SoundEvents.ARROW_HIT_PLAYER, 1.2f);
		boolean out = victim.getHealth() <= 2.01f;
		if (out && bounce > 0) game.broadcast(Component.empty().append(named(c)).append(Component.literal(" got ").withStyle(ChatFormatting.GRAY)).append(named(o)).append(Component.literal(bounce == 1 ? " off a mirror!" : " off " + bounce + " mirrors!").withStyle(ChatFormatting.LIGHT_PURPLE)));
		strike(victim, victim.damageSources().playerAttack(p), out ? 1000 : 2);
	}

	@Override
	void onKill(Contestant killer, Contestant victim) {
		game.score(killer, 1);
	}

	/** Shoots whoever it sees, from a distance, and never stands still. */
	@Override
	boolean bot(Brain b) {
		ServerPlayer foe = game.fighters().stream().filter(o -> o.against(b.c)).map(game::player).filter(p -> p != null && !p.isInvisible() && b.me.hasLineOfSight(p)).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		ItemEntity power = powers.stream().filter(i -> i.isAlive() && b.far(i) < 14).findFirst().orElse(null);
		if (foe != null) {
			double far = b.far(foe);
			Vec3 way = foe.position().subtract(b.me.position()).normalize();
			if (b.now >= b.until) {
				b.until = b.now + 12 + b.random.nextInt(22);
				b.step = b.random.nextInt(3) - 1;
			}
			Vec3 side = new Vec3(-way.z, 0, way.x).scale(b.step == 0 ? 1 : b.step);
			b.move(side.add(way.scale(far > 14 ? 0.7 : far < 6 ? -0.8 : 0)), far > 14);
			if (b.random.nextInt(60) < b.level) b.jump();
			b.fling(0, foe, 400, 0);
			return true;
		}
		if (power != null) {
			b.go(new Vec3(power.getX(), middle().y, power.getZ()), 0.4);
			return true;
		}
		ServerPlayer near = game.fighters().stream().filter(o -> o.against(b.c)).map(game::player).filter(java.util.Objects::nonNull).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		if (near != null && b.level > 0) b.go(near.position(), 2);
		else b.roam(middle(), reach() - 4);
		return true;
	}

	@Override
	void end() {
		lights.forEach(l -> Displays.remove(l.shown));
		lights.clear();
		powers.stream().filter(ItemEntity::isAlive).forEach(ItemEntity::discard);
	}
}
