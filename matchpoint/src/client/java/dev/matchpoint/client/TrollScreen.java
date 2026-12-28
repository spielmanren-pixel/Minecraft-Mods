package dev.matchpoint.client;

import dev.matchpoint.Trolls;
import net.minecraft.client.gui.screens.Screen;

/** Harmless pranks on one player, or on everyone but the owner. */
final class TrollScreen extends PowersScreen {
	private final Screen back;
	private final String player;

	TrollScreen(MatchpointScreen parent, Screen back, String player, String who) {
		super(parent, "Troll " + who);
		this.back = back;
		this.player = player;
	}

	@Override
	String showing() {
		return String.valueOf(MatchpointClient.state.allowed);
	}

	@Override
	void build(Rows rows) {
		rows.note("Nothing here hurts anyone or breaks anything, and it all goes back to normal by itself." + (player == null ? " Everyone but you gets it." : ""));
		for (String group : Trolls.GROUPS) {
			rows.label(group);
			for (Trolls.Troll troll : Trolls.ALL) if (troll.group().equals(group)) rows.small(power(troll.name(), troll.help(), "troll", player, troll.key()));
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(back);
	}
}
