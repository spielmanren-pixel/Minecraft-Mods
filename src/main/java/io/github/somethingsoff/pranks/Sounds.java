package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.world.phys.Vec3;

/** Things heard but not there. Low levels are quiet, far off, and could easily be real. */
public final class Sounds {
	private Sounds() {
	}

	/** Lines are: level | where | volume | sounds. */
	private static final String SINGLE = """
			1|behind|0.25|block.wooden_door.open block.wooden_door.close block.chest.open block.chest.close block.barrel.open block.barrel.close block.wooden_trapdoor.open block.wooden_trapdoor.close block.fence_gate.open block.fence_gate.close block.lever.click block.stone_button.click_on block.wooden_button.click_on block.wooden_pressure_plate.click_on block.stone_pressure_plate.click_on item.book.page_turn item.armor.equip_leather item.armor.equip_iron item.bundle.insert item.bundle.remove_one entity.item_frame.rotate_item entity.item.pickup block.tripwire.click_on item.spyglass.use item.shears.snip item.brush.brushing.generic entity.painting.place block.cherry_wood_door.open block.bamboo_wood_door.close block.chiseled_bookshelf.pickup
			1|far|0.5|entity.bat.ambient entity.bat.takeoff entity.fox.sniff entity.fox.ambient entity.parrot.ambient entity.rabbit.ambient entity.squid.squirt entity.frog.ambient entity.goat.ambient entity.camel.ambient entity.horse.breathe entity.donkey.ambient entity.llama.ambient entity.panda.ambient entity.dolphin.ambient entity.turtle.ambient_land entity.armadillo.ambient entity.sniffer.idle entity.allay.ambient_without_item entity.ocelot.ambient entity.polar_bear.ambient entity.villager.ambient entity.wandering_trader.ambient entity.axolotl.idle_air entity.bee.loop entity.mule.ambient entity.strider.ambient entity.happy_ghast.ambient
			1|below|0.35|block.stone.break block.stone.hit block.deepslate.hit block.deepslate.break block.gravel.break block.gravel.step block.stone.step block.deepslate.step block.pointed_dripstone.drip_water block.pointed_dripstone.drip_lava block.lava.pop block.water.ambient entity.silverfish.step entity.spider.step entity.zombie.step block.piston.extend block.piston.contract entity.minecart.riding block.amethyst_block.chime block.dripstone_block.step
			1|above|0.3|block.wood.step block.grass.step block.stone.fall block.snow.step block.wool.step block.wood.fall block.cherry_leaves.break entity.chicken.step entity.parrot.fly entity.phantom.flap block.ladder.step block.scaffolding.step block.bamboo.step block.tuff.step block.copper.step
			1|beside|0.18|entity.generic.eat entity.generic.drink entity.player.breath entity.arrow.shoot entity.fishing_bobber.throw entity.fishing_bobber.splash item.flintandsteel.use block.fire.extinguish item.bottle.fill item.bottle.empty item.bucket.fill item.bucket.empty item.lead.tied item.crossbow.loading_start block.candle.extinguish block.composter.fill block.enchantment_table.use block.brewing_stand.brew block.grindstone.use block.smithing_table.use
			2|behind|0.4|entity.item.break entity.generic.small_fall entity.player.small_fall block.iron_door.open block.iron_door.close block.shulker_box.open block.shulker_box.close block.ender_chest.open block.ender_chest.close block.anvil.use block.anvil.land block.sweet_berry_bush.pick_berries entity.sheep.shear entity.cow.milk entity.mooshroom.shear block.beehive.shear item.axe.strip item.hoe.till item.shovel.flatten item.honeycomb.wax_on block.decorated_pot.insert block.decorated_pot.shatter block.sniffer_egg.crack entity.egg.throw entity.snowball.throw entity.armor_stand.place block.glass.break entity.splash_potion.break
			2|far|0.8|entity.enderman.ambient entity.enderman.teleport entity.creeper.hurt entity.skeleton.ambient entity.witch.ambient entity.pillager.ambient entity.ravager.ambient entity.phantom.ambient entity.vex.ambient entity.husk.ambient entity.stray.ambient entity.drowned.ambient entity.zombie_villager.ambient entity.iron_golem.step entity.iron_golem.hurt block.bell.use entity.lightning_bolt.thunder entity.firework_rocket.launch entity.firework_rocket.blast_far entity.firework_rocket.twinkle_far block.note_block.harp block.note_block.bell entity.generic.explode entity.horse.gallop
			2|below|0.6|entity.tnt.primed block.chest.open block.chest.close block.wooden_door.close entity.villager.no entity.cat.ambient entity.cow.ambient entity.pig.ambient entity.chicken.ambient entity.sheep.ambient block.anvil.use block.beacon.ambient block.bell.use entity.player.attack.sweep entity.wolf.ambient entity.slime.squish block.furnace.fire_crackle item.goat_horn.sound.0 entity.piglin.admiring_item
			2|beside|0.3|entity.cat.purr entity.villager.ambient entity.villager.yes entity.panda.sneeze entity.fox.sleep entity.camel.sit entity.bat.takeoff entity.slime.jump_small entity.experience_orb.pickup entity.wolf.shake entity.frog.tongue entity.puffer_fish.blow_up block.bubble_column.bubble_pop block.honey_block.slide block.slime_block.step
			3|beside|0.5|entity.player.burp entity.arrow.hit_player entity.creeper.primed entity.player.levelup entity.panda.pre_sneeze entity.enderman.stare entity.villager.trade entity.ghast.ambient entity.warden.heartbeat entity.elder_guardian.ambient_land entity.puffer_fish.sting ui.toast.in ui.toast.out ui.button.click block.portal.trigger block.respawn_anchor.charge block.conduit.ambient.short entity.evoker.prepare_summon entity.illusioner.mirror_move entity.shulker.teleport entity.zombie.attack_wooden_door entity.allay.item_given item.trident.return item.shield.break item.totem.use
			3|far|1.5|entity.ender_dragon.growl entity.warden.nearby_close entity.ghast.warn entity.wither.ambient event.raid.horn entity.goat.screaming.ambient entity.elder_guardian.curse block.end_portal.spawn entity.ravager.roar block.conduit.deactivate block.sculk_shrieker.shriek ambient.cave
			4|beside|0.7|entity.goat.screaming.ambient entity.villager.celebrate entity.hoglin.angry entity.donkey.angry entity.fox.screech entity.sniffer.happy entity.llama.spit entity.cat.hiss entity.wandering_trader.disappeared entity.witch.celebrate entity.dolphin.play entity.parrot.imitate.creeper entity.parrot.imitate.ghast entity.parrot.imitate.witch entity.parrot.imitate.warden
			""";

