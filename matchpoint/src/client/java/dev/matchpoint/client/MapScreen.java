package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.Hints;
import dev.matchpoint.OwnMaps;
import dev.matchpoint.Place;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Every map with its picture: to choose one, or for everyone to vote on. */
final class MapScreen extends Stage {
	private static final int BAR = 36, GAP = 6;
	/** How wide and high the pictures are, compared to each other. */
	private static final int WIDE = 16, TALL = 10;

	/** What's chosen now, and what to do with another one. Null in a vote. */
	private final Supplier<Settings> settings;
	private final Consumer<Place> choose;
	private final Runnable changed;
	/** The one that's shown big: whatever the mouse was on last. */
	private Place shown;
	private Scroller scroll;
	private double scrolled = -1;
	private int x0, y0, wide, high, side;

	/** @param changed when which maps can come up by themselves was changed */
	MapScreen(Screen parent, Supplier<Settings> settings, Consumer<Place> choose, Runnable changed) {
		super(parent, Component.literal("Choose a map"));
		this.settings = settings;
		this.choose = choose;
		this.changed = changed;
		shown = Scenery.any(settings.get().map) ? of(ArenaMap.BUILT.getFirst()) : settings.get().place();
	}

	private MapScreen() {
		super(null, Component.literal("Vote for the next map"));
		settings = null;
		choose = null;
		changed = null;
	}

	// Voting

	/** There was a vote page already for the vote that's on, so it doesn't come back when someone closed it. */
	private static boolean offered;
	private static long until, began, popped;

	/** The server said how a vote stands, or that there's none. */
	static void voting(State.MapVote vote) {
		Minecraft client = Minecraft.getInstance();
		if (vote == null || vote.maps.isEmpty()) {
			offered = false;
			began = 0;
			if (client.gui.screen() instanceof MapScreen screen && screen.voting()) screen.leave();
			return;
		}
		long now = System.currentTimeMillis();
		until = now + vote.seconds * 1000L;
		if (began == 0) began = now;
		if (!vote.asked && (offered || !vote.alone || !vote.canVote) || client.gui.screen() != null) return;
		offered = true;
		popped = vote.asked ? 0 : now;
		client.gui.setScreen(new MapScreen());
	}

	static State.MapVote vote() {
		State.MapVote vote = MatchpointClient.state.vote;
		return vote == null || vote.maps.isEmpty() ? null : vote;
	}

	private boolean voting() {
		return choose == null;
	}

	private static Place of(ArenaMap map) {
		return new Place(map, "");
	}

	/** Someone saved, renamed or deleted one. */
	void came() {
		if (!voting()) again();
	}

	// The page

