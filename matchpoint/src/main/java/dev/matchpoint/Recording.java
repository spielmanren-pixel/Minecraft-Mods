package dev.matchpoint;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * A whole match, or one round of one: every move of everyone, everything that flew around, every block that changed and
 * what it sounded like. {@link Replays} writes it, {@link Playback} shows it.
 */
final class Recording {
	static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** How someone was at one moment. The upper half of the number holds their health, in half hearts, plus one. */
	static final int PRESENT = 1, CROUCH = 2, SWIM = 4, GLIDE = 8, SWING = 16, HURT = 32, SLEEP = 64, UNSEEN = 128, GLOW = 256, BURN = 512, GROUND = 1024, USE = 2048, USE_OFF = 4096, SPIN = 8192;
	/** Numbers per moment: place, turn, how they are. */
	static final int FRAME = 7;
	/** How finely places are kept. Older replays have 64 steps to a block, which shows in slow motion. */
	static final int FINE = 512;

	/** Someone who played, with what makes their skin. */
	record Actor(UUID id, String name, Tag profile) {
	}

	/** What one player did in one round, from the moment they were first there. */
	static final class Track {
		int first;
		/** The color of their name, or -1. */
		int color = -1;
		final IntArrayList frames = new IntArrayList();
		final IntArrayList gearTicks = new IntArrayList();
		final IntArrayList gearSlots = new IntArrayList();
		final List<ItemStack> gearItems = new ArrayList<>();
		/** When they became bigger or smaller, in thousandths. */
		final IntArrayList sizes = new IntArrayList();
		// Only while recording.
		final ItemStack[] last = new ItemStack[SLOTS.length];
		int lastSize = 1000;

		int count() {
			return frames.size() / FRAME;
		}

		/** The frame at tick t, or -1 when there is none. */
		int at(int t) {
			int i = t - first;
			return i < 0 || i >= count() ? -1 : i * FRAME;
		}

		int size(int t) {
			int size = 1000;
			for (int i = 0; i + 1 < sizes.size() && sizes.getInt(i) <= t; i += 2) size = sizes.getInt(i + 1);
			return size;
		}
	}

	/** Anything that isn't a player: an arrow, a dropped sword, TNT, a monster. */
	static final class Thing {
		int first, end = -1;
		CompoundTag tag = new CompoundTag();
		/** What the game wants to know to show it, such as which block is falling. */
		int data;
		/** Only when something changed: the tick, the place, the turn, how it is. */
		final IntArrayList moves = new IntArrayList();
		static final int MOVE = 7;

		int count() {
			return moves.size() / MOVE;
		}

		/** The last move at or before tick t. */
		int at(int t) {
			int low = 0, high = count() - 1;
			while (low < high) {
				int middle = (low + high + 1) >>> 1;
				if (moves.getInt(middle * MOVE) <= t) low = middle;
				else high = middle - 1;
			}
			return low;
		}
	}

	/**
	 * A built map, the way it stood there when everyone came: whole pieces of the world. So it doesn't matter who built it
	 * when, or what stands there by the time someone watches.
	 */
	static final class Scene {
		/** This far to each side, and this far down and up. */
		private static final int WIDE = 112, DOWN = 72, UP = 104;

		/** One piece, 16 blocks each way: the game's own, or what was read from the disk. */
		static final class Part {
			LevelChunkSection real;
			BlockState[] palette;
			/** Which of those each block is. Null when they're all the first one. */
			byte[] cells;
			int[] many;

			BlockState at(int i) {
				if (real != null) return real.getBlockState(i & 15, i >> 8, i >> 4 & 15);
				return palette[cells != null ? cells[i] & 255 : many != null ? many[i] : 0];
			}

			boolean air() {
				return real != null ? real.hasOnlyAir() : palette.length == 1 && palette[0].isAir();
			}

			boolean same(Part other) {
				if (real == null || other.real == null) return false;
				if (real == other.real) return true;
				for (int i = 0; i < 4096; i++) if (at(i) != other.at(i)) return false;
				return true;
			}

