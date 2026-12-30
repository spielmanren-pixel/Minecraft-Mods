package dev.matchpoint.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Game;
import dev.matchpoint.Icons;
import dev.matchpoint.Hints;
import dev.matchpoint.Loadout;
import dev.matchpoint.Options;
import dev.matchpoint.Mode;
import dev.matchpoint.Phase;
import dev.matchpoint.Presets;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import dev.matchpoint.Twist;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

/**
 * The panel behind the pause menu button. The first page has your own presets and every kind of game, the second what
 * matters most about the one you picked, and the pages under those have every single setting there is.
 */
public class MatchpointScreen extends Stage {
	static final int GAP = 5;
	/** The bar at the bottom, in a window that's too narrow for the card on the right. */
	private static final int FOOTER = 32;
	private static final int HEADER = 46;
	static final int HOME = 0, GAME = 1, STATS = 2, FIRST = 3;
	/** The number of the Owner page, counted like {@link Options#PAGES}. */
	static final int OWNER_TAB = Options.page("Owner");
	private static final int PLAYERS_TAB = Options.page("Players");
	private static final int PLAYING = -1;
	private static final int WATCHING = -2;
	/** This many presets are on the first page right away. The rest are a click further. */
	private static final int QUICK_PRESETS = 8;
	/** The same for the owner's own gear. */
	private static final int QUICK_GEAR = 4;

	/** Kept between openings, so the panel opens where you left it. */
	private static int at;
	/** Which group of games the first page shows. */
	private static int group;
	private static boolean everyPreset;
	/** What the settings were when someone who's being shown around got to change something. */
	private static String tourFrom;
	private Tour.Veil veil;
	/** What can be clicked in the tour, as far as it's on this page. */
	private final List<AbstractWidget> lit = new ArrayList<>();
	private AbstractWidget keep;
	private int ticks;
	private String shownFor = "";
	private boolean refreshWanted;
	private boolean mouseDown;
	/** Which settings the page was made for. */
	private List<Object> visible = List.of();
	private KeyMapping listening;

	private Flat go;
	private Flat middle;
	private Flat reset;
	private Flat back;
	/** For the bots, on the card on the right. */
	private Flat more, fewer;
	private Poster poster;
	private Still.Words status;
	private Page page;

	/** Where everything is. The window grows with the screen, up to a point. */
	private int x0, y0, wide, high, side, card, columns, column;
	/** Which page was seen before this one, so the new one comes from the right side. */
	private int came = -1;

