package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The places that belong to a goal: a stage to be knocked off, towers of floors, a dance floor and so on. */
final class Arenas {
	private final MapBuilder b;
	private final int radius;
	private final int floors;

	private Arenas(MapBuilder b, int floors) {
		this.b = b;
		this.radius = b.radius;
		this.floors = floors;
	}

	static void build(MapBuilder b, ArenaMap map, int floors) {
		Arenas a = new Arenas(b, floors);
		switch (map) {
			case STAGE -> a.stage();
			case RING -> a.ring();
			case SNOW_TOWER -> a.tower(List.of(Blocks.SNOW_BLOCK), List.of(Blocks.PACKED_ICE, Blocks.BLUE_ICE), Blocks.STAINED_GLASS.lightBlue());
			case SAND_TOWER -> a.tower(List.of(Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.PRISMARINE_BRICKS, Blocks.POLISHED_DEEPSLATE, Play.block("waxed_cut_copper"), Blocks.PURPUR_BLOCK), List.of(Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE), Blocks.STAINED_GLASS.orange());
			case COLOR_FLOOR -> a.danceFloor();
			case WHITE_HALL -> a.whiteHall();
			case PLOTS -> a.plots();
			case LOBBY -> a.lobby();
			default -> throw new IllegalArgumentException(map + " doesn't belong to a goal");
		}
	}

	/** A light nobody can see or bump into. */
	private void light(int dx, int dy, int dz) {
		if (!b.planned(b.center.offset(dx, dy, dz))) b.set(dx, dy, dz, Blocks.LIGHT);
	}

