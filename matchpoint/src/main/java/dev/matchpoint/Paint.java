package dev.matchpoint;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Walk to paint. Most of the floor wins. */
final class Paint extends Play {
	private final Map<Object, Block> colors = new HashMap<>();
	private final Map<Long, Object> painted = new HashMap<>();
	/** Everything that takes paint: white, or painted before. */
	private final Set<Block> takes = new HashSet<>();
	private final Block white = block("white_concrete");

	Paint(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
		s.hunger = false;
		s.fallDamage = false;
		s.hearts = Math.min(s.hearts, 5);
		s.respawnSeconds = Math.max(s.respawnSeconds, 2);
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.borderMinutes = 0;
	}

	@Override
	int radius(int players) {
		return Math.min(36, 18 + players * 2);
	}

	@Override
	String subtitle() {
		return "Paint the most floor!";
	}

	@Override
	void start() {
		takes.add(white);
		for (Contestant c : game.contestants.values()) paintOf(c.side());
	}

	private Block paintOf(Object side) {
		return colors.computeIfAbsent(side, s -> {
			Block block = Hue.of(game, s).block("concrete");
			takes.add(block);
			return block;
		});
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		Hue hue = Hue.of(game, c.side());
		put(p, 0, tool(Items.WOODEN_SWORD, "Splatter", hue.chat()));
		put(p, 1, tool(Items.BLAZE_ROD, "Roller: right-click to throw paint", hue.chat()));
	}

	private void paint(BlockPos pos, Object side) {
		ServerLevel level = game.arenaLevel();
		BlockState state = level.getBlockState(pos);
		Block mine = paintOf(side);
		if (state.is(mine) || !takes.contains(state.getBlock())) return;
		Object before = painted.put(pos.asLong(), side);
		if (before != null) game.held.merge(before, -1, Integer::sum);
		game.held.merge(side, 1, Integer::sum);
		set(pos, mine);
	}

	/** Everything around a spot, up and down small steps too. */
	private void splash(BlockPos middle, int reach, Object side) {
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -2, -reach), middle.offset(reach, 2, reach))) {
			int dx = pos.getX() - middle.getX(), dz = pos.getZ() - middle.getZ();
			if (dx * dx + dz * dz <= reach * reach + 1 && game.arenaLevel().getBlockState(pos.above()).isAir()) paint(pos.immutable(), side);
		}
	}

	@Override
	void tick() {
		game.eachFighter((c, p) -> {
			if (!p.onGround()) return;
			for (BlockPos pos : under(p)) {
				paint(pos, c.side());
				// A little wider than your feet, so running looks like a brush stroke.
				if (every(2)) for (BlockPos side : java.util.List.of(pos.north(), pos.south(), pos.east(), pos.west())) paint(side, c.side());
			}
		});
		if (every(20)) {
			game.showBoard();
			int all = Math.max(1, painted.size());
			game.eachFighter((c, p) -> game.steady(p, Component.literal("You: " + game.held.getOrDefault(c.side(), 0) * 100 / all + "%").withStyle(Hue.of(game, c.side()).chat(), ChatFormatting.BOLD)
				.append(Component.literal("  of the paint  -  " + game.held.getOrDefault(c.side(), 0) + " blocks").withStyle(ChatFormatting.GRAY))));
		}
	}

	/** Runs to wherever there's most left to paint, and splats whoever gets in the way. */
	@Override
	boolean bot(Brain b) {
		var foe = b.foe();
		if (foe != null && b.far(foe) < 5 && b.level > 0) {
			b.fight(foe);
			return true;
		}
		Block mine = paintOf(b.c.side());
		if (b.spot == null || b.now >= b.until) {
			b.until = b.now + 60;
			int most = -1;
			Walk walk = b.walk();
			for (int i = 0; i < 10 + b.level * 5; i++) {
				double turn = b.random.nextDouble() * Math.TAU, out = 4 + b.random.nextDouble() * 9;
				BlockPos at = walk.ground(BlockPos.containing(b.me.getX() + Math.cos(turn) * out, b.me.getY(), b.me.getZ() + Math.sin(turn) * out), 3, 4);
				if (at == null) continue;
				int left = 0;
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, -1, 2))) {
					Block there = game.arenaLevel().getBlockState(pos).getBlock();
					if (there != mine && takes.contains(there)) left++;
				}
				if (left <= most) continue;
				most = left;
				b.spot = Vec3.atBottomCenterOf(at);
			}
			if (b.spot == null) return false;
			int roller = b.find(s -> s.is(Items.BLAZE_ROD));
			if (roller >= 0 && most > 8 && !b.me.getCooldowns().isOnCooldown(b.bag().getItem(roller))) b.step = 1;
		}
		if (b.step == 1) {
			b.look(b.spot.add(0, 1, 0));
			if (b.aims(20)) {
				b.use(b.find(s -> s.is(Items.BLAZE_ROD)));
				b.step = 0;
			}
		}
		if (b.go(b.spot, 1)) b.until = b.now;
		return true;
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		if (!held.is(Items.BLAZE_ROD) || p.getCooldowns().isOnCooldown(held)) return false;
		p.getCooldowns().addCooldown(held, 70);
		Vec3 look = away(Vec3.ZERO, new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z));
		for (int i = 1; i <= 10; i++) {
			BlockPos at = BlockPos.containing(p.getX() + look.x * i, p.getY() - 1, p.getZ() + look.z * i);
			splash(at, i < 9 ? 1 : 2, c.side());
			if (i % 2 == 0) p.level().sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 1.4, at.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0);
		}
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.8f);
		return true;
	}

	/** Whoever goes down leaves a big splash in the color of whoever got them. */
	@Override
	void onKill(Contestant killer, Contestant victim) {
		ServerPlayer p = game.player(victim);
		if (p != null) splash(p.blockPosition().below(), 4, killer.side());
	}

	@Override
	String barText() {
		int all = Math.max(1, painted.size());
		return game.held.entrySet().stream().max(Map.Entry.comparingByValue()).filter(e -> e.getValue() > 0).map(e -> game.leads(e.getKey()) + " with " + e.getValue() * 100 / all + "%").orElse("Paint the floor");
	}

	@Override
	String score(Contestant c) {
		int blocks = game.held.getOrDefault(c.side(), 0);
		return blocks + (blocks == 1 ? " block" : " blocks") + " painted";
	}
}