	private static Vec3 where(Ctx c, String where) {
		return switch (where) {
			case "behind" -> c.offset(180 + c.between(-35, 35), c.between(4, 8), 1);
			case "far" -> c.offset(c.between(0, 359), c.between(8, 12), c.between(0, 3));
			case "below" -> c.offset(c.between(0, 359), c.between(0, 4), -c.between(4, 8));
			case "above" -> c.offset(c.between(0, 359), c.between(0, 3), c.between(4, 7));
			default -> c.offset(c.rnd.nextBoolean() ? 90 : 270, 1.5, 1.4);
		};
	}

	private static String nice(String sound) {
		String[] bits = sound.split("\\.");
		return String.join(" ", java.util.Arrays.copyOfRange(bits, Math.min(1, bits.length - 1), bits.length)).replace('_', ' ');
	}

	/** Lines are: level | name | then pairs of sound@ticks~pitch, played from one spot behind them. */
	private static final String SHORT_STORIES = """
			2|two knocks|entity.zombie.attack_wooden_door@0~1.8 entity.zombie.attack_wooden_door@8~1.8
			2|someone opens a chest, rummages, closes it|block.chest.open@0~1 item.armor.equip_leather@14~1 item.bundle.insert@24~1 block.chest.close@40~1
			2|a door opens but never closes|block.wooden_door.open@0~1 block.wood.step@10~1 block.wood.step@16~1
			2|someone jumps down from a roof|block.wood.step@0~1 block.wood.step@7~1 entity.player.small_fall@20~1 block.grass.step@30~1
			2|mining, then gravel falls|block.stone.hit@0~0.5 block.stone.hit@4~0.5 block.stone.hit@8~0.5 block.stone.break@12~0.8 block.gravel.fall@20~0.8 block.gravel.fall@24~0.8
			2|someone fishing|entity.fishing_bobber.throw@0~0.5 entity.fishing_bobber.splash@50~1 entity.fishing_bobber.retrieve@58~0.5
			2|a lever flicked on, off, on|block.lever.click@0~0.6 block.lever.click@9~0.5 block.lever.click@18~0.6
			2|someone eats three bites and stops|entity.generic.eat@0~1 entity.generic.eat@5~1 entity.generic.eat@10~1
			2|someone puts armour on|item.armor.equip_iron@0~1 item.armor.equip_iron@10~1 item.armor.equip_iron@20~1 item.armor.equip_iron@30~1
			2|a sheep gets sheared, twice|entity.sheep.shear@0~1 entity.sheep.shear@25~1
			2|a piston gets stuck|block.piston.extend@0~0.7 block.piston.extend@8~0.7 block.piston.contract@16~0.7
			2|a boat, on land|entity.boat.paddle_land@0~1 entity.boat.paddle_land@14~1 entity.boat.paddle_land@28~1
			3|a creeper changes its mind|entity.creeper.primed@0~1 block.grass.step@24~1 block.grass.step@30~1
			3|an arrow just misses|entity.arrow.shoot@0~1 entity.arrow.hit@6~1.2
			3|a chicken lays three eggs quickly|entity.chicken.egg@0~1 entity.chicken.egg@6~1.1 entity.chicken.egg@12~1.2
			3|a villager argument|entity.villager.no@0~1 entity.villager.yes@14~1 entity.villager.no@26~1 entity.villager.no@34~1.1
			3|a burp, then somebody sneaks off|entity.player.burp@0~1 block.wood.step@20~1 block.wood.step@34~1 block.wood.step@48~1
			3|an enderman checks three places|entity.enderman.teleport@0~1 entity.enderman.teleport@20~1 entity.enderman.teleport@40~1
			3|someone drops an anvil and pretends not to|block.anvil.land@0~1 block.stone.step@30~1 block.stone.step@34~1 block.stone.step@38~1
			3|glass breaks, footsteps, a door|block.glass.break@0~1 block.wood.step@12~1 block.wood.step@15~1 block.wood.step@18~1 block.wooden_door.close@26~1
			3|a cat walks across a piano|block.note_block.harp@0~0.6 block.note_block.harp@3~0.67 block.note_block.harp@7~0.6 block.note_block.harp@10~0.8 entity.cat.ambient@24~1
			3|a sneeze and a polite pause|entity.panda.pre_sneeze@0~1 entity.panda.sneeze@30~1
			4|someone copies the last knock|entity.zombie.attack_wooden_door@0~1.8 entity.zombie.attack_wooden_door@10~1.8 entity.zombie.attack_wooden_door@60~1.4 entity.zombie.attack_wooden_door@70~1.4
			4|a horse goes upstairs|entity.horse.step_wood@0~1 entity.horse.step_wood@6~1.05 entity.horse.step_wood@12~1.1 entity.horse.step_wood@18~1.15 entity.horse.breathe@30~1
			4|a llama says something about it|entity.llama.angry@0~1 entity.llama.spit@16~1 entity.villager.no@30~1
			4|a round of applause, by slimes|entity.slime.squish_small@0~1 entity.slime.squish_small@3~1.1 entity.slime.squish_small@5~0.9 entity.slime.squish_small@8~1 entity.slime.squish_small@10~1.2 entity.slime.squish_small@13~1
			""";

