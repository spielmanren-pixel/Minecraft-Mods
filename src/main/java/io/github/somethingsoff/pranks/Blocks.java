package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks.*;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.List;
import java.util.function.Predicate;

/** Blocks that are wrong for one person, from a distance, until they go and check. */
public final class Blocks {
	private Blocks() {
	}

	/** Level, then blocks where each is swapped for the next one along. */
	private static final String LOOKALIKES = """
			1|stone andesite tuff cobblestone gravel
			1|deepslate cobbled_deepslate polished_deepslate basalt blackstone
			1|dirt coarse_dirt rooted_dirt podzol
			1|stone_bricks cracked_stone_bricks mossy_stone_bricks chiseled_stone_bricks
			1|sand suspicious_sand sandstone smooth_sandstone cut_sandstone
			1|short_grass fern dead_bush short_dry_grass
			1|granite polished_granite packed_mud
			1|diorite polished_diorite calcite
			1|cobblestone mossy_cobblestone
			1|deepslate_bricks cracked_deepslate_bricks deepslate_tiles cracked_deepslate_tiles
			1|oak_leaves azalea_leaves flowering_azalea_leaves
			1|spruce_leaves mangrove_leaves jungle_leaves dark_oak_leaves acacia_leaves birch_leaves oak_leaves
			1|oak_log stripped_oak_log
			1|spruce_log stripped_spruce_log
			1|birch_log stripped_birch_log
			1|netherrack crimson_nylium
			1|white_wool white_concrete snow_block white_terracotta white_concrete_powder
			1|gray_wool gray_concrete gray_concrete_powder gray_terracotta
			1|black_wool black_concrete coal_block black_concrete_powder
			1|quartz_block smooth_quartz quartz_bricks chiseled_quartz_block quartz_pillar
			1|nether_bricks cracked_nether_bricks chiseled_nether_bricks
			1|soul_sand soul_soil
			1|obsidian crying_obsidian
			1|glass light_gray_stained_glass white_stained_glass
			1|glass_pane light_gray_stained_glass_pane white_stained_glass_pane
			1|cut_copper copper_block
			2|poppy red_tulip
			2|dandelion orange_tulip oxeye_daisy azure_bluet white_tulip lily_of_the_valley pink_tulip allium cornflower blue_orchid poppy
			2|oak_planks jungle_planks acacia_planks mangrove_planks crimson_planks cherry_planks birch_planks pale_oak_planks oak_planks
			2|spruce_planks dark_oak_planks warped_planks spruce_planks
			2|bricks nether_bricks red_nether_bricks mud_bricks bricks
			2|coal_ore iron_ore copper_ore gold_ore lapis_ore redstone_ore emerald_ore coal_ore
			2|deepslate_coal_ore deepslate_iron_ore deepslate_copper_ore deepslate_gold_ore deepslate_redstone_ore deepslate_lapis_ore deepslate_coal_ore
			2|torch copper_torch redstone_torch soul_torch torch
			2|wall_torch copper_wall_torch redstone_wall_torch soul_wall_torch wall_torch
			2|lantern soul_lantern copper_lantern lantern
			2|crafting_table fletching_table cartography_table smithing_table crafting_table
			2|furnace smoker blast_furnace furnace
			2|chest trapped_chest copper_chest chest
			2|bookshelf chiseled_bookshelf
			2|pumpkin melon hay_block pumpkin
			2|wheat carrots potatoes beetroots
			2|oak_door spruce_door birch_door jungle_door acacia_door dark_oak_door mangrove_door cherry_door oak_door
			2|oak_trapdoor spruce_trapdoor birch_trapdoor jungle_trapdoor dark_oak_trapdoor oak_trapdoor
			2|oak_fence spruce_fence birch_fence jungle_fence acacia_fence dark_oak_fence oak_fence
			2|oak_stairs spruce_stairs birch_stairs jungle_stairs acacia_stairs dark_oak_stairs oak_stairs
			2|cobblestone_stairs stone_brick_stairs mossy_cobblestone_stairs cobblestone_stairs
			2|oak_slab spruce_slab birch_slab jungle_slab dark_oak_slab oak_slab
			2|white_bed light_gray_bed
			2|red_bed pink_bed
			2|bee_nest beehive
			2|campfire soul_campfire
			2|rail powered_rail detector_rail activator_rail rail
			2|cauldron composter
			2|dispenser dropper dispenser
			2|sugar_cane bamboo
			2|cactus melon
			2|lever stone_button
			2|ladder vine
			2|cobweb white_stained_glass_pane
			3|red_bed orange_bed yellow_bed lime_bed green_bed cyan_bed light_blue_bed blue_bed purple_bed magenta_bed pink_bed
			3|red_wool orange_wool yellow_wool lime_wool green_wool cyan_wool light_blue_wool blue_wool purple_wool magenta_wool pink_wool red_wool
			3|red_carpet orange_carpet yellow_carpet lime_carpet green_carpet cyan_carpet light_blue_carpet blue_carpet purple_carpet magenta_carpet red_carpet
			3|iron_ore diamond_ore
			3|deepslate_iron_ore deepslate_diamond_ore
			3|stone emerald_ore
			3|netherrack ancient_debris
			3|torch candle
			3|enchanting_table end_portal_frame
			3|anvil chipped_anvil damaged_anvil
			""";

