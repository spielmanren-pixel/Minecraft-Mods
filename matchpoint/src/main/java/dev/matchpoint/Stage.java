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
import java.util.Iterator;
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
 * The world as it was in one round, for those who watch a replay. Every part of it that was different is a full copy, with
 * its own light, and goes to a watcher's game as one piece, exactly the way the real world does. So nothing is ever
 * missing, nothing pops up block by block, and the real world never changes.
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
		/** A piece of a map that was built. It never has anything to do with what's there now. */
		final boolean map;
		boolean lit, stale = true;
		ClientboundLevelChunkWithLightPacket ready;

		Copy(LevelChunk chunk, long key, boolean map) {
			this.chunk = chunk;
			this.map = map;
			x = ChunkPos.getX(key);
			z = ChunkPos.getZ(key);
		}

		boolean whole() {
			return map || touched.size() > WHOLE;
		}

		boolean different() {
			return map || !touched.isEmpty();
		}
	}

	private final ServerLevel level;
	private final Air air;
	private final Recording.Round round;
	/** How many of the round's block changes are in it. */
	private int applied;
	/** Parts of the world to copy first, and then the blocks that are different at the start. */
	private final LongIterator chunks;
	private Iterator<Long2ObjectMap.Entry<BlockState>> first;
	private final Long2ObjectOpenHashMap<Copy> copies = new Long2ObjectOpenHashMap<>();
	private final LevelLightEngine light;
	/** Whole chunks each watcher still has to get. */
	private final Map<UUID, LongArrayList> waiting = new HashMap<>();
	/** Places the real world changed in the meantime. Shown again as they should be, once that has gone out. */
	private final LongOpenHashSet disturbed = new LongOpenHashSet();
	private int disturbedIn;
	private boolean shown;

	/** @param t the moment it shows first */
	Stage(ServerLevel level, Recording.Round round, Air air, int t) {
		this.air = air;
		this.level = level;
		this.round = round;
		Long2ObjectOpenHashMap<BlockState> then = new Long2ObjectOpenHashMap<>(round.baseline);
		applied = round.changesAt(t);
		for (int i = 0; i < applied; i++) then.put(round.changePositions.getLong(i), round.changeStates.get(i));
		first = then.long2ObjectEntrySet().iterator();
		LongOpenHashSet places = new LongOpenHashSet();
		if (round.scene != null) places.addAll(round.scene.columns.keySet());
		for (LongIterator i = then.keySet().iterator(); i.hasNext();) places.add(chunkOf(i.nextLong()));
		chunks = places.iterator();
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
		Recording.Scene scene = round.scene;
		Recording.Scene.Column column = scene == null ? null : scene.columns.get(key);
		int low = scene == null ? 0 : real.getSectionIndexFromSectionY(scene.low), high = column == null ? low : low + scene.count;
		for (int i = 0; i < from.length; i++) {
			Recording.Scene.Part part = i >= low && i < high ? column.parts[i - low] : null;
			to[i] = part == null || part.air() && from[i].hasOnlyAir() ? from[i].copy() : piece(part, from[i]);
		}
		for (Map.Entry<BlockPos, BlockEntity> e : real.getBlockEntities().entrySet()) {
			int up = real.getSectionIndex(e.getKey().getY());
			BlockState state = real.getBlockState(e.getKey());
			if (state.hasBlockEntity() && (up < low || up >= high)) put(chunk, e.getKey(), state, e.getValue().saveWithFullMetadata(level.registryAccess()));
		}
		if (column != null) for (Long2ObjectMap.Entry<CompoundTag> e : column.extras.long2ObjectEntrySet()) {
			BlockPos at = BlockPos.of(e.getLongKey());
			BlockState state = chunk.getBlockState(at);
			if (state.hasBlockEntity()) put(chunk, at, state, e.getValue());
		}
		copy = new Copy(chunk, key, column != null);
		copies.put(key, copy);
		return copy;
	}

	/** A piece of the map. One from the disk becomes a real one the first time, because the other rounds have it too. */
	private static LevelChunkSection piece(Recording.Scene.Part part, LevelChunkSection real) {
		if (part.real != null && !part.air()) return part.real.copy();
		LevelChunkSection made = real.copy();
		for (int k = 0; k < 4096; k++) made.setBlockState(k & 15, k >> 8, k >> 4 & 15, part.at(k), false);
		if (part.air()) return made;
		part.real = made;
		return made.copy();
	}

	/** Copies a part of the world ahead of time. Where a map had nothing but air, and there still is nothing else, the real one will do. */
	private void load(long chunk) {
		Recording.Scene.Column column = round.scene == null ? null : round.scene.columns.get(chunk);
		if (column != null && column.air()) {
			LevelChunk real = level.getChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
			int low = real.getSectionIndexFromSectionY(round.scene.low);
			boolean nothing = true;
			for (int i = low; i < low + round.scene.count; i++) nothing &= real.getSection(i).hasOnlyAir();
			if (nothing) return;
		}
		copy(BlockPos.asLong(ChunkPos.getX(chunk) << 4, 0, ChunkPos.getZ(chunk) << 4));
	}

	/** Makes everything ready, a little every tick. True once it can be shown. */
	boolean ready(long until) {
		while (chunks.hasNext()) {
			load(chunks.nextLong());
			if (System.nanoTime() > until) return false;
		}
		if (first != null) {
			for (int n = 0; first.hasNext(); n++) {
				if ((n & 255) == 255 && System.nanoTime() > until) return false;
				Long2ObjectMap.Entry<BlockState> e = first.next();
				set(e.getLongKey(), e.getValue());
			}
			first = null;
		}
		return work(until);
	}

	/** Changes the blocks to how they were at tick t, forward or back. False when that takes longer than there's time for. */
	boolean to(int t, long until) {
		int n = 0;
		while (applied < round.changeTicks.size() && round.changeTicks.getInt(applied) <= t) {
			set(round.changePositions.getLong(applied), round.changeStates.get(applied));
			applied++;
			if ((++n & 255) == 0 && System.nanoTime() > until) return false;
		}
		while (applied > 0 && round.changeTicks.getInt(applied - 1) > t) {
			applied--;
			set(round.changePositions.getLong(applied), round.changeBefore.get(applied));
			if ((++n & 255) == 0 && System.nanoTime() > until) return false;
		}
		return true;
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
	private void set(long key, BlockState state) {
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
		if (state.hasBlockEntity()) put(copy.chunk, pos, state, more(key));
		if (!copy.lit) return;
		if (empty != section.hasOnlyAir()) light.updateSectionStatus(SectionPos.of(pos), section.hasOnlyAir());
		copy.chunk.getSkyLightSources().update(copy.chunk, x & 15, y, z & 15);
		light.checkBlock(pos);
	}

	/** Everything else there is to know about a sign, a head or a chest. */
	private CompoundTag more(long key) {
		CompoundTag more = round.extras.get(key);
		if (more != null || round.scene == null) return more;
		Recording.Scene.Column column = round.scene.columns.get(chunkOf(key));
		return column == null ? null : column.extras.get(key);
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
	private boolean work(long until) {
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
		for (Long2ObjectMap.Entry<Copy> e : copies.long2ObjectEntrySet()) if (e.getValue().different() && has(p, e.getValue())) mine.add(e.getLongKey());
		if (mine.isEmpty()) return;
		int px = p.getBlockX() >> 4, pz = p.getBlockZ() >> 4;
		List<Long> sorted = new ArrayList<>(mine);
		// Furthest first, because they're taken from the end.
		sorted.sort(Comparator.comparingInt((Long c) -> -Math.max(Math.abs(ChunkPos.getX(c) - px), Math.abs(ChunkPos.getZ(c) - pz))));
		waiting.put(p.getUUID(), new LongArrayList(sorted));
	}

	/** Whether someone still has to get a part of it. */
	boolean sends() {
		return !waiting.isEmpty();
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
		if (copy == null || !copy.different()) return false;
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

	/**
	 * The real world again, for one watcher.
	 *
	 * @param next what they see from now on, or null. It brings its own pieces, so those don't have to be the real ones in between
	 */
	void restore(ServerPlayer p, Stage next) {
		waiting.remove(p.getUUID());
		if (!shown || p.level() != level) return;
		for (Long2ObjectMap.Entry<Copy> e : copies.long2ObjectEntrySet()) {
			Copy copy = e.getValue();
			if (!copy.different() || !has(p, copy)) continue;
			Copy other = next == null ? null : next.copies.get(e.getLongKey());
			if (other != null && other.whole()) continue;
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
			if (copy.map) blocks += 256;
		}
		return new int[] {copies.size(), whole, blocks};
	}

	/** Places that were ever different, a few of them. */
	Set<BlockPos> some(int count) {
		Set<BlockPos> some = new HashSet<>();
		for (Copy copy : copies.values()) {
			int n = 0;
			for (LongIterator it = copy.touched.iterator(); it.hasNext() && n++ < 3 && some.size() < count;) some.add(BlockPos.of(it.nextLong()));
			for (int i = 0; copy.map && i < 24 && some.size() < count; i++) some.add(new BlockPos((copy.x << 4) + i * 5 % 16, round.center.getY() - 2 + i / 2, (copy.z << 4) + i * 11 % 16));
		}
		return some;
	}
}
