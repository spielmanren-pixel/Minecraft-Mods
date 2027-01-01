package dev.matchpoint.test;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Pictures of the game that a test can look at itself. */
final class Shots {
	private Shots() {
	}

	/** What's on the screen now, without the hand, the hotbar and the words. */
	static BufferedImage bare(ClientGameTestContext context, String name) {
		context.getInput().pressKey(InputConstants.KEY_F1);
		context.waitTicks(1);
		try {
			return take(context, name);
		} finally {
			context.getInput().pressKey(InputConstants.KEY_F1);
			context.waitTicks(1);
		}
	}

	static BufferedImage take(ClientGameTestContext context, String name) {
		Path file = context.takeScreenshot(name);
		try {
			return ImageIO.read(file.toFile());
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	/** How different two pictures are at one place, from 0 to 255. */
	static int apart(BufferedImage a, BufferedImage b, int x, int y) {
		int p = a.getRGB(x, y), q = b.getRGB(x, y), most = 0;
		for (int shift = 0; shift < 24; shift += 8) most = Math.max(most, Math.abs((p >> shift & 255) - (q >> shift & 255)));
		return most;
	}

	/** How much of the picture isn't the same, from 0 to 1. */
	static double changed(BufferedImage a, BufferedImage b, int more) {
		int n = 0;
		for (int x = 0; x < a.getWidth(); x++) for (int y = 0; y < a.getHeight(); y++) if (apart(a, b, x, y) > more) n++;
		return n / (double) (a.getWidth() * a.getHeight());
	}
}
