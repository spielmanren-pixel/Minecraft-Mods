package dev.gravity;

import static dev.gravity.Power.*;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;

/** Mobs make ammunition too, and no two feel the same. */
public final class MobPowers {
	private static final Map<String, Power> ALL = new HashMap<>();

	private MobPowers() {
	}

	private static void mob(final String names, final Power power) {
		for (String name : names.split(" ")) {
			ALL.put(name, power);
		}
	}

	static {
		mob("creeper", Power.of(6, 0x5FD35A).burst(explode(3.0)));
		mob("tnt", Power.of(6, 0xFF6A3D).burst(explode(3.5)));
		mob("slime", Power.of(5, 0x7CFF6B).flying(Flying.BOUNCY).hit(knock(0.8, 0.3)));
		mob("magma_cube", Power.of(6, 0xFF7A1F).flying(Flying.BOUNCY).hit(fire(4)));
		mob("sulfur_cube", Power.of(6, 0xE6E03A).flying(Flying.BOUNCY).hit(effect(MobEffects.NAUSEA, 8, 0)));

		mob("zombie", Power.of(7, 0x5A8A4A).hit(effect(MobEffects.HUNGER, 10, 1)));
		mob("zombie_villager", Power.of(7, 0x6A8A5A).hit(effect(MobEffects.WEAKNESS, 8, 1)));
		mob("husk", Power.of(8, 0xC8B080).hit(effect(MobEffects.HUNGER, 12, 2)).burst(wave(2.5, effect(MobEffects.BLINDNESS, 3, 0))));
		mob("drowned", Power.of(7, 0x4A9A9A).hit(hook(0.8)));
		mob("skeleton", Power.of(6, 0xE0E0E0).burst(quake(3, 0.5, 0.1)));
		mob("stray", Power.of(6, 0xA0C8D8).hit(freeze(5)));
		mob("frostbite", Power.of(6.5, 0xB8E4F4).hit(freeze(4)).burst(wave(3, freeze(3))));
		mob("bogged", Power.of(6, 0x7A9A5A).hit(effect(MobEffects.POISON, 6, 1)));
		mob("parched", Power.of(6.5, 0xD8B878).hit(effect(MobEffects.WEAKNESS, 8, 1)).hit(fire(2)));
		mob("wither_skeleton", Power.of(10, 0x3A3A3A).hit(effect(MobEffects.WITHER, 6, 1)));
		mob("spider", Power.of(6, 0x5A4A42).hit(effect(MobEffects.SLOWNESS, 4, 5)));
		mob("cave_spider", Power.of(5, 0x2A5A6A).hit(effect(MobEffects.POISON, 8, 1)));
		mob("silverfish", Power.of(3, 0xA0A0A8).flying(Flying.PIERCING).hit(again(0.5)));
		mob("endermite", Power.of(3, 0x6A4A8A).flying(Flying.PIERCING).hit(blink(5)));
		mob("enderman", Power.of(9, 0xC86AFF).hit(blink(12)));
		mob("witch", Power.of(6, 0x9A5AC8).burst(wave(4, effect(MobEffects.POISON, 5, 1).and(effect(MobEffects.WEAKNESS, 8, 0)))));
		mob("blaze", Power.of(8, 0xFFC02E).burst(wave(4, fire(8))));
		mob("ghast", Power.of(9, 0xF0F0F0).burst(explode(2.5)));
		mob("happy_ghast", Power.of(4, 0xFFFFFF).hit(heal(2)).hit(effect(MobEffects.LEVITATION, 2, 1)));
		mob("breeze", Power.of(6, 0x9AC8FF).burst(wave(5, knock(1.4, 0.8))));
		mob("phantom", Power.of(6, 0x4A6AAA).flying(Flying.PIERCING).hit(effect(MobEffects.DARKNESS, 6, 0)));
		mob("vex", Power.of(7, 0x9AB8D8).flying(Flying.PIERCING).hit(again(0.4)));
		mob("guardian", Power.of(8, 0x5AAA9A).hit(chain(3, 0.6)));
		mob("elder_guardian", Power.of(12, 0xC8C0A0).hit(chain(5, 0.7)).hit(effect(MobEffects.MINING_FATIGUE, 20, 2)));
		mob("shulker", Power.of(11, 0x9A6A9A).hit(effect(MobEffects.LEVITATION, 4, 2)));
		mob("pillager", Power.of(7, 0x6A6A72).hit(sniper(0.25)));
		mob("vindicator", Power.of(10, 0x5A6A6A).hit(execute(0.8)));
		mob("evoker", Power.of(8, 0xD8B04A).burst(quake(4, 0.6, 0.7)));
		mob("illusioner", Power.of(7, 0x4A7AC8).hit(effect(MobEffects.BLINDNESS, 8, 0)));
		mob("ravager", Power.of(14, 0x6A5A5A).burst(quake(5.5, 0.7, 0.9)));
		mob("piglin", Power.of(7, 0xFFD24A).hit(lucky(0.4, 1.0)));
		mob("piglin_brute", Power.of(11, 0xD8A83A).hit(lucky(0.3, 0.8)));
		mob("zombified_piglin", Power.of(8, 0xC88A7A).hit(boost(MobEffects.STRENGTH, 4, 0)));
		mob("hoglin", Power.of(10, 0xC87A5A).hit(knock(0.6, 1.0)));
		mob("zoglin", Power.of(10, 0xD89A8A).hit(knock(1.2, 0.5)).hit(effect(MobEffects.WITHER, 3, 0)));
		mob("strider", Power.of(6, 0xA83A3A).hit(fire(5)).hit(effect(MobEffects.SLOWNESS, 3, 2)));
		mob("creaking", Power.of(9, 0x8A8A7A).hit(effect(MobEffects.SLOWNESS, 3, 8)));

		mob("cow", Power.of(7, 0x6A4A32).hit(knock(1.0, 0.3)).hit(i -> i.victim().removeAllEffects()));
		mob("mooshroom", Power.of(7, 0xC83A3A).hit(effect(MobEffects.NAUSEA, 10, 0)).hit(heal(1)));
		mob("pig", Power.of(6, 0xF0A0A0).hit(knock(1.4, 0.25)));
		mob("sheep", Power.of(4, 0xF4F4F4).hit(knock(2.0, 0.5)));
		mob("chicken", Power.of(2, 0xFFFFFF).flying(Flying.BOUNCY).hit(effect(MobEffects.SLOW_FALLING, 4, 0)).hit(knock(0.0, 0.9)));
		mob("goat", Power.of(8, 0xE0D8C8).hit(knock(2.6, 0.5)));
		mob("rabbit", Power.of(3, 0xC8A880).flying(Flying.BOUNCY).hit(boost(MobEffects.JUMP_BOOST, 5, 1)));
		mob("horse donkey mule skeleton_horse zombie_horse", Power.of(9, 0x9A6A42).hit(knock(1.2, 0.5)).hit(boost(MobEffects.SPEED, 4, 1)));
		mob("camel camel_husk", Power.of(10, 0xE0B060).burst(quake(3.5, 0.5, 0.4)));
		mob("llama trader_llama", Power.of(7, 0xE8D8B8).hit(effect(MobEffects.BLINDNESS, 4, 0)));
		mob("polar_bear", Power.of(11, 0xF4F4F0).hit(freeze(4)));
		mob("panda", Power.of(10, 0xF0F0F0).hit(effect(MobEffects.SLOWNESS, 4, 4)).hit(knock(0.6, 0.2)));
		mob("sniffer", Power.of(13, 0xC84A3A).burst(quake(5, 0.5, 0.6)));
		mob("armadillo", Power.of(6, 0xB87A6A).flying(Flying.BOUNCY).hit(effect(MobEffects.WEAKNESS, 6, 0)));
		mob("turtle", Power.of(9, 0x4AA85A).flying(Flying.PIERCING));
		mob("wolf", Power.of(6, 0xD8D0D0).hit(again(0.6)));
		mob("fox", Power.of(5, 0xE88A3A).flying(Flying.BOOMERANG).hit(boost(MobEffects.SPEED, 4, 1)));
		mob("cat ocelot", Power.of(4, 0xE8C060).hit(knock(1.6, 0.4)).hit(effect(MobEffects.WEAKNESS, 6, 1)));
		mob("parrot", Power.of(2, 0xE83A3A).flying(Flying.BOOMERANG).hit(effect(MobEffects.NAUSEA, 8, 0)));
		mob("bat", Power.of(2, 0x4A3A32).flying(Flying.BOOMERANG).hit(effect(MobEffects.BLINDNESS, 5, 0)));
		mob("bee", Power.of(3, 0xF0C03A).flying(Flying.BOOMERANG).hit(effect(MobEffects.POISON, 6, 1)));
		mob("allay", Power.of(2, 0x5AC8FF).flying(Flying.BOOMERANG).hit(heal(1.5)));
		mob("axolotl", Power.of(3, 0xFFB0D8).hit(heal(2.5)));
		mob("frog tadpole", Power.of(4, 0xC87A4A).hit(hook(1.4)));
		mob("squid", Power.of(4, 0x4A6A8A).burst(wave(4, effect(MobEffects.BLINDNESS, 6, 0))));
		mob("glow_squid", Power.of(4, 0x5AE8C8).burst(wave(4, effect(MobEffects.GLOWING, 15, 0).and(effect(MobEffects.WEAKNESS, 5, 0)))));
		mob("pufferfish", Power.of(3, 0xF0C83A).burst(wave(4, effect(MobEffects.POISON, 8, 2))));
		mob("cod salmon tropical_fish", Power.of(2, 0xC8A07A).hit(knock(1.0, 0.3)).hit(again(1.0)));
		mob("dolphin", Power.of(7, 0x9AB0C0).flying(Flying.PIERCING).hit(knock(0.4, 0.6)));
		mob("nautilus zombie_nautilus", Power.of(8, 0xD88A6A).hit(hook(0.9)));
		mob("villager wandering_trader", Power.of(4, 0xB8886A).hit(effect(MobEffects.NAUSEA, 6, 0)).hit(lucky(0.5, 1.0)));
		mob("iron_golem", Power.of(15, 0xE0D8D0).burst(quake(6, 0.6, 1.0)));
		mob("snow_golem", Power.of(4, 0xF4FBFF).burst(wave(4, freeze(5))));
		mob("copper_golem", Power.of(6, 0xE88A5A).hit(chain(4, 0.7)));
		mob("player", Power.of(8, 0xB58CFF));
	}

	public static Power of(final Entity entity) {
		Power power = ALL.get(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath());
		return power != null ? power : Power.of(5.0 + Math.min(8.0, entity.getBbWidth() * entity.getBbHeight() * 2.0), 0xB58CFF);
	}
}
