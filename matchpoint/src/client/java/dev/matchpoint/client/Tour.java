package dev.matchpoint.client;

import dev.matchpoint.Tours;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shows someone around in the panel the very first time. One thing lights up at a time and they click it, so after four
 * clicks they've set up a real game and know how all of it works. There's hardly anything to read.
 */
final class Tour {
	private record Step(String title, String line, String icon) {
	}

	private static final List<Step> STEPS = List.of(
		new Step("Pick a game", "Click one that sounds fun.", Glyph.GAMEPAD_2),
		new Step("Change it", "Click anything to change it.", Glyph.SLIDERS_HORIZONTAL),
		new Step("Save it", "Next time it's one click away.", Glyph.BOOKMARK),
		new Step("Press Go!", "Friends don't need the mod. Your world resets after the game.", Glyph.PLAY));

	/** From 0 to 3, or -1 when nobody is being shown around. */
	private static int step = -1;
	private static long since, bumped;

	private record Spark(float x, float y, float dx, float dy, int color, long born) {
	}

	private static final List<Spark> SPARKS = new ArrayList<>();
	private static final int[] COLORS = {Look.GOLD, Look.GOOD, Look.PINK, Look.accent(), 0xFFFFFFFF};
	private static final Random RANDOM = new Random();

	private Tour() {
	}

	static int step() {
		return step;
	}

	/** Whether the panel should begin with it. */
	static boolean due() {
		return step < 0 && !Tours.off && !Setups.shownAround() && MatchpointClient.state.mayTour();
	}

	static void begin() {
		step = 0;
		since = System.currentTimeMillis();
		SPARKS.clear();
		// Once is once, also when they close it halfway.
		Setups.shown();
		MatchpointClient.send("toured", "");
	}

	static void stop() {
		step = -1;
	}

	/** They did it. */
	static void did(int which, AbstractWidget at) {
		if (step != which) return;
		if (at != null) burst(at.getX() + at.getWidth() / 2f, at.getY() + at.getHeight() / 2f);
		sound(0.9f + step * 0.15f);
		step = step == STEPS.size() - 1 ? -1 : step + 1;
		since = System.currentTimeMillis();
	}

