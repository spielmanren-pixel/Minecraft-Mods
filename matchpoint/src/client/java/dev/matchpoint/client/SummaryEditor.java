package dev.matchpoint.client;

import dev.matchpoint.Recap;
import dev.matchpoint.RecapInfo;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private Scroller scroll;
	private Preview preview;
	private boolean changed;

	SummaryEditor(Screen parent, boolean whole, RecapInfo real, Runnable after) {
		super(parent, "What summaries show");
		this.whole = whole;
		this.real = real;
		this.after = after;
	}

	@Override
	int most() {
		return 700;
	}

	@Override
	String about() {
		return "Click to turn a part on or off. Move it with the arrows.";
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	private List<Recap.Part> parts() {
		return whole ? s().matchParts : s().roundParts;
	}

	@Override
	void fill() {
		boolean beside = room >= 380;
		int list = beside ? Math.min(270, room / 2) : room, half = (list - 5) / 2;
		Flat round = addRenderableWidget(Flat.builder(Component.literal("After a round"), b -> show(false)).bounds(left, top, half, 20).icon(Glyph.FLAG).build());
		Flat match = addRenderableWidget(Flat.builder(Component.literal("After a match"), b -> show(true)).bounds(left + half + 5, top, half, 20).icon(Glyph.TROPHY).build());
		round.chosen = !whole;
		match.chosen = whole;
		int inner = list - Scroller.BAR - 4;
		LinearLayout rows = LinearLayout.vertical().spacing(2);
		rows.addChild(new Still.Heading(inner, "What's on it"));
		List<Recap.Part> all = new ArrayList<>(parts());
		for (Recap.Part part : Recap.Part.values()) if (part.fits(whole) && !all.contains(part)) all.add(part);
		for (Recap.Part part : all) rows.addChild(new Row<>(inner, this::parts, part, part.label, part.icon));
		rows.addChild(new Still.Heading(inner, "Everyone's numbers"));
		List<Recap.Column> columns = new ArrayList<>(s().summaryColumns);
		for (Recap.Column column : Recap.Column.values()) if (!columns.contains(column)) columns.add(column);
		for (Recap.Column column : columns) rows.addChild(new Row<>(inner, () -> s().summaryColumns, column, column.label, column.icon));
		scroll = addRenderableWidget(new Scroller(rows, left, top + 23, list, tall - 23));
		scroll.jump(scrolled);
		preview = null;
		if (beside) {
			preview = new Preview(room - list - 12, tall);
			preview.setPosition(left + list + 12, top);
			addRenderableWidget(preview);
		}
		bar("Done", 0, 90, null, b -> onClose());
		bar("Undo changes", 1, 90, null, b -> {
			Settings start = new Settings();
			if (whole) s().matchParts = start.matchParts;
			else s().roundParts = start.roundParts;
			s().summaryColumns = start.summaryColumns;
			redo();
		});
		bar("Show all", 2, 90, null, b -> {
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
		/** It slides to its new place when it was moved. */
		private final Motion.Glide shows, at;

		Row(int width, Supplier<List<T>> on, T what, String label, String icon) {
			super(width, 24, Component.literal(label + ": " + (on.get().contains(what) ? "on" : "off")));
			this.on = on;
			this.what = what;
			this.label = label;
			this.icon = Look.picture(icon);
			shows = Motion.kept("part " + label, 0.16);
			at = Motion.kept("place " + label, 0.16);
		}

		/** -1 on the arrow up, 1 on the one down, or 0. */
		private int arrow(double x) {
			return !on.get().contains(what) || x < getRight() - 40 ? 0 : x < getRight() - 21 ? -1 : 1;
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
				Sounds.click();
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
			float seen = shows.to(lit ? 1 : 0), middle = getY() + height / 2f, y = at.to(getY());
			g.pose().pushMatrix();
			g.pose().translate(0, y - getY());
			Draw.round(g, getX(), getY(), width, height, 5, Look.mix(Look.mix(Look.DEEP, Look.CARD, seen), Look.CARD_OVER, over));
			Cell.Switch.pill(g, getX() + 7, middle - 6.5f, seen, over, true);
			Look.item(g, icon, getX() + 38, middle - 8, 1);
			if (seen < 1) Draw.rect(g, getX() + 37, middle - 9, 18, 18, Look.fade(Look.mix(Look.DEEP, Look.CARD_OVER, over), 0.6f * (1 - seen)));
			Type.STRONG.left(g, label, getX() + 60, middle, width - 104, Look.mix(Look.QUIET, Look.TEXT, seen));
			if (lit) {
				int under = isHovered() ? arrow(g.mouseX()) : 0;
				Type.TITLE.icon(g, Glyph.CHEVRON_UP, getRight() - 30, middle, !canMove(-1) ? 0xFF2F3B52 : under < 0 ? Look.accent() : Look.QUIET);
				Type.TITLE.icon(g, Glyph.CHEVRON_DOWN, getRight() - 12, middle, !canMove(1) ? 0xFF2F3B52 : under > 0 ? Look.accent() : Look.QUIET);
			}
			g.pose().popMatrix();
		}
	}

	/** The page as it will look, half as big. */
	private final class Preview extends Still {
		private static final float SIZE = 0.5f;
		private final List<Piece> pieces = new ArrayList<>();
		private final String title;

		Preview(int width, int height) {
			super(width, height, Component.literal("Preview"));
			RecapInfo info = new RecapInfo();
			boolean mine = real != null && real.recap.whole == whole;
			info.recap = mine ? real.recap : Recap.example(whole);
			info.me = mine ? real.me : info.recap.people.getFirst().id;
			info.awards = mine ? real.awards : Recap.awards(info.recap, s().summaryAwards, s().sillyAwards, s().awardForAll);
			info.parts = parts();
			info.columns = s().summaryColumns;
			title = info.recap.title;
			SummaryParts parts = new SummaryParts(info, -100, false);
			int room = Math.round((width - 16) / SIZE), narrow = Math.min(230, room * 2 / 5), broad = room - narrow - 8, left = 0, right = 0;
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
			Draw.round(g, getX(), getY(), width, height, 7, Look.DEEP);
			Type.TITLE.at(g, Type.TITLE.cut(title, width - 16), getX() + 9, getY() + 17, Look.GOLD);
			g.enableScissor(getX() + 1, getY() + 24, getRight() - 1, getBottom() - 1);
			g.pose().pushMatrix();
			g.pose().translate(getX() + 8, getY() + 25);
			g.pose().scale(SIZE, SIZE);
			for (Piece piece : pieces) if (piece.getY() * SIZE < height) piece.paint(g, 0);
			g.pose().popMatrix();
			g.disableScissor();
		}
	}
}
