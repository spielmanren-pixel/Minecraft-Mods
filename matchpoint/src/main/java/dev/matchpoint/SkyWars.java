package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** An island and three chests for everyone, and better chests in the middle. Last one alive wins. */
final class SkyWars extends Play {
	/** Ticks until all chests are full again. */
	private static final int REFILL = 3000;
	private final List<BlockPos> chests = new ArrayList<>();
	/** Which chest a bot has looked into, by the bot and the place. */
	private final Set<String> looked = new HashSet<>();

	SkyWars(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.supplyMinutes = 0;
		s.graceSeconds = 0;
		s.dropLoot = true;
		s.afterDying = Settings.AfterDying.DROP;
		if (s.borderMinutes == 0) s.borderMinutes = 8;
	}

	@Override
	GameType mode() {
		return GameType.SURVIVAL;
	}

	/** Blocks from the middle to the islands, for this many of them. */
	static int ring(int islands) {
		return Math.max(24, (int) Math.ceil(islands * 17 / Math.TAU));
	}

	@Override
	int radius(int players) {
		return ring(players) + 14;
	}

	@Override
	String subtitle() {
		return "Loot your island, then go for the middle";
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		// Whoever comes back has something, at least.
		if (game.clock > 100) {
			put(p, 0, new ItemStack(Items.STONE_SWORD));
			put(p, 1, new ItemStack(Items.OAK_PLANKS, 32));
		}
	}

