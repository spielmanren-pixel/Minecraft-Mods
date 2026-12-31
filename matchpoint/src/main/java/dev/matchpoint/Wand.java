package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** For whoever builds a map in creative: one item that fills, copies, turns and mirrors, and has everything that marks a place. */
final class Wand {
	private static final String MARK = "wand";
	/** More blocks than this at once would be felt by everyone. */
	private static final int MOST = 100_000, STEPS_BACK = 20, FAR = 60;
	/** Nothing changes shape because of its neighbors, and nothing drops. */
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	private static final int CHOSEN = 0xFFFFFF, COPIED = 0x55FFFF;

	/** What somebody copied, from its lowest corner. */
	private record Copy(int wide, int high, int deep, Map<Long, BlockState> blocks, Map<Long, CompoundTag> more) {
	}

	/** A block that was there before. */
	private record Was(BlockPos at, BlockState state, CompoundTag more) {
	}

	/** What one player is doing with it. */
	private static final class Hold {
		ResourceKey<Level> where;
		BlockPos one, two;
		Copy copy;
		/** The next right-click puts the copy down. */
		boolean placing;
		final Deque<List<Was>> before = new ArrayDeque<>();
		/** A click on a block also comes in as a click in the air. */
		int clicked = -10;
	}

	private final Game game;
	private final Map<UUID, Hold> holds = new HashMap<>();

	Wand(Game game) {
		this.game = game;
	}

	static ItemStack item() {
		ItemStack stack = Goals.mark(new ItemStack(Items.BLAZE_ROD), MARK);
		stack.set(DataComponents.ITEM_NAME, Component.literal("Building tools").withStyle(ChatFormatting.AQUA));
		stack.set(DataComponents.LORE, new ItemLore(List.of(line("Left-click", "First corner"), line("Right-click", "Second corner"), line("Right-click the air", "Fill, copy and more"))));
		// Like a sword, it doesn't break anything in creative.
		stack.set(DataComponents.TOOL, new ItemStack(Items.WOODEN_SWORD).get(DataComponents.TOOL));
		return stack;
	}