	/** The island between games: three circles to choose from, a podium, and stairs around a tower with a bell on top. */
	private void lobby() {
		Block path = Blocks.SMOOTH_QUARTZ, gold = Blocks.GOLD_BLOCK;
		b.disc(radius, (dx, dz, d) -> {
			boolean edge = d > radius - 1.3;
			double angle = Math.atan2(dz, dx);
			boolean ray = d > 4.5 && Math.abs(Math.sin(angle * 4)) < 1.1 / d;
			b.set(dx, -1, dz, edge ? path : d < 4.2 ? (dx + dz & 1) == 0 ? path : Blocks.POLISHED_ANDESITE : ray ? path : Blocks.GRASS_BLOCK);
			int thick = 1 + (int) Math.round(8 * Math.pow(1 - d / (radius + 1.0), 0.8));
			for (int y = 0; y < thick; y++) b.set(dx, -2 - y, dz, y < 2 ? Blocks.DIRT : (dx * 7 + dz * 13 + y * 5 & 7) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE);
		});
		// Something soft to lean on, with gaps to be pushed through.
		int posts = 24;
		for (int i = 0; i < posts; i++) {
			BlockPos at = b.around(Math.TAU * i / posts, radius - 0.6);
			b.set(at, Blocks.STONE_BRICK_WALL);
			if (i % 3 == 0) b.set(at.above(), Blocks.LANTERN);
		}
		// The three games.
		List<Block> rims = List.of(Play.block("red_concrete"), Play.block("lime_concrete"), Play.block("light_blue_concrete"));
		for (int i = 0; i < 3; i++) {
			int[] pad = Night.pads(i);
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d <= 3.2) b.set(pad[0] + dx, -1, pad[1] + dz, d < 0.5 ? Blocks.SEA_LANTERN : d > 2.2 ? rims.get(i) : path);
			}
		}
		// The podium, gold in the middle.
		List<Block> metals = List.of(gold, Blocks.IRON_BLOCK, Play.block("waxed_copper_block"));
		for (int i = 0; i < 3; i++) {
			int[] step = Night.STEPS[i];
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < step[2]; y++) b.set(step[0] + dx, y, step[1] + dz, y == step[2] - 1 && dx == 0 && dz == 0 ? metals.get(i) : y == step[2] - 1 ? path : Blocks.POLISHED_ANDESITE);
		}
		// A thin tower with stairs around it. First to the bell gets a star.
		int top = Night.BELL[1];
		for (int y = 0; y < top; y++) b.set(0, y, 0, y == top - 1 ? gold : y % 4 == 3 ? Blocks.SEA_LANTERN : Blocks.POLISHED_BLACKSTONE_BRICKS);
		for (int i = 0; i < top - 1; i++) {
			double angle = Math.TAU * i * 0.17;
			int dx = (int) Math.round(Math.cos(angle) * 2.6), dz = (int) Math.round(Math.sin(angle) * 2.6);
			b.set(dx, i, dz, i % 2 == 0 ? Play.block("cherry_planks") : path);
		}
		// Two cherry trees to sit under.
		b.tree(b.center.offset(-11, 0, -6), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5, 3);
		b.tree(b.center.offset(11, 0, -6), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5, 3);
		List<BlockPos> starts = new ArrayList<>();
		for (int i = 0; i < b.players; i++) {
			double angle = Math.PI * (0.15 + 0.7 * i / Math.max(1, b.players - 1));
			starts.add(b.center.offset((int) Math.round(Math.cos(angle) * 6), 0, (int) Math.round(Math.sin(angle) * 5)));
		}
		b.ownStarts = starts;
	}

	/** One wide platform in the sky, and smaller ones above it to jump to. */
	private void stage() {
		int main = Math.max(9, (int) (radius * 0.62));
		b.disc(main, (dx, dz, d) -> {
			boolean seam = Math.abs(d - main * 0.5) < 0.6 || d > main - 1.2;
			b.set(dx, -1, dz, d < 1.5 ? Blocks.SEA_LANTERN : seam ? Blocks.POLISHED_BLACKSTONE_BRICKS : (dx + dz & 1) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE);
			// It gets thinner towards the edge, like a rock that broke off somewhere.
			int thick = (int) Math.round(6 * (1 - d / (main + 1.0)));
			for (int y = 0; y < thick; y++) b.set(dx, -2 - y, dz, y == 0 ? Blocks.STONE : Blocks.DEEPSLATE);
		});
		int small = 4;
		for (int i = 0; i < small; i++) {
			double angle = Math.TAU * (i + 0.5) / small;
			BlockPos at = b.around(angle, main * 0.62);
			slab(at.above(5), 3, Blocks.PURPUR_BLOCK, Blocks.SEA_LANTERN);
			BlockPos side = b.around(Math.TAU * i / small, main + 5);
			slab(side.above(2), 2, Blocks.PRISMARINE_BRICKS, null);
		}
		slab(b.center.above(10), 3, Blocks.GOLD_BLOCK, null);
		for (int i = 0; i < 6; i++) {
			BlockPos at = b.around(Math.TAU * i / 6, main * 0.7);
			light(at.getX() - b.center.getX(), 3, at.getZ() - b.center.getZ());
		}
	}

	/** A round platform one block thick, the top at this height. */
	private void slab(BlockPos top, int size, Block block, Block under) {
		for (BlockPos pos : BlockPos.betweenClosed(-size, 0, -size, size, 0, size)) if (pos.getX() * pos.getX() + pos.getZ() * pos.getZ() <= size * size + 1) b.set(top.offset(pos).below(), block);
		if (under != null) b.set(top.below(2), under);
	}

	/** Rings of color, so everyone sees how much of it is left. */
	private void ring() {
		Block[] bands = {Blocks.SMOOTH_QUARTZ, Play.block("orange_concrete"), Blocks.SMOOTH_QUARTZ, Play.block("light_blue_concrete")};
		b.disc(radius, (dx, dz, d) -> {
			b.set(dx, -1, dz, d < 1.5 ? Blocks.GOLD_BLOCK : bands[(int) (d / 2) % bands.length]);
			if (d < radius - 1) b.set(dx, -2, dz, Blocks.SMOOTH_STONE);
			if (d < radius - 3) b.set(dx, -3, dz, Blocks.STONE);
			if (d < 2) b.set(dx, -3, dz, Blocks.SEA_LANTERN);
		});
		for (int i = 0; i < 4; i++) light((int) Math.round(Math.cos(Math.TAU * i / 4) * radius * 0.6), 4, (int) Math.round(Math.sin(Math.TAU * i / 4) * radius * 0.6));
	}

	/** Floors above each other in a round tower. Below the last one there's nothing. */
	private void tower(List<Block> kinds, List<Block> walls, Block glass) {
		int low = -(floors - 1) * Floors.GAP - 5;
		for (int f = 0; f < floors; f++) {
			int y = -1 - f * Floors.GAP;
			Block floor = kinds.get(f % kinds.size());
			b.disc(radius, (dx, dz, d) -> b.set(dx, y, dz, floor));
			for (int i = 0; i < 8; i++) light((int) Math.round(Math.cos(Math.TAU * i / 8) * radius * 0.7), y + 5, (int) Math.round(Math.sin(Math.TAU * i / 8) * radius * 0.7));
			light(0, y + 5, 0);
		}
		b.ring(radius, radius + 1.5, (dx, dz, d) -> {
			for (int y = low; y < 4; y++) {
				boolean window = Math.floorMod(y + 1, Floors.GAP) >= 2 && Math.floorMod(y + 1, Floors.GAP) <= 4 && Math.floorMod((int) Math.round(Math.atan2(dz, dx) * radius / 4), 2) == 0;
				b.set(dx, y, dz, window ? glass : walls.get(y == low || Math.floorMod(y + 1, Floors.GAP) == 0 ? walls.size() - 1 : 0));
			}
		});
		b.ring(radius + 1.5, radius + 3, (dx, dz, d) -> {
			for (int y = 0; y < 24; y++) b.set(dx, y, dz, Blocks.BARRIER);
		});
		// Watching from the rim of the tower.
		b.ring(radius, radius + 1.5, (dx, dz, d) -> {
			for (int y = 4; y < 24; y++) b.set(dx, y, dz, Blocks.BARRIER);
		});
	}

	/** Colors come later. This is what stands around them. */
	private void danceFloor() {
		int half = Floors.Colors.TILE * Floors.Colors.ACROSS / 2;
		for (int dx = -half; dx < half; dx++) for (int dz = -half; dz < half; dz++) b.set(dx, -1, dz, Play.block("white_concrete"));
		Block[] glass = {Blocks.STAINED_GLASS.magenta(), Blocks.STAINED_GLASS.lightBlue(), Blocks.STAINED_GLASS.lime(), Blocks.STAINED_GLASS.yellow()};
		int i = 0;
		for (int x : new int[] {-half - 5, half + 4}) for (int z : new int[] {-half - 5, half + 4}) {
			Block color = glass[i++];
			for (int y = -6; y < 9; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.set(x + dx, y, z + dz, dx == 0 && dz == 0 ? Blocks.SEA_LANTERN : Math.abs(dx) + Math.abs(dz) == 2 ? Play.block("black_concrete") : color);
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.set(x + dx, 9, z + dz, Play.block("black_concrete"));
		}
		for (int x = -half + 4; x < half; x += 8) for (int z = -half + 4; z < half; z += 8) light(x, 5, z);
	}

	/** White floors, ramps and blocks, the same from every side, so nobody starts with a better spot. */
	private void whiteHall() {
		Block white = Play.block("white_concrete");
		b.disc(radius, (dx, dz, d) -> {
			b.set(dx, -1, dz, white);
			b.set(dx, -2, dz, Blocks.SMOOTH_QUARTZ);
		});
		// A square hill in the middle with steps on all sides.
		for (int size = 5; size >= 3; size--) for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) b.set(dx, 5 - size, dz, white);
		int around = Math.max(6, radius / 4);
		for (int i = 0; i < around; i++) {
			double angle = Math.TAU * (i + 0.5) / around;
			BlockPos at = b.around(angle, radius * 0.5);
			for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, 1, 1, 1)) b.set(at.offset(pos), white);
			step(at, white);
			BlockPos out = b.around(Math.TAU * i / around, radius * 0.86);
			for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, 1, 0, 1)) if (b.isClear(out, 4)) b.set(out.offset(pos), white);
		}
		b.ring(radius, radius + 1.5, (dx, dz, d) -> {
			for (int y = -2; y < 5; y++) b.set(dx, y, dz, y == 4 ? Play.block("gray_concrete") : Blocks.SMOOTH_QUARTZ);
		});
		b.fence(5);
		for (int dx = -radius; dx <= radius; dx += 9) for (int dz = -radius; dz <= radius; dz += 9) if (dx * dx + dz * dz < radius * radius) light(dx, 7, dz);
	}

	/** One low block next to a higher one, on the side of the middle. */
	private void step(BlockPos at, Block block) {
		int dx = Integer.signum(b.center.getX() - at.getX()), dz = Integer.signum(b.center.getZ() - at.getZ());
		boolean alongX = Math.abs(b.center.getX() - at.getX()) > Math.abs(b.center.getZ() - at.getZ());
		for (int s = -1; s <= 1; s++) b.set(alongX ? at.offset(dx * 2, 0, s) : at.offset(s, 0, dz * 2), block);
	}

	/** An island for everyone, all in one square. */
	private void plots() {
		List<BlockPos> starts = new ArrayList<>();
		for (int i = 0; i < b.players; i++) {
			BlockPos middle = Build.plot(b.center, i, b.players);
			starts.add(middle);
			int edge = Build.HALF + 1;
			for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) {
				boolean rim = Math.abs(dx) == edge || Math.abs(dz) == edge;
				b.set(middle.offset(dx, -1, dz), rim ? Blocks.STONE_BRICKS : Blocks.GRASS_BLOCK);
				int thick = 1 + (int) Math.round((edge - Math.max(Math.abs(dx), Math.abs(dz))) * 0.6);
				for (int y = 0; y < thick; y++) b.set(middle.offset(dx, -2 - y, dz), y < 2 ? Blocks.DIRT : Blocks.STONE);
			}
			for (int x : new int[] {-edge, edge}) for (int z : new int[] {-edge, edge}) {
				b.set(middle.offset(x, 0, z), Blocks.STONE_BRICK_WALL);
				b.set(middle.offset(x, 1, z), Blocks.LANTERN);
			}
		}
		b.ownStarts = starts;
	}
}