	private record Switch(int level, String id, String text, BooleanProperty property, boolean to, String only) {
	}

	private static final List<Switch> SWITCHES = List.of(
			new Switch(2, "door open", "a closed door looks open", BlockStateProperties.OPEN, true, "door"),
			new Switch(2, "door shut", "an open door looks shut", BlockStateProperties.OPEN, false, "door"),
			new Switch(1, "trapdoor open", "a trapdoor looks open", BlockStateProperties.OPEN, true, "trapdoor"),
			new Switch(1, "trapdoor shut", "a trapdoor looks shut", BlockStateProperties.OPEN, false, "trapdoor"),
			new Switch(1, "gate open", "a fence gate looks open", BlockStateProperties.OPEN, true, "gate"),
			new Switch(1, "gate shut", "a fence gate looks shut", BlockStateProperties.OPEN, false, "gate"),
			new Switch(1, "furnace lit", "a cold furnace looks lit", BlockStateProperties.LIT, true, "furnace"),
			new Switch(1, "furnace out", "a lit furnace looks cold", BlockStateProperties.LIT, false, "furnace"),
			new Switch(1, "smoker lit", "a cold smoker looks lit", BlockStateProperties.LIT, true, "smoker"),
			new Switch(2, "campfire out", "a campfire looks out", BlockStateProperties.LIT, false, "campfire"),
			new Switch(2, "candle lit", "a candle looks lit", BlockStateProperties.LIT, true, "candle"),
			new Switch(1, "candle out", "a candle looks out", BlockStateProperties.LIT, false, "candle"),
			new Switch(2, "lamp lit", "a redstone lamp looks on", BlockStateProperties.LIT, true, "lamp"),
			new Switch(2, "lamp out", "a redstone lamp looks off", BlockStateProperties.LIT, false, "lamp"),
			new Switch(2, "ore glow", "redstone ore glows as if something touched it", BlockStateProperties.LIT, true, "ore"),
			new Switch(1, "lever on", "a lever looks flipped on", BlockStateProperties.POWERED, true, "lever"),
			new Switch(1, "lever off", "a lever looks flipped off", BlockStateProperties.POWERED, false, "lever"),
			new Switch(1, "button in", "a button looks pressed", BlockStateProperties.POWERED, true, "button"),
			new Switch(1, "plate down", "a pressure plate looks stepped on", BlockStateProperties.POWERED, true, "pressure_plate"),
			new Switch(1, "lantern hangs", "a lantern floats instead of sitting", BlockStateProperties.HANGING, true, "lantern"),
			new Switch(1, "snowy", "one grass block looks snowy", BlockStateProperties.SNOWY, true, "grass_block"),
			new Switch(1, "piston", "a piston looks extended", BlockStateProperties.EXTENDED, true, "piston"),
			new Switch(1, "bottle", "a brewing stand grows a bottle", BlockStateProperties.HAS_BOTTLE_0, true, "brewing_stand"),
			new Switch(2, "books", "a chiseled bookshelf gains a book", BlockStateProperties.SLOT_0_OCCUPIED, true, "chiseled_bookshelf"),
			new Switch(1, "berries", "cave vines look ripe", BlockStateProperties.BERRIES, true, "cave_vines"));

