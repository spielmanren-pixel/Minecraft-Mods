package dev.matchpoint;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A big ball of slime, two goals. Walk into it to dribble, swing at it to shoot. */
final class Soccer extends Arcade {
	/** How big the ball is, from its middle. */
	static final double BALL = 0.65;
	/** Half as wide as a goal, and as high as one. */
	static final double GOAL_WIDE = 3.5, GOAL_TALL = 3.6;
	private Vec3 at, goes = Vec3.ZERO;
	private Displays.Ball shown;
	/** Who touched it last, and who before them. */
	private Contestant last, before;
	private int lastAt, stillSince, serveAt;
	private final Map<UUID, Vec3> were = new HashMap<>();
	private final Map<UUID, Integer> kicked = new HashMap<>(), dashes = new HashMap<>(), goals = new HashMap<>();

	Soccer(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		super.settle(s);
		s.teams = 2;
		s.killFeed = false;
	}

	@Override
	int radius(int players) {
		return Math.min(34, 18 + players);
	}

	/** Blocks from the middle to the side lines. */
	static int wide(int radius) {
		return Math.round(radius * 0.6f);
	}

	@Override
	String subtitle() {
		return "Swing to shoot. First to " + settings().goalTarget + (settings().goalTarget == 1 ? " goal" : " goals");
	}

	@Override
	Vec3 startAt(Contestant c) {
		return kickOff(c, reach() * 0.45, wide(reach()) * 0.6);
	}

	@Override
	Vec3 backAt(Contestant c) {
		return startAt(c);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		put(p, 0, tool(Items.RABBIT_FOOT, "Tackle: right-click", Hue.of(game, c.side()).chat()));
	}

	@Override
	void start() {
		serve(20);
	}

	/** A new ball drops in the middle after a while. */
	private void serve(int after) {
		serveAt = game.clock + after;
		at = null;
		goes = Vec3.ZERO;
		last = before = null;
		if (shown != null) shown.gone();
		shown = null;
	}

