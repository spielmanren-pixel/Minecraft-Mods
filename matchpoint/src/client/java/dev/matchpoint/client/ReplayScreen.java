package dev.matchpoint.client;

import dev.matchpoint.ReplayInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The controls of a replay, under the picture, which keeps playing. Friends only choose whose eyes they look through. */
final class ReplayScreen extends Stage {
	private static final int ROW = 22, GAP = 5;
	private String shape = "";
	private Flat pause;
	private int x0, y0, wide, high, speedX, speedY;

	ReplayScreen() {
		super(null, Component.literal("Replay"));
	}

	private static ReplayInfo info() {
		return ReplayHud.info;
	}

	private static void press(String what) {
		MatchpointClient.send("replay", what);
	}

	/** Everything that changes which buttons there are. */
	private static String shape() {
		ReplayInfo i = info();
		return i.name + i.controls + "|" + i.round + "|" + i.rounds + "|" + i.whom + "|" + i.players.stream().map(p -> p.id + p.here).toList();
	}

	void update() {
		if (info() == null) {
			onClose();
			return;
		}
		if (!shape().equals(shape)) rebuildWidgets();
		else if (pause != null) label();
	}

	private void label() {
		pause.setMessage(Component.literal(info().paused ? "Play" : "Pause"));
		pause.icon(info().paused ? Glyph.PLAY : Glyph.PAUSE);
	}

	@Override
	void build() {
		if (info() == null) return;
		ReplayInfo i = info();
		shape = shape();
		pause = null;
		wide = Math.min(width - 16, 460);
		int left = (width - wide) / 2 + 12, room = wide - 24;
		int each = 92, columns = Math.max(1, (room + GAP) / (each + GAP)), heads = i.players.size() + 1, rows = (heads + columns - 1) / columns;
		each = (room - GAP * (columns - 1)) / columns;
		high = 12 + (i.controls ? 56 : 0) + rows * (ROW + GAP) + 6;
		x0 = (width - wide) / 2;
		y0 = height - high - 10;
		int y = y0 + 11;
		if (i.controls) {
			addRenderableWidget(new Line(left, y, room));
			buttons(left, y + 24, room);
			y += 56;
		}
		for (int n = 0; n < heads; n++) {
			int x = left + n % columns * (each + GAP), cy = y + n / columns * (ROW + GAP);
			if (n == 0) {
				Flat flat = addRenderableWidget(Flat.builder("Fly around", b -> MatchpointClient.send("look", "free")).bounds(x, cy, each, ROW).icon("feather").build());
				flat.chosen = i.whom.isEmpty();
				continue;
			}
			ReplayInfo.Who who = i.players.get(n - 1);
			Head head = addRenderableWidget(new Head(who, each, who.id.equals(i.whom)));
			head.setX(x);
			head.setY(cy);
		}
	}

	/** Play in the middle with the speed next to it, what to watch on the left, and what to do with it on the right. */
	private void buttons(int x, int y, int room) {
		ReplayInfo i = info();
		int middle = x + room / 2;
		boolean tight = room < 360;
		if (i.rounds.size() > 1) addRenderableWidget(Flat.builder("Round...", f -> rounds()).bounds(x, y, tight ? 24 : 70, 20).icon(Glyph.LIST).alone(tight).build());
		pause = addRenderableWidget(Flat.builder("Pause", b -> press("pause")).bounds(middle - 15, y - 3, 30, 26).alone().tone(Look.accent()).main().icon(Glyph.PAUSE).tip("Enter").build());
		label();
		addRenderableWidget(Flat.builder("Slower", f -> press("slower")).bounds(middle - 45, y, 24, 20).icon(Glyph.MINUS).alone().quiet().tip("Slower").build());
		addRenderableWidget(Flat.builder("Faster", f -> press("faster")).bounds(middle + 21, y, 24, 20).icon(Glyph.PLUS).alone().quiet().tip("Faster").build());
		speedX = middle + 63;
		speedY = y + 10;
		int end = x + room - 58;
		addRenderableWidget(Flat.builder("Stop", f -> {
			press("stop");
			onClose();
		}).bounds(end, y, 58, 20).icon(Glyph.SQUARE).tone(Look.BAD).build());
		if (i.name.isEmpty()) addRenderableWidget(Flat.builder("Save", f -> press("save")).bounds(end - GAP - (tight ? 24 : 58), y, tight ? 24 : 58, 20).icon("writable_book").alone(tight).build());
	}

