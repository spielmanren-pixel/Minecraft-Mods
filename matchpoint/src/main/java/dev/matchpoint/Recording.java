package dev.matchpoint;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.HashMap;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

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

	/** Someone took someone else out. The points say how much of a show it was. */
	record Mark(int tick, UUID by, String name, UUID star) {
	}

	record Moment(int tick, UUID by, UUID victim, int points, String how) {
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
		/** Who took out whom, and how well, for the play of the game. */
		final List<Moment> moments = new ArrayList<>();
		/** What people wanted to see again. */
		final List<Mark> marks = new ArrayList<>();

		/** The last knock-out before tick t, or -1. */
		int knockOutBefore(int t) {
			for (int i = knockOuts.size() - 1; i >= 0; i--) if (knockOuts.getInt(i) < t) return knockOuts.getInt(i);
			return -1;
		}

		/** The next knock-out after tick t, or -1. */
		int knockOutAfter(int t) {
			for (int i = 0; i < knockOuts.size(); i++) if (knockOuts.getInt(i) > t) return knockOuts.getInt(i);
			return -1;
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
	/** Which map it was, where and how large, so a replay has its colors. */
	String air = "";
	BlockPos airAt = BlockPos.ZERO;
	int airSize;
	/** Steps to a block, see {@link #FINE}. */
	double grain = FINE;
	/** What every touched block was before the recording started. */
	final Long2ObjectOpenHashMap<BlockState> baseline = new Long2ObjectOpenHashMap<>();
	final IntArrayList changeTicks = new IntArrayList();
	final LongArrayList changePositions = new LongArrayList();
	final List<BlockState> changeStates = new ArrayList<>();
	/** What was there before each change, so a replay goes back as easily as forward. */
	final List<BlockState> changeBefore = new ArrayList<>();
	/** What a sign says, whose head it is: everything about a block that isn't the block itself. */
	final Long2ObjectOpenHashMap<CompoundTag> extras = new Long2ObjectOpenHashMap<>();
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

	Recording named(String name) {
		Recording r = part(-1);
		r.name = name;
		return r;
	}

	/** One round on its own, starting with the blocks as they were when it began. With -1, everything. */
	Recording part(int index) {
		Recording r = new Recording();
		r.when = when;
		r.dimension = dimension;
		r.air = air;
		r.airAt = airAt;
		r.airSize = airSize;
		r.grain = grain;
		r.actors.putAll(actors);
		r.extras.putAll(extras);
		r.baseline.putAll(baseline);
		int from = 0, to = changeTicks.size();
		int hear = 0, heardTo = heardTicks.size();
		if (index >= 0) {
			Round round = rounds.get(index);
			from = changesAt(round.start - 1);
			to = changesAt(round.end);
			for (int i = 0; i < from; i++) r.baseline.put(changePositions.getLong(i), changeStates.get(i));
			hear = heardAt(round.start);
			heardTo = heardAt(round.end + 1);
			r.rounds.add(round);
			r.length = round.end + 1;
		} else {
			r.rounds.addAll(rounds);
			r.length = length;
		}
		for (int i = from; i < to; i++) {
			r.changeTicks.add(changeTicks.getInt(i));
			r.changePositions.add(changePositions.getLong(i));
			r.changeStates.add(changeStates.get(i));
			r.changeBefore.add(changeBefore.get(i));
		}
		for (int i = hear; i < heardTo; i++) {
			r.heardTicks.add(heardTicks.getInt(i));
			r.heard.add(heard.get(i));
		}
		return r;
	}

	// On disk

	CompoundTag write(RegistryAccess registries) {
		var ops = registries.createSerializationContext(NbtOps.INSTANCE);
		CompoundTag root = new CompoundTag();
		root.putInt("version", 2);
		root.putString("name", name);
		root.putLong("when", when);
		root.putString("dim", dimension.identifier().toString());
		root.putInt("length", length);
		root.putString("air", air);
		root.putLong("air_at", airAt.asLong());
		root.putInt("air_size", airSize);
		root.putInt("grain", (int) grain);
		List<BlockState> palette = new ArrayList<>();
		Map<BlockState, Integer> ids = new HashMap<>();
		java.util.function.ToIntFunction<BlockState> idOf = s -> ids.computeIfAbsent(s, k -> {
			palette.add(k);
			return palette.size() - 1;
		});
		long[] basePos = new long[baseline.size()];
		int[] baseState = new int[baseline.size()];
		int b = 0;
		for (Long2ObjectMap.Entry<BlockState> e : baseline.long2ObjectEntrySet()) {
			basePos[b] = e.getLongKey();
			baseState[b++] = idOf.applyAsInt(e.getValue());
		}
		root.putLongArray("base_pos", basePos);
		root.putIntArray("base_state", baseState);
		int[] states = new int[changeStates.size()];
		for (int i = 0; i < states.length; i++) states[i] = idOf.applyAsInt(changeStates.get(i));
		root.putIntArray("change_t", changeTicks.toIntArray());
		root.putLongArray("change_pos", changePositions.toLongArray());
		root.putIntArray("change_state", states);
		ListTag paletteTag = new ListTag();
		for (BlockState s : palette) paletteTag.add(NbtUtils.writeBlockState(s));
		root.put("palette", paletteTag);
		ListTag extraTag = new ListTag();
		for (Long2ObjectMap.Entry<CompoundTag> e : extras.long2ObjectEntrySet()) {
			CompoundTag t = new CompoundTag();
			t.putLong("at", e.getLongKey());
			t.put("tag", e.getValue().copy());
			extraTag.add(t);
		}
		root.put("extras", extraTag);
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
			ListTag moments = new ListTag();
			for (Moment m : round.moments) {
				CompoundTag mt = new CompoundTag();
				mt.putInt("t", m.tick());
				mt.put("by", uuid(m.by()));
				mt.put("victim", uuid(m.victim()));
				mt.putInt("points", m.points());
				mt.putString("how", m.how());
				moments.add(mt);
			}
			t.put("moments", moments);
			ListTag marks = new ListTag();
			for (Mark m : round.marks) {
				CompoundTag mt = new CompoundTag();
				mt.putInt("t", m.tick());
				mt.put("by", uuid(m.by()));
				mt.putString("name", m.name());
				mt.put("star", uuid(m.star()));
				marks.add(mt);
			}
			t.put("marks", marks);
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
		return root;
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
		r.air = root.getStringOr("air", "");
		r.airAt = BlockPos.of(root.getLongOr("air_at", 0));
		r.airSize = root.getIntOr("air_size", 40);
		r.grain = Math.max(1, root.getIntOr("grain", 64));
		List<BlockState> palette = new ArrayList<>();
		for (Tag t : root.getListOrEmpty("palette")) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) t));
		long[] basePos = root.getLongArray("base_pos").orElse(new long[0]);
		int[] baseState = root.getIntArray("base_state").orElse(new int[0]);
		for (int i = 0; i < Math.min(basePos.length, baseState.length); i++) r.baseline.put(basePos[i], palette.get(baseState[i]));
		int[] ct = root.getIntArray("change_t").orElse(new int[0]);
		long[] cp = root.getLongArray("change_pos").orElse(new long[0]);
		int[] cs = root.getIntArray("change_state").orElse(new int[0]);
		Long2ObjectOpenHashMap<BlockState> now = new Long2ObjectOpenHashMap<>(r.baseline);
		for (int i = 0; i < Math.min(ct.length, Math.min(cp.length, cs.length)); i++) {
			BlockState state = palette.get(cs[i]), before = now.put(cp[i], state);
			if (before == null) {
				before = state;
				r.baseline.put(cp[i], state);
			}
			r.changeTicks.add(ct[i]);
			r.changePositions.add(cp[i]);
			r.changeStates.add(state);
			r.changeBefore.add(before);
		}
		for (Tag t : root.getListOrEmpty("extras")) if (t instanceof CompoundTag e) r.extras.put(e.getLongOr("at", 0), e.getCompoundOrEmpty("tag"));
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
			for (Tag m : rt.getListOrEmpty("marks")) if (m instanceof CompoundTag c) round.marks.add(new Mark(c.getIntOr("t", 0), uuid(c, "by"), c.getStringOr("name", "Someone"), uuid(c, "star")));
			for (Tag m : rt.getListOrEmpty("moments")) if (m instanceof CompoundTag c) round.moments.add(new Moment(c.getIntOr("t", 0), uuid(c, "by"), uuid(c, "victim"), c.getIntOr("points", 0), c.getStringOr("how", "")));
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
