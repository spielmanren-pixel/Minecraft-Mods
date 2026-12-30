package dev.matchpoint;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Everything that can be typed. Each word is one line here, with what it does, so /mp and /matchpoint always know the
 * same words, and the help always lists them all.
 */
final class Typed {
	/** What typing it does. Gives back what went wrong, or null. */
	private interface Does {
		String run(Game game, ServerPlayer player, String text);
	}

	private enum Kind {
		PLAY("Playing", ChatFormatting.GREEN), KNOW("Looking things up", ChatFormatting.AQUA), WATCH("Watching", ChatFormatting.LIGHT_PURPLE), YOU("Just for you", ChatFormatting.YELLOW), OWNER("Owner", ChatFormatting.GOLD);

		final String label;
		final ChatFormatting color;

		Kind(String label, ChatFormatting color) {
			this.label = label;
			this.color = color;
		}
	}

	/**
	 * @param with what follows it: null for nothing, "?" in front when it can also be left out, "..." at the end for
	 *             a whole sentence
	 * @param alone also a command by itself, without /mp in front
	 */
	private record Word(Kind kind, String name, String with, boolean alone, String help, Does does) {
		String takes() {
			return with == null ? null : with.replace("?", "").replace("...", "");
		}

		boolean bare() {
			return with == null || with.startsWith("?");
		}

		String typed() {
			return (alone ? "/" : "/mp ") + name;
		}
	}

	private static final List<Word> WORDS = new ArrayList<>();

	private static void word(Kind kind, String name, String with, boolean alone, String help, Does does) {
		WORDS.add(new Word(kind, name, with, alone, help, does));
	}

