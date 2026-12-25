package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Things that only ever change while they're looking somewhere else. Was it always like that? */
public final class Memory {
	private static final int LONG = 3600;
	private static final BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

	/** Level, what's there, and what it is every other time they look. */
	private static final String SWAPS = """
			1|oak_log>dark_oak_log spruce_log>dark_oak_log birch_log>pale_oak_log oak_leaves>jungle_leaves spruce_leaves>dark_oak_leaves grass_block>moss_block dirt>mud stone>smooth_stone cobblestone>cobbled_deepslate sand>red_sand gravel>tuff short_grass>short_dry_grass poppy>rose_bush torch>copper_torch oak_planks>birch_planks stone_bricks>tuff_bricks glass>tinted_glass deepslate>blackstone andesite>polished_andesite
			2|crafting_table>cartography_table furnace>blast_furnace chest>trapped_chest bookshelf>chiseled_bookshelf torch>soul_torch lantern>soul_lantern oak_door>dark_oak_door oak_fence>spruce_fence ladder>iron_chain white_bed>yellow_bed red_bed>orange_bed coal_ore>iron_ore iron_ore>copper_ore pumpkin>carved_pumpkin campfire>soul_campfire barrel>beehive stonecutter>grindstone anvil>chipped_anvil hay_block>dried_kelp_block cobblestone_wall>mossy_cobblestone_wall
			3|furnace>dispenser chest>ender_chest crafting_table>jukebox lantern>sea_lantern stone>infested_stone *_log>bone_block *_planks>mushroom_stem oak_door>iron_door ladder>vine *_wool>honeycomb_block coal_ore>diamond_ore barrel>loom cauldron>composter bell>lightning_rod white_carpet>moss_carpet
			4|chest>decorated_pot furnace>observer crafting_table>note_block *_leaves>honey_block torch>candle *_bed>azalea *_log>bookshelf stone>sculk grass_block>mycelium *_planks>hay_block bookshelf>beehive cobblestone>gilded_blackstone
			5|chest>cake furnace>carved_pumpkin *_leaves>pink_wool *_log>quartz_pillar *_planks>target grass_block>melon *>slime_block stone>sponge
			""";

	private Memory() {
	}

	private static void memory(int level, String id, String text, Predicate<Ctx> act) {
		Library.add(level, Kind.MEMORY, id, text, act::test);
	}

	static List<BlockPos> halves(Ctx c, BlockPos pos) {
		BlockState state = c.level.getBlockState(pos);
		if (!state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			return List.of(pos);
		}
		boolean low = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER;
		BlockPos other = low ? pos.above() : pos.below();
		return c.level.getBlockState(other).is(state.getBlock()) ? List.of(pos, other) : List.of(pos);
	}

	/** Two looks for one block, taking turns while nobody's watching. */
	private static boolean flip(Ctx c, BlockPos pos, java.util.function.UnaryOperator<BlockState> change) {
		if (pos == null) {
			return false;
		}
		List<BlockPos> spots = halves(c, pos);
		Block was = c.level.getBlockState(pos).getBlock();
		Strange.restore(c, spots, LONG);
		Strange.glances(c, LONG - 4, () -> Vec3.atCenterOf(pos), (n, i) -> {
			if (!n.level.getBlockState(pos).is(was)) {
				return false;
			}
			for (BlockPos spot : spots) {
				if (i % 2 == 0) {
					Strange.set(n.p, spot, change.apply(n.level.getBlockState(spot)));
				} else {
					Strange.real(n, spot);
				}
			}
			return true;
		});
		return true;
	}

	private static void swaps() {
		for (String line : SWAPS.strip().split("\n")) {
			String[] a = line.split("\\|");
			for (String s : a[1].split(" ")) {
				String[] pair = s.split(">");
				Block to = Fx.block(pair[1]);
				Predicate<BlockState> from = Strange.matching(pair[0]);
				String what = pair[0].equals("*") ? "a solid block" : pair[0].startsWith("*_") ? "a block of " + Strange.nice(pair[0].substring(2)) : "one " + Strange.nice(pair[0]);
				memory(Integer.parseInt(a[0]), (pair[0].equals("*") ? "any" : pair[0].replace("*", "any")) + " or " + pair[1],
						what + " is " + Strange.a(pair[1]) + " every other time they look at it. They never see it change",
						c -> flip(c, c.pick(b -> from.test(b) && !b.is(to)), b -> to.withPropertiesOf(b)));
			}
		}
	}

