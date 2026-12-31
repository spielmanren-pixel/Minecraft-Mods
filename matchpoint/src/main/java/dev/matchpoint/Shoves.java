package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Hits that don't hurt, but send you flying. Only the fall counts. */
abstract class Shoves extends Play {
	Shoves(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.fallDamage = false;
		s.borderMinutes = 0;
		s.supplyMinutes = 0;
		s.pointTheWay = false;
		s.hitInfo = false;
	}

	/** Players push, the edge kills, and nothing else does anything. */
	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return by != null && c != null && by.against(c) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		victim.setHealth(victim.getMaxHealth());
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		return left + (left == 1 ? " player left" : " players left");
	}

	/** Somewhere solid close to the middle, for whoever comes back. */
	Vec3 middle(int reach) {
		ServerLevel level = game.arenaLevel();
		for (int i = 0; i < 30; i++) {
			BlockPos at = game.center.offset(game.random().nextInt(reach * 2 + 1) - reach, 0, game.random().nextInt(reach * 2 + 1) - reach);
			if (level.getBlockState(at.below()).isSolidRender() && level.getBlockState(at).isAir()) return Vec3.atBottomCenterOf(at);
		}
		return Vec3.atBottomCenterOf(game.center);
	}

	/** A ring in the sky that keeps shrinking. */
	static final class Sumo extends Shoves {
		private int reach;
		/** When the marked edge goes, or 0. */
		private int goesAt;

		Sumo(Game game) {
			super(game);
		}

		@Override
		int radius(int players) {
			return Math.min(16, 7 + players);
		}

		@Override
		String subtitle() {
			return "Push everyone off";
		}

		@Override
		void start() {
			reach = reach();
			goesAt = 0;
		}

		@Override
		void equip(Contestant c, ServerPlayer p) {
			empty(p);
			put(p, 0, enchanted(p, tool(Items.STICK, "Shove", ChatFormatting.GOLD), Enchantments.KNOCKBACK, 1));
		}

		@Override
		Vec3 backAt(Contestant c) {
			return middle(Math.max(1, reach - 3));
		}

		/** The rocks around it and what's left of its edge don't count as the ring. */
		@Override
		boolean fallen(Contestant c, ServerPlayer p) {
			return p.onGround() && (p.getY() < game.center.getY() - 0.7 || Math.hypot(p.getX() - game.center.getX() - 0.5, p.getZ() - game.center.getZ() - 0.5) > reach + 1.6);
		}

		/** Stays off the edge, and pushes whoever is closer to it. */
		@Override
		boolean bot(Brain b) {
			Vec3 middle = Vec3.atBottomCenterOf(game.center);
			var foe = b.foe();
			double out = Math.hypot(b.me.getX() - middle.x, b.me.getZ() - middle.z), safe = reach - (goesAt > 0 ? 2.2 : 1.6) - b.level * 0.3;
			if (foe == null) {
				b.roam(middle, Math.max(1, reach - 3));
				return true;
			}
			if (out < safe) {
				b.fight(foe);
				return true;
			}
			b.move(middle.subtract(b.me.position()), true);
			b.look(Brain.middle(foe));
			b.wield();
			b.hit(foe);
			return true;
		}

		private List<BlockPos> edge() {
			List<BlockPos> edge = new ArrayList<>();
			for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > reach - 1 && d <= reach + 0.5) edge.add(game.center.offset(dx, -1, dz));
			}
			return edge;
		}

		@Override
		void tick() {
			if (goesAt > 0) {
				if (game.clock < goesAt) return;
				goesAt = 0;
				ServerLevel level = game.arenaLevel();
				for (BlockPos pos : edge()) for (int y = 0; y >= -14; y--) if (!level.getBlockState(pos.above(y)).isAir()) set(pos.above(y), Blocks.AIR);
				reach--;
				return;
			}
			// The first edge goes after 20 seconds, then one every 8. A little island stays.
			if (reach <= 2 || game.clock < 400 || (game.clock - 400) % 160 != 0) return;
			for (BlockPos pos : edge()) if (!game.arenaLevel().getBlockState(pos).isAir()) set(pos, block("red_concrete"));
			goesAt = game.clock + 50;
			game.headsUp("The ring shrinks. Move in!");
		}
	}

	/** Every hit throws you further than the one before. */
	static final class Smash extends Shoves {
		private record Power(String name, Item item, String about) {
		}

		private static final List<Power> POWERS = List.of(new Power("Cool down", Items.GOLDEN_APPLE, "Right-click: 60% less"), new Power("Home run", Items.BLAZE_ROD, "Hit someone once"),
			new Power("Rocket", Items.FIREWORK_ROCKET, "Right-click to shoot up"), new Power("Big hug", Items.SLIME_BALL, "Right-click: everyone near you flies off"));

		private final Map<UUID, Integer> percent = new HashMap<>(), caught = new HashMap<>();
		private final List<ItemEntity> powers = new ArrayList<>();

		Smash(Game game) {
			super(game);
		}

		@Override
		void settle(Settings s) {
			super.settle(s);
			// Getting back to the edge is half the fun.
			s.twists.add(Twist.DOUBLE_JUMP);
			if (s.lives == 1) s.lives = 3;
		}

		@Override
		int radius(int players) {
			return Math.min(30, 16 + players);
		}

		@Override
		String subtitle() {
			return "Knock them off. Double jump to get back";
		}

		@Override
		void equip(Contestant c, ServerPlayer p) {
			percent.put(c.id, 0);
			empty(p);
			put(p, 0, tool(Items.WOODEN_SWORD, "Bat", ChatFormatting.GOLD));
		}

		@Override
		Vec3 backAt(Contestant c) {
			return middle(5).add(0, 7, 0);
		}

		@Override
		void joined(Contestant c, ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 50, 0, false, false));
		}

		/** Whoever lands on something below the edge has three seconds to get back up. */
		@Override
		boolean fallen(Contestant c, ServerPlayer p) {
			if (p.getY() > game.center.getY() - 1.2 && Math.hypot(p.getX() - game.center.getX(), p.getZ() - game.center.getZ()) < reach() + 4) {
				caught.remove(c.id);
				return false;
			}
			if (!p.onGround() && !caught.containsKey(c.id)) return false;
			int since = caught.computeIfAbsent(c.id, id -> {
				game.flash(p, Component.literal("Get back up!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
				return game.clock;
			});
			if (game.clock - since < 60) return false;
			caught.remove(c.id);
			return true;
		}

		int percent(UUID id) {
			return percent.getOrDefault(id, 0);
		}

		@Override
		void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
			super.onHurt(by, c, attacker, victim, amount);
			ItemStack held = attacker.getMainHandItem();
			boolean homeRun = held.is(Items.BLAZE_ROD) && Goals.marked(held, "tool");
			int now = percent.merge(c.id, Math.round(4 + amount * 3) + (homeRun ? 25 : 0), Integer::sum);
			double strength = (0.3 + now * 0.011) * (homeRun ? 1.8 : 1);
			Vec3 way = away(attacker.position(), victim.position());
			push(victim, way.x * strength, Math.min(1.3, 0.3 + now * 0.005), way.z * strength);
			if (homeRun) {
				held.shrink(1);
				game.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.4f);
				game.flash(attacker, Component.literal("Home run!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			}
			if (now >= 100) victim.level().sendParticles(ParticleTypes.CLOUD, victim.getX(), victim.getY() + 1, victim.getZ(), 10, 0.2, 0.4, 0.2, 0.08);
			game.flash(attacker, Component.literal(c.name + "  ").withStyle(ChatFormatting.WHITE).append(shown(now)));
			tell(c, victim);
		}

		private static Component shown(int percent) {
			return Component.literal(percent + "%").withStyle(percent < 40 ? ChatFormatting.WHITE : percent < 80 ? ChatFormatting.YELLOW : percent < 120 ? ChatFormatting.GOLD : ChatFormatting.RED, ChatFormatting.BOLD);
		}

		private void tell(Contestant c, ServerPlayer p) {
			game.steady(p, Component.empty().append(shown(percent(c.id))).append(Component.literal(", " + c.lives + (c.lives == 1 ? " life" : " lives")).withStyle(ChatFormatting.GRAY)));
		}

		@Override
		void tick() {
			if (every(20)) {
				game.eachFighter(this::tell);
				game.showBoard();
			}
			// Something to fight over, twice as often with a full stage.
			int gap = game.fighters().size() > 4 ? 160 : 260;
			if (game.clock % gap == gap - 1) {
				powers.removeIf(item -> !item.isAlive());
				if (powers.size() >= 4) return;
				Power power = POWERS.get(game.random().nextInt(POWERS.size()));
				ItemStack stack = tool(power.item(), power.name(), ChatFormatting.LIGHT_PURPLE);
				stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(Component.literal(power.about()).withStyle(ChatFormatting.GRAY))));
				Vec3 at = middle(7).add(0, 1, 0);
				ItemEntity item = new ItemEntity(game.arenaLevel(), at.x, at.y, at.z, stack);
				item.setGlowingTag(true);
				item.setNoGravity(true);
				item.setDeltaMovement(Vec3.ZERO);
				game.arenaLevel().addFreshEntity(item);
				powers.add(item);
			}
		}

		/** Gets the powers lying around, uses them when it counts, and stays away from the edge the easier it flies. */
		@Override
		boolean bot(Brain b) {
			Vec3 middle = Vec3.atBottomCenterOf(game.center);
			var foe = b.foe();
			double far = foe == null ? 99 : b.far(foe), out = Math.hypot(b.me.getX() - middle.x, b.me.getZ() - middle.z);
			if (percent(b.id) > 70 && b.find(s -> s.is(Items.GOLDEN_APPLE)) >= 0) b.use(b.find(s -> s.is(Items.GOLDEN_APPLE)));
			if (far < 4 && b.level > 0 && b.find(s -> s.is(Items.SLIME_BALL)) >= 0) b.use(b.find(s -> s.is(Items.SLIME_BALL)));
			ItemEntity near = powers.stream().filter(i -> i.isAlive() && b.far(i) < 12).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
			if (near != null && far > 3.5) {
				b.go(near.position().add(0, -1, 0), 0.3);
				return true;
			}
			if (out > reach() - 4 && b.me.onGround() && (percent(b.id) > 50 || far > 5)) {
				b.move(middle.subtract(b.me.position()), true);
				b.swat();
				return true;
			}
			if (foe == null) {
				b.roam(middle, 8);
				return true;
			}
			b.arms = s -> s.is(Items.BLAZE_ROD);
			b.fight(foe);
			return true;
		}

		@Override
		boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
			if (!Goals.marked(held, "tool")) return false;
			if (held.is(Items.GOLDEN_APPLE)) {
				percent.put(c.id, Math.max(0, percent(c.id) - 60));
				Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.5f);
			} else if (held.is(Items.FIREWORK_ROCKET)) {
				game.lift(p, 1.5);
				Game.soundFor(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1);
			} else if (held.is(Items.SLIME_BALL)) {
				p.level().sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY() + 1, p.getZ(), 1, 0, 0, 0, 0);
				game.eachFighter((o, other) -> {
					if (!o.against(c) || other.distanceTo(p) > 5) return;
					Vec3 way = away(p.position(), other.position());
					double strength = 0.7 + percent(o.id) * 0.008;
					game.blame(other, p);
					push(other, way.x * strength, 0.6, way.z * strength);
				});
			} else return false;
			held.shrink(1);
			tell(c, p);
			return true;
		}

		@Override
		String mark(Contestant c) {
			return percent(c.id) + "%";
		}

		@Override
		void end() {
			powers.stream().filter(ItemEntity::isAlive).forEach(ItemEntity::discard);
		}
	}
}
