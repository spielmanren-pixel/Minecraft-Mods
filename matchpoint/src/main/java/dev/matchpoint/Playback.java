package dev.matchpoint;

import dev.matchpoint.Recording.Round;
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
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Shows a recording to everyone. The {@link Stage} is the world as it was, and the {@link Cast} is everyone in it. This
 * is the clock that moves them, and what the buttons do to it. Every round has a stage of its own, which is made ready
 * while the one before is still on. It starts to move once everyone's game has drawn it.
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
	/** The round that's on, or null before the first one. */
	Stage stage;
	/** The one that comes next, while it's made ready: which round, where in it, and how long the last one still stays. */
	private Stage coming;
	private int comingRound, comingAt, stays;
	final Cast cast;
	int roundIndex;
	/** The tick shown now, counted over the whole recording, with what's in between. */
	double cursor;
	int speed = NORMAL;
	boolean paused;
	/** Everything is ready and everyone can see it. */
	boolean started;
	int ticks;
	/** Where to go once the blocks are there, or -1. A jump over a whole round takes more than one tick. */
	private int going = -1;
	/** Ticks for everyone's game to load the skins, before anyone comes on. */
	private int warming;
	/** How long the round waits for everyone's game to draw it, and whose has. */
	private int waited;
	private final Set<UUID> drawn = new HashSet<>();
	/** Longer than this nobody waits for anyone, and this long for a game that can't tell. */
	private static final int LONGEST = 170, BLIND = 40;
	final Map<UUID, Before> viewers = new LinkedHashMap<>();
	/** Whose eyes everyone looks through. Whoever flies around isn't in it. */
	private final Map<UUID, Eyes> eyes = new HashMap<>();
	/** Whose eyes they looked through when the last round ended. They go on with those. */
	private final Map<UUID, UUID> before = new HashMap<>();
	final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
	/** The colors and the time of day there were before, and are again after it. */
	private final Air.Look colors;
	private final long time;

	Playback(Game game, Recording rec, ServerLevel level) {
		this.game = game;
		this.rec = rec;
		this.level = level;
		cast = new Cast(rec, level, this::watchers);
		colors = game.air.now();
		time = game.server.overworld().getOverworldClockTime();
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
		call(0, -1);
	}

	/** Makes a round ready to be shown, at some moment or where a round usually starts. */
	private void call(int index, int at) {
		Round r = rec.rounds.get(index);
		comingRound = index;
		comingAt = Math.clamp(at < 0 ? r.watchFrom() : at, r.start, Math.max(r.start, r.end - 1));
		coming = new Stage(level, r, game.air, comingAt);
		stays = 0;
	}

	/** The next round is ready, so it's on from now. */
	private void enter() {
		Stage last = stage;
		BlockPos was = started ? round().center : null;
		stage = coming;
		coming = null;
		roundIndex = comingRound;
		cursor = comingAt;
		going = -1;
		Round r = round();
		if (last != null) {
			for (ServerPlayer p : watchers()) {
				last.restore(p, stage);
				if (eyesOf(p) != null) before.put(p.getUUID(), eyesOf(p));
				look(p, null);
			}
			last.gone();
		}
		if (!r.air.isEmpty()) game.air.again(level, r);
		if (r.time >= 0) game.setTime(r.time);
		cast.round(r);
		boolean first = !started;
		started = true;
		warming = 12;
		waited = 0;
		drawn.clear();
		if (first) for (ServerPlayer player : List.copyOf(game.server.getPlayerList().getPlayers())) join(player);
		else for (ServerPlayer p : watchers()) {
			tell(p);
			if (!was.closerThan(r.center, 48)) toView(p);
		}
		stage.show(watchers());
		heard = rec.heardAt((int) cursor + 1);
		announce();
		if (first) game.broadcast(Component.literal("Replay of " + (rec.name.isEmpty() ? "the last match" : rec.name) + ". Fly around, or ").withStyle(ChatFormatting.AQUA)
			.append(Component.literal("[look through someone's eyes]").withStyle(st -> st.withColor(ChatFormatting.YELLOW).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand("/watch")))));
	}

	/** Someone's game says that it has drawn everything around them. */
	void drawn(ServerPlayer p) {
		drawn.add(p.getUUID());
	}

	/** Whether it stands still because somebody's game isn't there yet. */
	boolean waits() {
		return started && (warming > 0 || waited < LONGEST && !watchers().stream().allMatch(p -> drawn.contains(p.getUUID()) || bossBar(p) && waited > BLIND));
	}

	private void announce() {
		Round r = round();
		game.note(Component.literal("Round " + r.number).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal(r.goal));
	}

	void join(ServerPlayer player) {
		if (!started || Bots.is(player) || viewers.containsKey(player.getUUID())) return;
		player.closeContainer();
		Menus.close(player);
		viewers.put(player.getUUID(), new Before(player.gameMode(), player.level().dimension(), player.position(), player.getYRot(), player.getXRot()));
		if (player.isSpectator() && player.getCamera() != player) player.setCamera(player);
		player.setGameMode(GameType.SPECTATOR);
		// First, so their game knows that they'll be somewhere else right away.
		tell(player);
		toView(player);
		cast.greet(player);
		stage.greet(player);
		if (bossBar(player)) bar.addPlayer(player);
	}

	/** A place to see everything from, with nothing in the way. */
	private void toView(ServerPlayer player) {
		Vec3 middle = Vec3.atBottomCenterOf(round().center).add(0, 2, 0), eye = view(middle, List.copyOf(viewers.keySet()).indexOf(player.getUUID())), way = middle.subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		player.teleportTo(level, eye.x, eye.y - Flyover.EYES, eye.z, Set.of(), yaw, pitch, true);
		// Whatever is really there goes out of sight.
		level.getChunkSource().move(player);
	}

	/** @param n who asks. Everyone gets a place of their own around the map */
	private Vec3 view(Vec3 middle, int n) {
		double far = Math.clamp((round().airSize > 0 ? round().airSize : 24) * 0.8 + 4, 16, 56);
		for (double high : new double[] {far * 0.45, far * 0.65, far * 0.9, far * 1.3}) for (double out : new double[] {1, 0.75, 1.2}) for (int i = 0; i < 16; i++) {
			double angle = Math.PI / 2 + Math.TAU * (i / 16.0 + n / 7.0);
			Vec3 eye = middle.add(Math.cos(angle) * far * out, high, Math.sin(angle) * far * out);
			if (open(eye, middle)) return eye;
		}
		return middle.add(0, far * 1.6, far * 0.8);
	}

	/** Room for a head, and nothing right in front of it. */
	private boolean open(Vec3 eye, Vec3 middle) {
		for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) if (solid(eye.add(x, y, z))) return false;
		for (double t = 0.03; t < 0.7; t += 0.02) if (solid(eye.lerp(middle, t))) return false;
		return true;
	}

	private boolean solid(Vec3 at) {
		BlockState state = stage.at(BlockPos.containing(at));
		return !state.isAir() && !state.is(Blocks.BARRIER) && !state.is(Blocks.LIGHT);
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
		if (stage != null) stage.restore(p, null);
		cast.dismiss(p);
		bar.removePlayer(p);
		if (ServerPlayNetworking.canSend(p, Net.ReplayMessage.TYPE)) ServerPlayNetworking.send(p, new Net.ReplayMessage(""));
	}

	void end() {
		close();
		game.broadcast(Component.literal("The replay is over.").withStyle(ChatFormatting.GRAY));
		game.note(Component.empty(), Component.literal("Back to the game").withStyle(ChatFormatting.GRAY));
	}

	/** The world and everyone in it the way they are now. */
	void close() {
		for (ServerPlayer p : watchers()) letGo(p);
		if (stage != null) stage.gone();
		if (started) {
			game.air.again(colors);
			game.setTime(time);
		}
		Map<UUID, Before> back = Map.copyOf(viewers);
		viewers.clear();
		for (Map.Entry<UUID, Before> e : back.entrySet()) {
			ServerPlayer player = game.server.getPlayerList().getPlayer(e.getKey());
			if (player == null) continue;
			putBack(player, e.getValue());
			// Everything that's really there can be seen again.
			player.level().getChunkSource().move(player);
		}
		bar.removeAllPlayers();
	}

	/**
	 * Animals, dropped items and arrows that are in the world now aren't part of the replay. Next to the blocks of back then
	 * they would float in the air, so watchers don't see them until it's over. They do see each other.
	 */
	boolean hides(Entity what, ServerPlayer from) {
		return started && viewers.containsKey(from.getUUID()) && what.level() == level && !(what instanceof ServerPlayer p && !Bots.is(p));
	}

	// Going somewhere

	/** Shows everything exactly as it was at tick t. */
	void seek(int t) {
		Round r = round();
		going = Math.clamp(t, r.start, Math.max(r.start, r.end - 1));
		// They want to see more of this one.
		coming = null;
		arrive();
	}

	/** Changes the blocks first. Usually that's done at once, and only a jump over a whole round takes a few ticks. */
	private void arrive() {
		if (going < 0 || !started || !stage.to(going, System.nanoTime() + 25_000_000)) return;
		cursor = going;
		going = -1;
		cast.jump(cursor);
		heard = rec.heardAt((int) cursor + 1);
		follow();
		stage.flush(watchers());
	}

	void goToRound(int index) {
		int wanted = Math.clamp(index, 0, rec.rounds.size() - 1);
		paused = false;
		if (!started || wanted != roundIndex) {
			call(wanted, -1);
			return;
		}
		seek(round().watchFrom());
		announce();
	}

	// Playing

	private int heard;

	void tick() {
		ticks++;
		if (coming != null) {
			if (stays > 0) stays--;
			if (coming.ready(System.nanoTime() + 25_000_000) && stays == 0) enter();
			else if (stays == 0 && ticks % 5 == 0) for (ServerPlayer p : started ? watchers() : game.server.getPlayerList().getPlayers()) Mark.tell(p, Component.literal("Getting the replay ready" + ".".repeat(ticks / 5 % 4)).withStyle(ChatFormatting.AQUA));
			if (!started) return;
		}
		if (waits()) {
			waited++;
			if (warming > 0 && --warming == 0) {
				cast.jump(cursor);
				for (ServerPlayer p : watchers()) if (before.get(p.getUUID()) instanceof UUID whom && cast.on(whom)) look(p, whom);
				before.clear();
			}
			// What's still on its way can't be drawn yet.
			if (stage.sends()) drawn.clear();
			stage.flush(watchers());
			if (warming == 0) follow();
			if (ticks % 5 == 0) tell();
			return;
		}
		cast.tick();
		if (going >= 0) arrive();
		else if (!paused && !(coming != null && stays == 0)) play(SPEEDS[speed]);
		follow();
		if (going < 0) stage.flush(watchers());
		if (ticks % 5 == 0) tell();
		Round r = round();
		// The world's own clock goes on. In here it's always the time of day it was.
		if (ticks % 200 == 0 && r.time >= 0) game.setTime(r.time);
		if (going >= 0 || paused || cursor < r.end - 1 || coming != null) return;
		if (roundIndex + 1 < rec.rounds.size()) {
			// It gets ready while everyone still looks at how this one ended.
			call(roundIndex + 1, -1);
			stays = 50;
			game.note(Component.empty(), Component.literal("Round " + rec.rounds.get(roundIndex + 1).number + " comes next").withStyle(ChatFormatting.AQUA));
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
			stage.to(to, Long.MAX_VALUE);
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
		Eyes own = eyes.get(p.getUUID());
		return own == null ? null : own.whom;
	}

	/** Shows them what someone else saw, or lets them fly around with null. */
	void look(ServerPlayer p, UUID whom) {
		if (Objects.equals(eyesOf(p), whom)) return;
		Eyes was = eyes.remove(p.getUUID());
		if (was != null) was.close(p);
		cast.hide(p, whom);
		if (whom != null) {
			eyes.put(p.getUUID(), new Eyes(level, whom));
			Mark.tell(p, Component.literal("Through the eyes of " + rec.nameOf(whom) + ". Sneak to fly again").withStyle(ChatFormatting.AQUA));
			// They go on from where they were looking.
		} else p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
	}

	/** Takes everyone along with whoever they look through. */
	private void follow() {
		for (Map.Entry<UUID, Eyes> e : List.copyOf(eyes.entrySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(e.getKey());
			if (p == null) continue;
			UUID whom = e.getValue().whom;
			Cast.View view = cast.on(whom) ? cast.view(whom, cursor) : null;
			if (view != null && !p.isShiftKeyDown()) {
				e.getValue().at(p, view);
				continue;
			}
			look(p, null);
			if (view == null) Mark.tell(p, Component.literal(rec.nameOf(whom) + " is out, so you fly around").withStyle(ChatFormatting.AQUA));
		}
	}

	// What it says

	/** Where it is, for the bar on top and for everyone with the mod. */
	void tell() {
		Round r = round();
		bar.setName(status());
		bar.setProgress((float) Math.clamp((cursor - r.start) / Math.max(1, r.end - 1 - r.start), 0, 1));
		bar.setColor(paused ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
		for (ServerPlayer p : watchers()) tell(p);
	}

	private void tell(ServerPlayer p) {
		if (ServerPlayNetworking.canSend(p, Net.ReplayMessage.TYPE)) ServerPlayNetworking.send(p, new Net.ReplayMessage(Settings.GSON.toJson(info(p))));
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
		info.waits = waits();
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
