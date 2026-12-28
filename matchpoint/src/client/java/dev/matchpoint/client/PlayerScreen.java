package dev.matchpoint.client;

import dev.matchpoint.Limit;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Everything the owner can do to one player, in small groups. */
final class PlayerScreen extends PowersScreen {
	private static final List<String> SIZES = List.of("Tiny", "Normal", "Giant");
	private final String id;
	private final String name;
	private static String typed = "";

	PlayerScreen(MatchpointScreen parent, State.PlayerInfo player) {
		super(parent, player.name());
		this.id = player.id();
		this.name = player.name();
	}

	/** Back and forth between players without going back to the list. */
	@Override
	protected void init() {
		super.init();
		List<State.PlayerInfo> all = MatchpointClient.state.players;
		int at = -1;
		for (int i = 0; i < all.size(); i++) if (all.get(i).id().equals(id)) at = i;
		if (all.size() < 2 || at < 0 || width < 420) return;
		State.PlayerInfo before = all.get((at - 1 + all.size()) % all.size()), after = all.get((at + 1) % all.size());
		addRenderableWidget(Button.builder(Component.literal("< " + before.name()), b -> minecraft.gui.setScreen(new PlayerScreen(parent, before)))
			.bounds(width / 2 - 79 - 154, height - 26, 75, 20).tooltip(MatchpointScreen.tooltip(before.name())).build());
		addRenderableWidget(Button.builder(Component.literal(after.name() + " >"), b -> minecraft.gui.setScreen(new PlayerScreen(parent, after)))
			.bounds(width / 2 - 79 - 75, height - 26, 75, 20).tooltip(MatchpointScreen.tooltip(after.name())).build());
	}

	/** One line about someone, for the list on the Owner tab. */
	static String line(State.PlayerInfo p) {
		List<String> parts = new ArrayList<>();
		parts.add(p.name() + (p.owner ? " (you)" : ""));
		if (!p.about.isEmpty()) parts.add(p.about);
		List<String> flags = new ArrayList<>();
		if (p.frozen) flags.add("frozen");
		if (p.safe) flags.add("protected");
		if (p.flying) flags.add("flying");
		if (p.size != 0) flags.add(p.size < 0 ? "tiny" : "giant");
		if (!p.limits.isEmpty()) flags.add(p.limits.size() == 1 ? "1 thing stopped" : p.limits.size() + " things stopped");
		if (!p.boosts.isEmpty()) flags.add(p.boosts.size() == 1 ? "1 boost" : p.boosts.size() + " boosts");
		if (p.watched) flags.add("you're watching");
		if (!flags.isEmpty()) parts.add(String.join(", ", flags));
		return String.join("  -  ", parts);
	}

