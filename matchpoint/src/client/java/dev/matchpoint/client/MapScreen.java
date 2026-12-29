package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.BedPlan;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Every map with its picture: to choose one, or for everyone to vote on. */
final class MapScreen extends Screen {
	private static final int HEAD = 24, BAR = 30, GAP = 5;
	/** How big the pictures are in their files. */
	private static final int WIDE = 256, TALL = 160;

	private final Screen parent;
	/** What's chosen now, and what to do with another one. Null in a vote. */
	private final Supplier<Settings> settings;
	private final Consumer<ArenaMap> choose;
	private final Runnable changed;
	/** The one that's shown big: whatever the mouse was on last. */
	private ArenaMap shown;
	private ScrollableLayout scroll;
	private double scrolled;
	private int x0, y0, wide, high;

	/** @param changed when which maps can come up by themselves was changed */
	MapScreen(Screen parent, Supplier<Settings> settings, Consumer<ArenaMap> choose, Runnable changed) {
		super(Component.literal("Choose a map"));
		this.parent = parent;
		this.settings = settings;
		this.choose = choose;
		this.changed = changed;
		shown = ArenaMap.BUILT.contains(settings.get().map) ? settings.get().map : ArenaMap.BUILT.getFirst();
	}

	private MapScreen() {
		super(Component.literal("Vote for the next map"));
		parent = null;
		settings = null;
		choose = null;
		changed = null;
	}

	// Voting

	/** There was a vote page already for the vote that's on, so it doesn't come back when someone closed it. */
	private static boolean offered;

	/** The server said how a vote stands, or that there's none. */
	static void voting(State.MapVote vote) {
		Minecraft client = Minecraft.getInstance();
		if (vote == null || vote.maps.isEmpty()) {
			offered = false;
			if (client.gui.screen() instanceof MapScreen screen && screen.voting()) client.gui.setScreen(null);
			return;
		}
		until = System.currentTimeMillis() + vote.seconds * 1000L;
		if (!vote.asked && (offered || !vote.alone || !vote.canVote) || client.gui.screen() != null) return;
		offered = true;
		client.gui.setScreen(new MapScreen());
	}

	private static long until;

	static State.MapVote vote() {
		State.MapVote vote = MatchpointClient.state.vote;
		return vote == null || vote.maps.isEmpty() ? null : vote;
	}

	private boolean voting() {
		return choose == null;
	}

	private static ArenaMap map(String name) {
		for (ArenaMap map : ArenaMap.values()) if (map.name().equals(name)) return map;
		return ArenaMap.RANDOM;
	}

	// Pictures

	/** Whether there's a picture of it: of a map, or a kind of Bed Wars islands. */
	static boolean has(Object what) {
		return what instanceof ArenaMap map ? ArenaMap.BUILT.contains(map) : what instanceof BedPlan.Theme theme && theme != BedPlan.Theme.RANDOM;
	}

	static boolean hasAny(List<?> values) {
		return values.stream().anyMatch(MapScreen::has);
	}

	/** Its picture, with a bit of sky behind it. */
	static void picture(GuiGraphicsExtractor g, Object what, int x, int y, int w, int h) {
		g.fillGradient(x, y, x + w, y + h, 0xFF31486B, 0xFF151C2B);
		if (!has(what)) {
			Look.item(g, Look.picture(dev.matchpoint.Icons.value(what)), x + w / 2 - 16, y + h / 2 - 16, 2);
			return;
		}
		String file = (what instanceof BedPlan.Theme ? "bed_" : "") + ((Enum<?>) what).name().toLowerCase(Locale.ROOT);
		g.blit(GuiPipeline.TEXTURED, Identifier.fromNamespaceAndPath("matchpoint", "textures/maps/" + file + ".png"), x, y, 0, 0, w, h, WIDE, TALL, WIDE, TALL);
	}

	// The page

