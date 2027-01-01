package dev.matchpoint;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The docks, where people practice what Bed Wars needs: one thing on each of them, and one person at a time. */
final class Docks extends Lobby.Fun {
	/** What they build with. Nothing on the island is made of it, so it's easy to clear away. */
	private static final String WOOL = "light_blue_wool";
	/** How far below the docks a fall is over, and how long someone stands at the end before it starts again. */
	private static final int LOW = -7, REST = 30;

	/** Someone on a dock. */
	private static final class Go {
		final UUID id;
		/** When the time began to run, or -1. When it starts over, or 0. */
		int from = -1, over;
		int threw;
		/** The targets or beds that are left. */
		final Set<BlockPos> left = new HashSet<>();
		/** They still have to hit the one that moves. */
		boolean moves;

		Go(UUID id) {
			this.id = id;
		}
	}

	private final Map<Lane, Go> on = new EnumMap<>(Lane.class);
	private final Map<Lane, Entity> boards = new EnumMap<>(Lane.class);

	Docks(Lobby lobby) {
		super(lobby);
	}

	private Lane of(UUID id) {
		for (Map.Entry<Lane, Go> e : on.entrySet()) if (e.getValue().id.equals(id)) return e.getKey();
		return null;
	}

	@Override
	boolean has(UUID id) {
		return of(id) != null;
	}

	@Override
	void open() {
		on.clear();
		boards.clear();
		swinging = null;
		for (Lane lane : Lane.values()) {
			show(lane);
			clear(lane);
		}
	}

	private void show(Lane lane) {
		boards.put(lane, lobby.words(boards.get(lane), lobby.at(Lane.FROM + 1.5, 2.6, lane.z), lobby.board(lane.label, lane.key, 3), 1));
	}

	private Vec3 start(Lane lane) {
		int[] at = lane.start();
		return lobby.at(at[0], at[1], at[2]);
	}

	private Vec3 goal(Lane lane) {
		int[] at = lane.goal();
		return lobby.at(at[0], at[1], at[2]);
	}

	// What stands there

	/** Takes away what people built, and puts back what they took. */
	private void clear(Lane lane) {
		ServerLevel level = game.arenaLevel();
		if (lane == Lane.BOW) {
			for (int[] at : Lane.TARGETS) lobby.set(lobby.block(at[0], at[1], at[2]), "target");
			if (swinging == null || swinging.isRemoved()) swinging = lobby.keep(Displays.block(level, swing(), Play.block("target").defaultBlockState(), 1));
			return;
		}
		if (lane == Lane.BEDS) {
			beds();
			return;
		}
		if (lane == Lane.FIREBALLS) return;
		for (int x = Lane.FROM; x <= lane.goal()[0] + 5; x++) for (int y = LOW - 2; y <= 10; y++) for (int z = -3; z <= 3; z++) {
			BlockPos at = lobby.block(x, y, lane.z + z);
			if (level.getBlockState(at).is(Play.block(WOOL))) lobby.set(at, "air");
		}
	}

	/** What's around the beds: inside, and over that. Each needs something else in the hand. */
	private static final String[][] COVERS = {{"red_wool", "oak_planks"}, {"end_stone", "red_wool"}, {"oak_planks", "red_terracotta"}};

	/** Three beds with the same three covers every time, in another order every time. */
	private void beds() {
		java.util.List<String[]> covers = new java.util.ArrayList<>(java.util.List.of(COVERS));
		for (int i = covers.size() - 1; i > 0; i--) java.util.Collections.swap(covers, i, game.random().nextInt(i + 1));
		for (int i = 0; i < Lane.ISLES.length; i++) bed(Lane.ISLES[i], covers.get(i));
	}

