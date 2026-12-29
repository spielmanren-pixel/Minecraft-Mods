package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import dev.matchpoint.Stats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Everything a summary is made of, drawn. The page after a round uses these, and so does the small picture of it where
 * you choose what's on it. They come up one after another the first time, and stand still from then on.
 */
final class SummaryParts {
	private static final int[] TONES = {0xFFFF7B7B, 0xFF6FA8FF, 0xFF7BE58A, 0xFFFFD75E, 0xFF62E6E6, 0xFFF29BE8, 0xFFFFA95E, 0xFFD5DEEE, 0xFFB58CFF, 0xFF3FBFA5, 0xFFC7E36B, 0xFFD9A07B};
	private static final int UP = 0xFF4FD67B, DOWN = 0xFFFF6B6B;

	private final RecapInfo info;
	private final Recap recap;
	/** When the page opened. */
	private final long since;
	/** The real page, not the small picture of one: things light up under the mouse, and do something. */
	private final boolean live;
	/** What a click on someone does, or null. */
	Consumer<String> onPlayer;
	/** What a click on one of the rounds does, or null. */
	Consumer<Integer> onRound;
	/** What everyone is put in order by. Null for how the round went. */
	private Recap.Column by;

	SummaryParts(RecapInfo info, long since, boolean live) {
		this.info = info;
		this.recap = info.recap;
		this.since = since;
		this.live = live;
	}

	/** One part, this wide. Empty when there's nothing to say about it. */
	List<Piece> build(Recap.Part part, int width) {
		List<Piece> all = new ArrayList<>();
		switch (part) {
			case BRACKET -> {
				if (recap.ties.isEmpty()) return all;
				all.add(new Title(width, "Tournament tree"));
				all.add(new Tree(width));
			}
			case PODIUM -> {
				if (!stands().isEmpty()) all.add(new Podium(width));
			}
			case TABLE -> {
				if (recap.people.isEmpty()) return all;
				all.add(new Title(width, "Everyone"));
				Table table = new Table(width);
				all.add(new Head(table));
				for (int i = 0; i < recap.people.size(); i++) all.add(new Line(table, i));
			}
			case STORY -> {
				if (recap.whole) {
					if (recap.rounds.size() < 2 || recap.people.isEmpty()) return all;
					all.add(new Title(width, "Round after round"));
					all.add(new Graph(width));
				} else {
					if (recap.people.isEmpty()) return all;
					all.add(new Title(width, "How it went"));
					all.add(new Lanes(width));
				}
			}
			case ROUNDS -> {
				if (!recap.whole || recap.rounds.isEmpty()) return all;
				all.add(new Title(width, "Every round"));
				for (Recap.Played round : recap.rounds) all.add(new Played(width, round));
			}
			case YOU -> {
				Recap.Person me = recap.of(info.me);
				if (me == null) return all;
				all.add(new Title(width, recap.whole ? "You" : "Your round"));
				all.add(new You(width, me));
			}
			case AWARDS -> {
				if (info.awards.isEmpty()) return all;
				all.add(new Title(width, "Awards"));
				for (int i = 0; i < info.awards.size(); i++) all.add(new Prize(width, info.awards.get(i), i));
			}
			case MOMENT -> {
				if (recap.moment == null || recap.moment.isEmpty()) return all;
				all.add(new Title(width, "Best moment"));
				all.add(new Moment(width));
			}
			case DUELS -> {
				List<Recap.Duel> duels = recap.duels();
				if (duels.isEmpty()) return all;
				all.add(new Title(width, "Who got whom"));
				for (Recap.Duel d : duels.subList(0, Math.min(5, duels.size()))) all.add(new Versus(width, d));
			}
			case TEAMS -> {
				List<Recap.Side> teams = recap.teams();
				if (teams.isEmpty()) return all;
				all.add(new Title(width, "Teams"));
				float most = 0;
				for (Recap.Side side : teams) most = Math.max(most, side.dealt);
				for (Recap.Side side : teams) all.add(new Team(width, side, most));
			}
			case NEWS -> {
				if (recap.news.isEmpty()) return all;
				all.add(new Title(width, "New records and badges"));
				for (String text : recap.news.subList(0, Math.min(10, recap.news.size()))) all.add(new News(width, text));
			}
		}
		return all;
	}

	// Small things

	private int color(Recap.Person p) {
		return p.color != 0 ? p.color | 0xFF000000 : TONES[Math.floorMod(recap.people.indexOf(p), TONES.length)];
	}

	static int medal(int place) {
		return place == 1 ? Look.GOLD : place == 2 ? 0xFFC9D3E3 : place == 3 ? 0xFFD98E5B : Look.QUIET;
	}