	private static void turning() {
		for (String s : "1:dropper 1:dispenser 1:bee_nest 1:barrel 1:furnace 1:loom 1:stonecutter 1:chest 1:*_stairs 1:lectern 2:carved_pumpkin 2:anvil 2:blast_furnace 2:smoker 2:campfire 2:grindstone 3:beehive 3:*_door 3:ender_chest".split(" ")) {
			String what = s.substring(2);
			Predicate<BlockState> from = Strange.matching(what);
			String name = Strange.nice(what.replace("*_", ""));
			memory(s.charAt(0) - '0', "turned " + what, "the " + name + " has turned a quarter round every time they look back at it", c -> {
				BlockPos pos = c.pick(b -> from.test(b) && !b.is(Fx.block("iron_door")) && b.rotate(Rotation.CLOCKWISE_90) != b);
				if (pos == null) {
					return false;
				}
				List<BlockPos> spots = halves(c, pos);
				Block was = c.level.getBlockState(pos).getBlock();
				Strange.restore(c, spots, LONG);
				Strange.glances(c, LONG - 4, () -> Vec3.atCenterOf(pos), (n, i) -> {
					if (!n.level.getBlockState(pos).is(was)) {
						return false;
					}
					spots.forEach(spot -> Strange.set(n.p, spot, n.level.getBlockState(spot).rotate(Rotation.values()[(i + 1) % 4])));
					return true;
				});
				return true;
			});
		}
		for (String s : "3:furnace 3:carved_pumpkin 3:chest 3:barrel 4:dispenser 4:*_stairs 4:observer".split(" ")) {
			String what = s.substring(2);
			Predicate<BlockState> from = Strange.matching(what);
			memory(s.charAt(0) - '0', "faces " + what, "whichever side they look from, the front of the " + Strange.nice(what.replace("*_", "")) + " is facing them", c -> {
				BlockPos pos = c.pick(from);
				if (pos == null) {
					return false;
				}
				Block was = c.level.getBlockState(pos).getBlock();
				Strange.restore(c, List.of(pos), LONG);
				Direction[] last = {null};
				c.repeat(4, LONG - 4, n -> {
					BlockState real = n.level.getBlockState(pos);
					if (!real.is(was)) {
						return false;
					}
					Direction way = Strange.towards(n, pos);
					if (way != last[0] && (Ctx.hurry || Strange.off(n, Vec3.atCenterOf(pos)))) {
						last[0] = way;
						Strange.set(n.p, pos, Strange.facing(real, way));
					}
					return true;
				});
				return true;
			});
		}
	}

