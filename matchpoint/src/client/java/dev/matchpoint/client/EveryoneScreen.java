package dev.matchpoint.client;

import dev.matchpoint.Limit;
import dev.matchpoint.Phase;
import dev.matchpoint.State;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** What the owner can do to everyone at once. */
final class EveryoneScreen extends PowersScreen {
	private static String typed = "";

	EveryoneScreen(MatchpointScreen parent) {
		super(parent, "Everyone at once");
	}

	@Override
	String showing() {
		return MatchpointClient.state.players.toString() + MatchpointClient.state.phase + MatchpointClient.state.speed;
	}

	@Override
	void build(Rows rows) {
		List<State.PlayerInfo> others = others();
		rows.label("Everyone but you");
		if (others.isEmpty()) {
			rows.note("Nobody else is here yet. Open your world to LAN, or invite friends to your server.");
		} else {
			rows.small(power("Bring all", "Moves everyone to you.", "bring", null));
			rows.small(power(others.stream().allMatch(p -> p.frozen) ? "Unfreeze all" : "Freeze all", "Nobody can move or do anything. Ends by itself after the round.", "freeze", null));
			rows.small(power("Launch all", "Everyone up into the air, and gently back down.", "launch", null));
			rows.small(power(others.stream().allMatch(p -> p.glowing) ? "Stop all glowing" : "Glow all", "An outline everyone can see through walls.", "glow", null));
			rows.small(power("Lightning", "A harmless bolt on everyone but you.", "lightning", null));
			rows.small(power("Give what I hold", "Everyone gets a copy of the item in your hand.", "givehand", null));
			rows.half(Button.builder(Component.literal("Troll everyone...").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), b -> minecraft.gui.setScreen(new TrollScreen(parent, this, null, "everyone")))
				.width(HALF).tooltip(MatchpointScreen.tooltip("Jumpscares, fake creepers, glass cages, chicken rain and more, for everyone but you. All harmless.")).build());
		}

		rows.label("Everyone, you too");
		rows.small(power("Heal all", "Full health and food for everyone.", "heal", null));
		List<State.PlayerInfo> all = MatchpointClient.state.players;
		rows.small(power(all.stream().allMatch(p -> p.flying) ? "Stop flying" : "Let all fly", "Fly by pressing jump twice, like in creative.", "fly", null));
		for (int i = 0; i < BOOSTS.size(); i++) {
			String key = BOOSTS.get(i);
			rows.half(boost(i, !all.isEmpty() && all.stream().allMatch(p -> p.boosts.contains(key)), null, "everyone"));
		}

		rows.half(MatchpointScreen.sure("Undo all my powers", "Unfreezes, stops flying, glowing, boosts, sizes, protection and every prank, for everyone. What you stopped people from doing stays.", HALF, () -> MatchpointScreen.power("undoall", null, null)));

		rows.label("The whole world");
		String speed = MatchpointClient.state.speed;
		String next = speed.equals("normal") ? "slow" : speed.equals("slow") ? "fast" : "normal";
		rows.half(Button.builder(Component.literal("Game speed: " + Character.toUpperCase(speed.charAt(0)) + speed.substring(1)), b -> MatchpointScreen.power("speed", null, next)).width(HALF)
			.tooltip(MatchpointScreen.tooltip("Click for slow motion, then fast, then normal again. Everything runs at that speed: players, mobs, arrows and the clock. It's normal again after the round.")).build());
		rows.small(power("Day", "Morning, right now.", "day", null));
		rows.small(power("Night", "Nightfall, right now.", "night", null));
		rows.small(power("Clear sky", "No more rain.", "clear", null));
		rows.small(power("Rain", "A rain shower.", "rain", null));
		rows.small(power("Storm", "Thunder and rain.", "storm", null));

		if (!others.isEmpty()) {
			rows.label("Stop all friends from");
			for (Limit limit : Limit.values()) {
				boolean stopped = others.stream().allMatch(p -> p.limits.contains(limit.name()));
				rows.half(limit(limit, stopped, stopped ? "Nobody but you can do this. Click to allow it again." : "Click so nobody but you can do this: " + limit.what + ".", null));
			}
			if (others.stream().anyMatch(p -> !p.limits.isEmpty())) {
				rows.half(MatchpointScreen.sure("Allow everything", "Lets everyone do everything again, also who isn't here right now.", HALF, () -> MatchpointScreen.power("unlimit", null, null)));
			}
		}

		rows.label("During the fight");
		if (MatchpointClient.state.phase == Phase.FIGHT) {
			rows.small(power("Supply drop", "A chest with loot, right now.", "supplies", null));
			rows.small(power("Monsters", "A wave of monsters, right now.", "wave", null));
			rows.small(power("Swap places", "Everyone who's playing swaps places.", "swap", null));
			rows.small(Button.builder(Component.literal("Surprise..."), b -> {
				List<dev.matchpoint.Events.Event> choices = new java.util.ArrayList<>(dev.matchpoint.Events.ALL);
				choices.add(0, new dev.matchpoint.Events.Event("random", "Surprise me", "Any of these, by chance.", true, null));
				choices.removeIf(e -> !e.key().equals("random") && !MatchpointClient.state.events.contains(e.key()));
				minecraft.gui.setScreen(new ChoiceScreen<>(this, "Make something happen", choices, null, dev.matchpoint.Events.Event::label, dev.matchpoint.Events.Event::about, e -> MatchpointScreen.power("event", null, e.key())));
			}).width(SMALL).tooltip(MatchpointScreen.tooltip("Meteors, a swap, moon gravity: pick something, and a moment later it happens.")).build());
			rows.small(MatchpointScreen.sure("Sudden death", "Outlines everyone, stops healing and closes the border.", SMALL, () -> MatchpointScreen.power("sudden", null, null)));
			rows.small(MatchpointScreen.sure("End round", "Whoever is ahead now wins.", SMALL, () -> MatchpointScreen.power("finish", null, null)));
		} else {
			rows.note("Supply drops, monsters, swapping places, sudden death and ending the round show up here during a fight.");
		}

		rows.label("A message on everyone's screen");
		EditBox message = new EditBox(font, 0, 0, SMALL * 3 + 8, 20, Component.literal("Message"));
		message.setMaxLength(100);
		message.setHint(Component.literal("Pizza is here!").withStyle(EditBox.SEARCH_HINT_STYLE));
		message.setValue(typed);
		message.setResponder(text -> typed = text);
		rows.cells(message, 3);
		rows.small(Button.builder(Component.literal("Show"), b -> {
			MatchpointScreen.power("say", null, typed);
			typed = "";
			message.setValue("");
		}).width(SMALL).tooltip(MatchpointScreen.tooltip("Shows it on everyone's screen and in chat.")).build());
	}
}
