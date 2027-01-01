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
 * Every setting for everyone without the mod, in pictures: the same tabs as in the panel, a line for each part of a tab,
 * and one click to change something. Nothing to save, nothing to type.
 */
final class SettingsPage {
	/** The lines there's room for between the tabs and the buttons. */
	private static final int LINES = 4;

	private final Game game;
	private final Menus menus;
	/** Which tab someone had open, and how many lines down they are. */
	private final Map<UUID, Integer> tabs = new HashMap<>(), down = new HashMap<>();

	SettingsPage(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	void forget(ServerPlayer p) {
		tabs.remove(p.getUUID());
		down.remove(p.getUUID());
	}

	void open(ServerPlayer p, int tab) {
		if (tab != tabs.getOrDefault(p.getUUID(), -1)) {
			down.remove(p.getUUID());
			menus.everything.remove(p.getUUID());
		}
		tabs.put(p.getUUID(), tab);
		open(p);
	}

	/** The settings of a game, on the tab they had open last. */
	void settings(ServerPlayer p) {
		if (own(tab(p))) open(p, 0);
		else open(p);
	}

	/** The page that's only the owner's. */
	void owner(ServerPlayer p) {
		open(p, Options.SHARED.size());
	}

	private static boolean own(int tab) {
		return tab >= Options.SHARED.size();
	}

	/** The tab they had open last. */
	void open(ServerPlayer p) {
		if (!menus.mayChange(p)) {
			menus.hub.open(p);
			return;
		}
		int tab = tab(p);
		menus.hub.from(p, () -> open(p, tab));
		Chest.open(p, (own(tab) ? "" : "Settings: ") + menus.pages(p).get(tab).title(), page -> draw(p, page));
	}

	private int tab(ServerPlayer p) {
		return Math.clamp(tabs.getOrDefault(p.getUUID(), 0), 0, menus.pages(p).size() - 1);
	}

	/** One line: what it's about, and up to eight pictures. */
	private record Line(String title, List<Component> about, List<Option> options) {
	}

	/** Everything on this tab, or only what matters most until someone clicks More. */
	private static List<Line> lines(Options.Page tab, Settings s, boolean everything) {
		List<Line> lines = new ArrayList<>();
		List<Option> first = Menus.first(tab, s);
		boolean all = first.size() == Menus.shown(tab, s).size();
		if (!all) add(lines, tab.title(), first, s);
		if (all || everything) for (Options.Section section : tab.sections()) add(lines, section.title(), Menus.options(section, s).stream().filter(o -> all || !first.contains(o)).toList(), s);
		return lines;
	}

	private static void add(List<Line> lines, String title, List<Option> options, Settings s) {
		List<Component> about = new ArrayList<>();
		for (Option option : options) if (option instanceof Options.Note note) about.addAll(Chest.wrap(note.label(s), ChatFormatting.GRAY));
		List<Option> all = options.stream().filter(o -> !(o instanceof Options.Note)).toList();
		for (int i = 0; i < all.size(); i += 8) lines.add(new Line(title, i == 0 ? about : List.of(), all.subList(i, Math.min(all.size(), i + 8))));
	}

	private void draw(ServerPlayer p, Chest page) {
		UUID id = p.getUUID();
		Settings s = menus.settingsOf(p);
		List<Options.Page> pages = menus.pages(p);
		int tab = tab(p);
		// What's only the owner's is a page of its own, and not one of these.
		for (int i = own(tab) ? tab : 0; i < (own(tab) ? tab + 1 : Options.SHARED.size()); i++) {
			int at = i;
			Options.Page one = pages.get(i);
			ItemStack picture = Chest.picture(one.icon(), Chest.text(one.title(), i == tab ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of());
			page.put(own(tab) ? 0 : i, i == tab ? Chest.shining(picture) : picture, () -> open(p, at));
		}
		page.put(8, Chest.picture("spyglass", Chest.text("Find...", ChatFormatting.AQUA), List.of()), () -> menus.askFind(p));
		boolean everything = menus.everything.contains(id);
		List<Line> lines = lines(pages.get(tab), s, everything);
		int most = Math.max(0, lines.size() - LINES), from = Math.clamp(down.getOrDefault(id, 0), 0, most);
		String before = from > 0 ? lines.get(from - 1).title : "";
		for (int i = 0; i < Math.min(LINES, lines.size() - from); i++) {
			Line line = lines.get(from + i);
			boolean more = line.title.equals(before);
			before = line.title;
			int row = 9 + i * 9;
			page.put(row, Chest.picture((more ? "gray" : "light_blue") + "_stained_glass_pane", Chest.text(line.title, ChatFormatting.WHITE), line.about), (Chest.Click) null);
			for (int n = 0; n < line.options.size(); n++) {
				Option option = line.options.get(n);
				page.put(row + 1 + n, option instanceof Options.Special ? special(option, s) : Hub.picture(option, s), (right, shift) -> press(p, option, right, shift));
			}
		}
		page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> menus.hub.open(p));
		page.put(46, Chest.picture("writable_book", Chest.text("Type exact numbers", ChatFormatting.AQUA), List.of()), () -> menus.click(p, "tab:" + tab));
		page.put(47, Chest.picture("water_bucket", Chest.text("Reset this page", ChatFormatting.WHITE), List.of(Chest.text("Shift-click to do it", ChatFormatting.YELLOW))), (right, shift) -> {
			if (shift) menus.resetTab(p, tab);
		});
		if (Menus.first(pages.get(tab), s).size() < Menus.shown(pages.get(tab), s).size()) page.put(52, Chest.picture(everything ? "spectral_arrow" : "chest", Chest.text(everything ? "Less" : "More", ChatFormatting.AQUA), List.of()), () -> {
			if (!menus.everything.remove(id)) menus.everything.add(id);
			down.remove(id);
		});
		if (from > 0) page.put(49, Chest.picture("arrow", Chest.text("Further up", ChatFormatting.WHITE), List.of()), () -> down.put(id, Math.max(0, from - LINES + 1)));
		if (from < most) page.put(50, Chest.shining(Chest.picture("arrow", Chest.text("Further down", ChatFormatting.WHITE), List.of(Chest.text(most - from == 1 ? "1 more line" : most - from + " more lines", ChatFormatting.GRAY)))), () -> down.put(id, Math.min(most, from + LINES - 1)));
		menus.hub.go(p, page);
	}

	private void press(ServerPlayer p, Option option, boolean right, boolean shift) {
		if (!(option instanceof Options.Special)) {
			menus.hub.press(p, option, right, shift);
			return;
		}
		switch (option.key) {
			case "players" -> players(p);
			case "handicaps" -> handicaps(p);
			case "access" -> access(p);
			case "items" -> groups(p);
			case "powers" -> menus.click(p, "powers");
			case "replays" -> menus.click(p, "replay");
			case "summary" -> menus.click(p, "arrange");
			case "seeMenu" -> menus.click(p, "preview");
			default -> menus.hub.press(p, option, right, shift);
		}
	}

	/** The ones that open something of their own. */
	private static ItemStack special(Option option, Settings s) {
		String icon = switch (option.key) {
			case "players" -> "player_head";
			case "handicaps" -> "iron_chestplate";
			case "access" -> "oak_door";
			case "items" -> "barrier";
			case "powers" -> "command_block";
			case "replays" -> "ender_eye";
			case "summary" -> "paper";
			case "seeMenu" -> "spyglass";
			default -> null;
		};
		if (icon == null) return Hub.picture(option, s);
		return Chest.picture(icon, Chest.text(option.label(s) + "...", ChatFormatting.LIGHT_PURPLE), option.key.equals("items") ? List.of(Chest.text(s.items.isEmpty() ? "None yet" : s.items.size() + " items", ChatFormatting.GRAY)) : List.of());
	}

	private void back(ServerPlayer p, Chest page) {
		page.line(4, "light_blue");
		page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> open(p));
	}