	private static void moving() {
		for (String s : "2:crafting_table 2:furnace 2:barrel 2:short_grass 2:torch 3:chest 3:lantern 3:pumpkin 3:bookshelf 3:campfire 4:anvil 4:melon".split(" ")) {
			String what = s.substring(2);
			boolean closer = s.charAt(0) > '2';
			Predicate<BlockState> from = Strange.matching(what);
			memory(s.charAt(0) - '0', "moved " + what, closer ? "the " + Strange.nice(what) + " is one block closer to them every time they look away" : "the " + Strange.nice(what) + " is one block to the side every other time they look", c -> {
				BlockPos pos = c.pick(from);
				if (pos == null) {
					return false;
				}
				BlockState state = c.level.getBlockState(pos);
				BlockPos[] at = {pos};
				List<BlockPos> used = new ArrayList<>(List.of(pos));
				if (room(c, pos, pos, closer) == null) {
					return false;
				}
				Strange.restore(c, used, LONG);
				Strange.glances(c, LONG - 4, () -> Vec3.atCenterOf(at[0]), (n, i) -> {
					if (n.level.getBlockState(pos) != state) {
						used.forEach(spot -> Strange.real(n, spot));
						return false;
					}
					BlockPos next = !closer && i % 2 == 1 ? pos : room(n, at[0], pos, closer);
					if (next == null) {
						// Right in front of them. Next time, it's back where it belongs.
						next = pos;
					}
					if (at[0].equals(pos)) {
						Strange.set(n.p, pos, AIR);
					} else {
						Strange.real(n, at[0]);
					}
					Strange.set(n.p, next, state);
					used.add(next);
					at[0] = next;
					return true;
				});
				return true;
			});
		}
		for (String s : "3:armor_stand 3:cow 3:sheep 3:pig 3:chicken 3:villager 3:cat 4:snow_golem 4:iron_golem 4:zombie 4:enderman 4:creeper 4:witch 5:warden 5:mannequin 5:ghast 5:wither 5:ravager".split(" ")) {
			String mob = s.substring(2);
			memory(s.charAt(0) - '0', "statue " + mob, (mob.equals("mannequin") ? "a copy of them" : Strange.a(mob)) + " stands perfectly still, and is closer every time they look away", c -> {
				Vec3 from = c.standing(180, 110, 15, 20);
				if (from == null) {
					return false;
				}
				Entity e = Fx.ghost(c, Fx.mob(mob), from, LONG, 0, true, x -> Fx.lookLike(x, c.p));
				if (e == null) {
					return false;
				}
				Strange.glances(c, LONG - 4, e::position, (n, i) -> {
					double away = e.position().distanceTo(n.p.position());
					if (away < 3.5) {
						Fx.gone(n.p, e);
						return false;
					}
					Vec3 next = n.floor(n.p.position().add(e.position().subtract(n.p.position()).normalize().scale(Math.max(2.5, away - 2.5))));
					if (next != null) {
						Fx.moveTo(n.p, e, next);
					}
					return true;
				});
				return true;
			});
		}
	}

	/** Where something can be moved to: towards them, or one to the side. */
	private static BlockPos room(Ctx c, BlockPos from, BlockPos real, boolean closer) {
		Direction way = Strange.towards(c, from);
		for (Direction d : closer ? new Direction[]{way} : new Direction[]{way.getClockWise(), way.getCounterClockWise()}) {
			BlockPos next = from.relative(d);
			for (BlockPos spot : new BlockPos[]{next, next.below(), next.above()}) {
				if (!spot.equals(real) && c.level.getBlockState(spot).isAir() && c.level.getBlockState(spot.below()).isSolidRender() && Vec3.atCenterOf(spot).distanceTo(c.p.position()) > 2.2) {
					return spot;
				}
			}
		}
		return null;
	}

