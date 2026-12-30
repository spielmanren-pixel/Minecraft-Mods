package dev.matchpoint;

import dev.matchpoint.Contestant.Camp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One murderer nobody knows, one detective with a bow, and everyone else collecting gold for one. */
final class Mystery extends Play {
	/** Time to spread out before the murderer gets the knife. */
	private static final int CALM = 200;
	private static final int THROWS = 120, RELOADS = 100;

	private final Set<UUID> murderers = new HashSet<>();
	private UUID detective;
	private String detectiveName;
	private final List<ItemEntity> gold = new ArrayList<>();
	private final Map<UUID, Integer> collected = new HashMap<>();
	private final Map<UUID, Integer> reloads = new HashMap<>();
	private final Map<UUID, Integer> thrown = new HashMap<>();
	private final List<Entity> bodies = new ArrayList<>();
	/** The detective's bow, lying where they fell. */
	private ItemEntity bow;
	private boolean striking;
	/** Who shot someone who did nothing. They're next. */
	private UUID guilty;

	Mystery(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.pointTheWay = false;
		s.tracker = false;
		s.hitInfo = false;
		s.heartbeat = false;
		s.killFeed = true;
		s.trophies = false;
		s.dropLoot = false;
		s.glowDrops = false;
		s.lightning = false;
		s.bounty = false;
		s.graceSeconds = 0;
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.borderMinutes = 0;
		s.reveal = Settings.Reveal.NEVER;
		s.quietWatchers = true;
		s.showHealth = false;
		s.locatorBar = false;
		s.autoArmor = false;
	}

	@Override
	boolean secret() {
		return true;
	}

	@Override
	String subtitle() {
		return "Trust nobody";
	}

