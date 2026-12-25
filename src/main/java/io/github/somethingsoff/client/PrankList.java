package io.github.somethingsoff.client;

import io.github.somethingsoff.Prank;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Every prank that matches the search. Click one to see it, double click to do it, click the star to keep it. */
final class PrankList extends ObjectSelectionList<PrankList.Line> {
	private static final int STAR = 16;
	private final PrankScreen screen;

	PrankList(PrankScreen screen, Minecraft mc, int width, int height, int y) {
		super(mc, width, height, y, 18);
		this.screen = screen;
	}

	void show(List<Prank> pranks) {
		replaceEntries(pranks.stream().map(Line::new).toList());
		setScrollAmount(0);
		children().stream().filter(l -> l.prank == PrankScreen.picked).findFirst().ifPresent(l -> {
			setSelected(l);
			centerScrollOn(l);
		});
	}

	@Override
	public int getRowWidth() {
		return width - 24;
	}

	@Override
	public void setSelected(Line line) {
		super.setSelected(line);
		if (line != null) {
			PrankScreen.picked = line.prank;
		}
	}

	final class Line extends ObjectSelectionList.Entry<Line> {
		private final Prank prank;

		private Line(Prank prank) {
			this.prank = prank;
		}

		@Override
		public Component getNarration() {
			return Component.literal("Level " + prank.level() + ", " + prank.text());
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
			if (!event.isLeftMouse()) {
				return false;
			}
			setSelected(this);
			if (event.x() > getContentRight() - STAR) {
				screen.star(prank);
			} else if (twice) {
				screen.perform(prank);
			}
			return true;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
			Font font = Minecraft.getInstance().font;
			int x = getContentX();
			int y = getContentY();
			g.fill(x, y, x + 14, y + 14, Look.level(prank.level()));
			g.text(font, "" + prank.level(), x + 5, y + 3, Look.WHITE);
			boolean starred = screen.state.stars().contains(prank.id());
			boolean banned = screen.state.banned().contains(prank.id());
			String kind = Look.name(prank.kind());
			int right = getContentRight() - STAR;
			if (starred || hovered) {
				g.text(font, starred ? "\u2605" : "\u2606", right + 5, y + 3, Look.YOLK);
			}
			int kindAt = right - font.width(kind) - 2;
			g.text(font, kind, kindAt, y + 3, Look.DIM);
			g.text(font, Look.cut(font, Look.sentence(prank.text()), kindAt - x - 24), x + 19, y + 3, banned ? 0xFF7A808A : Look.WHITE);
		}
	}
}
