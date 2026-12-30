package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Colored fields on the square, one for each team, while the game that's chosen has any. Stand on one to be on that team. */
final class Fields {
	private static final double OUT = 7.2, WIDE = 2.6;
	private final Lobby lobby;
	private final Game game;
	private final List<Entity> made = new ArrayList<>(), names = new ArrayList<>();
	private int teams;
	private String shown = "";

	Fields(Lobby lobby) {
		this.lobby = lobby;
		game = lobby.game;
	}

	/** How many teams people can choose from in the game that would start now. */
	private int wanted() {
		Settings s = game.menus.startSettings();
		return s.pickTeams && !s.againstBots() && s.matchMode != Settings.MatchMode.KNOCKOUT && game.bots.people().size() > 1 ? s.teamCount() : 0;
	}

	/** They stand in a half circle, so nobody walks over them on the way in. */
	private Vec3 at(int i) {
		double a = Math.PI + Math.PI * (i + 0.5) / teams;
		return lobby.at(Math.cos(a) * OUT, 0, LobbyMap.SQUARE_Z + Math.sin(a) * OUT);
	}

	void tick() {
		int now = wanted();
		if (now != teams || made.stream().anyMatch(Entity::isRemoved)) {
			clean();
			teams = now;
			for (int i = 0; i < teams; i++) made.add(Displays.carpet(game.arenaLevel(), at(i), Play.block(BedMaps.COLORS[i % BedMaps.COLORS.length] + "_concrete").defaultBlockState(), (float) WIDE));
		}
		if (teams == 0) return;
		for (ServerPlayer p : game.bots.people()) {
			if (p.isSpectator() || lobby.at(p) != null) continue;
			for (int i = 0; i < teams; i++) if (Math.abs(p.getX() - at(i).x) < WIDE / 2 && Math.abs(p.getZ() - at(i).z) < WIDE / 2 && Math.abs(p.getY() - at(i).y) < 1 && game.teamWish(p.getUUID()) != i) game.wish(p, i);
		}
		List<Integer> on = new ArrayList<>();
		for (int i = 0; i < teams; i++) {
			int team = i;
			on.add((int) game.bots.people().stream().filter(p -> game.teamWish(p.getUUID()) == team).count());
		}
		if (shown.equals(on.toString())) return;
		shown = on.toString();
		for (int i = 0; i < teams; i++) {
			Component text = Component.literal(Game.TEAM_NAMES.get(i)).withStyle(Game.TEAM_CHAT.get(i), ChatFormatting.BOLD).append(Component.literal(on.get(i) == 0 ? "" : "\n" + on.get(i)).withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false)));
			if (names.size() > i) Displays.say(names.get(i), text);
			else names.add(Displays.text(game.arenaLevel(), at(i).add(0, 2.2, 0), text, 1));
		}
	}

	void clean() {
		made.forEach(Displays::remove);
		names.forEach(Displays::remove);
		made.clear();
		names.clear();
		teams = 0;
		shown = "";
	}
}