	@Override
	void tick() {
		super.tick();
		if (at == null) {
			if (game.clock < serveAt) return;
			at = middle().add(0, 9, 0);
			goes = new Vec3((game.random().nextDouble() - 0.5) * 0.1, 0, (game.random().nextDouble() - 0.5) * 0.1);
			shown = Displays.ball(game.arenaLevel(), at, Blocks.SLIME_BLOCK.defaultBlockState(), (float) BALL * 2);
			stillSince = game.clock;
			noise(middle(), "block.note_block.pling", 1, 1.4f);
		}
		game.eachFighter(this::touches);
		for (int i = 0; i < 2 && at != null; i++) rolls(0.5);
		if (at == null) return;
		if (shown != null) shown.move(at, goes);
		if (goes.lengthSqr() > 1.1) game.arenaLevel().sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0);
		if (goes.lengthSqr() > 0.002) stillSince = game.clock;
		if (game.clock - stillSince > 300) {
			shout(Component.literal("New ball!").withStyle(ChatFormatting.YELLOW));
			serve(20);
		}
		if (every(20)) game.eachFighter((c, p) -> {
			int mine = game.held.getOrDefault((Object) c.side(), 0), theirs = game.held.entrySet().stream().filter(e -> !e.getKey().equals(c.side())).mapToInt(Map.Entry::getValue).max().orElse(0);
			game.steady(p, Component.literal("You " + mine + "  -  " + theirs + " them").withStyle(mine > theirs ? ChatFormatting.GREEN : mine < theirs ? ChatFormatting.RED : ChatFormatting.WHITE, ChatFormatting.BOLD));
		});
	}

	/** Whoever walks into it takes it along, a little faster than they are. */
	private void touches(Contestant c, ServerPlayer p) {
		Vec3 now = p.position(), pace = now.subtract(were.getOrDefault(c.id, now)).multiply(1, 0, 1);
		were.put(c.id, now);
		if (pace.lengthSqr() > 4) pace = Vec3.ZERO;
		// A tackle takes the ball, and whoever has it.
		if (game.clock < dashes.getOrDefault(c.id, 0)) for (Contestant o : game.fighters()) {
			ServerPlayer q = game.player(o);
			if (o.against(c) && q.distanceTo(p) < 1.6) {
				Vec3 way = away(now, q.position());
				push(q, way.x * 0.9, 0.42, way.z * 0.9);
				noise(q.position(), "entity.player.attack.knockback", 1, 1);
				dashes.put(c.id, 0);
				break;
			}
		}
		double dx = at.x - now.x, dz = at.z - now.z, far = Math.hypot(dx, dz);
		if (far > BALL + 0.42 || at.y < now.y - BALL || at.y > now.y + p.getBbHeight() + BALL) return;
		Vec3 out = far < 0.05 ? away(Vec3.ZERO, new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z)) : new Vec3(dx / far, 0, dz / far);
		at = new Vec3(now.x + out.x * (BALL + 0.43), at.y, now.z + out.z * (BALL + 0.43));
		double along = goes.x * out.x + goes.z * out.z, wants = Math.max(pace.length() * 1.35, 0.1);
		// Their body stops a shot, too.
		if (along < wants) goes = new Vec3(goes.x + out.x * (wants - along * (along < -0.25 ? 1.25 : 1)), Math.max(goes.y, pace.length() > 0.24 ? 0.08 : 0), goes.z + out.z * (wants - along * (along < -0.25 ? 1.25 : 1)));
		touched(c);
	}

	private void touched(Contestant c) {
		if (last != c) before = last;
		last = c;
		lastAt = game.clock;
	}

	@Override
	void swings(Contestant c, ServerPlayer p) {
		if (at == null || game.clock - kicked.getOrDefault(c.id, -100) < 6) return;
		Vec3 eye = p.getEyePosition(), to = at.subtract(eye);
		// Close enough, and more or less where they look. Nobody has to aim at their feet.
		if (at.distanceTo(p.position().add(0, 0.8, 0)) > 3.1 || to.multiply(1, 0, 1).length() > 0.9 && to.multiply(1, 0, 1).normalize().dot(away(Vec3.ZERO, p.getLookAngle())) < 0.35) return;
		kick(c, p, p.getLookAngle());
	}

	private void kick(Contestant c, ServerPlayer p, Vec3 look) {
		kicked.put(c.id, game.clock);
		double power = p.isSprinting() ? 1.45 : 1.1;
		Vec3 flat = away(Vec3.ZERO, look);
		double up = Math.clamp(look.y * 0.9 + 0.22, 0.1, 0.75);
		goes = new Vec3(flat.x * power, up * power * 0.75, flat.z * power);
		at = at.add(0, 0.05, 0);
		touched(c);
		noise(at, "entity.slime.squish", 1.2f, p.isSprinting() ? 0.7f : 1);
		noise(at, "entity.player.attack.strong", 0.6f, 1.2f);
		game.arenaLevel().sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.1);
	}

	/** A part of a tick: falls, bounces, and maybe goes in. */
	private void rolls(double part) {
		goes = goes.add(0, -0.055 * part, 0);
		at = at.add(goes.scale(part));
		double floor = middle().y + BALL, half = reach(), wide = wide(reach()) + 0.5 - BALL, x = at.x - middle().x, z = at.z - middle().z;
		if (at.y < floor) {
			at = new Vec3(at.x, floor, at.z);
			goes = new Vec3(goes.x, goes.y < -0.14 ? -goes.y * 0.6 : 0, goes.z);
		}
		if (at.y <= floor + 0.02) goes = goes.multiply(1 - 0.03 * part * 2, 1, 1 - 0.03 * part * 2);
		if (at.y > middle().y + 13) goes = new Vec3(goes.x, -Math.abs(goes.y), goes.z);
		if (Math.abs(z) > wide) {
			at = new Vec3(at.x, at.y, middle().z + Math.signum(z) * wide);
			goes = new Vec3(goes.x, goes.y, -goes.z * 0.75);
			bounce();
		}
		boolean mouth = Math.abs(z) < GOAL_WIDE + 0.5 - BALL * 0.6 && at.y < middle().y + GOAL_TALL;
		if (Math.abs(x) > half + 0.5 - BALL && !mouth) {
			at = new Vec3(middle().x + Math.signum(x) * (half + 0.5 - BALL), at.y, at.z);
			goes = new Vec3(-goes.x * 0.75, goes.y, goes.z);
			bounce();
		}
		if (mouth && Math.abs(x) > half + 0.5 + BALL) goal(x > 0 ? 0 : 1);
	}

	private void bounce() {
		if (goes.lengthSqr() > 0.04) noise(at, "entity.slime.squish_small", 0.8f, 1.1f);
	}

	private void goal(int team) {
		Contestant by = last;
		boolean own = by != null && by.team != team;
		ServerLevel level = game.arenaLevel();
		game.fireworks(level, at, 3);
		level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 80, 0.8, 0.8, 0.8, 0.3);
		if (by != null && !own) {
			goals.merge(by.id, 1, Integer::sum);
			by.goals++;
		}
		Component who = by == null ? Component.literal("What a goal!").withStyle(ChatFormatting.GRAY)
			: own ? Component.empty().append(named(by)).append(Component.literal(" scored an own goal").withStyle(ChatFormatting.GRAY))
			: Component.empty().append(named(by)).append(Component.literal(" scored" + (before != null && before.team == by.team ? ", " + before.name + " passed" : "")).withStyle(ChatFormatting.GRAY));
		game.title(Component.literal("GOAL!").withStyle(Hue.of(game, team).chat(), ChatFormatting.BOLD), who, 40);
		game.broadcast(Component.literal("Goal for " + game.sideName(team) + "! ").withStyle(Hue.of(game, team).chat()).append(who));
		game.sound(SoundEvents.PLAYER_LEVELUP, 0.8f);
		serve(70);
		if (game.score(team, 1)) return;
		later(45, () -> game.eachFighter((c, p) -> {
			Vec3 spot = startAt(c);
			game.moveTo(p, spot, Game.yawTowards(spot, middle()));
		}));
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return struck(source);
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (!held.is(Items.RABBIT_FOOT) || p.getCooldowns().isOnCooldown(held)) return false;
		p.getCooldowns().addCooldown(held, 70);
		Vec3 way = away(Vec3.ZERO, p.getLookAngle());
		push(p, way.x * 1.15, 0.22, way.z * 1.15);
		dashes.put(c.id, game.clock + 14);
		noise(p.position(), "entity.player.attack.sweep", 0.8f, 1.3f);
		return true;
	}

	/** Gets behind the ball and shoots at the goal. With more than two of them, one stays back. */
	@Override
	boolean bot(Brain b) {
		int side = side(b.c);
		Vec3 theirs = middle().add(-side * (reach() + 1.5), 1, 0), mine = middle().add(side * reach(), 0, 0);
		if (at == null) {
			b.steer(startAt(b.c), false);
			return true;
		}
		List<Contestant> mates = game.fighters().stream().filter(o -> o.team == b.c.team).toList();
		boolean keeper = mates.size() > 2 && mates.getLast() == b.c;
		Vec3 me = b.me.position(), aim = theirs.add(0, 0, (b.random.nextInt(5) - 2) * 0.8).subtract(at).multiply(1, 0, 1).normalize();
		double ball = Math.hypot(at.x - me.x, at.z - me.z);
		b.look(at.add(aim));
		if (ball < 2.9 && at.y < me.y + 2.5 && (at.x - me.x) * -side > -0.35) {
			b.look(b.me.getEyePosition().add(aim.scale(6)).add(0, b.random.nextInt(3) * 0.5, 0));
			if (b.now >= b.actAt && b.aims(40)) {
				b.swing();
				kick(b.c, b.me, b.me.getLookAngle());
				b.actAt = b.now + 12 + (3 - b.level) * 8 + b.random.nextInt(10);
			} else b.steer(at, true);
			return true;
		}
		if (keeper && ball > 9) {
			b.steer(mine.add(-side * 2.5, 0, Math.clamp(at.z - middle().z, -GOAL_WIDE, GOAL_WIDE)), ball < 14);
			return true;
		}
		// Not everyone runs for the ball: the rest of them wait where it may go.
		int nearer = (int) mates.stream().filter(o -> o != b.c && game.player(o).position().distanceTo(at) < ball).count();
		if (nearer >= 2 && !keeper) {
			b.steer(at.add(-side * 6, 0, (b.id.hashCode() & 1) == 0 ? 6 : -6), true);
			return true;
		}
		Vec3 where = at.add(goes.multiply(6, 0, 6)), behind = where.subtract(aim.scale(1.4));
		// Around it, not through it.
		if ((me.x - at.x) * -side > -0.5 && ball < 3.5) behind = behind.add(0, 0, me.z < at.z ? -2.4 : 2.4);
		b.steer(new Vec3(behind.x, me.y, behind.z), true);
		return true;
	}

	@Override
	String barText() {
		return game.sideName(0) + " " + game.held.getOrDefault((Object) 0, 0) + "  -  " + game.held.getOrDefault((Object) 1, 0) + " " + game.sideName(1);
	}

	@Override
	String score(Contestant c) {
		int n = goals.getOrDefault(c.id, 0);
		return n + (n == 1 ? " goal" : " goals");
	}

	@Override
	String mark(Contestant c) {
		int n = goals.getOrDefault(c.id, 0);
		return n == 0 ? "" : n + "";
	}

	/** For the tests. */
	Vec3 ball() {
		return at;
	}

	void place(Vec3 where, Vec3 going) {
		at = where;
		goes = going;
	}

	@Override
	void end() {
		if (shown != null) shown.gone();
		shown = null;
	}
}
