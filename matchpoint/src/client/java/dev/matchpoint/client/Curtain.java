package dev.matchpoint.client;

import dev.matchpoint.State;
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
	private static final double MOST = 6, LIFTS = 0.3;
	/** Most of the time it's gone before anyone could read a word on it. */
	private static final double WORDS = 1.2;
	/** After that long it asks for the land once more. When nothing at all happens for a while, it has everything drawn anew. */
	private static final double ASKS = 2.5, ANEW = 1.5;

	private static Vec3 was;
	/** Which place they were on. */
	private static long place;
	private static Object level;
	/** When it came down, when it began to lift, and when there was a game the last time. */
	private static double fell = -1, lifts = -1, played = -100;
	private static float came;
	/** When there was no land around them for the first time, and whether it did all it can. */
	private static double bare = -1, asked = -100, busy;
	private static boolean anew;

	private Curtain() {
	}

	/** Whether it's down right now. The game may take its time for one picture then, because nobody sees it. */
	public static boolean down() {
		return fell >= 0;
	}

	/** They just died and come back on the land they died on. */
	private static boolean stays;

	/** Someone comes back to life. @param same whether that's in the world they were in */
	public static void back(boolean same) {
		stays = same && MatchpointClient.on();
	}

	/** A moment later they're back for good. */
	static void tick() {
		stays = false;
	}

	public static boolean stays() {
		return stays;
	}

	/** Looks at every picture whether they're somewhere else now, and covers it as long as there's nothing to see. */
	static void draw(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.getCameraEntity() == null) {
			forget();
			return;
		}
		double now = Motion.now();
		if (MatchpointClient.on()) played = now;
		Vec3 eye = client.getCameraEntity().getEyePosition();
		long here = place(eye);
		// Whoever dies, comes back or watches someone is still on the same map, and that one is there.
		boolean jumped = was != null && level == client.level && here != place && eye.distanceTo(was) > JUMP && now - played < 4;
		was = eye;
		place = here;
		level = client.level;
		if (jumped && !WorldDrawing.done(client)) {
			WorldDrawing.elsewhere();
			came = 0;
			fell = now;
			lifts = -1;
		}
		insist(client, now);
		if (fell >= 0 && (now - fell > MOST || WorldDrawing.settled(client))) {
			fell = -1;
			lifts = now;
		}
		float dark = fell >= 0 ? 1 : lifts >= 0 ? 1 - Motion.smooth(Motion.since(lifts, LIFTS)) : 0;
		if (dark <= 0) lifts = -1;
		else g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(dark * 255) << 24);
		if (fell >= 0 && now - fell > WORDS) Overlay.scaled(g, (wide, high) -> wait(g, wide, high, client, now));
	}

	/** The island, each of the maps, or anything else that's as far away. */
	private static long place(Vec3 eye) {
		int[] spots = MatchpointClient.state.spots;
		if (spots == null) return 0;
		return Math.round((eye.x - spots[0]) / State.AWAY) << 32 | Math.round((eye.z - spots[1]) / State.AWAY) & 0xFFFFFFFFL;
	}

	/** When the land never came, or it's there and nothing draws it. Both are rare, and neither goes away by itself. */
	private static void insist(Minecraft client, double now) {
		if (!MatchpointClient.on()) return;
		if (WorldDrawing.stands(client)) bare = -1;
		else if (bare < 0) bare = now;
		if (bare >= 0 && now - bare > ASKS && now - asked > ASKS) {
			asked = now;
			MatchpointClient.send("missing", "");
		}
		if (fell < 0 || bare >= 0 || WorldDrawing.draws(client)) busy = now;
		if (fell < 0) anew = false;
		else if (!anew && now - busy > ANEW) {
			anew = true;
			client.levelExtractor.allChanged();
		}
	}

	/** Only when it takes longer: that it's coming, and how far it is. */
	private static void wait(GuiGraphicsExtractor g, float wide, float high, Minecraft client, double now) {
		float before = Draw.alpha, w = 110, x = (wide - w) / 2, y = high / 2;
		// What's there counts for most of it, and drawing it for the rest.
		came = Math.max(came, Math.min(0.97f, WorldDrawing.came(client) * 0.7f + (float) (1 - Math.exp(-(now - fell) / 2.5)) * 0.27f));
		Draw.alpha = Motion.out((float) Math.min(1, (now - fell - WORDS) / 0.25));
		Type.STRONG.mid(g, "Loading", wide / 2, y - 8, wide, Look.TEXT);
		Draw.round(g, x, y + 4, w, 3, 1.5f, 0x30FFFFFF);
		Draw.round(g, x, y + 4, Math.max(3, w * came), 3, 1.5f, Look.accent());
		Draw.alpha = before;
	}

	static void forget() {
		was = null;
		level = null;
		fell = lifts = bare = -1;
	}
}