	private State.PlayerInfo info() {
		return MatchpointClient.state.players.stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	@Override
	String showing() {
		State.PlayerInfo p = info();
		return (p == null ? "gone" : p + p.about) + MatchpointClient.state.phase + s().friendsMenu + s().mayChange(id) + s().mayStart(id);
	}

	@Override
	void build(Rows rows) {
		State.PlayerInfo p = info();
		if (p == null) {
			rows.note(name + " isn't here any more.");
			return;
		}
		boolean me = p.owner;
		rows.note(line(p));

		rows.label(me ? "Move" : "Move and hold");
		if (!me) {
			rows.small(power("Bring here", "Moves them to you.", "bring", id));
			rows.small(power("Go there", "Moves you to them.", "goto", id));
			rows.small(power("Swap with me", "You and they trade places.", "swapme", id));
			rows.small(power(p.frozen ? "Unfreeze" : "Freeze", "They can't move or do anything. Ends by itself after the round.", "freeze", id));
		}
		rows.small(power(p.flying ? "Stop flying" : "Let fly", "Fly by pressing jump twice, like in creative.", "fly", id));
		if (!me) rows.small(power(p.watched ? "Stop watching" : "Watch them", p.watched ? "Puts you back where you were." : "See through their eyes in spectator mode. Click again to come back.", "watch", id));

		rows.label("Help");
		rows.small(power("Heal", "Full health and food, and no bad effects.", "heal", id));
		rows.small(power(p.safe ? "Unprotect" : "Protect", "Nothing can hurt them, except falling out of the world.", "protect", id));
		boolean fight = MatchpointClient.state.phase == Phase.FIGHT;
		if (fight && p.in && s().usesLives()) rows.small(power("Extra life", "One more try before they're out.", "life", id));

		rows.label("Boosts");
		for (int i = 0; i < BOOSTS.size(); i++) rows.half(boost(i, p.boosts.contains(BOOSTS.get(i)), id, me ? "you" : "them"));

		rows.label("Just for fun");
		if (!me) rows.half(net.minecraft.client.gui.components.Button.builder(Component.literal("Troll them...").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), b -> minecraft.gui.setScreen(new TrollScreen(parent, this, id, name)))
			.width(HALF).tooltip(MatchpointScreen.tooltip("Jumpscares, fake creepers, glass cages, chicken rain and more. All harmless.")).build());
		rows.small(power("Launch", "Up into the air, and gently back down.", "launch", id));
		rows.small(power("Lightning", "A harmless bolt right where they stand.", "lightning", id));
		rows.small(power(p.glowing ? "Stop glowing" : "Glow", "An outline everyone can see through walls.", "glow", id));
		String next = p.size == 0 ? "giant" : p.size > 0 ? "tiny" : "normal";
		rows.half(Button.builder(Component.literal("Size: " + SIZES.get(p.size + 1)), b -> MatchpointScreen.power("size", id, next)).width(HALF)
			.tooltip(MatchpointScreen.tooltip("Click for the next size: tiny, normal or giant. It stays until you change it back.")).build());

		if (!me) {
			rows.label("Stop them from");
			for (Limit limit : Limit.values()) {
				boolean stopped = p.limits.contains(limit.name());
				rows.half(limit(limit, stopped, stopped ? "They can't do this. Click to allow it again." : "Click so they can't do this: " + limit.what + ". It stays until you allow it again.", id));
			}
		}

		if (!me && s().friendsMenu) {
			rows.label("Their menu");
			rows.half(toggle("Change settings", s().mayChange(id), name + " can change the settings in the menu for friends.", v -> s().mayChange.put(id, v)));
			rows.half(toggle("Start games", s().mayStart(id), name + " can start games from the menu for friends.", v -> s().mayStart.put(id, v)));
		}

		if (!me) {
			rows.label("Give them");
			rows.small(power("What I hold", "A copy of the item in your hand.", "givehand", id));
			for (dev.matchpoint.Loadout gear : Loadouts.MINE.all().subList(0, Math.min(3, Loadouts.MINE.all().size()))) {
				rows.small(Button.builder(Component.literal(font.plainSubstrByWidth(gear.name, SMALL - 8)), b -> MatchpointScreen.power("givegear", id, dev.matchpoint.Settings.GSON.toJson(gear)))
					.width(SMALL).tooltip(MatchpointScreen.tooltip("Gives them your gear " + gear.name + ":\n" + GearScreen.contents(gear))).build());
			}
		}

		if (!me) {
			rows.label("A message just for them");
			net.minecraft.client.gui.components.EditBox message = new net.minecraft.client.gui.components.EditBox(font, 0, 0, SMALL * 3 + 8, 20, Component.literal("Message"));
			message.setMaxLength(100);
			message.setHint(Component.literal("Nice shot!").withStyle(net.minecraft.client.gui.components.EditBox.SEARCH_HINT_STYLE));
			message.setValue(typed);
			message.setResponder(text -> typed = text);
			rows.cells(message, 3);
			rows.small(Button.builder(Component.literal("Send"), b -> {
				MatchpointScreen.power("tell", id, typed);
				typed = "";
				message.setValue("");
			}).width(SMALL).tooltip(MatchpointScreen.tooltip("Shows it on their screen and in their chat. Nobody else sees it.")).build());
		}

		rows.label("This round");
		if (fight && p.in) rows.small(power("Take out", "They watch the rest of the round. Nobody gets the kill.", "out", id));
		if (p.canJoin) rows.small(power("Put in", "Lets them play in this round, with the same gear as someone else.", "in", id));
		rows.small(MatchpointScreen.sure("Empty items", "Takes away everything they carry.", SMALL, () -> MatchpointScreen.power("empty", id, null)));
		if (!me) rows.small(MatchpointScreen.sure("Kick", "Takes them out of your world. They can join again.", SMALL, () -> MatchpointScreen.power("kick", id, null)));
	}
}
