package dev.matchpoint.client;

import dev.matchpoint.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;

/**
 * A cut, like in a film. Whoever is put on a place that isn't drawn yet sees it once it's there, and never sees it
 * come together out of nothing. Mostly that's over before anyone notices it.
 */
public final class Curtain {
	/** That far away at once is another place. */
	private static final double JUMP = 64;
	/** It never stays down longer than this, in seconds. */
	private static final double MOST = WorldDrawing.ELSEWHERE ? 2 : 5, LIFTS = 0.3;

	private static Vec3 was;
	private static Object level;
	/** When it came down, when it began to lift, and when there was a game the last time. */
	private static double fell = -1, lifts = -1, played = -100;

	private Curtain() {
	}

	/** Whether it's down right now. The game may take its time for one picture then, because nobody sees it. */
	public static boolean down() {
		return fell >= 0;
	}

	/** Looks at every picture whether they're somewhere else now, and covers it as long as there's nothing to see. */
	static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.getCameraEntity() == null) {
			forget();
			return;
		}
		double now = Motion.now();
		if (MatchpointClient.state.phase != Phase.IDLE) played = now;
		Vec3 eye = client.getCameraEntity().getEyePosition();
		boolean jumped = was != null && level == client.level && eye.distanceTo(was) > JUMP && now - played < 4;
		was = eye;
		level = client.level;
		if (jumped && !WorldDrawing.done(client)) {
			fell = now;
			lifts = -1;
		}
		if (fell >= 0 && (now - fell > MOST || WorldDrawing.done(client))) {
			fell = -1;
			lifts = now;
		}
		float dark = fell >= 0 ? 1 : lifts >= 0 ? 1 - Motion.smooth(Motion.since(lifts, LIFTS)) : 0;
		if (dark <= 0) lifts = -1;
		else g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(dark * 255) << 24);
	}

	static void forget() {
		was = null;
		level = null;
		fell = lifts = -1;
	}
}
