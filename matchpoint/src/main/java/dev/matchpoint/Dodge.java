package dev.matchpoint;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Two halves, a few balls. One hit and you're out, unless you catch it: then it's whoever threw it. */
final class Dodge extends Arcade {
	/** Until then everyone stays on their own half, in ticks. */
	private static final int LINE = 1500;
	/** Sneaking catches a ball this long, and not again for a while after. */
	private static final int CATCH = 12, TIRED = 24;
	private final Set<UUID> flying = new HashSet<>();
	/** When someone started to sneak, and when they last stopped. */
	private final Map<UUID, Integer> ducked = new HashMap<>(), rose = new HashMap<>();
	private boolean open;

	Dodge(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		super.settle(s);
		s.teams = 2;
		s.killFeed = true;
	}

	@Override
	int radius(int players) {
		return Math.min(26, 13 + players);
	}

	/** Blocks from the middle to the side walls. */
	static int wide(int radius) {
		return Math.max(6, Math.round(radius * 0.55f));
	}

	@Override
	String subtitle() {
		return "One hit and you're out. Sneak to catch a ball";
	}

	@Override
	Vec3 startAt(Contestant c) {
		return kickOff(c, reach() - 3.5, wide(reach()) - 2);
	}

	@Override
	Vec3 backAt(Contestant c) {
		return middle().add(side(c) * (reach() - 2.5), 0, (game.random().nextDouble() - 0.5) * wide(reach()));
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
	}

	private static boolean ball(ItemStack s) {
		return s.is(Items.SNOWBALL) && Goals.marked(s, "tool");
	}

	private static ItemStack ball() {
		return tool(Items.SNOWBALL, "Ball", ChatFormatting.WHITE);
	}

	@Override
	void start() {
		open = false;
		int balls = balls(), wide = wide(reach()) - 1;
		for (int i = 0; i < balls; i++) lay(middle().add(0, 0.3, balls == 1 ? 0 : (i / (double) (balls - 1) - 0.5) * 2 * wide), ball(), Vec3.ZERO).setGlowingTag(true);
	}

	/** Enough for half of them, and a few more the longer it takes. */
	private int balls() {
		return Math.clamp(game.fighters().size() / 2 + 2, 3, 12) + game.clock / 900;
	}

