package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.Matchpoint;
import dev.matchpoint.client.Heard;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.sounds.SoundEvents;

/** The owner's own sounds in place of the game's. */
public class SoundTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("swaps")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> join(s, "Friend1"));
			context.waitTicks(20);
			List<String> wrong = context.computeOnClient(c -> Heard.wrong());
			check(wrong.isEmpty(), "Every sound on the list is one the game has: " + wrong);
			Matchpoint.LOGGER.info("SOUND " + context.computeOnClient(c -> Heard.device()));
			String me = server.computeOnServer(s -> host(s).getStringUUID()), friend = server.computeOnServer(s -> friend(s, "Friend1").getStringUUID());

			context.runOnClient(c -> Heard.page(me));
			context.waitTicks(20);
			check(shows(context, "Record something first") || context.computeOnClient(c -> Heard.mine()).isEmpty(), "Nothing of their own yet");
			click(context, "Chest opens");
			context.waitTicks(3);
			check(context.computeOnClient(c -> Heard.swapped()) == 0 && shows(context, "Record something first"), "It says what to do first");
			var high = Heard.tone("Beep! (new).wav", 1.5, 880);
			var low = Heard.tone("low.wav", 0.4, 200);
			context.runOnClient(c -> c.gui.screen().onFilesDrop(List.of(high, low)));
			for (int i = 0; i < 100 && context.computeOnClient(c -> Heard.mine()).size() < 2; i++) context.waitTicks(2);
			context.waitTicks(5);
			check(context.computeOnClient(c -> Heard.mine()).equals(List.of("Beep! (new)", "low")), "Files that are dropped on it are there: " + context.computeOnClient(c -> Heard.mine()));
			click(context, "Beep! (new)");
			click(context, "Chest opens");
			click(context, "Footsteps");
			context.waitTicks(25);
			check(context.computeOnClient(c -> Heard.swapped()) == 2, "Two sounds are something else now");
			click(context, "low");
			click(context, "Doors");
			context.waitTicks(25);
			context.takeScreenshot("sounds");
			String chest = context.computeOnClient(c -> Heard.from(SoundEvents.CHEST_OPEN)), door = context.computeOnClient(c -> Heard.from(SoundEvents.WOODEN_DOOR_OPEN)), bow = context.computeOnClient(c -> Heard.from(SoundEvents.ARROW_SHOOT));
			Matchpoint.LOGGER.info("SOUND chest {}, door {}, bow {}", chest, door, bow);
			check(chest.startsWith("matchpoint:sounds/swap/") && chest.contains(" true") && door.startsWith("matchpoint:sounds/swap/") && !door.equals(chest) && bow.startsWith("minecraft:"), "The game plays those, and its own for the rest");
			int before = context.computeOnClient(c -> Heard.heard());
			context.runOnClient(c -> Heard.play(SoundEvents.CHEST_OPEN));
			context.waitTicks(4);
			Matchpoint.LOGGER.info("SOUND heard " + (context.computeOnClient(c -> Heard.heard()) - before) + " more, " + context.computeOnClient(c -> Heard.device()));
			click(context, "Doors");
			context.waitTicks(25);
			check(context.computeOnClient(c -> Heard.swapped()) == 2, "A second click brings the normal one back");
			click(context, "Record");
			context.waitTicks(40);
			context.takeScreenshot("sounds-record");
			Matchpoint.LOGGER.info("SOUND after recording: {}", labels(context));

			// A friend without the mod
			context.runOnClient(c -> Heard.page(friend));
			context.waitTicks(25);
			check(labels(context).contains("doesn't have the mod"), "It says who can't hear it");
			server.runOnServer(s -> Matchpoint.game().onAction(friend(s, "Friend1"), "sounds", "{\"sounds\":[\"CHEST\"],\"clip\":\"\"}"));
			context.waitTicks(5);
			check(context.computeOnClient(c -> Heard.swapped()) == 2, "Only the owner can do this");
			LobbyTest.power(server, "undoall", "");
			context.waitTicks(10);
			check(context.computeOnClient(c -> Heard.swapped()) == 0, "Undoing everything brings all of them back");
			context.runOnClient(c -> c.gui.setScreen(null));
		}
	}
}
