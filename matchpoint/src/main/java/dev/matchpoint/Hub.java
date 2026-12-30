package dev.matchpoint;

import dev.matchpoint.Options.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The first pages of the menu for everyone without the mod: your own presets, or a game to start from, change what
 * matters most about it, go. The same as in the panel. Everything else is one click further, in {@link Menus}.
 */
final class Hub {
	/** Where the games go: three rows of seven, with room around them. */
	private static final int[] PLACES = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

	private final Game game;
	private final Menus menus;
	/** Which tab someone had open: -1 is the presets, the rest are the groups of games. */
	private final Map<UUID, Integer> tabs = new HashMap<>();
	/** How far down the list of presets they are, when there are many. */
	private final Map<UUID, Integer> turned = new HashMap<>();
	/** Which of the four steps someone is at who's being shown around. */
	private final Map<UUID, Integer> steps = new HashMap<>();
	private static final List<String> STEPS = List.of("1/4  Pick what to play", "2/4  Change anything you like", "3/4  Keep it. Click the book", "4/4  Friends here? Press Go!");
	private static final String[] GROUP_ICONS = {"iron_sword", "red_bed", "slime_ball", "spyglass", "wither_skeleton_skull"};

	Hub(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	void forget(ServerPlayer p) {
		tabs.remove(p.getUUID());
		turned.remove(p.getUUID());
		steps.remove(p.getUUID());
	}

	/** Which step they're at, or 0. */
	private int step(ServerPlayer p) {
		return steps.getOrDefault(p.getUUID(), 0);
	}

	private String title(ServerPlayer p, String otherwise) {
		int step = step(p);
		return step == 0 ? otherwise : STEPS.get(step - 1);
	}

	/** Shows someone around: four clicks, and their first game is set up. */
	void around(ServerPlayer p) {
		steps.put(p.getUUID(), 1);
		tabs.put(p.getUUID(), 0);
		game.tours.done(p);
		open(p);
	}

	private void next(ServerPlayer p, int from) {
		if (step(p) != from) return;
		steps.put(p.getUUID(), from + 1);
		Game.soundFor(p, net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 0.9f + from * 0.15f);
	}

	/** They saved a preset, on the page for its name. */
	void saved(ServerPlayer p) {
		next(p, 3);
		tabs.put(p.getUUID(), -1);
		turned.remove(p.getUUID());
		open(p);
	}

	/** What the settings are called: the preset they came from, or just the game. */
	private String name(Settings s) {
		Presets.Preset preset = game.presets.of(s);
		return preset == null ? s.goal.label : preset.name;
	}

	private String icon(Settings s) {
		Presets.Preset preset = game.presets.of(s);
		return preset == null ? Icons.value(s.goal) : preset.picture();
	}

	private Settings settings(ServerPlayer p) {
		return menus.settingsOf(p);
	}

	private static List<Component> lines(Object... parts) {
		List<Component> all = new ArrayList<>();
		for (Object part : parts) {
			if (part instanceof Component c) all.add(c);
			else if (part instanceof List<?> l) for (Object o : l) all.add((Component) o);
		}
		return all;
	}

	private static Component hint(String text) {
		return Chest.text(text, ChatFormatting.YELLOW);
	}

	// The first page

	void open(ServerPlayer p) {
		if (step(p) == 0 && game.tours.needs(p) && menus.mayChange(p) && menus.mayStart(p)) {
			around(p);
			return;
		}
		if (step(p) == 2 || step(p) == 3) {
			game(p);
			return;
		}
		Chest.open(p, title(p, "Matchpoint"), page -> {
			UUID id = p.getUUID();
			List<Presets.Preset> presets = game.presets.all();
			int tab = tabs.getOrDefault(id, presets.isEmpty() ? 0 : -1);
			page.put(0, tabbed(Chest.picture("bookshelf", Chest.text("My presets", ChatFormatting.GOLD), Chest.wrap(presets.isEmpty() ? "Games you've set up yourself, to play again with one click. There are none yet." : "Games that were set up here, to play again with one click.", ChatFormatting.GRAY)), tab == -1), () -> tabs.put(id, -1));
			for (int i = 0; i < Mode.GROUPS.size(); i++) {
				int at = i;
				page.put(i + 1, tabbed(Chest.picture(GROUP_ICONS[i], Chest.text(Mode.GROUPS.get(i).label, ChatFormatting.AQUA), Chest.wrap(Mode.about(Mode.GROUPS.get(i)), ChatFormatting.GRAY)), tab == i), () -> tabs.put(id, at));
			}
			Mode surprise = Mode.of(Settings.Goal.RANDOM);
			page.put(6, Chest.picture(surprise.icon(), Chest.text(surprise.label(), ChatFormatting.LIGHT_PURPLE), Chest.wrap(surprise.line() + ".", ChatFormatting.GRAY)), () -> choose(p, surprise));
			page.put(7, Chest.picture("water_bucket", Chest.text("Start over", ChatFormatting.WHITE), lines(Chest.wrap("Puts everything about the game back to how it starts, on every page. Your presets stay.", ChatFormatting.GRAY), Component.empty(), hint("Shift-click to do it"))), (right, shift) -> {
				if (shift && may(p)) menus.replace(p, Mode.fresh(settings(p)));
			});
			page.put(8, Chest.shining(Chest.picture("golden_helmet", Chest.text("Game Night", ChatFormatting.GOLD), lines(Chest.wrap("Party games in a row. Everyone meets on an island in the sky, runs to the game they want next, and wins stars. At the end, someone gets the crown.", ChatFormatting.GRAY), Component.empty(), hint("Click to choose how many games")))), () -> menus.click(p, "night"));
			if (menus.mayChange(p) && menus.mayStart(p)) page.put(9, Chest.picture("bell", Chest.text("Let everyone vote", ChatFormatting.LIGHT_PURPLE), Chest.wrap("Everybody picks from a few games, and whatever wins starts by itself.", ChatFormatting.GRAY)), () -> {
				String problem = game.poll.start(p);
				if (problem != null) p.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
			});
			if (menus.mayChange(p)) page.put(17, Chest.picture("spyglass", Chest.text("Find...", ChatFormatting.AQUA), lines(Chest.wrap("A map, a game, a twist or a setting, by a word.", ChatFormatting.GRAY), Component.empty(), Chest.text("Or type /mp find and the word", ChatFormatting.DARK_GRAY))), () -> menus.askFind(p));
			if (tab < 0) presets(p, page, presets);
			else {
				List<Mode> shown = Mode.in(Mode.GROUPS.get(tab));
				for (int i = 0; i < Math.min(shown.size(), PLACES.length); i++) {
					Mode mode = shown.get(i);
					page.put(PLACES[i], card(p, mode), () -> choose(p, mode));
				}
			}
			page.put(35, Chest.picture("knowledge_book", Chest.text("How this works", ChatFormatting.AQUA), lines(Chest.wrap("Pick a game and press Go! Your friends just join your world, they don't need the mod.", ChatFormatting.GRAY), Component.empty(),
				Chest.wrap("After the game, the world and everyone's items go back to how they were.", ChatFormatting.GRAY), Component.empty(), hint("Click to be shown around"), Chest.text("Shift-click: everything you can type", ChatFormatting.DARK_GRAY))), (right, shift) -> {
				if (!shift && menus.mayChange(p) && menus.mayStart(p)) {
					around(p);
					return;
				}
				p.closeContainer();
				game.help(p);
			});
			bottom(p, page, false);
		});
	}

	/** Everyone's own, with room for the one that's still to be made. */
	private void presets(ServerPlayer p, Chest page, List<Presets.Preset> presets) {
		int each = PLACES.length - 1, pages = Math.max(1, (presets.size() + each - 1) / each), at = Math.clamp(turned.getOrDefault(p.getUUID(), 0), 0, pages - 1);
		for (int i = 0; i < each && at * each + i < presets.size(); i++) {
			Presets.Preset preset = presets.get(at * each + i);
			Settings now = settings(p);
			boolean chosen = preset.id.equals(now.preset);
			List<Component> about = lines(Chest.wrap(preset.look().summary().replace("  -  ", ", "), ChatFormatting.GRAY), Component.empty(),
				Chest.text((preset.byName.isEmpty() ? "" : "By " + preset.byName + ". ") + (preset.played == 0 ? "Not played yet" : preset.played == 1 ? "Played once" : "Played " + preset.played + " times"), ChatFormatting.DARK_GRAY),
				chosen && game.presets.changed(now) ? Chest.text("Chosen, and changed since", ChatFormatting.YELLOW) : List.of(), hint(chosen ? "Chosen. Click to see its settings" : "Click to choose it"), Chest.text("Shift-click: its name, picture, place and more", ChatFormatting.DARK_GRAY));
			page.put(PLACES[i], tabbed(Chest.picture(preset.picture(), Component.literal(preset.name).withStyle(chosen ? ChatFormatting.GREEN : ChatFormatting.GOLD, ChatFormatting.BOLD), about), chosen), (right, shift) -> {
				if (!may(p)) return;
				if (shift || right) {
					one(p, preset.id, false);
					return;
				}
				if (!chosen) menus.usePreset(p, preset.id);
				game(p);
			});
		}
		if (at > 0) page.put(18, Chest.picture("arrow", Chest.text("Earlier ones", ChatFormatting.WHITE), List.of()), () -> turned.put(p.getUUID(), at - 1));
		if (at < pages - 1) page.put(26, Chest.picture("arrow", Chest.text("More", ChatFormatting.WHITE), List.of()), () -> turned.put(p.getUUID(), at + 1));
		if (menus.mayChange(p)) page.put(presets.isEmpty() ? 22 : PLACES[each], saving(p, false), () -> menus.namePreset(p, null));
		String gone = game.mayControl(p) ? game.presets.gone() : "";
		if (!gone.isEmpty()) page.put(27, Chest.picture("lead", Chest.text("Bring back " + gone, ChatFormatting.WHITE), Chest.wrap("The last one you threw away.", ChatFormatting.GRAY)), () -> menus.preset(p, "back", "", "", "", ""));
	}

	private ItemStack saving(ServerPlayer p, boolean shining) {
		ItemStack book = Chest.picture("writable_book", Chest.text("Save this as a preset", ChatFormatting.GREEN), lines(Chest.wrap("Keeps everything you've chosen, on every page, to play again with one click.", ChatFormatting.GRAY), Component.empty(), Chest.wrap("Now: " + settings(p).summary().replace("  -  ", ", "), ChatFormatting.DARK_GRAY)));
		return shining ? Chest.shining(book) : book;
	}

	/** What there is to do with one preset. */
	private void one(ServerPlayer p, String id, boolean sure) {
		Presets.Preset preset = game.presets.find(id);
		if (preset == null) {
			open(p);
			return;
		}
		boolean mine = game.presets.mine(p, preset, game.mayControl(p));
		Chest.open(p, preset.name, page -> {
			page.put(4, Chest.shining(Chest.picture(preset.picture(), Component.literal(preset.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Chest.wrap(preset.look().summary().replace("  -  ", ", "), ChatFormatting.GRAY))), (Chest.Click) null);
			page.put(19, Chest.picture("lime_dye", Chest.text("Choose it", ChatFormatting.GREEN), List.of()), () -> {
				menus.usePreset(p, id);
				game(p);
			});
			if (mine) {
				page.put(20, Chest.picture("writable_book", Chest.text("Save over it", ChatFormatting.AQUA), lines(Chest.wrap("What you've chosen now takes its place.", ChatFormatting.GRAY), Component.empty(), Chest.wrap("Now: " + settings(p).summary().replace("  -  ", ", "), ChatFormatting.DARK_GRAY))), () -> menus.preset(p, "update", id, "", "", ""));
				page.put(21, Chest.picture("name_tag", Chest.text("Another name", ChatFormatting.AQUA), List.of()), () -> menus.namePreset(p, preset));
				page.put(22, Chest.picture("painting", Chest.text("Another picture", ChatFormatting.AQUA), List.of()), () -> pictures(p, id));
				page.put(23, Chest.picture("arrow", Chest.text("Further to the front", ChatFormatting.AQUA), List.of(hint("Shift-click: all the way"))), (right, shift) -> menus.preset(p, shift ? "first" : "earlier", id, "", "", ""));
				page.put(24, Chest.picture("spectral_arrow", Chest.text("Further to the back", ChatFormatting.AQUA), List.of()), () -> menus.preset(p, "later", id, "", "", ""));
				page.put(25, Chest.picture("lava_bucket", Chest.text(sure ? "Really throw it away?" : "Throw it away", ChatFormatting.RED), sure ? List.of(hint("Click once more")) : List.of()), () -> {
					if (sure) menus.preset(p, "remove", id, "", "", "");
					if (sure) open(p);
					else one(p, id, true);
				});
			} else page.put(22, Chest.picture("paper", Chest.text("By " + preset.byName, ChatFormatting.WHITE), Chest.wrap("Only the owner and whoever made it can change it.", ChatFormatting.GRAY)), (Chest.Click) null);
			page.put(31, Chest.picture("clock", Chest.text("Number " + (game.presets.all().indexOf(preset) + 1) + " of " + game.presets.all().size(), ChatFormatting.WHITE), List.of(Chest.text(preset.played == 1 ? "Played once" : "Played " + preset.played + " times", ChatFormatting.GRAY))), (Chest.Click) null);
			page.line(4, "light_blue");
			page.put(49, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> open(p));
		});
	}

	private void pictures(ServerPlayer p, String id) {
		Chest.open(p, "Pick a picture", page -> {
			for (int i = 0; i < Presets.ICONS.size(); i++) {
				String icon = Presets.ICONS.get(i);
				page.put(i, Chest.picture(icon, hint("This one"), List.of()), () -> {
					menus.preset(p, "icon", id, "", icon, "");
					one(p, id, false);
				});
			}
			page.put(49, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> one(p, id, false));
		});
	}

	private static ItemStack tabbed(ItemStack picture, boolean open) {
		return open ? Chest.shining(picture) : picture;
	}

	private void choose(ServerPlayer p, Mode mode) {
		if (settings(p).goal != mode.goal()) {
			if (!may(p)) return;
			menus.replace(p, Mode.pick(settings(p), mode.goal()));
		}
		next(p, 1);
		game(p);
	}

	/** Says so when someone may only start games. */
	private boolean may(ServerPlayer p) {
		if (menus.mayChange(p)) return true;
		p.sendSystemMessage(Component.literal("You can start games, but not change the settings.").withStyle(ChatFormatting.GRAY));
		return false;
	}

	private ItemStack card(ServerPlayer p, Mode mode) {
		Settings s = settings(p);
		boolean now = s.goal == mode.goal();
		int here = playing(s);
		String who = game.whoWants(mode.goal());
		List<Component> about = lines(Chest.text(mode.line(), ChatFormatting.WHITE), Component.empty(), Chest.wrap(mode.goal().help, ChatFormatting.GRAY), Component.empty(),
			Chest.text(mode.players(), here < mode.least() ? ChatFormatting.RED : ChatFormatting.DARK_GRAY), who.isEmpty() ? List.of() : Chest.text("\u2665 " + who, ChatFormatting.LIGHT_PURPLE), hint(now ? "Chosen. Click to see its settings" : "Click to choose it"));
		return tabbed(Chest.picture(mode.icon(), Component.literal(mode.label() + (who.isEmpty() ? "" : " \u2665")).withStyle(now ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), about), now);
	}

	private int playing(Settings s) {
		return (int) game.server.getPlayerList().getPlayers().stream().filter(o -> !s.spectators.contains(o.getStringUUID())).count();
	}

	/** The last two rows, the same on every page: what's chosen, and everything you can do with it. */
	private void bottom(ServerPlayer p, Chest page, boolean onGame) {
		Settings s = settings(p);
		Mode now = Mode.of(s.goal);
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds();
		String live = game.liveLine();
		page.line(4, busy ? "lime" : "light_blue");
		if (!onGame) page.put(45, Chest.picture(icon(s), Component.literal("This game: " + name(s)).withStyle(ChatFormatting.GREEN), lines(Chest.wrap(s.summary().replace("  -  ", ", "), ChatFormatting.GRAY), Component.empty(), hint("Click for its settings"))), () -> game(p));
		else page.put(45, Chest.picture("arrow", Chest.text("Back to all games", ChatFormatting.WHITE), List.of()), () -> {
			if (step(p) > 0) steps.put(p.getUUID(), 1);
			open(p);
		});
		int at = 46;
		if (menus.mayChange(p)) page.put(at++, Chest.picture("comparator", Chest.text("Every setting", ChatFormatting.AQUA), Chest.wrap("Maps, items, twists, teams, rules, the world and more, page by page.", ChatFormatting.GRAY)), () -> menus.click(p, "tab:0"));
		page.put(at++, Chest.picture("golden_helmet", Chest.text("Stats and leaderboards", ChatFormatting.GOLD), Chest.wrap("Everyone's lifetime stats, levels and badges, who's the best here, and the best in the world.", ChatFormatting.GRAY)), () -> game.menus.stats.open(p, "you", p.getStringUUID()));
		page.put(at++, Chest.picture("player_head", Chest.text("You", ChatFormatting.AQUA), Chest.wrap("Just for you: how to play, your sounds, getting ready, watching someone, your records.", ChatFormatting.GRAY)), () -> menus.click(p, "me"));
		if (menus.powers(p)) page.put(at++, Chest.picture("command_block", Chest.text("Owner powers", ChatFormatting.GOLD), Chest.wrap("Freeze, boost, watch, stop someone from building, change the weather and more. Only you have this.", ChatFormatting.GRAY)), () -> menus.click(p, "powers"));
		if (menus.previews(p)) page.put(at++, Chest.picture("spectral_arrow", Chest.text("Back to my own", ChatFormatting.GOLD), Chest.wrap("This is what friends see. Your own menu has the Owner page and your powers.", ChatFormatting.GRAY)), () -> menus.click(p, "back"));
		boolean start = menus.mayStart(p) && !busy && !game.replaying(), stop = menus.mayStop(p);
		at = 53;
		if (start) {
			int here = playing(s);
			boolean few = here < now.least();
			page.put(at--, tabbed(Chest.picture("lime_concrete", Component.literal(game.phase() == Phase.ENDED ? "Play again" : "Go!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), lines(Chest.text(name(s) + " with " + here + (here == 1 ? " player" : " players"), ChatFormatting.WHITE),
				few ? Chest.wrap("It's better with " + now.least() + " or more.", ChatFormatting.YELLOW) : List.of(), menus.asksFirst(p) ? Chest.wrap("The owner has to agree first.", ChatFormatting.GRAY) : List.of())), step(p) == 4), () -> {
					if (step(p) == 4) p.sendSystemMessage(Component.literal("That's all there is to it! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(Component.literal("/mp opens this again.").withStyle(st -> st.withBold(false).withColor(ChatFormatting.GRAY))));
					steps.remove(p.getUUID());
					p.closeContainer();
					menus.click(p, "start");
				});
		}
		if (stop) {
			if (game.phase().running() || game.isBetweenRounds()) page.put(at--, control("red_concrete", "Stop", "End the game without a winner. During a fight it asks first."), () -> act(p, "stop"));
			if (game.phase() == Phase.FIGHT) page.put(at--, control(game.isPaused() ? "lime_dye" : "gray_dye", game.isPaused() ? "Resume" : "Pause", "Freeze everything while someone takes a break."), () -> game.control(p, "pause"));
			if (game.phase() == Phase.GATHER) page.put(at--, control("iron_sword", "Fight now", "End gathering early."), () -> act(p, "skip"));
			if (game.phase() == Phase.LOBBY && game.canExtend()) page.put(at--, control("lime_dye", "Start now", "Whatever has the most people on it."), () -> act(p, "skip"));
			if (game.canExtend()) page.put(at--, control("clock", game.phase() == Phase.LOBBY ? "More time" : "+1 minute", "Give everyone more time."), () -> game.control(p, "more"));
			if (game.canReset()) page.put(at--, control("tnt", "Reset", "Puts everything back to how it was before the game."), () -> act(p, "reset"));
		}
		if (step(p) > 0) page.put(44, Chest.picture("feather", Chest.text("I'll find my way", ChatFormatting.GRAY), List.of(Chest.text("Stops showing you around", ChatFormatting.DARK_GRAY))), () -> {
			steps.remove(p.getUUID());
			open(p);
		});
		if (busy || game.replaying()) page.put(40, Chest.picture("lime_stained_glass_pane", Component.literal(game.replaying() ? "A replay is playing" : game.isBetweenRounds() ? "Between rounds" : game.isPaused() ? "Paused" : game.phase().label).withStyle(ChatFormatting.GREEN), live.isEmpty() ? List.of() : Chest.wrap(live.replace("  -  ", ", "), ChatFormatting.GRAY)), (Chest.Click) null);
	}

	private static ItemStack control(String icon, String name, String about) {
		return Chest.picture(icon, Component.literal(name).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), Chest.wrap(about, ChatFormatting.GRAY));
	}

	private void act(ServerPlayer p, String what) {
		p.closeContainer();
		menus.click(p, "control:" + what);
	}

	// One game

	/** What matters most about the chosen game, each with one click to change it. */
	void game(ServerPlayer p) {
		Chest.open(p, title(p, name(settings(p))), page -> {
			Settings s = settings(p);
			Mode now = Mode.of(s.goal);
			Presets.Preset preset = game.presets.of(s);
			boolean changed = game.presets.changed(s);
			List<Component> about = lines(preset == null ? List.of() : Chest.text(now.label() + (changed ? ", changed since" : ""), changed ? ChatFormatting.YELLOW : ChatFormatting.WHITE), Chest.text(now.line(), ChatFormatting.WHITE), Component.empty(), Chest.wrap(s.goal.help, ChatFormatting.GRAY), Component.empty(), Chest.text(now.players(), ChatFormatting.DARK_GRAY));
			page.put(4, Chest.shining(Chest.picture(icon(s), Component.literal(name(s)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), about)), (Chest.Click) null);
			if (menus.mayChange(p)) {
				if (preset != null && changed && game.presets.mine(p, preset, game.mayControl(p))) page.put(6, Chest.picture("lime_dye", Chest.text("Save the changes to " + preset.name, ChatFormatting.GREEN), List.of()), () -> menus.preset(p, "update", preset.id, "", "", ""));
				if (preset != null && changed) page.put(7, Chest.picture("water_bucket", Chest.text("Back to how it was saved", ChatFormatting.WHITE), List.of()), () -> menus.usePreset(p, preset.id));
				page.put(8, saving(p, step(p) == 3), () -> menus.namePreset(p, null));
			}
			List<Option> options = now.options(s);
			for (int i = 0; i < Math.min(options.size(), PLACES.length); i++) {
				Option option = options.get(i);
				page.put(PLACES[i], picture(option, s), (right, shift) -> {
					if (!may(p)) return;
					Settings before = settings(p);
					press(p, option, right, shift);
					if (step(p) == 2 && settings(p) != before) {
						next(p, 2);
						game(p);
					}
				});
			}
			bottom(p, page, true);
		});
	}

	private static ItemStack picture(Option option, Settings s) {
		if (option instanceof Options.Special) {
			boolean twists = option.key.equals("twists");
			String now = twists ? s.twists.isEmpty() ? "None" : String.join(", ", s.twists.stream().map(t -> t.label).toList()) : s.loadouts.stream().filter(l -> l.id.equals(s.loadout)).map(l -> l.name).findFirst().orElse("Your own choice");
			ItemStack icon = Chest.picture(Icons.option(option), Component.literal(twists ? "Twists" : "Loadout").withStyle(ChatFormatting.AQUA), lines(Chest.wrap(now, ChatFormatting.GREEN), Component.empty(), hint(twists ? "Click to choose" : "Click to see them all")));
			return twists && !s.twists.isEmpty() ? Chest.shining(icon) : icon;
		}
		String help = option instanceof Options.Choice<?> choice ? about(choice, s) : option.help();
		List<Component> lines = new ArrayList<>(Chest.wrap(help, ChatFormatting.GRAY));
		if (!lines.isEmpty()) lines.add(Component.empty());
		if (option instanceof Options.Choice<?> choice && !choice.list) lines.addAll(values(choice, s));
		lines.add(hint(switch (option) {
			case Options.Toggle toggle -> "Click to turn it " + (toggle.on(s) ? "off" : "on");
			case Options.Number number -> "Click for more, right-click for less";
			case Options.Choice<?> choice when choice.list -> "Click to choose from a list";
			case Options.Choice<?> choice -> "Click for the next, right-click to go back";
			default -> "Click to change it";
		}));
		if (option instanceof Options.Number) lines.add(Chest.text("Shift: five steps at once", ChatFormatting.DARK_GRAY));
		boolean on = option instanceof Options.Toggle toggle && toggle.on(s);
		String icon = option instanceof Options.Toggle ? on ? "lime_dye" : "gray_dye" : Icons.option(option);
		if (option instanceof Options.Choice<?> choice && choice.get(s) instanceof ArenaMap map) icon = Icons.map(map);
		String value = option instanceof Options.Items items ? Stacks.summary(items.get(s)) : option.value(s);
		return Chest.picture(icon, Component.literal(option.label(s) + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(value).withStyle(option instanceof Options.Toggle && !on ? ChatFormatting.GRAY : ChatFormatting.GREEN)), lines);
	}

	private static <T> String about(Options.Choice<T> choice, Settings s) {
		return choice.about(choice.get(s));
	}

	/** All it can be, with an arrow at what it is. */
	private static <T> List<Component> values(Options.Choice<T> choice, Settings s) {
		List<Component> lines = new ArrayList<>();
		int now = choice.values.indexOf(choice.get(s)), from = Math.clamp(now - 4, 0, Math.max(0, choice.values.size() - 9));
		for (int i = from; i < Math.min(choice.values.size(), from + 9); i++) lines.add(Chest.text((i == now ? "\u25B6 " : "   ") + choice.name(choice.values.get(i)), i == now ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
		lines.add(Component.empty());
		return lines;
	}

	private void press(ServerPlayer p, Option option, boolean right, boolean shift) {
		Settings s = settings(p);
		switch (option) {
			case Options.Toggle toggle -> menus.change(p, c -> toggle.set(c, !toggle.on(c)));
			case Options.Number number -> menus.change(p, c -> {
				List<Integer> stops = number.stops(c);
				int now = number.get(c), at = 0;
				for (int i = 0; i < stops.size(); i++) if (Math.abs(stops.get(i) - now) < Math.abs(stops.get(at) - now)) at = i;
				number.set(c, stops.get(Math.clamp(at + (right ? -1 : 1) * (shift ? 5 : 1), 0, stops.size() - 1)));
			});
			case Options.Choice<?> choice when choice.list -> list(p, choice);
			case Options.Choice<?> choice -> menus.change(p, c -> next(choice, c, right ? -1 : 1));
			case Options.Special special when special.key.equals("twists") -> twists(p);
			case Options.Special special when special.key.equals("loadout") -> LoadoutPage.manage(game, p);
			default -> menus.click(p, "tab:" + Options.page("Items"));
		}
	}

	private static <T> void next(Options.Choice<T> choice, Settings s, int by) {
		choice.set(s, choice.values.get(Math.floorMod(choice.values.indexOf(choice.get(s)) + by, choice.values.size())));
	}

	/** Everything a long list has, each with its own picture. */
	private <T> void list(ServerPlayer p, Options.Choice<T> choice) {
		Chest.open(p, choice.label(settings(p)), page -> {
			T now = choice.get(settings(p));
			for (int i = 0; i < Math.min(choice.values.size(), 45); i++) {
				T value = choice.values.get(i);
				boolean on = value.equals(now);
				page.put(i, tabbed(Chest.picture(Icons.value(value), Component.literal(choice.name(value)).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(value instanceof ArenaMap map && !map.style().isEmpty() ? Chest.text(map.style(), ChatFormatting.GOLD) : List.of(), Chest.wrap(choice.about(value), ChatFormatting.GRAY), Component.empty(), hint(on ? "This is it now" : "Click to choose it"), mix(p, value))), on), (right, shift) -> {
					// A right-click on a map only says whether it can come up by itself.
					if (right && value instanceof ArenaMap map && ArenaMap.BUILT.contains(map)) {
						menus.change(p, c -> {
							if (!c.mapsOut.remove(map)) c.mapsOut.add(map);
						});
						return;
					}
					Settings before = settings(p);
					menus.change(p, c -> choice.set(c, value));
					if (settings(p) != before) next(p, 2);
					game(p);
				});
			}
			page.put(49, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> game(p));
		});
	}

	/** Whether a map can come up in votes and surprises. */
	private List<Component> mix(ServerPlayer p, Object value) {
		if (!(value instanceof ArenaMap map) || !ArenaMap.BUILT.contains(map)) return List.of();
		boolean out = settings(p).mapsOut.contains(map);
		return List.of(Chest.text(out ? "Left out of votes and surprises" : "Can come up in votes and surprises", out ? ChatFormatting.RED : ChatFormatting.DARK_GREEN), hint(out ? "Right-click to put it back in" : "Right-click to leave it out"));
	}

	/** Everything that has to do with a word, and a click does what it would do on its own page. */
	void find(ServerPlayer p, String words) {
		record Hit(int place, ItemStack picture, Chest.Click click) {
		}
		Chest.open(p, "Found for: " + words, page -> {
			Settings s = settings(p);
			List<Hit> hits = new ArrayList<>();
			for (Presets.Preset preset : game.presets.all()) hits.add(new Hit(Finder.place(preset.name, "preset " + preset.look().summary(), words), tabbed(Chest.picture(preset.picture(), Chest.text(preset.name, ChatFormatting.GOLD), lines(Chest.text("Preset", ChatFormatting.DARK_GRAY), Chest.wrap(preset.look().summary().replace("  -  ", ", "), ChatFormatting.GRAY))), preset.id.equals(s.preset)), (right, shift) -> {
				if (!may(p)) return;
				menus.usePreset(p, preset.id);
				game(p);
			}));
			for (Mode mode : Mode.ALL) hits.add(new Hit(Finder.place(mode.label(), "game " + mode.line(), words), card(p, mode), (right, shift) -> choose(p, mode)));
			for (ArenaMap map : ArenaMap.BUILT) hits.add(new Hit(Finder.place(map.label, "map " + map.style() + " " + map.description, words), tabbed(Chest.picture(Icons.map(map), Chest.text(map.label, s.map == map ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.text("Map", ChatFormatting.DARK_GRAY), Chest.wrap(map.description, ChatFormatting.GRAY), Component.empty(), hint(s.map == map ? "Chosen" : "Click to play there"))), s.map == map), (right, shift) -> {
				if (may(p)) menus.change(p, c -> c.map = map);
			}));
			for (Twist twist : Twist.values()) {
				boolean on = s.twists.contains(twist);
				hits.add(new Hit(Finder.place(twist.label, "twist " + twist.group.label + " " + twist.description, words), tabbed(Chest.picture(Icons.twist(twist), Chest.text(twist.label, on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.text("Twist", ChatFormatting.DARK_GRAY), Chest.wrap(twist.description, ChatFormatting.GRAY), Component.empty(), hint(on ? "On. Click to turn it off" : "Click to turn it on"))), on), (right, shift) -> {
					if (may(p)) menus.change(p, c -> Twist.toggle(c.twists, twist));
				}));
			}
			for (Options.Page tab : Options.SHARED) for (Options.Section section : tab.sections()) for (Option option : section.shown(s)) {
				if (option instanceof Options.Note || option instanceof Options.Special && !option.key.equals("twists") && !option.key.equals("loadout")) continue;
				String name = option instanceof Options.Special ? option.key : option.label(s);
				hits.add(new Hit(Finder.place(name, tab.title() + " " + section.title() + " " + Finder.also(option), words), picture(option, s), (right, shift) -> {
					if (may(p)) press(p, option, right, shift);
				}));
			}
			// The order never depends on what's chosen, so nothing moves away from under the mouse.
			List<Hit> found = hits.stream().filter(hit -> hit.place < Finder.NO).sorted(java.util.Comparator.comparingInt(Hit::place)).limit(45).toList();
			for (int i = 0; i < found.size(); i++) page.put(i, found.get(i).picture, found.get(i).click);
			if (found.isEmpty()) page.put(22, Chest.picture("cobweb", Chest.text("Nothing like that", ChatFormatting.WHITE), Chest.wrap("Try another word, such as volcano, pvp or hearts.", ChatFormatting.GRAY)), (Chest.Click) null);
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> open(p));
			page.put(49, Chest.picture("spyglass", Chest.text("Another word", ChatFormatting.AQUA), List.of()), () -> menus.askFind(p));
		});
	}

	/** All twists at once: a click turns one on or off. */
	private void twists(ServerPlayer p) {
		Chest.open(p, "Twists", page -> {
			Settings s = settings(p);
			Twist[] all = Twist.values();
			for (int i = 0; i < Math.min(all.length, 47); i++) {
				Twist twist = all[i];
				boolean on = s.twists.contains(twist);
				page.put(i, tabbed(Chest.picture(Icons.twist(twist), Component.literal(twist.label).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.text(twist.group.label, ChatFormatting.DARK_GRAY), Chest.wrap(twist.description, ChatFormatting.GRAY), Component.empty(), hint(on ? "On. Click to turn it off" : "Click to turn it on"))), on),
					() -> menus.change(p, c -> Twist.toggle(c.twists, twist)));
			}
			page.put(51, Chest.picture("ender_eye", Chest.text("Surprise me", ChatFormatting.LIGHT_PURPLE), Chest.wrap("Three random ones that go together.", ChatFormatting.GRAY)), () -> menus.change(p, Menus::randomTwists));
			page.put(52, Chest.picture("water_bucket", Chest.text("All off", ChatFormatting.WHITE), List.of()), () -> menus.change(p, c -> c.twists.clear()));
			page.put(53, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> game(p));
		});
	}
}
