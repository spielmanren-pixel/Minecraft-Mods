package dev.onebrain;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** Everything that goes wrong on purpose. All of it happens to the body, so nobody needs the mod to see it. */
final class Fun {
	static final int OPPOSITE = 1;
	static final int HICCUP = 2;
	static final int WANDERING = 4;

	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final Set<Item> SWEETS = Set.of(Items.COOKIE, Items.HONEY_BOTTLE, Items.SWEET_BERRIES, Items.GLOW_BERRIES, Items.PUMPKIN_PIE);
	private static final AttributeModifier.Operation TIMES = AttributeModifier.Operation.ADD_MULTIPLIED_BASE;

	private record Luck(String name, boolean good, Holder<MobEffect> effect, int amplifier) {
	}

	private static final List<Luck> LUCK = List.of(
			new Luck("Rocket Legs", true, MobEffects.SPEED, 2),
			new Luck("Moon Boots", true, MobEffects.JUMP_BOOST, 3),
			new Luck("Super Fists", true, MobEffects.STRENGTH, 1),
			new Luck("Speedy Digging", true, MobEffects.HASTE, 2),
			new Luck("Tough Skin", true, MobEffects.RESISTANCE, 1),
			new Luck("Cat Eyes", true, MobEffects.NIGHT_VISION, 0),
			new Luck("Feather Bones", true, MobEffects.SLOW_FALLING, 0),
			new Luck("Concrete Shoes", false, MobEffects.SLOWNESS, 1),
			new Luck("Noodle Arms", false, MobEffects.WEAKNESS, 1),
			new Luck("Sleepy Hands", false, MobEffects.MINING_FATIGUE, 0),
			new Luck("Bottomless Tummy", false, MobEffects.HUNGER, 2),
			new Luck("Spotlight", false, MobEffects.GLOWING, 0));

	private final Game game;
	private final Missions missions;
	private int next = -1;
	private int hiccups;
	private int hiccupWait;
	private int opposite;
	private int wandering;
	private int wanderTurn;
	private int crash;
	private Input wander = Input.EMPTY;
	private float size = 1;

	Fun(Game game) {
		this.game = game;
		this.missions = new Missions(game);
	}

	private Settings settings() {
		return game.settings();
	}

	int flags() {
		return (opposite > 0 ? OPPOSITE : 0) | (hiccups > 0 && hiccupWait == 0 ? HICCUP : 0) | (wandering > 0 ? WANDERING : 0);
	}

	Input wander() {
		return wandering > 0 ? wander : Input.EMPTY;
	}

	void tick(ServerPlayer body) {
		missions.tick(body);
		if (opposite > 0 && --opposite == 0) {
			game.titleAll(Component.empty(), Component.literal("Back to normal").withStyle(ChatFormatting.GRAY), 20);
		}
		if (hiccups > 0) {
			if (hiccupWait == 0) {
				hiccups--;
				hiccupWait = 12 + game.random.nextInt(25);
				game.soundAll(SoundEvents.FOX_SNIFF, 1.8F);
			} else {
				hiccupWait--;
			}
		}
		if (wandering > 0) {
			wandering--;
			if (--wanderTurn <= 0) {
				turnWander();
			}
		}
		if (crash > 0 && --crash == 0) {
			give(body, MobEffects.SLOWNESS, 6 * SECOND, 2);
			say("Sugar crash...", ChatFormatting.BLUE);
		}
		List<Extra> possible = settings().extras.stream().filter(Extra::random).toList();
		if (possible.isEmpty()) {
			next = -1;
			return;
		}
		if (next < 0) {
			next = wait(settings());
		} else if (next-- == 0) {
			next = wait(settings());
			happen(body, possible.get(game.random.nextInt(possible.size())));
		}
	}

	/** Anywhere from half to one and a half times the average. */
	private int wait(Settings settings) {
		int ticks = settings.often.seconds * SECOND;
		return ticks / 2 + game.random.nextInt(ticks);
	}

	void happen(ServerPlayer body, Extra what) {
		switch (what) {
			case HICCUPS -> {
				hiccups = 3 + game.random.nextInt(4);
				hiccupWait = 1;
				say("Hic!", ChatFormatting.GREEN);
			}
			case BUTTERFINGERS -> {
				ItemStack held = body.getInventory().getSelectedItem();
				if (!held.isEmpty()) {
					say("Whoops! Dropped the " + held.getHoverName().getString(), ChatFormatting.YELLOW);
					body.drop(false);
					game.riders.values().forEach(Rider::resync);
				}
			}
			case SNEEZE -> {
				Vec3 back = Vec3.directionFromRotation(0, body.getYRot()).scale(-1.1);
				body.setDeltaMovement(back.x, 0.42, back.z);
				body.connection.send(new ClientboundSetEntityMotionPacket(body));
				Vec3 nose = body.getEyePosition().add(body.getLookAngle().scale(0.6));
				body.level().sendParticles(ParticleTypes.SNEEZE, nose.x, nose.y - 0.2, nose.z, 12, 0.15, 0.1, 0.15, 0.02);
				game.soundAll(SoundEvents.PANDA_SNEEZE, 1);
				say("ACHOO!", ChatFormatting.GREEN);
			}
			case SLEEPWALKING -> {
				wandering = 3 * SECOND;
				turnWander();
				say("Zzz... sleepwalking", ChatFormatting.BLUE);
			}
			case OPPOSITE_DAY -> {
				opposite = 15 * SECOND;
				say("Opposite day!", ChatFormatting.LIGHT_PURPLE);
			}
			default -> throw new IllegalArgumentException(what + " doesn't happen by itself");
		}
	}

