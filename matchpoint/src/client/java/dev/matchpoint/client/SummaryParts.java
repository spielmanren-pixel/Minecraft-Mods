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

	private final RecapInfo info;
	private final Recap recap;
	/** When the page opened. */
	private final double since;
	/** The real page, not the small picture of one: things light up under the mouse, and do something. */
	private final boolean live;
	/** What a click on someone does, or null. */
	Consumer<String> onPlayer;
	/** What a click on one of the rounds does, or null. */
	Consumer<Integer> onRound;
	/** What everyone is put in order by. Null for how the round went. */
	private Recap.Column by;

	SummaryParts(RecapInfo info, double since, boolean live) {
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
					all.add(new Title(width, "Round by round"));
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
				all.add(new Title(width, "Who killed whom"));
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
		return p.color != 0 && p.color != 0xFFFFFF ? p.color | 0xFF000000 : TONES[Math.floorMod(recap.people.indexOf(p), TONES.length)];
	}

	static int medal(int place) {
		return place == 1 ? Look.GOLD : place == 2 ? 0xFFC9D3E3 : place == 3 ? 0xFFE0A070 : Look.QUIET;
	}

	/** From 0 to 1, quickly at first. Both in thousandths of a second. */
	private float come(int after, int takes) {
		return Motion.out(Motion.since(since + after / 1000.0, takes / 1000.0));
	}

	private static net.minecraft.network.chat.MutableComponent words(String text) {
		return Component.literal(text);
	}

	private static void bar(GuiGraphicsExtractor g, float x, float y, float width, double done, int color) {
		Draw.round(g, x, y, width, 4, 2, 0xFF2B364C);
		float full = width * (float) Math.clamp(done, 0, 1);
		if (full > 0.5f) Draw.round(g, x, y, Math.max(4, full), 4, 2, color);
	}

	private static String item(String id) {
		return id == null || id.isEmpty() ? "bare hands" : Look.picture(id).getHoverName().getString();
	}

	private static void head(GuiGraphicsExtractor g, String id, float x, float y, float size) {
		if (size <= 1.05f) Look.face(g, id, x, y, Math.round(16 * size));
		else Look.item(g, Look.head(id), x, y, size);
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

		@Override
		protected void handleCursor(GuiGraphicsExtractor g) {
			if (takes(LEFT)) super.handleCursor(g);
		}

		boolean under() {
			return live && isHovered();
		}

		void card(GuiGraphicsExtractor g, float over, int tone, float strength) {
			Draw.round(g, getX(), getY(), width, height, 7, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over * 0.6f), tone, strength));
		}

		void hover(List<Component> lines) {
			Stage.tipNow(this, Look.words(lines));
		}
	}

	private final class Title extends Shown {
		Title(int width, String text) {
			super(width, 21, text);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Type.TITLE.at(g, Type.TITLE.cut(getMessage(), width), getX() + 1, getBottom() - 6, Look.TEXT);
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
			super(width, 122, "The best three");
			setMessage(words("Podium: " + String.join(", ", stands.stream().map(Stand::name).toList())));
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float each = Math.min(118, (width - 12) / 3f), middle = getX() + width / 2f;
			float[] at = {middle - each / 2, middle - each * 1.5f - 6, middle + each / 2 + 6};
			int n = Math.min(3, stands.size());
			// The third one comes first, so the winner is the last to show.
			for (int i = n - 1; i >= 0; i--) {
				double began = since + (n - 1 - i) * 0.26;
				float t = Motion.since(began, 0.5), up = Motion.out(t);
				if (up == 0) continue;
				Stand s = stands.get(i);
				int color = medal(i + 1);
				float full = i == 0 ? 42 : i == 1 ? 29 : 19, step = full * up, x = at[i], floor = getBottom(), top = floor - step, mid = x + each / 2;
				if (i == 0) Draw.glow(g, mid, top - 24, each * 0.8f, 52, Look.fade(Look.GOLD, 0.22f * up));
				Draw.round(g, x, top, each, step, 7, Look.mix(Look.WINDOW, color, 0.17f), Draw.TOP);
				Draw.round(g, x, top, each, Math.min(step, 9), 7, Look.mix(Look.WINDOW, color, 0.30f), Draw.TOP);
				if (step > 12) (i == 0 ? Type.HEAD : Type.TITLE).mid(g, String.valueOf(i + 1), mid, top + step / 2, each, color);
				// Heads land on it from above, a little too far first.
				float fall = Motion.back(Motion.since(began + 0.12, 0.38)), size = s.heads.size() == 1 ? 2.1f : Math.min(1.2f, (each - 4) / 17f / s.heads.size());
				float whole = Draw.alpha;
				Draw.alpha = whole * Math.clamp(fall * 1.6f, 0, 1);
				float heads = top - 27 - 16 * size - (1 - fall) * 16;
				for (int h = 0; h < s.heads.size(); h++) head(g, s.heads.get(h), mid + (h - s.heads.size() / 2f) * 17 * size + 0.5f * size, heads, size);
				Type.STRONG.mid(g, s.name, mid, top - 19, each - 4, s.own ? Look.GOOD : s.color);
				Type.SMALL.mid(g, s.under, mid, top - 8, each - 4, Look.QUIET);
				Draw.alpha = whole;
			}
		}
	}

	/** The whole tournament from left to right, with a line from everyone who won to whom they meet next. */
	private final class Tree extends Shown {
		private static final int BOX = 28;
		private final int stages, most;

		Tree(int width) {
			super(width, 0, "");
			stages = recap.ties.stream().mapToInt(t -> t.stage).max().orElse(0) + 1;
			most = (int) recap.ties.stream().filter(t -> t.stage == 0 && !t.third).count();
			boolean third = recap.ties.stream().anyMatch(t -> t.third);
			height = 6 + Math.max(most * (BOX + 6), third ? 2 * BOX + 36 : 0);
			setMessage(words("Tournament tree: " + String.join(", ", recap.ties.stream().filter(t -> !t.a.isEmpty() && !t.b.isEmpty()).map(t -> t.label + ", " + t.a + " against " + t.b).toList())));
		}

		private float middle(Recap.Tie t) {
			int in = Math.max(1, most >> t.stage), room = height - 6;
			return getY() + 3 + (t.third ? room / 2f + BOX + 20 : (t.number + 0.5f) * room / in);
		}

		private void name(GuiGraphicsExtractor g, String id, String name, int wins, boolean won, boolean lost, float x, float middle, float room) {
			boolean own = !id.isEmpty() && id.equals(info.me);
			if (!id.isEmpty()) head(g, id, x + 3, middle - 5.5f, 0.7f);
			int color = name.isEmpty() ? Look.FAINT : won ? Look.GOLD : lost ? Look.FAINT : own ? Look.GOOD : Look.TEXT;
			String number = wins > 0 || won ? String.valueOf(wins) : "";
			float wide = Type.STRONG.width(number);
			Type.STRONG.left(g, name.isEmpty() ? "?" : name, x + 17, middle, room - 25 - wide, color);
			Type.STRONG.right(g, number, x + room - 5, middle, 20, color);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float gap = 16, each = Math.min(160, (width - gap * (stages - 1)) / stages);
			for (Recap.Tie t : recap.ties) {
				float here = come(t.stage * 240, 350), whole = Draw.alpha;
				if (here == 0) continue;
				Draw.alpha = whole * here;
				float x = getX() + t.stage * (each + gap) - (1 - here) * 10, y = middle(t) - BOX / 2f;
				if (t.stage + 1 < stages && !t.third) {
					// To where whoever wins goes next.
					float to = getY() + 3 + (t.number / 2 + 0.5f) * (height - 6) / Math.max(1, most >> t.stage + 1), from = middle(t), half = x + each + gap / 2;
					int line = t.winner != 0 ? Look.mix(Look.WINDOW, Look.GOLD, 0.6f) : 0xFF344056;
					Draw.rect(g, x + each, from - 0.5f, gap / 2, 1, line);
					Draw.rect(g, half - 0.5f, Math.min(from, to) - 0.5f, 1, Math.abs(to - from) + 1, line);
					Draw.rect(g, half, to - 0.5f, gap / 2, 1, line);
				}
				// Whoever starts a stage later has no fight here.
				if (t.free && (t.a.isEmpty() || t.b.isEmpty())) {
					Type.BODY.left(g, t.a.isEmpty() ? t.b : t.a, x + 17, y + BOX / 2f, each - 22, Look.QUIET);
					Draw.rect(g, x + 2, y + BOX / 2f - 0.5f, 10, 1, 0xFF344056);
					Draw.alpha = whole;
					continue;
				}
				boolean mine = info.me.equals(t.idA) || info.me.equals(t.idB);
				if (t.next) Draw.shadow(g, x + 2, y + 2, each - 4, BOX - 4, 8, Look.fade(Look.accent(), 0.2f + 0.2f * Motion.wave(1.6)));
				Draw.round(g, x, y, each, BOX, 6, t.next ? Look.mix(Look.CARD, Look.accent(), 0.2f) : Look.CARD);
				if (t.next || mine) Draw.ring(g, x, y, each, BOX, 6, t.next ? Look.accent() : Look.fade(Look.GOOD, 0.6f));
				name(g, t.idA, t.a, t.winsA, t.winner == 1, t.winner == 2, x, y + 8.5f, each);
				name(g, t.idB, t.b, t.winsB, t.winner == 2, t.winner == 1, x, y + 19.5f, each);
				if (t.third || t.stage == stages - 1) Type.STRONG.mid(g, t.label, x + each / 2, y - 8, each, t.third ? medal(3) : Look.GOLD);
				Draw.alpha = whole;
				if (under() && g.mouseX() >= x && g.mouseX() < x + each && g.mouseY() >= y && g.mouseY() < y + BOX) {
					List<Component> lines = new ArrayList<>(List.of(words(t.label).withStyle(ChatFormatting.AQUA), words((t.a.isEmpty() ? "Someone" : t.a) + " against " + (t.b.isEmpty() ? "someone" : t.b))));
					if (t.winner != 0) lines.add(words((t.winner == 1 ? t.a : t.b) + (t.free ? " went on without a fight" : " won")).withStyle(ChatFormatting.GOLD));
					else if (t.next) lines.add(words("Up next").withStyle(ChatFormatting.GREEN));
					hover(lines);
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
		/** When it was put in another order, so everyone slides to their new place. */
		double sorted = -10;
		List<Recap.Person> before = recap.people;

		Table(int width) {
			this.width = width;
			int room = width - Math.min(130, Math.max(90, width / 4));
			for (Recap.Column column : info.columns) {
				if (column == null || column == Recap.Column.SCORE && recap.people.stream().allMatch(p -> p.score == null || p.score.isEmpty())) continue;
				float needs = Type.SMALL.width(head(column));
				for (Recap.Person p : recap.people) needs = Math.max(needs, Type.STRONG.width(text(column, p)));
				int takes = (int) Math.ceil(Math.min(needs, 92)) + 12;
				if (takes > room) continue;
				room -= takes;
				columns.add(column);
				wide.add(takes);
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
			before = order;
			order = by == null ? recap.people : recap.people.stream().sorted(Comparator.comparingDouble((Recap.Person p) -> -by.value(p))).toList();
		}
	}

	/** What each number is. A click puts everyone in order by it. */
	private final class Head extends Shown {
		private final Table table;

		Head(Table table) {
			super(table.width, 14, "Numbers: " + String.join(", ", table.columns.stream().map(c -> c.label).toList()));
			this.table = table;
		}

		private int at(double x) {
			int end = getRight() - 6;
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
			table.sorted = Motion.now();
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int end = getRight() - 6, on = under() ? at(g.mouseX()) : -1;
			for (int i = table.columns.size() - 1; i >= 0; i--) {
				Recap.Column column = table.columns.get(i);
				Type.SMALL.right(g, table.head(column), end, getY() + 6, table.wide.get(i) - 6, by == column || on == i ? Look.accent() : Look.QUIET);
				end -= table.wide.get(i);
			}
			if (on >= 0) Stage.tip(table.columns.get(on), table.columns.get(on).label);
		}
	}

	private final class Line extends Shown {
		private static final int HIGH = 22;
		private final Table table;
		private final int row;

		Line(Table table, int row) {
			super(table.width, HIGH, "");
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
			float here = come(160 + row * 55, 260), whole = Draw.alpha;
			if (here == 0) return;
			Recap.Person p = table.order.get(row);
			boolean own = p.id.equals(info.me);
			float slide = (table.before.indexOf(p) - row) * (HIGH + 2) * (1 - Motion.out(Motion.since(table.sorted, 0.35)));
			float x = getX() + (1 - here) * 14, y = getY() + slide, middle = y + HIGH / 2f;
			int end = getRight() - 6, tone = color(p);
			Draw.alpha = whole * here;
			Draw.round(g, x, y, width, HIGH, 5, Look.mix(own ? Look.mix(Look.CARD, Look.GOOD, 0.2f) : Look.CARD, Look.CARD_OVER, live && onPlayer != null ? over : 0));
			Draw.round(g, x, y + 5, 2, HIGH - 10, 1, tone);
			if (p.place > 0) Type.TITLE.mid(g, String.valueOf(p.place), x + 14, middle, 20, medal(p.place));
			else if (p.won) Type.TITLE.icon(g, Glyph.TROPHY, x + 14, middle, Look.GOLD);
			head(g, p.id, x + 25, middle - 8, 1);
			for (int i = table.columns.size() - 1; i >= 0; i--) {
				Recap.Column column = table.columns.get(i);
				Type.STRONG.right(g, table.text(column, p), end, middle, table.wide.get(i) - 6, table.best.get(i).equals(p.id) ? Look.GOLD : column == by || column == Recap.Column.SCORE ? Look.TEXT : 0xFFB3BFD2);
				end -= table.wide.get(i);
			}
			Type.STRONG.left(g, p.name, x + 46, middle, Math.max(20, end - x - 50), own ? Look.GOOD : p.won ? Look.TEXT : 0xFFD0D9E8);
			Draw.alpha = whole;
			if (under() && g.mouseX() < end) {
				List<Component> lines = about(p);
				if (lines.size() > 1) hover(lines);
			}
		}
	}

	/** What the line about someone doesn't say yet. */
	private List<Component> about(Recap.Person p) {
		List<Component> lines = new ArrayList<>();
		lines.add(words(p.name + (p.side.isEmpty() ? "" : "  (" + p.side + ")")).withStyle(st -> st.withColor(color(p) & 0xFFFFFF)));
		if (p.weapon != null && !p.weapon.isEmpty()) lines.add(words("Used most: ").withStyle(ChatFormatting.GRAY).append(words(item(p.weapon)).withStyle(ChatFormatting.WHITE)));
		for (Recap.Award a : info.awards) if (a.id.equals(p.id)) lines.add(words("\u2605 " + a.title).withStyle(ChatFormatting.LIGHT_PURPLE));
		return lines;
	}

	// How it went

	/** A line for everyone, as long as they were in it, with a mark for everything that happened to them. */
	private final class Lanes extends Shown {
		private static final int EACH = 16, MOST = 12;
		private final List<Recap.Person> people = recap.people.subList(0, Math.min(MOST, recap.people.size()));
		private final int names;

		Lanes(int width) {
			super(width, 10 + Math.min(MOST, recap.people.size()) * EACH + 16, "");
			setMessage(words(recap.downs.size() + (recap.downs.size() == 1 ? " player died" : " deaths") + " in " + Recap.time(recap.seconds)));
			float most = 30;
			for (Recap.Person p : people) most = Math.max(most, Type.BODY.width(p.name));
			names = (int) Math.min(most, width / 4f) + 18;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, 0, 0, 0);
			float from = getX() + names, to = getRight() - 18, top = getY() + 7, total = Math.max(1, recap.seconds), floor = top + people.size() * EACH;
			float done = come(150, 1100);
			int every = total <= 60 ? 15 : total <= 150 ? 30 : total <= 420 ? 60 : total <= 1200 ? 180 : 300;
			for (int t = 0; t <= total; t += every) {
				float x = from + (to - from) * t / total;
				Draw.rect(g, x, top, 0.5f, floor - top, 0xFF2A3345);
				if (t == 0 || x < to - 22) Type.SMALL.mid(g, Recap.time(t), x, floor + 7, 40, Look.FAINT);
			}
			Type.SMALL.mid(g, Recap.time((int) total), to, floor + 7, 40, Look.QUIET);
			Recap.Down near = null;
			float nearest = 6, now = from + (to - from) * done;
			for (int i = 0; i < people.size(); i++) {
				Recap.Person p = people.get(i);
				float y = top + i * EACH + EACH / 2f;
				int tone = color(p);
				Type.BODY.left(g, p.name, getX() + 9, y, names - 16, p.id.equals(info.me) ? Look.GOOD : p.won ? Look.TEXT : Look.QUIET);
				Draw.round(g, from, y - 1.5f, to - from, 3, 1.5f, 0xFF232C3D);
				float end = Math.min(now, from + (to - from) * Math.min(total, p.alive) / total);
				if (end > from + 3) Draw.round(g, from, y - 1.5f, end - from, 3, 1.5f, Look.mix(Look.CARD, tone, 0.8f));
				if (p.won && done > 0.97f) Type.SMALL.icon(g, Glyph.TROPHY, to + 9, y, Look.GOLD);
				for (Recap.Down d : recap.downs) {
					float x = from + (to - from) * Math.min(total, d.at) / total;
					if (x > now) continue;
					boolean lost = d.who.equals(p.id), got = d.by.equals(p.id);
					if (!lost && !got) continue;
					float pop = Math.clamp((now - x) / 14, 0, 1), r = 3.6f * (done >= 1 ? 1 : Motion.back(pop));
					int color = got && !lost ? Look.GOOD : d.last ? Look.BAD : 0xFFFFA95E;
					if (got && !lost) Draw.circle(g, x, y, r * 0.85f, color);
					else {
						Draw.circle(g, x, y, r + 1.2f, Look.CARD);
						Type.SMALL.icon(g, Glyph.X, x, y, color);
					}
					if (under() && Math.abs(g.mouseY() - y) <= EACH / 2f && Math.abs(g.mouseX() - x) < nearest) {
						nearest = Math.abs(g.mouseX() - x);
						near = d;
					}
				}
			}
			if (near != null) {
				Recap.Person who = recap.of(near.who), by = recap.of(near.by);
				String text = who == null ? "Someone died" : by == null ? who.name + " died on their own" : by.name + " killed " + who.name;
				List<Component> lines = new ArrayList<>(List.of(words(text), words("At " + Recap.time(near.at) + (by == null ? "" : ", with " + item(near.with))).withStyle(ChatFormatting.GRAY)));
				if (near.last) lines.add(words("They were out after this").withStyle(ChatFormatting.RED));
				hover(lines);
			}
		}
	}

	/** Everyone's score after every round, as lines that climb. */
	private final class Graph extends Shown {
		private final List<Recap.Person> people = recap.people.subList(0, Math.min(TONES.length, recap.people.size()));
		private final int most, names;

		Graph(int width) {
			super(width, 128, "");
			setMessage(words("Scores: " + String.join(", ", people.stream().map(p -> p.name + " " + p.total).toList())));
			int top = 1;
			float wide = 30;
			for (Recap.Person p : people) {
				for (int n : p.path) top = Math.max(top, n);
				wide = Math.max(wide, Type.STRONG.width(p.name + " " + p.total));
			}
			most = top;
			names = (int) Math.min(wide, width / 4f) + 16;
		}

		private float at(Recap.Person p, int round) {
			return round == 0 || p.path.isEmpty() ? 0 : p.path.get(Math.min(round, p.path.size()) - 1);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, 0, 0, 0);
			float from = getX() + 22, to = getRight() - names, top = getY() + 12, floor = getBottom() - 19;
			int rounds = recap.rounds.size(), every = Math.max(1, (int) Math.ceil(most / 5.0));
			for (int n = 0; n <= most; n += every) {
				float y = floor - (floor - top) * n / most;
				Draw.rect(g, from, y, to - from, 0.5f, n == 0 ? 0xFF3A4863 : 0xFF263045);
				Type.SMALL.right(g, String.valueOf(n), from - 6, y, 16, Look.FAINT);
			}
			int skip = Math.max(1, (int) Math.ceil(rounds * 16.0 / Math.max(1, to - from)));
			for (int r = 1; r <= rounds; r++) if (r % skip == 0 || r == rounds) Type.SMALL.mid(g, String.valueOf(r), from + (to - from) * r / rounds, floor + 9, 20, Look.FAINT);
			float done = Motion.smooth(Motion.since(since + 0.15, 1.3)) * rounds;
			List<float[]> ends = new ArrayList<>();
			// Worst first, so the winner's line is on top.
			for (int i = people.size() - 1; i >= 0; i--) {
				Recap.Person p = people.get(i);
				int tone = color(p);
				// Lines that lie on each other are drawn next to each other.
				float aside = people.subList(0, i).stream().filter(o -> o.path.equals(p.path)).count() * 1.5f, thick = p.id.equals(info.me) || i == 0 ? 2.4f : 1.6f;
				for (int r = 0; r < rounds && r < done; r++) {
					float part = Math.min(1, done - r), a = at(p, r), b = a + (at(p, r + 1) - a) * part;
					float xa = from + (to - from) * r / rounds, xb = from + (to - from) * (r + part) / rounds;
					Draw.line(g, xa, floor - (floor - top) * a / most - aside, xb, floor - (floor - top) * b / most - aside, thick * Type.scale / 2, tone);
				}
				for (int r = 1; r <= rounds && r <= done; r++) if (at(p, r) > at(p, r - 1)) {
					float x = from + (to - from) * r / rounds, y = floor - (floor - top) * at(p, r) / most - aside;
					Draw.circle(g, x, y, 3, Look.CARD);
					Draw.circle(g, x, y, 2.2f, tone);
				}
				ends.add(new float[] {i, floor - (floor - top) * at(p, rounds) / most});
			}
			float shown = come(1300, 300);
			if (shown > 0) {
				// Names that would lie on each other move apart.
				ends.sort(Comparator.comparingDouble((float[] e) -> e[1]).thenComparingDouble(e -> e[0]));
				float next = top - 4, room = floor + 10 - next, needs = Math.min(11, room / Math.max(1, ends.size())), whole = Draw.alpha;
				Draw.alpha = whole * shown;
				for (int i = 0; i < ends.size(); i++) {
					float y = Math.max(next, Math.min(ends.get(i)[1], floor + 6 - (ends.size() - 1 - i) * needs));
					Recap.Person p = people.get((int) ends.get(i)[0]);
					Type.STRONG.left(g, p.name + " " + p.total, to + 8, y, names - 12, color(p));
					next = y + needs;
				}
				Draw.alpha = whole;
			}
			if (under() && g.mouseX() >= from && g.mouseX() <= to) {
				int r = Math.clamp(Math.round((g.mouseX() - from) / Math.max(1, to - from) * rounds), 1, rounds);
				float x = from + (to - from) * r / rounds;
				Draw.rect(g, x, top, 0.5f, floor - top, 0x80FFFFFF);
				Recap.Played round = recap.rounds.get(r - 1);
				List<Component> lines = new ArrayList<>(List.of(words("After round " + r), words(round.goal + (round.map.isEmpty() ? "" : " on " + round.map)).withStyle(ChatFormatting.GRAY)));
				people.stream().sorted(Comparator.comparingDouble(p -> -at(p, r))).limit(5).forEach(p -> lines.add(words((int) at(p, r) + "  " + p.name).withStyle(st -> st.withColor(color(p) & 0xFFFFFF))));
				hover(lines);
			}
		}
	}

	private final class Played extends Shown {
		private final Recap.Played round;

		Played(int width, Recap.Played round) {
			super(width, 24, "Round " + round.number + ": " + round.goal + ", " + (round.winner.isEmpty() ? "a draw" : round.winner));
			this.round = round;
			if (live && onRound != null && info.ids.contains(round.id)) tip("Click to see that round");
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
			float here = come(200 + round.number * 45, 260), whole = Draw.alpha, middle = getY() + height / 2f, x = getX() + (1 - here) * 12;
			if (here == 0) return;
			Draw.alpha = whole * here;
			Draw.round(g, x, getY(), width, height, 5, Look.mix(Look.CARD, Look.CARD_OVER, takes(LEFT) ? over : 0));
			Object place = Scenery.place(round.map, round.goal);
			if (place != null) {
				Scenery.still(g, place, x, getY(), 44, height);
				Draw.side(g, x, getY(), 45, height, Look.mix(Look.CARD, Look.CARD_OVER, takes(LEFT) ? over : 0), false);
				Draw.cut(g, x, getY(), 44, height, 5, Look.WINDOW, Draw.LEFT);
			}
			Type.STRONG.mid(g, String.valueOf(round.number), x + 12, middle, 20, Look.TEXT);
			Look.item(g, Look.picture(round.icon == null || round.icon.isEmpty() ? "compass" : round.icon), x + 44, middle - 8, 1);
			String time = Recap.time(round.seconds);
			Type.SMALL.right(g, time, getRight() - 9, middle, 40, Look.FAINT);
			String winner = round.winner == null || round.winner.isEmpty() ? "A draw" : round.winner;
			float end = getRight() - 17 - Type.SMALL.width(time), third = Math.min(width / 3f, Type.STRONG.width(winner) + 2);
			Type.STRONG.right(g, winner, end, middle, third, round.winner == null || round.winner.isEmpty() ? Look.QUIET : Look.GOLD);
			Type.BODY.left(g, round.goal + (round.map.isEmpty() ? "" : ", " + round.map), x + 66, middle, end - third - x - 74, Look.TEXT);
			Draw.alpha = whole;
		}
	}

	// About whoever looks

	private final class You extends Shown {
		private final Recap.Person me;

		You(int width, Recap.Person me) {
			super(width, me.points > 0 ? 106 : 74, "");
			this.me = me;
			setMessage(words(title() + ". " + me.kills + " kills, " + me.deaths + " deaths, " + Recap.Column.DAMAGE.text(me) + " hearts of damage"));
		}

		private String title() {
			return me.won ? recap.whole ? "You won the match!" : "You won!" : me.place > 0 ? "You came " + ordinal(me.place) + " of " + recap.people.size() : "Next time!";
		}

		/** A number that counts up to what it is. */
		private void number(GuiGraphicsExtractor g, float x, float room, double value, String text, String label, double now, double usual) {
			float t = come(250, 700);
			String shown = t >= 1 ? text : String.valueOf((int) Math.floor(value * t));
			float base = getY() + 48;
			Type.HEAD.at(g, shown, x, base, Look.TEXT);
			if (t >= 1 && usual >= 0 && !recap.whole && Math.abs(now - usual) >= 0.5) Type.BODY.icon(g, now > usual ? Glyph.TRENDING_UP : Glyph.TRENDING_DOWN, x + Type.HEAD.width(shown) + 9, base - 6, now > usual ? Look.GOOD : Look.FAINT);
			Type.SMALL.at(g, Type.SMALL.cut(label, room - 4), x, base + 12, Look.QUIET);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int tone = me.won ? Look.GOLD : Look.accent();
			card(g, over, tone, 0.10f);
			Draw.only(g, getX(), getY(), width, height);
			Draw.glow(g, getX() + 16, getY(), width * 0.6f, 60, Look.fade(tone, 0.16f));
			g.disableScissor();
			Draw.cut(g, getX(), getY(), width, height, 7, Look.WINDOW, Draw.TOP_LEFT);
			head(g, me.id, getX() + 9, getY() + 8, 1);
			Type.TITLE.left(g, title(), getX() + 31, getY() + 16, width - 40, me.won ? Look.GOLD : Look.TEXT);
			float third = (width - 18) / 3f, x = getX() + 10;
			number(g, x, third, me.kills, String.valueOf(me.kills), me.kills == 1 ? "kill" : "kills", me.kills, me.usualKills);
			number(g, x + third, third, me.deaths, String.valueOf(me.deaths), me.deaths == 1 ? "death" : "deaths", 0, -1);
			number(g, x + third * 2, third, me.dealt / 2, Recap.Column.DAMAGE.text(me), "damage", me.dealt / 2, me.usualDamage);
			if (me.points > 0) {
				int now = me.before + Math.round(me.points * Motion.smooth(Motion.since(since + 0.7, 1.4))), level = Stats.levelAt(now), from = Stats.needed(level), to = Stats.needed(level + 1);
				boolean up = level > Stats.levelAt(me.before);
				Type.STRONG.at(g, "Level " + level + (up ? ", level up!" : ""), x, getY() + 83, up ? Look.GOLD : Look.TEXT);
				Type.STRONG.right(g, "+" + (now - me.before), getRight() - 10, getY() + 80, 60, Look.GOOD);
				bar(g, x, getY() + 91, width - 20, (now - from) / (double) Math.max(1, to - from), up ? Look.GOLD : Look.accent());
			}
			if (under()) {
				List<Component> lines = new ArrayList<>(about(me));
				lines.removeFirst();
				if (me.usualKills >= 0) lines.add(words(String.format(Locale.ROOT, "Usually %.1f kills and %.0f damage", me.usualKills, me.usualDamage)).withStyle(ChatFormatting.GRAY));
				if (!lines.isEmpty()) hover(lines);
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
			super(width, 34, award.title + ": " + award.who + ", " + award.why);
			this.award = award;
			this.number = number;
			icon = Look.picture(award.icon);
			if (live && Type.SMALL.width(award.why) > width - 44) tip(award.why);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			double began = since + 0.5 + number * 0.16;
			float here = Motion.out(Motion.since(began, 0.32)), whole = Draw.alpha;
			if (here == 0) return;
			boolean own = award.id.equals(info.me);
			int tone = own ? Look.GOOD : award.silly ? Look.PINK : Look.GOLD;
			float x = getX() + (1 - here) * 18;
			Draw.alpha = whole * here;
			Draw.round(g, x, getY(), width, height, 7, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over * 0.6f), tone, own ? 0.16f : 0.06f));
			Draw.round(g, x + 6, getY() + 6, 22, 22, 6, Look.mix(Look.DEEP, tone, 0.22f));
			float pop = Motion.back(Motion.since(began + 0.1, 0.35));
			Look.item(g, icon, x + 17 - 8 * pop, getY() + 17 - 8 * pop, pop);
			// Light runs over it when it lands.
			float shine = Motion.since(began + 0.15, 0.6);
			if (shine > 0 && shine < 1) {
				Draw.only(g, x, getY() + 1, width, height - 2);
				Draw.shine(g, x - 50 + (width + 100) * shine - 25, getY(), 50, height, 0x38FFFFFF);
				g.disableScissor();
			}
			float room = width - 44, name = Math.min(Type.STRONG.width(award.who), room / 2);
			Type.STRONG.left(g, award.title, x + 35, getY() + 12.5f, room - name - 6, tone);
			Type.STRONG.right(g, award.who, x + width - 9, getY() + 12.5f, name + 1, Look.TEXT);
			Type.SMALL.at(g, Type.SMALL.cut(award.why, room), x + 35, getY() + 27, Look.QUIET);
			Draw.alpha = whole;
		}
	}

	private final class Moment extends Shown {
		private final List<FormattedCharSequence> lines;

		Moment(int width) {
			super(width, 24 + 11 * Math.min(3, Type.BODY.lines(recap.moment, width - 46).size()), "Best moment: " + recap.star + ", " + recap.moment);
			lines = Type.BODY.lines(recap.moment, width - 46);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float here = come(650, 300), whole = Draw.alpha;
			Draw.alpha = whole * here;
			card(g, over, Look.PINK, 0.12f);
			Draw.round(g, getX() + 6, getY() + (height - 22) / 2f, 22, 22, 11, Look.fade(Look.PINK, 0.22f));
			Type.TITLE.icon(g, Glyph.PLAY, getX() + 17.5f, getY() + height / 2f, Look.PINK);
			Type.STRONG.left(g, recap.star, getX() + 36, getY() + 11.5f, width - 42, Look.PINK);
			for (int i = 0; i < Math.min(3, lines.size()); i++) Type.BODY.at(g, lines.get(i), getX() + 36, getY() + 26 + i * 11, Look.TEXT);
			Draw.alpha = whole;
		}
	}

	private final class Versus extends Shown {
		private final Recap.Duel duel;

		Versus(int width, Recap.Duel duel) {
			super(width, 30, duel.a().name + " " + duel.won() + ", " + duel.b().name + " " + duel.lost());
			this.duel = duel;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			card(g, over, 0, 0);
			String score = duel.won() + " : " + duel.lost();
			float middle = getX() + width / 2f, half = Type.TITLE.width(score) / 2 + 6, room = width / 2f - half - 28, y = getY() + 12;
			Type.TITLE.mid(g, score, middle, y, half * 2, Look.TEXT);
			head(g, duel.a().id, getX() + 6, y - 7, 0.9f);
			head(g, duel.b().id, getRight() - 20, y - 7, 0.9f);
			Type.STRONG.left(g, duel.a().name, getX() + 25, y, room, color(duel.a()));
			Type.STRONG.right(g, duel.b().name, getRight() - 25, y, room, color(duel.b()));
			float from = getX() + 7, all = width - 14, split = all * Motion.mix(0.5f, duel.won() / (float) Math.max(1, duel.won() + duel.lost()), come(400, 600));
			Draw.round(g, from, getBottom() - 6, all, 3, 1.5f, color(duel.b()));
			if (split > 1) Draw.round(g, from, getBottom() - 6, split, 3, 1.5f, color(duel.a()));
		}
	}

	private final class Team extends Shown {
		private final Recap.Side side;
		private final float most;

		Team(int width, Recap.Side side, float most) {
			super(width, 30, side.name + ": " + side.kills + " kills");
			this.side = side;
			this.most = most;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			int tone = side.color | 0xFF000000;
			card(g, over, tone, 0.06f);
			String text = side.kills + (side.kills == 1 ? " kill, " : " kills, ") + Math.round(side.dealt / 2) + " damage";
			float x = getX() + 9, room = width - 26 - Type.SMALL.width(text);
			if (side.won) Type.BODY.icon(g, Glyph.TROPHY, x + 5, getY() + 11.5f, Look.GOLD);
			Type.STRONG.left(g, side.name, x + (side.won ? 14 : 0), getY() + 11.5f, room, tone);
			Type.SMALL.right(g, text, getRight() - 9, getY() + 11.5f, width, Look.QUIET);
			bar(g, x, getY() + 20, width - 18, most == 0 ? 0 : side.dealt / most * come(300, 700), tone);
		}
	}

	private final class News extends Shown {
		private final List<FormattedCharSequence> lines;

		News(int width, String text) {
			super(width, 5 + 11 * Math.max(1, Type.BODY.lines(text, width - 24).size()), text);
			lines = Type.BODY.lines(text, width - 24);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Type.BODY.icon(g, Glyph.SPARKLES, getX() + 9, getY() + 8, Look.GOLD);
			for (int i = 0; i < lines.size(); i++) Type.BODY.at(g, lines.get(i), getX() + 20, getY() + 11 + i * 11, 0xFFC7D2E6);
		}
	}
}
