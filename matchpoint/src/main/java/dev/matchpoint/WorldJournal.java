package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Remembers what the world looked like when recording started, and can put it back.
 *
 * <p>Only the first change to each block is stored, so the size follows how much was touched rather than how
 * long the round lasted. Containers and entities can change without a block change, so those are copied up front
 * for every loaded chunk, and for other chunks at the moment they load.
 */
public class WorldJournal {
	private static final int RESTORE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
	/** Time spent restoring per tick, so a huge reset stutters instead of freezing the game. */
	private static final long RESTORE_BUDGET_NANOS = 35_000_000L;

	private static final class Dim {
		final Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>();
		/** Chunk key to (position to saved contents). */
		final Long2ObjectOpenHashMap<Map<BlockPos, CompoundTag>> containers = new Long2ObjectOpenHashMap<>();
	}

	private record Original(ResourceKey<Level> dim, CompoundTag tag) {
	}

	private final Map<ResourceKey<Level>, LongOpenHashSet> loadedChunks = new HashMap<>();
	private final Map<ResourceKey<Level>, Dim> dims = new HashMap<>();
	private final Map<UUID, Original> originals = new HashMap<>();
	/** Everything that existed at the start, including riders, which are stored inside their vehicle's data. */
	private final Set<UUID> originalIds = new HashSet<>();
	private final Set<UUID> spawned = new HashSet<>();
	/** Known entities that are currently in unloaded chunks. */
	private final Set<UUID> away = new HashSet<>();
	/** Leftovers in unloaded chunks, removed whenever they load. Outlives the round. */
	private final Set<UUID> purge = new HashSet<>();
	/** What was there when a map was finished, for every block that changed since, and what else belongs to that moment. */
	private record Marked(ServerLevel level, Long2ObjectOpenHashMap<BlockState> blocks, long[] contents, Set<UUID> there, java.util.function.Predicate<BlockPos> within) {
	}

	private Marked marked;
	private boolean active;
	private boolean applying;
	private Restore restore;

	public boolean isRecording() {
		return active && !applying;
	}

	public boolean isActive() {
		return active;
	}

	public boolean isRestoring() {
		return restore != null;
	}

	public int changedBlocks() {
		int n = 0;
		for (Dim dim : dims.values()) n += dim.blocks.size();
		return n;
	}

	// Recording

	public void begin(MinecraftServer server) {
		if (active) return;
		marked = null;
		dims.clear();
		originals.clear();
		originalIds.clear();
		spawned.clear();
		away.clear();
		active = true;
		for (ServerLevel level : server.getAllLevels()) {
			captureLoadedContainers(level);
			for (Entity entity : level.getAllEntities()) {
				if (!(entity instanceof ServerPlayer)) rememberOriginal(entity, level);
			}
		}
	}

	/** Stops recording and forgets everything, keeping the world as it is now. */
	public void forget() {
		active = false;
		marked = null;
		restore = null;
		dims.clear();
		originals.clear();
		originalIds.clear();
		spawned.clear();
		away.clear();
	}

	public void recordBlock(ServerLevel level, BlockPos pos, BlockState old) {
		dim(level.dimension()).blocks.putIfAbsent(pos.asLong(), old);
		if (marked != null && marked.level == level && marked.within.test(pos)) marked.blocks.putIfAbsent(pos.asLong(), old);
	}

	public void onChunkLoad(ServerLevel level, LevelChunk chunk) {
		loadedChunks.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(chunk.getPos().pack());
		if (active) captureContainers(level, chunk);
	}

	public void onChunkUnload(ServerLevel level, LevelChunk chunk) {
		LongOpenHashSet loaded = loadedChunks.get(level.dimension());
		if (loaded != null) loaded.remove(chunk.getPos().pack());
		if (!active) return;
		// Contents that never changed don't need remembering once the chunk is saved.
		Dim dim = dim(level.dimension());
		Map<BlockPos, CompoundTag> saved = dim.containers.get(chunk.getPos().pack());
		if (saved == null) return;
		saved.entrySet().removeIf(e -> !dim.blocks.containsKey(e.getKey().asLong()) && e.getValue().equals(containerTag(level, chunk, e.getKey())));
		if (saved.isEmpty()) dim.containers.remove(chunk.getPos().pack());
	}

