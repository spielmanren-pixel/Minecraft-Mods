package dev.matchpoint;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** The list at the side of the screen. It uses the normal scoreboard, so friends without the mod see it too. */
class Board {
	static final String NAME = "matchpoint";
	/** The same list for games that want it the way the game itself draws it. */
	static final String PLAIN = "bedwars";
	private static final String HEALTH = "matchpoint_health";
	private final MinecraftServer server;
	/** What the world was showing there before, to put back afterwards. */
	private Objective previous;
	private Objective previousBelow;
	/** What the list of players showed before, if anything. Only an empty list is taken over. */
	private Objective previousList;

	record Row(String player, int order, Component name, Component value) {
	}

	Board(MinecraftServer server) {
		this.server = server;
	}

	void show(Component title, List<Row> rows, boolean plain) {
		Scoreboard scoreboard = server.getScoreboard();
		String name = plain ? PLAIN : NAME;
		Objective objective = scoreboard.getObjective(name), other = scoreboard.getObjective(plain ? NAME : PLAIN);
		if (objective == null) {
			if (other == null) previous = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
			else scoreboard.removeObjective(other);
			objective = scoreboard.addObjective(name, ObjectiveCriteria.DUMMY, title, ObjectiveCriteria.RenderType.INTEGER, false, null);
			scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
		}
		if (!objective.getDisplayName().equals(title)) objective.setDisplayName(title);
		// Whoever isn't in the list any more, like someone who now watches, goes.
		java.util.Set<String> now = new java.util.HashSet<>();
		for (Row row : rows) now.add(row.player);
		for (var entry : List.copyOf(scoreboard.listPlayerScores(objective))) {
			if (!now.contains(entry.owner())) scoreboard.resetSinglePlayerScore(ScoreHolder.forNameOnly(entry.owner()), objective);
		}
		for (Row row : rows) {
			ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(row.player), objective);
			score.set(row.order);
			score.display(row.name);
			score.numberFormatOverride(new FixedFormat(row.value));
		}
	}

	/** Lines only one player sees, on top of the ones everyone has. */
	void mine(ServerPlayer p, List<Row> rows) {
		for (Row row : rows) p.connection.send(new ClientboundSetScorePacket(row.player, PLAIN, row.order, Optional.of(row.name), Optional.of(new FixedFormat(row.value))));
	}

	/** Hearts under everyone's name. @param tab whether they're in the list of players too */
	void showHealth(boolean tab) {
		Scoreboard scoreboard = server.getScoreboard();
		if (scoreboard.getObjective(HEALTH) != null) return;
		previousBelow = scoreboard.getDisplayObjective(DisplaySlot.BELOW_NAME);
		Objective objective = scoreboard.addObjective(HEALTH, ObjectiveCriteria.HEALTH, Component.literal("\u2764").withStyle(ChatFormatting.RED), ObjectiveCriteria.RenderType.HEARTS, false, null);
		// The game only fills this in once someone's health changes.
		server.getPlayerList().getPlayers().forEach(p -> scoreboard.getOrCreatePlayerScore(p, objective, true).set((int) Math.ceil(p.getHealth())));
		scoreboard.setDisplayObjective(DisplaySlot.BELOW_NAME, objective);
		if (!tab) return;
		previousList = scoreboard.getDisplayObjective(DisplaySlot.LIST);
		if (previousList == null) scoreboard.setDisplayObjective(DisplaySlot.LIST, objective);
	}

	void hide() {
		Scoreboard scoreboard = server.getScoreboard();
		Objective health = scoreboard.getObjective(HEALTH);
		if (health != null) {
			scoreboard.removeObjective(health);
			if (previousBelow != null && scoreboard.getObjectives().contains(previousBelow)) scoreboard.setDisplayObjective(DisplaySlot.BELOW_NAME, previousBelow);
			previousBelow = null;
			previousList = null;
		}
		Objective objective = scoreboard.getObjective(scoreboard.getObjective(NAME) != null ? NAME : PLAIN);
		if (objective == null) return;
		scoreboard.removeObjective(objective);
		if (previous != null && scoreboard.getObjectives().contains(previous)) scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, previous);
		previous = null;
	}
}
