package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Prank;
import io.github.somethingsoff.Real;
import io.github.somethingsoff.Triggers;
import io.github.somethingsoff.Triggers.On;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.somethingsoff.pranks.Kit.*;

/** Level 1, "huh, that's weird". Small, real, and nothing anyone could prove. Nearly all of it stays put. */
public final class One {
	private One() {
	}

	private static void add(Kind kind, String id, String text, Prank.Act act) {
		Library.add(1, kind, id, text, act);
	}

	/** One small block turns up on the ground outdoors while they're looking elsewhere. */
	private static boolean outside(Ctx c, String block) {
		BlockPos at = outdoors(c, 6);
		if (at == null || !state(block).canSurvive(c.level, at)) {
			return false;
		}
		away(c, Vec3.atCenterOf(at), n -> Real.put(n, at, state(block)));
		return true;
	}

	public static void add() {
		things();
		home();
		company();
		moments();
	}

	private static void things() {
		add(Kind.THING, "worn path", "the way they always walk slowly turns into a real path", c -> {
			Map<BlockPos, Integer> steps = new HashMap<>();
			for (var spot : Triggers.trail(c.id())) {
				BlockPos under = BlockPos.containing(spot.at()).below();
				if (spot.world() == c.level && c.level.isLoaded(under) && c.level.getBlockState(under).is(Blocks.GRASS_BLOCK) && c.level.getBlockState(under.above()).getCollisionShape(c.level, under.above()).isEmpty()) {
					steps.merge(under, 1, Integer::sum);
				}
			}
			List<BlockPos> most = steps.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(26).map(Map.Entry::getKey).toList();
			if (most.size() < 8) {
				return false;
			}
			int[] next = {0};
			c.repeat(30, 6000, n -> {
				BlockPos pos = most.get(next[0]);
				if (offscreen(n, Vec3.atCenterOf(pos)) || Ctx.hurry) {
					if (Real.free(n.level, pos.above())) {
						Real.swap(n, pos.above(), Blocks.AIR.defaultBlockState());
					}
					Real.swap(n, pos, Blocks.DIRT_PATH.defaultBlockState());
					next[0]++;
				}
				return next[0] < most.size();
			});
			return true;
		});
		add(Kind.THING, "torch ahead", "a lit torch in a cave they haven't been in yet", c -> {
			BlockPos at = c.openSky() || c.p.getY() > 50 ? null : spot(c, 7, up -> c.level.getMaxLocalRawBrightness(up) < 5);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> Real.put(n, at, Blocks.TORCH.defaultBlockState()));
			return true;
		});
		add(Kind.THING, "fence post", "one fence post, on its own, in the middle of nowhere", c -> outside(c, "oak_fence"));
		add(Kind.THING, "pumpkin", "a single pumpkin that wasn't there", c -> outside(c, "pumpkin"));
		add(Kind.THING, "doorstep plant", "a potted plant appears by their front door", c -> {
			BlockPos door = door(c);
			if (door == null) {
				return false;
			}
			for (Direction side : Direction.Plane.HORIZONTAL) {
				for (Direction along : List.of(side.getClockWise(), side.getCounterClockWise())) {
					BlockPos at = door.relative(side).relative(along);
					if (c.level.getBlockState(at).isAir() && sky(c, at) && c.level.getBlockState(at.below()).isFaceSturdy(c.level, at.below(), Direction.UP)) {
						away(c, Vec3.atCenterOf(at), n -> Real.put(n, at, n.any(List.of(Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_FERN)).defaultBlockState()));
						return true;
					}
				}
			}
			return false;
		});
		add(Kind.THING, "tree button", "a button on a tree. it clicks. nothing happens", c -> onTree(c, "oak_button[face=wall,facing=%s]", 0));
		add(Kind.THING, "two rungs", "the bottom two rungs of a ladder, up a tree", c -> {
			BlockPos log = trunk(c);
			if (log == null || !c.level.getBlockState(log.above()).is(BlockTags.LOGS)) {
				return false;
			}
			Direction way = towards(c, log);
			away(c, Vec3.atCenterOf(log), n -> {
				Real.put(n, log.relative(way), state("ladder[facing=" + way.getName() + "]"));
				Real.put(n, log.above().relative(way), state("ladder[facing=" + way.getName() + "]"));
			});
			return true;
		});
		add(Kind.THING, "stepping stones", "a few mossy stones set neatly into the grass, going nowhere", c -> {
			BlockPos at = outdoors(c, 6);
			if (at == null) {
				return false;
			}
			Direction way = towards(c, at).getClockWise();
			List<BlockPos> stones = new ArrayList<>();
			for (int i = -2; i <= 2; i++) {
				BlockPos pos = at.below().relative(way, i * 2);
				if (c.level.getBlockState(pos).is(Blocks.GRASS_BLOCK) && Real.free(c.level, pos.above())) {
					stones.add(pos);
				}
			}
			if (stones.size() < 3) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> stones.forEach(pos -> Real.swap(n, pos, Blocks.MOSSY_COBBLESTONE.defaultBlockState())));
			return true;
		});
		add(Kind.THING, "tree lantern", "a lantern hanging in a tree", c -> {
			BlockPos leaf = c.any(c.seen(s -> s.is(BlockTags.LEAVES)).stream().filter(pos -> pos.getY() > c.p.getBlockY() && Real.free(c.level, pos.below())).toList());
			if (leaf == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(leaf.below()), n -> Real.put(n, leaf.below(), state("lantern[hanging=true]")));
			return true;
		});
		add(Kind.THING, "one carved stone", "one block of the cave wall is neatly carved", c -> {
			BlockPos at = c.openSky() ? null : c.any(c.seen(s -> s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE)));
			if (at == null) {
				return false;
			}
			boolean deep = c.level.getBlockState(at).is(Blocks.DEEPSLATE);
			away(c, Vec3.atCenterOf(at), n -> Real.swap(n, at, (deep ? Blocks.CHISELED_DEEPSLATE : Blocks.CHISELED_STONE_BRICKS).defaultBlockState()));
			return true;
		});
		add(Kind.THING, "patch of snow", "a small patch of snow that hasn't noticed what the weather is like", c -> {
			BlockPos at = outdoors(c, 6);
			if (at == null || c.level.getBiome(at).value().coldEnoughToSnow(at, c.level.getSeaLevel())) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
					if (n.rnd.nextInt(4) > 0 && Blocks.SNOW.defaultBlockState().canSurvive(n.level, pos)) {
						Real.put(n, pos.immutable(), Blocks.SNOW.defaultBlockState());
					}
				}
			});
			return true;
		});
		add(Kind.THING, "one wheat", "one square of farmland with one fully grown wheat, miles from any farm", c -> {
			BlockPos at = c.seen(s -> s.is(BlockTags.CROPS)).isEmpty() ? outdoors(c, 7) : null;
			if (at == null || !c.level.getBlockState(at.below()).is(BlockTags.DIRT) && !c.level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				Real.swap(n, at.below(), Blocks.FARMLAND.defaultBlockState());
				Real.put(n, at, state("wheat[age=7]"));
			});
			return true;
		});
		add(Kind.THING, "swept leaves", "someone has raked the leaves into a tidy little pile", c -> {
			BlockPos at = c.seen(s -> s.is(BlockTags.LEAVES)).isEmpty() ? null : outdoors(c, 6);
			if (at == null) {
				return false;
			}
			BlockState leaf = c.any(c.seen(s -> s.is(BlockTags.LEAVES))) instanceof BlockPos l ? c.level.getBlockState(l).trySetValue(BlockStateProperties.PERSISTENT, true) : null;
			away(c, Vec3.atCenterOf(at), n -> {
				Real.put(n, at, leaf);
				Real.put(n, at.east(), leaf);
				Real.put(n, at.south(), leaf);
				Real.put(n, at.above(), leaf);
			});
			return true;
		});
		add(Kind.THING, "beached boat", "a boat, parked on dry land, a long way from any water", c -> {
			BlockPos at = c.seen(s -> s.is(Blocks.WATER)).isEmpty() ? outdoors(c, 8) : null;
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> stay(n, "oak_boat", Vec3.atBottomCenterOf(at), e -> {
			}));
			return true;
		});
		add(Kind.THING, "nest on a tree", "a bee nest on a tree they've walked past before", c -> onTree(c, "bee_nest[facing=%s]", 2));
	}

	/** Puts something on the side of a trunk, {@code up} blocks above head height. */
	private static boolean onTree(Ctx c, String block, int up) {
		BlockPos log = trunk(c);
		if (log == null) {
			return false;
		}
		BlockPos on = log.above(up);
		Direction way = towards(c, log);
		if (!c.level.getBlockState(on).is(BlockTags.LOGS) || !Real.free(c.level, on.relative(way))) {
			return false;
		}
		away(c, Vec3.atCenterOf(on.relative(way)), n -> Real.put(n, on.relative(way), state(block.formatted(way.getName()))));
		return true;
	}

	private static void home() {
		add(Kind.HOME, "door ajar", "a door they shut is open. or one they left open is shut", c -> {
			BlockPos door = door(c);
			if (door == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(door), n -> swing(n, door, !n.level.getBlockState(door).getValueOrElse(BlockStateProperties.OPEN, true)));
			return true;
		});
		add(Kind.HOME, "candle", "a candle or campfire that was lit is out, or the other way round", c -> {
			BlockPos at = c.pick(s -> s.is(BlockTags.CANDLES) || s.is(BlockTags.CAMPFIRES) && !s.getValue(BlockStateProperties.WATERLOGGED));
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				BlockState s = n.level.getBlockState(at);
				if (s.hasProperty(BlockStateProperties.LIT)) {
					Real.alter(n, at, s.cycle(BlockStateProperties.LIT));
				}
			});
			return true;
		});
		add(Kind.HOME, "shuffled along", "everything in one of their chests has moved along by one", c -> {
			Box box = box(c, 3);
			if (box == null) {
				return false;
			}
			int size = box.in().getContainerSize();
			ItemStack last = box.in().getItem(size - 1);
			for (int i = size - 1; i > 0; i--) {
				box.in().setItem(i, box.in().getItem(i - 1));
			}
			box.in().setItem(0, last);
			box.in().setChanged();
			return true;
		});
		add(Kind.HOME, "feather in the chest", "one feather in a chest. they don't keep feathers in there", c -> {
			Box box = box(c, 1);
			return box != null && box.add(c, item("feather", 1));
		});
		add(Kind.HOME, "keen crop", "one plant in the field has finished growing all by itself", c -> {
			BlockPos at = c.pick(s -> s.getBlock() instanceof CropBlock crop && !crop.isMaxAge(s));
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> {
				if (n.level.getBlockState(at).getBlock() instanceof CropBlock crop) {
					Real.alter(n, at, crop.getStateForAge(crop.getMaxAge()));
				}
			});
			return true;
		});
		add(Kind.HOME, "crooked frame", "the item in a frame has been turned a bit", c -> {
			ItemFrame frame = c.one(c.watched(ItemFrame.class, 10, f -> !f.getItem().isEmpty() && !f.hasFramedMap()), false);
			if (frame == null) {
				return false;
			}
			away(c, frame.position(), n -> frame.setRotation((frame.getRotation() + 1) % 8));
			return true;
		});
		add(Kind.HOME, "corner cobweb", "a cobweb up in the corner. nobody has been dusting", c -> {
			BlockPos floor = indoors(c, 3);
			if (floor == null) {
				return false;
			}
			BlockPos best = null;
			for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-5, 1, -5), floor.offset(5, 5, 5))) {
				if (c.level.getBlockState(pos).isAir() && c.level.getBlockState(pos.above()).isSolidRender() && !sky(c, pos)
						&& Direction.Plane.HORIZONTAL.stream().filter(d -> c.level.getBlockState(pos.relative(d)).isSolidRender()).count() == 2 && c.clear(Vec3.atCenterOf(pos))) {
					best = pos.immutable();
				}
			}
			BlockPos at = best;
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> Real.put(n, at, Blocks.COBWEB.defaultBlockState()));
			return true;
		});
		add(Kind.HOME, "bedside flower", "they wake up and there's a flower in a pot by the bed", c -> {
			Triggers.attempt(c, On.WAKE, 1, 30, n -> {
				for (BlockPos pos : BlockPos.betweenClosed(n.p.blockPosition().offset(-2, 0, -2), n.p.blockPosition().offset(2, 1, 2))) {
					if (n.level.getBlockState(pos).isAir() && n.level.getBlockState(pos.below()).isSolidRender() && pos.distSqr(n.p.blockPosition()) > 2) {
						return Real.put(n, pos.immutable(), n.any(List.of(Blocks.POTTED_POPPY, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_OXEYE_DAISY)).defaultBlockState());
					}
				}
				return false;
			});
			return !c.seen(s -> s.is(BlockTags.BEDS)).isEmpty();
		});
	}

	private static void company() {
		add(Kind.ANIMAL, "the cat", "a cat turns up, sits down, and watches. it isn't leaving", c -> {
			BlockPos at = outdoors(c, 8);
			if (at == null) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), n -> stay(n, "cat", Vec3.atBottomCenterOf(at), (net.minecraft.world.entity.animal.feline.Cat cat) -> {
				cat.setNoAi(true);
				cat.setInSittingPose(true);
				turn(cat, n.p.getEyePosition());
				watch(n, cat, 24000);
			}));
			return true;
		});
		add(Kind.ANIMAL, "already sheared", "one of the sheep has already been sheared", c -> {
			Sheep sheep = c.one(c.watched(Sheep.class, 20, s -> !s.isSheared() && !s.isBaby()), false);
			if (sheep == null) {
				return false;
			}
			away(c, sheep.position(), n -> sheep.setSheared(true));
			return true;
		});
		add(Kind.ANIMAL, "everyone looks", "every animal around turns to look at them, then carries on", c -> {
			List<Animal> all = c.watched(Animal.class, 20, a -> !a.isNoAi());
			if (all.size() < 2) {
				return false;
			}
			c.repeat(2, 50, n -> {
				all.forEach(a -> a.getLookControl().setLookAt(n.p, 60, 60));
				return true;
			});
			return true;
		});
		add(Kind.GERALD, "over there", "a chicken in the distance, looking this way. then it isn't there", c -> {
			Vec3 at = c.standing(0, 60, 18, 28);
			return at != null && Fx.ghost(c, Fx.mob("chicken"), at, 1200, 16, true, e -> {
			}) != null;
		});
		add(Kind.GERALD, "an egg", "an egg on the ground, still warm, and no chicken in sight", c -> {
			BlockPos at = outdoors(c, 4);
			if (at == null || !c.around(net.minecraft.world.entity.animal.chicken.Chicken.class, 24, e -> true).isEmpty()) {
				return false;
			}
			away(c, Vec3.atCenterOf(at), "entity.chicken.egg", n -> drop(n, Vec3.atCenterOf(at), item("egg", 1), Vec3.ZERO));
			return true;
		});
	}

	/** Its head follows them round. */
	static void watch(Ctx c, net.minecraft.world.entity.Entity e, int ticks) {
		c.repeat(5, ticks, n -> {
			if (e.isRemoved()) {
				return false;
			}
			if (n.level == e.level() && n.p.distanceTo(e) < 40) {
				Fx.face(e, n.p.getEyePosition());
			}
			return true;
		});
	}

	private static void moments() {
		add(Kind.REACTION, "tidy forester", "where they cut down a tree, someone has planted a new one", c -> {
			Triggers.attempt(c, On.LOG, 1, 20, n -> {
				var dug = Triggers.dug(n.id());
				BlockPos log = dug.isEmpty() ? null : dug.getLast().pos();
				BlockPos.MutableBlockPos at = log == null ? n.p.blockPosition().mutable() : log.mutable();
				while (at.getY() > n.p.getY() - 3 && n.level.getBlockState(at.below()).getCollisionShape(n.level, at.below()).isEmpty()) {
					at.move(0, -1, 0);
				}
				BlockPos spot = at.immutable();
				var was = dug.isEmpty() ? null : dug.getLast().was();
				BlockState sapling = (was == null || was.is(Blocks.OAK_LOG) ? Blocks.OAK_SAPLING : was.is(Blocks.BIRCH_LOG) ? Blocks.BIRCH_SAPLING : was.is(Blocks.SPRUCE_LOG) ? Blocks.SPRUCE_SAPLING : Blocks.OAK_SAPLING).defaultBlockState();
				if (!sapling.canSurvive(n.level, spot)) {
					return false;
				}
				away(n, Vec3.atCenterOf(spot), m -> {
					if (m.p.position().distanceTo(Vec3.atCenterOf(spot)) > 2) {
						Real.put(m, spot, sapling);
					}
				});
				return true;
			});
			return !c.seen(s -> s.is(BlockTags.LOGS)).isEmpty();
		});
		add(Kind.REACTION, "one for free", "the next block they mine drops one extra", c -> {
			Triggers.attempt(c, On.BREAK, 1, 15, n -> {
				var dug = Triggers.dug(n.id());
				if (dug.isEmpty() || !Real.wild(dug.getLast().was())) {
					return false;
				}
				drop(n, Vec3.atCenterOf(dug.getLast().pos()), new ItemStack(dug.getLast().was().is(Blocks.GRASS_BLOCK) ? Blocks.DIRT : dug.getLast().was().getBlock()), new Vec3(0, 0.15, 0));
				return true;
			});
			return true;
		});
		add(Kind.BODY, "stubbed toe", "half a heart gone, for no reason, while just walking along", c -> {
			if (!c.moving() && !Ctx.hurry) {
				return false;
			}
			return hurt(c, 1, "generic");
		});
		add(Kind.SOUND, "chest in the next room", "a chest shuts somewhere in the house", c -> {
			if (!Kit.home(c)) {
				return false;
			}
			Fx.play(c.p, "block.chest.close", c.offset(180, 9, 1), 0.7f, 1);
			return true;
		});
		add(Kind.SOUND, "one more step", "one more footstep than they took", c -> {
			Triggers.attempt(c, On.STOP, 3, 10, n -> {
				BlockState under = n.level.getBlockState(n.p.blockPosition().below());
				if (under.isAir()) {
					return false;
				}
				var step = under.getSounds(n.level).stepSound();
				n.later(6, m -> step.ifPresent(s -> Fx.play(m.p, s.value().location().toString(), m.offset(180, 2.5, 0), 0.25f, 1)));
				return true;
			});
			return true;
		});
		add(Kind.SOUND, "someone mining", "underground, someone else is mining on the other side of the wall. they stop when the digging stops", c -> {
			if (c.openSky() || c.p.getY() > 55) {
				return false;
			}
			Vec3 at = c.offset(c.between(60, 300), 8, 0);
			for (int i = 0; i < 9; i++) {
				c.later(1 + i * 6, n -> Fx.play(n.p, "block.stone.hit", at, 0.6f, 0.6f));
			}
			c.later(56, n -> Fx.play(n.p, "block.stone.break", at, 0.8f, 0.8f));
			return true;
		});
		add(Kind.SOUND, "bird song", "a bird in a tree sings the same few notes over and over. it gets the last one wrong every time", c -> {
			BlockPos log = trunk(c);
			if (log == null) {
				return false;
			}
			Vec3 at = Vec3.atCenterOf(log.above(4));
			for (int i = 0; i < 4; i++) {
				c.later(1 + i * 90, n -> tune(n, "flute", "18:4 20:3 18:3 22:6 19:4", at, 0.7));
			}
			return true;
		});
		add(Kind.REACTION, "slow tune", "every chest they open plays one soft note. put together, it's a tune", c -> {
			int[] notes = {6, 10, 13, 18, 15, 13, 10, 11, 8, 6};
			int[] next = {0};
			Triggers.arm(c, On.OPEN, notes.length, 60, n -> noise(n, "block.note_block.harp", n.p.position(), 0.5, Math.pow(2, (notes[next[0]++ % notes.length] - 12) / 12.0)));
			return true;
		});
		add(Kind.SOUND, "music box", "a music box winds down somewhere close by. one note, then a gap, then nothing", c -> {
			Vec3 at = c.offset(150, 5, 1);
			int when = 1;
			int[] notes = {18, 17, 18, 15, 13, 11};
			for (int i = 0; i < notes.length; i++) {
				int note = notes[i];
				c.later(when, n -> noise(n, "block.note_block.chime", at, 0.45, Math.pow(2, (note - 12) / 12.0)));
				when += 5 + i * i * 2;
			}
			return true;
		});
		add(Kind.SOUND, "drip", "something is dripping. there's no water", c -> {
			Vec3 at = c.offset(120, 3, 2);
			for (int i = 0; i < 7; i++) {
				c.later(1 + i * 38, n -> noise(n, "block.pointed_dripstone.drip_water", at, 1, 1));
			}
			return true;
		});
		add(Kind.ITEM, "bit of string", "there's a bit of string in their pocket. they never picked up any string", c -> {
			if (c.p.getInventory().contains(new ItemStack(net.minecraft.world.item.Items.STRING)) || c.p.getInventory().getFreeSlot() < 0) {
				return false;
			}
			c.p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.STRING));
			return true;
		});
		add(Kind.SOUND, "page turns", "somebody turns a page, just behind them", c -> {
			Fx.play(c.p, "item.book.page_turn", c.offset(180, 2.5, 1.4), 0.7f, 1);
			c.later(90, n -> Fx.play(n.p, "item.book.page_turn", n.offset(180, 2.5, 1.4), 0.7f, 1.05f));
			return true;
		});
		add(Kind.SKY, "shooting star", "one star comes loose and falls", c -> {
			if (!c.overworld() || !c.level.isDarkOutside() || c.level.isRaining()) {
				return false;
			}
			Vec3 from = c.offset(-25, 60, 46), to = c.offset(20, 60, 28);
			if (!c.clear(from.lerp(to, 0.5))) {
				return false;
			}
			for (int i = 0; i < 16; i++) {
				Vec3 at = from.lerp(to, i / 15.0);
				c.later(1 + i, n -> Fx.puff(n.p, Fx.particle("end_rod"), at, 0.1, 3));
			}
			return true;
		});
		add(Kind.ITEM, "found a button", "a button on the ground by their feet, as if it came off their coat", c -> {
			Vec3 at = c.floor(c.offset(180, 2, 0));
			if (at == null) {
				return false;
			}
			drop(c, at.add(0, 0.2, 0), item("oak_button", 1), Vec3.ZERO).setPickUpDelay(60);
			return true;
		});
	}

	/** Is anything of this sort within reach of a spot? */
	static <T extends net.minecraft.world.entity.Entity> boolean none(Ctx c, Class<T> type, Vec3 at, double range) {
		return c.level.getEntitiesOfClass(type, new AABB(at, at).inflate(range)).isEmpty();
	}
}
