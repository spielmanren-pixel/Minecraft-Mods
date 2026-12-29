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
			player.sendSystemMessage(Component.literal(game.phase().running() ? "No twists this round." : "No round is on. The panel's Twists button picks them.").withStyle(ChatFormatting.GRAY));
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
		for (Twist twist : active) {
			game.broadcast(Component.literal((active.size() == 1 ? "This round's twist: " : "Twist: ") + twist.label + ". ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(twist.description).withStyle(ChatFormatting.GRAY)));
		}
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
		stood.clear();
	}

	void prepare(Contestant c, ServerPlayer player) {
		c.grown = 0;
		c.stolenHearts = 0;
		Game.setModifier(player, Attributes.MAX_HEALTH, id(Twist.HEART_STEAL), 0, AttributeModifier.Operation.ADD_VALUE);
		stood.remove(player.getUUID());
		for (Twist twist : active) {
			for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), change.amount(power(twist)), change.operation());
		}
		if (on(Twist.BLACKOUT)) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, MobEffectInstance.INFINITE_DURATION, 0, false, false));
	}

	static void clear(ServerPlayer player) {
		for (Twist twist : Twist.values()) {
			for (Twist.Change change : twist.changes) Game.setModifier(player, change.attribute(), id(twist), 0, change.operation());
		}
		for (var attribute : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE)) Game.setModifier(player, attribute, id(Twist.SNOWBALL), 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.ATTACK_DAMAGE, id(Twist.RAGE), 0, AttributeModifier.Operation.ADD_VALUE);
		Game.setModifier(player, Attributes.MAX_HEALTH, id(Twist.HEART_STEAL), 0, AttributeModifier.Operation.ADD_VALUE);
		player.removeEffect(MobEffects.DARKNESS);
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
		if (!on(Twist.SNOWBALL)) return;
		c.grown++;
		double more = Math.min(4, c.grown * power(Twist.SNOWBALL) / 100.0);
		Game.setModifier(killer, Attributes.SCALE, id(Twist.SNOWBALL), more, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Game.setModifier(killer, Attributes.ATTACK_DAMAGE, id(Twist.SNOWBALL), more, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Someone hurt an enemy. The victim is null when it was the last blow. */
	void onDamage(ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (mirroring || !attacker.isAlive()) return;
		if (on(Twist.VAMPIRE)) attacker.heal(amount * power(Twist.VAMPIRE) / 100);
		if (victim != null && on(Twist.FIRE)) victim.igniteForSeconds(power(Twist.FIRE));
		if (victim != null && on(Twist.FROST)) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, power(Twist.FROST) * 20, 1));
		if (on(Twist.MIRROR) && amount > 0) {
			mirroring = true;
			try {
				attacker.hurtServer(attacker.level(), attacker.damageSources().magic(), amount * power(Twist.MIRROR) / 100);
			} finally {
				mirroring = false;
			}
		}
	}

	// What keeps happening

	private boolean due(Twist twist) {
		return on(twist) && game.clock > 0 && game.clock % (power(twist) * 20) == 0;
	}

	void tick() {
		if (active.isEmpty()) return;
		RandomSource random = game.random();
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
			if (p.getHealth() > 2 || p.getHealth() <= 0 || !stood.add(p.getUUID())) return;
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

	private static Vec3 above(ServerPlayer player, RandomSource random, int spread, int height) {
		return new Vec3(player.getX() + random.nextInt(spread * 2 + 1) - spread, player.getY() + height, player.getZ() + random.nextInt(spread * 2 + 1) - spread);
	}

	/** Hurts whoever it lands on, and is gone after that. */
	private static void dropAnvil(ServerLevel level, BlockPos from) {
		if (!level.getBlockState(from).isAir()) return;
		FallingBlockEntity anvil = FallingBlockEntity.fall(level, from, Blocks.ANVIL.defaultBlockState());
		anvil.setHurtsEntities(1, 20);
		anvil.disableDrop();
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