	private void bed(int at, String[] cover) {
		for (int y = 2; y >= 0; y--) for (int x = -2; x <= 3; x++) for (int z = -2; z <= 2; z++) {
			int out = Math.max(Math.max(-x, x - 1), Math.abs(z)), far = Math.max(out, 0) + y;
			lobby.set(lobby.block(at + x, y, Lane.BEDS.z + z), out <= 0 && y == 0 ? "red_bed[facing=east,part=" + (x == 0 ? "foot" : "head") + "]" : far <= 1 ? cover[0] : far <= 2 ? cover[1] : "air");
		}
	}

	/** What's over the beds now, from the first island to the last, for the tests. */
	String covers() {
		StringBuilder all = new StringBuilder();
		for (int x : Lane.ISLES) all.append(Recaps.itemId(new ItemStack(game.arenaLevel().getBlockState(lobby.block(x - 2, 0, Lane.BEDS.z)).getBlock()))).append(' ');
		return all.toString().strip();
	}

	// The target that moves

	private Entity swinging;

	Vec3 swinging() {
		return swinging == null ? null : swinging.position();
	}

	/** Where it is now. It slows down at both ends, like anything that hangs. */
	private Vec3 swing() {
		return lobby.at(Lane.RAIL, Lane.HIGH, Lane.BOW.z + Math.sin(game.clock * Math.TAU / 100) * Lane.SWING);
	}