			CompoundTag write(java.util.function.ToIntFunction<BlockState> idOf) {
				CompoundTag tag = new CompoundTag();
				Map<BlockState, Integer> own = new LinkedHashMap<>();
				int[] all = new int[4096];
				BlockState last = null;
				for (int i = 0; i < 4096; i++) {
					BlockState now = at(i);
					// Next to a stone there's mostly another one.
					all[i] = now == last ? all[i - 1] : own.computeIfAbsent(now, s -> own.size());
					last = now;
				}
				tag.putIntArray("states", own.keySet().stream().mapToInt(idOf).toArray());
				if (own.size() > 256) tag.putIntArray("many", all);
				else if (own.size() > 1) {
					byte[] small = new byte[4096];
					for (int i = 0; i < 4096; i++) small[i] = (byte) all[i];
					tag.put("cells", new ByteArrayTag(small));
				}
				return tag;
			}

			static Part read(CompoundTag tag, List<BlockState> palette) {
				Part part = new Part();
				part.palette = java.util.Arrays.stream(tag.getIntArray("states").orElse(new int[1])).mapToObj(palette::get).toArray(BlockState[]::new);
				part.cells = tag.getByteArray("cells").filter(c -> c.length == 4096).orElse(null);
				part.many = tag.getIntArray("many").filter(c -> c.length == 4096).orElse(null);
				return part;
			}
		}

		static final class Column {
			final Part[] parts;
			/** Signs, heads and chests, with everything about them. */
			final Long2ObjectOpenHashMap<CompoundTag> extras = new Long2ObjectOpenHashMap<>();

			Column(int parts) {
				this.parts = new Part[parts];
			}

			boolean air() {
				for (Part part : parts) if (!part.air()) return false;
				return true;
			}
		}

		/** The height of the lowest pieces, in pieces, and how many there are above each other. */
		int low, count;
		final Long2ObjectOpenHashMap<Column> columns = new Long2ObjectOpenHashMap<>();

		static Scene of(ServerLevel level, BlockPos middle) {
			Scene scene = new Scene();
			scene.low = Math.max(level.getMinY() >> 4, middle.getY() - DOWN >> 4);
			scene.count = Math.min(level.getMaxY() >> 4, middle.getY() + UP >> 4) - scene.low + 1;
			for (int x = middle.getX() - WIDE >> 4; x <= middle.getX() + WIDE >> 4; x++) for (int z = middle.getZ() - WIDE >> 4; z <= middle.getZ() + WIDE >> 4; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) continue;
				Column column = new Column(scene.count);
				for (int i = 0; i < scene.count; i++) {
					column.parts[i] = new Part();
					column.parts[i].real = chunk.getSection(chunk.getSectionIndexFromSectionY(scene.low + i)).copy();
				}
				for (Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
					int up = (e.getKey().getY() >> 4) - scene.low;
					if (up >= 0 && up < scene.count) column.extras.put(e.getKey().asLong(), e.getValue().saveWithFullMetadata(level.registryAccess()));
				}
				scene.columns.put(chunk.getPos().pack(), column);
			}
			return scene;
		}

		boolean has(BlockPos at) {
			int up = (at.getY() >> 4) - low;
			return up >= 0 && up < count && columns.containsKey(ChunkPos.pack(at));
		}

		/** How many blocks there are. */
		int blocks() {
			int all = 0;
			for (Column column : columns.values()) for (Part part : column.parts) if (!part.air()) for (int i = 0; i < 4096; i++) if (!part.at(i).isAir()) all++;
			return all;
		}

		/**
		 * Most of the ground is the same in every round of a match, so it's only kept once. That takes a moment, but nobody
		 * waits for it: until then there are two of the same.
		 */
		void share(List<Scene> earlier) {
			for (Long2ObjectMap.Entry<Column> e : columns.long2ObjectEntrySet()) for (int i = 0; i < count; i++) {
				Part part = e.getValue().parts[i];
				if (part.air()) continue;
				for (int n = earlier.size() - 1; n >= 0; n--) {
					Scene other = earlier.get(n);
					Column column = other.columns.get(e.getLongKey());
					int at = i + low - other.low;
					if (column == null || at < 0 || at >= other.count || !part.same(column.parts[at])) continue;
					part.real = column.parts[at].real;
					break;
				}
			}
		}