	static {
		word(Kind.PLAY, "ready", null, true, "You're done gathering, or ready for the next round. Again to take it back.", (g, p, t) -> g.markReady(p));
		word(Kind.PLAY, "sameitems", null, false, "While gathering: what you took last round, back in your inventory.", (g, p, t) -> g.sameItems(p));
		word(Kind.PLAY, "loadout", "?number", true, "Choose a loadout, when that's how items are handed out. On its own it shows them all.", (g, p, t) -> t.isEmpty() ? g.openLoadouts(p) : g.chooseLoadout(p, number(t)));
		word(Kind.PLAY, "mapvote", "?number", true, "Vote for a map, when there's a vote. On its own it opens a page with all of them.", (g, p, t) -> t.isEmpty() ? g.openVote(p) : g.vote(p, number(t)));
		word(Kind.PLAY, "join", null, false, "Ask the owner to let you play in the round that's going.", (g, p, t) -> g.askToJoin(p));
		word(Kind.PLAY, "sitout", "?player", false, "Watch the next games instead of playing, until you type it again.", (g, p, t) -> t.isEmpty() ? g.toggleSitOut(p) : g.sitOutOther(p, t));
		word(Kind.PLAY, "t", "?message...", true, "Talk to just your team. On its own it sends all your chat there, until you type it again.", (g, p, t) -> {
			if (!t.isEmpty()) return g.teamChat(p, t);
			g.toggleTeamChat(p);
			return null;
		});
		word(Kind.PLAY, "team", "?color", false, "Ask to be on a team. It counts from the next round, or this one while you're gathering.", (g, p, t) -> g.wishTeam(p, t));
		word(Kind.PLAY, "teamname", "?name...", true, "What your team is called. On its own it's something from the list.", (g, p, t) -> g.nameTeam(p, t));
		word(Kind.PLAY, "here", null, true, "Show your team where you are.", (g, p, t) -> g.shareSpot(p));
		word(Kind.PLAY, "ping", null, true, "Mark what you're looking at, just for your team.", (g, p, t) -> g.pings.point(p));
		word(Kind.PLAY, "bet", "?player", true, "Guess who wins, until 15 seconds into the fight. On its own it shows everyone's chances.", (g, p, t) -> g.bet(p, t));
		word(Kind.PLAY, "cheer", "?player", true, "While you watch: cheer for someone, or for whoever you're looking at.", (g, p, t) -> g.cheer(p, t, false));
		word(Kind.PLAY, "tomato", "?player", true, "While you watch: throw a tomato. It doesn't hurt.", (g, p, t) -> g.cheer(p, t, true));
		word(Kind.PLAY, "mode", "name...", false, "Pick what to play, such as Bed Wars. Everything else stays the way it is.", (g, p, t) -> g.menus.pickMode(p, t));
		word(Kind.PLAY, "preset", "?name...", false, "Go on with one of your own presets. On its own it lists them.", (g, p, t) -> g.menus.presetCommand(p, t));
		word(Kind.PLAY, "savepreset", "?name...", false, "Keep the game you've set up as a preset of your own.", (g, p, t) -> g.menus.saveCommand(p, t));
		word(Kind.PLAY, "poll", null, false, "Let everyone vote on what to play. Whatever wins starts by itself.", (g, p, t) -> g.poll.start(p));
		word(Kind.PLAY, "find", "?word...", false, "Find a map, a game, a twist or a setting by a word.", (g, p, t) -> g.menus.find(p, t));
		word(Kind.PLAY, "saveloadout", "?name...", false, "Make a loadout of everything you wear and carry.", (g, p, t) -> g.menus.addLoadout(p, t, false));
		word(Kind.PLAY, "wish", null, false, "Say what you'd like to play.", (g, p, t) -> {
			g.tours.wish(p, false);
			return null;
		});
		word(Kind.YOU, "tour", null, false, "Be shown around once more. It's quick.", (g, p, t) -> {
			g.menus.tour(p);
			return null;
		});
		word(Kind.PLAY, "again", "?now", true, "Vote to play the same again.", (g, p, t) -> t.equalsIgnoreCase("now") ? g.rematchNow(p) : g.rematch(p));
		word(Kind.PLAY, "hero", "?name", false, "Pick your hero, when the round is played with heroes.", (g, p, t) -> g.heroes.pick(p, t));
		word(Kind.PLAY, "card", "number", false, "Pick one of your three cards between rounds.", (g, p, t) -> g.pickCard(p, number(t)));
		word(Kind.PLAY, "cards", null, false, "The cards you have this match, and what they do.", (g, p, t) -> {
			g.perks.tell(p);
			return null;
		});
		word(Kind.PLAY, "gg", null, false, "Say good game to everyone, once a round.", (g, p, t) -> g.sayGg(p));

		word(Kind.KNOW, "how", null, false, "How this round's goal works.", (g, p, t) -> {
			g.tellHow(p);
			return null;
		});
		word(Kind.KNOW, "twists", null, false, "This round's twists and what they do.", (g, p, t) -> {
			g.tellTwists(p);
			return null;
		});
		word(Kind.KNOW, "round", null, false, "Everyone's kills and damage so far.", (g, p, t) -> {
			g.tellRound(p);
			return null;
		});
		word(Kind.KNOW, "summary", "?which", false, "How the last round went. Also match, all, copy, or a number for an earlier one.", (g, p, t) -> g.recaps.command(p, t));
		word(Kind.KNOW, "bracket", null, false, "Who fights whom in the tournament, and who's still in it.", (g, p, t) -> g.showBracket(p));
		word(Kind.KNOW, "who", null, false, "Everyone here and how they're doing.", (g, p, t) -> {
			g.tellWho(p);
			return null;
		});
		word(Kind.KNOW, "stats", "?name", false, "Your lifetime stats, level and badges, or someone else's.", (g, p, t) -> {
			g.tellStats(p, t.isEmpty() ? p.getPlainTextName() : t);
			return null;
		});
		word(Kind.KNOW, "top", null, false, "The leaderboard: everyone who ever played here.", (g, p, t) -> {
			g.openStats(p, "", "");
			return null;
		});
		word(Kind.KNOW, "leaderboard", "?what...", false, "The worldwide leaderboard. Also hide and show, for just you.", (g, p, t) -> g.leaderboard(p, t));
		word(Kind.KNOW, "records", null, true, "The best in this world.", (g, p, t) -> {
			g.tellRecords(p);
			return null;
		});
		word(Kind.KNOW, "speed", null, false, "How smoothly the world runs, and what would help if it doesn't.", (g, p, t) -> {
			p.sendSystemMessage(g.pace.words());
			return null;
		});
		word(Kind.KNOW, "help", "?word", false, "This list, or more about one of them.", (g, p, t) -> {
			help(g, p, t);
			return null;
		});

		word(Kind.WATCH, "crowd", "number", false, "Once you're out: vote on what happens next in the fight. Typing just the number works too.", (g, p, t) -> g.events.vote(p, number(t)));
		word(Kind.WATCH, "watch", "?player", true, "Once you're out: who you can follow, or straight to one player. Also next, best, auto and free.", (g, p, t) -> switch (t.toLowerCase(java.util.Locale.ROOT)) {
			case "" -> g.watchList(p);
			case "next" -> g.watchNext(p);
			case "best" -> g.watchBest(p);
			case "auto" -> g.watchAuto(p);
			case "free" -> g.watchFree(p);
			default -> g.watch(p, t);
		});

		word(Kind.YOU, "me", null, false, "Your own page: getting ready, watching, sounds and records.", (g, p, t) -> {
			g.menus.me(p, new String[] {"me"});
			return null;
		});
		word(Kind.YOU, "quiet", null, true, "Matchpoint's sounds off or on, just for you.", (g, p, t) -> {
			g.toggleQuiet(p);
			return null;
		});

		word(Kind.OWNER, "go", "?preset...", false, "Start a game with your settings, or with one of your presets.", (g, p, t) -> g.ownerCommand(p, "go", t));
		word(Kind.OWNER, "night", "?games", false, "Start a game night: 5 games in a row, or as many as you say, with stars and a crown at the end.", (g, p, t) -> g.ownerCommand(p, "night", t));
		word(Kind.OWNER, "stop", null, false, "End the round, or the match during a break.", (g, p, t) -> g.ownerCommand(p, "stop", t));
		word(Kind.OWNER, "pause", null, false, "Freeze everything, or carry on.", (g, p, t) -> g.ownerCommand(p, "pause", t));
		word(Kind.OWNER, "more", null, false, "One more minute to gather.", (g, p, t) -> g.ownerCommand(p, "more", t));
		word(Kind.OWNER, "skip", null, false, "Stop gathering and start the fight.", (g, p, t) -> g.ownerCommand(p, "skip", t));
		word(Kind.OWNER, "reset", null, false, "Put the world back to how it was before the game.", (g, p, t) -> g.ownerCommand(p, "reset", t));
		word(Kind.OWNER, "savelast", null, false, "Keep the replay of the round everyone just saw the best of.", (g, p, t) -> g.ownerCommand(p, "savelast", t));
		word(Kind.OWNER, "keep", null, false, "Keep the world as it is now. Everyone still gets their items back.", (g, p, t) -> g.ownerCommand(p, "keep", t));
		word(Kind.OWNER, "wait", null, false, "Don't put the world back by itself this time.", (g, p, t) -> g.ownerCommand(p, "wait", t));
		word(Kind.OWNER, "event", "?name", false, "Make something happen in the fight. On its own it lists what can.", (g, p, t) -> g.ownerCommand(p, "event", t));
		word(Kind.OWNER, "putin", "player", false, "Put someone in the round that's going.", (g, p, t) -> g.ownerCommand(p, "putin", t));
		word(Kind.OWNER, "powers", "?player", false, "Your powers, or straight to one player's page.", (g, p, t) -> g.openPowers(p, t.isEmpty() ? null : t));
		word(Kind.OWNER, "replay", "?what", true, "Watch the last match again, or a saved one. Also /replay best, pause, slower, faster, back, forward and stop.", (g, p, t) -> g.mayControl(p) ? g.replays.command(p, t) : "Only the owner can show replays.");
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text.strip());
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private Typed() {
	}