	/** Called for every entity about to join a world. Returns false to keep it out. */
	public boolean onEntityJoining(Entity entity, ServerLevel level, EntitySpawnReason reason, boolean fromDisk) {
		UUID id = entity.getUUID();
		if (applying || entity instanceof ServerPlayer) return true;
		if (purge.contains(id)) {
			if (fromDisk) {
				purge.remove(id);
				return false;
			}
			purge.remove(id);
		}
		if (!active) return true;
		if (originalIds.contains(id) || spawned.contains(id)) {
			away.remove(id);
			return true;
		}
		// Animals that come with newly generated land belong to the world, not to the round.
		boolean partOfWorld = fromDisk || reason == EntitySpawnReason.LOAD || reason == EntitySpawnReason.CHUNK_GENERATION || reason == EntitySpawnReason.STRUCTURE;
		if (partOfWorld) {
			rememberOriginal(entity, level);
		} else {
			spawned.add(id);
		}
		return true;
	}

	public boolean isKnownOriginal(UUID id) {
		return originalIds.contains(id);
	}

	public void onEntityLeft(Entity entity) {
		if (!active || applying || entity instanceof ServerPlayer) return;
		Entity.RemovalReason reason = entity.getRemovalReason();
		UUID id = entity.getUUID();
		if (reason == null || reason == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
			away.add(id);
		} else if (reason != Entity.RemovalReason.CHANGED_DIMENSION) {
			spawned.remove(id);
			away.remove(id);
		}
	}

	public void onEntityLoaded(Entity entity) {
		if (active) away.remove(entity.getUUID());
	}

	private Dim dim(ResourceKey<Level> key) {
		return dims.computeIfAbsent(key, k -> new Dim());
	}

