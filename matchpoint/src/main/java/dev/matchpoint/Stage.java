package dev.matchpoint;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;

/**
 * The world as it was, for those who watch a replay. Every part of it that ever changed is a full copy, with its own
 * light, and goes to a watcher's game as one piece, exactly the way the real world does. So nothing is ever missing,
 * nothing pops up block by block, and the real world never changes.
 */
final class Stage {
	/** More changed blocks than this in one chunk, and the whole chunk goes at once. */
	private static final int WHOLE = 600;
	/** Whole chunks a watcher gets each tick, nearest first. */
	private static final int PER_TICK = 10;

	private static final class Copy {
		final LevelChunk chunk;
		/** Every place that isn't, or wasn't, the way it is in the real world. */
		final LongOpenHashSet touched = new LongOpenHashSet();
		/** What changed since the last time this went out. */
		final LongOpenHashSet pending = new LongOpenHashSet();
		final int x, z;
		boolean lit, stale = true;
		ClientboundLevelChunkWithLightPacket ready;

		Copy(LevelChunk chunk, long key) {
			this.chunk = chunk;
			x = ChunkPos.getX(key);
			z = ChunkPos.getZ(key);
		}

		boolean whole() {
			return touched.size() > WHOLE;
		}
	}

	private final ServerLevel level;
	private final Air air;
	/** What signs say and whose heads are whose, by place. */
	private final Long2ObjectMap<CompoundTag> extras;
	private final Long2ObjectOpenHashMap<Copy> copies = new Long2ObjectOpenHashMap<>();
	private final LevelLightEngine light;
	/** Whole chunks each watcher still has to get. */
	private final Map<UUID, LongArrayList> waiting = new HashMap<>();
	/** Places the real world changed in the meantime. Shown again as they should be, once that has gone out. */
	private final LongOpenHashSet disturbed = new LongOpenHashSet();
	private int disturbedIn;
	private boolean shown;

	Stage(ServerLevel level, Long2ObjectMap<CompoundTag> extras, Air air) {
		this.air = air;
		this.level = level;
		this.extras = extras;
		light = new LevelLightEngine(new LightChunkGetter() {
			@Override
			public LightChunk getChunkForLighting(int x, int z) {
				Copy copy = copies.get(ChunkPos.pack(new BlockPos(x << 4, 0, z << 4)));
				return copy != null ? copy.chunk : null;
			}

			@Override
			public BlockGetter getLevel() {
				return level;
			}
		}, true, level.dimensionType().hasSkyLight());
	}

	private static long chunkOf(long pos) {
		return ChunkPos.pack(BlockPos.of(pos));
	}

	/** The part of the world a place is in, as a copy that can be changed. Null when the world has nothing there. */
	private Copy copy(long pos) {
		long key = chunkOf(pos);
		Copy copy = copies.get(key);
		if (copy != null) return copy;
		LevelChunk real = level.getChunk(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
		LevelChunk chunk = new LevelChunk(level, real.getPos());
		LevelChunkSection[] from = real.getSections(), to = chunk.getSections();
		for (int i = 0; i < from.length; i++) to[i] = from[i].copy();
		for (Map.Entry<BlockPos, BlockEntity> e : real.getBlockEntities().entrySet()) {
			BlockState state = real.getBlockState(e.getKey());
			if (state.hasBlockEntity()) put(chunk, e.getKey(), state, e.getValue().saveWithFullMetadata(level.registryAccess()));
		}
		copy = new Copy(chunk, key);
		copies.put(key, copy);
		return copy;
	}

	/** Copies a part of the world ahead of time. */
	void load(long chunk) {
		copy(BlockPos.asLong(ChunkPos.getX(chunk) << 4, 0, ChunkPos.getZ(chunk) << 4));
	}

	private void put(LevelChunk chunk, BlockPos pos, BlockState state, CompoundTag more) {
		BlockEntity made = null;
		if (more != null) {
			CompoundTag tag = more.copy();
			tag.putInt("x", pos.getX());
			tag.putInt("y", pos.getY());
			tag.putInt("z", pos.getZ());
			made = BlockEntity.loadStatic(pos, state, tag, level.registryAccess());
		}
		if (made == null && state.getBlock() instanceof EntityBlock block) made = block.newBlockEntity(pos, state);
		if (made != null) chunk.setBlockEntity(made);
	}

	/** Changes a block here, and nowhere else. */
	void set(long key, BlockState state) {
		Copy copy = copy(key);
		int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key), at = copy.chunk.getSectionIndex(y);
		if (at < 0 || at >= copy.chunk.getSectionsCount()) return;
		LevelChunkSection section = copy.chunk.getSection(at);
		boolean empty = section.hasOnlyAir();
		BlockState old = section.setBlockState(x & 15, y & 15, z & 15, state, false);
		if (old == state) return;
		copy.touched.add(key);
		copy.stale = true;
		if (shown) copy.pending.add(key);
		BlockPos pos = BlockPos.of(key);
		if (old.hasBlockEntity()) copy.chunk.getBlockEntities().remove(pos);
		if (state.hasBlockEntity()) put(copy.chunk, pos, state, extras.get(key));
		if (!copy.lit) return;
		if (empty != section.hasOnlyAir()) light.updateSectionStatus(SectionPos.of(pos), section.hasOnlyAir());
		copy.chunk.getSkyLightSources().update(copy.chunk, x & 15, y, z & 15);
		light.checkBlock(pos);
	}

