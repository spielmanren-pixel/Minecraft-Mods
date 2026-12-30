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

/** The controls of a replay, under the picture, which keeps playing. Friends get their own cameras here. */
final class ReplayScreen extends Stage {
	private static final int ROW = 22, GAP = 5;
	private String shape = "";
	private Flat pause;
	private int x0, y0, wide, high;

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
		return i.controls + "|" + i.round + "|" + i.rounds + "|" + i.camera + i.whom + "|" + i.players.stream().map(p -> p.id + p.here).toList();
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
		wide = Math.min(width - 16, 560);
		int left = (width - wide) / 2 + 12, room = wide - 24;
		int each = 92, columns = Math.max(1, (room + GAP) / (each + GAP)), cameras = i.players.size() + 2, rows = (cameras + columns - 1) / columns;
		each = (room - GAP * (columns - 1)) / columns;
		high = 12 + (i.controls ? 24 + 32 + (tight(room) ? 25 : 0) : 0) + rows * (ROW + GAP) + 16 + 6;
		x0 = (width - wide) / 2;
		y0 = height - high - 10;
		int y = y0 + 11;
		if (i.controls) {
			addRenderableWidget(new Line(left, y, room));
			y += 24;
			transport(left, y, room);
			y += tight(room) ? 57 : 32;
		}
		for (int n = 0; n < cameras; n++) {
			int x = left + n % columns * (each + GAP), cy = y + n / columns * (ROW + GAP);
			if (n < 2) {
				boolean free = n == 0;
				Flat flat = addRenderableWidget(Flat.builder(free ? "Fly around" : "Auto camera", b -> MatchpointClient.send("look", free ? "free" : "director")).bounds(x, cy, each, ROW)
					.icon(free ? Glyph.WIND : Glyph.VIDEO).tip(free ? null : "Follows the action").build());
				flat.chosen = i.camera.equals(free ? "FREE" : "DIRECTOR");
				continue;
			}
			ReplayInfo.Who who = i.players.get(n - 2);
			Head head = addRenderableWidget(new Head(who, each, who.id.equals(i.whom)));
			head.setX(x);
			head.setY(cy);
		}
		y += rows * (ROW + GAP);
		addRenderableWidget(new Still.Words(left, y, room, 10, Component.literal("Click a player to follow them. Right-click to see through their eyes."), Look.QUIET).type(Type.SMALL));
	}

	/** Not enough room for everything next to each other. */
	private static boolean tight(int room) {
		return room < 520;
	}

	/** Like on any video player: the big button in the middle, back on its left, and on on its right. */
	private void transport(int x, int y, int room) {
		ReplayInfo i = info();
		int middle = x + room / 2;
		pause = addRenderableWidget(Flat.builder("Pause", b -> press("pause")).bounds(middle - 15, y - 3, 30, 26).alone().tone(Look.accent()).main().icon(Glyph.PAUSE).tip("Enter").build());
		label();
		record Button(String label, String what, String icon) {
		}
		List<Button> before = List.of(new Button("Slower", "slower", Glyph.MINUS), new Button("-10 s", "back", Glyph.REWIND), new Button("Last kill", "lastko", Glyph.SKIP_BACK)),
			after = List.of(new Button("Faster", "faster", Glyph.PLUS), new Button("+10 s", "forward", Glyph.FAST_FORWARD), new Button("Next kill", "nextko", Glyph.SKIP_FORWARD));
		for (int n = 0; n < 3; n++) {
			Button b = before.get(n), a = after.get(n);
			addRenderableWidget(Flat.builder(b.label, f -> press(b.what)).bounds(middle - 15 - (n + 1) * 27, y, 24, 20).icon(b.icon).alone().quiet().tip(b.label).build());
			addRenderableWidget(Flat.builder(a.label, f -> press(a.what)).bounds(middle + 18 + n * 27, y, 24, 20).icon(a.icon).alone().quiet().tip(a.label).build());
		}
		// What to watch on the left, and what to do with it on the right.
		boolean many = i.rounds.size() > 1, tight = tight(room);
		if (tight) y += 27;
		int side = tight ? room - 62 - (many ? 3 : 2) * (24 + GAP) - GAP : room / 2 - 100, at = x, list = many ? 66 : 0;
		if (many) {
			addRenderableWidget(Flat.builder("Round...", f -> rounds()).bounds(at, y, list, 20).icon(Glyph.LIST).build());
			at += list + GAP;
		}
		addRenderableWidget(Flat.builder(x + side - at < Type.STRONG.width("Best moments") + 7 ? "Best" : many ? "Best moments" : "Best moment", f -> {
			press("best");
			onClose();
		}).bounds(at, y, x + side - at, 20).icon(x + side - at < 92 ? null : Glyph.STAR).tone(Look.GOLD).tip("The best kills, in slow motion").build());
		List<Flat> right = new ArrayList<>();
		right.add(Flat.builder("Hearts", f -> press("hearts")).icon(Glyph.HEART).tip("Hearts next to every name").alone().build());
		right.add(Flat.builder(many ? "Save round" : "Save it", f -> press("saveround")).icon(Glyph.SAVE).tip(many ? "Save this round" : "Save it").alone().build());
		if (many) right.add(Flat.builder("Save match", f -> press("savematch")).icon(Glyph.FILM).tip("Save the whole match").alone().build());
		int end = x + room - 62;
		addRenderableWidget(Flat.builder("Stop", f -> {
			press("stop");
			onClose();
		}).bounds(end, y, 62, 20).icon(Glyph.SQUARE).tone(Look.BAD).build());
		for (int n = 0; n < right.size(); n++) {
			Flat flat = addRenderableWidget(right.get(right.size() - 1 - n));
			flat.setWidth(24);
			flat.place(end - (n + 1) * (24 + GAP), y);
		}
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
		if (info() != null) Look.window(g, x0, y0, wide, high, 0.9f);
	}

	/** The picture goes on behind it, without a blur or a shadow over it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// The same keys that work without this open.
		if (info() != null && info().controls && !event.hasShiftDown()) {
			String what = event.isConfirmation() ? "pause" : event.isLeft() ? "back5" : event.isRight() ? "forward5" : event.isUp() ? "faster" : event.isDown() ? "slower" : null;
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
		boolean takes(int button) {
			return button == LEFT || button == RIGHT;
		}

		@Override
		void press(int button) {
			MatchpointClient.send("look", (button == RIGHT ? "eyes:" : "follow:") + who.id);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float on = lit.to(chosen ? 1 : 0), middle = getY() + height / 2f;
			Draw.round(g, getX(), getY(), width, height, 5, Look.mix(active ? Look.mix(Look.CARD, Look.CARD_OVER, over) : Look.DEEP, Look.mix(Look.CARD, Look.accent(), 0.32f), on));
			if (on > 0) Draw.ring(g, getX(), getY(), width, height, 5, Look.fade(Look.accent(), on));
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
