package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.check;
import static dev.matchpoint.test.TestWorld.wanted;

import dev.matchpoint.client.MatchpointScreen;
import dev.matchpoint.client.Neat;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** An icon has to sit right in the middle of its button, or what lights up under the mouse looks crooked. */
public class IconTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("icons")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(c -> c.gui.setScreen(new MatchpointScreen(null)));
			context.getInput().setCursorPos(2, 2);
			context.waitTicks(30);
			Map<String, int[]> icons = context.computeOnClient(c -> Neat.icons(c.gui.screen()));
			int scale = context.computeOnClient(c -> c.getWindow().getGuiScale());
			BufferedImage picture = Shots.take(context, "icons");
			check(icons.size() > 2, "There are icons: " + icons.keySet());
			List<String> crooked = new ArrayList<>();
			icons.forEach((name, at) -> {
				double[] off = off(picture, at[0] * scale, at[1] * scale, at[2] * scale, at[3] * scale);
				String line = String.format(Locale.ROOT, "%s: %.2f to the right, %.2f down", name, off[0] / scale, off[1] / scale);
				dev.matchpoint.Matchpoint.LOGGER.info("ICON {} at scale {}", line, scale);
				if (Math.abs(off[0]) > 0.6 * scale || Math.abs(off[1]) > 1.1 * scale) crooked.add(line);
			});
			check(crooked.isEmpty(), "Every icon is in the middle of its button: " + crooked);
		}
	}

	/** How far the middle of what's drawn there is from the middle of the place. */
	private static double[] off(BufferedImage picture, int x, int y, int w, int h) {
		int left = w, right = -1, top = h, bottom = -1, ground = picture.getRGB(x + w / 6, y + h / 6);
		for (int i = w / 10; i < w - w / 10; i++) for (int j = h / 10; j < h - h / 10; j++) {
			int c = picture.getRGB(x + i, y + j), far = 0;
			for (int shift = 0; shift < 24; shift += 8) far = Math.max(far, Math.abs((c >> shift & 255) - (ground >> shift & 255)));
			if (far < 60) continue;
			left = Math.min(left, i);
			right = Math.max(right, i);
			top = Math.min(top, j);
			bottom = Math.max(bottom, j);
		}
		return new double[] {(left + right + 1 - w) / 2.0, (top + bottom + 1 - h) / 2.0};
	}
}