	/** Lines are: level | name | instrument | note:length pairs, notes counted as note block clicks. */
	private static final String FAINT = """
			one harp note, a long way off|harp|13:1
			two flute notes on the wind|flute|10:14 8:1
			a faint bell, once|bell|6:1
			a low hum that could be a tune|didgeridoo|3:16 5:16 3:1
			someone tunes one guitar string|guitar|10:14 11:14 11:1
			a chime, then the same chime, a little flat|chime|13:18 12:1
			three soft xylophone notes, going down|xylophone|15:7 11:7 8:1
			the last two notes of a song|harp|8:9 6:1
			a drum, twice, very far away|basedrum|6:12 6:1
			half a doorbell|bell|10:1
			""";
	private static final String TUNES = """
			2|Twinkle Twinkle|harp|6:6 6:6 13:6 13:6 15:6 15:6 13:12
			2|Frere Jacques|chime|6:6 8:6 10:6 6:6 6:6 8:6 10:6 6:6
			2|Greensleeves|flute|9:6 12:12 14:6 16:9 18:3 16:6 14:12
			2|Old MacDonald, without the ending|banjo|11:5 11:5 11:5 6:5 8:5 8:5 6:10
			2|London Bridge|bell|13:8 15:3 13:5 11:5 10:5 11:5 13:10
			2|Row Your Boat|guitar|6:8 6:8 6:6 8:3 10:8
			2|Mary Had a Little Lamb|xylophone|10:6 8:6 6:6 8:6 10:6 10:6 10:10
			3|Ode to Joy|bit|10:6 10:6 11:6 13:6 13:6 11:6 10:6 8:6 6:6 6:6 8:6 10:6 10:9 8:3 8:10
			3|Jingle Bells|bell|10:5 10:5 10:10 10:5 10:5 10:10 10:5 13:5 6:6 8:3 10:12
			3|Yankee Doodle|flute|6:4 6:4 8:4 10:4 6:4 10:4 8:8
			3|the Can-Can|pling|6:6 8:3 11:3 10:3 8:3 13:6 13:6 13:3 15:3 10:3 11:3
			3|Wedding March|harp|6:10 11:7 11:3 11:14 6:10 13:7 10:3 11:14
			3|a funeral march|bass|6:12 6:9 6:3 6:12 9:9 8:3 8:9 6:3 6:9 5:3 6:14
			3|Fur Elise|harp|18:4 17:4 18:4 17:4 18:4 13:4 16:4 14:4 11:10
			4|shave and a haircut, but not the last two notes|cow_bell|11:8 6:4 6:4 8:8 6:14
			4|Beethoven's Fifth|didgeridoo|13:3 13:3 13:3 9:16 11:3 11:3 11:3 8:16
			4|La Cucaracha|trumpet|6:3 6:3 6:3 11:9 15:6 6:3 6:3 6:3 11:9 15:9
			4|Happy Birthday, up to the name|harp|6:4 6:3 8:7 6:7 11:7 10:12 6:4 6:3 8:7 6:7 13:7 11:12
			""";

