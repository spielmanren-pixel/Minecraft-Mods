package dev.onebrain.client;

import dev.onebrain.Extra;
import dev.onebrain.Net;
import dev.onebrain.OneBrain;
import dev.onebrain.ReportCard;
import dev.onebrain.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;

import java.util.List;

/** Every tab of the menu fits, and its buttons do what they say. */
@SuppressWarnings("UnstableApiUsage")
public class MenuCheck implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("FRIEND_DISPLAY") != null) {
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.getInput().pressKey(OneBrainClient.key);
			context.waitForScreen(BrainScreen.class);
			context.waitTicks(10);
			context.takeScreenshot("menu-alone");
			for (BrainScreen.Tab tab : BrainScreen.Tab.values()) {
				context.runOnClient(mc -> {
					Net.Facts facts = new Net.Facts();
					facts.boss = true;
					for (String name : List.of("Alex", "LongestNamePoss1", "Sam")) {
						facts.people.add(new Net.Person(java.util.UUID.nameUUIDFromBytes(name.getBytes()).toString(), name, name.equals("Sam"), false));
					}
					facts.settings.set(Extra.SNEEZE, true);
					facts.awards = List.of(new ReportCard.Award("Worst Legs", "Alex", "3 deaths while walking"), new ReportCard.Award("Best Aim", "Sam", "9 hits out of 10"));
					BrainScreen.tab = tab;
					BrainScreen.facts(facts);
					check(mc.gui.screen());
				});
				context.waitTicks(3);
				context.takeScreenshot("menu-" + tab.name().toLowerCase());
			}
			context.runOnClient(mc -> BrainScreen.tab = BrainScreen.Tab.MAIN);
			context.setScreen(() -> null);
			context.getInput().pressKey(OneBrainClient.key);
			context.waitForScreen(BrainScreen.class);
			context.waitTicks(10);
			context.clickScreenButton("4 players");
			context.waitTicks(10);
			context.clickScreenButton("Chaos");
			context.waitTicks(10);
			world.getServer().runOnServer(s -> {
				Settings now = Settings.load(OneBrain.settingsFile());
				if (now.players != 4 || now.extras.isEmpty()) {
					throw new AssertionError("the menu didn't change the settings");
				}
			});
			context.takeScreenshot("menu-chaos");
			context.clickScreenButton("Reset");
			context.waitTicks(10);
			world.getServer().runOnServer(s -> {
				if (Settings.load(OneBrain.settingsFile()).players != 3) {
					throw new AssertionError("Reset didn't reset");
				}
			});
			context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
			context.waitTicks(5);
			context.takeScreenshot("pause");
		}
		System.out.println("[check] menu ok");
	}

	private static void check(net.minecraft.client.gui.screens.Screen screen) {
		List<AbstractWidget> widgets = screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
		for (AbstractWidget a : widgets) {
			if (a.getX() < 0 || a.getY() < 0 || a.getRight() > screen.width || a.getBottom() > screen.height) {
				throw new AssertionError("off the screen: " + a.getMessage().getString());
			}
			for (AbstractWidget b : widgets) {
				if (a != b && a.getX() < b.getRight() && b.getX() < a.getRight() && a.getY() < b.getBottom() && b.getY() < a.getBottom()) {
					throw new AssertionError(a.getMessage().getString() + " overlaps " + b.getMessage().getString());
				}
			}
		}
	}
}