	@Override
	void tick() {
		super.tick();
		if (!open && game.clock >= LINE) {
			open = true;
			ServerLevel level = game.arenaLevel();
			int wide = wide(reach());
			for (int z = -wide; z <= wide; z++) set(game.center.offset(0, -1, z), block("lime_concrete"));
			game.headsUp("The line is gone. Go anywhere!");
			game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, middle().x, middle().y + 0.5, middle().z, 60, 0.3, 0.4, wide / 2.0, 0);
		}
		game.eachFighter((c, p) -> {
			boolean ducks = p.isShiftKeyDown();
			if (ducks && !ducked.containsKey(c.id)) ducked.put(c.id, game.clock - rose.getOrDefault(c.id, -100) < TIRED ? -1000 : game.clock);
			if (!ducks && ducked.remove(c.id) != null) rose.put(c.id, game.clock);
			if (open) return;
			double over = (p.getX() - middle().x) * side(c);
			if (over > 0.4) return;
			if (over < -2.5) game.moveTo(p, new Vec3(middle().x + side(c) * 2, p.getY(), p.getZ()), p.getYRot());
			else push(p, side(c) * 0.55, 0.12, p.getDeltaMovement().z);
			game.flash(p, Component.literal("Stay on your own half").withStyle(ChatFormatting.RED));
		});
		if (every(40)) {
			int there = lying(Dodge::ball).size() + flying.size();
			for (Contestant c : game.fighters()) there += count(game.player(c), Dodge::ball);
			for (int i = there; i < balls(); i++) {
				int wide = wide(reach()) - 2, far = reach() - 4;
				Vec3 at = middle().add((i % 2 == 0 ? 1 : -1) * (2 + game.random().nextInt(Math.max(1, far - 2))), 6, game.random().nextInt(wide * 2 + 1) - wide);
				lay(at, ball(), Vec3.ZERO).setGlowingTag(true);
			}
		}
		if (every(20)) game.eachFighter((c, p) -> {
			int mine = count(p, Dodge::ball);
			game.steady(p, mine > 0 ? Component.literal(mine + (mine == 1 ? " ball" : " balls")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(Component.literal("  -  right-click to throw").withStyle(ChatFormatting.GRAY))
				: Component.literal("Grab a ball!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
		});
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (!ball(held)) return false;
		held.shrink(1);
		ServerLevel level = p.level();
		net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball ball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(level, p, ball());
		ball.setDeltaMovement(p.getLookAngle().scale(p.isSprinting() ? 1.95 : 1.7).add(0, 0.05, 0));
		level.addFreshEntity(ball);
		flying.add(ball.getUUID());
		noise(p.position(), "entity.snowball.throw", 0.8f, 0.7f);
		return true;
	}

	@Override
	void lands(Projectile what, HitResult hit) {
		if (!flying.remove(what.getUUID())) return;
		Contestant by = what.getOwner() instanceof ServerPlayer p ? game.contestants.get(p.getUUID()) : null;
		if (hit instanceof EntityHitResult e && e.getEntity() instanceof ServerPlayer victim && by != null) {
			Contestant c = game.contestants.get(victim.getUUID());
			if (c != null && c.against(by) && Game.fighting(c, victim)) {
				Vec3 from = what.getDeltaMovement().multiply(1, 0, 1).normalize();
				boolean sees = victim.getLookAngle().multiply(1, 0, 1).normalize().dot(from) < -0.2;
				if (sees && game.clock - ducked.getOrDefault(c.id, -1000) <= CATCH) {
					caught(c, victim, by);
					return;
				}
				if (game.clock >= c.safeUntil) {
					push(victim, from.x * 0.6, 0.35, from.z * 0.6);
					victim.level().sendParticles(ParticleTypes.POOF, victim.getX(), victim.getY() + 1, victim.getZ(), 14, 0.3, 0.4, 0.3, 0.05);
					noise(victim.position(), "entity.player.attack.knockback", 1, 0.9f);
					strike(by, c);
				}
			}
		}
		drop(what, hit);
	}

	/** It stays in the game, right where it hit something. */
	private void drop(Projectile what, HitResult hit) {
		Vec3 back = what.getDeltaMovement().scale(-0.12);
		double wide = wide(reach()) - 0.7, far = reach() - 0.7;
		Vec3 at = hit.getLocation().add(back);
		at = new Vec3(Math.clamp(at.x, middle().x - far, middle().x + far), Math.max(middle().y + 0.2, at.y), Math.clamp(at.z, middle().z - wide, middle().z + wide));
		lay(at, ball(), new Vec3(back.x, 0.12, back.z)).setGlowingTag(true);
	}

	private void caught(Contestant c, ServerPlayer p, Contestant by) {
		Game.hand(p, ball());
		noise(p.position(), "entity.experience_orb.pickup", 1, 0.8f);
		p.level().sendParticles(ParticleTypes.CRIT, p.getX(), p.getEyeY(), p.getZ(), 16, 0.3, 0.3, 0.3, 0.2);
		game.titleFor(p, Component.empty(), Component.literal("Caught it!").withStyle(ChatFormatting.GREEN), 25);
		game.broadcast(Component.empty().append(named(c)).append(Component.literal(" caught ").withStyle(ChatFormatting.GRAY)).append(named(by)).append(Component.literal("'s ball!").withStyle(ChatFormatting.GRAY)));
		strike(c, by);
	}

	/** Gets a ball, throws it at whoever is easiest, and steps out of the way of what comes flying. */
	@Override
	boolean bot(Brain b) {
		Projectile comes = null;
		for (Projectile s : game.arenaLevel().getEntitiesOfClass(Projectile.class, b.me.getBoundingBox().inflate(9), s -> flying.contains(s.getUUID()))) {
			Vec3 way = s.getDeltaMovement(), to = b.me.position().add(0, 1, 0).subtract(s.position());
			if (way.lengthSqr() > 0.01 && way.normalize().dot(to.normalize()) > 0.93 && !(s.getOwner() instanceof ServerPlayer o && game.contestants.get(o.getUUID()) instanceof Contestant from && !from.against(b.c))) comes = s;
		}
		double home = middle().x + side(b.c) * (reach() * 0.5);
		if (comes != null && b.level > 0) {
			// The good ones sometimes catch it.
			if (b.mark == null || !b.mark.equals(comes.getUUID())) {
				b.mark = comes.getUUID();
				b.step = b.random.nextInt(10) < b.level * 2 ? 1 : 0;
			}
			Vec3 way = comes.getDeltaMovement();
			b.look(comes.position());
			if (b.step == 1) {
				if (comes.distanceTo(b.me) < 4.5) b.sneak();
			} else b.move(new Vec3(-way.z, 0, way.x).scale(b.id.hashCode() % 2 == 0 ? 1 : -1), true);
			return true;
		}
		int slot = b.find(Dodge::ball);
		ServerPlayer foe = game.fighters().stream().filter(o -> o.against(b.c)).map(game::player).filter(p -> p != null && b.me.hasLineOfSight(p)).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		if (slot >= 0 && foe != null) {
			double line = (b.me.getX() - middle().x) * side(b.c);
			if (b.far(foe) > 11 && (open || line > 2.5)) b.steer(foe.position(), true);
			else if (b.far(foe) < 5) b.steer(b.me.position().scale(2).subtract(foe.position()), true);
			else b.move(new Vec3(0, 0, b.now / 25 % 2 == 0 ? 1 : -1), false);
			b.fling(slot, foe, 1.7, 0.03);
			return true;
		}
		ItemEntity near = lying(Dodge::ball).stream().filter(i -> open || (i.getX() - middle().x) * side(b.c) > 0.2).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		if (near != null) {
			Vec3 at = near.position();
			b.steer(new Vec3(open ? at.x : middle().x + side(b.c) * Math.max(0.8, (at.x - middle().x) * side(b.c)), at.y, at.z), true);
			return true;
		}
		b.roam(new Vec3(home, middle().y, middle().z), wide(reach()) - 2);
		return true;
	}

	@Override
	String barText() {
		int[] left = new int[2];
		for (Contestant c : game.contestants.values()) if (c.lives > 0) left[Math.clamp(c.team, 0, 1)]++;
		return left[0] + " against " + left[1];
	}

	@Override
	void end() {
		lying(Dodge::ball).forEach(ItemEntity::discard);
	}
}
