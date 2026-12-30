package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Everything the twists do in a round. */
class Twists {
	private final Game game;
	private final Set<Twist> active = new LinkedHashSet<>();
	private Set<Twist> last = Set.of();

	Twists(Game game) {
		this.game = game;
	}

	/** Works out this round's twists: the chosen ones, plus random others. */
	void choose() {
		Settings settings = game.settings;
		active.clear();
		active.addAll(settings.twists);
		Set<Twist> surprises = new LinkedHashSet<>();
		for (int i = 0; i < settings.randomTwists; i++) {
			List<Twist> choices = new ArrayList<>(List.of(Twist.values()));
			choices.removeIf(t -> active.contains(t) || t.opposite() != null && active.contains(t.opposite()) || t == Twist.TNT_RAIN && !settings.tntExplodes);
			// Not the same surprise twice in a row, as long as there is something else.
			List<Twist> fresh = choices.stream().filter(t -> !last.contains(t)).toList();
			if (!fresh.isEmpty()) choices = fresh;
			if (choices.isEmpty()) break;
			Twist twist = choices.get(game.random().nextInt(choices.size()));
			active.add(twist);
			surprises.add(twist);
		}
		last = surprises;
	}

	String names() {
		return String.join(", ", active.stream().map(t -> t.label).toList());
	}

	/** For /mp twists: what's on this round, and what each one does. */
	void tell(ServerPlayer player) {
		if (active.isEmpty()) {
			player.sendSystemMessage(Component.literal(game.phase().running() ? "No twists this round." : "No round is on.").withStyle(ChatFormatting.GRAY));
			return;
		}
		for (Twist twist : active) player.sendSystemMessage(Component.literal(twist.label + ": ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(twist.description).withStyle(ChatFormatting.GRAY)));
	}

	boolean on(Twist twist) {
		return active.contains(twist);
	}

	private int power(Twist twist) {
		return game.settings.power(twist);
	}

	private static Component line(String before, Twist twist) {
		return Component.literal(before + twist.label + ". ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(twist.description).withStyle(ChatFormatting.GRAY));
	}

	/** Ones that only make sense from the start. */
	private static final Set<Twist> FROM_THE_START = Set.of(Twist.GLASS);

	/** Adds a random one in the middle of the fight. Null when there's nothing left to add. */
	Twist surprise() {
		List<Twist> choices = new ArrayList<>(List.of(Twist.values()));
		choices.removeIf(t -> active.contains(t) || FROM_THE_START.contains(t) || t.opposite() != null && active.contains(t.opposite()) || t == Twist.TNT_RAIN && !game.settings.tntExplodes);
		if (choices.isEmpty()) return null;
		Twist twist = choices.get(game.random().nextInt(choices.size()));
		active.add(twist);
		game.eachFighter((c, p) -> apply(twist, p));
		game.broadcast(line("New twist: ", twist));
		game.title(Component.literal(twist.label + "!").withStyle(ChatFormatting.LIGHT_PURPLE), Component.literal(twist.description).withStyle(ChatFormatting.GRAY), 50);
		game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.4f);
		return twist;
	}

	/** Twists that are only here for a moment, and when they go. */
	private final java.util.Map<Twist, Integer> borrowed = new java.util.HashMap<>();

	/** On for the whole round, not just for a moment. */
	boolean stays(Twist twist) {
		return active.contains(twist) && !borrowed.containsKey(twist);
	}

	/** Switches one on for a while. Its opposite makes room when it was only here for a moment too. */
	void borrow(Twist twist, int ticks) {
		if (twist.opposite() != null && borrowed.containsKey(twist.opposite())) giveBack(twist.opposite());
		if (active.contains(twist) && !borrowed.containsKey(twist)) return;
		borrowed.put(twist, game.clock + ticks);
		if (active.add(twist)) game.eachFighter((c, p) -> apply(twist, p));
	}

	private void giveBack(Twist twist) {
		borrowed.remove(twist);
		if (twist == Twist.DOUBLE_JUMP) game.eachFighter((c, p) -> grounded(p));
		active.remove(twist);
		game.eachContestant((c, p) -> {
			for (Twist.Change change : twist.changes) Game.setModifier(p, change.attribute(), id(twist), 0, change.operation());
			if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
		});
		game.eachFighter((c, p) -> game.flash(p, Component.literal(twist.label + " is over").withStyle(ChatFormatting.GRAY)));
	}

	/** What a twist gives or changes on someone who starts, or comes back. */
	private void apply(Twist twist, ServerPlayer player) {
		for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), change.amount(power(twist)), change.operation());
	}

