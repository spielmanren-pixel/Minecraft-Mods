package dev.matchpoint.client;

import dev.matchpoint.Sneaky;
import dev.matchpoint.State;
import dev.matchpoint.Trolls;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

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
		return MatchpointClient.state.allowed + targets().stream().map(p -> p.sneaky.toString()).toList().toString();
	}

	/** Who the slow-burn switches are for. */
	private List<State.PlayerInfo> targets() {
		return MatchpointClient.state.players.stream().filter(p -> player == null ? !p.owner : p.id().equals(player)).toList();
	}

	@Override
	void build(Rows rows) {
		rows.note("Nothing here hurts anyone or breaks anything, and it all goes back to normal by itself." + (player == null ? " Everyone but you gets it." : ""));
		rows.label("Slow burn: on until you turn it off");
		rows.note("Small things now and then, so it takes a while to notice. Turning one off puts everything back.");
		List<State.PlayerInfo> who = targets();
		for (Sneaky.Troll troll : Sneaky.ALL) {
			boolean on = !who.isEmpty() && who.stream().allMatch(p -> p.sneaky.contains(troll.key()));
			Component label = Component.literal(troll.name() + ": ").append(Component.literal(on ? "On" : "Off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			rows.half(Button.builder(label, b -> MatchpointScreen.power("sneaky", player, troll.key())).width(HALF).tooltip(MatchpointScreen.tooltip(troll.help())).build());
		}
		for (String group : Trolls.GROUPS) {
			rows.label(group + ": right away");
			for (Trolls.Troll troll : Trolls.ALL) if (troll.group().equals(group)) rows.small(power(troll.name(), troll.help(), "troll", player, troll.key()));
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(back);
	}
}