	@Override
	protected void init() {
		if (voting()) {
			initVote();
			return;
		}
		wide = Math.min(width - 10, 600);
		high = height - 8;
		x0 = (width - wide) / 2;
		y0 = 4;
		addRenderableWidget(new Look.Window(x0, y0, wide, high, 0, BAR));
		boolean big = wide >= 360;
		int side = big ? Math.clamp(wide * 2 / 5, 140, 224) : 0, room = wide - side - 22 - (big ? GAP : 0);
		// The three that aren't a map of their own.
		int each = (wide - 16 - GAP * 2) / 3, x = x0 + 8;
		for (ArenaMap map : List.of(ArenaMap.RANDOM, ArenaMap.VOTE, ArenaMap.MY_WORLD)) {
			Flat button = addRenderableWidget(Flat.builder(Component.literal(map.label), b -> pick(map)).bounds(x, y0 + 5, each, 18).icon(dev.matchpoint.Icons.map(map)).tooltip(MatchpointScreen.tooltip(map.description)).build());
			button.chosen = settings.get().map == map;
			x += each + GAP;
		}
		int columns = Math.max(2, room / 104), card = (room - (columns - 1) * GAP) / columns;
		GridLayout grid = new GridLayout().spacing(GAP);
		GridLayout.RowHelper rows = grid.createRowHelper(columns);
		for (ArenaMap map : ArenaMap.BUILT) rows.addChild(new Card(map, card, card * TALL / WIDE + 14));
		scroll = new ScrollableLayout(minecraft, grid, high - HEAD - BAR - 8);
		scroll.arrangeElements();
		scroll.setPosition(x0 + 8, y0 + HEAD + 4);
		scroll.arrangeElements();
		scroll.visitWidgets(this::addRenderableWidget);
		if (big) addRenderableWidget(new Preview(side, high - HEAD - BAR - 8)).setPosition(x0 + wide - side - 8, y0 + HEAD + 4);
		int out = settings.get().mapsOut.size();
		Flat back = addRenderableWidget(Flat.builder(Component.literal(out == 0 ? "All 20 can come up" : (ArenaMap.BUILT.size() - out) + " of " + ArenaMap.BUILT.size() + " can come up. All back in"), b -> {
			settings.get().mapsOut.clear();
			changed.run();
			again();
		}).bounds(x0 + 8, y0 + high - BAR + 5, Math.min(220, wide / 2), 20).tooltip(MatchpointScreen.tooltip("Votes and surprises only bring maps with a green tick. Click the tick in a map's corner, or right-click the map, to leave it out.")).build());
		back.active = out > 0;
		addRenderableWidget(Flat.builder(Component.literal("Back"), b -> onClose()).bounds(x0 + wide - 108, y0 + high - BAR + 5, 100, 20).build());
		scroll.setScrollAmount(scrolled);
	}

	private void initVote() {
		State.MapVote vote = vote();
		if (vote == null) return;
		List<ArenaMap> maps = vote.maps.stream().map(MapScreen::map).toList();
		wide = Math.min(width - 10, 640);
		int columns = maps.size() <= 4 && wide / maps.size() >= 110 ? maps.size() : maps.size() == 4 ? 2 : Math.clamp(wide / 125, 2, 5);
		int lines = Math.ceilDiv(maps.size(), columns);
		int card = Math.min(180, (wide - 20 - (columns - 1) * GAP) / columns);
		// As big as it can be without having to scroll.
		int most = (height - 12 - HEAD - 14 - (lines - 1) * GAP) / lines - VoteCard.UNDER;
		card = Math.max(70, Math.min(card, most * WIDE / TALL));
		wide = columns * card + (columns - 1) * GAP + 22;
		high = Math.min(height - 8, HEAD + 14 + lines * (card * TALL / WIDE + VoteCard.UNDER) + (lines - 1) * GAP);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		addRenderableWidget(new Look.Window(x0, y0, wide, high, 0, 0));
		addRenderableWidget(new VoteTop(wide - 16, HEAD)).setPosition(x0 + 8, y0 + 4);
		GridLayout grid = new GridLayout().spacing(GAP);
		GridLayout.RowHelper rows = grid.createRowHelper(columns);
		for (int i = 0; i < maps.size(); i++) rows.addChild(new VoteCard(maps.get(i), i, card, card * TALL / WIDE + VoteCard.UNDER));
		scroll = new ScrollableLayout(minecraft, grid, high - HEAD - 10);
		scroll.arrangeElements();
		scroll.setPosition(x0 + 11, y0 + HEAD + 6);
		scroll.arrangeElements();
		scroll.visitWidgets(this::addRenderableWidget);
	}