	/** From 0 to 1, quickly at first. */
	private float come(int after, int takes) {
		float t = Math.clamp((System.currentTimeMillis() - since - after) / (float) takes, 0, 1);
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	private static net.minecraft.network.chat.MutableComponent words(String text) {
		return Component.literal(text);
	}

	private static void small(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.text(Look.font(), text, x, y, color, false);
	}

	private static void ending(GuiGraphicsExtractor g, String text, int end, int y, int color) {
		small(g, text, end - Look.font().width(text), y, color);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int width, double done, int color) {
		g.fill(x, y, x + width, y + 3, 0xFF2B364C);
		g.fill(x, y, x + (int) Math.round(width * Math.clamp(done, 0, 1)), y + 3, color);
	}

	private static String item(String id) {
		return id == null || id.isEmpty() ? "bare hands" : Look.picture(id).getHoverName().getString();
	}

	/** Something that's there to be read. */
	private abstract class Shown extends Piece {
		Shown(int width, int height, String text) {
			super(width, height, words(text));
		}

		@Override
		void press(int button) {
		}

		@Override
		boolean takes(int button) {
			return false;
		}

		boolean under() {
			return live && isHovered();
		}

		void card(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.CARD_OVER, over * 0.6f), Look.mix(Look.EDGE, Look.EDGE_OVER, over * 0.6f));
		}