	/** What's there in the replay. */
	BlockState at(BlockPos pos) {
		Copy copy = copies.get(ChunkPos.pack(pos));
		return copy != null ? copy.chunk.getBlockState(pos) : level.getBlockState(pos);
	}

	// Light

	private void light(Copy copy) {
		if (copy.lit) return;
		copy.lit = true;
		LevelChunk chunk = copy.chunk;
		chunk.initializeLightSources();
		ChunkPos at = chunk.getPos();
		for (int i = 0; i < chunk.getSectionsCount(); i++) if (!chunk.getSection(i).hasOnlyAir()) light.updateSectionStatus(SectionPos.of(at, chunk.getSectionYFromSectionIndex(i)), false);
		light.propagateLightSources(at);
	}

	/** Everything that takes a moment is done here, a little at a time, before anyone sees it. True once it's all ready. */
	boolean work(long until) {
		for (Copy copy : copies.values()) {
			if (copy.lit || !copy.whole()) continue;
			light(copy);
			light.runLightUpdates();
			if (System.nanoTime() > until) return false;
		}
		return true;
	}

	private ClientboundLevelChunkWithLightPacket whole(Copy copy) {
		if (copy.ready != null && !copy.stale) return copy.ready;
		light(copy);
		while (light.hasLightWork()) light.runLightUpdates();
		Heightmap.primeHeightmaps(copy.chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
		copy.stale = false;
		return copy.ready = new ClientboundLevelChunkWithLightPacket(copy.chunk, light, null, null);
	}

	// To the watchers

	/** From now on, every change goes out. */
	void show(Collection<ServerPlayer> watchers) {
		shown = true;
		for (ServerPlayer p : watchers) greet(p);
	}

	/** Someone who has some of these chunks already gets them the way they were. */
	void greet(ServerPlayer p) {
		if (!shown || p.level() != level) return;
		LongArrayList mine = new LongArrayList();
		for (Long2ObjectMap.Entry<Copy> e : copies.long2ObjectEntrySet()) if (!e.getValue().touched.isEmpty() && has(p, e.getValue())) mine.add(e.getLongKey());
		if (mine.isEmpty()) return;
		int px = p.getBlockX() >> 4, pz = p.getBlockZ() >> 4;
		List<Long> sorted = new ArrayList<>(mine);
		// Furthest first, because they're taken from the end.
		sorted.sort(Comparator.comparingInt((Long c) -> -Math.max(Math.abs(ChunkPos.getX(c) - px), Math.abs(ChunkPos.getZ(c) - pz))));
		waiting.put(p.getUUID(), new LongArrayList(sorted));
	}

	void forget(ServerPlayer p) {
		waiting.remove(p.getUUID());
	}

	private static boolean has(ServerPlayer p, Copy copy) {
		return Game.hasChunk(p, copy.x, copy.z);
	}

	/**
	 * The game is about to give someone a chunk of the real world. Whoever watches gets the one from back then instead.
	 * True when that has happened.
	 */
	boolean instead(ServerPlayer p, LevelChunk real) {
		if (!shown) return false;
		Copy copy = copies.get(real.getPos().pack());
		if (copy == null || copy.touched.isEmpty()) return false;
		LongArrayList mine = waiting.get(p.getUUID());
		if (mine != null) mine.rem(real.getPos().pack());
		if (copy.whole()) {
			p.connection.send(whole(copy));
			air.sent(p, level, copy.x, copy.z);
		} else {
			p.connection.send(new ClientboundLevelChunkWithLightPacket(real, level.getLightEngine(), null, null));
			air.sent(p, level, copy.x, copy.z);
			for (Packet<? super ClientGamePacketListener> packet : pieces(copy.chunk, copy.touched)) p.connection.send(packet);
		}
		return true;
	}

	/** Some blocks of a chunk, in as few messages as possible. */
	private List<Packet<? super ClientGamePacketListener>> pieces(LevelChunk chunk, LongOpenHashSet places) {
		List<Packet<? super ClientGamePacketListener>> all = new ArrayList<>();
		Map<Integer, ShortOpenHashSet> sections = new HashMap<>();
		for (LongIterator it = places.iterator(); it.hasNext();) {
			long key = it.nextLong();
			sections.computeIfAbsent(BlockPos.getY(key) >> 4, k -> new ShortOpenHashSet()).add(SectionPos.sectionRelativePos(BlockPos.of(key)));
		}
		for (Map.Entry<Integer, ShortOpenHashSet> e : sections.entrySet()) {
			int at = chunk.getSectionIndexFromSectionY(e.getKey());
			if (at < 0 || at >= chunk.getSectionsCount()) continue;
			SectionPos where = SectionPos.of(chunk.getPos(), e.getKey());
			if (e.getValue().size() == 1) {
				BlockPos pos = where.relativeToBlockPos(e.getValue().iterator().nextShort());
				all.add(new ClientboundBlockUpdatePacket(pos, chunk.getBlockState(pos)));
			} else {
				all.add(new ClientboundSectionBlocksUpdatePacket(where, e.getValue(), chunk.getSection(at)));
			}
		}
		return all;
	}

	/** Called every tick: sends what changed, to whoever can see it. */
	void flush(Collection<ServerPlayer> watchers) {
		if (!shown) return;
		if (!disturbed.isEmpty() && --disturbedIn <= 0) {
			for (LongIterator it = disturbed.iterator(); it.hasNext();) {
				long key = it.nextLong();
				Copy copy = copies.get(chunkOf(key));
				if (copy != null) copy.pending.add(key);
			}
			disturbed.clear();
		}
		for (ServerPlayer p : watchers) {
			LongArrayList mine = waiting.get(p.getUUID());
			for (int i = 0; mine != null && i < PER_TICK && !mine.isEmpty(); i++) {
				Copy copy = copies.get(mine.removeLong(mine.size() - 1));
				if (copy == null || p.level() != level || !has(p, copy)) continue;
				if (copy.whole()) {
					p.connection.send(whole(copy));
					air.sent(p, level, copy.x, copy.z);
				} else for (Packet<? super ClientGamePacketListener> packet : pieces(copy.chunk, copy.touched)) p.connection.send(packet);
			}
			if (mine != null && mine.isEmpty()) waiting.remove(p.getUUID());
		}
		for (Long2ObjectMap.Entry<Copy> e : copies.long2ObjectEntrySet()) {
			Copy copy = e.getValue();
			if (copy.pending.isEmpty()) continue;
			boolean whole = copy.pending.size() > WHOLE;
			List<Packet<? super ClientGamePacketListener>> packets = whole ? null : pieces(copy.chunk, copy.pending);
			for (ServerPlayer p : watchers) {
				LongArrayList mine = waiting.get(p.getUUID());
				if (p.level() != level || !has(p, copy) || mine != null && mine.contains(e.getLongKey())) continue;
				if (whole) waiting.computeIfAbsent(p.getUUID(), k -> new LongArrayList()).add(0, e.getLongKey());
				else for (Packet<? super ClientGamePacketListener> packet : packets) p.connection.send(packet);
			}
			copy.pending.clear();
		}
	}

	/** Something changed in the real world, such as water that still flows. Watchers shouldn't see that. */
	void disturbed(BlockPos pos) {
		if (!shown || !copies.containsKey(ChunkPos.pack(pos))) return;
		copy(pos.asLong()).touched.add(pos.asLong());
		disturbed.add(pos.asLong());
		disturbedIn = 2;
	}

	/** The real world again, for one watcher. */
	void restore(ServerPlayer p) {
		waiting.remove(p.getUUID());
		if (!shown || p.level() != level) return;
		for (Copy copy : copies.values()) {
			if (copy.touched.isEmpty() || !has(p, copy)) continue;
			LevelChunk real = level.getChunkSource().getChunkNow(copy.x, copy.z);
			if (real == null) continue;
			if (copy.whole()) {
				p.connection.send(new ClientboundLevelChunkWithLightPacket(real, level.getLightEngine(), null, null));
				air.sent(p, level, copy.x, copy.z);
				continue;
			}
			for (Packet<? super ClientGamePacketListener> packet : pieces(real, copy.touched)) p.connection.send(packet);
			for (LongIterator it = copy.touched.iterator(); it.hasNext();) {
				BlockEntity block = real.getBlockEntity(BlockPos.of(it.nextLong()));
				if (block != null && block.getUpdatePacket() != null) p.connection.send(block.getUpdatePacket());
			}
		}
	}

	void gone() {
		shown = false;
	}

	// For the tests

	/** How many chunks are copies, how many of those go as a whole, and how many blocks are different. */
	int[] size() {
		int whole = 0, blocks = 0;
		for (Copy copy : copies.values()) {
			if (copy.whole()) whole++;
			blocks += copy.touched.size();
		}
		return new int[] {copies.size(), whole, blocks};
	}

	/** Places that were ever different, a few of them. */
	Set<BlockPos> some(int count) {
		Set<BlockPos> some = new HashSet<>();
		for (Copy copy : copies.values()) {
			int n = 0;
			for (LongIterator it = copy.touched.iterator(); it.hasNext() && n++ < 3 && some.size() < count;) some.add(BlockPos.of(it.nextLong()));
		}
		return some;
	}
}