	@Override
	void start() {
		List<Contestant> order = shuffled();
		int bad = order.size() < 2 ? 0 : hunters(order.size(), 8);
		game.camps(List.of(Camp.INNOCENTS, Camp.MURDERERS));
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			ServerPlayer p = game.player(c);
			boolean murders = i < bad, solves = i == bad && order.size() > 2;
			game.join(c, murders ? Camp.MURDERERS : Camp.INNOCENTS);
			if (murders) murderers.add(c.id);
			if (solves) {
				detective = c.id;
				detectiveName = c.name;
				arm(p, "Detective's bow");
			}
			String role = murders ? "You're the murderer" : solves ? "You're the detective" : "You're innocent";
			String how = murders ? "You get a knife in 10 seconds. Don't get caught" : solves ? "You have a bow. Find the murderer" : "Collect " + settings().goldForBow + " gold for a bow. Trust nobody";
			game.titleFor(p, Component.literal(role).withStyle(murders ? ChatFormatting.RED : solves ? ChatFormatting.AQUA : ChatFormatting.GREEN, ChatFormatting.BOLD), Component.literal(how).withStyle(ChatFormatting.GRAY), 100);
			p.sendSystemMessage(Component.literal(role + ". ").withStyle(murders ? ChatFormatting.RED : solves ? ChatFormatting.AQUA : ChatFormatting.GREEN).append(Component.literal(how + ".").withStyle(ChatFormatting.GRAY)));
		}
		for (int i = 0; i < order.size() * 3; i++) spread();
		game.showBoard();
	}

	private void arm(ServerPlayer p, String name) {
		if (count(p, s -> s.is(Items.BOW)) == 0) put(p, 1, tool(Items.BOW, name, ChatFormatting.AQUA));
		if (count(p, s -> s.is(Items.ARROW)) == 0) put(p, 2, Goals.mark(new ItemStack(Items.ARROW), "tool"));
	}

	private void spread() {
		ServerLevel level = game.arenaLevel();
		BlockPos at = game.supplySpot(level);
		ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, Goals.mark(new ItemStack(Items.GOLD_INGOT), "gold"));
		item.setDeltaMovement(Vec3.ZERO);
		level.addFreshEntity(item);
		gold.add(item);
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		if (murderers.contains(c.id) && game.clock > CALM) put(p, 1, knife());
	}

	private static ItemStack knife() {
		return tool(Items.IRON_SWORD, "Knife: right-click to throw it", ChatFormatting.RED);
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (c.camp == null) game.join(c, Camp.INNOCENTS);
	}

	private void kill(ServerPlayer victim, DamageSource source) {
		striking = true;
		try {
			Play.exposed(victim);
			victim.hurtServer(victim.level(), source, 1000);
		} finally {
			striking = false;
		}
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (striking || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		if (by == null || c == null) return null;
		ServerPlayer attacker = game.player(by);
		boolean shot = source.getDirectEntity() instanceof AbstractArrow;
		boolean stabbed = !shot && murderers.contains(by.id) && attacker != null && attacker.getMainHandItem().is(Items.IRON_SWORD);
		if (!shot && !stabbed || murderers.contains(by.id) && murderers.contains(c.id)) return false;
		boolean wrong = shot && !murderers.contains(by.id) && !murderers.contains(c.id);
		kill(victim, source);
		if (wrong && attacker != null) {
			guilty = by.id;
			attacker.sendSystemMessage(Component.literal(c.name + " was innocent!").withStyle(ChatFormatting.RED));
			kill(attacker, attacker.damageSources().generic());
		}
		return false;
	}

	/** A throw goes straight to the first player in the way. */
	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (!murderers.contains(c.id) || !held.is(Items.IRON_SWORD)) return false;
		int wait = thrown.getOrDefault(c.id, -THROWS) + THROWS - game.clock;
		if (wait > 0) {
			game.flash(p, Component.literal("You can throw again in " + (wait + 19) / 20).withStyle(ChatFormatting.GRAY));
			return true;
		}
		thrown.put(c.id, game.clock);
		p.getCooldowns().addCooldown(held, THROWS);
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		HitResult wall = p.pick(18, 1, false);
		double reach = wall.getType() == HitResult.Type.MISS ? 18 : wall.getLocation().distanceTo(eye);
		ServerPlayer hit = null;
		double near = reach;
		for (Contestant o : game.fighters()) {
			ServerPlayer op = game.player(o);
			if (o == c || op.level() != p.level() || murderers.contains(o.id)) continue;
			double at = op.getBoundingBox().inflate(0.25).clip(eye, eye.add(look.scale(18))).map(v -> v.distanceTo(eye)).orElse(99.0);
			if (at >= near) continue;
			near = at;
			hit = op;
		}
		for (double d = 1; d < near; d += 0.7) p.level().sendParticles(ParticleTypes.CRIT, eye.x + look.x * d, eye.y - 0.2 + look.y * d, eye.z + look.z * d, 1, 0, 0, 0, 0);
		noise(p.position(), "entity.player.attack.sweep", 1, 1.4f);
		if (hit != null) kill(hit, p.damageSources().playerAttack(p));
		return true;
	}

	@Override
	void onKill(Contestant killer, Contestant victim) {
		ServerPlayer p = game.player(killer);
		if (p != null) game.flash(p, Component.literal(murderers.contains(killer.id) ? "Hope nobody saw that" : murderers.contains(victim.id) ? "You got the murderer!" : "They were innocent").withStyle(ChatFormatting.GOLD));
	}

	@Override
	void beforeDeath(Contestant c, ServerPlayer p) {
		boolean armed = count(p, s -> s.is(Items.BOW)) > 0;
		empty(p);
		if (!armed || murderers.contains(c.id) || bow != null && bow.isAlive()) return;
		boolean lost = game.starts != null && p.getY() < game.center.getY() - 8;
		Vec3 at = lost ? Vec3.atBottomCenterOf(game.supplySpot(game.arenaLevel())) : p.position();
		bow = new ItemEntity(game.arenaLevel(), at.x, at.y + 0.3, at.z, tool(Items.BOW, "Detective's bow", ChatFormatting.AQUA));
		bow.setNeverPickUp();
		bow.setUnlimitedLifetime();
		bow.setGlowingTag(true);
		bow.setDeltaMovement(Vec3.ZERO);
		game.arenaLevel().addFreshEntity(bow);
	}

	@Override
	void onDown(Contestant c, ServerPlayer p) {
		Entity body = Displays.body(game.arenaLevel(), p.position(), p.getYRot(), p);
		if (body != null) bodies.add(body);
		if (murderers.contains(c.id)) game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1.2f);
		else game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f);
	}

	@Override
	Component deathText(Contestant c) {
		long left = game.contestants.values().stream().filter(o -> o.lives > 0).count();
		if (murderers.contains(c.id)) return Component.literal(c.name + " was " + (murderers.size() == 1 ? "the murderer!" : "a murderer!")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
		if (c.id.equals(guilty)) return Component.literal(c.name + " shot an innocent player and died too").withStyle(ChatFormatting.YELLOW);
		return Component.literal(c.name + " was found dead").withStyle(ChatFormatting.RED).append(Component.literal(c.id.equals(detective) ? "  They were the detective. Pick up their bow!" : "  " + left + " left").withStyle(ChatFormatting.GRAY));
	}

	@Override
	void tick() {
		if (murderers.isEmpty() && detective == null && game.contestants.size() > 1 && game.contestants.values().stream().allMatch(c -> c.camp == null)) return;
		if (game.clock == CALM) game.eachFighter((c, p) -> {
			if (!murderers.contains(c.id)) return;
			put(p, 1, knife());
			game.flash(p, Component.literal("You have your knife. Don't let anyone see it").withStyle(ChatFormatting.RED));
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f);
		});
		gold.removeIf(item -> !item.isAlive());
		if (every(30) && gold.size() < game.fighters().size() * 4) spread();
		if (bow != null && bow.isAlive()) {
			if (every(10)) game.arenaLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, bow.getX(), bow.getY() + 0.5, bow.getZ(), 2, 0.2, 0.3, 0.2, 0);
			for (Contestant c : game.fighters()) {
				ServerPlayer p = game.player(c);
				if (murderers.contains(c.id) || p.distanceToSqr(bow) > 2.5 || count(p, s -> s.is(Items.BOW)) > 0) continue;
				bow.discard();
				bow = null;
				arm(p, "Detective's bow");
				detective = c.id;
				game.flash(p, Component.literal("You have the detective's bow!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
				Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.4f);
				game.broadcast(Component.literal("Someone picked up the detective's bow.").withStyle(ChatFormatting.AQUA));
				break;
			}
		}
		if (every(5)) game.eachFighter((c, p) -> {
			int have = count(p, s -> Goals.marked(s, "gold"));
			int cost = settings().goldForBow;
			// The detective's arrow comes back by itself.
			if (c.id.equals(detective) && count(p, s -> s.is(Items.BOW)) > 0) {
				if (count(p, s -> s.is(Items.ARROW)) > 0) reloads.remove(c.id);
				else if (reloads.computeIfAbsent(c.id, id -> game.clock + RELOADS) <= game.clock) {
					arm(p, "Detective's bow");
					reloads.remove(c.id);
				}
			}
			if (have < cost) return;
			boolean armed = count(p, s -> s.is(Items.BOW)) > 0;
			if (armed && count(p, s -> s.is(Items.ARROW)) > 0) return;
			int take = cost;
			for (int i = 0; i < p.getInventory().getContainerSize() && take > 0; i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (!Goals.marked(stack, "gold")) continue;
				int some = Math.min(take, stack.getCount());
				stack.shrink(some);
				take -= some;
			}
			collected.merge(c.id, cost, Integer::sum);
			arm(p, "Your bow");
			game.flash(p, Component.literal(armed ? "One more arrow" : "You have a bow with 1 arrow. Aim well").withStyle(ChatFormatting.GOLD));
			Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.2f);
		});
		if (every(20)) game.eachFighter((c, p) -> {
			boolean murders = murderers.contains(c.id);
			int have = count(p, s -> Goals.marked(s, "gold"));
			MutableComponent role = Component.literal(murders ? "Murderer" : c.id.equals(detective) ? "Detective" : "Innocent").withStyle(murders ? ChatFormatting.RED : c.id.equals(detective) ? ChatFormatting.AQUA : ChatFormatting.GREEN);
			long left = game.contestants.values().stream().filter(o -> o.camp == Camp.INNOCENTS && o.lives > 0).count();
			String rest = murders ? game.clock < CALM ? "knife in " + (CALM - game.clock + 19) / 20 : left + " to go" : have + " of " + settings().goldForBow + " gold";
			game.steady(p, role.append(Component.literal("  -  " + rest).withStyle(ChatFormatting.GRAY)));
		});
		if (murderers.isEmpty()) return;
		boolean hunting = game.contestants.values().stream().anyMatch(c -> c.camp == Camp.MURDERERS && c.lives > 0);
		boolean living = game.contestants.values().stream().anyMatch(c -> c.camp == Camp.INNOCENTS && c.lives > 0);
		if (!hunting) over(Camp.INNOCENTS);
		else if (!living) over(Camp.MURDERERS);
	}

	/** What a bot in this game has seen someone do. */
	private boolean sees(Brain b, ServerPlayer who) {
		return b.far(who) < 18 && b.me.getLookAngle().dot(who.position().subtract(b.me.position()).normalize()) > 0.2 && b.me.hasLineOfSight(who);
	}

	/**
	 * The murderer waits until someone is alone. Everyone else picks up gold, and only knows who it is once they've
	 * seen the knife. Then they shoot, or run and tell the others.
	 */
	@Override
	boolean bot(Brain b) {
		if (murderers.contains(b.id)) {
			murders(b);
			return true;
		}
		if (b.now % 5 == 0) for (UUID id : murderers) {
			Contestant m = game.contestants.get(id);
			ServerPlayer p = m == null ? null : game.player(m);
			if (p == null || !Game.fighting(m, p) || id.equals(b.mark) || !p.getMainHandItem().is(Items.IRON_SWORD) || !sees(b, p) || b.random.nextInt(4) > b.level) continue;
			b.mark = id;
			if (b.random.nextInt(3) == 0) b.bots.say(b, List.of("It's " + m.name + "!", m.name + " has a knife!", "I saw " + m.name + " do it!").get(b.random.nextInt(3)));
		}
		Contestant known = b.mark == null ? null : game.contestants.get(b.mark);
		ServerPlayer who = known == null ? null : game.player(known);
		if (who != null && Game.fighting(known, who)) {
			boolean armed = b.find(s -> s.is(Items.BOW)) >= 0 && b.find(s -> s.is(Items.ARROW)) >= 0;
			if (armed && b.far(who) < 30 && b.shoot(who)) return true;
			if (b.far(who) < 14) {
				b.run(who.position());
				return true;
			}
		}
		if (bow != null && bow.isAlive() && b.far(bow) < 30) {
			b.go(bow.position(), 0.8);
			return true;
		}
		if (b.now >= b.actAt || b.spot == null) {
			b.actAt = b.now + 60;
			b.until = b.now + 60;
			b.spot = gold.stream().filter(i -> i.isAlive() && b.far(i) < 40).min(java.util.Comparator.comparingDouble(b::far)).map(Entity::position).orElse(null);
		}
		if (b.spot == null) b.wander();
		else if (b.go(b.spot, 0.6)) b.actAt = b.now;
		return true;
	}

	private void murders(Brain b) {
		ServerPlayer victim = null;
		double best = 99;
		if (game.clock > CALM + 60 && b.now >= b.step) for (Contestant o : game.fighters()) {
			ServerPlayer p = game.player(o);
			if (murderers.contains(o.id) || b.far(p) > 40) continue;
			long others = game.fighters().stream().filter(w -> w != o && !murderers.contains(w.id) && game.player(w).distanceTo(p) < 14).count();
			double worth = b.far(p) + others * (3 + b.level * 5);
			if (worth < best) {
				best = worth;
				victim = p;
			}
		}
		int knife = b.find(s -> s.is(Items.IRON_SWORD));
		if (victim == null || knife < 0) {
			b.hold(0);
			b.wander();
			return;
		}
		double far = b.far(victim);
		boolean throwing = b.level > 0 && far > 4 && far < 13 && b.me.hasLineOfSight(victim) && thrown.getOrDefault(b.id, -THROWS) + THROWS < game.clock;
		b.hold(far < 4.5 || throwing ? knife : 0);
		b.go(victim.position(), 1.4);
		if (far > 6 && !throwing) return;
		b.look(Brain.middle(victim));
		if (throwing && b.aims(4)) b.use(knife);
		// Someone is dead: walk away as if nothing happened.
		if (b.hit(victim) || throwing && !victim.isAlive()) b.step = b.now + 100 + b.random.nextInt(120);
	}

	private void over(Camp winner) {
		tellAll();
		game.finish(Optional.of(winner));
	}

	/** Now everyone may know who was who. */
	private void tellAll() {
		String who = String.join(" and ", murderers.stream().map(id -> game.contestants.containsKey(id) ? game.contestants.get(id).name : "?").toList());
		game.broadcast(Component.literal("The murderer" + (murderers.size() == 1 ? " was " : "s were ")).withStyle(ChatFormatting.GRAY).append(Component.literal(who).withStyle(ChatFormatting.RED))
			.append(Component.literal(detectiveName == null ? "." : ", and the detective was " + detectiveName + ".").withStyle(ChatFormatting.GRAY)));
	}

	@Override
	GameType mode() {
		return GameType.ADVENTURE;
	}

	@Override
	boolean decides() {
		return !murderers.isEmpty();
	}

	@Override
	Optional<Object> timeUp() {
		if (!murderers.isEmpty()) tellAll();
		return Optional.of(Camp.INNOCENTS);
	}

	@Override
	Long rank(Contestant c) {
		return murderers.contains(c.id) ? c.kills * 1000L : (c.outAt < 0 ? 1_000_000L : c.outAt) + collected.getOrDefault(c.id, 0);
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		return left + " alive";
	}

	@Override
	String score(Contestant c) {
		if (game.phase() == Phase.FIGHT && murderers.isEmpty()) return "";
		return murderers.contains(c.id) ? "the murderer" : c.name.equals(detectiveName) ? "the detective" : "innocent";
	}

	/** Who did it, for the tests. */
	Set<UUID> murderers() {
		return murderers;
	}

	@Override
	void end() {
		gold.stream().filter(ItemEntity::isAlive).forEach(ItemEntity::discard);
		if (bow != null && bow.isAlive()) bow.discard();
		bodies.forEach(Displays::remove);
	}
}
