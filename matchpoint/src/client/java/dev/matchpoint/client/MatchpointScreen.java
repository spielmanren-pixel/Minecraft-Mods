package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Game;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Loadout;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import dev.matchpoint.Twist;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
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
	private static final int PLAYERS_TAB = 3;
	private static final int ITEMS_TAB = 2;
	private static final int PLAYING = -1;
	private static final int WATCHING = -2;
	private static final int FULL = COLUMN * 2 + 4;

	private final Screen parent;
	private final TabManager tabs = new TabManager(this::addRenderableWidget, this::removeWidget);
	private MenuTabBar tabBar;
	private int selectedTab;
	private int ticks;
	private String playersShown = "";
	private boolean refreshOnRelease;
	private boolean showHandicaps;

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
		tabBar = MenuTabBar.builder(tabs, width)
			.addTab(Component.literal("Play"), page(this::playPage))
			.addTab(Component.literal("Winning"), page(this::winningPage))
			.addTab(Component.literal("Items"), loadoutsShown ? new LoadoutsTab() : new BannedTab())
			.addTab(Component.literal("Players"), page(this::playersPage))
			.addTab(Component.literal("Rules"), page(this::rulesPage))
			.addTab(Component.literal("World"), page(this::worldPage))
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
		refreshOnRelease = false;
		rememberTab();
		double scroll = tabs.getCurrentTab() instanceof Page page ? page.scroll.getScrollAmount() : 0;
		rebuildWidgets();
		if (tabs.getCurrentTab() instanceof Page page) page.scroll.setScrollAmount(scroll);
	}

	/** Rebuilding while a slider is being dragged would let go of it, so wait for the mouse. */
	private void refreshSoon() {
		refreshOnRelease = true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean handled = super.mouseReleased(event);
		if (refreshOnRelease) refresh();
		return handled;
	}

	private void openTab(int tab) {
		selectedTab = tab;
		rebuildWidgets();
	}

	// Pages

	/** What you change most: which game, where the items come from, and where to fight. */
	private void playPage(Rows rows) {
		rows.label("Pick a game");
		Settings.Preset[] presets = Settings.Preset.values();
		String now = s().toJson();
		for (int i = 0; i < presets.length; i += 4) {
			LinearLayout row = LinearLayout.horizontal().spacing(4);
			for (int j = i; j < Math.min(i + 4, presets.length); j++) {
				Settings.Preset preset = presets[j];
				boolean active = s().withPreset(preset).toJson().equals(now);
				row.addChild(Button.builder(Component.literal(preset.label).withStyle(active ? ChatFormatting.GREEN : ChatFormatting.WHITE), b -> {
					MatchpointClient.use(s().withPreset(preset));
					refresh();
				}).width(72).tooltip(tooltip(preset.description + "\n\nSets everything up. Then press Go!, or change what you like first.")).build());
			}
			rows.wide(row);
		}

		rows.label("Items and map");
		if (!s().usesItems()) {
			rows.note("The arms race hands out the weapons, so there is nothing to gather.");
			addMap(rows);
		} else {
			rows.add(cycle("Items from", List.of(Settings.GatherMode.values()), s().gatherMode, m -> m.label, m -> switch (m) {
				case TIMER -> "Everyone grabs as much as they can before time runs out.";
				case ITEM_LIMIT -> "Everyone picks a set number of items. Starts once everyone is ready.";
				case LOADOUT -> "No gathering. Everyone gets a loadout you made in the Items tab.";
				case KIT -> "No gathering. Everyone gets a copy of what you're carrying right now. Playing again uses the same kit, so reset first to change it.";
				case RANDOM -> "No gathering. Completely random: every allowed item is just as likely.";
			}, m -> {
				s().gatherMode = m;
				if (m == Settings.GatherMode.LOADOUT) loadoutsShown = true;
				refresh();
			}));
			switch (s().gatherMode) {
				case TIMER -> rows.add(slider(10, 900, 10, s().gatherSeconds, v -> "Time: " + Settings.duration(v), v -> s().gatherSeconds = v, "How long everyone has to grab items. You can add a minute while they gather."));
				case ITEM_LIMIT -> {
					rows.add(slider(1, 41, 1, s().itemSlots, v -> "Items each: " + v, v -> s().itemSlots = v, "How many inventory slots each player may fill. A full stack counts as one."));
					rows.add(slider(0, 600, 30, s().limitSeconds, v -> "Time cap: " + (v == 0 ? "Off" : Settings.duration(v)), v -> s().limitSeconds = v, "Start anyway after this long, even if someone isn't ready."));
				}
				case LOADOUT -> rows.add(loadoutChoice(COLUMN));
				case KIT -> {
				}
				case RANDOM -> {
					rows.add(slider(1, 36, 1, s().randomItems, v -> "Items each: " + v, v -> s().randomItems = v, "How many random stacks everyone gets."));
					rows.add(toggle("Same loot for all", s().sameLoot, v -> s().sameLoot = v, "On: everyone gets the same random items. Off: pure luck."));
				}
			}
			AbstractWidget gear = cycle("Starter gear", List.of(Settings.StarterGear.values()), s().starterGear, g -> g.label, g -> switch (g) {
				case NONE -> "Only what players got for themselves.";
				case FOOD -> "Everyone also gets 16 steak when the fight starts.";
				case IRON -> "Everyone also gets iron armor, a sword, a shield, a bow and food. Never replaces armor they already wear.";
				case DIAMOND -> "Everyone also gets diamond armor, a sword, a shield, a bow and food. Never replaces armor they already wear.";
			}, g -> s().starterGear = g);
			// Next to the item settings when there's a gap, so the map settings always start a new line.
			boolean gap = s().gatherMode != Settings.GatherMode.TIMER && s().gatherMode != Settings.GatherMode.LOADOUT;
			if (gap) rows.add(gear);
			addMap(rows);
			if (!gap) rows.add(gear);
		}

		rows.label("My setups");
		LinearLayout own = LinearLayout.horizontal().spacing(3);
		for (int i = 0; i < Setups.SLOTS; i++) own.addChild(setupButton(i));
		rows.wide(own);
		rows.add(Button.builder(Component.literal("Copy setup as text"), b -> {
			Settings copy = Settings.fromJson(s().toJson());
			Settings.keepPeople(new Settings(), copy);
			minecraft.keyboardHandler.setClipboard(copy.toJson());
			b.setMessage(Component.literal("Copied!"));
		}).width(COLUMN).tooltip(tooltip("Puts everything you've chosen on the clipboard, to send to another host.")).build());
		rows.add(Button.builder(Component.literal("Paste setup"), b -> {
			String text = minecraft.keyboardHandler.getClipboard().trim();
			if (!text.startsWith("{") || !text.contains("\"gatherMode\"")) {
				b.setMessage(Component.literal("No setup on the clipboard"));
				return;
			}
			Settings pasted = Settings.fromJson(text);
			Settings.keepPeople(s(), pasted);
			MatchpointClient.use(pasted);
			refresh();
		}).width(COLUMN).tooltip(tooltip("Use a setup someone sent you. Copy their text first. Loadouts aren't included.")).build());
	}

	private void addMap(Rows rows) {
		rows.add(pick("Map", List.of(ArenaMap.values()), s().map, m -> m.label, m -> m.description, m -> s().map = m, COLUMN));
		if (s().map == ArenaMap.MY_WORLD) {
			rows.add(slider(4, 200, 4, s().spacing, v -> "Spacing: " + v + " blocks", v -> s().spacing = v, "How far each player starts from the next one."));
		} else {
			rows.add(cycle("Size", List.of(Settings.MapSize.values()), s().mapSize, m -> m.label, m -> m == Settings.MapSize.AUTO ? "Picks a size that fits the number of players." : m.radius * 2 + " blocks across. Players start evenly spaced around it.", m -> s().mapSize = m));
		}
	}

	/** Which loadout everyone gets. Used on the Play tab and next to the loadouts themselves. */
	private AbstractWidget loadoutChoice(int width) {
		List<String> choices = new ArrayList<>(Loadouts.all().stream().map(l -> l.id).toList());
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
			case Settings.PLAYERS_CHOOSE -> "Players click the one they want in chat. They have 30 seconds.";
			default -> "To give someone a different one, go to the Players tab.";
		}, id -> s().loadout = id, width);
	}

	private String loadoutName(String id) {
		if (id.equals(Settings.RANDOM_LOADOUT)) return "Surprise";
		if (id.equals(Settings.PLAYERS_CHOOSE)) return "Own choice";
		Loadout loadout = Loadouts.find(id);
		return loadout == null ? "Same as everyone" : loadout.name;
	}

	private Button setupButton(int slot) {
		Settings saved = Setups.load(slot);
		String name = "My setup " + (slot + 1);
		return Button.builder(Component.literal(saved == null ? "Save as " + (slot + 1) : name), b -> {
			if (saved == null || minecraft.hasShiftDown()) {
				Setups.save(slot, s());
			} else {
				// Who plays depends on who is here today, not on the setup.
				Settings.keepPeople(s(), saved);
				MatchpointClient.use(saved);
			}
			refresh();
		}).width(98).tooltip(tooltip(saved == null ? "Remember everything you've chosen in this panel, including items and map."
			: rules(saved) + "\n\nClick to use it. Shift-click to replace it with what you have now.")).build();
	}

	private void winningPage(Rows rows) {
		rows.label("How to win a round");
		rows.wide(pick("Goal", List.of(Settings.Goal.values()), s().goal, g -> g.label, g -> g.description, g -> {
			s().goal = g;
			s().clamp();
		}, FULL));
		rows.note(s().goal.description);
		if (s().goal == Settings.Goal.LAST_STANDING) {
			rows.add(slider(1, 10, 1, s().lives, v -> "Lives: " + v, v -> {
				boolean changed = (v > 1) != (s().lives > 1);
				s().lives = v;
				if (changed) refreshSoon();
			}, "How many times you can die before you're out."));
		}
		if (s().goal.timed()) {
			boolean hill = s().goal == Settings.Goal.HILL;
			rows.add(slider(10, 300, 5, s().hillSeconds, v -> (hill ? "Hold it for: " : "Be it for: ") + Settings.duration(v), v -> s().hillSeconds = v,
				hill ? "Time adds up, so you can leave and come back. It only counts while no enemy is in the ring." : "Time adds up over the round. The juggernaut has 10 extra hearts and hits harder."));
		}
		if (s().goal == Settings.Goal.ARMS_RACE) rows.add(slider(3, 12, 1, s().weapons, v -> "Weapons: " + v, v -> s().weapons = v, "How many kills it takes to win, each with the next weapon."));
		boolean needsTime = s().goal.needsTimeLimit();
		rows.add(slider(needsTime ? 1 : 0, 60, 1, s().fightMinutes, v -> "Time limit: " + (v == 0 ? "None" : v + " min"), v -> {
			boolean changed = (v > 0) != (s().fightMinutes > 0);
			s().fightMinutes = v;
			if (changed) refreshSoon();
		}, "How long a round can last."));
		if (s().goal == Settings.Goal.LAST_STANDING && s().fightMinutes > 0) {
			rows.add(toggle("Sudden death", s().suddenDeath, v -> s().suddenDeath = v, "When time is up, everyone is outlined, healing stops and the border closes in. Off: most lives wins, then most health."));
		}
		if ((s().endless() || s().lives > 1) && !s().goal.ownGear()) {
			rows.add(cycle("When you die", List.of(Settings.AfterDying.values()), s().afterDying, a -> a.label, a -> switch (a) {
				case REFILL -> "You come back with everything you started the fight with. Nothing drops.";
				case KEEP -> "You come back with what you had.";
				case DROP -> "Your items drop, and you come back with only the starter gear.";
			}, a -> s().afterDying = a));
		}
		if (s().endless() || s().lives > 1) {
			rows.add(slider(0, 30, 1, s().respawnSeconds, v -> "Come back after: " + (v == 0 ? "No wait" : v + "s"), v -> s().respawnSeconds = v, "How long you watch before you're back in. You're safe for 3 seconds after that."));
		}

		rows.label("How to win the match");
		rows.wide(cycle("Play", List.of(Settings.MatchMode.values()), s().matchMode, m -> m.label, m -> switch (m) {
			case SINGLE -> "Play one round at a time.";
			case ROUNDS -> "Play this many rounds. The best total wins. A tie means extra rounds.";
			case FIRST_TO -> "Keep playing rounds until someone gets there.";
		}, m -> {
			s().matchMode = m;
			refresh();
		}, FULL));
		if (s().matchMode == Settings.MatchMode.SINGLE) return;
		rows.add(cycle("Winner by", List.of(Settings.WinBy.values()), s().winBy, w -> w.label, w -> w.description, w -> {
			s().winBy = w;
			refresh();
		}));
		if (s().matchMode == Settings.MatchMode.ROUNDS) {
			rows.add(slider(2, 20, 1, s().matchTarget, v -> v + " rounds", v -> s().matchTarget = v, "The world resets and the next round starts by itself."));
		} else {
			boolean survival = s().winBy == Settings.WinBy.SURVIVAL;
			rows.add(slider(2, s().winBy == Settings.WinBy.WINS ? 10 : 100, 1, s().matchTarget, v -> "First to " + (survival ? Settings.duration(v * 10) : v), v -> s().matchTarget = v, "The world resets and the next round starts by itself."));
		}
		rows.add(slider(5, 60, 5, s().breakSeconds, v -> "Break: " + v + "s", v -> s().breakSeconds = v, "Time between rounds."));
		rows.add(toggle("Help who's behind", s().underdog, v -> s().underdog = v, "One extra heart for every round win you are behind the best player, up to 5. Keeps it fun with mixed skill."));
	}

	private void rulesPage(Rows rows) {
		rows.label("Make it exciting");
		rows.add(pick("Twist", List.of(Twist.values()), s().twist, t -> t.label, t -> t.description, t -> s().twist = t, COLUMN));
		rows.add(cycle("Outline players", List.of(Settings.Reveal.values()), s().reveal, r -> r.label, r -> switch (r) {
			case NEVER -> "Nobody can be seen through walls.";
			case FLASHING -> "Every minute, everyone flashes three times and can be seen through walls. Then they're hidden again.";
			case LAST_TWO -> "The last two players are outlined through walls, so nobody can hide forever.";
			case LEADER -> "Whoever is winning is outlined through walls. Get them!";
			case ALWAYS -> "Everyone is always outlined through walls.";
		}, r -> s().reveal = r));
		rows.add(slider(0, 20, 1, s().borderMinutes, v -> "Shrinking border: " + (v == 0 ? "Off" : v + " min"), v -> {
			boolean changed = (v > 0) != (s().borderMinutes > 0);
			s().borderMinutes = v;
			if (changed) refreshSoon();
		}, "The world border closes in over this long, forcing everyone together."));
		rows.add(slider(0, 10, 1, s().supplyMinutes, v -> "Supply drops: " + (v == 0 ? "Off" : "every " + v + " min"), v -> {
			boolean changed = (v > 0) != (s().supplyMinutes > 0);
			s().supplyMinutes = v;
			if (changed) refreshSoon();
		}, "A chest with useful items appears. Good for getting people to meet."));
		if (s().borderMinutes > 0) rows.add(slider(4, 60, 2, s().borderSize, v -> "Shrinks to: " + v + " blocks", v -> s().borderSize = v, "How wide the last bit of ground is."));
		if (s().supplyMinutes > 0) rows.add(cycle("Drops land", List.of(false, true), s().supplyAnywhere, v -> v ? "Anywhere" : "In the middle", v -> "Chat tells everyone the exact spot.", v -> s().supplyAnywhere = v));
		rows.add(toggle("Tracker compass", s().tracker, v -> s().tracker = v, "Everyone gets a compass that points at the nearest enemy. Hold it to see who it is and how far."));
		rows.label("Combat");
		rows.add(toggle("PvP", s().pvp, v -> s().pvp = v, "Whether players can hurt each other at all."));
		rows.add(toggle("No hit cooldown", s().noCooldown, v -> s().noCooldown = v, "Every hit is at full strength, however fast you click. Like old Minecraft PvP."));
		rows.add(slider(0, 180, 5, s().graceSeconds, v -> "Grace period: " + (v == 0 ? "Off" : Settings.duration(v)), v -> s().graceSeconds = v, "Players can't hurt each other for this long after GO."));
		rows.add(toggle("Build and break", s().building, v -> s().building = v, "Off means nobody can place or break blocks while fighting."));
		rows.label("Staying alive");
		rows.add(toggle("Natural healing", s().naturalRegen, v -> s().naturalRegen = v, "Heal by having a full food bar."));
		rows.add(toggle("Hunger", s().hunger, v -> s().hunger = v, "Off keeps everyone's food bar full."));
		rows.add(toggle("Fall damage", s().fallDamage, v -> s().fallDamage = v, null));
		rows.add(toggle("Fire damage", s().fireDamage, v -> s().fireDamage = v, "Includes lava."));
		rows.label("On screen");
		rows.add(toggle("Scoreboard", s().scoreboard, v -> s().scoreboard = v, "Shows score, lives and kills at the side of everyone's screen."));
		rows.add(toggle("Show health", s().showHealth, v -> s().showHealth = v, "Everyone's health under their name."));
		rows.add(toggle("Locator bar", s().locatorBar, v -> s().locatorBar = v, "Shows where other players are above the hotbar."));
		rows.add(toggle("Lightning on death", s().lightning, v -> s().lightning = v, "Harmless lightning strikes where someone dies."));
		rows.add(toggle("Fireworks for winners", s().fireworks, v -> s().fireworks = v, "They can't hurt anyone."));
	}

	private void worldPage(Rows rows) {
		rows.label("Time and weather");
		rows.add(cycle("Time", List.of(Settings.Time.values()), s().time, t -> switch (t) {
			case KEEP -> "Don't change";
			case DAY -> "Always day";
			case NIGHT -> "Always night";
			case CYCLE -> "Day and night";
		}, t -> null, t -> s().time = t));
		rows.add(cycle("Weather", List.of(Settings.Weather.values()), s().weather, w -> w == Settings.Weather.KEEP ? "Don't change" : nice(w), w -> null, w -> s().weather = w));
		rows.label("Mobs");
		rows.wide(slider(0, Settings.NO_MOB_LIMIT, 1, s().maxMobs, v -> "Most mobs at once: " + (v == Settings.NO_MOB_LIMIT ? "No limit" : v == 0 ? "None" : v), v -> s().maxMobs = v,
			"Extra mobs disappear during the round. Pets and named mobs are always left alone, and Reset brings the rest back.", FULL));
		rows.add(toggle("Hostile mobs", s().hostileMobs, v -> {
			s().hostileMobs = v;
			refresh();
		}, "Zombies, creepers and friends."));
		rows.add(toggle("Peaceful mobs", s().passiveMobs, v -> s().passiveMobs = v, "Cows, villagers, fish and so on."));
		rows.add(cycle("Difficulty", List.of(Settings.Difficulty.values()), s().difficulty, MatchpointScreen::nice, d -> null, d -> {
			s().difficulty = d;
			refresh();
		}));
		rows.add(toggle("Mobs break blocks", s().mobGriefing, v -> s().mobGriefing = v, "Creeper holes, endermen moving blocks and so on."));
		if (s().hostileMobs && s().maxMobs > 0 && s().difficulty != Settings.Difficulty.PEACEFUL) {
			rows.add(slider(0, 10, 1, s().waveMinutes, v -> "Monster waves: " + (v == 0 ? "Off" : "every " + v + " min"), v -> s().waveMinutes = v, "Groups of monsters attack, and every wave is bigger. Also fun on your own. Counts towards the mob limit."));
		}
		rows.label("Blocks");
		rows.add(toggle("Fire spreads", s().fireSpread, v -> s().fireSpread = v, null));
		rows.add(toggle("TNT explodes", s().tntExplodes, v -> s().tntExplodes = v, null));
		rows.label("Putting things back");
		if (s().gathering()) {
			rows.add(toggle("Undo building", s().cleanBeforeFight, v -> s().cleanBeforeFight = v, "Removes anything placed, broken or dropped while gathering before the fight starts."));
		}
		rows.add(toggle("Reset between rounds", s().autoReset, v -> s().autoReset = v, "Puts the world back by itself when you press Go again."));
		rows.add(toggle("Give old items back", s().returnItems, v -> s().returnItems = v, "Reset hands everyone the inventory and XP they had before the first round."));
	}

	private void playersPage(Rows rows) {
		playersShown = MatchpointClient.state.players.toString() + MatchpointClient.state.records;
		boolean noTeams = s().goal == Settings.Goal.INFECTION;
		int teams = noTeams ? 0 : s().teams;
		rows.label("Who's playing");
		List<Integer> choices = new ArrayList<>(List.of(PLAYING));
		for (int i = 0; i < teams; i++) choices.add(i);
		choices.add(WATCHING);
		boolean loadouts = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && !Loadouts.all().isEmpty();
		for (State.PlayerInfo player : MatchpointClient.state.players) {
			int pick = s().teamPicks.getOrDefault(player.id(), PLAYING);
			int now = s().spectators.contains(player.id()) ? WATCHING : pick < teams ? pick : PLAYING;
			rows.add(cycle(player.name(), choices, now, i -> i == WATCHING ? "Watching" : i == PLAYING ? teams > 0 ? "Any team" : "Playing" : Game.TEAM_NAMES.get(i), i -> null, i -> {
				if (i == WATCHING) s().spectators.add(player.id());
				else s().spectators.remove(player.id());
				if (i >= 0) s().teamPicks.put(player.id(), i);
				else if (i == PLAYING) s().teamPicks.remove(player.id());
			}));
			if (!loadouts) continue;
			List<String> ids = new ArrayList<>(List.of(""));
			Loadouts.all().forEach(l -> ids.add(l.id));
			String own = s().loadoutPicks.getOrDefault(player.id(), "");
			rows.add(cycle("Loadout", ids, ids.contains(own) ? own : "", this::loadoutName, id -> id.isEmpty() ? "Gets the loadout chosen on the Play tab." : "Only " + player.name() + " gets this one.", id -> {
				if (id.isEmpty()) s().loadoutPicks.remove(player.id());
				else s().loadoutPicks.put(player.id(), id);
			}));
		}
		if (MatchpointClient.state.players.size() < 2) rows.note("Open your world to LAN so friends can join. They don't need this mod.");
		rows.label("Teams");
		if (noTeams) {
			rows.note("Infection makes its own teams: survivors and infected.");
		} else {
			rows.add(cycle("Teams", List.of(0, 2, 3, 4), s().teams, n -> n == 0 ? "Off" : n + " teams", n -> "Teams are made at random, as even as possible. Choose someone's team above.", n -> {
				s().teams = n;
				refresh();
			}));
			if (s().teams > 0) {
				rows.add(toggle("Friendly fire", s().friendlyFire, v -> s().friendlyFire = v, "Whether teammates can hurt each other."));
				if (s().matchMode != Settings.MatchMode.SINGLE) {
					rows.add(toggle("New teams each round", s().newTeams, v -> s().newTeams = v, "On: teams are mixed every round and everyone scores for themselves. Off: teams stay together and score together."));
				}
			}
		}
		rows.label("Everyone");
		rows.add(slider(1, 40, 1, s().hearts, v -> "Hearts: " + v, v -> s().hearts = v, "Everyone's maximum health. Normal is 10."));
		boolean handicaps = showHandicaps || !s().handicaps.isEmpty();
		rows.add(toggle("Handicaps", handicaps, v -> {
			showHandicaps = v;
			if (!v) s().handicaps.clear();
			refresh();
		}, "Give weaker players more hearts, or strong ones fewer. Turning this off clears them."));
		if (handicaps) {
			for (State.PlayerInfo player : MatchpointClient.state.players) {
				rows.add(slider(-5, 10, 1, s().handicaps.getOrDefault(player.id(), 0), v -> player.name() + ": " + (v > 0 ? "+" : "") + v + (Math.abs(v) == 1 ? " heart" : " hearts"), v -> {
					if (v == 0) s().handicaps.remove(player.id());
					else s().handicaps.put(player.id(), v);
				}, null));
			}
		}
		rows.label("Reward for a kill");
		rows.add(slider(0, 20, 1, s().healOnKill, v -> "Heal: " + (v == 0 ? "Off" : v + (v == 1 ? " heart" : " hearts")), v -> s().healOnKill = v, "Winning one fight won't leave you helpless in the next."));
		rows.add(cycle("Item", List.of(Settings.KillItem.values()), s().killItem, k -> k.label, k -> null, k -> s().killItem = k));
		rows.add(toggle("Bounties", s().bounty, v -> s().bounty = v, "Kill someone who is on a streak of 3 or more to get 2 golden apples."));
		rows.add(toggle("Drop heads", s().trophies, v -> s().trophies = v, "Killed players drop their head, as a trophy."));
		rows.label("Records in this world");
		List<String> records = MatchpointClient.state.records;
		if (records.isEmpty()) {
			rows.note("Wins and kills are kept here once you've finished a round. Friends can see them with /records.");
			return;
		}
		records.forEach(rows::note);
		rows.add(Button.builder(Component.literal("Clear records"), b -> {
			// Asking twice is enough for something this small.
			if (b.getMessage().getString().equals("Click again to clear")) MatchpointClient.send("clearRecords", "");
			else b.setMessage(Component.literal("Click again to clear"));
		}).width(COLUMN).build());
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
			bottom.addChild(slider(0, 10, 1, s().maxSameItem, v -> "Same item: " + (v == 0 ? "No limit" : "max " + v), v -> s().maxSameItem = v, "How many slots the same item can fill while gathering. Stops 10 totems.", half));
			layout.addChild(bottom);
			updateGrid();
		}
	}

	/** Every item the creative menu can find, so potions and enchanted books come in all their kinds. */
	private List<ItemStack> creativeItems() {
		CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), false, minecraft.level.registryAccess());
		return List.copyOf(CreativeModeTabs.searchTab().getSearchTabDisplayItems());
	}

	private class LoadoutsTab extends WideTab {
		LoadoutsTab() {
			List<Loadout> all = Loadouts.all();
			Loadout loadout = Loadouts.find(editing);
			if (loadout == null && !all.isEmpty()) loadout = all.getFirst();
			Loadout current = loadout;
			editing = current == null ? "" : current.id;
			LoadoutView view = new LoadoutView(current);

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
				Loadouts.save();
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
				editing = Loadouts.create().id;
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
				Loadouts.delete(loadout);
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

		/** A quiet explanation, on as many lines as it needs. */
		void note(String text) {
			wide(new MultiLineTextWidget(Component.literal(text).withStyle(ChatFormatting.GRAY), font).setMaxWidth(FULL));
		}

		void label(String text) {
			rows.addChild(new StringWidget(FULL, 11, Component.literal(text).withStyle(ChatFormatting.YELLOW), font), 2);
		}
	}

	private AbstractWidget toggle(String label, boolean value, Consumer<Boolean> onChange, String help) {
		return toggle(label, value, onChange, help, COLUMN);
	}

	private AbstractWidget toggle(String label, boolean value, Consumer<Boolean> onChange, String help, int width) {
		return CycleButton.onOffBuilder(value).withTooltip(v -> tooltip(help)).create(0, 0, width, 20, Component.literal(label), (b, v) -> {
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

	/** Opens a list with an explanation for every choice. */
	private <T> AbstractWidget pick(String label, List<T> values, T value, Function<T, String> name, Function<T, String> help, Consumer<T> onChange, int width) {
		return Button.builder(Component.literal(label + ": " + name.apply(value) + "..."), b -> {
			minecraft.gui.setScreen(new ChoiceScreen<>(this, label, values, value, name, help, v -> {
				onChange.accept(v);
				refresh();
			}));
		}).width(width).tooltip(tooltip(help.apply(value))).build();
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
		if (!action.equals("start")) {
			MatchpointClient.send(action, "");
			return;
		}
		Settings sent = Settings.fromJson(s().toJson());
		if (sent.usesItems() && sent.gatherMode == Settings.GatherMode.LOADOUT) sent.loadouts = Loadouts.all();
		MatchpointClient.send(action, sent.toJson());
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
		boolean noLoadout = s().usesItems() && s().gatherMode == Settings.GatherMode.LOADOUT && Loadouts.all().isEmpty();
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
		return playing + (playing == 1 ? " player" : " players") + "  -  " + rules(s());
	}

	/** The choices that matter most, in one line. */
	private static String rules(Settings s) {
		String gather = !s.usesItems() ? "no gathering" : switch (s.gatherMode) {
			case TIMER -> Settings.duration(s.gatherSeconds) + " to gather";
			case ITEM_LIMIT -> s.itemSlots + " items each";
			case LOADOUT -> "loadouts";
			case KIT -> "your kit";
			case RANDOM -> "random loot";
		};
		String win = switch (s.goal) {
			case LAST_STANDING -> s.lives == 1 ? "last one standing" : s.lives + " lives";
			case MOST_KILLS -> "most kills";
			case HILL -> "king of the hill";
			case JUGGERNAUT -> "juggernaut";
			case ARMS_RACE -> "arms race";
			case INFECTION -> "infection";
		};
		String match = switch (s.matchMode) {
			case SINGLE -> "";
			case ROUNDS -> "  -  " + s.matchTarget + " rounds";
			case FIRST_TO -> "  -  first to " + s.matchTarget;
		};
		return gather + "  -  " + s.map.label + "  -  " + win + match;
	}

	@Override
	public void tick() {
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		String players = MatchpointClient.state.players.toString() + MatchpointClient.state.records;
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