	/** Plays "sound@tick~pitch" steps from one spot. */
	static void story(Ctx c, String steps, float volume, Vec3 at) {
		for (String step : steps.split(" ")) {
			String[] a = step.split("[@~]");
			c.later(Integer.parseInt(a[1]) + 1, n -> Fx.play(n.p, a[0], at, volume, Float.parseFloat(a[2])));
		}
	}

	/** Every tune as {name, instrument, notes}. */
	static java.util.List<String[]> tunes() {
		return TUNES.strip().lines().map(l -> l.split("\\|")).map(a -> new String[]{a[1], a[2], a[3]}).toList();
	}

	static float pitch(int note) {
		return (float) Math.pow(2, (note - 12) / 12.0);
	}

	static void tune(Ctx c, String instrument, String notes, Vec3 at, float volume) {
		int when = 1;
		for (String note : notes.split(" ")) {
			String[] a = note.split(":");
			float pitch = (float) Math.pow(2, (Integer.parseInt(a[0]) - 12) / 12.0);
			c.later(when, n -> Fx.play(n.p, "block.note_block." + instrument, at, volume, pitch));
			when += Integer.parseInt(a[1]);
		}
	}

	public static void add() {
		for (String line : FAINT.strip().split("\n")) {
			String[] a = line.split("\\|");
			Library.add(1, Kind.MUSIC, "faint " + a[0], a[0], c -> {
				tune(c, a[1], a[2], c.offset(c.between(60, 300), 12, 2), 0.35f);
				return true;
			});
		}
		for (String line : SINGLE.strip().split("\n")) {
			String[] a = line.split("\\|");
			int level = Integer.parseInt(a[0]);
			float volume = Float.parseFloat(a[2]);
			for (String sound : a[3].split(" ")) {
				String place = switch (a[1]) {
					case "behind" -> "behind them";
					case "far" -> "in the distance";
					case "below" -> "under the floor";
					case "above" -> "overhead";
					default -> "right next to them";
				};
				Library.add(level, Kind.SOUND, a[1] + " " + sound, "a sound " + place + ": " + nice(sound), c -> {
					Fx.play(c.p, sound, where(c, a[1]), volume, 0.9f + c.rnd.nextFloat() * 0.2f);
					return true;
				});
			}
		}
		for (String line : SHORT_STORIES.strip().split("\n")) {
			String[] a = line.split("\\|");
			Library.add(Integer.parseInt(a[0]), Kind.SOUND, "story " + a[1], "sounds like: " + a[1], c -> {
				story(c, a[2], Integer.parseInt(a[0]) > 2 ? 0.8f : 0.5f, where(c, "behind"));
				return true;
			});
		}
		for (String line : TUNES.strip().split("\n")) {
			String[] a = line.split("\\|");
			int level = Integer.parseInt(a[0]);
			Library.add(level, Kind.MUSIC, a[1], a[1] + ", played far away", c -> {
				tune(c, a[2], a[3], where(c, "far"), level == 2 ? 0.7f : level == 3 ? 1 : 1.6f);
				return true;
			});
			Library.add(level == 2 ? 3 : 4, Kind.MUSIC, "underground " + a[1], a[1] + ", played under the floor", c -> {
				tune(c, a[2], a[3], where(c, "below"), 0.9f);
				return true;
			});
		}
		steps();
	}