	private void rounds() {
		List<Integer> all = IntStream.range(0, info().rounds.size()).boxed().toList();
		List<String> names = List.copyOf(info().rounds);
		minecraft.gui.setScreen(new ChoiceScreen<>(null, "Which round?", all, info().round, names::get, n -> "", n -> {
			press("round:" + n);
			minecraft.gui.setScreen(new ReplayScreen());
		}));
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		if (info() == null) return;
		Look.window(g, x0, y0, wide, high, 0.9f);
		if (info().controls) Type.STRONG.mid(g, ReplayHud.speed(), speedX, speedY, 34, info().speed == 1 ? Look.QUIET : Look.TEXT);
	}

	/** The picture goes on behind it, without a blur or a shadow over it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// The same keys that work without this open.
		if (info() != null && info().controls && !event.hasShiftDown()) {
			String what = event.isConfirmation() ? "pause" : event.isLeft() ? "back" : event.isRight() ? "forward" : event.isUp() ? "faster" : event.isDown() ? "slower" : null;
			if (what != null) {
				press(what);
				return true;
			}
		}
		if (MatchpointClient.OPEN.matches(event) || minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Someone to follow. */
	private static final class Head extends Piece {
		private final ReplayInfo.Who who;
		private final Motion.Glide lit;
		private final boolean chosen;

		Head(ReplayInfo.Who who, int width, boolean chosen) {
			super(width, ROW, Component.literal(who.name));
			this.who = who;
			this.chosen = chosen;
			lit = Motion.kept("camera " + who.id, 0.15);
			active = who.here;
			if (!who.here) tip(who.name + " isn't there right now");
		}

		@Override
		void press(int button) {
			MatchpointClient.send("look", who.id);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float on = lit.to(chosen ? 1 : 0), middle = getY() + height / 2f;
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(active ? Look.mix(Look.CARD, Look.CARD_OVER, over) : Look.DEEP, Look.mix(Look.CARD, Look.accent(), 0.32f), on));
			if (on > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.accent(), on));
			Look.face(g, who.id, getX() + 4, middle - 7, 14);
			if (!active) Draw.rect(g, getX() + 4, middle - 7, 14, 14, Look.fade(Look.DEEP, 0.7f));
			Type.STRONG.left(g, getMessage(), getX() + 23, middle, width - 28, active ? Look.TEXT : Look.FAINT);
		}
	}

	/** Click or drag to any moment. */
	private static final class Line extends AbstractWidget {
		private boolean dragging;
		private double wanted;
		private long sent;
		private final Motion.Glide over = new Motion.Glide(0.12, 0);

		Line(int x, int y, int width) {
			super(x, y, width, 16, Component.literal("Time line"));
		}

		private double there(double mouse) {
			return Math.clamp((mouse - getX() - 38) / (width - 76), 0, 1) * info().length;
		}

		private void to(double mouse) {
			wanted = there(mouse);
			long now = System.currentTimeMillis();
			if (now - sent < 150) return;
			sent = now;
			ReplayScreen.press("to:" + (int) wanted);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
			if (info() == null || event.button() != Piece.LEFT || !isMouseOver(event.x(), event.y())) return false;
			dragging = true;
			sent = 0;
			to(event.x());
			return true;
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			if (!dragging || info() == null) return false;
			to(event.x());
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			if (!dragging) return false;
			dragging = false;
			ReplayScreen.press("to:" + (int) wanted);
			return true;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			if (info() == null) return;
			double at = dragging ? wanted : ReplayHud.now();
			boolean on = isHovered() || dragging;
			float middle = getY() + 8, lit = over.to(on ? 1 : 0);
			Type.STRONG.clock(g, ReplayHud.clock(at), getX(), middle + 3, Look.TEXT);
			String end = ReplayHud.clock(info().length);
			Type.BODY.right(g, end, getRight(), middle, 40, Look.QUIET);
			ReplayHud.line(g, getX() + 38, middle, width - 76, 4 + 2 * lit, at, 1 + lit);
			if (isHovered() && !dragging) Stage.tipNow(this, Type.SMALL.lines(ReplayHud.clock(there(g.mouseX())), 60));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
