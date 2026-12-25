package io.github.somethingsoff.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A page that scrolls, made of rows whose parts share the width. That way it fits any size of window. */
final class Rows extends ContainerObjectSelectionList<Rows.Row> {
	Rows(Minecraft mc, int width, int height, int y) {
		super(mc, width, height, y, 22);
	}

	@Override
	public int getRowWidth() {
		return Math.min(width - 24, 460);
	}

	Row row() {
		return row(22);
	}

	Row row(int height) {
		Row row = new Row();
		addEntry(row, height);
		return row;
	}

	void title(String text) {
		row(16).add(1, new Words(() -> text, Look.YOLK));
	}

	void note(String text) {
		row(14).add(1, new Words(() -> text, Look.DIM));
	}

	/** Buttons in a grid, {@code across} to a row. */
	void grid(int across, List<Press> buttons) {
		Row row = null;
		for (int i = 0; i < buttons.size(); i++) {
			row = i % across == 0 ? row(20) : row;
			row.add(1, buttons.get(i));
		}
		for (int i = buttons.size(); row != null && i % across != 0; i++) {
			row.add(1, new Words(() -> "", 0));
		}
	}

	static final class Row extends Entry<Row> {
		private final List<AbstractWidget> parts = new ArrayList<>();
		private final List<Float> shares = new ArrayList<>();

		Row add(float share, AbstractWidget part) {
			parts.add(part);
			shares.add(share);
			return this;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor g, boolean hovered) {
			float all = 0;
			for (float share : shares) {
				all += share;
			}
			float x = getContentX();
			int space = getContentWidth() - 3 * (parts.size() - 1);
			for (int i = 0; i < parts.size(); i++) {
				float wide = space * shares.get(i) / all;
				parts.get(i).setRectangle(Math.round(x + wide) - Math.round(x), getContentHeight(), Math.round(x), getContentY());
				parts.get(i).extractRenderState(g);
				x += wide + 3;
			}
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return parts;
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return parts;
		}
	}

	/** Plain words, with an optional second line underneath and a face beside them. */
	static final class Words extends AbstractWidget {
		private final Supplier<String> words;
		private final int colour;
		private Supplier<String> under;
		private java.util.UUID face;

		Words(Supplier<String> words, int colour) {
			super(0, 0, 10, 10, Component.literal(words.get()));
			this.words = words;
			this.colour = colour;
			active = false;
		}

		Words under(Supplier<String> under) {
			this.under = under;
			return this;
		}

		Words face(java.util.UUID face) {
			this.face = face;
			return this;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Font font = Minecraft.getInstance().font;
			int left = getX() + 2;
			if (face != null) {
				Faces.draw(g, face, left, getY() + (height - 16) / 2, 16);
				left += 20;
			}
			int space = getRight() - left;
			int middle = getY() + (height - 8) / 2;
			g.text(font, Look.cut(font, words.get(), space), left, under == null ? middle : middle - 5, colour);
			if (under != null) {
				g.text(font, Look.cut(font, under.get(), space), left, middle + 5, Look.DIM);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
