package bellbreaker.home;

import java.util.List;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** A piece of the canyon that came through with a bell on it, in blocks. */
final class Shrine {
	private static final int R = 8, QUIET = Block.UPDATE_CLIENTS;

	private Shrine() {}

	private static int ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
		while (p.getY() > level.getMinY() + 1) {
			BlockState s = level.getBlockState(p.move(Direction.DOWN));
			if (!s.isAir() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.canBeReplaced() && s.isCollisionShapeFullBlock(level, p) || !s.getFluidState().isEmpty()) return p.getY();
		}
		return p.getY();
	}

	/** Builds it near the given place and says where the bell came to hang. */
	static BlockPos build(ServerLevel level, BlockPos about, int which) {
		RandomSource random = RandomSource.create(level.getSeed() + which);
		int cx = about.getX(), cz = about.getZ(), n = 0;
		// Land that is not there yet has no height. Normally the ending has had it made already.
		for (int x = cx - 16 >> 4; x <= cx + 16 >> 4; x++) for (int z = cz - 16 >> 4; z <= cz + 16 >> 4; z++) level.getChunk(x, z);
		int[] all = new int[25];
		for (int x = -8; x <= 8; x += 4) for (int z = -8; z <= 8; z += 4) all[n++] = ground(level, cx + x, cz + z);
		java.util.Arrays.sort(all);
		int y = Math.max(all[15], level.getSeaLevel()); // rather on a mound than in a hole
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = -R; x <= R; x++)
			for (int z = -R; z <= R; z++) {
				double d = Math.sqrt(x * x + z * z) + random.nextDouble() * 1.4;
				if (d > R + 0.4) continue;
				for (int up = y + 14; up > y; up--) if (!level.getBlockState(p.set(cx + x, up, cz + z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
				int bottom = Math.min(ground(level, cx + x, cz + z), y - 2);
				for (int h = y; h >= Math.max(bottom, y - 24); h--) level.setBlock(p.set(cx + x, h, cz + z), rock(h, y, random), QUIET);
			}
		// Banks around it are cut back, so it never sits in a hole.
		for (int x = -R - 7; x <= R + 7; x++)
			for (int z = -R - 7; z <= R + 7; z++) {
				double d = Math.sqrt(x * x + z * z) - R + random.nextDouble();
				if (d > 7.5) continue;
				int top = y + (int) (Math.max(0, d) * 1.1); // cells the floor's ragged edge left out are cleared here
				boolean cut = false;
				for (int up = y + 16; up > top; up--) if (!level.getBlockState(p.set(cx + x, up, cz + z)).isAir()) {
					cut |= !level.getBlockState(p).is(BlockTags.LEAVES);
					level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
				}
				if (cut && !level.getBlockState(p.set(cx + x, top, cz + z)).isAir()) level.setBlock(p, (random.nextInt(3) == 0 ? Blocks.COARSE_DIRT : Blocks.RED_SAND).defaultBlockState(), QUIET);
			}
		// Broken pillars in a ring, taller with every bell.
		for (int i = 0; i < 6; i++) {
			double a = i * Math.PI / 3 + 0.3 + 0.25 * random.nextDouble();
			int x = cx + (int) Math.round(6 * Math.cos(a)), z = cz + (int) Math.round(6 * Math.sin(a)), tall = 2 + which + random.nextInt(4);
			for (int h = 1; h <= tall; h++)
				for (int s = 0; s < 4; s++) if (h < tall || random.nextInt(3) == 0) level.setBlock(p.set(x + s % 2, y + h, z + s / 2), rock(y + h, y + 99, random), QUIET);
		}
		// The frame the bell hangs from.
		BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
		for (int s : new int[] {-2, 2}) {
			level.setBlock(p.set(cx + s, y + 1, cz), Blocks.CHISELED_RED_SANDSTONE.defaultBlockState(), QUIET);
			for (int h = 2; h <= 4; h++) level.setBlock(p.set(cx + s, y + h, cz), log, QUIET);
		}
		for (int x = -3; x <= 3; x++) level.setBlock(p.set(cx + x, y + 5, cz), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), QUIET);
		// A roof over it with its ends turned up, braces, and lanterns on chains.
		BlockState stairs = Blocks.DARK_OAK_STAIRS.defaultBlockState();
		for (int s : new int[] {-1, 1}) {
			for (int x = -4; x <= 4; x++) level.setBlock(p.set(cx + x, y + 5, cz + s), stairs.setValue(StairBlock.FACING, s < 0 ? Direction.SOUTH : Direction.NORTH), QUIET);
			Direction out = s < 0 ? Direction.WEST : Direction.EAST;
			level.setBlock(p.set(cx + 4 * s, y + 5, cz), Blocks.DARK_OAK_PLANKS.defaultBlockState(), QUIET);
			level.setBlock(p.set(cx + 4 * s, y + 6, cz), stairs.setValue(StairBlock.FACING, out), QUIET);
			level.setBlock(p.set(cx + s, y + 4, cz), stairs.setValue(StairBlock.FACING, out).setValue(StairBlock.HALF, Half.TOP), QUIET);
			level.setBlock(p.set(cx + 3 * s, y + 4, cz), Blocks.IRON_CHAIN.defaultBlockState(), QUIET);
			level.setBlock(p.set(cx + 3 * s, y + 3, cz), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), QUIET);
		}
		for (int x = -3; x <= 3; x++) level.setBlock(p.set(cx + x, y + 6, cz), Blocks.DARK_OAK_SLAB.defaultBlockState(), QUIET);
		// Behind it the ribs of something that came through long before.
		BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();
		for (int i = 0; i < 2 + which / 2; i++)
			for (int s : new int[] {-1, 1}) {
				int z = cz - 3 - 2 * i, tall = 4 - i + which / 2;
				for (int h = 1; h <= tall; h++) level.setBlock(p.set(cx + s * (h == 1 ? 4 : 5), y + h, z), bone, QUIET);
				level.setBlock(p.set(cx + s * 4, y + tall + 1, z), bone.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), QUIET);
				if (random.nextInt(3) > 0) level.setBlock(p.set(cx + s * 3, y + tall + 1, z), bone.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), QUIET);
			}
		// What people have worn into the ground around it, and what grows where they do not walk.
		for (int x = -R; x <= R; x++)
			for (int z = -R; z <= R; z++) {
				double d = Math.sqrt(x * x + z * z);
				if (d < 2.4 + 0.8 * random.nextDouble()) level.setBlock(p.set(cx + x, y, cz + z), (x == 0 && z == 0 ? Blocks.CHISELED_RED_SANDSTONE : random.nextInt(3) == 0 ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.CUT_RED_SANDSTONE).defaultBlockState(), QUIET);
				else if (d > 3.5 && d < R - 0.5 && random.nextInt(9) == 0 && level.getBlockState(p.set(cx + x, y, cz + z)).is(Blocks.RED_SAND) && level.getBlockState(p.set(cx + x, y + 1, cz + z)).isAir())
					level.setBlock(p, (random.nextInt(3) == 0 ? Blocks.RED_SANDSTONE_SLAB : Blocks.DEAD_BUSH).defaultBlockState(), QUIET);
			}
		// Smoke, to be seen from far away.
		for (int s : new int[] {-1, 1}) {
			level.setBlock(p.set(cx + 5 * s, y, cz + 2), Blocks.HAY_BLOCK.defaultBlockState(), QUIET);
			level.setBlock(p.set(cx + 5 * s, y + 1, cz + 2), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true), Block.UPDATE_ALL);
		}
		BlockPos bell = new BlockPos(cx, y + 4, cz);
		hang(level, bell);
		return bell;
	}

	static void hang(ServerLevel level, BlockPos bell) {
		if (level.getBlockState(bell.above()).isAir()) level.setBlock(bell.above(), Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), Block.UPDATE_ALL);
		level.setBlock(bell, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING), Block.UPDATE_ALL);
	}

	/** The canyon's layers. */
	private static BlockState rock(int h, int top, RandomSource random) {
		if (h == top) return (random.nextInt(4) == 0 ? Blocks.RED_SANDSTONE : random.nextInt(5) == 0 ? Blocks.COARSE_DIRT : Blocks.RED_SAND).defaultBlockState();
		if (h == top - 1) return Blocks.RED_SANDSTONE.defaultBlockState();
		return (switch (Math.floorMod(h, 6)) {
			case 0, 1 -> Blocks.TERRACOTTA;
			case 2 -> Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.ORANGE);
			case 3 -> Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BROWN);
			case 4 -> Blocks.RED_SANDSTONE;
			default -> Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.RED);
		}).defaultBlockState();
	}

	/** Something to go on with, better at every bell. */
	static void reward(ServerLevel level, BlockPos bell, int which) {
		BlockPos at = bell.offset(0, -3, 1);
		level.setBlock(at, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		if (!(level.getBlockEntity(at) instanceof ChestBlockEntity chest)) return;
		List<ItemStack> loot = switch (which) {
			case 0 -> List.of(new ItemStack(Items.IRON_INGOT, 14), new ItemStack(Items.BREAD, 10), new ItemStack(Items.ARROW, 24), new ItemStack(Items.BOW), new ItemStack(Items.COAL, 12), new ItemStack(Items.SHIELD));
			case 1 -> List.of(new ItemStack(Items.IRON_INGOT, 18), new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.COOKED_BEEF, 14), new ItemStack(Items.ARROW, 40), new ItemStack(Items.GOLDEN_APPLE, 1), new ItemStack(Items.EXPERIENCE_BOTTLE, 12));
			default -> List.of(new ItemStack(Items.DIAMOND, 9), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.COOKED_BEEF, 24), new ItemStack(Items.ARROW, 64), new ItemStack(Items.EXPERIENCE_BOTTLE, 24), new ItemStack(Items.OBSIDIAN, 10));
		};
		chest.setLootTable(which == 2 ? BuiltInLootTables.STRONGHOLD_CORRIDOR : BuiltInLootTables.SIMPLE_DUNGEON, level.getRandom().nextLong());
		chest.unpackLootTable(null);
		RandomSource random = level.getRandom();
		for (ItemStack s : loot) {
			for (int i = 0; i < 60; i++) {
				int slot = random.nextInt(27);
				if (i < 59 && !chest.getItem(slot).isEmpty()) continue;
				chest.setItem(slot, s);
				break;
			}
		}
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, bell.getX() + 0.5, bell.getY(), bell.getZ() + 0.5, 60, 0.6, 0.8, 0.6, 0.3);
	}

	/** Thrown up out of where the big one fell, some for each of them. */
	static void spoils(ServerLevel level, Vec3 at, int players) {
		RandomSource random = level.getRandom();
		for (int n = 0; n < players; n++)
			for (ItemStack s : List.of(new ItemStack(Items.NETHERITE_INGOT, 2), new ItemStack(Items.DIAMOND, 4), new ItemStack(Items.DIAMOND, 4), new ItemStack(Items.DIAMOND, 4), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.TOTEM_OF_UNDYING),
				new ItemStack(Items.GOLD_INGOT, 16), new ItemStack(Items.EMERALD, 12), new ItemStack(Items.EXPERIENCE_BOTTLE, 16))) {
				ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, s);
				double a = random.nextDouble() * 6.28, v = 0.1 + 0.14 * random.nextDouble();
				e.setDeltaMovement(v * Math.cos(a), 0.5 + 0.25 * random.nextDouble(), v * Math.sin(a));
				e.setPickUpDelay(30);
				e.setGlowingTag(true);
				e.setUnlimitedLifetime();
				level.addFreshEntity(e);
			}
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y, at.z, 120, 0.6, 0.6, 0.6, 0.6);
	}

	static void firework(ServerLevel level, BlockPos at) {
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(FireworkExplosion.Shape.LARGE_BALL, IntList.of(0xFFA42C, 0xEE5A18), IntList.of(0xFFE9A0), true, true))));
		level.addFreshEntity(new FireworkRocketEntity(level, at.getX(), at.getY(), at.getZ(), rocket));
	}
}