	public MatchpointScreen(Screen parent) {
		super(parent, Component.literal("Matchpoint"));
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private static boolean friend() {
		return MatchpointClient.friendMode();
	}

	static boolean mayChange() {
		return !friend() || MatchpointClient.state.mayChange;
	}

	/** Every page there is for whoever is looking. Only the owner ever gets the Owner page, whatever the server said before. */
	static int pages() {
		return FIRST + (MatchpointClient.state.allowed ? Options.PAGES.size() : OWNER_TAB);
	}

	@Override
	void build() {
		MatchpointClient.send("state", "");
		if (at == STATS) StatsTab.ask();
		visible = Options.visible(s());
		dotsShown = dots();
		if (Tour.due()) Tour.begin();
		if (Tour.step() == 0) at = HOME;
		else if (Tour.step() == 1 || Tour.step() == 2) at = GAME;
		if (Tour.step() != 1) tourFrom = null;
		else if (tourFrom == null) tourFrom = s().toJson();
		at = Math.clamp(at, 0, pages() - 1);
		lit.clear();
		keep = null;
		Look.tint(Mode.tint(s().goal));

		wide = Math.min(width - 16, 780);
		high = Math.min(height - 14, 440);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		side = wide >= 480 ? 92 : 30;
		card = wide >= 540 ? Math.clamp(wide * 3 / 10, 160, 216) : 0;
		int room = wide - side - 28 - (card == 0 ? 0 : card + 4);
		columns = Math.clamp(room / 142, 1, 3);
		column = (room - 6 - GAP * (columns - 1)) / columns;

		addPages();
		addHeader();
		page = switch (at) {
			case HOME -> home();
			case GAME -> game();
			case STATS -> stats();
			default -> page(Options.PAGES.get(at - FIRST));
		};
		page.show();
		addFooter();
		// It opens scrolled to where you left it, too.
		page.scroll.jump(scrolledTo.getOrDefault(at, 0.0));
		if (came != at) page.scroll.come(came > at ? -1 : 1);
		came = at;
		if (Tour.step() != brought) {
			brought = Tour.step();
			bringLit();
		}
		updateFooter();
		veil = Tour.step() < 0 ? null : addRenderableWidget(new Tour.Veil(width, height, this::lit, () -> {
			Tour.stop();
			refresh();
		}));
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		placeFooter();
		Look.window(g, x0, y0, wide, high);
		Draw.round(g, x0 + 1, y0 + 1, side, high - 2, 8, Look.SIDE, Draw.LEFT);
		// A bit of the game's light falls in from the top.
		Draw.only(g, x0 + side + 1, y0 + 1, wide - side - 2, high - 2);
		float wander = Motion.wave(17) - 0.5f;
		Draw.glow(g, x0 + side + (wide - side) * (0.35f + 0.2f * wander), y0 - 10, wide * 0.42f, 96, Look.fade(Look.accent(), 0.10f));
		g.disableScissor();
		// The name, with a light next to it that's on while a game is.
		Phase phase = MatchpointClient.state.phase;
		boolean on = phase != Phase.IDLE;
		float beat = on ? Motion.wave(1.4) : 0;
		float dx = x0 + (side > 40 ? 14 : side / 2f), dy = y0 + 17;
		if (on) Draw.circle(g, dx, dy, 3 + 3 * beat, Look.fade(Look.accent(), 0.35f * (1 - beat)));
		Draw.circle(g, dx, dy, 3, on ? Look.accent() : 0xFF46546E);
		if (side > 40) Type.STRONG.left(g, Component.literal("Matchpoint"), dx + 9, dy, side - 24, Look.TEXT);
		if (card == 0) Draw.rect(g, x0 + side + 1, y0 + high - FOOTER, wide - side - 2, 0.5f, Look.EDGE);
	}

	/** Shows someone around again, from the first page. */
	static MatchpointScreen around() {
		Tour.stop();
		Tour.begin();
		scrolledTo.clear();
		at = HOME;
		return new MatchpointScreen(null);
	}

	/** What the tour wants a click on. */
	private List<AbstractWidget> litNow() {
		return switch (Tour.step()) {
			case 0, 1 -> lit;
			case 2 -> keep == null ? List.of() : List.of(keep);
			case 3 -> List.of(go);
			default -> List.of();
		};
	}

	/** For which step of the tour the page was last scrolled to what's lit up. */
	private int brought = -1;

	/** In a small window what's lit up can be further down. It has to be in view, with the card right above it. */
	private void bringLit() {
		if (Tour.step() < 0 || Tour.step() > 2 || litNow().isEmpty()) return;
		page.scroll.setScrollAmount(0);
		int top = litNow().stream().mapToInt(AbstractWidget::getY).min().orElse(0) - page.scroll.getY();
		if (top > high / 4) page.scroll.setScrollAmount(top - Math.min(72, high / 4));
	}

	/** Where that is: left, top, right and bottom. Without any height while it's scrolled out of view. */
	private int[] lit() {
		List<AbstractWidget> all = litNow();
		if (all.isEmpty()) return null;
		int[] at = {Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0};
		for (AbstractWidget w : all) {
			at[0] = Math.min(at[0], w.getX());
			at[1] = Math.min(at[1], w.getY());
			at[2] = Math.max(at[2], w.getRight());
			at[3] = Math.max(at[3], w.getBottom());
		}
		// Only what's in view, and with room for the card over it.
		if (Tour.step() < 3) {
			at[1] = Math.max(at[1], page.scroll.getY());
			at[3] = Math.min(at[3], page.scroll.getBottom());
			if (at[3] - at[1] < 6) at[1] = at[3] = Math.clamp(at[1], page.scroll.getY(), page.scroll.getBottom());
		}
		return at;
	}

	private static final List<String> PAGE_ICONS = List.of(Glyph.TARGET, Glyph.BACKPACK, Glyph.SPARKLES, Glyph.USERS, Glyph.SWORDS, Glyph.GLOBE, Glyph.EYE, Glyph.CROWN);

	/** The strip on the left. */
	private void addPages() {
		int n = pages(), top = 32;
		int each = Math.clamp((high - top - 14) / n, 13, 23);
		int y = y0 + top;
		for (int i = 0; i < n; i++) {
			int to = i;
			Options.Page of = i < FIRST ? null : Options.PAGES.get(i - FIRST);
			boolean owner = i == FIRST + OWNER_TAB;
			// Every setting and what's only for the owner stand a little apart.
			if (i == FIRST || of != null && owner) y += 5;
			Nav nav = new Nav(x0 + 6, y, side - 11, each - 1, i == HOME ? "Home" : i == GAME ? "This game" : i == STATS ? "Stats" : of.title(), i == HOME ? Glyph.HOUSE : i == GAME ? Glyph.GAMEPAD_2 : i == STATS ? Glyph.TROPHY : PAGE_ICONS.get(i - FIRST), i == at, owner ? Look.GOLD : 0, () -> openPage(to));
			nav.dot = of != null && !owner && changed(of);
			// On a small window there's only room for the pictures.
			if (side <= 41) nav.tip(nav.getMessage().getString());
			addRenderableWidget(nav);
			y += each;
		}
	}

	/** Where what's in the middle ends, and the card on the right begins. */
	private int middleEnd() {
		return x0 + wide - 12 - (card == 0 ? 0 : card + 2);
	}

	/** What this page is, and what you can do from everywhere. */
	private void addHeader() {
		int x = x0 + side + 14, right = middleEnd(), y = y0 + 10;
		if (card == 0) {
			addRenderableWidget(icon("Done", Glyph.X, right - 20, y, "Close (Esc)", b -> onClose()));
			right -= 24;
		}
		addRenderableWidget(icon("You", Glyph.USER, right - 20, y, "Your own page", b -> {
			MatchpointClient.send("me", "");
			onClose();
		}));
		back = addRenderableWidget(icon("Undo the last change", Glyph.UNDO_2, right - 43, y, "Undo (Ctrl+Z)", b -> undo()));
		back.active = !HISTORY.isEmpty();
		addRenderableWidget(icon("Find", Glyph.SEARCH, right - 66, y, "Find anything (Ctrl+F)", b -> minecraft.gui.setScreen(new FindScreen(this))));
		int room = right - 72 - x;
		String title = at == HOME ? "Pick a game" : at == GAME ? name() : at == STATS ? StatsTab.title() : Options.PAGES.get(at - FIRST).title();
		Mode now = Mode.of(s().goal);
		String about = at == HOME ? "Then press Go. Everyone in your world joins in." : at == GAME ? now.players() + ". Change anything you like." : at == STATS ? StatsTab.about() : Options.PAGES.get(at - FIRST).about();
		addRenderableWidget(new Still.Words(x, y0 + 9, room, 18, Component.literal(title), Look.TEXT).type(Type.HEAD.width(title) <= room ? Type.HEAD : Type.TITLE));
		addRenderableWidget(new Still.Words(x, y0 + 28, card == 0 ? room : right - x, 10, Component.literal(about), Look.QUIET).type(Type.SMALL));
	}

	/** A small button with only a picture on it. */
	private Flat icon(String name, String glyph, int x, int y, String tip, Flat.OnPress press) {
		return Flat.builder(name, press).bounds(x, y, 20, 20).icon(glyph).alone().quiet().tip(tip).build();
	}

	private void addFooter() {
		Flat.OnPress stop = b -> {
			// Ending a fight halfway can't be taken back, so that one asks once more.
			if (MatchpointClient.state.phase == Phase.FIGHT && !stopArmed()) {
				stopArmedUntil = System.currentTimeMillis() + 4000;
				updateFooter();
				return;
			}
			stopArmedUntil = 0;
			act(MatchpointClient.state.phase == Phase.GATHER ? "skip" : "stop");
			close();
		};
		statusTip = "";
		if (card > 0) {
			int x = x0 + wide - card - 8, y = y0 + 8, tall = high - 16, w = card - 16, bottom = y + tall - 8;
			poster = addRenderableWidget(new Poster(x, y, card, tall, name(), s(), () -> openPage(GAME)));
			status = addRenderableWidget(new Still.Words(x + 10, bottom - 78, w - 4, 20, Component.empty(), Look.mix(Look.accent(), 0xFFFFFFFF, 0.4f)).type(Type.SMALL));
			go = addRenderableWidget(Flat.builder("Go!", b -> pressGo()).bounds(x + 8, bottom - 32, w, 32).tone(Look.GOOD).main().icon(Glyph.PLAY).build());
			middle = addRenderableWidget(Flat.builder("Stop", stop).height(20).build());
			reset = addRenderableWidget(Flat.builder("Reset", b -> askReset()).height(20).build());
			more = addRenderableWidget(Flat.builder("One more bot", b -> bots(1)).bounds(x + card - 28, y, 18, 18).icon(Glyph.PLUS).alone().tip("One more bot").build());
			fewer = addRenderableWidget(Flat.builder("One bot less", b -> bots(-1)).bounds(x + card - 50, y, 18, 18).icon(Glyph.MINUS).alone().tip("One bot less").build());
			addRenderableWidget(Flat.builder("Done", b -> onClose()).bounds(x + card - 24, y + 5, 19, 19).icon(Glyph.X).alone().glass().tip("Close (Esc)").build());
			return;
		}
		int left = x0 + side + 10, y = y0 + high - FOOTER + 6;
		int each = Math.min(76, (wide - side - 20 - GAP * 2) / 3), x = x0 + wide - 10 - each * 3 - GAP * 2;
		status = addRenderableWidget(new Still.Words(left, y, Math.max(0, x - left - 6), 20, Component.empty(), Look.QUIET).type(Type.SMALL));
		go = addRenderableWidget(Flat.builder("Go!", b -> pressGo()).bounds(x + (each + GAP) * 2, y, each, 20).tone(Look.GOOD).main().icon(Glyph.PLAY).build());
		middle = addRenderableWidget(Flat.builder("Stop", stop).bounds(x + each + GAP, y, each, 20).build());
		reset = addRenderableWidget(Flat.builder("Reset", b -> askReset()).bounds(x, y, each, 20).build());
	}

	private Flat flat(String label, int width, Flat.OnPress onPress, String help) {
		return Flat.builder(Component.literal(label), onPress).width(width).tip(help).build();
	}

	/** What a setting is now, to compare with how it starts. Lists and specials don't count. */
	private static Object valueOf(Options.Option option, Settings s) {
		return switch (option) {
			case Options.Toggle toggle -> toggle.on(s);
			case Options.Number number -> number.get(s);
			case Options.Choice<?> choice -> choice.get(s);
			default -> null;
		};
	}

	/** Which pages have a dot, to know when they need drawing again. */
	private String dotsShown = "";

	private static String dots() {
		StringBuilder b = new StringBuilder();
		for (Options.Page page : Options.PAGES) b.append(changed(page) ? '1' : '0');
		return b + s().preset;
	}

	private static boolean changed(Options.Page page) {
		Settings now = s(), start = new Settings();
		for (Options.Section section : page.sections()) {
			for (Options.Option option : section.shown(now)) {
				Object value = valueOf(option, now);
				if (value != null && !value.equals(valueOf(option, start))) return true;
			}
		}
		return false;
	}

	/** What Go! does now: start, add a minute, or pause. Ctrl+Enter does the same. */
	private void pressGo() {
		State state = MatchpointClient.state;
		if (state.canExtend) {
			act("more");
			return;
		}
		if (state.phase == Phase.FIGHT) {
			act("pause");
			close();
			return;
		}
		act("start");
		Tour.did(3, null);
		close();
	}

	/** Shows or hides settings after a choice that affects others. */
	private void refresh() {
		refreshWanted = false;
		shownFor = nowShowing();
		if (page != null) scrolledTo.put(at, page.scroll.getScrollAmount());
		rebuildWidgets();
	}

	/** Rebuilding while a slider is being dragged would let go of it, so wait for the mouse. */
	void refreshSoon() {
		refreshWanted = true;
	}

	/** Called after every change. Other settings may have to appear or go. */
	private void changed() {
		s().clamp();
		if (!Options.visible(s()).equals(visible) || !dots().equals(dotsShown)) refreshSoon();
		if (back != null) back.active = true;
		updateFooter();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (veil != null && veil.takes(event.x(), event.y())) {
			// Scrolled away from it: any click brings it back.
			int[] on = lit();
			if (on != null && on[1] == on[3]) bringLit();
			return true;
		}
		if (listening != null) {
			// The side buttons of a mouse work too. The first two only stop it from waiting for a key.
			if (event.button() > InputConstants.MOUSE_BUTTON_RIGHT) bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			else listening = null;
			refresh();
			return true;
		}
		mouseDown = true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		mouseDown = false;
		boolean handled = super.mouseReleased(event);
		if (refreshWanted) refresh();
		return handled;
	}

	void openPage(int to) {
		if (page != null) scrolledTo.put(at, page.scroll.getScrollAmount());
		at = Math.clamp(to, 0, pages() - 1);
		rebuildWidgets();
	}

	/** Opens the page a setting is on and picks it out, for Find. */
	void jumpTo(int to, String... labels) {
		openPage(FIRST + to);
		AbstractWidget[] hit = new AbstractWidget[1];
		for (String label : labels) page.content.visitWidgets(w -> {
			if (hit[0] == null && w.getMessage().getString().startsWith(label)) hit[0] = w;
		});
		if (hit[0] == null) return;
		page.scroll.setScrollAmount(Math.max(0, hit[0].getY() - page.scroll.getY() - 30));
		setFocused(hit[0]);
	}

	/** Opens the page with stats, wherever this is now. */
	/** The page it opens on next. */
	static void go(int page) {
		at = page;
	}

	static MatchpointScreen onStats(Screen parent) {
		at = STATS;
		return new MatchpointScreen(parent);
	}

	/** The same page again, after a choice on it. From the top, since it's about something else now. */
	void again() {
		scrolledTo.remove(at);
		page = null;
		rebuildWidgets();
	}

	/** New numbers came in. */
	static void statsCame() {
		if (at == STATS && net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof MatchpointScreen screen) screen.refreshSoon();
	}

	private Page stats() {
		Page page = new Page();
		StatsTab.fill(page.rows::wide, page.rows::add, full(), columns, column, this);
		return page;
	}

	// The first page

	/** What the settings are called: the preset they came from, or just the game. */
	private static String name() {
		Presets.Shown preset = MatchpointClient.presetNow();
		return preset == null ? s().goal.label : preset.name;
	}

	private static String icon() {
		Presets.Shown preset = MatchpointClient.presetNow();
		return preset == null ? Icons.value(s().goal) : preset.icon;
	}

	private Page home() {
		Page page = new Page();
		Rows rows = page.rows;
		Settings s = s();
		Presets.Shown now = MatchpointClient.presetNow();
		boolean changed = MatchpointClient.state.presetChanged;
		if (card == 0) rows.wide(new Banner(full(), name(), (now == null ? "" : s.goal.label + (changed ? ", changed" : "") + ". ") + s.summary(), icon(), Mode.tint(s.goal), () -> openPage(GAME)));

		// A narrow window gets the kinds of games in two rows, so their names still fit.
		int count = Mode.GROUPS.size(), perRow = full() / count < 74 ? 3 : count;
		LinearLayout chips = null;
		for (int i = 0; i < count; i++) {
			if (i % perRow == 0) rows.wide(chips = LinearLayout.horizontal().spacing(GAP));
			int to = i, inRow = Math.min(perRow, count - i / perRow * perRow), each = (full() - GAP * (inRow - 1)) / inRow;
			Flat flat = Flat.builder(Component.literal(Mode.GROUPS.get(i).label), b -> {
				group = to;
				refresh();
			}).width(i % perRow == inRow - 1 ? full() - (each + GAP) * (inRow - 1) : each).height(19).build();
			flat.chosen = i == group;
			chips.addChild(flat);
			lit.add(flat);
		}
		for (Mode mode : Mode.in(Mode.GROUPS.get(group))) {
			Tile tile = able(Tile.of(mode, column, mode.goal() == s.goal, MatchpointClient.state.wishes.get(mode.goal().name()), () -> choose(mode)));
			rows.add(tile);
			lit.add(tile);
		}

		rows.label("Can't decide?");
		Mode surprise = Mode.of(Settings.Goal.RANDOM);
		Flat night = Flat.builder("Game Night...", b -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "How many games?", NIGHTS, 0, n -> n + " games", n -> n == 3 ? "Quick" : n == 5 ? "Normal" : n == 7 ? "Long" : "Very long", n -> {
			MatchpointClient.saveSettings();
			MatchpointClient.send(friend() ? "friendnight" : "night", "" + n);
			minecraft.gui.setScreen(null);
		}))).icon(Glyph.PARTY_POPPER).tone(Look.GOLD).tip("Party games in a row, one winner").build();
		Flat poll = Flat.builder("Let everyone vote", b -> {
			MatchpointClient.saveSettings();
			MatchpointClient.send("poll", "");
		}).icon(Glyph.VOTE).tone(Look.SKY).tip("The winner starts on its own").build();
		poll.active = mayChange() && (!friend() || MatchpointClient.state.mayStart);
		Flat spin = Flat.builder("Spin for a game", b -> {
			MatchpointClient.saveSettings();
			MatchpointClient.send("spin", "");
		}).icon(Glyph.DICE_5).tone(Look.PINK).tip("Luck picks one, in front of everyone").build();
		spin.active = poll.active;
		Flat random = able(Flat.builder(surprise.label(), b -> choose(surprise)).icon(Glyph.SHUFFLE).tone(Mode.tint(Settings.Goal.RANDOM)).tip(surprise.line()).build());
		int half = (full() - GAP) / 2;
		for (List<Flat> pair : List.of(List.of(night, poll), List.of(spin, random))) {
			LinearLayout row = LinearLayout.horizontal().spacing(GAP);
			pair.getFirst().setWidth(half);
			pair.getLast().setWidth(full() - half - GAP);
			for (Flat one : pair) {
				one.setHeight(24);
				row.addChild(one);
			}
			rows.wide(row);
		}

