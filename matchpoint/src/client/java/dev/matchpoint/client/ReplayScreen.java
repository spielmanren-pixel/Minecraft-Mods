package dev.matchpoint.client;

import dev.matchpoint.ReplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The controls of a replay, under the picture, which keeps playing. Friends get their own cameras here. */
final class ReplayScreen extends Screen {
	private static final int ROW = 20, GAP = 4;
	private String shape = "";
	private Flat pause;

	ReplayScreen() {
		super(Component.literal("Replay"));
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
		pause.icon(info().paused ? "lime_dye" : "clock");
	}

	@Override
	protected void init() {
		if (info() == null) return;
		ReplayInfo i = info();
		shape = shape();
		pause = null;
		int wide = Math.min(width - 12, 460), left = (width - wide) / 2, room = wide - 16;
		int each = 84, columns = Math.max(1, (room + GAP) / (each + GAP)), cameras = i.players.size() + 2, rows = (cameras + columns - 1) / columns;
		each = (room - GAP * (columns - 1)) / columns;
		int high = 10 + (i.controls ? 22 + (ROW + GAP) * 2 : 0) + 12 + rows * (ROW + GAP) + 4, top = height - high - 6;
		addRenderableWidget(new Look.Window(left, top, wide, high, 0, 0));
		int y = top + 8;
		if (i.controls) {
			addRenderableWidget(new Line(left + 8, y, room));
			y += 22;
			y = row(left + 8, y, room, new String[][] {{"Last knock-out", "lastko", "A few seconds before the last time someone went down."}, {"-10 s", "back", null}, {"Slower", "slower", null}, {"Pause", "pause", null}, {"Faster", "faster", null}, {"+10 s", "forward", null},
				{"Next knock-out", "nextko", "A few seconds before the next time someone goes down."}});
			y = row(left + 8, y, room, i.rounds.size() > 1
				? new String[][] {{"Round...", "rounds", null}, {"Best moments", "best", "The three best kills of the match, in slow motion."}, {"Keep round", "saveround", "Saves just this round for good."}, {"Keep match", "savematch", "Saves every round for good."}, {"Hearts", "hearts", "Hearts next to everyone's name, or not."}, {"Stop", "stop", "Everyone goes back to where they were."}}
				: new String[][] {{"Best moment", "best", "The best kills, in slow motion."}, {"Keep it", "saveround", "Saves this round for good."}, {"Hearts", "hearts", "Hearts next to everyone's name, or not."}, {"Stop", "stop", "Everyone goes back to where they were."}});
		}
		addRenderableWidget(new Still.Words(left + 8, y, room, 9, Component.literal("Your camera. Right-click someone to see through their eyes. Sneak to fly again."), Look.QUIET));
		y += 12;
		for (int n = 0; n < cameras; n++) {
			int x = left + 8 + n % columns * (each + GAP), cy = y + n / columns * (ROW + GAP);
			if (n < 2) {
				boolean free = n == 0;
				Flat flat = addRenderableWidget(Flat.builder(Component.literal(free ? "Fly around" : "Director"), b -> MatchpointClient.send("look", free ? "free" : "director")).bounds(x, cy, each, ROW)
					.tooltip(MatchpointScreen.tooltip(free ? "Look around freely, the way you normally watch." : "Always looks at the best part, and knows what's coming.")).build());
				flat.chosen = i.camera.equals(free ? "FREE" : "DIRECTOR");
				continue;
			}
			ReplayInfo.Who who = i.players.get(n - 2);
			Head head = addRenderableWidget(new Head(who, each, who.id.equals(i.whom)));
			head.setX(x);
			head.setY(cy);
		}
	}

	private int row(int x, int y, int room, String[][] buttons) {
		int total = 0;
		int[] wide = new int[buttons.length];
		for (int n = 0; n < buttons.length; n++) total += wide[n] = font.width(buttons[n][0]) + 14;
		double more = Math.max(-6, (room - GAP * (buttons.length - 1) - total) / (double) buttons.length);
		double at = x;
		for (int n = 0; n < buttons.length; n++) {
			String what = buttons[n][1];
			int from = (int) Math.round(at), to = (int) Math.round(at + wide[n] + more);
			Flat flat = Flat.builder(Component.literal(buttons[n][0]), b -> {
				if (what.equals("rounds")) rounds();
				else press(what);
				if (what.equals("stop") || what.equals("best")) onClose();
			}).bounds(from, y, to - from, ROW).tooltip(MatchpointScreen.tooltip(buttons[n][2])).tone(what.equals("stop") ? Look.BAD : what.equals("best") ? Look.GOLD : what.equals("pause") ? Look.GOOD : 0).build();
			addRenderableWidget(flat);
			if (what.equals("pause")) {
				pause = flat;
				label();
			}
			at += wide[n] + more + GAP;
		}
		return y + ROW + GAP;
	}

	private void rounds() {
		java.util.List<Integer> all = java.util.stream.IntStream.range(0, info().rounds.size()).boxed().toList();
		java.util.List<String> names = java.util.List.copyOf(info().rounds);
		minecraft.gui.setScreen(new ChoiceScreen<>(null, "Which round?", all, info().round, names::get, n -> "", n -> {
			press("round:" + n);
			minecraft.gui.setScreen(new ReplayScreen());
		}));
	}

	/** The picture goes on behind it, without a blur or a shadow over it. The game calls one of these two. */
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Someone to follow. */
	private static final class Head extends Piece {
		private final ReplayInfo.Who who;
		private final boolean chosen;

		Head(ReplayInfo.Who who, int width, boolean chosen) {
			super(width, ROW, Component.literal(who.name));
			this.who = who;
			this.chosen = chosen;
			active = who.here;
			tip(who.here ? "Click to follow " + who.name + ". Right-click to see through their eyes." : who.name + " isn't in the picture right now.");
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
			Look.box(g, getX(), getY(), width, height, chosen ? Look.CARD_OVER : Look.mix(Look.CARD, Look.CARD_OVER, over), chosen ? Look.GOOD : Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			g.fakeItem(Look.picture("player_head"), getX() + 2, getY() + 2);
			Look.text(g, getMessage(), getX() + 21, getY() + 6, width - 25, active ? Look.TEXT : Look.FAINT);
		}
	}

	/** Click or drag to any moment. */
	private static final class Line extends AbstractWidget {
		private boolean dragging;
		private double wanted;
		private long sent;

		Line(int x, int y, int width) {
			super(x, y, width, 16, Component.literal("Time line"));
		}

		private void to(double mouse) {
			wanted = Math.clamp((mouse - getX() - 41) / (width - 82), 0, 1) * info().length;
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
			String left = ReplayHud.clock(at), end = ReplayHud.clock(info().length);
			Look.text(g, left, getX(), getY() + 4, 38, Look.TEXT);
			Look.text(g, end, getRight() - Look.font().width(end), getY() + 4, 38, Look.QUIET);
			ReplayHud.line(g, getX() + 40, getY() + 4, width - 80, 8, at);
			if (isHovered() && !dragging) {
				double there = Math.clamp((g.mouseX() - getX() - 41.0) / (width - 82), 0, 1) * info().length;
				setTooltip(MatchpointScreen.tooltip(ReplayHud.clock(there)));
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
