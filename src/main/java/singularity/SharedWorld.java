package singularity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * The server's side: one clock, one set of monoliths, one finale. Clients simulate the rest from what is relayed here,
 * so everyone sees the same story. State lasts as long as the world stays open.
 */
final class SharedWorld {
	/** How long the first player waits for the others before the opening plays. */
	private static final int WAIT_TICKS = 20 * 15;
	private static final float FINALE_LENGTH = 24;
	private static final float SLOW_LENGTH = 5;
	private static final int MAX_RESTS = 256;

	static int clock = -1;
	private static int waited;
	static int monoliths;
	private static float finale = -1, slowUntil = -1;
	private static final Set<UUID> ready = new HashSet<>();
	private static final Map<Integer, Net.Act> rests = new HashMap<>();

	private SharedWorld() {}

	static void register() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> reset());
		ServerTickEvents.END_SERVER_TICK.register(SharedWorld::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ready.remove(handler.player.getUUID());
			broadcast(server, new Net.Act(handler.player.getId(), Net.Act.LEAVE, 0, 0, 0, 0, 0, 0, 0), handler.player);
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.Pose.TYPE, (p, context) -> {
			ServerPlayer player = context.player();
			if (!Singularity.isCanyon(player.level()) || !p.valid()) return;
			broadcast(context.server(), new Net.Pose(player.getId(), p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz(), p.yaw(), p.aimYaw(), p.aimPitch(), p.flags()), player);
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.Act.TYPE, (act, context) -> {
			if (Singularity.isCanyon(context.player().level()) && act.valid()) handle(context.server(), context.player(), act);
		});
	}

	private static void reset() {
		clock = -1;
		waited = 0;
		monoliths = 0;
		finale = slowUntil = -1;
		ready.clear();
		rests.clear();
	}

	private static float now() {
		return clock < 0 ? -1 : clock / 20f;
	}

	private static Net.Sync sync() {
		return new Net.Sync(now(), monoliths, finale, slowUntil);
	}

	private static void handle(MinecraftServer server, ServerPlayer player, Net.Act act) {
		switch (act.kind()) {
			case Net.Act.READY -> {
				ready.add(player.getUUID());
				ServerPlayNetworking.send(player, sync());
				rests.values().forEach(r -> ServerPlayNetworking.send(player, r));
				return;
			}
			case Net.Act.SLOW -> {
				if (now() < slowUntil + 3) return;
				slowUntil = now() + SLOW_LENGTH;
				broadcast(server, sync(), null);
			}
			case Net.Act.MONOLITH -> {
				if (act.target() > 2 || (monoliths & 1 << act.target()) != 0) return;
				monoliths |= 1 << act.target();
				broadcast(server, sync(), null);
			}
			case Net.Act.GATE -> {
				if (monoliths != 7 || finale >= 0) return;
				finale = now();
				broadcast(server, sync(), null);
			}
			case Net.Act.REST -> {
				if (rests.size() < MAX_RESTS || rests.containsKey(act.target())) rests.put(act.target(), act.from(player.getId()));
			}
			case Net.Act.LEAVE -> {
				return;
			}
			default -> {}
		}
		broadcast(server, act.from(player.getId()), player);
	}

	private static void tick(MinecraftServer server) {
		int here = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!Singularity.isCanyon(player.level())) continue;
			here++;
			// The vanilla body is only a passenger here: it must not fall, starve or collide.
			if (!player.isSpectator()) player.setGameMode(GameType.SPECTATOR);
		}
		if (here == 0) return;
		if (clock < 0) {
			if (ready.isEmpty() || (ready.size() < here && ++waited < WAIT_TICKS)) return;
			clock = 0;
			broadcast(server, sync(), null);
			return;
		}
		clock++;
		if (finale >= 0 && now() > finale + FINALE_LENGTH) {
			finale = -1;
			monoliths = 0;
			broadcast(server, sync(), null);
		} else if (clock % 20 == 0) {
			broadcast(server, sync(), null);
		}
	}

	private static void broadcast(MinecraftServer server, CustomPacketPayload payload, ServerPlayer except) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player != except && Singularity.isCanyon(player.level()) && ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
