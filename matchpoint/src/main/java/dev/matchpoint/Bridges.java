package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Two islands, one bridge, and a hole on each side. Jump into theirs to score. */
final class Bridges extends Arcade {
	/** Blocks from the middle to the middle of a hole, and to where an island begins. */
	static final int HOLE = 28, SHORE = 17;
	/** Half as wide as an island. */
	static final int ISLE = 8;
	private static final int RADIUS = 38, HOLD = 50;
	private static final int[] LEATHER = {0xD63B34, 0x3B62D6, 0x56C93C, 0xE8C82C, 0x3CC7D8};
	/** Everything that's part of the map, so it comes back after every point. */
	private final Map<Long, BlockState> was = new HashMap<>();
	private final Map<UUID, Integer> arrowAt = new HashMap<>(), points = new HashMap<>();
	private int holds;

	Bridges(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		super.settle(s);
		s.teams = 2;
		s.hitInfo = true;
		s.respawnSeconds = 0;
		s.safeSeconds = 1;
		s.friendlyFire = false;
	}

	@Override
	GameType mode() {
		return GameType.SURVIVAL;
	}

	@Override
	int radius(int players) {
		return RADIUS;
	}

	@Override
	String subtitle() {
		return "Jump into their hole. First to " + settings().bridgeTarget;
	}

	@Override
	Vec3 startAt(Contestant c) {
		return kickOff(c, SHORE + 5.5, 4);
	}

	@Override
	Vec3 backAt(Contestant c) {
		return startAt(c);
	}

	@Override
	void start() {
		ServerLevel level = game.arenaLevel();
		for (BlockPos pos : BlockPos.betweenClosed(game.center.offset(-HOLE - 6, -10, -ISLE - 3), game.center.offset(HOLE + 6, 12, ISLE + 3))) was.put(pos.asLong(), level.getBlockState(pos));
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		Hue hue = Hue.of(game, c.side());
		put(p, 0, tool(Items.IRON_SWORD, "Sword", ChatFormatting.WHITE));
		put(p, 1, enchanted(p, tool(Items.BOW, "Bow", ChatFormatting.WHITE), Enchantments.POWER, 1));
		put(p, 2, enchanted(p, tool(Items.DIAMOND_PICKAXE, "Pickaxe", ChatFormatting.WHITE), Enchantments.EFFICIENCY, 2));
		Item clay = item(hue.id() + "_terracotta");
		put(p, 3, new ItemStack(clay, 64));
		put(p, 4, new ItemStack(clay, 64));
		put(p, 5, new ItemStack(Items.GOLDEN_APPLE, 5));
		put(p, 8, new ItemStack(Items.ARROW));
		wear(c, p, EquipmentSlot.HEAD, "helmet");
		wear(c, p, EquipmentSlot.CHEST, "chestplate");
		wear(c, p, EquipmentSlot.LEGS, "leggings");
		wear(c, p, EquipmentSlot.FEET, "boots");
	}