		void hover(GuiGraphicsExtractor g, List<Component> lines) {
			g.setComponentTooltipForNextFrame(Look.font(), lines, g.mouseX(), g.mouseY());
		}
	}

	private final class Title extends Shown {
		Title(int width, String text) {
			super(width, 13, text);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			g.text(Look.font(), getMessage().getVisualOrderText(), getX() + 1, getY() + 4, Look.ACCENT, false);
			int from = getX() + 7 + Look.font().width(getMessage());
			if (from < getRight()) g.fill(from, getY() + 8, getRight(), getY() + 9, Look.EDGE);
		}
	}

	// The best three

	private record Stand(String name, String under, int color, List<String> heads, boolean own) {
	}

	private List<Stand> stands() {
		List<Stand> all = new ArrayList<>();
		if (recap.sides) {
			for (Recap.Side side : recap.teams()) {
				List<Recap.Person> in = recap.people.stream().filter(p -> side.name.equals(p.side)).toList();
				all.add(new Stand(side.name, side.kills + (side.kills == 1 ? " kill" : " kills"), side.color | 0xFF000000, in.stream().map(p -> p.id).limit(5).toList(), in.stream().anyMatch(p -> p.id.equals(info.me))));
			}
			if (!all.isEmpty()) return all.subList(0, Math.min(3, all.size()));
		}
		for (Recap.Person p : recap.people.subList(0, Math.min(3, recap.people.size()))) {
			String under = recap.whole ? p.total + " " + recap.unit : p.score != null && !p.score.isEmpty() ? p.score : p.kills + (p.kills == 1 ? " kill" : " kills");
			all.add(new Stand(p.name, under, color(p), List.of(p.id), p.id.equals(info.me)));
		}
		return all;
	}

	private final class Podium extends Shown {
		private final List<Stand> stands = stands();

		Podium(int width) {
			super(width, 88, "The best three");
			setMessage(words("Podium: " + String.join(", ", stands.stream().map(Stand::name).toList())));
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int each = Math.min(110, (width - 8) / 3), middle = getX() + width / 2;
			int[] at = {middle - each / 2, middle - each / 2 - each - 4, middle + each / 2 + 4};
			// The third one comes first, so the winner is the last to show.
			for (int i = Math.min(3, stands.size()) - 1; i >= 0; i--) {
				float up = come((Math.min(3, stands.size()) - 1 - i) * 260, 420);
				if (up == 0) continue;
				Stand s = stands.get(i);
				int color = medal(i + 1), full = i == 0 ? 28 : i == 1 ? 19 : 12, step = Math.round(full * up), x = at[i], floor = getBottom(), top = floor - step;
				g.fill(x, top, x + each, floor, Look.mix(0xFF151D2B, color, 0.3f));
				g.fill(x, top, x + each, top + 1, color);
				if (step > 9) Look.centered(g, words(String.valueOf(i + 1)), x + each / 2, top + (step - 7) / 2, each, color);
				if (s.heads.size() == 1) Look.item(g, Look.head(s.heads.getFirst()), x + each / 2 - 16, top - 58, 2);
				else for (int h = 0; h < s.heads.size(); h++) Look.item(g, Look.head(s.heads.get(h)), x + each / 2 - s.heads.size() * 9 + h * 18 + 1, top - 44, 1);
				Look.centered(g, words(s.name).withStyle(st -> st.withBold(s.own)), x + each / 2, top - 23, each - 4, s.color);
				Look.centered(g, words(s.under), x + each / 2, top - 12, each - 4, Look.QUIET);
			}
		}
	}

	/** The whole tournament from left to right, with a line from everyone who won to whom they meet next. */
	private final class Tree extends Shown {
		private static final int BOX = 23;
		private final int stages, most;

		Tree(int width) {
			super(width, 0, "");
			stages = recap.ties.stream().mapToInt(t -> t.stage).max().orElse(0) + 1;
			most = (int) recap.ties.stream().filter(t -> t.stage == 0 && !t.third).count();
			boolean third = recap.ties.stream().anyMatch(t -> t.third);
			height = 6 + Math.max(most * (BOX + 5), third ? 2 * BOX + 32 : 0);
			setMessage(words("Tournament tree: " + String.join(", ", recap.ties.stream().filter(t -> !t.a.isEmpty() && !t.b.isEmpty()).map(t -> t.label + ", " + t.a + " against " + t.b).toList())));
		}

		private int middle(Recap.Tie t) {
			int in = Math.max(1, most >> t.stage), room = height - 6;
			return getY() + 3 + (t.third ? room / 2 + BOX + 18 : Math.round((t.number + 0.5f) * room / in));
		}

		private void name(GuiGraphicsExtractor g, String id, String name, int wins, boolean won, boolean lost, int x, int y, int room) {
			boolean own = !id.isEmpty() && id.equals(info.me);
			if (!id.isEmpty()) Look.item(g, Look.head(id), x + 1, y, 0.6f);
			int color = name.isEmpty() ? Look.FAINT : won ? Look.GOLD : lost ? Look.FAINT : own ? Look.GOOD : Look.TEXT;
			String number = wins > 0 || won ? String.valueOf(wins) : "";
			Look.text(g, name.isEmpty() ? "..." : name, x + 13, y + 1, room - 16 - Look.font().width(number), color);
			ending(g, number, x + room - 3, y + 1, color);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int gap = 12, each = Math.min(150, (width - gap * (stages - 1)) / stages);
			for (Recap.Tie t : recap.ties) {
				float here = come(t.stage * 260, 350);
				if (here == 0) continue;
				int x = getX() + t.stage * (each + gap), y = middle(t) - BOX / 2;
				if (t.stage + 1 < stages && !t.third) {
					// To where whoever wins goes next.
					int to = getY() + 3 + Math.round((t.number / 2 + 0.5f) * (height - 6) / Math.max(1, most >> t.stage + 1)), from = middle(t), half = x + each + gap / 2, line = t.winner != 0 ? 0xFF8A7440 : Look.EDGE;
					g.fill(x + each, from, half + 1, from + 1, line);
					g.fill(half, Math.min(from, to), half + 1, Math.max(from, to) + 1, line);
					g.fill(half, to, x + each + gap, to + 1, line);
				}
				// Whoever starts a stage later has no fight here.
				if (t.free && (t.a.isEmpty() || t.b.isEmpty())) {
					Look.text(g, t.a.isEmpty() ? t.b : t.a, x + 13, y + 7, each - 16, Look.QUIET);
					g.fill(x, y + 11, x + 10, y + 12, Look.EDGE);
					continue;
				}
				boolean mine = info.me.equals(t.idA) || info.me.equals(t.idB);
				Look.box(g, x, y, each, BOX, t.next ? 0xFF17303A : Look.CARD, t.next ? Look.ACCENT : mine ? 0xFF2F7F55 : Look.EDGE);
				name(g, t.idA, t.a, t.winsA, t.winner == 1, t.winner == 2, x + 1, y + 2, each - 2);
				name(g, t.idB, t.b, t.winsB, t.winner == 2, t.winner == 1, x + 1, y + 12, each - 2);
				if (t.third || t.stage == stages - 1) Look.centered(g, words(t.label), x + each / 2, y - 10, each, t.third ? 0xFFD98E5B : Look.GOLD);
				if (under() && g.mouseX() >= x && g.mouseX() < x + each && g.mouseY() >= y && g.mouseY() < y + BOX) {
					List<Component> lines = new ArrayList<>(List.of(words(t.label).withStyle(ChatFormatting.AQUA), words((t.a.isEmpty() ? "Someone" : t.a) + " against " + (t.b.isEmpty() ? "someone" : t.b))));
					if (t.winner != 0) lines.add(words((t.winner == 1 ? t.a : t.b) + (t.free ? " went on without a fight" : " won")).withStyle(ChatFormatting.GOLD));
					else if (t.next) lines.add(words("Up next").withStyle(ChatFormatting.GREEN));
					hover(g, lines);
				}
			}
		}
	}

	// Everyone's numbers

	/** Which numbers there are, how wide each is, and who's in which line. */
	private final class Table {
		final int width;
		final List<Recap.Column> columns = new ArrayList<>();
		final List<Integer> wide = new ArrayList<>();
		final List<String> best = new ArrayList<>();
		List<Recap.Person> order = recap.people;

		Table(int width) {
			this.width = width;
			int room = width - Math.min(120, Math.max(86, width / 4));
			for (Recap.Column column : info.columns) {
				if (column == null || column == Recap.Column.SCORE && recap.people.stream().allMatch(p -> p.score == null || p.score.isEmpty())) continue;
				int needs = Look.font().width(head(column));
				for (Recap.Person p : recap.people) needs = Math.max(needs, Look.font().width(text(column, p)));
				needs = Math.min(needs, 90) + 9;
				if (needs > room) continue;
				room -= needs;
				columns.add(column);
				wide.add(needs);
				double most = recap.people.stream().mapToDouble(column::value).max().orElse(0);
				long same = recap.people.stream().filter(p -> column.value(p) == most).count();
				// Whoever is best at it, when that means anything.
				best.add(same == 1 && most > 0 && column != Recap.Column.SCORE && column != Recap.Column.TAKEN && recap.people.size() > 1 ? recap.people.stream().filter(p -> column.value(p) == most).findFirst().orElseThrow().id : "");
			}
			sort();
		}

		String head(Recap.Column column) {
			return column == Recap.Column.SCORE && recap.whole && !recap.unit.isEmpty() ? recap.unit.substring(0, 1).toUpperCase(Locale.ROOT) + recap.unit.substring(1) : column.head;
		}

		String text(Recap.Column column, Recap.Person p) {
			return column == Recap.Column.SCORE && recap.whole ? String.valueOf(p.total) : column.text(p);
		}

		void sort() {
			order = by == null ? recap.people : recap.people.stream().sorted(Comparator.comparingDouble((Recap.Person p) -> -by.value(p))).toList();
		}
	}

	/** What each number is. A click puts everyone in order by it. */
	private final class Head extends Shown {
		private final Table table;

		Head(Table table) {
			super(table.width, 13, "Numbers: " + String.join(", ", table.columns.stream().map(c -> c.label).toList()));
			this.table = table;
		}

		private int at(double x) {
			int end = getRight() - 4;
			for (int i = table.columns.size() - 1; i >= 0; i--) {
				if (x >= end - table.wide.get(i) && x < end) return i;
				end -= table.wide.get(i);
			}
			return -1;
		}

		@Override
		boolean takes(int button) {
			return live && button == LEFT;
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			int on = isMouseOver(event.x(), event.y()) ? at(event.x()) : -1;
			if (on < 0) return false;
			Recap.Column column = table.columns.get(on);
			by = by == column || column == Recap.Column.SCORE ? null : column;
			table.sort();
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int end = getRight() - 4, on = under() ? at(g.mouseX()) : -1;
			for (int i = table.columns.size() - 1; i >= 0; i--) {
				Recap.Column column = table.columns.get(i);
				ending(g, table.head(column), end, getY() + 3, by == column || on == i ? Look.ACCENT : Look.QUIET);
				end -= table.wide.get(i);
			}
			if (on >= 0) hover(g, List.of(words(table.columns.get(on).label), words(table.columns.get(on).help).withStyle(ChatFormatting.GRAY), words("Click to sort by it").withStyle(ChatFormatting.DARK_GRAY)));
		}
	}

	private final class Line extends Shown {
		private final Table table;
		private final int row;

		Line(Table table, int row) {
			super(table.width, 16, "");
			this.table = table;
			this.row = row;
			Recap.Person p = table.order.get(row);
			setMessage(words((p.place > 0 ? p.place + ". " : "") + p.name + ": " + String.join(", ", table.columns.stream().map(c -> c.label + " " + table.text(c, p)).toList())));
		}

		@Override
		boolean takes(int button) {
			return live && onPlayer != null && button == LEFT;
		}

		@Override
		void press(int button) {
			if (onPlayer != null) onPlayer.accept(table.order.get(row).id);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float here = come(180 + row * 60, 240);
			if (here == 0) return;
			Recap.Person p = table.order.get(row);
			boolean own = p.id.equals(info.me);
			int x = getX() + Math.round((1 - here) * 10), end = getRight() - 4, tone = color(p), y = getY() + 4;
			g.fill(getX(), getY(), getRight(), getBottom() - 1, Look.mix(own ? 0xFF1B3A2C : row % 2 == 0 ? 0xFF19212F : Look.CARD, Look.CARD_OVER, live && onPlayer != null ? over : 0));
			g.fill(getX(), getY(), getX() + 2, getBottom() - 1, tone);
			String place = p.place > 0 ? String.valueOf(p.place) : p.won ? "\u2605" : "";
			ending(g, place, x + 16, y, p.place > 0 ? medal(p.place) : Look.GOLD);
			Look.item(g, Look.head(p.id), x + 19, getY() + 1, 0.8f);
			for (int i = table.columns.size() - 1; i >= 0; i--) {
				Recap.Column column = table.columns.get(i);
				boolean best = table.best.get(i).equals(p.id);
				Component text = Look.cut(words(table.text(column, p)), table.wide.get(i) - 4);
				ending(g, text.getString(), end, y, best ? Look.GOLD : column == by ? Look.TEXT : 0xFFB9C4D8);
				end -= table.wide.get(i);
			}
			Look.text(g, p.name, x + 36, y, Math.max(20, end - x - 40), own ? Look.GOOD : p.won ? Look.TEXT : 0xFFD0D9E8);
			if (under() && g.mouseX() < end) hover(g, about(p));
		}
	}

	/** Everything about someone, for whoever wants to know more than the line has room for. */
	private List<Component> about(Recap.Person p) {
		List<Component> lines = new ArrayList<>();
		lines.add(words(p.name + (p.side.isEmpty() ? "" : "  (" + p.side + ")")).withStyle(st -> st.withColor(color(p) & 0xFFFFFF)));
		for (Recap.Column column : Recap.Column.values()) {
			String text = column == Recap.Column.SCORE && recap.whole ? p.total + " " + recap.unit : column.text(p);
			if (!text.equals("-")) lines.add(words(column.label + ": ").withStyle(ChatFormatting.GRAY).append(words(text).withStyle(ChatFormatting.WHITE)));
		}
		if (p.weapon != null && !p.weapon.isEmpty()) lines.add(words("Used most: ").withStyle(ChatFormatting.GRAY).append(words(item(p.weapon)).withStyle(ChatFormatting.WHITE)));
		for (Recap.Award a : info.awards) if (a.id.equals(p.id)) lines.add(words("\u2605 " + a.title).withStyle(ChatFormatting.LIGHT_PURPLE));
		if (onPlayer != null) lines.add(words("Click for their lifetime stats").withStyle(ChatFormatting.DARK_GRAY));
		return lines;
	}

	// How it went

	/** A line for everyone, as long as they were in it, with a mark for everything that happened to them. */
	private final class Lanes extends Shown {
		private static final int EACH = 13, MOST = 12;
		private final List<Recap.Person> people = recap.people.subList(0, Math.min(MOST, recap.people.size()));
		private final int names;

		Lanes(int width) {
			super(width, 8 + Math.min(MOST, recap.people.size()) * EACH + 14, "");
			setMessage(words(recap.downs.size() + (recap.downs.size() == 1 ? " player went down" : " times someone went down") + " in " + Recap.time(recap.seconds)));
			int most = 30;
			for (Recap.Person p : people) most = Math.max(most, Look.font().width(p.name));
			names = Math.min(most, width / 4) + 12;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, 0);
			int from = getX() + names, to = getRight() - 12, top = getY() + 5, total = Math.max(1, recap.seconds), floor = top + people.size() * EACH;
			float done = come(150, 1100);
			int every = total <= 60 ? 15 : total <= 150 ? 30 : total <= 420 ? 60 : total <= 1200 ? 180 : 300;
			for (int t = 0; t <= total; t += every) {
				int x = from + (to - from) * t / total;
				g.fill(x, top, x + 1, floor, 0xFF263147);
				if (t == 0 || x < to - 16) Look.centered(g, words(Recap.time(t)), x, floor + 2, 40, Look.FAINT);
			}
			ending(g, Recap.time(total), to + 8, floor + 2, Look.QUIET);
			Recap.Down near = null;
			int nearest = 6, now = from + Math.round((to - from) * done);
			for (int i = 0; i < people.size(); i++) {
				Recap.Person p = people.get(i);
				int y = top + i * EACH + 6, tone = color(p);
				Look.text(g, p.name, getX() + 6, y - 4, names - 10, p.id.equals(info.me) ? Look.GOOD : p.won ? Look.TEXT : Look.QUIET);
				g.fill(from, y, to, y + 1, 0xFF2B364C);
				g.fill(from, y - 1, Math.min(now, from + (to - from) * Math.min(total, p.alive) / total), y + 2, Look.mix(Look.CARD, tone, 0.75f));
				if (p.won && done > 0.97f) small(g, "\u2605", to + 2, y - 4, Look.GOLD);
				for (Recap.Down d : recap.downs) {
					int x = from + (to - from) * Math.min(total, d.at) / total;
					if (x > now) continue;
					boolean lost = d.who.equals(p.id), got = d.by.equals(p.id);
					if (got && !lost) {
						g.fill(x, y - 3, x + 1, y + 4, UP);
						g.fill(x - 1, y - 2, x + 2, y + 3, UP);
					}
					if (lost) for (int k = -2; k <= 2; k++) {
						g.fill(x + k, y + k, x + k + 1, y + k + 1, d.last ? DOWN : 0xFFFFB36B);
						g.fill(x + k, y - k, x + k + 1, y - k + 1, d.last ? DOWN : 0xFFFFB36B);
					}
					if ((lost || got) && under() && Math.abs(g.mouseY() - y) <= EACH / 2 && Math.abs(g.mouseX() - x) < nearest) {
						nearest = Math.abs(g.mouseX() - x);
						near = d;
					}
				}
			}
			if (near != null) {
				Recap.Person who = recap.of(near.who), by = recap.of(near.by);
				String text = who == null ? "Someone went down" : by == null ? who.name + " went down on their own" : by.name + " got " + who.name;
				List<Component> lines = new ArrayList<>(List.of(words(text), words("At " + Recap.time(near.at) + (by == null ? "" : ", with " + item(near.with))).withStyle(ChatFormatting.GRAY)));
				if (near.last) lines.add(words("They were out after this").withStyle(ChatFormatting.RED));
				hover(g, lines);
			}
		}
	}

	/** Everyone's score after every round, as lines that climb. */
	private final class Graph extends Shown {
		private final List<Recap.Person> people = recap.people.subList(0, Math.min(TONES.length, recap.people.size()));
		private final int most, names;

		Graph(int width) {
			super(width, 104, "");
			setMessage(words("Scores: " + String.join(", ", people.stream().map(p -> p.name + " " + p.total).toList())));
			int top = 1, wide = 30;
			for (Recap.Person p : people) {
				for (int n : p.path) top = Math.max(top, n);
				wide = Math.max(wide, Look.font().width(p.name + " " + p.total));
			}
			most = top;
			names = Math.min(wide, width / 4) + 10;
		}

		private float at(Recap.Person p, int round) {
			return round == 0 || p.path.isEmpty() ? 0 : p.path.get(Math.min(round, p.path.size()) - 1);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, 0);
			int from = getX() + 18, to = getRight() - names, top = getY() + 9, floor = getBottom() - 15, rounds = recap.rounds.size();
			int every = Math.max(1, (int) Math.ceil(most / 5.0));
			for (int n = 0; n <= most; n += every) {
				int y = floor - (floor - top) * n / most;
				g.fill(from, y, to, y + 1, n == 0 ? 0xFF3A4863 : 0xFF232D41);
				ending(g, String.valueOf(n), from - 4, y - 4, Look.FAINT);
			}
			int skip = Math.max(1, (int) Math.ceil(rounds * 14.0 / Math.max(1, to - from)));
			for (int r = 1; r <= rounds; r++) if (r % skip == 0 || r == rounds) Look.centered(g, words(String.valueOf(r)), from + (to - from) * r / rounds, floor + 4, 20, Look.FAINT);
			float done = come(150, 1300) * rounds;
			List<float[]> ends = new ArrayList<>();
			// Worst first, so the winner's line is on top.
			for (int i = people.size() - 1; i >= 0; i--) {
				Recap.Person p = people.get(i);
				int tone = color(p), last = floor;
				// Lines that lie on each other are drawn next to each other.
				int aside = (int) people.subList(0, i).stream().filter(o -> o.path.equals(p.path)).count() * 2;
				for (int x = from; x <= to; x++) {
					float r = (x - from) / (float) Math.max(1, to - from) * rounds;
					if (r > done) break;
					int before = Math.min(rounds - 1, (int) r);
					float n = at(p, before) + (at(p, before + 1) - at(p, before)) * (r - before);
					int y = Math.round(floor - (floor - top) * n / most) - aside;
					if (x == from) last = y;
					g.fill(x, Math.min(last, y), x + 1, Math.max(last, y) + (p.id.equals(info.me) || i == 0 ? 2 : 1), tone);
					last = y;
				}
				for (int r = 1; r <= rounds && r <= done; r++) if (at(p, r) > at(p, r - 1)) {
					int x = from + (to - from) * r / rounds, y = Math.round(floor - (floor - top) * at(p, r) / most) - aside;
					g.fill(x - 1, y - 1, x + 2, y + 2, tone);
				}
				ends.add(new float[] {i, floor - (floor - top) * at(p, rounds) / most});
			}
			if (done >= rounds * 0.98f) {
				// Names that would lie on each other move apart.
				ends.sort(Comparator.comparingDouble((float[] e) -> e[1]).thenComparingDouble(e -> e[0]));
				float next = top - 5;
				float room = floor + 6 - (top - 5), needs = Math.min(9, room / Math.max(1, ends.size()));
				for (int i = 0; i < ends.size(); i++) {
					float y = Math.max(next, Math.min(ends.get(i)[1] - 4, floor + 6 - (ends.size() - i) * needs));
					Recap.Person p = people.get((int) ends.get(i)[0]);
					Look.text(g, p.name + " " + p.total, to + 5, Math.round(y), names - 9, color(p));
					next = y + needs;
				}
			}
			if (under() && g.mouseX() >= from && g.mouseX() <= to) {
				int r = Math.clamp(Math.round((g.mouseX() - from) / (float) Math.max(1, to - from) * rounds), 1, rounds), x = from + (to - from) * r / rounds;
				g.fill(x, top, x + 1, floor, 0x60FFFFFF);
				Recap.Played round = recap.rounds.get(r - 1);
				List<Component> lines = new ArrayList<>(List.of(words("After round " + r), words(round.goal + (round.map.isEmpty() ? "" : " on " + round.map)).withStyle(ChatFormatting.GRAY)));
				people.stream().sorted(Comparator.comparingDouble(p -> -at(p, r))).limit(10).forEach(p -> lines.add(words((int) at(p, r) + "  " + p.name).withStyle(st -> st.withColor(color(p) & 0xFFFFFF))));
				hover(g, lines);
			}
		}
	}

	private final class Played extends Shown {
		private final Recap.Played round;

		Played(int width, Recap.Played round) {
			super(width, 20, "Round " + round.number + ": " + round.goal + ", " + (round.winner.isEmpty() ? "a draw" : round.winner));
			this.round = round;
			if (live && onRound != null && info.ids.contains(round.id)) tip("Click to see how this round went.");
		}

		@Override
		boolean takes(int button) {
			return live && onRound != null && button == LEFT && info.ids.contains(round.id);
		}

		@Override
		void press(int button) {
			if (onRound != null) onRound.accept(round.id);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			g.fill(getX(), getY(), getRight(), getBottom() - 1, Look.mix(Look.CARD, Look.CARD_OVER, takes(LEFT) ? over : 0));
			ending(g, String.valueOf(round.number), getX() + 14, getY() + 6, Look.FAINT);
			g.fakeItem(Look.picture(round.icon == null || round.icon.isEmpty() ? "compass" : round.icon), getX() + 19, getY() + 1);
			String time = Recap.time(round.seconds);
			ending(g, time, getRight() - 5, getY() + 6, Look.FAINT);
			String winner = round.winner == null || round.winner.isEmpty() ? "A draw" : round.winner;
			int end = getRight() - 12 - Look.font().width(time), third = Math.min(width / 3, Look.font().width(winner) + 12);
			ending(g, Look.cut(words(winner), third).getString(), end, getY() + 6, round.winner == null || round.winner.isEmpty() ? Look.QUIET : Look.GOLD);
			Look.text(g, round.goal + (round.map.isEmpty() ? "" : ", " + round.map), getX() + 39, getY() + 6, end - third - getX() - 44, Look.TEXT);
		}
	}

	// About whoever looks

	private final class You extends Shown {
		private final Recap.Person me;

		You(int width, Recap.Person me) {
			super(width, me.points > 0 ? 82 : 58, "");
			this.me = me;
			setMessage(words(title() + ". " + me.kills + " kills, " + me.deaths + " deaths, " + Recap.Column.DAMAGE.text(me) + " hearts of damage"));
		}

		private String title() {
			return me.won ? recap.whole ? "You won it all!" : "You won!" : me.place > 0 ? "You came " + ordinal(me.place) + " of " + recap.people.size() : "Next time!";
		}

		private void number(GuiGraphicsExtractor g, int x, int room, String value, String label, double now, double usual) {
			Look.big(g, value, x, getY() + 27, 1.5f, Look.TEXT);
			int after = x + Math.round(Look.font().width(value) * 1.5f) + 3;
			if (usual >= 0 && !recap.whole && Math.abs(now - usual) >= 0.5) small(g, now > usual ? "\u25B2" : "\u25BC", after, getY() + 30, now > usual ? UP : Look.FAINT);
			Look.text(g, label, x, getY() + 42, room - 4, Look.QUIET);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, 0xFF17303A, 0xFF2C6E7E);
			g.fakeItem(Look.head(me.id), getX() + 6, getY() + 5);
			Look.text(g, title(), getX() + 27, getY() + 9, width - 34, me.won ? Look.GOLD : Look.TEXT);
			int third = (width - 14) / 3, x = getX() + 8;
			number(g, x, third, String.valueOf(me.kills), me.kills == 1 ? "kill" : "kills", me.kills, me.usualKills);
			number(g, x + third, third, String.valueOf(me.deaths), me.deaths == 1 ? "death" : "deaths", 0, -1);
			number(g, x + third * 2, third, Recap.Column.DAMAGE.text(me), "damage", me.dealt / 2, me.usualDamage);
			if (me.points > 0) {
				int now = me.before + Math.round(me.points * come(700, 1400)), level = Stats.levelAt(now), from = Stats.needed(level), to = Stats.needed(level + 1);
				boolean up = level > Stats.levelAt(me.before);
				small(g, "Level " + level + (up ? "  Level up!" : ""), x, getY() + 59, up ? Look.GOLD : 0xFF9FC3CF);
				ending(g, "+" + (now - me.before), getRight() - 8, getY() + 59, UP);
				bar(g, x, getY() + 71, width - 16, (now - from) / (double) Math.max(1, to - from), up ? Look.GOLD : Look.ACCENT);
			}
			if (under()) {
				List<Component> lines = new ArrayList<>(about(me));
				if (onPlayer != null) lines.removeLast();
				if (me.usualKills >= 0) lines.add(words(String.format(Locale.ROOT, "Usually %.1f kills and %.0f damage in a round", me.usualKills, me.usualDamage)).withStyle(ChatFormatting.DARK_GRAY));
				hover(g, lines);
			}
		}
	}

	static String ordinal(int n) {
		return n + (n % 100 >= 11 && n % 100 <= 13 ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th");
	}

	private final class Prize extends Shown {
		private final Recap.Award award;
		private final ItemStack icon;
		private final int number;

		Prize(int width, Recap.Award award, int number) {
			super(width, 27, award.title + ": " + award.who + ", " + award.why);
			this.award = award;
			this.number = number;
			icon = Look.picture(award.icon);
			if (live) tip(award.title + "\n\n" + award.who + ": " + award.why);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float here = come(500 + number * 220, 300);
			if (here == 0) return;
			boolean own = award.id.equals(info.me);
			int tone = own ? Look.GOOD : award.silly ? Look.PINK : Look.GOLD, x = getX() + Math.round((1 - here) * 14);
			Look.box(g, x, getY(), getRight() - x, height, Look.mix(Look.mix(Look.CARD, tone, own ? 0.2f : 0.08f), Look.CARD_OVER, over * 0.6f), Look.mix(Look.EDGE, tone, own ? 0.7f : 0.25f));
			g.fakeItem(icon, x + 5, getY() + 5);
			// A flash of light when it lands.
			if (here < 1) g.fill(x + 1, getY() + 1, getRight() - 1, getBottom() - 1, Look.fade(0xFFFFFF, Math.round((1 - here) * 90)));
			int room = getRight() - x - 32, name = Math.min(Look.font().width(award.who), room / 2);
			Look.text(g, award.title, x + 26, getY() + 5, room - name - 4, tone);
			ending(g, Look.cut(words(award.who), name).getString(), getRight() - 6, getY() + 5, Look.TEXT);
			Look.text(g, award.why, x + 26, getY() + 15, room, Look.QUIET);
		}
	}

	private final class Moment extends Shown {
		private final List<FormattedCharSequence> lines;

		Moment(int width) {
			super(width, 16 + 10 * Math.min(3, Look.font().split(words(recap.moment), width - 34).size()), "Best moment: " + recap.star + ", " + recap.moment);
			lines = Look.font().split(words(recap.moment), width - 34);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.PINK, 0.12f), Look.mix(Look.CARD, Look.PINK, 0.45f));
			g.fakeItem(Look.picture("spyglass"), getX() + 5, getY() + (height - 16) / 2);
			Look.text(g, recap.star, getX() + 26, getY() + 4, width - 32, Look.PINK);
			for (int i = 0; i < Math.min(3, lines.size()); i++) g.text(Look.font(), lines.get(i), getX() + 26, getY() + 14 + i * 10, Look.TEXT, false);
		}
	}

	private final class Versus extends Shown {
		private final Recap.Duel duel;

		Versus(int width, Recap.Duel duel) {
			super(width, 21, duel.a().name + " " + duel.won() + ", " + duel.b().name + " " + duel.lost());
			this.duel = duel;
			if (live) tip(duel.a().name + " got " + duel.b().name + ": " + duel.won() + "\n" + duel.b().name + " got " + duel.a().name + ": " + duel.lost());
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, over);
			String score = duel.won() + " - " + duel.lost();
			int middle = getX() + width / 2, half = Look.font().width(score) / 2 + 5, room = width / 2 - half - 22;
			small(g, score, middle - half + 5, getY() + 4, Look.TEXT);
			Look.item(g, Look.head(duel.a().id), getX() + 4, getY() + 2, 0.8f);
			Look.item(g, Look.head(duel.b().id), getRight() - 17, getY() + 2, 0.8f);
			Look.text(g, duel.a().name, getX() + 21, getY() + 4, room, color(duel.a()));
			ending(g, Look.cut(words(duel.b().name), room).getString(), getRight() - 21, getY() + 4, color(duel.b()));
			int from = getX() + 5, long_ = width - 10, split = Math.round(long_ * duel.won() / (float) Math.max(1, duel.won() + duel.lost()));
			g.fill(from, getY() + 16, from + split, getY() + 18, color(duel.a()));
			g.fill(from + split, getY() + 16, from + long_, getY() + 18, color(duel.b()));
		}
	}

	private final class Team extends Shown {
		private final Recap.Side side;
		private final float most;

		Team(int width, Recap.Side side, float most) {
			super(width, 24, side.name + ": " + side.kills + " kills");
			this.side = side;
			this.most = most;
			if (live) tip(side.name + "\n\nPlayers: " + side.players + "\nKills: " + side.kills + "\nDeaths: " + side.deaths + "\nHearts of damage: " + Math.round(side.dealt / 2));
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, over);
			int tone = side.color | 0xFF000000;
			g.fill(getX(), getY() + 1, getX() + 3, getBottom() - 1, tone);
			Look.text(g, side.name + (side.won ? " \u2605" : ""), getX() + 9, getY() + 5, width / 2, tone);
			ending(g, side.kills + (side.kills == 1 ? " kill, " : " kills, ") + Math.round(side.dealt / 2) + " damage", getRight() - 6, getY() + 5, Look.QUIET);
			bar(g, getX() + 9, getY() + 17, width - 16, most == 0 ? 0 : side.dealt / most * come(300, 700), tone);
		}
	}

	private final class News extends Shown {
		private final List<FormattedCharSequence> lines;

		News(int width, String text) {
			super(width, 3 + 10 * Math.max(1, Look.font().split(words(text), width - 16).size()), text);
			lines = Look.font().split(words(text), width - 16);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			small(g, "\u2726", getX() + 2, getY() + 1, Look.GOLD);
			for (int i = 0; i < lines.size(); i++) g.text(Look.font(), lines.get(i), getX() + 13, getY() + 1 + i * 10, 0xFFC7D2E6, false);
		}
	}
}