	private static String name(Block b) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath().replace('_', ' ');
	}

	/** Copies direction, half and so on to the pretend block, so doors stay doors. */
	private static BlockState like(Block to, BlockState from) {
		return to.withPropertiesOf(from);
	}

	private static boolean two(Ctx c, BlockPos pos, BlockState fake, int ticks) {
		Fx.fakeBlock(c, pos, fake, ticks, true);
		if (fake.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			BlockPos other = fake.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? pos.above() : pos.below();
			if (c.level.getBlockState(other).hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
				Fx.fakeBlock(c, other, fake.cycle(BlockStateProperties.DOUBLE_BLOCK_HALF), ticks, true);
			}
		}
		return true;
	}

	public static void add() {
		for (String line : LOOKALIKES.strip().split("\n")) {
			String[] a = line.split("\\|");
			String[] ids = a[1].split(" ");
			for (int i = 0; i + 1 < ids.length; i++) {
				Block from = Fx.block(ids[i]);
				Block to = Fx.block(ids[i + 1]);
				Library.add(Integer.parseInt(a[0]), Kind.BLOCK, ids[i] + " to " + ids[i + 1],
						"one " + name(from) + " looks like " + name(to) + " until they get close", c -> {
							BlockPos pos = c.find(from);
							return pos != null && two(c, pos, like(to, c.level.getBlockState(pos)), c.between(1200, 2400));
						});
			}
		}
		for (Switch s : SWITCHES) {
			Library.add(s.level, Kind.GADGET, s.id, s.text + " until they get close", c -> {
				BlockPos pos = c.pick(b -> b.hasProperty(s.property) && b.getValue(s.property) != s.to
						&& net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath().endsWith(s.only));
				return pos != null && two(c, pos, c.level.getBlockState(pos).setValue(s.property, s.to), c.between(800, 1600));
			});
		}
		number(2, "crop grows", "a crop looks fully grown", BlockStateProperties.AGE_7, 7, n -> n < 7);
		number(2, "crop shrinks", "a crop looks freshly planted", BlockStateProperties.AGE_7, 0, n -> n > 1);
		number(1, "farmland dries", "farmland looks dry", BlockStateProperties.MOISTURE, 0, n -> n == 7);
		number(2, "cake bitten", "a cake has a bite out of it", BlockStateProperties.BITES, 2, n -> n < 2);
		number(2, "honey", "a hive looks full of honey", BlockStateProperties.LEVEL_HONEY, 5, n -> n < 5);
		number(3, "composter", "a composter looks full", BlockStateProperties.LEVEL_COMPOSTER, 7, n -> n < 7);
		number(2, "candles", "a candle has company", BlockStateProperties.CANDLES, 3, n -> n < 3);
		number(1, "sign turns", "a sign is slightly turned", BlockStateProperties.ROTATION_16, 3, n -> n != 3);

		lid(1, "chest lid", "a chest opens by itself for a moment", b -> b.getBlock() instanceof ChestBlock, 14);
		lid(2, "chest stays open", "a chest stays open for ten seconds", b -> b.getBlock() instanceof ChestBlock, 200);
		lid(1, "ender lid", "an ender chest opens by itself for a moment", b -> b.getBlock() instanceof EnderChestBlock, 14);
		lid(1, "shulker lid", "a shulker box peeks open", b -> b.getBlock() instanceof ShulkerBoxBlock, 10);
		Library.add(1, Kind.GADGET, "barrel", "a barrel opens by itself for a moment", c -> {
			BlockPos pos = c.pickNow(b -> b.getBlock() instanceof BarrelBlock && !b.getValue(BlockStateProperties.OPEN));
			if (pos != null) {
				Fx.fakeBlock(c, pos, c.level.getBlockState(pos).setValue(BlockStateProperties.OPEN, true), 20, false);
			}
			return pos != null;
		});
		Library.add(4, Kind.GADGET, "all lids", "every chest nearby opens at once, silently", c -> {
			List<BlockPos> all = c.seen(b -> b.getBlock() instanceof ChestBlock);
			if (all.size() < 2 || c.onScreen(all).isEmpty()) {
				return false;
			}
			all.forEach(pos -> lidNow(c, pos, 30));
			return true;
		});
		Library.add(4, Kind.GADGET, "all doors", "every door nearby swaps open and shut for a second", c -> {
			List<BlockPos> all = c.findAll(b -> b.hasProperty(BlockStateProperties.OPEN) && b.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF));
			if (c.pickNow(b -> b.hasProperty(BlockStateProperties.OPEN) && b.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) == null) {
				return false;
			}
			all.forEach(pos -> Fx.fakeBlock(c, pos, c.level.getBlockState(pos).cycle(BlockStateProperties.OPEN), 20, false));
			return true;
		});

		for (int crack = 1; crack <= 9; crack++) {
			int stage = crack;
			Library.add(crack < 4 ? 1 : crack < 8 ? 2 : 3, Kind.BLOCK, "crack " + crack, "a block nearby is " + crack + "0% cracked", c -> {
				BlockPos pos = c.pickNow(BlockState::isSolidRender);
				if (pos == null) {
					return false;
				}
				int id = 900000 + c.rnd.nextInt(90000);
				Fx.send(c.p, new ClientboundBlockDestructionPacket(id, pos, stage));
				c.undo(300, n -> Fx.send(n.p, new ClientboundBlockDestructionPacket(id, pos, -1)));
				return true;
			});
		}
		Library.add(4, Kind.BLOCK, "mined by nobody", "a block slowly cracks as if someone invisible is mining it, then stops", c -> {
			BlockPos pos = c.pickNow(BlockState::isSolidRender);
			if (pos == null) {
				return false;
			}
			int id = 900000 + c.rnd.nextInt(90000);
			for (int i = 0; i < 9; i++) {
				int stage = i;
				c.later(1 + i * 8, n -> {
					Fx.send(n.p, new ClientboundBlockDestructionPacket(id, pos, stage));
					Fx.play(n.p, "block.stone.hit", net.minecraft.world.phys.Vec3.atCenterOf(pos), 0.4f, 0.6f);
				});
			}
			c.undo(90, n -> Fx.send(n.p, new ClientboundBlockDestructionPacket(id, pos, -1)));
			return true;
		});

		blink(2, "leaf", "one leaf block vanishes for half a second", 10, b -> b.is(net.minecraft.tags.BlockTags.LEAVES));
		blink(2, "flower", "a flower vanishes for a few seconds", 60, b -> b.is(net.minecraft.tags.BlockTags.FLOWERS));
		blink(2, "torch", "a torch goes out and comes back", 30, b -> b.is(Fx.block("torch")) || b.is(Fx.block("wall_torch")));
		blink(3, "any", "a random block vanishes for a blink", 3, b -> b.isSolidRender());
		blink(3, "glass", "a pane of glass goes missing until they check", 600, b -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath().contains("glass"));
		blink(1, "grass", "a tuft of grass goes missing", 1200, b -> b.is(Fx.block("short_grass")));
		blink(3, "carpet", "a carpet goes missing until they check", 600, b -> b.is(net.minecraft.tags.BlockTags.WOOL_CARPETS));

		for (String s : "short_grass:1 fern:1 dandelion:2 poppy:2 brown_mushroom:2 red_mushroom:2 azure_bluet:2 dead_bush:2 pink_petals:2 leaf_litter:1 wildflowers:2 snow:3 cobweb:3 candle:3 flower_pot:3 cake:4 turtle_egg:3 redstone_wire:3 rail:3 white_carpet:3 sea_pickle:3 sniffer_egg:4 dragon_egg:4 lantern:3 player_head:4 torch:2 firefly_bush:2 oak_sapling:1 stone_button:2 lily_of_the_valley:2".split(" ")) {
			String[] a = s.split(":");
			Block what = Fx.block(a[0]);
			Library.add(Integer.parseInt(a[1]), Kind.BLOCK, "appears " + a[0], "a " + name(what) + " appears where there wasn't one, until they get close", c -> {
				var at = c.standing(c.between(-60, 60), 20, 6, 12);
				if (at == null || !c.level.getBlockState(BlockPos.containing(at)).isAir()) {
					return false;
				}
				Fx.fakeBlock(c, BlockPos.containing(at), what.defaultBlockState(), 1600, true);
				return true;
			});
		}
		trails();
		particles();
	}

	/** {@code which} leaves out the values that look the same as {@code to} already. */
	private static void number(int level, String id, String text, IntegerProperty property, int to, java.util.function.IntPredicate which) {
		Library.add(level, Kind.GADGET, id, text + " until they get close", c -> {
			BlockPos pos = c.pick(b -> b.hasProperty(property) && which.test(b.getValue(property)));
			return pos != null && two(c, pos, c.level.getBlockState(pos).setValue(property, to), 1200);
		});
	}

	private static void lidNow(Ctx c, BlockPos pos, int ticks) {
		Block block = c.level.getBlockState(pos).getBlock();
		Fx.send(c.p, new ClientboundBlockEventPacket(pos, block, 1, 1));
		c.undo(ticks, n -> Fx.send(n.p, new ClientboundBlockEventPacket(pos, block, 1, 0)));
	}

	private static void lid(int level, String id, String text, Predicate<BlockState> which, int ticks) {
		Library.add(level, Kind.GADGET, id, text, c -> {
			BlockPos pos = c.pickNow(which);
			if (pos != null) {
				lidNow(c, pos, ticks);
			}
			return pos != null;
		});
	}

	private static BlockPos blink(Ctx c, int ticks, Predicate<BlockState> which) {
		return ticks > 100 ? c.pick(which) : c.pickNow(which);
	}

	private static void blink(int level, String id, String text, int ticks, Predicate<BlockState> which) {
		Library.add(level, Kind.BLOCK, "gone " + id, text, c -> {
			BlockPos pos = blink(c, ticks, b -> which.test(b) && !b.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF));
			if (pos != null) {
				Fx.fakeBlock(c, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), ticks, ticks > 100);
			}
			return pos != null;
		});
	}

	/** Things that grow where they've walked, only for them. */
	private static void trails() {
		for (String s : "short_grass:3 dandelion:3 poppy:3 snow:3 leaf_litter:2 pink_petals:3 red_mushroom:4 white_carpet:4 fern:3 candle:4 azure_bluet:3 redstone_wire:4 torch:4 cobweb:4".split(" ")) {
			String[] a = s.split(":");
			Block what = Fx.block(a[0]);
			Library.add(Integer.parseInt(a[1]), Kind.PATTERN, "trail " + a[0], name(what) + " appears in their footsteps for 30 seconds", c -> {
				c.repeat(12, 600, n -> {
					BlockPos behind = BlockPos.containing(n.offset(180, 2.2, 0.1));
					if (n.p.onGround() && n.level.getBlockState(behind).isAir() && n.level.getBlockState(behind.below()).isSolidRender()) {
						Fx.fakeBlock(n, behind, what.defaultBlockState(), 100, false);
					}
					return true;
				});
				return true;
			});
		}
	}

	private static final String PUFFS = """
			1|poof smoke white_ash ash mycelium falling_spore_blossom crit cloud dust_plume egg_crack small_flame firefly rain splash bubble_pop
			2|happy_villager enchant portal end_rod snowflake falling_honey falling_nectar cherry_leaves note composter glow wax_on scrape electric_spark item_slime item_cobweb dripping_water dripping_honey sneeze spit
			3|heart angry_villager damage_indicator soul witch squid_ink totem_of_undying nautilus dolphin campfire_cosy_smoke flame soul_fire_flame lava sculk_soul infested raid_omen sweep_attack
			""";

	private static void particles() {
		for (String line : PUFFS.strip().split("\n")) {
			String[] a = line.split("\\|");
			int level = Integer.parseInt(a[0]);
			for (String id : a[1].split(" ")) {
				var what = Fx.particle(id);
				String name = id.replace('_', ' ');
				Library.add(level, Kind.PARTICLE, "one " + id, "a single " + name + " particle drifts past", c -> {
					Fx.puff(c.p, what, c.offset(c.between(-40, 40), 4, 1.6), 0.1, 1);
					return true;
				});
				Library.add(Math.min(4, level + 1), Kind.PARTICLE, "from item " + id, name + " comes off whatever they're holding, for 5 seconds", c -> {
					if (c.p.getMainHandItem().isEmpty()) {
						return false;
					}
					c.repeat(25, 100, n -> {
						Fx.puff(n.p, what, n.offset(32, 1.6, 1), 0.02, 1);
						return true;
					});
					return true;
				});
			}
		}
		Library.add(3, Kind.PARTICLE, "block smokes", "one block nearby smokes a little", c -> {
			BlockPos pos = c.pickNow(BlockState::isSolidRender);
			if (pos == null) {
				return false;
			}
			c.repeat(10, 300, n -> {
				Fx.puff(n.p, ParticleTypes.SMOKE, net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.6, 0), 0.1, 2);
				return true;
			});
			return true;
		});
	}
}
