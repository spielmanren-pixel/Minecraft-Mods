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
			case SNOW_TOWER -> a.tower(List.of(Blocks.SNOW_BLOCK), List.of(Blocks.PACKED_ICE, Blocks.BLUE_ICE), Blocks.STAINED_GLASS.lightBlue(), "quartz_pillar[axis=y]");
			case SAND_TOWER -> a.tower(List.of(Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.PRISMARINE_BRICKS, Blocks.POLISHED_DEEPSLATE, Play.block("waxed_cut_copper"), Blocks.PURPUR_BLOCK), List.of(Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE), Blocks.STAINED_GLASS.orange(), "red_sandstone");
			case COLOR_FLOOR -> a.danceFloor();
			case WHITE_HALL -> a.whiteHall();
			case PLOTS -> a.plots();
			case LOBBY -> a.lobby();
			default -> throw new IllegalArgumentException(map + " doesn't belong to a goal");
		}
	}

	// What's around them, out of reach

	private String pick(String... from) {
		return from[b.random.nextInt(from.length)];
	}

	private void add(int dx, int dy, int dz, String block) {
		if (b.free(dx, dy, dz)) b.put(dx, dy, dz, block);
	}

	/** A rock that hangs in the air: flat on top, and narrower the further down. Its top is at this height. */
	private void rock(int x, int y, int z, double size, String[] top, String[] under) {
		int reach = (int) Math.ceil(size);
		for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
			double d = Math.sqrt(dx * dx + dz * dz) + b.random.nextDouble() * 0.8;
			if (d > size) continue;
			int thick = 1 + (int) Math.round(size * 1.5 * Math.pow(1 - d / (size + 0.8), 0.8));
			for (int i = 0; i < thick; i++) add(x + dx, y - i, z + dz, i == 0 ? pick(top) : pick(under));
			if (thick > size && b.random.nextInt(3) == 0) add(x + dx, y - thick, z + dz, "hanging_roots");
		}
	}

	private void smallTree(int x, int y, int z, String log, String leaves) {
		int high = 3 + b.random.nextInt(2);
		for (int i = 1; i <= high; i++) b.put(x, y + i, z, log);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy <= 2; dy++) {
			double d = Math.sqrt(dx * dx + dz * dz + (dy - 0.8) * (dy - 0.8) * 1.4);
			if (d < 2.3 && (d < 1.7 || b.random.nextInt(3) > 0)) add(x + dx, y + high + dy, z + dz, leaves + "[persistent=true]");
		}
	}

	/** Clouds far below, so looking down is worth it. Whoever sees them from close by is out already. */
	private void clouds(int count, double from, double to) {
		for (int i = 0; i < count; i++) {
			double angle = Math.TAU * (i + b.random.nextDouble() * 0.7) / count, away = from + b.random.nextDouble() * (to - from);
			int x = (int) Math.round(Math.cos(angle) * away), z = (int) Math.round(Math.sin(angle) * away), y = -19 - b.random.nextInt(3), long_ = 3 + b.random.nextInt(4), wide = 2 + b.random.nextInt(2);
			for (int dx = -long_; dx <= long_; dx++) for (int dz = -wide; dz <= wide; dz++) {
				double d = dx * dx / (double) (long_ * long_) + dz * dz / (double) (wide * wide);
				if (d > 1) continue;
				add(x + dx, y, z + dz, d > 0.6 ? "white_stained_glass" : "white_wool");
				if (d < 0.35) add(x + dx, y + 1, z + dz, "white_wool");
			}
		}
	}

	/** A hot-air balloon, tied to nothing. */
	private void balloon(int x, int y, int z, String color, String stripe) {
		for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -4; dy <= 3; dy++) {
			double width = dy < 0 ? 3.3 + dy * 0.55 : Math.sqrt(Math.max(0, 11 - dy * dy)), d = Math.sqrt(dx * dx + dz * dz);
			if (d <= width && (d > width - 1.3 || dy == 3)) add(x + dx, y + dy, z + dz, (dx == 0 || dz == 0) && dy != 0 ? stripe : color);
		}
		for (int side = -1; side <= 1; side += 2) {
			add(x + side, y - 5, z, "iron_chain[axis=y]");
			add(x, y - 5, z + side, "iron_chain[axis=y]");
		}
		add(x, y - 5, z, "lantern[hanging=true]");
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			add(x + dx, y - 7, z + dz, "spruce_planks");
			if (dx != 0 || dz != 0) add(x + dx, y - 6, z + dz, dx == 0 || dz == 0 ? "spruce_trapdoor[half=top]" : "spruce_fence");
		}
	}

	/** Lights on a string that hangs a little in the middle. */
	private void garland(int x0, int y0, int z0, int x1, int y1, int z1, double sag, String... lights) {
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			int x = (int) Math.round(x0 + (x1 - x0) * t), z = (int) Math.round(z0 + (z1 - z0) * t), y = (int) Math.round(y0 + (y1 - y0) * t - sag * 4 * t * (1 - t));
			if (i % 2 == 0) add(x, y, z, lights[i / 2 % lights.length]);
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
		// Something grows wherever nobody has to stand.
		b.disc(radius - 2, (dx, dz, d) -> {
			if (d < 6 || b.random.nextInt(7) != 0 || !b.free(dx, 0, dz)) return;
			for (int i = 0; i < 3; i++) if (Math.hypot(dx - Night.pads(i)[0], dz - Night.pads(i)[1]) < 4.6) return;
			if (Math.abs(dx) < 6 && dz < -7 || Math.abs(Math.sin(Math.atan2(dz, dx) * 4)) < 1.1 / d) return;
			b.put(dx, 0, dz, pick("short_grass", "short_grass", "short_grass", "poppy", "dandelion", "azure_bluet", "pink_tulip", "oxeye_daisy", "cornflower", "pink_petals[flower_amount=3]", "wildflowers[flower_amount=3]"));
		});
		// Balloons drift by, and smaller islands hang around it.
		String[][] colors = {{"red_wool", "white_wool"}, {"yellow_wool", "orange_wool"}, {"light_blue_wool", "white_wool"}, {"lime_wool", "yellow_wool"}, {"magenta_wool", "pink_wool"}};
		for (int i = 0; i < 5; i++) {
			double angle = Math.TAU * (i + 0.3) / 5;
			balloon((int) Math.round(Math.cos(angle) * (radius + 8)), 8 + i * 5 % 9, (int) Math.round(Math.sin(angle) * (radius + 8)), colors[i][0], colors[i][1]);
		}
		for (int i = 0; i < 6; i++) {
			double angle = Math.TAU * (i + 0.8) / 6;
			int x = (int) Math.round(Math.cos(angle) * (radius + 9)), z = (int) Math.round(Math.sin(angle) * (radius + 9)), y = -7 - i * 3 % 5;
			rock(x, y, z, 2.6 + b.random.nextDouble() * 1.4, new String[] {"grass_block"}, new String[] {"dirt", "stone", "stone", "mossy_cobblestone"});
			if (i % 2 == 0) smallTree(x, y, z, "cherry_log", "cherry_leaves");
			else add(x, y + 1, z, "azalea");
		}
		clouds(12, 4, radius + 10);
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
			// A star of quartz in a ring of dark stone, so the middle is easy to find at a glance.
			boolean seam = Math.abs(d - main * 0.72) < 0.6 || d > main - 1.2, star = d < main * (0.3 + 0.32 * Math.pow(Math.abs(Math.cos(Math.atan2(dz, dx) * 4)), 3));
			if (d > main - 1.2 && Math.abs(Math.sin(Math.atan2(dz, dx) * 6)) < 0.14) b.put(dx, -1, dz, "gilded_blackstone");
			else b.set(dx, -1, dz, d < 1.5 ? Blocks.SEA_LANTERN : seam ? Blocks.POLISHED_BLACKSTONE_BRICKS : star ? Blocks.SMOOTH_QUARTZ : (dx + dz & 1) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE);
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
		// Lanterns on chains under the edge, and what's left of a temple floating far below.
		for (int i = 0; i < 12; i++) {
			int x = (int) Math.round(Math.cos(Math.TAU * i / 12) * (main - 1.5)), z = (int) Math.round(Math.sin(Math.TAU * i / 12) * (main - 1.5)), low = -2;
			while (!b.free(x, low, z)) low--;
			int links = 1 + i % 3;
			for (int j = 0; j < links; j++) add(x, low - j, z, "iron_chain[axis=y]");
			add(x, low - links, z, "soul_lantern[hanging=true]");
		}
		for (int i = 0; i < 9; i++) {
			double angle = Math.TAU * (i + b.random.nextDouble() * 0.4) / 9, away = main + 6 + b.random.nextInt(Math.max(1, radius + 7 - main));
			int x = (int) Math.round(Math.cos(angle) * away), z = (int) Math.round(Math.sin(angle) * away), y = -17 - b.random.nextInt(2);
			rock(x, y, z, 2.5 + b.random.nextDouble() * 1.8, new String[] {"polished_andesite", "grass_block", "moss_block", "stone_bricks"}, new String[] {"stone", "deepslate", "cobbled_deepslate"});
			if (i % 3 == 0) smallTree(x, y, z, "pale_oak_log", "pale_oak_leaves");
			else for (int up = 1; up <= 1 + b.random.nextInt(3); up++) add(x, y + up, z, "quartz_pillar[axis=y]");
		}
		clouds(14, 3, radius + 9);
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
		// Four gates look on, each on a rock of its own, too far and too high to land on.
		for (int i = 0; i < 4; i++) {
			int sx = i < 2 ? 1 : -1, sz = i % 2 == 0 ? 1 : -1, x = sx * (int) Math.round((radius + 11) * 0.7071), z = sz * (int) Math.round((radius + 11) * 0.7071), y = 3;
			rock(x, y, z, 3.8, new String[] {"grass_block", "moss_block", "grass_block"}, new String[] {"stone", "andesite", "mossy_cobblestone"});
			// It faces the middle along the diagonal, so the posts stand on the other one.
			for (int side = -2; side <= 2; side += 4) for (int up = 1; up <= 5; up++) b.put(x + side * sx / 2 * 1, y + up, z - side * sz / 2 * 1, up == 1 ? "blackstone" : "red_concrete");
			for (int s = -2; s <= 2; s++) {
				b.put(x + s * sx, y + 6, z - s * sz, "red_concrete");
				b.put(x + s * sx, y + 7, z - s * sz, "blackstone_slab");
				if (Math.abs(s) < 2) b.put(x + s * sx, y + 4, z - s * sz, "red_concrete");
				if (s != 2) {
					add(x + s * sx + sx, y + 6, z - s * sz, "red_concrete");
					add(x + s * sx + sx, y + 7, z - s * sz, "blackstone_slab");
				}
			}
			add(x, y + 5, z, "lantern[hanging=true]");
			smallTree(x + sx * 2, y, z + sz * 2, "cherry_log", "cherry_leaves");
			for (int j = 0; j < 8; j++) add(x + b.random.nextInt(7) - 3, y + 1, z + b.random.nextInt(7) - 3, "pink_petals[flower_amount=" + (1 + b.random.nextInt(4)) + "]");
		}
		clouds(10, 2, radius + 9);
		for (int i = 0; i < 4; i++) light((int) Math.round(Math.cos(Math.TAU * i / 4) * radius * 0.6), 4, (int) Math.round(Math.sin(Math.TAU * i / 4) * radius * 0.6));
	}

	/** Floors above each other in a round tower. Below the last one there's nothing. */
	private void tower(List<Block> kinds, List<Block> walls, Block glass, String pillar) {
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
				// Pillars all the way up, with a lamp on every floor.
				if (Math.abs(Math.sin(Math.atan2(dz, dx) * 4)) < 1.6 / radius) b.put(dx, y, dz, Math.floorMod(y + 1, Floors.GAP) == 3 ? "sea_lantern" : pillar);
				else b.set(dx, y, dz, window ? glass : walls.get(y == low || Math.floorMod(y + 1, Floors.GAP) == 0 ? walls.size() - 1 : 0));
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
		String[] lights = {"pink_stained_glass", "sea_lantern", "light_blue_stained_glass", "sea_lantern", "lime_stained_glass", "sea_lantern", "yellow_stained_glass", "sea_lantern"};
		int far = half + 4, near = -half - 5;
		garland(near + 2, 9, near, far - 2, 9, near, 1.6, lights);
		garland(near + 2, 9, far, far - 2, 9, far, 1.6, lights);
		garland(near, 9, near + 2, near, 9, far - 2, 1.6, lights);
		garland(far, 9, near + 2, far, 9, far - 2, 1.6, lights);
		// The mirror ball, high enough that nobody jumps into it.
		for (int dx = -3; dx <= 3; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++) {
			double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (d <= 3.3 && d > 2.2) b.put(dx, 15 + dy, dz, Math.floorMod(dx + dy + dz, 3) == 0 ? "sea_lantern" : Math.floorMod(dx - dy + dz, 2) == 0 ? "iron_block" : "light_gray_stained_glass");
		}
		for (int y = 19; y < 25; y++) b.put(0, y, 0, "iron_chain[axis=y]");
		// Speakers on every side, and the booth where the music comes from.
		for (int side = 0; side < 4; side++) {
			int ax = side == 0 ? 1 : side == 1 ? -1 : 0, az = side == 2 ? 1 : side == 3 ? -1 : 0, out = half + 6;
			for (int stack = -1; stack <= 1; stack += 2) for (int w = -1; w <= 1; w++) for (int y = -2; y < 6; y++) for (int deep = 0; deep < 2; deep++) {
				int along = stack * 5 + w;
				b.put(ax * (out + deep) + (ax == 0 ? along : 0), y, az * (out + deep) + (az == 0 ? along : 0), deep == 0 && w == 0 && (y == 0 || y == 3) ? "note_block" : deep == 0 && w == 0 && y >= 0 && y != 5 ? "gray_concrete" : "black_concrete");
			}
			// Nobody gets to sit out the game up there.
			for (int along = -7; along <= 7; along++) for (int y = -1; y < 10; y++) b.put(ax * (out - 1) + (ax == 0 ? along : 0), y, az * (out - 1) + (az == 0 ? along : 0), "barrier");
			if (side != 2) continue;
			for (int w = -3; w <= 3; w++) for (int deep = 0; deep < 4; deep++) {
				b.put(w, 1, az * (out + deep), "black_concrete");
				if (deep == 0) b.put(w, 2, az * out, Math.abs(w) == 1 ? "jukebox" : w == 0 ? "note_block" : "purple_concrete");
				if (deep == 3) for (int y = 2; y < 7; y++) b.put(w, y, az * (out + 3), (w + y & 1) == 0 ? "magenta_concrete" : (w + y) % 4 == 1 ? "sea_lantern" : "blue_concrete");
			}
		}
		clouds(10, 2, half + 9);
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
		// Whoever painted here before left their things around: tins as big as a house, and brushes.
		String[] paints = {"red", "yellow", "lime", "light_blue", "blue", "magenta", "orange", "pink"};
		for (int i = 0; i < 8; i++) {
			double angle = Math.TAU * (i + 0.5) / 8;
			int x = (int) Math.round(Math.cos(angle) * (radius + 8)), z = (int) Math.round(Math.sin(angle) * (radius + 8));
			String color = paints[i];
			if (i % 2 == 0) {
				for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
					double d = Math.sqrt(dx * dx + dz * dz);
					if (d > 4.2) continue;
					for (int y = -3; y < 8; y++) if (d > 3.1 || y == -3) add(x + dx, y, z + dz, y == 7 || y == -3 ? "iron_block" : y > 1 && y < 5 ? color + "_concrete" : "light_gray_concrete");
					if (d <= 3.1) add(x + dx, 6, z + dz, color + "_concrete");
					// It ran over on the side everyone sees.
					if (d > 3.1 && dx * x + dz * z < -2.6 * Math.hypot(x, z)) for (int y = 7; y > 1 - (dx + dz & 1) * 3; y--) b.put(x + dx, y, z + dz, color + "_concrete");
				}
			} else {
				for (int y = -3; y < 9; y++) for (int s = -1; s <= 1; s++) {
					boolean along = Math.abs(x) > Math.abs(z);
					String part = y < 3 ? Math.abs(s) == 1 ? null : "stripped_spruce_log[axis=y]" : y < 5 ? "iron_block" : y == 8 && s != 0 ? null : y > 6 ? color + "_wool" : "white_wool";
					if (part != null) add(x + (along ? 0 : s), y, z + (along ? s : 0), part);
				}
			}
		}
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
		int[] widest = new int[2];
		for (int i = 0; i < b.players; i++) {
			BlockPos middle = Build.plot(b.center, i, b.players);
			starts.add(middle);
			int edge = Build.HALF + 1;
			for (int dx = -edge; dx <= edge; dx++) for (int dz = -edge; dz <= edge; dz++) {
				boolean rim = Math.abs(dx) == edge || Math.abs(dz) == edge;
				if (rim && (dx + dz & 3) == 0) b.set(middle.offset(dx, -1, dz), Blocks.CHISELED_STONE_BRICKS);
				else b.set(middle.offset(dx, -1, dz), rim ? Blocks.STONE_BRICKS : Blocks.GRASS_BLOCK);
				int thick = 1 + (int) Math.round((edge - Math.max(Math.abs(dx), Math.abs(dz))) * 0.6);
				for (int y = 0; y < thick; y++) b.set(middle.offset(dx, -2 - y, dz), y < 2 ? Blocks.DIRT : Blocks.STONE);
			}
			// A lantern on a chain, where the rock ends.
			int px = middle.getX() - b.center.getX(), pz = middle.getZ() - b.center.getZ(), low = -2;
			while (!b.free(px, low, pz)) low--;
			add(px, low, pz, "iron_chain[axis=y]");
			add(px, low - 1, pz, "lantern[hanging=true]");
			widest[0] = Math.max(widest[0], Math.abs(px) + edge);
			widest[1] = Math.max(widest[1], Math.abs(pz) + edge);
			for (int x : new int[] {-edge, edge}) for (int z : new int[] {-edge, edge}) {
				b.set(middle.offset(x, 0, z), Blocks.STONE_BRICK_WALL);
				b.set(middle.offset(x, 1, z), Blocks.LANTERN);
			}
		}
		crane(widest[0] + 6, widest[1] + 4, -1);
		crane(-widest[0] - 6, -widest[1] - 4, 1);
		balloon(widest[0] + 5, 9, -widest[1] - 5, "orange_wool", "white_wool");
		balloon(-widest[0] - 5, 13, widest[1] + 5, "light_blue_wool", "yellow_wool");
		clouds(12, 3, Math.max(widest[0], widest[1]) + 8);
		b.ownStarts = starts;
	}

	/** A tower crane on a rock of its own, with a crate on its hook. The arm goes over the building site. */
	private void crane(int x, int z, int towards) {
		rock(x, -3, z, 3.4, new String[] {"gravel", "coarse_dirt", "grass_block"}, new String[] {"stone", "dirt", "cobblestone"});
		int top = 19;
		for (int y = -2; y < top; y++) b.put(x, y, z, y % 4 == 2 ? "black_concrete" : "yellow_concrete");
		for (int i = -4; i <= 13; i++) {
			b.put(x + i * towards, top, z, i % 3 == 0 ? "black_concrete" : "yellow_concrete");
			if (i > 0 && i < 13 && i % 2 == 0) add(x + i * towards, top + 1, z, "yellow_stained_glass");
		}
		for (int dx = -1; dx <= 0; dx++) for (int y = top - 2; y < top; y++) b.put(x - (3 + dx) * towards, y, z, "gray_concrete");
		b.put(x, top + 1, z, "yellow_concrete");
		b.put(x, top + 2, z, "red_stained_glass");
		for (int y = top - 1; y > top - 5; y--) b.put(x + 11 * towards, y, z, "iron_chain[axis=y]");
		b.put(x + 11 * towards, top - 5, z, "barrel[facing=up]");
	}
}
