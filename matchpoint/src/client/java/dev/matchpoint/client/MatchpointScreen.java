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
import dev.matchpoint.Place;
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
	/** The bar with the tabs at the top, and where what's under it begins. */
	private static final int BAR = 28, HEADER = BAR + 8;
	static final int HOME = 0, GAME = 1, STATS = 2, FIRST = 3;
	/** The number of the Owner page, counted like {@link Options#PAGES}. */
	static final int OWNER_TAB = Options.page("Owner");
	private static final int OWNER = FIRST + OWNER_TAB, PLAYERS_TAB = Options.page("Players");
	private static final int PLAYING = -1;
	private static final int WATCHING = -2;
	/** This many presets are on the first page right away. The rest are a click further. */
	private static final int QUICK_PRESETS = 8;
	/** The same for the owner's own gear. */
	private static final int QUICK_GEAR = 4;

	/** Kept between openings, so the panel opens where you left it. */
	private static int at;
	/** Which page of settings was seen last. */
	private static int tab = 3;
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
	/** How many of someone's own settings show before More. */
	private static final int OWN = 4;
	/** Whether someone clicked More on this page. */
	private static boolean everything;
	private Poster poster;
	private Still.Words status;
	private Page page;

	/** Where everything is. The window grows with the screen, up to a point. */
	private int x0, y0, wide, high, card, columns, column;
	/** Where the name in the bar ends, or 0 when there's no room for it. */
	private int named;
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

	/** Someone who may neither change nor start anything. They get what's about themselves. */
	private static boolean guest() {
		return friend() && !MatchpointClient.state.menu;
	}

	/** Every page there is for whoever is looking. Only the owner ever gets the Owner page, whatever the server said before. */
	static List<Integer> pages() {
		if (guest()) return List.of(GAME, STATS, FIRST + Options.PAGES.indexOf(Options.DISPLAY));
		return java.util.stream.IntStream.range(0, FIRST + (MatchpointClient.state.allowed ? Options.PAGES.size() : OWNER_TAB)).boxed().toList();
	}

	/** That page, or the first one there is when it isn't for them. */
	private static int page(int wanted) {
		return pages().contains(wanted) ? wanted : pages().getFirst();
	}

	@Override
	void build() {
		MatchpointClient.send("state", "");
		if (at == STATS) StatsTab.ask();
		visible = Options.visible(s());
		if (Tour.due()) Tour.begin();
		if (Tour.step() == 0) at = HOME;
		else if (Tour.step() == 1 || Tour.step() == 2) at = GAME;
		if (Tour.step() != 1) tourFrom = null;
		else if (tourFrom == null) tourFrom = s().toJson();
		at = page(at);
		if (at >= FIRST && at != OWNER) tab = at;
		lit.clear();
		keep = null;

		wide = Math.min(width - 16, 780);
		high = Math.min(height - 14, 440);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		card = wide >= 540 ? Math.clamp(wide * 3 / 10, 160, 216) : 0;
		int room = wide - 26 - (card == 0 ? 0 : card + 4);
		columns = Math.clamp(room / 142, 1, 3);
		column = (room - 6 - GAP * (columns - 1)) / columns;

		addPages(addTools());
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
		Draw.round(g, x0 + 1, y0 + 1, wide - 2, BAR, Look.WINDOW_ROUND, Look.SIDE, Draw.TOP);
		Draw.rect(g, x0 + 1, y0 + BAR + 0.5f, wide - 2, 0.5f, Look.EDGE);
		// The name, with a light next to it that's on while a game is.
		Phase phase = MatchpointClient.state.phase;
		boolean on = phase != Phase.IDLE;
		float beat = on ? Motion.wave(1.4) : 0;
		float dx = x0 + 13, dy = y0 + 1 + BAR / 2f;
		if (named > 0) {
			if (on) Draw.circle(g, dx, dy, 3 + 3 * beat, Look.fade(Look.accent(), 0.35f * (1 - beat)));
			Draw.circle(g, dx, dy, 3, on ? Look.accent() : 0xFF515459);
			Type.STRONG.left(g, Component.literal("Matchpoint"), dx + 9, dy, named, Look.TEXT);
		}
		if (card == 0) Draw.rect(g, x0 + 1, y0 + high - FOOTER, wide - 2, 0.5f, Look.EDGE);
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
		if (Tour.step() < 0 || Tour.step() > 1 || litNow().isEmpty()) return;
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
		if (Tour.step() < 2) {
			at[1] = Math.max(at[1], page.scroll.getY());
			at[3] = Math.min(at[3], page.scroll.getBottom());
			if (at[3] - at[1] < 6) at[1] = at[3] = Math.clamp(at[1], page.scroll.getY(), page.scroll.getBottom());
		}
		return at;
	}

	private record Tab(String label, String icon, int to) {
	}

	/** The tabs along the top. Nobody but the owner has the last one. */
	private void addPages(int end) {
		List<Tab> tabs = java.util.stream.Stream.of(new Tab("Home", "compass", HOME), new Tab("This game", "diamond_sword", GAME), new Tab("Stats", "book", STATS), new Tab("Settings", "comparator", lastTab()), new Tab("Owner", "nether_star", OWNER)).filter(t -> pages().contains(t.to)).toList();
		int words = tabs.stream().mapToInt(t -> Nav.width(t.label, false)).sum(), pictures = tabs.stream().mapToInt(t -> Nav.width(t.label, true)).sum(), name = (int) Math.ceil(Type.STRONG.width("Matchpoint")), room = end - x0 - 6;
		// A small window has no room for the name, and an even smaller one none for the pictures.
		named = pictures + name + 34 <= room ? name : 0;
		boolean both = pictures <= room;
		int x = x0 + 5 + (named > 0 ? name + 29 : 0), squeeze = both ? 0 : Math.max(0, (int) Math.ceil((words - room) / (double) tabs.size()));
		for (Tab t : tabs) {
			int each = Nav.width(t.label, both) - squeeze;
			addRenderableWidget(new Nav(x, y0 + 1, each, BAR, t.label, both ? t.icon : null, t.to == at || t.to == lastTab() && at >= FIRST && at != OWNER, () -> openPage(t.to)));
			x += each;
		}
	}

	/** The page of settings that was open last, or the first one there is. */
	private static int lastTab() {
		return pages().contains(tab) && tab != OWNER ? tab : pages().stream().filter(p -> p >= FIRST && p != OWNER).findFirst().orElse(FIRST);
	}

	/** Every kind of setting, next to each other. */
	private void addTabs(Rows rows) {
		List<Integer> all = pages().stream().filter(p -> p >= FIRST && p != OWNER).toList();
		if (all.size() < 2) return;
		chips(rows, all.stream().map(p -> Options.PAGES.get(p - FIRST).title()).toList(), all.indexOf(at), i -> openPage(all.get(i)));
	}

	/** Buttons next to each other, each as wide as its word needs. In two rows when there's no room for them in one. */
	private List<Flat> chips(Rows rows, List<String> labels, int chosen, IntConsumer press) {
		int count = labels.size(), gap = 4, words = labels.stream().mapToInt(l -> (int) Math.ceil(Type.STRONG.width(l))).sum();
		int perRow = words + count * 12 + gap * (count - 1) <= full() ? count : (count + 1) / 2;
		List<Flat> all = new ArrayList<>();
		for (int from = 0; from < count; from += perRow) {
			List<String> these = labels.subList(from, Math.min(count, from + perRow));
			LinearLayout row = LinearLayout.horizontal().spacing(gap);
			int left = full() - gap * (these.size() - 1), rest = left - these.stream().mapToInt(l -> (int) Math.ceil(Type.STRONG.width(l))).sum();
			for (int i = 0; i < these.size(); i++) {
				int at = from + i, wide = i == these.size() - 1 ? left : (int) Math.ceil(Type.STRONG.width(these.get(i))) + rest / these.size();
				left -= wide;
				Flat flat = Flat.builder(Component.literal(these.get(i)), b -> press.accept(at)).width(wide).height(19).build();
				flat.chosen = at == chosen;
				row.addChild(flat);
				all.add(flat);
			}
			rows.wide(row);
		}
		return all;
	}

	/** Where what's in the middle ends, and the card on the right begins. */
	private int middleEnd() {
		return x0 + wide - 12 - (card == 0 ? 0 : card + 2);
	}

	/** What you can do from everywhere, at the right end of the bar. Says where that begins. */
	private int addTools() {
		int x = x0 + wide - 25, y = y0 + 1 + (BAR - 20) / 2;
		addRenderableWidget(icon("Done", Glyph.X, x, y, "Close (Esc)", b -> onClose()));
		if (!mayChange()) return x - 4;
		addRenderableWidget(icon("Find", "spyglass", x -= 23, y, "Find (Ctrl+F)", b -> minecraft.gui.setScreen(new FindScreen(this))));
		back = addRenderableWidget(icon("Undo the last change", Glyph.UNDO_2, x -= 23, y, "Undo (Ctrl+Z)", b -> undo()));
		back.active = !HISTORY.isEmpty();
		// Its place stays free on the other pages, so nothing else moves.
		x -= 23;
		if (at == GAME) keep = addRenderableWidget(icon("Save this game", "writable_book", x, y, "Save as a preset", b -> minecraft.gui.setScreen(PresetScreen.make(this, () -> Tour.did(2, null)))));
		return x - 4;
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
			act(MatchpointClient.state.phase == Phase.EDITING ? "stop" : idle() ? "lobby" : MatchpointClient.state.phase == Phase.GATHER ? "skip" : "stop");
			close();
		};
		statusTip = "";
		if (card > 0) {
			int x = x0 + wide - card - 8, y = y0 + BAR + 9, tall = high - BAR - 17, w = card - 16, bottom = y + tall - 8;
			poster = addRenderableWidget(new Poster(x, y, card, tall, name(), s(), () -> openPage(GAME)));
			status = addRenderableWidget(new Still.Words(x + 10, bottom - 78, w - 4, 20, Component.empty(), Look.mix(Look.accent(), 0xFFFFFFFF, 0.4f)).type(Type.SMALL));
			go = addRenderableWidget(Flat.builder("Go!", b -> pressGo()).bounds(x + 8, bottom - 32, w, 32).tone(Look.GOOD).main().icon(Glyph.PLAY).build());
			middle = addRenderableWidget(Flat.builder("Stop", stop).height(20).build());
			reset = addRenderableWidget(Flat.builder("Reset world", b -> askReset()).height(20).build());
			more = addRenderableWidget(Flat.builder("One more bot", b -> bots(1)).bounds(x + card - 28, y, 18, 18).icon(Glyph.PLUS).alone().tip("One more bot").build());
			fewer = addRenderableWidget(Flat.builder("One bot less", b -> bots(-1)).bounds(x + card - 50, y, 18, 18).icon(Glyph.MINUS).alone().tip("One bot less").build());
			return;
		}
		int left = x0 + 12, y = y0 + high - FOOTER + 6;
		int each = Math.min(76, (wide - 22 - GAP * 2) / 3), x = x0 + wide - 10 - each * 3 - GAP * 2;
		status = addRenderableWidget(new Still.Words(left, y, Math.max(0, x - left - 6), 20, Component.empty(), Look.QUIET).type(Type.SMALL));
		go = addRenderableWidget(Flat.builder("Go!", b -> pressGo()).bounds(x + (each + GAP) * 2, y, each, 20).tone(Look.GOOD).main().icon(Glyph.PLAY).build());
		middle = addRenderableWidget(Flat.builder("Stop", stop).bounds(x + each + GAP, y, each, 20).build());
		reset = addRenderableWidget(Flat.builder("Reset world", b -> askReset()).bounds(x, y, each, 20).build());
	}

	private Flat flat(String label, int width, Flat.OnPress onPress, String help) {
		return Flat.builder(Component.literal(label), onPress).width(width).tip(help).build();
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
		if (!Options.visible(s()).equals(visible)) refreshSoon();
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
		if (at != page(to)) everything = false;
		at = page(to);
		rebuildWidgets();
	}

	/** Opens the page a setting is on and picks it out, for Find. */
	void jumpTo(int to, String... labels) {
		openPage(FIRST + to);
		AbstractWidget hit = find(labels);
		if (hit == null && !everything) {
			everything = true;
			rebuildWidgets();
			hit = find(labels);
		}
		if (hit == null) return;
		page.scroll.setScrollAmount(Math.max(0, hit.getY() - page.scroll.getY() - 30));
		setFocused(hit);
	}

	private AbstractWidget find(String... labels) {
		AbstractWidget[] hit = new AbstractWidget[1];
		for (String label : labels) page.content.visitWidgets(w -> {
			if (hit[0] == null && w.getMessage().getString().startsWith(label)) hit[0] = w;
		});
		return hit[0];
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
		if (card == 0) rows.wide(new Banner(full(), name(), icon(), () -> openPage(GAME)));

		List<Flat> kinds = chips(rows, Mode.GROUPS.stream().map(g -> g.label).toList(), group, i -> {
			group = i;
			refresh();
		});
		lit.addAll(kinds);
		for (Mode mode : Mode.in(Mode.GROUPS.get(group))) {
			Tile tile = able(Tile.of(mode, column, mode.goal() == s.goal, () -> choose(mode)));
			rows.add(tile);
			lit.add(tile);
		}

		rows.label("My presets");
		List<Presets.Shown> presets = MatchpointClient.presets;
		for (Presets.Shown preset : everyPreset ? presets : presets.subList(0, Math.min(QUICK_PRESETS, presets.size()))) {
			boolean chosen = preset == now;
			rows.add(able(Tile.of(preset, column, chosen, chosen && changed, () -> {
				if (!chosen) MatchpointClient.preset("use", preset.id, "", "", "");
				else openPage(GAME);
			}, () -> minecraft.gui.setScreen(PresetScreen.of(this, preset)))));
		}
		String gone = MatchpointClient.state.presetGone;
		boolean more = presets.size() > QUICK_PRESETS, undo = !friend() && gone != null && !gone.isEmpty();
		int each = 1 + (more ? 1 : 0) + (undo ? 1 : 0), wide = (full() - GAP * (each - 1)) / each;
		LinearLayout own = LinearLayout.horizontal().spacing(GAP);
		own.addChild(able(keeping(wide)));
		if (more) own.addChild(Flat.builder(everyPreset ? "Show fewer" : "All " + presets.size(), b -> {
			everyPreset = !everyPreset;
			refresh();
		}).width(wide).icon(everyPreset ? Glyph.CHEVRON_UP : Glyph.CHEVRON_DOWN).build());
		if (undo) own.addChild(Flat.builder("Undo delete: " + gone, b -> MatchpointClient.preset("back", "", "", "", "")).width(wide).icon(Glyph.UNDO_2).build());
		rows.wide(own);
		return page;
	}

	/** The button that makes a preset of what's chosen now. */
	private Flat keeping(int width) {
		return Flat.builder("Save this game...", b -> minecraft.gui.setScreen(PresetScreen.make(this, null))).width(width).icon("writable_book").build();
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
		List<AbstractWidget> own = addDeeds(rows);
		if (!own.isEmpty() && !now.options(s).isEmpty()) rows.label("Settings");
		if (changed) {
			LinearLayout row = LinearLayout.horizontal().spacing(GAP);
			int half = (full() - GAP) / 2;
			if (preset.mine) row.addChild(able(Flat.builder("Save changes", b -> MatchpointClient.preset("update", preset.id, "", "", "")).width(half).icon("writable_book").build()));
			row.addChild(able(Flat.builder("Undo changes", b -> MatchpointClient.preset("use", preset.id, "", "", "")).width(preset.mine ? full() - half - GAP : full()).icon(Glyph.UNDO_2).build()));
			rows.wide(row);
		}
		List<Options.Option> options = now.options(s);
		for (Options.Option option : options) if (!option.wide) add(rows, option);
		for (Options.Option option : options) if (option.wide) add(rows, option);
		page.content.visitWidgets(w -> {
			if ((w instanceof Cell || w instanceof Piece && !(w instanceof Flat)) && !own.contains(w)) lit.add(w);
		});
		if (mayChange()) rows.wide(Sure.button("Start over", "Resets all settings", full(), () -> {
			watchForChanges();
			MatchpointClient.use(Mode.fresh(s()));
			MatchpointClient.saveSettings();
			refresh();
		}).quiet());
		lock(page);
		own.forEach(w -> w.active = true);
		return page;
	}

	/** What this player can do right now, such as being ready or watching someone else. Nothing between games, since the owner has a page about who plays. */
	private List<AbstractWidget> addDeeds(Rows rows) {
		State state = MatchpointClient.state;
		if (state.phase == Phase.IDLE && mayChange()) return List.of();
		List<AbstractWidget> all = new ArrayList<>();
		String of = "";
		for (dev.matchpoint.Deed deed : state.deeds) {
			if (!deed.of.equals(of)) rows.label(deed.of.equals("map") ? "Vote for a map" : "Pick a loadout");
			of = deed.of;
			Act act = new Act(column, deed);
			all.add(act);
			rows.add(act);
		}
		return all;
	}

	/** One of those. */
	private static final class Act extends Cell {
		private final dev.matchpoint.Deed deed;

		Act(int width, dev.matchpoint.Deed deed) {
			super(deed.name, deed.icon.startsWith("head:") ? "player_head" : deed.icon, width);
			this.deed = deed;
			changed = deed.on;
			if (deed.now.isEmpty()) setMessage(Component.literal(deed.name));
			else rename();
			tip(deed.tip.length() > Hints.LONGEST ? null : deed.tip);
		}

		@Override
		boolean takes(int button) {
			return button == LEFT;
		}

		@Override
		String value() {
			return deed.now;
		}

		@Override
		void press(int button) {
			MatchpointClient.send("deed", deed.what);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			frame(g, over);
			if (deed.on && !deed.of.isEmpty()) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.accent(), 0.8f));
			if (deed.icon.startsWith("head:")) Look.face(g, deed.icon.substring(5), getX() + 7, getY() + 7, 16);
			float room = width - 40;
			if (!deed.now.isEmpty()) words(g, deed.now, room);
			else Type.STRONG.left(g, deed.name, left(), getY() + height / 2f, room, deed.on ? shade() : Look.TEXT);
		}
	}

	/** Friends who may only start games see the settings, but can't change them. */
	private void lock(Page page) {
		if (!mayChange()) page.content.visitWidgets(w -> w.active = false);
	}

	// The pages with every setting

	private Page page(Options.Page from) {
		Page page = new Page();
		Rows rows = page.rows;
		if (at != OWNER) addTabs(rows);
		List<Cell> own = from == Options.DISPLAY ? taste() : List.of();
		int few = guest() ? own.size() : Math.min(OWN, own.size());
		if (!own.isEmpty()) {
			rows.label("Only for you");
			own.subList(0, few).forEach(rows::add);
			if (guest()) return page;
			rows.label("For everyone");
		}
		List<Options.Option> first = Options.first(from, s(), Options.FIRST - few);
		boolean all = from.sections().stream().mapToInt(section -> section.shown(s()).size()).sum() == first.size();
		if (!all) for (Options.Option option : first) add(rows, option);
		if (!all && !everything) rows.wide(Flat.builder("More", b -> {
			everything = true;
			refresh();
		}).width(full()).icon(Glyph.CHEVRON_DOWN).build());
		if (everything && few < own.size()) {
			rows.label("Only for you");
			own.subList(few, own.size()).forEach(rows::add);
		}
		if (all || everything) for (Options.Section section : from.sections()) {
			List<Options.Option> shown = section.shown(s()).stream().filter(o -> all || !first.contains(o)).toList();
			if (shown.isEmpty()) continue;
			rows.label(section.title());
			for (Options.Option option : shown) add(rows, option);
		}
		// One click back to how a page starts. The Owner page holds who may do what, so it's left alone.
		if (from != Options.PAGES.get(OWNER_TAB)) rows.wide(sure("Reset this page", null, full(), () -> resetTab(from)));
		lock(page);
		for (Cell cell : own) cell.active = true;
		return page;
	}

	/** What everyone has for themselves: how it looks on this computer, and what the server remembers about them. */
	private List<Cell> taste() {
		Taste taste = Taste.get();
		List<Cell> own = new ArrayList<>(List.of(
			new Cell.Cycle<>("Menu size", "spyglass", column, List.of(-1, 0, 1), taste.size, 0, size -> size < 0 ? "Smaller" : size > 0 ? "Bigger" : "Normal", size -> null, size -> {
				taste.size = size;
				taste.keep();
				refreshSoon();
			}),
			new Cell.Switch("Animations", "feather", column, taste.motion, true, on -> {
				taste.motion = on;
				taste.keep();
				pref("MOTION", on ? "On" : "Off");
			}),
			new Cell.Pick("Score and timer", "filled_map", column, taste.moved() ? "Moved" : "Normal", taste.moved(), () -> minecraft.gui.setScreen(new MoveScreen(this)), () -> {
				taste.scoreX = taste.scoreY = taste.barX = taste.barY = -1;
				taste.keep();
				refreshSoon();
			}),
			new Cell.Pick("Hotbar", "chest", column, "Pick your slots", false, () -> {
				minecraft.gui.setScreen(null);
				minecraft.player.connection.sendCommand("mp hotbar");
			}, null),
			new Cell.Switch("Matchpoint's own display", "painting", column, taste.display, true, on -> {
				taste.display = on;
				taste.keep();
			}).tip("Off: Minecraft's own score and titles"),
			new Cell.Switch("Click sounds", "note_block", column, taste.clicks, true, on -> {
				taste.clicks = on;
				taste.keep();
			})));
		for (dev.matchpoint.Prefs.Pref pref : dev.matchpoint.Prefs.Pref.values()) {
			String now = MatchpointClient.state.prefs.getOrDefault(pref.name(), pref.choices.getFirst()), icon = Icons.pref(pref);
			if (pref == dev.matchpoint.Prefs.Pref.MOTION) continue;
			if (pref.choices.size() == 2) own.add(new Cell.Switch(pref.label, icon, column, now.equals("On"), true, on -> pref(pref.name(), on ? "On" : "Off")).tip(Hints.value(pref)));
			else own.add(new Cell.Cycle<>(pref.label, icon, column, pref.choices, now, pref.choices.getFirst(), v -> v, v -> Hints.value(pref), v -> pref(pref.name(), v)));
		}
		return own;
	}

	private static void pref(String name, String choice) {
		if (choice.equals(MatchpointClient.state.prefs.put(name, choice))) return;
		MatchpointClient.send("pref", name + ":" + choice);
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
			case Options.Items items -> new Cell.Pick(label, icon, width, items.value(s()), false, () -> minecraft.gui.setScreen(new ItemsScreen(this, label, creativeItems(), items.get(s()), list -> items.set(s(), list))), null).tip(Hints.setting(option.key));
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
		if (now instanceof dev.matchpoint.ArenaMap map) return new Cell.Pick(label, icon, width, s().mapLabel(), now != normal, () -> minecraft.gui.setScreen(new MapScreen(this, MatchpointScreen::s, v -> {
			s().place(v);
			changed();
			refresh();
		}, this::changed)), () -> {
			choice.set(s(), normal);
			changed();
			refresh();
		}).tip(Hints.value(map));
		if (now instanceof dev.matchpoint.BedPlan.Theme) return bedMap(label, icon, width);
		if (now instanceof dev.matchpoint.SkyTheme) return skyMap(label, icon, width);
		return choice.list ? pick(label, icon, choice.values, now, normal, choice::name, choice::about, about, onChange, width, choice.group) : cycle(label, icon, choice.values, now, normal, choice::name, about, onChange, width);
	}

	/** Bed Wars islands: the ones that come with the mod, and whatever people built with beds on it. */
	private AbstractWidget bedMap(String label, String icon, int width) {
		List<Object> all = new ArrayList<>(MatchpointClient.maps.stream().filter(m -> m.beds > 1).map(m -> new Place(dev.matchpoint.ArenaMap.OWN, m.name)).toList());
		all.addAll(dev.matchpoint.BedPlan.THEMES);
		dev.matchpoint.BedPlan.Theme now = s().bedTheme;
		Object value = now == dev.matchpoint.BedPlan.Theme.OWN ? new Place(dev.matchpoint.ArenaMap.OWN, s().bedMap) : now;
		return pick(label, icon, all, value, dev.matchpoint.BedPlan.Theme.RANDOM, v -> v instanceof Place p ? p.label() : ((dev.matchpoint.BedPlan.Theme) v).label(), v -> "", v -> null, v -> {
			s().bedTheme = v instanceof dev.matchpoint.BedPlan.Theme theme ? theme : dev.matchpoint.BedPlan.Theme.OWN;
			s().bedMap = v instanceof Place p ? p.own() : "";
		}, width, null);
	}

	/** The same for Sky wars. */
	private AbstractWidget skyMap(String label, String icon, int width) {
		List<Object> all = new ArrayList<>(MatchpointClient.maps.stream().filter(m -> m.sky).map(m -> new Place(dev.matchpoint.ArenaMap.OWN, m.name)).toList());
		all.addAll(dev.matchpoint.SkyTheme.BUILT);
		dev.matchpoint.SkyTheme now = s().skyTheme;
		Object value = now == dev.matchpoint.SkyTheme.OWN ? new Place(dev.matchpoint.ArenaMap.OWN, s().skyMap) : now;
		return pick(label, icon, all, value, dev.matchpoint.SkyTheme.ISLANDS, v -> v instanceof Place p ? p.label() : ((dev.matchpoint.SkyTheme) v).label(), v -> "", v -> null, v -> {
			s().skyTheme = v instanceof dev.matchpoint.SkyTheme theme ? theme : dev.matchpoint.SkyTheme.OWN;
			s().skyMap = v instanceof Place p ? p.own() : "";
		}, width, null);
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
			case "access" -> addAccess(rows);
			case "seeMenu" -> addSeeMenu(rows);
			case "gear" -> addGear(rows);
			case "powers" -> addPowers(rows);
			case "summary" -> {
				rows.add(new Cell.Pick("What summaries show", "comparator", column, s().roundParts.size() + " after a round, " + s().matchParts.size() + " after a match", !s().sameSummaries(new Settings()), () -> minecraft.gui.setScreen(new SummaryEditor(this, false, null, null)), null));
				rows.add(new Cell.Pick("The last summary", "paper", column, "Open", false, () -> MatchpointClient.send("recap", "round"), null));
			}
			case "replays" -> rows.wide(Flat.builder(Component.literal("Replays..."), b -> {
				close();
				MatchpointClient.send("replay", "");
			}).width(full()).icon("clock").tip("Everyone watches it").build());
			default -> {
			}
		}
	}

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
		rows.wide(new Cell.Pick("Twists", s().twists.isEmpty() ? "firework_rocket" : Icons.twist(s().twists.iterator().next()), full(), names, !s().twists.isEmpty(), () -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "Twists", byGroup, t -> s().twists.contains(t), t -> t.group.label, t -> t.label, t -> t.description, t -> {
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
			}).width(width).height(Cell.HEIGHT).icon("iron_chestplate").build();
		}
		if (!choices.contains(s().loadout)) s().loadout = choices.getFirst();
		return cycle("Everyone gets", "armor_stand", choices, s().loadout, null, this::loadoutName, id -> switch (id) {
			case Settings.RANDOM_LOADOUT -> "A different one every round";
			default -> null;
		}, id -> s().loadout = id, width);
	}

	private String loadoutName(String id) {
		if (id.equals(Settings.RANDOM_LOADOUT)) return "Random";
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
			rows.add(cycle(player.name() + "'s loadout", "armor_stand", ids, ids.contains(own) ? own : "", "", this::loadoutName, id -> null, id -> {
				if (id.isEmpty()) s().loadoutPicks.remove(player.id());
				else s().loadoutPicks.put(player.id(), id);
			}, column));
		}
		if (MatchpointClient.state.players.size() < 2) {
			net.minecraft.client.server.IntegratedServer own = minecraft.getSingleplayerServer();
			if (own == null) return;
			if (!own.isPublished()) {
				rows.wide(Flat.builder(Component.literal("Let friends in"), b -> {
					// If that doesn't work, the game's own page says why.
					if (own.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, net.minecraft.util.HttpUtil.getAvailablePort())) refresh();
					else minecraft.gui.setScreen(new net.minecraft.client.gui.screens.WorldOptionsScreen(this, minecraft.level));
				}).width(full()).icon("oak_door").tone(Look.GOOD).tip("Opens your world to your network (LAN)").build());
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
		rows.wide(Flat.builder(Component.literal(all.isEmpty() ? "Make gear..." : "Change gear..."), b -> minecraft.gui.setScreen(new GearScreen(this)))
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
		int third = (full() - 2 * GAP) / 3;
		all.addChild(Flat.builder(Component.literal("Everyone..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.ALL))).width(third).icon("command_block").build());
		all.addChild(Flat.builder(Component.literal("The world..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.WORLD))).width(third).icon("grass_block").tip("Time, weather and game speed").build());
		all.addChild(Flat.builder(Component.literal("Testing..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.TEST))).width(third).icon("spyglass").tip("Go to any map, and more").build());
		rows.wide(all);
		for (State.PlayerInfo player : MatchpointClient.state.players) rows.add(new Person(column, player, () -> minecraft.gui.setScreen(new PowersScreen(this, player.id()))));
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
			int left = x0 + 12, top = y0 + HEADER;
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
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.CARD, Look.CARD_OVER, over));
			if (over > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.accent(), over * 0.7f));
			Look.face(g, player.id(), getX() + 8, getY() + 7, 16);
			Type.STRONG.at(g, Type.STRONG.cut(player.name() + (player.owner ? " (you)" : ""), width - 50), getX() + 32, getY() + 12.5f, Look.TEXT);
			Type.SMALL.at(g, Type.SMALL.cut(PowersScreen.about(player), width - 50), getX() + 32, getY() + 23, Look.QUIET);
			Type.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 10 + over, getY() + height / 2f, Look.mix(Look.FAINT, Look.TEXT, over));
		}
	}

	/** The game that's chosen now, large, where there's no room for {@link Poster}. */
	private static final class Banner extends Piece {
		private final String name;
		private final ItemStack icon;
		private final Runnable onPress;

		Banner(int width, String name, String icon, Runnable onPress) {
			super(width, 34, Component.literal("Chosen: " + name));
			this.name = name;
			this.icon = Look.picture(icon);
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
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.CARD, Look.CARD_OVER, over));
			Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			Look.item(g, icon, getX() + 10, getY() + 9, 1);
			Type.TITLE.left(g, name, getX() + 36, getY() + height / 2f, width - 60, Look.TEXT);
			Type.icon(g, Glyph.CHEVRON_RIGHT, getRight() - 13 + over * 2, getY() + height / 2f, Look.mix(Look.QUIET, Look.TEXT, over));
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
		if (MatchpointClient.state.phase == Phase.EDITING) {
			Question question = new Question(this, "Throw away what you changed?", "The map stays the way you saved it last.");
			question.answer("Cancel", null, 0, null);
			question.answer("Throw away", null, Look.BAD, () -> {
				act("reset");
				close();
			});
			minecraft.gui.setScreen(question);
			return;
		}
		Question question = new Question(this, "Reset the world?", "Everything goes back to how it was before the game.");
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
		leave();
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
		go.setVisible(!guest());
		if (guest()) {
			top = bottom + (any ? -25 : 0);
			status.setPosition(x + 3, top - 25);
		}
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

	/** Nothing is going on, so there's room for something else. */
	private static boolean idle() {
		State state = MatchpointClient.state;
		return !state.phase.running() && state.phase != Phase.RESTORING && !state.nextRound;
	}

	private void updateFooter() {
		if (go == null) return;
		State state = MatchpointClient.state;
		boolean busy = state.phase.running() || state.phase == Phase.RESTORING;
		boolean noLoadout = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && Loadouts.GAME.all().isEmpty();
		boolean fighting = state.phase == Phase.FIGHT;
		go.active = state.canExtend || fighting || !busy && !nothingAllowed() && !noLoadout;
		// Only why it can't start. What it does is on it.
		go.tip((go.active || busy ? null : noLoadout ? "There's no loadout yet" : nothingAllowed() ? "No items are allowed" : null));
		String label = state.canExtend ? "+1 minute" : fighting ? state.paused ? "Resume" : "Pause" : state.nextRound ? "Next round" : "Go!";
		go.setMessage(Component.literal(label));
		boolean gathering = state.phase == Phase.GATHER;
		middle.active = state.phase != Phase.RESTORING;
		boolean asking = fighting && stopArmed();
		middle.setMessage(asking ? Component.literal("Sure?").withStyle(ChatFormatting.RED) : Component.literal(gathering ? "Fight now" : state.nextRound ? "End match" : !idle() ? "Stop" : state.phase == Phase.EDITING ? "Save and close" : state.phase == Phase.LOBBY ? "Close lobby" : "Open lobby"));
		middle.tip(idle() || gathering || state.nextRound ? null : "Nobody wins");
		reset.active = state.canReset;
		reset.setMessage(Component.literal(state.phase == Phase.EDITING ? "Don't save" : "Reset world"));
		if (friend()) {
			// Only what the owner lets them do.
			if (!state.mayStart && !state.canExtend && state.phase != Phase.FIGHT) go.active = false;
			if ((state.canExtend || state.phase == Phase.FIGHT) && !state.mayStop) go.active = false;
			if (!state.mayStop || idle()) {
				middle.active = false;
				reset.active = false;
			}
		}
		reset.tip(null);
		String live = state.live == null ? "" : state.live;
		String text = state.phase == Phase.IDLE || state.phase == Phase.LOBBY || state.phase == Phase.EDITING ? summary() : (state.match.isEmpty() ? "" : state.match + ", ") + (state.nextRound ? live.isEmpty() ? "The next round starts in a moment" : live : state.phase.label + (live.isEmpty() ? "" : ", " + live))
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
		if (at == GAME) return Settings.GSON.toJson(state.deeds) + (state.phase == Phase.IDLE);
		String about = at == OWNER ? state.players.stream().map(p -> p.about).toList().toString() + state.recent : "";
		return state.players.toString() + about + (state.phase == Phase.FIGHT);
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
	void step() {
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
		if ((at == OWNER || at == FIRST + PLAYERS_TAB || at == GAME) && !nowShowing().equals(shownFor)) refreshSoon();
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
		if (!typing() && !control && event.key() >= InputConstants.KEY_1 && event.key() <= InputConstants.KEY_5) {
			int to = event.key() - InputConstants.KEY_1;
			if (to >= FIRST) to = to == FIRST ? lastTab() : OWNER;
			if (pages().contains(to)) {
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
		super.removed();
		if (page != null) scrolledTo.put(at, page.scroll.getScrollAmount());
		MatchpointClient.saveSettings();
	}

	/** How far down each page was, so the panel opens where you left it. */
	private static final java.util.Map<Integer, Double> scrolledTo = new java.util.HashMap<>();

	@Override
	public void onClose() {
		Tour.stop();
		super.onClose();
	}
}
