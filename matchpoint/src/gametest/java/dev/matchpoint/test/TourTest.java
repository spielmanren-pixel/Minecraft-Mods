package dev.matchpoint.test;

import static dev.matchpoint.test.ModesTest.reset;
import static dev.matchpoint.test.TestWorld.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Matchpoint;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.Tours;
import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Saving;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/** Everything someone sees the very first time, and never again after that. */
public class TourTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("tour")) return;
		Path folder = FabricLoader.getInstance().getConfigDir().resolve("matchpoint");
		try {
			for (String file : new String[] {"shown-around.txt", "shown-around.json", "setups.json"}) Files.deleteIfExists(folder.resolve(file));
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		Tours.off = false;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.waitTicks(80);
			context.takeScreenshot("tour-0-press");
			visitor(context, server);
			panel(context, server);
			chest(context, server);
		} finally {
			Tours.off = true;
		}
	}

	/** Someone who only comes to play. */
	private static void visitor(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> join(s, "Friend1"));
		Friend one = server.computeOnServer(s -> new Friend(s, "Friend1"));
		context.waitTicks(100);
		server.runOnServer(s -> {
			one.look();
			check(one.hasMenu() && one.title().startsWith("1/3"), "Someone new gets to pick how their wins look");
			check(!one.shows("That's me!"), "There's nothing to skip past before they tried one");
			one.click("Hearts");
			check(Peek.pref(friend(s, "Friend1"), "WIN").equals("Hearts") && one.shows("That's me!"), "One click tries one, and it's theirs");
			one.click("That's me!");
			check(one.title().startsWith("2/3"), "Then their kills");
			one.click("Snow");
			one.click("That's me!");
			check(one.title().startsWith("3/3") && one.shows("Sumo"), "Then what they'd like to play");
			one.click("Sumo");
			check(friend(s, "Friend1").containerMenu == friend(s, "Friend1").inventoryMenu && Peek.pref(friend(s, "Friend1"), "KILL").equals("Snow"), "And that's it");
			check(Peek.wanted(Settings.Goal.SUMO).equals("Friend1 wants this"), "Whoever sets up the games sees what they'd like to play");
			check(one.chat.stream().anyMatch(m -> m.contains("You're all set")), "They hear the few things worth knowing");
			check(!Peek.newcomer(friend(s, "Friend1")), "It never comes back");
			one.visit("me");
			one.click("What do you want to play");
			one.click("Bed Wars");
			check(Peek.wanted(Settings.Goal.SUMO).isEmpty() && Peek.wanted(Settings.Goal.BEDWARS).contains("Friend1"), "They can say something else any time");
			friend(s, "Friend1").closeContainer();
		});
	}

	/** The panel, one click after another. */
	private static void panel(ClientGameTestContext context, TestServerContext server) {
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("tour-1");
		check(shows(context, "Being shown around") && Saving.tour() == 0, "The first time, the panel shows how it works");
		click(context, "Game Night...");
		context.waitTicks(3);
		check(shows(context, "Being shown around") && shows(context, "Game Night..."), "Only what's lit up can be clicked");
		click(context, "Last one standing");
		context.waitTicks(10);
		context.takeScreenshot("tour-2");
		check(Saving.tour() == 1 && shows(context, "Lives: 1"), "One click picks a game");
		click(context, "Save as a preset...");
		context.waitTicks(3);
		check(Saving.tour() == 1 && shows(context, "Lives: 1"), "One thing at a time");
		click(context, "Lives: 1");
		context.waitTicks(10);
		context.takeScreenshot("tour-3");
		check(Saving.tour() == 2 && Saving.settings().lives > 1, "Changing anything goes on to the next one: step " + Saving.tour() + ", " + Saving.settings().lives + " lives");
		click(context, "Save as a preset...");
		context.waitTicks(5);
		context.takeScreenshot("tour-3-name");
		click(context, "Save");
		context.waitTicks(25);
		context.takeScreenshot("tour-4");
		check(Saving.tour() == 3 && server.computeOnServer(s -> Peek.presets()).equals(java.util.List.of("Last one standing")), "Their first preset is there: " + server.computeOnServer(s -> Peek.presets()));
		click(context, "Go!");
		waitFor(server, Phase.GATHER, 1200);
		check(Saving.tour() == -1, "And their first game starts");
		action(server, "stop", null);
		reset(server);
		context.getInput().pressKey(InputConstants.KEY_K);
		context.waitForScreen(MatchpointScreen.class);
		context.waitTicks(5);
		check(!shows(context, "Being shown around"), "Nobody is shown around twice");
		context.setScreen(() -> null);
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(host(s).createCommandSourceStack(), "mp tour"));
		context.waitTicks(10);
		check(shows(context, "Being shown around") && Saving.tour() == 0, "Unless they ask for it");
		Settings open = new Settings();
		open.friendsMenu = true;
		context.runOnClient(c -> Saving.use(open));
		context.setScreen(() -> null);
		context.waitTicks(30);
	}

	/** The same without the mod. */
	private static void chest(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> join(s, "Friend2"));
		Friend two = server.computeOnServer(s -> new Friend(s, "Friend2"));
		context.waitTicks(80);
		server.runOnServer(s -> {
			two.look();
			check(!two.hasMenu(), "Nothing pops up for someone who can set up games");
			s.getCommands().performPrefixedCommand(friend(s, "Friend2").createCommandSourceStack(), "mp");
			two.look();
			check(two.title().startsWith("1/4") && two.shows("Last one standing"), "Without the mod the menu shows how it works too");
			two.click("Last one standing");
			check(two.title().startsWith("2/4"), "Pick a game");
			two.click("Lives: 1");
			check(two.title().startsWith("3/4") && two.shows("Lives: 2"), "Change something");
			two.click("Save this as a preset");
			two.click("Save");
			check(two.title().startsWith("4/4") && Peek.presets().size() == 2, "Keep it");
			two.click("Go!");
		});
		server.waitFor(s -> Matchpoint.game().phase().running(), 200);
		check(true, "And play");
		action(server, "stop", null);
		reset(server);
		server.runOnServer(s -> {
			s.getCommands().performPrefixedCommand(friend(s, "Friend2").createCommandSourceStack(), "mp");
			two.look();
			check(two.title().equals("Matchpoint"), "From then on it's just the menu");
		});
	}
}
