package dev.matchpoint.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Game;
import dev.matchpoint.Icons;
import dev.matchpoint.Loadout;
import dev.matchpoint.Options;
import dev.matchpoint.Mode;
import dev.matchpoint.Phase;
import dev.matchpoint.Presets;
import dev.matchpoint.Settings;
import dev.matchpoint.Stacks;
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
import net.minecraft.client.gui.components.PopupScreen;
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
public class MatchpointScreen extends Screen {
	private static final int GAP = 4;
	private static final int FOOTER = 32;
	private static final int HEADER = 34;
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

	private final Screen parent;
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
	private Still.Words status;
	private Page page;

	/** Where everything is. The window grows with the screen, up to a point. */
	private int x0, y0, wide, high, side, columns, column;

	public MatchpointScreen(Screen parent) {
		super(Component.literal("Matchpoint"));
		this.parent = parent;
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
	protected void init() {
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

		wide = Math.min(width - 12, 860);
		high = Math.min(height - 12, 500);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		side = wide >= 400 ? 88 : 26;
		int room = wide - side - 24;
		columns = Math.clamp(room / 178, 2, 4);
		column = (room - 8 - GAP * (columns - 1)) / columns;
		addRenderableWidget(new Look.Window(x0, y0, wide, high, side, FOOTER));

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
		if (scrolledTo.containsKey(at)) page.scroll.setScrollAmount(scrolledTo.get(at));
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
			at[3] = Math.min(at[3], y0 + high - FOOTER);
			if (at[3] - at[1] < 6) at[1] = at[3] = Math.clamp(at[1], page.scroll.getY(), y0 + high - FOOTER);
		}
		return at;
	}

	/** The strip on the left. */
	private void addPages() {
		int n = pages();
		int title = 20, bottom = FOOTER;
		int each = Math.clamp((high - title - bottom - 10) / n, 14, 24);
		int y = y0 + title + 2;
		addRenderableWidget(new Still.Words(x0 + 7, y0 + 7, side - 10, 9, Component.literal(side > 40 ? "Matchpoint" : "MP").withStyle(ChatFormatting.BOLD), Look.ACCENT));
		for (int i = 0; i < n; i++) {
			int to = i;
			Options.Page of = i < FIRST ? null : Options.PAGES.get(i - FIRST);
			String icon = i == HOME ? "oak_door" : i == GAME ? icon() : i == STATS ? "golden_helmet" : of.icon();
			// Every setting and what's only for the owner stand a little apart.
			if (i == FIRST || of != null && i == FIRST + OWNER_TAB) y += 4;
			Nav nav = new Nav(x0 + 1, y, side - 1, each, i == HOME ? "Home" : i == GAME ? "This game" : i == STATS ? "Stats" : of.title(), icon, i == at, of != null && i == FIRST + OWNER_TAB, () -> openPage(to));
			nav.dot = of != null && i != FIRST + OWNER_TAB && changed(of);
			nav.tip(i == HOME ? "Your own presets, and every game there is." : i == GAME ? name() + ": what matters most about it." : i == STATS ? "Everyone's lifetime stats, levels and badges, and the leaderboards." : of.about() + (nav.dot ? "\n\nThe dot means something on it isn't how it starts." : ""));
			addRenderableWidget(nav);
			y += each;
		}
	}

	/** What this page is, and the two things you can do from everywhere. */
	private void addHeader() {
		int x = x0 + side + 12, right = x0 + wide - 12;
		addRenderableWidget(flat("You", 44, b -> {
			MatchpointClient.send("me", "");
			onClose();
		}, "Just for you: how to play, your sounds, getting ready, watching someone, your records. /mp me does it too.").place(right - 44, y0 + 8));
		addRenderableWidget(flat("Find", 44, b -> minecraft.gui.setScreen(new FindScreen(this)), "Find anything by a word: a map, a game, a twist, a setting, a friend. Ctrl+F does it too.").place(right - 92, y0 + 8));
		int room = right - 100 - x;
		String title = at == HOME ? "What are we playing?" : at == GAME ? name() : at == STATS ? StatsTab.title() : Options.PAGES.get(at - FIRST).title();
		Mode now = Mode.of(s().goal);
		String about = at == HOME ? "Pick one, change as much as you like, and press Go." : at == GAME ? now.line() + ". " + now.players() + "." : at == STATS ? StatsTab.about() : Options.PAGES.get(at - FIRST).about();
		addRenderableWidget(new Still.Words(x, y0 + 8, room, 9, Component.literal(title).withStyle(ChatFormatting.BOLD), Look.TEXT));
		addRenderableWidget(new Still.Words(x, y0 + 20, room, 9, Component.literal(about), Look.QUIET));
	}

