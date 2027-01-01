package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What goes on in a bot's head, once every tick: where to go, who to fight, and what to do with its hands. It plays by
 * the same rules as anyone: it has to turn to look at things, it reaches as far as everybody else, it only hits what's
 * right in front of it, and it can miss. How well it does that depends on how good it is.
 *
 * <p>Every way to play tells its bots what to do with a few lines of its own, made of the things a bot can do here.
 */
final class Brain {
	/** Degrees it turns in a tick, how far off it aims, how long it takes to swing again, and more, from very easy to ultra. */
	private static final float[] TURN = {9, 12, 19, 38, 75}, WOBBLE = {13, 10, 5.5f, 1.5f, 0.2f}, LEAD = {0.1f, 0.35f, 0.7f, 1, 1}, SCATTER = {25, 18, 9, 2.6f, 0.6f};
	private static final int[] REACT = {12, 9, 5, 1, 0}, CLICK = {9, 7, 4, 1, 1};
	/** How far it lets its arm come back before the next hit, and how well it keeps to that. */
	private static final float[] WAITS = {0.5f, 0.7f, 0.85f, 0.95f, 0.97f}, SLIPS = {0.22f, 0.12f, 0.06f, 0.02f, 0};
	/** How much of the way to a spot its hand makes up for in a tick, and how much it keeps going when it's nearly there. */
	private static final float[] PULL = {0.25f, 0.3f, 0.38f, 0.6f, 0.86f}, GLIDE = {0.5f, 0.45f, 0.38f, 0.22f, 0.06f};
	/** How many ticks late it sees what someone does, like everybody's eyes, and how well it guesses where they are by now. */
	private static final int[] LATE = {8, 6, 4, 2, 1};
	private static final float[] GUESS = {0.3f, 0.5f, 0.75f, 1, 1};
	/** How often it steps out of reach while its arm rests, and how often it jumps for a harder hit. */
	private static final float[] STEPS = {0, 0, 0.3f, 0.8f, 1}, LEAPS = {0, 0.05f, 0.2f, 0.5f, 0.6f};
	/** For how long someone has to hide behind a shield before it thinks of its axe. */
	private static final int[] AXE = {1000, 70, 28, 6, 1};

	final Game game;
	final Bots bots;
	final UUID id;
	final String name;
	/** How good it is: from 0, very easy, to 4, ultra. Most games only tell four apart, from 0 to 3, where 0 is easy. */
	int grade, level;
	/** Someone wants it to be this good, whatever the settings say. */
	Settings.BotSkill asked;
	final Random random = new Random();
	ServerPlayer me;
	Contestant c;
	/** Ticks since it came. */
	int now;
	/** For whichever way to play it is to remember something in: a place, a player, a time. */
	Vec3 spot;
	BlockPos block;
	UUID mark;
	int until, step, actAt;
	/** What it would rather hit with than its best weapon, for this tick. */
	Predicate<ItemStack> arms;
	/** Whether it takes the straightest way for this tick, with blocks where there's nothing to stand on. */
	boolean eager;

	// What it does this tick
	private Vec3 heads, looks;
	private boolean runs, jumps, sneaks;

	// The way it's on
	private List<Walk.Step> way = List.of();
	private int next, wayAt = -1000, searchedAt = -1000;
	private Vec3 wayTo;
	private boolean wayWhole;
	private Vec3 wasAt = Vec3.ZERO;
	private int stuck, dodgeUntil;
	/** When it last got on with breaking a block, and how often the way it found led nowhere. */
	private int minedAt = -100, blind;
	/** Nobody breaks through a wall just to have a look around. */
	private boolean strolls;
	/** For how long it has wanted to go somewhere without getting away from here. */
	private int tries;
	private Vec3 here;
	/** How often it got stuck and how often it looked for a way, for the tests. */
	int stucks, finds;
	/** Where that was lately, and where it wanted to go. */
	final java.util.ArrayDeque<BlockPos[]> snags = new java.util.ArrayDeque<>();
	private Vec3 dodge = Vec3.ZERO;

	// Fighting
	private LivingEntity foe;
	private int foeAt, strikeAt, turnAt, throwAt, powerAt, sawAt = -1000, eatAt, drinkAt, runUntil, blockUntil;
	private double circles = 1;
	private boolean ready;
	/** Whether it goes in right now or keeps its distance for a better moment, until when, and whom it has had a look at. */
	private boolean holds;
	/** What it's up to until the next hit: a step back, a jump, or a moment of not paying attention. And how patient its arm is. */
	private boolean steps, leaps;
	private int lapseAt, lapseUntil, hides, axeUntil;
	private float patience = 0.8f;
	/** Where whoever it fights was lately. */
	private final Vec3[] seen = new Vec3[12];
	private UUID seenOf;
	private int seenAt;
	private int moodAt, rushUntil, guardAt, backUntil, biteAt, reelAt, reelUntil;
	private UUID sized;
	/** Until when it leaves someone alone that it only just saw. */
	private final Map<UUID, Integer> leaves = new HashMap<>();
	/** How often it had its shield up, ate and waited for a better moment, for the tests. */
	int guards, bites, waited;
	private float offYaw, offPitch;
	private int offAt;
	private float drift, sink, spin, tilt;
	private Vec3 off = Vec3.ZERO;
	private BlockPos digs;
	private float dug;

	/** Someone it saw or heard: where that was, when it was, and when that sinks in. */
	private record Known(Vec3 at, int last, int from) {
	}

	private final Map<UUID, Known> known = new HashMap<>();
	private int knewAt, wallAt, awayAt, had;

	// Its own ways of doing things, which stay the same for as long as it's around
	private final float hops, nosy, brave;
	private final boolean cocky;
	private Phase was;
	private int startAt, hopAt, hopUntil, peekAt, peekUntil, fidgetAt, bowAt, bows, greetAt;
	private float peek;
	private boolean floated, rang;
	/** Whether the next step has to be exact, so its eyes stay on it. */
	private boolean exact;

	Brain(Game game, Bots bots, UUID id, String name, int grade) {
		this.game = game;
		this.bots = bots;
		this.id = id;
		this.name = name;
		good(grade);
		Random own = new Random(id.getLeastSignificantBits());
		hops = own.nextFloat();
		nosy = 0.4f + own.nextFloat() * 0.6f;
		brave = own.nextFloat();
		cocky = own.nextInt(4) == 0;
	}

	void good(int grade) {
		this.grade = grade;
		level = Math.max(0, grade - 1);
	}

	// Once every tick

	void tick(ServerPlayer bot) {
		if (bot != me) {
			me = bot;
			fresh();
		}
		now++;
		heads = looks = null;
		runs = jumps = sneaks = false;
		arms = null;
		eager = exact = false;
		c = game.contestants.get(id);
		if (game.phase() != was) {
			was = game.phase();
			// Nobody is off in the very moment it says go.
			if (was == Phase.FIGHT) startAt = now + level(8, 5, 3, 0) + random.nextInt(level(14, 9, 6, 3));
			knewAt = now;
			known.clear();
			had = c == null ? 0 : c.kills;
		}
		if (me.isDeadOrDying()) {
			if (me.deathTime > 14) bots.revive(this);
			return;
		}
		if (bots.still) {
			if (me.isUsingItem()) me.stopUsingItem();
			move();
			return;
		}
		live();
		move();
	}

	/** Where it goes next, up to this many steps. */
	List<Vec3> ahead(int most) {
		return next >= way.size() ? List.of() : way.subList(next, Math.min(way.size(), next + most)).stream().map(Walk.Step::spot).toList();
	}

	/** A new life, or a new round: nothing it had in mind counts any more. */
	void fresh() {
		way = List.of();
		wayTo = null;
		foe = null;
		digs = null;
		spot = null;
		block = null;
		mark = null;
		until = step = stuck = tries = actAt = 0;
		dodgeUntil = runUntil = blockUntil = foeAt = strikeAt = bows = awayAt = 0;
		moodAt = rushUntil = guardAt = backUntil = biteAt = reelAt = reelUntil = 0;
		holds = false;
		sized = null;
		leaves.clear();
		seenOf = null;
		hides = axeUntil = lapseUntil = 0;
		sawAt = -1000;
		known.clear();
		knewAt = now;
	}

	private void live() {
		if (guarding() && now > blockUntil + 1) lower();
		// Nobody walks around with a drawn bow when there's no one left to shoot at.
		if (me.isUsingItem() && !eating() && !guarding() && now - sawAt > 30) me.stopUsingItem();
		if (me.isSpectator()) {
			hover();
			floated = true;
			return;
		}
		if (floated) {
			floated = false;
			spot = null;
		}
		if (me.isInWater() || me.isInLava()) jumps = true;
		if (game.handsTied(me)) {
			if (game.phase() == Phase.COUNTDOWN) idle();
			return;
		}
		switch (game.phase()) {
			case FIGHT -> {
				if (c != null && Game.fighting(c, me)) play();
			}
			case LOBBY -> lobby();
			case ENDED -> rest();
			default -> idle();
		}
	}

	private void play() {
		// Whoever moves on a red light is out of luck, so nobody does.
		if (game.twists.redLight() && (level > 0 || random.nextInt(80) > 0)) {
			if (foe != null && foe.isAlive()) looks = foe.getEyePosition();
			if (foe != null) hit(foe);
			return;
		}
		if (now < startAt) {
			glance();
			return;
		}
		if ((now + id.hashCode()) % 3 == 0) notice();
		if (saves()) return;
		if (now % 10 == 0) dress();
		boolean own = game.play != null ? game.play.bot(this) : game.goals.bot(this);
		if (!own) brawl();
	}

	// What it can do: fighting

	/** The usual: find someone, fight them, take what's useful, and look after itself. */
	void brawl() {
		LivingEntity who = foe();
		if (c.kills > had) {
			had = c.kills;
			if (cocky && random.nextInt(3) == 0) bow(2 + random.nextInt(3));
		}
		if (flees(who)) return;
		if ((who == null || me.distanceTo(who) > 12) && bows()) return;
		if (takes(who)) return;
		if (who == null || leaves(who)) {
			if (!mend()) wander();
			return;
		}
		fight(who);
	}

