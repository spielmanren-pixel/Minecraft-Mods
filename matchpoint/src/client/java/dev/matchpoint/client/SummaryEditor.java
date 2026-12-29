package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** What the summaries show, and in which order, with a small picture of the result beside it. */
final class SummaryEditor extends Sheet {
	/** After a match, or after a round. */
	private boolean whole;
	/** The one that's open behind this, or null for a made-up one. */
	private final RecapInfo real;
	private final Runnable after;
	private double scrolled;
	private ScrollableLayout scroll;
	private Preview preview;
	private boolean changed;

	SummaryEditor(Screen parent, boolean whole, RecapInfo real, Runnable after) {
		super(parent, "What the summaries show");
		this.whole = whole;
		this.real = real;
		this.after = after;
	}

	@Override
	int most() {
		return 620;
	}

	@Override
	String about() {
		return "Click to turn something on or off. The arrows move it up or down.";
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private List<Recap.Part> parts() {
		return whole ? s().matchParts : s().roundParts;
	}

	@Override
	void build() {
		boolean beside = room >= 380;
		int list = beside ? Math.min(250, room / 2) : room, half = (list - 4) / 2;
		Flat round = addRenderableWidget(Flat.builder(Component.literal("After a round"), b -> show(false)).bounds(left, top, half, 18).icon("paper").build());
		Flat match = addRenderableWidget(Flat.builder(Component.literal("After a match"), b -> show(true)).bounds(left + half + 4, top, half, 18).icon("golden_helmet").build());
		round.chosen = !whole;
		match.chosen = whole;
		int inner = list - 8;
		LinearLayout rows = LinearLayout.vertical().spacing(2);
		rows.addChild(new Still.Heading(inner, "What's on it"));
		List<Recap.Part> all = new ArrayList<>(parts());
		for (Recap.Part part : Recap.Part.values()) if (part.fits(whole) && !all.contains(part)) all.add(part);
		for (Recap.Part part : all) rows.addChild(new Row<>(inner, this::parts, part, part.label, part.icon, part.help));
		rows.addChild(new Still.Heading(inner, "Everyone's numbers"));
		List<Recap.Column> columns = new ArrayList<>(s().summaryColumns);
		for (Recap.Column column : Recap.Column.values()) if (!columns.contains(column)) columns.add(column);
		for (Recap.Column column : columns) rows.addChild(new Row<>(inner, () -> s().summaryColumns, column, column.label, column.icon, column.help));
		scroll = new ScrollableLayout(minecraft, rows, tall - 22);
		scroll.arrangeElements();
		scroll.setPosition(left, top + 22);
		scroll.arrangeElements();
		scroll.visitWidgets(this::addRenderableWidget);
		scroll.setScrollAmount(scrolled);
		preview = null;
		if (beside) {
			preview = new Preview(room - list - 10, tall);
			preview.setPosition(left + list + 10, top);
			addRenderableWidget(preview);
		}
		bar("Done", 0, 84, "Everything here is saved right away.", b -> onClose());
		bar("Back to how it was", 1, 116, "What's on this page, the order and the numbers, as they were when you got the mod.", b -> {
			Settings start = new Settings();
			if (whole) s().matchParts = start.matchParts;
			else s().roundParts = start.roundParts;
			s().summaryColumns = start.summaryColumns;
			redo();
		});
		bar("All of it", 2, 64, "Turns everything on.", b -> {
			for (Recap.Part part : Recap.Part.values()) if (part.fits(whole) && !parts().contains(part)) parts().add(part);
			for (Recap.Column column : Recap.Column.values()) if (!s().summaryColumns.contains(column)) s().summaryColumns.add(column);
			redo();
		});
	}

	private void show(boolean match) {
		if (whole == match) return;
		whole = match;
		scrolled = 0;
		rebuildWidgets();
	}

	private void redo() {
		changed = true;
		scrolled = scroll.getScrollAmount();
		MatchpointClient.saveSettings();
		rebuildWidgets();
	}

	@Override
	public void onClose() {
		if (changed) MatchpointClient.sync();
		super.onClose();
		if (changed && after != null) after.run();
	}

	/** One thing that can be on it: on or off, and up or down. */
	private final class Row<T> extends Piece {
		/** Asked for each time, because the settings are new ones whenever the server sends them. */
		private final Supplier<List<T>> on;
		private final T what;
		private final String label;
		private final ItemStack icon;

		Row(int width, Supplier<List<T>> on, T what, String label, String icon, String help) {
			super(width, 20, Component.literal(label + ": " + (on.get().contains(what) ? "on" : "off")));
			this.on = on;
			this.what = what;
			this.label = label;
			this.icon = Look.picture(icon);
			tip(label + "\n\n" + help);
		}

		/** -1 on the arrow up, 1 on the one down, or 0. */
		private int arrow(double x) {
			return !on.get().contains(what) || x < getRight() - 34 ? 0 : x < getRight() - 18 ? -1 : 1;
		}

		private boolean canMove(int by) {
			List<T> all = on.get();
			int from = all.indexOf(what), to = from + by;
			return from >= 0 && to >= 0 && to < all.size();
		}

		private void move(int by) {
			List<T> all = on.get();
			if (canMove(by)) java.util.Collections.swap(all, all.indexOf(what), all.indexOf(what) + by);
			redo();
		}

		@Override
		boolean takes(int button) {
			return button == LEFT || button == RIGHT && canMove(-1);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (isMouseOver(event.x(), event.y()) && event.button() == LEFT && arrow(event.x()) != 0) {
				playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());
				move(arrow(event.x()));
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		void press(int button) {
			if (button == RIGHT) {
				move(-1);
				return;
			}
			if (!on.get().remove(what)) on.get().add(what);
			redo();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean lit = on.get().contains(what);
			Look.box(g, getX(), getY(), width, height, Look.mix(lit ? Look.CARD : 0xFF151C29, Look.CARD_OVER, over), Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			g.fill(getX() + 6, getY() + 7, getX() + 12, getY() + 13, lit ? Look.GOOD : 0xFF38445B);
			g.fakeItem(icon, getX() + 17, getY() + 2);
			if (!lit) g.fill(getX() + 17, getY() + 2, getX() + 33, getY() + 18, 0x90151C29);
			Look.text(g, label, getX() + 38, getY() + 6, width - 76, lit ? Look.TEXT : Look.QUIET);
			if (!lit) return;
			int under = isHovered() ? arrow(g.mouseX()) : 0;
			g.text(Look.font(), "\u25B2", getRight() - 30, getY() + 6, !canMove(-1) ? 0xFF2F3B52 : under < 0 ? Look.ACCENT : Look.QUIET, false);
			g.text(Look.font(), "\u25BC", getRight() - 14, getY() + 6, !canMove(1) ? 0xFF2F3B52 : under > 0 ? Look.ACCENT : Look.QUIET, false);
		}
	}

	/** The page as it will look, half as big. */
	private final class Preview extends Still {
		private static final float SIZE = 0.5f;
		private final List<Piece> pieces = new ArrayList<>();
		private final String title;

		Preview(int width, int height) {
			super(width, height, Component.literal("How it will look"));
			RecapInfo info = new RecapInfo();
			boolean mine = real != null && real.recap.whole == whole;
			info.recap = mine ? real.recap : Recap.example(whole);
			info.me = mine ? real.me : info.recap.people.getFirst().id;
			info.awards = mine ? real.awards : Recap.awards(info.recap, s().summaryAwards, s().sillyAwards, s().awardForAll);
			info.parts = parts();
			info.columns = s().summaryColumns;
			title = info.recap.title;
			SummaryParts parts = new SummaryParts(info, 0, false);
			int room = Math.round((width - 12) / SIZE), narrow = Math.min(210, room * 2 / 5), broad = room - narrow - 8, left = 0, right = 0;
			for (Recap.Part part : info.parts) {
				boolean aside = !part.wide;
				for (Piece piece : parts.build(part, aside ? narrow : broad)) {
					piece.setPosition(aside ? broad + 8 : 0, aside ? right : left);
					if (aside) right += piece.getHeight() + 2;
					else left += piece.getHeight() + 2;
					pieces.add(piece);
				}
				if (aside) right += 5;
				else left += 5;
			}
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Look.box(g, getX(), getY(), width, height, 0xFF0F1520, Look.EDGE);
			Look.text(g, title, getX() + 6, getY() + 5, width - 12, Look.GOLD);
			g.enableScissor(getX() + 1, getY() + 16, getRight() - 1, getBottom() - 1);
			g.pose().pushMatrix();
			g.pose().translate(getX() + 6, getY() + 18);
			g.pose().scale(SIZE, SIZE);
			for (Piece piece : pieces) if (piece.getY() * SIZE < height) piece.paint(g, 0);
			g.pose().popMatrix();
			g.disableScissor();
		}
	}
}
