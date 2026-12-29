package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Everyone's own pages: what they can do right now, what they can look up, and what they set just for themselves. The
 * same for the owner, friends with the mod and friends without it. The clicks themselves are in {@link Menus#me}.
 */
final class YouPage {
	private final Game game;
	private final Menus menus;

	YouPage(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	/** A head with someone's own face. */
	ItemStack head(ServerPlayer of) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		if (of != null) head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(of.getGameProfile()));
		return head;
	}

	private static Component hint(String text) {
		return Chest.text(text, ChatFormatting.YELLOW);
	}

	private Runnable does(ServerPlayer p, String what) {
		return () -> menus.click(p, "me:" + what);
	}

	/** Fills a page from a slot on, one after the other, and keeps it inside the frame. */
	private static final class Row {
		final Chest page;
		int at;

		Row(Chest page, int from) {
			this.page = page;
			at = from;
		}

		void add(String icon, Component name, List<Component> about, Runnable click) {
			add(Chest.picture(icon, name, about), click);
		}

		void add(ItemStack picture, Runnable click) {
			if (at < 36) page.put(at++, picture, click);
		}

		/** The next one goes on a line of its own. */
		void line() {
			at = (at + 8) / 9 * 9;
		}
	}

	private static Component choice(boolean mine, String before, String name, ChatFormatting color) {
		return Component.literal((mine ? "\u2714 " : before) + name).withStyle(mine ? color : ChatFormatting.WHITE);
	}

	// The first page

	void open(ServerPlayer p) {
		Chest.open(p, "Matchpoint: You", page -> you(p, page));
	}

	private void you(ServerPlayer p, Chest page) {
		UUID id = p.getUUID();
		Contestant c = game.contestants.get(id);
		Phase phase = game.phase();
		page.put(4, Chest.picture(head(p), Component.literal(p.getPlainTextName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), about(p, c)), does(p, "stats"));
		Row now = new Row(page, 9);
		if (game.isBetweenRounds() && c != null) {
			boolean ready = game.readyForNext(c.id);
			now.add(ready ? "red_dye" : "lime_dye", Component.literal(ready ? "Not ready yet" : "Ready for the next round").withStyle(ready ? ChatFormatting.YELLOW : ChatFormatting.GREEN), Chest.wrap("Once everyone is, the next round starts right away.", ChatFormatting.GRAY), does(p, "ready"));
		}
		if (phase == Phase.GATHER && c != null) now.add(c.ready ? "red_dye" : "lime_dye", Component.literal(c.ready ? "Not ready" : "I'm ready").withStyle(c.ready ? ChatFormatting.YELLOW : ChatFormatting.GREEN), Chest.wrap("The fight starts early once everyone is ready.", ChatFormatting.GRAY), does(p, "ready"));
		if (c != null && game.canTakeSame(c.id)) now.add("bundle", Chest.text("Same items as last round", ChatFormatting.AQUA), Chest.wrap("Puts back what you took into the last fight. Anything banned now stays out.", ChatFormatting.GRAY), does(p, "sameitems"));
		if (phase == Phase.FIGHT && c != null && c.team >= 0 && c.lives > 0 && !p.isSpectator()) now.add("compass", Chest.text("Show my team where I am", ChatFormatting.AQUA), Chest.wrap("Your team gets your position in chat, and how far that is from each of them. /here does it too.", ChatFormatting.GRAY), does(p, "here"));
		if (phase.running() && c != null && c.team >= 0 && !game.settings.teamChatDefault) {
			boolean on = game.teamChatFor(c.id);
			now.add("writable_book", Component.literal("Chat to: ").withStyle(ChatFormatting.AQUA).append(Component.literal(on ? "My team" : "Everyone").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.WHITE)), Chest.wrap("Where what you type in chat goes. /t does the same.", ChatFormatting.GRAY), does(p, "teamchat"));
		}
		if (game.canWish()) {
			int wish = game.teamWish(id);
			now.add(wish < 0 ? "white_banner" : Hue.ALL.get(wish).id() + "_banner", Component.literal("Team: ").withStyle(ChatFormatting.AQUA).append(Component.literal(wish < 0 ? "Any" : Game.TEAM_NAMES.get(wish)).withStyle(wish < 0 ? ChatFormatting.WHITE : Game.TEAM_CHAT.get(wish))),
				Chest.wrap("The team you'd like to be on. Teams stay the same size, so first come, first served.", ChatFormatting.GRAY), does(p, "team"));
		}
		if (game.canPutIn(p) && !game.settings.spectators.contains(p.getStringUUID())) now.add("oak_door", Chest.text("Ask to join", ChatFormatting.GREEN), Chest.wrap("Asks the owner to let you play in this round. /mp join does it too.", ChatFormatting.GRAY), does(p, "join"));
		if (p.isSpectator() && phase == Phase.FIGHT) {
			now.add("spyglass", Chest.text("Watch the next one", ChatFormatting.AQUA), Chest.wrap("See through the eyes of the next player who's still in.", ChatFormatting.GRAY), does(p, "next"));
			now.add("golden_helmet", Chest.text("Watch the leader", ChatFormatting.AQUA), Chest.wrap("See through the eyes of whoever has the most kills. /watch best does it too.", ChatFormatting.GRAY), does(p, "best"));
			now.add("blaze_powder", Chest.text("Watch the action", ChatFormatting.AQUA), Chest.wrap("Always wherever the most is going on, by itself. /watch auto does it too.", ChatFormatting.GRAY), does(p, "auto"));
			if (game.settings.cheers) {
				now.add("note_block", Chest.text("Cheer", ChatFormatting.LIGHT_PURPLE), Chest.wrap("For whoever you're watching, or whoever is closest. /cheer does it too.", ChatFormatting.GRAY), does(p, "cheer"));
				now.add("beetroot", Chest.text("Throw a tomato", ChatFormatting.RED), Chest.wrap("At whoever you're watching, or whoever is closest. It doesn't hurt. /tomato does it too.", ChatFormatting.GRAY), does(p, "tomato"));
			}
			now.add("feather", Chest.text("Fly free", ChatFormatting.AQUA), Chest.wrap("Stop watching someone and fly around on your own.", ChatFormatting.GRAY), does(p, "free"));
		}
		if (phase == Phase.ENDED && game.settings.rematch) now.add("respawn_anchor", Chest.text("Play again", ChatFormatting.GREEN), Chest.wrap("It starts once everyone wants it.", ChatFormatting.GRAY), does(p, "again"));
		if (game.isBetweenRounds() || phase == Phase.IDLE && game.playedOnce()) now.add("cake", Chest.text("Say gg", ChatFormatting.AQUA), Chest.wrap("Tells everyone: good game. Once a round.", ChatFormatting.GRAY), does(p, "gg"));
		if (!game.settings.spectators.contains(p.getStringUUID())) {
			boolean out = game.sitsOut(id);
			now.add(out ? "iron_sword" : "oak_stairs", Chest.text(out ? "Play in the next game" : "Sit out the next games", out ? ChatFormatting.GREEN : ChatFormatting.WHITE), Chest.wrap(out ? "You're watching for now. Click to play again." : "Watch instead of playing, until you click again. /mp sitout does it too.", ChatFormatting.GRAY), does(p, "sitout"));
		}
		if (!phase.running()) {
			Settings.Goal wish = game.wishes.get(id);
			now.add(wish == null ? "bell" : Icons.value(wish), Component.literal("What do you want to play" + (wish == null ? "?" : ": ")).withStyle(ChatFormatting.LIGHT_PURPLE).append(wish == null ? Component.empty() : Component.literal(wish.label).withStyle(ChatFormatting.GREEN)),
				Chest.wrap("Whoever sets up the games sees it on that game. /mp wish does it too.", ChatFormatting.GRAY), does(p, "wish"));
		}
		now.line();
		// The choices that are otherwise only clicks in chat.
		List<ArenaMap> ballot = game.ballot();
		if (c != null) for (int i = 0; i < ballot.size(); i++) {
			ArenaMap map = ballot.get(i);
			boolean mine = map == game.votedFor(c.id);
			ItemStack picture = Chest.picture(Icons.map(map), choice(mine, "Vote: ", map.label, ChatFormatting.GREEN), Chest.wrap(map.description, ChatFormatting.GRAY));
			now.add(mine ? Chest.shining(picture) : picture, does(p, "vote:" + i));
		}
		if (c != null && phase == Phase.GATHER && game.settings.gatherMode == Settings.GatherMode.LOADOUT) for (int i = 0; i < game.settings.loadouts.size(); i++) {
			Loadout l = game.settings.loadouts.get(i);
			boolean mine = l.id.equals(c.loadout);
			ItemStack first = l.read(game.server.registryAccess()).stream().filter(s -> !s.isEmpty()).findFirst().map(ItemStack::copy).orElse(new ItemStack(Items.CHEST));
			first.setCount(1);
			ItemStack picture = Chest.picture(first, choice(mine, "", l.name, ChatFormatting.GREEN), Chest.wrap(game.loadoutContents(l), ChatFormatting.GRAY));
			now.add(mine ? Chest.shining(picture) : picture, does(p, "loadout:" + i));
		}
		if (game.takingBets()) {
			UUID on = game.betOf(id);
			for (Contestant o : game.contestants.values()) {
				boolean mine = o.id.equals(on);
				now.add(Chest.picture(head(game.player(o)), choice(mine, "Bet: ", mine ? "Bet: " + o.name : o.name, ChatFormatting.LIGHT_PURPLE), List.of(Chest.text("Guess who wins.", ChatFormatting.GRAY))), does(p, "bet:" + o.name));
			}
		}
		page.line(4, "cyan");
		page.put(45, back(menus.mayOpen(p) ? "Back" : "Close"), () -> menus.click(p, menus.mayOpen(p) ? "main" : "close"));
		page.put(46, Chest.picture("sunflower", Chest.text("Today's challenges", ChatFormatting.YELLOW), challenges(id)), (Chest.Click) null);
		page.put(52, Chest.picture("spyglass", Chest.text("Show me around", ChatFormatting.AQUA), Chest.wrap("What you saw the first time. It's quick. /mp tour does it too.", ChatFormatting.GRAY)), () -> menus.tour(p));
		page.put(47, Chest.picture("golden_helmet", Chest.text("My stats...", ChatFormatting.GOLD), Chest.wrap("Your level, badges and everything you ever did. /mp stats does it too.", ChatFormatting.GRAY)), does(p, "stats"));
		page.put(48, Chest.picture("ender_eye", Chest.text("Leaderboards...", ChatFormatting.GOLD), Chest.wrap("The best here, and the best in the world. /mp top does it too.", ChatFormatting.GRAY)), does(p, "top"));
		if (game.recaps.any()) page.put(49, Chest.picture("paper", Chest.text("The last round...", ChatFormatting.AQUA), Chest.wrap("Everyone's scores, awards and how it went, and the rounds before it. /mp summary does it too.", ChatFormatting.GRAY)), does(p, "summary"));
		page.put(50, Chest.picture("knowledge_book", Chest.text("Look something up...", ChatFormatting.AQUA), Chest.wrap("This round, who's here, the twists, records and every command.", ChatFormatting.GRAY)), does(p, "info"));
		page.put(51, Chest.picture("comparator", Chest.text("My settings...", ChatFormatting.AQUA), Chest.wrap("Sounds, hints and your own kill effect. Only for you.", ChatFormatting.GRAY)), does(p, "prefs"));
	}

	/** The same three for everyone, and how far this one is. */
	private List<Component> challenges(UUID id) {
		Stats.Line line = game.stats.of(id.toString());
		int[] now = line == null ? new int[3] : Daily.progress(line);
		List<Component> all = new ArrayList<>();
		List<Daily.Shown> today = Daily.shown();
		for (int i = 0; i < today.size(); i++) {
			boolean done = now[i] >= today.get(i).amount;
			all.add(Chest.text((done ? "\u2714 " : "  ") + today.get(i).text, done ? ChatFormatting.GREEN : ChatFormatting.WHITE));
			all.add(Component.literal("    ").append(StatsPage.progress(Math.min(1, (float) now[i] / today.get(i).amount))).append(Chest.text("  " + now[i] + " of " + today.get(i).amount, ChatFormatting.GRAY)));
		}
		all.add(Component.empty());
		int left = Daily.minutesLeft();
		all.add(Chest.text("+" + Daily.EACH + " points each, +" + Daily.ALL + " for all three", ChatFormatting.GOLD));
		all.add(Chest.text("New ones in " + (left >= 60 ? left / 60 + " hours" : left + " minutes"), ChatFormatting.DARK_GRAY));
		return all;
	}

	private static ItemStack back(String word) {
		return Chest.picture("arrow", Chest.text(word, ChatFormatting.WHITE), List.of());
	}

	/** How they're doing, and the game they're in. */
	private List<Component> about(ServerPlayer p, Contestant c) {
		List<Component> all = new ArrayList<>();
		Stats.Line line = game.stats.of(p.getStringUUID());
		if (line != null && line.rounds > 0) {
			all.add(Component.literal("Level " + line.level() + " " + line.title() + "  ").withStyle(ChatFormatting.YELLOW).append(StatsPage.progress(line.toNext())));
			all.add(Chest.text(line.wins + (line.wins == 1 ? " win" : " wins") + " in " + line.rounds + (line.rounds == 1 ? " round" : " rounds") + ", " + line.kills + (line.kills == 1 ? " kill" : " kills"), ChatFormatting.GRAY));
		}
		if (game.phase() == Phase.FIGHT && c != null) all.add(Chest.text("This round: " + game.standing(c), ChatFormatting.AQUA));
		String live = game.liveLine();
		if (!live.isEmpty()) all.add(Chest.text(live.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + live.substring(1), ChatFormatting.WHITE));
		if (!all.isEmpty()) all.add(Component.empty());
		Settings.Goal goal = goal(p);
		all.add(Chest.text(goal == Settings.Goal.RANDOM ? "Surprise me" : goal.label, ChatFormatting.GREEN));
		all.addAll(Chest.wrap(goal == Settings.Goal.RANDOM ? "A different goal every round. Everyone hears how it works when it starts." : goal.help, ChatFormatting.GRAY));
		return all;
	}

	private Settings.Goal goal(ServerPlayer p) {
		return game.phase().running() ? game.settings.goal : menus.goalFor(p);
	}

	// Look something up

	/** The answers are right there under the mouse. A click puts one in chat, to read at ease. */
	void info(ServerPlayer p) {
		Chest.open(p, "Matchpoint: Look something up", page -> {
			Settings.Goal goal = goal(p);
			boolean running = game.phase().running();
			Row all = new Row(page, 10);
			all.add(Icons.value(goal), Chest.text("How to play", ChatFormatting.AQUA), more(Chest.wrap(goal == Settings.Goal.RANDOM ? "A different goal every round. Everyone hears how it works when it starts." : goal.label + ": " + goal.help, ChatFormatting.GRAY)), does(p, "how"));
			if (running || game.phase() == Phase.ENDED || game.isBetweenRounds()) {
				List<Component> scores = new ArrayList<>();
				game.byScore().limit(10).forEach(c -> scores.add(Component.literal(c.name + "  ").withStyle(c.id.equals(p.getUUID()) ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(c.kills + (c.kills == 1 ? " kill" : " kills") + (c.lives <= 0 && running ? ", out" : "")).withStyle(ChatFormatting.GRAY))));
				all.add("iron_sword", Chest.text(running ? "This round so far" : "The last round", ChatFormatting.AQUA), more(scores), does(p, running ? "round" : "summary"));
			}
			if (running && !game.twistsThisRound().isEmpty()) all.add("nether_star", Chest.text("This round's twists", ChatFormatting.AQUA), more(Chest.wrap(game.twistsThisRound(), ChatFormatting.LIGHT_PURPLE)), does(p, "twists"));
			List<Component> here = new ArrayList<>();
			for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (here.size() < 12) here.add(Component.literal(o.getPlainTextName() + "  ").withStyle(o == p ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(game.doing(o)).withStyle(ChatFormatting.GRAY)));
			all.add(Chest.picture(head(p), Chest.text("Who's here", ChatFormatting.AQUA), more(here)), does(p, "who"));
			all.add("filled_map", Chest.text("This game", ChatFormatting.AQUA), more(Chest.wrap((running ? game.settings : menus.startSettings()).summary().replace("  -  ", ", "), ChatFormatting.GRAY)), does(p, "how"));
			all.add("gold_ingot", Chest.text("Records", ChatFormatting.AQUA), more(Chest.wrap("The best in this world, and where you stand.", ChatFormatting.GRAY)), does(p, "records"));
			all.add("name_tag", Chest.text("Commands", ChatFormatting.AQUA), more(Chest.wrap("Everything you can type.", ChatFormatting.GRAY)), does(p, "commands"));
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
		});
	}

	private static List<Component> more(List<Component> answer) {
		List<Component> all = new ArrayList<>(answer);
		all.add(Component.empty());
		all.add(hint("Click to get it in chat"));
		return all;
	}

	// Just for them

	private static String icon(Prefs.Pref pref) {
		return switch (pref) {
			case SOUNDS -> "note_block";
			case HITS -> "iron_sword";
			case TICK -> "bell";
			case NUMBERS -> "redstone";
			case REFILL -> "bundle";
			case HEARTBEAT -> "red_dye";
			case TIPS -> "book";
			case SUMMARY -> "paper";
			case TITLES -> "name_tag";
			case KILL -> "soul_lantern";
			case WIN -> "firework_rocket";
		};
	}

	void settings(ServerPlayer p) {
		Chest.open(p, "Matchpoint: My settings", page -> {
			page.put(4, Chest.picture(head(p), Chest.text("Only for you", ChatFormatting.GOLD), Chest.wrap("Nothing here changes the game for anyone else.", ChatFormatting.GRAY)), (Chest.Click) null);
			int at = 18;
			for (Prefs.Pref pref : Prefs.Pref.values()) {
				String now = game.prefs.shown(p.getUUID(), pref);
				boolean off = now.equals("Off");
				List<Component> about = new ArrayList<>(Chest.wrap(pref.help, ChatFormatting.GRAY));
				about.add(Component.empty());
				for (String choice : pref.choices) about.add(Chest.text((choice.equals(now) ? "\u25B6 " : "   ") + choice, choice.equals(now) ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
				about.add(Component.empty());
				about.add(hint(pref.choices.size() == 2 ? "Click to turn it " + (off ? "on" : "off") : "Click for the next, right-click to go back"));
				page.put(at++, Chest.picture(off ? "gray_dye" : icon(pref), Component.literal(pref.label + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(now).withStyle(off ? ChatFormatting.GRAY : ChatFormatting.GREEN)), about), (right, shift) -> {
					game.prefs.click(p, pref.name(), right ? -1 : 1);
					// What it looks like, right away.
					if (pref == Prefs.Pref.KILL || pref == Prefs.Pref.WIN) game.showEffect(p, pref);
				});
			}
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
		});
	}
}
