package dev.matchpoint.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Game;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Loadout;
import dev.matchpoint.Options;
import dev.matchpoint.Phase;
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
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The panel behind the pause menu button. */
public class MatchpointScreen extends Screen {
	private static final int FOOTER = 48;
	private static final int COLUMN = 148;
	private static final int ITEMS_TAB = 2;
	private static final int PLAYERS_TAB = 3;
	private static final int OWNER_TAB = 6;
	private static final int PLAYING = -1;
	private static final int WATCHING = -2;
	private static final int FULL = COLUMN * 2 + 4;
	/** The first setups have a button right on the Play tab. */
	private static final int QUICK_SETUPS = 6;

	private final Screen parent;
	private final TabManager tabs = new TabManager(this::addRenderableWidget, this::removeWidget);
	private MenuTabBar tabBar;
	private int selectedTab;
	private int ticks;
	private String shownFor = "";
	private boolean refreshWanted;
	private boolean mouseDown;
	/** Which settings the page was made for. */
	private List<Object> visible = List.of();
	private boolean listening;
	private String powerOver = "";
	private StringWidget about;
	private EditBox message;
	private String typed = "";
	private String pasted;

	private Button go;
	private Button middle;
	private Button reset;
	private StringWidget status;

	private EditBox search;
	private boolean selectedOnly;
	private boolean loadoutsShown;
	private ItemGrid grid;
	private Button selectedButton;
	private String editing = "";