	private static Component line(String click, String does) {
		return Component.literal(click + ": ").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)).append(Component.literal(does).withStyle(s -> s.withColor(ChatFormatting.WHITE).withItalic(false)));
	}

	static boolean is(ItemStack stack) {
		return stack.is(Items.BLAZE_ROD) && Goals.marked(stack, MARK);
	}

	/** Only for builders, and never in a game. */
	private boolean may(ServerPlayer p) {
		return p.isCreative() && (game.phase() == Phase.IDLE || game.phase() == Phase.EDITING) && !game.replaying() && game.menus.mayChange(p);
	}

	private Hold hold(ServerPlayer p) {
		Hold h = holds.computeIfAbsent(p.getUUID(), id -> new Hold());
		if (h.where != p.level().dimension()) {
			h.where = p.level().dimension();
			h.one = h.two = null;
			h.before.clear();
		}
		return h;
	}

	/** The world they built in is another one now. What they copied stays with them. */
	void forget() {
		holds.values().forEach(h -> {
			h.one = h.two = null;
			h.before.clear();
		});
	}

	void leave(UUID id) {
		holds.remove(id);
	}

	// Clicking

	void corner(ServerPlayer p, BlockPos at) {
		if (!may(p)) return;
		Hold h = hold(p);
		h.placing = false;
		h.one = at.immutable();
		says(p, h);
	}

	/** On a block: the other corner, or that's where the copy goes. */
	void uses(ServerPlayer p, BlockHitResult hit) {
		if (!may(p)) return;
		Hold h = hold(p);
		h.clicked = game.server.getTickCount();
		if (h.placing) {
			put(p, h, ground(h.copy, hit));
			return;
		}
		h.two = hit.getBlockPos().immutable();
		says(p, h);
	}

	/** In the air: everything it can do. */
	void uses(ServerPlayer p) {
		if (!may(p)) {
			p.sendSystemMessage(Component.literal(p.isCreative() ? "Not during a game." : "Go into creative mode first.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		Hold h = hold(p);
		if (game.server.getTickCount() - h.clicked < 4) return;
		BlockHitResult far = h.placing && !p.isShiftKeyDown() ? looksAt(p) : null;
		if (far != null) put(p, h, ground(h.copy, far));
		else open(p);
	}

	private void says(ServerPlayer p, Hold h) {
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_HAT.value(), h.two == null ? 1.2f : 1.5f);
		game.flash(p, Component.literal(h.one == null ? "Now the first corner" : h.two == null ? "Now the second corner" : size(h)).withStyle(ChatFormatting.WHITE));
	}

	private static BlockPos low(Hold h) {
		return BlockPos.min(h.one, h.two);
	}

	private static BlockPos high(Hold h) {
		return BlockPos.max(h.one, h.two);
	}

	private static boolean chosen(Hold h) {
		return h.one != null && h.two != null;
	}

	private static String size(Hold h) {
		BlockPos a = low(h), b = high(h);
		return b.getX() - a.getX() + 1 + " x " + (b.getY() - a.getY() + 1) + " x " + (b.getZ() - a.getZ() + 1);
	}

	private static BlockHitResult looksAt(ServerPlayer p) {
		Vec3 eye = p.getEyePosition();
		BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(FAR)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
		return hit.getType() == HitResult.Type.BLOCK ? hit : null;
	}

	/** The lowest corner of a copy that stands on what somebody looks at, with its middle there. */
	private static BlockPos ground(Copy c, BlockHitResult hit) {
		BlockPos at = hit.getBlockPos().relative(hit.getDirection());
		return at.offset(-c.wide / 2, hit.getDirection() == net.minecraft.core.Direction.DOWN ? 1 - c.high : 0, -c.deep / 2);
	}

	// What it does

	/** Everything between the corners, or null with a word about why not. */
	private List<BlockPos> area(ServerPlayer p, Hold h) {
		if (!chosen(h)) {
			game.flash(p, Component.literal("Choose two corners first").withStyle(ChatFormatting.YELLOW));
			return null;
		}
		BlockPos a = low(h), b = high(h);
		long many = (long) (b.getX() - a.getX() + 1) * (b.getY() - a.getY() + 1) * (b.getZ() - a.getZ() + 1);
		if (many > MOST) {
			game.flash(p, Component.literal("That's too big").withStyle(ChatFormatting.YELLOW));
			return null;
		}
		List<BlockPos> all = new ArrayList<>((int) many);
		for (BlockPos at : BlockPos.betweenClosed(a, b)) all.add(at.immutable());
		return all;
	}

	private static CompoundTag more(ServerLevel level, BlockPos at) {
		BlockEntity thing = level.getBlockState(at).hasBlockEntity() ? level.getBlockEntity(at) : null;
		return thing == null ? null : thing.saveWithFullMetadata(level.registryAccess());
	}

	/** Puts blocks down, and remembers what was there. */
	private int change(ServerPlayer p, Hold h, Map<BlockPos, BlockState> blocks, Map<BlockPos, CompoundTag> more) {
		ServerLevel level = p.level();
		List<Was> was = new ArrayList<>();
		blocks.forEach((at, state) -> {
			if (level.isOutsideBuildHeight(at) || level.getBlockState(at) == state && !state.hasBlockEntity()) return;
			was.add(new Was(at, level.getBlockState(at), more(level, at)));
		});
		for (Was w : was) level.setBlock(w.at, blocks.get(w.at), FLAGS);
		more.forEach((at, tag) -> WorldJournal.restoreContainer(level, at, tag));
		if (was.isEmpty()) return 0;
		h.before.push(was);
		if (h.before.size() > STEPS_BACK) h.before.removeLast();
		Game.soundFor(p, net.minecraft.world.level.block.SoundType.STONE.getPlaceSound(), 0.9f);
		return was.size();
	}

	private static boolean fills(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && !(item.getBlock() instanceof BedBlock || item.getBlock() instanceof DoorBlock || item.getBlock() instanceof DoublePlantBlock);
	}

	void fill(ServerPlayer p, BlockState with) {
		Hold h = hold(p);
		List<BlockPos> area = area(p, h);
		if (area == null) return;
		Map<BlockPos, BlockState> all = new LinkedHashMap<>();
		for (BlockPos at : area) all.put(at, with);
		change(p, h, all, Map.of());
	}

	/** Gives back whether there's a copy now. */
	boolean copy(ServerPlayer p) {
		Hold h = hold(p);
		List<BlockPos> area = area(p, h);
		if (area == null) return false;
		ServerLevel level = p.level();
		BlockPos a = low(h), b = high(h);
		Map<Long, BlockState> blocks = new LinkedHashMap<>();
		Map<Long, CompoundTag> more = new HashMap<>();
		for (BlockPos at : area) {
			BlockState state = level.getBlockState(at);
			if (state.isAir()) continue;
			long key = BlockPos.asLong(at.getX() - a.getX(), at.getY() - a.getY(), at.getZ() - a.getZ());
			blocks.put(key, state);
			CompoundTag tag = more(level, at);
			if (tag != null) more.put(key, tag);
		}
		h.copy = new Copy(b.getX() - a.getX() + 1, b.getY() - a.getY() + 1, b.getZ() - a.getZ() + 1, blocks, more);
		h.placing = true;
		return true;
	}

	/** A quarter turn, or left for right the way they see it. Without a copy, it copies what's between the corners first. */
	void turn(ServerPlayer p, boolean mirror) {
		Hold h = hold(p);
		if (h.copy == null && !copy(p)) return;
		Copy c = h.copy;
		boolean sideways = p.getDirection().getStepX() == 0;
		Mirror how = sideways ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;
		Map<Long, BlockState> blocks = new LinkedHashMap<>();
		Map<Long, CompoundTag> more = new HashMap<>();
		c.blocks.forEach((key, state) -> {
			int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
			long to = !mirror ? BlockPos.asLong(c.deep - 1 - z, y, x) : sideways ? BlockPos.asLong(c.wide - 1 - x, y, z) : BlockPos.asLong(x, y, c.deep - 1 - z);
			blocks.put(to, mirror ? state.mirror(how) : state.rotate(Rotation.CLOCKWISE_90));
			if (c.more.containsKey(key)) more.put(to, c.more.get(key));
		});
		h.copy = new Copy(mirror ? c.wide : c.deep, c.high, mirror ? c.deep : c.wide, blocks, more);
		h.placing = true;
		Game.soundFor(p, SoundEvents.UI_BUTTON_CLICK.value(), 1.3f);
	}

	private void put(ServerPlayer p, Hold h, BlockPos low) {
		Map<BlockPos, BlockState> all = new LinkedHashMap<>();
		Map<BlockPos, CompoundTag> more = new HashMap<>();
		h.copy.blocks.forEach((key, state) -> all.put(low.offset(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key)), state));
		h.copy.more.forEach((key, tag) -> more.put(low.offset(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key)), tag));
		change(p, h, all, more);
	}

	void undo(ServerPlayer p) {
		Hold h = hold(p);
		if (h.before.isEmpty()) return;
		ServerLevel level = p.level();
		for (Was w : h.before.pop()) {
			level.setBlock(w.at, w.state, FLAGS);
			if (w.more != null) WorldJournal.restoreContainer(level, w.at, w.more);
		}
		Game.soundFor(p, net.minecraft.world.level.block.SoundType.STONE.getBreakSound(), 1);
	}

	// Its page

	/** Everything that marks a place on a map, with a name that says what. */
	static List<ItemStack> marks() {
		List<ItemStack> all = new ArrayList<>();
		all.add(named(OwnMaps.START, "Start"));
		all.add(named(OwnMaps.RING, "Ring"));
		for (int team = 0; team < 4; team++) {
			ItemStack flag = new ItemStack(Goals.flag(team));
			flag.set(DataComponents.CUSTOM_NAME, Component.literal(Goals.flagName(team)).withStyle(s -> s.withItalic(false)));
			all.add(flag);
		}
		all.addAll(BedOwn.marks());
		return all;
	}

	static ItemStack named(Block block, String name) {
		ItemStack stack = new ItemStack(block);
		stack.set(DataComponents.ITEM_NAME, Component.literal(name));
		return stack;
	}

	void open(ServerPlayer p) {
		Chest.open(p, "Building tools", page -> {
			Hold h = hold(p);
			int at = 0;
			for (int i = 0; i < 9; i++) {
				ItemStack held = p.getInventory().getItem(i);
				if (!fills(held)) continue;
				BlockState with = ((BlockItem) held.getItem()).getBlock().defaultBlockState();
				page.put(at++, Chest.picture(held.copyWithCount(1), Chest.text("Fill with " + held.getHoverName().getString().toLowerCase(java.util.Locale.ROOT), ChatFormatting.GREEN), List.of()), () -> {
					p.closeContainer();
					fill(p, with);
				});
			}
			if (at == 0) page.put(4, Chest.picture("stone", Chest.text("Put a block in your hotbar to fill with it", ChatFormatting.GRAY), List.of()), (Chest.Click) null);
			page.put(10, Chest.picture("glass", Chest.text("Empty", ChatFormatting.RED), List.of()), () -> {
				p.closeContainer();
				fill(p, Blocks.AIR.defaultBlockState());
			});
			page.put(12, Chest.picture("paper", Chest.text("Copy", ChatFormatting.AQUA), List.of()), () -> {
				p.closeContainer();
				if (copy(p)) game.flash(p, Component.literal("Right-click where it goes").withStyle(ChatFormatting.WHITE));
			});
			if (h.copy != null) page.put(13, Chest.picture("clay_ball", Chest.text("Put the copy down again", ChatFormatting.AQUA), List.of()), () -> {
				p.closeContainer();
				h.placing = true;
			});
			page.put(14, Chest.picture("compass", Chest.text("Turn the copy", ChatFormatting.AQUA), List.of()), () -> turn(p, false));
			page.put(15, Chest.picture("amethyst_shard", Chest.text("Mirror the copy", ChatFormatting.AQUA), List.of()), () -> turn(p, true));
			page.put(16, Chest.picture(h.before.isEmpty() ? "gray_dye" : "arrow", Chest.text("Undo", h.before.isEmpty() ? ChatFormatting.DARK_GRAY : ChatFormatting.YELLOW), List.of()), () -> undo(p));
			page.line(2, "light_blue");
			List<ItemStack> marks = marks();
			for (int i = 0; i < marks.size(); i++) {
				ItemStack mark = marks.get(i);
				page.put(27 + i, Chest.picture(mark.copy(), Component.literal(mark.getHoverName().getString()).withStyle(ChatFormatting.WHITE), List.of()), () -> {
					p.closeContainer();
					Game.hand(p, mark.copy());
				});
			}
			if (game.workshop != null) game.workshop.buttons(p, page);
		});
	}

	// Seeing it

	void tick() {
		if (game.server.getTickCount() % 6 != 0) return;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			if (!is(p.getMainHandItem()) || !may(p)) continue;
			Hold h = hold(p);
			if (h.placing) {
				BlockHitResult hit = looksAt(p);
				if (hit == null) continue;
				BlockPos low = ground(h.copy, hit);
				box(p, low, low.offset(h.copy.wide, h.copy.high, h.copy.deep), COPIED);
			} else if (h.one != null || h.two != null) {
				BlockPos a = h.one == null ? h.two : h.two == null ? h.one : low(h), b = h.one == null ? h.two : h.two == null ? h.one : high(h);
				box(p, a, b.offset(1, 1, 1), CHOSEN);
			}
		}
	}

	/** The edges of a box, only for them. */
	static void box(ServerPlayer p, BlockPos a, BlockPos b, int color) {
		double[] from = {a.getX(), a.getY(), a.getZ()}, to = {b.getX(), b.getY(), b.getZ()};
		double step = Math.max(0.5, (to[0] - from[0] + to[1] - from[1] + to[2] - from[2]) * 4 / 160);
		for (int axis = 0; axis < 3; axis++) for (int side = 0; side < 4; side++) {
			double[] at = new double[3];
			at[(axis + 1) % 3] = side % 2 == 0 ? from[(axis + 1) % 3] : to[(axis + 1) % 3];
			at[(axis + 2) % 3] = side < 2 ? from[(axis + 2) % 3] : to[(axis + 2) % 3];
			for (double d = from[axis]; d <= to[axis] + 0.01; d += step) {
				at[axis] = d;
				dot(p, at[0], at[1], at[2], color);
			}
		}
	}

	static void dot(ServerPlayer p, double x, double y, double z, int color) {
		p.level().sendParticles(p, new DustParticleOptions(color, 0.8f), true, false, x, y, z, 1, 0, 0, 0, 0);
	}
}
