package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Everyone who's playing in pictures: how likely they are to win, who's counting on them, and what being right is worth. */
final class BetPage {
	private static final int[] PLACES = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

	private BetPage() {
	}

	static void open(Game game, ServerPlayer p) {
		Chest.open(p, "Who wins?", page -> draw(game, p, page));
	}

	private static void draw(Game game, ServerPlayer p, Chest page) {
		boolean open = game.takingBets();
		if (!game.betsOn()) {
			page.put(22, Chest.picture("clock", Chest.text("There's nothing to bet on right now", ChatFormatting.WHITE), List.of()), (Runnable) null);
			return;
		}
		int left = game.betSeconds();
		page.put(4, Chest.picture(open ? "clock" : "barrier", Chest.text(!open ? "No more bets" : left < 0 ? "Bets are open" : left + (left == 1 ? " second left" : " seconds left"), !open ? ChatFormatting.RED : left >= 0 && left <= 5 ? ChatFormatting.RED : ChatFormatting.YELLOW),
			Chest.wrap(open ? "Click whoever you think wins. It costs nothing. Being right about someone unlikely is worth the most." : "The fight is on. Now you can only hope.", ChatFormatting.GRAY)), (Runnable) null);
		UUID mine = game.betOf(p.getUUID());
		List<Contestant> all = new ArrayList<>(game.contestants.values());
		all.sort(Comparator.comparingInt((Contestant c) -> -game.chance(c)));
		for (int i = 0; i < Math.min(all.size(), PLACES.length); i++) {
			Contestant c = all.get(i);
			boolean yes = c.id.equals(mine);
			List<String> backers = game.backers(c.id);
			List<Component> about = new ArrayList<>();
			about.add(Chest.text(game.chance(c) + "% likely to win", ChatFormatting.WHITE));
			about.add(Chest.text("+" + game.worth(c) + " points if you're right", ChatFormatting.GOLD));
			Stats.Line line = game.stats.of(c.id.toString());
			if (line != null && line.rounds > 0) about.add(Chest.text("Won " + line.wins + " of " + line.rounds + (line.rounds == 1 ? " round" : " rounds"), ChatFormatting.GRAY));
			about.add(Component.empty());
			about.addAll(Chest.wrap(backers.isEmpty() ? "Nobody is counting on them yet" : "Counting on them: " + String.join(", ", backers), backers.isEmpty() ? ChatFormatting.DARK_GRAY : ChatFormatting.LIGHT_PURPLE));
			if (yes || open) about.add(Chest.text(yes ? "This is your bet" : "Click to bet on them", yes ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
			ItemStack picture = Chest.picture(game.menus.you.head(game.player(c)), Component.literal(c.name).withStyle(yes ? ChatFormatting.GREEN : ChatFormatting.AQUA), about);
			picture.setCount(Math.max(1, backers.size()));
			Runnable click = () -> {
				String problem = game.bet(p, c.name);
				if (problem != null) p.sendOverlayMessage(Component.literal(problem).withStyle(ChatFormatting.RED));
			};
			page.put(PLACES[i], yes ? Chest.shining(picture) : picture, open ? click : null);
		}
	}
}
