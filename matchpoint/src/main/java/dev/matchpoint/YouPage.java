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
	static ItemStack face(ServerPlayer of) {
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
		page.put(4, Chest.picture(face(p), Component.literal(p.getPlainTextName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), about(p, c)), does(p, "stats"));
		Row now = new Row(page, 9);
		if (game.isBetweenRounds() && c != null) {
			boolean ready = game.readyForNext(c.id);
			now.add(ready ? "red_dye" : "lime_dye", Component.literal(ready ? "Not ready yet" : "Ready for the next round").withStyle(ready ? ChatFormatting.YELLOW : ChatFormatting.GREEN), Chest.hint("It starts when everyone is"), does(p, "ready"));
		}
		if (phase == Phase.GATHER && c != null) now.add(c.ready ? "red_dye" : "lime_dye", Component.literal(c.ready ? "Not ready" : "I'm ready").withStyle(c.ready ? ChatFormatting.YELLOW : ChatFormatting.GREEN), Chest.hint("The fight starts when everyone is"), does(p, "ready"));
		if (c != null && game.canTakeSame(c.id)) now.add("bundle", Chest.text("Same items as last round", ChatFormatting.AQUA), List.of(), does(p, "sameitems"));
		if (phase == Phase.FIGHT && c != null && c.team >= 0 && c.lives > 0 && !p.isSpectator()) now.add("compass", Chest.text("Show my team where I am", ChatFormatting.AQUA), List.of(), does(p, "here"));
		if (phase.running() && c != null && c.team >= 0 && !game.settings.teamChatDefault) {
			boolean on = game.teamChatFor(c.id);
			now.add("writable_book", Component.literal("Chat to: ").withStyle(ChatFormatting.AQUA).append(Component.literal(on ? "My team" : "Everyone").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.WHITE)), List.of(), does(p, "teamchat"));
		}
		if (game.canWish()) {
			int wish = game.teamWish(id);
			now.add(wish < 0 ? "white_banner" : Hue.ALL.get(wish).id() + "_banner", Component.literal("Team: ").withStyle(ChatFormatting.AQUA).append(Component.literal(wish < 0 ? "Any" : Game.TEAM_NAMES.get(wish)).withStyle(wish < 0 ? ChatFormatting.WHITE : Game.TEAM_CHAT.get(wish))),
				Chest.hint("First come, first served"), does(p, "team"));
		}
		if (game.canPutIn(p) && !game.settings.spectators.contains(p.getStringUUID())) now.add("oak_door", Chest.text("Ask to join", ChatFormatting.GREEN), List.of(), does(p, "join"));
		if (phase == Phase.FIGHT) now.add("clock", Chest.text("Clip that!", ChatFormatting.LIGHT_PURPLE), Chest.hint("Puts it in the best moments"), does(p, "clip"));
		if (p.isSpectator() && phase == Phase.FIGHT) {
			now.add("spyglass", Chest.text("Watch the next player", ChatFormatting.AQUA), List.of(), does(p, "next"));
			now.add("golden_helmet", Chest.text("Watch the leader", ChatFormatting.AQUA), Chest.hint("Whoever has the most kills"), does(p, "best"));
			now.add("blaze_powder", Chest.text("Watch the action", ChatFormatting.AQUA), Chest.hint("Always shows the action"), does(p, "auto"));
			if (game.settings.cheers) {
				now.add("note_block", Chest.text("Cheer", ChatFormatting.LIGHT_PURPLE), List.of(), does(p, "cheer"));
				now.add("beetroot", Chest.text("Throw a tomato", ChatFormatting.RED), Chest.hint("It's harmless"), does(p, "tomato"));
			}
			now.add("feather", Chest.text("Fly free", ChatFormatting.AQUA), List.of(), does(p, "free"));
		}
		if (phase == Phase.ENDED && game.settings.rematch) now.add("respawn_anchor", Chest.text("Play again", ChatFormatting.GREEN), Chest.hint("Starts when everyone clicks it"), does(p, "again"));
		if (game.isBetweenRounds() || phase == Phase.IDLE && game.playedOnce()) now.add("cake", Chest.text("Say gg", ChatFormatting.AQUA), List.of(), does(p, "gg"));
		if (!game.settings.spectators.contains(p.getStringUUID())) {
			boolean out = game.sitsOut(id);
			now.add(out ? "iron_sword" : "oak_stairs", Chest.text(out ? "Play in the next game" : "Sit out", out ? ChatFormatting.GREEN : ChatFormatting.WHITE), Chest.hint(out ? null : "You watch until you click again"), does(p, "sitout"));
		}
		if (!phase.running()) {
			Settings.Goal wish = game.wishes.get(id);
			now.add(wish == null ? "bell" : Icons.value(wish), Component.literal("Suggest a game" + (wish == null ? "?" : ": ")).withStyle(ChatFormatting.LIGHT_PURPLE).append(wish == null ? Component.empty() : Component.literal(wish.label).withStyle(ChatFormatting.GREEN)),
				Chest.hint("Tells everyone what you want to play"), does(p, "wish"));
		}
		now.line();
		// The choices that are otherwise only clicks in chat.
		List<ArenaMap> ballot = game.ballot();
		if (c != null) for (int i = 0; i < ballot.size(); i++) {
			ArenaMap map = ballot.get(i);
			boolean mine = map == game.votedFor(c.id);
			ItemStack picture = Chest.picture(Icons.map(map), choice(mine, "Vote: ", map.label, ChatFormatting.GREEN), Chest.hint(Hints.value(map)));
			now.add(mine ? Chest.shining(picture) : picture, does(p, "vote:" + i));
		}
		if (c != null && phase == Phase.GATHER && game.settings.gatherMode == Settings.GatherMode.LOADOUT) for (int i = 0; i < game.settings.loadouts.size(); i++) {
			Loadout l = game.settings.loadouts.get(i);
			boolean mine = l.id.equals(c.loadout);
			ItemStack picture = Chest.picture(Kits.face(l.read(game.server.registryAccess())), choice(mine, "", l.name, ChatFormatting.GREEN), Chest.wrap(game.loadoutContents(l), ChatFormatting.GRAY));
			now.add(mine ? Chest.shining(picture) : picture, does(p, "loadout:" + i));
		}
		if (game.takingBets()) {
			UUID on = game.betOf(id);
			for (Contestant o : game.contestants.values()) {
				boolean mine = o.id.equals(on);
				now.add(Chest.picture(head(game.player(o)), choice(mine, "Bet: ", mine ? "Bet: " + o.name : o.name, ChatFormatting.LIGHT_PURPLE), List.of(Chest.text(game.chance(o) + "% likely to win", ChatFormatting.GRAY), Chest.text("+" + game.worth(o) + " points if you're right", ChatFormatting.GOLD))), does(p, "bet:" + o.name));
			}
		}
		page.line(4, "cyan");
		page.put(45, back(menus.mayOpen(p) ? "Back" : "Close"), () -> menus.click(p, menus.mayOpen(p) ? "main" : "close"));
		page.put(46, Chest.picture("sunflower", Chest.text("Today's challenges", ChatFormatting.YELLOW), challenges(id)), (Chest.Click) null);
		page.put(52, Chest.picture("spyglass", Chest.text("Show me around", ChatFormatting.AQUA), List.of()), () -> menus.tour(p));
		page.put(47, Chest.picture("golden_helmet", Chest.text("My stats...", ChatFormatting.GOLD), List.of()), does(p, "stats"));
		page.put(48, Chest.picture("ender_eye", Chest.text("Leaderboards...", ChatFormatting.GOLD), List.of()), does(p, "top"));
		if (game.recaps.any()) page.put(49, Chest.picture("paper", Chest.text("The last round...", ChatFormatting.AQUA), List.of()), does(p, "summary"));
		page.put(50, Chest.picture("knowledge_book", Chest.text("More info...", ChatFormatting.AQUA), List.of()), does(p, "info"));
		page.put(53, Chest.picture("leather_chestplate", Chest.text("Wardrobe...", ChatFormatting.LIGHT_PURPLE), Chest.hint("Effects, trails, dances")), does(p, "wardrobe"));
		page.put(51, Chest.picture("comparator", Chest.text("My settings...", ChatFormatting.AQUA), List.of()), does(p, "prefs"));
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
		all.addAll(Chest.hint(Mode.of(goal).line()));
		return all;
	}

	private Settings.Goal goal(ServerPlayer p) {
		return game.phase().running() ? game.settings.goal : menus.goalFor(p);
	}

	// Look something up

	/** The answers are right there under the mouse. A click puts one in chat, to read at ease. */
	void info(ServerPlayer p) {
		Chest.open(p, "Matchpoint: More info", page -> {
			Settings.Goal goal = goal(p);
			boolean running = game.phase().running();
			Row all = new Row(page, 10);
			all.add(Icons.value(goal), Chest.text("How to play", ChatFormatting.AQUA), more(Chest.wrap(goal == Settings.Goal.RANDOM ? "A different game every round." : goal.label + ": " + goal.help, ChatFormatting.GRAY)), does(p, "how"));
			if (running || game.phase() == Phase.ENDED || game.isBetweenRounds()) {
				List<Component> scores = new ArrayList<>();
				game.byScore().limit(10).forEach(c -> scores.add(Component.literal(c.name + "  ").withStyle(c.id.equals(p.getUUID()) ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(c.kills + (c.kills == 1 ? " kill" : " kills") + (c.lives <= 0 && running ? ", out" : "")).withStyle(ChatFormatting.GRAY))));
				all.add("iron_sword", Chest.text(running ? "This round so far" : "The last round", ChatFormatting.AQUA), more(scores), does(p, running ? "round" : "summary"));
			}
			if (running && !game.twistsThisRound().isEmpty()) all.add("nether_star", Chest.text("This round's twists", ChatFormatting.AQUA), more(Chest.wrap(game.twistsThisRound(), ChatFormatting.LIGHT_PURPLE)), does(p, "twists"));
			List<Component> here = new ArrayList<>();
			for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (here.size() < 12) here.add(Component.literal(o.getPlainTextName() + "  ").withStyle(o == p ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(game.doing(o)).withStyle(ChatFormatting.GRAY)));
			all.add(Chest.picture(face(p), Chest.text("Who's here", ChatFormatting.AQUA), more(here)), does(p, "who"));
			all.add("filled_map", Chest.text("This game", ChatFormatting.AQUA), more(Chest.wrap((running ? game.settings : menus.startSettings()).summary(), ChatFormatting.GRAY)), does(p, "how"));
			all.add("gold_ingot", Chest.text("Records", ChatFormatting.AQUA), more(List.of()), does(p, "records"));
			all.add("name_tag", Chest.text("Commands", ChatFormatting.AQUA), more(List.of()), does(p, "commands"));
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
		});
	}

	private static List<Component> more(List<Component> answer) {
		List<Component> all = new ArrayList<>(answer);
		return all;
	}

	// Just for them

	private static String icon(Prefs.Pref pref) {
		return switch (pref) {
			case SOUNDS -> "note_block";
			case MUSIC -> "music_disc_cat";
			case HITS -> "iron_sword";
			case TICK -> "bell";
			case NUMBERS -> "redstone";
			case REFILL -> "bundle";
			case HEARTBEAT -> "red_dye";
			case TIPS -> "book";
			case SUMMARY -> "paper";
			case TITLES -> "name_tag";
			case MOTION -> "feather";
			default -> pref.icon;
		};
	}

	void settings(ServerPlayer p) {
		Chest.open(p, "Matchpoint: My settings", page -> {
			page.put(4, Chest.picture(face(p), Chest.text("Only for you", ChatFormatting.GOLD), List.of()), (Chest.Click) null);
			int at = 18;
			for (Prefs.Pref pref : Prefs.Pref.values()) {
				if (pref.looks()) continue;
				String now = game.prefs.shown(p.getUUID(), pref);
				boolean off = now.equals("Off");
				List<Component> about = Chest.hint(Hints.value(pref));
				page.put(at++, Chest.picture(off ? "gray_dye" : icon(pref), Component.literal(pref.label + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(now).withStyle(off ? ChatFormatting.GRAY : ChatFormatting.GREEN)), about), (right, shift) -> game.prefs.click(p, pref.name(), right ? -1 : 1));
			}
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
			page.put(53, Chest.picture("leather_chestplate", Chest.text("Wardrobe...", ChatFormatting.LIGHT_PURPLE), List.of()), () -> game.wardrobe.open(p, Prefs.Pref.KILL));
		});
	}
}
