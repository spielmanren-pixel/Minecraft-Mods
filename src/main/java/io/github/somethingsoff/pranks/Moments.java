package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** One perfectly timed response, the next time they do something in particular. */
public final class Moments {
	/** when | level | text | side, distance, volume | sound@tick~pitch ... */
	private static final String TIMED = """
			SLEEP|1|the house creaks|150,6,0.4|block.wood.hit@10~0.5
			SLEEP|2|somebody else gets into bed too|100,4,0.6|block.wool.step@8~0.8 block.wool.fall@16~0.8
			SLEEP|2|three soft lullaby notes|140,7,0.5|block.note_block.harp@4~1 block.note_block.harp@14~0.84 block.note_block.harp@24~0.67
			SLEEP|3|a mosquito|90,1,0.5|entity.bee.loop@4~2
			SLEEP|3|someone whispers goodnight, in villager|170,2,0.7|entity.villager.ambient@10~0.7
			SLEEP|4|a trumpet|180,3,0.9|block.note_block.trumpet@10~0.8 block.note_block.trumpet@14~0.8 block.note_block.trumpet@18~1.2
			WAKE|1|one chicken, a little early|100,10,0.5|entity.chicken.ambient@8~0.8
			WAKE|2|an alarm clock, quickly switched off|90,4,0.5|block.note_block.bit@4~1.6 block.note_block.bit@8~1.6 block.lever.click@11~1
			WAKE|3|footsteps leave the room|160,3,0.7|block.wood.step@4~1 block.wood.step@10~1 block.wood.step@16~1 block.wooden_door.close@24~1
			WAKE|3|a big yawn that isn't theirs|160,3,0.8|entity.fox.sleep@4~0.5 entity.villager.ambient@20~0.6
			MOUNT|1|a creak|0,1,0.4|block.wood.hit@2~0.6
			MOUNT|2|a seatbelt clicks|80,1,0.5|item.armor.equip_chain@4~1.4 block.lever.click@9~1.5
			MOUNT|3|an engine starts, on the third try|0,1,0.7|block.piston.extend@4~0.5 block.piston.extend@16~0.5 block.piston.extend@28~0.5 block.piston.contract@31~0.7 block.piston.extend@34~0.9 block.piston.contract@37~1.1
			MOUNT|3|a llama objects|180,3,0.7|entity.llama.angry@6~1
			DISMOUNT|2|a car door shuts|90,2,0.6|block.iron_door.close@4~1.4
			DISMOUNT|3|two beeps, as if it's now locked|90,2,0.6|block.note_block.bit@8~1.8 block.note_block.bit@12~1.8
			LEVEL_UP|1|the level-up sound, very slightly flat|0,1,0.4|entity.player.levelup@8~0.94
			LEVEL_UP|2|a second, smaller level-up|160,4,0.5|entity.player.levelup@16~1.5
			LEVEL_UP|3|one person claps, slowly|170,4,0.7|entity.slime.squish_small@10~1 entity.slime.squish_small@26~1 entity.slime.squish_small@42~1
			LEVEL_UP|3|a disappointed trombone|180,4,0.7|block.note_block.didgeridoo@12~1 block.note_block.didgeridoo@20~0.94 block.note_block.didgeridoo@28~0.89 block.note_block.didgeridoo@36~0.8
			LOW|2|a heartbeat|0,1,0.6|entity.warden.heartbeat@2~1 entity.warden.heartbeat@22~1 entity.warden.heartbeat@42~1
			LOW|3|a vulture, or a parrot trying its best|0,8,0.7|entity.parrot.ambient@10~0.6 entity.parrot.ambient@30~0.6
			LOW|3|the kettle goes on, unhelpfully|150,4,0.6|entity.generic.splash@6~1.6 block.fire.extinguish@30~1.8
			DROP|1|the item lands twice|10,2,0.3|block.wool.fall@10~1.2
			DROP|2|something heavier than that lands|10,3,0.5|block.anvil.land@9~1.6
			DROP|3|someone picks something up, just out of sight|150,4,0.7|entity.item.pickup@14~1 block.grass.step@20~1 block.grass.step@24~1
			DROP|3|it seems to land in deep water|10,3,0.7|entity.generic.splash@9~1.2
			DROP|4|it seems to hit a cat|10,3,0.8|entity.cat.hurt@10~1
			KILL|1|a faint sigh|160,5,0.4|entity.villager.no@12~0.7
			KILL|2|a cash register|170,3,0.5|block.note_block.bell@6~1.8 entity.experience_orb.pickup@9~1
			KILL|3|a small crowd goes "ooh"|180,7,0.7|entity.villager.ambient@8~1 entity.villager.ambient@9~0.8 entity.villager.ambient@10~1.2
			KILL|3|a referee's whistle|160,5,0.7|block.note_block.flute@6~2 block.note_block.flute@9~2
			DIVE|2|a submarine ping|60,9,0.6|block.note_block.pling@14~1.6 block.note_block.pling@24~1.6
			DIVE|3|two notes, from below, that get faster|0,7,0.8|block.note_block.bass@20~0.6 block.note_block.bass@30~0.63 block.note_block.bass@46~0.6 block.note_block.bass@53~0.63 block.note_block.bass@64~0.6 block.note_block.bass@68~0.63
			SURFACE|1|a second splash, not theirs|140,6,0.4|entity.generic.splash@12~1
			SURFACE|3|a deep breath that isn't theirs|170,2,0.7|entity.player.breath@16~0.8
			NIGHT|2|a bell, once|100,11,0.6|block.bell.use@6~0.6
			NIGHT|3|a door is locked, somewhere|140,7,0.7|block.wooden_door.close@8~1 block.iron_trapdoor.close@20~1.6
			DAWN|2|a rooster, pitched wrong|100,11,0.7|entity.chicken.ambient@6~0.5 entity.chicken.ambient@13~0.8
			DAWN|3|somebody opens the curtains|170,3,0.6|item.armor.equip_leather@6~0.8 item.armor.equip_leather@12~0.9
			RAIN|2|someone says "oh no", in villager|150,7,0.6|entity.villager.no@20~1
			RAIN|3|every window nearby is shut in turn|120,7,0.7|block.wooden_trapdoor.close@10~1 block.wooden_trapdoor.close@20~1 block.wooden_trapdoor.close@29~1.1
			TRAVEL|2|an announcement chime|0,5,0.6|block.note_block.chime@30~1 block.note_block.chime@38~0.8 block.note_block.chime@46~0.67
			TRAVEL|3|the portal burps|180,3,0.8|entity.player.burp@24~0.6
			CAVE|1|a loose stone|150,8,0.4|block.stone.hit@10~1.5 block.stone.hit@15~1.6
			CAVE|2|an echo of their own footsteps, late|180,7,0.5|block.stone.step@12~0.8 block.stone.step@18~0.8 block.stone.step@24~0.8
			CAVE|3|somebody down there shuts a door|60,9,0.8|block.wooden_door.close@16~0.8
			CRAFT|1|an extra bit of hammering|90,3,0.3|block.wood.hit@6~1.2 block.wood.hit@11~1.2
			CRAFT|3|a drum roll|170,3,0.6|block.note_block.snare@4~1 block.note_block.snare@6~1 block.note_block.snare@8~1 block.note_block.snare@10~1 block.note_block.snare@12~1 block.note_block.snare@14~1
			FURNACE|2|a sniff, as if checking if dinner's ready|170,2,0.5|entity.fox.sniff@8~1
			FURNACE|3|a smoke alarm|0,5,0.6|block.note_block.pling@10~2 block.note_block.pling@14~2 block.note_block.pling@18~2
			TRADE|2|another villager disagrees with the price|150,5,0.6|entity.villager.no@14~1.2
			TRADE|3|a gasp from the villagers|0,5,0.8|entity.villager.hurt@8~1.4
			TRADE|4|a slow, sarcastic celebration|180,4,0.8|entity.villager.celebrate@8~0.6
			ORE|1|a tiny extra sparkle|0,1,0.4|block.amethyst_block.chime@4~1.5
			ORE|2|another pickaxe answers|150,9,0.6|block.stone.hit@16~0.6 block.stone.hit@22~0.6 block.stone.break@28~0.8
			ORE|3|a jackpot|0,4,0.6|block.note_block.bell@4~1 block.note_block.bell@6~1.25 block.note_block.bell@8~1.5 block.note_block.bell@10~2 entity.experience_orb.pickup@12~1
			ORE|4|a voice in the wall says no|180,2,0.9|entity.villager.no@6~0.5
			LOG|1|a bird leaves the tree|0,7,0.4|entity.parrot.fly@6~1
			LOG|2|the tree groans|0,3,0.6|block.wooden_door.open@6~0.5
			LOG|3|the next tree along says no|90,8,0.8|entity.villager.no@10~0.6
			LOG|3|"timber", in goat|170,8,0.8|entity.goat.screaming.ambient@6~0.8
			""";

