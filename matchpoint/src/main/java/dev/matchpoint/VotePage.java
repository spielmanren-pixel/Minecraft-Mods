package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The vote on the next map for whoever plays without the mod: a chest with a picture for every map. */
final class VotePage {
	/** What everyone has open, so only this page closes when the vote is over. */
	private static final Map<UUID, Consumer<Chest>> OPEN = new HashMap<>();

	private VotePage() {
	}

	static void open(Game game, ServerPlayer p) {
		Consumer<Chest> page = chest -> draw(game, p, chest);
		OPEN.put(p.getUUID(), page);
		Chest.open(p, "Vote for the next map", page);
	}

	static void close(ServerPlayer p) {
		if (Chest.shows(p, OPEN.remove(p.getUUID()))) p.closeContainer();
	}

	private static void draw(Game game, ServerPlayer p, Chest page) {
		List<ArenaMap> maps = game.ballot();
		int seconds = game.voteSeconds();
		page.put(4, Chest.picture("clock", Component.literal(seconds + " seconds left").withStyle(seconds <= 5 ? ChatFormatting.RED : ChatFormatting.YELLOW), Chest.wrap("Click a map to vote for it. You can still change your mind.", ChatFormatting.GRAY)), (Runnable) null);
		// Up to five in a row, in the middle.
		for (int i = 0; i < maps.size(); i++) {
			int row = i / 5, inRow = Math.min(5, maps.size() - row * 5), at = 9 + row * 27 + (9 - inRow * 2 + 1) / 2 + i % 5 * 2;
			ArenaMap map = maps.get(i);
			boolean mine = game.votedFor(p.getUUID()) == map;
			List<String> voters = game.voters(map);
			List<Component> lines = new ArrayList<>();
			lines.add(Chest.text(map.style(), ChatFormatting.GOLD));
			lines.addAll(Chest.wrap(map.description, ChatFormatting.GRAY));
			lines.add(Component.empty());
			lines.addAll(Chest.wrap(voters.isEmpty() ? "No votes yet" : (voters.size() == 1 ? "1 vote: " : voters.size() + " votes: ") + String.join(", ", voters), ChatFormatting.GREEN));
			ItemStack picture = Chest.picture(Icons.map(map), Component.literal(map.label).withStyle(mine ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines);
			int number = i + 1;
			page.put(at, mine ? Chest.shining(picture) : picture, () -> game.vote(p, number));
			// The votes stack up under it.
			page.put(at + 9, Chest.picture(new ItemStack(Play.item(voters.isEmpty() ? "gray_stained_glass_pane" : mine ? "lime_stained_glass_pane" : "light_blue_stained_glass_pane"), Math.max(1, voters.size())),
				Component.literal(voters.isEmpty() ? "No votes yet" : voters.size() == 1 ? "1 vote" : voters.size() + " votes").withStyle(voters.isEmpty() ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN), List.of()), () -> game.vote(p, number));
		}
	}
}
