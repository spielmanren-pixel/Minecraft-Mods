package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Icons;
import dev.matchpoint.Settings;
import dev.matchpoint.Stats;
import dev.matchpoint.StatsInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The page with lifetime stats: one player's, everyone's who ever played here, and everyone's in the world. */
final class StatsTab {
	static final String YOU = "you", HERE = "", WORLD = "world";
	private static final int GAP = 5;

	/** What the server sent last, or null before it did. */
	static StatsInfo info;
	private static String received = "";
	static String tab = YOU;
	/** Whose stats are open. Empty for your own. */
	static String who = "";
	private static Stats.Sort sort = Stats.Sort.LEVEL;
	/** Only one kind of game, or empty for all of them. */
	private static String goal = "";

	private StatsTab() {
	}

	/** Takes in what the server sent. True when it's anything new. */
	static boolean receive(String json) {
		if (json.equals(received)) return false;
		received = json;
		info = Settings.GSON.fromJson(json, StatsInfo.class);
		return true;
	}

	static void forget() {
		info = null;
		received = "";
		who = "";
		tab = YOU;
		goal = "";
	}

	/** Asks for what this page shows now. */
	static void ask() {
		MatchpointClient.send("stats", tab.equals(WORLD) ? "world:" + (goal.isEmpty() ? sort.key : "wins") + ":" + goal : "here");
	}

	private static Stats.Line line(String id) {
		for (Stats.Line l : info.players) if (l.id.equals(id)) return l;
		if (info.world != null) for (Stats.Line l : info.world.players) if (l.id.equals(id)) return l;
		return null;
	}

	/** How it reads at the top of the page. */
	static String title() {
		if (tab.equals(HERE)) return "Leaderboard";
		if (tab.equals(WORLD)) return "Worldwide leaderboard";
		Stats.Line l = info == null || who.isEmpty() ? null : line(who);
		return l == null ? "Your stats" : l.name;
	}

	static String about() {
		return tab.equals(HERE) ? "Everyone who played here" : tab.equals(WORLD) ? "Everyone who plays Matchpoint" : "Your stats from every world";
	}

	// The page

	static void fill(Consumer<LayoutElement> wide, Consumer<Piece> add, int full, int columns, int column, MatchpointScreen screen) {
		LinearLayout tabs = LinearLayout.horizontal().spacing(GAP);
		int third = (full - GAP * 2) / 3;
		for (String to : List.of(YOU, HERE, WORLD)) {
			Flat button = Flat.builder(Component.literal(to.equals(YOU) ? "My stats" : to.equals(HERE) ? "Leaderboard" : "Worldwide"), b -> {
				tab = to;
				who = "";
				if (to.equals(WORLD) && sort == Stats.Sort.WEEK) sort = Stats.Sort.LEVEL;
				screen.again();
			}).width(third).height(22).icon(to.equals(YOU) ? Glyph.USER : to.equals(HERE) ? Glyph.TROPHY : Glyph.GLOBE).build();
			button.chosen = tab.equals(to) && (!to.equals(YOU) || who.isEmpty() || info != null && who.equals(info.me));
			tabs.addChild(button);
		}
		wide.accept(tabs);
		if (info == null) {
			wide.accept(new Words(full, "Loading..."));
			return;
		}
		if (tab.equals(YOU)) player(wide, add, full, columns, screen);
		else board(wide, add, full, column, screen);
	}

