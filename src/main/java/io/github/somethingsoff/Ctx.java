package io.github.somethingsoff;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Everything a prank needs to know about its victim right now. */
public final class Ctx {
	public final ServerPlayer p;
	public final ServerLevel level;
	public final MinecraftServer server;
	public final RandomSource rnd;
	private Map<Block, List<BlockPos>> nearby;

	public Ctx(ServerPlayer p) {
		this.p = p;
		this.level = p.level();
		this.server = level.getServer();
		this.rnd = p.getRandom();
	}

	public UUID id() {
		return p.getUUID();
	}

	/** Runs later with a fresh context, unless they've left or are dead by then. */
	public void later(int ticks, Consumer<Ctx> run) {
		UUID who = id();
		Sched.later(who, ticks, () -> with(who, run));
	}

	public void undo(int ticks, Consumer<Ctx> run) {
		UUID who = id();
		Sched.undo(who, ticks, () -> {
			ServerPlayer now = server.getPlayerList().getPlayer(who);
			if (now != null) {
				run.accept(new Ctx(now));
			}
		});
	}

	/** Repeats until {@code step} returns false. */
	public void repeat(int period, int total, Predicate<Ctx> step) {
		UUID who = id();
		Sched.repeat(who, period, total, () -> {
			ServerPlayer now = server.getPlayerList().getPlayer(who);
			return now != null && (!now.isAlive() || step.test(new Ctx(now)));
		});
	}

	private void with(UUID who, Consumer<Ctx> run) {
		ServerPlayer now = server.getPlayerList().getPlayer(who);
		if (now != null && now.isAlive()) {
			run.accept(new Ctx(now));
		}
	}

	public int between(int min, int max) {
		return min + rnd.nextInt(max - min + 1);
	}

	public <T> T any(List<T> list) {
		return list.isEmpty() ? null : list.get(rnd.nextInt(list.size()));
	}

	/** Other people who can be pranked or blamed. */
	public List<ServerPlayer> friends() {
		return server.getPlayerList().getPlayers().stream().filter(o -> o != p && !o.isSpectator()).toList();
	}

	public ServerPlayer friend() {
		return any(friends());
	}

	public Block block(String id) {
		return Fx.block(id);
	}

	private Map<Block, List<BlockPos>> nearby() {
		if (nearby == null) {
			nearby = new HashMap<>();
			BlockPos at = p.blockPosition();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, -4, -10), at.offset(10, 5, 10))) {
				BlockState state = level.getBlockState(pos);
				if (!state.isAir() && pos.distSqr(at) > 9 && showing(pos)) {
					nearby.computeIfAbsent(state.getBlock(), b -> new ArrayList<>()).add(pos.immutable());
				}
			}
		}
		return nearby;
	}

	private boolean showing(BlockPos pos) {
		for (var side : net.minecraft.core.Direction.values()) {
			if (!level.getBlockState(pos.relative(side)).isSolidRender()) {
				return true;
			}
		}
		return false;
	}

	/** A visible block of this type within about ten blocks, or null. */
	public BlockPos find(Block block) {
		List<BlockPos> spots = nearby().get(block);
		return spots == null ? null : any(spots);
	}

	public List<BlockPos> findAll(Predicate<BlockState> test) {
		List<BlockPos> out = new ArrayList<>();
		nearby().forEach((b, spots) -> spots.forEach(pos -> {
			if (test.test(level.getBlockState(pos))) {
				out.add(pos);
			}
		}));
		return out;
	}

	public <T extends Entity> List<T> around(Class<T> type, double range, Predicate<T> test) {
		return level.getEntitiesOfClass(type, p.getBoundingBox().inflate(range), e -> e != p && e.isAlive() && test.test(e));
	}

	/** Offset from their eyes: angle 0 is straight ahead, 180 behind. */
	public Vec3 offset(double angle, double distance, double up) {
		double yaw = Math.toRadians(p.getYRot() + angle);
		return p.position().add(-Math.sin(yaw) * distance, up, Math.cos(yaw) * distance);
	}

	/** Somewhere you could stand at roughly this angle and distance, or null. */
	public Vec3 standing(double angle, double spread, int min, int max) {
		for (int tries = 0; tries < 24; tries++) {
			Vec3 at = offset(angle + (rnd.nextDouble() * 2 - 1) * spread, between(min, max), 0);
			BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
			if (!level.isLoaded(pos)) {
				continue;
			}
			pos.move(0, 6, 0);
			for (int i = 0; i < 14; i++, pos.move(0, -1, 0)) {
				if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
						&& level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
						&& level.getFluidState(pos).isEmpty()
						&& level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
					return Vec3.atBottomCenterOf(pos);
				}
			}
		}
		return null;
	}

	/** The nearest floor to this spot, up or down three blocks, or null. */
	public Vec3 floor(Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 3, at.z).mutable();
		if (!level.isLoaded(pos)) {
			return null;
		}
		for (int i = 0; i < 7; i++, pos.move(0, -1, 0)) {
			if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
					&& level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty()) {
				return new Vec3(at.x, pos.getY(), at.z);
			}
		}
		return null;
	}

	/** Steps along the ground from one spot to another, {@code step} blocks apart. Stops early at a wall or a drop. */
	public List<Vec3> path(Vec3 from, Vec3 to, double step) {
		List<Vec3> out = new ArrayList<>();
		int steps = Math.max(1, (int) (from.distanceTo(to) / step));
		Vec3 last = from;
		for (int i = 0; i <= steps; i++) {
			Vec3 flat = from.lerp(to, i / (double) steps);
			Vec3 next = floor(new Vec3(flat.x, last.y, flat.z));
			if (next == null || Math.abs(next.y - last.y) > 1.1) {
				break;
			}
			out.add(next);
			last = next;
		}
		return out;
	}

	/** True when this spot is well inside their view. */
	public boolean looking(Vec3 at) {
		return p.getViewVector(1).dot(at.subtract(p.getEyePosition()).normalize()) > 0.45;
	}
}
