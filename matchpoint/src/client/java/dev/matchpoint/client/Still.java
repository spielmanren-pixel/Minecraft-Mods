package dev.matchpoint.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Something that's only there to be read. */
abstract class Still extends AbstractWidget {
	Still(int width, int height, Component text) {
		super(0, 0, width, height, text);
		active = false;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}

	/** Text on one line, or on two when there's room for that. */
	static final class Words extends Still {
		private final int color;

		Words(int x, int y, int width, int height, Component text, int color) {
			super(width, height, text);
			setX(x);
			setY(y);
			this.color = color;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			var own = getMessage().getStyle().getColor();
			int shade = own == null ? color : own.getValue() | 0xFF000000;
			if (height < 18 || Look.font().width(getMessage()) <= width) {
				Look.text(g, getMessage(), getX(), getY() + (height - 9) / 2, width, shade);
				return;
			}
			List<FormattedCharSequence> lines = Look.font().split(getMessage(), width);
			for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(Look.font(), lines.get(i), getX(), getY() + i * 10 - 1, shade, false);
		}
	}

	/** Nothing, where nothing goes. */
	static final class Gap extends Still {
		Gap(int width, int height) {
			super(width, height, Component.empty());
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
		}
	}

	/** The name of a part of a page, with a line after it. */
	static final class Heading extends Still {
		Heading(int width, String text) {
			super(width, 14, Component.literal(text));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			g.text(Look.font(), getMessage().getVisualOrderText(), getX() + 1, getY() + 5, Look.ACCENT, false);
			int from = getX() + 7 + Look.font().width(getMessage());
			if (from < getRight()) g.fill(from, getY() + 9, getRight(), getY() + 10, Look.EDGE);
		}
	}
}
