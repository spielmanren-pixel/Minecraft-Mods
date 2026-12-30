package dev.matchpoint;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Everyone is somebody: a power on the swap-hands key that comes back after a while, and a much bigger one that fills up
 * by fighting. Everything here runs on the server, so it works for friends without the mod too.
 */
final class Heroes {
	/** What fills up the big one: it's ready at this much. */
	private static final float FULL = 100;

	private record Change(Holder<Attribute> attribute, double amount, Operation operation) {
	}

	private static Change plus(Holder<Attribute> attribute, double amount) {
		return new Change(attribute, amount, Operation.ADD_VALUE);
	}

	private static Change times(Holder<Attribute> attribute, double amount) {
		return new Change(attribute, amount, Operation.ADD_MULTIPLIED_TOTAL);
	}

	enum Hero {
		BLAZE("Blaze", ChatFormatting.GOLD, "Fire can't hurt you.", 6, "Fireball", "Shoots a fireball.", "Inferno", "Burns everyone near you for 5 seconds."),
		FROST("Frost", ChatFormatting.AQUA, "Cold and slowness don't work on you.", 12, "Ice wall", "Puts up a wall for 6 seconds.", "Deep freeze", "Freezes everyone near you for 3 seconds."),
		SHADOW("Shadow", ChatFormatting.DARK_PURPLE, "You run faster.", 7, "Blink", "Jumps you 10 blocks forward.", "Vanish", "Makes you fully invisible for 7 seconds.", times(Attributes.MOVEMENT_SPEED, 0.08)),
		TITAN("Titan", ChatFormatting.RED, "4 more hearts, but a bit slower.", 9, "Ground slam", "Leap up, crash down and throw everyone back.", "Colossus", "Makes you a giant for 10 seconds.", plus(Attributes.MAX_HEALTH, 8), times(Attributes.MOVEMENT_SPEED, -0.06)),
		MEDIC("Medic", ChatFormatting.GREEN, "You keep healing slowly.", 12, "Bandage", "Heals you and teammates near you by 3 hearts.", "Sanctuary", "A circle that heals and protects your team for 8 seconds."),
		STORM("Storm", ChatFormatting.YELLOW, "You jump higher.", 7, "Lightning", "Strikes where you're looking.", "Thunderstorm", "Lightning hits your enemies for 5 seconds.", times(Attributes.JUMP_STRENGTH, 0.15)),
		RANGER("Ranger", ChatFormatting.DARK_GREEN, "You always have arrows.", 6, "Volley", "Shoots 5 arrows at once.", "Arrow rain", "Arrows rain where you're looking, and you see everyone through walls."),
		ENGINEER("Engineer", ChatFormatting.GRAY, "You start every life with 2 golden hearts.", 16, "Turret", "Shoots enemies nearby for 12 seconds.", "Rocket barrage", "Drops 8 rockets where you're looking."),
		TRICKSTER("Trickster", ChatFormatting.LIGHT_PURPLE, "Falling never hurts you.", 10, "Switcheroo", "Swaps you with the player you're looking at.", "Decoys", "Makes 6 copies of you while you turn invisible.", times(Attributes.FALL_DAMAGE_MULTIPLIER, -1)),
		GRAVITY("Gravity", ChatFormatting.BLUE, "You fall slowly and jump further.", 9, "Pull", "Pulls everyone near you closer.", "Black hole", "Sucks everyone in for 5 seconds.", times(Attributes.GRAVITY, -0.25)),
		BERSERKER("Berserker", ChatFormatting.DARK_RED, "The lower your health, the harder you hit.", 7, "Charge", "Dash forward and hurt anyone in the way.", "Rage", "Faster, stronger, and hits heal you for 8 seconds."),
		BEASTMASTER("Beastmaster", ChatFormatting.WHITE, "You hit a bit harder.", 16, "Wolves", "2 wolves hunt the nearest enemy for 15 seconds.", "Guardian", "An iron golem fights for you for 20 seconds.", plus(Attributes.ATTACK_DAMAGE, 1)),
		BOMBER("Bomber", ChatFormatting.DARK_GRAY, "Explosions hardly push you.", 7, "Bomb", "Throws a bomb that explodes when it lands.", "Carpet", "A line of explosions in front of you.", plus(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 0.7)),
		ANGEL("Angel", ChatFormatting.WHITE, "Falling never hurts you.", 8, "Updraft", "Throws you and teammates near you into the air.", "Wings", "You can fly for 6 seconds."),
		PIRATE("Pirate", ChatFormatting.DARK_AQUA, "You swim fast, and kills heal you 2 hearts.", 7, "Hook", "Pulls in whoever you look at, or you to a wall.", "Broadside", "Three rows of cannonballs.", plus(Attributes.WATER_MOVEMENT_EFFICIENCY, 1), plus(Attributes.OXYGEN_BONUS, 20)),
		TIMEKEEPER("Timekeeper", ChatFormatting.YELLOW, "You swing a bit faster.", 12, "Rewind", "Back to where you were 4 seconds ago, with the health you had.", "Slow time", "Enemies near you are slow for 6 seconds. Their shots too.", times(Attributes.ATTACK_SPEED, 0.1)),
		NECROMANCER("Necromancer", ChatFormatting.DARK_GREEN, "Kills heal you 3 hearts.", 15, "Bones", "2 skeletons fight for you for 12 seconds.", "Army of the dead", "6 zombies fight for you for 15 seconds."),
		KNIGHT("Knight", ChatFormatting.GRAY, "Hits hardly push you.", 11, "Shield up", "Almost nothing hurts you for 3 seconds.", "Warhorse", "Ride down your enemies for 12 seconds.", plus(Attributes.KNOCKBACK_RESISTANCE, 0.6)),
		SPIDER("Spider", ChatFormatting.DARK_RED, "Run into a wall to climb it.", 8, "Web shot", "Catches them in a web for 5 seconds.", "Brood", "4 spiders hunt for you for 15 seconds."),
		ALCHEMIST("Alchemist", ChatFormatting.LIGHT_PURPLE, "Bad effects don't work on you.", 7, "Flask", "Hurts enemies in a random way, and heals your team.", "Master brew", "Speed, strength, armor and healing for 10 seconds."),
		GAMBLER("Gambler", ChatFormatting.GREEN, "1 in 3 times your power is free.", 7, "Roll", "A power of a random other hero.", "Jackpot", "The big power of a random other hero.");

		final String label;
		final ChatFormatting color;
		final String always;
		final int seconds;
		final String power;
		final String powerAbout;
		final String big;
		final String bigAbout;
		private final List<Change> changes;

		Hero(String label, ChatFormatting color, String always, int seconds, String power, String powerAbout, String big, String bigAbout, Change... changes) {
			this.label = label;
			this.color = color;
			this.always = always;
			this.seconds = seconds;
			this.power = power;
			this.powerAbout = powerAbout;
			this.big = big;
			this.bigAbout = bigAbout;
			this.changes = List.of(changes);
		}

		String about() {
			return always + "\n" + power + " (every " + seconds + "s): " + powerAbout + "\n" + big + ": " + bigAbout;
		}
	}

	private static final net.minecraft.resources.Identifier PASSIVE = Matchpoint.id("hero"), GIANT = Matchpoint.id("hero_giant"), RAGE = Matchpoint.id("hero_rage");

	/** How someone's powers are doing. */
	private static final class Charge {
		int readyAt;
		float full;
		boolean told;
	}

	/** Something that flies: a fireball, a bomb, a rocket. */
	private static final class Shot {
		final Contestant by;
		Vec3 at;
		Vec3 speed;
		final double gravity;
		final float strength;
		final ParticleOptions trail;
		final int until;
		/** What happens where it lands. Null for an explosion. */
		java.util.function.Consumer<Vec3> lands;

