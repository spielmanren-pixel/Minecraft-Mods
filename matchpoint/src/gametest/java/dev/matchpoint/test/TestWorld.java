package dev.matchpoint.test;

import com.mojang.authlib.GameProfile;
import dev.matchpoint.Phase;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Settings;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Helpers shared by the tests. */
final class TestWorld {
	private TestWorld() {
	}

	/** MATCHPOINT_TESTS can name a few tests ("round" or a map), so they can be split over several processes. */
	static boolean wanted(String name) {
		String only = System.getenv("MATCHPOINT_TESTS");
		return only == null || List.of(only.toUpperCase().split(",")).contains(name.toUpperCase());
	}

	static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		Matchpoint.LOGGER.info("PASS: {}", what);
	}

	static ServerPlayer host(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(p -> !p.getPlainTextName().startsWith("Friend")).findFirst().orElseThrow();
	}

	/** A player without this mod, joined through the normal path. */
	static ServerPlayer join(MinecraftServer server, String name) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}

	static ServerPlayer friend(MinecraftServer server, String name) {
		return server.getPlayerList().getPlayer(name);
	}

	/** Kills a player and, unless they stay on the death screen, clicks Respawn for them. */
	static void kill(TestServerContext server, String name, boolean respawn) {
		server.runOnServer(s -> {
			ServerPlayer player = friend(s, name);
			player.hurtServer(player.level(), player.damageSources().genericKill(), 10_000);
			check(player.isDeadOrDying(), name + " died");
			if (respawn) player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			// A real client says this once it has loaded in. Until then the player can't be hurt.
			if (respawn) player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		});
		int now = server.computeOnServer(MinecraftServer::getTickCount);
		server.waitFor(s -> s.getTickCount() > now + 2, 20);
	}

	static void action(TestServerContext server, String action, Settings settings) {
		server.runOnServer(s -> Matchpoint.game().onAction(host(s), action, settings == null ? "" : settings.toJson()));
	}

	static void waitFor(TestServerContext server, Phase phase, int ticks) {
		server.waitFor(s -> Matchpoint.game().phase() == phase, ticks);
	}

	/** Every block, container and entity near a spot, so before and after can be compared. */
	static Map<String, String> snapshot(ServerLevel level, BlockPos middle, int reach) {
		Map<String, String> result = new TreeMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -12, -reach), middle.offset(reach, 40, reach))) {
			if (level.getBlockState(pos).isAir()) continue;
			result.put(pos.toShortString(), level.getBlockState(pos).toString());
			BlockEntity container = level.getBlockEntity(pos);
			if (container != null) result.put(pos.toShortString() + " data", container.saveWithFullMetadata(level.registryAccess()).toString());
		}
		for (Entity entity : level.getAllEntities()) {
			if (!(entity instanceof ServerPlayer)) result.put(entity.getStringUUID(), entity.getType().toString());
		}
		return result;
	}

	static void same(Map<String, String> before, Map<String, String> after, String what) {
		Map<String, String> wrong = new TreeMap<>();
		before.forEach((k, v) -> {
			if (!v.equals(after.get(k))) wrong.put(k, v + " became " + after.get(k));
		});
		after.forEach((k, v) -> {
			if (!before.containsKey(k)) wrong.put(k, "extra " + v);
		});
		check(wrong.isEmpty(), what + " (" + before.size() + " things compared)" + (wrong.isEmpty() ? "" : " " + wrong.size() + " wrong, e.g. " + wrong.entrySet().stream().limit(8).toList()));
	}
}