	private void addFooter() {
		int y = y0 + high - FOOTER + 6;
		int each = Math.min(72, (wide - 20) / 4 - GAP), x = x0 + wide - 8 - each * 4 - GAP * 3;
		status = addRenderableWidget(new Still.Words(x0 + 8, y + 1, Math.max(0, x - x0 - 16), 18, Component.empty(), Look.QUIET));
		statusTip = "";
		go = addRenderableWidget(flat("Go!", each, b -> pressGo(), null).place(x, y)).tone(Look.GOOD);
		middle = addRenderableWidget(flat("Stop", each, b -> {
			// Ending a fight halfway can't be taken back, so that one asks once more.
			if (MatchpointClient.state.phase == Phase.FIGHT && !stopArmed()) {
				stopArmedUntil = System.currentTimeMillis() + 4000;
				updateFooter();
				return;
			}
			stopArmedUntil = 0;
			act(MatchpointClient.state.phase == Phase.GATHER ? "skip" : "stop");
			close();
		}, null).place(x + each + GAP, y));
		reset = addRenderableWidget(flat("Reset", each, b -> askReset(), null).place(x + (each + GAP) * 2, y));
		addRenderableWidget(flat("Done", each, b -> onClose(), "Shortcuts: Ctrl+Z undoes your last change, Ctrl+F finds a setting, Ctrl+Enter is the green button, the number keys switch pages, and the panel's key closes it again.").place(x + (each + GAP) * 3, y));
	}