		Shot(Contestant by, Vec3 at, Vec3 speed, double gravity, float strength, ParticleOptions trail, int until) {
			this.by = by;
			this.at = at;
			this.speed = speed;
			this.gravity = gravity;
			this.strength = strength;
			this.trail = trail;
			this.until = until;
		}
	}

	/** Something that keeps going for a while. Gets how many ticks it has been going. */
	private record Going(int from, int until, java.util.function.IntConsumer does, Runnable after) {
	}

	/** A block that's only here for a moment: ice, or a web. */
	private record Melting(BlockPos pos, BlockState was, Block now, int when) {
	}

	private final Game game;
	private final Map<UUID, Hero> heroes = new HashMap<>();
	/** Who picked for themselves, so nobody else decides for them next round. */
	private final Set<UUID> picked = new HashSet<>();
	private final Map<UUID, Charge> charges = new HashMap<>();
	private final List<Shot> shots = new ArrayList<>();
	private final List<Going> going = new ArrayList<>();
	private final List<Melting> ice = new ArrayList<>();
	private final Set<UUID> hidden = new HashSet<>();
	private final Set<UUID> raging = new HashSet<>();
	private final Set<UUID> winged = new HashSet<>();
	/** Damage from a power doesn't fill up the next one. */
	private boolean casting;

	Heroes(Game game) {
		this.game = game;
	}

	/** Goals where who you are is the whole point, or where nobody has hands free, go without. */
	static boolean fits(Settings.Goal goal) {
		return goal.arena == null && goal.kind != Settings.Goal.Kind.PARTY && goal.kind != Settings.Goal.Kind.SECRETS && goal != Settings.Goal.ONE_SHOT;
	}

	boolean on() {
		return game.settings.heroes != Settings.Heroes.OFF && fits(game.settings.goal);
	}

	Hero of(UUID id) {
		return on() ? heroes.get(id) : null;
	}

	/** For names in lists: "Alex the Titan". */
	String line(UUID id) {
		Hero hero = of(id);
		return hero == null ? "" : hero.label;
	}

	// Choosing

	/** Everyone who plays gets a hero: theirs from last round, or one by chance until they choose. */
	void hand() {
		charges.clear();
		if (!on()) return;
		List<Hero> bag = new ArrayList<>(List.of(Hero.values()));
		java.util.Collections.shuffle(bag);
		int i = 0;
		for (Contestant c : game.contestants.values()) if (game.settings.heroes == Settings.Heroes.RANDOM || !picked.contains(c.id)) heroes.put(c.id, bag.get(i++ % bag.size()));
	}

	/** Whether anyone still has to see the list for the first time. */
	boolean undecided() {
		return on() && game.settings.heroes == Settings.Heroes.CHOOSE && game.contestants.keySet().stream().anyMatch(id -> !picked.contains(id) && !Bots.is(id));
	}

	/** Opens the list for whoever hasn't chosen yet, and says who the others are. */
	void ask() {
		if (!on()) return;
		game.eachContestant((c, p) -> {
			if (Bots.is(p)) return;
			if (game.settings.heroes == Settings.Heroes.CHOOSE && !picked.contains(c.id)) show(p);
			else introduce(p);
		});
	}

	void show(ServerPlayer p) {
		Hero mine = heroes.get(p.getUUID());
		List<ActionButton> actions = new ArrayList<>();
		for (Hero hero : Hero.values()) actions.add(Menus.action(Component.literal(hero.label).withStyle(hero.color), hero.about(), Menus.BUTTON, "hero:" + hero.name()));
		List<DialogBody> body = List.of(Menus.text("Press F for your power. Fight to charge the big one, then press Sneak + F.", ChatFormatting.GRAY),
			Menus.text(mine == null ? "Point at a hero to see what it does." : "You're " + mine.label + ". Point at a hero to see what it does.", ChatFormatting.WHITE));
		Menus.show(p, "Pick your hero", body, List.of(), actions, Menus.action(mine == null ? "Random hero" : "Stay " + mine.label, null, "close"), false, 3);
	}