	private void wear(Contestant c, ServerPlayer p, EquipmentSlot slot, String part) {
		ItemStack stack = tool(item("leather_" + part), "Team armor", Hue.of(game, c.side()).chat());
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(LEATHER[Math.floorMod(c.team, LEATHER.length)]));
		p.setItemSlot(slot, stack);
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (struck(source)) return true;
		return game.clock < holds ? false : by == null || c == null || by.against(c) || by == c;
	}

	private boolean in(ServerPlayer p, int side) {
		double x = p.getX() - middle().x, z = p.getZ() - middle().z, y = p.getY() - middle().y;
		return y < -0.9 && y > -7 && Math.abs(x - side * HOLE) < 1.9 && Math.abs(z) < 1.9;
	}

	@Override
	void tick() {
		super.tick();
		for (Contestant c : game.fighters()) {
			ServerPlayer p = game.player(c);
			if (game.clock < holds) continue;
			if (in(p, -side(c))) {
				scores(c, p);
				return;
			}
			if (in(p, side(c))) {
				game.flash(p, Component.literal("That's your own hole").withStyle(ChatFormatting.RED));
				game.moveTo(p, startAt(c), Game.yawTowards(startAt(c), middle()));
				continue;
			}
			// Fallen: nobody waits for the end of it.
			if (p.getY() < middle().y - 11) {
				Contestant by = c.hurtBy.entrySet().stream().filter(e -> game.clock - e.getValue() < 160).max(Map.Entry.comparingByValue()).map(e -> game.contestants.get(e.getKey())).orElse(null);
				if (by != null) strike(by, c);
				else strike(p, p.damageSources().fellOutOfWorld(), 1000);
				continue;
			}
			// One arrow, and a new one a while after that.
			boolean has = count(p, s -> s.is(Items.ARROW)) > 0;
			if (has) arrowAt.remove(c.id);
			else if (!arrowAt.containsKey(c.id)) arrowAt.put(c.id, game.clock + 70);
			else if (game.clock >= arrowAt.get(c.id)) {
				Game.hand(p, new ItemStack(Items.ARROW));
				Game.soundFor(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f);
			}
		}
		if (holds > 0 && game.clock >= holds) {
			holds = 0;
			game.eachFighter((c, p) -> Game.freeze(p, false));
			game.title(Component.literal("Go!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.empty(), 12);
			game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 2);
		} else if (holds > 0 && (holds - game.clock) % 20 == 0) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1);
	}

	private void scores(Contestant c, ServerPlayer p) {
		points.merge(c.id, 1, Integer::sum);
		c.goals++;
		game.fireworks(p.level(), middle().add(-side(c) * HOLE, 2, 0), 2);
		game.title(Component.empty().append(named(c)).append(Component.literal(" scored!").withStyle(ChatFormatting.WHITE)), Component.literal(game.held.getOrDefault((Object) 0, 0) + (c.team == 0 ? 1 : 0) + "  -  " + (game.held.getOrDefault((Object) 1, 0) + (c.team == 1 ? 1 : 0))).withStyle(ChatFormatting.GRAY), 40);
		game.sound(SoundEvents.PLAYER_LEVELUP, 1);
		if (game.score(c, 1)) return;
		again();
	}

	/** Everyone back to their own island, and the map as it was. */
	private void again() {
		ServerLevel level = game.arenaLevel();
		was.forEach((key, state) -> {
			BlockPos pos = BlockPos.of(key);
			if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
		});
		holds = game.clock + HOLD;
		game.eachFighter((c, p) -> {
			Vec3 spot = startAt(c);
			game.moveTo(p, spot, Game.yawTowards(spot, middle()));
			PlayerBackup.heal(p);
			equip(c, p);
			Game.freeze(p, true);
		});
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (game.clock < holds) Game.freeze(p, true);
	}

	private String refuses(BlockPos pos) {
		int x = pos.getX() - game.center.getX(), y = pos.getY() - game.center.getY(), z = pos.getZ() - game.center.getZ();
		if (y > 5) return "You can't build any higher";
		if (Math.abs(Math.abs(x) - HOLE) < 5 && Math.abs(z) < 5 && y > -8) return "You can't build so close to a hole";
		if (Math.abs(x) > HOLE + 5 || Math.abs(z) > ISLE + 3 || y < -9) return "You can't build any further out";
		return null;
	}

	/** What players put there, and the bridge itself. */
	@Override
	boolean breaks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		BlockState old = was.get(pos.asLong());
		boolean bridge = Math.abs(pos.getX() - game.center.getX()) < SHORE && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("terracotta");
		if (bridge || old == null || old.isAir()) return true;
		game.flash(p, Component.literal("You can only break the bridge and what players built").withStyle(ChatFormatting.RED));
		return false;
	}

	@Override
	Boolean usesOn(Contestant c, ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
		if (!(p.getItemInHand(hand).getItem() instanceof BlockItem)) return null;
		BlockPos at = p.level().getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
		String no = refuses(at);
		if (no == null) return null;
		game.flash(p, Component.literal(no).withStyle(ChatFormatting.RED));
		return false;
	}

	@Override
	boolean firm(BlockPos at) {
		BlockState old = was.get(at.asLong());
		return refuses(at) != null || old != null && !old.isAir() && Math.abs(at.getX() - game.center.getX()) >= SHORE;
	}

	@Override
	boolean mayDrop(ItemStack stack) {
		return false;
	}

	/** Runs for the hole. Half of them deal with whoever is in the way first. */
	@Override
	boolean bot(Brain b) {
		if (game.clock < holds) return true;
		Vec3 theirs = middle().add(-side(b.c) * HOLE, 0, 0);
		double x = b.me.getX() - middle().x, far = Math.hypot(b.me.getX() - theirs.x, b.me.getZ() - theirs.z);
		if (b.health() < 0.45 && b.find(s -> s.is(Items.GOLDEN_APPLE)) >= 0 && b.mend()) return true;
		// Someone about to score comes first for whoever is near.
		ServerPlayer thief = game.fighters().stream().filter(o -> o.against(b.c)).map(game::player).filter(p -> (p.getX() - middle().x) * side(b.c) > 4).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		if (thief != null && x * side(b.c) > 2 && b.far(thief) < 22) {
			b.fight(thief);
			return true;
		}
		var foe = b.foe();
		boolean runner = (b.id.hashCode() & 1) == 0;
		if (foe != null && b.far(foe) < (runner ? 3.2 : 7)) {
			b.fight(foe);
			return true;
		}
		if (far < 3.4) {
			b.steer(theirs, true);
			if (b.me.onGround() && far > 2.1) b.jump();
			return true;
		}
		b.eager = false;
		b.go(theirs.add(side(b.c) * 2.6, 0, 0), 0.9);
		return true;
	}

	@Override
	String barText() {
		return game.sideName(0) + " " + game.held.getOrDefault((Object) 0, 0) + "  -  " + game.held.getOrDefault((Object) 1, 0) + " " + game.sideName(1);
	}

	@Override
	String score(Contestant c) {
		int n = points.getOrDefault(c.id, 0);
		return n + (n == 1 ? " point" : " points");
	}

	@Override
	String mark(Contestant c) {
		int n = points.getOrDefault(c.id, 0);
		return n == 0 ? "" : n + "";
	}

	@Override
	void end() {
		game.eachFighter((c, p) -> Game.freeze(p, false));
	}
}