	private void rememberOriginal(Entity entity, ServerLevel level) {
		originalIds.add(entity.getUUID());
		if (entity.isPassenger()) return;
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(entity.problemPath(), Matchpoint.LOGGER)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, level.registryAccess());
			if (entity.save(out)) originals.put(entity.getUUID(), new Original(level.dimension(), out.buildResult()));
		}
	}

	private void captureLoadedContainers(ServerLevel level) {
		LongOpenHashSet loaded = loadedChunks.get(level.dimension());
		if (loaded == null) return;
		for (long key : loaded) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
			if (chunk != null) captureContainers(level, chunk);
		}
	}

	private void captureContainers(ServerLevel level, LevelChunk chunk) {
		Set<BlockPos> positions = chunk.getBlockEntitiesPos();
		if (positions.isEmpty()) return;
		Dim dim = dim(level.dimension());
		Map<BlockPos, CompoundTag> saved = dim.containers.computeIfAbsent(chunk.getPos().pack(), k -> new HashMap<>());
		for (BlockPos pos : positions) {
			if (dim.blocks.containsKey(pos.asLong()) || saved.containsKey(pos)) continue;
			CompoundTag tag = containerTag(level, chunk, pos);
			if (tag != null) saved.put(pos.immutable(), tag);
		}
	}

	private static CompoundTag containerTag(ServerLevel level, LevelChunk chunk, BlockPos pos) {
		CompoundTag tag = chunk.getBlockEntityNbtForSaving(pos, level.registryAccess());
		if (tag != null) tag.remove("keepPacked");
		return tag;
	}

	// Restoring

	/** From here on it also knows how to get back to how a map is right now. @param map everything that's part of it, @param within where that map is */
	void mark(ServerLevel level, long[] map, java.util.function.Predicate<BlockPos> within) {
		if (!active) return;
		long[] contents = java.util.Arrays.stream(map).filter(pos -> level.getBlockState(BlockPos.of(pos)).hasBlockEntity()).toArray();
		marked = new Marked(level, new Long2ObjectOpenHashMap<>(), contents, new HashSet<>(spawned), within);
	}

	/** That map isn't needed any more. */
	void unmark() {
		marked = null;
	}

	/** Takes away what came since then, or everything that's new, where this says so. */
	void sweep(ServerLevel level, java.util.function.Predicate<BlockPos> where) {
		for (Entity entity : com.google.common.collect.Lists.newArrayList(level.getAllEntities())) {
			if (entity instanceof ServerPlayer || !spawned.contains(entity.getUUID()) || marked != null && marked.there.contains(entity.getUUID()) || !where.test(entity.blockPosition())) continue;
			entity.discard();
		}
	}

	/** Whether there's such a moment to go back to. */
	boolean marked() {
		return active && marked != null && restore == null;
	}

	/** How many blocks that would be. */
	int since() {
		return marked == null ? 0 : marked.blocks.size();
	}

	/**
	 * Back to the moment a map was finished. That's only what people did to it, so it takes a blink where putting all
	 * of the world back and building the same map again takes seconds. The start of it all can still be put back later.
	 */
	void rewind(MinecraftServer server) {
		if (!marked()) return;
		boolean frozen = server.tickRateManager().isFrozen();
		server.tickRateManager().setFrozen(true);
		applying = true;
		try {
			for (Entity entity : com.google.common.collect.Lists.newArrayList(marked.level.getAllEntities())) {
				if (!(entity instanceof ServerPlayer) && spawned.contains(entity.getUUID()) && !marked.there.contains(entity.getUUID())) {
					entity.discard();
					spawned.remove(entity.getUUID());
				}
			}
			long[] positions = marked.blocks.keySet().toLongArray();
			LongArrays.quickSort(positions, (a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
			for (long pos : positions) marked.level.setBlock(BlockPos.of(pos), marked.blocks.get(pos), RESTORE_FLAGS);
			// Nothing anyone put into a chest or a barrel of the map stays in there.
			for (long at : marked.contents) {
				BlockPos pos = BlockPos.of(at);
				BlockState state = marked.level.getBlockState(pos);
				if (!(state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock block)) continue;
				marked.level.removeBlockEntity(pos);
				BlockEntity fresh = block.newBlockEntity(pos, state);
				if (fresh != null) marked.level.setBlockEntity(fresh);
				marked.level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
			}
			marked.blocks.clear();
		} finally {
			applying = false;
			server.tickRateManager().setFrozen(frozen);
		}
	}

	private static final class Restore {
		final Deque<Work> work = new ArrayDeque<>();
		boolean keepRecording;
		boolean wasFrozen;
		Runnable whenDone;
		/** How many blocks there were to put back when it began. */
		int total;
	}

	// Clearing part of it while people keep playing somewhere else

	private Work tidying;
	private java.util.function.Predicate<BlockPos> keeping;
	/** How often it looks again for what flowed or fell meanwhile. The world never stands still, so there has to be an end to it. */
	private static final int LOOKS = 5;
	private int looks;

	/** Puts back every changed block, except where this says to keep them. A little each tick, and nothing else stops for it. */
	public void startTidying(ServerLevel level, java.util.function.Predicate<BlockPos> keep) {
		keeping = keep;
		looks = 0;
		tidying = changed(level);
	}

	private Work changed(ServerLevel level) {
		Dim dim = dims.get(level.dimension());
		if (dim == null) return null;
		long[] positions = dim.blocks.keySet().longStream().filter(pos -> !keeping.test(BlockPos.of(pos))).toArray();
		if (positions.length == 0) return null;
		// Piece by piece, because they may have to come from the disk, and each from the top down so nothing is left hanging.
		LongArrays.quickSort(positions, (a, b) -> {
			int byChunk = Long.compare(chunkOf(a), chunkOf(b));
			return byChunk != 0 ? byChunk : Integer.compare(BlockPos.getY(b), BlockPos.getY(a));
		});
		return new Work(level, positions, new int[1]);
	}

	public boolean tidying() {
		return tidying != null;
	}

	public void tickTidying() {
		if (tidying == null) return;
		if (restore != null || !active) {
			tidying = null;
			return;
		}
		Dim dim = dims.get(tidying.level.dimension());
		long deadline = System.nanoTime() + RESTORE_BUDGET_NANOS / 2;
		while (dim != null && tidying.next[0] < tidying.positions.length) {
			if (System.nanoTime() > deadline) return;
			long key = tidying.positions[tidying.next[0]++];
			BlockState old = dim.blocks.remove(key);
			if (old != null) restoreBlock(tidying.level, dim, BlockPos.of(key), old);
		}
		// Something may have flowed or fallen meanwhile.
		tidying = ++looks < LOOKS ? changed(tidying.level) : null;
	}

	/** How far putting things back has come, from 0 to 1. */
	public float restoreProgress() {
		if (restore == null || restore.total <= 0) return 1;
		return Math.clamp(1 - (float) changedBlocks() / restore.total, 0f, 1f);
	}

	private record Work(ServerLevel level, long[] positions, int[] next) {
	}

	/**
	 * Starts putting everything back. Runs over several ticks; call {@link #tickRestore} each tick.
	 *
	 * @param keepRecording carry on recording against the same starting point afterwards
	 */
	public void startRestore(MinecraftServer server, boolean keepRecording, Runnable whenDone) {
		marked = null;
		restore = new Restore();
		restore.keepRecording = keepRecording;
		restore.whenDone = whenDone;
		restore.wasFrozen = server.tickRateManager().isFrozen();
		// Stops sand falling and water flowing through the half-restored world.
		server.tickRateManager().setFrozen(true);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.stopRiding();
			PlayerBackup.shut(player);
		}
		removeEntities(server);
		restore.total = changedBlocks();
		queueBlocks(server);
	}

	private void removeEntities(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			List<Entity> present = new ArrayList<>();
			for (Entity entity : level.getAllEntities()) present.add(entity);
			for (Entity entity : present) {
				if (!(entity instanceof ServerPlayer)) entity.discard();
			}
		}
	}

	private void queueBlocks(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			Dim dim = dims.get(level.dimension());
			if (dim == null || dim.blocks.isEmpty()) continue;
			long[] positions = dim.blocks.keySet().toLongArray();
			// Chunk by chunk, bottom to top.
			LongArrays.quickSort(positions, (a, b) -> {
				int byChunk = Long.compare(chunkOf(a), chunkOf(b));
				return byChunk != 0 ? byChunk : Integer.compare(BlockPos.getY(a), BlockPos.getY(b));
			});
			restore.work.add(new Work(level, positions, new int[1]));
		}
	}

	private static long chunkOf(long pos) {
		return ChunkPos.pack(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
	}

	public void tickRestore(MinecraftServer server) {
		if (restore == null) return;
		long deadline = System.nanoTime() + RESTORE_BUDGET_NANOS;
		while (!restore.work.isEmpty()) {
			Work work = restore.work.peek();
			Dim dim = dims.get(work.level.dimension());
			while (work.next[0] < work.positions.length) {
				if (System.nanoTime() > deadline) return;
				long key = work.positions[work.next[0]++];
				BlockState old = dim.blocks.remove(key);
				if (old != null) restoreBlock(work.level, dim, BlockPos.of(key), old);
			}
			restore.work.poll();
		}
		// Players can still place things while this runs; go again until nothing is left.
		queueBlocks(server);
		if (!restore.work.isEmpty()) return;
		finishRestore(server);
	}

	private void restoreBlock(ServerLevel level, Dim dim, BlockPos pos, BlockState old) {
		applying = true;
		try {
			level.setBlock(pos, old, RESTORE_FLAGS);
			if (old.hasBlockEntity()) {
				Map<BlockPos, CompoundTag> saved = dim.containers.get(ChunkPos.pack(pos));
				CompoundTag tag = saved == null ? null : saved.get(pos);
				if (tag != null) restoreContainer(level, pos, tag);
			}
		} finally {
			applying = false;
		}
	}

	static void restoreContainer(ServerLevel level, BlockPos pos, CompoundTag tag) {
		BlockState state = level.getBlockState(pos);
		BlockEntity container = BlockEntity.loadStatic(pos, state, tag.copy(), level.registryAccess());
		if (container == null) return;
		level.setBlockEntity(container);
		container.setChanged();
		level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
	}

	private void finishRestore(MinecraftServer server) {
		applying = true;
		try {
			for (ServerLevel level : server.getAllLevels()) {
				Dim dim = dims.get(level.dimension());
				if (dim == null) continue;
				for (Long2ObjectMap.Entry<Map<BlockPos, CompoundTag>> entry : new ArrayList<>(dim.containers.long2ObjectEntrySet())) {
					LevelChunk chunk = level.getChunk(ChunkPos.getX(entry.getLongKey()), ChunkPos.getZ(entry.getLongKey()));
					for (Map.Entry<BlockPos, CompoundTag> saved : new ArrayList<>(entry.getValue().entrySet())) {
						if (!saved.getValue().equals(containerTag(level, chunk, saved.getKey()))) {
							restoreContainer(level, saved.getKey(), saved.getValue());
						}
					}
				}
			}
			// Anything dropped or spawned while the blocks were being restored.
			removeEntities(server);
			for (Map.Entry<UUID, Original> entry : originals.entrySet()) {
				if (!away.contains(entry.getKey())) respawn(server, entry.getValue());
			}
		} finally {
			applying = false;
		}
		for (UUID id : spawned) {
			if (away.contains(id)) purge.add(id);
		}
		away.removeAll(spawned);
		spawned.clear();
		Restore done = restore;
		restore = null;
		server.tickRateManager().setFrozen(done.wasFrozen);
		if (done.keepRecording) {
			dims.clear();
			for (ServerLevel level : server.getAllLevels()) captureLoadedContainers(level);
		} else {
			forget();
		}
		done.whenDone.run();
	}

	private static void respawn(MinecraftServer server, Original original) {
		ServerLevel level = server.getLevel(original.dim);
		if (level == null) return;
		Entity entity = EntityType.loadEntityRecursive(original.tag.copy(), level, new net.minecraft.world.entity.EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
		if (entity == null) return;
		level.getChunk(entity.blockPosition());
		level.tryAddFreshEntityWithPassengers(entity);
	}

	// Saving with the world, so a round survives quitting

	public boolean needsSaving() {
		return active || !purge.isEmpty();
	}

	public CompoundTag save() {
		CompoundTag root = new CompoundTag();
		root.putBoolean("active", active);
		root.put("purge", ids(purge));
		if (!active) return root;
		root.put("original_ids", ids(originalIds));
		root.put("spawned", ids(spawned));
		// Everything alive counts as away while the world is closed; loading it again clears that.
		ListTag entities = new ListTag();
		originals.forEach((id, original) -> {
			CompoundTag tag = new CompoundTag();
			tag.put("id", uuid(id));
			tag.putString("dim", original.dim.identifier().toString());
			tag.put("data", original.tag);
			entities.add(tag);
		});
		root.put("originals", entities);
		CompoundTag dimsTag = new CompoundTag();
		dims.forEach((key, dim) -> dimsTag.put(key.identifier().toString(), saveDim(dim)));
		root.put("dims", dimsTag);
		return root;
	}

	/** Ids of known entities that are in the world right now, or in unloaded chunks. */
	public CompoundTag savePresence(MinecraftServer server) {
		Set<UUID> present = new HashSet<>(away);
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) present.add(entity.getUUID());
		}
		CompoundTag tag = new CompoundTag();
		tag.put("ids", ids(present));
		return tag;
	}

	private static CompoundTag saveDim(Dim dim) {
		CompoundTag tag = new CompoundTag();
		Object2IntOpenHashMap<BlockState> palette = new Object2IntOpenHashMap<>();
		ListTag states = new ListTag();
		long[] positions = new long[dim.blocks.size()];
		int[] indexes = new int[positions.length];
		int i = 0;
		for (Long2ObjectMap.Entry<BlockState> entry : dim.blocks.long2ObjectEntrySet()) {
			BlockState state = entry.getValue();
			if (!palette.containsKey(state)) {
				palette.put(state, palette.size());
				states.add(NbtUtils.writeBlockState(state));
			}
			positions[i] = entry.getLongKey();
			indexes[i++] = palette.getInt(state);
		}
		tag.put("palette", states);
		tag.putLongArray("positions", positions);
		tag.putIntArray("states", indexes);
		ListTag containers = new ListTag();
		dim.containers.values().forEach(m -> m.forEach((pos, data) -> {
			CompoundTag c = new CompoundTag();
			c.putLong("pos", pos.asLong());
			c.put("data", data);
			containers.add(c);
		}));
		tag.put("containers", containers);
		return tag;
	}

	public void load(CompoundTag root, CompoundTag presence) {
		forget();
		loadedChunks.clear();
		purge.clear();
		readIds(root.getListOrEmpty("purge"), purge);
		active = root.getBooleanOr("active", false);
		if (!active) return;
		readIds(root.getListOrEmpty("original_ids"), originalIds);
		readIds(root.getListOrEmpty("spawned"), spawned);
		readIds(presence.getListOrEmpty("ids"), away);
		away.removeIf(id -> !originalIds.contains(id) && !spawned.contains(id));
		for (Tag t : root.getListOrEmpty("originals")) {
			CompoundTag tag = (CompoundTag) t;
			originals.put(readUuid(tag.get("id")), new Original(dimKey(tag.getStringOr("dim", "")), tag.getCompoundOrEmpty("data")));
		}
		CompoundTag dimsTag = root.getCompoundOrEmpty("dims");
		for (String key : dimsTag.keySet()) {
			CompoundTag tag = dimsTag.getCompoundOrEmpty(key);
			Dim dim = dim(dimKey(key));
			List<BlockState> palette = new ArrayList<>();
			for (Tag t : tag.getListOrEmpty("palette")) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) t));
			long[] positions = tag.getLongArray("positions").orElse(new long[0]);
			int[] states = tag.getIntArray("states").orElse(new int[0]);
			for (int i = 0; i < positions.length; i++) dim.blocks.put(positions[i], palette.get(states[i]));
			for (Tag t : tag.getListOrEmpty("containers")) {
				CompoundTag c = (CompoundTag) t;
				BlockPos pos = BlockPos.of(c.getLongOr("pos", 0));
				dim.containers.computeIfAbsent(ChunkPos.pack(pos), k -> new HashMap<>()).put(pos, c.getCompoundOrEmpty("data"));
			}
		}
	}

	/** Forgets everything about the world that just closed. */
	public void close() {
		forget();
		loadedChunks.clear();
		purge.clear();
	}

	static ResourceKey<Level> dimKey(String id) {
		return ResourceKey.create(Registries.DIMENSION, Identifier.parse(id));
	}

	private static IntArrayTag uuid(UUID id) {
		return new IntArrayTag(UUIDUtil.uuidToIntArray(id));
	}

	private static UUID readUuid(Tag tag) {
		return UUIDUtil.uuidFromIntArray(((IntArrayTag) tag).getAsIntArray());
	}

	private static ListTag ids(Set<UUID> ids) {
		ListTag list = new ListTag();
		ids.forEach(id -> list.add(uuid(id)));
		return list;
	}

	private static void readIds(ListTag list, Set<UUID> into) {
		list.forEach(t -> into.add(readUuid(t)));
	}
}
