package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Options;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Pictures;
import dev.matchpoint.Settings;
import dev.matchpoint.ArenaMap;
import dev.matchpoint.BedPlan;
import dev.matchpoint.Twist;
import dev.matchpoint.client.Neat;
import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Saving;
import dev.matchpoint.client.Seen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Clicks through the panel the way a host would. */
public class PanelTest implements FabricClientGameTest {
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("panel")) return;
		oldSettings();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			groups();
			server.runOnServer(s -> {
				for (int i = 1; i <= 2; i++) join(s, "Friend" + i);
			});
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(MatchpointScreen.class);
			context.waitTicks(25);
			Saving.checkAll();
			server.runOnServer(s -> check(Peek.modeProblems().isEmpty(), "Every way to play is right: " + Peek.modeProblems()));
			server.runOnServer(s -> check(Peek.hintProblems().isEmpty(), "What shows under the mouse is only a few words: " + Peek.hintProblems()));
			games(context);
			presets(context, server);
			tabs(context);
			lists(context);
			bans(context);
			loadouts(context, server);
			finding(context);
		}
	}

	/** One word and Enter. */
	private static void finding(ClientGameTestContext context) {
		context.setScreen(() -> new MatchpointScreen(null));
		context.waitTicks(3);
		click(context, "Find");
		context.waitTicks(3);
		looking(context, "volcano");
		context.takeScreenshot("find");
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
		context.waitTicks(2);
		check(context.computeOnClient(c -> Saving.settings().map) == ArenaMap.VOLCANO, "Typing a map and pressing Enter picks it");
		looking(context, "vampire");
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
		context.waitTicks(2);
		check(context.computeOnClient(c -> Saving.settings().twists).contains(Twist.VAMPIRE), "The same for a twist");
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
		context.waitTicks(2);
		check(!context.computeOnClient(c -> Saving.settings().twists).contains(Twist.VAMPIRE), "And once more turns it off again");
		looking(context, "cps");
		context.takeScreenshot("find-cps");
		check(shows(context, "PvP style"), "Words that people use find what's called something else");
		looking(context, "");
		check(shows(context, "Vampires") && shows(context, "Volcano Island"), "What was picked last is still there");
		looking(context, "bed wars");
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
		context.waitForScreen(MatchpointScreen.class);
		check(context.computeOnClient(c -> Saving.settings().goal) == Settings.Goal.BEDWARS, "And a game opens its page");
		click(context, "Find");
		context.waitTicks(3);
		looking(context, "hotkey");
		check(shows(context, "Keys"), "Everything in it has a proper name");
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(2);
		// The key for the menu itself was changed further up.
		check(shows(context, "Mark a spot for my team: B"), "And opens where it is");
		context.runOnClient(c -> Saving.use(new Settings()));
		context.setScreen(() -> null);
	}

	private static void looking(ClientGameTestContext context, String text) {
		context.runOnClient(c -> ((EditBox) find(c.gui.screen(), "Find")).setValue(text));
		context.waitTicks(2);
	}

	/** Settings from before 1.2, with things banned that the player never chose. */
	private static void oldSettings() {
		// What 3.5 left behind: a name and the settings, and nothing else.
		try {
			java.nio.file.Files.createDirectories(CONFIG.resolve("matchpoint"));
			java.nio.file.Files.writeString(CONFIG.resolve("matchpoint/setups.json"), "[{\"name\":\"From 3.5\",\"settings\":{\"version\":6,\"lives\":3,\"hearts\":15}}]");
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		Settings s = Settings.fromJson("{\"winsNeeded\":3,\"keepInventory\":true,\"starterFood\":false,\"glowingArrows\":false,\"items\":[\"minecraft:potion\",\"minecraft:splash_potion\",\"minecraft:lingering_potion\",\"minecraft:tipped_arrow\"]}");
		check(!s.items.contains("minecraft:tipped_arrow") && s.items.contains("minecraft:potion"), "Tipped arrows that came along with potions are allowed again");
		check(s.matchMode == Settings.MatchMode.FIRST_TO && s.matchTarget == 3 && s.afterDying == Settings.AfterDying.KEEP && s.starterGear == Settings.StarterGear.NONE, "Old settings carry over");
		s.items.add("minecraft:tipped_arrow");
		check(Settings.fromJson(s.toJson()).items.contains("minecraft:tipped_arrow"), "Banning tipped arrows yourself sticks");
		Settings last = Settings.fromJson("{\"version\":2,\"twist\":\"GIANT\",\"healOnKill\":3,\"killItem\":\"ARROWS\",\"handicaps\":{\"x\":2},\"maxMobs\":201,\"items\":[]}");
		check(last.twists.equals(Set.of(Twist.GIANT)) && last.healing == Settings.Healing.SOME && last.healOnKill == 3 && last.killItem == Settings.KillItem.PICKED && last.killItems.toString().contains("arrow") && last.useHandicaps && last.maxMobs == Settings.NO_MOB_LIMIT && last.items.isEmpty(), "Settings from 1.3 carry over");
		check(Settings.fromJson("{\"version\":2,\"healOnKill\":0,\"killItem\":\"NONE\",\"twist\":\"RANDOM\"}").healing == Settings.Healing.NONE, "No healing stays no healing");
		check(Settings.fromJson("not json").goal == Settings.Goal.LAST_STANDING && Settings.fromJson("[]").lives == 1 && Settings.fromJson("{\"goal\":\"NOPE\",\"loadouts\":null}").loadouts.isEmpty(), "Broken settings fall back to defaults");
	}

	private static void groups() {
		Map<Item, String> seen = new HashMap<>();
		List<String> overlaps = new java.util.ArrayList<>();
		for (ItemGroups.Group group : ItemGroups.ALL) {
			List<Item> items = ItemGroups.items(group);
			if (items.isEmpty()) throw new AssertionError(group.name() + " is empty");
			if (group.name().contains("netherite")) continue;
			for (Item item : items) {
				String other = seen.put(item, group.name());
				if (other != null) overlaps.add(item + " is in both " + other + " and " + group.name());
			}
		}
		check(overlaps.isEmpty(), "No item is in two groups " + overlaps);
		check(seen.get(Items.TIPPED_ARROW).equals("Tipped and glowing arrows") && seen.get(Items.GOLDEN_APPLE).equals("Food") && seen.get(Items.MACE).equals("Maces and spears"), "Items are where you'd expect");
		ItemGroups.Group netherite = group("Everything netherite"), swords = group("Swords and axes");
		Set<String> marked = new TreeSet<>();
		ItemGroups.items(netherite).forEach(i -> marked.add(ItemGroups.id(i)));
		ItemGroups.items(swords).forEach(i -> marked.add(ItemGroups.id(i)));
		ItemGroups.unmark(swords, marked);
		check(marked.contains("minecraft:netherite_sword") && !marked.contains("minecraft:diamond_sword"), "Unbanning swords leaves banned netherite alone");
	}

	private static ItemGroups.Group group(String name) {
		return ItemGroups.ALL.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
	}

	/** Pick a game, change it, go back and forth. */
	private static void games(ClientGameTestContext context) {
		Settings mine = new Settings();
		mine.lives = 4;
		use(context, mine);
		nav(context, "Home");
		context.takeScreenshot("home");
		check(shows(context, "Chosen: Last one standing") && shows(context, "Juggernaut"), "The first page has every kind of game to pick from");
		check(!shows(context, "Quick fight") && !shows(context, "Hero brawl"), "And no presets that nobody made");
		click(context, "Take and hold");
		context.waitTicks(3);
		click(context, "Bed Wars");
		context.waitTicks(3);
		context.takeScreenshot("game-bedwars");
		check(Saving.settings().goal == Settings.Goal.BEDWARS && shows(context, "Line-up: Fits who's here"), "One click picks a game and shows what matters most about it");
		check(Saving.settings().lives == 4, "Everything else stays the way it was");
		click(context, "Line-up: Fits who's here");
		context.waitTicks(2);
		check(Saving.settings().bedLineup == Settings.BedLineup.S2, "A click goes to the next choice");
		nav(context, "Home");
		click(context, "Party games");
		context.waitTicks(3);
		context.takeScreenshot("home-party");
		click(context, "Spleef");
		context.waitTicks(3);
		check(Saving.settings().goal == Settings.Goal.SPLEEF && shows(context, "Floors: 3"), "Another game has its own settings");
		click(context, "Start over");
		click(context, "Sure?");
		context.waitTicks(3);
		check(Saving.settings().goal == Settings.Goal.LAST_STANDING && Saving.settings().lives == 1, "Start over puts the whole game back to how it starts");
		use(context, new Settings());
	}

	/** Goes to a page in the strip on the left. */
	private static void nav(ClientGameTestContext context, String page) {
		page(context, page);
	}

	/** Clicks a spot inside something, counted from its corner. */
	private static void inside(ClientGameTestContext context, String label, int dx, int dy) {
		double[] at = context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen(), label);
			check(widget != null, "There is a list called " + label);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + dx) * scale, (widget.getY() + dy) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void presets(ClientGameTestContext context, TestServerContext server) {
		use(context, new Settings());
		nav(context, "Items");
		drag(context, "Time: 3 min", 1);
		check(shows(context, "Time: 60 min") && Saving.settings().gatherSeconds == 3600, "Sliders reach far");
		type(context, "Time: 60 min", "137");
		check(shows(context, "Time: 2:17"), "Right-click types an exact number");
		// Presets are only ever the ones people make.
		nav(context, "Home");
		check(shows(context, "From 3.5"), "What was saved before 4.0 is still there");
		click(context, "Save this game...");
		context.waitTicks(3);
		context.takeScreenshot("preset-new");
		context.runOnClient(c -> ((EditBox) find(c.gui.screen(), "Name")).setValue("Friday night"));
		click(context, "Picture: cake");
		click(context, "Save");
		context.waitTicks(25);
		context.takeScreenshot("home-preset");
		check(shows(context, "Friday night") && shows(context, "Chosen: Friday night"), "A new preset is there right away, and chosen");
		check(server.computeOnServer(s -> Peek.presets()).equals(List.of("From 3.5", "Friday night")), "And kept: " + server.computeOnServer(s -> Peek.presets()));
		Saving.checkPreset(server.computeOnServer(s -> Peek.preset("Friday night")));
		use(context, new Settings());
		click(context, "Friday night");
		context.waitTicks(25);
		nav(context, "Items");
		check(shows(context, "Time: 2:17"), "One click brings all of it back");
		type(context, "Time: 2:17", "90");
		context.waitTicks(45);
		nav(context, "This game");
		context.takeScreenshot("preset-changed");
		check(shows(context, "Save changes") && shows(context, "Undo changes"), "A changed preset says so");
		click(context, "Undo changes");
		context.waitTicks(45);
		check(Saving.settings().gatherSeconds == 137 && !shows(context, "Undo changes"), "And goes back to how it was saved");

		nav(context, "Home");
		rightClick(context, "Friday night");
		context.waitTicks(3);
		context.takeScreenshot("preset");
		context.runOnClient(c -> ((EditBox) find(c.gui.screen(), "Name")).setValue("Saturday"));
		click(context, "Back");
		context.waitTicks(25);
		check(shows(context, "Saturday") && !shows(context, "Friday night"), "It can have another name: " + labels(context));
		Settings again = new Settings();
		again.gatherSeconds = 137;
		use(context, again);
		click(context, "Save this game...");
		context.waitTicks(3);
		context.runOnClient(c -> ((EditBox) find(c.gui.screen(), "Name")).setValue("saturday"));
		click(context, "Save");
		context.waitTicks(25);
		check(shows(context, "saturday 2") && Saving.settings().gatherSeconds == 137, "No two have the same name");
		rightClick(context, "saturday 2");
		context.waitTicks(3);
		click(context, "Delete");
		click(context, "Sure?");
		context.waitTicks(25);
		check(!shows(context, "saturday 2") && shows(context, "Undo delete: saturday 2"), "One can be thrown away");
		click(context, "Undo delete: saturday 2");
		context.waitTicks(25);
		check(shows(context, "saturday 2"), "And brought back");
		server.runOnServer(s -> Peek.noPresets());
		context.waitTicks(25);
		use(context, new Settings());

		nav(context, "Display");
		// The score and the timer go where you drag them.
		click(context, "Score and timer: Normal...");
		context.waitTicks(5);
		context.takeScreenshot("move-display");
		check(Seen.spot(true).equals("-1.0 -1.0"), "Nothing has moved yet");
		pull(context, true, -4000, -4000);
		check(Seen.spot(true).equals("0.0 0.0"), "The score goes into the corner: " + Seen.spot(true));
		pull(context, false, 4000, 4000);
		check(Seen.spot(false).equals("1.0 1.0"), "The timer goes into the other one: " + Seen.spot(false));
		context.takeScreenshot("moved-display");
		click(context, "Done");
		context.waitTicks(3);
		check(shows(context, "Score and timer: Moved..."), "The page knows it");
		click(context, "Score and timer: Moved...");
		context.waitTicks(3);
		click(context, "Reset");
		click(context, "Done");
		context.waitTicks(3);
		check(shows(context, "Score and timer: Normal...") && Seen.spot(false).equals("-1.0 -1.0"), "And everything goes back");
		click(context, "Open this menu: K");
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitTicks(3);
		check(shows(context, "Open this menu: J") && Saving.key().equals("key.keyboard.j"), "The shortcut can be changed in the menu");
		check(shows(context, "Mark a spot for my team: B") && shows(context, "I'm ready: no key"), "And so can the others");
		context.takeScreenshot("key-changed");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.gui.screen() == null), "The same key closes the menu");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(5);
		use(context, new Settings());
	}

	/** Starts over with other settings. */
	private static void use(ClientGameTestContext context, Settings settings) {
		context.runOnClient(c -> {
			Saving.use(settings);
			c.gui.setScreen(new MatchpointScreen(null));
		});
		context.waitTicks(3);
	}

	private static double[] place(ClientGameTestContext context, String label, double along) {
		return context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen(), label);
			check(widget != null, "There is a slider called " + label);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + 4 + (widget.getWidth() - 8) * along) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
	}

	/** Clicks a slider at some point between 0 and 1. */
	private static void drag(ClientGameTestContext context, String label, double along) {
		double[] at = place(context, label, along);
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	/** Drags the score or the timer somewhere else. */
	private static void pull(ClientGameTestContext context, boolean score, int x, int y) {
		double[] at = context.computeOnClient(c -> Seen.middle(score));
		int wide = context.computeOnClient(c -> c.getWindow().getWidth()), high = context.computeOnClient(c -> c.getWindow().getHeight());
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		for (int i = 1; i <= 4; i++) {
			context.getInput().setCursorPos(Math.clamp(at[0] + x * i / 4.0, 1, wide - 2), Math.clamp(at[1] + y * i / 4.0, 1, high - 2));
			context.waitTick();
		}
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void type(ClientGameTestContext context, String label, String number) {
		double[] at = place(context, label, 0.5);
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(3);
		context.takeScreenshot("type-number");
		context.runOnClient(c -> c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue(number));
		click(context, "OK");
		context.waitTicks(3);
	}

	private static void rightClick(ClientGameTestContext context, String label) {
		double[] at = place(context, label, 0.5);
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(3);
	}

	private static void scroll(ClientGameTestContext context, double amount) {
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(amount);
		context.waitTicks(3);
	}

	private static boolean shows(ClientGameTestContext context, String label) {
		return context.computeOnClient(c -> find(c.gui.screen(), label) != null);
	}

	private static void tab(ClientGameTestContext context, String label, String name) {
		page(context, label);
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(3);
		context.takeScreenshot("tab-" + name);
	}

	/** Every tab from top to bottom. */
	private static void pages(ClientGameTestContext context, String name) {
		for (String page : List.of("Home", "This game", "Stats", "Goal", "Items", "Extras", "Players", "Rules", "World", "Display", "Owner")) {
			tab(context, page, name + "-" + page.toLowerCase());
			for (int i = 2; i <= 3; i++) {
				scroll(context, -11);
				context.getInput().setCursorPos(5, 200);
				context.waitTicks(1);
				context.takeScreenshot("tab-" + name + "-" + page.toLowerCase() + "-" + i);
			}
		}
	}

	private static void tabs(ClientGameTestContext context) {
		// Ten settings on a page, and the rest behind one button.
		for (Options.Page page : Options.PAGES) {
			open(context, page.title(), false);
			int few = context.computeOnClient(c -> Neat.settings(c.gui.screen()));
			// Everyone who's there has a line of their own on the Players page.
			int people = page.title().equals("Players") ? context.computeOnClient(c -> dev.matchpoint.client.Knows.people()) : 0;
			check(few <= Options.FIRST + 1 + people, page.title() + " starts with ten settings at most: " + few);
			if (!shows(context, "More")) continue;
			click(context, "More");
			context.waitTicks(3);
			int all = context.computeOnClient(c -> Neat.settings(c.gui.screen()));
			check(all > few && !shows(context, "More"), "More shows the rest of " + page.title() + ": " + few + " became " + all);
		}
		pages(context, "normal");
		// Everything on at once, to see that it all fits and nothing overlaps.
		Settings all = Peek.allDifferent();
		all.loadouts.clear();
		all.killItem = Settings.KillItem.PICKED;
		all.healing = Settings.Healing.SOME;
		all.menuKind = Settings.MenuKind.SHARED;
		use(context, all);
		pages(context, "full");
		use(context, new Settings());
		tab(context, "Players", "players-again");
		check(!shows(context, "Handicaps: ON") && !shows(context, "Streak needed: 3"), "Details stay hidden until they matter");
		click(context, "Handicaps: OFF");
		context.waitTicks(3);
		check(shows(context, "Friend1: None"), "Handicaps show a slider for each player");
		drag(context, "Friend1: None", 0);
		check(shows(context, "Friend1: -50 hearts"), "Handicaps go far down");
		drag(context, "Friend1: -50 hearts", 1);
		check(shows(context, "Friend1: +100 hearts"), "And far up");
	}

	/** Settings with many choices open a list instead of making you click through them all. */
	/** The page with a picture of every map. */
	private static void maps(ClientGameTestContext context) {
		click(context, "Map: My world...");
		context.waitTicks(3);
		check(open(context, "MapScreen"), "Maps have a page of their own");
		context.getInput().setCursorPos(200, 150);
		context.waitTicks(10);
		context.takeScreenshot("maps");
		String volcano = dev.matchpoint.ArenaMap.VOLCANO.label;
		String most = "1 left out. Add all";
		click(context, volcano, InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(3);
		check(Saving.settings().mapsOut.equals(Set.of(dev.matchpoint.ArenaMap.VOLCANO)) && Saving.settings().mapsIn().size() == dev.matchpoint.ArenaMap.BUILT.size() - 1 && shows(context, most), "A right-click keeps a map out of votes and surprises");
		context.waitTicks(10);
		context.takeScreenshot("maps-out");
		click(context, most);
		context.waitTicks(3);
		check(Saving.settings().mapsOut.isEmpty() && open(context, "MapScreen"), "And they can all come back at once");
		click(context, volcano);
		context.waitTicks(3);
		check(Saving.settings().map == dev.matchpoint.ArenaMap.VOLCANO && shows(context, "Map: " + volcano + "..."), "A click picks the map");
		context.waitFor(c -> Seen.pictures() == Pictures.names().size(), 2400);
		check(ArenaMap.BUILT.stream().allMatch(m -> Pictures.names().contains(m.name().toLowerCase(Locale.ROOT))) && BedPlan.BUILT.stream().allMatch(t -> Pictures.names().contains("bed_" + t.name().toLowerCase(Locale.ROOT))), "Every map has a picture, and they're all painted by now");
		check(context.computeOnClient(c -> Seen.picture("volcano") && Seen.picture("bed_cove")), "And the game shows them like any other picture");
	}

	private static void lists(ClientGameTestContext context) {
		use(context, new Settings());
		tab(context, "Goal", "goal-again");
		click(context, "Goal: Last one standing...");
		context.waitTicks(3);
		context.takeScreenshot("list-goals");
		click(context, "Most kills");
		context.waitTicks(3);
		check(shows(context, "Goal: Most kills...") && shows(context, "First to: Off"), "Picking from a list works and shows what belongs to it");
		maps(context);

		tab(context, "Extras", "extras-again");
		click(context, "Twists: None...");
		context.waitTicks(3);
		click(context, "Moon jumps");
		context.waitTicks(1);
		click(context, "Super speed");
		context.waitTicks(3);
		context.takeScreenshot("list-twists");
		check(Saving.settings().twists.equals(Set.of(Twist.MOON, Twist.SPEED)), "Several twists can be on at once " + Saving.settings().twists);
		click(context, "Done");
		context.waitTicks(3);
		check(shows(context, "Twists: Moon jumps, Super speed...") && shows(context, "Moon jumps: 60%"), "Chosen twists get their own sliders");
		context.takeScreenshot("extras-twists");

		click(context, "Item: Nothing");
		context.waitTicks(3);
		click(context, "Reward: Golden Apple...");
		context.waitTicks(3);
		search(context, "ender pearl");
		context.takeScreenshot("reward-items");
		inside(context, "Items", 9, 9);
		inside(context, "Items", 9, 9);
		context.waitTicks(2);
		context.takeScreenshot("reward-items-added");
		click(context, "Done");
		context.waitTicks(3);
		check(Saving.settings().killItems.size() == 2 && Saving.settings().killItems.toString().contains("ender_pearl") && shows(context, "Reward: 2 items..."), "A reward can be any items: " + Saving.settings().killItems);
		click(context, "Healing: Off");
		click(context, "Healing: Some hearts");
		context.waitTicks(3);
		check(Saving.settings().healing == Settings.Healing.FULL, "Healing to full is a choice");
		tab(context, "Owner", "owner");
		click(context, "Friends' menu: OFF");
		context.waitTicks(3);
		context.takeScreenshot("owner-on");
		check(shows(context, "Settings: Shared") && shows(context, "New friends can: Start games and change settings") && shows(context, "Everyone at once..."), "The Owner page shows who may do what, and everyone in the world");
		use(context, new Settings());
	}

	private static void bans(ClientGameTestContext context) {
		tab(context, "Items", "items");
		click(context, "Banned items: " + ItemGroups.OPERATOR_ITEMS.size() + " items...");
		context.waitTicks(3);
		// First row of the group list.
		inside(context, "Groups", 30, 10);
		check(shows(context, ItemGroups.OPERATOR_ITEMS.size() + 2 + " marked"), "One click bans totems and enchanted golden apples, and nothing else");
		context.takeScreenshot("tab-items-banned");
		click(context, "Clear");
		check(shows(context, ItemGroups.OPERATOR_ITEMS.size() + 2 + " marked"), "Clear asks once more before the list is gone");
		click(context, "Sure?");
		context.waitTicks(2);
		check(shows(context, ItemGroups.OPERATOR_ITEMS.size() + " marked"), "And then starts over");
		context.runOnClient(c -> c.gui.screen().onClose());
		context.waitTicks(3);
	}

	private static void loadouts(ClientGameTestContext context, TestServerContext server) {
		click(context, "Loadouts: None yet...");
		context.waitTicks(3);
		context.takeScreenshot("loadouts-empty");
		click(context, "New");
		context.waitTicks(3);
		search(context, "diamond helmet");
		context.takeScreenshot("loadout-search");
		// First item in the grid.
		inside(context, "Items", 9, 9);
		search(context, "potion of healing");
		inside(context, "Items", 9, 9);
		context.waitTicks(3);
		context.takeScreenshot("loadout-filled");
		click(context, "Use it in the next round");
		context.waitTicks(3);
		context.takeScreenshot("loadout-in-use");
		check(readLoadouts().contains("diamond_helmet") && readLoadouts().contains("healing"), "Loadouts are saved to disk right away");
		context.runOnClient(c -> c.gui.screen().onClose());
		context.waitTicks(3);
		click(context, "Go!");
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			check(friend(s, "Friend2").getInventory().getItem(39).is(Items.DIAMOND_HELMET), "Everyone fights with the loadout made in the panel");
			Matchpoint.game().onAction(host(s), "reset", "");
		});
		waitFor(server, Phase.IDLE, 1200);
		context.setScreen(() -> new MatchpointScreen(null));
		context.waitTicks(3);
		tab(context, "Items", "items-loadouts");
		click(context, "Loadouts: 1 made...");
		context.waitTicks(3);
		click(context, "Delete");
		context.waitTicks(3);
		check(!readLoadouts().contains("diamond_helmet"), "Throwing one away really does");
		click(context, "Undo");
		context.waitTicks(3);
		check(readLoadouts().contains("diamond_helmet"), "And undo brings it back");
		click(context, "Duplicate");
		context.waitTicks(3);
		check(Saving.kits().size() == 2, "A copy is one click");
		click(context, "Delete");
		context.waitTicks(3);
		click(context, "Delete");
		context.waitTicks(3);
		click(context, "Random items");
		context.waitTicks(3);
		context.takeScreenshot("loadout-surprise");
		check(Saving.kits().size() == 1 && Saving.kits().getFirst() > 5, "One made up on the spot has everything it takes: " + Saving.kits());
		for (int i = 0; i < 40; i++) context.runOnClient(c -> Saving.surprise());
		click(context, "Delete");
		context.waitTicks(3);
		context.setScreen(() -> null);
	}

	private static String readLoadouts() {
		try {
			return Files.readString(CONFIG.resolve("matchpoint").resolve("loadouts.json"));
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	private static void search(ClientGameTestContext context, String text) {
		context.runOnClient(c -> ((EditBox) find(c.gui.screen(), "Search")).setValue(text));
		context.waitTicks(2);
	}
}