	@Override
	void build() {
		if (voting()) {
			buildVote();
			return;
		}
		int around = height < 270 ? 8 : 24;
		wide = Math.min(width - around, 780);
		high = Math.min(height - around, 470);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		boolean big = wide >= 400;
		side = big ? Math.clamp(wide * 2 / 5, 150, 280) : 0;
		int each = Math.min(104, (wide - 200) / 3);
		// In a small window each button is only as wide as its name.
		boolean small = each < 90;
		int x = x0 + wide - 38 - GAP * 2;
		for (ArenaMap map : List.of(ArenaMap.RANDOM, ArenaMap.VOTE, ArenaMap.MY_WORLD)) x -= small ? (int) Type.STRONG.width(map.label) + 13 : each;
		int free = x - x0 - 20;
		addRenderableWidget(new Still.Words(x0 + 14, y0 + 10, free, 20, free < 110 ? Component.literal("Maps") : title, Look.TEXT).type(Type.HEAD));
		addRenderableWidget(Flat.builder("Back", b -> onClose()).bounds(x0 + wide - 32, y0 + 10, 20, 20).icon(Glyph.X).alone().quiet().tip("Back (Esc)").build());
		// The three that aren't a map of their own.
		for (ArenaMap map : List.of(ArenaMap.RANDOM, ArenaMap.VOTE, ArenaMap.MY_WORLD)) {
			Flat button = addRenderableWidget(Flat.builder(map.label, b -> pick(of(map))).bounds(x, y0 + 10, small ? (int) Type.STRONG.width(map.label) + 13 : each, 20).icon(small ? null : map == ArenaMap.RANDOM ? "blaze_powder" : map == ArenaMap.VOTE ? "paper" : "grass_block").tip(Hints.value(map)).build());
			button.chosen = settings.get().map == map;
			x += (small ? (int) Type.STRONG.width(map.label) + 13 : each) + GAP;
		}
		int top = y0 + 38, room = wide - 28 - (big ? side + 10 : 0) - Scroller.BAR, columns = Math.max(2, room / 106), card = (room - (columns - 1) * GAP) / columns;
		GridLayout grid = new GridLayout().spacing(GAP);
		GridLayout.RowHelper rows = grid.createRowHelper(columns);
		// The ones people built themselves come first.
		List<Place> all = new ArrayList<>(MatchpointClient.maps.stream().map(m -> new Place(ArenaMap.OWN, m.name)).toList());
		for (ArenaMap map : ArenaMap.BUILT) all.add(of(map));
		for (Place map : all) rows.addChild(new Card(map, card, card * TALL / WIDE));
		scroll = addRenderableWidget(new Scroller(grid, x0 + 14, top, room + Scroller.BAR + 3, high - 38 - BAR));
		if (big) addRenderableWidget(new Preview(side, Math.min(high - 38 - BAR + 2, side * 5 / 6 + 34))).setPosition(x0 + wide - side - 14, top);
		int out = settings.get().mapsOut.size() + settings.get().ownOut.size();
		Flat back = addRenderableWidget(Flat.builder(out == 0 ? "All maps included" : out + " left out. Add all", b -> {
			settings.get().mapsOut.clear();
			settings.get().ownOut.clear();
			changed.run();
			again();
		}).bounds(x0 + 12, y0 + high - BAR + 8, Math.min(220, wide / 2), 20).icon("ender_pearl").tip("For votes and random maps").build());
		back.active = out > 0;
		addRenderableWidget(Flat.builder("Save a new map", b -> minecraft.gui.setScreen(new MapSheet(this, null, settings, changed))).bounds(x0 + wide - 12 - 120, y0 + high - BAR + 8, 120, 20).icon("crafting_table").build());
		if (scrolled >= 0) scroll.jump(scrolled);
		else {
			// The chosen one is in view, and they all come in from below.
			int at = all.indexOf(settings.get().place());
			if (at >= 0) scroll.jump(at / columns * (card * TALL / WIDE + GAP) - 40);
			scroll.come(1);
		}
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		if (voting()) return;
		Look.window(g, x0, y0, wide, high);
	}

	/** As big as they can be: every map of the vote next to each other, with nothing else around them. */
	private void buildVote() {
		State.MapVote vote = vote();
		if (vote == null) return;
		List<Place> maps = vote.maps.stream().map(Place::read).toList();
		// In a small window the names are on the pictures, or neither would be big enough.
		int under = height < 270 ? 0 : VoteCard.UNDER;
		int n = maps.size(), room = Math.min(width - 28, 860), space = height - (under == 0 ? 72 : 92), columns = 1, best = 0;
		for (int c = 1; c <= Math.min(5, n); c++) {
			int lines = Math.ceilDiv(n, c), w = Math.min((room - (c - 1) * 10) / c, (((space - (lines - 1) * 10) / lines) - under) * WIDE / TALL);
			if (w > best) {
				best = w;
				columns = c;
			}
		}
		int card = Math.clamp(best, 44, 250);
		int tall = card * TALL / WIDE + under, lines = Math.ceilDiv(n, columns);
		wide = columns * card + (columns - 1) * 10;
		int whole = 52 + lines * tall + (lines - 1) * 10;
		x0 = (width - wide) / 2;
		y0 = Math.max(6, (height - whole) / 2 - 6);
		int fits = card;
		Type name = maps.stream().allMatch(m -> Type.TITLE.width(m.label()) <= fits - 18) ? Type.TITLE : Type.STRONG;
		addRenderableWidget(new VoteTop(Math.min(width, Math.max(wide, 260)), 44)).setPosition((width - Math.min(width, Math.max(wide, 260))) / 2, y0);
		for (int i = 0; i < n; i++) {
			int line = i / columns, here = Math.min(columns, n - line * columns);
			addRenderableWidget(new VoteCard(maps.get(i), i, card, tall, under, name)).setPosition((width - here * card - (here - 1) * 10) / 2 + i % columns * (card + 10), y0 + 52 + line * (tall + 10));
		}
	}

