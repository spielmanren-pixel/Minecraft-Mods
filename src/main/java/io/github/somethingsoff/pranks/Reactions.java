package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Pranks that wait for the victim to do something. Once is odd. Every single time is a pattern. */
public final class Reactions {
	private Reactions() {
	}

	/** Lines are: level | what they do | volume | sounds that answer. */
	private static final String ONCE = """
			1|JUMP|0.15|block.slime_block.step entity.rabbit.jump entity.frog.step block.wool.step item.armor.equip_leather
			1|LAND|0.15|block.wood.fall block.wool.fall item.armor.equip_chain block.gravel.fall entity.item.pickup
			1|SNEAK|0.15|block.wood.step block.bamboo.step item.armor.equip_leather block.wooden_button.click_on item.book.page_turn
			1|OPEN|0.2|item.armor.equip_generic entity.item.pickup item.book.page_turn block.barrel.open item.bundle.insert
			1|CLOSE|0.2|block.barrel.close block.wooden_trapdoor.close item.book.put block.chest.locked block.iron_trapdoor.close
			1|SLOT|0.12|ui.button.click block.wooden_button.click_off item.bundle.insert block.lever.click item.shears.snip
			1|BREAK|0.2|block.gravel.fall entity.item.pickup block.stone.fall block.sand.fall entity.silverfish.step
			1|EAT|0.2|entity.generic.drink entity.horse.eat entity.panda.eat entity.fox.eat entity.camel.eat
			1|SPRINT|0.15|entity.horse.breathe entity.horse.step block.sand.step item.armor.equip_gold block.snow.step
			2|JUMP|0.3|entity.slime.jump_small entity.goat.long_jump entity.sulfur_cube.bounce entity.breeze.jump entity.parrot.fly
			2|LAND|0.3|entity.slime.squish_small block.anvil.land entity.iron_golem.step entity.ravager.step entity.turtle.egg_crack
			2|SNEAK|0.3|entity.cat.purr entity.bat.takeoff entity.villager.ambient block.bubble_column.bubble_pop entity.camel.sit
			2|STAND|0.3|entity.camel.stand entity.villager.yes block.wooden_door.open entity.armadillo.unroll_finish entity.cushion.get_up
			2|OPEN|0.3|entity.villager.no entity.villager.ambient block.ender_chest.open entity.shulker.open entity.piglin.jealous
			2|CLOSE|0.3|entity.villager.no block.ender_chest.close entity.shulker.close block.iron_door.close entity.piglin.admiring_item
			2|BREAK|0.3|entity.silverfish.ambient block.glass.break entity.turtle.egg_break entity.bee.hurt block.decorated_pot.shatter
			2|HIT|0.3|entity.cat.hurt block.bell.use entity.villager.hurt block.wood.hit entity.armor_stand.hit
			2|EAT|0.4|entity.player.burp entity.cat.eat entity.llama.eat entity.strider.happy entity.villager.yes
			2|HURT|0.3|entity.villager.no entity.parrot.hurt entity.wolf.whine entity.fox.hurt entity.bat.hurt
			2|LOOK_UP|0.4|entity.phantom.flap entity.parrot.ambient entity.bat.ambient entity.ghast.ambient entity.happy_ghast.ambient
			2|LOOK_DOWN|0.3|entity.silverfish.ambient entity.endermite.ambient entity.zombie.ambient block.stone.hit entity.warden.dig
			2|WATER|0.4|entity.dolphin.play entity.cod.flop entity.axolotl.splash entity.squid.ambient entity.guardian.ambient
			2|IDLE|0.3|block.wood.step entity.bat.ambient entity.fox.sniff block.wooden_door.close entity.cat.ambient
			3|JUMP|0.5|entity.goat.screaming.long_jump entity.dolphin.jump entity.firework_rocket.launch entity.ender_dragon.flap
			3|LAND|0.5|entity.generic.big_fall entity.generic.explode entity.lightning_bolt.thunder entity.ravager.stunned
			3|OPEN|0.5|entity.shulker.hurt entity.ghast.scream entity.cat.hiss block.bell.use
			3|HIT|0.5|entity.goat.screaming.hurt block.anvil.land entity.villager.celebrate entity.ghast.hurt
			3|EAT|0.6|entity.goat.screaming.eat entity.panda.sneeze entity.wither.ambient entity.player.levelup
			3|CLOSE_FRIEND|0.5|entity.villager.trade entity.cat.hiss entity.puffer_fish.blow_up entity.allay.item_given
			3|IDLE|0.5|entity.player.breath entity.creeper.primed entity.villager.no ui.toast.in
			""";

