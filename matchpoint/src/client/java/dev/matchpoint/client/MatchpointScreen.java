package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Game;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The panel behind the pause menu button. */
public class MatchpointScreen extends Screen {
	private static final int FOOTER = 48;
	private static final int COLUMN = 148;
	private static final int PLAYERS_TAB = 5;
	private static final int PLAYING = -1;
	private static final int WATCHING = -2;
	private static final int FULL = COLUMN * 2 + 4;

	private final Screen parent;
	private final TabManager tabs = new TabManager(this::addRenderableWidget, this::removeWidget);
	private MenuTabBar tabBar;
	private int selectedTab;
	private int ticks;
	private String playersShown = "";

	private Button go;
	private Button middle;
	private Button reset;
	private StringWidget status;

	private EditBox search;
	private boolean selectedOnly;
	private ItemGrid grid;
	private Button selectedButton;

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
		tabBar = MenuTabBar.builder(tabs, width)
			.addTab(Component.literal("Round"), page(this::roundPage))
			.addTab(Component.literal("Items"), new ItemsTab())
			.addTab(Component.literal("Fight"), page(this::fightPage))
			.addTab(Component.literal("Rules"), page(this::rulesPage))
			.addTab(Component.literal("Mobs"), page(this::mobsPage))
			.addTab(Component.literal("Players"), page(this::playersPage))
			.build();
		addRenderableWidget(tabBar);

