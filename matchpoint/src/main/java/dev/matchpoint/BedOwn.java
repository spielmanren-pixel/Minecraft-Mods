package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Bed Wars on a map somebody built. A bed in the color of a team is all it takes. A few blocks say where the rest goes,
 * and whatever isn't marked gets a place near the bed.
 */
final class BedOwn {
	/** What stands for something that isn't a block in the game. */
	static final Block GENERATOR = Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, SHOP = Blocks.LECTERN, UPGRADES = Blocks.ENCHANTING_TABLE, DIAMONDS = Blocks.DIAMOND_BLOCK, EMERALDS = Blocks.EMERALD_BLOCK;
	/** Other colors that somebody could take for the one of a team. */
	private static final Map<String, String> ALSO = Map.of("green", "lime", "cyan", "light_blue", "light_gray", "gray", "magenta", "purple");
	/** What belongs to a team isn't further from its bed than this. */
	private static final double REACH = 32;

	record Bed(int color, String block, int[] foot, int[] head) {
	}

	/** One team, and where everything of it is, counted from the middle of the map. */
	static final class Team {
		final Bed bed;
		final Map<BedPlan.Spot, int[]> spots = new EnumMap<>(BedPlan.Spot.class);
		final List<int[]> starts = new ArrayList<>();

		Team(Bed bed) {
			this.bed = bed;
			spots.put(BedPlan.Spot.FOOT, bed.foot);
			spots.put(BedPlan.Spot.HEAD, bed.head);
		}

		int[] home() {
			int[] start = spots.get(BedPlan.Spot.SPAWN);
			return new int[] {(start[0] + bed.head[0]) / 2, start[1], (start[2] + bed.head[2]) / 2};
		}
	}

	final OwnMaps.Own map;
	final List<Team> teams = new ArrayList<>();
	final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();
	/** Everything someone could stand on or bump into. */
	private final LongOpenHashSet solid = new LongOpenHashSet(), wet = new LongOpenHashSet();
	/** Every bed there is, and the ones that are played with. */
	private final List<Bed> all;

	/** How many teams have a bed on this map. */
	static int beds(OwnMaps.Own m) {
		if (m.beds < 0) m.beds = find(m).size();
		return m.beds;
	}

	private static List<Bed> find(OwnMaps.Own m) {
		Map<Integer, Bed> found = new HashMap<>();
		for (int i = 0; i < m.keys.length; i++) {
			if (!(m.blocks[i].getBlock() instanceof BedBlock) || m.blocks[i].getValue(BedBlock.PART) != BedPart.HEAD) continue;
			String color = BuiltInRegistries.BLOCK.getKey(m.blocks[i].getBlock()).getPath().replace("_bed", "");
			int team = List.of(BedMaps.COLORS).indexOf(ALSO.getOrDefault(color, color));
			if (team < 0) continue;
			Direction way = m.blocks[i].getValue(BedBlock.FACING);
			int[] head = at(m.keys[i]);
			found.putIfAbsent(team, new Bed(team, color, new int[] {head[0] - way.getStepX(), head[1], head[2] - way.getStepZ()}, head));
		}
		return found.values().stream().sorted(Comparator.comparingInt(Bed::color)).toList();
	}

	/** @param wanted how many teams there should be. With fewer beds there are fewer teams. */
	BedOwn(OwnMaps.Own map, int wanted) {
		this.map = map;
		all = find(map);
		Map<Block, List<int[]>> marks = new HashMap<>();
		for (int i = 0; i < map.keys.length; i++) {
			Block block = map.blocks[i].getBlock();
			if (block == GENERATOR || block == SHOP || block == UPGRADES || block == DIAMONDS || block == EMERALDS || block == Blocks.CHEST || block == Blocks.ENDER_CHEST) marks.computeIfAbsent(block, b -> new ArrayList<>()).add(at(map.keys[i]));
			if (block == GENERATOR || block == SHOP || block == UPGRADES) continue;
			if (OwnMaps.blocks(map.blocks[i])) solid.add(map.keys[i]);
			else if (!map.blocks[i].getFluidState().isEmpty()) wet.add(map.keys[i]);
		}
		for (Bed bed : far(Math.clamp(wanted, 2, all.size()))) teams.add(new Team(bed));
		for (Team t : teams) furnish(t, marks);
		for (int[] at : groups(marks.getOrDefault(DIAMONDS, List.of()))) diamonds.add(at);
		for (int[] at : groups(marks.getOrDefault(EMERALDS, List.of()))) emeralds.add(at);
		if (emeralds.isEmpty()) {
			int[] middle = near(0, 0, 0, 16, List.of(), 0);
			if (middle != null) emeralds.add(middle);
		}
	}