	public MatchpointScreen(Screen parent) {
		super(Component.literal("Matchpoint"));
		this.parent = parent;
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	@Override
	protected void init() {
		MatchpointClient.send("state", "");
		visible = Options.visible(s());
		about = null;
		message = null;
		MenuTabBar.Builder bar = MenuTabBar.builder(tabs, width);
		for (int i = 0; i < Options.PAGES.size(); i++) {
			Options.Page page = Options.PAGES.get(i);
			bar.addTab(Component.literal(page.title()), i != ITEMS_TAB ? page(page) : loadoutsShown ? new LoadoutsTab() : new BannedTab());
		}
		tabBar = bar
			.build();
		addRenderableWidget(tabBar);

		status = addRenderableWidget(new StringWidget(0, height - FOOTER + 6, width, 9, Component.empty(), font));
		int buttonWidth = 72;
		int x = width / 2 - (buttonWidth * 4 + 12) / 2;
		int y = height - 26;
		go = footerButton("Go!", x, y, buttonWidth, b -> {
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
			close();
		});
		middle = footerButton("Stop", x + buttonWidth + 4, y, buttonWidth, b -> {
			act(MatchpointClient.state.phase == Phase.GATHER ? "skip" : "stop");
			close();
		});
		reset = footerButton("Reset", x + (buttonWidth + 4) * 2, y, buttonWidth, b -> askReset());
		footerButton("Done", x + (buttonWidth + 4) * 3, y, buttonWidth, b -> onClose());

		tabBar.selectTab(selectedTab, false);
		repositionElements();
		updateFooter();
	}

	private Button footerButton(String label, int x, int y, int width, Button.OnPress onPress) {
		Button button = Button.builder(Component.literal(label), onPress).bounds(x, y, width, 20).build();
		button.setTabOrderGroup(1);
		return addRenderableWidget(button);
	}

	@Override
	public void repositionElements() {
		if (tabBar == null) return;
		if (tabBar.getWidth() != width || status.getY() != height - FOOTER + 6) {
			rememberTab();
			rebuildWidgets();
			return;
		}
		layoutTabs();
	}

	private void layoutTabs() {
		tabBar.arrangeElements(width);
		int top = tabBar.getRectangle().bottom();
		tabs.setTabArea(new ScreenRectangle(0, top, width, height - FOOTER - top));
	}

	private void rememberTab() {
		if (tabs.getCurrentTab() != null) selectedTab = Math.max(0, tabBar.getTabs().indexOf(tabs.getCurrentTab()));
	}

	/** Shows or hides settings after a choice that affects others. */
	private void refresh() {
		refreshWanted = false;
		shownFor = nowShowing();
		rememberTab();
		double scroll = tabs.getCurrentTab() instanceof Page page ? page.scroll.getScrollAmount() : 0;
		rebuildWidgets();
		if (tabs.getCurrentTab() instanceof Page page) page.scroll.setScrollAmount(scroll);
	}

	/** Rebuilding while a slider is being dragged would let go of it, so wait for the mouse. */
	void refreshSoon() {
		refreshWanted = true;
	}

	/** Called after every change. Other settings may have to appear or go. */
	private void changed() {
		s().clamp();
		if (!Options.visible(s()).equals(visible)) refreshSoon();
		updateFooter();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (listening) {
			listening = false;
			// The side buttons of a mouse can open the menu too.
			if (event.button() > InputConstants.MOUSE_BUTTON_RIGHT) bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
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

	private void openTab(int tab) {
		selectedTab = tab;
		rebuildWidgets();
	}

	// Pages

	private Page page(Options.Page from) {
		Page page = new Page();
		Rows rows = new Rows(page.content.createRowHelper(2));
		for (Options.Section section : from.sections()) {
			List<Options.Option> shown = section.shown(s());
			if (shown.isEmpty()) continue;
			rows.label(section.title());
			for (Options.Option option : shown) add(rows, option);
		}
		page.scroll.arrangeElements();
		return page;
	}

	private void add(Rows rows, Options.Option option) {
		int width = option.wide ? FULL : COLUMN;
		String label = option.label(s());
		AbstractWidget widget = switch (option) {
			case Options.Note note -> {
				rows.note(label);
				yield null;
			}
			case Options.Special special -> {
				addSpecial(rows, special.key);
				yield null;
			}
			case Options.Toggle toggle -> toggle(label, toggle.on(s()), v -> toggle.set(s(), v), toggle.help(), width);
			case Options.Number number -> slider(label, number, () -> number.get(s()), v -> number.set(s(), v), number.get(new Settings()), number.help(), width);
			case Options.Choice<?> choice -> choice(label, choice, width);
			case Options.Items items -> Button.builder(Component.literal(label + ": " + items.value(s()) + "..."), b -> minecraft.gui.setScreen(new ItemsScreen(this, label, items.help(), creativeItems(), items.get(s()), list -> items.set(s(), list))))
				.width(width).tooltip(tooltip(Stacks.lines(items.get(s())) + "\n\n" + items.help())).build();
			default -> null;
		};
		if (widget == null) return;
		if (option.wide) rows.wide(widget);
		else rows.add(widget);
	}

	private <T> AbstractWidget choice(String label, Options.Choice<T> choice, int width) {
		Consumer<T> onChange = v -> {
			choice.set(s(), v);
			if (v == Settings.GatherMode.LOADOUT) loadoutsShown = true;
		};
		return choice.list ? pick(label, choice.values, choice.get(s()), choice::name, choice::about, onChange, width) : cycle(label, choice.values, choice.get(s()), choice::name, choice::about, onChange, width);
	}

	/** What depends on more than the settings alone. */
	private void addSpecial(Rows rows, String key) {
		switch (key) {
			case "loadout" -> rows.add(loadoutChoice(COLUMN));
			case "twists" -> addTwists(rows);
			case "setups" -> addSetups(rows);
			case "key" -> addKey(rows);
			case "players" -> addPlayers(rows);
			case "handicaps" -> addHandicaps(rows);
			case "records" -> addRecords(rows);
			case "access" -> addAccess(rows);
			case "gear" -> addGear(rows);
			case "powers" -> addPowers(rows);
			case "everyone" -> addEveryone(rows);
			default -> {
			}
		}
	}

	private void addTwists(Rows rows) {
		String names = s().twists.isEmpty() ? "None" : s().twists.size() > 3 ? s().twists.size() + " on" : String.join(", ", s().twists.stream().map(t -> t.label).toList());
		List<Twist> byGroup = java.util.Arrays.stream(Twist.values()).sorted(java.util.Comparator.comparing((Twist t) -> t.group)).toList();
		rows.wide(Button.builder(Component.literal("Twists: " + names + "..."), b -> minecraft.gui.setScreen(new ChoiceScreen<>(this, "Twists: pick as many as you like", byGroup, t -> s().twists.contains(t), t -> t.group.label, t -> t.label, t -> t.description, t -> {
			Twist.toggle(s().twists, t);
			changed();
		}, () -> {
			s().twists.clear();
			changed();
		}))).width(FULL).tooltip(tooltip(s().twists.isEmpty() ? "Make a round odd. You can have several at once." : String.join("\n", s().twists.stream().map(t -> t.label + ": " + t.description).toList()))).build());
	}

	private void addSetups(Rows rows) {
		List<Setups.Setup> setups = Setups.all();
		LinearLayout row = null;
		for (int i = 0; i < Math.min(QUICK_SETUPS, setups.size()); i++) {
			if (i % 3 == 0) rows.wide(row = LinearLayout.horizontal().spacing(3));
			Setups.Setup setup = setups.get(i);
			row.addChild(Button.builder(Component.literal(setup.name), b -> useSetup(setup.read())).width(98).tooltip(tooltip(setup.read().summary() + "\n\nClick to use it. This replaces everything you've chosen now.")).build());
		}
		rows.wide(Button.builder(Component.literal(setups.isEmpty() ? "Save this setup..." : "Save or change setups..."), b -> minecraft.gui.setScreen(new SetupsScreen(this, setup -> useSetup(setup.read()))))
			.width(FULL).tooltip(tooltip("Remember everything you've chosen, in every tab, under a name.")).build());
		rows.add(Button.builder(Component.literal("Copy setup as text"), b -> {
			minecraft.keyboardHandler.setClipboard(Setups.text(s()));
			b.setMessage(Component.literal("Copied!"));
		}).width(COLUMN).tooltip(tooltip("Puts everything you've chosen on the clipboard, loadouts too, to keep or to send to another host.")).build());
		rows.add(Button.builder(Component.literal(pasted == null ? "Paste setup" : pasted), b -> {
			Settings setup = Setups.read(minecraft.keyboardHandler.getClipboard());
			if (setup == null) {
				b.setMessage(Component.literal("No setup on the clipboard"));
				return;
			}
			// Someone else's text could let your friends in without you noticing.
			pasted = setup.friendsMenu && !s().friendsMenu ? "Pasted. Friends' menu is on" : "Pasted!";
			useSetup(setup);
			pasted = null;
		}).width(COLUMN).tooltip(tooltip("Use a setup from text. Copy the text first.")).build());
	}

	private void useSetup(Settings setup) {
		MatchpointClient.use(Setups.use(setup));
		refresh();
	}

	private void addKey(Rows rows) {
		KeyMapping key = MatchpointClient.OPEN;
		List<String> also = java.util.Arrays.stream(minecraft.options.keyMappings).filter(k -> k != key && !key.isUnbound() && k.same(key)).map(k -> Component.translatable(k.getName()).getString()).toList();
		Component name = listening ? Component.literal("> press a key <").withStyle(ChatFormatting.YELLOW) : key.isUnbound() ? Component.literal("no key") : key.getTranslatedKeyMessage().copy().withStyle(also.isEmpty() ? ChatFormatting.WHITE : ChatFormatting.RED);
		rows.wide(Button.builder(Component.literal("Open this menu with: ").append(name), b -> {
			listening = true;
			refresh();
		}).width(FULL).tooltip(tooltip((also.isEmpty() ? "" : "Also used for: " + String.join(", ", also) + "\n\n") + "Click, then press a key. Escape means no key. The same key closes this menu again.")).build());
	}

	private void bind(InputConstants.Key key) {
		MatchpointClient.OPEN.setKey(key);
		KeyMapping.resetMapping();
		minecraft.options.save();
	}

	/** Which loadout everyone gets. Used on the Play tab and next to the loadouts themselves. */
	private AbstractWidget loadoutChoice(int width) {
		List<String> choices = new ArrayList<>(Loadouts.GAME.all().stream().map(l -> l.id).toList());
		if (choices.size() > 1) choices.addAll(List.of(Settings.RANDOM_LOADOUT, Settings.PLAYERS_CHOOSE));
		if (choices.isEmpty()) {
			return Button.builder(Component.literal("Make a loadout..."), b -> {
				loadoutsShown = true;
				openTab(ITEMS_TAB);
			}).width(width).build();
		}
		if (!choices.contains(s().loadout)) s().loadout = choices.getFirst();
		return cycle("Everyone gets", choices, s().loadout, this::loadoutName, id -> switch (id) {
			case Settings.RANDOM_LOADOUT -> "One loadout for everyone, picked at random each round.";
			case Settings.PLAYERS_CHOOSE -> "Players click the one they want in chat.";
			default -> "To give someone a different one, go to the Players tab.";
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
			rows.add(cycle(player.name(), choices, now, i -> i == WATCHING ? "Watching" : i == PLAYING ? teams > 0 ? "Any team" : "Playing" : Game.TEAM_NAMES.get(i), i -> null, i -> {
				if (i == WATCHING) s().spectators.add(player.id());
				else s().spectators.remove(player.id());
				if (i >= 0) s().teamPicks.put(player.id(), i);
				else if (i == PLAYING) s().teamPicks.remove(player.id());
			}, COLUMN));
			if (!loadouts) continue;
			List<String> ids = new ArrayList<>(List.of(""));
			Loadouts.GAME.all().forEach(l -> ids.add(l.id));
			String own = s().loadoutPicks.getOrDefault(player.id(), "");
			rows.add(cycle("Loadout", ids, ids.contains(own) ? own : "", this::loadoutName, id -> id.isEmpty() ? "Gets the loadout chosen on the Play tab." : "Only " + player.name() + " gets this one.", id -> {
				if (id.isEmpty()) s().loadoutPicks.remove(player.id());
				else s().loadoutPicks.put(player.id(), id);
			}, COLUMN));
		}
		if (MatchpointClient.state.players.size() < 2) rows.note("Open your world to LAN so friends can join. They don't need this mod.");
	}

	private void addHandicaps(Rows rows) {
		for (State.PlayerInfo player : MatchpointClient.state.players) {
			if (s().useHandicaps) rows.add(handicap(player, Options.HANDICAP, s().handicaps, ""));
			if (s().useDamageHandicaps) rows.add(handicap(player, Options.DAMAGE_HANDICAP, s().damageHandicaps, " damage"));
		}
	}

	private AbstractWidget handicap(State.PlayerInfo player, Options.Number number, java.util.Map<String, Integer> handicaps, String what) {
		return slider(player.name() + what, number, () -> handicaps.getOrDefault(player.id(), 0), v -> {
			if (v == 0) handicaps.remove(player.id());
			else handicaps.put(player.id(), v);
		}, 0, null, COLUMN);
	}

	private void addRecords(Rows rows) {
		List<String> records = MatchpointClient.state.records;
		if (records.isEmpty()) {
			rows.note("Wins and kills are kept here once you've finished a round. Friends can see them with /records.");
			return;
		}
		records.forEach(rows::note);
		rows.add(sure("Clear records", null, COLUMN, () -> MatchpointClient.send("clearRecords", "")));
	}

	// Owner

	private List<State.PlayerInfo> friends() {
		String me = minecraft.player.getStringUUID();
		return MatchpointClient.state.players.stream().filter(p -> !p.id().equals(me)).toList();
	}

	/** Who may do what, one line per friend. */
	private void addAccess(Rows rows) {
		for (State.PlayerInfo friend : friends()) {
			access(rows, friend.name(), s().mayChange(friend.id()), v -> s().mayChange.put(friend.id(), v), s().mayStart(friend.id()), v -> s().mayStart.put(friend.id(), v));
		}
		access(rows, friends().isEmpty() ? "Every friend" : "New friends", s().allMayChange, v -> s().allMayChange = v, s().allMayStart, v -> s().allMayStart = v);
		rows.wide(Button.builder(Component.literal("See what friends see"), b -> {
			MatchpointClient.saveSettings();
			MatchpointClient.sync();
			close();
			MatchpointClient.send("menu", "");
		}).width(FULL).tooltip(tooltip("Opens the menu that friends without the mod get.")).build());
	}

	private void access(Rows rows, String name, boolean change, Consumer<Boolean> onChange, boolean start, Consumer<Boolean> onStart) {
		LinearLayout row = LinearLayout.horizontal().spacing(4);
		row.addChild(new StringWidget(84, 20, Component.literal(font.plainSubstrByWidth(name, 84)), font));
		row.addChild(toggle("Settings", change, onChange, name + " can change the settings.", 104));
		row.addChild(toggle("Start games", start, onStart, name + " can start games.", 104));
		rows.wide(row);
	}

	/** One click for everything in it. */
	static void give(Loadout gear) {
		power("gear", null, Settings.GSON.toJson(gear));
	}

	private void addGear(Rows rows) {
		List<Loadout> all = Loadouts.MINE.all();
		for (Loadout gear : all.subList(0, Math.min(QUICK_SETUPS, all.size()))) {
			rows.add(Button.builder(Component.literal("Get " + font.plainSubstrByWidth(gear.name, COLUMN - 40)).withStyle(ChatFormatting.LIGHT_PURPLE), b -> give(gear)).width(COLUMN)
				.tooltip(tooltip("Gives you everything in it, freshly filled up:\n" + GearScreen.contents(gear))).build());
		}
		rows.wide(Button.builder(Component.literal(all.isEmpty() ? "Make my first gear..." : "Change or add gear..."), b -> minecraft.gui.setScreen(new GearScreen(this)))
			.width(FULL).tooltip(tooltip("Gear for yourself, as strong as you like. It stays saved in every world until you delete it, and nobody else can see or use it.")).build());
	}

	private static void power(String what, String player, String text) {
		JsonObject json = new JsonObject();
		json.addProperty("do", what);
		if (player != null) json.addProperty("player", player);
		if (text != null) json.addProperty("text", text);
		MatchpointClient.send("owner", json.toString());
	}

	private Button powerButton(String label, String help, String what, String player) {
		return Button.builder(Component.literal(label), b -> power(what, player, null)).width(72).tooltip(tooltip(help)).build();
	}

	/** Four buttons to a line. */
	private void grid(Rows rows, List<? extends AbstractWidget> buttons) {
		for (int i = 0; i < buttons.size(); i += 4) {
			LinearLayout row = LinearLayout.horizontal().spacing(4);
			buttons.subList(i, Math.min(i + 4, buttons.size())).forEach(row::addChild);
			rows.wide(row);
		}
	}

	private void addPowers(Rows rows) {
		List<State.PlayerInfo> players = MatchpointClient.state.players;
		if (players.isEmpty()) return;
		State.PlayerInfo player = players.stream().filter(p -> p.id().equals(powerOver)).findFirst().orElse(friends().isEmpty() ? players.getFirst() : friends().getFirst());
		powerOver = player.id();
		boolean me = player.id().equals(minecraft.player.getStringUUID());
		rows.add(cycle("Player", players, player, p -> p.name() + (p.id().equals(minecraft.player.getStringUUID()) ? " (you)" : ""), p -> "Click for the next player.", p -> {
			powerOver = p.id();
			refreshSoon();
		}, COLUMN));
		about = new StringWidget(COLUMN, 20, Component.literal(player.about).withStyle(ChatFormatting.GRAY), font);
		rows.add(about);
		boolean fight = MatchpointClient.state.phase == Phase.FIGHT;
		List<Button> buttons = new ArrayList<>();
		if (!me) {
			buttons.add(powerButton("Bring here", "Moves them to you.", "bring", player.id()));
			buttons.add(powerButton("Go there", "Moves you to them.", "goto", player.id()));
		}
		buttons.add(powerButton("Heal", "Full health and food, and no bad effects.", "heal", player.id()));
		if (!me) buttons.add(powerButton(player.frozen ? "Unfreeze" : "Freeze", "They can't move or do anything. Ends by itself after the round.", "freeze", player.id()));
		buttons.add(powerButton(player.safe ? "Unprotect" : "Protect", "Nothing can hurt them, except falling out of the world.", "protect", player.id()));
		buttons.add(powerButton(player.flying ? "Stop flying" : "Let fly", "They can fly by pressing jump twice, like in creative.", "fly", player.id()));
		if (fight && player.in) {
			if (s().usesLives()) buttons.add(powerButton("Extra life", "One more try before they're out.", "life", player.id()));
			buttons.add(powerButton("Take out", "They watch the rest of the round. Nobody gets the kill.", "out", player.id()));
		}
		if (player.canJoin) buttons.add(powerButton("Put in", "Lets them play in this round, with the same gear as someone else.", "in", player.id()));
		buttons.add(sure("Empty items", "Takes away everything they carry.", 72, () -> power("empty", player.id(), null)));
		if (!me) buttons.add(sure("Kick", "Takes them out of your world. They can join again.", 72, () -> power("kick", player.id(), null)));
		grid(rows, buttons);
	}

	private void addEveryone(Rows rows) {
		List<Button> buttons = new ArrayList<>();
		if (!friends().isEmpty()) {
			buttons.add(powerButton("Bring all", "Moves everyone to you.", "bring", null));
			boolean frozen = friends().stream().allMatch(p -> p.frozen);
			buttons.add(powerButton(frozen ? "Unfreeze all" : "Freeze all", "Everyone but you.", "freeze", null));
		}
		buttons.add(powerButton("Heal all", "Full health and food for everyone.", "heal", null));
		if (MatchpointClient.state.phase == Phase.FIGHT) {
			buttons.add(powerButton("Supply drop", "A chest with loot, right now.", "supplies", null));
			buttons.add(powerButton("Monsters", "A wave of monsters, right now.", "wave", null));
			buttons.add(powerButton("Swap places", "Everyone who's playing swaps places.", "swap", null));
			buttons.add(sure("Sudden death", "Outlines everyone, stops healing and closes the border.", 72, () -> power("sudden", null, null)));
			buttons.add(sure("End round", "Whoever is ahead now wins.", 72, () -> power("finish", null, null)));
		}
		grid(rows, buttons);
		if (MatchpointClient.state.phase != Phase.FIGHT) rows.note("More powers show up here during a fight, such as supply drops and monsters.");
		LinearLayout row = LinearLayout.horizontal().spacing(4);
		message = new EditBox(font, 0, 0, FULL - 76, 20, Component.literal("Message"));
		message.setMaxLength(100);
		message.setHint(Component.literal("Message for everyone's screen...").withStyle(EditBox.SEARCH_HINT_STYLE));
		message.setValue(typed);
		message.setResponder(text -> typed = text);
		row.addChild(message);
		row.addChild(Button.builder(Component.literal("Show"), b -> {
			power("say", null, typed);
			message.setValue("");
		}).width(72).tooltip(tooltip("Shows it on everyone's screen and in chat.")).build());
		rows.wide(row);
	}

	/** The Items tab fills the whole area, so its two halves lay themselves out. */
	private abstract class WideTab implements Tab {
		final LinearLayout layout = LinearLayout.vertical().spacing(4);
		final int fullWidth = Math.min(FULL + 72, width - 16);
		final int room = Math.max(90, height - FOOTER - 24 - 12);

		WideTab() {
			LinearLayout top = LinearLayout.horizontal().spacing(4);
			top.addChild(half("Banned items", false));
			top.addChild(half("Loadouts", true));
			layout.addChild(top);
		}

		private Button half(String name, boolean loadouts) {
			Button button = Button.builder(Component.literal(name).withStyle(loadouts == loadoutsShown ? ChatFormatting.YELLOW : ChatFormatting.WHITE), b -> {
				loadoutsShown = loadouts;
				refresh();
			}).width((fullWidth - 4) / 2).tooltip(tooltip(loadouts ? "Decide exactly what everyone fights with." : "Choose what players can't take.")).build();
			button.active = loadouts != loadoutsShown;
			return button;
		}

		@Override
		public void visitChildren(Consumer<AbstractWidget> children) {
			layout.visitWidgets(children);
		}

		@Override
		public void doLayout(ScreenRectangle area) {
			layout.arrangeElements();
			FrameLayout.alignInRectangle(layout, area, 0.5F, 0.5F);
		}

		@Override
		public Layout getLayout() {
			return layout;
		}
	}

	private class BannedTab extends WideTab {
		BannedTab() {
			LinearLayout top = LinearLayout.horizontal().spacing(4);
			top.addChild(CycleButton.<Settings.ListMode>builder(m -> Component.literal(m == Settings.ListMode.BAN ? "Ban these" : "Only allow these"), s().listMode)
				.withValues(Settings.ListMode.values()).displayOnlyValue()
				.withTooltip(m -> Tooltip.create(Component.literal(m == Settings.ListMode.BAN ? "Players can take anything except the marked items." : "Players can only take the marked items.")))
				.create(0, 0, 96, 20, Component.literal("List"), (b, m) -> switchList(m)));
			search = new EditBox(font, 0, 0, fullWidth - 96 - 72 - 48 - 12, 20, search, Component.literal("Search"));
			search.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
			search.setResponder(text -> updateGrid());
			top.addChild(search);
			selectedButton = top.addChild(Button.builder(Component.empty(), b -> {
				selectedOnly = !selectedOnly;
				updateGrid();
			}).width(72).tooltip(tooltip("Click to show only marked items, or everything.")).build());
			top.addChild(Button.builder(Component.literal("Clear"), b -> {
				s().items.clear();
				if (s().listMode == Settings.ListMode.BAN) s().items.addAll(ItemGroups.OPERATOR_ITEMS);
				updateGrid();
				updateFooter();
			}).width(48).tooltip(tooltip("Start over. Only operator items stay banned.")).build());
			layout.addChild(top);

			LinearLayout lists = LinearLayout.horizontal().spacing(4);
			int listHeight = room - 72;
			int groupWidth = Math.min(136, fullWidth * 2 / 5);
			lists.addChild(new GroupList(groupWidth, listHeight, () -> {
				updateGrid();
				updateFooter();
			}));
			List<ItemStack> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).map(ItemStack::new).toList();
			grid = lists.addChild(new ItemGrid(fullWidth - groupWidth - 4, listHeight, all) {
				@Override
				int color(ItemStack stack) {
					return !s().items.contains(ItemGroups.id(stack.getItem())) ? 0 : s().listMode == Settings.ListMode.BAN ? 0xFFFF5555 : 0xFF55FF55;
				}

				@Override
				List<Component> tooltip(ItemStack stack) {
					boolean marked = s().items.contains(ItemGroups.id(stack.getItem()));
					String hint = s().listMode == Settings.ListMode.BAN ? marked ? "Banned. Click to unban" : "Click to ban" : marked ? "Allowed. Click to remove" : "Click to allow";
					return List.of(stack.getHoverName(), Component.literal(hint).withStyle(ChatFormatting.GRAY));
				}

				@Override
				void clicked(ItemStack stack) {
					String id = ItemGroups.id(stack.getItem());
					if (!s().items.remove(id)) s().items.add(id);
					updateItemCount();
					updateFooter();
				}
			});
			layout.addChild(lists);

			LinearLayout bottom = LinearLayout.horizontal().spacing(4);
			int half = (fullWidth - 4) / 2;
			bottom.addChild(toggle("Enchantments", !s().noEnchantments, v -> s().noEnchantments = !v, "Off removes enchantments from everything players take.", half));
			Options.Number same = Options.SAME_ITEM;
			bottom.addChild(slider(same.label(s()), same, () -> same.get(s()), v -> same.set(s(), v), 0, same.help(), half));
			layout.addChild(bottom);
			updateGrid();
		}
	}

	/** Every item the creative menu can find, so potions and enchanted books come in all their kinds. */
	List<ItemStack> creativeItems() {
		CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), false, minecraft.level.registryAccess());
		return List.copyOf(CreativeModeTabs.searchTab().getSearchTabDisplayItems());
	}

	private class LoadoutsTab extends WideTab {
		LoadoutsTab() {
			List<Loadout> all = Loadouts.GAME.all();
			Loadout loadout = Loadouts.GAME.find(editing);
			if (loadout == null && !all.isEmpty()) loadout = all.getFirst();
			Loadout current = loadout;
			editing = current == null ? "" : current.id;
			LoadoutView view = new LoadoutView(Loadouts.GAME, current);

			LinearLayout top = LinearLayout.horizontal().spacing(4);
			int small = 56;
			int half = LoadoutView.WIDTH;
			EditBox name = new EditBox(font, 0, 0, half - 60, 20, Component.literal("Name"));
			name.setMaxLength(24);
			name.setHint(Component.literal(current == null ? "No loadouts yet" : "Name").withStyle(EditBox.SEARCH_HINT_STYLE));
			name.setValue(current == null ? "" : current.name);
			name.setEditable(current != null);
			name.setTooltip(tooltip(current == null ? null : "Click to rename this loadout."));
			name.setResponder(text -> {
				if (current == null || text.isBlank()) return;
				current.name = text.trim();
				Loadouts.GAME.save();
			});
			top.addChild(name);
			Button next = top.addChild(Button.builder(Component.literal(current == null ? "Next" : all.indexOf(current) + 1 + " of " + all.size()), b -> {
				int step = minecraft.hasShiftDown() ? all.size() - 1 : 1;
				editing = all.get((all.indexOf(current) + step) % all.size()).id;
				refresh();
			}).width(small).tooltip(tooltip("Show the next loadout. Shift-click goes back.")).build());
			next.active = all.size() > 1;
			int rest = (fullWidth - half - 4 - 8) / 3;
			top.addChild(Button.builder(Component.literal("New"), b -> {
				editing = Loadouts.GAME.create().id;
				refresh();
			}).width(rest - 10).tooltip(tooltip("Make another loadout. They stay saved until you delete them.")).build());
			Button copy = top.addChild(Button.builder(Component.literal("Copy mine"), b -> {
				List<ItemStack> mine = new ArrayList<>();
				for (int i = 0; i < Loadout.SLOTS; i++) mine.add(minecraft.player.getInventory().getItem(i));
				view.copy(mine);
			}).width(fullWidth - half - 12 - 2 * (rest - 10)).tooltip(tooltip("Fill this loadout with what you're wearing and carrying now, enchantments and all.")).build());
			Button delete = top.addChild(Button.builder(Component.literal("Delete"), b -> askDelete(current)).width(rest - 10).build());
			copy.active = delete.active = current != null;
			layout.addChild(top);

			LinearLayout sides = LinearLayout.horizontal().spacing(4);
			LinearLayout left = LinearLayout.vertical().spacing(4);
			left.addChild(view);
			if (current != null) {
				if (s().gatherMode == Settings.GatherMode.LOADOUT) {
					left.addChild(loadoutChoice(half));
				} else {
					left.addChild(Button.builder(Component.literal("Use loadouts in the next round"), b -> {
						s().gatherMode = Settings.GatherMode.LOADOUT;
						s().loadout = editing;
						refresh();
					}).width(half).tooltip(tooltip("Skips gathering. Everyone gets this loadout, unless you choose another for them in the Players tab.")).build());
				}
			}
			sides.addChild(left);

			LinearLayout right = LinearLayout.vertical().spacing(4);
			int gridWidth = fullWidth - LoadoutView.WIDTH - 4;
			EditBox find = new EditBox(font, 0, 0, gridWidth, 20, Component.literal("Search"));
			find.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
			right.addChild(find);
			ItemGrid items = right.addChild(new ItemGrid(gridWidth, room - 72, creativeItems()) {
				@Override
				int color(ItemStack stack) {
					return 0;
				}

				@Override
				List<Component> tooltip(ItemStack stack) {
					List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
					if (current != null) lines.add(Component.literal("Click to add").withStyle(ChatFormatting.GRAY));
					return lines;
				}

				@Override
				void clicked(ItemStack stack) {
					if (current != null) view.add(stack);
				}
			});
			find.setResponder(text -> items.filter(text, id -> true));
			sides.addChild(right);
			layout.addChild(sides);
		}
	}

	private void askDelete(Loadout loadout) {
		PopupScreen.Builder popup = new PopupScreen.Builder(this, Component.literal("Delete " + loadout.name + "?")).setWidth(240)
			.addMessage(Component.literal("This can't be undone."))
			.addButton(Component.literal("Delete"), p -> {
				Loadouts.GAME.delete(loadout);
				s().loadoutPicks.values().removeIf(loadout.id::equals);
				if (s().loadout.equals(loadout.id)) s().loadout = "";
				p.onClose();
				refresh();
			})
			.addButton(Component.literal("Cancel"), PopupScreen::onClose);
		minecraft.gui.setScreen(popup.build());
	}

	/** The items banned by default make no sense as the only ones allowed, and the other way around. */
	private void switchList(Settings.ListMode mode) {
		s().listMode = mode;
		if (mode == Settings.ListMode.ONLY_ALLOW) {
			if (s().items.equals(new Settings().items)) s().items.clear();
		} else if (s().items.isEmpty()) {
			s().items.addAll(new Settings().items);
		}
		updateGrid();
		updateFooter();
	}

	private boolean nothingAllowed() {
		return s().usesItems() && s().gatherMode != Settings.GatherMode.LOADOUT && s().gatherMode != Settings.GatherMode.KIT && s().listMode == Settings.ListMode.ONLY_ALLOW && s().items.isEmpty();
	}

	private void updateGrid() {
		if (grid == null) return;
		grid.filter(search.getValue(), id -> !selectedOnly || s().items.contains(id));
		updateItemCount();
	}

	private void updateItemCount() {
		selectedButton.setMessage(Component.literal(selectedOnly ? "Show all" : s().items.size() + " marked"));
	}

	// Building blocks

	/** A scrolling two-column page. */
	private class Page implements Tab {
		final GridLayout content = new GridLayout().spacing(4);
		final ScrollableLayout scroll = new ScrollableLayout(minecraft, content, Math.max(40, height - FOOTER - 24 - 12));

		@Override
		public void visitChildren(Consumer<AbstractWidget> children) {
			scroll.visitWidgets(children);
		}

		@Override
		public void doLayout(ScreenRectangle area) {
			scroll.setMaxHeight(area.height() - 12);
			scroll.arrangeElements();
			FrameLayout.alignInRectangle(scroll, area, 0.5F, 0.3F);
		}

		@Override
		public Layout getLayout() {
			return scroll;
		}
	}

	private class Rows {
		private final GridLayout.RowHelper rows;

		Rows(GridLayout.RowHelper rows) {
			this.rows = rows;
		}

		void add(AbstractWidget widget) {
			rows.addChild(widget);
		}

		void wide(net.minecraft.client.gui.layouts.LayoutElement element) {
			rows.addChild(element, 2);
		}

		/** A quiet explanation, on as many lines as it needs. */
		void note(String text) {
			wide(new MultiLineTextWidget(Component.literal(text).withStyle(ChatFormatting.GRAY), font).setMaxWidth(FULL));
		}

		void label(String text) {
			rows.addChild(new StringWidget(FULL, 11, Component.literal(text).withStyle(ChatFormatting.YELLOW), font), 2);
		}
	}

	private AbstractWidget toggle(String label, boolean value, Consumer<Boolean> onChange, String help, int width) {
		return CycleButton.onOffBuilder(value).withTooltip(v -> tooltip(help)).create(0, 0, width, 20, Component.literal(label), (b, v) -> {
			onChange.accept(v);
			changed();
		});
	}

	private <T> AbstractWidget cycle(String label, List<T> values, T value, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width) {
		return CycleButton.<T>builder(v -> Component.literal(name.apply(v)), value).withValues(values).withTooltip(v -> tooltip(help.apply(v)))
			.create(0, 0, width, 20, Component.literal(label), (b, v) -> {
				onChange.accept(v);
				changed();
			});
	}

	/** Opens a list with an explanation for every choice. */
	private <T> AbstractWidget pick(String label, List<T> values, T value, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width) {
		return Button.builder(Component.literal(label + ": " + name.apply(value) + "..."), b -> {
			minecraft.gui.setScreen(new ChoiceScreen<>(this, label, values, value, name, help, v -> {
				onChange.accept(v);
				changed();
				refresh();
			}));
		}).width(width).tooltip(tooltip(help.apply(value))).build();
	}

	private AbstractWidget slider(String label, Options.Number number, IntSupplier get, IntConsumer set, int normal, String help, int width) {
		List<Integer> stops = number.stops(s());
		IntConsumer onChange = v -> {
			set.accept(v);
			changed();
		};
		SettingSlider slider = new SettingSlider(width, stops, get.getAsInt(), v -> label + ": " + number.text(v), onChange,
			() -> minecraft.gui.setScreen(new NumberScreen(this, label, stops.getFirst(), stops.getLast(), get.getAsInt(), normal, number::text, v -> {
				onChange.accept(v);
				refresh();
			})));
		slider.setTooltip(tooltip((help == null ? "" : help + "\n\n") + "Right-click to type a number."));
		return slider;
	}

	/** Asks once more before something that can't be undone. */
	private Button sure(String label, String help, int width, Runnable action) {
		return Button.builder(Component.literal(label), b -> {
			if (!b.getMessage().getString().equals("Sure?")) {
				b.setMessage(Component.literal("Sure?").withStyle(ChatFormatting.RED));
				return;
			}
			action.run();
			b.setMessage(Component.literal(label));
		}).width(width).tooltip(tooltip(help)).build();
	}

	private static Tooltip tooltip(String text) {
		return text == null ? null : Tooltip.create(Component.literal(text));
	}

	// Footer

	private void act(String action) {
		MatchpointClient.saveSettings();
		if (!action.equals("start")) {
			MatchpointClient.send(action, "");
			return;
		}
		MatchpointClient.send(action, MatchpointClient.complete(s()));
	}

	private void askReset() {
		PopupScreen.Builder popup = new PopupScreen.Builder(this, Component.literal("Reset the world?")).setWidth(310)
			.addMessage(Component.literal("Everything goes back to how it was when you pressed Go: blocks, chests, animals and mobs, rules, and where everyone was.\n\nKeep changes leaves the world as it is now, but still gives players their things back."))
			.addButton(Component.literal("Reset world"), p -> {
				act("reset");
				close();
			})
			.addButton(Component.literal("Keep changes"), p -> {
				act("keep");
				close();
			})
			.addButton(Component.literal("Cancel"), PopupScreen::onClose);
		minecraft.gui.setScreen(popup.build());
	}

	private void close() {
		minecraft.gui.setScreen(null);
	}

	private void updateFooter() {
		if (go == null) return;
		State state = MatchpointClient.state;
		boolean busy = state.phase.running() || state.phase == Phase.RESTORING;
		boolean noLoadout = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && Loadouts.GAME.all().isEmpty();
		boolean fighting = state.phase == Phase.FIGHT;
		go.active = state.canExtend || fighting || !busy && !nothingAllowed() && !noLoadout;
		go.setTooltip(tooltip(state.canExtend ? "Give everyone one more minute." : fighting ? "Freeze everything while someone takes a break." : busy ? null
			: noLoadout ? "Make a loadout in the Items tab first." : nothingAllowed() ? "Mark at least one allowed item in the Items tab first." : null));
		String label = state.canExtend ? "+1 minute" : fighting ? state.paused ? "Resume" : "Pause" : state.nextRound ? "Next round" : state.phase == Phase.ENDED ? "Play again" : "Go!";
		go.setMessage(Component.literal(label).withStyle(!go.active ? ChatFormatting.GRAY : ChatFormatting.GREEN));
		boolean gathering = state.phase == Phase.GATHER;
		middle.active = state.phase.running() || state.nextRound;
		middle.setMessage(Component.literal(gathering ? "Fight now" : state.nextRound ? "End match" : "Stop"));
		middle.setTooltip(tooltip(gathering ? "End gathering early and start the countdown." : state.nextRound ? "Don't start another round." : "End the round without a winner."));
		reset.active = state.canReset;
		reset.setTooltip(tooltip(state.canReset ? "Put the world back to how it was." : "Nothing to reset yet."));
		String text = state.phase == Phase.IDLE ? summary() : (state.match.isEmpty() ? "" : state.match + "  -  ") + (state.nextRound ? "Next round starts in a moment" : state.phase.label) + (state.changedBlocks > 0 ? "  -  " + state.changedBlocks + " blocks changed" : "");
		Component message = Component.literal(text).withStyle(ChatFormatting.GRAY);
		status.setMessage(message);
		status.setWidth(font.width(message));
		status.setX((width - font.width(message)) / 2);
	}

	private String summary() {
		long playing = MatchpointClient.state.players.stream().filter(p -> !s().spectators.contains(p.id())).count();
		return playing + (playing == 1 ? " player" : " players") + "  -  " + s().summary();
	}

	/** Everything the pages show that can change by itself. */
	private static String nowShowing() {
		State state = MatchpointClient.state;
		return state.players.toString() + state.records + (state.phase == Phase.FIGHT);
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
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		if (selectedTab() >= PLAYERS_TAB && !nowShowing().equals(shownFor)) refreshSoon();
		if (about != null) MatchpointClient.state.players.stream().filter(p -> p.id().equals(powerOver)).findFirst().ifPresent(p -> about.setMessage(Component.literal(p.about).withStyle(ChatFormatting.GRAY)));
		if (refreshWanted && !mouseDown && !typing()) refresh();
		updateFooter();
	}

	private int selectedTab() {
		return tabBar.getTabs().indexOf(tabs.getCurrentTab());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening) {
			listening = false;
			bind(event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
			refresh();
			return true;
		}
		// The key that opens this also closes it.
		if (!typing() && MatchpointClient.OPEN.matches(event)) {
			onClose();
			return true;
		}
		return tabBar.keyPressed(event) || super.keyPressed(event);
	}

	/** The world keeps running, so the panel always shows what is really happening. */
	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		MatchpointClient.saveSettings();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