	private static void player(Consumer<LayoutElement> wide, Consumer<Piece> add, int full, int columns, MatchpointScreen screen) {
		Stats.Line l = line(who.isEmpty() ? info.me : who);
		boolean mine = who.isEmpty() || who.equals(info.me);
		if (l == null || l.rounds == 0) {
			wide.accept(new Words(full, "No stats yet. Play a round first."));
			if (mine) challenges(wide, l, full);
			return;
		}
		int place = place(l.id);
		wide.accept(new Person(full, l, place));
		if (mine) challenges(wide, l, full);
		Stats.Line me = mine ? null : line(info.me);
		if (me != null && me.rounds > 0) wide.accept(new Against(full, me, l));
		add.accept(new Fact("gold_ingot", number(l.wins), l.wins == 1 ? "win" : "wins", "Most in a row: " + l.bestRow, columnOf(full, columns)));
		add.accept(new Fact("compass", Math.round(l.rate() * 100) + "%", "win rate", number(l.wins) + " of " + number(l.rounds) + " rounds", columnOf(full, columns)));
		add.accept(new Fact("iron_sword", number(l.kills), l.kills == 1 ? "kill" : "kills", "Assists: " + number(l.assists), columnOf(full, columns)));
		add.accept(new Fact("skeleton_skull", oneDecimal(l.ratio()), "kills per death", "Died " + number(l.deaths) + (l.deaths == 1 ? " time" : " times"), columnOf(full, columns)));
		add.accept(new Fact("blaze_powder", number(l.streak), "best streak", "Kills without dying", columnOf(full, columns)));
		add.accept(new Fact("red_dye", number(Math.round(l.damage)), "hearts of damage", "Taken: " + number(Math.round(l.taken)), columnOf(full, columns)));
		add.accept(new Fact("bow", l.shot == 0 ? "None yet" : l.shot + " blocks", "furthest kill", weapon(l), columnOf(full, columns)));
		add.accept(new Fact("red_bed", number(l.beds), l.beds == 1 ? "bed broken" : "beds broken", "Final kills: " + number(l.finals), columnOf(full, columns)));
		add.accept(new Fact("clock", Stats.time(l.seconds), "played", null, columnOf(full, columns)));
		// Someone from another leaderboard: that's all there is to know about them.
		if (l.goals.isEmpty() && l.weapons.isEmpty() && info.players.stream().noneMatch(o -> o.id.equals(l.id))) return;
		int gold = 0, any = 0;
		for (Stats.Badge badge : Stats.BADGES) {
			if (badge.tier(l) == 3) gold++;
			if (badge.tier(l) > 0) any++;
		}
		wide.accept(new Still.Heading(full, "Badges: " + any + " of " + Stats.BADGES.size() + (gold > 0 ? ", " + gold + " gold" : "")));
		for (Stats.Badge badge : Stats.BADGES) add.accept(new Medal(badge, l, columnOf(full, columns)));
		if (!l.goals.isEmpty()) {
			wide.accept(new Still.Heading(full, "Games"));
			top(l.goals).forEach(e -> add.accept(new Share(goalIcon(e.getKey()), goalName(e.getKey()), e.getValue(), columnOf(full, columns))));
		}
		if (!l.maps.isEmpty()) {
			wide.accept(new Still.Heading(full, "Maps"));
			top(l.maps).forEach(e -> add.accept(new Share(mapIcon(e.getKey()), mapName(e.getKey()), e.getValue(), columnOf(full, columns))));
		}
		List<Stats.Line> rivals = info.players.stream().filter(o -> o != l && l.took.getOrDefault(o.id, 0) + o.took.getOrDefault(l.id, 0) > 0)
			.sorted(Comparator.comparingInt(o -> -(l.took.getOrDefault(o.id, 0) + o.took.getOrDefault(l.id, 0)))).limit(12).toList();
		if (!rivals.isEmpty()) wide.accept(new Still.Heading(full, "Rivals"));
		for (Stats.Line o : rivals) add.accept(new Rival(o, l.took.getOrDefault(o.id, 0), o.took.getOrDefault(l.id, 0), columnOf(full, columns), () -> show(o.id, screen)));
	}

	/** Today's three, the same for everyone. */
	private static void challenges(Consumer<LayoutElement> wide, Stats.Line l, int full) {
		if (info.today.isEmpty()) return;
		int left = info.minutes;
		wide.accept(new Still.Heading(full, "Today's challenges   " + (left >= 60 ? left / 60 + "h" : left + " min") + " left"));
		LinearLayout line = LinearLayout.horizontal().spacing(GAP);
		int[] now = l != null && l.day == info.day && l.daily != null && l.daily.length == 3 ? l.daily : new int[3];
		for (int i = 0; i < Math.min(3, info.today.size()); i++) line.addChild(new Challenge(info.today.get(i), now[i], i < 2 ? third(full) : full - (third(full) + GAP) * 2));
		wide.accept(line);
		wide.accept(new Still.Gap(full, 2));
	}

	/** One small thing to go for today, with a bar that fills up. */
	private static final class Challenge extends Piece {
		private final dev.matchpoint.Daily.Shown what;
		private final int now;

		Challenge(dev.matchpoint.Daily.Shown what, int now, int width) {
			super(width, 50, Component.literal(what.text + ", " + now + " of " + what.amount));
			this.what = what;
			this.now = now;
			tip("+" + dev.matchpoint.Daily.EACH + " points");
		}