		status = addRenderableWidget(new StringWidget(0, height - FOOTER + 6, width, 9, Component.empty(), font));
		int buttonWidth = 72;
		int x = width / 2 - (buttonWidth * 4 + 12) / 2;
		int y = height - 26;
		go = footerButton("Go!", x, y, buttonWidth, b -> {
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
		rememberTab();
		double scroll = tabs.getCurrentTab() instanceof Page page ? page.scroll.getScrollAmount() : 0;
		rebuildWidgets();
		if (tabs.getCurrentTab() instanceof Page page) page.scroll.setScrollAmount(scroll);
	}

	// Pages

	private void roundPage(Rows rows) {
		LinearLayout presets = LinearLayout.horizontal().spacing(3);
		for (Settings.Preset preset : Settings.Preset.values()) {
			presets.addChild(Button.builder(Component.literal(preset.label), b -> {
				MatchpointClient.use(s().withPreset(preset));
				refresh();
			}).width(57).tooltip(Tooltip.create(Component.literal(preset.description + "\n\nKeeps your item list and map."))).build());
		}
		rows.label("Quick setups");
		rows.wide(presets);
		LinearLayout own = LinearLayout.horizontal().spacing(3);
		for (int i = 0; i < Setups.SLOTS; i++) own.addChild(setupButton(i));
		rows.wide(own);
		rows.label("How people get items");
		rows.add(cycle("Items from", List.of(Settings.GatherMode.values()), s().gatherMode, m -> m.label, m -> switch (m) {
			case TIMER -> "Everyone grabs as much as they can before time runs out.";
			case ITEM_LIMIT -> "Everyone picks a set number of items. Starts once everyone is ready.";
			case KIT -> "No gathering. Everyone gets a copy of what you're carrying right now. Playing again uses the same kit, so reset first to change it.";
			case RANDOM -> "No gathering. Everyone gets random items.";
		}, m -> {
			s().gatherMode = m;
			refresh();
		}));
		switch (s().gatherMode) {
			case TIMER -> rows.add(slider(10, 900, 10, s().gatherSeconds, v -> "Time: " + Settings.duration(v), v -> s().gatherSeconds = v, "How long everyone has to grab items."));
			case ITEM_LIMIT -> {
				rows.add(slider(1, 41, 1, s().itemSlots, v -> "Items each: " + v, v -> s().itemSlots = v, "How many inventory slots each player may fill. A full stack counts as one."));
				rows.add(slider(0, 600, 30, s().limitSeconds, v -> "Time cap: " + (v == 0 ? "Off" : Settings.duration(v)), v -> s().limitSeconds = v, "Start anyway after this long, even if someone isn't ready."));
			}
			case KIT -> {
			}
			case RANDOM -> {
				rows.add(slider(1, 36, 1, s().randomItems, v -> "Items each: " + v, v -> s().randomItems = v, "How many random stacks everyone gets."));
				rows.add(toggle("Same loot for all", s().sameLoot, v -> s().sameLoot = v, "On: everyone gets the same random items. Off: pure luck."));
			}
		}
		rows.label("Match");
		rows.wide(slider(1, 10, 1, s().winsNeeded, v -> v == 1 ? "Single round" : "First to " + v + " wins", v -> s().winsNeeded = v,
			"Keeps score over several rounds. The world resets and the next round starts by itself until someone has enough wins.", FULL));
		rows.label("Tidying up");
		if (s().gatherMode == Settings.GatherMode.TIMER || s().gatherMode == Settings.GatherMode.ITEM_LIMIT) {
			rows.add(toggle("Undo building", s().cleanBeforeFight, v -> s().cleanBeforeFight = v, "Removes anything placed, broken or dropped while gathering before the fight starts."));
		}
		rows.add(toggle("Reset between rounds", s().autoReset, v -> s().autoReset = v, "Puts the world back by itself when you press Go again."));
		rows.add(toggle("Give old items back", s().returnItems, v -> s().returnItems = v, "Reset hands everyone the inventory and XP they had before the first round."));
	}

	private Button setupButton(int slot) {
		Settings saved = Setups.load(slot);
		String name = "My setup " + (slot + 1);
		return Button.builder(Component.literal(saved == null ? "Save as " + (slot + 1) : name), b -> {
			if (saved == null || minecraft.hasShiftDown()) {
				Setups.save(slot, s());
			} else {
				// Who plays depends on who is here today, not on the setup.
				saved.spectators = s().spectators;
				saved.teamPicks = s().teamPicks;
				MatchpointClient.use(saved);
			}
			refresh();
		}).width(98).tooltip(tooltip(saved == null ? "Remember everything you've chosen in this panel, including items and map."
			: rules(saved) + "\n\nClick to use it. Shift-click to replace it with what you have now.")).build();
	}

	private void fightPage(Rows rows) {
		rows.label("Map");
		rows.wide(cycle("Map", List.of(ArenaMap.values()), s().map, m -> m.label, m -> m.description, m -> {
			s().map = m;
			refresh();
		}, FULL));
		rows.wide(new StringWidget(FULL, 10, Component.literal(s().map.description).withStyle(ChatFormatting.GRAY), font).setMaxWidth(FULL, StringWidget.TextOverflow.SCROLLING));
		if (s().map == ArenaMap.MY_WORLD) {
			rows.add(slider(4, 200, 4, s().spacing, v -> "Spacing: " + v + " blocks", v -> s().spacing = v, "How far each player starts from the next one."));
		} else {
			rows.add(cycle("Size", List.of(Settings.MapSize.values()), s().mapSize, m -> m.label, m -> m == Settings.MapSize.AUTO ? "Picks a size that fits the number of players." : m.radius * 2 + " blocks across. Players start evenly spaced around it.", m -> s().mapSize = m));
		}
		rows.add(slider(0, 20, 1, s().borderMinutes, v -> "Shrinking border: " + (v == 0 ? "Off" : v + " min"), v -> s().borderMinutes = v, "The world border closes in over this long, forcing everyone together."));
		rows.add(slider(0, 10, 1, s().supplyMinutes, v -> "Supply drops: " + (v == 0 ? "Off" : "every " + v + " min"), v -> s().supplyMinutes = v, "A chest with useful items appears in the middle. Good for getting people to meet."));
		rows.label("Winning");
		rows.add(slider(1, 10, 1, s().lives, v -> "Lives: " + v, v -> s().lives = v, "How many times you can die before you're out."));
		rows.add(slider(0, 60, 1, s().fightMinutes, v -> "Time limit: " + (v == 0 ? "None" : v + " min"), v -> s().fightMinutes = v, "When time runs out, most lives wins, then most health."));
		rows.add(cycle("Teams", List.of(0, 2, 3, 4), s().teams, n -> n == 0 ? "Off" : n + " teams", n -> "Teams are picked at random each round. Choose who goes where in the Players tab.", n -> {
			s().teams = n;
			refresh();
		}));
		if (s().teams > 0) rows.add(toggle("Friendly fire", s().friendlyFire, v -> s().friendlyFire = v, "Whether teammates can hurt each other."));
		rows.label("Players");
		rows.add(slider(1, 40, 1, s().hearts, v -> "Hearts: " + v, v -> s().hearts = v, "Everyone's maximum health. Normal is 10."));
		rows.add(slider(0, 180, 5, s().graceSeconds, v -> "Grace period: " + (v == 0 ? "Off" : Settings.duration(v)), v -> s().graceSeconds = v, "Players can't hurt each other for this long after GO."));
		rows.add(toggle("Starter food", s().starterFood, v -> s().starterFood = v, "Gives everyone 16 steak when the fight starts."));
		rows.add(slider(0, 20, 1, s().healOnKill, v -> "Heal per kill: " + (v == 0 ? "Off" : v + (v == 1 ? " heart" : " hearts")), v -> s().healOnKill = v, "Winning one fight won't leave you helpless in the next."));
		rows.add(cycle("Outline players", List.of(Settings.Reveal.values()), s().reveal, r -> r.label, r -> switch (r) {
			case NEVER -> "Nobody can be seen through walls.";
			case LAST_TWO -> "The last two players are outlined through walls, so nobody can hide forever.";
			case ALWAYS -> "Everyone is outlined through walls.";
		}, r -> s().reveal = r));
	}

	private void rulesPage(Rows rows) {
		rows.label("Staying alive");
		rows.add(toggle("Keep inventory", s().keepInventory, v -> s().keepInventory = v, "Keep your items when you die. Matters when players have more than one life."));
		rows.add(toggle("PvP", s().pvp, v -> s().pvp = v, "Whether players can hurt each other at all."));
		rows.add(toggle("Natural healing", s().naturalRegen, v -> s().naturalRegen = v, "Heal by having a full food bar."));
		rows.add(toggle("Hunger", s().hunger, v -> s().hunger = v, "Off keeps everyone's food bar full."));
		rows.add(toggle("Fall damage", s().fallDamage, v -> s().fallDamage = v, null));
		rows.add(toggle("Fire damage", s().fireDamage, v -> s().fireDamage = v, "Includes lava."));
		rows.label("Items");
		rows.add(toggle("Enchantments", !s().noEnchantments, v -> s().noEnchantments = !v, "Off removes enchantments from everything."));
		rows.add(slider(0, 10, 1, s().maxSameItem, v -> "Same item: " + (v == 0 ? "No limit" : "max " + v), v -> s().maxSameItem = v, "How many slots the same item can fill while gathering. Stops 10 totems."));
		rows.add(toggle("Glowing arrows", s().glowingArrows, v -> s().glowingArrows = v, "Off turns spectral arrows into normal ones, so nobody lights up by surprise."));
		rows.label("World");
		rows.add(cycle("Difficulty", List.of(Settings.Difficulty.values()), s().difficulty, MatchpointScreen::nice, d -> null, d -> s().difficulty = d));
		rows.add(cycle("Time", List.of(Settings.Time.values()), s().time, t -> switch (t) {
			case KEEP -> "Don't change";
			case DAY -> "Always day";
			case NIGHT -> "Always night";
			case CYCLE -> "Day and night";
		}, t -> null, t -> s().time = t));
		rows.add(cycle("Weather", List.of(Settings.Weather.values()), s().weather, w -> w == Settings.Weather.KEEP ? "Don't change" : nice(w), w -> null, w -> s().weather = w));
		rows.add(toggle("Locator bar", s().locatorBar, v -> s().locatorBar = v, "Shows where other players are above the hotbar."));
		rows.add(toggle("Scoreboard", s().scoreboard, v -> s().scoreboard = v, "Shows wins, lives and kills at the side of everyone's screen."));
		rows.add(toggle("Fire spreads", s().fireSpread, v -> s().fireSpread = v, null));
		rows.add(toggle("TNT explodes", s().tntExplodes, v -> s().tntExplodes = v, null));
	}

	private void mobsPage(Rows rows) {
		rows.wide(slider(0, Settings.NO_MOB_LIMIT, 1, s().maxMobs, v -> "Most mobs at once: " + (v == Settings.NO_MOB_LIMIT ? "No limit" : v == 0 ? "None" : v), v -> s().maxMobs = v,
			"Extra mobs disappear during the round. Pets and named mobs are always left alone, and Reset brings the rest back.", FULL));
		rows.add(toggle("Hostile mobs", s().hostileMobs, v -> s().hostileMobs = v, "Zombies, creepers and friends."));
		rows.add(toggle("Peaceful mobs", s().passiveMobs, v -> s().passiveMobs = v, "Cows, villagers, fish and so on."));
		rows.add(toggle("Mobs break blocks", s().mobGriefing, v -> s().mobGriefing = v, "Creeper holes, endermen moving blocks and so on."));
	}

	private void playersPage(Rows rows) {
		playersShown = MatchpointClient.state.players.toString();
		rows.label(s().teams > 0 ? "Click to choose a team, or who just watches" : "Click to switch between playing and watching");
		List<Integer> choices = new ArrayList<>(List.of(PLAYING));
		for (int i = 0; i < s().teams; i++) choices.add(i);
		choices.add(WATCHING);
		for (State.PlayerInfo player : MatchpointClient.state.players) {
			int pick = s().teamPicks.getOrDefault(player.id(), PLAYING);
			int now = s().spectators.contains(player.id()) ? WATCHING : pick < s().teams ? pick : PLAYING;
			rows.add(cycle(player.name(), choices, now, i -> i == WATCHING ? "Watching" : i == PLAYING ? s().teams > 0 ? "Any team" : "Playing" : Game.TEAM_NAMES.get(i), i -> null, i -> {
				if (i == WATCHING) s().spectators.add(player.id());
				else s().spectators.remove(player.id());
				if (i >= 0) s().teamPicks.put(player.id(), i);
				else if (i == PLAYING) s().teamPicks.remove(player.id());
			}));
		}
		if (MatchpointClient.state.players.size() < 2) {
			rows.label("Want company? Open your world to LAN.");
			rows.label("Friends can join without this mod.");
		}
	}

	/** The Items tab fills the whole area with the item grid, so it lays itself out. */
	private class ItemsTab implements Tab {
		private final LinearLayout layout = LinearLayout.vertical().spacing(4);
		private final int gridHeight = Math.max(36, height - FOOTER - 24 - 56);

		ItemsTab() {
			int gridWidth = Math.min(FULL + 72, width - 16);
			LinearLayout top = LinearLayout.horizontal().spacing(4);
			top.addChild(CycleButton.<Settings.ListMode>builder(m -> Component.literal(m == Settings.ListMode.BAN ? "Ban these" : "Only allow these"), s().listMode)
				.withValues(Settings.ListMode.values()).displayOnlyValue()
				.withTooltip(m -> Tooltip.create(Component.literal(m == Settings.ListMode.BAN ? "Players can take anything except the marked items." : "Players can only take the marked items.")))
				.create(0, 0, 96, 20, Component.literal("List"), (b, m) -> switchList(m)));
			search = new EditBox(font, 0, 0, gridWidth - 96 - 80 - 8, 20, search, Component.literal("Search"));
			search.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
			search.setResponder(text -> updateGrid());
			top.addChild(search);
			selectedButton = top.addChild(Button.builder(Component.empty(), b -> {
				selectedOnly = !selectedOnly;
				updateGrid();
			}).width(80).tooltip(Tooltip.create(Component.literal("Click to show only marked items, or everything."))).build());
			layout.addChild(top);

			LinearLayout groups = LinearLayout.horizontal().spacing(1);
			for (ItemGroups.Group group : ItemGroups.ALL) groups.addChild(new GroupButton(group));
			layout.addChild(groups, settings -> settings.alignHorizontallyCenter());
			grid = layout.addChild(new ItemGrid(gridWidth, gridHeight, MatchpointScreen.this::updateItemCount));
			updateGrid();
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
		boolean gathering = s().gatherMode == Settings.GatherMode.TIMER || s().gatherMode == Settings.GatherMode.ITEM_LIMIT;
		return gathering && s().listMode == Settings.ListMode.ONLY_ALLOW && s().items.isEmpty();
	}

	private void updateGrid() {
		if (grid == null) return;
		grid.filter(search.getValue(), selectedOnly);
		updateItemCount();
	}

	private void updateItemCount() {
		selectedButton.setMessage(Component.literal(selectedOnly ? "Show all" : s().items.size() + " marked"));
	}

	/** Marks or unmarks a whole group with one click. */
	private class GroupButton extends Button {
		private final ItemStack icon;
		private final List<String> ids;

		GroupButton(ItemGroups.Group group) {
			super(0, 0, 20, 20, Component.literal(group.name()), b -> ((GroupButton) b).toggle(), DEFAULT_NARRATION);
			setTooltip(Tooltip.create(Component.literal(group.name() + "\nClick to mark or unmark all of them.")));
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(group.icon()));
			icon = new ItemStack(item);
			ids = ItemGroups.items(group).stream().map(ItemGroups::id).toList();
		}

		private void toggle() {
			if (s().items.containsAll(ids)) ids.forEach(s().items::remove);
			else s().items.addAll(ids);
			updateGrid();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics) {
			extractDefaultSprite(graphics);
			graphics.fakeItem(icon, getX() + 2, getY() + 2);
			if (s().items.containsAll(ids)) graphics.outline(getX(), getY(), width, height, s().listMode == Settings.ListMode.BAN ? 0xFFFF5555 : 0xFF55FF55);
		}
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

	private Page page(Consumer<Rows> fill) {
		Page page = new Page();
		fill.accept(new Rows(page.content.createRowHelper(2)));
		page.scroll.arrangeElements();
		return page;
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

		void label(String text) {
			rows.addChild(new StringWidget(FULL, 11, Component.literal(text).withStyle(ChatFormatting.YELLOW), font), 2);
		}
	}

	private AbstractWidget toggle(String label, boolean value, Consumer<Boolean> onChange, String help) {
		return CycleButton.onOffBuilder(value).withTooltip(v -> tooltip(help)).create(0, 0, COLUMN, 20, Component.literal(label), (b, v) -> {
			onChange.accept(v);
			updateFooter();
		});
	}

	private <T> AbstractWidget cycle(String label, List<T> values, T value, Function<T, String> name, Function<T, String> help, Consumer<T> onChange) {
		return cycle(label, values, value, name, help, onChange, COLUMN);
	}

	private <T> AbstractWidget cycle(String label, List<T> values, T value, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width) {
		return CycleButton.<T>builder(v -> Component.literal(name.apply(v)), value).withValues(values).withTooltip(v -> tooltip(help.apply(v)))
			.create(0, 0, width, 20, Component.literal(label), (b, v) -> {
				onChange.accept(v);
				updateFooter();
			});
	}

	private AbstractWidget slider(int min, int max, int step, int value, IntFunction<String> text, IntConsumer onChange, String help) {
		return slider(min, max, step, value, text, onChange, help, COLUMN);
	}

	private AbstractWidget slider(int min, int max, int step, int value, IntFunction<String> text, IntConsumer onChange, String help, int width) {
		SettingSlider slider = new SettingSlider(width, min, max, step, value, text, v -> {
			onChange.accept(v);
			updateFooter();
		});
		slider.setTooltip(tooltip(help));
		return slider;
	}

	private static Tooltip tooltip(String text) {
		return text == null ? null : Tooltip.create(Component.literal(text));
	}

	private static String nice(Enum<?> value) {
		return value.name().charAt(0) + value.name().substring(1).toLowerCase(java.util.Locale.ROOT);
	}

	// Footer

	private void act(String action) {
		MatchpointClient.saveSettings();
		MatchpointClient.send(action, action.equals("start") ? s().toJson() : "");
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
		go.active = !busy && !nothingAllowed();
		go.setTooltip(tooltip(nothingAllowed() ? "Mark at least one allowed item in the Items tab first." : null));
		go.setMessage(Component.literal(state.nextRound ? "Next round" : state.phase == Phase.ENDED ? "Play again" : "Go!").withStyle(!go.active ? ChatFormatting.GRAY : ChatFormatting.GREEN));
		boolean gathering = state.phase == Phase.GATHER;
		middle.active = state.phase.running() || state.nextRound;
		middle.setMessage(Component.literal(gathering ? "Fight now" : state.nextRound ? "End match" : "Stop"));
		middle.setTooltip(tooltip(gathering ? "End gathering early and start the countdown." : state.nextRound ? "Don't start another round." : "End the round without a winner."));
		reset.active = state.canReset;
		reset.setTooltip(tooltip(state.canReset ? "Put the world back to how it was." : "Nothing to reset yet."));
		String text = state.phase == Phase.IDLE ? summary() : (state.nextRound ? "Next round starts in a moment" : state.phase.label) + (state.changedBlocks > 0 ? "  -  " + state.changedBlocks + " blocks changed" : "");
		Component message = Component.literal(text).withStyle(ChatFormatting.GRAY);
		status.setMessage(message);
		status.setWidth(font.width(message));
		status.setX((width - font.width(message)) / 2);
	}

	private String summary() {
		long playing = MatchpointClient.state.players.stream().filter(p -> !s().spectators.contains(p.id())).count();
		return playing + (playing == 1 ? " player" : " players") + "  -  " + rules(s());
	}

	/** The choices that matter most, in one line. */
	private static String rules(Settings s) {
		String gather = switch (s.gatherMode) {
			case TIMER -> Settings.duration(s.gatherSeconds) + " to gather";
			case ITEM_LIMIT -> s.itemSlots + " items each";
			case KIT -> "your kit";
			case RANDOM -> "random loot";
		};
		boolean sized = s.map != ArenaMap.MY_WORLD && s.mapSize != Settings.MapSize.AUTO;
		String where = s.map.label + (sized ? " (" + s.mapSize.label.toLowerCase(java.util.Locale.ROOT) + ")" : "");
		return gather + "  -  " + where + "  -  " + s.lives + (s.lives == 1 ? " life" : " lives") + (s.winsNeeded > 1 ? "  -  first to " + s.winsNeeded : "");
	}

	@Override
	public void tick() {
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		String players = MatchpointClient.state.players.toString();
		if (selectedTab() == PLAYERS_TAB && !players.equals(playersShown)) refresh();
		updateFooter();
	}

	private int selectedTab() {
		return tabBar.getTabs().indexOf(tabs.getCurrentTab());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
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