	private static void counting() {
		for (String s : "1:allium 1:oxeye_daisy 1:short_grass 1:fern 1:dandelion 1:poppy 1:brown_mushroom 2:torch 2:azure_bluet 2:pumpkin 2:crafting_table 3:chest 3:furnace 3:lantern 4:carved_pumpkin 4:barrel 5:red_bed".split(" ")) {
			String what = s.substring(2);
			Predicate<BlockState> from = Strange.matching(what);
			memory(s.charAt(0) - '0', "one more " + what, "there's one more " + Strange.nice(what) + " than before every time they look back", c -> {
				BlockPos pos = c.pick(from);
				if (pos == null) {
					return false;
				}
				BlockState state = c.level.getBlockState(pos);
				List<BlockPos> made = new ArrayList<>();
				Strange.restore(c, made, LONG);
				Strange.glances(c, LONG - 4, () -> Vec3.atCenterOf(pos), (n, i) -> {
					for (int k = 0; k < 20; k++) {
						Vec3 floor = n.floor(Vec3.atBottomCenterOf(pos.offset(n.between(-4, 4), 0, n.between(-4, 4))));
						BlockPos spot = floor == null ? null : BlockPos.containing(floor);
						if (spot != null && !made.contains(spot) && n.level.getBlockState(spot).isAir() && Vec3.atCenterOf(spot).distanceTo(n.p.position()) > 2.5) {
							Strange.set(n.p, spot, state);
							made.add(spot);
							break;
						}
					}
					return i < 14;
				});
				return true;
			});
		}
		for (String s : "1:short_grass 1:*_leaves 2:torch 2:dandelion 2:*_fence 3:glass 3:*_log 4:lantern 4:*".split(" ")) {
			String what = s.substring(2);
			Predicate<BlockState> from = Strange.matching(what);
			memory(s.charAt(0) - '0', "one less " + (what.equals("*") ? "block" : what), (what.equals("*") ? "another block" : "another " + Strange.nice(what.replace("*_", ""))) + " is missing every time they look back, then they're all there again", c -> {
				List<BlockPos> all = new ArrayList<>(Strange.some(c, c.seen(from), 10));
				if (all.size() < 3 || c.onScreen(all).isEmpty()) {
					return false;
				}
				all.sort(Comparator.comparing(pos -> c.onScreen(List.of(pos)).isEmpty()));
				Strange.restore(c, all, LONG);
				Strange.glances(c, LONG - 4, () -> Vec3.atCenterOf(all.getFirst()), (n, i) -> {
					if (i == all.size()) {
						all.forEach(pos -> Strange.real(n, pos));
						return false;
					}
					Strange.set(n.p, all.get(i), AIR);
					return true;
				});
				return true;
			});
		}
	}

	private static void animals() {
		for (String s : "2:cow>mooshroom 1:horse>donkey 1:donkey>mule 2:zombie>husk 2:skeleton>stray 1:squid>glow_squid 3:pig>hoglin 3:sheep>goat 3:chicken>parrot 3:villager>wandering_trader 2:cat>ocelot 2:wolf>fox 3:cow>camel 3:spider>cave_spider 4:cow>ravager 4:pig>armadillo 4:villager>witch 4:sheep>polar_bear 4:chicken>turtle 5:cow>warden 5:sheep>creeper 5:chicken>ghast 5:pig>iron_golem".split(" ")) {
			String[] a = s.substring(2).split(">");
			var from = Fx.mob(a[0]);
			memory(s.charAt(0) - '0', a[0] + " or " + a[1], "a real " + Strange.nice(a[0]) + " is " + Strange.a(a[1]) + " every other time they look at it", c -> {
				Mob real = c.one(c.watched(Mob.class, 24, m -> m.getType() == from), false);
				if (real == null) {
					return false;
				}
				Entity[] other = {null};
				c.undo(LONG, n -> Fx.unhide(n.p, real));
				Strange.glances(c, LONG - 4, real::position, (n, i) -> {
					if (real.isRemoved()) {
						return false;
					}
					if (i % 2 == 0) {
						Fx.gone(n.p, real);
						other[0] = Strange.puppet(n, Fx.mob(a[1]), LONG, e -> {
						}, m -> real.isRemoved() ? null : new Strange.Pose(real.position(), real.getYHeadRot(), 0));
					} else {
						if (other[0] != null) {
							Fx.gone(n.p, other[0]);
						}
						Fx.unhide(n.p, real);
					}
					return true;
				});
				return true;
			});
		}
	}

	/** Changes what's in every chest they open for a while. The real things are untouched, and come back when they click. */
	private static void chest(int level, String id, String text, BiFunction<Ctx, List<ItemStack>, List<ItemStack>> change) {
		memory(level, "chest " + id, "every chest they open for five minutes: " + text, c -> {
			Triggers.attempt(c, On.OPEN, 20, 5, n -> {
				var menu = n.p.containerMenu;
				int many = menu.slots.size() - 36;
				if (menu == n.p.inventoryMenu || many < 27) {
					return false;
				}
				List<ItemStack> all = new ArrayList<>();
				menu.slots.forEach(slot -> all.add(slot.getItem().copy()));
				List<ItemStack> now = change.apply(n, new ArrayList<>(all.subList(0, many)));
				if (now == null) {
					return false;
				}
				for (int i = 0; i < many; i++) {
					all.set(i, i < now.size() ? now.get(i) : ItemStack.EMPTY);
				}
				Fx.send(n.p, new ClientboundContainerSetContentPacket(menu.containerId, menu.getStateId(), all, menu.getCarried().copy()));
				n.undo(400, m -> m.p.containerMenu.sendAllDataToRemote());
				return true;
			});
			return true;
		});
	}