	private void again() {
		scrolled = scroll == null ? 0 : scroll.getScrollAmount();
		rebuildWidgets();
	}

	private void pick(ArenaMap map) {
		onClose();
		choose.accept(map);
	}

	/** Whether a map can come up in votes and surprises. */
	private void mix(ArenaMap map) {
		if (!settings.get().mapsOut.remove(map)) settings.get().mapsOut.add(map);
		changed.run();
		again();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Number keys vote, the way they'd pick something from the hotbar.
		int number = event.key() - com.mojang.blaze3d.platform.InputConstants.KEY_1;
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

	/** One map to choose. */
	private final class Card extends Piece {
		private final ArenaMap map;

		Card(ArenaMap map, int width, int height) {
			super(width, height, Component.literal(map.label + ". " + map.description));
			this.map = map;
		}

		@Override
		boolean takes(int button) {
			return button == LEFT || button == RIGHT;
		}

		private boolean out() {
			return settings.get().mapsOut.contains(map);
		}

		/** The mouse is on the tick in the corner. */
		private boolean onTick;

		@Override
		void press(int button) {
			if (button == RIGHT || onTick) mix(map);
			else pick(map);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			if (isHovered() || isFocused()) shown = map;
			boolean chosen = settings.get().map == map;
			onTick = isHovered() && g.mouseX() >= getRight() - 14 && g.mouseY() < getY() + 14;
			int edge = chosen ? Look.GOOD : Look.mix(Look.EDGE, Look.ACCENT, over);
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.CARD_OVER, over), edge);
			int tall = height - 14;
			picture(g, map, getX() + 1, getY() + 1, width - 2, tall);
			if (out()) g.fill(getX() + 1, getY() + 1, getRight() - 1, getY() + 1 + tall, 0xA0101622);
			Look.text(g, map.label, getX() + 5, getY() + tall + 3, width - 10, chosen ? Look.GOOD : out() ? Look.QUIET : Look.TEXT);
			// The tick: whether it can come up by itself.
			if (!out() && over == 0) return;
			Look.box(g, getRight() - 13, getY() + 2, 11, 11, onTick ? Look.CARD_OVER : 0xE0131926, onTick ? Look.ACCENT : Look.EDGE);
			g.text(Look.font(), out() ? "x" : "\u2714", getRight() - (out() ? 10 : 11), getY() + (out() ? 3 : 4), out() ? Look.BAD : Look.GOOD, false);
			if (onTick) g.setComponentTooltipForNextFrame(Look.font(), List.of(Component.literal(out() ? "Left out of votes and surprises." : "Can come up in votes and surprises."), Component.literal(out() ? "Click to put it back in." : "Click to leave it out.").withStyle(net.minecraft.ChatFormatting.GRAY)), g.mouseX(), g.mouseY());
		}
	}

	/** The map under the mouse, bigger, and what it's like there. */
	private final class Preview extends Still {
		Preview(int width, int height) {
			super(width, height, Component.empty());
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			int x = getX(), y = getY(), tall = Math.min((width - 2) * TALL / WIDE, height - 60);
			Look.box(g, x, y, width, height, Look.CARD, Look.EDGE);
			picture(g, shown, x + 1, y + 1, width - 2, tall);
			y += tall + 7;
			Look.big(g, shown.label, x + 7, y, Look.font().width(shown.label) * 1.4f < width - 14 ? 1.4f : 1, Look.TEXT);
			Look.text(g, shown.style(), x + 7, y + 14, width - 14, Look.GOLD);
			y += 27;
			for (FormattedCharSequence line : Look.font().split(Component.literal(shown.description), width - 14)) {
				if (y + 9 > getBottom() - 3) break;
				g.text(Look.font(), line, x + 7, y, Look.QUIET, false);
				y += 10;
			}
		}
	}

	/** One map to vote for, and who did. */
	private final class VoteCard extends Piece {
		static final int UNDER = 36;
		private final ArenaMap map;
		private final int index;

		VoteCard(ArenaMap map, int index, int width, int height) {
			super(width, height, Component.literal(map.label + ". " + map.description));
			this.map = map;
			this.index = index;
			tip(map.description);
		}

		@Override
		void press(int button) {
			cast(index);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			State.MapVote vote = vote();
			if (vote == null || index >= vote.voters.size()) return;
			List<String> voters = vote.voters.get(index);
			int most = vote.voters.stream().mapToInt(List::size).max().orElse(0);
			boolean mine = vote.mine == index, ahead = most > 0 && voters.size() == most;
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.CARD_OVER, over), mine ? Look.GOOD : Look.mix(Look.EDGE, Look.ACCENT, over));
			int tall = height - UNDER, x = getX() + 6, y = getY() + tall + 5;
			picture(g, map, getX() + 1, getY() + 1, width - 2, tall);
			// The number key for it, like on the hotbar.
			if (index < 9) {
				Look.box(g, getX() + 4, getY() + 4, 12, 12, 0xD0131926, Look.EDGE);
				g.text(Look.font(), String.valueOf(index + 1), getX() + 8, getY() + 6, Look.TEXT, false);
			}
			String count = String.valueOf(voters.size());
			int badge = Look.font().width(count) + 10;
			if (!voters.isEmpty()) {
				Look.box(g, getRight() - badge - 4, getY() + 4, badge, 14, ahead ? 0xF01E5B3A : 0xE0131926, ahead ? Look.GOOD : Look.EDGE);
				g.text(Look.font(), count, getRight() - badge + 1, getY() + 7, Look.TEXT, false);
			}
			Look.text(g, map.label, x, y, width - 12, mine ? Look.GOOD : Look.TEXT);
			Look.text(g, map.style(), x, y + 10, width - 12, Look.GOLD);
			Look.text(g, voters.isEmpty() ? "No votes yet" : String.join(", ", voters), x, y + 20, width - 12, voters.isEmpty() ? Look.FAINT : Look.QUIET);
		}
	}

	/** What this is and how long there is, with a bar that gets shorter. */
	private static final class VoteTop extends Still {
		private final long started = System.currentTimeMillis();

		VoteTop(int width, int height) {
			super(width, height, Component.literal("Vote for the next map"));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			State.MapVote vote = vote();
			if (vote == null) return;
			long left = Math.max(0, until - System.currentTimeMillis());
			String time = vote.seconds == 0 && left == 0 ? "" : (left + 999) / 1000 + "s";
			g.text(Look.font(), time, getRight() - 3 - Look.font().width(time), getY() + 5, left < 5000 ? Look.BAD : Look.TEXT, false);
			int room = width - Look.font().width(time) - 14;
			Look.text(g, vote.mine < 0 ? "Vote for the next map" : "You voted for " + map(vote.maps.get(vote.mine)).label, getX() + 3, getY() + 5, room, vote.mine < 0 ? Look.TEXT : Look.GOOD);
			long whole = Math.max(1, until - started);
			g.fill(getX(), getBottom() - 4, getRight(), getBottom() - 2, Look.CARD);
			g.fill(getX(), getBottom() - 4, getX() + (int) (width * Math.clamp((double) left / whole, 0, 1)), getBottom() - 2, left < 5000 ? Look.BAD : Look.ACCENT);
		}
	}
}