		rows.label("My presets");
		List<Presets.Shown> presets = MatchpointClient.presets;
		if (presets.isEmpty()) rows.note("Set up a game the way you like it and save it. Next time it's one click.");
		for (Presets.Shown preset : everyPreset ? presets : presets.subList(0, Math.min(QUICK_PRESETS, presets.size()))) {
			boolean chosen = preset == now;
			rows.add(able(Tile.of(preset, column, chosen, chosen && changed, () -> {
				if (!chosen) MatchpointClient.preset("use", preset.id, "", "", "");
				else openPage(GAME);
			}, () -> minecraft.gui.setScreen(PresetScreen.of(this, preset)))));
		}
		String gone = MatchpointClient.state.presetGone;
		boolean more = presets.size() > QUICK_PRESETS, undo = !friend() && gone != null && !gone.isEmpty();
		int each = 2 + (more ? 1 : 0) + (undo ? 1 : 0), wide = (full() - GAP * (each - 1)) / each;
		LinearLayout own = LinearLayout.horizontal().spacing(GAP);
		own.addChild(able(keeping(wide)));
		own.addChild(able(Flat.builder("Paste one...", b -> {
			Settings text = Setups.read(minecraft.keyboardHandler.getClipboard());
			if (text == null) b.setMessage(Component.literal("Nothing to paste").withStyle(ChatFormatting.RED));
			else minecraft.gui.setScreen(PresetScreen.pasted(this, text));
		}).width(wide).icon(Glyph.CLIPBOARD_PASTE).tip("From text a friend sent you").build()));
		if (more) own.addChild(Flat.builder(everyPreset ? "Show fewer" : "All " + presets.size(), b -> {
			everyPreset = !everyPreset;
			refresh();
		}).width(wide).icon(everyPreset ? Glyph.CHEVRON_UP : Glyph.CHEVRON_DOWN).build());
		if (undo) own.addChild(Flat.builder("Undo delete: " + gone, b -> MatchpointClient.preset("back", "", "", "", "")).width(wide).icon(Glyph.UNDO_2).build());
		rows.wide(own);

