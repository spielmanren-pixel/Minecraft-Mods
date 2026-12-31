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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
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
		/** For clutches: how many in a row, when the next hit comes, and how long they've been standing since the last one. */
		int count, hitAt, calm;
		boolean flying;
		int threw;
		final Set<BlockPos> left = new HashSet<>();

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

	private static String key(Lane lane) {
		return "practice_" + lane.name().toLowerCase(java.util.Locale.ROOT);
	}

	@Override
	void open() {
		on.clear();
		boards.clear();
		for (Lane lane : Lane.values()) {
			show(lane);
			clear(lane);
		}
	}

	private void show(Lane lane) {
		boards.put(lane, lobby.words(boards.get(lane), lobby.at(Lane.FROM + 1.5, 2.6, lane.z), lobby.board(lane.label, key(lane), lane != Lane.CLUTCHES, 1), 1));
	}

	private Vec3 start(Lane lane) {
		int[] at = lane == Lane.CLUTCHES ? lane.goal() : lane.start();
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
			return;
		}
		if (lane == Lane.BEDS) {
			bed();
			return;
		}
		if (lane == Lane.FIREBALLS) return;
		for (int x = Lane.FROM; x <= lane.goal()[0] + 9; x++) for (int y = LOW - 2; y <= 10; y++) for (int z = -3; z <= 3; z++) {
			BlockPos at = lobby.block(x, y, lane.z + z);
			if (level.getBlockState(at).is(Play.block(WOOL))) lobby.set(at, "air");
		}
	}

	/** A bed under wool, and that under planks, the way most people cover theirs. */
	private void bed() {
		int[] g = Lane.BEDS.goal();
		for (int y = 2; y >= 0; y--) for (int x = -2; x <= 3; x++) for (int z = -2; z <= 2; z++) {
			int out = Math.max(Math.max(-x, x - 1), Math.abs(z));
			String what = out <= 0 && y == 0 ? "red_bed[facing=east,part=" + (x == 0 ? "foot" : "head") + "]" : Math.max(out, 0) + y <= 1 ? "red_wool" : Math.max(out, 0) + y <= 2 ? "oak_planks" : "air";
			lobby.set(lobby.block(g[0] + x, g[1] + y, g[2] + z), what);
		}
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
		if (lane == Lane.CLUTCHES) clutch(p, go, at, now);
		else if (at.y < LOW) {
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.4f);
			again(p, lane, go, now);
		} else {
			// The time runs from the moment they leave the dock.
			if (go.from < 0 && at.x > Lane.END + 0.9) go.from = now;
			Vec3 goal = goal(lane);
			if ((lane == Lane.BRIDGING || lane == Lane.FIREBALLS) && p.onGround() && Math.hypot(p.getX() - goal.x, p.getZ() - goal.z) < 3.4 && Math.abs(p.getY() - goal.y) < 0.6) finish(p, lane, go, now);
			if (go.over == 0) game.steady(p, Hud.Line.GOAL, line(p, lane, Lobby.time(go.from < 0 ? 0 : now - go.from)));
		}
		if (lane == Lane.BRIDGING || lane == Lane.CLUTCHES) for (int i = 0; i < 2; i++) if (p.getInventory().getItem(i).getCount() < 32) Play.put(p, i, new ItemStack(Play.item(WOOL), 64));
	}

	/** How it goes, and what they did best. */
	private Component line(ServerPlayer p, Lane lane, String now) {
		MutableComponent text = Component.literal(now).withStyle(ChatFormatting.WHITE);
		int best = game.records.best(key(lane), p.getStringUUID());
		return best < 0 ? text : text.append(Component.literal("  Best " + (lane == Lane.CLUTCHES ? best : Lobby.time(best))).withStyle(ChatFormatting.GRAY));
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
		go.calm = 0;
		go.flying = false;
		go.hitAt = now + 50;
		clear(lane);
		go.left.clear();
		if (lane == Lane.BOW) for (int[] at : Lane.TARGETS) go.left.add(lobby.block(at[0], at[1], at[2]));
		p.setGameMode(lane == Lane.BOW || lane == Lane.FIREBALLS ? GameType.ADVENTURE : GameType.SURVIVAL);
		p.getInventory().clearContent();
		switch (lane) {
			case BRIDGING, CLUTCHES -> {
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
				Play.put(p, 1, Play.enchanted(p, Play.tool(Items.IRON_AXE, "Axe", ChatFormatting.WHITE), Enchantments.EFFICIENCY, 2));
			}
		}
		Play.put(p, 8, Lobby.door());
		p.inventoryMenu.broadcastChanges();
		Vec3 start = start(lane), goal = goal(lane);
		lobby.put(p, start, lane == Lane.CLUTCHES ? start.add(1, 0, 0) : goal);
	}

	private void finish(ServerPlayer p, Lane lane, Go go, int now) {
		if (go.from < 0 || go.over > 0) return;
		game.hud.gone(p, Hud.Line.GOAL);
		lobby.done(p, key(lane), lane.label.toLowerCase(java.util.Locale.ROOT), now - go.from, true);
		go.over = now + REST;
		show(lane);
	}

	@Override
	void leave(ServerPlayer p) {
		Lane lane = of(p.getUUID());
		if (lane == null) return;
		on.remove(lane);
		clear(lane);
		game.hud.gone(p, Hud.Line.GOAL);
		p.setGameMode(GameType.ADVENTURE);
		lobby.carry(p);
		if (lobby.from(p).x > Lane.FROM + 1) lobby.put(p, lobby.at(Lane.FROM - 1, 0, lane.z), goal(lane));
	}

	// Clutches

	/** Every few seconds something throws them off, and only their blocks get them back up. */
	private void clutch(ServerPlayer p, Go go, Vec3 at, int now) {
		if (at.y < LOW) {
			go.count = 0;
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.4f);
			again(p, Lane.CLUTCHES, go, now);
			return;
		}
		if (!go.flying && now >= go.hitAt) {
			double a = game.random().nextDouble() * Math.TAU, hard = Math.min(1.25, 0.8 + go.count * 0.02);
			Play.push(p, Math.cos(a) * hard, 0.42, Math.sin(a) * hard);
			Game.soundFor(p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1);
			go.flying = true;
			go.hitAt = now;
			go.calm = 0;
		} else if (go.flying && now - go.hitAt > 6) {
			go.calm = p.onGround() ? go.calm + 1 : 0;
			if (go.calm >= 14) {
				go.count++;
				if (game.records.best(key(Lane.CLUTCHES), p.getStringUUID(), p.getPlainTextName(), go.count, false)) show(Lane.CLUTCHES);
				Game.soundFor(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1);
				again(p, Lane.CLUTCHES, go, now);
			}
		}
		game.steady(p, Hud.Line.GOAL, line(p, Lane.CLUTCHES, go.count + " in a row"));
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
		if (lane != Lane.BRIDGING && lane != Lane.CLUTCHES) return false;
		BlockPos m = lobby.middle;
		return Math.abs(at.getZ() - m.getZ() - lane.z) <= 3 && at.getX() - m.getX() > Lane.END - 1 && at.getX() - m.getX() <= lane.goal()[0] + 8 && at.getY() - m.getY() <= 9;
	}

	@Override
	boolean breaks(ServerPlayer p, BlockPos at, BlockState state) {
		Lane lane = of(p.getUUID());
		if (lane == Lane.BRIDGING || lane == Lane.CLUTCHES) return state.is(Play.block(WOOL));
		if (lane != Lane.BEDS) return false;
		if (state.getBlock() instanceof BedBlock) {
			finish(p, lane, on.get(lane), game.clock);
			return true;
		}
		return state.is(Play.block("red_wool")) || state.is(Play.block("oak_planks")) && at.getX() - lobby.middle.getX() > Lane.END + 5;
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
		Game.soundFor(by, SoundEvents.NOTE_BLOCK_PLING.value(), 1 + (Lane.TARGETS.length - go.left.size()) * 0.15f);
		if (go.left.isEmpty()) finish(by, lane, go, game.clock);
	}
}
