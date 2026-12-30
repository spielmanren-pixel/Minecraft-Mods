package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Rules for Bed Wars that are off until somebody turns them on: vanishing blocks, trading islands and the like. */
final class BedRules {
	/** Emeralds for a new bed. */
	static final int BED = 8;

	private record Placed(BlockPos pos, int at) {
	}

	private final BedWars war;
	private final Deque<Placed> placed = new ArrayDeque<>();
	/** When each block was put there last, so a new one in an old spot starts from zero. */
	private final Map<BlockPos, Integer> since = new HashMap<>();
	/** Blocks in the color of the island they're on, for when somebody else moves in. */
	private Map<Integer, List<BlockPos>> painted;
	private final Map<Integer, BlockState[]> beds = new HashMap<>();

	BedRules(BedWars war) {
		this.war = war;
	}

	private Settings settings() {
		return war.game.settings;
	}

	void start() {
		for (BedWars.Team t : war.teams) beds.put(t.island, new BlockState[] {state(war.block(t, BedPlan.Spot.FOOT)), state(war.block(t, BedPlan.Spot.HEAD))});
	}

	private BlockState state(BlockPos pos) {
		return war.game.arenaLevel().getBlockState(pos);
	}

	void tick() {
		if (settings().bedSafeVoid) war.game.eachFighter((c, p) -> {
			if (p.isAlive() && p.getY() < war.game.center.getY() + war.plan.lowest() - 10) home(c, p);
		});
		if (settings().bedFade > 0) fade();
		if (settings().bedSwap > 0) {
			int every = settings().bedSwap * 1200, left = every - war.game.clock % every;
			if (left == 200) war.game.eachFighter((c, p) -> war.game.flash(p, Component.literal("Islands swap in 10 seconds").withStyle(ChatFormatting.YELLOW)));
			if (left == every && war.game.clock > 0) swap();
		}
	}

	private void home(Contestant c, ServerPlayer p) {
		Vec3 at = war.backAt(c);
		p.stopRiding();
		p.setDeltaMovement(Vec3.ZERO);
		war.game.moveTo(p, at, Game.yawTowards(at, Vec3.atCenterOf(war.game.center)));
		p.resetFallDistance();
	}

	// Blocks that vanish

	/** Somebody put a block here. What's around a bed stays. */
	void put(BlockPos pos) {
		if (settings().bedFade == 0) return;
		for (BedWars.Team t : war.teams) if (war.block(t, BedPlan.Spot.HEAD).closerThan(pos, 5) || war.block(t, BedPlan.Spot.FOOT).closerThan(pos, 5)) return;
		BlockPos at = pos.immutable();
		since.put(at, war.game.clock);
		placed.add(new Placed(at, war.game.clock));
	}