	static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			// Open to everyone, or friends would be asked to confirm it. The menu itself checks who may use it.
			for (String root : List.of("mp", "matchpoint")) {
				var all = Commands.literal(root).executes(c -> run(c.getSource(), MENU, ""));
				for (Word w : WORDS) {
					var one = Commands.literal(w.name);
					if (w.bare()) one.executes(c -> run(c.getSource(), w.does, ""));
					if (w.with != null) one.then(Commands.argument(w.takes(), w.with.endsWith("...") ? StringArgument.greedyString() : StringArgument.word()).suggests(fills(w.name, w.kind)).executes(c -> run(c.getSource(), w.does, StringArgument.getString(c, w.takes()))));
					all.then(one);
				}
				// Handing over the owner's seat also works from the server's own console.
				all.then(Commands.literal("owner").executes(c -> {
					Game game = Matchpoint.game();
					if (game != null) game.tellOwner(c.getSource());
					return Command.SINGLE_SUCCESS;
				}).then(Commands.argument("player", StringArgument.word()).suggests(fills("owner", Kind.OWNER)).executes(c -> {
					Game game = Matchpoint.game();
					if (game != null) game.handOver(c.getSource(), StringArgument.getString(c, "player"));
					return Command.SINGLE_SUCCESS;
				})));
				// Anything else is probably a typing mistake.
				all.then(Commands.argument("word", StringArgument.greedyString()).executes(c -> run(c.getSource(), Typed::unknown, StringArgument.getString(c, "word"))));
				dispatcher.register(all);
			}
			for (Word w : WORDS) {
				if (!w.alone) continue;
				var one = Commands.literal(w.name);
				if (w.bare()) one.executes(c -> run(c.getSource(), w.does, ""));
				if (w.with != null) one.then(Commands.argument(w.takes(), w.with.endsWith("...") ? StringArgument.greedyString() : StringArgument.word()).suggests(fills(w.name, w.kind)).executes(c -> run(c.getSource(), w.does, StringArgument.getString(c, w.takes()))));
				dispatcher.register(one);
			}
		});
	}

	/** Fills in what fits while someone types: names, heroes, maps and what can happen, each with what it means. */
	private static SuggestionProvider<CommandSourceStack> fills(String word, Kind kind) {
		ServerOnlyCustomSuggestion fits = (server, context, builder) -> {
			Game game = Matchpoint.game();
			Object source = context.getSource();
			if (game != null && source instanceof CommandSourceStack s && s.getEntity() instanceof ServerPlayer player && (kind != Kind.OWNER || game.mayControl(player))) {
				String begun = builder.getRemainingLowerCase();
				fits(game, player, word).forEach((text, about) -> {
					if (!text.toLowerCase(java.util.Locale.ROOT).startsWith(begun)) return;
					if (about.isEmpty()) builder.suggest(text);
					else builder.suggest(text, Component.literal(about));
				});
			}
			return builder.buildFuture();
		};
		return fits.toBrigadier();
	}

	/** What can follow a word right now, each with what it means. */
	static Map<String, String> fits(Game game, ServerPlayer player, String word) {
		Map<String, String> fits = new LinkedHashMap<>();
		List<ServerPlayer> here = game.server.getPlayerList().getPlayers();
		switch (word) {
			case "bet" -> game.contestants.values().forEach(c -> fits.put(c.name, c.id.equals(player.getUUID()) ? "That's you" : ""));
			case "go", "preset" -> game.presets.all().forEach(p -> fits.put(p.name, p.look().summary().replace("  -  ", ", ")));
			case "mode" -> Mode.ALL.forEach(m -> fits.put(m.label(), m.line()));
			case "cheer", "tomato" -> game.fighters().forEach(c -> fits.put(c.name, ""));
			case "watch" -> {
				for (ServerPlayer p : here) if (p != player && !p.isSpectator()) fits.put(p.getPlainTextName(), Game.hearts(p.getHealth()));
				fits.put("next", "Whoever comes after the one you're watching");
				fits.put("best", "Whoever is in front");
				fits.put("auto", "Always where the most is going on");
				fits.put("free", "Fly around by yourself");
			}
			case "stats" -> {
				here.forEach(p -> fits.put(p.getPlainTextName(), p == player ? "Your own" : ""));
				game.stats.board(Stats.Sort.LEVEL).stream().limit(40).forEach(l -> fits.putIfAbsent(l.name, "Level " + l.level()));
			}
			case "summary" -> {
				fits.put("match", "The last match or game night, round by round");
				fits.put("all", "Every round of this evening together");
				fits.put("copy", "As text, to paste to your friends");
				fits.put("2", "The round before the last one");
			}
			case "leaderboard" -> {
				boolean hidden = game.online.hides(player.getStringUUID());
				fits.put(hidden ? "show" : "hide", hidden ? "Put yourself back on it" : "Take yourself off it");
				if (game.mayControl(player)) fits.put(game.online.shares() && !game.online.canReturn() ? "off" : "on", game.online.shares() && !game.online.canReturn() ? "What's played here doesn't count on it" : "What's played here counts on it");
			}
			case "team" -> {
				for (int i = 0; i < Math.max(2, game.settings.teams); i++) fits.put(Game.TEAM_NAMES.get(i).toLowerCase(java.util.Locale.ROOT), "");
				fits.put("any", "Whichever fits best");
			}
			case "sitout", "powers", "owner" -> {
				for (ServerPlayer p : here) if (p != player || word.equals("powers")) fits.put(p.getPlainTextName(), "");
			}
			case "putin" -> {
				for (ServerPlayer p : here) if (game.canPutIn(p)) fits.put(p.getPlainTextName(), "");
			}
			case "hero" -> {
				for (Heroes.Hero h : Heroes.Hero.values()) fits.put(h.name().toLowerCase(java.util.Locale.ROOT), h.about());
			}
			case "event" -> {
				fits.put("random", "Whatever comes up");
				for (Events.Event e : Events.ALL) if (game.events.can(e)) fits.put(e.key(), e.label() + ": " + e.about());
			}
			case "card" -> count(fits, game.perks.names(player));
			case "mapvote" -> count(fits, game.mapNames());
			case "loadout" -> count(fits, game.settings.loadouts.stream().map(l -> l.name).toList());
			case "crowd" -> count(fits, game.events.ballot().stream().map(Events.Event::label).toList());
			case "night" -> {
				for (int games : new int[] {3, 5, 7, 10}) fits.put(String.valueOf(games), games + " games in a row");
			}
			case "again" -> fits.put("now", "Don't wait for the others. Only the owner can.");
			case "help" -> {
				for (Word w : WORDS) if (w.kind != Kind.OWNER || game.mayControl(player)) fits.put(w.name, w.help);
			}
			default -> {
			}
		}
		return fits;
	}

	private static void count(Map<String, String> fits, List<String> names) {
		for (int i = 0; i < names.size(); i++) fits.put(String.valueOf(i + 1), names.get(i));
	}

	private static final Does MENU = (game, player, text) -> {
		game.menus.open(player);
		return null;
	};

	private static int run(CommandSourceStack source, Does what, String text) {
		Game game = Matchpoint.game();
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			source.sendFailure(Component.literal("Only a player can do this."));
			return 0;
		}
		String problem = game == null ? "Matchpoint isn't running." : what.run(game, player, text);
		if (problem != null) source.sendFailure(Component.literal(problem));
		return Command.SINGLE_SUCCESS;
	}

	/** Finds the word they probably meant. */
	private static String unknown(Game game, ServerPlayer player, String text) {
		String typed = text.strip().toLowerCase(java.util.Locale.ROOT).split(" ")[0];
		boolean owner = game.mayControl(player);
		Word near = null;
		int best = 3;
		for (Word w : WORDS) {
			if (w.kind == Kind.OWNER && !owner) continue;
			int off = w.name.startsWith(typed) ? 0 : distance(typed, w.name);
			if (off < best) {
				best = off;
				near = w;
			}
		}
		String say = near == null ? "[All commands]" : "[" + near.typed() + "]", go = near == null ? "/mp help" : near.typed();
		player.sendSystemMessage(Component.literal("There's no /mp " + typed + ". " + (near == null ? "" : "Did you mean ")).withStyle(ChatFormatting.RED)
			.append(Component.literal(say).withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.SuggestCommand(go)))));
		return null;
	}

	/** How many letters have to change to get from one word to the other. */
	static int distance(String a, String b) {
		int[] row = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) row[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			int corner = row[0];
			row[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int up = row[j];
				row[j] = Math.min(Math.min(row[j] + 1, row[j - 1] + 1), corner + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
				corner = up;
			}
		}
		return row[b.length()];
	}

	/** Every command in a few lines, sorted by what it's for. Hovering says what one does, and a click puts it in the chat box. */
	static void help(Game game, ServerPlayer player, String about) {
		if (!about.isEmpty()) {
			String name = about.replace("/", "").replace("mp ", "").strip().toLowerCase(java.util.Locale.ROOT);
			for (Word w : WORDS) {
				if (!w.name.equals(name)) continue;
				player.sendSystemMessage(Component.literal(w.typed() + (w.with == null ? "" : w.bare() ? " [" + w.takes() + "]" : " <" + w.takes() + ">")).withStyle(ChatFormatting.AQUA)
					.append(Component.literal("  " + w.help).withStyle(ChatFormatting.GRAY)));
				return;
			}
		}
		Map<Kind, List<Word>> kinds = new LinkedHashMap<>();
		for (Word w : WORDS) if (w.kind != Kind.OWNER || game.mayControl(player)) kinds.computeIfAbsent(w.kind, k -> new ArrayList<>()).add(w);
		player.sendSystemMessage(Component.literal("Matchpoint commands").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("  hover to see what one does, click to use it").withStyle(st -> st.withColor(ChatFormatting.GRAY).withBold(false))));
		kinds.forEach((kind, words) -> {
			MutableComponent line = Component.literal(kind.label + ": ").withStyle(ChatFormatting.GRAY);
			for (Word w : words) {
				line.append(Component.literal(w.typed()).withStyle(st -> st.withColor(kind.color).withClickEvent(new ClickEvent.SuggestCommand(w.typed() + (w.with == null ? "" : " ")))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(w.help))))).append("   ");
			}
			player.sendSystemMessage(line);
		});
		player.sendSystemMessage(Component.literal("/mp").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp")))
			.append(Component.literal(" on its own opens the menu. With the mod, K does too.").withStyle(ChatFormatting.GRAY)));
	}
}
