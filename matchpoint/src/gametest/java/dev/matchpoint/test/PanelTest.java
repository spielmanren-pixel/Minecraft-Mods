package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.client.MatchpointScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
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
			setups(context);
			tabs(context);
			lists(context);
			bans(context);
			loadouts(context, server);
		}
	}

	/** Settings from before 1.2, with things banned that the player never chose. */
	private static void oldSettings() {
		Settings s = Settings.fromJson("{\"winsNeeded\":3,\"keepInventory\":true,\"starterFood\":false,\"glowingArrows\":false,\"items\":[\"minecraft:potion\",\"minecraft:splash_potion\",\"minecraft:lingering_potion\",\"minecraft:tipped_arrow\"]}");
		check(!s.items.contains("minecraft:tipped_arrow") && s.items.contains("minecraft:potion"), "Tipped arrows that came along with potions are allowed again");
		check(s.matchMode == Settings.MatchMode.FIRST_TO && s.matchTarget == 3 && s.afterDying == Settings.AfterDying.KEEP && s.starterGear == Settings.StarterGear.NONE, "Old settings carry over");
		s.items.add("minecraft:tipped_arrow");
		check(Settings.fromJson(s.toJson()).items.contains("minecraft:tipped_arrow"), "Banning tipped arrows yourself sticks");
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

	private static void setups(ClientGameTestContext context) {
		click(context, "Tournament");
		context.waitTicks(2);
		scroll(context, -20);
		context.takeScreenshot("tab-play-2");
		click(context, "Save as 1");
		context.waitTicks(2);
		scroll(context, 20);
		click(context, "Classic");
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(2);
		context.takeScreenshot("tab-play");
		check(shows(context, "Time: 3 min"), "A quick setup changes the settings");
		scroll(context, -20);
		click(context, "My setup 1");
		context.waitTicks(2);
		scroll(context, 20);
		check(shows(context, "Time: 1 min"), "A saved setup can be loaded again");
	}

	private static void scroll(ClientGameTestContext context, double amount) {
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(amount);
		context.waitTicks(3);
	}

	private static boolean shows(ClientGameTestContext context, String label) {
		return context.computeOnClient(c -> find(c.gui.screen(), label) != null);
	}

	private static void tab(ClientGameTestContext context, int index, String name) {
		context.getInput().setCursorPos(117 + 124 * index, 27);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().setCursorPos(5, 200);
		context.waitTicks(3);
		context.takeScreenshot("tab-" + name);
	}

	private static void tabs(ClientGameTestContext context) {
		tab(context, 1, "winning");
		context.getInput().setCursorPos(420, 300);
		context.getInput().scroll(-6);
		context.waitTicks(3);
		context.takeScreenshot("tab-winning-2");
		tab(context, 3, "players");
		click(context, "Teams: Off");
		context.waitTicks(3);
		context.takeScreenshot("tab-players-teams");
		tab(context, 4, "rules");
		tab(context, 5, "world");
	}

	/** Settings with many choices open a list instead of making you click through them all. */
	private static void lists(ClientGameTestContext context) {
		tab(context, 1, "winning-again");
		click(context, "Goal: Last one standing...");
		context.waitTicks(3);
		context.takeScreenshot("list-goals");
		// The fifth row: arms race.
		context.getInput().setCursorPos(300, 48 + 64 * 4 + 20);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.takeScreenshot("winning-arms-race");
		check(shows(context, "Goal: Arms race...") && shows(context, "Weapons: 8"), "Picking from a list works and shows what belongs to it");
		context.getInput().setCursorPos(117, 27);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.takeScreenshot("play-arms-race");
		check(!shows(context, "Items from: Timer"), "An arms race has no item settings");
		click(context, "Infection");
		context.waitTicks(3);
		tab(context, 3, "players-infection");
		click(context, "Handicaps: OFF");
		scroll(context, -20);
		context.takeScreenshot("players-more");
		check(shows(context, "Friend1: 0 hearts"), "Handicaps show a slider for each player");
		tab(context, 0, "play-infection");
		scroll(context, -20);
		click(context, "Copy setup as text");
		scroll(context, 20);
		click(context, "Classic");
		context.waitTicks(3);
		scroll(context, -20);
		click(context, "Paste setup");
		context.waitTicks(3);
		check(shows(context, "Map: Town..."), "A copied setup can be pasted");
		tab(context, 4, "rules-again");
		click(context, "Twist: None...");
		context.waitTicks(3);
		context.takeScreenshot("list-twists");
		context.runOnClient(c -> c.gui.screen().onClose());
		context.waitTicks(3);
		context.getInput().setCursorPos(117, 27);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		// Still scrolled down from pasting.
		scroll(context, 20);
		click(context, "Tournament");
		context.waitTicks(3);
		check(shows(context, "Map: Surprise me...") && !shows(context, "Map: Town..."), "A ready-made game replaces the one before");
	}

	private static void bans(ClientGameTestContext context) {
		tab(context, 2, "items");
		// First row of the group list.
		context.getInput().setCursorPos(140, 165);
		context.waitTicks(2);
		context.takeScreenshot("tab-items-hover");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		check(shows(context, ItemGroups.OPERATOR_ITEMS.size() + 2 + " marked"), "One click bans totems and enchanted golden apples, and nothing else");
		context.takeScreenshot("tab-items-banned");
		click(context, "Clear");
	}

	private static void loadouts(ClientGameTestContext context, TestServerContext server) {
		click(context, "Loadouts");
		context.waitTicks(3);
		context.takeScreenshot("loadouts-empty");
		click(context, "New");
		context.waitTicks(3);
		search(context, "diamond helmet");
		context.takeScreenshot("loadout-search");
		// First item in the grid.
		context.getInput().setCursorPos(492, 222);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		search(context, "potion of healing");
		context.getInput().setCursorPos(492, 222);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.takeScreenshot("loadout-filled");
		click(context, "Use loadouts in the next round");
		context.waitTicks(3);
		context.takeScreenshot("loadout-in-use");
		check(readLoadouts().contains("diamond_helmet") && readLoadouts().contains("healing"), "Loadouts are saved to disk right away");
		context.clickScreenButton("Go!");
		waitFor(server, Phase.FIGHT, 1200);
		server.runOnServer(s -> {
			check(friend(s, "Friend2").getInventory().getItem(39).is(Items.DIAMOND_HELMET), "Everyone fights with the loadout made in the panel");
			Matchpoint.game().onAction(host(s), "reset", "");
		});
		waitFor(server, Phase.IDLE, 1200);
		context.setScreen(() -> new MatchpointScreen(null));
		context.waitTicks(3);
		tab(context, 2, "items-loadouts");
		click(context, "Loadouts");
		context.waitTicks(3);
		click(context, "Delete");
		context.waitTicks(3);
		context.clickScreenButton("Delete");
		context.waitTicks(3);
		check(!readLoadouts().contains("diamond_helmet"), "Delete really deletes it");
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
		context.runOnClient(c -> ((net.minecraft.client.gui.components.EditBox) find(c.gui.screen(), "Search")).setValue(text));
		context.waitTicks(2);
	}
}
