package dev.matchpoint;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/**
 * Records every match and plays it back for everyone.
 *
 * <p>While a match is played, every tick of every player is kept (where they are, where they look, how they stand,
 * what they hold and wear, when they swing or get hurt) together with every block change in the arena. Playing it
 * back puts everyone in spectator mode and shows the players as mannequins with their own skins, and the blocks as
 * they were. All of it is packets: the world itself never changes, and nobody needs the mod to watch.
 */
public final class Replays {
	/** Seconds to jump with Back and Forward. */
	private static final int JUMP = 10 * 20;
	private static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4, 8};
	/** More block changes than this in one match are no longer kept, so the memory can't run out. */
	private static final int MOST_CHANGES = 3_000_000;
	/** And no more moves than this, about ten players for three hours. */
	private static final int MOST_FRAMES = 2_000_000;
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int PRESENT = 1, CROUCH = 2, SWIM = 4, GLIDE = 8, SWING = 16, HURT = 32, SLEEP = 64;
	private static final int FRAME = 7;
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d 'at' h:mm a", Locale.ENGLISH);

	// What's kept

	/** Someone who played, with what makes their skin. */
	record Actor(UUID id, String name, Tag profile) {
	}

	/** What one player did in one round, from the moment they were first there. */
	static final class Track {
		int first;
		final IntArrayList frames = new IntArrayList();
		final IntArrayList gearTicks = new IntArrayList();
		final IntArrayList gearSlots = new IntArrayList();
		final List<ItemStack> gearItems = new ArrayList<>();
		// Only while recording.
		final ItemStack[] last = new ItemStack[SLOTS.length];

		int count() {
			return frames.size() / FRAME;
		}

		/** The frame at tick t, or -1 when there is none. */
		int at(int t) {
			int i = t - first;
			return i < 0 || i >= count() ? -1 : i * FRAME;
		}
	}

	static final class Round {
		int number;
		String goal = "";
		BlockPos center = BlockPos.ZERO;
		int start, fight = -1, end = -1;
		final Map<UUID, Track> tracks = new LinkedHashMap<>();
		/** When someone was knocked out, so the replay can jump straight to it. */
		final IntArrayList knockOuts = new IntArrayList();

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

		int fightOrStart() {
			return fight >= 0 ? fight : start;
		}

		/** A replay starts a moment before the fight, with the countdown. Gathering is still there to go back to. */
		int watchFrom() {
			return fight >= 0 ? Math.max(start, fight - 80) : start;
		}
	}

	/** A whole match, or one round of one. */
	static final class Recording {
		String name = "";
		long when;
		ResourceKey<Level> dimension = Level.OVERWORLD;
		int length;
		/** What every touched block was before the recording started. */
		final Long2ObjectOpenHashMap<BlockState> baseline = new Long2ObjectOpenHashMap<>();
		final IntArrayList changeTicks = new IntArrayList();
		final LongArrayList changePositions = new LongArrayList();
		final List<BlockState> changeStates = new ArrayList<>();
		final List<Round> rounds = new ArrayList<>();
		final Map<UUID, Actor> actors = new LinkedHashMap<>();

		int seconds() {
			return rounds.stream().mapToInt(r -> Math.max(0, r.end - r.start)).sum() / 20;
		}
	}

	private final Game game;
	/** The match being played, or the last one. */
	private Recording last;
	/** The match before this one, kept until this one has had a fight worth watching. */
	private Recording previous;
	private boolean open;
	private Round round;
	private boolean tooMany;
	private final Set<UUID> hurt = new HashSet<>();
	private final Set<UUID> swung = new HashSet<>();
	private Playback playing;

	Replays(Game game) {
		this.game = game;
	}

	// Recording

	/** A round begins. The first round of a match starts a new recording, which replaces the last one. */
	void roundStarted(boolean newMatch, ResourceKey<Level> dimension, BlockPos center, String goal, int number) {
		// A round that began in the same moment the last one ended.
		if (open && round != null && round.end < 0) round.end = last.length;
		if (newMatch || last == null || !open) {
			if (!open && last != null) previous = last;
			last = new Recording();
			last.when = System.currentTimeMillis();
			last.dimension = dimension;
			tooMany = false;
			frames = 0;
			open = true;
		}
		round = new Round();
		round.number = number;
		round.goal = goal;
		round.center = center;
		round.start = last.length;
		last.rounds.add(round);
	}

	/** Someone died in the round being recorded. */
	void knockedOut() {
		if (open && round != null && round.end < 0 && round.fight >= 0) round.knockOuts.add(last.length);
	}

	/** The map was built somewhere else than where the round began, so the replay starts there. */
	void arenaAt(BlockPos center) {
		if (open && round != null && round.end < 0) round.center = center;
	}

	public boolean recording() {
		return open && playing == null;
	}

	/** Every block change, from the world itself. */
	public void onBlock(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
		if (!recording() || tooMany || level.dimension() != last.dimension) return;
		if (last.changeStates.size() >= MOST_CHANGES) {
			tooMany = true;
			Matchpoint.LOGGER.warn("Matchpoint replay: too many block changes, the rest of this match is kept without them");
			return;
		}
		long key = pos.asLong();
		last.baseline.putIfAbsent(key, old);
		last.changeTicks.add(last.length);
		last.changePositions.add(key);
		last.changeStates.add(now);
	}

	public void onSwing(ServerPlayer player) {
		if (round != null && round.end < 0) swung.add(player.getUUID());
	}

	public void onHurt(ServerPlayer player) {
		if (round != null && round.end < 0) hurt.add(player.getUUID());
	}

	/** Called every tick, before anything else in the game. */
	void tick(boolean running, boolean fighting, boolean matchOver, Set<UUID> playing) {
		if (this.playing != null) {
			this.playing.tick();
			return;
		}
		if (!open) return;
		if (round != null && round.end < 0) {
			if (!running) {
				round.end = last.length;
			} else {
				if (fighting && round.fight < 0) round.fight = last.length;
				for (UUID id : playing) {
					ServerPlayer player = game.server.getPlayerList().getPlayer(id);
					if (player != null && !round.tracks.containsKey(id)) start(player);
				}
				for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) frame(e.getValue(), game.server.getPlayerList().getPlayer(e.getKey()));
			}
		}
		hurt.clear();
		swung.clear();
		last.length++;
		if (matchOver && (round == null || round.end >= 0)) {
			open = false;
			// A match that was stopped before anyone fought isn't worth keeping, and it doesn't replace the
			// last real one either.
			last.rounds.removeIf(r -> r.fight < 0 || r.end - r.fight < 20);
			if (last.rounds.isEmpty()) {
				last = previous;
				previous = null;
				return;
			}
			previous = null;
			// Only the owner can show it, so only the owner hears about it.
			Component offer = Component.literal("The match was recorded. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Watch it again]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withUnderlined(true)
					.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand("/replay"))
					.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Everyone watches it in spectator mode. Also in the Owner tab.")))));
			for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (game.mayControl(p)) p.sendSystemMessage(offer);
		}
	}

	private void start(ServerPlayer player) {
		Track track = new Track();
		track.first = last.length;
		round.tracks.put(player.getUUID(), track);
		last.actors.computeIfAbsent(player.getUUID(), id -> new Actor(id, player.getPlainTextName(), profile(player)));
	}

	/** The skin, written the way an item would write it, which is the same way a mannequin reads it. */
	static Tag profile(ServerPlayer player) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
		var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Tag item = ItemStack.CODEC.encodeStart(ops, head).result().orElse(null);
		if (item instanceof CompoundTag tag && tag.getCompoundOrEmpty("components").get("minecraft:profile") instanceof Tag profile) return profile;
		CompoundTag name = new CompoundTag();
		name.putString("name", player.getPlainTextName());
		return name;
	}

	private int frames;

	private void frame(Track track, ServerPlayer player) {
		if (++frames > MOST_FRAMES) {
			if (frames == MOST_FRAMES + 1) Matchpoint.LOGGER.warn("Matchpoint replay: the match is too long to keep every move, the rest isn't recorded");
			return;
		}
		boolean there = player != null && player.isAlive() && !player.isSpectator() && player.level().dimension() == last.dimension;
		if (!there) {
			for (int i = 0; i < FRAME; i++) track.frames.add(0);
			return;
		}
		int flags = PRESENT;
		if (player.isShiftKeyDown()) flags |= CROUCH;
		if (player.isVisuallySwimming()) flags |= SWIM;
		if (player.isFallFlying()) flags |= GLIDE;
		if (player.isSleeping()) flags |= SLEEP;
		if (swung.contains(player.getUUID())) flags |= SWING;
		if (hurt.contains(player.getUUID())) flags |= HURT;
		track.frames.add((int) Math.round(player.getX() * 64));
		track.frames.add((int) Math.round(player.getY() * 64));
		track.frames.add((int) Math.round(player.getZ() * 64));
		track.frames.add(Math.round(player.getYRot() * 100));
		track.frames.add(Math.round(player.getXRot() * 100));
		track.frames.add(Math.round(player.getYHeadRot() * 100));
		track.frames.add(flags);
		for (int s = 0; s < SLOTS.length; s++) {
			ItemStack now = player.getItemBySlot(SLOTS[s]);
			// A sword that wears down is the same sword. Only a different item or amount is a change.
			if (track.last[s] != null && ItemStack.isSameItem(track.last[s], now) && track.last[s].getCount() == now.getCount()) continue;
			track.last[s] = now.copy();
			track.gearTicks.add(last.length);
			track.gearSlots.add(s);
			track.gearItems.add(now.copy());
		}
	}

	// Asking

	public boolean playing() {
		return playing != null;
	}

	boolean hasLast() {
		return last != null && !open;
	}

	/** One line about the last match. */
	String about() {
		if (last == null) return "Nothing recorded yet. Every match you play is kept here until the next one starts.";
		if (open) return "The match going on now is being recorded. You can watch it once it's over.";
		return describe(last);
	}

	private static String describe(Recording r) {
		int s = r.seconds();
		return (r.rounds.size() == 1 ? "1 round" : r.rounds.size() + " rounds") + ", " + s / 60 + " min " + s % 60 + " s, " + WHEN.format(Instant.ofEpochMilli(r.when).atZone(ZoneId.systemDefault()));
	}

	// Watching

	/** Starts the last match from its first round, or tells the owner why not. */
	String watchLast() {
		if (last == null) return "There's no match to watch yet.";
		if (open || game.matchHappening()) return "You can watch once the match is over.";
		return watch(last);
	}

	private String watch(Recording recording) {
		if (game.matchHappening()) return "You can watch once the match is over.";
		if (playing != null) return "A replay is playing already.";
		ServerLevel level = game.server.getLevel(recording.dimension);
		if (level == null) return "The world this was played in isn't here any more.";
		game.owner().stopWatching();
		playing = new Playback(recording, level);
		playing.begin();
		return null;
	}

	/** Puts everyone back the way they were. */
	public void stop() {
		if (playing == null) return;
		Playback p = playing;
		playing = null;
		p.end();
	}

	void onJoin(ServerPlayer player) {
		if (playing != null) playing.join(player);
	}

	void onLeave(ServerPlayer player) {
		if (playing != null) playing.leave(player);
	}

	/** A chunk to send again to someone, once their game has it. */
	private record Due(UUID player, long chunk, int at) {
	}

	/** Where they stood before the replay, to put them back. */
	private record Before(GameType mode, ResourceKey<Level> level, Vec3 pos, float yaw, float pitch) {
	}

	private final class Playback {
		final Recording rec;
		final ServerLevel level;
		int roundIndex;
		/** The tick shown now, counted over the whole recording. */
		double cursor;
		int speed = 2;
		boolean paused;
		/** Blocks shown as something else than they are now. */
		final Long2ObjectOpenHashMap<BlockState> view = new Long2ObjectOpenHashMap<>();
		/** The same, by chunk, to send a chunk's blocks again. */
		final Long2ObjectOpenHashMap<LongOpenHashSet> byChunk = new Long2ObjectOpenHashMap<>();
		/** Which chunks each watcher had in view at the last look. */
		final Map<UUID, LongOpenHashSet> near = new HashMap<>();
		final List<Due> due = new ArrayList<>();
		int nextChange;
		final Map<UUID, LivingEntity> puppets = new HashMap<>();
		final Set<UUID> shown = new HashSet<>();
		final Map<UUID, int[]> gearAt = new HashMap<>();
		final Map<UUID, Before> viewers = new LinkedHashMap<>();
		int ticks;
		/** Whoever was just moved, with when their screen has the chunks there to show blocks in. */
		final Map<UUID, Integer> loading = new HashMap<>();
		/** Ticks to wait after moving someone, before the blocks are sent. Sooner, their game would drop them. */
		static final int SETTLE = 40;
		boolean started;

		Playback(Recording rec, ServerLevel level) {
			this.rec = rec;
			this.level = level;
		}

		Round round() {
			return rec.rounds.get(roundIndex);
		}

		List<ServerPlayer> watchers() {
			return viewers.keySet().stream().map(id -> game.server.getPlayerList().getPlayer(id)).filter(p -> p != null).toList();
		}

		void send(Packet<? super ClientGamePacketListener> packet) {
			for (ServerPlayer p : watchers()) if (p.level() == level) p.connection.send(packet);
		}

		void begin() {
			for (ServerPlayer player : List.copyOf(game.server.getPlayerList().getPlayers())) join(player);
			game.broadcast(Component.literal("Replay of " + (rec.name.isEmpty() ? "the last match" : rec.name) + ". Fly around freely. It ends when the owner stops it.").withStyle(ChatFormatting.AQUA));
		}

		void join(ServerPlayer player) {
			if (viewers.containsKey(player.getUUID())) return;
			viewers.put(player.getUUID(), new Before(player.gameMode(), player.level().dimension(), player.position(), player.getYRot(), player.getXRot()));
			player.setGameMode(GameType.SPECTATOR);
			BlockPos c = rec.rounds.isEmpty() ? player.blockPosition() : round().center;
			player.teleportTo(level, c.getX() + 0.5, c.getY() + 8, c.getZ() + 0.5, Set.of(), player.getYRot(), 30, true);
			loading.put(player.getUUID(), ticks + SETTLE);
			near.remove(player.getUUID());
		}

		/** Everything that's shown differently now, for someone who just arrived. */
		void catchUp(ServerPlayer player) {
			for (UUID id : shown) {
				player.connection.send(new ClientboundRemoveEntitiesPacket(puppet(id).getId()));
				spawnFor(player, id);
			}
		}

		void leave(ServerPlayer player) {
			Before before = viewers.remove(player.getUUID());
			if (before != null) putBack(player, before);
		}

		void putBack(ServerPlayer player, Before before) {
			ServerLevel to = game.server.getLevel(before.level());
			if (to == null) to = game.server.overworld();
			player.teleportTo(to, before.pos().x, before.pos().y, before.pos().z, Set.of(), before.yaw(), before.pitch(), true);
			player.setGameMode(before.mode());
		}

		/**
		 * Items, arrows and the like lying around now aren't part of the replay. Next to the blocks of back then
		 * they would float in the air, so watchers don't see them until it's over.
		 */
		final Map<Integer, net.minecraft.world.entity.Entity> loose = new HashMap<>();

		void hideLoose() {
			for (ServerPlayer p : watchers()) {
				if (p.level() != level) continue;
				var near = level.getEntities((net.minecraft.world.entity.Entity) null, p.getBoundingBox().inflate(160), Playback::isLoose);
				if (near.isEmpty()) continue;
				int[] ids = new int[near.size()];
				for (int i = 0; i < ids.length; i++) {
					ids[i] = near.get(i).getId();
					loose.put(ids[i], near.get(i));
				}
				p.connection.send(new ClientboundRemoveEntitiesPacket(ids));
			}
		}

		static boolean isLoose(net.minecraft.world.entity.Entity e) {
			return e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.projectile.Projectile
				|| e instanceof net.minecraft.world.entity.ExperienceOrb || e instanceof net.minecraft.world.entity.item.PrimedTnt;
		}

		/** What was hidden comes back, where it is now. */
		void showLoose(ServerPlayer p) {
			for (net.minecraft.world.entity.Entity e : loose.values()) {
				if (!e.isAlive() || e.level() != p.level() || e.distanceToSqr(p) > 160 * 160) continue;
				p.connection.send(new ClientboundAddEntityPacket(e.getId(), e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getXRot(), e.getYRot(), e.getType(), 0, e.getDeltaMovement(), e.getYRot()));
				List<SynchedEntityData.DataValue<?>> data = e.getEntityData().getNonDefaultValues();
				if (data != null) p.connection.send(new ClientboundSetEntityDataPacket(e.getId(), data));
			}
		}

		void end() {
			for (ServerPlayer p : watchers()) showLoose(p);
			for (ServerPlayer p : watchers()) {
				if (p.level() == level) for (long key : view.keySet()) {
					BlockPos pos = BlockPos.of(key);
					p.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
				}
				for (UUID id : shown) p.connection.send(new ClientboundRemoveEntitiesPacket(puppet(id).getId()));
			}
			for (Map.Entry<UUID, Before> e : viewers.entrySet()) {
				ServerPlayer player = game.server.getPlayerList().getPlayer(e.getKey());
				if (player != null) putBack(player, e.getValue());
			}
			viewers.clear();
			game.broadcast(Component.literal("The replay is over.").withStyle(ChatFormatting.GRAY));
			game.title(Component.empty(), Component.literal("Back to the game").withStyle(ChatFormatting.GRAY), 30);
			game.sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8f);
		}

		void goToRound(int index, boolean fromStart) {
			for (UUID id : Set.copyOf(shown)) hide(id);
			roundIndex = Math.clamp(index, 0, rec.rounds.size() - 1);
			Round r = round();
			seek(fromStart ? r.start : r.watchFrom());
			paused = false;
			for (ServerPlayer p : watchers()) {
				if (p.distanceToSqr(Vec3.atCenterOf(r.center)) <= 128 * 128 && p.level() == level) continue;
				p.teleportTo(level, r.center.getX() + 0.5, r.center.getY() + 8, r.center.getZ() + 0.5, Set.of(), p.getYRot(), 30, true);
				loading.put(p.getUUID(), ticks + SETTLE);
				near.remove(p.getUUID());
			}
			game.title(Component.literal("Round " + r.number).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal(r.goal), 40);
			game.sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
		}

		/**
		 * Shows a block as it was. Only blocks that look different from the world now are kept and sent, so a
		 * replay of a big match doesn't flood anyone's game.
		 */
		void showBlock(long key, BlockState then) {
			BlockPos pos = BlockPos.of(key);
			BlockState real = level.getBlockState(pos);
			BlockState shownNow = view.getOrDefault(key, real);
			if (then != real) {
				if (view.put(key, then) == null) byChunk.computeIfAbsent(ChunkPos.pack(pos), k -> new LongOpenHashSet()).add(key);
			} else if (view.remove(key) != null) {
				LongOpenHashSet in = byChunk.get(ChunkPos.pack(pos));
				if (in != null) in.remove(key);
			}
			if (then != shownNow) send(new ClientboundBlockUpdatePacket(pos, then));
		}

		/**
		 * When a part of the world comes into someone's view again, their game gets it as it is now, which
		 * would undo the replay there. So those chunks get their replay blocks again once they've arrived.
		 */
		void watchChunks() {
			// Only chunks their game really has, so the blocks go right after the chunk and are never lost on the way.
			for (ServerPlayer p : watchers()) {
				if (p.level() != level) continue;
				LongOpenHashSet now = new LongOpenHashSet();
				for (long chunk : byChunk.keySet()) if (Game.hasChunk(p, (int) chunk, (int) (chunk >>> 32))) now.add(chunk);
				LongOpenHashSet before = near.getOrDefault(p.getUUID(), new LongOpenHashSet());
				for (long chunk : now) {
					if (!before.contains(chunk)) due.add(new Due(p.getUUID(), chunk, ticks + 1));
				}
				near.put(p.getUUID(), now);
			}
			for (java.util.Iterator<Due> it = due.iterator(); it.hasNext();) {
				Due d = it.next();
				if (ticks < d.at()) continue;
				it.remove();
				ServerPlayer p = game.server.getPlayerList().getPlayer(d.player());
				LongOpenHashSet in = byChunk.get(d.chunk());
				if (p == null || in == null || p.level() != level) continue;
				for (long key : in) p.connection.send(new ClientboundBlockUpdatePacket(BlockPos.of(key), view.get(key)));
			}
		}

		/** Shows the blocks and players exactly as they were at tick t. */
		void seek(int t) {
			Round r = round();
			t = Math.clamp(t, r.start, Math.max(r.start, r.end - 1));
			Long2ObjectOpenHashMap<BlockState> then = new Long2ObjectOpenHashMap<>(rec.baseline);
			int i = 0;
			while (i < rec.changeTicks.size() && rec.changeTicks.getInt(i) <= t) {
				then.put(rec.changePositions.getLong(i), rec.changeStates.get(i));
				i++;
			}
			nextChange = i;
			for (Long2ObjectMap.Entry<BlockState> e : then.long2ObjectEntrySet()) showBlock(e.getLongKey(), e.getValue());
			cursor = t;
			gearAt.clear();
			for (Map.Entry<UUID, Track> e : r.tracks.entrySet()) {
				UUID id = e.getKey();
				Track track = e.getValue();
				int[] at = new int[SLOTS.length];
				java.util.Arrays.fill(at, -1);
				int g = 0;
				while (g < track.gearTicks.size() && track.gearTicks.getInt(g) <= t) {
					at[track.gearSlots.getInt(g)] = g;
					g++;
				}
				gearAt.put(id, at);
				int frame = track.at(t);
				boolean there = frame >= 0 && (track.frames.getInt(frame + 6) & PRESENT) != 0;
				if (!there) {
					if (shown.contains(id)) hide(id);
					continue;
				}
				// In place first, and shown again where they are now, so nobody slides across the map.
				boolean was = shown.contains(id);
				move(id, track, frame, 0);
				if (was) respawn(id);
				else show(id);
				dress(id);
			}
		}

		void tick() {
			ticks++;
			if (!started) {
				for (ServerPlayer p : watchers()) p.sendOverlayMessage(Component.literal("Loading the replay...").withStyle(ChatFormatting.AQUA));
				BlockPos middle = rec.rounds.isEmpty() ? null : round().center;
				boolean ready = middle == null || watchers().stream().allMatch(p -> p.level() != level || Game.hasChunksAround(p, middle, 2));
				if (ticks < 10 || ticks < SETTLE * 4 && !ready) return;
				started = true;
				loading.clear();
				goToRound(0, false);
				return;
			}
			if (ticks % 2 == 0) watchChunks();
			if (ticks % 10 == 0) hideLoose();
			for (Map.Entry<UUID, Integer> e : List.copyOf(loading.entrySet())) {
				ServerPlayer arriving = game.server.getPlayerList().getPlayer(e.getKey());
				boolean ready = arriving != null && arriving.level() == level && Game.hasChunk(arriving, arriving.getBlockX() >> 4, arriving.getBlockZ() >> 4);
				if (ticks < e.getValue() && !(ready && ticks >= e.getValue() - SETTLE + 5)) continue;
				loading.remove(e.getKey());
				ServerPlayer p = game.server.getPlayerList().getPlayer(e.getKey());
				if (p != null) catchUp(p);
			}
			if (ticks % 10 == 0) {
				Component bar = status();
				for (ServerPlayer p : watchers()) p.sendOverlayMessage(bar);
			}
			if (paused) return;
			Round r = round();
			double next = Math.min(cursor + SPEEDS[speed], r.end - 1);
			int from = (int) cursor, to = (int) next;
			cursor = next;
			for (int t = from + 1; t <= to; t++) step(t, to);
			if (cursor >= r.end - 1) {
				paused = true;
				boolean more = roundIndex + 1 < rec.rounds.size();
				for (ServerPlayer p : watchers()) {
					if (game.mayControl(p)) p.sendSystemMessage(Component.literal("End of round " + r.number + "." + (more ? " Open the replay controls to go on with round " + rec.rounds.get(roundIndex + 1).number + "." : "")).withStyle(ChatFormatting.GRAY));
				}
			}
		}

		/** One tick of the recording. Only the last one of a step moves everyone, the others only add what happened. */
		void step(int t, int last) {
			while (nextChange < rec.changeTicks.size() && rec.changeTicks.getInt(nextChange) <= t) {
				showBlock(rec.changePositions.getLong(nextChange), rec.changeStates.get(nextChange));
				nextChange++;
			}
			for (Map.Entry<UUID, Track> e : round().tracks.entrySet()) {
				UUID id = e.getKey();
				Track track = e.getValue();
				int frame = track.at(t);
				boolean there = frame >= 0 && (track.frames.getInt(frame + 6) & PRESENT) != 0;
				if (!there) {
					if (shown.contains(id)) hide(id);
					continue;
				}
				if (!shown.contains(id)) {
					move(id, track, frame, 0);
					show(id);
				}
				int[] at = gearAt.computeIfAbsent(id, k -> new int[SLOTS.length]);
				boolean changed = false;
				for (int g = 0; g < track.gearTicks.size(); g++) {
					if (track.gearTicks.getInt(g) != t) continue;
					at[track.gearSlots.getInt(g)] = g;
					changed = true;
				}
				if (changed) dress(id);
				int flags = track.frames.getInt(frame + 6);
				LivingEntity puppet = puppet(id);
				// At high speed there are too many swings to show.
				if ((flags & SWING) != 0 && speed <= 3) send(new net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket(puppet, net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT));
				if ((flags & HURT) != 0) send(new ClientboundHurtAnimationPacket(puppet));
				// A respawn or a teleport is a jump, not a walk.
				if (t == last && move(id, track, frame, flags) > 8 * 8) respawn(id);
			}
		}

		LivingEntity puppet(UUID id) {
			return puppets.computeIfAbsent(id, key -> {
				Actor actor = rec.actors.get(key);
				CompoundTag tag = new CompoundTag();
				tag.putString("id", "minecraft:mannequin");
				if (actor != null) tag.put("profile", actor.profile().copy());
				tag.putBoolean("hide_description", true);
				tag.putBoolean("NoGravity", true);
				tag.putBoolean("Silent", true);
				Entity made = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
				if (!(made instanceof LivingEntity)) {
					// Should a skin ever not load, an armor stand with arms still shows where they were and what they held.
					CompoundTag stand = new CompoundTag();
					stand.putString("id", "minecraft:armor_stand");
					stand.putBoolean("ShowArms", true);
					stand.putBoolean("NoGravity", true);
					stand.putBoolean("Silent", true);
					made = EntityType.loadEntityRecursive(stand, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), e -> e);
				}
				LivingEntity puppet = (LivingEntity) made;
				puppet.setCustomName(Component.literal(actor == null ? "?" : actor.name()));
				puppet.setCustomNameVisible(true);
				puppet.getEntityData().packDirty();
				return puppet;
			});
		}

		void show(UUID id) {
			shown.add(id);
			for (ServerPlayer p : watchers()) if (p.level() == level) spawnFor(p, id);
			dress(id);
		}

		void spawnFor(ServerPlayer p, UUID id) {
			LivingEntity puppet = puppet(id);
			p.connection.send(new ClientboundAddEntityPacket(puppet.getId(), puppet.getUUID(), puppet.getX(), puppet.getY(), puppet.getZ(), puppet.getXRot(), puppet.getYRot(), puppet.getType(), 0, Vec3.ZERO, puppet.getYHeadRot()));
			List<SynchedEntityData.DataValue<?>> data = puppet.getEntityData().getNonDefaultValues();
			if (data != null) p.connection.send(new ClientboundSetEntityDataPacket(puppet.getId(), data));
			p.connection.send(equipment(puppet));
		}

		void hide(UUID id) {
			shown.remove(id);
			send(new ClientboundRemoveEntitiesPacket(puppet(id).getId()));
		}

		/** Puts on what they had at this moment. */
		void dress(UUID id) {
			Track track = round().tracks.get(id);
			int[] at = gearAt.get(id);
			LivingEntity puppet = puppet(id);
			for (int s = 0; s < SLOTS.length; s++) puppet.setItemSlot(SLOTS[s], at == null || at[s] < 0 ? ItemStack.EMPTY : track.gearItems.get(at[s]));
			puppet.getEntityData().packDirty();
			if (shown.contains(id)) send(equipment(puppet));
		}

		ClientboundSetEquipmentPacket equipment(LivingEntity puppet) {
			List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
			for (EquipmentSlot slot : SLOTS) slots.add(Pair.of(slot, puppet.getItemBySlot(slot).copy()));
			return new ClientboundSetEquipmentPacket(puppet.getId(), slots);
		}

		/** Returns how far they went, squared. */
		double move(UUID id, Track track, int frame, int flags) {
			LivingEntity puppet = puppet(id);
			IntArrayList f = track.frames;
			Vec3 from = puppet.position();
			float yaw = f.getInt(frame + 3) / 100f, pitch = f.getInt(frame + 4) / 100f, head = f.getInt(frame + 5) / 100f;
			puppet.snapTo(f.getInt(frame) / 64.0, f.getInt(frame + 1) / 64.0, f.getInt(frame + 2) / 64.0, yaw, pitch);
			puppet.setYHeadRot(head);
			puppet.setYBodyRot(yaw);
			int all = f.getInt(frame + 6);
			puppet.setShiftKeyDown((all & CROUCH) != 0);
			puppet.setPose((all & SLEEP) != 0 ? Pose.SLEEPING : (all & GLIDE) != 0 ? Pose.FALL_FLYING : (all & SWIM) != 0 ? Pose.SWIMMING : (all & CROUCH) != 0 ? Pose.CROUCHING : Pose.STANDING);
			double moved = from.distanceToSqr(puppet.position());
			if (!shown.contains(id)) return moved;
			send(ClientboundEntityPositionSyncPacket.of(puppet));
			send(new ClientboundRotateHeadPacket(puppet, (byte) Math.floor(head * 256f / 360f)));
			List<SynchedEntityData.DataValue<?>> changed = puppet.getEntityData().packDirty();
			if (changed != null) send(new ClientboundSetEntityDataPacket(puppet.getId(), changed));
			return moved;
		}

		/** Shown again from scratch, where they are now. */
		void respawn(UUID id) {
			LivingEntity puppet = puppet(id);
			send(new ClientboundRemoveEntitiesPacket(puppet.getId()));
			for (ServerPlayer p : watchers()) if (p.level() == level) spawnFor(p, id);
		}

		Component status() {
			Round r = round();
			int now = Math.max(0, (int) cursor - r.start) / 20, all = Math.max(0, r.end - r.start) / 20;
			String speedText = SPEEDS[speed] == 1 ? "normal speed" : (SPEEDS[speed] < 1 ? SPEEDS[speed] + "x" : (int) SPEEDS[speed] + "x") + " speed";
			return Component.literal("Replay  -  Round " + r.number + " of " + rec.rounds.size() + "  -  " + clock(now) + " / " + clock(all) + "  -  " + (paused ? "Paused" : speedText)).withStyle(paused ? ChatFormatting.YELLOW : ChatFormatting.AQUA);
		}
	}

	private static String clock(int seconds) {
		return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}

	// The owner's controls

	/** What a click on the replay controls does. Only the owner gets here. */
	void click(ServerPlayer owner, String[] parts) {
		String what = parts.length > 1 ? parts[1] : "";
		String problem = null;
		switch (what) {
			case "watch" -> problem = watchLast();
			case "savematch" -> problem = save(owner, false);
			case "open" -> {
				Recording saved = parts.length > 2 ? load(parts[2]) : null;
				problem = saved == null ? "That replay couldn't be read." : watch(saved);
			}
			case "saved" -> {
				saved(owner, null);
				return;
			}
			case "file" -> {
				if (parts.length > 2) file(owner, parts[2]);
				return;
			}
			case "delete" -> {
				if (parts.length > 2) delete(parts[2]);
				saved(owner, "Deleted.");
				return;
			}
			case "close" -> {
				Menus.close(owner);
				return;
			}
			default -> {
			}
		}
		if (playing != null) {
			Playback p = playing;
			// Someone in a hurry: show it now.
			if (!p.started && !Set.of("", "close", "watch", "open", "menu").contains(what)) {
				p.started = true;
				p.goToRound(0, false);
			}
			switch (what) {
				case "pause" -> {
					if (p.paused && p.cursor >= p.round().end - 1) p.seek(p.round().watchFrom());
					p.paused = !p.paused;
				}
				case "slower" -> p.speed = Math.max(0, p.speed - 1);
				case "faster" -> p.speed = Math.min(SPEEDS.length - 1, p.speed + 1);
				case "back" -> p.seek((int) p.cursor - JUMP);
				case "back30" -> p.seek((int) p.cursor - JUMP * 3);
				case "forward30" -> p.seek((int) p.cursor + JUMP * 3);
				case "forward" -> p.seek((int) p.cursor + JUMP);
				case "fight" -> p.seek(p.round().fightOrStart());
				case "lastko" -> {
					// The one before the one just shown, so pressing it again keeps going back.
					int ko = p.round().knockOutBefore((int) p.cursor + 50);
					if (ko >= 0) p.seek(ko - 60);
				}
				case "nextko" -> {
					// A few seconds before it, so you see it coming.
					int ko = p.round().knockOutAfter((int) p.cursor + 70);
					if (ko >= 0) p.seek(ko - 60);
				}
				case "restart" -> p.seek(p.round().start);
				case "round" -> {
					if (parts.length > 2) p.goToRound(Menus.number(parts[2]), false);
				}
				case "saveround" -> problem = save(owner, true);
				case "stop" -> {
					stop();
					Menus.close(owner);
					return;
				}
				default -> {
				}
			}
			// Everyone sees the new speed or place at once, not a moment later.
			if (playing != null) {
				Component bar = playing.status();
				for (ServerPlayer w : playing.watchers()) w.sendOverlayMessage(bar);
			}
		}
		open(owner, problem);
	}

	/** The controls: what's recorded when nothing plays, the buttons of the replay while one does. */
	void open(ServerPlayer owner, String message) {
		List<net.minecraft.server.dialog.body.DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, message.startsWith("Saved") ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		List<net.minecraft.server.dialog.ActionButton> actions = new ArrayList<>();
		if (playing == null) {
			body.add(Menus.text(about(), ChatFormatting.WHITE));
			boolean ready = hasLast() && !game.matchHappening();
			if (ready) {
				actions.add(Menus.action(Component.literal("Watch it").withStyle(ChatFormatting.GREEN), "Everyone watches in spectator mode. You get the controls.", Menus.BUTTON, "replay:watch"));
				actions.add(Menus.action("Save it", "Keep this match for good, so you can watch it any time.", "replay:savematch"));
			}
			actions.add(Menus.action("Saved replays...", "Watch or delete the matches and rounds you saved.", "replay:saved"));
			Menus.show(owner, "Replay the last match", body, List.of(), actions, Menus.action("Close", null, "replay:close"), false);
			return;
		}
		Playback p = playing;
		body.add(new net.minecraft.server.dialog.body.PlainMessage(p.status(), Menus.WIDTH));
		body.add(Menus.text("Close this to look around. Press K, or type /replay, to get it back.", ChatFormatting.GRAY));
		actions.add(Menus.action(Component.literal(p.paused ? "Play" : "Pause").withStyle(ChatFormatting.GREEN), null, Menus.BUTTON, "replay:pause"));
		actions.add(Menus.action("Slower", null, "replay:slower"));
		actions.add(Menus.action("Faster", null, "replay:faster"));
		actions.add(Menus.action("Back 30 s", null, "replay:back30"));
		actions.add(Menus.action("Back 10 s", null, "replay:back"));
		actions.add(Menus.action(p.round().fight > p.round().start ? "To the fight" : "From the start", p.round().fight > p.round().start ? "Skips the gathering and the countdown." : null, p.round().fight > p.round().start ? "replay:fight" : "replay:restart"));
		actions.add(Menus.action("Forward 10 s", null, "replay:forward"));
		actions.add(Menus.action("Forward 30 s", null, "replay:forward30"));
		if (p.round().knockOutBefore((int) p.cursor + 50) >= 0) actions.add(Menus.action("Last knock-out", "Jumps back to a few seconds before the last time someone went down.", "replay:lastko"));
		if (p.round().knockOutAfter((int) p.cursor + 70) >= 0) actions.add(Menus.action("Next knock-out", "Jumps to a few seconds before the next time someone goes down.", "replay:nextko"));
		// With one round there's nothing to switch to.
		for (int i = 0; i < p.rec.rounds.size() && p.rec.rounds.size() > 1; i++) {
			Round r = p.rec.rounds.get(i);
			actions.add(Menus.action(Component.literal("Round " + r.number).withStyle(i == p.roundIndex ? ChatFormatting.YELLOW : ChatFormatting.WHITE), r.goal, Menus.BUTTON, "replay:round:" + i));
		}
		actions.add(Menus.action("Save this round", "Keep just this round for good.", "replay:saveround"));
		if (p.rec.rounds.size() > 1 && p.rec.name.isEmpty()) actions.add(Menus.action("Save the match", "Keep every round for good.", "replay:savematch"));
		actions.add(Menus.action(Component.literal("Stop replay").withStyle(ChatFormatting.RED), "Everyone goes back to where they were.", Menus.BUTTON, "replay:stop"));
		Menus.show(owner, "Replay", body, List.of(), actions, Menus.action("Close", null, "replay:close"), false);
	}

	private void saved(ServerPlayer owner, String message) {
		List<net.minecraft.server.dialog.body.DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, ChatFormatting.GREEN));
		List<net.minecraft.server.dialog.ActionButton> actions = new ArrayList<>();
		List<Path> files = files();
		if (files.isEmpty()) body.add(Menus.text("Nothing saved yet. While a replay plays, Save this round or Save the match keeps it here.", ChatFormatting.GRAY));
		for (Path file : files) {
			String id = id(file);
			actions.add(Menus.action(Component.literal(nameOf(file)), null, Menus.WIDE_BUTTON, "replay:file:" + id));
		}
		// One name to a line, so long names fit.
		Menus.show(owner, "Saved replays", body, List.of(), actions, Menus.action("Back", null, "replay:menu"), false, 1);
	}

	private void file(ServerPlayer owner, String id) {
		if (!id.matches("[a-z0-9-]+") || !Files.exists(folder().resolve(id + ".dat"))) {
			saved(owner, null);
			return;
		}
		Path file = folder().resolve(id + ".dat");
		List<net.minecraft.server.dialog.ActionButton> actions = new ArrayList<>();
		if (!game.matchHappening() && playing == null) actions.add(Menus.action(Component.literal("Watch").withStyle(ChatFormatting.GREEN), null, Menus.BUTTON, "replay:open:" + id));
		actions.add(Menus.action(Component.literal("Delete").withStyle(ChatFormatting.RED), "Gone for good.", Menus.BUTTON, "replay:delete:" + id));
		List<net.minecraft.server.dialog.body.DialogBody> body = List.of(Menus.text(nameOf(file), ChatFormatting.WHITE),
			Menus.text(game.matchHappening() || playing != null ? "You can watch it once nothing else is playing." : "Everyone watches in spectator mode.", ChatFormatting.GRAY));
		Menus.show(owner, "Saved replay", body, List.of(), actions, Menus.action("Back", null, "replay:saved"), false);
	}

	// Keeping

	private Path folder() {
		return game.server.getWorldPath(LevelResource.ROOT).resolve("matchpoint-replays");
	}

	private List<Path> files() {
		try (Stream<Path> list = Files.exists(folder()) ? Files.list(folder()) : Stream.empty()) {
			return list.filter(f -> f.getFileName().toString().endsWith(".dat")).sorted(Comparator.comparing(Path::getFileName).reversed()).toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static String id(Path file) {
		String name = file.getFileName().toString();
		return name.substring(0, name.length() - 4);
	}

	private final Map<String, String> names = new HashMap<>();

	private String nameOf(Path file) {
		return names.computeIfAbsent(id(file), id -> {
			try {
				return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getStringOr("name", id);
			} catch (IOException e) {
				return id;
			}
		});
	}

	private void delete(String id) {
		if (!id.matches("[a-z0-9-]+")) return;
		try {
			Files.deleteIfExists(folder().resolve(id + ".dat"));
			names.remove(id);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not delete replay {}", id, e);
		}
	}

	/** Keeps the last match, or the round that plays now, for good. */
	private String save(ServerPlayer owner, boolean oneRound) {
		Recording from = playing != null ? playing.rec : last;
		if (from == null || open && playing == null) return "There's nothing to save yet.";
		Recording kept = from;
		String when = WHEN.format(Instant.ofEpochMilli(from.when).atZone(ZoneId.systemDefault()));
		if (oneRound) {
			if (playing == null) return "Start the replay to save one round.";
			kept = only(from, playing.roundIndex);
			kept.name = "Round " + playing.round().number + " (" + playing.round().goal + "), " + when;
		} else if (kept.name.isEmpty()) {
			kept = copyNamed(from, "Match of " + (from.rounds.size() == 1 ? "1 round" : from.rounds.size() + " rounds") + ", " + when);
		}
		try {
			Files.createDirectories(folder());
			String id = Long.toString(System.currentTimeMillis(), 36) + "-" + (oneRound ? "round" : "match");
			Path file = folder().resolve(id + ".dat");
			NbtIo.writeCompressed(write(kept, owner), file);
			names.put(id, kept.name);
			return "Saved as \"" + kept.name + "\". Find it under Saved replays.";
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save a replay", e);
			return "Couldn't save it: " + e.getMessage();
		}
	}

	private static Recording copyNamed(Recording from, String name) {
		Recording r = only(from, -1);
		r.name = name;
		return r;
	}

	/** One round on its own, starting with the blocks as they were when it began. With -1, everything. */
	private static Recording only(Recording from, int index) {
		Recording r = new Recording();
		r.when = from.when;
		r.dimension = from.dimension;
		r.actors.putAll(from.actors);
		if (index < 0) {
			r.baseline.putAll(from.baseline);
			r.changeTicks.addAll(from.changeTicks);
			r.changePositions.addAll(from.changePositions);
			r.changeStates.addAll(from.changeStates);
			r.rounds.addAll(from.rounds);
			r.length = from.length;
			return r;
		}
		Round round = from.rounds.get(index);
		r.baseline.putAll(from.baseline);
		int i = 0;
		while (i < from.changeTicks.size() && from.changeTicks.getInt(i) < round.start) {
			r.baseline.put(from.changePositions.getLong(i), from.changeStates.get(i));
			i++;
		}
		for (; i < from.changeTicks.size() && from.changeTicks.getInt(i) <= round.end; i++) {
			r.changeTicks.add(from.changeTicks.getInt(i));
			r.changePositions.add(from.changePositions.getLong(i));
			r.changeStates.add(from.changeStates.get(i));
		}
		r.rounds.add(round);
		r.length = round.end + 1;
		return r;
	}

	private static CompoundTag write(Recording r, ServerPlayer owner) {
		var ops = owner.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		CompoundTag root = new CompoundTag();
		root.putInt("version", 1);
		root.putString("name", r.name);
		root.putLong("when", r.when);
		root.putString("dim", r.dimension.identifier().toString());
		root.putInt("length", r.length);
		List<BlockState> palette = new ArrayList<>();
		Map<BlockState, Integer> ids = new HashMap<>();
		java.util.function.ToIntFunction<BlockState> idOf = s -> ids.computeIfAbsent(s, k -> {
			palette.add(k);
			return palette.size() - 1;
		});
		long[] basePos = new long[r.baseline.size()];
		int[] baseState = new int[r.baseline.size()];
		int b = 0;
		for (Long2ObjectMap.Entry<BlockState> e : r.baseline.long2ObjectEntrySet()) {
			basePos[b] = e.getLongKey();
			baseState[b++] = idOf.applyAsInt(e.getValue());
		}
		root.putLongArray("base_pos", basePos);
		root.putIntArray("base_state", baseState);
		int[] states = new int[r.changeStates.size()];
		for (int i = 0; i < states.length; i++) states[i] = idOf.applyAsInt(r.changeStates.get(i));
		root.putIntArray("change_t", r.changeTicks.toIntArray());
		root.putLongArray("change_pos", r.changePositions.toLongArray());
		root.putIntArray("change_state", states);
		ListTag paletteTag = new ListTag();
		for (BlockState s : palette) paletteTag.add(NbtUtils.writeBlockState(s));
		root.put("palette", paletteTag);
		ListTag actors = new ListTag();
		for (Actor a : r.actors.values()) {
			CompoundTag t = new CompoundTag();
			t.put("id", new IntArrayTag(UUIDUtil.uuidToIntArray(a.id())));
			t.putString("name", a.name());
			t.put("profile", a.profile().copy());
			actors.add(t);
		}
		root.put("actors", actors);
		ListTag rounds = new ListTag();
		for (Round round : r.rounds) {
			CompoundTag t = new CompoundTag();
			t.putInt("number", round.number);
			t.putString("goal", round.goal);
			t.putLong("center", round.center.asLong());
			t.putInt("start", round.start);
			t.putInt("fight", round.fight);
			t.putInt("end", round.end);
			t.put("knockOuts", new IntArrayTag(round.knockOuts.toIntArray()));
			ListTag tracks = new ListTag();
			for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) {
				Track track = e.getValue();
				CompoundTag tt = new CompoundTag();
				tt.put("id", new IntArrayTag(UUIDUtil.uuidToIntArray(e.getKey())));
				tt.putInt("first", track.first);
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
			rounds.add(t);
		}
		root.put("rounds", rounds);
		return root;
	}

	private Recording load(String id) {
		if (!id.matches("[a-z0-9-]+")) return null;
		Path file = folder().resolve(id + ".dat");
		try {
			CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
			var ops = game.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			Recording r = new Recording();
			r.name = root.getStringOr("name", id);
			r.when = root.getLongOr("when", 0);
			r.dimension = ResourceKey.create(Registries.DIMENSION, Identifier.parse(root.getStringOr("dim", "minecraft:overworld")));
			r.length = root.getIntOr("length", 0);
			List<BlockState> palette = new ArrayList<>();
			for (Tag t : root.getListOrEmpty("palette")) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, (CompoundTag) t));
			long[] basePos = root.getLongArray("base_pos").orElse(new long[0]);
			int[] baseState = root.getIntArray("base_state").orElse(new int[0]);
			for (int i = 0; i < Math.min(basePos.length, baseState.length); i++) r.baseline.put(basePos[i], palette.get(baseState[i]));
			int[] ct = root.getIntArray("change_t").orElse(new int[0]);
			long[] cp = root.getLongArray("change_pos").orElse(new long[0]);
			int[] cs = root.getIntArray("change_state").orElse(new int[0]);
			for (int i = 0; i < Math.min(ct.length, Math.min(cp.length, cs.length)); i++) {
				r.changeTicks.add(ct[i]);
				r.changePositions.add(cp[i]);
				r.changeStates.add(palette.get(cs[i]));
			}
			for (Tag t : root.getListOrEmpty("actors")) {
				CompoundTag a = (CompoundTag) t;
				UUID uuid = UUIDUtil.uuidFromIntArray(a.getIntArray("id").orElse(new int[4]));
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
				for (Tag tt : rt.getListOrEmpty("tracks")) {
					CompoundTag c = (CompoundTag) tt;
					Track track = new Track();
					track.first = c.getIntOr("first", 0);
					track.frames.addElements(0, c.getIntArray("frames").orElse(new int[0]));
					track.gearTicks.addElements(0, c.getIntArray("gear_t").orElse(new int[0]));
					track.gearSlots.addElements(0, c.getIntArray("gear_slot").orElse(new int[0]));
					for (Tag item : c.getListOrEmpty("gear")) track.gearItems.add(item instanceof CompoundTag ct2 && ct2.isEmpty() ? ItemStack.EMPTY : ItemStack.CODEC.parse(ops, item).result().orElse(ItemStack.EMPTY));
					// A damaged file is refused here, instead of failing while it plays.
					if (track.frames.size() % FRAME != 0 || track.gearTicks.size() != track.gearSlots.size() || track.gearTicks.size() != track.gearItems.size()) return null;
					for (int g = 0; g < track.gearSlots.size(); g++) if (track.gearSlots.getInt(g) < 0 || track.gearSlots.getInt(g) >= SLOTS.length) return null;
					round.tracks.put(UUIDUtil.uuidFromIntArray(c.getIntArray("id").orElse(new int[4])), track);
				}
				r.rounds.add(round);
			}
			return r.rounds.isEmpty() ? null : r;
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not read replay {}", id, e);
			return null;
		}
	}

	/** For the tests: how many ticks the last match has, and how many block changes. */
	int[] size() {
		return last == null ? new int[] {0, 0, 0} : new int[] {last.length, last.changeStates.size(), last.rounds.size()};
	}

	int puppets() {
		return playing == null ? 0 : playing.shown.size();
	}
}