	private static List<ItemStack> filled(List<ItemStack> all) {
		return new ArrayList<>(all.stream().filter(s -> !s.isEmpty()).toList());
	}

	private static List<ItemStack> only(List<ItemStack> all, boolean ok) {
		return ok && all.stream().anyMatch(s -> !s.isEmpty()) ? all : null;
	}

	private static void chests() {
		chest(1, "shifted", "everything is one slot further along", (n, all) -> {
			Collections.rotate(all, 1);
			return only(all, true);
		});
		chest(1, "two swapped", "the first and last things have swapped places", (n, all) -> {
			List<ItemStack> has = filled(all);
			if (has.size() < 2) {
				return null;
			}
			Collections.swap(all, all.indexOf(has.getFirst()), all.lastIndexOf(has.getLast()));
			return all;
		});
		chest(1, "counts", "there's one less of everything", (n, all) -> {
			all.forEach(s -> s.setCount(Math.max(1, s.getCount() - 1)));
			return only(all, all.stream().anyMatch(s -> s.getCount() > 1));
		});
		chest(1, "rows", "the top row and the bottom row have swapped", (n, all) -> {
			for (int i = 0; i < 9; i++) {
				Collections.swap(all, i, all.size() - 9 + i);
			}
			return only(all, true);
		});
		chest(1, "one missing", "one stack is missing, and back the next time", (n, all) -> {
			List<ItemStack> has = filled(all);
			if (has.size() < 3) {
				return null;
			}
			all.set(all.indexOf(n.any(has)), ItemStack.EMPTY);
			return all;
		});
		chest(2, "backwards", "every row is back to front", (n, all) -> {
			for (int row = 0; row < all.size() / 9; row++) {
				Collections.reverse(all.subList(row * 9, row * 9 + 9));
			}
			return only(all, true);
		});
		chest(2, "tidied", "somebody has sorted everything by name", (n, all) -> {
			List<ItemStack> has = filled(all);
			has.sort(Comparator.comparing(s -> s.getHoverName().getString()));
			return has.size() < 2 ? null : has;
		});
		chest(2, "halved", "there's half as much of everything", (n, all) -> {
			all.forEach(s -> s.setCount(Math.max(1, s.getCount() / 2)));
			return only(all, all.stream().anyMatch(s -> s.getCount() > 1));
		});
		chest(2, "gathered", "everything has slid down to the bottom row", (n, all) -> {
			List<ItemStack> has = filled(all);
			List<ItemStack> out = new ArrayList<>(Collections.nCopies(all.size(), ItemStack.EMPTY));
			for (int i = 0; i < has.size(); i++) {
				out.set(all.size() - 1 - i, has.get(i));
			}
			return has.isEmpty() ? null : out;
		});
		List<ItemStack> before = new ArrayList<>();
		chest(3, "last one", "it has the last chest's things in it", (n, all) -> {
			List<ItemStack> last = List.copyOf(before);
			before.clear();
			all.forEach(s -> before.add(s.copy()));
			return filled(new ArrayList<>(last)).isEmpty() ? null : last;
		});
		chest(3, "their pockets", "it has exactly what they're carrying in it", (n, all) -> {
			List<ItemStack> out = new ArrayList<>();
			for (int i = 9; i < 36; i++) {
				out.add(n.p.getInventory().getItem(i).copy());
			}
			return only(out, true);
		});
		chest(3, "shuffled", "the same things, in different places every time", (n, all) -> {
			Collections.shuffle(all);
			return only(all, true);
		});
		chest(3, "never full", "whatever's in the first slot has filled every gap", (n, all) -> {
			List<ItemStack> has = filled(all);
			all.replaceAll(s -> s.isEmpty() && !has.isEmpty() ? has.getFirst().copy() : s);
			return only(all, true);
		});
		chest(4, "one kind", "everything in it is the same thing", (n, all) -> {
			List<ItemStack> has = filled(all);
			if (has.size() < 2) {
				return null;
			}
			ItemStack one = n.any(has);
			all.replaceAll(s -> s.isEmpty() ? s : one.copyWithCount(Math.min(s.getCount(), one.getMaxStackSize())));
			return all;
		});
		chest(4, "their hotbar", "it's their own hotbar, three times", (n, all) -> {
			for (int i = 0; i < all.size(); i++) {
				all.set(i, n.p.getInventory().getItem(i % 9).copy());
			}
			return only(all, true);
		});
		int[] opened = {0};
		chest(4, "another egg", "there's one more egg in it than last time", (n, all) -> {
			int left = ++opened[0] % 20;
			for (int i = 0; i < all.size() && left > 0; i++) {
				if (all.get(i).isEmpty()) {
					all.set(i, new ItemStack(Fx.item("egg")));
					left--;
				}
			}
			return all;
		});
		chest(5, "a chest of chests", "there are only chests in it", (n, all) -> new ArrayList<>(Collections.nCopies(all.size(), new ItemStack(Fx.item("chest")))));
		chest(5, "their head", "it's full of heads", (n, all) -> new ArrayList<>(Collections.nCopies(all.size(), new ItemStack(Fx.item("player_head")))));
		chest(5, "a smile", "what's in it is arranged in a smiley face", (n, all) -> {
			List<ItemStack> has = filled(all);
			ItemStack with = has.isEmpty() ? new ItemStack(Fx.item("dandelion")) : has.getFirst();
			String face = "..#...#.....................#.....#...#####..";
			String small = "..#...#...#.....#...#####..";
			String use = all.size() >= 45 ? face : small;
			List<ItemStack> out = new ArrayList<>();
			for (int i = 0; i < all.size(); i++) {
				out.add(i < use.length() && use.charAt(i) == '#' ? with.copy() : ItemStack.EMPTY);
			}
			return out;
		});
	}

