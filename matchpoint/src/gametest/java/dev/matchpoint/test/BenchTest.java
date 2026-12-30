package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.Bench;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

public class BenchTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("bench") || System.getenv("MATCHPOINT_TESTS") == null) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			for (int round = 0; round < 3; round++) for (int how = 0; how < 4; how++) {
				int h = how, r = round;
				world.getServer().runOnServer(s -> Bench.run(s, h, r));
				context.waitTicks(60);
			}
		}
	}
}
