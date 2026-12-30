package dev.matchpoint;

import dev.matchpoint.Contestant.Camp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Tag, but whoever is tagged stands still until a friend comes. */
final class Freeze extends Play {
	private static final int THAWS = 40, HEAD_START = 200;

	private static final class Ice {
		final Vec3 at;
		int thawed;

		Ice(Vec3 at) {
			this.at = at;
		}
	}

	private final Map<UUID, Ice> frozen = new HashMap<>();
	private final Map<UUID, Integer> saved = new HashMap<>();

	Freeze(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.fallDamage = false;
		s.pointTheWay = false;
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.killFeed = false;
	}

	@Override
	String subtitle() {
		return "Run and freeze";
	}

	@Override
	void start() {
		List<Contestant> order = shuffled();
		int taggers = order.size() < 2 ? 0 : hunters(order.size(), 4);
		game.camps(List.of(Camp.RUNNERS, Camp.TAGGERS));
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			game.join(c, i < taggers ? Camp.TAGGERS : Camp.RUNNERS);
			dress(c, game.player(c));
			tell(c);
		}
		game.showBoard();
	}

	private void tell(Contestant c) {
		ServerPlayer p = game.player(c);
		boolean tags = c.camp == Camp.TAGGERS;
		game.titleFor(p, Component.literal(tags ? "You're a tagger" : "Run!").withStyle(tags ? ChatFormatting.RED : ChatFormatting.GREEN, ChatFormatting.BOLD),
			Component.literal(tags ? "Hit runners to freeze them" : "Stand next to frozen friends to free them").withStyle(ChatFormatting.GRAY), 60);
	}

	private void dress(Contestant c, ServerPlayer p) {
		empty(p);
		if (c.camp != Camp.TAGGERS) return;
		put(p, 0, tool(Items.BLAZE_ROD, "Tag!", ChatFormatting.RED));
		p.setItemSlot(EquipmentSlot.HEAD, tool(Items.LEATHER_HELMET, "Tagger", ChatFormatting.RED));
		p.addEffect(new MobEffectInstance(MobEffects.SPEED, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		if (c.camp != null) dress(c, p);
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (c.camp == null) game.join(c, Camp.RUNNERS);
		dress(c, p);
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		if (by != null && c != null && by.camp == Camp.TAGGERS && c.camp == Camp.RUNNERS && game.clock >= HEAD_START) freeze(c, victim, by);
		return false;
	}

	private void freeze(Contestant c, ServerPlayer p, Contestant by) {
		if (frozen.containsKey(c.id)) return;
		frozen.put(c.id, new Ice(p.position()));
		by.kills++;
		Game.freeze(p, true);
		p.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
		p.level().sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.05);
		game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f);
		long left = game.contestants.values().stream().filter(o -> o.camp == Camp.RUNNERS && !frozen.containsKey(o.id) && o.lives > 0).count();
		game.broadcast(Component.literal(by.name).withStyle(ChatFormatting.RED).append(Component.literal(" froze ").withStyle(ChatFormatting.GRAY)).append(Component.literal(c.name).withStyle(ChatFormatting.AQUA))
			.append(Component.literal(left > 0 ? "  " + left + " still running" : "").withStyle(ChatFormatting.GRAY)));
		game.titleFor(p, Component.literal("Frozen!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal("A friend can free you").withStyle(ChatFormatting.GRAY), 40);
		game.showBoard();
	}

	private void thaw(Contestant c, ServerPlayer p, Contestant by) {
		frozen.remove(c.id);
		Game.freeze(p, false);
		p.setTicksFrozen(0);
		p.removeEffect(MobEffects.GLOWING);
		c.safeUntil = game.clock + 40;
		if (by != null) {
			saved.merge(by.id, 1, Integer::sum);
			game.broadcast(Component.literal(by.name + " freed " + c.name).withStyle(ChatFormatting.GREEN));
		}
		game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f);
		game.showBoard();
	}

	@Override
	void tick() {
		// Taggers count to ten first.
		if (game.clock < HEAD_START) {
			game.eachFighter((c, p) -> {
				if (c.camp != Camp.TAGGERS) return;
				if (game.clock == 1) Game.freeze(p, true);
				if (every(10)) game.steady(p, Component.literal("They're running. You start in " + (HEAD_START - game.clock + 19) / 20).withStyle(ChatFormatting.YELLOW));
			});
			return;
		}
		if (game.clock == HEAD_START) {
			game.eachFighter((c, p) -> {
				if (c.camp == Camp.TAGGERS) Game.freeze(p, false);
			});
			game.headsUp("The taggers are coming!");
		}
		for (UUID id : List.copyOf(frozen.keySet())) {
			Contestant c = game.contestants.get(id);
			ServerPlayer p = c == null ? null : game.player(c);
			if (p == null || c.lives <= 0) {
				if (c == null || c.lives <= 0) frozen.remove(id);
				continue;
			}
			Ice ice = frozen.get(id);
			p.setTicksFrozen(Math.max(p.getTicksFrozen(), 130));
			if (p.position().distanceToSqr(ice.at) > 0.1) game.moveTo(p, ice.at, p.getYRot());
			if (!every(5)) continue;
			Contestant friend = game.fighters().stream().filter(o -> o != c && o.camp == Camp.RUNNERS && !frozen.containsKey(o.id) && game.player(o).distanceTo(p) < 2.5).findFirst().orElse(null);
			ice.thawed = friend == null ? Math.max(0, ice.thawed - 2) : ice.thawed + 5;
			if (friend != null) {
				Component text = Component.literal("Getting free " + c.name + ": " + Math.min(99, ice.thawed * 100 / THAWS) + "%").withStyle(ChatFormatting.AQUA);
				game.flash(p, text);
				game.flash(game.player(friend), text);
				p.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 4, 0.4, 0.6, 0.4, 0);
			} else p.level().sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1, p.getZ(), 3, 0.3, 0.6, 0.3, 0.01);
			if (ice.thawed >= THAWS) thaw(c, p, friend);
		}
		if (every(20)) game.eachFighter((c, p) -> {
			if (c.camp == Camp.TAGGERS) {
				ServerPlayer nearest = nearest(p, o -> o.camp == Camp.RUNNERS && !frozen.containsKey(o.id));
				if (nearest != null) game.steady(p, Component.literal("Nearest runner: " + Math.round(nearest.distanceTo(p)) + " blocks " + Game.direction(p.position(), nearest.position())).withStyle(ChatFormatting.RED));
			} else if (!frozen.containsKey(c.id)) {
				ServerPlayer help = nearest(p, o -> frozen.containsKey(o.id));
				game.steady(p, help == null ? Component.literal("Nobody is frozen. Keep running").withStyle(ChatFormatting.GREEN)
					: Component.literal(help.getPlainTextName() + " is frozen: " + Math.round(help.distanceTo(p)) + " blocks " + Game.direction(p.position(), help.position())).withStyle(ChatFormatting.AQUA));
			} else game.steady(p, Component.literal("You're frozen. Wait for a friend").withStyle(ChatFormatting.AQUA));
		});
		if (game.contestants.values().stream().noneMatch(c -> c.camp == Camp.TAGGERS)) return;
		boolean running = game.contestants.values().stream().anyMatch(c -> c.camp == Camp.RUNNERS && c.lives > 0 && !frozen.containsKey(c.id));
		boolean tagging = game.contestants.values().stream().anyMatch(c -> c.camp == Camp.TAGGERS && c.lives > 0);
		if (!running) game.finish(Optional.of(Camp.TAGGERS));
		else if (!tagging) game.finish(Optional.of(Camp.RUNNERS));
	}

	private ServerPlayer nearest(ServerPlayer from, java.util.function.Predicate<Contestant> who) {
		return game.fighters().stream().filter(who).map(game::player).filter(o -> o != from && o.level() == from.level()).min(java.util.Comparator.comparingDouble(from::distanceToSqr)).orElse(null);
	}

	/** Taggers go for whoever is nearest. Runners run, and free their friends while nobody is looking. */
	@Override
	boolean bot(Brain b) {
		if (frozen.containsKey(b.id)) return true;
		if (b.c.camp == Camp.TAGGERS) {
			ServerPlayer who = game.clock < HEAD_START ? null : nearest(b.me, o -> o.camp == Camp.RUNNERS && !frozen.containsKey(o.id) && game.clock >= o.safeUntil);
			if (who != null) b.fight(who);
			return true;
		}
		ServerPlayer tagger = nearest(b.me, o -> o.camp == Camp.TAGGERS), help = nearest(b.me, o -> frozen.containsKey(o.id));
		double danger = tagger == null ? 99 : b.far(tagger);
		if (danger < 6 + b.level * 2) {
			b.run(tagger.position());
			return true;
		}
		if (help != null && (tagger == null || tagger.distanceTo(help) > 7 || b.level == 0)) {
			b.go(help.position(), 1.4);
			return true;
		}
		if (danger < 18) b.run(tagger.position());
		else b.wander();
		return true;
	}

	boolean isFrozen(UUID id) {
		return frozen.containsKey(id);
	}

	@Override
	void beforeDeath(Contestant c, ServerPlayer p) {
		if (frozen.containsKey(c.id)) thaw(c, p, null);
	}

	@Override
	boolean decides() {
		return game.contestants.values().stream().anyMatch(c -> c.camp == Camp.TAGGERS);
	}

	@Override
	Optional<Object> timeUp() {
		return Optional.of(Camp.RUNNERS);
	}

	@Override
	Long rank(Contestant c) {
		return (long) c.kills * 10 + saved.getOrDefault(c.id, 0) * 10 + (c.camp == Camp.RUNNERS && !frozen.containsKey(c.id) ? 1 : 0);
	}

	@Override
	String barText() {
		long all = game.contestants.values().stream().filter(c -> c.camp == Camp.RUNNERS && c.lives > 0).count();
		return frozen.size() + " of " + all + " frozen";
	}

	@Override
	String score(Contestant c) {
		return c.camp == Camp.TAGGERS ? c.kills + " frozen" : saved.getOrDefault(c.id, 0) + " freed";
	}

	@Override
	String mark(Contestant c) {
		return frozen.containsKey(c.id) ? "\u2744" : "";
	}

	@Override
	void end() {
		game.eachContestant((c, p) -> {
			Game.freeze(p, false);
			p.setTicksFrozen(0);
			p.removeEffect(MobEffects.SPEED);
			p.removeEffect(MobEffects.GLOWING);
		});
		frozen.clear();
	}
}