	@Override
	void tick(int now) {
		if (swinging == null || swinging.isRemoved()) return;
		Vec3 at = swing();
		swinging.setPos(at.x, at.y, at.z);
		Go go = on.get(Lane.BOW);
		if (go == null || !go.moves || go.over > 0) return;
		// It isn't a block, so the game doesn't know that an arrow went into it.
		AABB box = new AABB(at.x - 0.6, at.y - 0.1, at.z - 0.6, at.x + 0.6, at.y + 1.1, at.z + 0.6);
		for (AbstractArrow arrow : game.arenaLevel().getEntitiesOfClass(AbstractArrow.class, box.inflate(5))) {
			if (!(arrow.getOwner() instanceof ServerPlayer by) || !by.getUUID().equals(go.id)) continue;
			Vec3 to = arrow.position(), from = to.subtract(arrow.getDeltaMovement());
			if (!box.contains(to) && box.clip(from, to.add(arrow.getDeltaMovement().scale(0.5))).isEmpty()) continue;
			arrow.discard();
			go.moves = false;
			Displays.remove(swinging);
			swinging = null;
			game.arenaLevel().sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.5, at.z, 14, 0.3, 0.3, 0.3, 0.03);
			struck(by, go);
			return;
		}
	}

	/** One less to hit. */
	private void struck(ServerPlayer by, Go go) {
		int left = go.left.size() + (go.moves ? 1 : 0);
		Game.soundFor(by, SoundEvents.NOTE_BLOCK_PLING.value(), 1 + (Lane.TARGETS.length + 1 - left) * 0.15f);
		if (left == 0) finish(by, Lane.BOW, go, game.clock);
	}

	// Coming and going

	@Override
	void tick(ServerPlayer p, int now) {
		if (Bots.is(p)) return;
		Lane lane = of(p.getUUID());
		if (lane == null) {
			begin(p, now);
			return;
		}
		Go go = on.get(lane);
		Vec3 at = lobby.from(p);
		if (go.over > 0) {
			if (now >= go.over) again(p, lane, go, now);
			return;
		}
		// Back on land. That's enough for now.
		if (at.x < Lane.FROM + 1 && at.y > -1) {
			leave(p);
			return;
		}
		if (at.y < LOW) {
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.4f);
			again(p, lane, go, now);
		} else {
			// The time runs from the moment they leave the dock.
			if (go.from < 0 && at.x > Lane.END + 0.9) go.from = now;
			Vec3 goal = goal(lane);
			if ((lane == Lane.BRIDGING || lane == Lane.FIREBALLS) && p.onGround() && Math.hypot(p.getX() - goal.x, p.getZ() - goal.z) < (lane == Lane.FIREBALLS ? Lane.PLATFORMS[Lane.PLATFORMS.length - 1][2] / 10.0 + 0.4 : 3.6) && Math.abs(p.getY() - goal.y) < 0.6) finish(p, lane, go, now);
			if (go.over == 0) game.steady(p, Hud.Line.RUN, line(p, lane, Lobby.time(go.from < 0 ? 0 : now - go.from)));
		}
		if (lane == Lane.BRIDGING) for (int i = 0; i < 2; i++) if (p.getInventory().getItem(i).getCount() < 32) Play.put(p, i, new ItemStack(Play.item(WOOL), 64));
	}

	/** How it goes, and what they did best. */
	private Component line(ServerPlayer p, Lane lane, String now) {
		MutableComponent text = Component.literal(now).withStyle(ChatFormatting.WHITE);
		int best = game.records.best(lane.key, p.getStringUUID());
		return best < 0 ? text : text.append(Component.literal("  Best " + Lobby.time(best)).withStyle(ChatFormatting.GRAY));
	}

	private void begin(ServerPlayer p, int now) {
		BlockPos at = p.blockPosition();
		for (Lane lane : Lane.values()) {
			int[] s = lane.start();
			if (!at.equals(lobby.block(s[0], s[1], s[2]))) continue;
			Go there = on.get(lane);
			ServerPlayer other = there == null ? null : game.server.getPlayerList().getPlayer(there.id);
			if (other != null) {
				if (now % 20 == 0) game.flash(p, Component.literal(other.getPlainTextName() + " is on this one").withStyle(ChatFormatting.YELLOW));
				return;
			}
			Go go = new Go(p.getUUID());
			on.put(lane, go);
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f);
			again(p, lane, go, now);
			return;
		}
	}

	/** How far someone is, for finding out why something doesn't count. */
	String state(UUID id) {
		Lane lane = of(id);
		if (lane == null) return "on none of them";
		Go go = on.get(lane);
		return lane + ", from " + go.from + ", over " + go.over + ", left " + go.left;
	}

	/** From the beginning, with everything they need. */
	private void again(ServerPlayer p, Lane lane, Go go, int now) {
		go.from = -1;
		go.over = 0;
		clear(lane);
		go.left.clear();
		go.moves = lane == Lane.BOW;
		if (lane == Lane.BOW) for (int[] at : Lane.TARGETS) go.left.add(lobby.block(at[0], at[1], at[2]));
		if (lane == Lane.BEDS) for (int x : Lane.ISLES) go.left.add(lobby.block(x, 0, lane.z));
		p.setGameMode(lane == Lane.BOW || lane == Lane.FIREBALLS ? GameType.ADVENTURE : GameType.SURVIVAL);
		p.getInventory().clearContent();
		switch (lane) {
			case BRIDGING -> {
				Play.put(p, 0, new ItemStack(Play.item(WOOL), 64));
				Play.put(p, 1, new ItemStack(Play.item(WOOL), 64));
			}
			case FIREBALLS -> Play.put(p, 0, new ItemStack(Items.FIRE_CHARGE, 8));
			case BOW -> {
				Play.put(p, 0, Play.enchanted(p, Play.tool(Items.BOW, "Bow", ChatFormatting.WHITE), Enchantments.INFINITY, 1));
				Play.put(p, 9, new ItemStack(Items.ARROW));
			}
			case BEDS -> {
				Play.put(p, 0, Play.tool(Items.SHEARS, "Shears", ChatFormatting.WHITE));
				Play.put(p, 1, Play.enchanted(p, Play.tool(Items.IRON_PICKAXE, "Pickaxe", ChatFormatting.WHITE), Enchantments.EFFICIENCY, 2));
				Play.put(p, 2, Play.enchanted(p, Play.tool(Items.IRON_AXE, "Axe", ChatFormatting.WHITE), Enchantments.EFFICIENCY, 2));
			}
		}
		Play.put(p, 8, Lobby.door());
		p.inventoryMenu.broadcastChanges();
		Vec3 start = start(lane), goal = goal(lane);
		lobby.put(p, start, goal);
	}

	private void finish(ServerPlayer p, Lane lane, Go go, int now) {
		if (go.from < 0 || go.over > 0) return;
		game.hud.gone(p, Hud.Line.RUN);
		lobby.done(p, lane.key, lane.label.toLowerCase(java.util.Locale.ROOT), now - go.from, true);
		go.over = now + REST;
		show(lane);
	}

	@Override
	void leave(ServerPlayer p) {
		Lane lane = of(p.getUUID());
		if (lane == null) return;
		on.remove(lane);
		clear(lane);
		game.hud.gone(p, Hud.Line.RUN);
		p.setGameMode(GameType.ADVENTURE);
		lobby.carry(p);
		if (lobby.from(p).x > Lane.FROM + 1) lobby.put(p, lobby.at(Lane.FROM - 1, 0, lane.z), goal(lane));
	}

	// What they do

	@Override
	boolean uses(ServerPlayer p, ItemStack held) {
		Lane lane = of(p.getUUID());
		Go go = on.get(lane);
		if (lane == Lane.BOW && held.is(Items.BOW) && go.from < 0 && go.over == 0) go.from = game.clock;
		if (lane != Lane.FIREBALLS || !held.is(Items.FIRE_CHARGE)) return false;
		if (game.clock - go.threw >= 10) {
			go.threw = game.clock;
			Fireball.shoot(p, lobby.middle.getY() - 24, this::blast);
			Game.soundFor(p, SoundEvents.GHAST_SHOOT, 1);
			held.setCount(8);
		}
		p.containerMenu.sendAllDataToRemote();
		return true;
	}

	private void blast(Vec3 at, ServerPlayer by) {
		ServerLevel level = game.arenaLevel();
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		if (by == null) return;
		Game.soundFor(by, SoundEvents.GENERIC_EXPLODE.value(), 1);
		if (game.phase() == Phase.LOBBY && of(by.getUUID()) == Lane.FIREBALLS) Fireball.launch(game, by, by, at, 4.6, 1);
	}

	@Override
	boolean builds(ServerPlayer p, BlockPos at) {
		Lane lane = of(p.getUUID());
		if (lane != Lane.BRIDGING) return false;
		BlockPos m = lobby.middle;
		return Math.abs(at.getZ() - m.getZ() - lane.z) <= 3 && at.getX() - m.getX() > Lane.END - 1 && at.getX() - m.getX() <= lane.goal()[0] + 4 && at.getY() - m.getY() <= 9;
	}

	@Override
	boolean breaks(ServerPlayer p, BlockPos at, BlockState state) {
		Lane lane = of(p.getUUID());
		if (lane == Lane.BRIDGING) return state.is(Play.block(WOOL));
		if (lane != Lane.BEDS || lobby.fixed(at)) return false;
		if (!(state.getBlock() instanceof BedBlock)) return true;
		Go go = on.get(lane);
		if (go.over > 0) return false;
		go.left.removeIf(bed -> Math.abs(bed.getX() - at.getX()) <= 2);
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1 + (Lane.ISLES.length - go.left.size()) * 0.25f);
		if (go.left.isEmpty()) finish(p, lane, go, game.clock);
		return true;
	}

	@Override
	void lands(ServerPlayer by, Projectile what, HitResult hit) {
		Lane lane = of(by.getUUID());
		Go go = on.get(lane);
		if (lane != Lane.BOW || go.over > 0 || !(hit instanceof BlockHitResult b) || !go.left.remove(b.getBlockPos())) return;
		BlockPos at = b.getBlockPos();
		lobby.set(at, "air");
		what.discard();
		game.arenaLevel().sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 14, 0.3, 0.3, 0.3, 0.03);
		struck(by, go);
	}
}
