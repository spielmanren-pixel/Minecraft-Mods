package io.github.somethingsoff;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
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
	/** Lets the tests see what a prank does without waiting for someone to run, look at the sun and so on. */
	public static boolean hurry;
	private Map<Block, List<BlockPos>> nearby;
	private Map<Block, List<BlockPos>> visible;
	private Boolean sky;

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

	/** Waits up to {@code minutes} for the moment it would be noticed, then runs once. */
	public void when(int minutes, Predicate<Ctx> ready, Consumer<Ctx> run) {
		repeat(4, minutes * 1200, n -> {
			if (!n.p.isAlive() || !hurry && !ready.test(n)) {
				return true;
			}
			run.accept(n);
			return false;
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
				if (!state.isAir() && pos.distSqr(at) > 3 && showing(pos)) {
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

	private Map<Block, List<BlockPos>> visible() {
		if (visible == null) {
			visible = new HashMap<>();
			nearby().forEach((block, spots) -> {
				List<BlockPos> clear = spots.stream().filter(this::sees).toList();
				if (!clear.isEmpty()) {
					visible.put(block, clear);
				}
			});
		}
		return visible;
	}

	/** Nothing solid between their eyes and this spot, whichever way they're facing. */
	public boolean clear(Vec3 at) {
		return blocker(at) == null;
	}

	/** The first thing in the way, or null. Glass, flowers and water don't count. */
	private BlockPos blocker(Vec3 at) {
		Vec3 eye = p.getEyePosition();
		// Looking into places that aren't loaded would make the game load them.
		if (at.distanceToSqr(eye) > 128 * 128 || !level.isLoaded(BlockPos.containing(at)) || !level.isLoaded(BlockPos.containing(eye.lerp(at, 0.5)))) {
			return BlockPos.containing(at);
		}
		var hit = level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		return hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos();
	}

	private boolean sees(BlockPos pos) {
		Vec3 middle = Vec3.atCenterOf(pos);
		BlockPos first = blocker(middle);
		if (first == null || first.equals(pos)) {
			return true;
		}
		Vec3 back = p.getEyePosition().subtract(middle);
		for (var side : net.minecraft.core.Direction.values()) {
			Vec3 out = side.getUnitVec3();
			if (out.dot(back) > 0.5 && clear(middle.add(out.scale(0.51)))) {
				return true;
			}
		}
		return false;
	}

	/** They could see it if they looked. */
	public boolean sees(Entity e) {
		return e.level() == level && (p.hasLineOfSight(e) || clear(e.position().add(0, 0.2, 0)));
	}

	/** On their screen this moment. */
	public boolean inView(Vec3 at) {
		return facing(at) && clear(at);
	}

	/** Whatever is at this spot is on their screen, even if it's solid all the way through. */
	public boolean glimpses(Vec3 at) {
		return facing(at) && sees(BlockPos.containing(at));
	}

	public boolean inView(Entity e) {
		return facing(e.position().add(0, e.getBbHeight() / 2, 0)) && sees(e);
	}

	private boolean facing(Vec3 at) {
		return p.getLookAngle().dot(at.subtract(p.getEyePosition()).normalize()) > 0.6;
	}

	/** Blocks like this within about ten blocks that they could see if they looked. */
	public List<BlockPos> seen(Predicate<BlockState> test) {
		return matching(visible(), test);
	}

	/** One they could see, on their screen already if possible. For things that last. */
	public BlockPos pick(Predicate<BlockState> test) {
		List<BlockPos> all = seen(test);
		List<BlockPos> now = onScreen(all);
		return any(now.isEmpty() ? all : now);
	}

	/** One that's on their screen this moment, or null. For things that are over in a few seconds. */
	public BlockPos pickNow(Predicate<BlockState> test) {
		return any(onScreen(seen(test)));
	}

	public List<BlockPos> onScreen(List<BlockPos> spots) {
		return spots.stream().filter(pos -> facing(Vec3.atCenterOf(pos))).toList();
	}

	/** Like {@link #pick}, quicker for one type of block. */
	public BlockPos find(Block block) {
		List<BlockPos> all = visible().getOrDefault(block, List.of());
		List<BlockPos> now = onScreen(all);
		return any(now.isEmpty() ? all : now);
	}

	/** Everything like this nearby that isn't buried, seen or not. For what sort of place this is, and changes to all of something. */
	public List<BlockPos> findAll(Predicate<BlockState> test) {
		return matching(nearby(), test);
	}

	private List<BlockPos> matching(Map<Block, List<BlockPos>> among, Predicate<BlockState> test) {
		List<BlockPos> out = new ArrayList<>();
		among.forEach((b, spots) -> spots.forEach(pos -> {
			if (test.test(level.getBlockState(pos))) {
				out.add(pos);
			}
		}));
		return out;
	}

	public <T extends Entity> List<T> around(Class<T> type, double range, Predicate<T> test) {
		return level.getEntitiesOfClass(type, p.getBoundingBox().inflate(range), e -> e != p && e.isAlive() && test.test(e));
	}

	/** Mobs or people they could see if they looked. */
	public <T extends Entity> List<T> watched(Class<T> type, double range, Predicate<T> test) {
		return around(type, range, e -> test.test(e) && sees(e));
	}

	/** One of these, on their screen already if possible. With {@code now} it has to be. */
	public <T extends Entity> T one(List<T> all, boolean now) {
		List<T> front = all.stream().filter(this::inView).toList();
		return any(front.isEmpty() && !now ? all : front);
	}

	/** A friend who can't be seen from here, so a pretend one doesn't end up next to the real one. */
	public ServerPlayer absentFriend() {
		return any(friends().stream().filter(f -> !sees(f)).toList());
	}

	public boolean moving() {
		return p.getKnownMovement().horizontalDistance() > 0.05;
	}

	public boolean overworld() {
		return level.dimension() == Level.OVERWORLD;
	}

	/** True if some sky can be seen from where they are, straight up or out of a window. */
	public boolean openSky() {
		if (sky == null) {
			sky = above(p.getEyePosition()) || skyBetween();
		}
		return sky;
	}

	/** Nothing at all over this spot. */
	private boolean above(Vec3 at) {
		return at.y >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
	}

	private boolean skyBetween() {
		for (int up : new int[]{60, 35, 12}) {
			for (int round = 0; round < 360; round += 30) {
				Vec3 way = Vec3.directionFromRotation(-up, round).scale(32);
				Vec3 end = p.getEyePosition().add(way);
				if (clear(end) && above(end)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Rain can be seen here: not a desert, not a windowless room. */
	public boolean rainShows() {
		return overworld() && level.getBiome(p.blockPosition()).value().hasPrecipitation() && openSky();
	}

	/** The sun, or the moon, is on their screen this moment. */
	public boolean sunInView(boolean moon) {
		if (!overworld() || level.isRaining()) {
			return false;
		}
		double day = (level.getDefaultClockTime() % 24000) / 24000.0 - 0.25;
		day -= Math.floor(day);
		double turn = (day * 2 + 0.5 - Math.cos(day * Math.PI) / 2) / 3 * Math.PI * 2;
		Vec3 way = new Vec3(-Math.sin(turn), Math.cos(turn), 0).scale(moon ? -1 : 1);
		return way.y > 0.03 && p.getLookAngle().dot(way) > 0.6 && clear(p.getEyePosition().add(way.scale(64)));
	}

	/** Offset from their eyes: angle 0 is straight ahead, 180 behind. */
	public Vec3 offset(double angle, double distance, double up) {
		double yaw = Math.toRadians(p.getYRot() + angle);
		return p.position().add(-Math.sin(yaw) * distance, up, Math.cos(yaw) * distance);
	}

	/** Somewhere you could stand at roughly this angle and distance, and be seen from here, or null. */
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
						&& level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
						&& clear(Vec3.atBottomCenterOf(pos).add(0, 0.5, 0))) {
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

	/** At least this share of the way can be seen from here. */
	public boolean mostly(List<Vec3> path, double share) {
		int all = 0, good = 0;
		for (int i = 0; i < path.size(); i += Math.max(1, path.size() / 20)) {
			all++;
			good += clear(path.get(i).add(0, 0.5, 0)) ? 1 : 0;
		}
		return all > 0 && good >= all * share;
	}

	/** True when this spot is well inside their view. */
	public boolean looking(Vec3 at) {
		return p.getLookAngle().dot(at.subtract(p.getEyePosition()).normalize()) > 0.45;
	}
}
