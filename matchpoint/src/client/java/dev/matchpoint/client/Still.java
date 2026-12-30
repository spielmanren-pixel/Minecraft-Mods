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
		private Type type = Type.BODY;

		Words(int x, int y, int width, int height, Component text, int color) {
			super(width, height, text);
			setX(x);
			setY(y);
			this.color = color;
		}

		Words type(Type type) {
			this.type = type;
			return this;
		}

		/** As wide as the words really are, at most as wide as it is. */
		int needs() {
			return (int) Math.min(width, Math.ceil(type.width(getMessage())));
		}

		private String tip;

		/** What to say about it when the mouse stays on it, or null. */
		void tip(String text) {
			tip = text;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			if (tip != null && isHovered()) Stage.tip(this, tip);
			var own = getMessage().getStyle().getColor();
			int shade = own == null ? color : own.getValue() | 0xFF000000;
			float tall = type.size + 1.5f;
			if (height < tall * 2 - 2 || type.width(getMessage()) <= width) {
				type.left(g, getMessage(), getX(), getY() + height / 2f, width, shade);
				return;
			}
			List<FormattedCharSequence> lines = type.lines(getMessage(), width);
			int n = Math.min(2, lines.size());
			if (n < lines.size() && Type.missed != null) Type.missed.accept(getMessage().getString());
			for (int i = 0; i < n; i++) type.at(g, lines.get(i), getX(), getY() + height / 2f + type.caps() / 2 + (i - (n - 1) / 2f) * tall, shade);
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

	/** The name of a part of a page. */
	static final class Heading extends Still {
		Heading(int width, String text) {
			super(width, 19, Component.literal(text));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Type.TITLE.at(g, getMessage(), getX() + 1, getBottom() - 4, Look.TEXT);
		}
	}

	/** A few quiet lines that explain something. */
	static final class Note extends Still {
		private final List<FormattedCharSequence> lines;

		Note(int width, Component text) {
			super(width, 0, text);
			lines = Type.BODY.lines(text, width - 2);
			height = lines.size() * 11 + 3;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			for (int i = 0; i < lines.size(); i++) Type.BODY.at(g, lines.get(i), getX() + 1, getY() + 8.5f + i * 11, Look.QUIET);
		}
	}
}
