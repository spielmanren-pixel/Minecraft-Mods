package dev.gravity;

import static dev.gravity.Power.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Every kind of block is its own ammunition. Rules match on block names, first match wins, so slabs, stairs and
 * walls take after what they are made of. Anything without a rule, other mods' blocks included, goes by weight.
 */
public final class BlockPowers {
	private static final Map<Pattern, Power> RULES = new LinkedHashMap<>();
	private static final Map<String, Power.Hit> DYES = new LinkedHashMap<>();
	private static final Map<Block, Power> CACHE = new ConcurrentHashMap<>();
	private static final Pattern DYED = Pattern.compile(
		"(light_blue|light_gray|white|orange|magenta|yellow|lime|pink|gray|cyan|purple|blue|brown|green|red|black)_(wool|concrete_powder|concrete|glazed_terracotta|terracotta|stained_glass)(_.*)?"
	);

	private BlockPowers() {
	}

	private static void rule(final String names, final Power power) {
		RULES.put(Pattern.compile("(?:(?:waxed|exposed|weathered|oxidized|chiseled|cracked|polished|smooth|cut|infested|stripped)_)*(?:" + names + ")"), power);
	}

	static {
		// What each dye adds to wool, concrete, terracotta and glass.
		DYES.put("white", effect(MobEffects.BLINDNESS, 3, 0));
		DYES.put("orange", fire(3));
		DYES.put("magenta", effect(MobEffects.LEVITATION, 1.5, 1));
		DYES.put("light_blue", freeze(3));
		DYES.put("yellow", chain(2, 0.4));
		DYES.put("lime", knock(0.1, 0.7));
		DYES.put("pink", heal(1));
		DYES.put("gray", effect(MobEffects.WEAKNESS, 6, 1));
		DYES.put("light_gray", knock(1.3, 0.2));
		DYES.put("cyan", effect(MobEffects.MINING_FATIGUE, 6, 2).and(effect(MobEffects.SLOWNESS, 3, 1)));
		DYES.put("purple", blink(6));
		DYES.put("blue", hook(1.1));
		DYES.put("brown", effect(MobEffects.NAUSEA, 8, 0).and(effect(MobEffects.SLOWNESS, 2, 2)));
		DYES.put("green", effect(MobEffects.POISON, 5, 1));
		DYES.put("red", again(0.35));
		DYES.put("black", effect(MobEffects.WITHER, 4, 1));

		// The stars.
		rule("tnt", Power.of(6, 0xFF6A3D).burst(explode(3.5)));
		rule("slime_block", Power.of(4, 0x7CFF6B).flying(Flying.BOUNCY));
		rule("honey_block", Power.of(3, 0xFFB52E).hit(effect(MobEffects.SLOWNESS, 4, 9)));
		rule("honeycomb_block", Power.of(4, 0xFFA62B).hit(effect(MobEffects.SLOWNESS, 3, 3)).burst(wave(3, effect(MobEffects.POISON, 3, 0))));
		rule("cactus", Power.of(5, 0x4FD35A).hit(again(0.5)));
		rule("(carved_)?pumpkin", Power.of(4, 0xFFA136).hit(wearPumpkin()).hit(effect(MobEffects.BLINDNESS, 10, 0)));
		rule("jack_o_lantern", Power.of(4.5, 0xFFB43A).hit(wearPumpkin()).hit(fire(5)));
		rule("(sticky_)?piston", Power.of(5, 0xB8A078).hit(knock(2.4, 0.3)));
		rule("observer", Power.of(5.2, 0x8A8A8A).hit(effect(MobEffects.GLOWING, 15, 0)).hit(sniper(0.2)));
		rule("lodestone", Power.of(6.5, 0xB8B8C0).hit(hook(1.6)));
		rule("respawn_anchor", Power.of(9, 0x9A3AFF).burst(explode(3.0)));
		rule("melon", Power.of(3, 0xFF5E5E).hit(heal(2)).burst(shatter(2.5, 0.5)));
		rule("hay_block", Power.of(2, 0xF2CF4A).hit(knock(2.0, 0.6)));
		rule("sponge", Power.of(2, 0xE8E05A).hit(effect(MobEffects.WEAKNESS, 10, 2)));
		rule("wet_sponge", Power.of(4, 0x9FC45A).hit(knock(0.8, 0.2)).burst(wave(4, i -> i.victim().clearFire())));
		rule("dried_kelp_block", Power.of(3, 0x4B6B3C).hit(effect(MobEffects.HUNGER, 12, 2)));
		rule("target", Power.of(3, 0xFF5555).hit(sniper(0.35)));
		rule("note_block", Power.of(4, 0x7FE3FF).burst(quake(5, 0.6, 0.35)));
		rule("bookshelf", Power.of(4, 0xC49A5B).hit(effect(MobEffects.NAUSEA, 10, 0)).hit(i -> Mastery.add(i.owner(), 6)));
		rule("bone_block", Power.of(5, 0xF1ECD6).flying(Flying.BOOMERANG));
		rule("cobweb", Power.of(1, 0xFFFFFF).burst(cloud(3, effect(MobEffects.SLOWNESS, 4, 6))));
		rule("redstone_lamp", Power.of(4, 0xFFD88A).burst(cloud(4, effect(MobEffects.BLINDNESS, 4, 0))));
		rule("resin_block|resin_brick.*", Power.of(5, 0xFF7A1F).hit(effect(MobEffects.SLOWNESS, 2, 4)).hit(knock(0.0, 0.3)));

		// Precious things.
		rule("iron_block|raw_iron_block", Power.of(9, 0xE4E4E4).burst(quake(3.5, 0.5, 0.55)));
		rule("gold_block|raw_gold_block|gilded_blackstone", Power.of(7, 0xFFE15A).hit(lucky(0.35, 1.2)));
		rule("diamond_block", Power.of(10, 0x6FF3EA).flying(Flying.PIERCING));
		rule("emerald_block", Power.of(8, 0x3CE878).hit(boost(MobEffects.SPEED, 5, 1)).hit(lucky(0.2, 1.5)));
		rule("lapis_block", Power.of(6, 0x3A63D8).hit(i -> Mastery.add(i.owner(), 12)));
		rule("redstone_block", Power.of(6, 0xFF2B1A).burst(wave(5, effect(MobEffects.SLOWNESS, 1.5, 6))));
		rule("coal_block", Power.of(6, 0x3A3A3A).burst(cloud(3.5, fire(5))));
		rule("netherite_block", Power.of(14, 0x5A4A4E).burst(quake(5, 0.6, 0.8)));
		rule("ancient_debris", Power.of(12, 0x7A5A4E).hit(execute(0.6)));
		rule("amethyst_block|budding_amethyst", Power.of(5, 0xB98CFF).hit(again(0.4)).burst(quake(4, 0.35, 0.1)));
		rule("quartz.*", Power.of(6, 0xF4EEE6).hit(lucky(0.25, 0.8)));
		rule(".*copper.*(block|ore)?|lightning_rod", Power.of(6, 0xFFB37A).hit(chain(4, 0.6)));
		rule("(deepslate_)?coal_ore", Power.of(6, 0x555555).hit(fire(3)));
		rule("(deepslate_)?iron_ore", Power.of(7, 0xD8AF93).hit(knock(0.9, 0.2)));
		rule("(deepslate_|nether_)?gold_ore", Power.of(6.5, 0xFCEE4B).hit(lucky(0.25, 1.0)));
		rule("(deepslate_)?diamond_ore", Power.of(8, 0x6FF3EA).hit(again(0.3)));
		rule("(deepslate_)?emerald_ore", Power.of(7.5, 0x3CE878).hit(boost(MobEffects.SPEED, 3, 0)));
		rule("(deepslate_)?lapis_ore", Power.of(6, 0x3A63D8).hit(i -> Mastery.add(i.owner(), 5)));
		rule("(deepslate_)?redstone_ore", Power.of(6, 0xFF2B1A).hit(effect(MobEffects.SLOWNESS, 1.5, 5)));
		rule("nether_quartz_ore", Power.of(6, 0xF4EEE6).burst(shatter(2.5, 0.6)));

		// Cold.
		rule("brittle_ice", Power.of(3, 0xBFEFFF).hit(freeze(3)).burst(shatter(3, 0.7)));
		rule("blue_ice", Power.of(8, 0x74B8FF).hit(freeze(7)).flying(Flying.PIERCING));
		rule("packed_ice.*", Power.of(6, 0x8FBFFF).hit(freeze(5)));
		rule("(frosted_)?ice", Power.of(4, 0x8FE9FF).hit(freeze(4)).burst(shatter(2.5, 0.5)));
		rule("powder_snow", Power.of(1, 0xFFFFFF).burst(cloud(4, freeze(4))));
		rule("snow.*", Power.of(2, 0xF4FBFF).hit(freeze(2)).hit(knock(0.7, 0.2)));

		// Dirt and dust.
		rule("tinted_glass", Power.of(5, 0x4A3A55).burst(cloud(3.5, effect(MobEffects.DARKNESS, 8, 0))));
		rule("glass.*", Power.of(5, 0xDFF6FF).burst(shatter(3, 0.7)));
		rule("red_sandstone.*", Power.of(6, 0xD8702E).hit(fire(2)).burst(wave(2.5, effect(MobEffects.BLINDNESS, 2, 0))));
		rule("sandstone.*", Power.of(5.5, 0xE6D8A2).burst(wave(2.5, effect(MobEffects.BLINDNESS, 3, 0))));
		rule("red_sand", Power.of(3, 0xD8702E).burst(wave(3, effect(MobEffects.BLINDNESS, 3, 0).and(fire(2)))));
		rule("(suspicious_)?sand", Power.of(3, 0xF2DC9B).burst(wave(3, effect(MobEffects.BLINDNESS, 5, 0).and(effect(MobEffects.SLOWNESS, 3, 1)))));
		rule("(suspicious_)?gravel", Power.of(4, 0x9A9490).burst(quake(3, 0.6, 0.1)));
		rule("clay", Power.of(4, 0x9FA7B5).hit(effect(MobEffects.SLOWNESS, 5, 2)));
		rule("mud|packed_mud|mud_brick.*", Power.of(4.5, 0x5B4A42).hit(effect(MobEffects.SLOWNESS, 6, 3)));
		rule("grass_block", Power.of(4, 0x7DBB4F).hit(knock(0.5, 0.3)));
		rule("podzol", Power.of(4.5, 0x8A5A2B).hit(effect(MobEffects.HUNGER, 8, 1)));
		rule("mycelium", Power.of(4, 0x8E7A8E).hit(effect(MobEffects.NAUSEA, 8, 0)).hit(effect(MobEffects.POISON, 2, 0)));
		rule("coarse_dirt|rooted_dirt|dirt_path", Power.of(4.2, 0x8B6545).hit(effect(MobEffects.SLOWNESS, 2, 1)));
		rule("dirt|farmland", Power.of(3.5, 0x8B6545).hit(knock(0.4, 0.15)));
		rule("moss_block", Power.of(3, 0x6F8F3A).hit(heal(1.5)));
		rule("pale_moss_block", Power.of(3, 0xB5BCB2).hit(effect(MobEffects.INVISIBILITY, 1, 0)).hit(effect(MobEffects.WEAKNESS, 6, 1)));
		rule(".*coral_block", Power.of(4.5, 0xFF7FB0).hit(effect(MobEffects.POISON, 3, 1)).hit(knock(0.4, 0.2)));

		// Stone.
		rule("cobblestone.*", Power.of(5, 0x8A8A8A).burst(quake(2.5, 0.4, 0.15)));
		rule("mossy_.*", Power.of(5, 0x6F8A5A).hit(effect(MobEffects.POISON, 3, 0)));
		rule("stone_brick.*", Power.of(6, 0x9A9A9A).hit(knock(0.8, 0.15)));
		rule("stone.*", Power.of(5, 0xA0A0A0).hit(effect(MobEffects.SLOWNESS, 1, 3)));
		rule("granite.*", Power.of(5.6, 0xB07A62).hit(knock(0.2, 0.45)));
		rule("diorite.*", Power.of(5.2, 0xD5D5D5).hit(effect(MobEffects.BLINDNESS, 2, 0)));
		rule("andesite.*", Power.of(5.4, 0x8E8E8E).hit(effect(MobEffects.WEAKNESS, 4, 0)));
		rule("cobbled_deepslate.*", Power.of(7, 0x5A5A60).burst(quake(2.5, 0.4, 0.2)));
		rule("reinforced_deepslate|deepslate.*", Power.of(7.5, 0x55555C).hit(effect(MobEffects.SLOWNESS, 2, 3)).hit(knock(0.4, 0.0)));
		rule("tuff.*", Power.of(5.8, 0x6F7268).hit(effect(MobEffects.MINING_FATIGUE, 6, 1)).hit(knock(0.4, 0.2)));
		rule("calcite.*", Power.of(4.6, 0xE8E9E2).burst(shatter(2.5, 0.8)));
		rule("dripstone_block", Power.of(6.2, 0x8F6F5F).hit(again(0.25)));
		rule("cinnabar.*", Power.of(6, 0xD0402E).hit(effect(MobEffects.POISON, 4, 1)));
		rule("potent_sulfur", Power.of(5, 0xE6E03A).burst(cloud(4, effect(MobEffects.NAUSEA, 8, 0).and(effect(MobEffects.POISON, 5, 1)))));
		rule("sulfur.*", Power.of(5, 0xE6E03A).hit(fire(2)).hit(effect(MobEffects.NAUSEA, 6, 0)));
		rule("basalt", Power.of(6, 0x55565C).hit(fire(1.5)).hit(knock(0.6, 0.1)));
		rule("blackstone.*", Power.of(6.4, 0x3A353F).hit(effect(MobEffects.DARKNESS, 4, 0)));
		rule("prismarine.*|dark_prismarine.*", Power.of(6, 0x5FB5A5).hit(effect(MobEffects.SLOWNESS, 3, 2)).hit(chain(1, 0.4)));
		rule("sea_lantern", Power.of(4.5, 0xCFF5EE).burst(cloud(4, effect(MobEffects.GLOWING, 15, 0).and(effect(MobEffects.BLINDNESS, 3, 0)))));
		rule("brick.*", Power.of(6.5, 0xA05A45).hit(knock(1.0, 0.1)));
		rule("terracotta", Power.of(5.5, 0x9A5F45).hit(knock(0.5, 0.25)));
		rule("obsidian", Power.of(13, 0x3B2754).burst(quake(4, 0.5, 0.55)));
		rule("crying_obsidian", Power.of(11, 0x8A2BFF).hit(blink(10)).hit(effect(MobEffects.WITHER, 3, 0)));
		rule("(chipped_|damaged_)?anvil", Power.of(15, 0x4A4A4A).hit(effect(MobEffects.SLOWNESS, 2, 6)).burst(quake(3, 0.4, 0.3)));

		// The Nether and the End.
		rule("magma_block", Power.of(5, 0xFF7A1F).hit(fire(6)));
		rule("netherrack", Power.of(3, 0x8A3A3A).hit(fire(8)));
		rule("soul_sand", Power.of(3.5, 0x6A5244).hit(effect(MobEffects.SLOWNESS, 5, 3)).hit(heal(0.5)));
		rule("soul_soil|soulshale.*", Power.of(4, 0x5A4438).hit(effect(MobEffects.WITHER, 3, 0)).hit(heal(1)));
		rule("glowstone", Power.of(4, 0xFFD98A).burst(cloud(5, effect(MobEffects.GLOWING, 20, 0).and(effect(MobEffects.WEAKNESS, 5, 0)))));
		rule("shroomlight", Power.of(3.5, 0xFFB05A).hit(heal(1)).hit(effect(MobEffects.GLOWING, 15, 0)));
		rule("(red_)?nether_brick.*", Power.of(6.8, 0x4A1F28).hit(fire(3)).hit(knock(0.5, 0.1)));
		rule("nether_wart_block", Power.of(3, 0x8A1A1A).hit(boost(MobEffects.STRENGTH, 4, 0)));
		rule("warped_wart_block", Power.of(3, 0x1AA08A).hit(boost(MobEffects.SPEED, 4, 1)));
		rule("(crimson|warped)_nylium", Power.of(4, 0xB0303A).hit(effect(MobEffects.NAUSEA, 6, 0)).hit(blink(4)));
		rule("end_stone.*", Power.of(6, 0xEDF0AE).hit(effect(MobEffects.LEVITATION, 2, 2)));
		rule("chorus_flower", Power.of(3, 0xC9A0C9).hit(blink(12)));
		rule("purpur.*", Power.of(5.5, 0xB58CB5).hit(blink(8)));
		rule("sculk(_catalyst)?", Power.of(4, 0x0FA3A3).hit(effect(MobEffects.DARKNESS, 8, 0)).hit(i -> Mastery.add(i.owner(), 4)));
		rule("ochre_froglight", Power.of(4, 0xFFE9A0).hit(chain(2, 0.5)));
		rule("verdant_froglight", Power.of(4, 0xC8FFC0).hit(heal(1)).hit(effect(MobEffects.GLOWING, 10, 0)));
		rule("pearlescent_froglight", Power.of(4, 0xF0C8FF).hit(effect(MobEffects.LEVITATION, 1.5, 1)));

		// Wood, each with its own temper.
		rule(".*leaves|azalea.*", Power.of(1.5, 0x5FA83A).burst(cloud(3.5, knock(0.9, 0.35))));
		rule("mushroom_stem|(red|brown)_mushroom_block", Power.of(3, 0xC9A08A).hit(knock(0.0, 0.8)));
		rule("spruce.*", Power.of(5, 0x7A5A34).hit(effect(MobEffects.SLOWNESS, 3, 2)));
		rule("birch.*", Power.of(4, 0xD8CB8F).flying(Flying.BOOMERANG));
		rule("jungle.*", Power.of(4.5, 0xB08050).hit(effect(MobEffects.POISON, 4, 0)));
		rule("acacia.*", Power.of(4.8, 0xC0603A).hit(fire(2)));
		rule("dark_oak.*", Power.of(5.5, 0x4A3018).hit(effect(MobEffects.WEAKNESS, 6, 1)));
		rule("pale_oak.*", Power.of(4.6, 0xE0D8D0).hit(effect(MobEffects.DARKNESS, 6, 0)));
		rule("mangrove.*|muddy_mangrove_roots", Power.of(4.8, 0x8A3A34).hit(hook(0.8)));
		rule("cherry.*", Power.of(3.8, 0xFFB5D0).hit(heal(1)));
		rule("poplar.*", Power.of(4.2, 0xD8C070).hit(knock(0.2, 0.6)));
		rule("crimson.*", Power.of(5, 0x9A3050).hit(boost(MobEffects.STRENGTH, 3, 0)));
		rule("warped.*", Power.of(5, 0x2A9A90).hit(blink(5)));
		rule("bamboo.*", Power.of(3.4, 0xD8C850).flying(Flying.PIERCING));
		rule("oak.*", Power.of(4.4, 0xB8945A).hit(knock(0.7, 0.2)));
		rule("crafting_table|cartography_table|fletching_table|smithing_table|loom|composter|stonecutter|grindstone", Power.of(5, 0xC49A5B).hit(lucky(0.3, 0.8)));
	}

