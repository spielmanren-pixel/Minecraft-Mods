package dev.matchpoint.client;

import net.minecraft.client.gui.screens.Screen;

/** What's in the panel's own settings, and screens a test wants to be on right away. */
public final class Knows {
	private Knows() {
	}

	/** The map that's chosen for the next game. */
	public static String map() {
		return MatchpointClient.settings().mapLabel();
	}

	public static Screen maps() {
		return new MapScreen(null, MatchpointClient::settings, place -> MatchpointClient.settings().place(place), () -> {
		});
	}

	/** How many players the panel knows of. */
	public static int people() {
		return MatchpointClient.state.players.size();
	}
}
