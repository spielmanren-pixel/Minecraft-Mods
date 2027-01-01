package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Blocks with a surprise inside. Most of it is good. Some of it really isn't. */
final class Lucky {
	private enum Kind { GOOD, BAD, HUGE }

	/** @param does false when it wouldn't do anything right now, so something else comes out */
	private record Luck(Kind kind, int weight, String says, BiPredicate<Lucky, ServerPlayer> does) {
	}

	private static final String MARK = "lucky";
	/** Nobody carries more of them than this, or they'd fill the whole bag. */
	private static final int MOST = 5;
	private static final List<Luck> ALL = new ArrayList<>();

	private static void luck(Kind kind, int weight, String says, BiPredicate<Lucky, ServerPlayer> does) {
		ALL.add(new Luck(kind, weight, says, does));
	}

	static {
		luck(Kind.GOOD, 5, "2 golden apples", (l, p) -> l.give(p, new ItemStack(Items.GOLDEN_APPLE, 2)));
		luck(Kind.GOOD, 5, "3 ender pearls", (l, p) -> l.give(p, new ItemStack(Items.ENDER_PEARL, 3)));
		luck(Kind.GOOD, 4, "a trident", (l, p) -> l.give(p, new ItemStack(Items.TRIDENT)));
		luck(Kind.GOOD, 4, "16 wind charges", (l, p) -> l.give(p, new ItemStack(Items.WIND_CHARGE, 16)));
		luck(Kind.GOOD, 7, "a handful of things", (l, p) -> {
			boolean any = false;
			for (int i = 0; i < 3; i++) any |= l.give(p, l.game.itemRules.randomItem(l.game.random(), p.registryAccess()));
			return any;
		});
		luck(Kind.GOOD, 6, "full health and 4 extra hearts", (l, p) -> {
			p.setHealth(p.getMaxHealth());
			p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 1, false, false));
			return true;
		});
		luck(Kind.GOOD, 6, "speed and strength for 12 seconds", (l, p) -> {
			p.addEffect(new MobEffectInstance(MobEffects.SPEED, 240, 1, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 240, 0, false, false));
			return true;
		});
		luck(Kind.GOOD, 5, "a cloak. You're invisible for 12 seconds", (l, p) -> p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 240, 0, false, false)));
		luck(Kind.GOOD, 5, "X-ray eyes. Everyone else glows for 12 seconds", (l, p) -> l.others(p, o -> o.addEffect(new MobEffectInstance(MobEffects.GLOWING, 240, 0, false, false))) > 0);
		luck(Kind.GOOD, 4, "rabbit feet for 20 seconds", (l, p) -> {
			p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 400, 3, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false));
			return true;
		});

		luck(Kind.BAD, 4, "a creeper", (l, p) -> {
			if (l.game.settings.difficulty == Settings.Difficulty.PEACEFUL) return false;
			l.game.events.spawn(EntityTypes.CREEPER, p, 3);
			return true;
		});
		luck(Kind.BAD, 4, "TNT. Run!", (l, p) -> {
			PrimedTnt tnt = new PrimedTnt(p.level(), p.getX(), p.getY(), p.getZ(), null);
			tnt.setFuse(45);
			return p.level().addFreshEntity(tnt);
		});
		luck(Kind.BAD, 4, "3 anvils. Look up!", (l, p) -> {
			l.game.twists.anvils(p);
			return true;
		});
		luck(Kind.BAD, 4, "a spring. Up you go!", (l, p) -> {
			Play.push(p, 0, 1.7, 0);
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 90, 0, false, false));
			return true;
		});
		luck(Kind.BAD, 4, "ink. You can't see for 5 seconds", (l, p) -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0, false, false)));
		luck(Kind.BAD, 3, "10 chickens", (l, p) -> {
			for (int i = 0; i < 10; i++) l.game.events.spawnAt(EntityTypes.CHICKEN, p.position().add(l.game.random().nextDouble() * 4 - 2, 3 + i * 0.6, l.game.random().nextDouble() * 4 - 2));
			return true;
		});
		luck(Kind.BAD, 4, "a mix-up. You swapped places with someone", (l, p) -> {
			List<ServerPlayer> all = new ArrayList<>();
			l.others(p, all::add);
			if (all.isEmpty()) return false;
			ServerPlayer o = all.get(l.game.random().nextInt(all.size()));
			Vec3 mine = p.position(), theirs = o.position();
			p.teleportTo(p.level(), theirs.x, theirs.y, theirs.z, java.util.Set.of(), p.getYRot(), p.getXRot(), false);
			o.teleportTo(o.level(), mine.x, mine.y, mine.z, java.util.Set.of(), o.getYRot(), o.getXRot(), false);
			l.game.flash(o, Component.literal(p.getPlainTextName() + "'s lucky block swapped you two").withStyle(ChatFormatting.LIGHT_PURPLE));
			return true;
		});

		luck(Kind.HUGE, 1, "a netherite sword", (l, p) -> l.give(p, new ItemStack(Items.NETHERITE_SWORD)));
		luck(Kind.HUGE, 1, "a mace", (l, p) -> l.give(p, new ItemStack(Items.MACE)));
		luck(Kind.HUGE, 1, "a totem of undying", (l, p) -> l.give(p, new ItemStack(Items.TOTEM_OF_UNDYING)));
		luck(Kind.HUGE, 1, "a meteor shower for everyone", (l, p) -> {
			l.game.events.meteors(3);
			return true;
		});
		luck(Kind.HUGE, 1, "a storm. Everyone else gets hit by lightning", (l, p) -> l.others(p, o -> {
			l.game.flash(o.level(), o.position());
			o.hurtServer(o.level(), o.damageSources().lightningBolt(), 6);
		}) > 0);
	}

	private final Game game;

	Lucky(Game game) {
		this.game = game;
	}

	/** It isn't really a block, or it would end up in the world. It only looks like one. */
	private static ItemStack block() {
		ItemStack stack = Goals.mark(new ItemStack(Items.PAPER), MARK);
		stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("yellow_shulker_box"));
		stack.set(DataComponents.ITEM_NAME, Component.literal("Lucky block").withStyle(ChatFormatting.YELLOW));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	static boolean is(ItemStack stack) {
		return stack.is(Items.PAPER) && Goals.marked(stack, MARK);
	}

	/** One for everyone who fights. */
	void hand() {
		game.eachFighter((c, p) -> {
			if (count(p) >= MOST) return;
			Game.hand(p, block());
			if (c.lucky++ == 0) game.flash(p, Component.literal("A lucky block! Right-click to open it.").withStyle(ChatFormatting.YELLOW));
			Game.soundFor(p, SoundEvents.ITEM_PICKUP, 1.2f);
		});
	}

	static int count(ServerPlayer p) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (is(p.getInventory().getItem(i))) n += p.getInventory().getItem(i).getCount();
		return n;
	}

	/** Bots can't wait to find out either. */
	void tick() {
		if (game.clock % 20 != 7) return;
		game.eachFighter((c, p) -> {
			if (!Bots.is(p) || game.random().nextInt(5) > 0) return;
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (is(p.getInventory().getItem(i))) {
				open(p, p.getInventory().getItem(i));
				return;
			}
		});
	}

	void open(ServerPlayer p, ItemStack held) {
		held.shrink(1);
		p.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1.2, p.getZ(), 24, 0.4, 0.5, 0.4, 0.25);
		p.level().playSound(null, p.blockPosition(), SoundEvents.CHEST_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.3f);
		List<Luck> left = new ArrayList<>(ALL);
		while (!left.isEmpty()) {
			Luck luck = pick(left);
			if (use(p, luck)) return;
			left.remove(luck);
		}
	}

	private Luck pick(List<Luck> from) {
		int at = game.random().nextInt(from.stream().mapToInt(Luck::weight).sum());
		for (Luck luck : from) if ((at -= luck.weight) < 0) return luck;
		return from.getLast();
	}

	private boolean use(ServerPlayer p, Luck luck) {
		if (!luck.does.test(this, p)) return false;
		ChatFormatting color = luck.kind == Kind.BAD ? ChatFormatting.RED : luck.kind == Kind.HUGE ? ChatFormatting.GOLD : ChatFormatting.GREEN;
		game.flash(p, Component.literal("Inside: " + luck.says).withStyle(color));
		Game.soundFor(p, luck.kind == Kind.BAD ? SoundEvents.VILLAGER_NO : luck.kind == Kind.HUGE ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value() : SoundEvents.PLAYER_LEVELUP, 1.2f);
		if (luck.kind == Kind.HUGE) game.broadcast(Component.literal(p.getPlainTextName() + "'s lucky block had " + luck.says + "!").withStyle(ChatFormatting.GOLD));
		return true;
	}

	/** For the play tests: what all of them say, and one of them for someone. */
	static List<String> all() {
		return ALL.stream().map(Luck::says).toList();
	}

	boolean use(ServerPlayer p, String says) {
		return ALL.stream().filter(l -> l.says.equals(says)).sorted(Comparator.comparingInt(Luck::weight)).findFirst().map(l -> use(p, l)).orElse(false);
	}

	/** Banned things stay banned, also in here. */
	private boolean give(ServerPlayer p, ItemStack stack) {
		if (stack.isEmpty() || game.itemRules.banned(stack.getItem())) return false;
		Game.hand(p, stack);
		return true;
	}

	/** Everyone who fights against them. */
	private int others(ServerPlayer p, java.util.function.Consumer<ServerPlayer> what) {
		int[] n = {0};
		Contestant me = game.contestants.get(p.getUUID());
		game.eachFighter((c, o) -> {
			if (o == p || !o.isAlive() || me != null && !c.against(me)) return;
			n[0]++;
			what.accept(o);
		});
		return n[0];
	}
}
