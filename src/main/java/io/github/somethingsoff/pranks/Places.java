package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Things that only make sense, or only make no sense, in one sort of place. */
public final class Places {
	/** Lets the tests try all of these without building every place. */
	public static boolean anywhere;

	/** What counts as each place. */
	public static final Map<String, Predicate<Ctx>> WHERE = Map.ofEntries(
			Map.entry("cave", c -> Triggers.deep(c.p)),
			Map.entry("nether", c -> c.level.dimension() == Level.NETHER),
			Map.entry("end", c -> c.level.dimension() == Level.END),
			Map.entry("water", c -> c.p.isUnderWater()),
			Map.entry("night", c -> c.level.dimension() == Level.OVERWORLD && c.level.isDarkOutside() && c.level.canSeeSky(c.p.blockPosition())),
			Map.entry("rain", c -> c.level.isRainingAt(c.p.blockPosition().above())),
			Map.entry("high", c -> c.p.getY() > 120 && c.level.canSeeSky(c.p.blockPosition())),
			Map.entry("riding", c -> c.p.isPassenger()),
			Map.entry("furnace", c -> !c.findAll(s -> s.is(Blocks.FURNACE) || s.is(Blocks.SMOKER) || s.is(Blocks.BLAST_FURNACE)).isEmpty()),
			Map.entry("farm", c -> c.findAll(s -> s.is(BlockTags.CROPS)).size() > 4),
			Map.entry("forest", c -> c.level.canSeeSky(c.p.blockPosition().above(20)) && c.findAll(s -> s.is(BlockTags.LEAVES)).size() > 25),
			Map.entry("desert", c -> c.findAll(s -> s.is(BlockTags.SAND)).size() > 60),
			Map.entry("village", c -> c.around(Villager.class, 24, v -> true).size() > 1),
			Map.entry("home", c -> !c.findAll(s -> s.is(BlockTags.BEDS)).isEmpty() && !c.level.canSeeSky(c.p.blockPosition().above())),
			Map.entry("library", c -> c.findAll(s -> s.is(Blocks.BOOKSHELF)).size() > 3));

	private static final Map<String, String> NAMES = Map.ofEntries(Map.entry("cave", "in a cave"), Map.entry("nether", "in the Nether"), Map.entry("end", "in the End"),
			Map.entry("water", "underwater"), Map.entry("night", "outside at night"), Map.entry("rain", "in the rain"), Map.entry("high", "high up"), Map.entry("riding", "while riding"),
			Map.entry("furnace", "near a furnace"), Map.entry("farm", "near crops"), Map.entry("forest", "in a forest"), Map.entry("desert", "in the desert"),
			Map.entry("village", "in a village"), Map.entry("home", "at home"), Map.entry("library", "near bookshelves"));

