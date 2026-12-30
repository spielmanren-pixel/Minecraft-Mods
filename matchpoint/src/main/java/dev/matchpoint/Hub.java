package dev.matchpoint;

import dev.matchpoint.Options.Option;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
	private static final List<String> STEPS = List.of("1/4  Pick a game", "2/4  Change something", "3/4  Save it with the book", "4/4  Press Go!");
	private static final String[] GROUP_ICONS = {"iron_sword", "red_bed", "cake", "slime_block", "spyglass", "wither_skeleton_skull"};

	Hub(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	void forget(ServerPlayer p) {
		tabs.remove(p.getUUID());
		turned.remove(p.getUUID());
		steps.remove(p.getUUID());
		from.remove(p.getUUID());
	}

	/** Where a list goes back to: the page someone came from. */
	private final Map<UUID, Runnable> from = new HashMap<>();

	void from(ServerPlayer p, Runnable page) {
		from.put(p.getUUID(), page);
	}

	/** Back to the page they came from, or else to the chosen game. */
	void back(ServerPlayer p) {
		from.getOrDefault(p.getUUID(), () -> game(p)).run();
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

	/** Opens it on one of the groups of games. */
	void tab(ServerPlayer p, int group) {
		tabs.put(p.getUUID(), group);
		open(p);
	}

	// The first page

	void open(ServerPlayer p) {
		from.remove(p.getUUID());
		if (menus.mayStart(p)) game.looked();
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
			page.put(0, tabbed(Chest.picture("bookshelf", Chest.text("My presets", ChatFormatting.GOLD), List.of()), tab == -1), () -> tabs.put(id, -1));
			for (int i = 0; i < Mode.GROUPS.size(); i++) {
				int at = i;
				page.put(i + 1, tabbed(Chest.picture(GROUP_ICONS[i], Chest.text(Mode.GROUPS.get(i).label, ChatFormatting.AQUA), List.of()), tab == i), () -> tabs.put(id, at));
			}
			page.put(26, Chest.picture("water_bucket", Chest.text("Start over", ChatFormatting.WHITE), lines(hint("Shift-click to do it"))), (right, shift) -> {
				if (shift && may(p)) menus.replace(p, Mode.fresh(settings(p)));
			});
			if (menus.mayChange(p)) page.put(17, Chest.picture("spyglass", Chest.text("Find...", ChatFormatting.AQUA), List.of()), () -> menus.askFind(p));
			if (tab >= 0 || turned.getOrDefault(id, 0) == 0) bots(p, page, 18);
			if (tab < 0) presets(p, page, presets);
			else {
				List<Mode> shown = Mode.in(Mode.GROUPS.get(tab));
				for (int i = 0; i < Math.min(shown.size(), PLACES.length); i++) {
					Mode mode = shown.get(i);
					page.put(PLACES[i], card(p, mode), () -> choose(p, mode));
				}
				if (Mode.GROUPS.get(tab) == Settings.Goal.Kind.PARTY) more(p, page, shown.size());
			}
			bottom(p, page, false);
		});
	}

	/** Many games in a row. It stands after the party games. */
	private void more(ServerPlayer p, Chest page, int at) {
		page.put(PLACES[at], Chest.picture("cake", Chest.text("Game Night", ChatFormatting.AQUA), Chest.hint("Party games in a row, one winner")), () -> menus.click(p, "night"));
	}

	/** More or fewer bots with one click, right where a game is picked. */
	private void bots(ServerPlayer p, Chest page, int slot) {
		if (!menus.mayChange(p)) return;
		int now = settings(p).bots;
		ItemStack icon = Chest.picture("armor_stand", Chest.text("Bots: " + (now == 0 ? "none" : now), now == 0 ? ChatFormatting.WHITE : ChatFormatting.GREEN), lines(now > 0 ? Chest.text("Right-click for less", ChatFormatting.DARK_GRAY) : List.of()));
		page.put(slot, tabbed(icon, now > 0), (right, shift) -> menus.change(p, s -> s.bots = Math.clamp(s.bots + (right ? -1 : 1) * (shift ? 5 : 1), 0, Bots.MOST)));
	}

	/** Everyone's own, with room for the one that's still to be made. */
	private void presets(ServerPlayer p, Chest page, List<Presets.Preset> presets) {
		int each = PLACES.length - 1, pages = Math.max(1, (presets.size() + each - 1) / each), at = Math.clamp(turned.getOrDefault(p.getUUID(), 0), 0, pages - 1);
		for (int i = 0; i < each && at * each + i < presets.size(); i++) {
			Presets.Preset preset = presets.get(at * each + i);
			Settings now = settings(p);
			boolean chosen = preset.id.equals(now.preset);
			List<Component> about = lines(Chest.hint(preset.name.equals(preset.look().goal.label) ? null : preset.look().goal.label), chosen && game.presets.changed(now) ? Chest.text("Changed", ChatFormatting.YELLOW) : List.of(), Chest.text("Shift-click to change it", ChatFormatting.DARK_GRAY));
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
		if (at > 0) page.put(18, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> turned.put(p.getUUID(), at - 1));
		if (at < pages - 1) page.put(26, Chest.picture("arrow", Chest.text("More", ChatFormatting.WHITE), List.of()), () -> turned.put(p.getUUID(), at + 1));
		if (menus.mayChange(p)) page.put(presets.isEmpty() ? 22 : PLACES[each], saving(p, false), () -> menus.namePreset(p, null));
		String gone = game.mayControl(p) ? game.presets.gone() : "";
		if (!gone.isEmpty()) page.put(36, Chest.picture("lead", Chest.text("Undo delete: " + gone, ChatFormatting.WHITE), List.of()), () -> menus.preset(p, "back", "", "", "", ""));
	}

	private ItemStack saving(ServerPlayer p, boolean shining) {
		ItemStack book = Chest.picture("writable_book", Chest.text("Save this as a preset", ChatFormatting.GREEN), List.of());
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
			page.put(4, Chest.shining(Chest.picture(preset.picture(), Component.literal(preset.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Chest.wrap(preset.look().summary(), ChatFormatting.GRAY))), (Chest.Click) null);
			page.put(19, Chest.picture("lime_dye", Chest.text("Choose it", ChatFormatting.GREEN), List.of()), () -> {
				menus.usePreset(p, id);
				game(p);
			});
			if (mine) {
				page.put(20, Chest.picture("writable_book", Chest.text("Save changes", ChatFormatting.AQUA), List.of()), () -> menus.preset(p, "update", id, "", "", ""));
				page.put(21, Chest.picture("name_tag", Chest.text("Rename", ChatFormatting.AQUA), List.of()), () -> menus.namePreset(p, preset));
				page.put(22, Chest.picture("painting", Chest.text("Change picture", ChatFormatting.AQUA), List.of()), () -> pictures(p, id));
				page.put(23, Chest.picture("arrow", Chest.text("Move left", ChatFormatting.AQUA), List.of(hint("Shift-click for first"))), (right, shift) -> menus.preset(p, shift ? "first" : "earlier", id, "", "", ""));
				page.put(24, Chest.picture("spectral_arrow", Chest.text("Move right", ChatFormatting.AQUA), List.of()), () -> menus.preset(p, "later", id, "", "", ""));
				page.put(25, Chest.picture("lava_bucket", Chest.text(sure ? "Really delete it?" : "Delete", ChatFormatting.RED), sure ? List.of(hint("Click once more")) : List.of()), () -> {
					if (sure) menus.preset(p, "remove", id, "", "", "");
					if (sure) open(p);
					else one(p, id, true);
				});
			} else page.put(22, Chest.picture("paper", Chest.text("By " + preset.byName, ChatFormatting.WHITE), List.of()), (Chest.Click) null);
			page.put(31, Chest.picture("clock", Chest.text("Number " + (game.presets.all().indexOf(preset) + 1) + " of " + game.presets.all().size(), ChatFormatting.WHITE), List.of(Chest.text(preset.played == 1 ? "Played once" : "Played " + preset.played + " times", ChatFormatting.GRAY))), (Chest.Click) null);
			page.line(4, "light_blue");
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> open(p));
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
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> one(p, id, false));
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
		List<Component> about = lines(Chest.hint(mode.line()), here < mode.least() ? Chest.text(mode.players(), ChatFormatting.RED) : List.of());
		return tabbed(Chest.picture(mode.icon(), Component.literal(mode.label()).withStyle(now ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), about), now);
	}

	/** Everyone who'd play this, the bots that would come too. */
	private int playing(Settings s) {
		return (int) game.bots.people().stream().filter(o -> !s.spectators.contains(o.getStringUUID())).count() + game.bots.wanted(s);
	}

	/** The big button, always in the same corner. False when there's nothing to start now. */
	boolean go(ServerPlayer p, Chest page) {
		if (!menus.mayStart(p) || game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds() || game.replaying()) return false;
		Settings s = settings(p);
		Mode now = Mode.of(s.goal);
		boolean few = playing(s) < now.least();
		page.put(53, tabbed(Chest.picture("lime_concrete", Component.literal("Go!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), lines(few ? hint("Better with " + now.least() + " or more") : List.of(), s.returnItems ? List.of() : List.of(Chest.text("Nobody gets their items back", ChatFormatting.RED)), menus.asksFirst(p) ? Chest.hint("The owner has to say yes") : List.of())), step(p) == 4), () -> {
			steps.remove(p.getUUID());
			p.closeContainer();
			menus.click(p, "start");
		});
		return true;
	}

	/** The last two rows, the same on every page: what's chosen, and everything you can do with it. */
	private void bottom(ServerPlayer p, Chest page, boolean onGame) {
		Settings s = settings(p);
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds();
		String live = game.liveLine();
		if (busy) page.live(4, "lime");
		else page.line(4, "light_blue");
		if (!onGame) page.put(45, Chest.picture(icon(s), Component.literal("This game: " + name(s)).withStyle(ChatFormatting.GREEN), List.of()), () -> game(p));
		else page.put(45, Chest.picture("arrow", Chest.text("Back to all games", ChatFormatting.WHITE), List.of()), () -> {
			if (step(p) > 0) steps.put(p.getUUID(), 1);
			open(p);
		});
		int at = 46;
		if (menus.mayChange(p)) page.put(at++, Chest.picture("comparator", Chest.text("Every setting", ChatFormatting.AQUA), List.of()), () -> menus.every.open(p));
		page.put(at++, Chest.picture("golden_helmet", Chest.text("Stats and leaderboards", ChatFormatting.GOLD), List.of()), () -> game.menus.stats.open(p, "you", p.getStringUUID()));
		page.put(at++, Chest.picture("player_head", Chest.text("My options", ChatFormatting.AQUA), List.of()), () -> menus.click(p, "me"));
		if (menus.powers(p)) page.put(at++, Chest.picture("command_block", Chest.text("Owner powers", ChatFormatting.GOLD), List.of()), () -> menus.click(p, "powers"));
		if (menus.previews(p)) page.put(at++, Chest.picture("spectral_arrow", Chest.text("Back to my own", ChatFormatting.GOLD), Chest.hint("This is what your friends see")), () -> menus.click(p, "back"));
		at = go(p, page) ? 52 : 53;
		boolean stop = menus.mayStop(p);
		if (stop) {
			if (game.phase().running() || game.isBetweenRounds()) page.put(at--, control("red_concrete", "Stop", null), () -> act(p, "stop"));
			if (game.phase() == Phase.FIGHT) page.put(at--, control(game.isPaused() ? "lime_dye" : "gray_dye", game.isPaused() ? "Resume" : "Pause", null), () -> game.control(p, "pause"));
			if (game.phase() == Phase.GATHER) page.put(at--, control("iron_sword", "Fight now", null), () -> act(p, "skip"));
			if (game.phase() == Phase.LOBBY && game.canExtend()) page.put(at--, control("lime_dye", "Start now", "The game with the most players"), () -> act(p, "skip"));
			if (game.canExtend()) page.put(at--, control("clock", game.phase() == Phase.LOBBY ? "More time" : "+1 minute", null), () -> game.control(p, "more"));
			if (game.canReset()) page.put(at--, control("tnt", "Reset", "Puts the world back"), () -> act(p, "reset"));
		}
		if (step(p) > 0) page.put(44, Chest.picture("feather", Chest.text("Skip", ChatFormatting.GRAY), List.of()), () -> {
			steps.remove(p.getUUID());
			open(p);
		});
		if (busy || game.replaying()) page.put(40, Chest.picture("lime_stained_glass_pane", Component.literal(game.replaying() ? "A replay is on" : game.isBetweenRounds() ? "Between rounds" : game.isPaused() ? "Paused" : game.phase().label).withStyle(ChatFormatting.GREEN), live.isEmpty() ? List.of() : Chest.wrap(live, ChatFormatting.GRAY)), (Chest.Click) null);
	}

	private static ItemStack control(String icon, String name, String about) {
		return Chest.picture(icon, Component.literal(name).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), Chest.hint(about));
	}

	private void act(ServerPlayer p, String what) {
		p.closeContainer();
		menus.click(p, "control:" + what);
	}

	// One game

	/** What matters most about the chosen game, each with one click to change it. */
	void game(ServerPlayer p) {
		from.remove(p.getUUID());
		Chest.open(p, title(p, name(settings(p))), page -> {
			Settings s = settings(p);
			Mode now = Mode.of(s.goal);
			Presets.Preset preset = game.presets.of(s);
			boolean changed = game.presets.changed(s);
			List<Component> about = lines(preset == null ? List.of() : Chest.text(now.label() + (changed ? ", changed" : ""), changed ? ChatFormatting.YELLOW : ChatFormatting.WHITE), Chest.hint(now.line()));
			page.put(4, Chest.shining(Chest.picture(icon(s), Component.literal(name(s)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), about)), (Chest.Click) null);
			if (menus.mayChange(p)) {
				if (preset != null && changed && game.presets.mine(p, preset, game.mayControl(p))) page.put(6, Chest.picture("lime_dye", Chest.text("Save the changes to " + preset.name, ChatFormatting.GREEN), List.of()), () -> menus.preset(p, "update", preset.id, "", "", ""));
				if (preset != null && changed) page.put(7, Chest.picture("water_bucket", Chest.text("Undo changes", ChatFormatting.WHITE), List.of()), () -> menus.usePreset(p, preset.id));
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

	static ItemStack picture(Option option, Settings s) {
		if (option instanceof Options.Special) {
			boolean twists = option.key.equals("twists");
			String now = twists ? s.twists.isEmpty() ? "None" : s.twists.size() > 3 ? s.twists.size() + " on" : String.join(", ", s.twists.stream().map(t -> t.label).toList()) : s.loadouts.stream().filter(l -> l.id.equals(s.loadout)).map(l -> l.name).findFirst().orElse("Your own choice");
			ItemStack icon = Chest.picture(Icons.option(option), Component.literal(twists ? "Twists: " : "Loadout: ").withStyle(ChatFormatting.AQUA).append(Component.literal(now).withStyle(ChatFormatting.GREEN)), List.of());
			return twists && !s.twists.isEmpty() ? Chest.shining(icon) : icon;
		}
		List<Component> lines = lines(Chest.hint(Hints.of(option, s)), option instanceof Options.Number ? Chest.text("Right-click for less", ChatFormatting.DARK_GRAY) : List.of());
		boolean on = option instanceof Options.Toggle toggle && toggle.on(s);
		String icon = option instanceof Options.Toggle ? on ? "lime_dye" : "gray_dye" : Icons.option(option);
		if (option instanceof Options.Choice<?> choice && choice.get(s) instanceof ArenaMap map) icon = Icons.map(map);
		String value = option instanceof Options.Items items ? Stacks.summary(items.get(s)) : option.value(s);
		return counted(option instanceof Options.Number number ? number.get(s) : 1, Chest.picture(icon, Component.literal(option.label(s) + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(value).withStyle(option instanceof Options.Toggle && !on ? ChatFormatting.GRAY : ChatFormatting.GREEN)), lines));
	}

	/** The number itself, small on the picture, so nobody has to point at it to read it. */
	private static ItemStack counted(int number, ItemStack picture) {
		if (number < 2 || number > 99) return picture;
		// The game only counts things that can't wear out.
		picture.remove(DataComponents.MAX_DAMAGE);
		picture.remove(DataComponents.DAMAGE);
		picture.set(DataComponents.MAX_STACK_SIZE, 99);
		picture.setCount(number);
		return picture;
	}

	static ItemStack number(String icon, String label, Options.Number option, int value) {
		return counted(value, Chest.picture(icon, Component.literal(label + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(option.text(value)).withStyle(ChatFormatting.GREEN)), List.of(Chest.text("Right-click for less", ChatFormatting.DARK_GRAY))));
	}

	/** The next value up or down, five at once with Shift. */
	static int step(List<Integer> stops, int now, boolean right, boolean shift) {
		int at = 0;
		for (int i = 0; i < stops.size(); i++) if (Math.abs(stops.get(i) - now) < Math.abs(stops.get(at) - now)) at = i;
		return stops.get(Math.clamp(at + (right ? -1 : 1) * (shift ? 5 : 1), 0, stops.size() - 1));
	}

	void press(ServerPlayer p, Option option, boolean right, boolean shift) {
		Settings s = settings(p);
		switch (option) {
			case Options.Toggle toggle -> menus.change(p, c -> toggle.set(c, !toggle.on(c)));
			case Options.Number number -> menus.change(p, c -> number.set(c, step(number.stops(c), number.get(c), right, shift)));
			case Options.Choice<?> choice when choice.list -> list(p, choice);
			case Options.Choice<?> choice -> menus.change(p, c -> next(choice, c, right ? -1 : 1));
			case Options.Special special when special.key.equals("twists") -> twists(p);
			case Options.Special special when special.key.equals("loadout") -> LoadoutPage.manage(game, p);
			default -> menus.click(p, "tab:" + Options.page(option));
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
				page.put(i, tabbed(Chest.picture(Icons.value(value), Component.literal(choice.name(value)).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.hint(Hints.value(value)), mix(p, value))), on), (right, shift) -> {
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
					back(p);
				});
			}
			if (choice.values.contains(ArenaMap.VOTE)) {
				List<OwnMaps.Own> mine = game.ownMaps.all();
				for (int i = 0; choice.values.size() + i < 45 && i < mine.size(); i++) {
					OwnMaps.Own map = mine.get(i);
					boolean on = settings(p).place().equals(Place.of(map));
					page.put(choice.values.size() + i, tabbed(Chest.picture("filled_map", Chest.text(map.name, on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.hint("By " + map.byName), settings(p).ownOut.contains(map.name) ? List.of(Chest.text("Won't come up in votes", ChatFormatting.RED)) : List.of())), on), (right, shift) -> {
						if (right) {
							own(p, map, false);
							return;
						}
						menus.map(p, "use", map.name, "", 0);
						next(p, 2);
						back(p);
					});
				}
				if (may(p)) page.put(49, Chest.picture("crafting_table", Chest.text("Save a new map", ChatFormatting.GREEN), List.of()), () -> menus.newMap(p, OwnMaps.USUAL));
			}
			if (choice.values.contains(BedPlan.Theme.RANDOM)) {
				List<OwnMaps.Own> mine = game.ownMaps.withBeds();
				for (int i = 0; i < 18 && i < mine.size(); i++) {
					OwnMaps.Own map = mine.get(i);
					page.put(27 + i, tabbed(Chest.picture("filled_map", Chest.text(map.name, settings(p).bedMap.equals(map.name) ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.hint("By " + map.byName))), settings(p).bedMap.equals(map.name)), () -> {
						menus.map(p, "use", map.name, "", 0);
						next(p, 2);
						back(p);
					});
				}
				if (may(p)) page.put(49, Chest.picture("crafting_table", Chest.text("Save a new map", ChatFormatting.GREEN), List.of()), () -> menus.newMap(p, OwnMaps.USUAL));
				if (may(p) && p.isCreative()) page.put(51, Chest.picture("red_bed", Chest.text("Bed Wars blocks", ChatFormatting.AQUA), List.of()), () -> {
					p.closeContainer();
					menus.map(p, "marks", "", "", 0);
				});
			}
			if (choice.values.contains(ArenaMap.VOTE)) page.put(53, Chest.picture("spyglass", Chest.text("Right-click a map to keep it out of votes", ChatFormatting.WHITE), List.of()), (Chest.Click) null);
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> back(p));
		});
	}

	/** What there is to do with a map somebody built. */
	private void own(ServerPlayer p, OwnMaps.Own map, boolean sure) {
		boolean mine = game.mayControl(p) || map.by.equals(p.getUUID());
		Chest.open(p, map.name, page -> {
			boolean out = settings(p).ownOut.contains(map.name);
			page.put(4, Chest.shining(Chest.picture("filled_map", Chest.text(map.name, ChatFormatting.GOLD), List.of(Chest.text("By " + map.byName, ChatFormatting.GRAY)))), (Chest.Click) null);
			page.put(20, Chest.picture(out ? "gray_dye" : "lime_dye", Chest.text(out ? "Won't come up in votes" : "Can come up in votes", ChatFormatting.AQUA), List.of()), () -> {
				menus.change(p, c -> {
					if (!c.ownOut.remove(map.name)) c.ownOut.add(map.name);
				});
				own(p, map, false);
			});
			if (mine) {
				page.put(22, Chest.picture("name_tag", Chest.text("Rename", ChatFormatting.AQUA), List.of()), () -> menus.renameMap(p, map.name));
				page.put(24, Chest.picture("lava_bucket", Chest.text(sure ? "Really delete it?" : "Delete", ChatFormatting.RED), sure ? List.of(hint("Click once more")) : List.of()), () -> {
					if (sure) menus.map(p, "delete", map.name, "", 0);
					if (sure) back(p);
					else own(p, map, true);
				});
			}
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> back(p));
		});
	}

	/** Says so when a map can't come up in votes and surprises. */
	private List<Component> mix(ServerPlayer p, Object value) {
		return value instanceof ArenaMap map && settings(p).mapsOut.contains(map) ? List.of(Chest.text("Won't come up in votes", ChatFormatting.RED)) : List.of();
	}

	/** Everything that has to do with a word, and a click does what it would do on its own page. */
	void find(ServerPlayer p, String words) {
		record Hit(int place, ItemStack picture, Chest.Click click) {
		}
		from(p, () -> find(p, words));
		Chest.open(p, "Found for: " + words, page -> {
			Settings s = settings(p);
			List<Hit> hits = new ArrayList<>();
			for (Presets.Preset preset : game.presets.all()) hits.add(new Hit(Finder.place(preset.name, "preset " + preset.look().summary(), words), tabbed(Chest.picture(preset.picture(), Chest.text(preset.name, ChatFormatting.GOLD), List.of(Chest.text("Preset", ChatFormatting.DARK_GRAY))), preset.id.equals(s.preset)), (right, shift) -> {
				if (!may(p)) return;
				menus.usePreset(p, preset.id);
				game(p);
			}));
			for (Mode mode : Mode.ALL) hits.add(new Hit(Finder.place(mode.label(), "game " + mode.line(), words), card(p, mode), (right, shift) -> choose(p, mode)));
			for (OwnMaps.Own map : game.ownMaps.all()) hits.add(new Hit(Finder.place(map.name, "map " + map.byName, words), tabbed(Chest.picture("filled_map", Chest.text(map.name, ChatFormatting.AQUA), List.of(Chest.text("Map", ChatFormatting.DARK_GRAY))), s.place().equals(Place.of(map))), (right, shift) -> {
				if (may(p)) menus.map(p, "use", map.name, "", 0);
			}));
			for (ArenaMap map : ArenaMap.BUILT) hits.add(new Hit(Finder.place(map.label, "map " + map.style() + " " + map.description, words), tabbed(Chest.picture(Icons.map(map), Chest.text(map.label, s.map == map ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.text("Map", ChatFormatting.DARK_GRAY), Chest.hint(Hints.value(map)))), s.map == map), (right, shift) -> {
				if (may(p)) menus.change(p, c -> c.map = map);
			}));
			for (Twist twist : Twist.values()) {
				boolean on = s.twists.contains(twist);
				hits.add(new Hit(Finder.place(twist.label, "twist " + twist.group.label + " " + twist.description, words), tabbed(Chest.picture(Icons.twist(twist), Chest.text(twist.label, on ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines(Chest.text("Twist", ChatFormatting.DARK_GRAY), Chest.hint(Hints.value(twist)))), on), (right, shift) -> {
					if (may(p)) menus.change(p, c -> Twist.toggle(c.twists, twist));
				}));
			}
			for (Options.Page tab : Options.SHARED) for (Options.Section section : tab.sections()) for (Option option : section.shown(s)) {
				if (option instanceof Options.Note || option instanceof Options.Special && !option.key.equals("twists") && !option.key.equals("loadout")) continue;
				String name = option.label(s);
				hits.add(new Hit(Finder.place(name, tab.title() + " " + section.title() + " " + Finder.also(option), words), picture(option, s), (right, shift) -> {
					if (may(p)) press(p, option, right, shift);
				}));
			}
			// The order never depends on what's chosen, so nothing moves away from under the mouse.
			List<Hit> found = hits.stream().filter(hit -> hit.place < Finder.NO).sorted(java.util.Comparator.comparingInt(Hit::place)).limit(45).toList();
			for (int i = 0; i < found.size(); i++) page.put(i, found.get(i).picture, found.get(i).click);
			if (found.isEmpty()) page.put(22, Chest.picture("cobweb", Chest.text("Nothing found", ChatFormatting.WHITE), List.of()), (Chest.Click) null);
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> open(p));
			page.put(49, Chest.picture("spyglass", Chest.text("Search again", ChatFormatting.AQUA), List.of()), () -> menus.askFind(p));
		});
	}

	/** The twists, a page for each kind and one for what's on: a click turns one on or off. */
	void twists(ServerPlayer p) {
		Twist.Group[] groups = Twist.Group.values();
		int[] tab = {settings(p).twists.isEmpty() ? 0 : -1};
		Chest.open(p, "Twists", page -> {
			Settings s = settings(p);
			page.put(0, tabbed(Chest.picture("lime_dye", Chest.text("On now: " + s.twists.size(), ChatFormatting.GREEN), List.of()), tab[0] < 0), () -> tab[0] = -1);
			for (int i = 0; i < groups.length; i++) {
				int at = i;
				Twist.Group group = groups[i];
				long on = s.twists.stream().filter(t -> t.group == group).count();
				page.put(i + 1, tabbed(Chest.picture(Icons.twist(java.util.Arrays.stream(Twist.values()).filter(t -> t.group == group).findFirst().orElseThrow()), Component.literal(group.label + (on > 0 ? " (" + on + " on)" : "")).withStyle(ChatFormatting.AQUA), List.of()), tab[0] == i), () -> tab[0] = at);
			}
			page.line(1, "light_blue");
			List<Twist> all = tab[0] < 0 ? List.copyOf(s.twists) : java.util.Arrays.stream(Twist.values()).filter(t -> t.group == groups[tab[0]]).toList();
			for (int i = 0; i < Math.min(all.size(), 27); i++) {
				Twist twist = all.get(i);
				boolean on = s.twists.contains(twist);
				page.put(18 + i, tabbed(Chest.picture(Icons.twist(twist), Component.literal(twist.label).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.AQUA), Chest.hint(Hints.value(twist))), on),
					() -> menus.change(p, c -> Twist.toggle(c.twists, twist)));
			}
			if (all.isEmpty()) page.put(22, Chest.picture("cobweb", Chest.text("None on", ChatFormatting.WHITE), List.of()), (Chest.Click) null);
			page.put(52, Chest.picture("ender_eye", Chest.text("3 random ones", ChatFormatting.AQUA), List.of()), () -> menus.change(p, Menus::randomTwists));
			page.put(53, Chest.picture("water_bucket", Chest.text("All off", ChatFormatting.WHITE), List.of()), () -> menus.change(p, c -> c.twists.clear()));
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> back(p));
		});
	}
}
