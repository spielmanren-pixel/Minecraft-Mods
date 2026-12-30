package dev.matchpoint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen of its own for one thing, in a window over the panel. Closing it goes back to where you were. */
abstract class Sheet extends Stage {
	static final int BAR = 36;
	/** The window, and the room in it. */
	int x0, y0, wide, high, left, top, room, tall;

	Sheet(Screen parent, String title) {
		super(parent, Component.literal(title));
	}

	int most() {
		return 440;
	}

	int highest() {
		return 420;
	}

	/** What's under the name, in a few words, or null. */
	String about() {
		return null;
	}

	/** How much room there is at the bottom for buttons. */
	int bar() {
		return BAR;
	}

	abstract void fill();

	@Override
	void build() {
		// On a small window there's no room to waste around it, and what it's about goes next to its name.
		boolean small = height < 270;
		int around = small ? 8 : 24;
		wide = Math.min(width - around, most());
		high = Math.min(height - around, highest());
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		left = x0 + 14;
		room = wide - 28;
		boolean under = about() != null && !small;
		top = y0 + (under ? 46 : 34);
		tall = y0 + high - bar() - 4 - top;
		addRenderableWidget(new Still.Words(left, y0 + 10, room - 24, 18, title, Look.TEXT).type(Type.HEAD.width(title) <= room - 24 ? Type.HEAD : Type.TITLE));
		if (under) addRenderableWidget(new Still.Words(left, y0 + 29, room, 10, Component.literal(about()), Look.QUIET).type(Type.SMALL));
		else if (about() != null) {
			int after = (int) Type.HEAD.width(title) + 10;
			if (Type.SMALL.width(about()) <= room - after - 24) addRenderableWidget(new Still.Words(left + after, y0 + 14, room - after - 24, 10, Component.literal(about()), Look.QUIET).type(Type.SMALL));
		}
		addRenderableWidget(Flat.builder("Close", b -> onClose()).bounds(x0 + wide - 32, y0 + 10, 20, 20).icon(Glyph.X).alone().quiet().tip("Back (Esc)").build());
		fill();
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		Look.window(g, x0, y0, wide, high);
		Draw.only(g, x0 + 1, y0 + 1, wide - 2, high - 2);
		Draw.glow(g, x0 + wide * 0.3f, y0 - 8, wide * 0.45f, 70, Look.fade(Look.accent(), 0.09f));
		g.disableScissor();
	}

	/** A button in the bar at the bottom, counted from the right. */
	Flat bar(String label, int fromRight, int each, String help, Flat.OnPress press) {
		return addRenderableWidget(Flat.builder(label, press).bounds(x0 + wide - 12 - each - fromRight * (each + 5), y0 + high - BAR + 6, each, 22).tip(help).build());
	}
}