		CompoundTag write(java.util.function.ToIntFunction<Part> number) {
			CompoundTag root = new CompoundTag();
			root.putInt("low", low);
			root.putInt("count", count);
			ListTag all = new ListTag();
			for (Long2ObjectMap.Entry<Column> e : columns.long2ObjectEntrySet()) {
				CompoundTag column = new CompoundTag();
				column.putLong("at", e.getLongKey());
				column.putIntArray("parts", java.util.Arrays.stream(e.getValue().parts).mapToInt(number).toArray());
				column.put("extras", tags(e.getValue().extras));
				all.add(column);
			}
			root.put("columns", all);
			return root;
		}

		/** Null when a part of it is missing. */
		static Scene read(CompoundTag root, List<Part> pieces) {
			Scene scene = new Scene();
			scene.low = root.getIntOr("low", 0);
			scene.count = root.getIntOr("count", 0);
			for (Tag t : root.getListOrEmpty("columns")) {
				CompoundTag tag = (CompoundTag) t;
				int[] parts = tag.getIntArray("parts").orElse(new int[0]);
				if (parts.length != scene.count) return null;
				Column column = new Column(scene.count);
				for (int i = 0; i < parts.length; i++) column.parts[i] = pieces.get(parts[i]);
				untag(tag.getListOrEmpty("extras"), column.extras);
				scene.columns.put(tag.getLongOr("at", 0), column);
			}
			return scene;
		}
	}

	static final class Round {
		int number;
		String goal = "";
		BlockPos center = BlockPos.ZERO;
		int start, fight = -1, end = -1;
		final Map<UUID, Track> tracks = new LinkedHashMap<>();
		/** In the order they appeared. */
		final List<Thing> things = new ArrayList<>();
		/** When someone was knocked out, so the replay can jump straight to it. */
		final IntArrayList knockOuts = new IntArrayList();
		/** The map, when it's a built one. In someone's own world it's null, and what follows is all there is to know. */
		Scene scene;
		/** What every touched block was before this round. */
		final Long2ObjectOpenHashMap<BlockState> baseline = new Long2ObjectOpenHashMap<>();
		final IntArrayList changeTicks = new IntArrayList();
		final LongArrayList changePositions = new LongArrayList();
		final List<BlockState> changeStates = new ArrayList<>();
		/** What was there before each change, so a replay goes back as easily as forward. */
		final List<BlockState> changeBefore = new ArrayList<>();
		/** What a sign says, whose head it is: everything about a block that isn't the block itself. */
		final Long2ObjectOpenHashMap<CompoundTag> extras = new Long2ObjectOpenHashMap<>();
		/** Which map it was, where and how large, and the time of day, so a replay has its colors and its light. */
		String air = "";
		BlockPos airAt = BlockPos.ZERO;
		int airSize;
		long time = -1;

		void change(int tick, long key, BlockState old, BlockState now) {
			if (scene == null) baseline.putIfAbsent(key, old);
			changeTicks.add(tick);
			changePositions.add(key);
			changeStates.add(now);
			changeBefore.add(old);
		}

		/** How many block changes there were up to and including tick t. */
		int changesAt(int t) {
			int low = 0, high = changeTicks.size();
			while (low < high) {
				int middle = (low + high) >>> 1;
				if (changeTicks.getInt(middle) <= t) low = middle + 1;
				else high = middle;
			}
			return low;
		}

		private void changes(CompoundTag from, List<BlockState> palette, boolean old) {
			long[] basePos = from.getLongArray("base_pos").orElse(new long[0]), at = from.getLongArray("change_pos").orElse(new long[0]);
			int[] baseState = from.getIntArray("base_state").orElse(new int[0]), ticks = from.getIntArray("change_t").orElse(new int[0]), states = from.getIntArray("change_state").orElse(new int[0]), before = from.getIntArray("change_before").orElse(new int[0]);
			for (int i = 0; i < Math.min(basePos.length, baseState.length); i++) baseline.put(basePos[i], palette.get(baseState[i]));
			for (int i = 0; i < Math.min(ticks.length, Math.min(at.length, states.length)); i++) {
				BlockState now = palette.get(states[i]);
				if (!old) change(ticks[i], at[i], i < before.length ? palette.get(before[i]) : now, now);
				else if (ticks[i] < start) baseline.put(at[i], now);
				else if (ticks[i] < end) change(ticks[i], at[i], baseline.getOrDefault(at[i], now), now);
			}
			// In those nobody wrote down what was there before, so it's what the last change left.
			if (old) {
				Long2ObjectOpenHashMap<BlockState> now = new Long2ObjectOpenHashMap<>(baseline);
				for (int i = 0; i < changeStates.size(); i++) changeBefore.set(i, now.put(changePositions.getLong(i), changeStates.get(i)));
			}
			untag(from.getListOrEmpty("extras"), extras);
		}

		/** The map is there now, so this is where it begins. What came before was only waiting for it. */
		void begins(int tick, BlockPos middle, Scene map) {
			center = middle;
			scene = map;
			start = tick;
			tracks.clear();
			things.clear();
			knockOuts.clear();
			baseline.clear();
			changeTicks.clear();
			changePositions.clear();
			changeStates.clear();
			changeBefore.clear();
			extras.clear();
		}

		int knockOutsBetween(int from, int to) {
			int n = 0;
			for (int i = 0; i < knockOuts.size(); i++) if (knockOuts.getInt(i) >= from && knockOuts.getInt(i) < to) n++;
			return n;
		}

		int fightOrStart() {
			return fight >= 0 ? fight : start;
		}

		/** A replay starts a moment before the fight, with the countdown. Gathering is still there to go back to. */
		int watchFrom() {
			return fight >= 0 ? Math.max(start, fight - 80) : start;
		}
	}

	String name = "";
	long when;
	ResourceKey<Level> dimension = Level.OVERWORLD;
	int length;
	/** Steps to a block, see {@link #FINE}. */
	double grain = FINE;
	final IntArrayList heardTicks = new IntArrayList();
	final List<Packet<? super ClientGamePacketListener>> heard = new ArrayList<>();
	final List<Round> rounds = new ArrayList<>();
	final Map<UUID, Actor> actors = new LinkedHashMap<>();

	int seconds() {
		return rounds.stream().mapToInt(r -> Math.max(0, r.end - r.start)).sum() / 20;
	}

	String nameOf(UUID id) {
		Actor a = actors.get(id);
		return a == null ? "?" : a.name();
	}

	/** How many blocks changed in all of it. */
	int changes() {
		return rounds.stream().mapToInt(r -> r.changeStates.size()).sum();
	}

	/** The first sound at or after tick t. */
	int heardAt(int t) {
		int low = 0, high = heardTicks.size();
		while (low < high) {
			int middle = (low + high) >>> 1;
			if (heardTicks.getInt(middle) < t) low = middle + 1;
			else high = middle;
		}
		return low;
	}

	// On disk

	CompoundTag write(RegistryAccess registries) {
		var ops = registries.createSerializationContext(NbtOps.INSTANCE);
		CompoundTag root = new CompoundTag();
		root.putInt("version", 3);
		root.putString("name", name);
		root.putLong("when", when);
		root.putString("dim", dimension.identifier().toString());
		root.putInt("length", length);
		root.putInt("grain", (int) grain);
		List<BlockState> palette = new ArrayList<>();
		Map<BlockState, Integer> ids = new HashMap<>();
		java.util.function.ToIntFunction<BlockState> idOf = s -> ids.computeIfAbsent(s, k -> {
			palette.add(k);
			return palette.size() - 1;
		});
		// Every piece of a map once, even when it's in all of the rounds. Of nothing but air there's only one.
		ListTag pieces = new ListTag();
		Map<Object, Integer> numbers = new IdentityHashMap<>();
		java.util.function.ToIntFunction<Scene.Part> number = part -> {
			Object what = part.air() ? pieces : part.real != null ? part.real : part;
			Integer known = numbers.get(what);
			if (known != null) return known;
			numbers.put(what, pieces.size());
			pieces.add(part.write(idOf));
			return pieces.size() - 1;
		};
		writeHeard(root, registries);
		ListTag actorTags = new ListTag();
		for (Actor a : actors.values()) {
			CompoundTag t = new CompoundTag();
			t.put("id", uuid(a.id()));
			t.putString("name", a.name());
			t.put("profile", a.profile().copy());
			actorTags.add(t);
		}
		root.put("actors", actorTags);
		ListTag roundTags = new ListTag();
		for (Round round : rounds) {
			CompoundTag t = new CompoundTag();
			t.putInt("number", round.number);
			t.putString("goal", round.goal);
			t.putLong("center", round.center.asLong());
			t.putInt("start", round.start);
			t.putInt("fight", round.fight);
			t.putInt("end", round.end);
			t.put("knockOuts", new IntArrayTag(round.knockOuts.toIntArray()));
			t.putString("air", round.air);
			t.putLong("air_at", round.airAt.asLong());
			t.putInt("air_size", round.airSize);
			t.putLong("time", round.time);
			if (round.scene != null) t.put("scene", round.scene.write(number));
			long[] basePos = new long[round.baseline.size()];
			int[] baseState = new int[basePos.length];
			int b = 0;
			for (Long2ObjectMap.Entry<BlockState> e : round.baseline.long2ObjectEntrySet()) {
				basePos[b] = e.getLongKey();
				baseState[b++] = idOf.applyAsInt(e.getValue());
			}
			t.putLongArray("base_pos", basePos);
			t.putIntArray("base_state", baseState);
			t.putIntArray("change_t", round.changeTicks.toIntArray());
			t.putLongArray("change_pos", round.changePositions.toLongArray());
			t.putIntArray("change_state", round.changeStates.stream().mapToInt(idOf).toArray());
			t.putIntArray("change_before", round.changeBefore.stream().mapToInt(idOf).toArray());
			t.put("extras", tags(round.extras));
			ListTag things = new ListTag();
			for (Thing thing : round.things) {
				CompoundTag tt = new CompoundTag();
				tt.putInt("first", thing.first);
				tt.putInt("end", thing.end);
				tt.putInt("data", thing.data);
				tt.put("tag", thing.tag.copy());
				tt.putIntArray("moves", thing.moves.toIntArray());
				things.add(tt);
			}
			t.put("things", things);
			ListTag tracks = new ListTag();
			for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) {
				Track track = e.getValue();
				CompoundTag tt = new CompoundTag();
				tt.put("id", uuid(e.getKey()));
				tt.putInt("first", track.first);
				tt.putInt("color", track.color);
				tt.putIntArray("sizes", track.sizes.toIntArray());
				tt.putIntArray("frames", track.frames.toIntArray());
				tt.putIntArray("gear_t", track.gearTicks.toIntArray());
				tt.putIntArray("gear_slot", track.gearSlots.toIntArray());
				ListTag items = new ListTag();
				for (ItemStack stack : track.gearItems) {
					Tag item = stack.isEmpty() ? new CompoundTag() : ItemStack.CODEC.encodeStart(ops, stack).result().orElse(new CompoundTag());
					items.add(item);
				}
				tt.put("gear", items);
				tracks.add(tt);
			}
			t.put("tracks", tracks);
			roundTags.add(t);
		}
		root.put("rounds", roundTags);
		root.put("pieces", pieces);
		// Last, because everything before it may have added to it.
		ListTag paletteTag = new ListTag();
		for (BlockState s : palette) paletteTag.add(NbtUtils.writeBlockState(s));
		root.put("palette", paletteTag);
		return root;
	}

	private static ListTag tags(Long2ObjectOpenHashMap<CompoundTag> extras) {
		ListTag all = new ListTag();
		for (Long2ObjectMap.Entry<CompoundTag> e : extras.long2ObjectEntrySet()) {
			CompoundTag t = new CompoundTag();
			t.putLong("at", e.getLongKey());
			t.put("tag", e.getValue().copy());
			all.add(t);
		}
		return all;
	}

	private static void untag(ListTag tags, Long2ObjectOpenHashMap<CompoundTag> into) {
		for (Tag t : tags) if (t instanceof CompoundTag e) into.put(e.getLongOr("at", 0), e.getCompoundOrEmpty("tag"));
	}

	/** Sounds are kept the way they'd go over the network, all of them in one long row. */
	private void writeHeard(CompoundTag root, RegistryAccess registries) {
		RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
		IntArrayList when = new IntArrayList(), kinds = new IntArrayList();
		try {
			for (int i = 0; i < heard.size(); i++) {
				int kind;
				if (heard.get(i) instanceof ClientboundSoundPacket sound) {
					ClientboundSoundPacket.STREAM_CODEC.encode(out, sound);
					kind = 0;
				} else if (heard.get(i) instanceof ClientboundLevelEventPacket event) {
					ClientboundLevelEventPacket.STREAM_CODEC.encode(out, event);
					kind = 1;
				} else if (heard.get(i) instanceof ClientboundLevelParticlesPacket sparks) {
					ClientboundLevelParticlesPacket.STREAM_CODEC.encode(out, sparks);
					kind = 2;
				} else continue;
				when.add(heardTicks.getInt(i));
				kinds.add(kind);
			}
			byte[] all = new byte[out.readableBytes()];
			out.readBytes(all);
			root.putIntArray("heard_t", when.toIntArray());
			root.putIntArray("heard_kind", kinds.toIntArray());
			root.put("heard", new ByteArrayTag(all));
		} catch (RuntimeException e) {
			Matchpoint.LOGGER.warn("Matchpoint replay: saved without its sounds", e);
		} finally {
			out.release();
		}
	}

	private void readHeard(CompoundTag root, RegistryAccess registries) {
		int[] when = root.getIntArray("heard_t").orElse(new int[0]), kinds = root.getIntArray("heard_kind").orElse(new int[0]);
		byte[] all = root.getByteArray("heard").orElse(new byte[0]);
		RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(all), registries);
		try {
			for (int i = 0; i < Math.min(when.length, kinds.length); i++) {
				Packet<? super ClientGamePacketListener> packet = switch (kinds[i]) {
					case 0 -> ClientboundSoundPacket.STREAM_CODEC.decode(in);
					case 1 -> ClientboundLevelEventPacket.STREAM_CODEC.decode(in);
					default -> ClientboundLevelParticlesPacket.STREAM_CODEC.decode(in);
				};
				heardTicks.add(when[i]);
				heard.add(packet);
			}
		} catch (RuntimeException e) {
			// From another version of the game. Everything else is still there.
			Matchpoint.LOGGER.warn("Matchpoint replay: some of its sounds can't be read any more");
		} finally {
			in.release();
		}
	}

	private static IntArrayTag uuid(UUID id) {
		return new IntArrayTag(UUIDUtil.uuidToIntArray(id));
	}

	private static UUID uuid(CompoundTag tag, String key) {
		return UUIDUtil.uuidFromIntArray(tag.getIntArray(key).filter(a -> a.length == 4).orElse(new int[4]));
	}

	/** Null when it's damaged. */
	static Recording read(CompoundTag root, RegistryAccess registries, String id) {
		var ops = registries.createSerializationContext(NbtOps.INSTANCE);
		Recording r = new Recording();
		r.name = root.getStringOr("name", id);
		r.when = root.getLongOr("when", 0);
		r.dimension = ResourceKey.create(Registries.DIMENSION, Identifier.parse(root.getStringOr("dim", "minecraft:overworld")));
		r.length = root.getIntOr("length", 0);
		r.grain = Math.max(1, root.getIntOr("grain", 64));
		List<BlockState> palette = new ArrayList<>();
		for (Tag t : root.getListOrEmpty("palette")) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) t));
		List<Scene.Part> pieces = new ArrayList<>();
		for (Tag t : root.getListOrEmpty("pieces")) pieces.add(Scene.Part.read((CompoundTag) t, palette));
		r.readHeard(root, registries);
		for (Tag t : root.getListOrEmpty("actors")) {
			CompoundTag a = (CompoundTag) t;
			UUID uuid = uuid(a, "id");
			r.actors.put(uuid, new Actor(uuid, a.getStringOr("name", "?"), a.get("profile") == null ? new CompoundTag() : a.get("profile")));
		}
		for (Tag t : root.getListOrEmpty("rounds")) {
			CompoundTag rt = (CompoundTag) t;
			Round round = new Round();
			round.number = rt.getIntOr("number", 1);
			round.goal = rt.getStringOr("goal", "");
			round.center = BlockPos.of(rt.getLongOr("center", 0));
			round.start = rt.getIntOr("start", 0);
			round.fight = rt.getIntOr("fight", -1);
			round.end = rt.getIntOr("end", 0);
			for (int ko : rt.getIntArray("knockOuts").orElse(new int[0])) round.knockOuts.add(ko);
			if (round.end <= round.start) continue;
			// Older ones have the blocks of the whole match in one list.
			boolean old = root.getIntOr("version", 2) < 3;
			CompoundTag from = old ? root : rt;
			round.air = from.getStringOr("air", "");
			round.airAt = BlockPos.of(from.getLongOr("air_at", 0));
			round.airSize = from.getIntOr("air_size", 40);
			round.time = rt.getLongOr("time", -1);
			if (rt.get("scene") instanceof CompoundTag scene && (round.scene = Scene.read(scene, pieces)) == null) return null;
			round.changes(from, palette, old);
			for (Tag tt : rt.getListOrEmpty("things")) {
				if (!(tt instanceof CompoundTag c)) continue;
				Thing thing = new Thing();
				thing.first = c.getIntOr("first", 0);
				thing.end = c.getIntOr("end", round.end);
				thing.data = c.getIntOr("data", 0);
				thing.tag = c.getCompoundOrEmpty("tag").copy();
				thing.moves.addElements(0, c.getIntArray("moves").orElse(new int[0]));
				if (thing.moves.isEmpty() || thing.moves.size() % Thing.MOVE != 0) continue;
				round.things.add(thing);
			}
			for (Tag tt : rt.getListOrEmpty("tracks")) {
				CompoundTag c = (CompoundTag) tt;
				Track track = new Track();
				track.first = c.getIntOr("first", 0);
				track.color = c.getIntOr("color", -1);
				track.sizes.addElements(0, c.getIntArray("sizes").orElse(new int[0]));
				track.frames.addElements(0, c.getIntArray("frames").orElse(new int[0]));
				track.gearTicks.addElements(0, c.getIntArray("gear_t").orElse(new int[0]));
				track.gearSlots.addElements(0, c.getIntArray("gear_slot").orElse(new int[0]));
				for (Tag item : c.getListOrEmpty("gear")) track.gearItems.add(item instanceof CompoundTag ct2 && ct2.isEmpty() ? ItemStack.EMPTY : ItemStack.CODEC.parse(ops, item).result().orElse(ItemStack.EMPTY));
				// A damaged file is refused here, instead of failing while it plays.
				if (track.frames.size() % FRAME != 0 || track.gearTicks.size() != track.gearSlots.size() || track.gearTicks.size() != track.gearItems.size()) return null;
				for (int g = 0; g < track.gearSlots.size(); g++) if (track.gearSlots.getInt(g) < 0 || track.gearSlots.getInt(g) >= SLOTS.length) return null;
				round.tracks.put(uuid(c, "id"), track);
			}
			r.rounds.add(round);
		}
		return r.rounds.isEmpty() ? null : r;
	}
}