	@Override
	void start() {
		ServerLevel level = game.arenaLevel();
		int cx = game.center.getX() >> 4, cz = game.center.getZ() >> 4, reach = (reach() >> 4) + 1;
		for (int x = cx - reach; x <= cx + reach; x++) for (int z = cz - reach; z <= cz + reach; z++) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk == null) continue;
			for (var e : chunk.getBlockEntities().entrySet()) if (e.getValue() instanceof ChestBlockEntity && Math.abs(e.getKey().getY() - game.center.getY()) < 24) chests.add(e.getKey().immutable());
		}
		if (game.ownMap() != null) for (BlockPos at : chests) if (level.getBlockEntity(at) instanceof ChestBlockEntity chest && !chest.isEmpty()) theirs.add(at);
		fill();
	}

	/** For the tests. */
	java.util.Map<Boolean, List<List<String>>> inside() {
		java.util.Map<Boolean, List<List<String>>> all = new java.util.HashMap<>();
		for (BlockPos at : chests) if (game.arenaLevel().getBlockEntity(at) instanceof ChestBlockEntity chest) {
			List<String> what = new ArrayList<>();
			for (int i = 0; i < chest.getContainerSize(); i++) if (!chest.getItem(i).isEmpty()) what.add(chest.getItem(i).toString());
			all.computeIfAbsent(mid(at), k -> new ArrayList<>()).add(what);
		}
		return all;
	}

	/** On a map somebody built: what they put in a chest themselves stays in it. */
	private final Set<BlockPos> theirs = new HashSet<>();

	private boolean mid(BlockPos at) {
		if (game.ownMap() != null) return game.starts.stream().noneMatch(s -> Math.hypot(at.getX() + 0.5 - s.x, at.getZ() + 0.5 - s.z) < 13);
		return Math.hypot(at.getX() - game.center.getX(), at.getZ() - game.center.getZ()) < ring(game.starts == null ? game.contestants.size() : game.starts.size()) - 8;
	}

	@Override
	void tick() {
		if (game.clock > 0 && game.clock % REFILL == 0) {
			fill();
			looked.clear();
			game.broadcast(Component.literal("The chests are full again!").withStyle(ChatFormatting.GOLD));
			game.sound(SoundEvents.CHEST_OPEN, 1);
		} else if (game.clock % REFILL == REFILL - 200) game.headsUp("The chests refill in 10 seconds");
		if (every(30)) for (BlockPos at : chests) if (game.arenaLevel().getBlockEntity(at) instanceof ChestBlockEntity chest && !chest.isEmpty())
			game.arenaLevel().sendParticles(ParticleTypes.WAX_ON, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 2, 0.3, 0.2, 0.3, 0);
	}

	private void fill() {
		// An island's chests share what's in them, so everyone gets about the same.
		List<BlockPos> open = new ArrayList<>(chests.stream().filter(at -> !mid(at)).toList());
		boolean again = game.clock > 0;
		while (!open.isEmpty()) {
			BlockPos first = open.getFirst();
			List<BlockPos> near = open.stream().filter(at -> at.closerThan(first, 14)).toList();
			open.removeAll(near);
			spread(near, again ? second() : isle());
		}
		for (BlockPos at : chests) if (mid(at)) spread(List.of(at), better());
	}

	private void spread(List<BlockPos> into, List<ItemStack> loot) {
		ServerLevel level = game.arenaLevel();
		java.util.Random random = new java.util.Random(level.getRandom().nextLong());
		List<ChestBlockEntity> all = new ArrayList<>();
		for (BlockPos at : into) if (!theirs.contains(at) && level.getBlockEntity(at) instanceof ChestBlockEntity chest) {
			chest.clearContent();
			all.add(chest);
		}
		if (all.isEmpty()) return;
		List<ItemStack> mixed = new ArrayList<>(loot);
		mixed.removeIf(s -> s.isEmpty() || !game.itemRules.isAllowed(s.getItem()));
		Collections.shuffle(mixed, random);
		for (int i = 0; i < mixed.size(); i++) {
			ChestBlockEntity chest = all.get(i % all.size());
			for (int tries = 0; tries < 40; tries++) {
				int slot = random.nextInt(chest.getContainerSize());
				if (!chest.getItem(slot).isEmpty()) continue;
				chest.setItem(slot, mixed.get(i));
				break;
			}
		}
	}

	private ItemStack one(Item... of) {
		return new ItemStack(of[game.random().nextInt(of.length)]);
	}

	private ItemStack some(Item what, int least, int most) {
		return new ItemStack(what, least + game.random().nextInt(most - least + 1));
	}

	private ItemStack better(ItemStack stack, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> how, int level) {
		stack.enchant(game.arenaLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(how), level);
		return stack;
	}

	private void armor(List<ItemStack> loot, int pieces, String... kinds) {
		List<String> parts = new ArrayList<>(List.of("helmet", "chestplate", "leggings", "boots"));
		Collections.shuffle(parts, new java.util.Random(game.random().nextLong()));
		for (int i = 0; i < pieces; i++) loot.add(new ItemStack(item(kinds[game.random().nextInt(kinds.length)] + "_" + parts.get(i))));
	}

	/** What everyone finds on their own island. */
	private List<ItemStack> isle() {
		RandomSource random = game.random();
		List<ItemStack> loot = new ArrayList<>();
		loot.add(one(Items.STONE_SWORD, Items.STONE_SWORD, Items.IRON_SWORD));
		armor(loot, 3, "leather", "chainmail", "iron", "iron");
		loot.add(some(Items.OAK_PLANKS, 32, 48));
		loot.add(some(Items.COBBLESTONE, 16, 32));
		loot.add(one(Items.IRON_PICKAXE, Items.STONE_PICKAXE, Items.IRON_AXE));
		loot.add(some(Items.COOKED_BEEF, 3, 6));
		loot.add(some(random.nextBoolean() ? Items.SNOWBALL : Items.EGG, 8, 16));
		loot.add(new ItemStack(Items.WATER_BUCKET));
		if (random.nextInt(3) > 0) {
			loot.add(new ItemStack(Items.BOW));
			loot.add(some(Items.ARROW, 8, 14));
		} else loot.add(new ItemStack(Items.FISHING_ROD));
		loot.add(random.nextInt(3) == 0 ? new ItemStack(Items.ENDER_PEARL) : random.nextBoolean() ? new ItemStack(Items.GOLDEN_APPLE) : some(Items.TNT, 1, 3));
		if (loot.stream().anyMatch(s -> s.is(Items.TNT))) loot.add(new ItemStack(Items.FLINT_AND_STEEL));
		return loot;
	}

	private List<ItemStack> second() {
		List<ItemStack> loot = new ArrayList<>();
		armor(loot, 2, "iron", "iron", "diamond");
		loot.add(one(Items.IRON_SWORD, Items.DIAMOND_SWORD));
		loot.add(some(Items.OAK_PLANKS, 24, 48));
		loot.add(some(Items.ARROW, 8, 16));
		loot.add(some(Items.GOLDEN_APPLE, 1, 2));
		return loot;
	}

	/** What makes the middle worth it. */
	private List<ItemStack> better() {
		RandomSource random = game.random();
		List<ItemStack> loot = new ArrayList<>();
		if (random.nextBoolean()) loot.add(random.nextBoolean() ? new ItemStack(Items.DIAMOND_SWORD) : better(new ItemStack(Items.IRON_SWORD), Enchantments.SHARPNESS, 2));
		armor(loot, 1 + random.nextInt(2), "diamond", "diamond", "iron");
		loot.add(some(Items.GOLDEN_APPLE, 1, 3));
		if (random.nextInt(3) > 0) loot.add(better(new ItemStack(Items.BOW), random.nextBoolean() ? Enchantments.POWER : Enchantments.PUNCH, 1 + random.nextInt(2)));
		loot.add(some(Items.ARROW, 12, 24));
		loot.add(some(Items.ENDER_PEARL, 1, 2));
		if (random.nextInt(3) == 0) loot.add(some(Items.WIND_CHARGE, 3, 6));
		if (random.nextInt(4) == 0) loot.add(new ItemStack(Items.LAVA_BUCKET));
		if (random.nextInt(8) == 0) loot.add(new ItemStack(Items.TOTEM_OF_UNDYING));
		if (random.nextInt(3) == 0) loot.add(better(new ItemStack(Items.STICK), Enchantments.KNOCKBACK, 2));
		loot.add(some(Items.OAK_PLANKS, 16, 32));
		return loot;
	}

	/** Its own chests, then the middle, and then whoever is left. */
	@Override
	boolean bot(Brain b) {
		var foe = b.foe();
		if (foe != null && b.far(foe) < 9 && b.me.hasLineOfSight(foe)) return false;
		if (b.mend()) return true;
		BlockPos next = b.block;
		if (next == null) {
			double most = game.clock < 700 ? 15 : 60;
			next = chests.stream().filter(at -> !looked.contains(b.id + "@" + at.asLong()) && at.distToCenterSqr(b.me.position()) < most * most).min(java.util.Comparator.comparingDouble(at -> at.distToCenterSqr(b.me.position()) - (mid(at) ? 0 : 1))).orElse(null);
			b.block = next;
			b.step = 0;
			b.until = b.now + 500;
		}
		if (next != null) {
			b.eager = true;
			if (b.now > b.until || !b.empties(next)) {
				looked.add(b.id + "@" + next.asLong());
				b.block = null;
			}
			return true;
		}
		if (game.clock < 900 && Math.hypot(b.me.getX() - game.center.getX(), b.me.getZ() - game.center.getZ()) > 9) {
			b.eager = true;
			b.go(Vec3.atBottomCenterOf(game.center), 5);
			return true;
		}
		return false;
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		int until = (REFILL - game.clock % REFILL) / 20;
		return left + (left == 1 ? " player left" : " players left") + ", chests refill in " + until / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", until % 60);
	}
}