	/** For the big title, or empty without twists. */
	String title() {
		if (active.isEmpty()) return "";
		return active.size() <= 2 ? String.join(" + ", active.stream().map(t -> t.label).toList()) + "!" : active.size() + " twists!";
	}

	int startingHearts(int normal) {
		return on(Twist.GLASS) ? power(Twist.GLASS) : normal;
	}

	// Changes to players

	/** Every twist has its own name for its changes, so several can touch the same thing. */
	private static Identifier id(Twist twist) {
		return Matchpoint.id("twist_" + twist.name().toLowerCase(java.util.Locale.ROOT));
	}

	/** The round is over. */
	void end() {
		active.removeAll(borrowed.keySet());
		borrowed.clear();
		moves.clear();
		bangs.clear();
		stoodAt.clear();
		redAt = -1;
		potato = null;
		potatoAt = -1;
	}

	/** How someone's sneak key and dash are doing. */
	private static final class Moves {
		boolean down;
		int pressed = -100;
		int ready;
		boolean jumped;
	}

	private final java.util.Map<java.util.UUID, Moves> moves = new java.util.HashMap<>();
	/** Where someone has been standing, and since when. */
	private record Stood(Vec3 at, int since) {
	}

	private final java.util.Map<java.util.UUID, Stood> stoodAt = new java.util.HashMap<>();

	/** Whoever went down here blows up at this tick. */
	private record Bang(ServerPlayer who, ServerLevel level, Vec3 at, int when) {
	}

	private final List<Bang> bangs = new ArrayList<>();
	/** Who has the bomb, and when it goes off. Without one, when the next one comes. */
	private java.util.UUID potato;
	private int potatoAt = -1, passedAt;
	/** When the light turned red, or -1. */
	private int redAt = -1;

	void prepare(Contestant c, ServerPlayer player) {
		stoodAt.remove(player.getUUID());
		for (Twist twist : active) apply(twist, player);
	}

