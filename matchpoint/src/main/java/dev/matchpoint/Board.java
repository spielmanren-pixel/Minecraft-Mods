package dev.matchpoint;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** The list at the side of the screen. It uses the normal scoreboard, so friends without the mod see it too. */
class Board {
	private static final String NAME = "matchpoint";
	private final MinecraftServer server;
	/** What the world was showing there before, to put back afterwards. */
	private Objective previous;

	record Row(String player, int order, Component name, Component value) {
	}

	Board(MinecraftServer server) {
		this.server = server;
	}

	void show(Component title, List<Row> rows) {
		Scoreboard scoreboard = server.getScoreboard();
		Objective objective = scoreboard.getObjective(NAME);
		if (objective == null) {
			previous = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
			objective = scoreboard.addObjective(NAME, ObjectiveCriteria.DUMMY, title, ObjectiveCriteria.RenderType.INTEGER, false, null);
			scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
		}
		if (!objective.getDisplayName().equals(title)) objective.setDisplayName(title);
		for (Row row : rows) {
			ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(row.player), objective);
			score.set(row.order);
			score.display(row.name);
			score.numberFormatOverride(new FixedFormat(row.value));
		}
	}

	void hide() {
		Scoreboard scoreboard = server.getScoreboard();
		Objective objective = scoreboard.getObjective(NAME);
		if (objective == null) return;
		scoreboard.removeObjective(objective);
		if (previous != null && scoreboard.getObjectives().contains(previous)) scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, previous);
		previous = null;
	}
}