	/** place | level | what it sounds like | side, distance, volume | sound@tick~pitch ... */
	private static final String SOUNDS = """
			cave|1|a pebble rolls, far off|150,10,0.4|block.stone.hit@0~1.4 block.stone.hit@5~1.5 block.stone.hit@8~1.6 block.stone.hit@10~1.7
			cave|2|someone else is mining, behind the wall|120,9,0.6|block.stone.hit@0~0.5 block.stone.hit@5~0.5 block.stone.hit@10~0.5 block.stone.hit@15~0.5 block.stone.break@20~0.8
			cave|2|the other miner stops when they stop to listen|120,9,0.6|block.deepslate.hit@0~0.5 block.deepslate.hit@5~0.5 block.deepslate.hit@10~0.5 block.deepslate.break@15~0.8 block.deepslate.hit@60~0.5
			cave|3|a door opens, in a cave with no doors|160,8,0.8|block.wooden_door.open@0~1 block.wood.step@14~1 block.wood.step@21~1 block.wooden_door.close@34~1
			cave|3|somebody strikes gold and is pleased|140,9,0.8|block.deepslate.break@0~0.8 entity.item.pickup@8~1 entity.villager.celebrate@20~1
			cave|2|a minecart goes by, on tracks nobody laid|100,10,0.5|entity.minecart.riding@0~1
			cave|2|drips fall in time with each other|60,6,0.8|block.pointed_dripstone.drip_water@0~1 block.pointed_dripstone.drip_water@10~1 block.pointed_dripstone.drip_water@20~1 block.pointed_dripstone.drip_water@25~1.2 block.pointed_dripstone.drip_water@30~1.2
			cave|4|a doorbell|180,6,0.9|block.note_block.bell@0~1 block.note_block.bell@10~0.79
			nether|2|a cow, which can't be right|130,10,0.5|entity.cow.ambient@0~1
			nether|2|gentle rain|0,4,0.4|weather.rain@0~1 weather.rain@20~1 weather.rain@40~1
			nether|3|birdsong|50,8,0.7|entity.parrot.ambient@0~1.2 entity.parrot.ambient@18~1.3 entity.parrot.ambient@30~1.2
			nether|3|ice cubes in a glass|170,3,0.6|block.glass.hit@0~1.8 block.glass.hit@4~2 block.glass.hit@7~1.7 entity.generic.drink@24~1
			nether|1|one splash, somewhere below|0,8,0.4|entity.generic.splash@0~1
			nether|4|a very polite sheep|180,4,0.9|entity.sheep.ambient@0~1 entity.sheep.ambient@30~1.1 entity.villager.yes@50~1
			end|2|a rooster at dawn, where there is no dawn|80,10,0.7|entity.chicken.ambient@0~0.6 entity.chicken.ambient@8~0.9
			end|3|a wooden door, very far from any door|160,9,0.9|block.wooden_door.open@0~1 block.wooden_door.close@40~1
			end|2|wind chimes|40,8,0.6|block.amethyst_block.chime@0~1 block.amethyst_block.chime@7~1.3 block.amethyst_block.chime@16~0.9
			end|4|an enderman trips over|180,6,0.9|entity.enderman.ambient@0~1 entity.generic.small_fall@12~1 entity.enderman.hurt@14~1
			water|2|a campfire crackles|120,5,0.6|block.campfire.crackle@0~1 block.campfire.crackle@20~1
			water|3|a cat, underwater|170,5,0.7|entity.cat.ambient@0~0.8
			water|1|a bubble pops right by their ear|100,1.5,0.4|block.bubble_column.bubble_pop@0~1
			water|3|someone knocks, underwater|180,5,0.8|entity.zombie.attack_wooden_door@0~0.7 entity.zombie.attack_wooden_door@9~0.7 entity.zombie.attack_wooden_door@18~0.7
			water|4|a phone rings on the sea bed|140,6,0.9|block.note_block.bit@0~1.4 block.note_block.bit@3~1.2 block.note_block.bit@6~1.4 block.note_block.bit@9~1.2 block.note_block.bit@40~1.4 block.note_block.bit@43~1.2 block.note_block.bit@46~1.4
			night|1|an owl, or something doing an owl|60,10,0.4|block.note_block.flute@0~0.7 block.note_block.flute@8~0.6
			night|2|a lullaby, three notes long|100,10,0.6|block.note_block.harp@0~1 block.note_block.harp@10~0.84 block.note_block.harp@20~0.67
			night|2|somebody snores|140,7,0.5|entity.fox.sleep@0~0.6 entity.fox.sleep@50~0.6 entity.fox.sleep@100~0.6
			night|3|sheep are counted, out loud|100,9,0.6|entity.sheep.ambient@0~1 entity.sheep.ambient@30~1 entity.sheep.ambient@60~1 entity.sheep.ambient@90~1 entity.villager.yes@110~0.8
			night|3|the zombies are having a disagreement|150,11,0.8|entity.zombie.ambient@0~1 entity.zombie.ambient@18~1.4 entity.zombie.hurt@30~1 entity.zombie.ambient@44~0.8
			night|4|a creeper sneezes|180,7,0.9|entity.creeper.primed@0~1.6 entity.panda.sneeze@14~1
			rain|1|one drip lands on something metal|80,4,0.4|block.metal.hit@0~1.6
			rain|2|the rain plays a scale|0,6,0.5|block.note_block.xylophone@0~0.6 block.note_block.xylophone@5~0.67 block.note_block.xylophone@10~0.75 block.note_block.xylophone@15~0.8 block.note_block.xylophone@20~0.9
			rain|3|an umbrella opens|170,3,0.7|item.armor.equip_elytra@0~1.2
			rain|3|someone splashes past, laughing|140,7,0.7|entity.generic.splash@0~1.3 entity.generic.splash@8~1.3 entity.generic.splash@16~1.3 entity.witch.celebrate@22~1.4
			high|2|a gust, and something small falling|30,8,0.5|entity.phantom.flap@0~0.7 entity.item.break@40~1.4
			high|3|a cow goes past, at this height|90,8,0.8|entity.cow.ambient@0~1 entity.cow.ambient@30~0.9
			high|3|someone far below shouts up|0,11,0.8|entity.villager.no@0~1.2 entity.villager.no@14~1.2
			riding|1|a small squeak from whatever they're riding|0,1,0.3|entity.bat.ambient@0~0.8
			riding|3|a second set of hooves|170,6,0.6|entity.horse.gallop@0~1 entity.horse.gallop@6~1 entity.horse.gallop@12~1 entity.horse.gallop@18~1 entity.horse.gallop@24~1
			riding|3|a car horn, more or less|180,5,0.8|block.note_block.bass@0~1.4 block.note_block.bass@5~1.4
			furnace|1|something sizzles that shouldn't|0,3,0.3|block.fire.extinguish@0~1.8
			furnace|2|the furnace clears its throat|90,3,0.5|block.furnace.fire_crackle@0~0.6 entity.villager.ambient@14~0.6
			furnace|3|an oven timer goes off|90,4,0.8|block.note_block.bell@0~1.6 block.note_block.bell@6~1.6 block.note_block.bell@12~1.6
			farm|1|the crops rustle in no wind|60,5,0.4|block.crop.break@0~1.3
			farm|2|something small is eating the crops|100,6,0.6|entity.rabbit.ambient@0~1 entity.generic.eat@8~1.3 entity.generic.eat@14~1.3 entity.generic.eat@20~1.3
			farm|3|a tractor, or near enough|140,10,0.8|block.piston.extend@0~0.6 block.piston.contract@4~0.6 block.piston.extend@8~0.6 block.piston.contract@12~0.6 block.piston.extend@16~0.6 block.piston.contract@20~0.6
			forest|1|a twig snaps|150,8,0.4|block.wood.break@0~1.8
			forest|2|an axe, then a long creak, then nothing|120,11,0.7|block.wood.hit@0~0.6 block.wood.hit@10~0.6 block.wood.hit@20~0.6 block.wooden_door.open@34~0.5
			forest|3|the tree lands|120,11,1|block.wood.hit@0~0.6 block.wood.hit@10~0.6 block.wooden_door.open@24~0.5 block.wood.fall@50~0.5 entity.generic.big_fall@50~0.6 entity.villager.celebrate@66~1
			forest|3|two parrots gossip|40,8,0.7|entity.parrot.ambient@0~1.2 entity.parrot.ambient@12~0.8 entity.parrot.ambient@20~1.2 entity.villager.ambient@34~1.5
			desert|2|waves on a beach|60,10,0.6|entity.generic.splash@0~0.5 entity.generic.splash@34~0.5 entity.generic.splash@68~0.5
			desert|1|sand shifts under nothing|150,6,0.4|block.sand.fall@0~0.8
			desert|3|an ice cream van|100,11,0.9|block.note_block.chime@0~1 block.note_block.chime@5~1 block.note_block.chime@10~1.5 block.note_block.chime@15~1.5 block.note_block.chime@20~1.7 block.note_block.chime@25~1.7 block.note_block.chime@30~1.5
			village|2|the villagers all hum at once|0,6,0.6|entity.villager.ambient@0~1 entity.villager.ambient@1~0.8 entity.villager.ambient@2~1.2 entity.villager.ambient@3~0.9
			village|3|the villagers discuss them|0,7,0.7|entity.villager.ambient@0~1 entity.villager.no@16~1 entity.villager.ambient@30~1.2 entity.villager.yes@44~0.9 entity.villager.no@56~1
			village|4|a round of applause from the houses|0,8,0.9|entity.villager.celebrate@0~1 entity.villager.celebrate@5~1.2 entity.villager.celebrate@9~0.8 entity.villager.celebrate@14~1.1
			home|1|the house settles|150,6,0.4|block.wood.hit@0~0.5
			home|2|someone walks about upstairs|10,5,0.5|block.wood.step@0~0.8 block.wood.step@8~0.8 block.wood.step@16~0.8 block.wood.step@24~0.8 block.wood.step@40~0.8
			home|2|a tap drips in the kitchen they don't have|80,6,0.7|block.pointed_dripstone.drip_water@0~1 block.pointed_dripstone.drip_water@30~1 block.pointed_dripstone.drip_water@60~1
			home|3|somebody comes in, wipes their feet and goes out again|160,5,0.8|block.wooden_door.open@0~1 block.gravel.step@8~1 block.gravel.step@12~1 block.gravel.step@16~1 block.gravel.step@20~1 block.wooden_door.close@34~1
			home|3|furniture is dragged across the floor above|0,6,0.8|block.grindstone.use@0~0.5 block.wood.step@30~0.7 block.grindstone.use@40~0.5
			home|4|a full washing machine cycle|120,5,0.7|block.piston.extend@0~0.7 entity.generic.splash@6~1 block.piston.contract@12~0.7 entity.generic.splash@18~1 block.piston.extend@22~0.9 block.piston.contract@26~1 block.piston.extend@29~1.2 block.piston.contract@32~1.4 block.note_block.bell@50~1.2
			library|1|a page turns|120,3,0.4|item.book.page_turn@0~1
			library|2|someone is reading very quickly|120,4,0.6|item.book.page_turn@0~1 item.book.page_turn@6~1 item.book.page_turn@12~1.1 item.book.page_turn@17~1.1 item.book.page_turn@21~1.2
			library|3|shh|170,3,0.8|entity.creeper.primed@0~2
			""";