	static void clear(ServerPlayer player) {
		for (Twist twist : Twist.values()) {
			for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), 0, change.operation());
		}
		player.removeEffect(MobEffects.DARKNESS);
	}

	/** Whoever could jump twice can't any more. Not for anyone who may fly for another reason. */
	void grounded(ServerPlayer p) {
		if (!on(Twist.DOUBLE_JUMP) && !game.perks.has(p.getUUID(), Perks.Card.AIR) || p.isCreative() || p.isSpectator() || game.owner().isFlying(p) || !p.getAbilities().mayfly) return;
		p.getAbilities().mayfly = false;
		p.getAbilities().flying = false;
		p.onUpdateAbilities();
	}

	// When something happens

	/** Someone who plays went down. */
	void onDeath(ServerPlayer player) {
		if (!on(Twist.EXPLOSIVE)) return;
		bangs.add(new Bang(player, player.level(), player.position(), game.clock + 20));
		player.level().playSound(null, player.blockPosition(), SoundEvents.TNT_PRIMED, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
	}

	/** Someone hurt an enemy. The victim is null when it was the last blow. */
	void onDamage(ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (!attacker.isAlive()) return;
		if (on(Twist.VAMPIRE)) attacker.heal(amount * power(Twist.VAMPIRE) / 100);
		double far = victim == null || victim.level() != attacker.level() ? 0 : victim.distanceTo(attacker);
		if (victim != null && amount > 0) extras(attacker, victim, amount, far);
	}

	/** What else a hit does. None of it sets off the others. */
	private void extras(ServerPlayer attacker, ServerPlayer victim, float amount, double far) {
		Contestant by = game.contestants.get(attacker.getUUID()), c = game.contestants.get(victim.getUUID());
		if (by == null || c == null) return;
		if (on(Twist.POTATO) && attacker.getUUID().equals(potato) && game.clock - passedAt > 10) carry(victim, attacker);
		if (on(Twist.SWITCHEROO) && far > 6 && victim.isAlive() && attacker.isAlive()) {
			Vec3 there = victim.position();
			victim.stopRiding();
			attacker.stopRiding();
			game.moveTo(victim, attacker.position(), victim.getYRot());
			game.moveTo(attacker, there, attacker.getYRot());
			for (ServerPlayer p : List.of(attacker, victim)) {
				p.resetFallDistance();
				Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.2f);
			}
		}
	}

	private void carry(ServerPlayer to, ServerPlayer from) {
		potato = to.getUUID();
		passedAt = game.clock;
		game.flash(to, Component.literal("You have the bomb! Hit someone").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		Game.soundFor(to, SoundEvents.TNT_PRIMED, 1.4f);
		if (from != null) game.flash(from, Component.literal("You passed the bomb to " + to.getPlainTextName()).withStyle(ChatFormatting.GREEN));
	}

	/** For the tests. */
	String potato() {
		ServerPlayer p = potato == null ? null : game.server.getPlayerList().getPlayer(potato);
		return p == null ? "" : p.getPlainTextName();
	}

	private void tickPotato() {
		if (!on(Twist.POTATO)) {
			potato = null;
			potatoAt = -1;
			return;
		}
		ServerPlayer p = potato == null ? null : game.server.getPlayerList().getPlayer(potato);
		boolean holds = p != null && p.isAlive() && game.fighters().stream().anyMatch(c -> c.id.equals(potato));
		if (!holds) {
			if (potato != null || potatoAt < 0) {
				potato = null;
				potatoAt = game.clock + 100;
			}
			if (game.clock < potatoAt || game.fighters().size() < 2 || game.clock < game.settings.graceSeconds * 20) return;
			ServerPlayer first = game.player(game.fighters().get(game.random().nextInt(game.fighters().size())));
			if (first == null) return;
			potatoAt = game.clock + power(Twist.POTATO) * 20;
			carry(first, null);
			game.broadcast(Component.literal(first.getPlainTextName() + " has the bomb!").withStyle(ChatFormatting.RED));
			return;
		}
		int left = potatoAt - game.clock;
		if (left > 0) {
			p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10, 0, false, false));
			if (left % 2 == 0) Flair.send(p.level(), net.minecraft.core.particles.ParticleTypes.SMOKE, p.position().add(0, p.getBbHeight() + 0.3, 0), 3, 0.1, 0.1, 0.01);
			// It ticks faster and faster.
			if (left % (left > 100 ? 20 : left > 40 ? 10 : 4) == 0) {
				p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, left > 40 ? 1 : 1.6f);
				game.steady(p, Hud.Line.CROWD, Component.literal("You have the bomb! " + (left + 19) / 20 + "s").withStyle(ChatFormatting.RED));
			}
			return;
		}
		potato = null;
		potatoAt = game.clock + 160;
		p.level().explode(p, p.getX(), p.getY() + 0.5, p.getZ(), 2.2f, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
		Play.exposed(p);
		p.hurtServer(p.level(), p.damageSources().explosion(null, null), 18);
	}

	// What keeps happening

	private boolean due(Twist twist) {
		return on(twist) && game.clock > 0 && game.clock % (power(twist) * 20) == 0;
	}

	void tick() {
		if (game.settings.twistMinutes > 0 && game.clock > 0 && game.clock % (game.settings.twistMinutes * 1200) == 0) surprise();
		for (var b : List.copyOf(borrowed.entrySet())) if (game.clock >= b.getValue()) giveBack(b.getKey());
		tickMoves();
		if (active.isEmpty()) return;
		RandomSource random = game.random();
		tickPotato();
		if (on(Twist.CLIMB)) game.eachFighter((c, p) -> Play.climb(p));
		if (due(Twist.METEORS)) game.events.meteors(1);
		if (on(Twist.BLOCKS)) {
			// The first one comes right away, so nobody has to wait for the fun.
			if (due(Twist.BLOCKS) || game.clock == 60) game.lucky.hand();
			game.lucky.tick();
		}
		tickClockwork(random);
		if (due(Twist.SWAP)) swapPlaces();
		if (on(Twist.GHOSTS) && game.clock % 5 == 0) game.eachFighter((c, p) -> {
			if (p.isShiftKeyDown()) p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, false, false));
		});
		if (due(Twist.TNT_RAIN)) game.eachFighter((c, p) -> {
			Vec3 at = above(p, random, 5, 14);
			PrimedTnt tnt = new PrimedTnt(p.level(), at.x, at.y, at.z, null);
			tnt.setFuse(50);
			p.level().addFreshEntity(tnt);
		});
	}

	/** Dashing, jumping twice, and standing still. */
	private void tickMoves() {
		if (game.perks.anyone(Perks.Card.DASH)) game.eachFighter((c, p) -> {
			if (!game.perks.has(c.id, Perks.Card.DASH)) return;
			Moves m = moves.computeIfAbsent(p.getUUID(), id -> new Moves());
			boolean down = p.isShiftKeyDown();
			if (down && !m.down) {
				if (game.clock - m.pressed <= 8 && game.clock >= m.ready) {
					Vec3 look = p.getLookAngle();
					push(p, look.x * 1.6, Math.clamp(look.y * 1.1 + 0.2, 0.15, 0.9), look.z * 1.6);
					p.resetFallDistance();
					game.perks.dashed(c, p);
					m.ready = game.clock + 80;
					m.pressed = -100;
					p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p.getX(), p.getY() + 0.4, p.getZ(), 12, 0.3, 0.2, 0.3, 0.03);
					Game.soundFor(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.6f);
				} else m.pressed = game.clock;
			}
			m.down = down;
			if (game.clock == m.ready && m.ready > 0) Game.soundFor(p, SoundEvents.NOTE_BLOCK_HAT.value(), 2);
		});
		if (on(Twist.DOUBLE_JUMP) || game.perks.anyone(Perks.Card.AIR)) game.eachFighter((c, p) -> {
			if (!on(Twist.DOUBLE_JUMP) && !game.perks.has(c.id, Perks.Card.AIR)) return;
			if (p.isCreative() || game.owner().isFlying(p)) return;
			Moves m = moves.computeIfAbsent(p.getUUID(), id -> new Moves());
			if (p.onGround()) m.jumped = false;
			if (p.getAbilities().flying) {
				// The game thinks they want to fly. They get one jump instead.
				m.jumped = true;
				p.getAbilities().flying = false;
				p.getAbilities().mayfly = false;
				p.onUpdateAbilities();
				Vec3 look = p.getLookAngle();
				push(p, game.speed(p).x * 0.8 + look.x * 0.3, 0.62, game.speed(p).z * 0.8 + look.z * 0.3);
				p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 8, 0.25, 0.05, 0.25, 0.02);
				Game.soundFor(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f);
			} else if (!m.jumped && !p.getAbilities().mayfly) {
				p.getAbilities().mayfly = true;
				p.onUpdateAbilities();
			}
			if (m.jumped) p.resetFallDistance();
		});
	}

	/** The newer ones that happen every so often. */
	private void tickClockwork(RandomSource random) {
		for (Bang bang : List.copyOf(bangs)) {
			if (game.clock < bang.when()) continue;
			bangs.remove(bang);
			bang.level().explode(bang.who(), bang.at().x, bang.at().y + 0.5, bang.at().z, power(Twist.EXPLOSIVE), net.minecraft.world.level.Level.ExplosionInteraction.NONE);
		}
		if (due(Twist.RED_LIGHT)) {
			redAt = game.clock;
			stoodAt.clear();
			game.title(Component.literal("Red light!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Don't move").withStyle(ChatFormatting.GRAY), 30);
			game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f);
		}
		if (redAt >= 0) {
			int since = game.clock - redAt;
			// A moment to come to a stop, then moving hurts.
			if (since == 20) game.eachFighter((c, p) -> stoodAt.put(p.getUUID(), new Stood(p.position(), game.clock)));
			else if (since > 20 && since < 80 && since % 5 == 0) game.eachFighter((c, p) -> {
				Stood s = stoodAt.get(p.getUUID());
				Vec3 now = p.position();
				if (s == null || Math.hypot(s.at().x - now.x, s.at().z - now.z) < 0.6) return;
				stoodAt.put(p.getUUID(), new Stood(now, game.clock));
				p.hurtServer(p.level(), p.damageSources().magic(), 2);
				game.flash(p, Component.literal("You moved!").withStyle(ChatFormatting.RED));
			});
			else if (since >= 80) {
				redAt = -1;
				stoodAt.clear();
				game.title(Component.literal("Green light!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.empty(), 15);
				game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
			}
		}
	}

	boolean redLight() {
		return redAt >= 0;
	}

	private static void push(ServerPlayer p, double x, double y, double z) {
		p.setDeltaMovement(x, y, z);
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
	}

	private static Vec3 above(ServerPlayer player, RandomSource random, int spread, int height) {
		return new Vec3(player.getX() + random.nextInt(spread * 2 + 1) - spread, player.getY() + height, player.getZ() + random.nextInt(spread * 2 + 1) - spread);
	}

	/** Three of them, right above someone. */
	void anvils(ServerPlayer p) {
		for (int i = 0; i < 3; i++) dropAnvil(p.level(), BlockPos.containing(above(p, game.random(), 2, 12)));
	}

	/** A dozen arrows out of the sky, right above someone. */
	void arrows(ServerPlayer p) {
		for (int i = 0; i < 12; i++) {
			Vec3 at = above(p, game.random(), 4, 14 + i % 4);
			Arrow arrow = new Arrow(p.level(), at.x, at.y, at.z, new ItemStack(Items.ARROW), null);
			arrow.setDeltaMovement(0, -0.6, 0);
			arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
			p.level().addFreshEntity(arrow);
		}
	}

	private static void dropAnvil(ServerLevel level, BlockPos from) {
		if (!level.getBlockState(from).isAir()) return;
		FallingBlockEntity anvil = FallingBlockEntity.fall(level, from, Blocks.ANVIL.defaultBlockState());
		anvil.setHurtsEntities(1, 20);
		anvil.disableDrop();
	}

	/** Everyone gets the health of the next one, as a share of what they can have. */
	void swapHealth() {
		List<ServerPlayer> players = new ArrayList<>();
		game.eachFighter((c, p) -> {
			if (p.isAlive()) players.add(p);
		});
		if (players.size() < 2) return;
		Collections.shuffle(players);
		List<Float> shares = new ArrayList<>(players.stream().map(p -> p.getHealth() / p.getMaxHealth()).toList());
		Collections.rotate(shares, 1);
		for (int i = 0; i < players.size(); i++) {
			ServerPlayer p = players.get(i);
			float before = p.getHealth();
			p.setHealth(Math.max(1, shares.get(i) * p.getMaxHealth()));
			game.flash(p, Component.literal("You got " + players.get(Math.floorMod(i - 1, players.size())).getPlainTextName() + "'s health").withStyle(p.getHealth() >= before ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
		game.title(Component.empty(), Component.literal("Health swap!").withStyle(ChatFormatting.LIGHT_PURPLE), 20);
		game.sound(SoundEvents.PLAYER_TELEPORT, 1.6f);
	}

	/** Two of them, picked at random, trade places. */
	boolean swapTwo() {
		List<ServerPlayer> players = new ArrayList<>();
		game.eachFighter((c, p) -> players.add(p));
		if (players.size() < 2) return false;
		Collections.shuffle(players);
		ServerPlayer a = players.get(0), b = players.get(1);
		Vec3 there = b.position();
		a.stopRiding();
		b.stopRiding();
		game.moveTo(b, a.position(), b.getYRot());
		game.moveTo(a, there, a.getYRot());
		for (ServerPlayer p : List.of(a, b)) {
			p.resetFallDistance();
			game.flash(p, Component.literal("You swapped places with " + (p == a ? b : a).getPlainTextName()).withStyle(ChatFormatting.LIGHT_PURPLE));
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1);
		}
		return true;
	}

	void swapPlaces() {
		List<ServerPlayer> players = new ArrayList<>();
		game.eachFighter((c, p) -> players.add(p));
		if (players.size() < 2) return;
		List<Vec3> places = new ArrayList<>(players.stream().map(Entity::position).toList());
		Collections.rotate(places, 1);
		for (int i = 0; i < players.size(); i++) {
			players.get(i).stopRiding();
			game.moveTo(players.get(i), places.get(i), players.get(i).getYRot());
			players.get(i).resetFallDistance();
		}
		game.title(Component.empty(), Component.literal("Swap!").withStyle(ChatFormatting.LIGHT_PURPLE), 20);
		game.sound(SoundEvents.PLAYER_TELEPORT, 1);
	}
}