	/** Everything that says something on a map for Bed Wars, with a name that says what. */
	static List<net.minecraft.world.item.ItemStack> marks() {
		List<net.minecraft.world.item.ItemStack> all = new ArrayList<>();
		for (int i = 0; i < 4; i++) all.add(new net.minecraft.world.item.ItemStack(Play.block(BedMaps.COLORS[i] + "_bed")));
		Map<Block, String> names = new java.util.LinkedHashMap<>();
		names.put(OwnMaps.START, "Start");
		names.put(GENERATOR, "Generator");
		names.put(SHOP, "Item shop");
		names.put(UPGRADES, "Team upgrades");
		names.put(DIAMONDS, "Diamonds");
		names.put(EMERALDS, "Emeralds");
		names.forEach((block, name) -> {
			net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(block);
			stack.set(net.minecraft.core.component.DataComponents.ITEM_NAME, net.minecraft.network.chat.Component.literal(name));
			all.add(stack);
		});
		return all;
	}

	private static int[] at(long key) {
		return new int[] {Sketch.x(key), Sketch.y(key), Sketch.z(key)};
	}

	private static long key(int[] at) {
		return Sketch.key(at[0], at[1], at[2]);
	}

	private static double apart(int[] a, int[] b) {
		return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
	}

	/** The beds that are as far from each other as they can be. */
	private List<Bed> far(int n) {
		List<Bed> chosen = new ArrayList<>(List.of(all.getFirst()));
		while (chosen.size() < n) chosen.add(all.stream().filter(b -> !chosen.contains(b)).max(Comparator.comparingDouble(b -> chosen.stream().mapToDouble(c -> apart(b.head, c.head)).min().orElse(0))).orElseThrow());
		chosen.sort(Comparator.comparingInt(Bed::color));
		return chosen;
	}

	private Bed nearest(int[] at) {
		return all.stream().min(Comparator.comparingDouble(b -> apart(b.head, at))).orElseThrow();
	}

	/** The marks that belong to a bed, the nearest one first. */
	private List<int[]> mine(Bed bed, List<int[]> marks) {
		return marks.stream().filter(m -> apart(m, bed.head) <= REACH && nearest(m) == bed).sorted(Comparator.comparingDouble(m -> apart(m, bed.head))).toList();
	}

	private void furnish(Team t, Map<Block, List<int[]>> marks) {
		int[] bed = t.bed.head;
		// Away from the middle is where the generator goes, with the shops on both sides of the way there.
		double far = Math.hypot(bed[0], bed[2]), ox = far < 1 ? 0 : bed[0] / far, oz = far < 1 ? -1 : bed[2] / far;
		List<int[]> taken = new ArrayList<>(List.of(t.bed.foot, bed)), plates = mine(t.bed, List.of(map.starts));
		int[] start = plates.isEmpty() ? near(bed[0] + ox * 7, bed[1], bed[2] + oz * 7, 9, taken, 2) : plates.getFirst();
		if (start == null) start = new int[] {bed[0], bed[1] + 1, bed[2]};
		t.spots.put(BedPlan.Spot.SPAWN, start);
		t.starts.addAll(plates.isEmpty() ? List.of(start) : plates);
		taken.add(start);
		for (int i = 0; t.starts.size() < 5 && i < 5; i++) {
			int[] beside = near(start[0], start[1], start[2], 3, t.starts, 1);
			if (beside == null) break;
			t.starts.add(beside);
		}
		place(t, BedPlan.Spot.FORGE, marks.get(GENERATOR), start[0] + ox * 6, start[1], start[2] + oz * 6, taken, 3);
		place(t, BedPlan.Spot.SHOP, marks.get(SHOP), start[0] - oz * 6, start[1], start[2] + ox * 6, taken, 3);
		place(t, BedPlan.Spot.UPGRADES, marks.get(UPGRADES), start[0] + oz * 6, start[1], start[2] - ox * 6, taken, 3);
		place(t, BedPlan.Spot.CHEST, marks.get(Blocks.CHEST), start[0] - oz * 3 + ox * 3, start[1], start[2] + ox * 3 + oz * 3, taken, 2);
		place(t, BedPlan.Spot.ENDER, marks.get(Blocks.ENDER_CHEST), start[0] + oz * 3 + ox * 3, start[1], start[2] - ox * 3 + oz * 3, taken, 2);
	}

	private void place(Team t, BedPlan.Spot spot, List<int[]> marks, double x, double y, double z, List<int[]> taken, double apart) {
		List<int[]> mine = marks == null ? List.of() : mine(t.bed, marks);
		int[] at = mine.isEmpty() ? near(x, y, z, 10, taken, apart) : mine.getFirst();
		// On a very small island they stand closer together.
		if (at == null) at = near(x, y, z, 14, taken, 1);
		if (at == null) at = t.spots.get(BedPlan.Spot.SPAWN);
		t.spots.put(spot, at);
		taken.add(at);
	}

	private boolean stands(int x, int y, int z) {
		return solid.contains(Sketch.key(x, y - 1, z)) && free(x, y, z) && free(x, y + 1, z);
	}

	private boolean free(int x, int y, int z) {
		return !solid.contains(Sketch.key(x, y, z)) && !wet.contains(Sketch.key(x, y, z));
	}