	private static void sound(float pitch) {
		var player = Minecraft.getInstance().player;
		if (player != null) player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, pitch);
	}

	private static void burst(float x, float y) {
		for (int i = 0; i < 46; i++) {
			double way = RANDOM.nextDouble() * Math.PI * 2, fast = 40 + RANDOM.nextDouble() * 130;
			SPARKS.add(new Spark(x, y, (float) (Math.cos(way) * fast), (float) (Math.sin(way) * fast) - 60, COLORS[RANDOM.nextInt(COLORS.length)], System.currentTimeMillis()));
		}
	}

	/** Lies over the whole panel, but only what isn't lit up can't be clicked. It has to be the last thing on the screen. */
	static final class Veil extends AbstractWidget {
		private static final int CARD = 250, HIGH = 64;
		/** What's lit up, as left, top, right and bottom. Null while that isn't on the page. */
		private final Supplier<int[]> lit;
		private final Runnable skip;
		private int cardX, cardY;
		/** The light and the card glide from one thing to the next. */
		private static final Motion.Glide LEFT = new Motion.Glide(0.22), TOP = new Motion.Glide(0.22), RIGHT = new Motion.Glide(0.22), BOTTOM = new Motion.Glide(0.22), X = new Motion.Glide(0.24), Y = new Motion.Glide(0.24);
		private static double seen = -10;

		Veil(int width, int height, Supplier<int[]> lit, Runnable skip) {
			super(0, 0, width, height, Component.literal("The tutorial is on"));
			this.lit = lit;
			this.skip = skip;
			active = false;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			return false;
		}

		private boolean onSkip(double x, double y) {
			return x >= cardX + CARD - 42 && x < cardX + CARD && y >= cardY && y < cardY + 20;
		}

		/** Whether a click there goes no further. */
		boolean takes(double x, double y) {
			if (step < 0) return false;
			if (onSkip(x, y)) {
				Sounds.click();
				skip.run();
				return true;
			}
			int[] on = lit.get();
			if (on == null) return false;
			boolean in = x >= on[0] && x < on[2] && y >= on[1] && y < on[3];
			if (!in) bumped = System.currentTimeMillis();
			return !in;
		}

		private void place(int[] on) {
			cardX = Math.clamp((on[0] + on[2] - CARD) / 2, 6, Math.max(6, width - CARD - 6));
			if (on[1] - HIGH - 12 >= 4) cardY = on[1] - HIGH - 12;
			else if (on[3] + 12 + HIGH <= height - 4) cardY = on[3] + 12;
			else cardY = height - HIGH - 6;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			long now = System.currentTimeMillis();
			int[] on = step < 0 ? null : lit.get();
			if (on != null) paint(g, on, now);
			SPARKS.removeIf(s -> now - s.born > 900);
			for (Spark s : SPARKS) {
				float t = (now - s.born) / 1000f;
				Draw.circle(g, s.x + s.dx * t, s.y + s.dy * t + 210 * t * t, 1.8f * (1 - t * 0.6f), Look.fade(s.color, 1 - t / 0.9f));
			}
		}

		private void paint(GuiGraphicsExtractor g, int[] on, long now) {
			// The first time it's just there. After that it glides.
			boolean fresh = Motion.now() - seen > 0.6;
			seen = Motion.now();
			if (fresh) {
				LEFT.jump(on[0] - 60);
				TOP.jump(on[1] - 60);
				RIGHT.jump(on[2] + 60);
				BOTTOM.jump(on[3] + 60);
			}
			place(on);
			if (fresh) {
				X.jump(cardX);
				Y.jump(cardY + 14);
			}
			// It breathes, and wobbles when someone clicks next to it.
			float breath = Motion.wave(1.6), wobble = Math.max(0, 1 - (now - bumped) / 350f), grow = 3 + breath * 1.5f + wobble * 5, in = Motion.out((now - since) / 260f);
			float x0 = LEFT.to(on[0]) - grow, y0 = TOP.to(on[1]) - grow, x1 = RIGHT.to(on[2]) + grow, y1 = BOTTOM.to(on[3]) + grow;
			int dark = 0xC805070C, edge = Look.mix(Look.accent(), 0xFFFFFFFF, wobble > 0 ? wobble : breath * 0.4f);
			Draw.rect(g, 0, 0, width, y0, dark);
			Draw.rect(g, 0, y1, width, height - y1, dark);
			Draw.rect(g, 0, y0, x0, y1 - y0, dark);
			Draw.rect(g, x1, y0, width - x1, y1 - y0, dark);
			Draw.cut(g, x0, y0, x1 - x0, y1 - y0, 7, dark, Draw.ALL);
			Draw.ring(g, x0, y0, x1 - x0, y1 - y0, 7, 3, edge);

			Step s = STEPS.get(step);
			float x = X.to(cardX), y = Y.to(cardY), whole = Draw.alpha;
			Draw.shadow(g, x, y + 4, CARD, HIGH, 18, 0xC0000000);
			Draw.round(g, x, y, CARD, HIGH, 10, Look.mix(Look.CARD_OVER, Look.accent(), 0.14f));
			Draw.ring(g, x, y, CARD, HIGH, 10, Look.fade(Look.accent(), 0.7f));
			Draw.round(g, x + 10, y + 10, 36, 36, 10, Look.accent());
			Type.HEAD.icon(g, s.icon, x + 28, y + 28 - breath * 1.5f, 0xFF0B1420);
			Draw.alpha = whole * in;
			Type.TITLE.at(g, s.title, x + 56 + (1 - in) * 8, y + 21, Look.TEXT);
			List<FormattedCharSequence> lines = Type.BODY.lines(s.line, CARD - 68);
			for (int i = 0; i < Math.min(2, lines.size()); i++) Type.BODY.at(g, lines.get(i), x + 56 + (1 - in) * 8, y + 34 + i * 11, 0xFFC4D0E0);
			Draw.alpha = whole;
			// How far along it is.
			float dot = x + 56;
			for (int i = 0; i < STEPS.size(); i++) {
				float wide = i == step ? 14 : 5;
				Draw.round(g, dot, y + HIGH - 9, wide, 3, 1.5f, i < step ? Look.GOOD : i == step ? Look.accent() : 0xFF46536A);
				dot += wide + 3;
			}
			Type.SMALL.at(g, "Skip", x + CARD - 28, y + 15, onSkip(g.mouseX(), g.mouseY()) ? Look.TEXT : Look.QUIET);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			if (step >= 0) output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE, Component.literal(STEPS.get(step).title + ". " + STEPS.get(step).line));
		}
	}
}
