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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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
		new Step("What are we playing?", "Click whatever sounds fun.", "ender_eye"),
		new Step("Make it yours", "Click anything here to change it. Go wild.", "nether_star"),
		new Step("Keep it", "Save it, and it's one click away next time.", "writable_book"),
		new Step("Friends here? Press Go!", "They don't need the mod. Your world goes back to normal after.", "firework_rocket"));

	/** From 0 to 3, or -1 when nobody is being shown around. */
	private static int step = -1;
	private static long since, bumped;

	private record Spark(float x, float y, float dx, float dy, int color, long born) {
	}

	private static final List<Spark> SPARKS = new ArrayList<>();
	private static final int[] COLORS = {Look.GOLD, Look.GOOD, Look.PINK, Look.ACCENT, 0xFFFFFFFF};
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
		private static final int CARD = 232, HIGH = 58;
		/** What's lit up, as left, top, right and bottom. Null while that isn't on the page. */
		private final Supplier<int[]> lit;
		private final Runnable skip;
		private int cardX, cardY;

		Veil(int width, int height, Supplier<int[]> lit, Runnable skip) {
			super(0, 0, width, height, Component.literal("Being shown around"));
			this.lit = lit;
			this.skip = skip;
			active = false;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			return false;
		}

		private boolean onSkip(double x, double y) {
			return x >= cardX + CARD - 32 && x < cardX + CARD && y >= cardY && y < cardY + 15;
		}

		/** Whether a click there goes no further. */
		boolean takes(double x, double y) {
			if (step < 0) return false;
			if (onSkip(x, y)) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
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
			if (on[1] - HIGH - 8 >= 2) cardY = on[1] - HIGH - 8;
			else if (on[3] + 8 + HIGH <= height - 2) cardY = on[3] + 8;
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
				int x = Math.round(s.x + s.dx * t), y = Math.round(s.y + s.dy * t + 210 * t * t);
				g.fill(x, y, x + 3, y + 3, Look.fade(s.color, Math.round(255 * (1 - t / 0.9f))));
			}
		}

		private void paint(GuiGraphicsExtractor g, int[] on, long now) {
			float in = Math.clamp((now - since) / 220f, 0, 1), out = 1 - (1 - in) * (1 - in);
			int dark = Math.round(0xB4 * out) << 24;
			g.fill(0, 0, width, on[1], dark);
			g.fill(0, on[3], width, height, dark);
			g.fill(0, on[1], on[0], on[3], dark);
			g.fill(on[2], on[1], width, on[3], dark);
			// It breathes, and wobbles when someone clicks next to it.
			float breath = (float) (Math.sin(now / 260.0) + 1) / 2, wobble = Math.max(0, 1 - (now - bumped) / 350f);
			int grow = 2 + Math.round(breath * 2 + wobble * 5);
			int edge = Look.mix(Look.ACCENT, 0xFFFFFFFF, wobble > 0 ? wobble : breath * 0.4f);
			for (int i = 0; i < 2; i++) g.outline(on[0] - grow + i, on[1] - grow + i, on[2] - on[0] + (grow - i) * 2, on[3] - on[1] + (grow - i) * 2, edge);

			place(on);
			Step s = STEPS.get(step);
			int x = cardX, y = cardY + Math.round((1 - out) * 10);
			g.fill(x + 3, y + 3, x + CARD + 3, y + HIGH + 3, 0x70000000);
			Look.box(g, x, y, CARD, HIGH, 0xFF17303A, Look.ACCENT);
			Look.item(g, Look.picture(s.icon), x + 8, y + 9 - Math.round(breath * 3), 2);
			Look.big(g, s.title, x + 47, y + 9, Look.font().width(s.title) > 118 ? 1 : 1.25f, Look.TEXT);
			List<FormattedCharSequence> lines = Look.font().split(Component.literal(s.line), CARD - 56);
			for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(Look.font(), lines.get(i), x + 47, y + 24 + i * 10, 0xFFB9D8E2, false);
			for (int i = 0; i < STEPS.size(); i++) g.fill(x + 8 + i * 9, y + HIGH - 8, x + 14 + i * 9, y + HIGH - 5, i < step ? Look.GOOD : i == step ? Look.ACCENT : 0xFF35525D);
			boolean over = onSkip(g.mouseX(), g.mouseY());
			g.text(Look.font(), "Skip", x + CARD - 27, y + 5, over ? Look.TEXT : 0xFF6F909C, false);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			if (step >= 0) output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE, Component.literal(STEPS.get(step).title + ". " + STEPS.get(step).line));
		}
	}
}