	/** The place to stand that's nearest to somewhere, or null. */
	private int[] near(double x, double y, double z, int reach, List<int[]> taken, double apart) {
		int[] best = null;
		double least = Double.MAX_VALUE;
		int x0 = (int) Math.round(x), y0 = (int) Math.round(y), z0 = (int) Math.round(z);
		for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) for (int dy = -5; dy <= 5; dy++) {
			double far = dx * dx + dz * dz + dy * dy * 3;
			if (far >= least || far > reach * reach || Math.max(Math.abs(x0 + dx), Math.abs(z0 + dz)) > map.size || !stands(x0 + dx, y0 + dy, z0 + dz)) continue;
			int[] at = {x0 + dx, y0 + dy, z0 + dz};
			if (taken.stream().anyMatch(o -> apart(o, at) < apart)) continue;
			least = far;
			best = at;
		}
		return best;
	}

	/** Blocks that touch each other are one place, and it's on top of the one in the middle of them. */
	private List<int[]> groups(List<int[]> marks) {
		List<int[]> left = new ArrayList<>(marks), found = new ArrayList<>();
		while (!left.isEmpty()) {
			List<int[]> group = new ArrayList<>(List.of(left.removeFirst()));
			for (int i = 0; i < group.size(); i++) {
				int[] at = group.get(i);
				for (int j = left.size() - 1; j >= 0; j--) if (apart(at, left.get(j)) < 1.8) group.add(left.remove(j));
			}
			double x = group.stream().mapToInt(a -> a[0]).average().orElse(0), z = group.stream().mapToInt(a -> a[2]).average().orElse(0);
			group.stream().map(a -> new int[] {a[0], a[1] + 1, a[2]}).filter(a -> stands(a[0], a[1], a[2])).min(Comparator.comparingDouble(a -> Math.hypot(a[0] - x, a[2] - z))).ifPresent(found::add);
		}
		return found;
	}

	/** The map the way it's played on: with a bed for every team that's in, chests, and without the marks. */
	OwnMaps.Own ready() {
		OwnMaps.Own m = new OwnMaps.Own();
		m.name = map.name;
		m.size = map.size;
		m.low = map.low;
		m.high = map.high;
		Map<Long, BlockState> blocks = new HashMap<>(map.keys.length * 2);
		Map<Block, Block>[] paint = new Map[BedMaps.COLORS.length];
		for (int i = 0; i < map.keys.length; i++) {
			BlockState state = map.blocks[i];
			Block block = state.getBlock();
			if (block instanceof BedBlock || block == GENERATOR || block == SHOP || block == UPGRADES) continue;
			blocks.put(map.keys[i], painted(state, map.keys[i], paint));
		}
		m.more.putAll(map.more);
		for (int i = 0; i < teams.size(); i++) {
			Team t = teams.get(i);
			int[] foot = t.bed.foot, head = t.bed.head;
			BlockState bed = Play.block(BedMaps.COLORS[i] + "_bed").defaultBlockState().setValue(BedBlock.FACING, Direction.getApproximateNearest(head[0] - foot[0], 0, head[2] - foot[2]));
			blocks.put(key(foot), bed.setValue(BedBlock.PART, BedPart.FOOT));
			blocks.put(key(head), bed.setValue(BedBlock.PART, BedPart.HEAD));
			m.more.remove(key(foot));
			m.more.remove(key(head));
			int[] start = t.spots.get(BedPlan.Spot.SPAWN);
			for (BedPlan.Spot spot : List.of(BedPlan.Spot.CHEST, BedPlan.Spot.ENDER)) {
				int[] at = t.spots.get(spot);
				Direction way = Direction.getApproximateNearest(start[0] - at[0], 0, start[2] - at[2]);
				Block box = spot == BedPlan.Spot.CHEST ? Blocks.CHEST : Blocks.ENDER_CHEST;
				if (at == start || blocks.containsKey(key(at)) && blocks.get(key(at)).is(box)) continue;
				blocks.put(key(at), box.defaultBlockState().setValue(ChestBlock.FACING, way));
				m.more.remove(key(at));
			}
			m.more.remove(key(t.spots.get(BedPlan.Spot.CHEST)));
		}
		m.more.keySet().retainAll(blocks.keySet());
		m.keys = MapBuilder.inOrder(blocks.keySet());
		m.blocks = java.util.Arrays.stream(m.keys).mapToObj(blocks::get).toArray(BlockState[]::new);
		m.starts = teams.stream().map(t -> t.spots.get(BedPlan.Spot.SPAWN)).toArray(int[][]::new);
		return m;
	}

	/** With fewer teams than beds, someone's island can have the color of another team. Then its wool changes with it. */
	private BlockState painted(BlockState state, long key, Map<Block, Block>[] paint) {
		String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		if (name.indexOf('_') < 0) return state;
		int[] at = null;
		for (int i = 0; i < teams.size(); i++) {
			Bed bed = teams.get(i).bed;
			if (bed.color == i || !name.startsWith(bed.block + "_")) continue;
			if (at == null) at = at(key);
			if (nearest(at) != bed) continue;
			if (paint[i] == null) paint[i] = new HashMap<>();
			String color = BedMaps.COLORS[i];
			Block other = paint[i].computeIfAbsent(state.getBlock(), b -> {
				Identifier id = Identifier.withDefaultNamespace(color + name.substring(bed.block.length()));
				return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : b;
			});
			return other.withPropertiesOf(state);
		}
		return state;
	}
}