	private static ItemStack head(ServerPlayer of, Component name, List<Component> about) {
		return Chest.picture(YouPage.face(of), name, about);
	}

	private List<ServerPlayer> people() {
		return game.bots.people().stream().limit(36).toList();
	}

	// Who plays

	/** Their team, -1 for any and -2 for watching. */
	private static int place(Settings s, String id) {
		int team = s.spectators.contains(id) ? -2 : s.teamPicks.getOrDefault(id, -1);
		return team >= s.teamCount() ? -1 : team;
	}

	private void players(ServerPlayer p) {
		Chest.open(p, "Who's playing", page -> {
			Settings s = menus.settingsOf(p);
			int at = 0, teams = s.teamCount();
			for (ServerPlayer one : people()) {
				String id = one.getStringUUID();
				int now = place(s, id);
				String what = now == -2 ? "Watching" : now >= 0 ? Game.TEAM_NAMES.get(now) : teams > 0 ? "Any team" : "Playing";
				ChatFormatting color = now == -2 ? ChatFormatting.GRAY : now >= 0 ? Game.TEAM_CHAT.get(now) : ChatFormatting.GREEN;
				page.put(at++, head(one, Component.literal(one.getPlainTextName() + ": ").withStyle(ChatFormatting.WHITE).append(Component.literal(what).withStyle(color)), List.of()), (right, shift) -> menus.change(p, c -> {
					// Any, the first team, the second and so on, watching, and round again.
					int next = Math.floorMod(place(c, id) + 2 + (right ? -1 : 1), c.teamCount() + 2) - 2;
					if (next == -2) c.spectators.add(id);
					else c.spectators.remove(id);
					if (next >= 0) c.teamPicks.put(id, next);
					else if (next == -1) c.teamPicks.remove(id);
				}));
			}
			back(p, page);
		});
	}

