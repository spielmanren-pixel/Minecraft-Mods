package dev.matchpoint.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/** Only on the try-out branch: what this player sends, by kind, every second. */
public final class Sends {
	private static final Map<String, Integer> NOW = new ConcurrentHashMap<>();
	private static int ticks, most;
	private static boolean told;

	public static void count(Connection c, Packet<?> p) {
		if (c.getSending() != PacketFlow.SERVERBOUND) return;
		NOW.merge(p instanceof net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket own ? "own " + own.payload().type().id() : p.type().id().getPath(), 1, Integer::sum);
	}

	static void tick() {
		if (++ticks % 20 != 0) return;
		int all = NOW.values().stream().mapToInt(i -> i).sum();
		if (all > most || all > 90) {
			most = Math.max(most, all);
			dev.matchpoint.ProbeServer.say("SENDS " + all + " in a second, " + new java.util.TreeMap<>(NOW));
		}
		NOW.clear();
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (!told && server != null) {
			told = true;
			dev.matchpoint.ProbeServer.say("LIMIT " + server.getRateLimitPacketsPerSecond());
		}
	}
}
