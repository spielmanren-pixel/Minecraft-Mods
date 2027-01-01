package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The score and the time, to drag them where you want them. */
final class MoveScreen extends Stage {
	/** This close to where something belongs, it goes there, in real dots for each of the interface's. */
	private static final float NEAR = 5;

	private final ScoreView score = new ScoreView();
	private final BarView bars = new BarView();
	private boolean scoreHeld, barHeld;
	private double holdX, holdY;

	MoveScreen(Screen parent) {
		super(parent, Component.literal("Move display"));
	}

	@Override
	boolean onTop() {
		return false;
	}

	@Override
	void build() {
		Display.moving = true;
		String you = minecraft.player == null ? "You" : minecraft.player.getPlainTextName(), face = minecraft.player == null ? null : minecraft.player.getUUID().toString();
		List<ScoreView.Line> lines = new ArrayList<>();
		String[] names = {"Alex", you, "Noor", "Sunny"};
		for (int i = 0; i < names.length; i++)
			lines.add(new ScoreView.Line("" + i, Component.literal(names[i]), Component.literal("" + (9 - i * 2)).withStyle(ChatFormatting.YELLOW), i == 1 ? face : "00000000-0000-0000-0000-00000000000" + i, i == 1));
		score.show(Component.literal("Round 2 of 5").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), lines);
		bars.show(List.of(new BarView.Bar("bar", Component.literal("Free for all"), "4:32", 0.62f, Look.accent(), false)));
		addRenderableWidget(Flat.builder("Reset", b -> {
			Taste taste = Taste.get();
			taste.scoreX = taste.scoreY = taste.barX = taste.barY = -1;
			taste.keep();
		}).bounds(width / 2 - 83, height - 32, 80, 22).build());
		addRenderableWidget(Flat.builder("Done", b -> onClose()).bounds(width / 2 + 3, height - 32, 80, 22).tone(Look.accent()).build());
	}

	@Override
	public void removed() {
		Display.moving = false;
		super.removed();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		g.fill(0, 0, width, height, 0x50000000);
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		Overlay.smaller(g, (wide, high) -> bars.draw(g, wide, high));
		Overlay.own(g, (wide, high) -> score.draw(g, wide, high));
		double x = g.mouseX() * (double) Type.scale, y = g.mouseY() * (double) Type.scale;
		edge(g, bars.left(), bars.top(), bars.wide(), bars.high(), barHeld || !scoreHeld && bars.under(x, y));
		edge(g, score.left(), score.topDots(), score.wideDots(), score.high(), scoreHeld || !barHeld && score.under(x, y));
	}

	/** Where something can be taken hold of. */
	private static void edge(GuiGraphicsExtractor g, float x, float y, float w, float h, boolean lit) {
		if (w <= 0) return;
		float s = Type.scale;
		Draw.ring(g, x / s - 3, y / s - 3, w / s + 6, h / s + 6, Look.ROUND, lit ? 0xFFFFFFFF : 0x70FFFFFF);
	}

	/** For the tests. */
	double[] middle(boolean score) {
		return score ? new double[] {this.score.left() + this.score.wideDots() / 2, this.score.topDots() + this.score.high() / 2} : new double[] {bars.left() + bars.wide() / 2, bars.top() + bars.high() / 2};
	}

	private double dots(double at) {
		return at * minecraft.getWindow().getGuiScale();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		double x = dots(event.x()), y = dots(event.y());
		scoreHeld = score.under(x, y);
		barHeld = !scoreHeld && bars.under(x, y);
		if (!scoreHeld && !barHeld) return false;
		holdX = x - (scoreHeld ? score.left() : bars.left());
		holdY = y - (scoreHeld ? score.topDots() : bars.top());
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!scoreHeld && !barHeld) return super.mouseDragged(event, dx, dy);
		float w = scoreHeld ? score.wideDots() : bars.wide(), h = scoreHeld ? score.high() : bars.high();
		float roomX = Math.max(1, minecraft.getWindow().getWidth() - w), roomY = Math.max(1, minecraft.getWindow().getHeight() - h);
		float near = NEAR * minecraft.getWindow().getGuiScale();
		float x = (float) Math.clamp(dots(event.x()) - holdX, 0, roomX), y = (float) Math.clamp(dots(event.y()) - holdY, 0, roomY);
		// It holds on to the edges and to the middle.
		x = near(x, near, 0, roomX / 2, roomX);
		y = near(y, near, 0, roomY / 2, roomY);
		Taste taste = Taste.get();
		if (scoreHeld) {
			taste.scoreX = x / roomX;
			taste.scoreY = y / roomY;
		} else {
			taste.barX = x / roomX;
			taste.barY = y / roomY;
		}
		return true;
	}

	private static float near(float at, float far, float... stops) {
		for (float stop : stops) if (Math.abs(at - stop) < far) return stop;
		return at;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (!scoreHeld && !barHeld) return super.mouseReleased(event);
		scoreHeld = barHeld = false;
		Taste.get().keep();
		return true;
	}
}