	private static final String GROUND = "wood stone grass gravel sand snow wool metal deepslate bamboo_wood cherry_wood nether_bricks soul_sand mud copper slime_block honey_block amethyst_block netherrack moss";

	private static void steps() {
		for (String ground : GROUND.split(" ")) {
			String sound = "block." + ground + ".step";
			String name = ground.replace('_', ' ');
			Library.add(1, Kind.STEPS, "extra " + ground, "one extra footstep on " + name + " after they stop", c -> {
				io.github.somethingsoff.Triggers.arm(c, io.github.somethingsoff.Triggers.On.STOP, 1, 10,
						n -> n.later(5, m -> Fx.play(m.p, sound, m.offset(180, 2.5, 0), 0.15f, 1)));
				return true;
			});
			Library.add(2, Kind.STEPS, "pass " + ground, "someone walks past on " + name, c -> {
				int side = c.rnd.nextBoolean() ? 1 : -1;
				Vec3 from = c.offset(180 - 50 * side, 7, 0);
				Vec3 to = c.offset(180 + 50 * side, 7, 0);
				for (int i = 0; i < 9; i++) {
					Vec3 at = from.lerp(to, i / 8.0);
					c.later(1 + i * 6, n -> Fx.play(n.p, sound, at, 0.3f, 1));
				}
				return true;
			});
			Library.add(4, Kind.STEPS, "follow " + ground, "footsteps on " + name + " follow them for a minute, only while they walk", c -> {
				c.repeat(7, 1200, n -> {
					if (n.p.onGround() && n.p.getKnownMovement().horizontalDistance() > 0.05) {
						Fx.play(n.p, sound, n.offset(180, 3, 0), 0.35f, 1);
					}
					return true;
				});
				return true;
			});
		}
	}
}