	private void turnWander() {
		wanderTurn = 10 + game.random.nextInt(15);
		boolean left = game.random.nextInt(3) == 0;
		boolean right = !left && game.random.nextBoolean();
		wander = new Input(game.random.nextInt(5) > 0, false, left, right, false, false, false);
	}

	/** @param swapped false for the very first round */
	void onRound(ServerPlayer body, boolean swapped) {
		Settings settings = settings();
		if (swapped && settings.has(Extra.DIZZY_SWITCH)) {
			give(body, MobEffects.NAUSEA, 7 * SECOND, 0);
		}
		if (swapped && settings.has(Extra.LUCKY_SWAP)) {
			Luck luck = LUCK.get(game.random.nextInt(LUCK.size()));
			give(body, luck.effect, MINUTE, luck.amplifier);
			game.tellAll(Component.literal(luck.good ? "Lucky swap! " : "Unlucky swap! ").withStyle(luck.good ? ChatFormatting.GREEN : ChatFormatting.RED)
					.append(Component.literal(luck.name + " for a minute").withStyle(ChatFormatting.WHITE)));
		}
		if (swapped && settings.has(Extra.GROWTH_SPURT)) {
			float[] sizes = {0.35F, 0.6F, 1, 1.5F, 2.2F};
			float was = size;
			while (size == was) {
				size = sizes[game.random.nextInt(sizes.length)];
			}
			resize(body);
		}
		missions.onRound(settings.has(Extra.DOUBLE_AGENT));
	}

	/** Never saved with the world, so a crash can't leave anyone tiny. */
	private void resize(ServerPlayer body) {
		change(body, Attributes.SCALE, size - 1);
		change(body, Attributes.STEP_HEIGHT, size > 1 ? size - 1 : 0);
		change(body, Attributes.BLOCK_INTERACTION_RANGE, size > 1 ? (size - 1) / 2 : 0);
		change(body, Attributes.ENTITY_INTERACTION_RANGE, size > 1 ? (size - 1) / 2 : 0);
	}

	private static void change(ServerPlayer body, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double by) {
		AttributeInstance instance = body.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(OneBrain.id("growth"));
			if (by != 0) {
				instance.addTransientModifier(new AttributeModifier(OneBrain.id("growth"), by, TIMES));
			}
		}
	}

	void onRespawn(ServerPlayer body) {
		hiccups = 0;
		opposite = 0;
		wandering = 0;
		crash = 0;
		resize(body);
	}

	/** Something may have been switched off in the menu. */
	void changed(ServerPlayer body) {
		if (!settings().has(Extra.GROWTH_SPURT) && size != 1) {
			size = 1;
			resize(body);
		}
		if (!settings().has(Extra.HICCUPS)) {
			hiccups = 0;
		}
		if (!settings().has(Extra.OPPOSITE_DAY)) {
			opposite = 0;
		}
		if (!settings().has(Extra.SLEEPWALKING)) {
			wandering = 0;
		}
		if (!settings().has(Extra.DOUBLE_AGENT)) {
			missions.cancel();
		}
	}

	void end(ServerPlayer body) {
		size = 1;
		resize(body);
		missions.reveal();
	}

	void onHurt(DamageSource source, float taken) {
		missions.onHurt(source, taken);
	}

	void onDrop() {
		missions.onDrop();
	}

	void onEat(ServerPlayer body, ItemStack food) {
		if (settings().has(Extra.SUGAR_RUSH) && SWEETS.contains(food.getItem())) {
			give(body, MobEffects.SPEED, 10 * SECOND, 5);
			give(body, MobEffects.HASTE, 10 * SECOND, 2);
			crash = 10 * SECOND;
			say("SUGAR RUSH!", ChatFormatting.LIGHT_PURPLE);
		}
	}

	private static void give(ServerPlayer body, Holder<MobEffect> effect, int ticks, int amplifier) {
		body.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, true));
	}

	private void say(String what, ChatFormatting color) {
		game.titleAll(Component.empty(), Component.literal(what).withStyle(color), 30);
	}
}
