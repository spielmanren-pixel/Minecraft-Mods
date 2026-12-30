package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Lifetime stats and the two leaderboards for everyone without the mod. The panel has the same three pages. */
final class StatsPage {
	private static final class View {
		/** "you" for one player, "" for everyone here, "world" for everyone. */
		String tab = "you";
		String who = "";
		Stats.Sort sort = Stats.Sort.LEVEL;
		/** Only one kind of game, or null for all of them. */
		Settings.Goal goal;
	}

	private final Game game;
	private final Menus menus;
	private final Map<UUID, View> views = new HashMap<>();

	StatsPage(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	void open(ServerPlayer p, String tab, String who) {
		View view = views.computeIfAbsent(p.getUUID(), id -> new View());
		view.tab = tab;
		view.who = who.isEmpty() ? p.getStringUUID() : who;
		Chest.open(p, "Stats and leaderboards", page -> draw(p, view, page));
	}

	private void draw(ServerPlayer p, View view, Chest page) {
		boolean own = view.tab.equals("you") && view.who.equals(p.getStringUUID());
		page.put(0, tab(head(p.getStringUUID()), "My stats", "Your level, badges and everything you ever did.", own), () -> {
			view.tab = "you";
			view.who = p.getStringUUID();
		});
		page.put(1, tab(new ItemStack(Items.GOLDEN_HELMET), "Leaderboard", "Everyone who ever played here, in any world.", view.tab.isEmpty()), () -> view.tab = "");
		page.put(2, tab(new ItemStack(Items.ENDER_EYE), "Worldwide", "Everyone who plays Matchpoint anywhere.", view.tab.equals("world")), () -> view.tab = "world");
		page.put(8, Chest.picture("arrow", Chest.text(menus.mayOpen(p) || game.mayControl(p) ? "Back to the menu" : "Back to your page", ChatFormatting.WHITE), List.of()), () -> menus.click(p, menus.mayOpen(p) || game.mayControl(p) ? "main" : "me"));
		if (view.tab.equals("you")) player(p, view, page);
		else board(p, view, page);
	}

	private static ItemStack tab(ItemStack icon, String name, String about, boolean here) {
		ItemStack made = Chest.picture(icon, Chest.text(name, here ? ChatFormatting.GREEN : ChatFormatting.WHITE), Chest.wrap(about, ChatFormatting.GRAY));
		return here ? Chest.shining(made) : made;
	}

	private ItemStack head(String id) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		try {
			ServerPlayer here = game.server.getPlayerList().getPlayer(UUID.fromString(id));
			if (here != null) head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(here.getGameProfile()));
		} catch (IllegalArgumentException ignored) {
			// From another leaderboard, so it may be anything. A plain head will do.
		}
		return head;
	}

	private static Component line(String what, Object value) {
		return Component.literal(what + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(value)).withStyle(ChatFormatting.WHITE));
	}

	/** Ten little boxes, as many filled as it's done. */
	static Component progress(double done) {
		int full = (int) Math.floor(Math.clamp(done, 0, 1) * 10);
		return Component.literal("\u25A0".repeat(full)).withStyle(ChatFormatting.AQUA).append(Component.literal("\u25A0".repeat(10 - full)).withStyle(ChatFormatting.DARK_GRAY));
	}

	/** Won or not, for the last ten rounds. */
	static MutableComponent form(String form) {
		MutableComponent all = Component.empty();
		for (char c : form.toCharArray()) all.append(Component.literal("\u25A0 ").withStyle(c == 'W' ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
		return all;
	}

	private static String goalName(String key) {
		for (Settings.Goal goal : Settings.Goal.values()) if (goal.name().equals(key)) return goal.label;
		return key;
	}

	private static String mapName(String key) {
		for (ArenaMap map : ArenaMap.values()) if (map.name().equals(key)) return map.label;
		return key;
	}

	private void player(ServerPlayer p, View view, Chest page) {
		Stats.Line l = game.stats.of(view.who);
		if (l == null || l.rounds == 0) {
			page.put(22, Chest.picture("writable_book", Chest.text(view.who.equals(p.getStringUUID()) ? "Nothing yet" : "Nothing to show", ChatFormatting.WHITE), Chest.wrap("Finish a round, and everything you do is kept here for good.", ChatFormatting.GRAY)), (Chest.Click) null);
			return;
		}
		int level = l.level();
		List<Component> about = new ArrayList<>(List.of(Component.literal("Level " + level + "  ").withStyle(ChatFormatting.AQUA).append(progress(l.toNext())), Chest.text(Stats.needed(level + 1) - l.xp + " more points for level " + (level + 1), ChatFormatting.GRAY), Component.empty(),
			line("Here", "number " + game.stats.place(l.id, Stats.Sort.LEVEL)), line("Last rounds", "").copy().append(form(l.form))));
		page.put(4, Chest.picture(head(l.id), Component.literal(l.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal("  " + l.title()).withStyle(st -> st.withBold(false).withColor(ChatFormatting.YELLOW))), about), (Chest.Click) null);
		number(page, 10, "gold_ingot", l.wins + (l.wins == 1 ? " win" : " wins"), line("Rounds", l.rounds), line("Win rate", Math.round(l.rate() * 100) + "%"), line("Matches won", l.matches), line("Game nights won", l.nights), line("Best row", l.bestRow + " in a row"));
		number(page, 11, "iron_sword", l.kills + (l.kills == 1 ? " kill" : " kills"), line("Went down", l.deaths), line("For each time you went down", Stats.oneDecimal(l.ratio())), line("Helped with", l.assists), line("Double kills", l.doubles), line("Triple kills", l.triples));
		number(page, 12, "blaze_powder", "Best streak: " + l.streak, line("First kills of a round", l.firsts), line("Won with a heart left", l.close), line("Rounds without going down", l.perfect));
		number(page, 13, "red_dye", "Damage", line("Dealt", Math.round(l.damage) + " hearts"), line("Taken", Math.round(l.taken) + " hearts"));
		number(page, 14, "bow", "Furthest kill: " + l.shot + " blocks", weapons(l));
		number(page, 15, "red_bed", "Bed Wars", line("Beds broken", l.beds), line("Final kills", l.finals));
		number(page, 16, "clock", Stats.time(l.seconds), line("First game", day(l.first)), line("Last game", day(l.seen)));
		int at = 18;
		for (Stats.Badge badge : Stats.BADGES) {
			int tier = badge.tier(l), next = badge.next(l), now = badge.now(l);
			ItemStack icon = Chest.picture(tier == 0 ? "gray_dye" : badge.icon(), Component.literal(badge.name()).withStyle(tier == 3 ? ChatFormatting.GOLD : tier == 2 ? ChatFormatting.WHITE : tier == 1 ? ChatFormatting.RED : ChatFormatting.DARK_GRAY)
				.append(Component.literal(tier == 0 ? "" : "  " + Stats.tierName(tier)).withStyle(ChatFormatting.GRAY)), tier == 3 ? Chest.wrap(badge.text(badge.gold()) + ". All done!", ChatFormatting.GRAY)
				: List.of(Chest.text(badge.text(next), ChatFormatting.GRAY), progress(now / (double) next), Chest.text(now + " of " + next + " for " + Stats.tierName(tier + 1), ChatFormatting.DARK_GRAY)));
			page.put(at++, tier == 3 ? Chest.shining(icon) : icon, (Chest.Click) null);
		}
		number(page, 46, "compass", "By game", best(l.goals, true).toArray(Component[]::new));
		number(page, 47, "filled_map", "By map", best(l.maps, false).toArray(Component[]::new));
		number(page, 48, "skeleton_skull", "Rivals", rivals(l).toArray(Component[]::new));
		page.line(5, "gray");
	}

	private static void number(Chest page, int slot, String icon, String name, Component... lines) {
		page.put(slot, Chest.picture(icon, Chest.text(name, ChatFormatting.AQUA), List.of(lines)), (Chest.Click) null);
	}

	private static String day(long at) {
		return at == 0 ? "a while ago" : java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.ROOT).format(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()));
	}

	private static Component weapons(Stats.Line l) {
		return l.weapons.entrySet().stream().filter(e -> !e.getKey().isEmpty()).max(Map.Entry.comparingByValue()).map(e -> line("Used most", new ItemStack(Play.item(e.getKey())).getHoverName().getString())).orElse(Component.empty());
	}

	private static List<Component> best(Map<String, Stats.Goal> of, boolean goals) {
		if (of.isEmpty()) return List.of(Chest.text("Nothing yet", ChatFormatting.GRAY));
		return of.entrySet().stream().sorted(Comparator.comparingInt(e -> -e.getValue().rounds)).limit(12).map(e -> line(goals ? goalName(e.getKey()) : mapName(e.getKey()), e.getValue().wins + " of " + e.getValue().rounds + " won")).toList();
	}

	private List<Component> rivals(Stats.Line l) {
		List<Component> all = new ArrayList<>();
		for (Stats.Line o : game.stats.board(Stats.Sort.LEVEL)) {
			int got = l.took.getOrDefault(o.id, 0), lost = o.took.getOrDefault(l.id, 0);
			if (o != l && got + lost > 0) all.add(line(o.name, got + " to " + lost));
		}
		return all.isEmpty() ? List.of(Chest.text("Nobody yet", ChatFormatting.GRAY)) : all.subList(0, Math.min(12, all.size()));
	}

	// Leaderboards

	private void board(ServerPlayer p, View view, Chest page) {
		boolean world = view.tab.equals("world");
		if (world && game.online.canReturn()) {
			page.put(22, Chest.picture("ender_eye", Chest.text("Turned off here", ChatFormatting.WHITE), Chest.wrap(game.mayControl(p) ? "Type /mp leaderboard on to turn it back on." : "Whoever hosts turned the worldwide leaderboard off.", ChatFormatting.GRAY)), (Chest.Click) null);
			return;
		}
		if (world && game.online.address().isEmpty()) {
			page.put(22, Chest.picture("ender_eye", Chest.text("Not set up yet", ChatFormatting.WHITE), Chest.wrap("Once there's a worldwide leaderboard, everyone who plays Matchpoint anywhere is on it.", ChatFormatting.GRAY)), (Chest.Click) null);
			return;
		}
		if (view.goal == null) page.put(4, Chest.picture("hopper", Component.literal("Best by: " + view.sort.label).withStyle(ChatFormatting.AQUA), List.of(Chest.text("Click for the next one", ChatFormatting.YELLOW), Chest.text("Right-click to go back", ChatFormatting.YELLOW))), (right, shift) -> {
			Stats.Sort[] all = Stats.Sort.values();
			view.sort = all[Math.floorMod(view.sort.ordinal() + (right ? -1 : 1), all.length)];
		});
		List<Settings.Goal> goals = new ArrayList<>(List.of(Settings.Goal.values()));
		goals.remove(Settings.Goal.RANDOM);
		goals.addFirst(null);
		page.put(5, Chest.picture(view.goal == null ? "compass" : Icons.value(view.goal), Component.literal("Games: " + (view.goal == null ? "all of them" : view.goal.label)).withStyle(ChatFormatting.AQUA), List.of(Chest.text("Click for the next one", ChatFormatting.YELLOW), Chest.text("Right-click to go back", ChatFormatting.YELLOW), Chest.text("Shift-click for all of them", ChatFormatting.YELLOW))), (right, shift) ->
			view.goal = shift ? null : goals.get(Math.floorMod(goals.indexOf(view.goal) + (right ? -1 : 1), goals.size())));
		List<Stats.Line> lines;
		if (world) {
			Online.Board board = game.online.board(p, view.goal == null ? view.sort.key : "wins", view.goal == null ? "" : view.goal.name());
			lines = board.players;
			boolean hidden = game.online.hides(p.getStringUUID());
			page.put(7, Chest.picture(hidden ? "gray_dye" : "lime_dye", Chest.text(hidden ? "You're not on it" : "You're on it", hidden ? ChatFormatting.GRAY : ChatFormatting.GREEN), Chest.wrap(hidden ? "Click to be on the worldwide leaderboard again." : "Your name and scores are on the worldwide leaderboard. Click to take yourself off.", ChatFormatting.GRAY)), () -> game.online.hide(p, !hidden));
			if (board.problem != null) page.put(6, Chest.picture("barrier", Chest.text("Not up to date", ChatFormatting.YELLOW), Chest.wrap(board.problem, ChatFormatting.GRAY)), (Chest.Click) null);
			if (lines.isEmpty() && board.problem == null) page.put(22, Chest.picture("clock", Chest.text(board.at == 0 ? "Getting it..." : "Nobody yet", ChatFormatting.GRAY), List.of()), (Chest.Click) null);
		} else lines = view.goal == null ? game.stats.board(view.sort) : ofGoal(game.stats.board(Stats.Sort.LEVEL), view.goal.name());
		if (!world && lines.isEmpty()) page.put(22, Chest.picture("writable_book", Chest.text("Nobody yet", ChatFormatting.WHITE), Chest.wrap("Finish a round, and everyone who played is on here for good.", ChatFormatting.GRAY)), (Chest.Click) null);
		for (int i = 0; i < Math.min(45, lines.size()); i++) {
			Stats.Line l = lines.get(i);
			ChatFormatting color = i == 0 ? ChatFormatting.GOLD : i == 1 ? ChatFormatting.WHITE : i == 2 ? ChatFormatting.RED : l.id.equals(p.getStringUUID()) ? ChatFormatting.GREEN : ChatFormatting.GRAY;
			boolean known = game.stats.of(l.id) != null;
			List<Component> about = new ArrayList<>();
			if (view.goal == null) about.addAll(List.of(line(view.sort.label, view.sort.text(l)), line("Wins", l.wins + " of " + l.rounds), line("Kills", l.kills)));
			else {
				Stats.Goal g = world ? null : l.goals.get(view.goal.name());
				about.add(line("Wins", world ? l.wins + " of " + l.rounds : g.wins + " of " + g.rounds));
				about.add(line("Kills", world ? l.kills : g.kills));
			}
			if (known) about.add(Chest.text("Click to see more", ChatFormatting.YELLOW));
			ItemStack picture = Chest.picture(head(l.id), Component.literal((i + 1) + ".  " + l.name).withStyle(color), about);
			page.put(9 + i, l.id.equals(p.getStringUUID()) ? Chest.shining(picture) : picture, !known ? null : () -> {
				view.tab = "you";
				view.who = l.id;
			});
		}
	}

	/** Everyone who played one kind of game, most wins first. */
	static List<Stats.Line> ofGoal(List<Stats.Line> all, String goal) {
		return all.stream().filter(l -> l.goals.containsKey(goal) && l.goals.get(goal).rounds > 0).sorted(Comparator.comparingInt((Stats.Line l) -> -l.goals.get(goal).wins).thenComparingInt(l -> -l.goals.get(goal).kills).thenComparing(l -> l.name)).toList();
	}

	void forget(ServerPlayer p) {
		views.remove(p.getUUID());
	}
}