	/** The same small answer every time, for five minutes. */
	private static final String EVERY_TIME = """
			JUMP|0.3|entity.slime.jump_small block.note_block.bit entity.rabbit.jump entity.chicken.egg entity.frog.long_jump
			SNEAK|0.35|entity.cat.purr entity.villager.no block.bubble_column.bubble_pop entity.fox.sniff item.spyglass.use
			OPEN|0.4|entity.villager.ambient entity.villager.no entity.cow.ambient block.bell.use entity.piglin.jealous
			CLOSE|0.4|entity.villager.no block.iron_door.close entity.player.burp entity.chicken.egg entity.llama.spit
			BREAK|0.35|entity.chicken.hurt entity.villager.hurt entity.bee.hurt entity.slime.squish_small entity.armadillo.hurt
			SLOT|0.2|block.note_block.hat block.note_block.xylophone entity.experience_orb.pickup entity.item.break block.amethyst_block.chime
			HIT|0.4|block.bell.use entity.sheep.ambient block.note_block.snare entity.pig.ambient entity.sulfur_cube.squish
			EAT|0.5|entity.player.burp entity.goat.screaming.eat entity.llama.eat entity.cat.eat entity.villager.yes
			LOOK_UP|0.5|entity.parrot.ambient entity.ghast.ambient entity.phantom.ambient entity.bee.loop entity.allay.ambient_with_item
			SPRINT|0.35|entity.horse.gallop entity.donkey.ambient entity.camel.dash entity.pig.step entity.boat.paddle_land
			STOP|0.3|entity.horse.breathe entity.villager.yes block.piston.contract entity.fox.sniff item.armor.equip_iron
			TOUCH|0.25|entity.bee.sting block.note_block.pling entity.slime.squish_small entity.cat.ambient item.honeycomb.wax_on
			""";

	private static String verb(On on) {
		return on.text;
	}

	private static void sound(Ctx n, String sound, float volume) {
		Fx.play(n.p, sound, n.offset(180, 1.5, 1), volume, 0.95f + n.rnd.nextFloat() * 0.1f);
	}

	private static String nice(String sound) {
		return sound.substring(sound.indexOf('.') + 1).replaceAll("[._]", " ");
	}

	private static void wait(int level, On on, String id, String text, int times, Consumer<Ctx> then) {
		Library.add(level, times > 5 ? Kind.PATTERN : Kind.REACTION, id, text, c -> {
			Triggers.arm(c, on, times, times > 5 ? 5 : 30, then);
			return true;
		});
	}