	/** Someone far away who did nothing to it isn't worth a fight right away. It has other things to do first. */
	private boolean leaves(LivingEntity who) {
		int until = leaves.computeIfAbsent(who.getUUID(), id -> now + Math.round((1.2f - brave) * (40 + random.nextInt(170))));
		if (now >= until) return false;
		boolean told = bots.hunted(who.getUUID()) || c.hurtBy.containsKey(who.getUUID()) && game.clock - c.hurtBy.get(who.getUUID()) < 100;
		if (!told && me.distanceTo(who) > 13 && game.fighters().size() > 2) return true;
		leaves.put(who.getUUID(), now);
		return false;
	}

	/** Whoever it's after, picked again every now and then. Null when there's nobody. */
	LivingEntity foe() {
		if (now >= foeAt || foe == null || !foe.isAlive() || foe instanceof ServerPlayer p && !fair(p)) {
			foeAt = now + 7 + random.nextInt(8);
			foe = pick();
		}
		return foe;
	}

	/** Goes after this one from now on. */
	void after(LivingEntity who) {
		foe = who;
		foeAt = now + 20;
	}

	LivingEntity mind() {
		return foe;
	}

	/** Someone to fight: against it, in the round, and not hidden. */
	boolean fair(ServerPlayer p) {
		Contestant o = game.contestants.get(p.getUUID());
		return o != null && c != null && o != c && c.against(o) && Game.fighting(o, p) && p.level() == me.level() && (!p.isInvisible() || me.distanceToSqr(p) < 25);
	}

	// Who it knows about

	/** Looks and listens. It doesn't know about anyone it can't see or hear, just like everybody else. */
	private void notice() {
		for (Contestant o : game.contestants.values()) {
			ServerPlayer p = game.player(o);
			if (p == null || !fair(p)) {
				known.remove(o.id);
				continue;
			}
			double far = me.distanceTo(p);
			boolean hurt = c.hurtBy.containsKey(o.id) && game.clock - c.hurtBy.get(o.id) < 40;
			boolean told = hurt || bots.hunted(o.id) || p.isCurrentlyGlowing() || far < (p.isShiftKeyDown() ? 2.5 : p.isSprinting() || p.hurtTime > 0 || p.getAttackStrengthScale(0) < 0.9f ? 15 : 9);
			if (!told && (far > 72 || !faces(p) || !me.hasLineOfSight(p))) continue;
			Known before = known.get(o.id);
			boolean fresh = before == null || now - before.last > 100;
			known.put(o.id, new Known(p.position(), now, fresh ? now + level(9, 6, 3, 1) + random.nextInt(level(9, 6, 4, 2)) : before.from));
			knewAt = now;
		}
	}

	/** Whether someone is in front of its eyes. */
	private boolean faces(Entity who) {
		return flat(who.position().subtract(me.position())).dot(flat(me.getLookAngle())) > 0.2;
	}

	private boolean knows(UUID who) {
		Known k = known.get(who);
		return k != null && now >= k.from && now - k.last < 160;
	}

	/** Where someone is, as far as it knows. */
	private Vec3 where(LivingEntity who) {
		Known k = known.get(who.getUUID());
		return k == null || now - k.last < 12 ? who.position() : k.at;
	}