	private Moments() {
	}

	private static void moment(On on, int level, String id, String text, Consumer<Ctx> then) {
		Library.add(level, Kind.MOMENT, on + " " + id, "next time they " + on.text + ": " + text, c -> {
			Triggers.arm(c, on, 1, 45, then);
			return true;
		});
	}

	/** Like {@link #moment}, but if there's no room for it, or no sky to see it in, it waits for the next time. */
	private static void maybe(On on, int level, String id, String text, Predicate<Ctx> then) {
		Library.add(level, Kind.MOMENT, on + " " + id, "next time they " + on.text + ": " + text, c -> {
			Triggers.attempt(c, on, 1, 45, then);
			return true;
		});
	}

	private static void toast(On on, int level, String icon, String words) {
		moment(on, level, "toast " + words, "an advancement pops up, \"" + words + "\"", n -> Fx.toast(n, Fx.item(icon), words, AdvancementType.TASK));
	}

	public static void add() {
		for (String line : TIMED.strip().split("\n")) {
			String[] a = line.split("\\|");
			String[] at = a[3].split(",");
			moment(On.valueOf(a[0]), Integer.parseInt(a[1]), a[2], a[2],
					n -> Sounds.story(n, a[4], Float.parseFloat(at[2]), n.offset(Double.parseDouble(at[0]) * (n.rnd.nextBoolean() ? 1 : -1), Double.parseDouble(at[1]), 1)));
		}
		toast(On.SLEEP, 4, "red_bed", "Horizontal");
		toast(On.WAKE, 4, "clock", "Vertical Again");
		toast(On.MOUNT, 4, "saddle", "Sitting Down");
		toast(On.LEVEL_UP, 4, "experience_bottle", "Slightly Better");
		toast(On.LOW, 4, "beetroot", "Ow");
		toast(On.DROP, 4, "hopper", "Litterbug");
		toast(On.DIVE, 4, "kelp", "Wet");
		toast(On.TRAVEL, 4, "map", "Somewhere Else");
		toast(On.CRAFT, 4, "crafting_table", "A Table");
		toast(On.ORE, 4, "stone_pickaxe", "Taking What Isn't Yours");
		toast(On.LOG, 4, "oak_log", "He Had a Family");
		toast(On.TRADE, 4, "emerald", "Overpaid");

		maybe(On.SLEEP, 4, "watcher", "a villager is standing at the end of the bed", n -> {
			Vec3 at = n.standing(0, 180, 2, 4);
			return at != null && Fx.ghost(n, Fx.mob("villager"), at, 160, 0.5, true, e -> {
			}) != null;
		});
		maybe(On.WAKE, 3, "watched", "a chicken is standing by the bed. It leaves when noticed", n -> {
			Vec3 at = n.standing(0, 180, 3, 5);
			return at != null && Fx.ghost(n, Fx.mob("chicken"), at, 300, 2, true, e -> {
			}) != null;
		});
		maybe(On.WAKE, 4, "still night", "it still looks like night for ten seconds after they wake up", n -> {
			if (!Skies.SKY.test(n)) {
				return false;
			}
			Fx.sky(n.p, 14000);
			n.undo(200, m -> Fx.realSky(m.p));
			return true;
		});
		maybe(On.WAKE, 3, "slept in", "the sun is already going down when they wake up, for five seconds", n -> {
			if (!Skies.SKY.test(n)) {
				return false;
			}
			Fx.sky(n.p, 11500);
			n.undo(100, m -> Fx.realSky(m.p));
			return true;
		});
		moment(On.KILL, 4, "ghost", "whatever it was floats up towards the sky", n -> {
			Vec3 at = n.offset(0, 4, 0);
			var e = Fx.ghost(n, Fx.mob("allay"), at, 140, 0, false, x -> {
			});
			if (e != null) {
				java.util.List<Vec3> path = new java.util.ArrayList<>();
				for (int i = 0; i < 60; i++) {
					path.add(at.add(0, i * 0.2, 0));
				}
				Fx.walk(n, e, path, 2, false);
			}
		});
		maybe(On.KILL, 3, "witness", "a cow in the distance saw the whole thing", n -> {
			Vec3 at = n.standing(0, 50, 14, 20);
			return at != null && Fx.ghost(n, Fx.mob("cow"), at, 500, 9, true, e -> {
			}) != null;
		});
		moment(On.LOW, 3, "red", "the edge of the screen pulses with a heartbeat", n -> {
			for (int i = 0; i < 4; i++) {
				n.later(1 + i * 24, m -> Fx.play(m.p, "entity.warden.heartbeat", m.p.position(), 0.8f, 1));
			}
		});
		moment(On.TRAVEL, 5, "welcome", "a big title welcomes them, to the wrong place", n -> Fx.title(n.p, Component.literal("Welcome to Swindon"), Component.literal("Please drive carefully"), 60));
		maybe(On.TRAVEL, 3, "cold", "it seems to be raining when they arrive", n -> {
			if (!Skies.DRY.test(n)) {
				return false;
			}
			Fx.rain(n.p, 1, 0);
			n.undo(300, m -> Fx.realRain(m.p));
			return true;
		});
		moment(On.LEVEL_UP, 3, "taken back", "the level they just gained disappears for a few seconds", n -> {
			Fx.send(n.p, new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(n.p.experienceProgress, n.p.totalExperience, Math.max(0, n.p.experienceLevel - 1)));
			n.undo(100, m -> Fx.realXp(m.p));
		});
		moment(On.DROP, 4, "comes back", "what they threw slides slowly back towards them", n -> {
			Vec3 from = n.floor(n.offset(0, 6, 0));
			if (from == null || n.p.getInventory().getItem(0).isEmpty()) {
				return;
			}
			var item = n.p.getInventory().getItem(0).copyWithCount(1);
			var e = Fx.ghost(n, Fx.mob("item"), from, 200, 1.2, false, x -> ((net.minecraft.world.entity.item.ItemEntity) x).setItem(item));
			if (e != null) {
				Fx.walk(n, e, n.path(from, n.p.position(), 0.07), 2, false);
			}
		});
		maybe(On.LOG, 4, "tree gone", "the leaves above vanish for two seconds", n -> {
			var leaves = n.findAll(s -> s.is(net.minecraft.tags.BlockTags.LEAVES));
			if (n.seen(s -> s.is(net.minecraft.tags.BlockTags.LEAVES)).isEmpty()) {
				return false;
			}
			leaves.stream().limit(300).forEach(pos -> Fx.fakeBlock(n, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 40, false));
			return true;
		});
		moment(On.ORE, 4, "it was dirt", "what they mined seems to turn into dirt in their hand for a moment", n ->
				Fx.fakeItem(n, n.p.getInventory().getSelectedSlot(), 30, s -> new net.minecraft.world.item.ItemStack(Fx.item("dirt"))));
	}
}
