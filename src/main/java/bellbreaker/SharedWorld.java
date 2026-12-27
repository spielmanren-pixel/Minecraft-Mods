package bellbreaker;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.joml.Vector3f;
import bellbreaker.home.Homecoming;
import bellbreaker.world.Canyon;

/** The server's side: one clock, one journey and one set of creatures for everybody in the world. */
final class SharedWorld {
	/** How long the first player waits for the others before the opening plays. */
	private static final int WAIT_TICKS = 20 * 15;
	private static final float FINALE_LENGTH = 32;
	private static final float SLOW_LENGTH = 9;
	private static final int MAX_RESTS = 256;

	/** Length of the opening, in ticks. */
	private static final int OPENING = 44 * 20;

	static int clock = -1;
	private static int waited;
	static Progress progress;
	static Story story;
	private static CompletableFuture<Canyon> canyon;
	private static float finale = -1, slowUntil = -1, stageAt = -999;
	private static final Set<UUID> ready = new HashSet<>();
	private static final Map<Integer, Net.Act> rests = new HashMap<>();

	private SharedWorld() {}

	static void register() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> reset());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> reset());
		ServerTickEvents.END_SERVER_TICK.register(SharedWorld::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ready.remove(handler.player.getUUID());
			if (story != null) story.players.remove(handler.player.getId());
			broadcast(server, new Net.Act(handler.player.getId(), Net.Act.LEAVE, 0, 0, 0, 0, 0, 0, 0), handler.player);
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.Pose.TYPE, (p, context) -> {
			ServerPlayer player = context.player();
			if (!Bellbreaker.isCanyon(player.level()) || !p.valid()) return;
			if (story != null) {
				Story.Player at = story.players.computeIfAbsent(player.getId(), id -> new Story.Player());
				at.pos.set(p.x(), p.y(), p.z());
				at.vel.set(p.vx(), p.vy(), p.vz());
				at.placed = true;
			}
			broadcast(context.server(), new Net.Pose(player.getId(), p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz(), p.yaw(), p.aimYaw(), p.aimPitch(), p.flags()), player);
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.Act.TYPE, (act, context) -> {
			if (Bellbreaker.isCanyon(context.player().level()) && act.valid()) handle(context.server(), context.player(), act);
		});
	}

	private static void reset() {
		Homecoming.reset();
		clock = -1;
		waited = 0;
		progress = null;
		story = null;
		canyon = null;
		finale = slowUntil = -1;
		stageAt = -999;
		ready.clear();
		rests.clear();
	}

	private static float now() {
		return clock < 0 ? -1 : clock / 20f;
	}

	private static Net.Sync sync() {
		if (progress == null) return new Net.Sync(now(), 0, stageAt, finale, slowUntil, 0, false, 0, 0);
		return new Net.Sync(now(), progress.stage, stageAt, finale, slowUntil, progress.found, progress.won, progress.ticks / 20, progress.falls);
	}

	private static void handle(MinecraftServer server, ServerPlayer player, Net.Act act) {
		if (story == null && act.kind() != Net.Act.READY) return;
		switch (act.kind()) {
			case Net.Act.READY -> {
				ready.add(player.getUUID());
				ServerPlayNetworking.send(player, sync());
				rests.values().forEach(r -> ServerPlayNetworking.send(player, r));
				return;
			}
			case Net.Act.SLOW -> {
				if (progress.stage < 4 || now() < slowUntil || !story.pay(player.getId())) return;
				slowUntil = now() + SLOW_LENGTH;
				broadcast(server, sync(), null);
			}
			case Net.Act.BELL -> {
				// Only the next bell answers, and only between fights.
				if (act.target() > 2 || progress.stage != act.target() * 2 || !story.calm(canyon.join().bell(act.target()), act.target() == 1)) return;
				advance(server, progress.stage + 1);
				return;
			}
			case Net.Act.GATE -> {
				if (progress.stage != 8 || finale >= 0 || progress.won) return;
				finale = now();
				broadcast(server, sync(), null);
			}
			case Net.Act.HIT -> {
				story.hit(act.target(), new Vector3f(act.d(), act.e(), act.f()), act.a() > 1, player.getId());
				return;
			}
			case Net.Act.SAC -> {
				story.sac(act.target(), (int) act.a(), player.getId());
				return;
			}
			case Net.Act.HURT -> {
				story.hurt(player.getId(), act.target());
				return;
			}
			case Net.Act.SLAM -> {
				story.slam(new Vector3f(act.a(), act.b(), act.c()), act.d(), player.getId());
			}
			case Net.Act.HEAL -> {
				if (!story.heal(player.getId())) return;
			}
			case Net.Act.HOLE -> {
				if (progress.stage < 2 || !story.pay(player.getId())) return;
				story.hole(new Vector3f(act.a(), act.b(), act.c()));
			}
			case Net.Act.FIND -> {
				int bit = 1 << act.target();
				Story.Player who = story.players.get(player.getId());
				if (act.target() >= Canyon.PIECES.length || (progress.found & bit) != 0 || who == null || who.pos.distance(canyon.join().piece(act.target())) > 6) return;
				progress.found |= bit;
				progress.setDirty();
				story.found(progress.found);
				broadcast(server, act.from(player.getId()), null);
				broadcast(server, sync(), null);
				return;
			}
			case Net.Act.REST -> {
				if (rests.size() < MAX_RESTS || rests.containsKey(act.target())) rests.put(act.target(), act.from(player.getId()));
			}
			case Net.Act.LEAVE, Net.Act.KILLED, Net.Act.SPIT, Net.Act.STOMP, Net.Act.RETURN, Net.Act.BURST, Net.Act.BLAST, Net.Act.DROP -> {
				return;
			}
			default -> {}
		}
		broadcast(server, act.from(player.getId()), player);
	}

	private static void tell(MinecraftServer server, Net.Act act) {
		broadcast(server, act, null);
		// Someone who joins later finds the fallen stones lying where they fell.
		if (act.kind() == Net.Act.DROP) rests.put(-1 - act.target(), new Net.Act(-1, Net.Act.DROP, act.target(), act.a(), act.b(), act.c(), 0, 0, 0));
	}

	static void advance(MinecraftServer server, int stage) {
		progress.set(stage, true);
		stageAt = now();
		story.setStage(stage);
		broadcast(server, sync(), null);
	}

	private static void tick(MinecraftServer server) {
		Homecoming.tick(server);
		if (Homecoming.possible(server) && Homecoming.chapter(server).begun) {
			for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) if (Bellbreaker.isCanyon(player.level())) Homecoming.send(player);
			return;
		}
		int here = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!Bellbreaker.isCanyon(player.level())) continue;
			here++;
			// The vanilla body is only a passenger here: it must not fall, starve or collide.
			if (!player.isSpectator()) player.setGameMode(GameType.SPECTATOR);
		}
		if (here == 0) return;
		if (clock < 0) {
			if (canyon == null) canyon = CompletableFuture.supplyAsync(Canyon::get);
			if (progress == null) {
				progress = Progress.load(server);
				// A fight that was interrupted starts again from its bell.
				progress.set(progress.stage & ~1, progress.arrived);
			}
			if (ready.isEmpty() || !canyon.isDone() || (ready.size() < here && ++waited < WAIT_TICKS)) return;
			story = new Story(canyon.join(), progress.stage, act -> tell(server, act), stage -> advance(server, stage));
			story.found(progress.found);
			clock = progress.arrived ? OPENING + 40 : 0;
			broadcast(server, sync(), null);
			return;
		}
		clock++;
		if (finale >= 0) Homecoming.prepare(server);
		if (finale >= 0 && now() > finale + FINALE_LENGTH) {
			finale = -1;
			progress.won = true;
			progress.setDirty();
			if (Homecoming.possible(server)) {
				Homecoming.begin(server);
				return;
			}
			broadcast(server, sync(), null);
		} else if (clock % 20 == 0) {
			broadcast(server, sync(), null);
		}
		if (clock > OPENING && finale < 0) {
			if (!progress.arrived) progress.set(progress.stage, true);
			story.tick(0.05f, now() < slowUntil);
			progress.falls += story.takeFalls();
			if (!progress.won && ++progress.ticks % 100 == 0) progress.setDirty();
			if (clock % 2 == 0) broadcast(server, story.snapshot(), null);
		}
	}

	private static void broadcast(MinecraftServer server, CustomPacketPayload payload, ServerPlayer except) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player != except && Bellbreaker.isCanyon(player.level()) && ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
