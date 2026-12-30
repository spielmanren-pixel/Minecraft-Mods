package dev.matchpoint;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

/** Names in the list of players (Tab), with how many games in a row someone has won behind them. */
public final class TabNames {
	private final Game game;
	/** What everyone reads behind each name now. */
	private final Map<UUID, String> shown = new HashMap<>();

	TabNames(Game game) {
		this.game = game;
	}

	private int row(ServerPlayer p) {
		Stats.Line l = Bots.is(p) ? null : game.stats.of(p.getStringUUID());
		return l == null ? 0 : l.row;
	}

	/** What stands there for someone, or null for just their name. */
	public Component of(ServerPlayer p) {
		int row = game.settings.tabInfo ? row(p) : 0;
		if (row < 2) return null;
		return PlayerTeam.formatNameForTeam(p.getTeam(), p.getName()).append(Component.literal("  " + row + " wins in a row").withStyle(ChatFormatting.GOLD));
	}

	/** Once a second: tells everyone when something changed, like the color of a team. */
	void tick() {
		List<ServerPlayer> all = game.server.getPlayerList().getPlayers();
		for (ServerPlayer p : all) {
			Component name = of(p);
			String now = name == null ? "" : name.getString() + (p.getTeam() == null ? "" : p.getTeam().getName());
			String before = shown.put(p.getUUID(), now);
			if (before == null ? now.isEmpty() : before.equals(now)) continue;
			game.server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), List.of(p)));
		}
		shown.keySet().removeIf(id -> game.server.getPlayerList().getPlayer(id) == null);
	}
}