	public static void add() {
		for (String line : ONCE.strip().split("\n")) {
			String[] a = line.split("\\|");
			On on = On.valueOf(a[1]);
			for (String s : a[3].split(" ")) {
				wait(Integer.parseInt(a[0]), on, on + " " + s, "next time they " + verb(on) + ": " + nice(s), 1, n -> sound(n, s, Float.parseFloat(a[2])));
			}
		}
		for (String line : EVERY_TIME.strip().split("\n")) {
			String[] a = line.split("\\|");
			On on = On.valueOf(a[0]);
			for (String s : a[2].split(" ")) {
				wait(4, on, "always " + on + " " + s, "now and then when they " + verb(on) + ", for 5 minutes: " + nice(s), 400, n -> {
					if (n.rnd.nextInt(4) == 0) {
						sound(n, s, Float.parseFloat(a[1]));
					}
				});
			}
		}

		// Small physical answers.
		wait(1, On.LAND, "dust", "a little extra dust when they land", 3, n -> Fx.puff(n.p, ParticleTypes.POOF, n.p.position(), 0.2, 2));
		Library.add(1, Kind.REACTION, "blink", "the next chest flickers as it opens", c -> {
			Triggers.attempt(c, On.OPEN, 1, 30, n -> n.p.containerMenu != n.p.inventoryMenu && n.p.containerMenu.slots.size() >= 63
					&& n.p.containerMenu.slots.stream().limit(n.p.containerMenu.slots.size() - 36).anyMatch(s -> s.hasItem()) && Items.blank(n, 3));
			return true;
		});
		wait(2, On.SLOT, "overshoot", "their next slot change goes one too far", 1, n -> {
			int slot = (n.p.getInventory().getSelectedSlot() + 1) % 9;
			n.p.getInventory().setSelectedSlot(slot);
			Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(slot));
		});
		wait(2, On.JUMP, "high", "their next jump is slightly too good", 1, n -> Fx.shove(n.p, 0, 0.12, 0));
		wait(3, On.JUMP, "sideways", "their next jump drifts to the left", 1, n -> {
			var left = n.offset(-90, 0.18, 0).subtract(n.p.position());
			Fx.shove(n.p, left.x, 0, left.z);
		});
		wait(2, On.LAND, "bounce", "they bounce, barely, when they next land", 1, n -> Fx.shove(n.p, 0, 0.16, 0));
		wait(3, On.OPEN, "shut", "the next thing they open closes itself", 1, n -> n.later(6, m -> m.p.closeContainer()));
		wait(3, On.SNEAK, "turn", "their head tilts when they next sneak", 1, n -> Fx.look(n.p, 4, 3));
		wait(3, On.HIT, "hearts", "the next thing they hit seems to like it", 1, n -> Fx.puff(n.p, ParticleTypes.HEART, n.offset(0, 2, 1.5), 0.3, 1));
		wait(4, On.HIT, "hearts always", "everything they hit for 5 minutes seems to like it", 400, n -> Fx.puff(n.p, ParticleTypes.HEART, n.offset(0, 2, 1.5), 0.3, 2));
		wait(4, On.IDLE, "count", "a tiny number appears each time they stand still", 20, n -> Fx.hint(n.p, Component.literal("" + (3 - n.p.tickCount / 400 % 3))));

		// Typing a word sets something off.
		hear(2, "lag", "a tiny stutter if they type \"lag\"", n -> Fx.look(n.p, 0.8f, 0));
		hear(2, "creeper", "a far hiss if they type \"creeper\"", n -> Fx.play(n.p, "entity.creeper.primed", n.offset(180, 10, 0), 0.4f, 1));
		hear(2, "chicken", "a cluck if they type \"chicken\"", n -> Fx.play(n.p, "entity.chicken.ambient", n.offset(180, 5, 0), 0.4f, 1));
		hear(3, "weird", "a villager agrees if they type \"weird\"", n -> Fx.play(n.p, "entity.villager.yes", n.offset(180, 3, 1), 0.6f, 1));
		hear(3, "hello", "a villager answers if they type \"hello\"", n -> Fx.play(n.p, "entity.villager.ambient", n.offset(90, 3, 1), 0.6f, 1));
		hear(3, "lol", "a witch laughs if they type \"lol\"", n -> Fx.play(n.p, "entity.witch.celebrate", n.offset(180, 8, 1), 0.5f, 1));
		hear(3, "bye", "a door closes if they type \"bye\"", n -> Fx.play(n.p, "block.wooden_door.close", n.offset(180, 5, 0), 0.7f, 1));
		hear(3, "bruh", "a cow sighs if they type \"bruh\"", n -> Fx.play(n.p, "entity.cow.ambient", n.offset(180, 4, 0), 0.6f, 0.7f));
		hear(4, "hear", "silence, then a knock, if they type \"hear\"", n -> n.later(30, m -> Fx.play(m.p, "entity.zombie.attack_wooden_door", m.offset(180, 4, 1), 0.5f, 1.8f)));
		hear(4, "who", "a villager says \"hmm\" if they type \"who\"", n -> Fx.play(n.p, "entity.villager.no", n.offset(180, 2, 1), 0.7f, 0.9f));
		hear(4, "glitch", "their screen twitches if they type \"glitch\"", n -> {
			Fx.look(n.p, 6, 2);
			n.later(3, m -> Fx.look(m.p, -6, -2));
		});
		hear(4, "mod", "a slow clap of slimes if they type \"mod\"", n -> {
			for (int i = 0; i < 4; i++) {
				n.later(1 + i * 14, m -> Fx.play(m.p, "entity.slime.squish", m.offset(180, 4, 1), 0.6f, 1));
			}
		});
	}

	private static void hear(int level, String word, String text, Consumer<Ctx> then) {
		Library.add(level, Kind.REACTION, "says " + word, text, c -> {
			Triggers.hear(c, word, 60, then);
			return true;
		});
	}
}