	/** Where it would look for someone: after a while without seeing anybody, it has a rough idea. */
	private Vec3 hunch() {
		if (now - knewAt < level(160, 120, 90, 60)) return null;
		ServerPlayer near = null;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer p = game.player(o);
			if (p != null && fair(p) && (near == null || me.distanceToSqr(p) < me.distanceToSqr(near))) near = p;
		}
		if (near == null) return null;
		double blur = Math.min(9, me.distanceTo(near) * 0.3);
		BlockPos at = walk().ground(BlockPos.containing(near.position().add(random.nextGaussian() * blur, 0, random.nextGaussian() * blur)), 5, 8);
		return at == null ? near.position() : Vec3.atBottomCenterOf(at);
	}

	private ServerPlayer pick() {
		ServerPlayer best = null;
		double least = Double.MAX_VALUE;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer p = game.player(o);
			if (p == null || !fair(p) || !knows(o.id)) continue;
			double far = me.distanceTo(p), worth = far + bots.after(o.id, this) * 5 + p.getHealth() * 0.25;
			if (p == foe) worth -= 5;
			if (bots.hunted(o.id)) worth -= 60;
			if (c.hurtBy.containsKey(o.id) && game.clock - c.hurtBy.get(o.id) < 100) worth -= 9;
			if (far < 40 && !me.hasLineOfSight(p)) worth += 9;
			if (game.clock < o.safeUntil) worth += 12;
			// The easy ones leave people alone a bit more than each other, and nobody has all of them on their heels.
			if (level == 0 && !(p instanceof Bot)) worth += 8;
			if (!(p instanceof Bot) && !bots.hunted(o.id) && bots.after(o.id, this) > 1) worth += 25;
			if (worth < least) {
				least = worth;
				best = p;
			}
		}
		return best;
	}

	float health() {
		return me.getHealth() / Math.max(1, me.getMaxHealth());
	}

	double far(Entity who) {
		return me.distanceTo(who);
	}

	/** Goes after someone and fights them, with whatever is best for how far away they are. */
	void fight(LivingEntity who) {
		foe = who;
		foeAt = Math.max(foeAt, now + 1);
		// Something big is closer than its middle.
		double far = me.distanceTo(who) - Math.max(0, who.getBbWidth() / 2 - 0.35);
		boolean sees = me.hasLineOfSight(who);
		if (sees) sawAt = now;
		if (far > 5 && mend()) {
			looks = who.getEyePosition();
			if (far < 16) move(away(who.position()), false);
			return;
		}
		if (bites(who, far)) return;
		if (powers(who, far, sees)) return;
		if (!guarding() && (reels(who, far, sees) || shoots(who, far, sees))) return;
		if (me.isUsingItem() && me.getUsedItemHand() == InteractionHand.MAIN_HAND && !eating() && !guarding()) me.stopUsingItem();
		// Nothing gets through a shield, except an axe.
		hides = who.isBlocking() && far < 5 ? hides + 1 : Math.max(0, hides - 3);
		if (hides > AXE[grade]) axeUntil = now + 12;
		if (now < axeUntil && arms == null) arms = s -> Recaps.itemId(s).endsWith("_axe");
		if (!guarding()) wield();
		if (waits(who, far, sees)) return;
		if (far > reach() + 0.6 || !sees) {
			chase(who, far);
			if (sees) guard(who, far);
			if (far < 5 && sees) looks = eyes(who);
			// A click too early. Everyone does that.
			if (sees && far < reach() + 1.8 && now >= strikeAt && aims(14) && random.nextInt(game.combat.on() ? 3 : new int[] {9, 18, 30, 50, 80}[grade]) == 0) {
				Flair.swing(me);
				strikeAt = now + CLICK[grade] + random.nextInt(3);
			}
		} else {
			looks = eyes(who);
			circle(who, far);
		}
		hit(who);
	}

	/** Goes straight in from now on, because this can't wait. */
	void rush() {
		rushUntil = now + 2;
	}

	/** Not always straight in: it has a look at them first, and keeps its distance between two goes. */
	private boolean waits(LivingEntity who, double far, boolean sees) {
		if (now < rushUntil || !(who instanceof ServerPlayer) || game.play instanceof Shoves) return false;
		if (!who.getUUID().equals(sized)) {
			sized = who.getUUID();
			holds = me.hurtTime == 0 && random.nextFloat() < new float[] {0.3f, 0.85f, 0.85f, 0.5f, 0.2f}[grade] - brave * 0.35f;
			moodAt = now + 16 + random.nextInt(level(50, 42, 32, 22));
		}
		boolean open = opening(who, far);
		if (now >= moodAt) {
			holds = !holds && !open && random.nextFloat() < (grade == 0 ? 0.3f : level(0.75f, 0.65f, 0.35f, 0.15f)) - brave * 0.25f;
			moodAt = now + (holds ? 18 + random.nextInt(level(48, 38, 28, 20)) : 44 + random.nextInt(70));
		} else if (holds && (me.hurtTime > 0 || open && level > 0)) {
			// Whoever hits it, or can't hit back right now, has it coming.
			holds = false;
			moodAt = now + 40 + random.nextInt(40);
		}
		if (!holds || !sees || far > 10 || far < reach() - 0.4) return false;
		waited++;
		looks = eyes(who);
		if (now >= turnAt) {
			circles = random.nextBoolean() ? 1 : -1;
			turnAt = now + 14 + random.nextInt(26);
		}
		Vec3 to = flat(who.position().subtract(me.position()));
		move(to.scale(far < 4.4 ? -0.9 : far > 6.4 ? 0.7 : 0).add(new Vec3(-to.z, 0, to.x).scale(circles * 0.75)), false);
		guard(who, far);
		return true;
	}

	/** Someone who's busy, looks the other way or is nearly gone. */
	private boolean opening(LivingEntity who, double far) {
		if (who.getHealth() < who.getMaxHealth() * 0.3f) return true;
		if (who.isUsingItem() && !who.isBlocking() && far < 8) return true;
		return flat(me.position().subtract(who.position())).dot(flat(who.getLookAngle())) < -0.3;
	}

	/** It's going badly, so it takes a few steps back and has a bite, also with someone on its heels. True while that keeps it busy. */
	private boolean bites(LivingEntity who, double far) {
		if (eating()) {
			looks = middle(who);
			move(away(who.position()), false);
			return true;
		}
		if (far > 12 || now < biteAt || health() > (level > 2 ? 0.6f : 0.5f) - brave * 0.15f || cure() < 0) {
			backUntil = 0;
			return false;
		}
		if (backUntil == 0) backUntil = now + level(16, 16, 11, 6) + random.nextInt(level(34, 28, 14, 7));
		if (now < backUntil && far < 6) {
			run(who.position());
			return true;
		}
		backUntil = 0;
		// Not every time, or nobody would ever get it.
		biteAt = now + level(220, 160, 70, 25) + random.nextInt(level(80, 80, 50, 15));
		if (guarding()) lower();
		if (!mend()) return false;
		looks = middle(who);
		return true;
	}

	double reach() {
		return me.entityInteractionRange();
	}

	static Vec3 middle(LivingEntity who) {
		return who.position().add(0, who.getBbHeight() * 0.72, 0);
	}

	/** Where it thinks someone's middle is. It sees everything a moment late, so whoever suddenly turns around gets away from its sword. */
	private Vec3 eyes(LivingEntity who) {
		if (!who.getUUID().equals(seenOf) || now - seenAt > 2) java.util.Arrays.fill(seen, who.position());
		seenOf = who.getUUID();
		seenAt = now;
		seen[now % seen.length] = who.position();
		int late = LATE[grade];
		Vec3 then = seen[Math.floorMod(now - late, seen.length)], before = seen[Math.floorMod(now - late - 2, seen.length)];
		Vec3 goes = then.subtract(before).scale(0.5 * late * GUESS[grade]);
		double far = goes.horizontalDistance();
		if (far > 2.2) goes = goes.scale(2.2 / far);
		return new Vec3(then.x + goes.x, then.y + who.getBbHeight() * 0.72, then.z + goes.z);
	}

	/** They look its way. */
	private boolean faced(LivingEntity who) {
		return flat(me.position().subtract(who.position())).dot(flat(who.getLookAngle())) > 0.75;
	}

	private void chase(LivingEntity who, double far) {
		Vec3 to = where(who);
		// Not here any more. It has a look around before it goes on.
		if (to != who.position() && me.position().distanceTo(to) < 2.5) {
			known.remove(who.getUUID());
			foe = null;
			knewAt = now;
			return;
		}
		// Someone in the air comes down somewhere.
		if (!who.onGround() && far > 4) {
			BlockPos under = new Walk(me.level()).ground(who.blockPosition(), 0, 8);
			if (under != null) to = Vec3.atBottomCenterOf(under);
		}
		go(to, 1.2);
		// Someone with a bow gets a harder time when it doesn't come straight at them.
		if (level > 0 && heads != null && !exact && far > 6 && who.isUsingItem() && who.getUseItem().is(Items.BOW)) {
			if (now >= turnAt) {
				circles = -circles == 0 ? 1 : -circles;
				turnAt = now + 7 + random.nextInt(12);
			}
			Vec3 aside = flat(heads.add(new Vec3(-heads.z, 0, heads.x).scale(circles * 0.75)));
			if (safe(aside)) heads = aside;
		}
	}

	/** Close by: in and out, and around them. */
	private void circle(LivingEntity who, double far) {
		// Whoever is new to this forgets to do anything at all for a moment, every now and then.
		if (grade < 2 && now >= lapseAt) {
			if (lapseAt > 0) lapseUntil = now + 7 + random.nextInt(grade == 0 ? 20 : 10);
			lapseAt = now + (grade == 0 ? 50 : 110) + random.nextInt(120);
		}
		if (now < lapseUntil) return;
		boolean old = game.combat.on(), stung = me.hurtTime > 0 && me.hurtTime == me.hurtDuration - 1;
		float rested = old ? 1 : me.getAttackStrengthScale(0);
		Vec3 to = flat(who.position().subtract(me.position()));
		if (now >= turnAt || stung && random.nextInt(level(5, 3, 2, 2)) == 0) {
			circles = level < 3 && random.nextInt(5) == 0 ? 0 : circles != 0 && random.nextInt(3) > 0 ? -circles : random.nextBoolean() ? 1 : -1;
			// Good ones never keep going the same way for long, and never for equally long.
			turnAt = now + (grade > 2 ? 5 : 7) + random.nextInt(grade > 2 ? 17 : 24);
		}
		// Out of their reach while its arm rests, and back in for the next hit.
		boolean out = steps && !old && rested < 0.45f && !who.isUsingItem() && faced(who);
		double wants = reach() - (level > 1 ? 0.35 : 0.8);
		// The best know how long their arm still needs, and are only as close as they have to be when it's ready.
		double away = level < 2 || old || leaps ? 0 : Math.min(level > 2 ? 1 : 0.6, (1 - rested) * (level > 2 ? 2.4 : 1.4));
		if (away > 0 && !who.isUsingItem() && faced(who)) wants += away;
		double in = out ? -0.9 : far > wants ? 1 : far < 1.3 ? level > 0 ? level > 1 ? -1 : -0.6 : 0 : far < wants - 0.5 && level > 1 ? level > 2 ? -0.8 : -0.5 : 0.35;
		// Nobody good stays where someone's sword already points.
		if (level > 1 && now > turnAt - 12 && aimedAt(who) && random.nextInt(level > 2 ? 3 : 7) == 0) turnAt = now;
		Vec3 side = new Vec3(-to.z, 0, to.x).scale(circles * (grade == 0 ? 0.08 : level == 0 ? 0.3 : level > 1 ? 1 : 0.85));
		// Letting go of the run for a moment makes the next hit push them away again, and nobody who runs hits harder in the air.
		move(to.scale(in).add(side), in > 0.9 && now >= runUntil && (!leaps || me.onGround()));
		if (me.onGround() && headroom()) {
			// A hit on the way down counts for more.
			if (leaps && !old && rested > 0.4f && rested < 0.8f && far < reach() + 0.3) {
				jumps = true;
			} else if (level > 0 && old && random.nextInt(14) == 0) jumps = true;
			else if (level < 2 && random.nextInt(grade == 0 ? 22 : 36) == 0) jumps = true;
			// Being in the air already takes some of the push out of a hit.
			else if (stung && level > 1 && random.nextInt(level == 3 ? 3 : 5) == 0) jumps = true;
		}
		guard(who, far);
	}

	/** Their eyes are right on it. */
	private boolean aimedAt(LivingEntity who) {
		return middle(me).subtract(who.getEyePosition()).normalize().dot(who.getLookAngle()) > 0.985;
	}

	private boolean headroom() {
		return me.level().getBlockState(BlockPos.containing(me.getX(), me.getY() + me.getBbHeight() + 0.6, me.getZ())).getCollisionShape(me.level(), me.blockPosition()).isEmpty();
	}

	/** Whether it has its shield up, or its sword the way people did before there were shields. */
	private boolean guarding() {
		return me.isUsingItem() && me.getUseItem().has(DataComponents.BLOCKS_ATTACKS);
	}

	private void lower() {
		me.releaseUsingItem();
		guardAt = now + level(34, 20, 7, 2) + random.nextInt(level(50, 34, 12, 4));
	}

	/** What it can hold up against a hit, or null. */
	private InteractionHand cover() {
		for (InteractionHand hand : new InteractionHand[] {InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND}) {
			ItemStack held = me.getItemInHand(hand);
			if (held.has(DataComponents.BLOCKS_ATTACKS) && !me.getCooldowns().isOnCooldown(held)) return hand;
		}
		return null;
	}

	/** Its shield goes up against arrows, while its arm rests and while it waits for a better moment. The better it is, the sooner it thinks of that. */
	private void guard(LivingEntity who, double far) {
		boolean aimed = who.isUsingItem() && (who.getUseItem().is(Items.BOW) || who.getUseItem().is(Items.CROSSBOW) || who.getUseItem().is(Items.TRIDENT)) && who.getTicksUsingItem() > 4;
		boolean rests = !game.combat.on() && me.getAttackStrengthScale(0) < 0.7f && far < 4.5;
		boolean wants = aimed || rests || far > reach() && far < 7 && (holds || game.combat.on() && who instanceof ServerPlayer p && p.getAttackStrengthScale(0) < 1 && far < 4.2);
		// The next hit is on its way.
		if (level > 1 && !game.combat.on() && far < 4.2 && who instanceof ServerPlayer p && p.getAttackStrengthScale(0) > 0.85f && faced(who) && me.getAttackStrengthScale(0) < (level > 2 ? 0.92f : 0.8f)) wants = true;
		// No reason to hide from someone whose own arm rests.
		if (level > 1 && !aimed && !holds && who instanceof ServerPlayer p && p.getAttackStrengthScale(0) < 0.3f) wants = false;
		if (guarding()) {
			if (now > blockUntil || !wants) lower();
			return;
		}
		if (!wants || now < guardAt || me.isUsingItem() || random.nextInt(grade == 0 ? 30 : level(10, 6, 2, 1)) > 0) return;
		InteractionHand hand = cover();
		if (hand == null) return;
		blockUntil = now + 14 + random.nextInt(level(12, 18, 24, 28));
		me.gameMode.useItem(me, me.level(), me.getItemInHand(hand), hand);
		guards++;
	}

	/** Hits them if they're right in front of it, close enough, and it's time. */
	boolean hit(LivingEntity who) {
		if (me.isUsingItem() || !who.isAlive() || now < lapseUntil) return false;
		double far = reach();
		if (me.distanceTo(who) > far + 2 + who.getBbWidth() / 2) return false;
		// A little next to them still counts, but never from further away than anyone else could.
		Vec3 eye = me.getEyePosition(), to = eye.add(me.getLookAngle().scale(far - 0.1));
		if (!who.getBoundingBox().contains(eye)) {
			Optional<Vec3> at = who.getBoundingBox().inflate(0.1).clip(eye, to);
			if (at.isEmpty() || !clear(eye, at.get())) return false;
		}
		boolean clicks = game.combat.on() || me.getAttackStrengthScale(0) >= 1 && game.settings.noCooldown;
		if (!clicks) {
			if (me.getAttackStrengthScale(0) < patience) {
				ready = false;
				return false;
			}
			if (!ready) {
				ready = true;
				strikeAt = Math.max(strikeAt, now + (REACT[grade] == 0 ? 0 : random.nextInt(REACT[grade] + 1)));
			}
			// Already in the air: the best moment is on the way down.
			if ((level > 1 || leaps) && !me.onGround() && me.getDeltaMovement().y > 0 && !me.isInWater()) return false;
		}
		if (now < strikeAt) return false;
		strikeAt = now + (clicks ? CLICK[grade] + random.nextInt(grade == 0 ? 6 : level > 2 ? 1 : 3) : 1);
		ready = false;
		patience = (float) Math.clamp(WAITS[grade] + random.nextGaussian() * SLIPS[grade], 0.25, 0.98);
		steps = random.nextFloat() < STEPS[grade];
		leaps = random.nextFloat() < LEAPS[grade];
		strike(who);
		runUntil = now + (level > 1 ? 3 : 0);
		return true;
	}

	void strike(Entity who) {
		me.resetLastActionTime();
		me.attack(who);
		swing();
	}

	void swing() {
		Flair.swing(me);
		game.onSwing(me);
	}

	private boolean clear(Vec3 from, Vec3 to) {
		return me.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me)).getType() == HitResult.Type.MISS;
	}

	/** Hits whoever comes too close while it's busy with something else. */
	void swat() {
		LivingEntity who = foe();
		if (who == null || me.distanceTo(who) > reach() + 0.6 || !me.hasLineOfSight(who)) return;
		wield();
		looks = middle(who);
		hit(who);
	}

	/** Shoots at someone if it has something to shoot with. True while it's busy with that. */
	boolean shoot(LivingEntity who) {
		boolean sees = me.hasLineOfSight(who);
		if (sees) sawAt = now;
		return shoots(who, me.distanceTo(who), sees);
	}

	/** Takes or keeps a place: gets there, and fights whoever comes close. */
	void guard(Vec3 at, double reach) {
		LivingEntity who = foe();
		double there = Math.hypot(at.x - me.getX(), at.z - me.getZ());
		if (who != null && me.distanceTo(who) < 7 && there < reach + 8 && me.hasLineOfSight(who)) {
			fight(who);
			return;
		}
		if (there > reach * 0.7 || Math.abs(at.y - me.getY()) > 4) {
			go(at, reach * 0.5);
			return;
		}
		if (mend()) return;
		if (who != null && shoot(who)) return;
		if (who != null && me.hasLineOfSight(who)) looks = middle(who);
		else glance();
	}

	/** Straight to a spot, whatever is there. */
	void steer(Vec3 where, boolean fast) {
		Vec3 way = where.subtract(me.position());
		if (way.horizontalDistance() < 0.12) return;
		heads = flat(way);
		runs = fast;
	}

	/** Goes this way whatever is there. */
	void head(Vec3 way, boolean fast) {
		heads = flat(way);
		runs = fast;
	}

	/** Walks around near a spot. */
	void roam(Vec3 middle, double reach) {
		if (spot == null || now >= until) {
			until = now + 60 + random.nextInt(100);
			Walk walk = walk();
			for (int i = 0; i < 6; i++) {
				double turn = random.nextDouble() * Math.PI * 2, out = Math.sqrt(random.nextDouble()) * reach;
				BlockPos at = walk.ground(BlockPos.containing(middle.x + Math.cos(turn) * out, me.getY(), middle.z + Math.sin(turn) * out), 3, 4);
				if (at == null) continue;
				spot = Vec3.atBottomCenterOf(at);
				break;
			}
			if (spot == null) return;
		}
		if (go(spot, 1)) until = Math.min(until, now + random.nextInt(25));
	}

	/** Its hero's powers, when there's someone to use them on. */
	private boolean powers(LivingEntity who, double far, boolean sees) {
		if (!game.heroes.on() || now < powerAt || !sees || far > 14) return false;
		powerAt = now + 30 + random.nextInt(level == 0 ? 160 : 60);
		looks = middle(who);
		boolean big = random.nextInt(3) == 0;
		me.setShiftKeyDown(big);
		game.heroes.use(me);
		me.setShiftKeyDown(false);
		return false;
	}

	/** Bows, crossbows, tridents and things to throw. True while it's busy with that. */
	private boolean shoots(LivingEntity who, double far, boolean sees) {
		ItemStack held = me.getMainHandItem();
		boolean drawing = me.isUsingItem() && me.getUsedItemHand() == InteractionHand.MAIN_HAND && (held.is(Items.BOW) || held.is(Items.CROSSBOW) || held.is(Items.TRIDENT));
		if (!drawing) {
			boolean close = weapon() >= 0;
			if (!sees || far < (close ? 7 : 2.5) || far > 48 || me.isUsingItem()) return false;
			int slot = held.is(Items.CROSSBOW) && CrossbowItem.isCharged(held) ? me.getInventory().getSelectedSlot() : gun();
			if (slot < 0) return throwsAt(who, far);
			hold(slot);
			held = me.getMainHandItem();
			off = scatter(far);
			if (!(held.is(Items.CROSSBOW) && CrossbowItem.isCharged(held))) me.gameMode.useItem(me, me.level(), held, InteractionHand.MAIN_HAND);
		}
		double speed = held.is(Items.TRIDENT) ? 2.5 : held.is(Items.CROSSBOW) ? 3.15 : 3;
		looks = lead(who, speed, 0.05).add(off);
		// Never standing still for it.
		if (now >= turnAt) {
			circles = random.nextBoolean() ? 1 : -1;
			turnAt = now + 12 + random.nextInt(20);
		}
		Vec3 to = flat(who.position().subtract(me.position()));
		if (level > 0) move(new Vec3(-to.z, 0, to.x).scale(circles).add(to.scale(far > 26 ? 0.8 : far < 9 ? -0.8 : 0)), false);
		if (held.is(Items.CROSSBOW)) {
			if (CrossbowItem.isCharged(held)) {
				if (me.isUsingItem()) me.releaseUsingItem();
				else if (aims(6)) me.gameMode.useItem(me, me.level(), held, InteractionHand.MAIN_HAND);
			} else if (me.getTicksUsingItem() > 26) me.releaseUsingItem();
			return true;
		}
		int full = held.is(Items.TRIDENT) ? 12 : far < 12 ? 14 : 21;
		if (me.getTicksUsingItem() < full) return true;
		if (!sees && now - sawAt > 25) {
			me.stopUsingItem();
			return false;
		}
		if (sees && aims(5) || me.getTicksUsingItem() > full + 25) me.releaseUsingItem();
		return true;
	}

	/** A fishing rod before the sword, the way people who are good at the old fighting open a combo. */
	private boolean reels(LivingEntity who, double far, boolean sees) {
		if (level < 2 || !game.combat.on() || !(who instanceof ServerPlayer)) return false;
		if (now < reelUntil) {
			looks = eyes(who);
			go(who.position(), 1.2);
			looks = eyes(who);
			return true;
		}
		if (now < reelAt || !sees || far < 3.4 || far > 8 || me.isUsingItem()) return false;
		int slot = find(s -> s.is(Items.FISHING_ROD));
		if (slot < 0) return false;
		hold(slot);
		looks = lead(who, 1.5, 0.03);
		go(who.position(), 1.2);
		looks = lead(who, 1.5, 0.03);
		if (!aims(6)) return true;
		me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND);
		reelUntil = now + 5;
		reelAt = now + level(0, 0, 60, 22) + random.nextInt(level(1, 1, 60, 16));
		return true;
	}

	/** Something in the hand that flies when it's used. */
	private boolean throwsAt(LivingEntity who, double far) {
		if (now < throwAt || far > 22) return false;
		int slot = find(s -> s.is(Items.SNOWBALL) || s.is(Items.EGG) || s.is(Items.WIND_CHARGE) || bad(s));
		if (slot < 0) return false;
		hold(slot);
		ItemStack held = me.getMainHandItem();
		boolean potion = bad(held);
		if (potion && far > 10) return false;
		looks = lead(who, potion ? 0.6 : 1.5, held.is(Items.WIND_CHARGE) ? 0 : potion ? 0.05 : 0.03);
		if (far > 9) chase(who, far);
		if (!aims(9)) return true;
		me.gameMode.useItem(me, me.level(), held, InteractionHand.MAIN_HAND);
		throwAt = now + (potion ? 60 : 9 + level(12, 8, 4, 1) + random.nextInt(8));
		return true;
	}

	/** Throws or shoots whatever is in this slot at someone, once it's aimed. For the games that are all about that. */
	boolean fling(int slot, LivingEntity who, double speed, double fall) {
		hold(slot);
		looks = lead(who, speed, fall).add(off);
		if (now < throwAt || !aims(level(7, 5, 4, 3))) return false;
		me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND);
		off = scatter(me.distanceTo(who));
		throwAt = now + level(16, 10, 6, 3) + random.nextInt(6);
		return true;
	}

	private int level(int easy, int normal, int hard, int insane) {
		return level == 0 ? easy : level == 1 ? normal : level == 2 ? hard : insane;
	}

	/** How far off this shot will be. */
	private Vec3 scatter(double far) {
		double by = far * SCATTER[grade] / 100.0;
		return new Vec3(random.nextGaussian() * by * 0.6, random.nextGaussian() * by * 0.4, random.nextGaussian() * by * 0.6);
	}

	/** Where to look to hit someone with something that flies this fast and falls this much. */
	private Vec3 lead(LivingEntity who, double speed, double fall) {
		Vec3 at = who.position().add(0, who.getBbHeight() * 0.6, 0), goes = who instanceof ServerPlayer p ? game.speed(p) : who.getDeltaMovement();
		double time = at.distanceTo(me.getEyePosition()) / speed * 1.04;
		at = at.add(goes.multiply(1, 0.25, 1).scale(time * LEAD[grade]));
		return at.add(0, 0.5 * fall * time * time, 0);
	}

	/** Whether it already looks where it wants to, give or take this many degrees. */
	boolean aims(double most) {
		if (looks == null) return true;
		Vec3 to = looks.subtract(me.getEyePosition());
		return to.lengthSqr() < 0.01 || Math.toDegrees(Math.acos(Math.clamp(to.normalize().dot(me.getLookAngle()), -1, 1))) < most;
	}

	void look(Vec3 at) {
		looks = at;
	}

	// Looking after itself

	/** Runs when it's going badly and there's something to eat. Gives back whether that keeps it busy. */
	private boolean flees(LivingEntity who) {
		if (now < runUntil && who != null) return false;
		if (who == null) return false;
		double far = me.distanceTo(who);
		// Two at once is one too many, for a while.
		if (now >= awayAt && health() < 0.55f - brave * 0.2f && crowd() > 1) awayAt = now + 260;
		boolean many = awayAt - now > 180;
		// Only the one in front of it: the fight itself has room for a bite.
		if (!many) return false;
		if (far > 5 && mend()) {
			looks = who.getEyePosition();
			move(away(who.position()), false);
			return true;
		}
		if (far > 11) return false;
		run(who.position());
		if (far > 2.2 && far < 7 && now >= wallAt && builds() && blocks() > 5 && me.onGround() && me.hasLineOfSight(who)) {
			// A block or two in their way buys time for a bite.
			Vec3 to = flat(who.position().subtract(me.position()));
			BlockPos at = BlockPos.containing(me.getX() + to.x * 1.4, me.getY() + 0.1, me.getZ() + to.z * 1.4);
			strikeAt = 0;
			if (!soft(at)) at = at.above();
			lay(at);
			wallAt = now + 7 + random.nextInt(8);
		}
		return true;
	}

	/** How many are close enough to hit it soon. */
	private int crowd() {
		int count = 0;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer p = game.player(o);
			if (p != null && fair(p) && me.distanceToSqr(p) < 50 && knows(o.id)) count++;
		}
		return count;
	}

	/** Gets away from a spot, without running into a corner or off an edge. */
	void run(Vec3 from) {
		if (spot == null || now >= until || flat(spot.subtract(me.position())).lengthSqr() < 0.001 || me.position().distanceToSqr(spot) < 4) {
			until = now + 40;
			spot = farthest(from, 13);
		}
		go(spot, 1.5);
	}

	/** Somewhere to stand about this far away, as far as possible from a spot and not at the very edge. */
	Vec3 farthest(Vec3 from, double reach) {
		Walk walk = walk();
		Vec3 best = me.position();
		double most = -1e9;
		for (int i = 0; i < 12; i++) {
			double turn = Math.PI * i / 6 + random.nextDouble() * 0.4, out = reach * (0.6 + random.nextDouble() * 0.5);
			BlockPos at = walk.ground(BlockPos.containing(me.getX() + Math.cos(turn) * out, me.getY(), me.getZ() + Math.sin(turn) * out), 4, 5);
			if (at == null) continue;
			double worth = Math.sqrt(at.distToCenterSqr(from)) - Math.max(0, Math.sqrt(at.distSqr(game.center)) - game.reach() * 0.75) * 1.5;
			if (worth > most) {
				most = worth;
				best = Vec3.atBottomCenterOf(at);
			}
		}
		return best;
	}

	private boolean eating() {
		return me.isUsingItem() && (me.getUseItem().has(DataComponents.FOOD) || me.getUseItem().is(Items.POTION));
	}

	/** Eats or drinks something when that helps. True while it does. */
	boolean mend() {
		if (eating()) return true;
		if (now < eatAt || me.isUsingItem()) return false;
		int slot = health() < 0.75f ? cure() : -1;
		if (slot < 0 && (me.getFoodData().getFoodLevel() < 14 || health() < 0.8f && me.getFoodData().needsFood())) slot = find(s -> s.has(DataComponents.FOOD) && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.ENCHANTED_GOLDEN_APPLE) && !odd(s));
		if (slot < 0 && now >= drinkAt) {
			drinkAt = now + 200;
			slot = find(s -> s.is(Items.POTION) && good(s) && !has(s));
		}
		if (slot < 0) return false;
		hold(slot);
		ItemStack held = me.getMainHandItem();
		if (held.is(Items.SPLASH_POTION)) {
			looks = me.position().add(0, -1, 0);
			if (me.getXRot() > 70) {
				me.gameMode.useItem(me, me.level(), held, InteractionHand.MAIN_HAND);
				eatAt = now + 15;
			}
			return true;
		}
		me.gameMode.useItem(me, me.level(), held, InteractionHand.MAIN_HAND);
		eatAt = now + (me.isUsingItem() ? 0 : 60);
		if (me.isUsingItem()) bites++;
		return me.isUsingItem();
	}

	/** Something that heals, or -1. */
	private int cure() {
		int apple = find(s -> s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE));
		if (apple >= 0 && !me.getCooldowns().isOnCooldown(me.getInventory().getItem(apple))) return apple;
		return find(s -> s.is(Items.SPLASH_POTION) && good(s));
	}

	private static boolean odd(ItemStack s) {
		return s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO) || s.is(Items.PUFFERFISH) || s.is(Items.CHORUS_FRUIT) || s.is(Items.CHICKEN) || s.is(Items.SUSPICIOUS_STEW);
	}

	private static boolean good(ItemStack potion) {
		PotionContents inside = potion.get(DataComponents.POTION_CONTENTS);
		if (inside == null) return false;
		boolean any = false;
		for (MobEffectInstance e : inside.getAllEffects()) {
			if (!e.getEffect().value().isBeneficial()) return false;
			any = true;
		}
		return any;
	}

	private static boolean bad(ItemStack potion) {
		PotionContents inside = potion.is(Items.SPLASH_POTION) ? potion.get(DataComponents.POTION_CONTENTS) : null;
		if (inside == null) return false;
		for (MobEffectInstance e : inside.getAllEffects()) if (!e.getEffect().value().isBeneficial()) return true;
		return false;
	}

	private boolean has(ItemStack potion) {
		for (MobEffectInstance e : potion.get(DataComponents.POTION_CONTENTS).getAllEffects()) if (!me.hasEffect(e.getEffect())) return false;
		return true;
	}

	/** Falling into nothing: whatever it has to get back is worth a try. */
	private boolean saves() {
		if (me.onGround() || me.getDeltaMovement().y > -0.35 || me.isInWater() || me.getAbilities().flying || me.isFallFlying()) return false;
		if (next < way.size() && way.get(next).by() == Walk.By.LEAP && me.getY() > way.get(next).feet() - 0.6) return false;
		for (int d = 0; d < 14; d++) if (solid(me.getX(), me.getY() - d - 0.5, me.getZ())) return false;
		if (level > 0 && me.getAbilities().mayfly && !me.getAbilities().flying) {
			me.getAbilities().flying = true;
			return false;
		}
		BlockPos near = null;
		double least = 900;
		Walk walk = new Walk(me.level());
		for (int i = 0; i < 16; i++) {
			double turn = Math.PI * i / 8, out = 2 + (i % 4) * 3;
			BlockPos at = walk.ground(BlockPos.containing(me.getX() + Math.cos(turn) * out, me.getY() + 3, me.getZ() + Math.sin(turn) * out), 6, 8);
			if (at != null && at.distToCenterSqr(me.position()) < least) {
				least = at.distToCenterSqr(me.position());
				near = at;
			}
		}
		if (near == null) return false;
		Vec3 to = Vec3.atBottomCenterOf(near);
		heads = flat(to.subtract(me.position()));
		int rocket = find(s -> s.is(Items.FIREWORK_ROCKET) && Goals.marked(s, "tool"));
		if (rocket >= 0 && level > 0) use(rocket);
		int pearl = find(s -> s.is(Items.ENDER_PEARL));
		if (level < 2 || pearl < 0 || me.isUsingItem() || now < throwAt) return true;
		throwAt = now + 40;
		hold(pearl);
		double far = to.distanceTo(me.position());
		looks = to.add(0, 1 + far * 0.12, 0);
		face(looks, 90);
		me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND);
		return true;
	}

	// Things

	Inventory bag() {
		return me.getInventory();
	}

	/** The first slot with something like this, the hotbar first, or -1. */
	int find(Predicate<ItemStack> what) {
		for (int i = 0; i < 36; i++) {
			ItemStack s = bag().getItem(i);
			if (!s.isEmpty() && what.test(s)) return i;
		}
		return -1;
	}

	/** Takes what's in this slot in its hand. */
	void hold(int slot) {
		if (slot < 0) return;
		if (slot >= 9) {
			int to = bag().getSelectedSlot();
			for (int i = 0; i < 9; i++) if (bag().getItem(i).isEmpty()) {
				to = i;
				break;
			}
			ItemStack was = bag().getItem(to);
			bag().setItem(to, bag().getItem(slot));
			bag().setItem(slot, was);
			slot = to;
		}
		if (bag().getSelectedSlot() == slot) return;
		if (me.isUsingItem() && me.getUsedItemHand() == InteractionHand.MAIN_HAND) me.stopUsingItem();
		bag().setSelectedSlot(slot);
	}

	/** Uses what's in its hand, or in this slot, once. */
	void use(int slot) {
		if (slot < 0 || me.isUsingItem()) return;
		hold(slot);
		me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	/** How hard something hits up close. Not exact, but it always knows which of two is better. */
	static double might(ItemStack s) {
		if (s.isEmpty()) return 0;
		String id = Recaps.itemId(s);
		double tier = tier(id);
		if (id.endsWith("_sword")) return 4 + tier;
		if (id.endsWith("_axe")) return 3.4 + tier;
		return switch (id) {
			case "mace" -> 6;
			case "trident" -> 5.5;
			default -> id.endsWith("_spear") ? 3 + tier : id.endsWith("_pickaxe") || id.endsWith("_shovel") ? 1.5 + tier * 0.5 : id.equals("stick") || id.endsWith("_rod") ? 0.5 : 0;
		};
	}

	private static double tier(String id) {
		return id.startsWith("netherite") ? 4 : id.startsWith("diamond") ? 3 : id.startsWith("iron") ? 2 : id.startsWith("stone") || id.startsWith("copper") || id.startsWith("chainmail") ? 1 : id.startsWith("golden") || id.startsWith("wooden") ? 0.2 : 0;
	}

	/** Its best weapon for up close, or -1. */
	private int weapon() {
		int best = -1;
		double most = 0;
		for (int i = 0; i < 36; i++) {
			double might = might(bag().getItem(i));
			if (might > most) {
				most = might;
				best = i;
			}
		}
		return best;
	}

	void wield() {
		int rather = arms == null ? -1 : find(arms);
		if (rather >= 0) {
			hold(rather);
			return;
		}
		int best = weapon();
		if (best >= 0 && might(me.getMainHandItem()) < might(bag().getItem(best))) hold(best);
	}

	/** Something that shoots, with what it needs to shoot. */
	private int gun() {
		boolean arrows = find(s -> s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)) >= 0 || me.getOffhandItem().is(Items.ARROW);
		return find(s -> arrows && (s.is(Items.BOW) || s.is(Items.CROSSBOW)) || s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s) || s.is(Items.TRIDENT) && s.getCount() > 0 && weapon() != slotOf(s));
	}

	private int slotOf(ItemStack s) {
		for (int i = 0; i < 36; i++) if (bag().getItem(i) == s) return i;
		return -1;
	}

	private static double plate(ItemStack s) {
		String id = s.isEmpty() ? "" : Recaps.itemId(s);
		return id.endsWith("_helmet") || id.endsWith("_chestplate") || id.endsWith("_leggings") || id.endsWith("_boots") ? 1 + (id.startsWith("golden") ? 0.8 : tier(id)) : 0;
	}

	/** Puts on what's better than what it wears, and keeps something useful in the other hand. */
	private void dress() {
		if (game.settings.goal.ownGear()) return;
		for (int i = 0; i < 36; i++) {
			ItemStack s = bag().getItem(i);
			double plate = plate(s);
			if (plate == 0) continue;
			var slot = s.get(DataComponents.EQUIPPABLE).slot();
			ItemStack worn = me.getItemBySlot(slot);
			if (Goals.isPartOfGoal(worn) || !worn.isEmpty() && plate(worn) >= plate) continue;
			me.setItemSlot(slot, s.copy());
			bag().setItem(i, worn.copy());
			return;
		}
		if (me.isUsingItem() || !me.getOffhandItem().isEmpty() && (me.getOffhandItem().is(Items.SHIELD) || me.getOffhandItem().is(Items.TOTEM_OF_UNDYING))) return;
		int other = find(s -> s.is(Items.TOTEM_OF_UNDYING));
		if (other < 0) other = find(s -> s.is(Items.SHIELD));
		if (other < 0) return;
		ItemStack was = me.getOffhandItem().copy();
		me.setItemInHand(InteractionHand.OFF_HAND, bag().getItem(other).copy());
		bag().setItem(other, was);
	}

	/** Whether it could use this more than what it has. */
	boolean wants(ItemStack s) {
		if (s.isEmpty()) return false;
		if (might(s) > 1.5) {
			int have = weapon();
			return have < 0 || might(bag().getItem(have)) < might(s);
		}
		if (plate(s) > 0) return plate(me.getItemBySlot(s.get(DataComponents.EQUIPPABLE).slot())) < plate(s);
		if (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE) || s.is(Items.TOTEM_OF_UNDYING) || s.is(Items.ENDER_PEARL)) return true;
		if (s.is(Items.SHIELD)) return !me.getOffhandItem().is(Items.SHIELD);
		if (s.is(Items.BOW) || s.is(Items.CROSSBOW)) return find(o -> o.is(s.getItem())) < 0;
		if (s.is(Items.ARROW)) return find(o -> o.is(Items.ARROW) && o.getCount() > 20) < 0;
		if (s.has(DataComponents.FOOD)) return !odd(s) && find(o -> o.has(DataComponents.FOOD) && o.getCount() > 4) < 0;
		return s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.SNOWBALL) || s.getItem() instanceof BlockItem && builds() && blocks() < 24 && brick(s);
	}

	/** Chests to empty and things on the ground, as long as nobody is on its heels. */
	private boolean takes(LivingEntity who) {
		double danger = who == null ? 99 : me.distanceTo(who);
		if (danger < 7) return false;
		boolean armed = weapon() >= 0 && might(bag().getItem(weapon())) >= 5;
		if (now % 12 == 0 || block == null && now % 4 == 0) {
			Vec3 best = null;
			block = null;
			double near = Math.min(danger * 0.8, armed ? 12 : 40);
			for (ItemEntity item : me.level().getEntitiesOfClass(ItemEntity.class, me.getBoundingBox().inflate(Math.min(near, 14), 4, Math.min(near, 14)))) {
				double far = me.distanceTo(item);
				if (far < near && !item.hasPickUpDelay() && wants(item.getItem())) {
					near = far;
					best = item.position();
				}
			}
			for (BlockPos at : game.treasure.chests()) {
				double far = Math.sqrt(at.distToCenterSqr(me.position()));
				if (far < near && me.level().getBlockEntity(at) instanceof ChestBlockEntity chest && !chest.isEmpty() && holds(chest)) {
					near = far;
					best = Vec3.atBottomCenterOf(at);
					block = at;
				}
			}
			mark = null;
			spot = best;
			step = 0;
		}
		if (spot == null) return false;
		if (block != null) return empties(block);
		if (go(spot, 0.6)) spot = null;
		return true;
	}

	private boolean holds(ChestBlockEntity chest) {
		for (int i = 0; i < chest.getContainerSize(); i++) if (wants(chest.getItem(i))) return true;
		return false;
	}

	/** Takes what it can use out of a chest, one thing at a time like anyone would. */
	boolean empties(BlockPos at) {
		if (!(me.level().getBlockEntity(at) instanceof ChestBlockEntity chest)) return false;
		Vec3 middle = Vec3.atCenterOf(at);
		if (!go(middle.add(0, -0.5, 0), 2.4)) return true;
		looks = middle;
		if (++step < 8 || step % level(9, 6, 4, 2) != 0) return true;
		if (step == 8 || step == 9) me.level().playSound(null, at, net.minecraft.sounds.SoundEvents.CHEST_OPEN, net.minecraft.sounds.SoundSource.BLOCKS, 0.5f, 1);
		for (int i = 0; i < chest.getContainerSize(); i++) {
			ItemStack s = chest.getItem(i);
			if (!wants(s)) continue;
			// Whatever doesn't fit stays in the chest.
			ItemStack rest = s.copy();
			if (!bag().add(rest)) continue;
			chest.setItem(i, rest);
			return true;
		}
		block = null;
		return false;
	}

	// Building

	/** Whether it may place and break things here. */
	boolean builds() {
		return me.getAbilities().mayBuild && !me.gameMode.getGameModeForPlayer().isBlockPlacingRestricted();
	}

	/** Something to stand on. */
	private static boolean brick(ItemStack s) {
		return s.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().isSolidRender() && !s.is(Items.TNT) && !s.has(DataComponents.FOOD);
	}

	int blocks() {
		int count = 0;
		for (int i = 0; i < 36; i++) if (brick(bag().getItem(i))) count += bag().getItem(i).getCount();
		return count;
	}

	private boolean soft(BlockPos at) {
		return me.level().getBlockState(at).canBeReplaced();
	}

	boolean solid(double x, double y, double z) {
		BlockPos at = BlockPos.containing(x, y, z);
		return !me.level().getBlockState(at).getCollisionShape(me.level(), at).isEmpty();
	}

	/** Puts a block there, against whatever is next to it. True once something is there. */
	boolean lay(BlockPos at) {
		if (!soft(at)) return true;
		int slot = find(Brain::brick);
		if (slot < 0 || now < strikeAt || me.isUsingItem()) return false;
		return lay(at, slot);
	}

	boolean lay(BlockPos at, int slot) {
		if (me.getEyePosition().distanceToSqr(Vec3.atCenterOf(at)) > 25) return false;
		for (Direction side : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP}) {
			BlockPos by = at.relative(side);
			if (soft(by)) continue;
			hold(slot);
			Vec3 touch = Vec3.atCenterOf(by).add(Vec3.atLowerCornerOf(side.getOpposite().getUnitVec3i()).scale(0.5));
			looks = touch;
			me.setShiftKeyDown(true);
			var done = me.gameMode.useItemOn(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(touch, side.getOpposite(), by, false));
			strikeAt = now + level(9, 6, 4, 2);
			if (done.consumesAction()) {
				swing();
				return true;
			}
			return false;
		}
		return false;
	}

	/** Uses what it holds on a block, or presses it. */
	void press(BlockPos at, Direction side) {
		Vec3 touch = Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(0.5));
		looks = touch;
		me.gameMode.useItemOn(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(touch, side, at, false));
		swing();
	}

	/** Punches a block once, for the games where that already does something. */
	void punch(BlockPos at) {
		looks = Vec3.atCenterOf(at);
		me.gameMode.handleBlockBreakAction(at, Action.START_DESTROY_BLOCK, Direction.UP, me.level().getMaxY(), -1);
		me.gameMode.handleBlockBreakAction(at, Action.ABORT_DESTROY_BLOCK, Direction.UP, me.level().getMaxY(), -1);
		swing();
	}

	/** Breaks a block, with the best tool it has. True while there's still something there. */
	boolean mine(BlockPos at) {
		ServerLevel level = me.level();
		BlockState state = level.getBlockState(at);
		if (state.isAir() || state.getDestroySpeed(level, at) < 0) {
			digs = null;
			return false;
		}
		looks = Vec3.atCenterOf(at);
		if (me.getEyePosition().distanceToSqr(looks) > 26) return true;
		int best = -1;
		float fast = me.getMainHandItem().getDestroySpeed(state);
		for (int i = 0; i < 36; i++) {
			float speed = bag().getItem(i).getDestroySpeed(state);
			if (speed > fast) {
				fast = speed;
				best = i;
			}
		}
		if (best >= 0) hold(best);
		if (!at.equals(digs)) {
			if (digs != null) me.gameMode.handleBlockBreakAction(digs, Action.ABORT_DESTROY_BLOCK, Direction.UP, level.getMaxY(), -1);
			if (!aims(40)) return true;
			digs = at;
			dug = 0;
			me.gameMode.handleBlockBreakAction(at, Action.START_DESTROY_BLOCK, Direction.UP, level.getMaxY(), -1);
			swing();
			return !level.getBlockState(at).isAir();
		}
		dug += state.getDestroyProgress(me, level, at);
		minedAt = now;
		if (now % 5 == 0) swing();
		if (dug < 1.05f) return true;
		me.gameMode.handleBlockBreakAction(at, Action.STOP_DESTROY_BLOCK, Direction.UP, level.getMaxY(), -1);
		digs = null;
		return !level.getBlockState(at).isAir();
	}

	// Getting around

	static Vec3 flat(Vec3 v) {
		double length = Math.hypot(v.x, v.z);
		return length < 0.001 ? Vec3.ZERO : new Vec3(v.x / length, 0, v.z / length);
	}

	Vec3 away(Vec3 from) {
		return flat(me.position().subtract(from));
	}

	Walk walk() {
		boolean builds = builds();
		return new Walk(me.level()).lays(builds ? Math.min(blocks(), 100) : 0).digs(builds && !strolls && (stuck > 1 || eager && stuck > 0) ? this::work : null).tall(me.getBbHeight()).eager(eager && builds && blocks() > 0).keeps(at -> game.play != null && game.play.firm(at))
			.drops((int) me.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) + (health() > 0.7f && stuck > 0 ? 3 : 0)).avoids(this::shuns);
	}

	/** How long it would take to get through a block with the best thing it carries, in ticks. */
	private double work(BlockPos at) {
		BlockState state = me.level().getBlockState(at);
		float hard = state.getDestroySpeed(me.level(), at), best = state.requiresCorrectToolForDrops() ? 0.01f : 0.033f;
		if (hard < 0) return Double.MAX_VALUE;
		for (int i = 0; i < 36; i++) {
			ItemStack s = bag().getItem(i);
			if (!s.isEmpty()) best = Math.max(best, s.getDestroySpeed(state) * (state.requiresCorrectToolForDrops() && !s.isCorrectToolForDrops(state) ? 0.01f : 0.033f));
		}
		return hard / best * (me.isInWater() ? 5 : 1);
	}

	private double shuns(BlockPos at) {
		return (me.level().getWorldBorder().isWithinBounds(at) ? 0 : 60) + (game.play == null ? 0 : game.play.risk(at));
	}

	/** Walks to a spot. True once it's close enough. */
	boolean go(Vec3 to, double close) {
		Vec3 at = me.position();
		double far = Math.hypot(to.x - at.x, to.z - at.z);
		if (far <= close && Math.abs(to.y - at.y) < 2.3) {
			way = List.of();
			tries = 0;
			return true;
		}
		if (now < dodgeUntil) {
			move(dodge, false);
			if (me.onGround() && me.horizontalCollision) jumps = true;
			return false;
		}
		boolean lost = next >= way.size(), moved = wayTo == null || wayTo.distanceTo(to) > Math.max(1, far * 0.2), old = now - wayAt > (wayWhole ? 90 : 30), strayed = !lost && strays();
		if ((lost || moved || old || strayed) && now - searchedAt > (lost ? 5 : 8) && (me.onGround() || me.isInWater() || me.onClimbable()) && bots.maySearch()) {
			searchedAt = now;
			finds++;
			Walk walk = walk();
			// When the last way led nowhere, it thinks about this one a bit longer.
			List<Walk.Step> found = walk.find(at, to, close, (far > 40 ? 1500 : 900) * (blind > 0 ? 4 : 1));
			Vec3 end = found.isEmpty() ? at : found.getLast().spot();
			blind = walk.whole() || Math.hypot(to.x - end.x, to.z - end.z) < far - 5 ? 0 : blind > 3 ? -8 : blind + 1;
			way = walk.smooth(at, found);
			next = 0;
			wayAt = now;
			wayTo = to;
			wayWhole = walk.whole();
		}
		if (next < way.size()) follow();
		else if (far < 6 && safe(flat(to.subtract(at)))) move(to.subtract(at), false);
		unstick();
		return false;
	}

	/** Whether the last way it looked for went all the way. */
	boolean gets() {
		return wayWhole;
	}

	private boolean strays() {
		Walk.Step s = way.get(next);
		Vec3 from = next == 0 ? me.position() : way.get(next - 1).spot(), to = s.spot(), at = me.position();
		if (at.y < Math.min(from.y, to.y) - 1.6) return true;
		double length = Math.hypot(to.x - from.x, to.z - from.z), along = length < 0.01 ? 0 : Math.clamp(((at.x - from.x) * (to.x - from.x) + (at.z - from.z) * (to.z - from.z)) / (length * length), 0, 1);
		return Math.hypot(at.x - from.x - (to.x - from.x) * along, at.z - from.z - (to.z - from.z) * along) > 2.4;
	}

	private void follow() {
		Vec3 at = me.position();
		Walk.Step s = way.get(next);
		Vec3 to = s.spot();
		double far = Math.hypot(to.x - at.x, to.z - at.z);
		boolean last = next == way.size() - 1;
		if (far < (last || s.by() == Walk.By.LEAP ? 0.3 : 0.5) && Math.abs(at.y - to.y) < 0.9 && (s.by() != Walk.By.LAY || me.onGround()) && (s.by() != Walk.By.LEAP || me.onGround()) && (s.by() != Walk.By.PILE || at.y >= to.y - 0.1)) {
			if (++next >= way.size()) return;
			s = way.get(next);
			to = s.spot();
			far = Math.hypot(to.x - at.x, to.z - at.z);
		}
		Vec3 dir = flat(to.subtract(at));
		boolean long_ = far > 2.5 || way.size() - next > 3;
		exact = s.by() != Walk.By.WALK;
		switch (s.by()) {
			case WALK, DROP -> {
				heads = dir;
				runs = long_ && s.by() == Walk.By.WALK;
				if (me.horizontalCollision && me.onGround() && to.y > at.y + 0.1) jumps = true;
				if (runs && far > 5 && hopping(dir)) jumps = true;
			}
			case JUMP -> {
				heads = dir;
				if (me.onGround() && to.y - at.y > 0.45 && far < 1.45) jumps = true;
				if (me.onGround() && me.horizontalCollision) jumps = true;
			}
			case SWIM -> {
				heads = dir;
				jumps = to.y >= at.y - 0.4;
			}
			case CLIMB -> {
				heads = far > 0.15 ? dir : null;
				jumps = to.y > at.y;
			}
			case LEAP -> {
				heads = far > 0.25 || me.onGround() ? dir : null;
				runs = true;
				if (me.onGround() && far > 1.1 && !solid(at.x + dir.x * 0.32, at.y - 0.4, at.z + dir.z * 0.32)) jumps = true;
			}
			case LAY -> {
				BlockPos under = s.at().below();
				if (soft(under)) {
					// To the edge, crouching, and the next one goes in front.
					sneaks = true;
					heads = far > 0.85 ? dir : null;
					looks = Vec3.atCenterOf(under);
					if (far < 1.35 && me.onGround() && !lay(under) && blocks() == 0) way = List.of();
				} else {
					sneaks = way.size() - next > 1 && way.get(next + 1).by() == Walk.By.LAY;
					heads = dir;
				}
			}
			case PILE -> {
				BlockPos under = s.at().below();
				heads = far > 0.2 ? dir : null;
				looks = Vec3.atCenterOf(under).add(0, -0.4, 0);
				if (me.onGround()) jumps = far < 0.35;
				if (at.y > to.y - 0.02 && soft(under)) {
					strikeAt = 0;
					if (!lay(under) && blocks() == 0) way = List.of();
				}
			}
			case DIG -> {
				boolean busy = false;
				for (int h = 1; h >= 0 && !busy; h--) if (!me.level().getBlockState(s.at().above(h)).getCollisionShape(me.level(), s.at().above(h)).isEmpty()) busy = mine(s.at().above(h));
				if (!busy) heads = dir;
			}
		}
	}

	/** Jumping while running, for a while, where there's plenty of room for it. Some do that a lot. */
	private boolean hopping(Vec3 dir) {
		if (level == 0 || !me.onGround() || !me.isSprinting() || me.isUsingItem() || game.play != null && !game.settings.goal.ownGear() || me.getFoodData().getFoodLevel() < 9) return false;
		if (now >= hopAt) {
			hopUntil = random.nextFloat() < 0.15f + hops * level(0, 0.5f, 0.7f, 0.85f) ? now + 30 + random.nextInt(90) : 0;
			hopAt = now + 60 + random.nextInt(120);
		}
		if (now >= hopUntil || !headroom()) return false;
		for (int d = 1; d <= 5; d++) {
			double x = me.getX() + dir.x * d, z = me.getZ() + dir.z * d;
			if (!floor(x, z) || !floor(x - dir.z, z + dir.x) || !floor(x + dir.z, z - dir.x) || d < 5 && solid(x, me.getY() + 1.2, z)) return false;
		}
		return true;
	}

	private float level(float easy, float normal, float hard, float insane) {
		return level == 0 ? easy : level == 1 ? normal : level == 2 ? hard : insane;
	}

	/** When it wants to move and doesn't, it tries something else. */
	private void unstick() {
		if (here == null || me.position().distanceTo(here) > 3.5) {
			here = me.position();
			tries = 0;
		} else if (++tries >= 300 && tries % 50 == 0 && free()) return;
		if (now % 25 != 0) return;
		boolean wants = (heads != null || !way.isEmpty()) && now - minedAt > 8;
		if (wants && me.position().distanceToSqr(wasAt) < 0.35) {
			stuck++;
			stucks++;
			snags.add(new BlockPos[] {me.blockPosition(), wayTo == null ? me.blockPosition() : BlockPos.containing(wayTo)});
			if (snags.size() > 40) snags.remove();
			way = List.of();
			wayTo = null;
			double turn = random.nextDouble() * Math.PI * 2;
			dodge = new Vec3(Math.cos(turn), 0, Math.sin(turn));
			dodgeUntil = now + 8 + random.nextInt(8);
			if (me.onGround()) jumps = true;
		} else if (stuck > 0 && now % 100 == 0) stuck--;
		wasAt = me.position();
	}

	/** Really stuck, like under a pier. It gets put on dry ground close by, though nobody should see that happen. */
	private boolean free() {
		if (game.settings.goal.arena != null || game.settings.goal.ownGear() || foe != null && far(foe) < 5 && me.hasLineOfSight(foe)) return false;
		boolean seen = bots.people().stream().anyMatch(p -> p.level() == me.level() && p.distanceTo(me) < 14);
		if (seen && (tries < 500 || !me.isInWater())) return false;
		Walk walk = walk();
		for (int i = 0; i < 16; i++) {
			double turn = random.nextDouble() * Math.PI * 2, out = 3 + random.nextInt(6);
			BlockPos at = walk.ground(BlockPos.containing(me.getX() + Math.cos(turn) * out, me.getY(), me.getZ() + Math.sin(turn) * out), 4, 4);
			if (at == null || !me.level().getFluidState(at).isEmpty()) continue;
			game.moveTo(me, Vec3.atBottomCenterOf(at), me.getYRot());
			stuck = tries = 0;
			here = null;
			way = List.of();
			wayTo = null;
			wasAt = me.position();
			return true;
		}
		return false;
	}

	/** Goes this way for now, unless there's nothing to stand on. */
	void move(Vec3 where, boolean fast) {
		Vec3 dir = flat(where);
		if (dir == Vec3.ZERO) return;
		if (me.onGround() && !safe(dir)) {
			Vec3 found = null;
			for (int i = 1; i <= 6 && found == null; i++) {
				double turn = Math.toRadians((i + 1) / 2 * 45 * (i % 2 == 0 ? 1 : -1));
				Vec3 other = new Vec3(dir.x * Math.cos(turn) - dir.z * Math.sin(turn), 0, dir.x * Math.sin(turn) + dir.z * Math.cos(turn));
				if (safe(other)) found = other;
			}
			circles = -circles;
			if (found == null) return;
			dir = found;
			fast = false;
		}
		heads = dir;
		runs = fast;
		if (me.onGround() && me.horizontalCollision && headroom()) jumps = true;
	}

	/** Whether there's a floor that way, and it isn't fire. */
	boolean safe(Vec3 dir) {
		double drift = Math.hypot(me.getDeltaMovement().x, me.getDeltaMovement().z);
		for (double d = 0.5; d <= 1.2 + drift * 2; d += 0.6) if (!floor(me.getX() + dir.x * d, me.getZ() + dir.z * d)) return false;
		return true;
	}

	private boolean floor(double x, double z) {
		int y = (int) Math.floor(me.getY() + 0.01);
		for (int d = -1; d <= 3; d++) {
			BlockPos at = BlockPos.containing(x, y - d, z);
			BlockState state = me.level().getBlockState(at);
			if (state.getFluidState().is(FluidTags.LAVA) || state.is(net.minecraft.tags.BlockTags.FIRE)) return false;
			if (state.getFluidState().is(FluidTags.WATER)) return true;
			if (!state.getCollisionShape(me.level(), at).isEmpty()) return game.play == null || game.play.risk(at.above()) < 5;
		}
		return false;
	}

	void jump() {
		jumps = true;
	}

	void sneak() {
		sneaks = true;
	}

	/** From one place to the next, with nothing in mind. */
	void wander() {
		if (spot == null || now >= until) {
			until = now + 200 + random.nextInt(200);
			spot = hunch();
			if (spot == null) {
				BlockPos at = game.supplySpot(me.level());
				spot = at == null ? me.position() : Vec3.atBottomCenterOf(at);
			} else knewAt = now - level(60, 60, 45, 40);
		}
		strolls = true;
		if (go(spot, 2)) until = Math.min(until, now + random.nextInt(40));
		strolls = false;
	}

	// When there's nothing to play

	private void glance() {
		if (spot == null || now >= until) {
			until = now + 20 + random.nextInt(50);
			List<ServerPlayer> near = me.level().getPlayers(p -> p != me && p.distanceToSqr(me) < 1600);
			spot = near.isEmpty() || random.nextInt(3) == 0 ? me.getEyePosition().add(random.nextGaussian() * 8, random.nextGaussian(), random.nextGaussian() * 8) : near.get(random.nextInt(near.size())).getEyePosition();
		}
		looks = spot;
	}

	/** Waiting, the way people wait: looking around, a hop, a punch in the air, and a bow for whoever bows to it. */
	private void idle() {
		glance();
		if (bows()) return;
		if (now >= greetAt) for (ServerPlayer p : bots.people()) {
			if (!p.isShiftKeyDown() || p.level() != me.level() || p.isSpectator() || me.distanceToSqr(p) > 49 || flat(me.position().subtract(p.position())).dot(flat(p.getLookAngle())) < 0.8) continue;
			spot = p.getEyePosition();
			until = now + 40;
			bow(2 + random.nextInt(2));
			greetAt = now + 70 + random.nextInt(60);
			return;
		}
		if (now < fidgetAt) return;
		fidgetAt = now + 50 + random.nextInt(260);
		switch (random.nextInt(6)) {
			case 0, 1 -> jumps = true;
			case 2 -> Flair.swing(me);
			case 3 -> bow(1 + random.nextInt(3));
			case 4 -> bag().setSelectedSlot(random.nextInt(9));
			default -> {
			}
		}
	}

	/** Crouches a few times in a row, from a moment from now. */
	private void bow(int times) {
		bowAt = now + 5 + random.nextInt(9);
		bows = times;
	}

	/** True while it's at it. */
	private boolean bows() {
		if (bows <= 0 || now < bowAt) return false;
		int into = now - bowAt;
		if (into >= bows * 7) {
			bows = 0;
			return false;
		}
		sneaks = into % 7 < 4;
		return true;
	}

	/** Out of the round: it floats along with whoever is still in it. */
	private void hover() {
		if (now % 80 == 1 || spot == null) {
			List<ServerPlayer> still = new ArrayList<>();
			game.eachFighter((o, p) -> still.add(p));
			ServerPlayer who = still.isEmpty() ? null : still.get(random.nextInt(still.size()));
			mark = who == null ? null : who.getUUID();
			double turn = random.nextDouble() * Math.PI * 2;
			spot = new Vec3(Math.cos(turn) * 5, 2.5 + random.nextDouble() * 2, Math.sin(turn) * 5);
		}
		ServerPlayer who = mark == null ? null : game.server.getPlayerList().getPlayer(mark);
		Vec3 at = who != null && who.level() == me.level() ? who.position() : Vec3.atBottomCenterOf(game.center), to = at.add(spot).subtract(me.position());
		looks = at.add(0, 1, 0);
		if (to.length() > 60) me.setPos(at.add(spot));
		else if (to.length() > 0.3) me.setPos(me.position().add(to.scale(Math.min(0.12, 0.9 / to.length()))));
		me.setDeltaMovement(Vec3.ZERO);
	}

	/** In the lobby: a stroll, or a fight in the ring when someone wants one. */
	private void lobby() {
		if (game.lobby == null || game.lobby.middle == null) return;
		Ring ring = game.lobby.ring;
		if (ring.fights(me)) {
			LivingEntity near = null;
			for (ServerPlayer p : me.level().players()) if (p != me && ring.fights(p) && (near == null || me.distanceToSqr(p) < me.distanceToSqr(near))) near = p;
			if (near != null) {
				if (rang) spot = null;
				rang = false;
				fight(near);
				return;
			}
			// They're gone for a moment: time for a bite, a bow, or a step to the middle.
			if (!rang) {
				spot = null;
				if (guarding()) lower();
				if (cocky || random.nextInt(4) == 0) bow(1 + random.nextInt(3));
			}
			rang = true;
			if (mend() || bows()) return;
			roam(ring.middle(), 3);
			return;
		}
		// Over the edge and in.
		if (ring.awaits(id)) {
			steer(ring.middle(), true);
			looks = ring.middle().add(0, 1.6, 0);
			return;
		}
		if (spot == null || now >= until) {
			until = now + 80 + random.nextInt(160);
			BlockPos island = game.lobby.middle.offset(0, 0, LobbyMap.SQUARE_Z);
			BlockPos at = walk().ground(island.offset(random.nextInt(21) - 10, 1, random.nextInt(21) - 10), 4, 5);
			spot = Vec3.atBottomCenterOf(at == null ? island : at);
		}
		go(spot, 1.2);
	}

	private void snowballs(double most) {
		int ball = find(s -> s.is(Items.SNOWBALL));
		if (ball < 0 || now % 160 > 40 + level * 20) return;
		ServerPlayer near = nearest(most);
		if (near != null && me.hasLineOfSight(near)) fling(ball, near, 1.5, 0.03);
	}

	private ServerPlayer nearest(double most) {
		ServerPlayer best = null;
		for (ServerPlayer p : me.level().players()) {
			double far = p == me || p.isSpectator() || !p.isAlive() ? 99 : me.distanceTo(p);
			if (far < most) {
				most = far;
				best = p;
			}
		}
		return best;
	}

	/** After a round: whoever won jumps for joy, and in the break everyone throws snowballs. */
	private void rest() {
		if (game.isBetweenRounds() && game.settings.breakSnow && game.settings.goal.arena == null && game.breakLeft() > 40) {
			ServerPlayer who = nearest(18);
			if (who != null) {
				looks = lead(who, 1.5, 0.03).add(off);
				move(new Vec3(-flat(who.position().subtract(me.position())).z, 0, flat(who.position().subtract(me.position())).x).scale(circles), false);
				if (now >= turnAt) {
					circles = random.nextBoolean() ? 1 : -1;
					turnAt = now + 15 + random.nextInt(25);
				}
				if (now >= throwAt && aims(8) && me.hasLineOfSight(who)) {
					throwAt = now + level(30, 20, 12, 8) + random.nextInt(14);
					off = scatter(me.distanceTo(who));
					swing();
				}
				return;
			}
		}
		idle();
		// Whoever won can't stand still.
		if (c == null || c.lives <= 0 || bows > 0) return;
		if (random.nextInt(18) == 0) jumps = true;
		else if (random.nextInt(60) == 0) bow(2 + random.nextInt(4));
		else if (random.nextInt(40) == 0) Flair.swing(me);
	}

	// All of it comes together

	private void move() {
		// Nobody's hand is steady, least of all right after a hit.
		if (now >= offAt || me.hurtTime > 0 && me.hurtTime == me.hurtDuration - 1) {
			offAt = now + 5 + random.nextInt(12);
			float by = WOBBLE[grade] * (me.hurtTime > 0 ? 1.1f : 0.6f);
			offYaw = (float) random.nextGaussian() * by;
			offPitch = (float) random.nextGaussian() * by * 0.6f;
		}
		drift += (offYaw - drift) * 0.25f;
		sink += (offPitch - sink) * 0.25f;
		if (looks != null) face(looks, TURN[grade]);
		else if (heads != null) face(me.getEyePosition().add(ahead()), TURN[grade]);
		else spin = tilt = 0;
		me.setShiftKeyDown(sneaks);
		me.setJumping(jumps);
		if (heads == null) {
			me.zza = me.xxa = 0;
			me.setSprinting(false);
			return;
		}
		double yaw = Math.toRadians(me.getYRot());
		float ahead = (float) (-heads.x * Math.sin(yaw) + heads.z * Math.cos(yaw)), left = (float) (heads.x * Math.cos(yaw) + heads.z * Math.sin(yaw)), much = sneaks ? 0.3f : me.isUsingItem() ? 0.2f : 1;
		me.zza = ahead * much;
		me.xxa = left * much;
		me.setSprinting(runs && ahead > 0.7f && !sneaks && !me.isUsingItem() && (me.getFoodData().getFoodLevel() > 6 || me.getAbilities().mayfly));
	}

	/** Where its eyes go on the way: ahead, and to the side every now and then. */
	private Vec3 ahead() {
		if (now >= peekAt) {
			peekAt = now + 30 + random.nextInt((int) (220 - nosy * 120));
			peekUntil = now + 7 + random.nextInt(16);
			peek = (12 + random.nextFloat() * 28) * (random.nextBoolean() ? 1 : -1);
		}
		double turn = exact || now >= peekUntil ? 0 : Math.toRadians(peek), x = heads.x * Math.cos(turn) - heads.z * Math.sin(turn), z = heads.x * Math.sin(turn) + heads.z * Math.cos(turn);
		return new Vec3(x * 6, exact ? -1.2 : -0.35 - nosy * 0.6, z * 6);
	}

	/** Turns towards a spot the way a hand does it: quick at first, a little too far, and then the last bit. */
	private void face(Vec3 at, float most) {
		Vec3 to = at.subtract(me.getEyePosition());
		boolean sure = most >= 90;
		float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) + (sure ? 0 : drift), pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))) + (sure ? 0 : sink);
		float turn = net.minecraft.util.Mth.wrapDegrees(yaw - me.getYRot()), lift = Math.clamp(pitch, -90, 90) - me.getXRot();
		spin = sure ? Math.clamp(turn * 0.7f, -most, most) : Math.clamp(spin * GLIDE[grade] + turn * PULL[grade], -most, most);
		tilt = sure ? Math.clamp(lift * 0.7f, -most, most) : Math.clamp(tilt * GLIDE[grade] + lift * PULL[grade], -most, most);
		me.setYRot(me.getYRot() + spin);
		me.setXRot(Math.clamp(me.getXRot() + tilt, -90, 90));
		me.setYHeadRot(me.getYRot());
	}
}
