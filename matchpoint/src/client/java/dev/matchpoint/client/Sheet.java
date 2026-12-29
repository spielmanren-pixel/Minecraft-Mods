package dev.matchpoint.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen of its own for one thing, in a window that looks like the panel's. Closing it goes back to where you were. */
abstract class Sheet extends Screen {
	static final int BAR = 32;
	final Screen parent;
	/** The window, and the room in it. */
	int x0, y0, wide, high, left, top, room, tall;

	Sheet(Screen parent, String title) {
		super(Component.literal(title));
		this.parent = parent;
	}

	int most() {
		return 420;
	}

	/** What's under the name, in a few words, or null. */
	String about() {
		return null;
	}

	abstract void build();

	@Override
	protected void init() {
		wide = Math.min(width - 12, most());
		high = Math.min(height - 12, 500);
		x0 = (width - wide) / 2;
		y0 = (height - high) / 2;
		left = x0 + 10;
		room = wide - 20;
		top = y0 + (about() == null ? 24 : 34);
		tall = y0 + high - BAR - 5 - top;
		addRenderableWidget(new Look.Window(x0, y0, wide, high, 0, BAR));
		addRenderableWidget(new Still.Words(left, y0 + 8, room, 9, title.copy().withStyle(ChatFormatting.BOLD), Look.TEXT));
		if (about() != null) addRenderableWidget(new Still.Words(left, y0 + 20, room, 9, Component.literal(about()), Look.QUIET));
		build();
	}

	/** A button in the bar at the bottom, counted from the right. */
	Flat bar(String label, int fromRight, int each, String help, Flat.OnPress press) {
		return addRenderableWidget(Flat.builder(Component.literal(label), press).bounds(x0 + wide - 8 - each - fromRight * (each + 4), y0 + high - BAR + 6, each, 20).tooltip(MatchpointScreen.tooltip(help)).build());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