	private Flat flat(String label, int width, Flat.OnPress onPress, String help) {
		return Flat.builder(Component.literal(label), onPress).width(width).tooltip(tooltip(help)).build();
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

	/** The explanation, and how the setting starts. */
	private static String withStart(String help, String start) {
		return (help == null || help.isEmpty() ? "" : help + "\n\n") + "Starts as: " + start;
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

	@Override
	public void repositionElements() {
		rebuildWidgets();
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
		rows.wide(new Banner(full(), name(), (now == null ? "" : s.goal.label + (changed ? ", changed since you saved it" : "") + ". ") + s.summary().replace("  -  ", ", "), icon(), () -> openPage(GAME)).tip("What's chosen now. Click for its settings."));

		LinearLayout top = LinearLayout.horizontal().spacing(GAP);
		int pair = (full() - GAP) / 2;
		top.addChild(Flat.builder(Component.literal("Game Night..."), b -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "How many games?", NIGHTS, 0, n -> n + " games", n -> n == 3 ? "A quick one." : n == 5 ? "Just right." : n == 7 ? "The whole evening." : "Nobody goes to bed.", n -> {
			MatchpointClient.saveSettings();
			MatchpointClient.send(friend() ? "friendnight" : "night", "" + n);
			minecraft.gui.setScreen(null);
		}))).width(pair).tone(Look.GOLD).icon("golden_helmet").tooltip(tooltip("Party games in a row. Everyone meets on an island in the sky, runs to the game they want next, and wins stars. At the end, someone gets the crown.\n\nYour own settings stay as they are.")).build());
		Flat poll = Flat.builder(Component.literal("Let everyone vote"), b -> {
			MatchpointClient.saveSettings();
			MatchpointClient.send("poll", "");
		}).width(full() - pair - GAP).tone(Look.GOOD).icon("bell").tooltip(tooltip("Everybody gets a page with a few games, also without the mod: what people said they'd like, your favorite presets, and some others. Whatever wins starts by itself.")).build();
		poll.active = mayChange() && (!friend() || MatchpointClient.state.mayStart);
		top.addChild(poll);
		rows.wide(top);
		top = LinearLayout.horizontal().spacing(GAP);
		Mode surprise = Mode.of(Settings.Goal.RANDOM);
		top.addChild(able(Flat.builder(Component.literal(surprise.label()), b -> choose(surprise)).width(pair).tone(Look.PINK).icon(surprise.icon()).tooltip(tooltip(surprise.line() + ".")).build()));
		top.addChild(able(Sure.button("Start over", "Puts everything about the game back to how it starts, on every page. Your presets stay.", full() - pair - GAP, () -> {
			watchForChanges();
			MatchpointClient.use(Mode.fresh(s()));
			MatchpointClient.saveSettings();
			refresh();
		}).icon("water_bucket")));
		rows.wide(top);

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
		boolean more = presets.size() > QUICK_PRESETS, back = !friend() && gone != null && !gone.isEmpty();
		int each = 2 + (more ? 1 : 0) + (back ? 1 : 0), wide = (full() - GAP * (each - 1)) / each;
		LinearLayout own = LinearLayout.horizontal().spacing(GAP);
		own.addChild(able(keeping(wide)));
		own.addChild(able(Flat.builder(Component.literal("Paste one..."), b -> {
			Settings text = Setups.read(minecraft.keyboardHandler.getClipboard());
			if (text == null) b.setMessage(Component.literal("Nothing to paste").withStyle(ChatFormatting.RED));
			else minecraft.gui.setScreen(PresetScreen.pasted(this, text));
		}).width(wide).icon("paper").tooltip(tooltip("Makes a preset from text that someone sent you. Right-click one of yours to copy it as text.")).build()));
		if (more) own.addChild(Flat.builder(Component.literal(everyPreset ? "Show fewer" : "All " + presets.size()), b -> {
			everyPreset = !everyPreset;
			refresh();
		}).width(wide).icon("bookshelf").build());
		if (back) own.addChild(Flat.builder(Component.literal("Bring back " + gone), b -> MatchpointClient.preset("back", "", "", "", "")).width(wide).icon("lead").tooltip(tooltip("The last preset you threw away.")).build());
		rows.wide(own);
		if (presets.isEmpty()) rows.note("Pick a game, make it yours, and save it. It's one click away from then on.");

		rows.label("Every game");
		// A small window gets them in two rows, so their names still fit.
		int count = Mode.GROUPS.size(), perRow = full() / count < 84 ? 3 : count;
		LinearLayout chips = null;
		for (int i = 0; i < count; i++) {
			if (i % perRow == 0) rows.wide(chips = LinearLayout.horizontal().spacing(GAP));
			int to = i, inRow = Math.min(perRow, count - i / perRow * perRow);
			Flat flat = Flat.builder(Component.literal(Mode.GROUPS.get(i).label), b -> {
				group = to;
				refresh();
			}).width((full() - GAP * (inRow - 1)) / inRow).tooltip(tooltip(Mode.about(Mode.GROUPS.get(i)))).build();
			flat.chosen = i == group;
			chips.addChild(flat);
			lit.add(flat);
		}
		for (Mode mode : Mode.in(Mode.GROUPS.get(group))) {
			Tile tile = able(Tile.of(mode, column, mode.goal() == s.goal, MatchpointClient.state.wishes.get(mode.goal().name()), () -> choose(mode)));
			rows.add(tile);
			lit.add(tile);
		}
		return page;
	}

