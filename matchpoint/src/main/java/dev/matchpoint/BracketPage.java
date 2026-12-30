package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Who fights whom in a tournament, as a page of pictures: one row for each stage, and the final at the bottom. */
final class BracketPage {
	/** Where a row's pictures go, so they stand evenly with the middle in the middle. */
	private static final int[][] PLACES = {{}, {4}, {2, 6}, {1, 4, 7}, {1, 3, 5, 7}, {0, 2, 4, 6, 8}, {1, 2, 3, 5, 6, 7}, {1, 2, 3, 4, 5, 6, 7}, {0, 1, 2, 3, 5, 6, 7, 8}};

	private BracketPage() {
	}

	static void draw(Game game, ServerPlayer p, Chest page) {
		Bracket bracket = game.lastBracket();
		if (bracket == null) return;
		int row = bracket.stages.size() > 4 ? 0 : 1;
		if (row == 1) page.put(4, Chest.shining(Chest.picture("golden_helmet", Component.literal(bracket.champion() == null ? "Tournament" : bracket.champion().name()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), List.of(
			gray(bracket.champion() != null ? "Won the tournament!" : bracket.next() == null ? "The tournament is over" : "Next: " + bracket.line(bracket.next())),
			gray(bracket.needed > 1 ? "Whoever wins " + bracket.needed + " rounds goes on" : "One round each")))), (Chest.Click) null);
		for (List<Bracket.Tie> stage : bracket.stages) {
			for (int from = 0; from < stage.size(); from += 8) {
				List<Bracket.Tie> part = stage.subList(from, Math.min(stage.size(), from + 8));
				int[] at = PLACES[part.size()];
				for (int i = 0; i < part.size(); i++) page.put(row * 9 + at[i], picture(game, bracket, part.get(i), p), (Chest.Click) null);
				row++;
			}
		}
		if (bracket.third != null) page.put((row - 1) * 9 + 6, picture(game, bracket, bracket.third, p), (Chest.Click) null);
		page.put(45, Chest.picture("arrow", Chest.text("Close", ChatFormatting.WHITE), List.of()), () -> p.closeContainer());
		if (game.bracket() != null && game.isBetweenRounds() && game.waitsFor(p.getUUID())) {
			boolean ready = game.readyForNext(p.getUUID());
			page.put(53, Chest.picture(ready ? "lime_dye" : "lime_concrete", Chest.text(ready ? "You're ready" : "I'm ready", ChatFormatting.GREEN), List.of(gray("You're up next"))), () -> game.markReady(p));
		}
	}

	private static Component gray(String text) {
		return Chest.text(text, ChatFormatting.GRAY);
	}

	private static Component side(Bracket.Side side, int wins, boolean won, boolean played) {
		return Component.literal((played ? wins + "  " : "") + side.name()).withStyle(won ? ChatFormatting.GOLD : ChatFormatting.WHITE);
	}

	private static ItemStack picture(Game game, Bracket bracket, Bracket.Tie tie, ServerPlayer looks) {
		List<Component> lines = new ArrayList<>();
		String label = bracket.label(tie);
		if (tie.a == null || tie.b == null) {
			Bracket.Side only = tie.a != null ? tie.a : tie.b;
			if (tie.free && only != null) return Chest.picture(head(game, only), Component.literal(only.name()).withStyle(ChatFormatting.YELLOW), List.of(gray(label), gray("Goes straight to the next round")));
			if (only != null) lines.add(gray(only.name() + " is waiting for an opponent"));
			else lines.add(gray("Nobody yet"));
			return Chest.picture("gray_dye", Chest.text(label, ChatFormatting.GRAY), lines);
		}
		boolean played = tie.winsA + tie.winsB > 0;
		lines.add(side(tie.a, tie.winsA, tie.winner == tie.a, played));
		lines.add(side(tie.b, tie.winsB, tie.winner == tie.b, played));
		if (tie.a.who.contains(looks.getUUID()) || tie.b.who.contains(looks.getUUID())) lines.add(Chest.text("That's you!", ChatFormatting.GREEN));
		if (tie.winner == null) {
			boolean next = tie == bracket.next();
			ItemStack sword = Chest.picture(next ? "iron_sword" : "wooden_sword", Component.literal(label).withStyle(next ? ChatFormatting.AQUA : ChatFormatting.WHITE), lines);
			return next ? Chest.shining(sword) : sword;
		}
		if (tie.free) lines.add(gray("No fight needed"));
		lines.addFirst(gray(label));
		return Chest.picture(head(game, tie.winner), Component.literal(tie.winner.name()).withStyle(ChatFormatting.GOLD), lines);
	}

	private static ItemStack head(Game game, Bracket.Side side) {
		return game.menus.you.head(game.server.getPlayerList().getPlayer(side.who.getFirst()));
	}
}