	public static Power of(final BlockState state) {
		return CACHE.computeIfAbsent(state.getBlock(), BlockPowers::find);
	}

	private static Power find(final Block block) {
		String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
		float shape = name.endsWith("_slab") ? 0.75F : name.endsWith("_stairs") ? 0.9F : name.matches(".*_(wall|fence|fence_gate|door|trapdoor|button|pressure_plate)") ? 0.8F : 1.0F;
		Matcher dyed = DYED.matcher(name);
		if (dyed.matches()) {
			return dyed(dyed.group(2), block.defaultMapColor().col).hit(DYES.get(dyed.group(1))).scaled(shape);
		}

		for (Map.Entry<Pattern, Power> rule : RULES.entrySet()) {
			if (rule.getKey().matcher(name).matches()) {
				return rule.getValue().scaled(shape);
			}
		}

		return byWeight(Math.max(0.0F, block.defaultDestroyTime())).scaled(shape);
	}

	private static Power dyed(final String kind, final int color) {
		return switch (kind) {
			case "wool" -> Power.of(1.5, color).hit(knock(1.1, 0.3));
			case "concrete_powder" -> Power.of(2.5, color).burst(cloud(3, effect(MobEffects.BLINDNESS, 2, 0)));
			case "concrete" -> Power.of(7, color);
			case "stained_glass" -> Power.of(4.5, color).burst(shatter(3, 0.6));
			case "glazed_terracotta" -> Power.of(6, color).hit(lucky(0.2, 0.7));
			default -> Power.of(5.2, color);
		};
	}

	private static Power byWeight(final float hardness) {
		Power power = Power.of(3.0 + 1.5 * Math.sqrt(Math.min(50.0F, hardness)), 0xB58CFF);
		return hardness >= 5.0F ? power.burst(quake(3.5, 0.5, 0.55)) : power;
	}
}
