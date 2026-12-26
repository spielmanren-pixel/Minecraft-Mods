package singularity;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import singularity.client.game.Game;

/** Creates a world with untouched settings and walks through the experience, taking pictures. */
public final class ExperienceTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).create()) {
			context.waitFor(mc -> Game.get() != null && Game.get().clock >= 0, 2400);
			String shots = System.getProperty("singularity.shots");
			for (String shot : (shots.isBlank() ? "5,10,16,20,22,25,27,30,34,36.6,38.4,40.5,43" : shots).split(",")) {
				if (shot.equals("none")) break;
				float at = Float.parseFloat(shot);
				jump(context, world, Math.max(0, at - 0.6f));
				context.waitTicks(12);
				context.takeScreenshot("opening_" + shot);
			}
			jump(context, world, 43.8f);
			context.waitFor(mc -> Game.get().playing(), 100);
			context.waitTicks(50);
			context.takeScreenshot("play_start");
		}
	}

	private static void jump(ClientGameTestContext context, TestSingleplayerContext world, float seconds) {
		world.getServer().runOnServer(server -> SharedWorld.clock = Math.round(seconds * 20));
		context.runOnClient(mc -> Game.get().clock = seconds);
	}
}
