package dev.matchpoint.client;

import dev.matchpoint.Phase;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** While a camera flies: dark bars above and below, like in a film, and where the game is going. */
final class Cinema {
	private final Motion.Glide bars = new Motion.Glide(0.45, 0);
	private Words place, game;
	private float placeWide, gameWide;
	private double came = -100;
	private boolean on;
	private Phase phase = Phase.IDLE;

	void place(Component map, Component goal) {
		place = new Words(map);
		game = new Words(goal);
		placeWide = Type.HERO.width(place);
		gameWide = Type.TITLE.width(game);
		came = Motion.now();
	}

	void show(boolean flying, Phase phase) {
		on = flying;
		this.phase = phase;
	}

	boolean visible() {
		return on || bars.at() > 0.01f;
	}

	void forget() {
		came = -100;
		on = false;
		bars.jump(0);
	}

	void draw(GuiGraphicsExtractor g, float wide, float high) {
		float in = bars.to(on ? 1 : 0), tall = Math.round(high * 0.095f) * in, before = Draw.alpha;
		if (in < 0.005f) return;
		Draw.rect(g, 0, 0, wide, tall, 0xFF000000);
		Draw.rect(g, 0, high - tall, wide, tall + 1, 0xFF000000);
		float t = (float) (Motion.now() - came);
		if (place == null || t > 30 || phase == Phase.ENDED) return;
		// The words come one after the other from the left, over a soft shade that lets them be read anywhere.
		float x = Math.max(18, wide * 0.045f), y = high - Math.round(high * 0.095f) - 26, one = Motion.calm ? 1 : Motion.out(Math.clamp((t - 0.25f) / 0.5f, 0, 1)), two = Motion.calm ? 1 : Motion.out(Math.clamp((t - 0.45f) / 0.5f, 0, 1));
		Draw.alpha = before * in * one;
		Draw.glow(g, x + placeWide * 0.42f, y - 6, placeWide * 0.8f + 50, 52, 0xA8000000);
		Draw.rect(g, x, y - 30, 26 * one, 2, Look.accent());
		Type.HERO.at(g, place, x - (1 - one) * 30, y, 0xFFFFFFFF);
		Draw.alpha = before * in * two;
		Type.TITLE.at(g, game, x - (1 - two) * 30, y + 16, 0xFFE3E9F2);
		Draw.alpha = before;
	}
}
