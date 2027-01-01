package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Finds the way on foot: along the ground, up steps, down drops, over gaps, up ladders and through water. Whoever
 * carries blocks can also go over nothing at all, and straight up. Every search looks at the world once and is then
 * thrown away, so it's always about how things are now.
 */
final class Walk {
	/** How someone gets to a place from the one before it. */
	enum By {
		WALK, JUMP, LEAP, DROP, CLIMB, SWIM, LAY, PILE, DIG
	}

	/** One step of the way. The feet can be a bit above or below the block's own height, as on a slab. */
	record Step(BlockPos at, double feet, By by) {
		Vec3 spot() {
			return new Vec3(at.getX() + 0.5, feet, at.getZ() + 0.5);
		}
	}

	/** What a block means for someone's feet. */
	private record Cell(double top, boolean open, boolean water, boolean climb, boolean bad, float hard) {
	}

	private static final Cell AIR = new Cell(0, true, false, false, false, 0), OUT = new Cell(1, false, false, false, true, -1);

	private static final class Node {
		final int x, y, z;
		double feet, cost = Double.MAX_VALUE, left;
		Node from;
		By by = By.WALK;
		int laid;
		boolean done;

		Node(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}

		double all() {
			return cost + left;
		}
	}

	private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	private final ServerLevel level;
	private final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
	private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.all(), b.all()));
	/** How many blocks there are to lay, how long digging takes or null for no digging, and how far down is still fine. */
	private int lay;
	private ToDoubleFunction<BlockPos> dig;
	private int drop = 3;
	/** How many blocks high whoever walks here is. */
	private int tall = 2;
	private ToDoubleFunction<BlockPos> dislike;
	private java.util.function.Predicate<BlockPos> firm;
	/** Heads straight for it, whatever that takes. */
	private boolean eager;
	/** Whether the last search got all the way. */
	private boolean whole;

	Walk(ServerLevel level) {
		this.level = level;
	}

	Walk lays(int blocks) {
		lay = blocks;
		return this;
	}

	/** Lets it go through walls as well. Gets how long a block takes, in ticks. */
	Walk digs(ToDoubleFunction<BlockPos> time) {
		dig = time;
		return this;
	}

	Walk drops(int blocks) {
		drop = blocks;
		return this;
	}

	Walk tall(double height) {
		tall = Math.clamp((int) Math.ceil(height - 0.01), 1, 5);
		return this;
	}

	/** Makes some places worth going around. Gets the block someone would stand in. */
	Walk avoids(ToDoubleFunction<BlockPos> what) {
		dislike = what;
		return this;
	}

	Walk keeps(java.util.function.Predicate<BlockPos> what) {
		firm = what;
		return this;
	}

	Walk eager(boolean yes) {
		eager = yes;
		return this;
	}

	boolean whole() {
		return whole;
	}

	// What's there

	private Cell cell(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		Cell known = cells.get(key);
		if (known != null) return known;
		BlockPos pos = new BlockPos(x, y, z);
		Cell cell = y < level.getMinY() ? AIR : !level.hasChunk(x >> 4, z >> 4) ? OUT : read(pos);
		cells.put(key, cell);
		return cell;
	}

	private Cell read(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return AIR;
		// Through a door that stands open, next to its edge.
		if (state.is(BlockTags.DOORS) && state.getOptionalValue(BlockStateProperties.OPEN).orElse(false)) return AIR;
		boolean water = state.getFluidState().is(FluidTags.WATER);
		boolean bad = state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.SWEET_BERRY_BUSH)
			|| state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.COBWEB);
		VoxelShape shape = state.getCollisionShape(level, pos);
		double top = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
		return new Cell(top, shape.isEmpty() && !bad, water, state.is(BlockTags.CLIMBABLE), bad, state.getDestroySpeed(level, pos));
	}

	/** How high someone's feet are when they stand in this block, or NaN when nobody can. */
	double feet(int x, int y, int z) {
		Cell at = cell(x, y, z);
		if (at.bad) return Double.NaN;
		double feet = y;
		if (at.top > 0) {
			if (at.top > 0.6) return Double.NaN;
			feet += at.top;
		} else if (!at.water && !at.climb) {
			Cell under = cell(x, y - 1, z);
			if (under.bad || under.top <= 0.6 || under.top > 1) return Double.NaN;
			feet = y - 1 + under.top;
		}
		for (int h = 1; h < tall; h++) if (!cell(x, y + h, z).open) return Double.NaN;
		return feet - y > 0.2 && !cell(x, y + tall, z).open ? Double.NaN : feet;
	}

	boolean stands(BlockPos at) {
		return !Double.isNaN(feet(at.getX(), at.getY(), at.getZ()));
	}

	/** Room for a body here, with or without a floor. */
	private boolean room(int x, int y, int z) {
		for (int h = 0; h < tall; h++) if (!cell(x, y + h, z).open) return false;
		return true;
	}

	/** The nearest place to stand above or below a spot, or null. */
	BlockPos ground(BlockPos near, int up, int down) {
		for (int d = 0; d <= Math.max(up, down); d++) {
			if (d <= down && stands(near.below(d))) return near.below(d);
			if (d > 0 && d <= up && stands(near.above(d))) return near.above(d);
		}
		return null;
	}

	/** Where someone really stands: with half a foot over an edge, that's the block next to it. */
	BlockPos under(Vec3 feet) {
		int y = (int) Math.floor(feet.y + 0.001);
		BlockPos at = BlockPos.containing(feet.x, y, feet.z);
		for (int step = 0; step < 2; step++) {
			if (stands(at.below(step))) return at.below(step);
			for (int[] way : AROUND) {
				BlockPos side = BlockPos.containing(feet.x + way[0] * 0.31, y - step, feet.z + way[1] * 0.31);
				if (stands(side)) return side;
			}
		}
		BlockPos below = ground(at, 1, 6);
		return below == null ? at : below;
	}

	/** Whether someone can walk straight from one place to another, without a step, a gap or a wall on the way. */
	boolean straight(Vec3 from, Vec3 to) {
		double far = Math.hypot(to.x - from.x, to.z - from.z);
		if (Math.abs(to.y - from.y) > 0.6) return false;
		double side = far < 0.01 ? 0 : 0.3 / far, sx = -(to.z - from.z) * side, sz = (to.x - from.x) * side;
		int y = (int) Math.floor(from.y + 0.001);
		for (double d = 0; d <= far; d += 0.45) {
			double x = from.x + (to.x - from.x) * d / far, z = from.z + (to.z - from.z) * d / far;
			for (int s = -1; s <= 1; s += 2) {
				double feet = feet((int) Math.floor(x + sx * s), y, (int) Math.floor(z + sz * s));
				if (Double.isNaN(feet) || Math.abs(feet - from.y) > 0.6) return false;
			}
		}
		return true;
	}

	// The search

	private Node node(int x, int y, int z) {
		return nodes.computeIfAbsent(BlockPos.asLong(x, y, z), k -> new Node(x, y, z));
	}

	/**
	 * The way to a spot, without the place someone is at already. When there's no way, it's the way to wherever is
	 * closest to it.
	 *
	 * @param close how near is near enough
	 * @param most  how many places it looks at before it gives up
	 */
	List<Step> find(Vec3 from, Vec3 to, double close, int most) {
		nodes.clear();
		open.clear();
		whole = false;
		BlockPos start = under(from);
		Node first = node(start.getX(), start.getY(), start.getZ());
		first.cost = 0;
		double feet = feet(first.x, first.y, first.z);
		first.feet = Double.isNaN(feet) ? from.y : feet;
		first.left = guess(first, to);
		open.add(first);
		Node best = first;
		for (int looked = 0; looked < most && !open.isEmpty(); looked++) {
			Node at = open.poll();
			if (at.done) {
				looked--;
				continue;
			}
			at.done = true;
			if (at.left < best.left) best = at;
			if (Math.hypot(at.x + 0.5 - to.x, at.z + 0.5 - to.z) <= close && Math.abs(at.feet - to.y) < 2.2) {
				best = at;
				whole = true;
				break;
			}
			spread(at, to);
		}
		List<Step> way = new ArrayList<>();
		for (Node n = best; n != null && n != first; n = n.from) way.add(new Step(new BlockPos(n.x, n.y, n.z), n.feet, n.by));
		java.util.Collections.reverse(way);
		return way;
	}

	/** The same way with fewer corners: straight across wherever nothing is in between. */
	List<Step> smooth(Vec3 from, List<Step> way) {
		List<Step> out = new ArrayList<>();
		Vec3 at = from;
		for (int i = 0; i < way.size(); i++) {
			int far = i;
			for (int j = i + 1; j < Math.min(way.size(), i + 12) && way.get(j).by == By.WALK && way.get(i).by == By.WALK && Math.abs(way.get(j).feet - way.get(i).feet) < 0.3; j++) if (straight(at, way.get(j).spot())) far = j;
			out.add(way.get(far));
			at = way.get(far).spot();
			i = far;
		}
		return out;
	}

	private double guess(Node n, Vec3 to) {
		double dx = Math.abs(n.x + 0.5 - to.x), dz = Math.abs(n.z + 0.5 - to.z), dy = to.y - n.feet;
		double flat = Math.max(dx, dz) + 0.41 * Math.min(dx, dz);
		// With blocks in hand anything goes, so there it heads for the goal instead of looking at every other place first.
		return flat * (eager ? 3.3 : lay > 0 ? 1.9 : 1.15) + (dy > 0 ? dy * 1.3 : -dy * 0.35);
	}

	private void reach(Node from, int x, int y, int z, double feet, double cost, By by, Vec3 to) {
		Node n = node(x, y, z);
		if (n.done) return;
		if (dislike != null) cost += dislike.applyAsDouble(new BlockPos(x, y, z));
		if (from.cost + cost >= n.cost - 0.001) return;
		n.cost = from.cost + cost;
		n.feet = feet;
		n.from = from;
		n.by = by;
		n.laid = from.laid + (by == By.LAY || by == By.PILE ? 1 : 0);
		n.left = guess(n, to);
		// A place that was reached before is in there twice. The worse one is skipped when it comes up.
		open.add(n);
	}

	private void spread(Node at, Vec3 to) {
		int x = at.x, y = at.y, z = at.z;
		boolean above = cell(x, y + tall, z).open, wet = cell(x, y, z).water;
		for (int i = 0; i < AROUND.length; i++) {
			int dx = AROUND[i][0], dz = AROUND[i][1], nx = x + dx, nz = z + dz;
			boolean slant = i >= 4;
			double far = slant ? 1.42 : 1;
			if (slant && (!room(nx, y, z) && !low(nx, y, z) || !room(x, y, nz) && !low(x, y, nz))) continue;
			double same = feet(nx, y, nz);
			if (!Double.isNaN(same) && same - at.feet < 1.1) {
				boolean swims = cell(nx, y, nz).water;
				reach(at, nx, y, nz, same, far * (swims ? 1.8 : 1), swims ? By.SWIM : same - at.feet > 0.6 ? By.JUMP : By.WALK, to);
				continue;
			}
			if (!slant && above) {
				double up = feet(nx, y + 1, nz);
				if (!Double.isNaN(up) && up - at.feet < 1.26) {
					reach(at, nx, y + 1, nz, up, up - at.feet > 0.6 ? 1.6 : 1.1, up - at.feet > 0.6 ? By.JUMP : By.WALK, to);
					continue;
				}
			}
			if (!room(nx, y, nz)) {
				if (dig != null && !slant) digs(at, nx, y, nz, to);
				continue;
			}
			boolean floor = false;
			for (int d = 1; d <= drop; d++) {
				double down = feet(nx, y - d, nz);
				if (!Double.isNaN(down)) {
					if (!slant || d == 1) reach(at, nx, y - d, nz, down, far + d * 0.3 + (d > 3 ? d * 0.5 : 0), By.DROP, to);
					floor = true;
					break;
				}
				if (!cell(nx, y - d, nz).open) {
					floor = cell(nx, y - d, nz).top > 0;
					break;
				}
			}
			if (slant || wet) continue;
			if (!floor || !Double.isNaN(feet(x + dx * 2, y, z + dz * 2))) leap(at, dx, dz, above, to);
			if (!floor && at.laid < lay && at.feet == y) reach(at, nx, y, nz, y, 3.2, By.LAY, to);
		}
		Cell here = cell(x, y, z), over = cell(x, y + 1, z);
		if (here.climb || over.climb) {
			if (over.climb && cell(x, y + tall, z).open || here.climb && !Double.isNaN(feet(x, y + 1, z))) reach(at, x, y + 1, z, y + 1, 1.3, By.CLIMB, to);
			if (cell(x, y - 1, z).climb) reach(at, x, y - 1, z, y - 1, 1, By.CLIMB, to);
		} else if (cell(x, y - 1, z).climb) reach(at, x, y - 1, z, y - 1, 1, By.CLIMB, to);
		if (wet) {
			// Nobody jumps out of the water onto something a whole block above it.
			if (over.water) reach(at, x, y + 1, z, y + 1, 1.8, By.SWIM, to);
			if (cell(x, y - 1, z).water) reach(at, x, y - 1, z, y - 1, 1.8, By.SWIM, to);
		} else if (above && at.laid < lay && at.feet == y) reach(at, x, y + 1, z, y + 1, 5, By.PILE, to);
	}

	/** Something flat enough to step over, such as a carpet. */
	private boolean low(int x, int y, int z) {
		return !Double.isNaN(feet(x, y, z));
	}

	private void leap(Node at, int dx, int dz, boolean above, Vec3 to) {
		if (!above) return;
		for (int far = 2; far <= 4; far++) {
			int lx = at.x + dx * far, lz = at.z + dz * far, mx = at.x + dx * (far - 1), mz = at.z + dz * (far - 1);
			if (!room(mx, at.y, mz) || !cell(mx, at.y + tall, mz).open) return;
			for (int up = far <= 3 ? 1 : 0; up >= -2; up--) {
				double feet = feet(lx, at.y + up, lz);
				if (Double.isNaN(feet) || cell(lx, at.y + up, lz).water) continue;
				if (up > 0 && !cell(lx, at.y + tall, lz).open) continue;
				reach(at, lx, at.y + up, lz, feet, far * 1.5 + 2.5, By.LEAP, to);
				return;
			}
		}
	}

	private void digs(Node at, int x, int y, int z, Vec3 to) {
		double hard = 0, time = 0;
		for (int h = 0; h < tall; h++) {
			Cell c = cell(x, y + h, z);
			if (c.open) continue;
			if (c.bad || c.hard < 0 || c.hard > 6 || firm != null && firm.test(new BlockPos(x, y + h, z))) return;
			hard += 1 + c.hard;
			time += dig.applyAsDouble(new BlockPos(x, y + h, z));
		}
		// Nobody digs for ten seconds when there's a way around.
		if (time > 200 && !eager) return;
		Cell floor = cell(x, y - 1, z);
		if (floor.bad || floor.top != 1) return;
		reach(at, x, y, z, y, eager ? 3 + hard * 3 : 6 + time / 4, By.DIG, to);
	}
}