	private void handicaps(ServerPlayer p) {
		Chest.open(p, "Handicaps", page -> {
			Settings s = menus.settingsOf(p);
			int row = 0;
			for (ServerPlayer one : people()) {
				if (row >= 4) break;
				String id = one.getStringUUID();
				int at = row++ * 9;
				page.put(at, head(one, Chest.text(one.getPlainTextName(), ChatFormatting.WHITE), List.of()), (Chest.Click) null);
				if (s.useHandicaps) page.put(at + 1, Hub.number("red_dye", "Extra hearts", Options.HANDICAP, s.handicaps.getOrDefault(id, 0)), (right, shift) -> menus.change(p, c -> c.handicaps.put(id, Hub.step(Options.HANDICAP.stops(c), c.handicaps.getOrDefault(id, 0), right, shift))));
				if (s.useDamageHandicaps) page.put(at + 2, Hub.number("iron_sword", "Extra damage", Options.DAMAGE_HANDICAP, s.damageHandicaps.getOrDefault(id, 0)), (right, shift) -> menus.change(p, c -> c.damageHandicaps.put(id, Hub.step(Options.DAMAGE_HANDICAP.stops(c), c.damageHandicaps.getOrDefault(id, 0), right, shift))));
			}
			back(p, page);
			page.put(53, Chest.picture("writable_book", Chest.text("Everyone in a form", ChatFormatting.AQUA), List.of()), () -> menus.click(p, "tab:" + Options.page("Players")));
		});
	}

	// What friends may do

	private static final List<String> RIGHTS = List.of("Start games and change settings", "Only start games", "Only change settings", "Nothing");

	private static int rights(boolean change, boolean start) {
		return start ? change ? 0 : 1 : change ? 2 : 3;
	}

	private void access(ServerPlayer p) {
		if (!game.mayControl(p)) return;
		Chest.open(p, "What friends can do", page -> {
			Settings s = menus.settingsOf(p);
			int all = rights(s.allMayChange, s.allMayStart), at = 9;
			page.put(4, Chest.shining(Chest.picture("oak_door", Component.literal("Everyone: ").withStyle(ChatFormatting.AQUA).append(Component.literal(RIGHTS.get(all)).withStyle(ChatFormatting.GREEN)), List.of())), (right, shift) -> menus.change(p, c -> {
				int next = Math.floorMod(rights(c.allMayChange, c.allMayStart) + (right ? -1 : 1), 4);
				c.allMayChange = next == 0 || next == 2;
				c.allMayStart = next < 2;
			}));
			for (ServerPlayer one : people()) {
				if (game.mayControl(one) || at >= 36) continue;
				String id = one.getStringUUID();
				boolean like = !s.mayChange.containsKey(id) && !s.mayStart.containsKey(id);
				page.put(at++, head(one, Component.literal(one.getPlainTextName() + ": ").withStyle(ChatFormatting.WHITE).append(Component.literal(like ? "Same as everyone" : RIGHTS.get(rights(s.mayChange.getOrDefault(id, s.allMayChange), s.mayStart.getOrDefault(id, s.allMayStart)))).withStyle(like ? ChatFormatting.GRAY : ChatFormatting.GREEN)), List.of()), (right, shift) -> menus.change(p, c -> {
					boolean same = !c.mayChange.containsKey(id) && !c.mayStart.containsKey(id);
					int now = same ? -1 : rights(c.mayChange.getOrDefault(id, c.allMayChange), c.mayStart.getOrDefault(id, c.allMayStart)), next = Math.floorMod(now + 1 + (right ? -1 : 1), 5) - 1;
					if (next < 0) {
						c.mayChange.remove(id);
						c.mayStart.remove(id);
						return;
					}
					c.mayChange.put(id, next == 0 || next == 2);
					c.mayStart.put(id, next < 2);
				}));
			}
			back(p, page);
		});
	}

	// Banned items

	private void groups(ServerPlayer p) {
		Chest.open(p, menus.settingsOf(p).listMode == Settings.ListMode.BAN ? "Banned items" : "Allowed items", page -> {
			Settings s = menus.settingsOf(p);
			boolean ban = s.listMode == Settings.ListMode.BAN;
			for (int i = 0; i < Math.min(36, ItemGroups.ALL.size()); i++) {
				ItemGroups.Group group = ItemGroups.ALL.get(i);
				List<String> ids = ItemGroups.items(group).stream().map(ItemGroups::id).toList();
				boolean on = s.items.containsAll(ids);
				ItemStack picture = Chest.picture(group.icon(), Component.literal(group.name() + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(ban ? on ? "Banned" : "Fine" : on ? "Allowed" : "Not allowed").withStyle(on == ban ? ChatFormatting.RED : ChatFormatting.GREEN)), List.of());
				page.put(i, on ? Chest.shining(picture) : picture, () -> menus.change(p, c -> {
					if (on) ItemGroups.unmark(group, c.items);
					else c.items.addAll(ids);
				}));
			}
			back(p, page);
		});
	}
}