	/** Something about their hotbar is different after they've had a menu open. */
	private static void pocket(int level, String id, String text, Predicate<Ctx> act) {
		memory(level, "pocket " + id, "after they next shut a chest or the like, " + text, c -> {
			if (c.p.hasInfiniteMaterials()) {
				return false;
			}
			Triggers.attempt(c, On.CLOSE, 1, 45, act);
			return true;
		});
	}

	private static ItemStack slot(Ctx c, int slot) {
		return c.p.getInventory().getItem(slot);
	}

	private static List<Integer> held(Ctx c, Predicate<ItemStack> test) {
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			if (!slot(c, i).isEmpty() && test.test(slot(c, i))) {
				out.add(i);
			}
		}
		return out;
	}

	private static void pockets() {
		pocket(1, "one gone", "one stack in their hotbar has one less in it", n -> {
			Integer at = n.any(held(n, s -> s.getCount() > 2));
			return at != null && Fx.fakeItem(n, at, 900, s -> s.copyWithCount(s.getCount() - 1));
		});
		pocket(1, "neighbours", "two things next to each other in their hotbar have swapped", n -> {
			for (int i = 0; i < 8; i++) {
				int at = i;
				if (!slot(n, i).isEmpty() && !slot(n, i + 1).isEmpty() && !ItemStack.matches(slot(n, i), slot(n, i + 1))) {
					return Fx.fakeItem(n, at, 600, s -> slot(n, at + 1).copy()) & Fx.fakeItem(n, at + 1, 600, s -> slot(n, at).copy());
				}
			}
			return false;
		});
		pocket(2, "full circle", "their hotbar is back to front", n -> {
			boolean any = false;
			for (int i = 0; i < 9; i++) {
				int at = i;
				any |= Fx.fakeItem(n, i, 400, s -> slot(n, 8 - at).copy());
			}
			return any;
		});
		pocket(2, "as new", "a worn tool is as good as new", n -> {
			Integer at = n.any(held(n, ItemStack::isDamaged));
			return at != null && Fx.fakeItem(n, at, 900, s -> {
				s.setDamageValue(0);
				return s;
			});
		});
		pocket(3, "not there", "one thing in their hotbar isn't there for ten seconds", n -> {
			Integer at = n.any(held(n, s -> true));
			return at != null && Fx.fakeItem(n, at, 200, s -> ItemStack.EMPTY);
		});
		pocket(3, "twins", "something in their hotbar is in the next slot along as well", n -> {
			for (int i : held(n, s -> true)) {
				if (i < 8 && slot(n, i + 1).isEmpty()) {
					return Fx.fakeItem(n, i + 1, 600, s -> slot(n, i).copy());
				}
			}
			return false;
		});
		pocket(4, "all the same", "everything in their hotbar is whatever was in the first slot", n -> {
			List<Integer> all = held(n, s -> true);
			boolean any = false;
			for (int i = 0; i < 9 && !all.isEmpty(); i++) {
				any |= Fx.fakeItem(n, i, 300, s -> slot(n, all.getFirst()).copy());
			}
			return any;
		});
		pocket(5, "countdown", "every stack in their hotbar counts down to one", n -> {
			List<Integer> all = held(n, s -> s.getCount() > 1);
			all.forEach(at -> {
				int many = Math.min(20, slot(n, at).getCount());
				for (int i = 1; i < many; i++) {
					int left = many - i;
					n.later(i * 6, m -> Fx.send(m.p, new net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket(at, slot(m, at).copyWithCount(left))));
				}
				n.undo(200, m -> Fx.realItem(m.p, at));
			});
			return !all.isEmpty();
		});
	}

	private static void sign(int level, String id, String text, BiFunction<Ctx, Integer, java.util.function.UnaryOperator<String>> change) {
		memory(level, "sign " + id, "every time they look away from a sign, " + text, c -> {
			var sign = Words.sign(c, false);
			if (sign == null) {
				return false;
			}
			Strange.glances(c, 2400, () -> Vec3.atCenterOf(sign.getBlockPos()), (n, i) -> {
				if (sign.isRemoved()) {
					return false;
				}
				var made = sign.getText(SignTextSlot.FRONT).asMutable();
				var how = change.apply(n, i);
				for (int line = 0; line < 4; line++) {
					made.modifyLine(line, old -> Component.literal(how.apply(old.getString())));
				}
				Words.fakeSign(n, sign, made.asImmutable(), LONG);
				return true;
			});
			return true;
		});
	}

	private static void signs() {
		sign(1, "a letter short", "it's missing one more letter at the end", (n, i) -> s -> s.substring(0, Math.max(0, s.length() - (i % 5 + 1))));
		sign(2, "neighbours", "a different pair of letters has swapped", (n, i) -> s -> s.length() < 3 ? s : s.substring(0, i % (s.length() - 1)) + s.charAt(i % (s.length() - 1) + 1) + s.charAt(i % (s.length() - 1)) + s.substring(i % (s.length() - 1) + 2));
		sign(3, "alphabet", "its letters are in alphabetical order, then normal again", (n, i) -> s -> i % 2 == 1 ? s : s.chars().sorted().collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString().strip());
		sign(3, "backwards", "it's written backwards, then normal again", (n, i) -> s -> i % 2 == 1 ? s : new StringBuilder(s).reverse().toString());
		sign(4, "keeps count", "it says how many times they've looked", (n, i) -> {
			int[] line = {0};
			return s -> line[0]++ == 1 ? "Seen: " + (i + 1) : line[0] == 1 ? "You" : "";
		});
		sign(5, "answers", "it's further through a conversation", (n, i) -> {
			String[] words = {"Oh. You're back", "Stop looking", "I can't work when", "you're watching", "Go on. Turn round", "Nope. Still here"};
			int[] line = {0};
			return s -> line[0]++ == 1 ? words[i % words.length] : "";
		});
	}

	public static void add() {
		swaps();
		turning();
		moving();
		counting();
		animals();
		chests();
		pockets();
		signs();
	}
}