	private void again() {
		scrolled = scroll == null ? 0 : scroll.getScrollAmount();
		rebuildWidgets();
	}

	private void pick(Place map) {
		onClose();
		choose.accept(map);
	}

	/** Whether a map can come up in votes and surprises. */
	private void mix(Place map) {
		if (map.map() == ArenaMap.OWN) {
			if (!settings.get().ownOut.remove(map.own())) settings.get().ownOut.add(map.own());
		} else if (!settings.get().mapsOut.remove(map.map())) settings.get().mapsOut.add(map.map());
		changed.run();
		again();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// It just popped up under someone's mouse, so a click that was meant for the game isn't a vote.
		if (voting() && System.currentTimeMillis() - popped < 450) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Number keys vote, the way they'd pick something from the hotbar.
		int number = event.key() - InputConstants.KEY_1;
		if (voting() && System.currentTimeMillis() - popped < 250) return true;
		if (voting() && vote() != null && number >= 0 && number < Math.min(9, vote().maps.size())) {
			cast(number);
			return true;
		}
		if (voting() && minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	private static void cast(int index) {
		MatchpointClient.send("vote", String.valueOf(index));
	}

	/** Its name on the picture, on a shade that comes up from below. */
	private static void caption(GuiGraphicsExtractor g, String text, Type type, float x, float bottom, float w, int color) {
		Draw.down(g, x, bottom - type.size - 16, w, type.size + 16, 0x000A0B0D, 0xE00A0B0D);
		Type fits = type.fit(text, w - 14);
		fits.at(g, fits.cut(text, w - 14), x + 7, bottom - 7, color);
	}

	/** One map to choose. */
	private final class Card extends Piece {
		private final Place map;
		private final Motion.Glide dark;
		/** The mouse is on the tick in the corner. */
		private boolean onTick;

		Card(Place map, int width, int height) {
			super(width, height, Component.literal(map.label()));
			this.map = map;
			dark = Motion.kept("map " + map.key(), 0.2);
		}

		@Override
		boolean takes(int button) {
			return button == LEFT || button == RIGHT;
		}

		private boolean out() {
			return map.map() == ArenaMap.OWN ? settings.get().ownOut.contains(map.own()) : settings.get().mapsOut.contains(map.map());
		}

		@Override
		void press(int button) {
			if (button == RIGHT && map.map() == ArenaMap.OWN) {
				OwnMaps.Shown own = MatchpointClient.maps.stream().filter(m -> m.name.equals(map.own())).findFirst().orElse(null);
				if (own != null) minecraft.gui.setScreen(new MapSheet(MapScreen.this, own, settings, changed));
			} else if (button == RIGHT || onTick) mix(map);
			else pick(map);
		}

		@Override
		float round() {
			return 7;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			if (isHovered() || isFocused()) shown = map;
			boolean chosen = settings.get().place().equals(map);
			onTick = isHovered() && g.mouseX() >= getRight() - 18 && g.mouseY() < getY() + 18;
			Scenery.still(g, map, getX(), getY(), width, height, 1.02f + 0.08f * over);
			float gone = dark.to(out() ? 1 : 0);
			if (gone > 0) Draw.rect(g, getX(), getY(), width, height, Look.fade(0x0C1018, 0.68f * gone));
			caption(g, map.label(), Type.STRONG, getX(), getBottom(), width, chosen ? Look.mix(Look.GOOD, 0xFFFFFFFF, 0.3f) : Look.mix(0xFFFFFFFF, Look.QUIET, gone));
			Draw.cut(g, getX(), getY(), width, height, Look.ROUND, Look.WINDOW, Draw.ALL);
			if (chosen) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, 3, Look.GOOD);
			else if (over > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, 2, Look.fade(Look.accent(), over));
			// The tick: whether it can come up by itself.
			if (!out() && over == 0) return;
			float seen = out() ? 1 : over;
			Draw.round(g, getRight() - 17, getY() + 4, 13, 13, 6.5f, Look.fade(onTick ? Look.CARD_OVER : 0x0C1018, 0.9f * seen));
			Type.icon(g, out() ? Glyph.X : Glyph.CHECK, getRight() - 10.5f, getY() + 10.5f, Look.fade(out() ? Look.BAD : Look.GOOD, seen));
			if (onTick) Stage.tip(this, out() ? "Won't come up in votes" : "Can come up in votes");
		}
	}

	/** The map under the mouse, bigger, and what it's like there. */
	private final class Preview extends Still {
		private Place now, before;
		private double since = -10;

		Preview(int width, int height) {
			super(width, height, Component.empty());
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			if (shown != now) {
				before = now;
				now = shown;
				since = before == null ? -10 : Motion.now();
			}
			float t = Motion.out(Motion.since(since, 0.3)), whole = Draw.alpha;
			int x = getX(), y = getY(), tall = height - 34;
			Draw.round(g, x, y, width, height, Look.WINDOW_ROUND, Look.CARD);
			if (t < 1 && before != null) Scenery.moving(g, before, x, y, width, tall, before.map().ordinal() * 7);
			Draw.alpha = whole * t;
			Scenery.moving(g, now, x, y, width, tall, now.map().ordinal() * 7);
			Draw.alpha = whole;
			Draw.cut(g, x, y, width, tall, Look.WINDOW_ROUND, Look.WINDOW, Draw.TOP);
			float at = y + tall + 22, in = (1 - t) * 8;
			Draw.alpha = whole * t;
			Type.HEAD.at(g, Type.HEAD.cut(now.label(), width - 24), x + 12 + in, at, Look.TEXT);
			Draw.alpha = whole;
		}
	}

	/** One map to vote for, and who did. */
	private final class VoteCard extends Piece {
		static final int UNDER = 25;
		/** How much room there is under the picture. */
		private final int under;
		/** All of them have the same letters. */
		private final Type name;
		private final Place map;
		private final int index;
		private final Motion.Glide ahead, share;
		private int count;
		private double voted = -10;

		VoteCard(Place map, int index, int width, int height, int under, Type name) {
			super(width, height, Component.literal(map.label()));
			this.under = under;
			this.name = name;
			this.map = map;
			this.index = index;
			ahead = Motion.kept("ahead " + index, 0.25);
			share = Motion.kept("share " + index, 0.3);
			tip(Hints.value(map));
		}

		@Override
		void press(int button) {
			cast(index);
		}

		@Override
		float round() {
			return 9;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			State.MapVote vote = vote();
			if (vote == null || index >= vote.voters.size()) return;
			List<String> voters = vote.voters.get(index);
			int most = vote.voters.stream().mapToInt(List::size).max().orElse(0), all = vote.voters.stream().mapToInt(List::size).sum();
			boolean mine = vote.mine == index;
			float first = ahead.to(most > 0 && voters.size() == most ? 1 : 0), part = share.to(all == 0 ? 0 : voters.size() / (float) all);
			if (voters.size() > count) voted = Motion.now();
			count = voters.size();
			int x = getX(), y = getY(), tall = height - under;
			Draw.round(g, x, y, width, height, Look.ROUND, Look.mix(Look.CARD, Look.CARD_OVER, over));
			Scenery.round(g, map, x, y, width, tall, Look.ROUND, under == 0 ? Draw.ALL : Draw.TOP, 1.02f + 0.07f * over, -1);
			if (under == 0) caption(g, map.label(), name, x, y + tall, width, mine ? Look.mix(Look.GOOD, 0xFFFFFFFF, 0.3f) : Look.TEXT);
			else Draw.rect(g, x, y + tall, width * part, 2, Look.mix(Look.accent(), Look.GOLD, first));
			// The number key for it, like on the hotbar.
			if (index < 9) {
				Draw.round(g, x + 6, y + 6, 15, 15, Look.ROUND, 0xD00F1012);
				Type.STRONG.mid(g, String.valueOf(index + 1), x + 13.5f, y + 13.5f, 14, Look.TEXT);
			}
			if (!voters.isEmpty()) {
				float pop = 1 + 0.5f * (1 - Motion.out(Motion.since(voted, 0.35)));
				g.pose().pushMatrix();
				g.pose().translate(getRight() - 17, y + 17);
				g.pose().scale(pop, pop);
				Draw.circle(g, 0, 0, 10, Look.mix(0xF00F1012, Look.GOLD, first));
				Type.TITLE.mid(g, String.valueOf(voters.size()), 0, 0, 18, Look.mix(Look.TEXT, 0xFF1C1503, first));
				g.pose().popMatrix();
			}
			float in = width < 90 ? 6 : 9;
			if (under > 0) name.at(g, name.cut(map.label(), width - in * 2), x + in, y + tall + 17, mine ? Look.GOOD : Look.TEXT);
			if (under == 0) voters(g, voters, x + 25, y + 5, width - 56);
			else if (!voters.isEmpty()) {
				Draw.down(g, x, y + tall - 26, width, 26, 0x000A0B0D, 0xD00A0B0D);
				voters(g, voters, x + in, y + tall - 19, width - in * 2);
			}
			Draw.ring(g, x, y, width, height, Look.ROUND, mine ? 3 : 2, mine ? Look.GOOD : Look.fade(Look.accent(), over));
		}

		/** Their faces, and names when there's room for them. */
		private void voters(GuiGraphicsExtractor g, List<String> names, float x, float y, float room) {
			List<String> rest = new ArrayList<>();
			for (String name : names) {
				String id = MatchpointClient.state.players.stream().filter(p -> p.name().equals(name)).map(State.PlayerInfo::id).findFirst().orElse(null);
				if (id == null || room < (under == 0 ? 15 : 34)) {
					rest.add(name);
					continue;
				}
				Look.face(g, id, x, y + 1, 14);
				x += 17;
				room -= 17;
			}
			String text = rest.isEmpty() ? names.size() <= 2 ? String.join(", ", names) : "" : (rest.size() < names.size() ? "+" : "") + (rest.size() < names.size() && rest.size() > 1 ? rest.size() : String.join(", ", rest));
			if (under == 0) return;
			// Half a name says nothing, the face does.
			if (!text.isEmpty() && (rest.size() == names.size() || Type.SMALL.width(text) <= room - 2)) Type.SMALL.left(g, text, x + 2, y + 8, room - 2, Look.TEXT);
		}
	}

	/** What this is and how long there is, with a line that gets shorter. */
	private static final class VoteTop extends Still {
		VoteTop(int width, int height) {
			super(width, height, Component.literal("Vote for the next map"));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			State.MapVote vote = vote();
			if (vote == null) return;
			long left = Math.max(0, until - System.currentTimeMillis());
			String text = vote.mine < 0 ? "Vote for a map" : "You voted for " + Place.read(vote.maps.get(vote.mine)).label();
			Type big = Type.HERO.width(text) <= width ? Type.HERO : Type.HEAD;
			float x = getX() + width / 2f;
			big.at(g, text, x - big.width(text) / 2, getY() + 26, Look.TEXT);
			if (vote.seconds == 0 && left == 0) return;
			int tone = left < 5000 ? Look.BAD : Look.accent();
			float part = Math.clamp(left / (float) Math.max(1, until - began), 0, 1), line = Math.min(220, width - 60);
			Draw.round(g, x - line / 2, getY() + 36, line, 3, 1.5f, 0x40FFFFFF);
			Draw.round(g, x - line / 2, getY() + 36, Math.max(3, line * part), 3, 1.5f, tone);
			Type.STRONG.left(g, (left + 999) / 1000 + "s", x + line / 2 + 7, getY() + 37.5f, 30, tone);
		}
	}
}
