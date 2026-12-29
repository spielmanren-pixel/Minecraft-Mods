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
 * The first pages of the menu for everyone without the mod: pick a game, change what matters most about it, go. The
 * same games in the same places as in the panel. Everything else is one click further, in {@link Menus}.
 */
final class Hub {
	/** Where the games go: three rows of seven, with room around them. */
	private static final int[] PLACES = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

	private final Game game;
	private final Menus menus;
	/** Which row of tabs someone had open: -1 is their favorites. */
	private final Map<UUID, Integer> tabs = new HashMap<>();

	Hub(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	void forget(ServerPlayer p) {
		tabs.remove(p.getUUID());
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
		Chest.open(p, "Matchpoint", page -> {
			int tab = tabs.getOrDefault(p.getUUID(), -1);
			Ready.Group[] groups = Ready.Group.values();
			page.put(0, tabbed(Chest.picture("nether_star", Chest.text("Favorites", ChatFormatting.GOLD), Chest.wrap("The games you play most. Shift-click a game to add it, or to take it off.", ChatFormatting.GRAY)), tab == -1), () -> tabs.put(p.getUUID(), -1));
			String[] icons = {"red_bed", "iron_sword", "slime_ball", "spyglass", "wither_skeleton_skull"};
			for (int i = 0; i < groups.length; i++) {
				int at = i;
				page.put(i + 1, tabbed(Chest.picture(icons[i], Chest.text(groups[i].label, ChatFormatting.AQUA), Chest.wrap(groups[i].about, ChatFormatting.GRAY)), tab == i), () -> tabs.put(p.getUUID(), at));
			}
			Ready surprise = Ready.find("surprise");
			page.put(6, Chest.picture(surprise.icon(), Chest.text(surprise.label(), ChatFormatting.LIGHT_PURPLE), Chest.wrap(surprise.line() + ".", ChatFormatting.GRAY)), () -> choose(p, "surprise"));
			boolean mix = Ready.current(settings(p)) == null || settings(p).tuned.containsKey("");
			page.put(7, Chest.picture("crafting_table", Chest.text(mix ? "My own mix" : "Build my own", ChatFormatting.WHITE), Chest.wrap(mix ? "The game put together by hand, the way it was left." : "Start with nothing chosen, and put a game together page by page.", ChatFormatting.GRAY)), () -> choose(p, ""));
			page.put(8, Chest.shining(Chest.picture("golden_helmet", Chest.text("Game Night", ChatFormatting.GOLD), lines(Chest.wrap("Party games in a row. Everyone meets on an island in the sky, runs to the game they want next, and wins stars. At the end, someone gets the crown.", ChatFormatting.GRAY), Component.empty(), hint("Click to choose how many games")))), () -> menus.click(p, "night"));
			List<Ready> shown = tab < 0 ? Ready.favorites(settings(p)) : Ready.ALL.stream().filter(r -> r.group() == groups[tab]).toList();
			for (int i = 0; i < Math.min(shown.size(), PLACES.length); i++) {
				Ready ready = shown.get(i);
				page.put(PLACES[i], card(p, ready), (right, shift) -> {
					if (shift) {
						if (may(p)) menus.change(p, s -> Ready.star(s, ready.key()));
						return;
					}
					if (menus.mayChange(p)) menus.replace(p, Ready.pick(settings(p), ready.key()));
					else if (Ready.current(settings(p)) != ready) {
						may(p);
						return;
					}
					game(p);
				});
			}
			page.put(35, Chest.picture("knowledge_book", Chest.text("How this works", ChatFormatting.AQUA), lines(Chest.wrap("Pick a game and press Go! Your friends just join your world, they don't need the mod.", ChatFormatting.GRAY), Component.empty(),
				Chest.wrap("After the game, the world and everyone's items go back to how they were.", ChatFormatting.GRAY), Component.empty(), hint("Click for everything you can type"))), () -> {
				p.closeContainer();
				game.help(p);
			});
			if (shown.isEmpty()) page.put(22, Chest.picture("barrier", Chest.text("Nothing here yet", ChatFormatting.WHITE), Chest.wrap("Shift-click a game under another heading to keep it here.", ChatFormatting.GRAY)), (Chest.Click) null);
			bottom(p, page, false);
		});
	}

	private static ItemStack tabbed(ItemStack picture, boolean open) {
		return open ? Chest.shining(picture) : picture;
	}

	private void choose(ServerPlayer p, String key) {
		if (!may(p)) return;
		menus.replace(p, Ready.pick(settings(p), key));
		game(p);
	}

	/** Says so when someone may only start games. */
	private boolean may(ServerPlayer p) {
		if (menus.mayChange(p)) return true;
		p.sendSystemMessage(Component.literal("You can start games, but not change the settings.").withStyle(ChatFormatting.GRAY));
		return false;
	}

	private ItemStack card(ServerPlayer p, Ready ready) {
		Settings s = settings(p);
		boolean now = Ready.current(s) == ready, star = s.starred.contains(ready.key());
		int here = playing(s);
		List<Component> about = lines(Chest.text(ready.line(), ChatFormatting.WHITE), Component.empty(), Chest.wrap(ready.goal().help, ChatFormatting.GRAY), Component.empty(),
			Chest.text(ready.players(), here < ready.least() ? ChatFormatting.RED : ChatFormatting.DARK_GRAY), hint(now ? "Chosen. Click to see its settings" : "Click to choose it"), Chest.text(star ? "Shift-click: not a favorite any more" : "Shift-click: keep it with your favorites", ChatFormatting.DARK_GRAY));
		return tabbed(Chest.picture(ready.icon(), Component.literal(ready.label() + (star ? " \u2605" : "")).withStyle(now ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), about), now);
	}

	private int playing(Settings s) {
		return (int) game.server.getPlayerList().getPlayers().stream().filter(o -> !s.spectators.contains(o.getStringUUID())).count();
	}

	/** The last two rows, the same on every page: what's chosen, and everything you can do with it. */
	private void bottom(ServerPlayer p, Chest page, boolean onGame) {
		Settings s = settings(p);
		Ready now = Ready.current(s);
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds();
		String live = game.liveLine();
		page.line(4, busy ? "lime" : "light_blue");
		if (!onGame) page.put(45, Chest.picture(now == null ? Icons.value(s.goal) : now.icon(), Component.literal("This game: " + Ready.name(s)).withStyle(ChatFormatting.GREEN), lines(Chest.wrap(s.summary().replace("  -  ", ", "), ChatFormatting.GRAY), Component.empty(), hint("Click for its settings"))), () -> game(p));
		else page.put(45, Chest.picture("arrow", Chest.text("Back to all games", ChatFormatting.WHITE), List.of()), () -> open(p));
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
			boolean few = now != null && here < now.least();
			page.put(at--, Chest.picture("lime_concrete", Component.literal(game.phase() == Phase.ENDED ? "Play again" : "Go!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), lines(Chest.text(Ready.name(s) + " with " + here + (here == 1 ? " player" : " players"), ChatFormatting.WHITE),
				few ? Chest.wrap("It's better with " + now.least() + " or more.", ChatFormatting.YELLOW) : List.of(), menus.asksFirst(p) ? Chest.wrap("The owner has to agree first.", ChatFormatting.GRAY) : List.of())), () -> {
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
		Chest.open(p, Ready.name(settings(p)), page -> {
			Settings s = settings(p);
			Ready now = Ready.current(s);
			List<Component> about = lines(now == null ? List.of() : List.of(Chest.text(now.line(), ChatFormatting.WHITE)), Component.empty(), Chest.wrap(s.goal.help, ChatFormatting.GRAY), Component.empty(), Chest.text(now == null ? "Put together by you" : now.players(), ChatFormatting.DARK_GRAY));
			page.put(4, Chest.shining(Chest.picture(now == null ? Icons.value(s.goal) : now.icon(), Component.literal(Ready.name(s)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), about)), (Chest.Click) null);
			if (menus.mayChange(p) && Ready.changed(s) && now != null) page.put(8, Chest.picture("water_bucket", Chest.text("Back to how it comes", ChatFormatting.WHITE), Chest.wrap("Forgets everything you changed about " + now.label() + ".", ChatFormatting.GRAY)), () -> menus.replace(p, Ready.fresh(settings(p))));
			List<Option> options = now == null ? Ready.find("classic").options(s) : now.options(s);
			for (int i = 0; i < Math.min(options.size(), PLACES.length); i++) {
				Option option = options.get(i);
				page.put(PLACES[i], picture(option, s), (right, shift) -> {
					if (may(p)) press(p, option, right, shift);
				});
			}
			bottom(p, page, true);
		});
	}

	private static ItemStack picture(Option option, Settings s) {
		if (option instanceof Options.Special) {
			boolean twists = option.key.equals("twists");
			String now = twists ? s.twists.isEmpty() ? "None" : String.join(", ", s.twists.stream().map(t -> t.label).toList()) : s.loadouts.stream().filter(l -> l.id.equals(s.loadout)).map(l -> l.name).findFirst().orElse("Your own choice");
			ItemStack icon = Chest.picture(Icons.option(option), Component.literal(twists ? "Twists" : "Loadout").withStyle(ChatFormatting.AQUA), lines(Chest.wrap(now, ChatFormatting.GREEN), Component.empty(), hint(twists ? "Click to choose" : "Click for the next one")));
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
			case Options.Special special when special.key.equals("loadout") -> menus.change(p, c -> {
				List<String> all = Menus.loadoutChoices(c);
				if (!all.isEmpty()) c.loadout = all.get(Math.floorMod(all.indexOf(c.loadout) + (right ? -1 : 1), all.size()));
			});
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
					menus.change(p, c -> choice.set(c, value));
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
