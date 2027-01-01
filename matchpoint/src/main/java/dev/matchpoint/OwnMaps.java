package dev.matchpoint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Maps that people built themselves. A map is a piece of a world: everything around the spot where someone stood when
 * they saved it. They're kept on the computer the game runs on, for all its worlds.
 */
public final class OwnMaps {
	public static final int MOST = 60, LONGEST_NAME = 24, SMALLEST = 8, LARGEST = 64, USUAL = 24, MOST_STARTS = 32;
	/** How far below and above someone's feet a map goes, and how many blocks it can have. */
	private static final int DOWN = 14, UP = 60, MOST_BLOCKS = 600_000;
	/** How large the picture of one is. */
	public static final int WIDE = 256, HIGH = 160;

	/** One map. Places are counted from the middle, where 0 is the first open air. */
	static final class Own {
		String name = "", byName = "";
		UUID by = new UUID(0, 0);
		/** Goes up when it's saved again, so nobody keeps an old picture. */
		int version = 1;
		int size, low, high;
		/** How many teams have a bed here, or -1 when nobody has counted yet. */
		transient int beds = -1;
		transient int chests = -1;
		/** In the order they're placed. */
		long[] keys = {};
		BlockState[] blocks = {};
		final Map<Long, CompoundTag> more = new HashMap<>();
		int[][] starts = {};
		/** Where the ring of King of the hill is, or null, and where the flag of each team stands. */
		int[] ring;
		final Map<Integer, int[]> flags = new java.util.TreeMap<>();
		byte[] picture = {};
		/** To build on: with everything that marks something, and without the walls around it. */
		transient boolean open;

		/** Whoever falls this far below the middle has left it. */
		int depth() {
			return 10 - low;
		}
	}

	/** What a menu shows of one. */
	public static final class Shown {
		public String name = "", by = "";
		public int size, starts, beds, version;
		/** Whether Sky wars can be played on it. */
		public boolean sky;
		/** Whether whoever sees this may change it or throw it away. */
		public boolean mine;
	}

	private final Path folder;
	private Map<String, Own> all;
	/** Goes up with every change, so menus know when to look again. */
	private int version = 1;

	OwnMaps(Path config) {
		folder = config.resolve("matchpoint").resolve("maps");
	}

	/** The ones that Bed Wars can be played on. */
	List<Own> withBeds() {
		return all().stream().filter(m -> BedOwn.beds(m) > 1).toList();
	}

	/** And the ones for Sky wars. */
	List<Own> forSky() {
		return all().stream().filter(SkyTheme::fits).toList();
	}

	/** What to do when something changed. */
	Runnable changed = () -> {
	};

	private void touch() {
		version++;
		changed.run();
	}

	int version() {
		return version;
	}

	private static String key(String name) {
		return name.strip().toLowerCase(Locale.ROOT);
	}

	/** All of them, by name. */
	List<Own> all() {
		return load().values().stream().sorted(Comparator.comparing((Own m) -> key(m.name))).toList();
	}

	/** One of them, or null. */
	Own find(String name) {
		return name == null || name.isBlank() ? null : load().get(key(name));
	}

	/** The one with this name, or the only one that starts with it. */
	Own named(String name) {
		Own exact = find(name);
		if (exact != null || name.isBlank()) return exact;
		List<Own> fits = all().stream().filter(m -> key(m.name).startsWith(key(name))).toList();
		return fits.size() == 1 ? fits.getFirst() : null;
	}

	List<Shown> shown(ServerPlayer p, boolean owner) {
		return all().stream().map(m -> {
			Shown s = new Shown();
			s.name = m.name;
			s.by = m.byName;
			s.size = m.size;
			s.starts = m.starts.length;
			s.beds = BedOwn.beds(m);
			s.sky = SkyTheme.fits(m);
			s.version = m.version;
			s.mine = owner || m.by.equals(p.getUUID());
			return s;
		}).toList();
	}

	/** A name nobody uses yet. */
	String suggest() {
		for (int i = 1; ; i++) if (find("My map " + i) == null) return "My map " + i;
	}

	static String clean(String typed) {
		String name = typed.replaceAll("[^\\p{L}\\p{N} '&!.,()_-]", "").replaceAll("\\s+", " ").strip();
		return name.length() > LONGEST_NAME ? name.substring(0, LONGEST_NAME).strip() : name;
	}