	private Places() {
	}

	private static void place(String where, int level, String id, String text, Predicate<Ctx> act) {
		var here = WHERE.get(where);
		Library.add(level, Kind.PLACE, where + " " + id, NAMES.get(where) + ": " + text, c -> (anywhere || here.test(c)) && act.test(c));
	}

	private static boolean ghost(Ctx c, String mob, double spread, int near, int far, int ticks) {
		Vec3 at = c.standing(0, spread, near, far);
		return at != null && Fx.ghost(c, Fx.mob(mob), at, ticks, near * 0.6, true, e -> {
		}) != null;
	}

	private static boolean fake(Ctx c, String block, int near, int far) {
		Vec3 at = c.standing(0, 70, near, far);
		if (at == null || !c.level.getBlockState(BlockPos.containing(at)).isAir()) {
			return false;
		}
		Fx.fakeBlock(c, BlockPos.containing(at), Fx.block(block).defaultBlockState(), 1200, true);
		return true;
	}

	public static void add() {
		for (String line : SOUNDS.strip().split("\n")) {
			String[] a = line.split("\\|");
			String[] at = a[3].split(",");
			place(a[0], Integer.parseInt(a[1]), a[2], a[2], c -> {
				double up = a[2].contains("below") ? -4 : a[2].contains("upstairs") || a[2].contains("above") ? 4 : 1;
				Sounds.story(c, a[4], Float.parseFloat(at[2]), c.offset(Double.parseDouble(at[0]) * (c.rnd.nextBoolean() ? 1 : -1), Double.parseDouble(at[1]), up));
				return true;
			});
		}
		// place : level : mob, seen where it has no business being.
		for (String s : ("cave:3:cow cave:3:chicken cave:4:horse cave:3:wandering_trader cave:4:snow_golem nether:3:sheep nether:2:chicken nether:4:polar_bear nether:4:snow_golem nether:3:villager "
				+ "end:3:pig end:4:cow end:3:chicken end:4:villager night:3:bee night:2:cat night:3:villager rain:3:blaze rain:2:frog high:3:chicken high:4:goat desert:3:frog desert:4:polar_bear "
				+ "forest:2:fox forest:3:piglin forest:3:dolphin farm:2:rabbit farm:3:panda village:2:cat village:4:evoker home:4:cow home:3:chicken home:4:villager library:3:cat library:4:zombie_villager").split(" ")) {
			String[] a = s.split(":");
			boolean inside = a[0].equals("home") || a[0].equals("library") || a[0].equals("cave");
			place(a[0], Integer.parseInt(a[1]), "seen " + a[2], "a " + a[2].replace('_', ' ') + " that isn't there watches them",
					c -> ghost(c, a[2], 55, inside ? 5 : 13, inside ? 12 : 22, 700));
		}
		// place : level : block that shouldn't be there.
		for (String s : ("cave:2:torch cave:3:crafting_table cave:3:poppy cave:4:cake cave:3:lantern nether:3:poppy nether:3:snow nether:4:sea_pickle nether:2:brown_mushroom end:3:dandelion end:4:oak_sapling "
				+ "desert:3:snow desert:3:lily_of_the_valley desert:2:cactus forest:2:mossy_cobblestone forest:3:jukebox night:3:lantern night:3:candle farm:2:pumpkin farm:3:hay_block farm:4:carved_pumpkin "
				+ "home:2:flower_pot home:3:cobweb home:3:white_carpet library:2:lectern library:3:bookshelf high:3:short_grass high:4:chest village:3:bell village:4:red_carpet rain:2:brown_mushroom").split(" ")) {
			String[] a = s.split(":");
			boolean inside = a[0].equals("home") || a[0].equals("library") || a[0].equals("cave");
			place(a[0], Integer.parseInt(a[1]), "found " + a[2], "a " + a[2].replace('_', ' ') + " where nobody put one, until they get close", c -> fake(c, a[2], inside ? 4 : 7, inside ? 10 : 14));
		}
		place("cave", 4, "torch trail", "torches lead off into the dark, one lighting after another", c -> {
			Vec3 from = c.standing(0, 40, 4, 6);
			var path = from == null ? null : c.path(from, from.add(from.subtract(c.p.position()).normalize().scale(14)), 1);
			if (path == null || path.size() < 5) {
				return false;
			}
			for (int i = 0; i < path.size(); i += 3) {
				BlockPos pos = BlockPos.containing(path.get(i));
				c.later(1 + i * 8, n -> {
					if (n.level.getBlockState(pos).isAir()) {
						Fx.fakeBlock(n, pos, Blocks.TORCH.defaultBlockState(), 900, true);
						Fx.play(n.p, "block.wood.place", Vec3.atCenterOf(pos), 0.8f, 1);
					}
				});
			}
			return true;
		});
		place("night", 4, "extra dawn", "the sun comes up for four seconds, then changes its mind", c -> {
			Fx.sky(c.p, 24000 - c.level.getDefaultClockTime() % 24000);
			c.undo(80, n -> Fx.realSky(n.p));
			return true;
		});
		place("night", 2, "early dawn", "the night is an hour further on than it was, for a minute", c -> {
			Fx.sky(c.p, 1000);
			c.undo(1200, n -> Fx.realSky(n.p));
			return true;
		});
		place("rain", 3, "skips them", "the rain stops for ten seconds, only for them", c -> {
			Fx.rain(c.p, 0, 0);
			c.undo(200, n -> Fx.realRain(n.p));
			return true;
		});
		place("rain", 4, "falls up", "splashes rise off the ground around them for ten seconds", c -> {
			c.repeat(2, 200, n -> {
				Vec3 at = n.offset(n.between(-60, 60), n.between(3, 8), 0.2);
				Fx.puff(n.p, net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, at.add(0, n.rnd.nextDouble() * 2, 0), 0.2, 3);
				return true;
			});
			return true;
		});
		place("farm", 3, "crops shrink", "all the crops look freshly planted until they get close", c -> {
			var crops = c.seen(s -> s.getBlock() instanceof net.minecraft.world.level.block.CropBlock && s != s.getBlock().defaultBlockState());
			crops.stream().limit(80).forEach(pos -> Fx.fakeBlock(c, pos, c.level.getBlockState(pos).getBlock().defaultBlockState(), 900, true));
			return !crops.isEmpty();
		});
		place("forest", 4, "leaves gone", "every leaf nearby disappears for a second", c -> {
			var leaves = c.findAll(s -> s.is(BlockTags.LEAVES));
			if (leaves.size() < 11 || c.onScreen(c.seen(s -> s.is(BlockTags.LEAVES))).size() < 5) {
				return false;
			}
			leaves.stream().limit(400).forEach(pos -> Fx.fakeBlock(c, pos, Blocks.AIR.defaultBlockState(), 20, false));
			return true;
		});
		place("forest", 3, "cherry", "a few leaves nearby turn pink", c -> {
			var leaves = c.seen(s -> s.is(BlockTags.LEAVES));
			if (leaves.isEmpty()) {
				return false;
			}
			for (int i = 0; i < 12 && !leaves.isEmpty(); i++) {
				Fx.fakeBlock(c, leaves.remove(c.rnd.nextInt(leaves.size())), Blocks.CHERRY_LEAVES.defaultBlockState(), 900, true);
			}
			return true;
		});
		place("village", 3, "all look", "every villager turns to look at them, then goes back to normal", c -> {
			var all = c.watched(Villager.class, 24, v -> true);
			if (c.one(all, true) == null) {
				return false;
			}
			c.repeat(4, 80, n -> {
				all.stream().filter(Entity::isAlive).forEach(v -> {
					float body = v.getYRot(), head = v.getYHeadRot(), pitch = v.getXRot();
					Fx.face(v, n.p.getEyePosition());
					Fx.turn(n.p, v);
					v.setYRot(body);
					v.setYHeadRot(head);
					v.setXRot(pitch);
				});
				return true;
			});
			return true;
		});
		place("village", 3, "discount", "a villager is called \"50% Off\"", c -> {
			var all = c.watched(Villager.class, 24, v -> !v.hasCustomName());
			return !all.isEmpty() && Fx.disguise(c, c.one(all, false), 900, e -> {
				e.setCustomName(net.minecraft.network.chat.Component.literal("50% Off"));
				e.setCustomNameVisible(true);
			});
		});
		place("water", 3, "chicken swims", "a chicken swims past, below the surface", c -> {
			Vec3 from = c.offset(-50, 9, 1), to = c.offset(50, 9, 0);
			if (!c.mostly(List.of(from, from.lerp(to, 0.25), from.lerp(to, 0.5), from.lerp(to, 0.75), to), 0.6)) {
				return false;
			}
			Entity e = Fx.ghost(c, Fx.mob("chicken"), from, 260, 2, false, x -> {
			});
			java.util.List<Vec3> path = new java.util.ArrayList<>();
			for (int i = 0; i <= 100; i++) {
				path.add(from.lerp(to, i / 100.0));
			}
			if (e != null) {
				Fx.walk(c, e, path, 2, false);
			}
			return e != null;
		});
		place("high", 3, "cow glides", "a cow drifts past, level with them", c -> {
			Vec3 from = c.offset(-50, 16, 0), to = c.offset(50, 16, 2);
			if (!c.mostly(List.of(from, from.lerp(to, 0.25), from.lerp(to, 0.5), from.lerp(to, 0.75), to), 0.6)) {
				return false;
			}
			Entity e = Fx.ghost(c, Fx.mob("cow"), from, 320, 2, false, x -> {
			});
			java.util.List<Vec3> path = new java.util.ArrayList<>();
			for (int i = 0; i <= 140; i++) {
				path.add(from.lerp(to, i / 140.0));
			}
			if (e != null) {
				Fx.walk(c, e, path, 2, false);
			}
			return e != null;
		});
	}
}