		@Override
		boolean takes(int button) {
			return false;
		}

		@Override
		void press(int button) {
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean done = now >= what.amount;
			Draw.round(g, getX(), getY(), width, height, 7, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.GOOD, done ? 0.16f : 0));
			Draw.round(g, getX() + 6, getY() + 7, 22, 22, 6, Look.mix(Look.DEEP, done ? Look.GOOD : Look.GOLD, 0.16f));
			Look.item(g, Look.picture(what.icon), getX() + 9, getY() + 10, 1);
			var lines = Type.STRONG.lines(what.text, width - 40);
			for (int i = 0; i < Math.min(2, lines.size()); i++) Type.STRONG.at(g, lines.get(i), getX() + 34, getY() + (lines.size() == 1 ? 21 : 15.5f) + i * 11, Look.TEXT);
			String count = done ? "Done" : now + "/" + what.amount;
			float wide = Type.SMALL.width(count);
			bar(g, getX() + 8, getY() + 38, width - 24 - wide, now / (double) what.amount, done ? Look.GOOD : Look.GOLD);
			Type.SMALL.right(g, count, getRight() - 8, getY() + 40, wide + 2, done ? Look.GOOD : Look.QUIET);
		}
	}

	private static int third(int full) {
		return (full - GAP * 2) / 3;
	}

	private static int columnOf(int full, int columns) {
		return (full - GAP * (columns - 1)) / columns;
	}

	private static List<Map.Entry<String, Stats.Goal>> top(Map<String, Stats.Goal> of) {
		return of.entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<String, Stats.Goal> e) -> -e.getValue().rounds).thenComparing(Map.Entry::getKey)).limit(12).toList();
	}

	private static int place(String id) {
		List<Stats.Line> all = Stats.sorted(info.players, Stats.Sort.LEVEL);
		for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(id)) return i + 1;
		return 0;
	}

	private static String weapon(Stats.Line l) {
		List<Map.Entry<String, Integer>> all = l.weapons.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(5).toList();
		StringBuilder text = new StringBuilder(all.isEmpty() ? "" : "Killed with:");
		for (var e : all) text.append("\n").append(e.getKey().isEmpty() ? "Bare hands" : Look.picture(e.getKey()).getHoverName().getString()).append(": ").append(e.getValue());
		return text.toString();
	}

	private static void show(String id, MatchpointScreen screen) {
		who = id;
		tab = YOU;
		screen.again();
	}

	// Leaderboards

	private static void board(Consumer<LayoutElement> wide, Consumer<Piece> add, int full, int column, MatchpointScreen screen) {
		boolean world = tab.equals(WORLD);
		if (world && info.canReturn) {
			wide.accept(new Words(full, "The worldwide leaderboard is off." + (MatchpointClient.state.allowed ? " Type /mp leaderboard on to turn it back on." : "")));
			return;
		}
		if (world && !info.online) {
			wide.accept(new Words(full, "There's no worldwide leaderboard yet."));
			if (MatchpointClient.state.allowed) wide.accept(new Words(full, "To set one up for free, follow the steps in the leaderboard folder on the mod's page."));
			return;
		}
		List<String> goals = new ArrayList<>(List.of(""));
		for (Settings.Goal g : Settings.Goal.values()) if (g != Settings.Goal.RANDOM) goals.add(g.name());
		int half = (full - GAP) / 2;
		LinearLayout choose = LinearLayout.horizontal().spacing(GAP);
		Cell.Pick games = new Cell.Pick("Games", goal.isEmpty() ? "compass" : goalIcon(goal), half, goal.isEmpty() ? "All of them" : goalName(goal), !goal.isEmpty(),
			() -> Minecraft.getInstance().gui.setScreen(new ChoiceScreen<>(screen, "Which games?", goals, goal, g -> g.isEmpty() ? "All of them" : goalName(g), g -> g.isEmpty() ? "All games" : Settings.Goal.valueOf(g).help, g -> {
				goal = g;
				ask();
			})), () -> {
				goal = "";
				screen.again();
			});
		Cell.Pick best = new Cell.Pick("Best by", "hopper", half, goal.isEmpty() ? sort.label : "Wins", goal.isEmpty() && sort != Stats.Sort.LEVEL,
			() -> Minecraft.getInstance().gui.setScreen(new ChoiceScreen<>(screen, "Sort by", Stats.Sort.all(tab.equals(WORLD)), sort, s -> s.label, s -> s == Stats.Sort.RATE || s == Stats.Sort.RATIO ? "Only players with 5 or more rounds" : "", s -> {
				sort = s;
				ask();
			})), () -> {
				sort = Stats.Sort.LEVEL;
				screen.again();
			});
		best.active = goal.isEmpty();
		choose.addChild(games);
		choose.addChild(best);
		wide.accept(choose);
		List<Stats.Line> lines = world ? info.world == null ? List.of() : info.world.players : goal.isEmpty() ? Stats.sorted(info.players, sort)
			: info.players.stream().filter(l -> l.goals.containsKey(goal)).sorted(Comparator.comparingInt((Stats.Line l) -> -l.goals.get(goal).wins).thenComparingInt(l -> -l.goals.get(goal).kills)).toList();
		if (world && info.world != null && info.world.problem != null) wide.accept(new Words(full, info.world.problem));
		if (lines.isEmpty()) wide.accept(new Words(full, world && (info.world == null || info.world.problem == null) ? "Loading..." : world ? "" : goal.isEmpty() ? "Nobody has played a round yet." : "Nobody has played this yet."));
		else {
			// The best in the middle, with the next two beside them.
			LinearLayout podium = LinearLayout.horizontal().spacing(GAP);
			for (int i : new int[] {1, 0, 2}) {
				if (i >= lines.size()) podium.addChild(new Words(third(full), ""));
				else {
					Stats.Line l = lines.get(i);
					podium.addChild(new Step(third(full), i + 1, l, value(l), () -> show(l.id, screen)));
				}
			}
			wide.accept(podium);
			for (int i = 3; i < lines.size(); i++) {
				Stats.Line l = lines.get(i);
				wide.accept(new Row(full, i + 1, l, value(l), l.id.equals(info.me), () -> show(l.id, screen)));
			}
			if (world && info.world.total > lines.size()) wide.accept(new Words(full, "And " + number(info.world.total - lines.size()) + " more players."));
		}
		if (!world) return;
		wide.accept(new Still.Heading(full, "Settings"));
		add.accept(new Cell.Switch("Show me on it", "name_tag", column, !info.hidden, true, on -> MatchpointClient.send("stats", on ? "show" : "hide")).tip("Everyone can see your name and scores"));
		if (MatchpointClient.state.allowed) add.accept(new Cell.Switch("Games here count", "ender_eye", column, info.shares, true, on -> MatchpointClient.send("stats", on ? "share" : "alone")).tip("On the worldwide leaderboard"));
		if (info.waiting > 0) wide.accept(new Words(full, info.waiting + (info.waiting == 1 ? " round is" : " rounds are") + " still being sent."));
	}

	private static String value(Stats.Line l) {
		if (goal.isEmpty()) return sort.text(l);
		Stats.Goal g = tab.equals(WORLD) ? null : l.goals.get(goal);
		int wins = g == null ? l.wins : g.wins, rounds = g == null ? l.rounds : g.rounds;
		return wins + " of " + rounds + " won";
	}

	// Words

	private static String number(long n) {
		return String.format(Locale.ROOT, "%,d", n);
	}

	private static String oneDecimal(double n) {
		return String.format(Locale.ROOT, "%.1f", n);
	}

	static String goalName(String key) {
		for (Settings.Goal g : Settings.Goal.values()) if (g.name().equals(key)) return g.label;
		return key;
	}

	private static String goalIcon(String key) {
		for (Settings.Goal g : Settings.Goal.values()) if (g.name().equals(key)) return Icons.value(g);
		return "compass";
	}

	private static String mapName(String key) {
		for (ArenaMap m : ArenaMap.values()) if (m.name().equals(key)) return m.label;
		return key;
	}

	private static String mapIcon(String key) {
		for (ArenaMap m : ArenaMap.values()) if (m.name().equals(key)) return Icons.value(m);
		return "filled_map";
	}

	private static int medal(int place) {
		return SummaryParts.medal(place);
	}

	/** It fills up the first time it's seen. */
	private static void bar(GuiGraphicsExtractor g, float x, float y, float width, double done, int color) {
		Draw.round(g, x, y, width, 4, 2, 0xFF2B364C);
		float full = width * (float) Math.clamp(done, 0, 1);
		if (full > 0.5f) Draw.round(g, x, y, Math.max(4, full), 4, 2, color);
	}

	private static void card(GuiGraphicsExtractor g, AbstractWidget of, float over, int tone, float strength) {
		Draw.round(g, of.getX(), of.getY(), of.getWidth(), of.getHeight(), 7, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), tone, strength));
	}

	/** A few quiet words, on as many lines as they need. */
	private static final class Words extends Still {
		private final List<net.minecraft.util.FormattedCharSequence> lines;

		Words(int width, String text) {
			super(width, 6 + 12 * Type.BODY.lines(text, width - 4).size(), Component.literal(text));
			lines = Type.BODY.lines(text, width - 4);
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			for (int i = 0; i < lines.size(); i++) Type.BODY.at(g, lines.get(i), getX() + 2, getY() + 12 + i * 12, Look.QUIET);
		}
	}

	private static String seen = "";
	private static double seenSince;

	/** Since when this player's page has been open. */
	private static double first(Stats.Line l) {
		if (!l.id.equals(seen)) {
			seen = l.id;
			seenSince = Motion.now();
		}
		return seenSince;
	}

	/** Who it is: their head, level and how the last rounds went. */
	private static final class Person extends Still {
		private final Stats.Line l;
		private final int place;

		Person(int width, Stats.Line l, int place) {
			super(width, 70, Component.literal(l.name + ", level " + l.level() + ", " + l.title()));
			this.l = l;
			this.place = place;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			int accent = Look.accent();
			card(g, this, 0, accent, 0.10f);
			Draw.only(g, getX(), getY(), width, height);
			Draw.glow(g, getX() + 36, getY() + 30, 120, 80, Look.fade(accent, 0.28f));
			g.disableScissor();
			Draw.cut(g, getX(), getY(), width, height, 7, Look.WINDOW, Draw.LEFT);
			Look.item(g, Look.head(l.id), getX() + 13, getY() + 11, 3);
			float x = getX() + 76, end = getRight() - 14;
			String text = place > 0 ? "Number " + place + " here" : "";
			Type.HEAD.at(g, Type.HEAD.cut(l.name, end - x - Type.STRONG.width(text) - 10), x, getY() + 25, Look.TEXT);
			Type.STRONG.right(g, text, end, getY() + 19, 120, medal(place));
			int level = l.level();
			Type.STRONG.at(g, "Level " + level + ", " + l.title(), x, getY() + 39, Look.GOLD);
			bar(g, x, getY() + 45, end - x, l.toNext() * Motion.out(Motion.since(first(l), 0.8)), accent);
			Type.SMALL.at(g, number(Stats.needed(level + 1) - l.xp) + " points to level " + (level + 1), x, getY() + 60, Look.QUIET);
			for (int i = 0; i < l.form.length(); i++) Draw.circle(g, end - (l.form.length() - 1 - i) * 8 - 3, getY() + 36, 2.5f, l.form.charAt(i) == 'W' ? Look.GOOD : 0xFF46556F);
		}
	}

	/** You on the left, someone else on the right, and who has more of everything. */
	private static final class Against extends Still {
		private final Stats.Line a, b;
		private final List<Stats.Versus> all;

		Against(int width, Stats.Line a, Stats.Line b) {
			super(width, 28 + Stats.versus(a, b).size() * 14, Component.literal("You against " + b.name));
			this.a = a;
			this.b = b;
			all = Stats.versus(a, b);
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			card(g, this, 0, 0, 0);
			float middle = getX() + width / 2f, side = 58, y = getY() + 13, room = width / 2f - side - 50, t = Motion.out(Motion.since(first(b), 0.6));
			Type.TITLE.left(g, "You", getX() + 10, y, room, Look.GOOD);
			Type.TITLE.right(g, b.name, getRight() - 10, y, width / 2f, Look.GOLD);
			for (Stats.Versus v : all) {
				y += 14;
				double most = Math.max(v.a(), v.b());
				Type.SMALL.mid(g, v.label(), middle, y, side * 2 - 8, Look.QUIET);
				Type.STRONG.left(g, v.left(), getX() + 10, y, 44, v.a() >= v.b() ? Look.TEXT : Look.FAINT);
				Type.STRONG.right(g, v.right(), getRight() - 10, y, 44, v.b() >= v.a() ? Look.TEXT : Look.FAINT);
				if (room < 12 || most <= 0) continue;
				float left = Math.max(3, (float) (room * v.a() / most) * t), right = Math.max(3, (float) (room * v.b() / most) * t);
				Draw.round(g, middle - side - left, y - 1.5f, left, 3, 1.5f, v.a() >= v.b() ? Look.GOOD : Look.mix(Look.CARD, Look.GOOD, 0.4f));
				Draw.round(g, middle + side, y - 1.5f, right, 3, 1.5f, v.b() >= v.a() ? Look.GOLD : Look.mix(Look.CARD, Look.GOLD, 0.4f));
			}
		}
	}

	/** One number, large. */
	private static final class Fact extends Piece {
		private final ItemStack icon;
		private final String value, label;

		Fact(String icon, String value, String label, String more, int width) {
			super(width, 36, Component.literal(value + " " + label));
			this.icon = Look.picture(icon);
			this.value = value;
			this.label = label;
			tip(more);
		}

		@Override
		void press(int button) {
		}

		@Override
		boolean takes(int button) {
			return false;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, this, over, 0, 0);
			Draw.round(g, getX() + 7, getY() + 7, 22, 22, 6, Look.DEEP);
			Look.item(g, icon, getX() + 10, getY() + 10, 1);
			Type big = Type.HEAD.width(value) <= width - 44 ? Type.HEAD : Type.TITLE;
			big.at(g, big.cut(value, width - 42), getX() + 36, getY() + 18.5f, Look.TEXT);
			Type.SMALL.at(g, Type.SMALL.cut(label, width - 42), getX() + 36, getY() + 30, Look.QUIET);
		}
	}

	private static final class Medal extends Piece {
		private final ItemStack icon;
		private final int tier;
		private final double done;

		Medal(Stats.Badge badge, Stats.Line l, int width) {
			super(width, 32, Component.literal(badge.name() + ": " + Stats.tierName(badge.tier(l))));
			icon = Look.picture(badge.icon());
			tier = badge.tier(l);
			int now = badge.now(l), next = badge.next(l);
			done = tier == 3 ? 1 : now / (double) next;
			name = badge.name();
			tip(tier == 3 ? badge.text(badge.gold()) : badge.text(next) + ": " + number(now) + " of " + number(next));
		}

		private final String name;

		@Override
		void press(int button) {
		}

		@Override
		boolean takes(int button) {
			return false;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int color = tier == 0 ? Look.FAINT : medal(4 - tier);
			card(g, this, over * 0.7f, color, tier == 0 ? 0 : 0.10f);
			Draw.round(g, getX() + 5, getY() + 5, 22, 22, 11, Look.mix(Look.DEEP, color, tier == 0 ? 0 : 0.3f));
			if (tier > 0) Draw.ring(g, getX() + 5, getY() + 5, 22, 22, 11, color);
			Look.item(g, icon, getX() + 8, getY() + 8, 1);
			if (tier == 0) Draw.circle(g, getX() + 16, getY() + 16, 11, 0xA0131823);
			Type.STRONG.at(g, Type.STRONG.cut(name, width - 42), getX() + 33, getY() + 14, tier == 0 ? Look.QUIET : color);
			bar(g, getX() + 33, getY() + 20, width - 42, done, color);
		}
	}

	/** How often one kind of game, or one map, was won. */
	private static final class Share extends Piece {
		private final ItemStack icon;
		private final String name;
		private final Stats.Goal of;

		Share(String icon, String name, Stats.Goal of, int width) {
			super(width, 32, Component.literal(name + ": " + of.wins + " of " + of.rounds + " won"));
			this.icon = Look.picture(icon);
			this.name = name;
			this.of = of;
		}

		@Override
		void press(int button) {
		}

		@Override
		boolean takes(int button) {
			return false;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, this, over, 0, 0);
			Look.item(g, icon, getX() + 9, getY() + 8, 1);
			String won = of.wins + " of " + of.rounds;
			float room = Type.SMALL.width(won);
			Type.SMALL.right(g, won, getRight() - 9, getY() + 11, room + 2, Look.QUIET);
			Type.STRONG.at(g, Type.STRONG.cut(name, width - 50 - room), getX() + 33, getY() + 14, Look.TEXT);
			bar(g, getX() + 33, getY() + 20, width - 42, of.rounds == 0 ? 0 : of.wins / (double) of.rounds, Look.GOOD);
		}
	}

	private static final class Rival extends Piece {
		private final Stats.Line other;
		private final int got, lost;
		private final Runnable onPress;

		Rival(Stats.Line other, int got, int lost, int width, Runnable onPress) {
			super(width, 32, Component.literal(other.name + ": " + got + " to " + lost));
			this.other = other;
			this.got = got;
			this.lost = lost;
			this.onPress = onPress;
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, this, over, 0, 0);
			Look.face(g, other.id, getX() + 7, getY() + 7, 18);
			String score = got + " : " + lost;
			float room = Type.STRONG.width(score);
			Type.STRONG.right(g, score, getRight() - 9, getY() + 11, room + 2, got > lost ? Look.GOOD : got < lost ? Look.BAD : Look.QUIET);
			Type.STRONG.at(g, Type.STRONG.cut(other.name, width - 50 - room), getX() + 33, getY() + 14, Look.TEXT);
			float from = getX() + 33, all = width - 42, split = all * got / (got + lost);
			Draw.round(g, from, getY() + 20, all, 4, 2, Look.BAD);
			if (split >= 1) Draw.round(g, from, getY() + 20, split, 4, 2, Look.GOOD);
		}
	}

	private static String board = "";
	private static double boardSince;

	/** Since when this leaderboard has been open. */
	private static double podium() {
		String now = tab + sort + goal;
		if (!now.equals(board)) {
			board = now;
			boardSince = Motion.now();
		}
		return boardSince;
	}

	/** One of the best three, on their step. */
	private static final class Step extends Piece {
		private final int place;
		private final Stats.Line l;
		private final String value;
		private final Runnable onPress;

		Step(int width, int place, Stats.Line l, String value, Runnable onPress) {
			super(width, 118, Component.literal("Number " + place + ": " + l.name));
			this.place = place;
			this.l = l;
			this.value = value;
			this.onPress = onPress;
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int color = medal(place);
			float t = Motion.out(Motion.since(podium() + (3 - place) * 0.12, 0.4)), step = (place == 1 ? 38 : place == 2 ? 26 : 17) * t, floor = getBottom(), top = floor - step, mid = getX() + width / 2f;
			if (place == 1) Draw.glow(g, mid, top - 26, width * 0.6f, 50, Look.fade(Look.GOLD, 0.2f * t));
			Draw.round(g, getX(), top, width, step, 7, Look.mix(Look.WINDOW, color, 0.17f + over * 0.12f), Draw.TOP);
			if (step > 12) (place == 1 ? Type.HEAD : Type.TITLE).mid(g, String.valueOf(place), mid, top + step / 2, width, color);
			Look.item(g, Look.head(l.id), mid - 17, top - 60 - over * 2, 2.1f);
			Type.STRONG.mid(g, l.name, mid, top - 19, width - 6, l.id.equals(info.me) ? Look.GOOD : Look.TEXT);
			Type.SMALL.mid(g, value, mid, top - 8, width - 6, color);
		}
	}

	private static final class Row extends Piece {
		private final int place;
		private final Stats.Line l;
		private final String value;
		private final boolean own;
		private final Runnable onPress;

		Row(int width, int place, Stats.Line l, String value, boolean own, Runnable onPress) {
			super(width, 24, Component.literal(place + ". " + l.name + ": " + value));
			this.place = place;
			this.l = l;
			this.value = value;
			this.own = own;
			this.onPress = onPress;
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, this, over, Look.GOOD, own ? 0.14f : 0);
			float middle = getY() + height / 2f, x = getX() + 52, end = getRight() - 11 - Type.STRONG.width(value);
			Type.STRONG.right(g, String.valueOf(place), getX() + 24, middle, 20, Look.QUIET);
			Look.face(g, l.id, getX() + 30, getY() + 4, 16);
			Type.STRONG.right(g, value, getRight() - 10, middle, width / 2f, Look.accent());
			Type.STRONG.left(g, l.name, x, middle, end - x - 6, own ? Look.GOOD : Look.TEXT);
			String more = "Level " + l.level() + " " + l.title() + ", " + l.wins + (l.wins == 1 ? " win" : " wins") + ", " + l.kills + (l.kills == 1 ? " kill" : " kills");
			float from = x + Math.max(96, Type.STRONG.width(l.name) + 12);
			if (from + Type.SMALL.width(more) < end - 10) Type.SMALL.left(g, more, from, middle, end - from, Look.FAINT);
		}
	}
}