	// On the disk

	private Map<String, Own> load() {
		if (all != null) return all;
		all = new LinkedHashMap<>();
		if (!Files.isDirectory(folder)) return all;
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.filter(f -> f.toString().endsWith(".dat")).sorted().limit(MOST).toList()) {
				try {
					Own map = read(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
					if (map.keys.length > 0 && !map.name.isBlank()) all.put(key(map.name), map);
				} catch (IOException | RuntimeException e) {
					Matchpoint.LOGGER.warn("Could not read the map {}", file, e);
				}
			}
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not look for maps in {}", folder, e);
		}
		return all;
	}

	/** What the file of a map is called: letters every computer can handle, and never the same for two names. */
	private Path file(String name) {
		String plain = key(name).replaceAll("[^a-z0-9]+", "_");
		return folder.resolve(plain + "_" + Integer.toHexString(key(name).hashCode()) + ".dat");
	}

	private static Own read(CompoundTag root) {
		Own m = new Own();
		m.name = clean(root.getStringOr("name", ""));
		m.byName = root.getStringOr("byName", "");
		try {
			m.by = UUID.fromString(root.getStringOr("by", ""));
		} catch (IllegalArgumentException ignored) {
			// Then only the owner can change it.
		}
		m.version = root.getIntOr("version", 1);
		m.size = Math.clamp(root.getIntOr("size", USUAL), SMALLEST, LARGEST);
		m.low = root.getIntOr("low", -4);
		m.high = root.getIntOr("high", 28);
		List<BlockState> palette = new ArrayList<>();
		for (Tag t : root.getListOrEmpty("palette")) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) t));
		int[] places = root.getIntArray("places").orElse(new int[0]), kinds = root.getIntArray("kinds").orElse(new int[0]);
		int n = Math.min(places.length, kinds.length);
		m.keys = new long[n];
		m.blocks = new BlockState[n];
		for (int i = 0; i < n; i++) {
			m.keys[i] = unpack(places[i]);
			m.blocks[i] = palette.get(kinds[i]);
		}
		for (Tag t : root.getListOrEmpty("more")) if (t instanceof CompoundTag one) m.more.put(unpack(one.getIntOr("at", 0)), one.getCompoundOrEmpty("tag"));
		int[] starts = root.getIntArray("starts").orElse(new int[0]);
		m.starts = new int[starts.length / 3][];
		for (int i = 0; i < m.starts.length; i++) m.starts[i] = new int[] {starts[i * 3], starts[i * 3 + 1], starts[i * 3 + 2]};
		int[] ring = root.getIntArray("ring").orElse(new int[0]), flags = root.getIntArray("flags").orElse(new int[0]);
		if (ring.length == 3) m.ring = ring;
		for (int i = 0; i + 3 < flags.length; i += 4) m.flags.put(flags[i], new int[] {flags[i + 1], flags[i + 2], flags[i + 3]});
		m.picture = root.getByteArray("picture").orElse(new byte[0]);
		return m;
	}

	private static CompoundTag write(Own m) {
		CompoundTag root = new CompoundTag();
		root.putString("name", m.name);
		root.putString("byName", m.byName);
		root.putString("by", m.by.toString());
		root.putInt("version", m.version);
		root.putInt("size", m.size);
		root.putInt("low", m.low);
		root.putInt("high", m.high);
		Map<BlockState, Integer> kinds = new LinkedHashMap<>();
		int[] places = new int[m.keys.length], which = new int[m.keys.length];
		for (int i = 0; i < places.length; i++) {
			places[i] = pack(m.keys[i]);
			which[i] = kinds.computeIfAbsent(m.blocks[i], s -> kinds.size());
		}
		ListTag palette = new ListTag();
		for (BlockState s : kinds.keySet()) palette.add(NbtUtils.writeBlockState(s));
		root.put("palette", palette);
		root.putIntArray("places", places);
		root.putIntArray("kinds", which);
		ListTag more = new ListTag();
		m.more.forEach((at, tag) -> {
			CompoundTag one = new CompoundTag();
			one.putInt("at", pack(at));
			one.put("tag", tag);
			more.add(one);
		});
		root.put("more", more);
		root.putIntArray("starts", Arrays.stream(m.starts).flatMapToInt(Arrays::stream).toArray());
		if (m.ring != null) root.putIntArray("ring", m.ring);
		if (!m.flags.isEmpty()) root.putIntArray("flags", m.flags.entrySet().stream().flatMapToInt(e -> java.util.stream.IntStream.concat(java.util.stream.IntStream.of(e.getKey()), Arrays.stream(e.getValue()))).toArray());
		root.putByteArray("picture", m.picture);
		return root;
	}

	private static int pack(long key) {
		return Sketch.x(key) + 128 << 20 | Sketch.z(key) + 128 << 10 | Sketch.y(key) + 128;
	}

	private static long unpack(int packed) {
		return Sketch.key((packed >> 20 & 1023) - 128, (packed & 1023) - 128, (packed >> 10 & 1023) - 128);
	}

	/** Written away from the game, one after the other. */
	private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

	private void keep(Own m) {
		CompoundTag tag = write(m);
		Path file = file(m.name);
		writing = writing.thenRunAsync(() -> {
			try {
				Files.createDirectories(folder);
				Path temp = Files.createTempFile(folder, "map", ".tmp");
				NbtIo.writeCompressed(tag, temp);
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				Matchpoint.LOGGER.error("Could not save the map {}", m.name, e);
			}
		});
	}

	/** Until everything is on the disk, for when the game closes and for the tests. */
	void settle() {
		writing.join();
	}

	private void drop(Own m) {
		Path file = file(m.name);
		writing = writing.thenRunAsync(() -> {
			try {
				Files.deleteIfExists(file);
			} catch (IOException e) {
				Matchpoint.LOGGER.warn("Could not delete the map {}", m.name, e);
			}
		});
	}

	// Making and changing them

	/** The last one that was thrown away, to bring it back. */
	private Own gone;

	String gone() {
		return gone == null ? "" : gone.name;
	}

	void delete(Own m) {
		load().remove(key(m.name));
		drop(m);
		gone = m;
		touch();
	}

	void bringBack() {
		if (gone == null || find(gone.name) != null) return;
		load().put(key(gone.name), gone);
		keep(gone);
		gone = null;
		touch();
	}

	/** Gives one another name. Says what's wrong with it, or null. */
	String rename(Own m, String typed) {
		String name = clean(typed);
		if (name.isEmpty()) return "Give the map a name.";
		Own other = find(name);
		if (other != null && other != m) return "There's a map called " + other.name + " already.";
		load().remove(key(m.name));
		drop(m);
		m.name = name;
		load().put(key(name), m);
		keep(m);
		touch();
		return null;
	}

	/** Someone who's choosing how big a map gets sees its edge. */
	private final Map<UUID, int[]> edges = new HashMap<>();

	void edge(ServerPlayer p, int size) {
		edges.put(p.getUUID(), new int[] {Math.clamp(size, SMALLEST, LARGEST), 60});
	}

	void tick(net.minecraft.server.MinecraftServer server) {
		edges.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			int[] edge = e.getValue();
			if (p == null || edge[1]-- <= 0) return true;
			if (edge[1] % 6 != 0) return false;
			BlockPos at = p.blockPosition();
			double from = -edge[0], to = edge[0] + 1, step = Math.max(1, edge[0] / 16.0);
			for (double d = from; d <= to; d += step) for (int up = 0; up < 3; up++) {
				double y = at.getY() + 0.3 + up * 1.5;
				spark(p, at.getX() + d, y, at.getZ() + from);
				spark(p, at.getX() + d, y, at.getZ() + to);
				spark(p, at.getX() + from, y, at.getZ() + d);
				spark(p, at.getX() + to, y, at.getZ() + d);
			}
			return false;
		});
	}

	private static void spark(ServerPlayer p, double x, double y, double z) {
		p.level().sendParticles(p, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, true, false, x, y, z, 1, 0, 0, 0, 0);
	}

	/** A plate like this on the ground says that someone starts there, and the other one where the ring is. They're not in the game itself. */
	static final net.minecraft.world.level.block.Block START = Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, RING = Blocks.LODESTONE;

	/** The team whose flag this is, or -1 when it's a banner like any other. */
	private static int flag(BlockState state, BlockEntity thing) {
		if (!(thing instanceof net.minecraft.world.level.block.entity.BannerBlockEntity banner) || banner.getCustomName() == null || !banner.getCustomName().getString().toLowerCase(Locale.ROOT).contains("flag")) return -1;
		return Goals.team(state.getBlock());
	}

	/** The same map, the way it was when somebody built it: with everything that marks something. */
	static Own open(Own m) {
		Own o = new Own();
		o.name = m.name;
		o.by = m.by;
		o.byName = m.byName;
		o.size = m.size;
		o.low = m.low;
		o.high = m.high;
		o.starts = m.starts;
		o.open = true;
		o.more.putAll(m.more);
		Map<Long, BlockState> all = new HashMap<>(m.keys.length * 2);
		for (int i = 0; i < m.keys.length; i++) all.put(m.keys[i], m.blocks[i]);
		for (int[] at : m.starts) all.putIfAbsent(Sketch.key(at[0], at[1], at[2]), START.defaultBlockState());
		if (m.ring != null) all.putIfAbsent(Sketch.key(m.ring[0], m.ring[1], m.ring[2]), RING.defaultBlockState());
		m.flags.forEach((team, at) -> {
			long key = Sketch.key(at[0], at[1], at[2]);
			if (all.putIfAbsent(key, Goals.flag(team).defaultBlockState()) != null) return;
			CompoundTag tag = new CompoundTag();
			tag.putString("id", "minecraft:banner");
			tag.putString("CustomName", Goals.flagName(team));
			o.more.put(key, tag);
		});
		o.keys = MapBuilder.inOrder(all.keySet());
		o.blocks = Arrays.stream(o.keys).mapToObj(all::get).toArray(BlockState[]::new);
		return o;
	}

	/** Copies what's around someone. Gives back what went wrong, or null. */
	String save(ServerPlayer p, int size, String typed) {
		Own before = find(clean(typed));
		if (before != null && !before.by.equals(p.getUUID()) && !Matchpoint.game().mayControl(p)) return "There's a map called " + before.name + " already.";
		return save(p.level(), p.blockPosition(), size, typed, p.getUUID(), p.getPlainTextName());
	}

	/** The same for a place that somebody chose before. */
	String save(ServerLevel level, BlockPos middle, int size, String typed, UUID by, String byName) {
		String name = clean(typed);
		if (name.isEmpty()) name = suggest();
		Own before = find(name);
		if (before == null && all().size() >= MOST) return "You have too many maps. Delete one first.";
		size = Math.clamp(size, SMALLEST, LARGEST);
		int from = Math.max(level.getMinY(), middle.getY() - DOWN), to = Math.min(level.getMaxY(), middle.getY() + UP);
		Own m = new Own();
		m.name = name;
		m.by = by;
		m.byName = byName;
		m.version = before == null ? 1 : before.version + 1;
		m.size = size;
		Map<Long, BlockState> found = new HashMap<>();
		List<int[]> starts = new ArrayList<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int low = 0, high = 0;
		for (int x = -size; x <= size; x++) for (int z = -size; z <= size; z++) for (int y = from; y <= to; y++) {
			BlockState state = level.getBlockState(at.set(middle.getX() + x, y, middle.getZ() + z));
			if (state.isAir() || state.is(Blocks.STRUCTURE_VOID)) continue;
			int up = y - middle.getY();
			if (state.is(START)) {
				starts.add(new int[] {x, up, z});
				continue;
			}
			if (state.is(RING)) {
				m.ring = new int[] {x, up, z};
				continue;
			}
			// What only an operator can place stays theirs.
			if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().matches(".*command_block|structure_block|jigsaw|test_.*block")) continue;
			long key = Sketch.key(x, up, z);
			BlockEntity thing = state.hasBlockEntity() ? level.getBlockEntity(at) : null;
			int team = flag(state, thing);
			if (team >= 0) {
				m.flags.put(team, new int[] {x, up, z});
				continue;
			}
			found.put(key, state);
			low = Math.min(low, up);
			high = Math.max(high, up);
			if (found.size() > MOST_BLOCKS) return "That's too big. Make it smaller.";
			if (thing != null) m.more.put(key, thing.saveWithFullMetadata(level.registryAccess()));
		}
		if (found.size() < 9) return "There's nothing here to save. Stand in the middle of what you built.";
		m.low = low;
		m.high = high;
		m.keys = MapBuilder.inOrder(found.keySet());
		m.blocks = Arrays.stream(m.keys).mapToObj(found::get).toArray(BlockState[]::new);
		m.starts = starts.stream().limit(MOST_STARTS).toArray(int[][]::new);
		load().put(key(name), m);
		// On the disk right away, since the game may be closing. The picture comes after that.
		if (before != null) m.picture = before.picture;
		keep(m);
		touch();
		// What the blocks look like that the painter doesn't know, from the color the game gives them on its own maps.
		for (BlockState s : new java.util.HashSet<>(found.values())) Painter.learn(Sketch.name(words(s)), s.getMapColor(level, middle).col);
		CompletableFuture.supplyAsync(() -> picture(m)).whenCompleteAsync((done, e) -> {
			if (done != null) m.picture = done;
			else Matchpoint.LOGGER.warn("Could not paint the map {}", m.name, e);
			if (find(m.name) != m) return;
			m.version++;
			touch();
			keep(m);
		}, level.getServer());
		return null;
	}

	/** Seen from the same corner as the maps that come with the mod. */
	private static byte[] picture(Own m) {
		double k = m.size / 24.0, up = Math.min(6, m.high * 0.3);
		int[] seen = new Painter(sketch(m, 1).all(), 6000, 0x79C05A, 0x59AE30, 0x3F76E4).paint(WIDE, HIGH, new double[] {28 * k, 22 * k + up, 34 * k, 0, up * 0.4 - 1, -2 * k}, 55, 2);
		for (int i = 0; i < seen.length; i++) seen[i] |= 0xFF000000;
		return Png.of(seen, WIDE, HIGH);
	}

	/** A picture as text, for a message to a panel. */
	static String text(Own m) {
		return Base64.getEncoder().encodeToString(m.picture);
	}

	// Playing on them

	/** What a block is called in a drawing. */
	private static String words(BlockState state) {
		String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), all = state.toString();
		int more = all.indexOf('[');
		return more < 0 ? name : name + all.substring(more);
	}

	/** The map with everything around it that nobody sees: walls at its edges, and a floor under the ground. */
	static MapBuilder.Drawing drawing(Own m, int players) {
		Sketch sketch = sketch(m, players);
		Map<Long, BlockState> all = new HashMap<>(m.keys.length * 2);
		for (int i = 0; i < m.keys.length; i++) all.put(m.keys[i], m.blocks[i]);
		BlockState wall = Blocks.BARRIER.defaultBlockState();
		int edge = m.size + 1, top = Math.max(m.high + 8, 14);
		if (!m.open) for (int i = -edge; i <= edge; i++) for (int y = m.low - 1; y < top; y++) for (int side = -edge; side <= edge; side += edge * 2) {
			all.put(Sketch.key(i, y, side), wall);
			all.put(Sketch.key(side, y, i), wall);
		}
		if (!m.open) for (int x = -m.size; x <= m.size; x++) for (int z = -m.size; z <= m.size; z++) if (!sketch.empty(x, m.low, z)) all.put(Sketch.key(x, m.low - 1, z), wall);
		long[] keys = MapBuilder.inOrder(all.keySet());
		return new MapBuilder.Drawing(sketch, keys, Arrays.stream(keys).mapToObj(all::get).toArray(BlockState[]::new), m.more);
	}

	/** The map on paper, with a place to start for everyone. */
	static Sketch sketch(Own m, int players) {
		Sketch s = new Sketch(m.size, players, m.size * 0.7, 7);
		s.bottom = m.low;
		Map<BlockState, String> names = new HashMap<>();
		for (int i = 0; i < m.keys.length; i++) s.set(Sketch.x(m.keys[i]), Sketch.y(m.keys[i]), Sketch.z(m.keys[i]), names.computeIfAbsent(m.blocks[i], OwnMaps::words));
		List<int[]> stands = walk(m, s);
		s.ownStarts = starts(m, stands, players);
		return s;
	}

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** Everywhere someone can walk to from the middle and from the starts. It also tells the drawing how high the ground is. */
	private static List<int[]> walk(Own m, Sketch s) {
		int n = m.size * 2 + 1;
		int[] floor = new int[n * n];
		Arrays.fill(floor, Integer.MIN_VALUE);
		ArrayDeque<int[]> todo = new ArrayDeque<>();
		List<int[]> found = new ArrayList<>();
		List<int[]> from = new ArrayList<>(List.of(m.starts));
		from.add(new int[] {0, 0, 0});
		for (int[] f : from) {
			Integer y = stand(s, f[0], f[1] + 2, f[2], 6);
			if (y != null) todo.add(new int[] {f[0], y, f[2]});
		}
		while (true) {
			while (!todo.isEmpty()) {
				int[] at = todo.poll();
				int i = (at[0] + m.size) * n + at[2] + m.size;
				if (floor[i] != Integer.MIN_VALUE) continue;
				floor[i] = at[1];
				found.add(at);
				s.floor(at[0], at[2], at[1]);
				for (int[] side : SIDES) {
					int x = at[0] + side[0], z = at[2] + side[1];
					if (Math.abs(x) > m.size || Math.abs(z) > m.size || floor[(x + m.size) * n + z + m.size] != Integer.MIN_VALUE) continue;
					Integer y = stand(s, x, at[1] + 1, z, 4);
					if (y != null) todo.add(new int[] {x, y, z});
				}
			}
			if (!found.isEmpty()) break;
			// Nobody could stand in the middle, so it begins with the highest ground there is.
			for (int x = -m.size; x <= m.size && todo.isEmpty(); x++) for (int z = -m.size; z <= m.size; z++) {
				Integer y = stand(s, x, m.high + 1, z, m.high - m.low + 2);
				if (y != null) {
					todo.add(new int[] {x, y, z});
					break;
				}
			}
			if (todo.isEmpty()) break;
		}
		// What can't be reached on foot still has a highest block.
		for (int x = -m.size; x <= m.size; x++) for (int z = -m.size; z <= m.size; z++) {
			if (floor[(x + m.size) * n + z + m.size] != Integer.MIN_VALUE) continue;
			int y = m.high + 1;
			while (y > m.low && s.empty(x, y - 1, z)) y--;
			s.floor(x, z, y);
		}
		return found;
	}

	/** The first place to stand from here down, or null. */
	private static Integer stand(Sketch s, int x, int y, int z, int down) {
		for (int d = 0; d <= down; d++) if (open(s, x, y - d, z) && open(s, x, y - d + 1, z) && !open(s, x, y - d - 1, z) && safe(s, x, y - d - 1, z)) return y - d;
		return null;
	}

	/** Nothing in the way there. */
	private static boolean open(Sketch s, int x, int y, int z) {
		String block = s.get(x, y, z);
		if (block == null) return true;
		BlockState state = MapBuilder.state(block);
		return !blocks(state) && state.getFluidState().isEmpty();
	}

	static boolean blocks(BlockState state) {
		return !state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
	}

	private static boolean safe(Sketch s, int x, int y, int z) {
		String block = s.get(x, y, z);
		return block != null && !Sketch.name(block).matches("lava|water|magma_block|cactus|.*campfire|barrier") && blocks(MapBuilder.state(block));
	}

	/** The places someone chose, as far apart as they can be, and if there aren't enough, more like them. */
	private static int[][] starts(Own m, List<int[]> stands, int players) {
		List<int[]> chosen = new ArrayList<>(), left = new ArrayList<>(List.of(m.starts));
		double edge = m.size * 0.9;
		List<int[]> free = new ArrayList<>(stands.stream().filter(a -> Math.abs(a[0]) <= edge && Math.abs(a[2]) <= edge).toList());
		// A big map has thousands of places. A few hundred of them are plenty to choose from.
		while (free.size() > 900) {
			List<int[]> fewer = new ArrayList<>();
			for (int i = 0; i < free.size(); i += 2) fewer.add(free.get(i));
			free = fewer;
		}
		while (chosen.size() < players) {
			List<int[]> from = left.isEmpty() ? free : left;
			if (from.isEmpty()) {
				chosen.add(chosen.isEmpty() ? new int[] {0, 0, 0} : chosen.getFirst());
				continue;
			}
			int[] best = from.getFirst();
			double most = -1;
			for (int[] a : from) {
				double near = chosen.isEmpty() ? Math.hypot(a[0], a[2]) : Double.MAX_VALUE;
				for (int[] c : chosen) near = Math.min(near, Math.hypot(a[0] - c[0], a[2] - c[2]) + Math.abs(a[1] - c[1]) * 0.5);
				if (near > most) {
					most = near;
					best = a;
				}
			}
			from.remove(best);
			chosen.add(best);
		}
		// One after the other around the map, so that a team starts together.
		chosen.sort(Comparator.comparingDouble(a -> Math.atan2(a[2], a[0])));
		return chosen.toArray(int[][]::new);
	}
}