	/** For /mp hero and a click in the list. Gives back what went wrong, or null. */
	String pick(ServerPlayer p, String name) {
		if (game.settings.heroes == Settings.Heroes.OFF && game.phase().running()) return "There are no heroes in this round.";
		if (game.settings.heroes == Settings.Heroes.RANDOM && game.phase().running()) return "Heroes are random this time.";
		if (name.isEmpty()) {
			show(p);
			return null;
		}
		String wanted = name.toLowerCase(java.util.Locale.ROOT);
		Hero hero = Arrays.stream(Hero.values()).filter(h -> h.name().toLowerCase(java.util.Locale.ROOT).startsWith(wanted)).findFirst().orElse(null);
		if (hero == null) return "There's no hero called " + name + ". Type /mp hero to see them all.";
		boolean fighting = game.phase() == Phase.FIGHT && game.contestants.containsKey(p.getUUID()) && p.isAlive() && !p.isSpectator();
		picked.add(p.getUUID());
		if (fighting) {
			next.put(p.getUUID(), hero);
			p.sendSystemMessage(Component.literal("You're ").append(Component.literal(hero.label).withStyle(hero.color)).append(" after you respawn.").withStyle(ChatFormatting.GRAY));
		} else {
			heroes.put(p.getUUID(), hero);
			introduce(p);
			Contestant c = game.contestants.get(p.getUUID());
			if (c != null && game.phase() == Phase.COUNTDOWN) prepare(c, p);
			for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (o != p && game.phase().running()) o.sendSystemMessage(Component.literal(p.getPlainTextName() + " is ").withStyle(ChatFormatting.DARK_GRAY).append(named(hero)));
		}
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f);
		return null;
	}

	/** Who they'll be after the next time they go down. */
	private final Map<UUID, Hero> next = new HashMap<>();

	private static MutableComponent named(Hero hero) {
		return Component.literal(hero.label).withStyle(s -> s.withColor(hero.color).withHoverEvent(new HoverEvent.ShowText(Component.literal(hero.power + " and " + hero.big))));
	}

	private void introduce(ServerPlayer p) {
		Hero hero = heroes.get(p.getUUID());
		if (hero == null) return;
		MutableComponent line = Component.literal("You're ").withStyle(ChatFormatting.GRAY).append(named(hero)).append(Component.literal(". F: " + hero.power + ". Sneak + F: " + hero.big + ", when it's charged").withStyle(ChatFormatting.GRAY));
		if (game.settings.heroes == Settings.Heroes.CHOOSE) line.append(Component.literal(" [Change]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp hero"))));
		p.sendSystemMessage(line);
	}

	// In the fight

	void prepare(Contestant c, ServerPlayer p) {
		if (next.containsKey(c.id)) heroes.put(c.id, next.remove(c.id));
		clear(p);
		if (on()) heroes.computeIfAbsent(c.id, id -> Hero.values()[game.random().nextInt(Hero.values().length)]);
		Hero hero = of(c.id);
		if (hero == null) return;
		charges.computeIfAbsent(c.id, id -> new Charge());
		for (Change change : hero.changes) Game.setModifier(p, change.attribute, PASSIVE, change.amount, change.operation);
		switch (hero) {
			case BLAZE -> forever(p, MobEffects.FIRE_RESISTANCE);
			case ENGINEER -> p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, MobEffectInstance.INFINITE_DURATION, 0, false, false));
			default -> {
			}
		}
		if (game.phase() == Phase.FIGHT) introduce(p);
	}

	private static void forever(ServerPlayer p, Holder<MobEffect> effect) {
		p.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	static void clear(ServerPlayer p) {
		for (Hero hero : Hero.values()) for (Change change : hero.changes) Game.setModifier(p, change.attribute, PASSIVE, 0, change.operation);
		for (var a : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED)) for (var id : List.of(GIANT, RAGE)) Game.setModifier(p, a, id, 0, Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(p, Attributes.MAX_HEALTH, GIANT, 0, Operation.ADD_VALUE);
	}

	void end() {
		for (Going g : List.copyOf(going)) g.after.run();
		going.clear();
		shots.clear();
		melt(true);
		for (UUID id : List.copyOf(hidden)) reappear(id);
		raging.clear();
		winged.clear();
		past.clear();
		next.clear();
		charges.clear();
		// The bar shows how full the big one is. Everyone gets their own experience back.
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) p.connection.send(new ClientboundSetExperiencePacket(p.experienceProgress, p.totalExperience, p.experienceLevel));
	}

	void onDeath(Contestant c) {
		past.remove(c.id);
		reappear(c.id);
		raging.remove(c.id);
		winged.remove(c.id);
	}

	/** Fighting fills up the big one. */
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, float amount) {
		if (raging.contains(by.id) && attacker.isAlive()) attacker.heal(amount * 0.4f);
		if (hidden.contains(by.id)) reappear(by.id);
		if (casting) return;
		fill(by, amount * 2.5f);
		fill(c, amount);
	}

	void onKill(Contestant c) {
		fill(c, 20);
		Hero hero = of(c.id);
		ServerPlayer p = game.player(c);
		if (p == null || !p.isAlive()) return;
		if (hero == Hero.NECROMANCER) p.heal(6);
		if (hero == Hero.PIRATE) p.heal(4);
	}

	/** A hit on a monster counts as well. */
	void onMobHurt(ServerPlayer attacker, float amount) {
		Contestant c = game.contestants.get(attacker.getUUID());
		if (c != null && !casting) fill(c, amount * 1.2f);
	}

	private void fill(Contestant c, float more) {
		Charge charge = charges.get(c.id);
		if (charge == null || of(c.id) == null) return;
		charge.full = Math.min(FULL, charge.full + more);
		if (charge.full < FULL || charge.told) return;
		charge.told = true;
		ServerPlayer p = game.player(c);
		if (p == null) return;
		game.titleFor(p, Component.empty(), Component.literal(of(c.id).big + " is ready! Press Sneak + F").withStyle(of(c.id).color), 40);
		Game.soundFor(p, SoundEvents.TOTEM_USE, 1.6f);
	}

	void tick() {
		if (!on()) return;
		tickShots();
		melt(false);
		for (Going g : List.copyOf(going)) {
			if (game.clock >= g.until) {
				going.remove(g);
				g.after.run();
			} else g.does.accept(game.clock - g.from);
			if (game.phase() != Phase.FIGHT) return;
		}
		if (heroes.containsValue(Hero.SPIDER)) game.eachFighter((c, p) -> {
			if (of(c.id) == Hero.SPIDER) Play.climb(p);
		});
		if (game.clock % 5 != 0) return;
		game.eachFighter((c, p) -> {
			Hero hero = of(c.id);
			Charge charge = charges.get(c.id);
			if (hero == null || charge == null) return;
			if (hero == Hero.TIMEKEEPER) {
				java.util.ArrayDeque<Past> mine = past.computeIfAbsent(c.id, id -> new java.util.ArrayDeque<>());
				mine.addLast(new Past(p.position(), p.getHealth()));
				while (mine.size() > 17) mine.removeFirst();
			}
			if (hero == Hero.ALCHEMIST) for (Holder<MobEffect> bad : BAD) if (p.hasEffect(bad)) p.removeEffect(bad);
			if (game.clock % 20 == 0) {
				fill(c, 1);
				if (hero == Hero.MEDIC && p.isAlive()) p.heal(0.4f);
				if (hero == Hero.FROST) {
					p.removeEffect(MobEffects.SLOWNESS);
					p.setTicksFrozen(0);
				}
				if (hero == Hero.RANGER && Play.count(p, s -> s.is(Items.ARROW)) < 8) Game.hand(p, new ItemStack(Items.ARROW, 4));
			}
			if (hero == Hero.ANGEL && p.getDeltaMovement().y < -0.5 && !p.onGround()) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20, 0, false, false));
			if (hero == Hero.BERSERKER) Game.setModifier(p, Attributes.ATTACK_DAMAGE, PASSIVE, 0.4 * (1 - Math.clamp(p.getHealth() / p.getMaxHealth(), 0f, 1f)), Operation.ADD_MULTIPLIED_TOTAL);
			int wait = Math.max(0, charge.readyAt - game.clock + 19) / 20;
			p.connection.send(new ClientboundSetExperiencePacket(Math.min(0.999f, charge.full / FULL), p.totalExperience, wait));
			if (charge.readyAt > 0 && charge.readyAt <= game.clock && charge.readyAt > game.clock - 5) Game.soundFor(p, SoundEvents.NOTE_BLOCK_HAT.value(), 2);
			if (game.clock % 20 == 0) game.steady(p, Hud.Line.HERO, Component.literal(hero.power + (wait > 0 ? " in " + wait + "s" : " [F]")).withStyle(wait > 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN)
				.append(Component.literal("   " + hero.big + (charge.full >= FULL ? " [sneak + F]" : " " + (int) charge.full + "%")).withStyle(charge.full >= FULL ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY)));
		});
	}

	/** The key that swaps hands. Says whether it was for a power, so nothing changes hands. */
	boolean use(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		Hero hero = c == null ? null : of(c.id);
		if (hero == null || game.phase() != Phase.FIGHT || c.lives <= 0 || !p.isAlive() || p.isSpectator()) return false;
		Charge charge = charges.computeIfAbsent(c.id, id -> new Charge());
		if (game.handsTied(p)) return true;
		if (p.isShiftKeyDown()) {
			if (charge.full < FULL) {
				game.flash(p, Component.literal(hero.big + " is at " + (int) charge.full + "%. Fight to charge it").withStyle(ChatFormatting.GRAY));
				return true;
			}
			if (!cast(() -> big(hero, c, p))) return true;
			charge.full = 0;
			charge.told = false;
			game.broadcast(Component.literal(c.name + ": " + hero.big + "!").withStyle(hero.color));
			return true;
		}
		if (game.clock < charge.readyAt) {
			game.flash(p, Component.literal(hero.power + " in " + (charge.readyAt - game.clock + 19) / 20 + "s").withStyle(ChatFormatting.GRAY));
			return true;
		}
		if (!cast(() -> small(hero, c, p))) return true;
		boolean free = hero == Hero.GAMBLER && game.random().nextInt(3) == 0;
		charge.readyAt = game.clock + (free ? 10 : hero.seconds * 20);
		if (free) {
			game.flash(p, Component.literal("Lucky! Roll again").withStyle(ChatFormatting.GREEN));
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.8f);
		}
		return true;
	}

	private interface Cast {
		boolean run();
	}

	private boolean cast(Cast what) {
		boolean was = casting;
		casting = true;
		try {
			return what.run();
		} finally {
			casting = was;
		}
	}

	// Who's near

	/** Everyone and everything this player is up against, close to a spot. */
	private List<LivingEntity> foes(Contestant c, Vec3 at, double reach) {
		List<LivingEntity> all = new ArrayList<>();
		game.eachFighter((o, p) -> {
			if (o != c && c.against(o) && p.isAlive() && p.position().distanceTo(at) <= reach) all.add(p);
		});
		for (Mob mob : game.arenaLevel().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(at, at).inflate(reach), m -> m.isAlive() && !mine.containsKey(m) && (game.goals.isPartOfSiege(m) || game.goals.guests.contains(m)))) if (mob.position().distanceTo(at) <= reach) all.add(mob);
		// Someone else's wolves are fair game.
		mine.forEach((mob, owner) -> {
			if (mob.isAlive() && owner != c && c.against(owner) && mob.position().distanceTo(at) <= reach) all.add(mob);
		});
		all.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(at)));
		return all;
	}

	private List<ServerPlayer> friends(Contestant c, Vec3 at, double reach) {
		List<ServerPlayer> all = new ArrayList<>();
		game.eachFighter((o, p) -> {
			if ((o == c || !c.against(o)) && p.isAlive() && p.position().distanceTo(at) <= reach) all.add(p);
		});
		return all;
	}

	private void hurt(Contestant by, LivingEntity who, float amount) {
		ServerPlayer p = game.player(by);
		ServerLevel level = game.arenaLevel();
		Play.exposed(who);
		who.hurtServer(level, p == null ? level.damageSources().magic() : level.damageSources().playerAttack(p), amount);
	}

	private static void shove(LivingEntity who, double x, double y, double z) {
		if (who instanceof ServerPlayer p) Play.push(p, x, y, z);
		else who.setDeltaMovement(x, y, z);
	}

	/** The spot they look at, up to this far. */
	private Vec3 aim(ServerPlayer p, double reach) {
		var hit = p.pick(reach, 1, false);
		return hit.getLocation();
	}

	private LivingEntity looksAt(Contestant c, ServerPlayer p, double reach) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		return foes(c, p.position(), reach).stream().filter(e -> {
			Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
			return to.normalize().dot(look) > 0.97;
		}).findFirst().orElse(null);
	}

	private static void noise(ServerLevel level, Vec3 at, String sound, float pitch) {
		net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.withDefaultNamespace(sound)).ifPresent(s -> level.playSound(null, BlockPos.containing(at), s.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, pitch));
	}

	private void noise(ServerPlayer p, String sound, float pitch) {
		net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.withDefaultNamespace(sound)).ifPresent(s -> p.level().playSound(null, p.blockPosition(), s.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, pitch));
	}

	private void keep(int ticks, java.util.function.IntConsumer does, Runnable after) {
		going.add(new Going(game.clock, game.clock + ticks, does, after));
	}

	private void boom(Contestant by, Vec3 at, float strength) {
		ServerLevel level = game.arenaLevel();
		cast(() -> {
			level.explode(game.player(by), at.x, at.y, at.z, strength, Level.ExplosionInteraction.NONE);
			return true;
		});
	}

	// The powers

	/** Says whether it went off. When there's nobody to use it on, it isn't used up. */
	private boolean small(Hero hero, Contestant c, ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
		switch (hero) {
			case BLAZE -> {
				shots.add(new Shot(c, eye.add(look), look.scale(1.3), 0, 2, ParticleTypes.FLAME, game.clock + 60));
				noise(p, "entity.blaze.shoot", 1);
			}
			case FROST -> {
				wall(p);
				noise(p, "block.glass.place", 0.8f);
			}
			case SHADOW -> {
				Vec3 to = aim(p, 10);
				Vec3 at = to.subtract(look.scale(0.6));
				Flair.send(level, ParticleTypes.WITCH, p.position().add(0, 1, 0), 30, 0.3, 0.6, 0.1);
				if (!level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) return miss(p, "There's no room");
				if (!level.getBlockState(BlockPos.containing(at).above()).getCollisionShape(level, BlockPos.containing(at).above()).isEmpty()) at = at.add(0, -1, 0);
				game.moveTo(p, at, p.getYRot());
				p.resetFallDistance();
				noise(p, "entity.enderman.teleport", 1.2f);
			}
			case TITAN -> {
				Play.push(p, look.x * 0.5, 0.9, look.z * 0.5);
				slams.remove(c.id);
				keep(80, t -> {
					ServerPlayer now = standing(c);
					if (now == null || t < 6) return;
					if (t == 12) Play.push(now, 0, -1.4, 0);
					if (!now.onGround() && t < 70 || !slams.add(c.id)) return;
					now.resetFallDistance();
					Flair.ring(now.level(), ParticleTypes.CLOUD, now.position().add(0, 0.2, 0), 3, 30);
					noise(now, "entity.generic.explode", 0.8f);
					cast(() -> {
						for (LivingEntity e : foes(c, now.position(), 5.5)) {
							hurt(c, e, 6);
							Vec3 way = Play.away(now.position(), e.position());
							shove(e, way.x * 0.9, 0.7, way.z * 0.9);
						}
						return true;
					});
				}, () -> slams.remove(c.id));
			}
			case MEDIC -> {
				for (ServerPlayer f : friends(c, p.position(), 8)) {
					f.heal(6);
					f.level().sendParticles(ParticleTypes.HEART, f.getX(), f.getY() + 1.5, f.getZ(), 6, 0.4, 0.4, 0.4, 0);
				}
				noise(p, "block.beacon.activate", 1.6f);
			}
			case STORM -> strike(c, aim(p, 40), 6);
			case RANGER -> {
				for (int i = -2; i <= 2; i++) {
					Arrow arrow = new Arrow(level, eye.x, eye.y - 0.1, eye.z, new ItemStack(Items.ARROW), null);
					arrow.setOwner(p);
					Vec3 way = look.yRot(i * 0.08f).scale(2.6);
					arrow.setDeltaMovement(way);
					arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
					level.addFreshEntity(arrow);
				}
				noise(p, "entity.arrow.shoot", 0.9f);
			}
			case ENGINEER -> {
				BlockPos at = BlockPos.containing(p.position().add(look.x * 2, 0, look.z * 2));
				if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) at = p.blockPosition();
				turret(c, Vec3.atBottomCenterOf(at));
				noise(p, "block.anvil.place", 1.4f);
			}
			case TRICKSTER -> {
				LivingEntity e = looksAt(c, p, 30);
				if (e == null) return miss(p, "Look at a player first");
				Vec3 there = e.position(), here = p.position();
				if (e instanceof ServerPlayer o) {
					game.moveTo(o, here, o.getYRot());
					game.flash(o, Component.literal(c.name + " swapped places with you!").withStyle(ChatFormatting.LIGHT_PURPLE));
				} else e.snapTo(here);
				game.moveTo(p, there, p.getYRot());
				p.resetFallDistance();
				noise(p, "entity.illusioner.mirror_move", 1);
			}
			case GRAVITY -> {
				List<LivingEntity> all = foes(c, p.position(), 12);
				if (all.isEmpty()) return miss(p, "Nobody is close enough");
				for (LivingEntity e : all) {
					Vec3 way = Play.away(e.position(), p.position());
					double far = Math.min(2, e.position().distanceTo(p.position()) * 0.2);
					shove(e, way.x * far, 0.4, way.z * far);
					hurt(c, e, 2);
				}
				Flair.ring(level, ParticleTypes.WITCH, p.position().add(0, 0.3, 0), 6, 40);
				noise(p, "entity.breeze.inhale", 0.8f);
			}
			case BERSERKER -> {
				Play.push(p, look.x * 1.9, 0.25, look.z * 1.9);
				Set<LivingEntity> done = new HashSet<>();
				keep(12, t -> {
					ServerPlayer now = standing(c);
					if (now == null) return;
					cast(() -> {
						for (LivingEntity e : foes(c, now.position(), 2.2)) if (done.add(e)) {
							hurt(c, e, 6);
							shove(e, look.x * 0.9, 0.5, look.z * 0.9);
						}
						return true;
					});
					Flair.send(now.level(), ParticleTypes.CLOUD, now.position().add(0, 0.3, 0), 4, 0.2, 0.1, 0.02);
				}, () -> {
				});
				noise(p, "entity.ravager.roar", 1.4f);
			}
			case BEASTMASTER -> {
				for (int i = 0; i < 2; i++) call(c, p, EntityTypes.WOLF, 300, 1.6);
				noise(p, "entity.wolf.ambient", 0.8f);
			}
			case BOMBER -> {
				shots.add(new Shot(c, eye.add(look.scale(0.6)), look.scale(1.1).add(0, 0.2, 0), 0.06, 2.4f, ParticleTypes.SMOKE, game.clock + 80));
				noise(p, "entity.tnt.primed", 1.3f);
			}
			case ANGEL -> {
				for (ServerPlayer f : friends(c, p.position(), 5)) {
					Play.push(f, f.getDeltaMovement().x, 1.25, f.getDeltaMovement().z);
					f.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
				}
				Flair.ring(level, ParticleTypes.CLOUD, p.position().add(0, 0.2, 0), 2, 24);
				noise(p, "entity.breeze.jump", 1.2f);
			}
			case PIRATE -> {
				LivingEntity e = looksAt(c, p, 22);
				if (e != null && level.clip(new net.minecraft.world.level.ClipContext(eye, e.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
					Flair.line(level, ParticleTypes.CRIT, eye.subtract(0, 0.3, 0), e.position().add(0, 1, 0), 0.4);
					Vec3 way = Play.away(e.position(), p.position());
					double far = Math.min(2.4, 0.5 + e.position().distanceTo(p.position()) * 0.13);
					hurt(c, e, 2);
					shove(e, way.x * far, 0.45, way.z * far);
					if (e instanceof ServerPlayer o) game.flash(o, Component.literal(c.name + " hooked you!").withStyle(ChatFormatting.DARK_AQUA));
				} else {
					Vec3 to = aim(p, 24);
					if (to.distanceTo(eye) > 23) return miss(p, "Nothing to hook");
					Flair.line(level, ParticleTypes.CRIT, eye.subtract(0, 0.3, 0), to, 0.4);
					Vec3 way = to.subtract(eye);
					double far = Math.min(2.2, 0.5 + way.length() * 0.1);
					way = way.normalize().scale(far);
					Play.push(p, way.x, way.y * 0.8 + 0.35, way.z);
					p.resetFallDistance();
					p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, false, false));
				}
				noise(p, "entity.fishing_bobber.throw", 0.6f);
				noise(p, "block.chain.place", 1.2f);
			}
			case TIMEKEEPER -> {
				java.util.ArrayDeque<Past> mine = past.get(c.id);
				if (mine == null || mine.size() < 4) return miss(p, "Too soon");
				Past then = mine.stream().filter(b -> level.getBlockState(BlockPos.containing(b.at)).getCollisionShape(level, BlockPos.containing(b.at)).isEmpty()).findFirst().orElse(null);
				if (then == null) return miss(p, "There's no way back");
				Vec3 was = p.position().add(0, 1, 0);
				for (Past b : mine) Flair.send(level, ParticleTypes.END_ROD, b.at.add(0, 1, 0), 2, 0.1, 0.2, 0);
				Flair.send(level, ParticleTypes.REVERSE_PORTAL, was, 30, 0.3, 0.6, 0.05);
				game.moveTo(p, then.at, p.getYRot());
				p.resetFallDistance();
				if (then.health > p.getHealth()) p.setHealth(Math.min(p.getMaxHealth(), then.health));
				p.clearFire();
				mine.clear();
				noise(p, "block.bell.resonate", 1.8f);
			}
			case NECROMANCER -> {
				for (int i = 0; i < 2; i++) undead(call(c, p, peaceful() ? EntityTypes.WOLF : EntityTypes.SKELETON, 240, 1.8));
				Flair.ring(level, ParticleTypes.SOUL, p.position().add(0, 0.2, 0), 2, 20);
				noise(p, "entity.skeleton.ambient", 0.7f);
			}
			case KNIGHT -> {
				p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 3, false, false));
				keep(60, t -> {
					ServerPlayer now = standing(c);
					if (now == null || t % 4 != 0) return;
					Flair.ring(now.level(), ParticleTypes.END_ROD, now.position().add(0, 0.3 + t % 12 * 0.12, 0), 0.9, 10);
				}, () -> {
				});
				noise(p, "item.shield.block", 0.8f);
				noise(p, "block.anvil.land", 1.6f);
			}
			case SPIDER -> {
				Shot web = new Shot(c, eye.add(look.scale(0.6)), look.scale(1.5).add(0, 0.05, 0), 0.02, 0, ParticleTypes.CLOUD, game.clock + 50);
				web.lands = at -> {
					web(at);
					for (LivingEntity e : foes(c, at, 2.2)) hurt(c, e, 2);
				};
				shots.add(web);
				noise(p, "entity.spider.ambient", 1.5f);
			}
			case ALCHEMIST -> {
				Shot flask = new Shot(c, eye.add(look.scale(0.6)), look.scale(1).add(0, 0.2, 0), 0.06, 0, ParticleTypes.WITCH, game.clock + 70);
				flask.lands = at -> {
					Holder<MobEffect> bad = List.of(MobEffects.POISON, MobEffects.SLOWNESS, MobEffects.WEAKNESS, MobEffects.LEVITATION).get(game.random().nextInt(4));
					boolean up = bad == MobEffects.LEVITATION;
					for (LivingEntity e : foes(c, at, 4)) {
						hurt(c, e, 4);
						e.addEffect(new MobEffectInstance(bad, up ? 30 : 100, up ? 2 : 1));
					}
					for (ServerPlayer f : friends(c, at, 4)) f.heal(6);
					Flair.send(level, ParticleTypes.WITCH, at.add(0, 0.5, 0), 60, 1.4, 0.6, 0.1);
					Flair.ring(level, ParticleTypes.WITCH, at.add(0, 0.2, 0), 3.6, 40);
					noise(level, at, "block.glass.break", 1.2f);
				};
				shots.add(flask);
				noise(p, "entity.splash_potion.throw", 0.8f);
			}
			case GAMBLER -> {
				for (int i = 0; i < 12; i++) {
					Hero other = roll(hero);
					if (!small(other, c, p)) continue;
					game.flash(p, Component.literal("You rolled " + other.power + "!").withStyle(other.color));
					return true;
				}
				return false;
			}
		}
		return true;
	}

	private final Set<UUID> slams = new HashSet<>();
	private static final List<Holder<MobEffect>> BAD = List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.SLOWNESS, MobEffects.WEAKNESS, MobEffects.BLINDNESS, MobEffects.NAUSEA, MobEffects.MINING_FATIGUE);

	/** Where someone was a moment ago, and how they were. */
	private record Past(Vec3 at, float health) {
	}

	private final Map<UUID, java.util.ArrayDeque<Past>> past = new HashMap<>();

	/** Nobody rolls themselves, or what only works with someone in sight. */
	private Hero roll(Hero not) {
		List<Hero> all = new ArrayList<>(List.of(Hero.values()));
		all.removeAll(List.of(Hero.GAMBLER, Hero.TIMEKEEPER, not));
		return all.get(game.random().nextInt(all.size()));
	}

	private boolean peaceful() {
		return game.settings.difficulty == Settings.Difficulty.PEACEFUL;
	}

	/** Whoever started something that goes on for a while. Null once they're down, so it doesn't go on around someone who only watches. */
	private ServerPlayer standing(Contestant c) {
		ServerPlayer p = game.player(c);
		return p == null || !p.isAlive() || p.isSpectator() || c.lives <= 0 ? null : p;
	}

	private boolean miss(ServerPlayer p, String why) {
		game.flash(p, Component.literal(why).withStyle(ChatFormatting.GRAY));
		return false;
	}

	private boolean big(Hero hero, Contestant c, ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 look = p.getLookAngle();
		switch (hero) {
			case BLAZE -> keep(100, t -> {
				ServerPlayer now = standing(c);
				if (now == null || t % 5 != 0) return;
				Flair.ring(now.level(), ParticleTypes.FLAME, now.position().add(0, 0.2, 0), 5, 40);
				Flair.ring(now.level(), ParticleTypes.FLAME, now.position().add(0, 1.2, 0), 4.5, 24);
				if (t % 10 == 0) cast(() -> {
					for (LivingEntity e : foes(c, now.position(), 5.5)) {
						hurt(c, e, 2);
						e.igniteForSeconds(3);
					}
					return true;
				});
			}, () -> {
			});
			case FROST -> {
				List<LivingEntity> all = foes(c, p.position(), 10);
				if (all.isEmpty()) return miss(p, "Nobody is close enough");
				for (LivingEntity e : all) {
					if (e instanceof ServerPlayer o) game.events.hold(o, 60);
					else e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 6));
					e.setTicksFrozen(200);
					Flair.send(level, ParticleTypes.SNOWFLAKE, e.position().add(0, 1, 0), 40, 0.4, 0.8, 0.05);
				}
				Flair.ring(level, ParticleTypes.SNOWFLAKE, p.position().add(0, 0.3, 0), 10, 90);
			}
			case SHADOW -> vanish(c, p, 140);
			case TITAN -> {
				Game.setModifier(p, Attributes.SCALE, GIANT, 1, Operation.ADD_MULTIPLIED_TOTAL);
				Game.setModifier(p, Attributes.ATTACK_DAMAGE, GIANT, 0.5, Operation.ADD_MULTIPLIED_TOTAL);
				Game.setModifier(p, Attributes.MAX_HEALTH, GIANT, 20, Operation.ADD_VALUE);
				p.heal(20);
				noise(p, "entity.ravager.roar", 0.5f);
				keep(200, t -> {
				}, () -> {
					ServerPlayer now = game.player(c);
					if (now == null) return;
					for (var a : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE)) Game.setModifier(now, a, GIANT, 0, Operation.ADD_MULTIPLIED_TOTAL);
					Game.setModifier(now, Attributes.MAX_HEALTH, GIANT, 0, Operation.ADD_VALUE);
					if (now.getHealth() > now.getMaxHealth()) now.setHealth(now.getMaxHealth());
				});
			}
			case MEDIC -> {
				Vec3 at = p.position();
				keep(160, t -> {
					if (t % 10 != 0) return;
					Flair.ring(level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 0.2, 0), 5, 36);
					for (ServerPlayer f : friends(c, at, 5)) {
						f.heal(1);
						f.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20, 1, false, false));
					}
				}, () -> {
				});
			}
			case STORM -> keep(100, t -> {
				ServerPlayer now = standing(c);
				if (now == null || t % 10 != 0) return;
				List<LivingEntity> all = foes(c, now.position(), 40);
				if (!all.isEmpty()) cast(() -> {
					strike(c, all.get(game.random().nextInt(all.size())).position(), 4);
					return true;
				});
			}, () -> {
			});
			case RANGER -> {
				Vec3 at = aim(p, 60);
				for (LivingEntity e : foes(c, p.position(), 200)) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
				keep(60, t -> {
					ServerPlayer now = game.player(c);
					for (int i = 0; i < 2; i++) {
						Arrow arrow = new Arrow(level, at.x + (game.random().nextFloat() - 0.5) * 8, at.y + 16, at.z + (game.random().nextFloat() - 0.5) * 8, new ItemStack(Items.ARROW), null);
						if (now != null) arrow.setOwner(now);
						arrow.setDeltaMovement(0, -1.6, 0);
						arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
						level.addFreshEntity(arrow);
					}
				}, () -> {
				});
			}
			case ENGINEER -> {
				Vec3 at = aim(p, 60);
				for (int i = 0; i < 8; i++) {
					int when = 10 + i * 5;
					Vec3 from = at.add((game.random().nextFloat() - 0.5) * 9, 22, (game.random().nextFloat() - 0.5) * 9);
					keep(when + 1, t -> {
						if (t == when) shots.add(new Shot(c, from, new Vec3(0, -1.2, 0), 0.02, 2.2f, ParticleTypes.FLAME, game.clock + 60));
					}, () -> {
					});
				}
				Flair.ring(level, ParticleTypes.FLAME, at.add(0, 0.3, 0), 4.5, 40);
				noise(p, "entity.firework_rocket.launch", 0.7f);
			}
			case TRICKSTER -> {
				List<Entity> copies = new ArrayList<>();
				for (int i = 0; i < 6; i++) {
					double a = Math.TAU * i / 6;
					Vec3 at = p.position().add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
					if (level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) copies.add(Displays.statue(level, at, p.getYRot() + i * 60, p, 1));
				}
				Flair.send(level, ParticleTypes.POOF, p.position().add(0, 1, 0), 60, 2, 0.8, 0.03);
				vanish(c, p, 80);
				keep(120, t -> {
				}, () -> copies.forEach(Displays::remove));
			}
			case GRAVITY -> {
				Vec3 at = aim(p, 30).add(0, 1.5, 0);
				noise(p, "block.portal.trigger", 1.6f);
				keep(100, t -> {
					Flair.send(level, ParticleTypes.PORTAL, at, 30, 0.4, 0.4, 1.2);
					Flair.send(level, ParticleTypes.SMOKE, at, 14, 0.25, 0.25, 0.01);
					if (t % 2 == 0) for (LivingEntity e : foes(c, at, 12)) {
						Vec3 way = at.subtract(e.position().add(0, 0.8, 0));
						double far = Math.max(1, way.length());
						Vec3 v = e.getDeltaMovement().scale(0.6).add(way.scale(0.22 / far));
						shove(e, v.x, v.y + 0.04, v.z);
						e.resetFallDistance();
					}
					if (t % 20 == 10) cast(() -> {
						for (LivingEntity e : foes(c, at, 3.5)) hurt(c, e, 3);
						return true;
					});
				}, () -> boom(c, at, 2));
			}
			case BERSERKER -> {
				raging.add(c.id);
				p.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 1));
				Game.setModifier(p, Attributes.ATTACK_DAMAGE, RAGE, 0.5, Operation.ADD_MULTIPLIED_TOTAL);
				noise(p, "entity.ravager.roar", 0.8f);
				keep(160, t -> {
					ServerPlayer now = standing(c);
					if (now != null && t % 4 == 0) Flair.send(now.level(), ParticleTypes.ANGRY_VILLAGER, now.position().add(0, 1.8, 0), 1, 0.4, 0.3, 0);
				}, () -> {
					raging.remove(c.id);
					ServerPlayer now = game.player(c);
					if (now != null) Game.setModifier(now, Attributes.ATTACK_DAMAGE, RAGE, 0, Operation.ADD_MULTIPLIED_TOTAL);
				});
			}
			case BEASTMASTER -> {
				call(c, p, EntityTypes.IRON_GOLEM, 400, 2.5);
				noise(p, "entity.iron_golem.repair", 0.7f);
			}
			case BOMBER -> {
				Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
				Vec3 from = p.position();
				for (int i = 1; i <= 8; i++) {
					int when = i * 4;
					Vec3 at = ground(from.add(flat.scale(1.5 + i * 2.2)));
					keep(when + 1, t -> {
						if (t == 1) Flair.ring(level, ParticleTypes.FLAME, at.add(0, 0.2, 0), 1.6, 14);
						if (t == when) boom(c, at.add(0, 0.6, 0), 2.6f);
					}, () -> {
					});
				}
				noise(p, "entity.tnt.primed", 0.8f);
			}
			case ANGEL -> {
				if (p.isCreative()) return false;
				winged.add(c.id);
				p.getAbilities().mayfly = true;
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				Play.push(p, 0, 0.6, 0);
				noise(p, "entity.phantom.flap", 0.8f);
				keep(120, t -> {
					ServerPlayer now = game.player(c);
					if (now != null && t % 3 == 0) Flair.send(now.level(), ParticleTypes.CLOUD, now.position().add(0, 1, 0), 3, 0.5, 0.2, 0);
				}, () -> land(c));
			}
			case PIRATE -> {
				for (int row = 0; row < 3; row++) {
					int when = 1 + row * 12;
					keep(when + 1, t -> {
						ServerPlayer now = t == when ? standing(c) : null;
						if (now == null) return;
						Vec3 way = now.getLookAngle();
						for (int i = -2; i <= 2; i++) shots.add(new Shot(c, now.getEyePosition().add(way), way.yRot(i * 0.14f).scale(1.25).add(0, 0.12, 0), 0.04, 2.1f, ParticleTypes.SMOKE, game.clock + 60));
						noise(now, "entity.generic.explode", 1.4f);
						Flair.send(now.level(), ParticleTypes.CLOUD, now.getEyePosition().add(way.scale(1.5)), 14, 0.5, 0.2, 0.03);
					}, () -> {
					});
				}
			}
			case TIMEKEEPER -> {
				noise(p, "block.beacon.deactivate", 0.6f);
				keep(120, t -> {
					ServerPlayer now = standing(c);
					if (now == null) return;
					if (t % 10 == 0) {
						Flair.ring(now.level(), ParticleTypes.END_ROD, now.position().add(0, 0.2, 0), 13, 60);
						noise(now, "block.note_block.hat", t % 20 == 0 ? 0.6f : 0.8f);
						for (LivingEntity e : foes(c, now.position(), 13)) {
							e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 3, false, false));
							e.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 15, 2, false, false));
							e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 15, 0, false, false));
						}
					}
					for (var shot : now.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, now.getBoundingBox().inflate(13), s -> s.getOwner() != now)) {
						if (shot.getDeltaMovement().lengthSqr() > 0.05) shot.setDeltaMovement(shot.getDeltaMovement().scale(0.6));
					}
				}, () -> {
				});
			}
			case NECROMANCER -> {
				for (int i = 0; i < 6; i++) undead(call(c, p, peaceful() ? EntityTypes.WOLF : EntityTypes.ZOMBIE, 300, 2.6));
				Flair.ring(level, ParticleTypes.SOUL_FIRE_FLAME, p.position().add(0, 0.2, 0), 3, 40);
				noise(p, "entity.zombie_villager.converted", 0.8f);
			}
			case KNIGHT -> {
				Mob horse = call(c, p, EntityTypes.HORSE, 240, 0.5);
				if (horse == null) return false;
				if (horse instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h) h.setTamed(true);
				horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				horse.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
				for (var a : List.of(Pair.of(Attributes.MOVEMENT_SPEED, 0.36), Pair.of(Attributes.JUMP_STRENGTH, 0.9), Pair.of(Attributes.STEP_HEIGHT, 1.2), Pair.of(Attributes.MAX_HEALTH, 40.0))) {
					var has = horse.getAttribute(a.getFirst());
					if (has != null) has.setBaseValue(a.getSecond());
				}
				horse.setHealth(40);
				horse.snapTo(p.position());
				p.startRiding(horse);
				noise(p, "entity.horse.angry", 0.9f);
				Map<LivingEntity, Integer> hit = new HashMap<>();
				keep(240, t -> {
					ServerPlayer now = standing(c);
					if (now == null || !horse.isAlive() || now.getVehicle() != horse || t % 2 != 0) return;
					cast(() -> {
						for (LivingEntity e : foes(c, horse.position(), 2.6)) {
							if (e == horse || t - hit.getOrDefault(e, -100) < 20) continue;
							hit.put(e, t);
							Vec3 way = Play.away(horse.position(), e.position());
							hurt(c, e, 5);
							shove(e, way.x * 1.1, 0.55, way.z * 1.1);
						}
						return true;
					});
					if (t % 6 == 0) Flair.send(now.level(), ParticleTypes.CLOUD, horse.position().add(0, 0.2, 0), 3, 0.4, 0.05, 0.01);
				}, () -> {
				});
			}
			case SPIDER -> {
				for (int i = 0; i < 4; i++) call(c, p, peaceful() ? EntityTypes.WOLF : EntityTypes.SPIDER, 300, 2);
				noise(p, "entity.spider.death", 0.7f);
			}
			case ALCHEMIST -> {
				for (ServerPlayer f : friends(c, p.position(), 6)) {
					f.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 1));
					f.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 0));
					f.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 0));
					f.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
					Flair.send(level, ParticleTypes.WITCH, f.position().add(0, 1, 0), 40, 0.4, 0.8, 0.1);
				}
				noise(p, "block.brewing_stand.brew", 1);
			}
			case GAMBLER -> {
				for (int i = 0; i < 12; i++) {
					Hero other = roll(hero);
					if (!big(other, c, p)) continue;
					game.broadcast(Component.literal(c.name + " rolled " + other.big + "!").withStyle(other.color));
					return true;
				}
				return false;
			}
		}
		noise(p, "item.totem.use", 1.4f);
		return true;
	}

	private void land(Contestant c) {
		ServerPlayer p = game.player(c);
		if (!winged.remove(c.id) || p == null || p.isCreative() || p.isSpectator() || game.owner().isFlying(p)) return;
		p.getAbilities().mayfly = false;
		p.getAbilities().flying = false;
		p.onUpdateAbilities();
		p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
	}

	private Vec3 ground(Vec3 near) {
		ServerLevel level = game.arenaLevel();
		BlockPos.MutableBlockPos pos = BlockPos.containing(near).above(3).mutable();
		for (int i = 0; i < 9 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); i++) pos.move(0, -1, 0);
		return Vec3.atBottomCenterOf(pos);
	}

	// Their things

	private void strike(Contestant c, Vec3 at, float damage) {
		game.flash(game.arenaLevel(), at);
		for (LivingEntity e : foes(c, at, 3)) {
			hurt(c, e, damage);
			e.igniteForSeconds(2);
		}
	}

	private void tickShots() {
		if (shots.isEmpty()) return;
		ServerLevel level = game.arenaLevel();
		for (Shot shot : List.copyOf(shots)) {
			Vec3 to = shot.at.add(shot.speed);
			// Anywhere on them counts, from their feet to the top of their head, also halfway between two ticks.
			Vec3 from = shot.at, there = to;
			boolean lands = game.clock >= shot.until || foes(shot.by, to, 5).stream().map(e -> e.getBoundingBox().inflate(0.4)).anyMatch(box -> box.contains(there) || box.clip(from, there).isPresent());
			for (int i = 1; i <= 3 && !lands; i++) {
				BlockPos pos = BlockPos.containing(shot.at.add(shot.speed.scale(i / 3.0)));
				if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
					lands = true;
					to = shot.at.add(shot.speed.scale((i - 1) / 3.0));
				}
			}
			Flair.send(level, shot.trail, to, 5, 0.1, 0.1, 0.01);
			Flair.send(level, ParticleTypes.SMOKE, to, 2, 0.05, 0.05, 0);
			if (lands) {
				shots.remove(shot);
				Vec3 at = to;
				if (shot.lands == null) boom(shot.by, at, shot.strength);
				else cast(() -> {
					shot.lands.accept(at);
					return true;
				});
				if (game.phase() != Phase.FIGHT) return;
				continue;
			}
			shot.at = to;
			shot.speed = shot.speed.add(0, -shot.gravity, 0);
		}
	}

	private void wall(ServerPlayer p) {
		ServerLevel level = p.level();
		net.minecraft.core.Direction side = p.getDirection().getClockWise();
		BlockPos middle = p.blockPosition().relative(p.getDirection(), 3);
		for (int w = -2; w <= 2; w++) for (int h = 0; h < 3; h++) {
			BlockPos pos = middle.relative(side, w).above(h);
			BlockState was = level.getBlockState(pos);
			if (!was.isAir() || !level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pos), LivingEntity::isAlive).isEmpty()) continue;
			level.setBlock(pos, Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
			ice.add(new Melting(pos, was, Blocks.PACKED_ICE, game.clock + 120));
		}
	}

	/** Webs in the air around a spot. */
	private void web(Vec3 at) {
		ServerLevel level = game.arenaLevel();
		BlockPos middle = BlockPos.containing(at);
		for (BlockPos near : BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 1, 1))) {
			BlockPos pos = near.immutable();
			BlockState was = level.getBlockState(pos);
			boolean corner = pos.getX() != middle.getX() && pos.getZ() != middle.getZ();
			if (!was.isAir() || corner && game.random().nextBoolean()) continue;
			level.setBlock(pos, Blocks.COBWEB.defaultBlockState(), Block.UPDATE_CLIENTS);
			ice.add(new Melting(pos, was, Blocks.COBWEB, game.clock + 100));
		}
		Flair.send(level, ParticleTypes.POOF, at.add(0, 0.5, 0), 16, 0.6, 0.4, 0.02);
	}

	private void melt(boolean all) {
		if (ice.isEmpty()) return;
		ServerLevel level = game.arenaLevel();
		for (Melting m : List.copyOf(ice)) {
			if (!all && game.clock < m.when) continue;
			ice.remove(m);
			if (level.getBlockState(m.pos).is(m.now)) level.setBlock(m.pos, m.was, Block.UPDATE_CLIENTS);
		}
	}

	private void turret(Contestant c, Vec3 at) {
		ServerLevel level = game.arenaLevel();
		Entity foot = Displays.block(level, at.add(0, 0.3, 0), Blocks.DISPENSER.defaultBlockState(), 0.7f), head = Displays.block(level, at.add(0, 1, 0), Blocks.OBSERVER.defaultBlockState(), 0.6f);
		keep(240, t -> {
			if (t % 10 != 0) return;
			Vec3 from = at.add(0, 1.2, 0);
			LivingEntity target = foes(c, from, 16).stream().filter(e -> level.clip(new net.minecraft.world.level.ClipContext(from, e.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e)).getType() == net.minecraft.world.phys.HitResult.Type.MISS).findFirst().orElse(null);
			if (target == null) return;
			Vec3 way = target.position().add(0, target.getBbHeight() * 0.6, 0).subtract(from);
			Arrow arrow = new Arrow(level, from.x + way.normalize().x * 0.8, from.y, from.z + way.normalize().z * 0.8, new ItemStack(Items.ARROW), null);
			ServerPlayer owner = game.player(c);
			if (owner != null) arrow.setOwner(owner);
			arrow.setDeltaMovement(way.normalize().scale(1.7).add(0, way.length() * 0.012, 0));
			arrow.setBaseDamage(1.2);
			arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
			level.addFreshEntity(arrow);
			level.playSound(null, BlockPos.containing(at), SoundEvents.NOTE_BLOCK_HAT.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 0.6f);
		}, () -> {
			Displays.remove(foot);
			Displays.remove(head);
			Flair.send(level, ParticleTypes.POOF, at.add(0, 0.8, 0), 14, 0.3, 0.4, 0.02);
		});
	}

	/** Animals that fight for someone, and whose they are. */
	private final Map<Mob, Contestant> mine = new HashMap<>();

	/** A hero's animals leave their own side alone, and their own side leaves them alone. */
	boolean spares(Entity who, Entity by) {
		if (mine.isEmpty() || by == null) return false;
		Contestant a = side(who), b = side(by);
		return a != null && b != null && (mine.containsKey(who) || mine.containsKey(by)) && !a.against(b);
	}

	private Contestant side(Entity e) {
		return e instanceof ServerPlayer p ? game.contestants.get(p.getUUID()) : e instanceof Mob m ? mine.get(m) : null;
	}

	/** What a wolf does counts for whoever called it. */
	void credit(ServerPlayer victim, Mob by) {
		Contestant c = mine.get(by);
		ServerPlayer owner = c == null ? null : game.player(c);
		if (owner != null && owner != victim) game.blame(victim, owner);
	}

	/** The sun doesn't bother the ones who rise for someone. */
	private static void undead(Mob mob) {
		if (mob != null && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && mob.getType() != EntityTypes.WOLF) mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
	}

	private Mob call(Contestant c, ServerPlayer p, net.minecraft.world.entity.EntityType<? extends Mob> type, int ticks, double away) {
		double a = game.random().nextFloat() * Math.TAU;
		Mob mob = game.events.spawnAt(type, ground(p.position().add(Math.cos(a) * away, 0, Math.sin(a) * away)));
		if (mob == null) return null;
		mine.put(mob, c);
		keep(ticks, t -> {
			if (t % 10 != 0 || !mob.isAlive()) return;
			LivingEntity target = foes(c, mob.position(), 40).stream().findFirst().orElse(null);
			if (target != null && mob.getTarget() != target) mob.setTarget(target);
			else if (target == null) {
				ServerPlayer owner = game.player(c);
				if (owner != null && mob.distanceToSqr(owner) > 25) mob.getNavigation().moveTo(owner, 1.2);
			}
		}, () -> {
			mine.remove(mob);
			if (!mob.isAlive()) return;
			Flair.send(game.arenaLevel(), ParticleTypes.POOF, mob.position().add(0, 0.7, 0), 20, 0.4, 0.5, 0.02);
			mob.ejectPassengers();
			mob.discard();
		});
		return mob;
	}

	private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	/** Gone, armor and all, until they hit someone. */
	private void vanish(Contestant c, ServerPlayer p, int ticks) {
		hidden.add(c.id);
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 0, false, false));
		Flair.send(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 30, 0.3, 0.7, 0.03);
		keep(ticks, t -> {
			ServerPlayer now = game.player(c);
			if (now != null && hidden.contains(c.id) && t % 5 == 0) dress(now, false);
		}, () -> reappear(c.id));
	}

	private void reappear(UUID id) {
		if (!hidden.remove(id)) return;
		ServerPlayer p = game.server.getPlayerList().getPlayer(id);
		if (p == null) return;
		p.removeEffect(MobEffects.INVISIBILITY);
		dress(p, true);
		Flair.send(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 20, 0.3, 0.6, 0.02);
	}

	private void dress(ServerPlayer p, boolean really) {
		List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
		for (EquipmentSlot slot : WORN) slots.add(Pair.of(slot, really ? p.getItemBySlot(slot).copy() : ItemStack.EMPTY));
		for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (o != p && o.level() == p.level()) o.connection.send(new ClientboundSetEquipmentPacket(p.getId(), slots));
	}

	/** Nobody sees what they wear, for as long as they're invisible. */
	void undressed(ServerPlayer p) {
		dress(p, false);
	}

	void dressed(ServerPlayer p) {
		dress(p, true);
	}

	/** For the tests: somebody else, right now. */
	void become(Contestant c, ServerPlayer p, Hero hero) {
		heroes.put(c.id, hero);
		picked.add(c.id);
		prepare(c, p);
	}

	/** For the tests. */
	void full(UUID id) {
		Charge charge = charges.computeIfAbsent(id, i -> new Charge());
		charge.full = FULL;
		charge.readyAt = 0;
	}
}
