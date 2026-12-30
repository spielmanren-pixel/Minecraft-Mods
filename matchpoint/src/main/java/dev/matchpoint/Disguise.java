package dev.matchpoint;

import dev.matchpoint.Contestant.Camp;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hiders look like blocks, and seekers hit whatever looks wrong. */
final class Disguise extends Play {
	/** Standing still this long, a hider lines up with the blocks around them. */
	private static final int SETTLES = 20;
	private static final List<String> NOISES = List.of("entity.cat.ambient", "entity.villager.ambient", "entity.goat.screaming.ambient", "entity.frog.ambient", "entity.donkey.ambient", "entity.parrot.ambient", "entity.llama.ambient", "entity.witch.celebrate", "entity.pillager.celebrate");

	private static final class Prop {
		BlockState as;
		Entity shown;
		Vec3 last = Vec3.ZERO;
		int still;
		BlockPos in;
	}

	private final Map<UUID, Prop> props = new HashMap<>();
	private final Map<UUID, Integer> found = new HashMap<>();
	private final Map<UUID, Integer> dares = new HashMap<>();
	/** When each seeker last hit something, so one click counts once. */
	private final Map<UUID, Integer> hitAt = new HashMap<>();
	private boolean mistake;

	Disguise(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.fallDamage = false;
		s.pointTheWay = false;
		s.tracker = false;
		s.hitInfo = false;
		s.heartbeat = false;
		s.killFeed = false;
		s.trophies = false;
		s.dropLoot = false;
		s.glowDrops = false;
		s.bounty = false;
		s.graceSeconds = 0;
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.borderMinutes = 0;
		s.reveal = Settings.Reveal.NEVER;
		s.respawnSeconds = Math.max(s.respawnSeconds, 3);
		s.showHealth = false;
		s.locatorBar = false;
		s.twists.remove(Twist.TINY);
		s.twists.remove(Twist.GIANT);
	}

	@Override
	String subtitle() {
		return "Look like a block";
	}

	private int head() {
		return settings().hideSeconds * 20;
	}

