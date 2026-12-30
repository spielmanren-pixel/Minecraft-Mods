package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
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
	/** How long the good and bad effects of the potion roulette last. */
	private static final int ROULETTE_TICKS = 160;
	private static final List<Holder<MobEffect>> ROULETTE = List.of(MobEffects.SPEED, MobEffects.SLOWNESS, MobEffects.STRENGTH, MobEffects.WEAKNESS, MobEffects.JUMP_BOOST, MobEffects.LEVITATION,
		MobEffects.REGENERATION, MobEffects.POISON, MobEffects.RESISTANCE, MobEffects.INVISIBILITY, MobEffects.BLINDNESS, MobEffects.NAUSEA, MobEffects.SLOW_FALLING, MobEffects.ABSORPTION);

	private final Game game;
	private final Set<Twist> active = new LinkedHashSet<>();
	private Set<Twist> last = Set.of();
	/** Damage sent back by the mirror doesn't bounce again. */
	private boolean mirroring;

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
			choices.removeIf(t -> active.contains(t) || t.opposite() != null && active.contains(t.opposite()) || t == Twist.TNT_RAIN && !settings.tntExplodes || !fits(t));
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

	/** Without monsters in the world there's nothing to deliver. */
	private boolean fits(Twist twist) {
		return twist != Twist.CREEPERS || game.settings.difficulty != Settings.Difficulty.PEACEFUL;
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

	void announce() {
		if (active.isEmpty()) return;
		if (active.size() <= 2) {
			for (Twist twist : active) game.broadcast(line(active.size() == 1 ? "This round's twist: " : "Twist: ", twist));
			return;
		}
		// With more, they fit in one line. Hovering over one says what it does.
		net.minecraft.network.chat.MutableComponent all = Component.literal(active.size() + " twists: ").withStyle(ChatFormatting.LIGHT_PURPLE);
		int i = 0;
		for (Twist twist : active) {
			if (i++ > 0) all.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
			all.append(Component.literal(twist.label).withStyle(st -> Hints.hover(st.withColor(ChatFormatting.WHITE), Hints.value(twist))));
		}
		all.append(Component.literal("  [What they do]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/mp twists"))));
		game.broadcast(all);
	}

	private static Component line(String before, Twist twist) {
		return Component.literal(before + twist.label + ". ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(twist.description).withStyle(ChatFormatting.GRAY));
	}

	/** Ones that only make sense from the start. */
	private static final Set<Twist> FROM_THE_START = Set.of(Twist.GLASS);

	/** Adds a random one in the middle of the fight. Null when there's nothing left to add. */
	Twist surprise() {
		List<Twist> choices = new ArrayList<>(List.of(Twist.values()));
		choices.removeIf(t -> active.contains(t) || FROM_THE_START.contains(t) || t.opposite() != null && active.contains(t.opposite()) || t == Twist.TNT_RAIN && !game.settings.tntExplodes || !fits(t));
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
			if (twist == Twist.BLACKOUT) p.removeEffect(MobEffects.DARKNESS);
		});
		game.eachFighter((c, p) -> game.flash(p, Component.literal(twist.label + " is over").withStyle(ChatFormatting.GRAY)));
	}

	/** What a twist gives or changes on someone who starts, or comes back. */
	private void apply(Twist twist, ServerPlayer player) {
		for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), change.amount(power(twist)), change.operation());
		if (twist == Twist.BLACKOUT) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, MobEffectInstance.INFINITE_DURATION, 0, false, false));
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

	/** Who already used their last stand this life. */
	private final Set<java.util.UUID> stood = new java.util.HashSet<>();
	/** The round is over. */
	void end() {
		active.removeAll(borrowed.keySet());
		borrowed.clear();
		stood.clear();
		moves.clear();
		bangs.clear();
		stoodAt.clear();
		spotlight = null;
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
	private java.util.UUID spotlight;
	/** Who has the bomb, and when it goes off. Without one, when the next one comes. */
	private java.util.UUID potato;
	private int potatoAt = -1, passedAt;
	/** When the light turned red, or -1. */
	private int redAt = -1;

	void prepare(Contestant c, ServerPlayer player) {
		c.grown = 0;
		c.shrunk = 0;
		Game.setModifier(player, Attributes.SCALE, id(Twist.SHRINK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		c.stolenHearts = 0;
		Game.setModifier(player, Attributes.MAX_HEALTH, id(Twist.HEART_STEAL), 0, AttributeModifier.Operation.ADD_VALUE);
		stood.remove(player.getUUID());
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, id(Twist.BERSERK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.ATTACK_SPEED, id(Twist.BERSERK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		stoodAt.remove(player.getUUID());
		for (Twist twist : active) apply(twist, player);
	}

	static void clear(ServerPlayer player) {
		for (Twist twist : Twist.values()) {
			for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), 0, change.operation());
		}
		for (var attribute : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE)) Game.setModifier(player, attribute, id(Twist.SNOWBALL), 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.ATTACK_DAMAGE, id(Twist.RAGE), 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.MAX_HEALTH, id(Twist.HEART_STEAL), 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.SCALE, id(Twist.SHRINK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.SCALE, id(Twist.SHAPESHIFT), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.MOVEMENT_SPEED, id(Twist.BERSERK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(player, Attributes.ATTACK_SPEED, id(Twist.BERSERK), 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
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

	void onKill(Contestant c, ServerPlayer killer) {
		if (on(Twist.HEART_STEAL) && c.stolenHearts < 20) {
			int more = Math.min(power(Twist.HEART_STEAL), 20 - c.stolenHearts);
			c.stolenHearts += more;
			Game.setModifier(killer, Attributes.MAX_HEALTH, id(Twist.HEART_STEAL), c.stolenHearts * 2, AttributeModifier.Operation.ADD_VALUE);
			killer.heal(more * 2);
			game.flash(killer, Component.literal("+" + more + (more == 1 ? " heart" : " hearts") + " (" + c.stolenHearts + " stolen)").withStyle(ChatFormatting.RED));
		}
		c.grown++;
		if (on(Twist.BERSERK)) {
			double faster = Math.min(3, c.grown * power(Twist.BERSERK) / 100.0);
			Game.setModifier(killer, Attributes.MOVEMENT_SPEED, id(Twist.BERSERK), Math.min(1.5, faster), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Game.setModifier(killer, Attributes.ATTACK_SPEED, id(Twist.BERSERK), faster, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		if (!on(Twist.SNOWBALL)) return;
		double more = Math.min(4, c.grown * power(Twist.SNOWBALL) / 100.0);
		Game.setModifier(killer, Attributes.SCALE, id(Twist.SNOWBALL), more, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(killer, Attributes.ATTACK_DAMAGE, id(Twist.SNOWBALL), more, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Someone who plays went down. */
	void onDeath(ServerPlayer player) {
		if (!on(Twist.EXPLOSIVE)) return;
		bangs.add(new Bang(player, player.level(), player.position(), game.clock + 20));
		player.level().playSound(null, player.blockPosition(), SoundEvents.TNT_PRIMED, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
	}

	/** Someone hurt an enemy. The victim is null when it was the last blow. */
	void onDamage(ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (mirroring || !attacker.isAlive()) return;
		if (on(Twist.VAMPIRE)) attacker.heal(amount * power(Twist.VAMPIRE) / 100);
		if (victim != null && on(Twist.FIRE)) victim.igniteForSeconds(power(Twist.FIRE));
		if (victim != null && on(Twist.FROST)) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, power(Twist.FROST) * 20, 1));
		if (victim != null && on(Twist.UPPERCUT)) {
			victim.setDeltaMovement(victim.getDeltaMovement().x, 0.25 + power(Twist.UPPERCUT) * 0.12, victim.getDeltaMovement().z);
			victim.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(victim));
		}
		double far = victim == null || victim.level() != attacker.level() ? 0 : victim.distanceTo(attacker);
		if (victim != null && on(Twist.LONG_SHOTS) && amount > 0 && far > 8 && victim.isAlive()) {
			mirroring = true;
			try {
				Play.exposed(victim);
				victim.hurtServer(victim.level(), victim.damageSources().playerAttack(attacker), (float) (amount * power(Twist.LONG_SHOTS) / 100 * far / 10));
			} finally {
				mirroring = false;
			}
			game.flash(attacker, Component.literal("Long shot! " + Math.round(far) + " blocks").withStyle(ChatFormatting.GOLD));
		}
		if (victim != null && amount > 0) extras(attacker, victim, amount, far);
		if (on(Twist.MIRROR) && amount > 0) {
			mirroring = true;
			try {
				attacker.hurtServer(attacker.level(), attacker.damageSources().magic(), amount * power(Twist.MIRROR) / 100);
			} finally {
				mirroring = false;
			}
		}
	}

	/** What else a hit does. None of it sets off the others. */
	private void extras(ServerPlayer attacker, ServerPlayer victim, float amount, double far) {
		Contestant by = game.contestants.get(attacker.getUUID()), c = game.contestants.get(victim.getUUID());
		if (by == null || c == null) return;
		ServerLevel level = victim.level();
		if (on(Twist.SHRINK) && victim.isAlive()) {
			c.shrunk++;
			Game.setModifier(victim, Attributes.SCALE, id(Twist.SHRINK), Math.max(-0.7, -c.shrunk * power(Twist.SHRINK) / 100.0), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		if (on(Twist.POTATO) && attacker.getUUID().equals(potato) && game.clock - passedAt > 10) carry(victim, attacker);
		if (on(Twist.DISARM) && victim.isAlive() && game.random().nextInt(power(Twist.DISARM)) == 0) disarm(victim);
		float more = 0;
		if (on(Twist.COMBO)) more += Math.min(10, Math.max(0, by.combo - 1)) * power(Twist.COMBO) / 100f;
		if (on(Twist.JACKPOT) && game.random().nextInt(power(Twist.JACKPOT)) == 0) {
			more += 2;
			game.flash(attacker, Component.literal("Lucky hit!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			Game.soundFor(attacker, SoundEvents.NOTE_BLOCK_BELL.value(), 1.8f);
			Flair.send(level, net.minecraft.core.particles.ParticleTypes.CRIT, victim.position().add(0, 1, 0), 30, 0.3, 0.5, 0.4);
		}
		mirroring = true;
		try {
			if (on(Twist.CHAIN)) game.fighters().stream().filter(o -> o != c && o != by && by.against(o)).map(game::player).filter(p -> p != null && p.isAlive() && p.distanceToSqr(victim) < 49)
				.min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(victim))).ifPresent(next -> {
					Flair.line(level, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, victim.position().add(0, 1, 0), next.position().add(0, 1, 0), 0.25);
					Play.exposed(next);
					next.hurtServer(level, next.damageSources().playerAttack(attacker), amount * power(Twist.CHAIN) / 100);
				});
			if (more > 0 && victim.isAlive()) {
				Play.exposed(victim);
				victim.hurtServer(level, victim.damageSources().playerAttack(attacker), amount * more);
			}
		} finally {
			mirroring = false;
		}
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

	/** What they hold trades places with something in their bag. Nothing is lost. */
	private void disarm(ServerPlayer p) {
		var bag = p.getInventory();
		int hand = bag.getSelectedSlot(), to = 9 + game.random().nextInt(27);
		ItemStack held = bag.getItem(hand);
		if (held.isEmpty() || Goals.isPartOfGoal(held)) return;
		bag.setItem(hand, bag.getItem(to));
		bag.setItem(to, held);
		game.flash(p, Component.literal("Disarmed! It's in your bag").withStyle(ChatFormatting.RED));
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_BASS.value(), 1.6f);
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
		if (due(Twist.CREEPERS)) game.eachFighter((c, p) -> game.events.spawn(EntityTypes.CREEPER, p, 6));
		if (due(Twist.WIND)) {
			double way = random.nextDouble() * Math.TAU;
			game.eachFighter((c, p) -> {
				push(p, Math.cos(way) * 1.1, 0.32, Math.sin(way) * 1.1);
				for (int i = 0; i < 12; i++) p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p.getX() - Math.cos(way) * 2 + random.nextGaussian(), p.getY() + 0.5 + random.nextDouble() * 1.5, p.getZ() - Math.sin(way) * 2 + random.nextGaussian(), 0, Math.cos(way), 0.05, Math.sin(way), 0.5);
			});
			game.events.noise("entity.breeze.wind_burst", 0.8f);
		}
		if (due(Twist.HEARTS)) swapHealth();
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
		if (on(Twist.RAGE) && game.clock % 5 == 0) game.eachFighter((c, p) -> {
			double missing = 1 - Math.clamp(p.getHealth() / p.getMaxHealth(), 0f, 1f);
			Game.setModifier(p, Attributes.ATTACK_DAMAGE, id(Twist.RAGE), missing * power(Twist.RAGE) / 100, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		});
		if (due(Twist.TNT_RAIN)) game.eachFighter((c, p) -> {
			Vec3 at = above(p, random, 5, 14);
			PrimedTnt tnt = new PrimedTnt(p.level(), at.x, at.y, at.z, null);
			tnt.setFuse(50);
			p.level().addFreshEntity(tnt);
		});
		if (due(Twist.ARROW_RAIN)) game.eachFighter((c, p) -> {
			for (int i = 0; i < 12; i++) {
				Vec3 at = above(p, random, 4, 14 + i % 4);
				Arrow arrow = new Arrow(p.level(), at.x, at.y, at.z, new ItemStack(Items.ARROW), null);
				arrow.setDeltaMovement(0, -0.6, 0);
				arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
				p.level().addFreshEntity(arrow);
			}
		});
		if (due(Twist.ANVILS)) game.eachFighter((c, p) -> {
			for (int i = 0; i < 3; i++) dropAnvil(p.level(), BlockPos.containing(above(p, random, 3, 14)));
		});
		if (due(Twist.STORM)) game.eachFighter((c, p) -> {
			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(p.level(), EntitySpawnReason.TRIGGERED);
			if (bolt == null) return;
			Vec3 at = above(p, random, 7, 0);
			bolt.snapTo(new Vec3(at.x, p.getY(), at.z));
			p.level().addFreshEntity(bolt);
		});
		if (due(Twist.LUCKY)) game.eachFighter((c, p) -> {
			ItemStack item = game.itemRules.randomItem(random, p.registryAccess());
			if (item.isEmpty()) return;
			game.flash(p, Component.literal("Lucky dip: ").append(item.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
			Game.hand(p, item);
		});
		if (due(Twist.ROULETTE)) game.eachFighter((c, p) -> {
			Holder<MobEffect> effect = ROULETTE.get(random.nextInt(ROULETTE.size()));
			// Floating for the whole time would be the end of anyone without a roof.
			boolean floating = effect == MobEffects.LEVITATION;
			p.addEffect(new MobEffectInstance(effect, floating ? 50 : ROULETTE_TICKS, floating ? 1 : random.nextInt(2)));
			game.flash(p, Component.literal("Potion roulette: ").append(effect.value().getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
		});
		if (due(Twist.FLOATY)) {
			game.eachFighter((c, p) -> {
				p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 4, false, false));
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
			});
			game.title(Component.empty(), Component.literal("Lift-off!").withStyle(ChatFormatting.LIGHT_PURPLE), 20);
		}
		if (due(Twist.REGEN)) game.eachFighter((c, p) -> p.heal(2));
		if (on(Twist.LAST_STAND) && game.clock % 2 == 0) game.eachFighter((c, p) -> {
			// Someone who only has one heart to begin with hasn't dropped to it.
			if (p.getHealth() > 2 || p.getHealth() <= 0 || p.getHealth() >= p.getMaxHealth() || !stood.add(p.getUUID())) return;
			int ticks = power(Twist.LAST_STAND) * 20;
			p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, ticks, 1));
			p.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 1));
			p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, ticks, 0));
			game.flash(p, Component.literal("Last stand!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			game.eachFighter((o, other) -> {
				if (other != p && other.distanceTo(p) < 40) game.flash(other, Component.literal(p.getPlainTextName() + " makes a last stand!").withStyle(ChatFormatting.GOLD));
			});
			Game.soundFor(p, SoundEvents.TOTEM_USE, 1.3f);
			p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.6, 0.4, 0.3);
		});
		if (due(Twist.RADAR)) {
			game.eachFighter((c, p) -> p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false)));
			game.title(Component.empty(), Component.literal("Ping!").withStyle(ChatFormatting.AQUA), 15);
			game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		}
	}

	/** Dashing, jumping twice, and standing still. */
	private void tickMoves() {
		if (on(Twist.DASH) || game.perks.anyone(Perks.Card.DASH)) game.eachFighter((c, p) -> {
			if (!on(Twist.DASH) && !game.perks.has(c.id, Perks.Card.DASH)) return;
			Moves m = moves.computeIfAbsent(p.getUUID(), id -> new Moves());
			boolean down = p.isShiftKeyDown();
			if (down && !m.down) {
				if (game.clock - m.pressed <= 8 && game.clock >= m.ready) {
					Vec3 look = p.getLookAngle();
					push(p, look.x * 1.6, Math.clamp(look.y * 1.1 + 0.2, 0.15, 0.9), look.z * 1.6);
					p.resetFallDistance();
					game.perks.dashed(c, p);
					m.ready = game.clock + power(Twist.DASH) * 20;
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
				push(p, p.getDeltaMovement().x + look.x * 0.3, 0.62, p.getDeltaMovement().z + look.z * 0.3);
				p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 8, 0.25, 0.05, 0.25, 0.02);
				Game.soundFor(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f);
			} else if (!m.jumped && !p.getAbilities().mayfly) {
				p.getAbilities().mayfly = true;
				p.onUpdateAbilities();
			}
			if (m.jumped) p.resetFallDistance();
		});
		if (on(Twist.HOT_FEET) && game.clock % 10 == 0 && game.clock >= game.settings.graceSeconds * 20) game.eachFighter((c, p) -> {
			Stood s = stoodAt.get(p.getUUID());
			Vec3 now = p.position();
			if (s == null || s.at().distanceToSqr(now) > 2.2) {
				stoodAt.put(p.getUUID(), new Stood(now, game.clock));
				return;
			}
			int left = s.since() + power(Twist.HOT_FEET) * 20 - game.clock;
			if (left > 0 && left <= 30) game.flash(p, Component.literal("Your feet are getting hot. Move!").withStyle(ChatFormatting.GOLD));
			else if (left <= 0) p.igniteForSeconds(2);
		});
	}

	/** The newer ones that happen every so often. */
	private void tickClockwork(RandomSource random) {
		for (Bang bang : List.copyOf(bangs)) {
			if (game.clock < bang.when()) continue;
			bangs.remove(bang);
			bang.level().explode(bang.who(), bang.at().x, bang.at().y + 0.5, bang.at().z, power(Twist.EXPLOSIVE), net.minecraft.world.level.Level.ExplosionInteraction.NONE);
		}
		if (due(Twist.SHAPESHIFT)) {
			game.eachFighter((c, p) -> {
				double size = random.nextBoolean() ? 0.4 + random.nextDouble() * 0.4 : 1.3 + random.nextDouble() * 1.2;
				Game.setModifier(p, Attributes.SCALE, id(Twist.SHAPESHIFT), size - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			});
			game.sound(SoundEvents.NOTE_BLOCK_BIT.value(), 1.5f);
		}
		if (due(Twist.SHUFFLE)) {
			game.eachFighter((c, p) -> {
				List<ItemStack> bar = new ArrayList<>();
				for (int i = 0; i < 9; i++) bar.add(p.getInventory().getItem(i));
				Collections.shuffle(bar);
				for (int i = 0; i < 9; i++) p.getInventory().setItem(i, bar.get(i));
				game.flash(p, Component.literal("Hotbar shuffle!").withStyle(ChatFormatting.LIGHT_PURPLE));
			});
			game.sound(SoundEvents.NOTE_BLOCK_BIT.value(), 0.8f);
		}
		if (due(Twist.MAGNET)) {
			Vec3 middle = Vec3.atCenterOf(game.center);
			game.eachFighter((c, p) -> {
				Vec3 way = middle.subtract(p.position()).multiply(1, 0, 1);
				double far = Math.sqrt(way.x * way.x + way.z * way.z);
				if (far < 3) return;
				double pull = Math.min(2.2, far * 0.12);
				push(p, way.x / far * pull, 0.45, way.z / far * pull);
				p.resetFallDistance();
			});
			game.title(Component.empty(), Component.literal("Magnet!").withStyle(ChatFormatting.LIGHT_PURPLE), 20);
			game.sound(SoundEvents.PLAYER_TELEPORT, 0.6f);
		}
		if (due(Twist.PRESENTS)) game.eachFighter((c, p) -> {
			ItemStack item = game.itemRules.randomItem(random, p.registryAccess());
			if (item.isEmpty()) return;
			Vec3 at = above(p, random, 6, 12);
			net.minecraft.world.entity.item.ItemEntity present = new net.minecraft.world.entity.item.ItemEntity(p.level(), at.x, at.y, at.z, item);
			present.setGlowingTag(true);
			p.level().addFreshEntity(present);
		});
		if (on(Twist.GOLDEN) && game.clock % 20 == 0) game.eachFighter((c, p) -> {
			int hurt = Math.max(c.hurtBy.values().stream().mapToInt(i -> i).max().orElse(0), c.lastGold);
			if (game.clock - hurt < power(Twist.GOLDEN) * 20 || p.getAbsorptionAmount() >= 4) return;
			c.lastGold = game.clock;
			p.removeEffect(MobEffects.ABSORPTION);
			p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, MobEffectInstance.INFINITE_DURATION, 0, false, false));
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.9f);
		});
		if (on(Twist.ENDLESS_ARROWS) && game.clock % 40 == 1) game.eachFighter((c, p) -> {
			boolean bow = false;
			int arrows = 0;
			for (int i = 0; i < 41; i++) {
				ItemStack stack = p.getInventory().getItem(i);
				bow |= stack.is(Items.BOW) || stack.is(Items.CROSSBOW);
				if (stack.is(Items.ARROW)) arrows += stack.getCount();
			}
			if (!bow) Game.hand(p, new ItemStack(Items.BOW));
			if (arrows < 16) Game.hand(p, new ItemStack(Items.ARROW, 16));
		});
		if (on(Twist.SPOTLIGHT) && game.clock % 20 == 0) {
			ServerPlayer lit = spotlight == null ? null : game.server.getPlayerList().getPlayer(spotlight);
			boolean next = game.clock % (power(Twist.SPOTLIGHT) * 20) == 0 || lit == null || game.fighters().stream().noneMatch(c -> c.id.equals(spotlight));
			if (next && game.clock > 60) {
				List<Contestant> choices = new ArrayList<>(game.fighters());
				if (choices.size() > 1) choices.removeIf(c -> c.id.equals(spotlight));
				if (!choices.isEmpty()) {
					Contestant chosen = choices.get(random.nextInt(choices.size()));
					spotlight = chosen.id;
					lit = game.player(chosen);
					game.broadcast(Component.literal("The spotlight is on " + chosen.name + "!").withStyle(ChatFormatting.YELLOW));
				}
			}
			if (lit != null && spotlight != null) lit.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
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

	/** Hurts whoever it lands on, and is gone after that. */
	/** Three of them, right above someone. */
	void anvils(ServerPlayer p) {
		for (int i = 0; i < 3; i++) dropAnvil(p.level(), BlockPos.containing(above(p, game.random(), 2, 12)));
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
