package dev.matchpoint;

import dev.matchpoint.Recording.Round;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Shows a recording to everyone. The {@link Stage} is the world as it was, and the {@link Cast} is everyone in it. This
 * is the clock that moves them, and what the buttons do to it.
 */
final class Playback {
	static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4};
	private static final int NORMAL = 2;

	/** Where they stood before the replay, to put them back. */
	private record Before(GameType mode, ResourceKey<Level> level, Vec3 pos, float yaw, float pitch) {
	}

	final Game game;
	final Recording rec;
	final ServerLevel level;
	final Stage stage;
	final Cast cast;
	int roundIndex;
	/** The tick shown now, counted over the whole recording, with what's in between. */
	double cursor;
	int speed = NORMAL;
	boolean paused;
	/** Everything is ready and everyone can see it. */
	boolean started;
	int ticks;
	/** How many of the block changes are shown. */
	private int applied;
	/** Where to go once the blocks are there, or -1. A jump over a whole round takes more than one tick. */
	private int going = -1;
	/** Ticks for everyone's game to load the skins, before anyone comes on. */
	private int warming;
	final Map<UUID, Before> viewers = new LinkedHashMap<>();
	/** Whose eyes everyone looks through. Whoever flies around isn't in it. */
	private final Map<UUID, UUID> eyes = new HashMap<>();
	/** Things that are really in the world and don't belong in the replay. */
	private final Set<Entity> hidden = new HashSet<>();
	final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
	/** Whether the colors of the map are only here for this. */
	private boolean colored;
	/** Ticks until the next round starts by itself, or 0. */
	private int nextIn;

	Playback(Game game, Recording rec, ServerLevel level) {
		this.game = game;
		this.rec = rec;
		this.level = level;
		stage = new Stage(level, rec.extras, game.air);
		cast = new Cast(rec, level, this::watchers);
	}

	Round round() {
		return rec.rounds.get(roundIndex);
	}

	Collection<ServerPlayer> watchers() {
		return viewers.keySet().stream().map(id -> game.server.getPlayerList().getPlayer(id)).filter(p -> p != null).toList();
	}

	void send(Packet<? super ClientGamePacketListener> packet) {
		for (ServerPlayer p : watchers()) if (p.level() == level) p.connection.send(packet);
	}

	// Beginning

	/** Nobody goes anywhere until the first picture is ready. */
	void begin() {
		colored = game.air.again(level, rec);
		cast.round(round());
		cursor = round().watchFrom();
		// The world has been put back since, so it starts from before the match.
		Long2ObjectOpenHashMap<BlockState> then = new Long2ObjectOpenHashMap<>(rec.baseline);
		applied = rec.changesAt((int) cursor);
		for (int i = 0; i < applied; i++) then.put(rec.changePositions.getLong(i), rec.changeStates.get(i));
		first = then.long2ObjectEntrySet().iterator();
		it.unimi.dsi.fastutil.longs.LongOpenHashSet places = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		for (it.unimi.dsi.fastutil.longs.LongIterator i = then.keySet().iterator(); i.hasNext();) places.add(net.minecraft.world.level.ChunkPos.pack(BlockPos.of(i.nextLong())));
		chunks = places.iterator();
	}

	/** Parts of the world to copy first. They may have to come from the disk. */
	private it.unimi.dsi.fastutil.longs.LongIterator chunks;

	private java.util.Iterator<Long2ObjectMap.Entry<BlockState>> first;

	/** Makes everything ready, a little every tick. True once it can be shown. */
	final boolean ready() {
		return prepare(System.nanoTime() + 25_000_000);
	}

	private boolean prepare(long until) {
		while (chunks != null && chunks.hasNext()) {
			stage.load(chunks.nextLong());
			if (System.nanoTime() > until) return false;
		}
		if (first != null) {
			for (int n = 0; first.hasNext(); n++) {
				if ((n & 255) == 255 && System.nanoTime() > until) return false;
				Long2ObjectMap.Entry<BlockState> e = first.next();
				stage.set(e.getLongKey(), e.getValue());
			}
			first = null;
		}
		if (going >= 0) {
			if (!blocks(going, until)) return false;
			cursor = going;
			going = -1;
		}
		return stage.work(until);
	}

	/** Changes the blocks to how they were at tick t, forward or back. False when that takes longer than there's time for. */
	private boolean blocks(int t, long until) {
		int n = 0;
		while (applied < rec.changeTicks.size() && rec.changeTicks.getInt(applied) <= t) {
			stage.set(rec.changePositions.getLong(applied), rec.changeStates.get(applied));
			applied++;
			if ((++n & 255) == 0 && System.nanoTime() > until) return false;
		}
		while (applied > 0 && rec.changeTicks.getInt(applied - 1) > t) {
			applied--;
			stage.set(rec.changePositions.getLong(applied), rec.changeBefore.get(applied));
			if ((++n & 255) == 0 && System.nanoTime() > until) return false;
		}
		return true;
	}

	/** The curtain goes up. */
	void raise() {
		started = true;
		for (ServerPlayer player : List.copyOf(game.server.getPlayerList().getPlayers())) join(player);
		stage.show(watchers());
		heard = rec.heardAt((int) cursor + 1);
		warming = 12;
		announce();
		game.broadcast(Component.literal("Replay of " + (rec.name.isEmpty() ? "the last match" : rec.name) + ". Fly around, or ").withStyle(ChatFormatting.AQUA)
			.append(Component.literal("[look through someone's eyes]").withStyle(st -> st.withColor(ChatFormatting.YELLOW).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand("/watch")))));
	}

	private void announce() {
		Round r = round();
		game.title(Component.literal("Round " + r.number).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal(r.goal), 40);
		game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
	}

	void join(ServerPlayer player) {
		if (!started || viewers.containsKey(player.getUUID())) return;
		player.closeContainer();
		Menus.close(player);
		viewers.put(player.getUUID(), new Before(player.gameMode(), player.level().dimension(), player.position(), player.getYRot(), player.getXRot()));
		player.setGameMode(GameType.SPECTATOR);
		toView(player);
		cast.greet(player);
		stage.greet(player);
		if (bossBar(player)) bar.addPlayer(player);
	}

	/** A place to see everything from. */
	void toView(ServerPlayer player) {
		BlockPos c = round().center;
		player.teleportTo(level, c.getX() + 0.5, c.getY() + 14, c.getZ() + 26.5, Set.of(), 180, 28, true);
	}

	/** Whoever has the mod gets a better one, on their own screen. */
	private static boolean bossBar(ServerPlayer player) {
		return !ServerPlayNetworking.canSend(player, Net.ReplayMessage.TYPE);
	}

	// Ending

	void leave(ServerPlayer player) {
		Before before = viewers.get(player.getUUID());
		if (before == null) return;
		letGo(player);
		viewers.remove(player.getUUID());
		putBack(player, before);
	}

	private void putBack(ServerPlayer player, Before before) {
		ServerLevel to = game.server.getLevel(before.level());
		if (to == null) to = game.server.overworld();
		player.teleportTo(to, before.pos().x, before.pos().y, before.pos().z, Set.of(), before.yaw(), before.pitch(), true);
		player.setGameMode(before.mode());
	}

	/** Their game shows the world as it is again. */
	private void letGo(ServerPlayer p) {
		look(p, null);
		stage.restore(p);
		cast.dismiss(p);
		bar.removePlayer(p);
		if (ServerPlayNetworking.canSend(p, Net.ReplayMessage.TYPE)) ServerPlayNetworking.send(p, new Net.ReplayMessage(""));
	}

	void end() {
		close();
		game.broadcast(Component.literal("The replay is over.").withStyle(ChatFormatting.GRAY));
		game.title(Component.empty(), Component.literal("Back to the game").withStyle(ChatFormatting.GRAY), 30);
		game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8f);
	}

	/** The world and everyone in it the way they are now. */
	void close() {
		for (ServerPlayer p : watchers()) letGo(p);
		stage.gone();
		if (colored) game.air.end();
		// Whatever was hidden is shown again by the game itself.
		for (Entity e : hidden) {
			if (e.isRemoved() || e.level() != level) continue;
			level.getChunkSource().removeEntity(e);
			level.getChunkSource().addEntity(e);
		}
		hidden.clear();
		Map<UUID, Before> back = Map.copyOf(viewers);
		viewers.clear();
		for (Map.Entry<UUID, Before> e : back.entrySet()) {
			ServerPlayer player = game.server.getPlayerList().getPlayer(e.getKey());
			if (player != null) putBack(player, e.getValue());
		}
		bar.removeAllPlayers();
	}

	/**
	 * Animals, dropped items and arrows that are in the world now aren't part of the replay. Next to the blocks of
	 * back then they would float in the air, so watchers don't see them until it's over.
	 */
	final void hide() {
		BlockPos c = round().center;
		var box = net.minecraft.world.phys.AABB.ofSize(Vec3.atCenterOf(c), 320, 512, 320);
		List<Entity> all = level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !e.isRemoved() && e.shouldBeSaved());
		if (all.isEmpty()) return;
		int[] ids = new int[all.size()];
		for (int i = 0; i < ids.length; i++) {
			ids[i] = all.get(i).getId();
			hidden.add(all.get(i));
		}
		send(new ClientboundRemoveEntitiesPacket(ids));
	}

	// Going somewhere

	/** Shows everything exactly as it was at tick t. */
	void seek(int t) {
		Round r = round();
		going = Math.clamp(t, r.start, Math.max(r.start, r.end - 1));
		nextIn = 0;
		arrive();
	}

	/** Changes the blocks first. Usually that's done at once, and only a jump over a whole round takes a few ticks. */
	private void arrive() {
		if (going < 0 || !started || !blocks(going, System.nanoTime() + 25_000_000)) return;
		cursor = going;
		going = -1;
		cast.jump(cursor);
		heard = rec.heardAt((int) cursor + 1);
		follow();
		stage.flush(watchers());
	}

	void goToRound(int index, boolean fromStart) {
		BlockPos was = round().center;
		roundIndex = Math.clamp(index, 0, rec.rounds.size() - 1);
		cast.round(round());
		seek(fromStart ? round().start : round().watchFrom());
		paused = false;
		if (!started) return;
		for (ServerPlayer p : watchers()) if (!was.closerThan(round().center, 48)) toView(p);
		announce();
	}

	// Playing

	private int heard;

	void tick() {
		ticks++;
		if (!started) {
			boolean ready = ready();
			if (ticks % 5 == 0) for (ServerPlayer p : game.server.getPlayerList().getPlayers()) Mark.tell(p, Component.literal("Getting the replay ready" + ".".repeat(ticks / 5 % 4)).withStyle(ChatFormatting.AQUA));
			if (!ready) return;
			raise();
			return;
		}
		if (warming > 0) {
			if (--warming == 0) {
				cast.jump(cursor);
				follow();
			}
			stage.flush(watchers());
			return;
		}
		cast.tick();
		if (ticks % 10 == 1) hide();
		if (going >= 0) arrive();
		else if (!paused) play(SPEEDS[speed]);
		follow();
		if (going < 0) stage.flush(watchers());
		if (ticks % 5 == 0) tell();
		Round r = round();
		if (nextIn > 0 && !paused && --nextIn == 0) {
			goToRound(roundIndex + 1, false);
			return;
		}
		if (going >= 0 || paused || cursor < r.end - 1 || nextIn > 0) return;
		if (roundIndex + 1 < rec.rounds.size()) {
			nextIn = 60;
			game.title(Component.empty(), Component.literal("Round " + rec.rounds.get(roundIndex + 1).number + " comes next").withStyle(ChatFormatting.AQUA), 45);
		} else {
			paused = true;
			for (ServerPlayer p : watchers()) if (game.mayControl(p)) p.sendSystemMessage(Component.literal("That was the whole match. ").withStyle(ChatFormatting.GRAY)
				.append(button("[Once more]", "/replay again")).append(Component.literal("  "))
				.append(button("[Stop]", "/replay stop")));
		}
	}

	private static Component button(String text, String command) {
		return Component.literal(text).withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand(command)));
	}

	/** A piece of the recording, as long as one tick at this speed. */
	void play(double by) {
		Round r = round();
		double next = Math.min(cursor + by, r.end - 1);
		int from = (int) cursor, to = (int) next;
		cursor = next;
		for (int t = from + 1; t <= to; t++) cast.happened(t, by > 2);
		if (to > from) {
			blocks(to, Long.MAX_VALUE);
			hear(to, by);
		}
		cast.move(cursor);
	}

	/** Lower and slower in slow motion. At high speed it would only be noise. */
	private void hear(int to, double by) {
		int most = by > 2 ? 0 : 24;
		for (; heard < rec.heard.size() && rec.heardTicks.getInt(heard) <= to; heard++) {
			if (most-- <= 0) continue;
			Packet<? super ClientGamePacketListener> packet = rec.heard.get(heard);
			if (by < 1 && packet instanceof ClientboundSoundPacket s) packet = new ClientboundSoundPacket(s.getSound(), s.getSource(), s.getX(), s.getY(), s.getZ(), s.getVolume(), (float) Math.max(0.5, s.getPitch() * (0.6 + 0.4 * by)), s.getSeed());
			send(packet);
		}
	}

	// Whose eyes

	/** Null when they fly around. */
	UUID eyesOf(ServerPlayer p) {
		return eyes.get(p.getUUID());
	}

	/** Shows them what someone else saw, or lets them fly around with null. */
	void look(ServerPlayer p, UUID whom) {
		if (Objects.equals(eyesOf(p), whom)) return;
		LivingEntity doll = whom == null ? null : cast.doll(whom);
		if (doll != null) {
			eyes.put(p.getUUID(), whom);
			p.connection.send(new ClientboundSetCameraPacket(doll));
			Mark.tell(p, Component.literal("Through the eyes of " + rec.nameOf(whom) + ". Sneak to fly again").withStyle(ChatFormatting.AQUA));
		} else if (eyes.remove(p.getUUID()) != null) {
			p.connection.send(new ClientboundSetCameraPacket(p));
			// They go on from where they were looking.
			p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
		}
	}

	/** Takes everyone along with whoever they look through. */
	private void follow() {
		for (Map.Entry<UUID, UUID> e : List.copyOf(eyes.entrySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(e.getKey());
			if (p == null) continue;
			if (p.isShiftKeyDown() && ticks % 2 == 0) {
				look(p, null);
				continue;
			}
			UUID whom = e.getValue();
			LivingEntity through = cast.on(whom) ? cast.doll(whom) : null;
			if (through == null) {
				look(p, null);
				Mark.tell(p, Component.literal(rec.nameOf(whom) + " is out, so you fly around").withStyle(ChatFormatting.AQUA));
				continue;
			}
			// Someone who comes back after they died is new to everyone's game.
			if (ticks % 10 == 0) p.connection.send(new ClientboundSetCameraPacket(through));
			// The part of the world around them has to come along.
			p.absSnapTo(through.getX(), through.getY() + 1.62, through.getZ(), through.getYHeadRot(), through.getXRot());
			level.getChunkSource().move(p);
		}
	}

	// What it says

	/** Where it is, for the bar on top and for everyone with the mod. */
	void tell() {
		Round r = round();
		bar.setName(status());
		bar.setProgress((float) Math.clamp((cursor - r.start) / Math.max(1, r.end - 1 - r.start), 0, 1));
		bar.setColor(paused ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
		for (ServerPlayer p : watchers()) {
			if (!ServerPlayNetworking.canSend(p, Net.ReplayMessage.TYPE)) continue;
			ServerPlayNetworking.send(p, new Net.ReplayMessage(Settings.GSON.toJson(info(p))));
		}
	}

	private ReplayInfo info(ServerPlayer p) {
		Round r = round();
		ReplayInfo info = new ReplayInfo();
		info.name = rec.name;
		info.controls = game.mayControl(p);
		info.round = roundIndex;
		for (Round other : rec.rounds) info.rounds.add("Round " + other.number + ": " + other.goal);
		info.at = cursor - r.start;
		info.length = r.end - 1 - r.start;
		info.fight = r.fightOrStart() - r.start;
		info.paused = paused;
		info.speed = SPEEDS[speed];
		for (int i = 0; i < r.knockOuts.size(); i++) info.marks.add(r.knockOuts.getInt(i) - r.start);
		info.whom = eyesOf(p) == null ? "" : eyesOf(p).toString();
		for (UUID id : r.tracks.keySet()) info.players.add(new ReplayInfo.Who(id.toString(), rec.nameOf(id), cast.on(id)));
		return info;
	}

	Component status() {
		Round r = round();
		int now = Math.max(0, (int) cursor - r.start) / 20, all = Math.max(0, r.end - r.start) / 20;
		return Mark.bar("Round " + r.number + (rec.rounds.size() > 1 ? " of " + rec.rounds.size() : "") + ", " + (paused ? "paused" : speedText().toLowerCase(java.util.Locale.ROOT)), clock(now) + " / " + clock(all)).withStyle(paused ? ChatFormatting.YELLOW : ChatFormatting.AQUA);
	}

	String speedText() {
		double s = SPEEDS[speed];
		return s == 1 ? "Normal speed" : (s == (int) s ? String.valueOf((int) s) : String.valueOf(s)) + "x speed";
	}

	static String clock(int seconds) {
		return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}
}