	@Override
	void start() {
		List<Contestant> order = shuffled();
		int seekers = order.size() < 2 ? 0 : hunters(order.size(), 5);
		game.camps(List.of(Camp.HIDERS, Camp.SEEKERS));
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			ServerPlayer p = game.player(c);
			boolean seeks = i < seekers;
			game.join(c, seeks ? Camp.SEEKERS : Camp.HIDERS);
			dress(c, p);
			if (seeks) {
				Game.freeze(p, true);
				p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, head(), 0, false, false));
			}
			game.titleFor(p, Component.literal(seeks ? "You're seeking" : "Hide!").withStyle(seeks ? ChatFormatting.RED : ChatFormatting.GREEN, ChatFormatting.BOLD),
				Component.literal(seeks ? "Wait until they're hidden" : "Right-click a block to turn into it").withStyle(ChatFormatting.GRAY), 80);
		}
		game.showBoard();
	}

	private void dress(Contestant c, ServerPlayer p) {
		empty(p);
		if (c.camp == Camp.HIDERS) {
			put(p, 0, tool(Items.NAUTILUS_SHELL, "Dare: right-click to make a noise", ChatFormatting.LIGHT_PURPLE));
			Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, SIZE, -0.45, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
			p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MobEffectInstance.INFINITE_DURATION, 0, false, false));
			BlockState below = game.arenaLevel().getBlockState(p.blockPosition().below());
			become(c, p, looksRight(below) ? below : Blocks.OAK_PLANKS.defaultBlockState());
		} else {
			put(p, 0, tool(Items.DIAMOND_SWORD, "Finder", ChatFormatting.RED));
			p.setItemSlot(EquipmentSlot.CHEST, tool(Items.IRON_CHESTPLATE, "Seeker", ChatFormatting.RED));
		}
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		if (c.camp != null) dress(c, p);
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (c.camp == null) game.join(c, Camp.SEEKERS);
		dress(c, p);
	}

	/** Whether a block looks like something when it floats there on its own. */
	private static boolean looksRight(BlockState state) {
		return !state.isAir() && state.getRenderShape() == RenderShape.MODEL && !state.is(Blocks.BARRIER) && !state.is(Blocks.LIGHT);
	}

	private void become(Contestant c, ServerPlayer p, BlockState as) {
		Prop prop = props.computeIfAbsent(c.id, id -> new Prop());
		Displays.remove(prop.shown);
		prop.as = as;
		prop.still = 0;
		prop.in = null;
		prop.shown = Displays.block(game.arenaLevel(), p.position(), as, 1);
		p.level().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
	}

	@Override
	boolean clicks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		if (c.camp != Camp.HIDERS) return false;
		Prop prop = props.get(c.id);
		if (!looksRight(state) || prop != null && prop.as == state) return true;
		become(c, p, state);
		game.flash(p, Component.literal("You look like ").withStyle(ChatFormatting.GREEN).append(state.getBlock().getName().copy().withStyle(ChatFormatting.WHITE)));
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f);
		return true;
	}

	/** A noise everyone near hears. Daring, and worth points. */
	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (c.camp != Camp.HIDERS || !held.is(Items.NAUTILUS_SHELL)) return false;
		if (p.getCooldowns().isOnCooldown(held)) return true;
		p.getCooldowns().addCooldown(held, 160);
		int now = dares.merge(c.id, 1, Integer::sum);
		noise(p);
		game.flash(p, Component.literal("Dare " + now + ". Dares count at the end").withStyle(ChatFormatting.LIGHT_PURPLE));
		return true;
	}

	private void noise(ServerPlayer p) {
		noise(p.position(), NOISES.get(game.random().nextInt(NOISES.size())), 1.4f, 0.9f + game.random().nextFloat() * 0.4f);
		p.level().sendParticles(ParticleTypes.NOTE, p.getX(), p.getY() + 1.3, p.getZ(), 1, 0.2, 0.1, 0.2, 0);
	}

	/** The block a hider is, as everyone sees it. */
	private AABB box(Prop prop, ServerPlayer p) {
		Vec3 at = prop.in != null ? Vec3.atBottomCenterOf(prop.in) : p.position();
		return new AABB(at.x - 0.5, at.y, at.z - 0.5, at.x + 0.5, at.y + 1, at.z + 0.5);
	}

	/** The hider a seeker is pointing at, close enough and not behind a wall. */
	private Contestant aimedAt(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), to = eye.add(p.getLookAngle().scale(4.3));
		HitResult block = p.pick(4.3, 1, false);
		double wall = block.getType() == HitResult.Type.MISS ? 4.3 : block.getLocation().distanceTo(eye);
		Contestant best = null;
		double near = Math.min(4.3, wall + 0.6);
		for (Map.Entry<UUID, Prop> e : props.entrySet()) {
			Contestant c = game.contestants.get(e.getKey());
			ServerPlayer o = c == null ? null : game.player(c);
			if (o == null || c.camp != Camp.HIDERS || !Game.fighting(c, o) || o.level() != p.level()) continue;
			AABB box = box(e.getValue(), o);
			double at = box.contains(eye) ? 0 : box.clip(eye, to).map(v -> v.distanceTo(eye)).orElse(99.0);
			if (at >= near) continue;
			near = at;
			best = c;
		}
		return best;
	}

	private boolean strike(Contestant c, ServerPlayer p) {
		if (c.camp != Camp.SEEKERS || game.clock < head() || game.clock - hitAt.getOrDefault(c.id, -100) < 8) return false;
		Contestant at = aimedAt(p);
		if (at == null) return false;
		ServerPlayer o = game.player(at);
		Play.exposed(o);
		o.hurtServer(o.level(), p.damageSources().playerAttack(p), 8);
		return true;
	}

	@Override
	void swings(Contestant c, ServerPlayer p) {
		strike(c, p);
	}

	/** Hitting a real block hurts a little, so nobody just hits everything. */
	@Override
	void knocks(Contestant c, ServerPlayer p, BlockPos pos) {
		if (c.camp != Camp.SEEKERS || game.clock < head() || game.clock - hitAt.getOrDefault(c.id, -100) < 8 || strike(c, p)) return;
		hitAt.put(c.id, game.clock);
		if (p.getHealth() <= 2) return;
		mistake = true;
		try {
			p.hurtServer(p.level(), p.damageSources().generic(), 1);
		} finally {
			mistake = false;
		}
		game.flash(p, Component.literal("Just a block").withStyle(ChatFormatting.GRAY));
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		if (by == null) return mistake;
		if (c == null || by.camp != Camp.SEEKERS || c.camp != Camp.HIDERS || game.clock < head()) return false;
		hitAt.put(by.id, game.clock);
		return true;
	}

	/** A hit makes the block jump, so whoever did it knows. */
	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		Prop prop = props.get(c.id);
		if (prop != null) {
			prop.still = 0;
			prop.in = null;
		}
		victim.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1, false, false));
		game.flash(attacker, Component.literal("Found one! Get them").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		game.flash(victim, Component.literal("They found you. Run!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
	}

	private void undress(UUID id, ServerPlayer p) {
		Prop prop = props.remove(id);
		if (prop != null) Displays.remove(prop.shown);
		if (p == null) return;
		Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, SIZE, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
		p.removeEffect(MobEffects.INVISIBILITY);
	}

	@Override
	void beforeDeath(Contestant c, ServerPlayer p) {
		undress(c.id, p);
	}

	@Override
	void onDown(Contestant c, ServerPlayer p) {
		if (c.camp != Camp.HIDERS) return;
		found.put(c.id, game.clock);
		game.join(c, Camp.SEEKERS);
	}

	/** Whoever is found starts seeking. */
	@Override
	Boolean comesBack(Contestant c) {
		return true;
	}

	@Override
	Component deathText(Contestant c) {
		if (found.getOrDefault(c.id, -1) != game.clock) return Component.empty();
		long left = game.contestants.values().stream().filter(o -> o.camp == Camp.HIDERS && o.lives > 0).count();
		return Component.literal(c.name + " was found").withStyle(ChatFormatting.RED).append(Component.literal(left == 0 ? "" : left == 1 ? "  one still hidden" : "  " + left + " still hidden").withStyle(ChatFormatting.GRAY));
	}

	@Override
	void tick() {
		game.eachFighter((c, p) -> {
			Prop prop = props.get(c.id);
			if (prop == null || c.camp != Camp.HIDERS) return;
			Vec3 now = p.position();
			if (now.distanceToSqr(prop.last) > 0.0009) {
				if (prop.in != null) game.flash(p, Component.literal("You're moving").withStyle(ChatFormatting.YELLOW));
				prop.still = 0;
				prop.in = null;
			} else if (++prop.still == SETTLES && p.onGround() && game.arenaLevel().getBlockState(p.blockPosition()).getCollisionShape(game.arenaLevel(), p.blockPosition()).isEmpty()) {
				prop.in = p.blockPosition();
				game.flash(p, Component.literal("You blend in. Don't move").withStyle(ChatFormatting.GREEN));
			}
			prop.last = now;
			if (prop.shown == null || prop.shown.isRemoved()) {
				if (every(20)) become(c, p, prop.as);
				return;
			}
			Vec3 at = prop.in != null ? Vec3.atBottomCenterOf(prop.in) : now;
			if (prop.shown.position().distanceToSqr(at) > 0.0001) prop.shown.setPos(at.x, at.y, at.z);
		});
		int head = head();
		if (game.clock < head) {
			if (every(10)) game.eachFighter((c, p) -> {
				int left = (head - game.clock + 19) / 20;
				game.steady(p, c.camp == Camp.SEEKERS ? Component.literal("They're hiding. You start in " + left).withStyle(ChatFormatting.YELLOW) : Component.literal("Right-click a block to turn into it. " + left + "s left to hide").withStyle(ChatFormatting.GREEN));
			});
			return;
		}
		if (game.clock == head) {
			game.eachFighter((c, p) -> {
				if (c.camp != Camp.SEEKERS) return;
				Game.freeze(p, false);
				p.removeEffect(MobEffects.BLINDNESS);
			});
			game.headsUp("The seekers are coming!");
		}
		List<Contestant> hiders = game.contestants.values().stream().filter(c -> c.camp == Camp.HIDERS && c.lives > 0).toList();
		int limit = settings().fightMinutes * 1200;
		boolean late = limit > 0 && limit - game.clock <= 1200;
		// Now and then everyone who's hidden can't help making a noise. More often near the end.
		int gap = late ? 200 : 600;
		if ((game.clock - head) % gap == gap - 1) for (Contestant c : hiders) if (game.player(c) != null) noise(game.player(c));
		if (every(20)) game.eachFighter((c, p) -> {
			boolean seeks = c.camp == Camp.SEEKERS;
			ServerPlayer nearest = game.fighters().stream().filter(o -> o != c && (o.camp == Camp.HIDERS) == seeks).map(game::player).filter(o -> o.level() == p.level()).min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
			if (seeks) {
				String warm = !late || nearest == null ? "" : "  -  " + warmth(nearest.distanceTo(p));
				game.steady(p, Component.literal(hiders.size() + (hiders.size() == 1 ? " hider" : " hiders") + " left" + warm).withStyle(ChatFormatting.RED));
			} else {
				Prop prop = props.get(c.id);
				game.steady(p, Component.literal("You're ").withStyle(ChatFormatting.GRAY).append(prop == null ? Component.empty() : prop.as.getBlock().getName().copy().withStyle(ChatFormatting.GREEN))
					.append(Component.literal(nearest == null ? "" : "  -  seeker " + Math.round(nearest.distanceTo(p)) + " blocks away").withStyle(nearest != null && nearest.distanceTo(p) < 8 ? ChatFormatting.RED : ChatFormatting.GRAY)));
			}
		});
		if (game.contestants.values().stream().noneMatch(c -> c.camp == Camp.SEEKERS)) return;
		if (hiders.isEmpty()) game.finish(Optional.of(Camp.SEEKERS));
	}

	private static String warmth(double distance) {
		return distance < 5 ? "burning hot" : distance < 10 ? "hot" : distance < 20 ? "warm" : distance < 35 ? "cold" : "ice cold";
	}

	@Override
	GameType mode() {
		return GameType.ADVENTURE;
	}

	@Override
	boolean decides() {
		return game.contestants.values().stream().anyMatch(c -> c.camp == Camp.SEEKERS);
	}

	@Override
	Optional<Object> timeUp() {
		return Optional.of(Camp.HIDERS);
	}

	@Override
	Long rank(Contestant c) {
		return c.camp == Camp.HIDERS ? 1_000_000_000L + dares.getOrDefault(c.id, 0) : (long) found.getOrDefault(c.id, 0) + c.kills * 400L + dares.getOrDefault(c.id, 0) * 50L;
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.camp == Camp.HIDERS && c.lives > 0).count();
		return left + (left == 1 ? " hider left" : " hiders left");
	}

	@Override
	String score(Contestant c) {
		int dared = dares.getOrDefault(c.id, 0);
		String how = c.camp == Camp.HIDERS ? "never found" : found.containsKey(c.id) ? "found after " + Game.clockText(found.get(c.id)) : "seeker";
		return how + (dared > 0 ? ", " + dared + (dared == 1 ? " dare" : " dares") : "");
	}

	/**
	 * Hiders pick a place and a block that's already there, and only move when they're found. Seekers walk around, and
	 * notice someone who moves sooner than someone who doesn't.
	 */
	@Override
	boolean bot(Brain b) {
		if (b.c.camp == Camp.HIDERS) hides(b);
		else if (b.c.camp == Camp.SEEKERS && game.clock >= head()) seeks(b);
		return true;
	}

	private void hides(Brain b) {
		ServerPlayer seeker = game.fighters().stream().filter(o -> o.camp == Camp.SEEKERS).map(game::player).min(Comparator.comparingDouble(b::far)).orElse(null);
		if (b.me.hurtTime > 0 && seeker != null) {
			b.step = 5;
			b.actAt = b.now + 100;
		}
		if (b.step == 5) {
			// Found: run, and hide again somewhere else.
			if (seeker != null) b.run(seeker.position());
			if (b.now < b.actAt) return;
			b.step = 0;
			b.block = null;
		}
		if (b.step == 0) {
			if (b.block == null) {
				b.block = game.supplySpot(game.arenaLevel());
				b.actAt = b.now + 240;
			}
			if (b.go(Vec3.atBottomCenterOf(b.block), 0.5) || b.now > b.actAt) {
				b.step = 1;
				b.actAt = b.now + 5 + b.random.nextInt(15);
			}
			return;
		}
		if (b.step == 1) {
			if (b.now < b.actAt) return;
			List<BlockPos> around = new java.util.ArrayList<>();
			for (BlockPos pos : BlockPos.betweenClosed(b.me.blockPosition().offset(-3, -1, -3), b.me.blockPosition().offset(3, 2, 3))) if (looksRight(game.arenaLevel().getBlockState(pos))) around.add(pos.immutable());
			// Something that stands on the ground is less odd than a piece of the ground.
			List<BlockPos> better = around.stream().filter(p -> p.getY() >= b.me.getBlockY()).toList();
			List<BlockPos> from = b.level > 0 && !better.isEmpty() ? better : around;
			if (!from.isEmpty()) b.press(from.get(b.random.nextInt(from.size())), net.minecraft.core.Direction.UP);
			b.step = 2;
			b.actAt = b.now + 300 + b.random.nextInt(600);
			return;
		}
		if (b.now < b.actAt) return;
		b.actAt = b.now + 400 + b.random.nextInt(900);
		if (seeker == null || b.far(seeker) > 9) b.use(0);
	}

	private void seeks(Brain b) {
		if (b.now % 20 == b.name.length()) {
			Contestant had = b.mark == null ? null : game.contestants.get(b.mark);
			if (had == null || had.camp != Camp.HIDERS || !had.in()) b.mark = null;
			for (Map.Entry<UUID, Prop> e : props.entrySet()) {
				Contestant c = game.contestants.get(e.getKey());
				ServerPlayer p = c == null ? null : game.player(c);
				if (b.mark != null || p == null || c.camp != Camp.HIDERS || !Game.fighting(c, p) || b.far(p) > 16 || !b.me.hasLineOfSight(p)) continue;
				boolean moves = e.getValue().still < 20;
				int chance = moves ? 35 + b.level * 15 : b.far(p) < 8 ? new int[] {3, 7, 12, 20}[b.level] : 0;
				if (b.random.nextInt(100) < chance) b.mark = e.getKey();
			}
		}
		Contestant c = b.mark == null ? null : game.contestants.get(b.mark);
		ServerPlayer p = c == null ? null : game.player(c);
		Prop prop = c == null ? null : props.get(c.id);
		if (p == null || prop == null) {
			b.wander();
			return;
		}
		Vec3 at = box(prop, p).getCenter();
		b.go(at.add(0, -0.5, 0), 1.6);
		if (b.far(p) > 5) return;
		b.look(at);
		if (b.now < b.actAt || !b.aims(12)) return;
		b.actAt = b.now + 10 + (3 - b.level) * 4;
		b.swing();
	}

	/** What someone looks like, for the tests. */
	BlockState disguise(UUID id) {
		return props.containsKey(id) ? props.get(id).as : null;
	}

	@Override
	void end() {
		for (UUID id : List.copyOf(props.keySet())) undress(id, game.contestants.containsKey(id) ? game.player(game.contestants.get(id)) : null);
		game.eachContestant((c, p) -> {
			Game.freeze(p, false);
			p.removeEffect(MobEffects.BLINDNESS);
		});
	}
}
