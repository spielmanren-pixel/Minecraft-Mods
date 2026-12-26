package dev.onebrain.client;

import dev.onebrain.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Your role, the clock and who has what, in the corner. Only for people with the mod; everyone else gets a line of text. */
final class RoleDisplay {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFB0B0B0;
	private static String time = "";

	private record Line(String text, int color) {
	}

	private RoleDisplay() {
	}

	static void time(String text) {
		time = text;
	}

	static void draw(GuiGraphicsExtractor g) {
		Net.State state = Controls.state();
		if (!state.on()) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int color = 0xFF000000 | state.color();
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(state.role(), color));
		// One control to a line, so it can be read at a glance.
		for (String control : state.controls().split(", ")) {
			if (!control.isEmpty()) {
				lines.add(new Line("  " + control, WHITE));
			}
		}
		lines.add(new Line(time, 0xFFFFE066));
		for (String other : state.others().split("\n")) {
			if (!other.isEmpty()) {
				lines.add(new Line(other, GRAY));
			}
		}
		int width = 0;
		for (Line line : lines) {
			width = Math.max(width, font.width(line.text));
		}
		int height = lines.size() * 10 + 6;
		g.fill(4, 4, width + 14, height + 4, 0x90000000);
		g.fill(4, 4, 6, height + 4, color);
		int y = 8;
		for (Line line : lines) {
			g.text(font, line.text, 10, y, line.color);
			y += 10;
		}
	}
}