	/** The button that makes a preset of what's chosen now. */
	private Flat keeping(int width) {
		return Flat.builder(Component.literal("Save as a preset..."), b -> minecraft.gui.setScreen(PresetScreen.make(this, () -> Tour.did(2, null)))).width(width).tone(Look.GOOD).icon("writable_book")
			.tooltip(tooltip("Keeps everything you've chosen, on every page, under a name. From then on it's one click.")).build();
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
		if (changed && preset.mine) own.addChild(Flat.builder(Component.literal("Save changes"), b -> MatchpointClient.preset("update", preset.id, "", "", "")).width(each).tone(Look.GOOD).icon("lime_dye").tooltip(tooltip("What you've chosen now becomes " + preset.name + ".")).build());
		if (changed) own.addChild(Flat.builder(Component.literal("Undo changes"), b -> MatchpointClient.preset("use", preset.id, "", "", "")).width(each).icon("water_bucket").tooltip(tooltip("Back to how " + preset.name + " was saved.")).build());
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
		more.addChild(Flat.builder(Component.literal("Other games"), b -> openPage(HOME)).width(half).icon("oak_door").build());
		more.addChild(Flat.builder(Component.literal("Every setting"), b -> openPage(FIRST)).width(full() - half - GAP).icon("comparator").tooltip(tooltip("Page by page, in the strip on the left.")).build());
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
		// One click back to how a page starts. The Owner page holds who may do what, so it's left alone.
		if (from != Options.PAGES.get(OWNER_TAB)) rows.wide(sure("Reset this page", "Puts every setting on this page back to how it starts. Ctrl+Z undoes it.", full(), () -> resetTab(from)));
		lock(page, false);
		return page;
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
			case Options.Toggle toggle -> toggle(label, icon, toggle.on(s()), toggle.on(new Settings()), v -> toggle.set(s(), v), withStart(toggle.help(), toggle.on(new Settings()) ? "On" : "Off"), width);
			case Options.Number number -> slider(label, icon, number, () -> number.get(s()), v -> number.set(s(), v), number.get(new Settings()), number.help(), width);
			case Options.Choice<?> choice -> choice(label, choice, width);
			case Options.Items items -> new Cell.Pick(label, icon, width, items.value(s()), false, () -> minecraft.gui.setScreen(new ItemsScreen(this, label, items.help(), creativeItems(), items.get(s()), list -> items.set(s(), list))), null)
				.tip(Stacks.lines(items.get(s())) + "\n\n" + items.help());
			default -> null;
		};
		if (widget == null) return;
		if (option.wide) rows.wide(widget);
		else rows.add(widget);
	}

	private <T> AbstractWidget choice(String label, Options.Choice<T> choice, int width) {
		Consumer<T> onChange = v -> choice.set(s(), v);
		T normal = choice.get(new Settings()), now = choice.get(s());
		String start = choice.name(normal);
		Function<T, String> about = v -> withStart(choice.about(v), start);
		String icon = now instanceof dev.matchpoint.ArenaMap || now instanceof Settings.Goal ? Icons.value(now) : Icons.option(choice);
		if (now instanceof dev.matchpoint.ArenaMap map) return new Cell.Pick(label, icon, width, map.label, now != normal, () -> minecraft.gui.setScreen(new MapScreen(this, MatchpointScreen::s, v -> {
			s().map = v;
			changed();
			refresh();
		}, this::changed)), () -> {
			choice.set(s(), normal);
			changed();
			refresh();
		}).tip(map.description + (map.style().isEmpty() ? "" : "\n\n" + map.style() + "."));
		return choice.list ? pick(label, icon, choice.values, now, normal, choice::name, choice::about, onChange, width, choice.group) : cycle(label, icon, choice.values, now, normal, choice::name, about, onChange, width);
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
				rows.add(new Cell.Pick("What the summaries show", "comparator", column, s().roundParts.size() + " after a round, " + s().matchParts.size() + " after a match", !s().sameSummaries(new Settings()), () -> minecraft.gui.setScreen(new SummaryEditor(this, false, null, null)), null).tip("Choose every part of both summaries and the order they're in, and which numbers everyone gets."));
				rows.add(new Cell.Pick("The last summary", "paper", column, "Look at it again", false, () -> MatchpointClient.send("recap", "round"), null).tip("How the last round went, and the ones before it. Also with /mp summary."));
			}
			case "replays" -> rows.wide(Flat.builder(Component.literal("Watch the last match, or a saved one..."), b -> {
				close();
				MatchpointClient.send("replay", "");
			}).width(full()).icon("spyglass").tooltip(tooltip("Everyone watches the last match again in spectator mode, round by round. You can pause, change the speed, skip to the fight and save it for good. Also with /replay.")).build());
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
		row.addChild(new Cell.Pick(ban ? "Banned items" : "Allowed items", ban ? "barrier" : "lime_dye", half, s.items.size() + (s.items.size() == 1 ? " item" : " items"), !s.items.equals(new Settings().items), () -> minecraft.gui.setScreen(new BannedScreen(this)), null)
			.tip(ban ? "Choose what players can't take, one by one or a whole kind at a time." : "Only these can be taken."));
		int n = Loadouts.GAME.all().size();
		Cell.Pick loadouts = new Cell.Pick("Loadouts", "armor_stand", full() - half - GAP, n == 0 ? "None yet" : n + " made", false, () -> minecraft.gui.setScreen(new LoadoutsScreen(this)), null);
		loadouts.active = !friend();
		row.addChild(loadouts.tip(friend() ? "Only the owner makes loadouts. You can pick one above." : "Decide exactly what everyone fights with."));
		rows.wide(row);
	}

	private void addTwists(Rows rows) {
		String names = s().twists.isEmpty() ? "None" : s().twists.size() > 3 ? s().twists.size() + " on" : String.join(", ", s().twists.stream().map(t -> t.label).toList());
		List<Twist> byGroup = java.util.Arrays.stream(Twist.values()).sorted(java.util.Comparator.comparing((Twist t) -> t.group)).toList();
		rows.wide(new Cell.Pick("Twists", s().twists.isEmpty() ? "firework_rocket" : Icons.twist(s().twists.iterator().next()), full(), names, !s().twists.isEmpty(), () -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "Twists: pick as many as you like", byGroup, t -> s().twists.contains(t), t -> t.group.label, t -> t.label, t -> t.description, t -> {
			Twist.toggle(s().twists, t);
			changed();
		}, () -> {
			s().twists.clear();
			changed();
		})), () -> {
			s().twists.clear();
			changed();
			refresh();
		}).tip(s().twists.isEmpty() ? "Make a round odd. You can have several at once." : String.join("\n", s().twists.stream().map(t -> t.label + ": " + t.description).toList())));
	}

	/** The keys of the mod itself, so nobody has to look for them among all the others. */
	private void addKeys(Rows rows) {
		rows.wide(key(MatchpointClient.OPEN, "Open this menu with: ", full(), "The same key closes this menu again."));
		rows.add(key(MatchpointClient.PING, "Mark for my team: ", column, "In a fight, your team sees a mark on whatever you look at. /ping does it too."));
		rows.add(key(MatchpointClient.READY, "I'm ready: ", column, "While gathering, and between two rounds. /ready does it too."));
		rows.add(key(MatchpointClient.NEXT, "Watch the next player: ", column, "Once you're out. /watch next does it too."));
		rows.add(key(MatchpointClient.YOU, "My own page: ", column, "Your looks, sounds and records. /mp me does it too."));
	}

	private AbstractWidget key(KeyMapping key, String what, int width, String help) {
		List<String> also = java.util.Arrays.stream(minecraft.options.keyMappings).filter(k -> k != key && !key.isUnbound() && k.same(key)).map(k -> Component.translatable(k.getName()).getString()).toList();
		Component name = listening == key ? Component.literal("> press a key <").withStyle(ChatFormatting.YELLOW) : key.isUnbound() ? Component.literal("no key") : key.getTranslatedKeyMessage().copy().withStyle(also.isEmpty() ? ChatFormatting.WHITE : ChatFormatting.RED);
		return Flat.builder(Component.literal(what).append(name), b -> {
			listening = key;
			refresh();
		}).width(width).tooltip(tooltip(help + "\n\n" + (also.isEmpty() ? "" : "Also used for: " + String.join(", ", also) + "\n\n") + "Click, then press a key. Escape means no key.")).build();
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
			}).width(width).tooltip(tooltip("Only the owner makes loadouts.")).build();
			none.active = false;
			return none;
		}
		if (choices.isEmpty()) {
			return Flat.builder(Component.literal("Make a loadout..."), b -> {
				minecraft.gui.setScreen(new LoadoutsScreen(this));
			}).width(width).height(Cell.HEIGHT).icon("armor_stand").build();
		}
		if (!choices.contains(s().loadout)) s().loadout = choices.getFirst();
		return cycle("Everyone gets", "armor_stand", choices, s().loadout, null, this::loadoutName, id -> switch (id) {
			case Settings.RANDOM_LOADOUT -> "One loadout for everyone, picked at random each round.";
			case Settings.PLAYERS_CHOOSE -> "Players click the one they want in chat.";
			default -> "To give someone a different one, go to the Players page.";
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
			rows.add(cycle(player.name() + "'s loadout", "armor_stand", ids, ids.contains(own) ? own : "", "", this::loadoutName, id -> id.isEmpty() ? "Gets the loadout chosen on the Items page." : "Only " + player.name() + " gets this one.", id -> {
				if (id.isEmpty()) s().loadoutPicks.remove(player.id());
				else s().loadoutPicks.put(player.id(), id);
			}, column));
		}
		if (MatchpointClient.state.players.size() < 2) {
			rows.note("Open your world to LAN so friends can join. They don't need this mod.");
			return;
		}
		// One click instead of going through everyone.
		rows.add(Flat.builder(Component.literal("Everyone plays"), b -> {
			s().spectators.clear();
			changed();
			refresh();
		}).width(column).tooltip(tooltip("Nobody just watches. Team choices stay.")).build());
		if (teams > 0) rows.add(Flat.builder(Component.literal("Teams: any for all"), b -> {
			s().teamPicks.clear();
			changed();
			refresh();
		}).width(column).tooltip(tooltip("Forgets every team choice, so the teams are made for everyone at the start" + (s().fairTeams ? ", fairly." : "."))).build());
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
			rows.note("Wins and kills are kept here once you've finished a round. Friends can see them with /records.");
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

	private static final List<String> ACCESS = List.of("Just play", "Start games", "Change settings", "Start and change");
	private static final List<String> ACCESS_HELP = List.of("They can open the menu to look, but not start games or change anything.", "They can start games with the settings as they are.",
		"They can change the settings, but not start games.", "They can change the settings and start games.");

	/** What friends may do, in one line. Each friend's own page can say something else for them. */
	private void addAccess(Rows rows) {
		int now = (s().allMayStart ? 1 : 0) + (s().allMayChange ? 2 : 0);
		String who = friends().isEmpty() ? "Friends can" : "New friends can";
		rows.wide(cycle(who, "oak_sign", List.of(0, 1, 2, 3), now, 3, ACCESS::get, k -> ACCESS_HELP.get(k) + (friends().isEmpty() ? "" : "\n\nTo choose for one friend, click their name under Players."), k -> {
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
		}).width(column).tooltip(tooltip("Opens the menu friends without the mod get, without your powers. Friends with the mod get this very panel, without the Owner page.")).build());
	}

	/** One click for everything in it. */
	static void give(Loadout gear) {
		power("gear", null, Settings.GSON.toJson(gear));
	}

	private void addGear(Rows rows) {
		List<Loadout> all = Loadouts.MINE.all();
		for (Loadout gear : all.subList(0, Math.min(QUICK_GEAR, all.size()))) {
			rows.add(Flat.builder(Component.literal("Get " + font.plainSubstrByWidth(gear.name, column - 40)).withStyle(ChatFormatting.LIGHT_PURPLE), b -> give(gear)).width(column)
				.tooltip(tooltip("Gives you everything in it, freshly filled up:\n" + GearScreen.contents(gear))).build());
		}
		rows.wide(Flat.builder(Component.literal(all.isEmpty() ? "Make my first gear..." : "Change or add gear..."), b -> minecraft.gui.setScreen(new GearScreen(this)))
			.width(full()).tooltip(tooltip("Gear for yourself, as strong as you like. It stays saved in every world until you delete it, and nobody else can see or use it.")).build());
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
			rows.wide(Flat.builder(Component.literal("Again: " + recent.get(i)).withStyle(i == 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GREEN), b -> power("again", null, index)).width(full())
				.tooltip(tooltip(i == 0 ? "Does your last power once more, the same way." : "One of your recent powers, once more.")).build());
		}
		LinearLayout all = LinearLayout.horizontal().spacing(GAP);
		int half = (full() - GAP) / 2;
		all.addChild(Flat.builder(Component.literal("Everyone at once..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.ALL))).width(half).icon("nether_star")
			.tooltip(tooltip("Bring, freeze, launch, glow or heal everyone, stop all friends from building, chests, items, fighting or chatting, drop supplies, send monsters, flip a coin, or show a message.")).build());
		all.addChild(Flat.builder(Component.literal("The world..."), b -> minecraft.gui.setScreen(new PowersScreen(this, PowersScreen.WORLD))).width(half).icon("grass_block").tooltip(tooltip("Day and night, the weather, and how fast everything goes.")).build());
		rows.wide(all);
		for (State.PlayerInfo player : MatchpointClient.state.players) rows.add(new Person(column, player, () -> minecraft.gui.setScreen(new PowersScreen(this, player.id()))));
		if (friends().isEmpty()) rows.note("When friends join, each gets a line here. Click it for everything you can do to them.");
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
		final ScrollableLayout scroll = new ScrollableLayout(minecraft, content, Math.max(40, high - HEADER - FOOTER - 6));

		void show() {
			scroll.arrangeElements();
			scroll.setPosition(x0 + side + 12, y0 + HEADER + 2);
			scroll.arrangeElements();
			scroll.visitWidgets(MatchpointScreen.this::addRenderableWidget);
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
			wide(new MultiLineTextWidget(Component.literal(text).withStyle(style -> style.withColor(Look.QUIET & 0xFFFFFF)), font).setMaxWidth(full()));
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
			super(width, 28, Component.literal(player.name() + "..."));
			this.player = player;
			this.onPress = onPress;
			tip(PowersScreen.line(player) + "\n\nMove, heal, freeze or prank them, stop them from building, chests, items, fighting or chatting, and more.");
		}

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			Look.item(g, Look.head(player.id()), getX() + 3, getY() + 3, 1.35f);
			Look.text(g, player.name() + (player.owner ? " (you)" : ""), getX() + 30, getY() + 5, width - 44, Look.TEXT);
			Look.text(g, PowersScreen.about(player), getX() + 30, getY() + 16, width - 44, Look.QUIET);
			g.text(Look.font(), ">", getRight() - 11 + Math.round(over * 2), getY() + 10, Look.mix(Look.FAINT, Look.TEXT, over), false);
		}
	}

	/** The game that's chosen now, large. */
	private static final class Banner extends Piece {
		private final String line;
		private final ItemStack icon;
		private final Runnable onPress;

		Banner(int width, String name, String line, String icon, Runnable onPress) {
			super(width, 44, Component.literal("Chosen: " + name));
			this.line = line;
			this.icon = Look.picture(icon);
			this.onPress = onPress;
			this.name = name;
		}

		private final String name;

		@Override
		void press(int button) {
			onPress.run();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, Look.mix(0xFF17303A, 0xFF1E414D, over), Look.mix(0xFF2C6E7E, Look.ACCENT, over));
			g.fill(getX() + 1, getY() + 1, getX() + 44, getBottom() - 1, 0x30000000);
			Look.item(g, icon, getX() + 6, getY() + 6, 2);
			String change = "Change it  >";
			int end = getRight() - Look.font().width(change) - 10;
			Look.big(g, name, getX() + 52, getY() + 9, 1.5f, Look.TEXT);
			Look.text(g, line, getX() + 52, getY() + 27, getRight() - getX() - 60, 0xFF9FC3CF);
			if (end > getX() + 60 + Look.font().width(name) * 1.5f) g.text(Look.font(), change, end + Math.round(over * 2), getY() + 11, Look.mix(0xFF7FB6C6, Look.TEXT, over), false);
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
	private <T> AbstractWidget pick(String label, String icon, List<T> values, T value, T normal, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width, Function<T, String> group) {
		Consumer<T> choose = v -> {
			onChange.accept(v);
			changed();
			refresh();
		};
		return new Cell.Pick(label, icon, width, name.apply(value), !value.equals(normal), () -> minecraft.gui.setScreen(new ChoiceScreen<>(this, label, values, value, name, help, choose).grouped(group)), () -> choose.accept(normal)).tip(help.apply(value));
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
			}))).tip((help == null ? "" : help + "\n\n") + "Starts at: " + number.text(normal) + ". Right-click to type a number, middle-click to put it back.");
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

	static Tooltip tooltip(String text) {
		return text == null ? null : Tooltip.create(Component.literal(text));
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
		PopupScreen.Builder popup = new PopupScreen.Builder(this, Component.literal("Reset the world?")).setWidth(310)
			.addMessage(Component.literal("Everything goes back to how it was when you pressed Go: blocks, chests, animals and mobs, rules, and where everyone was."
				+ (friend() ? "" : "\n\nKeep changes leaves the world as it is now, but still gives players their things back.")))
			.addButton(Component.literal("Reset world"), p -> {
				act("reset");
				close();
			});
		// Keeping the changes is the owner's call.
		if (!friend()) popup.addButton(Component.literal("Keep changes"), p -> {
			act("keep");
			close();
		});
		popup.addButton(Component.literal("Cancel"), PopupScreen::onClose);
		minecraft.gui.setScreen(popup.build());
	}

	private void close() {
		minecraft.gui.setScreen(null);
	}

	/** What the status line's tooltip says, so it's only replaced when it changes. */
	private String statusTip = "";

	private void updateFooter() {
		if (go == null) return;
		State state = MatchpointClient.state;
		boolean busy = state.phase.running() || state.phase == Phase.RESTORING;
		boolean noLoadout = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && Loadouts.GAME.all().isEmpty();
		boolean fighting = state.phase == Phase.FIGHT;
		go.active = state.canExtend || fighting || !busy && !nothingAllowed() && !noLoadout;
		go.setTooltip(tooltip(state.canExtend ? "Give everyone one more minute." : fighting ? "Freeze everything while someone takes a break." : busy ? null
			: noLoadout ? "Make a loadout on the Items page first." : nothingAllowed() ? "Mark at least one allowed item on the Items page first." : "Starts a game with " + state.players.size() + (state.players.size() == 1 ? " player here: " : " players here: ") + summary()));
		boolean island = state.phase == Phase.LOBBY;
		if (island) go.setTooltip(tooltip("30 seconds more to choose the next game."));
		String label = island ? "More time" : state.canExtend ? "+1 minute" : fighting ? state.paused ? "Resume" : "Pause" : state.nextRound ? "Next round" : state.phase == Phase.ENDED ? "Play again" : "Go!";
		go.setMessage(Component.literal(label));
		boolean gathering = state.phase == Phase.GATHER;
		middle.active = state.phase.running() || state.nextRound;
		boolean asking = fighting && stopArmed();
		middle.setMessage(asking ? Component.literal("Sure?").withStyle(ChatFormatting.RED) : Component.literal(gathering ? "Fight now" : island ? "End the night" : state.nextRound ? "End match" : "Stop"));
		middle.setTooltip(tooltip(island ? "Crowns whoever has the most stars now. Click it again after that to stop right away." : gathering ? "End gathering early and start the countdown." : state.nextRound ? "Don't start another round." : asking ? "Click again to end the round without a winner." : "End the round without a winner. Asks once more first."));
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
		reset.setTooltip(tooltip(state.canReset ? "Put the world back to how it was." : "Nothing to reset yet."));
		String live = state.live == null ? "" : state.live;
		String text = state.phase == Phase.IDLE ? summary() : (state.match.isEmpty() ? "" : state.match + "  -  ") + (state.nextRound ? live.isEmpty() ? "Next round starts in a moment" : live : state.phase.label + (live.isEmpty() ? "" : "  -  " + live))
			+ (state.changedBlocks > 0 ? "  -  " + state.changedBlocks + " blocks changed" : "");
		if (ticks - undoneAt < 40) text = "Undid your last change";
		Component message = ticks - undoneAt < 40 ? Component.literal(text).withStyle(ChatFormatting.YELLOW) : Component.literal(text);
		status.setMessage(message);
		// The line can be cut off on a small window, so hovering shows all of it.
		String tip = state.phase == Phase.IDLE ? "Go! would start: " + summary() : text;
		if (!tip.equals(statusTip)) {
			statusTip = tip;
			status.setTooltip(tooltip(tip));
		}
	}

	private String summary() {
		long playing = MatchpointClient.state.players.stream().filter(p -> !s().spectators.contains(p.id())).count();
		return playing + (playing == 1 ? " player" : " players") + "  -  " + s().summary();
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