	private void fade() {
		int life = settings().bedFade * 20;
		ServerLevel level = war.game.arenaLevel();
		for (Placed one : placed) {
			int left = life - (war.game.clock - one.at);
			if (left > 60) break;
			// It cracks for three seconds, so nobody falls out of nowhere.
			if (left > 0 && left % 10 == 0 && counts(one)) level.destroyBlockProgress(crack(one.pos), one.pos, 9 - left / 7);
		}
		while (!placed.isEmpty() && war.game.clock - placed.peek().at >= life) {
			Placed one = placed.poll();
			if (!counts(one)) continue;
			since.remove(one.pos);
			level.destroyBlockProgress(crack(one.pos), one.pos, -1);
			if (!level.getBlockState(one.pos).isAir()) level.setBlock(one.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	private boolean counts(Placed one) {
		return since.getOrDefault(one.pos, -1) == one.at && !war.ours.contains(one.pos.asLong());
	}

	private static int crack(BlockPos pos) {
		return -1000 - Math.floorMod(pos.hashCode(), 1_000_000);
	}

	// A new bed

	/** Whether this team could still get its bed back. */
	boolean mayBuy(BedWars.Team t) {
		return settings().bedRebuy && !t.bed && !t.gone && !t.rebought && !war.reached(BedWars.Stage.BEDS);
	}

	/** Gives back what went wrong, or null. */
	String buyBed(ServerPlayer p) {
		BedWars.Team t = war.team(p);
		if (t.bed) return "Your bed is still there!";
		if (!mayBuy(t)) return t.rebought ? "You already bought your bed back once!" : "It's too late for a new bed!";
		String no = war.pay(p, BedWars.Coin.EMERALD, BED);
		if (no != null) return no;
		t.rebought = true;
		t.bed = true;
		placeBed(t);
		war.game.broadcast(Component.empty());
		war.game.broadcast(Component.literal(t.name() + " Bed").withStyle(t.color()).append(Component.literal(" is back!").withStyle(ChatFormatting.GRAY)));
		war.game.broadcast(Component.empty());
		war.game.eachContestant((c, q) -> {
			if (c.team == t.index) Game.soundFor(q, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1);
		});
		war.game.showBoard();
		return null;
	}

	/** Puts a team's bed where it goes on the island it's on, in its own color. */
	private void placeBed(BedWars.Team t) {
		BlockState[] halves = beds.get(t.island);
		BedPlan.Spot[] spots = {BedPlan.Spot.FOOT, BedPlan.Spot.HEAD};
		Block bed = Play.block(BedMaps.COLORS[t.index] + "_bed");
		ServerLevel level = war.game.arenaLevel();
		for (int i = 0; i < 2; i++) {
			if (!(halves[i].getBlock() instanceof BedBlock)) continue;
			BlockPos pos = war.block(t, spots[i]);
			level.setBlock(pos, bed.withPropertiesOf(halves[i]), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
			war.ours.add(pos.asLong());
		}
	}

	// Trading islands

	/** Every team that's still in moves on to the next one's island, with its bed. What stands there stays there. */
	void swap() {
		List<BedWars.Team> all = war.teams.stream().filter(t -> !t.gone).toList();
		if (all.size() < 2) return;
		if (painted == null) painted = paint();
		List<ServerPlayer> moves = new ArrayList<>();
		war.game.eachFighter((c, p) -> {
			if (p.isAlive() && war.home(war.team(c), p, 24)) moves.add(p);
		});
		for (BedWars.Team t : all) war.removeBed(t);
		List<Integer> islands = all.stream().map(t -> t.island).toList();
		for (int i = 0; i < all.size(); i++) {
			BedWars.Team t = all.get(i);
			t.island = islands.get((i + 1) % islands.size());
			if (t.bed) placeBed(t);
			color(t);
		}
		for (BedWars.Gen g : war.gens) if (g.team != null) for (BedWars.Team t : war.teams) if (t.island == g.island) g.team = t;
		for (ServerPlayer p : moves) home(war.game.contestants.get(p.getUUID()), p);
		war.game.title(Component.literal("Islands swapped").withStyle(ChatFormatting.YELLOW), Component.empty(), 40);
		war.game.sound(net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, 1);
		war.game.showBoard();
	}

	/** Everything on an island that has the color of whoever started there. */
	private Map<Integer, List<BlockPos>> paint() {
		Map<Integer, List<BlockPos>> found = new HashMap<>();
		List<BlockPos> homes = war.teams.stream().map(t -> war.at(war.plan.home(t.index))).toList();
		Map<Block, String> names = new HashMap<>();
		for (long key : war.ours) {
			BlockPos pos = BlockPos.of(key);
			String name = names.computeIfAbsent(state(pos).getBlock(), b -> BuiltInRegistries.BLOCK.getKey(b).getPath());
			if (name.indexOf('_') < 0 || name.endsWith("_bed")) continue;
			int near = 0;
			for (int i = 1; i < homes.size(); i++) if (flat(homes.get(i), pos) < flat(homes.get(near), pos)) near = i;
			if (name.startsWith(BedMaps.COLORS[near] + "_")) found.computeIfAbsent(near, k -> new ArrayList<>()).add(pos);
		}
		return found;
	}

	private static double flat(BlockPos a, BlockPos b) {
		double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
		return x * x + z * z;
	}

	private void color(BedWars.Team t) {
		ServerLevel level = war.game.arenaLevel();
		String color = BedMaps.COLORS[t.index];
		for (BlockPos pos : painted.getOrDefault(t.island, List.of())) {
			BlockState state = level.getBlockState(pos);
			String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
			for (String old : BedMaps.COLORS) {
				if (!name.startsWith(old + "_")) continue;
				Identifier id = Identifier.withDefaultNamespace(color + name.substring(old.length()));
				if (BuiltInRegistries.BLOCK.containsKey(id)) level.setBlock(pos, BuiltInRegistries.BLOCK.getValue(id).withPropertiesOf(state), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
				break;
			}
		}
	}
}
