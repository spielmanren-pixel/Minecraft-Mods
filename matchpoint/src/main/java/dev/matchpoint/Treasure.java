package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Chests with loot all over the map, there from the start and filled again every so often. The closer to the middle,
 * the better what's in them, so the good things are where the trouble is.
 */
final class Treasure {
	/** Something to find: how good it is, from 0 for a chest at the edge to 2 for one in the middle, and how many at most. */
	private record Find(Item item, int tier, int most, int weight) {
	}

	private static final List<Find> WEAPONS = List.of(new Find(Items.WOODEN_SWORD, 0, 1, 3), new Find(Items.WOODEN_AXE, 0, 1, 2), new Find(Items.STONE_SWORD, 0, 1, 3), new Find(Items.STONE_AXE, 0, 1, 2), new Find(Items.GOLDEN_SWORD, 0, 1, 1),
		new Find(Items.STONE_SWORD, 1, 1, 3), new Find(Items.IRON_SWORD, 1, 1, 3), new Find(Items.IRON_AXE, 1, 1, 2), new Find(Items.BOW, 1, 1, 3), new Find(Items.CROSSBOW, 1, 1, 2), new Find(Items.FISHING_ROD, 1, 1, 1),
		new Find(Items.IRON_SWORD, 2, 1, 3), new Find(Items.DIAMOND_SWORD, 2, 1, 2), new Find(Items.DIAMOND_AXE, 2, 1, 1), new Find(Items.BOW, 2, 1, 3), new Find(Items.TRIDENT, 2, 1, 1));
	private static final List<Find> ARMOR = List.of(new Find(Items.LEATHER_HELMET, 0, 1, 2), new Find(Items.LEATHER_CHESTPLATE, 0, 1, 2), new Find(Items.LEATHER_LEGGINGS, 0, 1, 2), new Find(Items.LEATHER_BOOTS, 0, 1, 2), new Find(Items.CHAINMAIL_HELMET, 0, 1, 1), new Find(Items.CHAINMAIL_BOOTS, 0, 1, 1),
		new Find(Items.CHAINMAIL_CHESTPLATE, 1, 1, 2), new Find(Items.CHAINMAIL_LEGGINGS, 1, 1, 2), new Find(Items.IRON_HELMET, 1, 1, 2), new Find(Items.IRON_BOOTS, 1, 1, 2), new Find(Items.IRON_LEGGINGS, 1, 1, 1), new Find(Items.SHIELD, 1, 1, 2),
		new Find(Items.IRON_CHESTPLATE, 2, 1, 3), new Find(Items.IRON_LEGGINGS, 2, 1, 3), new Find(Items.DIAMOND_HELMET, 2, 1, 2), new Find(Items.DIAMOND_BOOTS, 2, 1, 2), new Find(Items.DIAMOND_CHESTPLATE, 2, 1, 1), new Find(Items.SHIELD, 2, 1, 2));
	private static final List<Find> REST = List.of(new Find(Items.BREAD, 0, 4, 3), new Find(Items.APPLE, 0, 4, 3), new Find(Items.COOKED_CHICKEN, 0, 3, 2), new Find(Items.SNOWBALL, 0, 8, 2), new Find(Items.ARROW, 0, 6, 2), new Find(Items.OAK_PLANKS, 0, 16, 1), new Find(Items.COBWEB, 0, 2, 1),
		new Find(Items.COOKED_BEEF, 1, 4, 3), new Find(Items.ARROW, 1, 10, 4), new Find(Items.GOLDEN_APPLE, 1, 1, 2), new Find(Items.ENDER_PEARL, 1, 1, 1), new Find(Items.TNT, 1, 2, 1), new Find(Items.FLINT_AND_STEEL, 1, 1, 1), new Find(Items.WATER_BUCKET, 1, 1, 1),
		new Find(Items.GOLDEN_APPLE, 2, 3, 4), new Find(Items.ARROW, 2, 16, 4), new Find(Items.ENDER_PEARL, 2, 2, 3), new Find(Items.LAVA_BUCKET, 2, 1, 1), new Find(Items.WIND_CHARGE, 2, 4, 2), new Find(Items.TOTEM_OF_UNDYING, 2, 1, 1));

	private final Game game;
	private final List<BlockPos> chests = new ArrayList<>();

	Treasure(Game game) {
		this.game = game;
	}

	void clear() {
		chests.clear();
	}

	List<BlockPos> chests() {
		return chests;
	}