		if (!MatchpointClient.lately.isEmpty()) {
			rows.label("Played lately");
			for (Presets.Shown one : MatchpointClient.lately.subList(0, Math.min(Math.max(2, columns), MatchpointClient.lately.size()))) rows.add(able(Tile.lately(one, column, () -> {
				watchForChanges();
				MatchpointClient.preset("lately", one.id, "", "", "");
				openPage(GAME);
			})));
		}

		if (mayChange()) {
			rows.label("Bots");
			for (Options.Option option : Options.all()) if (List.of("bots", "botSkill").contains(option.key) && option.shown(s)) add(rows, option);
		}
		rows.wide(able(Sure.button("Start over", "Resets all settings", full(), () -> {
			watchForChanges();
			MatchpointClient.use(Mode.fresh(s()));
			MatchpointClient.saveSettings();
			refresh();
		}).icon(Glyph.ROTATE_CCW).quiet()));
		return page;
	}

	/** The button that makes a preset of what's chosen now. */
	private Flat keeping(int width) {
		return Flat.builder("Save as a preset...", b -> minecraft.gui.setScreen(PresetScreen.make(this, () -> Tour.did(2, null)))).width(width).tone(Look.GOOD).icon(Glyph.BOOKMARK).build();
	}

	/** Greyed out for a friend who may start games, but not change anything. */
	private static <T extends AbstractWidget> T able(T widget) {
		widget.active = mayChange();
		return widget;
	}

	void choose(Mode mode) {
		if (!mayChange()) return;
		watchForChanges();
		MatchpointClient.use(Mode.pick(s(), mode.goal()));
		MatchpointClient.saveSettings();
		Tour.did(0, getHovered());
		openPage(GAME);
	}

	/** Whatever the mouse is on. */
	private AbstractWidget getHovered() {
		for (AbstractWidget w : lit) if (w.isHovered()) return w;
		return null;
	}

	/** What matters most about the chosen game. */
	private Page game() {
		Page page = new Page();
		Rows rows = page.rows;
		Settings s = s();
		Mode now = Mode.of(s.goal);
		Presets.Shown preset = MatchpointClient.presetNow();
		boolean changed = preset != null && MatchpointClient.state.presetChanged;
		rows.note(s.goal.help);
		LinearLayout own = LinearLayout.horizontal().spacing(GAP);
		int parts = changed ? preset.mine ? 3 : 2 : 1, each = (full() - GAP * (parts - 1)) / parts;
		if (changed && preset.mine) own.addChild(Flat.builder(Component.literal("Save changes"), b -> MatchpointClient.preset("update", preset.id, "", "", "")).width(each).tone(Look.GOOD).icon(Glyph.SAVE).build());
		if (changed) own.addChild(Flat.builder(Component.literal("Undo changes"), b -> MatchpointClient.preset("use", preset.id, "", "", "")).width(each).icon(Glyph.UNDO_2).build());
		Flat save = keeping(full() - (each + GAP) * (parts - 1));
		keep = save;
		own.addChild(save);
		rows.wide(own);
		List<Options.Option> options = now.options(s);
		for (Options.Option option : options) if (!option.wide) add(rows, option);
		for (Options.Option option : options) if (option.wide) add(rows, option);
		page.content.visitWidgets(w -> {
			if (w instanceof Cell || w instanceof Piece && !(w instanceof Flat)) lit.add(w);
		});
		LinearLayout more = LinearLayout.horizontal().spacing(GAP);
		int half = (full() - GAP) / 2;
		more.addChild(Flat.builder(Component.literal("Other games"), b -> openPage(HOME)).width(half).icon(Glyph.HOUSE).build());
		more.addChild(Flat.builder(Component.literal("Every setting"), b -> openPage(FIRST)).width(full() - half - GAP).icon(Glyph.SLIDERS_HORIZONTAL).build());
		rows.wide(more);
		lock(page, true);
		return page;
	}

	/** Friends who may only start games see the settings, but can't change them. */
	private void lock(Page page, boolean links) {
		if (mayChange()) return;
		page.content.visitWidgets(w -> w.active = links && w instanceof Flat f && (f.getMessage().getString().equals("Other games") || f.getMessage().getString().equals("Every setting")));
	}

	// The pages with every setting

	private Page page(Options.Page from) {
		Page page = new Page();
		Rows rows = page.rows;
		for (Options.Section section : from.sections()) {
			List<Options.Option> shown = section.shown(s());
			if (shown.isEmpty()) continue;
			rows.label(section.title());
			for (Options.Option option : shown) add(rows, option);
		}
		List<Cell> own = from == Options.DISPLAY ? taste(rows) : List.of();
		// One click back to how a page starts. The Owner page holds who may do what, so it's left alone.
		if (from != Options.PAGES.get(OWNER_TAB)) rows.wide(sure("Reset this page", null, full(), () -> resetTab(from)));
		lock(page, false);
		for (Cell cell : own) cell.active = true;
		return page;
	}

	/** How the mod looks on this computer. Everyone has their own, so friends can always change these. */
	private List<Cell> taste(Rows rows) {
		Taste taste = Taste.get();
		rows.label("Only on your screen");
		List<Cell> own = List.of(
			new Cell.Switch("Sleek display", "painting", column, taste.display, true, on -> {
				taste.display = on;
				taste.keep();
			}).tip("Off: Minecraft's own score and titles"),
			new Cell.Switch("Animations", "feather", column, taste.motion, true, on -> {
				taste.motion = on;
				taste.keep();
			}),
			new Cell.Cycle<>("Menu size", "spyglass", column, List.of(-1, 0, 1), taste.size, 0, size -> size < 0 ? "Smaller" : size > 0 ? "Bigger" : "Normal", size -> null, size -> {
				taste.size = size;
				taste.keep();
				refreshSoon();
			}),
			new Cell.Switch("Click sounds", "note_block", column, taste.clicks, true, on -> {
				taste.clicks = on;
				taste.keep();
			}));
		own.forEach(rows::add);
		return own;
	}

	int full() {
		return column * columns + GAP * (columns - 1);
	}

	private void add(Rows rows, Options.Option option) {
		int width = option.wide ? full() : column;
		String label = option.label(s()), icon = Icons.option(option);
		AbstractWidget widget = switch (option) {
			case Options.Note note -> {
				rows.note(label);
				yield null;
			}
			case Options.Special special -> {
				addSpecial(rows, special.key);
				yield null;
			}
			case Options.Toggle toggle -> toggle(label, icon, toggle.on(s()), toggle.on(new Settings()), v -> toggle.set(s(), v), Hints.setting(option.key), width);
			case Options.Number number -> slider(label, icon, number, () -> number.get(s()), v -> number.set(s(), v), number.get(new Settings()), Hints.setting(option.key), width);
			case Options.Choice<?> choice -> choice(label, choice, width);
			case Options.Items items -> new Cell.Pick(label, icon, width, items.value(s()), false, () -> minecraft.gui.setScreen(new ItemsScreen(this, label, items.help(), creativeItems(), items.get(s()), list -> items.set(s(), list))), null).tip(Hints.setting(option.key));
			default -> null;
		};
		if (widget == null) return;
		if (option.wide) rows.wide(widget);
		else rows.add(widget);
	}

	private <T> AbstractWidget choice(String label, Options.Choice<T> choice, int width) {
		Consumer<T> onChange = v -> choice.set(s(), v);
		T normal = choice.get(new Settings()), now = choice.get(s());
		Function<T, String> about = v -> Hints.value(v) != null ? Hints.value(v) : Hints.setting(choice.key);
		String icon = now instanceof dev.matchpoint.ArenaMap || now instanceof Settings.Goal ? Icons.value(now) : Icons.option(choice);
		if (now instanceof dev.matchpoint.ArenaMap map) return new Cell.Pick(label, icon, width, map.label, now != normal, () -> minecraft.gui.setScreen(new MapScreen(this, MatchpointScreen::s, v -> {
			s().map = v;
			changed();
			refresh();
		}, this::changed)), () -> {
			choice.set(s(), normal);
			changed();
			refresh();
		}).tip(Hints.value(map));
		return choice.list ? pick(label, icon, choice.values, now, normal, choice::name, choice::about, about, onChange, width, choice.group) : cycle(label, icon, choice.values, now, normal, choice::name, about, onChange, width);
	}

	/** Every setting on this page as it starts. Specials like who plays stay as they are. */
	private void resetTab(Options.Page from) {
		com.google.gson.JsonObject now = Settings.GSON.fromJson(s().toJson(), com.google.gson.JsonObject.class);
		com.google.gson.JsonObject fresh = Settings.GSON.fromJson(new Settings().toJson(), com.google.gson.JsonObject.class);
		for (Options.Section section : from.sections()) for (Options.Option option : section.options()) {
			String key = option instanceof Options.Special ? (option.key.equals("twists") ? "twists" : null) : option.key;
			if (key != null && fresh.has(key)) now.add(key, fresh.get(key));
		}
		MatchpointClient.use(Settings.fromJson(now.toString()).keepOwner(s()));
		MatchpointClient.saveSettings();
		refresh();
	}

	// Undo

	/** Earlier settings, newest first, so Ctrl+Z can step back. Kept while the game runs. */
	private static final java.util.ArrayDeque<String> HISTORY = new java.util.ArrayDeque<>();
	private static String lastSeen;
	private int undoneAt = -100;

	private void watchForChanges() {
		String now = s().toJson();
		if (lastSeen != null && !now.equals(lastSeen)) {
			HISTORY.push(lastSeen);
			while (HISTORY.size() > 40) HISTORY.removeLast();
		}
		lastSeen = now;
	}

	private void undo() {
		watchForChanges();
		String before = HISTORY.poll();
		if (before == null) return;
		MatchpointClient.use(Settings.fromJson(before));
		lastSeen = before;
		MatchpointClient.saveSettings();
		undoneAt = ticks;
		refresh();
	}

	/** What depends on more than the settings alone. */
	private void addSpecial(Rows rows, String key) {
		switch (key) {
			case "loadout" -> rows.add(loadoutChoice(column));
			case "twists" -> addTwists(rows);
			case "items" -> addItems(rows);
			case "key" -> addKeys(rows);
			case "players" -> addPlayers(rows);
			case "handicaps" -> addHandicaps(rows);
			case "records" -> addRecords(rows);
			case "access" -> addAccess(rows);
			case "seeMenu" -> addSeeMenu(rows);
			case "gear" -> addGear(rows);
			case "powers" -> addPowers(rows);
			case "summary" -> {
				rows.add(new Cell.Pick("What summaries show", "comparator", column, s().roundParts.size() + " after a round, " + s().matchParts.size() + " after a match", !s().sameSummaries(new Settings()), () -> minecraft.gui.setScreen(new SummaryEditor(this, false, null, null)), null));
				rows.add(new Cell.Pick("The last summary", "paper", column, "Look at it again", false, () -> MatchpointClient.send("recap", "round"), null));
			}
			case "replays" -> rows.wide(Flat.builder(Component.literal("Watch the last match, or a saved one..."), b -> {
				close();
				MatchpointClient.send("replay", "");
			}).width(full()).icon(Glyph.FILM).tip("Everyone watches it").build());
			default -> {
			}
		}
	}

	/** How many games a night can have, each with what it's like. */
	static final List<Integer> NIGHTS = List.of(3, 5, 7, 10);

	/** What can't be taken, and the loadouts, each on a screen with room for every item. */
	private void addItems(Rows rows) {
		Settings s = s();
		LinearLayout row = LinearLayout.horizontal().spacing(GAP);
		int half = (full() - GAP) / 2;
		boolean ban = s.listMode == Settings.ListMode.BAN;
		row.addChild(new Cell.Pick(ban ? "Banned items" : "Allowed items", ban ? "barrier" : "lime_dye", half, s.items.size() + (s.items.size() == 1 ? " item" : " items"), !s.items.equals(new Settings().items), () -> minecraft.gui.setScreen(new BannedScreen(this)), null));
		int n = Loadouts.GAME.all().size();
		Cell.Pick loadouts = new Cell.Pick("Loadouts", "armor_stand", full() - half - GAP, n == 0 ? "None yet" : n + " made", false, () -> minecraft.gui.setScreen(new LoadoutsScreen(this)), null);
		loadouts.active = !friend();
		row.addChild(loadouts.tip(friend() ? "Only the owner can make these" : "Full sets of items to fight with"));
		rows.wide(row);
	}

	private void addTwists(Rows rows) {
		String names = s().twists.isEmpty() ? "None" : s().twists.size() > 3 ? s().twists.size() + " on" : String.join(", ", s().twists.stream().map(t -> t.label).toList());
		List<Twist> byGroup = java.util.Arrays.stream(Twist.values()).sorted(java.util.Comparator.comparing((Twist t) -> t.group)).toList();
		rows.wide(new Cell.Pick("Twists", s().twists.isEmpty() ? "firework_rocket" : Icons.twist(s().twists.iterator().next()), full(), names, !s().twists.isEmpty(), () -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "Pick as many twists as you want", byGroup, t -> s().twists.contains(t), t -> t.group.label, t -> t.label, t -> t.description, t -> {
			Twist.toggle(s().twists, t);
			changed();
		}, () -> {
			s().twists.clear();
			changed();
		})), () -> {
			s().twists.clear();
			changed();
			refresh();
		}).tip(s().twists.size() > 3 ? String.join(", ", s().twists.stream().map(t -> t.label).toList()) : null));
	}

	/** The keys of the mod itself, so nobody has to look for them among all the others. */
	private void addKeys(Rows rows) {
		rows.wide(key(MatchpointClient.OPEN, "Open this menu: ", full(), null));
		rows.add(key(MatchpointClient.PING, "Mark a spot for my team: ", column, "Marks what you're looking at"));
		rows.add(key(MatchpointClient.READY, "I'm ready: ", column, null));
		rows.add(key(MatchpointClient.NEXT, "Watch the next player: ", column, "When you're out"));
		rows.add(key(MatchpointClient.CLIP, "Clip that: ", column, "Puts it in the best moments"));
		rows.add(key(MatchpointClient.YOU, "My own page: ", column, null));
	}

	private AbstractWidget key(KeyMapping key, String what, int width, String help) {
		List<String> also = java.util.Arrays.stream(minecraft.options.keyMappings).filter(k -> k != key && !key.isUnbound() && k.same(key)).map(k -> Component.translatable(k.getName()).getString()).toList();
		Component name = listening == key ? Component.literal("> press a key <").withStyle(ChatFormatting.YELLOW) : key.isUnbound() ? Component.literal("no key") : key.getTranslatedKeyMessage().copy().withStyle(also.isEmpty() ? ChatFormatting.WHITE : ChatFormatting.RED);
		return Flat.builder(Component.literal(what).append(name), b -> {
			listening = key;
			refresh();
		}).width(width).tip(!also.isEmpty() ? "Also used for: " + String.join(", ", also) : listening == key ? "Escape means no key" : help).build();
	}

	private void bind(InputConstants.Key key) {
		listening.setKey(key);
		listening = null;
		KeyMapping.resetMapping();
		minecraft.options.save();
	}

	/** Which loadout everyone gets. Used on the Items page and next to the loadouts themselves. */
	AbstractWidget loadoutChoice(int width) {
		List<String> choices = new ArrayList<>(Loadouts.GAME.all().stream().map(l -> l.id).toList());
		if (choices.size() > 1) choices.addAll(List.of(Settings.RANDOM_LOADOUT, Settings.PLAYERS_CHOOSE));
		if (choices.isEmpty() && friend()) {
			Flat none = Flat.builder(Component.literal("No loadouts yet"), b -> {
			}).width(width).tip("Only the owner can make these").build();
			none.active = false;
			return none;
		}
		if (choices.isEmpty()) {
			return Flat.builder(Component.literal("Make a loadout..."), b -> {
				minecraft.gui.setScreen(new LoadoutsScreen(this));
			}).width(width).height(Cell.HEIGHT).icon(Glyph.SHIRT).build();
		}
		if (!choices.contains(s().loadout)) s().loadout = choices.getFirst();
		return cycle("Everyone gets", "armor_stand", choices, s().loadout, null, this::loadoutName, id -> switch (id) {
			case Settings.RANDOM_LOADOUT -> "A random loadout each round, the same for everyone.";
			case Settings.PLAYERS_CHOOSE -> "Players pick one in chat.";
			default -> "To give someone a different one, open the Players page.";
		}, id -> s().loadout = id, width);
	}

	private String loadoutName(String id) {
		if (id.equals(Settings.RANDOM_LOADOUT)) return "Surprise";
		if (id.equals(Settings.PLAYERS_CHOOSE)) return "Own choice";
		Loadout loadout = Loadouts.GAME.find(id);
		return loadout == null ? "Same as everyone" : loadout.name;
	}

	private void addPlayers(Rows rows) {
		int teams = s().teamCount();
		List<Integer> choices = new ArrayList<>(List.of(PLAYING));
		for (int i = 0; i < teams; i++) choices.add(i);
		choices.add(WATCHING);
		boolean loadouts = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && !Loadouts.GAME.all().isEmpty();
		for (State.PlayerInfo player : MatchpointClient.state.players) {
			int pick = s().teamPicks.getOrDefault(player.id(), PLAYING);
			int now = s().spectators.contains(player.id()) ? WATCHING : pick < teams ? pick : PLAYING;
			rows.add(cycle(player.name(), "player_head", choices, now, PLAYING, i -> i == WATCHING ? "Watching" : i == PLAYING ? teams > 0 ? "Any team" : "Playing" : Game.TEAM_NAMES.get(i), i -> null, i -> {
				if (i == WATCHING) s().spectators.add(player.id());
				else s().spectators.remove(player.id());
				if (i >= 0) s().teamPicks.put(player.id(), i);
				else if (i == PLAYING) s().teamPicks.remove(player.id());
			}, column));
			if (!loadouts) continue;
			List<String> ids = new ArrayList<>(List.of(""));
			Loadouts.GAME.all().forEach(l -> ids.add(l.id));
			String own = s().loadoutPicks.getOrDefault(player.id(), "");
			rows.add(cycle(player.name() + "'s loadout", "armor_stand", ids, ids.contains(own) ? own : "", "", this::loadoutName, id -> id.isEmpty() ? "Uses the loadout from the Items page." : "Only " + player.name() + " gets this one.", id -> {
				if (id.isEmpty()) s().loadoutPicks.remove(player.id());
				else s().loadoutPicks.put(player.id(), id);
			}, column));
		}
		if (MatchpointClient.state.players.size() < 2) {
			net.minecraft.client.server.IntegratedServer own = minecraft.getSingleplayerServer();
			if (own == null) return;
			if (own.isPublished()) rows.note("Your world is open. Friends in the same network find it under Multiplayer. They don't need the mod.");
			else {
				rows.wide(Flat.builder(Component.literal("Let friends in"), b -> {
					// If that doesn't work, the game's own page says why.
					if (own.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, net.minecraft.util.HttpUtil.getAvailablePort())) refresh();
					else minecraft.gui.setScreen(new net.minecraft.client.gui.screens.WorldOptionsScreen(this, minecraft.level));
				}).width(full()).icon(Glyph.DOOR_OPEN).tone(Look.GOOD).tip("Opens your world to LAN").build());
				rows.note("Anyone in the same network can join then. They don't need the mod.");
			}
			return;
		}
		// One click instead of going through everyone.
		rows.add(Flat.builder(Component.literal("Everyone plays"), b -> {
			s().spectators.clear();
			changed();
			refresh();
		}).width(column).build());
		if (teams > 0) rows.add(Flat.builder(Component.literal("Teams: all random"), b -> {
			s().teamPicks.clear();
			changed();
			refresh();
		}).width(column).tip("Random teams at the start").build());
	}

	private void addHandicaps(Rows rows) {
		for (State.PlayerInfo player : MatchpointClient.state.players) {
			if (s().useHandicaps) rows.add(handicap(player, Options.HANDICAP, s().handicaps, ""));
			if (s().useDamageHandicaps) rows.add(handicap(player, Options.DAMAGE_HANDICAP, s().damageHandicaps, " damage"));
		}
	}

	private AbstractWidget handicap(State.PlayerInfo player, Options.Number number, java.util.Map<String, Integer> handicaps, String what) {
		return slider(player.name() + what, what.isEmpty() ? "red_dye" : "diamond_sword", number, () -> handicaps.getOrDefault(player.id(), 0), v -> {
			if (v == 0) handicaps.remove(player.id());
			else handicaps.put(player.id(), v);
		}, 0, null, column);
	}

	private void addRecords(Rows rows) {
		List<String> records = MatchpointClient.state.records;
		if (records.isEmpty()) {
			rows.note("No records yet. Play a round first.");
			return;
		}
		records.forEach(rows::note);
		if (!friend()) rows.add(sure("Clear records", null, column, () -> MatchpointClient.send("clearRecords", "")));
	}

	// Owner

	private List<State.PlayerInfo> friends() {
		String me = minecraft.player.getStringUUID();
		return MatchpointClient.state.players.stream().filter(p -> !p.id().equals(me)).toList();
	}

	private static final List<String> ACCESS = List.of("Just play", "Start games", "Change settings", "Start games and change settings");

	/** What friends may do, in one line. Each friend's own page can say something else for them. */
	private void addAccess(Rows rows) {
		int now = (s().allMayStart ? 1 : 0) + (s().allMayChange ? 2 : 0);
		String who = friends().isEmpty() ? "Friends can" : "New friends can";
		rows.wide(cycle(who, "oak_sign", List.of(0, 1, 2, 3), now, 3, ACCESS::get, k -> friends().isEmpty() ? null : "For just one friend, click their name below", k -> {
			s().allMayStart = (k & 1) != 0;
			s().allMayChange = (k & 2) != 0;
		}, full()));
	}

	private void addSeeMenu(Rows rows) {
		rows.add(Flat.builder(Component.literal("See their menu"), b -> {
			MatchpointClient.saveSettings();
			MatchpointClient.sync();
			close();
			MatchpointClient.send("menu", "preview");
		}).width(column).tip("What they see without the mod").build());
	}

	/** One click for everything in it. */
	static void give(Loadout gear) {
		power("gear", null, Settings.GSON.toJson(gear));
	}

	private void addGear(Rows rows) {
		List<Loadout> all = Loadouts.MINE.all();
		for (Loadout gear : all.subList(0, Math.min(QUICK_GEAR, all.size()))) {
			rows.add(Flat.builder(Component.literal("Get " + font.plainSubstrByWidth(gear.name, column - 40)).withStyle(ChatFormatting.LIGHT_PURPLE), b -> give(gear)).width(column).build());
		}
		rows.wide(Flat.builder(Component.literal(all.isEmpty() ? "Make my first gear..." : "Change or add gear..."), b -> minecraft.gui.setScreen(new GearScreen(this)))
			.width(full()).tip("Only for you").build());
	}

	static void power(String what, String player, String text) {
		JsonObject json = new JsonObject();
		json.addProperty("do", what);
		if (player != null) json.addProperty("player", player);
		if (text != null) json.addProperty("text", text);
		MatchpointClient.send("owner", json.toString());
	}

	/** One line per player. Everything you can do to them is on their own page, so this page stays short. */
	private void addPowers(Rows rows) {
		// Recent powers, one click each, newest first.
		List<String> recent = MatchpointClient.state.recent == null ? List.of() : MatchpointClient.state.recent;
		for (int i = 0; i < recent.size(); i++) {
			String index = String.valueOf(i);
			rows.wide(Flat.builder(Component.literal("Again: " + recent.get(i)).withStyle(i == 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GREEN), b -> power("again", null, index)).width(full()).build());
		}
		LinearLayout all = LinearLayout.horizontal().spacing(GAP);
		int half = (full() - GAP) / 2;
		all.addChild(Flat.builder(Component.literal("Everyone at once..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.ALL))).width(half).icon(Glyph.ZAP).build());
		all.addChild(Flat.builder(Component.literal("The world..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.WORLD))).width(half).icon(Glyph.GLOBE).tip("Time, weather and game speed").build());
		rows.wide(all);
		for (State.PlayerInfo player : MatchpointClient.state.players) rows.add(new Person(column, player, () -> minecraft.gui.setScreen(new PowersScreen(this, player.id()))));
		if (friends().isEmpty()) rows.note("Your friends show up here when they join. Click one to use your powers on them.");
	}

	/** Every item the creative menu can find, so potions and enchanted books come in all their kinds. */
	List<ItemStack> creativeItems() {
		CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), false, minecraft.level.registryAccess());
		return List.copyOf(CreativeModeTabs.searchTab().getSearchTabDisplayItems());
	}

	private boolean nothingAllowed() {
		return s().usesItems() && s().gatherMode.picking() && s().listMode == Settings.ListMode.ONLY_ALLOW && s().items.isEmpty();
	}

	/** For the screens that open from here. */
	Settings settings() {
		return s();
	}

	void changedElsewhere() {
		changed();
	}

	// Building blocks

	/** Everything under the header, which scrolls when it doesn't fit. */
	private final class Page {
		final GridLayout content = new GridLayout().spacing(GAP);
		final Rows rows = new Rows(content.createRowHelper(columns));
		Scroller scroll;

		void show() {
			int left = x0 + side + 14, top = y0 + HEADER;
			scroll = addRenderableWidget(new Scroller(content, left, top, middleEnd() - left + 2, y0 + high - (card == 0 ? FOOTER : 1) - top));
		}
	}

	private final class Rows {
		private final GridLayout.RowHelper rows;

		Rows(GridLayout.RowHelper rows) {
			this.rows = rows;
		}

		void add(AbstractWidget widget) {
			rows.addChild(widget);
		}

		void wide(net.minecraft.client.gui.layouts.LayoutElement element) {
			rows.addChild(element, columns);
		}

		/** A quiet explanation, on as many lines as it needs. */
		void note(String text) {
			wide(new Still.Note(full(), Component.literal(text)));
		}

		void label(String text) {
			wide(new Still.Heading(full(), text));
		}
	}

	/** Someone who's here, with how they're doing. Everything the owner can do to them is behind it. */
	private static final class Person extends Piece {
		private final State.PlayerInfo player;
		private final Runnable onPress;

		Person(int width, State.PlayerInfo player, Runnable onPress) {
			super(width, Cell.HEIGHT, Component.literal(player.name() + "..."));
			this.player = player;
			this.onPress = onPress;
			tip(PowersScreen.line(player) + "\n\nMove, heal, freeze or prank them, and more.");
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Draw.round(g, getX(), getY(), width, height, 5, Look.mix(Look.CARD, Look.CARD_OVER, over));
			if (over > 0) Draw.ring(g, getX(), getY(), width, height, 5, Look.fade(Look.GOLD, over * 0.7f));
			Look.face(g, player.id(), getX() + 8, getY() + 7, 16);
			Type.STRONG.at(g, Type.STRONG.cut(player.name() + (player.owner ? " (you)" : ""), width - 50), getX() + 32, getY() + 12.5f, Look.TEXT);
			Type.SMALL.at(g, Type.SMALL.cut(PowersScreen.about(player), width - 50), getX() + 32, getY() + 23, Look.QUIET);
			Type.BODY.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 10 + over, getY() + height / 2f, Look.mix(Look.FAINT, Look.TEXT, over));
		}
	}

	/** The game that's chosen now, large, where there's no room for {@link Poster}. */
	private static final class Banner extends Piece {
		private final String name, line;
		private final ItemStack icon;
		private final int tint;
		private final Runnable onPress;

		Banner(int width, String name, String line, String icon, int tint, Runnable onPress) {
			super(width, 42, Component.literal("Chosen: " + name));
			this.name = name;
			this.line = line;
			this.icon = Look.picture(icon);
			this.tint = tint;
			this.onPress = onPress;
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		float round() {
			return 7;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Draw.round(g, getX(), getY(), width, height, 7, Look.mix(Look.CARD, tint, 0.18f + 0.06f * over));
			Draw.ring(g, getX(), getY(), width, height, 7, Look.fade(tint, 0.4f + 0.4f * over));
			Draw.round(g, getX() + 7, getY() + 7, 28, 28, 7, Look.mix(Look.DEEP, tint, 0.25f));
			Look.item(g, icon, getX() + 13, getY() + 13, 1);
			Type.TITLE.at(g, Type.TITLE.cut(name, width - 66), getX() + 43, getY() + 18, Look.TEXT);
			Type.SMALL.at(g, Type.SMALL.cut(line, width - 56), getX() + 43, getY() + 31, Look.mix(Look.QUIET, tint, 0.3f));
			Type.TITLE.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 13 + over * 2, getY() + 14, Look.mix(Look.QUIET, Look.TEXT, over));
		}
	}

	private AbstractWidget toggle(String label, String icon, boolean value, boolean normal, Consumer<Boolean> onChange, String help, int width) {
		return new Cell.Switch(label, icon, width, value, normal, v -> {
			onChange.accept(v);
			changed();
		}).tip(help);
	}

	private <T> AbstractWidget cycle(String label, String icon, List<T> values, T value, T normal, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width) {
		return new Cell.Cycle<>(label, icon, width, values, value, normal, name, help, v -> {
			onChange.accept(v);
			changed();
		});
	}

	/** Opens a list with an explanation for every choice. */
	private <T> AbstractWidget pick(String label, String icon, List<T> values, T value, T normal, Function<T, String> name, Function<T, String> help, Function<T, String> hint, Consumer<T> onChange, int width, Function<T, String> group) {
		Consumer<T> choose = v -> {
			onChange.accept(v);
			changed();
			refresh();
		};
		return new Cell.Pick(label, icon, width, name.apply(value), !value.equals(normal), () -> minecraft.gui.setScreen(new ChoiceScreen<>(this, label, values, value, name, help, choose).grouped(group)), () -> choose.accept(normal)).tip(hint.apply(value));
	}

	private AbstractWidget slider(String label, String icon, Options.Number number, IntSupplier get, IntConsumer set, int normal, String help, int width) {
		List<Integer> stops = number.stops(s());
		IntConsumer onChange = v -> {
			set.accept(v);
			changed();
		};
		return new SettingSlider(label, icon, width, stops, get.getAsInt(), normal, number::text, onChange,
			() -> minecraft.gui.setScreen(new NumberScreen(this, label, stops.getFirst(), stops.getLast(), get.getAsInt(), normal, number::text, v -> {
				onChange.accept(v);
				refresh();
			}))).tip(help);
	}

	/** Asks once more before something that can't be undone. */
	static Flat sure(String label, String help, int width, Runnable action) {
		return Sure.button(label, help, width, action);
	}

	/** The same for Stop during a fight. */
	private static long stopArmedUntil;

	private static boolean stopArmed() {
		return System.currentTimeMillis() < stopArmedUntil;
	}

	static boolean armed() {
		return Sure.asking();
	}

	// Footer

	private void act(String action) {
		MatchpointClient.saveSettings();
		if (friend()) {
			if (action.equals("start")) MatchpointClient.send("friendstart", "");
			else MatchpointClient.send("friendcontrol", action);
			return;
		}
		if (!action.equals("start")) {
			MatchpointClient.send(action, "");
			return;
		}
		MatchpointClient.send(action, MatchpointClient.complete(s()));
	}

	private void askReset() {
		Question question = new Question(this, "Reset the world?", "Blocks, chests, mobs and players go back to how they were before the game." + (friend() ? "" : " Or keep the changes: the world stays as it is, and everyone still gets their items back."));
		question.answer("Cancel", null, 0, null);
		// Keeping the changes is the owner's call.
		if (!friend()) question.answer("Keep changes", null, 0, () -> {
			act("keep");
			close();
		});
		question.answer("Reset world", null, Look.GOOD, () -> {
			act("reset");
			close();
		});
		minecraft.gui.setScreen(question);
	}

	private void close() {
		minecraft.gui.setScreen(null);
	}

	/** What the status line's tooltip says, so it's only replaced when it changes. */
	private String statusTip = "";

	/** The buttons on the card that do nothing right now aren't there, so nothing on it is grey. */
	private void placeFooter() {
		if (card == 0) return;
		int x = x0 + wide - card, w = card - 16, bottom = y0 + high - 16;
		boolean two = middle.active && reset.active, any = middle.active || reset.active;
		middle.setVisible(middle.active);
		reset.setVisible(reset.active);
		int half = (w - GAP) / 2, top = bottom - 32 - (any ? 25 : 0);
		middle.setPosition(x, bottom - 20);
		middle.setWidth(two ? half : w);
		reset.setPosition(two ? x + half + GAP : x, bottom - 20);
		reset.setWidth(two ? w - half - GAP : w);
		go.setPosition(x, top);
		boolean live = MatchpointClient.state.phase != Phase.IDLE;
		status.setVisible(live && !status.getMessage().getString().isEmpty());
		status.setPosition(x + 3, top - 25);
		poster.until(top - (live ? 28 : 4));
		boolean may = mayChange() && !live && poster.botsAt() > 0;
		more.setVisible(may);
		fewer.setVisible(may && s().bots > 0);
		more.setPosition(x + w - 20, poster.botsAt());
		fewer.setPosition(x + w - 42, poster.botsAt());
	}

	/** From the card: a bot more or less. */
	private void bots(int by) {
		s().bots = Math.clamp(s().bots + by, 0, dev.matchpoint.Bots.MOST);
		changed();
		if (at == HOME || at == GAME) refresh();
	}

	private void updateFooter() {
		if (go == null) return;
		State state = MatchpointClient.state;
		boolean busy = state.phase.running() || state.phase == Phase.RESTORING;
		boolean noLoadout = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && Loadouts.GAME.all().isEmpty();
		boolean fighting = state.phase == Phase.FIGHT;
		go.active = state.canExtend || fighting || !busy && !nothingAllowed() && !noLoadout;
		// Only why it can't start. What it does is on it.
		go.tip((go.active || busy ? null : noLoadout ? "Make a loadout on the Items page first" : nothingAllowed() ? "Allow an item on the Items page first" : null));
		boolean island = state.phase == Phase.LOBBY;
		String label = island ? "More time" : state.canExtend ? "+1 minute" : fighting ? state.paused ? "Resume" : "Pause" : state.nextRound ? "Next round" : state.phase == Phase.ENDED ? "Play again" : "Go!";
		go.setMessage(Component.literal(label));
		boolean gathering = state.phase == Phase.GATHER;
		middle.active = state.phase.running() || state.nextRound;
		boolean asking = fighting && stopArmed();
		middle.setMessage(asking ? Component.literal("Sure?").withStyle(ChatFormatting.RED) : Component.literal(gathering ? "Fight now" : island ? "End the night" : state.nextRound ? "End match" : "Stop"));
		middle.tip((!middle.active ? null : island ? "Whoever has the most stars wins" : gathering || state.nextRound ? null : "Nobody wins"));
		reset.active = state.canReset;
		if (friend()) {
			// Only what the owner lets them do.
			if (!state.mayStart && !state.canExtend && state.phase != Phase.FIGHT) go.active = false;
			if ((state.canExtend || state.phase == Phase.FIGHT) && !state.mayStop) go.active = false;
			if (!state.mayStop) {
				middle.active = false;
				reset.active = false;
			}
		}
		reset.tip(state.canReset ? "Puts the world back" : null);
		String live = state.live == null ? "" : state.live;
		String text = state.phase == Phase.IDLE ? summary() : (state.match.isEmpty() ? "" : state.match + ", ") + (state.nextRound ? live.isEmpty() ? "The next round starts in a moment" : live : state.phase.label + (live.isEmpty() ? "" : ", " + live))
			+ (state.changedBlocks > 0 ? ", " + state.changedBlocks + " blocks changed" : "");
		if (ticks - undoneAt < 40) text = "Change undone";
		Component message = ticks - undoneAt < 40 ? Component.literal(text).withStyle(ChatFormatting.YELLOW) : Component.literal(text);
		status.setMessage(message);
		// The line can be cut off on a small window, so hovering shows all of it.
		String tip = font.width(text) <= status.getWidth() ? "" : text;
		if (!tip.equals(statusTip)) {
			statusTip = tip;
			status.tip(tip.isEmpty() ? null : tip);
		}
	}

	private String summary() {
		long playing = MatchpointClient.state.players.stream().filter(p -> !s().spectators.contains(p.id())).count();
		int bots = s().bots;
		return playing + (playing == 1 ? " player" : " players") + (bots > 0 ? " and " + (s().botsMakeRoom ? Math.max(0, bots - Math.max(0, playing - 1)) : bots) + (bots == 1 ? " bot" : " bots") : "") + ", " + s().summary();
	}

	/** Everything the pages show that can change by itself. */
	private String nowShowing() {
		State state = MatchpointClient.state;
		// The Owner page also shows everyone's health and kills, so keep those fresh there.
		String about = at == FIRST + OWNER_TAB ? state.players.stream().map(p -> p.about).toList().toString() + state.recent : "";
		return state.players.toString() + about + state.records + (state.phase == Phase.FIGHT);
	}

	/** Whether keys go into a text box now. */
	private boolean typing() {
		GuiEventListener focused = getFocused();
		while (focused instanceof ContainerEventHandler container && container.getFocused() != null) focused = container.getFocused();
		return focused instanceof EditBox;
	}

	/** Another screen may have changed something, such as a new setup. */
	@Override
	public void added() {
		super.added();
		// Whatever opened that screen was let go of there.
		mouseDown = false;
		refreshSoon();
	}

	@Override
	public void tick() {
		// Someone who isn't the owner, and whom the owner doesn't let use the menu any more, can't keep it open.
		if (!MatchpointClient.state.allowed && !friend()) {
			onClose();
			return;
		}
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		if (at == STATS && ticks % 100 == 0) StatsTab.ask();
		if (ticks % 5 == 0) watchForChanges();
		// They changed something, so on to the next step. Not while they're still dragging.
		if (Tour.step() == 1 && tourFrom != null && !mouseDown && !typing() && !tourFrom.equals(s().toJson())) {
			scrolledTo.remove(GAME);
			page = null;
			Tour.did(1, getHovered());
			rebuildWidgets();
		}
		if ((at == FIRST + OWNER_TAB || at == FIRST + PLAYERS_TAB) && !nowShowing().equals(shownFor)) refreshSoon();
		if (refreshWanted && !mouseDown && !typing() && !armed()) refresh();
		updateFooter();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean control = minecraft.hasControlDown();
		if (listening == null && control && event.key() == InputConstants.KEY_Z && !typing()) {
			undo();
			return true;
		}
		if (listening == null && control && event.isConfirmation() && go != null && go.active) {
			pressGo();
			return true;
		}
		if (listening == null && control && event.key() == InputConstants.KEY_F) {
			minecraft.gui.setScreen(new FindScreen(this));
			return true;
		}
		if (listening != null) {
			bind(event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
			refresh();
			return true;
		}
		// The number keys go straight to a page: 1 is Home, 2 the chosen game, and so on.
		if (!typing() && !control && event.key() >= InputConstants.KEY_0 && event.key() <= InputConstants.KEY_9) {
			int to = event.key() == InputConstants.KEY_0 ? 9 : event.key() - InputConstants.KEY_1;
			if (to < pages()) {
				openPage(to);
				return true;
			}
		}
		// The key that opens this also closes it.
		if (!typing() && MatchpointClient.OPEN.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** The world keeps running, so the panel always shows what is really happening. */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		if (page != null) scrolledTo.put(at, page.scroll.getScrollAmount());
		MatchpointClient.saveSettings();
	}

	/** How far down each page was, so the panel opens where you left it. */
	private static final java.util.Map<Integer, Double> scrolledTo = new java.util.HashMap<>();

	@Override
	public void onClose() {
		Tour.stop();
		minecraft.gui.setScreen(parent);
	}
}
