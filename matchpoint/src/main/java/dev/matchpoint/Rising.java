package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Lava that comes up from below, one layer at a time. */
final class Rising extends Play {
	/** Time to look around before the first layer. */
	private static final int HEAD_START = 400;
	private int level;
	private int first;
	private int reach;
	private final Deque<BlockPos> filling = new ArrayDeque<>();

	Rising(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.fireDamage = true;
		s.fireSpread = false;
		s.borderMinutes = 0;
	}

	@Override
	GameType mode() {
		return GameType.SURVIVAL;
	}

	@Override
	String subtitle() {
		return "The lava is rising. Go up!";
	}

	@Override
	void start() {
		int lowest = game.contestants.values().stream().filter(c -> c.spot != null).mapToInt(c -> (int) Math.floor(c.spot.y)).min().orElse(game.center.getY());
		first = game.starts != null ? game.center.getY() - 4 : lowest - 4;
		level = first - 1;
		reach = (int) Math.ceil(Math.min(90, game.starts != null ? game.reach() : game.reach() + 10));
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		Game.hand(p, new ItemStack(Items.COBBLESTONE, 64));
		Game.hand(p, new ItemStack(Items.COBBLESTONE, 64));
		if (count(p, s -> s.is(Items.IRON_PICKAXE)) == 0) Game.hand(p, tool(Items.IRON_PICKAXE, "Climbing pick", ChatFormatting.GRAY));
		if (count(p, s -> s.is(Items.STONE_SWORD) || s.is(Items.IRON_SWORD) || s.is(Items.DIAMOND_SWORD)) == 0) Game.hand(p, new ItemStack(Items.STONE_SWORD));
	}

	/** Layers under everyone's feet come quickly, so nobody waits for them. */
	private int next() {
		return level + 1 < first + 4 ? 20 : settings().lavaSeconds * 20;
	}

	private int risesAt = HEAD_START;

	/** Always a few blocks above the lava, and only then the others. */
	@Override
	boolean bot(Brain b) {
		double above = b.me.getY() - level, wants = 4 + b.level * 2;
		if (level < first - 1 && game.clock < 60) return false;
		if (above > wants || b.blocks() == 0 && above > 2) return false;
		if (above < 3 || b.foe() == null || b.far(b.foe()) > 4) {
			if (!b.go(new Vec3(b.me.getX(), level + wants + 4, b.me.getZ()), 1.5)) return true;
			return false;
		}
		return false;
	}

	@Override
	double risk(BlockPos at) {
		return at.getY() <= level + 1 ? 60 : at.getY() <= level + 3 ? 4 : 0;
	}

	@Override
	void tick() {
		ServerLevel world = game.arenaLevel();
		for (int i = 0; i < 1500 && !filling.isEmpty(); i++) {
			BlockPos pos = filling.poll();
			BlockState state = world.getBlockState(pos);
			if (state.isAir() || !state.is(Blocks.LAVA) && !state.is(Blocks.BARRIER) && state.getCollisionShape(world, pos).isEmpty()) set(pos, Blocks.LAVA);
		}
		if (game.clock >= risesAt && filling.isEmpty() && level < world.getMaxY() - 2) {
			level++;
			risesAt = game.clock + next();
			for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) if (dx * dx + dz * dz <= reach * reach) filling.add(new BlockPos(game.center.getX() + dx, level, game.center.getZ() + dz));
			if (level >= first + 3) game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f);
		}
		if (every(20)) game.eachFighter((c, p) -> {
			int above = p.getBlockY() - level - 1, wait = Math.max(0, risesAt - game.clock + 19) / 20;
			String text = level < first ? "Lava in " + wait + "s" : above <= 0 ? "The lava is at your feet!" : "Lava " + above + (above == 1 ? " block" : " blocks") + " below you  -  up in " + wait + "s";
			game.steady(p, Component.literal(text).withStyle(above <= 2 && level >= first ? ChatFormatting.RED : ChatFormatting.GOLD));
		});
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		return left + (left == 1 ? " player left" : " players left") + (level < first ? "  -  lava in " + Math.max(0, risesAt - game.clock + 19) / 20 + "s" : "");
	}

	/** How high it is now, for the tests. */
	int height() {
		return level - first;
	}
}