	private boolean on() {
		return game.settings.lootChests > 0 && game.settings.usesItems() && game.play == null;
	}

	/** Puts them all over the map, before anyone can move. */
	void place() {
		chests.clear();
		if (!on()) return;
		ServerLevel level = game.arenaLevel();
		List<Vec3> starts = game.contestants.values().stream().map(c -> c.spot).toList();
		// Further apart when there's room, closer together when there isn't.
		for (int apart = 14; apart >= 5 && chests.size() < game.settings.lootChests; apart -= 3) {
			for (int attempt = 0; attempt < game.settings.lootChests * 4 && chests.size() < game.settings.lootChests; attempt++) {
				BlockPos at = game.supplySpot(level);
				int far = apart;
				if (chests.stream().anyMatch(o -> o.distSqr(at) < far * far) || starts.stream().anyMatch(s -> s != null && at.distToCenterSqr(s) < 16)) continue;
				// Facing the middle, so running outwards you see the back of it.
				Vec3 to = Vec3.atCenterOf(game.center).subtract(Vec3.atCenterOf(at));
				level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.getApproximateNearest(to.x, 0, to.z)));
				chests.add(at.immutable());
			}
		}
		fill();
	}

	/** Ticks until they're filled again, or -1. */
	int refillIn(int clock) {
		int every = game.settings.lootRefill * 1200;
		return chests.isEmpty() || every <= 0 ? -1 : every - clock % every;
	}

	void tick(int clock) {
		if (chests.isEmpty()) return;
		int every = game.settings.lootRefill * 1200;
		if (every > 0 && clock > 0 && clock % every == 0) {
			fill();
			game.broadcast(Component.literal("Every chest is full again!").withStyle(ChatFormatting.GOLD));
			game.sound(SoundEvents.CHEST_OPEN, 1);
		} else if (every > 0 && game.settings.headsUp && clock % every == every - 200) game.headsUp("The chests are filled again in 10 seconds");
		// A glint now and then, so they catch the eye.
		if (clock % 30 == 0) for (BlockPos at : chests) {
			ServerLevel level = game.arenaLevel();
			if (level.getBlockEntity(at) instanceof ChestBlockEntity chest && !chest.isEmpty()) level.sendParticles(ParticleTypes.WAX_ON, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 2, 0.3, 0.2, 0.3, 0);
		}
	}

	private void fill() {
		ServerLevel level = game.arenaLevel();
		RandomSource random = level.getRandom();
		double far = chests.stream().mapToDouble(at -> Math.sqrt(at.distSqr(game.center))).max().orElse(1);
		for (BlockPos at : chests) {
			if (!(level.getBlockEntity(at) instanceof ChestBlockEntity chest)) continue;
			double out = Math.sqrt(at.distSqr(game.center)) / Math.max(1, far);
			int tier = out < 0.34 ? 2 : out < 0.7 ? 1 : 0;
			List<ItemStack> loot = new ArrayList<>();
			add(loot, WEAPONS, tier, random);
			add(loot, ARMOR, tier, random);
			if (random.nextFloat() < 0.6f) add(loot, ARMOR, tier, random);
			for (int i = 0; i < 2 + random.nextInt(2); i++) add(loot, REST, tier, random);
			chest.clearContent();
			List<Integer> slots = new ArrayList<>();
			for (int i = 0; i < chest.getContainerSize(); i++) slots.add(i);
			Collections.shuffle(slots, new java.util.Random(random.nextLong()));
			for (int i = 0; i < loot.size(); i++) chest.setItem(slots.get(i), loot.get(i));
		}
	}

	/** One thing of about this tier, unless it's banned. A bow comes with something to shoot. */
	private void add(List<ItemStack> loot, List<Find> from, int tier, RandomSource random) {
		int got = random.nextFloat() < 0.2f && tier > 0 ? tier - 1 : tier;
		List<Find> fits = from.stream().filter(f -> f.tier == got && game.itemRules.isAllowed(f.item)).toList();
		int all = fits.stream().mapToInt(Find::weight).sum();
		if (all == 0) return;
		int at = random.nextInt(all);
		for (Find f : fits) {
			at -= f.weight;
			if (at >= 0) continue;
			loot.add(new ItemStack(f.item, 1 + random.nextInt(f.most)));
			if ((f.item == Items.BOW || f.item == Items.CROSSBOW) && game.itemRules.isAllowed(Items.ARROW)) loot.add(new ItemStack(Items.ARROW, 6 + random.nextInt(8)));
			return;
		}
	}
}
